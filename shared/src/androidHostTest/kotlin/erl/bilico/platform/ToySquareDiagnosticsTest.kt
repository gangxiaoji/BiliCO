package erl.bilico.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToySquareDiagnosticsTest {
    @Test
    fun snapshotAcceptsOnlyTheExactNumericFormatOrMissingSentinel() {
        assertEquals("p=0 t=12 c=9999", normalizeToySquareSnapshotResult("\"p=0 t=12 c=9999\""))
        assertEquals("missing", normalizeToySquareSnapshotResult("\"missing\""))
        assertEquals("invalid", normalizeToySquareSnapshotResult(null))
        assertEquals("invalid", normalizeToySquareSnapshotResult("\"p=01 t=2 c=3\""))
        assertEquals("invalid", normalizeToySquareSnapshotResult("\"p=1  t=2 c=3\""))
        assertEquals("invalid", normalizeToySquareSnapshotResult("\"p=1 t=2 c=3 extra\""))
    }

    @Test
    fun snapshotRejectsOverflowAndSensitiveOrMalformedValuesWithoutEchoingThem() {
        val sensitive = "\"https://private.example/path?q=secret\""
        assertEquals("invalid", normalizeToySquareSnapshotResult("\"p=10000 t=2 c=3\""))
        assertEquals("invalid", normalizeToySquareSnapshotResult("\"p=1 t=99999 c=3\""))
        assertEquals("invalid", normalizeToySquareSnapshotResult(sensitive))
        assertEquals("invalid", normalizeToySquareSnapshotResult("{\"p\":1,\"t\":2,\"c\":3}"))
        assertFalse(normalizeToySquareSnapshotResult(sensitive).contains("private"))
        assertFalse(normalizeToySquareSnapshotResult(sensitive).contains("secret"))
    }

    @Test
    fun delayedSnapshotMustStillBelongToItsOriginalDocument() {
        assertTrue(isCurrentToySquareSnapshot(4, 4, "https://www.bilibili.com/btoy/square/", "https://www.bilibili.com/btoy/square/"))
        assertFalse(isCurrentToySquareSnapshot(4, 5, "https://www.bilibili.com/btoy/square/", "https://www.bilibili.com/btoy/square/"))
        assertFalse(isCurrentToySquareSnapshot(4, 4, "https://www.bilibili.com/btoy/square/", "https://www.bilibili.com/toy/game/"))
    }

    @Test
    fun squareReloadsPreserveTheEventsThatPrecededNavigation() {
        val mobileSquare = "https://www.bilibili.com/h5/btoy/square/"
        assertTrue(shouldPreserveToySquareNavigationLog(mobileSquare, mobileSquare))
        assertTrue(shouldPreserveToySquareNavigationLog(mobileSquare, "${mobileSquare}recommend?tab=all"))
        assertFalse(shouldPreserveToySquareNavigationLog(mobileSquare, "https://www.bilibili.com/toy/game/"))
        assertFalse(shouldPreserveToySquareNavigationLog("https://evil.example/h5/btoy/square/", mobileSquare))
        assertFalse(shouldPreserveToySquareNavigationLog(mobileSquare, null))
    }

    @Test
    fun touchLoggingDoesNotRequireActiveAndWebViewUrlsToMatch() {
        val activeSquareWithDifferentViewUrl = toySquareTouchScope(
            "https://www.bilibili.com/h5/btoy/square/",
            "https://www.bilibili.com/h5/btoy/square/?tab=all",
        )
        assertTrue(activeSquareWithDifferentViewUrl.shouldRecord)
        assertFalse(activeSquareWithDifferentViewUrl.urlsMatch)
        assertFalse(activeSquareWithDifferentViewUrl.canReadSnapshot)

        val viewStillShowsSquareWhileActiveUrlChanged = toySquareTouchScope(
            "https://www.bilibili.com/video/",
            "https://www.bilibili.com/h5/btoy/square/",
        )
        assertTrue(viewStillShowsSquareWhileActiveUrlChanged.shouldRecord)
        assertFalse(viewStillShowsSquareWhileActiveUrlChanged.canReadSnapshot)

        val currentSquarePage = toySquareTouchScope(
            "https://www.bilibili.com/h5/btoy/square/",
            "https://www.bilibili.com/h5/btoy/square/",
        )
        assertTrue(currentSquarePage.shouldRecord)
        assertTrue(currentSquarePage.canReadSnapshot)

        val unrelatedPages = toySquareTouchScope(
            "https://www.bilibili.com/video/",
            "https://www.bilibili.com/toy/game/",
        )
        assertFalse(unrelatedPages.shouldRecord)
    }

    @Test
    fun nonHttpSchemeDiagnosticsExposeOnlyFixedCategories() {
        assertEquals(
            "bilibili-toy-detail",
            toySquareNonHttpSchemeCategory("bilibili", "toy", "/detail/slug?secret=value"),
        )
        assertEquals("bilibili-other", toySquareNonHttpSchemeCategory("bilibili", "browser", "/close"))
        assertEquals("intent", toySquareNonHttpSchemeCategory("intent", "private.example", "/secret"))
        assertEquals("other", toySquareNonHttpSchemeCategory("custom-secret", "private.example", "/secret"))
    }
}
