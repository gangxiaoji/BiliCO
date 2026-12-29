package erl.bilico.data.network

import erl.bilico.data.session.AppCredential
import erl.bilico.data.session.appCredentialAuthorizationCandidates
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class WebQrAuthSecurityTest {
    private val validKey = "a1b2c3d4e5f60718293a4b5c6d7e8f90"
    private val passportUrl =
        "https://passport.bilibili.com/h5-app/passport/login/scan?navhide=1&qrcode_key=$validKey&from="
    private val accountUrl =
        "https://account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=$validKey"

    @Test
    fun acceptsOnlySupportedBilibiliWebLoginQrPages() {
        assertEquals(validKey, WebQrLoginCode.parse(passportUrl).key)
        assertEquals(validKey, WebQrLoginCode.parse(accountUrl).key)
        assertEquals(validKey, WebQrLoginCode.parse("$passportUrl&source=browser").key)
    }

    @Test
    fun firstValidCandidateSkipsBlankAndUnrelatedQrPayloads() {
        assertEquals(
            passportUrl,
            WebQrLoginCode.firstValidCandidate(listOf("", "https://example.test/qr", passportUrl)),
        )
        assertEquals(accountUrl, WebQrLoginCode.firstValidCandidate(listOf("ordinary text", accountUrl)))
        assertNull(WebQrLoginCode.firstValidCandidate(listOf("", "https://example.test/qr", "malformed")))
    }

    @Test
    fun rejectsNonBilibiliAndLookalikeUrls() {
        listOf(
            passportUrl.replace("https://", "http://"),
            "https://passport.bilibili.com.evil.test/h5-app/passport/login/scan?qrcode_key=$validKey",
            "https://evil.test@passport.bilibili.com/h5-app/passport/login/scan?qrcode_key=$validKey",
            "https://passport.bilibili.com:443/h5-app/passport/login/scan?qrcode_key=$validKey",
            "https://www.bilibili.com/h5-app/passport/login/scan?qrcode_key=$validKey",
            "https://passport.bilibili.com/h5-app/passport/login/scan/extra?qrcode_key=$validKey",
            "$passportUrl#fragment",
            "https://passport.bilibili.com/h5-app/passport/login/scan%3Fqrcode_key=$validKey",
            "https://passport.bilibili.com/h5-app/passport/login/scan-malicious?qrcode_key=$validKey",
        ).forEach { raw -> assertFailsWith<IllegalArgumentException> { WebQrLoginCode.parse(raw) } }
    }

    @Test
    fun rejectsMissingDuplicateEncodedAndMalformedQrKeys() {
        listOf(
            "https://passport.bilibili.com/h5-app/passport/login/scan?navhide=1",
            "$passportUrl&qrcode_key=$validKey",
            "https://passport.bilibili.com/h5-app/passport/login/scan?%71rcode_key=$validKey",
            "https://passport.bilibili.com/h5-app/passport/login/scan?qrcode_key=short",
            "https://passport.bilibili.com/h5-app/passport/login/scan?qrcode_key=${"a".repeat(31)}",
            "https://passport.bilibili.com/h5-app/passport/login/scan?qrcode_key=${"a".repeat(33)}",
            "https://passport.bilibili.com/h5-app/passport/login/scan?qrcode_key=${"a".repeat(31)}!",
            "https://passport.bilibili.com/h5-app/passport/login/scan?qrcode_key=$validKey&",
        ).forEach { raw -> assertFailsWith<IllegalArgumentException> { WebQrLoginCode.parse(raw) } }
    }

    @Test
    fun invalidQrErrorsNeverEchoTheScannedPayload() {
        val sensitive = "https://example.invalid/?qrcode_key=$validKey"
        val error = assertFailsWith<IllegalArgumentException> { WebQrLoginCode.parse(sensitive) }
        assertFalse(error.message.orEmpty().contains(validKey))
        assertFalse(error.message.orEmpty().contains("example.invalid"))
    }

    @Test
    fun onlyMatchingIndependentAppCredentialsAreUsedForAuthorization() {
        val stored = AppCredential(
            accountMid = 42L,
            accessToken = "private-app-access-token",
            refreshToken = "private-app-refresh-token",
            csrf = "private-app-csrf",
            expiresAtEpochSeconds = 4_000_000_000L,
        )
        val credentials = assertNotNull(
            buildWebQrAuthCredentials(
                accountMid = 42L,
                accountName = "BiliCO User",
                appCredential = stored,
                buvid = "buvid3-device-value",
            ),
        )
        assertEquals("private-app-access-token", credentials.appAccessToken)
        assertEquals("private-app-csrf", credentials.csrf)
        assertEquals("buvid3-device-value", credentials.buvid)
        assertNull(buildWebQrAuthCredentials(99L, "user", stored, "buvid3-device-value"))
        assertNull(
            buildWebQrAuthCredentials(
                42L,
                "user",
                stored.copy(accessToken = "bad;token"),
                "buvid3-device-value",
            ),
        )
    }

    @Test
    fun standaloneAppAuthorizationUsesItsOwnUidWithoutCookieAccount() {
        val stored = AppCredential(
            accountMid = 42L,
            accessToken = "private-app-access-token",
            refreshToken = "private-app-refresh-token",
            csrf = "private-app-csrf",
            expiresAtEpochSeconds = 4_000_000_000L,
        )
        val credentials = assertNotNull(
            buildWebQrAuthCredentials(
                accountMid = stored.accountMid,
                accountName = "App 授权账号",
                appCredential = stored,
                buvid = "buvid3-device-value",
            ),
        )

        assertEquals(42L, credentials.accountMid)
        assertEquals("App 授权账号", credentials.accountName)
        assertEquals(listOf(42L), appCredentialAuthorizationCandidates(activeMid = 42L, cookieAccountMid = null))
        assertEquals(
            listOf(42L, 99L),
            appCredentialAuthorizationCandidates(activeMid = 42L, cookieAccountMid = 99L),
        )
    }

    @Test
    fun sensitiveQrAndCredentialObjectsRedactTheirStringRepresentations() {
        val loginCode = WebQrLoginCode.parse(passportUrl)
        val credentials = assertNotNull(
            buildWebQrAuthCredentials(
                accountMid = 42L,
                accountName = "BiliCO User",
                appCredential = AppCredential(42L, "private-access", "private-refresh", "private-csrf", 4_000_000_000L),
                buvid = "device-id",
            ),
        )

        assertFalse(loginCode.toString().contains(validKey))
        assertFalse(credentials.toString().contains("private-access"))
        assertFalse(credentials.toString().contains("private-csrf"))
        assertFalse(credentials.toString().contains("BiliCO User"))
    }

    @Test
    fun passportAndAppCredentialEndpointAllowListsAreExactHttpsHostPortAndPath() {
        assertTrue(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/qrcode/check"))
        assertTrue(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/qrcode/scene"))
        assertTrue(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/qrcode/confirm"))
        assertFalse(isAllowedWebQrAuthEndpoint("http", "passport.bilibili.com", 80, "/x/passport-login/web/qrcode/check"))
        assertFalse(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com.evil.test", 443, "/x/passport-login/web/qrcode/check"))
        assertFalse(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 444, "/x/passport-login/web/qrcode/check"))
        assertFalse(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/qrcode/poll"))

        assertTrue(isAllowedAppCredentialEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/key"))
        assertTrue(isAllowedAppCredentialEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/oauth2/login"))
        assertTrue(isAllowedAppCredentialEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/oauth2/refresh_token"))
        listOf(
            "/x/passport-login/oauth2/access_token",
            "/x/safecenter/user/info",
            "/x/safecenter/captcha/pre",
            "/x/safecenter/common/sms/send",
            "/x/safecenter/login/tel/verify",
            "/x/safecenter/user_device/verify",
        ).forEach { path ->
            assertTrue(isAllowedAppCredentialEndpoint("https", "passport.bilibili.com", 443, path))
            assertFalse(isAllowedAppCredentialEndpoint("https", "passport.bilibili.com.evil.test", 443, path))
            assertFalse(isAllowedAppCredentialEndpoint("http", "passport.bilibili.com", 80, path))
        }
        assertFalse(isAllowedAppCredentialEndpoint("http", "passport.bilibili.com", 80, "/x/passport-login/oauth2/login"))
        assertFalse(isAllowedAppCredentialEndpoint("https", "passport.bilibili.com.evil.test", 443, "/x/passport-login/oauth2/login"))
    }

    @Test
    fun riskChallengesAcceptOnlyExactPassportRiskUrlAndUniqueRequiredFields() {
        val tmpToken = "a1b2c3d4e5f60718293a4b5c6d7e8f90"
        val requestId = "11223344556677889900aabbccddeeff"
        val rawUrl = "https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken&request_id=$requestId&source=risk"
        val challenge = parseAppCredentialRiskChallenge(
            2,
            Json.parseToJsonElement("""{"url":"$rawUrl"}""").jsonObject,
        )
        assertEquals(2, challenge.status)
        assertFalse(challenge.toString().contains(tmpToken))
        val deviceChallenge = parseAppCredentialRiskChallenge(
            3,
            Json.parseToJsonElement(
                """{"url":"https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken"}""",
            ).jsonObject,
        )
        assertEquals(3, deviceChallenge.status)
        assertEquals("", deviceChallenge.requestId)
        assertEquals("", deviceChallenge.source)
        val deviceChallengeWithOptionalFields = parseAppCredentialRiskChallenge(
            3,
            Json.parseToJsonElement(
                """{"url":"https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken&request_id=$requestId&source=risk"}""",
            ).jsonObject,
        )
        assertEquals(requestId, deviceChallengeWithOptionalFields.requestId)
        assertEquals("risk", deviceChallengeWithOptionalFields.source)
        listOf(
            "request_id=$requestId" to (requestId to ""),
            "source=risk" to ("" to "risk"),
        ).forEach { (query, expectedFields) ->
            val optionalChallenge = parseAppCredentialRiskChallenge(
                3,
                Json.parseToJsonElement(
                    """{"url":"https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken&$query"}""",
                ).jsonObject,
            )
            assertEquals(expectedFields.first, optionalChallenge.requestId)
            assertEquals(expectedFields.second, optionalChallenge.source)
        }

        val invalidUrls = listOf(
            rawUrl.replace("https://", "http://"),
            rawUrl.replace("passport.bilibili.com/", "passport.bilibili.com.evil.test/"),
            rawUrl.replace("/h5-app/passport/risk/verify", "/other/path"),
            "$rawUrl&tmp_token=$tmpToken",
        )
        invalidUrls.forEach { invalid ->
            val data = Json.parseToJsonElement("""{"url":"$invalid"}""").jsonObject
            assertFailsWith<AppCredentialAuthException> { parseAppCredentialRiskChallenge(3, data) }
        }
        listOf(
            "https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken&request_id=$requestId",
            "https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken&source=risk",
            "https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken&source=bad%2Fsource",
            "https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken&request_id=$requestId&request_id=$requestId",
        ).forEach { invalid ->
            val data = Json.parseToJsonElement("""{"url":"$invalid"}""").jsonObject
            assertFailsWith<AppCredentialAuthException> { parseAppCredentialRiskChallenge(2, data) }
        }
        val duplicateOptionalField = Json.parseToJsonElement(
            """{"url":"https://passport.bilibili.com/h5-app/passport/risk/verify?tmp_token=$tmpToken&source=risk&source=risk"}""",
        ).jsonObject
        assertFailsWith<AppCredentialAuthException> { parseAppCredentialRiskChallenge(3, duplicateOptionalField) }
    }

    @Test
    fun geeTestCallbackMustMatchCurrentChallengeAndRedactsProofValues() {
        val expected = AppCredentialCaptchaChallenge(
            gt = "a1b2c3d4e5f60718293a4b5c6d7e8f90",
            challenge = "11223344556677889900aabbccddeeff",
            recaptchaToken = "private-recaptcha-token",
        )
        val validate = "abcdefghijklmnop0123456789"
        val seccode = "abcdefghijklmnop|jordan"
        val callbackChallenge = "${expected.challenge}abcd"
        val rawUrl = "bilico-geetest://complete?geetest_challenge=$callbackChallenge&geetest_validate=$validate&geetest_seccode=$seccode"
        val proof = assertNotNull(parseAppCredentialCaptchaResult(rawUrl, expected))
        assertEquals(callbackChallenge, proof.challenge)
        assertFalse(proof.toString().contains(validate))
        assertFalse(proof.toString().contains(seccode))
        assertNull(parseAppCredentialCaptchaResult(rawUrl.replace(expected.challenge, "differentchallenge123456789"), expected))
        assertNull(parseAppCredentialCaptchaResult(rawUrl.replace(callbackChallenge, "${expected.challenge}%2Fbad"), expected))
        assertNull(parseAppCredentialCaptchaResult(rawUrl.replace(callbackChallenge, "${expected.challenge}!bad"), expected))
        assertNull(parseAppCredentialCaptchaResult("https://evil.test/$rawUrl", expected))
        assertNull(parseAppCredentialCaptchaResult("$rawUrl&geetest_validate=$validate", expected))
        assertFalse(appCredentialGeeTestDataUrl(expected).contains(expected.recaptchaToken))
    }

    @Test
    fun safeErrorMappingDoesNotExposeRawQuerySecrets() {
        val messages = listOf(
            safeWebQrAuthErrorMessage(86038),
            safeWebQrAuthErrorMessage(-101),
            safeWebQrAuthErrorMessage(500),
            safeAppCredentialAuthError(-22003),
        )
        assertTrue(messages.none { it.contains(validKey) || it.contains("captcha_key") || it.contains("verify_code") })
        assertEquals("网页二维码已过期，请重新扫描", messages.first())
        assertTrue(messages.last().contains("B 站官方客户端或网页登录"))
        assertTrue(messages.last().contains("凭证未保存"))
    }

    @Test
    fun webQrServerErrorsIdentifyRequestStageWithoutEchoingSensitiveInputs() {
        val checkMessage = safeWebQrAuthErrorMessage(-400, WebQrAuthRequestStage.CHECK)
        val sceneMessage = safeWebQrAuthErrorMessage(-400, WebQrAuthRequestStage.SCENE)
        val confirmMessage = safeWebQrAuthErrorMessage(-400, WebQrAuthRequestStage.CONFIRM)

        assertEquals("检查二维码授权状态失败（错误码 -400）", checkMessage)
        assertEquals("读取网页授权场景失败（错误码 -400）", sceneMessage)
        assertEquals("提交授权确认失败（错误码 -400）", confirmMessage)
        listOf(checkMessage, sceneMessage, confirmMessage).forEach { message ->
            assertFalse(message.contains(validKey))
            assertFalse(message.contains("access_key"))
            assertFalse(message.contains("verify_code"))
        }
    }
}
