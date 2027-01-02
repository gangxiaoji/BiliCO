package erl.bilico.feature.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.settings.StatusBarPillSettings
import erl.bilico.data.util.isPortraitVideoAspect
import erl.bilico.di.LocalAppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.PlatformOrientation
import erl.bilico.platform.WideScreenMinWidthDp
import erl.bilico.platform.currentWindowLandscapeOrientation
import erl.bilico.platform.notifyPlatformStageOrientationCommitted
import erl.bilico.platform.platformSupportsInPlaceFullscreenOption
import io.github.suqi8.coui.kmp.basic.ListDetailViewDefaults
import io.github.suqi8.coui.kmp.squircle.SquircleDefaults
import io.github.suqi8.coui.kmp.squircle.addSquircleRect
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.CouiSystemBarsEffect
import erl.bilico.player.LocalPlayerSurfaceAlpha
import erl.bilico.player.LocalStageRotateZ
import erl.bilico.player.LocalStageVideoScale
import erl.bilico.ui.LocalNavEntry
import erl.bilico.ui.LocalNavState
import erl.bilico.ui.LocalRouteIsTop
import erl.bilico.ui.LocalActiveDivisionGap
import erl.bilico.ui.pageContainerColor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun VideoFullscreenStage(
    fullscreen: Boolean,
    landscapeSide: Int,
    inPipMode: Boolean,
    darkMode: Int,
    playerContent: @Composable BoxScope.() -> Unit,
    detailContent: @Composable BoxScope.() -> Unit,
    splitBelowContent: (@Composable BoxScope.() -> Unit)? = null,
    portraitOverlay: @Composable BoxScope.() -> Unit = {},
    portraitCollapsedBar: @Composable BoxScope.() -> Unit = {},
    onExitFullscreen: () -> Unit = {},
    portraitResizable: Boolean = false,
    playing: Boolean = false,
    canExpand: () -> Boolean = { true },
    videoAspect: Float = 0f,
    surfaceViewPlayer: Boolean = false,
    screenLocked: Boolean = false,
    onScreenLockedChange: ((Boolean) -> Unit)? = null,
    freezeDetailHeight: Boolean = true,
) {
    val context = LocalPlatformContext.current
    val screenConfig = LocalScreenConfig.current
    val activeDivisionGap = LocalActiveDivisionGap.current
    val windowLandscape = screenConfig.isLandscape
    val currentWindowLandscape by rememberUpdatedState(windowLandscape)
    val currentLandscapeSide by rememberUpdatedState(landscapeSide)

    val rotationPolicy = rememberFullscreenRotationPolicy()
    val rotatesInPlace = rotationPolicy.rotateInPlace
    val nativeRotation = rotationPolicy.nativeRotation
    val currentNativeRotation by rememberUpdatedState(nativeRotation)
    val aspect = if (videoAspect > 0f) videoAspect else DEFAULT_VIDEO_ASPECT
    val animatedStageAspect = remember { Animatable(aspect) }
    LaunchedEffect(aspect) {
        if (kotlin.math.abs(animatedStageAspect.targetValue - aspect) > 0.001f) {
            animatedStageAspect.animateTo(
                targetValue = aspect,
                animationSpec = tween(durationMillis = 280, easing = ColorOSMoveEase),
            )
        }
    }
    val wantFullSplitHeight = splitBelowContent == null
    val splitFullHeightFraction = remember { Animatable(if (wantFullSplitHeight) 1f else 0f) }
    LaunchedEffect(wantFullSplitHeight) {
        val target = if (wantFullSplitHeight) 1f else 0f
        if (kotlin.math.abs(splitFullHeightFraction.targetValue - target) > 0.001f) {
            splitFullHeightFraction.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 280, easing = ColorOSMoveEase),
            )
        }
    }
    val settings = LocalAppContainer.current?.settings
    val portraitFullscreenOnly = settings?.portraitFullscreen?.collectAsStateWithLifecycle()?.value ?: false
    var portraitFallbackFullscreen by remember { mutableStateOf(false) }
    LaunchedEffect(windowLandscape) {
        if (windowLandscape) portraitFallbackFullscreen = false
    }
    // 原地旋转时窗口一直是竖屏，竖屏视频、开启「竖屏全屏」或平板系统拦截横屏兜底时统一走竖屏舞台。
    val portraitStage = resolvePortraitStage(
        videoAspect = videoAspect,
        inLandscapeFullscreen = (fullscreen && (windowLandscape || !nativeRotation)) || (!fullscreen && windowLandscape),
        portraitFullscreenOnly = portraitFullscreenOnly,
        windowLandscape = windowLandscape,
    ) || (portraitFallbackFullscreen && !windowLandscape)
    // 原地旋转的平台上视频层不是 Compose 绘制的（iOS UIKitView），不能当成 SurfaceView 冻结画面。
    val stageSurfaceViewPlayer = surfaceViewPlayer && !rotatesInPlace && !platformSupportsInPlaceFullscreenOption
    val currentPortraitStage by rememberUpdatedState(portraitStage)
    val currentAspect by rememberUpdatedState(aspect)
    val currentSurfaceViewPlayer by rememberUpdatedState(stageSurfaceViewPlayer)

    val portraitVideoAutoExpand = settings?.portraitVideoAutoExpand?.collectAsStateWithLifecycle()?.value ?: false
    val currentPortraitVideoAutoExpand by rememberUpdatedState(portraitVideoAutoExpand)

    val slotMetrics = remember { FloatArray(2) }
    val slotFloor = remember { FloatArray(1) }
    val slotHeight = remember { mutableFloatStateOf(0f) }
    var slotDragged by remember { mutableStateOf(false) }
    var lastKnownPortrait by remember { mutableStateOf<Boolean?>(null) }
    val knownPortrait = if (videoAspect > 0f) isPortraitVideoAspect(videoAspect) else null
    LaunchedEffect(aspect, portraitVideoAutoExpand) {
        val orientationChanged = knownPortrait != null && lastKnownPortrait != null && knownPortrait != lastKnownPortrait
        if (knownPortrait != null) lastKnownPortrait = knownPortrait
        if (orientationChanged && portraitVideoAutoExpand) {
            slotDragged = false
            slotHeight.floatValue = 0f
        } else if (!slotDragged) {
            slotHeight.floatValue = 0f
        }
    }
    val minSlotPx = with(LocalDensity.current) { CollapsedBarHeight.toPx() }
    val barFadePx = with(LocalDensity.current) { 56.dp.toPx() }
    val barFading by remember {
        derivedStateOf {
            val h = slotHeight.floatValue
            h > 0f && h < minSlotPx + barFadePx
        }
    }
    val collapseAlpha: () -> Float = {
        if (!portraitResizable || slotHeight.floatValue <= 0f) {
            0f
        } else {
            ((minSlotPx + barFadePx - slotHeight.floatValue) / barFadePx).coerceIn(0f, 1f)
        }
    }

    var preferredSide by remember { mutableIntStateOf(currentLandscapeSide(context)) }
    if (!screenLocked && landscapeSide != 0) preferredSide = landscapeSide

    val progress = remember { Animatable(if (fullscreen) 1f else 0f) }
    val angle = remember { Animatable(sideToDegrees(preferredSide)) }
    val reorient = remember { Animatable(0f) }
    var pendingFlipTarget by remember { mutableStateOf<PlatformOrientation?>(null) }
    var pendingFlipSettled by remember { mutableStateOf(false) }
    val frameHolder = rememberStageFrameHolder()
    val currentOnScreenLockedChange by rememberUpdatedState(onScreenLockedChange)

    val rawAllowLandscape = settings?.allowLandscape?.collectAsStateWithLifecycle()?.value ?: false
    val foldableMode = settings?.foldableMode?.collectAsStateWithLifecycle()?.value ?: false
    val isWideScreen = screenConfig.maxScreenWidthDp >= WideScreenMinWidthDp
    val allowLandscape = resolveEffectiveAllowLandscape(
        rawAllowLandscape = rawAllowLandscape,
        foldableMode = foldableMode,
        isWideScreen = isWideScreen,
    )
    val orientationSensorActive = (settings?.autoRotateMode?.collectAsStateWithLifecycle()?.value ?: 0) > 0
    StageWindowAttributesEffect(context, allowLandscape)
    StagePlatformWindowAttributesEffect(seamlessRotation = !nativeRotation && !rotatesInPlace)

    var holdSplitForPortrait by remember { mutableStateOf(fullscreen) }
    val currentHoldSplitForPortrait by rememberUpdatedState(holdSplitForPortrait)
    val splitCapableAllowLandscape = allowLandscape || (isWideScreen && windowLandscape && !holdSplitForPortrait)

    // 横屏分栏 ↔ 全屏：视频从左侧分栏宽度向右铺满，退出时反向收回。
    val landscapeExpand = rememberLandscapeExpand(
        fullscreen = fullscreen,
        windowLandscape = windowLandscape,
        allowLandscape = splitCapableAllowLandscape,
        holdSplitForPortrait = holdSplitForPortrait,
    )

    val isTop = LocalRouteIsTop.current
    val nav = LocalNavState.current
    val navEntry = LocalNavEntry.current
    val currentFullscreen by rememberUpdatedState(fullscreen)
    var stageBarsVisible by remember { mutableStateOf(true) }
    CouiSystemBarsEffect(
        darkStatusBarIcons = false,
        darkNavigationBarIcons = false,
        statusBarVisible = false,
        navigationBarVisible = false,
        active = { !stageBarsVisible && isTop && navEntry?.exiting != true },
    )
    LaunchedEffect(navEntry, minSlotPx) {
        if (navEntry == null) return@LaunchedEffect
        snapshotFlow { slotHeight.floatValue > 0f && slotHeight.floatValue <= minSlotPx + 0.5f }
            .distinctUntilChanged()
            .collect { collapsed -> navEntry.collapsedBarVisible = collapsed }
    }

    StageScreenLockOrientationEffect(
        fullscreen = fullscreen,
        screenLocked = screenLocked,
        portraitStage = portraitStage,
        rotatesInPlace = rotatesInPlace,
        angle = angle,
        context = context,
        onSyncLockedSide = { preferredSide = it },
    )

    StageOrientationTransitionEffect(
        fullscreen = fullscreen,
        portraitStage = portraitStage,
        isWideScreen = isWideScreen,
        screenLocked = screenLocked,
        allowLandscape = allowLandscape,
        orientationSensorActive = orientationSensorActive,
        rotatesInPlace = rotatesInPlace,
        nativeRotation = nativeRotation,
        progress = progress,
        angle = angle,
        frameHolder = frameHolder,
        context = context,
        windowLandscape = { currentWindowLandscape },
        landscapeSide = { currentLandscapeSide },
        sideDegrees = { sideToDegrees(preferredSide) },
        surfaceViewPlayer = { currentSurfaceViewPlayer },
        onHoldSplitForPortraitChange = { holdSplitForPortrait = it },
        onPortraitFallbackChange = { portraitFallbackFullscreen = it },
        onSystemBarsVisible = { stageBarsVisible = it },
        onSyncStatusBar = { nav?.requestStatusBarSync() },
    )

    LandscapeFlipEffect(
        landscapeSide = landscapeSide,
        fullscreen = fullscreen,
        windowLandscape = windowLandscape,
        portraitStage = portraitStage,
        surfaceViewPlayer = stageSurfaceViewPlayer,
        screenLocked = screenLocked,
        rotatesInPlace = rotatesInPlace,
        nativeRotation = nativeRotation,
        progress = progress,
        angle = angle,
        reorient = reorient,
        context = context,
        frameHolder = frameHolder,
        onFlipSettlingChange = { target, settled ->
            pendingFlipTarget = target
            pendingFlipSettled = settled
        },
    )

    LaunchedEffect(fullscreen, windowLandscape) {
        if (fullscreen && windowLandscape) {
            stageBarsVisible = false
        }
    }

    val currentOnExitFullscreen by rememberUpdatedState(onExitFullscreen)
    val currentAllowLandscape by rememberUpdatedState(splitCapableAllowLandscape)
    val inStage by remember(portraitStage, windowLandscape, nativeRotation) {
        derivedStateOf {
            if (nativeRotation && !portraitStage) {
                currentFullscreen && windowLandscape
            } else {
                currentFullscreen || progress.value > 0.0005f
            }
        }
    }
    val landscapeSplitCapable by remember(windowLandscape) {
        derivedStateOf { currentAllowLandscape && currentWindowLandscape }
    }
    val splitLandscape by remember(windowLandscape) {
        derivedStateOf {
            when {
                !landscapeSplitCapable -> false
                currentFullscreen -> landscapeExpand.value < 0.9995f
                currentHoldSplitForPortrait -> false
                else -> !inStage || landscapeExpand.value > 0.0005f
            }
        }
    }
    var landscapeSplitSeen by remember { mutableStateOf(splitLandscape) }
    LaunchedEffect(windowLandscape, splitLandscape) {
        landscapeSplitSeen = if (!windowLandscape) false else (landscapeSplitSeen || splitLandscape)
    }
    val detailSplitLandscape by remember(windowLandscape) {
        derivedStateOf { currentWindowLandscape && (splitLandscape || landscapeSplitSeen) }
    }
    var pendingReturnHome by remember { mutableStateOf(false) }
    LaunchedEffect(pendingReturnHome, fullscreen, windowLandscape, inStage, splitCapableAllowLandscape) {
        if (pendingReturnHome && !fullscreen && !inStage && (!windowLandscape || splitCapableAllowLandscape)) {
            pendingReturnHome = false
            nav?.popToMain()
        }
    }
    val returnHome: () -> Unit = {
        if (fullscreen || inStage || (windowLandscape && !splitCapableAllowLandscape)) {
            pendingReturnHome = true
            if (fullscreen) currentOnExitFullscreen()
        } else {
            nav?.popToMain()
        }
    }

    if (inPipMode) {
        Box(Modifier.fillMaxSize().background(Color.Black), content = playerContent)
        return
    }

    val pageSurface = pageContainerColor()
    val splitDividerColor = COUITheme.colorScheme.dividerLine
    val rawAccent = COUITheme.colorScheme.primary
    // C8: 浅色模式横屏分栏下左侧黑底播放器要求白色状态栏图标，右侧浅色详情区顶部用强调色胶囊垫底确保 WiFi/电量图标清晰。
    val splitStatusBarAccent = resolveSplitStatusBarAccent(rawAccent)
    val statusBarPill by (settings?.statusBarPill?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(StatusBarPillSettings()) })
    val statusBarPillPath = remember { Path() }
    val statusBarPillSize = remember { FloatArray(3) }
    val statusBarPx = rememberStableStatusBarHeightPx()
    val stageTopInsetPx = if (foldableMode && !windowLandscape && isWideScreen) {
        with(LocalDensity.current) { 54.dp.toPx() }
    } else {
        statusBarPx
    }
    var portraitWidth by remember { mutableIntStateOf(0) }
    var portraitHeight by remember { mutableIntStateOf(0) }
    var splitPlayerWidthPx by remember { mutableIntStateOf(0) }
    var splitDetailLeftPx by remember { mutableIntStateOf(0) }
    var splitPlayerHeightPx by remember { mutableIntStateOf(0) }
    val stageBox = remember { IntArray(2) }
    val liveStageLandscape = remember { BooleanArray(1) }
    var liveStageLandscapeState by remember { mutableStateOf(windowLandscape) }
    val currentLandscapeForLayer by rememberUpdatedState(windowLandscape)
    val isStageLandscapeNow: () -> Boolean = remember {
        if (platformSupportsInPlaceFullscreenOption) {
            {
                liveStageLandscapeState
                liveStageLandscape[0]
            }
        } else {
            {
                liveStageLandscapeState
                currentLandscapeForLayer || liveStageLandscape[0]
            }
        }
    }
    LaunchedEffect(liveStageLandscapeState) {
        if (platformSupportsInPlaceFullscreenOption) {
            repeat(2) { withFrameNanos { } }
            notifyPlatformStageOrientationCommitted(liveStageLandscapeState)
        }
    }
    val currentCanExpand by rememberUpdatedState(canExpand)

    val collapseScroll = remember(minSlotPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (currentLandscapeForLayer) return Offset.Zero
                if (source != NestedScrollSource.UserInput &&
                    source != NestedScrollSource.SideEffect
                ) {
                    return Offset.Zero
                }
                val full = slotMetrics[0]
                val floor = slotFloor[0].takeIf { it > 0f } ?: minSlotPx
                val dy = available.y
                if (dy == 0f || full <= floor) return Offset.Zero
                val current = slotMetrics[1].takeIf { it > 0f } ?: full
                if (dy > 0f && current >= full - 0.5f) return Offset.Zero
                if (dy > 0f && !currentCanExpand()) return Offset.Zero
                val next = (current + dy).coerceIn(floor, full)
                if (next == current) return Offset.Zero
                slotHeight.floatValue = next
                slotDragged = true
                return Offset(0f, next - current)
            }
        }
    }

    val stageScale: (Size) -> Float? = remember {
        { size ->
            val stageW = stageBox[0]
            val stageH = stageBox[1]
            val measured = stageW > 0 &&
                size.width.roundToInt() == stageW &&
                size.height.roundToInt() == stageH
            when {
                currentSurfaceViewPlayer && !frameHolder.frozen -> null
                !measured || isStageLandscapeNow() || (currentNativeRotation && !currentPortraitStage) -> null
                currentPortraitStage -> {
                    val portW = stageW.toFloat()
                    val slotW = fitContentWidth(currentAspect, portW, slotMetrics[1])
                    val fullW = fitContentWidth(currentAspect, size.width, size.height)
                    val from = (slotW / fullW.coerceAtLeast(1f)).coerceAtLeast(0.01f)
                    lerp(from, 1f, progress.value)
                }
                else -> {
                    val portW = size.height
                    val portH = size.width
                    val videoH = slotMetrics[1].takeIf { it > 0f }
                        ?: min(portW * 9f / 16f, portH * 0.7f)
                    val slotContentW = fitContentWidth(currentAspect, portW, videoH)
                    val fullContentW = fitContentWidth(currentAspect, portH, portW)
                    val from = (slotContentW / fullContentW.coerceAtLeast(1f)).coerceAtLeast(0.01f)
                    lerp(from, 1f, progress.value).coerceAtLeast(0.01f)
                }
            }
        }
    }

    val effectiveReorient: () -> Float = remember(context) {
        {
            val flipTarget = pendingFlipTarget
            when {
                flipTarget != null &&
                    (pendingFlipSettled || currentWindowLandscapeOrientation(context) == flipTarget) -> 0f
                else -> reorient.value
            }
        }
    }

    // 原生视频层（iOS UIKitView）不参与 Compose 绘制，需要读出同一个角度自己跟着舞台转。
    val stageRotateZ: () -> Float = remember {
        {
            when {
                isStageLandscapeNow() || currentPortraitStage -> 0f
                currentNativeRotation && !currentPortraitStage -> 0f
                currentSurfaceViewPlayer && !frameHolder.frozen -> 0f
                else -> progress.value * angle.value + effectiveReorient()
            }
        }
    }
    val stageVideoScale: () -> Float = remember {
        {
            val stageW = stageBox[0]
            val stageH = stageBox[1]
            if (stageW > 0 && stageH > 0) {
                stageScale(Size(stageW.toFloat(), stageH.toFloat())) ?: 1f
            } else {
                1f
            }
        }
    }

    val currentFreezeDetailHeight by rememberUpdatedState(freezeDetailHeight)
    val currentPlaying by rememberUpdatedState(playing)
    val currentPortraitResizable by rememberUpdatedState(portraitResizable)
    val danmakuCompensation = remember {
        StageDanmakuCompensation(
            activeProvider = {
                !currentNativeRotation &&
                    !currentPortraitStage &&
                    !isStageLandscapeNow() &&
                    (!currentSurfaceViewPlayer || frameHolder.frozen) &&
                    (currentFullscreen || progress.value > 0.0005f)
            },
            fullscreenProvider = { currentFullscreen },
            progressProvider = { progress.value },
            scaleProvider = {
                val stageW = stageBox[0]
                val stageH = stageBox[1]
                if (stageW > 0 && stageH > 0) stageScale(Size(stageW.toFloat(), stageH.toFloat())) else null
            },
            splitTransitionActiveProvider = {
                landscapeSplitCapable && (landscapeExpand.isRunning || landscapeExpand.value in 0.001f..0.999f)
            },
        )
    }
    val subtitleCompensation = remember {
        StageSubtitleCompensation(
            inStageProvider = { inStage || currentLandscapeForLayer },
            activeProvider = {
                when {
                    currentLandscapeForLayer && currentAllowLandscape -> true
                    currentLandscapeForLayer ->
                        currentFullscreen || currentHoldSplitForPortrait || progress.value > 0.0005f || currentNativeRotation
                    currentNativeRotation && !currentPortraitStage -> false
                    (!currentSurfaceViewPlayer || frameHolder.frozen) &&
                        (currentFullscreen || progress.value > 0.0005f) -> true
                    else -> false
                }
            },
            progressProvider = {
                when {
                    currentLandscapeForLayer && currentAllowLandscape -> {
                        if (currentHoldSplitForPortrait) 1f else landscapeExpand.value.coerceIn(0f, 1f)
                    }
                    currentLandscapeForLayer ->
                        if (currentFullscreen || currentHoldSplitForPortrait || progress.value > 0.0005f || currentNativeRotation) 1f else 0f
                    currentNativeRotation && !currentPortraitStage -> if (currentFullscreen) 1f else 0f
                    else -> progress.value.coerceIn(0f, 1f)
                }
            },
            scaleProvider = {
                val stageW = stageBox[0]
                val stageH = stageBox[1]
                if (stageW > 0 && stageH > 0) stageScale(Size(stageW.toFloat(), stageH.toFloat())) else null
            },
            trimYProvider = {
                val stageW = stageBox[0]
                val stageH = stageBox[1]
                val s = if (stageW > 0 && stageH > 0) stageScale(Size(stageW.toFloat(), stageH.toFloat())) else null
                when {
                    s == null || currentLandscapeForLayer -> 0f
                    currentPortraitStage -> {
                        val h = stageH.toFloat()
                        val slotH = slotMetrics[1]
                        if (slotH <= 0f) {
                            0f
                        } else {
                            val visibleLocalH = lerp((slotH / s).coerceAtMost(h), h, progress.value)
                            ((h - visibleLocalH) * 0.5f).coerceAtLeast(0f)
                        }
                    }
                    else -> {
                        val portW = stageH.toFloat()
                        val portH = stageW.toFloat()
                        val videoH = slotMetrics[1].takeIf { it > 0f } ?: min(portW * 9f / 16f, portH * 0.7f)
                        val visibleLocalH = lerp((videoH / s).coerceAtMost(portW), portW, progress.value)
                        ((portW - visibleLocalH) * 0.5f).coerceAtLeast(0f)
                    }
                }
            },
        )
    }
    val detailBottomShiftPx: () -> Float = remember(minSlotPx) {
        {
            if (!currentPortraitResizable || !currentFreezeDetailHeight || currentLandscapeForLayer) {
                0f
            } else {
                computeDetailBottomShiftPx(
                    portraitWidth,
                    portraitHeight,
                    currentAspect,
                    minSlotPx,
                    currentPlaying,
                    slotHeight.floatValue,
                    currentPortraitVideoAutoExpand,
                )
            }
        }
    }

    Layout(
        content = {
            // 0: 简介 / 评论。视频未折叠时裁剪掉视频槽位背后的绘制，防止评论/卡片与 UIKitView 视频抢顶层，也避免浅色底透出播放器边缘。
            Box(
                modifier = Modifier
                    .graphicsLayer {}
                    .nestedScroll(collapseScroll)
                    .drawWithContent {
                        if (splitLandscape) {
                            drawRect(pageSurface)
                            drawContent()
                            drawRect(
                                color = splitDividerColor,
                                topLeft = Offset.Zero,
                                size = Size(
                                    ListDetailViewDefaults.DividerWidth.toPx().coerceAtLeast(1f),
                                    size.height,
                                ),
                            )
                            if (pageSurface.luminance() >= 0.5f && statusBarPx > 0f) {
                                drawSplitStatusBarPill(
                                    pill = statusBarPill,
                                    statusBarPx = statusBarPx,
                                    color = splitStatusBarAccent,
                                    pathCache = statusBarPillPath,
                                    sizeCache = statusBarPillSize,
                                )
                            }
                        } else if (!windowLandscape && progress.value < 0.9995f) {
                            val hideTop = if (portraitResizable && collapseAlpha() <= 0.001f) {
                                val currentVideoH = slotHeight.floatValue.takeIf { it > 0f } ?: slotMetrics[1]
                                val currentDetailTop = (currentVideoH - minSlotPx).roundToInt().coerceAtLeast(0)
                                (stageTopInsetPx + currentVideoH - currentDetailTop).coerceIn(0f, size.height)
                            } else {
                                0f
                            }
                            if (hideTop > 0f) {
                                clipRect(left = 0f, top = hideTop, right = size.width, bottom = size.height) {
                                    drawRect(pageSurface)
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                drawRect(pageSurface)
                                drawContent()
                            }
                        }
                    },
                content = {
                    CompositionLocalProvider(
                        LocalDetailBottomShiftPx provides detailBottomShiftPx,
                        LocalDetailTopRowVisible provides barFading,
                        LocalStageSplitLandscape provides detailSplitLandscape,
                    ) {
                        detailContent()
                    }
                },
            )

            // 1: 横屏分栏左侧视频下方简介区（画在播放器之下，全屏扩展或切为全高布局时平滑淡出覆盖）。
            Box(
                modifier = Modifier
                    .drawWithContent {
                        if (splitLandscape) {
                            drawRect(pageSurface)
                            drawContent()
                        }
                    }
                    .clipToBounds()
                    .graphicsLayer {
                        alpha = if (splitBelowContent == null) {
                            (1f - splitFullHeightFraction.value).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                    },
                content = {
                    if (detailSplitLandscape && splitBelowContent != null) {
                        CompositionLocalProvider(LocalStageSplitLandscape provides true) {
                            splitBelowContent()
                        }
                    }
                },
            )

            // 2: 竖屏视频槽 + 全屏渐黑遮罩
            StageScrimLayer(
                splitLandscape = splitLandscape,
                windowLandscape = windowLandscape,
                progress = { progress.value },
                portraitResizable = portraitResizable,
                collapseAlpha = collapseAlpha,
                slotHeightPx = { slotHeight.floatValue.takeIf { it > 0f } ?: slotMetrics[1] },
                statusBarPx = stageTopInsetPx,
            )

            // 3: 播放器
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val constrained = if (splitLandscape && constraints.minWidth == 0 && splitPlayerWidthPx > 0) {
                            val maxW = constraints.maxWidth.coerceAtLeast(1)
                            val maxH = constraints.maxHeight.coerceAtLeast(1)
                            val expand = if (landscapeSplitCapable) landscapeExpand.value else 0f
                            val targetSplitH = if (splitPlayerHeightPx > 0) {
                                splitPlayerHeightPx.coerceIn(1, maxH)
                            } else {
                                maxH
                            }
                            val expandW = if (expand <= 0.001f) {
                                splitPlayerWidthPx.coerceIn(1, maxW)
                            } else {
                                lerp(splitPlayerWidthPx.toFloat(), maxW.toFloat(), expand)
                                    .roundToInt()
                                    .coerceIn(1, maxW)
                            }
                            val expandH = if (expand <= 0.001f || targetSplitH == maxH) {
                                targetSplitH
                            } else {
                                lerp(targetSplitH.toFloat(), maxH.toFloat(), expand)
                                    .roundToInt()
                                    .coerceIn(1, maxH)
                            }
                            Constraints.fixed(expandW, expandH)
                        } else {
                            constraints
                        }
                        val placeable = measurable.measure(constrained)
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
                    .graphicsLayer {
                        val s = stageScale(size)
                        val stageLandscape = isStageLandscapeNow()
                        val portraitStageFullscreen = inStage && currentPortraitStage
                        if (s == null) {
                            transformOrigin = TransformOrigin.Center
                            translationX = 0f
                            translationY = if (stageLandscape || portraitStageFullscreen) 0f else stageTopInsetPx
                            scaleX = 1f
                            scaleY = 1f
                            rotationZ = if (stageLandscape &&
                                (!currentSurfaceViewPlayer || frameHolder.frozen)
                            ) {
                                effectiveReorient()
                            } else {
                                0f
                            }
                            alpha = if (!stageLandscape && !portraitStageFullscreen && portraitResizable) {
                                (1f - collapseAlpha()).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                            clip = (!stageLandscape && !portraitStageFullscreen) || splitLandscape
                        } else if (currentPortraitStage) {
                            val portH = stageBox[1].toFloat()
                            val slotH = slotMetrics[1]
                            val p = progress.value
                            transformOrigin = TransformOrigin.Center
                            translationX = 0f
                            translationY = (stageTopInsetPx + slotH * 0.5f - portH * 0.5f) * (1f - p)
                            scaleX = s
                            scaleY = s
                            rotationZ = 0f
                            alpha = 1f
                            clip = false
                        } else {
                            val portW = size.height
                            val portH = size.width
                            val videoH = slotMetrics[1].takeIf { it > 0f }
                                ?: min(portW * 9f / 16f, portH * 0.7f)
                            val p = progress.value
                            transformOrigin = TransformOrigin.Center
                            translationX = portW * 0.5f - portH * 0.5f
                            translationY = lerp(stageTopInsetPx + videoH * 0.5f, portH * 0.5f, p) - portW * 0.5f
                            scaleX = s
                            scaleY = s
                            rotationZ = p * angle.value + reorient.value
                            alpha = 1f
                            clip = false
                        }
                    }
                    .drawWithContent {
                        val s = stageScale(size)
                        if (s != null && !currentPortraitStage && !isStageLandscapeNow()) {
                            val portW = size.height
                            val portH = size.width
                            val videoH = slotMetrics[1].takeIf { it > 0f }
                                ?: min(portW * 9f / 16f, portH * 0.7f)
                            val visibleLocalH = lerp((videoH / s).coerceAtMost(portW), portW, progress.value)
                            val trimY = ((portW - visibleLocalH) * 0.5f).coerceAtLeast(0f)
                            if (trimY > 0.5f) {
                                clipRect(left = 0f, top = trimY, right = size.width, bottom = portW - trimY) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    },
                content = {
                    val playerVisible by remember {
                        derivedStateOf {
                            windowLandscape || !portraitResizable || collapseAlpha() < 0.99f
                        }
                    }
                    val parentSurfaceAlpha = LocalPlayerSurfaceAlpha.current
                    val playerAlphaProvider: () -> Float = remember(parentSurfaceAlpha) {
                        {
                            val own = if (!windowLandscape && portraitResizable) {
                                (1f - collapseAlpha()).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                            (own * parentSurfaceAlpha()).coerceIn(0f, 1f)
                        }
                    }
                    CompositionLocalProvider(
                        LocalStageScale provides stageScale,
                        LocalStageRotateZ provides stageRotateZ,
                        LocalStageVideoScale provides stageVideoScale,
                        LocalStageDanmakuCompensation provides danmakuCompensation,
                        LocalStageSubtitleCompensation provides subtitleCompensation,
                        LocalStageOpaquePlayer provides (!portraitStage || windowLandscape),
                        LocalStagePortraitFullscreen provides (fullscreen && !windowLandscape && portraitStage),
                        LocalStageVideoAspect provides aspect,
                        LocalStageFrozenVideo provides frameHolder.frozen,
                        LocalStageFrameSource provides frameHolder.source,
                        LocalStagePlayerVisible provides playerVisible,
                        LocalPlayerSurfaceAlpha provides playerAlphaProvider,
                        LocalStageReturnHome provides returnHome,
                        LocalStageScreenLockObserver provides currentOnScreenLockedChange,
                        LocalStageSplitLandscape provides splitLandscape,
                        LocalStageSplitHasBelowContent provides (splitLandscape && splitBelowContent != null && !fullscreen && landscapeExpand.value < 0.5f),
                    ) {
                        playerContent()
                        StageFrozenFrame(frameHolder)
                    }
                },
            )

            // 3: 竖屏附加层与折叠顶栏
            StagePortraitOverlayLayer(
                splitLandscape = splitLandscape,
                windowLandscape = windowLandscape,
                inStage = inStage,
                portraitResizable = portraitResizable,
                barFading = barFading,
                slotHeight = slotHeight,
                returnHome = returnHome,
                collapseAlpha = collapseAlpha,
                portraitOverlay = portraitOverlay,
                portraitCollapsedBar = portraitCollapsedBar,
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (splitLandscape) {
                    val targetH = if (splitPlayerHeightPx > 0) {
                        splitPlayerHeightPx.toFloat()
                    } else {
                        size.height
                    }
                    if (splitPlayerWidthPx > 0 && targetH > 0f) {
                        drawRect(Color.Black, size = Size(splitPlayerWidthPx.toFloat(), targetH))
                        if (splitPlayerWidthPx < size.width) {
                            drawRect(
                                color = pageSurface,
                                topLeft = Offset(splitPlayerWidthPx.toFloat(), 0f),
                                size = Size(size.width - splitPlayerWidthPx.toFloat(), size.height),
                            )
                        }
                        if (targetH < size.height) {
                            drawRect(
                                color = pageSurface,
                                topLeft = Offset(0f, targetH),
                                size = Size(splitPlayerWidthPx.toFloat(), size.height - targetH),
                            )
                        }
                    } else {
                        drawRect(pageSurface)
                    }
                } else if (isStageLandscapeNow() || progress.value >= 0.9995f) {
                    drawRect(Color.Black)
                } else {
                    val currentVideoH = if (portraitResizable && slotHeight.floatValue > 0f) {
                        slotHeight.floatValue
                    } else {
                        slotMetrics[1]
                    }
                    val playerTopEnd = (stageTopInsetPx + currentVideoH).coerceIn(0f, size.height)
                    if ((!portraitResizable || collapseAlpha() <= 0.001f) && playerTopEnd > 0f) {
                        drawRect(Color.Black, size = Size(size.width, playerTopEnd))
                        if (playerTopEnd < size.height) {
                            drawRect(
                                color = pageSurface,
                                topLeft = Offset(0f, playerTopEnd),
                                size = Size(size.width, size.height - playerTopEnd),
                            )
                        }
                    } else {
                        drawRect(pageSurface)
                        val barBgAlpha = if (portraitResizable) (1f - collapseAlpha()).coerceIn(0f, 1f) else 1f
                        if (barBgAlpha > 0.001f) {
                            drawRect(Color.Black.copy(alpha = barBgAlpha), size = Size(size.width, stageTopInsetPx))
                        }
                    }
                }
            },
    ) { measurables, constraints ->
        val winW = constraints.maxWidth.coerceAtLeast(1)
        val winH = constraints.maxHeight.coerceAtLeast(1)
        // C1, C4, C5: 窗口尺寸先于 LocalScreenConfig 切到横屏的那 1 帧同步视作横屏，避免把竖屏旋转变换多画 90° 到横屏窗口上。
        val stageLandscape = if (platformSupportsInPlaceFullscreenOption && winW != winH) {
            winW > winH
        } else {
            windowLandscape || winW > winH
        }
        liveStageLandscape[0] = stageLandscape
        if (liveStageLandscapeState != stageLandscape) {
            liveStageLandscapeState = stageLandscape
        }
        if (!stageLandscape) {
            portraitWidth = winW
            portraitHeight = winH
        }
        val isSplit = splitLandscape
        val isDetailSplit = detailSplitLandscape
        val divisionGapPx = if (isDetailSplit && activeDivisionGap != null) {
            val left = with(density) { activeDivisionGap.first.dp.roundToPx() }
            val right = with(density) { activeDivisionGap.second.dp.roundToPx() }
            if (left > 0 && right > left && right < winW) left to right else null
        } else {
            null
        }
        val splitDetailW = if (isDetailSplit) {
            if (divisionGapPx != null) {
                (winW - divisionGapPx.second).coerceAtLeast(1)
            } else {
                min((winW * 0.42f).roundToInt(), with(density) { 420.dp.roundToPx() })
                    .coerceIn(1, (winW - 1).coerceAtLeast(1))
            }
        } else {
            0
        }
        val splitPlayerW = if (isDetailSplit) {
            (divisionGapPx?.first ?: (winW - splitDetailW)).coerceAtLeast(1)
        } else {
            winW
        }
        val splitDetailLeft = if (isDetailSplit) divisionGapPx?.second ?: splitPlayerW else 0
        val fullFrac = splitFullHeightFraction.value.coerceIn(0f, 1f)
        val splitPlayerH = if (isDetailSplit && (splitBelowContent != null || fullFrac < 0.999f)) {
            val minBelowPx = min(with(density) { 108.dp.roundToPx() }, (winH * 0.30f).roundToInt())
            val maxPlayerH = min(
                (winH - minBelowPx).coerceAtLeast((winH * 0.55f).roundToInt()),
                (winH * 0.72f).roundToInt(),
            ).coerceAtLeast(1)
            val stageAspect = animatedStageAspect.value.coerceAtLeast(0.25f)
            val belowSplitH = (splitPlayerW / stageAspect).roundToInt().coerceIn(1, maxPlayerH)
            if (fullFrac <= 0.001f) {
                belowSplitH
            } else {
                lerp(belowSplitH.toFloat(), winH.toFloat(), fullFrac).roundToInt().coerceIn(1, winH)
            }
        } else {
            winH
        }
        splitPlayerWidthPx = splitPlayerW
        splitDetailLeftPx = splitDetailLeft
        splitPlayerHeightPx = splitPlayerH
        danmakuCompensation.splitTargetWidthPx = if (fullscreen) winW else splitPlayerW
        danmakuCompensation.splitTargetHeightPx = if (fullscreen) winH else splitPlayerH
        val portW = if (portraitWidth > 0) portraitWidth else min(winW, winH)
        val portH = if (portraitHeight > 0) portraitHeight else maxOf(winW, winH)
        val videoH = if (portraitResizable) {
            val sixteenNine = min(portW * 9f / 16f, portH * 0.7f)
            val full = maxOf(sixteenNine, min(portW / aspect, portH * 0.7f))
            val initial = if (portraitVideoAutoExpand && isPortraitVideoAspect(aspect)) full else sixteenNine
            slotMetrics[0] = full
            val floor = computePortraitSlotFloor(portW, portH, aspect, minSlotPx, playing)
            slotFloor[0] = floor
            val wanted = slotHeight.floatValue.takeIf { it > 0f } ?: initial
            val clamped = wanted.coerceIn(floor, full)
            if (clamped != slotHeight.floatValue) slotHeight.floatValue = clamped
            clamped.also { slotMetrics[1] = it }
        } else {
            slotMetrics[0] = 0f
            slotFloor[0] = minSlotPx
            min(portW * 9f / 16f, portH * 0.7f).also { slotMetrics[1] = it }
        }
        danmakuCompensation.portraitWidthPx = portW
        danmakuCompensation.portraitHeightPx = videoH.roundToInt().coerceAtLeast(1)
        val detailTop = if (portraitResizable) {
            (videoH - minSlotPx).roundToInt().coerceAtLeast(0)
        } else {
            (stageTopInsetPx + videoH).roundToInt()
        }
        val detailMeasureTop = if (portraitResizable && freezeDetailHeight) {
            (slotFloor[0] - minSlotPx).roundToInt().coerceAtLeast(0)
        } else {
            detailTop
        }

        val detail = measurables[0].measure(
            if (isDetailSplit) {
                Constraints.fixed(splitDetailW, winH)
            } else {
                Constraints.fixed(portW, (portH - detailMeasureTop).coerceAtLeast(1))
            },
        )
        val splitBelow = measurables[1].measure(
            if (isDetailSplit && splitPlayerH < winH && (splitBelowContent != null || fullFrac < 0.999f)) {
                Constraints.fixed(splitPlayerW, (winH - splitPlayerH).coerceAtLeast(1))
            } else {
                Constraints.fixed(0, 0)
            },
        )
        val backdrop = measurables[2].measure(Constraints.fixed(winW, winH))
        val playerConstraints = when {
            isSplit -> Constraints(minWidth = 0, maxWidth = winW, minHeight = 0, maxHeight = winH)
            stageLandscape -> Constraints.fixed(winW, winH)
            stageSurfaceViewPlayer && !frameHolder.frozen && !(inStage && portraitStage) ->
                Constraints.fixed(portW, videoH.roundToInt().coerceAtLeast(1))
            stageSurfaceViewPlayer && frameHolder.frozen && !stageLandscape && !portraitStage -> {
                stageBox[0] = portH
                stageBox[1] = portW
                Constraints.fixed(portH, portW)
            }
            inStage -> {
                if (portraitStage) {
                    stageBox[0] = winW
                    stageBox[1] = winH
                    Constraints.fixed(winW, winH)
                } else {
                    stageBox[0] = portH
                    stageBox[1] = portW
                    Constraints.fixed(portH, portW)
                }
            }
            else -> Constraints.fixed(portW, videoH.roundToInt().coerceAtLeast(1))
        }
        val player = measurables[3].measure(playerConstraints)
        val overlay = measurables[4].measure(Constraints.fixed(winW, winH))
        layout(winW, winH) {
            if (isDetailSplit) {
                detail.place(splitDetailLeftPx, 0)
                if (splitBelow.width > 0 && splitBelow.height > 0) splitBelow.place(0, splitPlayerH)
            } else {
                detail.place(0, if (stageLandscape) 0 else detailTop)
            }
            backdrop.place(0, 0)
            player.place(0, 0)
            overlay.place(0, 0)
        }
    }
}

internal fun resolveSplitStatusBarAccent(rawAccent: Color): Color =
    if (rawAccent.luminance() > 0.55f) lerp(rawAccent, Color.Black, 0.28f) else rawAccent

internal fun DrawScope.drawSplitStatusBarPill(
    pill: StatusBarPillSettings,
    statusBarPx: Float,
    color: Color,
    pathCache: Path,
    sizeCache: FloatArray,
) {
    val endInsetPx = pill.endInsetDp.dp.toPx()
    val pillHeightPx = pill.heightDp.dp.toPx().coerceAtLeast(1f)
    val pillWidthPx = pill.widthDp.dp.toPx().coerceAtMost(size.width.coerceAtLeast(0f))
    if (pillWidthPx <= 0f || pillHeightPx <= 0f) return
    val cornerRadiusPx = pill.cornerRadiusDp.dp.toPx()
        .coerceIn(0f, maxOf(pillWidthPx, pillHeightPx) * 0.5f)
    if (sizeCache[0] != pillWidthPx || sizeCache[1] != pillHeightPx || sizeCache[2] != cornerRadiusPx) {
        pathCache.reset()
        val halfMin = minOf(pillWidthPx, pillHeightPx) * 0.5f
        if (cornerRadiusPx < 0.5f) {
            pathCache.addRect(androidx.compose.ui.geometry.Rect(0f, 0f, pillWidthPx, pillHeightPx))
        } else if (cornerRadiusPx <= halfMin) {
            pathCache.addSquircleRect(
                width = pillWidthPx,
                height = pillHeightPx,
                cornerRadius = cornerRadiusPx,
                squircleEnabled = true,
                capsuleCircleBlend = true,
                weight = SquircleDefaults.WeightNormal,
            )
        } else {
            val rx = cornerRadiusPx.coerceAtMost(pillWidthPx * 0.5f)
            val ry = cornerRadiusPx.coerceAtMost(pillHeightPx * 0.5f)
            val handleRatio = 1f - 0.5522848f
            val hx = rx * handleRatio
            val hy = ry * handleRatio
            pathCache.moveTo(rx, 0f)
            pathCache.lineTo(pillWidthPx - rx, 0f)
            pathCache.cubicTo(pillWidthPx - hx, 0f, pillWidthPx, hy, pillWidthPx, ry)
            pathCache.lineTo(pillWidthPx, pillHeightPx - ry)
            pathCache.cubicTo(pillWidthPx, pillHeightPx - hy, pillWidthPx - hx, pillHeightPx, pillWidthPx - rx, pillHeightPx)
            pathCache.lineTo(rx, pillHeightPx)
            pathCache.cubicTo(hx, pillHeightPx, 0f, pillHeightPx - hy, 0f, pillHeightPx - ry)
            pathCache.lineTo(0f, ry)
            pathCache.cubicTo(0f, hy, hx, 0f, rx, 0f)
            pathCache.close()
        }
        sizeCache[0] = pillWidthPx
        sizeCache[1] = pillHeightPx
        sizeCache[2] = cornerRadiusPx
    }
    val left = (size.width - endInsetPx - pillWidthPx).coerceIn(0f, (size.width - pillWidthPx).coerceAtLeast(0f))
    val top = ((statusBarPx - pillHeightPx) * 0.5f + pill.topOffsetDp.dp.toPx())
        .coerceIn(0f, (size.height - pillHeightPx).coerceAtLeast(0f))
    translate(left = left, top = top) {
        drawPath(path = pathCache, color = color)
    }
}
