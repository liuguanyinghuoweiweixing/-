/* Android adapter for the same HTML prototype. Browser mode keeps the mock data;
   APK mode calls the Kotlin bridge and keeps the page state/visuals unchanged. */
(function () {
  'use strict';
  const isNative = !!window.TutorNative;
  if (!isNative) return;

  let seq = 0;
  const pending = new Map();
  const state = { problemPath: '', draftPath: '', answerPath: '', questionId: 0, nodeId: '', nodeName: '', weekKey: '', reviewIds: [], vocabIds: [] };

  function call(action, payload = {}) {
    return new Promise((resolve, reject) => {
      const id = `n${++seq}`;
      pending.set(id, { resolve, reject });
      window.TutorNative.call(id, action, JSON.stringify(payload));
    });
  }
  window.NativeAdapter = {
    receive(id, result) {
      const p = pending.get(id); if (!p) return;
      pending.delete(id);
      if (result && result.ok) p.resolve(result.data); else p.reject(new Error(result?.error || '操作失败'));
    },
    call,
  };

  const after = fn => Promise.resolve().then(fn).catch(err => announce(err.message || '操作失败'));
  const announce = msg => window.announce && window.announce(msg);
  const rerender = () => window.render && window.render();

  function setStats(data) {
    S.grade = data.grade || S.grade;
    D.stats = [['学段', S.grade], ['知识点', String(data.nodes || 0)], ['错题', String(data.questions || 0)], ['待复习', String(data.due || 0)], ['单词', String(data.words || 0)]];
    D.statsEmpty = [['学段', S.grade], ['知识点', String(data.nodes || 0)], ['错题', '0'], ['待复习', '0'], ['单词', '0']];
  }
  async function refreshHome() { setStats(await call('home.snapshot')); rerender(); }
  async function refreshSettings() {
    const d = await call('settings.get');
    S.grade = d.grade || S.grade; S.accent = d.accent || S.accent; S.themeChoice = d.mode || 'system';
    S.mode = S.themeChoice === 'system' ? S.mode : S.themeChoice;
    S.keySaved = !!d.apiConfigured; S.keyTail = d.keyTail || '';
    rerender();
  }
  async function refreshVocab() {
    const rows = await call('vocab.list');
    state.vocabIds = rows.map(x => x.id);
    D.words = rows.map(x => ({ id: x.id, w: x.w, ph: x.ph, pos: x.pos, m: x.m, dim: ['off', 'off', 'off'] }));
    const entry = D.entries.find(x => x.go === 'vocab'); if (entry) entry.meta = `${D.words.length} 个词`;
    rerender();
  }
  async function refreshMistakes() {
    const rows = await call('questions.list');
    D.mistakes = rows.map(x => ({ id: x.id, stem: x.stem || '（拍照题）', subj: x.subject === 'math' ? '数学' : '英语', d: x.difficulty || 3, node: x.node || '', st: x.status || '未测', gap: !!x.gap, ans: x.answer || '', src: 'photo', ts: formatLocalDate(new Date(x.createdAt || Date.now())), img: (x.imagePath || '').split('/').pop() }));
    rerender();
  }
  async function refreshParent(days = 7) {
    const d = await call('parent.report', { days });
    D.parent.overview = `作答 ${d.quizCount || 0} 次 · 已测知识点 ${(d.rows || []).length} 个 · 本期新毕业 ${d.graduated || 0} 个`;
    D.parent.mastery = (d.rows || []).map(x => ({ s: x.subject === 'math' ? '数' : '英', name: x.name, m: Math.round((x.m || 0) * 100), band: (x.m || 0) < .4 ? '薄弱' : (x.m || 0) < .7 ? '中等' : '熟练', arrow: x.m > x.prev + .01 ? '↑' : x.m < x.prev - .01 ? '↓' : '→', gap: !!x.seedGap }));
    D.parent.weak = D.parent.mastery.slice().sort((a, b) => a.m - b.m).slice(0, 5).map(x => [x.name, x.m, 0]);
    D.parent.causes = (d.causes || []).map(x => [x.name, x.count]);
    D.parent.gaps = (d.gaps || []).map(x => [x.name, x.text]);
    D.parent.calib = { self: d.selfAvg || 0, ai: d.aiAvg || 0, verdict: '', note: '' };
    rerender();
  }

  function pickImage(kind, done) {
    const input = document.createElement('input');
    input.type = 'file'; input.accept = 'image/*'; input.setAttribute('capture', 'environment');
    input.onchange = () => {
      const file = input.files && input.files[0]; if (!file) return;
      const reader = new FileReader();
      reader.onload = () => after(async () => {
        const r = await call('file.saveData', { data: reader.result });
        if (kind === 'problem') state.problemPath = r.path;
        if (kind === 'draft') state.draftPath = r.path;
        if (kind === 'answer') state.answerPath = r.path;
        done(r.path);
      });
      reader.readAsDataURL(file);
    };
    input.click();
  }

  async function startAnalysis() {
    if (!state.problemPath) return announce('请先添加题目照片。');
    const p = await call('ai.parseProblem', { imagePath: state.problemPath });
    if (!p.stem || !p.nodeIds || !p.nodeIds.length) throw new Error('没有识别出可确认的题干或知识点，请重拍。');
    state.nodeId = p.nodeIds[0]; state.nodeName = p.nodeName || '';
    Object.assign(D.question, { stem: p.stem, node: state.nodeName, d: p.difficulty || 3 });
    const q = await call('study.createQuestion', { subject: p.subject, stem: p.stem, type: p.type, difficulty: p.difficulty, answer: p.answer, nodeIds: p.nodeIds, imagePath: state.problemPath, draftImagePath: state.draftPath });
    state.questionId = q.questionId;
    go('guide', { mode: F.capture.mode, hold: true });
    F.guide.stage = 'loading'; S.state = 'loading'; rerender();
    if (F.capture.mode === 'attempted') {
      const d = await call('ai.diagnose', { stem: p.stem, problemImage: state.problemPath, draftImage: state.draftPath });
      F.guide.lastRight = d.verdict === 'correct'; F.guide.stage = 'hint'; S.state = 'hint'; F.guide.cause = d.cause; F.guide.summary = d.summary; F.guide.where = d.where;
    } else {
      const r = await call('ai.guideStep', { stem: p.stem, nodeId: state.nodeId, nodeName: state.nodeName, round: 1, history: '' });
      F.guide.round = 1; F.guide.used = 0; F.guide.stage = 'hint'; S.state = 'hint'; D.hints[0] = { text: r.hint, stuck: r.stuck }; F.guide.lastRight = r.verdict === 'correct';
    }
    rerender();
  }

  async function guideHint(withPhoto) {
    let path = '';
    if (withPhoto) path = await new Promise(resolve => pickImage('answer', resolve));
    const r = await call('ai.guideStep', { stem: D.question.stem, nodeId: state.nodeId, nodeName: state.nodeName, round: (F.guide.round || 0) + 1, history: F.guide.history || '', childAnswerImage: path });
    F.guide.used = Math.min(4, (F.guide.used || 0) + 1); F.guide.round = Math.min(4, (F.guide.round || 0) + 1); F.guide.lastRight = r.verdict === 'correct';
    D.hints[Math.min(F.guide.round - 1, 3)] = { text: r.hint, stuck: r.stuck }; S.state = F.guide.used >= 4 ? 'selfeval' : 'hint'; F.guide.stage = F.guide.used >= 4 ? 'selfeval' : 'hint'; rerender();
  }

  async function finishGuide() {
    const self = F.guide.self === '懂了' ? 1 : F.guide.self === '半懂' ? .5 : 0;
    await call('study.save', { questionId: state.questionId, nodeId: state.nodeId, mode: F.guide.mode, hintRounds: F.guide.used || 0, usedSolution: !!F.guide.sawSolution, selfReport: self, aiVerdict: !!F.guide.lastRight, difficulty: D.question.d, hintTier: F.guide.sawSolution ? 'solution' : (F.guide.mode === 'blank' ? 'hinted' : 'indep'), cause: F.guide.cause || '' });
    F.guide.stage = 'done'; S.state = 'done'; await refreshHome(); await refreshMistakes(); rerender();
  }

  async function loadReview() {
    const d = await call('review.start'); state.reviewIds = d.ids || []; state.weekKey = d.weekKey || '';
    D.reviewItems = (d.items || []).map(x => ({ kind: x.kind, stem: x.stem, d: x.difficulty || 3, ans: x.answer || '', id: x.id, nodeId: x.nodeId }));
    F.review = { i: 0, answered: false, correct: 0, showAns: false, feedback: null, input: '' }; S.state = D.reviewItems.length ? 'run' : 'empty'; rerender();
  }
  async function reviewAnswer(correct) { const item = D.reviewItems[F.review.i]; await call('review.answer', { questionId: item.id, correct, weekKey: state.weekKey }); F.review.answered = true; F.review.feedback = { ok: correct }; if (correct) F.review.correct++; rerender(); }

  async function pinSubmit() {
    const inputs = $$('#p-parent input'); const a = inputs[0]?.value || ''; const setting = !F.parent.unlocked && S.state === 'pinset';
    await call(setting ? 'parent.setPin' : 'parent.verify', { pin: a }); F.parent.unlocked = true; S.state = 'weekly'; await refreshParent(7); announce('家长模式已解锁。');
  }

  document.addEventListener('click', e => {
    const t = e.target.closest('button, [data-go], [data-nav]'); if (!t) return;
    const goTo = t.dataset.go || t.dataset.nav;
    if (goTo === 'review' || goTo === 'vocab') {
      e.preventDefault(); e.stopImmediatePropagation(); go(goTo); after(goTo === 'review' ? loadReview : refreshVocab); return;
    }
    if (t.id === 'key-save' || t.id === 'key-clear' || t.dataset.grade || t.dataset.thememode || t.dataset.accentpick) {
      e.preventDefault(); e.stopImmediatePropagation();
      after(async () => {
        if (t.dataset.grade) { S.grade = t.dataset.grade; await call('settings.set', { grade: S.grade }); }
        else if (t.dataset.thememode) { S.themeChoice = t.dataset.thememode; S.mode = S.themeChoice === 'system' ? S.mode : S.themeChoice; await call('settings.set', { mode: S.themeChoice }); }
        else if (t.dataset.accentpick) { S.accent = t.dataset.accentpick; await call('settings.set', { accent: S.accent }); }
        else if (t.id === 'key-save') { const v = $('#key-input').value.trim(); await call('settings.set', { apiKey: v }); S.keySaved = !!v; S.keyTail = v.slice(-4); S.state = 'saved'; }
        else { await call('settings.set', { apiKey: '' }); S.keySaved = false; S.keyTail = ''; S.state = 'default'; }
        rerender();
      }); return;
    }
    if (t.dataset.shot) { e.preventDefault(); e.stopImmediatePropagation(); pickImage(t.dataset.shot === 'draft' ? 'draft' : 'problem', () => { if (t.dataset.shot === 'draft') F.capture.hasDraft = true; else F.capture.hasPhoto = true; S.state = 'photo'; rerender(); }); return; }
    if (t.hasAttribute('data-analyze')) { e.preventDefault(); e.stopImmediatePropagation(); after(startAnalysis); return; }
    if (t.hasAttribute('data-next') || t.hasAttribute('data-album')) { e.preventDefault(); e.stopImmediatePropagation(); after(() => guideHint(true)); return; }
    if (t.hasAttribute('data-split')) { e.preventDefault(); e.stopImmediatePropagation(); after(() => guideHint(false)); return; }
    if (t.hasAttribute('data-solution')) { e.preventDefault(); e.stopImmediatePropagation(); after(async () => { const r = await call('ai.solution', { stem: D.question.stem, nodeName: state.nodeName }); D.steps = (r.steps || []).map((x, i) => [`第 ${i + 1} 步`, x]); F.guide.sawSolution = true; F.guide.stage = 'solution'; S.state = 'solution'; rerender(); }); return; }
    if (t.hasAttribute('data-finish')) { e.preventDefault(); e.stopImmediatePropagation(); after(finishGuide); return; }
    if (t.hasAttribute('data-rself')) { e.preventDefault(); e.stopImmediatePropagation(); after(() => reviewAnswer(t.dataset.rself === '1')); return; }
    if (t.hasAttribute('data-rsubmit')) { e.preventDefault(); e.stopImmediatePropagation(); after(() => reviewAnswer((($('#r-input')?.value || '').trim()) === D.reviewItems[F.review.i].ans)); return; }
    if (t.hasAttribute('data-rnext')) { e.preventDefault(); e.stopImmediatePropagation(); F.review.i++; F.review.answered = false; F.review.feedback = null; F.review.input = ''; if (F.review.i >= D.reviewItems.length) S.state = 'done'; rerender(); return; }
    if (t.hasAttribute('data-vshot')) { e.preventDefault(); e.stopImmediatePropagation(); pickImage('problem', async path => { const r = await call('ai.parseWordList', { imagePath: path }); F.vocab.pending = r; S.state = 'confirm'; rerender(); }); return; }
    if (t.hasAttribute('data-vconfirm')) { e.preventDefault(); e.stopImmediatePropagation(); after(async () => { const r = await call('vocab.import', { rows: F.vocab.pending, source: 'photo' }); F.vocab.msg = `导入完成：新增 ${r.added} 个词，重复跳过 ${r.skipped} 个`; S.state = 'imported'; await refreshVocab(); }); return; }
    if (t.hasAttribute('data-vparse')) { e.preventDefault(); e.stopImmediatePropagation(); after(async () => { const parsed = parseWordRows($('#v-input')?.value || ''); if (!parsed.rows.length) throw new Error('请先粘贴可识别的单词'); const r = await call('vocab.import', { rows: parsed.rows.map(x => ({ w: x.w, ph: x.ph, pos: x.pos, m: x.m })), source: 'manual' }); F.vocab.msg = `导入完成：新增 ${r.added} 个词，重复跳过 ${r.skipped} 个`; S.state = 'imported'; await refreshVocab(); }); return; }
    if (t.hasAttribute('data-replay') || t.hasAttribute('data-slow')) { e.preventDefault(); e.stopImmediatePropagation(); const w = currentDictationWord(); F.dict.replays = (F.dict.replays || 0) + 1; window.TutorNative.speak(w.w, t.hasAttribute('data-slow') ? .65 : 1); F.dict.lastPlayback = t.hasAttribute('data-slow') ? 'slow' : 'normal'; rerender(); return; }
    if (t.hasAttribute('data-dsubmit') || t.dataset.dchoice) { e.preventDefault(); e.stopImmediatePropagation(); after(async () => { const w = currentDictationWord(); const answer = t.dataset.dchoice || ($('#d-input')?.value || '').trim().toLowerCase(); const mode = dModeValue(); const correct = mode === 'spell' ? answer.toLowerCase() === w.w.toLowerCase() : (t.dataset.dchoice === w.m || t.dataset.dchoice === w.w); F.dict.input = $('#d-input')?.value || ''; F.dict.choice = t.dataset.dchoice || null; F.dict.answered = true; await call('vocab.answer', { wordId: w.id, dim: mode, correct, replays: F.dict.replays || 0 }); rerender(); }); return; }
    if (t.hasAttribute('data-dskip')) { e.preventDefault(); e.stopImmediatePropagation(); after(async () => { const w = currentDictationWord(); await call('vocab.answer', { wordId: w.id, dim: dModeValue(), correct: false, replays: F.dict.replays || 0 }); F.dict.i++; F.dict.answered = false; F.dict.input = ''; F.dict.choice = null; if (F.dict.i >= dictationOrder().length) S.state = 'done'; rerender(); }); return; }
    if (t.hasAttribute('data-pinok')) { e.preventDefault(); e.stopImmediatePropagation(); after(pinSubmit); return; }
    if (t.hasAttribute('data-aicomment')) { e.preventDefault(); e.stopImmediatePropagation(); after(async () => { const d = await call('parent.comment', { text: JSON.stringify(D.parent) }); $('#ai-out').innerHTML = `<p class="small">${escapeHtml(d.comment || '')}</p>`; }); return; }
  }, true);

  function dModeValue() { return F.dict.mode === 'meaning' ? 'meaning' : F.dict.mode === 'listen' ? 'listen' : 'spell'; }

  const originalGo = go;
  go = function (page, opts) {
    originalGo(page, opts);
    if (page === 'settings') after(refreshSettings);
    if (page === 'mistakes') after(refreshMistakes);
    if (page === 'vocab') after(refreshVocab);
    if (page === 'home') after(refreshHome);
    if (page === 'parent' && !F.parent.unlocked) after(async () => { const d = await call('settings.get'); S.state = d.parentPinSet ? 'pin' : 'pinset'; rerender(); });
  };

  setTimeout(() => after(refreshHome), 0);
})();
