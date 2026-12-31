/* 简易 CDP 客户端（Node 22+ 内置 WebSocket + http）
 * 需要先：adb forward tcp:9222 localabstract:webview_devtools_remote_<appPid>
 * 用法：
 *   node tools/vm/cdp.js eval "<js表达式>"        // Runtime.evaluate（returnByValue）
 *   node tools/vm/cdp.js evalfile <文件路径>       // 从文件读表达式
 *   node tools/vm/cdp.js click <x> <y>             // CSS 像素坐标左键点击
 *   node tools/vm/cdp.js insert <文本>             // Input.insertText 到当前焦点
 *   node tools/vm/cdp.js list                      // 列出 targets
 */
const http = require('http');
const fs = require('fs');

function getJson(url) {
  return new Promise((resolve, reject) => {
    http.get(url, (res) => {
      let d = '';
      res.on('data', (c) => (d += c));
      res.on('end', () => resolve(d));
    }).on('error', reject);
  });
}

async function main() {
  const args = process.argv.slice(2);
  const cmd = args[0] || 'list';
  const port = Number(process.env.PINKNOTE_CDP_PORT || 9222);
  const rawList = await getJson(`http://127.0.0.1:${port}/json`);
  const targets = JSON.parse(rawList);
  if (cmd === 'list') { console.log(rawList); return; }
  const pages = targets.filter((t) => t.type === 'page' && t.webSocketDebuggerUrl);
  if (!pages.length) throw new Error('没有可用的 page target');
  const ws = new WebSocket(pages[0].webSocketDebuggerUrl);
  let id = 1;
  const pending = new Map();
  ws.addEventListener('message', (ev) => {
    try {
      const msg = JSON.parse(ev.data);
      if (msg.id && pending.has(msg.id)) { pending.get(msg.id)(msg); pending.delete(msg.id); }
    } catch (e) {}
  });
  await new Promise((resolve, reject) => {
    ws.addEventListener('open', resolve);
    ws.addEventListener('error', () => reject(new Error('ws error')));
  });
  const send = (method, params) => new Promise((resolve) => {
    const mid = id++;
    pending.set(mid, resolve);
    ws.send(JSON.stringify({ id: mid, method, params: params || {} }));
  });

  if (cmd === 'eval' || cmd === 'evalfile') {
    const expression = cmd === 'eval' ? args[1] : fs.readFileSync(args[1], 'utf8');
    const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
    if (r.result && r.result.exceptionDetails) {
      console.error('EXCEPTION: ' + JSON.stringify(r.result.exceptionDetails.exception || r.result.exceptionDetails));
      process.exitCode = 1;
    } else {
      const val = r.result && r.result.result ? r.result.result.value : undefined;
      console.log(typeof val === 'string' ? val : JSON.stringify(val));
    }
  } else if (cmd === 'click') {
    const x = parseFloat(args[1]);
    const y = parseFloat(args[2]);
    await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y });
    await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', buttons: 1, clickCount: 1 });
    await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', buttons: 0, clickCount: 1 });
    console.log('clicked ' + x + ',' + y);
  } else if (cmd === 'insert') {
    const r = await send('Input.insertText', { text: args[1] || '' });
    console.log(JSON.stringify(r.result || r));
  } else {
    console.error('unknown cmd: ' + cmd);
    process.exitCode = 1;
  }
  ws.close();
}
main().catch((e) => { console.error('CDP error: ' + e.message); process.exit(1); });
