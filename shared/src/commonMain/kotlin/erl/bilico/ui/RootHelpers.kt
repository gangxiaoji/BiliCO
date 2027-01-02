package erl.bilico.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.ScreenConfig
import erl.bilico.platform.platformUseRasterizedExitSnapshot
import erl.bilico.platform.platformUsesOffscreenExpandCompositing
import erl.bilico.platform.rememberPlatformScreenCornerRadius
import erl.bilico.platform.rememberPlatformStatusBarTopPx
import erl.bilico.player.LocalPlayerSurfaceAlpha
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.squircle.SquircleDefaults
import io.github.suqi8.coui.kmp.squircle.addSquircleRect
import io.github.suqi8.coui.kmp.utils.PredictiveBackMotionDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow

internal fun isAndroidLandscapeTallerCardExit(
    boundsWidth: Float,
    boundsHeight: Float,
    stageWidth: Float,
    stageHeight: Float,
    androidOffscreenCompositing: Boolean,
): Boolean {
    if (
        !androidOffscreenCompositing ||
        boundsWidth <= 0f ||
        boundsHeight <= 0f ||
        stageHeight <= 0f ||
        stageWidth <= stageHeight
    ) return false
    if (boundsHeight > stageHeight) return false
    return boundsHeight / boundsWidth > stageHeight / stageWidth
}

internal fun interpolateTallerCardExitHeight(boundsHeight: Float, stageHeight: Float, progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return boundsHeight + (stageHeight - boundsHeight) * p
}

internal fun computeExpandLayerScale(
    frameWidth: Float,
    frameHeight: Float,
    stageWidth: Float,
    stageHeight: Float,
): Float {
    val scaleXRatio = if (stageWidth > 0f && frameWidth > 0f) frameWidth / stageWidth else 1f
    val scaleYRatio = if (stageHeight > 0f && frameHeight > 0f) frameHeight / stageHeight else 1f
    return maxOf(scaleXRatio, scaleYRatio)
}

internal data class ExpandShape(
    private val widthPx: Float,
    private val heightPx: Float,
    private val radiusPx: Float,
    private val weight: Float = SquircleDefaults.WeightNormal,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val width = widthPx.coerceIn(0f, size.width)
        val height = heightPx.coerceIn(0f, size.height)
        val radius = radiusPx.coerceAtLeast(0f)
        if (width <= 0f || height <= 0f) return Outline.Rectangle(Rect.Zero)
        if (radius <= 0.5f) return Outline.Rectangle(Rect(0f, 0f, width, height))
        val path = Path().apply {
            addSquircleRect(
                width = width,
                height = height,
                cornerRadius = radius,
                squircleEnabled = true,
                capsuleCircleBlend = true,
                weight = weight,
            )
        }
        return Outline.Generic(path)
    }
}

@Composable
internal fun rememberScreenCornerRadius(): Dp = rememberPlatformScreenCornerRadius()

internal class FrozenPortrait {
    var configuration: ScreenConfig? = null
        private set
    var width = 0
        private set
    var height = 0
        private set
    val ready: Boolean get() = configuration != null && width > 0 && height > 0

    fun capture(configuration: ScreenConfig, width: Int, height: Int) {
        this.configuration = configuration
        this.width = width
        this.height = height
    }

    fun clear() {
        configuration = null
        width = 0
        height = 0
    }
}

internal const val LandedProgress = 0.2f
private const val OrbFadeTailProgress = 0.14f

internal val ExpandReturnSpringSpec: SpringSpec<Float> = spring(
    dampingRatio = 0.78f,
    stiffness = 160f,
    visibilityThreshold = 0.001f,
)

internal val ExpandCancelSpringSpec: SpringSpec<Float> = spring(
    dampingRatio = 0.88f,
    stiffness = 280f,
    visibilityThreshold = 0.001f,
)

private val BounceShrinkDp = 2.5.dp
private val BounceShiftDp = 3.5.dp

internal class ExpandOriginVisibility(
    private val stack: List<NavEntry>,
) {
    fun isHidden(origin: ExpandOrigin, currentEntry: NavEntry?): Boolean {
        val startIndex = if (currentEntry != null) {
            val idx = stack.indexOfFirst { it === currentEntry }
            if (idx >= 0) idx + 1 else 1
        } else {
            1
        }
        for (i in stack.lastIndex downTo startIndex) {
            val entry = stack[i]
            if (!entry.expand || entry.minimizingToOrb) continue
            if (entry.progress.value <= 0.0005f && !entry.exiting && !entry.previewing) continue
            val active = entry.activeOrigin ?: continue
            if (active.layer.isReleased && active.rasterBitmap == null) continue
            if (active === origin) return true
            val sameRow = active.rowKey != null && active.rowKey == origin.rowKey
            if (!sameRow) continue
            val sameItem = if (active.itemKey != null || origin.itemKey != null) {
                active.itemKey == origin.itemKey
            } else {
                val activeBounds = active.bounds
                val originBounds = origin.bounds
                activeBounds != null &&
                    originBounds != null &&
                    abs(activeBounds.left - originBounds.left) < 2f &&
                    abs(activeBounds.width - originBounds.width) < 2f &&
                    abs(activeBounds.height - originBounds.height) < 2f
            }
            if (sameItem) return true
        }
        return false
    }
}

internal val LocalExpandOriginVisibility = staticCompositionLocalOf<ExpandOriginVisibility?> { null }

@Composable
internal fun ExpandLayer(
    entry: NavEntry,
    screenCorner: Dp,
    progress: () -> Float,
    fade: () -> Float,
    offset: () -> Offset = { Offset.Zero },
    content: @Composable () -> Unit,
) {
    val origin = entry.activeOrigin
    val bounds = origin?.bounds
    val statusBarTop = rememberPlatformStatusBarTopPx()
    val surface = pageContainerColor()
    val isPlayback = entry.route.isPlayback()
    val exiting = entry.exiting || entry.previewing
    val parentSurfaceAlpha = LocalPlayerSurfaceAlpha.current
    val surfaceAlphaProvider: () -> Float = remember(entry, parentSurfaceAlpha) {
        {
            val routeAlpha = if (!platformUsesOffscreenExpandCompositing &&
                entry.minimizingToOrb &&
                (entry.exiting || entry.previewing)
            ) {
                (progress() / OrbFadeTailProgress).coerceIn(0f, 1f)
            } else 1f
            (parentSurfaceAlpha() * routeAlpha).coerceIn(0f, 1f)
        }
    }
    fun frameProgress(p: Float): Float = if (exiting && entry.minimizingToOrb) p.coerceIn(0f, 1f) else p
    fun enterContentAlpha(): Float = ((fade() - 0.02f) / 0.24f).coerceIn(0f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                if (entry.expand && origin != null && bounds != null && !exiting && progress() > 0.0005f) {
                    drawRect(Color.Black, alpha = 0.3f * progress())
                }
            }
            .graphicsLayer {
                if (!entry.expand || origin == null || bounds == null) {
                    translationX = 0f
                    translationY = 0f
                    scaleX = 1f
                    scaleY = 1f
                    alpha = 1f
                    clip = false
                    return@graphicsLayer
                }
                val p = frameProgress(progress())
                val pClamped = p.coerceIn(0f, 1f)
                val dragOffset = offset()
                val width: Float
                val height: Float
                val left: Float
                val top: Float
                if (p < 0f) {
                    val bounceFraction = (-p / 0.0189f).coerceIn(0f, 1.3f)
                    val shrinkPx = BounceShrinkDp.toPx() * bounceFraction
                    val maxShiftPx = BounceShiftDp.toPx() * bounceFraction
                    width = (bounds.width - shrinkPx).coerceAtLeast(bounds.width * 0.85f)
                    height = (bounds.height - shrinkPx).coerceAtLeast(bounds.height * 0.85f)
                    val dirX = if (size.width > 0f) {
                        ((bounds.center.x - size.width * 0.5f) / (size.width * 0.5f)).coerceIn(-1f, 1f)
                    } else {
                        0f
                    }
                    val dirY = if (size.height > 0f) {
                        ((bounds.center.y - size.height * 0.5f) / (size.height * 0.5f)).coerceIn(-1f, 1f)
                    } else {
                        0f
                    }
                    left = bounds.left + (bounds.width - width) * 0.5f + dirX * maxShiftPx
                    top = bounds.top + (bounds.height - height) * 0.5f + dirY * maxShiftPx
                } else {
                    width = lerp(bounds.width, size.width, p)
                    val cardH = if (bounds.width > 0f) bounds.height * (width / bounds.width) else lerp(bounds.height, size.height, p)
                    val boundedCardH = if (bounds.height <= size.height) cardH.coerceAtMost(size.height) else cardH
                    val useLinearTallerCardExit = isAndroidLandscapeTallerCardExit(
                        boundsWidth = bounds.width,
                        boundsHeight = bounds.height,
                        stageWidth = size.width,
                        stageHeight = size.height,
                        androidOffscreenCompositing = platformUsesOffscreenExpandCompositing,
                    )
                    height = when {
                        exiting && entry.minimizingToOrb -> lerp(boundedCardH, size.height, p.pow(1.2f))
                        exiting && useLinearTallerCardExit -> interpolateTallerCardExitHeight(bounds.height, size.height, pClamped)
                        exiting -> {
                            val t = ((p - 0.24f) / 0.76f).coerceIn(0f, 1f)
                            lerp(boundedCardH, size.height, t.pow(1.6f))
                        }
                        else -> lerp(bounds.height, size.height, p)
                    }
                    left = lerp(bounds.left, 0f, p) + dragOffset.x
                    top = lerp(bounds.top, 0f, p) + dragOffset.y
                }
                // Keep the fork's continuous max-ratio scaling; this port changes only tall-card exit height.
                val scale = computeExpandLayerScale(width, height, size.width, size.height)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = left
                translationY = top
                scaleX = scale
                scaleY = scale
                alpha = if (entry.minimizingToOrb && exiting) {
                    (progress() / OrbFadeTailProgress).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val radius = lerp(origin.cornerRadius.toPx(), screenCorner.toPx(), pClamped) / scale
                val originWeight = if (entry.minimizingToOrb) SquircleDefaults.WeightNormal else CardDefaults.Weight
                val cornerWeight = lerp(originWeight, SquircleDefaults.WeightNormal, pClamped)
                if (p < 1f || dragOffset != Offset.Zero) {
                    val clipW = (width / scale).coerceIn(0f, size.width)
                    val clipH = (height / scale).coerceIn(0f, size.height)
                    shape = ExpandShape(clipW, clipH, radius, cornerWeight)
                    clip = true
                } else {
                    clip = false
                }
            }
            .drawWithContent {
                if (!entry.expand || origin == null || bounds == null) {
                    drawContent()
                    return@drawWithContent
                }
                val p = frameProgress(progress())
                if (!exiting && p <= 0.0005f) return@drawWithContent
                drawContent()
            },
    ) {
        if (platformUsesOffscreenExpandCompositing) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val needsOffscreenCrossfade = entry.expand && origin != null && bounds != null &&
                            exiting && entry.minimizingToOrb
                        compositingStrategy = if (needsOffscreenCrossfade && !entry.hasSurfaceView) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                    }
                    .drawBehind {
                        if (!entry.expand || origin == null || bounds == null) return@drawBehind
                        val p = frameProgress(progress())
                        if (exiting) {
                            if (p < 1f) {
                                if (isPlayback) {
                                    // 仅补齐上移后露出的底部 statusBarTop 窄带，避免浅色底透出黑色播放器边缘产生 1px 闪烁白边。
                                    val bottomGapY = (size.height - statusBarTop - 4f).coerceAtLeast(0f)
                                    drawRect(
                                        color = surface,
                                        topLeft = Offset(0f, bottomGapY),
                                        size = Size(size.width, size.height - bottomGapY),
                                    )
                                } else {
                                    drawRect(surface)
                                }
                            }
                            return@drawBehind
                        }
                        val ca = enterContentAlpha()
                        if (p < 1f || ca < 0.999f) {
                            if (isPlayback) {
                                val splitY = minOf(size.width * 9f / 16f, size.height * 0.45f)
                                drawRect(
                                    color = surface,
                                    topLeft = Offset(0f, splitY),
                                    size = Size(size.width, (size.height - splitY).coerceAtLeast(0f)),
                                )
                            } else {
                                drawRect(surface)
                            }
                            if (ca < 0.999f) drawCardSnapshot(origin, bounds, alpha = 1f, surface = null)
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        if (!entry.expand || origin == null || bounds == null || !exiting || entry.minimizingToOrb) return@drawWithContent
                        val cardAlpha = ((0.24f - frameProgress(progress()).coerceIn(0f, 1f)) / 0.18f).coerceIn(0f, 1f)
                        if (cardAlpha > 0f) drawCardSnapshot(origin, bounds, alpha = cardAlpha, surface = surface)
                    },
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (!entry.expand || origin == null || bounds == null) {
                                alpha = 1f
                                translationY = 0f
                                return@graphicsLayer
                            }
                            val pClamped = frameProgress(progress()).coerceIn(0f, 1f)
                            alpha = if (exiting) 1f else enterContentAlpha()
                            translationY = -statusBarTop * (1f - pClamped)
                        },
                ) {
                    CompositionLocalProvider(LocalPlayerSurfaceAlpha provides surfaceAlphaProvider) {
                        Box(
                            if (isPlayback) Modifier.fillMaxSize() else Modifier.fillMaxSize().background(surface),
                        ) { content() }
                    }
                }
            }
        } else {
            val useBackCardCrossfade = exiting && !entry.minimizingToOrb &&
                (!entry.route.isPlayback() || !platformUsesOffscreenExpandCompositing)
            fun iosContentAlpha(pClamped: Float): Float = when {
                !exiting -> enterContentAlpha()
                useBackCardCrossfade -> 1f - ((0.28f - pClamped) / 0.22f).coerceIn(0f, 1f)
                else -> 1f
            }
            val snapshotAlpha = remember(surface) { SnapshotAlphaChannel(surface) }
            snapshotAlpha.alpha = {
                if (!entry.expand || origin == null || bounds == null) 1f
                else iosContentAlpha(frameProgress(progress()).coerceIn(0f, 1f))
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (!entry.expand || origin == null || bounds == null) return@drawBehind
                        val p = frameProgress(progress())
                        val pClamped = p.coerceIn(0f, 1f)
                        val ca = iosContentAlpha(pClamped)
                        if (ca < 0.999f) {
                            drawRect(surface)
                            drawCardSnapshot(origin, bounds, alpha = 1f, surface = null)
                        }
                    },
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!entry.expand || origin == null || bounds == null) {
                            alpha = 1f
                            translationY = 0f
                            return@graphicsLayer
                        }
                        val pClamped = frameProgress(progress()).coerceIn(0f, 1f)
                        alpha = if (snapshotAlpha.handlesAlpha) 1f else iosContentAlpha(pClamped)
                        translationY = -statusBarTop * (1f - pClamped)
                    },
            ) {
                CompositionLocalProvider(
                    LocalPlayerSurfaceAlpha provides surfaceAlphaProvider,
                    LocalSnapshotAlphaChannel provides snapshotAlpha,
                ) {
                    // 仅当 ExitSnapshotHost 未接管渐变透明度时才绘制底层容器底色，避免退出交叉淡出时底色锁在 alpha=1 盖住底层卡片快照。
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBehind {
                                if (!snapshotAlpha.handlesAlpha) drawRect(surface)
                            },
                    ) { content() }
                }
            }
        }
    }
}

private fun DrawScope.drawCardSnapshot(origin: ExpandOrigin, bounds: Rect, alpha: Float, surface: Color?) {
    val layer = origin.layer
    val layerSize = layer.size
    if (layerSize.width <= 0 || layerSize.height <= 0 || bounds.width <= 0f || bounds.height <= 0f) return
    val rasterizeOrigin = platformUseRasterizedExitSnapshot || !platformUsesOffscreenExpandCompositing
    if (rasterizeOrigin && (origin.rasterBitmap == null || origin.rasterKey != origin.refreshKey)) {
        origin.rasterBitmap = rasterizeLayerToImageBitmap(layer, scale = 1f)
        origin.rasterKey = origin.refreshKey
    }
    val bmp = origin.rasterBitmap
    val k = minOf(size.width / bounds.width, size.height / bounds.height)
    withTransform({ scale(k, k, pivot = Offset.Zero) }) {
        clipRect(0f, 0f, bounds.width, bounds.height) {
            if (bmp != null) {
                if (surface != null) {
                    drawRect(surface.copy(alpha = alpha), size = bounds.size)
                }
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(bounds.width.roundToInt().coerceAtLeast(1), bounds.height.roundToInt().coerceAtLeast(1)),
                    alpha = alpha,
                )
            } else if (platformUsesOffscreenExpandCompositing) {
                if (surface == null) {
                    drawLayer(layer)
                } else {
                    drawIntoCanvas { canvas ->
                        canvas.saveLayer(Rect(0f, 0f, bounds.width, bounds.height), Paint().apply { this.alpha = alpha })
                        drawRect(surface, size = bounds.size)
                        drawLayer(layer)
                        canvas.restore()
                    }
                }
            } else {
                if (surface != null) {
                    drawRect(surface.copy(alpha = alpha), size = bounds.size)
                }
                val prevAlpha = layer.alpha
                layer.alpha = alpha
                try {
                    drawLayer(layer)
                } finally {
                    layer.alpha = prevAlpha
                }
            }
        }
    }
}

@Stable
internal class LayerPipelineWarmup {
    var active by mutableStateOf(false)
        internal set
}

@Composable
internal fun rememberLayerPipelineWarmup(nav: NavState): LayerPipelineWarmup {
    val warmup = remember { LayerPipelineWarmup() }
    LaunchedEffect(warmup) {
        delay(450L)
        if (nav.stack.size != 1) return@LaunchedEffect
        warmupExitSnapshotter()
        warmup.active = true
        repeat(2) {
            withFrameNanos { }
            if (nav.stack.size != 1) {
                warmup.active = false
                return@LaunchedEffect
            }
        }
        warmup.active = false
    }
    return warmup
}

internal suspend fun NavEntry.returnFlingOffset(initialVelocity: Offset = Offset.Zero) {
    offset.animateTo(
        targetValue = Offset.Zero,
        animationSpec = PredictiveBackMotionDefaults.flingReturnSpringSpec(),
        initialVelocity = initialVelocity,
    )
}

internal fun finishPredictivePop(
    nav: NavState,
    entry: NavEntry,
    lastProgress: Float,
    moved: Boolean,
    offsetVelocity: Offset = Offset.Zero,
) {
    val flinging = entry.offset.value != Offset.Zero || offsetVelocity != Offset.Zero
    if (entry.expand) {
        nav.pop(
            initialProgressVelocity = if (!entry.minimizingToOrb) {
                if (lastProgress <= 0.02f) -0.55f else -0.35f
            } else {
                0f
            },
            initialOffsetVelocity = offsetVelocity,
        )
    } else if (lastProgress <= 0.02f && moved && !flinging) {
        nav.completePredictivePop(entry)
    } else {
        nav.pop(initialOffsetVelocity = offsetVelocity)
    }
}

internal fun GraphicsLayer.setOffscreenCaching(enabled: Boolean) {
    if (isReleased) return
    val target = if (enabled) LayerCompositingStrategy.Offscreen else LayerCompositingStrategy.Auto
    if (compositingStrategy != target) {
        compositingStrategy = target
    }
}

internal fun openUserByName(
    rawName: String,
    nav: NavState,
    container: AppContainer,
    scope: CoroutineScope,
) {
    val name = rawName.trim().removePrefix("@").ifEmpty { return }
    scope.launch {
        val exactMid = container.search.searchUsers(name, page = 1).getOrNull()?.items
            ?.firstOrNull { it.name.equals(name, ignoreCase = true) }?.mid
        if (exactMid != null && exactMid > 0L) nav.push(Route.Space(exactMid)) else nav.push(Route.Search(name))
    }
}
