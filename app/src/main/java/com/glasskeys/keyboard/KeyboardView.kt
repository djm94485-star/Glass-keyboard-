package com.glasskeys.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.BitmapShader
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import android.media.AudioManager
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.preference.PreferenceManager
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Liquid Glass keyboard surface.
 *
 * One custom View draws everything on a Canvas (no child views, no per-key layouts), commits
 * characters on touch-DOWN for minimum latency, and animates keys with a tiny time-based
 * stepper that only invalidates while something is actually moving.
 */
class KeyboardView(context: Context) : View(context) {

    enum class T { CHAR, SHIFT, DEL, SYM, ABC, GLOBE, SPACE, ENTER, SPACER, SUGG, GEAR, EMOJIS, CLIPS, MIC, EMOJI, CLIP, TAB, ACTION, GRID, GIF, MORE, PAGE }

    class Key(var label: String, val type: T, val weight: Float = 1f) {
        val rect = RectF()
        var p = 0f          // press amount 0..1
        var down = false
        var rip = 1f        // ripple progress, 1 = finished
        var rx = 0f
        var hint = ""
        var ry = 0f
    }

    interface Listener {
        fun onKey(key: Key, text: String)
        fun onLongKey(key: Key)
        /** Sliding a finger on the space bar: move the text cursor by [steps] (negative = left). */
        fun onCursorMove(steps: Int) {}
    }

    var listener: Listener? = null

    var shiftState = 0 // 0 off, 1 on, 2 caps lock
        set(v) { field = v; invalidate() }

    private var page = 0

    /** Number/symbol page while [symbols] is on: 0 = numbers & common symbols, 1 = secondary symbols. */
    var symbolPage: Int
        get() = page
        set(v) {
            page = v
            if (symbols) {
                rows = if (page == 1) symbolRows2 else symbolRows
                resetAnim()
                layoutKeys()
                invalidate()
            }
        }

    var symbols = false
        set(v) {
            field = v
            page = 0   // entering (or leaving) symbols always starts on the primary number page
            rows = if (v) symbolRows else letterRows
            resetAnim()
            layoutKeys()
            invalidate()
        }

    var hasAction = false
        set(v) { field = v; invalidate() }

    var enterLabel = "↵"
        set(v) { field = v; invalidate() }

    /** Set by the service: true when real window blur is active (lets the glass be more transparent). */
    var blurActive = false
        set(v) { field = v; invalidate() }

    var themeId = ThemeStore.DEFAULT_ID
        private set

    /** True when the active theme may use real window blur (glass themes only). */
    var glassy = true
        private set

    /** False while the full-height emoji panel covers the keyboard, so the toolbar doesn't show through it. */
    var stripVisible = true
        set(v) { if (field != v) { field = v; invalidate() } }

    /** Static, non-interactive rendering used by the editor, gallery and thumbnails. */
    var preview = false

    // ---------- metrics ----------
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var keyHeightDp = 52
    private var haptic = true
    private var sound = false
    private var popupOn = true
    private var theme: ResolvedTheme = Themes.resolve(context, ThemeStore.DEFAULT_ID)
    private var pal = theme.palette
    private var image: LoadedImage? = null
    private var imageKey = ""
    private var adjust: ImageAdjust? = null
    private var lastSig = ""
    private var imageMaxDim = 1600
    private val imgP = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val srcF = FloatArray(4)
    private var scrim = 0
    /** True while a video plays behind this view: the still frame is not drawn then. */
    var videoMode = false
        set(v) { field = v; invalidate() }

    fun videoTop(): Int = topInset().toInt()

    // ---------- layouts ----------
    private fun chars(s: String) = s.map { Key(it.toString(), T.CHAR) }

    private fun bottom(toggleLabel: String, toggle: T) = listOf(
        Key(toggleLabel, toggle, 1.5f),
        Key("🌐", T.GLOBE, 1f),
        Key(",", T.CHAR, 1f),
        Key("English", T.SPACE, 4f),
        Key(".", T.CHAR, 1f),
        Key("↵", T.ENTER, 1.5f)
    )

    /** Bottom row of both number pages: ABC, [left], 1234 page toggle, space, [right], enter. */
    private fun numBottom(left: String, right: String) = listOf(
        Key("ABC", T.ABC, 1.5f),
        Key(left, T.CHAR, 1f),
        Key("12\n34", T.PAGE, 1f),
        Key("English", T.SPACE, 4f),
        Key(right, T.CHAR, 1f),
        Key("↵", T.ENTER, 1.5f)
    )

    private val tools = listOf(Key("▦", T.GRID), Key("GIF", T.GIF), Key("📋", T.CLIPS), Key("⚙", T.GEAR), Key("🎤", T.MIC))
    private val sugg = List(3) { Key("", T.SUGG, 2f) }
    private var strip: List<Key> = tools

    private val letterRows: List<List<Key>> = listOf(
        chars("qwertyuiop"),
        listOf(Key("", T.SPACER, 0.5f)) + chars("asdfghjkl") + Key("", T.SPACER, 0.5f),
        listOf(Key("⇧", T.SHIFT, 1.5f)) + chars("zxcvbnm") + Key("⌫", T.DEL, 1.5f),
        bottom("?123", T.SYM)
    )

    // Primary number page
    private val symbolRows: List<List<Key>> = listOf(
        chars("1234567890"),
        chars("@#$" + "_&-+()/"),
        listOf(Key("=\\<", T.MORE, 1.5f)) + chars("*\"':;!?") + Key("⌫", T.DEL, 1.5f),
        numBottom(",", ".")
    )

    // Secondary symbols page (reached with =\< , returns with ?123)
    private val symbolRows2: List<List<Key>> = listOf(
        chars("~`|•√π÷×§Δ"),
        chars("£¢€¥^°={}\\"),
        listOf(Key("?123", T.SYM, 1.5f)) + chars("%©®™✓[]") + Key("⌫", T.DEL, 1.5f),
        numBottom("<", ">")
    )

    private var rows: List<List<Key>> = letterRows

    private val cat = PeekCat()

    /** Set for the drawn themes (Assassin, Gilded, Iron Suit). */
    private var fx: ThemeFx? = null

    /** The cat only appears on real key pages, not behind the clipboard or menu panels. */
    private fun catOn() = themeId == Themes.PIKABOO && stripVisible &&
        (rows === letterRows || rows === symbolRows || rows === symbolRows2 || rows === numRows)

    private var numRows: List<List<Key>> = emptyList()

    /** Phone-style number pad. [symbols] = false (the ABC key) goes back to letters. */
    fun showNumpad(phone: Boolean) {
        symbols = true
        fun num(s: String) = Key(s, T.CHAR, 1f)
        numRows = listOf(
            listOf(num("1"), num("2"), num("3"), num("-")),
            listOf(num("4"), num("5"), num("6"), num("\u2423")),
            listOf(num("7"), num("8"), num("9"), Key("⌫", T.DEL, 1f)),
            listOf(if (phone) num("+") else Key("ABC", T.ABC, 1f), num("0"), num("."), Key("↵", T.ENTER, 1f))
        )
        showPanel(numRows)
    }

    init {
        letterRows[0].forEachIndexed { i, k -> k.hint = "1234567890"[i].toString() }
        for (r in listOf(letterRows, symbolRows)) r[3].first { it.label == "," }.hint = "☺"
    }

    /** Replaces the key rows with an emoji or clipboard panel; [symbols] = false restores letters. */
    fun showPanel(panel: List<List<Key>>) {
        rows = panel
        resetAnim()
        layoutKeys()
        invalidate()
    }

    // Space bar: tap types a space on release; sliding sideways moves the cursor instead.
    private var spacePtr = -1
    private var spaceKey: Key? = null
    private var spaceX0 = 0f
    private var spaceAcc = 0f
    private var spaceMoved = false

    private fun resetSpace() {
        spacePtr = -1
        spaceKey = null
        spaceMoved = false
    }

    private var held: Key? = null
    private var longDone = false
    private val longPress = Runnable {
        held?.let { longDone = true; listener?.onLongKey(it) }
    }

    // ---------- paints & scratch objects (allocated once, never in onDraw) ----------
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val shadowP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val sugP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val noiseP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = BitmapShader(makeNoise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    private val rectK = RectF()
    private val rectA = RectF()
    private val rectB = RectF()
    private val srcR = Rect()
    private val dstR = Rect()
    private val clipP = Path()
    private val contPath = Path()

    private var shKey: Shader? = null
    private var shSp: Shader? = null
    private var shAcc: Shader? = null
    private var shBorder: Shader? = null
    private var shFrost: Shader? = null
    private var shStripFill: Shader? = null
    private var shStripSp: Shader? = null
    private var shStripBorder: Shader? = null
    private var shContSheen: Shader? = null
    private var shContBorder: Shader? = null

    // ---------- touch / animation state ----------
    private val pressedKeys = HashMap<Int, Key>()
    private var repeatKey: Key? = null
    private var lastT = 0L
    private val repeater = object : Runnable {
        override fun run() {
            repeatKey?.let {
                listener?.onKey(it, "")
                postDelayed(this, 45)
            }
        }
    }

    // ---------- geometry ----------
    private fun rowHeight() = dp(effectiveKeyDp(context, keyHeightDp).toFloat())
    private fun stripH() = dp(40f)
    private fun topInset() = dp(3f)
    private fun stripTop() = topInset() + dp(10f)
    private fun rowsTop() = stripTop() + stripH() + dp(6f)
    private fun capGapX() = dp(3f)
    private fun capGapY() = dp(4.5f)

    private fun h(v: Long): Int = v.toInt()

    /** Tiny tileable grain that makes the spacebar read as frosted rather than clear glass. */
    private fun makeNoise(): Bitmap {
        val n = 64
        val px = IntArray(n * n)
        val rnd = java.util.Random(7)
        for (i in px.indices) px[i] = (rnd.nextInt(28) shl 24) or 0x00FFFFFF
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    private fun grad(h: Float, c1: Int, c2: Int): Shader =
        LinearGradient(0f, 0f, 0f, max(1f, h), c1, c2, Shader.TileMode.CLAMP)

    private fun rebuildShaders() {
        val kh = rowHeight() - 2 * capGapY()
        val sh = stripH() - dp(4f)
        shKey = grad(kh, pal.keyTop, pal.keyBottom)
        shSp = grad(kh, pal.spTop, pal.spBottom)
        shAcc = grad(kh, ColorUtils.blendARGB(pal.accent, Color.WHITE, 0.28f), pal.accent)
        shBorder = grad(kh, pal.borderTop, pal.borderBottom)
        shFrost = if (pal.light) grad(kh, h(0xF4FFFFFF), h(0xC4FFFFFF))
        else grad(kh, h(0x62FFFFFF), h(0x30FFFFFF))
        shStripFill = grad(sh, pal.keyTop, pal.keyBottom)
        shStripSp = grad(sh, pal.spTop, pal.spBottom)
        shStripBorder = grad(sh, pal.borderTop, pal.borderBottom)
    }

    private fun loadPrefs() {
        val p = PreferenceManager.getDefaultSharedPreferences(context)
        keyHeightDp = storedKeyDp(context)
        haptic = p.getBoolean("haptic", true)
        sound = p.getBoolean("sound", false)
        popupOn = p.getBoolean("popup", true)
        sideL = storedSide(context, true)
        sideR = storedSide(context, false)
        longMs = p.getInt("long_ms", 350).toLong()
    }

    /**
     * Re-reads preferences and the selected theme. The expensive part (shaders, bitmap, layout)
     * only runs when something visible actually changed, so reopening the keyboard in another
     * app doesn't flash or re-layout.
     */
    fun reload(force: Boolean = false) {
        loadPrefs()
        val t = Themes.resolve(context)
        val c = t.custom
        val night = context.resources.configuration.uiMode
        val sig = "${t.id}|${c?.stamp}|${c?.adjust}|${t.keyShape}|${t.frostedSpace}|$keyHeightDp|$sideL|$sideR|$night|${t.palette.accent}|${t.palette.accent2}|${t.palette.bg}|${t.palette.keyTop}"
        if (!force && sig == lastSig) return
        lastSig = sig
        setTheme(t)
    }

    /** Shows [t] in a static, touch-free keyboard (editor / thumbnails). */
    fun configurePreview(t: ResolvedTheme, maxDim: Int = 1280) {
        preview = true
        imageMaxDim = maxDim
        loadPrefs()
        setTheme(t)
    }

    /** Fast path for the brightness slider: only the photo's framing/brightness changed. */
    fun setAdjust(a: ImageAdjust) {
        adjust = a
        rebuildImagePaint()
        invalidate()
    }

    fun setTheme(t: ResolvedTheme) {
        fx = if (ThemeFx.handles(t.id)) ThemeFx(t.id, resources.displayMetrics.density) else null
        theme = t
        themeId = t.id
        glassy = t.glassy
        pal = t.palette
        val c = t.custom
        if (c != null) {
            val key = "${c.id}:${c.stamp}:$imageMaxDim"
            if (key != imageKey || image == null) {
                image = ThemeStore.loadImage(context, c, imageMaxDim)
                imageKey = key
            }
            adjust = c.adjust
        } else {
            image = null
            imageKey = ""
            adjust = null
        }
        rebuildImagePaint()
        rebuildShaders()
        requestLayout()
        layoutKeys()
        invalidate()
    }

    private fun rebuildImagePaint() {
        val a = adjust ?: return
        val g = (CropMath.brightnessFactor(a.brightness) * 255f).toInt().coerceIn(0, 255)
        imgP.colorFilter = LightingColorFilter(Color.rgb(g, g, g), 0)
        scrim = CropMath.scrimAlpha(image?.luma ?: 0f, a.brightness)
    }

    fun setSuggestions(list: List<String>) {
        sugg[1].label = list.getOrNull(0) ?: ""
        sugg[0].label = list.getOrNull(1) ?: ""
        sugg[2].label = list.getOrNull(2) ?: ""
        strip = when {
            list.isEmpty() -> tools
            // A single e-mail address or code gets the whole bar.
            list.size == 1 && (list[0].contains('@') || list[0].all { it.isDigit() }) -> listOf(tools[0], sugg[1])
            else -> listOf(tools[0]) + sugg
        }
        layoutKeys()
        invalidate()
    }

    private var sideL = 0
    private var sideR = 0
    private var longMs = 350L

    fun setSize(h: Int, l: Int, r: Int) {
        keyHeightDp = h; sideL = l; sideR = r
        rebuildShaders(); requestLayout(); layoutKeys(); invalidate()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), heightFor(context, keyHeightDp).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        layoutKeys()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration?) {
        super.onConfigurationChanged(newConfig)
        // Portrait and landscape have their own saved size, so re-read it and re-measure.
        loadPrefs()
        rebuildShaders()
        requestLayout()
        layoutKeys()
        invalidate()
    }

    private fun layoutRow(row: List<Key>, padL: Float, padR: Float, y: Float, h: Float) {
        val sum = row.sumOf { it.weight.toDouble() }.toFloat()
        val unit = (width - padL - padR) / sum
        var x = padL
        for (k in row) {
            k.rect.set(x, y, x + k.weight * unit, y + h)
            x += k.weight * unit
        }
    }

    private fun layoutKeys() {
        if (width == 0 || height == 0) return
        val padL = dp(7f) + width * sideL / 100f
        val padR = dp(7f) + width * sideR / 100f
        layoutRow(strip, padL, padR, stripTop(), stripH())
        val rowH = rowHeight()
        rows.forEachIndexed { r, row -> layoutRow(row, padL, padR, rowsTop() + r * rowH, rowH) }

        // Glass container: rounded top corners, flush with the screen bottom.
        val rad = dp(26f)
        contPath.reset()
        rectA.set(0f, topInset(), width.toFloat(), height.toFloat())
        contPath.addRoundRect(rectA, floatArrayOf(rad, rad, rad, rad, 0f, 0f, 0f, 0f), Path.Direction.CW)
        shContSheen = grad(height * 0.5f, pal.sheen, withAlpha(pal.sheen, 0))
        shContBorder = grad(height.toFloat(), pal.borderTop, withAlpha(pal.borderBottom, 0x18))
    }

    private fun resetAnim() {
        pressedKeys.clear()
        stopRepeat()
        cat.reset()
        fx?.reset()
        for (k in tools + sugg) { k.p = 0f; k.down = false; k.rip = 1f }
        for (r in listOf(letterRows, symbolRows, symbolRows2, numRows)) for (row in r) for (k in row) {
            k.p = 0f; k.down = false; k.rip = 1f
        }
    }

    // ---------- animation stepping ----------
    private fun stepKey(k: Key, dt: Float): Boolean {
        var act = false
        if (k.down) {
            if (k.p < 1f) { k.p = min(1f, k.p + dt / 70f); act = true }
        } else if (k.p > 0f) {
            k.p = max(0f, k.p - dt / 150f); act = true
        }
        if (k.rip < 1f) { k.rip = min(1f, k.rip + dt / 280f); act = true }
        return act
    }

    private fun stepAnimations(): Boolean {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastT == 0L) 16f else min(now - lastT, 48L).toFloat()
        lastT = now
        var active = false
        for (k in strip) if (stepKey(k, dt)) active = true
        for (row in rows) for (k in row) if (stepKey(k, dt)) active = true
        if (!active) lastT = 0L
        return active
    }

    // ---------- drawing ----------
    private fun keyText(k: Key): String =
        if (k.type == T.CHAR && shiftState > 0 && !symbols) k.label.uppercase() else k.label

    private fun drawCentered(c: Canvas, paint: Paint, s: String, cx: Float, cy: Float) {
        val fm = paint.fontMetrics
        c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2, paint)
    }

    private val iconEmoji by lazy { loadIcon(R.drawable.ic_emoji) }
    private val iconClip by lazy { loadIcon(R.drawable.ic_clipboard) }
    private val iconMic by lazy { loadIcon(R.drawable.ic_mic) }

    private fun loadIcon(id: Int): Drawable? = ContextCompat.getDrawable(context, id)?.mutate()

    /** Draws a vector icon centred on (cx, cy), [size] px square, tinted with the theme's text colour. */
    private fun drawIcon(c: Canvas, d: Drawable?, cx: Float, cy: Float, size: Float, tint: Int? = null) {
        d ?: return
        d.setTint(tint ?: pal.text)
        val half = (size / 2).toInt()
        d.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
        d.draw(c)
    }

    private fun highlightColor() = if (pal.light) pal.accent else Color.WHITE

    private fun drawContainer(c: Canvas) {
        val img = image
        val adj = adjust
        if (videoMode && adj != null) {
            // Only darken: brightness and readability scrim combined, over the video.
            val keep = CropMath.brightnessFactor(adj.brightness) * (1f - scrim / 255f)
            fillP.shader = null
            fillP.color = ((255 * (1f - keep)).toInt()) shl 24
            c.drawPath(contPath, fillP)
        } else if (img != null && adj != null) {
            c.save()
            c.clipPath(contPath)
            val bmp = img.bitmap
            CropMath.sourceRect(
                bmp.width.toFloat(), bmp.height.toFloat(), width.toFloat(), height.toFloat(),
                adj.cx, adj.cy, adj.zoom, srcF
            )
            srcR.set(srcF[0].toInt(), srcF[1].toInt(), srcF[2].toInt(), srcF[3].toInt())
            dstR.set(0, 0, width, height)
            c.drawBitmap(bmp, srcR, dstR, imgP)
            // readability scrim only on the photo layer; keycaps and labels are drawn afterwards
            c.drawColor(scrim shl 24)
            c.restore()
        } else {
            fillP.shader = null
            fillP.color = withAlpha(pal.bg, if (blurActive) pal.alphaBlur else pal.alphaNoBlur)
            c.drawPath(contPath, fillP)
        }
        // soft ambient light across the top half
        fillP.color = Color.WHITE
        fillP.shader = shContSheen
        c.drawPath(contPath, fillP)
        fillP.shader = null
        // thin reflective rim
        strokeP.color = Color.WHITE
        strokeP.shader = shContBorder
        c.drawPath(contPath, strokeP)
        strokeP.shader = null
    }

    /** One glass keycap: shadow, gradient body, top sheen, press glow, ripple, reflective rim. */
    private fun drawCap(
        c: Canvas, r: RectF, rad: Float, fillSh: Shader?, borderSh: Shader?,
        p: Float, rip: Float, rx: Float, ry: Float
    ) {
        val so = dp(2.4f) * (1f - 0.75f * p)
        rectA.set(r.left, r.top + so, r.right, r.bottom + so)
        shadowP.color = pal.shadow
        c.drawRoundRect(rectA, rad, rad, shadowP)
        rectA.inset(-dp(1.2f), -dp(1.2f))
        shadowP.color = withAlpha(pal.shadow, (pal.shadow ushr 24) / 3)
        c.drawRoundRect(rectA, rad + dp(1f), rad + dp(1f), shadowP)

        c.save()
        c.translate(r.left, r.top)
        val w = r.width()
        val h = r.height()

        fillP.color = Color.WHITE
        fillP.shader = fillSh
        c.drawRoundRect(0f, 0f, w, h, rad, rad, fillP)
        fillP.shader = null

        fillP.color = pal.sheen
        rectB.set(dp(1.5f), dp(1.2f), w - dp(1.5f), h * 0.48f)
        c.drawRoundRect(rectB, rad * 0.85f, rad * 0.85f, fillP)

        if (p > 0f) {
            fillP.color = withAlpha(highlightColor(), (0x38 * p).toInt())
            c.drawRoundRect(0f, 0f, w, h, rad, rad, fillP)
        }
        if (rip < 1f) {
            clipP.reset()
            clipP.addRoundRect(0f, 0f, w, h, rad, rad, Path.Direction.CW)
            c.save()
            c.clipPath(clipP)
            fillP.color = withAlpha(highlightColor(), ((1f - rip) * 0x55).toInt())
            c.drawCircle(rx - r.left, ry - r.top, w * (0.25f + 0.75f * rip), fillP)
            c.restore()
        }

        strokeP.color = Color.WHITE
        strokeP.shader = borderSh
        c.drawRoundRect(0.5f, 0.5f, w - 0.5f, h - 0.5f, rad, rad, strokeP)
        strokeP.shader = null
        c.restore()
    }

    private fun drawKey(c: Canvas, k: Key) {
        val r = rectK
        r.set(k.rect)
        r.inset(capGapX(), capGapY())
        val special = k.type != T.CHAR && k.type != T.SPACE && k.type != T.EMOJI && k.type != T.CLIP
        val accent = (k.type == T.ENTER && hasAction) || (k.type == T.SHIFT && shiftState > 0)
        val frosted = k.type == T.SPACE && theme.frostedSpace
        val fillSh = if (accent) shAcc else if (special) shSp else if (frosted) shFrost else shKey
        val round = theme.keyShape == ThemeStore.SHAPE_ROUND
        val f = when (theme.keyShape) {
            ThemeStore.SHAPE_SQUARE -> 0.14f
            ThemeStore.SHAPE_SOFT -> 0.27f
            else -> 0.42f
        }
        val rad = if (k.type == T.SPACE && round) r.height() * 0.5f else min(r.width(), r.height()) * f
        val s = 1f - 0.055f * k.p

        val look = fx
        // comma and full stop on the bottom row take the darker "function key" look in the drawn themes
        val dark = special || k.label == "," || k.label == "."
        val face = textP.typeface

        c.save()
        c.scale(s, s, r.centerX(), r.centerY())
        if (look != null) look.cap(c, r, k, dark, k.p)
        else drawCap(c, r, rad, fillSh, shBorder, k.p, k.rip, k.rx, k.ry)
        if (frosted) {
            c.drawRoundRect(r, rad, rad, noiseP)
            strokeP.shader = null
            strokeP.color = withAlpha(Color.WHITE, if (pal.light) 0x90 else 0x30)
            rectB.set(r)
            rectB.inset(dp(1.6f), dp(1.6f))
            c.drawRoundRect(rectB, max(0f, rad - dp(1.6f)), max(0f, rad - dp(1.6f)), strokeP)
        }

        textP.color = if (accent) pal.onAccent else pal.text
        textP.textSize = when (k.type) {
            T.CHAR -> if (rows === numRows) dp(28f) else dp(22f)
            T.SPACE -> dp(13f)
            T.EMOJI -> dp(24f)
            T.CLIP, T.TAB, T.ACTION -> dp(14f)
            else -> dp(18f)
        }
        textP.letterSpacing = if (k.type == T.SPACE) 0.04f else 0f
        if (look != null) {
            textP.color = look.labelColor(k, dark)
            textP.typeface = look.typeface
            if (look.capitals && k.type == T.CHAR && shiftState == 0 && !symbols) textP.textSize = dp(19f)
        }
        val label = when (k.type) {
            T.SHIFT -> if (shiftState == 2) "⇪" else "⇧"
            T.ENTER -> enterLabel
            else -> if (look?.capitals == true && k.type == T.CHAR) keyText(k).uppercase() else keyText(k)
        }
        val shown = if (k.type == T.CLIP) TextUtils.ellipsize(
            label.replace('\n', ' '), textP, r.width() - dp(20f), TextUtils.TruncateAt.END
        ).toString() else label
        if (k.type == T.PAGE) {
            textP.textSize = dp(14f)
            textP.letterSpacing = 0.35f
            drawCentered(c, textP, "12", r.centerX(), r.centerY() - dp(8f))
            drawCentered(c, textP, "34", r.centerX(), r.centerY() + dp(8f))
        } else if (k.type == T.GLOBE) {
            drawAvatar(c, r, rad, k.p)
        } else {
            drawCentered(c, textP, shown, r.centerX(), r.centerY())
        }
        if (look != null) textP.color = look.hintColor(k, dark)
        if (k.hint == "☺") {
            drawIcon(c, iconEmoji, r.centerX(), r.top + r.height() * 0.27f, dp(14f), textP.color.takeIf { look != null })
        } else if (k.hint.isNotEmpty()) {
            textP.textSize = dp(11f)
            drawCentered(c, textP, k.hint, r.right - dp(8f), r.top + dp(9f))
        }
        textP.typeface = face
        c.restore()
    }

    private val avatar by lazy { android.graphics.BitmapFactory.decodeResource(resources, R.drawable.key_avatar) }
    private val avatarP = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val avatarM = android.graphics.Matrix()
    private val avatarShader by lazy { BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }

    /** The picture fills the whole keyboard-switch keycap, so it has exactly the shape of the other keys. */
    private fun drawAvatar(c: Canvas, r: RectF, rad: Float, p: Float) {
        // centre-crop: cover the cap without stretching the picture
        val scale = max(r.width() / avatar.width, r.height() / avatar.height)
        avatarM.setScale(scale, scale)
        avatarM.postTranslate(r.centerX() - avatar.width * scale / 2, r.centerY() - avatar.height * scale / 2)
        avatarShader.setLocalMatrix(avatarM)
        avatarP.shader = avatarShader
        c.drawRoundRect(r, rad, rad, avatarP)
        if (p > 0f) {
            fillP.shader = null
            fillP.color = withAlpha(highlightColor(), (0x38 * p).toInt())
            c.drawRoundRect(r, rad, rad, fillP)
        }
        // same reflective rim as every other key (its gradient starts at the top of the cap)
        c.save()
        c.translate(r.left, r.top)
        strokeP.color = Color.WHITE
        strokeP.shader = shBorder
        c.drawRoundRect(0.5f, 0.5f, r.width() - 0.5f, r.height() - 0.5f, rad, rad, strokeP)
        strokeP.shader = null
        c.restore()
    }

    private fun drawStrip(c: Canvas) {
        val capH = stripH() - dp(4f)
        for (k in strip) {
            val x = k.rect.centerX()
            val y = k.rect.centerY()
            textP.color = pal.text
            textP.textSize = dp(15f)
            textP.letterSpacing = 0f
            if (k.type == T.SUGG) {
                val t = TextUtils.ellipsize(k.label, textP, k.rect.width() - dp(10f), TextUtils.TruncateAt.END)
                drawCentered(c, textP, t.toString(), x, y)
            } else {
                rectK.set(x - capH / 2, y - capH / 2, x + capH / 2, y + capH / 2)
                val look = fx
                if (look != null) look.stripCap(c, rectK, k, k.p)
                else drawCap(c, rectK, capH / 2, shStripSp, shStripBorder, k.p, k.rip, k.rx, k.ry)
                textP.color = pal.text
                when (k.type) {
                    T.CLIPS -> drawIcon(c, iconClip, x, y, dp(22f))
                    T.MIC -> drawIcon(c, iconMic, x, y, dp(22f))
                    else -> drawCentered(c, textP, k.label, x, y)
                }
            }
        }
    }

    private fun drawPopup(c: Canvas) {
        if (!popupOn) return
        for (k in pressedKeys.values) {
            if (k.type != T.CHAR) continue
            val w = k.rect.width() * 1.4f
            val h = k.rect.height() * 1.1f
            val cx = k.rect.centerX().coerceIn(w / 2, width - w / 2)
            val top = max(dp(2f), k.rect.top - h * 0.92f)
            rectA.set(cx - w / 2, top, cx + w / 2, top + h)
            fillP.shader = null
            val look = fx
            if (look != null) look.popup(c, rectA)
            else {
                fillP.color = pal.popup
                c.drawRoundRect(rectA, dp(16f), dp(16f), fillP)
                strokeP.shader = null
                strokeP.color = withAlpha(pal.borderTop, 0x70)
                c.drawRoundRect(rectA, dp(16f), dp(16f), strokeP)
            }
            textP.color = look?.popupTextColor(pal.text) ?: pal.text
            textP.textSize = dp(32f)
            textP.letterSpacing = 0f
            drawCentered(c, textP, keyText(k), rectA.centerX(), rectA.centerY())
        }
    }

    override fun onDraw(c: Canvas) {
        val active = !preview && stepAnimations()
        drawContainer(c)
        val look = fx
        if (look != null) {
            c.save()
            c.clipPath(contPath)
            look.background(c, width, height, rowsTop())
            c.restore()
            look.under(c)
        }
        val showCat = catOn()
        val catMoving = showCat && !preview && cat.step(width)
        if (showCat) cat.drawBody(c, width, height, rowsTop(), rowHeight(), preview)
        if (stripVisible) drawStrip(c)
        for (row in rows) for (k in row) {
            if (k.type != T.SPACER) drawKey(c, k)
        }
        if (showCat) cat.drawPaws(c, width, rowsTop(), rowHeight()) { k, x, y ->
            if (k.type == T.CHAR) {
                textP.color = pal.text
                textP.textSize = dp(20f)
                textP.letterSpacing = 0f
                drawCentered(c, textP, keyText(k), x, y)
            }
        }
        val fxMoving = look != null && look.over(c)
        drawPopup(c)
        if (active || catMoving || fxMoving) postInvalidateOnAnimation()
        else if (showCat && !preview) postInvalidateDelayed(60)   // tail and blink while idle
    }

    // ---------- touch ----------
    private fun keyAt(x: Float, y: Float): Key? {
        if (width == 0) return null
        val rt = rowsTop()
        val row: List<Key> = if (y < rt - dp(3f)) strip
        else rows[((y - rt) / rowHeight()).toInt().coerceIn(0, rows.size - 1)]
        val xx = x.coerceIn(0f, width - 1f)
        var best: Key? = null
        var bestD = Float.MAX_VALUE
        for (k in row) {
            if (k.type == T.SPACER) continue
            val d = if (xx >= k.rect.left && xx <= k.rect.right) 0f
            else min(abs(xx - k.rect.left), abs(xx - k.rect.right))
            if (d < bestD) { bestD = d; best = k }
        }
        return best
    }

    /** Where the last letter tap landed, relative to the key centre, in key widths (used by autocorrect). */
    var lastTapDx = 0f
    var lastTapDy = 0f

    private fun press(k: Key, x: Float, y: Float) {
        if (k.type == T.CHAR && k.rect.width() > 0f) {
            lastTapDx = (x - k.rect.centerX()) / k.rect.width()
            lastTapDy = (y - k.rect.centerY()) / k.rect.height().coerceAtLeast(1f)
        }
        held?.let {
            if (!longDone && it.type != T.CLIP) {
                removeCallbacks(longPress)
                held = null
                listener?.onKey(it, keyText(it))
            }
        }
        k.down = true
        k.p = max(k.p, 0.55f)   // instant visible feedback on the very first frame
        k.rip = 0f
        k.rx = x
        k.ry = y
        if (catOn() && y >= rowsTop() - dp(3f)) cat.press(k, width)
        fx?.press(k, x, y)
        if (haptic) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (sound) {
            audio.playSoundEffect(
                when (k.type) {
                    T.DEL -> AudioManager.FX_KEYPRESS_DELETE
                    T.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                    else -> AudioManager.FX_KEYPRESS_STANDARD
                }
            )
        }
        if (k.type == T.CLIP || k.hint.isNotEmpty()) {
            held = k
            longDone = false
            postDelayed(longPress, if (k.type == T.CLIP) 450L else longMs)
        } else if (k.type != T.SPACE) listener?.onKey(k, keyText(k))
        if (k.type == T.DEL) {
            repeatKey = k
            postDelayed(repeater, 380)
        }
    }

    private fun stopRepeat() {
        removeCallbacks(repeater)
        repeatKey = null
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (preview) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i)
                val y = e.getY(i)
                val k = keyAt(x, y)
                if (k != null && !(k.type == T.SUGG && k.label.isEmpty())) {
                    pressedKeys[e.getPointerId(i)] = k
                    press(k, x, y)
                    if (k.type == T.SPACE) {
                        spacePtr = e.getPointerId(i)
                        spaceKey = k
                        spaceX0 = x
                        spaceAcc = x
                        spaceMoved = false
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount == 1) fx?.move(e.x, e.y)
                val idx = if (spacePtr >= 0) e.findPointerIndex(spacePtr) else -1
                if (idx >= 0) {
                    val x = e.getX(idx)
                    if (!spaceMoved && abs(x - spaceX0) > dp(10f)) {
                        spaceMoved = true
                        spaceAcc = x
                    }
                    if (spaceMoved) {
                        val step = dp(12f)
                        val steps = ((x - spaceAcc) / step).toInt()
                        if (steps != 0) {
                            spaceAcc += steps * step
                            if (haptic) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            listener?.onCursorMove(steps)
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val k = pressedKeys.remove(e.getPointerId(e.actionIndex))
                if (k != null) {
                    k.down = false
                    if (k.type == T.DEL) stopRepeat()
                    if (k.type == T.SPACE && e.getPointerId(e.actionIndex) == spacePtr) {
                        val moved = spaceMoved
                        resetSpace()
                        if (!moved) listener?.onKey(k, keyText(k))
                    }
                    if (k === held) {
                        removeCallbacks(longPress)
                        held = null
                        if (!longDone) listener?.onKey(k, keyText(k))
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                for (k in pressedKeys.values) k.down = false
                pressedKeys.clear()
                resetSpace()
                stopRepeat()
                removeCallbacks(longPress)
                held = null
            }
        }
        invalidate()
        return true
    }

    override fun onDetachedFromWindow() {
        stopRepeat()
        super.onDetachedFromWindow()
    }

    companion object {
        /**
         * Exact keyboard height in px for a key-row height; the crop editor uses it so the crop
         * frame has the same aspect ratio as the real keyboard.
         */
        fun heightFor(ctx: Context, keyHeightDp: Int): Float {
            val d = ctx.resources.displayMetrics.density
            val k = effectiveKeyDp(ctx, keyHeightDp)
            // top inset 3 + strip offset 10 + strip 40 + gap 6 + 4 rows + bottom pad 8
            return (3f + 10f + 40f + 6f + 4f * k + 8f) * d
        }

        fun isLandscape(ctx: Context) =
            ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

        /** Tallest key row allowed in landscape: the whole keyboard stays within 80% of the usable screen height. */
        fun maxLandKeyDp(ctx: Context): Int {
            val screenDp = ctx.resources.configuration.screenHeightDp
            if (screenDp <= 0) return 70
            // fixed parts of the keyboard add up to 67dp: 3 + 10 + 40 + 6 + 8
            return ((screenDp * 0.80f - 67f) / 4f).toInt().coerceIn(30, 70)
        }

        /** Landscape height before the user saves one: about 40% of the screen, as in 2.2. */
        fun autoLandKeyDp(ctx: Context): Int {
            val portrait = PreferenceManager.getDefaultSharedPreferences(ctx).getInt("key_height", 52)
            val screenDp = ctx.resources.configuration.screenHeightDp
            if (screenDp <= 0) return portrait
            val cap = ((screenDp * 0.40f - 67f) / 4f).toInt().coerceAtLeast(30)
            return portrait.coerceAtMost(cap)
        }

        /** Saved key-row height for the current orientation. */
        fun storedKeyDp(ctx: Context): Int {
            val p = PreferenceManager.getDefaultSharedPreferences(ctx)
            return if (isLandscape(ctx)) p.getInt("land_key_height", autoLandKeyDp(ctx))
            else p.getInt("key_height", 52)
        }

        /** Saved side margin (% of width) for the current orientation. */
        fun storedSide(ctx: Context, left: Boolean): Int {
            val p = PreferenceManager.getDefaultSharedPreferences(ctx)
            val portrait = p.getInt(if (left) "kb_left" else "kb_right", 0)
            return if (isLandscape(ctx)) p.getInt(if (left) "land_left" else "land_right", portrait)
            else portrait
        }

        /** Key-row height actually drawn; landscape is limited so the text field stays visible. */
        fun effectiveKeyDp(ctx: Context, keyHeightDp: Int): Int =
            if (isLandscape(ctx)) keyHeightDp.coerceAtMost(maxLandKeyDp(ctx)) else keyHeightDp
    }
}
