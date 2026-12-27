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
private const val WEB_QR_REFERER = "https://account.bilibili.com/h5/account-h5/auth/scan-web"
private const val WEB_QR_USER_AGENT =
    "Mozilla/5.0 BiliDroid/2.0.1 (bbcallen@gmail.com) os/android model/android_hd " +
        "mobi_app/android_hd build/2001100 channel/master innerVer/2001100 osVer/15 network/2"

interface WebQrAuthApi {
    suspend fun loadScene(qrcodeKey: String, credentials: WebQrAuthCredentials): WebQrAuthScene

    suspend fun confirm(
        qrcodeKey: String,
        credentials: WebQrAuthCredentials,
        transient: Boolean,
        environmentKey: String?,
    )
}

class WebQrAuthException(val code: Int) : Exception(safeWebQrAuthErrorMessage(code))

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
        ensureSafeResponse(checkResponse, "/x/passport-login/web/qrcode/check")
        val checkBody = checkResponse.body<WebQrAuthBaseResponse>()
        if (checkBody.code != 0) throw WebQrAuthException(checkBody.code)

        val sceneResponse = http.get("$WEB_QR_PASSPORT_BASE/x/passport-login/web/qrcode/scene") {
            signed.forEach { (key, value) -> parameter(key, value) }
            authHeaders(credentials)
        }
        ensureSafeResponse(sceneResponse, "/x/passport-login/web/qrcode/scene")
        val response = sceneResponse.body<WebQrAuthSceneResponse>()
        if (response.code != 0) throw WebQrAuthException(response.code)
        return response.data?.toScene() ?: throw WebQrAuthException(Int.MIN_VALUE)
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
                environmentKey?.takeIf { it.isNotBlank() }?.let { put("env_key", it) }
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
        ensureSafeResponse(response, "/x/passport-login/web/qrcode/confirm")
        val body = response.body<WebQrAuthBaseResponse>()
        if (body.code != 0) throw WebQrAuthException(body.code)
    }

    private fun requireValidKey(key: String) {
        if (!Regex("[A-Za-z0-9_-]{16,256}").matches(key)) {
            throw WebQrAuthException(Int.MIN_VALUE)
        }
    }

    private fun signedParams(
        credentials: WebQrAuthCredentials,
        extra: Map<String, String>,
    ): Map<String, String> {
        val deviceId = credentials.buvid.ifBlank { "0" }
        val base = mapOf(
            "actionKey" to "appkey",
            "build" to "2001100",
            "buvid" to deviceId,
            "c_locale" to "zh_CN",
            "channel" to "master",
            "device" to "pad",
            "device_id" to deviceId,
            "device_name" to "android",
            "device_platform" to "android",
            "local_id" to deviceId,
            "mobi_app" to "android_hd",
            "platform" to "android",
            "s_locale" to "zh_CN",
            "statistics" to "{\"appId\":5,\"platform\":3,\"version\":\"2.0.1\",\"abtest\":\"\"}",
            "csrf" to credentials.csrf,
        ) + extra
        return AppSignUtils.signForAndroidHdLogin(base)
    }

    private fun HttpRequestBuilder.authHeaders(credentials: WebQrAuthCredentials) {
        header(HttpHeaders.Cookie, credentials.cookieHeader)
        header(HttpHeaders.UserAgent, WEB_QR_USER_AGENT)
        header(HttpHeaders.Origin, "https://account.bilibili.com")
        header(HttpHeaders.Referrer, "$WEB_QR_REFERER/")
        header("app-key", "android_hd")
        header("env", "prod")
    }

    private fun ensureSafeResponse(response: HttpResponse, expectedPath: String) {
        val url = response.request.url
        val effectivePort = if (url.port == DEFAULT_PORT) url.protocol.defaultPort else url.port
        val allowed = isAllowedWebQrAuthEndpoint(
            scheme = url.protocol.name,
            host = url.host.lowercase(),
            effectivePort = effectivePort,
            path = url.encodedPath,
        )
        if (!allowed || !response.status.isSuccess() || url.encodedPath != expectedPath) {
            throw WebQrAuthException(Int.MIN_VALUE)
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
        if (requiresEnvironment && choices.isEmpty()) throw WebQrAuthException(Int.MIN_VALUE)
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
