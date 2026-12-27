package erl.bilico.feature.dynamic

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import erl.bilico.data.model.Comment
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.model.DynamicItemUi
import erl.bilico.data.model.DynamicVideoCard
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.CommentUiState
import erl.bilico.feature.comment.CommentViewModel
import erl.bilico.feature.comment.InlineCommentRevealState
import erl.bilico.feature.comment.ReplyThreadController
import erl.bilico.feature.comment.inlineCommentSectionItems
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.showToast
import erl.bilico.ui.LocalImageOriginRowKey
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.RowScrollState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun DynamicDetailPostCard(
    item: DynamicItemUi,
    cleanId: String,
    currentMid: Long,
    container: AppContainer,
    nav: NavState,
    context: PlatformContext,
    scope: CoroutineScope,
    rowScrollState: RowScrollState,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    onWatchLater: (DynamicVideoCard) -> Unit,
    onUpdateItem: (DynamicItemUi) -> Unit,
) {
    CompositionLocalProvider(LocalImageOriginRowKey provides "dynamic-card") {
        DynamicCard(
            item = item,
            isDetail = true,
            onOpenUser = { mid -> nav.push(Route.Space(mid)) },
            onOpenVideo = { bvid, origin -> nav.push(Route.Video(bvid), origin) },
            onOpenImage = onOpenImage,
            onOpenDynamic = { target, origin ->
                val artId = target.article?.articleId ?: 0L
                val targetDynId = target.dynamicId.ifBlank { target.article?.dynamicId.orEmpty() }
                val video = target.video
                when {
                    artId > 0L -> nav.push(Route.Article(artId, target.title.ifBlank { target.authorName }))
                    targetDynId.isNotBlank() && targetDynId != cleanId ->
                        nav.push(Route.Opus(targetDynId, target.title.ifBlank { target.authorName }), origin)
                    video != null -> nav.push(Route.Video(video.bvid, initialAspect = video.aspect), origin)
                }
            },
            onWatchLater = onWatchLater,
            onOpenLive = { roomId -> nav.push(Route.LiveRoom(roomId)) },
            currentMid = currentMid,
            onDelete = { target ->
                scope.launch {
                    container.dynamic.deleteDynamic(target.dynamicId)
                        .onSuccess {
                            showToast(context, "已删除动态")
                            nav.pop()
                        }
                        .onFailure { err ->
                            showToast(context, err.message ?: "删除动态失败")
                        }
                }
            },
            onLike = { target ->
                val next = !target.liked
                onUpdateItem(
                    target.copy(
                        liked = next,
                        likeCount = (target.likeCount + if (next) 1 else -1).coerceAtLeast(0),
                    ),
                )
                scope.launch {
                    container.dynamic.thumbDynamic(target.dynamicId, next)
                        .onFailure { err ->
                            onUpdateItem(target)
                            showToast(context, err.message ?: "点赞失败")
                        }
                }
            },
            rowScrollState = rowScrollState,
            rowKey = "dynamic-card",
        )
    }
}

internal fun LazyListScope.dynamicDetailCommentItems(
    currentItem: DynamicItemUi,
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
    inlineCommentSectionItems(
        commentCountHint = currentItem.commentCount.toLong(),
        hasCommentArea = hasCommentArea,
        commentViewModel = commentViewModel,
        commentState = commentState,
        revealState = revealState,
        renderedComments = renderedComments,
        commentAlpha = commentAlpha,
        container = container,
        nav = nav,
        replyThread = replyThread,
        currentMid = currentMid,
        onReply = onReply,
        onOpenImage = onOpenImage,
        headerTopPadding = headerTopPadding,
        highlightedCommentId = highlightedCommentId,
        highlightStrength = highlightStrength,
    )
}
