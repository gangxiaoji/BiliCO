package erl.bilico.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** 跨平台 WebView 控制器：支持前进/后退检测、页内返回、原地刷新以及即时读取当前 Cookie。 */
@Stable
class BiliWebViewController {
    var canGoBack by mutableStateOf(false)
        internal set

    var currentUrl by mutableStateOf<String?>(null)
        internal set

    var toyDiagnosticsEnabled by mutableStateOf(false)
        private set

    private val mutableDiagnosticLogs = mutableStateListOf<String>()
    val diagnosticLogs: List<String> get() = mutableDiagnosticLogs

    var appCredentialCaptchaDiagnosticsEnabled by mutableStateOf(false)
        private set

    private val mutableAppCredentialCaptchaDiagnosticLogs = mutableStateListOf<String>()
    val appCredentialCaptchaDiagnosticLogs: List<String> get() = mutableAppCredentialCaptchaDiagnosticLogs

    internal var goBackAction: (() -> Boolean)? = null
    internal var reloadAction: (() -> Unit)? = null
    internal var readCookiesAction: (() -> Map<String, String>)? = null

    internal fun setToyDiagnosticsEnabled(enabled: Boolean) {
        if (!enabled || !toyDiagnosticsEnabled) mutableDiagnosticLogs.clear()
        toyDiagnosticsEnabled = enabled
    }

    internal fun appendToyDiagnosticLog(line: String) {
        if (!toyDiagnosticsEnabled) return
        if (mutableDiagnosticLogs.size >= 500) mutableDiagnosticLogs.removeAt(0)
        mutableDiagnosticLogs.add(line)
    }

    internal fun setAppCredentialCaptchaDiagnosticsEnabled(enabled: Boolean) {
        if (!enabled || !appCredentialCaptchaDiagnosticsEnabled) {
            mutableAppCredentialCaptchaDiagnosticLogs.clear()
        }
        appCredentialCaptchaDiagnosticsEnabled = enabled
    }

    internal fun appendAppCredentialCaptchaDiagnosticLog(line: String) {
        if (!appCredentialCaptchaDiagnosticsEnabled) return
        if (mutableAppCredentialCaptchaDiagnosticLogs.size >= 300) {
            mutableAppCredentialCaptchaDiagnosticLogs.removeAt(0)
        }
        mutableAppCredentialCaptchaDiagnosticLogs.add(line)
    }

    fun clearDiagnosticLogs() {
        mutableDiagnosticLogs.clear()
    }

    fun clearAppCredentialCaptchaDiagnosticLogs() {
        mutableAppCredentialCaptchaDiagnosticLogs.clear()
    }

    fun goBack(): Boolean = goBackAction?.invoke() == true

    fun reload() {
        reloadAction?.invoke()
    }

    fun readCookies(): Map<String, String> = readCookiesAction?.invoke().orEmpty()
}

@Composable
fun rememberBiliWebViewController(): BiliWebViewController = remember { BiliWebViewController() }

/**
 * 完整功能内嵌 WebView：
 * Android 端恢复页内返回、加载进度、多域名 Cookie 同步/读取、zoom 与非 http(s) scheme 拦截；
 * iOS 端复用现有 [BiliWebView] 并接入刷新控制。
 */
@Composable
expect fun RichBiliWebView(
    url: String,
    initialCookies: Map<String, String> = emptyMap(),
    cookieDomains: List<String> = emptyList(),
    clearCookiesOnInit: Boolean = false,
    userAgent: String = platformMobileWebUserAgent,
    documentStartScript: String? = null,
    controller: BiliWebViewController = rememberBiliWebViewController(),
    onProgressChanged: (Int) -> Unit = {},
    onCookiesChanged: (Map<String, String>) -> Unit = {},
    onUrlChanged: (String) -> Unit = {},
    onTitleChanged: (String) -> Unit = {},
    onCloseRequest: () -> Unit = {},
    onCustomScheme: (String) -> Boolean = { false },
    modifier: Modifier = Modifier,
)
