package erl.bilico.data.repository

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class ToyRepositoryTest {
    @Test
    fun parsesVerifiedToyListFieldsAndPagination() {
        val page = parseToyListPage(
            jsonObject(
                """
                {
                  "list": [
                    {
                      "id": 44557568041984,
                      "title": "宇宙无敌超级霹雳咒术回战",
                      "poster_url": "https://i0.hdslb.com/bfs/static/toy/app/demo/poster.jpg",
                      "url": "https://www.bilibili.com/toy/demo/index.html",
                      "user_info": {"name": "超绝可爱无邪酱"},
                      "play_count": 12819764
                    }
                  ],
                  "pn": 1,
                  "ps": 20,
                  "total": 21
                }
                """,
            ),
            requestedPage = 1,
        )

        assertEquals(
            ToyEntry(
                id = 44557568041984L,
                title = "宇宙无敌超级霹雳咒术回战",
                posterUrl = "https://i0.hdslb.com/bfs/static/toy/app/demo/poster.jpg",
                url = "https://www.bilibili.com/toy/demo/index.html",
                author = "超绝可爱无邪酱",
                playCount = 12819764L,
            ),
            page.items.single(),
        )
        assertTrue(page.hasMore)
    }

    @Test
    fun reportsNoMoreWhenCurrentPageReachesTotal() {
        val page = parseToyListPage(
            jsonObject(
                """
                {
                  "list": [],
                  "pn": 2,
                  "ps": 20,
                  "total": 40
                }
                """,
            ),
            requestedPage = 2,
        )

        assertTrue(page.items.isEmpty())
        assertFalse(page.hasMore)
    }

    @Test
    fun rejectsResponseForDifferentPageThanRequested() {
        assertFailsWith<IllegalArgumentException> {
            parseToyListPage(
                jsonObject(
                    """
                    {
                      "list": [],
                      "pn": 2,
                      "ps": 20,
                      "total": 100
                    }
                    """,
                ),
                requestedPage = 1,
            )
        }
    }

    @Test
    fun rejectsUnexpectedHistoryWrapperInsteadOfReturningAnEmptyPage() {
        val error = assertFailsWith<IllegalStateException> {
            parseToyListPage(
                jsonObject(
                    """
                    {
                      "list": [{"toy": {"id": 11, "title": "wrapped"}}],
                      "pn": 1,
                      "ps": 20,
                      "total": 1
                    }
                    """,
                ),
                requestedPage = 1,
            )
        }
        assertTrue(error.message.orEmpty().contains("作者信息"))
    }

    @Test
    fun rejectsInvalidIdsAndUntrustedOrInsecureUrls() {
        val badId = toyPageItem(id = 0, url = "https://www.bilibili.com/toy/demo/index.html")
        assertFailsWith<IllegalArgumentException> {
            parseToyListPage(pageWith(badId), requestedPage = 1)
        }

        val untrustedToyLink = toyPageItem(url = "https://www.bilibili.com.evil.example/toy/demo/index.html")
        assertFailsWith<IllegalArgumentException> {
            parseToyListPage(pageWith(untrustedToyLink), requestedPage = 1)
        }

        val insecurePoster = toyPageItem(posterUrl = "http://i0.hdslb.com/bfs/toy/poster.jpg")
        assertFailsWith<IllegalArgumentException> {
            parseToyListPage(pageWith(insecurePoster), requestedPage = 1)
        }

        val shortLinkHost = toyPageItem(url = "https://b23.tv/demo")
        assertFailsWith<IllegalArgumentException> {
            parseToyListPage(pageWith(shortLinkHost), requestedPage = 1)
        }
    }

    @Test
    fun rejectsBilibiliUrlOutsideToyPathPrefix() {
        val item = toyPageItem(url = "https://www.bilibili.com/video/BV1xx411c7mD")
        assertFailsWith<IllegalArgumentException> {
            parseToyListPage(pageWith(item), requestedPage = 1)
        }
    }

    @Test
    fun parsesFavoriteStateOnlyFromExplicitBoolean() {
        assertTrue(
            parseToyFavoriteState(
                jsonObject("""{"code":0,"data":{"user_action":{"favorite":true}}}"""),
            ),
        )
        assertFalse(
            parseToyFavoriteState(
                jsonObject("""{"code":0,"data":{"user_action":{"favorite":false}}}"""),
            ),
        )
    }

    @Test
    fun preservesApiErrorsAndRejectsMissingFavoriteState() {
        val notLoggedIn = assertFailsWith<IllegalStateException> {
            parseToyFavoriteState(jsonObject("""{"code":-101,"message":"未登录"}"""))
        }
        assertEquals("未登录", notLoggedIn.message)

        assertFailsWith<IllegalStateException> {
            parseToyFavoriteState(jsonObject("""{"code":0,"data":{"user_action":{}}}"""))
        }
    }

    private fun jsonObject(raw: String): JsonObject =
        Json.parseToJsonElement(raw) as JsonObject

    private fun pageWith(item: String): kotlinx.serialization.json.JsonElement =
        Json.parseToJsonElement(
            """{"list":[$item],"pn":1,"ps":20,"total":1}""",
        )

    private fun toyPageItem(
        id: Long = 10L,
        url: String = "https://www.bilibili.com/toy/demo/index.html",
        posterUrl: String = "https://i0.hdslb.com/bfs/static/toy/app/demo/poster.jpg",
    ): String =
        """{"id":$id,"title":"Toy","poster_url":"$posterUrl","url":"$url","user_info":{"name":"作者"},"play_count":0}"""
}
