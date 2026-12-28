package com.glasskeys.keyboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Tiny update checker. Reads version.json from the GitHub repo and compares its versionCode with
 * the installed one. Nothing typed on the keyboard is ever sent; it is a single plain GET request.
 */
object Updater {
    const val VERSION_URL =
        "https://raw.githubusercontent.com/djm94485-star/Glass-keyboard-/main/version.json"
    const val RELEASES_URL = "https://github.com/djm94485-star/Glass-keyboard-/releases/latest"

    private const val PREFS = "updater"
    // The keyboard asks GitHub whenever it opens, at most this often, so a new release shows up on the
    // keyboard by itself without anyone opening the app.
    private const val CHECK_EVERY_MS = 30L * 60L * 1000L
    private const val RETRY_AFTER_MS = 5L * 60L * 1000L

    data class Info(val code: Int, val name: String, val apkUrl: String, val notes: String)

    private val main = Handler(Looper.getMainLooper())

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun installedCode(ctx: Context): Int = try {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        PackageInfoCompat.getLongVersionCode(pi).toInt()
    } catch (e: Exception) {
        0
    }

    private fun cached(ctx: Context): Info? {
        val p = prefs(ctx)
        val code = p.getInt("code", 0)
        if (code <= 0) return null
        return Info(
            code,
            p.getString("name", "") ?: "",
            p.getString("url", RELEASES_URL) ?: RELEASES_URL,
            p.getString("notes", "") ?: ""
        )
    }

    /** True when [info] is newer than the installed version and the user has not closed it. */
    fun isPending(ctx: Context, info: Info): Boolean =
        info.code > installedCode(ctx) && prefs(ctx).getInt("dismissed", 0) != info.code

    fun dismiss(ctx: Context, info: Info) {
        prefs(ctx).edit().putInt("dismissed", info.code).apply()
    }

    /**
     * Checks for a new version. [done] runs on the main thread with the latest known info and
     * whether the network check worked. Unless [force], the network is hit at most every 12 hours.
     */
    fun check(ctx: Context, force: Boolean, done: (Info?, Boolean) -> Unit) {
        val app = ctx.applicationContext
        val now = System.currentTimeMillis()
        if (!force && now - prefs(app).getLong("last", 0L) < CHECK_EVERY_MS) {
            val c = cached(app)
            main.post { done(c, true) }
            return
        }
        Thread {
            var found: Info? = null
            try {
                // The minute in the URL stops GitHub's 5-minute file cache from hiding a fresh release.
                val conn = URL(VERSION_URL + "?t=" + (System.currentTimeMillis() / 60000L)).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.useCaches = false
                try {
                    if (conn.responseCode == 200) {
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        val j = JSONObject(text)
                        val url = j.getString("apkUrl")
                        if (url.startsWith("https://")) {
                            found = Info(
                                j.getInt("versionCode"),
                                j.optString("versionName"),
                                url,
                                j.optString("changelog")
                            )
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                found = null
            }
            val result = found
            val e = prefs(app).edit()
            if (result != null) {
                e.putLong("last", System.currentTimeMillis())
                e.putInt("code", result.code)
                e.putString("name", result.name)
                e.putString("url", result.apkUrl)
                e.putString("notes", result.notes)
            } else {
                // Offline or GitHub unreachable: try again in 5 minutes, not on every key field.
                e.putLong("last", System.currentTimeMillis() - CHECK_EVERY_MS + RETRY_AFTER_MS)
            }
            e.apply()
            main.post { done(if (result != null) result else cached(app), result != null) }
        }.start()
    }

    /** Opens the APK download in the browser; the user then taps the downloaded file to install. */
    fun open(ctx: Context, info: Info?) {
        val url = info?.apkUrl ?: RELEASES_URL
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // No browser available: nothing sensible to do.
        }
    }
}
