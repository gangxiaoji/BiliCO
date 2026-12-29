package erl.bilico.data.network

import erl.bilico.platform.md5Hex
import io.ktor.http.Parameters
import io.ktor.http.formUrlEncode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AppCredentialProtocolTest {
    @Test
    fun phonePassportSignatureUsesNormalAndroidKeyAndSecondsTimestamp() {
        val signed = AppSignUtils.signForAndroidPhonePassportAt(
            mapOf(
                "username" to "alice+example",
                "dt" to "nonce+/",
            ),
            timestampSeconds = 1_700_000_000L,
        )

        assertEquals(AppSignUtils.ANDROID_APP_KEY, signed["appkey"])
        assertEquals("1700000000", signed["ts"])
        assertEquals("nonce+/", signed["dt"])
        val canonical = listOf(
            "appkey=${AppSignUtils.ANDROID_APP_KEY}",
            "dt=nonce%2B%2F",
            "ts=1700000000",
            "username=alice%2Bexample",
        ).joinToString("&")
        assertEquals(md5Hex(canonical + "560c52ccd288fed045859ed18bffd973"), signed["sign"])

        val qr = AppSignUtils.signForAndroidQrLogin(mapOf("username" to "alice+example"))
        assertEquals("783bbb7264451d82", qr["appkey"])
        assertNotEquals(signed["sign"], qr["sign"])
    }

    @Test
    fun webQrSignatureIncludesTimestampAndKeepsEmptyFieldsInCanonicalAndFormData() {
        val signed = AppSignUtils.signForAndroidQrLoginAt(
            mapOf(
                "env_key" to "",
                "verify_code" to "",
                "verify_key" to "",
            ),
            timestampSeconds = 1_700_000_000L,
        )

        assertEquals(AppSignUtils.ANDROID_LOGIN_APP_KEY, signed["appkey"])
        assertEquals("1700000000", signed["ts"])
        val canonical = listOf(
            "appkey=${AppSignUtils.ANDROID_LOGIN_APP_KEY}",
            "env_key=",
            "ts=1700000000",
            "verify_code=",
            "verify_key=",
        ).joinToString("&")
        assertEquals(md5Hex(canonical + "2653583c8873dea268ab9386918b1d65"), signed["sign"])

        val encodedForm = Parameters.build {
            signed.forEach { (key, value) -> append(key, value) }
        }.formUrlEncode()
        assertContains(encodedForm, "env_key=")
        assertContains(encodedForm, "verify_code=")
        assertContains(encodedForm, "verify_key=")
        assertContains(encodedForm, "ts=1700000000")
    }

    @Test
    fun passwordLoginSeparatesBuvidFromPassportDeviceIdentifiers() {
        val buvid = "buvid3_1234567890ABCDEFG"
        val deviceId = "0123456789abcdef0123456789abcdef00"
        val params = buildAppCredentialPasswordLoginParameters(
            buvid = buvid,
            deviceId = deviceId,
            encryptedPassword = "rsa+password/encoded=",
            encryptedDeviceNonce = "nonce+/=",
            username = "alice+example",
        )

        assertEquals("9210300", params["build"])
        assertEquals("android", params["mobi_app"])
        assertEquals(buvid, params["buvid"])
        assertEquals(buvid, params["local_id"])
        assertEquals(deviceId, params["bili_local_id"])
        assertEquals(deviceId, params["device_id"])
        assertNotEquals(buvid, params["device_id"])
        assertEquals("phone", params["device"])
        assertEquals("Android15android", params["device_platform"])
        assertEquals(AppSignUtils.percentEncode("nonce+/="), params["dt"])
        assertEquals(AppSignUtils.percentEncode("bilibili://pegasus/promo"), params["from_url"])
        assertFalse(params.containsKey("actionKey"))
        assertFalse(params.containsKey("login_session_id"))
    }

    @Test
    fun deviceNonceAndFromUrlRemainPreEncodedUntilFormEncoding() {
        val params = buildAppCredentialPasswordLoginParameters(
            buvid = "buvid3_1234567890ABCDEFG",
            deviceId = "0123456789abcdef0123456789abcdef00",
            encryptedPassword = "encrypted",
            encryptedDeviceNonce = "nonce+/=",
            username = "alice",
        )
        val encodedForm = Parameters.build {
            append("dt", params.getValue("dt"))
            append("from_url", params.getValue("from_url"))
        }.formUrlEncode()

        assertContains(encodedForm, "dt=nonce%252B%252F%253D")
        assertContains(encodedForm, "from_url=bilibili%253A%252F%252Fpegasus%252Fpromo")
    }

    @Test
    fun geetestCaptchaUsesCurrentOfficialV3Script() {
        val captcha = AppCredentialCaptchaChallenge(
            gt = "a".repeat(16),
            challenge = "b".repeat(16),
            recaptchaToken = "test-token",
        )

        val dataUrl = appCredentialGeeTestDataUrl(captcha)

        assertContains(dataUrl, "gt.0.5.0.js")
        assertFalse(dataUrl.contains("gt.0.4.js"))
    }

    @Test
    fun geetestBindModeOpensOnReadyWithoutAppendToAndFailsInFiniteTime() {
        val captcha = AppCredentialCaptchaChallenge(
            gt = "a".repeat(16),
            challenge = "b".repeat(16),
            recaptchaToken = "test-token",
        )

        val dataUrl = appCredentialGeeTestDataUrl(captcha)

        assertContains(dataUrl, "product%3A%22bind%22")
        assertContains(dataUrl, "https%3Atrue")
        assertContains(dataUrl, "c.verify%28%29")
        assertFalse(dataUrl.contains("appendTo"))
        assertContains(dataUrl, "window.addEventListener")
        assertContains(dataUrl, "script.onerror")
        assertContains(dataUrl, "setTimeout")
        assertContains(dataUrl, "onReady")
        assertContains(dataUrl, "onError")
        assertContains(dataUrl, "onClose")
        assertContains(dataUrl, "BILI_APPCAPTCHA_DIAG")
        assertContains(dataUrl, "BiliAppCredentialCaptchaDiagnosticBridge")
        assertContains(dataUrl, "window-error-type-")
        assertContains(dataUrl, "window-error-source-")
        assertContains(dataUrl, "script-load-start")
        assertContains(dataUrl, "init-callback")
        assertContains(dataUrl, "callback-timeout")
        assertContains(dataUrl, "ready-timeout")
        assertContains(dataUrl, "verify-error")
    }

    @Test
    fun serverErrorReportsWhichLoginStageFailedWithoutEchoingInputs() {
        val message = safeAppCredentialAuthError(-400, AppCredentialAuthStage.PASSWORD_LOGIN)

        assertContains(message, "密码登录")
        assertContains(message, "-400")
        assertFalse(message.contains("alice"))
        assertContains(safeAppCredentialAuthError(-22004), "重新登录 BiliCO")
        assertTrue(message.startsWith("密码登录阶段失败："))
    }
}
