package erl.bilico.data.repository

import erl.bilico.data.network.BiliClient
import erl.bilico.data.session.SessionRepository
import erl.bilico.platform.ioDispatcher
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Parameters
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.formUrlEncode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Toy 广场顶部的三个原生数据源。 */
enum class ToyTab { STORE, FAVORITES, HISTORY }

data class ToyEntry(
    val id: Long,
    val title: String,
    val posterUrl: String,
    val url: String,
    val author: String,
    val playCount: Long,
)

data class ToyPage(val items: List<ToyEntry>, val hasMore: Boolean)

class ToyRepository(
    private val client: BiliClient,
    private val session: SessionRepository,
) {
    suspend fun load(
        tab: ToyTab,
        page: Int,
        category: String = "ALL",
        query: String = "",
    ): Result<ToyPage> = result {
        require(page >= 1) { "页码无效" }
        val params = linkedMapOf("pn" to page.toString(), "ps" to TOY_PAGE_SIZE.toString())
        val path = when (tab) {
            ToyTab.STORE -> {
                val keyword = query.trim()
                if (keyword.isNotEmpty()) {
                    params["keyword"] = keyword
                    "/plaza/search"
                } else {
                    require(category.isNotBlank()) { "Toy 分类不能为空" }
                    params["category"] = category
                    "/plaza/category"
                }
            }
            // 官方 H5 的收藏列表及已玩列表均按 pn/ps 请求；不添加不稳定的 sort 参数。
            ToyTab.FAVORITES -> "/favorite/mine"
            ToyTab.HISTORY -> "/plaza/my/visited"
        }
        val root = getObject(path, params)
        val data = root.requireSuccessfulData()
        parseToyListPage(data, page)
    }

    suspend fun favoriteState(id: Long): Result<Boolean> = result {
        requireValidToyId(id)
        val root = getObject("/detail", mapOf("id" to id.toString()))
        parseToyFavoriteState(root)
    }

    suspend fun setFavorite(id: Long, favorite: Boolean): Result<Unit> = result {
        requireValidToyId(id)
        val csrf = session.csrf()
        check(session.isLoggedIn() && csrf.isNotBlank()) { "登录后可用" }

        val action = if (favorite) "add" else "del"
        val response = client.http.post("$TOY_API_BASE/favorite/$action") {
            contentType(ContentType.Application.FormUrlEncoded)
            setBody(
                Parameters.build {
                    append("toy_id", id.toString())
                    append("csrf", csrf)
                }.formUrlEncode(),
            )
        }
        if (!response.status.isSuccess()) {
            error("Toy 收藏请求失败（HTTP ${response.status.value}）")
        }
        response.bodyAsText().parseToyEnvelope().requireSuccessfulCode()
        Unit
    }

    private suspend fun getObject(path: String, query: Map<String, String>): JsonObject {
        val response = client.http.get("$TOY_API_BASE$path") {
            url {
                query.forEach { (name, value) -> parameters.append(name, value) }
            }
        }
        if (!response.status.isSuccess()) {
            error("Toy 数据请求失败（HTTP ${response.status.value}）")
        }
        return response.bodyAsText().parseToyEnvelope()
    }

    private suspend fun <T> result(block: suspend () -> T): Result<T> = withContext(ioDispatcher) {
        try {
            Result.success(block())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    private companion object {
        const val TOY_API_BASE = "https://api.bilibili.com/x/toy"
        const val TOY_PAGE_SIZE = 20
    }
}

/**
 * 解析官方 H5/广场接口共同使用的 data={list,pn,ps,total} 结构。
 * 严格校验列表项：异常字段或未知历史包装结构不会被伪装成空列表。
 */
internal fun parseToyListPage(data: JsonElement, requestedPage: Int): ToyPage {
    require(requestedPage >= 1) { "页码无效" }
    val page = data as? JsonObject ?: error("Toy 列表响应格式无效")
    val list = page["list"] as? JsonArray ?: error("Toy 列表响应缺少 list")
    val pn = page.requiredLong("pn").also {
        require(it in 1..Int.MAX_VALUE.toLong()) { "Toy 页码无效" }
    }
    require(pn == requestedPage.toLong()) { "Toy 响应页码与请求不匹配" }
    val ps = page.requiredLong("ps").also {
        require(it in 1..MAX_TOY_PAGE_SIZE.toLong()) { "Toy 分页大小无效" }
    }
    val total = page.requiredLong("total").also { require(it >= 0L) { "Toy 总数无效" } }
    val entries = list.map { element ->
        val item = element as? JsonObject ?: error("Toy 列表项格式无效")
        val author = (item["user_info"] as? JsonObject)
            ?.requiredString("name")
            ?: error("Toy 作者信息缺失")
        ToyEntry(
            id = item.requiredLong("id").also(::requireValidToyId),
            title = item.requiredString("title"),
            posterUrl = item.requiredString("poster_url").also(::requireSafePosterUrl),
            url = item.requiredString("url").also(::requireSafeToyUrl),
            author = author,
            playCount = item.requiredLong("play_count").also { require(it >= 0L) { "Toy 播放数无效" } },
        )
    }
    return ToyPage(
        items = entries,
        hasMore = pn * ps < total,
    )
}

internal fun parseToyFavoriteState(root: JsonObject): Boolean {
    val data = root.requireSuccessfulData()
    val userAction = data["user_action"] as? JsonObject
        ?: error("Toy 详情缺少收藏状态")
    return userAction.requiredBoolean("favorite")
}

private fun String.parseToyEnvelope(): JsonObject {
    val parsed = try {
        BiliClient.json.parseToJsonElement(this)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        error("Toy 服务返回无效 JSON")
    }
    return parsed as? JsonObject ?: error("Toy 服务返回格式无效")
}

private fun JsonObject.requireSuccessfulData(): JsonObject {
    requireSuccessfulCode()
    return this["data"] as? JsonObject ?: error("Toy 服务缺少 data")
}

private fun JsonObject.requireSuccessfulCode() {
    val code = this["code"]?.let { element ->
        (element as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
    } ?: error("Toy 服务缺少响应码")
    if (code != 0) {
        val message = (this["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        error(message.ifBlank { "Toy 请求失败($code)" })
    }
}

private fun JsonObject.requiredString(key: String): String {
    val primitive = this[key] as? JsonPrimitive ?: error("Toy 响应缺少 $key")
    val value = primitive.contentOrNull?.takeIf { primitive.isString && it.isNotBlank() }
        ?: error("Toy 响应中的 $key 无效")
    return value
}

private fun JsonObject.requiredLong(key: String): Long {
    val primitive = this[key] as? JsonPrimitive ?: error("Toy 响应缺少 $key")
    return primitive.contentOrNull?.toLongOrNull() ?: error("Toy 响应中的 $key 无效")
}

private fun JsonObject.requiredBoolean(key: String): Boolean {
    val primitive = this[key] as? JsonPrimitive ?: error("Toy 响应缺少 $key")
    require(!primitive.isString) { "Toy 响应中的 $key 无效" }
    return when (primitive.contentOrNull) {
        "true" -> true
        "false" -> false
        else -> error("Toy 响应中的 $key 无效")
    }
}

private fun requireValidToyId(id: Long) {
    require(id > 0L) { "无效 Toy ID" }
}

private fun requireSafeToyUrl(value: String) {
    val parsed = parseHttpsUrl(value)
    val host = parsed.host.lowercase()
    require(host == "www.bilibili.com") {
        "Toy 链接域名不受支持"
    }
    val path = parsed.encodedPath.lowercase()
    require(path.startsWith("/toy/") && '\\' !in path &&
        !path.contains("%2e") && !path.contains("%2f") && !path.contains("%5c") &&
        !path.contains("%25") && path.split('/').none { it == "." || it == ".." }) {
        "Toy 链接路径不受支持"
    }
}

private fun requireSafePosterUrl(value: String) {
    val parsed = parseHttpsUrl(value)
    val host = parsed.host.lowercase()
    require(
        host == "hdslb.com" || host.endsWith(".hdslb.com") ||
            host == "biliimg.com" || host.endsWith(".biliimg.com"),
    ) { "Toy 封面域名不受支持" }
}

private fun parseHttpsUrl(value: String): Url {
    val authority = value.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#')
    require(authority.isNotBlank() && '@' !in authority) { "Toy URL 格式无效" }
    val parsed = try {
        Url(value)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        error("Toy URL 格式无效")
    }
    require(
        parsed.protocol == URLProtocol.HTTPS &&
            parsed.port == URLProtocol.HTTPS.defaultPort &&
            parsed.host.isNotBlank(),
    ) { "Toy URL 必须使用 HTTPS" }
    return parsed
}

private const val MAX_TOY_PAGE_SIZE = 1_000
