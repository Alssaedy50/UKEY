package com.example.keyboard

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * محرك Custom Canvas Drawing لمحاكاة أزرار الزجاج الشفاف ثلاثي الأبعاد المضيء من الأسفل
 * باستخدام BlurMaskFilter (12dp) للتوهج السفلي الخارجي + جسم زجاجي شبه شفاف
 * + حد واحد رفيع (1dp) بتدرج شفاف — مع احترام كامل 100% لألوان الثيم واللون المميّز
 * الذي يختاره المستخدم في التطبيق (تيتانيوم، وردي، ذهبي، كريستال، نيون، إلخ).
 */
class SculptedCube3DDrawable(
    private val fillArgb: Int,
    private val accentArgb: Int,
    private val isPressed: Boolean,
    private val isAccent: Boolean,
    private val isDark: Boolean,
    private val themeId: String,
    private val cornerRadiusPx: Float,
    private val density: Float,
    private val customBorderPx: Float = 0f
) : Drawable() {

    private enum class MaterialStyle {
        FROSTED_CRYSTAL,
        OBSIDIAN_GOLD,
        WARM_CERAMIC,
        CARBON_NEON,
        CUSTOM_GLASS_3D
    }

    private val style: MaterialStyle = when (themeId) {
        KeyboardThemes.CUBE_FROSTED_CRYSTAL.id -> MaterialStyle.FROSTED_CRYSTAL
        KeyboardThemes.CUBE_OBSIDIAN_GOLD.id -> MaterialStyle.OBSIDIAN_GOLD
        KeyboardThemes.CUBE_WARM_CERAMIC.id -> MaterialStyle.WARM_CERAMIC
        KeyboardThemes.CUBE_CARBON_EMERALD.id -> MaterialStyle.CARBON_NEON
        else -> MaterialStyle.CUSTOM_GLASS_3D
    }

    private val isDefaultCrystalAccent: Boolean =
        style == MaterialStyle.FROSTED_CRYSTAL && (accentArgb and 0x00FFFFFF) == 0x38BDF8

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
    }

    private val glowRect = RectF()
    private val keyRect = RectF()
    private val borderRect = RectF()

    private var tiltX: Float = 0f
    private var tiltY: Float = 0f

    fun updateTilt(tx: Float, ty: Float) {
        val nx = tx.coerceIn(-1f, 1f)
        val ny = ty.coerceIn(-1f, 1f)
        if (kotlin.math.abs(nx - tiltX) >= 0.03f || kotlin.math.abs(ny - tiltY) >= 0.03f) {
            tiltX = nx
            tiltY = ny
            invalidateSelf()
        }
    }

    private fun dp(value: Float): Float = value * density

    private fun withAlpha(argb: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    private fun shiftColor(argb: Int, factor: Float, alphaOverride: Int = Color.alpha(argb)): Int {
        val r = (Color.red(argb) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(argb) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(argb) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alphaOverride.coerceIn(0, 255), r, g, b)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return

        val left = b.left.toFloat()
        val top = b.top.toFloat()
        val right = b.right.toFloat()
        val bottom = b.bottom.toFloat()

        // 1. انحناء زوايا ميكانيكي مستطيل (8dp افتراضياً أو حسب اختيار المستخدم)
        val rad = cornerRadiusPx.coerceAtLeast(dp(2f))

        // مستطيل الزر الأساسي (مع إزاحة 1dp للأسفل عند الضغط)
        val pressY = if (isPressed) dp(1f) else 0f
        keyRect.set(
            left + dp(0.5f),
            top + dp(0.5f) + pressY,
            right - dp(0.5f),
            bottom - dp(1.5f) + pressY
        )
        if (keyRect.height() < dp(8f)) {
            keyRect.set(left, top, right, bottom)
        }

        // 2. التوهج السفلي الخارجي (Outer Glow) باستخدام BlurMaskFilter بنصف قطر 12dp وإزاحة 3dp للأسفل
        drawOuterGlow(canvas, rad)

        // 3. جسم الزر الزجاجي الشفاف (يتبع ألوان الثيم واللون المميّز المختار بدقة)
        drawGlassBody(canvas, rad)

        // 4. حد واحد رفيع جداً (1dp) بتدرج شفاف (أبيض علوي -> جوانب 10% -> لون التوهج سفلي)
        drawGradientRim(canvas, rad)
    }

    private fun drawOuterGlow(canvas: Canvas, rad: Float) {
        val enterBlue = Color.rgb(0x02, 0x84, 0xC7) // #0284C7

        val blurRadiusDp: Float
        val glowColor: Int
        val glowAlpha: Int

        when {
            style == MaterialStyle.OBSIDIAN_GOLD && !isAccent && !isPressed -> {
                blurRadiusDp = 10f
                glowColor = Color.BLACK
                glowAlpha = 195
            }
            style == MaterialStyle.WARM_CERAMIC && !isAccent && !isPressed -> {
                blurRadiusDp = 9f
                glowColor = Color.rgb(74, 55, 40)
                glowAlpha = 85
            }
            !isDark && !isAccent && !isPressed -> {
                // الثيمات الفاتحة: ظل ناعم دافئ بدلاً من توهّج ساطع
                blurRadiusDp = 9f
                glowColor = Color.rgb(55, 65, 81)
                glowAlpha = 72
            }
            else -> {
                // الثيمات الداكنة + الكريستال + النيون + أي لون مميّز يختاره المستخدم
                blurRadiusDp = if (isAccent || isPressed) 14f else 12f
                glowColor = if (isAccent && isDefaultCrystalAccent) enterBlue else accentArgb
                glowAlpha = when {
                    isPressed -> 220 // ~86% عند الضغط
                    isAccent -> 205  // ~80% لزر الإدخال
                    else -> 140      // 55% افتراضياً
                }
            }
        }

        glowPaint.color = withAlpha(glowColor, glowAlpha)
        glowPaint.maskFilter = BlurMaskFilter(dp(blurRadiusDp), BlurMaskFilter.Blur.NORMAL)

        glowRect.set(
            keyRect.left + dp(1f),
            keyRect.top + dp(3f),
            keyRect.right - dp(1f),
            keyRect.bottom + dp(3f)
        )
        canvas.drawRoundRect(glowRect, rad, rad, glowPaint)
        glowPaint.maskFilter = null
    }

    private fun drawGlassBody(canvas: Canvas, rad: Float) {
        val topColor: Int
        val bottomColor: Int

        when {
            isAccent && isDefaultCrystalAccent -> {
                // زر الإدخال في الكريستال الافتراضي: #0284C7 إلى #2563EB
                topColor = if (isPressed) Color.rgb(0x38, 0xBD, 0xF8) else Color.rgb(0x02, 0x84, 0xC7)
                bottomColor = if (isPressed) Color.rgb(0x02, 0x84, 0xC7) else Color.rgb(0x25, 0x63, 0xEB)
            }
            isAccent && style == MaterialStyle.OBSIDIAN_GOLD -> {
                topColor = shiftColor(accentArgb, 1.18f, 255)
                bottomColor = shiftColor(accentArgb, 0.72f, 255)
            }
            isAccent -> {
                // زر الإدخال لأي ثيم أو لون مميّز يختاره المستخدم
                topColor = shiftColor(accentArgb, if (isPressed) 1.24f else 1.12f, 250)
                bottomColor = shiftColor(accentArgb, if (isPressed) 0.92f else 0.78f, 255)
            }
            style == MaterialStyle.FROSTED_CRYSTAL -> {
                // زجاج الكريستال الشفاف: #1E293B (65%) بالأعلى إلى #0F172A (85%) بالأسفل
                topColor = if (isPressed) Color.argb(195, 0x28, 0x3D, 0x56) else Color.argb(166, 0x1E, 0x29, 0x3B)
                bottomColor = if (isPressed) Color.argb(230, 0x14, 0x26, 0x3E) else Color.argb(217, 0x0F, 0x17, 0x2A)
            }
            style == MaterialStyle.OBSIDIAN_GOLD -> {
                topColor = if (isPressed) Color.argb(225, 0x3A, 0x32, 0x24) else Color.argb(225, 0x28, 0x24, 0x20)
                bottomColor = if (isPressed) Color.argb(242, 0x22, 0x1D, 0x14) else Color.argb(245, 0x14, 0x12, 0x10)
            }
            style == MaterialStyle.CARBON_NEON -> {
                topColor = if (isPressed) shiftColor(fillArgb, 1.35f, 200) else Color.argb(175, 0x16, 0x22, 0x1E)
                bottomColor = if (isPressed) shiftColor(fillArgb, 0.95f, 232) else Color.argb(225, 0x0A, 0x11, 0x0E)
            }
            !isDark -> {
                // الثيمات الفاتحة والخزف الدافئ: جسم زجاجي/خزفي فاتح يعكس لون الثيم الفعلي
                topColor = shiftColor(fillArgb, 1.04f, 244)
                bottomColor = shiftColor(fillArgb, 0.93f, 250)
            }
            else -> {
                // أي ثيم داكن آخر (مثل تيتانيوم معدني، وردي منتصف الليل، السبج، إلخ): يعكس fillArgb الفعلي بشفافية زجاجية!
                topColor = shiftColor(fillArgb, if (isPressed) 1.25f else 1.05f, if (isPressed) 200 else 172)
                bottomColor = shiftColor(fillArgb, if (isPressed) 0.92f else 0.72f, if (isPressed) 232 else 220)
            }
        }

        val shiftX = tiltX * keyRect.width() * 0.42f
        val shiftY = tiltY * keyRect.height() * 0.24f
        bodyPaint.shader = LinearGradient(
            keyRect.centerX() + shiftX, keyRect.top + shiftY,
            keyRect.centerX() - shiftX, keyRect.bottom - shiftY,
            intArrayOf(topColor, bottomColor),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(keyRect, rad, rad, bodyPaint)
        bodyPaint.shader = null
    }

    private fun drawGradientRim(canvas: Canvas, rad: Float) {
        val topStroke: Int
        val sideStroke: Int
        val bottomStroke: Int

        when {
            isAccent -> {
                // زر الإدخال: حد علوي أبيض لامع يتلاشى للجوانب ثم لون الزر المميّز بالأسفل
                topStroke = Color.argb(205, 255, 255, 255)
                sideStroke = Color.argb(46, 255, 255, 255)
                bottomStroke = withAlpha(accentArgb, 200)
            }
            !isDark -> {
                topStroke = Color.argb(225, 255, 255, 255)
                sideStroke = Color.argb(40, 120, 110, 100)
                bottomStroke = Color.argb(120, 120, 110, 100)
            }
            else -> {
                // حد واحد رفيع (1dp): أبيض 45% بالأعلى -> 10% بالجوانب -> اللون المميّز 60% بالأسفل
                topStroke = Color.argb(if (isPressed) 160 else 115, 255, 255, 255)
                sideStroke = Color.argb(26, 255, 255, 255)
                bottomStroke = withAlpha(accentArgb, if (isPressed) 235 else 153)
            }
        }

        val strokePx = if (customBorderPx > dp(1.2f)) customBorderPx else dp(1f)
        borderPaint.strokeWidth = strokePx
        val rimShiftX = tiltX * keyRect.width() * 0.55f
        val rimShiftY = tiltY * keyRect.height() * 0.30f
        borderPaint.shader = LinearGradient(
            keyRect.centerX() + rimShiftX, keyRect.top + rimShiftY,
            keyRect.centerX() - rimShiftX, keyRect.bottom - rimShiftY,
            intArrayOf(topStroke, sideStroke, sideStroke, bottomStroke),
            floatArrayOf(0f, 0.38f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
        val half = strokePx * 0.5f
        borderRect.set(
            keyRect.left + half,
            keyRect.top + half,
            keyRect.right - half,
            keyRect.bottom - half
        )
        canvas.drawRoundRect(borderRect, rad, rad, borderPaint)
        borderPaint.shader = null
    }

    override fun setAlpha(alpha: Int) {
        glowPaint.alpha = alpha
        bodyPaint.alpha = alpha
        borderPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        glowPaint.colorFilter = colorFilter
        bodyPaint.colorFilter = colorFilter
        borderPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
