package com.glasskeys.keyboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The Pikaboo theme's cat. It peeks up from behind the keys, follows the typing, blinks, sways its
 * tail and reaches a paw to the pressed key. Body and arms are drawn under the keys, paws over them.
 */
class PeekCat {

    private class Paw {
        var key: KeyboardView.Key? = null
        var x = 0f
        var y = 0f
        var reach = 0f       // 0 = tucked in, 1 = on the key
        var until = 0L
    }

    private val paws = arrayOf(Paw(), Paw())   // left, right
    private var x = -1f
    private var goal = -1f
    private var last = 0L

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val oval = RectF()

    fun reset() {
        for (p in paws) { p.key = null; p.reach = 0f }
    }

    fun press(k: KeyboardView.Key, width: Int) {
        val kx = k.rect.centerX()
        val p = paws[if (kx < (if (x < 0f) width / 2f else x)) 0 else 1]
        p.key = k
        p.x = kx
        p.y = k.rect.centerY()
        p.reach = max(p.reach, 0.45f)     // visible on the very first frame
        p.until = SystemClock.uptimeMillis() + 260
        goal = width / 2f + (kx - width / 2f) * 0.35f
    }

    /** Moves the animation on; true while something is still moving quickly. */
    fun step(width: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L) 16f else min(now - last, 48L).toFloat()
        last = now
        if (x < 0f) { x = width / 2f; goal = x }
        var active = false
        if (kotlin.math.abs(goal - x) > 0.5f) {
            x += (goal - x) * min(1f, dt / 110f)
            active = true
        }
        for (p in paws) {
            val k = p.key ?: continue
            val held = k.down || now < p.until
            p.reach = if (held) min(1f, p.reach + dt / 70f) else max(0f, p.reach - dt / 160f)
            if (p.reach == 0f) p.key = null
            active = true
        }
        return active
    }

    private fun centre(width: Int) = if (x < 0f) width / 2f else x

    private fun pawX(i: Int, cx: Float, r: Float): Float {
        val p = paws[i]
        val from = cx + (if (i == 0) -r else r)
        return from + (p.x - from) * ease(p.reach)
    }

    private fun pawY(i: Int, shoulder: Float): Float {
        val p = paws[i]
        return shoulder + (p.y - shoulder) * ease(p.reach)
    }

    private fun ease(t: Float) = 1f - (1f - t) * (1f - t)

    /** Tail, body, head and arms. [unit] is the height of one key row, [top] the top of the first row. */
    fun drawBody(c: Canvas, width: Int, height: Int, top: Float, unit: Float, still: Boolean) {
        val t = if (still) 0L else SystemClock.uptimeMillis()
        val cx = centre(width)
        val r = unit * 0.9f
        val cy = top + unit * 2.92f
        val sway = sin(t / 420.0).toFloat() * r * 0.22f

        line.color = FUR
        line.strokeWidth = r * 0.26f
        path.reset()
        path.moveTo(cx + r * 1.1f, height.toFloat())
        path.cubicTo(cx + r * 2.1f, height - r * 0.2f, cx + r * 1.5f + sway, cy, cx + r * 1.95f + sway, cy - r * 0.55f)
        c.drawPath(path, line)

        // arms (under the keys, so the letters stay readable)
        line.strokeWidth = r * 0.34f
        for (i in paws.indices) {
            if (paws[i].key == null) continue
            val from = cx + (if (i == 0) -r else r)
            c.drawLine(from, cy + r * 0.6f, pawX(i, cx, r), pawY(i, cy + r * 0.6f), line)
        }

        fill.color = FUR
        oval.set(cx - r * 1.2f, cy + r * 0.1f, cx + r * 1.2f, height + r)
        c.drawRoundRect(oval, r * 0.8f, r * 0.8f, fill)
        for (side in intArrayOf(-1, 1)) {
            ear(c, cx, cy, r, side, FUR, 1f)
            ear(c, cx, cy, r, side, PINK, 0.55f)
        }
        fill.color = FUR
        oval.set(cx - r * 1.3f, cy - r * 0.78f, cx + r * 1.3f, cy + r * 0.85f)
        c.drawOval(oval, fill)

        // eyes, with a short blink every few seconds
        val open = if (t % 3600L > 3450L) 0.12f else 1f
        for (side in intArrayOf(-1, 1)) {
            val ex = cx + side * r * 0.52f
            fill.color = EYE
            oval.set(ex - r * 0.24f, cy - r * 0.26f * open, ex + r * 0.24f, cy + r * 0.26f * open)
            c.drawOval(oval, fill)
            fill.color = FUR
            oval.set(ex - r * 0.07f, cy - r * 0.2f * open, ex + r * 0.07f, cy + r * 0.2f * open)
            c.drawOval(oval, fill)
        }
        fill.color = PINK
        c.drawCircle(cx, cy + r * 0.34f, r * 0.09f, fill)
    }

    private fun ear(c: Canvas, cx: Float, cy: Float, r: Float, side: Int, color: Int, s: Float) {
        val bx = cx + side * r * 0.78f
        val by = cy - r * 0.55f
        path.reset()
        path.moveTo(bx - side * r * 0.5f * s, by)
        path.lineTo(bx + side * r * 0.3f * s, by - r * 0.85f * s)
        path.lineTo(bx + side * r * 0.45f * s, by + r * 0.3f * s)
        path.close()
        fill.color = color
        c.drawPath(path, fill)
    }

    /** Paws, drawn over the keycaps. [label] redraws the key's letter on top of the paw. */
    fun drawPaws(c: Canvas, width: Int, top: Float, unit: Float, label: (KeyboardView.Key, Float, Float) -> Unit) {
        val cx = centre(width)
        val r = unit * 0.9f
        val shoulder = top + unit * 2.92f + r * 0.6f
        for (i in paws.indices) {
            val k = paws[i].key ?: continue
            val px = pawX(i, cx, r)
            val py = pawY(i, shoulder)
            fill.color = FUR
            c.drawCircle(px, py, r * 0.36f, fill)
            fill.color = PINK
            oval.set(px - r * 0.17f, py - r * 0.03f, px + r * 0.17f, py + r * 0.23f)
            c.drawOval(oval, fill)
            for (j in -1..1) c.drawCircle(px + j * r * 0.18f, py - r * (if (j == 0) 0.2f else 0.13f), r * 0.075f, fill)
            if (paws[i].reach > 0.8f) label(k, px, py)
        }
    }

    private companion object {
        const val FUR = 0xFF101614.toInt()
        const val PINK = 0xFFD98C8C.toInt()
        const val EYE = 0xFFE8D36A.toInt()
    }
}
