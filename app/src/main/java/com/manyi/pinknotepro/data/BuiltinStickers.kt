package com.manyi.pinknotepro.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import java.io.ByteArrayOutputStream

/**
 * 原创微涟风贴纸（12 枚），全部用 Canvas 代码绘制，不引入任何第三方角色素材。
 * key 与名称同时用于贴纸面板与 Markdown 图片语法：![名称](sticker:key)
 */
object BuiltinStickers {

    data class StickerDef(val key: String, val name: String)

    val ALL: List<StickerDef> = listOf(
        StickerDef("cherry", "樱花"),
        StickerDef("ribbon", "蝴蝶结"),
        StickerDef("heart", "爱心"),
        StickerDef("star", "星星"),
        StickerDef("cloud", "云朵"),
        StickerDef("moon", "月亮"),
        StickerDef("cake", "小蛋糕"),
        StickerDef("berry", "草莓"),
        StickerDef("letter", "信封"),
        StickerDef("bulb", "小灯泡"),
        StickerDef("note", "音符"),
        StickerDef("bouquet", "花束"),
    )

    private const val PINK = 0xFFFA709E.toInt()
    private const val LIGHT_PINK = 0xFFFFC2D8.toInt()
    private const val DEEP_PINK = 0xFFC85C82.toInt()
    private const val LAVENDER = 0xFF8B72F7.toInt()
    private const val LIGHT_LAV = 0xFFC9B6F7.toInt()
    private const val CREAM = 0xFFFFF1E6.toInt()
    private const val YELLOW = 0xFFFFD166.toInt()
    private const val MINT = 0xFF7FD8BE.toInt()
    private const val SKY = 0xFF8EC5FF.toInt()
    private const val INK = 0xFF8A5A6A.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    fun nameOf(key: String): String = ALL.firstOrNull { it.key == key }?.name ?: "贴纸"

    fun isBuiltin(key: String): Boolean = ALL.any { it.key == key }

    private fun fill(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }

    private fun stroke(color: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.color = color
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /** 在 size×size 的正方形内绘制贴纸。 */
    fun draw(canvas: Canvas, key: String, size: Float) {
        val s = size / 100f
        canvas.save()
        canvas.scale(s, s)
        when (key) {
            "cherry" -> drawCherry(canvas)
            "ribbon" -> drawRibbon(canvas)
            "heart" -> drawHeart(canvas)
            "star" -> drawStar(canvas)
            "cloud" -> drawCloud(canvas)
            "moon" -> drawMoon(canvas)
            "cake" -> drawCake(canvas)
            "berry" -> drawBerry(canvas)
            "letter" -> drawLetter(canvas)
            "bulb" -> drawBulb(canvas)
            "note" -> drawNote(canvas)
            "bouquet" -> drawBouquet(canvas)
            else -> drawStar(canvas)
        }
        canvas.restore()
    }

    private fun drawCherry(c: Canvas) {
        val petal = fill(LIGHT_PINK)
        val petalDeep = fill(PINK)
        for (i in 0 until 5) {
            val ang = i * 72f - 90f
            val rad = Math.toRadians(ang.toDouble())
            val cx = 50f + 17f * Math.cos(rad).toFloat()
            val cy = 50f + 17f * Math.sin(rad).toFloat()
            c.save()
            c.rotate(ang + 90f, cx, cy)
            c.drawOval(RectF(cx - 14f, cy - 19f, cx + 14f, cy + 19f), if (i % 2 == 0) petalDeep else petal)
            c.restore()
        }
        c.drawCircle(50f, 50f, 8.5f, fill(YELLOW))
        for (i in 0 until 5) {
            val rad = Math.toRadians((i * 72f - 60f).toDouble())
            c.drawCircle(50f + 6f * Math.cos(rad).toFloat(), 50f + 6f * Math.sin(rad).toFloat(), 1.7f, fill(WHITE))
        }
    }

    private fun drawRibbon(c: Canvas) {
        val p = fill(PINK)
        val lp = fill(LIGHT_PINK)
        c.save(); c.rotate(-18f, 50f, 46f)
        c.drawOval(RectF(12f, 28f, 50f, 64f), p)
        c.drawOval(RectF(22f, 40f, 44f, 54f), lp)
        c.restore()
        c.save(); c.rotate(18f, 50f, 46f)
        c.drawOval(RectF(50f, 28f, 88f, 64f), p)
        c.drawOval(RectF(56f, 40f, 78f, 54f), lp)
        c.restore()
        val tail = Path().apply {
            moveTo(48f, 58f); lineTo(34f, 90f); lineTo(46f, 86f); lineTo(54f, 62f); close()
        }
        c.drawPath(tail, fill(DEEP_PINK))
        val tail2 = Path().apply {
            moveTo(52f, 58f); lineTo(66f, 90f); lineTo(54f, 86f); lineTo(46f, 62f); close()
        }
        c.drawPath(tail2, fill(PINK))
        c.drawCircle(50f, 50f, 9f, fill(LAVENDER))
        c.drawCircle(50f, 50f, 4.5f, fill(LIGHT_LAV))
    }

    private fun drawHeart(c: Canvas) {
        val p = Path().apply {
            moveTo(50f, 86f)
            cubicTo(20f, 64f, 12f, 44f, 26f, 32f)
            cubicTo(36f, 23f, 46f, 29f, 50f, 38f)
            cubicTo(54f, 29f, 64f, 23f, 74f, 32f)
            cubicTo(88f, 44f, 80f, 64f, 50f, 86f)
            close()
        }
        c.drawPath(p, fill(PINK))
        c.save(); c.rotate(-30f, 36f, 42f)
        c.drawOval(RectF(28f, 36f, 42f, 46f), fill(0x66FFFFFF.toInt()))
        c.restore()
    }

    private fun drawStar(c: Canvas) {
        val p = Path()
        for (i in 0 until 10) {
            val ang = Math.toRadians((i * 36f - 90f).toDouble())
            val r = if (i % 2 == 0) 38f else 17f
            val x = 50f + r * Math.cos(ang).toFloat()
            val y = 52f + r * Math.sin(ang).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        c.drawPath(p, fill(YELLOW))
        c.drawCircle(52f, 50f, 6f, fill(0x55FFFFFF.toInt()))
        c.drawCircle(84f, 20f, 3f, fill(LIGHT_PINK))
        c.drawCircle(14f, 80f, 2.5f, fill(LIGHT_LAV))
    }

    private fun drawCloud(c: Canvas) {
        val p = fill(WHITE)
        c.drawCircle(32f, 56f, 18f, p)
        c.drawCircle(52f, 46f, 24f, p)
        c.drawCircle(70f, 56f, 17f, p)
        c.drawRoundRect(RectF(26f, 52f, 76f, 76f), 12f, 12f, p)
        c.drawCircle(40f, 56f, 3f, fill(DEEP_PINK))
        c.drawCircle(62f, 56f, 3f, fill(DEEP_PINK))
        c.drawOval(RectF(30f, 60f, 40f, 66f), fill(0x55FA709E.toInt()))
        c.drawOval(RectF(62f, 60f, 72f, 66f), fill(0x55FA709E.toInt()))
        c.drawArc(RectF(44f, 60f, 58f, 70f), 20f, 140f, false, stroke(DEEP_PINK, 2.2f))
    }

    private fun drawMoon(c: Canvas) {
        val outer = Path().apply { addCircle(50f, 50f, 34f, Path.Direction.CW) }
        val inner = Path().apply { addCircle(64f, 40f, 29f, Path.Direction.CW) }
        outer.op(inner, Path.Op.DIFFERENCE)
        c.drawPath(outer, fill(YELLOW))
        c.save(); c.rotate(-25f, 30f, 56f)
        c.drawOval(RectF(24f, 52f, 30f, 60f), fill(0x66FFFFFF.toInt()))
        c.restore()
        drawSmallStar(c, 76f, 26f, 7f, WHITE)
        drawSmallStar(c, 84f, 46f, 5f, LIGHT_LAV)
        drawSmallStar(c, 70f, 84f, 4.5f, LIGHT_PINK)
    }

    private fun drawSmallStar(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Path()
        for (i in 0 until 8) {
            val ang = Math.toRadians((i * 45f - 90f).toDouble())
            val rr = if (i % 2 == 0) r else r * 0.38f
            val x = cx + rr * Math.cos(ang).toFloat()
            val y = cy + rr * Math.sin(ang).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        c.drawPath(p, fill(color))
    }

    private fun drawCake(c: Canvas) {
        c.drawRoundRect(RectF(22f, 52f, 78f, 86f), 9f, 9f, fill(CREAM))
        c.drawRoundRect(RectF(20f, 46f, 80f, 64f), 9f, 9f, fill(LIGHT_PINK))
        for (x in intArrayOf(26, 38, 50, 62, 74)) c.drawCircle(x.toFloat(), 64f, 5f, fill(LIGHT_PINK))
        c.drawRect(47f, 26f, 53f, 48f, fill(LAVENDER))
        c.drawOval(RectF(44f, 12f, 56f, 30f), fill(YELLOW))
        c.drawOval(RectF(47f, 17f, 53f, 26f), fill(WHITE))
        c.drawCircle(70f, 42f, 6f, fill(PINK))
        c.drawCircle(30f, 76f, 2.5f, fill(PINK))
        c.drawCircle(60f, 78f, 2.5f, fill(LAVENDER))
    }

    private fun drawBerry(c: Canvas) {
        val body = Path().apply {
            moveTo(50f, 88f)
            cubicTo(26f, 78f, 18f, 56f, 26f, 40f)
            cubicTo(32f, 30f, 44f, 36f, 50f, 42f)
            cubicTo(56f, 36f, 68f, 30f, 74f, 40f)
            cubicTo(82f, 56f, 74f, 78f, 50f, 88f)
            close()
        }
        c.drawPath(body, fill(0xFFFF6B8A.toInt()))
        val seed = fill(0xFFFFF1C9.toInt())
        for ((x, y) in listOf(36f to 52f, 48f to 58f, 62f to 52f, 42f to 68f, 58f to 68f, 50f to 78f)) {
            c.drawOval(RectF(x - 1.6f, y - 2.4f, x + 1.6f, y + 2.4f), seed)
        }
        val leaf = fill(MINT)
        c.save(); c.rotate(-45f, 50f, 36f); c.drawOval(RectF(30f, 30f, 50f, 40f), leaf); c.restore()
        c.save(); c.rotate(45f, 50f, 36f); c.drawOval(RectF(50f, 30f, 70f, 40f), leaf); c.restore()
        c.drawOval(RectF(44f, 28f, 56f, 38f), fill(0xFF4FB89A.toInt()))
        c.drawRect(49f, 22f, 51f, 32f, fill(0xFF4FB89A.toInt()))
    }

    private fun drawLetter(c: Canvas) {
        c.drawRoundRect(RectF(16f, 30f, 84f, 74f), 8f, 8f, fill(CREAM))
        c.drawRoundRect(RectF(16f, 30f, 84f, 74f), 8f, 8f, stroke(DEEP_PINK, 2.2f))
        val flap = Path().apply { moveTo(18f, 34f); lineTo(50f, 56f); lineTo(82f, 34f) }
        c.drawPath(flap, stroke(PINK, 2.6f))
        c.save(); c.translate(50f, 58f); c.scale(0.24f, 0.24f); drawHeart(c); c.restore()
    }

    private fun drawBulb(c: Canvas) {
        c.drawCircle(50f, 42f, 22f, fill(YELLOW))
        c.drawCircle(43f, 36f, 6f, fill(0x88FFFFFF.toInt()))
        c.drawRoundRect(RectF(41f, 60f, 59f, 78f), 4f, 4f, fill(INK))
        c.drawLine(42f, 66f, 58f, 66f, stroke(0xFFE8C9D4.toInt(), 2f))
        c.drawLine(42f, 72f, 58f, 72f, stroke(0xFFE8C9D4.toInt(), 2f))
        val ray = stroke(PINK, 2.6f)
        val lines = listOf(50f to 8f, 24f to 18f, 76f to 18f, 12f to 42f, 88f to 42f)
        for ((x, y) in lines) {
            val dx = x - 50f; val dy = y - 42f
            val len = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat().coerceAtLeast(1f)
            val ux = dx / len; val uy = dy / len
            if (y < 30f) {
                c.drawLine(50f + ux * 30f, 42f + uy * 30f, 50f + ux * 38f, 42f + uy * 38f, ray)
            } else {
                c.drawLine(50f + ux * 30f, 42f + uy * 30f, 50f + ux * 38f, 42f + uy * 38f, ray)
            }
        }
    }

    private fun drawNote(c: Canvas) {
        val p = fill(LAVENDER)
        c.drawCircle(38f, 72f, 10f, p)
        c.drawCircle(68f, 64f, 10f, p)
        c.drawRoundRect(RectF(44f, 30f, 49f, 72f), 2f, 2f, p)
        c.drawRoundRect(RectF(74f, 22f, 79f, 64f), 2f, 2f, p)
        val beam = Path().apply { moveTo(44f, 30f); lineTo(79f, 22f); lineTo(79f, 34f); lineTo(44f, 42f); close() }
        c.drawPath(beam, p)
        c.drawCircle(36f, 70f, 3f, fill(LIGHT_LAV))
        c.drawCircle(66f, 62f, 3f, fill(LIGHT_LAV))
    }

    private fun drawBouquet(c: Canvas) {
        val stem = stroke(MINT, 3f)
        c.drawLine(50f, 62f, 36f, 44f, stem)
        c.drawLine(50f, 62f, 52f, 36f, stem)
        c.drawLine(50f, 62f, 66f, 46f, stem)
        val wrap = Path().apply { moveTo(34f, 58f); lineTo(66f, 58f); lineTo(54f, 94f); lineTo(46f, 94f); close() }
        c.drawPath(wrap, fill(CREAM))
        c.drawPath(wrap, stroke(LIGHT_PINK, 2.2f))
        flower(c, 34f, 42f, 13f, PINK, LIGHT_PINK)
        flower(c, 52f, 32f, 15f, LAVENDER, LIGHT_LAV)
        flower(c, 68f, 46f, 12f, YELLOW, CREAM)
        c.save(); c.rotate(20f, 50f, 64f); c.drawOval(RectF(42f, 59f, 58f, 69f), fill(PINK)); c.restore()
        c.save(); c.rotate(-20f, 50f, 64f); c.drawOval(RectF(42f, 59f, 58f, 69f), fill(PINK)); c.restore()
        c.drawCircle(50f, 64f, 4f, fill(DEEP_PINK))
    }

    private fun flower(c: Canvas, cx: Float, cy: Float, r: Float, petal: Int, core: Int) {
        val p = fill(petal)
        for (i in 0 until 6) {
            val ang = Math.toRadians((i * 60f).toDouble())
            c.drawCircle(cx + r * 0.55f * Math.cos(ang).toFloat(), cy + r * 0.55f * Math.sin(ang).toFloat(), r * 0.52f, p)
        }
        c.drawCircle(cx, cy, r * 0.42f, fill(core))
    }

    /** 渲染为 PNG 字节（离线 WebView 预览 / 局域网 Web 用）。 */
    fun renderPng(key: String, sizePx: Int = 192): ByteArray? {
        return runCatching {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            draw(canvas, key, sizePx.toFloat())
            val bos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
            bmp.recycle()
            bos.toByteArray()
        }.getOrNull()
    }
}

/** 用户导入贴图（存 filesDir/stickers/u_*.png）。 */
object StickerStore {

    private const val MAX_EDGE = 512

    fun userStickers(repo: Repository): List<java.io.File> =
        repo.stickersDir.listFiles()?.filter { it.isFile && it.name.startsWith("u_") }?.sortedBy { it.name } ?: emptyList()

    fun keyOfFile(name: String): String = name

    /** 保存用户贴图（Bitmap → PNG，512 内缩放），返回文件名。 */
    fun saveUserSticker(repo: Repository, source: Bitmap): String? {
        return runCatching {
            val w = source.width
            val h = source.height
            val scale = minOf(MAX_EDGE.toFloat() / w, MAX_EDGE.toFloat() / h, 1f)
            val outW = (w * scale).toInt().coerceAtLeast(1)
            val outH = (h * scale).toInt().coerceAtLeast(1)
            val scaled = if (outW == w && outH == h) source else Bitmap.createScaledBitmap(source, outW, outH, true)
            val name = "u_${java.util.UUID.randomUUID().toString().replace("-", "").take(10)}.png"
            val f = java.io.File(repo.stickersDir, name)
            java.io.FileOutputStream(f).use { fos ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            if (scaled !== source) scaled.recycle()
            name
        }.getOrNull()
    }

    fun deleteUserSticker(repo: Repository, name: String): Boolean {
        val safe = Repository.sanitizeName(name) ?: return false
        return java.io.File(repo.stickersDir, safe).delete()
    }
}
