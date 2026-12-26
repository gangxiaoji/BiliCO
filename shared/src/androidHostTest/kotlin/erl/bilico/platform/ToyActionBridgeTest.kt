package erl.bilico.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ToyActionBridgeTest {
    private val expectedToken = "toy-page-random-token-for-test"
    private val toyPageUrl = "https://www.bilibili.com/toy/hexroguelike/index.html"

    @Test
    fun validTokenAllowsOnlyValidatedVideoAndAuthorActions() {
        assertEquals(
            ToyActionRequest.Video("BV1abCDef123"),
            parseToyActionBridgeRequest(
                raw = """{"event":"native-action","action":"video","bvid":"BV1abCDef123"}""",
                expectedToken = expectedToken,
                suppliedToken = expectedToken,
                currentPageUrl = toyPageUrl,
            ),
        )
        assertEquals(
            ToyActionRequest.Author(123456L),
            parseToyActionBridgeRequest(
                raw = """{"event":"native-action","action":"author","mid":123456}""",
                expectedToken = expectedToken,
                suppliedToken = expectedToken,
                currentPageUrl = toyPageUrl,
            ),
        )
    }

    @Test
    fun bridgeRejectsMissingOrMismatchedTokens() {
        val video = """{"event":"native-action","action":"video","bvid":"BV1abCDef123"}"""
        assertNull(parseToyActionBridgeRequest(video, expectedToken, "", toyPageUrl))
        assertNull(parseToyActionBridgeRequest(video, expectedToken, "different-token", toyPageUrl))
        assertNull(parseToyActionBridgeRequest(video, "", "", toyPageUrl))
    }

    @Test
    fun bridgeRejectsNonToyPagesMalformedPayloadsAndInvalidActionValues() {
        assertNull(
            parseToyActionBridgeRequest(
                raw = """{"event":"native-action","action":"video","bvid":"BV1abCDef123"}""",
                expectedToken = expectedToken,
                suppliedToken = expectedToken,
                currentPageUrl = "https://www.bilibili.com/video/BV1abCDef123",
            ),
        )
        assertNull(
            parseToyActionBridgeRequest(
                raw = """{"event":"native-action","action":"video","bvid":"BV1abCDef123"}""",
                expectedToken = expectedToken,
                suppliedToken = expectedToken,
                currentPageUrl = "https://www.bilibili.com/h5/btoy/square/",
            ),
        )
        assertNull(
            parseToyActionBridgeRequest(
                raw = "not-json",
                expectedToken = expectedToken,
                suppliedToken = expectedToken,
                currentPageUrl = toyPageUrl,
            ),
        )
        assertNull(
            parseToyActionBridgeRequest(
                raw = """{"event":"native-action","action":"video","bvid":"BV1short"}""",
                expectedToken = expectedToken,
                suppliedToken = expectedToken,
                currentPageUrl = toyPageUrl,
            ),
        )
        assertNull(
            parseToyActionBridgeRequest(
                raw = """{"event":"native-action","action":"author","mid":0}""",
                expectedToken = expectedToken,
                suppliedToken = expectedToken,
                currentPageUrl = toyPageUrl,
            ),
        )
        assertNull(
            parseToyActionBridgeRequest(
                raw = """{"event":"other","action":"video","bvid":"BV1abCDef123"}""",
                expectedToken = expectedToken,
                suppliedToken = expectedToken,
                currentPageUrl = toyPageUrl,
            ),
        )
    }

    @Test
    fun consoleForgedActionIsClassifiedForRejectionAndHasNoBridgeToken() {
        val forgedConsolePayload = """{"event":"native-action","action":"video","bvid":"BV1abCDef123"}"""
        assertEquals("video", toyActionConsoleLogName(forgedConsolePayload))
        assertNull(parseToyActionBridgeRequest(forgedConsolePayload, expectedToken, "", toyPageUrl))
        assertNull(toyActionConsoleLogName("""{"event":"native-action-dispatch","action":"video"}"""))
    }
}
