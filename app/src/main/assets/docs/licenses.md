# 开源许可

PinkNote Pro 使用或借鉴了以下开源项目与成果，在此致谢。各组件的版权与许可归其作者所有，具体以随附 / 仓库内 LICENSE 文本为准。

## 本项目

- **PinkNote Pro** — 作者 **ManYi（LuLu）**，邮箱 womanyi2023@outlook.com
- 许可：**GNU General Public License v3.0**（GPL-3.0）
- 设计系统：**微涟 M3**（由 ManYi（LuLu）设计与实现，沿用自同作者的 Android 作品，统一浅色 / 暮色令牌、圆角卡片与轻动效）

## 运行时依赖

| 组件 | 版本 | 用途 | 许可证 | 版权 |
|---|---|---|---|---|
| Markwon（`io.noties.markwon:core`、`editor`） | 4.6.2 | Markdown 编辑态实时语法高亮（Android 原生 Spannable） | Apache-2.0 | © 2019 Dimitry Ivanov (legal@noties.io) |
| commonmark-java（`com.atlassian.commonmark:commonmark` 及扩展） | 0.13.0 | Markwon 的 Markdown 解析内核 | BSD-2-Clause | © Atlassian / Robin Stocker 等贡献者 |
| markdown-it | 15.3.0 | 预览端 GFM Markdown → HTML（本地 assets） | MIT | © 2014-2024 Vitaly Puzrin, Alex Kocharin |
| KaTeX | 0.19.6 | 数学公式渲染（本地 assets，含字体） | MIT | © 2013-2024 Khan Academy 及贡献者 |
| highlight.js | 11.11.1 | 代码块语法高亮（本地 assets，common 语言集） | BSD-3-Clause | © 2006-2024 Josh Goebel 及贡献者 |
| AndroidX（core-ktx、appcompat、activity-ktx、recyclerview、lifecycle-runtime-ktx 等） | 1.12.0 / 1.6.1 / 1.8.2 / 1.3.2 / 2.7.0 | 基础组件 | Apache-2.0 | © The Android Open Source Project |
| Material Components for Android | 1.11.0 | 主题、MaterialCardView / MaterialButton / Switch 等 | Apache-2.0 | © The Android Open Source Project |
| Kotlin Standard Library / kotlinx.coroutines | 1.9.x / 1.7.3 | 语言与协程运行时 | Apache-2.0 | © JetBrains s.r.o. |

## 调研与借鉴（未直接复制代码）

- **Markor**（gsantner/markor，Apache-2.0）—— 借鉴其「源码编辑 + 语法高亮 + 工具栏 + 预览切换」的离线 Markdown 编辑器交互模式。
- **PinkNote 1.4.0**（同作者 ManYi 的前作）—— 借鉴其功能清单、颜文字 10 类素材与 `.pinknote` 备份兼容思路；界面与渲染全部按微涟 M3 重新设计。
- **chat.windows.yiman**（同作者作品）—— 借鉴其 Markdown 渲染能力清单（GFM、代码块复制、数学公式）与代码块「语言标签 + 复制」交互。
- **markdown-it-android**（imcloudfloating，MIT）—— 仅作为 WebView 渲染方案的架构参照，未引入其库。

## 许可证文本说明

- **Apache-2.0**：http://www.apache.org/licenses/LICENSE-2.0
- **MIT**：许可保留版权声明与许可声明，可按 https://opensource.org/licenses/MIT 获取全文
- **BSD-2-Clause / BSD-3-Clause**：许可保留版权声明、许可声明与条款，可按 https://opensource.org/licenses/BSD-2-Clause 与 https://opensource.org/licenses/BSD-3-Clause 获取全文

APK 的 `assets/web/LICENSE-markdown-it.txt`、`assets/web/LICENSE-katex.txt` 与 `assets/web/LICENSE-highlight.js.txt` 保留了对应组件的许可文本。其余组件许可文本可于各自官方仓库获取。

## 字体与素材

- 应用**不打包任何第三方字体文件**，使用系统 sans-serif 与等宽字体；KaTeX 自带数学字体随 `assets/web/fonts/` 分发（MIT）。
- 内置 12 枚贴纸（樱花、蝴蝶结、爱心、星星、云朵、月亮、小蛋糕、草莓、信封、小灯泡、音符、花束）均由本应用 Canvas 代码原创绘制，不包含任何第三方角色素材。
- 颜文字与 Emoji 字符属于通用文本素材，不涉及专有图形版权。
- 应用图标（微涟渐变 + 折角笔记纸 + 小星星）为原创自绘 Vector / PNG。
