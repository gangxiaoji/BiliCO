package erl.bilico.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToySquarePopupPolicyTest {
    private val square = "https://www.bilibili.com/btoy/square/"
    private val mobileSquare = "https://www.bilibili.com/h5/btoy/square/"
    private val game = "https://www.bilibili.com/toy/shencai-zhuxing/index.html?spm_id_from=square"

    @Test
    fun userGestureOnOfficialSquareMayOpenCanonicalToy() {
        assertTrue(ToySquarePopupPolicy.isSquarePage(square))
        assertFalse(ToySquarePopupPolicy.isSquarePage(game))
        assertTrue(ToySquarePopupPolicy.canCreate(square, isDialog = false, isUserGesture = true))
        assertTrue(ToySquarePopupPolicy.canCreate("https://www.bilibili.com/btoy/square?tab=all", false, true))
        assertTrue(ToySquarePopupPolicy.canNavigate(square, game))
        assertTrue(ToySquarePopupPolicy.canNavigate(square, "https://www.bilibili.com/toy/hexroguelike/index.html#play"))
        assertTrue(ToySquarePopupPolicy.isSquarePage(mobileSquare))
        assertTrue(ToySquarePopupPolicy.canCreate("${mobileSquare}recommend?tab=all", false, true))
        assertTrue(ToySquarePopupPolicy.canNavigate(mobileSquare, game))
    }

    @Test
    fun forwardingRequiresCurrentSourceAndMainFrameGet() {
        assertTrue(ToySquarePopupPolicy.shouldForward(square, square, square, game, "GET", true))
        assertFalse(ToySquarePopupPolicy.shouldForward(square, game, square, game, "GET", true))
        assertFalse(ToySquarePopupPolicy.shouldForward(square, square, game, game, "GET", true))
        assertFalse(ToySquarePopupPolicy.shouldForward(square, square, square, game, "POST", true))
        assertFalse(ToySquarePopupPolicy.shouldForward(square, square, square, game, "GET", false))
    }

    @Test
    fun mobileToySchemeResolvesOnlyFromOfficialSquareToCanonicalHttps() {
        assertEquals(
            "https://www.bilibili.com/toy/shencai-zhuxing/index.html?spm_id_from=333.40246",
            ToySquarePopupPolicy.toyUrlForScheme(
                mobileSquare, mobileSquare, "bilibili://toy/detail/shencai-zhuxing?from_spmid=333.40246",
                isMainFrame = true, hasUserGesture = true,
            ),
        )
        assertEquals(
            "https://www.bilibili.com/toy/hexroguelike/index.html",
            ToySquarePopupPolicy.toyUrlForScheme(
                "${mobileSquare}recommend?tab=all", "${mobileSquare}recommend?tab=all",
                "bilibili://toy/detail/hexroguelike", isMainFrame = true, hasUserGesture = true,
            ),
        )
        assertEquals(
            "https://www.bilibili.com/toy/game/index.html",
            ToySquarePopupPolicy.toyUrlForScheme(
                mobileSquare, mobileSquare,
                "bilibili://toy/detail/game?from_spmid=good%26evil&next=https://evil.example",
                isMainFrame = true, hasUserGesture = true,
            ),
        )
        assertEquals(
            "https://www.bilibili.com/toy/game/index.html",
            ToySquarePopupPolicy.toyUrlForScheme(
                mobileSquare, mobileSquare,
                "bilibili://toy/detail/game?from_spmid=first&from_spmid=second",
                isMainFrame = true, hasUserGesture = true,
            ),
        )
        listOf(
            null,
            "https://evil.example/h5/btoy/square/",
            "https://www.bilibili.com/h5/btoy/square-other/",
            "https://www.bilibili.com/toy/game/index.html",
            "https://www.bilibili.com/h5/btoy/square/../evil",
        ).forEach {
            assertNull(
                ToySquarePopupPolicy.toyUrlForScheme(
                    it, it, "bilibili://toy/detail/game", isMainFrame = true, hasUserGesture = true,
                ),
            )
        }
        assertNull(
            ToySquarePopupPolicy.toyUrlForScheme(
                mobileSquare, mobileSquare, "bilibili://toy/detail/game", isMainFrame = false, hasUserGesture = true,
            ),
        )
        assertNull(
            ToySquarePopupPolicy.toyUrlForScheme(
                mobileSquare, mobileSquare, "bilibili://toy/detail/game", isMainFrame = true, hasUserGesture = false,
            ),
        )
        assertNull(
            ToySquarePopupPolicy.toyUrlForScheme(
                mobileSquare, "https://www.bilibili.com/toy/previous/index.html",
                "bilibili://toy/detail/game", isMainFrame = true, hasUserGesture = true,
            ),
        )
        listOf(
            null,
            "bilibili://toy/detail/",
            "bilibili://toy/detail/../evil",
            "bilibili://toy/detail/%2e%2e",
            "bilibili://toy/detail/game%2fother",
            "bilibili://toy/detail/game%255cother",
            "bilibili://toy/detail/game/extra",
            "bilibili://toy.evil/detail/game",
            "bilibili://evil@toy/detail/game",
            "bilibili://toy:123/detail/game",
            "https://toy/detail/game",
            "bilibili://toy/detail/game#fragment",
        ).forEach {
            assertNull(
                ToySquarePopupPolicy.toyUrlForScheme(
                    mobileSquare, mobileSquare, it, isMainFrame = true, hasUserGesture = true,
                ),
                "scheme=$it",
            )
        }
    }

    @Test
    fun blocksScriptedDialogsAndUntrustedSourcePages() {
        assertFalse(ToySquarePopupPolicy.canCreate(square, isDialog = false, isUserGesture = false))
        assertFalse(ToySquarePopupPolicy.canCreate(square, isDialog = true, isUserGesture = true))
        listOf(
            null,
            "toy/path",
            "https:/www.bilibili.com/btoy/square/",
            "//www.bilibili.com/btoy/square/",
            "http://www.bilibili.com/btoy/square/",
            "https://www.bilibili.com.evil.example/btoy/square/",
            "https://evil.example@www.bilibili.com/btoy/square/",
            "https://www.bilibili.com:443/btoy/square/",
            "https://www.bilibili.com/btoy/square-other/",
            "https://www.bilibili.com/btoy/square/../evil",
            "https://www.bilibili.com/btoy/square/%2e%2e/evil",
            "https://www.bilibili.com/h5/btoy/square-other/",
            "https://www.bilibili.com/h5/btoy/square/../evil",
            "https://www.bilibili.com/h5/btoy/square/%2e%2e/evil",
            "https://www.bilibili.com/toy/hexroguelike/index.html",
            "not a url",
        ).forEach { source ->
            assertFalse(ToySquarePopupPolicy.isSquarePage(source), "source=$source")
            assertFalse(ToySquarePopupPolicy.canCreate(source, false, true), "source=$source")
            assertFalse(ToySquarePopupPolicy.canNavigate(source, game), "source=$source")
        }
    }

    @Test
    fun blocksNonToyAndAmbiguousPopupDestinations() {
        listOf(
            null,
            "toy/game/index.html",
            "https:/www.bilibili.com/toy/game/index.html",
            "http://www.bilibili.com/toy/game/index.html",
            "https://www.bilibili.com.evil.example/toy/game/index.html",
            "https://www.bilibili.com@evil.example/toy/game/index.html",
            "https://evil.example@www.bilibili.com/toy/game/index.html",
            "https://www.bilibili.com:443/toy/game/index.html",
            "https://www.bilibili.com/video/BV1abCDef123",
            "https://www.bilibili.com/toy/",
            "https://www.bilibili.com/toy/../video/test",
            "https://www.bilibili.com/toy/%2e%2e/video/test",
            "https://www.bilibili.com/toy/%252e%252e/video/test",
            "https://www.bilibili.com/toy%2fgame/index.html",
            "https://www.bilibili.com/toy/game%5c..%5cvideo",
            "javascript:alert(1)",
            "data:text/html,test",
            "file:///toy/game",
            "intent://toy/game#Intent;end",
            "bilibili://toy/game",
        ).forEach { target ->
            assertFalse(ToySquarePopupPolicy.canNavigate(square, target), "target=$target")
        }
    }
}
