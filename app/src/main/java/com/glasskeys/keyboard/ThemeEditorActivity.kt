package com.glasskeys.keyboard

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/**
 * Custom image theme editor. Two stages in one activity so state survives the round trip:
 *  1. Position & crop (pinch to scale, drag to move) -> Next
 *  2. Adjust brightness with a live, real keyboard preview -> Done (saves)
 *
 * Launch with [EXTRA_ID] to edit an existing theme; without it the staged draft photo is used
 * to create a new one. The photo file is never modified; only framing + brightness are stored.
 */
class ThemeEditorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ID = "theme_id"
        private const val S_STAGE = "stage"
        private const val S_CX = "cx"
        private const val S_CY = "cy"
        private const val S_ZOOM = "zoom"
        private const val S_BRIGHT = "bright"
    }

    private var editId: String? = null
    private lateinit var source: CustomTheme
    private var stage = 0
    private var adjust = ImageAdjust()
    private var saved = false

    private lateinit var crop: CropView
    private lateinit var cropStage: View
    private lateinit var brightStage: View
    private lateinit var seek: SeekBar
    private lateinit var pct: TextView
    private lateinit var preview: KeyboardView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.applyTheme(this)
        editId = intent.getStringExtra(EXTRA_ID)
        val existing = editId?.let { ThemeStore.getCustom(this, it) }
        if (editId != null && existing == null) { finish(); return }
        source = existing ?: ThemeStore.draftTheme(this)
        adjust = existing?.adjust ?: ImageAdjust()
        savedInstanceState?.let {
            stage = it.getInt(S_STAGE, 0)
            adjust = ImageAdjust(
                it.getFloat(S_CX, adjust.cx), it.getFloat(S_CY, adjust.cy),
                it.getFloat(S_ZOOM, adjust.zoom), it.getInt(S_BRIGHT, adjust.brightness)
            )
        }

        val img = ThemeStore.loadImage(this, source, 1600)
        if (img == null) {
            Toast.makeText(this, "Couldn't open that image", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val root = FrameLayout(this)
        root.background = Ui.background()
        root.fitsSystemWindows = true
        cropStage = buildCropStage(img)
        brightStage = buildBrightnessStage()
        root.addView(cropStage, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(brightStage, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setContentView(root)

        showStage(stage, first = true)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (stage == 1) showStage(0) else finish()
            }
        })
    }

    private fun keyHeightDp() =
        KeyboardView.storedKeyDp(this)

    // ---------- stage 1: position & crop ----------

    private fun buildCropStage(img: LoadedImage): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL

        col.addView(topBar("Position image"))

        crop = CropView(this)
        val dm = resources.displayMetrics
        crop.frameAspect = dm.widthPixels / KeyboardView.heightFor(this, keyHeightDp())
        crop.setImage(img.bitmap, adjust)
        col.addView(crop, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val hint = TextView(this)
        hint.text = "Pinch to Scale, Drag to Move"
        hint.setTextColor(Ui.TEXT2)
        hint.textSize = 14f
        hint.gravity = Gravity.CENTER
        hint.setPadding(0, Ui.dp(this, 14f), 0, Ui.dp(this, 10f))
        col.addView(hint, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val next = Ui.button(this, "Next", primary = true)
        next.setOnClickListener {
            adjust = crop.currentAdjust(adjust.brightness)
            showStage(1)
        }
        col.addView(next, bottomButtonParams())
        return col
    }

    // ---------- stage 2: brightness ----------

    private fun buildBrightnessStage(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL

        col.addView(topBar(null))

        val heading = TextView(this)
        heading.text = "Adjust Brightness"
        heading.setTextColor(Ui.TEXT)
        heading.textSize = 26f
        heading.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        heading.gravity = Gravity.CENTER
        heading.setPadding(0, Ui.dp(this, 8f), 0, Ui.dp(this, 20f))
        col.addView(heading, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val sliderRow = LinearLayout(this)
        sliderRow.orientation = LinearLayout.HORIZONTAL
        sliderRow.gravity = Gravity.CENTER_VERTICAL
        sliderRow.setPadding(Ui.dp(this, 24f), 0, Ui.dp(this, 24f), 0)

        seek = SeekBar(this)
        seek.max = 100
        seek.progressDrawable = resources.getDrawable(R.drawable.glass_seek_track, theme)
        seek.thumb = resources.getDrawable(R.drawable.glass_thumb, theme)
        seek.splitTrack = false
        seek.setPadding(Ui.dp(this, 14f), Ui.dp(this, 14f), Ui.dp(this, 14f), Ui.dp(this, 14f))
        sliderRow.addView(seek, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        pct = TextView(this)
        pct.setTextColor(Ui.PINK)
        pct.textSize = 18f
        pct.gravity = Gravity.END
        pct.minWidth = Ui.dp(this, 52f)
        sliderRow.addView(pct)
        col.addView(sliderRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Real keyboard, drawn by the same view the IME uses, full width like on screen.
        val stageBox = FrameLayout(this)
        preview = KeyboardView(this)
        stageBox.addView(
            preview,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )
        col.addView(stageBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                adjust = adjust.copy(brightness = p)
                pct.text = "$p%"
                preview.setAdjust(adjust)
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })

        val done = Ui.button(this, "Done", primary = true)
        done.setOnClickListener { save() }
        col.addView(done, bottomButtonParams())
        return col
    }

    private fun showStage(n: Int, first: Boolean = false) {
        stage = n
        cropStage.visibility = if (n == 0) View.VISIBLE else View.GONE
        brightStage.visibility = if (n == 1) View.VISIBLE else View.GONE
        if (n == 1) {
            val t = Themes.resolveCustom(this, CustomTheme(source.id, source.name, source.stamp, adjust))
            preview.configurePreview(t)
            seek.progress = adjust.brightness
            pct.text = "${adjust.brightness}%"
        } else if (!first) {
            crop.setImage(ThemeStore.loadImage(this, source, 1600)!!.bitmap, adjust)
        }
    }

    private fun save() {
        val t = ThemeStore.saveCustom(this, editId, adjust)
        if (t == null) {
            Toast.makeText(this, "Couldn't save the theme", Toast.LENGTH_SHORT).show()
            return
        }
        saved = true
        setResult(RESULT_OK)
        finish()
    }

    // ---------- helpers ----------

    private fun topBar(title: String?): View {
        val bar = FrameLayout(this)
        val back = TextView(this)
        back.text = "‹"
        back.textSize = 34f
        back.setTextColor(Ui.TEXT)
        back.gravity = Gravity.CENTER
        back.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        Ui.pressFeedback(back)
        bar.addView(back, FrameLayout.LayoutParams(Ui.dp(this, 56f), Ui.dp(this, 52f), Gravity.START))
        if (title != null) {
            val t = TextView(this)
            t.text = title
            t.setTextColor(Ui.TEXT)
            t.textSize = 18f
            t.gravity = Gravity.CENTER
            bar.addView(t, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52f)))
        }
        return bar
    }

    private fun bottomButtonParams(): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val m = Ui.dp(this, 24f)
        p.setMargins(m, Ui.dp(this, 8f), m, Ui.dp(this, 16f))
        return p
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        if (!::crop.isInitialized) return
        val a = if (stage == 0) crop.currentAdjust(adjust.brightness) else adjust
        out.putInt(S_STAGE, stage)
        out.putFloat(S_CX, a.cx)
        out.putFloat(S_CY, a.cy)
        out.putFloat(S_ZOOM, a.zoom)
        out.putInt(S_BRIGHT, a.brightness)
    }

    override fun onDestroy() {
        super.onDestroy()
        // abandoned new theme: don't leave the staged photo behind
        if (isFinishing && !saved && editId == null) {
            ThemeStore.draftFile(this).delete()
            ThemeStore.videoFile(this, ThemeStore.DRAFT_ID).delete()
        }
    }
}
