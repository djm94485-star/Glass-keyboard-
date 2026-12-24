package com.glasskeys.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Image positioning surface. The whole photo is visible; the keyboard-shaped crop frame stays
 * fixed and everything outside it is dimmed. One finger drags the photo, two fingers pinch it.
 * Scale is uniform (no distortion) and the photo can never leave the frame.
 */
class CropView(ctx: Context) : View(ctx) {

    private val d = resources.displayMetrics.density
    private var bmp: Bitmap? = null

    /** Frame aspect (width / height) = the real keyboard's aspect. */
    var frameAspect = 1.3f
        set(v) { field = v; relayout() }

    private val frame = RectF()
    private var s = 1f
    private var tx = 0f
    private var ty = 0f
    private var minS = 1f
    private var placed = false
    private var pending = ImageAdjust()

    private val imgP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val dimP = Paint().apply { color = 0xB8000000.toInt() }
    private val edgeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = 2f * d
    }
    private val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x66FFFFFF
        strokeWidth = d * 0.8f
    }
    private val cornerP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Ui.PINK
        strokeWidth = 4f * d
        strokeCap = Paint.Cap.ROUND
    }

    private var lastX = 0f
    private var lastY = 0f
    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(det: ScaleGestureDetector): Boolean {
            val b = bmp ?: return false
            val ns = (s * det.scaleFactor).coerceIn(minS, minS * CropMath.MAX_ZOOM)
            val k = ns / s
            tx = det.focusX - (det.focusX - tx) * k
            ty = det.focusY - (det.focusY - ty) * k
            s = ns
            clamp(b)
            invalidate()
            return true
        }
    })

    fun setImage(b: Bitmap, adjust: ImageAdjust) {
        bmp = b
        pending = adjust
        placed = false
        relayout()
    }

    /** The framing the user has chosen, in the same units the keyboard renders from. */
    fun currentAdjust(brightness: Int): ImageAdjust {
        val b = bmp ?: return pending.copy(brightness = brightness)
        if (!placed) return pending.copy(brightness = brightness)
        return CropMath.adjustFromTransform(
            b.width.toFloat(), b.height.toFloat(),
            frame.left, frame.top, frame.right, frame.bottom, s, tx, ty, brightness
        )
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = relayout()

    private fun relayout() {
        val b = bmp ?: return
        // Too small to hold a frame yet (mid-layout): wait for the next size change.
        if (width <= 32f * d || height <= 32f * d || b.width == 0 || b.height == 0) return
        val keep = if (placed) currentAdjust(pending.brightness) else pending
        val m = 16f * d
        var fw = width - 2 * m
        var fh = fw / frameAspect
        val maxH = height - 2 * m
        if (fh > maxH) { fh = maxH; fw = fh * frameAspect }
        frame.set((width - fw) / 2f, (height - fh) / 2f, (width + fw) / 2f, (height + fh) / 2f)
        minS = max(fw / b.width, fh / b.height)
        s = minS * keep.zoom.coerceIn(1f, CropMath.MAX_ZOOM)
        tx = frame.centerX() - keep.cx * b.width * s
        ty = frame.centerY() - keep.cy * b.height * s
        placed = true
        clamp(b)
        invalidate()
    }

    private fun clamp(b: Bitmap) {
        s = s.coerceIn(minS, minS * CropMath.MAX_ZOOM)
        // Float rounding can put the lower bound a hair above the upper one when the image fits
        // the frame exactly, and coerceIn() throws on an empty range. min() keeps it valid.
        tx = tx.coerceIn(min(frame.right - b.width * s, frame.left), frame.left)
        ty = ty.coerceIn(min(frame.bottom - b.height * s, frame.top), frame.top)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val b = bmp ?: return false
        scaler.onTouchEvent(e)
        val skip = if (e.actionMasked == MotionEvent.ACTION_POINTER_UP) e.actionIndex else -1
        var fx = 0f
        var fy = 0f
        var n = 0
        for (i in 0 until e.pointerCount) {
            if (i == skip) continue
            fx += e.getX(i); fy += e.getY(i); n++
        }
        if (n == 0) return true
        fx /= n; fy /= n
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                lastX = fx; lastY = fy
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                lastX = fx; lastY = fy
            }
            MotionEvent.ACTION_MOVE -> {
                tx += fx - lastX
                ty += fy - lastY
                lastX = fx; lastY = fy
                clamp(b)
                invalidate()
            }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val b = bmp ?: return
        c.save()
        c.translate(tx, ty)
        c.scale(s, s)
        c.drawBitmap(b, 0f, 0f, imgP)
        c.restore()

        // dim everything outside the crop frame
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawRect(0f, 0f, w, frame.top, dimP)
        c.drawRect(0f, frame.bottom, w, h, dimP)
        c.drawRect(0f, frame.top, frame.left, frame.bottom, dimP)
        c.drawRect(frame.right, frame.top, w, frame.bottom, dimP)

        // thirds grid, frame edge and pink corner marks
        val tw = frame.width() / 3f
        val th = frame.height() / 3f
        for (i in 1..2) {
            c.drawLine(frame.left + tw * i, frame.top, frame.left + tw * i, frame.bottom, gridP)
            c.drawLine(frame.left, frame.top + th * i, frame.right, frame.top + th * i, gridP)
        }
        c.drawRect(frame, edgeP)
        val L = 22f * d
        val f = frame
        c.drawLine(f.left, f.top, f.left + L, f.top, cornerP)
        c.drawLine(f.left, f.top, f.left, f.top + L, cornerP)
        c.drawLine(f.right, f.top, f.right - L, f.top, cornerP)
        c.drawLine(f.right, f.top, f.right, f.top + L, cornerP)
        c.drawLine(f.left, f.bottom, f.left + L, f.bottom, cornerP)
        c.drawLine(f.left, f.bottom, f.left, f.bottom - L, cornerP)
        c.drawLine(f.right, f.bottom, f.right - L, f.bottom, cornerP)
        c.drawLine(f.right, f.bottom, f.right, f.bottom - L, cornerP)
    }
}
