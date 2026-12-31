/* PinkNote Pro · 预览脚本自测（Node.js，无需浏览器）
 * 用法：node tools/preview-selftest.js
 * 校验：assets/web 下的 markdown-it + KaTeX + highlight.js + preview.js 组合后能正确渲染常见 Markdown。
 */
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const web = path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'web');
global.window = global;
global.navigator = {};
global.document = {
  readyState: 'loading',
  addEventListener() {},
  getElementById() { return null; },
  querySelector() { return null; },
  querySelectorAll() { return []; },
  createElement() { return { className: '', style: {}, textContent: '', appendChild() {}, setAttribute() {}, getAttribute() { return ''; } }; },
  body: { style: {} },
};

for (const f of ['markdown-it.min.js', 'katex.min.js', 'highlight.min.js', 'preview.js']) {
  const code = fs.readFileSync(path.join(web, f), 'utf8');
  vm.runInThisContext(code, { filename: f });
}

if (typeof window.markdownit !== 'function') throw new Error('markdown-it 未加载');
if (typeof window.katex === 'undefined') throw new Error('KaTeX 未加载');
if (typeof window.hljs === 'undefined') throw new Error('highlight.js 未加载');
if (!window.PinkNoteMD || typeof window.PinkNoteMD.renderToString !== 'function') throw new Error('preview.js 未加载');

const R = (md) => window.PinkNoteMD.renderToString(md);
let passed = 0;
let failed = 0;
function check(name, cond, hint) {
  if (cond) { passed++; console.log('  ok   ' + name); }
  else { failed++; console.log('  FAIL ' + name + (hint ? ' :: ' + hint : '')); }
}

console.log('PinkNote Pro · preview self-test');
let html = R('# 大标题\n\n## 副标题\n\n### 小标题\n\n正文 **粗体** *斜体* ~~删除线~~ `行内代码`');
check('标题 h1/h2/h3', html.includes('>大标题</h1>') && html.includes('>副标题</h2>') && html.includes('>小标题</h3>'), html.slice(0, 300));
check('强调/删除线/行内代码', html.includes('<strong>粗体</strong>') && html.includes('<em>斜体</em>') && html.includes('<s>删除线</s>') && html.includes('<code>行内代码</code>'));

html = R('| 名称 | 分数 |\n| :--- | ---: |\n| 小明 | 95 |');
check('GFM 表格', html.includes('<table>') && html.includes('>名称</th>') && html.includes('style="text-align:right"'), html);

html = R('- [ ] 待办\n- [x] 完成');
check('任务列表（未完成）', html.includes('task-checkbox') && html.includes('task-item') && html.includes('待办'));
check('任务列表（已完成 checked）', html.includes('checked') && html.includes('task-done') && html.includes('完成'));

html = R('行内公式 $E=mc^2$ 结束');
check('行内 KaTeX 公式', html.includes('class="katex"') && !html.includes('katex-error'), html);

html = R('$$\n\\frac{a}{b}\n$$');
check('块级 KaTeX 公式', html.includes('math-block') && html.includes('katex-display'), html.slice(0, 200));

html = R('```kotlin\nfun main() { println("hi") }\n```');
check('代码块高亮 + 语言标签 + 复制按钮', html.includes('code-block') && html.includes('code-lang">kotlin') && html.includes('code-copy') && html.includes('hljs'), html.slice(0, 300));

html = R('![图片](photo_1.png)');
check('本地图片映射', html.includes('src="/media/images/photo_1.png"'), html);

html = R('![远程](https://example.com/a.png)');
check('网络图片不加载（离线占位）', html.includes('remote-img') && !html.includes('<img'), html);

html = R('![贴纸](sticker:cherry)');
check('内置贴纸映射', html.includes('src="/sticker/cherry.png"') && html.includes('sm-sticker'), html);

html = R('前文 [[img:old.jpg|60|1]] 后文');
check('旧版 [[img:...]] 兼容（宽度/对齐）', html.includes('src="/media/images/old.jpg"') && html.includes('width:60%') && html.includes('p-align-1'), html);

html = R('[📎 论文.pdf](attachment:abc123)');
check('附件链接（App 模式 attachment: 链接）', html.includes('href="attachment:abc123"'), html);

html = R('[外部链接](https://example.com)');
check('外链渲染', html.includes('href="https://example.com"'), html);

html = R('<script>alert(1)</script>\n\n[x](javascript:alert(1))');
check('原始 HTML 不执行 / javascript: 链接过滤', !html.includes('<script>alert(1)</script>') && !html.includes('href="javascript:'), html);

html = R('> 引用一段话\n\n---\n\n1. 第一\n2. 第二');
check('引用 / 分割线 / 有序列表', html.includes('<blockquote>') && html.includes('<hr>') && html.includes('<ol>'), html);

html = R('# 标题\n\n段落文字');
check('块级元素带源码行号（选区回写用）', html.includes('data-src-line="0"') && html.includes('data-src-line="2"'), html);

console.log(`Result: ${passed} passed, ${failed} failed`);
process.exit(failed === 0 ? 0 : 1);
