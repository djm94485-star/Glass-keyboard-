package com.glasskeys.keyboard

import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity

import android.content.ClipboardManager
import android.content.ClipDescription
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import android.widget.PopupMenu
import android.widget.Toast
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.SuggestionSpan
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.preference.PreferenceManager

class KeyboardService : InputMethodService(), KeyboardView.Listener {

    private lateinit var kb: KeyboardView
    private var autoCap = true
    private var suggestOn = true
    private var suggestAllowed = true
    private var fixAllowed = true   // auto-correct / red underline / learning on Space and Enter
    private var autoCorrectEnabled = true
    private data class CorrectionUndo(val original: String, val corrected: String)
    private var lastCorrection: CorrectionUndo? = null
    private var acLevel = 1            // 0 modest, 1 default, 2 aggressive
    private var nextWordOn = true
    private var learnOn = true
    private val tapLog = TapLog()
    private val model by lazy {
        UserModel(object : UserModel.Store {
            private fun p() = PreferenceManager.getDefaultSharedPreferences(this@KeyboardService)
            override fun get(key: String): String? = p().getString(key, null)
            override fun put(key: String, value: String) { p().edit().putString(key, value).apply() }
        })
    }
    private var lastShiftTap = 0L
    private var appliedWindow = ""
    private var lastBlur = false
    private val panels by lazy { Panels(this) }
    private var page = 0

    private val clipboard by lazy { getSystemService(CLIPBOARD_SERVICE) as ClipboardManager }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureClip() }

    private fun captureClip() {
        val clip = clipboard.primaryClip ?: return
        // Never store content the source app marked as sensitive (passwords).
        if (clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return
        if (clip.itemCount > 0) clip.getItemAt(0).text?.let { panels.add(it.toString()) }
    }

    override fun onCreate() {
        super.onCreate()
        clipboard.addPrimaryClipChangedListener(clipListener)
        // Build the word trie off the main thread so the first typed word is not slow.
        Thread { try { AutoCorrect.warmUp() } catch (_: Throwable) { } }.start()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        saveEmail()
        videoBg?.stop()
        model.flush()
    }

    override fun onDestroy() {
        themePrefs().unregisterOnSharedPreferenceChangeListener(themeListener)
        videoBg?.stop()
        clipboard.removePrimaryClipChangedListener(clipListener)
        model.flush()
        super.onDestroy()
    }

    private fun showClips(p: Int) {
        page = p.coerceIn(0, panels.clipPages() - 1)
        kb.showPanel(panels.clipPage(page))
    }

    private fun clipAt(key: KeyboardView.Key) =
        panels.ordered().firstOrNull { key.label == it.text || key.label == "📌 " + it.text }

    /** Long press on a clipboard entry: pin or delete. */
    override fun onLongKey(key: KeyboardView.Key) {
        if (key.hint == "☺") { showEmoji(); return }
        if (key.hint.isNotEmpty()) {
            currentInputConnection?.commitText(key.hint, 1)
            updateSuggestions()
            return
        }
        val c = clipAt(key) ?: return
        val menu = PopupMenu(this, kb)
        menu.menu.add(if (c.pinned) "Unpin" else "Pin")
        menu.menu.add("Delete")
        menu.setOnMenuItemClickListener {
            if (it.title == "Delete") panels.delete(c.text) else panels.togglePin(c.text)
            showClips(page)
            true
        }
        menu.show()
    }

    private fun open(c: Class<*>) =
        startActivity(Intent(this, c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private lateinit var root: FrameLayout
    private var emojiView: EmojiView? = null

    private fun showEmoji() {
        hideEmoji()
        val h = kb.height
        kb.stripVisible = false   // the emoji panel has its own header; don't draw the toolbar under it
        kb.showPanel(listOf(emptyList()))
        val v = EmojiView(this, panels, Themes.resolve(this).palette.text,
            type = { currentInputConnection?.commitText(it, 1); panels.used(it) },
            delete = { onKey(KeyboardView.Key("⌫", KeyboardView.T.DEL), "") },
            back = { hideEmoji() })
        root.addView(v, FrameLayout.LayoutParams(-1, h))
        emojiView = v
    }

    private var gifView: GifView? = null

    private fun showGif() {
        hideEmoji()
        hideGif()
        val h = kb.height
        kb.stripVisible = false
        kb.showPanel(listOf(emptyList()))
        // The key built into the app wins; the settings field is only a fallback for builds without one.
        val key = BuildConfig.GIPHY_API_KEY.ifBlank {
            (PreferenceManager.getDefaultSharedPreferences(this).getString("giphy_key", "") ?: "").trim()
        }
        val v = GifView(this, Themes.resolve(this).palette.text, key,
            send = { sendGif(it) },
            back = { hideGif() },
            openSettings = { open(SettingsActivity::class.java) })
        root.addView(v, FrameLayout.LayoutParams(-1, h))
        gifView = v
    }

    private fun hideGif() {
        if (gifView == null) return
        if (::kb.isInitialized) kb.stripVisible = true
        gifView?.let { root.removeView(it); kb.symbols = false }
        gifView = null
    }

    /** Downloads the GIF and hands it to the app as an image; apps that cannot take images get the link. */
    private fun sendGif(g: Gif) {
        Toast.makeText(this, "Loading GIF…", Toast.LENGTH_SHORT).show()
        Giphy.download(this, g) { f ->
            val ic = currentInputConnection
            val ei = currentInputEditorInfo
            if (f == null || ic == null || ei == null) {
                Toast.makeText(this, "Could not load the GIF", Toast.LENGTH_SHORT).show()
                return@download
            }
            var sent = false
            try {
                val supported = EditorInfoCompat.getContentMimeTypes(ei)
                    .any { ClipDescription.compareMimeTypes("image/gif", it) }
                if (supported) {
                    val uri = FileProvider.getUriForFile(this, "$packageName.gifs", f)
                    val info = InputContentInfoCompat(uri, ClipDescription("GIF", arrayOf("image/gif")), Uri.parse(g.page))
                    val flags = if (Build.VERSION.SDK_INT >= 25) InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION else 0
                    sent = InputConnectionCompat.commitContent(ic, ei, info, flags, null)
                }
            } catch (_: Throwable) {
            }
            if (!sent) {
                ic.commitText(g.page + " ", 1)
                Toast.makeText(this, "This app can't take GIFs directly, so the link was sent", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun hideEmoji() {
        if (::kb.isInitialized) kb.stripVisible = true
        emojiView?.let { root.removeView(it); kb.symbols = false }
        emojiView = null
    }

    private fun voiceInput() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val voice = imm.enabledInputMethodList.firstOrNull { ime ->
            imm.getEnabledInputMethodSubtypeList(ime, true).any { it.mode == "voice" }
        }
        if (voice != null && Build.VERSION.SDK_INT >= 28) switchInputMethod(voice.id)
        else Toast.makeText(this, "No voice typing service enabled", Toast.LENGTH_SHORT).show()
    }

    private fun blurEnabled(): Boolean = try {
        Build.VERSION.SDK_INT >= 31 &&
            (getSystemService(WINDOW_SERVICE) as WindowManager).isCrossWindowBlurEnabled
    } catch (_: Throwable) {
        false
    }

    private var updateBar: LinearLayout? = null
    private var updateLabel: TextView? = null
    private var updateInfo: Updater.Info? = null

    /** Small glass bar under the keyboard: "Update available" + Update button + close. */
    private fun buildUpdateBar(): LinearLayout {
        Ui.applyTheme(this)   // wallpaper (Monet) colours on Android 12+
        val d = resources.displayMetrics.density
        fun dp(v: Float) = (v * d + 0.5f).toInt()
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.visibility = View.GONE
        bar.setPadding(dp(14f), 0, dp(6f), 0)
        val bg = GradientDrawable()
        bg.setColor(withAlpha(Ui.BG_MID, 0xDD))
        bg.cornerRadius = dp(16f).toFloat()
        bg.setStroke(dp(1f), withAlpha(Ui.PINK, 0x55))
        bar.background = bg

        val label = TextView(this)
        label.setTextColor(Ui.TEXT)
        label.textSize = 13f
        label.maxLines = 1
        bar.addView(label, LinearLayout.LayoutParams(0, -2, 1f))

        val btn = TextView(this)
        btn.text = "Update"
        btn.textSize = 13f
        btn.setTextColor(Ui.ON_ACCENT)
        btn.gravity = Gravity.CENTER
        btn.setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
        val bb = GradientDrawable()
        bb.setColor(Ui.PINK)
        bb.cornerRadius = dp(14f).toFloat()
        btn.background = bb
        btn.setOnClickListener { Updater.open(this, updateInfo) }
        bar.addView(btn, LinearLayout.LayoutParams(-2, -2))

        val close = TextView(this)
        close.text = "✕"
        close.textSize = 15f
        close.setTextColor(Ui.TEXT2)
        close.gravity = Gravity.CENTER
        close.setPadding(dp(12f), dp(6f), dp(10f), dp(6f))
        close.setOnClickListener {
            updateInfo?.let { Updater.dismiss(this, it) }
            bar.visibility = View.GONE
        }
        bar.addView(close, LinearLayout.LayoutParams(-2, -2))

        updateBar = bar
        updateLabel = label
        return bar
    }

    private fun checkForUpdate() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        if (!prefs.getBoolean("update_notify", true)) {
            updateBar?.visibility = View.GONE
            return
        }
        Updater.check(this, false) { info, _ ->
            val bar = updateBar
            if (bar != null) {
                if (info != null && Updater.isPending(this, info)) {
                    updateInfo = info
                    updateLabel?.text = "Update available · v" + info.name
                    bar.visibility = View.VISIBLE
                } else {
                    bar.visibility = View.GONE
                }
            }
        }
    }

    private var videoBg: VideoBg? = null

    // Theme changes made while the keyboard is open are applied immediately.
    private val refreshTheme = Runnable {
        if (::kb.isInitialized && isInputViewShown) {
            kb.reload(force = true)
            applyWindowGlass(force = true)
            videoBg?.start()
        }
    }
    private val themeListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (::kb.isInitialized) {
            kb.removeCallbacks(refreshTheme)
            kb.postDelayed(refreshTheme, 60)
        }
    }
    private fun themePrefs() = getSharedPreferences("glasskeys_themes", MODE_PRIVATE)

    override fun onWindowHidden() {
        super.onWindowHidden()
        videoBg?.stop()
    }

    override fun onCreateInputView(): View {
        videoBg?.stop()
        themePrefs().registerOnSharedPreferenceChangeListener(themeListener)
        kb = KeyboardView(this)
        appliedWindow = "" // new view/window: window glass must be applied again
        kb.listener = this
        kb.reload()
        emojiView = null
        gifView = null
        root = FrameLayout(this)
        videoBg = VideoBg(this, kb)
        root.addView(videoBg, FrameLayout.LayoutParams(0, 0))
        root.addView(kb)
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.addView(root, LinearLayout.LayoutParams(-1, -2))
        val bar = buildUpdateBar()
        val lp = LinearLayout.LayoutParams(-1, (40 * resources.displayMetrics.density + 0.5f).toInt())
        val m = (8 * resources.displayMetrics.density + 0.5f).toInt()
        lp.setMargins(m, m / 2, m, m)
        outer.addView(bar, lp)
        return outer
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Light/dark switch or wallpaper change: rebuild Monet colours.
        if (::kb.isInitialized) {
            kb.reload(force = true)
            applyWindowGlass(force = true)
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        saveEmail()
        typedOnNumbers = false
        kb.reload()
        videoBg?.start()
        hideEmoji()
        hideGif()
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        autoCap = prefs.getBoolean("autocap", true)
        suggestOn = prefs.getBoolean("suggest", true)
        autoCorrectEnabled = prefs.getBoolean("autocorrect", true)
        acLevel = when (prefs.getString("ac_level", "default")) { "modest" -> 0; "aggressive" -> 2; else -> 1 }
        nextWordOn = prefs.getBoolean("nextword", true)
        learnOn = prefs.getBoolean("learn_typing", true)
        model.reload()
        tapLog.clear()
        lastCorrection = null
        kb.reload()
        applyWindowGlass()

        val inputType = info?.inputType ?: 0
        val cls = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        kb.symbols = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
        kb.shiftState = 0

        val variationBits = inputType and InputType.TYPE_MASK_VARIATION
        val hint = listOfNotNull(info?.hintText, info?.label, info?.fieldName, info?.privateImeOptions)
            .joinToString(" ").lowercase(java.util.Locale.ROOT)
        emailField = cls == InputType.TYPE_CLASS_TEXT && (
            variationBits == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variationBits == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                Regex("e-?mail|gmail").containsMatchIn(hint))
        secretField = (cls == InputType.TYPE_CLASS_TEXT && (
            variationBits == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variationBits == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variationBits == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (cls == InputType.TYPE_CLASS_NUMBER && variationBits == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        // Number, phone and one-time-code fields get the big number pad.
        val otp = Regex("\\botp|one.?time|verification code|security code|\\d.?digit|\\bpin\\b").containsMatchIn(hint)
        numpadOn = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || (otp && !emailField)
        if (numpadOn) kb.showNumpad(phone = cls == InputType.TYPE_CLASS_PHONE)

        // Show the suggestion strip in every normal text field. Many chat apps (Instagram, Messenger, ...)
        // set TYPE_TEXT_FLAG_NO_SUGGESTIONS even on message boxes, so that flag only stops the keyboard
        // from silently *editing* text (fixAllowed), not from showing suggestions.
        suggestAllowed = cls == InputType.TYPE_CLASS_TEXT &&
            variation != InputType.TYPE_TEXT_VARIATION_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS &&
            variation != InputType.TYPE_TEXT_VARIATION_URI
        fixAllowed = suggestAllowed && (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0

        val opts = info?.imeOptions ?: 0
        val action = opts and EditorInfo.IME_MASK_ACTION
        val noEnterAction = opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        kb.hasAction = !noEnterAction &&
            action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        kb.enterLabel = if (!kb.hasAction) "↵" else when (action) {
            EditorInfo.IME_ACTION_SEARCH -> "🔍"
            EditorInfo.IME_ACTION_SEND -> "➤"
            EditorInfo.IME_ACTION_DONE -> "✓"
            EditorInfo.IME_ACTION_GO -> "→"
            else -> "↵"
        }
        autoCapitalize()
        updateSuggestions()
        checkForUpdate()
    }

    /** Real window blur on Android 12+ (when the device allows it), rounded top corners for the blur shape. */
    private fun applyWindowGlass(force: Boolean = false) {
        val glassy = kb.glassy
        var blur = false
        // Skip identical re-application: touching the window every time a field gains focus
        // is what made the keyboard flash when switching apps.
        val wantKey = "$glassy|${blurEnabled()}"
        if (!force && wantKey == appliedWindow) { kb.blurActive = lastBlur; return }
        appliedWindow = wantKey
        try {
            val w = window?.window
            if (w != null) {
                val r = 26f * resources.displayMetrics.density
                val bg = GradientDrawable()
                bg.setColor(0x01000000)
                bg.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                w.setBackgroundDrawable(bg)
                if (Build.VERSION.SDK_INT >= 31) {
                    val wm = getSystemService(WINDOW_SERVICE) as WindowManager
                    if (glassy && wm.isCrossWindowBlurEnabled) {
                        w.setBackgroundBlurRadius(48)
                        blur = true
                    } else {
                        w.setBackgroundBlurRadius(0)
                    }
                }
            }
        } catch (_: Throwable) {
        }
        kb.blurActive = blur
        lastBlur = blur
    }

    /** True once something was typed on the number page; the next Space returns to ABC. */
    private var typedOnNumbers = false

    override fun onKey(key: KeyboardView.Key, text: String) {
        val ic = currentInputConnection ?: return
        when (key.type) {
            KeyboardView.T.CHAR -> {
                lastCorrection = null
                if (kb.symbols) typedOnNumbers = true
                val typedText = if (text == "␣") " " else text
                if (text.length == 1 && text[0].isLetter()) tapLog.add(text[0], kb.lastTapDx, kb.lastTapDy) else tapLog.clear()
                ic.commitText(typedText, 1)
                trackEmail(ic)
                if (kb.shiftState == 1) kb.shiftState = 0
                autoCapitalize()
                updateSuggestions()
            }
            KeyboardView.T.SPACE -> {
                saveEmail()
                if (kb.symbols && typedOnNumbers) kb.symbols = false
                typedOnNumbers = false
                val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""
                val typed = before.takeLastWhile { it.isLetter() || it == '\'' }
                val prefs = PreferenceManager.getDefaultSharedPreferences(this)
                val personal = prefs.getStringSet("personal_words", emptySet()) ?: emptySet()
                val ctx = AutoCorrect.contextFrom(before, typed.length)
                val res = if (fixAllowed && typed.isNotEmpty())
                    AutoCorrect.analyze(typed, ctx, tapLog.forWord(typed), personal, model, acLevel) else null
                val replacement = if (autoCorrectEnabled && res != null && res.autoCorrect) res.best else null
                if (replacement != null && replacement != typed) {
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(typed.length, 0)
                    ic.commitText("$replacement ", 1)
                    ic.endBatchEdit()
                    lastCorrection = CorrectionUndo(typed, replacement)
                } else if (res != null && res.isNewWord) {
                    // Brand-new word: remember it and mark it with a red underline.
                    lastCorrection = null
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(typed.length, 0)
                    ic.commitText(markedNewWord(typed), 1)
                    ic.commitText(" ", 1)
                    ic.endBatchEdit()
                    learnWord(typed)
                } else {
                    lastCorrection = null
                    ic.commitText(" ", 1)
                }
                if (learnOn && fixAllowed && res != null && (res.known || replacement != null || res.isNewWord)) {
                    model.learn(ctx.prev, (replacement ?: typed).lowercase(java.util.Locale.ROOT))
                }
                tapLog.clear()
                autoCapitalize()
                updateSuggestions()
            }
            KeyboardView.T.DEL -> {
                val undo = lastCorrection
                val before = ic.getTextBeforeCursor(undo?.corrected?.length?.plus(1) ?: 0, 0)?.toString() ?: ""
                if (undo != null && before.endsWith("${undo.corrected} ", ignoreCase = true)) {
                    model.reject(undo.original.lowercase(java.util.Locale.ROOT))   // never auto-correct this word again
                    tapLog.clear()
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(undo.corrected.length + 1, 0)
                    val prefsU = PreferenceManager.getDefaultSharedPreferences(this)
                    val knownU = prefsU.getStringSet("personal_words", emptySet()) ?: emptySet()
                    if (Words.isNewWord(undo.original, knownU, ignoreCorrection = true)) {
                        // The user rejected the correction: that spelling is what they want. Keep it.
                        ic.commitText(markedNewWord(undo.original), 1)
                        learnWord(undo.original)
                    } else {
                        ic.commitText(undo.original, 1)
                    }
                    ic.endBatchEdit()
                    lastCorrection = null
                    autoCapitalize()
                    updateSuggestions()
                    return
                }
                pendingEmail = null
                lastCorrection = null
                tapLog.removeLast()
                val sel = ic.getSelectedText(0)
                if (!sel.isNullOrEmpty()) ic.commitText("", 1) else {
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                }
                autoCapitalize()
                updateSuggestions()
            }
            KeyboardView.T.ENTER -> {
                val typedE = currentWord(ic)
                val knownE = PreferenceManager.getDefaultSharedPreferences(this)
                    .getStringSet("personal_words", emptySet()) ?: emptySet()
                if (fixAllowed && typedE.isNotEmpty() && Words.isNewWord(typedE, knownE)) {
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(typedE.length, 0)
                    ic.commitText(markedNewWord(typedE), 1)
                    ic.endBatchEdit()
                    learnWord(typedE)
                }
                lastCorrection = null
                tapLog.clear()
                trackEmail(ic)
                saveEmail()
                enter(ic)
                updateSuggestions()
            }
            KeyboardView.T.SHIFT -> {
                val now = SystemClock.uptimeMillis()
                kb.shiftState = when {
                    kb.shiftState == 2 -> 0
                    now - lastShiftTap < 300 -> 2
                    kb.shiftState == 1 -> 0
                    else -> 1
                }
                lastShiftTap = now
            }
            KeyboardView.T.SYM -> { typedOnNumbers = false; kb.symbols = true }
            KeyboardView.T.ABC -> {
                kb.symbols = false
                autoCapitalize()
            }
            KeyboardView.T.MORE -> kb.symbolPage = 1
            KeyboardView.T.PAGE -> kb.symbolPage = if (kb.symbolPage == 0) 1 else 0
            KeyboardView.T.GLOBE -> switchKeyboard()
            KeyboardView.T.GEAR -> {
                val i = Intent(this, SettingsActivity::class.java)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            }
            KeyboardView.T.SUGG -> applySuggestion(ic, key.label)
            KeyboardView.T.SPACER -> {}
            KeyboardView.T.EMOJIS -> kb.showPanel(panels.emoji(0))
            KeyboardView.T.TAB -> kb.showPanel(panels.emoji(panels.tabIndex(key.label)))
            KeyboardView.T.EMOJI -> {
                ic.commitText(key.label, 1)
                panels.used(key.label)
            }
            KeyboardView.T.CLIPS -> {
                captureClip()
                showClips(0)
            }
            KeyboardView.T.CLIP -> clipAt(key)?.let { ic.commitText(it.text, 1) }
            KeyboardView.T.ACTION -> when (key.label) {
                "◀" -> showClips(page - 1)
                "▶" -> showClips(page + 1)
                "🕘 Recent", "📌 Pinned" -> {}   // section labels
                "Emoji" -> showEmoji()
                "Resize keyboard" -> open(ResizeActivity::class.java)
                "Themes" -> open(ThemeActivity::class.java)
                else -> {
                    panels.clearUnpinned()
                    showClips(0)
                }
            }
            KeyboardView.T.MIC -> voiceInput()
            KeyboardView.T.GIF -> showGif()
            KeyboardView.T.GRID -> kb.showPanel(listOf("Emoji", "Resize keyboard", "Themes").map {
                listOf(KeyboardView.Key(it, KeyboardView.T.ACTION))
            } + listOf(listOf(KeyboardView.Key("ABC", KeyboardView.T.ABC))))
        }
    }

    /** The word with a red "misspelled" underline, shown for words the keyboard has not seen before. */
    private fun markedNewWord(word: String): CharSequence {
        val s = SpannableString(word)
        try {
            s.setSpan(
                SuggestionSpan(this, arrayOf<String>(), SuggestionSpan.FLAG_MISSPELLED),
                0, word.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        } catch (_: Throwable) {
        }
        return s
    }

    /** Saves a new word on this device only (never sent anywhere), so it can be suggested and used for correction. */
    private fun learnWord(word: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val learned = (prefs.getStringSet("personal_words", emptySet()) ?: emptySet()).toMutableSet()
        if (learned.size >= 5000) return
        if (learned.add(word.lowercase(java.util.Locale.ROOT))) {
            prefs.edit().putStringSet("personal_words", learned).apply()
        }
    }

    /** Space-bar slide (like Gboard): move the cursor left or right by [steps] characters. */
    override fun onCursorMove(steps: Int) {
        val ic = currentInputConnection ?: return
        lastCorrection = null
        val code = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        ic.beginBatchEdit()
        repeat(kotlin.math.abs(steps).coerceAtMost(12)) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
        ic.endBatchEdit()
        updateSuggestions()
    }

    private fun currentWord(ic: InputConnection): String {
        val before = ic.getTextBeforeCursor(32, 0)?.toString() ?: ""
        return before.takeLastWhile { it.isLetter() || it == '\'' }
    }

    private fun applySuggestion(ic: InputConnection, word: String) {
        if (word.isEmpty()) return
        lastCorrection = null
        val cur = currentWord(ic)
        if (EmojiWords.isEmoji(word)) {
            // Keep the typed word and put the emoji after it.
            ic.commitText(if (cur.isEmpty()) word else " $word", 1)
            panels.used(word)
            tapLog.clear()
            updateSuggestions()
            return
        }
        if ('@' in word) {
            val token = currentToken(ic)
            ic.beginBatchEdit()
            if (token.isNotEmpty()) ic.deleteSurroundingText(token.length, 0)
            ic.commitText(word, 1)
            ic.endBatchEdit()
            updateSuggestions()
            return
        }
        if (numpadOn && word.all { it.isDigit() }) {
            ic.commitText(word, 1)
            updateSuggestions()
            return
        }
        if (learnOn && suggestAllowed) {
            val b = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""
            model.learn(AutoCorrect.contextFrom(b, cur.length).prev, word.lowercase(java.util.Locale.ROOT))
        }
        tapLog.clear()
        if (word.equals(cur, ignoreCase = true)) {
            model.reject(cur.lowercase(java.util.Locale.ROOT))   // picked the typed spelling over a correction
            val prefs = PreferenceManager.getDefaultSharedPreferences(this)
            val learned = (prefs.getStringSet("personal_words", emptySet()) ?: emptySet()).toMutableSet()
            learned.add(cur)
            prefs.edit().putStringSet("personal_words", learned).apply()
        }
        ic.beginBatchEdit()
        if (cur.isNotEmpty()) ic.deleteSurroundingText(cur.length, 0)
        ic.commitText("$word ", 1)
        ic.endBatchEdit()
        autoCapitalize()
        updateSuggestions()
    }

    private var lastDiagAt = 0L

    /** Short on-screen note that says why the suggestion strip is empty (switch off in Settings > Diagnostics). */
    private fun diag(msg: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        if (!prefs.getBoolean("diag", true)) return
        val now = SystemClock.uptimeMillis()
        if (now - lastDiagAt < 6000) return
        lastDiagAt = now
        try { Toast.makeText(this, "GlassKeys: $msg", Toast.LENGTH_LONG).show() } catch (_: Throwable) { }
    }

    private fun updateSuggestions() {
        if (!::kb.isInitialized) return
        try {
            computeSuggestions()
        } catch (e: Throwable) {
            kb.setSuggestions(emptyList())
            diag("suggestion error: ${e.javaClass.simpleName} ${e.message?.take(80) ?: ""}")
        }
    }

    private fun computeSuggestions() {
        if (!suggestOn) {
            kb.setSuggestions(emptyList())
            diag("the Suggestions switch is OFF in Settings")
            return
        }
        if (numpadOn && kb.symbols) {
            kb.setSuggestions(listOfNotNull(copiedCode()))
            return
        }
        if (!kb.symbols && !secretField) {
            val ic = currentInputConnection
            val token = if (ic == null) "" else currentToken(ic)
            // In an e-mail box offer the saved address at once; elsewhere after two matching letters.
            if (emailField || token.length >= 2) {
                val match = emails().firstOrNull { it.startsWith(token, ignoreCase = true) && !it.equals(token, ignoreCase = true) }
                if (match != null) {
                    kb.setSuggestions(listOf(match))
                    return
                }
            }
            if (emailField) {
                kb.setSuggestions(emptyList())
                return
            }
        }
        if (!suggestAllowed || kb.symbols) {
            kb.setSuggestions(emptyList())
            if (!kb.symbols) diag("this text field blocks suggestions (type 0x" +
                Integer.toHexString(currentInputEditorInfo?.inputType ?: 0) + ")")
            return
        }
        val ic = currentInputConnection
        if (ic == null) {
            kb.setSuggestions(emptyList())
            return
        }
        val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""
        val word = before.takeLastWhile { it.isLetter() || it == '\'' }
        val personal = PreferenceManager.getDefaultSharedPreferences(this)
            .getStringSet("personal_words", emptySet()) ?: emptySet()
        val ctx = AutoCorrect.contextFrom(before, word.length)
        if (word.isEmpty()) {
            // Right after a space: predict the next word, like Gboard.
            // After a sentence end (". ") it offers sentence starters; an empty box keeps the tool buttons.
            val atStart = ctx.sentenceStart && before.endsWith(" ")
            val next = if (nextWordOn && before.endsWith(" ") && (ctx.prev != null || atStart))
                AutoCorrect.nextWords(ctx.prev, model, atStart) else emptyList()
            val last = if (before.endsWith(" ")) before.dropLast(1).takeLastWhile { it.isLetter() } else ""
            kb.setSuggestions(withEmoji(next, last))
            return
        }
        val list = Words.suggestions(word, personal, ctx, tapLog.forWord(word), model, acLevel, autoCorrectEnabled)
        if (list.isEmpty() && EmojiWords.of(word) == null) diag("no suggestion found for \"$word\"")
        kb.setSuggestions(withEmoji(list, word))
    }

    /** Puts the matching emoji, if any, in the right-hand slot. */
    private fun withEmoji(list: List<String>, word: String): List<String> {
        val emoji = EmojiWords.of(word) ?: return list
        val out = list.take(2).toMutableList()
        while (out.size < 2) out.add("")
        out.add(emoji)
        return out
    }

    // ---------- number pad, one-time codes, saved e-mail addresses ----------

    private var numpadOn = false
    private var emailField = false
    private var secretField = false
    private var pendingEmail: String? = null

    /** A 4-8 digit code on the clipboard, offered only while the field is still empty. */
    private fun copiedCode(): String? {
        if (!currentInputConnection?.getTextBeforeCursor(1, 0).isNullOrEmpty()) return null
        val clip = clipboard.primaryClip ?: return null
        if (clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return null
        if (clip.itemCount == 0) return null
        val text = clip.getItemAt(0).text?.toString()?.trim() ?: return null
        return text.takeIf { it.matches(Regex("[0-9]{4,8}")) }
    }

    private fun currentToken(ic: InputConnection): String =
        (ic.getTextBeforeCursor(80, 0)?.toString() ?: "").takeLastWhile { !it.isWhitespace() }

    private fun trackEmail(ic: InputConnection) {
        if (secretField) return
        val token = currentToken(ic)
        pendingEmail = token.takeIf { it.matches(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}")) }
    }

    private fun emails(): List<String> =
        (PreferenceManager.getDefaultSharedPreferences(this).getString("emails", "") ?: "")
            .split("\n").filter { it.isNotEmpty() }

    /** Saved on this device only, newest first. */
    private fun saveEmail() {
        val e = pendingEmail ?: return
        pendingEmail = null
        if (!learnOn) return
        val list = (listOf(e) + emails().filter { !it.equals(e, ignoreCase = true) }).take(5)
        PreferenceManager.getDefaultSharedPreferences(this).edit().putString("emails", list.joinToString("\n")).apply()
    }

    private fun enter(ic: InputConnection) {
        val ei = currentInputEditorInfo
        val opts = ei?.imeOptions ?: 0
        val action = opts and EditorInfo.IME_MASK_ACTION
        if (opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION == 0 &&
            action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun switchKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        if (Build.VERSION.SDK_INT >= 28) {
            if (!switchToNextInputMethod(false)) imm.showInputMethodPicker()
        } else {
            imm.showInputMethodPicker()
        }
    }

    private fun autoCapitalize() {
        if (!autoCap || kb.symbols || kb.shiftState == 2) return
        val ei = currentInputEditorInfo ?: return
        if (ei.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_NULL) return
        val caps = currentInputConnection?.getCursorCapsMode(ei.inputType) ?: 0
        kb.shiftState = if (caps != 0) 1 else 0
    }
}
