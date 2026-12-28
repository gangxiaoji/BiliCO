package erl.bilico.platform

import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import erl.bilico.ui.components.BILI_APP_BRIDGE_SHIM_JS
import erl.bilico.ui.components.isBiliToyWebUrl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DEFAULT_COOKIE_DOMAINS = listOf(
    "https://www.bilibili.com",
    "https://passport.bilibili.com",
    "https://api.bilibili.com",
    "https://m.bilibili.com",
)

private const val BILI_TOY_DIAGNOSTIC_PREFIX = "BILI_TOY_DIAG:"
private const val BILI_TOY_SQUARE_DIAGNOSTIC_PREFIX = "BILI_TOY_SQUARE_DIAG:"
private const val BILI_APP_CREDENTIAL_CAPTCHA_DIAGNOSTIC_PREFIX = "BILI_APPCAPTCHA_DIAG:"
private const val BILI_APP_CREDENTIAL_CAPTCHA_DATA_PAGE_MARKER = "BILI_APPCAPTCHA_DIAG"
private const val BILI_TOY_RELATION_PATH = "/x/toy/sdk/author/relation"
private const val BILI_TOY_ACTION_TOKEN_PLACEHOLDER = "__BILI_TOY_ACTION_TOKEN__"
private val BILI_APP_CREDENTIAL_CAPTCHA_DIAGNOSTIC_EVENTS = setOf(
    "document-start", "page-load-already-complete", "page-load",
    "script-load-start", "script-load-ok", "script-load-error",
    "initialize-start", "init-function-missing", "init-call", "init-callback",
    "callback-setup-error", "on-error", "on-close", "on-success", "result-missing",
    "completion-sent", "on-ready", "verify-call", "verify-error", "init-throw",
    "startup-timeout-script", "startup-timeout-page", "startup-timeout-initialize",
    "callback-timeout", "ready-timeout", "window-error", "promise-rejection",
    "window-error-type-typeerror", "window-error-type-referenceerror",
    "window-error-type-syntaxerror", "window-error-type-securityerror",
    "window-error-type-networkerror", "window-error-type-unknown", "window-error-type-other",
    "window-error-source-captcha-page", "window-error-source-static-geetest",
    "window-error-source-geetest", "window-error-source-geevisit",
    "window-error-source-gsensebot", "window-error-source-unknown", "window-error-source-other",
)
private val BILI_TOY_DIAGNOSTIC_HOSTS = setOf(
    "www.bilibili.com",
    "www.bilibilitoy.com",
    "api.bilibili.com",
    "s1.hdslb.com",
)
private val BILI_TOY_DIAGNOSTIC_RPC_KINDS = setOf(
    "getUserProfile", "getIdentityToken", "authorProfile", "authorVideos",
    "authorVideoRange", "authorRelation", "videoUserActions", "navigate",
    "share", "qrCode", "containerSubscribe", "playerSubscribe", "inputSafety",
    "sdk_metric", "report", "jsb", "storage", "sharedStorage", "rank",
    "getAuthorRelation", "toy.getAuthorRelation",
)
private val BILI_TOY_DIAGNOSTIC_RPC_METHODS = setOf(
    "toy.getAbilities", "toy.navigate", "toy.closeBrowser", "toy.sharePicture",
    "toy.setContainerMode", "toy.getContainerState", "toy.setPlayerState",
    "toy.getPlayerState", "toy.getUserProfile", "toy.getAuthorProfile",
    "toy.getAuthorVideos", "toy.getAuthorRelation", "toy.getVideoUserActions",
)
private val BILI_TOY_DIAGNOSTIC_RPC_OPS = setOf("add", "remove", "get", "list", "my", "submit", "clear")

// The official mobile square adds a transparent, full-screen open-app element for
// ordinary mobile WebViews. Keep that element in place so the page does not recreate
// it, but let pointer hit testing reach the actual Toy controls underneath.
private val BILI_TOY_SQUARE_GATE_COMPAT_JS = """
(function() {
    try {
        if (location.origin !== 'https://www.bilibili.com' ||
            !/^\/(?:h5\/)?btoy\/square(?:\/|${'$'})/.test(location.pathname)) return;
        var styleId = 'bilico-toy-square-gate-compat';
        if (!document.getElementById(styleId)) {
            var parent = document.head || document.documentElement;
            if (!parent) return;
            var style = document.createElement('style');
            style.id = styleId;
            style.textContent = 'plaza-open-app#plaza-external-open-app-gate { pointer-events: none !important; }';
            parent.appendChild(style);
            try { console.log('BILI_TOY_SQUARE_DIAG:gate-style-installed'); } catch (e) {}
        }
        var gate = document.getElementById('plaza-external-open-app-gate');
        if (gate && String(gate.tagName).toLowerCase() === 'plaza-open-app' &&
            !window.__biliToySquareGateDetected) {
            window.__biliToySquareGateDetected = true;
            try { console.log('BILI_TOY_SQUARE_DIAG:gate-detected'); } catch (e) {}
        }
    } catch (e) {}
})();
""".trimIndent()

private val BILI_TOY_DIAGNOSTICS_JS = """
(function() {
    if (window.__biliToyDiagnosticsInstalled) return;
    window.__biliToyDiagnosticsInstalled = true;
    var prefix = "BILI_TOY_DIAG:";
    function emit(record) {
        try { console.log(prefix + JSON.stringify(record)); } catch (e) {}
    }
    function parseMessage(raw) {
        if (typeof raw === "string") {
            try { return JSON.parse(raw); } catch (e) { return null; }
        }
        return raw && typeof raw === "object" ? raw : null;
    }
    function hostForOrigin(origin) {
        try { return new URL(origin).hostname; } catch (e) { return "other"; }
    }
    function safeEnum(value, allowed) {
        if (typeof value !== "string" || !value) return null;
        return allowed.has(value) ? value : "other";
    }
    var safeKinds = new Set([
        "getUserProfile", "getIdentityToken", "authorProfile", "authorVideos",
        "authorVideoRange", "authorRelation", "videoUserActions", "navigate",
        "share", "qrCode", "containerSubscribe", "playerSubscribe", "inputSafety",
        "sdk_metric", "report", "jsb", "storage", "sharedStorage", "rank",
        "getAuthorRelation", "toy.getAuthorRelation"
    ]);
    var safeMethods = new Set([
        "toy.getAbilities", "toy.navigate", "toy.closeBrowser", "toy.sharePicture",
        "toy.setContainerMode", "toy.getContainerState", "toy.setPlayerState",
        "toy.getPlayerState", "toy.getUserProfile", "toy.getAuthorProfile",
        "toy.getAuthorVideos", "toy.getAuthorRelation", "toy.getVideoUserActions"
    ]);
    var safeOps = new Set(["add", "remove", "get", "list", "my", "submit", "clear"]);
    emit({event: "monitor-installed", host: location.hostname,
          biliAppUA: /BiliApp\//i.test(navigator.userAgent)});
    window.addEventListener("message", function(event) {
        var message = parseMessage(event.data);
        if (!message || message.ns !== "toy-sdk-rpc") return;
        var record = {
            event: "rpc-in",
            type: typeof message.type === "string" ? message.type : "other",
            origin: hostForOrigin(event.origin)
        };
        var data = message.data || message.payload || message.request;
        if (data && typeof data === "object") {
            var kind = safeEnum(data.kind, safeKinds);
            var method = safeEnum(data.method, safeMethods);
            var op = safeEnum(data.op, safeOps);
            if (kind !== null) record.kind = kind;
            if (method !== null) record.method = method;
            if (op !== null) record.op = op;
        }
        var envelopeKind = safeEnum(message.kind, safeKinds);
        var envelopeMethod = safeEnum(message.method, safeMethods);
        if (envelopeKind !== null) record.kind = envelopeKind;
        if (envelopeMethod !== null) record.method = envelopeMethod;
        emit(record);
    }, true);
})();
""".trimIndent()

private val BILI_TOY_ANDROID_BRIDGE_COMPAT_JS = """
(function() {
    if (location.hostname !== "www.bilibili.com" || location.pathname.indexOf("/toy/") !== 0) return;
    if (window.__biliToyAndroidBridgeCompatInstalled) return;
    var bridge = window.biliInjectV2;
    var prefix = "BILI_TOY_DIAG:";
    function emit(method, result) {
        try {
            console.log(prefix + JSON.stringify({
                event: "bridge-compat", method: method, result: result
            }));
        } catch (e) {}
    }
    function emitRpcOut(type, result) {
        try {
            console.log(prefix + JSON.stringify({event: "rpc-out", type: type, result: result}));
        } catch (e) {}
    }
    if (!bridge || typeof bridge.postMessage !== "function") {
        emit("global.getAllSupport", "bridge-unavailable");
        return;
    }
    var toyOrigin = "https://www.bilibilitoy.com";
    var nativeActionToken = __BILI_TOY_ACTION_TOKEN__;
    var pendingAuthorRelations = Object.create(null);
    var pendingAuthorRelationOrder = [];
    var pendingToyNavigations = Object.create(null);
    var pendingToyNavigationOrder = [];
    var authorPromptShown = false;
    var authorPromptGeneration = 0;
    var sourceTargets = new WeakMap();
    window.__biliToyAndroidResetAuthorPrompt = function() {
        authorPromptShown = false;
        authorPromptGeneration += 1;
    };
    function parseMessage(raw) {
        if (typeof raw === "string") {
            try { return JSON.parse(raw); } catch (e) { return null; }
        }
        return raw && typeof raw === "object" ? raw : null;
    }
    function realSource(source) {
        return source && sourceTargets.get(source) || source;
    }
    function isTrustedToyFrameSource(source) {
        var frames = document.querySelectorAll("iframe");
        for (var i = 0; i < frames.length; i++) {
            var frame = frames[i];
            try {
                if (new URL(frame.src, location.href).origin === toyOrigin &&
                    realSource(source) === frame.contentWindow) return true;
            } catch (e) {}
        }
        return false;
    }
    function trustedToyMessage(event) {
        if (location.origin !== "https://www.bilibili.com" ||
            location.pathname.indexOf("/toy/") !== 0 || event.origin !== toyOrigin) return false;
        return isTrustedToyFrameSource(event.source);
    }
    function validRpcId(id) {
        return (typeof id === "string" && id.length > 0 && id.length <= 128) ||
            (typeof id === "number" && isFinite(id));
    }
    function safeToyNavigateType(value) {
        if (typeof value === "number" && isFinite(value) && Math.floor(value) === value &&
            value >= 0 && value <= 255) return String(value);
        if (typeof value === "string" && /^[0-9]{1,3}$/.test(value) && Number(value) <= 255) {
            return String(Number(value));
        }
        if (typeof value === "string" &&
            /^(video|toy|game|article|web|live|space)$/i.test(value)) return value.toLowerCase();
        return "other";
    }
    function toyNavigateTargetCategory(value) {
        if (typeof value === "string" && /^BV1[0-9A-Za-z]{9}$/.test(value)) return "bv";
        if ((typeof value === "number" && isFinite(value) && Math.floor(value) === value) ||
            (typeof value === "string" && /^[0-9]{1,20}$/.test(value))) return "numeric";
        if (typeof value === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(value)) return "slug";
        return "other";
    }
    function emitToyNavigateRequest(params) {
        try {
            console.log(prefix + JSON.stringify({
                event: "toy-navigate-request",
                type: safeToyNavigateType(params && params.type),
                target: toyNavigateTargetCategory(params && params.id)
            }));
        } catch (e) {}
    }
    function emitToyNavigateResponse(result) {
        try {
            console.log(prefix + JSON.stringify({event: "toy-navigate-response", result: result}));
        } catch (e) {}
    }
    function rememberToyNavigation(id, source) {
        var key = String(id), now = Date.now();
        for (var i = pendingToyNavigationOrder.length - 1; i >= 0; i--) {
            var old = pendingToyNavigationOrder[i];
            if (!pendingToyNavigations[old] || now - pendingToyNavigations[old].time > 30000) {
                delete pendingToyNavigations[old];
                pendingToyNavigationOrder.splice(i, 1);
            }
        }
        var existingIndex = pendingToyNavigationOrder.indexOf(key);
        if (existingIndex >= 0) pendingToyNavigationOrder.splice(existingIndex, 1);
        pendingToyNavigations[key] = {source: source, time: now};
        pendingToyNavigationOrder.push(key);
        while (pendingToyNavigationOrder.length > 64) {
            delete pendingToyNavigations[pendingToyNavigationOrder.shift()];
        }
    }
    function takePendingToyNavigation(id, target) {
        if (!validRpcId(id)) return null;
        var key = String(id), pending = pendingToyNavigations[key];
        if (!pending || pending.source !== target) return null;
        delete pendingToyNavigations[key];
        var index = pendingToyNavigationOrder.indexOf(key);
        if (index >= 0) pendingToyNavigationOrder.splice(index, 1);
        return Date.now() - pending.time <= 30000 ? pending : null;
    }
    function toyNavigateResponseResult(payload) {
        if (!payload || payload.ok === false) return "error";
        if (payload.ok === true) {
            var nestedCode = payload.data && payload.data.code;
            return typeof nestedCode === "number" && nestedCode !== 0 ? "error" : "success";
        }
        var code = typeof payload.code === "number" ? payload.code
            : payload.data && typeof payload.data.code === "number" ? payload.data.code : null;
        return code === 0 ? "success" : "error";
    }
    function emitNativeAction(action, value) {
        try {
            var record = {event: "native-action", action: action};
            if (action === "video") record.bvid = value;
            if (action === "author") record.mid = value;
            var nativeBridge = window.BiliToyAndroidActionBridge;
            var result = "bridge-unavailable";
            if (nativeBridge && typeof nativeBridge.dispatchAction === "function") {
                try {
                    nativeBridge.dispatchAction(JSON.stringify(record), nativeActionToken);
                    result = "request-sent";
                } catch (e) {
                    result = "dispatch-error";
                }
            }
            console.log(prefix + JSON.stringify({
                event: "native-action-dispatch", action: action, result: result
            }));
        } catch (e) {}
    }
    function rememberAuthorRequest(id, source) {
        var key = String(id), now = Date.now();
        for (var i = pendingAuthorRelationOrder.length - 1; i >= 0; i--) {
            var old = pendingAuthorRelationOrder[i];
            if (!pendingAuthorRelations[old] || now - pendingAuthorRelations[old].time > 30000) {
                delete pendingAuthorRelations[old];
                pendingAuthorRelationOrder.splice(i, 1);
            }
        }
        pendingAuthorRelations[key] = {
            source: source, time: now, generation: authorPromptGeneration
        };
        pendingAuthorRelationOrder.push(key);
        while (pendingAuthorRelationOrder.length > 64) {
            delete pendingAuthorRelations[pendingAuthorRelationOrder.shift()];
        }
    }
    function inspectAuthorResponse(target, message) {
        if (!message || message.ns !== "toy-sdk-rpc" || message.type !== "response" ||
            !validRpcId(message.id)) return;
        var key = String(message.id), pending = pendingAuthorRelations[key];
        if (!pending) return;
        delete pendingAuthorRelations[key];
        var index = pendingAuthorRelationOrder.indexOf(key);
        if (index >= 0) pendingAuthorRelationOrder.splice(index, 1);
        if (pending.source !== target || Date.now() - pending.time > 30000 ||
            pending.generation !== authorPromptGeneration || authorPromptShown) return;
        var payload = message.payload;
        var relation = payload && payload.ok === true ? payload.data : null;
        var relationData = relation && relation.status === "ok" ? relation.data : null;
        var mid = window.__TOY_META__ && Number(window.__TOY_META__.author_mid);
        if (!relationData || relationData.isFollowing !== false || relationData.isAuthor !== false ||
            !Number.isSafeInteger(mid) || mid <= 0) return;
        authorPromptShown = true;
        emitNativeAction("author", mid);
    }
    var sourceProxies = new WeakMap();
    var listenerWrappers = new WeakMap();
    var originalAddEventListener = window.addEventListener;
    var originalRemoveEventListener = window.removeEventListener;
    function proxiedSource(source) {
        if (!source || (typeof source !== "object" && typeof source !== "function")) return source;
        if (sourceProxies.has(source)) return sourceProxies.get(source);
        var wrapped = new Proxy(source, {
            get: function(target, property) {
                if (property === "postMessage") {
                    return function() {
                        var outgoing = parseMessage(arguments[0]);
                        var rpcType = outgoing && outgoing.ns === "toy-sdk-rpc" &&
                            (outgoing.type === "hello" || outgoing.type === "response")
                            ? outgoing.type : null;
                        var pendingToyNavigation = outgoing && outgoing.type === "response"
                            ? takePendingToyNavigation(outgoing.id, target) : null;
                        try {
                            inspectAuthorResponse(target, outgoing);
                            var sent = target.postMessage.apply(target, arguments);
                            if (pendingToyNavigation) {
                                emitToyNavigateResponse(toyNavigateResponseResult(outgoing.payload));
                            }
                            if (rpcType !== null) {
                                emitRpcOut(rpcType, rpcType === "response" ? "response-sent" : "hello-sent");
                            }
                            return sent;
                        } catch (e) {
                            if (pendingToyNavigation) emitToyNavigateResponse("error");
                            if (rpcType !== null) emitRpcOut(rpcType, "dispatch-error");
                            throw e;
                        }
                    };
                }
                var value = Reflect.get(target, property, target);
                return typeof value === "function" ? value.bind(target) : value;
            }
        });
        sourceTargets.set(wrapped, source);
        sourceProxies.set(source, wrapped);
        return wrapped;
    }
    function wrappedMessageEvent(event) {
        var message = event && parseMessage(event.data);
        if (!message || message.ns !== "toy-sdk-rpc" || !event.source) return event;
        var source = proxiedSource(event.source);
        return new Proxy(event, {
            get: function(target, property) {
                if (property === "source") return source;
                var value = Reflect.get(target, property, target);
                return typeof value === "function" ? value.bind(target) : value;
            }
        });
    }
    window.addEventListener = function(type, listener, options) {
        if (type !== "message" || !listener ||
            (typeof listener !== "function" && typeof listener !== "object")) {
            return originalAddEventListener.call(this, type, listener, options);
        }
        var wrapped = listenerWrappers.get(listener);
        if (!wrapped) {
            wrapped = function(event) {
                var proxiedEvent = wrappedMessageEvent(event);
                if (typeof listener === "function") return listener.call(this, proxiedEvent);
                if (listener && typeof listener.handleEvent === "function") {
                    return listener.handleEvent.call(listener, proxiedEvent);
                }
            };
            listenerWrappers.set(listener, wrapped);
        }
        return originalAddEventListener.call(this, type, wrapped, options);
    };
    window.removeEventListener = function(type, listener, options) {
        var wrapped = type === "message" && listener ? listenerWrappers.get(listener) : null;
        return originalRemoveEventListener.call(this, type, wrapped || listener, options);
    };
    window.addEventListener("message", function(event) {
        if (!trustedToyMessage(event)) return;
        var message = parseMessage(event.data);
        if (!message || message.ns !== "toy-sdk-rpc" || message.type !== "request" ||
            !validRpcId(message.id) || !message.payload) return;
        if (message.payload.kind === "authorRelation") {
            rememberAuthorRequest(message.id, realSource(event.source));
            return;
        }
        var payload = message.payload;
        if (payload.kind === "jsb" && payload.method === "toy.navigate") {
            var params = payload.params;
            emitToyNavigateRequest(params);
            rememberToyNavigation(message.id, realSource(event.source));
            var jsbToySlug = params && (params.type === 6 || params.type === "6") &&
                typeof params.id === "string" ? params.id : "";
            if (location.origin === "https://www.bilibili.com" &&
                location.pathname === "/toy/GameHub/index.html" &&
                /^[A-Za-z0-9_-]{1,128}$/.test(jsbToySlug)) {
                event.stopImmediatePropagation();
                event.stopPropagation();
                try {
                    event.source.postMessage({
                        ns: "toy-sdk-rpc", type: "response", id: message.id,
                        payload: {ok: true, data: {code: 0, data: {}, message: ""}}
                    }, toyOrigin);
                    location.href = "https://www.bilibili.com/toy/" + jsbToySlug + "/index.html";
                } catch (e) {}
                return;
            }
            var jsbBvid = params && params.type === 1 && typeof params.id === "string" ? params.id : "";
            if (!/^BV1[0-9A-Za-z]{9}$/.test(jsbBvid)) return;
            event.stopImmediatePropagation();
            event.stopPropagation();
            try {
                event.source.postMessage({
                    ns: "toy-sdk-rpc", type: "response", id: message.id,
                    payload: {ok: true, data: {code: 0, data: {}, message: ""}}
                }, toyOrigin);
                emitNativeAction("video", jsbBvid);
            } catch (e) {}
            return;
        }
        if (payload.kind !== "navigate") return;
        var req = payload.req;
        var bvid = req && req.type === "video" && typeof req.id === "string" ? req.id : "";
        if (!/^BV1[0-9A-Za-z]{9}$/.test(bvid)) return;
        event.stopImmediatePropagation();
        event.stopPropagation();
        try {
            event.source.postMessage({
                ns: "toy-sdk-rpc", type: "response", id: message.id, payload: {ok: true}
            }, toyOrigin);
            emitNativeAction("video", bvid);
        } catch (e) {}
    }, true);
    var originalPostMessage = bridge.postMessage;
    function reply(callbackId, value, method, result) {
        setTimeout(function() {
            var callback = bridge.biliCallbackReceived;
            if (typeof callback !== "function") {
                emit(method, "callback-unavailable");
                return;
            }
            try {
                callback.call(bridge, callbackId, value);
                emit(method, result);
            } catch (e) {
                emit(method, "callback-error");
            }
        }, 0);
    }
    bridge.postMessage = function(raw) {
        var request = raw;
        if (typeof raw === "string") {
            try { request = JSON.parse(raw); } catch (e) { request = null; }
        }
        var data = request && request.data;
        if (typeof data === "string") {
            try { data = JSON.parse(data); } catch (e) { data = null; }
        }
        var callbackId = request && request.callbackId != null
            ? request.callbackId : data && data.callbackId;
        var method = request && request.method;
        if (method === "global.getAllSupport" || method === "toy.getAbilities") {
            emit(method, callbackId != null ? "request-seen" : "request-no-callback-id");
        }
        if (request && request.method === "global.getAllSupport" && callbackId != null) {
            reply(callbackId, {code: 0, data: {methods: [
                "global.closeBrowser", "ability.openScheme", "ui.setScrollBounces",
                "ui.setNavigationHide", "system.observeScreenshot", "toy.getAbilities"
            ]}, message: ""}, "global.getAllSupport", "toy.getAbilities-listed");
            return;
        }
        if (request && request.method === "toy.getAbilities" && callbackId != null) {
            reply(callbackId, {code: 0, data: {abilities: []}, message: ""},
                "toy.getAbilities", "empty-native-abilities");
            return;
        }
        return originalPostMessage.call(this, raw);
    };
    window.__biliToyAndroidBridgeCompatInstalled = true;
    emit("global.getAllSupport", "bridge-hook-installed");
})();
""".trimIndent()

internal fun parseToyActionBridgeRequest(
    raw: String,
    expectedToken: String,
    suppliedToken: String,
    currentPageUrl: String?,
): ToyActionRequest? {
    if (!matchesToyActionToken(expectedToken, suppliedToken)) return null
    return parseToyActionPayload(raw, currentPageUrl)
}

internal fun toyActionConsoleLogName(raw: String): String? {
    val record = parseToyJsonObject(raw)?.takeIf { it.stringValue("event") == "native-action" } ?: return null
    return record.stringValue("action").takeIf { it in setOf("video", "author") } ?: "other"
}

private fun matchesToyActionToken(expectedToken: String, suppliedToken: String): Boolean {
    if (expectedToken.isEmpty() || suppliedToken.isEmpty()) return false
    return java.security.MessageDigest.isEqual(
        expectedToken.toByteArray(Charsets.UTF_8),
        suppliedToken.toByteArray(Charsets.UTF_8),
    )
}

private fun parseToyActionPayload(raw: String, currentPageUrl: String?): ToyActionRequest? {
    if (!isBiliToyWebUrl(currentPageUrl.orEmpty())) return null
    val record = parseToyJsonObject(raw) ?: return null
    if (record.stringValue("event") != "native-action") return null
    return when (record.stringValue("action")) {
        "video" -> record.stringValue("bvid")?.takeIf { it.matches(Regex("^BV1[0-9A-Za-z]{9}$")) }
            ?.let { ToyActionRequest.Video(it) }
        "author" -> record.stringValue("mid")?.toLongOrNull()?.takeIf { it > 0 }
            ?.let { ToyActionRequest.Author(it) }
        else -> null
    }
}

private fun parseToyJsonObject(raw: String): JsonObject? =
    runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()

private fun JsonObject.stringValue(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

private fun safeToyDiagnosticHost(rawUrlOrOrigin: String?): String {
    val raw = rawUrlOrOrigin.orEmpty()
    val host = runCatching {
        Uri.parse(raw).host?.lowercase() ?: raw.substringBefore('/').substringBefore(':').lowercase()
    }.getOrNull()
    return host?.takeIf { it in BILI_TOY_DIAGNOSTIC_HOSTS } ?: "other"
}

private fun safeToyResourceType(uri: Uri, mimeType: String? = null): String {
    val path = uri.path.orEmpty().lowercase()
    val mime = mimeType.orEmpty().substringBefore(';').lowercase()
    return when {
        path.endsWith(".js") || path.endsWith(".mjs") || mime in setOf("text/javascript", "application/javascript", "application/ecmascript") -> "script"
        path.endsWith(".css") || mime == "text/css" -> "style"
        path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
            path.endsWith(".webp") || path.endsWith(".gif") || path.endsWith(".svg") ||
            path.endsWith(".avif") || mime.startsWith("image/") -> "image"
        path.endsWith(".woff") || path.endsWith(".woff2") || path.endsWith(".ttf") ||
            path.endsWith(".otf") || mime.startsWith("font/") -> "font"
        else -> "other"
    }
}

private fun normalizeToyDiagnosticMessage(raw: String): String? {
    val record = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return null
    return when (record.optString("event")) {
        "monitor-installed" -> {
            val host = safeToyDiagnosticHost(record.optString("host"))
            "js-monitor host=$host biliAppUA=${record.optBoolean("biliAppUA")}"
        }
        "rpc-in" -> {
            val type = record.optString("type").takeIf {
                it in setOf("ready", "hello", "request", "response")
            } ?: "other"
            val kindValue = record.optString("kind")
            val kind = kindValue.takeIf { it in BILI_TOY_DIAGNOSTIC_RPC_KINDS }
                ?: if (kindValue.isBlank()) "-" else "other"
            val methodValue = record.optString("method")
            val method = methodValue.takeIf { it in BILI_TOY_DIAGNOSTIC_RPC_METHODS }
                ?: if (methodValue.isBlank()) null else "other"
            val opValue = record.optString("op")
            val op = opValue.takeIf { it in BILI_TOY_DIAGNOSTIC_RPC_OPS }
                ?: if (opValue.isBlank()) null else "other"
            val details = buildList {
                add("kind=$kind")
                method?.let { add("method=$it") }
                op?.let { add("op=$it") }
            }.joinToString(" ")
            "toy-rpc rx type=$type origin=${safeToyDiagnosticHost(record.optString("origin"))} $details"
        }
        "toy-navigate-request" -> {
            val rawType = record.optString("type")
            val type = rawType.toIntOrNull()?.takeIf { it in 0..255 }?.toString()
                ?: rawType.takeIf { it in setOf("video", "toy", "game", "article", "web", "live", "space") }
                ?: "other"
            val target = record.optString("target").takeIf {
                it in setOf("bv", "numeric", "slug", "other")
            } ?: "other"
            "toy.navigate request type=$type target=$target"
        }
        "toy-navigate-response" -> {
            val result = record.optString("result").takeIf { it in setOf("success", "error") } ?: "other"
            "toy.navigate response=$result"
        }
        "toy-popup" -> {
            val decision = record.optString("decision").takeIf { it in setOf("allowed", "blocked") } ?: return null
            val reason = record.optString("reason").takeIf {
                it in setOf(
                    "source-not-square", "dialog", "no-user-gesture", "missing-result-message",
                    "missing-transport", "trusted-square-user-gesture", "not-main-frame",
                    "already-consumed", "initial-about-blank", "canonical-toy-target",
                    "policy-rejected-target",
                )
            } ?: "other"
            "toy-popup decision=$decision reason=$reason"
        }
        "bridge-compat" -> {
            val method = record.optString("method").takeIf {
                it in setOf("global.getAllSupport", "toy.getAbilities")
            } ?: "other"
            val result = record.optString("result").takeIf {
                it in setOf(
                    "toy.getAbilities-listed", "empty-native-abilities", "bridge-unavailable",
                    "callback-unavailable", "callback-error", "request-seen",
                    "request-no-callback-id", "bridge-hook-installed",
                )
            } ?: "other"
            "toy-bridge compat method=$method result=$result"
        }
        "rpc-out" -> {
            val type = record.optString("type").takeIf { it in setOf("hello", "response") } ?: "other"
            val result = record.optString("result").takeIf {
                it in setOf("hello-sent", "response-sent", "dispatch-error")
            } ?: "other"
            "toy-rpc tx type=$type result=$result"
        }
        "native-action-dispatch" -> {
            val action = record.optString("action").takeIf { it in setOf("video", "author") } ?: "other"
            val result = record.optString("result").takeIf {
                it in setOf("request-sent", "bridge-unavailable", "dispatch-error")
            } ?: "other"
            "toy-action bridge action=$action result=$result"
        }
        else -> null
    }
}

/** Square shim console events are sanitized diagnostics only; they never authorize native actions. */
private fun normalizeToySquareDiagnosticMessage(raw: String): String? {
    when (raw) {
        "shim-installed" -> return "toy-square launch-shim=installed"
        "launch-routed" -> return "toy-square launch=forwarded-to-current-webview"
        "listeners-installed" -> return "toy-square ui-listeners=installed"
        "gate-style-installed" -> return "toy-square app-gate-style=installed"
        "gate-detected" -> return "toy-square app-gate=detected"
    }
    val record = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return null
    val event = record.optString("event").takeIf { it in setOf("ui-pointerdown", "ui-click") } ?: return null
    val control = record.optString("control").takeIf { it in setOf("button", "a", "role-button", "other") } ?: return null
    return "toy-square $event control=$control"
}

private fun recordToyDiagnostic(controller: BiliWebViewController, message: String) {
    val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
    val line = "$timestamp $message"
    if (Looper.myLooper() == Looper.getMainLooper()) {
        controller.appendToyDiagnosticLog(line)
    } else {
        Handler(Looper.getMainLooper()).post { controller.appendToyDiagnosticLog(line) }
    }
}

private fun normalizeAppCredentialCaptchaDiagnosticMessage(raw: String): String? =
    raw.takeIf { it in BILI_APP_CREDENTIAL_CAPTCHA_DIAGNOSTIC_EVENTS }
        ?.let { "app-credential-captcha js-event=$it" }

private fun safeGeeTestDiagnosticHost(rawHost: String?): String {
    val host = rawHost?.lowercase(Locale.US) ?: return "other"
    return when {
        host == "static.geetest.com" -> "static-geetest"
        host == "geetest.com" || host.endsWith(".geetest.com") -> "geetest"
        host == "geevisit.com" || host.endsWith(".geevisit.com") -> "geevisit"
        host == "gsensebot.com" || host.endsWith(".gsensebot.com") -> "gsensebot"
        else -> "other"
    }
}

private fun safeAppCredentialCaptchaDiagnosticSource(rawSource: String?): String {
    val source = rawSource?.takeIf { it.isNotBlank() } ?: return "unknown"
    if (source.startsWith("data:", ignoreCase = true) || source.startsWith("about:blank", ignoreCase = true)) {
        return "captcha-page"
    }
    val host = runCatching { Uri.parse(source).host }.getOrNull()
    return host?.let(::safeGeeTestDiagnosticHost) ?: "other"
}

private fun classifyAppCredentialCaptchaConsoleError(rawMessage: String): String {
    val message = rawMessage.trim().lowercase(Locale.US)
    return when {
        message == "script error." || message == "script error" || message.endsWith("script error.") -> "cross-origin-script"
        "access-control" in message || "cors" in message -> "cors"
        "net::err_name_not_resolved" in message -> "network-dns"
        "net::err_connection_timed_out" in message || "net::err_timed_out" in message -> "network-timeout"
        "net::err_connection_refused" in message -> "network-refused"
        "net::err_cert" in message -> "tls-certificate"
        "net::err_blocked_by_client" in message -> "blocked-by-client"
        "typeerror" in message -> "type-error"
        "referenceerror" in message -> "reference-error"
        "syntaxerror" in message -> "syntax-error"
        "securityerror" in message -> "security-error"
        "networkerror" in message -> "network-error"
        "notsupportederror" in message -> "not-supported-error"
        "invalidstateerror" in message -> "invalid-state-error"
        "uncaught" in message -> "uncaught-error"
        else -> "other"
    }
}

private fun isAppCredentialCaptchaDataPage(url: String?): Boolean =
    url != null &&
        url.startsWith("data:text/html;charset=utf-8,", ignoreCase = true) &&
        url.contains(BILI_APP_CREDENTIAL_CAPTCHA_DATA_PAGE_MARKER, ignoreCase = true)

private fun recordAppCredentialCaptchaDiagnostic(controller: BiliWebViewController, message: String) {
    if (!controller.appCredentialCaptchaDiagnosticsEnabled) return
    val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
    val line = "$timestamp $message"
    if (Looper.myLooper() == Looper.getMainLooper()) {
        controller.appendAppCredentialCaptchaDiagnosticLog(line)
    } else {
        Handler(Looper.getMainLooper()).post { controller.appendAppCredentialCaptchaDiagnosticLog(line) }
    }
}

private fun recordAppCredentialCaptchaPageDiagnostic(
    controller: BiliWebViewController,
    pageUrl: String?,
    message: String,
) {
    if (!isAppCredentialCaptchaDataPage(pageUrl)) return
    controller.setAppCredentialCaptchaDiagnosticsEnabled(true)
    recordAppCredentialCaptchaDiagnostic(controller, message)
}

private class ToySquareSnapshotTracker {
    val handler = Handler(Looper.getMainLooper())
    var generation = 0L
    var pendingSnapshot: Runnable? = null

    fun cancelPendingSnapshot() {
        pendingSnapshot?.let(handler::removeCallbacks)
        pendingSnapshot = null
    }

    fun invalidate() {
        generation += 1
        cancelPendingSnapshot()
    }
}

private fun classifyToyConsoleError(message: String): String {
    val lower = message.lowercase()
    return when {
        "timeout" in lower || "timed out" in lower -> "timeout"
        "issupport" in lower || "is support" in lower -> "isSupport"
        "authorrelation" in lower -> "authorRelation"
        "rpc" in lower || "postmessage" in lower -> "rpc"
        else -> "js-error"
    }
}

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
    val toySquareSnapshotTracker = remember(url, clearCookiesOnInit, userAgent) { ToySquareSnapshotTracker() }
    var activeMainFrameUrl by remember(url, clearCookiesOnInit, userAgent) { mutableStateOf(url) }
    var pendingToySquareLaunchLog by remember(url, clearCookiesOnInit, userAgent) { mutableStateOf(false) }
    var toyActionBridgeToken by remember(url, clearCookiesOnInit, userAgent) { mutableStateOf("") }
    var toyActionRequest by remember(url, clearCookiesOnInit, userAgent) {
        mutableStateOf<ToyActionRequest?>(null)
    }
    val pendingToySquarePopups = remember(url, clearCookiesOnInit, userAgent) { mutableSetOf<WebView>() }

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
        object : WebView(context) {
            override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
                val pageUrl = activeMainFrameUrl
                val observedWebView = this
                val touchScope = toySquareTouchScope(pageUrl, observedWebView.url)
                if (controller.toyDiagnosticsEnabled && touchScope.shouldRecord) {
                    val actionName = when (event.actionMasked) {
                        android.view.MotionEvent.ACTION_DOWN -> "ACTION_DOWN"
                        android.view.MotionEvent.ACTION_UP -> "ACTION_UP"
                        android.view.MotionEvent.ACTION_CANCEL -> "ACTION_CANCEL"
                        else -> null
                    }
                    if (actionName != null) {
                        recordToyDiagnostic(
                            controller,
                            "square dispatch-touch=$actionName active-square=${touchScope.activePageIsSquare} " +
                                "view-square=${touchScope.webViewPageIsSquare} url-match=${touchScope.urlsMatch}",
                        )
                    }
                    when (event.actionMasked) {
                        android.view.MotionEvent.ACTION_DOWN,
                        android.view.MotionEvent.ACTION_CANCEL -> toySquareSnapshotTracker.cancelPendingSnapshot()
                        android.view.MotionEvent.ACTION_UP -> {
                            toySquareSnapshotTracker.cancelPendingSnapshot()
                            if (touchScope.canReadSnapshot) {
                                val capturedGeneration = toySquareSnapshotTracker.generation
                                val capturedPageUrl = pageUrl.orEmpty()
                                lateinit var snapshotTask: Runnable
                                snapshotTask = Runnable {
                                    if (toySquareSnapshotTracker.pendingSnapshot === snapshotTask) {
                                        toySquareSnapshotTracker.pendingSnapshot = null
                                    }
                                    if (!controller.toyDiagnosticsEnabled ||
                                        !isCurrentToySquareSnapshot(
                                            capturedGeneration,
                                            toySquareSnapshotTracker.generation,
                                            capturedPageUrl,
                                            activeMainFrameUrl,
                                        ) || !ToySquarePopupPolicy.isSquarePage(activeMainFrameUrl) ||
                                        observedWebView.url != capturedPageUrl
                                    ) return@Runnable
                                    observedWebView.evaluateJavascript(
                                        "(typeof window.__biliToySquareSnapshot === 'function' ? window.__biliToySquareSnapshot() : 'missing')",
                                    ) { rawResult ->
                                        if (!controller.toyDiagnosticsEnabled ||
                                            !isCurrentToySquareSnapshot(
                                                capturedGeneration,
                                                toySquareSnapshotTracker.generation,
                                                capturedPageUrl,
                                                activeMainFrameUrl,
                                            ) || !ToySquarePopupPolicy.isSquarePage(activeMainFrameUrl) ||
                                            observedWebView.url != capturedPageUrl
                                        ) return@evaluateJavascript
                                        val result = normalizeToySquareSnapshotResult(rawResult)
                                        recordToyDiagnostic(controller, "square snapshot=$result")
                                    }
                                }
                                toySquareSnapshotTracker.pendingSnapshot = snapshotTask
                                toySquareSnapshotTracker.handler.postDelayed(snapshotTask, 250L)
                            } else {
                                recordToyDiagnostic(controller, "square snapshot=skipped reason=page-url-mismatch")
                            }
                        }
                    }
                }
                return super.dispatchTouchEvent(event)
            }
        }.apply {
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
            settings.setSupportMultipleWindows(ToySquarePopupPolicy.isSquarePage(url))
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.userAgentString = userAgentForPage(url, userAgent)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            fun updateActiveMainFrameUrl(pageUrl: String?) {
                if (!pageUrl.isNullOrBlank() && pageUrl != activeMainFrameUrl) {
                    toySquareSnapshotTracker.invalidate()
                    activeMainFrameUrl = pageUrl
                }
            }
            addJavascriptInterface(
                BiliToyNativeActionInterface { raw, suppliedToken ->
                    Handler(Looper.getMainLooper()).post {
                        val actionName = toyActionConsoleLogName(raw) ?: "other"
                        val expectedToken = toyActionBridgeToken
                        val tokenMatches = matchesToyActionToken(expectedToken, suppliedToken)
                        val action = parseToyActionBridgeRequest(
                            raw = raw,
                            expectedToken = expectedToken,
                            suppliedToken = suppliedToken,
                            currentPageUrl = activeMainFrameUrl,
                        )
                        if (action != null) {
                            recordToyDiagnostic(controller, "toy-action accepted action=$actionName")
                            toyActionRequest = action
                        } else {
                            val reason = if (tokenMatches) "payload" else "token"
                            recordToyDiagnostic(
                                controller,
                                "toy-action rejected action=$actionName reason=$reason page=${safeToyDiagnosticHost(activeMainFrameUrl)}",
                            )
                        }
                    }
                },
                "BiliToyAndroidActionBridge",
            )
            addJavascriptInterface(
                BiliAppCredentialCaptchaDiagnosticInterface { rawEvent ->
                    Handler(Looper.getMainLooper()).post {
                        val safeMessage = normalizeAppCredentialCaptchaDiagnosticMessage(rawEvent)
                            ?: return@post
                        recordAppCredentialCaptchaPageDiagnostic(
                            controller,
                            activeMainFrameUrl,
                            safeMessage,
                        )
                    }
                },
                "BiliAppCredentialCaptchaDiagnosticBridge",
            )
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?,
                ): Boolean {
                    val parent = view ?: run {
                        if (controller.toyDiagnosticsEnabled) {
                            recordToyDiagnostic(controller, "toy-popup decision=blocked reason=source-not-square")
                        }
                        return false
                    }
                    val sourceUrl = parent.url
                    val officialSquare = ToySquarePopupPolicy.isSquarePage(sourceUrl)
                    val diagnosticContext = controller.toyDiagnosticsEnabled &&
                        (officialSquare || isBiliToyWebUrl(sourceUrl.orEmpty()) ||
                            isBiliToyWebUrl(activeMainFrameUrl))
                    if (!ToySquarePopupPolicy.canCreate(sourceUrl, isDialog, isUserGesture)) {
                        val reason = when {
                            !officialSquare -> "source-not-square"
                            isDialog -> "dialog"
                            else -> "no-user-gesture"
                        }
                        if (diagnosticContext) {
                            recordToyDiagnostic(controller, "toy-popup decision=blocked reason=$reason")
                        }
                        return false
                    }
                    val message = resultMsg ?: run {
                        if (diagnosticContext) {
                            recordToyDiagnostic(controller, "toy-popup decision=blocked reason=missing-result-message")
                        }
                        return false
                    }
                    val transport = message.obj as? WebView.WebViewTransport ?: run {
                        if (diagnosticContext) {
                            recordToyDiagnostic(controller, "toy-popup decision=blocked reason=missing-transport")
                        }
                        return false
                    }
                    val popup = WebView(parent.context)
                    popup.settings.javaScriptEnabled = false
                    val handler = Handler(Looper.getMainLooper())
                    pendingToySquarePopups.add(popup)
                    fun closePopup() {
                        handler.post {
                            if (pendingToySquarePopups.remove(popup)) {
                                popup.stopLoading()
                                popup.destroy()
                            }
                        }
                    }
                    // The temporary view has no JavaScript bridge and never displays content.
                    // Only a canonical Toy URL may be loaded in the existing main view.
                    popup.webViewClient = object : WebViewClient() {
                        private var consumed = false

                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            if (!request.isForMainFrame) {
                                recordToyDiagnostic(controller, "toy-popup decision=blocked reason=not-main-frame")
                                return true
                            }
                            if (consumed) {
                                recordToyDiagnostic(controller, "toy-popup decision=blocked reason=already-consumed")
                                return true
                            }
                            val target = request.url.toString()
                            if (target == "about:blank") {
                                recordToyDiagnostic(controller, "toy-popup decision=allowed reason=initial-about-blank")
                                return false
                            }
                            consumed = true
                            if (ToySquarePopupPolicy.shouldForward(
                                    sourceUrl.orEmpty(), parent.url, activeMainFrameUrl, target,
                                    request.method, request.isForMainFrame,
                                )
                            ) {
                                recordToyDiagnostic(controller, "toy-popup decision=allowed reason=canonical-toy-target")
                                parent.loadUrl(target)
                            } else {
                                recordToyDiagnostic(controller, "toy-popup decision=blocked reason=policy-rejected-target")
                            }
                            closePopup()
                            return true
                        }
                    }
                    handler.postDelayed({ closePopup() }, 15_000L)
                    transport.webView = popup
                    message.sendToTarget()
                    recordToyDiagnostic(controller, "toy-popup decision=allowed reason=trusted-square-user-gesture")
                    return true
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    currentOnProgress(newProgress)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) currentOnTitle(title)
                }

                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    val text = message.message()
                    if (controller.appCredentialCaptchaDiagnosticsEnabled &&
                        isAppCredentialCaptchaDataPage(activeMainFrameUrl) &&
                        text.startsWith(BILI_APP_CREDENTIAL_CAPTCHA_DIAGNOSTIC_PREFIX)
                    ) {
                        normalizeAppCredentialCaptchaDiagnosticMessage(
                            text.removePrefix(BILI_APP_CREDENTIAL_CAPTCHA_DIAGNOSTIC_PREFIX),
                        )?.let { recordAppCredentialCaptchaDiagnostic(controller, it) }
                        return true
                    }
                    if (text.startsWith(BILI_TOY_SQUARE_DIAGNOSTIC_PREFIX)) {
                        val event = text.removePrefix(BILI_TOY_SQUARE_DIAGNOSTIC_PREFIX)
                        val squareEvent = normalizeToySquareDiagnosticMessage(event)
                        if (squareEvent != null &&
                            (ToySquarePopupPolicy.isSquarePage(activeMainFrameUrl) ||
                                isBiliToyWebUrl(activeMainFrameUrl))
                        ) {
                            if (event == "launch-routed" && ToySquarePopupPolicy.isSquarePage(activeMainFrameUrl)) {
                                pendingToySquareLaunchLog = true
                            }
                            // This allowlisted line is telemetry only and is never passed to the Toy action bridge.
                            recordToyDiagnostic(controller, squareEvent)
                        }
                        return true
                    }
                    if (text.startsWith(BILI_TOY_DIAGNOSTIC_PREFIX)) {
                        val payload = text.removePrefix(BILI_TOY_DIAGNOSTIC_PREFIX)
                        val consoleActionName = toyActionConsoleLogName(payload)
                        if (consoleActionName != null) {
                            recordToyDiagnostic(
                                controller,
                                "toy-action rejected action=$consoleActionName source=console page=${safeToyDiagnosticHost(activeMainFrameUrl)}",
                            )
                            return true
                        }
                        normalizeToyDiagnosticMessage(payload)
                            ?.let { recordToyDiagnostic(controller, it) }
                        return true
                    }
                    if (controller.appCredentialCaptchaDiagnosticsEnabled &&
                        isAppCredentialCaptchaDataPage(activeMainFrameUrl) &&
                        message.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                    ) {
                        val kind = classifyAppCredentialCaptchaConsoleError(text)
                        val source = safeAppCredentialCaptchaDiagnosticSource(message.sourceId())
                        val line = message.lineNumber().coerceAtLeast(0)
                        recordAppCredentialCaptchaDiagnostic(
                            controller,
                            "app-credential-captcha javascript-console-error kind=$kind source=$source line=$line",
                        )
                        return true
                    }
                    if (controller.toyDiagnosticsEnabled && message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        recordToyDiagnostic(
                            controller,
                            "console-error host=${safeToyDiagnosticHost(message.sourceId())} kind=${classifyToyConsoleError(text)}",
                        )
                        return true
                    }
                    return false
                }
            }
            webViewClient = object : WebViewClient() {
                private fun emitCookies(pageUrl: String?) {
                    val cookies = readAndroidWebCookies(domains, pageUrl)
                    if (cookies.isNotEmpty()) currentOnCookies(cookies)
                }

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest,
                ): WebResourceResponse? {
                    val uri = request.url
                    val captchaHost = safeGeeTestDiagnosticHost(uri.host)
                    if (controller.appCredentialCaptchaDiagnosticsEnabled &&
                        isAppCredentialCaptchaDataPage(activeMainFrameUrl) && captchaHost != "other"
                    ) {
                        recordAppCredentialCaptchaDiagnostic(
                            controller,
                            "app-credential-captcha resource-request host=$captchaHost type=${safeToyResourceType(uri)} mainFrame=${request.isForMainFrame}",
                        )
                    }
                    if (uri.host == "www.bilibili.com" && uri.path == BILI_TOY_RELATION_PATH) {
                        recordToyDiagnostic(
                            controller,
                            "relation-api request method=${request.method} mainFrame=${request.isForMainFrame}",
                        )
                    }
                    return super.shouldInterceptRequest(view, request)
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
                    if (ToySquarePopupPolicy.isSquarePage(activeMainFrameUrl) &&
                        view.url == activeMainFrameUrl
                    ) {
                        val hasGesture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && request.hasGesture()
                        val category = toySquareNonHttpSchemeCategory(scheme, uri.host, uri.path)
                        recordToyDiagnostic(
                            controller,
                            "square scheme-request category=$category isForMainFrame=${request.isForMainFrame} hasGesture=$hasGesture",
                        )
                    }
                    val sourceUrl = view.url
                    val isToySquareScheme = scheme == "bilibili" && uri.host == "toy" &&
                        uri.path.orEmpty().startsWith("/detail/")
                    if (isToySquareScheme) {
                        val hasUserGesture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && request.hasGesture()
                        val toyTarget = ToySquarePopupPolicy.toyUrlForScheme(
                            sourceUrl = sourceUrl,
                            activeUrl = activeMainFrameUrl,
                            rawScheme = uri.toString(),
                            isMainFrame = request.isForMainFrame,
                            hasUserGesture = hasUserGesture,
                        )
                        if (toyTarget != null) {
                            pendingToySquareLaunchLog = true
                            recordToyDiagnostic(controller, "square toy-scheme=forwarded")
                            view.settings.userAgentString = userAgentForPage(toyTarget, userAgent)
                            view.loadUrl(toyTarget)
                            return true
                        }
                        val reason = when {
                            !request.isForMainFrame -> "not-main-frame"
                            sourceUrl != activeMainFrameUrl -> "stale-source"
                            !ToySquarePopupPolicy.isSquarePage(sourceUrl) -> "untrusted-source"
                            !hasUserGesture -> "no-user-gesture"
                            else -> "invalid-target"
                        }
                        recordToyDiagnostic(controller, "square toy-scheme=rejected reason=$reason")
                    }
                    if (controller.appCredentialCaptchaDiagnosticsEnabled &&
                        isAppCredentialCaptchaDataPage(activeMainFrameUrl) &&
                        scheme == "bilico-geetest" && uri.host == "complete"
                    ) {
                        recordAppCredentialCaptchaDiagnostic(controller, "app-credential-captcha completion-scheme-received")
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
                    val host = safeToyDiagnosticHost(request.url.toString())
                    val resourceType = safeToyResourceType(request.url)
                    if (controller.appCredentialCaptchaDiagnosticsEnabled &&
                        isAppCredentialCaptchaDataPage(activeMainFrameUrl)
                    ) {
                        val captchaHost = safeGeeTestDiagnosticHost(request.url.host)
                        if (captchaHost != "other") {
                            recordAppCredentialCaptchaDiagnostic(
                                controller,
                                "app-credential-captcha resource-error host=$captchaHost type=$resourceType code=${error.errorCode} mainFrame=${request.isForMainFrame}",
                            )
                        } else if (request.isForMainFrame) {
                            recordAppCredentialCaptchaDiagnostic(
                                controller,
                                "app-credential-captcha webview-mainframe-error code=${error.errorCode}",
                            )
                        }
                    }
                    if (request.isForMainFrame || error.errorCode != 0) {
                        Log.w(
                            "BiliWebView",
                            "error host=$host type=$resourceType code=${error.errorCode} mainFrame=${request.isForMainFrame}",
                        )
                    }
                    if (controller.toyDiagnosticsEnabled && host != "other") {
                        recordToyDiagnostic(
                            controller,
                            "resource-error host=$host type=$resourceType code=${error.errorCode} mainFrame=${request.isForMainFrame}",
                        )
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse,
                ) {
                    if (errorResponse.statusCode >= 400) {
                        val uri = request.url
                        val host = safeToyDiagnosticHost(uri.toString())
                        val resourceType = safeToyResourceType(uri, errorResponse.mimeType)
                        val captchaHost = safeGeeTestDiagnosticHost(uri.host)
                        if (controller.appCredentialCaptchaDiagnosticsEnabled &&
                            isAppCredentialCaptchaDataPage(activeMainFrameUrl) && captchaHost != "other"
                        ) {
                            recordAppCredentialCaptchaDiagnostic(
                                controller,
                                "app-credential-captcha resource-http-error host=$captchaHost type=$resourceType status=${errorResponse.statusCode} mainFrame=${request.isForMainFrame}",
                            )
                        }
                        Log.w(
                            "BiliWebView",
                            "httpError host=$host type=$resourceType status=${errorResponse.statusCode} mainFrame=${request.isForMainFrame}",
                        )
                        if (controller.toyDiagnosticsEnabled && uri.path == BILI_TOY_RELATION_PATH) {
                            recordToyDiagnostic(controller, "relation-api http-error status=${errorResponse.statusCode}")
                        } else if (controller.toyDiagnosticsEnabled && host != "other") {
                            recordToyDiagnostic(
                                controller,
                                "resource-http-error host=$host type=$resourceType status=${errorResponse.statusCode} mainFrame=${request.isForMainFrame}",
                            )
                        }
                    }
                }

                override fun onPageStarted(view: WebView, pageUrl: String?, favicon: Bitmap?) {
                    val preserveSquareLaunchLog =
                        (pendingToySquareLaunchLog && isBiliToyWebUrl(pageUrl.orEmpty())) ||
                            shouldPreserveToySquareNavigationLog(activeMainFrameUrl, pageUrl)
                    toySquareSnapshotTracker.invalidate()
                    activeMainFrameUrl = pageUrl.orEmpty()
                    toyActionRequest = null
                    view.settings.setSupportMultipleWindows(ToySquarePopupPolicy.isSquarePage(pageUrl))
                    view.settings.userAgentString = userAgentForPage(pageUrl, userAgent)
                    val toyPage = isBiliToyWebUrl(pageUrl.orEmpty())
                    val squarePage = ToySquarePopupPolicy.isSquarePage(pageUrl)
                    toyActionBridgeToken = if (toyPage) java.util.UUID.randomUUID().toString() else ""
                    controller.setToyDiagnosticsEnabled(toyPage || squarePage)
                    recordAppCredentialCaptchaPageDiagnostic(
                        controller,
                        pageUrl,
                        "app-credential-captcha webview-page-start",
                    )
                    if (toyPage || squarePage) {
                        if (!preserveSquareLaunchLog) controller.clearDiagnosticLogs()
                        pendingToySquareLaunchLog = false
                        recordToyDiagnostic(
                            controller,
                            "${if (squarePage) "square-page-start" else "page-start"} host=${safeToyDiagnosticHost(pageUrl)} biliAppUA=${view.settings.userAgentString.contains("BiliApp/", ignoreCase = true)}",
                        )
                        if (squarePage) recordToyDiagnostic(controller, "square touch-observer=dispatch-installed")
                    }
                    val script = bridgeScriptForPage(pageUrl, currentStartScript, toyActionBridgeToken)
                    if (!script.isNullOrBlank()) {
                        view.evaluateJavascript(script, null)
                    }
                    super.onPageStarted(view, pageUrl, favicon)
                }

                override fun onPageCommitVisible(view: WebView, pageUrl: String?) {
                    updateActiveMainFrameUrl(pageUrl)
                    recordAppCredentialCaptchaPageDiagnostic(
                        controller,
                        pageUrl,
                        "app-credential-captcha webview-page-commit",
                    )
                    val script = bridgeScriptForPage(pageUrl, currentStartScript, toyActionBridgeToken)
                    if (!script.isNullOrBlank()) {
                        view.evaluateJavascript(script, null)
                    }
                    controller.canGoBack = view.canGoBack()
                    if (!pageUrl.isNullOrBlank()) {
                        controller.currentUrl = pageUrl
                        currentOnUrl(pageUrl)
                        if (isBiliToyWebUrl(pageUrl) || ToySquarePopupPolicy.isSquarePage(pageUrl)) {
                            val pageKind = if (ToySquarePopupPolicy.isSquarePage(pageUrl)) "square-page" else "page"
                            recordToyDiagnostic(controller, "$pageKind-commit host=${safeToyDiagnosticHost(pageUrl)}")
                        }
                    }
                    emitCookies(pageUrl)
                }

                override fun onPageFinished(view: WebView, pageUrl: String?) {
                    updateActiveMainFrameUrl(pageUrl)
                    recordAppCredentialCaptchaPageDiagnostic(
                        controller,
                        pageUrl,
                        "app-credential-captcha webview-page-finished",
                    )
                    if (ToySquarePopupPolicy.isSquarePage(pageUrl) &&
                        pageUrl == activeMainFrameUrl && pageUrl == view.url
                    ) {
                        view.evaluateJavascript(BILI_TOY_SQUARE_GATE_COMPAT_JS, null)
                    }
                    controller.canGoBack = view.canGoBack()
                    if (!pageUrl.isNullOrBlank()) {
                        controller.currentUrl = pageUrl
                        currentOnUrl(pageUrl)
                        if (isBiliToyWebUrl(pageUrl) || ToySquarePopupPolicy.isSquarePage(pageUrl)) {
                            val pageKind = if (ToySquarePopupPolicy.isSquarePage(pageUrl)) "square-page" else "page"
                            recordToyDiagnostic(controller, "$pageKind-finished host=${safeToyDiagnosticHost(pageUrl)}")
                        }
                    }
                    view.title?.takeIf { it.isNotBlank() }?.let(currentOnTitle)
                    emitCookies(pageUrl)
                }

                override fun doUpdateVisitedHistory(
                    view: WebView,
                    pageUrl: String?,
                    isReload: Boolean,
                ) {
                    updateActiveMainFrameUrl(pageUrl)
                    view.settings.setSupportMultipleWindows(ToySquarePopupPolicy.isSquarePage(pageUrl))
                    controller.setToyDiagnosticsEnabled(
                        isBiliToyWebUrl(pageUrl.orEmpty()) || ToySquarePopupPolicy.isSquarePage(pageUrl),
                    )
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
            toySquareSnapshotTracker.invalidate()
            controller.setToyDiagnosticsEnabled(false)
            toyActionRequest = null
            controller.goBackAction = null
            controller.reloadAction = null
            controller.readCookiesAction = null
            controller.canGoBack = false
            pendingToySquarePopups.toList().forEach { popup ->
                pendingToySquarePopups.remove(popup)
                popup.stopLoading()
                popup.destroy()
            }
            webView.stopLoading()
            webView.destroy()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { webView },
            modifier = Modifier.matchParentSize(),
        )
        val visibleToyActionRequest = toyActionRequest.takeIf { isBiliToyWebUrl(activeMainFrameUrl) }
        ToyActionSheet(
            request = visibleToyActionRequest,
            onDismiss = {
                if (toyActionRequest == visibleToyActionRequest) {
                    toyActionRequest = null
                    if (visibleToyActionRequest is ToyActionRequest.Author &&
                        isBiliToyWebUrl(activeMainFrameUrl)
                    ) {
                        webView.evaluateJavascript(
                            "window.__biliToyAndroidResetAuthorPrompt && window.__biliToyAndroidResetAuthorPrompt()",
                            null,
                        )
                    }
                }
            },
        )
    }
}

private const val BILI_APP_WEB_UA_SUFFIX = "BiliApp/8240010"

private fun userAgentForPage(pageUrl: String?, baseUserAgent: String): String {
    if (!isBiliToyWebUrl(pageUrl.orEmpty()) || baseUserAgent.contains("BiliApp/", ignoreCase = true)) {
        return baseUserAgent
    }
    return "$baseUserAgent $BILI_APP_WEB_UA_SUFFIX"
}

private class BiliToyNativeActionInterface(
    private val dispatch: (String, String) -> Unit,
) {
    @JavascriptInterface
    fun dispatchAction(raw: String, token: String) {
        dispatch(raw, token)
    }
}

private class BiliAppCredentialCaptchaDiagnosticInterface(
    private val receiveEvent: (String) -> Unit,
) {
    @JavascriptInterface
    fun record(event: String) {
        receiveEvent(event)
    }
}

private fun bridgeScriptForPage(pageUrl: String?, requestedScript: String?, actionToken: String?): String? {
    val isToyPage = isBiliToyWebUrl(pageUrl.orEmpty())
    val bridgeScript = requestedScript?.takeIf { it.isNotBlank() }
    if (ToySquarePopupPolicy.isSquarePage(pageUrl)) {
        return listOfNotNull(bridgeScript, BILI_TOY_SQUARE_GATE_COMPAT_JS).joinToString("\n")
    }
    if (!isToyPage) return bridgeScript
    val compatScript = BILI_TOY_ANDROID_BRIDGE_COMPAT_JS.replace(
        BILI_TOY_ACTION_TOKEN_PLACEHOLDER,
        org.json.JSONObject.quote(actionToken.orEmpty()),
    )
    return listOfNotNull(
        BILI_APP_BRIDGE_SHIM_JS,
        bridgeScript,
        compatScript,
        BILI_TOY_DIAGNOSTICS_JS,
    ).joinToString("\n")
}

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
