package erl.bilico.data.network

/** App credential login is intentionally available only in the Android fork. */
actual fun encryptBiliAppPassword(publicKeyPem: String, salt: String, password: String): String =
    error("BiliCO App 凭证登录仅支持 Android")
