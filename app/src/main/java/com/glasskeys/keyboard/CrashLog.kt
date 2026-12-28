package com.glasskeys.keyboard

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import java.io.File

/** Keeps the last crash on the device and offers to copy it. Nothing is sent anywhere. */
class GlassApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { CrashLog.file(this).writeText(e.stackTraceToString().take(6000)) } catch (_: Throwable) { }
            next?.uncaughtException(t, e)
        }
    }
}

object CrashLog {
    fun file(ctx: Context) = File(ctx.filesDir, "last_crash.txt")

    fun showIfAny(a: Activity) {
        val report = StringBuilder()
        val f = file(a)
        if (f.exists()) report.append(f.readText())
        // Native crashes and low-memory kills never reach the Java handler.
        if (Build.VERSION.SDK_INT >= 30) {
            val am = a.getSystemService(ActivityManager::class.java)
            val x = am.getHistoricalProcessExitReasons(a.packageName, 0, 1).firstOrNull()
            val prefs = a.getSharedPreferences("crashlog", Context.MODE_PRIVATE)
            val bad = listOf(
                ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE,
                ApplicationExitInfo.REASON_LOW_MEMORY, ApplicationExitInfo.REASON_ANR,
                ApplicationExitInfo.REASON_SIGNALED
            )
            if (x != null && x.reason in bad && x.timestamp > prefs.getLong("seen", 0L)) {
                prefs.edit().putLong("seen", x.timestamp).apply()
                report.append("\nExit reason=${x.reason} status=${x.status} ${x.description}")
            }
        }
        if (report.isEmpty()) return
        f.delete()
        val text = "Android ${Build.VERSION.SDK_INT}, ${Build.MODEL}\n$report"
        AlertDialog.Builder(a)
            .setTitle("GlassKeys crashed")
            .setMessage(text.take(1500))
            .setPositiveButton("Copy") { _, _ ->
                a.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("crash", text))
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
