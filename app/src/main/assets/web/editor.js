/* ===== PinkNote Pro · 所见即所得预览编辑（v1.1.0） =====
 * 仅在笔记编辑页加载（PINKNOTE_EDITABLE === true && 模式 app）：
 *  - 段落 / 标题 / 列表 / 引用 / 任务列表 / 表格单元格可直接编辑
 *  - 公式块、代码块为原子块：点按回传宿主打开原编辑弹层，改完替换
 *  - 未修改的块保留原始 Markdown（data-pn-start/end 行号切片）；修改过的块由 DOM 序列化回 Markdown
 *  - 通过 PinkNote.onContentChange(markdown) 实时回传宿主自动保存；PinkNoteMD.command 供原生工具栏调用
 * 依赖 preview.js 已暴露的 window.PinkNoteMD.renderToString / renderInline
 */
(function () {
  'use strict';

  var uidSeq = 1;
  var suppress = 0;
  var savedRange = null;

  function isEditable() {
    return window.PINKNOTE_EDITABLE === true && (window.PINKNOTE_MODE || 'app') === 'app';
  }

  function rootEl() { return document.getElementById('content'); }

  function escHtml(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }

  function safeDecode(s) {
    try { return decodeURIComponent(s); } catch (e) { return s; }
  }

  function bridge(name) {
    try {
      if (window.PinkNote && typeof window.PinkNote[name] === 'function') {
        return window.PinkNote[name].apply(window.PinkNote, Array.prototype.slice.call(arguments, 1));
      }
    } catch (e) { /* ignore */ }
    return null;
  }

  function notice(msg) { bridge('onNotice', msg); }

  /* ================= DOM 结构辅助 ================= */

  function topBlocks(content) {
    var out = [];
    if (!content) return out;
    for (var i = 0; i < content.children.length; i++) {
      var el = content.children[i];
      if (el.classList && el.classList.contains('table-tools')) continue;
      out.push(el);
    }
    return out;
  }

  function topBlockOf(node) {
    var content = rootEl();
    if (!content) return null;
    var el = node && node.nodeType === 3 ? node.parentNode : node;
    while (el && el.parentNode && el.parentNode !== content) el = el.parentNode;
    if (!el || el.parentNode !== content) return null;
    if (el.classList && el.classList.contains('table-tools')) return null;
    return el;
  }

  function editableBlockOf(node) {
    var el = node && node.nodeType === 3 ? node.parentNode : node;
    if (!el || !el.closest) return null;
    var content = rootEl();
    var ed = el.closest('[contenteditable="true"]');
    if (!ed || !content || !content.contains(ed)) return null;
    return ed;
  }

  function lastEditableBlock() {
    var content = rootEl();
    if (!content) return null;
    var list = content.querySelectorAll('[contenteditable="true"]');
    if (list.length) return list[list.length - 1];
    return null;
  }

  function markDirty(node) {
    var top = topBlockOf(node);
    if (top) top._pnDirty = true;
    return top;
  }

  function protectInlines(root) {
    if (!root || !root.querySelectorAll) return;
    var nodes = root.querySelectorAll('img, .katex, .att-link, .remote-img, input.task-checkbox');
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      n.setAttribute('contenteditable', 'false');
      if (n.tagName === 'INPUT') n.removeAttribute('disabled');
    }
  }

  function isFigureOnly(el) {
    var txt = (el.textContent || '').replace(/[\s\u00a0\u200b]/g, '');
    if (txt) return false;
    return !!el.querySelector('img, .remote-img');
  }

  /* ================= 表格（可直接编辑 + 加减行列） ================= */

  function editableCell(tagName) {
    var el = document.createElement(tagName);
    el.setAttribute('contenteditable', 'true');
    el.setAttribute('spellcheck', 'false');
    return el;
  }

  function toolsHtml(index) {
    return '<span class="table-tools-label">表格 ' + (index + 1) + '</span>' +
      '<button type="button" class="tt-btn" data-act="add-row">＋行</button>' +
      '<button type="button" class="tt-btn" data-act="add-col">＋列</button>' +
      '<button type="button" class="tt-btn" data-act="del-row">－行</button>' +
      '<button type="button" class="tt-btn" data-act="del-col">－列</button>' +
      '<button type="button" class="tt-btn danger" data-act="del-table">删表</button>';
  }

  function wrapTable(table, content) {
    var wrap = document.createElement('div');
    wrap.className = 'table-wrap';
    table.parentNode.insertBefore(wrap, table);
    wrap.appendChild(table);
    var tools = document.createElement('div');
    tools.className = 'table-tools';
    tools.innerHTML = toolsHtml(0);
    wrap.parentNode.insertBefore(tools, wrap);
    return wrap;
  }

  function makeTablesEditable(root) {
    if (!root) return;
    var wraps = root.querySelectorAll('.table-wrap');
    for (var i = 0; i < wraps.length; i++) {
      var w = wraps[i];
      w.setAttribute('data-table-index', String(i));
      var t = w.querySelector('table');
      if (!t) continue;
      t.setAttribute('data-pn-index', String(i));
      t.classList.add('editable-table');
      var prev = w.previousElementSibling;
      if (!prev || !prev.classList || !prev.classList.contains('table-tools')) {
        var tools = document.createElement('div');
        tools.className = 'table-tools';
        tools.innerHTML = toolsHtml(i);
        w.parentNode.insertBefore(tools, w);
      } else {
        var lab = prev.querySelector('.table-tools-label');
        if (lab) lab.textContent = '表格 ' + (i + 1);
      }
      var cells = t.querySelectorAll('th, td');
      for (var c = 0; c < cells.length; c++) {
        cells[c].setAttribute('contenteditable', 'true');
        cells[c].setAttribute('spellcheck', 'false');
      }
    }
  }

  function removeTable(wrap) {
    if (!wrap) return;
    var tools = wrap.previousElementSibling;
    if (tools && tools.classList && tools.classList.contains('table-tools')) tools.remove();
    wrap.remove();
    makeTablesEditable(rootEl());
    updateEmptyClass();
    notifyChange();
  }

  function mutateTable(table, act) {
    var wrap = table && table.closest ? table.closest('.table-wrap') : null;
    if (!wrap) return;
    var trs = Array.prototype.slice.call(table.querySelectorAll('tr'));
    if (!trs.length) return;
    var cols = trs[0].querySelectorAll('th,td').length;
    if (act === 'add-row') {
      var tbody = table.querySelector('tbody');
      if (!tbody) { tbody = document.createElement('tbody'); table.appendChild(tbody); }
      var tr = document.createElement('tr');
      for (var i = 0; i < cols; i++) tr.appendChild(editableCell('td'));
      tbody.appendChild(tr);
    } else if (act === 'add-col') {
      if (cols >= 12) { notice('最多 12 列'); return; }
      trs.forEach(function (row, ri) {
        var cell = editableCell(ri === 0 ? 'th' : 'td');
        row.appendChild(cell);
      });
    } else if (act === 'del-row') {
      var bodyTrs = Array.prototype.slice.call(table.querySelectorAll('tbody tr'));
      if (bodyTrs.length > 0) {
        bodyTrs[bodyTrs.length - 1].remove();
      } else if (trs.length > 1) {
        trs[trs.length - 1].remove();
      }
      if (table.querySelectorAll('tr').length === 0) { removeTable(wrap); return; }
    } else if (act === 'del-col') {
      if (cols <= 1) { removeTable(wrap); return; }
      trs.forEach(function (row) {
        var cells = row.querySelectorAll('th,td');
        if (cells.length) cells[cells.length - 1].remove();
      });
    } else if (act === 'del-table') {
      removeTable(wrap);
      return;
    }
    wrap._pnDirty = true;
    notifyChange();
  }

  function findEditableTable(target) {
    var el = target;
    while (el && el !== document) {
      if (el.classList && el.classList.contains('editable-table')) return el;
      el = el.parentNode;
    }
    return null;
  }

  /* ================= 构建可编辑 DOM ================= */

  function prepareTopBase(el, raw, uid) {
    el.setAttribute('data-pn-uid', uid);
    el._pnRaw = raw == null ? undefined : raw;
    el._pnDirty = false;
    var tag = el.tagName;
    if (tag === 'TABLE') return el;
    if ((tag === 'P' || /^H[1-6]$/.test(tag)) && !isFigureOnly(el)) {
      el.setAttribute('contenteditable', 'true');
      el.setAttribute('spellcheck', 'false');
    } else if (tag === 'BLOCKQUOTE') {
      var kids = el.children;
      for (var i = 0; i < kids.length; i++) {
        if (kids[i].tagName === 'P' || /^H[1-6]$/.test(kids[i].tagName)) {
          kids[i].setAttribute('contenteditable', 'true');
          kids[i].setAttribute('spellcheck', 'false');
        }
      }
    } else if (tag === 'UL' || tag === 'OL') {
      var lis = el.querySelectorAll('li');
      for (var k = 0; k < lis.length; k++) {
        lis[k].setAttribute('contenteditable', 'true');
        lis[k].setAttribute('spellcheck', 'false');
      }
    }
    protectInlines(el);
    return el;
  }

  function enhanceLinks(root) {
    if (!root || !root.querySelectorAll) return;
    var links = root.querySelectorAll('a');
    for (var i = 0; i < links.length; i++) {
      var a = links[i];
      var href = a.getAttribute('href') || '';
      if (/^attachment:/i.test(href)) {
        a.className = 'att-link';
        a.setAttribute('data-att', href.slice('attachment:'.length));
      }
      a.classList.add('md-link');
      a.setAttribute('contenteditable', 'false');
    }
  }

  function prepareAll(content, source) {
    suppress++;
    var lines = String(source || '').replace(/\r\n?/g, '\n').split('\n');
    var kids = Array.prototype.slice.call(content.children);
    for (var i = 0; i < kids.length; i++) {
      var el = kids[i];
      if (el.classList.contains('table-tools')) continue;
      var s = el.getAttribute('data-pn-start');
      var e = el.getAttribute('data-pn-end');
      var raw = (s !== null && e !== null && s !== '' && e !== '') ? lines.slice(parseInt(s, 10), parseInt(e, 10)).join('\n') : null;
      var uid = 'b' + (uidSeq++);
      if (el.tagName === 'TABLE') {
        prepareTopBase(el, raw, uid);
        var wrap = wrapTable(el, content);
        wrap.setAttribute('data-pn-uid', uid);
        wrap._pnRaw = raw;
        wrap._pnDirty = false;
        el.removeAttribute('data-pn-uid');
      } else {
        prepareTopBase(el, raw, uid);
      }
    }
    enhanceLinks(content);
    makeTablesEditable(content);
    suppress--;
  }

  function updateEmptyClass() {
    var content = rootEl();
    if (!content) return;
    var empty = (content.textContent || '').replace(/[\s\u00a0\u200b]/g, '') === '' &&
      !content.querySelector('img, .remote-img, .table-wrap, .code-block, .math-block, hr');
    if (empty) content.classList.add('pn-empty'); else content.classList.remove('pn-empty');
  }

  function notifyChange() {
    if (suppress > 0 || !isEditable()) return;
    updateEmptyClass();
    bridge('onContentChange', serializeDocument());
  }

  function richRender(container, markdown) {
    if (!container || !window.PinkNoteMD) return;
    suppress++;
    savedRange = null;
    container.innerHTML = window.PinkNoteMD.renderToString(markdown || '');
    container.classList.add('pn-editable');
    prepareAll(container, String(markdown || ''));
    updateEmptyClass();
    suppress--;
  }

  /* ================= Markdown 序列化 ================= */

  function escapeMdText(s) {
    s = String(s == null ? '' : s).replace(/\u00a0/g, ' ').replace(/\u200b/g, '');
    s = s.replace(/\\/g, '\\\\').replace(/([*_`\[\]$])/g, '\\$1');
    s = s.replace(/^([ \t]*)([#>+-])(?=\s)/, function (_, sp, ch) { return sp + '\\' + ch; });
    s = s.replace(/^([ \t]*)(\d+)\.(?=\s)/, '$1$2\\.');
    s = s.replace(/^([ \t]*)(=+|-+)(?=\s*$)/, function (_, sp, ch) { return sp + '\\' + ch; });
    return s;
  }

  function inlineChildren(node) {
    var out = '';
    for (var c = node.firstChild; c; c = c.nextSibling) out += inlineMd(c);
    return out;
  }

  function wrapInlineMd(node, marker) {
    var inner = inlineChildren(node);
    var m = /^(\s*)([\s\S]*?)(\s*)$/.exec(inner);
    if (!m || !m[2]) return inner;
    return m[1] + marker + m[2] + marker + m[3];
  }

  function inlineMd(node) {
    if (!node) return '';
    if (node.nodeType === 3) return escapeMdText(node.nodeValue || '');
    if (node.nodeType !== 1) return '';
    var tag = node.tagName;
    if (tag === 'BR') return '\n';
    if (tag === 'INPUT' || tag === 'SCRIPT' || tag === 'STYLE') return '';
    if (node.classList && node.classList.contains('katex')) {
      var ann = node.querySelector('annotation');
      return ann ? '$' + ann.textContent + '$' : '';
    }
    if (tag === 'IMG') {
      var src = node.getAttribute('data-pn-src') || node.getAttribute('src') || '';
      if (/^\/media\/images\//.test(src)) src = safeDecode(src.slice('/media/images/'.length));
      else if (/^\/sticker\//.test(src)) src = 'sticker:' + safeDecode(src.slice('/sticker/'.length)).replace(/\.png$/i, '');
      var alt = node.getAttribute('data-pn-alt');
      if (alt === null || alt === undefined) alt = node.getAttribute('alt') || '图片';
      var title = node.getAttribute('data-pn-title') || '';
      return '![' + String(alt).replace(/[\[\]]/g, '') + '](' + src + (title ? ' "' + String(title).replace(/"/g, "'") + '"' : '') + ')';
    }
    if (node.classList && node.classList.contains('remote-img')) {
      var rsrc = node.getAttribute('data-pn-src');
      if (rsrc) {
        var ralt = node.getAttribute('data-pn-alt') || '图片';
        var rtitle = node.getAttribute('data-pn-title') || '';
        return '![' + String(ralt).replace(/[\[\]]/g, '') + '](' + rsrc + (rtitle ? ' "' + String(rtitle).replace(/"/g, "'") + '"' : '') + ')';
      }
      return escapeMdText(node.textContent || '');
    }
    if (tag === 'STRONG' || tag === 'B') return wrapInlineMd(node, '**');
    if (tag === 'EM' || tag === 'I') return wrapInlineMd(node, '*');
    if (tag === 'S' || tag === 'DEL' || tag === 'STRIKE') return wrapInlineMd(node, '~~');
    if (tag === 'CODE') {
      var t = (node.textContent || '').replace(/\u200b/g, '');
      if (!t) return '';
      var ticks = t.indexOf('`') >= 0 ? '``' : '`';
      var pad = ticks.length > 1 && (t.charAt(0) === '`' || t.charAt(t.length - 1) === '`') ? ' ' : '';
      return ticks + pad + t.replace(/\n/g, ' ') + pad + ticks;
    }
    if (tag === 'A') {
      var href = node.getAttribute('href') || '';
      var txt = inlineChildren(node).trim();
      if (!href) return txt;
      return '[' + txt + '](' + href + ')';
    }
    if (tag === 'UL' || tag === 'OL') return '';
    var inner = inlineChildren(node);
    if (tag === 'DIV' || tag === 'P') return '\n' + inner;
    return inner;
  }

  function normalizeLines(s) {
    var lines = String(s == null ? '' : s).replace(/\u00a0/g, ' ').split('\n').map(function (l) { return l.replace(/[ \t]+$/, ''); });
    while (lines.length && lines[0].trim() === '') lines.shift();
    while (lines.length && lines[lines.length - 1].trim() === '') lines.pop();
    return lines;
  }

  function serializeParagraph(el) {
    var lines = normalizeLines(inlineMd(el));
    if (!lines.length) return '';
    return lines.join('  \n').trim();
  }

  function directChildrenByTag(li, tagName) {
    var out = [];
    for (var i = 0; i < li.children.length; i++) {
      if (li.children[i].tagName === tagName) out.push(li.children[i]);
    }
    return out;
  }

  function directTaskInput(li) {
    for (var i = 0; i < li.children.length; i++) {
      var ch = li.children[i];
      if (ch.tagName === 'INPUT' && ch.classList && ch.classList.contains('task-checkbox')) return ch;
    }
    return null;
  }

  function serializeList(list) {
    var ordered = list.tagName === 'OL';
    var start = parseInt(list.getAttribute('start') || '1', 10);
    if (isNaN(start)) start = 1;
    var items = directChildrenByTag(list, 'LI');
    var out = [];
    for (var i = 0; i < items.length; i++) {
      var li = items[i];
      var taskInput = directTaskInput(li);
      var isTask = li.classList.contains('task-item') || !!taskInput;
      var checked = isTask && (li.classList.contains('task-done') || (taskInput && taskInput.checked));
      var marker = ordered ? (start + i) + '. ' : '- ';
      if (isTask) marker = checked ? '- [x] ' : '- [ ] ';
      var lines = normalizeLines(inlineMd(li));
      if (!lines.length) lines = [''];
      var indent = '';
      for (var sp = 0; sp < marker.length; sp++) indent += ' ';
      var itemStr = marker + lines[0].trim();
      for (var k = 1; k < lines.length; k++) {
        itemStr += '\n' + (lines[k].trim() === '' ? '' : indent + lines[k].trim());
      }
      var nested = directChildrenByTag(li, 'UL').concat(directChildrenByTag(li, 'OL'));
      for (var n = 0; n < nested.length; n++) {
        var nmd = serializeList(nested[n]);
        if (!nmd) continue;
        var nlines = nmd.split('\n').map(function (nl) { return '    ' + nl; }).join('\n');
        itemStr += '\n' + nlines;
      }
      out.push(itemStr);
    }
    return out.join('\n');
  }

  function serializeTable(table) {
    var trs = Array.prototype.slice.call(table.querySelectorAll('tr'));
    if (!trs.length) return '';
    var headerCells = Array.prototype.slice.call(trs[0].querySelectorAll('th,td'));
    if (!headerCells.length) return '';
    var cols = headerCells.length;
    function cellMd(cell) {
      var t = inlineMd(cell);
      t = t.replace(/\n+/g, '<br>');
      // 未转义的竖线需要转义，避免破坏表格列
      t = t.replace(/(^|[^\\])\|/g, '$1\\|');
      t = t.replace(/[ \t]+/g, ' ').replace(/^\s+|\s+$/g, '');
      return t;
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
    var lines = [];
    lines.push('| ' + headerCells.map(function (c) { return cellMd(c) || ' '; }).join(' | ') + ' |');
    lines.push('| ' + headerCells.map(function (c) { return cellAlign(c); }).join(' | ') + ' |');
    for (var r = 1; r < trs.length; r++) {
      var cells = Array.prototype.slice.call(trs[r].querySelectorAll('th,td'));
      if (!cells.length) continue;
      var rowOut = [];
      for (var c = 0; c < cols; c++) rowOut.push(cells[c] ? (cellMd(cells[c]) || ' ') : ' ');
      lines.push('| ' + rowOut.join(' | ') + ' |');
    }
    return lines.join('\n');
  }

  function serializeChildren(parent) {
    var out = [];
    for (var i = 0; i < parent.children.length; i++) {
      var md = serializeBlock(parent.children[i]);
      if (md != null && String(md).replace(/\s/g, '') !== '') out.push(String(md).replace(/^\n+|\n+$/g, ''));
    }
    return out.join('\n\n');
  }

  function serializeBlock(el) {
    if (!el || el.nodeType !== 1) return '';
    var tag = el.tagName;
    if (el.classList && el.classList.contains('table-tools')) return '';
    if (/^H([1-6])$/.test(tag)) {
      var lvl = parseInt(tag.charAt(1), 10);
      var ht = inlineMd(el).replace(/\n+/g, ' ').replace(/\s+/g, ' ').trim();
      if (!ht) return '';
      var hashes = '';
      for (var h = 0; h < lvl; h++) hashes += '#';
      return hashes + ' ' + ht;
    }
    if (tag === 'P') return serializeParagraph(el);
    if (tag === 'BLOCKQUOTE') {
      var inner = serializeChildren(el);
      if (!inner) return '';
      return inner.split('\n').map(function (l) { return l.length ? '> ' + l : '>'; }).join('\n');
    }
    if (tag === 'UL' || tag === 'OL') return serializeList(el);
    if (tag === 'HR') return '---';
    if (el.classList && el.classList.contains('code-block')) {
      var langEl = el.querySelector('.code-lang');
      var lang = (langEl ? (langEl.textContent || '') : '').trim();
      if (lang === 'text') lang = '';
      var codeEl = el.querySelector('pre code') || el.querySelector('code');
      var code = codeEl ? (codeEl.textContent || '') : '';
      code = code.replace(/\u200b/g, '').replace(/\n$/, '');
      var fence = '```';
      while (code.indexOf(fence) >= 0) fence += '`';
      return fence + lang + '\n' + code + '\n' + fence;
    }
    if (el.classList && el.classList.contains('math-block')) {
      var ann = el.querySelector('annotation');
      var tex = ann ? (ann.textContent || '') : (el.textContent || '');
      return '$$\n' + tex.trim() + '\n$$';
    }
    if (el.classList && el.classList.contains('table-wrap')) {
      var tbl = el.querySelector('table');
      return tbl ? serializeTable(tbl) : '';
    }
    if (tag === 'DIV' || tag === 'SECTION') return serializeChildren(el);
    return inlineMd(el).trim();
  }

  function serializeDocument() {
    var content = rootEl();
    if (!content) return '';
    var parts = [];
    var blocks = topBlocks(content);
    for (var i = 0; i < blocks.length; i++) {
      var el = blocks[i];
      var md;
      if (el._pnDirty || el._pnRaw === undefined) md = serializeBlock(el);
      else md = el._pnRaw;
      md = String(md == null ? '' : md).replace(/^\n+|\n+$/g, '');
      if (md.replace(/\s/g, '') === '') continue;
      parts.push(md);
    }
    return parts.join('\n\n') + (parts.length ? '\n' : '');
  }

  /* ================= 插入 / 替换 ================= */

  function prepareNewNode(n, md) {
    var uid = 'b' + (uidSeq++);
    prepareTopBase(n, md, uid);
    return { node: n, uid: uid };
  }

  function insertNodesBlock(content, nodes, md, anchor) {
    var ref = null;
    if (anchor && anchor.parentNode === content) {
      ref = anchor.nextSibling;
      while (ref && ref.nodeType === 1 && ref.classList && ref.classList.contains('table-tools')) ref = ref.nextSibling;
    }
    var inserted = [];
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      var isTable = n.tagName === 'TABLE';
      content.insertBefore(n, ref);
      if (isTable) {
        var prep = prepareNewNode(n, md);
        var wrap = wrapTable(n, content);
        wrap.setAttribute('data-pn-uid', prep.uid);
        wrap._pnRaw = md;
        wrap._pnDirty = false;
        n.removeAttribute('data-pn-uid');
        inserted.push(wrap);
      } else {
        prepareTopBase(n, md, 'b' + (uidSeq++));
        inserted.push(n);
      }
    }
    enhanceLinks(content);
    makeTablesEditable(content);
    updateEmptyClass();
    return inserted;
  }

  function insertMarkdown(md, inline) {
    if (!isEditable()) return;
    var content = rootEl();
    if (!content || !window.PinkNoteMD) return;
    md = String(md == null ? '' : md);
    if (!md) return;
    suppress++;
    try {
      if (inline) {
        var range = activeRange();
        var block = range ? editableBlockOf(range.startContainer) : null;
        if (!block) {
          var p = document.createElement('p');
          p.setAttribute('contenteditable', 'true');
          content.appendChild(p);
          block = p;
          range = document.createRange();
          range.setStart(p, 0);
          range.collapse(true);
          focusBlockWithRange(p, range);
        }
        if (block.tagName === 'TD' || block.tagName === 'TH') {
          block = block; // 允许插入到单元格文字中
        }
        try { block.focus(); } catch (e0) {}
        var sel = window.getSelection();
        if (range) { sel.removeAllRanges(); sel.addRange(range); }
        var tmp = document.createElement('div');
        tmp.innerHTML = window.PinkNoteMD.renderInline(md);
        var frag = document.createDocumentFragment();
        var last = null;
        while (tmp.firstChild) { last = tmp.firstChild; frag.appendChild(tmp.firstChild); }
        range.deleteContents();
        range.insertNode(frag);
        if (last) {
          var r2 = document.createRange();
          r2.setStartAfter(last);
          r2.collapse(true);
          sel.removeAllRanges();
          sel.addRange(r2);
          savedRange = r2.cloneRange();
        }
        protectInlines(block);
        markDirty(block);
        suppress--;
        notifyChange();
        return;
      }
      // 块级插入
      var tmpB = document.createElement('div');
      tmpB.innerHTML = window.PinkNoteMD.renderToString(md);
      var nodes = Array.prototype.slice.call(tmpB.children);
      if (!nodes.length) { suppress--; return; }
      var activeRange0 = activeRange();
      var b0 = activeRange0 ? editableBlockOf(activeRange0.startContainer) : null;
      var anchor = null;
      if (b0 && b0.tagName !== 'TD' && b0.tagName !== 'TH') anchor = topBlockOf(b0);
      if (!anchor) {
        var all = topBlocks(content);
        if (all.length) anchor = all[all.length - 1];
      }
      var inserted = insertNodesBlock(content, nodes, md, anchor);
      if (inserted.length) {
        try { inserted[inserted.length - 1].scrollIntoView({ block: 'nearest' }); } catch (e1) {}
      }
      suppress--;
      notifyChange();
    } catch (e) {
      suppress--;
    }
  }

  function replaceBlock(uid, md) {
    if (!isEditable()) return;
    var content = rootEl();
    if (!content || !uid || !window.PinkNoteMD) return;
    var old = content.querySelector('[data-pn-uid="' + uid + '"]');
    if (!old) return;
    md = String(md == null ? '' : md);
    suppress++;
    try {
      var prevTools = old.previousElementSibling;
      var hadTools = old.classList.contains('table-wrap') && prevTools && prevTools.classList && prevTools.classList.contains('table-tools');
      if (hadTools) prevTools.remove();
      var tmp = document.createElement('div');
      tmp.innerHTML = window.PinkNoteMD.renderToString(md);
      var nodes = Array.prototype.slice.call(tmp.children);
      var ref = old;
      for (var i = 0; i < nodes.length; i++) {
        var n = nodes[i];
        var isTable = n.tagName === 'TABLE';
        content.insertBefore(n, ref);
        if (isTable) {
          var prep = prepareNewNode(n, md);
          var wrap = wrapTable(n, content);
          wrap.setAttribute('data-pn-uid', prep.uid);
          wrap._pnRaw = md;
          wrap._pnDirty = false;
          n.removeAttribute('data-pn-uid');
        } else {
          prepareTopBase(n, md, 'b' + (uidSeq++));
        }
      }
      old.remove();
      enhanceLinks(content);
      makeTablesEditable(content);
      updateEmptyClass();
      suppress--;
      notifyChange();
    } catch (e) {
      suppress--;
    }
  }

  /* ================= 选区 / 光标 ================= */

  document.addEventListener('selectionchange', function () {
    if (!isEditable()) return;
    try {
      var sel = window.getSelection();
      if (!sel || !sel.rangeCount) return;
      var r = sel.getRangeAt(0);
      var content = rootEl();
      if (!content || !content.contains(r.startContainer)) return;
      savedRange = r.cloneRange();
    } catch (e) { /* ignore */ }
  }, true);

  function activeRange() {
    var content = rootEl();
    if (!content) return null;
    try {
      var sel = window.getSelection();
      if (sel && sel.rangeCount) {
        var r = sel.getRangeAt(0);
        if (content.contains(r.startContainer) && content.contains(r.endContainer)) return r;
      }
      if (savedRange && content.contains(savedRange.startContainer) && content.contains(savedRange.endContainer)) {
        sel.removeAllRanges();
        sel.addRange(savedRange);
        return window.getSelection().getRangeAt(0);
      }
    } catch (e) { /* ignore */ }
    return null;
  }

  function focusBlockWithRange(block, range) {
    try { block.focus(); } catch (e) {}
    try {
      var sel = window.getSelection();
      sel.removeAllRanges();
      sel.addRange(range);
      savedRange = range.cloneRange();
    } catch (e2) {}
  }

  function focusEnd(el) {
    if (!el) return;
    try {
      el.focus();
      var r = document.createRange();
      r.selectNodeContents(el);
      r.collapse(false);
      var sel = window.getSelection();
      sel.removeAllRanges();
      sel.addRange(r);
      savedRange = r.cloneRange();
    } catch (e) {}
  }

  function focusStart(el) {
    if (!el) return;
    try {
      el.focus();
      var r = document.createRange();
      r.setStart(el, 0);
      r.collapse(true);
      var sel = window.getSelection();
      sel.removeAllRanges();
      sel.addRange(r);
      savedRange = r.cloneRange();
    } catch (e) {}
  }

  function focusAtEndOrCreate() {
    var content = rootEl();
    if (!content) return;
    var last = lastEditableBlock();
    if (last) { focusEnd(last); return; }
    var p = document.createElement('p');
    p.setAttribute('contenteditable', 'true');
    p.setAttribute('spellcheck', 'false');
    content.appendChild(p);
    markDirty(p);
    focusStart(p);
    updateEmptyClass();
  }

  /* ================= 工具栏命令 ================= */

  function applyHeading(level) {
    var content = rootEl();
    if (!content) return;
    var range = activeRange();
    var block = range ? editableBlockOf(range.startContainer) : null;
    if (!block) {
      if (level === 0) {
        var last = lastEditableBlock();
        if (last) { focusEnd(last); return; }
      }
      var tagName = level > 0 ? 'H' + level : 'P';
      var elNew = document.createElement(tagName);
      elNew.setAttribute('contenteditable', 'true');
      elNew.setAttribute('spellcheck', 'false');
      elNew.appendChild(document.createElement('br'));
      content.appendChild(elNew);
      markDirty(elNew);
      focusStart(elNew);
      notifyChange();
      return;
    }
    if (block.tagName === 'TD' || block.tagName === 'TH') { notice('表格单元格里不能设置标题'); return; }
    if (block.tagName === 'LI') { notice('列表项请先取消列表，再设置标题'); return; }
    var cur = 0;
    var m = /^H([1-6])$/.exec(block.tagName);
    if (m) cur = parseInt(m[1], 10);
    var target = (level > 0 && cur === level) ? 0 : level;
    var newTag = target > 0 ? 'H' + target : 'P';
    if (newTag === block.tagName) { focusEnd(block); return; }
    var el = document.createElement(newTag);
    el.setAttribute('contenteditable', 'true');
    el.setAttribute('spellcheck', 'false');
    while (block.firstChild) el.appendChild(block.firstChild);
    if (!el.firstChild) el.appendChild(document.createElement('br'));
    block.parentNode.replaceChild(el, block);
    protectInlines(el);
    markDirty(el);
    focusEnd(el);
    notifyChange();
  }

  function applyInline(kind) {
    var range = activeRange();
    var block = range ? editableBlockOf(range.startContainer) : null;
    if (!block || !range) { notice('请先点按正文要编辑的位置，或选中一段文字'); return; }
    var collapsed = range.collapsed;
    if (kind === 'bold' || kind === 'italic' || kind === 'strike') {
      if (collapsed) { notice('请先选中一段文字再套用格式'); return; }
      var tagName = kind === 'bold' ? 'strong' : (kind === 'italic' ? 'em' : 's');
      var group = kind === 'bold' ? ['STRONG', 'B'] : (kind === 'italic' ? ['EM', 'I'] : ['S', 'DEL', 'STRIKE']);
      toggleSemantic(block, range, tagName, group);
      return;
    } else if (kind === 'code') {
      var codeAnc = null;
      var startEl = range.startContainer.nodeType === 3 ? range.startContainer.parentNode : range.startContainer;
      if (startEl && startEl.closest) codeAnc = startEl.closest('code');
      if (codeAnc && block.contains(codeAnc) && !collapsed) {
        var parent = codeAnc.parentNode;
        while (codeAnc.firstChild) parent.insertBefore(codeAnc.firstChild, codeAnc);
        parent.removeChild(codeAnc);
        parent.normalize();
      } else {
        if (collapsed) { notice('请先选中一段文字再套用行内代码'); return; }
        var txt = range.toString();
        if (!txt) { notice('请先选中一段文字'); return; }
        try {
          var codeEl = document.createElement('code');
          codeEl.textContent = txt;
          range.deleteContents();
          range.insertNode(codeEl);
          var r2 = document.createRange();
          r2.selectNodeContents(codeEl);
          var sel2 = window.getSelection();
          sel2.removeAllRanges();
          sel2.addRange(r2);
          savedRange = r2.cloneRange();
          protectInlines(block);
        } catch (e2) { return; }
      }
    } else {
      return;
    }
    markDirty(block);
    notifyChange();
  }

  /** 手工语义标签包裹 / 取消：避免 execCommand 在不同 WebView 版本里生成 span style（尤其中文标题内加粗会被反向取消）。 */
  function toggleSemantic(block, range, tagName, group) {
    var node = range.commonAncestorContainer;
    var el = node && node.nodeType === 3 ? node.parentNode : node;
    var anc = null;
    while (el && el !== block && el !== block.parentNode) {
      if (el.nodeType === 1 && group.indexOf(el.tagName) >= 0) { anc = el; break; }
      el = el.parentNode;
    }
    if (anc && block.contains(anc)) {
      var parent = anc.parentNode;
      while (anc.firstChild) parent.insertBefore(anc.firstChild, anc);
      parent.removeChild(anc);
      parent.normalize();
      try {
        var r0 = document.createRange();
        r0.selectNodeContents(block);
        var s0 = window.getSelection();
        block.focus();
        s0.removeAllRanges();
        s0.addRange(r0);
        savedRange = r0.cloneRange();
      } catch (e0) {}
      markDirty(block);
      notifyChange();
      return;
    }
    if (range.collapsed) { notice('请先选中一段文字再套用格式'); return; }
    try {
      var frag = range.extractContents();
      var wrap = document.createElement(tagName);
      wrap.appendChild(frag);
      // 去掉新包裹内部的同组残留标签，避免产生 ****嵌套****
      var nested = wrap.querySelectorAll(group.join(','));
      for (var i = 0; i < nested.length; i++) {
        var n = nested[i];
        if (!n.parentNode) continue;
        var p = n.parentNode;
        while (n.firstChild) p.insertBefore(n.firstChild, n);
        p.removeChild(n);
      }
      range.insertNode(wrap);
      var r2 = document.createRange();
      r2.selectNodeContents(wrap);
      block.focus();
      var sel = window.getSelection();
      sel.removeAllRanges();
      sel.addRange(r2);
      savedRange = r2.cloneRange();
      markDirty(block);
      notifyChange();
    } catch (e) {}
  }

  function applyQuote(block, top) {
    if (block.tagName === 'TD' || block.tagName === 'TH') { notice('表格单元格内不支持该操作'); return; }
    if (top.tagName === 'BLOCKQUOTE') {
      var parent = top.parentNode;
      while (top.firstChild) parent.insertBefore(top.firstChild, top);
      parent.removeChild(top);
      var blocks = topBlocks(rootEl());
      blocks.forEach(function (b) { b._pnDirty = true; });
      notifyChange();
      return;
    }
    if (block.tagName === 'P' && top === block) {
      var bq = document.createElement('blockquote');
      var p = document.createElement('p');
      p.setAttribute('contenteditable', 'true');
      p.setAttribute('spellcheck', 'false');
      while (block.firstChild) p.appendChild(block.firstChild);
      if (!p.firstChild) p.appendChild(document.createElement('br'));
      bq.appendChild(p);
      block.parentNode.replaceChild(bq, block);
      bq._pnDirty = true;
      focusEnd(p);
      notifyChange();
      return;
    }
    notice('请把光标放在普通段落中再套用引用');
  }

  function makeTaskItem(li) {
    li.className = (li.className || '').replace(/\btask-item\b|\btask-done\b/g, '').trim();
    li.classList.add('task-item');
    var input = document.createElement('input');
    input.setAttribute('type', 'checkbox');
    input.setAttribute('class', 'task-checkbox');
    input.setAttribute('contenteditable', 'false');
    li.insertBefore(input, li.firstChild);
    li.insertBefore(document.createTextNode(' '), input.nextSibling);
  }

  function applyList(kind, block, top) {
    if (block.tagName === 'TD' || block.tagName === 'TH') { notice('表格单元格内不支持该操作'); return; }
    if (block.tagName === 'LI') {
      var li = block;
      var parentList = li.parentNode;
      if (kind === 'task') {
        var existing = directTaskInput(li);
        if (existing || li.classList.contains('task-item')) {
          li.classList.remove('task-item', 'task-done');
          if (existing) existing.remove();
        } else {
          makeTaskItem(li);
        }
        li._pnDirty = true;
        if (top) top._pnDirty = true;
        notifyChange();
        return;
      }
      var targetTag = kind === 'ol' ? 'OL' : 'UL';
      if (parentList.tagName === targetTag) { notice('已经是' + (kind === 'ol' ? '有序列表' : '无序列表')); return; }
      var newList = document.createElement(targetTag);
      if (parentList.tagName === 'OL') {
        var st = parentList.getAttribute('start');
        if (st) newList.setAttribute('start', st);
      }
      while (parentList.firstChild) newList.appendChild(parentList.firstChild);
      parentList.parentNode.replaceChild(newList, parentList);
      markDirty(newList);
      protectInlines(newList);
      notifyChange();
      return;
    }
    if (block.tagName === 'P' || /^H[1-6]$/.test(block.tagName)) {
      var tag = kind === 'ol' ? 'OL' : 'UL';
      var list = document.createElement(tag);
      var item = document.createElement('li');
      item.setAttribute('contenteditable', 'true');
      item.setAttribute('spellcheck', 'false');
      while (block.firstChild) item.appendChild(block.firstChild);
      if (!item.firstChild) item.appendChild(document.createElement('br'));
      list.appendChild(item);
      if (kind === 'task') {
        list.className = 'contains-task-list';
        makeTaskItem(item);
      }
      block.parentNode.replaceChild(list, block);
      protectInlines(list);
      markDirty(list);
      markDirty(item);
      focusEnd(item);
      notifyChange();
      return;
    }
    notice('请把光标放在普通段落或列表项中');
  }

  function applyBlock(kind) {
    var range = activeRange();
    var block = range ? editableBlockOf(range.startContainer) : null;
    if (!block) { notice('请先点按正文要编辑的位置'); return; }
    var top = topBlockOf(block);
    if (!top) return;
    if (kind === 'hr') {
      var hr = document.createElement('hr');
      top.parentNode.insertBefore(hr, top.nextSibling);
      hr._pnDirty = true;
      notifyChange();
      return;
    }
    if (kind === 'quote') { applyQuote(block, top); return; }
    if (kind === 'ul' || kind === 'ol' || kind === 'task') { applyList(kind, block, top); return; }
  }

  function applyLink(url) {
    var range = activeRange();
    var block = range ? editableBlockOf(range.startContainer) : null;
    if (!block || !range || range.collapsed) { notice('请先选中要添加链接的文字'); return; }
    if (!/^(https?:|mailto:)/i.test(url)) { notice('链接需要以 https://、http:// 或 mailto: 开头'); return; }
    try {
      block.focus();
      var sel = window.getSelection();
      sel.removeAllRanges();
      sel.addRange(range);
      document.execCommand('createLink', false, url);
    } catch (e) {}
    markDirty(block);
    notifyChange();
  }

  function insertText(text) {
    if (!isEditable()) return;
    text = String(text == null ? '' : text);
    var range = activeRange();
    var block = range ? editableBlockOf(range.startContainer) : null;
    if (!block) {
      focusAtEndOrCreate();
      range = activeRange();
      block = range ? editableBlockOf(range.startContainer) : null;
    }
    if (!block || !range) return;
    try {
      block.focus();
      var sel = window.getSelection();
      sel.removeAllRanges();
      sel.addRange(range);
      if (!document.execCommand('insertText', false, text)) {
        range.deleteContents();
        range.insertNode(document.createTextNode(text));
      }
    } catch (e) {}
    markDirty(block);
    notifyChange();
  }

  function command(action, arg) {
    if (!isEditable()) return;
    arg = arg == null ? '' : String(arg);
    if (action === 'focus') { focusAtEndOrCreate(); return; }
    if (action === 'heading') { applyHeading(parseInt(arg, 10) || 0); return; }
    if (action === 'inline') { applyInline(arg); return; }
    if (action === 'block') { applyBlock(arg); return; }
    if (action === 'link') { applyLink(arg); return; }
    if (action === 'insertText') { insertText(arg); return; }
  }

  /* ================= 回车 / 退格 / 粘贴 ================= */

  function splitBlockOnEnter(block) {
    var range = activeRange();
    if (!range || !block.contains(range.startContainer)) {
      range = document.createRange();
      range.selectNodeContents(block);
      range.collapse(false);
    }
    var tag = block.tagName;
    var isLi = tag === 'LI';
    var newEl;
    if (isLi) {
      newEl = document.createElement('li');
    } else if (/^H[1-6]$/.test(tag)) {
      newEl = document.createElement('p');
    } else {
      newEl = document.createElement('p');
    }
    newEl.setAttribute('contenteditable', 'true');
    newEl.setAttribute('spellcheck', 'false');
    range.deleteContents();
    var after = document.createRange();
    try {
      after.setStart(range.endContainer, range.endOffset);
      after.setEnd(block, block.childNodes.length);
    } catch (e) { after.setStart(block, block.childNodes.length); after.collapse(true); }
    var frag = after.extractContents();
    // 列表项里的嵌套列表留在原列表项，不搬进新项
    if (isLi) {
      var stray = [];
      for (var i = 0; i < frag.childNodes.length; i++) {
        var fc = frag.childNodes[i];
        if (fc.nodeType === 1 && (fc.tagName === 'UL' || fc.tagName === 'OL')) stray.push(fc);
      }
      stray.forEach(function (s) { block.appendChild(s); });
    }
    newEl.appendChild(frag);
    if (!newEl.textContent && !newEl.querySelector('img, .katex, .remote-img')) {
      newEl.appendChild(document.createElement('br'));
    }
    block.parentNode.insertBefore(newEl, block.nextSibling);
    protectInlines(newEl);
    markDirty(block);
    markDirty(newEl);
    focusStart(newEl);
    notifyChange();
  }

  function handleEmptyBackspace(block) {
    if (block.tagName === 'TD' || block.tagName === 'TH') return false;
    var txt = (block.textContent || '').replace(/[\s\u00a0\u200b]/g, '');
    if (txt || block.querySelector('img, .remote-img, .katex, input.task-checkbox')) return false;
    var parent = block.parentNode;
    if (block.tagName === 'LI') {
      var list = parent;
      block.remove();
      if (!list.querySelector('li')) {
        if (list.parentNode) list.parentNode.removeChild(list);
      }
      makeTablesEditable(rootEl());
      notifyChange();
      var prev = lastEditableBlock();
      if (prev) focusEnd(prev);
      return true;
    }
    var prevEd = null;
    var all = rootEl().querySelectorAll('[contenteditable="true"]');
    for (var i = 0; i < all.length; i++) {
      if (all[i] === block) { prevEd = i > 0 ? all[i - 1] : null; break; }
    }
    block.remove();
    if (parent.tagName === 'BLOCKQUOTE' && !parent.querySelector('[contenteditable="true"]')) parent.remove();
    markDirty(rootEl());
    notifyChange();
    if (prevEd) focusEnd(prevEd);
    return true;
  }

  document.addEventListener('keydown', function (e) {
    if (!isEditable()) return;
    var content = rootEl();
    if (!content || !content.contains(e.target)) return;
    var block = editableBlockOf(e.target);
    if (!block) return;
    if (e.key === 'Enter' && !e.isComposing) {
      if (e.shiftKey) {
        e.preventDefault();
        try { document.execCommand('insertLineBreak', false, null); } catch (err) {}
        markDirty(block);
        notifyChange();
        return;
      }
      if (block.tagName === 'TD' || block.tagName === 'TH') return; // 单元格默认换行
      e.preventDefault();
      splitBlockOnEnter(block);
      return;
    }
    if (e.key === 'Backspace' && !e.isComposing) {
      var r = activeRange();
      if (r && r.collapsed && handleEmptyBackspace(block)) e.preventDefault();
    }
  }, true);

  document.addEventListener('paste', function (e) {
    if (!isEditable()) return;
    var content = rootEl();
    if (!content || !content.contains(e.target)) return;
    var cd = e.clipboardData || window.clipboardData;
    if (!cd) return;
    var text = cd.getData('text/plain') || '';
    e.preventDefault();
    insertText(text.replace(/\r\n?/g, '\n'));
  }, true);

  /* ================= 事件委托 ================= */

  document.addEventListener('input', function (e) {
    if (!isEditable()) return;
    var content = rootEl();
    if (!content || !content.contains(e.target)) return;
    var tbl = findEditableTable(e.target);
    if (tbl) {
      var w = tbl.closest('.table-wrap');
      if (w) w._pnDirty = true;
      notifyChange();
      return;
    }
    var block = editableBlockOf(e.target);
    if (!block) return;
    markDirty(block);
    notifyChange();
  }, true);

  document.addEventListener('change', function (e) {
    if (!isEditable()) return;
    var t = e.target;
    if (!t || t.tagName !== 'INPUT' || !t.classList || !t.classList.contains('task-checkbox')) return;
    var li = t.closest('li');
    if (!li) return;
    if (t.checked) li.classList.add('task-done'); else li.classList.remove('task-done');
    markDirty(li);
    notifyChange();
  }, true);

  document.addEventListener('click', function (e) {
    if (!isEditable()) return;
    var content = rootEl();
    var t = e.target;
    if (!content || !t || !t.closest || !content.contains(t)) return;
    var tt = t.closest('.tt-btn');
    if (tt) {
      e.preventDefault();
      e.stopPropagation();
      var tools = tt.closest('.table-tools');
      var wrapEl = tools ? tools.nextElementSibling : null;
      var tbl = wrapEl ? wrapEl.querySelector('table') : null;
      if (tbl) mutateTable(tbl, tt.getAttribute('data-act'));
      return;
    }
    var copyBtn = t.closest('.code-copy');
    if (copyBtn) {
      e.preventDefault();
      e.stopPropagation();
      var cblock = copyBtn.closest('.code-block');
      var codeEl = cblock ? cblock.querySelector('code') : null;
      if (codeEl) {
        var code = codeEl.textContent || '';
        bridge('copyCode', code);
        var old = copyBtn.textContent;
        copyBtn.textContent = '已复制';
        setTimeout(function () { if (copyBtn) copyBtn.textContent = old || '复制'; }, 1400);
      }
      return;
    }
    var cb = t.closest('.code-block');
    if (cb) {
      e.preventDefault();
      e.stopPropagation();
      var cEl = cb.querySelector('code');
      var langEl = cb.querySelector('.code-lang');
      var lang = langEl ? (langEl.textContent || '').trim() : '';
      var codeTxt = cEl ? (cEl.textContent || '').replace(/\n$/, '') : '';
      if (lang === 'text') lang = '';
      var topUid = topBlockOf(cb) ? (topBlockOf(cb).getAttribute('data-pn-uid') || '') : '';
      bridge('onEditAtomic', 'code', lang + '\n' + codeTxt, topUid);
      return;
    }
    var mb = t.closest('.math-block');
    if (mb) {
      e.preventDefault();
      e.stopPropagation();
      var ann = mb.querySelector('annotation');
      var tex = ann ? (ann.textContent || '') : (mb.textContent || '');
      var mUid = topBlockOf(mb) ? (topBlockOf(mb).getAttribute('data-pn-uid') || '') : '';
      bridge('onEditAtomic', 'math', tex, mUid);
      return;
    }
    var att = t.closest('.att-card');
    if (att) {
      e.preventDefault();
      e.stopPropagation();
      bridge('openAttachment', att.getAttribute('data-id') || '');
      return;
    }
    var a = t.closest('a');
    if (a) {
      var href = a.getAttribute('href') || '';
      if (/^attachment:/i.test(href)) {
        e.preventDefault();
        e.stopPropagation();
        bridge('openAttachment', href.slice('attachment:'.length));
        return;
      }
      if (/^(https?:|mailto:)/i.test(href)) {
        e.preventDefault();
        e.stopPropagation();
        bridge('openLink', href);
        return;
      }
      return;
    }
    if (t.closest('input.task-checkbox')) return; // 让复选框默认切换，change 里回写
    var ed = t.closest('[contenteditable="true"]');
    if (!ed && !t.closest('.editable-table')) {
      e.preventDefault();
      focusAtEndOrCreate();
    }
  }, true);

  /* ================= 公开 API ================= */

  window.PinkNoteRich = {
    enabled: isEditable,
    render: richRender,
    command: command,
    insertMarkdown: insertMarkdown,
    replaceBlock: replaceBlock,
    insertText: insertText,
    getMarkdown: serializeDocument,
    flush: function () { notifyChange(); }
  };
})();
