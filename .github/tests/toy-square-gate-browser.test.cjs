'use strict';

// Runs in Android CI only. This uses Chrome's real CSS hit testing; it is not an
// Android WebView or device test. The fixture mirrors the official square gate.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');
const { pathToFileURL } = require('node:url');

const source = fs.readFileSync(path.resolve(
  __dirname,
  '../../shared/src/androidMain/kotlin/erl/bilico/platform/PlatformWebView.android.kt',
), 'utf8');
const match = source.match(/private val BILI_TOY_SQUARE_GATE_COMPAT_JS = """([\s\S]*?)"""\.trimIndent\(\)/);
assert.ok(match, 'Android square gate compatibility script must exist');
const compatScript = match[1].replaceAll("${'$'}", '$');
const encodedScript = JSON.stringify(compatScript).replace(/</g, '\\u003c');

const html = `<!doctype html><html><head><meta charset="utf-8">
<style>html,body{margin:0} #card{position:fixed;left:0;top:0;width:100px;height:100px}</style>
</head><body data-status="RUNNING"><pre id="results"></pre><script>
(function () {
  const compat = ${encodedScript};
  const results = [];
  function check(name, location, options) {
    document.getElementById('bilico-toy-square-gate-compat')?.remove();
    document.getElementById('card')?.remove();
    document.getElementById('plaza-external-open-app-gate')?.remove();
    document.getElementById('different-gate')?.remove();
    window.__biliToySquareGateDetected = false;
    const card = document.createElement('button');
    card.id = 'card';
    card.textContent = 'Toy card';
    document.body.appendChild(card);
    const gate = document.createElement(options.tag || 'plaza-open-app');
    gate.id = options.id || 'plaza-external-open-app-gate';
    Object.assign(gate.style, {
      position: 'fixed', top: '0', left: '0', zIndex: '2147483647',
      display: 'block', width: '100vw', height: '100vh', background: 'transparent'
    });
    if (options.gateBeforeInjection) document.body.appendChild(gate);
    const run = () => new Function('location', compat)(location);
    run();
    if (!options.gateBeforeInjection) document.body.appendChild(gate);
    run(); // Reinjection must not duplicate the compatibility rule.
    const actual = document.elementFromPoint(25, 25);
    const pointerEvents = getComputedStyle(gate).pointerEvents;
    const styleCount = document.querySelectorAll('#bilico-toy-square-gate-compat').length;
    const passed = options.allow
      ? actual === card && pointerEvents === 'none' && styleCount === 1
      : actual === gate && pointerEvents !== 'none' && styleCount === (options.expectStyle ? 1 : 0);
    results.push({ name, passed, actual: actual && actual.tagName, pointerEvents, styleCount });
  }
  const official = { origin: 'https://www.bilibili.com', pathname: '/h5/btoy/square/' };
  check('gate already present', official, { gateBeforeInjection: true, allow: true });
  check('gate appended later', official, { allow: true });
  check('nested square route', { ...official, pathname: '/h5/btoy/square/recommend' }, { allow: true });
  check('other origin', { ...official, origin: 'https://evil.example' }, { allow: false });
  check('lookalike hostname', { ...official, origin: 'https://www.bilibili.com.evil.example' }, { allow: false });
  check('sibling route', { ...official, pathname: '/h5/btoy/square-other/' }, { allow: false });
  check('other route', { ...official, pathname: '/video/BV123' }, { allow: false });
  check('other tag', official, { tag: 'div', allow: false, expectStyle: true });
  check('other id', official, { id: 'different-gate', allow: false, expectStyle: true });
  document.getElementById('results').textContent = JSON.stringify(results);
  document.body.dataset.status = results.every(result => result.passed) ? 'PASS' : 'FAIL';
})();
</script></body></html>`;

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'bilico-toy-square-'));
try {
  const htmlPath = path.join(tmp, 'fixture.html');
  fs.writeFileSync(htmlPath, html);
  const chrome = process.env.CHROME_BIN || 'google-chrome';
  const result = spawnSync(chrome, [
    '--headless', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--window-size=800,600', `--user-data-dir=${path.join(tmp, 'profile')}`,
    '--virtual-time-budget=2000', '--dump-dom', pathToFileURL(htmlPath).href,
  ], { encoding: 'utf8', timeout: 30000, maxBuffer: 2 * 1024 * 1024 });
  if (result.error) throw result.error;
  assert.equal(result.status, 0, `Chrome failed: ${result.stderr}`);
  const resultBlock = result.stdout.match(/<pre id="results">([\s\S]*?)<\/pre>/);
  assert.ok(resultBlock, `fixture did not report results: ${result.stdout}`);
  assert.match(result.stdout, /<body data-status="PASS"/, `real CSS hit-test regression: ${resultBlock[1]}`);
  console.log(`Toy square real-browser hit tests passed: ${resultBlock[1]}`);
} finally {
  fs.rmSync(tmp, { recursive: true, force: true });
}
