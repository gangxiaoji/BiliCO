package erl.bilico.feature.space

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpaceHeaderScrollRoutingTest {

    @Test
    fun activePageRoutesUnconsumedVerticalDragInEitherDirectionToHeader() {
        assertTrue(shouldRouteUnconsumedSpaceScrollToHeader(activePage = true, availableY = 24f))
        assertTrue(shouldRouteUnconsumedSpaceScrollToHeader(activePage = true, availableY = -24f))
    }

    @Test
    fun inactivePageAndZeroOrInvalidRemaindersAreIgnored() {
        assertFalse(shouldRouteUnconsumedSpaceScrollToHeader(activePage = false, availableY = 24f))
        assertFalse(shouldRouteUnconsumedSpaceScrollToHeader(activePage = true, availableY = 0f))
        assertFalse(shouldRouteUnconsumedSpaceScrollToHeader(activePage = true, availableY = Float.NaN))
    }
}
