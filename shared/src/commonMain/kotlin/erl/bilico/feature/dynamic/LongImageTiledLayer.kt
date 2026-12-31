package erl.bilico.feature.dynamic

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import erl.bilico.data.network.BiliClient
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LongImageSource
import erl.bilico.platform.LongImageTilePlan
import erl.bilico.platform.buildLongImageTilePlan
import erl.bilico.platform.computeTileWindow
import erl.bilico.platform.openLongImageSource
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MaxCachedTilesCurrent = 6
private const val MaxCachedTilesNeighbor = 2

private class ActiveTileLayer(
    val requestUrl: String,
    val source: LongImageSource,
    val plan: LongImageTilePlan,
    val tiles: SnapshotStateMap<Int, ImageBitmap> = mutableStateMapOf(),
)

private class TileLayerSnapshot(
    val plan: LongImageTilePlan,
    val tiles: Map<Int, ImageBitmap>,
)

@Composable
internal fun LongImageTiledLayer(
    keyUrl: String,
    requestUrl: String,
    targetWidthPx: Int,
    box: IntSize,
    rest: ComposeSize,
    scale: () -> Float,
    offsetY: () -> Float,
    isCurrent: Boolean,
    isSettledElsewhere: Boolean,
    biliClient: BiliClient?,
    onDimensions: (width: Int, height: Int) -> Unit,
    onFirstTileReady: () -> Unit,
    onHasContentChange: (Boolean) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val platformContext = LocalPlatformContext.current
    val coilContext = coil3.compose.LocalPlatformContext.current
    val currentOnDimensions by rememberUpdatedState(onDimensions)
    val currentOnFirstTileReady by rememberUpdatedState(onFirstTileReady)
    val currentOnHasContentChange by rememberUpdatedState(onHasContentChange)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)

    var activeLayer by remember(keyUrl) { mutableStateOf<ActiveTileLayer?>(null) }
    var fallbackSnapshot by remember(keyUrl) { mutableStateOf<TileLayerSnapshot?>(null) }
    val isActivePage = isCurrent || !isSettledElsewhere

    DisposableEffect(keyUrl) {
        onDispose {
            activeLayer?.source?.close()
            activeLayer = null
            fallbackSnapshot = null
            currentOnHasContentChange(false)
        }
    }

    LaunchedEffect(keyUrl, requestUrl, targetWidthPx, isActivePage) {
        if (!isActivePage) {
            activeLayer?.source?.close()
            activeLayer = null
            fallbackSnapshot = null
            currentOnHasContentChange(false)
            return@LaunchedEffect
        }
        val opened = openLongImageSource(
            url = requestUrl,
            platformContext = platformContext,
            coilContext = coilContext,
            biliClient = biliClient,
        )
        if (opened == null) {
            if (activeLayer == null) currentOnUnavailable()
            return@LaunchedEffect
        }
        try {
            currentCoroutineContext().ensureActive()
            currentOnDimensions(opened.width, opened.height)
            val plan = buildLongImageTilePlan(
                srcWidth = opened.width,
                srcHeight = opened.height,
                targetWidthPx = targetWidthPx,
            )
            if (plan == null) {
                opened.close()
                if (activeLayer == null) currentOnUnavailable()
                return@LaunchedEffect
            }
            val previous = activeLayer
            if (previous != null) {
                if (previous.tiles.isNotEmpty()) {
                    fallbackSnapshot = TileLayerSnapshot(
                        plan = previous.plan,
                        tiles = previous.tiles.toMap(),
                    )
                }
                previous.source.close()
            }
            activeLayer = ActiveTileLayer(
                requestUrl = requestUrl,
                source = opened,
                plan = plan,
            )
        } catch (t: Throwable) {
            if (activeLayer?.source !== opened) opened.close()
            throw t
        }
    }

    val currentLayer = activeLayer
    val currentBox = box
    val currentRest = rest
    val maxCachedTiles = if (isCurrent) MaxCachedTilesCurrent else MaxCachedTilesNeighbor
    val prefetchScreens = if (isCurrent) 0.5f else 0f

    LaunchedEffect(currentLayer, currentBox, currentRest, isCurrent, maxCachedTiles, prefetchScreens) {
        val layer = currentLayer ?: return@LaunchedEffect
        snapshotFlow {
            computeTileWindow(
                restHeight = currentRest.height,
                boxHeight = currentBox.height.toFloat(),
                scale = scale(),
                offsetY = offsetY(),
                tileCount = layer.plan.tileCount,
                prefetchScreens = prefetchScreens,
            )
        }
            .distinctUntilChanged()
            .collectLatest { window ->
                if (window.visible.isEmpty()) return@collectLatest
                val center = (window.visible.first + window.visible.last) / 2f
                val ordered = buildList {
                    window.visible.sortedBy { abs(it - center) }.forEach(::add)
                    if (isCurrent) {
                        window.prefetch
                            .filter { it !in window.visible }
                            .sortedBy { abs(it - center) }
                            .forEach(::add)
                    }
                }
                var notifiedReady = false
                for (index in ordered) {
                    if (!layer.tiles.containsKey(index)) {
                        val bmp = layer.source.decodeTile(
                            srcTop = layer.plan.srcTop(index),
                            srcBottom = layer.plan.srcBottom(index),
                            outWidth = layer.plan.outWidth,
                            outHeight = layer.plan.outHeight(index),
                        )
                        if (bmp != null) {
                            layer.tiles[index] = bmp
                            if (!notifiedReady) {
                                notifiedReady = true
                                currentOnFirstTileReady()
                            }
                            if (layer.tiles.size > maxCachedTiles) {
                                val evictCandidates = layer.tiles.keys
                                    .filter { it !in window.visible && it != index }
                                    .sortedByDescending { key ->
                                        val inPrefetchPenalty = if (key in window.prefetch) 0 else 10_000
                                        inPrefetchPenalty + abs(key - center)
                                    }
                                var overflow = layer.tiles.size - maxCachedTiles
                                for (evictKey in evictCandidates) {
                                    if (overflow <= 0) break
                                    layer.tiles.remove(evictKey)
                                    overflow--
                                }
                            }
                        }
                    } else if (!notifiedReady && index in window.visible) {
                        notifiedReady = true
                        currentOnFirstTileReady()
                    }
                    if (window.visible.all { layer.tiles.containsKey(it) }) {
                        currentOnHasContentChange(true)
                        if (fallbackSnapshot != null) fallbackSnapshot = null
                    }
                }
                if (window.visible.all { layer.tiles.containsKey(it) }) {
                    currentOnHasContentChange(true)
                    if (fallbackSnapshot != null) fallbackSnapshot = null
                }
            }
    }

    Canvas(modifier = modifier) {
        val totalW = size.width
        val totalH = size.height
        if (totalW <= 0f || totalH <= 0f) return@Canvas
        val dstW = totalW.roundToInt().coerceAtLeast(1)

        fun drawTiles(plan: LongImageTilePlan, tiles: Map<Int, ImageBitmap>) {
            val srcH = plan.srcHeight.toFloat()
            tiles.forEach { (index, bitmap) ->
                val dstTop = ((plan.srcTop(index).toFloat() / srcH) * totalH).roundToInt()
                val dstBottom = ((plan.srcBottom(index).toFloat() / srcH) * totalH).roundToInt()
                val dstH = (dstBottom - dstTop).coerceAtLeast(1)
                drawImage(
                    image = bitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(bitmap.width, bitmap.height),
                    dstOffset = IntOffset(0, dstTop),
                    dstSize = IntSize(dstW, dstH),
                    filterQuality = FilterQuality.Low,
                )
            }
        }

        fallbackSnapshot?.let { drawTiles(it.plan, it.tiles) }
        currentLayer?.let { drawTiles(it.plan, it.tiles) }
    }
}
