package erl.bilico.data.network

/** Only the Bilibili web-login QR page is accepted; arbitrary QR URLs are never opened. */
data class WebQrLoginCode private constructor(val key: String) {
    override fun toString(): String = "WebQrLoginCode(<redacted>)"

    companion object {
        private const val EXPECTED_PREFIX =
            "https://account.bilibili.com/h5/account-h5/auth/scan-web"
        private val KEY_PATTERN = Regex("[A-Za-z0-9_-]{16,256}")

        fun parse(rawValue: String): WebQrLoginCode {
            fun invalid(): Nothing = throw IllegalArgumentException("仅支持 B 站网页登录二维码")

            if (rawValue.isBlank() || rawValue != rawValue.trim() || rawValue.length > 4096) invalid()
            if (rawValue.any { it.isWhitespace() || it.code < 0x20 || it == '\\' || it == '#' }) invalid()
            if (!rawValue.startsWith(EXPECTED_PREFIX)) invalid()

            val suffix = rawValue.substring(EXPECTED_PREFIX.length)
            if (!suffix.startsWith('?') || suffix.length == 1) invalid()

            val queryParts = suffix.substring(1).split('&')
            if (queryParts.any { it.isEmpty() }) invalid()

            var qrKey: String? = null
            for (part in queryParts) {
                val equalsAt = part.indexOf('=')
                if (equalsAt <= 0) invalid()
                val name = part.substring(0, equalsAt)
                val value = part.substring(equalsAt + 1)
                // Encoded aliases for qrcode_key are rejected rather than normalized ambiguously.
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
    }
}

/** A short-lived read-only snapshot. It is never written back to CookieStore or token storage. */
data class WebQrAuthCredentials(
    val accountMid: Long,
    val accountName: String,
    val sessData: String,
    val csrf: String,
    val buvid: String,
) {
    internal val cookieHeader: String
        get() = "SESSDATA=$sessData; bili_jct=$csrf"

    override fun toString(): String = "WebQrAuthCredentials(<redacted>)"
}

internal fun buildWebQrAuthCredentials(
    accountMid: Long,
    accountName: String,
    cookies: Map<String, String>,
): WebQrAuthCredentials? {
    if (accountMid <= 0L) return null
    val sessData = cookies["SESSDATA"]?.takeIf(::isSafeCookieValue) ?: return null
    val csrf = cookies["bili_jct"]?.takeIf(::isSafeCookieValue) ?: return null
    val buvid = cookies["buvid3"]?.takeIf(::isSafeCookieValue).orEmpty().ifBlank { "0" }
    return WebQrAuthCredentials(
        accountMid = accountMid,
        accountName = accountName.take(120),
        sessData = sessData,
        csrf = csrf,
        buvid = buvid,
    )
}

private fun isSafeCookieValue(value: String): Boolean =
    value.isNotBlank() && value.none { it == ';' || it == '\r' || it == '\n' || it.code < 0x20 }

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

internal fun safeWebQrAuthErrorMessage(code: Int): String = when (code) {
    86038 -> "网页二维码已过期，请重新扫描"
    -101 -> "当前 B 站登录状态已失效，请重新登录"
    else -> if (code == Int.MIN_VALUE) "授权请求失败，请稍后重试" else "授权请求失败（错误码 $code）"
}
