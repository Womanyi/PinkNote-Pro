package com.manyi.pinknotepro.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.manyi.pinknotepro.data.BuiltinStickers

/** 用 Canvas 现绘内置贴纸（key）或绘制用户贴图 Bitmap。 */
class StickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var stickerKey: String = "star"
        set(value) { field = value; bitmap = null; invalidate() }

    var bitmap: Bitmap? = null
        set(value) { field = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            canvas.drawBitmap(bmp, null, RectF(0f, 0f, w, h), null)
        } else {
            BuiltinStickers.draw(canvas, stickerKey, minOf(w, h))
        }
    }
}
