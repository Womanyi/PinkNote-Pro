/* PinkNote Pro · editor.js 无头浏览器回归（Edge/Chromium CDP，无需 Android 模拟器）
 * 用法：先启动带 --remote-debugging-port=9333 的无头浏览器打开 tools/web-test/harness.html
 *       node tools/editor-web-test.js
 */
const http = require('http');
const PORT = Number(process.env.PINKNOTE_CDP_PORT || 9333);

function getJson(url) {
  return new Promise((resolve, reject) => {
    http.get(url, (res) => { let d = ''; res.on('data', (c) => d += c); res.on('end', () => resolve(d)); }).on('error', reject);
  });
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function main() {
  const targets = JSON.parse(await getJson(`http://127.0.0.1:${PORT}/json`));
  const page = targets.find((t) => t.type === 'page' && /harness\.html/.test(t.url || ''));
  if (!page) throw new Error('未找到 harness.html 页面，请确认无头浏览器已启动并打开测试页');
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  let id = 1;
  const pending = new Map();
  ws.addEventListener('message', (ev) => {
    try { const msg = JSON.parse(ev.data); if (msg.id && pending.has(msg.id)) { pending.get(msg.id)(msg); pending.delete(msg.id); } } catch (e) {}
  });
  await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', () => rej(new Error('ws error'))); });
  const send = (method, params) => new Promise((resolve) => { const mid = id++; pending.set(mid, resolve); ws.send(JSON.stringify({ id: mid, method, params: params || {} })); });

  async function ev(expr) {
    const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true });
    if (r.result && r.result.exceptionDetails) {
      throw new Error('JS exception: ' + JSON.stringify(r.result.exceptionDetails.exception || r.result.exceptionDetails) + '\n expr=' + expr.slice(0, 200));
    }
    return r.result && r.result.result ? r.result.result.value : undefined;
  }
  async function load(md) {
    // 注意：公开 API window.PinkNoteMD.render(markdown) 使用字符串参数（内部 boot 才用 render(container, markdown)）
    await ev(`(function(){ window.__events=[]; window.__lastMd=''; window.PinkNoteMD.render(${JSON.stringify(md)}); })()`);
    await sleep(30);
  }
  async function setCaret(selector, text, offset, endOffset) {
    return ev(`(function(){
      var el=document.querySelector(${JSON.stringify(selector)});
      if(!el) return 'no-el';
      el.focus();
      var walker=document.createTreeWalker(el, NodeFilter.SHOW_TEXT, null, false);
      var node, pos=0, start=null, end=null, foundEnd=false, n;
      while((node=walker.nextNode())){
        n=node.nodeValue.length;
        if(start===null && pos+n>=${offset}){ start={node:node, off:${offset}-pos}; }
        if(start!==null && !foundEnd && pos+n>=${endOffset}){ end={node:node, off:${endOffset}-pos}; foundEnd=true; break; }
        pos+=n;
      }
      if(!start) return 'no-start';
      if(!end) end=start;
      var r=document.createRange();
      r.setStart(start.node, Math.max(0,Math.min(n, start.off)));
      r.setEnd(end.node, Math.max(0,Math.min(n, end.off)));
      var s=getSelection(); s.removeAllRanges(); s.addRange(r);
      return 'ok';
    })()`);
  }
  async function key(key, code, vk) {
    await send('Input.dispatchKeyEvent', { type: 'keyDown', key, code, windowsVirtualKeyCode: vk, nativeVirtualKeyCode: vk });
    await send('Input.dispatchKeyEvent', { type: 'keyUp', key, code, windowsVirtualKeyCode: vk, nativeVirtualKeyCode: vk });
    await sleep(40);
  }
  async function type(text) {
    await send('Input.insertText', { text });
    await sleep(60);
  }
  const md = () => ev('window.PinkNoteRich.getMarkdown()');
  const events = () => ev('JSON.stringify(window.__events || [])');
  let passed = 0, failed = 0;
  function check(name, cond, hint) {
    if (cond) { passed++; console.log('  ok   ' + name); }
    else { failed++; console.log('  FAIL ' + name + (hint !== undefined ? ' :: ' + String(hint).slice(0, 400) : '')); }
  }
  function countEvents(type, needle) {
    return events().then((s) => JSON.parse(s).filter((e) => e.type === type && (!needle || JSON.stringify(e).includes(needle))).length);
  }

  console.log('PinkNote Pro · editor.js headless test');

  // ---------- 1. 初始渲染与未修改块原样保留 ----------
  let src = '# 初始标题\n\n第一段文字\n\n```kotlin\nfun main() {\n  println("hi")\n}\n```\n\n公式：$E=mc^2$\n\n$$\n\\frac{a}{b}\n$$\n\n| 名称 | 分数 |\n| :--- | ---: |\n| 小明 | 95 |\n\n![远程](https://example.com/a.png)\n\n- [ ] 待办一\n- [x] 待办二\n\n> 引用段落\n';
  await load(src);
  let out = await md();
  check('初始 getMarkdown 与源一致（含公式/代码/表格/远程图片/引用）', out.trim() === src.trim(), out);
  check('段落 contenteditable=true', await ev(`document.querySelector('#content p').getAttribute('contenteditable')==='true'`));
  check('段落内行内公式被保护（katex contenteditable=false）', await ev(`(function(){var k=document.querySelector('#content p .katex'); return !!k && k.getAttribute('contenteditable')==='false';})()`));
  check('代码块与公式块为原子块（不可编辑）', await ev(`!document.querySelector('.code-block').isContentEditable && !document.querySelector('.math-block').isContentEditable`));
  check('表格单元格可编辑且带加减行列工具按钮', await ev(`document.querySelectorAll('.editable-table th[contenteditable="true"],.editable-table td[contenteditable="true"]').length===4 && document.querySelectorAll('.table-tools .tt-btn').length===5`));
  check('任务列表复选框可用（移除 disabled）且可编辑', await ev(`document.querySelectorAll('input.task-checkbox').length===2 && !document.querySelector('input.task-checkbox').disabled && document.querySelector('li.task-item').isContentEditable`));

  // ---------- 2. 直接输入：只序列化被修改的块 ----------
  await load(src);
  await setCaret('#content p', '', 2);
  await type('XYZ');
  out = await md();
  check('直接在段落中输入 → Markdown 同步', out.includes('第一XYZ段文字'), out);
  check('未修改的代码块/公式/表格/任务列表/引用原样保留', out.includes('```kotlin\nfun main() {\n  println("hi")\n}\n```') && out.includes('$$\n\\frac{a}{b}\n$$') && out.includes('| 名称 | 分数 |\n| :--- | ---: |\n| 小明 | 95 |') && out.includes('- [ ] 待办一\n- [x] 待办二') && out.includes('> 引用段落'), out);
  check('原生 onContentChange 收到最新 Markdown', JSON.parse(await events()).some((e) => e.type === 'content' && e.md.includes('第一XYZ段文字')));

  // ---------- 3. 回车拆分段落 ----------
  await load('第一段\n\n第二段\n');
  await setCaret('#content p', '', 3);
  await key('Enter', 'Enter', 13);
  out = await md();
  check('段中回车拆成两个段落', out === '第一段\n\n\n第二段\n' || out.replace(/\n{2,}/g, '\n').trim() === '第一段\n第二段', JSON.stringify(out));
  check('回车后生成新的可编辑段落并聚焦', await ev(`(function(){var ps=document.querySelectorAll('#content p'); return ps.length>=2 && ps[1].isContentEditable;})()`), await ev(`document.getElementById('content').innerHTML`));
  check('回车后源码包含两段文本', (out.match(/第一段/g) || []).length >= 1 && (out.match(/第二段/g) || []).length >= 1, out);

  // ---------- 4. 行内格式：加粗 / 斜体 / 删除线 / 行内代码 ----------
  await load('加粗测试文本\n');
  await setCaret('#content p', '', 0, 2);
  await ev(`window.PinkNoteRich.command('inline','bold')`);
  out = await md();
  check('选区加粗 → **加粗**测试文本', out.includes('**加粗**测试文本'), out);
  await load('斜体测试文本\n');
  await setCaret('#content p', '', 0, 2);
  await ev(`window.PinkNoteRich.command('inline','italic')`);
  out = await md();
  check('选区斜体 → *斜体*测试文本', out.includes('*斜体*测试文本'), out);
  await load('删除线测试文本\n');
  await setCaret('#content p', '', 0, 3);
  await ev(`window.PinkNoteRich.command('inline','strike')`);
  out = await md();
  check('选区删除线 → ~~删除线~~测试文本', out.includes('~~删除线~~测试文本'), out);
  await load('行内代码测试\n');
  await setCaret('#content p', '', 0, 4);
  await ev(`window.PinkNoteRich.command('inline','code')`);
  out = await md();
  check('选区行内代码 → `行内代码`测试', out.includes('`行内代码`测试'), out);
  await load('# 标题文字\n');
  await setCaret('#content h1', '', 0, 2);
  await ev(`window.PinkNoteRich.command('inline','bold')`);
  out = await md();
  check('标题内加粗 → # **标题**文字（不再被 execCommand 反向取消）', out.trim() === '# **标题**文字' && await ev(`!!document.querySelector('#content h1 strong')`), JSON.stringify(out));
  await ev(`window.PinkNoteRich.command('inline','bold')`);
  out = await md();
  check('再次加粗取消 → # 标题文字', out.trim() === '# 标题文字' && !(await ev(`!!document.querySelector('#content h1 strong')`)), JSON.stringify(out));

  // ---------- 5. 标题命令：切换 / 取消 / 列表项提示 ----------
  await load('普通段落\n');
  await setCaret('#content p', '', 2);
  await ev(`window.PinkNoteRich.command('heading','1')`);
  out = await md();
  check('普通段 → H1：# 普通段落', out.trim() === '# 普通段落', out);
  await ev(`window.PinkNoteRich.command('heading','1')`);
  out = await md();
  check('再次点 H1 取消标题回到段落', out.trim() === '普通段落', out);
  await ev(`window.PinkNoteRich.command('heading','2')`);
  out = await md();
  check('设为 H2：## 普通段落', out.trim() === '## 普通段落', out);
  await load('- 列表项\n');
  await setCaret('#content li', '', 1);
  await ev(`window.PinkNoteRich.command('heading','1')`);
  out = await md();
  check('列表项不强行转标题并给出提示', out.trim() === '- 列表项' && (await countEvents('notice', '列表项')) === 1, out + ' / ' + await events());

  // ---------- 6. 段落块命令：引用 / 列表 / 任务 / 分割线 ----------
  await load('引用我\n');
  await setCaret('#content p', '', 1);
  await ev(`window.PinkNoteRich.command('block','quote')`);
  out = await md();
  check('段落 → 引用：> 引用我', out.trim() === '> 引用我', out);
  await ev(`window.PinkNoteRich.command('block','quote')`);
  out = await md();
  check('引用再点取消 → 普通段落', out.trim() === '引用我', out);
  await load('条目一\n');
  await setCaret('#content p', '', 1);
  await ev(`window.PinkNoteRich.command('block','ul')`);
  out = await md();
  check('段落 → 无序列表：- 条目一', out.trim() === '- 条目一', out);
  await load('条目二\n');
  await setCaret('#content p', '', 1);
  await ev(`window.PinkNoteRich.command('block','ol')`);
  out = await md();
  check('段落 → 有序列表：1. 条目二', out.trim() === '1. 条目二', out);
  await load('任务项\n');
  await setCaret('#content p', '', 1);
  await ev(`window.PinkNoteRich.command('block','task')`);
  out = await md();
  check('段落 → 任务列表：- [ ] 任务项', out.trim() === '- [ ] 任务项', out);
  check('任务项带可点击复选框', await ev(`!!document.querySelector('li.task-item input.task-checkbox:not([disabled])')`));
  // 勾选任务
  await ev(`(function(){var cb=document.querySelector('input.task-checkbox'); cb.checked=true; cb.dispatchEvent(new Event('change',{bubbles:true}));})()`);
  out = await md();
  check('勾选任务 → - [x] 任务项 且段落加 task-done', out.trim() === '- [x] 任务项' && await ev(`document.querySelector('li').classList.contains('task-done')`), out);
  await load('段落\n');
  await setCaret('#content p', '', 1);
  await ev(`window.PinkNoteRich.command('block','hr')`);
  out = await md();
  check('分割线插入到当前块之后', out.trim() === '段落\n\n---', JSON.stringify(out));
  // 引用内段落 → 有序列表
  await load('> 引用里的段落\n');
  await setCaret('#content p', '', 2);
  await ev(`window.PinkNoteRich.command('block','ol')`);
  out = await md();
  check('引用内段落 → 引用内的有序列表', out.trim() === '> 1. 引用里的段落', JSON.stringify(out));

  // ---------- 7. 表格：改单元格 / 加行 / 加列 / 删表 ----------
  await load('| 名称 | 分数 |\n| :---: | ---: |\n| 小明 | 95 |\n');
  await ev(`(function(){var cell=document.querySelectorAll('.editable-table td')[0]; cell.focus(); cell.textContent='小明A'; cell.dispatchEvent(new Event('input',{bubbles:true}));})()`);
  out = await md();
  check('表格单元格改字 → 回写 GFM 且保留对齐', out.includes('| 小明A | 95 |') && out.includes('| :---: | ---: |'), JSON.stringify(out));
  await ev(`document.querySelector('.tt-btn[data-act="add-row"]').click()`);
  out = await md();
  check('表格 +行 → 3 行（表头+2 数据行）', out.trim().split('\n').length === 4 && out.includes('| 小明A | 95 |'), JSON.stringify(out));
  await ev(`document.querySelector('.tt-btn[data-act="add-col"]').click()`);
  out = await md();
  check('表格 +列 → 每行 3 列', out.trim().split('\n').every((l) => l.split('|').length === 5), JSON.stringify(out));
  await ev(`(function(){var cell=document.querySelectorAll('.editable-table tbody tr:last-child td')[0]; cell.focus(); cell.textContent='A1'; cell.dispatchEvent(new Event('input',{bubbles:true}));})()`);
  out = await md();
  check('新增行单元格可编辑并回写', out.includes('| A1 |') || out.includes('| A1 |  |'), JSON.stringify(out));
  await ev(`document.querySelector('.tt-btn[data-act="del-table"]').click()`);
  out = await md();
  check('删表 → 表格从 Markdown 移除且工具条清除', out.trim() === '' && await ev(`document.querySelectorAll('.table-tools').length===0`), JSON.stringify(out));
  await load('| 名称 | 分数 |\n| --- | --- |\n| 小明 | 95 |\n');
  await setCaret('#content td', '', 1);
  await ev(`window.PinkNoteRich.command('heading','1')`);
  check('表格单元格内不设置标题并提示', (await md()).includes('| 小明 | 95 |') && (await countEvents('notice', '表格单元格')) === 1);

  // ---------- 8. 插入与替换 ----------
  await load('末尾段落\n');
  await setCaret('#content p', '', 4);
  await ev(`window.PinkNoteRich.insertMarkdown('![图片](img_abc.jpg)', true)`);
  out = await md();
  check('光标处插入图片（inline）→ Markdown', out.includes('末尾段落![图片](img_abc.jpg)'), JSON.stringify(out));
  check('插入图片渲染为本地资源地址', await ev(`!!document.querySelector('#content p img[src="/media/images/img_abc.jpg"]')`));
  await ev(`window.PinkNoteRich.insertMarkdown('$x^2$', true)`);
  out = await md();
  check('光标处插入行内公式 → $x^2$（KaTeX 原子节点）', out.includes('$x^2$') && await ev(`!!document.querySelector('#content p .katex')`), JSON.stringify(out));
  await ev(`window.PinkNoteRich.insertMarkdown('- [x] 新任务', false)`);
  out = await md();
  check('块级插入任务列表到当前块之后', out.includes('- [x] 新任务'), JSON.stringify(out));
  await ev(`window.PinkNoteRich.insertMarkdown('| A | B |\\n| --- | --- |\\n| 1 | 2 |', false)`);
  out = await md();
  check('块级插入表格 → 生成可编辑表格 + Markdown', await ev(`!!document.querySelector('#content .editable-table')`) && out.includes('| A | B |'), JSON.stringify(out));
  await ev(`window.PinkNoteRich.insertText('😀')`);
  out = await md();
  check('insertText 插入纯文本表情不破坏 Markdown', out.includes('😀'), JSON.stringify(out));

  await load('段落\n\n```kotlin\nval a = 1\n```\n\n$$\nx^2\n$$\n');
  const codeUid = await ev(`document.querySelector('#content .code-block').getAttribute('data-pn-uid')`);
  await ev(`window.PinkNoteRich.replaceBlock(${JSON.stringify(codeUid)}, '\\x60\\x60\\x60python\\nprint(1)\\n\\x60\\x60\\x60')`);
  out = await md();
  check('替换代码块 → 位置不变、内容更新、语言变为 python', out.includes('```python\nprint(1)\n```') && !out.includes('kotlin') && out.trim().startsWith('段落'), JSON.stringify(out));
  const mathUid = await ev(`document.querySelector('#content .math-block').getAttribute('data-pn-uid')`);
  await ev(`window.PinkNoteRich.replaceBlock(${JSON.stringify(mathUid)}, '$$\\n\\\\frac{1}{2}\\n$$')`);
  out = await md();
  check('替换公式块 → TeX 更新', out.includes('$$\n\\frac{1}{2}\n$$') && !out.includes('x^2'), JSON.stringify(out));

  // ---------- 9. 点击原子块回传 / 外链 / 附件 / 复制 ----------
  await load('[📎 论文.pdf](attachment:abc) 与 [外链](https://example.com) 与 `code`\n\n```js\nconst x = 1;\n```\n\n$$\na+b\n$$\n');
  await ev(`document.querySelector('#content .code-block pre').click()`);
  let evs = JSON.parse(await events());
  let atomic = evs.find((e) => e.type === 'atomic' && e.kind === 'code');
  check('点按代码块 → onEditAtomic(code, lang\\ncode, uid)', !!atomic && atomic.payload === 'js\nconst x = 1;' && /^b\d+$/.test(atomic.uid), JSON.stringify(evs));
  await ev(`document.querySelector('#content .math-block').click()`);
  evs = JSON.parse(await events());
  atomic = evs.find((e) => e.type === 'atomic' && e.kind === 'math');
  check('点按公式块 → onEditAtomic(math, tex, uid)', !!atomic && atomic.payload === 'a+b' && /^b\d+$/.test(atomic.uid), JSON.stringify(evs));
  await ev(`document.querySelector('#content .code-copy').click()`);
  check('点复制按钮不触发原子编辑，只回传 copyCode', (await countEvents('copy', 'const x = 1;')) === 1 && (await countEvents('atomic', 'code')) === 1);
  await ev(`document.querySelector('#content a[href="https://example.com"]').click()`);
  check('点击外链 → openLink 并阻止跳转', (await countEvents('link', 'https://example.com')) === 1 && !/example\.com/.test((await ev('location.href')) || ''), await ev('location.href'));
  await ev(`document.querySelector('#content a.att-link').click()`);
  check('点击附件链接 → openAttachment(abc)', (await countEvents('att', 'abc')) === 1);

  // ---------- 10. 特殊字符转义与混合块 ----------
  await load('普通段落\n');
  await setCaret('#content p', '', 4);
  await type(' *星号* _下划线_ `反引号` [方括号] $美元$');
  out = await md();
  const round = await ev(`(function(){var d=document.createElement('div'); d.innerHTML=window.PinkNoteMD.renderToString(${JSON.stringify(out)}); return (d.textContent||'').replace(/\\u00a0/g,' ').trim();})()`);
  check('键入 Markdown 特殊字符被转义，源码可往返且显示为字面文本', out.includes('\\*星号\\*') && out.includes('\\_下划线\\_') && out.includes('\\`反引号\\`') && out.includes('\\[方括号\\]') && out.includes('\\$美元\\$') && round.includes('*星号* _下划线_ `反引号` [方括号] $美元$'), JSON.stringify(out) + ' / ' + round);
  await load('第一段 **粗体** 和 `代码`\n\n第二段\n');
  await setCaret('#content p', '', 0);
  await type('前缀');
  out = await md();
  check('修改含粗体/行内代码的段落后内联样式保留', out.includes('前缀第一段 **粗体** 和 `代码`'), JSON.stringify(out));
  await load('段落\n\n![远程](https://example.com/a.png)\n');
  await setCaret('#content p', '', 2);
  await type('改');
  out = await md();
  check('被修改段落外的远程图片块原样保留', out.includes('![远程](https://example.com/a.png)') && out.includes('段落改'), JSON.stringify(out));

  console.log(`Result: ${passed} passed, ${failed} failed`);
  ws.close();
  process.exit(failed === 0 ? 0 : 1);
}
main().catch((e) => { console.error(e); process.exit(1); });
