package com.glasskeys.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EmojiView(
    c: Context, private val store: Panels, private val color: Int,
    private val type: (String) -> Unit, private val delete: () -> Unit, private val back: () -> Unit
) : LinearLayout(c) {
    private val d = resources.displayMetrics.density
    private var items = listOf<String>()
    private var query = ""

    private val cats = listOf(
        "😀" to "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😙 🥲 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔 🤐 🤨 😐 😑 😶 🫥 😏 😒 🙄 😬 🤥 😌 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴 😵 😵‍💫 🤯 🤠 🥳 🥸 😎 🤓 🧐 😕 🫤 😟 🙁 😮 😯 😲 😳 🥺 🥹 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 👿 💀 ☠️ 💩 🤡 👻 👽 🤖 🫡 🫠 🫣 🫢 🫨 🗿",
        "❤️" to "❤️ 🩷 🧡 💛 💚 💙 🩵 💜 🤎 🖤 🩶 🤍 💔 ❤️‍🩹 ❤️‍🔥 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 💌",
        "👍" to "👍 👎 👌 🤌 🤏 ✌️ 🤞 🫰 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 🫵 👋 🤚 🖐️ ✋ 🖖 👊 ✊ 🤛 🤜 👏 🙌 🫶 👐 🤲 🤝 🙏 💪 🖕 👀 👁️ 👅 👄 🫦",
        "💥" to "💋 💯 💢 💥 💫 💦 💨 💤 🔥 ✨ ⭐ 🌟 🎉 🎊 ❓ ❗",
        "🐶" to "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🦆 🦅 🦉 🐺 🐴 🦄 🐝 🦋 🐌 🐞 🐢 🐍 🐙 🐟 🐬 🐳 🌵 🌲 🌴 🌸 🌹 🌻 🌙 ☀️ 🌈 ☔",
        "🍔" to "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🥑 🍆 🥔 🥕 🌽 🌶️ 🍞 🧀 🥚 🍳 🥞 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🍜 🍝 🍣 🍚 🍛 🍦 🍩 🍪 🎂 🍰 🍫 🍬 🍭 🍼 ☕ 🍵 🥤 🧃",
        "💡" to "⌚ 📱 💻 ⌨️ 📷 📹 📺 📻 🎙️ ⏰ 🔋 🔌 💡 🔦 💰 💳 💎 🔧 🔨 🔑 🔒 🎁 🎈 ✉️ 📦 📌 📎 ✂️ ✏️ 📚 💊 ☂️",
        "✈️" to "🚗 🚕 🚙 🚌 🏎️ 🚓 🚑 🚒 🚚 🚜 🏍️ 🛵 🚲 🚂 ✈️ 🚀 🛸 🚁 ⛵ 🚢 🏠 🏢 🏥 🏫 🕌 ⛰️ 🏖️ 🏝️ 🌍 🗺️",
        "⚽" to "⚽ 🏀 🏈 ⚾ 🎾 🏐 🎱 🏓 🏸 🏏 🥅 ⛳ 🥊 🥋 🏆 🥇 🥈 🥉 🎮 🕹️ 🎲 ♟️ 🎯 🎳 🎨 🎬 🎤 🎧 🎸 🎹 🥁",
        "✅" to "✅ ❌ ⭕ 🚫 ⚠️ ♻️ ➕ ➖ ➗ ✖️ 💲 ©️ ®️ ™️ 🔴 🟢 🔵 ⚫ ⚪ 🔺 🔻 ▶️ ⏸️ ⏹️ 🔁 🔔 🔕 🎵 🎶",
        "🏁" to "🏁 🚩 🏳️ 🏴 🇧🇩 🇮🇳 🇵🇰 🇳🇵 🇱🇰 🇨🇳 🇯🇵 🇰🇷 🇮🇩 🇲🇾 🇸🇦 🇦🇪 🇶🇦 🇹🇷 🇵🇸 🇬🇧 🇺🇸 🇨🇦 🇧🇷 🇦🇷 🇫🇷 🇩🇪 🇪🇸 🇮🇹 🇵🇹 🇷🇺 🇦🇺"
    ).map { it.first to it.second.split(" ") }

    private val aliases = mapOf("😂" to "laugh lol", "🤣" to "laugh rofl", "😭" to "cry sad", "😡" to "angry", "❤️" to "love", "🙏" to "pray thanks", "🔥" to "fire lit", "👍" to "like ok")

    private val names by lazy {
        cats.flatMap { it.second }.distinct().associateWith { e ->
            val cp = e.codePoints().toArray()
            val name = if (cp[0] in 0x1F1E6..0x1F1FF && cp.size > 1)
                "flag " + Locale("", "${'a' + (cp[0] - 0x1F1E6)}${'a' + (cp[1] - 0x1F1E6)}".uppercase()).getDisplayCountry(Locale.ENGLISH)
            else cp.map { Character.getName(it) ?: "" }.joinToString(" ")
            (name + " " + (aliases[e] ?: "")).lowercase()
        }
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(i: Int) = items[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val t = old as? TextView ?: label("", 26f).apply {
                layoutParams = ViewGroup.LayoutParams(-1, (44 * d).toInt())
            }
            t.text = items[i]
            return t
        }
    }

    private val top = LinearLayout(c)
    private val grid = GridView(c)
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
        tabs.add("🕘", 44) { show(store.recentList()) }
        tabs.add("⭐", 44) { show(store.frequent()) }
        cats.forEach { (icon, list) -> tabs.add(icon, 44) { show(list) } }
        top.addView(HorizontalScrollView(c).apply { addView(tabs) }, LayoutParams(0, -2, 1f))
        addView(top)
        addView(queryView)
        grid.numColumns = 8
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, i, _ -> type(items[i]) }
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
        show(store.recentList().ifEmpty { cats[0].second })
    }

    private fun show(list: List<String>) {
        search(false)
        items = list
        adapter.notifyDataSetChanged()
        grid.setSelection(0)
    }

    private fun search(on: Boolean) {
        query = ""
        letters.visibility = if (on) VISIBLE else GONE
        queryView.visibility = letters.visibility
        if (on) filter()
    }

    private fun filter() {
        queryView.text = "Search: $query"
        items = if (query.isEmpty()) emptyList() else names.filterValues { query in it }.keys.toList()
        adapter.notifyDataSetChanged()
    }
}
