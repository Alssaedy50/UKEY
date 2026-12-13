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
 * باستخدام BlurMaskFilter (12dp) للتوهج السفلي الخارجي + جسم زجاجي داكن شبه شفاف
 * + حد واحد رفيع (1dp) بتدرج شفاف (أبيض علوي 45% -> جوانب 10% -> سماوي سفلي 60%)
 * مع دعم كامل لثيمات المكعبات الأربعة وحالة الضغط الواقعية.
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
        GENERIC_GLASS_3D
    }

    private val style: MaterialStyle = when (themeId) {
        KeyboardThemes.CUBE_FROSTED_CRYSTAL.id -> MaterialStyle.FROSTED_CRYSTAL
        KeyboardThemes.CUBE_OBSIDIAN_GOLD.id -> MaterialStyle.OBSIDIAN_GOLD
        KeyboardThemes.CUBE_WARM_CERAMIC.id -> MaterialStyle.WARM_CERAMIC
        KeyboardThemes.CUBE_CARBON_EMERALD.id -> MaterialStyle.CARBON_NEON
        else -> MaterialStyle.GENERIC_GLASS_3D
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
    }

    private val glowRect = RectF()
    private val keyRect = RectF()
    private val borderRect = RectF()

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

        // 1. انحناء زوايا ميكانيكي مستطيل (8dp افتراضياً)
        val rad = cornerRadiusPx.coerceAtLeast(dp(4f))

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

        // 3. جسم الزر الزجاجي الشفاف (أو زر الإدخال المضيء)
        drawGlassBody(canvas, rad)

        // 4. حد واحد رفيع جداً (1dp) بتدرج شفاف (أبيض علوي 45% -> جوانب 10% -> سماوي سفلي 60%)
        drawGradientRim(canvas, rad)
    }

    private fun drawOuterGlow(canvas: Canvas, rad: Float) {
        val cyanBright = Color.rgb(0x38, 0xBD, 0xF8) // #38BDF8
        val enterBlue = Color.rgb(0x02, 0x84, 0xC7)  // #0284C7

        val blurRadiusDp: Float
        val glowColor: Int
        val glowAlpha: Int

        when {
            style == MaterialStyle.OBSIDIAN_GOLD && !isAccent && !isPressed -> {
                blurRadiusDp = 10f
                glowColor = Color.BLACK
                glowAlpha = 195
            }
            style == MaterialStyle.OBSIDIAN_GOLD && (isAccent || isPressed) -> {
                blurRadiusDp = 13f
                glowColor = accentArgb
                glowAlpha = if (isPressed) 205 else 165
            }
            style == MaterialStyle.WARM_CERAMIC -> {
                blurRadiusDp = 9f
                glowColor = if (isPressed || isAccent) accentArgb else Color.rgb(74, 55, 40)
                glowAlpha = if (isPressed) 140 else if (isAccent) 115 else 85
            }
            style == MaterialStyle.CARBON_NEON -> {
                blurRadiusDp = if (isAccent || isPressed) 14f else 12f
                glowColor = accentArgb
                glowAlpha = when {
                    isPressed -> 215 // ~84% عند الضغط
                    isAccent -> 200  // ~78% لزر الإدخال
                    else -> 140      // 55% افتراضياً
                }
            }
            else -> {
                // الزجاج السماوي ثلاثي الأبعاد (Frosted Crystal & Generic Glass 3D)
                blurRadiusDp = if (isAccent || isPressed) 14f else 12f
                glowColor = if (isAccent) enterBlue else cyanBright
                glowAlpha = when {
                    isPressed -> 220 // زيادة واضحة لسطوع التوهج عند الضغط
                    isAccent -> 205  // توهج خارجي أقوى لزر الإدخال
                    else -> 140      // 55% شفافية بالضبط (#38BDF8)
                }
            }
        }

        glowPaint.color = withAlpha(glowColor, glowAlpha)
        glowPaint.maskFilter = BlurMaskFilter(dp(blurRadiusDp), BlurMaskFilter.Blur.NORMAL)

        // إزاحة التوهج للأسفل بمقدار 3dp لتبدو الإضاءة خارجة من تحت الزر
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
            isAccent && (style == MaterialStyle.FROSTED_CRYSTAL || style == MaterialStyle.GENERIC_GLASS_3D) -> {
                // زر الإدخال: تدرج أزرق ساطع (#0284C7 إلى #2563EB)
                topColor = if (isPressed) Color.rgb(0x38, 0xBD, 0xF8) else Color.rgb(0x02, 0x84, 0xC7)
                bottomColor = if (isPressed) Color.rgb(0x02, 0x84, 0xC7) else Color.rgb(0x25, 0x63, 0xEB)
            }
            isAccent && style == MaterialStyle.OBSIDIAN_GOLD -> {
                topColor = Color.rgb(0xF5, 0xD6, 0x7A)
                bottomColor = Color.rgb(0xB8, 0x86, 0x1E)
            }
            isAccent -> {
                topColor = shiftColor(accentArgb, 1.15f, 245)
                bottomColor = shiftColor(accentArgb, 0.80f, 255)
            }
            style == MaterialStyle.FROSTED_CRYSTAL || style == MaterialStyle.GENERIC_GLASS_3D -> {
                // جسم زجاجي داكن شبه شفاف: من #1E293B (65%) في الأعلى إلى #0F172A (85%) في الأسفل
                topColor = if (isPressed) {
                    Color.argb(195, 0x28, 0x3D, 0x56)
                } else {
                    Color.argb(166, 0x1E, 0x29, 0x3B)
                }
                bottomColor = if (isPressed) {
                    Color.argb(230, 0x14, 0x26, 0x3E)
                } else {
                    Color.argb(217, 0x0F, 0x17, 0x2A)
                }
            }
            style == MaterialStyle.OBSIDIAN_GOLD -> {
                topColor = if (isPressed) Color.argb(220, 0x3A, 0x32, 0x24) else Color.argb(225, 0x28, 0x24, 0x20)
                bottomColor = if (isPressed) Color.argb(240, 0x22, 0x1D, 0x14) else Color.argb(245, 0x14, 0x12, 0x10)
            }
            style == MaterialStyle.CARBON_NEON -> {
                topColor = if (isPressed) Color.argb(195, 0x18, 0x38, 0x2C) else Color.argb(175, 0x16, 0x22, 0x1E)
                bottomColor = if (isPressed) Color.argb(230, 0x0C, 0x22, 0x1A) else Color.argb(225, 0x0A, 0x11, 0x0E)
            }
            style == MaterialStyle.WARM_CERAMIC -> {
                topColor = Color.argb(245, 0xFF, 0xFD, 0xF8)
                bottomColor = Color.argb(250, 0xEC, 0xE2, 0xD2)
            }
            else -> {
                topColor = withAlpha(fillArgb, 175)
                bottomColor = withAlpha(shiftColor(fillArgb, 0.78f), 220)
            }
        }

        bodyPaint.shader = LinearGradient(
            keyRect.centerX(), keyRect.top,
            keyRect.centerX(), keyRect.bottom,
            intArrayOf(topColor, bottomColor),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(keyRect, rad, rad, bodyPaint)
        bodyPaint.shader = null
    }

    private fun drawGradientRim(canvas: Canvas, rad: Float) {
        val cyanBright = Color.rgb(0x38, 0xBD, 0xF8) // #38BDF8

        val topStroke: Int
        val sideStroke: Int
        val bottomStroke: Int

        when {
            isAccent && (style == MaterialStyle.FROSTED_CRYSTAL || style == MaterialStyle.GENERIC_GLASS_3D) -> {
                // زر الإدخال: حد علوي أبيض لامع يتلاشى للجوانب ثم أزرق سماوي سفلي
                topStroke = Color.argb(200, 255, 255, 255)   // 78% أبيض لامع
                sideStroke = Color.argb(46, 255, 255, 255)   // 18%
                bottomStroke = withAlpha(cyanBright, 195)    // 76% سماوي
            }
            style == MaterialStyle.OBSIDIAN_GOLD -> {
                topStroke = if (isAccent) Color.argb(215, 255, 248, 210) else Color.argb(110, 235, 208, 137)
                sideStroke = Color.argb(26, 255, 255, 255)
                bottomStroke = withAlpha(accentArgb, if (isPressed || isAccent) 190 else 95)
            }
            style == MaterialStyle.CARBON_NEON -> {
                topStroke = Color.argb(115, 255, 255, 255)
                sideStroke = Color.argb(26, 255, 255, 255)
                bottomStroke = withAlpha(accentArgb, if (isPressed) 225 else 153)
            }
            style == MaterialStyle.WARM_CERAMIC -> {
                topStroke = Color.argb(220, 255, 255, 255)
                sideStroke = Color.argb(45, 180, 160, 135)
                bottomStroke = Color.argb(120, 148, 128, 104)
            }
            else -> {
                // حد واحد رفيع جداً (1dp): أبيض 45% بالأعلى -> 10% بالجوانب -> #38BDF8 60% بالأسفل
                topStroke = Color.argb(if (isPressed) 155 else 115, 255, 255, 255)
                sideStroke = Color.argb(26, 255, 255, 255)
                bottomStroke = withAlpha(cyanBright, if (isPressed) 235 else 153)
            }
        }

        val strokePx = if (customBorderPx > dp(1.2f)) customBorderPx else dp(1f)
        borderPaint.strokeWidth = strokePx
        borderPaint.shader = LinearGradient(
            keyRect.centerX(), keyRect.top,
            keyRect.centerX(), keyRect.bottom,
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
