package erl.bilico.feature.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import erl.bilico.data.util.isPortraitVideoAspect
import kotlin.math.min
import kotlin.math.roundToInt

/** 计算竖屏半屏播放器在不同播放状态下的最小折叠槽位高度。 */
internal fun computePortraitSlotFloor(
    portW: Int,
    portH: Int,
    aspect: Float,
    minSlotPx: Float,
    playing: Boolean,
): Float {
    val sixteenNine = min(portW * 9f / 16f, portH * 0.7f)
    val full = maxOf(sixteenNine, min(portW / aspect, portH * 0.7f))
    return if (playing) {
        maxOf(minSlotPx, min(sixteenNine, portH * 0.3f))
    } else {
        minSlotPx
    }.coerceAtMost(full)
}

/** 计算详情区底部悬浮控件相对冻结测量高度所需上移的像素差。 */
internal fun computeDetailBottomShiftPx(
    portW: Int,
    portH: Int,
    aspect: Float,
    minSlotPx: Float,
    playing: Boolean,
    rawSlotHeight: Float,
    expandPortraitInitially: Boolean = false,
): Float {
    if (portW <= 0 || portH <= 0) return 0f
    val sixteenNine = min(portW * 9f / 16f, portH * 0.7f)
    val full = maxOf(sixteenNine, min(portW / aspect, portH * 0.7f))
    val initial = if (expandPortraitInitially && isPortraitVideoAspect(aspect)) full else sixteenNine
    val floor = computePortraitSlotFloor(portW, portH, aspect, minSlotPx, playing)
    val videoH = (rawSlotHeight.takeIf { it > 0f } ?: initial).coerceIn(floor, full)
    val detailTop = (videoH - minSlotPx).roundToInt().coerceAtLeast(0)
    val detailMeasureTop = (floor - minSlotPx).roundToInt().coerceAtLeast(0)
    return (detailTop - detailMeasureTop).coerceAtLeast(0).toFloat()
}

internal const val COLOROS_VIDEO_ROTATE_DURATION_MS = 450

internal val ColorOSMoveEase = CubicBezierEasing(0.3f, 0.0f, 0.1f, 1.0f)

internal const val ORIENTATION_SETTLE_TIMEOUT_MS = 1500L

internal const val LANDSCAPE_EXIT_SETTLE_CHECK_MS = 280L

/** 请求强转横屏后等待系统落定的超时；平板拦截强制横屏时超时自动回落为竖屏居中全屏。 */
internal const val PORTRAIT_FALLBACK_SETTLE_TIMEOUT_MS = 450L

/** 横屏分栏与全屏之间左右扩展 / 收回的动画时长。 */
private const val LANDSCAPE_FULLSCREEN_TRANSITION_MS = 320

internal fun resolveEffectiveAllowLandscape(
    rawAllowLandscape: Boolean,
    foldableMode: Boolean,
    isWideScreen: Boolean,
): Boolean = rawAllowLandscape && (!foldableMode || isWideScreen)

internal fun isPortraitVideoStage(videoAspect: Float, inLandscapeFullscreen: Boolean): Boolean =
    (videoAspect > 0f && videoAspect < 1f) || (videoAspect <= 0f && !inLandscapeFullscreen)

internal fun resolvePortraitStage(
    videoAspect: Float,
    inLandscapeFullscreen: Boolean,
    portraitFullscreenOnly: Boolean,
    windowLandscape: Boolean,
): Boolean =
    if (portraitFullscreenOnly && !windowLandscape) {
        true
    } else {
        isPortraitVideoStage(videoAspect, inLandscapeFullscreen)
    }

/**
 * 窗口从竖屏切入横屏时是否应 0ms 同步直进全屏：
 * 1. 未开启「非视频页面横屏」时（例如平板系统仍强制横转窗口），直接同步进全屏，不再先闪 500ms 分栏再跳全屏；
 * 2. 开启「非视频页面横屏」且开启「横屏自动全屏」时，同样 0ms 同步直进全屏，避免二次重排卡顿。
 */
internal fun shouldAutoEnterFullscreenOnWindowLandscape(
    wasWindowLandscape: Boolean,
    nowWindowLandscape: Boolean,
    fullscreen: Boolean,
    effectiveAllowLandscape: Boolean,
    landscapeAutoFullscreen: Boolean,
    allowAutoLandscape: Boolean,
    inPipMode: Boolean,
    orientationEnabled: Boolean,
): Boolean =
    orientationEnabled &&
        !inPipMode &&
        !wasWindowLandscape &&
        nowWindowLandscape &&
        !fullscreen &&
        allowAutoLandscape &&
        (!effectiveAllowLandscape || landscapeAutoFullscreen)

/** 窗口从横屏切回竖屏时，自动进入的全屏同步退出，避免滞留半秒黑屏过渡。 */
internal fun shouldAutoExitFullscreenOnWindowPortrait(
    wasWindowLandscape: Boolean,
    nowWindowLandscape: Boolean,
    fullscreen: Boolean,
    isManualFS: Boolean,
    effectiveAllowLandscape: Boolean,
    landscapeAutoFullscreen: Boolean,
    allowAutoLandscape: Boolean,
    inPipMode: Boolean,
    orientationEnabled: Boolean,
): Boolean =
    orientationEnabled &&
        !inPipMode &&
        wasWindowLandscape &&
        !nowWindowLandscape &&
        fullscreen &&
        !isManualFS &&
        allowAutoLandscape &&
        (!effectiveAllowLandscape || landscapeAutoFullscreen)

/**
 * 横屏分栏 ↔ 全屏的横向扩展进度：0 表示停在左侧分栏宽度，1 表示铺满全屏。
 * 只在同一横屏窗口内切换全屏时补间；转屏或开关横屏设置时直接吸附到目标值。
 */
@Composable
internal fun rememberLandscapeExpand(
    fullscreen: Boolean,
    windowLandscape: Boolean,
    allowLandscape: Boolean,
    holdSplitForPortrait: Boolean = false,
): Animatable<Float, AnimationVector1D> {
    val expand = remember {
        Animatable(if (allowLandscape && windowLandscape && fullscreen) 1f else 0f)
    }
    var prevFullscreen by remember { mutableStateOf(fullscreen) }
    var prevWindowLandscape by remember { mutableStateOf(windowLandscape) }
    // 只有退出全屏且正在等待窗口切回竖屏时才暂缓收缩，避免进入全屏时因 holdSplitForPortrait 翻为 true 而打断动画。
    val waitPortraitReturn = !fullscreen && windowLandscape && holdSplitForPortrait
    LaunchedEffect(fullscreen, windowLandscape, allowLandscape, waitPortraitReturn) {
        if (waitPortraitReturn) {
            expand.snapTo(1f)
            prevWindowLandscape = windowLandscape
            return@LaunchedEffect
        }
        val target = if (fullscreen) 1f else 0f
        val sameLandscapeWindow = windowLandscape && prevWindowLandscape
        val animate = allowLandscape && sameLandscapeWindow && fullscreen != prevFullscreen
        prevFullscreen = fullscreen
        prevWindowLandscape = windowLandscape
        if (animate) {
            expand.animateTo(
                target,
                tween(LANDSCAPE_FULLSCREEN_TRANSITION_MS, easing = ColorOSMoveEase),
            )
        } else {
            expand.snapTo(target)
        }
    }
    return expand
}

/** 播放器底下的渐黑遮罩：竖屏折叠与全屏过渡时渐入。 */
@Composable
internal fun StageScrimLayer(
    splitLandscape: Boolean,
    windowLandscape: Boolean,
    progress: () -> Float,
    portraitResizable: Boolean,
    collapseAlpha: () -> Float,
    slotHeightPx: () -> Float,
    statusBarPx: Float,
) {
    Box(
        modifier = Modifier.drawBehind {
            if (splitLandscape) return@drawBehind
            val p = if (windowLandscape) 1f else progress()
            if (p < 0.9995f) {
                val slotAlpha = if (portraitResizable) (1f - collapseAlpha()).coerceIn(0f, 1f) else 1f
                val h = slotHeightPx()
                if (slotAlpha > 0.001f && h > 0f) {
                    drawRect(
                        color = Color.Black.copy(alpha = slotAlpha),
                        topLeft = Offset(0f, statusBarPx),
                        size = Size(size.width, h),
                    )
                }
            }
            if (p > 0.0005f) drawRect(Color.Black.copy(alpha = p.coerceIn(0f, 1f)))
        },
    )
}

/** 竖屏附加层与折叠顶栏（横屏分栏时不参与绘制）。 */
@Composable
internal fun StagePortraitOverlayLayer(
    splitLandscape: Boolean,
    windowLandscape: Boolean,
    inStage: Boolean,
    portraitResizable: Boolean,
    barFading: Boolean,
    slotHeight: MutableFloatState,
    returnHome: () -> Unit,
    collapseAlpha: () -> Float,
    portraitOverlay: @Composable BoxScope.() -> Unit,
    portraitCollapsedBar: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier.drawWithContent {
            if ((splitLandscape || !windowLandscape) && !inStage) drawContent()
        },
        content = {
            if ((splitLandscape || !windowLandscape) && !inStage) {
                CompositionLocalProvider(
                    LocalPortraitSlotHeight provides slotHeight,
                    LocalStageReturnHome provides returnHome,
                ) {
                    portraitOverlay()
                    if (!windowLandscape && portraitResizable) {
                        CollapsedBarSlot(barFading) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    alpha = collapseAlpha()
                                },
                            ) { portraitCollapsedBar() }
                        }
                    }
                }
            }
        },
    )
}
