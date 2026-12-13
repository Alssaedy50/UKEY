package com.example.keyboard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.max
import kotlin.math.min

/**
 * محرك رسم ثلاثي الأبعاد حقيقي لمفاتيح المكعبات المنحوتة (Sculpted 3D Keycaps)
 * يرسم 7 طبقات إضاءة وهندسة فيزيائية مباشرة على Canvas بتسريع العتاد الكامل:
 * 1. ظل محيطي عميق أو توهّج سفلي مشع (كريستال / نيون)
 * 2. جسم المكعب الجانبي والسفلي المجسّم بتدرّج إضاءة أفقي وعمودي
 * 3. انعكاس ضوء سفلي على الجدار الجانبي (انكسار زجاجي / حافة معدنية)
 * 4. السطح العلوي الغائر قليلاً (Inset Top Face) لإظهار الحواف الأربع المائلة
 * 5. تقعّر ناعم لسطح المفتاح (Concave Finger Dish)
 * 6. لمعة استوديو مائلة للزجاج والسيراميك والذهب
 * 7. حافة علوية مضيئة (Top Specular Rim) تتلاشى للأسفل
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
        OBSIDIAN_GOLD,
        FROSTED_CRYSTAL,
        WARM_CERAMIC,
        CARBON_NEON,
        GENERIC_3D
    }

    private val style: MaterialStyle = when (themeId) {
        KeyboardThemes.CUBE_OBSIDIAN_GOLD.id -> MaterialStyle.OBSIDIAN_GOLD
        KeyboardThemes.CUBE_FROSTED_CRYSTAL.id -> MaterialStyle.FROSTED_CRYSTAL
        KeyboardThemes.CUBE_WARM_CERAMIC.id -> MaterialStyle.WARM_CERAMIC
        KeyboardThemes.CUBE_CARBON_EMERALD.id -> MaterialStyle.CARBON_NEON
        else -> MaterialStyle.GENERIC_3D
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
    }

    private val glowRect = RectF()
    private val baseRect = RectF()
    private val topRect = RectF()
    private val innerRimRect = RectF()

    private fun dp(value: Float): Float = value * density

    private fun shiftColor(argb: Int, factor: Float, alphaOverride: Int = Color.alpha(argb)): Int {
        val r = (Color.red(argb) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(argb) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(argb) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alphaOverride.coerceIn(0, 255), r, g, b)
    }

    private fun mixColor(a: Int, b: Int, ratio: Float, alphaOverride: Int = 255): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(a) * (1f - t) + Color.red(b) * t).toInt().coerceIn(0, 255)
        val g = (Color.green(a) * (1f - t) + Color.green(b) * t).toInt().coerceIn(0, 255)
        val bl = (Color.blue(a) * (1f - t) + Color.blue(b) * t).toInt().coerceIn(0, 255)
        return Color.argb(alphaOverride.coerceIn(0, 255), r, g, bl)
    }

    private fun withAlpha(argb: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return

        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val left = b.left.toFloat()
        val top = b.top.toFloat()
        val right = b.right.toFloat()
        val bottom = b.bottom.toFloat()

        val outerRad = min(cornerRadiusPx.coerceAtLeast(dp(6f)), min(w, h) * 0.42f)
        val pressDrop = if (isPressed) dp(2.4f) else 0f
        val bottomWallDepth = if (isPressed) dp(2.0f) else dp(5.4f)
        val sideBevel = dp(2.3f)
        val topBevel = dp(1.3f)

        // المستطيل الأساسي لجسم المكعب الكامل
        val shadowReserveBottom = dp(2.0f)
        baseRect.set(
            left + dp(0.6f),
            top + dp(0.5f) + pressDrop,
            right - dp(0.6f),
            bottom - shadowReserveBottom
        )
        if (baseRect.height() < dp(12f)) {
            baseRect.set(left, top, right, bottom)
        }

        // ─── الطبقة 1: التوهّج السفلي أو الظل المحيطي العميق ───
        drawAmbientShadowOrGlow(canvas, outerRad)

        // ─── الطبقة 2: جسم المكعب ثلاثي الأبعاد (الجدران الجانبية والسفلية) ───
        drawSculptedBody(canvas, outerRad)

        // ─── الطبقة 3: انعكاس الضوء على الجدار السفلي ───
        drawLowerBevelReflection(canvas, outerRad)

        // ─── الطبقة 4: السطح العلوي الغائر قليلاً (Top Keycap Face) ───
        topRect.set(
            baseRect.left + sideBevel,
            baseRect.top + topBevel,
            baseRect.right - sideBevel,
            (baseRect.bottom - bottomWallDepth).coerceAtLeast(baseRect.top + dp(8f))
        )
        val topRad = max(dp(3.5f), outerRad - dp(2.0f))
        drawTopFace(canvas, topRad)

        // ─── الطبقة 5: تقعّر سطح المفتاح الميكانيكي (Concave Dish) ───
        drawConcaveDish(canvas, topRad)

        // ─── الطبقة 6: لمعة الزجاج / المعدن المائلة ───
        drawSpecularSheen(canvas, topRad)

        // ─── الطبقة 7: الحافة العلوية المضيئة (Top Specular Rim) ───
        drawSpecularRims(canvas, outerRad, topRad)
    }

    private fun drawAmbientShadowOrGlow(canvas: Canvas, outerRad: Float) {
        val isGlowingStyle = style == MaterialStyle.FROSTED_CRYSTAL ||
            style == MaterialStyle.CARBON_NEON ||
            isPressed ||
            (isAccent && style == MaterialStyle.OBSIDIAN_GOLD)

        if (isGlowingStyle) {
            val glowColor = when {
                isPressed -> accentArgb
                style == MaterialStyle.FROSTED_CRYSTAL -> {
                    if (isAccent) accentArgb else mixColor(accentArgb, Color.rgb(125, 226, 255), 0.45f)
                }
                style == MaterialStyle.CARBON_NEON -> accentArgb
                style == MaterialStyle.OBSIDIAN_GOLD && isAccent -> accentArgb
                else -> accentArgb
            }
            val outerAlpha = when {
                isPressed -> 115
                style == MaterialStyle.FROSTED_CRYSTAL -> if (isAccent) 125 else 88
                style == MaterialStyle.CARBON_NEON -> if (isAccent) 135 else 92
                else -> 75
            }
            // هالة متدرّجة ناعمة من طبقتين بدون أي بطء برمجي
            paint.shader = null
            glowRect.set(
                baseRect.left - dp(2.2f),
                baseRect.top + dp(1.5f),
                baseRect.right + dp(2.2f),
                baseRect.bottom + dp(3.8f)
            )
            paint.color = withAlpha(glowColor, (outerAlpha * 0.42f).toInt())
            canvas.drawRoundRect(glowRect, outerRad + dp(2.5f), outerRad + dp(2.5f), paint)

            glowRect.set(
                baseRect.left - dp(0.8f),
                baseRect.top + dp(2.0f),
                baseRect.right + dp(0.8f),
                baseRect.bottom + dp(2.2f)
            )
            paint.color = withAlpha(glowColor, outerAlpha)
            canvas.drawRoundRect(glowRect, outerRad + dp(1.2f), outerRad + dp(1.2f), paint)
        } else {
            // ظل محيطي واقعي (Ambient Occlusion Drop Shadow)
            val shadowBase = if (isDark) Color.BLACK else Color.rgb(72, 52, 34)
            val shadowAlpha1 = if (isDark) 135 else 46
            val shadowAlpha2 = if (isDark) 210 else 78
            paint.shader = null

            glowRect.set(
                baseRect.left - dp(1.0f),
                baseRect.top + dp(2.0f),
                baseRect.right + dp(1.0f),
                baseRect.bottom + dp(3.2f)
            )
            paint.color = withAlpha(shadowBase, shadowAlpha1)
            canvas.drawRoundRect(glowRect, outerRad + dp(1.5f), outerRad + dp(1.5f), paint)

            glowRect.set(
                baseRect.left,
                baseRect.top + dp(1.6f),
                baseRect.right,
                baseRect.bottom + dp(1.8f)
            )
            paint.color = withAlpha(shadowBase, shadowAlpha2)
            canvas.drawRoundRect(glowRect, outerRad + dp(0.6f), outerRad + dp(0.6f), paint)
        }
    }

    private fun drawSculptedBody(canvas: Canvas, outerRad: Float) {
        val leftEdgeColor: Int
        val centerWallColor: Int
        val rightEdgeColor: Int
        val bottomTintColor: Int

        when {
            style == MaterialStyle.FROSTED_CRYSTAL && !isAccent && !isPressed -> {
                // جدار كريستالي نصف شفاف يمرّر الضوء السماوي من الأسفل
                leftEdgeColor = mixColor(fillArgb, Color.rgb(165, 224, 255), 0.34f, 225)
                centerWallColor = mixColor(fillArgb, accentArgb, 0.24f, 210)
                rightEdgeColor = mixColor(fillArgb, Color.rgb(165, 224, 255), 0.34f, 225)
                bottomTintColor = mixColor(accentArgb, Color.rgb(190, 240, 255), 0.35f, 165)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent && !isPressed -> {
                // مفتاح الإدخال الذهبي الفاخر بجدار ذهبي مصقول
                leftEdgeColor = Color.rgb(228, 186, 86)
                centerWallColor = Color.rgb(142, 102, 26)
                rightEdgeColor = Color.rgb(214, 170, 72)
                bottomTintColor = Color.rgb(92, 63, 12)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && !isPressed -> {
                // جدار سبج مطفي داكن مع حواف جانبية تلتقط إضاءة دافئة خفيفة
                leftEdgeColor = Color.rgb(54, 48, 40)
                centerWallColor = Color.rgb(18, 16, 14)
                rightEdgeColor = Color.rgb(48, 43, 36)
                bottomTintColor = Color.rgb(8, 7, 6)
            }
            style == MaterialStyle.WARM_CERAMIC && !isAccent && !isPressed -> {
                // جدار خزف كريمي دافئ بظل رملي ناعم
                leftEdgeColor = shiftColor(fillArgb, 0.90f)
                centerWallColor = shiftColor(fillArgb, 0.78f)
                rightEdgeColor = shiftColor(fillArgb, 0.88f)
                bottomTintColor = shiftColor(fillArgb, 0.70f)
            }
            style == MaterialStyle.CARBON_NEON && !isAccent && !isPressed -> {
                // جدار كربوني داكن يلتقط وهجاً زمردياً خفيفاً على الحواف
                leftEdgeColor = mixColor(shiftColor(fillArgb, 0.72f), accentArgb, 0.18f)
                centerWallColor = shiftColor(fillArgb, 0.42f)
                rightEdgeColor = mixColor(shiftColor(fillArgb, 0.72f), accentArgb, 0.18f)
                bottomTintColor = mixColor(Color.rgb(4, 10, 8), accentArgb, 0.24f)
            }
            else -> {
                // لأي ثيم مخصّص أو لون مميّز يختاره المستخدم
                leftEdgeColor = shiftColor(fillArgb, if (isDark) 0.88f else 0.86f)
                centerWallColor = shiftColor(fillArgb, if (isDark) 0.54f else 0.72f)
                rightEdgeColor = shiftColor(fillArgb, if (isDark) 0.84f else 0.84f)
                bottomTintColor = shiftColor(fillArgb, if (isDark) 0.40f else 0.64f)
            }
        }

        // تدرّج أفقي يبرز الحواف الجانبية المائلة للمكعب
        paint.shader = LinearGradient(
            baseRect.left, baseRect.centerY(),
            baseRect.right, baseRect.centerY(),
            intArrayOf(leftEdgeColor, centerWallColor, centerWallColor, rightEdgeColor),
            floatArrayOf(0f, 0.14f, 0.86f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(baseRect, outerRad, outerRad, paint)

        // تدرّج عمودي لإعطاء عمق حقيقي للجدار السفلي
        paint.shader = LinearGradient(
            baseRect.centerX(), baseRect.top,
            baseRect.centerX(), baseRect.bottom,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, withAlpha(bottomTintColor, 180)),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(baseRect, outerRad, outerRad, paint)
        paint.shader = null
    }

    private fun drawLowerBevelReflection(canvas: Canvas, outerRad: Float) {
        if (style == MaterialStyle.FROSTED_CRYSTAL) {
            // انعكاس ثلجي مضيء داخل القاعدة السفلية للكريستال
            val glowBeam = if (isAccent) Color.rgb(186, 234, 255) else mixColor(accentArgb, Color.WHITE, 0.45f)
            paint.shader = LinearGradient(
                baseRect.centerX(), baseRect.bottom,
                baseRect.centerX(), baseRect.bottom - dp(7f),
                intArrayOf(withAlpha(glowBeam, if (isAccent) 190 else 155), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(baseRect, outerRad, outerRad, paint)
            paint.shader = null
        } else if (style == MaterialStyle.CARBON_NEON && !isAccent) {
            paint.shader = LinearGradient(
                baseRect.centerX(), baseRect.bottom,
                baseRect.centerX(), baseRect.bottom - dp(5.5f),
                intArrayOf(withAlpha(accentArgb, 130), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(baseRect, outerRad, outerRad, paint)
            paint.shader = null
        }
    }

    private fun drawTopFace(canvas: Canvas, topRad: Float) {
        val topLight: Int
        val midColor: Int
        val bottomShade: Int

        when {
            style == MaterialStyle.FROSTED_CRYSTAL && !isAccent && !isPressed -> {
                topLight = Color.argb(192, 118, 154, 184)
                midColor = Color.argb(176, 62, 92, 120)
                bottomShade = Color.argb(198, 42, 70, 98)
            }
            style == MaterialStyle.FROSTED_CRYSTAL && isAccent && !isPressed -> {
                topLight = mixColor(fillArgb, Color.rgb(147, 218, 255), 0.35f)
                midColor = fillArgb
                bottomShade = shiftColor(fillArgb, 0.72f)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent && !isPressed -> {
                // ذهب معدني لامع على زر الإدخال
                topLight = Color.rgb(252, 232, 164)
                midColor = Color.rgb(219, 179, 78)
                bottomShade = Color.rgb(176, 132, 38)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && !isPressed -> {
                // سبج مطفي ناعم بإضاءة استوديو دافئة من الأعلى
                topLight = Color.rgb(58, 53, 47)
                midColor = Color.rgb(34, 31, 28)
                bottomShade = Color.rgb(22, 20, 18)
            }
            style == MaterialStyle.WARM_CERAMIC && !isAccent && !isPressed -> {
                topLight = Color.rgb(255, 253, 248)
                midColor = fillArgb
                bottomShade = shiftColor(fillArgb, 0.94f)
            }
            style == MaterialStyle.CARBON_NEON && !isAccent && !isPressed -> {
                topLight = shiftColor(fillArgb, 1.48f)
                midColor = fillArgb
                bottomShade = shiftColor(fillArgb, 0.78f)
            }
            else -> {
                topLight = if (isDark) mixColor(fillArgb, Color.WHITE, 0.16f) else mixColor(fillArgb, Color.WHITE, 0.30f)
                midColor = fillArgb
                bottomShade = shiftColor(fillArgb, if (isDark) 0.82f else 0.92f)
            }
        }

        paint.shader = LinearGradient(
            topRect.centerX(), topRect.top,
            topRect.centerX(), topRect.bottom,
            intArrayOf(topLight, midColor, bottomShade),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(topRect, topRad, topRad, paint)
        paint.shader = null
    }

    private fun drawConcaveDish(canvas: Canvas, topRad: Float) {
        val radius = max(topRect.width(), topRect.height()) * 0.65f
        if (radius <= 1f) return
        val dishCenterAlpha = when {
            style == MaterialStyle.FROSTED_CRYSTAL -> 24
            style == MaterialStyle.WARM_CERAMIC -> 14
            isDark -> 46
            else -> 18
        }
        val dishColor = if (isDark || isAccent) Color.BLACK else Color.rgb(120, 95, 70)
        paint.shader = RadialGradient(
            topRect.centerX(),
            topRect.centerY() + dp(1.2f),
            radius,
            intArrayOf(withAlpha(dishColor, dishCenterAlpha), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(topRect, topRad, topRad, paint)
        paint.shader = null
    }

    private fun drawSpecularSheen(canvas: Canvas, topRad: Float) {
        val sheenAlpha = when {
            style == MaterialStyle.FROSTED_CRYSTAL -> if (isAccent) 88 else 72
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent -> 95
            style == MaterialStyle.WARM_CERAMIC -> 60
            else -> 26
        }
        paint.shader = LinearGradient(
            topRect.left, topRect.top,
            topRect.left + topRect.width() * 0.65f, topRect.top + topRect.height() * 0.72f,
            intArrayOf(Color.argb(sheenAlpha, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(topRect, topRad, topRad, paint)
        paint.shader = null
    }

    private fun drawSpecularRims(canvas: Canvas, outerRad: Float, topRad: Float) {
        // 1. حافة علوية مضيئة حول السطح العلوي (أهم عنصر لإبراز البعد الثالث)
        val topRimBright: Int
        val topRimFade: Int
        when {
            isPressed -> {
                topRimBright = withAlpha(accentArgb, 235)
                topRimFade = withAlpha(accentArgb, 95)
            }
            style == MaterialStyle.FROSTED_CRYSTAL -> {
                topRimBright = Color.argb(215, 225, 246, 255)
                topRimFade = Color.argb(120, 125, 211, 252)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent -> {
                topRimBright = Color.argb(230, 255, 246, 205)
                topRimFade = Color.argb(90, 165, 118, 28)
            }
            style == MaterialStyle.OBSIDIAN_GOLD -> {
                topRimBright = Color.argb(95, 224, 198, 138)
                topRimFade = Color.argb(30, 0, 0, 0)
            }
            style == MaterialStyle.CARBON_NEON -> {
                topRimBright = withAlpha(accentArgb, 165)
                topRimFade = withAlpha(accentArgb, 55)
            }
            style == MaterialStyle.WARM_CERAMIC -> {
                topRimBright = Color.argb(210, 255, 255, 255)
                topRimFade = Color.argb(65, 185, 165, 140)
            }
            else -> {
                topRimBright = Color.argb(if (isDark) 95 else 185, 255, 255, 255)
                topRimFade = Color.argb(if (isDark) 30 else 55, 0, 0, 0)
            }
        }

        strokePaint.strokeWidth = max(dp(1.1f), customBorderPx * 0.7f)
        strokePaint.shader = LinearGradient(
            topRect.centerX(), topRect.top,
            topRect.centerX(), topRect.bottom,
            intArrayOf(topRimBright, topRimFade),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        innerRimRect.set(
            topRect.left + strokePaint.strokeWidth * 0.5f,
            topRect.top + strokePaint.strokeWidth * 0.5f,
            topRect.right - strokePaint.strokeWidth * 0.5f,
            topRect.bottom - strokePaint.strokeWidth * 0.5f
        )
        canvas.drawRoundRect(innerRimRect, topRad, topRad, strokePaint)

        // 2. حافة خارجية دقيقة للمكعب الكامل لإبراز الحواف الزجاجية أو حدود المستخدم المخصّصة
        val outerStrokeAlpha = when {
            style == MaterialStyle.FROSTED_CRYSTAL -> 145
            style == MaterialStyle.CARBON_NEON -> 115
            style == MaterialStyle.OBSIDIAN_GOLD && !isAccent -> 65
            customBorderPx > 0f -> 120
            else -> 0
        }
        if (outerStrokeAlpha > 0) {
            val outerColor = when (style) {
                MaterialStyle.FROSTED_CRYSTAL -> Color.rgb(190, 236, 255)
                MaterialStyle.CARBON_NEON -> accentArgb
                MaterialStyle.OBSIDIAN_GOLD -> Color.rgb(120, 102, 68)
                else -> accentArgb
            }
            strokePaint.shader = null
            strokePaint.strokeWidth = max(dp(0.85f), customBorderPx * 0.65f)
            strokePaint.color = withAlpha(outerColor, outerStrokeAlpha)
            canvas.drawRoundRect(baseRect, outerRad, outerRad, strokePaint)
        }
        strokePaint.shader = null
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
