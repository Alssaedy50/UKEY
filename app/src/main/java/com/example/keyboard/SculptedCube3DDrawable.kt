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
 * محرك رسم مكعبات ثلاثية الأبعاد واقعية (Photorealistic Sculpted 3D Keycaps)
 * بدون إطارات مزدوجة أو شكل كبسولي — زوايا مكعّبة متناسقة، جدار سفلي ثلاثي الأبعاد
 * واضح، إضاءة علوية استوديو، حافة انكسار دقيقة بين السطح العلوي والجدار الأمامي،
 * وتوهّج سفلي مركّز أسفل القاعدة فقط (للكريستال والنيون).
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

    private val shadowRect = RectF()
    private val baseRect = RectF()
    private val topRect = RectF()
    private val rimRect = RectF()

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

        // زوايا مكعّبة حقيقية (لا تتحول أبداً إلى كبسولة مع الحروف الضيقة)
        val maxCubeRad = min(w, h) * 0.24f
        val outerRad = cornerRadiusPx.coerceIn(dp(3.5f), maxCubeRad.coerceAtLeast(dp(4.5f)))

        val pressDrop = if (isPressed) dp(2.8f) else 0f
        val bottomWallDepth = if (isPressed) dp(1.8f) else dp(5.8f)
        val sideBevel = dp(1.3f)
        val topBevel = dp(0.5f)
        val shadowReserveBottom = dp(1.8f)

        baseRect.set(
            left + dp(0.3f),
            top + dp(0.4f) + pressDrop,
            right - dp(0.3f),
            bottom - shadowReserveBottom
        )
        if (baseRect.height() < dp(12f)) {
            baseRect.set(left, top, right, bottom)
        }

        // 1. الظل الأرضي أو التوهّج السفلي (يتركّز أسفل القاعدة فقط وليس حول الأعلى)
        drawBottomShadowOrGlow(canvas, outerRad)

        // 2. الجدار الجانبي والسفلي المجسّم (3D Extruded Skirt)
        draw3DSkirt(canvas, outerRad)

        // 3. السطح العلوي للمكعب (Inset Top Face — واسع ومريح مع كشف الجدار السفلي)
        topRect.set(
            baseRect.left + sideBevel,
            baseRect.top + topBevel,
            baseRect.right - sideBevel,
            (baseRect.bottom - bottomWallDepth).coerceAtLeast(baseRect.top + dp(8f))
        )
        val topRad = max(dp(2.8f), outerRad - dp(1.0f))
        drawTopSurface(canvas, topRad)

        // 4. تقعّر خفيف جداً في المنتصف لإحساس المفتاح الميكانيكي الحقيقي
        drawSubtleConcaveDish(canvas, topRad)

        // 5. لمعة زجاجية/معدنية مائلة ناعمة (بدون تشويش)
        drawStudioSheen(canvas, topRad)

        // 6. إضاءة الحافة العلوية فقط + خط الانكسار الدقيق بين السطح والجدار السفلي
        drawTopHighlightAndCrease(canvas, topRad)
    }

    private fun drawBottomShadowOrGlow(canvas: Canvas, outerRad: Float) {
        val isBottomGlow = style == MaterialStyle.FROSTED_CRYSTAL ||
            style == MaterialStyle.CARBON_NEON ||
            (style == MaterialStyle.OBSIDIAN_GOLD && isAccent) ||
            isPressed

        if (isBottomGlow) {
            val glowColor = when {
                isPressed -> accentArgb
                style == MaterialStyle.FROSTED_CRYSTAL ->
                    if (isAccent) accentArgb else mixColor(accentArgb, Color.rgb(140, 232, 255), 0.50f)
                style == MaterialStyle.CARBON_NEON -> accentArgb
                else -> accentArgb
            }
            val glowAlpha = when {
                isPressed -> 130
                style == MaterialStyle.FROSTED_CRYSTAL -> if (isAccent) 140 else 110
                style == MaterialStyle.CARBON_NEON -> if (isAccent) 145 else 105
                else -> 85
            }

            // توهّج سفلي فقط ينبعث من أسفل قاعدة المكعب (مثل صورة الكريستال والنيون تماماً)
            shadowRect.set(
                baseRect.left - dp(1.5f),
                baseRect.bottom - dp(7f),
                baseRect.right + dp(1.5f),
                baseRect.bottom + dp(3.4f)
            )
            paint.shader = LinearGradient(
                shadowRect.centerX(), shadowRect.top,
                shadowRect.centerX(), shadowRect.bottom,
                intArrayOf(
                    Color.TRANSPARENT,
                    withAlpha(glowColor, glowAlpha),
                    withAlpha(glowColor, (glowAlpha * 0.35f).toInt()),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 0.82f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(shadowRect, outerRad + dp(2f), outerRad + dp(2f), paint)
            paint.shader = null
        } else {
            // ظل أرضي واقعي أسفل المكعب فقط
            val shadowBase = if (isDark) Color.BLACK else Color.rgb(68, 48, 30)
            val a1 = if (isDark) 215 else 72
            shadowRect.set(
                baseRect.left + dp(0.5f),
                baseRect.bottom - dp(5f),
                baseRect.right - dp(0.5f),
                baseRect.bottom + dp(2.4f)
            )
            paint.shader = LinearGradient(
                shadowRect.centerX(), shadowRect.top,
                shadowRect.centerX(), shadowRect.bottom,
                intArrayOf(Color.TRANSPARENT, withAlpha(shadowBase, a1), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(shadowRect, outerRad, outerRad, paint)
            paint.shader = null
        }
    }

    private fun draw3DSkirt(canvas: Canvas, outerRad: Float) {
        val sideLit: Int
        val centerWall: Int
        val lowerEdge: Int

        when {
            style == MaterialStyle.FROSTED_CRYSTAL && !isAccent && !isPressed -> {
                // قاعدة كريستال ثلجية مضيئة من الأسفل بانكسار سماوي ناعم
                sideLit = Color.argb(215, 130, 186, 224)
                centerWall = Color.argb(220, 68, 128, 168)
                lowerEdge = Color.argb(235, 132, 218, 255)
            }
            style == MaterialStyle.FROSTED_CRYSTAL && isAccent && !isPressed -> {
                sideLit = mixColor(fillArgb, Color.rgb(160, 224, 255), 0.35f)
                centerWall = shiftColor(fillArgb, 0.65f)
                lowerEdge = mixColor(fillArgb, Color.rgb(140, 220, 255), 0.50f)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent && !isPressed -> {
                // جدار زر الإدخال الذهبي المصقول
                sideLit = Color.rgb(218, 174, 72)
                centerWall = Color.rgb(138, 98, 22)
                lowerEdge = Color.rgb(92, 62, 10)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && !isPressed -> {
                // جدار سبج داكن متباين بوضوح عن السطح العلوي وعن خلفية اللوحة
                sideLit = Color.rgb(46, 41, 35)
                centerWall = Color.rgb(16, 14, 12)
                lowerEdge = Color.rgb(9, 8, 7)
            }
            style == MaterialStyle.WARM_CERAMIC && !isAccent && !isPressed -> {
                sideLit = Color.rgb(224, 212, 194)
                centerWall = Color.rgb(194, 179, 157)
                lowerEdge = Color.rgb(168, 151, 129)
            }
            style == MaterialStyle.CARBON_NEON && !isAccent && !isPressed -> {
                sideLit = mixColor(Color.rgb(26, 34, 30), accentArgb, 0.22f)
                centerWall = Color.rgb(10, 15, 13)
                lowerEdge = mixColor(Color.rgb(8, 24, 18), accentArgb, 0.42f)
            }
            else -> {
                sideLit = shiftColor(fillArgb, if (isDark) 0.78f else 0.84f)
                centerWall = shiftColor(fillArgb, if (isDark) 0.52f else 0.70f)
                lowerEdge = shiftColor(fillArgb, if (isDark) 0.36f else 0.58f)
            }
        }

        // تدرّج أفقي يبرز استدارة الزاويتين الجانبيتين للجدار ثلاثي الأبعاد
        paint.shader = LinearGradient(
            baseRect.left, baseRect.centerY(),
            baseRect.right, baseRect.centerY(),
            intArrayOf(sideLit, centerWall, centerWall, sideLit),
            floatArrayOf(0f, 0.14f, 0.86f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(baseRect, outerRad, outerRad, paint)

        // تدرّج عمودي أسفل الجدار (ظل عميق في السبج والخزف، أو انكسار ضوئي في الكريستال والنيون)
        paint.shader = LinearGradient(
            baseRect.centerX(), baseRect.bottom - dp(7f),
            baseRect.centerX(), baseRect.bottom,
            intArrayOf(Color.TRANSPARENT, withAlpha(lowerEdge, 215)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(baseRect, outerRad, outerRad, paint)
        paint.shader = null
    }

    private fun drawTopSurface(canvas: Canvas, topRad: Float) {
        val topLight: Int
        val midColor: Int
        val bottomShade: Int

        when {
            style == MaterialStyle.FROSTED_CRYSTAL && !isAccent && !isPressed -> {
                // زجاج متجمّد نصف شفاف بإضاءة ثلجية من الأعلى
                topLight = Color.argb(198, 128, 162, 192)
                midColor = Color.argb(182, 74, 106, 134)
                bottomShade = Color.argb(202, 52, 84, 114)
            }
            style == MaterialStyle.FROSTED_CRYSTAL && isAccent && !isPressed -> {
                topLight = mixColor(fillArgb, Color.rgb(155, 224, 255), 0.32f)
                midColor = fillArgb
                bottomShade = shiftColor(fillArgb, 0.76f)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent && !isPressed -> {
                // سطح ذهبي معدني لامع على زر الإدخال
                topLight = Color.rgb(252, 232, 164)
                midColor = Color.rgb(220, 180, 78)
                bottomShade = Color.rgb(184, 140, 44)
            }
            style == MaterialStyle.OBSIDIAN_GOLD && !isPressed -> {
                // سطح سبج مطفي فاخر بتدرّج استوديو ناعم
                topLight = Color.rgb(54, 49, 43)
                midColor = Color.rgb(34, 31, 27)
                bottomShade = Color.rgb(23, 21, 18)
            }
            style == MaterialStyle.WARM_CERAMIC && !isAccent && !isPressed -> {
                topLight = Color.rgb(255, 253, 248)
                midColor = fillArgb
                bottomShade = shiftColor(fillArgb, 0.94f)
            }
            style == MaterialStyle.CARBON_NEON && !isAccent && !isPressed -> {
                topLight = shiftColor(fillArgb, 1.45f)
                midColor = fillArgb
                bottomShade = shiftColor(fillArgb, 0.80f)
            }
            else -> {
                topLight = if (isDark) mixColor(fillArgb, Color.WHITE, 0.14f) else mixColor(fillArgb, Color.WHITE, 0.25f)
                midColor = fillArgb
                bottomShade = shiftColor(fillArgb, if (isDark) 0.84f else 0.92f)
            }
        }

        paint.shader = LinearGradient(
            topRect.centerX(), topRect.top,
            topRect.centerX(), topRect.bottom,
            intArrayOf(topLight, midColor, bottomShade),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(topRect, topRad, topRad, paint)
        paint.shader = null
    }

    private fun drawSubtleConcaveDish(canvas: Canvas, topRad: Float) {
        val radius = max(topRect.width(), topRect.height()) * 0.62f
        if (radius <= 1f) return
        val alpha = when {
            style == MaterialStyle.FROSTED_CRYSTAL -> 22
            style == MaterialStyle.WARM_CERAMIC -> 14
            isDark -> 38
            else -> 16
        }
        val dishColor = if (isDark || isAccent) Color.BLACK else Color.rgb(120, 95, 70)
        paint.shader = RadialGradient(
            topRect.centerX(),
            topRect.centerY() + dp(1f),
            radius,
            intArrayOf(withAlpha(dishColor, alpha), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(topRect, topRad, topRad, paint)
        paint.shader = null
    }

    private fun drawStudioSheen(canvas: Canvas, topRad: Float) {
        val sheenAlpha = when {
            style == MaterialStyle.FROSTED_CRYSTAL -> if (isAccent) 82 else 68
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent -> 88
            style == MaterialStyle.WARM_CERAMIC -> 52
            else -> 22
        }
        paint.shader = LinearGradient(
            topRect.left, topRect.top,
            topRect.left + topRect.width() * 0.55f, topRect.top + topRect.height() * 0.65f,
            intArrayOf(Color.argb(sheenAlpha, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(topRect, topRad, topRad, paint)
        paint.shader = null
    }

    private fun drawTopHighlightAndCrease(canvas: Canvas, topRad: Float) {
        // 1. لمعة الحافة العلوية فقط (تتلاشى تماماً قبل منتصف المفتاح — لا ترسم إطاراً مزدوجاً!)
        val topRimColor = when {
            isPressed -> withAlpha(accentArgb, 185)
            style == MaterialStyle.FROSTED_CRYSTAL -> Color.argb(205, 232, 248, 255)
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent -> Color.argb(220, 255, 246, 206)
            style == MaterialStyle.OBSIDIAN_GOLD -> Color.argb(72, 224, 200, 145)
            style == MaterialStyle.CARBON_NEON -> withAlpha(accentArgb, 105)
            style == MaterialStyle.WARM_CERAMIC -> Color.argb(225, 255, 255, 255)
            else -> Color.argb(if (isDark) 68 else 185, 255, 255, 255)
        }

        strokePaint.strokeWidth = dp(1.0f)
        strokePaint.shader = LinearGradient(
            topRect.centerX(), topRect.top,
            topRect.centerX(), topRect.top + dp(6.5f),
            intArrayOf(topRimColor, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        rimRect.set(
            topRect.left + dp(0.5f),
            topRect.top + dp(0.5f),
            topRect.right - dp(0.5f),
            topRect.bottom - dp(0.5f)
        )
        canvas.drawRoundRect(rimRect, topRad, topRad, strokePaint)

        // 2. خط انكسار خفيف عند الحافة السفلية للسطح العلوي (يفصل السطح العلوي عن الجدار الأمامي)
        val creaseColor = when {
            style == MaterialStyle.FROSTED_CRYSTAL -> Color.argb(135, 195, 238, 255)
            style == MaterialStyle.OBSIDIAN_GOLD && isAccent -> Color.argb(115, 255, 238, 175)
            style == MaterialStyle.OBSIDIAN_GOLD -> Color.argb(42, 212, 175, 55)
            style == MaterialStyle.CARBON_NEON -> withAlpha(accentArgb, 85)
            style == MaterialStyle.WARM_CERAMIC -> Color.argb(90, 255, 255, 255)
            else -> Color.argb(if (isDark) 36 else 75, 255, 255, 255)
        }
        strokePaint.strokeWidth = dp(0.8f)
        strokePaint.shader = LinearGradient(
            topRect.centerX(), topRect.bottom - dp(4f),
            topRect.centerX(), topRect.bottom,
            intArrayOf(Color.TRANSPARENT, creaseColor),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rimRect, topRad, topRad, strokePaint)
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
