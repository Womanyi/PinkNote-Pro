package com.manyi.pinknotepro.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * .pinknote 备份格式（ZIP）：
 *   manifest.json / notes.json / images/… / stickers/… / attachments/…
 * 同时兼容读取旧版 PinkNote 1.4.0 的纯 JSON 备份（无 ZIP 头）。
 */
object PinkBackup {

    const val MANIFEST = "manifest.json"
    const val NOTES = "notes.json"
    private const val MAX_TOTAL = 512L * 1024 * 1024

    data class Parsed(
        val book: NoteBook,
        val images: Map<String, ByteArray>,
        val stickers: Map<String, ByteArray>,
        val attachments: Map<String, ByteArray>,
        val legacyJson: Boolean,
    )

    fun write(book: NoteBook, repo: Repository): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            fun put(name: String, bytes: ByteArray) {
                val e = ZipEntry(name)
                e.time = System.currentTimeMillis()
                zos.putNextEntry(e)
                zos.write(bytes)
                zos.closeEntry()
            }
            val manifest = Json.obj(
                "app" to "PinkNote Pro",
                "schema" to NoteCodec.SCHEMA_VERSION,
                "exportedAt" to System.currentTimeMillis(),
                "noteCount" to book.notes.size,
                "folderCount" to book.folders.size,
                "attachmentCount" to book.notes.sumOf { it.attachments.size },
            )
            put(MANIFEST, Json.stringify(manifest).toByteArray(Charsets.UTF_8))
            put(NOTES, NoteCodec.encode(book).toByteArray(Charsets.UTF_8))
            fun putDir(prefix: String, dir: java.io.File) {
                dir.listFiles()?.sortedBy { it.name }?.forEach { f ->
                    if (f.isFile && Repository.sanitizeName(f.name) != null) {
                        runCatching { put("$prefix/${f.name}", f.readBytes()) }
                    }
                }
            }
            putDir("images", repo.imagesDir)
            putDir("stickers", repo.stickersDir)
            putDir("attachments", repo.attachmentsDir)
        }
        return bos.toByteArray()
    }

    private fun startsWithZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    fun read(bytes: ByteArray, repo: Repository): Parsed {
        if (!startsWithZip(bytes)) {
            val text = String(bytes, Charsets.UTF_8)
            val book = NoteCodec.decode(text, Note.FORMAT_RICH)
            return Parsed(book, emptyMap(), emptyMap(), emptyMap(), legacyJson = true)
        }
        val images = LinkedHashMap<String, ByteArray>()
        val stickers = LinkedHashMap<String, ByteArray>()
        val attachments = LinkedHashMap<String, ByteArray>()
        var notesText: String? = null
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                if (e.isDirectory) continue
                val name = e.name.replace('\\', '/')
                if (name.contains("..") || name.startsWith("/")) continue
                val out = ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val r = zis.read(buf)
                    if (r < 0) break
                    total += r
                    if (total > MAX_TOTAL) throw JsonException("备份内容过大（超过 512MB）")
                    out.write(buf, 0, r)
                }
                val data = out.toByteArray()
                when {
                    name == NOTES -> notesText = String(data, Charsets.UTF_8)
                    name == MANIFEST -> { /* manifest 仅作校验参考 */ }
                    name.startsWith("images/") -> {
                        val fn = Repository.sanitizeName(name.removePrefix("images/")) ?: continue
                        images[fn] = data
                    }
                    name.startsWith("stickers/") -> {
                        val fn = Repository.sanitizeName(name.removePrefix("stickers/")) ?: continue
                        stickers[fn] = data
                    }
                    name.startsWith("attachments/") -> {
                        val fn = Repository.sanitizeName(name.removePrefix("attachments/")) ?: continue
                        attachments[fn] = data
                    }
                }
            }
        }
        val text = notesText ?: throw JsonException("备份文件缺少 notes.json")
        val book = NoteCodec.decode(text, Note.FORMAT_MD)
        return Parsed(book, images, stickers, attachments, legacyJson = false)
    }
}
