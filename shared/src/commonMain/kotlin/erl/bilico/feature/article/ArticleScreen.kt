package erl.bilico.feature.article

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import erl.bilico.data.model.ArticleBlock
import erl.bilico.data.model.ArticleDetail
import erl.bilico.data.model.Comment
import erl.bilico.data.model.CommentSort
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.CommentComposerSheet
import erl.bilico.feature.comment.CommentViewModel
import erl.bilico.feature.comment.LocalCommentTarget
import erl.bilico.feature.comment.ReplyDetailOverlay
import erl.bilico.feature.comment.ReplyThreadController
import erl.bilico.feature.comment.inlineCommentSectionItems
import erl.bilico.feature.comment.rememberCommentFocusHighlight
import erl.bilico.feature.comment.rememberInlineCommentRevealState
import erl.bilico.feature.comment.rememberSortFadeTransition
import erl.bilico.feature.dynamic.DynamicCommentFab
import erl.bilico.feature.dynamic.DynamicImageViewer
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.ExternalLink
import erl.bilico.ui.LocalImageOriginRowKey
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
import erl.bilico.ui.components.Avatar
import erl.bilico.ui.components.BackIconButton
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.LocalOpenBvid
import erl.bilico.ui.components.LocalOpenUrl
import erl.bilico.ui.components.compactNavBarBottomPadding
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.hyperlinkColor
import erl.bilico.ui.imageOrigin
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.parseExternalLink
import erl.bilico.ui.pinnedHeight
import erl.bilico.ui.rememberImageOriginScope
import erl.bilico.ui.reportTopBarBottom
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.PinnedScrollBehavior
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private sealed interface ArticleComposeTarget {
    data object Main : ArticleComposeTarget
    data class Reply(val root: Comment) : ArticleComposeTarget
}

private sealed interface ArticleRenderChunk {
    data class TextGroup(val blocks: List<ArticleBlock>) : ArticleRenderChunk
    data class Image(val block: ArticleBlock.Image, val imageIndex: Int) : ArticleRenderChunk
    data class LinkCard(val block: ArticleBlock.LinkCard) : ArticleRenderChunk
}

private const val MAX_TEXT_GROUP_BLOCKS = 12

private fun buildArticleChunks(blocks: List<ArticleBlock>): List<ArticleRenderChunk> {
    val result = mutableListOf<ArticleRenderChunk>()
    val pendingText = mutableListOf<ArticleBlock>()
    var imageIdx = 0

    fun flushText() {
        if (pendingText.isNotEmpty()) {
            result.add(ArticleRenderChunk.TextGroup(pendingText.toList()))
            pendingText.clear()
        }
    }

    for (block in blocks) {
        when (block) {
            is ArticleBlock.Image -> {
                flushText()
                result.add(ArticleRenderChunk.Image(block, imageIdx++))
            }
            is ArticleBlock.LinkCard -> {
                flushText()
                result.add(ArticleRenderChunk.LinkCard(block))
            }
            else -> {
                pendingText.add(block)
                if (pendingText.size >= MAX_TEXT_GROUP_BLOCKS) {
                    flushText()
                }
            }
        }
    }
    flushText()
    return result
}

/** 专栏详情。正文与评论在同一滚动列表中衔接展示，支持正文长按复制与大图预览。 */
@Composable
fun ArticleScreen(
    container: AppContainer, nav: NavState, cvId: Long, initialTitle: String,
    commentRootId: Long = 0L, commentTargetId: Long = 0L,
    commentMatchAuthor: String = "", commentMatchText: String = "",
    commentMatchMid: Long = 0L,
) {
    val viewModel: ArticleViewModel = viewModel(key = "article-$cvId") { ArticleViewModel() }
    LaunchedEffect(cvId) {
        viewModel.load(cvId) { container.articles.article(cvId) }
    }
    ArticlePage(
        container = container, nav = nav, viewModel = viewModel, initialTitle = initialTitle,
        commentRootId = commentRootId, commentTargetId = commentTargetId,
        commentMatchAuthor = commentMatchAuthor, commentMatchText = commentMatchText,
        commentMatchMid = commentMatchMid,
        reload = { viewModel.load(cvId) { container.articles.article(cvId) } },
    )
}

/** 图文动态 / 动态详情。dynamicId 是 t.bilibili.com 后那段数字。 */
@Composable
fun DynamicArticleScreen(
    container: AppContainer,
    nav: NavState,
    dynamicId: String,
    initialTitle: String,
) {
    val viewModel: ArticleViewModel = viewModel(key = "dynamic-article-$dynamicId") { ArticleViewModel() }
    LaunchedEffect(dynamicId) {
        viewModel.load(dynamicId) { container.articles.dynamic(dynamicId) }
    }
    ArticlePage(
        container = container,
        nav = nav,
        viewModel = viewModel,
        initialTitle = initialTitle,
        reload = { viewModel.load(dynamicId) { container.articles.dynamic(dynamicId) } },
    )
}

@Composable
private fun ArticlePage(
    container: AppContainer, nav: NavState, viewModel: ArticleViewModel, initialTitle: String,
    commentRootId: Long = 0L, commentTargetId: Long = 0L,
    commentMatchAuthor: String = "", commentMatchText: String = "",
    commentMatchMid: Long = 0L,
    reload: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val article = state.article
    val account by container.session.account.collectAsStateWithLifecycle()
    val currentMid = account?.mid ?: container.session.mid()
    val scope = rememberCoroutineScope()
    val openBvid = LocalOpenBvid.current
    val openUrl = LocalOpenUrl.current

    val onOpenLink: (String) -> Unit = remember(nav, openBvid, openUrl) {
        { rawUrl ->
            val trimmed = rawUrl.trim()
            val normalized = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
            when (val parsed = parseExternalLink(normalized)) {
                is ExternalLink.Video -> {
                    val target = parsed.bvid ?: parsed.aid?.let { "https://www.bilibili.com/video/av$it" }
                    if (target != null) openBvid?.invoke(target) else openUrl?.invoke(normalized, null)
                }
                is ExternalLink.Article -> nav.push(Route.Article(parsed.cvId))
                is ExternalLink.Opus -> nav.push(Route.Opus(parsed.dynamicId))
                is ExternalLink.Pgc -> nav.push(Route.Pgc(parsed.seasonId, parsed.epId, parsed.startSec))
                is ExternalLink.LiveRoom -> nav.push(Route.LiveRoom(parsed.roomId))
                is ExternalLink.Space -> nav.push(Route.Space(parsed.mid))
                is ExternalLink.Search -> nav.push(Route.Search(parsed.query))
                is ExternalLink.ShortLink -> openBvid?.invoke(parsed.url) ?: openUrl?.invoke(parsed.url, null)
                is ExternalLink.WebPage -> openUrl?.invoke(parsed.url, null)
                ExternalLink.Home, null -> openUrl?.invoke(normalized, null)
            }
        }
    }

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

    val commentOid = article?.commentOid ?: 0L
    val commentType = article?.commentType?.takeIf { it > 0 } ?: 12
    val commentViewModel: CommentViewModel? = if (enterSettled && commentOid > 0L) {
        viewModel(key = "art-comment-$commentType-$commentOid-$commentRootId-$commentTargetId-$commentMatchMid-${commentMatchAuthor.hashCode()}-${commentMatchText.hashCode()}") {
            CommentViewModel(
                container.comments, commentOid, commentType, commentRootId, commentTargetId,
                upMid = article?.authorMid ?: 0L,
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
    val articleListState = rememberLazyListState()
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
        resetKey = commentOid,
    )
    val replyThread = remember(commentOid, commentType) { ReplyThreadController() }
    var composeTarget by remember { mutableStateOf<ArticleComposeTarget?>(null) }
    var viewer by remember { mutableStateOf<Pair<List<DynamicImage>, Int>?>(null) }

    val chunks = remember(article?.blocks) {
        article?.blocks?.let(::buildArticleChunks).orEmpty()
    }
    val articleImages = remember(article?.blocks) {
        article?.blocks?.filterIsInstance<ArticleBlock.Image>()
            ?.map { DynamicImage(it.url, it.width, it.height) }
            .orEmpty()
    }
    val articleItemCount = if (article == null) {
        0
    } else {
        (if (article.banner.isNotBlank()) 1 else 0) + 1 + chunks.size + 1
    }
    val commentHeaderIndex = if (isLandscape) 0 else articleItemCount

    LaunchedEffect(commentViewModel, replyThread) {
        if (commentViewModel != null) {
            replyThread.onSubReplyAdded = commentViewModel::onSubReplyAdded
            replyThread.onSubReplyDeleted = commentViewModel::onSubReplyDeleted
            replyThread.onRootDeleted = commentViewModel::removeCommentLocally
        }
    }

    var highlightedCommentId by remember(commentOid, commentType) { mutableLongStateOf(0L) }
    val highlightStrength = rememberCommentFocusHighlight(highlightedCommentId) { highlightedCommentId = 0L }

    BindScrollToTop(if (isLandscape) articleListState else listState)

    LaunchedEffect(commentState?.focusRootId, sortTransition.currentItems, enterSettled, commentsSettled, isLandscape, commentHeaderIndex) {
        val focusId = commentState?.focusRootId ?: 0L
        if (enterSettled && commentsSettled && focusId > 0L && sortTransition.currentItems.isNotEmpty()) {
            val idx = sortTransition.currentItems.indexOfFirst { it.id == focusId }
            if (idx >= 0) {
                highlightedCommentId = focusId
                withFrameNanos { }
                listState.animateScrollToItem(commentHeaderIndex + 1 + idx)
                commentViewModel?.consumeFocusTarget()
            }
        }
    }

    LaunchedEffect(commentState?.pendingReplyDialog) {
        val pending = commentState?.pendingReplyDialog ?: return@LaunchedEffect
        replyThread.open(pending.root, pending.targetReplyId, pending.targetReply)
        commentViewModel?.consumeReplyDialog()
    }

    LaunchedEffect(listState, commentViewModel, commentHeaderIndex) {
        val vm = commentViewModel ?: return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val total = listState.layoutInfo.totalItemsCount
                val minCount = commentHeaderIndex + 1
                if (lastVisible != null && total > minCount && lastVisible >= total - 3) {
                    vm.loadMore()
                }
            }
    }

    val pageColor = pageContainerColor()
    val cardColor = CardDefaults.defaultColors().color
    val backdrop = rememberLayerBackdrop()
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight)
    val topBarBounds = remember { TopBarBounds() }
    val scrollBehavior = PinnedScrollBehavior()
    val density = LocalDensity.current
    val thresholdPx = with(density) { AppBarBlurOverlayDefaults.ScrollAlphaThresholdDp.dp.toPx() }
    LaunchedEffect(listState, articleListState, isLandscape, scrollBehavior, thresholdPx) {
        snapshotFlow {
            val commentPx = listState.topBarScrollPx()
            val artPx = if (isLandscape) articleListState.topBarScrollPx() else 0f
            -maxOf(commentPx, artPx).coerceAtMost(thresholdPx)
        }.collect { target ->
            scrollBehavior.state.contentOffset = target
        }
    }

    val imageOriginScope = rememberImageOriginScope(listState, topBarBounds)
    val articleImageOriginScope = rememberImageOriginScope(articleListState, topBarBounds)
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
                if (isLandscape && article != null) {
                    Row(Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalImageOriginScope provides articleImageOriginScope) {
                            LazyColumn(
                                state = articleListState,
                                userScrollEnabled = scrollEnabled,
                                modifier = Modifier
                                    .weight(0.54f)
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
                                articleCardItems(
                                    article = article,
                                    chunks = chunks,
                                    articleImages = articleImages,
                                    cardColor = cardColor,
                                    onOpenUser = { mid -> nav.push(Route.Space(mid)) },
                                    onOpenImage = { images, index -> viewer = images to index },
                                    onOpenLink = onOpenLink,
                                )
                            }
                        }
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = scrollEnabled,
                            modifier = Modifier
                                .weight(0.46f)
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
                            inlineCommentSectionItems(
                                commentCountHint = article.stats?.reply ?: 0L,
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
                                onReply = { composeTarget = ArticleComposeTarget.Reply(it) },
                                onOpenImage = { imgs, idx -> viewer = imgs to idx },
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
                            state.isLoading -> item(key = "loading") { LoadingState() }
                            state.error != null -> item(key = "error") {
                                ErrorState(state.error.orEmpty(), onRetry = { reload() })
                            }
                            article == null -> item(key = "empty") {
                                ErrorState("内容为空", onRetry = { reload() })
                            }
                            else -> {
                                articleCardItems(
                                    article = article,
                                    chunks = chunks,
                                    articleImages = articleImages,
                                    cardColor = cardColor,
                                    onOpenUser = { mid -> nav.push(Route.Space(mid)) },
                                    onOpenImage = { images, index -> viewer = images to index },
                                    onOpenLink = onOpenLink,
                                )
                                inlineCommentSectionItems(
                                    commentCountHint = article.stats?.reply ?: 0L,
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
                                    onReply = { composeTarget = ArticleComposeTarget.Reply(it) },
                                    onOpenImage = { imgs, idx -> viewer = imgs to idx },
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
                    ownerKey = "article",
                    topButtons = listOf(backRailButton(onClick = nav::pop)),
                )
                SmallTopAppBar(
                    title = initialTitle.ifBlank { "专栏详情" },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .reportTopBarBottom(topBarBounds),
                    color = pageColor,
                    showDivider = false,
                    gradientGlass = BlurEffectsEnabled,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = { if (!railActive) BackIconButton(onClick = nav::pop) },
                    actions = {
                        if (!isLandscape && article != null && commentOid > 0L) {
                            val totalComments = maxOf((commentState?.total ?: 0).toLong(), article.stats?.reply ?: 0L)
                            val label = if (totalComments > 0L) "评论 ${Formatters.formatStat(totalComments)}" else "评论"
                            TextButton(
                                text = label,
                                onClick = {
                                    scope.launch {
                                        listState.animateScrollToItem(commentHeaderIndex)
                                    }
                                },
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }
                    },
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
                        composeTarget = ArticleComposeTarget.Main
                    }
                },
            )
        }
    }

    if (enterSettled && commentViewModel != null) {
        when (val target = composeTarget) {
            ArticleComposeTarget.Main -> CommentComposerSheet(
                container = container,
                hint = "发一条友善的评论",
                onSubmit = { text, pictures, atMids ->
                    composeTarget = null
                    commentViewModel.postComment(text, pictures, atMids)
                },
                onDismiss = { composeTarget = null },
            )

            is ArticleComposeTarget.Reply -> CommentComposerSheet(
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
            upMid = article?.authorMid ?: 0L,
            latestItems = commentState?.items.orEmpty(),
            topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            onOpenUser = { mid -> nav.push(Route.Space(mid)) },
            modifier = Modifier.fillMaxSize(),
        )
    }

    viewer?.let { (images, index) ->
        DynamicImageViewer(images = images, initialIndex = index, onDismiss = { viewer = null })
    }
}

private fun LazyListScope.articleCardItems(
    article: ArticleDetail,
    chunks: List<ArticleRenderChunk>,
    articleImages: List<DynamicImage>,
    cardColor: Color,
    onOpenUser: (Long) -> Unit,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val cardRadius = CardDefaults.CornerRadius
    val topCardShape = RoundedCornerShape(topStart = cardRadius, topEnd = cardRadius)
    val bottomCardShape = RoundedCornerShape(bottomStart = cardRadius, bottomEnd = cardRadius)
    val hasBanner = article.banner.isNotBlank()

    if (hasBanner) {
        item(key = "article-banner", contentType = "article-banner") {
            CompositionLocalProvider(LocalImageOriginRowKey provides "article-banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(topCardShape)
                        .background(cardColor)
                        .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
                ) {
                    BannerImage(
                        url = article.banner,
                        title = article.title,
                        onClick = { onOpenImage(listOf(DynamicImage(article.banner, 0, 0)), 0) },
                    )
                }
            }
        }
    }

    item(key = "article-header", contentType = "article-header") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(if (hasBanner) RectangleShape else topCardShape)
                .background(cardColor)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (hasBanner) 8.dp else 16.dp,
                    bottom = 12.dp,
                ),
        ) {
            ArticleHeader(article = article, onOpenUser = onOpenUser)
        }
    }

    chunks.forEachIndexed { index, chunk ->
        when (chunk) {
            is ArticleRenderChunk.TextGroup -> item(
                key = "article-text-$index",
                contentType = "article-text",
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cardColor)
                        .padding(horizontal = 16.dp, vertical = 5.dp),
                ) {
                    SelectionContainer {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            chunk.blocks.forEach { block ->
                                ArticleProseBlockView(block = block, onOpenLink = onOpenLink)
                            }
                        }
                    }
                }
            }

            is ArticleRenderChunk.Image -> item(
                key = "article-img-$index",
                contentType = "article-img",
            ) {
                CompositionLocalProvider(LocalImageOriginRowKey provides "article-img-$index") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(cardColor)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                    ) {
                        ArticleImageBlock(
                            block = chunk.block,
                            group = articleImages,
                            index = chunk.imageIndex,
                            onOpenImage = onOpenImage,
                        )
                    }
                }
            }

            is ArticleRenderChunk.LinkCard -> item(
                key = "article-link-$index",
                contentType = "article-link",
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cardColor)
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    LinkCardView(block = chunk.block, onOpenLink = onOpenLink)
                }
            }
        }
    }

    item(key = "article-footer", contentType = "article-footer") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(bottomCardShape)
                .background(cardColor)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        ) {
            ArticleFooter(article = article)
        }
    }
}

@Composable
private fun BannerImage(
    url: String,
    title: String,
    onClick: () -> Unit = {},
) {
    val density = LocalDensity.current
    val screenWidthDp = LocalScreenConfig.current.screenWidthDp
    val widthPx = remember(density, screenWidthDp) {
        with(density) { (screenWidthDp.dp - 52.dp).coerceAtLeast(160.dp).roundToPx() }
    }
    val model = Formatters.widthImageUrl(url, widthPx)
    val keyUrl = Formatters.normalizeImageUrl(url)
    AsyncImage(
        model = model,
        contentDescription = title,
        modifier = Modifier
            .fillMaxWidth()
            .imageOrigin(url = keyUrl, cornerRadius = 12.dp, model = model)
            .clip(SquircleShape(12.dp))
            .clickable(onClick = onClick),
        contentScale = ContentScale.FillWidth,
    )
}

@Composable
private fun ArticleHeader(article: ArticleDetail, onOpenUser: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (article.title.isNotBlank()) {
            SelectionContainer {
                Text(
                    text = article.title,
                    fontSize = 21.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = COUITheme.colorScheme.onSurface,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SquircleShape(10.dp))
                .clickable(enabled = article.authorMid > 0L) { onOpenUser(article.authorMid) }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(
                url = if (article.authorFace.isBlank()) null else article.authorFace,
                size = 38.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = article.authorName.ifBlank { "未知作者" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = COUITheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val date = Formatters.formatTimeAgo(article.publishTimeSec)
                val viewText = article.stats?.view?.takeIf { it > 0L }?.let { "${Formatters.formatStat(it)} 阅读" }
                val meta = listOfNotNull(date.takeIf { it.isNotBlank() }, viewText).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        fontSize = 12.sp,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }
        }
        if (article.summary.isNotBlank() && article.summary != article.title && !article.summaryRepeatsBody()) {
            SelectionContainer {
                Text(
                    text = article.summary,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                )
            }
        }
        HorizontalDivider(color = COUITheme.colorScheme.dividerLine)
    }
}

@Composable
private fun ArticleProseBlockView(
    block: ArticleBlock,
    onOpenLink: (String) -> Unit,
) {
    val linkColor = hyperlinkColor()
    val textColor = COUITheme.colorScheme.onSurface
    val secondaryColor = COUITheme.colorScheme.onSurfaceSecondary

    when (block) {
        is ArticleBlock.Heading -> {
            val rich = rememberArticleRichText(
                spans = block.spans,
                baseFontSize = 18,
                defaultColor = textColor,
                linkColor = linkColor,
                onOpenLink = onOpenLink,
            )
            Text(
                text = rich.text,
                inlineContent = rich.inlineContent,
                fontSize = 18.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        is ArticleBlock.Paragraph -> {
            val rich = rememberArticleRichText(
                spans = block.spans,
                baseFontSize = 16,
                defaultColor = textColor,
                linkColor = linkColor,
                onOpenLink = onOpenLink,
            )
            Text(
                text = rich.text,
                inlineContent = rich.inlineContent,
                fontSize = 16.sp,
                lineHeight = 28.sp,
                color = textColor,
            )
        }

        is ArticleBlock.Quote -> {
            val rich = rememberArticleRichText(
                spans = block.spans,
                baseFontSize = 15,
                defaultColor = secondaryColor,
                linkColor = linkColor,
                onOpenLink = onOpenLink,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(SquircleShape(10.dp))
                    .background(COUITheme.colorScheme.surfaceContainerHigh),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(COUITheme.colorScheme.primary.copy(alpha = 0.65f)),
                )
                Text(
                    text = rich.text,
                    inlineContent = rich.inlineContent,
                    fontSize = 15.sp,
                    lineHeight = 24.sp,
                    color = secondaryColor,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        is ArticleBlock.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            block.items.forEachIndexed { index, spans ->
                val rich = rememberArticleRichText(
                    spans = spans,
                    baseFontSize = 16,
                    defaultColor = textColor,
                    linkColor = linkColor,
                    onOpenLink = onOpenLink,
                )
                Row {
                    Text(
                        text = if (block.ordered) "${index + 1}." else "•",
                        fontSize = 16.sp,
                        lineHeight = 27.sp,
                        color = secondaryColor,
                        modifier = Modifier.width(24.dp),
                    )
                    Text(
                        text = rich.text,
                        inlineContent = rich.inlineContent,
                        fontSize = 16.sp,
                        lineHeight = 27.sp,
                        color = textColor,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        is ArticleBlock.Code -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SquircleShape(10.dp))
                .background(COUITheme.colorScheme.surfaceContainerHigh)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (block.language.isNotBlank()) {
                Text(
                    text = block.language,
                    fontSize = 11.sp,
                    color = secondaryColor,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                Text(
                    text = block.content,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    fontFamily = FontFamily.Monospace,
                    color = textColor,
                )
            }
        }

        ArticleBlock.Divider -> HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            color = COUITheme.colorScheme.dividerLine,
        )

        is ArticleBlock.Image, is ArticleBlock.LinkCard -> Unit
    }
}

@Composable
private fun ArticleImageBlock(
    block: ArticleBlock.Image,
    group: List<DynamicImage>,
    index: Int,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
) {
    val density = LocalDensity.current
    val screenWidthDp = LocalScreenConfig.current.screenWidthDp
    val widthPx = remember(density, screenWidthDp) {
        with(density) { (screenWidthDp.dp - 56.dp).coerceAtLeast(160.dp).roundToPx() }
    }
    val url = remember(block.url, widthPx) { Formatters.widthImageUrl(block.url, widthPx) }
    val keyUrl = remember(block.url) { Formatters.normalizeImageUrl(block.url) }
    val ratio = articleImageAspectRatio(block.width, block.height)
    val trueAspect = if (block.width > 0 && block.height > 0) block.width.toFloat() / block.height.toFloat() else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imageOrigin(url = keyUrl, cornerRadius = 10.dp, aspect = trueAspect, model = url)
            .clip(SquircleShape(10.dp))
            .clickable { onOpenImage(group, index.coerceAtLeast(0)) },
    ) {
        AsyncImage(
            model = url,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (ratio != null) Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = false) else Modifier)
                .clip(SquircleShape(10.dp)),
            contentScale = ContentScale.FillWidth,
        )
    }
}

@Composable
private fun LinkCardView(
    block: ArticleBlock.LinkCard,
    onOpenLink: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SquircleShape(10.dp))
            .background(COUITheme.colorScheme.surfaceContainerHigh)
            .clickable {
                if (block.card.url.isNotBlank()) onOpenLink(block.card.url)
            }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (block.card.cover.isNotBlank()) {
            AsyncImage(
                model = Formatters.sizedImageUrl(block.card.cover, 160, 100),
                contentDescription = null,
                modifier = Modifier
                    .width(80.dp)
                    .height(56.dp)
                    .clip(SquircleShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = block.card.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = COUITheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (block.card.description.isNotBlank()) {
                Text(
                    text = block.card.description,
                    fontSize = 12.sp,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ArticleFooter(article: ArticleDetail) {
    val stats = article.stats
    val parts = buildList {
        stats?.view?.takeIf { it > 0 }?.let { add("${Formatters.formatStat(it)} 阅读") }
        stats?.like?.takeIf { it > 0 }?.let { add("${Formatters.formatStat(it)} 点赞") }
        stats?.reply?.takeIf { it > 0 }?.let { add("${Formatters.formatStat(it)} 评论") }
        stats?.share?.takeIf { it > 0 }?.let { add("${Formatters.formatStat(it)} 分享") }
    }
    if (parts.isEmpty()) return
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalDivider(color = COUITheme.colorScheme.dividerLine)
        Text(
            text = parts.joinToString(" · "),
            fontSize = 12.sp,
            color = COUITheme.colorScheme.onSurfaceSecondary,
        )
    }
}
