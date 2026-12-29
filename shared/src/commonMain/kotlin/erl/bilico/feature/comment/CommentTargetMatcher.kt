package erl.bilico.feature.comment

import erl.bilico.data.model.Comment
import erl.bilico.data.model.CommentSort
import erl.bilico.data.repository.CommentRepository

internal data class MatchedCommentTarget(
    val root: Comment,
    val subReplyId: Long = 0L,
    val subReply: Comment? = null,
)

/**
 * 根据动态卡片外露的推荐评论（作者 UID / 昵称 + 正文预览）在评论列表里反查定位目标评论。
 * 优先匹配主楼与楼中楼预览的强命中（作者 + 正文）；热评前几页未命中时继续查最新评论与高回复楼中楼。
 */
internal suspend fun resolvePreviewMatchedComment(
    repository: CommentRepository,
    oid: Long,
    type: Int,
    upMid: Long,
    firstPageComments: List<Comment>,
    firstPageNextOffset: String?,
    firstPageEnd: Boolean,
    matchMid: Long = 0L,
    matchAuthor: String = "",
    matchText: String = "",
): MatchedCommentTarget? {
    val normQuery = normalizeCommentPreview(matchText)
    val normAuthor = matchAuthor.trim()
    if (normQuery.isEmpty() && normAuthor.isEmpty() && matchMid <= 0L) return null

    var bestFallback: ScoredMatch? = null

    fun inspectBatch(comments: List<Comment>): MatchedCommentTarget? {
        val candidate = findBestMatchInList(comments, matchMid, normAuthor, normQuery) ?: return null
        if (candidate.score >= STRONG_MATCH_SCORE) return candidate.target
        if (bestFallback == null || candidate.score > bestFallback!!.score) {
            bestFallback = candidate
        }
        return null
    }

    inspectBatch(firstPageComments)?.let { return it }

    var offset = firstPageNextOffset
    var isEnd = firstPageEnd
    var pagesChecked = 0
    while (!isEnd && offset != null && pagesChecked < MAX_EXTRA_HOT_PAGES) {
        pagesChecked++
        val next = repository.mainComments(oid, offset, type, CommentSort.Hot, fallbackUpMid = upMid).getOrNull()
            ?: break
        inspectBatch(next.comments)?.let { return it }
        offset = next.nextOffset
        isEnd = next.isEnd || next.comments.isEmpty()
    }

    // 部分视频动态的外露评论来自近期关注好友或刚发布的新评，补查最新评论前两页。
    var newestOffset: String? = null
    for (page in 1..MAX_NEWEST_PAGES) {
        val newest = repository.mainComments(
            oid,
            newestOffset,
            type,
            CommentSort.New,
            fallbackUpMid = upMid,
        ).getOrNull() ?: break
        inspectBatch(newest.comments)?.let { return it }
        newestOffset = newest.nextOffset
        if (newest.isEnd || newestOffset.isNullOrBlank() || newest.comments.isEmpty()) break
    }

    // 热评外露有时是高赞楼中楼且未落在主楼前 2~3 条预览里，补查首屏热门主楼的楼中楼首屏。
    val subProbeRoots = firstPageComments
        .asSequence()
        .filter { it.replyCount > it.replies.size }
        .sortedByDescending { if (it.upReplied) Int.MAX_VALUE else it.replyCount }
        .take(MAX_SUB_PROBE_ROOTS)
        .toList()
    for (root in subProbeRoots) {
        val subPage = repository.replies(oid, root.id, page = 1, pageSize = 20, type = type, fallbackUpMid = upMid)
            .getOrNull()
            ?: continue
        val subHit = findBestSubMatch(root, subPage.replies, matchMid, normAuthor, normQuery) ?: continue
        if (subHit.score >= STRONG_MATCH_SCORE) return subHit.target
        if (bestFallback == null || subHit.score > bestFallback!!.score) {
            bestFallback = subHit
        }
    }

    return bestFallback?.target
}

internal data class ScoredMatch(
    val target: MatchedCommentTarget,
    val score: Int,
)

internal fun findBestMatchInList(
    comments: List<Comment>,
    matchMid: Long,
    author: String,
    normQuery: String,
): ScoredMatch? {
    var best: ScoredMatch? = null
    fun offer(target: MatchedCommentTarget, score: Int) {
        if (best == null || score > best!!.score) {
            best = ScoredMatch(target, score)
        }
    }

    val hasAuthorHint = matchMid > 0L || author.isNotEmpty()
    val isImagePlaceholder = isImageOnlyQuery(normQuery)

    for (root in comments) {
        val rootAuthorHit = authorMatches(root, matchMid, author)
        val rootContentHit = normQuery.isNotEmpty() && !isImagePlaceholder && previewContentMatches(root.content, normQuery)
        val rootImageHit = isImagePlaceholder && root.pictures.isNotEmpty()
        when {
            rootAuthorHit && rootContentHit -> return ScoredMatch(MatchedCommentTarget(root), STRONG_ROOT_SCORE)
            rootAuthorHit && rootImageHit -> return ScoredMatch(MatchedCommentTarget(root), STRONG_ROOT_IMAGE_SCORE)
            rootContentHit -> offer(MatchedCommentTarget(root), CONTENT_ROOT_SCORE)
            rootAuthorHit && (!hasAuthorHint || normQuery.isEmpty() || (isImagePlaceholder && root.content.isBlank())) ->
                offer(MatchedCommentTarget(root), AUTHOR_ONLY_ROOT_SCORE)
        }

        val subMatch = findBestSubMatch(root, root.replies, matchMid, author, normQuery)
        if (subMatch != null) {
            if (subMatch.score >= STRONG_MATCH_SCORE) return subMatch
            offer(subMatch.target, subMatch.score)
        }
    }
    return best
}

private fun findBestSubMatch(
    root: Comment,
    subReplies: List<Comment>,
    matchMid: Long,
    author: String,
    normQuery: String,
): ScoredMatch? {
    var best: ScoredMatch? = null
    fun offer(target: MatchedCommentTarget, score: Int) {
        if (best == null || score > best!!.score) {
            best = ScoredMatch(target, score)
        }
    }
    val isImagePlaceholder = isImageOnlyQuery(normQuery)
    for (sub in subReplies) {
        val subAuthorHit = authorMatches(sub, matchMid, author)
        val subContentHit = normQuery.isNotEmpty() && !isImagePlaceholder && previewContentMatches(sub.content, normQuery)
        val subImageHit = isImagePlaceholder && sub.pictures.isNotEmpty()
        when {
            subAuthorHit && subContentHit -> return ScoredMatch(MatchedCommentTarget(root, sub.id, sub), STRONG_SUB_SCORE)
            subAuthorHit && subImageHit -> return ScoredMatch(MatchedCommentTarget(root, sub.id, sub), STRONG_SUB_IMAGE_SCORE)
            subContentHit -> offer(MatchedCommentTarget(root, sub.id, sub), CONTENT_SUB_SCORE)
            subAuthorHit && (normQuery.isEmpty() || (isImagePlaceholder && sub.content.isBlank())) ->
                offer(MatchedCommentTarget(root, sub.id, sub), AUTHOR_ONLY_SUB_SCORE)
        }
    }
    return best
}

private fun authorMatches(comment: Comment, matchMid: Long, author: String): Boolean {
    if (matchMid > 0L && comment.mid == matchMid) return true
    if (author.isNotEmpty() && comment.userName.trim().equals(author, ignoreCase = true)) return true
    return false
}

private fun isImageOnlyQuery(normQuery: String): Boolean =
    normQuery == "[图片]" || normQuery == "[图片评论]"

internal fun previewContentMatches(commentContent: String, normQuery: String): Boolean {
    val normContent = normalizeCommentPreview(commentContent)
    if (normContent.isEmpty() || normQuery.isEmpty()) return false
    if (normContent == normQuery) return true
    val probe = if (normQuery.length > 24) normQuery.substring(0, 24) else normQuery
    if (normContent.contains(probe, ignoreCase = true)) return true
    if (normContent.length >= 4 && normQuery.contains(normContent, ignoreCase = true)) return true
    val strippedQuery = stripTrailingImageTag(normQuery)
    val strippedContent = stripTrailingImageTag(normContent)
    if (strippedQuery.isNotEmpty() && strippedContent.isNotEmpty()) {
        if (strippedContent == strippedQuery) return true
        val strippedProbe = if (strippedQuery.length > 24) strippedQuery.substring(0, 24) else strippedQuery
        if (strippedContent.contains(strippedProbe, ignoreCase = true)) return true
        if (strippedContent.length >= 4 && strippedQuery.contains(strippedContent, ignoreCase = true)) return true
    }
    return false
}

private fun stripTrailingImageTag(text: String): String =
    text.removeSuffix("[图片]").removeSuffix("[图片评论]").trim()

internal fun normalizeCommentPreview(raw: String): String {
    var s = raw.trim()
    // 去掉楼中楼自带的「回复 @xxx :」前缀
    if (s.startsWith("回复 @")) {
        val idx = s.indexOf('：').takeIf { it > 0 } ?: s.indexOf(':')
        if (idx in 4..40) s = s.substring(idx + 1).trim()
    }
    s = s.replace(Regex("\\s+"), " ")
    while (s.endsWith("…") || s.endsWith("...")) {
        s = s.removeSuffix("…").removeSuffix("...").trimEnd()
    }
    return s
}

private const val MAX_EXTRA_HOT_PAGES = 8
private const val MAX_NEWEST_PAGES = 2
private const val MAX_SUB_PROBE_ROOTS = 6

private const val STRONG_ROOT_SCORE = 100
private const val STRONG_SUB_SCORE = 95
private const val STRONG_ROOT_IMAGE_SCORE = 90
private const val STRONG_SUB_IMAGE_SCORE = 85
private const val STRONG_MATCH_SCORE = 85
private const val CONTENT_ROOT_SCORE = 60
private const val CONTENT_SUB_SCORE = 55
private const val AUTHOR_ONLY_ROOT_SCORE = 30
private const val AUTHOR_ONLY_SUB_SCORE = 25
