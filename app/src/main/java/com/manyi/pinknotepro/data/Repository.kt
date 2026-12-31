package com.manyi.pinknotepro.data

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * 本地仓库：notes.json 原子读写、设置、图片 / 贴纸 / 附件目录、回收站清理。
 * 单例；所有笔记数据只存在应用私有目录，不上传。
 */
class Repository private constructor(context: Context) {

    private val app: Context = context.applicationContext
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Any()

    private var settings: Settings = SettingsCodec.decode(prefs.getString(KEY_SETTINGS, null))

    // 注意：这些文件/目录字段必须在 `book = loadBook()` 之前初始化（Kotlin 按声明顺序初始化属性）
    val filesDir: File get() = app.filesDir
    val notesFile: File = File(app.filesDir, "notes.json")
    val imagesDir: File = File(app.filesDir, "images").also { it.mkdirs() }
    val stickersDir: File = File(app.filesDir, "stickers").also { it.mkdirs() }
    val attachmentsDir: File = File(app.filesDir, "attachments").also { it.mkdirs() }
    val crashesDir: File = File(app.filesDir, "crashes").also { it.mkdirs() }
    val exportCacheDir: File = File(app.cacheDir, "exports").also { it.mkdirs() }

    private var book: NoteBook = loadBook()

    init {
        // 启动时惰性清理：回收站超过 30 天的笔记、孤儿附件
        runCatching { purgeExpiredTrash() }
        runCatching { cleanupOrphanAttachments() }
    }

    // ------------------------------------------------------------ settings

    fun settings(): Settings = synchronized(lock) { settings }

    fun updateSettings(transform: (Settings) -> Settings): Settings {
        synchronized(lock) {
            val next = transform(settings).normalized()
            settings = next
            prefs.edit().putString(KEY_SETTINGS, SettingsCodec.encode(next)).apply()
            return next
        }
    }

    // ------------------------------------------------------------ notes

    fun book(): NoteBook = synchronized(lock) { book }

    fun note(id: String): Note? = synchronized(lock) { book.note(id) }

    private fun loadBook(): NoteBook {
        if (!notesFile.exists()) return NoteBook()
        return try {
            NoteCodec.decode(notesFile.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            runCatching {
                val broken = File(app.filesDir, "notes-broken-${System.currentTimeMillis()}.json")
                notesFile.copyTo(broken, overwrite = true)
            }
            NoteBook()
        }
    }

    private fun persistLocked() {
        val json = NoteCodec.encode(book)
        val tmp = File(app.filesDir, "notes.json.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (!tmp.renameTo(notesFile)) {
            notesFile.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }

    /** 直接替换整本笔记并落盘（导入、批量操作后调用）。 */
    fun replaceBook(newBook: NoteBook) {
        synchronized(lock) {
            book = newBook
            persistLocked()
        }
    }

    fun upsertNote(note: Note): NoteBook {
        synchronized(lock) {
            book = book.upsert(note)
            persistLocked()
            return book
        }
    }

    /** 彻底删除笔记（含其附件文件）。 */
    fun deleteForever(noteId: String) {
        synchronized(lock) {
            val note = book.note(noteId) ?: return
            for (att in note.attachments) runCatching { attachmentFile(att).takeIf { it.exists() }?.delete() }
            book = book.removeNote(noteId)
            persistLocked()
        }
    }

    /** 清理回收站中超过 30 天的笔记（及其附件）。返回清理条数。 */
    fun purgeExpiredTrash(now: Long = System.currentTimeMillis()): Int {
        synchronized(lock) {
            val expired = book.notes.filter { NoteBook.isExpired(it, now) }
            if (expired.isEmpty()) return 0
            for (n in expired) {
                for (att in n.attachments) runCatching { attachmentFile(att).takeIf { it.exists() }?.delete() }
            }
            val ids = expired.map { it.id }.toSet()
            book = book.copy(notes = book.notes.filterNot { it.id in ids })
            persistLocked()
            return expired.size
        }
    }

    /** 删除 attachmentsDir 中未被任何笔记引用的文件（回收站里的笔记仍算被引用）。 */
    fun cleanupOrphanAttachments() {
        synchronized(lock) {
            val referenced = book.notes.flatMap { n -> n.attachments.map { it.fileName } }.toSet()
            attachmentsDir.listFiles()?.forEach { f ->
                if (f.isFile && f.name !in referenced) runCatching { f.delete() }
            }
        }
    }

    // ------------------------------------------------------------ files

    fun imageFile(name: String): File? {
        val safe = sanitizeName(name) ?: return null
        return File(imagesDir, safe)
    }

    fun stickerFile(name: String): File? {
        val safe = sanitizeName(name) ?: return null
        return File(stickersDir, safe)
    }

    fun attachmentFile(att: Attachment): File = File(attachmentsDir, att.fileName)

    fun attachmentFile(fileName: String): File? {
        val safe = sanitizeName(fileName) ?: return null
        return File(attachmentsDir, safe)
    }

    fun findAttachment(id: String): Pair<Attachment, File>? {
        synchronized(lock) {
            for (n in book.notes) {
                for (a in n.attachments) {
                    if (a.id == id) {
                        val f = attachmentFile(a)
                        if (f.exists()) return a to f
                    }
                }
            }
        }
        return null
    }

    // ------------------------------------------------------------ import / export

    fun backupBytes(): ByteArray = PinkBackup.write(book(), this)

    fun parseImport(bytes: ByteArray): PinkBackup.Parsed = PinkBackup.read(bytes, this)

    /**
     * 合并导入：图片/贴纸/附件写入私有目录；文件夹按 id 或同名合并；笔记 id 冲突时重新生成。
     * 返回新增笔记数。
     */
    fun mergeImport(parsed: PinkBackup.Parsed): Int {
        synchronized(lock) {
            // 1) media
            for ((name, bytes) in parsed.images) {
                val safe = sanitizeName(name) ?: continue
                val f = File(imagesDir, safe)
                if (!f.exists()) runCatching { f.writeBytes(bytes) }
            }
            for ((name, bytes) in parsed.stickers) {
                val safe = sanitizeName(name) ?: continue
                val f = File(stickersDir, safe)
                if (!f.exists()) runCatching { f.writeBytes(bytes) }
            }
            // 2) folders
            var folders = book.folders.toMutableList()
            val folderMap = HashMap<String, String?>()
            var newFolders = 0
            for (f in parsed.book.folders) {
                val sameId = folders.firstOrNull { it.id == f.id }
                val sameName = folders.firstOrNull { it.name == f.name && it.name.isNotBlank() }
                if (sameId != null && sameId.name == f.name) {
                    folderMap[f.id] = sameId.id
                } else if (sameName != null) {
                    folderMap[f.id] = sameName.id
                } else {
                    var nf = f
                    if (sameId != null || folders.any { it.id == f.id }) nf = f.copy(id = Folder.newId())
                    folders.add(nf)
                    folderMap[f.id] = nf.id
                    newFolders++
                }
            }
            // 3) notes
            val notes = book.notes.toMutableList()
            val usedAttachmentIds = book.notes.flatMap { n -> n.attachments.map { it.id } }.toMutableSet()
            var addedNotes = 0
            for (raw in parsed.book.notes) {
                var n = raw.copy(folderId = raw.folderId?.let { folderMap[it] ?: it })
                if (notes.any { it.id == n.id }) n = n.copy(id = Note.newId())
                val newAtts = mutableListOf<Attachment>()
                for (att in n.attachments) {
                    var na = att
                    if (na.id in usedAttachmentIds) {
                        val newId = Note.newId()
                        val ext = na.fileName.substringAfterLast('.', "")
                        na = na.copy(id = newId, fileName = if (ext.isBlank()) newId else "$newId.$ext")
                    }
                    usedAttachmentIds.add(na.id)
                    val target = File(attachmentsDir, na.fileName)
                    val srcBytes = parsed.attachments[att.fileName]
                    if (!target.exists() && srcBytes != null) runCatching { target.writeBytes(srcBytes) }
                    newAtts.add(na)
                }
                n = n.copy(attachments = newAtts)
                notes.add(n)
                addedNotes++
            }
            book = NoteBook(folders, notes)
            persistLocked()
            return addedNotes
        }
    }

    companion object {
        const val PREFS = "pinknotepro_prefs"
        const val KEY_SETTINGS = "settings_v1"

        @Volatile
        private var instance: Repository? = null

        fun get(context: Context): Repository {
            instance?.let { return it }
            synchronized(this) {
                instance?.let { return it }
                val r = Repository(context.applicationContext)
                instance = r
                return r
            }
        }

        fun peek(): Repository? = instance

        /** 在 Activity.attachBaseContext 阶段读取设置（不初始化整个仓库）。 */
        fun readSettingsRaw(context: Context): Settings {
            val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return SettingsCodec.decode(sp.getString(KEY_SETTINGS, null))
        }

        fun sanitizeName(name: String): String? {
            val n = name.trim()
            if (n.isEmpty() || n.length > 200) return null
            if (n.contains('/') || n.contains('\\') || n.contains("..") || n.startsWith(".")) return null
            return n
        }
    }
}
