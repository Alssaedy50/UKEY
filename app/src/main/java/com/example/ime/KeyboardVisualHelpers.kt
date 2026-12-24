package com.example.ime

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import java.io.File

/**
 * أدوات مساعدة بصرية مستقلة لفك ترميز الصور المصغّرة ورسم صور القطع المخصصة.
 */
object KeyboardVisualHelpers {

    fun decodeSampledBitmap(file: File, maxDimensionPx: Int): Bitmap? {
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxDimensionPx && bounds.outHeight / (sample * 2) >= maxDimensionPx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun createPiecePhotoDrawable(
        bmp: Bitmap,
        cornerRadiusPx: Float,
        alphaInt: Int,
        strokeArgb: Int,
        borderPx: Int
    ): Drawable = object : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = alphaInt
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderPx.toFloat()
            color = strokeArgb
        }
        private val clipPath = Path()
        private val boundsF = RectF()
        private val srcRect = Rect()

        override fun getIntrinsicWidth(): Int = -1
        override fun getIntrinsicHeight(): Int = -1
        override fun getMinimumWidth(): Int = 0
        override fun getMinimumHeight(): Int = 0

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            boundsF.set(bounds)
            clipPath.reset()
            clipPath.addRoundRect(boundsF, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
        }

        override fun draw(canvas: Canvas) {
            if (bmp.isRecycled || boundsF.width() <= 0f || boundsF.height() <= 0f) return
            val bw = bmp.width
            val bh = bmp.height
            if (bw <= 0 || bh <= 0) return
            val dstAspect = boundsF.width() / boundsF.height()
            val bmpAspect = bw.toFloat() / bh.toFloat()
            if (bmpAspect > dstAspect) {
                val cw = (bh * dstAspect).toInt().coerceIn(1, bw)
                val left = (bw - cw) / 2
                srcRect.set(left, 0, left + cw, bh)
            } else {
                val ch = (bw / dstAspect).toInt().coerceIn(1, bh)
                val top = (bh - ch) / 2
                srcRect.set(0, top, bw, top + ch)
            }
            val save = canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(bmp, srcRect, bounds, paint)
            canvas.restoreToCount(save)
            if (borderPx > 0 && strokeArgb != Color.TRANSPARENT) {
                canvas.drawRoundRect(boundsF, cornerRadiusPx, cornerRadiusPx, borderPaint)
            }
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
