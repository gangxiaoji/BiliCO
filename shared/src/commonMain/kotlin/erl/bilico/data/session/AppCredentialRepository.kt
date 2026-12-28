package erl.bilico.data.session

import erl.bilico.data.network.AppCredentialApi
import erl.bilico.data.network.AppCredentialAuthException
import erl.bilico.data.network.AppCredentialCaptchaChallenge
import erl.bilico.data.network.AppCredentialCaptchaProof
import erl.bilico.data.network.AppCredentialLoginChallenge
import erl.bilico.data.network.AppCredentialPendingSms
import erl.bilico.platform.currentTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AppCredentialRepository(
    context: erl.bilico.platform.PlatformContext,
    private val session: SessionRepository,
    private val api: AppCredentialApi,
) {
    private val vault = AppCredentialVault(context)
    private val refreshMutex = Mutex()

    fun hasCredentialForCurrentAccount(): Boolean {
        val account = session.account.value ?: return false
        if (!session.isLoggedIn() || session.mid() != account.mid) return false
        return vault.read(account.mid)?.accountMid == account.mid
    }

    fun matchesCurrentCredential(accountMid: Long, accessToken: String): Boolean {
        if (!isSameCurrentAccount(accountMid)) return false
        val stored = vault.read(accountMid) ?: return false
        return stored.accountMid == accountMid && stored.accessToken == accessToken
    }

    suspend fun currentCredentialForAuthorization(): AppCredential? = refreshMutex.withLock {
        val account = session.account.value ?: return@withLock null
        if (!session.isLoggedIn() || session.mid() != account.mid) return@withLock null
        var credential = vault.read(account.mid)?.takeIf { it.accountMid == account.mid } ?: return@withLock null
        val nowSeconds = currentTimeMillis() / 1000L
        if (credential.expiresAtEpochSeconds <= nowSeconds + REFRESH_BEFORE_SECONDS) {
            try {
                val refreshed = api.refresh(credential, currentBuvid())
                if (refreshed.accountMid != account.mid || !isSameCurrentAccount(account.mid)) {
                    throw IllegalStateException("BiliCO 当前账号已变化，未使用或保存 App 凭证")
                }
                vault.write(refreshed)
                credential = refreshed
            } catch (error: AppCredentialAuthException) {
                if (error.code == -101) vault.remove(account.mid)
                throw error
            }
        }
        if (!isSameCurrentAccount(account.mid)) return@withLock null
        credential
    }

    suspend fun loginForCurrentAccount(username: String, password: String): AppCredential {
        val account = session.account.value ?: error("请先登录 BiliCO")
        if (!session.isLoggedIn() || session.mid() != account.mid) error("当前 BiliCO 登录态无效，请重新登录")
        val credential = api.loginWithPassword(username, password, currentBuvid())
        if (credential.accountMid != account.mid) {
            throw IllegalArgumentException("登录返回的 B 站账号与当前 BiliCO 账号不一致；未保存凭证，也未更改当前登录态")
        }
        if (!isSameCurrentAccount(account.mid)) {
            throw IllegalStateException("登录期间 BiliCO 当前账号已变化；未保存凭证，也未更改当前登录态")
        }
        vault.write(credential)
        return credential
    }

    suspend fun prepareSmsCaptcha(expectedMid: Long): AppCredentialCaptchaChallenge {
        requireCurrentAccount(expectedMid)
        val captcha = api.prepareSmsCaptcha(currentBuvid())
        requireCurrentAccount(expectedMid)
        return captcha
    }

    suspend fun sendSmsCode(
        expectedMid: Long,
        challenge: AppCredentialLoginChallenge,
        captcha: AppCredentialCaptchaChallenge,
        proof: AppCredentialCaptchaProof,
    ): AppCredentialPendingSms {
        requireCurrentAccount(expectedMid)
        val pending = api.sendSmsCode(challenge, captcha, proof, currentBuvid())
        requireCurrentAccount(expectedMid)
        return pending
    }

    suspend fun verifySmsCode(
        expectedMid: Long,
        pending: AppCredentialPendingSms,
        code: String,
    ): AppCredential {
        requireCurrentAccount(expectedMid)
        val credential = api.verifySmsCode(pending, code, currentBuvid())
        if (credential.accountMid != expectedMid) {
            throw IllegalArgumentException("验证返回账号与当前 BiliCO 账号不匹配；凭证未保存")
        }
        requireCurrentAccount(expectedMid)
        vault.write(credential)
        return credential
    }

    fun removeCurrentAccountCredential(): Boolean {
        val mid = session.account.value?.mid?.takeIf { it > 0L } ?: session.mid().takeIf { it > 0L }
            ?: return false
        vault.remove(mid)
        return true
    }

    private fun currentBuvid(): String = session.webCookies()["buvid3"].orEmpty()

    private fun isSameCurrentAccount(expectedMid: Long): Boolean =
        session.isLoggedIn() && session.mid() == expectedMid && session.account.value?.mid == expectedMid

    private fun requireCurrentAccount(expectedMid: Long) {
        if (expectedMid <= 0L || !isSameCurrentAccount(expectedMid)) {
            throw IllegalStateException("BiliCO 当前账号已变化；未保存独立凭证")
        }
    }

    private companion object {
        const val REFRESH_BEFORE_SECONDS = 300L
    }
}
