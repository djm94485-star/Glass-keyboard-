package com.glasskeys.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.TextView

/** Burgundy + soft-pink liquid-glass look shared by every screen of the app. */
object Ui {
    var TEXT = 0xFFF8EEF1.toInt()
        private set
    var TEXT2 = 0xFFC2A6AE.toInt()
        private set
    var PINK = 0xFFFF9DB5.toInt()
        private set
    var VIOLET = 0xFFC77DFF.toInt()
        private set
    /** Text colour on top of [PINK] (the accent). */
    var ON_ACCENT = 0xFF2A0A16.toInt()
        private set
    var BG_TOP = 0xFF1C0A12.toInt()
        private set
    var BG_MID = 0xFF2C0E1B.toInt()
        private set
    var BG_BOTTOM = 0xFF12060C.toInt()
        private set

    /** Every app screen follows the wallpaper (Monet / Material You) colours on Android 12+. */
    fun applyTheme(ctx: Context) {
        val monet = Build.VERSION.SDK_INT >= 31
        fun pick(id: Int, fallback: Long) = if (monet) ctx.getColor(id) else fallback.toInt()
        TEXT = pick(android.R.color.system_neutral1_50, 0xFFF8EEF1)
        TEXT2 = pick(android.R.color.system_neutral2_200, 0xFFC2A6AE)
        PINK = pick(android.R.color.system_accent1_200, 0xFFFF9DB5)
        VIOLET = pick(android.R.color.system_accent3_200, 0xFFC77DFF)
        ON_ACCENT = pick(android.R.color.system_accent1_900, 0xFF2A0A16)
        BG_TOP = pick(android.R.color.system_neutral1_900, 0xFF1C0A12)
        BG_MID = pick(android.R.color.system_accent2_900, 0xFF2C0E1B)
        BG_BOTTOM = pick(android.R.color.system_neutral1_900, 0xFF12060C)
    }

    fun dp(ctx: Context, v: Float): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun background(): Drawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(BG_TOP, BG_MID, BG_BOTTOM)
    )

    /** Dim a view slightly while it is pressed. */
    fun pressFeedback(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.alpha = 0.72f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.alpha = 1f
            }
            false
        }
    }

    /** A pill button in the frosted-glass style; [primary] tints it with the pink accent. */
    fun button(ctx: Context, text: String, primary: Boolean): TextView {
        val t = TextView(ctx)
        t.text = text
        t.gravity = Gravity.CENTER
        t.textSize = 16f
        t.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        t.setTextColor(if (primary) ON_ACCENT else TEXT)
        t.background = GlassDrawable(ctx, 28f, tint = if (primary) PINK else 0xFFFFFFFF.toInt(),
            strength = if (primary) 5.2f else 1f)
        t.setPadding(dp(ctx, 28f), dp(ctx, 14f), dp(ctx, 28f), dp(ctx, 14f))
        t.isClickable = true
        t.isFocusable = true
        pressFeedback(t)
        return t
    }
}

/**
 * Frosted glass surface: translucent gradient body, soft top sheen and a reflective rim that is
 * bright at the top edge and fades towards the bottom. [selected] adds the pink selection ring.
 */
class GlassDrawable(
    ctx: Context,
    radiusDp: Float,
    private val selected: Boolean = false,
    private val tint: Int = 0xFFFFFFFF.toInt(),
    private val strength: Float = 1f
) : Drawable() {
    private val d = ctx.resources.displayMetrics.density
    private val r = radiusDp * d
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = d
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Ui.PINK
        strokeWidth = 2.2f * d
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = withAlpha(Ui.PINK, 0x40)
        strokeWidth = 6f * d
    }
    private val rect = RectF()

    override fun onBoundsChange(b: Rect) {
        val t = b.top.toFloat()
        val bt = b.bottom.toFloat()
        val a1 = (0x2C * strength).toInt()
        val a2 = (0x0C * strength).toInt()
        fill.shader = LinearGradient(0f, t, 0f, bt, withAlpha(tint, a1), withAlpha(tint, a2), Shader.TileMode.CLAMP)
        sheen.shader = LinearGradient(
            0f, t, 0f, t + (bt - t) * 0.5f, 0x22FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        rim.shader = LinearGradient(0f, t, 0f, bt, 0xA0FFFFFF.toInt(), 0x20FFFFFF, Shader.TileMode.CLAMP)
    }

    override fun draw(c: Canvas) {
        rect.set(bounds)
        rect.inset(d * 0.5f, d * 0.5f)
        if (selected) {
            rect.inset(2f * d, 2f * d)
            c.drawRoundRect(rect, r, r, glow)
        }
        c.drawRoundRect(rect, r, r, fill)
        rect.inset(d, d)
        c.drawRoundRect(rect, r - d, r - d, sheen)
        rect.set(bounds)
        rect.inset(d * 0.5f, d * 0.5f)
        if (selected) rect.inset(2f * d, 2f * d)
        c.drawRoundRect(rect, r, r, rim)
        if (selected) c.drawRoundRect(rect, r, r, ring)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
