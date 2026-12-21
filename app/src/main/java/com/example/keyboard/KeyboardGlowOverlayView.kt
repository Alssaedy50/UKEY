package com.example.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View

/**
 * طبقة بصرية خفيفة فوق صفوف المفاتيح (لا تعترض اللمس نهائياً):
 * 1) انتشار وهج دائري ناعم (Radial Ripple) ينطلق من مركز المفتاح المضغوط ويتلاشى للخارج،
 *    بمستوى سطوع أقل من إضاءة المفتاح المستهدف نفسه ليبقى الزر المضغوط هو الأكثر بروزاً.
 * 2) إضاءة ثلاثية الأبعاد تفاعلية مع ميلان الهاتف (3D Tilt Specular Light) تتحرك بانسيابية
 *    على كامل سطح لوحة المفاتيح مع جميع الأشكال والثيمات عند تفعيل إضاءة الميلان 3D.
 */
class KeyboardGlowOverlayView(context: Context) : View(context) {

    private data class CircularRipple(
        val cx: Float,
        val cy: Float,
        val startMs: Long,
        val accentArgb: Int
    )

    private val ripples = ArrayList<CircularRipple>(6)
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tiltPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density

    private var tiltEnabled: Boolean = false
    private var tiltX: Float = 0f
    private var tiltY: Float = 0f
    private var tiltColorArgb: Int = Color.WHITE
    private var isDarkTheme: Boolean = true
    private var glowIntensityLevel: Int = 2
    private var illuminatedMode: Boolean = false
    private val borderGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val borderRect = RectF()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(widthMeasureSpec)
        } else {
            0
        }
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            0
        }
        setMeasuredDimension(w, h)
    }

    private fun dp(v: Float): Float = v * density

    fun configureTilt(
        enabled: Boolean,
        accentArgb: Int,
        isDark: Boolean,
        intensityLevel: Int = 2,
        illuminated: Boolean = false
    ) {
        val clampedLevel = intensityLevel.coerceIn(0, 3)
        val changed = tiltEnabled != enabled ||
            tiltColorArgb != accentArgb ||
            isDarkTheme != isDark ||
            glowIntensityLevel != clampedLevel ||
            illuminatedMode != illuminated
        tiltEnabled = enabled
        tiltColorArgb = accentArgb
        isDarkTheme = isDark
        glowIntensityLevel = clampedLevel
        illuminatedMode = illuminated
        if (changed) invalidate()
    }

    fun updateTilt(tx: Float, ty: Float) {
        val nx = tx.coerceIn(-1f, 1f)
        val ny = ty.coerceIn(-1f, 1f)
        if (kotlin.math.abs(nx - tiltX) >= 0.02f || kotlin.math.abs(ny - tiltY) >= 0.02f) {
            tiltX = nx
            tiltY = ny
            if (tiltEnabled) invalidate()
        }
    }

    fun spawnCircularRipple(cx: Float, cy: Float, accentArgb: Int) {
        val now = SystemClock.uptimeMillis()
        if (ripples.size >= 5) {
            ripples.removeAt(0)
        }
        ripples.add(CircularRipple(cx, cy, now, accentArgb))
        postInvalidateOnAnimation()
    }

    fun clearRipples() {
        if (ripples.isNotEmpty()) {
            ripples.clear()
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 0) هالة الكيبورد المضيء المحيطية (Illuminated Backlit Keyboard Aura)
        if (illuminatedMode) {
            val r = Color.red(tiltColorArgb)
            val g = Color.green(tiltColorArgb)
            val b = Color.blue(tiltColorArgb)
            val inset = dp(2f)
            borderRect.set(inset, inset, w - inset, h - inset)
            borderGlowPaint.color = Color.argb(if (isDarkTheme) 190 else 140, r, g, b)
            borderGlowPaint.strokeWidth = dp(2.2f)
            borderGlowPaint.maskFilter = BlurMaskFilter(dp(8f), BlurMaskFilter.Blur.NORMAL)
            canvas.drawRoundRect(borderRect, dp(8f), dp(8f), borderGlowPaint)
            borderGlowPaint.maskFilter = null
        }

        // 1) إضاءة ثلاثية الأبعاد تفاعلية مع ميلان الهاتف (تتناسب شدتها مع اختيار المستخدم)
        if (tiltEnabled && glowIntensityLevel > 0) {
            val lx = w * (0.5f + tiltX * 0.44f)
            val ly = h * (0.5f + tiltY * 0.44f)
            val radiusScale = when (glowIntensityLevel) {
                1 -> 0.50f
                2 -> 0.62f
                else -> 0.74f
            }
            val radius = (w * radiusScale).coerceAtLeast(dp(120f))
            val r = Color.red(tiltColorArgb)
            val g = Color.green(tiltColorArgb)
            val b = Color.blue(tiltColorArgb)
            val specR = ((r + 255) / 2).coerceIn(0, 255)
            val specG = ((g + 255) / 2).coerceIn(0, 255)
            val specB = ((b + 255) / 2).coerceIn(0, 255)
            val centerAlpha = when (glowIntensityLevel) {
                1 -> if (isDarkTheme) 52 else 40
                2 -> if (isDarkTheme) 96 else 74
                else -> if (isDarkTheme) 142 else 108
            }
            val midAlpha = (centerAlpha * 0.42f).toInt()

            tiltPaint.shader = RadialGradient(
                lx, ly, radius,
                intArrayOf(
                    Color.argb(centerAlpha, specR, specG, specB),
                    Color.argb(midAlpha, r, g, b),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, tiltPaint)
            tiltPaint.shader = null
        }

        // 2) موجات الوهج الدائري المنطلقة من مركز الضغط (أنعم من إضاءة المفتاح المستهدف وأقوى حسب الشدة)
        if (ripples.isEmpty() || glowIntensityLevel <= 0) return
        val now = SystemClock.uptimeMillis()
        val durationMs = 260L
        val minR = dp(18f)
        val maxR = when (glowIntensityLevel) {
            1 -> dp(104f)
            2 -> dp(134f)
            else -> dp(162f)
        }
        val peakCore = when (glowIntensityLevel) {
            1 -> 78
            2 -> 132
            else -> 185
        }
        val peakRing = (peakCore * 0.58f).toInt()

        val it = ripples.iterator()
        while (it.hasNext()) {
            val rp = it.next()
            val elapsed = now - rp.startMs
            if (elapsed >= durationMs) {
                it.remove()
                continue
            }
            val progress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val eased = 1f - (1f - progress) * (1f - progress) * (1f - progress)
            val radius = minR + (maxR - minR) * eased
            val fade = (1f - progress) * (1f - progress)

            val r = Color.red(rp.accentArgb)
            val g = Color.green(rp.accentArgb)
            val b = Color.blue(rp.accentArgb)
            val coreAlpha = (peakCore * fade).toInt().coerceIn(0, peakCore)
            val ringAlpha = (peakRing * fade).toInt().coerceIn(0, peakRing)

            ripplePaint.shader = RadialGradient(
                rp.cx, rp.cy, radius.coerceAtLeast(1f),
                intArrayOf(
                    Color.argb(coreAlpha, r, g, b),
                    Color.argb(ringAlpha, r, g, b),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(rp.cx, rp.cy, radius, ripplePaint)
            ripplePaint.shader = null
        }

        if (ripples.isNotEmpty()) {
            postInvalidateOnAnimation()
        }
    }
}
