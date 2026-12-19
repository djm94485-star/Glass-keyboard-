package com.glasskeys.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.GridView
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

/** The GIF panel: trending GIFs, a search box with a mini keyboard, and "Powered by GIPHY". */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class GifView(
    c: Context, private val color: Int, private val apiKey: String,
    private val send: (Gif) -> Unit, private val back: () -> Unit, private val openSettings: () -> Unit
) : LinearLayout(c) {
    private val d = resources.displayMetrics.density
    private var items = listOf<Gif>()
    private var query = ""
    private var seq = 0

    private val status = label("", 12f)
    private val grid = GridView(c)
    private val letters = LinearLayout(c).apply { orientation = VERTICAL }
    private val queryView = label("", 15f)

    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(i: Int) = items[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val v = old as? ImageView ?: ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = AbsListView.LayoutParams(-1, (96 * d).toInt())
            }
            val url = items[i].thumb
            v.tag = url
            v.setImageBitmap(null)
            v.setBackgroundColor(0x33888888)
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

    private fun LinearLayout.add(s: String, w: Int, tap: () -> Unit) =
        label(s, 18f, tap).also { addView(it, LayoutParams((w * d).toInt(), (40 * d).toInt())) }

    init {
        orientation = VERTICAL
        isClickable = true
        setPadding((6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt(), (6 * d).toInt())
        val top = LinearLayout(c)
        top.add("←", 48) { back() }
        top.add("🔍", 44) { searchMode(letters.visibility != VISIBLE) }
        top.addView(status, LayoutParams(0, (40 * d).toInt(), 1f))
        addView(top)
        addView(queryView)
        queryView.visibility = GONE

        grid.numColumns = 3
        grid.horizontalSpacing = (4 * d).toInt()
        grid.verticalSpacing = (4 * d).toInt()
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, i, _ -> send(items[i]) }
        addView(grid, LayoutParams(-1, 0, 1f))

        listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").forEach { keys ->
            val row = LinearLayout(c)
            keys.forEach { ch ->
                row.addView(label(ch.toString(), 18f) { query += ch; showQuery() }, LayoutParams(0, (38 * d).toInt(), 1f))
            }
            letters.addView(row)
        }
        val bar = LinearLayout(c)
        val del = bar.add("⌫", 64) {}
        val repeat = object : Runnable {
            override fun run() {
                if (query.isNotEmpty()) { query = query.dropLast(1); showQuery() }
                del.postDelayed(this, 120)
            }
        }
        del.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) repeat.run()
            else if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) del.removeCallbacks(repeat)
            true
        }
        bar.addView(label("space", 15f) { query += " "; showQuery() }, LayoutParams(0, (40 * d).toInt(), 1f))
        bar.add("Search", 80) { searchMode(false); load() }
        letters.addView(bar)
        letters.visibility = GONE
        addView(letters)

        if (apiKey.isBlank()) {
            status.text = "Add your GIPHY API key in GlassKeys settings"
            status.setOnClickListener { openSettings() }
        } else {
            load()
        }
    }

    private fun searchMode(on: Boolean) {
        letters.visibility = if (on) VISIBLE else GONE
        queryView.visibility = letters.visibility
        if (on) showQuery()
    }

    private fun showQuery() {
        queryView.text = "Search: $query"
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
