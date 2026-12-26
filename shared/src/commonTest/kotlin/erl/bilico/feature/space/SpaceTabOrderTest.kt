package erl.bilico.feature.space

import kotlin.test.Test
import kotlin.test.assertEquals

class SpaceTabOrderTest {
    @Test
    fun dynamicsIsTheDefaultTabAndRequestedTabsComeFirst() {
        val state = SpaceUiState()

        assertEquals(SpaceTab.DYNAMICS, state.selectedTab)
        assertEquals(
            listOf(SpaceTab.DYNAMICS, SpaceTab.VIDEOS, SpaceTab.SEASONS, SpaceTab.OPUS),
            state.visibleTabs,
        )
    }

    @Test
    fun likesRemainsAfterTheRequestedTabsWhenVisible() {
        assertEquals(
            listOf(SpaceTab.DYNAMICS, SpaceTab.VIDEOS, SpaceTab.SEASONS, SpaceTab.OPUS, SpaceTab.LIKES),
            SpaceUiState(showLikesTab = true).visibleTabs,
        )
    }
}
