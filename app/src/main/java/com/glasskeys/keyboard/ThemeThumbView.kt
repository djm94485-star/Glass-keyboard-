package com.glasskeys.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewOutlineProvider

/**
 * A miniature of the real keyboard. It renders an actual [KeyboardView] (same layout, keys,
 * background photo, shape and colours) into a bitmap and scales it down, so thumbnails can never
 * drift away from what the keyboard really looks like.
 */
class ThemeThumbView(ctx: Context, private val cornerDp: Float = 14f) : View(ctx) {

    private val kb = KeyboardView(ctx)
    private val refW = (360f * resources.displayMetrics.density).toInt()
    private var refH = 1
    private var rendered: Bitmap? = null
    private val backdrop = Paint()
    private val bmpP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    init {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                o.setRoundRect(0, 0, v.width, v.height, cornerDp * resources.displayMetrics.density)
            }
        }
        clipToOutline = true
    }

    fun setTheme(t: ResolvedTheme) {
        kb.configurePreview(t, 480)
        kb.measure(
            MeasureSpec.makeMeasureSpec(refW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        refH = kb.measuredHeight
        kb.layout(0, 0, refW, refH)
        rendered?.recycle()
        rendered = null
        requestLayout()
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (width * refH / refW.toFloat()).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        backdrop.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(), 0xFF5A5D72.toInt(), 0xFF22232E.toInt(), Shader.TileMode.CLAMP
        )
        rendered?.recycle()
        rendered = null
    }

    override fun onDraw(c: Canvas) {
        if (width == 0 || height == 0) return
        var b = rendered
        if (b == null) {
            b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val bc = Canvas(b)
            bc.scale(width / refW.toFloat(), width / refW.toFloat())
            kb.draw(bc)
            rendered = b
        }
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backdrop)
        c.drawBitmap(b, 0f, 0f, bmpP)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        rendered?.recycle()
        rendered = null
    }
}
