@file:OptIn(io.github.suqi8.coui.kmp.core.ExperimentalCOUIApi::class)

package erl.bilico.feature.space

import erl.bilico.platform.showToast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.Route
import erl.bilico.ui.components.BackIconButton
import erl.bilico.ui.components.ConfirmDialog
import erl.bilico.ui.components.CouiMenuItem
import erl.bilico.ui.components.CouiPopupMenu
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.MenuGridColumnsIcon
import erl.bilico.ui.components.PinchColumnsContainer
import erl.bilico.ui.components.SearchClearButton
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.UserMoreMenu
import erl.bilico.ui.components.buildColumnSelectionMenuItems
import erl.bilico.ui.components.menuIcon
import erl.bilico.ui.components.resolveLandscapeEffectiveColumns
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.pinnedHeight
import erl.bilico.ui.platformUseVeiledAppBarBackdrop
import erl.bilico.ui.rememberAppBarVeiledBackdrop
import erl.bilico.ui.rememberBarDensity
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.basic.ProvideAppBarMaterialRecorder
import io.github.suqi8.coui.kmp.basic.StickySegmentTabBarOverlay
import io.github.suqi8.coui.kmp.basic.StickyTwoRowBarUnderlay
import io.github.suqi8.coui.kmp.basic.TabRowDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TwoStageHeaderCollapseMath
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayeredBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.More
import io.github.suqi8.coui.kmp.icon.extended.Sort
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 资料卡与分段胶囊之间的间距。 */
private val SpaceTabBandTop = 8.dp

/** 资料卡顶在顶栏下沿再留一点呼吸。 */
private val SpaceHeaderTopGap = 8.dp

@Composable
fun SpaceScreen(
    nav: NavState,
    container: AppContainer,
    mid: Long,
) {
    val viewModel: SpaceViewModel = viewModel(key = "space-$mid") {
        SpaceViewModel(
            spaceRepository = container.space,
            dynamicRepository = container.dynamic,
            interactions = container.interactions,
            session = container.session,
            mid = mid,
            spaceLastPlayed = container.spaceLastPlayed,
            historyRepository = container.history,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val account by container.session.account.collectAsStateWithLifecycle()
    val screenConfig = LocalScreenConfig.current
    val isLandscape = screenConfig.isLandscape
    val preferredOpusColumns by container.settings.feed.columns.collectAsStateWithLifecycle()
    val landscapeSpaceColumns by container.settings.feed.landscapeSpaceColumns.collectAsStateWithLifecycle()
    val spaceLastPlayedLocateEnabled by container.settings.spaceLastPlayedLocateEnabled.collectAsStateWithLifecycle()
    val spaceLastPlayedCapsuleStyle by container.settings.spaceLastPlayedCapsuleStyle.collectAsStateWithLifecycle()
    val spaceColumns = resolveLandscapeEffectiveColumns(
        savedLandscapeColumns = landscapeSpaceColumns,
        screenConfig = screenConfig,
        portraitFallback = 2,
        minCardWidthDp = 280,
    )
    val opusColumns = if (isLandscape) spaceColumns else preferredOpusColumns
    val currentMid = account?.mid ?: container.session.mid()
    val context = LocalPlatformContext.current
    val barDensity = rememberBarDensity()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var sortMenuVisible by remember { mutableStateOf(false) }
    var columnsMenuVisible by remember { mutableStateOf(false) }
    var lastPlayedDismissed by remember(mid, state.lastPlayedVideo?.bvid) { mutableStateOf(false) }

    val pageColor = pageContainerColor()
    val backdrop = rememberLayerBackdrop()
    val firstRowHeight = TwoRowTopAppBarDefaults.FirstRowHeight
    val topBarHeight = pinnedHeight(firstRowHeight)
    val statusBarPx = WindowInsets.statusBars.getTop(density).toFloat()
    val tabDockedTopPx = statusBarPx + with(barDensity) {
        (firstRowHeight + TwoRowTopAppBarDefaults.SecondRowGap).toPx()
    }
    val tabDockedBottomPx = tabDockedTopPx + with(barDensity) {
        (TabRowDefaults.TabRowWithContourHeight + TwoRowTopAppBarDefaults.SecondRowBottom).toPx()
    }
    val gridSpacing = spaceOpusGridSpacing(if (isLandscape) spaceColumns else opusColumns)
    // 横屏下固定按 2 列基准量化封面宽度，缩放切 1~4 列时图片 URL 不变，彻底消除换列重下闪烁。
    val refVideoGridSpacing = if (isLandscape) spaceOpusGridSpacing(2) else gridSpacing
    val videoColWidthPx = rememberOpusColWidthPx(if (isLandscape) 2 else 1, refVideoGridSpacing)
    val opusColWidthPx = rememberOpusColWidthPx(if (isLandscape) 2 else opusColumns, spaceOpusGridSpacing(if (isLandscape) 2 else opusColumns))

    val visibleTabs = state.visibleTabs
    val selectedIndex = visibleTabs.indexOf(state.selectedTab).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = selectedIndex) { visibleTabs.size }

    val videosListState = rememberLazyListState()
    val videosGridState = rememberLazyGridState()
    val collectionsListState = rememberLazyListState()
    val collectionsGridState = rememberLazyGridState()
    val dynamicsListState = rememberLazyListState()
    val dynamicsGridState = rememberLazyStaggeredGridState()
    val opusGridState = rememberLazyStaggeredGridState()
    val likesListState = rememberLazyListState()
    val likesGridState = rememberLazyGridState()

    val headerTopPad = topBarHeight + SpaceHeaderTopGap
    val headerTopPadPx = with(density) { headerTopPad.toPx() }
    val tabBandTopPx = with(density) { SpaceTabBandTop.toPx() }
    val rampPx = with(barDensity) { TwoRowTopAppBarDefaults.ScrollAlphaRampDistance.toPx() }

    var profileContentHeightPx by remember { mutableIntStateOf(0) }
    var manualCollapsePx by remember { mutableFloatStateOf(0f) }
    var manualTailOffsetPx by remember { mutableFloatStateOf(0f) }
    var syncedState by remember { mutableStateOf<ScrollableState?>(null) }
    val baseHeaderHeightPx = if (profileContentHeightPx > 0) headerTopPadPx + profileContentHeightPx else 0f
    val dockCollapsePx = (baseHeaderHeightPx + tabBandTopPx - tabDockedTopPx).coerceAtLeast(0f)
    val tailCollapsePx = (baseHeaderHeightPx - dockCollapsePx).coerceAtLeast(0f)
    val listContentTop = with(density) { tabDockedBottomPx.toDp() } + 4.dp
    val headerSpacerDp = with(density) { dockCollapsePx.toDp() }

    fun activeScrollableState(tab: SpaceTab?): ScrollableState? = when (tab) {
        SpaceTab.VIDEOS -> if (isLandscape) videosGridState else videosListState
        SpaceTab.SEASONS -> if (isLandscape && spaceColumns > 1) collectionsGridState else collectionsListState
        SpaceTab.DYNAMICS -> if (isLandscape && spaceColumns > 1) dynamicsGridState else dynamicsListState
        SpaceTab.OPUS -> opusGridState
        SpaceTab.LIKES -> if (isLandscape) likesGridState else likesListState
        null -> null
    }

    fun canActiveScroll(tab: SpaceTab?): Boolean = when (val s = activeScrollableState(tab)) {
        is LazyListState -> s.canScrollForward || s.canScrollBackward
        is LazyGridState -> s.canScrollForward || s.canScrollBackward
        is LazyStaggeredGridState -> s.canScrollForward || s.canScrollBackward
        else -> false
    }

    fun totalScrollPxForTab(tab: SpaceTab?): Float = when (val s = activeScrollableState(tab)) {
        is LazyListState -> s.spaceHeaderScrollPx(dockCollapsePx)
        is LazyGridState -> s.spaceHeaderScrollPx(dockCollapsePx)
        is LazyStaggeredGridState -> s.spaceHeaderScrollPx(dockCollapsePx)
        else -> 0f
    }

    val activeTab = visibleTabs.getOrNull(pagerState.currentPage)

    fun currentCollapsePx(tab: SpaceTab? = activeTab): Float {
        if (dockCollapsePx <= 0f) return 0f
        val fallback = manualCollapsePx.coerceIn(0f, dockCollapsePx)
        if (tab == null) return fallback
        val stateForTab = activeScrollableState(tab)
        val scrollable = canActiveScroll(tab)
        val total = totalScrollPxForTab(tab)
        if (stateForTab !== syncedState && total < fallback) {
            return fallback
        }
        return if (scrollable || total > 0f) {
            total.coerceIn(0f, dockCollapsePx)
        } else {
            fallback
        }
    }

    fun currentTailOffsetPx(tab: SpaceTab? = activeTab): Float {
        if (tailCollapsePx <= 0f) return 0f
        val collapse = currentCollapsePx(tab)
        val carriedTail = if (manualTailOffsetPx > 0f) {
            manualTailOffsetPx.coerceIn(0f, tailCollapsePx) * TwoStageHeaderCollapseMath.dockFraction(
                headerCollapsePx = collapse,
                dockCollapsePx = dockCollapsePx,
                rampPx = rampPx,
            )
        } else {
            0f
        }
        val scrollable = canActiveScroll(tab)
        val total = totalScrollPxForTab(tab)
        val scrollTail = if (scrollable || total > 0f) {
            (total - dockCollapsePx).coerceIn(0f, tailCollapsePx)
        } else {
            0f
        }
        return maxOf(scrollTail, carriedTail).coerceIn(0f, tailCollapsePx)
    }

    val barBlurEnabled = BlurEffectsEnabled
    val scrollAlpha: () -> Float = {
        if (barBlurEnabled) {
            val scrolled = maxOf(
                currentCollapsePx() + currentTailOffsetPx(),
                totalScrollPxForTab(activeTab),
            )
            AppBarBlurOverlayDefaults.scrollAlpha(scrolled, barDensity)
        } else {
            1f
        }
    }
    val dockFraction: () -> Float = {
        TwoStageHeaderCollapseMath.dockFraction(
            headerCollapsePx = currentCollapsePx(),
            dockCollapsePx = dockCollapsePx,
            rampPx = rampPx,
        )
    }
    val row2Alpha: () -> Float = {
        if (barBlurEnabled) {
            (scrollAlpha() * dockFraction()).coerceIn(0f, 1f)
        } else if (dockFraction() > 0.01f) {
            1f
        } else {
            0f
        }
    }

    LaunchedEffect(dockCollapsePx, tailCollapsePx) {
        if (manualCollapsePx > dockCollapsePx) manualCollapsePx = dockCollapsePx
        if (manualTailOffsetPx > tailCollapsePx) manualTailOffsetPx = tailCollapsePx
    }

    // 切标签或骨架转真实列表时先对齐已有吸顶高度再移交 syncedState，避免首帧 collapse=0 导致顶栏模糊消失或资料卡闪现。
    LaunchedEffect(activeTab, isLandscape, spaceColumns, dockCollapsePx, tailCollapsePx) {
        val stateForTab = activeScrollableState(activeTab)
        var alignedOnEnter = false
        snapshotFlow {
            canActiveScroll(activeTab) to totalScrollPxForTab(activeTab)
        }.collect { (scrollable, totalScroll) ->
            if (!scrollable && totalScroll == 0f) {
                if (syncedState === stateForTab) syncedState = null
                alignedOnEnter = false
                return@collect
            }
            if (!alignedOnEnter) {
                alignedOnEnter = true
                val targetCollapse = manualCollapsePx.coerceIn(0f, dockCollapsePx)
                if (targetCollapse > 0.5f && totalScroll < targetCollapse - 0.5f && stateForTab != null) {
                    stateForTab.alignToSpaceHeaderCollapse(targetCollapse, dockCollapsePx)
                    val afterScroll = totalScrollPxForTab(activeTab)
                    if (afterScroll >= targetCollapse - 2f) {
                        syncedState = stateForTab
                        manualCollapsePx = afterScroll.coerceIn(0f, dockCollapsePx)
                        if (afterScroll > dockCollapsePx + 0.5f) {
                            manualTailOffsetPx = (afterScroll - dockCollapsePx).coerceIn(0f, tailCollapsePx)
                        }
                    }
                    return@collect
                }
                syncedState = stateForTab
            }
            if (syncedState === stateForTab) {
                val nextCollapse = totalScroll.coerceIn(0f, dockCollapsePx)
                manualCollapsePx = nextCollapse
                if (totalScroll > dockCollapsePx + 0.5f) {
                    manualTailOffsetPx = (totalScroll - dockCollapsePx).coerceIn(0f, tailCollapsePx)
                } else if (nextCollapse <= (dockCollapsePx - rampPx).coerceAtLeast(0f) + 0.5f) {
                    manualTailOffsetPx = 0f
                }
            } else if (totalScroll >= manualCollapsePx.coerceIn(0f, dockCollapsePx) - 2f || stateForTab?.isScrollInProgress == true) {
                syncedState = stateForTab
                val nextCollapse = totalScroll.coerceIn(0f, dockCollapsePx)
                manualCollapsePx = nextCollapse
                if (totalScroll > dockCollapsePx + 0.5f) {
                    manualTailOffsetPx = (totalScroll - dockCollapsePx).coerceIn(0f, tailCollapsePx)
                } else if (nextCollapse <= (dockCollapsePx - rampPx).coerceAtLeast(0f) + 0.5f) {
                    manualTailOffsetPx = 0f
                }
            }
        }
    }

    // 预对齐已挂载的相邻页签，横滑预览时不露大片空白，翻页落定后也无需再跳动。
    LaunchedEffect(visibleTabs, activeTab, isLandscape, spaceColumns, dockCollapsePx) {
        snapshotFlow {
            val target = manualCollapsePx.coerceIn(0f, dockCollapsePx)
            val counts = visibleTabs.map { tab ->
                if (tab == activeTab) -1 else activeScrollableState(tab)?.spaceTotalItemsCount() ?: 0
            }
            target to counts
        }.distinctUntilChanged().collect { (targetCollapse, _) ->
            for (tab in visibleTabs) {
                if (tab == activeTab) continue
                val s = activeScrollableState(tab) ?: continue
                if (s.isScrollInProgress) continue
                val currentTotal = totalScrollPxForTab(tab)
                val fullyDocked = dockCollapsePx > 0f && targetCollapse >= dockCollapsePx - 0.5f
                if (fullyDocked) {
                    if (currentTotal < dockCollapsePx - 0.5f) {
                        s.alignToSpaceHeaderCollapse(dockCollapsePx, dockCollapsePx)
                    }
                } else if (targetCollapse <= 0.5f) {
                    if (s.isAtSpaceHeaderDockEdge()) {
                        s.alignToSpaceHeaderCollapse(0f, dockCollapsePx)
                    }
                } else if (currentTotal <= dockCollapsePx + 0.5f && abs(currentTotal - targetCollapse) > 2f) {
                    s.alignToSpaceHeaderCollapse(targetCollapse, dockCollapsePx)
                }
            }
        }
    }

    // 列表到边缘后，把其未消费的拖动量用于收起或展开资料卡。
    val onHeaderRemainderDrag: (Float) -> Unit = { deltaY ->
        if (deltaY < 0f) {
            val (next, _) = TwoStageHeaderCollapseMath.collapseDelta(
                currentCollapsePx = manualCollapsePx,
                maxCollapsePx = dockCollapsePx,
                deltaY = deltaY,
            )
            manualCollapsePx = next
        } else if (deltaY > 0f) {
            val (nextCollapse, nextTail, _) = TwoStageHeaderCollapseMath.expandTwoStage(
                currentCollapsePx = manualCollapsePx,
                currentTailOffsetPx = manualTailOffsetPx,
                deltaY = deltaY,
            )
            manualCollapsePx = nextCollapse
            manualTailOffsetPx = nextTail
        }
    }
    // 在资料卡区域直接拖拽时，优先联动当前列表；列表到边缘后再折叠/展开资料卡。
    val onHeaderDrag: (Float) -> Unit = { deltaY ->
        val scrollable = canActiveScroll(activeTab)
        val activeState = activeScrollableState(activeTab)
        if (scrollable && activeState != null) {
            scope.launch { activeState.scrollBy(-deltaY) }
        } else {
            onHeaderRemainderDrag(deltaY)
        }
    }

    // 点标签翻页；滑完一页再把选中态写回去，避免动画中途回写打断翻页。
    LaunchedEffect(selectedIndex, visibleTabs.size) {
        val target = selectedIndex.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0))
        if (pagerState.settledPage != target) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState, visibleTabs) {
        snapshotFlow { pagerState.targetPage.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0)) }
            .distinctUntilChanged()
            .collect { index -> visibleTabs.getOrNull(index)?.let(viewModel::ensureTabLoaded) }
    }
    LaunchedEffect(pagerState, visibleTabs) {
        snapshotFlow { pagerState.settledPage.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0)) }
            .distinctUntilChanged()
            .collect { index -> visibleTabs.getOrNull(index)?.let(viewModel::selectTab) }
    }
    LaunchedEffect(state.sortOrder) {
        if (videosListState.firstVisibleItemIndex > 0) videosListState.scrollToItem(0)
        if (videosGridState.firstVisibleItemIndex > 0) videosGridState.scrollToItem(0)
    }

    // 在 offset 阶段直接读取列表滚动进度，避免每帧异步发射导致的 1 帧滞后抖动。
    val tabCurrentTopPx: () -> Float = {
        (baseHeaderHeightPx + tabBandTopPx - currentCollapsePx()).coerceAtLeast(tabDockedTopPx)
    }
    val skeletonHeaderOffsetPx: () -> Int = {
        (dockCollapsePx - currentCollapsePx()).coerceAtLeast(0f).roundToInt()
    }
    val labels = remember(visibleTabs) { visibleTabs.map { it.title } }

    Box(Modifier.fillMaxSize().background(pageColor)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdropIf(BlurEffectsEnabled, backdrop)
                .background(pageColor),
        ) {
            CompositionLocalProvider(LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null) {
                PinchColumnsContainer(
                    enabled = isLandscape,
                    columns = spaceColumns,
                    onColumnsChange = container.settings.feed::setLandscapeSpaceColumns,
                    scrollableState = activeScrollableState(activeTab),
                    hudTopOffset = listContentTop + 8.dp,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                        key = { visibleTabs[it].name },
                    ) { page ->
                        val tab = visibleTabs.getOrNull(page) ?: return@HorizontalPager
                        SpaceTabPage(
                            tab = tab,
                            active = pagerState.settledPage == page,
                            mid = mid,
                            currentMid = currentMid,
                            state = state,
                            profile = state.profile,
                            isLandscape = isLandscape,
                            spaceColumns = spaceColumns,
                            opusColumns = opusColumns,
                            gridSpacing = gridSpacing,
                            videoColWidthPx = videoColWidthPx,
                            opusColWidthPx = opusColWidthPx,
                            contentTop = listContentTop,
                            headerSpacerDp = headerSpacerDp,
                            skeletonHeaderOffsetPx = skeletonHeaderOffsetPx,
                            videosListState = videosListState,
                            videosGridState = videosGridState,
                            collectionsListState = collectionsListState,
                            collectionsGridState = collectionsGridState,
                            dynamicsListState = dynamicsListState,
                            dynamicsGridState = dynamicsGridState,
                            opusGridState = opusGridState,
                            likesListState = likesListState,
                            likesGridState = likesGridState,
                            onHeaderDrag = onHeaderRemainderDrag,
                            viewModel = viewModel,
                            nav = nav,
                            container = container,
                        )
                    }
                }

                // 资料卡整块随折叠位移，吸顶后继续上滑即彻底离开屏幕顶部，不再靠 alpha 淡出。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, -(currentCollapsePx() + currentTailOffsetPx()).roundToInt()) }
                        .background(pageColor)
                        .padding(top = headerTopPad, start = 12.dp, end = 12.dp)
                        .draggable(
                            orientation = Orientation.Vertical,
                            enabled = profileContentHeightPx > 0,
                            state = rememberDraggableState(onHeaderDrag),
                        ),
                ) {
                    val isSelfProfile = mid > 0L && mid == currentMid
                    SkeletonRevealContainer(
                        showSkeleton = state.profile == null && state.error == null,
                        resetKey = mid,
                        fillMaxSize = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { profileContentHeightPx = it.height }
                            .animateContentSize(
                                animationSpec = tween(durationMillis = 220, easing = LinearOutSlowInEasing),
                            ),
                        skeleton = {
                            SpaceProfileCardSkeleton(showFollow = !isSelfProfile)
                        },
                    ) {
                        val profile = state.profile
                        if (profile == null) {
                            ErrorState(state.error.orEmpty(), onRetry = viewModel::retry)
                        } else {
                            val isSelf = profile.mid > 0L && profile.mid == currentMid
                            ProfileCard(
                                profile = profile,
                                showFollow = !isSelf,
                                following = state.following,
                                followBusy = state.isFollowBusy,
                                onFollow = {
                                    viewModel.toggleFollow { _, msg -> showToast(context, msg) }
                                },
                                onOpenLiveRoom = if (profile.liveRoomId > 0L) {
                                    { nav.push(Route.LiveRoom(profile.liveRoomId)) }
                                } else null,
                            )
                        }
                    }
                }
            }
        }

        // iOS 走单次遮罩模糊避免双层录制掉帧；其余平台保留双行连续玻璃材质录制层。
        val useLayeredBarBackdrop = barBlurEnabled && !platformUseVeiledAppBarBackdrop
        val spaceBarLayer = if (useLayeredBarBackdrop) rememberLayerBackdrop(upstream = backdrop) else null
        val spaceBarBackdrop = if (spaceBarLayer != null) rememberLayeredBackdrop(parent = backdrop, overlay = spaceBarLayer) else null
        val veiledTitleBackdrop = if (barBlurEnabled && platformUseVeiledAppBarBackdrop) {
            rememberAppBarVeiledBackdrop(
                scrollFraction = scrollAlpha,
                containerColor = pageColor,
                upstream = backdrop,
            )
        } else {
            null
        }
        CompositionLocalProvider(
            LocalBackdrop provides if (barBlurEnabled) backdrop else null,
            LocalEdgeToEdge provides true,
        ) {
            PinnedBarDensity {
                ProvideAppBarMaterialRecorder(spaceBarLayer) {
                    StickyTwoRowBarUnderlay(
                        row1Alpha = scrollAlpha,
                        row2Alpha = row2Alpha,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                        firstRowHeight = firstRowHeight,
                        secondRowHeight = TwoRowTopAppBarDefaults.SegmentSecondRowHeight,
                        containerColor = pageColor,
                        backdrop = if (barBlurEnabled) backdrop else null,
                        platformRenderer = false,
                    )
                }
                StickySegmentTabBarOverlay(
                    tabs = labels,
                    selectedTabIndex = pagerState.currentPage.coerceIn(0, (labels.size - 1).coerceAtLeast(0)),
                    onTabSelected = { index ->
                        visibleTabs.getOrNull(index)?.let { tab ->
                            viewModel.selectTab(tab)
                            scope.launch { pagerState.animateScrollToPage(index) }
                        }
                    },
                    offsetYPx = tabCurrentTopPx,
                    modifier = Modifier.align(Alignment.TopCenter),
                    row2Alpha = row2Alpha,
                    containerColor = pageColor,
                    backdrop = if (barBlurEnabled) (spaceBarBackdrop ?: backdrop) else null,
                    tabTestTag = "space_tabs",
                )
            }
        }

        // 第一行（返回 / 标题 / 排序 / 更多）叠在双行材质之上，iOS 使用单次遮罩层，其余平台采录制层。
        CompositionLocalProvider(
            LocalBackdrop provides if (barBlurEnabled) (spaceBarBackdrop ?: veiledTitleBackdrop) else null,
            LocalEdgeToEdge provides true,
        ) {
            PinnedBarDensity {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(firstRowHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        TopAppBarSearchBar(
                            query = state.searchKeyword,
                            onQueryChange = viewModel::updateKeyword,
                            expanded = state.isSearchActive,
                            onExpandedChange = { viewModel.toggleSearch(it) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = when (state.selectedTab) {
                                SpaceTab.VIDEOS -> "搜索他的投稿"
                                SpaceTab.SEASONS -> "搜索他的合集"
                                SpaceTab.DYNAMICS -> "搜索他的动态"
                                SpaceTab.OPUS -> "搜索他的图文"
                                SpaceTab.LIKES -> "搜索最近点赞"
                            },
                            cancelText = "取消",
                            onSearch = { viewModel.submitSearch(it) },
                            onCancel = { viewModel.toggleSearch(false) },
                            gradientColor = Color.Transparent,
                            titleContent = {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    BackIconButton(onClick = nav::pop)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = state.profile?.name?.ifBlank { "个人空间" } ?: "个人空间",
                                        fontSize = with(LocalDensity.current) { TopAppBarDefaults.ToolbarTitleTextSize.toSp() },
                                        fontWeight = FontWeight(550),
                                        color = COUITheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            },
                            trailingIcon = {
                                if (state.searchKeyword.isNotEmpty()) {
                                    SearchClearButton(onClick = { viewModel.updateKeyword(""); viewModel.submitSearch("") })
                                }
                            },
                            extraActions = {
                                Box {
                                    HighlightedIconButton(
                                        onClick = { sortMenuVisible = true },
                                        modifier = Modifier.couiTopAppBarActionItem().testTag("space_sort"),
                                    ) {
                                        Icon(COUIIcons.Sort, "排序方式", Modifier.size(24.dp))
                                    }
                                    CouiPopupMenu(
                                        show = sortMenuVisible,
                                        onDismiss = { sortMenuVisible = false },
                                        alignment = PopupPositionProvider.Align.End,
                                        items = SpaceSort.entries.map { option ->
                                            CouiMenuItem(
                                                label = option.label,
                                                onClick = { viewModel.setSortOrder(option) },
                                                selected = option == state.sortOrder,
                                            )
                                        },
                                    )
                                }
                                val profile = state.profile
                                val columnExtraItems = if (isLandscape) {
                                    listOf(
                                        CouiMenuItem(
                                            label = "横屏列数",
                                            icon = menuIcon(MenuGridColumnsIcon),
                                            summary = "${spaceColumns} 列",
                                            group = 0,
                                            children = buildColumnSelectionMenuItems(
                                                currentColumns = spaceColumns,
                                                onSelect = container.settings.feed::setLandscapeSpaceColumns,
                                            ),
                                        ),
                                    )
                                } else {
                                    emptyList()
                                }
                                if (profile != null && profile.mid > 0L && profile.mid != currentMid) {
                                    UserMoreMenu(
                                        mid = profile.mid,
                                        name = profile.name,
                                        face = profile.face,
                                        highlighted = true,
                                        extraTopItems = columnExtraItems,
                                    )
                                } else if (isLandscape) {
                                    Box {
                                        HighlightedIconButton(
                                            onClick = { columnsMenuVisible = true },
                                            modifier = Modifier.couiTopAppBarActionItem().testTag("space_columns"),
                                        ) {
                                            Icon(COUIIcons.More, "列数设置", Modifier.size(24.dp))
                                        }
                                        CouiPopupMenu(
                                            show = columnsMenuVisible,
                                            onDismiss = { columnsMenuVisible = false },
                                            alignment = PopupPositionProvider.Align.End,
                                            items = buildColumnSelectionMenuItems(
                                                currentColumns = spaceColumns,
                                                onSelect = container.settings.feed::setLandscapeSpaceColumns,
                                            ),
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        val targetLastPlayedIndex = remember(state.videos, state.lastPlayedVideo?.bvid) {
            val bvid = state.lastPlayedVideo?.bvid ?: return@remember -1
            state.videos.indexOfFirst { it.bvid == bvid }
        }
        val showLastPlayedCapsule by remember(
            spaceLastPlayedLocateEnabled,
            activeTab,
            state.selectedTab,
            state.searchKeyword,
            state.lastPlayedVideo,
            lastPlayedDismissed,
            state.isVideosLoading,
            state.videos.isEmpty(),
            state.isLocatingLastPlayed,
            targetLastPlayedIndex,
            isLandscape,
        ) {
            derivedStateOf {
                val visibleIndices = if (isLandscape) {
                    videosGridState.layoutInfo.visibleItemsInfo.asSequence().map { it.index }.toSet()
                } else {
                    videosListState.layoutInfo.visibleItemsInfo.asSequence().map { it.index }.toSet()
                }
                shouldShowSpaceLastPlayedCapsule(
                    enabled = spaceLastPlayedLocateEnabled,
                    selectedTab = activeTab ?: state.selectedTab,
                    searchKeyword = state.searchKeyword,
                    hasLastPlayed = state.lastPlayedVideo != null,
                    dismissed = lastPlayedDismissed,
                    isInitialVideosLoading = state.isVideosLoading && state.videos.isEmpty(),
                    isLocating = state.isLocatingLastPlayed,
                    targetVideoIndex = targetLastPlayedIndex,
                    visibleItemIndices = visibleIndices,
                )
            }
        }
        SpaceLastPlayedCapsule(
            visible = showLastPlayedCapsule,
            style = spaceLastPlayedCapsuleStyle,
            record = state.lastPlayedVideo,
            isLocating = state.isLocatingLastPlayed,
            locatingPage = state.locatingPage,
            backdrop = if (barBlurEnabled) backdrop else null,
            onLocate = {
                viewModel.locateLastPlayedVideo { videoIndex ->
                    scope.launch {
                        val targetListIndex = videoIndex + 1
                        if (isLandscape) {
                            videosGridState.animateScrollToItem(targetListIndex)
                        } else {
                            videosListState.animateScrollToItem(targetListIndex)
                        }
                    }
                }
            },
            onDismiss = { lastPlayedDismissed = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                .padding(end = 16.dp, bottom = 18.dp),
        )

        state.lastPlayedLocateFallback?.let { fallback ->
            val progressText = fallback.progressSec.takeIf { it > 0 }?.let {
                Formatters.formatDuration(it.toLong())
            }
            val titleText = fallback.title.ifBlank { fallback.bvid }
            val summary = buildString {
                append("上次观看：")
                append(titleText)
                if (progressText != null) {
                    append("\n已看到 ")
                    append(progressText)
                }
                append("\n该视频发布较早，未在近期投稿中找到，是否直接继续播放？")
            }
            ConfirmDialog(
                title = "定位上次播放视频",
                message = summary,
                confirmText = "继续播放",
                onDismiss = viewModel::dismissLastPlayedFallback,
                onConfirm = {
                    viewModel.dismissLastPlayedFallback()
                    nav.push(Route.Video(bvid = fallback.bvid, startSec = fallback.progressSec.toLong()))
                },
            )
        }
    }
}

private fun LazyListState.spaceHeaderScrollPx(dockCollapsePx: Float): Float = when {
    layoutInfo.totalItemsCount == 0 -> 0f
    firstVisibleItemIndex == 0 -> firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
    firstVisibleItemIndex == 1 -> dockCollapsePx + firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
    else -> Float.MAX_VALUE
}

private fun LazyGridState.spaceHeaderScrollPx(dockCollapsePx: Float): Float = when {
    layoutInfo.totalItemsCount == 0 -> 0f
    firstVisibleItemIndex == 0 -> firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
    firstVisibleItemIndex == 1 -> dockCollapsePx + firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
    else -> Float.MAX_VALUE
}

private fun LazyStaggeredGridState.spaceHeaderScrollPx(dockCollapsePx: Float): Float = when {
    layoutInfo.totalItemsCount == 0 -> 0f
    firstVisibleItemIndex == 0 -> firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
    firstVisibleItemIndex == 1 -> dockCollapsePx + firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
    else -> Float.MAX_VALUE
}

private fun ScrollableState.spaceTotalItemsCount(): Int = when (this) {
    is LazyListState -> layoutInfo.totalItemsCount
    is LazyGridState -> layoutInfo.totalItemsCount
    is LazyStaggeredGridState -> layoutInfo.totalItemsCount
    else -> 0
}

private fun ScrollableState.isAtSpaceHeaderDockEdge(): Boolean = when (this) {
    is LazyListState -> firstVisibleItemIndex == 0 || (firstVisibleItemIndex == 1 && firstVisibleItemScrollOffset == 0)
    is LazyGridState -> firstVisibleItemIndex == 0 || (firstVisibleItemIndex == 1 && firstVisibleItemScrollOffset == 0)
    is LazyStaggeredGridState -> firstVisibleItemIndex == 0 || (firstVisibleItemIndex == 1 && firstVisibleItemScrollOffset == 0)
    else -> false
}

private suspend fun ScrollableState.alignToSpaceHeaderCollapse(
    targetCollapsePx: Float,
    dockCollapsePx: Float,
) {
    val targetPx = targetCollapsePx.coerceIn(0f, dockCollapsePx).roundToInt()
    val fullyDocked = dockCollapsePx > 0f && targetCollapsePx >= dockCollapsePx - 0.5f
    when (this) {
        is LazyListState -> {
            val total = layoutInfo.totalItemsCount
            if (total <= 0) return
            if (fullyDocked && total > 1) {
                if (firstVisibleItemIndex == 0) scrollToItem(1, 0)
            } else if (isAtSpaceHeaderDockEdge()) {
                scrollToItem(0, targetPx)
            }
        }
        is LazyGridState -> {
            val total = layoutInfo.totalItemsCount
            if (total <= 0) return
            if (fullyDocked && total > 1) {
                if (firstVisibleItemIndex == 0) scrollToItem(1, 0)
            } else if (isAtSpaceHeaderDockEdge()) {
                scrollToItem(0, targetPx)
            }
        }
        is LazyStaggeredGridState -> {
            val total = layoutInfo.totalItemsCount
            if (total <= 0) return
            if (fullyDocked && total > 1) {
                if (firstVisibleItemIndex == 0) scrollToItem(1, 0)
            } else if (isAtSpaceHeaderDockEdge()) {
                scrollToItem(0, targetPx)
            }
        }
    }
}
