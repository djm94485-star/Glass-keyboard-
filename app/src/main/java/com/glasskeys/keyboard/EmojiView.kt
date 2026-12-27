package com.glasskeys.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EmojiView(
    c: Context, private val store: Panels, private val color: Int,
    private val type: (String) -> Unit, private val delete: () -> Unit, private val back: () -> Unit
) : LinearLayout(c) {
    private val d = resources.displayMetrics.density
    private var items = listOf<Any>()   // Header or emoji String
    private var query = ""
    private var searching = false

    private class Header(val title: String, val icon: Int)
    private class Section(val title: String, val icon: Int, val list: List<String>)

    private val data = load(c)

    private val sections: List<Section> = buildList {
        add(Section("Recently used", R.drawable.ic_cat_recent, store.recentList()))
        add(Section("Frequently used", R.drawable.ic_cat_frequent, store.frequent()))
        data.forEachIndexed { i, list -> add(Section(TITLES[i], ICONS[i], list.map { it.first })) }
    }

    /** The whole scrolling list: each non-empty section is a header followed by its emoji. */
    private val browse = mutableListOf<Any>()
    private val starts = IntArray(sections.size)

    init {
        sections.forEachIndexed { i, sec ->
            starts[i] = browse.size
            if (sec.list.isNotEmpty()) {
                browse.add(Header(sec.title, sec.icon))
                browse.addAll(sec.list)
            }
        }
    }

    private val aliases = mapOf("😂" to "laugh lol", "🤣" to "laugh rofl", "😭" to "cry sad", "😡" to "angry", "❤️" to "love", "🙏" to "pray thanks", "🔥" to "fire lit", "👍" to "like ok")

    private val names by lazy {
        data.flatten().associate { (e, n) -> e to n + " " + (aliases[e] ?: "") }
    }

    private class Holder(v: View) : RecyclerView.ViewHolder(v)

    private val adapter = object : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = items.size
        override fun getItemViewType(i: Int) = if (items[i] is Header) 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, kind: Int): Holder {
            val t = label("", if (kind == 1) 13f else 26f)
            val h = if (kind == 1) 30 else 44
            t.layoutParams = RecyclerView.LayoutParams(-1, (h * d).toInt())
            if (kind == 1) {
                t.gravity = Gravity.CENTER_VERTICAL or Gravity.START
                t.setPadding((12 * d).toInt(), 0, 0, 0)
                t.compoundDrawablePadding = (6 * d).toInt()
                t.alpha = 0.75f
            } else {
                t.setOnClickListener { v -> type((v as TextView).text.toString()) }
            }
            return Holder(t)
        }

        override fun onBindViewHolder(holder: Holder, i: Int) {
            val t = holder.itemView as TextView
            val item = items[i]
            if (item is Header) {
                t.text = item.title
                t.setCompoundDrawables(icon(item.icon, 15), null, null, null)
            } else {
                t.text = item as String
            }
        }
    }

    private val top = LinearLayout(c)
    private val layout = GridLayoutManager(c, COLUMNS)
    private val grid = RecyclerView(c)
    private val tabScroll = HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false }
    private val tabViews = mutableListOf<ImageView>()
    private var selectedTab = -1
    private val letters = LinearLayout(c).apply { orientation = VERTICAL }
    private val queryView = label("", 15f)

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
        setPadding(0, (8 * d).toInt(), 0, (6 * d).toInt())
        top.add("←", 48) { back() }
        top.add("🔍", 44) { search(true) }
        val tabs = LinearLayout(c)
        sections.forEachIndexed { i, sec ->
            val tab = ImageView(c)
            tab.setImageDrawable(icon(sec.icon, 22))
            tab.scaleType = ImageView.ScaleType.CENTER
            tab.contentDescription = sec.title
            tab.setOnClickListener { jump(i) }
            tabViews.add(tab)
            tabs.addView(tab, LayoutParams((40 * d).toInt(), (40 * d).toInt()))
        }
        tabScroll.addView(tabs)
        top.addView(tabScroll, LayoutParams(0, -2, 1f))
        addView(top)
        addView(queryView)
        layout.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(i: Int) = if (items[i] is Header) COLUMNS else 1
        }
        grid.layoutManager = layout
        grid.adapter = adapter
        grid.itemAnimator = null
        grid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (searching) return
                val first = layout.findFirstVisibleItemPosition()
                if (first < 0) return
                var tab = 0
                sections.indices.forEach { if (sections[it].list.isNotEmpty() && starts[it] <= first) tab = it }
                // At the very bottom the last short section may never reach the top.
                if (!rv.canScrollVertically(1) && dy > 0) tab = sections.lastIndex
                select(tab)
            }
        })
        addView(grid, LayoutParams(-1, 0, 1f))
        listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").forEach { keys ->
            val row = LinearLayout(c)
            keys.forEach { ch ->
                row.addView(label(ch.toString(), 18f) { query += ch; filter() }, LayoutParams(0, (38 * d).toInt(), 1f))
            }
            letters.addView(row)
        }
        addView(letters)
        val bar = LinearLayout(c)
        bar.add("ABC", 72) { back() }
        bar.addView(View(c), LayoutParams(0, 1, 1f))
        val del = bar.add("⌫", 72) {}
        val repeat = object : Runnable {
            override fun run() {
                if (query.isNotEmpty() && letters.visibility == VISIBLE) { query = query.dropLast(1); filter() }
                else delete()
                del.postDelayed(this, 120)
            }
        }
        del.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) repeat.run()
            else if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) del.removeCallbacks(repeat)
            true
        }
        addView(bar)
        jump(sections.indexOfFirst { it.list.isNotEmpty() }.coerceAtLeast(0))
    }

    private fun icon(res: Int, sizeDp: Int): Drawable {
        val drawable = context.getDrawable(res)!!.mutate()
        drawable.setTint(color)
        drawable.setBounds(0, 0, (sizeDp * d).toInt(), (sizeDp * d).toInt())
        return drawable
    }

    private fun select(tab: Int) {
        if (tab == selectedTab) return
        selectedTab = tab
        tabViews.forEachIndexed { i, v ->
            v.background = if (i != tab) null else GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor((this@EmojiView.color and 0x00FFFFFF) or 0x33000000)
            }
        }
        val v = tabViews[tab]
        tabScroll.post { tabScroll.smoothScrollTo(v.left - (tabScroll.width - v.width) / 2, 0) }
    }

    private fun jump(tab: Int) {
        search(false)
        select(tab)
        layout.scrollToPositionWithOffset(starts[tab].coerceAtMost((items.size - 1).coerceAtLeast(0)), 0)
    }

    private fun search(on: Boolean) {
        searching = on
        query = ""
        letters.visibility = if (on) VISIBLE else GONE
        queryView.visibility = letters.visibility
        if (on) {
            tabViews.forEach { it.background = null }
            selectedTab = -1
            filter()
        } else {
            replace(browse)
        }
    }

    private fun filter() {
        queryView.text = "Search: $query"
        replace(if (query.isEmpty()) emptyList() else names.filterValues { query in it }.keys.toList())
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun replace(list: List<Any>) {
        if (items === list) return
        items = list
        adapter.notifyDataSetChanged()
    }

    private companion object {
        const val COLUMNS = 8
        val TITLES = listOf("Smileys & Emotions", "People", "Animals & Nature", "Food & Drink",
            "Travel & Places", "Activities and events", "Objects", "Symbols", "Flags")
        val ICONS = intArrayOf(R.drawable.ic_cat_smileys, R.drawable.ic_cat_people, R.drawable.ic_cat_animals,
            R.drawable.ic_cat_food, R.drawable.ic_cat_travel, R.drawable.ic_cat_activities,
            R.drawable.ic_cat_objects, R.drawable.ic_cat_symbols, R.drawable.ic_cat_flags)

        private var cache: List<List<Pair<String, String>>>? = null

        /** assets/emoji.txt: "=" starts a category, then "emoji<TAB>search words" per line. */
        fun load(c: Context): List<List<Pair<String, String>>> {
            cache?.let { return it }
            val paint = Paint()
            val out = mutableListOf<MutableList<Pair<String, String>>>()
            c.assets.open("emoji.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    if (line == "=") out.add(mutableListOf())
                    else {
                        val e = line.substringBefore('\t')
                        // Skip emoji this phone's font can't draw, instead of showing empty boxes.
                        if (paint.hasGlyph(e)) out.last().add(e to line.substringAfter('\t'))
                    }
                }
            }
            cache = out
            return out
        }
    }
}
