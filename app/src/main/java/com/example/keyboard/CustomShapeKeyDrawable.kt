package com.example.keyboard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * رسّام أشكال الأزرار الهندسية المتقدمة أوفلاين (دائري كامل، سداسي هندسي، مشطوف الحواف)
 * مع دعم التدرج اللوني داخل الزر الواحد والإطار المخصص.
 */
class CustomShapeKeyDrawable(
    private val shapeStyle: KeyShapeStyle,
    private val fillArgb: Int,
    private val gradientEndArgb: Int?,
    private val strokeArgb: Int,
    private val borderPx: Float,
    private val density: Float
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rectF = RectF()

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val inset = (borderPx * 0.5f).coerceAtLeast(0.5f * density)
        rectF.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )
        rebuildPath()
        if (gradientEndArgb != null && rectF.width() > 0f && rectF.height() > 0f) {
            fillPaint.shader = LinearGradient(
                rectF.left,
                rectF.top,
                rectF.right,
                rectF.bottom,
                fillArgb,
                gradientEndArgb,
                Shader.TileMode.CLAMP
            )
        } else {
            fillPaint.shader = null
            fillPaint.color = fillArgb
        }
        strokePaint.color = strokeArgb
        strokePaint.strokeWidth = borderPx
    }

    private fun rebuildPath() {
        path.reset()
        val l = rectF.left
        val t = rectF.top
        val r = rectF.right
        val b = rectF.bottom
        val w = rectF.width()
        val h = rectF.height()
        if (w <= 0f || h <= 0f) return

        when (shapeStyle) {
            KeyShapeStyle.CIRCLE -> {
                val rad = minOf(w, h) * 0.5f
                path.addRoundRect(rectF, rad, rad, Path.Direction.CW)
            }
            KeyShapeStyle.HEXAGON -> {
                val cutX = (w * 0.20f).coerceAtMost(h * 0.42f)
                val midY = t + h * 0.5f
                path.moveTo(l + cutX, t)
                path.lineTo(r - cutX, t)
                path.lineTo(r, midY)
                path.lineTo(r - cutX, b)
                path.lineTo(l + cutX, b)
                path.lineTo(l, midY)
                path.close()
            }
            KeyShapeStyle.CHAMFERED -> {
                val cut = (minOf(w, h) * 0.24f).coerceIn(3f * density, 12f * density)
                path.moveTo(l + cut, t)
                path.lineTo(r - cut, t)
                path.lineTo(r, t + cut)
                path.lineTo(r, b - cut)
                path.lineTo(r - cut, b)
                path.lineTo(l + cut, b)
                path.lineTo(l, b - cut)
                path.lineTo(l, t + cut)
                path.close()
            }
            else -> {
                path.addRoundRect(rectF, 8f * density, 8f * density, Path.Direction.CW)
            }
        }
    }

    override fun draw(canvas: Canvas) {
        if (rectF.width() <= 0f || rectF.height() <= 0f) return
        canvas.drawPath(path, fillPaint)
        if (borderPx > 0f && strokeArgb != Color.TRANSPARENT) {
            canvas.drawPath(path, strokePaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
