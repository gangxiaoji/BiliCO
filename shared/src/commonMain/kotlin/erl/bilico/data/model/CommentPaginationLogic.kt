package erl.bilico.data.model

internal const val LEGACY_HOT_COMMENT_CURSOR_PREFIX = "legacy-hot-page:"

internal fun legacyHotCommentCursor(page: Int): String =
    "$LEGACY_HOT_COMMENT_CURSOR_PREFIX${page.coerceAtLeast(1)}"

internal fun parseLegacyHotCommentPage(cursor: String?): Int? =
    cursor?.takeIf { it.startsWith(LEGACY_HOT_COMMENT_CURSOR_PREFIX) }
        ?.removePrefix(LEGACY_HOT_COMMENT_CURSOR_PREFIX)
        ?.toIntOrNull()
        ?.takeIf { it > 0 }

internal fun shouldLoadMoreCommentRows(lastVisibleIndex: Int?, renderedCount: Int): Boolean =
    lastVisibleIndex != null && (renderedCount == 0 || lastVisibleIndex >= renderedCount - 1)

internal fun isCommentPageEnd(
    pageIsEnd: Boolean,
    nextOffset: String?,
    requestedOffset: String?,
    freshCount: Int,
): Boolean = pageIsEnd || nextOffset.isNullOrBlank() || (freshCount == 0 && nextOffset == requestedOffset)
