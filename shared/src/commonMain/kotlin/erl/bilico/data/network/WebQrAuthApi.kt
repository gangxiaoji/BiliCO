package erl.bilico.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.DEFAULT_PORT
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.URLProtocol
import io.ktor.http.encodedPath
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

private const val WEB_QR_PASSPORT_BASE = "https://passport.bilibili.com"
private const val WEB_QR_REFERER = "https://passport.bilibili.com/h5-app/passport/login/scan"
private const val WEB_QR_USER_AGENT =
    "Mozilla/5.0 BiliDroid/8.43.0 (bbcallen@gmail.com) os/android model/android " +
        "mobi_app/android build/8430300 channel/master osVer/15 network/2"

interface WebQrAuthApi {
    suspend fun loadScene(qrcodeKey: String, credentials: WebQrAuthCredentials): WebQrAuthScene

    suspend fun confirm(
        qrcodeKey: String,
        credentials: WebQrAuthCredentials,
        transient: Boolean,
        environmentKey: String?,
    )
}

class WebQrAuthException(
    val code: Int,
    val requestStage: WebQrAuthRequestStage? = null,
) : Exception(safeWebQrAuthErrorMessage(code, requestStage))

internal class WebQrAuthApiImpl(
    private val http: HttpClient,
) : WebQrAuthApi {
    override suspend fun loadScene(
        qrcodeKey: String,
        credentials: WebQrAuthCredentials,
    ): WebQrAuthScene {
        requireValidKey(qrcodeKey)
        val signed = signedParams(credentials, mapOf("qrcode_key" to qrcodeKey))
        val checkResponse = http.get("$WEB_QR_PASSPORT_BASE/x/passport-login/web/qrcode/check") {
            signed.forEach { (key, value) -> parameter(key, value) }
            authHeaders(credentials)
        }
        ensureSafeResponse(
            checkResponse,
            "/x/passport-login/web/qrcode/check",
            WebQrAuthRequestStage.CHECK,
        )
        val checkBody = checkResponse.body<WebQrAuthBaseResponse>()
        if (checkBody.code != 0) throw WebQrAuthException(checkBody.code, WebQrAuthRequestStage.CHECK)

        val sceneResponse = http.get("$WEB_QR_PASSPORT_BASE/x/passport-login/web/qrcode/scene") {
            signed.forEach { (key, value) -> parameter(key, value) }
            authHeaders(credentials)
        }
        ensureSafeResponse(
            sceneResponse,
            "/x/passport-login/web/qrcode/scene",
            WebQrAuthRequestStage.SCENE,
        )
        val response = sceneResponse.body<WebQrAuthSceneResponse>()
        if (response.code != 0) throw WebQrAuthException(response.code, WebQrAuthRequestStage.SCENE)
        return response.data?.toScene() ?: throw WebQrAuthException(
            Int.MIN_VALUE,
            WebQrAuthRequestStage.SCENE,
        )
    }

    override suspend fun confirm(
        qrcodeKey: String,
        credentials: WebQrAuthCredentials,
        transient: Boolean,
        environmentKey: String?,
    ) {
        requireValidKey(qrcodeKey)
        val fields = signedParams(
            credentials,
            buildMap {
                put("qrcode_key", qrcodeKey)
                put("transient", transient.toString())
                put("env_key", environmentKey?.takeIf { it.isNotBlank() }.orEmpty())
                put("verify_code", "")
                put("verify_key", "")
                put("verify_type", "verify_tel")
            },
        )
        val response = http.submitForm(
            url = "$WEB_QR_PASSPORT_BASE/x/passport-login/web/qrcode/confirm",
            formParameters = Parameters.build {
                fields.forEach { (key, value) -> append(key, value) }
            },
        ) {
            authHeaders(credentials)
        }
        ensureSafeResponse(
            response,
            "/x/passport-login/web/qrcode/confirm",
            WebQrAuthRequestStage.CONFIRM,
        )
        val body = response.body<WebQrAuthBaseResponse>()
        if (body.code != 0) throw WebQrAuthException(body.code, WebQrAuthRequestStage.CONFIRM)
    }

    private fun requireValidKey(key: String) {
        if (!Regex("[A-Za-z0-9_-]{32}").matches(key)) {
            throw WebQrAuthException(Int.MIN_VALUE)
        }
    }

    private fun signedParams(
        credentials: WebQrAuthCredentials,
        extra: Map<String, String>,
    ): Map<String, String> {
        val base = mapOf(
            "access_key" to credentials.appAccessToken,
            "build" to "8430300",
            "csrf" to credentials.csrf,
            "disable_rcmd" to "0",
            "mobi_app" to "android",
            "platform" to "android",
            "statistics" to "{\"appId\":1,\"platform\":3,\"version\":\"8.43.0\",\"abtest\":\"\"}",
        ) + extra
        return AppSignUtils.signForAndroidQrLogin(base)
    }

    private fun HttpRequestBuilder.authHeaders(credentials: WebQrAuthCredentials) {
        header(HttpHeaders.UserAgent, WEB_QR_USER_AGENT)
        header(HttpHeaders.Origin, "https://passport.bilibili.com")
        header(HttpHeaders.Referrer, "$WEB_QR_REFERER/")
        header("app-key", "android64")
        header("env", "prod")
        header("buvid", credentials.buvid)
    }

    private fun ensureSafeResponse(
        response: HttpResponse,
        expectedPath: String,
        requestStage: WebQrAuthRequestStage,
    ) {
        val url = response.request.url
        val effectivePort = if (url.port == DEFAULT_PORT) url.protocol.defaultPort else url.port
        val allowed = isAllowedWebQrAuthEndpoint(
            scheme = url.protocol.name,
            host = url.host.lowercase(),
            effectivePort = effectivePort,
            path = url.encodedPath,
        )
        if (!allowed || !response.status.isSuccess() || url.encodedPath != expectedPath) {
            throw WebQrAuthException(Int.MIN_VALUE, requestStage)
        }
    }
}

@Serializable
internal data class WebQrAuthBaseResponse(
    val code: Int = Int.MIN_VALUE,
    val message: String = "",
)

@Serializable
internal data class WebQrAuthSceneResponse(
    val code: Int = Int.MIN_VALUE,
    val message: String = "",
    val data: WebQrAuthScenePayload? = null,
)

@Serializable
internal data class WebQrAuthScenePayload(
    val app: WebQrAuthTargetPayload? = null,
    @SerialName("transient") val transientFlag: JsonElement? = null,
    @SerialName("obtain_env") val requiresEnvironmentFlag: JsonElement? = null,
    @SerialName("env_show_list") val environments: List<WebQrAuthEnvironmentPayload> = emptyList(),
    @SerialName("location_diff") val locationDiffersFlag: JsonElement? = null,
    @SerialName("qrcode_location") val location: String? = null,
    @SerialName("verify_tel") val requiresPhoneVerificationFlag: JsonElement? = null,
) {
    fun toScene(): WebQrAuthScene {
        val transientAllowed = transientFlag.toSafeBoolean(missingValue = false, malformedValue = false)
        val requiresEnvironment = requiresEnvironmentFlag.toSafeBoolean(missingValue = false, malformedValue = true)
        val locationDiffers = locationDiffersFlag.toSafeBoolean(missingValue = false, malformedValue = true)
        val requiresPhoneVerification = requiresPhoneVerificationFlag.toSafeBoolean(
            missingValue = false,
            malformedValue = true,
        )
        val choices = environments.mapNotNull { environment ->
            val key = environment.key?.trim()?.takeIf { Regex("[A-Za-z0-9_-]{1,64}").matches(it) }
                ?: return@mapNotNull null
            val description = environment.description?.sceneText(160)?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            WebQrAuthEnvironment(key = key, description = description)
        }
        if (requiresEnvironment && choices.isEmpty()) {
            throw WebQrAuthException(Int.MIN_VALUE, WebQrAuthRequestStage.SCENE)
        }
        val title = app?.title?.takeIf { it.isNotBlank() }
            ?: app?.name?.takeIf { it.isNotBlank() }
            ?: "哔哩哔哩网页端"
        val description = app?.description?.takeIf { it.isNotBlank() }
            ?: app?.desc?.takeIf { it.isNotBlank() }
        return WebQrAuthScene(
            targetTitle = title.sceneText(160).ifBlank { "哔哩哔哩网页端" },
            targetDescription = description?.sceneText(300)?.takeIf { it.isNotBlank() },
            allowTransient = transientAllowed,
            requiresEnvironment = requiresEnvironment,
            environments = choices,
            locationDiffers = locationDiffers,
            location = location?.sceneText(200)?.takeIf { it.isNotBlank() },
            requiresPhoneVerification = requiresPhoneVerification,
        )
    }
}

private fun JsonElement?.toSafeBoolean(missingValue: Boolean, malformedValue: Boolean): Boolean {
    if (this == null || this is JsonNull) return missingValue
    val primitive = this as? JsonPrimitive ?: return malformedValue
    primitive.booleanOrNull?.let { return it }
    return when (primitive.content.trim().lowercase()) {
        "1", "true", "yes" -> true
        "0", "false", "no" -> false
        else -> malformedValue
    }
}

private fun String.sceneText(maxLength: Int): String =
    replace(Regex("[\\r\\n\\t]+"), " ")
        .filter { it.code >= 0x20 && it.code != 0x7f }
        .replace(Regex(" {2,}"), " ")
        .trim()
        .take(maxLength)

@Serializable
internal data class WebQrAuthTargetPayload(
    val title: String? = null,
    val name: String? = null,
    val description: String? = null,
    val desc: String? = null,
)

@Serializable
internal data class WebQrAuthEnvironmentPayload(
    @SerialName("env_key") val key: String? = null,
    @SerialName("env_desc") val description: String? = null,
)

data class WebQrAuthScene(
    val targetTitle: String,
    val targetDescription: String?,
    val allowTransient: Boolean,
    val requiresEnvironment: Boolean,
    val environments: List<WebQrAuthEnvironment>,
    val locationDiffers: Boolean,
    val location: String?,
    val requiresPhoneVerification: Boolean,
)

data class WebQrAuthEnvironment(
    val key: String,
    val description: String,
)
