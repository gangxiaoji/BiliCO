package erl.bilico.feature.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.settings.AndroidFullscreenMode
import erl.bilico.data.settings.IosFullscreenMode
import erl.bilico.di.LocalAppContainer
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.PlatformOrientation
import erl.bilico.platform.UnspecifiedExitBehavior
import erl.bilico.platform.awaitWindowLandscapeOrientation
import erl.bilico.platform.currentWindowLandscapeOrientation
import erl.bilico.platform.platformRotatesFullscreenInPlace
import erl.bilico.platform.platformSupportsInPlaceFullscreenOption
import erl.bilico.platform.predictUnspecifiedExitBehavior
import erl.bilico.platform.setScreenOrientation
import erl.bilico.platform.syncPlatformIosFullscreenMode
import erl.bilico.platform.syncPlatformIosFullscreenSmoothTransition
import erl.bilico.platform.useEdgeSwipeBackOverlay
import erl.bilico.platform.useNativeFullscreenRotation
import erl.bilico.player.BiliPlayer
import erl.bilico.player.VideoResizeMode
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.NavEntry
import erl.bilico.ui.rememberAppBarVeiledBackdrop
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.min
import kotlin.math.roundToInt

internal val LocalStageScale = staticCompositionLocalOf<(Size) -> Float?> { { null } }

@Stable
internal class StageDanmakuCompensation(
    private val activeProvider: () -> Boolean,
    private val fullscreenProvider: () -> Boolean,
    private val progressProvider: () -> Float,
    private val scaleProvider: () -> Float?,
    private val splitTransitionActiveProvider: () -> Boolean = { false },
) {
    var portraitWidthPx: Int = 0
    var portraitHeightPx: Int = 0
    var splitTargetWidthPx: Int = 0
    var splitTargetHeightPx: Int = 0

    fun usePortraitBox(): Boolean {
        if (!activeProvider()) return false
        val p = progressProvider()
        return if (fullscreenProvider()) p < ENTER_DANMAKU_SWITCH_PROGRESS else p <= EXIT_DANMAKU_SWITCH_PROGRESS
    }

    /** 应用内横竖屏过渡中在透明度归零的中点切换全屏状态，避免淡出帧内弹幕字号提前跳变。 */
    fun effectiveFullscreen(fallbackFullscreen: Boolean): Boolean =
        if (activeProvider()) !usePortraitBox() else fallbackFullscreen

    fun useSplitTargetBox(): Boolean = !usePortraitBox() && splitTransitionActiveProvider()

    fun alpha(): Float {
        if (!activeProvider()) return 1f
        val p = progressProvider()
        return if (fullscreenProvider()) {
            if (p < ENTER_DANMAKU_SWITCH_PROGRESS) {
                ((ENTER_DANMAKU_SWITCH_PROGRESS - p) / ENTER_DANMAKU_FADE_OUT_SPAN).coerceIn(0f, 1f)
            } else {
                ((p - ENTER_DANMAKU_SWITCH_PROGRESS) / ENTER_DANMAKU_FADE_IN_SPAN).coerceIn(0f, 1f)
            }
        } else {
            if (p > EXIT_DANMAKU_SWITCH_PROGRESS) {
                ((p - EXIT_DANMAKU_SWITCH_PROGRESS) / EXIT_DANMAKU_FADE_OUT_SPAN).coerceIn(0f, 1f)
            } else {
                ((EXIT_DANMAKU_SWITCH_PROGRESS - p) / EXIT_DANMAKU_FADE_IN_SPAN).coerceIn(0f, 1f)
            }
        }
    }

    fun currentScale(): Float? = if (activeProvider()) scaleProvider() else null

    private companion object {
        const val ENTER_DANMAKU_SWITCH_PROGRESS = 0.35f
        const val ENTER_DANMAKU_FADE_OUT_SPAN = 0.25f
        const val ENTER_DANMAKU_FADE_IN_SPAN = 0.35f
        const val EXIT_DANMAKU_SWITCH_PROGRESS = 0.55f
        const val EXIT_DANMAKU_FADE_OUT_SPAN = 0.35f
        const val EXIT_DANMAKU_FADE_IN_SPAN = 0.35f
    }
}

internal val LocalStageDanmakuCompensation = staticCompositionLocalOf<StageDanmakuCompensation?> { null }

@Stable
internal class StageSubtitleCompensation(
    private val inStageProvider: () -> Boolean,
    private val activeProvider: () -> Boolean,
    private val progressProvider: () -> Float,
    private val scaleProvider: () -> Float?,
    private val trimYProvider: () -> Float,
) {
    fun inStage(): Boolean = inStageProvider()
    fun isActive(): Boolean = activeProvider()
    fun stageProgress(): Float = progressProvider()
    fun currentScale(): Float? = if (activeProvider()) scaleProvider() else null
    fun bottomClipInsetPx(): Float = if (activeProvider()) trimYProvider() else 0f
}

internal val LocalStageSubtitleCompensation = staticCompositionLocalOf<StageSubtitleCompensation?> { null }

internal val LocalStageOpaquePlayer = staticCompositionLocalOf { true }

internal val LocalStageVideoAspect = compositionLocalOf { 0f }

internal val LocalStagePlayerVisible = staticCompositionLocalOf { true }

internal val LocalStageReturnHome = staticCompositionLocalOf<(() -> Unit)?> { null }

internal val CollapsedBarHeight = 52.dp

internal val LocalPortraitSlotHeight = staticCompositionLocalOf<MutableFloatState> {
    mutableFloatStateOf(0f)
}

internal val LocalDetailBottomShiftPx = staticCompositionLocalOf<() -> Float> { { 0f } }

internal val LocalDetailTopRowVisible = staticCompositionLocalOf { false }

internal val LocalStageSplitLandscape = staticCompositionLocalOf { false }

internal val LocalStagePortraitFullscreen = staticCompositionLocalOf { false }

internal val LocalStageSplitHasBelowContent = staticCompositionLocalOf { false }

@Composable
internal fun BoxScope.CollapsedBarSlot(
    visible: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    if (visible) content()
}

internal data class FullscreenRotationPolicy(
    val rotateInPlace: Boolean,
    val nativeRotation: Boolean,
)

@Composable
internal fun rememberFullscreenRotationPolicy(): FullscreenRotationPolicy {
    if (!platformSupportsInPlaceFullscreenOption) {
        val androidMode = LocalAppContainer.current?.settings?.androidFullscreenMode
            ?.collectAsStateWithLifecycle()?.value
            ?: if (useNativeFullscreenRotation) AndroidFullscreenMode.SYSTEM else AndroidFullscreenMode.SEAMLESS
        return FullscreenRotationPolicy(
            rotateInPlace = false,
            nativeRotation = androidMode == AndroidFullscreenMode.SYSTEM,
        )
    }
    val mode = LocalAppContainer.current?.settings?.iosFullscreenMode
        ?.collectAsStateWithLifecycle()?.value ?: IosFullscreenMode.SMOOTH_SYSTEM
    LaunchedEffect(mode) {
        syncPlatformIosFullscreenMode(mode.id)
    }
    return when (mode) {
        IosFullscreenMode.IN_PLACE -> FullscreenRotationPolicy(
            rotateInPlace = true,
            nativeRotation = false,
        )
        IosFullscreenMode.SMOOTH_SYSTEM,
        IosFullscreenMode.DIRECT_SYSTEM,
        IosFullscreenMode.DUAL_WINDOW,
        -> FullscreenRotationPolicy(
            rotateInPlace = false,
            nativeRotation = true,
        )
    }
}

@Composable
internal fun StageScreenLockOrientationEffect(
    fullscreen: Boolean,
    screenLocked: Boolean,
    portraitStage: Boolean,
    rotatesInPlace: Boolean,
    angle: Animatable<Float, AnimationVector1D>,
    context: PlatformContext,
    onSyncLockedSide: (Int) -> Unit,
) {
    LaunchedEffect(fullscreen, screenLocked, rotatesInPlace, context) {
        if (!fullscreen || !screenLocked) return@LaunchedEffect
        val lockedOrientation = if (portraitStage) {
            PlatformOrientation.Portrait
        } else {
            currentWindowLandscapeOrientation(context)
                ?: degreesToLandscapeOrientation(angle.value)
        }
        when (lockedOrientation) {
            PlatformOrientation.LandscapeLeft -> {
                angle.snapTo(-90f)
                onSyncLockedSide(-1)
            }
            PlatformOrientation.LandscapeRight -> {
                angle.snapTo(90f)
                onSyncLockedSide(1)
            }
            else -> Unit
        }
        if (!rotatesInPlace) {
            setScreenOrientation(context, lockedOrientation)
        }
    }
}

@Composable
internal fun LandscapeFlipEffect(
    landscapeSide: Int,
    fullscreen: Boolean,
    windowLandscape: Boolean,
    portraitStage: Boolean,
    surfaceViewPlayer: Boolean,
    screenLocked: Boolean,
    rotatesInPlace: Boolean,
    nativeRotation: Boolean,
    progress: Animatable<Float, AnimationVector1D>,
    angle: Animatable<Float, AnimationVector1D>,
    reorient: Animatable<Float, AnimationVector1D>,
    context: PlatformContext,
    frameHolder: StageFrameHolder,
    onFlipSettlingChange: (target: PlatformOrientation?, settled: Boolean) -> Unit = { _, _ -> },
) {
    LaunchedEffect(
        landscapeSide,
        fullscreen,
        windowLandscape,
        portraitStage,
        surfaceViewPlayer,
        screenLocked,
        rotatesInPlace,
        nativeRotation,
    ) {
        if (screenLocked) {
            onFlipSettlingChange(null, false)
            reorient.snapTo(0f)
            return@LaunchedEffect
        }
        if (rotatesInPlace) {
            onFlipSettlingChange(null, false)
            // 竖屏窗口内原地旋转：把机身翻到另一侧时，画面跟着原路转 180°，不改窗口方向。
            if (portraitStage || !fullscreen || landscapeSide == 0 || progress.value < 0.999f) {
                reorient.snapTo(0f)
                return@LaunchedEffect
            }
            val target = sideToDegrees(landscapeSide)
            val delta = target - angle.value
            if (delta == 0f) {
                reorient.snapTo(0f)
                return@LaunchedEffect
            }
            try {
                reorient.animateTo(
                    delta,
                    tween(COLOROS_VIDEO_ROTATE_DURATION_MS, easing = ColorOSMoveEase),
                )
            } catch (e: CancellationException) {
                reorient.snapTo(0f)
                throw e
            }
            angle.snapTo(target)
            reorient.snapTo(0f)
            return@LaunchedEffect
        }
        if (nativeRotation) {
            onFlipSettlingChange(null, false)
            reorient.snapTo(0f)
            if (!portraitStage && fullscreen && landscapeSide != 0) {
                val target = sideToDegrees(landscapeSide)
                if (target != angle.value) {
                    angle.snapTo(target)
                    setScreenOrientation(context, degreesToLandscapeOrientation(target))
                }
            }
            return@LaunchedEffect
        }
        if (portraitStage || !fullscreen || !windowLandscape ||
            landscapeSide == 0 || progress.value < 0.999f
        ) {
            return@LaunchedEffect
        }
        val target = sideToDegrees(landscapeSide)
        val targetOrientation = degreesToLandscapeOrientation(target)
        val delta = target - angle.value
        if (delta == 0f) {
            onFlipSettlingChange(null, false)
            reorient.snapTo(0f)
            setScreenOrientation(context, targetOrientation)
            return@LaunchedEffect
        }
        try {
            reorient.animateTo(
                delta,
                tween(COLOROS_VIDEO_ROTATE_DURATION_MS, easing = ColorOSMoveEase),
            )
            // 动画播完后必须保持 reorient 在 ±180°，等系统窗口真正完成 180° 翻转后再归零，
            // 避免提前 snapTo(0f) 在旧方向窗口上闪回旋转前的倒置画面。
            onFlipSettlingChange(targetOrientation, false)
            angle.snapTo(target)
            setScreenOrientation(context, targetOrientation)
            awaitWindowLandscapeOrientation(
                context = context,
                target = targetOrientation,
                timeoutMs = ORIENTATION_SETTLE_TIMEOUT_MS,
            ) {
                onFlipSettlingChange(targetOrientation, true)
            }
            reorient.snapTo(0f)
            onFlipSettlingChange(null, false)
        } catch (e: CancellationException) {
            onFlipSettlingChange(null, false)
            reorient.snapTo(0f)
            throw e
        }
    }
}

@Composable
internal fun StageOrientationTransitionEffect(
    fullscreen: Boolean,
    portraitStage: Boolean,
    isWideScreen: Boolean,
    screenLocked: Boolean,
    allowLandscape: Boolean,
    orientationSensorActive: Boolean,
    rotatesInPlace: Boolean,
    nativeRotation: Boolean,
    progress: Animatable<Float, AnimationVector1D>,
    angle: Animatable<Float, AnimationVector1D>,
    frameHolder: StageFrameHolder,
    context: PlatformContext,
    windowLandscape: () -> Boolean,
    landscapeSide: () -> Int,
    sideDegrees: () -> Float,
    surfaceViewPlayer: () -> Boolean,
    onHoldSplitForPortraitChange: (Boolean) -> Unit,
    onPortraitFallbackChange: (Boolean) -> Unit = {},
    onSystemBarsVisible: (Boolean) -> Unit,
    onSyncStatusBar: () -> Unit,
) {
    val nonFullscreenOrientation = if (allowLandscape) {
        PlatformOrientation.Unspecified
    } else {
        PlatformOrientation.Portrait
    }
    val stagePortrait = fullscreen && portraitStage
    LaunchedEffect(
        fullscreen,
        stagePortrait,
        screenLocked,
        allowLandscape,
        isWideScreen,
        rotatesInPlace,
        nativeRotation,
        context,
    ) {
        if (fullscreen) onHoldSplitForPortraitChange(true)
        if (fullscreen && screenLocked) return@LaunchedEffect
        val animatePortraitExit = !fullscreen && portraitStage && !windowLandscape() && progress.value > 0.001f
        if (nativeRotation && !animatePortraitExit && (!fullscreen || !stagePortrait)) {
            if (fullscreen) {
                val alreadyLandscape = windowLandscape()
                val targetOrientation = currentWindowLandscapeOrientation(context)
                    ?.takeIf { alreadyLandscape }
                    ?: degreesToLandscapeOrientation(sideDegrees())
                angle.snapTo(if (targetOrientation == PlatformOrientation.LandscapeLeft) -90f else 90f)
                progress.snapTo(0f)
                onSystemBarsVisible(false)
                setScreenOrientation(context, targetOrientation)
                if (!alreadyLandscape) {
                    val settledLandscape = withTimeoutOrNull(PORTRAIT_FALLBACK_SETTLE_TIMEOUT_MS) {
                        snapshotFlow { windowLandscape() }.first { it }
                        true
                    } ?: false
                    if (!settledLandscape) {
                        angle.snapTo(0f)
                        progress.snapTo(1f)
                        onPortraitFallbackChange(true)
                    }
                } else {
                    onPortraitFallbackChange(false)
                }
            } else {
                angle.snapTo(0f)
                progress.snapTo(0f)
                onPortraitFallbackChange(false)
                setScreenOrientation(context, nonFullscreenOrientation)
                if (!allowLandscape && windowLandscape()) {
                    val waitMs = if (isWideScreen) LANDSCAPE_EXIT_SETTLE_CHECK_MS else ORIENTATION_SETTLE_TIMEOUT_MS
                    withTimeoutOrNull(waitMs) {
                        snapshotFlow { windowLandscape() }.first { !it }
                    }
                }
                onHoldSplitForPortraitChange(false)
                onSystemBarsVisible(true)
                onSyncStatusBar()
            }
            return@LaunchedEffect
        }
        if (fullscreen) {
            onSystemBarsVisible(false)
            if (stagePortrait) {
                if (allowLandscape && isWideScreen && windowLandscape()) {
                    val activeOrientation = currentWindowLandscapeOrientation(context)
                        ?: degreesToLandscapeOrientation(angle.value)
                    angle.snapTo(if (activeOrientation == PlatformOrientation.LandscapeLeft) -90f else 90f)
                    progress.snapTo(1f)
                    setScreenOrientation(context, activeOrientation)
                } else {
                    angle.snapTo(0f)
                    if (windowLandscape()) {
                        setScreenOrientation(context, PlatformOrientation.Portrait)
                        progress.snapTo(1f)
                        withTimeoutOrNull(ORIENTATION_SETTLE_TIMEOUT_MS) {
                            snapshotFlow { windowLandscape() }.first { !it }
                        }
                        repeat(2) { withFrameNanos { } }
                    } else if (progress.value < 0.999f) {
                        if (progress.value <= 0.001f) {
                            repeat(2) { withFrameNanos { } }
                        }
                        progress.animateTo(
                            1f,
                            tween(COLOROS_VIDEO_ROTATE_DURATION_MS, easing = ColorOSMoveEase),
                        )
                    }
                    setScreenOrientation(context, PlatformOrientation.Portrait)
                }
            } else if (!windowLandscape()) {
                angle.snapTo(sideDegrees())
                if (progress.value <= 0.001f) {
                    repeat(2) { withFrameNanos { } }
                }
                progress.animateTo(
                    1f,
                    tween(COLOROS_VIDEO_ROTATE_DURATION_MS, easing = ColorOSMoveEase),
                )
                if (!rotatesInPlace) {
                    setScreenOrientation(context, degreesToLandscapeOrientation(angle.value))
                    val settledLandscape = withTimeoutOrNull(PORTRAIT_FALLBACK_SETTLE_TIMEOUT_MS) {
                        snapshotFlow { windowLandscape() }.first { it }
                        true
                    } ?: false
                    if (!settledLandscape) {
                        angle.snapTo(0f)
                        onPortraitFallbackChange(true)
                    }
                }
            } else {
                val activeOrientation = currentWindowLandscapeOrientation(context)
                    ?: degreesToLandscapeOrientation(angle.value)
                angle.snapTo(if (activeOrientation == PlatformOrientation.LandscapeLeft) -90f else 90f)
                progress.snapTo(1f)
                onPortraitFallbackChange(false)
                setScreenOrientation(context, activeOrientation)
            }
        } else {
            if (windowLandscape()) {
                val exitAngle = when {
                    portraitStage -> 0f
                    currentWindowLandscapeOrientation(context) == PlatformOrientation.LandscapeLeft -> -90f
                    currentWindowLandscapeOrientation(context) == PlatformOrientation.LandscapeRight -> 90f
                    else -> angle.value
                }
                angle.snapTo(exitAngle)
                val exitBehavior = if (!allowLandscape) {
                    UnspecifiedExitBehavior.RETURN_TO_PORTRAIT
                } else {
                    predictUnspecifiedExitBehavior(context, landscapeSide(), orientationSensorActive)
                }
                if (exitBehavior == UnspecifiedExitBehavior.STAY_LANDSCAPE) {
                    progress.snapTo(0f)
                    setScreenOrientation(context, nonFullscreenOrientation)
                    onHoldSplitForPortraitChange(false)
                } else {
                    // C1, C4: 允许非视频横屏时，退出全屏若会切回竖屏，必须等窗口落定竖屏后再从 1f 播回半屏。
                    progress.snapTo(1f)
                    setScreenOrientation(context, nonFullscreenOrientation)
                    val waitMs = if (exitBehavior == UnspecifiedExitBehavior.RETURN_TO_PORTRAIT && !isWideScreen) {
                        ORIENTATION_SETTLE_TIMEOUT_MS
                    } else {
                        LANDSCAPE_EXIT_SETTLE_CHECK_MS
                    }
                    val settledPortrait = withTimeoutOrNull(waitMs) {
                        snapshotFlow { windowLandscape() }.first { !it }
                        true
                    } ?: false
                    if (settledPortrait) {
                        onHoldSplitForPortraitChange(false)
                        repeat(2) { withFrameNanos { } }
                    } else {
                        progress.snapTo(0f)
                        onHoldSplitForPortraitChange(false)
                    }
                }
            } else {
                onHoldSplitForPortraitChange(false)
                if (portraitStage) angle.snapTo(0f)
                setScreenOrientation(context, nonFullscreenOrientation)
            }
            var barsShown = false
            progress.animateTo(0f, tween(COLOROS_VIDEO_ROTATE_DURATION_MS, easing = ColorOSMoveEase)) {
                if (!barsShown && value <= SYSTEM_BARS_REVEAL_PROGRESS) {
                    barsShown = true
                    onSystemBarsVisible(true)
                }
            }
            onPortraitFallbackChange(false)
            if (!barsShown) onSystemBarsVisible(true)
            onSyncStatusBar()
        }
    }
}

private const val SYSTEM_BARS_REVEAL_PROGRESS = 0.5f

@Composable
internal fun StageWindowAttributesEffect(
    context: PlatformContext,
    allowLandscape: Boolean,
) {
    DisposableEffect(context, allowLandscape) {
        onDispose {
            setScreenOrientation(context, if (allowLandscape) PlatformOrientation.Unspecified else PlatformOrientation.Portrait)
        }
    }
}

private class SolidColorBackdrop(private val color: Color) : Backdrop {
    override val isCoordinatesDependent: Boolean = false
    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Int,
    ) {
        val margin = maxOf(size.width, size.height) * 2f + 256f
        drawRect(color, Offset(-margin, -margin), Size(size.width + margin * 2f, size.height + margin * 2f))
    }
}

@Stable
internal class VideoBarBackdrops(
    val detail: LayerBackdrop?,
    private val veiledDetail: Backdrop?,
    private val solid: Backdrop,
    private val blurEnabled: Boolean,
) {
    var detailScrolled by mutableStateOf(false)
    val barMaterial: Backdrop?
        get() = if (!blurEnabled) null else if (detailScrolled) veiledDetail ?: detail else solid
}

@Composable
internal fun rememberStageVideoBackdrop(
    player: BiliPlayer,
    active: Boolean,
    isPlaying: Boolean,
): LayerBackdrop {
    // Android 上 TextureView 直接参与硬件 Canvas 合成，原生 rememberLayerBackdrop() 即可实时采集视频画面，
    // 无需每 250ms 触发 textureView.bitmap 同步读回或叠加 DstOver 黑底。
    if (!useEdgeSwipeBackOverlay) {
        return rememberLayerBackdrop(backgroundColor = Color.Black)
    }
    var frame by remember(player) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(player, active, isPlaying) {
        if (!active) {
            frame = null
            return@LaunchedEffect
        }
        frame = player.captureCurrentFrame()
        if (!isPlaying) return@LaunchedEffect
        while (isActive) {
            delay(250L)
            player.captureCurrentFrame()?.let { frame = it }
        }
    }
    // 显式提供 onDraw 走两趟录制（不把实时 AVPlayerLayer 吞进离屏层）：
    // 先 drawContent()，再用 DstOver 把当前视频帧和纯黑底铺回 UIKitView 的 BlendMode.Clear 透明洞里，
    // 让弹幕/控制栏保留在前景的同时，玻璃面板采集到真实视频画面，绝不出现透明空洞或单行长条模糊。
    return rememberLayerBackdrop {
        drawContent()
        val captured = frame
        if (captured != null) {
            drawVideoFrameDstOver(captured)
        }
        drawRect(Color.Black, blendMode = BlendMode.DstOver)
    }
}

private fun DrawScope.drawVideoFrameDstOver(frame: ImageBitmap) {
    val srcW = frame.width.toFloat()
    val srcH = frame.height.toFloat()
    if (srcW <= 0f || srcH <= 0f || size.width <= 0f || size.height <= 0f) return
    val scale = min(size.width / srcW, size.height / srcH)
    val dstW = (srcW * scale).roundToInt().coerceAtLeast(1)
    val dstH = (srcH * scale).roundToInt().coerceAtLeast(1)
    val dstX = ((size.width - dstW) * 0.5f).roundToInt()
    val dstY = ((size.height - dstH) * 0.5f).roundToInt()
    drawImage(
        image = frame,
        dstOffset = IntOffset(dstX, dstY),
        dstSize = IntSize(dstW, dstH),
        blendMode = BlendMode.DstOver,
    )
}

@Composable
internal fun rememberVideoBarBackdrops(pageBg: Color): VideoBarBackdrops {
    val blurEnabled = BlurEffectsEnabled
    val detail = if (blurEnabled) rememberLayerBackdrop() else null
    val veiledDetail = rememberAppBarVeiledBackdrop(
        containerColor = pageBg,
        upstream = detail,
        scrollFraction = { 1f },
    )
    val solid = remember(pageBg) { SolidColorBackdrop(pageBg) }
    return remember(detail, veiledDetail, solid, blurEnabled) {
        VideoBarBackdrops(
            detail = detail,
            veiledDetail = veiledDetail,
            solid = solid,
            blurEnabled = blurEnabled,
        )
    }
}

@Composable
internal fun Modifier.stageCounterScale(): Modifier {
    val scaleOf = LocalStageScale.current
    return graphicsLayer {
        val s = scaleOf(size) ?: 1f
        transformOrigin = TransformOrigin.Center
        scaleX = 1f / s
        scaleY = 1f / s
    }
}

/**
 * 横竖屏应用内旋转期间保持弹幕以 1:1 屏幕字号渲染，避免退出全屏时弹幕先随舞台缩到约一半、
 * 停稳后再单帧跳大重排。过渡中点不可见时只切换一次布局尺寸，落地后与竖屏尺寸像素对齐，零跳变。
 */
@Composable
internal fun Modifier.stageDanmakuLayer(): Modifier {
    val comp = LocalStageDanmakuCompensation.current ?: return this
    val usePortrait by remember(comp) { derivedStateOf { comp.usePortraitBox() } }
    val useSplitTarget by remember(comp) { derivedStateOf { comp.useSplitTargetBox() } }
    return this
        .layout { measurable, constraints ->
            if (usePortrait && comp.portraitWidthPx > 0 && comp.portraitHeightPx > 0) {
                val targetW = comp.portraitWidthPx.coerceAtMost(constraints.maxWidth)
                val targetH = comp.portraitHeightPx.coerceAtMost(constraints.maxHeight)
                val placeable = measurable.measure(Constraints.fixed(targetW, targetH))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place((constraints.maxWidth - targetW) / 2, 0)
                }
            } else if (useSplitTarget && comp.splitTargetWidthPx > 0 && comp.splitTargetHeightPx > 0) {
                val targetW = comp.splitTargetWidthPx
                val targetH = comp.splitTargetHeightPx
                val placeable = measurable.measure(Constraints.fixed(targetW, targetH))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place((constraints.maxWidth - targetW) / 2, (constraints.maxHeight - targetH) / 2)
                }
            } else {
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    placeable.place(0, 0)
                }
            }
        }
        .graphicsLayer {
            alpha = comp.alpha()
            if (usePortrait) {
                val s = comp.currentScale()
                if (s != null && s > 0.01f) {
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    scaleX = 1f / s
                    scaleY = 1f / s
                } else {
                    transformOrigin = TransformOrigin.Center
                    scaleX = 1f
                    scaleY = 1f
                }
            } else if (useSplitTarget && comp.splitTargetWidthPx > 0 && size.width > 0f) {
                val s = (size.width / comp.splitTargetWidthPx.toFloat()).coerceIn(0.25f, 2f)
                transformOrigin = TransformOrigin.Center
                scaleX = s
                scaleY = s
            } else {
                transformOrigin = TransformOrigin.Center
                scaleX = 1f
                scaleY = 1f
            }
        }
}

internal const val DEFAULT_VIDEO_ASPECT = 16f / 9f
private const val CARD_CROSSFADE_START_PROGRESS = 0.24f

/** 跟手返回拖拽期间保持继续播放；直到拖进卡片淡入淡出交接区才暂停，若拖回取消则自动恢复。 */
@Composable
internal fun RoutePreviewCrossfadePauseEffect(
    player: BiliPlayer,
    entry: NavEntry?,
) {
    if (entry == null) return
    LaunchedEffect(player, entry) {
        var pausedByPreview = false
        snapshotFlow {
            val previewCollapse = entry.previewing && !entry.exiting && !entry.minimizingToOrb && entry.expand
            val inCrossfade = previewCollapse && entry.progress.value <= CARD_CROSSFADE_START_PROGRESS
            inCrossfade to entry.exiting
        }.distinctUntilChanged().collect { (inCrossfade, exiting) ->
            if (inCrossfade) {
                if (!pausedByPreview && player.isPlaying) {
                    pausedByPreview = true
                    player.pause()
                }
            } else if (pausedByPreview) {
                pausedByPreview = false
                if (!exiting) player.play()
            }
        }
    }
}

internal fun fitContentWidth(aspect: Float, containerW: Float, containerH: Float): Float =
    min(containerW, containerH * aspect)

/** 仅在「自动 (FIT)」模式下锁定视频原生比例；「裁剪 (ZOOM)」与「拉伸 (FILL)」需放开为铺满父容器。 */
internal fun shouldUseFitVideoSurfaceAspect(resizeMode: VideoResizeMode): Boolean =
    resizeMode == VideoResizeMode.FIT

/** 将视频渲染视图严格约束在视频自身内容比例内，避免 iOS UIKitView 把上下黑边挖洞带入退出全屏动画。 */
internal fun Modifier.fitVideoSurfaceAspect(aspect: Float): Modifier = layout { measurable, constraints ->
    val maxW = constraints.maxWidth
    val maxH = constraints.maxHeight
    val childConstraints = if (aspect > 0f &&
        maxW != Constraints.Infinity &&
        maxH != Constraints.Infinity &&
        maxW > 0 &&
        maxH > 0
    ) {
        val fitW = fitContentWidth(aspect, maxW.toFloat(), maxH.toFloat())
        val fitH = (fitW / aspect).coerceAtMost(maxH.toFloat())
        Constraints.fixed(
            width = fitW.roundToInt().coerceIn(1, maxW),
            height = fitH.roundToInt().coerceIn(1, maxH),
        )
    } else {
        Constraints.fixed(maxW.coerceAtLeast(1), maxH.coerceAtLeast(1))
    }
    val placeable = measurable.measure(childConstraints)
    layout(placeable.width, placeable.height) {
        placeable.place(0, 0)
    }
}

internal fun sideToDegrees(side: Int): Float = if (side < 0) -90f else 90f

internal fun degreesToLandscapeOrientation(degrees: Float): PlatformOrientation =
    if (degrees < 0f) PlatformOrientation.LandscapeLeft else PlatformOrientation.LandscapeRight

@Composable
internal fun rememberStableStatusBarHeightPx(): Float {
    val density = LocalDensity.current
    var stableTopPx by remember(density) { mutableFloatStateOf(0f) }
    val liveTop = maxOf(
        WindowInsets.statusBars.getTop(density),
        WindowInsets.displayCutout.getTop(density),
    ).toFloat()
    if (liveTop > stableTopPx) stableTopPx = liveTop
    return if (stableTopPx > 0f) {
        stableTopPx
    } else {
        val fallbackDp = if (useEdgeSwipeBackOverlay) 44.dp else 28.dp
        with(density) { fallbackDp.toPx() }
    }
}

@Composable
internal fun rememberStableNavBarBottomDp(): Dp {
    val density = LocalDensity.current
    var stableBottomPx by remember(density) { mutableIntStateOf(0) }
    val liveBottom = WindowInsets.navigationBars.getBottom(density)
    if (liveBottom > stableBottomPx) stableBottomPx = liveBottom
    return with(density) { stableBottomPx.toDp() }
}
