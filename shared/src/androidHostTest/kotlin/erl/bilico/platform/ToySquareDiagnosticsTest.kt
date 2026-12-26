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
