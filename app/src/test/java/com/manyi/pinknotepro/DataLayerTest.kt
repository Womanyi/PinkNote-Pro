package com.manyi.pinknotepro

import com.manyi.pinknotepro.data.Attachment
import com.manyi.pinknotepro.data.AttachmentStore
import com.manyi.pinknotepro.data.Backgrounds
import com.manyi.pinknotepro.data.Folder
import com.manyi.pinknotepro.data.Json
import com.manyi.pinknotepro.data.JsonException
import com.manyi.pinknotepro.data.Note
import com.manyi.pinknotepro.data.NoteBook
import com.manyi.pinknotepro.data.NoteCodec
import com.manyi.pinknotepro.data.Preset
import com.manyi.pinknotepro.data.Presets
import com.manyi.pinknotepro.data.Settings
import com.manyi.pinknotepro.data.SettingsCodec
import com.manyi.pinknotepro.export.MarkdownExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DataLayerTest {

    @Test
    fun json_round_trip_with_escapes_unicode_and_numbers() {
        val original = Json.obj(
            "s" to "中文 \"引号\" \\ 反斜杠\n换行\t制表",
            "i" to 42L,
            "d" to 3.5,
            "b" to true,
            "n" to null,
            "arr" to listOf(1L, 2L, 3L),
        )
        val text = Json.stringify(original)
        @Suppress("UNCHECKED_CAST")
        val back = Json.parse(text) as Map<String, Any?>
        assertEquals(original["s"], back["s"])
        assertEquals(42L, back["i"])
        assertEquals(3.5, back["d"])
        assertEquals(true, back["b"])
        assertNull(back["n"])
        assertEquals(listOf(1L, 2L, 3L), back["arr"])
    }

    @Test
    fun json_rejects_invalid_input_without_crashing_parse_or_null() {
        assertThrows(JsonException::class.java) { Json.parse("{bad") }
        assertNull(Json.parseOrNull("not json"))
        assertNull(Json.parseOrNull(""))
    }

    @Test
    fun note_codec_round_trip_with_all_fields() {
        val att = Attachment("a1", "论文.pdf", "a1.pdf", "application/pdf", 12345L, 1700000000000L)
        val note = Note(
            id = "n1", title = "标题", body = "# 正文\n\n**粗体**", folderId = "f1",
            createdAt = 100L, updatedAt = 200L, pinned = true, deletedAt = null,
            format = Note.FORMAT_MD, boldRanges = listOf(0..2, 5..8), alignments = mapOf(0 to 1, 5 to 2),
            attachments = listOf(att),
        )
        val book = NoteBook(folders = listOf(Folder("f1", "灵感", "star", "violet")), notes = listOf(note))
        val json = NoteCodec.encode(book)
        val back = NoteCodec.decode(json)
        assertEquals(1, back.folders.size)
        assertEquals("灵感", back.folders[0].name)
        assertEquals("star", back.folders[0].iconKey)
        val n = back.notes[0]
        assertEquals("n1", n.id)
        assertEquals("# 正文\n\n**粗体**", n.body)
        assertTrue(n.pinned)
        assertEquals(Note.FORMAT_MD, n.format)
        assertEquals(listOf(0..2, 5..8), n.boldRanges)
        assertEquals(mapOf(0 to 1, 5 to 2), n.alignments)
        assertEquals(1, n.attachments.size)
        assertEquals("论文.pdf", n.attachments[0].name)
        assertEquals(12345L, n.attachments[0].size)
    }

    @Test
    fun legacy_json_without_schema_decodes_as_rich() {
        val legacy = """{"folders":[{"id":"f1","name":"旧文件夹","emoji":"📁"}],"notes":[{"id":"n1","title":"旧笔记","body":"hello","folderId":"f1","createdAt":1,"updatedAt":2,"pinned":false,"boldRanges":[[0,4]],"alignments":{"0":1}}]}"""
        val book = NoteCodec.decode(legacy)
        assertEquals("旧文件夹", book.folders[0].name)
        assertEquals("folder", book.folders[0].iconKey)
        assertEquals(Note.FORMAT_RICH, book.notes[0].format)
        assertEquals(listOf(0..4), book.notes[0].boldRanges)
        assertEquals(mapOf(0 to 1), book.notes[0].alignments)
    }

    @Test
    fun note_display_title_falls_back_to_body_first_line() {
        val n = Note(title = "", body = "# 我的标题\n正文")
        assertEquals("我的标题", n.displayTitle())
        assertEquals("未命名笔记", Note(title = "", body = "  ").displayTitle())
        assertEquals("自定义", Note(title = "自定义", body = "x").displayTitle())
    }

    @Test
    fun book_query_filters_trash_folder_and_text() {
        val a = Note(id = "a", title = "苹果", body = "水果", folderId = "f1", updatedAt = 10)
        val b = Note(id = "b", title = "香蕉", body = "**黄色**水果", folderId = "f2", updatedAt = 20)
        val c = Note(id = "c", title = "回收站", body = "苹果", folderId = "f1", updatedAt = 30, deletedAt = 5)
        val book = NoteBook(folders = listOf(Folder("f1", "灵感"), Folder("f2", "收藏")), notes = listOf(a, b, c))
        assertEquals(2, book.activeCount())
        assertEquals(listOf("b", "a"), book.query("", null, 0).map { it.id })
        assertEquals(listOf("a"), book.query("", "f1", 0).map { it.id })
        assertEquals(listOf("b"), book.query("黄色", null, 0).map { it.id })
        assertTrue(book.query("苹果", null, 0).none { it.id == "c" })
        assertEquals("灵感", book.folderName("f1"))
        assertEquals("未分类", book.folderName(null))
    }

    @Test
    fun book_sorted_pinned_first_and_by_title() {
        val a = Note(id = "a", title = "B", updatedAt = 1)
        val b = Note(id = "b", title = "A", updatedAt = 2, pinned = true)
        val c = Note(id = "c", title = "C", updatedAt = 3)
        val book = NoteBook(notes = listOf(a, b, c))
        assertEquals(listOf("b", "c", "a"), book.sorted(book.active(), 0).map { it.id })
        assertEquals(listOf("b", "a", "c"), book.sorted(book.active(), 2).map { it.id })
    }

    @Test
    fun trash_retention_is_30_days() {
        val day = 24L * 60 * 60 * 1000
        val n = Note(deletedAt = 1000L)
        assertFalse(NoteBook.isExpired(n, 1000L + 29 * day))
        assertTrue(NoteBook.isExpired(n, 1000L + 30 * day))
        assertEquals(30, NoteBook.remainingDays(n, 1000L))
        assertEquals(0, NoteBook.remainingDays(Note(deletedAt = null), 1000L))
    }

    @Test
    fun folder_removal_moves_notes_to_uncategorized() {
        val book = NoteBook(folders = listOf(Folder("f1", "灵感")), notes = listOf(Note(id = "n", folderId = "f1")))
        val next = book.removeFolder("f1")
        assertTrue(next.folders.isEmpty())
        assertNull(next.notes[0].folderId)
    }

    @Test
    fun settings_normalized_clamps_ranges() {
        val s = Settings(themeMode = 9, fontScale = 999, uiScale = 1, sortBy = 9, enterKeyAction = -1, lanPort = 80, backgroundId = "nope")
        val n = s.normalized()
        assertEquals(2, n.themeMode)
        assertEquals(180, n.fontScale)
        assertEquals(70, n.uiScale)
        assertEquals(2, n.sortBy)
        assertEquals(0, n.enterKeyAction)
        assertEquals(1024, n.lanPort)
        assertEquals("auto", n.backgroundId)
    }

    @Test
    fun settings_codec_round_trip_and_corrupt_fallback() {
        val s = Settings(themeMode = 2, fontScale = 140, uiScale = 115, presetId = "dusk", sortBy = 1, autoSave = false, backgroundId = "dusk_rose", lanPort = 9000, agreementAccepted = true, tutorialDone = true)
        val back = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(s.copy(agreementAccepted = true, tutorialDone = true), back)
        assertEquals(Settings(), SettingsCodec.decode("not json"))
        assertEquals(Settings(), SettingsCodec.decode(""))
    }

    @Test
    fun preset_apply_updates_scale_and_theme() {
        val base = Settings(agreementAccepted = true, tutorialDone = true)
        val p: Preset = Presets.byId("dusk")
        val next = Presets.apply(base, p)
        assertEquals(110, next.fontScale)
        assertEquals(100, next.uiScale)
        assertEquals(2, next.themeMode)
        assertEquals("dusk", next.presetId)
        assertTrue(next.agreementAccepted)
    }

    @Test
    fun backgrounds_normalize_and_header_colors() {
        assertEquals("sakura_mist", Backgrounds.normalizeId("sakura_mist"))
        assertEquals("auto", Backgrounds.normalizeId(""))
        val (s1, e1) = Backgrounds.headerColors("auto", false, 11, 22)
        assertEquals(11, s1)
        assertEquals(22, e1)
        val (s2, _) = Backgrounds.headerColors("sunset", false, 11, 22)
        assertEquals(0xFFFF8FA3.toInt(), s2)
    }

    @Test
    fun export_file_names_are_sanitized() {
        assertEquals("标题_带_冒号", MarkdownExporter.safeBaseName("标题:带/冒号").replace("_", "_"))
        assertEquals("未命名笔记", MarkdownExporter.safeBaseName("   "))
        assertEquals("未命名笔记", MarkdownExporter.safeBaseName(".."))
        assertEquals("笔记.md", MarkdownExporter.fileName("笔记", "md"))
        assertTrue(MarkdownExporter.safeBaseName("a".repeat(100)).length <= 48)
    }

    @Test
    fun all_plain_text_export_excludes_trash_and_keeps_attachment_list() {
        val att = Attachment("a", "附件.pdf", "a.pdf", "application/pdf", 1L, 1L)
        val book = NoteBook(
            folders = listOf(Folder("f", "灵感")),
            notes = listOf(
                Note(id = "1", title = "活着", body = "# 标题\n\n**正文**", folderId = "f", attachments = listOf(att), updatedAt = 2),
                Note(id = "2", title = "已删除", body = "回收站内容", deletedAt = 1, updatedAt = 3),
            ),
        )
        val text = MarkdownExporter.allPlainText(book)
        assertTrue(text.contains("活着"))
        assertTrue(text.contains("标题"))
        assertTrue(text.contains("正文"))
        assertTrue(text.contains("附件.pdf"))
        assertFalse(text.contains("回收站内容"))
    }

    @Test
    fun attachment_kind_and_size_format() {
        assertEquals("pdf", AttachmentStore.kindOf("application/pdf", "a.pdf"))
        assertEquals("sheet", AttachmentStore.kindOf("application/octet-stream", "报表.xlsx"))
        assertEquals("image", AttachmentStore.kindOf("image/png", "a.bin"))
        assertEquals("archive", AttachmentStore.kindOf("", "资料.7z"))
        assertEquals("generic", AttachmentStore.kindOf("", "unknown.xyz"))
        assertEquals("100 B", AttachmentStore.formatSize(100))
        assertEquals("1.0 KB", AttachmentStore.formatSize(1024))
    }
}
