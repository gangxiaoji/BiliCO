package erl.bilico.feature.dynamic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.adaptiveGridColumns
import erl.bilico.platform.rememberHorizontalSafePadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.di.AppContainer
import erl.bilico.feature.feed.feedSegmentRowHeight
import erl.bilico.feature.live.LiveListViewModel
import erl.bilico.feature.live.LiveRoomCard
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.components.BiliFullPagePullToRefresh
import erl.bilico.ui.components.DoubleTapRefreshEffect
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.FullPageRefreshTexts
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.pageContainerColor
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.fullPagePullToRefreshColors
import io.github.suqi8.coui.kmp.basic.rememberFullPagePullToRefreshState
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.flow.distinctUntilChanged
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch

/**
 * 动态页的「直播」筛选：只看关注的主播里当前在播的那批。
 *
 * 数据来自直播关注列表接口，和动态流没有关系，所以走独立的分页 ViewModel，
 * 但列表外壳、下拉刷新与顶栏折叠规则跟动态流保持一致。
 */
@Composable
internal fun DynamicLiveTab(
    container: AppContainer,
    nav: NavState,
    topInset: Dp,
    active: Boolean,
    isTabActive: Boolean = true,
    viewerOpen: Boolean = false,
    onCollapse: (Float) -> Unit,
    refreshTick: Int,
    gridState: LazyGridState = rememberLazyGridState(),
    followingViewModel: DynamicFollowingViewModel,
    followingUsers: List<DynamicFollowUser>,
    selectedMid: Long?,
    unreadMids: Set<Long>,
    followingLoading: Boolean,
    onAllClick: () -> Unit,
    onUserClick: (Long) -> Unit,
) {
    val viewModel: LiveListViewModel = viewModel(key = "dynamic-live") {
        LiveListViewModel(container.live, following = true)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    BindScrollToTop(gridState, enabled = active)
    val scope = rememberCoroutineScope()
    val pullState = rememberFullPagePullToRefreshState()
    val titleHeightPx = with(LocalDensity.current) { TitleRowHeight.toPx() }
    val showSkeleton = state.isInitialLoading && state.items.isEmpty()

    LaunchedEffect(gridState, active, showSkeleton) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            if (showSkeleton) {
                0f
            } else {
                val first = gridState.layoutInfo.visibleItemsInfo.firstOrNull()
                when {
                    first == null -> {
                        if (gridState.firstVisibleItemIndex > 0) titleHeightPx
                        else gridState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, titleHeightPx)
                    }
                    first.index > 0 -> titleHeightPx
                    else -> (-first.offset.y).toFloat().coerceIn(0f, titleHeightPx)
                }
            }
        }
            .distinctUntilChanged()
            .collect(onCollapse)
    }
    LaunchedEffect(gridState, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val current = viewModel.state.value
                val size = current.items.size
                if (lastVisible != null && size > 0 && !current.isEnd && lastVisible >= size - 4) {
                    viewModel.loadMore()
                }
            }
    }

    val segmentTop = topInset + 8.dp

    DoubleTapRefreshEffect(
        refreshTick = refreshTick,
        active = active,
        pullState = pullState,
        isRefreshing = { viewModel.state.value.isRefreshing },
        isAtTop = { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 },
        scrollNearTopAndAnimate = {
            if (gridState.firstVisibleItemIndex > 6) {
                gridState.scrollToItem(6)
            }
            gridState.animateScrollToItem(0)
        },
        onStartRefresh = { minSpin, postBarrier, barrier ->
            onAllClick()
            followingViewModel.refresh()
            viewModel.refresh(
                minimumSpinMillis = minSpin,
                minAfterBarrierMillis = postBarrier,
                waitBeforeCommit = barrier,
            )
        },
    )

    val columns = adaptiveGridColumns(LocalScreenConfig.current, portraitColumns = 2, minCardWidthDp = 240)
    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    BiliFullPagePullToRefresh(
        isRefreshing = state.isRefreshing,
        onRefreshWithBarrier = { minSpin, postBarrier, barrier ->
            if (gridState.firstVisibleItemIndex > 0) {
                scope.launch { gridState.scrollToItem(0) }
            }
            onAllClick()
            followingViewModel.refresh()
            viewModel.refresh(
                minimumSpinMillis = minSpin,
                minAfterBarrierMillis = postBarrier,
                waitBeforeCommit = barrier,
            )
        },
        modifier = Modifier.fillMaxSize(),
        state = pullState,
        // 和顶栏下沿对齐，刷新球从胶囊行底边自然拉出。
        contentPadding = PaddingValues(top = topInset + feedSegmentRowHeight()),
        colors = fullPagePullToRefreshColors(backgroundColor = pageContainerColor()),
        refreshTexts = FullPageRefreshTexts,
    ) {
        val startPad = 12.dp + safePadding.calculateLeftPadding(layoutDirection)
        val topPad = segmentTop + feedSegmentRowHeight()
        val endPad = 12.dp + safePadding.calculateRightPadding(layoutDirection)
        val bottomPad = 66.dp + navBottomPadding()
        val density = LocalDensity.current
        val topPadPx = with(density) { topPad.toPx() }
        val bottomPadPx = with(density) { bottomPad.toPx() }
        val autoPlay = rememberDynamicInlineAutoPlay(
            container = container,
            isScrolling = gridState.isScrollInProgress,
            active = active,
            isTabActive = isTabActive,
            viewerOpen = viewerOpen,
            itemsVersion = state.items.size,
        )
        CompositionLocalProvider(LocalDynamicInlineAutoPlay provides autoPlay) {
        SkeletonRevealContainer(
            showSkeleton = showSkeleton,
            resetKey = "dynamic-live",
            modifier = Modifier.fillMaxSize(),
            skeleton = {
                DynamicLiveGridSkeleton(
                    columns = columns,
                    startPad = startPad,
                    topPad = topPad,
                    endPad = endPad,
                    bottomPad = bottomPad,
                )
            },
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        val root = coords.boundsInRoot()
                        val vTop = (root.top + topPadPx).coerceAtMost(root.bottom)
                        val vBottom = (root.bottom - bottomPadPx).coerceAtLeast(vTop)
                        autoPlay.setViewportBounds(Rect(root.left, vTop, root.right, vBottom))
                    }
                    .scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = startPad,
                    top = topPad,
                    end = endPad,
                    bottom = bottomPad,
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "dynamic-following-users", span = { GridItemSpan(maxLineSpan) }) {
                    DynamicFollowingBar(
                        users = followingUsers,
                        selectedMid = selectedMid,
                        unreadMids = unreadMids,
                        isLoading = followingLoading,
                        onAllClick = onAllClick,
                        onUserClick = onUserClick,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                if (state.items.isEmpty() && !state.isInitialLoading) {
                    item(key = "state", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth()) {
                            if (state.error != null) {
                                ErrorState(state.error.orEmpty()) {
                                    onAllClick()
                                    scope.launch {
                                        followingViewModel.refresh()
                                        viewModel.refresh()
                                    }
                                }
                            } else {
                                EmptyState("关注的主播暂时都没在播")
                            }
                        }
                    }
                }
                items(
                    items = state.items,
                    key = { it.roomId },
                    contentType = { "dynamic-live-card" },
                ) { room ->
                    LiveRoomCard(
                        room = room,
                        focusKey = "live-tab:${room.roomId}",
                        onClick = { nav.push(Route.LiveRoom(room.roomId)) },
                    )
                }
                if (state.items.isNotEmpty()) {
                    item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            when {
                                state.isLoadingMore -> LoadingState(verticalPadding = 16.dp, compact = true)
                                state.isEnd -> Text(
                                    text = "没有更多了",
                                    color = COUITheme.colorScheme.onSurfaceSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
