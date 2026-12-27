package com.glasskeys.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.preference.PreferenceManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max

/** A user-made image theme. The photo itself is never modified; only [adjust] is stored. */
class CustomTheme(
    val id: String,
    val name: String,
    /** Changes whenever the theme is saved; used to invalidate cached bitmaps. */
    val stamp: Long,
    val adjust: ImageAdjust
)

/** A decoded background photo plus its average luminance (0..1). */
class LoadedImage(val bitmap: Bitmap, val luma: Float)

/**
 * The single source of truth for themes: which one is selected, every saved custom theme, and the
 * key-style options. Keyboard, gallery, editor and previews all read from here.
 */
object ThemeStore {
    const val DEFAULT_ID = "default_dark"
    const val DRAFT_ID = "draft"

    const val SHAPE_ROUND = "round"
    const val SHAPE_SOFT = "soft"
    const val SHAPE_SQUARE = "square"

    private const val PREFS = "glasskeys_themes"
    private const val K_SELECTED = "selected"
    private const val K_CUSTOM = "custom"
    private const val K_SHAPE = "key_shape"
    private const val K_FROSTED = "frosted_space"
    private const val K_MIGRATED = "migrated_v14"
    private const val MAX_DIM = 1600

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dir(ctx: Context): File =
        File(ctx.applicationContext.filesDir, "themes").also { it.mkdirs() }

    fun imageFile(ctx: Context, id: String) = File(dir(ctx), "$id.jpg")
    fun draftFile(ctx: Context) = imageFile(ctx, DRAFT_ID)
    /** A video theme has this next to its .jpg (the first frame, used for crop and thumbnails). */
    fun videoFile(ctx: Context, id: String) = File(dir(ctx), "$id.mp4")

    private const val MAX_VIDEO_BYTES = 60L * 1024 * 1024

    fun stageVideo(ctx: Context, uri: Uri): Boolean {
        val video = videoFile(ctx, DRAFT_ID)
        val r = android.media.MediaMetadataRetriever()
        return try {
            var total = 0L
            ctx.contentResolver.openInputStream(uri)!!.use { input ->
                video.outputStream().use { out ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= MAX_VIDEO_BYTES)
                        out.write(buf, 0, n)
                    }
                }
            }
            r.setDataSource(video.absolutePath)
            var bmp = firstFrame(r)
            val f = MAX_DIM / max(bmp.width, bmp.height).toFloat()
            if (f < 1f) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true)
            draftFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            synchronized(cache) { cache.keys.removeAll { it.startsWith("$DRAFT_ID:") } }
            true
        } catch (e: Throwable) {
            video.delete()
            false
        } finally {
            r.release()
        }
    }

    /** First frame, decoded small where the OS allows it, so large videos don't exhaust memory. */
    private fun firstFrame(r: android.media.MediaMetadataRetriever): Bitmap {
        val w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val sync = android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        if (android.os.Build.VERSION.SDK_INT >= 27 && w > 0 && h > 0) {
            val f = minOf(1f, 1280f / max(w, h))
            r.getScaledFrameAtTime(0, sync, (w * f).toInt(), (h * f).toInt())?.let { return it }
        }
        return r.getFrameAtTime(0, sync)!!
    }

    // ---------- selection & key style ----------

    fun selectedId(ctx: Context): String {
        migrateOnce(ctx)
        val id = prefs(ctx).getString(K_SELECTED, DEFAULT_ID) ?: DEFAULT_ID
        return if (id.startsWith("c_") && getCustom(ctx, id) == null) DEFAULT_ID else id
    }

    fun setSelected(ctx: Context, id: String) {
        prefs(ctx).edit().putString(K_SELECTED, id).apply()
    }

    fun keyShape(ctx: Context): String = prefs(ctx).getString(K_SHAPE, SHAPE_ROUND) ?: SHAPE_ROUND
    fun setKeyShape(ctx: Context, v: String) = prefs(ctx).edit().putString(K_SHAPE, v).apply()

    /** How vivid a colour palette looks, 0..100. Each palette remembers its own value. */
    const val DEFAULT_INTENSITY = 70
    fun intensity(ctx: Context, id: String): Int = prefs(ctx).getInt("intensity_$id", DEFAULT_INTENSITY)
    fun setIntensity(ctx: Context, id: String, v: Int) =
        prefs(ctx).edit().putInt("intensity_$id", v.coerceIn(0, 100)).apply()

    fun frostedSpace(ctx: Context): Boolean = prefs(ctx).getBoolean(K_FROSTED, true)
    fun setFrostedSpace(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean(K_FROSTED, v).apply()

    // ---------- custom themes ----------

    fun customThemes(ctx: Context): List<CustomTheme> {
        val raw = prefs(ctx).getString(K_CUSTOM, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val id = o.getString("id")
                if (!imageFile(ctx, id).exists()) null
                else CustomTheme(
                    id, o.optString("name", "My theme"), o.optLong("stamp", 0L),
                    ImageAdjust(
                        o.optDouble("cx", 0.5).toFloat(), o.optDouble("cy", 0.5).toFloat(),
                        o.optDouble("zoom", 1.0).toFloat(),
                        o.optInt("brightness", ImageAdjust.DEFAULT_BRIGHTNESS)
                    )
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun getCustom(ctx: Context, id: String): CustomTheme? = customThemes(ctx).firstOrNull { it.id == id }

    private fun writeCustom(ctx: Context, list: List<CustomTheme>) {
        val arr = JSONArray()
        for (t in list) {
            arr.put(JSONObject().apply {
                put("id", t.id); put("name", t.name); put("stamp", t.stamp)
                put("cx", t.adjust.cx.toDouble()); put("cy", t.adjust.cy.toDouble())
                put("zoom", t.adjust.zoom.toDouble()); put("brightness", t.adjust.brightness)
            })
        }
        prefs(ctx).edit().putString(K_CUSTOM, arr.toString()).apply()
    }

    /**
     * Saves a theme. With [id] == null a new theme is created from the staged draft photo (and
     * selected); otherwise the existing theme's framing/brightness is updated in place.
     */
    fun saveCustom(ctx: Context, id: String?, adjust: ImageAdjust): CustomTheme? {
        val list = customThemes(ctx).toMutableList()
        val now = System.currentTimeMillis()
        if (id == null) {
            val draft = draftFile(ctx)
            if (!draft.exists()) return null
            val newId = "c_" + now.toString(36) + (0..999).random().toString(36)
            val target = imageFile(ctx, newId)
            if (!draft.renameTo(target)) {
                draft.copyTo(target, overwrite = true)
                draft.delete()
            }
            val dv = videoFile(ctx, DRAFT_ID)
            if (dv.exists()) dv.renameTo(videoFile(ctx, newId))
            val t = CustomTheme(newId, "My theme ${list.size + 1}", now, adjust)
            list.add(t)
            writeCustom(ctx, list)
            setSelected(ctx, newId)
            return t
        }
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return null
        val t = CustomTheme(id, list[i].name, now, adjust)
        list[i] = t
        writeCustom(ctx, list)
        return t
    }

    fun renameCustom(ctx: Context, id: String, name: String) {
        val list = customThemes(ctx).toMutableList()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        val o = list[i]
        list[i] = CustomTheme(o.id, name.trim().ifEmpty { o.name }.take(24), o.stamp, o.adjust)
        writeCustom(ctx, list)
    }

    fun deleteCustom(ctx: Context, id: String) {
        val list = customThemes(ctx).filter { it.id != id }
        writeCustom(ctx, list)
        imageFile(ctx, id).delete()
        videoFile(ctx, id).delete()
        if (prefs(ctx).getString(K_SELECTED, null) == id) setSelected(ctx, DEFAULT_ID)
        synchronized(cache) { cache.keys.removeAll { it.startsWith("$id:") } }
    }

    // ---------- images ----------

    /**
     * Copies a picked photo into private storage as the editor's draft: EXIF-rotated and
     * downscaled so it stays light. The original in the user's gallery is never touched.
     */
    fun stageImage(ctx: Context, uri: Uri): Boolean {
        videoFile(ctx, DRAFT_ID).delete()
        return try {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
            var s = 1
            while (max(bounds.outWidth, bounds.outHeight) / (s * 2) >= MAX_DIM) s *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = s }
            var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return false
            val orient = try {
                cr.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (e: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }
            val m = Matrix()
            when (orient) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(-90f); m.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(-90f)
            }
            val big = max(bmp.width, bmp.height)
            if (big > MAX_DIM) {
                val f = MAX_DIM / big.toFloat()
                m.postScale(f, f)
            }
            if (!m.isIdentity) {
                val t = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                if (t !== bmp) bmp.recycle()
                bmp = t
            }
            val out = draftFile(ctx)
            out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            synchronized(cache) { cache.keys.removeAll { it.startsWith("$DRAFT_ID:") } }
            true
        } catch (e: Throwable) {
            false
        }
    }

    private val cache = object : LinkedHashMap<String, LoadedImage>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LoadedImage>?) = size > 6
    }

    /** Decodes a theme's photo (at most [maxDim] px on the long side), cached by id + stamp. */
    fun loadImage(ctx: Context, t: CustomTheme, maxDim: Int): LoadedImage? {
        val key = "${t.id}:${t.stamp}:$maxDim"
        synchronized(cache) { cache[key]?.let { return it } }
        val f = imageFile(ctx, t.id)
        if (!f.exists()) return null
        return try {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, b)
            var s = 1
            while (max(b.outWidth, b.outHeight) / (s * 2) >= maxDim) s *= 2
            val bmp = BitmapFactory.decodeFile(
                f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s }
            ) ?: return null
            val li = LoadedImage(bmp, averageLuma(bmp))
            synchronized(cache) { cache[key] = li }
            li
        } catch (e: Throwable) {
            null
        }
    }

    private fun averageLuma(b: Bitmap): Float {
        val small = Bitmap.createScaledBitmap(b, 24, 24, true)
        var sum = 0f
        for (y in 0 until 24) for (x in 0 until 24) {
            val c = small.getPixel(x, y)
            sum += (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
        }
        if (small !== b) small.recycle()
        return sum / (24 * 24)
    }

    /** A CustomTheme view of the staged draft photo (used by the editor for new themes). */
    fun draftTheme(ctx: Context): CustomTheme =
        CustomTheme(DRAFT_ID, "New theme", draftFile(ctx).lastModified(), ImageAdjust())

    // ---------- migration from GlassKeys 1.3 ----------

    private fun migrateOnce(ctx: Context) {
        val p = prefs(ctx)
        if (p.getBoolean(K_MIGRATED, false)) return
        p.edit().putBoolean(K_MIGRATED, true).apply()
        try {
            val old = PreferenceManager.getDefaultSharedPreferences(ctx.applicationContext)
                .getString("theme", null) ?: return
            val mapped = when (old) {
                "glass" -> DEFAULT_ID
                "dynamic" -> "dynamic"
                "dark" -> "p_charcoal"
                "light" -> "p_light"
                else -> null
            }
            if (mapped != null) { setSelected(ctx, mapped); return }
            val oldImg = File(ctx.applicationContext.filesDir, "bg.jpg")
            if (old == "image" && oldImg.exists()) {
                val id = "c_" + System.currentTimeMillis().toString(36)
                oldImg.copyTo(imageFile(ctx, id), overwrite = true)
                writeCustom(
                    ctx,
                    listOf(CustomTheme(id, "My image", System.currentTimeMillis(), ImageAdjust()))
                )
                setSelected(ctx, id)
            }
        } catch (_: Throwable) {
        }
    }
}
