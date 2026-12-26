import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { spawn, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const root = path.dirname(fileURLToPath(import.meta.url));
const edgeCandidates = [
  process.env.PROTOTYPE_EDGE_PATH,
  path.join(process.env['PROGRAMFILES(X86)'] || 'C:/Program Files (x86)', 'Microsoft/Edge/Application/msedge.exe'),
  path.join(process.env.PROGRAMFILES || 'C:/Program Files', 'Microsoft/Edge/Application/msedge.exe'),
].filter(Boolean);
const edgePath = edgeCandidates.find(candidate => fs.existsSync(candidate));
if (!edgePath) throw new Error('Microsoft Edge not found; set PROTOTYPE_EDGE_PATH to msedge.exe.');
if (typeof WebSocket !== 'function') throw new Error('Node.js with the built-in WebSocket API is required (Node 22+).');

const mime = { '.css': 'text/css; charset=utf-8', '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.mjs': 'text/javascript; charset=utf-8', '.svg': 'image/svg+xml' };
const server = http.createServer((req, res) => {
  const pathname = decodeURIComponent(new URL(req.url, 'http://127.0.0.1').pathname);
  const file = path.resolve(root, `.${pathname === '/' ? '/index.html' : pathname}`);
  const relative = path.relative(root, file);
  if (relative.startsWith('..') || path.isAbsolute(relative)) { res.writeHead(403).end(); return; }
  fs.readFile(file, (error, data) => {
    if (error) { res.writeHead(404).end('Not found'); return; }
    res.writeHead(200, { 'Content-Type': mime[path.extname(file)] || 'application/octet-stream', 'Cache-Control': 'no-store' });
    res.end(data);
  });
});
await new Promise((resolve, reject) => server.listen(0, '127.0.0.1', resolve).once('error', reject));
const baseUrl = `http://127.0.0.1:${server.address().port}/index.html`;
const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'ui-prototype-edge-'));
const edge = spawn(edgePath, [
  '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
  '--disable-background-networking', '--remote-debugging-port=0', '--remote-allow-origins=*',
  `--user-data-dir=${profile}`, 'about:blank',
], { stdio: 'ignore', windowsHide: true });

let ws;
const pending = new Map();
let sequence = 0;
const pageErrors = [];
const results = [];

function pause(ms) { return new Promise(resolve => setTimeout(resolve, ms)); }
async function connect() {
  const activePortFile = path.join(profile, 'DevToolsActivePort');
  let port;
  for (let i = 0; i < 160; i++) {
    if (edge.exitCode !== null) throw new Error(`Edge exited early (${edge.exitCode}).`);
    if (fs.existsSync(activePortFile)) {
      port = fs.readFileSync(activePortFile, 'utf8').trim().split(/\r?\n/)[0];
      if (port) break;
    }
    await pause(100);
  }
  if (!port) throw new Error('Edge did not publish a DevTools port.');
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  const page = pages.find(item => item.type === 'page');
  if (!page) throw new Error('No Edge page target was created.');
  ws = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((resolve, reject) => {
    ws.addEventListener('open', resolve, { once: true });
    ws.addEventListener('error', reject, { once: true });
  });
  ws.addEventListener('message', event => {
    const message = JSON.parse(event.data);
    if (message.method === 'Runtime.exceptionThrown') pageErrors.push(message.params.exceptionDetails.text || message.params.exceptionDetails.exception?.description || 'uncaught exception');
    if (message.method === 'Runtime.consoleAPICalled' && ['error', 'assert'].includes(message.params.type)) pageErrors.push(message.params.args.map(arg => arg.value || arg.description || '').join(' '));
    if (!message.id) return;
    const waiter = pending.get(message.id);
    if (!waiter) return;
    pending.delete(message.id);
    if (message.error) waiter.reject(new Error(message.error.message));
    else waiter.resolve(message.result);
  });
  await send('Page.enable');
  await send('Runtime.enable');
}
function send(method, params = {}) {
  const id = ++sequence;
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => { pending.delete(id); reject(new Error(`CDP timeout: ${method}`)); }, 10000);
    pending.set(id, {
      resolve: value => { clearTimeout(timer); resolve(value); },
      reject: error => { clearTimeout(timer); reject(error); },
    });
    ws.send(JSON.stringify({ id, method, params }));
  });
}
async function evaluate(expression) {
  const response = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
  if (response.exceptionDetails) throw new Error(response.exceptionDetails.exception?.description || response.exceptionDetails.text);
  return response.result?.value;
}
async function waitFor(expression, label = expression, timeout = 5000) {
  const end = Date.now() + timeout;
  while (Date.now() < end) {
    try { if (await evaluate(expression)) return; } catch { /* navigation can briefly remove the execution context */ }
    await pause(50);
  }
  throw new Error(`Timed out waiting for ${label}`);
}
async function reset() {
  await send('Page.navigate', { url: baseUrl });
  await waitFor(`document.readyState === 'complete' && typeof S === 'object'`, 'prototype load');
}
async function click(selector, focus = true) {
  const expression = `(() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el) throw new Error('Missing: ' + ${JSON.stringify(selector)}); if (focus && el.focus) el.focus(); el.click(); return true; })()`;
  await evaluate(expression.replace('if (focus && el.focus)', `if (${focus} && el.focus)`));
}
async function input(selector, value) {
  await evaluate(`(() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el) throw new Error('Missing input: ' + ${JSON.stringify(selector)}); el.value = ${JSON.stringify(value)}; el.dispatchEvent(new Event('input', { bubbles: true })); return true; })()`);
}
async function expect(expression, message) {
  if (!(await evaluate(expression))) throw new Error(message);
}
async function test(name, fn) {
  try { await fn(); results.push({ name, ok: true }); }
  catch (error) { results.push({ name, ok: false, error: String(error?.message || error) }); }
}

try {
  await connect();
  await reset();

  await test('9 页均可渲染且具备 main landmark、页标题和命名关联', async () => {
    await reset();
    for (const page of ['home', 'settings', 'capture', 'guide', 'mistakes', 'review', 'vocab', 'dictation', 'parent']) {
      await evaluate(`go(${JSON.stringify(page)}, { hold: true })`);
      await expect(`S.page === ${JSON.stringify(page)} && !!document.querySelector('main') && !!document.querySelector('#topbar-title') && document.querySelector('#p-' + S.page).getAttribute('aria-labelledby') === 'topbar-title'`, `${page} page landmark/title mismatch`);
    }
  });

  await test('首页日期按设备本地日期生成；首页家长入口已移至设置页', async () => {
    await reset();
    await expect(`document.querySelector('#home-date').textContent === formatLocalDate()`, 'home date does not match local date');
    await expect(`!document.querySelector('#p-home [data-go="parent"], #p-home [data-nav="parent"]')`, 'parent entry remains on home');
    await evaluate(`go('settings', { hold: true })`);
    await expect(`!!document.querySelector('#p-settings [data-go="parent"]')`, 'parent entry missing from settings');
  });

  await test('七种浅色主题统一暖白，夜间模式仍使用深色，横竖屏切换生效', async () => {
    await reset();
    const themes = ['blue', 'teal', 'indigo', 'violet', 'amber', 'slate', 'plum'];
    for (const accent of themes) {
      await evaluate(`S.accent = ${JSON.stringify(accent)}; S.mode = 'light'; render()`);
      await expect(`getComputedStyle(document.querySelector('#device')).getPropertyValue('--surface-app').trim().toLowerCase() === '#f7f5f4'`, `${accent} light surface is not warm white`);
    }
    await evaluate(`S.mode = 'dark'; render()`);
    await expect(`getComputedStyle(document.querySelector('#device')).getPropertyValue('--surface-app').trim().toLowerCase() !== '#f7f5f4'`, 'dark mode did not override the light surface');
    await click('#c-orient [data-orient="portrait"]');
    await expect(`S.orient === 'portrait' && document.querySelector('#device').dataset.orient === 'portrait'`, 'portrait orientation did not apply');
  });

await test('侧边导航、返回、首页入口和状态控制台路由可用', async () => {
    await reset();
    await click('[data-nav="settings"]');
    await expect(`S.page === 'settings'`, 'settings rail navigation failed');
    await click('[data-accentpick="plum"]');
    await expect(`S.accent === 'plum'`, 'accent picker failed');
    await click('[data-thememode="dark"]');
    await expect(`S.mode === 'dark' && S.themeChoice === 'dark'`, 'settings dark theme failed');
    await click('[data-nav="capture"]');
    await click('[data-back]');
    await expect(`S.page === 'home'`, 'back button did not return to home');
    await click('#home-entries [data-go="review"]');
    await expect(`S.page === 'review'`, 'home review entry failed');
    await click('#c-pages [data-page="vocab"]');
    await click('#c-states [data-state="empty"]');
    await expect(`S.page === 'vocab' && S.state === 'empty' && document.querySelector('#p-vocab').textContent.includes('词库为空')`, 'prototype console page/state controls failed');
    await click('#c-mode [data-mode="light"]');
    await expect(`S.mode === 'light'`, 'prototype console mode control failed');
  });

  await test('词库听写模式和开始按钮可到对应学习流程', async () => {
    await reset();
    await evaluate(`go('vocab', { hold: true })`);
    await click('[data-vmode="meaning"]');
    await expect(`F.dict.mode === 'meaning' && document.querySelector('[data-vmode="meaning"]').getAttribute('aria-checked') === 'true'`, 'meaning radio selection failed');
    await click('[data-vstart="random"]');
    await expect(`S.page === 'dictation' && F.dict.mode === 'meaning' && F.dict.orderMode === 'random'`, 'random practice start button failed');
  });

  await test('已做题拍照、草稿和诊断分支可完成自评', async () => {
    await reset();
    await evaluate(`go('capture', { mode: 'attempted', hold: true })`);
    await click('#p-capture [data-shot="photo"]');
    await click('#p-capture [data-shot="draft"]');
    await expect(`F.capture.hasPhoto && F.capture.hasDraft`, 'question/draft photo demo did not record both inputs');
    await click('[data-analyze]');
    await waitFor(`S.page === 'guide' && F.guide.mode === 'attempted' && F.guide.stage === 'hint'`, 'attempted-question diagnosis', 4000);
    await click('[data-selfeval]');
    await click('[data-self="半懂"]');
    await click('[data-finish]');
    await expect(`F.guide.stage === 'done' && document.querySelector('#p-guide').textContent.includes('已完成')`, 'attempted-question flow did not finish');
  });
await test('设置页紧凑按钮、pill、单选项和复选行点击高度至少 44px', async () => {
    await reset();
    await evaluate(`go('settings', { hold: true })`);
    const sizes = await evaluate(`[...document.querySelectorAll('#p-settings .btn, #p-settings .pill, #p-settings .seg__opt, #p-settings .check-field')].map(el => ({ tag: el.tagName, className: el.className, height: el.offsetHeight, minHeight: getComputedStyle(el).minHeight, text: el.innerText }))`);
    const short = sizes.filter(item => item.height < 44); if (short.length) throw new Error(JSON.stringify(short));
  });
  await test('学段确认可取消/确认，同步首页统计；单选组可用方向键操作', async () => {
    await reset();
    await evaluate(`go('settings', { hold: true })`);
    await click('[data-grade="九下"]');
    await expect(`document.querySelector('#scrim [role="alertdialog"][aria-modal="true"]') && document.activeElement.id === 'grade-confirm-title'`, 'grade confirmation did not open with focus');
    await evaluate(`document.activeElement.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true }))`);
    await expect(`document.activeElement.hasAttribute('data-grade-cancel')`, 'Tab did not move focus into the confirmation dialog');
    await evaluate(`document.activeElement.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', shiftKey: true, bubbles: true, cancelable: true }))`);
    await expect(`document.activeElement.hasAttribute('data-grade-confirm')`, 'Shift+Tab did not wrap focus within the confirmation dialog');
    await click('[data-grade-cancel]');
    await expect(`S.grade === '九上' && document.querySelector('#scrim').hidden && document.activeElement.dataset.grade === '九下'`, 'cancel did not restore grade/focus');
    await click('[data-grade="九下"]');
    await click('[data-grade-confirm]');
    await expect(`S.grade === '九下' && document.querySelector('#scrim').hidden`, 'grade confirmation did not apply');
    await evaluate(`go('home', { hold: true })`);
    await expect(`document.querySelector('#home-sub').textContent.includes('九下') && [...document.querySelectorAll('#home-stats .stat')].some(el => el.textContent.includes('九下'))`, 'home did not reflect selected grade');
    await evaluate(`go('settings', { hold: true }); const r = document.querySelector('[data-thememode="system"]'); r.focus(); r.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true, cancelable: true }))`);
    await expect(`document.querySelector('[data-thememode="light"]').getAttribute('aria-checked') === 'true'`, 'ArrowRight did not advance radio selection');
  });

  await test('API Key 显示、保存和清除设置可用', async () => {
    await reset();
    await evaluate(`go('settings', { hold: true })`);
    await input('#key-input', 'sk-test-123456');
    await click('#key-show');
    await expect(`document.querySelector('#key-input').type === 'text'`, 'show-key toggle did not reveal input');
    await click('#key-save');
    await expect(`S.keySaved && document.querySelector('#key-msg').textContent.includes('3456')`, 'key was not saved/masked');
    await click('#key-clear');
    await expect(`!S.keySaved && document.querySelector('#key-msg').textContent === ''`, 'key was not cleared');
  });

  await test('拍题分析进入引导，四轮提示、自评和完成流程闭环', async () => {
    await reset();
    await evaluate(`go('capture', { mode: 'blank', hold: true })`);
    await expect(`document.querySelector('[data-analyze]').disabled`, 'analyze should start disabled without a photo');
    await click('[data-shot="photo"]');
    await expect(`!document.querySelector('[data-analyze]').disabled`, 'photo did not enable analysis');
    await click('[data-analyze]');
    await waitFor(`S.page === 'guide' && F.guide.stage === 'hint'`, 'analysis-to-guide transition', 4000);
    for (let i = 0; i < 4; i++) await click('[data-next]');
    await expect(`F.guide.stage === 'selfeval' && !!document.querySelector('[data-finish][disabled]')`, 'four hints did not require self-evaluation');
    await click('[data-self="懂了"]');
    await click('[data-finish]');
    await expect(`F.guide.stage === 'done' && document.querySelector('#p-guide').textContent.includes('已完成')`, 'guide did not complete');
  });

  await test('拆成小步、作答照片和解析分支可进入自评', async () => {
    await reset();
    await evaluate(`go('guide', { hold: true }); setState('hint')`);
    await click('[data-split]');
    await expect(`F.guide.split && F.guide.used === 1 && document.querySelector('#p-guide').textContent.includes('拆成小步')`, 'split guidance did not render');
    await click('[data-album]');
    await waitFor(`F.guide.used === 2 && document.querySelector('#status-announcer').textContent.includes('已添加作答照片')`, 'answer-photo demo action');
    await click('[data-solution]');
    await expect(`F.guide.stage === 'solution' && document.querySelector('#p-guide').textContent.includes('分步解析')`, 'solution view did not open');
    await click('[data-selfeval]');
    await expect(`F.guide.stage === 'selfeval' && document.querySelectorAll('[role="radio"][data-self]').length === 3`, 'solution branch did not open self-evaluation');
  });

  await test('错题筛选、抽屉 Escape/关闭按钮/背景关闭和焦点还原', async () => {
    await reset();
    await evaluate(`go('mistakes', { hold: true })`);
    await click('[data-mfilter="待攻克"]');
    await expect(`document.querySelector('[data-mfilter="待攻克"]').getAttribute('aria-pressed') === 'true' && document.querySelectorAll('#p-mistakes [data-mopen]').length > 0`, 'mistake filter did not update');
    const opener = await evaluate(`document.querySelector('#p-mistakes [data-mopen]').dataset.mopen`);
    await click(`[data-mopen="${opener}"]`);
    await expect(`document.querySelector('#scrim [role="dialog"][aria-modal="true"]') && document.activeElement.id === 'mistake-dialog-title' && document.querySelector('.app').inert`, 'mistake drawer semantics/focus missing');
    await evaluate(`document.activeElement.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true }))`);
    await expect(`document.activeElement.hasAttribute('data-closescrim')`, 'Tab did not move focus to the drawer close control');
    await evaluate(`document.activeElement.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }))`);
    await expect(`document.querySelector('#scrim').hidden && !document.querySelector('.app').inert && document.activeElement.dataset.mopen === ${JSON.stringify(opener)}`, 'Escape did not close and restore focus');
    await click(`[data-mopen="${opener}"]`);
    await click('[data-closescrim]');
    await expect(`document.querySelector('#scrim').hidden`, 'drawer close button failed');
    await click(`[data-mopen="${opener}"]`);
    await evaluate(`document.querySelector('#scrim').click()`);
    await expect(`document.querySelector('#scrim').hidden`, 'backdrop click failed');
  });

  await test('复习原题自评、参考答案、变式题提交和完成流程', async () => {
    await reset();
    await evaluate(`go('review', { hold: true })`);
    await click('[data-rans]');
    await expect(`document.querySelector('#p-review').textContent.includes('参考答案：x = 12')`, 'reference answer did not show');
    await click('[data-rself="1"]');
    await click('[data-rnext]');
    await input('#r-input', '8');
    await click('[data-rsubmit]');
    await expect(`F.review.feedback.ok && document.querySelector('#p-review').textContent.includes('记下了')`, 'variant answer was not checked');
    await click('[data-rnext]');
    await click('[data-rself="0"]');
    await expect(`document.querySelector('#p-review').textContent.includes('进入回炉')`, 'incorrect self-rating feedback missing');
    await click('[data-rnext]');
    await expect(`S.state === 'done' && document.querySelector('#p-review').textContent.includes('这场复习完成了')`, 'review did not finish');
  });

  await test('词库手动导入、重复识别、无效行和相册识别确认/取消', async () => {
    await reset();
    await evaluate(`go('vocab', { hold: true })`);
    const before = await evaluate('D.words.length');
    await input('#v-input', 'testword n. 测试词\napple n. 苹果');
    await click('[data-vparse]');
    await expect(`D.words.length === ${before + 1} && document.querySelector('#p-vocab').textContent.includes('重复跳过 1 个')`, 'manual import or duplicate handling failed');
    await input('#v-input', '???\nword');
    await click('[data-vparse]');
    await expect(`document.querySelector('#p-vocab').textContent.includes('格式无法识别')`, 'invalid rows were not reported');
    const beforePhoto = await evaluate('D.words.length');
    await click('[data-vshot]');
    await expect(`S.state === 'confirm' && document.querySelectorAll('#p-vocab [data-vconfirm]').length === 1`, 'photo recognition confirmation did not open');
    await click('[data-vcancel]');
    await expect(`S.state === 'imported' && D.words.length === ${beforePhoto}`, 'cancel imported photo words unexpectedly');
    await click('[data-vshot]');
    await click('[data-vconfirm]');
    await expect(`D.words.length > ${beforePhoto} && document.querySelector('#p-vocab').textContent.includes('导入完成')`, 'confirmed photo word import failed');
  });

  await test('拼写听写支持重听、慢速重听、错误反馈和正确完成', async () => {
    await reset();
    await evaluate(`go('dictation', { mode: 'spell', orderMode: 'list', hold: true })`);
    await click('[data-replay]');
    await click('[data-slow]');
    await expect(`F.dict.replays === 2 && F.dict.lastPlayback === 'slow'`, 'replay controls did not update demo state');
    const first = await evaluate('currentDictationWord().w');
    await input('#d-input', `${first}x`);
    await click('[data-dsubmit]');
    await expect(`document.querySelector('#p-dictation').textContent.includes('不对')`, 'wrong spelling feedback missing');
    await click('[data-dnext]');
    for (let i = 1; i < 3; i++) {
      const word = await evaluate('currentDictationWord().w');
      await input('#d-input', word.toUpperCase());
      await click('[data-dsubmit]');
      await click('[data-dnext]');
    }
    await expect(`S.state === 'done' && document.querySelector('#p-dictation').textContent.includes('本次听写完成')`, 'spelling dictation did not complete');
  });

  await test('认义、听辨、随机顺序和跳过可用', async () => {
    await reset();
    await evaluate(`go('dictation', { mode: 'meaning', orderMode: 'random', hold: true })`);
    await expect(`F.dict.orderMode === 'random' && new Set(F.dict.order).size === D.words.length`, 'random order is not a word permutation');
    const meaning = await evaluate('currentDictationWord().m');
    await click(`[data-dchoice="${meaning}"]`);
    await click('[data-dnext]');
    await evaluate(`go('dictation', { mode: 'listen', orderMode: 'list', hold: true })`);
    await click('[data-dskip]');
    await click('[data-dskip]');
    await click('[data-dskip]');
    await expect(`S.state === 'done' && document.querySelector('#p-dictation').textContent.includes('本次听写完成')`, 'listen-mode skip flow did not finish');
  });

  await test('家长 PIN 首设校验、报告门禁、错误 PIN 和再次解锁', async () => {
    await reset();
    await evaluate(`go('parent', { hold: true })`);
    await expect(`S.state === 'pinset' && !document.querySelector('#p-parent').textContent.includes('掌握度')`, 'report leaked before PIN setup');
    await click('[data-pinok]');
    await expect(`document.querySelector('#pin-msg').textContent.includes('4~6 位数字')`, 'empty PIN setup was not rejected');
    await input('#p-parent .stack label:nth-of-type(1) input', '1234');
    await input('#p-parent .stack label:nth-of-type(2) input', '4321');
    await click('[data-pinok]');
    await expect(`document.querySelector('#pin-msg').textContent.includes('两次输入一致')`, 'mismatched PIN setup was not rejected');
    await input('#p-parent .stack label:nth-of-type(2) input', '1234');
    await click('[data-pinok]');
    await expect(`F.parent.unlocked && document.querySelector('#p-parent').textContent.includes('掌握度')`, 'valid PIN did not unlock report');
    await evaluate(`go('parent', { hold: true })`);
    await expect(`S.state === 'pin' && !document.querySelector('#p-parent').textContent.includes('掌握度')`, 'report was visible before re-authentication');
    await input('#p-parent input', '0000');
    await click('[data-pinok]');
    await expect(`document.querySelector('#pin-msg').textContent.includes('PIN 不正确')`, 'wrong PIN was not rejected');
    await input('#p-parent input', '1234');
    await click('[data-pinok]');
    await expect(`F.parent.unlocked`, 'correct PIN did not unlock again');
  });

  await test('家长报告周期切换、证据展开和 AI 点评操作可用', async () => {
    await reset();
    await evaluate(`F.parent.pin = '2468'; go('parent', { hold: true }); document.querySelector('#p-parent input').value = '2468'; document.querySelector('[data-pinok]').click()`);
    await click('[data-parent="monthly"]');
    await expect(`F.parent.kind === 'monthly' && document.querySelector('#topbar').textContent.includes('月报（30 天）')`, 'monthly report radio did not switch');
    await click('[data-evmore]');
    await expect(`document.querySelector('[data-evmore]').disabled && document.querySelector('[data-evmore]').textContent.includes('已展开')`, 'evidence expansion failed');
    await click('[data-aicomment]');
    await expect(`document.querySelector('#ai-out').textContent.includes('这周孩子主要卡在')`, 'AI comment demo output missing');
  });

  await test('页面流程关键状态有读屏播报区域；焦点操作不产生运行时异常', async () => {
    await reset();
    await expect(`!!document.querySelector('#status-announcer[role="status"][aria-live="polite"]')`, 'global live region missing');
    await evaluate(`go('guide', { hold: true }); setState('hint'); document.querySelector('[data-split]').click()`);
    await pause(50);
    await expect(`document.querySelector('#status-announcer').textContent.includes('小步')`, 'split announcement missing');
  });

  await pause(150);
  if (pageErrors.length) results.push({ name: '运行时检查：无未捕获异常 / console.error', ok: false, error: pageErrors.join(' | ') });
  else results.push({ name: '运行时检查：无未捕获异常 / console.error', ok: true });
  const failed = results.filter(result => !result.ok);
  console.log(JSON.stringify({ baseUrl, total: results.length, passed: results.length - failed.length, failed, results }, null, 2));
  if (failed.length) process.exitCode = 1;
} finally {
  try { ws?.close(); } catch { /* no-op */ }
  try { server.close(); } catch { /* no-op */ }
  if (edge.pid && edge.exitCode === null) {
    spawnSync('taskkill', ['/PID', String(edge.pid), '/T', '/F'], { stdio: 'ignore', windowsHide: true });
  }
  try { fs.rmSync(profile, { recursive: true, force: true }); } catch { /* temporary profile cleanup */ }
}
