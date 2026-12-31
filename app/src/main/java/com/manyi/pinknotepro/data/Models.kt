package com.manyi.pinknotepro.data

import java.util.UUID

/** 附件元数据。文件实体位于 filesDir/attachments/<fileName>。 */
data class Attachment(
    val id: String,
    val name: String,
    val fileName: String,
    val mime: String,
    val size: Long,
    val addedAt: Long,
)

data class Note(
    val id: String = newId(),
    val title: String = "",
    val body: String = "",
    val folderId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
    val deletedAt: Long? = null,
    val format: String = FORMAT_MD,
    val boldRanges: List<IntRange> = emptyList(),
    val alignments: Map<Int, Int> = emptyMap(),
    val attachments: List<Attachment> = emptyList(),
) {
    val isMarkdown: Boolean get() = format != FORMAT_RICH

    /** 标题优先；标题为空时取正文第一行（去 Markdown 标记）作为显示标题。 */
    fun displayTitle(): String {
        val t = title.trim()
        if (t.isNotEmpty()) return t
        val firstLine = MarkdownActions.plainFirstLine(body)
        return firstLine.ifBlank { "未命名笔记" }
    }

    companion object {
        const val FORMAT_MD = "md"
        const val FORMAT_RICH = "rich"

        fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)
    }
}

data class Folder(
    val id: String = newId(),
    val name: String = "",
    val iconKey: String = "folder",
    val colorKey: String = "pink",
) {
    companion object {
        fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(12)

        val COLORS = listOf("pink", "violet", "mint", "amber", "sky", "rose")
        val ICONS = listOf("folder", "book", "star", "heart", "note", "bulb")

        fun colorLabel(key: String): String = when (key) {
            "pink" -> "樱粉"
            "violet" -> "紫藤"
            "mint" -> "薄荷"
            "amber" -> "暖杏"
            "sky" -> "晴空"
            "rose" -> "暮玫"
            else -> "樱粉"
        }

        fun iconLabel(key: String): String = when (key) {
            "folder" -> "文件夹"
            "book" -> "书本"
            "star" -> "星星"
            "heart" -> "爱心"
            "note" -> "音符"
            "bulb" -> "灯泡"
            else -> "文件夹"
        }
    }
}

data class NoteBook(
    val folders: List<Folder> = emptyList(),
    val notes: List<Note> = emptyList(),
) {
    fun note(id: String): Note? = notes.firstOrNull { it.id == id }

    fun folder(id: String?): Folder? = if (id == null) null else folders.firstOrNull { it.id == id }

    fun folderName(id: String?): String = folder(id)?.name?.ifBlank { "未分类" } ?: "未分类"

    fun active(): List<Note> = notes.filter { it.deletedAt == null }

    fun trashed(): List<Note> = notes.filter { it.deletedAt != null }

    fun activeCount(): Int = notes.count { it.deletedAt == null }

    fun folderCount(): Int = folders.size

    /**
     * 搜索/筛选。query 同时匹配标题、正文源码、渲染后纯文本；folderId 为 null 表示全部。
     * 回收站笔记不参与。
     */
    fun query(text: String, folderId: String?, sortBy: Int = 0): List<Note> {
        val q = text.trim().lowercase()
        val list = active().filter { n ->
            (folderId == null || n.folderId == folderId) &&
                (q.isEmpty() || n.title.lowercase().contains(q) ||
                    n.body.lowercase().contains(q) ||
                    MarkdownActions.toPlainText(n.body).lowercase().contains(q))
        }
        return sorted(list, sortBy)
    }

    fun sorted(list: List<Note> = active(), sortBy: Int = 0): List<Note> {
        val byTime = compareByDescending<Note> { it.updatedAt }.thenByDescending { it.createdAt }
        val ordered = when (sortBy) {
            1 -> list.sortedWith(compareByDescending<Note> { it.createdAt }.thenByDescending { it.updatedAt })
            2 -> list.sortedBy { it.displayTitle().lowercase() }
            else -> list.sortedWith(byTime)
        }
        // 置顶优先（稳定分组）
        return ordered.filter { it.pinned } + ordered.filter { !it.pinned }
    }

    fun upsert(note: Note): NoteBook {
        val index = notes.indexOfFirst { it.id == note.id }
        val next = if (index >= 0) {
            notes.toMutableList().also { it[index] = note }
        } else {
            notes + note
        }
        return copy(notes = next)
    }

    fun removeNote(id: String): NoteBook = copy(notes = notes.filterNot { it.id == id })

    /** 删除文件夹：其下笔记回到「未分类」。 */
    fun removeFolder(id: String): NoteBook = copy(
        folders = folders.filterNot { it.id == id },
        notes = notes.map { if (it.folderId == id) it.copy(folderId = null) else it },
    )

    fun upsertFolder(folder: Folder): NoteBook {
        val index = folders.indexOfFirst { it.id == folder.id }
        val next = if (index >= 0) folders.toMutableList().also { it[index] = folder } else folders + folder
        return copy(folders = next)
    }

    companion object {
        const val TRASH_RETENTION_DAYS = 30
        const val TRASH_RETENTION_MS = TRASH_RETENTION_DAYS * 24L * 60L * 60L * 1000L

        fun isExpired(note: Note, now: Long = System.currentTimeMillis()): Boolean {
            val d = note.deletedAt ?: return false
            return now - d >= TRASH_RETENTION_MS
        }

        fun remainingDays(note: Note, now: Long = System.currentTimeMillis()): Int {
            val d = note.deletedAt ?: return 0
            val left = TRASH_RETENTION_MS - (now - d)
            if (left <= 0) return 0
            return ((left + 24L * 60L * 60L * 1000L - 1) / (24L * 60L * 60L * 1000L)).toInt()
        }
    }
}

data class Settings(
    val themeMode: Int = 0,
    val fontScale: Int = 100,
    val uiScale: Int = 100,
    val presetId: String = "weilian",
    val sortBy: Int = 0,
    val enterKeyAction: Int = 0,
    val autoSave: Boolean = true,
    val backgroundId: String = "auto",
    val lanPort: Int = 8765,
    val lanEnabled: Boolean = false,
    val agreementAccepted: Boolean = false,
    val tutorialDone: Boolean = false,
    val lastFolderId: String? = null,
    val lastNoteId: String? = null,
) {
    fun normalized(): Settings = copy(
        themeMode = themeMode.coerceIn(0, 2),
        fontScale = fontScale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),
        uiScale = uiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE),
        sortBy = sortBy.coerceIn(0, 2),
        enterKeyAction = enterKeyAction.coerceIn(0, 2),
        lanPort = lanPort.coerceIn(1024, 65535),
        backgroundId = Backgrounds.normalizeId(backgroundId),
    )

    companion object {
        const val MIN_FONT_SCALE = 70
        const val MAX_FONT_SCALE = 180
        const val MIN_UI_SCALE = 70
        const val MAX_UI_SCALE = 150
        const val THEME_FOLLOW = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
        val THEME_NAMES = listOf("跟随系统", "浅色", "深色")
        val SORT_NAMES = listOf("最近修改", "创建时间", "标题")
        val ENTER_NAMES = listOf("回车换行", "回车收起键盘", "回车保存并退出")
    }
}

data class Preset(
    val id: String,
    val name: String,
    val desc: String,
    val fontScale: Int,
    val uiScale: Int,
    val themeMode: Int,
)

object Presets {
    val ALL: List<Preset> = listOf(
        Preset("weilian", "微涟默认", "粉紫渐变 · 标准字号", 100, 100, 0),
        Preset("comfort", "大字舒适", "字大一圈 · 久看不累", 120, 105, 0),
        Preset("huge", "超大字号", "看得清最重要", 145, 115, 0),
        Preset("dusk", "夜读暮色", "暮色深粉 · 夜里不刺眼", 110, 100, 2),
        Preset("clean", "极简小字", "一屏放下更多内容", 90, 95, 0),
        Preset("compact", "紧凑模式", "小界面 · 小字号", 85, 90, 0),
    )

    fun byId(id: String): Preset = ALL.firstOrNull { it.id == id } ?: ALL[0]

    fun apply(s: Settings, preset: Preset): Settings = s.copy(
        fontScale = preset.fontScale,
        uiScale = preset.uiScale,
        themeMode = preset.themeMode,
        presetId = preset.id,
    ).normalized()
}

data class BackgroundOption(
    val id: String,
    val name: String,
    /** 渐变起点（品牌区）浅色/深色分别取值；auto 用主题色。 */
    val lightStart: Int?,
    val lightEnd: Int?,
    val darkStart: Int?,
    val darkEnd: Int?,
)

object Backgrounds {
    val ALL: List<BackgroundOption> = listOf(
        BackgroundOption("auto", "跟随主题", null, null, null, null),
        BackgroundOption("sakura_mist", "樱雾", 0xFFFFA2C0.toInt(), 0xFFFFC6DA.toInt(), 0xFFD06A8E.toInt(), 0xFF8E5A8C.toInt()),
        BackgroundOption("sunset", "晚霞", 0xFFFF8FA3.toInt(), 0xFFFFB88C.toInt(), 0xFFC96A7E.toInt(), 0xFF9A5B6B.toInt()),
        BackgroundOption("dusk_rose", "暮玫", 0xFFE0669A.toInt(), 0xFF8B72F7.toInt(), 0xFFB85C7D.toInt(), 0xFF5E4FA8.toInt()),
    )

    fun normalizeId(id: String): String {
        val v = id.trim()
        return if (ALL.any { it.id == v }) v else "auto"
    }

    fun headerColors(optionId: String, night: Boolean, themeStart: Int, themeEnd: Int): Pair<Int, Int> {
        val o = ALL.firstOrNull { it.id == optionId } ?: ALL[0]
        if (o.id == "auto") return themeStart to themeEnd
        val s = (if (night) o.darkStart else o.lightStart) ?: themeStart
        val e = (if (night) o.darkEnd else o.lightEnd) ?: themeEnd
        return s to e
    }
}
