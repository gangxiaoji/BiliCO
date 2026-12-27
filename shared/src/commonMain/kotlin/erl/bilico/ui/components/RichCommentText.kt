package erl.bilico.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import erl.bilico.data.model.EmoteImage
import erl.bilico.data.util.Formatters
import erl.bilico.ui.hyperlinkColor
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme

/** 评论正文内点击 B 站视频超链接时打开对应 BV 号视频。 */
val LocalOpenBvid = compositionLocalOf<((String) -> Unit)?> { null }

/** 正文内点击普通网页或互动抽奖链接时在应用内 WebView 打开。 */
val LocalOpenUrl = compositionLocalOf<((String, String?) -> Unit)?> { null }

/** 正文内点击 `#话题#` 时跳转搜索对应话题。 */
val LocalOpenTopic = compositionLocalOf<((String) -> Unit)?> { null }

/** 正文内点击未附带 mid 的纯文本 `@用户名` 时，按昵称解析并跳转对应用户主页。 */
val LocalOpenUserName = compositionLocalOf<((String) -> Unit)?> { null }

/** 评论正文内点击时间戳（如 `02: 24`）时跳转播放进度（毫秒）。 */
val LocalCommentSeek = compositionLocalOf<((Long) -> Unit)?> { null }

private val EmoteTokenRegex = Regex("\\[[^\\[\\]\\n]{1,64}\\]")
private val ReplyMentionPrefixRegex = Regex("^回复\\s+(@[^\\s:：]+)\\s*(?::|：)\\s*")
private val BiliVideoUrlRegex = Regex(
    "(?:https?://)?(?:www\\.|m\\.)?bilibili\\.com/video/(BV[0-9A-Za-z]+)(?:[/?#][^\\s\\u4e00-\\u9fa5\\]\\[]*)?",
    RegexOption.IGNORE_CASE,
)
/** 短链：b23.tv、bili2233.cn，以及 bilibili.com 下的 /s/、/BV 短地址。 */
private val BiliShortUrlRegex = Regex(
    "https?://(?:b23\\.tv|bili2233\\.cn|(?:www\\.|m\\.)?bilibili\\.com/(?:s|BV))/[0-9A-Za-z]+(?:[/?#][^\\s\\u4e00-\\u9fa5\\]\\[]*)?",
    RegexOption.IGNORE_CASE,
)
/** 单独写下的 BV 号，前后不能再粘着字母或数字。 */
private val BareBvidRegex = Regex("(?<![0-9A-Za-z])BV[0-9A-Za-z]{10}(?![0-9A-Za-z])")
private val GenericUrlRegex = Regex("https?://[^\\s\\u4e00-\\u9fa5\\]\\[]+", RegexOption.IGNORE_CASE)
private val TimestampRegex = Regex("(?<![0-9A-Za-z_\\:/.-])(?:(\\d{1,2})\\s*(?::|：)\\s*)?(\\d{1,3})\\s*(?::|：)\\s*([0-5]\\d)(?![0-9A-Za-z\\:])")
private val InlineHighlightRegex = Regex("(@[\\w\\u4e00-\\u9fa5\\-]+|#[^#\\n]{1,40}#)")
private val TrailingUrlPunctuation = setOf('.', ',', ';', ':', '!', '?', ')', '）', '"', '\'', '。', '，', '；', '：', '！', '？')

/**
 * 评论富文本：把 `[doge]` 等命中 [emotes] 的标记切为内联图片，其余保持原文本排版；
 * 命中 [mentions] 的 `@用户名` 在提供 [onOpenUser] 时可点击跳转对应用户主页。
 * 小表情按 `1.3em` 内联；大表情包在主评论按 `2.4em`、在楼中楼预览（[compactEmotes]）按 `1.45em` 内联，均按控件像素尺寸请求缩略图。
 */
@Composable
fun RichCommentText(
    content: String,
    emotes: Map<String, EmoteImage>,
    modifier: Modifier = Modifier,
    mentions: Map<String, Long> = emptyMap(),
    prefixUserName: String? = null,
    prefixIsUp: Boolean = false,
    badgeLabel: String? = null,
    compactEmotes: Boolean = false,
    selectable: Boolean = false,
    enableLinks: Boolean = true,
    style: TextStyle = COUITheme.textStyles.body2,
    color: Color = COUITheme.colorScheme.onSurface,
    prefixColor: Color = hyperlinkColor(),
    suffixText: String? = null,
    suffixColor: Color = prefixColor,
    maxLines: Int = Int.MAX_VALUE,
    onOpenUser: ((Long) -> Unit)? = null,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val smallPx = with(density) { 22.dp.roundToPx() }
    val largePx = with(density) { (if (compactEmotes) 26.dp else 42.dp).roundToPx() }
    val uriHandler = LocalUriHandler.current
    val openBvidCallback = LocalOpenBvid.current
    val openUrlCallback = LocalOpenUrl.current
    val openTopicCallback = LocalOpenTopic.current
    val openUserNameCallback = LocalOpenUserName.current
    val commentSeekCallback = LocalCommentSeek.current
    val currentOpenBvid by rememberUpdatedState(openBvidCallback)
    val currentOpenUrl by rememberUpdatedState(openUrlCallback)
    val currentOpenTopic by rememberUpdatedState(openTopicCallback)
    val currentOpenUserName by rememberUpdatedState(openUserNameCallback)
    val currentSeek by rememberUpdatedState(commentSeekCallback)
    val currentUriHandler by rememberUpdatedState(uriHandler)
    val currentOpenUser by rememberUpdatedState(onOpenUser)
    val enableTimestamps = enableLinks && commentSeekCallback != null
    val enableUserLinks = enableLinks && onOpenUser != null && mentions.isNotEmpty()
    val enableUserNameLinks = enableLinks && openUserNameCallback != null

    val rawDisplay = content.ifBlank { if (emotes.isEmpty()) "[图片评论]" else "" }
    val (annotated, inlineMap) = remember(
        rawDisplay,
        emotes,
        mentions,
        prefixUserName,
        prefixIsUp,
        badgeLabel,
        compactEmotes,
        enableLinks,
        prefixColor,
        suffixText,
        suffixColor,
        smallPx,
        largePx,
        enableTimestamps,
        enableUserLinks,
        enableUserNameLinks,
    ) {
        val openUrlAction: (String, String?) -> Unit = { url, title ->
            val opener = currentOpenUrl
            if (opener != null) {
                opener(url, title)
            } else {
                runCatching { currentUriHandler.openUri(url) }
            }
        }
        val openBvidAction: (String) -> Unit = { bvid ->
            val opener = currentOpenBvid
            if (opener != null) {
                opener(bvid)
            } else {
                openUrlAction("https://www.bilibili.com/video/$bvid", null)
            }
        }
        val openTopicAction: ((String) -> Unit)? = if (enableLinks && currentOpenTopic != null) {
            { topic -> currentOpenTopic?.invoke(topic) }
        } else {
            null
        }
        val seekAction: ((Long) -> Unit)? = if (enableTimestamps) {
            { ms -> currentSeek?.invoke(ms) }
        } else {
            null
        }
        val openUserAction: ((Long) -> Unit)? = if (enableUserLinks) {
            { mid -> currentOpenUser?.invoke(mid) }
        } else {
            null
        }
        val openUserNameAction: ((String) -> Unit)? = if (enableUserNameLinks) {
            { name -> currentOpenUserName?.invoke(name) }
        } else {
            null
        }
        val sortedMentionNames = mentions.keys.sortedByDescending { it.length }
        val inline = LinkedHashMap<String, InlineTextContent>()
        val builder = AnnotatedString.Builder()
        if (!badgeLabel.isNullOrBlank()) {
            builder.appendInlineOutlineBadge(inline, badgeLabel, prefixColor)
        }
        if (!prefixUserName.isNullOrBlank()) {
            builder.withStyle(SpanStyle(color = prefixColor, fontWeight = FontWeight.Medium)) {
                append(prefixUserName)
            }
            if (prefixIsUp) {
                builder.appendInlineUpBadge(inline)
            }
            builder.withStyle(SpanStyle(color = prefixColor, fontWeight = FontWeight.Medium)) {
                append(": ")
            }
        }
        val replyPrefix = findReplyPrefix(rawDisplay, sortedMentionNames)
        val display = if (replyPrefix != null) {
            builder.append("回复 ")
            builder.appendMentionToken(
                token = replyPrefix.atToken,
                mentionColor = prefixColor,
                fontWeight = FontWeight.Medium,
                mentions = mentions,
                onOpenUser = openUserAction,
                onOpenUserName = openUserNameAction,
                onOpenTopic = openTopicAction,
            )
            builder.append(": ")
            rawDisplay.substring(replyPrefix.bodyStartIndex)
        } else {
            rawDisplay
        }
        fun appendSegment(seg: String) {
            if (!enableLinks) {
                builder.append(seg)
                return
            }
            builder.appendRichSegment(
                segment = seg,
                mentionColor = prefixColor,
                onOpenBvid = openBvidAction,
                onOpenUrl = openUrlAction,
                onOpenTopic = openTopicAction,
                onSeekTimeMs = seekAction,
                mentions = mentions,
                mentionNames = sortedMentionNames,
                onOpenUser = openUserAction,
                onOpenUserName = openUserNameAction,
                inline = inline,
            )
        }
        if (emotes.isEmpty()) {
            appendSegment(display)
        } else {
            var cursor = 0
            var index = 0
            EmoteTokenRegex.findAll(display).forEach { match ->
                if (match.range.first > cursor) {
                    appendSegment(display.substring(cursor, match.range.first))
                }
                val token = match.value
                val emote = emotes[token]
                if (emote != null && emote.url.isNotBlank()) {
                    val id = "emote_${index++}"
                    val widthEm = when {
                        emote.large && compactEmotes -> 1.56.em
                        emote.large -> 2.48.em
                        else -> 1.38.em
                    }
                    val heightEm = when {
                        emote.large && compactEmotes -> 1.44.em
                        emote.large -> 2.32.em
                        else -> 1.32.em
                    }
                    val px = if (emote.large) largePx else smallPx
                    val sizedUrl = Formatters.sizedImageUrl(emote.url, px, px)
                    builder.appendInlineContent(id, token)
                    inline[id] = InlineTextContent(
                        Placeholder(widthEm, heightEm, PlaceholderVerticalAlign.Center),
                    ) {
                        AsyncImage(
                            model = sizedUrl,
                            contentDescription = "表情$token",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 1.dp),
                        )
                    }
                } else {
                    appendSegment(token)
                }
                cursor = match.range.last + 1
            }
            if (cursor < display.length) {
                appendSegment(display.substring(cursor))
            }
        }
        if (!suffixText.isNullOrEmpty()) {
            builder.append("…")
            builder.withStyle(SpanStyle(color = suffixColor)) { append(suffixText) }
        }
        builder.toAnnotatedString() to inline
    }

    if (selectable) {
        SelectionContainer(modifier = modifier) {
            Text(
                text = annotated,
                style = style,
                color = color,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                inlineContent = inlineMap,
                onTextLayout = { if (onTextLayout != null) onTextLayout(it) },
            )
        }
    } else {
        Text(
            text = annotated,
            modifier = modifier,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            inlineContent = inlineMap,
            onTextLayout = { if (onTextLayout != null) onTextLayout(it) },
        )
    }
}

private enum class RichTokenKind { BiliVideo, BiliShort, BareBvid, GenericUrl, Timestamp, Mention }

private data class MatchedToken(
    val kind: RichTokenKind,
    val range: IntRange,
    val regexResult: MatchResult? = null,
)

private data class ReplyPrefixMatch(
    val atToken: String,
    val bodyStartIndex: Int,
)

private fun findReplyPrefix(rawDisplay: String, sortedMentionNames: List<String>): ReplyPrefixMatch? {
    if (rawDisplay.startsWith("回复 ") && sortedMentionNames.isNotEmpty()) {
        val afterReply = rawDisplay.indexOf('@')
        if (afterReply in 3..5 && rawDisplay.substring(2, afterReply).isBlank()) {
            for (name in sortedMentionNames) {
                val atToken = "@$name"
                if (rawDisplay.startsWith(atToken, startIndex = afterReply)) {
                    var pos = afterReply + atToken.length
                    while (pos < rawDisplay.length && rawDisplay[pos].isWhitespace()) pos++
                    if (pos < rawDisplay.length && (rawDisplay[pos] == ':' || rawDisplay[pos] == '：')) {
                        pos++
                        while (pos < rawDisplay.length && rawDisplay[pos].isWhitespace()) pos++
                        return ReplyPrefixMatch(atToken = atToken, bodyStartIndex = pos)
                    }
                }
            }
        }
    }
    val match = ReplyMentionPrefixRegex.find(rawDisplay) ?: return null
    return ReplyPrefixMatch(
        atToken = match.groupValues[1],
        bodyStartIndex = match.range.last + 1,
    )
}

private fun resolveMentionMid(rawName: String, mentions: Map<String, Long>): Long? {
    val name = rawName.trim().removePrefix("@")
    if (name.isEmpty()) return null
    return mentions[name] ?: mentions.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

private fun AnnotatedString.Builder.appendMentionToken(
    token: String,
    mentionColor: Color,
    fontWeight: FontWeight?,
    mentions: Map<String, Long>,
    onOpenUser: ((Long) -> Unit)?,
    onOpenUserName: ((String) -> Unit)? = null,
    onOpenTopic: ((String) -> Unit)? = null,
) {
    val targetMid = if (token.startsWith("@")) resolveMentionMid(token, mentions) else null
    val mentionName = if (token.startsWith("@")) token.removePrefix("@").trim() else ""
    val topicQuery = if (token.startsWith("#") && token.endsWith("#")) token.trim('#').trim() else ""
    when {
        targetMid != null && targetMid > 0L && onOpenUser != null -> withLink(
            LinkAnnotation.Clickable(
                tag = "user:$targetMid",
                styles = TextLinkStyles(style = SpanStyle(color = mentionColor, fontWeight = fontWeight)),
                linkInteractionListener = { onOpenUser(targetMid) },
            ),
        ) {
            append(token)
        }

        mentionName.isNotEmpty() && onOpenUserName != null -> withLink(
            LinkAnnotation.Clickable(
                tag = "username:$mentionName",
                styles = TextLinkStyles(style = SpanStyle(color = mentionColor, fontWeight = fontWeight)),
                linkInteractionListener = { onOpenUserName(mentionName) },
            ),
        ) {
            append(token)
        }

        topicQuery.isNotEmpty() && onOpenTopic != null -> withLink(
            LinkAnnotation.Clickable(
                tag = "topic:$topicQuery",
                styles = TextLinkStyles(style = SpanStyle(color = mentionColor, fontWeight = fontWeight)),
                linkInteractionListener = { onOpenTopic(topicQuery) },
            ),
        ) {
            append(token)
        }

        else -> withStyle(SpanStyle(color = mentionColor, fontWeight = fontWeight)) {
            append(token)
        }
    }
}

internal fun AnnotatedString.Builder.appendRichSegment(
    segment: String,
    mentionColor: Color,
    onOpenBvid: (String) -> Unit,
    onOpenUrl: (String, String?) -> Unit,
    onOpenTopic: ((String) -> Unit)?,
    onSeekTimeMs: ((Long) -> Unit)?,
    mentions: Map<String, Long>,
    mentionNames: List<String>,
    onOpenUser: ((Long) -> Unit)?,
    onOpenUserName: ((String) -> Unit)? = null,
    inline: MutableMap<String, InlineTextContent>,
) {
    val urlStyles = TextLinkStyles(
        style = SpanStyle(color = mentionColor),
    )
    val timestampStyles = TextLinkStyles(
        style = SpanStyle(color = mentionColor, fontWeight = FontWeight.Medium),
    )
    var cursor = 0
    while (cursor < segment.length) {
        val next = earliestToken(segment, cursor, includeTimestamp = onSeekTimeMs != null, mentionNames = mentionNames)
        if (next == null) {
            append(segment.substring(cursor))
            return
        }
        val range = next.range
        if (range.first > cursor) {
            append(segment.substring(cursor, range.first))
        }
        when (next.kind) {
            RichTokenKind.BiliVideo -> {
                val match = next.regexResult!!
                val rawBv = match.groupValues[1]
                val bvid = if (rawBv.length > 2) "BV${rawBv.substring(2)}" else rawBv
                val consumedEnd = trimmedUrlEnd(segment, range)
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "bvid:$bvid",
                        styles = urlStyles,
                        linkInteractionListener = { onOpenBvid(bvid) },
                    ),
                ) {
                    append(bvid)
                }
                cursor = consumedEnd
            }

            RichTokenKind.BiliShort -> {
                val consumedEnd = trimmedUrlEnd(segment, range)
                val url = segment.substring(range.first, consumedEnd)
                appendIconLink(
                    inline = inline,
                    inlineKey = "url_icon_${inline.size}",
                    icon = InlineLinkIcon,
                    label = formatWebLinkLabel(url),
                    tag = "short:$url",
                    color = mentionColor,
                    onClick = { onOpenBvid(url) },
                )
                cursor = consumedEnd
            }

            RichTokenKind.BareBvid -> {
                val bvid = segment.substring(range)
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "bvid:$bvid",
                        styles = urlStyles,
                        linkInteractionListener = { onOpenBvid(bvid) },
                    ),
                ) {
                    append(bvid)
                }
                cursor = range.last + 1
            }

            RichTokenKind.GenericUrl -> {
                val consumedEnd = trimmedUrlEnd(segment, range)
                val url = segment.substring(range.first, consumedEnd)
                appendIconLink(
                    inline = inline,
                    inlineKey = "url_icon_${inline.size}",
                    icon = InlineLinkIcon,
                    label = formatWebLinkLabel(url),
                    tag = "url:$url",
                    color = mentionColor,
                    onClick = { onOpenUrl(url, "网页") },
                )
                cursor = consumedEnd
            }

            RichTokenKind.Timestamp -> {
                val match = next.regexResult!!
                val ms = parseTimestampMs(match)
                if (ms != null && onSeekTimeMs != null) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "seek:$ms",
                            styles = timestampStyles,
                            linkInteractionListener = { onSeekTimeMs(ms) },
                        ),
                    ) {
                        append(match.value)
                    }
                } else {
                    append(match.value)
                }
                cursor = range.last + 1
            }

            RichTokenKind.Mention -> {
                val token = segment.substring(range)
                appendMentionToken(
                    token = token,
                    mentionColor = mentionColor,
                    fontWeight = if (token.startsWith("@")) FontWeight.Medium else null,
                    mentions = mentions,
                    onOpenUser = onOpenUser,
                    onOpenUserName = onOpenUserName,
                    onOpenTopic = onOpenTopic,
                )
                cursor = range.last + 1
            }
        }
    }
}

private fun earliestToken(
    segment: String,
    startIndex: Int,
    includeTimestamp: Boolean,
    mentionNames: List<String>,
): MatchedToken? {
    var hasAt = false; var hasHash = false; var hasColon = false; var hasDot = false; var hasBv = false
    for (i in startIndex until segment.length) {
        when (segment[i]) {
            '@' -> hasAt = true
            '#' -> hasHash = true
            ':', '：' -> hasColon = true
            '.' -> hasDot = true
            'B', 'b' -> if (i + 1 < segment.length && (segment[i + 1] == 'V' || segment[i + 1] == 'v')) hasBv = true
        }
    }
    if (!hasAt && !hasHash && !hasColon && !hasDot && !hasBv) return null
    var best: MatchedToken? = null
    fun consider(c: MatchedToken?) {
        val p = best
        if (c != null && (p == null || c.range.first < p.range.first ||
                (c.range.first == p.range.first && (c.kind.ordinal < p.kind.ordinal ||
                    (c.kind.ordinal == p.kind.ordinal && c.range.last > p.range.last))))
        ) best = c
    }
    if (hasDot && hasBv) consider(BiliVideoUrlRegex.find(segment, startIndex)?.let { MatchedToken(RichTokenKind.BiliVideo, it.range, it) })
    if (hasColon && hasDot) {
        consider(BiliShortUrlRegex.find(segment, startIndex)?.let { MatchedToken(RichTokenKind.BiliShort, it.range, it) })
        consider(GenericUrlRegex.find(segment, startIndex)?.let { MatchedToken(RichTokenKind.GenericUrl, it.range, it) })
    }
    if (hasBv) consider(BareBvidRegex.find(segment, startIndex)?.let { MatchedToken(RichTokenKind.BareBvid, it.range, it) })
    if (includeTimestamp && hasColon) consider(TimestampRegex.find(segment, startIndex)?.let { MatchedToken(RichTokenKind.Timestamp, it.range, it) })
    if (hasAt && mentionNames.isNotEmpty()) consider(findEarliestKnownMention(segment, startIndex, mentionNames)?.let { MatchedToken(RichTokenKind.Mention, it) })
    if (hasAt || hasHash) consider(InlineHighlightRegex.find(segment, startIndex)?.let { MatchedToken(RichTokenKind.Mention, it.range, it) })
    return best
}

private fun findEarliestKnownMention(
    segment: String,
    startIndex: Int,
    mentionNames: List<String>,
): IntRange? {
    if (mentionNames.isEmpty()) return null
    var bestRange: IntRange? = null
    for (name in mentionNames) {
        val needle = "@$name"
        val idx = segment.indexOf(needle, startIndex)
        if (idx < 0) continue
        val candidate = idx until (idx + needle.length)
        if (
            bestRange == null ||
            candidate.first < bestRange.first ||
            (candidate.first == bestRange.first && name.length > (bestRange.last - bestRange.first))
        ) {
            bestRange = candidate
        }
    }
    return bestRange
}

private fun trimmedUrlEnd(segment: String, range: IntRange): Int {
    var end = range.last + 1
    while (end > range.first && segment[end - 1] in TrailingUrlPunctuation) {
        end--
    }
    return end
}

private fun parseTimestampMs(match: MatchResult): Long? {
    val hoursText = match.groupValues[1]
    val minutes = match.groupValues[2].toLongOrNull() ?: return null
    val seconds = match.groupValues[3].toLongOrNull() ?: return null
    if (hoursText.isNotEmpty() && minutes >= 60L) return null
    val hours = if (hoursText.isEmpty()) 0L else (hoursText.toLongOrNull() ?: return null)
    return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L
}
