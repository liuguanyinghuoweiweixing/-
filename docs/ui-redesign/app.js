/* ============================================================
   学习辅导 · UI 重设计原型
   路由 / 状态机 / 可走通流程
   ============================================================ */

const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const ico = (id, size = 20) =>
  `<svg aria-hidden="true" focusable="false" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><use href="#i-${id}"/></svg>`;
const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, ch => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[ch]);
const stars = (n, max = 5) =>
  `<span class="stars">${'★'.repeat(n)}<span class="stars__off">${'★'.repeat(max - n)}</span></span>`;
let returnFocusEl = null;
let focusPageTitleAfterRender = false;
let announcementTimer = 0;
let pendingGrade = null;

function formatLocalDate(date = new Date()) {
  const weekdays = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];
  return `${date.getMonth() + 1} 月 ${date.getDate()} 日 ${weekdays[date.getDay()]}`;
}

function announce(message) {
  const region = $('#status-announcer');
  if (!region) return;
  window.clearTimeout(announcementTimer);
  region.textContent = '';
  announcementTimer = window.setTimeout(() => { region.textContent = message; }, 20);
}

function captureFocusToken() {
  const active = document.activeElement;
  if (!(active instanceof HTMLElement) || active === document.body) return null;
  if (active.id) return { id: active.id };
  const attrs = ['data-nav', 'data-go', 'data-grade', 'data-thememode', 'data-accentpick', 'data-parent', 'data-mfilter', 'data-mopen', 'data-next', 'data-album', 'data-split', 'data-solution', 'data-selfeval', 'data-self', 'data-finish', 'data-retry', 'data-rself', 'data-rans', 'data-rsubmit', 'data-rnext', 'data-vmode', 'data-vstart', 'data-vshot', 'data-vconfirm', 'data-vcancel', 'data-vparse', 'data-replay', 'data-slow', 'data-dsubmit', 'data-dchoice', 'data-dskip', 'data-dnext', 'data-pinok', 'data-aicomment', 'data-evmore'];
  for (const attr of attrs) {
    if (!active.hasAttribute(attr)) continue;
    const value = active.getAttribute(attr);
    const matches = $$('[' + attr + ']').filter(el => el.getAttribute(attr) === value);
    return { attr, value, index: matches.indexOf(active) };
  }
  return null;
}

function restoreFocusToken(token) {
  if (!token) return;
  let target = null;
  if (token.id) target = document.getElementById(token.id);
  else if (token.attr) {
    const matches = $$('[' + token.attr + ']').filter(el => el.getAttribute(token.attr) === token.value);
    target = matches[token.index] || matches[0] || null;
  }
  if (target && !target.disabled && target.isConnected) target.focus({ preventScroll: true });
  else $('#topbar-title')?.focus({ preventScroll: true });
}

/* ---------------- 全局状态 ---------------- */
const S = {
  page: 'home',
  state: 'default',
  accent: 'blue',
  mode: 'light',
  orient: 'landscape',
  grade: '九上',
  keySaved: false,
  keyTail: '',
  themeChoice: 'system',
};

const PAGES = {
  home:      { title: '学习辅导', sub: '', back: false },
  settings:  { title: '设置', sub: '', back: true },
  capture:   { title: '拍一道还没做的题', sub: '', back: true },
  guide:     { title: '解题引导', sub: '', back: true },
  mistakes:  { title: '错题集', sub: '', back: true },
  review:    { title: '本周复习（周场）', sub: '', back: true },
  vocab:     { title: '英语听写', sub: '', back: true },
  dictation: { title: '听写', sub: '', back: true },
  parent:    { title: '家长模式', sub: '', back: true },
};

const PAGE_ORDER = ['home', 'capture', 'guide', 'mistakes', 'review', 'vocab', 'dictation', 'settings', 'parent'];
const PAGE_LABEL = {
  home: '首页', capture: '拍题', guide: '解题引导', mistakes: '错题集',
  review: '本周复习', vocab: '英语听写', dictation: '听写中', settings: '设置', parent: '家长模式',
};

/* 各页可切换状态（控制台用） */
const STATES = {
  home:      [['default', '有数据'], ['empty', '全空']],
  settings:  [['default', '未保存'], ['saved', '已保存']],
  capture:   [['empty', '未拍照'], ['photo', '已拍照'], ['loading', '提交中']],
  guide:     [['loading', '加载'], ['error', '出错'], ['hint', '提示轮'], ['solution', '看解析'],
              ['selfeval', '自评'], ['saving', '保存中'], ['done', '完成']],
  mistakes:  [['list', '有数据'], ['empty', '空态']],
  review:    [['run', '进行中'], ['empty', '空态'], ['done', '完成']],
  vocab:     [['imported', '已导入'], ['empty', '空词库'], ['confirm', '识别待确认']],
  dictation: [['spell', '拼写'], ['meaning', '认义'], ['listen', '听辨'], ['done', '完成']],
  parent:    [['pinset', '设 PIN'], ['pin', '输 PIN'], ['weekly', '周报'], ['monthly', '月报']],
};

/* ---------------- 数据（示例，语义自洽） ---------------- */
const D = {
  stats: [['学段', '九上'], ['知识点', '90'], ['错题', '0'], ['待复习', '0'], ['单词', '3']],
  statsEmpty: [['学段', '九上'], ['知识点', '90'], ['错题', '0'], ['待复习', '0'], ['单词', '0']],
  entries: [
    { go: 'review', tone: 'sand', ico: 'clock', name: '本周复习（周场）', meta: '0 题待复习' },
    { go: 'mistakes', tone: 'clay', ico: 'book', name: '错题集', meta: '0 题' },
    { go: 'vocab', tone: 'sage', ico: 'head', name: '英语听写', meta: '3 个词' },
  ],
  question: {
    stem: '解方程 2(x − 3) − (x + 1) = 5，写出完整过程。',
    node: '去括号—括号前是负号',
    d: 2,
  },
  hints: [
    { text: '先把两个括号都拆开，注意第二个括号前面是负号', stuck: '括号前是负号' },
    { text: '−(x + 1) 拆开是 −x − 1，不是 −x + 1', stuck: '拆括号时符号没变' },
    { text: '把常数项移到右边，合并同类项', stuck: '移项忘记变号' },
    { text: '两边同时除以 x 的系数', stuck: null },
  ],
  steps: [
    ['去括号', '2x − 6 − x − 1 = 5'],
    ['合并同类项', 'x − 7 = 5'],
    ['移项', 'x = 12'],
    ['检验', '代入原方程，左边 = 右边，成立'],
  ],
  mistakes: [
    { id: 1, stem: '解方程 2(x − 3) − (x + 1) = 5，写出完整过程。', subj: '数学', d: 2,
      node: '去括号—括号前是负号', st: '待攻克', gap: true, ans: 'x = 12',
      src: 'photo', ts: '12-25 23:52', img: 'IMG_0125.jpg' },
    { id: 2, stem: '已知 a + b = 5，ab = 3，求 a² + b² 的值。', subj: '数学', d: 3,
      node: '完全平方公式', st: '连续独立做对 2 次', gap: false, ans: '19',
      src: 'photo', ts: '12-24 20:10', img: 'IMG_0118.jpg' },
    { id: 3, stem: '（拍照题，点开看详情）', subj: '数学', d: 4,
      node: '配方法解一元二次方程', st: '未测', gap: false, ans: '',
      src: 'photo', ts: '12-23 21:05', img: 'IMG_0109.jpg' },
    { id: 4, stem: 'He ______ (finish) his homework already.', subj: '英语', d: 2,
      node: '现在完成时 already/yet', st: '已掌握', gap: false, ans: 'has finished',
      src: 'photo', ts: '12-22 19:40', img: 'IMG_0097.jpg' },
  ],
  words: [
    { w: 'apple', ph: '/ˈæpl/', pos: 'n.', m: '苹果', dim: ['on', 'on', 'off'] },
    { w: 'banana', ph: '/bəˈnɑːnə/', pos: 'n.', m: '香蕉', dim: ['on', 'off', 'off'] },
    { w: 'orange', ph: '/ˈɒrɪndʒ/', pos: 'n.', m: '橙子', dim: ['off', 'off', 'off'] },
  ],
  reviewItems: [
    { kind: 'origin', stem: '解方程 2(x − 3) − (x + 1) = 5，写出完整过程。', d: 2, ans: 'x = 12' },
    { kind: 'variant', stem: '解方程 3(x − 2) − (x + 4) = 6，x = ？', d: 2, ans: '8' },
    { kind: 'origin', stem: '已知 a + b = 5，ab = 3，求 a² + b² 的值。', d: 3, ans: '19' },
  ],
  parent: {
    overview: '作答 18 次 · 已测知识点 7 个 · 已毕业（连续 3 次跨 ≥14 天独立做对）1 个',
    mastery: [
      { s: '数', name: '配方法解一元二次方程', m: 36, band: '薄弱', arrow: '↑', gap: true },
      { s: '数', name: '去括号—括号前是负号', m: 58, band: '中等', arrow: '↑' },
      { s: '英', name: '现在完成时 already/yet', m: 45, band: '中等', arrow: '↓' },
      { s: '数', name: '有理数加减混合', m: 82, band: '熟练', arrow: '→' },
      { s: '英', name: '一般过去时', m: 76, band: '熟练', arrow: '↑' },
    ],
    weak: [['配方法解一元二次方程', 36, 2], ['去括号—括号前是负号', 58, 3]],
    causes: [['公式记错', 4], ['审题漏条件', 3], ['计算符号错', 2], ['概念没懂', 2]],
    calib: { self: 0.82, ai: 0.55, verdict: '偏乐观', note: '孩子自评高于 AI 判定（容易以为自己会）' },
    gaps: [['配方法解一元二次方程', 5, 3], ['去括号—括号前是负号', 4, 2]],
    evidence: [
      '12-26 21:10 · 配方法解一元二次方程 · 作答 · AI 错 / 自评 0.5 / HINTED / 3.0★ / α 0.23 / 0.14→0.19',
      '12-26 21:02 · 去括号—括号前是负号 · 复习 · AI 对 / 自评 1.0 / INDEP / 2.0★ / α 0.27 / 0.52→0.65',
      '12-25 20:40 · 配方法解一元二次方程 · 初始缺题（缺口）（不写数值证据，封顶 0.5）',
    ],
    ai: '这周孩子主要卡在配方法的符号与二次项系数处理上，属于方法没稳而不是不认真。建议周末先让他把完全平方公式口述一遍，再重做这两道。英语 now 的现在完成时与一般过去时仍有混用，可结合例句对比练习。下周重点：配方法、现在完成时；建议家长当面聊一次：为什么配方前要先处理二次项系数。',
  },
};

function createDictationOrder(orderMode = 'list') {
  const order = D.words.map((_, i) => i);
  if (orderMode !== 'random') return order;
  for (let i = order.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [order[i], order[j]] = [order[j], order[i]];
  }
  // A short practice set should still visibly differ from sequential mode.
  if (order.length > 1 && order.every((index, i) => index === i)) order.push(order.shift());
  return order;
}

function dictationOrder() {
  return F.dict.order.length ? F.dict.order : D.words.map((_, i) => i);
}

function currentDictationWord() {
  const order = dictationOrder();
  const index = order[F.dict.i];
  return D.words[index];
}

function dictationOptions(word, field) {
  const pool = [...D.words, { w: 'grape', m: '葡萄' }, { w: 'peach', m: '桃子' }, { w: 'pear', m: '梨' }];
  const key = field === 'w' ? 'w' : 'm';
  const values = [...new Set(pool.map(item => item[key]).filter(Boolean))];
  const answer = word[key];
  const others = values.filter(value => value !== answer);
  const offset = others.length ? F.dict.i % others.length : 0;
  const rotated = others.slice(offset).concat(others.slice(0, offset));
  return [answer, ...rotated.slice(0, 3)].sort((a, b) => String(a).localeCompare(String(b), 'zh-CN'));
}

function importWordRows(rows) {
  const known = new Set(D.words.map(word => word.w.toLocaleLowerCase()));
  let added = 0, skipped = 0;
  for (const row of rows) {
    const key = row.w.toLocaleLowerCase();
    if (known.has(key)) { skipped++; continue; }
    known.add(key);
    D.words.push({ w: row.w, ph: row.ph || '', pos: row.pos || '', m: row.m, dim: ['off', 'off', 'off'] });
    added++;
  }
  D.entries.find(entry => entry.go === 'vocab').meta = `${D.words.length} 个词`;
  return { added, skipped };
}

function parseWordRows(text) {
  const rows = [];
  let invalid = 0;
  for (const line of text.split(/\r?\n/).map(item => item.trim()).filter(Boolean)) {
    const match = line.match(/^([A-Za-z][A-Za-z'-]*)(?:\s+(.+))?$/);
    if (!match || !match[2]) { invalid++; continue; }
    const parts = match[2].trim().split(/\s+/);
    let ph = '', pos = '';
    if (parts[0] && (/^\/.+\/$/.test(parts[0]) || /^\[.+\]$/.test(parts[0]))) ph = parts.shift();
    if (parts[0] && /^(?:n|v|vt|vi|aux|adj|adv|prep|pron|conj|num|int)\.?$/i.test(parts[0])) pos = parts.shift();
    const meaning = parts.join(' ').trim();
    if (!meaning) { invalid++; continue; }
    rows.push({ w: match[1], ph, pos, m: meaning });
  }
  return { rows, invalid };
}

/* ---------------- 流程状态 ---------------- */
const F = {
  capture: { mode: 'blank', hasPhoto: false, hasDraft: false, loading: false },
  guide: { mode: 'blank', stage: 'loading', round: 1, used: 0, sawSolution: false, self: null, lastRight: false },
  review: { i: 0, answered: false, correct: 0, showAns: false, feedback: null, input: '' },
  dict: { mode: 'spell', order: [], orderMode: 'list', i: 0, answered: false, correct: 0, replays: 0, lastPlayback: '', input: '', choice: null },
  parent: { kind: 'weekly', unlocked: false, pin: '' },
  mistakeFilter: '全部',
  vocab: { state: 'imported', msg: '', msgType: 'success', input: '', pending: [] },
};

/* ============================================================
   渲染：外壳
   ============================================================ */
function renderTopbar() {
  const p = PAGES[S.page];
  const actions = {
    guide: `<button class="pill" data-go="home">退出</button>`,
    review: `<button class="pill" data-go="home">退出</button>`,
    dictation: `<button class="pill" data-go="vocab">退出</button>`,
    parent: S.page === 'parent' && F.parent.unlocked
      ? `<div class="seg" id="parent-period" role="radiogroup" aria-label="选择报告周期">
           <button class="seg__opt btn--sm" role="radio" tabindex="${F.parent.kind === 'weekly' ? 0 : -1}" data-parent="weekly" aria-checked="${F.parent.kind === 'weekly'}">周报（7 天）</button>
           <button class="seg__opt btn--sm" role="radio" tabindex="${F.parent.kind === 'monthly' ? 0 : -1}" data-parent="monthly" aria-checked="${F.parent.kind === 'monthly'}">月报（30 天）</button>
         </div>`
      : '',
  }[S.page] || '';

  $('#topbar').innerHTML = `
    ${p.back ? `<button class="btn btn--ghost btn--sm" data-back>${ico('back', 18)}返回</button>` : ''}
    <div>
      <h1 class="topbar__title" id="topbar-title" tabindex="-1">${p.title}</h1>
      ${p.sub ? `<div class="topbar__sub">${p.sub}</div>` : ''}
    </div>
    <div class="topbar__actions">${actions}</div>`;
}

function renderRail() {
  const map = { capture: 'capture', guide: 'capture', mistakes: 'mistakes', review: 'review', vocab: 'vocab', dictation: 'vocab', settings: 'settings' };
  const cur = map[S.page] || (S.page === 'home' ? 'home' : null);
  $$('.rail__item').forEach(b => b.setAttribute('aria-current', b.dataset.nav === cur ? 'page' : 'false'));
}

function renderConsole() {
  $('#c-pages').innerHTML = PAGE_ORDER.map(id =>
    `<button data-page="${id}" aria-pressed="${S.page === id}">${PAGE_LABEL[id]}</button>`).join('');
  const list = STATES[S.page] || [];
  $('#c-states').innerHTML = list.map(([id, label]) =>
    `<button data-state="${id}" aria-pressed="${S.state === id}">${label}</button>`).join('');
  $('#c-mode').innerHTML = [['light', '浅色'], ['dark', '夜间']].map(([id, l]) =>
    `<button data-mode="${id}" aria-pressed="${S.mode === id}">${l}</button>`).join('');
  $('#c-orient').innerHTML = [['landscape', '横屏 1024×768'], ['portrait', '竖屏 768×1024']].map(([id, l]) =>
    `<button data-orient="${id}" aria-pressed="${S.orient === id}">${l}</button>`).join('');
  $('#c-accent').value = S.accent;
}

function applyChrome() {
  const d = $('#device');
  d.dataset.accent = S.accent;
  d.dataset.mode = S.mode;
  d.dataset.orient = S.orient;
  fit();
}

function fit() {
  const d = $('#device');
  const w = S.orient === 'landscape' ? 1024 : 768;
  const h = S.orient === 'landscape' ? 768 : 1024;
  const availW = window.innerWidth - 24;
  const availH = window.innerHeight - $('#console').offsetHeight - 36;
  const s = Math.min(1, availW / w, availH / h);
  d.style.transform = `scale(${s})`;
  d.style.marginBottom = `${(s - 1) * h}px`;
}

/* ============================================================
   渲染：首页
   ============================================================ */
function renderHome() {
  const empty = S.state === 'empty';
  const stats = empty ? D.statsEmpty : D.stats;
  $('#home-date').textContent = formatLocalDate();
  $('#home-sub').textContent = empty
    ? `${S.grade} · 还没有学习记录，先拍一道题试试`
    : `${S.grade} · 上次练了 3 个单词 · 本周还没有复习`;
  $('#home-stats').innerHTML = stats.map(([k, original]) => {
    const v = k === '学段' ? S.grade : (!empty && k === '单词' ? String(D.words.length) : original);
    return `<div class="stat"><div class="stat__k">${k}</div><div class="stat__v">${v}</div></div>`;
  }).join('');
  $('#home-entries').innerHTML = D.entries.map(e => `
    <button class="entry card--tonal tone-${e.tone}" data-go="${e.go}">
      <span class="entry__ico">${ico(e.ico)}</span>
      <span class="entry__name">${e.name}</span>
      <span class="entry__meta tone-muted">${empty && e.go !== 'review' ? '0' : e.meta}</span>
    </button>`).join('');

  const stTone = { '未测': 'chip--neutral', '待攻克': 'chip--urgent', '连续独立做对 2 次': 'chip--accent', '已掌握': 'chip--success' };
  $('#home-recent').innerHTML = empty ? '' : `
    <div class="card" style="margin-top:var(--s-4)">
      <div class="card__title">最近拍过的题</div>
      ${D.mistakes.slice(0, 3).map(m => `
        <div class="step">
          <span class="step__n">·</span>
          <span style="flex:1">${m.stem}</span>
          <span class="chip ${stTone[m.st]}">${m.st}</span>
        </div>`).join('')}
      <button class="btn btn--ghost btn--sm" style="margin-top:var(--s-3)" data-go="mistakes">去错题集</button>
    </div>`;
}

/* ============================================================
   渲染：设置
   ============================================================ */
function renderSettings() {
  const grades = ['七上', '七下', '八上', '八下', '九上', '九下'];
  $('#set-grade').innerHTML = grades.map(g =>
    `<button class="seg__opt" role="radio" tabindex="${S.grade === g ? 0 : -1}" data-grade="${g}" aria-checked="${S.grade === g}">${g}</button>`).join('');

  const modes = [['light', '浅色'], ['dark', '夜间'], ['system', '跟随系统']];
  $('#set-mode').innerHTML = modes.map(([id, l]) =>
    `<button class="seg__opt" role="radio" tabindex="${S.themeChoice === id ? 0 : -1}" data-thememode="${id}" aria-checked="${S.themeChoice === id}">${l}</button>`).join('');

  const accents = [['blue', '蓝'], ['teal', '青'], ['indigo', '靛'], ['violet', '紫'],
                   ['amber', '琥珀'], ['slate', '灰'], ['plum', '紫褐']];
  $('#set-accent').innerHTML = accents.map(([id, l]) =>
    `<button class="pill" data-accentpick="${id}" aria-pressed="${S.accent === id}">${l}</button>`).join('');

  const saved = S.state === 'saved' || S.keySaved;
  $('#key-msg').innerHTML = saved
    ? `<div class="banner banner--success"><span class="banner__bar"></span><span>已保存（Key 末 4 位：${S.keyTail || '7f3a'}）</span></div>`
    : '';
  $('#about-key').textContent = saved ? `已配置 Key：是（末 4 位 ${S.keyTail || '7f3a'}）` : '已配置 Key：否';
  $('#key-input').type = $('#key-show').checked ? 'text' : 'password';
  $('#key-label').textContent = $('#key-show').checked ? 'API Key' : 'API Key（隐藏）';
}

/* ============================================================
   渲染：拍题
   ============================================================ */
function renderCapture() {
  const c = F.capture;
  const attempted = c.mode === 'attempted';
  const title = attempted ? '我做过了，帮我看看' : '拍一道还没做的题';
  const lead = attempted
    ? '拍下题干和你写在题上的过程；如果过程写在草稿纸上，再补拍一张草稿。草稿有多题时请只框出本题后再拍。'
    : '拍下题干（不要拍自己的过程）。AI 会先给一条最小提示，你再一步步做。';
  const slot = (label, has, key, h = 132) => `
    <div class="card" style="padding:var(--s-4);display:flex;flex-direction:column">
      <div class="card__title">${label}</div>
      ${has
        ? `<div class="row__thumb" style="width:100%;height:${h}px;border-radius:var(--r-md);display:grid;place-items:center;color:var(--ink-faint)">${ico('image', 32)}</div>
           <div class="hstack" style="margin-top:var(--s-3)">
             <button class="btn btn--ghost btn--sm" data-shot="${key}">重拍</button>
             <span class="cap">已保存在本机</span>
           </div>`
        : `<div style="border:2px dashed var(--border-strong);border-radius:var(--r-md);height:${h}px;display:grid;place-items:center;color:var(--ink-faint)">${ico('camera', 36)}</div>
           <div class="hstack" style="margin-top:var(--s-3)">
             <button class="btn btn--ghost btn--sm" data-shot="${key}">${ico('camera', 18)}拍照</button>
             <button class="btn btn--ghost btn--sm" data-shot="${key}">${ico('image', 18)}从相册选</button>
           </div>`}
    </div>`;

  const steps = ['题目照片', '草稿（可选）', '开始分析'];

  $('#p-capture').innerHTML = `
    <div class="card card--tonal tone-accent" style="padding:var(--s-4)">
      <div class="small">${lead}</div>
      <div class="hstack hstack--wrap" style="margin-top:var(--s-3)">
        ${steps.map((s, i) => `<span class="chip ${i === 0 && !c.hasPhoto ? 'chip--accent' : 'chip--neutral'}">${i + 1} ${s}</span>`).join('<span class="cap">→</span>')}
      </div>
    </div>

    ${attempted
      ? `<div class="grid grid--2" style="margin-top:var(--s-4)">
           ${slot('题目照片', c.hasPhoto, 'photo')}
           ${slot('草稿纸照片（可选）', c.hasDraft, 'draft')}
         </div>`
      : `<div style="margin-top:var(--s-4)">${slot('题目照片', c.hasPhoto, 'photo', 220)}</div>
         <p class="cap" style="margin-top:var(--s-3)">「我做过了，帮我看看」模式才需要补拍草稿；空题模式不用拍草稿。</p>`}

    <div class="push stack" style="padding-top:var(--s-4)">
      <button class="btn btn--primary btn--block" data-analyze ${c.hasPhoto && !c.loading ? '' : 'disabled'}>
        ${c.loading ? '正在上传…' : '开始分析（照片将发送至 DeepSeek 识别）'}
      </button>
      <p class="cap center">提示：首次使用请确认已在「设置」里填写 DeepSeek API Key。</p>
    </div>`;
}

/* ============================================================
   渲染：解题引导（核心流程）
   ============================================================ */
function renderGuide() {
  const g = F.guide;
  const q = D.question;
  const attempted = g.mode === 'attempted';

  if (g.stage === 'loading') {
    $('#p-guide').innerHTML = `
      <div class="card center" style="padding:var(--s-8) var(--s-4)">
        <div class="spinner" style="margin:0 auto var(--s-4)"></div>
        <div class="small">AI 正在识别题目并给出第一步…</div>
      </div>`;
    return;
  }
  if (g.stage === 'error') {
    $('#p-guide').innerHTML = `
      <div class="card">
        <div class="banner banner--urgent"><span class="banner__bar"></span>
          <span>这次没连上，照片还留在本机。稍后点「重试」再试一次，这次不算你答错。</span></div>
        <div class="hstack" style="margin-top:var(--s-4)">
          <button class="btn btn--primary" data-retry>重试</button>
          <button class="btn btn--ghost" data-go="capture">返回</button>
        </div>
      </div>`;
    return;
  }
  if (g.stage === 'done') {
    $('#p-guide').innerHTML = `
      <div class="card card--tonal tone-sage" style="padding:var(--s-6)">
        <div class="hstack">${ico('check', 24)}<div style="font-size:var(--t-lead);font-weight:600">已完成</div></div>
        <p style="margin-top:var(--s-3)">${g.lastRight
          ? '已记录：这次做对了。该知识点的复习时间已排好。'
          : '已记录：这次没做对，已放进错题集，会按间隔安排复习。'}</p>
        <div style="margin-top:var(--s-5)"><button class="btn btn--primary" data-go="home">返回首页</button></div>
      </div>`;
    return;
  }

  const questionCard = `
    <div class="card">
      <div class="card__title">题目</div>
      <div style="font-size:var(--t-body);line-height:1.7">${q.stem}</div>
      <div class="row__thumb" style="width:100%;height:96px;margin:var(--s-3) 0;border-radius:var(--r-md);display:grid;place-items:center;color:var(--ink-faint)">${ico('image', 28)}</div>
      <div class="cap">知识点：${q.node}</div>
      <div class="cap" style="margin-top:4px">难度 ${stars(q.d)}</div>
    </div>`;

  /* ---- 已做模式：诊断 ---- */
  if (attempted && (g.stage === 'hint' || g.stage === 'selfeval')) {
    const verdict = g.lastRight
      ? { tone: 'success', t: '思路与结果：正确' }
      : { tone: 'urgent', t: '思路部分对，但不完整' };
    $('#p-guide').innerHTML = `
      <div class="split">
        <div class="split__side">${questionCard}</div>
        <div class="split__main stack">
          <div class="hintcard tone-${verdict.tone === 'success' ? 'sage' : 'sand'}">
            <div style="font-size:var(--t-lead);font-weight:600">${verdict.t}</div>
            <div class="banner banner--urgent" style="margin-top:var(--s-3)">
              <span class="banner__bar"></span><span>卡点：括号前是负号，−(x + 1) 拆成了 −x + 1</span>
            </div>
            <p style="margin-top:var(--s-3);font-size:var(--t-body)">整道题的思路是对的，最后一步的常数项算错了。和你上次「去括号忘变号」是同一个问题。</p>
            <div class="cap tone-muted" style="margin-top:var(--s-3)">可能错因：审题漏条件</div>
          </div>
          ${g.stage === 'selfeval' ? selfEvalBlock() : `
            <div class="push hstack">
              <button class="btn btn--primary" data-selfeval>我知道问题在哪了</button>
              <button class="btn btn--ghost" data-go="capture">返回</button>
            </div>`}
        </div>
      </div>`;
    return;
  }

  /* ---- 空题模式：提示轮 / 解析 ---- */
  const h = D.hints[Math.min(g.round - 1, D.hints.length - 1)];
  let body = '';

  if (g.stage === 'solution') {
    body = `
      <div class="card">
        <div class="card__title">分步解析（仅本学段方法）</div>
        ${D.steps.map(([n, t], i) => `
          <div class="step"><span class="step__n">${i + 1}</span>
            <span><b>${n}</b>　<span class="mono">${t}</span></span></div>`).join('')}
        <p class="cap" style="margin-top:var(--s-3)">看过解析后做对，只记较弱的证据，且不计入毕业连续次数。</p>
      </div>
      <div class="push hstack"><button class="btn btn--primary" data-selfeval>我看完解析了</button></div>`;
  } else if (g.stage === 'selfeval') {
    body = selfEvalBlock();
  } else {
    body = `
      <div class="hintcard tone-accent" style="flex:1;display:flex;flex-direction:column">
        <div class="hintcard__head">
          <span class="chip chip--accent">第 ${g.round} 轮 · 最小提示</span>
          <span class="dots">${[1, 2, 3, 4].map(i => `<span class="dot ${i <= g.used ? 'dot--on' : ''}"></span>`).join('')}</span>
        </div>
        <div style="margin:auto 0">
          <div class="hintcard__text">${h.text}</div>
          ${h.stuck ? `<div class="banner banner--urgent" style="margin-top:var(--s-4)"><span class="banner__bar"></span><span>卡点：${h.stuck}</span></div>` : ''}
          ${g.lastRight ? `<div class="chip chip--success" style="margin-top:var(--s-3)">${ico('check', 14)} 这一步对了</div>` : ''}
          ${g.split ? `<div class="banner banner--success" role="status" style="margin-top:var(--s-4)"><span class="banner__bar"></span><span>拆成小步：先把 2 分配到第一个括号、把括号前的减号分配到第二个括号。先写出这一行，暂时不用继续求解。</span></div>` : ''}
        </div>
      </div>
      <div class="push stack">
        <button class="btn btn--primary btn--block" data-next>我做完了（或做到这一步），拍给你看</button>
        <div class="grid grid--3">
          <button class="btn btn--ghost btn--sm" data-album>从相册选作答照片</button>
          <button class="btn btn--ghost btn--sm" data-split>没头绪，请拆成小步</button>
          <button class="btn btn--quiet btn--sm" data-solution>直接看解析</button>
        </div>
        <div class="cap center">已用 ${g.used} / 4 轮提示</div>
      </div>`;
  }

  $('#p-guide').innerHTML = `
    <div class="split">
      <div class="split__side">${questionCard}</div>
      <div class="split__main stack">${body}</div>
    </div>`;
}

function selfEvalBlock() {
  const opts = [['懂了', '我能独立做出来'], ['半懂', '还要看提示'], ['不会', '这题进入回炉']];
  return `
    <div class="card" style="flex:1;display:flex;flex-direction:column;justify-content:center">
      <div class="card__title" id="guide-selfeval-label">这道题你觉得自己掌握了吗？</div>
      <div class="grid grid--3" role="radiogroup" aria-labelledby="guide-selfeval-label">
        ${opts.map(([t, s]) => `
          <button class="entry ${F.guide.self === t ? 'tone-accent' : ''}"
                  style="background:${F.guide.self === t ? 'var(--accent-soft)' : 'var(--surface-dim)'};color:${F.guide.self === t ? 'var(--accent-ink)' : 'var(--ink-secondary)'};min-height:88px;text-align:center"
                  role="radio" aria-checked="${F.guide.self === t}" tabindex="${F.guide.self === t || (!F.guide.self && t === opts[0][0]) ? 0 : -1}" data-self="${t}">
            <span class="entry__name" style="display:block">${t}</span>
            <span class="entry__meta" style="display:block">${s}</span>
          </button>`).join('')}
      </div>
      <p class="cap" style="margin-top:var(--s-3)">这只是你和 AI 的对照，不会显示成分数。</p>
      <button class="btn btn--primary btn--block" style="margin-top:var(--s-4)" data-finish ${F.guide.self ? '' : 'disabled'}>记录并完成</button>
    </div>`;
}

/* ============================================================
   渲染：错题集
   ============================================================ */
function renderMistakes() {
  const empty = S.state === 'empty';
  const filters = ['全部', '数学', '英语', '待攻克', '已掌握'];
  const stTone = { '未测': 'chip--neutral', '待攻克': 'chip--urgent', '连续独立做对 2 次': 'chip--accent', '已掌握': 'chip--success' };

  const list = empty ? [] : D.mistakes.filter(m =>
    F.mistakeFilter === '全部' ? true
      : F.mistakeFilter === '待攻克' ? m.st === '待攻克'
      : F.mistakeFilter === '已掌握' ? m.st === '已掌握'
      : m.subj === F.mistakeFilter);

  $('#p-mistakes').innerHTML = `
    <div class="card card--tonal tone-accent" style="padding:var(--s-4)">
      <div class="small">拍过的题都会入库（含做对的）。这里显示的是孩子的过程状态，不是分数。</div>
    </div>
    <div class="hstack hstack--wrap" style="margin:var(--s-4) 0">
      ${filters.map(f => `<button class="pill" data-mfilter="${f}" aria-pressed="${F.mistakeFilter === f}">${f}</button>`).join('')}
    </div>
    ${list.length === 0
      ? `<div class="card empty">
           <div class="empty__art">${ico('book', 64)}</div>
           <div class="empty__text">${empty ? '还没有题目。去首页拍一道吧。' : '这个筛选下没有题目。'}</div>
         </div>`
      : list.map(m => `
        <div class="row">
          <div class="row__thumb" style="display:grid;place-items:center;color:var(--ink-faint)">${ico('image', 22)}</div>
          <div class="row__body">
            <div class="row__title">${m.stem}</div>
            <div class="row__meta">
              <span>${m.subj}</span><span>·</span><span>难度 ${stars(m.d)}</span><span>·</span><span>${m.node}</span>
              <span class="chip ${stTone[m.st]}">${m.st}</span>
              ${m.gap ? '<span class="chip chip--neutral">含初始缺口</span>' : ''}
            </div>
          </div>
          <button class="btn btn--ghost btn--sm" data-mopen="${m.id}">查看</button>
        </div>`).join('')}`;
}

function openMistake(id, invoker = document.activeElement) {
  const m = D.mistakes.find(x => x.id === +id);
  if (!m) return;
  const scrim = $('#scrim');
  returnFocusEl = invoker instanceof HTMLElement ? invoker : null;
  $('.app').inert = true;
  scrim.hidden = false;
  scrim.innerHTML = `
    <div class="drawer" role="dialog" aria-modal="true" aria-labelledby="mistake-dialog-title" tabindex="-1">
      <div class="hstack">
        <h2 class="drawer__title" id="mistake-dialog-title" tabindex="-1">题目详情</h2>
        <span class="spacer"></span>
        <button class="btn btn--ghost btn--sm" data-closescrim>${ico('close', 18)}收起</button>
      </div>
      <div class="row__thumb" style="width:100%;height:180px;border-radius:var(--r-md);display:grid;place-items:center;color:var(--ink-faint)">${ico('image', 40)}</div>
      <div>
        <h3 class="card__title">题干</h3>
        <div>${m.stem}</div>
      </div>
      ${m.ans ? `<div><h3 class="card__title">参考答案</h3><div class="mono" style="font-size:var(--t-body)">${m.ans}</div></div>` : ''}
      <div>
        <h3 class="card__title">过程状态</h3>
        <div class="hstack hstack--wrap">
          <span class="chip chip--accent">${m.st}</span>
          ${m.gap ? '<span class="chip chip--neutral">含初始缺口</span>' : ''}
        </div>
        <p class="cap" style="margin-top:var(--s-2)">这里不显示掌握度分数；分数与证据流水在家长模式里。</p>
      </div>
      <div class="cap">来源：${m.src} · 时间：${m.ts}</div>
      <div class="cap">照片已保存在本机：${m.img}</div>
    </div>`;
  $('.drawer__title', scrim).focus({ preventScroll: true });
}

function closeMistake(restoreFocus = true) {
  const scrim = $('#scrim');
  if (!scrim || scrim.hidden) return;
  pendingGrade = null;
  scrim.hidden = true;
  scrim.replaceChildren();
  const app = $('.app');
  if (app) app.inert = false;
  const target = returnFocusEl;
  returnFocusEl = null;
  if (restoreFocus && target && target.isConnected) target.focus({ preventScroll: true });
}

function openGradeConfirm(grade, invoker = document.activeElement) {
  const scrim = $('#scrim');
  pendingGrade = grade;
  returnFocusEl = invoker instanceof HTMLElement ? invoker : null;
  $('.app').inert = true;
  scrim.hidden = false;
  scrim.innerHTML = `
    <div class="confirm-dialog" role="alertdialog" aria-modal="true" aria-labelledby="grade-confirm-title" aria-describedby="grade-confirm-description" tabindex="-1">
      <h2 class="confirm-dialog__title" id="grade-confirm-title" tabindex="-1">确认更改学段？</h2>
      <p class="card__hint" id="grade-confirm-description">更改为「${escapeHtml(grade)}」后，AI 可用的解题方法范围会变化。</p>
      <div class="hstack hstack--wrap" style="justify-content:flex-end">
        <button class="btn btn--ghost" data-grade-cancel>取消</button>
        <button class="btn btn--primary" data-grade-confirm>确认更改</button>
      </div>
    </div>`;
  $('.confirm-dialog__title', scrim).focus({ preventScroll: true });
}
/* ============================================================
   渲染：本周复习
   ============================================================ */
function renderReview() {
  const r = F.review;
  if (S.state === 'empty') {
    $('#p-review').innerHTML = `
      <div class="card empty">
        <div class="empty__art">${ico('clock', 64)}</div>
        <div class="empty__text">本周没有要复习的内容。到期项与新学的内容会在周末组成一场周场。</div>
        <button class="btn btn--ghost" style="margin-top:var(--s-4)" data-go="home">返回</button>
      </div>`;
    return;
  }
  if (S.state === 'done' || r.i >= D.reviewItems.length) {
    const n = D.reviewItems.length;
    $('#p-review').innerHTML = `
      <div class="card card--tonal tone-sage" style="padding:var(--s-6)">
        <div style="font-size:var(--t-lead);font-weight:600">这场复习完成了</div>
        <p style="margin-top:var(--s-3)">共 ${n} 题 · 独立做对 ${r.correct} 题 · 其余已回炉并缩短间隔</p>
        <p class="cap tone-muted" style="margin-top:var(--s-2)">（不显示分数；详细数据在家长模式的周报里）</p>
        <button class="btn btn--primary" style="margin-top:var(--s-5)" data-go="home">返回首页</button>
      </div>`;
    return;
  }

  const it = D.reviewItems[r.i];
  const n = D.reviewItems.length;
  const kindChip = it.kind === 'variant'
    ? '<span class="chip chip--accent">变式题</span>'
    : '<span class="chip chip--urgent">原题回炉</span>';

  let action = '';
  if (r.answered) {
    action = `
      <div class="banner banner--${r.feedback.ok ? 'success' : 'urgent'}">
        <span class="banner__bar"></span>
        <span>${r.feedback.ok ? '✓ 这一题记下了：独立做对（复习）' : '✗ 这题进入回炉，复习间隔会缩短'}</span>
      </div>
      <button class="btn btn--primary btn--block" data-rnext>${r.i + 1 >= n ? '完成这场复习' : '下一题'}</button>`;
  } else if (it.kind === 'variant') {
    action = `
      <div class="card">
        <div class="card__title">在下面填出答案（只填数值）</div>
        <label class="field"><span class="field__label">答案</span>
          <input class="input" id="r-input" value="${r.input}" placeholder="例如 12"></label>
        <button class="btn btn--primary btn--block" style="margin-top:var(--s-4)" data-rsubmit>提交</button>
      </div>`;
  } else {
    action = `
      <div class="card">
        <div class="card__title">闭卷重做后自评（复习时只给 1 轮提示；这里用自评记证据）</div>
        <div class="hstack" style="margin-top:var(--s-3)">
          <button class="btn btn--primary" data-rself="1">我独立做对了</button>
          <button class="btn btn--ghost" data-rself="0">我做错了 / 用了解析</button>
        </div>
        <button class="btn btn--quiet btn--sm" style="margin-top:var(--s-3)" data-rans>
          ${r.showAns ? '隐藏参考答案' : '做完后查看参考答案'}
        </button>
        ${r.showAns ? `<div class="mono" style="margin-top:var(--s-3);font-size:var(--t-body)">参考答案：${it.ans}</div>` : ''}
      </div>`;
  }

  $('#p-review').innerHTML = `
    <div class="hstack" style="margin-bottom:var(--s-3)">
      <div class="small">第 ${r.i + 1} / ${n} 题 · 闭卷 · 尽量不看笔记</div>
      ${kindChip}
    </div>
    <div class="progress" style="margin-bottom:var(--s-4)">
      <div class="progress__fill" style="width:${((r.i + (r.answered ? 1 : 0)) / n) * 100}%"></div>
    </div>
    <div class="card" style="flex:1;display:flex;flex-direction:column;justify-content:center">
      <div style="font-size:22px;line-height:1.75">${it.stem}</div>
      <div class="cap" style="margin-top:var(--s-3)">难度 ${stars(it.d)}</div>
    </div>
    <div class="push stack" style="padding-top:var(--s-4)">${action}</div>
    <p class="cap" style="margin-top:var(--s-3)">说明：复习包优先出到期知识点的原题或变式题；做错的题会更快再见到你。</p>`;
}

/* ============================================================
   渲染：英语听写
   ============================================================ */
function renderVocab() {
  const v = F.vocab;
  const st = S.state;
  const empty = st === 'empty';
  const confirming = st === 'confirm';

  $('#p-vocab').innerHTML = `
    <div class="grid grid--2">
      <div class="card" style="display:flex;flex-direction:column">
        <div class="card__title">拍照导入单词表（人教版式词表）</div>
        <p class="card__hint">拍下课本后的单词表，AI 识别成词库（需联网）。识别后先确认再导入；重复的词会并入已有词条，不重置历史。</p>
        <div class="hstack" style="margin-top:auto;padding-top:var(--s-4)">
          <button class="btn btn--ghost btn--sm" data-vshot>${ico('camera', 18)}拍照识别</button>
          <button class="btn btn--ghost btn--sm" data-vshot>${ico('image', 18)}从相册选</button>
        </div>
      </div>
      <div class="card">
        <div class="card__title">手动粘贴导入（断网 / 无 Key 也能用）</div>
        <textarea class="textarea" id="v-input" placeholder="每行一个词：word 中文释义（可带音标/词性）">${escapeHtml(v.input)}</textarea>
        <button class="btn btn--ghost btn--block" style="margin-top:var(--s-3)" data-vparse>解析并导入</button>
      </div>
    </div>

    ${v.msg ? `<div class="banner banner--${v.msgType === 'error' ? 'urgent' : 'success'}" role="status" aria-live="polite" aria-atomic="true" style="margin-top:var(--s-4)"><span class="banner__bar"></span><span>${escapeHtml(v.msg)}</span></div>` : ''}

    ${confirming ? `
      <div class="card" style="margin-top:var(--s-4)">
        <div class="card__title">识别结果（请核对；误识别的词可稍后手动改正，或取消重拍）</div>
        <div class="cap" style="margin-bottom:var(--s-2)">共 ${v.pending.length} 个词</div>
        ${v.pending.map(word => `<div class="step"><span class="step__n">·</span><span><b>${escapeHtml(word.w)}</b>　${escapeHtml([word.ph, word.pos, word.m].filter(Boolean).join(' '))}</span></div>`).join('')}
        <div class="hstack" style="margin-top:var(--s-4)">
          <button class="btn btn--primary" data-vconfirm>确认导入</button>
          <button class="btn btn--ghost" data-vcancel>取消</button>
        </div>
      </div>` : ''}

    <div class="card" style="margin-top:var(--s-4)">
      <div class="card__title">词库（${empty ? 0 : D.words.length} 词，${empty ? 0 : 1} 个批次）</div>
      <p class="card__hint">当前可练 ${empty ? 0 : D.words.length} 个词。按词计，不按「单元」：每次导入是一批。</p>
      ${empty
        ? `<div class="empty" style="padding:var(--s-6) var(--s-4)">
             <div class="empty__art">${ico('head', 56)}</div>
             <div class="empty__text">词库为空，先导入单词表或粘贴几个词。</div>
           </div>`
        : `<div style="margin-top:var(--s-3)">
             ${D.words.map(w => `
               <div class="step">
                 <span class="step__n">·</span>
                 <span style="flex:1"><b>${escapeHtml(w.w)}</b>　<span class="cap">${escapeHtml([w.ph, w.pos, w.m].filter(Boolean).join(' '))}</span></span>
                 <span class="dots" title="认义 / 听辨 / 拼写">
                   ${w.dim.map(d => `<span class="dot ${d === 'on' ? 'dot--on' : ''}"></span>`).join('')}
                 </span>
               </div>`).join('')}
           </div>
           <p class="cap" style="margin-top:var(--s-3)">右侧三个圆点依次是认义 / 听辨 / 拼写：实心 = 已掌握档，空心 = 还没练到。</p>`}
    </div>

    <div class="sticky">
      <div class="card">
        <div class="card__title">开始听写</div>
        <div class="seg" role="radiogroup" aria-label="听写模式">
          ${[['spell', '拼写'], ['meaning', '认义'], ['listen', '听辨']].map(([id, l]) =>
            `<button class="seg__opt" role="radio" tabindex="${F.dict.mode === id && !empty ? 0 : -1}" data-vmode="${id}" aria-checked="${F.dict.mode === id}" ${empty ? 'disabled' : ''}>${l}</button>`).join('')}
        </div>
        <div class="hstack" style="margin-top:var(--s-4)">
          <button class="btn btn--primary" data-vstart="list" ${empty ? 'disabled' : ''}>按顺序练</button>
          <button class="btn btn--ghost" data-vstart="random" ${empty ? 'disabled' : ''}>随机练</button>
        </div>
        ${empty ? '<p class="cap" style="margin-top:var(--s-3)">词库为空，先导入单词表或粘贴几个词。</p>' : ''}
      </div>
    </div>`;
}

/* ============================================================
   渲染：听写中（沉浸页）
   ============================================================ */
function renderDictation() {
  const d = F.dict;
  const n = dictationOrder().length;

  if (S.state === 'done' || d.i >= n) {
    $('#p-dictation').innerHTML = `
      <div class="card card--tonal tone-sage" style="padding:var(--s-6);max-width:560px;margin:var(--s-8) auto 0">
        <div style="font-size:var(--t-lead);font-weight:600">本次听写完成</div>
        <p style="margin-top:var(--s-3)">共 ${n} 个词 · 答对 ${d.correct} 个 · 答错的词已进入回炉流程</p>
        <div class="hstack" style="margin-top:var(--s-5)">
          <button class="btn btn--primary" data-go="vocab">返回词库</button>
          <button class="btn btn--ghost" data-go="home">回首页</button>
        </div>
      </div>`;
    return;
  }

  const w = currentDictationWord();
  const modeName = { spell: '拼写', meaning: '认义', listen: '听辨' }[d.mode];
  const head = `<div class="hstack" style="margin-bottom:var(--s-4)">
      <span class="small">第 ${d.i + 1} / ${n} 题 · ${d.orderMode === 'random' ? '随机顺序' : '按词库顺序'} · 模式：${modeName}</span>
      <span class="spacer"></span>
      <span class="chip chip--neutral">${ico('mic', 14)} 正在听指令</span>
    </div>`;

  let stage = '';
  if (d.mode === 'spell') {
    stage = d.answered ? feedback(w) : `
      <div class="center" style="padding:var(--s-6) 0">
        <button class="speaker" data-replay aria-label="重听发音">${ico('speaker', 64)}</button>
        <div style="margin-top:var(--s-5);font-size:var(--t-lead);font-weight:600">听发音，写出这个单词</div>
        <div class="cap" style="margin-top:var(--s-2)">没听清可以说「再来一遍 / 慢一点」${d.lastPlayback ? ` · ${d.lastPlayback === 'slow' ? '慢速重听' : '已重听'}（原型演示）` : ''}</div>
      </div>
      <div style="max-width:420px;margin:0 auto">
        <label class="field"><span class="field__label">写出单词</span>
          <input class="input" id="d-input" value="${d.input}" autocomplete="off"></label>
        <button class="btn btn--primary btn--block" style="margin-top:var(--s-4)" data-dsubmit>提交（或说「可以了 / 下一个」）</button>
      </div>`;
  } else if (d.mode === 'meaning') {
    const opts = dictationOptions(w, 'm');
    stage = d.answered ? feedback(w) : `
      <div class="center" style="padding:var(--s-6) 0">
        <div style="font-size:34px;font-weight:600;color:var(--accent-ink)">${w.w}</div>
        <div class="cap" style="margin-top:var(--s-2)">它的意思是？</div>
      </div>
      <div class="grid grid--2" style="max-width:560px;margin:0 auto">
        ${opts.map(o => `<button class="choice" data-dchoice="${o}">${o}</button>`).join('')}
      </div>`;
  } else {
    const opts = dictationOptions(w, 'w');
    stage = d.answered ? feedback(w) : `
      <div class="center" style="padding:var(--s-6) 0">
        <button class="speaker" data-replay aria-label="重听发音">${ico('speaker', 64)}</button>
        <div style="margin-top:var(--s-5);font-size:var(--t-lead);font-weight:600">听发音，选出你听到的单词</div>
      </div>
      <div class="grid grid--2" style="max-width:560px;margin:0 auto">
        ${opts.map(o => `<button class="choice" data-dchoice="${o}">${o}</button>`).join('')}
      </div>`;
  }

  $('#p-dictation').innerHTML = `
    ${head}
    ${stage}
    ${d.answered ? '' : `
      <div class="grid grid--3" style="max-width:560px;margin:var(--s-5) auto 0">
        <button class="btn btn--ghost btn--sm" data-replay ${d.mode === 'meaning' ? 'disabled' : ''}>再来一遍</button>
        <button class="btn btn--ghost btn--sm" data-slow ${d.mode === 'meaning' ? 'disabled' : ''}>慢一点</button>
        <button class="btn btn--ghost btn--sm" data-dskip>跳过</button>
      </div>`}
    <p class="cap center" style="margin-top:var(--s-5)">语音指令：说「下一个 / 可以了」「再来一遍」「慢一点」「跳过」。语音不可用时（部分机型无识别服务）请用上面的按钮；按钮始终可用。</p>`;
}

function feedback(w) {
  const d = F.dict;
  const ok = d.choice === w.w || d.choice === w.m || (d.input || '').trim().toLowerCase() === w.w;
  const rightText = { spell: `正确拼写：${w.w}`, meaning: `正确意思：${w.m}`, listen: `正确单词：${w.w}` }[d.mode];
  return `
    <div class="banner banner--${ok ? 'success' : 'urgent'}" style="max-width:560px;margin:0 auto">
      <span class="banner__bar"></span>
      <span>${ok
        ? `✓ 正确！${d.replays ? `（用了 ${d.replays} 次重听，只记较弱证据）` : ''}`
        : `✗ 不对。${rightText} —— 先看正确写法并跟读，再记住它，下次还会遇到。`}</span>
    </div>
    <div style="max-width:560px;margin:var(--s-4) auto 0">
      <button class="btn btn--primary btn--block" data-dnext>下一个（或说「下一个」）</button>
    </div>`;
}

/* ============================================================
   渲染：家长模式
   ============================================================ */
function renderParent() {
  const p = F.parent;
  if (!p.unlocked) {
    const setting = S.state === 'pinset';
    $('#p-parent').innerHTML = `
      <div class="card" style="max-width:520px;margin:var(--s-6) auto 0;padding:var(--s-6)">
        <div class="hstack">${ico('lock', 24)}
          <div style="font-size:var(--t-lead);font-weight:600">家长验证</div></div>
        <p class="card__hint" style="margin-top:var(--s-3)">孩子看不到这个页面里的分数。请${setting ? '设置' : '输入'}家长 PIN。</p>
        ${setting
          ? `<div class="stack" style="margin-top:var(--s-4)">
               <div class="cap">首次使用：设置 4~6 位数字 PIN</div>
               <label class="field"><span class="field__label">设置 PIN</span><input class="input" type="password" inputmode="numeric" pattern="[0-9]*" maxlength="6" autocomplete="off"></label>
               <label class="field"><span class="field__label">再输一次</span><input class="input" type="password" inputmode="numeric" pattern="[0-9]*" maxlength="6" autocomplete="off"></label>
             </div>`
          : `<div class="stack" style="margin-top:var(--s-4)">
               <label class="field"><span class="field__label">输入家长 PIN</span><input class="input" type="password" inputmode="numeric" pattern="[0-9]*" maxlength="6" autocomplete="off"></label>
             </div>`}
        <div id="pin-msg" role="alert" aria-atomic="true" style="margin-top:var(--s-3)"></div>
        <button class="btn btn--primary btn--block" style="margin-top:var(--s-4)" data-pinok>${setting ? '保存并进入' : '进入家长模式'}</button>
        <p class="cap" style="margin-top:var(--s-3)">忘记 PIN 只能清数据重来（无云端找回）。</p>
      </div>`;
    return;
  }

  const P = D.parent;
  const band = {
    薄弱: { bar: 'var(--tone-urgent-bar)', chip: 'chip--urgent' },
    中等: { bar: 'var(--tonal-slate-bar)', chip: 'chip--neutral' },
    熟练: { bar: 'var(--tone-success-bar)', chip: 'chip--success' },
  };
  const period = p.kind === 'weekly' ? '本周概览' : '本月概览';

  $('#p-parent').innerHTML = `
    <div class="card card--tonal tone-accent">
      <div class="card__title">${period}</div>
      <div class="small">${P.overview}</div>
    </div>

    <div class="card">
      <div class="card__title">掌握度（0～100，仅供家长；档位：&lt;40 薄弱 / 40–69 中等 / ≥70 熟练）</div>
      <div class="stack stack--tight">
        ${P.mastery.map(m => `
          <div class="bar">
            <span class="bar__label"><span class="chip chip--neutral">${m.s}</span> ${m.name}</span>
            <span class="bar__track"><span class="bar__fill" style="width:${m.m}%;background:${band[m.band].bar}"></span></span>
            <span class="bar__val">${m.m} ${m.arrow}</span>
            <span class="chip ${band[m.band].chip}">${m.band}</span>
            ${m.gap ? '<span class="chip chip--neutral">含初始缺口</span>' : ''}
          </div>`).join('')}
      </div>
    </div>

    <div class="grid grid--2">
      <div class="card">
        <div class="card__title">薄弱点 Top（按掌握度从低到高）</div>
        ${P.weak.map(([n, v, c]) => `<div class="step"><span class="step__n">·</span><span style="flex:1">${n}</span><span class="cap">${v} 分（${c} 条证据）</span></div>`).join('')}
      </div>
      <div class="card">
        <div class="card__title">卡点分布（AI 打标的主错因）</div>
        <div class="stack stack--tight">
          ${P.causes.map(([n, c]) => `
            <div class="bar">
              <span class="bar__label">${n}</span>
              <span class="bar__track"><span class="bar__fill" style="width:${(c / 4) * 100}%;background:var(--tone-urgent-bar)"></span></span>
              <span class="bar__val">${c} 条</span>
            </div>`).join('')}
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card__title">自评校准与隐性缺口</div>
      <div class="grid grid--2">
        <div>
          <div class="bar" style="margin-bottom:8px">
            <span class="bar__label">自评均值</span>
            <span class="bar__track"><span class="bar__fill" style="width:${P.calib.self * 100}%;background:var(--accent)"></span></span>
            <span class="bar__val">${P.calib.self}</span>
          </div>
          <div class="bar">
            <span class="bar__label">AI 判定均值</span>
            <span class="bar__track"><span class="bar__fill" style="width:${P.calib.ai * 100}%;background:var(--tonal-slate-bar)"></span></span>
            <span class="bar__val">${P.calib.ai}</span>
          </div>
          <div class="banner banner--urgent" style="margin-top:var(--s-3)">
            <span class="banner__bar"></span><span>偏乐观：${P.calib.note}</span>
          </div>
        </div>
        <div>
          <div class="cap" style="margin-bottom:6px">隐性缺口（主观觉得难，客观难度不高）：</div>
          ${P.gaps.map(([n, s, o]) => `
            <div class="step"><span class="step__n">·</span>
              <span style="flex:1">${n}</span>
              <span class="chip chip--urgent">主观 ${s}★ / 客观 ${o}★</span></div>`).join('')}
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card__title">证据流水（每分怎么算的，按时间倒序）</div>
      <p class="cap" style="margin-bottom:var(--s-3)">格式：时间 · 知识点 · AI判定 / 自评 / 提示档 / 难度 / α / M 前→后</p>
      <table class="table">
        <thead><tr><th>时间</th><th>知识点</th><th>类型</th><th class="num">AI</th><th class="num">自评</th><th>提示档</th><th class="num">难度</th><th class="num">α</th><th class="num">M 前→后</th></tr></thead>
        <tbody>
          <tr><td class="mono">12-26 21:10</td><td>配方法解一元二次方程</td><td>作答</td><td class="num">错</td><td class="num">0.5</td><td>HINTED</td><td class="num">3.0★</td><td class="num">0.23</td><td class="num">0.14→0.19</td></tr>
          <tr><td class="mono">12-26 21:02</td><td>去括号—括号前是负号</td><td>复习</td><td class="num">对</td><td class="num">1.0</td><td>INDEP</td><td class="num">2.0★</td><td class="num">0.27</td><td class="num">0.52→0.65</td></tr>
          <tr><td class="mono">12-25 20:40</td><td>配方法解一元二次方程</td><td>初始缺题</td><td class="num" colspan="6">不写数值证据，封顶 0.5</td></tr>
        </tbody>
      </table>
      <button class="btn btn--ghost btn--sm" style="margin-top:var(--s-3)" data-evmore>展开全部</button>
    </div>

    <div class="card">
      <div class="card__title">公式说明（当前生效口径 V1.1）</div>
      ${[
        '基础分 B = 0.7×AI 判定 + 0.3×孩子自评（懂了 1 / 半懂 0.5 / 不会 0）。',
        '证据分 E = min(1, B × 提示代价 × 难度系数)；提示代价：独立 1.0、靠提示 0.7、看过完整解析 0.4；难度系数：1★0.85 / 2★0.92 / 3★1.0 / 4★1.08 / 5★1.15。',
        '普通更新 M ← M + α(E−M)，α = 0.35÷(1+0.5×已有证据数)，最低 0.1。',
        '复习失败：M ← M×0.65（单次最多降 35%），不叠加其他扣分。',
        '初始建档错题：只立「初始缺口」，不写数值证据，该知识点 M 封顶 0.5；2 条真实作答或 28 天后解除。',
        '毕业：连续 3 次、首末间隔 ≥14 天、闭卷无提示独立做对；靠提示或看过解析不计入。',
        '分数 0～1 对应 0～100；不是考试分，是掌握度。',
      ].map((t, i) => `<details style="border-top:1px solid var(--border-subtle);padding:8px 0"><summary class="small" style="cursor:pointer">${i + 1}. ${t.slice(0, 22)}…</summary><p class="small" style="margin-top:6px">${t}</p></details>`).join('')}
    </div>

    <div class="card">
      <div class="card__title">AI 文字点评（需联网）</div>
      <button class="btn btn--ghost btn--sm" data-aicomment>生成点评（本次 ${p.kind === 'weekly' ? '周报' : '月报'} 数据）</button>
      <div id="ai-out" role="status" aria-live="polite" aria-atomic="true" style="margin-top:var(--s-3)"></div>
    </div>`;
}

/* ============================================================
   主渲染
   ============================================================ */
function render() {
  const focusToken = captureFocusToken();
  if (S.page === 'capture') {
    PAGES.capture.title = F.capture.mode === 'attempted' ? '我做过了，帮我看看' : '拍一道还没做的题';
  }
  renderTopbar();
  renderRail();
  renderConsole();
  applyChrome();
  const activePage = $(`#p-${S.page}`);
  $$('.page').forEach(p => {
    const active = p === activePage;
    p.hidden = !active;
    if (active) p.setAttribute('aria-labelledby', 'topbar-title');
    else p.removeAttribute('aria-labelledby');
  });

  const r = {
    home: renderHome, settings: renderSettings, capture: renderCapture,
    guide: renderGuide, mistakes: renderMistakes, review: renderReview,
    vocab: renderVocab, dictation: renderDictation, parent: renderParent,
  }[S.page];
  if (r) r();
  $$('.card__title').forEach(title => { title.setAttribute('role', 'heading'); title.setAttribute('aria-level', '2'); });
  $$('[role="radiogroup"]').forEach(group => {
    const radios = $$('[role="radio"]', group);
    const checked = radios.find(radio => radio.getAttribute('aria-checked') === 'true' && !radio.disabled)
      || radios.find(radio => !radio.disabled);
    radios.forEach(radio => { radio.tabIndex = radio === checked ? 0 : -1; });
  });
  syncHash();
  if (focusPageTitleAfterRender) {
    focusPageTitleAfterRender = false;
    $('#topbar-title')?.focus({ preventScroll: true });
  } else {
    restoreFocusToken(focusToken);
  }
}

/* ============================================================
   路由与状态切换
   ============================================================ */
function go(page, opts = {}) {
  S.page = page;
  S.state = opts.state || (STATES[page] ? STATES[page][0][0] : 'default');
  if (page === 'capture' && opts.mode) { F.capture.mode = opts.mode; F.capture.hasPhoto = false; F.capture.loading = false; }
  if (page === 'guide') {
    F.guide = { mode: opts.mode || F.capture.mode, stage: 'loading', round: 1, used: 0, sawSolution: false, self: null, lastRight: false };
    if (!opts.hold) {
      S.state = 'loading';
      setTimeout(() => { if (S.page === 'guide' && F.guide.stage === 'loading') { F.guide.stage = 'hint'; S.state = 'hint'; render(); } }, 1100);
    }
  }
  if (page === 'review') { F.review = { i: 0, answered: false, correct: 0, showAns: false, feedback: null, input: '' }; }
  if (page === 'dictation') {
    const orderMode = opts.orderMode === 'random' ? 'random' : 'list';
    F.dict = { mode: opts.mode || F.dict.mode, orderMode, order: createDictationOrder(orderMode), i: 0, answered: false, correct: 0, replays: 0, lastPlayback: '', input: '', choice: null };
  }
  if (page === 'parent' && !opts.keepPin) F.parent.unlocked = false;
  if (page === 'parent' && !opts.state) S.state = F.parent.pin ? 'pin' : 'pinset';
  closeMistake(false);
  focusPageTitleAfterRender = !opts.hold;
  render();
}

function setState(id) {
  S.state = id;
  if (S.page === 'guide') {
    const g = F.guide;
    if (id === 'hint') { g.stage = 'hint'; g.round = Math.min(2, Math.max(1, g.round)); g.used = g.round - 1; }
    if (id === 'solution') { g.stage = 'solution'; g.sawSolution = true; }
    if (id === 'selfeval') { g.stage = 'selfeval'; }
    if (id === 'loading') g.stage = 'loading';
    if (id === 'error') g.stage = 'error';
    if (id === 'saving') g.stage = 'selfeval';
    if (id === 'done') { g.stage = 'done'; }
  }
  if (S.page === 'capture') {
    F.capture.hasPhoto = id !== 'empty';
    F.capture.loading = id === 'loading';
  }
  if (S.page === 'parent') {
    if (id === 'weekly' || id === 'monthly') {
      if (F.parent.unlocked) {
        F.parent.kind = id;
      } else {
        S.state = F.parent.pin ? 'pin' : 'pinset';
      }
    }
  }
  if (S.page === 'dictation' && ['spell', 'meaning', 'listen'].includes(id)) {
    F.dict.mode = id; F.dict.i = 0; F.dict.answered = false; F.dict.input = ''; F.dict.choice = null;
  }
  render();
}

/* ============================================================
   事件
   ============================================================ */
document.addEventListener('keydown', e => {
  const dialog = $('#scrim [role="dialog"], #scrim [role="alertdialog"]');
  if (dialog) {
    if (e.key === 'Escape') { e.preventDefault(); closeMistake(); return; }
    if (e.key === 'Tab') {
      const focusable = $$('a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])', dialog)
        .filter(el => !el.hidden && el.offsetParent !== null);
      if (!focusable.length) { e.preventDefault(); dialog.focus(); return; }
      const first = focusable[0], last = focusable[focusable.length - 1];
      const activeIsFocusable = focusable.includes(document.activeElement);
      if (e.shiftKey && (document.activeElement === first || !activeIsFocusable)) { e.preventDefault(); last.focus(); }
      else if (!e.shiftKey && (document.activeElement === last || !activeIsFocusable)) { e.preventDefault(); first.focus(); }
      return;
    }
  }
  const radio = e.target.closest?.('[role="radio"]');
  const group = radio?.closest('[role="radiogroup"]');
  if (!radio || !group) return;
  const radios = $$('[role="radio"]', group).filter(item => !item.disabled);
  if (!radios.length) return;
  const keys = ['ArrowRight', 'ArrowDown', 'ArrowLeft', 'ArrowUp', 'Home', 'End'];
  if (!keys.includes(e.key)) return;
  e.preventDefault();
  const index = Math.max(0, radios.indexOf(radio));
  let next = index;
  if (e.key === 'Home') next = 0;
  else if (e.key === 'End') next = radios.length - 1;
  else if (e.key === 'ArrowRight' || e.key === 'ArrowDown') next = (index + 1) % radios.length;
  else next = (index - 1 + radios.length) % radios.length;
  radios[next].click();
});

document.addEventListener('click', e => {
  const t = e.target.closest('button, [data-go], [data-nav]');
  if (!t) return;

  /* 控制台 */
  if (t.dataset.page) return go(t.dataset.page);
  if (t.dataset.state) return setState(t.dataset.state);
  if (t.dataset.mode && t.closest('#c-mode')) { S.mode = t.dataset.mode; return render(); }
  if (t.dataset.orient) { S.orient = t.dataset.orient; return render(); }

  /* 导航 */
  if (t.dataset.nav) return go(t.dataset.nav);
  if (t.dataset.go) return go(t.dataset.go, { mode: t.dataset.mode });
  if (t.hasAttribute('data-back')) return go(S.page === 'guide' ? 'capture' : 'home');

  /* 首页 */
  /* 设置 */
  if (t.dataset.grade) {
    if (t.dataset.grade !== S.grade && S.grade) return openGradeConfirm(t.dataset.grade, t);
    S.grade = t.dataset.grade;
    return render();
  }
  if (t.hasAttribute('data-grade-confirm')) {
    const nextGrade = pendingGrade;
    pendingGrade = null;
    if (!nextGrade) return closeMistake();
    S.grade = nextGrade;
    closeMistake();
    render();
    announce(`当前学段已更改为${nextGrade}。`);
    return;
  }
  if (t.hasAttribute('data-grade-cancel')) {
    pendingGrade = null;
    closeMistake();
    announce('已取消学段更改。');
    return;
  }
  if (t.dataset.thememode) {
    S.themeChoice = t.dataset.thememode;
    if (S.themeChoice !== 'system') S.mode = S.themeChoice;
    return render();
  }
  if (t.dataset.accentpick) { S.accent = t.dataset.accentpick; return render(); }
  if (t.id === 'key-save') {
    const v = $('#key-input').value.trim();
    S.keySaved = true; S.keyTail = (v || 'sk-7f3a').slice(-4); S.state = 'saved';
    return render();
  }
  if (t.id === 'key-clear') { S.keySaved = false; S.keyTail = ''; S.state = 'default'; $('#key-input').value = ''; render(); announce('本机 API Key 已清除。'); return; }

  /* 拍题 */
  if (t.dataset.shot) {
    if (t.dataset.shot === 'photo') F.capture.hasPhoto = true; else F.capture.hasDraft = true;
    S.state = 'photo'; render(); announce(t.dataset.shot === 'photo' ? '题目照片已添加。' : '草稿照片已添加。'); return;
  }
  if (t.hasAttribute('data-analyze')) { F.capture.loading = true; S.state = 'loading'; render(); announce('开始分析题目照片。'); return setTimeout(() => go('guide', { mode: F.capture.mode }), 700); }

  /* 解题引导 */
  if (t.hasAttribute('data-next')) {
    const g = F.guide;
    g.used = Math.min(4, g.used + 1);
    g.lastRight = g.round >= 2;
    g.split = false;
    if (g.used >= 4) { g.stage = 'selfeval'; S.state = 'selfeval'; }
    else { g.round += 1; g.stage = 'hint'; S.state = 'hint'; }
    render();
    announce(g.used >= 4 ? '提示轮结束，请完成自评。' : `第 ${g.round} 轮提示已显示。`);
    return;
  }
  if (t.hasAttribute('data-split')) {
    const g = F.guide; g.lastRight = false; g.split = true;
    g.used = Math.min(4, g.used + 1);
    if (g.used >= 4) { g.stage = 'selfeval'; S.state = 'selfeval'; }
    else { g.round = Math.min(4, g.round + 1); }
    render(); announce(g.used >= 4 ? '已拆成小步，提示轮结束，请完成自评。' : '已把当前思路拆成小步，请先完成第一步。'); return;
  }
  if (t.hasAttribute('data-album')) { const g = F.guide; g.used = Math.min(4, g.used + 1); g.round = Math.min(4, g.round + 1); render(); announce('已添加作答照片，继续下一轮提示。'); return; }
  if (t.hasAttribute('data-solution')) { const g = F.guide; g.sawSolution = true; g.stage = 'solution'; S.state = 'solution'; render(); announce('分步解析已显示。'); return; }
  if (t.hasAttribute('data-selfeval')) { const g = F.guide; g.stage = 'selfeval'; S.state = 'selfeval'; render(); announce('请选一个自评结果。'); return; }
  if (t.dataset.self) { F.guide.self = t.dataset.self; render(); announce(`自评已选择：${t.dataset.self}。`); return; }
  if (t.hasAttribute('data-finish')) {
    const g = F.guide;
    g.lastRight = g.self === '懂了';
    g.stage = 'done'; S.state = 'done'; render(); announce('学习记录已保存。'); return;
  }
  if (t.hasAttribute('data-retry')) { return go('guide', { mode: F.guide.mode }); }

  /* 错题集 */
  if (t.dataset.mfilter) { F.mistakeFilter = t.dataset.mfilter; return render(); }
  if (t.dataset.mopen) return openMistake(t.dataset.mopen, t);
  if (t.hasAttribute('data-closescrim')) return closeMistake();

  /* 复习 */
  if (t.dataset.rself) {
    const ok = t.dataset.rself === '1';
    F.review.answered = true; F.review.feedback = { ok }; if (ok) F.review.correct++;
    render(); announce(ok ? '已记录为独立做对。' : '已记录为做错或看过解析，题目进入回炉。'); return;
  }
  if (t.hasAttribute('data-rans')) { F.review.showAns = !F.review.showAns; render(); announce(F.review.showAns ? '参考答案已显示。' : '参考答案已隐藏。'); return; }
  if (t.hasAttribute('data-rsubmit')) {
    const v = ($('#r-input')?.value || '').trim();
    const it = D.reviewItems[F.review.i];
    const ok = v === it.ans;
    F.review.answered = true; F.review.feedback = { ok }; if (ok) F.review.correct++;
    render(); announce(ok ? '答案正确，已记录。' : '答案不正确，题目进入回炉。'); return;
  }
  if (t.hasAttribute('data-rnext')) {
    F.review.i++; F.review.answered = false; F.review.showAns = false; F.review.feedback = null; F.review.input = '';
    if (F.review.i >= D.reviewItems.length) S.state = 'done';
    render(); announce(F.review.i >= D.reviewItems.length ? '本周复习完成。' : `第 ${F.review.i + 1} 题已显示。`); return;
  }

  /* 听写入口 */
  if (t.dataset.vmode) { F.dict.mode = t.dataset.vmode; return render(); }
  if (t.dataset.vstart) { return go('dictation', { mode: F.dict.mode, orderMode: t.dataset.vstart }); }
  if (t.hasAttribute('data-vshot')) {
    F.vocab.pending = [
      { w: 'apple', ph: '/ˈæpl/', pos: 'n.', m: '苹果' },
      { w: 'banana', ph: '/bəˈnɑːnə/', pos: 'n.', m: '香蕉' },
      { w: 'orange', ph: '/ˈɒrɪndʒ/', pos: 'n.', m: '橙子' },
      { w: 'grape', ph: '/ɡreɪp/', pos: 'n.', m: '葡萄' },
    ];
    F.vocab.msg = ''; S.state = 'confirm'; return render();
  }
  if (t.hasAttribute('data-vconfirm')) {
    const result = importWordRows(F.vocab.pending);
    F.vocab.pending = []; F.vocab.msgType = 'success';
    F.vocab.msg = `导入完成：新增 ${result.added} 个词，重复跳过 ${result.skipped} 个（已有记录保留）`;
    S.state = 'imported'; render(); announce(F.vocab.msg); return;
  }
  if (t.hasAttribute('data-vcancel')) { S.state = 'imported'; F.vocab.pending = []; F.vocab.msg = ''; return render(); }
  if (t.hasAttribute('data-vparse')) {
    const v = ($('#v-input')?.value || '').trim();
    F.vocab.input = v;
    const parsed = parseWordRows(v);
    if (!parsed.rows.length) {
      F.vocab.msgType = 'error';
      F.vocab.msg = parsed.invalid ? `没有可导入的词条：${parsed.invalid} 行格式无法识别。格式示例：word /音标/ n. 中文释义` : '请先粘贴内容';
    } else {
      const result = importWordRows(parsed.rows);
      F.vocab.msgType = 'success';
      F.vocab.msg = `导入完成：新增 ${result.added} 个词，重复跳过 ${result.skipped} 个${parsed.invalid ? `，未识别 ${parsed.invalid} 行` : ''}（已有记录保留）`;
    }
    S.state = 'imported';
    render(); announce(F.vocab.msg); return;
  }

  /* 听写中 */
  if (t.hasAttribute('data-replay')) {
    F.dict.replays++; F.dict.lastPlayback = 'normal'; render(); announce('已重听发音。浏览器原型只演示操作，不生成语音。'); return;
  }
  if (t.hasAttribute('data-slow')) {
    F.dict.replays++; F.dict.lastPlayback = 'slow'; render(); announce('已请求慢速重听。浏览器原型只演示操作，不生成语音。'); return;
  }
  if (t.hasAttribute('data-dsubmit')) {
    F.dict.input = $('#d-input')?.value || ''; F.dict.answered = true;
    const w = currentDictationWord(), ok = F.dict.input.trim().toLowerCase() === w.w;
    render(); announce(ok ? `正确，${w.w}。` : `不正确，正确单词是 ${w.w}，${w.m}。`); return;
  }
  if (t.dataset.dchoice) {
    const w = currentDictationWord(); F.dict.choice = t.dataset.dchoice; F.dict.answered = true;
    const ok = F.dict.choice === w.w || F.dict.choice === w.m;
    render(); announce(ok ? '选择正确。' : `选择不正确，正确答案是 ${w.w}，${w.m}。`); return;
  }
  if (t.hasAttribute('data-dskip')) { F.dict.i++; F.dict.answered = false; F.dict.input = ''; F.dict.choice = null; F.dict.lastPlayback = ''; if (F.dict.i >= dictationOrder().length) S.state = 'done'; render(); announce(F.dict.i >= dictationOrder().length ? '本次听写完成。' : '已跳过，进入下一题。'); return; }
  if (t.hasAttribute('data-dnext')) {
    const w = currentDictationWord();
    const ok = F.dict.choice === w.w || F.dict.choice === w.m || (F.dict.input || '').trim().toLowerCase() === w.w;
    if (ok) F.dict.correct++;
    F.dict.i++; F.dict.answered = false; F.dict.input = ''; F.dict.choice = null; F.dict.replays = 0; F.dict.lastPlayback = '';
    if (F.dict.i >= dictationOrder().length) S.state = 'done';
    render(); announce(F.dict.i >= dictationOrder().length ? '本次听写完成。' : '进入下一题。'); return;
  }

  /* 家长模式 */
  if (t.dataset.parent) { F.parent.kind = t.dataset.parent; S.state = t.dataset.parent; render(); announce(`已切换到${t.dataset.parent === 'weekly' ? '周报' : '月报'}。`); return; }
  if (t.hasAttribute('data-pinok')) {
    const inputs = $$('#p-parent input');
    const a = inputs[0]?.value || '', b = inputs[1]?.value || '';
    const setting = S.state === 'pinset';
    const bad = setting ? (!/^\d{4,6}$/.test(a) || a !== b) : a !== F.parent.pin;
    if (bad) {
      const message = setting ? '请输入 4~6 位数字，且两次输入一致' : 'PIN 不正确';
      $('#pin-msg').innerHTML = `<div class="banner banner--urgent"><span class="banner__bar"></span><span>${message}</span></div>`;
      announce(message);
      return;
    }
    if (setting) F.parent.pin = a;
    F.parent.unlocked = true; S.state = 'weekly'; render(); announce('家长模式已解锁。'); return;
  }
  if (t.hasAttribute('data-aicomment')) { $('#ai-out').innerHTML = `<p class="small">${D.parent.ai}</p>`; return; }
  if (t.hasAttribute('data-evmore')) { t.textContent = '已展开全部 3 条'; t.disabled = true; announce('证据流水已全部展开。'); return; }
});

document.addEventListener('input', e => {
  if (e.target.id === 'r-input') F.review.input = e.target.value;
  if (e.target.id === 'd-input') F.dict.input = e.target.value;
  if (e.target.id === 'v-input') F.vocab.input = e.target.value;
});

document.addEventListener('change', e => {
  if (e.target.id === 'key-show') return render();
  if (e.target.id === 'c-accent') { S.accent = e.target.value; return render(); }
});

$('#scrim').addEventListener('click', e => { if (e.target.id === 'scrim') closeMistake(); });
window.addEventListener('resize', fit);

/* ---------------- 深链：#page=guide&state=hint&accent=plum&mode=dark&orient=portrait ---------------- */
function syncHash() {
  const q = new URLSearchParams({ page: S.page, state: S.state, accent: S.accent, mode: S.mode, orient: S.orient });
  try { history.replaceState(null, '', '#' + q.toString()); } catch (e) { /* file:// 下可能不可用，忽略 */ }
}
function readHash() {
  const q = new URLSearchParams(location.hash.replace(/^#/, ''));
  const page = q.get('page'), state = q.get('state');
  if (page && PAGES[page]) S.page = page;
  if (q.get('accent')) S.accent = q.get('accent');
  if (q.get('mode')) S.mode = q.get('mode');
  if (q.get('orient')) S.orient = q.get('orient');
  if (state && (STATES[S.page] || []).some(([id]) => id === state)) S.state = state;
  if (S.page === 'parent') S.state = 'pinset';
  return { page: S.page, state: S.state };
}

/* 初始化 */
if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) S.mode = 'dark';
const boot = readHash();
go(boot.page, { hold: true });
if (boot.state) setState(boot.state);
