package erl.bilico.platform

import androidx.compose.ui.graphics.ImageBitmap
import coil3.PlatformContext as CoilPlatformContext
import erl.bilico.data.network.BiliClient
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val LONG_IMAGE_TILE_THRESHOLD_HEIGHT = 3072
internal const val LONG_IMAGE_TILE_THRESHOLD_WIDTH = 4096
internal const val LONG_IMAGE_ORIGINAL_MAX_WIDTH = 4096
private const val LONG_IMAGE_MAX_TILE_EDGE = 2048
private const val LONG_IMAGE_MAX_TILE_PIXELS = 4_000_000

internal data class LongImageTilePlan(
    val srcWidth: Int,
    val srcHeight: Int,
    val outWidth: Int,
    val tileCount: Int,
) {
    fun srcTop(index: Int): Int =
        ((index.toLong() * srcHeight) / tileCount).toInt().coerceIn(0, srcHeight)

    fun srcBottom(index: Int): Int =
        (((index + 1).toLong() * srcHeight) / tileCount).toInt().coerceIn(srcTop(index), srcHeight)

    fun outHeight(index: Int): Int {
        val sliceH = (srcBottom(index) - srcTop(index)).coerceAtLeast(1)
        val scaled = (sliceH.toDouble() * outWidth / srcWidth).roundToInt()
        return scaled.coerceIn(1, LONG_IMAGE_MAX_TILE_EDGE)
    }
}

internal fun shouldUseLongImageTiles(srcWidth: Int, srcHeight: Int): Boolean =
    srcWidth > 0 && srcHeight > 0 &&
        (srcHeight > LONG_IMAGE_TILE_THRESHOLD_HEIGHT || srcWidth > LONG_IMAGE_TILE_THRESHOLD_WIDTH)

internal fun buildLongImageTilePlan(
    srcWidth: Int,
    srcHeight: Int,
    targetWidthPx: Int,
    maxTileEdge: Int = LONG_IMAGE_MAX_TILE_EDGE,
    maxTilePixels: Int = LONG_IMAGE_MAX_TILE_PIXELS,
): LongImageTilePlan? {
    if (!shouldUseLongImageTiles(srcWidth, srcHeight)) return null
    val clampedTarget = targetWidthPx.coerceIn(1, LONG_IMAGE_ORIGINAL_MAX_WIDTH)
    val outWidth = minOf(srcWidth, clampedTarget).coerceAtLeast(1)
    val totalOutHeight = (srcHeight.toDouble() * outWidth / srcWidth).coerceAtLeast(1.0)
    val maxSliceOutHeight = minOf(
        maxTileEdge,
        (maxTilePixels / outWidth).coerceAtLeast(256),
    ).coerceAtLeast(1)
    val tileCount = ceil(totalOutHeight / maxSliceOutHeight).toInt().coerceAtLeast(1)
    return LongImageTilePlan(
        srcWidth = srcWidth,
        srcHeight = srcHeight,
        outWidth = outWidth,
        tileCount = tileCount,
    )
}

internal data class TileWindow(
    val visible: IntRange,
    val prefetch: IntRange,
)

internal fun computeTileWindow(
    restHeight: Float,
    boxHeight: Float,
    scale: Float,
    offsetY: Float,
    tileCount: Int,
    prefetchScreens: Float = 0.5f,
): TileWindow {
    if (tileCount <= 0 || restHeight <= 0f || boxHeight <= 0f || scale <= 0f) {
        return TileWindow(IntRange.EMPTY, IntRange.EMPTY)
    }
    val visTop = (restHeight / 2f + (-boxHeight / 2f - offsetY) / scale).coerceIn(0f, restHeight)
    val visBottom = (restHeight / 2f + (boxHeight / 2f - offsetY) / scale).coerceIn(0f, restHeight)
    val margin = (boxHeight * prefetchScreens / scale).coerceAtLeast(0f)
    val preTop = (visTop - margin).coerceIn(0f, restHeight)
    val preBottom = (visBottom + margin).coerceIn(0f, restHeight)

    fun toRange(top: Float, bottom: Float): IntRange {
        val lastIdx = tileCount - 1
        val start = floor((top / restHeight) * tileCount).toInt().coerceIn(0, lastIdx)
        val end = (ceil((bottom / restHeight) * tileCount).toInt() - 1).coerceIn(start, lastIdx)
        return start..end
    }

    return TileWindow(
        visible = toRange(visTop, visBottom),
        prefetch = toRange(preTop, preBottom),
    )
}

internal expect class LongImageSource {
    val width: Int
    val height: Int
    suspend fun decodeTile(srcTop: Int, srcBottom: Int, outWidth: Int, outHeight: Int): ImageBitmap?
    fun close()
}

internal expect suspend fun openLongImageSource(
    url: String,
    platformContext: PlatformContext,
    coilContext: CoilPlatformContext,
    biliClient: BiliClient?,
): LongImageSource?
