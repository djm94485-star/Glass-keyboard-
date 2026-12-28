package com.glasskeys.keyboard

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

/**
 * Theme gallery: My Themes (+ add, saved photo themes), default themes, scrollable colour
 * presets and key style. Everything reads and writes [ThemeStore], the same configuration the
 * keyboard itself uses, so selecting a card changes the real keyboard immediately.
 */
class ThemeActivity : AppCompatActivity() {

    private class Card(val root: LinearLayout, val badge: View, val thumb: ThemeThumbView)

    private val cards = HashMap<String, Card>()
    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var heroThumb: ThemeThumbView
    private lateinit var heroLabel: TextView
    private lateinit var intensityBox: LinearLayout
    private lateinit var intensityValue: TextView
    private lateinit var intensityBar: SeekBar
    private var selected = ThemeStore.DEFAULT_ID

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        Toast.makeText(this, "Preparing…", Toast.LENGTH_SHORT).show()
        val app = applicationContext
        Thread {
            val ok = if (app.contentResolver.getType(uri)?.startsWith("video/") == true)
                ThemeStore.stageVideo(app, uri) else ThemeStore.stageImage(app, uri)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (ok) editor.launch(Intent(this, ThemeEditorActivity::class.java))
                else Toast.makeText(this, "Couldn't load that file (video limit 60 MB)", Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private val editor = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) rebuild()
    }

    private fun d(v: Float) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.applyTheme(this)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.background = Ui.background()
        root.fitsSystemWindows = true

        // top bar
        val bar = FrameLayout(this)
        val back = TextView(this)
        back.text = "‹"
        back.textSize = 34f
        back.gravity = Gravity.CENTER
        back.setTextColor(Ui.TEXT)
        back.setOnClickListener { finish() }
        Ui.pressFeedback(back)
        bar.addView(back, FrameLayout.LayoutParams(d(56f), d(52f), Gravity.START))
        val title = TextView(this)
        title.text = "Themes"
        title.textSize = 20f
        title.setTextColor(Ui.TEXT)
        title.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        title.gravity = Gravity.CENTER
        bar.addView(title, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(52f)))
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(d(16f), d(4f), d(16f), d(16f))
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // real text field to try the keyboard with the chosen theme
        val test = EditText(this)
        test.background = GlassDrawable(this, 22f)
        test.hint = "Tap here to try the keyboard"
        test.setHintTextColor(Ui.TEXT2)
        test.setTextColor(Ui.TEXT)
        test.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        test.setPadding(d(20f), d(14f), d(20f), d(14f))
        val tp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        tp.setMargins(d(14f), d(6f), d(14f), d(10f))
        root.addView(test, tp)

        setContentView(root)
        rebuild()
    }

    // ---------- building ----------

    private fun cardWidthDp() = 128f

    private fun rebuild() {
        val y = scroll.scrollY
        content.removeAllViews()
        cards.clear()
        selected = ThemeStore.selectedId(this)

        // live preview of the selected theme (the real keyboard, rendered)
        heroThumb = ThemeThumbView(this, 22f)
        heroThumb.setTheme(Themes.resolve(this, selected))
        content.addView(heroThumb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        heroLabel = TextView(this)
        heroLabel.text = Themes.displayName(this, selected)
        heroLabel.setTextColor(Ui.TEXT)
        heroLabel.textSize = 15f
        heroLabel.gravity = Gravity.CENTER
        heroLabel.setPadding(0, d(8f), 0, d(2f))
        content.addView(heroLabel)
        buildIntensityBox()

        // My Themes
        section("My Themes")
        val mine = row()
        mine.addView(addCard())
        for (t in ThemeStore.customThemes(this)) {
            mine.addView(themeCard(t.id, t.name, Themes.resolveCustom(this, t), custom = true))
        }

        section("Default themes")
        val defs = row()
        for ((id, name) in listOf(
            Themes.DYNAMIC to "Dynamic Color", Themes.AUTO to "System Auto",
            Themes.DEFAULT to "Default", Themes.DEFAULT_DARK to "Default Dark"
        )) defs.addView(themeCard(id, name, Themes.resolve(this, id), custom = false))

        section("Custom themes")
        val drawn = row()
        for ((id, name) in listOf(
            Themes.ASSASSIN to "Assassin", Themes.GILDED to "Gilded",
            Themes.IRON_SUIT to "Iron Suit", Themes.BUMBLE_BEE to "Bumble Bee",
            Themes.RETROFIRED to "Retrofired", Themes.PIKABOO to "Pikaboo"
        )) drawn.addView(themeCard(id, name, Themes.resolve(this, id), custom = false))

        section("Palettes")
        val pals = row()
        for (p in Themes.palettes) pals.addView(themeCard(p.id, p.name, Themes.resolve(this, p.id), custom = false))

        section("Color presets")
        val pre = row()
        for (p in Themes.presets) pre.addView(themeCard(p.id, p.name, Themes.resolve(this, p.id), custom = false))

        section("Key style")
        content.addView(keyStyle())

        scroll.post { scroll.scrollTo(0, y) }
    }

    private fun section(text: String) {
        val t = TextView(this)
        t.text = text.uppercase()
        t.setTextColor(Ui.PINK)
        t.textSize = 12f
        t.typeface = Typeface.DEFAULT_BOLD
        t.letterSpacing = 0.08f
        t.setPadding(d(6f), d(22f), 0, d(8f))
        content.addView(t)
    }

    /** A horizontally scrolling row; returns the inner row to add cards to. */
    private fun row(): LinearLayout {
        val h = HorizontalScrollView(this)
        h.isHorizontalScrollBarEnabled = false
        h.clipToPadding = false
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        h.addView(r, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(h, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return r
    }

    private fun cardParams(): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(d(cardWidthDp() + 16f), ViewGroup.LayoutParams.WRAP_CONTENT)
        p.setMargins(0, 0, d(10f), 0)
        return p
    }

    private fun label(text: String): TextView {
        val l = TextView(this)
        l.text = text
        l.setTextColor(Ui.TEXT)
        l.textSize = 13f
        l.gravity = Gravity.CENTER
        l.maxLines = 1
        l.ellipsize = android.text.TextUtils.TruncateAt.END
        l.setPadding(0, d(8f), 0, d(2f))
        return l
    }

    private fun addCard(): View {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(d(8f), d(8f), d(8f), d(8f))
        c.background = GlassDrawable(this, 20f)
        val thumbH = (d(cardWidthDp()) * KeyboardView.heightFor(this, keyHeightDp()) /
            (360f * resources.displayMetrics.density)).toInt()
        val plus = TextView(this)
        plus.text = "+"
        plus.textSize = 40f
        plus.gravity = Gravity.CENTER
        plus.setTextColor(Ui.PINK)
        plus.background = GlassDrawable(this, 14f, tint = Ui.PINK, strength = 1.4f)
        c.addView(plus, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, thumbH))
        c.addView(label("Add image / video"))
        c.isClickable = true
        Ui.pressFeedback(c)
        c.setOnClickListener {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        }
        c.layoutParams = cardParams()
        return c
    }

    private fun keyHeightDp() =
        KeyboardView.storedKeyDp(this)

    private fun themeCard(id: String, name: String, t: ResolvedTheme, custom: Boolean): View {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(d(8f), d(8f), d(8f), d(8f))
        c.background = GlassDrawable(this, 20f, selected = id == selected)

        val box = FrameLayout(this)
        val thumb = ThemeThumbView(this, 14f)
        thumb.setTheme(t)
        box.addView(thumb, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val badge = TextView(this)
        badge.text = "✓"
        badge.setTextColor(Ui.ON_ACCENT)
        badge.textSize = 13f
        badge.typeface = Typeface.DEFAULT_BOLD
        badge.gravity = Gravity.CENTER
        badge.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Ui.PINK) }
        badge.visibility = if (id == selected) View.VISIBLE else View.GONE
        val bp = FrameLayout.LayoutParams(d(22f), d(22f), Gravity.TOP or Gravity.END)
        bp.setMargins(0, d(6f), d(6f), 0)
        box.addView(badge, bp)

        if (custom) {
            val more = TextView(this)
            more.text = "⋯"
            more.textSize = 18f
            more.gravity = Gravity.CENTER
            more.setTextColor(Color.WHITE)
            more.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x99000000.toInt()) }
            more.setOnClickListener { showMenu(it, id) }
            val mp = FrameLayout.LayoutParams(d(26f), d(26f), Gravity.BOTTOM or Gravity.END)
            mp.setMargins(0, 0, d(6f), d(6f))
            box.addView(more, mp)
        }
        c.addView(box)
        c.addView(label(name))

        c.isClickable = true
        Ui.pressFeedback(c)
        c.setOnClickListener { select(id) }
        c.layoutParams = cardParams()
        cards[id] = Card(c, badge, thumb)
        return c
    }

    private fun select(id: String) {
        if (id == selected) return
        val monetChanged = (id == Themes.DYNAMIC) != (selected == Themes.DYNAMIC)
        ThemeStore.setSelected(this, id)
        selected = id
        if (monetChanged) {
            recreate()
            return
        }
        for ((cid, card) in cards) {
            val on = cid == id
            card.root.background = GlassDrawable(this, 20f, selected = on)
            card.badge.visibility = if (on) View.VISIBLE else View.GONE
        }
        heroThumb.setTheme(Themes.resolve(this, id))
        heroLabel.text = Themes.displayName(this, id)
        showIntensityFor(id)
    }

    // ---------- palette intensity ----------

    /** "Intensity" slider, shown under the preview while one of the colour palettes is selected. */
    private fun buildIntensityBox() {
        intensityBox = LinearLayout(this)
        intensityBox.orientation = LinearLayout.VERTICAL
        intensityBox.background = GlassDrawable(this, 22f)
        intensityBox.setPadding(d(16f), d(12f), d(16f), d(12f))

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "Intensity"
        title.setTextColor(Ui.TEXT)
        title.textSize = 16f
        top.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        intensityValue = TextView(this)
        intensityValue.setTextColor(Ui.PINK)
        intensityValue.textSize = 15f
        intensityValue.typeface = Typeface.DEFAULT_BOLD
        top.addView(intensityValue)
        intensityBox.addView(top)

        intensityBar = SeekBar(this)
        intensityBar.max = 100
        intensityBar.progressTintList = android.content.res.ColorStateList.valueOf(Ui.PINK)
        intensityBar.thumbTintList = android.content.res.ColorStateList.valueOf(Ui.PINK)
        intensityBar.setPadding(d(8f), d(10f), d(8f), d(4f))
        intensityBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                intensityValue.text = "$value%"
                if (!fromUser || Themes.palette(selected) == null) return
                ThemeStore.setIntensity(this@ThemeActivity, selected, value)
                heroThumb.setTheme(Themes.resolve(this@ThemeActivity, selected))
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}

            override fun onStopTrackingTouch(bar: SeekBar) {
                // refresh the palette's own card once the finger lifts
                cards[selected]?.thumb?.setTheme(Themes.resolve(this@ThemeActivity, selected))
            }
        })
        intensityBox.addView(intensityBar)

        val ends = LinearLayout(this)
        ends.orientation = LinearLayout.HORIZONTAL
        for ((txt, g) in listOf("Soft" to Gravity.START, "Vivid" to Gravity.END)) {
            val t = TextView(this)
            t.text = txt
            t.textSize = 12f
            t.setTextColor(Ui.TEXT2)
            t.gravity = g
            ends.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        intensityBox.addView(ends)

        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, d(8f), 0, 0)
        content.addView(intensityBox, lp)
        showIntensityFor(selected)
    }

    private fun showIntensityFor(id: String) {
        if (Themes.palette(id) == null) {
            intensityBox.visibility = View.GONE
            return
        }
        val v = ThemeStore.intensity(this, id)
        intensityBar.progress = v
        intensityValue.text = "$v%"
        intensityBox.visibility = View.VISIBLE
    }

    // ---------- custom theme management ----------

    private fun showMenu(anchor: View, id: String) {
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, "Edit")
        m.menu.add(0, 2, 1, "Rename")
        m.menu.add(0, 3, 2, "Delete")
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> editor.launch(Intent(this, ThemeEditorActivity::class.java).putExtra(ThemeEditorActivity.EXTRA_ID, id))
                2 -> rename(id)
                3 -> confirmDelete(id)
            }
            true
        }
        m.show()
    }

    private fun rename(id: String) {
        val cur = ThemeStore.getCustom(this, id) ?: return
        val input = EditText(this)
        input.setText(cur.name)
        input.setSelection(cur.name.length)
        input.setSingleLine()
        AlertDialog.Builder(this)
            .setTitle("Rename theme")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                ThemeStore.renameCustom(this, id, input.text.toString())
                rebuild()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDelete(id: String) {
        val cur = ThemeStore.getCustom(this, id) ?: return
        AlertDialog.Builder(this)
            .setTitle("Delete theme?")
            .setMessage("“${cur.name}” will be removed. This can't be undone.")
            .setPositiveButton("Delete") { _, _ ->
                ThemeStore.deleteCustom(this, id)
                rebuild()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- key style ----------

    private fun keyStyle(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.background = GlassDrawable(this, 22f)
        col.setPadding(d(16f), d(14f), d(16f), d(14f))

        val shapeLabel = TextView(this)
        shapeLabel.text = "Key shape"
        shapeLabel.setTextColor(Ui.TEXT)
        shapeLabel.textSize = 16f
        col.addView(shapeLabel)

        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        chips.setPadding(0, d(10f), 0, d(6f))
        val cur = ThemeStore.keyShape(this)
        for ((v, n) in listOf(
            ThemeStore.SHAPE_ROUND to "Round", ThemeStore.SHAPE_SOFT to "Soft", ThemeStore.SHAPE_SQUARE to "Square"
        )) {
            val chip = TextView(this)
            chip.text = n
            chip.gravity = Gravity.CENTER
            chip.textSize = 14f
            chip.setTextColor(if (v == cur) Ui.ON_ACCENT else Ui.TEXT)
            chip.background = if (v == cur) GlassDrawable(this, 20f, tint = Ui.PINK, strength = 5.2f)
            else GlassDrawable(this, 20f)
            chip.setPadding(d(18f), d(10f), d(18f), d(10f))
            chip.setOnClickListener {
                ThemeStore.setKeyShape(this, v)
                rebuild()
            }
            Ui.pressFeedback(chip)
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(0, 0, d(8f), 0)
            chips.addView(chip, lp)
        }
        col.addView(chips)

        val frost = LinearLayout(this)
        frost.orientation = LinearLayout.HORIZONTAL
        frost.gravity = Gravity.CENTER_VERTICAL
        frost.setPadding(0, d(8f), 0, 0)
        val fl = TextView(this)
        fl.text = "Frosted-glass spacebar"
        fl.setTextColor(Ui.TEXT)
        fl.textSize = 16f
        frost.addView(fl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw = SwitchCompat(this)
        sw.isChecked = ThemeStore.frostedSpace(this)
        sw.setOnCheckedChangeListener { _, on ->
            ThemeStore.setFrostedSpace(this, on)
            rebuild()
        }
        frost.addView(sw)
        col.addView(frost)
        return col
    }
}
