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
 * محرك خامات سطح المفاتيح أوفلاين (Procedural Canvas Micro-Textures):
 * يضيف ملمساً حقيقياً فوق أي خلفية مفتاح (زجاج مصنفر، معدن مصقول، كربون مخطط، ورق حبيبي)
 * بدون أي صور خارجية وبأداء عالٍ وخفيف على الذاكرة.
 */
class MaterialSurfaceDrawable(
    private val baseDrawable: Drawable,
    private val finish: KeyMaterialFinish,
    private val isDark: Boolean,
    private val cornerRadiusPx: Float,
    private val density: Float
) : Drawable() {

    private val clipPath = Path()
    private val boundsF = RectF()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun dp(v: Float): Float = v * density

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        baseDrawable.bounds = bounds
        boundsF.set(bounds)
        clipPath.reset()
        clipPath.addRoundRect(boundsF, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
    }

    override fun draw(canvas: Canvas) {
        baseDrawable.draw(canvas)
        if (finish == KeyMaterialFinish.STANDARD) return
        val w = boundsF.width()
        val h = boundsF.height()
        if (w <= 0f || h <= 0f) return

        val save = canvas.save()
        canvas.clipPath(clipPath)
        when (finish) {
            KeyMaterialFinish.FROSTED_GLASS -> drawFrostedGlass(canvas, w, h)
            KeyMaterialFinish.BRUSHED_METAL -> drawBrushedMetal(canvas, w, h)
            KeyMaterialFinish.CARBON_WEAVE -> drawCarbonWeave(canvas, w, h)
            KeyMaterialFinish.PAPER_GRAIN -> drawPaperGrain(canvas, w, h)
            KeyMaterialFinish.STANDARD -> Unit
        }
        canvas.restoreToCount(save)
    }

    private fun drawFrostedGlass(canvas: Canvas, w: Float, h: Float) {
        // انعكاس زجاجي مائل ناعم + ذرات صقيع دقيقة
        sheenPaint.shader = LinearGradient(
            boundsF.left, boundsF.top,
            boundsF.right, boundsF.bottom,
            intArrayOf(
                Color.argb(if (isDark) 32 else 60, 255, 255, 255),
                Color.argb(if (isDark) 6 else 14, 255, 255, 255),
                Color.argb(if (isDark) 20 else 36, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(boundsF, sheenPaint)
        sheenPaint.shader = null

        dotPaint.color = Color.argb(if (isDark) 18 else 26, 255, 255, 255)
        val step = dp(6f).coerceAtLeast(6f)
        var y = boundsF.top + step * 0.5f
        var row = 0
        while (y < boundsF.bottom) {
            var x = boundsF.left + (if (row % 2 == 0) step * 0.4f else step * 0.9f)
            while (x < boundsF.right) {
                canvas.drawCircle(x, y, dp(0.6f), dotPaint)
                x += step
            }
            y += step
            row++
        }
    }

    private fun drawBrushedMetal(canvas: Canvas, w: Float, h: Float) {
        // خطوط معدنية أفقية دقيقة جداً + لمعة معدنية مائلة
        sheenPaint.shader = LinearGradient(
            boundsF.left, boundsF.top,
            boundsF.right, boundsF.top + h * 0.45f,
            intArrayOf(
                Color.argb(0, 255, 255, 255),
                Color.argb(if (isDark) 30 else 52, 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0.15f, 0.5f, 0.85f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(boundsF, sheenPaint)
        sheenPaint.shader = null

        linePaint.strokeWidth = dp(0.6f)
        val step = dp(2.4f).coerceAtLeast(2.5f)
        var y = boundsF.top + step
        var idx = 0
        while (y < boundsF.bottom) {
            linePaint.color = if (idx % 2 == 0) {
                Color.argb(if (isDark) 15 else 18, 255, 255, 255)
            } else {
                Color.argb(if (isDark) 18 else 14, 0, 0, 0)
            }
            canvas.drawLine(boundsF.left, y, boundsF.right, y, linePaint)
            y += step
            idx++
        }
    }

    private fun drawCarbonWeave(canvas: Canvas, w: Float, h: Float) {
        // نسيج ألياف الكربون المائل بزاوية 45 درجة
        linePaint.strokeWidth = dp(1.1f)
        val step = dp(5.2f).coerceAtLeast(5f)
        val span = w + h
        var offset = -h
        var idx = 0
        while (offset < span) {
            linePaint.color = if (idx % 2 == 0) {
                Color.argb(if (isDark) 24 else 16, 255, 255, 255)
            } else {
                Color.argb(if (isDark) 34 else 20, 0, 0, 0)
            }
            canvas.drawLine(
                boundsF.left + offset,
                boundsF.top,
                boundsF.left + offset + h,
                boundsF.bottom,
                linePaint
            )
            offset += step
            idx++
        }
    }

    private fun drawPaperGrain(canvas: Canvas, w: Float, h: Float) {
        // ملمس ورق حبيبي دافئ ناعم
        val step = dp(5.5f).coerceAtLeast(5f)
        var y = boundsF.top + dp(2f)
        var r = 0
        while (y < boundsF.bottom) {
            var x = boundsF.left + dp(2f)
            var c = 0
            while (x < boundsF.right) {
                val hash = (r * 31 + c * 17) and 7
                val dx = (hash - 3) * dp(0.45f)
                val dy = ((hash * 3) % 5 - 2) * dp(0.45f)
                dotPaint.color = if (hash % 2 == 0) {
                    Color.argb(if (isDark) 16 else 18, 120, 96, 68)
                } else {
                    Color.argb(if (isDark) 12 else 22, 255, 248, 232)
                }
                canvas.drawCircle(x + dx, y + dy, dp(0.65f), dotPaint)
                x += step
                c++
            }
            y += step
            r++
        }
    }

    override fun setAlpha(alpha: Int) {
        baseDrawable.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        baseDrawable.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
