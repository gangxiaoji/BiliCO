package erl.bilico.data.network

/** Encrypts the Bilibili App password payload with the public key returned for this login attempt. */
expect fun encryptBiliAppPassword(publicKeyPem: String, salt: String, password: String): String
