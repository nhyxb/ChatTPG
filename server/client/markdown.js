// Self-contained Markdown renderer for the ChatTPG web client.
// Everything is escaped before it reaches innerHTML; only generated tags are emitted.

export function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, ch => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  }[ch]));
}

const KEYWORDS = new Set((
  'fun val var if else when for while do return break continue class object interface data sealed enum ' +
  'import package private public internal protected override open abstract suspend const lateinit by in is as ' +
  'null true false this super try catch finally throw new typeof instanceof async await function let export ' +
  'default from yield static extends implements final int long double float char switch case struct def elif ' +
  'lambda pass with raise None True False and or not print self end then fi done esac local echo require ' +
  'module namespace type typealias companion init constructor records match loop mut pub crate use impl trait ' +
  'where unsafe goto switch case default void boolean byte short'
).split(/\s+/));

export function highlightCode(code, lang = '') {
  const l = String(lang).toLowerCase();
  if (['html', 'xml', 'svg', 'vue', 'css', 'scss', 'less'].includes(l)) return escapeHtml(code);
  const hash = ['py', 'python', 'sh', 'bash', 'shell', 'zsh', 'yaml', 'yml', 'toml', 'rb', 'ruby', 'ps1', 'powershell'].includes(l);
  let out = '', i = 0;
  const n = code.length;
  const isIdentStart = c => /[A-Za-z_$]/.test(c);
  const isIdent = c => /[\w$]/.test(c);
  while (i < n) {
    const c = code[i];
    if ((c === '/' && code[i + 1] === '/') || (hash && c === '#')) {
      let j = code.indexOf('\n', i); if (j < 0) j = n;
      out += `<span class="tok-com">${escapeHtml(code.slice(i, j))}</span>`; i = j; continue;
    }
    if (c === '/' && code[i + 1] === '*') {
      let j = code.indexOf('*/', i + 2); j = j < 0 ? n : j + 2;
      out += `<span class="tok-com">${escapeHtml(code.slice(i, j))}</span>`; i = j; continue;
    }
    if (c === '"' || c === "'" || c === '`') {
      let j = i + 1;
      while (j < n && code[j] !== c) {
        if (code[j] === '\\') j++;
        if (c !== '`' && code[j] === '\n') break;
        j++;
      }
      j = Math.min(n, j + 1);
      out += `<span class="tok-str">${escapeHtml(code.slice(i, j))}</span>`; i = j; continue;
    }
    if (/[0-9]/.test(c) && !isIdent(code[i - 1] ?? '')) {
      let j = i + 1;
      while (j < n && /[\w.]/.test(code[j])) j++;
      out += `<span class="tok-num">${escapeHtml(code.slice(i, j))}</span>`; i = j; continue;
    }
    if (isIdentStart(c)) {
      let j = i + 1;
      while (j < n && isIdent(code[j])) j++;
      const word = code.slice(i, j);
      let k = j; while (k < n && (code[k] === ' ' || code[k] === '\t')) k++;
      if (KEYWORDS.has(word)) out += `<span class="tok-kw">${escapeHtml(word)}</span>`;
      else if (/^[A-Z]/.test(word) && word.length > 1) out += `<span class="tok-type">${escapeHtml(word)}</span>`;
      else if (code[k] === '(') out += `<span class="tok-fn">${escapeHtml(word)}</span>`;
      else out += escapeHtml(word);
      i = j; continue;
    }
    out += escapeHtml(c); i++;
  }
  return out;
}

// Inline scanner: code spans, links, bare URLs, bold, strikethrough, emphasis.
function inline(raw) {
  let out = '';
  let i = 0;
  const n = raw.length;
  let plain = '';
  const flush = () => { if (plain) { out += escapeHtml(plain); plain = ''; } };
  while (i < n) {
    const ch = raw[i];
    if (ch === '`') {
      const j = raw.indexOf('`', i + 1);
      if (j > i + 1 && !raw.slice(i + 1, j).includes('\n')) {
        flush(); out += `<code>${escapeHtml(raw.slice(i + 1, j))}</code>`; i = j + 1; continue;
      }
    }
    if (ch === '[' || (ch === '!' && raw[i + 1] === '[')) {
      const start = ch === '!' ? i + 1 : i;
      const m = /^\[([^\]]+)\]\((https?:\/\/[^\s)]+|mailto:[^\s)]+)\)/.exec(raw.slice(start));
      if (m) {
        flush();
        out += `<a href="${escapeHtml(m[2])}" target="_blank" rel="noopener noreferrer">${inline(m[1])}</a>`;
        i = start + m[0].length; continue;
      }
    }
    if (ch === 'h' && (raw.startsWith('http://', i) || raw.startsWith('https://', i)) && (i === 0 || /[\s(（:：]/.test(raw[i - 1]))) {
      const m = /^https?:\/\/[^\s<>()（）]+/.exec(raw.slice(i));
      if (m) {
        const url = m[1].replace(/[.,;:!?，。；：！？]+$/, '');
        flush();
        out += `<a href="${escapeHtml(url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(url)}</a>`;
        i += url.length; continue;
      }
    }
    if (raw.startsWith('**', i) || raw.startsWith('__', i)) {
      const mark = raw.slice(i, i + 2);
      const j = raw.indexOf(mark, i + 2);
      if (j > i + 2 && !raw.slice(i + 2, j).includes('\n')) {
        flush(); out += `<strong>${inline(raw.slice(i + 2, j))}</strong>`; i = j + 2; continue;
      }
    }
    if (raw.startsWith('~~', i)) {
      const j = raw.indexOf('~~', i + 2);
      if (j > i + 2 && !raw.slice(i + 2, j).includes('\n')) {
        flush(); out += `<del>${inline(raw.slice(i + 2, j))}</del>`; i = j + 2; continue;
      }
    }
    if (ch === '*' || ch === '_') {
      const wordChar = /[A-Za-z0-9]/;
      if (ch === '_' && i > 0 && wordChar.test(raw[i - 1])) { plain += ch; i++; continue; }
      const j = raw.indexOf(ch, i + 1);
      if (j > i + 1 && raw[i + 1] !== ' ' && raw[j - 1] !== ' ' && !raw.slice(i + 1, j).includes('\n') &&
          !(ch === '_' && j + 1 < n && wordChar.test(raw[j + 1]))) {
        flush(); out += `<em>${inline(raw.slice(i + 1, j))}</em>`; i = j + 1; continue;
      }
    }
    if (ch === '\n') { flush(); out += '<br>'; i++; continue; }
    plain += ch; i++;
  }
  flush();
  return out;
}

const LIST_RE = /^(\s*)([-*+]|\d+[.)])\s+(.*)$/;

function parseList(lines, start) {
  const first = LIST_RE.exec(lines[start]);
  const ordered = /\d/.test(first[2]);
  const baseIndent = first[1].length;
  let out = ordered ? '<ol>' : '<ul>';
  let i = start;
  while (i < lines.length) {
    const m = LIST_RE.exec(lines[i]);
    if (!m) break;
    if (m[1].length > baseIndent) {
      const [sub, next] = parseList(lines, i);
      // Nest inside the previous item when there is one.
      out = out.endsWith('</li>') ? out.slice(0, -5) + sub + '</li>' : out + sub;
      i = next; continue;
    }
    if (m[1].length < baseIndent) break;
    let content = m[3];
    i++;
    while (i < lines.length && lines[i].trim() !== '' && !LIST_RE.test(lines[i]) && /^\s+/.test(lines[i])) {
      content += '\n' + lines[i].trim(); i++;
    }
    let task = '';
    const tm = /^\[([ xX])\]\s+(.*)$/.exec(content);
    if (tm) {
      task = `<span class="task-box${tm[1] === ' ' ? '' : ' checked'}"></span>`;
      content = tm[2];
    }
    out += `<li${task ? ' class="task"' : ''}>${task}${inline(content)}</li>`;
  }
  out += ordered ? '</ol>' : '</ul>';
  return [out, i];
}

function parseTableRow(row) {
  return row.trim().replace(/^\|/, '').replace(/\|$/, '').split('|').map(cell => cell.trim());
}

export function renderMarkdown(source) {
  const lines = String(source ?? '').replace(/\r\n?/g, '\n').split('\n');
  let html = '';
  let i = 0;
  while (i < lines.length) {
    const line = lines[i];
    const fence = /^\s*(```|~~~)\s*([\w+#.-]*)\s*$/.exec(line);
    if (fence) {
      const mark = fence[1], lang = fence[2] || '';
      const buf = [];
      i++;
      while (i < lines.length && !new RegExp(`^\\s*${mark}\\s*$`).test(lines[i])) { buf.push(lines[i]); i++; }
      if (i < lines.length) i++;
      html += `<div class="code-block"><div class="code-head"><span>${escapeHtml(lang || 'code')}</span>` +
        `<button type="button" class="code-copy" data-copy-code>复制</button></div>` +
        `<pre><code>${highlightCode(buf.join('\n'), lang)}</code></pre></div>`;
      continue;
    }
    if (/^\s{0,3}([-*_])(\s*\1){2,}\s*$/.test(line)) { html += '<hr>'; i++; continue; }
    const heading = /^\s{0,3}(#{1,6})\s+(.*?)\s*#*\s*$/.exec(line);
    if (heading) {
      const level = heading[1].length;
      html += `<h${level}>${inline(heading[2])}</h${level}>`; i++; continue;
    }
    if (/^\s{0,3}>/.test(line)) {
      const buf = [];
      while (i < lines.length && /^\s{0,3}>/.test(lines[i])) { buf.push(lines[i].replace(/^\s{0,3}>\s?/, '')); i++; }
      html += `<blockquote>${renderMarkdown(buf.join('\n'))}</blockquote>`;
      continue;
    }
    if (line.includes('|') && i + 1 < lines.length && /^\s*\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)*\|?\s*$/.test(lines[i + 1])) {
      const head = parseTableRow(line);
      const classes = parseTableRow(lines[i + 1]).map(a =>
        /^:.*:$/.test(a) ? ' class="align-center"' : /:$/.test(a) ? ' class="align-right"' : /^:/.test(a) ? ' class="align-left"' : '');
      i += 2;
      const rows = [];
      while (i < lines.length && lines[i].includes('|') && lines[i].trim() !== '') { rows.push(parseTableRow(lines[i])); i++; }
      html += '<div class="table-wrap"><table><thead><tr>' +
        head.map((c, k) => `<th${classes[k]}>${inline(c)}</th>`).join('') + '</tr></thead><tbody>' +
        rows.map(r => '<tr>' + head.map((_, k) => `<td${classes[k]}>${inline(r[k] ?? '')}</td>`).join('') + '</tr>').join('') +
        '</tbody></table></div>';
      continue;
    }
    if (LIST_RE.test(line)) {
      const [listHtml, next] = parseList(lines, i);
      html += listHtml; i = next; continue;
    }
    if (line.trim() === '') { i++; continue; }
    const para = [];
    while (i < lines.length && lines[i].trim() !== '' && !LIST_RE.test(lines[i]) &&
           !/^\s{0,3}(#{1,6})\s+/.test(lines[i]) && !/^\s{0,3}>/.test(lines[i]) &&
           !/^\s*(```|~~~)/.test(lines[i]) && !/^\s{0,3}([-*_])(\s*\1){2,}\s*$/.test(lines[i])) {
      para.push(lines[i]); i++;
    }
    html += `<p>${inline(para.join('\n'))}</p>`;
  }
  return html;
}
