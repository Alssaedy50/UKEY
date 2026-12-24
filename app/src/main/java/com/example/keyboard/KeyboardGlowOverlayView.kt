package com.example.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.Path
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

    private data class TapParticle(
        val x0: Float,
        val y0: Float,
        val vx: Float,
        val vy: Float,
        val sizePx: Float,
        val startMs: Long,
        val colorArgb: Int,
        val fxId: String
    )

    private val ripples = ArrayList<CircularRipple>(6)
    private val particles = ArrayList<TapParticle>(48)
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val particlePath = Path()
    private val decorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var floatingDecorId: String = "none" 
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
    private val decorPath = Path()
    private var decorPhase: Float = 0f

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
            if (tiltEnabled || floatingDecorId != "none") invalidate()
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

    fun configureDecor(decorId: String) {
        val clean = decorId.ifBlank { "none" }
        if (floatingDecorId != clean) {
            floatingDecorId = clean
            invalidate()
        }
    }

    fun nudgeDecor() {
        if (floatingDecorId == "none") return
        decorPhase = (decorPhase + 0.35f) % (Math.PI.toFloat() * 2f)
        invalidate()
    }

    fun spawnTapParticles(cx: Float, cy: Float, accentArgb: Int, fxId: String, economyMode: Boolean = false) {
        if (fxId.isBlank() || fxId == "none") return
        val now = SystemClock.uptimeMillis()
        val baseCount = when (fxId) {
            "neon_burst" -> 8
            "bubbles" -> 5
            "hearts" -> 4
            "snow" -> 6
            else -> 6
        }
        val count = if (economyMode) (baseCount / 2).coerceAtLeast(2) else baseCount
        val palette = when (fxId) {
            "hearts" -> intArrayOf(Color.rgb(0xF4, 0x72, 0xB6), Color.rgb(0xFB, 0x71, 0x85), Color.rgb(0xE8, 0x79, 0xF9))
            "bubbles" -> intArrayOf(Color.rgb(0x7D, 0xD3, 0xFC), Color.rgb(0xBA, 0xE6, 0xFD), Color.rgb(0xC4, 0xB5, 0xFD))
            "snow" -> intArrayOf(Color.WHITE, Color.rgb(0xE0, 0xF2, 0xFE), Color.rgb(0xDB, 0xEA, 0xFE))
            else -> intArrayOf(accentArgb, Color.WHITE, Color.rgb(0xC4, 0xB5, 0xFD))
        }
        var seed = (now.toInt() xor cx.toInt() xor (cy.toInt() shl 4)) or 1
        fun rnd(): Float {
            seed = seed * 1664525 + 1013904223
            return ((seed ushr 8) and 0xFFFF) / 65535f
        }
        for (i in 0 until count) {
            if (particles.size >= 44) particles.removeAt(0)
            val angle = if (fxId == "neon_burst") {
                (i.toFloat() / count.toFloat()) * (Math.PI * 2.0) + (rnd() - 0.5f) * 0.45
            } else {
                -Math.PI / 2.0 + (rnd() - 0.5f) * 1.45
            }
            val speed = dp(26f + rnd() * 44f)
            val vx = (kotlin.math.cos(angle) * speed).toFloat()
            val vy = if (fxId == "snow") dp(18f + rnd() * 26f) else (kotlin.math.sin(angle) * speed).toFloat()
            val sz = dp(3.0f + rnd() * 3.8f)
            particles.add(TapParticle(cx, cy, vx, vy, sz, now, palette[i % palette.size], fxId))
        }
        postInvalidateOnAnimation()
    }

    fun clearRipples() {
        if (ripples.isNotEmpty() || particles.isNotEmpty()) {
            ripples.clear()
            particles.clear()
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

        // 1.5) الزخارف الطافية الناعمة على الزوايا والخلفية
        if (floatingDecorId != "none") {
            drawFloatingDecor(canvas, w, h)
        }

        // 2) موجات الوهج الدائري المنطلقة من مركز الضغط + الجسيمات التفاعلية
        val hasRipples = ripples.isNotEmpty() && glowIntensityLevel > 0
        if (!hasRipples && particles.isEmpty()) return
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

        // 3) جسيمات اللمس المتطايرة (نجوم، فقاعات، قلوب، شرر، ثلج)
        if (particles.isNotEmpty()) {
            val pNow = SystemClock.uptimeMillis()
            val pDur = 480f
            val pit = particles.iterator()
            while (pit.hasNext()) {
                val pt = pit.next()
                val elapsed = (pNow - pt.startMs).toFloat()
                if (elapsed >= pDur) {
                    pit.remove()
                    continue
                }
                val t = (elapsed / pDur).coerceIn(0f, 1f)
                val px = pt.x0 + pt.vx * t
                val py = pt.y0 + pt.vy * t
                val alpha = ((1f - t) * 235f).toInt().coerceIn(0, 235)
                val r = Color.red(pt.colorArgb)
                val g = Color.green(pt.colorArgb)
                val b = Color.blue(pt.colorArgb)
                particlePaint.color = Color.argb(alpha, r, g, b)
                when (pt.fxId) {
                    "bubbles" -> {
                        particlePaint.style = Paint.Style.STROKE
                        particlePaint.strokeWidth = dp(1.2f)
                        canvas.drawCircle(px, py, pt.sizePx * (0.7f + t * 0.8f), particlePaint)
                    }
                    "hearts" -> {
                        particlePaint.style = Paint.Style.FILL
                        val s = pt.sizePx * (1.1f - t * 0.25f)
                        particlePath.reset()
                        particlePath.moveTo(px, py + s * 0.7f)
                        particlePath.cubicTo(px - s * 1.2f, py - s * 0.1f, px - s * 0.6f, py - s * 1.1f, px, py - s * 0.35f)
                        particlePath.cubicTo(px + s * 0.6f, py - s * 1.1f, px + s * 1.2f, py - s * 0.1f, px, py + s * 0.7f)
                        particlePath.close()
                        canvas.drawPath(particlePath, particlePaint)
                    }
                    "sparkles", "snow" -> {
                        particlePaint.style = Paint.Style.STROKE
                        particlePaint.strokeWidth = dp(1.3f)
                        val s = pt.sizePx * (1.0f - t * 0.3f)
                        canvas.drawLine(px - s, py, px + s, py, particlePaint)
                        canvas.drawLine(px, py - s, px, py + s, particlePaint)
                        if (pt.fxId == "snow") {
                            val d = s * 0.7f
                            canvas.drawLine(px - d, py - d, px + d, py + d, particlePaint)
                            canvas.drawLine(px - d, py + d, px + d, py - d, particlePaint)
                        }
                    }
                    else -> {
                        particlePaint.style = Paint.Style.FILL
                        canvas.drawCircle(px, py, pt.sizePx * (0.9f - t * 0.55f), particlePaint)
                    }
                }
            }
        }

        if ((ripples.isNotEmpty() && glowIntensityLevel > 0) || particles.isNotEmpty()) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawFloatingDecor(canvas: Canvas, w: Float, h: Float) {
        val r = Color.red(tiltColorArgb)
        val g = Color.green(tiltColorArgb)
        val b = Color.blue(tiltColorArgb)
        val pxShift = tiltX * dp(8f)
        val pyShift = tiltY * dp(5f)
        val waveA = kotlin.math.sin(decorPhase.toDouble()).toFloat()
        val waveB = kotlin.math.cos(decorPhase.toDouble()).toFloat()
        when (floatingDecorId) {
            "stars_night" -> {
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = dp(1.4f)
                val pts = arrayOf(
                    0.07f to 0.12f, 0.93f to 0.14f, 0.14f to 0.86f,
                    0.88f to 0.82f, 0.50f to 0.08f
                )
                pts.forEachIndexed { idx, (fx, fy) ->
                    val pulse = if (idx % 2 == 0) waveA else waveB
                    decorPaint.color = Color.argb((110 + (pulse * 35f).toInt()).coerceIn(60, 165), 255, 255, 255)
                    val sx = w * fx + pxShift * (if (idx % 2 == 0) 0.7f else -0.5f)
                    val sy = h * fy + pyShift * 0.6f + pulse * dp(2.2f)
                    val s = dp((if (idx % 2 == 0) 5.5f else 3.8f) + pulse * 1.1f)
                    canvas.drawLine(sx - s, sy, sx + s, sy, decorPaint)
                    canvas.drawLine(sx, sy - s, sx, sy + s, decorPaint)
                }
            }
            "neon_rings" -> {
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = dp(1.8f)
                decorPaint.color = Color.argb(85, r, g, b)
                canvas.drawCircle(w * 0.06f + pxShift, h * 0.16f + pyShift, dp(18f + waveA * 2.2f), decorPaint)
                canvas.drawCircle(w * 0.94f - pxShift, h * 0.84f - pyShift, dp(22f + waveB * 2.5f), decorPaint)
                decorPaint.color = Color.argb(55, 255, 255, 255)
                canvas.drawCircle(w * 0.92f + pxShift * 0.6f, h * 0.18f + pyShift * 0.6f, dp(11f - waveA * 1.4f), decorPaint)
            }
            "sakura_petals" -> {
                decorPaint.style = Paint.Style.FILL
                val petals = arrayOf(
                    Triple(0.08f, 0.15f, Color.argb(95, 249, 168, 212)),
                    Triple(0.92f, 0.18f, Color.argb(85, 244, 114, 182)),
                    Triple(0.11f, 0.85f, Color.argb(80, 251, 207, 232)),
                    Triple(0.89f, 0.84f, Color.argb(90, 232, 121, 249))
                )
                petals.forEachIndexed { idx, (fx, fy, col) ->
                    val driftX = (if (idx % 2 == 0) waveA else waveB) * dp(5f) + pxShift * 0.8f
                    val driftY = (if (idx % 2 == 0) waveB else -waveA) * dp(3.5f) + pyShift * 0.6f
                    val cx = w * fx + driftX
                    val cy = h * fy + driftY
                    decorPaint.color = col
                    canvas.drawOval(
                        cx - dp(6f), cy - dp(3.5f),
                        cx + dp(6f), cy + dp(3.5f),
                        decorPaint
                    )
                }
            }
            "aurora_waves" -> {
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = dp(2.4f)
                decorPaint.color = Color.argb(85, r, g, b)
                decorPath.reset()
                decorPath.moveTo(0f, h * 0.14f + waveA * dp(3.5f))
                decorPath.quadTo(w * 0.25f + pxShift, h * 0.02f + waveB * dp(5f), w * 0.52f, h * 0.11f - waveA * dp(4f))
                decorPath.quadTo(w * 0.78f - pxShift, h * 0.20f + waveA * dp(5f), w, h * 0.07f + waveB * dp(3.5f))
                canvas.drawPath(decorPath, decorPaint)
            }
        }
    }
}
