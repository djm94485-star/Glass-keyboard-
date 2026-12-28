package com.glasskeys.keyboard

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The drawn themes: Assassin, Gilded and Iron Suit. Each one has its own keycaps, strip buttons,
 * key popup and press animation. Everything is drawn with code; no image assets.
 */
class ThemeFx(private val id: String, private val d: Float) {

    companion object {
        fun handles(id: String) = id == Themes.ASSASSIN || id == Themes.GILDED || id == Themes.IRON_SUIT ||
            id == Themes.BUMBLE_BEE || id == Themes.RETROFIRED
    }

    private class Hit(val r: RectF, val x: Float, val y: Float, val t0: Long, val space: Boolean)
    private class Dot(val x: Float, val y: Float, val t: Long)

    private val hits = ArrayList<Hit>()
    private val trail = ArrayList<Dot>()
    private var coreX = 0f
    private var coreY = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val box = RectF()

    private val assassin = id == Themes.ASSASSIN
    private val gilded = id == Themes.GILDED
    private val iron = id == Themes.IRON_SUIT
    private val bee = id == Themes.BUMBLE_BEE
    private val retro = id == Themes.RETROFIRED

    val typeface: Typeface = if (gilded) Typeface.create(Typeface.SERIF, Typeface.BOLD) else Typeface.DEFAULT_BOLD

    /** Gilded letters are always drawn as capitals (display only). */
    val capitals get() = gilded

    private fun c(v: Long) = v.toInt()
    private fun alpha(color: Int, a: Float) = (color and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    fun labelColor(k: KeyboardView.Key, special: Boolean): Int = when {
        assassin -> if (k.type == KeyboardView.T.ENTER) c(0xFFFFFFFF) else c(0xFF1C1A1A)
        bee -> if (k.type == KeyboardView.T.ENTER) c(0xFF1E78E6) else c(0xFF1B1405)
        retro -> if (k.type == KeyboardView.T.ENTER || flashing(k)) c(0xFF17151A) else c(0xFFF4F1EC)
        gilded -> c(0xFFE9CE8E)
        else -> if (k.type == KeyboardView.T.ENTER) c(0xFF1A0A06) else if (special) c(0xFFF6D9A0) else c(0xFFFFF4EE)
    }

    fun hintColor(k: KeyboardView.Key, special: Boolean): Int = when {
        assassin -> c(0xFF8E1B1B)
        gilded -> c(0xFFB79A5B)
        bee -> c(0xFF3A2A05)
        retro -> if (flashing(k)) c(0xFF45414A) else c(0xFFA9A5AE)
        else -> c(0xFFFFD9C8)
    }

    /** Retrofired: the keycap flashes paper white for the first moment of a press. */
    private fun flashing(k: KeyboardView.Key): Boolean {
        val now = SystemClock.uptimeMillis()
        return hits.any { now - it.t0 < 90 && it.r.centerX() == k.rect.centerX() && it.r.centerY() == k.rect.centerY() }
    }

    fun popupTextColor(normal: Int): Int = if (bee || retro) c(0xFF17130A) else normal

    fun reset() {
        hits.clear()
        trail.clear()
    }

    fun press(k: KeyboardView.Key, x: Float, y: Float) {
        if (hits.size > 12) hits.removeAt(0)
        hits.add(Hit(RectF(k.rect), x, y, SystemClock.uptimeMillis(), k.type == KeyboardView.T.SPACE))
        if (gilded || retro) trail.clear()
    }

    /** Finger movement; only Gilded draws a trail. */
    fun move(x: Float, y: Float) {
        if (!gilded && !retro) return
        val last = trail.lastOrNull()
        if (last != null && kotlin.math.hypot(x - last.x, y - last.y) < 4 * d) return
        trail.add(Dot(x, y, SystemClock.uptimeMillis()))
        if (trail.size > 60) trail.removeAt(0)
    }

    private fun life() = if (assassin) 380f else if (gilded) 420f else if (bee) 320f else if (retro) 300f else 700f

    // ---------- shapes ----------
    /** Rectangle with cut corners; [tl], [tr], [br], [bl] are the cut sizes. */
    private fun cut(r: RectF, tl: Float, tr: Float, br: Float, bl: Float): Path {
        path.reset()
        path.moveTo(r.left + tl, r.top)
        path.lineTo(r.right - tr, r.top)
        path.lineTo(r.right, r.top + tr)
        path.lineTo(r.right, r.bottom - br)
        path.lineTo(r.right - br, r.bottom)
        path.lineTo(r.left + bl, r.bottom)
        path.lineTo(r.left, r.bottom - bl)
        path.lineTo(r.left, r.top + tl)
        path.close()
        return path
    }

    private fun diamond(cv: Canvas, x: Float, y: Float, rx: Float, ry: Float, p: Paint) {
        path.reset()
        path.moveTo(x, y - ry)
        path.lineTo(x + rx, y)
        path.lineTo(x, y + ry)
        path.lineTo(x - rx, y)
        path.close()
        cv.drawPath(path, p)
    }

    private fun gradient(r: RectF, top: Long, bottom: Long) {
        fill.color = c(0xFFFFFFFF)
        fill.shader = LinearGradient(0f, r.top, 0f, r.bottom, c(top), c(bottom), Shader.TileMode.CLAMP)
    }

    private fun stroke(color: Int, w: Float) {
        line.shader = null
        line.color = color
        line.strokeWidth = w * d
    }

    // ---------- background ----------
    fun background(cv: Canvas, w: Int, h: Int, rowsTop: Float) {
        if (coreY == 0f) coreX = w / 2f   // until the space bar has been drawn once
        if (assassin) {
            // thorny dark edges down both sides
            fill.shader = null
            fill.color = c(0xFF22343C)
            var y = rowsTop
            while (y < h - 8 * d) {
                for (side in 0..1) {
                    val x = if (side == 0) 0f else w.toFloat()
                    val dir = if (side == 0) 1f else -1f
                    path.reset()
                    path.moveTo(x, y)
                    path.lineTo(x + dir * 6 * d, y + 5 * d)
                    path.lineTo(x, y + 10 * d)
                    path.close()
                    cv.drawPath(path, fill)
                }
                y += 9 * d
            }
        } else if (gilded) {
            stroke(c(0x14D8B56A), 1f)
            val step = 16 * d
            var y = rowsTop
            while (y < h) {
                cv.drawLine(0f, y + step * 2, step * 2, y, line)
                cv.drawLine(w.toFloat(), y + step * 2, w - step * 2, y, line)
                y += step
            }
            stroke(c(0x66C9A45C), 1f)
            cv.drawLine(10 * d, rowsTop - 3 * d, w - 10 * d, rowsTop - 3 * d, line)
            fill.shader = null
            fill.color = c(0xFFC9A45C)
            diamond(cv, w / 2f, rowsTop - 3 * d, 3 * d, 3 * d, fill)
        } else if (bee) {
            fill.shader = null
            fill.color = c(0xFFF2B51D)   // underline below the middle strip button
            cv.drawRect(w * 0.45f, rowsTop - 5 * d, w * 0.55f, rowsTop - 3 * d, fill)
            stroke(c(0x665A4512), 1f)
            cv.drawLine(0f, rowsTop - 2 * d, w.toFloat(), rowsTop - 2 * d, line)
        } else if (retro) {
            // halftone dots, cyan on the left and red on the right
            fill.shader = null
            val step = 9 * d
            var y = rowsTop + step
            var row = 0
            while (y < h) {
                var x = if (row % 2 == 0) step / 2 else step
                while (x < w) {
                    val edge = kotlin.math.abs(x / w - 0.5f) * 2f
                    fill.color = alpha(if (x < w / 2) c(0xFF2BB8C8) else c(0xFFE0303F), 0.28f * edge * edge)
                    cv.drawCircle(x, y, 2 * d * edge, fill)
                    x += step
                }
                y += step
                row++
            }
            box.set(6 * d, 8 * d, w - 6 * d, rowsTop - 4 * d)
            offsetFrame(cv, box)
        } else {
            stroke(c(0x88C9923F), 1.2f)
            val y = rowsTop - 3 * d
            cv.drawLine(0f, y, w.toFloat(), y, line)
            stroke(c(0x55C9923F), 1f)
            cv.drawLine(w * 0.24f, y, w * 0.32f, y - 30 * d, line)
            cv.drawLine(w * 0.76f, y, w * 0.68f, y - 30 * d, line)
        }
    }

    // ---------- keycaps ----------
    fun cap(cv: Canvas, r: RectF, k: KeyboardView.Key, special: Boolean, p: Float) {
        when {
            assassin -> assassinCap(cv, r, k, special, p)
            gilded -> gildedCap(cv, r, k, p)
            iron -> ironCap(cv, r, k, special, p)
            bee -> beeCap(cv, r, k, p)
            else -> retroCap(cv, r, k, special)
        }
        fill.shader = null
    }

    private fun assassinCap(cv: Canvas, r: RectF, k: KeyboardView.Key, special: Boolean, p: Float) {
        val n = 2.5f * d
        box.set(r.left, r.top + 2 * d, r.right, r.bottom + 2 * d)
        fill.shader = null
        fill.color = c(0x99000000)
        cv.drawPath(cut(box, n, n, n, n), fill)
        if (k.type == KeyboardView.T.ENTER) {
            gradient(r, 0xFF4A4B4F, 0xFF25262A)
            cv.drawPath(cut(r, n, n, n, n), fill)
            gradient(r, 0xFFC92A2A, 0xFF8C1414)
            box.set(r.left + r.width() * 0.34f, r.top + 3 * d, r.right - 2 * d, r.top + r.height() * 0.70f)
            cv.drawRoundRect(box, 4 * d, 4 * d, fill)
            return
        }
        if (special) gradient(r, 0xFF9C978F, 0xFF77726B) else gradient(r, 0xFFD6D1C8, 0xFFADA89F)
        cv.drawPath(cut(r, n, n, n, n), fill)
        fill.shader = null
        if (p > 0f) {   // the pressed card turns ice blue
            fill.color = alpha(c(0xFFCDEEFF), 0.75f * p)
            cv.drawPath(cut(r, n, n, n, n), fill)
        }
        if (k.type == KeyboardView.T.SPACE) {
            val y = r.top + r.height() * 0.34f
            fill.color = c(0xFFA81F22)
            cv.drawRect(r.left, y - 4.5f * d, r.right, y + 4.5f * d, fill)
            fill.color = c(0xFF2A2A2E)
            diamond(cv, r.centerX(), y, 8 * d, 8 * d, fill)
            fill.color = c(0xFFE8E2DA)
            diamond(cv, r.centerX(), y, 3 * d, 3 * d, fill)
        } else if (special) {
            fill.color = c(0xFF2B2B2F)
            cv.drawRect(r.left + n, r.top, r.right - n, r.top + 3 * d, fill)
            cv.drawRect(r.left + n, r.bottom - 4 * d, r.right - n, r.bottom, fill)
        } else {
            stroke(c(0xFFA01C1F), 2.6f)
            cv.drawLine(r.left + 3 * d, r.top + 11 * d, r.left + 10 * d, r.top + 3 * d, line)
            stroke(c(0x55403A34), 0.9f)
            cv.drawCircle(r.left + 6 * d, r.bottom - 6 * d, 2.2f * d, line)
            cv.drawCircle(r.right - 6 * d, r.bottom - 6 * d, 2.2f * d, line)
        }
    }

    private fun gildedCap(cv: Canvas, r: RectF, k: KeyboardView.Key, p: Float) {
        val n = 5 * d
        gradient(r, 0xFF1E1D1B, 0xFF0D0D0C)
        cv.drawPath(cut(r, n, n, n, n), fill)
        fill.shader = null
        if (p > 0f) {
            fill.color = alpha(c(0xFFD9A93F), 0.32f * p)
            cv.drawPath(cut(r, n, n, n, n), fill)
        }
        line.color = c(0xFFFFFFFF)
        line.strokeWidth = 1.4f * d
        line.shader = LinearGradient(
            r.left, r.top, r.right, r.bottom,
            intArrayOf(c(0xFFF3DC9A), c(0xFF7C5E28), c(0xFFD9B566)), null, Shader.TileMode.CLAMP
        )
        cv.drawPath(cut(r, n, n, n, n), line)
        box.set(r)
        box.inset(3.2f * d, 3.2f * d)
        stroke(c(0x66B8964F), 0.8f)
        cv.drawPath(cut(box, n * 0.7f, n * 0.7f, n * 0.7f, n * 0.7f), line)
        if (k.type == KeyboardView.T.SPACE) {
            val y = r.centerY()
            fill.color = c(0xFFD9B566)
            diamond(cv, r.centerX(), y, 4 * d, 9 * d, fill)
            diamond(cv, r.left + 13 * d, y, 7 * d, 10 * d, fill)
            diamond(cv, r.right - 13 * d, y, 7 * d, 10 * d, fill)
            stroke(c(0x99C9A45C), 0.9f)
            cv.drawLine(r.left + 22 * d, y, r.centerX() - 10 * d, y, line)
            cv.drawLine(r.centerX() + 10 * d, y, r.right - 22 * d, y, line)
            for (i in -3..3) {   // little sunburst above the centre stone
                val a = Math.toRadians(-90.0 + i * 22)
                cv.drawLine(
                    r.centerX() + (11 * d * cos(a)).toFloat(), y + (11 * d * sin(a)).toFloat(),
                    r.centerX() + (15 * d * cos(a)).toFloat(), y + (15 * d * sin(a)).toFloat(), line
                )
            }
        }
    }

    private fun ironCap(cv: Canvas, r: RectF, k: KeyboardView.Key, special: Boolean, p: Float) {
        val big = 8 * d
        val small = 2 * d
        val left = r.centerX() < coreX
        fun shape(b: RectF) = if (left) cut(b, small, big, small, small) else cut(b, big, small, small, small)
        when {
            k.type == KeyboardView.T.ENTER -> gradient(r, 0xFFEBC15E, 0xFFB98526)
            special -> gradient(r, 0xFF3A0A0C, 0xFF200406)
            else -> gradient(r, 0xFFC4202B, 0xFF7E0D16)
        }
        cv.drawPath(shape(r), fill)
        fill.shader = null
        if (p > 0f) {
            fill.color = alpha(c(0xFFFF7A3D), 0.8f * p)
            cv.drawPath(shape(r), fill)
        }
        stroke(c(0xAAD9A04A), 1f)
        cv.drawPath(shape(r), line)
        fill.color = c(0xFFD9A04A)
        cv.drawCircle(r.left + 4.5f * d, r.bottom - 4.5f * d, 1.1f * d, fill)
        if (k.type == KeyboardView.T.SPACE) {
            coreX = r.centerX()
            coreY = r.centerY()
            stroke(c(0x55FFB38A), 1f)
            cv.drawLine(r.left, r.centerY(), r.centerX(), r.bottom - 5 * d, line)
            cv.drawLine(r.right, r.centerY(), r.centerX(), r.bottom - 5 * d, line)
            core(cv, r.centerX(), r.centerY(), r.height() * 0.36f, p)
        }
    }

    /** The glowing hexagon core in the space bar. */
    private fun core(cv: Canvas, x: Float, y: Float, s: Float, hot: Float) {
        fill.color = c(0xFFFFFFFF)
        fill.shader = RadialGradient(
            x, y, s * 2f, intArrayOf(alpha(if (hot > 0.3f) c(0xFFFFF1D0) else c(0xFF6FEFFF), 0.75f), 0), null,
            Shader.TileMode.CLAMP
        )
        cv.drawCircle(x, y, s * 2f, fill)
        path.reset()
        for (i in 0..5) {
            val a = Math.toRadians(60.0 * i)
            val px = x + (s * cos(a)).toFloat()
            val py = y + (s * sin(a)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        fill.shader = RadialGradient(
            x, y, s, c(0xFFFFFFFF), if (hot > 0.3f) c(0xFFFFE2A8) else c(0xFF3FD8EA), Shader.TileMode.CLAMP
        )
        cv.drawPath(path, fill)
        fill.shader = null
        stroke(c(0xFFBDF8FF), 1.2f)
        cv.drawPath(path, line)
    }

    /** Bumble Bee: a yellow armour plate in two halves that slide apart over a blue core. */
    private fun beeCap(cv: Canvas, r: RectF, k: KeyboardView.Key, p: Float) {
        val space = k.type == KeyboardView.T.SPACE
        val n = 4 * d
        val tip = 4 * d
        fill.shader = null
        fill.color = c(0xFF050506)
        box.set(r.left - d, r.top + 2 * d, r.right + d, r.bottom + 2 * d)
        cv.drawPath(cut(box, n, n, n, n), fill)
        // blue flanks, and the core that shows when the plate opens
        fill.color = c(0xFF1D4F86)
        cv.drawRect(r.left, r.top + r.height() * 0.42f, r.right, r.bottom - 3 * d, fill)
        if (p > 0f) {
            fill.color = alpha(c(0xFF4AA8FF), p)
            cv.drawRect(r.centerX() - 4 * d * p, r.top + 2 * d, r.centerX() + 4 * d * p, r.bottom - 4 * d, fill)
        }
        val gap = 3.5f * d * p
        val side = 2 * d
        val mid = r.centerX()
        for (s in intArrayOf(-1, 1)) {
            val outer = (if (s < 0) r.left + side else r.right - side) + s * gap * 0.6f
            val inner = mid + s * gap
            path.reset()
            path.moveTo(inner, r.top)
            path.lineTo(outer - s * n, r.top)
            path.lineTo(outer, r.top + n)
            path.lineTo(outer, r.bottom - tip - 2 * d)
            path.lineTo(outer - s * n, r.bottom - tip)
            path.lineTo(inner + s * 3 * d, r.bottom - tip)
            path.lineTo(inner, r.bottom)
            path.close()
            fill.color = c(0xFFFFFFFF)
            fill.shader = LinearGradient(
                0f, r.top, 0f, r.bottom,
                intArrayOf(c(0xFFFFE489), c(0xFFF0B814), c(0xFF8A6508), c(0xFFFFD85A)),
                floatArrayOf(0f, 0.35f, 0.68f, 1f), Shader.TileMode.CLAMP
            )
            cv.drawPath(path, fill)
            fill.shader = null
        }
        stroke(c(0x99553D00), 0.8f)
        if (space) {   // three plates with a chevron in the middle
            val w = r.width()
            for (s in intArrayOf(-1, 1)) {
                val x = mid + s * w * 0.2f
                cv.drawLine(x + s * 5 * d, r.top, x - s * 3 * d, r.centerY(), line)
                cv.drawLine(x - s * 3 * d, r.centerY(), x + s * 5 * d, r.bottom - tip, line)
            }
            cv.drawLine(mid - 14 * d, r.top + 10 * d, mid, r.centerY() + 3 * d, line)
            cv.drawLine(mid, r.centerY() + 3 * d, mid + 14 * d, r.top + 10 * d, line)
        } else if (gap == 0f) {
            cv.drawLine(mid, r.top, mid, r.bottom, line)
        }
    }

    /** A dark panel with a red edge shifted one way and a cyan edge the other, like a misprint. */
    private fun offsetFrame(cv: Canvas, r: RectF) {
        val o = 1.6f * d
        stroke(c(0xFFD92B3A), 1.3f)
        cv.drawRect(r.left - o, r.top - o, r.right - o, r.bottom - o, line)
        stroke(c(0xFF2BB8C8), 1.3f)
        cv.drawRect(r.left + o, r.top + o, r.right + o, r.bottom + o, line)
    }

    private fun star(cx: Float, cy: Float, rx: Float, ry: Float, points: Int): Path {
        path.reset()
        for (i in 0 until points * 2) {
            val a = Math.PI * i / points
            val s = if (i % 2 == 0) 1f else 0.8f
            val x = cx + (rx * s * cos(a)).toFloat()
            val y = cy + (ry * s * sin(a)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun retroCap(cv: Canvas, r: RectF, k: KeyboardView.Key, special: Boolean) {
        val flash = flashing(k)
        if (k.type == KeyboardView.T.ENTER) {   // comic burst
            val rad = min(r.width(), r.height() * 1.15f) * 0.56f
            fill.shader = null
            fill.color = c(0xFF2BB8C8)
            cv.drawPath(star(r.centerX() + 2 * d, r.centerY() + 2 * d, rad, rad, 14), fill)
            fill.color = if (flash) c(0xFF35E0D2) else c(0xFFE23342)
            cv.drawPath(star(r.centerX(), r.centerY(), rad, rad, 14), fill)
            return
        }
        offsetFrame(cv, r)
        if (flash) gradient(r, 0xFFF4F1E6, 0xFFCFCCC0)
        else if (special) gradient(r, 0xFF36333D, 0xFF211F26)
        else gradient(r, 0xFF2A2830, 0xFF18171C)
        cv.drawRect(r, fill)
        fill.shader = null
        // dot shading in the lower right corner
        for (i in 0..4) for (j in 0..(4 - i)) {
            fill.color = alpha(c(0xFFE0303F), 0.75f - 0.13f * (i + j))
            cv.drawCircle(r.right - 3 * d - i * 3.2f * d, r.bottom - 3 * d - j * 3.2f * d, 0.9f * d, fill)
        }
        if (special) {
            stroke(c(0x557E7A86), 0.8f)
            for (i in 1..3) cv.drawLine(r.left + 2 * d, r.top + i * 4 * d, r.left + i * 4 * d, r.top + 2 * d, line)
        }
    }

    // ---------- strip buttons and popup ----------
    fun stripCap(cv: Canvas, r: RectF, k: KeyboardView.Key, p: Float) {
        val n = 9 * d
        if (gilded) {
            box.set(r.left - 5 * d, r.top, r.right + 5 * d, r.bottom)
            fill.shader = null
            fill.color = if (p > 0f) alpha(c(0xFFD9A93F), 0.3f * p) else c(0xFF131211)
            cv.drawPath(cut(box, n, n, n, n), fill)
            stroke(c(0xFFC9A45C), 1.4f)
            cv.drawPath(cut(box, n, n, n, n), line)
        } else if (iron && k.type == KeyboardView.T.CLIPS) {
            box.set(r.left - 14 * d, r.top, r.right + 14 * d, r.bottom)
            gradient(box, 0xFFC4202B, 0xFF7E0D16)
            cv.drawPath(cut(box, n, n, n * 1.6f, n * 1.6f), fill)
            fill.shader = null
            stroke(c(0xFFD9A04A), 1.3f)
            cv.drawPath(cut(box, n, n, n * 1.6f, n * 1.6f), line)
        } else if (p > 0f) {
            fill.shader = null
            fill.color = alpha(c(0xFFFFFFFF), 0.18f * p)
            cv.drawCircle(r.centerX(), r.centerY(), r.width() / 2, fill)
        }
    }

    fun popup(cv: Canvas, r: RectF) {
        val n = 7 * d
        fill.shader = null
        if (bee) {   // the same split plate, opened wide
            // pass a copy: beeCap reuses [box] while it draws
            beeCap(cv, RectF(r), KeyboardView.Key("", KeyboardView.T.CHAR), 0.7f)
            fill.shader = null
            fill.color = alpha(c(0xFFF6C526), 0.92f)   // bridge so the letter stays readable
            cv.drawCircle(r.centerX(), r.centerY(), r.height() * 0.26f, fill)
            return
        }
        if (retro) {   // jagged speech bubble
            fill.color = c(0xFFE23342)
            cv.drawPath(star(r.centerX() - 2 * d, r.centerY(), r.width() * 0.6f, r.height() * 0.55f, 13), fill)
            fill.color = c(0xFF2BB8C8)
            cv.drawPath(star(r.centerX() + 2 * d, r.centerY(), r.width() * 0.6f, r.height() * 0.55f, 13), fill)
            fill.color = c(0xFFF4F1E6)
            path.reset()
            path.moveTo(r.centerX() - 7 * d, r.bottom - 6 * d)
            path.lineTo(r.centerX() + 2 * d, r.bottom + 7 * d)
            path.lineTo(r.centerX() + 7 * d, r.bottom - 6 * d)
            path.close()
            cv.drawPath(path, fill)
            cv.drawPath(star(r.centerX(), r.centerY(), r.width() * 0.6f, r.height() * 0.55f, 13), fill)
            return
        }
        fill.color = if (assassin) c(0xFF151A1C) else if (gilded) c(0xFF151310) else c(0xFF2A0508)
        cv.drawPath(cut(r, n, n, n, n), fill)
        if (assassin) {   // icy frame with shards at the corners
            stroke(c(0xFFA9E6FF), 3f)
            cv.drawPath(cut(r, n, n, n, n), line)
            fill.color = c(0xFFA9E6FF)
            diamond(cv, r.left + n / 2, r.top + n / 2, 3 * d, 6 * d, fill)
            diamond(cv, r.right - n / 2, r.bottom - n / 2, 3 * d, 6 * d, fill)
            diamond(cv, r.centerX(), r.bottom, 6 * d, 4 * d, fill)
        } else {
            stroke(if (gilded) c(0xFFD9B566) else c(0xFFD9A04A), 1.5f)
            cv.drawPath(cut(r, n, n, n, n), line)
        }
    }

    // ---------- animations ----------
    /** Drawn under the keys: Iron Suit's power lines from the core to the pressed key. */
    fun under(cv: Canvas) {
        if (!iron || coreY == 0f) return
        val now = SystemClock.uptimeMillis()
        for (h in hits) {
            if (h.space) continue
            val t = (now - h.t0) / life()
            if (t >= 1f) continue
            val kx = h.r.centerX()
            val ky = h.r.bottom
            val bend = ky + min(kotlin.math.abs(coreX - kx), max(0f, coreY - ky))
            path.reset()
            path.moveTo(coreX, coreY)
            path.lineTo(kx, bend)
            path.lineTo(kx, ky)
            stroke(alpha(c(0xFF6FEFFF), 0.8f * (1f - t)), 1.2f)
            cv.drawPath(path, line)
            val s = min(1f, t * 2.5f)   // spark running up the line
            fill.shader = null
            fill.color = alpha(c(0xFFE8FDFF), 1f - t)
            cv.drawCircle(coreX + (kx - coreX) * s, coreY + (ky - coreY) * s, 2.2f * d, fill)
        }
    }

    /** Drawn over the keys. Returns true while something is still animating. */
    fun over(cv: Canvas): Boolean {
        val now = SystemClock.uptimeMillis()
        hits.removeAll { now - it.t0 >= life() }
        for (h in hits) {
            val t = ((now - h.t0) / life()).coerceIn(0f, 1f)
            when {
                assassin -> slash(cv, h, t)
                gilded -> burst(cv, h, t)
                iron -> surge(cv, h, t)
                bee -> beam(cv, h, t)
                else -> glitch(cv, h, t, now)
            }
        }
        trail.removeAll { now - it.t >= 450 }
        if (trail.size > 1) drawTrail(cv, now)
        return hits.isNotEmpty() || trail.isNotEmpty()
    }

    /** Bumble Bee: a blue beam shoots up out of the opening plate. */
    private fun beam(cv: Canvas, h: Hit, t: Float) {
        if (h.space) return
        val x = h.r.centerX()
        stroke(alpha(c(0xFF4AA8FF), 0.9f * (1f - t)), 2.5f * (1f - t) + 0.5f)
        cv.drawLine(x, h.r.top + 4 * d, x, h.r.top - h.r.height() * 0.5f * min(1f, t * 3f), line)
    }

    /** Retrofired: torn scan lines that jump sideways while fading. */
    private fun glitch(cv: Canvas, h: Hit, t: Float, now: Long) {
        val frame = (now / 45).toInt()
        fill.shader = null
        for (i in 0..3) {
            val shift = (((frame * 7 + i * 13) % 11) - 5) * d
            val y = h.r.top + h.r.height() * (0.14f + 0.23f * i + 0.04f * (frame % 3))
            fill.color = alpha(if (i % 2 == 0) c(0xFFE0303F) else c(0xFF2BD8E8), 0.9f * (1f - t))
            cv.drawRect(h.r.left + shift, y, h.r.right + shift, y + 1.6f * d, fill)
        }
        fill.color = alpha(c(0xFF2BB8C8), 0.18f * (1f - t))
        cv.drawRect(h.r.left - 4 * d, h.r.top + 4 * d, h.r.centerX(), h.r.bottom - 4 * d, fill)
    }

    /** Assassin: a thin blade cut that sweeps across the key and fades. */
    private fun slash(cv: Canvas, h: Hit, t: Float) {
        val cx = h.r.centerX()
        val cy = h.r.centerY()
        val tall = h.r.height()
        val dx = if (h.space) h.r.width() * 0.55f else tall * 0.55f
        val dy = if (h.space) tall * 0.55f else tall * 0.85f
        val grow = min(1f, 0.35f + t * 3f)
        val fade = if (t < 0.45f) 1f else (1f - t) / 0.55f
        val x0 = cx - dx
        val y0 = cy + dy
        val x1 = x0 + 2 * dx * grow
        val y1 = y0 - 2 * dy * grow
        val mx = (x0 + x1) / 2
        val my = (y0 + y1) / 2
        // two curves between the same ends give a blade that is pointed at both tips
        fun blade(bend: Float, width: Float) {
            path.reset()
            path.moveTo(x0, y0)
            path.quadTo(mx + bend, my + bend * 0.6f, x1, y1)
            path.quadTo(mx + bend + width, my + bend * 0.6f + width * 0.6f, x0, y0)
            path.close()
        }
        fill.shader = null
        blade(9 * d, 6 * d)
        fill.color = alpha(c(0xFFD9606A), 0.45f * fade)
        cv.drawPath(path, fill)
        blade(10 * d, 2.6f * d)
        fill.color = alpha(c(0xFFFFFFFF), fade)
        cv.drawPath(path, fill)
    }

    /** Gilded: a star of gold rays bursting from the finger. */
    private fun burst(cv: Canvas, h: Hit, t: Float) {
        val size = if (h.space) 1.6f else 1f
        val inner = (6f + 10f * t) * d * size
        val outer = (13f + 22f * t) * d * size
        stroke(alpha(c(0xFFE9C46A), 1f - t), 1.3f)
        for (i in 0..7) {
            val a = Math.toRadians(45.0 * i)
            val end = if (i % 2 == 0) outer else outer * 0.8f
            cv.drawLine(
                h.x + (inner * cos(a)).toFloat(), h.y + (inner * sin(a)).toFloat(),
                h.x + (end * cos(a)).toFloat(), h.y + (end * sin(a)).toFloat(), line
            )
        }
        fill.shader = null
        fill.color = alpha(c(0xFFFFF0C4), (1f - t * 2f))
        diamond(cv, h.x, h.y, 3 * d, 3 * d, fill)
    }

    /** Gilded: the gold ribbon that follows a sliding finger, with sparks. */
    private fun drawTrail(cv: Canvas, now: Long) {
        for (i in 1 until trail.size) {
            val a = trail[i - 1]
            val b = trail[i]
            val f = 1f - (now - b.t) / 450f
            stroke(alpha(if (retro) c(0xFFE23342) else c(0xFFE0B455), f), 1f + 3f * f)
            cv.drawLine(a.x, a.y, b.x, b.y, line)
            if (gilded && i % 5 == 0) {
                val s = 9 * d * f
                stroke(alpha(c(0xFFF6DD9A), f), 1f)
                cv.drawLine(b.x - s, b.y, b.x + s, b.y, line)
                cv.drawLine(b.x, b.y - s, b.x, b.y + s, line)
                box.set(b.x - s, b.y - s, b.x + s, b.y + s)
                stroke(alpha(c(0xFFC9A45C), f * 0.45f), 0.8f)
                cv.drawRect(box, line)
            }
        }
    }

    /** Iron Suit: the key charges orange-hot, then a plate outline drops away. */
    private fun surge(cv: Canvas, h: Hit, t: Float) {
        val cx = h.r.centerX()
        val cy = h.r.centerY()
        val heat = max(0f, 1f - t * 1.8f)
        if (heat > 0f) {
            val rad = if (h.space) h.r.width() * 0.75f else h.r.width() * 1.25f
            fill.color = c(0xFFFFFFFF)
            fill.shader = RadialGradient(
                cx, cy, rad, intArrayOf(alpha(c(0xFFFF9A55), 0.75f * heat), alpha(c(0xFFFF4A2A), 0.3f * heat), 0),
                null, Shader.TileMode.CLAMP
            )
            cv.drawCircle(cx, cy, rad, fill)
            fill.shader = null
        }
        if (!h.space) {
            val drop = 4 * d * t
            box.set(h.r.left + 1.5f * d, h.r.top + 3 * d + drop, h.r.right - 1.5f * d, h.r.bottom - 3 * d + drop)
            stroke(alpha(c(0xFFFFE3BC), 1f - t), 1.8f)
            cv.drawPath(cut(box, 3 * d, 8 * d, 3 * d, 3 * d), line)
        }
    }
}
