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
