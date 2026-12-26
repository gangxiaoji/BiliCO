package erl.bilico.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive

private val TOY_SQUARE_SNAPSHOT_PATTERN = Regex(
    "^p=(?:0|[1-9][0-9]{0,3}) t=(?:0|[1-9][0-9]{0,3}) c=(?:0|[1-9][0-9]{0,3})$",
)

/** Converts WebView's JSON-encoded JavaScript string into a strictly allowlisted log value. */
internal fun normalizeToySquareSnapshotResult(rawResult: String?): String {
    val decoded = rawResult?.let {
        runCatching { Json.parseToJsonElement(it).jsonPrimitive.content }.getOrNull()
    } ?: return "invalid"
    if (decoded == "missing") return "missing"
    return decoded.takeIf(TOY_SQUARE_SNAPSHOT_PATTERN::matches) ?: "invalid"
}

/** A callback is valid only for the exact main-document generation and URL that requested it. */
internal fun isCurrentToySquareSnapshot(
    capturedGeneration: Long,
    currentGeneration: Long,
    capturedPageUrl: String,
    currentPageUrl: String,
): Boolean = capturedGeneration == currentGeneration && capturedPageUrl == currentPageUrl

/** Retain the events that triggered a reload or fallback within the official square. */
internal fun shouldPreserveToySquareNavigationLog(previousUrl: String?, nextUrl: String?): Boolean =
    ToySquarePopupPolicy.isSquarePage(previousUrl) && ToySquarePopupPolicy.isSquarePage(nextUrl)

internal data class ToySquareTouchScope(
    val activePageIsSquare: Boolean,
    val webViewPageIsSquare: Boolean,
    val urlsMatch: Boolean,
) {
    val shouldRecord: Boolean get() = activePageIsSquare || webViewPageIsSquare
    val canReadSnapshot: Boolean get() = activePageIsSquare && webViewPageIsSquare && urlsMatch
}

internal fun toySquareTouchScope(activePageUrl: String?, webViewPageUrl: String?): ToySquareTouchScope {
    val activeIsSquare = ToySquarePopupPolicy.isSquarePage(activePageUrl)
    val webViewIsSquare = ToySquarePopupPolicy.isSquarePage(webViewPageUrl)
    return ToySquareTouchScope(
        activePageIsSquare = activeIsSquare,
        webViewPageIsSquare = webViewIsSquare,
        urlsMatch = !activePageUrl.isNullOrBlank() && activePageUrl == webViewPageUrl,
    )
}

/** Returns only one fixed category; callers must never log the URI components themselves. */
internal fun toySquareNonHttpSchemeCategory(scheme: String?, host: String?, path: String?): String {
    val safeScheme = scheme.orEmpty().lowercase()
    return when {
        safeScheme == "bilibili" && host.equals("toy", ignoreCase = true) &&
            path.orEmpty().startsWith("/detail/") -> "bilibili-toy-detail"
        safeScheme == "bilibili" -> "bilibili-other"
        safeScheme == "intent" -> "intent"
        else -> "other"
    }
}
