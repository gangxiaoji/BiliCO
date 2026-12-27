package erl.bilico.feature.dynamic

import erl.bilico.platform.showToast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.rememberHorizontalSafePadding
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.data.model.Comment
import erl.bilico.data.model.CommentSort
import erl.bilico.data.model.DynamicImage
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.CommentComposerSheet
import erl.bilico.feature.comment.CommentSkeletonCard
import erl.bilico.feature.comment.CommentTabSkeletonSpecs
import erl.bilico.feature.comment.CommentViewModel
import erl.bilico.feature.comment.LocalCommentTarget
import erl.bilico.feature.comment.ReplyDetailOverlay
import erl.bilico.feature.comment.ReplyThreadController
import erl.bilico.feature.comment.rememberCommentFocusHighlight
import erl.bilico.feature.comment.rememberInlineCommentRevealState
import erl.bilico.feature.comment.rememberSortFadeTransition
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.LocalImageOriginScope
import erl.bilico.ui.LocalRouteTransition
import erl.bilico.ui.LocalTopBarBounds
import erl.bilico.ui.LocalVerticalRailActive
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.PublishVerticalRailTopButtons
import erl.bilico.ui.Route
import erl.bilico.ui.TopBarBounds
import erl.bilico.ui.backRailButton
import erl.bilico.ui.asRowScrollState
import erl.bilico.ui.components.BackIconButton
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.compactNavBarBottomPadding
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.pinnedHeight
import erl.bilico.ui.rememberImageOriginScope
import erl.bilico.ui.reportTopBarBottom
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.PinnedScrollBehavior
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.flow.distinctUntilChanged

private sealed interface DynComposeTarget {
    data object Main : DynComposeTarget
    data class Reply(val root: Comment) : DynComposeTarget
}

/**
 * 动态详情页（对齐 PiliPlus / BiliPai）：
 * 顶部完整展示原动态卡片（含转发原帖整块卡片、全文表情与配图），下方在同一个滚动列表中直接展示评论区。
 */
@Composable
fun DynamicDetailScreen(
    container: AppContainer, nav: NavState, dynamicId: String,
    commentRootId: Long = 0L, commentTargetId: Long = 0L,
    commentMatchAuthor: String = "", commentMatchText: String = "",
    commentMatchMid: Long = 0L,
) {
    val cleanId = remember(dynamicId) { dynamicId.trim() }
    var item by remember(cleanId) { mutableStateOf(container.dynamic.peekSeed(cleanId)) }
    var isLoading by remember(cleanId) { mutableStateOf(item == null) }
    var error by remember(cleanId) { mutableStateOf<String?>(null) }
    var reloadTrigger by remember(cleanId) { mutableStateOf(0) }
    var imageViewer by remember { mutableStateOf<Pair<List<DynamicImage>, Int>?>(null) }
    val onWatchLater = rememberDynamicWatchLater(container)
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val account by container.session.account.collectAsStateWithLifecycle()
    val currentMid = account?.mid ?: container.session.mid()
    val routeTransition = LocalRouteTransition.current
    var enterSettled by remember {
        mutableStateOf(
            routeTransition == null || (!routeTransition.exiting() && routeTransition.progress() >= 0.999f),
        )
    }
    var commentsSettled by remember { mutableStateOf(enterSettled) }
    if (!commentsSettled && routeTransition != null) {
        LaunchedEffect(routeTransition) {
            while (!routeTransition.exiting() && routeTransition.progress() < 0.999f) {
                withFrameNanos { }
            }
            if (routeTransition.exiting()) return@LaunchedEffect
            enterSettled = true
            withFrameNanos { }
            if (routeTransition.exiting()) return@LaunchedEffect
            commentsSettled = true
        }
    }

    LaunchedEffect(cleanId, reloadTrigger) {
        val seeded = item != null
        if (seeded && routeTransition != null) {
            while (!routeTransition.exiting() && routeTransition.progress() < 0.999f) {
                withFrameNanos { }
            }
            if (routeTransition.exiting()) return@LaunchedEffect
        }
        if (!seeded) isLoading = true
        error = null
        container.dynamic.detail(cleanId)
            .onSuccess { fetched ->
                if (seeded && routeTransition != null) {
                    while (!routeTransition.exiting() && routeTransition.progress() < 0.999f) {
                        withFrameNanos { }
                    }
                    // 等动画结束后的评论首帧也落位，再应用完整详情回包，避免与进场落定同一帧叠加重排。
                    repeat(2) { withFrameNanos { } }
                }
                val current = item
                val next = if (current != null && current.dynamicId == fetched.dynamicId && current.liked != fetched.liked) {
                    fetched.copy(liked = current.liked, likeCount = current.likeCount)
                } else {
                    fetched
                }
                if (next != current) item = next
                isLoading = false
            }
            .onFailure { err ->
                isLoading = false
                if (item == null) {
                    error = err.message ?: "动态加载失败"
                }
            }
    }

    val currentItem = item
    val commentOid = currentItem?.commentOid ?: 0L
    val commentType = currentItem?.commentType?.takeIf { it > 0 } ?: 17
    val commentViewModel: CommentViewModel? = if (enterSettled && commentOid > 0L) {
        viewModel(key = "dyn-comment-$commentType-$commentOid-$commentRootId-$commentTargetId-$commentMatchMid-${commentMatchAuthor.hashCode()}-${commentMatchText.hashCode()}") {
            CommentViewModel(
                container.comments, commentOid, commentType, commentRootId, commentTargetId,
                upMid = currentItem?.authorMid ?: 0L,
                targetMatchAuthor = commentMatchAuthor,
                targetMatchText = commentMatchText,
                targetMatchMid = commentMatchMid,
            )
        }
    } else {
        null
    }
    val commentState = if (enterSettled) commentViewModel?.state?.collectAsStateWithLifecycle()?.value else null
    val blocks by container.blocks.snapshot.collectAsStateWithLifecycle()
    val visibleComments = remember(commentState?.items, blocks, commentsSettled) {
        if (!commentsSettled) emptyList()
        else commentState?.items.orEmpty().mapNotNull { blocks.filterCommentTree(it) }
    }
    val isLandscape = LocalScreenConfig.current.isLandscape
    val listState = rememberLazyListState()
    val postListState = rememberLazyListState()
    val sortTransition = rememberSortFadeTransition(
        renderedSort = commentState?.renderedSort ?: CommentSort.Hot,
        items = visibleComments,
        resetKey = commentOid,
    )
    val showInlineCommentSkeleton = !commentsSettled ||
        commentViewModel == null ||
        commentState == null ||
        (commentState.isLoading && sortTransition.currentItems.isEmpty())
    val commentRevealState = rememberInlineCommentRevealState(
        showSkeleton = showInlineCommentSkeleton,
        resetKey = cleanId,
    )
    val replyThread = remember(cleanId) { ReplyThreadController() }
    var composeTarget by remember { mutableStateOf<DynComposeTarget?>(null) }
    var highlightedCommentId by remember(cleanId) { mutableLongStateOf(0L) }
    val highlightStrength = rememberCommentFocusHighlight(highlightedCommentId) { highlightedCommentId = 0L }

    LaunchedEffect(commentViewModel, replyThread) {
        if (commentViewModel != null) {
            replyThread.onSubReplyAdded = commentViewModel::onSubReplyAdded
            replyThread.onSubReplyDeleted = commentViewModel::onSubReplyDeleted
            replyThread.onRootDeleted = commentViewModel::removeCommentLocally
        }
    }

    BindScrollToTop(listState)
    LaunchedEffect(commentState?.focusRootId, sortTransition.currentItems, enterSettled, commentsSettled, isLandscape) {
        val focusId = commentState?.focusRootId ?: 0L
        if (enterSettled && commentsSettled && focusId > 0L && sortTransition.currentItems.isNotEmpty()) {
            val idx = sortTransition.currentItems.indexOfFirst { it.id == focusId }
            if (idx >= 0) {
                highlightedCommentId = focusId
                withFrameNanos { }
                val headerOffset = if (isLandscape) 1 else 2
                listState.animateScrollToItem(headerOffset + idx)
                commentViewModel?.consumeFocusTarget()
            }
        }
    }

    LaunchedEffect(commentState?.pendingReplyDialog) {
        val pending = commentState?.pendingReplyDialog ?: return@LaunchedEffect
        replyThread.open(pending.root, pending.targetReplyId, pending.targetReply)
        commentViewModel?.consumeReplyDialog()
    }
    LaunchedEffect(listState, commentViewModel, isLandscape) {
        val vm = commentViewModel ?: return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val total = listState.layoutInfo.totalItemsCount
                val minCount = if (isLandscape) 1 else 2
                if (lastVisible != null && total > minCount && lastVisible >= total - 3) {
                    vm.loadMore()
                }
            }
    }

    val pageColor = pageContainerColor()
    val backdrop = rememberLayerBackdrop()
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight)
    val topBarBounds = remember { TopBarBounds() }
    val scrollBehavior = PinnedScrollBehavior()
    val density = LocalDensity.current
    val thresholdPx = with(density) { AppBarBlurOverlayDefaults.ScrollAlphaThresholdDp.dp.toPx() }
    LaunchedEffect(listState, postListState, isLandscape, scrollBehavior, thresholdPx) {
        snapshotFlow {
            val commentPx = listState.topBarScrollPx()
            val postPx = if (isLandscape) postListState.topBarScrollPx() else 0f
            -maxOf(commentPx, postPx).coerceAtMost(thresholdPx)
        }.collect { target ->
            scrollBehavior.state.contentOffset = target
        }
    }
    val rowScrollState = remember(listState) { listState.asRowScrollState() }
    val postRowScrollState = remember(postListState) { postListState.asRowScrollState() }
    val imageOriginScope = rememberImageOriginScope(listState, topBarBounds)
    val postImageOriginScope = rememberImageOriginScope(postListState, topBarBounds)
    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    val contentTop = glassBarContentTop(topBarHeight, 10.dp)
    val listPadding = PaddingValues(
        start = 12.dp + safePadding.calculateLeftPadding(layoutDirection),
        top = contentTop,
        end = 12.dp + safePadding.calculateRightPadding(layoutDirection),
        bottom = 88.dp + navBottomPadding(),
    )
    val compactBottomInset = compactNavBarBottomPadding()

    val scrollEnabled = routeTransition?.exiting()?.not() ?: true

    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent { if (!replyThread.coverOpaque) drawContent() },
    ) {
        CompositionLocalProvider(
            LocalTopBarBounds provides topBarBounds,
            LocalImageOriginScope provides imageOriginScope,
            LocalCommentTarget provides (commentOid to commentType),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdropIf(BlurEffectsEnabled, backdrop)
                    .background(pageColor),
            ) {
                if (isLandscape && currentItem != null) {
                    Row(Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalImageOriginScope provides postImageOriginScope) {
                            LazyColumn(
                                state = postListState,
                                userScrollEnabled = scrollEnabled,
                                modifier = Modifier
                                    .weight(0.48f)
                                    .fillMaxHeight()
                                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                                    .scrollEndHaptic(),
                                contentPadding = PaddingValues(
                                    start = 12.dp + safePadding.calculateLeftPadding(layoutDirection),
                                    top = contentTop,
                                    end = 6.dp,
                                    bottom = 24.dp + navBottomPadding(),
                                ),
                            ) {
                                item(key = "dynamic-card") {
                                    DynamicDetailPostCard(
                                        item = currentItem,
                                        cleanId = cleanId,
                                        currentMid = currentMid,
                                        container = container,
                                        nav = nav,
                                        context = context,
                                        scope = scope,
                                        rowScrollState = postRowScrollState,
                                        onOpenImage = { imgs, idx -> imageViewer = imgs to idx },
                                        onWatchLater = onWatchLater,
                                        onUpdateItem = { item = it },
                                    )
                                }
                            }
                        }
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = scrollEnabled,
                            modifier = Modifier
                                .weight(0.52f)
                                .fillMaxHeight()
                                .nestedScroll(scrollBehavior.nestedScrollConnection)
                                .scrollEndHaptic(),
                            contentPadding = PaddingValues(
                                start = 6.dp,
                                top = contentTop,
                                end = 12.dp + safePadding.calculateRightPadding(layoutDirection),
                                bottom = 88.dp + navBottomPadding(),
                            ),
                        ) {
                            dynamicDetailCommentItems(
                                currentItem = currentItem,
                                hasCommentArea = commentOid > 0L,
                                commentViewModel = commentViewModel,
                                commentState = commentState,
                                revealState = commentRevealState,
                                renderedComments = sortTransition.currentItems,
                                commentAlpha = { sortTransition.itemAlpha() },
                                container = container,
                                nav = nav,
                                replyThread = replyThread,
                                currentMid = currentMid,
                                onReply = { composeTarget = DynComposeTarget.Reply(it) },
                                onOpenImage = { imgs, idx -> imageViewer = imgs to idx },
                                headerTopPadding = false,
                                highlightedCommentId = highlightedCommentId,
                                highlightStrength = highlightStrength,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = scrollEnabled,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                            .scrollEndHaptic(),
                        contentPadding = listPadding,
                    ) {
                        when {
                            currentItem == null && isLoading -> item(key = "loading") {
                                val shimmerProgress = rememberSkeletonShimmerProgress()
                                val shimmerColors = rememberSkeletonShimmerColors()
                                Column(Modifier.fillMaxWidth()) {
                                    DynamicCardSkeleton(
                                        withMedia = true,
                                        shortText = false,
                                        shimmerProgress = shimmerProgress,
                                        shimmerColors = shimmerColors,
                                    )
                                    repeat(3) { idx ->
                                        CommentSkeletonCard(
                                            spec = CommentTabSkeletonSpecs[idx % CommentTabSkeletonSpecs.size],
                                            shimmerProgress = shimmerProgress,
                                            shimmerColors = shimmerColors,
                                        )
                                    }
                                }
                            }

                            currentItem == null && error != null -> item(key = "error") {
                                ErrorState(error.orEmpty(), onRetry = { reloadTrigger++ })
                            }

                            currentItem == null -> item(key = "empty") {
                                EmptyState("动态不存在或已删除")
                            }

                            else -> {
                                item(key = "dynamic-card") {
                                    DynamicDetailPostCard(
                                        item = currentItem,
                                        cleanId = cleanId,
                                        currentMid = currentMid,
                                        container = container,
                                        nav = nav,
                                        context = context,
                                        scope = scope,
                                        rowScrollState = rowScrollState,
                                        onOpenImage = { imgs, idx -> imageViewer = imgs to idx },
                                        onWatchLater = onWatchLater,
                                        onUpdateItem = { item = it },
                                    )
                                }
                                dynamicDetailCommentItems(
                                    currentItem = currentItem,
                                    hasCommentArea = commentOid > 0L,
                                    commentViewModel = commentViewModel,
                                    commentState = commentState,
                                    revealState = commentRevealState,
                                    renderedComments = sortTransition.currentItems,
                                    commentAlpha = { sortTransition.itemAlpha() },
                                    container = container,
                                    nav = nav,
                                    replyThread = replyThread,
                                    currentMid = currentMid,
                                    onReply = { composeTarget = DynComposeTarget.Reply(it) },
                                    onOpenImage = { imgs, idx -> imageViewer = imgs to idx },
                                    headerTopPadding = true,
                                    highlightedCommentId = highlightedCommentId,
                                    highlightStrength = highlightStrength,
                                )
                            }
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
            LocalEdgeToEdge provides true,
        ) {
            PinnedBarDensity {
                val railActive = LocalVerticalRailActive.current
                PublishVerticalRailTopButtons(
                    ownerKey = "dynamic_detail",
                    topButtons = listOf(backRailButton(onClick = nav::pop)),
                )
                SmallTopAppBar(
                    title = "动态详情",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .reportTopBarBottom(topBarBounds),
                    color = pageColor,
                    showDivider = false,
                    gradientGlass = BlurEffectsEnabled,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = { if (!railActive) BackIconButton(onClick = nav::pop) },
                )
            }
        }

        if (commentViewModel != null) {
            commentState?.message?.let { toast ->
                Text(
                    text = toast,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp + compactBottomInset)
                        .clip(SquircleShape(8.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    style = COUITheme.textStyles.footnote1,
                    color = Color.White,
                )
            }

            DynamicCommentFab(
                nav = nav,
                topBarBounds = topBarBounds,
                onClick = {
                    if (!container.session.isLoggedIn()) {
                        commentViewModel.showMessage("请先登录")
                    } else {
                        composeTarget = DynComposeTarget.Main
                    }
                },
            )
        }
    }

    if (enterSettled && commentViewModel != null) {
        when (val target = composeTarget) {
            DynComposeTarget.Main -> CommentComposerSheet(
                container = container,
                hint = "发一条友善的评论",
                onSubmit = { text, pictures, atMids ->
                    composeTarget = null
                    commentViewModel.postComment(text, pictures, atMids)
                },
                onDismiss = { composeTarget = null },
            )

            is DynComposeTarget.Reply -> CommentComposerSheet(
                container = container,
                hint = "回复 @${target.root.userName}",
                onSubmit = { text, pictures, atMids ->
                    composeTarget = null
                    commentViewModel.postReply(target.root, text, pictures, atMids)
                },
                onDismiss = { composeTarget = null },
            )

            null -> Unit
        }

        ReplyDetailOverlay(
            controller = replyThread,
            container = container,
            oid = commentOid,
            type = commentType,
            upMid = currentItem?.authorMid ?: 0L,
            latestItems = commentState?.items.orEmpty(),
            topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            onOpenUser = { mid -> nav.push(Route.Space(mid)) },
            modifier = Modifier.fillMaxSize(),
        )
    }

    imageViewer?.let { (images, index) ->
        DynamicImageViewer(
            images = images,
            initialIndex = index,
            onDismiss = { imageViewer = null },
        )
    }
}
