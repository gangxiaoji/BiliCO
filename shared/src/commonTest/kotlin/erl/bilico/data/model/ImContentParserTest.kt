package erl.bilico.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ImContentParserTest {
    private val videoPayload = """{"title":"吃烧烤","times":152,"cover":"http://i0.hdslb.com/bfs/archive/cover.jpg","bvid":"BV1abC123456"}"""

    @Test
    fun parsesVideoShareCardAndUpgradesCoverToHttps() {
        val card = ImContentParser.parseSharedVideo(videoPayload)

        assertNotNull(card)
        assertEquals("吃烧烤", card.title)
        assertEquals("https://i0.hdslb.com/bfs/archive/cover.jpg", card.coverUrl)
        assertEquals("BV1abC123456", card.bvid)
    }

    @Test
    fun rendersHumanReadablePreviewEvenWhenSessionTypeDiffers() {
        assertEquals("视频分享：吃烧烤", ImContentParser.parse(videoPayload, msgType = 1, preview = true))
        assertEquals("视频分享：吃烧烤", ImContentParser.parse(videoPayload, msgType = 7, preview = true))
        assertEquals("吃烧烤", ImContentParser.parse(videoPayload, msgType = 7))
    }

    @Test
    fun extractsBvidFromShareUrlWhenExplicitBvidIsMissing() {
        val payload = """{"title":"测试视频","times":152,"cover":"//i0.hdslb.com/cover.jpg","jump_url":"https://www.bilibili.com/video/BV1abC123456/"}"""

        val card = ImContentParser.parseSharedVideo(payload)

        assertNotNull(card)
        assertEquals("https://i0.hdslb.com/cover.jpg", card.coverUrl)
        assertEquals("BV1abC123456", card.bvid)
    }

    @Test
    fun parsesTypeSevenVideoCardWhenChatPayloadOmitsMarkerFields() {
        val payload = """{"title":"吃烧烤","cover":"http://i0.hdslb.com/cover.jpg"}"""

        val card = ImContentParser.parseSharedVideo(payload, msgType = 7)

        assertNotNull(card)
        assertEquals("吃烧烤", card.title)
        assertEquals("https://i0.hdslb.com/cover.jpg", card.coverUrl)
        assertNull(ImContentParser.parseSharedVideo(payload))
        assertEquals("视频分享：吃烧烤", ImContentParser.parse(payload, msgType = 7, preview = true))
    }

    @Test
    fun unwrapsNestedJsonStringForTypeSevenVideoCard() {
        val payload = """{"content":"{\"title\":\"吃烧烤\",\"cover\":\"http://i0.hdslb.com/cover.jpg\"}"}"""

        val card = ImContentParser.parseSharedVideo(payload, msgType = 7)

        assertNotNull(card)
        assertEquals("吃烧烤", card.title)
        assertEquals("https://i0.hdslb.com/cover.jpg", card.coverUrl)
    }

    @Test
    fun leavesUnknownOrMalformedSharePayloadAsGenericShare() {
        assertNull(ImContentParser.parseSharedVideo("""{"title":"没有封面的内容","times":152}"""))
        assertEquals("[分享了内容]", ImContentParser.parse("not-json", msgType = 7))
        assertEquals("[分享了内容]", ImContentParser.parse("""{"title":"普通卡片"}""", msgType = 7))
    }
}
