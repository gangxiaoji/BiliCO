package erl.bilico.ui

import erl.bilico.platform.showToast
import erl.bilico.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.uptimeMillis
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.data.settings.HomeTabType
import erl.bilico.data.settings.HomeTopBarShortcut
import erl.bilico.data.settings.MessageBadgeMode
import erl.bilico.data.settings.totalFor
import erl.bilico.di.AppContainer
import erl.bilico.player.PlaybackBridge
import erl.bilico.feature.dynamic.DynamicFilters
import erl.bilico.feature.dynamic.DynamicPublishOverlay
import erl.bilico.feature.dynamic.DynamicScreen
import erl.bilico.feature.dynamic.DynamicScrollStates
import erl.bilico.feature.dynamic.rememberDynamicScrollStates
import erl.bilico.feature.feed.FeedScreen
import erl.bilico.feature.feed.FeedScrollStates
import erl.bilico.feature.feed.rememberFeedScrollStates
import erl.bilico.feature.me.MeScreen
import erl.bilico.feature.me.ProfileEditHost
import erl.bilico.feature.rank.RANKING_SECTIONS
import erl.bilico.feature.search.HomeSearchOverlay
import erl.bilico.feature.search.SearchSortMenuHost
import erl.bilico.feature.search.SearchViewModel
import erl.bilico.feature.search.showingResults
import io.github.suqi8.coui.kmp.anim.COUIInEase
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.anim.COUIOutEase
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.LocalPlatformBottomBarMaterialEnabled
import io.github.suqi8.coui.kmp.basic.LocalTransitionFastGlass
import io.github.suqi8.coui.kmp.basic.ProvideAppBarMaterialRecorder
import io.github.suqi8.coui.kmp.basic.rememberSearchResultsTransitionState
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayeredBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Close
import io.github.suqi8.coui.kmp.icon.extended.Settings
import erl.bilico.ui.components.MenuEditIcon
import erl.bilico.ui.components.NavDynamicFilledIcon
import erl.bilico.ui.components.NavDynamicOutlineIcon
import erl.bilico.ui.components.NavHomeFilledIcon
import erl.bilico.ui.components.NavHomeOutlineIcon
import erl.bilico.ui.components.NavMeFilledIcon
import erl.bilico.ui.components.NavMeOutlineIcon
import kotlin.math.abs

/** 底栏切页的交叉淡入时长。 */
internal const val MainTabFadeMillis = 220

/** 搜索整屏面板淡入淡出时长（与 Cobo COUI `SearchPanelFadeMillis` 一致）。 */
private const val SearchPanelFadeMillis = 220

/** 顶栏标题行高度；与 [TopAppBarDefaults.CollapsedHeight]（52dp）对齐。 */
internal val TitleRowHeight = TopAppBarDefaults.CollapsedHeight

/** 底栏三格：推荐、动态、我的。直播收进推荐页顶部的分段胶囊里。 */
internal val tabTitles = listOf("推荐", "动态", "我的")

@Composable
fun MainShell(nav: NavState, container: AppContainer) {
    val tab = nav.mainTab
    val holder = rememberSaveableStateHolder()
    val backdrop = rememberLayerBackdrop()
    val mainBarLayer = rememberLayerBackdrop(upstream = backdrop)
    val mainBarBackdrop = rememberLayeredBackdrop(
        parent = backdrop,
        overlay = mainBarLayer,
    )
    val searchBackdrop = rememberLayerBackdrop()
    val topBarBounds = remember { TopBarBounds() }
    var feedCollapse by remember { mutableFloatStateOf(0f) }
    var dynamicCollapse by remember { mutableFloatStateOf(0f) }
    var dynamicFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    var feedRefreshTick by remember { mutableIntStateOf(0) }
    var dynamicRefreshTick by remember { mutableIntStateOf(0) }

    val searchHideHot by container.settings.searchHideHot.collectAsStateWithLifecycle()
    val searchHideSuggest by container.settings.searchHideSuggest.collectAsStateWithLifecycle()
    val searchViewModel: SearchViewModel = viewModel {
        SearchViewModel(
            repository = container.search,
            initialHideHot = container.settings.searchHideHot.value,
            initialHideSuggest = container.settings.searchHideSuggest.value,
        )
    }
    val searchState by searchViewModel.state.collectAsStateWithLifecycle()
    val searchHistory by container.settings.searchHistory.collectAsStateWithLifecycle()
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val panelProgress = remember { Animatable(0f) }
    val panelAlpha = remember { Animatable(0f) }
    val showingResults = searchState.showingResults()
    val panelMounted by remember {
        derivedStateOf {
            searchExpanded || panelProgress.value > 0.001f || panelAlpha.value > 0.001f
        }
    }
    val feedPanelCovering = tab == 0 && panelMounted
    LaunchedEffect(searchHideHot, searchHideSuggest) {
        searchViewModel.updatePreferences(
            hideHot = searchHideHot,
            hideSuggest = searchHideSuggest,
            loadHotImmediately = feedPanelCovering,
        )
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val openFeedSearch: () -> Unit = {
        searchViewModel.reset()
        searchExpanded = true
    }
    val cancelFeedSearch: () -> Unit = {
        keyboard?.hide()
        focusManager.clearFocus()
        searchExpanded = false
    }
    val submitHomeSearch: (String) -> Unit = { raw ->
        val keyword = raw.trim()
        if (keyword.isNotEmpty()) {
            keyboard?.hide()
            focusManager.clearFocus()
            container.settings.addSearchHistory(keyword)
            searchViewModel.submit(keyword)
        }
    }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            panelProgress.snapTo(1f)
            panelAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = SearchPanelFadeMillis, easing = COUIInEase),
            )
        } else if (panelProgress.value > 0f || panelAlpha.value > 0f) {
            panelAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = SearchPanelFadeMillis, easing = COUIOutEase),
            )
            panelProgress.snapTo(0f)
            if (!searchExpanded) {
                searchViewModel.reset()
            }
        }
    }

    LaunchedEffect(tab) {
        if (tab != 0 && (searchExpanded || panelProgress.value > 0f || panelAlpha.value > 0f)) {
            keyboard?.hide()
            focusManager.clearFocus()
            searchExpanded = false
            panelProgress.snapTo(0f)
            panelAlpha.snapTo(0f)
            searchViewModel.reset()
        }
    }

    // 排序菜单只属于结果态：退回发现/建议页或清空提交词时收起，避免漂浮在没有锚点的位置。
    LaunchedEffect(showingResults) {
        if (!showingResults) sortMenuExpanded = false
    }

    val searchTransition = rememberSearchResultsTransitionState(
        showingResults = showingResults,
        loading = searchState.isLoading,
        queryKey = searchState.submitted,
    )

    val verticalRailActive = LocalVerticalRailActive.current
    val railController = LocalVerticalRailController.current
    val railCameraCenterY = LocalVerticalRailCameraCenterY.current
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val railHeaderTopPad = if (verticalRailActive) {
        if (railCameraCenterY != null) {
            (railCameraCenterY - statusBarTopDp - TitleRowHeight / 2f).coerceAtLeast(0.dp)
        } else {
            (12.dp - statusBarTopDp).coerceAtLeast(0.dp)
        }
    } else {
        0.dp
    }
    val topBarHeight = pinnedHeight(TitleRowHeight) + railHeaderTopPad
    val account by container.session.account.collectAsStateWithLifecycle()
    LaunchedEffect(account?.mid, tab) {
        if (account != null) container.messages.refreshUnread(force = false)
    }
    var dynamicComposerOpen by remember { mutableStateOf(false) }
    var editProfileOpen by remember { mutableStateOf(false) }
    val homeTabsLayout by container.settings.feed.homeTabs.collectAsStateWithLifecycle()
    val singleRowFeedTopBar by container.settings.feed.singleRowTopBar.collectAsStateWithLifecycle()
    val homeTopBarShortcuts by container.settings.feed.homeTopBarShortcuts.collectAsStateWithLifecycle()
    val rankingSectionStyle by container.settings.feed.rankingSectionStyle.collectAsStateWithLifecycle()
    val rankingSectionArrow by container.settings.feed.rankingSectionArrow.collectAsStateWithLifecycle()
    val rankingSectionRid by container.settings.feed.rankingSectionRid.collectAsStateWithLifecycle()
    val rankingSectionIndex = remember(rankingSectionRid) {
        RANKING_SECTIONS.indexOfFirst { it.rid == rankingSectionRid }.coerceAtLeast(0)
    }
    val onRankingSectionSelect: (Int) -> Unit = { idx ->
        RANKING_SECTIONS.getOrNull(idx)?.let { container.settings.feed.setRankingSectionRid(it.rid) }
    }
    val feedTabs = remember(homeTabsLayout) { homeTabsLayout.visibleTabs() }
    val feedTabLabels = remember(feedTabs) { feedTabs.map { it.label } }
    var segment by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(feedTabs.size) {
        if (segment >= feedTabs.size) segment = (feedTabs.size - 1).coerceAtLeast(0)
    }
    val feedPager = rememberPagerState(
        initialPage = segment.coerceIn(0, (feedTabs.size - 1).coerceAtLeast(0)),
        pageCount = { feedTabs.size },
    )
    val safeDynamicFilterIndex = dynamicFilterIndex.coerceIn(0, (DynamicFilters.size - 1).coerceAtLeast(0))
    LaunchedEffect(safeDynamicFilterIndex) {
        if (dynamicFilterIndex != safeDynamicFilterIndex) dynamicFilterIndex = safeDynamicFilterIndex
    }
    val dynamicPager = rememberPagerState(initialPage = safeDynamicFilterIndex, pageCount = { DynamicFilters.size })
    val feedScrollStates = rememberFeedScrollStates()
    val dynamicScrollStates = rememberDynamicScrollStates()
    val meListState = rememberLazyListState()
    val searchListState = rememberLazyGridState()

    val pageDensity = LocalDensity.current
    val titleHeightPx = with(pageDensity) { TitleRowHeight.toPx() }
    val feedHasTwoRow = feedTabs.size > 1 && !singleRowFeedTopBar
    val dynamicNeedsTwoRow = true
    val hasTwoRowTopBar = feedHasTwoRow || dynamicNeedsTwoRow
    val currentTabHasTwoRow = (tab == 0 && feedHasTwoRow) || (tab == 1 && dynamicNeedsTwoRow)
    val feedCollapsedFraction: () -> Float = {
        if (searchExpanded || !feedHasTwoRow) 0f else (feedCollapse / titleHeightPx).coerceIn(0f, 1f)
    }
    val dynamicCollapsedFraction: () -> Float = {
        (dynamicCollapse / titleHeightPx).coerceIn(0f, 1f)
    }
    val collapseShown = remember { Animatable(0f) }
    var wasSearchExpanded by remember { mutableStateOf(searchExpanded) }
    var previousTab by remember { mutableIntStateOf(tab) }
    var previousTabHadTwoRow by remember { mutableStateOf(currentTabHasTwoRow) }
    LaunchedEffect(tab, searchExpanded, feedHasTwoRow, dynamicNeedsTwoRow, account != null, titleHeightPx) {
        val tabChanged = previousTab != tab
        val cameFromTwoRow = previousTabHadTwoRow
        previousTab = tab
        previousTabHadTwoRow = currentTabHasTwoRow
        val searchTransition = (wasSearchExpanded != searchExpanded) || (searchExpanded && collapseShown.value > 0f)
        wasSearchExpanded = searchExpanded
        var firstEmission = true
        snapshotFlow {
            if (!hasTwoRowTopBar) {
                (dynamicCollapse / titleHeightPx).coerceIn(0f, 1f)
            } else if (tab == 0 && searchExpanded) {
                0f
            } else {
                when (tab) {
                    0 -> (feedCollapse / titleHeightPx).coerceIn(0f, 1f)
                    1 -> (dynamicCollapse / titleHeightPx).coerceIn(0f, 1f)
                    else -> 0f
                }
            }
        }
            .distinctUntilChanged()
            .collectLatest { target ->
                val snapBetweenSingleAndTwoRow =
                    firstEmission && tabChanged && (!cameFromTwoRow || !currentTabHasTwoRow)
                val animate = !snapBetweenSingleAndTwoRow && (
                    (firstEmission && (tabChanged || searchTransition)) ||
                        abs(target - collapseShown.value) > 0.6f
                    )
                firstEmission = false
                if (animate) {
                    collapseShown.animateTo(target, tween(MainTabFadeMillis))
                } else {
                    collapseShown.snapTo(target)
                }
            }
    }
    val collapsed: () -> Float = { collapseShown.value }

    val onMainTab by remember(nav) {
        derivedStateOf { nav.stack.lastOrNull { !it.exiting }?.route == Route.Main }
    }
    // 首页带着融合球点开新视频时，进场这一秒里底栏不该先把融合球收起来再放回去：
    // 那三个弹簧会把整条底栏连同它背后的模糊层一起拖着重画。
    val rawOrbVisible = nav.minimizedEntry != null || nav.isMinimizingToOrb
    val enteringOverMain by remember(nav) {
        derivedStateOf {
            val topEntry = nav.stack.lastOrNull { !it.exiting }
            nav.stack.count { !it.exiting } == 2 && topEntry != null && topEntry.expand &&
                !topEntry.previewing && topEntry.progress.value < 1f
        }
    }
    var settledOrbVisible by remember { mutableStateOf(rawOrbVisible) }
    SideEffect { if (!enteringOverMain) settledOrbVisible = rawOrbVisible }

    val searchFullyCovered by remember {
        derivedStateOf {
            tab == 0 && searchExpanded && panelAlpha.value >= 0.999f && panelProgress.value >= 0.999f
        }
    }
    val searchPanelSettled by remember {
        derivedStateOf { panelAlpha.value >= 0.999f && panelProgress.value >= 0.999f }
    }

    val context = LocalPlatformContext.current
    val freezeStaticForOrbMinimize =
        !erl.bilico.platform.platformUsesOffscreenExpandCompositing &&
            nav.stack.any { (it.exiting || it.previewing) && it.minimizingToOrb && it.belowFrozen } &&
            !feedPanelCovering
    val orbFreezeScale = (2.25f / pageDensity.density).coerceIn(0.67f, 1f)
    Box(Modifier.fillMaxSize()) {
        // Layer 1~3：首页内容 + 常态顶栏 + 悬浮底栏。整个搜索面板覆盖周期只冻结一次快照：
        // 完全遮盖后在外层跳过 blit，关闭首帧直接复用已缓存快照，避免收起首帧重复录制整屏。
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent { if (!searchFullyCovered) drawContent() },
        ) {
            ExitSnapshotHost(
                exiting = feedPanelCovering,
                hasSurfaceView = false,
                rasterizeScale = 1f,
            ) {
                Box(Modifier.fillMaxSize()) {
                    // Layer 1: 页面主内容
                    CompositionLocalProvider(LocalTopBarBounds provides topBarBounds) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {}
                        .layerBackdropIf(BlurEffectsEnabled, backdrop)
                        .background(pageContainerColor())
                        .then(if (feedPanelCovering) Modifier.clearAndSetSemantics {} else Modifier),
                ) {
                ExitSnapshotHost(
                    exiting = freezeStaticForOrbMinimize,
                    hasSurfaceView = false,
                    rasterizeScale = orbFreezeScale,
                ) {
                Crossfade(
                    targetState = tab,
                    animationSpec = tween(MainTabFadeMillis),
                    modifier = Modifier.fillMaxSize(),
                    label = "mainTabPage",
                ) { page ->
                    holder.SaveableStateProvider(page) {
                        when (page) {
                            0 -> FeedScreen(
                                container = container,
                                nav = nav,
                                topInset = topBarHeight,
                                tabs = feedTabs,
                                segment = segment,
                                onSegment = { segment = it },
                                onCollapse = { feedCollapse = it },
                                pagerState = feedPager,
                                refreshTick = feedRefreshTick,
                                scrollStates = feedScrollStates,
                                rankingSectionIndex = rankingSectionIndex,
                                onRankingSectionSelect = onRankingSectionSelect,
                                rankingSectionStyle = rankingSectionStyle,
                                singleRowTopBar = singleRowFeedTopBar,
                            )

                            1 -> DynamicScreen(
                                container = container,
                                nav = nav,
                                topInset = topBarHeight,
                                filterIndex = safeDynamicFilterIndex,
                                onFilterSelect = { dynamicFilterIndex = it },
                                pagerState = dynamicPager,
                                onCollapse = { dynamicCollapse = it },
                                refreshTick = dynamicRefreshTick,
                                scrollStates = dynamicScrollStates,
                                isTabActive = tab == 1,
                            )

                            else -> MeScreen(
                                container = container,
                                nav = nav,
                                topInset = topBarHeight,
                                listState = meListState,
                                onEditProfile = {
                                    if (account == null) showToast(context, "登录后可用")
                                    else editProfileOpen = true
                                },
                            )
                        }
                    }
                }
                }
            }
        }

        // Layer 2: 顶栏模糊材质层 + 分段胶囊行（在搜索面板之下，展开时会被面板盖住）
        ExitSnapshotHost(
            exiting = freezeStaticForOrbMinimize,
            hasSurfaceView = false,
            rasterizeScale = orbFreezeScale,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        ) {
        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
            LocalEdgeToEdge provides true,
        ) {
            PinnedBarDensity {
                ProvideAppBarMaterialRecorder(if (BlurEffectsEnabled && !platformUseVeiledAppBarBackdrop) mainBarLayer else null) {
                    MainBarUnderlay(
                    tab = tab,
                    loggedIn = account != null,
                    collapsed = collapsed,
                    feedTabs = feedTabs,
                    feedTabLabels = feedTabLabels,
                    feedPager = feedPager,
                    feedScrollStates = feedScrollStates,
                    onSegment = { segment = it },
                    dynamicPager = dynamicPager,
                    dynamicScrollStates = dynamicScrollStates,
                    meListState = meListState,
                    onDynamicFilter = { dynamicFilterIndex = it },
                    onFeedReselect = { feedRefreshTick++ },
                    onDynamicReselect = { dynamicRefreshTick++ },
                    onDoubleTap = {
                        when (tab) {
                            0 -> feedRefreshTick++
                            1 -> dynamicRefreshTick++
                        }
                    },
                    searchExpanded = searchExpanded,
                    panelCovering = feedPanelCovering,
                    bounds = topBarBounds,
                    scrollDensity = pageDensity,
                    rankingSectionIndex = rankingSectionIndex,
                    onRankingSectionSelect = onRankingSectionSelect,
                    rankingSectionStyle = rankingSectionStyle,
                    rankingSectionArrow = rankingSectionArrow,
                    singleRowFeedTopBar = singleRowFeedTopBar,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {},
                )
                }
            }
        }
        }

        // Layer 3: 悬浮底部导航栏（在搜索面板之下，展开时被面板盖住；垂直栏模式下迁入侧边系统栏）
        if (!verticalRailActive || railController == null) {
            CompositionLocalProvider(
                LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
                LocalPlatformBottomBarMaterialEnabled provides false,
            ) {
                PinnedBarDensity {
                    FloatingBottomBar(
                        tab = tab,
                        onTab = { target -> if (!feedPanelCovering) nav.setTab(target) },
                        onReselect = { index ->
                            if (!feedPanelCovering) {
                                when (index) {
                                    0 -> feedRefreshTick++
                                    1 -> dynamicRefreshTick++
                                }
                            }
                        },
                        barBounds = if (feedPanelCovering) null else topBarBounds,
                        orbVisible = if (enteringOverMain) settledOrbVisible else rawOrbVisible,
                        leftOrbVisible = false,
                        onLeftOrbClick = {},
                        orbOrigin = nav.orbOrigin,
                        orbArtworkUrl = PlaybackBridge.currentArtworkUrl,
                        orbIsPlaying = PlaybackBridge.currentIsPlaying && (onMainTab || nav.isMinimizingToOrb),
                        onOrbClick = { if (!feedPanelCovering) nav.restoreMinimized() },
                        onOrbTogglePlay = { PlaybackBridge.togglePlayPause(context) },
                        onOrbStop = { nav.dismissMinimized(pausePlayback = true) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .then(if (feedPanelCovering) Modifier.clearAndSetSemantics {} else Modifier),
                    )
                }
            }
        } else if (onMainTab) {
            val unreadState by container.messages.unread.collectAsStateWithLifecycle()
            val messageBadgeMode by container.settings.messageBadgeMode.collectAsStateWithLifecycle()
            val messageUnreadTypes by container.settings.messageUnreadTypes.collectAsStateWithLifecycle()
            val unreadCount = if (messageBadgeMode == MessageBadgeMode.HIDDEN) {
                0
            } else {
                unreadState.totalFor(messageUnreadTypes)
            }
            val railOwnerKey = "main_shell"
            val railOwnerToken = remember { Any() }
            var railLastTapTab by remember { mutableIntStateOf(-1) }
            var railLastTapTime by remember { mutableLongStateOf(0L) }
            val railTabClick: (Int) -> Unit = { index ->
                if (!feedPanelCovering) {
                    val now = uptimeMillis()
                    when {
                        index != tab -> {
                            railLastTapTab = -1
                            nav.setTab(index)
                        }

                        railLastTapTab == index && now - railLastTapTime < 300L -> {
                            railLastTapTab = -1
                            when (index) {
                                0 -> feedRefreshTick++
                                1 -> dynamicRefreshTick++
                            }
                        }

                        else -> {
                            railLastTapTab = index
                            railLastTapTime = now
                        }
                    }
                }
            }
            val shortcutClick: (HomeTopBarShortcut) -> Unit = { shortcut ->
                when (shortcut) {
                    HomeTopBarShortcut.AVATAR -> nav.setTab(ME_TAB_INDEX)
                    HomeTopBarShortcut.SEARCH -> openFeedSearch()
                    HomeTopBarShortcut.MESSAGES -> nav.push(Route.Messages)
                    HomeTopBarShortcut.HISTORY -> nav.push(Route.History)
                    HomeTopBarShortcut.FAVORITES -> nav.push(Route.Favorites)
                    HomeTopBarShortcut.WATCH_LATER -> nav.push(Route.WatchLater)
                    HomeTopBarShortcut.DOWNLOADS -> nav.push(Route.Downloads)
                    HomeTopBarShortcut.BANGUMI_FOLLOW -> nav.push(Route.BangumiFollow)
                    HomeTopBarShortcut.FOLLOWING -> nav.push(Route.Following)
                    HomeTopBarShortcut.SPACE -> account?.mid?.let { nav.push(Route.Space(it)) } ?: nav.push(Route.Login)
                    HomeTopBarShortcut.BLOCK_MANAGER -> nav.push(Route.BlockManager)
                    HomeTopBarShortcut.SETTINGS -> nav.push(Route.Settings)
                    HomeTopBarShortcut.REFRESH -> feedRefreshTick++
                }
            }
            val railTopButtons = when (tab) {
                0 -> if (searchExpanded) {
                    listOf(
                        VerticalRailButton(
                            icon = COUIIcons.Close,
                            contentDescription = "关闭搜索",
                            active = true,
                            slotKey = "close_search",
                            onClick = cancelFeedSearch,
                        ),
                    )
                } else {
                    homeTopBarShortcuts.right.map { shortcut ->
                        VerticalRailButton(
                            icon = shortcut.iconVector(),
                            contentDescription = shortcut.label,
                            badgeCount = if (shortcut == HomeTopBarShortcut.MESSAGES) unreadCount else 0,
                            slotKey = "shortcut_${shortcut.id}",
                            onClick = { shortcutClick(shortcut) },
                        )
                    }
                }

                ME_TAB_INDEX -> if (account != null) {
                    listOf(
                        VerticalRailButton(
                            icon = MenuEditIcon,
                            contentDescription = "编辑资料",
                            slotKey = "edit_profile",
                            onClick = { editProfileOpen = true },
                        ),
                    )
                } else {
                    emptyList()
                }

                else -> emptyList()
            }
            val railBottomButtons = buildList {
                when (tab) {
                    ME_TAB_INDEX -> add(
                        VerticalRailButton(
                            icon = COUIIcons.Settings,
                            contentDescription = "设置",
                            slotKey = "end",
                            onClick = { nav.push(Route.Settings) },
                        ),
                    )
                }
            }
            val railContent = VerticalRailContent(
                ownerKey = railOwnerKey,
                topButtons = railTopButtons,
                navTabs = listOf(
                    VerticalRailButton(
                        icon = NavHomeOutlineIcon,
                        selectedIcon = NavHomeFilledIcon,
                        contentDescription = "推荐",
                        label = "推荐",
                        active = tab == 0,
                        onClick = { railTabClick(0) },
                    ),
                    VerticalRailButton(
                        icon = NavDynamicOutlineIcon,
                        selectedIcon = NavDynamicFilledIcon,
                        contentDescription = "动态",
                        label = "动态",
                        active = tab == 1,
                        onClick = { railTabClick(1) },
                    ),
                    VerticalRailButton(
                        icon = NavMeOutlineIcon,
                        selectedIcon = NavMeFilledIcon,
                        contentDescription = "我的",
                        label = "我的",
                        active = tab == ME_TAB_INDEX,
                        onClick = { railTabClick(ME_TAB_INDEX) },
                    ),
                ),
                bottomButtons = railBottomButtons,
            )
            SideEffect { railController.publish(railContent, railOwnerToken) }
            DisposableEffect(railController, railOwnerKey, railOwnerToken) {
                onDispose { railController.clear(railOwnerKey, railOwnerToken) }
            }
            LaunchedEffect(Unit) { topBarBounds.reportBottomBar(0f) }
        }
            }
            }
        }

        // Layer 4: 首页搜索整屏面板（退场淡出时冻结快照，避免每帧重绘列表与裁切）
        if (feedPanelCovering) {
            ExitSnapshotHost(
                exiting = !searchExpanded,
                hasSurfaceView = false,
            ) {
                HomeSearchOverlay(
                    topBarHeight = topBarHeight,
                    searchBackdrop = searchBackdrop,
                    searchExpanded = searchExpanded,
                    panelProgress = { panelProgress.value },
                    panelAlpha = { panelAlpha.value },
                    state = searchState,
                    transitionState = searchTransition,
                    history = searchHistory,
                    viewModel = searchViewModel,
                    container = container,
                    nav = nav,
                    barBounds = topBarBounds,
                    onSelectKeyword = submitHomeSearch,
                    modifier = Modifier.fillMaxSize(),
                    listState = searchListState,
                )
            }
        }

        // Layer 4.5: 搜索面板之上的融合球。面板铺满整屏，会盖住底栏上的那颗，
        // 从搜索结果的视频返回时球就被面板吞掉。这里补一颗，面板收起后交还底栏那颗。
        if (!verticalRailActive && feedPanelCovering && (nav.minimizedEntry != null || nav.isMinimizingToOrb)) {
            nav.orbOrigin?.let { origin ->
                CompositionLocalProvider(
                    LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
                ) {
                    SecondaryPlaybackOrbOverlay(nav = nav, orbOrigin = origin)
                }
            }
        }

        // Layer 5: 标题行与展开后的 TopAppBarSearchBar（在最顶层，确保搜索胶囊和“取消”按钮不被面板遮挡）
        // 搜索面板挂载期间稳定采样 searchBackdrop；常态下采样 Layer 2 单遍录制的顶栏成品层，
        // 让极简单行标签栏与顶部按钮真实承接顶栏渐进模糊与渐变遮罩。
        val veiledTitleBackdrop = if (BlurEffectsEnabled && platformUseVeiledAppBarBackdrop) {
            rememberAppBarVeiledBackdrop(
                scrollFraction = {
                    when (tab) {
                        0 -> pagerTopBarScrollAlpha(
                            pagerState = feedPager,
                            pageCount = feedTabs.size,
                            density = pageDensity,
                        ) { idx ->
                            feedTabs.getOrNull(idx)?.let { feedScrollStates.stateFor(it).topBarScrollPx() } ?: 0f
                        }

                        1 -> pagerTopBarScrollAlpha(
                            pagerState = dynamicPager,
                            pageCount = DynamicFilters.size,
                            density = pageDensity,
                        ) { idx ->
                            DynamicFilters.getOrNull(idx)?.first?.let(dynamicScrollStates::scrollPxFor) ?: 0f
                        }

                        else -> AppBarBlurOverlayDefaults.scrollAlpha(meListState.topBarScrollPx(), pageDensity)
                    }
                },
                containerColor = pageContainerColor(),
                upstream = backdrop,
            )
        } else {
            null
        }
        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) {
                if (feedPanelCovering) searchBackdrop else (veiledTitleBackdrop ?: mainBarBackdrop)
            } else {
                null
            },
            LocalEdgeToEdge provides true,
            LocalTransitionFastGlass provides (
                platformReduceExitRouteBlur && feedPanelCovering && (!searchExpanded || !searchPanelSettled)
                ),
        ) {
            PinnedBarDensity {
                val searchBarDensity = LocalDensity.current
                val shellBlurEnabled = BlurEffectsEnabled
                ExitSnapshotHost(
                    exiting = freezeStaticForOrbMinimize,
                    hasSurfaceView = false,
                    rasterizeScale = orbFreezeScale,
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                ) {
                MainTitleRow(
                    tab = tab,
                    nav = nav,
                    collapsed = collapsed,
                    feedCollapsed = feedCollapsedFraction,
                    dynamicCollapsed = dynamicCollapsedFraction,
                    avatarUrl = account?.face,
                    accountMid = account?.mid,
                    onAvatarClick = { nav.setTab(ME_TAB_INDEX) },
                    topBarShortcuts = homeTopBarShortcuts,
                    searchState = searchState,
                    onQueryChange = searchViewModel::onQueryChange,
                    searchExpanded = searchExpanded,
                    onSearchOpen = openFeedSearch,
                    onSearchCancel = cancelFeedSearch,
                    onSearchSubmit = submitHomeSearch,
                    showingResults = searchTransition.filtersVisible,
                    onTabChange = searchViewModel::setTab,
                    onSortMenuOpen = { sortMenuExpanded = true },
                    onEditProfile = {
                        if (account == null) showToast(context, "登录后可用")
                        else editProfileOpen = true
                    },
                    onDynamicCompose = {
                        if (account == null) nav.push(Route.Login) else dynamicComposerOpen = true
                    },
                    feedTabs = feedTabs,
                    feedTabLabels = feedTabLabels,
                    feedPager = feedPager,
                    onSegment = { segment = it },
                    onFeedReselect = { feedRefreshTick++ },
                    rankingSectionIndex = rankingSectionIndex,
                    onRankingSectionSelect = onRankingSectionSelect,
                    rankingSectionStyle = rankingSectionStyle,
                    rankingSectionArrow = rankingSectionArrow,
                    singleRowFeedTopBar = singleRowFeedTopBar,
                    onFeedRefresh = { feedRefreshTick++ },
                    panelAlpha = {
                        if (shellBlurEnabled) {
                            panelAlpha.value * AppBarBlurOverlayDefaults.scrollAlpha(searchListState.topBarScrollPx(), searchBarDensity)
                        } else {
                            panelAlpha.value
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {}
                        .then(if (feedPanelCovering) Modifier.reportTopBarBottom(topBarBounds) else Modifier),
                )
                }
                // 排序圆钮的菜单宿主：圆钮画在 FeedTitleRow 的胶囊行里，这里只把锚点落到它身上。
                if (feedPanelCovering && showingResults) {
                    SearchSortMenuHost(
                        expanded = sortMenuExpanded,
                        onExpandedChange = { sortMenuExpanded = it },
                        state = searchState,
                        viewModel = searchViewModel,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }

        DynamicPublishOverlay(
            container = container,
            composerOpen = dynamicComposerOpen,
            onDismissComposer = { dynamicComposerOpen = false },
            onPublished = { dynamicRefreshTick++ },
        )
        ProfileEditHost(open = editProfileOpen, container = container, nav = nav, onDismiss = { editProfileOpen = false })
    }

    val inHomeSearchResults =
        nav.stack.count { !it.exiting } == 1 && tab == 0 && searchExpanded && searchState.submitted.isNotBlank()
    if (inHomeSearchResults) {
        PlatformBackHandler {
            searchViewModel.onQueryChange("")
        }
    }
}
