package erl.bilico.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.setSingletonImageLoaderFactory
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import erl.bilico.di.AppContainer
import erl.bilico.di.LocalAppContainer
import erl.bilico.feature.dynamic.ImageViewerOverlay
import erl.bilico.feature.live.LocalLiveRepository
import erl.bilico.feature.update.UpdateDialog
import erl.bilico.feature.video.PlayerWindowBrightnessEffect
import erl.bilico.platform.BackDispatcher
import erl.bilico.platform.DuoSafeAreaInsets
import erl.bilico.platform.DuoVerticalBarEdge
import erl.bilico.platform.LocalBackDispatcher
import erl.bilico.platform.LocalConsumedSideSafePadding
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.PlatformOrientation
import erl.bilico.platform.PlatformToastHost
import erl.bilico.platform.ScreenConfig
import erl.bilico.platform.SyncPictureInPictureParams
import erl.bilico.platform.configurePlatformImageLoader
import erl.bilico.platform.currentTimeMillis
import erl.bilico.platform.imageCacheDirectoryPath
import erl.bilico.platform.openExternalUrl
import erl.bilico.platform.platformMaxScreenWidthDp
import erl.bilico.platform.platformNeedsBackdropHoleFill
import erl.bilico.platform.WideScreenMinWidthDp
import erl.bilico.platform.rememberDuoWindowGeometry
import erl.bilico.platform.rememberPlatformSystemBarsApplier
import erl.bilico.platform.resolveActiveDivisionGap
import erl.bilico.platform.resolveDuoVerticalBarEdge
import erl.bilico.platform.resolveExpandedInlineHeader
import erl.bilico.platform.resolvePortraitSideBarSafePadding
import erl.bilico.platform.resolveVerticalRailCameraCenterY
import erl.bilico.platform.resolveVerticalRailCenterOffsetX
import erl.bilico.platform.resolveVerticalRailTopOffset
import erl.bilico.platform.setScreenOrientation
import erl.bilico.platform.showToast
import erl.bilico.platform.useEdgeSwipeBackOverlay
import erl.bilico.player.LocalInPipMode
import erl.bilico.player.PlaybackBridge
import erl.bilico.player.buildConfiguredBiliPlayer
import erl.bilico.player.platformSupportsMediaPrewarm
import erl.bilico.player.prewarmMediaSubsystem
import erl.bilico.player.prewarmPlaybackPlayer
import erl.bilico.player.releaseStandbyPlaybackPlayers
import erl.bilico.platform.ioDispatcher
import erl.bilico.ui.components.LocalOpenBvid
import erl.bilico.ui.components.LocalOpenTopic
import erl.bilico.ui.components.LocalOpenUrl
import erl.bilico.ui.components.LocalOpenUserName
import erl.bilico.ui.components.NavHomeFilledIcon
import erl.bilico.update.AppUpdater
import erl.bilico.update.UpdateCheckInterval
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.utils.COUIPopupUtils.Companion.COUIPopupHost
import io.github.suqi8.coui.kmp.utils.CouiSystemBarsEffect
import io.github.suqi8.coui.kmp.utils.CouiSystemBarsHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath

private val BareBvid = Regex("BV[0-9A-Za-z]{10}")
private val AidTarget = Regex("""(?:^av|bilibili\.com/video/av)(\d+)""", RegexOption.IGNORE_CASE)

private fun openVideoTarget(
    target: String,
    nav: NavState,
    container: AppContainer,
    context: PlatformContext,
    scope: CoroutineScope,
    startSec: Long = 0L,
) {
    val value = target.trim()
    fun pushOrSeek(bvid: String) {
        val current = nav.stack.lastOrNull { !it.exiting }?.route as? Route.Video
        if (current?.bvid != bvid) {
            nav.push(Route.Video(bvid, startSec = startSec))
        } else if (startSec > 0L) {
            val active = PlaybackBridge.activePlayer
            if (active != null) {
                active.seekTo(startSec * 1000L)
                if (!active.isPlaying) active.play()
            } else {
                nav.replaceTop(Route.Video(bvid, startSec = startSec))
            }
        }
    }
    if (BareBvid.matches(value)) {
        pushOrSeek(value)
        return
    }
    val aid = AidTarget.find(value)?.groupValues?.getOrNull(1)?.toLongOrNull()
    if (aid != null && aid > 0L) {
        scope.launch {
            val bvid = container.messages.resolveBvid(aid).getOrNull()
            if (bvid != null) {
                pushOrSeek(bvid)
            } else {
                showToast(context, "无法打开此视频链接")
            }
        }
        return
    }
    scope.launch {
        val bvid = container.video.resolveShortLink(value)
        if (bvid != null) {
            pushOrSeek(bvid)
        } else if (value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) {
            nav.push(Route.WebPage(value))
        } else {
            openExternalUrl(context, value)
        }
    }
}

private fun openExternalLink(
    link: ExternalLink,
    nav: NavState,
    container: AppContainer,
    context: PlatformContext,
    scope: CoroutineScope,
) {
    val top = nav.stack.lastOrNull { !it.exiting }?.route
    when (link) {
        is ExternalLink.Video -> {
            val target = link.bvid ?: link.aid?.let { "https://www.bilibili.com/video/av$it" } ?: return
            openVideoTarget(target, nav, container, context, scope, startSec = link.startSec)
        }
        is ExternalLink.Article -> {
            if ((top as? Route.Article)?.cvId != link.cvId) {
                nav.push(Route.Article(cvId = link.cvId))
            }
        }
        is ExternalLink.Opus -> {
            if ((top as? Route.Opus)?.dynamicId != link.dynamicId) {
                nav.push(Route.Opus(dynamicId = link.dynamicId))
            }
        }
        is ExternalLink.Pgc -> {
            val cur = top as? Route.Pgc
            if (cur == null || cur.seasonId != link.seasonId || cur.epId != link.epId) {
                nav.push(Route.Pgc(seasonId = link.seasonId, epId = link.epId, startSec = link.startSec))
            }
        }
        is ExternalLink.LiveRoom -> {
            if ((top as? Route.LiveRoom)?.roomId != link.roomId) {
                nav.push(Route.LiveRoom(roomId = link.roomId))
            }
        }
        is ExternalLink.Space -> {
            if ((top as? Route.Space)?.mid != link.mid) {
                nav.push(Route.Space(mid = link.mid))
            }
        }
        is ExternalLink.Search -> {
            nav.push(Route.Search(query = link.query))
        }
        is ExternalLink.ShortLink -> {
            scope.launch {
                val landed = container.video.resolveRedirectUrl(link.url)
                val resolved = landed?.let(::parseExternalLink)
                if (resolved != null && resolved !is ExternalLink.ShortLink) {
                    openExternalLink(resolved, nav, container, context, scope)
                } else {
                    nav.push(Route.WebPage(landed ?: link.url))
                }
            }
        }
        is ExternalLink.WebPage -> {
            nav.push(Route.WebPage(link.url))
        }
        ExternalLink.Home -> Unit
    }
}

@OptIn(ExperimentalCoilApi::class)
@Composable
fun BiliCoRoot(
    container: AppContainer,
    externalBackDispatcher: BackDispatcher? = null,
    pendingVideoTarget: String? = null,
    pendingVideoStartSec: Long = 0L,
    onPendingVideoHandled: () -> Unit = {},
    pendingExternalLink: ExternalLink? = null,
    pendingExternalLinkId: Long = 0L,
    onPendingExternalLinkHandled: () -> Unit = {},
    launchWebQrScanner: (() -> Unit)? = null,
    pendingWebQrScan: String? = null,
    pendingWebQrScanId: Long = 0L,
    onPendingWebQrScanHandled: () -> Unit = {},
) {
    setSingletonImageLoaderFactory { platformContext ->
        ImageLoader.Builder(platformContext)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(platformContext, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(imageCacheDirectoryPath().toPath())
                    .maxSizeBytes(256L * 1024L * 1024L)
                    .build()
            }
            .configurePlatformImageLoader(container.client)
            .build()
    }

    val nav = remember { NavState() }
    val origins = remember { ImageOrigins() }
    val viewerHost = remember { ImageViewerHost() }
    val orbOrigin = rememberExpandOrigin(cornerRadius = 28.dp)
    val secondaryOrbOrigin = rememberExpandOrigin(cornerRadius = 28.dp)
    val backDispatcher = externalBackDispatcher ?: remember { BackDispatcher() }
    val scope = rememberCoroutineScope()
    val context = container.appContext

    LaunchedEffect(pendingVideoTarget, pendingVideoStartSec) {
        val target = pendingVideoTarget?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        openVideoTarget(target, nav, container, context, scope, startSec = pendingVideoStartSec)
        onPendingVideoHandled()
    }
    LaunchedEffect(pendingExternalLink, pendingExternalLinkId) {
        val link = pendingExternalLink ?: return@LaunchedEffect
        openExternalLink(link, nav, container, context, scope)
        onPendingExternalLinkHandled()
    }
    val inAppBackgroundPlay by container.settings.inAppBackgroundPlay.collectAsStateWithLifecycle()
    val autoPip by container.settings.autoPip.collectAsStateWithLifecycle()
    val returnBounce by container.settings.returnBounce.collectAsStateWithLifecycle()
    val predictiveBackFollow by container.settings.predictiveBackFollow.collectAsStateWithLifecycle()
    val darkMode by container.settings.darkMode.collectAsStateWithLifecycle()
    val allowLandscape by container.settings.allowLandscape.collectAsStateWithLifecycle()
    val foldableMode by container.settings.foldableMode.collectAsStateWithLifecycle()
    val account by container.session.account.collectAsStateWithLifecycle()
    val dark = isDarkTheme(darkMode)

    val currentTopRoute = nav.stack.lastOrNull { !it.exiting }?.route
    var prevTopRoute by remember { mutableStateOf<Route?>(null) }
    LaunchedEffect(account?.mid) {
        container.messages.refreshUnread(force = true)
    }
    LaunchedEffect(currentTopRoute) {
        val prev = prevTopRoute
        prevTopRoute = currentTopRoute
        if (currentTopRoute == Route.Main && prev != null && prev != Route.Main) {
            container.messages.refreshUnread(force = prev == Route.Messages || prev is Route.Chat)
        }
    }
    LaunchedEffect(account?.mid, currentTopRoute) {
        if (account != null && currentTopRoute == Route.Main) {
            while (isActive) {
                delay(60_000L)
                container.messages.refreshUnread(force = true)
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { container.messages.refreshUnread(force = false) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SideEffect {
        nav.attach(scope, context)
        nav.orbOrigin = orbOrigin
        nav.secondaryOrbOrigin = secondaryOrbOrigin
        nav.inAppBackgroundPlay = { inAppBackgroundPlay }
        nav.returnBounce = { returnBounce }
        nav.predictiveBackFollow = { predictiveBackFollow }
        viewerHost.attach(scope)
    }

    LaunchedEffect(PlaybackBridge.stopVersion) {
        if (PlaybackBridge.stopVersion > 0 && nav.minimizedEntry != null) {
            nav.dismissMinimized(pausePlayback = false)
        }
    }

    LaunchedEffect(inAppBackgroundPlay) {
        if (!inAppBackgroundPlay && nav.minimizedEntry != null) {
            nav.dismissMinimized(pausePlayback = true)
        }
    }

    LaunchedEffect(Unit) {
        container.settings.loaded.first { it }
        if (!container.settings.autoCheckUpdate.value) return@LaunchedEffect
        val elapsed = currentTimeMillis() - container.settings.updateCheckedAt.value
        if (elapsed < UpdateCheckInterval) return@LaunchedEffect
        container.updater.checkUpdate(manual = false)
    }

    val focusManager = LocalFocusManager.current
    LaunchedEffect(nav.stack.count { !it.exiting }) { focusManager.clearFocus(force = true) }

    // Android 预测性返回：挂在 RouteLayer 之前，确保子页内更深层的返回处理器（如全屏、回复详情、菜单、看图浮层）优先响应；
    // 根页面（栈深 1）且无任何浮层打开时不启用任何回调，把退回桌面的预测性返回动画交还系统。
    BiliCoPredictiveBackHandler(nav, enabled = viewerHost.active == null)

    val pageSurface = pageContainerColor()
    val rootBackdropBg = if (nav.stack.lastOrNull { !it.exiting }?.route?.isPlayback() == true) {
        Color.Black
    } else {
        pageSurface
    }
    // iOS 需显式传 onDraw 保持两趟录制并用 DstOver 填实 UIKitView 留下的透明洞；
    // Android 保持单趟默认录制，避免全应用每帧双趟录制开销。
    val rootBackdrop = if (platformNeedsBackdropHoleFill) {
        rememberLayerBackdrop {
            drawContent()
            drawRect(rootBackdropBg, blendMode = BlendMode.DstOver)
        }
    } else {
        rememberLayerBackdrop()
    }

    CompositionLocalProvider(
        LocalPlatformContext provides context,
        LocalBackDispatcher provides backDispatcher,
        LocalNavState provides nav,
        LocalExpandOriginVisibility provides remember(nav) { ExpandOriginVisibility(nav.stack) },
        LocalImageOrigins provides origins,
        LocalImageViewerHost provides viewerHost,
        LocalOpenBvid provides { target -> openVideoTarget(target, nav, container, context, scope) },
        LocalOpenUrl provides { url, title ->
            val trimmed = url.trim()
            val normalized = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
            if (normalized.startsWith("http://", ignoreCase = true) || normalized.startsWith("https://", ignoreCase = true)) {
                nav.push(Route.WebPage(normalized, title ?: "网页"))
            }
        },
        LocalOpenTopic provides { topic ->
            val query = topic.trim()
            if (query.isNotEmpty()) nav.push(Route.Search(query))
        },
        LocalOpenUserName provides { rawName ->
            openUserByName(rawName, nav, container, scope)
        },
        LocalLiveRepository provides container.live,
        LocalAppContainer provides container,
    ) {
        CouiSystemBarsHost(applier = rememberPlatformSystemBarsApplier(context)) {
            CouiSystemBarsEffect(
                darkStatusBarIcons = !dark,
                darkNavigationBarIcons = !dark,
                statusBarVisible = true,
                navigationBarVisible = true,
            )
            BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val widthPx = constraints.maxWidth.toFloat()
            val widthDp = with(density) { maxWidth.value.toInt() }
            val heightDp = with(density) { maxHeight.value.toInt() }
            val maxScreenWidthDp = remember(widthDp, heightDp) { platformMaxScreenWidthDp(context) }
            val screenConfig = remember(widthDp, heightDp, maxScreenWidthDp) {
                ScreenConfig(
                    screenWidthDp = widthDp,
                    screenHeightDp = heightDp,
                    isLandscape = widthDp > heightDp,
                    maxScreenWidthDp = maxScreenWidthDp,
                )
            }

            val screenCorner = rememberScreenCornerRadius()
            val cornerShape = remember(screenCorner) { SquircleShape(screenCorner) }
            val frozenPortrait = remember { FrozenPortrait() }
            val windowPortrait = !screenConfig.isLandscape
            if (windowPortrait) {
                frozenPortrait.capture(screenConfig, constraints.maxWidth, constraints.maxHeight)
            }

            val gpuWarmup = rememberLayerPipelineWarmup(nav)
            LaunchedEffect(container) {
                // C10: 启动时立即在后台预读通知缓存，避免用户早早点进消息页时才开始读盘。
                erl.bilico.feature.message.MessageCache.preloadAsync(container.appContext)
                delay(500L)
                if (platformSupportsMediaPrewarm) {
                    withContext(ioDispatcher) { prewarmMediaSubsystem(context) }
                    if (nav.stack.size == 1) {
                        prewarmPlaybackPlayer("video") { buildConfiguredBiliPlayer(context) }
                    }
                }
            }
            DisposableEffect(Unit) {
                onDispose { releaseStandbyPlaybackPlayers() }
            }
            val cornerPx = with(density) { screenCorner.toPx() }
            val warmupExitLayer = rememberGraphicsLayer()
            val duoGeometry = rememberDuoWindowGeometry()
            val windowSafe = duoGeometry.safeArea
            val verticalRailController = remember { VerticalRailController() }
            val topEntry = nav.stack.lastOrNull { !it.exiting }
            val topRoute = topEntry?.route
            val inPipMode = LocalInPipMode.current
            val activePlayback = topRoute?.isPlayback() == true
            val anyPlaybackExiting = nav.stack.any { it.exiting && it.route.isPlayback() }
            val rawWindowVerticalEdge = resolveDuoVerticalBarEdge(screenConfig.isLandscape, duoGeometry)
            val rawHasWindowVerticalRail = rawWindowVerticalEdge != DuoVerticalBarEdge.None &&
                (windowSafe.left.value > 0f || windowSafe.right.value > 0f)
            val videoRailCandidate = topRoute is Route.Video &&
                topEntry?.isFullscreen != true &&
                rawHasWindowVerticalRail
            val fullBleedMediaRoute = (activePlayback && !videoRailCandidate) || viewerHost.active != null
            val rawExpandedInlineHeader = resolveExpandedInlineHeader(screenConfig.isLandscape, maxWidth.value, duoGeometry)
            val rawDivisionGap = resolveActiveDivisionGap(maxWidth.value, duoGeometry)
            val windowSizeKey = widthDp to heightDp
            val stableMetrics = remember(windowSizeKey) {
                object {
                    var hasVerticalRail = rawHasWindowVerticalRail
                    var expandedInlineHeader = rawExpandedInlineHeader
                    var divisionGap = rawDivisionGap
                    var sideLeftDp = 0f
                    var sideRightDp = 0f
                }
            }
            if (!fullBleedMediaRoute) {
                stableMetrics.hasVerticalRail = rawHasWindowVerticalRail
                stableMetrics.expandedInlineHeader = rawExpandedInlineHeader
                stableMetrics.divisionGap = rawDivisionGap
            }
            val effectiveVerticalEdge = if (fullBleedMediaRoute) {
                DuoVerticalBarEdge.None
            } else {
                rawWindowVerticalEdge
            }
            val (sideLeftDp, sideRightDp) = when {
                fullBleedMediaRoute -> 0f to 0f
                effectiveVerticalEdge != DuoVerticalBarEdge.None ->
                    windowSafe.left.value.coerceAtLeast(0f) to windowSafe.right.value.coerceAtLeast(0f)
                else -> resolvePortraitSideBarSafePadding(
                    isLandscape = screenConfig.isLandscape,
                    safeLeftDp = windowSafe.left.value,
                    safeRightDp = windowSafe.right.value,
                )
            }
            if (!fullBleedMediaRoute) {
                stableMetrics.sideLeftDp = sideLeftDp
                stableMetrics.sideRightDp = sideRightDp
            }
            val expandedInlineHeader = if (fullBleedMediaRoute) {
                stableMetrics.expandedInlineHeader ?: rawExpandedInlineHeader
            } else {
                rawExpandedInlineHeader
            }
            val activeDivisionGap = if (fullBleedMediaRoute) {
                stableMetrics.divisionGap ?: rawDivisionGap
            } else {
                rawDivisionGap
            }
            val verticalRailActive = effectiveVerticalEdge != DuoVerticalBarEdge.None &&
                (sideLeftDp > 0f || sideRightDp > 0f)
            val railWidth = if (effectiveVerticalEdge == DuoVerticalBarEdge.Trailing) sideRightDp.dp else sideLeftDp.dp
            val railTopOffset = if (verticalRailActive) {
                resolveVerticalRailTopOffset(effectiveVerticalEdge, maxWidth.value, duoGeometry)
            } else {
                0.dp
            }
            val railCenterOffsetX = if (verticalRailActive) {
                resolveVerticalRailCenterOffsetX(
                    edge = effectiveVerticalEdge,
                    windowWidthDp = maxWidth.value,
                    railWidthDp = railWidth.value,
                    geometry = duoGeometry,
                )
            } else {
                0.dp
            }
            val railCameraCenterY = if (verticalRailActive) {
                resolveVerticalRailCameraCenterY(
                    edge = effectiveVerticalEdge,
                    windowWidthDp = maxWidth.value,
                    railWidthDp = railWidth.value,
                    geometry = duoGeometry,
                )
            } else {
                null
            }
            val consumedSideSafe = remember(sideLeftDp, sideRightDp) {
                DuoSafeAreaInsets(left = sideLeftDp.dp, right = sideRightDp.dp)
            }
            val inPipRoot = LocalInPipMode.current
            CouiSystemBarsEffect(
                darkStatusBarIcons = false,
                darkNavigationBarIcons = !dark,
                active = {
                    if (verticalRailActive) return@CouiSystemBarsEffect false
                    val currentTop = nav.stack.lastOrNull { !it.exiting }
                    currentTop != null &&
                        currentTop.route.isPlayback() &&
                        !inPipRoot &&
                        !currentTop.collapsedBarVisible &&
                        (!currentTop.previewing || currentTop.progress.value >= 0.5f)
                },
            )
            // 折叠屏模式：外屏（最大宽度较窄）强制竖屏，展开后才允许非视频页面横屏。
            val nonVideoLandscapeAllowed = allowLandscape &&
                (!foldableMode || screenConfig.maxScreenWidthDp >= WideScreenMinWidthDp)
            if (!windowPortrait && !activePlayback && !anyPlaybackExiting) {
                frozenPortrait.clear()
            }
            val freezeCoveredForPlayback = (activePlayback || anyPlaybackExiting) &&
                !windowPortrait &&
                frozenPortrait.ready &&
                !nonVideoLandscapeAllowed
            LaunchedEffect(activePlayback, anyPlaybackExiting, nonVideoLandscapeAllowed, inPipMode) {
                if (!activePlayback && !anyPlaybackExiting && !inPipMode) {
                    setScreenOrientation(
                        context,
                        if (nonVideoLandscapeAllowed) PlatformOrientation.Unspecified else PlatformOrientation.Portrait,
                    )
                }
            }

            CompositionLocalProvider(
                LocalScreenConfig provides screenConfig,
                LocalConsumedSideSafePadding provides consumedSideSafe,
                LocalVerticalRailActive provides verticalRailActive,
                LocalVerticalRailCameraCenterY provides railCameraCenterY,
                LocalVerticalRailTopOffset provides railTopOffset,
                LocalVerticalRailController provides if (verticalRailActive) verticalRailController else null,
                LocalExpandedInlineHeader provides expandedInlineHeader,
                LocalActiveDivisionGap provides activeDivisionGap,
            ) {
                // 两层节点常驻，预热只切换图形层属性、不动组合树，提前编好 ExpandLayer / ExitSnapshotHost / Squircle 裁切管线，
                // 避免第一次看完视频返回时临时编译 Metal 离屏圆角管线掉帧。
                val showSecondaryOrb = !inPipMode &&
                    (nav.minimizedEntry != null || nav.isMinimizingToOrb) &&
                    topRoute != null &&
                    topRoute != Route.Main &&
                    topRoute.supportsOrbOverlay()
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val warming = gpuWarmup.active && size.height > 0f
                            clip = warming
                            shape = if (warming) ExpandShape(size.width, size.height, cornerPx) else RectangleShape
                        },
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                compositingStrategy = if (gpuWarmup.active) {
                                    CompositingStrategy.Offscreen
                                } else {
                                    CompositingStrategy.Auto
                                }
                            }
                            .layerBackdropIf(BlurEffectsEnabled, rootBackdrop),
                    ) {
                        Box(Modifier.fillMaxSize().background(pageSurface))
                        val minimized = nav.minimizedEntry
                        val layers = buildList {
                            if (minimized != null) add(minimized)
                            addAll(nav.stack)
                        }
                        layers.forEach { entry ->
                            key(entry.id) {
                                val stackIndex = nav.stack.indexOf(entry)
                                RouteLayer(
                                    entry = entry,
                                    index = stackIndex,
                                    lastIndex = nav.stack.lastIndex,
                                    widthPx = widthPx,
                                    screenCorner = screenCorner,
                                    nav = nav,
                                    container = container,
                                    screenConfig = screenConfig,
                                    frozen = if (freezeCoveredForPlayback) frozenPortrait else null,
                                    launchWebQrScanner = launchWebQrScanner,
                                    pendingWebQrScan = pendingWebQrScan,
                                    pendingWebQrScanId = pendingWebQrScanId,
                                    onPendingWebQrScanHandled = onPendingWebQrScanHandled,
                                )
                            }
                        }
                    }
                }

                // 预热 ExitSnapshotHost 离屏录制与 Squircle 差集裁切路径（16x16 极低透明度，不可见）。
                if (gpuWarmup.active) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBehind {
                                warmupExitLayer.alpha = 0.004f
                                warmupExitLayer.record(size = IntSize(16, 16)) {
                                    drawRect(pageSurface, size = Size(16f, 16f))
                                }
                                drawLayer(warmupExitLayer)
                                val patchSize = Size(16f, 16f)
                                val outline = cornerShape.createOutline(patchSize, layoutDirection, this)
                                val cut = when (outline) {
                                    is Outline.Generic -> outline.path
                                    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                                    else -> null
                                }
                                if (cut != null) {
                                    clipPath(cut, ClipOp.Difference) {
                                        drawRect(pageSurface.copy(alpha = 0.004f), size = patchSize)
                                    }
                                }
                            },
                    )
                }

                // 仅 iOS 挂载左侧边缘跟手返回浮层，Android 由系统预测性返回驱动。
                if (useEdgeSwipeBackOverlay && nav.stack.count { !it.exiting } > 1 && viewerHost.active == null) {
                    EdgeSwipeBackOverlay(
                        widthPx = widthPx,
                        nav = nav,
                        backDispatcher = backDispatcher,
                        scope = scope,
                    )
                }

                val cornerMaskCache = remember(cornerShape) {
                    object {
                        var size = Size.Zero
                        var layoutDirection: LayoutDirection? = null
                        var path: Path? = null
                    }
                }
                val showCornerMask by remember(nav) {
                    derivedStateOf { nav.stack.any { !it.expand && it.progress.value < 1f } }
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(3f)
                        .drawBehind {
                            if (!showCornerMask) return@drawBehind
                            val cached = cornerMaskCache.path?.takeIf {
                                cornerMaskCache.size == size && cornerMaskCache.layoutDirection == layoutDirection
                            }
                            val cut = cached ?: when (val outline = cornerShape.createOutline(size, layoutDirection, this)) {
                                is Outline.Generic -> outline.path
                                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                                else -> return@drawBehind
                            }.also {
                                cornerMaskCache.size = size
                                cornerMaskCache.layoutDirection = layoutDirection
                                cornerMaskCache.path = it
                            }
                            clipPath(cut, ClipOp.Difference) { drawRect(pageSurface) }
                        },
                )

                PlayerWindowBrightnessEffect(active = activePlayback && !inPipMode)
                SyncPictureInPictureParams(
                    activePlayback = activePlayback || anyPlaybackExiting,
                    isPlaying = PlaybackBridge.currentIsPlaying,
                    autoPip = autoPip,
                )

                if (showSecondaryOrb && !verticalRailActive) {
                    Box(
                        modifier = Modifier.fillMaxSize().zIndex(4f),
                        contentAlignment = androidx.compose.ui.Alignment.BottomEnd,
                    ) {
                        CompositionLocalProvider(
                            LocalBackdrop provides if (BlurEffectsEnabled) rootBackdrop else null,
                        ) {
                            SecondaryPlaybackOrbOverlay(nav = nav, orbOrigin = secondaryOrbOrigin)
                        }
                    }
                }

                val suppressPopupBackdrop = topEntry?.hasSurfaceView == true
                if (verticalRailActive && railWidth > 0.dp) {
                    val railAlign = if (effectiveVerticalEdge == DuoVerticalBarEdge.Leading) {
                        Alignment.CenterStart
                    } else {
                        Alignment.CenterEnd
                    }
                    var railOrbMenuOpen by remember { mutableStateOf(false) }
                    var railOrbBounds by remember { mutableStateOf(IntRect.Zero) }
                    val orbCapturedKey = remember(orbOrigin, secondaryOrbOrigin) { intArrayOf(-1) }
                    val railOrbVisible = !inPipMode &&
                        (nav.minimizedEntry != null || nav.isMinimizingToOrb) &&
                        topRoute?.supportsOrbOverlay() == true
                    val activeOrbOrigin = if (topRoute == Route.Main) orbOrigin else secondaryOrbOrigin
                    val orbArtworkUrl = PlaybackBridge.currentArtworkUrl
                    val orbIsPlaying = PlaybackBridge.currentIsPlaying && !inPipMode
                    LaunchedEffect(railOrbVisible) {
                        if (!railOrbVisible) railOrbMenuOpen = false
                    }
                    val persistentFusionOrb = if (railOrbVisible) {
                        VerticalRailButton(
                            icon = NavHomeFilledIcon,
                            contentDescription = "后台播放",
                            slotKey = "fusion",
                            onBoundsChanged = { bounds -> railOrbBounds = bounds },
                            onClick = { nav.restoreMinimized() },
                            onLongClick = { railOrbMenuOpen = true },
                            customContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .onGloballyPositioned { coords ->
                                            val rect = Rect(
                                                coords.positionInRoot(),
                                                Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                                            )
                                            orbOrigin.bounds = rect
                                            secondaryOrbOrigin.bounds = rect
                                        }
                                        .drawWithContent {
                                            if (activeOrbOrigin.recording) {
                                                val key = activeOrbOrigin.refreshKey
                                                activeOrbOrigin.layer.setOffscreenCaching(true)
                                                if (orbCapturedKey[0] != key) {
                                                    activeOrbOrigin.layer.record { this@drawWithContent.drawContent() }
                                                    orbCapturedKey[0] = key
                                                }
                                                drawLayer(activeOrbOrigin.layer)
                                            } else {
                                                activeOrbOrigin.layer.setOffscreenCaching(false)
                                                drawContent()
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PlaybackOrbContent(
                                        artworkUrl = orbArtworkUrl,
                                        isPlaying = orbIsPlaying,
                                        coverSize = RailFusionCoverSize,
                                    )
                                }
                            },
                        )
                    } else {
                        null
                    }
                    CompositionLocalProvider(
                        LocalBackdrop provides if (BlurEffectsEnabled && !suppressPopupBackdrop) rootBackdrop else null,
                    ) {
                        BiliVerticalSystemRail(
                            edge = effectiveVerticalEdge,
                            railWidth = railWidth,
                            topOffset = railTopOffset,
                            bottomPadding = windowSafe.bottom,
                            content = verticalRailController.content,
                            centerOffsetX = railCenterOffsetX,
                            fusionOrbOverride = persistentFusionOrb,
                            onFusionSlotBounds = { rect ->
                                orbOrigin.bounds = rect
                                secondaryOrbOrigin.bounds = rect
                            },
                            modifier = Modifier.align(railAlign).zIndex(4.6f),
                        )
                    }
                    if (railOrbMenuOpen && persistentFusionOrb != null && railOrbBounds.width > 0) {
                        Box(Modifier.fillMaxSize().zIndex(4.9f)) {
                            CompositionLocalProvider(
                                LocalBackdrop provides if (BlurEffectsEnabled && !suppressPopupBackdrop) rootBackdrop else null,
                            ) {
                                val density = LocalDensity.current
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(railOrbBounds.left, railOrbBounds.top) }
                                        .size(
                                            width = with(density) { railOrbBounds.width.toDp() },
                                            height = with(density) { railOrbBounds.height.toDp() },
                                        ),
                                ) {
                                    PlaybackOrbMenu(
                                        expanded = true,
                                        isPlaying = orbIsPlaying,
                                        onDismissRequest = { railOrbMenuOpen = false },
                                        onTogglePlay = { PlaybackBridge.togglePlayPause(context) },
                                        onStopPlayback = { nav.dismissMinimized(pausePlayback = true) },
                                        popupPositionProvider = remember { verticalRailPopupPositionProvider { railOrbBounds } },
                                    )
                                }
                            }
                        }
                    }
                    verticalRailController.overlayContent?.let { overlay ->
                        Box(Modifier.fillMaxSize().zIndex(4.7f)) {
                            overlay()
                        }
                    }
                    verticalRailController.popupContent?.let { popup ->
                        Box(Modifier.fillMaxSize().zIndex(4.9f)) {
                            CompositionLocalProvider(
                                LocalBackdrop provides if (BlurEffectsEnabled && !suppressPopupBackdrop) rootBackdrop else null,
                            ) {
                                popup()
                            }
                        }
                    }
                }

                val popupRailPadding = if (verticalRailActive) {
                    when (effectiveVerticalEdge) {
                        DuoVerticalBarEdge.Leading -> PaddingValues(start = railWidth)
                        DuoVerticalBarEdge.Trailing -> PaddingValues(end = railWidth)
                        DuoVerticalBarEdge.None -> PaddingValues()
                    }
                } else {
                    PaddingValues()
                }
                Box(Modifier.fillMaxSize().zIndex(5f).padding(popupRailPadding)) {
                    CompositionLocalProvider(
                        LocalBackdrop provides if (BlurEffectsEnabled && !suppressPopupBackdrop) rootBackdrop else null,
                    ) {
                        COUIPopupHost()
                    }
                }

                viewerHost.active?.let { session ->
                    Box(Modifier.fillMaxSize().zIndex(6f)) {
                        ImageViewerOverlay(host = viewerHost, session = session)
                    }
                }

                UpdatePrompt(container)

                Box(Modifier.fillMaxSize().zIndex(8f)) {
                    PlatformToastHost()
                }
            }
        }
        }
    }
}

@Composable
private fun UpdatePrompt(container: AppContainer) {
    val context = LocalPlatformContext.current
    val info = container.updater.pendingUpdate ?: return
    UpdateDialog(
        container = container,
        info = info,
        preview = container.updater.previewingUpdate,
        onDismiss = { container.updater.dismissUpdate() },
        onSkip = {
            container.settings.setSkippedUpdateVersion(info.version)
            container.updater.dismissUpdate()
        },
        onDownload = {
            AppUpdater.openDownload(context, info)
            container.updater.dismissUpdate()
        },
    )
}
