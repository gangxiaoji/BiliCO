package erl.bilico.data.session

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import erl.bilico.platform.PlatformContext
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

actual class AppCredentialVault actual constructor(context: PlatformContext) {
    actual val isSupported: Boolean = true
    private val appContext = context.androidContext
    private val alias = "bilico.webqr.app-credential.v1"
    private val lock = Any()

    actual fun read(accountMid: Long): AppCredential? = synchronized(lock) {
        if (accountMid <= 0L) return@synchronized null
        val file = credentialFile(accountMid)
        val backup = File(file.path + ".bak")
        if (!file.isFile && backup.isFile) backup.renameTo(file)
        if (!file.isFile) return@synchronized null
        runCatching {
            val encrypted = file.readBytes()
            require(encrypted.size > IV_LENGTH + 1)
            val iv = encrypted.copyOfRange(1, IV_LENGTH + 1)
            require(encrypted[0].toInt() == IV_LENGTH)
            val payload = Cipher.getInstance(TRANSFORMATION).run {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
                doFinal(encrypted.copyOfRange(IV_LENGTH + 1, encrypted.size))
            }
            val json = JSONObject(payload.toString(Charsets.UTF_8))
            val credential = AppCredential(
                accountMid = json.getLong("mid"),
                accessToken = json.getString("access"),
                refreshToken = json.getString("refresh"),
                csrf = json.getString("csrf"),
                expiresAtEpochSeconds = json.getLong("expires_at"),
            )
            validate(credential)
            credential.takeIf { it.accountMid == accountMid }
        }.getOrElse {
            file.delete()
            null
        }
    }

    actual fun write(credential: AppCredential): Unit = synchronized(lock) {
        validate(credential)
        val payload = JSONObject()
            .put("mid", credential.accountMid)
            .put("access", credential.accessToken)
            .put("refresh", credential.refreshToken)
            .put("csrf", credential.csrf)
            .put("expires_at", credential.expiresAtEpochSeconds)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, key())
        }
        val iv = cipher.iv
        require(iv.size == IV_LENGTH)
        val encrypted = cipher.doFinal(payload)
        val file = credentialFile(credential.accountMid)
        file.parentFile?.mkdirs()
        val temp = File.createTempFile("webqr-${credential.accountMid}-", ".tmp", file.parentFile)
        try {
            FileOutputStream(temp).use { output ->
                output.write(byteArrayOf(IV_LENGTH.toByte()))
                output.write(iv)
                output.write(encrypted)
                output.fd.sync()
            }
            val backup = File(file.path + ".bak")
            if (backup.exists() && !backup.delete()) error("无法更新 App 凭证")
            if (file.exists() && !file.renameTo(backup)) error("无法更新 App 凭证")
            if (!temp.renameTo(file)) {
                backup.renameTo(file)
                error("无法保存 App 凭证")
            }
            backup.delete()
        } finally {
            temp.delete()
        }
        Unit
    }

    actual fun remove(accountMid: Long) = synchronized(lock) {
        if (accountMid > 0L) {
            val file = credentialFile(accountMid)
            file.delete()
            File(file.path + ".bak").delete()
        }
    }

    private fun credentialFile(mid: Long) = File(appContext.noBackupFilesDir, "webqr-app-credential-$mid.bin")

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    private fun validate(credential: AppCredential) {
        require(credential.accountMid > 0L)
        require(credential.accessToken.isNotBlank() && credential.accessToken.length <= 4096)
        require(credential.refreshToken.isNotBlank() && credential.refreshToken.length <= 4096)
        require(credential.csrf.isNotBlank() && credential.csrf.length <= 512)
        require(credential.expiresAtEpochSeconds > 0L)
        require(listOf(credential.accessToken, credential.refreshToken, credential.csrf).none { value ->
            value.any { it.code < 0x20 || it == ';' || it == '\n' || it == '\r' }
        })
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_LENGTH_BITS = 128
    }
}
