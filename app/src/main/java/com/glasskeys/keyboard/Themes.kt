package com.glasskeys.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.core.graphics.ColorUtils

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

/** A colour preset shown in the gallery's scrollable palette. */
class Preset(val id: String, val name: String, val bg: Int, val accent: Int, val accent2: Int, val light: Boolean)

/** Everything the keyboard, previews and thumbnails need to draw one theme. */
class ResolvedTheme(
    val id: String,
    val name: String,
    val palette: Palette,
    /** True when the window may use real background blur (glass themes only). */
    val glassy: Boolean,
    /** Non-null for photo themes. */
    val custom: CustomTheme?,
    val keyShape: String,
    val frostedSpace: Boolean
)

object Themes {
    private fun h(v: Long): Int = v.toInt()

    private fun isNight(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    const val DYNAMIC = "dynamic"
    const val AUTO = "auto"
    const val DEFAULT = "default"
    const val DEFAULT_DARK = "default_dark"

    val presets: List<Preset> = listOf(
        Preset("p_light", "Light neutral", h(0xFFD9DCE3), h(0xFF6C5CE7), h(0xFF2BB5C4), true),
        Preset("p_charcoal", "Dark charcoal", h(0xFF1F2024), h(0xFF8E7CFF), h(0xFF58D6E6), false),
        Preset("p_white", "White", h(0xFFFFFFFF), h(0xFF4F7CFF), h(0xFF8FB0FF), true),
        Preset("p_teal", "Dark teal", h(0xFF0A2A2D), h(0xFF3DDBC9), h(0xFF7AE7F5), false),
        Preset("p_red", "Red", h(0xFF3A0C12), h(0xFFFF5468), h(0xFFFF9AA8), false),
        Preset("p_green", "Green", h(0xFF0F2A17), h(0xFF4ADE80), h(0xFFA3F0BE), false),
        Preset("p_blue", "Blue", h(0xFF0D1F3F), h(0xFF5B9BFF), h(0xFF9CC4FF), false),
        Preset("p_cyan", "Cyan", h(0xFF062B33), h(0xFF22D3EE), h(0xFF8DEBFA), false),
        Preset("p_burgundy", "Burgundy", h(0xFF2A0A16), h(0xFFFF8FA9), h(0xFFC77DFF), false),
        Preset("p_rose", "Rose", h(0xFFF6D9E1), h(0xFFE0456B), h(0xFFFF8FA9), true),
        Preset("p_violet", "Violet", h(0xFF1E1240), h(0xFFB197FF), h(0xFFE0A8FF), false),
        Preset("p_midnight", "Midnight", h(0xFF0A0B1A), h(0xFF7C83FF), h(0xFF58D6E6), false),
        Preset("p_slate", "Slate", h(0xFF2B3340), h(0xFF9FB4D6), h(0xFFD6E2F5), false),
        Preset("p_amber", "Amber", h(0xFF2E1E08), h(0xFFFFB347), h(0xFFFFD98A), false),
        Preset("p_orange", "Orange", h(0xFF35160A), h(0xFFFF7A3D), h(0xFFFFB38A), false),
        Preset("p_mint", "Mint", h(0xFFDDF5EA), h(0xFF1FA67A), h(0xFF58D6B0), true)
    )

    fun preset(id: String): Preset? = presets.firstOrNull { it.id == id }

    fun displayName(ctx: Context, id: String): String = when (id) {
        DYNAMIC -> "Dynamic Color"
        AUTO -> "System Auto"
        DEFAULT -> "Default"
        DEFAULT_DARK -> "Default Dark"
        else -> preset(id)?.name ?: ThemeStore.getCustom(ctx, id)?.name ?: "Default Dark"
    }

    /** Resolves a theme id (built-in, preset or custom) into everything needed to draw it. */
    fun resolve(ctx: Context, id: String = ThemeStore.selectedId(ctx)): ResolvedTheme {
        val shape = ThemeStore.keyShape(ctx)
        val frost = ThemeStore.frostedSpace(ctx)
        val custom = if (id.startsWith("c_")) ThemeStore.getCustom(ctx, id) else null
        if (custom != null) return resolveCustom(ctx, custom)
        val p = preset(id)
        return when {
            p != null -> ResolvedTheme(id, p.name, presetPalette(p), false, null, shape, frost)
            id == DYNAMIC -> ResolvedTheme(
                id, "Dynamic Color",
                if (Build.VERSION.SDK_INT >= 31) dynamic(ctx) else glassDark(), true, null, shape, frost
            )
            id == AUTO -> ResolvedTheme(
                id, "System Auto", if (isNight(ctx)) glassDark() else glassLight(), true, null, shape, frost
            )
            id == DEFAULT -> ResolvedTheme(id, "Default", glassLight(), true, null, shape, frost)
            else -> ResolvedTheme(DEFAULT_DARK, "Default Dark", glassDark(), true, null, shape, frost)
        }
    }

    /** Photo themes take their colours from the picture; dark glass keeps labels readable. */
    fun resolveCustom(ctx: Context, t: CustomTheme): ResolvedTheme =
        ResolvedTheme(
            t.id, t.name, fromPhoto(ctx, t), false, t,
            ThemeStore.keyShape(ctx), ThemeStore.frostedSpace(ctx)
        )

    /** Monet-style palette seeded by the photo's most colourful hue (all Android versions). */
    private fun fromPhoto(ctx: Context, t: CustomTheme): Palette {
        val img = ThemeStore.loadImage(ctx, t, 128) ?: return glassDark()
        val b = img.bitmap
        val weight = FloatArray(24)
        val hsl = FloatArray(3)
        val step = maxOf(1, maxOf(b.width, b.height) / 48)
        for (y in 0 until b.height step step) for (x in 0 until b.width step step) {
            ColorUtils.colorToHSL(b.getPixel(x, y), hsl)
            if (hsl[2] in 0.12f..0.9f && hsl[1] > 0.15f) weight[(hsl[0] / 15f).toInt() % 24] += hsl[1]
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: 0
        if (weight[best] == 0f) return glassDark()
        val hue = best * 15f + 7.5f
        fun tone(dh: Float, s: Float, l: Float) =
            ColorUtils.HSLToColor(floatArrayOf((hue + dh) % 360f, s, l))
        val acc = tone(0f, 0.75f, 0.76f)
        val acc2 = tone(60f, 0.6f, 0.76f)
        val tint = tone(0f, 0.5f, 0.85f)
        return Palette(
            bg = tone(0f, 0.25f, 0.1f), alphaBlur = 0xB8, alphaNoBlur = 0xEA,
            keyTop = withAlpha(tint, 0x55), keyBottom = withAlpha(tint, 0x28),
            spTop = withAlpha(acc, 0x80), spBottom = withAlpha(acc, 0x40),
            borderTop = withAlpha(tint, 0xB0), borderBottom = withAlpha(acc2, 0x70),
            text = Color.WHITE, accent = acc, accent2 = acc2,
            onAccent = tone(0f, 0.5f, 0.12f), shadow = h(0x66000000), sheen = h(0x18FFFFFF),
            popup = tone(0f, 0.3f, 0.18f), light = false
        )
    }

    /** Opaque coloured container with glass keycaps tinted by the preset's accent. */
    private fun presetPalette(p: Preset): Palette {
        return if (p.light) Palette(
            bg = p.bg, alphaBlur = 255, alphaNoBlur = 255,
            keyTop = h(0xF2FFFFFF), keyBottom = h(0xB8FFFFFF),
            spTop = withAlpha(p.accent, 0x50), spBottom = withAlpha(p.accent, 0x22),
            borderTop = Color.WHITE, borderBottom = h(0x30000000),
            text = h(0xFF1B1B21), accent = p.accent, accent2 = p.accent2,
            onAccent = Color.WHITE, shadow = h(0x30000000), sheen = h(0x66FFFFFF),
            popup = Color.WHITE, light = true
        ) else Palette(
            bg = p.bg, alphaBlur = 255, alphaNoBlur = 255,
            keyTop = h(0x38FFFFFF), keyBottom = h(0x12FFFFFF),
            spTop = withAlpha(p.accent, 0x66), spBottom = withAlpha(p.accent, 0x22),
            borderTop = h(0xA0FFFFFF), borderBottom = withAlpha(p.accent2, 0x70),
            text = h(0xFFF4F5FA), accent = p.accent, accent2 = p.accent2,
            onAccent = if (ColorUtils.calculateLuminance(p.accent) > 0.5) h(0xFF1B1B21) else Color.WHITE,
            shadow = h(0x66000000), sheen = h(0x18FFFFFF),
            popup = withAlpha(ColorUtils.blendARGB(p.bg, Color.WHITE, 0.12f), 0xF5), light = false
        )
    }

    /** "Default": light frosted glass. */
    private fun glassLight() = Palette(
        bg = h(0xFFE6E8F0), alphaBlur = 0xB8, alphaNoBlur = 0xF0,
        keyTop = h(0xE6FFFFFF), keyBottom = h(0x80FFFFFF),
        spTop = h(0x586C5CE7), spBottom = h(0x226C5CE7),
        borderTop = Color.WHITE, borderBottom = h(0x30000000),
        text = h(0xFF1B1B21), accent = h(0xFF6C5CE7), accent2 = h(0xFF2BB5C4),
        onAccent = Color.WHITE, shadow = h(0x30000000), sheen = h(0x66FFFFFF),
        popup = Color.WHITE, light = true
    )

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

    /** Android 12+ Monet colours from the wallpaper; follows the system light/dark mode. */
    private fun dynamic(ctx: Context): Palette {
        return try {
            if (isNight(ctx)) {
                val acc = ctx.getColor(android.R.color.system_accent1_200)
                val tint = ctx.getColor(android.R.color.system_accent2_200)
                val acc2 = ctx.getColor(android.R.color.system_accent3_200)
                val bg = ctx.getColor(android.R.color.system_neutral1_900)
                val txt = ctx.getColor(android.R.color.system_neutral1_50)
                Palette(
                    bg = bg, alphaBlur = 0xB8, alphaNoBlur = 0xEA,
                    keyTop = withAlpha(tint, 0x48), keyBottom = withAlpha(tint, 0x20),
                    spTop = withAlpha(acc, 0x58), spBottom = withAlpha(acc, 0x1C),
                    borderTop = h(0xA0FFFFFF), borderBottom = withAlpha(acc2, 0x70),
                    text = txt, accent = acc, accent2 = acc2,
                    onAccent = ctx.getColor(android.R.color.system_accent1_900),
                    shadow = h(0x66000000), sheen = h(0x18FFFFFF),
                    popup = withAlpha(bg, 0xF0), light = false
                )
            } else {
                val acc = ctx.getColor(android.R.color.system_accent1_600)
                val tint = ctx.getColor(android.R.color.system_accent2_50)
                val acc2 = ctx.getColor(android.R.color.system_accent3_400)
                val bg = ctx.getColor(android.R.color.system_neutral1_50)
                val txt = ctx.getColor(android.R.color.system_neutral1_900)
                Palette(
                    bg = bg, alphaBlur = 0xB0, alphaNoBlur = 0xEA,
                    keyTop = withAlpha(tint, 0xEE), keyBottom = withAlpha(tint, 0xB0),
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
}
