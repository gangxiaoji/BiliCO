package erl.bilico.ui.components

/** Only treat HTTPS pages from Bilibili's canonical Toy path as Toy containers. */
internal fun isBiliToyWebUrl(rawUrl: String): Boolean {
    val normalized = rawUrl.trim().lowercase()
    val schemeEnd = normalized.indexOf("://")
    if (schemeEnd <= 0 || normalized.substring(0, schemeEnd) != "https") return false

    val remainder = normalized.substring(schemeEnd + 3)
    val authority = remainder.substringBefore('/')
    if (authority != "www.bilibili.com") return false

    val rawPath = if ('/' in remainder) "/${remainder.substringAfter('/')}" else "/"
    val path = rawPath.substringBefore('?').substringBefore('#').trimEnd('/')
    return path == "/toy" || path.startsWith("/toy/")
}

/** Identify only the official Toy account page where favorites and recent plays are shown. */
internal fun isBiliToyMineWebUrl(rawUrl: String): Boolean {
    if (!isBiliToySquareWebUrl(rawUrl)) return false

    val normalized = rawUrl.trim().lowercase()
    val schemeEnd = normalized.indexOf("://")
    if (schemeEnd <= 0) return false
    val remainder = normalized.substring(schemeEnd + 3)
    val rawPath = if ('/' in remainder) "/${remainder.substringAfter('/')}" else "/"
    val path = rawPath.substringBefore('?').substringBefore('#').trimEnd('/')
    return path == "/btoy/square/mine" || path == "/h5/btoy/square/mine"
}

/** Only expose Toy diagnostics and launch handling on Bilibili's official Toy square. */
internal fun isBiliToySquareWebUrl(rawUrl: String): Boolean {
    val normalized = rawUrl.trim().lowercase()
    val schemeEnd = normalized.indexOf("://")
    if (schemeEnd <= 0 || normalized.substring(0, schemeEnd) != "https") return false

    val remainder = normalized.substring(schemeEnd + 3)
    val authority = remainder.substringBefore('/')
    if (authority != "www.bilibili.com") return false

    val rawPath = if ('/' in remainder) "/${remainder.substringAfter('/')}" else "/"
    val path = rawPath.substringBefore('?').substringBefore('#').trimEnd('/')
    if ('\\' in path || path.contains("%2f") || path.contains("%5c") ||
        path.contains("%2e") || path.contains("%25") ||
        path.split('/').any { it == "." || it == ".." }
    ) return false
    return listOf("/btoy/square", "/h5/btoy/square").any { root ->
        path == root || path.startsWith("$root/")
    }
}
