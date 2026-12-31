package com.manyi.pinknotepro.util

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 全局未捕获异常守卫：只把崩溃日志写到应用私有目录，由用户在设置页主动查看/分享。 */
object CrashGuard {

    private const val KEEP = 5

    fun install(context: Context) {
        val app = context.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val dir = File(app.filesDir, "crashes").apply { mkdirs() }
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                val text = buildString {
                    append("PinkNote Pro 崩溃日志\n")
                    append("time=").append(Date().toString()).append('\n')
                    append("thread=").append(t.name).append('\n')
                    append(sw.toString())
                }
                File(dir, "crash-$stamp.txt").writeText(text, Charsets.UTF_8)
                dir.listFiles()?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { runCatching { it.delete() } }
            }
            if (prev != null) prev.uncaughtException(t, e) else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    fun dir(context: Context): File = File(context.applicationContext.filesDir, "crashes").apply { mkdirs() }

    fun list(context: Context): List<File> = dir(context).listFiles()?.filter { it.isFile }?.sortedByDescending { it.name } ?: emptyList()

    fun latest(context: Context): File? = list(context).firstOrNull()

    fun clear(context: Context) {
        list(context).forEach { runCatching { it.delete() } }
    }
}
