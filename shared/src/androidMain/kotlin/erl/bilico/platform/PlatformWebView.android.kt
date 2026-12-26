package erl.bilico.platform

import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import erl.bilico.ui.components.BILI_APP_BRIDGE_SHIM_JS
import erl.bilico.ui.components.isBiliToyWebUrl

private val DEFAULT_COOKIE_DOMAINS = listOf(
    "https://www.bilibili.com",
    "https://passport.bilibili.com",
    "https://api.bilibili.com",
    "https://m.bilibili.com",
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun RichBiliWebView(
    url: String,
    initialCookies: Map<String, String>,
    cookieDomains: List<String>,
    clearCookiesOnInit: Boolean,
    userAgent: String,
    documentStartScript: String?,
    controller: BiliWebViewController,
    onProgressChanged: (Int) -> Unit,
    onCookiesChanged: (Map<String, String>) -> Unit,
    onUrlChanged: (String) -> Unit,
    onTitleChanged: (String) -> Unit,
    onCloseRequest: () -> Unit,
    onCustomScheme: (String) -> Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val currentOnProgress by rememberUpdatedState(onProgressChanged)
    val currentOnCookies by rememberUpdatedState(onCookiesChanged)
    val currentOnUrl by rememberUpdatedState(onUrlChanged)
    val currentOnTitle by rememberUpdatedState(onTitleChanged)
    val currentOnClose by rememberUpdatedState(onCloseRequest)
    val currentOnCustomScheme by rememberUpdatedState(onCustomScheme)
    val currentStartScript by rememberUpdatedState(documentStartScript)
    val domains = remember(cookieDomains) { cookieDomains.ifEmpty { DEFAULT_COOKIE_DOMAINS } }

    val webView = remember(url, clearCookiesOnInit, userAgent) {
        if (clearCookiesOnInit) {
            runCatching {
                val manager = CookieManager.getInstance()
                manager.removeAllCookies(null)
                manager.flush()
            }
        } else {
            syncAndroidWebCookies(initialCookies, domains)
        }
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                WebView.setWebContentsDebuggingEnabled(true)
            }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.userAgentString = userAgentForPage(url, userAgent)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    currentOnProgress(newProgress)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) currentOnTitle(title)
                }
            }
            webViewClient = object : WebViewClient() {
                private fun emitCookies(pageUrl: String?) {
                    val cookies = readAndroidWebCookies(domains, pageUrl)
                    if (cookies.isNotEmpty()) currentOnCookies(cookies)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    val uri = request.url ?: return false
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme == "http" || scheme == "https") {
                        // WebViewSettings.userAgentString is shared by the main page and its iframes.
                        // A cross-origin Toy game iframe must not reset the outer Toy host's BiliApp UA.
                        if (request.isForMainFrame) {
                            view.settings.userAgentString = userAgentForPage(uri.toString(), userAgent)
                        }
                        return false
                    }
                    if (scheme == "bilibili" && uri.host == "browser" && uri.path?.contains("close") == true) {
                        currentOnClose()
                    } else {
                        currentOnCustomScheme(uri.toString())
                    }
                    emitCookies(view.url)
                    return true
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError,
                ) {
                    if (request.isForMainFrame || error.errorCode != 0) {
                        Log.w(
                            "BiliWebView",
                            "error url=${request.url} code=${error.errorCode} desc=${error.description}",
                        )
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse,
                ) {
                    if (errorResponse.statusCode >= 400) {
                        Log.w(
                            "BiliWebView",
                            "httpError url=${request.url} status=${errorResponse.statusCode}",
                        )
                    }
                }

                override fun onPageStarted(view: WebView, pageUrl: String?, favicon: Bitmap?) {
                    view.settings.userAgentString = userAgentForPage(pageUrl, userAgent)
                    val script = bridgeScriptForPage(pageUrl, currentStartScript)
                    if (!script.isNullOrBlank()) {
                        view.evaluateJavascript(script, null)
                    }
                    super.onPageStarted(view, pageUrl, favicon)
                }

                override fun onPageCommitVisible(view: WebView, pageUrl: String?) {
                    val script = bridgeScriptForPage(pageUrl, currentStartScript)
                    if (!script.isNullOrBlank()) {
                        view.evaluateJavascript(script, null)
                    }
                    controller.canGoBack = view.canGoBack()
                    if (!pageUrl.isNullOrBlank()) {
                        controller.currentUrl = pageUrl
                        currentOnUrl(pageUrl)
                    }
                    emitCookies(pageUrl)
                }

                override fun onPageFinished(view: WebView, pageUrl: String?) {
                    controller.canGoBack = view.canGoBack()
                    if (!pageUrl.isNullOrBlank()) {
                        controller.currentUrl = pageUrl
                        currentOnUrl(pageUrl)
                    }
                    view.title?.takeIf { it.isNotBlank() }?.let(currentOnTitle)
                    emitCookies(pageUrl)
                }

                override fun doUpdateVisitedHistory(
                    view: WebView,
                    pageUrl: String?,
                    isReload: Boolean,
                ) {
                    controller.canGoBack = view.canGoBack()
                    if (!pageUrl.isNullOrBlank()) {
                        controller.currentUrl = pageUrl
                        currentOnUrl(pageUrl)
                    }
                    emitCookies(pageUrl)
                }
            }
            // 等 WebView 拿到真实尺寸后再首次 loadUrl，避免 Compose AndroidView 初始测量期间把 100vh 锁死成 0px。
            var initialLoadDispatched = false
            val dispatchInitialLoad = {
                if (!initialLoadDispatched) {
                    initialLoadDispatched = true
                    loadUrl(url)
                }
            }
            addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    v: View,
                    left: Int,
                    top: Int,
                    right: Int,
                    bottom: Int,
                    oldLeft: Int,
                    oldTop: Int,
                    oldRight: Int,
                    oldBottom: Int,
                ) {
                    if (right - left > 0 && bottom - top > 0) {
                        v.removeOnLayoutChangeListener(this)
                        dispatchInitialLoad()
                    }
                }
            })
        }
    }

    DisposableEffect(webView, controller, domains) {
        controller.canGoBack = webView.canGoBack()
        controller.currentUrl = webView.url ?: url
        controller.goBackAction = {
            if (webView.canGoBack()) {
                webView.goBack()
                controller.canGoBack = webView.canGoBack()
                true
            } else {
                false
            }
        }
        controller.reloadAction = { webView.reload() }
        controller.readCookiesAction = {
            runCatching { CookieManager.getInstance().flush() }
            readAndroidWebCookies(domains, webView.url)
        }
        onDispose {
            controller.goBackAction = null
            controller.reloadAction = null
            controller.readCookiesAction = null
            controller.canGoBack = false
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier,
    )
}

private const val BILI_APP_WEB_UA_SUFFIX = "BiliApp/8240010"

private fun userAgentForPage(pageUrl: String?, baseUserAgent: String): String {
    if (!isBiliToyWebUrl(pageUrl.orEmpty()) || baseUserAgent.contains("BiliApp/", ignoreCase = true)) {
        return baseUserAgent
    }
    return "$baseUserAgent $BILI_APP_WEB_UA_SUFFIX"
}

private fun bridgeScriptForPage(pageUrl: String?, requestedScript: String?): String? =
    requestedScript?.takeIf { it.isNotBlank() }
        ?: BILI_APP_BRIDGE_SHIM_JS.takeIf { isBiliToyWebUrl(pageUrl.orEmpty()) }

private fun syncAndroidWebCookies(cookies: Map<String, String>, domains: List<String>) {
    if (cookies.isEmpty()) return
    runCatching {
        val manager = CookieManager.getInstance()
        manager.setAcceptCookie(true)
        domains.forEach { domainUrl ->
            cookies.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotEmpty()) {
                    manager.setCookie(domainUrl, "$name=; Max-Age=0; Path=/")
                    manager.setCookie(
                        domainUrl,
                        "$name=$value; Domain=.bilibili.com; Path=/; Max-Age=2592000; SameSite=Lax",
                    )
                }
            }
        }
        manager.flush()
    }
}

private fun readAndroidWebCookies(domains: List<String>, currentUrl: String?): Map<String, String> {
    val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return emptyMap()
    val result = LinkedHashMap<String, String>()
    val targets = buildList {
        addAll(domains)
        if (!currentUrl.isNullOrBlank()) add(currentUrl)
    }.distinct()
    targets.forEach { domainUrl ->
        val raw = runCatching { manager.getCookie(domainUrl) }.getOrNull().orEmpty()
        raw.split(';').forEach { segment ->
            val trimmed = segment.trim()
            val eq = trimmed.indexOf('=')
            if (eq > 0) {
                val key = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    result[key] = value
                }
            }
        }
    }
    return result
}
