package com.glasskeys.keyboard

import android.content.Context
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import java.io.File

/** Muted looping video drawn behind the keyboard, framed with the same crop as photo themes. */
class VideoBg(context: Context, private val kb: KeyboardView) : TextureView(context),
    TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var file: File? = null
    private var adjust = ImageAdjust()
    private var surface: Surface? = null

    init {
        surfaceTextureListener = this
        alpha = 0f
        val rad = 26 * resources.displayMetrics.density
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                o.setRoundRect(0, 0, v.width, (v.height + rad).toInt(), rad)
            }
        }
        clipToOutline = true
        kb.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> post { fit() } }
    }

    private fun fit() {
        val top = kb.videoTop()
        val h = (kb.height - top).coerceAtLeast(0)
        val lp = layoutParams as? FrameLayout.LayoutParams ?: return
        if (lp.width == kb.width && lp.height == h && lp.topMargin == top) return
        lp.width = kb.width
        lp.height = h
        lp.topMargin = top
        layoutParams = lp
    }

    /** Plays the selected theme's video, or stops if the theme has none. */
    fun start() {
        val c = Themes.resolve(context).custom
        val f = c?.let { ThemeStore.videoFile(context, it.id) }
        // Same video already playing: don't restart it on unrelated changes.
        if (c != null && f == file && c.adjust == adjust && player != null) return
        stop()
        if (c == null || f == null || !f.exists()) return
        file = f
        adjust = c.adjust
        play()
    }

    fun stop() {
        file = null
        release()
    }

    private fun release() {
        player?.release()
        player = null
        alpha = 0f
        kb.videoMode = false
    }

    private fun play() {
        val f = file ?: return
        val s = surface ?: return
        release()
        try {
            val p = MediaPlayer()
            player = p
            p.setDataSource(f.absolutePath)
            p.setSurface(s)
            p.setVolume(0f, 0f)
            p.isLooping = true
            p.setOnPreparedListener { transform(); it.start() }
            p.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    alpha = 1f
                    kb.videoMode = true
                }
                false
            }
            // On failure the still first frame stays as the background.
            p.setOnErrorListener { _, _, _ -> release(); true }
            p.prepareAsync()
        } catch (e: Exception) {
            release()
        }
    }

    private fun transform() {
        val p = player ?: return
        val bw = p.videoWidth.toFloat()
        val bh = p.videoHeight.toFloat()
        val w = width.toFloat()
        val h = height.toFloat()
        if (bw <= 0 || bh <= 0 || w <= 0 || h <= 0) return
        val o = FloatArray(4)
        CropMath.sourceRect(bw, bh, w, h, adjust.cx, adjust.cy, adjust.zoom, o)
        val m = Matrix()
        m.setRectToRect(
            RectF(o[0] / bw * w, o[1] / bh * h, o[2] / bw * w, o[3] / bh * h),
            RectF(0f, 0f, w, h), Matrix.ScaleToFit.FILL
        )
        setTransform(m)
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        surface = Surface(st)
        play()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = transform()

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        release()
        surface?.release()
        surface = null
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
}
