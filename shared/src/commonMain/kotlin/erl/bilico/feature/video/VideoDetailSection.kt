package erl.bilico.feature.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.VideoChapter
import erl.bilico.data.model.VideoEpisode
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.CommentSkeletonList
import erl.bilico.feature.comment.CommentTab
import erl.bilico.feature.comment.ReplyDetailOverlay
import erl.bilico.feature.comment.ReplyThreadController
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.ExpandOrigin
import erl.bilico.ui.LocalTopBarBounds
import erl.bilico.ui.LocalVerticalRailActive
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.Route
import erl.bilico.ui.TopBarBounds
import erl.bilico.ui.components.CircularFloatingActionButton
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.LocalCommentSeek
import erl.bilico.ui.components.compactNavBarBottomPadding
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.reportTopBarBottom
import io.github.suqi8.coui.kmp.basic.BottomFloatingAccessoryNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.BottomFloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Playlist
import io.github.suqi8.coui.kmp.icon.extended.Send
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch

internal enum class VideoDetailLayoutMode {
    PORTRAIT_TABS,
    SPLIT_COMMENT_ONLY,
    SPLIT_SUMMARY_TABS,
}

@Composable
internal fun VideoDetailSection(
    container: AppContainer,
    nav: NavState,
    state: VideoUiState,
    detailPager: PagerState,
    infoListState: LazyListState,
    commentListState: LazyListState,
    replyThread: ReplyThreadController,
    replyListState: LazyListState,
    danmakuEnabled: Boolean,
    danmakuComposing: Boolean,
    danmakuDraft: String,
    onOpenDanmakuSettings: (() -> Unit)? = null,
    onDanmakuDraftChange: (String) -> Unit,
    onDanmakuComposingChange: (Boolean) -> Unit,
    onSendDanmaku: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onRetry: () -> Unit,
    onSelectPart: (Int) -> Unit,
    onSelectEpisode: (VideoEpisode) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenCoin: () -> Unit,
    onOpenFavorite: () -> Unit,
    onShare: () -> Unit,
    onDownload: (() -> Unit)? = null,
    downloaded: Boolean = false,
    onSeekCommentMs: (Long) -> Unit,
    onLike: () -> Unit,
    onTriple: (() -> Unit)? = null,
    onDislike: () -> Unit,
    showDislike: Boolean = true,
    onWatchLater: () -> Unit,
    onFollow: () -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenVideo: (String, String, ExpandOrigin?) -> Unit,
    chapters: List<VideoChapter> = emptyList(),
    positionMsProvider: () -> Long = { 0L },
    onSelectChapter: (VideoChapter) -> Unit = {},
    onOpenChapters: () -> Unit = {},
    barBackdrops: VideoBarBackdrops? = null,
    blurActive: Boolean = true,
    preloadAdjacent: Boolean = true,
    backEnabled: Boolean = true,
    commentRootId: Long = 0L,
    commentTargetId: Long = 0L,
    commentMatchAuthor: String = "",
    commentMatchText: String = "",
    commentMatchMid: Long = 0L,
    sponsorLabel: String? = null,
    promotedBadge: Boolean = false,
    layoutMode: VideoDetailLayoutMode = VideoDetailLayoutMode.PORTRAIT_TABS,
    landscapeTabsPager: PagerState = rememberPagerState(pageCount = { 2 }),
    recommendListState: LazyListState = rememberLazyListState(),
    commentComposeTrigger: Int = 0,
    bvid: String = state.detail?.bvid.orEmpty(),
) {
    val navBarBottom = rememberStableNavBarBottomDp()
    val fallbackBackdrop = rememberLayerBackdrop()
    val detailLayerBackdrop = barBackdrops?.detail ?: fallbackBackdrop
    val barMaterialBackdrop = barBackdrops?.barMaterial
    val screenConfig = LocalScreenConfig.current
    val outerDuoRail = LocalVerticalRailActive.current
    val pageBg = pageContainerColor()
    val statusBarDp = with(LocalDensity.current) { rememberStableStatusBarHeightPx().toDp() }
    val splitLandscape = LocalStageSplitLandscape.current
    val firstRowHeight = if (splitLandscape) statusBarDp else statusBarDp + CollapsedBarHeight
    val contentTop = firstRowHeight + DETAIL_BAR_HEIGHT + DETAIL_CONTENT_GAP
    val scrolled = when (layoutMode) {
        VideoDetailLayoutMode.PORTRAIT_TABS ->
            rememberBarScrolled(detailPager.currentPage, infoListState, commentListState)
        VideoDetailLayoutMode.SPLIT_COMMENT_ONLY ->
            rememberBarScrolled(1, commentListState, commentListState)
        VideoDetailLayoutMode.SPLIT_SUMMARY_TABS ->
            rememberBarScrolled(landscapeTabsPager.currentPage, recommendListState, commentListState)
    }
    val barBlurActive = blurActive && replyThread.root == null && scrolled
    LaunchedEffect(barBackdrops, barBlurActive) {
        barBackdrops?.detailScrolled = barBlurActive
    }
    val detailBarBounds = remember { TopBarBounds() }
    val detailBottomShiftPx = LocalDetailBottomShiftPx.current
    val detailTopRowVisible = LocalDetailTopRowVisible.current
    var localCommentComposeTrigger by remember(state.detail?.aid) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val commentCount = state.detail?.reply ?: 0L
    val commentTabLabel = remember(commentCount) {
        if (commentCount > 0L) "评论 ${Formatters.formatStat(commentCount)}" else "评论"
    }
    val hasSelections = remember(state.detail) {
        val d = state.detail
        d != null && (d.pages.size > 1 || (d.collection?.episodes?.size ?: 0) > 1)
    }
    val recommendTabLabel = if (hasSelections) "选集" else "推荐"
    val barTabLabels = remember(layoutMode, commentTabLabel, recommendTabLabel) {
        when (layoutMode) {
            VideoDetailLayoutMode.PORTRAIT_TABS -> null
            VideoDetailLayoutMode.SPLIT_COMMENT_ONLY -> listOf(commentTabLabel)
            VideoDetailLayoutMode.SPLIT_SUMMARY_TABS -> listOf(recommendTabLabel, commentTabLabel)
        }
    }
    val selectedBarTab = when (layoutMode) {
        VideoDetailLayoutMode.PORTRAIT_TABS -> detailPager.currentPage
        VideoDetailLayoutMode.SPLIT_COMMENT_ONLY -> 0
        VideoDetailLayoutMode.SPLIT_SUMMARY_TABS -> landscapeTabsPager.currentPage
    }

    CompositionLocalProvider(LocalTopBarBounds provides detailBarBounds) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg),
        ) {
            val renderCommentPage: @Composable () -> Unit = {
                val aid = state.detail?.aid ?: 0L
                when {
                    aid > 0L -> CompositionLocalProvider(
                        LocalCommentSeek provides onSeekCommentMs,
                    ) {
                        CommentTab(
                            container = container,
                            oid = aid,
                            onOpenUser = onOpenUser,
                            upMid = state.detail?.upMid ?: 0L,
                            listState = commentListState,
                            topInset = contentTop,
                            topGap = 0.dp,
                            bottomInset = navBarBottom,
                            targetRootId = commentRootId,
                            targetReplyId = commentTargetId,
                            targetMatchAuthor = commentMatchAuthor,
                            targetMatchText = commentMatchText,
                            targetMatchMid = commentMatchMid,
                            replyThreadController = replyThread,
                            showFab = false,
                            composeTrigger = localCommentComposeTrigger + commentComposeTrigger,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    state.isLoading || (state.detail == null && state.error == null) -> CommentSkeletonList(
                        topInset = contentTop,
                        topGap = 0.dp,
                        bottomInset = navBarBottom,
                        modifier = Modifier.fillMaxSize(),
                    )

                    state.detail == null -> ErrorState(
                        message = state.error ?: "视频加载失败",
                        modifier = Modifier.fillMaxSize().padding(top = contentTop, bottom = navBarBottom),
                        onRetry = onRetry,
                    )

                    else -> EmptyState(
                        text = "还没有评论",
                        modifier = Modifier.fillMaxSize().padding(top = contentTop, bottom = navBarBottom),
                    )
                }
            }

            AnimatedContent(
                targetState = layoutMode,
                transitionSpec = {
                    fadeIn(tween(180, easing = ColorOSMoveEase)) togetherWith
                        fadeOut(tween(120)) using SizeTransform(clip = false)
                },
                label = "video_detail_layout_mode",
            ) { activeMode ->
                when (activeMode) {
                    VideoDetailLayoutMode.PORTRAIT_TABS -> {
                        HorizontalPager(
                            state = detailPager,
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent { if (!replyThread.coverOpaque) drawContent() }
                                .layerBackdropIf(BlurEffectsEnabled && barBlurActive, detailLayerBackdrop)
                                .background(pageBg),
                            beyondViewportPageCount = if (preloadAdjacent) 1 else 0,
                            key = { DETAIL_PAGES[it] },
                        ) { page ->
                            erl.bilico.ui.components.PagerPageVisibilityScope(detailPager, page) {
                                when (page) {
                                    0 -> CompositionLocalProvider(
                                        LocalCommentSeek provides onSeekCommentMs,
                                    ) {
                                        VideoInfoTab(
                                            detail = state.detail,
                                            isLoading = state.isLoading,
                                            error = state.error,
                                            selectedCid = state.selectedCid,
                                            onRetry = onRetry,
                                            onSelectPart = onSelectPart,
                                            onSelectEpisode = onSelectEpisode,
                                            onOpenUser = onOpenUser,
                                            onOpenVideo = onOpenVideo,
                                            related = state.related,
                                            container = container,
                                            liked = state.liked,
                                            disliked = state.disliked,
                                            coined = state.coined,
                                            favorited = state.favorited,
                                            following = state.following,
                                            upFollowers = state.upFollowers,
                                            upOfficialType = state.upOfficialType,
                                            upOfficialDesc = state.upOfficialDesc,
                                            onLike = onLike,
                                            onTriple = onTriple,
                                            onDislike = onDislike,
                                            showDislike = showDislike,
                                            onCoin = onOpenCoin,
                                            onFavorite = onOpenFavorite,
                                            onWatchLater = onWatchLater,
                                            onFollow = onFollow,
                                            onShare = onShare,
                                            onDownload = onDownload,
                                            downloaded = downloaded,
                                            listState = infoListState,
                                            topInset = contentTop,
                                            bottomInset = navBarBottom,
                                            chapters = chapters,
                                            positionMsProvider = positionMsProvider,
                                            onSelectChapter = onSelectChapter,
                                            onOpenChapters = onOpenChapters,
                                            onTagClick = { tag ->
                                                val keyword = tag.trim()
                                                if (keyword.isNotEmpty()) nav.push(Route.Search(keyword))
                                            },
                                            sponsorLabel = sponsorLabel,
                                            promotedBadge = promotedBadge,
                                            bvid = bvid,
                                            isRelatedLoading = state.isRelatedLoading,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }

                                    else -> renderCommentPage()
                                }
                            }
                        }
                    }

                    VideoDetailLayoutMode.SPLIT_COMMENT_ONLY -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent { if (!replyThread.coverOpaque) drawContent() }
                                .layerBackdropIf(BlurEffectsEnabled && barBlurActive, detailLayerBackdrop)
                                .background(pageBg),
                        ) {
                            renderCommentPage()
                        }
                    }

                    VideoDetailLayoutMode.SPLIT_SUMMARY_TABS -> {
                        HorizontalPager(
                            state = landscapeTabsPager,
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent { if (!replyThread.coverOpaque) drawContent() }
                                .layerBackdropIf(BlurEffectsEnabled && barBlurActive, detailLayerBackdrop)
                                .background(pageBg),
                            beyondViewportPageCount = if (preloadAdjacent) 1 else 0,
                            key = { it },
                        ) { page ->
                            erl.bilico.ui.components.PagerPageVisibilityScope(landscapeTabsPager, page) {
                                when (page) {
                                    0 -> VideoRecommendTab(
                                        detail = state.detail,
                                        isLoading = state.isLoading,
                                        error = state.error,
                                        selectedCid = state.selectedCid,
                                        onRetry = onRetry,
                                        onSelectPart = onSelectPart,
                                        onSelectEpisode = onSelectEpisode,
                                        onOpenVideo = onOpenVideo,
                                        related = state.related,
                                        container = container,
                                        listState = recommendListState,
                                        topInset = contentTop,
                                        bottomInset = navBarBottom,
                                        chapters = chapters,
                                        positionMsProvider = positionMsProvider,
                                        onSelectChapter = onSelectChapter,
                                        onOpenChapters = onOpenChapters,
                                        bvid = bvid,
                                        isRelatedLoading = state.isRelatedLoading,
                                        modifier = Modifier.fillMaxSize(),
                                    )

                                    else -> renderCommentPage()
                                }
                            }
                        }
                    }
                }
            }

            // 右下角悬浮按钮挂在 HorizontalPager 的 layerBackdrop 外层，不参与顶栏背景录制，避免滚动时闪烁。
            val showQueueFab = !outerDuoRail && (
                (layoutMode == VideoDetailLayoutMode.PORTRAIT_TABS && detailPager.currentPage == 0) ||
                    (layoutMode == VideoDetailLayoutMode.SPLIT_SUMMARY_TABS && landscapeTabsPager.currentPage == 0)
                ) && nav.playQueue.items.isNotEmpty()
            val showCommentFab = !outerDuoRail && (
                (layoutMode == VideoDetailLayoutMode.PORTRAIT_TABS && detailPager.currentPage == 1) ||
                    layoutMode == VideoDetailLayoutMode.SPLIT_COMMENT_ONLY ||
                    (layoutMode == VideoDetailLayoutMode.SPLIT_SUMMARY_TABS && landscapeTabsPager.currentPage == 1)
                ) && (state.detail?.aid ?: 0L) > 0L && replyThread.root == null
            if (showQueueFab || showCommentFab) {
                VideoCornerFab(
                    icon = if (showQueueFab) COUIIcons.Playlist else COUIIcons.Send,
                    contentDescription = if (showQueueFab) "播放队列" else "发送评论",
                    onClick = { if (showQueueFab) onOpenQueue() else localCommentComposeTrigger++ },
                    navBarBottom = navBarBottom,
                    bottomShiftPx = detailBottomShiftPx,
                )
            }

            DetailBarGlassSurface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .drawWithContent { if (!replyThread.coverOpaque) drawContent() }
                    .reportTopBarBottom(detailBarBounds),
                containerColor = pageBg,
                backdrop = if (BlurEffectsEnabled && barBlurActive) detailLayerBackdrop else null,
                materialBackdrop = null,
                extraHeight = 0.dp,
                topInset = firstRowHeight,
                showTopRow = detailTopRowVisible || splitLandscape,
                fullTopBlur = splitLandscape,
            ) {
                VideoDetailBar(
                    selected = selectedBarTab,
                    onSelect = { page ->
                        when (layoutMode) {
                            VideoDetailLayoutMode.PORTRAIT_TABS -> onSelectPage(page)
                            VideoDetailLayoutMode.SPLIT_COMMENT_ONLY ->
                                scope.launch { commentListState.animateScrollToItem(0) }
                            VideoDetailLayoutMode.SPLIT_SUMMARY_TABS ->
                                scope.launch { landscapeTabsPager.animateScrollToPage(page) }
                        }
                    },
                    commentCount = commentCount,
                    danmakuEnabled = danmakuEnabled,
                    onToggleDanmaku = { container.settings.setDanmakuEnabled(!danmakuEnabled) },
                    onOpenDanmakuSettings = onOpenDanmakuSettings,
                    composing = danmakuComposing,
                    draft = danmakuDraft,
                    onDraftChange = onDanmakuDraftChange,
                    onComposingChange = onDanmakuComposingChange,
                    onSend = onSendDanmaku,
                    backdrop = if (BlurEffectsEnabled && blurActive) {
                        barMaterialBackdrop ?: detailLayerBackdrop
                    } else {
                        null
                    },
                    tabLabels = barTabLabels,
                )
            }

            val aid = state.detail?.aid ?: 0L
            if (aid > 0L) {
                CompositionLocalProvider(
                    LocalCommentSeek provides onSeekCommentMs,
                ) {
                    ReplyDetailOverlay(
                        controller = replyThread,
                        container = container,
                        oid = aid,
                        upMid = state.detail?.upMid ?: 0L,
                        listState = replyListState,
                        topInset = firstRowHeight,
                        bottomInset = navBarBottom,
                        backEnabled = backEnabled,
                        onOpenUser = onOpenUser,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/** 详情区右下角悬浮操作按钮，统一适配底部导航栏留白与竖屏收起位移。 */
@Composable
internal fun VideoCornerFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    navBarBottom: Dp,
    bottomShiftPx: () -> Float = { 0f },
) {
    val fabBottomInset = minOf(navBarBottom, compactNavBarBottomPadding())
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = -bottomShiftPx() }
            .padding(bottom = fabBottomInset),
    ) {
        PinnedBarDensity {
            Box(Modifier.fillMaxSize()) {
                CircularFloatingActionButton(
                    onClick = onClick,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = BottomFloatingAccessoryNavigationBarDefaults.PaddingHorizontal,
                            bottom = (BottomFloatingNavigationBarDefaults.MinHeightWithoutPaddingVertical -
                                BottomFloatingAccessoryNavigationBarDefaults.AccessorySize) / 2,
                        )
                        .size(BottomFloatingAccessoryNavigationBarDefaults.AccessorySize)
                        .semantics { this.contentDescription = contentDescription },
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        modifier = Modifier.size(24.dp),
                        tint = COUITheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}
