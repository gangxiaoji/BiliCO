'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const sourcePath = path.resolve(
  __dirname,
  '../../shared/src/androidMain/kotlin/erl/bilico/platform/PlatformWebView.android.kt',
);
const kotlinSource = fs.readFileSync(sourcePath, 'utf8');
const inAppScreenSource = fs.readFileSync(path.resolve(
  __dirname,
  '../../shared/src/commonMain/kotlin/erl/bilico/ui/components/InAppWebScreen.kt',
), 'utf8');
const ACTION_TOKEN = 'per-toy-page-random-token';
function testWebViewTouchObserverUsesDispatchWithoutConsuming() {
  assert.match(kotlinSource,
    /override fun dispatchTouchEvent\(event: android\.view\.MotionEvent\): Boolean[\s\S]*?return super\.dispatchTouchEvent\(event\)/,
    'the native observer must inspect events at WebView dispatch and preserve the framework result');
  assert.doesNotMatch(kotlinSource, /setOnTouchListener\s*\{\s*touchView,\s*event\s*->/,
    'the Toy observer must not depend on OnTouchListener dispatch eligibility');
  assert.match(kotlinSource, /square touch-observer=dispatch-installed/);
  assert.match(kotlinSource, /square dispatch-touch=\$actionName active-square=/);
}

function testSquareGateCompatibilityIsWiredOnlyToAndroidSquarePages() {
  assert.match(kotlinSource,
    /if \(ToySquarePopupPolicy\.isSquarePage\(pageUrl\)\) \{\s*return listOfNotNull\(bridgeScript, BILI_TOY_SQUARE_GATE_COMPAT_JS\)/,
    'Android must attach the gate workaround to official square pages');
  assert.match(kotlinSource,
    /pageUrl == activeMainFrameUrl && pageUrl == view\.url[\s\S]*?view\.evaluateJavascript\(BILI_TOY_SQUARE_GATE_COMPAT_JS, null\)/,
    'the finished-page retry is restricted to the active square document');
  assert.match(kotlinSource, /hasUserGesture = hasUserGesture/,
    'the existing trusted gesture requirement must remain on Toy scheme navigation');
  assert.match(kotlinSource, /toy-popup decision=blocked reason=\$reason/,
    'popup denials must be logged with a sanitized reason');
  assert.match(kotlinSource, /toy-popup decision=allowed reason=trusted-square-user-gesture/,
    'popup creation remains limited to the trusted square gesture path');
  assert.match(kotlinSource, /"toy-navigate-request" ->[\s\S]*?setOf\("bv", "numeric", "slug", "other"\)/,
    'native diagnostics must keep Toy target identifiers in coarse categories');
}

const scriptMatch = kotlinSource.match(
  /private val BILI_TOY_ANDROID_BRIDGE_COMPAT_JS = """([\s\S]*?)"""\.trimIndent\(\)/,
);
assert.ok(scriptMatch, 'Android Toy bridge compatibility script was not found');
const bridgeScript = scriptMatch[1]
  .replace(/^\r?\n/, '')
  .replace(/\r?\n\s*$/, '')
  .replace('__BILI_TOY_ACTION_TOKEN__', JSON.stringify(ACTION_TOKEN));
assert.match(bridgeScript, /nativeBridge\.dispatchAction\(JSON\.stringify\(record\), nativeActionToken\)/);
assert.doesNotMatch(bridgeScript, /console\.log\(prefix \+ JSON\.stringify\(record\)\)/,
  'native action payloads must not be forwarded through console.log');
const squareShimMatch = inAppScreenSource.match(
  /internal val BILI_TOY_SQUARE_LAUNCH_SHIM_JS = """([\s\S]*?)"""\.trimIndent\(\)/,
);
assert.ok(squareShimMatch, 'Toy square launch shim was not found');
const squareShimScript = squareShimMatch[1]
  .replace(/^\r?\n/, '')
  .replace(/\r?\n\s*$/, '');
const appShimMatch = inAppScreenSource.match(
  /internal val BILI_APP_BRIDGE_SHIM_JS = """([\s\S]*?)"""\.trimIndent\(\)/,
);
assert.ok(appShimMatch, 'BiliApp bridge shim was not found');
const appShimScript = appShimMatch[1].replace(/^\r?\n/, '').replace(/\r?\n\s*$/, '');
assert.doesNotMatch(squareShimScript, /BiliToyAndroidActionBridge|dispatchAction|toy-sdk-rpc/,
  'Toy square routing must not grant or invoke native Toy actions');

const TOY_ORIGIN = 'https://www.bilibilitoy.com';
const PAGE_ORIGIN = 'https://www.bilibili.com';

function testToySquareOpenShimRoutingAndAllowlist() {
  function runSquareShim({ origin = PAGE_ORIGIN, pathname = '/btoy/square/' } = {}) {
    const originalOpenCalls = [];
    const consoleLines = [];
    const documentListeners = new Map();
    const document = {
      addEventListener(type, listener) {
        const listeners = documentListeners.get(type) || [];
        listeners.push(listener);
        documentListeners.set(type, listeners);
      },
    };
    const location = {
      origin,
      pathname,
      _href: `${origin}${pathname}`,
      get href() { return this._href; },
      set href(value) { this._href = value; },
    };
    const window = {
      open(...args) {
        originalOpenCalls.push(args);
        return { nativePopup: true };
      },
    };
    const environment = {
      window,
      location,
      document,
      URL,
      console: { log(line) { consoleLines.push(line); } },
    };
    const inject = () => vm.runInNewContext(squareShimScript, environment,
      { filename: 'BILI_TOY_SQUARE_LAUNCH_SHIM_JS' });
    inject();
    return { consoleLines, documentListeners, inject, location, originalOpenCalls, window };
  }

  const official = runSquareShim();
  assert.ok(official.window.__biliToySquareOpenShim, 'official square installs the guarded shim');
  assert.ok(official.consoleLines.includes('BILI_TOY_SQUARE_DIAG:shim-installed'));
  assert.ok(official.consoleLines.includes('BILI_TOY_SQUARE_DIAG:listeners-installed'));
  assert.equal(official.window.__biliToySquareSnapshot(), 'p=0 t=0 c=0');
  official.inject();
  assert.equal(official.documentListeners.get('pointerdown').length, 1,
    'a second document injection does not duplicate pointer listeners');
  assert.equal(official.documentListeners.get('touchstart').length, 1);
  assert.equal(official.documentListeners.get('click').length, 1);
  const routedWindow = official.window.open(
    'https://www.bilibili.com/toy/hexroguelike/index.html?from=square',
    '_blank',
    'noopener,noreferrer',
  );
  assert.equal(routedWindow, official.window, 'redirected open returns a truthy window-like result');
  assert.equal(
    official.location.href,
    'https://www.bilibili.com/toy/hexroguelike/index.html?from=square',
    'official HTTPS Toy pages route into the current WebView',
  );
  assert.equal(official.originalOpenCalls.length, 0);
  assert.ok(official.consoleLines.includes('BILI_TOY_SQUARE_DIAG:launch-routed'));
  const control = { tagName: 'BUTTON', textContent: 'private toy title must not be logged' };
  const target = { closest: () => control };
  for (const listener of official.documentListeners.get('pointerdown') || []) {
    listener({ isTrusted: true, target });
    listener({ isTrusted: false, target });
  }
  for (const listener of official.documentListeners.get('touchstart') || []) {
    listener({ isTrusted: true, target });
    listener({ isTrusted: false, target });
  }
  for (const listener of official.documentListeners.get('click') || []) {
    listener({ isTrusted: true, target });
    listener({ isTrusted: false, target });
  }
  assert.equal(official.window.__biliToySquareSnapshot(), 'p=1 t=1 c=1',
    'the independent snapshot counts only trusted events and exposes no page content');
  assert.ok(official.consoleLines.includes(
    'BILI_TOY_SQUARE_DIAG:{"event":"ui-pointerdown","control":"button"}',
  ));
  assert.ok(official.consoleLines.includes(
    'BILI_TOY_SQUARE_DIAG:{"event":"ui-click","control":"button"}',
  ));
  assert.equal(official.consoleLines.filter((line) => line.includes('"event":"ui-pointerdown"')).length, 1,
    'untrusted synthetic pointer events are not reported');
  assert.equal(official.consoleLines.filter((line) => line.includes('"event":"ui-click"')).length, 1,
    'untrusted synthetic click events are not reported');
  assert.ok(official.consoleLines.every((line) => !line.includes(control.textContent)),
    'control labels and page content are never included in telemetry');
  for (const listener of official.documentListeners.get('click') || []) {
    listener({ isTrusted: true, target: { closest: () => null } });
  }
  assert.ok(official.consoleLines.includes(
    'BILI_TOY_SQUARE_DIAG:{"event":"ui-click","control":"other"}',
  ),
    'trusted taps on non-semantic card containers remain observable');

  for (const pathname of ['/h5/btoy/square/', '/h5/btoy/square/recommend']) {
    const mobile = runSquareShim({ pathname });
    assert.ok(mobile.window.__biliToySquareOpenShim, `mobile square installs shim: ${pathname}`);
    assert.equal(mobile.window.__biliToySquareSnapshot(), 'p=0 t=0 c=0');
    mobile.documentListeners.get('click')[0]({ isTrusted: true, target: { closest: () => null } });
    assert.equal(mobile.window.__biliToySquareSnapshot(), 'p=0 t=0 c=1');
    mobile.window.open('https://www.bilibili.com/toy/hexroguelike/index.html', '_blank');
    assert.equal(mobile.location.href, 'https://www.bilibili.com/toy/hexroguelike/index.html');
    mobile.location.pathname = '/video/other';
    const delegated = mobile.window.open('https://www.bilibili.com/toy/game/index.html', '_blank');
    assert.equal(delegated.nativePopup, true, 'leaving square via SPA disables routing');
    mobile.location.pathname = pathname;
    mobile.window.open('https://www.bilibili.com/toy/game/index.html', '_blank');
    assert.equal(mobile.location.href, 'https://www.bilibili.com/toy/game/index.html',
      'returning to square via SPA restores guarded routing');
  }

  for (const [url, target] of [
    ['https://evil.example/toy/game/index.html', '_blank'],
    ['https://www.bilibili.com.evil.example/toy/game/index.html', '_blank'],
    ['http://www.bilibili.com/toy/game/index.html', '_blank'],
    ['https://www.bilibili.com:443/toy/game/index.html', '_blank'],
    ['https://user@www.bilibili.com/toy/game/index.html', '_blank'],
    ['https://www.bilibili.com/toy/', '_blank'],
    ['https://www.bilibili.com/toy/game%2f..%2fvideo', '_blank'],
    ['https://www.bilibili.com/video/BV1abCDef123', '_blank'],
    ['javascript:alert(1)', '_blank'],
    ['https://www.bilibili.com/toy/game/index.html', '_self'],
  ]) {
    const before = official.originalOpenCalls.length;
    const result = official.window.open(url, target, 'noopener,noreferrer');
    assert.equal(official.originalOpenCalls.length, before + 1, `non-allowlisted open delegates: ${url}`);
    assert.equal(result.nativePopup, true);
  }

  const nonSquare = runSquareShim({ pathname: '/btoy/square-other/' });
  assert.equal(nonSquare.window.__biliToySquareOpenShim, undefined,
    'square sibling paths must not install the shim');
  const nonMobileSquare = runSquareShim({ pathname: '/h5/btoy/square-other/' });
  assert.equal(nonMobileSquare.window.__biliToySquareOpenShim, undefined,
    'mobile square sibling paths must not install the shim');
  const untrustedPage = runSquareShim({ origin: 'https://evil.example' });
  assert.equal(untrustedPage.window.__biliToySquareOpenShim, undefined,
    'non-Bilibili pages must not install the shim');
}

function testAppBridgeV2TopLevelCallbackAndToyScheme() {
  const callbacks = [];
  const timers = [];
  const location = { href: 'https://www.bilibili.com/h5/btoy/square/' };
  const window = {};
  vm.runInNewContext(appShimScript, {
    window, location,
    setTimeout(fn) { timers.push(fn); },
  }, { filename: 'BILI_APP_BRIDGE_SHIM_JS' });
  window.biliInjectV2.biliCallbackReceived = (id, response) => callbacks.push({ id, response });
  window.biliInjectV2.postMessage(JSON.stringify({
    method: 'global.getAllSupport', data: {}, callbackId: 7,
  }));
  window.biliInjectV2.postMessage(JSON.stringify({
    method: 'ability.openScheme',
    data: { url: 'bilibili://toy/detail/hexroguelike?from_spmid=333.40246' },
    callbackId: 8,
  }));
  for (const fn of timers) fn();
  assert.deepEqual(callbacks.map(({ id }) => id), [7, 8], 'official V2 top-level callback IDs are answered');
  assert.equal(callbacks[0].response.code, 0);
  assert.ok(callbacks[0].response.data.methods.includes('ability.openScheme'));
  assert.equal(location.href, 'bilibili://toy/detail/hexroguelike?from_spmid=333.40246');
}

function toPlainJson(value) {
  return JSON.parse(JSON.stringify(value));
}

function createHarness({ nativeBridgeAvailable = true, nativeExpectedToken = ACTION_TOKEN } = {}) {
  const logs = [];
  const timers = [];
  const callbacks = [];
  const listeners = new Map();
  const bridgeForwarded = [];
  const nativeActions = [];
  const nativeRejections = [];
  const frameMessages = [];
  const otherMessages = [];
  const otherWindow = {
    postMessage(message, targetOrigin) {
      otherMessages.push({ message, targetOrigin });
    },
  };
  const frameWindow = {
    postMessage(message, targetOrigin) {
      frameMessages.push({ message, targetOrigin });
    },
  };
  const frame = {
    src: `${TOY_ORIGIN}/game/index.html`,
    contentWindow: frameWindow,
  };
  const unrelatedFrame = {
    src: `${PAGE_ORIGIN}/embed/other-content`,
    contentWindow: otherWindow,
  };
  const bridge = {
    biliCallbackReceived(callbackId, value) {
      callbacks.push({ callbackId, value, receiver: this });
    },
    postMessage(raw) {
      bridgeForwarded.push(raw);
    },
  };
  const window = {
    biliInjectV2: bridge,
    __TOY_META__: { author_mid: '123456' },
    addEventListener(type, listener, options) {
      const registrations = listeners.get(type) || [];
      registrations.push({ listener, options });
      listeners.set(type, registrations);
    },
    removeEventListener(type, listener) {
      const registrations = listeners.get(type) || [];
      listeners.set(type, registrations.filter((entry) => entry.listener !== listener));
    },
  };
  if (nativeBridgeAvailable) {
    window.BiliToyAndroidActionBridge = {
      dispatchAction(raw, token) {
        const payload = JSON.parse(raw);
        if (token !== nativeExpectedToken) {
          nativeRejections.push({ payload, token });
          return;
        }
        nativeActions.push({ payload, token });
      },
    };
  }
  const document = {
    querySelectorAll(selector) {
      assert.equal(selector, 'iframe');
      return [unrelatedFrame, frame];
    },
  };
  const location = {
    hostname: 'www.bilibili.com',
    origin: PAGE_ORIGIN,
    pathname: '/toy/test-game',
    href: `${PAGE_ORIGIN}/toy/test-game`,
  };
  const console = {
    log(line) {
      logs.push(line);
    },
  };

  vm.runInNewContext(bridgeScript, {
    window,
    document,
    location,
    console,
    URL,
    setTimeout(callback) {
      timers.push(callback);
      return timers.length;
    },
  }, { filename: 'BILI_TOY_ANDROID_BRIDGE_COMPAT_JS' });

  function dispatchMessage({
    data,
    origin = TOY_ORIGIN,
    source = frameWindow,
  }) {
    const event = {
      data,
      origin,
      source,
      stopped: false,
      immediateStopped: false,
      stopPropagation() {
        this.stopped = true;
      },
      stopImmediatePropagation() {
        this.immediateStopped = true;
        this.stopped = true;
      },
    };
    for (const { listener } of [...(listeners.get('message') || [])]) {
      if (event.immediateStopped) break;
      if (typeof listener === 'function') listener.call(window, event);
      else listener.handleEvent(event);
    }
    return event;
  }

  function parsedLogs() {
    return logs
      .filter((line) => typeof line === 'string' && line.startsWith('BILI_TOY_DIAG:'))
      .map((line) => JSON.parse(line.slice('BILI_TOY_DIAG:'.length)));
  }

  return {
    bridge,
    bridgeForwarded,
    callbacks,
    dispatchMessage,
    frameMessages,
    frameWindow,
    nativeActions,
    nativeRejections,
    location,
    logs: parsedLogs,
    otherMessages,
    otherWindow,
    timers,
    window,
  };
}

function rpcRequest(id, payload) {
  return { ns: 'toy-sdk-rpc', type: 'request', id, payload };
}

function testVideoNavigationAndTrustBoundaries() {
  const h = createHarness();
  const forwardedToToy = [];
  h.window.addEventListener('message', (event) => {
    forwardedToToy.push(event.data);
  });

  const navigate = rpcRequest('video-1', {
    kind: 'navigate',
    req: { type: 'video', id: 'BV1abCDef123' },
  });
  const trustedEvent = h.dispatchMessage({ data: navigate });
  assert.equal(trustedEvent.immediateStopped, true, 'trusted video navigation must be intercepted');
  assert.equal(trustedEvent.stopped, true);
  assert.deepEqual(toPlainJson(h.frameMessages), [{
    message: {
      ns: 'toy-sdk-rpc',
      type: 'response',
      id: 'video-1',
      payload: { ok: true },
    },
    targetOrigin: TOY_ORIGIN,
  }], 'the Toy receives the object-shaped RPC response at its origin');
  assert.deepEqual(h.nativeActions, [{
    payload: { event: 'native-action', action: 'video', bvid: 'BV1abCDef123' },
    token: ACTION_TOKEN,
  }], 'trusted video navigation is sent through the native interface with the page token');
  assert.deepEqual(forwardedToToy, [], 'intercepted navigation does not reach later message listeners');

  const nonVideo = h.dispatchMessage({
    data: rpcRequest('not-video', { kind: 'navigate', req: { type: 'article', id: 'BV1abCDef123' } }),
  });
  assert.equal(nonVideo.stopped, false, 'non-video navigation remains unhandled');
  assert.equal(forwardedToToy.length, 1);

  const badVideoId = h.dispatchMessage({
    data: rpcRequest('bad-bvid', { kind: 'navigate', req: { type: 'video', id: 'BV1short' } }),
  });
  assert.equal(badVideoId.stopped, false, 'invalid video IDs remain unhandled');
  assert.equal(forwardedToToy.length, 2);

  const badOrigin = h.dispatchMessage({
    data: navigate,
    origin: 'https://untrusted.example',
  });
  assert.equal(badOrigin.stopped, false, 'untrusted origins are not intercepted');
  const badSource = h.dispatchMessage({
    data: navigate,
    source: h.otherWindow,
  });
  assert.equal(badSource.stopped, false, 'untrusted frame sources are not intercepted');
  assert.equal(forwardedToToy.length, 4);
  assert.equal(h.frameMessages.length, 1, 'untrusted navigation sends no RPC response');
  assert.equal(
    h.nativeActions.filter(({ payload }) => payload.event === 'native-action' && payload.action === 'video').length,
    1,
    'non-video and untrusted navigation send no native video action',
  );
}

function testJsbVideoNavigationAndTrustBoundaries() {
  const h = createHarness();
  const forwardedToApp = [];
  h.window.addEventListener('message', (event) => {
    forwardedToApp.push(event.data);
  });

  const navigate = rpcRequest('jsb-video-1', {
    kind: 'jsb',
    method: 'toy.navigate',
    params: { type: 1, id: 'BV1abCDef123', extra: {} },
  });
  const trustedEvent = h.dispatchMessage({ data: navigate });
  assert.equal(trustedEvent.immediateStopped, true, 'trusted JSB video navigation must be intercepted');
  assert.equal(trustedEvent.stopped, true);
  assert.deepEqual(toPlainJson(h.frameMessages), [{
    message: {
      ns: 'toy-sdk-rpc',
      type: 'response',
      id: 'jsb-video-1',
      payload: { ok: true, data: { code: 0, data: {}, message: '' } },
    },
    targetOrigin: TOY_ORIGIN,
  }], 'the Toy receives a successful JSB response envelope at its origin');
  assert.deepEqual(h.nativeActions, [{
    payload: { event: 'native-action', action: 'video', bvid: 'BV1abCDef123' },
    token: ACTION_TOKEN,
  }], 'trusted JSB navigation is sent through the native interface with the page token');
  assert.deepEqual(forwardedToApp, [], 'intercepted JSB navigation does not reach later message listeners');

  const nonVideo = h.dispatchMessage({
    data: rpcRequest('jsb-not-video', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 2, id: '12345' },
    }),
  });
  assert.equal(nonVideo.stopped, false, 'non-video JSB navigation remains unhandled');
  const badVideoId = h.dispatchMessage({
    data: rpcRequest('jsb-bad-bvid', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 1, id: 'BV1short' },
    }),
  });
  assert.equal(badVideoId.stopped, false, 'invalid JSB video IDs remain unhandled');
  const otherMethod = h.dispatchMessage({
    data: rpcRequest('jsb-other-method', {
      kind: 'jsb', method: 'toy.getContainerState', params: {},
    }),
  });
  assert.equal(otherMethod.stopped, false, 'other JSB methods remain unhandled');

  const badOrigin = h.dispatchMessage({ data: navigate, origin: 'https://untrusted.example' });
  assert.equal(badOrigin.stopped, false, 'untrusted origins are not intercepted');
  const badSource = h.dispatchMessage({ data: navigate, source: h.otherWindow });
  assert.equal(badSource.stopped, false, 'untrusted frame sources are not intercepted');
  assert.equal(forwardedToApp.length, 5, 'non-video and untrusted JSB traffic stays with the host');
  assert.equal(h.frameMessages.length, 1, 'untrusted JSB navigation sends no RPC response');
  assert.equal(
    h.nativeActions.filter(({ payload }) => payload.event === 'native-action' && payload.action === 'video').length,
    1,
    'only valid trusted JSB video navigation emits a native video action',
  );
}

function testGameHubToyNavigateRoutesSlugSafely() {
  const h = createHarness();
  h.location.pathname = '/toy/GameHub/index.html';
  h.location.href = `${PAGE_ORIGIN}/toy/GameHub/index.html`;
  let hostNavigationRequests = 0;
  h.window.addEventListener('message', (event) => {
    const message = event.data;
    if (message?.type !== 'request' || message.payload?.method !== 'toy.navigate') return;
    hostNavigationRequests += 1;
    event.source.postMessage({
      ns: 'toy-sdk-rpc', type: 'response', id: message.id, payload: { ok: false },
    }, TOY_ORIGIN);
  });

  const valid = h.dispatchMessage({
    data: rpcRequest('gamehub-child-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 6, id: 'volcano-child-slug' },
    }),
  });
  assert.equal(valid.stopped, true, 'trusted GameHub child-Toy navigation is handled before the failing host path');
  assert.equal(
    h.location.href,
    `${PAGE_ORIGIN}/toy/volcano-child-slug/index.html`,
    'a valid slug navigates to the canonical same-WebView Toy page',
  );
  assert.equal(hostNavigationRequests, 0, 'the host error handler does not receive the supported GameHub request');
  assert.deepEqual(
    JSON.parse(JSON.stringify(
      h.frameMessages.filter(({ message }) => message.id === 'gamehub-child-private-id'),
    )),
    [{
      message: {
        ns: 'toy-sdk-rpc', type: 'response', id: 'gamehub-child-private-id',
        payload: { ok: true, data: { code: 0, data: {}, message: '' } },
      },
      targetOrigin: TOY_ORIGIN,
    }],
    'the GameHub iframe receives the successful navigation acknowledgement',
  );
  assert.ok(h.logs().some((entry) =>
    entry.event === 'toy-navigate-response' && entry.result === 'success'),
  'the successful GameHub response remains diagnosable');
  assert.equal(
    JSON.stringify(h.logs()).includes('volcano-child-slug'),
    false,
    'diagnostics do not expose the child Toy slug',
  );

  h.location.href = `${PAGE_ORIGIN}/toy/GameHub/index.html`;
  const stringType = h.dispatchMessage({
    data: rpcRequest('gamehub-string-type-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: '6', id: 'string-type-child' },
    }),
  });
  assert.equal(stringType.stopped, true, 'numeric-string type 6 follows the same strict GameHub route');
  assert.equal(
    h.location.href,
    `${PAGE_ORIGIN}/toy/string-type-child/index.html`,
    'numeric-string type 6 uses the canonical Toy URL',
  );
  assert.equal(
    JSON.stringify(h.logs()).includes('string-type-child'),
    false,
    'diagnostics also omit the numeric-string request target',
  );

  h.location.href = `${PAGE_ORIGIN}/toy/GameHub/index.html`;
  const invalidSlug = h.dispatchMessage({
    data: rpcRequest('gamehub-invalid-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 6, id: '../outside' },
    }),
  });
  assert.equal(invalidSlug.stopped, false, 'path-like IDs are not accepted as Toy slugs');
  assert.equal(h.location.href, `${PAGE_ORIGIN}/toy/GameHub/index.html`, 'an invalid slug cannot change the URL');
  assert.equal(hostNavigationRequests, 1, 'invalid navigation remains with the official host path');

  h.location.pathname = '/toy/other-game/index.html';
  h.location.href = `${PAGE_ORIGIN}/toy/other-game/index.html`;
  const wrongPage = h.dispatchMessage({
    data: rpcRequest('not-gamehub-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 6, id: 'another-child' },
    }),
  });
  assert.equal(wrongPage.stopped, false, 'type=6 routing stays scoped to the official GameHub page');
  assert.equal(h.location.href, `${PAGE_ORIGIN}/toy/other-game/index.html`, 'other Toy pages are not redirected');

  h.location.pathname = '/toy/GameHub/index.html';
  h.location.href = `${PAGE_ORIGIN}/toy/GameHub/index.html`;
  const untrusted = h.dispatchMessage({
    data: rpcRequest('untrusted-gamehub-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 6, id: 'untrusted-child' },
    }),
    origin: 'https://untrusted.example',
  });
  assert.equal(untrusted.stopped, false, 'untrusted origins cannot navigate even with a valid Toy slug');
  assert.equal(h.location.href, `${PAGE_ORIGIN}/toy/GameHub/index.html`, 'untrusted messages cannot change the URL');

  const untrustedSource = h.dispatchMessage({
    data: rpcRequest('untrusted-source-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 6, id: 'untrusted-source-child' },
    }),
    source: h.otherWindow,
  });
  assert.equal(untrustedSource.stopped, false, 'untrusted iframe sources cannot navigate');
  assert.equal(h.location.href, `${PAGE_ORIGIN}/toy/GameHub/index.html`, 'untrusted iframe sources cannot change the URL');
}

function testToyNavigateDiagnosticsAreSanitizedAndCorrelated() {
  const h = createHarness();
  h.window.addEventListener('message', (event) => {
    if (event.data?.type !== 'request' || event.data.payload?.method !== 'toy.navigate') return;
    const result = ['navigate-slug-private-id', 'navigate-error'].includes(event.data.id)
      ? { ok: false } : { ok: true, data: { code: 0 } };
    event.source.postMessage({
      ns: 'toy-sdk-rpc',
      type: 'response',
      id: event.data.id,
      payload: result,
    }, TOY_ORIGIN);
  });

  h.dispatchMessage({
    data: rpcRequest('navigate-bv-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 1, id: 'BV1abCDef123' },
    }),
  });
  h.dispatchMessage({
    data: rpcRequest('navigate-numeric-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 2, id: '5780350732288' },
    }),
  });
  h.dispatchMessage({
    data: rpcRequest('navigate-slug-private-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 'game', id: 'child-game' },
    }),
  });
  h.dispatchMessage({
    data: rpcRequest('navigate-error', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 'untrusted-type-secret', id: 'private/id?secret=value' },
    }),
  });

  const logs = h.logs();
  assert.deepEqual(
    logs.filter((entry) => entry.event === 'toy-navigate-request')
      .map(({ type, target }) => ({ type, target })),
    [
      { type: '1', target: 'bv' },
      { type: '2', target: 'numeric' },
      { type: 'game', target: 'slug' },
      { type: 'other', target: 'other' },
    ],
    'only bounded navigation types and coarse target categories are logged',
  );
  assert.deepEqual(
    logs.filter((entry) => entry.event === 'toy-navigate-response').map(({ result }) => result),
    ['success', 'success', 'error', 'error'],
    'response results are correlated to the trusted Toy request without exposing RPC IDs',
  );
  const serializedLogs = JSON.stringify(logs);
  for (const privateValue of [
    'BV1abCDef123', '5780350732288', 'child-game', 'private/id?secret=value',
    'navigate-bv-private-id', 'navigate-numeric-private-id', 'navigate-slug-private-id',
    'untrusted-type-secret',
  ]) {
    assert.equal(serializedLogs.includes(privateValue), false, `diagnostics must omit ${privateValue}`);
  }

  const navigationDiagnosticCount = (entries) => entries.filter((entry) =>
    entry.event === 'toy-navigate-request' || entry.event === 'toy-navigate-response').length;
  const beforeUntrusted = navigationDiagnosticCount(logs);
  h.dispatchMessage({
    data: rpcRequest('untrusted-origin-id', {
      kind: 'jsb', method: 'toy.navigate', params: { type: 2, id: 'private-untrusted-id' },
    }),
    origin: 'https://untrusted.example',
  });
  assert.equal(
    navigationDiagnosticCount(h.logs()),
    beforeUntrusted,
    'untrusted message origins are not diagnosed or correlated',
  );
}

function runAuthorRelationCase(name, {
  requestId = `author-${name}`,
  responseId = requestId,
  payload = { ok: true, data: { status: 'ok', data: { isFollowing: false, isAuthor: false } } },
  responseTarget = 'frame',
} = {}) {
  const h = createHarness();
  const outgoingResponse = {
    ns: 'toy-sdk-rpc',
    type: 'response',
    id: responseId,
    payload,
  };
  const forwardedAtApp = [];
  h.window.addEventListener('message', (event) => {
    forwardedAtApp.push(event.data);
    if (event.data && event.data.type === 'request' && event.data.payload?.kind === 'authorRelation') {
      if (responseTarget === 'frame') event.source.postMessage(outgoingResponse, TOY_ORIGIN);
    }
    if (event.data && event.data.type === 'request' &&
        event.data.payload?.kind !== 'authorRelation' && responseTarget === 'other') {
      event.source.postMessage(outgoingResponse, TOY_ORIGIN);
    }
  });

  h.dispatchMessage({
    data: rpcRequest(requestId, { kind: 'authorRelation' }),
  });
  if (responseTarget === 'other') {
    h.dispatchMessage({
      data: rpcRequest(`other-${name}`, { kind: 'unrelatedMethod' }),
      source: h.otherWindow,
    });
  }

  const sentResponses = responseTarget === 'other' ? h.otherMessages : h.frameMessages;
  assert.deepEqual(
    sentResponses,
    [{ message: outgoingResponse, targetOrigin: TOY_ORIGIN }],
    `${name}: outgoing RPC response is forwarded unchanged`,
  );
  assert.ok(
    h.logs().some((entry) => entry.event === 'rpc-out' && entry.type === 'response' && entry.result === 'response-sent'),
    `${name}: response forwarding is observable`,
  );
  assert.equal(
    h.nativeActions.filter(({ payload }) => payload.event === 'native-action' && payload.action === 'author').length,
    name === 'eligible' ? 1 : 0,
    `${name}: only the matching successful relation response may request the native author action`,
  );
  if (name === 'eligible') {
    assert.deepEqual(
      h.nativeActions.filter(({ payload }) => payload.event === 'native-action' && payload.action === 'author'),
      [{ payload: { event: 'native-action', action: 'author', mid: 123456 }, token: ACTION_TOKEN }],
    );
  }
  assert.ok(forwardedAtApp.length >= 1, `${name}: app message listener still receives the message`);
  return h;
}

function testAuthorRelationGatingAndForwarding() {
  runAuthorRelationCase('eligible');
  runAuthorRelationCase('already-following', {
    payload: { ok: true, data: { status: 'ok', data: { isFollowing: true, isAuthor: false } } },
  });
  runAuthorRelationCase('author-account', {
    payload: { ok: true, data: { status: 'ok', data: { isFollowing: false, isAuthor: true } } },
  });
  runAuthorRelationCase('unknown-relation', {
    payload: { ok: true, data: { status: 'ok', data: {} } },
  });
  runAuthorRelationCase('failed-request', {
    payload: { ok: false, data: { status: 'error', data: { isFollowing: false, isAuthor: false } } },
  });
  runAuthorRelationCase('wrong-response-id', { responseId: 'unmatched-id' });
  runAuthorRelationCase('wrong-response-source', { responseTarget: 'other' });
}

function testAuthorPromptCanReopenAfterDismissal() {
  const h = createHarness();
  const requests = [];
  const payload = { ok: true, data: { status: 'ok', data: { isFollowing: false, isAuthor: false } } };
  h.window.addEventListener('message', (event) => {
    if (event.data?.type === 'request' && event.data.payload?.kind === 'authorRelation') {
      requests.push(event);
    }
  });

  function respond(index, id) {
    requests[index].source.postMessage({
      ns: 'toy-sdk-rpc',
      type: 'response',
      id,
      payload,
    }, TOY_ORIGIN);
  }

  h.dispatchMessage({ data: rpcRequest('first', { kind: 'authorRelation' }) });
  h.dispatchMessage({ data: rpcRequest('pending-before-dismiss', { kind: 'authorRelation' }) });
  respond(0, 'first');
  assert.equal(
    h.nativeActions.filter(({ payload }) => payload.event === 'native-action' && payload.action === 'author').length,
    1,
    'the first explicit not-following relation opens the author prompt',
  );

  h.window.__biliToyAndroidResetAuthorPrompt();
  respond(1, 'pending-before-dismiss');
  assert.equal(
    h.nativeActions.filter(({ payload }) => payload.event === 'native-action' && payload.action === 'author').length,
    1,
    'responses to requests started before dismissal do not reopen the prompt',
  );

  h.dispatchMessage({ data: rpcRequest('after-dismiss', { kind: 'authorRelation' }) });
  respond(2, 'after-dismiss');
  assert.equal(
    h.nativeActions.filter(({ payload }) => payload.event === 'native-action' && payload.action === 'author').length,
    2,
    'a fresh not-following relation after dismissal can reopen the prompt',
  );
}

function testCallbackIdCompatibility() {
  const h = createHarness();
  const topLevelRequest = { method: 'global.getAllSupport', callbackId: 'callback-top' };
  const nestedAbilityRequest = {
    method: 'toy.getAbilities',
    data: JSON.stringify({ callbackId: 'callback-nested' }),
  };

  h.bridge.postMessage(topLevelRequest);
  h.bridge.postMessage(nestedAbilityRequest);
  assert.equal(h.bridgeForwarded.length, 0, 'compatibility methods are answered by the bridge shim');
  assert.equal(h.timers.length, 2, 'both recognized methods schedule their callback');
  for (const callback of h.timers) callback();

  assert.deepEqual(
    h.callbacks.map(({ callbackId, value }) => ({ callbackId, value: toPlainJson(value) })),
    [
      {
        callbackId: 'callback-top',
        value: {
          code: 0,
          data: { methods: [
            'global.closeBrowser',
            'ability.openScheme',
            'ui.setScrollBounces',
            'ui.setNavigationHide',
            'system.observeScreenshot',
            'toy.getAbilities',
          ] },
          message: '',
        },
      },
      {
        callbackId: 'callback-nested',
        value: { code: 0, data: { abilities: [] }, message: '' },
      },
    ],
  );
  assert.ok(h.callbacks.every((entry) => entry.receiver === h.bridge), 'callbacks retain the bridge receiver');
}

function testNativeBridgeUnavailableAndTokenMismatch() {
  const request = rpcRequest('native-bridge-check', {
    kind: 'navigate',
    req: { type: 'video', id: 'BV1abCDef123' },
  });
  const unavailable = createHarness({ nativeBridgeAvailable: false });
  unavailable.dispatchMessage({ data: request });
  assert.equal(unavailable.nativeActions.length, 0, 'missing Android bridge never falls back to console dispatch');
  assert.ok(unavailable.logs().some((entry) =>
    entry.event === 'native-action-dispatch' && entry.result === 'bridge-unavailable'),
  'missing Android bridge remains diagnosable');

  const stalePage = createHarness({ nativeExpectedToken: 'token-from-a-different-page' });
  stalePage.dispatchMessage({ data: request });
  assert.equal(stalePage.nativeActions.length, 0, 'a page token mismatch cannot dispatch a native action');
  assert.equal(stalePage.nativeRejections.length, 1, 'the mismatched token reaches only the gated interface');
}

testWebViewTouchObserverUsesDispatchWithoutConsuming();
testSquareGateCompatibilityIsWiredOnlyToAndroidSquarePages();
testVideoNavigationAndTrustBoundaries();
testToySquareOpenShimRoutingAndAllowlist();
testAppBridgeV2TopLevelCallbackAndToyScheme();
testJsbVideoNavigationAndTrustBoundaries();
testGameHubToyNavigateRoutesSlugSafely();
testToyNavigateDiagnosticsAreSanitizedAndCorrelated();
testAuthorRelationGatingAndForwarding();
testAuthorPromptCanReopenAfterDismissal();
testCallbackIdCompatibility();
testNativeBridgeUnavailableAndTokenMismatch();
console.log('Android Toy bridge regression tests passed.');
