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
    private val density: Float,
    private val shapeStyle: KeyShapeStyle = KeyShapeStyle.CLASSIC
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
        val l = boundsF.left
        val t = boundsF.top
        val r = boundsF.right
        val b = boundsF.bottom
        val w = boundsF.width()
        val h = boundsF.height()
        when (shapeStyle) {
            KeyShapeStyle.CIRCLE -> {
                val rad = minOf(w, h) * 0.5f
                clipPath.addRoundRect(boundsF, rad, rad, Path.Direction.CW)
            }
            KeyShapeStyle.HEXAGON -> {
                val cutX = (w * 0.20f).coerceAtMost(h * 0.42f)
                val midY = t + h * 0.5f
                clipPath.moveTo(l + cutX, t)
                clipPath.lineTo(r - cutX, t)
                clipPath.lineTo(r, midY)
                clipPath.lineTo(r - cutX, b)
                clipPath.lineTo(l + cutX, b)
                clipPath.lineTo(l, midY)
                clipPath.close()
            }
            KeyShapeStyle.CHAMFERED -> {
                val cut = (minOf(w, h) * 0.24f).coerceIn(3f * density, 12f * density)
                clipPath.moveTo(l + cut, t)
                clipPath.lineTo(r - cut, t)
                clipPath.lineTo(r, t + cut)
                clipPath.lineTo(r, b - cut)
                clipPath.lineTo(r - cut, b)
                clipPath.lineTo(l + cut, b)
                clipPath.lineTo(l, b - cut)
                clipPath.lineTo(l, t + cut)
                clipPath.close()
            }
            else -> {
                clipPath.addRoundRect(boundsF, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
            }
        }
    }

    override fun draw(canvas: Canvas) {
        baseDrawable.draw(canvas)
        if (finish == KeyMaterialFinish.STANDARD) return
        val w = boundsF.width()
        val h = boundsF.height()
        if (w <= 0f || h <= 0f) return

        if (finish == KeyMaterialFinish.PLUSH_FUR) {
            drawPlushFurOuterRim(canvas, w, h)
        }
        val save = canvas.save()
        canvas.clipPath(clipPath)
        when (finish) {
            KeyMaterialFinish.PLUSH_FUR -> drawPlushFurSurface(canvas, w, h)
            KeyMaterialFinish.FROSTED_GLASS -> drawFrostedGlass(canvas, w, h)
            KeyMaterialFinish.BRUSHED_METAL -> drawBrushedMetal(canvas, w, h)
            KeyMaterialFinish.CARBON_WEAVE -> drawCarbonWeave(canvas, w, h)
            KeyMaterialFinish.PAPER_GRAIN -> drawPaperGrain(canvas, w, h)
            KeyMaterialFinish.STANDARD -> Unit
        }
        canvas.restoreToCount(save)
    }

    private fun drawPlushFurOuterRim(canvas: Canvas, w: Float, h: Float) {
        // شعيرات فرو قطنية ناعمة تحيط بحواف القطعة
        linePaint.strokeWidth = dp(1.25f)
        linePaint.strokeCap = Paint.Cap.ROUND
        val step = dp(3.0f).coerceAtLeast(3f)
        val tuftLen = dp(2.4f)
        val lightTuft = Color.argb(if (isDark) 130 else 175, 255, 255, 255)
        val softTuft = Color.argb(if (isDark) 95 else 130, 215, 224, 255)

        var idx = 0
        var x = boundsF.left + dp(3f)
        while (x < boundsF.right - dp(3f)) {
            linePaint.color = if (idx % 2 == 0) lightTuft else softTuft
            val slant = if (idx % 2 == 0) dp(0.9f) else -dp(0.9f)
            canvas.drawLine(x, boundsF.top + dp(1f), x + slant, boundsF.top - tuftLen, linePaint)
            canvas.drawLine(x, boundsF.bottom - dp(1f), x - slant, boundsF.bottom + tuftLen, linePaint)
            x += step
            idx++
        }
        var y = boundsF.top + dp(3f)
        while (y < boundsF.bottom - dp(3f)) {
            linePaint.color = if (idx % 2 == 0) lightTuft else softTuft
            val slant = if (idx % 2 == 0) dp(0.9f) else -dp(0.9f)
            canvas.drawLine(boundsF.left + dp(1f), y, boundsF.left - tuftLen, y + slant, linePaint)
            canvas.drawLine(boundsF.right - dp(1f), y, boundsF.right + tuftLen, y - slant, linePaint)
            y += step
            idx++
        }
    }

    private fun drawPlushFurSurface(canvas: Canvas, w: Float, h: Float) {
        // إضاءة وسادة قطنية بارزة + ألياف ناعمة متقاطعة
        sheenPaint.shader = android.graphics.RadialGradient(
            boundsF.centerX(),
            boundsF.top + h * 0.35f,
            maxOf(w, h) * 0.72f,
            intArrayOf(
                Color.argb(if (isDark) 42 else 78, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Color.argb(if (isDark) 58 else 36, 15, 20, 42)
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(boundsF, sheenPaint)
        sheenPaint.shader = null

        linePaint.strokeWidth = dp(0.75f)
        val step = dp(4.2f).coerceAtLeast(4.5f)
        var y = boundsF.top + dp(2f)
        var row = 0
        while (y < boundsF.bottom) {
            var x = boundsF.left + (if (row % 2 == 0) dp(1.5f) else dp(3.5f))
            var col = 0
            while (x < boundsF.right) {
                linePaint.color = if ((row + col) % 2 == 0) {
                    Color.argb(if (isDark) 24 else 42, 255, 255, 255)
                } else {
                    Color.argb(if (isDark) 26 else 20, 25, 30, 55)
                }
                val dx = if ((row + col) % 3 == 0) dp(2.1f) else -dp(1.8f)
                val dy = dp(1.8f)
                canvas.drawLine(x, y, x + dx, y + dy, linePaint)
                x += step
                col++
            }
            y += step
            row++
        }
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
