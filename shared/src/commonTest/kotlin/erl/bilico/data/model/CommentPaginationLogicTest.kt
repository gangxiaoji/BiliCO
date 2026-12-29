package erl.bilico.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommentPaginationLogicTest {
    @Test
    fun legacyHotCommentCursorRoundTripsPageNumbers() {
        assertEquals("legacy-hot-page:2", legacyHotCommentCursor(2))
        assertEquals(2, parseLegacyHotCommentPage(legacyHotCommentCursor(2)))
        assertEquals(3, parseLegacyHotCommentPage(legacyHotCommentCursor(3)))
        assertNull(parseLegacyHotCommentPage("CAEiAggC"))
        assertNull(parseLegacyHotCommentPage("CAEaADIDCLUa"))
        assertNull(parseLegacyHotCommentPage("legacy-hot-page:0"))
    }

    @Test
    fun loadMoreThresholdUsesRenderedRowsRatherThanUnfilteredCount() {
        assertTrue(shouldLoadMoreCommentRows(lastVisibleIndex = 4, renderedCount = 4))
        assertFalse(shouldLoadMoreCommentRows(lastVisibleIndex = 5, renderedCount = 20))
        assertTrue(shouldLoadMoreCommentRows(lastVisibleIndex = 19, renderedCount = 20))
        assertFalse(shouldLoadMoreCommentRows(lastVisibleIndex = null, renderedCount = 4))
    }

    @Test
    fun anAdvancedCursorWithNoNewVisibleItemsIsNotMistakenForEnd() {
        assertFalse(
            isCommentPageEnd(
                pageIsEnd = false,
                nextOffset = "legacy-hot-page:3",
                requestedOffset = "legacy-hot-page:2",
                freshCount = 0,
            ),
        )
        assertFalse(
            isCommentPageEnd(
                pageIsEnd = false,
                nextOffset = "CAEaDgoMkN2eo8cJ8K3Yo8cJMgMIiRo=",
                requestedOffset = "CAEaADIDCLUa",
                freshCount = 18,
            ),
        )
        assertTrue(isCommentPageEnd(false, "same", "same", 0))
        assertTrue(isCommentPageEnd(true, "next", "current", 1))
        assertTrue(isCommentPageEnd(false, null, "current", 0))
    }
}
