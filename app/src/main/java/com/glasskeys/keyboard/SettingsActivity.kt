package com.glasskeys.keyboard

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat

class SettingsActivity : AppCompatActivity() {
    private var shownTheme = ""

    override fun onResume() {
        super.onResume()
        CrashLog.showIfAny(this)
        if (shownTheme != ThemeStore.selectedId(this)) applyColors()
    }

    private fun applyColors() {
        shownTheme = ThemeStore.selectedId(this)
        Ui.applyTheme(this)
        window.setBackgroundDrawable(Ui.background())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.container, SettingsFragment())
                .commit()
        }
    }
}

class SettingsFragment : PreferenceFragmentCompat() {
    private var foundUpdate: Updater.Info? = null

    private fun applyUpdateResult(info: Updater.Info?, ok: Boolean) {
        if (!isAdded) return
        val p = findPreference<Preference>("update") ?: return
        if (info != null && info.code > Updater.installedCode(requireContext())) {
            foundUpdate = info
            p.title = "Update available: " + info.name
            p.summary = (if (info.notes.isNotBlank()) info.notes + "\n" else "") + "Tap to download"
            showUpdateDialog(info)
        } else {
            foundUpdate = null
            p.title = "Check for updates"
            p.summary = if (ok) "You are on the latest version" else "Could not check. Tap to try again"
        }
    }

    private var promptedCode = 0

    /** Pops up once per screen visit, so a new release is visible without scrolling to Updates. */
    private fun showUpdateDialog(info: Updater.Info) {
        if (promptedCode == info.code || !Updater.isPending(requireContext(), info)) return
        promptedCode = info.code
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Update available: " + info.name)
            .setMessage(info.notes)
            .setPositiveButton("Update") { _, _ -> Updater.open(requireContext(), info) }
            .setNegativeButton("Later", null)
            .show()
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings, rootKey)

        findPreference<Preference>("enable")?.setOnPreferenceClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            true
        }
        findPreference<Preference>("select")?.setOnPreferenceClickListener {
            val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
            true
        }
        findPreference<Preference>("resize")?.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), ResizeActivity::class.java))
            true
        }
        findPreference<Preference>("about")?.summary = aboutText()
        findPreference<Preference>("update")?.setOnPreferenceClickListener { pref ->
            val f = foundUpdate
            if (f != null) {
                Updater.open(requireContext(), f)
            } else {
                pref.summary = "Checking..."
                Updater.check(requireContext(), true) { info, ok -> applyUpdateResult(info, ok) }
            }
            true
        }
        findPreference<Preference>("clear_learned")?.setOnPreferenceClickListener { pref ->
            val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(requireContext())
            prefs.edit().remove("ac_model").remove("personal_words").remove("emails").apply()
            pref.summary = "Cleared. The keyboard starts learning again from now"
            true
        }
        findPreference<Preference>("themes")?.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), ThemeActivity::class.java))
            true
        }
    }

    override fun onResume() {
        super.onResume()
        val ctx = requireContext()
        findPreference<Preference>("themes")?.summary =
            "Current: " + Themes.displayName(ctx, ThemeStore.selectedId(ctx))
        Updater.check(ctx, true) { info, ok -> applyUpdateResult(info, ok) }
    }

    private fun aboutText(): String {
        val v = try {
            requireContext().packageManager
                .getPackageInfo(requireContext().packageName, 0).versionName ?: "2.9"
        } catch (e: Exception) {
            "2.9"
        }
        // Self-test of the suggestion engine, so a broken build shows up here instead of silently.
        val engine = try {
            "Suggestion test: recommend -> " + AutoCorrect.suggest("recommend").joinToString(", ") +
                " | after \"thank\" -> " + AutoCorrect.nextWords("thank").joinToString(", ")
        } catch (e: Throwable) {
            "Suggestion test FAILED: ${e.javaClass.simpleName} ${e.message?.take(80) ?: ""}"
        }
        return "Version $v\nAuthor: 『ＳＨ４Ｄ』\n$engine"
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setDivider(ColorDrawable(Color.TRANSPARENT))
        setDividerHeight(0)
        listView.setBackgroundColor(Color.TRANSPARENT)
    }
}
