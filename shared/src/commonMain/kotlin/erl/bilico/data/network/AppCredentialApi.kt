package erl.bilico.data.network

import erl.bilico.data.session.AppCredential
import erl.bilico.platform.currentTimeMillis
import erl.bilico.platform.md5Hex
import erl.bilico.platform.randomUuid
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.DEFAULT_PORT
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

private const val APP_CREDENTIAL_PASSPORT_BASE = "https://passport.bilibili.com"
private const val APP_CREDENTIAL_BUILD = "9210300"
private const val LOGIN_SMS_UNAVAILABLE = -22001
private const val DEVICE_SMS_UNAVAILABLE = -22002
private const val DEVICE_CHALLENGE_UNSUPPORTED = -22003
private const val BUVID_UNAVAILABLE = -22004
private const val APP_CREDENTIAL_STATISTICS = "{\"appId\":1,\"platform\":3,\"version\":\"9.21.0\",\"abtest\":\"\"}"
private const val APP_CREDENTIAL_USER_AGENT =
    "Mozilla/5.0 BiliDroid/9.21.0 (bbcallen@gmail.com) os/android model/android " +
        "mobi_app/android build/9210300 channel/master innerVer/9210300 osVer/15 network/2"

/** Ephemeral state only; never persisted and intentionally redacted from toString(). */
data class AppCredentialLoginChallenge internal constructor(
    val status: Int,
    val maskedPhone: String,
    internal val tmpCode: String,
    internal val requestId: String,
    internal val source: String,
    internal val riskUrl: String,
) {
    override fun toString(): String = "AppCredentialLoginChallenge(status=$status, maskedPhone=$maskedPhone, secrets=redacted)"
}

/** One-use GeeTest parameters kept in memory only. */
data class AppCredentialCaptchaChallenge internal constructor(
    val gt: String,
    val challenge: String,
    internal val recaptchaToken: String,
) {
    override fun toString(): String = "AppCredentialCaptchaChallenge(secrets=redacted)"
}

data class AppCredentialCaptchaProof internal constructor(
    val challenge: String,
    val validate: String,
    val seccode: String,
) {
    override fun toString(): String = "AppCredentialCaptchaProof(secrets=redacted)"
}

data class AppCredentialPendingSms internal constructor(
    val maskedPhone: String,
    internal val challenge: AppCredentialLoginChallenge,
    internal val captchaKey: String,
) {
    override fun toString(): String = "AppCredentialPendingSms(maskedPhone=$maskedPhone, secrets=redacted)"
}

class AppCredentialChallengeRequiredException(
    val challenge: AppCredentialLoginChallenge,
) : Exception("需要验证手机号；独立凭证尚未保存")

interface AppCredentialApi {
    suspend fun loginWithPassword(username: String, password: String, buvid: String): AppCredential
    suspend fun prepareSmsCaptcha(buvid: String): AppCredentialCaptchaChallenge
    suspend fun sendSmsCode(
        challenge: AppCredentialLoginChallenge,
        captcha: AppCredentialCaptchaChallenge,
        proof: AppCredentialCaptchaProof,
        buvid: String,
    ): AppCredentialPendingSms
    suspend fun verifySmsCode(pending: AppCredentialPendingSms, code: String, buvid: String): AppCredential
    suspend fun refresh(credential: AppCredential, buvid: String): AppCredential
}

internal enum class AppCredentialAuthStage(val label: String) {
    PASSPORT_KEY("获取登录密钥"),
    PASSWORD_LOGIN("密码登录"),
    RISK_INFO("查询登录验证"),
    SMS_CAPTCHA("准备短信图形验证"),
    SMS_SEND("发送安全短信"),
    SMS_VERIFY("核验手机号"),
    TOKEN_EXCHANGE("换取 App 凭证"),
    TOKEN_REFRESH("刷新 App 凭证"),
}

internal class AppCredentialAuthException(
    val code: Int,
    stage: AppCredentialAuthStage? = null,
) : Exception(safeAppCredentialAuthError(code, stage))

internal class AppCredentialApiImpl(
    private val http: HttpClient,
) : AppCredentialApi {
    private val passportDeviceId by lazy { createAppCredentialDeviceId() }

    override suspend fun loginWithPassword(username: String, password: String, buvid: String): AppCredential {
        val cleanUsername = username.trim()
        require(cleanUsername.isNotEmpty() && cleanUsername.length <= 256)
        require(password.isNotEmpty() && password.length <= 256)
        val activeBuvid = requireSafeBuvid(buvid)
        val deviceId = passportDeviceId
        val keyResponse = http.get("$APP_CREDENTIAL_PASSPORT_BASE/x/passport-login/web/key") {
            appHeaders(activeBuvid)
        }
        ensureSafeResponse(keyResponse, "/x/passport-login/web/key", AppCredentialAuthStage.PASSPORT_KEY)
        val keyBody = keyResponse.body<JsonObject>()
        if (keyBody.intValue("code") != 0) {
            throw AppCredentialAuthException(keyBody.intValue("code"), AppCredentialAuthStage.PASSPORT_KEY)
        }
        val keyData = keyBody.objectValue("data")
            ?: throw AppCredentialAuthException(Int.MIN_VALUE, AppCredentialAuthStage.PASSPORT_KEY)
        val rsaKey = keyData.stringValue("key")
            ?: throw AppCredentialAuthException(Int.MIN_VALUE, AppCredentialAuthStage.PASSPORT_KEY)
        val salt = keyData.stringValue("hash")
            ?: throw AppCredentialAuthException(Int.MIN_VALUE, AppCredentialAuthStage.PASSPORT_KEY)
        val encryptedPassword = encryptBiliAppPassword(rsaKey, salt, password)
        val encryptedDeviceNonce = encryptBiliAppPassword(rsaKey, "", randomNonce())
        val loginParams = AppSignUtils.signForAndroidPhonePassport(
            buildAppCredentialPasswordLoginParameters(
                buvid = activeBuvid,
                deviceId = deviceId,
                encryptedPassword = encryptedPassword,
                encryptedDeviceNonce = encryptedDeviceNonce,
                username = cleanUsername,
            ),
        )
        val loginResponse = submit(
            "/x/passport-login/oauth2/login",
            loginParams,
            activeBuvid,
            stage = AppCredentialAuthStage.PASSWORD_LOGIN,
        )
        val loginBody = loginResponse.body<JsonObject>()
        val loginCode = loginBody.intValue("code")
        if (loginCode != 0) throw AppCredentialAuthException(loginCode, AppCredentialAuthStage.PASSWORD_LOGIN)
        val data = loginBody.objectValue("data")
            ?: throw AppCredentialAuthException(Int.MIN_VALUE, AppCredentialAuthStage.PASSWORD_LOGIN)
        val status = data.intValue("status")
        if (status == 2 || status == 3) {
            try {
                val challenge = parseAppCredentialRiskChallenge(status, data)
                val infoResponse = http.get("$APP_CREDENTIAL_PASSPORT_BASE/x/safecenter/user/info") {
                    parameter("tmp_code", challenge.tmpCode)
                    appHeaders(activeBuvid)
                    header(HttpHeaders.Referrer, challenge.riskUrl)
                }
                ensureSafeResponse(infoResponse, "/x/safecenter/user/info", AppCredentialAuthStage.RISK_INFO)
                val infoBody = infoResponse.body<JsonObject>()
                if (infoBody.intValue("code") != 0) {
                    throw AppCredentialAuthException(infoBody.intValue("code"), AppCredentialAuthStage.RISK_INFO)
                }
                val accountInfo = infoBody.objectValue("data")?.objectValue("account_info")
                    ?: throw AppCredentialAuthException(Int.MIN_VALUE)
                val phoneVerified = accountInfo.stringValue("tel_verify") == "true"
                val maskedPhone = accountInfo.stringValue("hide_tel")?.takeIf(::isSafeDisplayValue)
                if (!phoneVerified || maskedPhone.isNullOrBlank()) {
                    throw AppCredentialAuthException(if (status == 2) LOGIN_SMS_UNAVAILABLE else DEVICE_SMS_UNAVAILABLE)
                }
                throw AppCredentialChallengeRequiredException(challenge.copy(maskedPhone = maskedPhone))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (challengeRequired: AppCredentialChallengeRequiredException) {
                throw challengeRequired
            } catch (authError: AppCredentialAuthException) {
                if (status == 3 && authError.code != DEVICE_SMS_UNAVAILABLE) {
                    throw AppCredentialAuthException(DEVICE_CHALLENGE_UNSUPPORTED)
                }
                throw authError
            } catch (_: Exception) {
                throw AppCredentialAuthException(Int.MIN_VALUE)
            }
        }
        if (status != 0) throw AppCredentialAuthException(Int.MIN_VALUE)
        return credentialFromLoginData(data)
    }

    @Suppress("UNUSED_PARAMETER")
    override suspend fun prepareSmsCaptcha(buvid: String): AppCredentialCaptchaChallenge {
        val response = submit(
            "/x/safecenter/captcha/pre",
            emptyMap(),
            includeAppHeaders = false,
            stage = AppCredentialAuthStage.SMS_CAPTCHA,
        )
        val body = response.body<JsonObject>()
        if (body.intValue("code") != 0) {
            throw AppCredentialAuthException(body.intValue("code"), AppCredentialAuthStage.SMS_CAPTCHA)
        }
        val data = body.objectValue("data") ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val gt = data.stringValue("gee_gt")?.takeIf { it.matches(GEETEST_ID) }
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val challenge = data.stringValue("gee_challenge")?.takeIf { it.matches(GEETEST_ID) }
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val token = data.stringValue("recaptcha_token")?.takeIf(::isSafeSecretField)
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        return AppCredentialCaptchaChallenge(gt, challenge, token)
    }

    override suspend fun sendSmsCode(
        challenge: AppCredentialLoginChallenge,
        captcha: AppCredentialCaptchaChallenge,
        proof: AppCredentialCaptchaProof,
        buvid: String,
    ): AppCredentialPendingSms {
        require(
            proof.challenge.startsWith(captcha.challenge) && proof.challenge.matches(GEETEST_ID) &&
                proof.validate.matches(GEETEST_PROOF) && proof.seccode.matches(GEETEST_SECCODE),
        )
        val activeBuvid = requireSafeBuvid(buvid)
        val params = AppSignUtils.signForAndroidPhonePassport(
            mapOf(
                "gee_challenge" to captcha.challenge,
                "gee_seccode" to proof.seccode,
                "gee_validate" to proof.validate,
                "recaptcha_token" to captcha.recaptchaToken,
                "sms_type" to if (challenge.status == 2) "loginTelCheck" else "deviceVerify",
                "tmp_code" to challenge.tmpCode,
            ),
        )
        val response = submit(
            "/x/safecenter/common/sms/send",
            params,
            activeBuvid,
            challenge.riskUrl,
            AppCredentialAuthStage.SMS_SEND,
        )
        val body = response.body<JsonObject>()
        if (body.intValue("code") != 0) {
            throw AppCredentialAuthException(body.intValue("code"), AppCredentialAuthStage.SMS_SEND)
        }
        val key = body.objectValue("data")?.stringValue("captcha_key")?.takeIf(::isSafeSecretField)
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        return AppCredentialPendingSms(challenge.maskedPhone, challenge, key)
    }

    override suspend fun verifySmsCode(
        pending: AppCredentialPendingSms,
        code: String,
        buvid: String,
    ): AppCredential {
        val cleanCode = code.trim()
        require(cleanCode.matches(SMS_CODE))
        val challenge = pending.challenge
        val activeBuvid = requireSafeBuvid(buvid)
        val params = AppSignUtils.signForAndroidPhonePassport(
            mapOf(
                "captcha_key" to pending.captchaKey,
                "code" to cleanCode,
                "tmp_code" to challenge.tmpCode,
            ) + if (challenge.status == 2) {
                mapOf(
                    "type" to "loginTelCheck",
                    "request_id" to challenge.requestId,
                    "source" to challenge.source,
                )
            } else {
                mapOf("sms_type" to "deviceVerify")
            },
        )
        val verifyPath = if (challenge.status == 2) {
            "/x/safecenter/login/tel/verify"
        } else {
            "/x/safecenter/user_device/verify"
        }
        val verifyResponse = submit(
            verifyPath,
            params,
            activeBuvid,
            challenge.riskUrl,
            AppCredentialAuthStage.SMS_VERIFY,
        )
        val verifyBody = verifyResponse.body<JsonObject>()
        if (verifyBody.intValue("code") != 0) {
            throw AppCredentialAuthException(verifyBody.intValue("code"), AppCredentialAuthStage.SMS_VERIFY)
        }
        val authCode = verifyBody.objectValue("data")?.stringValue("code")?.takeIf(::isSafeSecretField)
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val tokenParams = AppSignUtils.signForAndroidPhonePassport(
            passportParams(activeBuvid) + mapOf(
                "code" to authCode,
                "grant_type" to "authorization_code",
            ),
        )
        val tokenResponse = submit(
            "/x/passport-login/oauth2/access_token",
            tokenParams,
            activeBuvid,
            stage = AppCredentialAuthStage.TOKEN_EXCHANGE,
        )
        val tokenBody = tokenResponse.body<JsonObject>()
        if (tokenBody.intValue("code") != 0) {
            throw AppCredentialAuthException(tokenBody.intValue("code"), AppCredentialAuthStage.TOKEN_EXCHANGE)
        }
        val tokenData = tokenBody.objectValue("data")
            ?: throw AppCredentialAuthException(Int.MIN_VALUE, AppCredentialAuthStage.TOKEN_EXCHANGE)
        return credentialFromLoginData(tokenData)
    }

    override suspend fun refresh(credential: AppCredential, buvid: String): AppCredential {
        val activeBuvid = requireSafeBuvid(buvid)
        val deviceId = passportDeviceId
        val params = AppSignUtils.signForAndroidPhonePassport(
            passportParams(activeBuvid) + mapOf(
                "access_key" to credential.accessToken,
                "access_token" to credential.accessToken,
                "bili_local_id" to deviceId,
                "c_locale" to "zh_CN",
                "channel" to "master",
                "device" to "phone",
                "device_id" to deviceId,
                "device_name" to "android",
                "device_platform" to "Android15android",
                "from_access_key" to credential.accessToken,
                "grant_type" to "refresh_token",
                "refresh_token" to credential.refreshToken,
                "s_locale" to "zh_CN",
                "statistics" to APP_CREDENTIAL_STATISTICS,
            ),
        )
        val response = submit(
            "/x/passport-login/oauth2/refresh_token",
            params,
            activeBuvid,
            stage = AppCredentialAuthStage.TOKEN_REFRESH,
        )
        val body = response.body<JsonObject>()
        if (body.intValue("code") != 0) {
            throw AppCredentialAuthException(body.intValue("code"), AppCredentialAuthStage.TOKEN_REFRESH)
        }
        val data = body.objectValue("data")
            ?: throw AppCredentialAuthException(Int.MIN_VALUE, AppCredentialAuthStage.TOKEN_REFRESH)
        val tokenInfo = data.objectValue("token_info") ?: data
        val access = tokenInfo.stringValue("access_token") ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val refresh = tokenInfo.stringValue("refresh_token") ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val mid = tokenInfo.longValue("mid") ?: data.longValue("mid") ?: credential.accountMid
        if (mid != credential.accountMid) throw AppCredentialAuthException(Int.MIN_VALUE)
        val expiresIn = tokenInfo.longValue("expires_in") ?: DEFAULT_TOKEN_LIFETIME_SECONDS
        return credential.copy(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochSeconds = currentTimeMillis() / 1000L + expiresIn,
        )
    }

    private suspend fun submit(
        path: String,
        params: Map<String, String>,
        buvid: String? = null,
        referer: String? = null,
        stage: AppCredentialAuthStage? = null,
        includeAppHeaders: Boolean = true,
    ): HttpResponse {
        val response = http.submitForm(
            url = "$APP_CREDENTIAL_PASSPORT_BASE$path",
            formParameters = Parameters.build { params.forEach { (key, value) -> append(key, value) } },
        ) {
            if (includeAppHeaders) appHeaders(requireSafeBuvid(buvid.orEmpty()))
            referer?.let { header(HttpHeaders.Referrer, it) }
        }
        ensureSafeResponse(response, path, stage)
        return response
    }

    private fun credentialFromLoginData(data: JsonObject): AppCredential {
        val tokenInfo = data.objectValue("token_info") ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val cookieInfo = data.objectValue("cookie_info") ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val cookies = cookieInfo.arrayValue("cookies") ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val cookieMap = cookies.mapNotNull { item ->
            val cookie = item as? JsonObject ?: return@mapNotNull null
            val name = cookie.stringValue("name") ?: return@mapNotNull null
            val value = cookie.stringValue("value") ?: return@mapNotNull null
            name to value
        }.toMap()
        val csrf = cookieMap["bili_jct"]?.takeIf(::isSafeSecretField)
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val mid = cookieMap["DedeUserID"]?.toLongOrNull()
            ?: tokenInfo.longValue("mid")
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val access = tokenInfo.stringValue("access_token")?.takeIf(::isSafeSecretField)
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val refresh = tokenInfo.stringValue("refresh_token")?.takeIf(::isSafeSecretField)
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        val expiresIn = tokenInfo.longValue("expires_in")?.takeIf { it > 0L }
            ?: DEFAULT_TOKEN_LIFETIME_SECONDS
        return AppCredential(
            accountMid = mid,
            accessToken = access,
            refreshToken = refresh,
            csrf = csrf,
            expiresAtEpochSeconds = currentTimeMillis() / 1000L + expiresIn,
        )
    }

    private fun HttpRequestBuilder.appHeaders(buvid: String) {
        header("buvid", buvid)
        header("env", "prod")
        header("app-key", "android64")
        header(HttpHeaders.UserAgent, APP_CREDENTIAL_USER_AGENT)
        header("bili-http-engine", "cronet")
        header(HttpHeaders.ContentType, "application/x-www-form-urlencoded; charset=utf-8")
    }

    private fun passportParams(buvid: String): Map<String, String> = mapOf(
        "build" to APP_CREDENTIAL_BUILD,
        "buvid" to buvid,
        "disable_rcmd" to "0",
        "local_id" to buvid,
        "mobi_app" to "android",
        "platform" to "android",
    )

    private fun ensureSafeResponse(
        response: HttpResponse,
        expectedPath: String,
        stage: AppCredentialAuthStage? = null,
    ) {
        val url = response.request.url
        val effectivePort = if (url.port == DEFAULT_PORT) url.protocol.defaultPort else url.port
        if (
            url.protocol.name != "https" || url.host.lowercase() != "passport.bilibili.com" ||
            effectivePort != 443 || url.encodedPath != expectedPath || !response.status.isSuccess()
        ) throw AppCredentialAuthException(Int.MIN_VALUE, stage)
    }

    private fun requireSafeBuvid(value: String): String = value
        .takeIf { BUVID_PATTERN.matches(it) }
        ?: throw AppCredentialAuthException(BUVID_UNAVAILABLE)

    private fun createAppCredentialDeviceId(): String {
        val epochSeconds = currentTimeMillis() / 1000L
        val days = epochSeconds / 86_400L
        val z = days + 719_468L
        val era = z / 146_097L
        val dayOfEra = z - era * 146_097L
        val yearOfEra = (dayOfEra - dayOfEra / 1_460L + dayOfEra / 36_524L - dayOfEra / 146_096L) / 365L
        var year = (yearOfEra + era * 400L).toInt()
        val dayOfYear = dayOfEra - (365L * yearOfEra + yearOfEra / 4L - yearOfEra / 100L)
        val monthPrime = (5L * dayOfYear + 2L) / 153L
        val day = (dayOfYear - (153L * monthPrime + 2L) / 5L + 1L).toInt()
        val month = (monthPrime + if (monthPrime < 10L) 3L else -9L).toInt()
        year += if (month <= 2) 1 else 0
        val secondsOfDay = (epochSeconds % 86_400L).toInt()
        val hour = secondsOfDay / 3_600
        val minute = (secondsOfDay % 3_600) / 60
        val second = secondsOfDay % 60
        fun bcd(value: Int): Byte = (((value / 10) shl 4) or (value % 10)).toByte()

        val bytes = ByteArray(31)
        var offset = 0
        fun appendRandomBytes(count: Int) {
            val hex = randomUuid().replace("-", "")
            repeat(count) { index ->
                bytes[offset++] = hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        }
        appendRandomBytes(16)
        listOf(year / 100, year % 100, month, day, hour, minute, second).forEach { bytes[offset++] = bcd(it) }
        appendRandomBytes(8)
        val digest = md5Hex(bytes)
        val checksum = bytes.sumOf { it.toInt() and 0xff } and 0xff
        return digest + checksum.toString(16).padStart(2, '0')
    }

    private fun randomNonce(): String = randomUuid().replace("-", "").take(16)

    private fun isSafeSecretField(value: String): Boolean =
        value.isNotBlank() && value.length <= 4096 && value.none { it.code < 0x20 || it == ';' || it == '\r' || it == '\n' }

    private fun isSafeDisplayValue(value: String): Boolean =
        value.length <= 80 && value.none { it.code < 0x20 || it == '\r' || it == '\n' }

    private companion object {
        const val DEFAULT_TOKEN_LIFETIME_SECONDS = 15_552_000L
        val BUVID_PATTERN = Regex("[A-Za-z0-9_-]{16,128}")
        val GEETEST_ID = Regex("[A-Za-z0-9_-]{16,128}")
        val GEETEST_PROOF = Regex("[A-Za-z0-9_.=|+-]{16,512}")
        val GEETEST_SECCODE = Regex("[A-Za-z0-9_.=|+-]{16,512}")
        val SMS_CODE = Regex("[0-9]{4,12}")
    }
}

internal fun buildAppCredentialPasswordLoginParameters(
    buvid: String,
    deviceId: String,
    encryptedPassword: String,
    encryptedDeviceNonce: String,
    username: String,
): Map<String, String> {
    require(deviceId != buvid)
    return mapOf(
        "bili_local_id" to deviceId,
        "build" to APP_CREDENTIAL_BUILD,
        "buvid" to buvid,
        "c_locale" to "zh_CN",
        "channel" to "master",
        "device" to "phone",
        "device_id" to deviceId,
        "device_name" to "android",
        "device_platform" to "Android15android",
        "disable_rcmd" to "0",
        "dt" to AppSignUtils.percentEncode(encryptedDeviceNonce),
        "from_pv" to "main.homepage.avatar-nologin.all.click",
        "from_url" to AppSignUtils.percentEncode("bilibili://pegasus/promo"),
        "local_id" to buvid,
        "mobi_app" to "android",
        "password" to encryptedPassword,
        "permission" to "ALL",
        "platform" to "android",
        "s_locale" to "zh_CN",
        "statistics" to APP_CREDENTIAL_STATISTICS,
        "username" to username,
    )
}

internal fun parseAppCredentialRiskChallenge(status: Int, data: JsonObject): AppCredentialLoginChallenge {
    if (status != 2 && status != 3) throw AppCredentialAuthException(Int.MIN_VALUE)
    val rawUrl = data.stringValue("url") ?: throw AppCredentialAuthException(Int.MIN_VALUE)
    val url = runCatching { Url(rawUrl) }.getOrNull() ?: throw AppCredentialAuthException(Int.MIN_VALUE)
    val port = if (url.port == DEFAULT_PORT) url.protocol.defaultPort else url.port
    if (
        !rawUrl.startsWith("https://passport.bilibili.com/") ||
        url.protocol.name != "https" || url.host.lowercase() != "passport.bilibili.com" ||
        port != 443 || url.encodedPath != "/h5-app/passport/risk/verify" || url.fragment.isNotEmpty()
    ) throw AppCredentialAuthException(Int.MIN_VALUE)
    fun required(name: String, pattern: Regex): String {
        val value = url.parameters.getAll(name)?.singleOrNull()?.takeIf { it.matches(pattern) }
            ?: throw AppCredentialAuthException(Int.MIN_VALUE)
        return value
    }
    fun optional(name: String, pattern: Regex): String {
        val values = url.parameters.getAll(name) ?: return ""
        if (values.size != 1 || !values.single().matches(pattern)) throw AppCredentialAuthException(Int.MIN_VALUE)
        return values.single()
    }
    return AppCredentialLoginChallenge(
        status = status,
        maskedPhone = "",
        tmpCode = required("tmp_token", Regex("[A-Za-z0-9_-]{16,512}")),
        requestId = if (status == 2) required("request_id", Regex("[A-Za-z0-9_-]{8,128}"))
        else optional("request_id", Regex("[A-Za-z0-9_-]{8,128}")),
        source = if (status == 2) required("source", Regex("[A-Za-z0-9_-]{1,64}"))
        else optional("source", Regex("[A-Za-z0-9_-]{1,64}")),
        riskUrl = rawUrl,
    )
}

internal fun parseAppCredentialCaptchaResult(
    rawUrl: String,
    expectedChallenge: AppCredentialCaptchaChallenge,
): AppCredentialCaptchaProof? = runCatching {
    if (!rawUrl.startsWith("bilico-geetest://complete?")) return null
    val url = Url(rawUrl)
    if (
        url.protocol.name != "bilico-geetest" || url.host != "complete" ||
        url.encodedPath !in setOf("", "/") || url.fragment.isNotEmpty()
    ) return null
    fun single(name: String): String? = url.parameters.getAll(name)?.singleOrNull()
    val challenge = single("geetest_challenge") ?: return null
    val validate = single("geetest_validate") ?: return null
    val seccode = single("geetest_seccode") ?: return null
    if (!challenge.startsWith(expectedChallenge.challenge) || !challenge.matches(Regex("[A-Za-z0-9_-]{16,128}")) ||
        !validate.matches(Regex("[A-Za-z0-9_.=|+-]{16,512}")) ||
        !seccode.matches(Regex("[A-Za-z0-9_.=|+-]{16,512}"))) return null
    AppCredentialCaptchaProof(challenge, validate, seccode)
}.getOrNull()

internal fun appCredentialGeeTestDataUrl(challenge: AppCredentialCaptchaChallenge): String {
    require(challenge.gt.matches(Regex("[A-Za-z0-9_-]{16,128}")))
    require(challenge.challenge.matches(Regex("[A-Za-z0-9_-]{16,128}")))
    val html = """<!doctype html>
<html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta charset="utf-8"><style>body{font:16px sans-serif;margin:16px;color:#222}#captcha{width:100%;min-height:56px}#status{color:#666;font-size:13px}</style></head>
<body><div id="captcha"></div><p id="status">正在加载安全验证…</p>
<script>
(function(){
    var status=document.getElementById("status");
    var script=document.createElement("script");
    var scriptLoaded=false;
    var pageLoaded=document.readyState==="complete";
    var initialized=false;
    var callbackReceived=false;
    var ready=false;
    var failed=false;
    var loadTimer=null;
    var initTimer=null;
    function diag(event){
        var sent=false;
        try{
            var bridge=window.BiliAppCredentialCaptchaDiagnosticBridge;
            if(bridge&&typeof bridge.record==="function"){bridge.record(event);sent=true;}
        }catch(ignore){}
        if(!sent){try{console.log("BILI_APPCAPTCHA_DIAG:"+event);}catch(ignore){}}
    }
    function clearTimers(){if(loadTimer!==null)clearTimeout(loadTimer);if(initTimer!==null)clearTimeout(initTimer);}
    function fail(message){if(failed)return;failed=true;clearTimers();status.textContent=message;}
    diag("document-start");
    if(pageLoaded){diag("page-load-already-complete");}
    function safeErrorType(event){
        var name=event&&event.error&&event.error.name;
        if(name==="TypeError")return "typeerror";
        if(name==="ReferenceError")return "referenceerror";
        if(name==="SyntaxError")return "syntaxerror";
        if(name==="SecurityError")return "securityerror";
        if(name==="NetworkError")return "networkerror";
        return event&&event.error?"other":"unknown";
    }
    function safeErrorSource(filename){
        if(typeof filename!=="string"||!filename)return "unknown";
        if(filename.toLowerCase().indexOf("data:text/html;charset=utf-8,")===0)return "captcha-page";
        try{
            var host=new URL(filename).hostname.toLowerCase();
            if(host==="static.geetest.com")return "static-geetest";
            if(host==="geetest.com"||host.endsWith(".geetest.com"))return "geetest";
            if(host==="geevisit.com"||host.endsWith(".geevisit.com"))return "geevisit";
            if(host==="gsensebot.com"||host.endsWith(".gsensebot.com"))return "gsensebot";
        }catch(ignore){}
        return "other";
    }
    window.addEventListener("error",function(event){
        diag("window-error");
        diag("window-error-type-"+safeErrorType(event));
        diag("window-error-source-"+safeErrorSource(event&&event.filename));
    });
    window.addEventListener("unhandledrejection",function(){diag("promise-rejection");});
    function initialize(){
        if(initialized||ready||failed||!scriptLoaded||!pageLoaded)return;
        initialized=true;
        if(loadTimer!==null){clearTimeout(loadTimer);loadTimer=null;}
        diag("initialize-start");
        if(typeof initGeetest!=="function"){diag("init-function-missing");fail("验证组件加载失败，请检查网络后重新加载");return;}
        initTimer=setTimeout(function(){diag(callbackReceived?"ready-timeout":"callback-timeout");fail("验证初始化超时，请重新加载验证");},15000);
        try{
            diag("init-call");
            initGeetest({gt:"${challenge.gt}",challenge:"${challenge.challenge}",offline:false,new_captcha:true,https:true,product:"bind",width:"100%"},function(c){
                callbackReceived=true;
                diag("init-callback");
                try{
                    c.onError(function(){diag("on-error");fail("验证暂不可用，请重新加载验证");});
                    c.onClose(function(){diag("on-close");if(!failed){failed=true;clearTimers();status.textContent="验证已关闭，请重新加载验证";}});
                    c.onSuccess(function(){
                        diag("on-success");
                        if(failed)return;
                        var r=c.getValidate()||{};
                        if(!r.geetest_challenge||!r.geetest_validate||!r.geetest_seccode){diag("result-missing");fail("未能读取验证结果，请重新加载验证");return;}
                        failed=true;
                        clearTimers();
                        status.textContent="正在发送短信…";
                        diag("completion-sent");
                        location.href="bilico-geetest://complete?geetest_challenge="+encodeURIComponent(r.geetest_challenge)+"&geetest_validate="+encodeURIComponent(r.geetest_validate)+"&geetest_seccode="+encodeURIComponent(r.geetest_seccode);
                    });
                    c.onReady(function(){
                        if(failed||ready)return;
                        diag("on-ready");
                        ready=true;
                        clearTimers();
                        status.textContent="请完成滑动验证";
                        try{diag("verify-call");c.verify();}catch(e){diag("verify-error");fail("无法启动滑动验证，请重新加载验证");}
                    });
                }catch(e){diag("callback-setup-error");fail("验证初始化失败，请重新加载验证");}
            });
        }catch(e){diag("init-throw");fail("验证初始化失败，请重新加载验证");}
    }
    script.async=true;
    script.onload=function(){scriptLoaded=true;diag("script-load-ok");initialize();};
    script.onerror=function(){diag("script-load-error");fail("验证组件加载失败，请检查网络后重新加载");};
    loadTimer=setTimeout(function(){
        if(!scriptLoaded){diag("startup-timeout-script");}
        else if(!pageLoaded){diag("startup-timeout-page");}
        else{diag("startup-timeout-initialize");}
        fail("验证组件加载超时，请检查网络后重新加载");
    },20000);
    if(pageLoaded){setTimeout(initialize,0);}else{window.addEventListener("load",function(){pageLoaded=true;diag("page-load");initialize();},{once:true});}
    script.src="https://static.geetest.com/static/js/gt.0.5.0.js";
    diag("script-load-start");
    document.head.appendChild(script);
})();
</script></body></html>"""
    return "data:text/html;charset=utf-8," + percentEncodeDataUrl(html)
}

private fun percentEncodeDataUrl(value: String): String {
    val bytes = value.encodeToByteArray()
    val hex = "0123456789ABCDEF"
    return buildString(bytes.size * 3) {
        bytes.forEach { byte ->
            val b = byte.toInt() and 0xff
            val unreserved = (b in 0x41..0x5a) || (b in 0x61..0x7a) || (b in 0x30..0x39) || b == 45 || b == 46 || b == 95 || b == 126
            if (unreserved) append(b.toChar()) else {
                append('%')
                append(hex[b shr 4])
                append(hex[b and 0x0f])
            }
        }
    }
}

internal fun safeAppCredentialAuthError(
    code: Int,
    stage: AppCredentialAuthStage? = null,
): String {
    val message = when (code) {
        -105 -> "B 站要求图形验证；本次绑定未完成，也未保存凭证。"
        LOGIN_SMS_UNAVAILABLE -> "B 站要求手机号验证，但当前账号未提供可用的短信验证方式。请先在 B 站账号安全中心完成验证，再回到此处重试；凭证未保存。"
        DEVICE_SMS_UNAVAILABLE -> "B 站要求设备验证，但当前账号未提供可用的短信验证方式。请先在 B 站账号安全中心完成设备验证，再回到此处重试；凭证未保存。"
        DEVICE_CHALLENGE_UNSUPPORTED -> "B 站要求无法在此流程中安全完成的设备验证。请在 B 站官方客户端或网页登录完成设备验证，再回到此处重新绑定；凭证未保存。"
        BUVID_UNAVAILABLE -> "未取得有效的当前会话设备标识，请重新登录 BiliCO 后重试；凭证未保存。"
        -101 -> "App 凭证已失效，请重新绑定。"
        else -> if (code == Int.MIN_VALUE) {
            "App 凭证请求失败，请检查网络或稍后重试。"
        } else {
            "App 登录或验证失败（错误码 $code）"
        }
    }
    return stage?.let { "${it.label}阶段失败：$message" } ?: message
}

private fun JsonObject.intValue(name: String): Int = (this[name] as? JsonPrimitive)?.intOrNull ?: Int.MIN_VALUE
private fun JsonObject.longValue(name: String): Long? = (this[name] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
private fun JsonObject.stringValue(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.objectValue(name: String): JsonObject? = (this[name] as? JsonObject)
private fun JsonObject.arrayValue(name: String): JsonArray? = (this[name] as? JsonArray)
