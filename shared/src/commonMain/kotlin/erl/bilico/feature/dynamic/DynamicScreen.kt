package erl.bilico.feature.dynamic

import erl.bilico.platform.showToast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.WideScreenMinWidthDp
import erl.bilico.platform.adaptiveGridColumns
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.platform.rememberSingleColumnHorizontalPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.model.DynamicItemUi
import erl.bilico.data.model.DynamicHotReply
import erl.bilico.data.model.DynamicVideoCard
import erl.bilico.data.repository.DynamicFeedType
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.CommentComposerSheet
import erl.bilico.feature.feed.feedSegmentRowHeight
import erl.bilico.ui.ExpandOrigin
import erl.bilico.ui.LocalImageOriginRowKey
import erl.bilico.ui.LocalImageOriginScope
import erl.bilico.ui.NavState
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.Route
import erl.bilico.ui.asRowScrollState
import erl.bilico.ui.rememberImageOriginScope
import erl.bilico.ui.components.BiliFullPagePullToRefresh
import erl.bilico.ui.components.DoubleTapRefreshEffect
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.FullPageRefreshTexts
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.PinchColumnsContainer
import erl.bilico.ui.components.pinchReflowItemScale
import erl.bilico.ui.components.rememberPinchReflowPlacementSpec
import erl.bilico.ui.components.RefreshDivider
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.components.resolveLandscapeEffectiveColumns
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.fullPagePullToRefreshColors
import io.github.suqi8.coui.kmp.basic.rememberFullPagePullToRefreshState
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch

class DynamicScrollStates(
    val all: LazyStaggeredGridState,
    val video: LazyStaggeredGridState,
    val pgc: LazyStaggeredGridState,
    val article: LazyStaggeredGridState,
    val up: LazyStaggeredGridState,
    val live: LazyGridState,
) {
    internal fun scrollPxFor(filter: DynamicFilter): Float = when (filter) {
        DynamicFilter.ALL -> all.topBarScrollPx()
        DynamicFilter.VIDEO -> video.topBarScrollPx()
        DynamicFilter.PGC -> pgc.topBarScrollPx()
        DynamicFilter.ARTICLE -> article.topBarScrollPx()
        DynamicFilter.UP -> up.topBarScrollPx()
        DynamicFilter.LIVE -> live.topBarScrollPx()
    }
}

@Composable
fun rememberDynamicScrollStates(): DynamicScrollStates {
    val all = rememberLazyStaggeredGridState()
    val video = rememberLazyStaggeredGridState()
    val pgc = rememberLazyStaggeredGridState()
    val article = rememberLazyStaggeredGridState()
    val up = rememberLazyStaggeredGridState()
    val live = rememberLazyGridState()
    return remember(all, video, pgc, article, up, live) {
        DynamicScrollStates(all, video, pgc, article, up, live)
    }
}

@Composable
fun DynamicScreen(
    container: AppContainer,
    nav: NavState,
    topInset: Dp,
    filterIndex: Int,
    onFilterSelect: (Int) -> Unit,
    pagerState: PagerState,
    onCollapse: (Float) -> Unit,
    refreshTick: Int,
    scrollStates: DynamicScrollStates = rememberDynamicScrollStates(),
    isTabActive: Boolean = true,
) {
    val account by container.session.account.collectAsStateWithLifecycle()
    val loggedIn = account != null
    val currentMid = account?.mid ?: container.session.mid()
    var selectedAuthorMid by remember(currentMid) { mutableStateOf<Long?>(null) }
    val context = LocalPlatformContext.current
    val screenConfig = LocalScreenConfig.current
    val foldableMode by container.settings.foldableMode.collectAsStateWithLifecycle()
    val generalColumns by container.settings.feed.dynamicColumns.collectAsStateWithLifecycle()
    val landscapeDynamicColumns by container.settings.feed.landscapeDynamicColumns.collectAsStateWithLifecycle()
    val foldableColumns by container.settings.feed.foldableDynamicColumns.collectAsStateWithLifecycle()
    val preferredColumns = if (foldableMode && screenConfig.maxScreenWidthDp >= WideScreenMinWidthDp) {
        foldableColumns
    } else {
        generalColumns
    }
    val columns = resolveLandscapeEffectiveColumns(
        savedLandscapeColumns = landscapeDynamicColumns,
        screenConfig = screenConfig,
        portraitFallback = preferredColumns,
        minCardWidthDp = if (preferredColumns <= 1) 420 else 320,
    )
    var viewer by remember { mutableStateOf<Pair<List<DynamicImage>, Int>?>(null) }
    val onWatchLater = rememberDynamicWatchLater(container)

    // 当前动态页只保留关注动态流；状态回写仍跟 pager 的 settledPage 对齐。
    LaunchedEffect(filterIndex) {
        if (filterIndex != 0) selectedAuthorMid = null
        if (pagerState.settledPage != filterIndex) pagerState.animateScrollToPage(filterIndex)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect(onFilterSelect)
    }

    if (!loggedIn) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topInset + feedSegmentRowHeight() + 8.dp, bottom = 66.dp + navBottomPadding()),
            contentAlignment = Alignment.Center,
        ) {
            EmptyState(
                text = "登录后查看动态",
                action = {
                    TextButton(text = "去登录", onClick = { nav.popToMe() })
                },
            )
        }
        return
    }

    val followingViewModel: DynamicFollowingViewModel = viewModel(key = "dynamic-following-$currentMid") {
        DynamicFollowingViewModel(container.relations, container.live, container.session, container.appContext)
    }
    val followingState by followingViewModel.state.collectAsStateWithLifecycle()
    val onFollowingSelection: (Long?) -> Unit = { mid ->
        if (mid == null) {
            selectedAuthorMid = null
        } else if (selectedAuthorMid == mid) {
            selectedAuthorMid = null
        } else {
            followingViewModel.markSeen(mid)
            selectedAuthorMid = mid
        }
    }

    val activeFilter = DynamicFilters.getOrNull(pagerState.currentPage)?.first
    val activeScrollState = when (activeFilter) {
        DynamicFilter.ALL -> scrollStates.all
        DynamicFilter.VIDEO -> scrollStates.video
        DynamicFilter.PGC -> scrollStates.pgc
        DynamicFilter.ARTICLE -> scrollStates.article
        DynamicFilter.UP -> scrollStates.up
        else -> null
    }
    PinchColumnsContainer(
        enabled = screenConfig.isLandscape && activeFilter != DynamicFilter.LIVE,
        columns = columns,
        onColumnsChange = container.settings.feed::setLandscapeDynamicColumns,
        scrollableState = activeScrollState,
        hudTopOffset = topInset + 8.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { DynamicFilters[it].second },
        ) { page ->
            erl.bilico.ui.components.PagerPageVisibilityScope(pagerState, page) {
            val filter = DynamicFilters[page].first
            when (filter) {
                DynamicFilter.LIVE -> DynamicLiveTab(
                    container = container,
                    nav = nav,
                    topInset = topInset,
                    active = pagerState.settledPage == page,
                    isTabActive = isTabActive,
                    viewerOpen = viewer != null,
                    onCollapse = onCollapse,
                    refreshTick = refreshTick,
                    gridState = scrollStates.live,
                    followingViewModel = followingViewModel,
                    followingUsers = followingState.users,
                    selectedMid = selectedAuthorMid,
                    unreadMids = followingState.unreadMids,
                    followingLoading = followingState.isLoading,
                    onAllClick = { onFollowingSelection(null) },
                    onUserClick = { onFollowingSelection(it) },
                )

                DynamicFilter.ALL, DynamicFilter.VIDEO, DynamicFilter.PGC,
                DynamicFilter.ARTICLE, DynamicFilter.UP -> {
                    val type = when (filter) {
                        DynamicFilter.ALL -> DynamicFeedType.ALL
                        DynamicFilter.VIDEO -> DynamicFeedType.VIDEO
                        DynamicFilter.PGC -> DynamicFeedType.PGC
                        DynamicFilter.ARTICLE -> DynamicFeedType.ARTICLE
                        DynamicFilter.UP -> DynamicFeedType.UP
                        DynamicFilter.LIVE -> DynamicFeedType.ALL
                    }
                    val tabListState = when (filter) {
                        DynamicFilter.ALL -> scrollStates.all
                        DynamicFilter.VIDEO -> scrollStates.video
                        DynamicFilter.PGC -> scrollStates.pgc
                        DynamicFilter.ARTICLE -> scrollStates.article
                        DynamicFilter.UP -> scrollStates.up
                        DynamicFilter.LIVE -> scrollStates.all
                    }
                    // 每个筛选一份自己的列表：滑到对面那页时内容已经加载好，不会先空一下再重新拉。
                    val viewModel: DynamicViewModel = viewModel(
                        key = "dynamic-${type.name}-$currentMid",
                    ) {
                        DynamicViewModel(container.dynamic, container.session, type, selectedAuthorMid)
                    }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val blocks by container.blocks.snapshot.collectAsStateWithLifecycle()
                    LaunchedEffect(loggedIn) { viewModel.onLoginStateChanged(loggedIn) }
                    LaunchedEffect(viewModel, selectedAuthorMid) {
                        viewModel.setAuthorFilter(selectedAuthorMid)
                    }

                    DynamicContent(
                        container = container,
                        state = state,
                        blocks = blocks,
                        viewModel = viewModel,
                        listState = tabListState,
                        columns = columns,
                        isLandscape = screenConfig.isLandscape,
                        topInset = topInset,
                        active = pagerState.settledPage == page,
                        isTabActive = isTabActive,
                        viewerOpen = viewer != null,
                        onCollapse = onCollapse,
                        refreshTick = refreshTick,
                        onOpenUser = { nav.push(Route.Space(it)) },
                        onOpenVideo = { bvid, origin, startSec ->
                            nav.push(Route.Video(bvid, startSec = startSec), origin)
                        },
                        onOpenImage = { images, index -> viewer = images to index },
                        onOpenDynamic = { item, origin ->
                            val articleId = item.article?.articleId ?: 0L
                            val dynId = item.dynamicId.ifBlank { item.article?.dynamicId.orEmpty() }
                            val headerTitle = item.title.ifBlank { item.authorName }
                            val video = item.video
                            when {
                                articleId > 0L -> nav.push(Route.Article(articleId, headerTitle))
                                dynId.isNotBlank() -> nav.push(Route.Opus(dynId, headerTitle), origin)
                                video != null -> nav.push(Route.Video(video.bvid, initialAspect = video.aspect), origin)
                            }
                        },
                        onWatchLater = onWatchLater,
                        onOpenLive = { roomId -> nav.push(Route.LiveRoom(roomId)) },
                        currentMid = currentMid,
                        onDelete = { target ->
                            viewModel.deleteDynamic(target) { _, message ->
                                showToast(context, message)
                            }
                        },
                        onLike = { target ->
                            viewModel.toggleLike(target) { ok, message ->
                                if (!ok) showToast(context, message)
                            }
                        },
                        onOpenHotReply = { target, reply, origin ->
                            val video = target.video
                            val articleId = target.article?.articleId ?: 0L
                            val dynId = target.dynamicId.ifBlank { target.article?.dynamicId.orEmpty() }
                            val headerTitle = target.title.ifBlank { target.authorName }
                            when {
                                video != null -> nav.push(
                                    Route.Video(
                                        bvid = video.bvid,
                                        commentRootId = reply.rpid,
                                        commentMatchAuthor = reply.authorName,
                                        commentMatchText = reply.contentText,
                                        commentMatchMid = reply.authorMid,
                                        initialAspect = video.aspect,
                                    ),
                                    origin,
                                )

                                articleId > 0L -> nav.push(
                                    Route.Article(
                                        cvId = articleId,
                                        title = headerTitle,
                                        commentRootId = reply.rpid,
                                        commentMatchAuthor = reply.authorName,
                                        commentMatchText = reply.contentText,
                                        commentMatchMid = reply.authorMid,
                                    ),
                                )

                                dynId.isNotBlank() -> nav.push(
                                    Route.Opus(
                                        dynamicId = dynId,
                                        title = headerTitle,
                                        commentRootId = reply.rpid,
                                        commentMatchAuthor = reply.authorName,
                                        commentMatchText = reply.contentText,
                                        commentMatchMid = reply.authorMid,
                                    ),
                                    origin,
                                )
                            }
                        },
                        followingViewModel = followingViewModel,
                        followingUsers = followingState.users,
                        selectedAuthorMid = selectedAuthorMid,
                        unreadMids = followingState.unreadMids,
                        followingLoading = followingState.isLoading,
                        onAllFollowingClick = { onFollowingSelection(null) },
                        onFollowingUserClick = { onFollowingSelection(it) },
                    )
                }
            }
            }
        }
    }

    viewer?.let { (images, index) ->
        DynamicImageViewer(
            images = images,
            initialIndex = index,
            onDismiss = { viewer = null },
        )
    }
}

/** 刷新换批时旧列表淡出、新列表淡入的时长。 */
private const val SwapFadeOutMillis = 50
private const val SwapFadeInMillis = 100

/** 刷新拼接线的固定 key，重排时不会和动态卡片抢位置。 */
private const val RefreshDividerKey = "dynamic-refresh-divider"

/** 列表当前真正画出来的那一批；刷新结果要等淡出完才换进来。 */
private data class ShownDynamic(
    val items: List<DynamicItemUi>,
    val inserted: Int,
    val serial: Int,
)

@Composable
private fun DynamicContent(
    container: AppContainer,
    state: DynamicUiState,
    blocks: erl.bilico.data.repository.BlockSnapshot,
    viewModel: DynamicViewModel,
    listState: LazyStaggeredGridState,
    columns: Int,
    isLandscape: Boolean,
    topInset: Dp,
    active: Boolean,
    isTabActive: Boolean,
    viewerOpen: Boolean,
    onCollapse: (Float) -> Unit,
    refreshTick: Int,
    onOpenUser: (Long) -> Unit,
    onOpenVideo: (String, ExpandOrigin?, Long) -> Unit,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    onOpenDynamic: (DynamicItemUi, ExpandOrigin?) -> Unit,
    onWatchLater: (DynamicVideoCard) -> Unit,
    onOpenLive: (Long) -> Unit,
    currentMid: Long,
    onDelete: (DynamicItemUi) -> Unit,
    onLike: (DynamicItemUi) -> Unit,
    onOpenHotReply: (DynamicItemUi, DynamicHotReply, ExpandOrigin?) -> Unit,
    followingViewModel: DynamicFollowingViewModel,
    followingUsers: List<DynamicFollowUser>,
    selectedAuthorMid: Long?,
    unreadMids: Set<Long>,
    followingLoading: Boolean,
    onAllFollowingClick: () -> Unit,
    onFollowingUserClick: (Long) -> Unit,
) {
    BindScrollToTop(listState, enabled = active)
    val scope = rememberCoroutineScope()
    val pullState = rememberFullPagePullToRefreshState()
    val titleHeightPx = with(LocalDensity.current) { TitleRowHeight.toPx() }
    val pullTop = topInset + feedSegmentRowHeight()
    val segmentTop = pullTop + 8.dp

    // 刷新批次仍在显式刷新时回顶；只切换作者时保留列表和头像条当前位置。
    var shown by remember {
        mutableStateOf(ShownDynamic(state.items, state.refreshInsertedCount, state.refreshSerial))
    }
    var shownAuthorMid by remember { mutableStateOf(selectedAuthorMid) }
    var authorSwitchPending by remember { mutableStateOf(false) }
    val switchingAuthor = selectedAuthorMid != state.authorMid ||
        selectedAuthorMid != shownAuthorMid || authorSwitchPending
    val showSkeleton = !switchingAuthor && state.isInitialLoading && shown.items.isEmpty()
    val listAlpha = remember { Animatable(1f) }

    // 和推荐流同一套折叠规则：翻过第一条就收起，回到顶部才展开。只有自己是当前页时才上报。
    LaunchedEffect(listState, active, showSkeleton) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            if (showSkeleton) {
                0f
            } else {
                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                when {
                    first == null -> {
                        if (listState.firstVisibleItemIndex > 0) titleHeightPx
                        else listState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, titleHeightPx)
                    }
                    first.index > 0 -> titleHeightPx
                    else -> (-first.offset.y).toFloat().coerceIn(0f, titleHeightPx)
                }
            }
        }
            .distinctUntilChanged()
            .collect(onCollapse)
    }
    LaunchedEffect(listState, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val size = viewModel.state.value.items.size
                if (lastVisible != null && size > 0 && lastVisible >= size - 2) {
                    viewModel.loadMore()
                }
            }
    }

    LaunchedEffect(state.items, state.refreshSerial, state.error, state.authorMid, selectedAuthorMid) {
        if (shownAuthorMid != selectedAuthorMid) {
            shownAuthorMid = selectedAuthorMid
            authorSwitchPending = true
        }
        val next = ShownDynamic(state.items, state.refreshInsertedCount, state.refreshSerial)
        if (authorSwitchPending) {
            if (state.authorMid != selectedAuthorMid || (state.refreshSerial == 0 && state.error == null)) {
                return@LaunchedEffect
            }
            authorSwitchPending = false
            shown = next
            listAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        if (next.serial == shown.serial || shown.items.isEmpty()) {
            shown = next
            listAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        listAlpha.animateTo(0f, tween(SwapFadeOutMillis))
        shown = next
        listState.scrollToItem(0)
        listAlpha.animateTo(1f, tween(SwapFadeInMillis))
    }
    LaunchedEffect(viewModel, state.items, state.refreshSerial) {
        followingViewModel.observeDynamicItems(
            items = state.items,
            initialFeedLoaded = state.refreshSerial > 0,
        )
    }

    // 双击底栏当前 Tab / 双击当前筛选 / 双击顶栏：立刻异步拉取，同时回顶并显示刷新球；等刷新球播完一小段后再显现新内容。
    DoubleTapRefreshEffect(
        refreshTick = refreshTick,
        active = active,
        pullState = pullState,
        isRefreshing = { viewModel.state.value.isRefreshing },
        isAtTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
        scrollNearTopAndAnimate = {
            if (listState.firstVisibleItemIndex > 6) {
                listState.scrollToItem(6)
            }
            listState.animateScrollToItem(0)
        },
        onStartRefresh = { minSpin, postBarrier, barrier ->
            onAllFollowingClick()
            followingViewModel.refresh()
            viewModel.refresh(
                minimumSpinMillis = minSpin,
                minAfterBarrierMillis = postBarrier,
                waitBeforeCommit = barrier,
                resetAuthorFilter = true,
            )
        },
    )

    val rowScrollState = remember(listState) { listState.asRowScrollState() }
    val imageOriginScope = rememberImageOriginScope(listState)
    val autoPlay = rememberDynamicInlineAutoPlay(
        container = container,
        isScrolling = listState.isScrollInProgress,
        active = active,
        isTabActive = isTabActive,
        viewerOpen = viewerOpen,
        itemsVersion = shown.serial * 10_000 + shown.items.size,
    )
    val openVideoWithResume: (String, ExpandOrigin?) -> Unit = remember(onOpenVideo, autoPlay) {
        { bvid, origin ->
            val startSec = autoPlay.resumePositionSec(bvid)
            onOpenVideo(bvid, origin, startSec)
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalImageOriginScope provides imageOriginScope,
        LocalDynamicInlineAutoPlay provides autoPlay,
    ) {
    Box(Modifier.fillMaxSize()) {
        BiliFullPagePullToRefresh(
            isRefreshing = state.isRefreshing,
            onRefreshWithBarrier = { minSpin, postBarrier, barrier ->
                onAllFollowingClick()
                followingViewModel.refresh()
                viewModel.refresh(
                    minimumSpinMillis = minSpin,
                    minAfterBarrierMillis = postBarrier,
                    waitBeforeCommit = barrier,
                    resetAuthorFilter = true,
                )
            },
            modifier = Modifier.fillMaxSize(),
            state = pullState,
            contentPadding = PaddingValues(top = pullTop),
            colors = fullPagePullToRefreshColors(backgroundColor = pageContainerColor()),
            refreshTexts = FullPageRefreshTexts,
        ) {
            val gridSpacing = if (columns >= 3) 8.dp else 10.dp
            val horizontalPadding = if (columns <= 1) {
                rememberSingleColumnHorizontalPadding()
            } else {
                val safe = rememberHorizontalSafePadding()
                val dir = LocalLayoutDirection.current
                PaddingValues(
                    start = safe.calculateLeftPadding(dir) + 12.dp,
                    end = safe.calculateRightPadding(dir) + 12.dp,
                )
            }
            val layoutDirection = LocalLayoutDirection.current
            val startPad = horizontalPadding.calculateLeftPadding(layoutDirection)
            val topPad = segmentTop
            val endPad = horizontalPadding.calculateRightPadding(layoutDirection)
            val bottomPad = 66.dp + navBottomPadding()
            SkeletonRevealContainer(
                showSkeleton = showSkeleton,
                resetKey = "${state.filter.name}-$currentMid",
                modifier = Modifier.fillMaxSize(),
                skeleton = {
                    DynamicFeedSkeleton(
                        columns = columns,
                        startPad = startPad,
                        topPad = topPad,
                        endPad = endPad,
                        bottomPad = bottomPad,
                        gridSpacing = gridSpacing,
                        videoOnly = state.filter == DynamicFeedType.VIDEO,
                    )
                },
            ) {
                val placementSpec = rememberPinchReflowPlacementSpec()
                val density = LocalDensity.current
                val topPadPx = with(density) { topPad.toPx() }
                val bottomPadPx = with(density) { bottomPad.toPx() }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            val root = coords.boundsInRoot()
                            val vTop = (root.top + topPadPx).coerceAtMost(root.bottom)
                            val vBottom = (root.bottom - bottomPadPx).coerceAtLeast(vTop)
                            autoPlay.setViewportBounds(Rect(root.left, vTop, root.right, vBottom))
                        }
                        .scrollEndHaptic()
                        .graphicsLayer { alpha = listAlpha.value },
                    contentPadding = PaddingValues(
                        start = startPad,
                        top = topPad,
                        end = endPad,
                        bottom = bottomPad,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                    verticalItemSpacing = 8.dp,
                ) {
                    item(key = "dynamic-following-users", span = StaggeredGridItemSpan.FullLine) {
                        DynamicFollowingBar(
                            users = followingUsers,
                            selectedMid = selectedAuthorMid,
                            unreadMids = unreadMids,
                            isLoading = followingLoading,
                            onAllClick = onAllFollowingClick,
                            onUserClick = onFollowingUserClick,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    if (shown.items.isEmpty() && !state.isInitialLoading) {
                        item(key = "state", span = StaggeredGridItemSpan.FullLine) {
                            if (state.error != null) {
                                ErrorState(state.error.orEmpty()) {
                                    onAllFollowingClick()
                                    scope.launch {
                                        followingViewModel.refresh()
                                        viewModel.refresh(resetAuthorFilter = true)
                                    }
                                }
                            } else if (state.filter == DynamicFeedType.UP && !state.isEnd) {
                                EmptyState(
                                    text = "这一页没有 UP 动态",
                                    action = {
                                        if (state.isLoadingMore) {
                                            LoadingState(verticalPadding = 0.dp, compact = true)
                                        } else {
                                            TextButton(text = "加载更早动态", onClick = viewModel::loadMore)
                                        }
                                    },
                                )
                            } else {
                                EmptyState("暂时没有动态")
                            }
                        }
                    }
                    val inserted = shown.inserted.coerceIn(0, shown.items.size)
                    val freshItems = shown.items.take(inserted).filter { blocks.shouldShowDynamic(it) }
                    val olderItems = shown.items.drop(inserted).filter { blocks.shouldShowDynamic(it) }
                    val card: @Composable (DynamicItemUi, Modifier) -> Unit = { item, itemModifier ->
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalImageOriginRowKey provides item.id,
                        ) {
                            DynamicCard(
                                item = item,
                                onOpenUser = onOpenUser,
                                onOpenVideo = openVideoWithResume,
                                onOpenImage = onOpenImage,
                                onOpenDynamic = onOpenDynamic,
                                onWatchLater = onWatchLater,
                                onOpenLive = onOpenLive,
                                currentMid = currentMid,
                                onDelete = onDelete,
                                onLike = onLike,
                                onOpenHotReply = onOpenHotReply,
                                rowScrollState = rowScrollState,
                                rowKey = item.id,
                                modifier = itemModifier,
                            )
                        }
                    }

                    itemsIndexed(
                        items = freshItems,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "dynamic-card" },
                    ) { index, item ->
                        card(
                            item,
                            Modifier
                                .pinchReflowItemScale(index, itemKey = item.id)
                                .animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = null,
                                    placementSpec = placementSpec,
                                ),
                        )
                    }

                    if (inserted in 1 until shown.items.size) {
                        item(key = RefreshDividerKey, span = StaggeredGridItemSpan.FullLine) {
                            RefreshDivider(
                                onBackToTop = {
                                    onAllFollowingClick()
                                    followingViewModel.refresh()
                                    viewModel.refresh(resetAuthorFilter = true)
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                            )
                        }
                    }

                    itemsIndexed(
                        items = olderItems,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "dynamic-card" },
                    ) { index, item ->
                        card(
                            item,
                            Modifier
                                .pinchReflowItemScale(index, itemKey = item.id)
                                .animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = null,
                                    placementSpec = placementSpec,
                                ),
                        )
                    }

                    if (shown.items.isNotEmpty()) {
                        item(key = "footer", span = StaggeredGridItemSpan.FullLine) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                if (state.isLoadingMore) {
                                    LoadingState(verticalPadding = 16.dp, compact = true)
                                } else {
                                    Text(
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
}

/** 动态页分类；LIVE 保留为旧页状态兼容项，不再显示在分类栏。 */
internal enum class DynamicFilter { ALL, VIDEO, PGC, ARTICLE, UP, LIVE }

internal val DynamicFilters = listOf(
    DynamicFilter.ALL to "全部",
    DynamicFilter.VIDEO to "投稿",
    DynamicFilter.PGC to "番剧",
    DynamicFilter.ARTICLE to "专栏",
    DynamicFilter.UP to "UP",
)

@Composable
internal fun BoxScope.DynamicPublishOverlay(
    container: AppContainer,
    composerOpen: Boolean,
    onDismissComposer: () -> Unit,
    onPublished: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2400)
            toast = null
        }
    }
    toast?.let { text ->
        Text(
            text = text,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 104.dp)
                .clip(SquircleShape(8.dp))
                .background(Color(0xCC000000))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            style = COUITheme.textStyles.footnote1,
            color = Color.White,
        )
    }
    if (composerOpen) {
        CommentComposerSheet(
            container = container,
            hint = "发布动态",
            allowPictures = true,
            submitLabel = "发布",
            allowBlankWithPictures = true,
            onSubmit = { text, pictures, atMids ->
                onDismissComposer()
                scope.launch {
                    container.dynamic.publishDynamic(text, pictures, atMids)
                        .onSuccess {
                            toast = "动态已发布"
                            onPublished()
                        }
                        .onFailure {
                            toast = it.message ?: "发布动态失败"
                        }
                }
            },
            onDismiss = onDismissComposer,
        )
    }
}
