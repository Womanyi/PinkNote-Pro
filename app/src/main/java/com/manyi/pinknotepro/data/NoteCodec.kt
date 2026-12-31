package com.manyi.pinknotepro.data

/**
 * notes.json / .pinknote 的编解码。
 * - 当前 schema = 2（含 deletedAt / format / attachments / 文件夹 iconKey+colorKey）
 * - 兼容读取旧版 PinkNote 1.4.0 的备份（无 schema 字段，视为 schema 1；格式默认按 rich 处理）
 */
object NoteCodec {

    const val SCHEMA_VERSION = 2

    fun encode(book: NoteBook): String {
        val root = Json.obj(
            "schema" to SCHEMA_VERSION,
            "folders" to book.folders.map { folderToMap(it) },
            "notes" to book.notes.map { noteToMap(it) },
        )
        return Json.stringify(root)
    }

    fun folderToMap(f: Folder): Map<String, Any?> = Json.obj(
        "id" to f.id,
        "name" to f.name,
        "iconKey" to f.iconKey,
        "colorKey" to f.colorKey,
    )

    fun noteToMap(n: Note): Map<String, Any?> = Json.obj(
        "id" to n.id,
        "title" to n.title,
        "body" to n.body,
        "folderId" to n.folderId,
        "createdAt" to n.createdAt,
        "updatedAt" to n.updatedAt,
        "pinned" to n.pinned,
        "deletedAt" to n.deletedAt,
        "format" to n.format,
        "boldRanges" to n.boldRanges.map { listOf(it.first, it.last) },
        "alignments" to n.alignments.entries.associate { it.key.toString() to it.value },
        "attachments" to n.attachments.map { attachmentToMap(it) },
    )

    fun attachmentToMap(a: Attachment): Map<String, Any?> = Json.obj(
        "id" to a.id,
        "name" to a.name,
        "fileName" to a.fileName,
        "mime" to a.mime,
        "size" to a.size,
        "addedAt" to a.addedAt,
    )

    /**
     * 解析 notes.json 文本。schema 缺失或 < 2 时视为旧版：format 缺省取 legacyDefaultFormat（默认 "rich"）。
     * 结构非法时抛 [JsonException]。
     */
    fun decode(text: String, legacyDefaultFormat: String = Note.FORMAT_RICH): NoteBook {
        val root = Json.parse(text).asObj() ?: throw JsonException("不是有效的笔记 JSON 对象")
        val schema = root["schema"]?.asInt(1) ?: 1
        val legacy = schema < 2
        val defFormat = if (legacy) legacyDefaultFormat else Note.FORMAT_MD
        val folders = root.list("folders").mapNotNull { raw ->
            val m = raw.asObj() ?: return@mapNotNull null
            val id = m.s("id").ifBlank { Folder.newId() }
            val name = m.s("name").ifBlank { "未分类" }
            val icon = m.s("iconKey").ifBlank { m.s("icon").ifBlank { "folder" } }
            val color = m.s("colorKey").ifBlank { "pink" }
            Folder(id, name, icon, color)
        }
        val notes = root.list("notes").mapNotNull { raw ->
            val m = raw.asObj() ?: return@mapNotNull null
            noteFromMap(m, defFormat)
        }
        return NoteBook(folders, notes)
    }

    fun noteFromMap(m: Map<String, Any?>, defaultFormat: String = Note.FORMAT_MD): Note {
        val now = System.currentTimeMillis()
        val format = m.s("format").ifBlank { defaultFormat }
        val deleted = when (val v = m["deletedAt"]) {
            null -> null
            is Number -> if (v.toLong() > 0) v.toLong() else null
            is String -> v.toLongOrNull()?.takeIf { it > 0 }
            else -> null
        }
        val bold = parseBoldRanges(m.list("boldRanges"))
        val aligns = parseAlignments(m.obj("alignments"))
        val attachments = m.list("attachments").mapNotNull { parseAttachment(it.asObj()) }
        return Note(
            id = m.s("id").ifBlank { Note.newId() },
            title = m.s("title"),
            body = m.s("body"),
            folderId = m.sOrNull("folderId")?.takeIf { it.isNotBlank() },
            createdAt = m.l("createdAt", now).let { if (it <= 0) now else it },
            updatedAt = m.l("updatedAt", now).let { if (it <= 0) now else it },
            pinned = m.b("pinned"),
            deletedAt = deleted,
            format = if (format == Note.FORMAT_RICH) Note.FORMAT_RICH else Note.FORMAT_MD,
            boldRanges = bold,
            alignments = aligns,
            attachments = attachments,
        )
    }

    fun parseAttachment(m: Map<String, Any?>?): Attachment? {
        if (m == null) return null
        val id = m.s("id").ifBlank { return null }
        val fileName = m.s("fileName").ifBlank { return null }
        return Attachment(
            id = id,
            name = m.s("name").ifBlank { fileName },
            fileName = fileName,
            mime = m.s("mime", "application/octet-stream"),
            size = m.l("size", 0L),
            addedAt = m.l("addedAt", 0L),
        )
    }

    private fun parseBoldRanges(raw: List<Any?>): List<IntRange> {
        val out = mutableListOf<IntRange>()
        for (item in raw) {
            when (item) {
                is List<*> -> {
                    val a = item.getOrNull(0).asInt(-1)
                    val b = item.getOrNull(1).asInt(-1)
                    if (a >= 0 && b >= a) out.add(a..b)
                }
                is Map<*, *> -> {
                    val a = (item["first"] ?: item["start"] ?: item["from"]).asInt(-1)
                    val b = (item["last"] ?: item["end"] ?: item["to"]).asInt(-1)
                    if (a >= 0 && b >= a) out.add(a..b)
                }
            }
        }
        return out
    }

    private fun parseAlignments(raw: Map<String, Any?>?): Map<Int, Int> {
        if (raw == null) return emptyMap()
        val out = LinkedHashMap<Int, Int>()
        for ((k, v) in raw) {
            val key = k.toIntOrNull() ?: continue
            val value = v.asInt(0)
            if (key >= 0 && value in 0..2) out[key] = value
        }
        return out
    }
}

/** 设置项 JSON 编解码（纯 Kotlin，可单测）。 */
object SettingsCodec {

    fun encode(s: Settings): String {
        val n = s.normalized()
        return Json.stringify(
            Json.obj(
                "themeMode" to n.themeMode,
                "fontScale" to n.fontScale,
                "uiScale" to n.uiScale,
                "presetId" to n.presetId,
                "sortBy" to n.sortBy,
                "enterKeyAction" to n.enterKeyAction,
                "autoSave" to n.autoSave,
                "backgroundId" to n.backgroundId,
                "lanPort" to n.lanPort,
                "lanEnabled" to n.lanEnabled,
                "agreementAccepted" to n.agreementAccepted,
                "tutorialDone" to n.tutorialDone,
                "lastFolderId" to n.lastFolderId,
                "lastNoteId" to n.lastNoteId,
            )
        )
    }

    /** 解析设置 JSON；空、非法或异常时返回默认设置（不抛异常）。 */
    fun decode(text: String?): Settings {
        if (text.isNullOrBlank()) return Settings()
        val m = Json.parseOrNull(text).asObj() ?: return Settings()
        val d = Settings()
        return Settings(
            themeMode = m.i("themeMode", d.themeMode),
            fontScale = m.i("fontScale", d.fontScale),
            uiScale = m.i("uiScale", d.uiScale),
            presetId = m.s("presetId", d.presetId),
            sortBy = m.i("sortBy", d.sortBy),
            enterKeyAction = m.i("enterKeyAction", d.enterKeyAction),
            autoSave = m.b("autoSave", d.autoSave),
            backgroundId = m.s("backgroundId", d.backgroundId),
            lanPort = m.i("lanPort", d.lanPort),
            lanEnabled = m.b("lanEnabled", d.lanEnabled),
            agreementAccepted = m.b("agreementAccepted", d.agreementAccepted),
            tutorialDone = m.b("tutorialDone", d.tutorialDone),
            lastFolderId = m.sOrNull("lastFolderId"),
            lastNoteId = m.sOrNull("lastNoteId"),
        ).normalized()
    }
}
