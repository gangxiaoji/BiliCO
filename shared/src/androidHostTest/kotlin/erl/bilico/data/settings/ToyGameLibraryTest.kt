package erl.bilico.data.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToyGameLibraryTest {
    @Test
    fun onlyCanonicalBilibiliToyGamePagesAreRecorded() {
        assertTrue(isToyGamePageUrl("https://www.bilibili.com/toy/hexroguelike/index.html"))
        assertTrue(isToyGamePageUrl("https://www.bilibili.com/toy/hexroguelike/index.html?from=feed"))
        assertFalse(isToyGamePageUrl("https://example.com/toy/hexroguelike/index.html"))
        assertFalse(isToyGamePageUrl("https://www.bilibili.com/toy/square/"))
        assertFalse(isToyGamePageUrl("https://www.bilibili.com/toy/intro/index.html"))
    }

    @Test
    fun revisitingGameMovesItToTheFrontAndDeduplicatesQueryVariants() {
        val old = ToyGameEntry("https://www.bilibili.com/toy/hexroguelike/index.html", "Hex")
        val other = ToyGameEntry("https://www.bilibili.com/toy/another/index.html", "Another")

        val result = recordToyGameVisit(
            history = listOf(old, other),
            entry = ToyGameEntry("https://www.bilibili.com/toy/hexroguelike/index.html?from=feed", "Hex Roguelike"),
        )

        assertEquals(listOf("Hex Roguelike", "Another"), result.map(ToyGameEntry::title))
        assertEquals(1, result.count { toyGameIdentity(it.url) == toyGameIdentity(old.url) })
    }

    @Test
    fun favoriteCanBeAddedAndRemovedByCanonicalGameIdentity() {
        val entry = ToyGameEntry("https://www.bilibili.com/toy/hexroguelike/index.html", "Hex")
        val favorited = toggleToyGameFavorite(emptyList(), entry)
        val removed = toggleToyGameFavorite(
            favorited,
            entry.copy(url = "https://www.bilibili.com/toy/hexroguelike/index.html?from=square"),
        )

        assertEquals(listOf(entry), favorited)
        assertTrue(removed.isEmpty())
    }
}
***
