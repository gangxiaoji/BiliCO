package erl.bilico.feature.search

import erl.bilico.data.settings.SettingsKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchVisibilityAndRequestLogicTest {

    @Test
    fun searchPreferenceKeysStayStable() {
        assertEquals("search_hide_hot", SettingsKeys.KEY_SEARCH_HIDE_HOT.name)
        assertEquals("search_hide_suggest", SettingsKeys.KEY_SEARCH_HIDE_SUGGEST.name)
    }

    @Test
    fun shouldRequestHotWordsRespectsSwitchCacheAndInFlightState() {
        assertTrue(shouldRequestHotWords(hideHot = false, hasCachedHot = false, isHotLoading = false))
        assertFalse(shouldRequestHotWords(hideHot = true, hasCachedHot = false, isHotLoading = false))
        assertFalse(shouldRequestHotWords(hideHot = false, hasCachedHot = true, isHotLoading = false))
        assertFalse(shouldRequestHotWords(hideHot = false, hasCachedHot = false, isHotLoading = true))
        assertFalse(shouldRequestHotWords(hideHot = true, hasCachedHot = true, isHotLoading = true))
    }

    @Test
    fun shouldRequestSuggestionsRespectsSwitchAndQueryState() {
        assertTrue(shouldRequestSuggestions(hideSuggest = false, query = "bili", submitted = ""))
        assertTrue(shouldRequestSuggestions(hideSuggest = false, query = "new", submitted = "old"))
        assertFalse(shouldRequestSuggestions(hideSuggest = false, query = "", submitted = ""))
        assertFalse(shouldRequestSuggestions(hideSuggest = false, query = "   ", submitted = ""))
        assertFalse(shouldRequestSuggestions(hideSuggest = false, query = "  bili  ", submitted = "bili"))
        assertFalse(shouldRequestSuggestions(hideSuggest = true, query = "bili", submitted = ""))
        assertFalse(shouldRequestSuggestions(hideSuggest = true, query = "new", submitted = "old"))
    }

    @Test
    fun resolveSearchHomeSectionVisibilityCoversAllCombinations() {
        assertEquals(
            SearchHomeSectionVisibility(showHistory = true, showHot = true, showEmptyHint = false),
            resolveSearchHomeSectionVisibility(hasHistory = true, hideHot = false),
        )
        assertEquals(
            SearchHomeSectionVisibility(showHistory = false, showHot = true, showEmptyHint = false),
            resolveSearchHomeSectionVisibility(hasHistory = false, hideHot = false),
        )
        assertEquals(
            SearchHomeSectionVisibility(showHistory = true, showHot = false, showEmptyHint = false),
            resolveSearchHomeSectionVisibility(hasHistory = true, hideHot = true),
        )
        assertEquals(
            SearchHomeSectionVisibility(showHistory = false, showHot = false, showEmptyHint = true),
            resolveSearchHomeSectionVisibility(hasHistory = false, hideHot = true),
        )
    }
}
