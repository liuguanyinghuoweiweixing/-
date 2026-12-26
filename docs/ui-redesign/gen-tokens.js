/* 从 tokens.css 生成 DesignTokens.kt（Compose 常量）。
   用法：node gen-tokens.js
   改动 tokens.css 后重新运行，不要手改 DesignTokens.kt。 */
const fs = require('fs');
const path = require('path');

const css = fs.readFileSync(path.join(__dirname, 'tokens.css'), 'utf8');

function block(sel) {
  const i = css.indexOf(sel);
  if (i < 0) return {};
  const s = css.indexOf('{', i), e = css.indexOf('}', s);
  const out = {};
  css.slice(s + 1, e).replace(/--([a-z0-9-]+):\s*([^;]+);/g, (m, k, v) => { out[k] = v.trim(); });
  return out;
}

function toColor(v) {
  v = (v || '').trim();
  if (v[0] !== '#') return null;
  const h = v.slice(1);
  if (h.length === 6) return `Color(0xFF${h.toUpperCase()})`;
  if (h.length === 8) return `Color(0x${h.slice(6, 8).toUpperCase()}${h.slice(0, 6).toUpperCase()})`;
  return null;
}

const camel = s => s.split('-').map((p, i) => (i ? p[0].toUpperCase() + p.slice(1) : p)).join('');
const pick = (obj, prefix) => Object.keys(obj).filter(k => k.startsWith(prefix));

const root = block(':root');
const dark = block('[data-mode="dark"]');
const ACCENTS = ['blue', 'teal', 'indigo', 'violet', 'amber', 'slate', 'plum'];
const CHROME = ['accent', 'accent-hover', 'accent-ink', 'accent-soft', 'accent-soft-strong', 'on-accent',
  'surface-app', 'surface-card', 'surface-canvas', 'surface-dim', 'surface-active',
  'ink-primary', 'ink-secondary', 'ink-muted', 'ink-faint',
  'border-subtle', 'border-default', 'border-strong', 'border-card'];

let out = '';
out += '// 由 gen-tokens.js 从 tokens.css 自动生成，请勿手改。\n';
out += 'package com.family.tutor.ui.theme\n\n';
out += 'import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.unit.dp\nimport androidx.compose.ui.unit.sp\n\n';

out += '/* ========== 1. 语义色（全局固定，不随主题变） ========== */\nobject Tone {\n';
pick(root, 'tone-').forEach(k => { const c = toColor(root[k]); if (c) out += `    val ${camel(k.replace('tone-', ''))} = ${c}\n`; });
out += '}\n\nobject ToneDark {\n';
pick(dark, 'tone-').forEach(k => { const c = toColor(dark[k]); if (c) out += `    val ${camel(k.replace('tone-', ''))} = ${c}\n`; });
out += '}\n\n';

out += '/* ========== 2. 分类色调（入口卡 / 学科域，全局固定） ========== */\nobject Tonal {\n';
pick(root, 'tonal-').forEach(k => { const c = toColor(root[k]); if (c) out += `    val ${camel(k.replace('tonal-', ''))} = ${c}\n`; });
out += '}\n\nobject TonalDark {\n';
pick(dark, 'tonal-').forEach(k => { const c = toColor(dark[k]); if (c) out += `    val ${camel(k.replace('tonal-', ''))} = ${c}\n`; });
out += '}\n\n';

out += `/* ========== 3. 难度星专用色 ========== */\nval StarLight = ${toColor(root.star)}\nval StarDark = ${toColor(dark.star)}\n\n`;

out += '/* ========== 4. 主题铬色（7 套 × 浅色 / 夜间） ========== */\n';
out += 'data class Chrome(\n' + CHROME.map(k => `    val ${camel(k)}: Color`).join(',\n') + '\n)\n\n';
out += 'enum class AccentTheme(val label: String) {\n';
out += '    Blue("蓝"), Teal("青"), Indigo("靛"), Violet("紫"), Amber("琥珀"), Slate("灰"), Plum("紫褐")\n}\n\n';

function emit(name, selFn) {
  out += `val ${name} = mapOf(\n`;
  ACCENTS.forEach((a, i) => {
    const b = selFn(a);
    const missing = CHROME.filter(k => !toColor(b[k]));
    if (missing.length) throw new Error(`${name}/${a} 缺少 token: ${missing.join(', ')}`);
    out += `    AccentTheme.${a[0].toUpperCase() + a.slice(1)} to Chrome(\n`;
    out += CHROME.map(k => `        ${camel(k)} = ${toColor(b[k])}`).join(',\n') + '\n';
    out += `    )${i < ACCENTS.length - 1 ? ',' : ''}\n`;
  });
  out += ')\n\n';
}
emit('ChromeLight', a => block(`[data-accent="${a}"]`));
emit('ChromeDark', a => block(`[data-mode="dark"][data-accent="${a}"]`));

out += '/* ========== 5. 圆角 / 间距 / 字号 / 触控目标 ========== */\nobject Radius {\n';
['r-xs', 'r-sm', 'r-md', 'r-lg', 'r-xl'].forEach(k => { out += `    val ${camel(k.replace('r-', ''))} = ${root[k].replace('px', '')}.dp\n`; });
out += '    val Pill = 9999.dp\n}\n\n';
out += 'object Space {\n';
['s-1', 's-2', 's-3', 's-4', 's-5', 's-6', 's-8'].forEach(k => { out += `    val S${k.slice(2)} = ${root[k].replace('px', '')}.dp\n`; });
out += '}\n\n';
out += 'object TypeSize {\n';
['t-display', 't-title', 't-hint', 't-lead', 't-body', 't-btn', 't-label', 't-meta', 't-cap']
  .forEach(k => { out += `    val ${camel(k.replace('t-', ''))} = ${root[k].replace('px', '')}.sp\n`; });
out += '}\n\n';
out += `val TapTarget = ${root.tap.replace('px', '')}.dp\n`;
out += `val TapTargetMin = ${root['tap-min'].replace('px', '')}.dp\n`;

fs.writeFileSync(path.join(__dirname, 'DesignTokens.kt'), out);
console.log(`DesignTokens.kt 已生成：${out.split('\n').length} 行，${(out.match(/Color\(0x/g) || []).length} 个颜色常量`);
