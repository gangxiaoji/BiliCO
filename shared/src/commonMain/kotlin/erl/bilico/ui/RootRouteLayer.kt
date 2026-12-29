package erl.bilico.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import erl.bilico.di.AppContainer
import erl.bilico.feature.article.ArticleScreen
import erl.bilico.feature.chat.ChatScreen
import erl.bilico.feature.comment.EmoteManagerScreen
import erl.bilico.feature.download.DownloadsScreen
import erl.bilico.feature.dynamic.DynamicDetailScreen
import erl.bilico.feature.favorite.FavoriteFolderScreen
import erl.bilico.feature.favorite.FavoriteFoldersScreen
import erl.bilico.feature.following.FollowingScreen
import erl.bilico.feature.history.HistoryScreen
import erl.bilico.feature.live.LiveRoomScreen
import erl.bilico.feature.login.LoginScreen
import erl.bilico.feature.login.AppCredentialLoginScreen
import erl.bilico.feature.login.WebQrAuthorizationScreen
import erl.bilico.feature.login.WebLoginScreen
import erl.bilico.feature.me.WebProfileEditScreen
import erl.bilico.feature.message.MessageScreen
import erl.bilico.feature.pgc.BangumiFollowScreen
import erl.bilico.feature.pgc.PgcScreen
import erl.bilico.feature.search.SearchScreen
import erl.bilico.feature.toy.ToyLibraryScreen
import erl.bilico.feature.settings.AboutScreen
import erl.bilico.feature.settings.BlockManagerScreen
import erl.bilico.feature.settings.LandscapeSplitLayoutSettingsScreen
import erl.bilico.feature.settings.SettingsCategoryScreen
import erl.bilico.feature.settings.SettingsScreen
import erl.bilico.feature.settings.StatsOverlaySettingsScreen
import erl.bilico.feature.settings.WideScreenSettingsScreen
import erl.bilico.feature.space.SpaceCollectionScreen
import erl.bilico.feature.space.SpaceScreen
import erl.bilico.feature.update.UpdateScreen
import erl.bilico.feature.video.VideoScreen
import erl.bilico.data.settings.PredictiveBackBackdropStyle
import erl.bilico.feature.watchlater.WatchLaterScreen
import erl.bilico.platform.LocalConsumedSideSafePadding
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.ScreenConfig
import erl.bilico.platform.WideScreenMinWidthDp
import erl.bilico.platform.platformUsesOffscreenExpandCompositing
import erl.bilico.ui.components.InAppWebScreen
import io.github.suqi8.coui.kmp.basic.LocalTransitionFastGlass
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.utils.CardExpandBackdropStyle
import io.github.suqi8.coui.kmp.utils.CardExpandTransitionDefaults
import io.github.suqi8.coui.kmp.utils.PredictiveBackMotionDefaults
import io.github.suqi8.coui.kmp.utils.isPredictiveBackBlurSupported
import io.github.suqi8.coui.kmp.utils.predictiveBackBackgroundScrim

@Composable
internal fun RouteLayer(
    entry: NavEntry,
    index: Int,
    lastIndex: Int,
    widthPx: Float,
    screenCorner: Dp,
    nav: NavState,
    container: AppContainer,
    screenConfig: ScreenConfig,
    frozen: FrozenPortrait?,
    launchWebQrScanner: (() -> Unit)?,
    pendingWebQrScan: String?,
    pendingWebQrScanId: Long,
    onPendingWebQrScanHandled: () -> Unit,
) {
    val progress: () -> Float = { entry.progress.value }
    val isMinimized = index < 0
    val activeTop = nav.stack.lastOrNull { !it.exiting }
    val activeBelowTop = nav.stack.filter { !it.exiting }.let { if (it.size >= 2) it[it.size - 2] else null }
    val isTop = !isMinimized && entry === activeTop
    val keepSurface = isTop || (
        !isMinimized && entry.exiting &&
            !(entry.route is Route.Video && activeTop?.route is Route.Video)
        )
    val belowTop = !isMinimized && entry === activeBelowTop
    val slideDriver = activeTop?.takeIf { it.animating || it.previewing } ?: nav.stack.lastOrNull { it.exiting } ?: activeTop
    val topProgress: () -> Float = { slideDriver?.progress?.value ?: 1f }
    val slide = !isMinimized && !entry.expand && (entry === slideDriver || (slideDriver != null && !slideDriver.expand))
    val slideDriverIndex = if (slideDriver != null) nav.stack.indexOf(slideDriver) else -1
    val belowSlideDriver = !isMinimized && index >= 0 && slideDriverIndex > 0 && index == slideDriverIndex - 1
    val driverTransitioning = slideDriver != null &&
        (slideDriver.exiting || slideDriver.animating || slideDriver.previewing || slideDriver.belowFrozen)
    val backdropStyle by container.settings.predictiveBackBackdropStyle.collectAsStateWithLifecycle()
    val backdropExpanding = slideDriver?.expand == true
    // 四档互斥：模糊两种转场都用模糊；压暗两种转场都用遮罩；
    // COUI 风格页面切换压暗，卡片展开/返回模糊；无则都不生效。
    val routeBackdropBlur = when (backdropStyle) {
        PredictiveBackBackdropStyle.BLUR -> true
        PredictiveBackBackdropStyle.DIM -> false
        PredictiveBackBackdropStyle.BLUR_AND_DIM -> backdropExpanding
        PredictiveBackBackdropStyle.NONE -> false
    }
    val routeBackdropDim = when (backdropStyle) {
        PredictiveBackBackdropStyle.BLUR -> false
        PredictiveBackBackdropStyle.DIM -> true
        PredictiveBackBackdropStyle.BLUR_AND_DIM -> !backdropExpanding
        PredictiveBackBackdropStyle.NONE -> false
    }
    val routeBackdropActive = belowSlideDriver && slideDriver != null && (driverTransitioning || topProgress() < 1f)
    val routeBackdropProgress: () -> Float = { topProgress().coerceIn(0f, 1f) }
    val isPlaybackBackdrop = entry.route.isPlayback()
    val routeBackdropStyle = if (slideDriver?.expand == true && !isPlaybackBackdrop) {
        CardExpandTransitionDefaults.DefaultBackdropStyle.copy(blurEnabled = BlurEffectsEnabled)
    } else {
        CardExpandTransitionDefaults.DefaultBackdropStyle.copy(
            blurEnabled = BlurEffectsEnabled,
            minScale = 1f,
        )
    }
    val backdropSurface = pageContainerColor()
    val cornerShape = remember(screenCorner) { SquircleShape(screenCorner) }

    val covered by remember(isMinimized, index, nav.stack.size) {
        derivedStateOf {
            isMinimized || (index >= 0 && nav.stack.drop(index + 1).any {
                !it.exiting && !it.previewing && it.progress.value >= 1f
            })
        }
    }

    val freezePlaybackOnIosExit = !platformUsesOffscreenExpandCompositing && (entry.exiting || entry.previewing)
    val bypassExitSnapshot = entry.hasSurfaceView || (entry.route.isPlayback() && !freezePlaybackOnIosExit)
    val freezeSelf = !bypassExitSnapshot && (
        (!entry.route.isPlayback() && entry.expand && entry.animating) ||
            entry.exiting ||
            entry.previewing
        )
    val freezeBelow = belowSlideDriver &&
        !bypassExitSnapshot &&
        slideDriver != null &&
        slideDriver.belowFrozen &&
        !(entry.route == Route.Main && slideDriver.minimizingToOrb)
    val freezeSnapshot = freezeSelf || freezeBelow
    // iOS 退场期间 BiliPlayerSurface 会立即卸载 UIKitView 改画静态帧，允许快照就绪后折叠内容子树让出触摸命中。
    val hasPlatformView = entry.hasSurfaceView ||
        (entry.route.isPlayback() && !freezePlaybackOnIosExit) ||
        entry.route is Route.WebPage ||
        entry.route is Route.WebLogin ||
        entry.route is Route.WebProfileEdit
    val allowPointerThroughWhenFrozen = entry.exiting && !entry.previewing && !hasPlatformView

    // 退场动画期间只要内容子树仍处于放置状态（如 Android 播放页实时缩放或快照捕获前几帧），
    // 把实际树压到栈顶页面 zIndex 之下并将视觉输出镜像回顶层，确保触摸直接落到下方目标页面不中断。
    val frozenContentCollapsed = remember(entry) { mutableStateOf(false) }
    val mirrorToOverlay = entry.exiting &&
        !entry.previewing &&
        !entry.hasSurfaceView &&
        !frozenContentCollapsed.value &&
        !isMinimized
    val mirrorLayer = rememberGraphicsLayer()
    val layerZIndex = when {
        isMinimized -> -1f
        mirrorToOverlay -> 0.5f + index * 0.01f
        else -> 1f + index * 0.01f
    }

    val layer = Modifier
        .fillMaxSize()
        .zIndex(layerZIndex)
        .then(
            if (isTop) {
                Modifier
                    .pointerInput(nav, entry) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.any { it.pressed }) {
                                    nav.releaseFrozenBelowOnTouch()
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { } }
            } else {
                Modifier
            },
        )
        .then(
            if (mirrorToOverlay) {
                Modifier.drawWithContent {
                    if (!mirrorLayer.isReleased) {
                        mirrorLayer.record {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
            } else {
                Modifier
            },
        )
        .graphicsLayer {
            if (isMinimized) {
                alpha = 0f
                scaleX = 0f
                scaleY = 0f
                clip = false
                return@graphicsLayer
            }
            if (slide) {
                translationX = when {
                    entry === slideDriver -> (1f - progress()) * widthPx
                    isTop || belowTop -> -topProgress() * widthPx / RouteParallaxDivisor
                    else -> 0f
                }
                if (entry === slideDriver && progress() < 1f) {
                    shape = cornerShape
                    clip = true
                } else {
                    clip = false
                }
            }
        }
        .drawWithContent {
            if (!covered) {
                drawContent()
            }
        }
        .then(
            if (BlurEffectsEnabled && backdropStyle != PredictiveBackBackdropStyle.DIM) {
                Modifier.fastTransitionBackdrop(
                    active = { routeBackdropActive && routeBackdropBlur },
                    progress = { if (routeBackdropActive && routeBackdropBlur) routeBackdropProgress() else 0f },
                    style = routeBackdropStyle,
                    surfaceColor = backdropSurface,
                    freezeKey = slideDriver?.belowFrozen == true,
                )
            } else {
                Modifier
            },
        )
        .predictiveBackBackgroundScrim(
            active = { routeBackdropDim && routeBackdropActive },
            backProgress = { (1f - routeBackdropProgress()).coerceIn(0f, 1f) },
            maxAlpha = PredictiveBackMotionDefaults.BACK_SCRIM_MAX_ALPHA,
            color = Color.Black,
        )

    val transition = remember(entry) {
        RouteTransition(
            progress = progress,
            exiting = { entry.exiting || entry.previewing },
        )
    }

    val freeze = if (!entry.route.isPlayback() || !isTop) frozen else null
    val layerConfig = freeze?.configuration ?: screenConfig
    val freezeLayout = Modifier.layout { measurable, constraints ->
        val inner = if (freeze != null) Constraints.fixed(freeze.width, freeze.height) else constraints
        val placeable = measurable.measure(inner)
        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
    }

    // 非栈顶页仍留在组合树里，必须按 isTop 停用其返回分发器，避免后台页面抢走栈顶预测性返回。
    val routeDispatcherOwner = rememberNavigationEventDispatcherOwner(
        enabled = isTop,
        parent = LocalNavigationEventDispatcherOwner.current,
    )
    SideEffect {
        routeDispatcherOwner.navigationEventDispatcher.isEnabled = isTop
    }

    // 3x iPhone 屏以 2.25x（约 345 PPI，高于视网膜阈值）采样静态快照，2x iPad 维持 1.0x 原生分辨率：
    // 外观与 3x 无可分辨差异，但像素量与纹理上传减半、模糊开销降为 42%。
    val iosRetinaSnapshotScale = (2.25f / LocalDensity.current.density).coerceIn(0.67f, 1f)
    val exitRasterizeScale = when {
        platformUsesOffscreenExpandCompositing -> 1f
        freezeSelf && (entry.exiting || entry.previewing) -> if (entry.expand) iosRetinaSnapshotScale else 1f
        freezeBelow -> iosRetinaSnapshotScale
        else -> 0f
    }

    val verticalRailActive = LocalVerticalRailActive.current
    val sideSafe = LocalConsumedSideSafePadding.current
    val routeDir = LocalLayoutDirection.current
    val routeFullBleed = entry.route.isPlayback() && (!verticalRailActive || entry.isFullscreen)
    val needsRouteSidePad = verticalRailActive &&
        !routeFullBleed &&
        (sideSafe.left > 0.dp || sideSafe.right > 0.dp)
    val routePadStart = if (routeDir == LayoutDirection.Rtl) sideSafe.right else sideSafe.left
    val routePadEnd = if (routeDir == LayoutDirection.Rtl) sideSafe.left else sideSafe.right
    val routeSurfaceColor = pageContainerColor()
    val railBleedSlot = remember(entry) { mutableStateOf<(@Composable () -> Unit)?>(null) }

    val paddedRouteContent: @Composable () -> Unit = {
        Box(
            if (needsRouteSidePad) {
                Modifier.fillMaxSize().background(routeSurfaceColor)
            } else {
                Modifier.fillMaxSize()
            },
        ) {
            if (needsRouteSidePad) {
                railBleedSlot.value?.invoke()
            }
            CompositionLocalProvider(
                LocalVerticalRailBleedSlot provides if (needsRouteSidePad) railBleedSlot else null,
            ) {
                Box(
                    if (needsRouteSidePad) {
                        Modifier
                            .fillMaxSize()
                            .padding(start = routePadStart, end = routePadEnd)
                            .consumeWindowInsets(
                                WindowInsets.displayCutout
                                    .union(WindowInsets.navigationBars)
                                    .union(WindowInsets.statusBars)
                                    .only(WindowInsetsSides.Horizontal),
                            )
                    } else {
                        Modifier.fillMaxSize()
                    },
                ) {
                    RouteContent(
                        route = entry.route,
                        nav = nav,
                        container = container,
                        launchWebQrScanner = launchWebQrScanner.takeIf { isTop },
                        pendingWebQrScan = pendingWebQrScan.takeIf { isTop },
                        pendingWebQrScanId = pendingWebQrScanId,
                        onPendingWebQrScanHandled = if (isTop) onPendingWebQrScanHandled else ({}),
                    )
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalRouteTransition provides transition,
        LocalRouteIsTop provides isTop,
        LocalRouteKeepSurface provides keepSurface,
        LocalRouteMinimized provides isMinimized,
        LocalNavEntry provides entry,
        LocalScreenConfig provides layerConfig,
        LocalNavigationEventDispatcherOwner provides routeDispatcherOwner,
        LocalTransitionFastGlass provides (
            platformReduceExitRouteBlur &&
                (entry.exiting || entry.animating || entry.previewing || entry.belowFrozen || (belowSlideDriver && driverTransitioning))
            ),
    ) {
        Box(layer.then(freezeLayout)) {
            if (entry.hasExpandOrigin || entry.route.isPlayback() || entry.route is Route.Opus) {
                ExpandLayer(entry, screenCorner, progress, { entry.fade.value }, { entry.offset.value }) {
                    ExitSnapshotHost(
                        exiting = freezeSnapshot,
                        hasSurfaceView = bypassExitSnapshot,
                        allowPointerThroughWhenFrozen = allowPointerThroughWhenFrozen,
                        rasterizeScale = exitRasterizeScale,
                        deferCaptureFrame = freezePlaybackOnIosExit && entry.route.isPlayback(),
                        collapsedState = frozenContentCollapsed,
                    ) {
                        paddedRouteContent()
                    }
                }
            } else {
                ExitSnapshotHost(
                    exiting = freezeSnapshot,
                    hasSurfaceView = bypassExitSnapshot,
                    allowPointerThroughWhenFrozen = allowPointerThroughWhenFrozen,
                    rasterizeScale = exitRasterizeScale,
                    collapsedState = frozenContentCollapsed,
                ) {
                    paddedRouteContent()
                }
            }
        }
        if (mirrorToOverlay) {
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(1f + index * 0.01f)
                    .drawBehind {
                        progress()
                        entry.fade.value
                        entry.offset.value
                        if (!mirrorLayer.isReleased) {
                            drawLayer(mirrorLayer)
                        }
                    },
            )
        }
    }
}

@Composable
private fun RouteContent(
    route: Route,
    nav: NavState,
    container: AppContainer,
    launchWebQrScanner: (() -> Unit)?,
    pendingWebQrScan: String?,
    pendingWebQrScanId: Long,
    onPendingWebQrScanHandled: () -> Unit,
) {
    when (route) {
        Route.Main -> MainShell(nav, container)
        is Route.Video -> VideoScreen(
            container = container,
            nav = nav,
            bvid = route.bvid,
            startPositionMs = route.startSec * 1000,
            initialCid = route.cid,
            commentRootId = route.commentRootId,
            commentTargetId = route.commentTargetId,
            commentMatchAuthor = route.commentMatchAuthor,
            commentMatchText = route.commentMatchText,
            commentMatchMid = route.commentMatchMid,
            offline = route.offline,
            promoted = route.promoted,
            cover = route.cover,
            initialAspect = route.initialAspect,
        )
        is Route.LiveRoom -> LiveRoomScreen(container, nav, route.roomId)
        is Route.Space -> SpaceScreen(nav, container, route.mid)
        is Route.SpaceCollection -> SpaceCollectionScreen(
            nav = nav,
            container = container,
            mid = route.mid,
            collectionId = route.collectionId,
            isSeason = route.isSeason,
            title = route.title,
            total = route.total,
        )
        Route.History -> HistoryScreen(container, nav)
        Route.Favorites -> FavoriteFoldersScreen(container, nav)
        is Route.FavoriteFolder -> FavoriteFolderScreen(container, nav, route.mediaId, route.title)
        Route.WatchLater -> WatchLaterScreen(container, nav)
        Route.Downloads -> DownloadsScreen(container, nav)
        Route.Following -> FollowingScreen(container, nav)
        Route.ToyLibrary -> ToyLibraryScreen(container, nav)
        Route.Settings -> SettingsScreen(container, nav)
        is Route.SettingsCategory -> SettingsCategoryScreen(container, nav, route.categoryKey)
        Route.StatsOverlaySettings -> StatsOverlaySettingsScreen(container, nav)
        Route.WideScreenSettings -> WideScreenSettingsScreen(container, nav)
        Route.LandscapeSplitLayoutSettings ->
            LandscapeSplitLayoutSettingsScreen(container, nav)
        Route.BlockManager -> BlockManagerScreen(container, nav)
        Route.About -> AboutScreen(container, nav)
        is Route.Pgc -> PgcScreen(container, nav, route.seasonId, route.epId, route.startSec * 1000, route.offline)
        Route.Messages -> MessageScreen(container, nav)
        Route.BangumiFollow -> BangumiFollowScreen(container, nav)
        Route.Login -> LoginScreen(container, nav)
        Route.WebQrAuthorization -> WebQrAuthorizationScreen(
            container = container,
            nav = nav,
            launchWebQrScanner = launchWebQrScanner,
            pendingWebQrScan = pendingWebQrScan,
            pendingWebQrScanId = pendingWebQrScanId,
            onPendingWebQrScanHandled = onPendingWebQrScanHandled,
        )
        Route.AppLogin -> LoginScreen(container, nav, appOnly = true)
        Route.AppCredentialLogin -> AppCredentialLoginScreen(container, nav)
        Route.AppCredentialAccountLogin -> AppCredentialLoginScreen(container, nav, standalone = true)
        Route.WebLogin -> WebLoginScreen(container, nav)
        Route.WebProfileEdit -> WebProfileEditScreen(container, nav)
        is Route.EmoteManager -> EmoteManagerScreen(container, nav, route.url)
        is Route.WebPage -> InAppWebScreen(container, nav, route.url, route.title, route.impersonateBiliApp)
        Route.Update -> UpdateScreen(container, nav)
        is Route.Article -> ArticleScreen(
            container = container,
            nav = nav,
            cvId = route.cvId,
            initialTitle = route.title,
            commentRootId = route.commentRootId,
            commentTargetId = route.commentTargetId,
            commentMatchAuthor = route.commentMatchAuthor,
            commentMatchText = route.commentMatchText,
            commentMatchMid = route.commentMatchMid,
        )
        is Route.Opus -> DynamicDetailScreen(
            container = container,
            nav = nav,
            dynamicId = route.dynamicId,
            commentRootId = route.commentRootId,
            commentTargetId = route.commentTargetId,
            commentMatchAuthor = route.commentMatchAuthor,
            commentMatchText = route.commentMatchText,
            commentMatchMid = route.commentMatchMid,
        )
        is Route.Chat -> ChatScreen(container, nav, route.talkerId, route.talkerName, route.talkerFace)
        is Route.Search -> SearchScreen(container, nav, route.query)
    }
}

private class BlurTierBuffer {
    var width: Int = 0
    var height: Int = 0
    var rasterBitmap: ImageBitmap? = null

    fun reset(layer: GraphicsLayer) {
        width = 0
        height = 0
        rasterBitmap = null
        if (!layer.isReleased) {
            layer.setOffscreenCaching(false)
            layer.renderEffect = null
        }
    }
}

private class FastBackdropCaptureState {
    var captured: Boolean = false
    var freezeKey: Boolean = false
    val mid = BlurTierBuffer()
    val heavy = BlurTierBuffer()
    private var featherSize: Size = Size.Zero
    private var featherSurface: Color = Color.Unspecified
    private var featherEdgeX: Float = 0f
    private var featherEdgeY: Float = 0f
    private var topBrush: Brush? = null
    private var bottomBrush: Brush? = null
    private var leftBrush: Brush? = null
    private var rightBrush: Brush? = null

    fun drawEdgeFeathers(
        scope: DrawScope,
        drawSize: Size,
        surface: Color,
        edgeX: Float,
        edgeY: Float,
        alpha: Float,
    ) {
        if (alpha <= 0.005f || (edgeX <= 0f && edgeY <= 0f)) return
        if (topBrush == null ||
            featherSize != drawSize ||
            featherSurface != surface ||
            featherEdgeX != edgeX ||
            featherEdgeY != edgeY
        ) {
            featherSize = drawSize
            featherSurface = surface
            featherEdgeX = edgeX
            featherEdgeY = edgeY
            val pad = 2f
            topBrush = if (edgeY > 0f) {
                Brush.verticalGradient(
                    0.0f to surface,
                    0.35f to surface.copy(alpha = surface.alpha * 0.65f),
                    0.70f to surface.copy(alpha = surface.alpha * 0.22f),
                    1.0f to Color.Transparent,
                    startY = pad.coerceAtMost(edgeY * 0.5f),
                    endY = edgeY,
                )
            } else {
                null
            }
            bottomBrush = if (edgeY > 0f) {
                val startY = (drawSize.height - edgeY).coerceAtLeast(0f)
                val endY = (drawSize.height - pad).coerceAtLeast(startY + 1f)
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.30f to surface.copy(alpha = surface.alpha * 0.22f),
                    0.65f to surface.copy(alpha = surface.alpha * 0.65f),
                    1.0f to surface,
                    startY = startY,
                    endY = endY,
                )
            } else {
                null
            }
            leftBrush = if (edgeX > 0f) {
                Brush.horizontalGradient(
                    0.0f to surface,
                    0.35f to surface.copy(alpha = surface.alpha * 0.65f),
                    0.70f to surface.copy(alpha = surface.alpha * 0.22f),
                    1.0f to Color.Transparent,
                    startX = pad.coerceAtMost(edgeX * 0.5f),
                    endX = edgeX,
                )
            } else {
                null
            }
            rightBrush = if (edgeX > 0f) {
                val startX = (drawSize.width - edgeX).coerceAtLeast(0f)
                val endX = (drawSize.width - pad).coerceAtLeast(startX + 1f)
                Brush.horizontalGradient(
                    0.0f to Color.Transparent,
                    0.30f to surface.copy(alpha = surface.alpha * 0.22f),
                    0.65f to surface.copy(alpha = surface.alpha * 0.65f),
                    1.0f to surface,
                    startX = startX,
                    endX = endX,
                )
            } else {
                null
            }
        }
        val bleed = 8f
        topBrush?.let {
            scope.drawRect(
                brush = it,
                topLeft = Offset(-bleed, -bleed),
                size = Size(drawSize.width + bleed * 2f, edgeY + bleed),
                alpha = alpha,
            )
        }
        bottomBrush?.let {
            val y = (drawSize.height - edgeY).coerceAtLeast(0f)
            scope.drawRect(
                brush = it,
                topLeft = Offset(-bleed, y),
                size = Size(drawSize.width + bleed * 2f, drawSize.height - y + bleed),
                alpha = alpha,
            )
        }
        leftBrush?.let {
            scope.drawRect(
                brush = it,
                topLeft = Offset(-bleed, -bleed),
                size = Size(edgeX + bleed, drawSize.height + bleed * 2f),
                alpha = alpha,
            )
        }
        rightBrush?.let {
            val x = (drawSize.width - edgeX).coerceAtLeast(0f)
            scope.drawRect(
                brush = it,
                topLeft = Offset(x, -bleed),
                size = Size(drawSize.width - x + bleed, drawSize.height + bleed * 2f),
                alpha = alpha,
            )
        }
    }
}

private fun ContentDrawScope.recordBlurTier(
    layer: GraphicsLayer,
    buffer: BlurTierBuffer,
    downscale: Float,
    effect: BlurEffect,
) {
    val scaledW = (size.width * downscale).roundToInt().coerceAtLeast(1)
    val scaledH = (size.height * downscale).roundToInt().coerceAtLeast(1)
    val sx = scaledW / size.width
    val sy = scaledH / size.height
    layer.setRectOutline(Offset.Zero, Size(scaledW.toFloat(), scaledH.toFloat()))
    layer.clip = true
    layer.setOffscreenCaching(platformUsesOffscreenExpandCompositing)
    layer.renderEffect = effect
    layer.record(size = IntSize(scaledW, scaledH)) {
        withTransform({ scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) }) {
            this@recordBlurTier.drawContent()
        }
    }
    buffer.rasterBitmap = if (platformUsesOffscreenExpandCompositing) {
        null
    } else {
        rasterizeLayerToImageBitmap(layer, scale = 1f)
    }
    buffer.width = scaledW
    buffer.height = scaledH
}

private fun DrawScope.drawBlurTier(
    layer: GraphicsLayer,
    buffer: BlurTierBuffer,
    alpha: Float,
) {
    val bmp = buffer.rasterBitmap
    if (bmp != null) {
        drawImage(
            image = bmp,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(
                size.width.roundToInt().coerceAtLeast(1),
                size.height.roundToInt().coerceAtLeast(1),
            ),
            alpha = alpha,
        )
    } else if (buffer.width > 0 && buffer.height > 0 && !layer.isReleased) {
        layer.alpha = alpha
        val invX = size.width / buffer.width
        val invY = size.height / buffer.height
        withTransform({ scale(scaleX = invX, scaleY = invY, pivot = Offset.Zero) }) {
            drawLayer(layer)
        }
    }
}

private fun DrawScope.drawBackdropLayers(
    p: Float,
    canBlur: Boolean,
    captureState: FastBackdropCaptureState,
    midLayer: GraphicsLayer,
    heavyLayer: GraphicsLayer,
    drawOriginal: () -> Unit,
) {
    if (!canBlur || !captureState.captured) {
        drawOriginal()
        return
    }
    val hasMidTier = captureState.mid.rasterBitmap != null ||
        (captureState.mid.width > 0 && !midLayer.isReleased)
    val midPivot = 0.25f
    if (hasMidTier) {
        if (p < midPivot) {
            drawOriginal()
            val midAlpha = (p / midPivot).coerceIn(0f, 1f)
            if (midAlpha > 0.005f) {
                drawBlurTier(midLayer, captureState.mid, midAlpha)
            }
        } else {
            val heavyAlpha = ((p - midPivot) / (1f - midPivot)).coerceIn(0f, 1f)
            if (heavyAlpha < 0.99f) {
                drawBlurTier(midLayer, captureState.mid, 1f)
            }
            if (heavyAlpha > 0.005f) {
                drawBlurTier(heavyLayer, captureState.heavy, heavyAlpha)
            }
        }
    } else {
        if (p < 0.99f) drawOriginal()
        drawBlurTier(heavyLayer, captureState.heavy, p)
    }
}

/**
 * 低负载转场底层模糊（无限底布 + 仅组件缩放方案）：
 * - 使用「中度 + 重度」两档固定降采样 BlurEffect，每次转场仅录制一次底层图层并按进度两段叠化，
 *   兼顾 120Hz 流畅度与真实磨砂观感；
 * - 底层需要缩进时（如推荐首页），全屏始终铺满同色底布，仅对内部组件做居中缩进，并在录制模糊前对
 *   触及屏幕上下/左右边缘的内容做柔和羽化，消除页面外框裁切感与半截卡片硬切边。
 */
@Composable
private fun Modifier.fastTransitionBackdrop(
    active: () -> Boolean,
    progress: () -> Float,
    style: CardExpandBackdropStyle,
    surfaceColor: Color,
    freezeKey: Boolean,
): Modifier {
    val density = LocalDensity.current
    val maxBlurRadiusPx = with(density) { style.maxBlurRadius.toPx() }
    val useBlur = style.blurEnabled && isPredictiveBackBlurSupported() && maxBlurRadiusPx > 0f
    val midLayer = rememberGraphicsLayer()
    val heavyLayer = rememberGraphicsLayer()
    val midDownscale = if (platformUsesOffscreenExpandCompositing) 0.3f else 0.25f
    val heavyDownscale = if (platformUsesOffscreenExpandCompositing) 0.2f else 0.15f
    val midBlurRadiusPx = with(density) { 10.dp.toPx() }.coerceAtMost(maxBlurRadiusPx * 0.45f)
    val featherEdgeXPx = with(density) { 28.dp.toPx() }
    val featherEdgeYPx = with(density) { 38.dp.toPx() }
    val midEffect = remember(midBlurRadiusPx, useBlur) {
        if (useBlur && midBlurRadiusPx > 0f) {
            val r = (midBlurRadiusPx * midDownscale).coerceAtLeast(1f)
            BlurEffect(r, r, TileMode.Clamp)
        } else {
            null
        }
    }
    val heavyEffect = remember(maxBlurRadiusPx, useBlur) {
        if (useBlur) {
            val r = (maxBlurRadiusPx * heavyDownscale).coerceAtLeast(1f)
            BlurEffect(r, r, TileMode.Clamp)
        } else {
            null
        }
    }
    val captureState = remember { FastBackdropCaptureState() }

    return drawWithContent {
        if (!active()) {
            if (captureState.captured) {
                captureState.captured = false
                captureState.mid.reset(midLayer)
                captureState.heavy.reset(heavyLayer)
            }
            drawContent()
            return@drawWithContent
        }
        val p = progress().coerceIn(0f, 1f)
        if (!useBlur) {
            drawContent()
            val scrimAlpha = (style.fallbackScrimMaxAlpha * p).coerceIn(0f, 1f)
            if (scrimAlpha > 0.001f) {
                drawRect(style.fallbackScrimColor, alpha = style.fallbackScrimColor.alpha * scrimAlpha)
            }
            return@drawWithContent
        }

        val minScale = style.minScale.coerceIn(0.5f, 1f)
        val scale = 1f - (1f - minScale) * p
        val edgeX = minOf(featherEdgeXPx, size.width * 0.12f)
        val edgeY = minOf(featherEdgeYPx, size.height * 0.10f)
        val infiniteBackdropScale = minScale < 0.999f
        val canBlur = p > 0.01f && !heavyLayer.isReleased && size.width >= 4f && size.height >= 4f && heavyEffect != null

        if (canBlur) {
            val targetHeavyW = (size.width * heavyDownscale).roundToInt().coerceAtLeast(1)
            val targetHeavyH = (size.height * heavyDownscale).roundToInt().coerceAtLeast(1)
            if (!captureState.captured ||
                captureState.heavy.width != targetHeavyW ||
                captureState.heavy.height != targetHeavyH ||
                captureState.freezeKey != freezeKey
            ) {
                if (midEffect != null && !midLayer.isReleased) {
                    recordBlurTier(midLayer, captureState.mid, midDownscale, midEffect)
                } else {
                    captureState.mid.reset(midLayer)
                }
                recordBlurTier(heavyLayer, captureState.heavy, heavyDownscale, heavyEffect)
                captureState.captured = true
                captureState.freezeKey = freezeKey
            }
        }

        if (infiniteBackdropScale && scale < 0.999f) {
            drawRect(surfaceColor)
        }

        withTransform({
            if (scale != 1f) scale(scaleX = scale, scaleY = scale, pivot = center)
        }) {
            drawBackdropLayers(p, canBlur, captureState, midLayer, heavyLayer) {
                this@drawWithContent.drawContent()
            }
            // 在模糊完成后再对缩放边界做多段渐变羽化，避免先羽化后模糊把彩色模糊晕染重新扩散到裁切边形成硬线。
            if (infiniteBackdropScale && scale < 0.999f) {
                captureState.drawEdgeFeathers(
                    scope = this,
                    drawSize = size,
                    surface = surfaceColor,
                    edgeX = edgeX,
                    edgeY = edgeY,
                    alpha = (p / 0.12f).coerceIn(0f, 1f),
                )
            }
        }

        val scrimAlpha = (style.blurScrimMaxAlpha * p).coerceIn(0f, 1f)
        if (scrimAlpha > 0.001f) {
            drawRect(style.blurScrimColor, alpha = style.blurScrimColor.alpha * scrimAlpha)
        }
    }
}
