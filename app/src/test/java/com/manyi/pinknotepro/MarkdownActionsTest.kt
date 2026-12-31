package com.manyi.pinknotepro

import com.manyi.pinknotepro.data.MarkdownActions
import com.manyi.pinknotepro.data.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownActionsTest {

    @Test
    fun heading_toggle_add_switch_and_remove() {
        val t = "你好世界"
        val h1 = MarkdownActions.toggleHeading(t, 0, 0, 1)
        assertEquals("# 你好世界", h1.text)
        val h2 = MarkdownActions.toggleHeading(h1.text, 0, 0, 2)
        assertEquals("## 你好世界", h2.text)
        val back = MarkdownActions.toggleHeading(h2.text, 0, 0, 2)
        assertEquals("你好世界", back.text)
    }

    @Test
    fun heading_only_touches_current_line() {
        val t = "第一行\n第二行\n第三行"
        val op = MarkdownActions.toggleHeading(t, 5, 5, 2)
        assertEquals("第一行\n## 第二行\n第三行", op.text)
    }

    @Test
    fun heading_applies_to_all_selected_lines() {
        val t = "第一行\n第二行\n第三行"
        val op = MarkdownActions.toggleHeading(t, 0, t.length, 2)
        assertEquals("## 第一行\n## 第二行\n## 第三行", op.text)
        val back = MarkdownActions.toggleHeading(op.text, 0, op.text.length, 2)
        assertEquals("第一行\n第二行\n第三行", back.text)
    }

    @Test
    fun set_heading_at_line_and_wrap_selected_text_in_lines() {
        val t = "Title\n\nHello world today\nSecond line"
        val h1 = MarkdownActions.setHeadingAtLine(t, 0, 1)
        assertEquals("# Title\n\nHello world today\nSecond line", h1)
        assertEquals(t, MarkdownActions.setHeadingAtLine(h1, 0, 0))
        assertEquals("Title\n\nHello **world today**\nSecond line", MarkdownActions.wrapTextInLines(t, 2, 3, "world today", "**", "**"))
        assertEquals("Title\n\nHello *world today*\nSecond line", MarkdownActions.wrapTextInLines(t, 2, 3, "world today", "*", "*"))
        assertEquals("Title\n\nHello ~~world today~~\nSecond line", MarkdownActions.wrapTextInLines(t, 2, 3, "world today", "~~", "~~"))
        assertNull(MarkdownActions.wrapTextInLines(t, 2, 3, "not-there", "**", "**"))
    }

    @Test
    fun wrap_bold_adds_and_removes_markers() {
        val t = "hello world"
        val op = MarkdownActions.wrapBold(t, 0, 5)
        assertEquals("**hello** world", op.text)
        assertEquals(2, op.selStart)
        assertEquals(7, op.selEnd)
        val back = MarkdownActions.wrapBold(op.text, op.selStart, op.selEnd)
        assertEquals("hello world", back.text)
    }

    @Test
    fun wrap_with_markers_inside_selection_removes_them() {
        val t = "a **bold** b"
        val op = MarkdownActions.wrapBold(t, 2, 10)
        assertEquals("a bold b", op.text)
    }

    @Test
    fun wrap_empty_selection_inserts_pair_and_centers_cursor() {
        val op = MarkdownActions.wrapBold("ab", 1, 1)
        assertEquals("a****b", op.text)
        assertEquals(3, op.selStart)
        assertEquals(3, op.selEnd)
    }

    @Test
    fun italic_and_strike_and_code() {
        assertEquals("*abc*", MarkdownActions.wrapItalic("abc", 0, 3).text)
        assertEquals("~~abc~~", MarkdownActions.wrapStrike("abc", 0, 3).text)
        assertEquals("`abc`", MarkdownActions.wrapInlineCode("abc", 0, 3).text)
    }

    @Test
    fun table_gfm_with_alignment_and_escaping() {
        val cells = listOf(
            listOf("姓名", "分数", "备注"),
            listOf("小明", "95", "a|b\n第二行"),
        )
        val md = MarkdownActions.buildTable(2, 3, listOf(0, 1, 2), cells)
        val lines = md.lines()
        assertEquals("| 姓名 | 分数 | 备注 |", lines[0])
        assertEquals("| --- | :---: | ---: |", lines[1])
        assertEquals("| 小明 | 95 | a\\|b<br>第二行 |", lines[2])
    }

    @Test
    fun table_is_clamped_to_supported_range() {
        val md = MarkdownActions.buildTable(99, 99, emptyList(), emptyList())
        val lines = md.lines()
        assertEquals(31, lines.size) // 30 行（含表头）+ 1 行对齐分隔
        assertEquals(8, lines[0].split("|").size - 2)
    }

    @Test
    fun formula_inline_and_block() {
        assertEquals("\$E=mc^2\$", MarkdownActions.wrapFormula(" E=mc^2 ", false))
        assertEquals("\$\$\n\\frac{a}{b}\n\$\$", MarkdownActions.wrapFormula("\\frac{a}{b}", true))
    }

    @Test
    fun code_block_language_and_fence_escaping() {
        val md = MarkdownActions.buildCodeBlock("Kotlin", "fun main() {\n  println(1)\n}")
        assertEquals("```kotlin\nfun main() {\n  println(1)\n}\n```", md)
        // 代码里自带 ``` 时自动加长围栏
        val tricky = MarkdownActions.buildCodeBlock("md", "hello\n```\nworld")
        assertTrue(tricky.startsWith("````md\n"))
        assertTrue(tricky.endsWith("\n````"))
    }

    @Test
    fun find_code_fence_at_cursor() {
        val text = "前\n```kotlin\nval a = 1\n```\n后"
        val fence = MarkdownActions.findCodeFenceAt(text, text.indexOf("val a"))
        assertNotNull(fence)
        assertEquals("kotlin", fence!!.lang)
        assertEquals("val a = 1", fence.code)
        assertNull(MarkdownActions.findCodeFenceAt(text, 0))
    }

    @Test
    fun plain_text_strips_markdown_syntax() {
        val md = "# 标题\n\n**粗体** 和 *斜体* 与 `code`\n\n> 引用\n\n- [ ] 待办\n- [x] 完成\n\n![图](a.png)\n\n\$E=mc^2\$\n\n| a | b |\n|---|---|\n| 1 | 2 |"
        val plain = MarkdownActions.toPlainText(md)
        assertTrue(plain.contains("标题"))
        assertTrue(plain.contains("粗体 和 斜体 与 code"))
        assertTrue(plain.contains("引用"))
        assertTrue(plain.contains("待办"))
        assertTrue(plain.contains("完成"))
        assertTrue(plain.contains("E=mc^2"))
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("|---"))
    }

    @Test
    fun word_count_excludes_whitespace() {
        assertEquals(3, MarkdownActions.wordCount("a b\nc"))
        assertEquals(2, MarkdownActions.wordCount("**你好**"))
    }

    @Test
    fun preview_is_truncated_and_single_line() {
        val p = MarkdownActions.previewOf("# 标题\n\n" + "很长".repeat(80), 20)
        assertTrue(p.length <= 21)
        assertFalse(p.contains("\n"))
    }

    @Test
    fun rich_to_markdown_inserts_bold_markers() {
        val note = Note(body = "hello world", format = Note.FORMAT_RICH, boldRanges = listOf(0..4))
        val md = MarkdownActions.fromRichNote(note)
        assertEquals("**hello** world", md)
    }

    @Test
    fun find_table_at_cursor_and_replace_nth_table() {
        val md = "# T\n\n| A | B |\n| :---: | ---: |\n| 1 | 2 |\n\nafter\n\n| X | Y |\n|---|---|\n| 9 | 8 |"
        val t = MarkdownActions.findTableAt(md, md.indexOf("| 1 | 2 |"))
        assertNotNull(t)
        assertEquals(2, t!!.rows)
        assertEquals(2, t.cols)
        assertEquals(listOf(1, 2), t.aligns)
        assertEquals("A", t.cells[0][0])
        assertEquals("2", t.cells[1][1])
        assertEquals(2, MarkdownActions.countTables(md))
        assertNull(MarkdownActions.findTableAt(md, 0))

        val newTable = MarkdownActions.buildTable(3, 2, listOf(0, 1), listOf(listOf("X", "Y"), listOf("1", "2"), listOf("3", "4")))
        val updated = MarkdownActions.replaceNthTable(md, 0, newTable)
        assertNotNull(updated)
        assertTrue(updated!!.contains("| 3 | 4 |"))
        assertTrue(updated.contains("| --- | :---: |"))
        assertEquals(2, MarkdownActions.countTables(updated))

        // 删除第二个表格（空串）
        val deleted = MarkdownActions.replaceNthTable(updated, 1, "")
        assertNotNull(deleted)
        assertTrue(!deleted!!.contains("| 9 | 8 |"))
        assertEquals(1, MarkdownActions.countTables(deleted))
        assertNull(MarkdownActions.replaceNthTable(md, 5, "x"))
    }

    @Test
    fun tables_inside_code_fences_are_ignored() {
        val md = "```\n| A | B |\n|---|---|\n| 1 | 2 |\n```\n\n| C | D |\n|---|---|\n| 3 | 4 |"
        assertEquals(1, MarkdownActions.countTables(md))
        val t = MarkdownActions.findTableAt(md, md.indexOf("| C | D |"))
        assertNotNull(t)
        assertEquals("C", t!!.cells[0][0])
        assertNull(MarkdownActions.findTableAt(md, md.indexOf("| 1 | 2 |")))
    }

    @Test
    fun attachment_and_sticker_markdown_helpers() {
        assertEquals("[📎 论文.pdf](attachment:abc123)", MarkdownActions.attachmentLink("论文.pdf", "abc123"))
        assertEquals("![贴纸](sticker:cherry)", MarkdownActions.stickerMarkdown("cherry", "贴纸"))
        assertEquals("![图片](img_1.png)", MarkdownActions.imageMarkdown("img_1.png", "图片"))
    }

    @Test
    fun auto_title_prefers_first_h1_outside_code_fences() {
        assertEquals("第一个标题", MarkdownActions.firstHeading("# 第一个标题\n\n## 副标题\n\n# 第二个标题", 1))
        assertEquals("副标题", MarkdownActions.firstHeading("正文一行\n\n## 副标题\n", 2))
        assertEquals("真正标题", MarkdownActions.firstHeading("```sh\n# 这是代码注释\n```\n\n# 真正标题\n", 1))
        assertNull(MarkdownActions.firstHeading("正文没有标题\n\n```kotlin\n# 注释\n```\n", 1))
        // 无 H1 时自动取首行（去 Markdown 标记）
        assertEquals("正文一行", MarkdownActions.autoTitle("正文一行\n\n后续重点\n"))
        // 有 H1 时优先 H1 而不是首行（即使 H1 不在第一行）
        assertEquals("一级", MarkdownActions.autoTitle("## 小标题\n\n# 一级\n"))
        assertEquals("苹果 香蕉", MarkdownActions.autoTitle("**苹果** *香蕉*\n"))
        assertEquals("", MarkdownActions.autoTitle(""))
    }

    @Test
    fun auto_title_clamps_long_h1_and_handles_setext_or_missing_h1() {
        val long = "一".repeat(40)
        val t = MarkdownActions.autoTitle("# $long\n")
        assertEquals(25, t.length)
        assertTrue(t.endsWith("…"))
        // Setext 一级标题不识别为 H1 时退回首行纯文本（保持旧行为）
        assertEquals("旧式标题", MarkdownActions.autoTitle("旧式标题\n===\n"))
        // 空文档 / 只有空白 → 空串（由 Note.displayTitle 兜底为「未命名笔记」）
        assertEquals("", MarkdownActions.autoTitle("   \n\n"))
    }

    @Test
    fun display_title_uses_auto_title_when_explicit_title_empty() {
        val n1 = Note(title = "", body = "正文开头\n\n# 正文里的一级标题\n")
        assertEquals("正文里的一级标题", n1.displayTitle())
        val n2 = Note(title = "手动标题", body = "# 正文里的一级标题\n")
        assertEquals("手动标题", n2.displayTitle())
        val n3 = Note(title = "", body = "")
        assertEquals("未命名笔记", n3.displayTitle())
    }
}
