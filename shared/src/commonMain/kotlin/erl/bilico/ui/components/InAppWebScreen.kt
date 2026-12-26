package erl.bilico.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.PlatformBackHandler
import erl.bilico.platform.RichBiliWebView
import erl.bilico.platform.openExternalUrl
import erl.bilico.platform.platformMobileWebUserAgent
import erl.bilico.platform.rememberBiliWebViewController
import erl.bilico.ui.ExternalLink
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.Route
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.parseExternalLink
import erl.bilico.ui.pinnedHeight
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.line.OpenInBrowser
import io.github.suqi8.coui.kmp.icon.line.WebRefresh
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch

private val IN_APP_COOKIE_DOMAINS = listOf(
    "https://www.bilibili.com",
    "https://m.bilibili.com",
    "https://t.bilibili.com",
    "https://api.bilibili.com",
    "https://api.live.bilibili.com",
    "https://passport.bilibili.com",
    "https://mall.bilibili.com",
    "https://live.bilibili.com",
    "https://space.bilibili.com",
    "https://member.bilibili.com",
    "https://message.bilibili.com",
)

private fun isBiliActivityWebUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("bilibili.com/blackboard/") ||
        lower.contains("bilibili.com/activity/") ||
        lower.contains("timemachine")
}

private const val TOY_SQUARE_URL = "https://www.bilibili.com/h5/btoy/square/"

private val ToySquareStoreIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ToySquareStore",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(5.5f, 4.5f)
            lineTo(4f, 10f)
            lineTo(4f, 20f)
            lineTo(20f, 20f)
            lineTo(20f, 10f)
            lineTo(18.5f, 4.5f)
            close()
            moveTo(3.5f, 10f)
            horizontalLineTo(20.5f)
            moveTo(7f, 7.5f)
            horizontalLineTo(17f)
            moveTo(9f, 20f)
            verticalLineTo(14f)
            horizontalLineTo(15f)
            verticalLineTo(20f)
        }
    }.build()
}

// 伪装端内容器时仅补齐最基础的桥接应答：让 Bjax 快速回落到带 Cookie 的网页请求，
// 避免端内脚本无限等待原生容器注入而卡在 99%，同时把关闭与 scheme 跳转交回应用内处理。
internal val BILI_APP_BRIDGE_SHIM_JS = """
(function() {
    if (window.biliInject || window.biliInjectV2) return;
    function parsePayload(raw) {
        var msg = typeof raw === 'string' ? JSON.parse(raw) : raw;
        var data = msg && msg.data;
        if (typeof data === 'string') {
            try { data = JSON.parse(data); } catch (e) {}
        }
        return { method: (msg && msg.method) || '', data: data || {},
                 callbackId: msg && msg.callbackId };
    }
    function reply(bridgeObj, callbackId, result) {
        setTimeout(function() {
            if (bridgeObj && typeof bridgeObj.biliCallbackReceived === 'function') {
                bridgeObj.biliCallbackReceived(callbackId, result);
            }
        }, 0);
    }
    window.biliInject = {
        postMessage: function(raw) {
            try {
                var p = parsePayload(raw);
                var cbId = p.data.callbackId;
                if (cbId === undefined || cbId === null) return;
                reply(window.biliInject, cbId, p.method === 'global.getAllSupport' ? [] : null);
            } catch (e) {}
        }
    };
    window.biliInjectV2 = {
        postMessage: function(raw) {
            try {
                var p = parsePayload(raw);
                var cbId = p.callbackId != null ? p.callbackId : p.data.callbackId;
                if (cbId === undefined || cbId === null) return;
                var res = { code: 103, data: null, message: 'not support' };
                if (p.method === 'global.getAllSupport') {
                    res = {
                        code: 0,
                        data: {
                            methods: [
                                'global.closeBrowser',
                                'ability.openScheme',
                                'ui.setScrollBounces',
                                'ui.setNavigationHide',
                                'system.observeScreenshot'
                            ]
                        },
                        message: ''
                    };
                } else if (p.method === 'global.closeBrowser') {
                    res = { code: 0, data: {}, message: '' };
                    setTimeout(function() { location.href = 'bilibili://browser/close'; }, 0);
                } else if (p.method === 'ability.openScheme' && p.data && p.data.url) {
                    res = { code: 0, data: {}, message: '' };
                    var targetUrl = String(p.data.url);
                    setTimeout(function() { location.href = targetUrl; }, 0);
                } else if (
                    p.method === 'ui.setScrollBounces' ||
                    p.method === 'ui.setNavigationHide' ||
                    p.method === 'system.observeScreenshot'
                ) {
                    res = { code: 0, data: {}, message: '' };
                }
                reply(window.biliInjectV2, cbId, res);
            } catch (e) {}
        }
    };
})();
""".trimIndent()

internal val BILI_TOY_SQUARE_LAUNCH_SHIM_JS = """
(function() {
    try {
        function isSquarePage() {
            return location.origin === 'https://www.bilibili.com' &&
                /^\/(?:h5\/)?btoy\/square(?:\/|$)/.test(location.pathname);
        }
        if (!isSquarePage()) return;
        // Counts are telemetry only: they cannot authorize any navigation or native action.
        // Keeping them in the main document also gives native diagnostics a console-independent probe.
        function logControlEvent(name, event) {
            if (!isSquarePage() || !event || event.isTrusted !== true) return;
            var target = event.target;
            var control = target && target.closest
                ? target.closest('button, a, [role="button"]') : null;
            var tag = String(control && control.tagName || '').toLowerCase();
            var kind = !control ? 'other'
                : tag === 'button' || tag === 'a' ? tag : 'role-button';
            try {
                console.log('BILI_TOY_SQUARE_DIAG:' + JSON.stringify({event: name, control: kind}));
            } catch (e) {}
        }
        if (!window.__biliToySquareDiagnosticsInstalled && document &&
            typeof document.addEventListener === 'function') {
            var counts = {p: 0, t: 0, c: 0};
            function increment(key, event) {
                if (isSquarePage() && event && event.isTrusted === true) {
                    counts[key] = Math.min(9999, counts[key] + 1);
                }
            }
            document.addEventListener('pointerdown', function(event) {
                increment('p', event);
                logControlEvent('ui-pointerdown', event);
            }, true);
            document.addEventListener('touchstart', function(event) {
                increment('t', event);
            }, true);
            document.addEventListener('click', function(event) {
                increment('c', event);
                logControlEvent('ui-click', event);
            }, true);
            window.__biliToySquareSnapshot = function() {
                return 'p=' + counts.p + ' t=' + counts.t + ' c=' + counts.c;
            };
            window.__biliToySquareDiagnosticsInstalled = true;
            try { console.log('BILI_TOY_SQUARE_DIAG:listeners-installed'); } catch (e) {}
        }
        var previousShim = window.__biliToySquareOpenShim;
        if (previousShim && window.open === previousShim) return;
        var originalOpen = window.open;
        var shim = function(url, target) {
            if (!isSquarePage()) {
                return typeof originalOpen === 'function'
                    ? originalOpen.apply(window, arguments) : null;
            }
            var rawUrl = String(url);
            var authorityStart = rawUrl.indexOf('://');
            var authority = authorityStart >= 0
                ? rawUrl.slice(authorityStart + 3).split(/[/?#]/, 1)[0]
                : rawUrl.slice(0, 2) === '//'
                    ? rawUrl.slice(2).split(/[/?#]/, 1)[0] : '';
            var authorityParts = authority.split('@');
            var hostPart = authorityParts[authorityParts.length - 1];
            var hasExplicitPort = hostPart.indexOf(':') !== -1;
            var hasUserInfo = authorityParts.length > 1;
            var rawPath = rawUrl.split(/[?#]/, 1)[0];
            var hasAmbiguousPath = /%(?:2f|5c|2e|25)/i.test(rawPath) ||
                rawPath.indexOf(String.fromCharCode(92)) !== -1;
            if (hasExplicitPort || hasUserInfo || hasAmbiguousPath) {
                return typeof originalOpen === 'function'
                    ? originalOpen.apply(window, arguments) : null;
            }
            var destination = null;
            try { destination = new URL(rawUrl, location.href); } catch (e) {}
            if (String(target || '').toLowerCase() === '_blank' && destination &&
                destination.origin === 'https://www.bilibili.com' &&
                /^\/toy\/[^/]+(?:\/|$)/.test(destination.pathname)) {
                try { console.log('BILI_TOY_SQUARE_DIAG:launch-routed'); } catch (e) {}
                location.href = destination.href;
                return window;
            }
            return typeof originalOpen === 'function'
                ? originalOpen.apply(window, arguments) : null;
        };
        window.open = shim;
        window.__biliToySquareOpenShim = shim;
        try { console.log('BILI_TOY_SQUARE_DIAG:shim-installed'); } catch (e) {}
    } catch (e) {}
})();
""".trimIndent()

private val ToyDiagnosticsMoreIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ToyDiagnosticsMore",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = addPathNodes(
                "M12,4.5A1.5,1.5 0 1,1 12,7.5A1.5,1.5 0 1,1 12,4.5Z " +
                    "M12,10.5A1.5,1.5 0 1,1 12,13.5A1.5,1.5 0 1,1 12,10.5Z " +
                    "M12,16.5A1.5,1.5 0 1,1 12,19.5A1.5,1.5 0 1,1 12,16.5Z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

/** 通用应用内 H5 WebView 页面：自动同步 B 站登录 Cookie，支持互动抽奖、活动网页链接等直接访问。 */
@Composable
fun InAppWebScreen(
    container: AppContainer,
    nav: NavState,
    url: String,
    defaultTitle: String = "网页",
    impersonateBiliApp: Boolean = false,
) {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val controller = rememberBiliWebViewController()
    var progress by remember { mutableIntStateOf(0) }
    var pageTitle by remember(url, defaultTitle) { mutableStateOf(defaultTitle.ifBlank { "网页" }) }
    var currentUrl by remember(url) { mutableStateOf(url) }
    var showToyDiagnostics by remember { mutableStateOf(false) }
    val useBiliAppEnv = remember(url, impersonateBiliApp) {
        impersonateBiliApp || isBiliActivityWebUrl(url)
    }
    val resolvedUserAgent = remember(useBiliAppEnv) {
        if (useBiliAppEnv) {
            "$platformMobileWebUserAgent BiliApp/8240010"
        } else {
            platformMobileWebUserAgent
        }
    }
    val documentStartScript = remember(useBiliAppEnv, url) {
        listOfNotNull(
            BILI_APP_BRIDGE_SHIM_JS.takeIf { useBiliAppEnv },
            BILI_TOY_SQUARE_LAUNCH_SHIM_JS.takeIf { isBiliToySquareWebUrl(url) },
        ).joinToString("\n").takeIf { it.isNotBlank() }
    }

    PlatformBackHandler {
        if (!controller.goBack()) nav.pop()
    }

    val pageColor = pageContainerColor()
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight)
    val initialCookies = remember(url, container.session.mid(), container.session.csrf()) {
        container.session.webCookies()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topBarHeight)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (progress in 1..99) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(COUITheme.colorScheme.dividerLine),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress / 100f)
                            .background(COUITheme.colorScheme.primary),
                    )
                }
            }
            RichBiliWebView(
                url = url,
                initialCookies = initialCookies,
                cookieDomains = IN_APP_COOKIE_DOMAINS,
                userAgent = resolvedUserAgent,
                documentStartScript = documentStartScript,
                controller = controller,
                onProgressChanged = { progress = it },
                onTitleChanged = { title ->
                    if (title.isNotBlank() && !title.startsWith("http") && !title.contains("bilibili.com/")) {
                        pageTitle = title
                    }
                },
                onUrlChanged = { nextUrl ->
                    if (nextUrl.isNotBlank()) {
                        currentUrl = nextUrl
                    }
                },
                onCloseRequest = { nav.pop() },
                onCustomScheme = { customUrl ->
                    when (val parsed = parseExternalLink(customUrl)) {
                        is ExternalLink.Video -> {
                            val bvid = parsed.bvid
                            if (!bvid.isNullOrBlank()) {
                                nav.push(Route.Video(bvid = bvid, startSec = parsed.startSec))
                            } else if (parsed.aid != null) {
                                scope.launch {
                                    container.messages.resolveBvid(parsed.aid).getOrNull()?.let {
                                        nav.push(Route.Video(bvid = it, startSec = parsed.startSec))
                                    }
                                }
                            }
                            true
                        }
                        is ExternalLink.Article -> {
                            nav.push(Route.Article(cvId = parsed.cvId))
                            true
                        }
                        is ExternalLink.Opus -> {
                            nav.push(Route.Opus(dynamicId = parsed.dynamicId))
                            true
                        }
                        is ExternalLink.Pgc -> {
                            nav.push(Route.Pgc(seasonId = parsed.seasonId, epId = parsed.epId, startSec = parsed.startSec))
                            true
                        }
                        is ExternalLink.LiveRoom -> {
                            nav.push(Route.LiveRoom(roomId = parsed.roomId))
                            true
                        }
                        is ExternalLink.Space -> {
                            nav.push(Route.Space(mid = parsed.mid))
                            true
                        }
                        is ExternalLink.Search -> {
                            if (parsed.query.isNotBlank()) nav.push(Route.Search(parsed.query))
                            true
                        }
                        is ExternalLink.WebPage -> {
                            nav.push(Route.WebPage(url = parsed.url, impersonateBiliApp = isBiliActivityWebUrl(parsed.url)))
                            true
                        }
                        else -> false
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }

        PinnedBarDensity {
            SmallTopAppBar(
                title = pageTitle,
                modifier = Modifier.align(Alignment.TopCenter),
                color = pageColor,
                showDivider = true,
                navigationIcon = {
                    BackIconButton {
                        if (!controller.goBack()) nav.pop()
                    }
                },
                actions = {
                    HighlightedIconButton(
                        onClick = { controller.reload() },
                        modifier = Modifier.couiTopAppBarActionItem(),
                    ) {
                        Icon(
                            imageVector = COUIIcons.Line.WebRefresh,
                            contentDescription = "刷新",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (controller.toyDiagnosticsEnabled &&
                        (isBiliToyWebUrl(currentUrl) || isBiliToySquareWebUrl(currentUrl))
                    ) {
                        HighlightedIconButton(
                            onClick = { showToyDiagnostics = true },
                            modifier = Modifier.couiTopAppBarActionItem(),
                        ) {
                            Icon(
                                imageVector = ToyDiagnosticsMoreIcon,
                                contentDescription = "Toy 诊断日志",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    if (isBiliToyMineWebUrl(currentUrl)) {
                        HighlightedIconButton(
                            onClick = {
                                nav.push(
                                    Route.WebPage(
                                        url = TOY_SQUARE_URL,
                                        title = "Toy 广场",
                                        impersonateBiliApp = false,
                                    ),
                                )
                            },
                            modifier = Modifier.couiTopAppBarActionItem(),
                        ) {
                            Icon(
                                imageVector = ToySquareStoreIcon,
                                contentDescription = "Toy 广场",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    HighlightedIconButton(
                        onClick = {
                            val target = controller.currentUrl?.takeIf { it.isNotBlank() } ?: currentUrl
                            openExternalUrl(context, target)
                        },
                        modifier = Modifier.couiTopAppBarActionItem(),
                    ) {
                        Icon(
                            imageVector = COUIIcons.Line.OpenInBrowser,
                            contentDescription = "在浏览器中打开",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        }
        if (showToyDiagnostics) {
            ToyDiagnosticsDialog(
                logs = controller.diagnosticLogs.toList(),
                onDismiss = { showToyDiagnostics = false },
                onClear = controller::clearDiagnosticLogs,
            )
        }
    }
}
