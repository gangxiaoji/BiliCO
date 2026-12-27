package erl.bilico.data.util

import kotlin.test.Test
import kotlin.test.assertEquals

class LiveRoomDescriptionTextTest {
    @Test
    fun decodesEscapedMarkupBeforeRemovingTags() {
        assertEquals(
            "更新完成，晚上 8 点开播！ 谢谢大家观看～",
            Formatters.htmlToPlainText(
                "&lt;p&gt;更新完成，晚上 8 点开播！&lt;/p&gt; &lt;p&gt;谢谢大家观看～&lt;/p&gt;",
            ),
        )
    }

    @Test
    fun removesDoubleEscapedMarkupAndCollapsesWhitespace() {
        assertEquals(
            "欢迎 来到 直播间",
            Formatters.htmlToPlainText("&amp;lt;p&amp;gt;欢迎  来到\n直播间&amp;lt;/p&amp;gt;"),
        )
    }

    @Test
    fun keepsPlainDescriptionTextReadable() {
        assertEquals(
            "今晚 8 点开播 & 欢迎来玩",
            Formatters.htmlToPlainText("今晚  8 点开播 &amp; 欢迎来玩"),
        )
    }
}
