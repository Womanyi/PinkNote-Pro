package com.manyi.pinknotepro.data

/**
 * Markdown 编辑动作与纯文本工具（纯 Kotlin，无 Android 依赖，JVM 单元测试直接覆盖）。
 * 所有会修改文本的函数返回 EditOp（新文本 + 新选区），由调用方写回 EditText 并保持撤销栈。
 */
object MarkdownActions {

    data class EditOp(val text: String, val selStart: Int, val selEnd: Int)

    private val IMG_REF = Regex("\\[\\[img:([^\\]|]+)(?:\\|([^\\]]*))?]]")
    private val MD_IMAGE = Regex("!\\[([^\\]]*)]\\(([^)]*)\\)")
    private val MD_LINK = Regex("\\[([^\\]]+)]\\(([^)]*)\\)")
    private val FENCE_LINE = Regex("^\\s*(```+|~~~+)")
    private val HEADING_PREFIX = Regex("^(\\s*)(#{1,6})(\\s+)")
    private val HR_LINE = Regex("^\\s*([-*_]\\s*){3,}$")
    private val TABLE_SEP = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
    private val HTML_TAG = Regex("<[^>]+>")

    // ------------------------------------------------------------------ 纯文本

    /** 把 Markdown 源码转成纯文本（用于摘要、搜索、字数、纯文本导出）。 */
    fun toPlainText(md: String): String {
        var s = md.replace("\r\n", "\n").replace('\r', '\n')
        // 去掉围栏标记行（保留代码内容）
        s = s.lines().filterNot { FENCE_LINE.containsMatchIn(it) }.joinToString("\n")
        // 旧版图片引用标记
        s = IMG_REF.replace(s, " [图片] ")
        // Markdown 图片 ![alt](url) → alt（空则 [图片]）
        s = MD_IMAGE.replace(s) { m -> m.groupValues[1].ifBlank { "[图片]" } }
        // 链接 [text](url) → text
        s = MD_LINK.replace(s) { it.groupValues[1] }
        val out = StringBuilder()
        for (raw in s.lines()) {
            var line = raw
            // 分割线整行丢弃
            if (HR_LINE.matches(line)) continue
            // 表格分隔行丢弃
            if (TABLE_SEP.matches(line)) continue
            // 标题前缀
            line = line.replace(Regex("^\\s{0,3}#{1,6}\\s+"), "")
            // 引用前缀
            line = line.replace(Regex("^\\s*(>\\s?)+"), "")
            // 任务列表标记
            line = line.replace(Regex("^\\s*[-*+]\\s+\\[[ xX]]\\s+"), "")
            // 无序 / 有序列表标记
            line = line.replace(Regex("^\\s*[-*+]\\s+"), "")
            line = line.replace(Regex("^\\s*\\d+\\.\\s+"), "")
            // 表格行：去掉行首尾管道符，内部管道换空格
            if (line.contains('|')) {
                line = line.replace("|", " ")
            }
            out.append(line).append('\n')
        }
        s = out.toString()
        // 行内代码 / 公式 / 强调符号
        s = Regex("`+([^`]*)`+").replace(s) { it.groupValues[1] }
        s = s.replace("$$", "").replace("$", "")
        s = s.replace("**", "").replace("__", "").replace("~~", "")
        s = Regex("(?<![\\w*])\\*((?:(?!\\*).)+)\\*(?![\\w*])").replace(s, "$1")
        s = Regex("(?<![\\w_])_((?:(?!_).)+)_(?![\\w_])").replace(s, "$1")
        s = HTML_TAG.replace(s, "")
        s = s.lines().joinToString("\n") { it.trim() }
        s = Regex("\n{3,}").replace(s, "\n\n").trim()
        return s
    }

    fun plainFirstLine(md: String): String {
        val plain = toPlainText(md)
        val first = plain.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return if (first.length > 24) first.take(24) + "…" else first
    }

    /**
     * 自动识别标题：优先取正文中第一个一级标题（跳过围栏代码块里的 `#` 注释），
     * 没有 H1 时退回第一行非空正文（去 Markdown 标记）。最长 24 字，超出以省略号结尾。
     */
    fun autoTitle(md: String): String {
        val h1 = firstHeading(md, 1)
        if (!h1.isNullOrBlank()) return if (h1.length > 24) h1.take(24) + "…" else h1
        return plainFirstLine(md)
    }

    /** 返回正文中第一个指定级别 ATX 标题的纯文本（不进入 fenced code block）。 */
    fun firstHeading(md: String, level: Int = 1): String? {
        val text = md.replace("\r\n", "\n").replace('\r', '\n')
        var fenceChar = '\u0000'
        var fenceLen = 0
        val openFence = Regex("^\\s*(`{3,}|~{3,})")
        val heading = Regex("^\\s{0,3}(#{1,6})\\s+(.*?)\\s*#*\\s*$")
        for (line in text.lines()) {
            val trimmed = line.trim()
            if (fenceLen > 0) {
                if (trimmed.length >= fenceLen && trimmed.all { it == fenceChar }) fenceLen = 0
                continue
            }
            val fm = openFence.find(line)
            if (fm != null) {
                val f = fm.groupValues[1]
                fenceChar = f[0]
                fenceLen = f.length
                continue
            }
            val m = heading.find(line) ?: continue
            if (m.groupValues[1].length != level) continue
            val plain = toPlainText(m.groupValues[2]).replace(Regex("\\s+"), " ").trim()
            if (plain.isNotEmpty()) return plain
        }
        return null
    }

    fun previewOf(body: String, maxChars: Int = 80): String {
        val plain = toPlainText(body).replace(Regex("\\s+"), " ").trim()
        return if (plain.length <= maxChars) plain else plain.take(maxChars).trimEnd() + "…"
    }

    /** 字数（不含空白）。 */
    fun wordCount(md: String): Int = toPlainText(md).count { !it.isWhitespace() }

    fun lineCount(md: String): Int = if (md.isEmpty()) 0 else md.count { it == '\n' } + 1

    fun imageCount(body: String): Int = IMG_REF.findAll(body).count() + MD_IMAGE.findAll(body).count()

    // ------------------------------------------------------------------ 行 / 标题

    fun lineStart(text: String, pos: Int): Int {
        var p = pos.coerceIn(0, text.length)
        while (p > 0 && text[p - 1] != '\n') p--
        return p
    }

    fun lineEnd(text: String, pos: Int): Int {
        var p = pos.coerceIn(0, text.length)
        while (p < text.length && text[p] != '\n') p++
        return p
    }

    /** 当前行已有的标题级别（0 表示不是标题）。 */
    fun headingLevelAt(text: String, pos: Int): Int {
        val st = lineStart(text, pos)
        val en = lineEnd(text, pos)
        val m = HEADING_PREFIX.find(text.substring(st, en)) ?: return 0
        return m.groupValues[2].length
    }

    /**
     * 设置/切换当前行的标题级别（H1/H2/H3…）。
     * 已是同级 → 去掉前缀；否则替换为指定级别；原行无前缀 → 行首加 "#"×level + 空格。
     */
    fun toggleHeading(text: String, selStart: Int, selEnd: Int, level: Int): EditOp {
        val lv = level.coerceIn(1, 6)
        val a = selStart.coerceIn(0, text.length)
        val b = selEnd.coerceIn(a, text.length)
        val firstStart = lineStart(text, a)
        val lastPos = if (b > a) b - 1 else a
        val lastEnd = lineEnd(text, lastPos)
        val block = text.substring(firstStart, lastEnd)
        val lines = block.split("\n")
        // 选区覆盖的所有行都已是该级别 → 全部取消；否则全部设为该级别（支持多行/整段选中）
        val allSame = lines.all { line ->
            val m = HEADING_PREFIX.find(line)
            m != null && m.groupValues[2].length == lv
        }
        val target = if (allSame) 0 else lv
        val newLines = lines.map { line -> setHeadingOnLine(line, target) }
        val newBlock = newLines.joinToString("\n")
        val newText = text.substring(0, firstStart) + newBlock + text.substring(lastEnd)
        val delta = newBlock.length - block.length
        val ns = (a + delta).coerceIn(firstStart, firstStart + newBlock.length)
        val ne = if (b == a) ns else (b + delta).coerceIn(ns, firstStart + newBlock.length)
        return EditOp(newText, ns, ne)
    }

    private fun setHeadingOnLine(line: String, level: Int): String {
        val m = HEADING_PREFIX.find(line)
        val indent = m?.groupValues?.get(1) ?: line.takeWhile { it == ' ' || it == '\t' }
        val rest = if (m != null) line.substring(m.range.last + 1) else line.substring(indent.length)
        return if (level <= 0) indent + rest else indent + "#".repeat(level.coerceIn(1, 6)) + " " + rest
    }

    /** 把指定行（0 起）设置为标题级别 level；0 表示正文（去掉标题前缀）。供查看模式回写使用。 */
    fun setHeadingAtLine(text: String, lineIndex: Int, level: Int): String {
        val lines = text.split("\n").toMutableList()
        if (lineIndex !in lines.indices) return text
        lines[lineIndex] = setHeadingOnLine(lines[lineIndex], level)
        return lines.joinToString("\n")
    }

    /**
     * 查看模式下：在 startLine..endLine 的源码范围内按纯文本查找 selected，并用 left/right 包裹。
     * 找不到（例如选区跨越了已有标记的边界）返回 null。
     */
    fun wrapTextInLines(text: String, startLine: Int, endLine: Int, selected: String, left: String, right: String = left): String? {
        val lines = text.split("\n").toMutableList()
        if (startLine !in lines.indices) return null
        val last = endLine.coerceIn(startLine, lines.size - 1)
        val block = (startLine..last).joinToString("\n") { lines[it] }
        val needle = selected.trim(' ', '\n', '\t', '\u00a0')
        if (needle.isEmpty()) return null
        var target = needle
        var idx = block.indexOf(target)
        if (idx < 0) {
            val collapsed = needle.replace(Regex("\\s+"), " ")
            idx = block.indexOf(collapsed)
            if (idx >= 0) target = collapsed
        }
        if (idx < 0) return null
        val replaced = wrap(block, idx, idx + target.length, left, right).text
        val newLines = replaced.split("\n")
        for (k in last downTo startLine) lines.removeAt(k)
        lines.addAll(startLine, newLines)
        return lines.joinToString("\n")
    }

    // ------------------------------------------------------------------ 选区包裹

    /**
     * 以 left/right 包裹选区或取消包裹。
     * - 选区本身带标记：去掉
     * - 选区外侧紧邻成对标记：去掉
     * - 否则加标记；空选区时插入成对标记并把光标放中间
     */
    fun wrap(text: String, selStart: Int, selEnd: Int, left: String, right: String = left): EditOp {
        val a = selStart.coerceIn(0, text.length)
        val b = selEnd.coerceIn(a, text.length)
        val selected = text.substring(a, b)
        if (a < b && selected.length >= left.length + right.length &&
            selected.startsWith(left) && selected.endsWith(right)
        ) {
            val inner = selected.substring(left.length, selected.length - right.length)
            val newText = text.substring(0, a) + inner + text.substring(b)
            return EditOp(newText, a, a + inner.length)
        }
        if (a < b && a >= left.length && b + right.length <= text.length &&
            text.regionMatches(a - left.length, left, 0, left.length) &&
            text.regionMatches(b, right, 0, right.length)
        ) {
            val newText = text.substring(0, a - left.length) + selected + text.substring(b + right.length)
            return EditOp(newText, a - left.length, a - left.length + selected.length)
        }
        val newText = text.substring(0, a) + left + selected + right + text.substring(b)
        return if (a == b) EditOp(newText, a + left.length, a + left.length)
        else EditOp(newText, a + left.length, a + left.length + selected.length)
    }

    fun wrapBold(text: String, a: Int, b: Int): EditOp = wrap(text, a, b, "**", "**")
    fun wrapItalic(text: String, a: Int, b: Int): EditOp = wrap(text, a, b, "*", "*")
    fun wrapStrike(text: String, a: Int, b: Int): EditOp = wrap(text, a, b, "~~", "~~")
    fun wrapInlineCode(text: String, a: Int, b: Int): EditOp = wrap(text, a, b, "`", "`")

    // ------------------------------------------------------------------ 表格

    fun escapeTableCell(cell: String): String = cell.replace("|", "\\|").replace("\r\n", "\n").replace("\n", "<br>").trim()

    /**
     * 生成 GFM 管道表格。rows 含表头行（≥2），cols 1..8，aligns: 0=左(默认) 1=中 2=右。
     */
    fun buildTable(rows: Int, cols: Int, aligns: List<Int>, cells: List<List<String>>): String {
        val c = cols.coerceIn(1, 8)
        val r = rows.coerceIn(2, 30)
        val sb = StringBuilder()
        for (ri in 0 until r) {
            sb.append('|')
            for (ci in 0 until c) {
                val raw = cells.getOrNull(ri)?.getOrNull(ci).orEmpty()
                sb.append(' ').append(escapeTableCell(raw)).append(" |")
            }
            sb.append('\n')
            if (ri == 0) {
                sb.append('|')
                for (ci in 0 until c) {
                    val a = aligns.getOrNull(ci) ?: 0
                    sb.append(' ').append(
                        when (a) {
                            1 -> ":---:"
                            2 -> "---:"
                            else -> "---"
                        }
                    ).append(" |")
                }
                sb.append('\n')
            }
        }
        return sb.toString().trimEnd('\n')
    }

    // ------------------------------------------------------------------ 表格解析 / 替换（供查看模式与编辑模式回填）

    data class TableData(
        val rows: Int,
        val cols: Int,
        val aligns: List<Int>,
        val cells: List<List<String>>,
        val fullStart: Int,
        val fullEnd: Int,
    )

    private data class LineHit(val start: Int, val end: Int)

    private fun lineHits(text: String): List<LineHit> {
        val out = ArrayList<LineHit>()
        var i = 0
        while (i <= text.length) {
            val st = i
            while (i < text.length && text[i] != '\n') i++
            out.add(LineHit(st, i))
            if (i < text.length) i++ else break
        }
        return out
    }

    /** 按 GFM 规则切分一行表格的单元格（尊重 \| 转义）。 */
    private fun splitTableRow(line: String): List<String> {
        var t = line.trim()
        if (t.startsWith("|")) t = t.substring(1)
        if (t.endsWith("|")) {
            // 结尾是转义的 \| 时不算行尾管道
            var bs = 0
            var k = t.length - 2
            while (k >= 0 && t[k] == '\\') { bs++; k-- }
            if (bs % 2 == 0) t = t.substring(0, t.length - 1)
        }
        val cells = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < t.length) {
            val ch = t[i]
            if (ch == '\\' && i + 1 < t.length && t[i + 1] == '|') {
                sb.append('|'); i += 2; continue
            }
            if (ch == '|') {
                cells.add(sb.toString().trim()); sb.setLength(0)
            } else sb.append(ch)
            i++
        }
        cells.add(sb.toString().trim())
        return cells
    }

    private fun alignValue(cell: String): Int {
        val t = cell.trim()
        val left = t.startsWith(":")
        val right = t.endsWith(":")
        return when {
            left && right -> 1
            right -> 2
            left -> 0
            else -> 0
        }
    }

    private fun decodeCellText(s: String): String =
        s.replace("<br/>", "\n").replace("<br />", "\n").replace("<br>", "\n")

    /** 文档中所有 GFM 表格的 [起始行, 结束行] 索引（跳过围栏代码块）。 */
    private fun tableLineRanges(text: String): List<Pair<Int, Int>> {
        val hits = lineHits(text)
        val out = ArrayList<Pair<Int, Int>>()
        var i = 0
        var inFence = false
        var fenceChar = '`'
        var fenceLen = 0
        while (i < hits.size) {
            val line = text.substring(hits[i].start, hits[i].end)
            val fm = Regex("^\\s*(`{3,}|~{3,})").find(line)
            if (fm != null) {
                val f = fm.groupValues[1]
                if (!inFence) {
                    inFence = true; fenceChar = f[0]; fenceLen = f.length
                } else if (f[0] == fenceChar && f.length >= fenceLen && line.trim().all { it == fenceChar }) {
                    inFence = false
                }
                i++
                continue
            }
            if (inFence) { i++; continue }
            if (i + 1 < hits.size) {
                val header = line
                val sep = text.substring(hits[i + 1].start, hits[i + 1].end)
                if (header.contains('|') && TABLE_SEP.matches(sep)) {
                    val sepCells = splitTableRow(sep).size
                    var last = i + 1
                    var k = i + 2
                    while (k < hits.size) {
                        val rowLine = text.substring(hits[k].start, hits[k].end)
                        if (rowLine.isBlank() || !rowLine.contains('|')) break
                        if (Regex("^\\s*(`{3,}|~{3,})").containsMatchIn(rowLine)) break
                        last = k
                        k++
                    }
                    if (sepCells >= 1) {
                        out.add(i to last)
                        i = last + 1
                        continue
                    }
                }
            }
            i++
        }
        return out
    }

    private fun parseTableAt(text: String, hits: List<LineHit>, firstLine: Int, lastLine: Int, sepCells: Int): TableData {
        val start = hits[firstLine].start
        val end = hits[lastLine].end
        val headerCells = splitTableRow(text.substring(hits[firstLine].start, hits[firstLine].end))
        val sepLine = text.substring(hits[firstLine + 1].start, hits[firstLine + 1].end)
        val sepList = splitTableRow(sepLine)
        val cols = minOf(maxOf(headerCells.size, sepList.size), 8).coerceAtLeast(1)
        val aligns = (0 until cols).map { alignValue(sepList.getOrElse(it) { "---" }) }
        val cellRows = ArrayList<List<String>>()
        cellRows.add((0 until cols).map { decodeCellText(headerCells.getOrElse(it) { "" }) })
        for (ln in firstLine + 2..lastLine) {
            val raw = splitTableRow(text.substring(hits[ln].start, hits[ln].end))
            cellRows.add((0 until cols).map { decodeCellText(raw.getOrElse(it) { "" }) })
        }
        return TableData(cellRows.size, cols, aligns, cellRows, start, end)
    }

    fun countTables(text: String): Int = tableLineRanges(text).size

    /** 光标所在的 GFM 表格（行首 / 单元格 / 行尾均可命中）；不在表格内返回 null。 */
    fun findTableAt(text: String, pos: Int): TableData? {
        val hits = lineHits(text)
        val p = pos.coerceIn(0, text.length)
        for ((first, last) in tableLineRanges(text)) {
            val s = hits[first].start
            val e = hits[last].end
            if (p in s..e) {
                val sepLine = text.substring(hits[first + 1].start, hits[first + 1].end)
                val sepCells = splitTableRow(sepLine).size
                return parseTableAt(text, hits, first, last, sepCells)
            }
        }
        return null
    }

    /**
     * 把文档中第 index 个（从 0 开始，按出现顺序）GFM 表格替换为 newTable。
     * newTable 为空字符串表示删除该表格。找不到时返回 null。
     */
    fun replaceNthTable(text: String, index: Int, newTable: String): String? {
        val hits = lineHits(text)
        val ranges = tableLineRanges(text)
        if (index !in ranges.indices) return null
        val (first, last) = ranges[index]
        val s = hits[first].start
        val e = hits[last].end
        val replacement = newTable.trim().trimEnd('\n')
        return if (replacement.isEmpty()) {
            // 删除表格：顺带合并多出来的空行
            var before = text.substring(0, s).trimEnd('\n')
            var after = text.substring(e).trimStart('\n')
            when {
                before.isEmpty() -> after
                after.isEmpty() -> before
                else -> "$before\n\n$after"
            }
        } else {
            text.substring(0, s) + replacement + text.substring(e)
        }
    }

    fun replaceTableRange(text: String, table: TableData, newTable: String): String {
        val a = table.fullStart.coerceIn(0, text.length)
        val b = table.fullEnd.coerceIn(a, text.length)
        return text.substring(0, a) + newTable.trim().trimEnd('\n') + text.substring(b)
    }

    // ------------------------------------------------------------------ 公式 / 代码块 / 附件

    fun wrapFormula(latex: String, block: Boolean): String {
        val t = latex.trim()
        return if (block) "$$\n$t\n$$" else "\$$t\$"
    }

    fun buildCodeBlock(lang: String, code: String): String {
        val c = code.trimEnd('\n')
        val l = lang.trim().lowercase().filter { it.isLetterOrDigit() || it in "+#.-_" }
        var maxRun = 0
        var cur = 0
        for (ch in c) {
            if (ch == '`') {
                cur++
                if (cur > maxRun) maxRun = cur
            } else cur = 0
        }
        val fence = "`".repeat(maxOf(3, maxRun + 1))
        return "$fence$l\n$c\n$fence"
    }

    data class CodeFence(
        val lang: String,
        val code: String,
        val fullStart: Int,
        val fullEnd: Int,   // exclusive，含结束围栏
    )

    /** 查找光标所在的围栏代码块（``` / ~~~）。光标在开围栏行或内容区均可命中。 */
    fun findCodeFenceAt(text: String, pos: Int): CodeFence? {
        val lines = mutableListOf<IntRange>() // line content ranges (without \n)
        var i = 0
        while (i <= text.length) {
            val st = i
            while (i < text.length && text[i] != '\n') i++
            lines.add(st until i)
            if (i < text.length) i++ else break
        }
        var openLine = -1
        var fenceChar = '`'
        var fenceLen = 0
        var info = ""
        var lineIdx = 0
        while (lineIdx < lines.size) {
            val r = lines[lineIdx]
            val line = text.substring(r.first, r.last + 1)
            if (openLine < 0) {
                val m = Regex("^\\s*(`{3,}|~{3,})\\s*([^`\\s]*)").find(line)
                if (m != null) {
                    openLine = lineIdx
                    val f = m.groupValues[1]
                    fenceChar = f[0]
                    fenceLen = f.length
                    info = m.groupValues[2]
                }
            } else {
                val t = line.trim()
                if (t.length >= fenceLen && t.all { it == fenceChar }) {
                    // found close
                    val fullStart = lines[openLine].first
                    val fullEnd = r.last + 1
                    val contentStart = lines[openLine].last + 2 // after \n
                    if (fullEnd >= contentStart) {
                        var cs = contentStart
                        while (cs < fullEnd && text[cs] == '\n' && cs < lines[openLine].last + 2) cs++
                        val content = if (r.first <= cs) "" else text.substring(cs, r.first - 1).removeSuffix("\n")
                        if (pos in fullStart..fullEnd) {
                            return CodeFence(info, content, fullStart, fullEnd)
                        }
                    }
                    openLine = -1
                    info = ""
                }
            }
            lineIdx++
        }
        // 未闭合的代码块：光标在开围栏之后也算
        if (openLine >= 0) {
            val fullStart = lines[openLine].first
            val fullEnd = text.length
            val contentStart = (lines[openLine].last + 2).coerceAtMost(text.length)
            if (pos in fullStart..fullEnd) {
                val content = if (fullEnd <= contentStart) "" else text.substring(contentStart).removeSuffix("\n")
                return CodeFence(info, content, fullStart, fullEnd)
            }
        }
        return null
    }

    fun replaceRange(text: String, start: Int, end: Int, replacement: String): EditOp {
        val a = start.coerceIn(0, text.length)
        val b = end.coerceIn(a, text.length)
        val newText = text.substring(0, a) + replacement + text.substring(b)
        return EditOp(newText, a + replacement.length, a + replacement.length)
    }

    fun attachmentLink(name: String, id: String): String = "[📎 $name](attachment:$id)"

    fun imageMarkdown(fileName: String, alt: String = "图片"): String = "![$alt]($fileName)"

    fun stickerMarkdown(key: String, alt: String = "贴纸"): String = "![$alt](sticker:$key)"

    // ------------------------------------------------------------------ 旧版富文本 → Markdown

    /** 把旧版 PinkNote 的粗体区间转成 **标记**（从后往前插入，避免区间错位）。 */
    fun fromRichNote(note: Note): String {
        var s = note.body
        val len = s.length
        if (len == 0) return s
        // 旧版 boldRanges 是闭区间（a..b 含 b）；这里统一转成 (start, endExclusive) 的半开区间再插标记
        val ranges = note.boldRanges
            .mapNotNull { r ->
                val a = r.first.coerceIn(0, len)
                val b = (r.last + 1).coerceIn(0, len)
                if (b > a) a to b else null
            }
            .sortedBy { it.first }
        if (ranges.isEmpty()) return s
        // 合并重叠/相邻区间
        val merged = mutableListOf<Pair<Int, Int>>()
        for (r in ranges) {
            if (merged.isNotEmpty() && r.first <= merged.last().second) {
                val lastRange = merged.last()
                merged[merged.size - 1] = lastRange.first to maxOf(lastRange.second, r.second)
            } else {
                merged.add(r)
            }
        }
        val sb = StringBuilder(s)
        for (r in merged.sortedByDescending { it.first }) {
            sb.insert(r.second, "**")
            sb.insert(r.first, "**")
        }
        // 去掉孤立图片标记（若来自旧版 img 标记则原样保留，预览端已兼容）
        return sb.toString()
    }
}
