package erl.bilico.data.session

import androidx.datastore.preferences.core.edit
import erl.bilico.data.biliDataStore
import erl.bilico.data.longPreferencesKey
import erl.bilico.data.network.AppCredentialApi
import erl.bilico.data.network.AppCredentialAuthException
import erl.bilico.data.network.AppCredentialCaptchaChallenge
import erl.bilico.data.network.AppCredentialCaptchaProof
import erl.bilico.data.network.AppCredentialLoginChallenge
import erl.bilico.data.network.AppCredentialPendingSms
import erl.bilico.platform.currentTimeMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AppCredentialRepository(
    private val context: erl.bilico.platform.PlatformContext,
    private val session: SessionRepository,
    private val api: AppCredentialApi,
) {
    private val vault = AppCredentialVault(context)
    private val refreshMutex = Mutex()
    private val activeCredentialMutex = Mutex()
    private var activeCredentialMidCache: Long? = null
    private var activeCredentialMidLoaded = false

    fun supportsAppCredentialLogin(): Boolean = vault.isSupported

    fun hasCredentialForCurrentAccount(): Boolean {
        val account = session.account.value ?: return false
        if (!session.isLoggedIn() || session.mid() != account.mid) return false
        return vault.read(account.mid)?.accountMid == account.mid
    }

    suspend fun hasCredentialForAuthorization(): Boolean {
        val activeMid = readActiveCredentialMid()
        val selectedMid = authorizationCredentialMids(activeMid)
            .firstOrNull { mid -> vault.read(mid)?.accountMid == mid }
            ?: return false
        if (activeMid != selectedMid) persistActiveCredentialMid(selectedMid)
        return true
    }

    fun matchesCurrentCredential(accountMid: Long, accessToken: String): Boolean {
        if (activeCredentialMidLoaded && activeCredentialMidCache != accountMid) return false
        val stored = vault.read(accountMid) ?: return false
        return stored.accountMid == accountMid && stored.accessToken == accessToken
    }

    suspend fun currentCredentialForAuthorization(): AppCredential? = refreshMutex.withLock {
        val activeMid = readActiveCredentialMid()
        val selectedMid = authorizationCredentialMids(activeMid)
            .firstOrNull { mid -> vault.read(mid)?.accountMid == mid }
            ?: return@withLock null
        persistActiveCredentialMid(selectedMid)
        var credential = vault.read(selectedMid)?.takeIf { it.accountMid == selectedMid } ?: return@withLock null
        val nowSeconds = currentTimeMillis() / 1000L
        if (credential.expiresAtEpochSeconds <= nowSeconds + REFRESH_BEFORE_SECONDS) {
            try {
                val refreshed = api.refresh(credential, currentBuvid())
                if (refreshed.accountMid != selectedMid || activeCredentialMidCache != selectedMid) {
                    throw IllegalStateException("App 授权账号已变化，未使用或保存凭证")
                }
                vault.write(refreshed)
                credential = refreshed
            } catch (error: AppCredentialAuthException) {
                if (error.code == -101) {
                    vault.remove(selectedMid)
                    if (activeCredentialMidCache == selectedMid) persistActiveCredentialMid(null)
                }
                throw error
            }
        }
        if (activeCredentialMidCache != selectedMid) return@withLock null
        credential
    }

    suspend fun loginForCurrentAccount(username: String, password: String): AppCredential = refreshMutex.withLock {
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
        persistActiveCredentialMid(credential.accountMid)
        credential
    }

    suspend fun loginAppAccount(username: String, password: String): AppCredential = refreshMutex.withLock {
        val credential = api.loginWithPassword(username, password, currentBuvid())
        require(credential.accountMid > 0L) { "App 登录未返回有效 UID；凭证未保存" }
        vault.write(credential)
        persistActiveCredentialMid(credential.accountMid)
        credential
    }

    suspend fun prepareSmsCaptchaForAppLogin(): AppCredentialCaptchaChallenge =
        api.prepareSmsCaptcha(currentBuvid())

    suspend fun sendSmsCodeForAppLogin(
        challenge: AppCredentialLoginChallenge,
        captcha: AppCredentialCaptchaChallenge,
        proof: AppCredentialCaptchaProof,
    ): AppCredentialPendingSms = api.sendSmsCode(challenge, captcha, proof, currentBuvid())

    suspend fun verifySmsCodeForAppLogin(
        pending: AppCredentialPendingSms,
        code: String,
    ): AppCredential = refreshMutex.withLock {
        val credential = api.verifySmsCode(pending, code, currentBuvid())
        require(credential.accountMid > 0L) { "验证未返回有效 UID；凭证未保存" }
        vault.write(credential)
        persistActiveCredentialMid(credential.accountMid)
        credential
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
    ): AppCredential = refreshMutex.withLock {
        requireCurrentAccount(expectedMid)
        val credential = api.verifySmsCode(pending, code, currentBuvid())
        if (credential.accountMid != expectedMid) {
            throw IllegalArgumentException("验证返回账号与当前 BiliCO 账号不匹配；凭证未保存")
        }
        requireCurrentAccount(expectedMid)
        vault.write(credential)
        persistActiveCredentialMid(credential.accountMid)
        credential
    }

    fun removeCurrentAccountCredential(): Boolean {
        val mid = session.account.value?.mid?.takeIf { it > 0L } ?: session.mid().takeIf { it > 0L }
            ?: return false
        vault.remove(mid)
        return true
    }

    private suspend fun currentBuvid(): String = session.ensureBuvid()

    private suspend fun authorizationCredentialMids(activeMid: Long?): List<Long> {
        val account = session.account.value
        val cookieMid = account?.mid?.takeIf { session.isLoggedIn() && session.mid() == it }
        return appCredentialAuthorizationCandidates(activeMid, cookieMid)
    }

    private suspend fun readActiveCredentialMid(): Long? = activeCredentialMutex.withLock {
        if (!activeCredentialMidLoaded) {
            activeCredentialMidCache = context.biliDataStore.data.first()[KEY_ACTIVE_CREDENTIAL_MID]
                ?.takeIf { it > 0L }
            activeCredentialMidLoaded = true
        }
        activeCredentialMidCache
    }

    private suspend fun persistActiveCredentialMid(mid: Long?) = activeCredentialMutex.withLock {
        context.biliDataStore.edit { preferences ->
            if (mid != null && mid > 0L) preferences[KEY_ACTIVE_CREDENTIAL_MID] = mid
            else preferences.remove(KEY_ACTIVE_CREDENTIAL_MID)
        }
        activeCredentialMidCache = mid?.takeIf { it > 0L }
        activeCredentialMidLoaded = true
    }

    private fun isSameCurrentAccount(expectedMid: Long): Boolean =
        session.isLoggedIn() && session.mid() == expectedMid && session.account.value?.mid == expectedMid

    private fun requireCurrentAccount(expectedMid: Long) {
        if (expectedMid <= 0L || !isSameCurrentAccount(expectedMid)) {
            throw IllegalStateException("BiliCO 当前账号已变化；未保存独立凭证")
        }
    }

    private companion object {
        val KEY_ACTIVE_CREDENTIAL_MID = longPreferencesKey("app_credential_active_mid")
        const val REFRESH_BEFORE_SECONDS = 300L
    }
}

internal fun appCredentialAuthorizationCandidates(activeMid: Long?, cookieAccountMid: Long?): List<Long> =
    listOfNotNull(activeMid, cookieAccountMid).filter { it > 0L }.distinct()
