package com.example.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

    fun configureTilt(enabled: Boolean, accentArgb: Int, isDark: Boolean) {
        val changed = tiltEnabled != enabled || tiltColorArgb != accentArgb || isDarkTheme != isDark
        tiltEnabled = enabled
        tiltColorArgb = accentArgb
        isDarkTheme = isDark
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

        // 1) إضاءة ثلاثية الأبعاد تفاعلية مع ميلان الهاتف
        if (tiltEnabled) {
            val lx = w * (0.5f + tiltX * 0.44f)
            val ly = h * (0.5f + tiltY * 0.44f)
            val radius = (w * 0.56f).coerceAtLeast(dp(120f))
            val r = Color.red(tiltColorArgb)
            val g = Color.green(tiltColorArgb)
            val b = Color.blue(tiltColorArgb)
            // مزج ناعم بين الأبيض واللون المميّز لإحساس انعكاس ضوئي ثلاثي الأبعاد واقعي
            val specR = ((r + 255) / 2).coerceIn(0, 255)
            val specG = ((g + 255) / 2).coerceIn(0, 255)
            val specB = ((b + 255) / 2).coerceIn(0, 255)
            val centerAlpha = if (isDarkTheme) 56 else 44
            val midAlpha = if (isDarkTheme) 20 else 16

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

        // 2) موجات الوهج الدائري المنطلقة من مركز الضغط (أنعم من إضاءة المفتاح المستهدف)
        if (ripples.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        val durationMs = 250L
        val minR = dp(16f)
        val maxR = dp(112f)

        val it = ripples.iterator()
        while (it.hasNext()) {
            val rp = it.next()
            val elapsed = now - rp.startMs
            if (elapsed >= durationMs) {
                it.remove()
                continue
            }
            val progress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            // تسارع سلس للانتشار الدائري (ease-out cubic)
            val eased = 1f - (1f - progress) * (1f - progress) * (1f - progress)
            val radius = minR + (maxR - minR) * eased
            val fade = (1f - progress) * (1f - progress)

            val r = Color.red(rp.accentArgb)
            val g = Color.green(rp.accentArgb)
            val b = Color.blue(rp.accentArgb)
            val coreAlpha = (78 * fade).toInt().coerceIn(0, 82)
            val ringAlpha = (46 * fade).toInt().coerceIn(0, 50)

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
