package erl.bilico.data.settings

import kotlinx.serialization.Serializable

@Serializable
data class ToyGameEntry(
    val url: String,
    val title: String,
)

internal fun toyGameIdentity(url: String): String =
    url.trim().substringBefore('#').substringBefore('?').trimEnd('/').lowercase()

internal fun isToyGamePageUrl(rawUrl: String): Boolean {
    val normalized = toyGameIdentity(rawUrl)
    val prefix = "https://www.bilibili.com/toy/"
    if (!normalized.startsWith(prefix)) return false

    val segments = normalized.removePrefix(prefix).split('/').filter(String::isNotBlank)
    if (segments.size < 2) return false
    if (segments.first() in setOf("intro", "publish", "publish-guide", "toy-ops-whitepaper")) return false
    return segments.last() in setOf("index.html", "index.htm")
}

internal fun recordToyGameVisit(
    history: List<ToyGameEntry>,
    entry: ToyGameEntry,
    limit: Int = 100,
): List<ToyGameEntry> {
    if (!isToyGamePageUrl(entry.url) || limit <= 0) return history
    val title = entry.title.trim().ifBlank { toyGameIdentity(entry.url).substringAfterLast('/') }
    val normalizedEntry = entry.copy(title = title)
    val identity = toyGameIdentity(entry.url)
    return (listOf(normalizedEntry) + history.filterNot { toyGameIdentity(it.url) == identity })
        .take(limit)
}

internal fun toggleToyGameFavorite(
    favorites: List<ToyGameEntry>,
    entry: ToyGameEntry,
    limit: Int = 100,
): List<ToyGameEntry> {
    if (!isToyGamePageUrl(entry.url)) return favorites
    val identity = toyGameIdentity(entry.url)
    return if (favorites.any { toyGameIdentity(it.url) == identity }) {
        favorites.filterNot { toyGameIdentity(it.url) == identity }
    } else {
        val title = entry.title.trim().ifBlank { toyGameIdentity(entry.url).substringAfterLast('/') }
        (listOf(entry.copy(title = title)) + favorites).take(limit.coerceAtLeast(0))
    }
}

internal fun removeToyGameEntry(entries: List<ToyGameEntry>, url: String): List<ToyGameEntry> {
    val identity = toyGameIdentity(url)
    return entries.filterNot { toyGameIdentity(it.url) == identity }
}
