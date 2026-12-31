package com.manyi.pinknotepro.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Formats {

    fun dateTime(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(ts))

    fun date(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(ts))

    fun timeHm(ts: Long): String =
        SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))

    fun todayLine(): String {
        val c = Calendar.getInstance()
        val week = when (c.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "星期一"
            Calendar.TUESDAY -> "星期二"
            Calendar.WEDNESDAY -> "星期三"
            Calendar.THURSDAY -> "星期四"
            Calendar.FRIDAY -> "星期五"
            Calendar.SATURDAY -> "星期六"
            else -> "星期日"
        }
        return "${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日 · $week"
    }

    fun greeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            h in 5..10 -> "早上好呀"
            h in 11..13 -> "中午好"
            h in 14..17 -> "下午好"
            else -> "晚上好"
        }
    }

    fun relative(ts: Long, now: Long = System.currentTimeMillis()): String {
        val diff = now - ts
        if (diff <= 0) return "刚刚"
        val min = diff / 60000L
        if (min < 1) return "刚刚"
        if (min < 60) return "$min 分钟前"
        val hour = min / 60L
        if (hour < 24) return "$hour 小时前"
        val day = hour / 24L
        if (day == 1L) return "昨天"
        if (day < 7) return "$day 天前"
        return date(ts)
    }
}
