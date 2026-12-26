package erl.bilico.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class ImSessionListResponse(
    val code: Int = 0,
    val msg: String = "",
    val message: String = "",
    val data: ImSessionListData? = null,
)

@Serializable
data class ImSessionListData(
    @SerialName("session_list")
    val sessionList: List<ImSessionItem> = emptyList(),
    @SerialName("has_more")
    val hasMore: Int = 0,
)

@Serializable
data class ImSessionItem(
    @SerialName("talker_id")
    val talkerId: Long = 0,
    @SerialName("session_type")
    val sessionType: Int = 1,
    @SerialName("unread_count")
    val unreadCount: Int = 0,
    @SerialName("max_seqno")
    val maxSeqno: Long = 0,
    @SerialName("last_msg")
    val lastMsg: ImLastMsg? = null,
    /** 系统会话类型，0 表示普通用户会话。 */
    @SerialName("system_msg_type")
    val systemMsgType: Int = 0,
    /** 系统会话自带的名称与头像，普通用户会话为空。 */
    @SerialName("account_info")
    val accountInfo: ImAccountInfo? = null,
)

@Serializable
data class ImAccountInfo(
    val name: String = "",
    @SerialName("pic_url")
    val picUrl: String = "",
)

@Serializable
data class ImLastMsg(
    @SerialName("sender_uid")
    val senderUid: Long = 0,
    @SerialName("receiver_id")
    val receiverId: Long = 0,
    @SerialName("msg_type")
    val msgType: Int = 1,
    val content: String = "",
    val timestamp: Long = 0,
    @SerialName("msg_seqno")
    val msgSeqno: Long = 0,
)

@Serializable
data class ImFetchMsgsResponse(
    val code: Int = 0,
    val msg: String = "",
    val message: String = "",
    val data: ImFetchMsgsData? = null,
)

@Serializable
data class ImEmoteInfo(
    val text: String = "",
    val uri: String = "",
    val size: Int = 1,
)

@Serializable
data class ImFetchMsgsData(
    val messages: List<ImMessageItem> = emptyList(),
    @SerialName("has_more")
    val hasMore: Int = 0,
    @SerialName("min_seqno")
    val minSeqno: Long = 0,
    @SerialName("max_seqno")
    val maxSeqno: Long = 0,
    @SerialName("e_infos")
    val eInfos: List<ImEmoteInfo> = emptyList(),
)

@Serializable
data class ImMessageItem(
    @SerialName("sender_uid")
    val senderUid: Long = 0,
    @SerialName("receiver_id")
    val receiverId: Long = 0,
    @SerialName("msg_type")
    val msgType: Int = 1,
    val content: String = "",
    val timestamp: Long = 0,
    @SerialName("msg_seqno")
    val msgSeqno: Long = 0,
    @SerialName("msg_key")
    val msgKey: Long = 0,
)

@Serializable
data class ImSendMsgResponse(
    val code: Int = 0,
    val msg: String = "",
    val message: String = "",
    val data: ImSendMsgData? = null,
)

@Serializable
data class ImSendMsgData(
    @SerialName("msg_key")
    val msgKey: Long = 0,
)

/** UI 展示层会话项 */
@Serializable
data class ImSessionUi(
    val talkerId: Long,
    val name: String,
    val face: String,
    val lastMessage: String,
    val timeText: String,
    val unreadCount: Int,
    val timestamp: Long,
)

/** UI 展示层单条私信消息 */
data class ImMessageUi(
    val msgKey: Long,
    val senderUid: Long,
    val isMe: Boolean,
    val content: String,
    val timeText: String,
    val timestamp: Long,
    val imageUrl: String = "",
    val previewBytes: ByteArray? = null,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val emotes: Map<String, EmoteImage> = emptyMap(),
    val sharedVideo: ImSharedVideoCard? = null,
)

/** 一页聊天记录：消息本体、是否还有更早的，以及已读回执要用的最新序号。 */
data class ImMessagePage(
    val messages: List<ImMessageUi>,
    val hasMore: Boolean,
    val maxSeqno: Long,
)

data class ImParsedImage(
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
)

data class ImSharedVideoCard(
    val title: String,
    val coverUrl: String,
    val bvid: String = "",
    val aid: Long = 0L,
    val videoUrl: String = "",
) {
    val openTarget: String
        get() = bvid.ifBlank { aid.takeIf { it > 0L }?.let { "av$it" } ?: videoUrl }
}

object ImContentParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val bvidPattern = Regex("BV[0-9A-Za-z]{10}")

    fun parseImage(content: String, msgType: Int): ImParsedImage? {
        if (content.isBlank() || (msgType != 2 && msgType != 6)) return null
        return runCatching {
            val obj = json.parseToJsonElement(content).jsonObject
            val rawUrl = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            if (rawUrl.isBlank()) return@runCatching null
            val url = when {
                rawUrl.startsWith("//") -> "https:$rawUrl"
                rawUrl.startsWith("http://") -> "https://" + rawUrl.removePrefix("http://")
                else -> rawUrl
            }
            val width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            val height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
            ImParsedImage(url = url, width = width, height = height)
        }.getOrNull()
    }

    fun parseSharedVideo(content: String): ImSharedVideoCard? {
        if (content.isBlank()) return null
        return runCatching {
            findSharedVideo(
                element = json.parseToJsonElement(content),
                depth = 0,
            )
        }.getOrNull()
    }

    private fun findSharedVideo(
        element: JsonElement,
        depth: Int,
    ): ImSharedVideoCard? {
        if (depth > 8) return null
        return when (element) {
            is JsonObject -> {
                val title = element.firstNonBlankText("title", "headline")
                val rawCover = element.firstNonBlankText("cover", "thumb", "cover_url", "pic", "image", "thumbnail")
                val rawBvid = element.firstNonBlankText("bvid")
                val rawId = element.firstNonBlankText("id", "aid", "avid")
                val videoUrl = element.firstNonBlankText("jump_url", "url", "link", "share_url")
                val source = (element["source"] as? JsonPrimitive)?.intOrNull
                val bvid = bvidPattern.find(rawBvid)?.value
                    ?: bvidPattern.find(videoUrl)?.value
                    ?: ""
                val aid = rawId.toLongOrNull()?.takeIf { it > 0L } ?: 0L
                val hasVideoMarker = "times" in element || source == 5 || bvid.isNotBlank()
                if (title.isNotBlank() && rawCover.isNotBlank() && hasVideoMarker) {
                    val coverUrl = when {
                        rawCover.startsWith("//") -> "https:$rawCover"
                        rawCover.startsWith("http://") -> "https://${rawCover.removePrefix("http://") }"
                        else -> rawCover
                    }
                    if (coverUrl.startsWith("https://") || coverUrl.startsWith("http://")) {
                        ImSharedVideoCard(
                            title = title,
                            coverUrl = coverUrl,
                            bvid = bvid,
                            aid = aid,
                            videoUrl = videoUrl,
                        )
                    } else {
                        null
                    }
                } else {
                    element.values.firstNotNullOfOrNull { child ->
                        findSharedVideo(child, depth + 1)
                    }
                }
            }
            is JsonArray -> element.firstNotNullOfOrNull { child ->
                findSharedVideo(child, depth + 1)
            }
            is JsonPrimitive -> {
                val nested = element.contentOrNull?.trim().orEmpty()
                if (element.isString && (nested.startsWith("{") || nested.startsWith("["))) {
                    runCatching {
                        findSharedVideo(json.parseToJsonElement(nested), depth + 1)
                    }.getOrNull()
                } else {
                    null
                }
            }
        }
    }

    private fun JsonObject.firstNonBlankText(vararg keys: String): String =
        keys.asSequence()
            .mapNotNull { key ->
                (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
            }
            .firstOrNull()
            .orEmpty()

    /**
     * 把私信 content 转成可读文本。
     *
     * @param preview 会话列表预览。系统通知这类卡片消息正文很长，列表里只取标题，
     *   聊天记录里仍然展示完整正文。
     */
    fun parse(content: String, msgType: Int, preview: Boolean = false): String {
        if (content.isBlank()) return ""
        parseSharedVideo(content)?.let { card ->
            return if (preview) "视频分享：${card.title}" else card.title
        }
        return runCatching {
            when (msgType) {
                1 -> {
                    val element = json.parseToJsonElement(content)
                    element.jsonObject["content"]?.jsonPrimitive?.content ?: content
                }
                2 -> "[图片]"
                5 -> "[撤回了一条消息]"
                7 -> "[分享了内容]"
                10 -> if (preview) notificationTitle(content) else "[系统通知]"
                else -> {
                    val element = json.parseToJsonElement(content)
                    element.jsonObject["content"]?.jsonPrimitive?.content ?: content
                }
            }
        }.getOrDefault(content)
    }

    private fun notificationTitle(content: String): String = runCatching {
        val obj = json.parseToJsonElement(content).jsonObject
        val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
        title.ifBlank { text }
    }.getOrDefault("").ifBlank { "[系统通知]" }
}
