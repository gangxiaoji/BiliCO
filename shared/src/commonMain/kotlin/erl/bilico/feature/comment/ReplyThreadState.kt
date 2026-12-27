package erl.bilico.feature.comment

import erl.bilico.platform.PickedPhotoData
import erl.bilico.platform.PlatformContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import erl.bilico.data.model.Comment
import erl.bilico.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 评论详情（楼中楼）排序：最旧、最热、最新。 */
internal enum class ReplySort {
    Old,
    Hot,
    New,
}

/** 控制评论详情内嵌页面的打开、关闭及与主评论区的数据同步。 */
class ReplyThreadController {
    var root by mutableStateOf<Comment?>(null)
        private set
    var targetReplyId by mutableLongStateOf(0L)
        private set
    var targetReply by mutableStateOf<Comment?>(null)
        private set
    internal var coverOpaque by mutableStateOf(false)
    internal var itemsSnapshot by mutableStateOf<List<Comment>>(emptyList())
    var onSubReplyAdded: ((Long, Comment) -> Unit)? = null
    var onSubReplyDeleted: ((Long, Long) -> Unit)? = null
    var onRootDeleted: ((Long) -> Unit)? = null

    fun open(comment: Comment, targetId: Long = 0L, targetReply: Comment? = null) {
        coverOpaque = false
        root = comment
        targetReplyId = targetId
        this.targetReply = targetReply
    }

    fun close() {
        coverOpaque = false
        root = null
        targetReplyId = 0L
        targetReply = null
    }
}

@Stable
internal class ReplyDetailState(
    private val container: AppContainer,
    private val oid: Long,
    private val type: Int,
    private val upMid: Long,
    initialRoot: Comment,
    private val initialTargetReplyId: Long = 0L,
    private val initialTargetReply: Comment? = null,
    private val scope: CoroutineScope,
    private val onSubReplyAdded: (Comment) -> Unit,
    private val onSubReplyDeleted: (Long) -> Unit,
    private val onRootDeleted: () -> Unit,
) {
    var rootComment by mutableStateOf(initialRoot)
    var sort by mutableStateOf(ReplySort.Old)
        private set
    var renderedSort by mutableStateOf(ReplySort.Old)
        private set
    var items by mutableStateOf<List<Comment>>(emptyList())
        private set
    var totalCount by mutableIntStateOf(initialRoot.replyCount)
        private set
    var isLoading by mutableStateOf(true)
        private set
    var isSwitchingSort by mutableStateOf(false)
        private set
    var isEnd by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var isSending by mutableStateOf(false)
        private set
    var toast by mutableStateOf<String?>(null)
        private set

    private var forwardPage = 0
    private var nextNewPage = 0
    private var knownTotal = -1
    private var generation = 0

    fun showToast(message: String) {
        toast = message
        scope.launch {
            delay(2000)
            if (toast == message) toast = null
        }
    }

    fun selectSort(nextSort: ReplySort) {
        if (sort == nextSort) return
        sort = nextSort
        loadInitial(nextSort, preserveExisting = items.isNotEmpty())
    }

    fun loadInitial(targetSort: ReplySort = sort, preserveExisting: Boolean = false) {
        generation += 1
        val reqGen = generation
        val rootId = rootComment.id
        if (!preserveExisting) {
            items = emptyList()
            forwardPage = 0
            nextNewPage = 0
            isEnd = false
            renderedSort = targetSort
            isLoading = true
            isSwitchingSort = false
        } else {
            isSwitchingSort = true
            isLoading = false
        }
        error = null
        scope.launch {
            if (targetSort == ReplySort.Hot || targetSort == ReplySort.Old) {
                container.comments.replies(oid, rootId, page = 1, pageSize = SUB_REPLY_PAGE_SIZE, type = type, fallbackUpMid = upMid)
                    .onSuccess { page ->
                        if (reqGen != generation) return@onSuccess
                        knownTotal = page.total
                        totalCount = maxOf(totalCount, page.total, page.replies.size)
                        forwardPage = 1
                        nextNewPage = 0
                        var ordered = orderSubReplies(page.replies, targetSort).distinctBy { it.id }
                        // 跳转指定楼中楼回复且首屏不含该回复时，把目标回复置顶进首屏，避免翻页前完全找不到。
                        if (!preserveExisting && targetSort == ReplySort.Old && initialTargetReplyId > 0L &&
                            ordered.none { it.id == initialTargetReplyId }
                        ) {
                            val pinned = initialTargetReply?.takeIf { it.id == initialTargetReplyId }
                                ?: rootComment.replies.firstOrNull { it.id == initialTargetReplyId }
                                ?: container.comments.subReplyById(
                                    oid = oid,
                                    rootId = rootId,
                                    replyId = initialTargetReplyId,
                                    type = type,
                                    fallbackUpMid = upMid,
                                )
                            if (reqGen != generation) return@onSuccess
                            if (pinned != null) {
                                ordered = listOf(pinned) + ordered.filterNot { it.id == pinned.id }
                            }
                        }
                        items = ordered
                        isEnd = page.replies.isEmpty() || page.replies.size >= page.total
                        renderedSort = targetSort
                    }
                    .onFailure { failure ->
                        if (reqGen != generation) return@onFailure
                        if (preserveExisting) {
                            sort = renderedSort
                            showToast(failure.message ?: "回复加载失败")
                        } else {
                            error = failure.message ?: "回复加载失败"
                        }
                    }
                if (reqGen == generation) {
                    isLoading = false
                    isSwitchingSort = false
                }
                return@launch
            }

            // 最新排序：x/v2/reply/reply 按时间正序分页，先确认总条数再从末页倒序拉取最新回复。
            var firstPageReplies: List<Comment>? = null
            if (knownTotal < 0) {
                val probe = container.comments.replies(oid, rootId, page = 1, pageSize = SUB_REPLY_PAGE_SIZE, type = type, fallbackUpMid = upMid)
                if (reqGen != generation) return@launch
                probe.onSuccess { page ->
                    knownTotal = page.total
                    totalCount = maxOf(totalCount, page.total, page.replies.size)
                    firstPageReplies = page.replies
                }.onFailure { failure ->
                    if (preserveExisting) {
                        sort = renderedSort
                        showToast(failure.message ?: "回复加载失败")
                    } else {
                        error = failure.message ?: "回复加载失败"
                    }
                    isLoading = false
                    isSwitchingSort = false
                    return@launch
                }
            }

            val total = knownTotal.coerceAtLeast(0)
            val lastPage = ((total + SUB_REPLY_PAGE_SIZE - 1) / SUB_REPLY_PAGE_SIZE).coerceAtLeast(1)
            if (lastPage == 1 && firstPageReplies != null) {
                items = firstPageReplies.sortedByDescending { it.timeSec }.distinctBy { it.id }
                forwardPage = 0
                nextNewPage = 0
                isEnd = true
                renderedSort = targetSort
                isLoading = false
                isSwitchingSort = false
                return@launch
            }

            container.comments.replies(oid, rootId, page = lastPage, pageSize = SUB_REPLY_PAGE_SIZE, type = type, fallbackUpMid = upMid)
                .onSuccess { tailPage ->
                    if (reqGen != generation) return@onSuccess
                    val tailSorted = tailPage.replies.sortedByDescending { it.timeSec }
                    if (lastPage > 1 && tailSorted.size < 10) {
                        val prev = container.comments.replies(oid, rootId, page = lastPage - 1, pageSize = SUB_REPLY_PAGE_SIZE, type = type, fallbackUpMid = upMid)
                            .getOrNull()
                        if (reqGen != generation) return@onSuccess
                        val prevSorted = prev?.replies.orEmpty().sortedByDescending { it.timeSec }
                        items = (tailSorted + prevSorted).distinctBy { it.id }
                        nextNewPage = lastPage - 2
                    } else {
                        items = tailSorted.distinctBy { it.id }
                        nextNewPage = lastPage - 1
                    }
                    forwardPage = 0
                    isEnd = nextNewPage < 1
                    renderedSort = targetSort
                }
                .onFailure { failure ->
                    if (reqGen != generation) return@onFailure
                    if (preserveExisting) {
                        sort = renderedSort
                        showToast(failure.message ?: "回复加载失败")
                    } else {
                        error = failure.message ?: "回复加载失败"
                    }
                }
            if (reqGen == generation) {
                isLoading = false
                isSwitchingSort = false
            }
        }
    }

    fun loadMore() {
        if (isLoading || isSwitchingSort || isEnd) return
        val reqGen = generation
        val activeSort = sort
        val rootId = rootComment.id
        isLoading = true
        error = null
        scope.launch {
            if (activeSort == ReplySort.Hot || activeSort == ReplySort.Old) {
                val next = forwardPage + 1
                container.comments.replies(oid, rootId, page = next, pageSize = SUB_REPLY_PAGE_SIZE, type = type, fallbackUpMid = upMid)
                    .onSuccess { page ->
                        if (reqGen != generation) return@onSuccess
                        forwardPage = next
                        knownTotal = maxOf(knownTotal, page.total)
                        totalCount = maxOf(totalCount, page.total)
                        val knownIds = items.mapTo(HashSet()) { it.id }
                        val fresh = orderSubReplies(page.replies.filter { it.id !in knownIds }, activeSort)
                        items = items + fresh
                        isEnd = page.replies.isEmpty() || (knownTotal > 0 && items.size >= knownTotal)
                    }
                    .onFailure { failure ->
                        if (reqGen == generation) error = failure.message ?: "回复加载失败"
                    }
            } else {
                val targetPage = nextNewPage
                if (targetPage < 1) {
                    isEnd = true
                    isLoading = false
                    return@launch
                }
                container.comments.replies(oid, rootId, page = targetPage, pageSize = SUB_REPLY_PAGE_SIZE, type = type, fallbackUpMid = upMid)
                    .onSuccess { page ->
                        if (reqGen != generation) return@onSuccess
                        nextNewPage = targetPage - 1
                        val knownIds = items.mapTo(HashSet()) { it.id }
                        val fresh = page.replies.filter { it.id !in knownIds }.sortedByDescending { it.timeSec }
                        items = items + fresh
                        isEnd = nextNewPage < 1 || page.replies.isEmpty()
                    }
                    .onFailure { failure ->
                        if (reqGen == generation) error = failure.message ?: "回复加载失败"
                    }
            }
            if (reqGen == generation) isLoading = false
        }
    }

    fun toggleRootLike() = toggleVote(rootComment, isLike = true) { rootComment = it }
    fun toggleRootDislike() = toggleVote(rootComment, isLike = false) { rootComment = it }
    fun toggleLike(target: Comment) = toggleVote(target, isLike = true) { u -> items = items.map { if (it.id == target.id) u else it } }
    fun toggleDislike(target: Comment) = toggleVote(target, isLike = false) { u -> items = items.map { if (it.id == target.id) u else it } }

    private fun toggleVote(target: Comment, isLike: Boolean, update: (Comment) -> Unit) {
        if (!container.session.isLoggedIn()) {
            showToast("请先登录")
            return
        }
        val next = if (isLike) {
            val liked = !target.liked
            target.copy(liked = liked, disliked = if (liked) false else target.disliked, like = (target.like + if (liked) 1 else -1).coerceAtLeast(0))
        } else {
            val disliked = !target.disliked
            val like = if (disliked && target.liked) (target.like - 1).coerceAtLeast(0) else target.like
            target.copy(disliked = disliked, liked = if (disliked) false else target.liked, like = like)
        }
        update(next)
        scope.launch {
            val req = if (isLike) {
                container.comments.likeComment(oid = oid, rpid = target.id, liked = next.liked, type = type)
            } else {
                container.comments.hateComment(oid = oid, rpid = target.id, hated = next.disliked, type = type)
            }
            req.onFailure { err ->
                update(target)
                showToast(err.message ?: if (isLike) "点赞失败" else "操作失败")
            }
        }
    }

    fun sendReply(
        draft: String,
        pictures: List<PickedPhotoData>,
        context: PlatformContext,
        replyTarget: Comment?,
        onSent: () -> Unit,
    ) {
        if (!container.session.isLoggedIn()) {
            showToast("请先登录")
            return
        }
        val text = draft.trim()
        if (text.isEmpty() || isSending) return
        val parentTarget = replyTarget ?: rootComment
        isSending = true
        scope.launch {
            val uploaded = if (pictures.isNotEmpty()) {
                uploadCommentPictures(context = context, comments = container.comments, pictures = pictures)
                    .getOrElse { err ->
                        isSending = false
                        showToast(err.message ?: "图片上传失败")
                        return@launch
                    }
            } else {
                emptyList()
            }
            container.comments.addComment(
                oid = oid,
                message = text,
                root = rootComment.id,
                parent = parentTarget.id,
                type = type,
                pictures = uploaded,
                upMid = upMid,
            )
                .onSuccess { created ->
                    isSending = false
                    totalCount += 1
                    if (knownTotal >= 0) knownTotal += 1
                    items = (listOf(created) + items).distinctBy { it.id }
                    onSubReplyAdded(created)
                    onSent()
                    showToast("回复已发送")
                }
                .onFailure { err ->
                    isSending = false
                    showToast(err.message ?: "回复失败")
                }
        }
    }

    fun deleteRootComment() {
        scope.launch {
            container.comments.deleteComment(oid = oid, rpid = rootComment.id, type = type)
                .onSuccess { onRootDeleted() }
                .onFailure { err -> showToast(err.message ?: "删除失败") }
        }
    }

    fun deleteSubReply(target: Comment) {
        scope.launch {
            container.comments.deleteComment(oid = oid, rpid = target.id, type = type)
                .onSuccess {
                    items = items.filterNot { it.id == target.id }
                    totalCount = (totalCount - 1).coerceAtLeast(0)
                    if (knownTotal > 0) knownTotal -= 1
                    onSubReplyDeleted(target.id)
                    showToast("已删除评论")
                }
                .onFailure { err -> showToast(err.message ?: "删除失败") }
        }
    }
}

@Composable
internal fun rememberReplyDetailState(
    container: AppContainer,
    oid: Long,
    type: Int,
    upMid: Long = 0L,
    comment: Comment,
    initialTargetReplyId: Long = 0L,
    initialTargetReply: Comment? = null,
    onSubReplyAdded: (Comment) -> Unit,
    onSubReplyDeleted: (Long) -> Unit,
    onRootDeleted: () -> Unit,
): ReplyDetailState {
    val scope = rememberCoroutineScope()
    return remember(comment.id, oid, type, upMid, initialTargetReplyId) {
        ReplyDetailState(
            container = container,
            oid = oid,
            type = type,
            upMid = upMid,
            initialRoot = comment,
            initialTargetReplyId = initialTargetReplyId,
            initialTargetReply = initialTargetReply,
            scope = scope,
            onSubReplyAdded = onSubReplyAdded,
            onSubReplyDeleted = onSubReplyDeleted,
            onRootDeleted = onRootDeleted,
        )
    }
}

private fun orderSubReplies(list: List<Comment>, sort: ReplySort): List<Comment> = when (sort) {
    ReplySort.Hot -> list.sortedWith(compareByDescending<Comment> { it.like }.thenBy { it.timeSec })
    ReplySort.New -> list.sortedByDescending { it.timeSec }
    ReplySort.Old -> list.sortedBy { it.timeSec }
}

/** 仅为正文包含 `@` 的子回复补充本楼用户 mid 映射，避免把整楼用户表整份复制到每条回复。 */
internal fun mergeThreadMentions(reply: Comment, threadUserMids: Map<String, Long>): Comment {
    if (threadUserMids.isEmpty() || '@' !in reply.content) return reply
    var merged: MutableMap<String, Long>? = null
    for ((name, mid) in threadUserMids) {
        if (name !in reply.mentions && reply.content.contains("@$name")) {
            if (merged == null) merged = LinkedHashMap(reply.mentions)
            merged[name] = mid
        }
    }
    return if (merged == null) reply else reply.copy(mentions = merged)
}

private const val SUB_REPLY_PAGE_SIZE = 20
