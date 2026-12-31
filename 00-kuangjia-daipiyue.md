# PinkNote Pro · 框架（待批阅）

> **v1.2（2026-12-31 修订）**：新增「快速自定义表格 / 公式 / 代码块 / 标题副标题」编辑能力、**PDF 与 .md 导出**、**附件管理**；因要渲染公式，预览渲染路线由「Markwon 原生 Spannable」调整为「本地离线 WebView + markdown-it + KaTeX + highlight.js」（Markwon editor 仍用于源码编辑实时高亮）。详见 §3.1 B/K/L/M、§6.4。
>
> 拟定作者：**ManYi（LuLu）** · womanyi2023@outlook.com
> 拟定版本：**1.0.0**（versionCode 1） · 2026-12-31
> 设计系统：**微涟 M3**（沿用 `手机Ftp访问工具` 已验证的 View 体系实现，统一视觉，不混用旧版四套色板）
> 参考对象：`PinkNote_1.4.0.apk.1` 的解包设计分析（`work\PinkNote_analysis\PinkNote_1.4.0_解包设计分析报告.md`）

---

## 1. 一句话定位

**PinkNote Pro —— 一套微涟 M3 设计的、离线优先、原生支持 Markdown 写作的私人小本子。**
借鉴 PinkNote 的「文件夹 + 富文本 + 表情贴纸 + 本地备份 + 局域网分享」能力，用微涟 M3 的粉紫渐变、圆角卡片与轻动效把整套体验重新设计统一；正文以 **Markdown** 为一等公民：源码编辑 + 实时高亮 + 所见即所得预览（标题/副标题、**表格、KaTeX 公式、代码高亮**），支持**导出 .md 与 PDF**、**给笔记加附件**，并补上回收站、多选整理、含图片/附件的完整备份等「Pro」能力。

---

## 2. 目标平台与交付

| 项目 | 值 |
|---|---|
| 平台 | Android |
| minSdk | 25（Android 7.1） |
| targetSdk / compileSdk | 34 |
| 形态 | 原生 Kotlin + View 体系（Material 3 DayNight）+ 本地离线 WebView 预览（仅渲染 Markdown，不加载任何网络资源） |
| 中文路径 | 构建、资源、文档全部支持中文路径 |
| 输出 | 签名 APK：`PinkNotePro-v1.0.0.apk` + `SHA256.txt` |
| 仓库 | GitHub 私人仓库 `PinkNotePro`（GPL-3.0），Release 附件发布 APK |
| 开放 | 应用内更新日志、用户协议、免责声明、版权与开源许可 |

---

## 3. 功能范围

### 3.1 本期必须完成（P0）

**A. 首页（笔记列表）**
- 微涟渐变品牌头：问候语 + 副标题（「N 条笔记 · M 个文件夹」）+ 设置入口
- 搜索栏：实时过滤标题/正文/Markdown 纯文本摘要/文件夹名
- 文件夹筛选 chips（横向滚动，全部 + 各文件夹 + 回收站入口）
- 排序切换：最近修改 / 创建时间 / 标题
- 笔记卡片：置顶标记、标题（1 行省略）、预览（2 行省略，Markdown 笔记自动剥离语法符号取纯文本摘要）、元信息（文件夹 · 相对时间 · 图片数 · 附件数 · `MD` 标记）
- 空状态：自绘插画图标 + 文案 + 「写下第一条」按钮
- 新建 FAB：微涟粉紫渐变圆角按钮
- 笔记长按菜单：置顶/取消置顶、移动到文件夹、复制为新笔记、分享、**导出 Markdown / 导出 PDF**、移到回收站

**B. Markdown 显示与编辑（Pro 核心）**

*预览 / 显示（渲染）*
- **渲染方案**：本地离线 **WebView** 内用 **markdown-it + KaTeX + highlight.js** 渲染（全部 JS/CSS/字体随 APK 打包在 `assets/web/`，页面只从本地资产与本地拦截地址加载；**不访问任何网络、不加载网络图片、不自动打开外链**）
- 支持语法：
  - **标题**：`#` H1（笔记标题/大标题）、`##` H2（副标题）、`###` H3（小标题）、H4–H6
  - 段落、粗体、斜体、粗斜体、删除线、行内代码、围栏代码块（``` / ~~~）
  - **代码高亮**：highlight.js（常用语言：java/kotlin/python/javascript/typescript/json/xml/html/css/sql/bash/c/cpp/go/rust/yaml 等）+ 代码块头部「语言标签 + 复制按钮」（点击复制源码并轻提示「已复制代码」）
  - **KaTeX 公式**：行内 `$...$`、块级 `$$...$$`（离线渲染为矢量排版；语法错误时 `throwOnError:false` 显示红色原文提示，不影响其他内容）
  - **GFM 表格**：管道表格、列对齐（左/中/右）、窄屏横向滚动不折行
  - 有序/无序/嵌套列表、**任务列表**（`- [ ]` / `- [x]`，复选框按 primary 着色）
  - 引用（含嵌套）、分割线
  - 链接 `[文字](url)`、`<url>`、裸链接自动识别；点击外部链接 → 系统浏览器打开（不留在 WebView）
  - 本地图片 `![说明](文件名)`、内置贴纸 `![说明](sticker:key)`；**不加载网络图片**；图片圆角 12dp、按版心自适应
  - HTML 子集（markdown-it 默认 html:true 仅本地渲染；不执行用户脚本——**禁用原始 HTML 中的 `<script>` 等（html:false）**，仅保留 Markdown 原生语法 + 我们允许的白名单标签）
  - 旧版 `[[img:name|宽度%|对齐]]` 标记在 Markdown 中兼容解析为行内图片（由渲染脚本预处理）
- **微涟 M3 排版风格**（CSS 变量由 Android 从语义令牌注入，浅/深自动切换）：
  - H1 22px 粗体 `onSurface`、H2 18px 粗体、H3 16px、H4–H6 14px；段距 12px
  - 正文 15px、行高 1.7、`onSurface`
  - 引用：左 3px `primary` 竖条 + `primaryContainer` 底 + 10px 圆角、`onSurfaceVariant` 字
  - 行内代码：`codeBg` 底 + `primary` 字 + 等宽 + 4px 圆角
  - 代码块：`codeBg` 底、12px 圆角、等宽、头部语言标签 + 复制按钮、可横向滚动
  - 表格：`surface` 底、表头 `primaryContainer`、1px `outline` 网格、16px 圆角、横向滚动；偶数行可加 `surfaceVariant` 斑马纹
  - 任务列表：primary 着色复选框；已完成任务文字弱化 + 删除线
  - 图片/附件卡片：圆角 16px、`surfaceVariant` 底、1px `outline`
- 字号随设置里的「字体大小 / 界面大小」缩放（preview 注入 `--md-scale`）；浅/深色随主题模式切换
- 渲染完成通过 JS Bridge 通知 Android（`ready`），预览页可承载滚动、长按选择复制、附件卡片点击（`openAttachment(id)`）

*编辑*
- **Markdown 源码编辑**：正文为纯 Markdown 文本；`EditText` 等宽字体 15sp、行距 +3dp、占位「写点什么吧… 支持 Markdown」
- **实时语法高亮**：Markwon `editor` 模块（`MarkwonEditor` + `MarkwonEditorTextWatcher.withPreRender`）：标点弱色、标题/粗体/斜体/删除线/行内代码着色（官方限制：编辑态表格/公式整块按标点显示，不影响预览）
- **微涟 Markdown 工具栏**（固定底部、横向可滚动；键盘弹起时浮于键盘上方）：
  - 标题类：**H1 标题**、**H2 副标题**、**H3 小标题**
  - 文本类：**B** 粗体、*I* 斜体、~~S~~ 删除线、`` ` `` 行内代码
  - 块级类：``` 代码块、> 引用、`- ` 无序、`1. ` 有序、`- [ ] ` 任务、`---` 分割线
  - 插入类：**表格**、**公式**、链接、图片、**附件**、表情/颜文字/贴纸
  - 操作类：撤销、重做、字数统计
- **选区包裹**：选中文字点粗体/斜体/删除线/行内代码 → 两端加/去标记；无选区则插入成对标记并把光标置中
- **标题按钮行为**：对当前行切换/设置 `# ` / `## ` / `### ` 前缀（H1 再点一次取消；H2 会替换为 H2，不叠加）
- 顶栏：返回、`编辑 | 预览` 分段切换、保存状态（已保存/保存中…/未保存）、字数（按纯文本统计，不含空白）、保存、更多
- 自动保存（防抖 1 秒）、手动保存、返回保存；保存保留 Markdown 源文原样，不规范化用户写法
- 外部文本分享 / 打开（`ACTION_SEND` / `ACTION_VIEW`）：纯文本内容直接作为 Markdown 新笔记

**C. 编辑页（双格式：Markdown 优先 + 旧版富文本保留）**
- **Markdown 笔记**（新建默认）：标题输入 + Markdown 编辑器/预览（见 B、K、M）
- **旧版富文本笔记**（仅由旧版 `.pinknote` 导入的 `format = rich` 笔记）：保留原版 `RichEditText` 编辑（粗体区间、左中右对齐、行内图片宽度/对齐）+ 微涟样式；提供「转换为 Markdown」（粗体 → `**…**`、图片标记保留兼容；转换前自动备份原笔记 JSON，提示对齐/宽度降级）
- 底部悬浮「＋」/固定工具栏按钮进入快速插入面板（见 K）
- 更多菜单：选择文件夹、回车键行为、字数统计、**导出 Markdown**、**导出 PDF**、转换为 Markdown（仅 rich）、移到回收站

**D. 文件夹与整理**
- 新建文件夹（名称 + 自绘图标/颜色）、重命名、删除（笔记回到「未分类」）
- 笔记移动文件夹、置顶/取消置顶
- **多选模式**：批量置顶、批量移动、批量移到回收站

**E. 回收站（Pro 新增）**
- 从首页进入；显示已删除笔记与剩余保留天数（30 天自动清理）
- 单条恢复、彻底删除（同步删除图片/附件文件）、清空回收站（二次确认）
- 回收站内容不参与搜索、导出、预览分享

**F. 表情与贴纸**
- Emoji 约 80 个常用表情网格
- 颜文字 10 类：开心 / 难过 / 生气 / 害羞 / 惊讶 / 鼓励 / 睡觉 / 可爱 / 无语 / 感谢
- **原创微涟风贴纸 12 枚**（不搬运旧版米哈游角色素材）：小樱花、蝴蝶结、爱心、星星、云朵、月亮、小蛋糕、草莓、信封、小灯泡、音符、花束——Canvas 自绘
- 用户导入贴图：相册选图 → 存应用私有目录 → 贴纸面板展示、可删除；Markdown 中以 `![名称](sticker:key)` 插入

**G. 数据与备份（Pro 升级）**
- 本地存储：`filesDir/notes.json` 原子写（`.tmp` → rename）+ 损坏备份 `notes-broken-<ts>.json`；设置存 `SharedPreferences("pinknotepro_prefs")`
- **`.pinknote` 为 ZIP 备份包**：`manifest.json` + `notes.json` + `images/*` + `stickers/*` + **`attachments/*`**（完整备份含图片与附件）
- 兼容导入旧版 `PinkNote 1.4.0` 纯 JSON `.pinknote`（schema 1；rich 笔记原样保留，图片缺失显示缺图占位）
- 导入：`.pinknote`、`.txt`、`.md`（作为 Markdown 笔记）、`.html`（去标签清洗为纯文本）
- 导出见 L（单篇 Markdown / PDF，全部纯文本，全部 Markdown 打包）

**H. 局域网分享**
- 手写 `ServerSocket` HTTP 服务（默认端口 8765，默认关闭，仅 Wi-Fi 局域网可见）
- 路由：`/` 首页、`/api/notes` JSON、`/note/{id}` 详情、`/img/{name}` 图片、`/att/{id}` **附件下载**、`/assets/*` 静态前端库、`/backup` 备份下载
- Web 端详情页**复用同一套 `assets/web` 渲染资源**（markdown-it + KaTeX + highlight.js + 微涟 M3 CSS）：服务端只输出 HTML 壳 + Markdown 源文 + 主题变量，由浏览器端脚本渲染（GFM、公式、代码高亮、表格、任务列表、图片、附件卡片），与 App 预览同源同款
- 首页搜索过滤（纯前端 JS）、微涟渐变头、20px 圆角白卡片、浅/深自适应
- 分享页控制台：开启/关闭、端口、本机地址、复制地址、「同一 Wi-Fi 下浏览器打开」提示

**I. 设置与个性化（微涟 M3 分组卡片）**
- 外观：主题模式（跟随系统 / 浅色 / 深色）、字体大小 70–180、界面大小 70–150
- 快捷预设 6 套：微涟默认、大字舒适、超大字号、夜读暮色、极简小字、紧凑模式
- 背景：跟随主题、樱雾、晚霞、暮夜（3 款微涟渐变）
- 输入：回车键行为（换行 / 收起键盘 / 保存并退出）、自动保存开关
- 数据：备份全部、导入笔记、导出全部 Markdown（.zip）、导出全部纯文本、回收站、局域网分享
- 关于：用户协议与免责声明、新手引导、开源许可（Markwon / commonmark-java / markdown-it / KaTeX / highlight.js 等）、作者与联系（可复制邮箱）、版本号、GitHub 链接
- 崩溃日志：全局捕获，可查看/复制/分享

**J. 首次流程与合规**
- 首次启动强制展示《用户协议与免责声明》；不同意则二次确认后退出
- 首次引导 4 页（微涟卡片 + 自绘图标）：欢迎 / 写下就好（提 Markdown 与预览）/ 加点心情 / 整理与带走
- 应用内《更新日志》`CHANGELOG`

**K. 快速插入面板（v1.2 新增：表格 / 公式 / 代码块 / 标题副标题）**
- 所有弹层沿用微涟 M3 风格：底部弹层、顶部拖拽条、`surface` 底、24dp 顶部圆角、标题 18sp 粗体、主按钮 `primary`、描边按钮 `outline`
- **① 标题 / 副标题**：工具栏 H1/H2/H3 一键设置/切换当前行前缀；预览与 PDF 中按层级排版；导出 `.md` 原样保留 `#`、`##`、`###`
- **② 表格编辑器**（快速自定义表格）
  - 底部弹层：行列步进器（列 1–8、行 2–30，默认 3×3 含表头），每行内容网格（可横向滚动），可选「表头行」「每列对齐：左 / 中 / 右 / 默认」
  - 一键「插入表格」→ 生成标准 GFM 管道表格（`| a | b |` / `| :--- | ---: |` …），自动转义单元格内 `|`、换行转 `<br>`，插入到光标处
  - 若光标位于已有 GFM 表格内，再次打开自动回填该表格（解析列数/对齐/单元格），「更新表格」替换原表（P1 可选增强，P0 先支持新插入）
- **③ 公式编辑器**
  - 底部弹层：模式切换「行内 `$…$`」/「块级 `$$…$$`」、LaTeX 输入框（等宽，实时写法提示）、常用符号 chips（`\frac{}{}` `\sqrt{}` `^` `_` `\sum` `\int` `\lim` `\begin{pmatrix}` `\alpha`… 点击追加）、常用公式模板（二次公式、求和、积分、矩阵、分式）
  - 实时 KaTeX 小预览（WebView 容器）；点击「插入公式」把 `$…$` / `$$…$$` 插入光标处；预览中由 KaTeX 渲染；语法错误红色原文
- **④ 代码块编辑器**
  - 底部弹层：语言选择（常用语言列表 + 纯文本）、多行等宽代码输入框、行号可选
  - 「插入代码块」→ 包成 ```lang\n…\n``` 围栏；若光标已在围栏代码块内则回填并替换
  - 预览端 highlight.js 高亮 + 语言标签 + 复制按钮
- 以上编辑动作由 `MarkdownActions` 纯函数实现（JVM 单元测试覆盖）

**L. 导出 Markdown 与 PDF（v1.2 新增）**
- **导出入口**：编辑页顶栏更多菜单、首页笔记长按菜单、设置「数据」区（全部笔记）
- **导出 .md**
  - 单篇：`ACTION_CREATE_DOCUMENT`（`text/markdown`，默认文件名 `<标题>.md`，用户自选保存位置，无需存储权限）→ 写入笔记 Markdown 源文（UTF-8，原样保留标题/副标题/表格/公式/代码块/链接）
  - 全部：打包 `PinkNote-Pro-Markdown-<时间戳>.zip`（每篇一个 `.md`，文件名去重；经 `ACTION_CREATE_DOCUMENT` 保存）
  - 纯文本导出保留（全部 `.txt`）
- **导出 PDF**
  - 从 Markdown 源文 + 笔记标题/日期/附件清单生成离线 HTML（微涟 M3 打印样式：浅色、A4、页边距、标题层级、表格、KaTeX 公式矢量、代码高亮配色、引用/任务列表/图片）
  - 通过 Android 官方打印框架导出：`PrintManager.print()` + `WebView.createPrintDocumentAdapter()` → 用户在系统面板选择「保存为 PDF」/ 打印机（官方方案，分页/字体/中文最稳；无需存储权限）
  - PDF 首部显示**笔记标题**（粗体，作为文档标题），正文中的 **H1 标题 / H2 副标题 / H3 小标题** 按层级样式渲染；页脚显示 PinkNote Pro 与页码（CSS `@page`）；附件以「附件清单」列出文件名与大小（PDF 不内嵌附件二进制，完整附件走 `.pinknote` 备份）
  - 导出完成后给出成功提示；若用户在系统面板取消则静默返回
  - 备选增强（P1，若实现稳定）：`PdfDocument` 直接生成文件到用户选定路径；v1.0 以官方打印为准
- 说明：PDF 导出依赖系统 WebView 与打印服务（Android 7.1+ 均内置）；无 WebView 的极少数设备给出明确错误提示

**M. 附件管理（v1.2 新增）**
- **模型**：`Attachment(id, name, fileName, mime, size, addedAt)`；文件实体存 `filesDir/attachments/<id>.<ext>`（复制进私有目录，不依赖外部 URI 权限；不申请存储权限）
- **添加**：工具栏「附件」按钮 → `ACTION_OPEN_DOCUMENT`（`*/*`，`EXTRA_ALLOW_MULTIPLE=true`）多选任意类型文件（PDF、docx、xlsx、pptx、zip、音频、视频、txt、apk 等）→ 逐个复制到私有目录并生成元数据；单文件 ≤ 50MB（超出提示跳过并列出）；失败/取消不改动笔记；添加即标记保存
- **展示**：编辑页正文下方与「预览」中的附件区（`📎 附件 (n)` 卡片列表）：自绘文件类型图标（PDF / 文档 / 表格 / 演示 / 图片 / 音频 / 视频 / 压缩包 / 代码 / 通用，按 MIME + 扩展名）、文件名（1 行省略）、大小 · 时间；点击用 `FileProvider` + `ACTION_VIEW` 调系统应用打开（无应用可处理时提示）；长按/更多：重命名（仅显示名）、分享、从笔记移除
- **附件与 Markdown**：可选在光标处插入附件引用 `[📎 文件名](attachment:<id>)`，预览渲染为可点击附件链接/卡片；不带引用的附件也会在附件区展示
- **生命周期**：笔记软删除进回收站时附件保留；彻底删除/清空回收站时删除对应附件文件；孤儿附件启动时清理
- **备份与分享**：`.pinknote` ZIP 包含 `attachments/`；局域网分享 `/att/{id}` 提供下载；导出 HTML 时列附件清单（若选择「Markdown + 附件 zip」打包同目录 `attachments/`，P1）；PDF 中列附件清单

### 3.2 P1（顺手完成）

- 表格块「光标定位回填再编辑」、列表自动续行、编辑/预览分屏
- 「导出 Markdown + 附件」.zip 打包（含 attachments 目录）
- 直接生成 PDF 文件（PdfDocument）作为系统打印之外的快捷路径
- 复制为新笔记、分享单篇 Markdown 文本、回收站 30 天自动清理、字数统计浮层
- 界面缩放在 70%–150% 内真实生效（修正旧版双标）
- 预览端可折叠「大纲」（标题 H1–H3 生成目录）——可选

### 3.3 明确不在 v1.0

- 云同步 / 账号 / 多端协作
- AI 生成、OCR、语音输入
- 应用锁 / 生物识别 / 加密笔记
- 付费、内购、广告
- 所见即所得（WYSIWYG）可视化 Markdown 编辑器（采用「源码编辑 + 实时高亮 + 切换预览」路线，与 Markor 一致）
- LaTeX 全部宏包（KaTeX 支持常用子集，复杂宏可能报错原文显示）
- 表格内嵌图片/公式的复杂嵌套（GFM 表格支持行内代码/粗体/链接；复杂块级元素不入表格）
- 平板专门布局

---

## 4. 数据模型

```kotlin
data class Attachment(
    val id: String,          // 短 UUID
    val name: String,        // 用户可见的显示名（默认取原文件名）
    val fileName: String,    // 私有目录里的实际文件名 <id>.<ext>
    val mime: String,
    val size: Long,          // 字节
    val addedAt: Long,
)

data class Note(
    val id: String,
    val title: String,
    val body: String,                 // md: Markdown 源码；rich: 带 [[img:...]] 标记的富文本
    val folderId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean,
    val deletedAt: Long? = null,      // 非空 = 回收站
    val format: String = "md",        // "md" 新建默认；"rich" 仅旧版导入兼容
    val boldRanges: List<IntRange> = emptyList(),   // 仅 rich
    val alignments: Map<Int, Int> = emptyMap(),     // 仅 rich
    val attachments: List<Attachment> = emptyList(),// v1.2 新增
)

data class Folder(val id: String, val name: String, val iconKey: String, val colorKey: String)

data class NoteBook(val folders: List<Folder>, val notes: List<Note>)
```

- `notes.json` schema v2（读取兼容旧版 v1）：字段缺失给默认值（`attachments=[]`、`format` 按来源：旧版 v1 备份 → `rich`；新建/本应用 → `md`）。
- 正文即 Markdown 源文本（UTF-8），原样保存。图片 `![alt](fileName)` 指向 `filesDir/images/`；贴纸 `![alt](sticker:key)`；附件 `[名称](attachment:<id>)` 指向 `attachments` 列表 id。
- 设置项：`themeMode(0 跟随/1 浅/2 深)`、`fontScale(100, 70–180)`、`uiScale(100, 70–150)`、`presetId("weilian")`、`sortBy(0–2)`、`enterKeyAction(0–2)`、`autoSave(true)`、`backgroundId("auto")`、`lanPort(8765)`、`lanEnabled(false)`、`agreementAccepted(false)`、`tutorialDone(false)`、`lastFolderId`、`lastNoteId`。
- `.pinknote`（ZIP）：`manifest.json` `{app:"PinkNote Pro", schema:2, exportedAt, noteCount, folderCount, attachmentCount}`、`notes.json`、`images/*`、`stickers/*`、`attachments/*`。
- 旧版 `.pinknote`（纯 JSON schema 1）导入走 `LegacyPinkNoteCodec`。
- 附件存储：`filesDir/attachments/`；图片：`filesDir/images/`；贴纸：`filesDir/stickers/` + 内置贴纸（代码绘制）；背景：主题内置渐变。

---

## 5. 页面与交互（微涟 M3 统一视图）

### 5.1 设计令牌（唯一来源：微涟 M3）

| 令牌 | 浅色 | 深色（跟随系统夜间） |
|---|---|---|
| primary | `#FA709E` | `#FFB0CE` |
| onPrimary | `#FFFFFF` | `#571D37` |
| primaryContainer | `#FDEBF3` | `#72334B` |
| onPrimaryContainer | `#3D1226` | `#FFD9E7` |
| secondary | `#7D69F6` | `#D7BDE4` |
| secondaryContainer | `#EFEBFF` | `#533E60` |
| tertiary | `#B892C8` | `#E5B3C2` |
| background | `#F7F5FC` | `#1A1114` |
| onBackground / onSurface | `#25203D` | `#F0DEE4` |
| surface | `#FFFFFF` | `#22171B` |
| surfaceVariant | `#F8F6FD` | `#3A2C31` |
| onSurfaceVariant | `#777192` | `#D6C2C8` |
| surfaceContainer / high | `#FAF9FE` / `#F1EDFA` | `#2A1F23` / `#332529` |
| outline / outlineVariant | `#E7E2F3` / `#D8D2E8` | `#524349` / `#6A575E` |
| success / warning / error | `#1FAB86` / `#E09231` / `#E5536C` | `#7FB894` / `#E0A874` / `#FFB4AB` |
| errorContainer | `#FDEBEF` | `#93000A` |
| 渐变品牌区 | `#FA709E → #8B72F7` | `#B85C7D → #5E4FA8` |
| navBg / navSelected | `#FEFCFF` / `#FDEBF3` | `#22171B` / `#3A2430` |
| iconMuted / codeBg | `#A5A0BA` / `#F3F0FA` | `#9E8A91` / `#2B2025` |

- 圆角：卡片 **20dp**（1dp outline 描边、elevation 0）、按钮 **14dp**（高 44dp）、输入框 **14dp**、底部弹层顶部 **24dp**、图标按钮 **12dp**（42dp）、tag **10dp**、代码块 **12dp**
- 间距：页面水平 **18dp**、顶部 **14dp**、卡片内边距 **16dp**
- 字体：系统 `sans-serif`（不打包字体）；标题 25sp / 区块 17sp / 正文 15sp / 说明 12sp / tag 10.5sp
- 动效：`enterUp` 250ms Decelerate 上浮 10dp；`pressBounce` 0.96→160ms Overshoot(1.6)；弹层自下而上；列表错峰 ≤140ms
- 预览 WebView 的 CSS 也全部由这些令牌派生（`--primary`、`--surface`、`--on-surface`…），保持同一设计语言

### 5.2 首页

```
┌─────────────────────────────────────────┐
│ ██ 渐变品牌头（粉→紫） ██                │  ← 圆角底部 28dp
│  PinkNote Pro（白 25sp 粗体）      [⚙]  │
│  2026年12月31日 · 星期日（白 80%）       │
│  7 条笔记 · 2 个文件夹（白 70%）         │
├─────────────────────────────────────────┤
│  [🔍 搜索笔记…                  ]        │  ← 14dp 圆角、surfaceVariant
│  (全部) (🌸 灵感) (📚 收藏) …   [排序▾]  │
│ ┌─────────────────────────────────────┐ │
│ │ 📌 标题（粗体 14.5sp）      MD  📎2  │ │
│ │ 预览两行（Markdown 已剥离标记）…      │ │
│ │ 灵感 · 3 分钟前 · 🖼 2               │ │
│ └─────────────────────────────────────┘ │  ← 20dp 圆角、surface、1dp outline
│                                  ╭───╮  │
│                                  │ ＋ │  ← 粉紫渐变 FAB
└──────────────────────────────────╰───╯──┘
```

### 5.3 编辑页（Markdown 模式）

```
┌─────────────────────────────────────────┐
│ ‹  已保存 · 128 字   [ 编辑 | 预览 ] [保存]│
│ 标题（16sp 粗体，无边框，可留空）          │
│ ────（短分隔线 outline）                 │
│ ## 副标题（Markdown 源码，15sp，行距+3dp）│  ← 实时语法高亮
│ **粗体** *斜体* `行内代码`               │
│ | 列1 | 列2 |                            │
│ $E=mc^2$  $$\\int_0^1 x^2 dx$$           │
│ ```kotlin                                │
│ fun main() { }                           │
│ ```                                      │
│ 📎 附件 (2)                              │  ← 附件卡片区（正文下方）
│  ┌───────────────────────────────────┐   │
│  │ [PDF] 论文.pdf  1.2 MB  ⋯         │   │
│  │ [ZIP] 资料包.zip 4.5 MB  ⋯        │   │
│  └───────────────────────────────────┘   │
│ ┌──────────────────────────────────────┐ │  ← 底部横向滚动工具栏
│ │ H1 H2 H3 │ B I S ` │ 表格 公式 代码块 │ │
│ │ 引用 列表 任务 │ 链接 图片 附件 表情 │ │
│ └──────────────────────────────────────┘ │
└─────────────────────────────────────────┘
        ↓ 点「预览」
┌─────────────────────────────────────────┐
│ ‹  已保存 · 128 字   [ 编辑 | 预览 ] [保存]│
│  标题（H1 22px 粗体）                     │
│  ▎引用块（primary 竖条 + 浅粉底）         │
│  ┌ 表格（表头浅粉底、描边、横向滚动）┐    │
│  ┌ 代码块（语言标签+复制，高亮）┐         │
│  ┌ KaTeX 公式（矢量排版）┐               │
│  📎 附件卡片 / 图片（本地）                │
└─────────────────────────────────────────┘
```

### 5.4 快速插入面板（底部弹层）

- **表格**：行列步进器 → 单元格输入网格 → 对齐选择 →「插入表格」
- **公式**：行内/块级切换 → LaTeX 输入 + 符号 chips + 模板 → 实时 KaTeX 小预览 →「插入公式」
- **代码块**：语言下拉 → 多行代码输入 →「插入代码块」
- **附件**：点击直接调起系统文件选择器（无弹层）；在「表情/颜文字/贴纸」面板中保持原三 tab 设计

### 5.5 导出流程

- 更多菜单 →「导出 Markdown / 导出 PDF」→ 系统文件选择器 / 系统打印面板
- 系统保存面板默认文件名：`<笔记标题或「未命名笔记」>.md` / `.pdf`

### 5.6 设置页

分组卡片：外观 / 快捷预设 / 背景 / 输入 / 数据 / 关于。滑块、底部弹层单选、`MaterialSwitch`。

### 5.7 回收站 / 局域网分享 / 协议 / 引导

- 回收站：顶栏「回收站」+ 副标题「彻底删除后无法找回 · 30 天后自动清理」；卡片带「恢复」「删除」按钮；底栏「清空回收站」
- 局域网分享：状态卡（运行中绿色圆点 + 地址 + 复制；已停止灰色）+ 主按钮 开启/关闭 + 说明
- 协议页：微涟卡片分段排版，底部「同意并继续」/「不同意」
- 引导页：4 页卡片式，自绘图标，底部圆点指示器 + 「下一步 / 开始写吧」

---

## 6. 技术架构

### 6.1 总体与依赖
- 单模块 Gradle：`AGP 8.5.2`、`Kotlin 1.9.24`、`Gradle 8.7`、`JDK 17`、`compileSdk/targetSdk 34`、`minSdk 25`
- 纯 View 体系（非 Compose）；微涟 M3 的 `WeilianUi.kt` / `WeilianDialogs.kt` 从 `手机Ftp访问工具` 迁移适配
- 基础依赖：`androidx.core:core-ktx:1.12.0`、`androidx.appcompat:appcompat:1.6.1`、`androidx.activity:activity-ktx:1.8.2`、`androidx.recyclerview:recyclerview:1.3.2`、`androidx.lifecycle:lifecycle-runtime-ktx:2.7.0`、`com.google.android.material:material:1.11.0`、`org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3`；测试 `junit:junit:4.13.2`
- **编辑态高亮依赖（保留）**：

```gradle
// Markwon 4.6.2 · Apache-2.0
implementation 'io.noties.markwon:core:4.6.2'
implementation 'io.noties.markwon:editor:4.6.2'   // 仅用编辑高亮；预览由本地 WebView 渲染
```

- **预览渲染前端库（打包进 assets/web，不联网）**——已通过 npmmirror 确认版本与许可证：

| 库 | 版本 | 许可证 | 用途 |
|---|---|---|---|
| markdown-it | 15.3.0 | MIT | Markdown/GFM 解析与 HTML 生成（`linkify`、`typographer` 关闭或按需） |
| KaTeX | 0.19.6 | MIT | 数学公式渲染（本地字体/CSS，离线） |
| highlight.js | 11.13.0 | BSD-3-Clause | 代码块语法高亮（common 语言包） |
| KaTeX markdown-it 插件 | `@vscode/markdown-it-katex 1.1.2` 或 `@mdit/plugin-katex 1.2.1`（均 MIT；实现时以 Node 实测兼容性选定并锁定版本） | MIT | 把 `$…$`/`$$…$$` 转成 KaTeX 渲染 |

- 不引入 PDF 库（走 Android 官方 `PrintManager` + `WebView.createPrintDocumentAdapter`）；不引入 jlatexmath（GPL-2.0，与 GPL-3.0 不兼容）；不引入 Compose 库

### 6.2 关键模块

| 包 | 职责 |
|---|---|
| `data` | `Models`（含 `Attachment`）、`Json`（自研轻量 JSON）、`NoteCodec`（v1/v2 兼容）、`NoteStore`（原子读写、回收站清理、孤儿清理）、`SettingsStore`、`Presets`、`Backgrounds`、`PinkBackup`（ZIP 含附件）、`StickerStore` |
| `attachments`（新增） | `AttachmentStore`（添加/复制/打开/移除/重命名/清理）、`AttachmentIcons`（自绘类型图标映射）、`FileProvider` 配置 |
| `md` | `MarkdownActions`（标题切换、选区包裹、表格生成与转义、公式插入、代码块插入/替换）、`MarkdownPreview`（纯文本剥离/摘要/字数）、`WeilianMarkdownEditor`（Markwon editor 高亮封装）、`RichToMarkdown`（旧 rich → md） |
| `preview`（新增） | `MarkdownPreviewView`（WebView 封装，离线加载 assets/web、JS Bridge：ready/openLink/copyCode/openAttachment/theme/scale）、`PreviewAssets`（`shouldInterceptRequest` 映射 `https://pinknote.local/media/...` 到 images/stickers/attachments 与 assets）、`PreviewHtml`（生成文档 HTML 与主题变量 JSON） |
| `export`（新增） | `MarkdownExporter`（单篇 .md、全部 .md zip）、`PdfExporter`（WebView → PrintManager 系统打印/保存 PDF）、`PlainTextExporter`、`HtmlExporter`（WebView 取渲染后 HTML，P1） |
| `ui/design` | `WeilianUi.kt`、`WeilianDialogs.kt` |
| `ui` | `MainActivity`、`EditorActivity`、`SettingsActivity`、`TrashActivity`、`LanShareActivity`、`AgreementActivity`、`TutorialActivity`、`ChangelogActivity` |
| `ui/sheets`（新增） | `TableEditSheet`（表格编辑器）、`FormulaEditSheet`（公式编辑器+小预览）、`CodeBlockEditSheet`（代码块编辑器）——均基于 `WeilianDialogs` 的底部弹层风格 |
| `ui/widget` | `RichEditText`（rich 兼容）、`StickerView`、`MarkdownToolBar`（横向滚动工具栏）、`AttachmentRow`（附件卡片） |
| `net` | `LanShareServer`（HTTP：页面壳 + 复用 assets/web 渲染；`/att/{id}` 附件下载；`/backup`） |
| `util` | 时间格式化、文本工具、剪贴板、崩溃日志 |

### 6.3 关键流程

- **保存**：编辑 → 防抖 → 1s 自动保存；`NoteStore.save(book)`：序列化 → `notes.json.tmp` → 原子替换
- **预览渲染**：`loadDataWithBaseURL("https://pinknote.local/", previewHtml, "text/html", "utf-8", null)`；`shouldInterceptRequest` 只放行 `pinknote.local` 的本地映射与 `android_asset`，其余请求返回 403 空响应；外链点击 → `onOpenLink` → 系统浏览器；`setJavaScriptEnabled(true)` 仅用于本地渲染，页面不拼接未转义用户 HTML（markdown-it `html:false`，公式由 KaTeX 生成 DOM）
- **编辑高亮**：`MarkwonEditorTextWatcher.withPreRender`（后台线程预渲染）+ `punctuationSpan` 着色；`EditHandler` 做粗体/斜体/删除线/行内代码的实时样式
- **表格**：`MarkdownActions.buildTable(rows, cols, aligns, cells)` → GFM 文本；转义 `|` → `\|`、换行 → `<br>`、表头与对齐行
- **公式**：`MarkdownActions.wrapFormula(latex, block)` → `$…$` / `$$…$$`；KaTeX `throwOnError:false`
- **代码块**：`MarkdownActions.buildCodeBlock(lang, code)` → 围栏；光标在围栏内时回填
- **PDF 导出**：`PdfExporter` 生成离线 HTML（浅色打印样式 + `@page`）→ 隐藏/离屏 WebView 加载 → `onReady` 后 `PrintManager.print(jobName, webView.createPrintDocumentAdapter(jobName), PrintAttributes)` → 系统「保存为 PDF」→ 回调提示
- **.md 导出**：`ACTION_CREATE_DOCUMENT` → `contentResolver.openOutputStream(uri)` 写入 UTF-8 Markdown 原文
- **附件**：`ACTION_OPEN_DOCUMENT` 多选 → `AttachmentStore.add(uri)` 复制到 `filesDir/attachments/`（流式拷贝、计算 size、MIME 取 ContentResolver 或扩展名兜底）→ 更新笔记 → 保存；打开走 `FileProvider.getUriForFile` + `ACTION_VIEW` + `FLAG_GRANT_READ_URI_PERMISSION`
- **备份**：ZIP（manifest + notes.json + images + stickers + attachments）；导入先校验再合并，失败不改现有数据
- **局域网分享**：`LanShareServer` 绑定 `0.0.0.0:port`（默认 8765，可关），只分享非回收站笔记；Web 详情页复用 assets/web 前端渲染（KaTeX/高亮/表格与 App 预览一致），附件走 `/att/{id}`

### 6.4 开源选型调研（v1.2 汇总）

**① 本机既有实现（chat.windows.yiman · `src/components/Markdown.tsx`）**
- `react-markdown 9.0.3` + `remark-gfm 4.0.0` + `remark-math 6.0.0` + `rehype-katex 7.0.1` + `highlight.js 11.11.1` + `katex 0.16.22`
- 借鉴点：代码块「语言标签 + 复制」、外链新窗口、表格横向滚动、GFM + KaTeX 公式能力。Web 栈无法直接用于原生 Android。

**② 渲染/编辑候选对比**

| 候选 | 形态 | 许可证 | 状态/结论 |
|---|---|---|---|
| markdown-it + KaTeX + highlight.js（自组本地 assets） | WebView 内 JS 渲染 | MIT / MIT / BSD-3-Clause（插件 MIT） | npmmirror 均可得；**采用为预览渲染方案**（与 yiman 能力对齐：GFM、KaTeX、代码高亮、复制按钮） |
| markdown-it-android（imcloudfloating） | WebView + markdown-it + highlight.js + KaTeX 的封装库 | MIT | 2021 年停更、JitPack、Star 少；**不引库**，只作为架构参照 |
| Markwon 4.6.2（noties/Markwon） | 原生 Spannable，无 WebView；含 editor 编辑高亮 | Apache-2.0 | 渲染预览因公式需求让位给 WebView；**保留 core + editor 做源码编辑高亮** |
| Markwon ext-latex + jlatexmath-android 0.2.0 | 原生 LaTeX | **GPL-2.0（与 GPL-3.0 不兼容）** | **排除** |
| Markor（gsantner/markor） | 完整 Markdown 编辑器 App（原生 EditText 高亮 + 工具栏 + 预览） | Apache-2.0（官方 LICENSE.txt） | 借鉴交互模式，不整包搬运 |
| Compose 系（compose-markdown / compose-rich-editor / MarkdownTwain） | Compose | Apache-2.0 等 | 与 View 体系不一致，**不采用** |

**③ PDF 导出候选**

| 方案 | 说明 | 结论 |
|---|---|---|
| Android 官方 `PrintManager` + `WebView.createPrintDocumentAdapter()` | 系统打印框架完成分页/字体/中文；用户在系统面板「保存为 PDF」；无需存储权限；Android 7.1+ 可用 | **v1.0 采用**（官方文档：developer.android.com/training/printing/html-docs） |
| WebViewToPdf（amir-asdp）/ ConvertWebViewToPdf（pramodkr123） | JitPack 小库，直接写 PDF 到外部存储；依赖 `requestLegacyExternalStorage` / 存储权限（API 33 以下） | 不适合 API 34 分区存储与新权限模型；**不引库** |
| 自研 `PdfDocument` 分页（WebView 离屏测量 + 逐页绘制） | 可直接写文件到用户选定路径；长内容分页/表格跨页处理复杂 | **P1 增强**，v1.0 以官方打印为准 |

**④ 已知限制（如实说明）**
- 预览依赖系统 WebView（Android 7.1+ 内置，极少数被禁用/剥离的设备不可用 → 明确报错提示）
- PDF 由系统打印面板完成「保存为 PDF」，会弹出系统界面；不同厂商 ROM 的保存入口文字略有差异
- KaTeX 支持常用 LaTeX 子集，复杂宏包/自定义宏不支持，按红色原文显示
- Markwon editor 在编辑态对表格/公式整块按标点着色（官方限制），不影响预览
- 公式小预览与 PDF 均离线（无任何网络字体/资源）

### 6.5 安全与隐私
- 应用仅申请 `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`（局域网分享用）；附件/图片用 SAF 选择，读取后复制进私有目录，不申请存储权限
- `allowBackup="false"`；`usesCleartextTraffic` 不全局放开，用 `network_security_config` 仅允许局域网明文
- 预览 WebView：仅本地资产与 `pinknote.local` 拦截映射；`html:false` 避免注入脚本；外链/附件点击由宿主处理；不加载网络图片
- 不收集任何数据、无统计/广告/崩溃上报 SDK；崩溃日志仅本机私有目录
- 密钥、`keystore.properties`、`local.properties`、签名文件不入库

---

## 7. 工程结构（拟）

```
PinkNotePro/
├─ 00-框架-待批阅.md
├─ README.md / CHANGELOG.md / LICENSE (GPL-3.0) / .gitignore
├─ build.gradle / settings.gradle / gradle.properties
├─ keystore.properties（不提交） / local.properties（不提交）
├─ docs/ 用户协议.md · 免责声明.md · 版权与开源许可.md · 设计规范（微涟 M3）.md · Markdown 与导出能力说明.md · 测试报告.md
├─ keystore/ pinknotepro-release.jks（不提交）
├─ dist/ PinkNotePro-v1.0.0.apk · SHA256.txt
└─ app/
   ├─ build.gradle
   └─ src/
      ├─ main/AndroidManifest.xml
      ├─ main/java/com/manyi/pinknotepro/…（见 §6.2）
      ├─ main/assets/web/  preview.html · markdown-it.min.js · katex.min.js · katex.min.css · fonts/* · highlight.min.js · hljs-*.css · markdown-it-katex 插件 · weilian-md.css · preview.js
      ├─ main/assets/docs/（应用内协议、免责声明、更新日志、开源许可、引导文案）
      ├─ main/res/…（values/colors.xml、values-night/colors.xml、values/themes.xml、drawable 自绘图标、mipmap 自适应图标、xml 规则、anim 转场）
      └─ test/java/com/manyi/pinknotepro/…（JVM 测试：JSON、编解码、MarkdownActions（表格/公式/代码块/标题包裹）、摘要/字数、附件模型、备份 ZIP、回收站、导出命名/清洗、设置钳制）
```

---

## 8. 构建与测试计划

### 8.1 构建
- 环境：`JAVA_HOME=C:\Program Files\Java\jdk-17`，`GRADLE_USER_HOME=D:\我的资料\deepseekWork\运行库和sdk\gradle-home`，Gradle `D:\我的资料\deepseekWork\运行库和sdk\gradle-8.7\bin\gradle.bat`，SDK `D:\我的资料\deepseekWork\运行库和sdk\android-sdk`（AGP 8.5.2 缓存与 android-34 已就位）
- 新增依赖：Markwon core+editor（镜像已确认 200）；前端 JS/CSS 从 npmmirror 下载官方 dist（多线程，记录来源与版本到 `docs/版权与开源许可.md`）
- 命令：`gradle :app:testDebugUnitTest :app:assembleRelease --offline`（缺依赖时联网走阿里云镜像 / npmmirror）
- 签名：项目内新生成 `pinknotepro-release.jks`（RSA 4096，本地保存，不提交）

### 8.2 测试与验收
- JVM 单元测试：JSON 往返、Note v1/v2 编解码、`[[img:...]]` 兼容、MarkdownActions（H1/H2/H3 切换、粗体/斜体/删除线/行内代码包裹与取消、表格生成与 `|`/换行转义、公式行内/块级、代码块生成/替换）、Markdown 摘要与字数、附件模型与假存储、ZIP 备份含附件还原、回收站过滤与 30 天清理、导出文件名清洗、设置钳制
- 前端渲染 JavaScript 逻辑用 Node 实测：markdown-it + KaTeX 渲染常见样例（标题/副标题/表格/行内块级公式/代码块/任务列表/链接/图片），验证输出含 KaTeX HTML 与 hljs class
- 真机/模拟器（若有）：预览切换、表格/公式/代码块插入、附件多选添加与打开、导出 .md（SAF）、导出 PDF（系统打印面板保存）、局域网网页渲染
- 无设备时如实写明「未做真机验证」，不伪造截图
- 静态验收：`aapt2 dump badging`、`apksigner verify --print-certs`、APK 内容清单（确认无第三方角色素材、无统计 SDK、assets/web 完整）

---

## 9. 交付物

1. 完整可构建工程 `PinkNotePro/`
2. 签名 APK `dist/PinkNotePro-v1.0.0.apk` + `SHA256.txt`
3. `README.md`、`CHANGELOG.md`
4. `docs/用户协议.md`、`docs/免责声明.md`、`docs/版权与开源许可.md`（Markwon、commonmark-java、markdown-it、KaTeX、highlight.js、markdown-it-katex 等）、`docs/设计规范（微涟 M3）.md`、`docs/Markdown 与导出能力说明.md`、`docs/测试报告.md`
5. `LICENSE`（GPL-3.0）
6. GitHub 私人仓库 `PinkNotePro`（源码 + Release 附件 APK）
7. 应用内：用户协议/免责声明页、更新日志、关于页（ManYi（LuLu）· womanyi2023@outlook.com）、开源许可页

---

## 10. 需要你批阅的点

1. **渲染路线调整（v1.2 关键变化）**：为支持 **KaTeX 公式**，预览改为 **本地离线 WebView**（assets 内置 markdown-it + KaTeX + highlight.js，不联网），编辑仍是原生 Markdown 源码 + Markwon editor 高亮 + 工具栏 —— 同意吗？
2. **PDF 导出方式**：v1.0 走 Android 官方打印框架（`PrintManager` → 系统面板「保存为 PDF」），稳定、中文/分页/公式最好；直接静默写文件列为 P1 —— 接受吗？
3. **附件范围**：任意类型文件（SAF 多选、复制进私有目录、单文件 ≤ 50MB、点击系统应用打开、预览/备份/局域网页包含、彻底删除同步清理、PDF 只列清单）—— 认可吗？50MB 上限是否要改？
4. **表格/公式/代码块编辑器**：表格弹层支持行列+每列对齐+单元格输入；公式弹层支持行内/块级+符号 chips+实时小预览；代码块弹层支持语言选择+多行输入；H1/H2/H3 一键标题副标题 —— 还缺什么快捷项吗？
5. **命名**：显示名 `PinkNote Pro`、仓库 `PinkNotePro`、包名 `com.manyi.pinknotepro`、首版 `1.0.0` —— 可以吗？
6. **设计统一**：只保留微涟 M3 浅/深一套体系 —— 同意吗？
7. **贴图版权**：不搬运旧版角色贴图，改为 12 枚原创微涟风贴纸 + 用户可导入 —— 可以吗？
8. **其余 P0**：回收站（30 天）、多选批处理、含图片/附件的 ZIP 备份、兼容导入旧版 `.pinknote`、微涟风局域网分享 —— 认可吗？
9. **明确不做**：云同步、账号、AI、应用锁/加密、付费、WYSIWYG 可视化编辑器、LaTeX 全量宏包 —— OK 吗？
10. **Markdown 与旧版富文本**：新建默认 Markdown；旧版导入的 rich 保留原样可编辑并支持「转换为 Markdown」—— 还是全部强制统一为 Markdown？
11. **发布方式**：本地签名 → GitHub 私人仓库 `PinkNotePro`（GPL-3.0）→ Release 附件 APK —— 照旧吗？

---

> 批阅通过后即按本框架开工；实现中如需偏离框架，会在 `CHANGELOG.md` 与更新说明中注明原因。
