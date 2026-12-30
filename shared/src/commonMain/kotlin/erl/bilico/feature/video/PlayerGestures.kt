package erl.bilico.feature.video

import erl.bilico.platform.readScreenBrightness
import erl.bilico.platform.writeScreenBrightness
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.VideoChapter
import erl.bilico.data.settings.DoubleTapSeekSettings
import erl.bilico.data.settings.GestureSeekMode
import erl.bilico.data.settings.GestureStepSettings
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.ui.components.COUISmoothCapsuleShape
import erl.bilico.ui.components.DoubleForwardIcon
import erl.bilico.ui.components.DoubleRewindIcon
import erl.bilico.ui.components.FullscreenExitIcon
import erl.bilico.ui.components.FullscreenIcon
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.CouiHapticEffect
import io.github.suqi8.coui.kmp.utils.rememberCouiHaptic
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DragMode {
    NONE,
    SEEK,
    BRIGHTNESS,
    VOLUME,
    FULLSCREEN,
}

/** 滑动超过这个距离（dp）判定进入全屏意图。 */
private val FullscreenThresholdDp = 32.dp

/** 长按可调变速时每滑动这么多 dp 增减 0.25x。 */
private val LongPressSpeedStepDp = 28.dp

/** 长按倍速向下滑动超过这个距离（dp）即触发锁定。 */
private val SwipeDownLockThresholdDp = 44.dp

/** 双击快进/快退反馈胶囊自动淡出延迟（ms）。 */
private const val DoubleTapSeekFeedbackTimeoutMs = 800L

internal enum class DoubleTapSeekZone {
    REWIND,
    PLAY_PAUSE,
    FORWARD,
}

internal fun resolveDoubleTapSeekZone(
    tapX: Float,
    width: Float,
    enabled: Boolean,
    isLive: Boolean,
): DoubleTapSeekZone {
    if (!enabled || isLive || width <= 0f || !tapX.isFinite() || !width.isFinite()) {
        return DoubleTapSeekZone.PLAY_PAUSE
    }
    val sectionWidth = width / 4f
    return when {
        tapX < sectionWidth -> DoubleTapSeekZone.REWIND
        tapX >= sectionWidth * 3f -> DoubleTapSeekZone.FORWARD
        else -> DoubleTapSeekZone.PLAY_PAUSE
    }
}

internal fun computeDoubleTapSeekTargetMs(
    currentPositionMs: Long,
    durationMs: Long,
    zone: DoubleTapSeekZone,
    stepSeconds: Int,
): Long {
    val safePos = currentPositionMs.coerceAtLeast(0L)
    val stepMs = stepSeconds.coerceAtLeast(0) * 1000L
    val raw = when (zone) {
        DoubleTapSeekZone.REWIND -> safePos - stepMs
        DoubleTapSeekZone.FORWARD -> safePos + stepMs
        DoubleTapSeekZone.PLAY_PAUSE -> return safePos
    }
    return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
}

@Composable
internal fun PlayerGestureLayer(
    positionMs: Long,
    durationMs: Long,
    positionMsProvider: (() -> Long)? = null,
    seekEnabled: Boolean = true,
    doubleTapSeekEnabled: Boolean = false,
    doubleTapSeekSeconds: Int = DoubleTapSeekSettings.DEFAULT_SECONDS,
    longPressSpeed: LongPressSpeedController? = null,
    longPressSpeedMode: LongPressSpeedMode = LongPressSpeedMode.FIXED,
    zoomState: PlayerZoomState? = null,
    seekPreview: SeekPreviewController? = null,
    chapters: List<VideoChapter> = emptyList(),
    onSeekStart: () -> Unit = {},
    fullscreen: Boolean,
    hapticEnabled: Boolean,
    volumeBrightnessEnabled: Boolean,
    fullscreenHintEnabled: Boolean,
    stepSettings: GestureStepSettings = GestureStepSettings.Defaults,
    onTap: (Offset) -> Unit,
    onDoubleTap: () -> Unit,
    onDoubleTapSeek: ((Long) -> Unit)? = null,
    onSeek: (Long) -> Unit,
    onFullscreenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    topBadgeInset: Dp = 0.dp,
    volumeProvider: () -> Float = { 1f },
    onVolumeChange: (Float) -> Unit = {},
) {
    val density = LocalDensity.current
    val edgeGuardPx = remember(density) { with(density) { 24.dp.toPx() } }
    val haptic = rememberCouiHaptic()
    val currentVolumeProvider by rememberUpdatedState(volumeProvider)
    val currentOnVolumeChange by rememberUpdatedState(onVolumeChange)

    val currentPosition by rememberUpdatedState(positionMs)
    val currentPositionProvider by rememberUpdatedState(positionMsProvider)
    val currentDuration by rememberUpdatedState(durationMs)
    val currentSeekEnabled by rememberUpdatedState(seekEnabled)
    val currentDoubleTapSeekEnabled by rememberUpdatedState(doubleTapSeekEnabled)
    val currentDoubleTapSeekSeconds by rememberUpdatedState(doubleTapSeekSeconds)
    val currentHasLongPressSpeed by rememberUpdatedState(longPressSpeed != null)
    val currentLongPressActive by rememberUpdatedState(longPressSpeed?.active == true)
    val currentLongPressLocked by rememberUpdatedState(longPressSpeed?.locked == true)
    val currentLongPressValue by rememberUpdatedState(longPressSpeed?.speed ?: 2f)
    val currentLongPressMode by rememberUpdatedState(longPressSpeedMode)
    val currentFullscreen by rememberUpdatedState(fullscreen)
    val currentHapticEnabled by rememberUpdatedState(hapticEnabled)
    val currentVolBrightEnabled by rememberUpdatedState(volumeBrightnessEnabled)
    val currentStep by rememberUpdatedState(stepSettings.effective)
    val currentHintEnabled by rememberUpdatedState(fullscreenHintEnabled)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    val currentOnLongPress by rememberUpdatedState(longPressSpeed?.onActiveChange ?: {})
    val currentOnLongPressAdjust by rememberUpdatedState(longPressSpeed?.onAdjust ?: {})
    val currentOnLongPressLock by rememberUpdatedState(longPressSpeed?.onLockChange ?: {})
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnSeekStart by rememberUpdatedState(onSeekStart)
    val currentZoomState by rememberUpdatedState(zoomState)
    val currentOnFullscreen by rememberUpdatedState(onFullscreenChange)
    val adjustingSpeedRef = remember { booleanArrayOf(false) }
    val longPressHeldRef = remember { booleanArrayOf(false) }
    val multiTouchRef = remember { booleanArrayOf(false) }

    var dragMode by remember { mutableStateOf(DragMode.NONE) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var seekBaseMs by remember { mutableLongStateOf(0L) }
    var levelFraction by remember { mutableFloatStateOf(0f) }
    /** 亮度/音量指示框淡出期间要继续显示的图标：true = 亮度，false = 音量。 */
    var levelIsBrightness by remember { mutableStateOf(true) }
    /** 全屏手势的方向：1 上滑进全屏，-1 下滑退全屏，0 还没甩够。 */
    var fullscreenIntent by remember { mutableIntStateOf(0) }
    /** 触发切换后短暂淡入淡出的提示：true = 进入全屏，false = 退出全屏，null = 不显示。 */
    var triggeredFullscreenHint by remember { mutableStateOf<Boolean?>(null) }
    /** 淡出期间保留最后一次触发的文案与图标，避免置 null 后退场动画闪成「已退出全屏」。 */
    var lastFullscreenHintEnter by remember { mutableStateOf(true) }
    /** 双击快进/快退反馈胶囊状态：null 表示隐藏，淡出期间保留 last* 值避免闪变。 */
    var seekFeedbackZone by remember { mutableStateOf<DoubleTapSeekZone?>(null) }
    var lastSeekFeedbackZone by remember { mutableStateOf(DoubleTapSeekZone.FORWARD) }
    var seekFeedbackSeconds by remember { mutableIntStateOf(DoubleTapSeekSettings.DEFAULT_SECONDS) }
    var seekFeedbackTick by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var longPressed = false
                detectTapGestures(
                    onPress = {
                        longPressed = false
                        longPressHeldRef[0] = false
                        multiTouchRef[0] = false
                        val released = tryAwaitRelease()
                        if (currentHasLongPressSpeed && longPressed && (released || !adjustingSpeedRef[0])) {
                            longPressed = false
                            longPressHeldRef[0] = false
                            if (!currentLongPressLocked) {
                                if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                currentOnLongPress(false)
                            }
                        }
                    },
                    onTap = { offset ->
                        if (!multiTouchRef[0] && currentZoomState?.pinching != true) currentOnTap(offset)
                    },
                    onDoubleTap = { offset ->
                        if (!multiTouchRef[0] && currentZoomState?.pinching != true) {
                            val zone = resolveDoubleTapSeekZone(
                                tapX = offset.x,
                                width = size.width.toFloat(),
                                enabled = currentDoubleTapSeekEnabled && currentOnDoubleTapSeek != null,
                                isLive = !currentSeekEnabled,
                            )
                            when (zone) {
                                DoubleTapSeekZone.PLAY_PAUSE -> currentOnDoubleTap()
                                DoubleTapSeekZone.REWIND, DoubleTapSeekZone.FORWARD -> {
                                    val basePos = currentPositionProvider?.invoke() ?: currentPosition
                                    val stepSec = DoubleTapSeekSettings.normalizeSeconds(currentDoubleTapSeekSeconds)
                                    val targetMs = computeDoubleTapSeekTargetMs(
                                        currentPositionMs = basePos,
                                        durationMs = currentDuration,
                                        zone = zone,
                                        stepSeconds = stepSec,
                                    )
                                    currentOnDoubleTapSeek?.invoke(targetMs)
                                    if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                    val isSameSide = seekFeedbackZone == zone
                                    seekFeedbackSeconds = if (isSameSide) seekFeedbackSeconds + stepSec else stepSec
                                    lastSeekFeedbackZone = zone
                                    seekFeedbackZone = zone
                                    seekFeedbackTick++
                                }
                            }
                        }
                    },
                    onLongPress = {
                        if (!currentHasLongPressSpeed || multiTouchRef[0] || currentZoomState?.pinching == true) {
                            return@detectTapGestures
                        }
                        if (currentLongPressLocked) {
                            if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                            currentOnLongPress(false)
                        } else {
                            longPressed = true
                            longPressHeldRef[0] = true
                            if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                            currentOnLongPress(true)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    if (down.position.x < edgeGuardPx ||
                        down.position.x > width - edgeGuardPx ||
                        down.position.y < edgeGuardPx ||
                        down.position.y > height - edgeGuardPx
                    ) {
                        return@awaitEachGesture
                    }

                    val slop = viewConfiguration.touchSlop
                    var totalDx = 0f
                    var totalDy = 0f
                    var baseDx = 0f
                    var baseDy = 0f
                    var activeMode = DragMode.NONE
                    var startBrightness = 0.5f
                    var startVolume = 0.5f
                    var lastStep = -1
                    val maxVol = 16
                    fullscreenIntent = 0

                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) break
                        if (longPressHeldRef[0] && currentLongPressActive) {
                            if (currentLongPressMode == LongPressSpeedMode.FIXED) break
                            adjustingSpeedRef[0] = true
                            val anchorY = change.position.y
                            var didSwipeLock = false
                            try {
                                change.consume()
                                if (currentLongPressMode == LongPressSpeedMode.ADJUSTABLE) {
                                    val baseBoost = currentLongPressValue
                                    var lastTarget = baseBoost
                                    val stepPx = with(density) { LongPressSpeedStepDp.toPx() }
                                    while (true) {
                                        val nextEvent = awaitPointerEvent()
                                        val nextChange = nextEvent.changes.firstOrNull { it.id == pointerId } ?: break
                                        if (!nextChange.pressed) break
                                        nextChange.consume()
                                        val steps = ((anchorY - nextChange.position.y) / stepPx).toInt()
                                        val target = (((baseBoost + steps * 0.25f) * 4f).roundToInt() / 4f)
                                            .coerceIn(0.25f, 4f)
                                        if (target != lastTarget) {
                                            lastTarget = target
                                            currentOnLongPressAdjust(target)
                                            if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                        }
                                    }
                                } else {
                                    val lockThresholdPx = with(density) { SwipeDownLockThresholdDp.toPx() }
                                    while (true) {
                                        val nextEvent = awaitPointerEvent()
                                        val nextChange = nextEvent.changes.firstOrNull { it.id == pointerId } ?: break
                                        if (!nextChange.pressed) break
                                        nextChange.consume()
                                        if (!didSwipeLock && nextChange.position.y - anchorY >= lockThresholdPx) {
                                            didSwipeLock = true
                                            currentOnLongPressLock(true)
                                            if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                        }
                                    }
                                }
                            } finally {
                                adjustingSpeedRef[0] = false
                                longPressHeldRef[0] = false
                                if (!didSwipeLock && currentLongPressActive) {
                                    if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                    currentOnLongPress(false)
                                }
                            }
                            break
                        }
                        if (event.changes.count { it.pressed } > 1) {
                            multiTouchRef[0] = true
                            activeMode = DragMode.NONE
                            dragMode = DragMode.NONE
                            currentZoomState?.let { zoom ->
                                handlePinchZoom(event, zoom, width, height)
                            }
                            break
                        }

                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y

                        if (activeMode == DragMode.NONE) {
                            val dx = abs(totalDx)
                            val dy = abs(totalDy)
                            if (dx > slop || dy > slop) {
                                val isHorizontal = dx > dy * 1.25f
                                val isVertical = dy > dx * 1.25f
                                val leftBoundary = width / 3f
                                val rightBoundary = width * 2f / 3f

                                activeMode = when {
                                    isHorizontal -> {
                                        if (currentSeekEnabled && currentDuration > 0L) {
                                            seekBaseMs = (currentPositionProvider?.invoke() ?: currentPosition).coerceIn(0L, currentDuration)
                                            seekPreviewMs = seekBaseMs
                                            currentOnSeekStart()
                                            DragMode.SEEK
                                        } else {
                                            break
                                        }
                                    }

                                    isVertical -> {
                                        when {
                                            down.position.x < leftBoundary -> {
                                                if (!currentVolBrightEnabled) {
                                                    DragMode.NONE
                                                } else {
                                                    startBrightness = readScreenBrightness().coerceIn(0.02f, 1f)
                                                    levelFraction = startBrightness
                                                    lastStep = -1
                                                    DragMode.BRIGHTNESS
                                                }
                                            }

                                            down.position.x > rightBoundary -> {
                                                if (!currentVolBrightEnabled) {
                                                    DragMode.NONE
                                                } else {
                                                    startVolume = currentVolumeProvider().coerceIn(0f, 1f)
                                                    levelFraction = startVolume
                                                    lastStep = -1
                                                    DragMode.VOLUME
                                                }
                                            }

                                            else -> {
                                                fullscreenIntent = 0
                                                DragMode.FULLSCREEN
                                            }
                                        }
                                    }

                                    else -> DragMode.NONE
                                }

                                if (activeMode != DragMode.NONE) {
                                    dragMode = activeMode
                                    seekFeedbackZone = null
                                    if (activeMode == DragMode.BRIGHTNESS || activeMode == DragMode.VOLUME) {
                                        levelIsBrightness = activeMode == DragMode.BRIGHTNESS
                                    }
                                    // 记录基准位移，后续调节只算判定后的相对增量
                                    baseDx = totalDx
                                    baseDy = totalDy
                                    change.consume()
                                }
                            }
                        } else {
                            change.consume()
                            when (activeMode) {
                                DragMode.SEEK -> {
                                    val spanMs = when (currentStep.seekMode) {
                                        GestureSeekMode.SECONDS -> currentStep.seekSeconds * 1000L
                                        GestureSeekMode.PERCENT ->
                                            (currentDuration * currentStep.seekPercent / 100.0).toLong()
                                    }
                                    val offsetMs = (((totalDx - baseDx) / width) * spanMs).toLong()
                                    seekPreviewMs = (seekBaseMs + offsetMs).coerceIn(0L, currentDuration)
                                }

                                DragMode.BRIGHTNESS -> {
                                    val next = (startBrightness - (totalDy - baseDy) / (height * currentStep.brightnessPercent / 100f))
                                        .coerceIn(0.02f, 1f)
                                    levelFraction = next
                                    writeScreenBrightness(next)
                                    val step = (next * BrightnessSteps).roundToInt()
                                    if (step != lastStep) {
                                        lastStep = step
                                        if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                    }
                                }

                                DragMode.VOLUME -> {
                                    val next = (startVolume - (totalDy - baseDy) / (height * currentStep.volumePercent / 100f))
                                        .coerceIn(0f, 1f)
                                    levelFraction = next
                                    currentOnVolumeChange(next)
                                    val targetVol = (next * maxVol).roundToInt().coerceIn(0, maxVol)
                                    if (targetVol != lastStep) {
                                        lastStep = targetVol
                                        if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                    }
                                }

                                DragMode.FULLSCREEN -> {
                                    val travelY = totalDy - baseDy
                                    val thresholdPx = with(density) { FullscreenThresholdDp.toPx() }
                                    val nextIntent = when {
                                        travelY < -thresholdPx -> 1   // 上滑：进全屏
                                        travelY > thresholdPx -> -1  // 下滑：退全屏
                                        else -> 0
                                    }
                                    if (nextIntent != fullscreenIntent) {
                                        fullscreenIntent = nextIntent
                                        if (nextIntent != 0 && currentHapticEnabled) {
                                            haptic(CouiHapticEffect.Short)
                                        }
                                    }
                                }

                                DragMode.NONE -> Unit
                            }
                        }
                    }

                    when (activeMode) {
                        DragMode.SEEK -> if (currentDuration > 0L) currentOnSeek(seekPreviewMs)
                        DragMode.FULLSCREEN -> when (fullscreenIntent) {
                            1 -> if (!currentFullscreen) {
                                currentOnFullscreen(true)
                                if (currentHintEnabled) {
                                    lastFullscreenHintEnter = true
                                    triggeredFullscreenHint = true
                                }
                            }
                            -1 -> if (currentFullscreen) {
                                currentOnFullscreen(false)
                                if (currentHintEnabled) {
                                    lastFullscreenHintEnter = false
                                    triggeredFullscreenHint = false
                                }
                            }
                            else -> Unit
                        }

                        else -> Unit
                    }
                    dragMode = DragMode.NONE
                    fullscreenIntent = 0
                }
            },
    ) {
        LaunchedEffect(triggeredFullscreenHint) {
            if (triggeredFullscreenHint != null) {
                delay(1200)
                triggeredFullscreenHint = null
            }
        }
        LaunchedEffect(seekFeedbackTick) {
            if (seekFeedbackTick > 0) {
                delay(DoubleTapSeekFeedbackTimeoutMs)
                seekFeedbackZone = null
            }
        }

        if (longPressSpeed?.active == true) {
            LongPressSpeedBadge(
                speed = longPressSpeed.speed,
                mode = longPressSpeedMode,
                locked = longPressSpeed.locked,
                onUnlock = { longPressSpeed.onActiveChange(false) },
                topInset = topBadgeInset,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        when (dragMode) {
            DragMode.SEEK -> {
                val deltaSec = (seekPreviewMs - seekBaseMs) / 1000
                val cardModifier = if (seekPreview?.shot != null) {
                    Modifier.align(Alignment.Center).width(if (currentFullscreen) 176.dp else 144.dp)
                } else {
                    Modifier.align(Alignment.Center)
                }
                SeekPreviewCard(
                    positionMs = seekPreviewMs,
                    durationMs = durationMs,
                    preview = seekPreview,
                    chapters = chapters,
                    deltaSec = deltaSec,
                    compact = !currentFullscreen,
                    modifier = cardModifier,
                )
            }

            else -> Unit
        }

        // 亮度贴左 1/3，音量贴右 1/3，各自居中显示。
        // 用常驻的 AnimatedVisibility 承载淡入淡出：拖动结束后 dragMode 立刻变 NONE，
        // 但指示框要保留到淡出动画播完，所以不能直接挂在 when(dragMode) 分支上。
        AnimatedVisibility(
            visible = dragMode == DragMode.BRIGHTNESS || dragMode == DragMode.VOLUME,
            enter = fadeIn(tween(durationMillis = 140, easing = LinearOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 220, easing = FastOutLinearInEasing)),
            modifier = Modifier.fillMaxSize(),
        ) {
            val isBrightness = levelIsBrightness
            val isLandscapeWindow = LocalScreenConfig.current.isLandscape
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.333f)
                        .align(if (isBrightness) Alignment.CenterStart else Alignment.CenterEnd),
                    contentAlignment = Alignment.Center,
                ) {
                    LevelIndicator(
                        isBrightness = isBrightness,
                        fraction = levelFraction,
                        isFullscreen = currentFullscreen,
                        isLandscapeWindow = isLandscapeWindow,
                    )
                }
            }
        }

        // 仅在成功触发进入/退出全屏后短暂淡入淡出，拖动过程中保持画面干净无遮挡
        // 外层和播放器一样大，用来抵消转屏动画的缩放：提示跟着视频转，但大小不变。
        val layoutDirection = LocalLayoutDirection.current
        val cutoutLeftPx = WindowInsets.displayCutout.getLeft(density, layoutDirection)
        val cutoutRightPx = WindowInsets.displayCutout.getRight(density, layoutDirection)
        val safeLeftPx = WindowInsets.safeDrawing.getLeft(density, layoutDirection)
        val safeRightPx = WindowInsets.safeDrawing.getRight(density, layoutDirection)
        val leftInsetDp = with(density) { maxOf(cutoutLeftPx, safeLeftPx).toDp() }
        val rightInsetDp = with(density) { maxOf(cutoutRightPx, safeRightPx).toDp() }
        val seekBaseEdgePad = if (currentFullscreen) 40.dp else 16.dp
        val seekStartPad = if (layoutDirection == LayoutDirection.Ltr) {
            maxOf(seekBaseEdgePad, leftInsetDp + 16.dp)
        } else {
            maxOf(seekBaseEdgePad, rightInsetDp + 16.dp)
        }
        val seekEndPad = if (layoutDirection == LayoutDirection.Ltr) {
            maxOf(seekBaseEdgePad, rightInsetDp + 16.dp)
        } else {
            maxOf(seekBaseEdgePad, leftInsetDp + 16.dp)
        }
        Box(Modifier.fillMaxSize().stageCounterScale()) {
            AnimatedVisibility(
                visible = seekFeedbackZone != null,
                enter = fadeIn(tween(durationMillis = 120, easing = LinearOutSlowInEasing)),
                exit = fadeOut(tween(durationMillis = 220, easing = FastOutLinearInEasing)),
                modifier = Modifier
                    .align(
                        if (lastSeekFeedbackZone == DoubleTapSeekZone.FORWARD) {
                            Alignment.CenterEnd
                        } else {
                            Alignment.CenterStart
                        },
                    )
                    .padding(start = seekStartPad, end = seekEndPad),
            ) {
                DoubleTapSeekIndicator(
                    forward = lastSeekFeedbackZone == DoubleTapSeekZone.FORWARD,
                    seconds = seekFeedbackSeconds,
                )
            }
            AnimatedVisibility(
                visible = triggeredFullscreenHint != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                val isEnter = lastFullscreenHintEnter
                val icon = if (isEnter) FullscreenIcon else FullscreenExitIcon
                val text = if (isEnter) "已进入全屏" else "已退出全屏"
                Column(
                    modifier = Modifier
                        .clip(SquircleShape(16.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = Color.White,
                    )
                    Text(
                        text = text,
                        style = COUITheme.textStyles.footnote1,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun DoubleTapSeekIndicator(
    forward: Boolean,
    seconds: Int,
    modifier: Modifier = Modifier,
) {
    val label = if (forward) "快进 $seconds 秒" else "快退 $seconds 秒"
    val icon = if (forward) DoubleForwardIcon else DoubleRewindIcon
    Row(
        modifier = modifier
            .clip(COUISmoothCapsuleShape)
            .background(Color(0xC8141416))
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), COUISmoothCapsuleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!forward) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = Color.White,
            )
        }
        Text(
            text = label,
            style = COUITheme.textStyles.footnote1.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
        )
        if (forward) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = Color.White,
            )
        }
    }
}

