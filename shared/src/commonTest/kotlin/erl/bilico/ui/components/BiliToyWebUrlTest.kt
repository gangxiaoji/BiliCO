package erl.bilico.ui.components

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BiliToyWebUrlTest {
    @Test
    fun acceptsToyPagesOnTheCanonicalBilibiliHost() {
        assertTrue(isBiliToyWebUrl("https://www.bilibili.com/toy/preview/preview_FbhZdb7A/index.html"))
        assertTrue(isBiliToyWebUrl("https://www.bilibili.com/toy/example/index.html?from=share"))
        assertTrue(isBiliToyWebUrl("https://www.bilibili.com/toy"))
    }

    @Test
    fun rejectsLookalikeHostsAndNonToyPaths() {
        assertFalse(isBiliToyWebUrl("http://www.bilibili.com/toy/example/index.html"))
        assertFalse(isBiliToyWebUrl("https://evil.example/toy/example/index.html"))
        assertFalse(isBiliToyWebUrl("https://www.bilibili.com.evil.example/toy/example/index.html"))
        assertFalse(isBiliToyWebUrl("https://www.bilibili.com@evil.example/toy/example/index.html"))
        assertFalse(isBiliToyWebUrl("https://www.bilibili.com:443/toy/example/index.html"))
        assertFalse(isBiliToyWebUrl("https://www.bilibili.com/opus/123"))
        assertFalse(isBiliToyWebUrl("https://www.bilibili.com/toyshop/example"))
        assertFalse(isBiliToyWebUrl("javascript:https://www.bilibili.com/toy/example"))
    }
}
