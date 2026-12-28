package com.glasskeys.keyboard

import android.content.Context
import androidx.preference.PreferenceManager
import com.glasskeys.keyboard.KeyboardView.Key
import com.glasskeys.keyboard.KeyboardView.T
import org.json.JSONArray
import org.json.JSONObject

class Clip(val text: String, var pinned: Boolean)

/** Emoji and clipboard data plus the key rows that show them inside the keyboard. */
class Panels(ctx: Context) {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)

    private val tabs = listOf("🕘", "⭐", "😀", "❤️", "👍", "💡", "🍔")
    private val sets = listOf(
        "😀 😂 🤣 😊 😍 😘 😎 🤔 😅 😉 🙂 😋 😜 🤗 😴 😐 🙄 😢 😭 😡 😱 🥺 🥳 🤯",
        "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 ♥️ 😻 💌 💋 🫶",
        "👍 👎 👌 ✌️ 🤞 🤟 🤘 👊 ✊ 👏 🙌 🙏 🤝 👋 🤚 ✋ 👆 👇 👈 👉 💪 🔥 🎉 💯",
        "📱 💻 ⌚ 📷 🎧 🎮 💡 🔋 🔑 🔒 📌 📎 ✏️ 📚 💰 🎁 🎈 ⚽ 🏏 🚗 ✈️ 🏠 ⏰ ☂️",
        "🍎 🍌 🍉 🍇 🍓 🥭 🍍 🍅 🍔 🍟 🍕 🌭 🍗 🍚 🍜 🍛 🥚 🍞 🍰 🍫 🍦 🍩 ☕ 🥤"
    ).map { it.split(" ") }

    private fun row(k: List<Key>, size: Int) =
        k + List(size - k.size) { Key("", T.SPACER) }

    private fun counts() = JSONObject(prefs.getString("emoji_counts", "{}") ?: "{}")
    private fun recent() = (prefs.getString("emoji_recent", "") ?: "").split(" ").filter { it.isNotEmpty() }

    fun recentList() = recent()
    fun frequent() = counts().let { c -> c.keys().asSequence().toList().sortedByDescending { c.optInt(it) }.take(32) }

    fun used(e: String) {
        val c = counts()
        c.put(e, c.optInt(e) + 1)
        val r = (listOf(e) + recent().filter { it != e }).take(24)
        prefs.edit().putString("emoji_counts", c.toString())
            .putString("emoji_recent", r.joinToString(" ")).apply()
    }

    fun emoji(tab: Int): List<List<Key>> {
        val list = when (tab) {
            0 -> recent()
            1 -> counts().let { c -> c.keys().asSequence().toList().sortedByDescending { c.optInt(it) }.take(24) }
            else -> sets[tab - 2]
        }
        val grid = (0 until 3).map { r -> row(list.drop(r * 8).take(8).map { Key(it, T.EMOJI) }, 8) }
        val bar = listOf(Key("ABC", T.ABC, 1.5f)) +
            tabs.mapIndexed { i, s -> Key(s, T.TAB, 1f) } + Key("⌫", T.DEL, 1.5f)
        return grid + listOf(bar)
    }

    fun tabIndex(label: String) = tabs.indexOf(label).coerceAtLeast(0)

    fun clips(): MutableList<Clip> = try {
        val a = JSONArray(prefs.getString("clips", "[]"))
        MutableList(a.length()) { a.getJSONObject(it).let { o -> Clip(o.getString("t"), o.getBoolean("p")) } }
    } catch (_: Exception) {
        mutableListOf()
    }

    private fun save(list: List<Clip>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("t", it.text).put("p", it.pinned)) }
        prefs.edit().putString("clips", a.toString()).apply()
    }

    fun add(text: String) {
        val list = clips()
        if (text.isBlank() || text.length > 4000 || list.any { it.text == text }) return
        list.add(0, Clip(text, false))
        var spare = 20
        save(list.filter { it.pinned || spare-- > 0 })
    }

    /** Pinned entries first; this is the order shown and indexed by the panel. */
    fun ordered() = clips().sortedByDescending { it.pinned }

    fun togglePin(text: String) = save(clips().onEach { if (it.text == text) it.pinned = !it.pinned })
    fun delete(text: String) = save(clips().filter { it.text != text })
    fun clearUnpinned() = save(clips().filter { it.pinned })

    /** Pages needed: 4 recent clips or 2 pinned clips per page, whichever section has more. */
    fun clipPages(): Int {
        val all = clips()
        val recent = all.count { !it.pinned }
        val pinned = all.count { it.pinned }
        return maxOf(1, (recent + 3) / 4, (pinned + 1) / 2)
    }

    /**
     * Two sections: Recent on top (two rows of two), Pinned below (one row of two).
     * A clip key's label is shown; its text is looked up by label.
     */
    fun clipPage(page: Int): List<List<Key>> {
        val all = clips()
        val recent = all.filter { !it.pinned }.drop(page * 4).take(4)
        val pins = all.filter { it.pinned }.drop(page * 2).take(2)
        fun clipKey(c: Clip?) =
            if (c == null) Key("", T.SPACER, 2f)
            else Key((if (c.pinned) "📌 " else "") + c.text, T.CLIP, 2f)
        val row1 = listOf(Key("🕘 Recent", T.ACTION, 1f), clipKey(recent.getOrNull(0)), clipKey(recent.getOrNull(1)))
        val row2 = listOf(Key("", T.SPACER, 1f), clipKey(recent.getOrNull(2)), clipKey(recent.getOrNull(3)))
        val row3 = listOf(Key("📌 Pinned", T.ACTION, 1f), clipKey(pins.getOrNull(0)), clipKey(pins.getOrNull(1)))
        val bar = listOf(
            Key("ABC", T.ABC), Key("◀", T.ACTION), Key("▶", T.ACTION), Key("Clear", T.ACTION), Key("⌫", T.DEL)
        )
        return listOf(row1, row2, row3, bar)
    }
}
