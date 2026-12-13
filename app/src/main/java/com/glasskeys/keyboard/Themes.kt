package com.glasskeys.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import java.io.File
import kotlin.math.max

fun withAlpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

class Palette(
    val bg: Int,            // container colour (alpha applied separately)
    val alphaBlur: Int,     // container alpha when real blur is active
    val alphaNoBlur: Int,   // container alpha when blur is unavailable (darker = more readable)
    val keyTop: Int,
    val keyBottom: Int,
    val spTop: Int,
    val spBottom: Int,
    val borderTop: Int,
    val borderBottom: Int,
    val text: Int,
    val accent: Int,
    val accent2: Int,
    val onAccent: Int,
    val shadow: Int,
    val sheen: Int,
    val popup: Int,
    val light: Boolean
)

object Themes {
    private fun h(v: Long): Int = v.toInt()

    private fun isNight(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    fun palette(ctx: Context, name: String): Palette = when (name) {
        "dark" -> solidDark()
        "light" -> solidLight()
        "dynamic" -> if (Build.VERSION.SDK_INT >= 31) dynamic(ctx) else glassDark()
        else -> glassDark() // "glass" and "image"
    }

    /** Default: deep charcoal glass, violet accent, cyan edge reflections. */
    private fun glassDark() = Palette(
        bg = h(0xFF0E1016), alphaBlur = 0xB8, alphaNoBlur = 0xEA,
        keyTop = h(0x40FFFFFF), keyBottom = h(0x14FFFFFF),
        spTop = h(0x48A99BFF), spBottom = h(0x16A99BFF),
        borderTop = h(0xA0FFFFFF), borderBottom = h(0x6058D6E6),
        text = h(0xFFECEEF8), accent = h(0xFF8E7CFF), accent2 = h(0xFF58D6E6),
        onAccent = Color.WHITE, shadow = h(0x66000000), sheen = h(0x18FFFFFF),
        popup = h(0xF01E2130), light = false
    )

    private fun solidDark() = Palette(
        bg = h(0xFF1B1C22), alphaBlur = 255, alphaNoBlur = 255,
        keyTop = h(0xFF42434C), keyBottom = h(0xFF383941),
        spTop = h(0xFF30313A), spBottom = h(0xFF292A31),
        borderTop = h(0x40FFFFFF), borderBottom = h(0x10FFFFFF),
        text = h(0xFFF2F3FA), accent = h(0xFF8E7CFF), accent2 = h(0xFF58D6E6),
        onAccent = Color.WHITE, shadow = h(0x66000000), sheen = h(0x10FFFFFF),
        popup = h(0xFF4A4B55), light = false
    )

    private fun solidLight() = Palette(
        bg = h(0xFFD3D6DD), alphaBlur = 255, alphaNoBlur = 255,
        keyTop = h(0xFFFFFFFF), keyBottom = h(0xFFF0F1F5),
        spTop = h(0xFFBFC4CE), spBottom = h(0xFFB1B7C2),
        borderTop = h(0xFFFFFFFF), borderBottom = h(0x22000000),
        text = h(0xFF1B1B21), accent = h(0xFF6C5CE7), accent2 = h(0xFF2BB5C4),
        onAccent = Color.WHITE, shadow = h(0x33000000), sheen = h(0x66FFFFFF),
        popup = Color.WHITE, light = true
    )

    /** Android 12+ Monet colours from the wallpaper; follows the system light/dark mode. */
    private fun dynamic(ctx: Context): Palette {
        return try {
            if (isNight(ctx)) {
                val acc = ctx.getColor(android.R.color.system_accent1_200)
                val acc2 = ctx.getColor(android.R.color.system_accent3_200)
                val bg = ctx.getColor(android.R.color.system_neutral1_900)
                val txt = ctx.getColor(android.R.color.system_neutral1_50)
                Palette(
                    bg = bg, alphaBlur = 0xB8, alphaNoBlur = 0xEA,
                    keyTop = h(0x40FFFFFF), keyBottom = h(0x14FFFFFF),
                    spTop = withAlpha(acc, 0x58), spBottom = withAlpha(acc, 0x1C),
                    borderTop = h(0xA0FFFFFF), borderBottom = withAlpha(acc2, 0x70),
                    text = txt, accent = acc, accent2 = acc2,
                    onAccent = ctx.getColor(android.R.color.system_accent1_900),
                    shadow = h(0x66000000), sheen = h(0x18FFFFFF),
                    popup = withAlpha(bg, 0xF0), light = false
                )
            } else {
                val acc = ctx.getColor(android.R.color.system_accent1_600)
                val acc2 = ctx.getColor(android.R.color.system_accent3_400)
                val bg = ctx.getColor(android.R.color.system_neutral1_50)
                val txt = ctx.getColor(android.R.color.system_neutral1_900)
                Palette(
                    bg = bg, alphaBlur = 0xB0, alphaNoBlur = 0xEA,
                    keyTop = h(0xEEFFFFFF), keyBottom = h(0xA0FFFFFF),
                    spTop = withAlpha(acc, 0x48), spBottom = withAlpha(acc, 0x1A),
                    borderTop = Color.WHITE, borderBottom = h(0x30000000),
                    text = txt, accent = acc, accent2 = acc2,
                    onAccent = Color.WHITE,
                    shadow = h(0x30000000), sheen = h(0x66FFFFFF),
                    popup = Color.WHITE, light = true
                )
            }
        } catch (e: Throwable) {
            glassDark()
        }
    }

    fun bgFile(ctx: Context) = File(ctx.filesDir, "bg.jpg")

    /** Copies the chosen photo into app storage, downscaled so it stays light. */
    fun saveBackground(ctx: Context, uri: Uri): Boolean {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var s = 1
            while (max(bounds.outWidth, bounds.outHeight) / s > 1440) s *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = s }
            val bmp = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return false
            bgFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        } catch (e: Exception) {
            false
        }
    }
}
