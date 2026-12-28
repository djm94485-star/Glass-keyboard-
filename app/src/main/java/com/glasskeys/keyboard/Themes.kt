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

/** A six-step colour ramp (darkest to lightest) with a name. The user sets how vivid it looks (intensity). */
class PalettePreset(val id: String, val name: String, val ramp: IntArray)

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
    const val PIKABOO = "pikaboo"
    const val ASSASSIN = "assassin"
    const val GILDED = "gilded"
    const val IRON_SUIT = "iron_suit"
    const val BUMBLE_BEE = "bumble_bee"
    const val RETROFIRED = "retrofired"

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

    /** The ten colour palettes. Each has an intensity slider (0 = soft and muted, 100 = full colour). */
    val palettes: List<PalettePreset> = listOf(
        PalettePreset("pal_emerald", "Midnight Emerald",
            intArrayOf(h(0xFF071D16), h(0xFF0E3B2E), h(0xFF174D38), h(0xFF2E7D5B), h(0xFF5EBE97), h(0xFFD6F7E8))),
        PalettePreset("pal_coral", "Sunset Coral",
            intArrayOf(h(0xFF351016), h(0xFFA52E36), h(0xFFE25454), h(0xFFFF806A), h(0xFFFFB29D), h(0xFFFFE5DE))),
        PalettePreset("pal_arctic", "Arctic Ice",
            intArrayOf(h(0xFF0B2A3D), h(0xFF104E6F), h(0xFF1E7EA0), h(0xFF4DB6D6), h(0xFFA9E4F7), h(0xFFE6F8FF))),
        PalettePreset("pal_sapphire", "Royal Sapphire",
            intArrayOf(h(0xFF091747), h(0xFF0D2C8E), h(0xFF1746A2), h(0xFF3B82F6), h(0xFF7DB2FF), h(0xFFE6F0FF))),
        PalettePreset("pal_gold", "Champagne Gold",
            intArrayOf(h(0xFF2E1A05), h(0xFF5C3311), h(0xFFA66B2E), h(0xFFD1A450), h(0xFFF2D7A4), h(0xFFFFF5E1))),
        PalettePreset("pal_dusty", "Dusty Rose",
            intArrayOf(h(0xFF381A27), h(0xFF6E2D40), h(0xFF98546D), h(0xFFC27C92), h(0xFFE7A9BA), h(0xFFF7E4E9))),
        PalettePreset("pal_lime", "Cyber Lime",
            intArrayOf(h(0xFF0B1405), h(0xFF1F3D0D), h(0xFF4A7C0E), h(0xFF8FD728), h(0xFFC7F45B), h(0xFFEAFED6))),
        PalettePreset("pal_ocean", "Teal Ocean",
            intArrayOf(h(0xFF062C30), h(0xFF0B6B6E), h(0xFF0FA3A8), h(0xFF2ED4C7), h(0xFF82ECE4), h(0xFFD9FAF6))),
        PalettePreset("pal_amethyst", "Amethyst",
            intArrayOf(h(0xFF24103D), h(0xFF4B1E7A), h(0xFF7038A5), h(0xFFA56DE2), h(0xFFD6B6F5), h(0xFFF3E8FF))),
        PalettePreset("pal_copper", "Burnt Copper",
            intArrayOf(h(0xFF3B1F0E), h(0xFF6A2E14), h(0xFFA14E22), h(0xFFD2693C), h(0xFFE8A067), h(0xFFFCE9D8)))
    )

    fun palette(id: String): PalettePreset? = palettes.firstOrNull { it.id == id }

    /** Scales how colourful [c] is (1 = unchanged, 0 = grey). */
    private fun satScale(c: Int, f: Float): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(c, hsl)
        hsl[1] = (hsl[1] * f).coerceIn(0f, 1f)
        return ColorUtils.HSLToColor(hsl) or h(0xFF000000)
    }

    /**
     * Builds a keyboard palette from a colour ramp. [intensity] (0..100) sets how vivid it is: low is a
     * calm, almost neutral dark keyboard, high is full colour with tinted keys and brighter edges.
     */
    private fun palettePalette(p: PalettePreset, intensity: Int): Palette {
        val i = intensity.coerceIn(0, 100) / 100f
        val sf = 0.15f + 0.85f * i
        val c = IntArray(6) { satScale(p.ramp[it], sf) }
        val bg = ColorUtils.blendARGB(c[0], c[1], 0.3f + 0.45f * i)
        val accent = ColorUtils.blendARGB(c[3], c[4], 0.6f)
        val accent2 = c[5]
        val keyTint = ColorUtils.blendARGB(Color.WHITE, c[4], 0.45f * i)
        return Palette(
            bg = bg, alphaBlur = 255, alphaNoBlur = 255,
            keyTop = withAlpha(keyTint, 0x3A), keyBottom = withAlpha(keyTint, 0x14),
            spTop = withAlpha(accent, 0x66), spBottom = withAlpha(accent, 0x22),
            borderTop = withAlpha(ColorUtils.blendARGB(Color.WHITE, c[5], 0.4f * i), 0xA0),
            borderBottom = withAlpha(accent2, 0x70),
            text = ColorUtils.blendARGB(h(0xFFF4F5FA), c[5], 0.35f * i),
            accent = accent, accent2 = accent2,
            onAccent = if (ColorUtils.calculateLuminance(accent) > 0.5) h(0xFF1B1B21) else Color.WHITE,
            shadow = h(0x66000000), sheen = h(0x18FFFFFF),
            popup = withAlpha(ColorUtils.blendARGB(bg, Color.WHITE, 0.12f), 0xF5), light = false
        )
    }

    fun displayName(ctx: Context, id: String): String = when (id) {
        DYNAMIC -> "Dynamic Color"
        AUTO -> "System Auto"
        DEFAULT -> "Default"
        DEFAULT_DARK -> "Default Dark"
        PIKABOO -> "Pikaboo"
        ASSASSIN -> "Assassin"
        GILDED -> "Gilded"
        IRON_SUIT -> "Iron Suit"
        BUMBLE_BEE -> "Bumble Bee"
        RETROFIRED -> "Retrofired"
        else -> preset(id)?.name ?: palette(id)?.name ?: ThemeStore.getCustom(ctx, id)?.name ?: "Default Dark"
    }

    /** Resolves a theme id (built-in, preset or custom) into everything needed to draw it. */
    fun resolve(ctx: Context, id: String = ThemeStore.selectedId(ctx)): ResolvedTheme {
        val shape = ThemeStore.keyShape(ctx)
        val frost = ThemeStore.frostedSpace(ctx)
        val custom = if (id.startsWith("c_")) ThemeStore.getCustom(ctx, id) else null
        if (custom != null) return resolveCustom(ctx, custom)
        val p = preset(id)
        val pal = palette(id)
        return when {
            p != null -> ResolvedTheme(id, p.name, presetPalette(p), false, null, shape, frost)
            pal != null -> ResolvedTheme(
                id, pal.name, palettePalette(pal, ThemeStore.intensity(ctx, id)), false, null, shape, frost
            )
            // no frosted space bar here: it would hide the cat behind it
            id == PIKABOO -> ResolvedTheme(id, "Pikaboo", pikaboo(), false, null, shape, false)
            id == ASSASSIN -> ResolvedTheme(
                id, "Assassin", drawn(0xFF0E1012, 0xFFF2EEE8, 0xFFB3262A, 0xFFA9E6FF, 0xF5151A1C), false, null, shape, false
            )
            id == GILDED -> ResolvedTheme(
                id, "Gilded", drawn(0xFF100F0E, 0xFFE9CE8E, 0xFFC9A45C, 0xFFF3DC9A, 0xF5151310), false, null, shape, false
            )
            id == IRON_SUIT -> ResolvedTheme(
                id, "Iron Suit", drawn(0xFF1C0305, 0xFFFFE3B8, 0xFFD9A04A, 0xFF6FEFFF, 0xF52A0508), false, null, shape, false
            )
            id == BUMBLE_BEE -> ResolvedTheme(
                id, "Bumble Bee", drawn(0xFF141416, 0xFFF4F6FA, 0xFFF2B51D, 0xFF4AA8FF, 0xF51A1608), false, null, shape, false
            )
            id == RETROFIRED -> ResolvedTheme(
                id, "Retrofired", drawn(0xFF0B0A0E, 0xFFF4F1EC, 0xFFE23342, 0xFF2BB8C8, 0xF517151A), false, null, shape, false
            )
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

    /** Dark green with very clear keys, so the cat behind them shows through. */
    /** Base colours of the drawn themes; their keycaps are painted by [ThemeFx]. */
    private fun drawn(bg: Long, text: Long, accent: Long, accent2: Long, popup: Long): Palette {
        fun a(v: Long, alpha: Int) = (v.toInt() and 0x00FFFFFF) or (alpha shl 24)
        return Palette(
            bg = bg.toInt(), alphaBlur = 255, alphaNoBlur = 255,
            keyTop = a(accent, 0x38), keyBottom = a(accent, 0x1C),
            spTop = a(accent, 0x30), spBottom = a(accent, 0x18),
            borderTop = a(accent, 0x70), borderBottom = a(accent, 0x40),
            text = text.toInt(), accent = accent.toInt(), accent2 = accent2.toInt(),
            onAccent = bg.toInt(), shadow = 0x30000000, sheen = 0x08FFFFFF,
            popup = popup.toInt(), light = false
        )
    }

    private fun pikaboo() = Palette(
        bg = h(0xFF1E3A2B), alphaBlur = 255, alphaNoBlur = 255,
        keyTop = h(0x1CFFFFFF), keyBottom = h(0x0CFFFFFF),
        spTop = h(0x228FD7A0), spBottom = h(0x108FD7A0),
        borderTop = h(0x508FD7A0), borderBottom = h(0x308FD7A0),
        text = h(0xFFF1F7F2), accent = h(0xFF8FD7A0), accent2 = h(0xFFC9F2D0),
        onAccent = h(0xFF0E2417), shadow = h(0x18000000), sheen = h(0x08FFFFFF),
        popup = h(0xF5101C16), light = false
    )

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
