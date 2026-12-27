package erl.bilico.feature.comment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.Comment
import erl.bilico.data.model.CommentSort
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.ui.LocalImageOriginRowKey
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme

/** 正文/动态详情页下方直接衔接的评论区条目（与原内容共用同一个 LazyColumn）。 */
private val InlineCommentSkeletonSpecs = CommentTabSkeletonSpecs.take(4)

internal fun LazyListScope.inlineCommentSectionItems(
    commentCountHint: Long,
    hasCommentArea: Boolean,
    commentViewModel: CommentViewModel?,
    commentState: CommentUiState?,
    revealState: InlineCommentRevealState,
    renderedComments: List<Comment>,
    commentAlpha: () -> Float,
    container: AppContainer,
    nav: NavState,
    replyThread: ReplyThreadController,
    currentMid: Long,
    onReply: (Comment) -> Unit,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    headerTopPadding: Boolean,
    highlightedCommentId: Long = 0L,
    highlightStrength: Float = 0f,
) {
    if (!hasCommentArea) return
    item(key = "comment-header") {
        val totalComments = maxOf((commentState?.total ?: 0).toLong(), commentCountHint)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = if (headerTopPadding) 14.dp else 4.dp,
                    bottom = 2.dp,
                    start = 4.dp,
                    end = 4.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "评论 ${Formatters.formatStat(totalComments)}",
                style = COUITheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            CommentSortTabRow(
                sort = commentState?.sort ?: CommentSort.Hot,
                onSelectSort = { commentViewModel?.selectSort(it) },
            )
        }
    }

    val shimmerProgress = revealState.shimmerProgress
    val shimmerColors = revealState.shimmerColors
    when {
        revealState.showSkeleton -> if (shimmerProgress != null && shimmerColors != null) {
            items(
                count = InlineCommentSkeletonSpecs.size,
                key = { "comment-skeleton-$it" },
                contentType = { "comment-skeleton" },
            ) { index ->
                CommentSkeletonCard(
                    spec = InlineCommentSkeletonSpecs[index],
                    shimmerProgress = shimmerProgress,
                    shimmerColors = shimmerColors,
                )
            }
        }

        renderedComments.isEmpty() -> item(key = "comment-empty") {
            Box(Modifier.fillMaxWidth()) {
                if (revealState.crossfading && shimmerProgress != null && shimmerColors != null) {
                    CommentSkeletonFadeOutStack(
                        specs = InlineCommentSkeletonSpecs,
                        shimmerProgress = shimmerProgress,
                        shimmerColors = shimmerColors,
                        alphaProvider = { 1f - revealState.revealAlpha.value },
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = revealState.revealAlpha.value.coerceIn(0f, 1f) },
                ) {
                    if (commentState?.error != null) {
                        ErrorState(
                            commentState.error.orEmpty(),
                            onRetry = { commentViewModel?.refresh() },
                        )
                    } else {
                        EmptyState("还没有评论")
                    }
                }
            }
        }

        else -> {
            itemsIndexed(
                items = renderedComments,
                key = { _, comment -> comment.id },
                contentType = { _, _ -> "inline-comment" },
            ) { index, comment ->
                CompositionLocalProvider(LocalImageOriginRowKey provides comment.id) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .graphicsLayer { alpha = commentAlpha() },
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        colors = commentFocusCardColors(
                            highlighted = comment.id == highlightedCommentId,
                            highlightStrength = highlightStrength,
                        ),
                        onClick = { replyThread.open(comment) },
                    ) {
                        CommentRevealCrossfadeContainer(
                            crossfading = revealState.crossfading,
                            revealAlpha = { revealState.revealAlpha.value },
                            skeletonSpec = InlineCommentSkeletonSpecs.getOrNull(index),
                            shimmerProgress = shimmerProgress,
                            shimmerColors = shimmerColors,
                        ) {
                            BiliCommentItem(
                                comment = comment,
                                onLike = {
                                    if (!container.session.isLoggedIn()) {
                                        commentViewModel?.showMessage("请先登录")
                                    } else {
                                        commentViewModel?.toggleLike(comment)
                                    }
                                },
                                onDislike = {
                                    if (!container.session.isLoggedIn()) {
                                        commentViewModel?.showMessage("请先登录")
                                    } else {
                                        commentViewModel?.toggleDislike(comment)
                                    }
                                },
                                onReply = {
                                    if (!container.session.isLoggedIn()) {
                                        commentViewModel?.showMessage("请先登录")
                                    } else {
                                        onReply(comment)
                                    }
                                },
                                onOpenReplies = { replyThread.open(it) },
                                onOpenSubReply = { root, sub -> replyThread.open(root, sub.id, sub) },
                                onOpenUser = { mid -> nav.push(Route.Space(mid)) },
                                onOpenImage = onOpenImage,
                                currentMid = currentMid,
                                onDelete = { commentViewModel?.deleteComment(comment) },
                                onClick = { replyThread.open(comment) },
                            )
                        }
                    }
                }
            }
            if (revealState.crossfading &&
                shimmerProgress != null &&
                shimmerColors != null &&
                renderedComments.size < InlineCommentSkeletonSpecs.size
            ) {
                item(key = "comment-skeleton-tail-fade") {
                    CommentSkeletonFadeOutStack(
                        specs = InlineCommentSkeletonSpecs.drop(renderedComments.size),
                        shimmerProgress = shimmerProgress,
                        shimmerColors = shimmerColors,
                        alphaProvider = { 1f - revealState.revealAlpha.value },
                    )
                }
            }
            when {
                commentState?.isLoadingMore == true -> item(key = "comment-more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            size = 18.dp,
                        )
                    }
                }

                commentState?.isEnd == true -> item(key = "comment-end") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .graphicsLayer { alpha = commentAlpha() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "没有更多评论了",
                            style = COUITheme.textStyles.footnote2,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
            }
        }
    }
}
