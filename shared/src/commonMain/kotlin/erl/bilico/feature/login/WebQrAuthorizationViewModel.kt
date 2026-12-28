package erl.bilico.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import erl.bilico.data.network.AppCredentialAuthException
import erl.bilico.data.network.WebQrAuthApi
import erl.bilico.data.network.WebQrAuthCredentials
import erl.bilico.data.network.WebQrAuthEnvironment
import erl.bilico.data.network.WebQrAuthException
import erl.bilico.data.network.WebQrAuthScene
import erl.bilico.data.network.WebQrLoginCode
import erl.bilico.data.network.buildWebQrAuthCredentials
import erl.bilico.data.session.AppCredentialRepository
import erl.bilico.data.session.SessionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class WebQrAuthStage { IDLE, LOADING, READY, CONFIRMING, SUCCESS, ERROR }

data class WebQrAuthUiState(
    val stage: WebQrAuthStage = WebQrAuthStage.IDLE,
    val accountMid: Long = 0L,
    val accountName: String = "",
    val scene: WebQrAuthScene? = null,
    val selectedEnvironmentKey: String? = null,
    val transient: Boolean = false,
    val locationConfirmationRequired: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
)

class WebQrAuthorizationViewModel(
    private val session: SessionRepository,
    private val api: WebQrAuthApi,
    private val appCredentials: AppCredentialRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(WebQrAuthUiState())
    val state: StateFlow<WebQrAuthUiState> = _state.asStateFlow()

    private var activeKey: String? = null
    private var activeCredentials: WebQrAuthCredentials? = null
    private var requestJob: Job? = null

    fun acceptScannedValue(rawValue: String) {
        if (_state.value.stage == WebQrAuthStage.LOADING || _state.value.stage == WebQrAuthStage.CONFIRMING) return
        val loginCode = try {
            WebQrLoginCode.parse(rawValue)
        } catch (_: IllegalArgumentException) {
            resetWithError("仅支持 B 站网页登录二维码")
            return
        }
        val account = session.account.value
        if (account == null || !session.isLoggedIn() || session.mid() != account.mid) {
            resetWithError("请先登录 BiliCO，再扫描网页登录授权二维码")
            return
        }

        requestJob?.cancel()
        activeKey = loginCode.key
        activeCredentials = null
        _state.value = WebQrAuthUiState(
            stage = WebQrAuthStage.LOADING,
            accountMid = account.mid,
            accountName = account.name,
            statusMessage = "正在读取网页授权信息…",
        )
        requestJob = viewModelScope.launch {
            try {
                val credentials = currentCredentials()
                if (credentials == null) {
                    resetWithError("请先为当前 BiliCO 账号绑定独立 App 凭证")
                    return@launch
                }
                activeCredentials = credentials
                val scene = api.loadScene(loginCode.key, credentials)
                if (!isCurrentSession(credentials)) {
                    resetWithError("BiliCO 当前账号已变化，请重新扫描授权二维码")
                    return@launch
                }
                val selected = if (scene.requiresEnvironment && scene.environments.size == 1) {
                    scene.environments.single().key
                } else {
                    null
                }
                _state.value = _state.value.copy(
                    stage = WebQrAuthStage.READY,
                    scene = scene,
                    selectedEnvironmentKey = selected,
                    transient = false,
                    statusMessage = null,
                    errorMessage = null,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: AppCredentialAuthException) {
                resetWithError(error.message ?: "App 凭证失效，请重新绑定")
            } catch (error: WebQrAuthException) {
                resetWithError(error.message ?: "授权请求失败，请稍后重试")
            } catch (_: Exception) {
                resetWithError("无法读取网页授权信息，请检查网络后重新扫描")
            }
        }
    }

    fun selectEnvironment(environment: WebQrAuthEnvironment) {
        val current = _state.value
        if (current.stage == WebQrAuthStage.READY && current.scene?.environments?.any { it.key == environment.key } == true) {
            _state.value = current.copy(selectedEnvironmentKey = environment.key, errorMessage = null)
        }
    }

    fun toggleTransient() {
        val current = _state.value
        if (current.stage == WebQrAuthStage.READY && current.scene?.allowTransient == true) {
            _state.value = current.copy(transient = !current.transient)
        }
    }

    fun requestConfirmation() {
        val current = _state.value
        val scene = current.scene ?: return
        if (current.stage != WebQrAuthStage.READY) return
        if (scene.requiresPhoneVerification) {
            _state.value = current.copy(
                errorMessage = "该二维码要求额外手机号验证；此入口暂不支持此验证，未提交授权。请用 B 站官方客户端或网页完成此次授权。",
            )
            return
        }
        if (scene.requiresEnvironment && current.selectedEnvironmentKey == null) {
            _state.value = current.copy(errorMessage = "请选择本次登录环境")
            return
        }
        if (scene.locationDiffers && !current.locationConfirmationRequired) {
            _state.value = current.copy(locationConfirmationRequired = true, errorMessage = null)
            return
        }
        performConfirmation(current)
    }

    fun backFromLocationConfirmation() {
        val current = _state.value
        if (current.stage == WebQrAuthStage.READY) {
            _state.value = current.copy(locationConfirmationRequired = false)
        }
    }

    fun dismiss() {
        if (_state.value.stage == WebQrAuthStage.CONFIRMING) return
        requestJob?.cancel()
        requestJob = null
        activeKey = null
        activeCredentials = null
        _state.value = WebQrAuthUiState()
    }

    fun stop() {
        requestJob?.cancel()
        requestJob = null
        activeKey = null
        activeCredentials = null
        _state.value = WebQrAuthUiState()
    }

    private fun performConfirmation(current: WebQrAuthUiState) {
        val key = activeKey ?: return
        val credentials = activeCredentials ?: return
        val scene = current.scene ?: return
        if (!isCurrentSession(credentials)) {
            resetWithError("BiliCO 当前账号已变化，请重新扫描授权二维码")
            return
        }
        _state.value = current.copy(
            stage = WebQrAuthStage.CONFIRMING,
            locationConfirmationRequired = false,
            errorMessage = null,
            statusMessage = "正在向 B 站 Passport 确认授权…",
        )
        requestJob = viewModelScope.launch {
            try {
                api.confirm(
                    qrcodeKey = key,
                    credentials = credentials,
                    transient = current.transient,
                    environmentKey = current.selectedEnvironmentKey,
                )
                if (!isCurrentSession(credentials)) {
                    resetWithError("授权已完成；BiliCO 当前登录态未被修改")
                    return@launch
                }
                _state.value = _state.value.copy(
                    stage = WebQrAuthStage.SUCCESS,
                    statusMessage = "网页端授权成功。BiliCO 当前登录态保持不变。",
                    errorMessage = null,
                )
                activeKey = null
                activeCredentials = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: WebQrAuthException) {
                _state.value = _state.value.copy(
                    stage = WebQrAuthStage.ERROR,
                    statusMessage = null,
                    errorMessage = error.message ?: "授权请求失败，请稍后重试",
                )
            } catch (_: Exception) {
                _state.value = _state.value.copy(
                    stage = WebQrAuthStage.ERROR,
                    statusMessage = null,
                    errorMessage = "确认请求未收到有效响应。请先检查目标网页登录状态，再决定是否重试。",
                )
            }
        }
    }

    private suspend fun currentCredentials(): WebQrAuthCredentials? {
        val account = session.account.value ?: return null
        if (!session.isLoggedIn() || session.mid() != account.mid) return null
        val appCredential = appCredentials.currentCredentialForAuthorization() ?: return null
        return buildWebQrAuthCredentials(
            accountMid = account.mid,
            accountName = account.name,
            appCredential = appCredential,
            buvid = session.webCookies()["buvid3"].orEmpty(),
        )
    }

    private fun isCurrentSession(credentials: WebQrAuthCredentials): Boolean =
        session.isLoggedIn() &&
            session.mid() == credentials.accountMid &&
            session.account.value?.mid == credentials.accountMid &&
            appCredentials.matchesCurrentCredential(credentials.accountMid, credentials.appAccessToken)

    private fun resetWithError(message: String) {
        requestJob = null
        activeKey = null
        activeCredentials = null
        _state.value = WebQrAuthUiState(stage = WebQrAuthStage.ERROR, errorMessage = message)
    }
}
