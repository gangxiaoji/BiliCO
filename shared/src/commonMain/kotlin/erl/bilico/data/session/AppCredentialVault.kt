package erl.bilico.data.session

import erl.bilico.platform.PlatformContext

/** Only the independent Android App credential needed for Web QR authorization. */
data class AppCredential(
    val accountMid: Long,
    val accessToken: String,
    val refreshToken: String,
    val csrf: String,
    val expiresAtEpochSeconds: Long,
) {
    override fun toString(): String = "AppCredential(<redacted>)"
}

/** Android stores this record encrypted with an Android Keystore key in no-backup storage. */
expect class AppCredentialVault(context: PlatformContext) {
    val isSupported: Boolean
    fun read(accountMid: Long): AppCredential?
    fun write(credential: AppCredential)
    fun remove(accountMid: Long)
}
