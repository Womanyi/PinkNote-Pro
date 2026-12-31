/* ===== PinkNote Pro · Markdown 离线渲染脚本 =====
 * 依赖（本地 assets，不联网）：markdown-it 15.3.0 (MIT)、KaTeX 0.19.6 (MIT)、highlight.js 11.11.1 (BSD-3-Clause)
 * 功能：GFM（表格 / 删除线 / 任务列表）、KaTeX 行内与块级公式（$...$ / $$...$$）、
 *       highlight.js 代码高亮 + 语言标签 + 复制按钮、本地图片 / 内置贴纸、旧版 [[img:...]] 兼容、
 *       attachment:<id> 附件链接、外链交给宿主处理
 */
(function () {
  'use strict';

  function escapeHtml(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }

  function mode() { return window.PINKNOTE_MODE || 'app'; }

  function safeDecode(s) {
    try { return decodeURIComponent(s); } catch (e) { return s; }
  }

  /* ---------- 预处理：旧版 PinkNote 的 [[img:name|width|align]] 标记 → 标准 Markdown 图片 ---------- */
  function preprocess(src) {
    if (!src) return '';
    var text = String(src);
    text = text.replace(/\[\[img:([^\]|\n]+)(?:\|([^\]]*))?\]\]/g, function (_, name, params) {
      var w = 100, a = 0;
      if (params) {
        var parts = String(params).split('|');
        var w0 = parseInt(parts[0], 10); if (!isNaN(w0)) w = Math.max(10, Math.min(100, w0));
        var a0 = parseInt(parts[1] || '0', 10); if (!isNaN(a0)) a = a0;
      }
      return '![图片](' + encodeURIComponent(String(name).trim()) + ' "w=' + w + ';a=' + a + '")';
    });
    return text;
  }

  /* ---------- KaTeX 数学公式 ---------- */
  function installMath(md) {
    md.block.ruler.before('fence', 'math_block', function math_block(state, startLine, endLine, silent) {
      var start = state.bMarks[startLine] + state.tShift[startLine];
      var max = state.eMarks[startLine];
      if (start + 2 > max) return false;
      if (state.src.slice(start, start + 2) !== '$$') return false;
      var firstLine = state.src.slice(start + 2, max).trim();
      var content = '';
      var nextLine = startLine;
      if (firstLine.length >= 2 && firstLine.slice(-2) === '$$') {
        content = firstLine.slice(0, -2).trim();
      } else {
        content = firstLine;
        var guard = 0;
        while (true) {
          nextLine++;
          if (nextLine >= endLine) return false;
          if (++guard > 400) return false;
          var ls = state.bMarks[nextLine] + state.tShift[nextLine];
          var lm = state.eMarks[nextLine];
          var lineText = state.src.slice(ls, lm);
          var idx = lineText.indexOf('$$');
          if (idx >= 0) {
            content += '\n' + lineText.slice(0, idx);
            break;
          }
          content += '\n' + lineText;
        }
      }
      if (silent) return true;
      state.line = nextLine + 1;
      var token = state.push('math_block', 'math', 0);
      token.block = true;
      token.content = content.trim();
      token.markup = '$$';
      token.map = [startLine, state.line];
      return true;
    }, { alt: ['paragraph', 'reference', 'blockquote', 'list'] });

    md.inline.ruler.after('escape', 'math_inline', function math_inline(state, silent) {
      var src = state.src, pos = state.pos, max = state.posMax;
      if (src.charAt(pos) !== '$') return false;
      if (pos + 1 >= max) return false;
      if (src.charAt(pos + 1) === '$') return false;
      if (/\s/.test(src.charAt(pos + 1))) return false;
      var idx = pos + 1, found = -1;
      while (idx < max) {
        var ch = src.charAt(idx);
        if (ch === '\n') return false;
        if (ch === '\\') { idx += 2; continue; }
        if (ch === '$') {
          var next = idx + 1 < max ? src.charAt(idx + 1) : '';
          var prev = idx - 1 >= 0 ? src.charAt(idx - 1) : '';
          if (/\s/.test(prev) && idx - pos > 1) { idx++; continue; }
          if (/\d/.test(next)) { idx++; continue; }
          found = idx; break;
        }
        idx++;
      }
      if (found < 0 || found === pos + 1) return false;
      if (!silent) {
        var token = state.push('math_inline', 'math', 0);
        token.markup = '$';
        token.content = src.slice(pos + 1, found);
        token.block = false;
      }
      state.pos = found + 1;
      return true;
    });

    md.renderer.rules.math_inline = function (tokens, idx) {
      var content = tokens[idx].content || '';
      if (!window.katex) return '<code class="katex-error">' + escapeHtml(content) + '</code>';
      try {
        return window.katex.renderToString(content, { throwOnError: false, displayMode: false });
      } catch (e) {
        return '<span class="katex-error">' + escapeHtml(content) + '</span>';
      }
    };
    md.renderer.rules.math_block = function (tokens, idx) {
      var content = tokens[idx].content || '';
      var tk = tokens[idx];
      var mapAttr = (tk.map && tk.map.length > 1) ? ' data-pn-start="' + tk.map[0] + '" data-pn-end="' + tk.map[1] + '"' : '';
      if (!window.katex) return '<pre class="katex-error">' + escapeHtml(content) + '</pre>';
      var rendered;
      try {
        rendered = window.katex.renderToString(content, { throwOnError: false, displayMode: true });
      } catch (e) {
        rendered = '<span class="katex-error">' + escapeHtml(content) + '</span>';
      }
      return '<div class="math-block"' + mapAttr + '>' + rendered + '</div>';
    };
  }

  /* ---------- GFM 任务列表（- [ ] / - [x]） ---------- */
  function installTaskLists(md) {
    md.core.ruler.after('inline', 'pn_task_lists', function (state) {
      var tokens = state.tokens;
      for (var i = 0; i < tokens.length; i++) {
        var tok = tokens[i];
        if (tok.type !== 'inline' || !tok.children || tok.children.length === 0) continue;
        var prev = tokens[i - 1];
        if (!prev || prev.type !== 'paragraph_open') continue;
        var liIndex = -1;
        for (var k = i - 2; k >= 0; k--) {
          var t = tokens[k].type;
          if (t === 'list_item_open') { liIndex = k; break; }
          if (t === 'list_item_close' || t === 'bullet_list_close' || t === 'ordered_list_close' || t === 'paragraph_close') break;
        }
        if (liIndex < 0) continue;
        // 只在列表项的段落开头生效（允许粗体/代码等标记前的纯文本 token）
        var first = tok.children[0];
        if (!first || first.type !== 'text') continue;
        var m = /^\[([ xX])\]\s+/.exec(first.content);
        if (!m) continue;
        var checked = m[1] !== ' ';
        first.content = first.content.slice(m[0].length);
        var inp = new state.Token('html_inline', '', 0);
        inp.content = '<input class="task-checkbox" type="checkbox" disabled' + (checked ? ' checked' : '') + '>';
        var sp = new state.Token('text', '', 0);
        sp.content = ' ';
        tok.children.splice(0, 0, inp, sp);
        var li = tokens[liIndex];
        var cls = (li.attrGet('class') || '');
        li.attrSet('class', (cls + (checked ? ' task-item task-done' : ' task-item')).trim());
      }
    });
  }

  /* ---------- 代码块 / 图片 / 链接渲染器 ---------- */
  function installRenderers(md) {
    // 给每个顶级块补上源码起止行（所见即所得编辑时保留未修改块的原始 Markdown）
    md.core.ruler.push('pn_block_map', function (state) {
      var tokens = state.tokens;
      for (var i = 0; i < tokens.length; i++) {
        var t = tokens[i];
        if (!t.map || t.map.length < 2 || t.level !== 0) continue;
        if (t.nesting === 1 || t.type === 'fence' || t.type === 'code_block' || t.type === 'hr' || t.type === 'math_block') {
          t.attrSet('data-pn-start', String(t.map[0]));
          t.attrSet('data-pn-end', String(t.map[1]));
        }
      }
    });
    // 给块级元素标注源码行号（查看模式下把选区映射回 Markdown 源）
    md.renderer.rules.paragraph_open = function (tokens, idx, options, env, self) {
      var token = tokens[idx];
      if (token.map && token.map.length > 0) token.attrSet('data-src-line', String(token.map[0]));
      return self.renderToken(tokens, idx, options);
    };
    md.renderer.rules.heading_open = function (tokens, idx, options, env, self) {
      var token = tokens[idx];
      if (token.map && token.map.length > 0) token.attrSet('data-src-line', String(token.map[0]));
      return self.renderToken(tokens, idx, options);
    };

    md.renderer.rules.fence = function (tokens, idx) {
      var token = tokens[idx];
      var info = (token.info || '').trim();
      var lang = info.split(/\s+/)[0] || '';
      var code = token.content || '';
      var label = lang || 'text';
      var highlighted = null;
      if (window.hljs && lang && window.hljs.getLanguage(lang)) {
        try { highlighted = window.hljs.highlight(code, { language: lang }).value; } catch (e) { highlighted = null; }
      }
      if (highlighted === null) highlighted = escapeHtml(code);
      var mapAttr = (token.map && token.map.length > 1) ? ' data-pn-start="' + token.map[0] + '" data-pn-end="' + token.map[1] + '"' : '';
      return '<div class="code-block"' + mapAttr + '><div class="code-head"><span class="code-lang">' + escapeHtml(label) +
        '</span><button type="button" class="code-copy">复制</button></div><pre><code class="hljs language-' +
        escapeHtml(label) + '">' + highlighted + '</code></pre></div>';
    };

    md.renderer.rules.code_block = function (tokens, idx) {
      var token = tokens[idx];
      var code = token.content || '';
      var mapAttr = (token.map && token.map.length > 1) ? ' data-pn-start="' + token.map[0] + '" data-pn-end="' + token.map[1] + '"' : '';
      return '<div class="code-block"' + mapAttr + '><div class="code-head"><span class="code-lang">text</span><button type="button" class="code-copy">复制</button></div><pre><code class="hljs language-text">' +
        escapeHtml(code) + '</code></pre></div>';
    };

    md.renderer.rules.hr = function (tokens, idx) {
      var token = tokens[idx];
      var mapAttr = (token.map && token.map.length > 1) ? ' data-pn-start="' + token.map[0] + '" data-pn-end="' + token.map[1] + '"' : '';
      return '<hr' + mapAttr + '>';
    };

    md.renderer.rules.image = function (tokens, idx, options, env, self) {
      var token = tokens[idx];
      var src = token.attrGet('src') || '';
      var title = token.attrGet('title') || '';
      var alt = self.renderInlineAsText(token.children || [], options, env);
      var dataAttrs = ' data-pn-src="' + escapeHtml(src) + '" data-pn-alt="' + escapeHtml(alt) + '" data-pn-title="' + escapeHtml(title) + '"';
      var w = null, align = 0;
      var m = /(?:^|;)w=(\d+)(?:;a=(\d))?/.exec(title);
      if (m) { w = Math.max(10, Math.min(100, parseInt(m[1], 10))); align = parseInt(m[2] || '0', 10); }

      if (/^sticker:/i.test(src)) {
        var key = src.slice('sticker:'.length);
        var out = '/sticker/' + encodeURIComponent(key.replace(/\.png$/i, '')) + '.png';
        return '<img class="md-img sm-sticker" src="' + escapeHtml(out) + '" alt="' + escapeHtml(alt || '贴纸') + '"' + dataAttrs + '>';
      }
      if (/^https?:/i.test(src)) {
        return '<span class="remote-img"' + dataAttrs + '>[离线模式不加载网络图片' + (alt ? '：' + escapeHtml(alt) : '') + ']</span>';
      }
      if (/^data:/i.test(src) || /^file:/i.test(src)) {
        return '<span class="remote-img"' + dataAttrs + '>[不支持的图片地址]</span>';
      }
      var name = safeDecode(src);
      if (/^media\/images\//.test(name)) name = name.slice('media/images/'.length);
      if (/[\\/]/.test(name) || name.indexOf('..') >= 0) {
        return '<span class="remote-img"' + dataAttrs + '>[无效的图片路径]</span>';
      }
      var style = w !== null ? ' style="width:' + w + '%;"' : '';
      var cls = 'md-img' + (w !== null ? ' p-align-' + align : '');
      return '<img class="' + cls + '" src="/media/images/' + encodeURIComponent(name) + '" alt="' + escapeHtml(alt || '图片') + '"' + dataAttrs + style + '>';
    };
  }

  /* ---------- 后处理 ---------- */
  function enhance(root) {
    // 表格套横向滚动容器
    var tables = root.querySelectorAll('table');
    for (var i = 0; i < tables.length; i++) {
      var t = tables[i];
      if (t.parentElement && t.parentElement.classList.contains('table-wrap')) continue;
      var wrap = document.createElement('div');
      wrap.className = 'table-wrap';
      t.parentNode.insertBefore(wrap, t);
      wrap.appendChild(t);
    }
    // 查看（预览）模式：表格可编辑（单元格直接改、加减行列、删表），改动实时回写 Markdown
    makeTablesEditable(root);
    // 链接
    var links = root.querySelectorAll('a');
    var web = mode() === 'web';
    for (var j = 0; j < links.length; j++) {
      var a = links[j];
      var href = a.getAttribute('href') || '';
      if (/^attachment:/i.test(href)) {
        if (web) {
          a.setAttribute('href', '/att/' + encodeURIComponent(href.slice('attachment:'.length)));
          a.className = 'att-link';
          a.removeAttribute('target');
        } else {
          a.className = 'att-link';
          a.setAttribute('data-att', href.slice('attachment:'.length));
        }
      } else if (web && /^https?:/i.test(href)) {
        a.setAttribute('target', '_blank');
        a.setAttribute('rel', 'noopener noreferrer');
      }
      a.classList.add('md-link');
    }
  }

  /* ---------- 查看模式（app）表格编辑 ---------- */
  function cellPlain(cell) {
    var t = (cell.innerText || cell.textContent || '');
    return t.replace(/\u00a0/g, ' ').replace(/\r/g, '').replace(/^\s+|\s+$/g, '');
  }

  function cellMarkdown(cell) {
    // 逐节点取文本：<br> 还原为换行，KaTeX 节点还原为 $原始TeX$（避免把 MathML 注释重复写回源码）
    var parts = [];
    (function walk(node) {
      if (!node) return;
      if (node.nodeType === 3) { parts.push(node.nodeValue || ''); return; }
      if (node.nodeType !== 1) return;
      if (node.classList && node.classList.contains('katex')) {
        var ann = node.querySelector ? node.querySelector('annotation') : null;
        if (ann) { parts.push('$' + ann.textContent + '$'); return; }
      }
      if (node.tagName === 'BR') { parts.push('\n'); return; }
      for (var c = node.firstChild; c; c = c.nextSibling) walk(c);
    })(cell);
    var t = parts.join('').replace(/\u00a0/g, ' ').replace(/[ \t]+/g, ' ').replace(/^ +| +$/g, '');
    t = t.replace(/\n+/g, '\n').replace(/^\n+|\n+$/g, '');
    return t.replace(/\|/g, '\\|').replace(/\n/g, '<br>');
  }

  function cellAlign(cell) {
    var ta = '';
    try { ta = (cell.style && cell.style.textAlign) || ''; } catch (e) {}
    if (!ta && window.getComputedStyle) {
      try { ta = window.getComputedStyle(cell).textAlign || ''; } catch (e2) {}
    }
    if (ta === 'center') return ':---:';
    if (ta === 'right') return '---:';
    return '---';
  }

  function serializeTable(table) {
    var trs = Array.prototype.slice.call(table.querySelectorAll('tr'));
    if (!trs.length) return '';
    var headerCells = Array.prototype.slice.call(trs[0].querySelectorAll('th,td'));
    if (!headerCells.length) return '';
    var cols = headerCells.length;
    var lines = [];
    lines.push('| ' + headerCells.map(function (c) { return cellMarkdown(c) || ' '; }).join(' | ') + ' |');
    lines.push('| ' + headerCells.map(function (c) { return cellAlign(c); }).join(' | ') + ' |');
    for (var r = 1; r < trs.length; r++) {
      var cells = Array.prototype.slice.call(trs[r].querySelectorAll('th,td'));
      if (!cells.length) continue;
      var out = [];
      for (var c = 0; c < cols; c++) {
        var cell = cells[c];
        out.push(cell ? (cellMarkdown(cell) || ' ') : ' ');
      }
      lines.push('| ' + out.join(' | ') + ' |');
    }
    return lines.join('\n');
  }

  function notifyTable(table) {
    if (!window.PinkNote || typeof window.PinkNote.updateTable !== 'function') return;
    try {
      var wrap = table.closest ? table.closest('.table-wrap') : null;
      if (!wrap) return;
      var idx = parseInt(wrap.getAttribute('data-table-index'), 10);
      if (isNaN(idx)) return;
      window.PinkNote.updateTable(idx, serializeTable(table));
    } catch (e) { /* ignore */ }
  }

  function scheduleTableNotify(table) {
    if (!table) return;
    if (table._pnTimer) clearTimeout(table._pnTimer);
    table._pnTimer = setTimeout(function () { table._pnTimer = null; notifyTable(table); }, 420);
  }

  function editableCell(tagName) {
    var el = document.createElement(tagName);
    el.setAttribute('contenteditable', 'true');
    el.setAttribute('spellcheck', 'false');
    return el;
  }

  function reindexTables() {
    var content = document.getElementById('content');
    if (!content) return;
    var wraps = content.querySelectorAll('.table-wrap');
    for (var i = 0; i < wraps.length; i++) {
      var w = wraps[i];
      w.setAttribute('data-table-index', String(i));
      var t = w.querySelector('table');
      if (t) t.setAttribute('data-pn-index', String(i));
      var prev = w.previousElementSibling;
      if (prev && prev.classList && prev.classList.contains('table-tools')) {
        var lab = prev.querySelector('.table-tools-label');
        if (lab) lab.textContent = '表格 ' + (i + 1);
      }
    }
  }

  function removeTable(wrap, table) {
    var idx = parseInt(table.getAttribute('data-pn-index'), 10);
    var tools = wrap.previousElementSibling;
    if (tools && tools.classList && tools.classList.contains('table-tools')) tools.remove();
    wrap.remove();
    if (!isNaN(idx) && window.PinkNote && typeof window.PinkNote.updateTable === 'function') {
      try { window.PinkNote.updateTable(idx, ''); } catch (e) { /* ignore */ }
    }
    reindexTables();
  }

  function mutateTable(table, act) {
    var wrap = table.closest ? table.closest('.table-wrap') : null;
    if (!wrap) return;
    var trs = Array.prototype.slice.call(table.querySelectorAll('tr'));
    if (!trs.length) return;
    var headerCells = trs[0].querySelectorAll('th,td');
    var cols = headerCells.length;
    if (act === 'add-row') {
      var tbody = table.querySelector('tbody');
      if (!tbody) { tbody = document.createElement('tbody'); table.appendChild(tbody); }
      var tr = editableCell('tr');
      tr.removeAttribute('contenteditable');
      for (var i = 0; i < cols; i++) tr.appendChild(editableCell('td'));
      tbody.appendChild(tr);
    } else if (act === 'add-col') {
      if (cols >= 12) return;
      trs.forEach(function (row, ri) {
        var cell = editableCell(ri === 0 ? 'th' : 'td');
        if (ri === 0) cell.style.textAlign = 'left';
        row.appendChild(cell);
      });
    } else if (act === 'del-row') {
      var bodyTrs = Array.prototype.slice.call(table.querySelectorAll('tbody tr'));
      if (bodyTrs.length > 0) bodyTrs[bodyTrs.length - 1].remove();
      if (table.querySelectorAll('tbody tr').length === 0) {
        removeTable(wrap, table);
        return;
      }
    } else if (act === 'del-col') {
      if (cols <= 1) { removeTable(wrap, table); return; }
      trs.forEach(function (row) {
        var cells = row.querySelectorAll('th,td');
        if (cells.length) cells[cells.length - 1].remove();
      });
    } else if (act === 'del-table') {
      removeTable(wrap, table);
      return;
    }
    // 新加的单元格绑定事件（input/blur 委托在容器上，无需逐格绑定）
    notifyTable(table);
  }

  function makeTablesEditable(root) {
    if (mode() !== 'app') return;
    var wraps = root.querySelectorAll('.table-wrap');
    for (var i = 0; i < wraps.length; i++) {
      (function (wrap, index) {
        var table = wrap.querySelector('table');
        if (!table) return;
        wrap.setAttribute('data-table-index', String(index));
        table.setAttribute('data-pn-index', String(index));
        table.classList.add('editable-table');
        var prev = wrap.previousElementSibling;
        if (!prev || !prev.classList || !prev.classList.contains('table-tools')) {
          var tools = document.createElement('div');
          tools.className = 'table-tools';
          tools.innerHTML = '<span class="table-tools-label">表格 ' + (index + 1) + '</span>' +
            '<button type="button" class="tt-btn" data-act="add-row">＋行</button>' +
            '<button type="button" class="tt-btn" data-act="add-col">＋列</button>' +
            '<button type="button" class="tt-btn" data-act="del-row">－行</button>' +
            '<button type="button" class="tt-btn" data-act="del-col">－列</button>' +
            '<button type="button" class="tt-btn danger" data-act="del-table">删表</button>';
          wrap.parentNode.insertBefore(tools, wrap);
        }
        var cells = table.querySelectorAll('th, td');
        for (var c = 0; c < cells.length; c++) {
          var cell = cells[c];
          cell.setAttribute('contenteditable', 'true');
          cell.setAttribute('spellcheck', 'false');
        }
      })(wraps[i], i);
    }
  }

  function findEditableTable(target) {
    var el = target;
    while (el && el !== document) {
      if (el.classList && el.classList.contains('editable-table')) return el;
      el = el.parentNode;
    }
    return null;
  }

  /* ---------- Markdown 实例 ---------- */
  var mdInstance = null;
  function getMd() {
    if (!mdInstance) {
      mdInstance = window.markdownit({ html: false, linkify: true, breaks: false, typographer: false, xhtmlOut: false });
      installMath(mdInstance);
      installTaskLists(mdInstance);
      installRenderers(mdInstance);
    }
    return mdInstance;
  }

  function render(container, markdown) {
    if (!container) return;
    // 所见即所得编辑：由 editor.js 接管（仅笔记编辑页开启 PINKNOTE_EDITABLE）
    if (window.PinkNoteRich && typeof window.PinkNoteRich.enabled === 'function' && window.PinkNoteRich.enabled()) {
      window.PinkNoteRich.render(container, markdown || '');
      return;
    }
    var html = getMd().render(preprocess(markdown || ''));
    container.innerHTML = html;
    enhance(container);
  }

  function renderHeader(header, container) {
    if (!header || !container) return;
    var old = document.getElementById('doc-head');
    if (old && old.parentNode) old.parentNode.removeChild(old);
    var head = document.createElement('header');
    head.id = 'doc-head';
    head.className = 'doc-head';
    if (header.title) {
      var t = document.createElement('div');
      t.className = 'doc-title';
      t.textContent = header.title;
      head.appendChild(t);
    }
    if (header.meta && header.meta.length) {
      var m = document.createElement('div');
      m.className = 'doc-meta';
      for (var i = 0; i < header.meta.length; i++) {
        var item = header.meta[i];
        var s = document.createElement('span');
        if (item.badge) s.className = 'doc-badge'; else s.className = 'doc-meta-text';
        s.textContent = item.text || '';
        m.appendChild(s);
      }
      head.appendChild(m);
    }
    container.parentNode.insertBefore(head, container);
  }

  function notifyReady() {
    try {
      if (window.PinkNote && typeof window.PinkNote.onReady === 'function') window.PinkNote.onReady();
    } catch (e) { /* ignore */ }
  }

  function flash(btn) {
    if (!btn) return;
    var old = btn.textContent;
    btn.textContent = '已复制';
    setTimeout(function () { if (btn) btn.textContent = old || '复制'; }, 1400);
  }

  function copyText(code, btn) {
    if (window.PinkNote && typeof window.PinkNote.copyCode === 'function') {
      window.PinkNote.copyCode(code);
      flash(btn);
      return;
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(code).then(function () { flash(btn); }, function () {});
    }
  }

  document.addEventListener('click', function (e) {
    var target = e.target;
    if (!target || !target.closest) return;
    var ttBtn = target.closest('.tt-btn');
    if (ttBtn) {
      var toolsEl = ttBtn.closest('.table-tools');
      var wrapEl = toolsEl ? toolsEl.nextElementSibling : null;
      var tbl = wrapEl ? wrapEl.querySelector('table') : null;
      if (tbl) mutateTable(tbl, ttBtn.getAttribute('data-act'));
      return;
    }
    var copyBtn = target.closest('.code-copy');
    if (copyBtn) {
      var block = copyBtn.closest('.code-block');
      var codeEl = block ? block.querySelector('code') : null;
      if (codeEl) copyText(codeEl.innerText || codeEl.textContent || '', copyBtn);
      return;
    }
    var att = target.closest('.att-card');
    if (att) {
      var id = att.getAttribute('data-id') || '';
      if (window.PinkNote && typeof window.PinkNote.openAttachment === 'function') {
        e.preventDefault();
        window.PinkNote.openAttachment(id);
      }
      return;
    }
    var a = target.closest('a');
    if (a) {
      var href = a.getAttribute('href') || '';
      if (/^attachment:/i.test(href)) {
        if (window.PinkNote && typeof window.PinkNote.openAttachment === 'function') {
          e.preventDefault();
          window.PinkNote.openAttachment(href.slice('attachment:'.length));
        }
        return;
      }
      if (/^https?:/i.test(href) && window.PinkNote && typeof window.PinkNote.openLink === 'function') {
        e.preventDefault();
        window.PinkNote.openLink(href);
      }
    }
  }, false);

  // 表格单元格输入 / 失焦 → 回写 Markdown（事件委托，新加的行列同样生效）
  document.addEventListener('input', function (e) {
    if (mode() !== 'app') return;
    var tbl = findEditableTable(e.target);
    if (tbl) scheduleTableNotify(tbl);
  }, false);
  document.addEventListener('focusout', function (e) {
    if (mode() !== 'app') return;
    var tbl = findEditableTable(e.target);
    if (tbl) {
      if (tbl._pnTimer) { clearTimeout(tbl._pnTimer); tbl._pnTimer = null; }
      notifyTable(tbl);
    }
  }, false);

  /* ---------- 查看模式：选中文字 → 报告给原生（行号 + 选中文本），供「标题 / 加粗…」格式条使用 ---------- */
  var selTimer = null;

  function reportSelection() {
    if (mode() !== 'app') return;
    if (!window.PinkNote || typeof window.PinkNote.onSelection !== 'function') return;
    try {
      var sel = window.getSelection ? window.getSelection() : null;
      if (!sel || sel.isCollapsed || sel.rangeCount === 0) {
        window.PinkNote.onSelection(-1, '');
        return;
      }
      var text = String(sel.toString() || '');
      if (!text.replace(/[\s\u00a0]/g, '')) {
        window.PinkNote.onSelection(-1, '');
        return;
      }
      var node = sel.getRangeAt(0).startContainer;
      var el = node && node.nodeType === 3 ? node.parentNode : node;
      var lineNo = -1;
      while (el && el !== document.body) {
        if (el.getAttribute) {
          var v = el.getAttribute('data-src-line');
          if (v !== null && v !== '') { lineNo = parseInt(v, 10); break; }
        }
        el = el.parentNode;
      }
      if (isNaN(lineNo) || lineNo < 0) {
        window.PinkNote.onSelection(-1, '');
        return;
      }
      window.PinkNote.onSelection(lineNo, text);
    } catch (e) { /* ignore */ }
  }

  document.addEventListener('selectionchange', function () {
    if (mode() !== 'app') return;
    if (selTimer) clearTimeout(selTimer);
    selTimer = setTimeout(function () { selTimer = null; reportSelection(); }, 240);
  }, false);
  document.addEventListener('mouseup', function () {
    if (mode() === 'app') setTimeout(reportSelection, 40);
  }, false);
  document.addEventListener('touchend', function () {
    if (mode() === 'app') setTimeout(reportSelection, 200);
  }, false);

  /* ---------- 启动 ---------- */
  function boot() {
    if (mode() === 'print') {
      try { document.documentElement.classList.add('pdf-mode'); } catch (e) {}
    }
    var content = document.getElementById('content');
    if (content) {
      if (window.PINKNOTE_HEADER) renderHeader(window.PINKNOTE_HEADER, content);
      if (typeof window.PINKNOTE_SOURCE === 'string') render(content, window.PINKNOTE_SOURCE);
    }
    notifyReady();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  } else {
    boot();
  }

  window.PinkNoteMD = {
    version: '1.0.0',
    render: function (markdown) {
      var content = document.getElementById('content');
      if (!content) return false;
      render(content, markdown);
      return true;
    },
    renderInto: function (el, markdown) { render(el, markdown); },
    renderToString: function (markdown) { return getMd().render(preprocess(markdown)); },
    renderInline: function (markdown) { return getMd().renderInline(preprocess(markdown)); },
    notifyReady: notifyReady
  };
})();
