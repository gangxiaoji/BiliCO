package erl.bilico.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ImContentParserTest {
    private val videoPayload = """{"title":"吃烧烤","times":152,"cover":"http://i0.hdslb.com/bfs/archive/cover.jpg","bvid":"BV1abC123456"}"""
    private val standardVideoSharePayload = """{"author":"作者","headline":"","id":246551172,"source":5,"thumb":"http://i0.hdslb.com/bfs/archive/cover.jpg","title":"分享视频","bvid":"BV16v411e7CW"}"""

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
    fun parsesStandardVideoShareUsingThumbAndSourceFields() {
        val card = ImContentParser.parseSharedVideo(standardVideoSharePayload)

        assertNotNull(card)
        assertEquals("分享视频", card.title)
        assertEquals("https://i0.hdslb.com/bfs/archive/cover.jpg", card.coverUrl)
        assertEquals("BV16v411e7CW", card.bvid)
        assertEquals("视频分享：分享视频", ImContentParser.parse(standardVideoSharePayload, msgType = 7, preview = true))
    }

    @Test
    fun usesAidFromStandardShareIdWhenBvidIsMissing() {
        val payload = """{"source":5,"id":246551172,"thumb":"http://i0.hdslb.com/cover.jpg","title":"无 BV 号视频"}"""

        val card = ImContentParser.parseSharedVideo(payload)

        assertNotNull(card)
        assertEquals("", card.bvid)
        assertEquals(246551172L, card.aid)
        assertEquals("av246551172", card.openTarget)
    }

    @Test
    fun usesShareUrlWhenBvidAndAidAreMissing() {
        val payload = """{"source":5,"title":"链接视频","thumb":"http://i0.hdslb.com/cover.jpg","url":"https://www.bilibili.com/video/av246551172/"}"""

        val card = ImContentParser.parseSharedVideo(payload)

        assertNotNull(card)
        assertEquals("https://www.bilibili.com/video/av246551172/", card.openTarget)
    }

    @Test
    fun unwrapsNestedJsonStringWithStandardThumbField() {
        val payload = """{"content":"{\"source\":5,\"title\":\"吃烧烤\",\"thumb\":\"http://i0.hdslb.com/cover.jpg\",\"bvid\":\"BV1abC123456\"}"}"""

        val card = ImContentParser.parseSharedVideo(payload)

        assertNotNull(card)
        assertEquals("吃烧烤", card.title)
        assertEquals("https://i0.hdslb.com/cover.jpg", card.coverUrl)
    }

    @Test
    fun doesNotTreatNonVideoShareWithThumbAsVideo() {
        val payload = """{"source":10,"title":"相册分享","thumb":"http://i0.hdslb.com/album.jpg"}"""

        assertNull(ImContentParser.parseSharedVideo(payload))
        assertEquals("[分享了内容]", ImContentParser.parse(payload, msgType = 7))
    }

    @Test
    fun leavesUnknownOrMalformedSharePayloadAsGenericShare() {
        assertNull(ImContentParser.parseSharedVideo("""{"title":"没有封面的内容","times":152}"""))
        assertEquals("[分享了内容]", ImContentParser.parse("not-json", msgType = 7))
        assertEquals("[分享了内容]", ImContentParser.parse("""{"title":"普通卡片"}""", msgType = 7))
    }
}
