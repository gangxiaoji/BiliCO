package erl.bilico.data.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class HomeTopBarShortcutsTest {
    @Test
    fun defaultPlacesHistoryImmediatelyBeforeMessages() {
        assertEquals(
            listOf(
                HomeTopBarShortcut.SEARCH,
                HomeTopBarShortcut.HISTORY,
                HomeTopBarShortcut.MESSAGES,
            ),
            HomeTopBarShortcutsLayout().right,
        )
    }

    @Test
    fun migratesThePreviouslySavedDefaultRightLayout() {
        val layout = HomeTopBarShortcutsLayout.parse(
            leftRaw = "avatar",
            rightRaw = "search,messages",
        )

        assertEquals(
            listOf(
                HomeTopBarShortcut.SEARCH,
                HomeTopBarShortcut.HISTORY,
                HomeTopBarShortcut.MESSAGES,
            ),
            layout.right,
        )
    }

    @Test
    fun preservesFullCustomRightLayout() {
        val layout = HomeTopBarShortcutsLayout.parse(
            leftRaw = "avatar",
            rightRaw = "search,favorites,messages",
        )

        assertEquals(
            listOf(
                HomeTopBarShortcut.SEARCH,
                HomeTopBarShortcut.FAVORITES,
                HomeTopBarShortcut.MESSAGES,
            ),
            layout.right,
        )
    }
}
