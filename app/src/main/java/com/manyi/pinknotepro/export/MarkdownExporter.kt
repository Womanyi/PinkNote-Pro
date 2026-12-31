package com.manyi.pinknotepro.export

import com.manyi.pinknotepro.data.MarkdownActions
import com.manyi.pinknotepro.data.Note
import com.manyi.pinknotepro.data.NoteBook
import com.manyi.pinknotepro.data.Repository
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** .md / .txt / 全部 Markdown 打包导出（纯逻辑，文件名清洗可单测）。 */
object MarkdownExporter {

    /** Markdown 笔记导出源文原样；旧版 rich 笔记导出为规范化 Markdown（粗体区间 → **）。 */
    fun markdownOf(note: Note): String =
        if (note.format == Note.FORMAT_RICH) MarkdownActions.fromRichNote(note) else note.body

    fun stamp(): String = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())

    /**
     * 生成安全的导出文件名（不含扩展名）。非法字符 \ / : * ? " < > | 与控制字符 → _；
     * 去首尾空白与末尾点；限长 48；空则「未命名笔记」。
     */
    fun safeBaseName(title: String): String {
        var s = title.trim()
        s = s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        s = s.replace(Regex("\\s+"), " ").trim().trimEnd('.')
        if (s.length > 48) s = s.take(48).trimEnd('.')
        if (s.isEmpty() || s == "." || s == "..") s = "未命名笔记"
        return s
    }

    fun fileName(title: String, ext: String): String {
        val base = safeBaseName(title)
        val e = ext.trim().trimStart('.')
        return if (e.isEmpty()) base else "$base.$e"
    }

    /** 导出全部 Markdown（.zip：每篇一个 .md，附件放在 attachments/ 下）。回收站笔记不导出。 */
    fun allMarkdownZip(book: NoteBook, repo: Repository): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            fun put(name: String, data: ByteArray) {
                val e = ZipEntry(name)
                e.time = System.currentTimeMillis()
                zos.putNextEntry(e)
                zos.write(data)
                zos.closeEntry()
            }
            val used = HashSet<String>()
            for (n in book.sorted(book.active(), 0)) {
                val base = safeBaseName(n.displayTitle())
                var candidate = base
                var i = 2
                while (!used.add(candidate.lowercase(Locale.ROOT))) {
                    candidate = "$base-$i"
                    i++
                }
                runCatching { put("$candidate.md", markdownOf(n).toByteArray(Charsets.UTF_8)) }
                for (att in n.attachments) {
                    val f = repo.attachmentFile(att)
                    if (f.exists()) runCatching { put("attachments/${att.fileName}", f.readBytes()) }
                }
            }
            // 若没有任何笔记，也放一个说明文件避免空 zip 打开异常
            if (used.isEmpty()) put("README.txt", "PinkNote Pro：当前没有可导出的笔记。".toByteArray(Charsets.UTF_8))
        }
        return bos.toByteArray()
    }

    /** 导出全部为纯文本（渲染后纯文本，按排序）。 */
    fun allPlainText(book: NoteBook): String {
        val sb = StringBuilder()
        sb.append("PinkNote Pro · 笔记导出 ").append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())).append("\n\n")
        val active = book.sorted(book.active(), 0)
        if (active.isEmpty()) {
            sb.append("（当前没有笔记）\n")
            return sb.toString()
        }
        for (n in active) {
            sb.append("======== ").append(n.displayTitle()).append(" ========\n")
            sb.append("文件夹：").append(book.folderName(n.folderId)).append("\n\n")
            sb.append(MarkdownActions.toPlainText(n.body)).append("\n\n")
            if (n.attachments.isNotEmpty()) {
                sb.append("附件：").append(n.attachments.joinToString("、") { it.name }).append("\n\n")
            }
        }
        return sb.toString()
    }

    fun backupFileName(): String = "PinkNote-Pro-backup-${stamp()}.pinknote"
    fun allMarkdownZipName(): String = "PinkNote-Pro-Markdown-${stamp()}.zip"
    fun allTextName(): String = "PinkNote-Pro-${stamp()}.txt"
}
