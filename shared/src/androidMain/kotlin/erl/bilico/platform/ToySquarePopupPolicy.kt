package erl.bilico.platform

import java.net.URI

/** Restrict the temporary popup transport to the official square and canonical Toy pages. */
internal object ToySquarePopupPolicy {
    private fun officialHttpsUri(raw: String?): URI? {
        val uri = runCatching { URI(raw ?: return null) }.getOrNull() ?: return null
        if (!"https".equals(uri.scheme, ignoreCase = true) ||
            !"www.bilibili.com".equals(uri.host, ignoreCase = true) ||
            uri.userInfo != null || uri.port != -1 || uri.isOpaque
        ) return null
        val path = uri.path ?: return null
        val rawPath = uri.rawPath ?: return null
        if ('\\' in path || rawPath.contains(Regex("%(2f|5c|2e|25)", RegexOption.IGNORE_CASE)) ||
            path.split('/').any { it == "." || it == ".." }
        ) return null
        return uri
    }

    fun isSquarePage(pageUrl: String?): Boolean {
        val path = officialHttpsUri(pageUrl)?.path ?: return false
        return listOf("/btoy/square", "/h5/btoy/square").any { root ->
            path == root || path.startsWith("$root/")
        }
    }

    /** The H5 plaza launches bilibili://toy/detail/{slug}; never use its host as a URL. */
    fun toyUrlForScheme(
        sourceUrl: String?,
        activeUrl: String?,
        rawScheme: String?,
        isMainFrame: Boolean,
        hasUserGesture: Boolean,
    ): String? {
        if (!isMainFrame || !hasUserGesture || sourceUrl.isNullOrBlank() ||
            sourceUrl != activeUrl || !isSquarePage(sourceUrl)
        ) return null
        val uri = runCatching { URI(rawScheme ?: return null) }.getOrNull() ?: return null
        if (!"bilibili".equals(uri.scheme, ignoreCase = true) || uri.rawAuthority != "toy" ||
            uri.isOpaque || uri.rawFragment != null
        ) return null
        val slug = Regex("^/detail/([A-Za-z0-9_-]{1,128})$")
            .matchEntire(uri.rawPath.orEmpty())?.groupValues?.get(1) ?: return null
        val spm = uri.rawQuery.orEmpty().split('&')
            .mapNotNull { item -> item.takeIf { it.startsWith("from_spmid=") }?.substringAfter('=') }
            .singleOrNull()
            ?.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,128}")) }
        val url = "https://www.bilibili.com/toy/$slug/index.html"
        return if (spm == null) url else "$url?spm_id_from=$spm"
    }

    fun canCreate(sourceUrl: String?, isDialog: Boolean, isUserGesture: Boolean): Boolean =
        !isDialog && isUserGesture && isSquarePage(sourceUrl)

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
