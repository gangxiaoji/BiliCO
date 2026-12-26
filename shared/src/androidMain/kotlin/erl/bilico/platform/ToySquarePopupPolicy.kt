package erl.bilico.platform

import java.net.URI

/** Restrict the temporary popup transport to the official square and canonical Toy pages. */
internal object ToySquarePopupPolicy {
    private fun officialHttpsUri(raw: String?): URI? {
        val uri = runCatching { URI(raw ?: return null) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            !uri.host.equals("www.bilibili.com", ignoreCase = true) ||
            uri.userInfo != null || uri.port != -1 || uri.isOpaque
        ) return null
        val path = uri.path ?: return null
        val rawPath = uri.rawPath ?: return null
        if ('\\' in path || rawPath.contains(Regex("%(2f|5c|2e|25)", RegexOption.IGNORE_CASE)) ||
            path.split('/').any { it == "." || it == ".." }
        ) return null
        return uri
    }

    fun canCreate(sourceUrl: String?, isDialog: Boolean, isUserGesture: Boolean): Boolean {
        if (isDialog || !isUserGesture) return false
        val path = officialHttpsUri(sourceUrl)?.path ?: return false
        return path == "/btoy/square" || path.startsWith("/btoy/square/")
    }

    fun canNavigate(sourceUrl: String?, targetUrl: String?): Boolean {
        if (!canCreate(sourceUrl, isDialog = false, isUserGesture = true)) return false
        val path = officialHttpsUri(targetUrl)?.path ?: return false
        return path.startsWith("/toy/") && path.removePrefix("/toy/").isNotBlank()
    }

    fun shouldForward(
        sourceUrl: String,
        currentUrl: String?,
        activeUrl: String?,
        targetUrl: String?,
        method: String,
        isMainFrame: Boolean,
    ): Boolean = isMainFrame && method == "GET" && currentUrl == sourceUrl &&
        activeUrl == sourceUrl && canNavigate(sourceUrl, targetUrl)
}
