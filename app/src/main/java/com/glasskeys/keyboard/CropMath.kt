package com.glasskeys.keyboard

import kotlin.math.max
import kotlin.math.min

/**
 * Non-destructive, resolution-independent framing of a photo inside the keyboard background.
 *
 * [cx]/[cy] are the centre of the visible window as a fraction of the source image (0..1);
 * [zoom] is relative to "cover" (1 = the image just covers the keyboard, larger = zoomed in);
 * [brightness] is 0..100, where 100 leaves the photo untouched.
 */
data class ImageAdjust(
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val zoom: Float = 1f,
    val brightness: Int = DEFAULT_BRIGHTNESS
) {
    companion object {
        const val DEFAULT_BRIGHTNESS = 70
    }
}

/** Pure geometry shared by the crop editor, the live preview, thumbnails and the real keyboard. */
object CropMath {
    const val MAX_ZOOM = 6f

    /**
     * Writes the visible source window (left, top, right, bottom in source pixels) into [out] for
     * a destination of [dw] x [dh]. Never leaves the image, never distorts it (uniform scale).
     */
    fun sourceRect(
        bw: Float, bh: Float, dw: Float, dh: Float,
        cx: Float, cy: Float, zoom: Float, out: FloatArray
    ) {
        val cover = max(dw / bw, dh / bh)
        val s = cover * zoom.coerceIn(1f, MAX_ZOOM)
        val vw = min(dw / s, bw)
        val vh = min(dh / s, bh)
        val l = (cx * bw - vw / 2f).coerceIn(0f, max(0f, bw - vw))
        val t = (cy * bh - vh / 2f).coerceIn(0f, max(0f, bh - vh))
        out[0] = l
        out[1] = t
        out[2] = l + vw
        out[3] = t + vh
    }

    /** 0..100 slider value -> colour multiplier 0..1. */
    fun brightnessFactor(brightness: Int): Float = brightness.coerceIn(0, 100) / 100f

    /**
     * Extra darkening applied over bright photos so key labels stay readable. [luma] is the
     * photo's average luminance (0..1); returns an alpha 0..255 for a black scrim.
     */
    fun scrimAlpha(luma: Float, brightness: Int): Int {
        val effective = (luma * brightnessFactor(brightness)).coerceIn(0f, 1f)
        return (0x30 + 0x58 * effective).toInt()
    }

    /** Frame position -> persisted adjust, for the crop editor (image scale [s], offset [tx],[ty]). */
    fun adjustFromTransform(
        bw: Float, bh: Float,
        frameL: Float, frameT: Float, frameR: Float, frameB: Float,
        s: Float, tx: Float, ty: Float, brightness: Int
    ): ImageAdjust {
        val fw = frameR - frameL
        val fh = frameB - frameT
        val cover = max(fw / bw, fh / bh)
        val cxImg = ((frameL + frameR) / 2f - tx) / s / bw
        val cyImg = ((frameT + frameB) / 2f - ty) / s / bh
        return ImageAdjust(
            cxImg.coerceIn(0f, 1f), cyImg.coerceIn(0f, 1f),
            (s / cover).coerceIn(1f, MAX_ZOOM), brightness
        )
    }
}
