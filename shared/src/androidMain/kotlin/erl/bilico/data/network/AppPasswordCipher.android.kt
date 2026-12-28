package erl.bilico.data.network

import android.util.Base64
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher

actual fun encryptBiliAppPassword(publicKeyPem: String, salt: String, password: String): String {
    require(publicKeyPem.isNotBlank() && password.isNotEmpty())
    val encodedKey = publicKeyPem
        .replace("-----BEGIN PUBLIC KEY-----", "")
        .replace("-----END PUBLIC KEY-----", "")
        .filterNot(Char::isWhitespace)
    val keyBytes = Base64.decode(encodedKey, Base64.DEFAULT)
    val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE, publicKey)
    return Base64.encodeToString(cipher.doFinal((salt + password).toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
}
