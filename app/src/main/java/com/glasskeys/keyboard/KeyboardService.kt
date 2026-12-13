package com.glasskeys.keyboard

import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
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
    private var lastShiftTap = 0L
    private var appliedWindow = ""
    private var lastBlur = false

    private fun blurEnabled(): Boolean = try {
        Build.VERSION.SDK_INT >= 31 &&
            (getSystemService(WINDOW_SERVICE) as WindowManager).isCrossWindowBlurEnabled
    } catch (_: Throwable) {
        false
    }

    override fun onCreateInputView(): View {
        kb = KeyboardView(this)
        appliedWindow = "" // new view/window: window glass must be applied again
        kb.listener = this
        kb.reload()
        return kb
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
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        autoCap = prefs.getBoolean("autocap", true)
        suggestOn = prefs.getBoolean("suggest", true)
        kb.reload()
        applyWindowGlass()

        val inputType = info?.inputType ?: 0
        val cls = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        kb.symbols = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
        kb.shiftState = 0

        suggestAllowed = cls == InputType.TYPE_CLASS_TEXT &&
            (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0 &&
            variation != InputType.TYPE_TEXT_VARIATION_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS &&
            variation != InputType.TYPE_TEXT_VARIATION_URI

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

    override fun onKey(key: KeyboardView.Key, text: String) {
        val ic = currentInputConnection ?: return
        when (key.type) {
            KeyboardView.T.CHAR -> {
                ic.commitText(text, 1)
                if (kb.shiftState == 1) kb.shiftState = 0
                autoCapitalize()
                updateSuggestions()
            }
            KeyboardView.T.SPACE -> {
                ic.commitText(" ", 1)
                autoCapitalize()
                updateSuggestions()
            }
            KeyboardView.T.DEL -> {
                val sel = ic.getSelectedText(0)
                if (!sel.isNullOrEmpty()) ic.commitText("", 1) else ic.deleteSurroundingText(1, 0)
                autoCapitalize()
                updateSuggestions()
            }
            KeyboardView.T.ENTER -> {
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
            KeyboardView.T.SYM -> kb.symbols = true
            KeyboardView.T.ABC -> {
                kb.symbols = false
                autoCapitalize()
            }
            KeyboardView.T.GLOBE -> switchKeyboard()
            KeyboardView.T.GEAR -> {
                val i = Intent(this, SettingsActivity::class.java)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            }
            KeyboardView.T.SUGG -> applySuggestion(ic, key.label)
            KeyboardView.T.SPACER -> {}
        }
    }

    private fun currentWord(ic: InputConnection): String {
        val before = ic.getTextBeforeCursor(32, 0)?.toString() ?: ""
        return before.takeLastWhile { it.isLetter() || it == '\'' }
    }

    private fun applySuggestion(ic: InputConnection, word: String) {
        if (word.isEmpty()) return
        val cur = currentWord(ic)
        ic.beginBatchEdit()
        if (cur.isNotEmpty()) ic.deleteSurroundingText(cur.length, 0)
        ic.commitText("$word ", 1)
        ic.endBatchEdit()
        autoCapitalize()
        updateSuggestions()
    }

    private fun updateSuggestions() {
        if (!::kb.isInitialized) return
        if (!suggestOn || !suggestAllowed || kb.symbols) {
            kb.setSuggestions(emptyList())
            return
        }
        val ic = currentInputConnection
        if (ic == null) {
            kb.setSuggestions(emptyList())
            return
        }
        kb.setSuggestions(Words.suggest(currentWord(ic)))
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
