package com.manyi.pinknotepro.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.manyi.pinknotepro.data.Attachment
import com.manyi.pinknotepro.data.Repository
import java.io.File

/** 调用系统应用打开 / 分享附件、复制文本。 */
object FileOpener {

    fun openAttachment(activity: Activity, repo: Repository, att: Attachment): Boolean {
        val file = repo.attachmentFile(att)
        if (!file.exists()) {
            Toast.makeText(activity, "附件文件不存在", Toast.LENGTH_SHORT).show()
            return false
        }
        return openFile(activity, file, att.mime.ifBlank { "*/*" }, att.name)
    }

    fun openFile(activity: Activity, file: File, mime: String, label: String = file.name): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                clipData = ClipData.newRawUri(label, uri)
            }
            activity.startActivity(Intent.createChooser(intent, "打开 $label"))
            true
        } catch (e: Exception) {
            Toast.makeText(activity, "没有可打开该文件的应用", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun shareAttachment(activity: Activity, repo: Repository, att: Attachment): Boolean {
        val file = repo.attachmentFile(att)
        if (!file.exists()) {
            Toast.makeText(activity, "附件文件不存在", Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = att.mime.ifBlank { "application/octet-stream" }
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, att.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri(att.name, uri)
            }
            activity.startActivity(Intent.createChooser(intent, "分享附件"))
            true
        } catch (e: Exception) {
            Toast.makeText(activity, "无法分享该附件", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun shareText(activity: Activity, text: String, subject: String = "PinkNote Pro") {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            activity.startActivity(Intent.createChooser(intent, "分享笔记"))
        }.onFailure { Toast.makeText(activity, "无法分享", Toast.LENGTH_SHORT).show() }
    }

    fun copyText(context: Context, label: String, text: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            Toast.makeText(context, "已复制$label", Toast.LENGTH_SHORT).show()
        }
    }

    fun openUrl(context: Context, url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Toast.makeText(context, "没有可打开该链接的应用", Toast.LENGTH_SHORT).show() }
    }
}
