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
const ACTION_TOKEN = 'per-toy-page-random-token';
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

const TOY_ORIGIN = 'https://www.bilibilitoy.com';
const PAGE_ORIGIN = 'https://www.bilibili.com';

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

testVideoNavigationAndTrustBoundaries();
testJsbVideoNavigationAndTrustBoundaries();
testAuthorRelationGatingAndForwarding();
testAuthorPromptCanReopenAfterDismissal();
testCallbackIdCompatibility();
testNativeBridgeUnavailableAndTokenMismatch();
console.log('Android Toy bridge regression tests passed.');
