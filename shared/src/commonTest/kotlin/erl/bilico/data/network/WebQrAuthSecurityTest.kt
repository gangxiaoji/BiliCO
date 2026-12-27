package erl.bilico.data.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class WebQrAuthSecurityTest {
    private val validKey = "Abcdefghijklmnop_123"
    private val validUrl = "https://account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=$validKey"

    @Test
    fun acceptsOnlyTheExactBilibiliWebLoginQrUrl() {
        assertEquals(validKey, WebQrLoginCode.parse(validUrl).key)
        assertEquals(
            validKey,
            WebQrLoginCode.parse("$validUrl&source=browser").key,
        )
    }

    @Test
    fun rejectsNonBilibiliAndLookalikeUrls() {
        listOf(
            "http://account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=$validKey",
            "https://account.bilibili.com.evil.test/h5/account-h5/auth/scan-web?qrcode_key=$validKey",
            "https://evil.test@account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=$validKey",
            "https://account.bilibili.com:443/h5/account-h5/auth/scan-web?qrcode_key=$validKey",
            "https://www.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=$validKey",
            "https://account.bilibili.com/h5/account-h5/auth/scan-web/extra?qrcode_key=$validKey",
            "https://account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=$validKey#fragment",
            "https://account.bilibili.com/h5/account-h5/auth/scan-web%3Fqrcode_key=$validKey",
        ).forEach { raw -> assertFailsWith<IllegalArgumentException> { WebQrLoginCode.parse(raw) } }
    }

    @Test
    fun rejectsMissingDuplicateEncodedAndMalformedQrKeys() {
        listOf(
            "https://account.bilibili.com/h5/account-h5/auth/scan-web?source=browser",
            "$validUrl&qrcode_key=$validKey",
            "https://account.bilibili.com/h5/account-h5/auth/scan-web?%71rcode_key=$validKey",
            "https://account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=short",
            "https://account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=${"a".repeat(257)}",
            "https://account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=${"a".repeat(15)}!",
            "https://account.bilibili.com/h5/account-h5/auth/scan-web?qrcode_key=$validKey&",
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
    fun onlyMinimalCurrentSessionCookiesArePreparedAndUnsafeValuesAreRejected() {
        val credentials = assertNotNull(buildWebQrAuthCredentials(
            accountMid = 42L,
            accountName = "BiliCO User",
            cookies = mapOf(
                "SESSDATA" to "sess-token",
                "bili_jct" to "csrf-token",
                "DedeUserID" to "42",
                "sid" to "other-cookie",
            ),
        ))
        assertEquals("SESSDATA=sess-token; bili_jct=csrf-token", credentials.cookieHeader)
        assertFalse(credentials.cookieHeader.contains("DedeUserID"))
        assertFalse(credentials.cookieHeader.contains("other-cookie"))
        assertNull(
            buildWebQrAuthCredentials(42L, "user", mapOf("SESSDATA" to "bad;cookie", "bili_jct" to "csrf")),
        )
        assertNull(buildWebQrAuthCredentials(42L, "user", mapOf("SESSDATA" to "sess")))
    }

    @Test
    fun sensitiveQrAndCredentialObjectsRedactTheirStringRepresentations() {
        val loginCode = WebQrLoginCode.parse(validUrl)
        val credentials = assertNotNull(buildWebQrAuthCredentials(
            accountMid = 42L,
            accountName = "BiliCO User",
            cookies = mapOf("SESSDATA" to "private-session", "bili_jct" to "private-csrf"),
        ))

        assertFalse(loginCode.toString().contains(validKey))
        assertFalse(credentials.toString().contains("private-session"))
        assertFalse(credentials.toString().contains("private-csrf"))
        assertFalse(credentials.toString().contains("BiliCO User"))
    }

    @Test
    fun passportEndpointAllowlistIsExactHttpsHostPortAndPath() {
        assertTrue(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/qrcode/check"))
        assertTrue(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/qrcode/scene"))
        assertTrue(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/qrcode/confirm"))
        assertFalse(isAllowedWebQrAuthEndpoint("http", "passport.bilibili.com", 80, "/x/passport-login/web/qrcode/check"))
        assertFalse(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com.evil.test", 443, "/x/passport-login/web/qrcode/check"))
        assertFalse(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 444, "/x/passport-login/web/qrcode/check"))
        assertFalse(isAllowedWebQrAuthEndpoint("https", "passport.bilibili.com", 443, "/x/passport-login/web/qrcode/poll"))
    }

    @Test
    fun safeErrorMappingDoesNotExposeRawQuerySecrets() {
        val messages = listOf(
            safeWebQrAuthErrorMessage(86038),
            safeWebQrAuthErrorMessage(-101),
            safeWebQrAuthErrorMessage(500),
        )
        assertTrue(messages.none { it.contains(validKey) || it.contains("captcha_key") || it.contains("verify_code") })
        assertEquals("网页二维码已过期，请重新扫描", messages.first())
    }
}
