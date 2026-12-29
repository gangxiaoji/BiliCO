package erl.bilico.data.network

import erl.bilico.data.session.AppCredential

/** Accepts only the two exact Bilibili web-login QR page URLs; never opens arbitrary QR links. */
data class WebQrLoginCode private constructor(val key: String) {
    override fun toString(): String = "WebQrLoginCode(<redacted>)"

    companion object {
        private const val ACCOUNT_SCAN_PREFIX = "https://account.bilibili.com/h5/account-h5/auth/scan-web"
        private const val PASSPORT_SCAN_PREFIX = "https://passport.bilibili.com/h5-app/passport/login/scan"
        private val KEY_PATTERN = Regex("[A-Za-z0-9_-]{32}")

        fun parse(rawValue: String): WebQrLoginCode {
            fun invalid(): Nothing = throw IllegalArgumentException("仅支持 B 站网页登录二维码")

            if (rawValue.isBlank() || rawValue != rawValue.trim() || rawValue.length > 4096) invalid()
            if (rawValue.any { it.isWhitespace() || it.code < 0x20 || it == '\\' || it == '#' }) invalid()
            val prefix = when {
                rawValue.startsWith(ACCOUNT_SCAN_PREFIX) -> ACCOUNT_SCAN_PREFIX
                rawValue.startsWith(PASSPORT_SCAN_PREFIX) -> PASSPORT_SCAN_PREFIX
                else -> invalid()
            }
            val suffix = rawValue.substring(prefix.length)
            if (!suffix.startsWith('?') || suffix.length == 1) invalid()

            val queryParts = suffix.substring(1).split('&')
            if (queryParts.any { it.isEmpty() }) invalid()
            var qrKey: String? = null
            for (part in queryParts) {
                val equalsAt = part.indexOf('=')
                if (equalsAt <= 0) invalid()
                val name = part.substring(0, equalsAt)
                val value = part.substring(equalsAt + 1)
                if (name.contains('%') || name.contains('+')) invalid()
                if (name == "qrcode_key") {
                    if (qrKey != null) invalid()
                    qrKey = value
                }
            }
            val key = qrKey ?: invalid()
            if (!KEY_PATTERN.matches(key)) invalid()
            return WebQrLoginCode(key)
        }

        fun firstValidCandidate(rawValues: Iterable<String>): String? {
            for (rawValue in rawValues) {
                try {
                    parse(rawValue)
                    return rawValue
                } catch (_: IllegalArgumentException) {
                    // Ignore unrelated QR payloads and keep looking for a Bilibili web-login code.
                }
            }
            return null
        }
    }
}

/** Ephemeral authorization snapshot; App tokens are never copied to the active CookieStore or TV keys. */
data class WebQrAuthCredentials(
    val accountMid: Long,
    val accountName: String,
    val appAccessToken: String,
    val csrf: String,
    val buvid: String,
) {
    override fun toString(): String = "WebQrAuthCredentials(<redacted>)"
}

internal fun buildWebQrAuthCredentials(
    accountMid: Long,
    accountName: String,
    appCredential: AppCredential?,
    buvid: String,
): WebQrAuthCredentials? {
    if (accountMid <= 0L || appCredential == null || appCredential.accountMid != accountMid) return null
    if (!isSafeCredentialValue(appCredential.accessToken) || !isSafeCredentialValue(appCredential.csrf)) return null
    return WebQrAuthCredentials(
        accountMid = accountMid,
        accountName = accountName.take(120),
        appAccessToken = appCredential.accessToken,
        csrf = appCredential.csrf,
        buvid = buvid.takeIf { isSafeCredentialValue(it) } ?: "0",
    )
}

private fun isSafeCredentialValue(value: String): Boolean =
    value.isNotBlank() && value.length <= 4096 && value.none { it.code < 0x20 || it == ';' || it == '\r' || it == '\n' }

internal fun isAllowedWebQrAuthEndpoint(
    scheme: String,
    host: String,
    effectivePort: Int,
    path: String,
): Boolean = scheme == "https" &&
    host == "passport.bilibili.com" &&
    effectivePort == 443 &&
    path in setOf(
        "/x/passport-login/web/qrcode/check",
        "/x/passport-login/web/qrcode/scene",
        "/x/passport-login/web/qrcode/confirm",
    )

internal fun isAllowedAppCredentialEndpoint(
    scheme: String,
    host: String,
    effectivePort: Int,
    path: String,
): Boolean = scheme == "https" &&
    host == "passport.bilibili.com" &&
    effectivePort == 443 &&
    path in setOf(
        "/x/passport-login/web/key",
        "/x/passport-login/oauth2/login",
        "/x/passport-login/oauth2/refresh_token",
        "/x/passport-login/oauth2/access_token",
        "/x/safecenter/user/info",
        "/x/safecenter/captcha/pre",
        "/x/safecenter/common/sms/send",
        "/x/safecenter/login/tel/verify",
        "/x/safecenter/user_device/verify",
    )

enum class WebQrAuthRequestStage(val userLabel: String) {
    CHECK("检查二维码授权状态"),
    SCENE("读取网页授权场景"),
    CONFIRM("提交授权确认"),
}

internal fun safeWebQrAuthErrorMessage(
    code: Int,
    requestStage: WebQrAuthRequestStage? = null,
): String = when (code) {
    86038 -> "网页二维码已过期，请重新扫描"
    -101 -> "App 凭证已失效，请重新登录 App 账号或绑定"
    else -> if (code == Int.MIN_VALUE) {
        "授权请求失败，请稍后重试"
    } else {
        requestStage?.let { "${it.userLabel}失败（错误码 $code）" } ?: "授权请求失败（错误码 $code）"
    }
}
