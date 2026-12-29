package erl.bilico.data.repository

import erl.bilico.data.model.Comment
import erl.bilico.data.model.CommentEmote
import erl.bilico.data.model.CommentEmotePackage
import erl.bilico.data.model.CommentEmotePanel
import erl.bilico.data.model.CommentPage
import erl.bilico.data.model.CommentSailing
import erl.bilico.data.model.CommentSort
import erl.bilico.data.model.DEFAULT_EMOTE_MANAGE_URL
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.model.EmoteImage
import erl.bilico.data.model.ReplyData
import erl.bilico.data.model.ReplyItem
import erl.bilico.data.model.SubReplyPage
import erl.bilico.data.model.UploadedPicture
import erl.bilico.data.model.legacyHotCommentCursor
import erl.bilico.data.model.parseLegacyHotCommentPage
import erl.bilico.data.network.BiliApi
import erl.bilico.data.network.BiliClient
import erl.bilico.data.network.BuvidManager
import erl.bilico.data.network.WbiKeyManager
import erl.bilico.data.network.WbiUtils
import erl.bilico.data.session.SessionRepository
import erl.bilico.data.util.Formatters
import erl.bilico.platform.ioDispatcher
import erl.bilico.platform.currentTimeMillis
import kotlinx.coroutines.withContext

/**
 * 评论读写链路：HTTP 版主楼 + 楼中楼 + 发表评论/回复 + 点赞评论。
 * 主楼用 WBI 的 `reply/wbi/main`（热度序），失败时退回旧版 `x/v2/reply`。
 */
class CommentRepository(
    private val api: BiliApi,
    private val wbi: WbiKeyManager,
    private val buvid: BuvidManager,
    private val session: SessionRepository,
) {
    suspend fun mainComments(
        oid: Long,
        cursor: String?,
        type: Int = 1,
        sort: CommentSort = CommentSort.Hot,
        fallbackUpMid: Long = 0L,
        fallbackPage: Int = 1,
    ): Result<CommentPage> = withContext(ioDispatcher) {
        runCatching {
            buvid.ensure()
            val legacyPageNo = parseLegacyHotCommentPage(cursor)
            if (legacyPageNo != null) {
                return@runCatching legacyCommentsPage(
                    oid = oid,
                    type = type,
                    sort = sort,
                    page = legacyPageNo,
                    fallbackUpMid = fallbackUpMid,
                )
            }
            val params = linkedMapOf<String, String>().apply {
                put("oid", oid.toString())
                put("type", type.toString())
                put("mode", sort.mode.toString())
                put("ps", "20")
                put("plat", "1")
                put("web_location", "1315875")
                put(
                    "pagination_str",
                    if (cursor.isNullOrBlank()) {
                        """{"offset":""}"""
                    } else {
                        BiliClient.json.encodeToString(mapOf("offset" to cursor))
                    },
                )
            }
            val response = runCatching {
                val keys = wbi.getKeys()
                api.mainComments(WbiUtils.sign(params, keys.first, keys.second))
            }.getOrNull()

            if (response != null && response.code == 0 && response.data?.hasContent() == true) {
                val page = response.data.toPage(fallbackUpMid = fallbackUpMid)
                if (sort == CommentSort.Hot && page.nextOffset == null && page.total > page.comments.size) {
                    legacyCommentsPage(
                        oid = oid,
                        type = type,
                        sort = sort,
                        page = fallbackPage,
                        fallbackUpMid = fallbackUpMid,
                    )
                } else {
                    page
                }
            } else {
                legacyCommentsPage(
                    oid = oid,
                    type = type,
                    sort = sort,
                    page = fallbackPage,
                    fallbackUpMid = fallbackUpMid,
                )
            }
        }
    }

    /**
     * 按时间翻页：`reply/wbi/main` 的 `mode=2` 只回一页，第二页起改走旧版 `x/v2/reply` 的
     * `pn` 分页（`sort=0`），否则「最新」列表会在 20 条之后直接断掉。
     */
    suspend fun newestPage(
        oid: Long,
        page: Int,
        type: Int = 1,
        pageSize: Int = 20,
        fallbackUpMid: Long = 0L,
    ): Result<CommentPage> = withContext(ioDispatcher) {
        runCatching {
            buvid.ensure()
            val response = api.legacyComments(
                mapOf(
                    "oid" to oid.toString(),
                    "type" to type.toString(),
                    "pn" to page.coerceAtLeast(1).toString(),
                    "ps" to pageSize.toString(),
                    "sort" to "0",
                ),
            )
            if (response.code != 0) {
                error(response.message.ifBlank { "评论加载失败(${response.code})" })
            }
            val data = response.data ?: return@runCatching CommentPage(emptyList(), null, true, 0)
            val upMid = data.upper?.mid?.takeIf { it > 0L } ?: fallbackUpMid
            val items = data.replies.orEmpty().distinctBy { it.rpid }
            val total = maxOf(data.page.acount, data.page.count, items.size)
            CommentPage(
                comments = items.map { it.toComment(upMid = upMid) },
                nextOffset = null,
                isEnd = items.isEmpty() || page * pageSize >= total,
                total = total,
            )
        }
    }

    suspend fun replies(
        oid: Long,
        rootId: Long,
        page: Int,
        pageSize: Int = 20,
        type: Int = 1,
        fallbackUpMid: Long = 0L,
    ): Result<SubReplyPage> = withContext(ioDispatcher) {
        runCatching {
            buvid.ensure()
            val response = api.subComments(
                mapOf(
                    "oid" to oid.toString(),
                    "type" to type.toString(),
                    "root" to rootId.toString(),
                    "pn" to page.coerceAtLeast(1).toString(),
                    "ps" to pageSize.toString(),
                ),
            )
            if (response.code != 0) {
                error(response.message.ifBlank { "回复加载失败(${response.code})" })
            }
            val data = response.data
            val upMid = data?.upper?.mid?.takeIf { it > 0L } ?: fallbackUpMid
            val list = data?.replies.orEmpty().map { it.toComment(upMid = upMid) }
            val total = maxOf(data?.page?.count ?: 0, list.size)
            SubReplyPage(replies = list, total = total)
        }
    }

    suspend fun rootComment(
        oid: Long,
        rootId: Long,
        type: Int = 1,
        fallbackUpMid: Long = 0L,
    ): Comment? = withContext(ioDispatcher) {
        runCatching {
            buvid.ensure()
            val response = api.subComments(
                mapOf(
                    "oid" to oid.toString(),
                    "type" to type.toString(),
                    "root" to rootId.toString(),
                    "pn" to "1",
                    "ps" to "1",
                ),
            )
            if (response.code != 0) return@runCatching null
            val upMid = response.data?.upper?.mid?.takeIf { it > 0L } ?: fallbackUpMid
            response.data?.root?.toComment(upMid = upMid)
        }.getOrNull()
    }

    suspend fun subReplyById(
        oid: Long,
        rootId: Long,
        replyId: Long,
        type: Int = 1,
        fallbackUpMid: Long = 0L,
    ): Comment? = withContext(ioDispatcher) {
        if (oid <= 0L || rootId <= 0L || replyId <= 0L) return@withContext null
        runCatching {
            buvid.ensure()
            val dialogResp = runCatching {
                api.dialogComments(
                    mapOf(
                        "oid" to oid.toString(),
                        "type" to type.toString(),
                        "root" to rootId.toString(),
                        "dialog" to replyId.toString(),
                        "size" to "20",
                    ),
                )
            }.getOrNull()
            if (dialogResp != null && dialogResp.code == 0) {
                val upMid = dialogResp.data?.upper?.mid?.takeIf { it > 0L } ?: fallbackUpMid
                val matched = dialogResp.data?.replies.orEmpty().firstOrNull { it.rpid == replyId }
                if (matched != null) return@runCatching matched.toComment(upMid = upMid)
            }
            // 对话接口未命中时，按回复页做有限扫描（先查末页覆盖最新回复，再向后翻几页）。
            val firstPage = replies(oid, rootId, page = 1, pageSize = 20, type = type, fallbackUpMid = fallbackUpMid).getOrNull()
                ?: return@runCatching null
            firstPage.replies.firstOrNull { it.id == replyId }?.let { return@runCatching it }
            val totalPages = ((firstPage.total + 19) / 20).coerceAtLeast(1)
            if (totalPages > 1) {
                val tail = replies(oid, rootId, page = totalPages, pageSize = 20, type = type, fallbackUpMid = fallbackUpMid).getOrNull()
                tail?.replies?.firstOrNull { it.id == replyId }?.let { return@runCatching it }
            }
            val maxForwardPage = minOf(totalPages - 1, 5)
            for (page in 2..maxForwardPage) {
                val next = replies(oid, rootId, page = page, pageSize = 20, type = type, fallbackUpMid = fallbackUpMid).getOrNull()
                    ?: break
                next.replies.firstOrNull { it.id == replyId }?.let { return@runCatching it }
            }
            null
        }.getOrNull()
    }

    suspend fun addComment(
        oid: Long,
        message: String,
        root: Long = 0L,
        parent: Long = 0L,
        type: Int = 1,
        pictures: List<UploadedPicture> = emptyList(),
        atMids: Map<String, Long> = emptyMap(),
        upMid: Long = 0L,
    ): Result<Comment> = withContext(ioDispatcher) {
        runCatching {
            buvid.ensure()
            val csrf = session.csrf()
            require(csrf.isNotBlank()) { "登录后可用" }
            val trimmed = message.trim()
            require(trimmed.isNotEmpty()) { "评论内容不能为空" }

            val fields = buildMap {
                put("oid", oid.toString())
                put("type", type.toString())
                put("message", trimmed)
                put("plat", "1")
                if (root > 0L) put("root", root.toString())
                if (parent > 0L) put("parent", parent.toString())
                if (pictures.isNotEmpty()) {
                    put("pictures", pictures.joinToString(",", "[", "]") { it.toJson() })
                }
                // @ 的人要单独声明，正文里的「@名字」才会变成可点的主页链接。
                if (atMids.isNotEmpty()) {
                    put(
                        "at_name_to_mid",
                        atMids.entries.joinToString(",", "{", "}") { (name, mid) ->
                            "\"${escapeJsonString(name)}\":$mid"
                        },
                    )
                }
                put("csrf", csrf)
            }
            val response = api.addComment(fields)
            if (response.code != 0) {
                val msg = when (response.code) {
                    -101 -> "请先登录"
                    -102 -> "账号被封禁"
                    -509 -> "请求过于频繁"
                    12002 -> "评论区已关闭"
                    12015 -> "需要评论验证码"
                    12016 -> "评论内容包含敏感信息"
                    12025 -> "评论字数过多"
                    12035 -> "您已被 UP 主拉黑"
                    12051 -> "重复评论，请勿刷屏"
                    else -> response.message.ifBlank { "发送失败(${response.code})" }
                }
                error(msg)
            }
            val returned = response.data?.reply
            if (returned != null && returned.rpid > 0L) {
                returned.toComment(upMid = upMid)
            } else {
                val account = session.account.value
                val authorMid = account?.mid ?: session.mid()
                val rpid = response.data?.rpid?.takeIf { it > 0L } ?: currentTimeMillis()
                Comment(
                    id = rpid,
                    rootId = if (root > 0L) root else rpid,
                    parentId = parent,
                    userName = account?.name?.ifBlank { "我" } ?: "我",
                    avatar = account?.face.orEmpty(),
                    level = 0,
                    timeSec = currentTimeMillis() / 1000L,
                    content = trimmed,
                    like = 0,
                    liked = false,
                    replyCount = 0,
                    mid = authorMid,
                    isUp = upMid > 0L && authorMid == upMid,
                    pictures = pictures.map { DynamicImage(it.url, it.width, it.height) },
                    mentions = atMids
                        .mapKeys { (name, _) -> name.trim().removePrefix("@") }
                        .filter { (name, targetMid) -> name.isNotBlank() && targetMid > 0L },
                )
            }
        }
    }

    /** 表情面板：未登录时服务端不给包，直接返回空表，界面只显示「登录后可用表情」。 */
    suspend fun emotePanel(): Result<CommentEmotePanel> = withContext(ioDispatcher) {
        runCatching {
            if (!session.isLoggedIn()) return@runCatching CommentEmotePanel(emptyList())
            val response = api.emotePanel()
            if (response.code != 0) return@runCatching CommentEmotePanel(emptyList())
            val data = response.data
            val manageUrl = data?.setting?.schema?.trim()?.takeIf { it.isNotBlank() }
                ?: DEFAULT_EMOTE_MANAGE_URL
            val packages = data?.packages.orEmpty().mapNotNull { pkg ->
                val textOnly = pkg.type == 4
                val emotes = pkg.emote.mapNotNull { emote ->
                    val text = emote.text.trim()
                    if (text.isBlank()) return@mapNotNull null
                    if (textOnly) {
                        // 颜文字：没有图，正文里直接放原文。
                        CommentEmote(text = text, url = "", insert = text)
                    } else {
                        val url = Formatters.normalizeImageUrl(emote.url)
                        if (url.isBlank()) return@mapNotNull null
                        CommentEmote(
                            text = text,
                            url = url,
                            large = (emote.meta?.size ?: 1) >= 2,
                            insert = if (text.startsWith("[")) text else "[$text]",
                        )
                    }
                }
                if (emotes.isEmpty()) {
                    null
                } else {
                    CommentEmotePackage(
                        id = pkg.id,
                        text = pkg.text.trim(),
                        url = Formatters.normalizeImageUrl(pkg.url),
                        type = pkg.type,
                        emotes = emotes,
                    )
                }
            }
            CommentEmotePanel(packages = packages, manageUrl = manageUrl)
        }
    }

    /** 评论配图先传到 B 站图床，拿回 img_src 与宽高再随评论一起发。 */
    suspend fun uploadPicture(
        bytes: ByteArray,
        fileName: String,
        mime: String,
    ): Result<UploadedPicture> = withContext(ioDispatcher) {
        runCatching {
            buvid.ensure()
            val csrf = session.csrf()
            require(csrf.isNotBlank()) { "登录后可用" }
            require(bytes.isNotEmpty()) { "图片是空的" }
            val response = api.uploadBfs(
                bytes = bytes,
                fileName = fileName,
                mime = mime,
                category = "daily",
                biz = "new_dyn",
                csrf = csrf,
            )
            if (response.code != 0) {
                error(response.message.ifBlank { "图片上传失败(${response.code})" })
            }
            val data = response.data ?: error("图片上传失败")
            val url = Formatters.normalizeImageUrl(data.imageUrl)
            require(url.isNotBlank()) { "图片上传失败" }
            UploadedPicture(
                url = url,
                width = data.imageWidth,
                height = data.imageHeight,
                sizeKb = bytes.size / 1024.0,
            )
        }
    }

    suspend fun likeComment(
        oid: Long,
        rpid: Long,
        liked: Boolean,
        type: Int = 1,
    ): Result<Unit> = withContext(ioDispatcher) {        runCatching {
            buvid.ensure()
            val csrf = session.csrf()
            require(csrf.isNotBlank()) { "登录后可用" }
            val response = api.likeComment(
                mapOf(
                    "oid" to oid.toString(),
                    "type" to type.toString(),
                    "rpid" to rpid.toString(),
                    "action" to if (liked) "1" else "0",
                    "csrf" to csrf,
                ),
            )
            if (response.code != 0) {
                error(response.message.ifBlank { "点赞失败(${response.code})" })
            }
        }
    }

    suspend fun hateComment(
        oid: Long,
        rpid: Long,
        hated: Boolean,
        type: Int = 1,
    ): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            buvid.ensure()
            val csrf = session.csrf()
            require(csrf.isNotBlank()) { "登录后可用" }
            val response = api.hateComment(
                mapOf(
                    "oid" to oid.toString(),
                    "type" to type.toString(),
                    "rpid" to rpid.toString(),
                    "action" to if (hated) "1" else "0",
                    "csrf" to csrf,
                ),
            )
            if (response.code != 0) {
                error(response.message.ifBlank { "操作失败(${response.code})" })
            }
        }
    }

    suspend fun deleteComment(
        oid: Long,
        rpid: Long,
        type: Int = 1,
    ): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            buvid.ensure()
            val csrf = session.csrf()
            require(csrf.isNotBlank()) { "登录后可用" }
            val response = api.deleteComment(
                mapOf(
                    "oid" to oid.toString(),
                    "type" to type.toString(),
                    "rpid" to rpid.toString(),
                    "csrf" to csrf,
                ),
            )
            if (response.code != 0) {
                val msg = when (response.code) {
                    -101 -> "请先登录"
                    12022 -> "评论不存在或已删除"
                    else -> response.message.ifBlank { "删除评论失败(${response.code})" }
                }
                error(msg)
            }
        }
    }

    private suspend fun legacyCommentsPage(
        oid: Long,
        type: Int,
        sort: CommentSort,
        page: Int,
        pageSize: Int = 20,
        fallbackUpMid: Long = 0L,
    ): CommentPage {
        val response = api.legacyComments(
            mapOf(
                "oid" to oid.toString(),
                "type" to type.toString(),
                "pn" to page.coerceAtLeast(1).toString(),
                "ps" to pageSize.toString(),
                "sort" to if (sort == CommentSort.Hot) "1" else "0",
            ),
        )
        if (response.code != 0) {
            error(response.message.ifBlank { "评论加载失败(${response.code})" })
        }
        val data = response.data ?: return CommentPage(emptyList(), null, true, 0)
        val upMid = data.upper?.mid?.takeIf { it > 0L } ?: fallbackUpMid
        val items = buildList {
            // 按时间排序时不能把「热门评论」混进来，否则最新列表头部还是热评。
            if (sort == CommentSort.Hot && page <= 1) addAll(data.hots.orEmpty())
            addAll(data.replies.orEmpty())
        }.distinctBy { it.rpid }
        val total = maxOf(data.page.acount, data.page.count, items.size)
        val isEnd = items.isEmpty() || page.coerceAtLeast(1) * pageSize >= total
        return CommentPage(
            comments = items.map { it.toComment(upMid = upMid) },
            nextOffset = if (sort == CommentSort.Hot && !isEnd) legacyHotCommentCursor(page.coerceAtLeast(1) + 1) else null,
            isEnd = isEnd,
            total = total,
        )
    }

    private fun ReplyData?.hasContent(): Boolean {
        if (this == null) return false
        return replies.orEmpty().isNotEmpty() ||
            hots.orEmpty().isNotEmpty() ||
            topReplies.orEmpty().isNotEmpty() ||
            top != null ||
            upper?.top != null
    }

    private fun ReplyData.toPage(fallbackUpMid: Long = 0L): CommentPage {
        val upMid = upper?.mid?.takeIf { it > 0L } ?: fallbackUpMid
        val topIds = buildSet {
            top?.upper?.rpid?.takeIf { it > 0L }?.let(::add)
            top?.admin?.rpid?.takeIf { it > 0L }?.let(::add)
            upper?.top?.rpid?.takeIf { it > 0L }?.let(::add)
            topReplies.orEmpty().forEach { if (it.rpid > 0L) add(it.rpid) }
        }
        val items = buildList {
            top?.upper?.let(::add)
            top?.admin?.let(::add)
            upper?.top?.let(::add)
            addAll(topReplies.orEmpty())
            addAll(hots.orEmpty())
            addAll(replies.orEmpty())
        }.distinctBy { it.rpid }

        return CommentPage(
            comments = items.map { it.toComment(isTop = it.rpid in topIds, upMid = upMid) },
            nextOffset = cursor.paginationReply?.nextOffset?.takeIf { it.isNotBlank() },
            isEnd = cursor.isEnd,
            total = maxOf(cursor.allCount, items.size),
        )
    }

    private fun ReplyItem.toComment(
        isTop: Boolean = false,
        upMid: Long = 0L,
    ): Comment {
        val card = member.userSailing?.cardbg ?: member.userSailing?.cardbgWithFocus
        val cardImg = Formatters.normalizeImageUrl(card?.image)
        val fan = card?.fan
        val sailing = if (cardImg.isNotBlank()) {
            val activeFan = fan?.takeIf { it.isFan == 1 && it.numDesc.isNotBlank() }
            CommentSailing(
                imageUrl = cardImg,
                numPrefix = if (activeFan != null) activeFan.numPrefix.ifBlank { "NO." } else "",
                numDesc = activeFan?.numDesc.orEmpty(),
                fanColorHex = activeFan?.color.orEmpty(),
            )
        } else {
            null
        }
        val vipColor = if ((member.vip?.vipStatus ?: 0) == 1) {
            member.vip?.nicknameColor.orEmpty()
        } else {
            ""
        }
        val rawPics = content.pictures.orEmpty().ifEmpty { pictures.orEmpty() }
        val commentPictures = rawPics
            .filter { it.displayUrl.isNotBlank() }
            .map { pic ->
                DynamicImage(
                    url = Formatters.normalizeImageUrl(pic.displayUrl),
                    width = pic.imgWidth,
                    height = pic.imgHeight,
                )
            }

        val commentMentions = buildMap {
            content.members.orEmpty().forEach { mentioned ->
                val name = mentioned.uname.trim().removePrefix("@")
                val targetMid = mentioned.mid.toLongOrNull() ?: 0L
                if (name.isNotBlank() && targetMid > 0L) put(name, targetMid)
            }
            content.atNameToMid.orEmpty().forEach { (rawName, targetMid) ->
                val name = rawName.trim().removePrefix("@")
                if (name.isNotBlank() && targetMid > 0L) put(name, targetMid)
            }
        }

        val authorMid = mid.takeIf { it > 0L } ?: member.mid.toLongOrNull() ?: 0L
        val upLiked = (upAction?.like == true) || (replyControl?.upLike == true)
        val upReplied = (upAction?.reply == true) || (replyControl?.upReply == true)
        return Comment(
            id = rpid,
            rootId = if (root > 0) root else rpid,
            parentId = parent,
            userName = member.uname.ifBlank { "未知用户" },
            avatar = member.avatar,
            level = member.levelInfo.currentLevel,
            timeSec = ctime,
            content = content.message,
            like = like,
            liked = action == 1,
            disliked = action == 2,
            replyCount = maxOf(count, rcount),
            mid = authorMid,
            location = replyControl?.location.orEmpty().trim(),
            vipColorHex = vipColor,
            officialType = member.officialVerify?.resolvedType() ?: -1,
            officialDesc = member.officialVerify?.resolvedDesc().orEmpty(),
            sailing = sailing,
            subReplyEntryText = replyControl?.subReplyEntryText.orEmpty().trim(),
            isTop = isTop,
            isUp = upMid > 0L && authorMid == upMid,
            upLiked = upLiked,
            upReplied = upReplied,
            emotes = content.emote.orEmpty()
                .mapValues { (_, emote) ->
                    EmoteImage(
                        url = Formatters.normalizeImageUrl(emote.url),
                        large = (emote.meta?.size ?: 1) >= 2,
                    )
                }
                .filterValues { it.url.isNotBlank() },
            mentions = commentMentions,
            pictures = commentPictures,
            replies = replies.orEmpty().map { it.toComment(upMid = upMid) },
        )
    }
}

private fun escapeJsonString(text: String): String =
    text.replace("\\", "\\\\").replace("\"", "\\\"")
