package com.glasskeys.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceManager
import kotlin.math.abs
import kotlin.math.roundToInt

class ResizeActivity : AppCompatActivity() {
    private var h = 52
    private var l = 0
    private var r = 0
    private var land = false
    private var minH = 40
    private var maxH = 70
    private var maxSide = 20
    private lateinit var kb: KeyboardView
    private lateinit var handles: Handles

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = PreferenceManager.getDefaultSharedPreferences(this)
        land = KeyboardView.isLandscape(this)
        if (land) {
            minH = 28
            maxH = KeyboardView.maxLandKeyDp(this)
            maxSide = 35
        }
        // Rotating recreates this screen: only restore unsaved values from the same orientation.
        val saved = savedInstanceState?.takeIf { it.getBoolean("land") == land }
        h = (saved?.getInt("h") ?: KeyboardView.storedKeyDp(this)).coerceIn(minH, maxH)
        l = saved?.getInt("l") ?: KeyboardView.storedSide(this, true)
        r = saved?.getInt("r") ?: KeyboardView.storedSide(this, false)
        kb = KeyboardView(this)
        kb.configurePreview(Themes.resolve(this))
        handles = Handles(this)
        val bar = LinearLayout(this)
        fun button(t: String, run: () -> Unit) = bar.addView(Button(this).apply {
            text = t
            setOnClickListener { run() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        button("Reset") {
            h = if (land) KeyboardView.autoLandKeyDp(this) else 52
            l = 0
            r = 0
            update()
        }
        button("Save") {
            p.edit()
                .putInt(if (land) "land_key_height" else "key_height", h)
                .putInt(if (land) "land_left" else "kb_left", l)
                .putInt(if (land) "land_right" else "kb_right", r)
                .apply()
            finish()
        }
        val root = FrameLayout(this)
        root.fitsSystemWindows = true
        root.addView(kb, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        root.addView(handles, FrameLayout.LayoutParams(-1, -1))
        root.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        setContentView(root)
        update()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBoolean("land", land)
        out.putInt("h", h); out.putInt("l", l); out.putInt("r", r)
    }

    private fun update() {
        val mode = if (land) "Landscape" else "Portrait"
        title = "$mode · Height $h dp · Left $l% · Right $r%"
        kb.setSize(h, l, r)
        handles.invalidate()
    }

    private inner class Handles(c: Context) : View(c) {
        private val d = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B96F7.toInt() }
        private var mode = 0
        private var sx = 0f
        private var sy = 0f
        private var start = 0

        private fun left() = 7 * d + width * l / 100f
        private fun right() = width - 7 * d - width * r / 100f
        private fun top() = kb.top.toFloat()
        private fun midY() = (kb.top + kb.bottom) / 2f

        override fun onDraw(c: Canvas) {
            paint.strokeWidth = 2 * d
            c.drawLine(left(), top(), right(), top(), paint)
            c.drawLine(left(), top(), left(), kb.bottom.toFloat(), paint)
            c.drawLine(right(), top(), right(), kb.bottom.toFloat(), paint)
            c.drawCircle((left() + right()) / 2, top(), 12 * d, paint)
            // Middle |<->| handle: key width.
            val cx = (left() + right()) / 2
            paint.strokeWidth = 4 * d
            c.drawLine(cx - 30 * d, midY() - 18 * d, cx - 30 * d, midY() + 18 * d, paint)
            c.drawLine(cx + 30 * d, midY() - 18 * d, cx + 30 * d, midY() + 18 * d, paint)
            c.drawLine(cx - 22 * d, midY(), cx + 22 * d, midY(), paint)
            paint.strokeWidth = 2 * d
            c.drawCircle(left() + 5 * d, midY(), 12 * d, paint)
            c.drawCircle(right() - 5 * d, midY(), 12 * d, paint)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.x; sy = e.y
                    mode = when {
                        abs(e.y - top()) < 32 * d -> 1
                        e.y > top() && abs(e.x - left()) < 40 * d -> 2
                        e.y > top() && abs(e.x - right()) < 40 * d -> 3
                        abs(e.y - midY()) < 32 * d && abs(e.x - (left() + right()) / 2) < 48 * d -> 4
                        else -> 0
                    }
                    start = when (mode) { 1 -> h; 2 -> l; 4 -> (l + r) / 2; else -> r }
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ((e.x - sx) * 100 / width).roundToInt()
                    when (mode) {
                        1 -> h = (start + ((sy - e.y) / (4 * d)).roundToInt()).coerceIn(minH, maxH)
                        2 -> l = (start + dx).coerceIn(0, maxSide)
                        3 -> r = (start - dx).coerceIn(0, maxSide)
                        // Drag left = narrower keys, right = wider.
                        4 -> { l = (start - dx).coerceIn(0, maxSide); r = l }
                    }
                    if (mode != 0) update()
                }
            }
            return true
        }
    }
}
