// Marks the Spanish texts of the Kotlin code for translation: "Hace $n días" becomes tr("Hace {0} días", n).
// Only texts that assets/en.txt translates (English different from the Spanish). Run again: what is marked stays.
// Texts made once (enum entries, values of a file or an object) are not marked: they are listed, to be made getters.
// Usage: node tools/marcar.js [--write] <folder>...
const fs = require('fs'), path = require('path');
const write = process.argv.includes('--write');
const en = new Map();
for (const line of fs.readFileSync(path.join(__dirname, '../app/src/main/assets/en.txt'), 'utf8').split('\n')) {
  const t = line.indexOf('\t'); if (t > 0) en.set(line.slice(0, t), line.slice(t + 1).replace(/\r$/, ''));
}
const SKIP = new Set(['Live.kt', 'LabelScanner.kt', 'Scan.kt', 'Seal.kt', 'Words.kt', 'Tr.kt']);
const frozen = [], unknown = new Map();
let changed = 0, marked = 0;

// A string literal at s[i] == '"': its template (Kotlin rules: $name is only the name) and the code of each hole.
function lit(s, i) {
  let t = '', args = [], ats = [], j = i + 1;
  while (j < s.length && s[j] !== '"') {
    if (s[j] === '\\') { t += s.slice(j, j + 2); j += 2; continue; }
    if (s[j] === '$' && s[j + 1] === '{') {
      let depth = 1, k = j + 2;
      while (k < s.length && depth) { if (s[k] === '"') { k = lit(s, k).end; continue; } if (s[k] === '{') depth++; if (s[k] === '}') depth--; k++; }
      args.push(s.slice(j + 2, k - 1)); ats.push(j + 2); t += '{' + (args.length - 1) + '}'; j = k; continue;
    }
    if (s[j] === '$' && /[a-zA-Z_]/.test(s[j + 1])) { let k = j + 1; while (/\w/.test(s[k])) k++; args.push(s.slice(j + 1, k)); ats.push(j + 1); t += '{' + (args.length - 1) + '}'; j = k; continue; }
    t += s[j++];
  }
  return { t, args, ats, end: j + 1 };
}

// "SERIE", "descanso" and " · ligero" from "Serie", "Descanso" and "Ligero": added to the list.
const added = new Map();
// Words the code reads (gear in a table, kinds of scan), not shown.
const KEEP = new Set(['barra', 'mancuerna', 'mancuernas', 'polea', 'banda', 'disco', 'foto']);
function variant(t) {
  if (KEEP.has(t)) return null;
  const ok = k => en.has(k) && en.get(k) !== '' && en.get(k) !== k;
  const cap = t ? t[0].toUpperCase() + t.slice(1).toLowerCase() : '', cap1 = t ? t[0].toUpperCase() + t.slice(1) : '';
  if (/^[A-ZÁÉÍÓÚÑ ]{3,}$/.test(t) && ok(cap)) return en.get(cap).toUpperCase();
  if (/^[a-záéíóúñ]/.test(t) && ok(cap1)) return en.get(cap1)[0].toLowerCase() + en.get(cap1).slice(1);
  if (t.trim() !== t && t.trim() && ok(t.trim())) return t.replace(t.trim(), en.get(t.trim()));
  return null;
}
function wanted(t) {
  const e = en.get(t); if (e !== undefined) return e !== '' && e !== t;
  const v = variant(t); if (v) { added.set(t, v); en.set(t, v); return true; }
  return false;
}

// Rewrites the code [s]; [line] gives the line of a place, for the lists.
function rewrite(s, file, base, frozenAt) {
  let out = '', i = 0;
  while (i < s.length) {
    if (s[i] === '/' && s[i + 1] === '/') { const e = s.indexOf('\n', i); const k = e < 0 ? s.length : e; out += s.slice(i, k); i = k; continue; }
    if (s[i] === '/' && s[i + 1] === '*') { const k = s.indexOf('*/', i) + 2; out += s.slice(i, k); i = k; continue; }
    if (s[i] === "'") { const k = s.indexOf("'", i + (s[i + 1] === '\\' ? 3 : 2)) + 1; out += s.slice(i, k); i = k; continue; }
    if (s.startsWith('"""', i)) { const k = s.indexOf('"""', i + 3) + 3; out += s.slice(i, k); i = k; continue; }
    if (s[i] === '"') {
      const { t, args, ats, end } = lit(s, i);
      const where = base + i;
      // Already marked, or counted (count() translates its word itself).
      const before = out.slice(-12);
      const done = /\btr\($/.test(before) || /\bcount\([^()]*,\s*$/.test(out.slice(-40));
      // The holes may have texts of their own.
      const inner = args.map((a, n) => rewrite(a, file, base + ats[n], frozenAt));
      if (!done && wanted(t)) {
        if (frozenAt(where)) { frozen.push(`${file}:${lineOf(where)}  ${t}`); out += s.slice(i, end); }
        else { out += 'tr("' + t + '"' + inner.map(a => ', ' + a).join('') + ')'; marked++; }
      } else {
        if (!done && looksSpanish(t)) unknown.set(t, `${file}:${lineOf(where)}`);
        // Keep the literal, with its holes rewritten.
        let k = i + 1, n = 0, r = '"';
        while (k < s.length && s[k] !== '"') {
          if (s[k] === '\\') { r += s.slice(k, k + 2); k += 2; continue; }
          if (s[k] === '$' && s[k + 1] === '{') { let depth = 1, m = k + 2; while (m < s.length && depth) { if (s[m] === '"') { m = lit(s, m).end; continue; } if (s[m] === '{') depth++; if (s[m] === '}') depth--; m++; } r += '${' + inner[n++] + '}'; k = m; continue; }
          if (s[k] === '$' && /[a-zA-Z_]/.test(s[k + 1])) { let m = k + 1; while (/\w/.test(s[m])) m++; r += s.slice(k, m); n++; k = m; continue; }
          r += s[k++];
        }
        out += r + '"';
      }
      i = end; continue;
    }
    out += s[i++];
  }
  return out;
}

let text = '';
function lineOf(pos) { return text.slice(0, pos).split('\n').length; }

// Places evaluated only once: enum entries, and values at the top of a file or of an object.
function frozenMap(s) {
  const marks = new Uint8Array(s.length);
  // Enum entries: from "enum class X(...) {" to the first ";" at that depth (or the closing brace).
  const re = /enum class \w+[^{]*\{/g; let m;
  while ((m = re.exec(s))) {
    let k = m.index + m[0].length, depth = 0;
    for (; k < s.length; k++) {
      const c = s[k];
      if (c === '"') { const e = lit(s, k).end; for (let q = k; q < e; q++) marks[q] = 1; k = e - 1; continue; }
      if (c === '(' || c === '{' || c === '[') depth++;
      else if (c === ')' || c === '}' || c === ']') { if (depth === 0) break; depth--; }
      else if (c === ';' && depth === 0) break;
      marks[k] = 1;
    }
  }
  // "val X = ..." at the top of the file or directly inside an object.
  const lines = s.split('\n'); let pos = 0, inObject = [], depth = 0;
  const containers = [];
  let i = 0;
  while (i < s.length) {
    const lineEnd = s.indexOf('\n', i) < 0 ? s.length : s.indexOf('\n', i);
    const line = s.slice(i, lineEnd);
    const top = containers.length === 0 || containers[containers.length - 1] === 'object' && depth === containers.objectDepth;
    if (/^\s*(private |internal |public )?(val|var) [\w<>, ?:.]+\s*(=|by lazy)/.test(line) && !/\bget\(\)/.test(line.split('=')[0]) && (depthAt(s, i) === 0 || objectLevel(s, i))) {
      // To the end of the statement: brackets closed and a new line.
      let k = i, d = 0;
      for (; k < s.length; k++) {
        const c = s[k];
        if (c === '"') { const e = lit(s, k).end; for (let q = k; q < e; q++) marks[q] = 1; k = e - 1; continue; }
        if (c === '(' || c === '{' || c === '[') d++;
        else if (c === ')' || c === '}' || c === ']') d--;
        else if (c === '\n' && d <= 0) break;
        marks[k] = 1;
      }
    }
    i = lineEnd + 1;
  }
  return marks;
}

// Depth of braces at [pos], strings and comments left out.
let depthCache = null;
function scanDepths(s) {
  const d = new Int32Array(s.length + 1); const objs = new Uint8Array(s.length + 1);
  let depth = 0; const stack = [];
  for (let k = 0; k < s.length; k++) {
    d[k] = depth; objs[k] = stack.length > 0 && stack[stack.length - 1] ? 1 : 0;
    const c = s[k];
    if (c === '/' && s[k + 1] === '/') { const e = s.indexOf('\n', k); const end = e < 0 ? s.length : e; for (; k < end; k++) { d[k] = depth; objs[k] = objs[k - 1] || 0; } k--; continue; }
    if (c === '/' && s[k + 1] === '*') { const e = s.indexOf('*/', k) + 2; for (; k < e; k++) { d[k] = depth; } k--; continue; }
    if (c === '"') { const e = s.startsWith('"""', k) ? s.indexOf('"""', k + 3) + 3 : lit(s, k).end; for (; k < e; k++) d[k] = depth; k--; continue; }
    if (c === "'") { const e = s.indexOf("'", k + (s[k + 1] === '\\' ? 3 : 2)) + 1; for (; k < e; k++) d[k] = depth; k--; continue; }
    if (c === '{') {
      // An object (or companion object) body?
      const head = s.slice(Math.max(0, k - 120), k).split('\n').pop();
      stack.push(/\bobject\b/.test(head) && !/=\s*object\b/.test(head)); depth++;
    } else if (c === '}') { stack.pop(); depth--; }
  }
  depthCache = { d, objs };
}
function depthAt(s, pos) { return depthCache.d[pos]; }
function objectLevel(s, pos) {
  // Directly inside an object: one level deeper than the object's own brace and that brace is an object.
  return depthCache.objs[pos] === 1 && isDirect(s, pos);
}
function isDirect(s, pos) {
  // The innermost open brace before pos must be the object's one.
  let depth = 0;
  for (let k = pos - 1; k >= 0; k--) { const c = s[k]; if (c === '}') depth++; else if (c === '{') { if (depth === 0) { const head = s.slice(Math.max(0, k - 120), k).split('\n').pop(); return /\bobject\b/.test(head) && !/=\s*object\b/.test(head); } depth--; } }
  return false;
}

function walk(d) {
  for (const f of fs.readdirSync(d)) {
    const p = path.join(d, f);
    if (fs.statSync(p).isDirectory()) { walk(p); continue; }
    if (!p.endsWith('.kt') || SKIP.has(f)) continue;
    text = fs.readFileSync(p, 'utf8');
    scanDepths(text);
    const marks = frozenMap(text);
    const before = marked;
    let s = rewrite(text, f, 0, pos => marks[pos] === 1);
    if (marked > before) {
      changed++;
      // tr comes from the training module.
      if (!/^package com\.nutrigym\.training\b/m.test(s) && !/^import com\.nutrigym\.training\.tr$/m.test(s)) s = s.replace(/^(package [^\n]+\n)/, '$1\nimport com.nutrigym.training.tr\n');
      if (write) fs.writeFileSync(p, s);
    }
  }
}
for (const d of process.argv.slice(2).filter(a => !a.startsWith('--'))) walk(d);
if (write && added.size) fs.appendFileSync(path.join(__dirname, '../app/src/main/assets/en.txt'), [...added].map(([k, v]) => k + '\t' + v + '\n').join(''));
console.log('añadidos a en.txt: ' + [...added].map(([k, v]) => k + ' = ' + v).join(' | '));
console.log(`marcados ${marked} en ${changed} archivos${write ? '' : ' (sin escribir)'}`);
console.log(`\nSE HACEN UNA VEZ (${frozen.length}):`); for (const x of frozen) console.log('  ' + x);
console.log(`\nSIN INGLES (${unknown.size}):`); for (const [t, w] of unknown) console.log('  ' + w + '  ' + t);
// Like textos.js: words, not names of things in the code.
function looksSpanish(t) {
  const plain = t.replace(/\{\d+\}/g, '');
  if (!/[a-záéíóúñ]{2,}/i.test(plain) || /^[\w.\-\/:#@]*$/.test(t) && !/\s/.test(t) && !/[áéíóúñ]/.test(t) && !/^[A-ZÁÉ][a-z]/.test(t)) return false;
  if (/^(android|com\.|ai\.|kotlin|java|androidx|[a-z]+\/[a-z])/.test(t) || /^[A-Z_]+$/.test(t)) return false;
  return !wanted(t);
}
