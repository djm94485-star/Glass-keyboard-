package com.glasskeys.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/** One GIF from GIPHY: a small still [thumb] for the grid and the real file [full] to send. */
class Gif(val id: String, val thumb: String, val full: String, val page: String)

/** Minimal GIPHY client (search + trending), thumbnail cache and GIF download. Network only runs while the GIF panel is used. */
object Giphy {
    private val io = Executors.newFixedThreadPool(4)
    private val main = Handler(Looper.getMainLooper())
    private val thumbs = LruCache<String, Bitmap>(60)

    fun fetch(key: String, query: String, done: (List<Gif>?) -> Unit) {
        io.execute {
            val list = try {
                val k = URLEncoder.encode(key, "UTF-8")
                val url = if (query.isBlank())
                    "https://api.giphy.com/v1/gifs/trending?api_key=$k&limit=30&rating=pg-13"
                else
                    "https://api.giphy.com/v1/gifs/search?api_key=$k&q=" + URLEncoder.encode(query, "UTF-8") +
                        "&limit=30&rating=pg-13&lang=en"
                parse(get(url))
            } catch (_: Exception) {
                null
            }
            main.post { done(list) }
        }
    }

    private fun get(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP " + c.responseCode)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun parse(s: String): List<Gif> {
        val arr = JSONObject(s).getJSONArray("data")
        val out = ArrayList<Gif>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val im = o.optJSONObject("images") ?: continue
            val thumb = imageUrl(im, "fixed_width_small_still").ifEmpty { imageUrl(im, "fixed_width_still") }
            val full = imageUrl(im, "fixed_height").ifEmpty { imageUrl(im, "original") }
            if (thumb.isEmpty() || full.isEmpty()) continue
            out.add(Gif(o.optString("id"), thumb, full, o.optString("url")))
        }
        return out
    }

    private fun imageUrl(images: JSONObject, name: String): String =
        images.optJSONObject(name)?.optString("url").orEmpty()

    fun thumb(url: String, done: (Bitmap?) -> Unit) {
        val hit = thumbs.get(url)
        if (hit != null) { done(hit); return }
        io.execute {
            val bmp = try {
                URL(url).openStream().use { BitmapFactory.decodeStream(it) }
            } catch (_: Exception) {
                null
            }
            if (bmp != null) thumbs.put(url, bmp)
            main.post { done(bmp) }
        }
    }

    /** Saves the GIF in the app cache so it can be shared with the app being typed in. */
    fun download(ctx: Context, g: Gif, done: (File?) -> Unit) {
        io.execute {
            val file = try {
                val dir = File(ctx.cacheDir, "gifs").apply { mkdirs() }
                dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(30)?.forEach { it.delete() }
                val f = File(dir, g.id.filter { it.isLetterOrDigit() }.ifEmpty { "gif" } + ".gif")
                if (!f.exists() || f.length() == 0L) {
                    val c = URL(g.full).openConnection() as HttpURLConnection
                    c.connectTimeout = 8000
                    c.readTimeout = 15000
                    try {
                        if (c.responseCode != 200) throw java.io.IOException("HTTP " + c.responseCode)
                        c.inputStream.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                    } finally {
                        c.disconnect()
                    }
                }
                f
            } catch (_: Exception) {
                null
            }
            main.post { done(file) }
        }
    }
}

/**
 * The GIF panel: a search pill, quick category chips, a roomy GIF grid and "Powered by GIPHY".
 * Tapping the pill opens a mini keyboard; results update while you type.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class GifView(
    c: Context, private val color: Int, private val apiKey: String,
    private val send: (Gif) -> Unit, private val back: () -> Unit, private val openSettings: () -> Unit
) : LinearLayout(c) {
    private val d = resources.displayMetrics.density
    private var items = listOf<Gif>()
    private var query = ""
    private var seq = 0
    private var searching = false
    private var rowH = (96 * d).toInt()
    private val gap = (6 * d).toInt()

    private val chipList = listOf(
        "Trending" to "", "😂 Funny" to "funny", "😍 Love" to "love", "😭 Sad" to "sad", "🎉 Party" to "celebrate",
        "👍 Yes" to "yes", "👎 No" to "no", "😡 Angry" to "angry", "🙏 Thanks" to "thank you", "👋 Hello" to "hello",
        "😎 Cool" to "cool", "🤣 LOL" to "lol", "😴 Tired" to "sleepy", "🤔 Hmm" to "thinking"
    )
    private val chipViews = ArrayList<TextView>()

    private val pillText = TextView(c)
    private val clear = TextView(c)
    private val chipsScroll = HorizontalScrollView(c)
    private val status = TextView(c)
    private val grid = GridView(c)
    private val letters = LinearLayout(c).apply { orientation = VERTICAL }
    private val searchRun = Runnable { load() }

    private fun round(fill: Int, radius: Float) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radius * d
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(i: Int) = items[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val v = old as? ImageView ?: ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, 12 * d)
                    }
                }
                clipToOutline = true
            }
            v.layoutParams = AbsListView.LayoutParams(-1, rowH)
            val url = items[i].thumb
            v.tag = url
            v.setImageBitmap(null)
            v.setBackgroundColor(0x33000000)
            Giphy.thumb(url) { bmp -> if (v.tag == url && bmp != null) v.setImageBitmap(bmp) }
            return v
        }
    }

    private fun label(s: String, size: Float, tap: (() -> Unit)? = null) = TextView(context).apply {
        text = s
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(color)
        if (tap != null) setOnClickListener { tap() }
    }

    init {
        orientation = VERTICAL
        isClickable = true
        setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())

        // ---- header: back + search pill
        val header = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("←", 22f) { if (searching) searchMode(false) else back() },
            LayoutParams((46 * d).toInt(), (42 * d).toInt()))
        val pill = LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = round(0x33FFFFFF, 21f)
            setPadding((14 * d).toInt(), 0, (4 * d).toInt(), 0)
            setOnClickListener { searchMode(true) }
        }
        pill.addView(label("🔍", 15f), LayoutParams(-2, -2))
        pillText.textSize = 15f
        pillText.setTextColor(color)
        pillText.setSingleLine()
        pillText.setPadding((8 * d).toInt(), 0, 0, 0)
        pill.addView(pillText, LayoutParams(0, -2, 1f))
        clear.text = "✕"
        clear.textSize = 15f
        clear.gravity = Gravity.CENTER
        clear.setTextColor(color)
        clear.setOnClickListener { query = ""; changed() }
        pill.addView(clear, LayoutParams((40 * d).toInt(), (40 * d).toInt()))
        header.addView(pill, LayoutParams(0, (42 * d).toInt(), 1f))
        addView(header)

        // ---- category chips
        val chipRow = LinearLayout(c)
        chipList.forEachIndexed { idx, (name, term) ->
            val chip = label(name, 13f) { query = term; selectChip(idx); updatePill(); load() }
            chip.setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
            chipViews.add(chip)
            val lp = LayoutParams(-2, (32 * d).toInt())
            lp.rightMargin = (6 * d).toInt()
            chipRow.addView(chip, lp)
        }
        chipsScroll.isHorizontalScrollBarEnabled = false
        chipsScroll.addView(chipRow)
        addView(chipsScroll, LayoutParams(-1, (38 * d).toInt()))

        // ---- grid
        grid.numColumns = 3
        grid.horizontalSpacing = gap
        grid.verticalSpacing = gap
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, i, _ -> send(items[i]) }
        grid.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ -> fitRows(bottom - top) }
        addView(grid, LayoutParams(-1, 0, 1f))

        status.textSize = 11f
        status.gravity = Gravity.CENTER
        status.setTextColor(color)
        status.alpha = 0.75f
        addView(status, LayoutParams(-1, (20 * d).toInt()))

        // ---- mini keyboard (only while searching)
        listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").forEach { keys ->
            val row = LinearLayout(c)
            keys.forEach { ch ->
                row.addView(label(ch.toString(), 18f) { query += ch; changed() }, LayoutParams(0, (36 * d).toInt(), 1f))
            }
            letters.addView(row)
        }
        val bar = LinearLayout(c)
        val del = label("⌫", 18f)
        bar.addView(del, LayoutParams((64 * d).toInt(), (40 * d).toInt()))
        val repeat = object : Runnable {
            override fun run() {
                if (query.isNotEmpty()) { query = query.dropLast(1); changed() }
                del.postDelayed(this, 110)
            }
        }
        del.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) repeat.run()
            else if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) del.removeCallbacks(repeat)
            true
        }
        bar.addView(label("space", 15f) { query += " "; changed() }, LayoutParams(0, (40 * d).toInt(), 1f))
        val done = label("Done", 15f) { searchMode(false) }
        done.background = round(0x44FFFFFF, 18f)
        bar.addView(done, LayoutParams((84 * d).toInt(), (36 * d).toInt()))
        letters.addView(bar)
        letters.visibility = GONE
        addView(letters)

        selectChip(0)
        updatePill()
        if (apiKey.isBlank()) {
            status.text = "Add your GIPHY API key in GlassKeys settings"
            status.setOnClickListener { openSettings() }
        } else {
            load()
        }
    }

    /** Shows two full rows of GIFs normally and one row while the mini keyboard is open. */
    private fun fitRows(h: Int) {
        if (h <= 0) return
        val rows = if (searching) 1 else 2
        val nh = ((h - gap * (rows - 1)) / rows).coerceIn((56 * d).toInt(), (130 * d).toInt())
        if (nh != rowH) { rowH = nh; adapter.notifyDataSetChanged() }
    }

    private fun searchMode(on: Boolean) {
        searching = on
        letters.visibility = if (on) VISIBLE else GONE
        chipsScroll.visibility = if (on) GONE else VISIBLE
        updatePill()
        fitRows(grid.height)
    }

    private fun selectChip(sel: Int) {
        chipViews.forEachIndexed { i, v -> v.background = round(if (i == sel) 0x66FFFFFF else 0x26FFFFFF, 16f) }
    }

    private fun updatePill() {
        if (query.isEmpty()) {
            pillText.text = "Search GIPHY"
            pillText.alpha = 0.6f
        } else {
            pillText.text = query
            pillText.alpha = 1f
        }
        clear.visibility = if (query.isEmpty()) GONE else VISIBLE
    }

    /** The query changed by typing: update the pill and search shortly after the last key. */
    private fun changed() {
        selectChip(chipList.indexOfFirst { it.second == query })
        updatePill()
        removeCallbacks(searchRun)
        postDelayed(searchRun, 450)
    }

    private fun load() {
        if (apiKey.isBlank()) return
        val mine = ++seq
        status.text = "Loading…"
        Giphy.fetch(apiKey, query.trim()) { list ->
            if (mine != seq) return@fetch
            items = list ?: emptyList()
            adapter.notifyDataSetChanged()
            grid.setSelection(0)
            status.text = when {
                list == null -> "Can't reach GIPHY. Check internet and API key"
                list.isEmpty() -> "No GIFs found"
                else -> "Powered by GIPHY"
            }
        }
    }
}
