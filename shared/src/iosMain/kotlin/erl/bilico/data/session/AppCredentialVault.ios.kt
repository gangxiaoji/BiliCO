package erl.bilico.data.session

import erl.bilico.platform.PlatformContext

/** The App credential feature is intentionally Android-only. */
actual class AppCredentialVault actual constructor(context: PlatformContext) {
    actual val isSupported: Boolean = false
    actual fun read(accountMid: Long): AppCredential? = null
    actual fun write(credential: AppCredential) {
        error("BiliCO App 凭证仅支持 Android")
    }
    actual fun remove(accountMid: Long) = Unit
}
