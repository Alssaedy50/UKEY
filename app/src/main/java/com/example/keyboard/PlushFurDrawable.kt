package com.example.keyboard

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.LruCache
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * محرك رسم الفرو ثلاثي الأبعاد (Bitmap-Cached 3D Plush Fur Engine):
 * يولّد وسائد فرو منتفخة بحواف زغبية كثيفة وظل 3D ناعم داخل هامش الزر (دون قص من النظام)،
 * ويخزّنها مؤقتاً في LruCache لأداء فائق السلاسة (60fps) أوفلاين بالكامل.
 */
object PlushFurCache {
    private val keyBitmaps = object : LruCache<String, Bitmap>(6 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    fun clearKeyCache() {
        keyBitmaps.evictAll()
    }

    fun clearAll() {
        keyBitmaps.evictAll()
        darkBoardTile = null
    }
    @Volatile
    private var darkBoardTile: Bitmap? = null

    fun getOrRenderKey(
        width: Int,
        height: Int,
        fillArgb: Int,
        isPressed: Boolean,
        cornerRadiusPx: Float,
        density: Float
    ): Bitmap? {
        if (width <= 4 || height <= 4) return null
        val qW = (width / 2) * 2
        val qH = (height / 2) * 2
        val radQ = cornerRadiusPx.toInt().coerceIn(4, 60)
        val key = "${qW}x${qH}_${fillArgb}_${if (isPressed) 1 else 0}_$radQ"
        keyBitmaps.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val bmp = renderPlushKeyBitmap(width, height, fillArgb, isPressed, cornerRadiusPx, density)
        keyBitmaps.put(key, bmp)
        return bmp
    }

    fun getDarkPlushBoardTile(density: Float): Bitmap {
        darkBoardTile?.let { if (!it.isRecycled) return it }
        val size = (96f * density).toInt().coerceIn(96, 220)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(0x0D, 0x0C, 0x1D))

        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        var seed = 0x51A7F3
        fun nextRand(): Float {
            seed = seed * 1664525 + 1013904223
            return ((seed ushr 8) and 0xFFFF) / 65535f
        }

        val count = 1350
        val minLen = 2.6f * density
        val maxLen = 6.2f * density
        for (i in 0 until count) {
            val x = nextRand() * size
            val y = nextRand() * size
            val angle = (-0.9f + nextRand() * 1.8f) + (if (i % 3 == 0) 0.6f else -0.4f)
            val len = minLen + nextRand() * (maxLen - minLen)
            val dx = cos(angle) * len
            val dy = sin(angle) * len
            val tone = nextRand()
            p.strokeWidth = (0.7f + nextRand() * 0.9f) * density
            p.color = when {
                tone < 0.34f -> Color.argb(190, 0x07, 0x06, 0x12)
                tone < 0.72f -> Color.argb(165, 0x1B, 0x19, 0x38)
                tone < 0.92f -> Color.argb(135, 0x2E, 0x2B, 0x57)
                else -> Color.argb(105, 0x5B, 0x56, 0x8F)
            }
            // رسم ملتف (Tileable) عند الحواف حتى لا تظهر فواصل
            for (ox in -1..1) {
                for (oy in -1..1) {
                    val sx = x + ox * size
                    val sy = y + oy * size
                    if (sx + maxLen >= 0 && sx - maxLen <= size && sy + maxLen >= 0 && sy - maxLen <= size) {
                        c.drawLine(sx, sy, sx + dx, sy + dy, p)
                    }
                }
            }
        }
        darkBoardTile = bmp
        return bmp
    }

    private fun blend(c1: Int, c2: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val inv = 1f - r
        val red = (Color.red(c1) * inv + Color.red(c2) * r).toInt().coerceIn(0, 255)
        val green = (Color.green(c1) * inv + Color.green(c2) * r).toInt().coerceIn(0, 255)
        val blue = (Color.blue(c1) * inv + Color.blue(c2) * r).toInt().coerceIn(0, 255)
        val alpha = (Color.alpha(c1) * inv + Color.alpha(c2) * r).toInt().coerceIn(0, 255)
        return Color.argb(alpha, red, green, blue)
    }

    private fun renderPlushKeyBitmap(
        w: Int,
        h: Int,
        fillArgb: Int,
        isPressed: Boolean,
        cornerRadiusPx: Float,
        density: Float
    ): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        fun dp(v: Float) = v * density

        val baseRgb = Color.rgb(Color.red(fillArgb), Color.green(fillArgb), Color.blue(fillArgb))
        val effectiveBase = if (isPressed) blend(baseRgb, Color.WHITE, 0.22f) else baseRgb
        val crownLight = blend(effectiveBase, Color.WHITE, 0.46f)
        val midTone = effectiveBase
        val edgeShadow = blend(effectiveBase, Color.rgb(0x28, 0x23, 0x4E), 0.34f)
        val deepFur = blend(effectiveBase, Color.rgb(0x16, 0x13, 0x33), 0.50f)

        // هامش داخلي مخصص للزغب والظل حتى لا يُقص أي شعر من حدود الزر
        val furInset = dp(3.0f).coerceAtMost(minOf(w, h) * 0.16f)
        val pressShiftY = if (isPressed) dp(1.2f) else 0f
        val bodyRect = RectF(
            furInset,
            furInset + pressShiftY,
            w - furInset,
            h - furInset - (if (isPressed) 0f else dp(1.0f))
        )
        val rad = cornerRadiusPx.coerceIn(dp(8f), minOf(bodyRect.width(), bodyRect.height()) * 0.48f)

        // 1. ظل سفلي ثلاثي الأبعاد ناعم يبرز الوسادة فوق الخلفية الليلية
        if (!isPressed) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val layers = listOf(
                Triple(dp(2.6f), dp(2.2f), 55),
                Triple(dp(1.6f), dp(1.6f), 95),
                Triple(dp(0.7f), dp(1.1f), 145)
            )
            for ((expand, dy, alpha) in layers) {
                shadowPaint.color = Color.argb(alpha, 5, 4, 16)
                val sr = RectF(
                    bodyRect.left - expand * 0.45f,
                    bodyRect.top + dy * 0.6f,
                    bodyRect.right + expand * 0.45f,
                    bodyRect.bottom + dy + expand * 0.35f
                )
                canvas.drawRoundRect(sr, rad + expand * 0.3f, rad + expand * 0.3f, shadowPaint)
            }
        }

        // 2. هالة زغب خارجية كثيفة (360 درجة حول المستطيل الدائري والزوايا الأربع)
        val furPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        var seed = (fillArgb xor (w * 73) xor (h * 131)) or 1
        fun nextRand(): Float {
            seed = seed * 1664525 + 1013904223
            return ((seed ushr 8) and 0xFFFF) / 65535f
        }

        val perimeterPoints = buildRoundedRectPerimeter(bodyRect, rad, dp(1.05f).coerceAtLeast(1.8f))
        for (idx in perimeterPoints.indices) {
            val pt = perimeterPoints[idx]
            val jitter = (nextRand() - 0.5f) * 0.72f
            val angle = pt.outAngle + jitter
            val lenOuter = dp(1.7f) + nextRand() * dp(1.85f)
            val lenInner = dp(1.4f) + nextRand() * dp(1.6f)
            val cosA = cos(angle)
            val sinA = sin(angle)

            // شعيرة سفلية داكنة/متوسطة تعطي كثافة للفرو
            furPaint.strokeWidth = dp(1.35f) + nextRand() * dp(0.75f)
            furPaint.color = Color.argb(
                225,
                Color.red(if (idx % 3 == 0) edgeShadow else midTone),
                Color.green(if (idx % 3 == 0) edgeShadow else midTone),
                Color.blue(if (idx % 3 == 0) edgeShadow else midTone)
            )
            canvas.drawLine(
                pt.x - cosA * lenInner,
                pt.y - sinA * lenInner,
                pt.x + cosA * lenOuter,
                pt.y + sinA * lenOuter,
                furPaint
            )

            // شعيرة علوية مضيئة ناعمة (أطراف ثلجية مضاءة)
            val jitter2 = (nextRand() - 0.5f) * 0.65f
            val angle2 = pt.outAngle + jitter2
            val lenTip = dp(1.4f) + nextRand() * dp(1.9f)
            furPaint.strokeWidth = dp(0.85f) + nextRand() * dp(0.55f)
            val tipCol = if (nextRand() > 0.35f) crownLight else Color.WHITE
            furPaint.color = Color.argb(235, Color.red(tipCol), Color.green(tipCol), Color.blue(tipCol))
            canvas.drawLine(
                pt.x - cos(angle2) * dp(0.8f),
                pt.y - sin(angle2) * dp(0.8f),
                pt.x + cos(angle2) * lenTip,
                pt.y + sin(angle2) * lenTip,
                furPaint
            )
        }

        // 3. جسم الوسادة المنتفخة بتدرج ثلاثي الأبعاد (إضاءة في المنتصف وظل ناعم على الحواف)
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                bodyRect.centerX(),
                bodyRect.top + bodyRect.height() * 0.34f,
                maxOf(bodyRect.width(), bodyRect.height()) * 0.68f,
                intArrayOf(crownLight, midTone, edgeShadow),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(bodyRect, rad, rad, bodyPaint)

        // إضاءة علوية ناعمة تشبه انعكاس الضوء على وبر الفرو
        val topGlossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bodyRect.left,
                bodyRect.top,
                bodyRect.left,
                bodyRect.bottom,
                intArrayOf(
                    Color.argb(120, 255, 255, 255),
                    Color.argb(12, 255, 255, 255),
                    Color.argb(72, Color.red(deepFur), Color.green(deepFur), Color.blue(deepFur))
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(bodyRect, rad, rad, topGlossPaint)

        // 4. ألياف وبر كثيفة عضوية فوق سطح الوسادة (متجهة بنعومة للخارج من المركز)
        val cx = bodyRect.centerX()
        val cy = bodyRect.centerY()
        val step = dp(2.3f).coerceAtLeast(3.2f)
        val strandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        var y = bodyRect.top + dp(1.5f)
        while (y < bodyRect.bottom - dp(1.5f)) {
            var x = bodyRect.left + dp(1.5f)
            while (x < bodyRect.right - dp(1.5f)) {
                val jx = x + (nextRand() - 0.5f) * step
                val jy = y + (nextRand() - 0.5f) * step
                val baseAngle = kotlin.math.atan2((jy - cy).toDouble(), (jx - cx).toDouble()).toFloat()
                val angle = baseAngle + (nextRand() - 0.5f) * 1.15f
                val len = dp(1.7f) + nextRand() * dp(2.2f)
                val tonePick = nextRand()
                strandPaint.strokeWidth = dp(0.65f) + nextRand() * dp(0.5f)
                strandPaint.color = when {
                    tonePick < 0.48f -> Color.argb(95, 255, 255, 255)
                    tonePick < 0.78f -> Color.argb(78, Color.red(crownLight), Color.green(crownLight), Color.blue(crownLight))
                    else -> Color.argb(62, Color.red(deepFur), Color.green(deepFur), Color.blue(deepFur))
                }
                canvas.drawLine(jx, jy, jx + cos(angle) * len, jy + sin(angle) * len, strandPaint)
                x += step
            }
            y += step
        }

        // 5. إعادة لمسة خفيفة من الزغب الداخلي حول المحيط لإذابة الحافة تماماً
        for (idx in perimeterPoints.indices step 2) {
            val pt = perimeterPoints[idx]
            val angle = pt.outAngle + (nextRand() - 0.5f) * 0.9f
            val len = dp(1.2f) + nextRand() * dp(1.5f)
            furPaint.strokeWidth = dp(0.75f)
            furPaint.color = Color.argb(170, 255, 255, 255)
            canvas.drawLine(
                pt.x - cos(angle) * dp(1.4f),
                pt.y - sin(angle) * dp(1.4f),
                pt.x + cos(angle) * len,
                pt.y + sin(angle) * len,
                furPaint
            )
        }

        return bmp
    }

    private data class PerimeterPt(val x: Float, val y: Float, val outAngle: Float)

    private fun buildRoundedRectPerimeter(r: RectF, rad: Float, step: Float): List<PerimeterPt> {
        val pts = ArrayList<PerimeterPt>(180)
        val left = r.left
        val top = r.top
        val right = r.right
        val bottom = r.bottom

        // الحافة العلوية
        var x = left + rad
        while (x <= right - rad) {
            pts.add(PerimeterPt(x, top, (-PI / 2.0).toFloat()))
            x += step
        }
        // الزاوية العلوية اليمنى
        addArcPoints(pts, right - rad, top + rad, rad, -PI / 2.0, 0.0, step)
        // الحافة اليمنى
        var y = top + rad
        while (y <= bottom - rad) {
            pts.add(PerimeterPt(right, y, 0f))
            y += step
        }
        // الزاوية السفلية اليمنى
        addArcPoints(pts, right - rad, bottom - rad, rad, 0.0, PI / 2.0, step)
        // الحافة السفلية
        x = right - rad
        while (x >= left + rad) {
            pts.add(PerimeterPt(x, bottom, (PI / 2.0).toFloat()))
            x -= step
        }
        // الزاوية السفلية اليسرى
        addArcPoints(pts, left + rad, bottom - rad, rad, PI / 2.0, PI, step)
        // الحافة اليسرى
        y = bottom - rad
        while (y >= top + rad) {
            pts.add(PerimeterPt(left, y, PI.toFloat()))
            y -= step
        }
        // الزاوية العلوية اليسرى
        addArcPoints(pts, left + rad, top + rad, rad, PI, 1.5 * PI, step)
        return pts
    }

    private fun addArcPoints(
        out: MutableList<PerimeterPt>,
        cx: Float,
        cy: Float,
        rad: Float,
        startRad: Double,
        endRad: Double,
        step: Float
    ) {
        val arcLen = rad * (endRad - startRad)
        val segments = (arcLen / step).toInt().coerceAtLeast(4)
        for (i in 0..segments) {
            val a = startRad + (endRad - startRad) * (i.toDouble() / segments.toDouble())
            out.add(
                PerimeterPt(
                    x = cx + (cos(a) * rad).toFloat(),
                    y = cy + (sin(a) * rad).toFloat(),
                    outAngle = a.toFloat()
                )
            )
        }
    }
}

/**
 * خلفية زر فرو ثلاثي الأبعاد جاهزة للاستخدام على أي مفتاح أو زر في الشريط العلوي.
 */
class PlushFurKeyDrawable(
    private val fillArgb: Int,
    private val isPressed: Boolean,
    private val cornerRadiusPx: Float,
    private val density: Float,
    private val photoBitmap: Bitmap? = null
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val clipPath = Path()
    private val srcRect = Rect()
    private val dstRectF = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width()
        val h = b.height()
        if (w <= 4 || h <= 4) return
        val bmp = PlushFurCache.getOrRenderKey(w, h, fillArgb, isPressed, cornerRadiusPx, density) ?: return
        canvas.drawBitmap(bmp, b.left.toFloat(), b.top.toFloat(), paint)

        val photo = photoBitmap
        if (photo != null && !photo.isRecycled && photo.width > 0 && photo.height > 0) {
            val inset = (3.0f * density).coerceAtMost(minOf(w, h) * 0.16f)
            dstRectF.set(
                b.left + inset,
                b.top + inset,
                b.right - inset,
                b.bottom - inset
            )
            val rad = cornerRadiusPx.coerceIn(8f * density, minOf(dstRectF.width(), dstRectF.height()) * 0.48f)
            clipPath.reset()
            clipPath.addRoundRect(dstRectF, rad, rad, Path.Direction.CW)

            val dstAspect = dstRectF.width() / dstRectF.height().coerceAtLeast(1f)
            val bmpAspect = photo.width.toFloat() / photo.height.toFloat()
            if (bmpAspect > dstAspect) {
                val cw = (photo.height * dstAspect).toInt().coerceIn(1, photo.width)
                val left = (photo.width - cw) / 2
                srcRect.set(left, 0, left + cw, photo.height)
            } else {
                val ch = (photo.width / dstAspect).toInt().coerceIn(1, photo.height)
                val top = (photo.height - ch) / 2
                srcRect.set(0, top, photo.width, top + ch)
            }
            val save = canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(photo, srcRect, dstRectF, paint)
            canvas.restoreToCount(save)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * خلفية لوحة المفاتيح «فرو ليلي داكن» متصلة وبدون فواصل.
 */
class PlushFurBoardDrawable(
    private val density: Float
) : Drawable() {

    private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        val tile = PlushFurCache.getDarkPlushBoardTile(density)
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastW = -1
    private var lastH = -1

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val w = bounds.width()
        val h = bounds.height()
        if (w > 0 && h > 0 && (w != lastW || h != lastH)) {
            lastW = w
            lastH = h
            vignettePaint.shader = RadialGradient(
                bounds.exactCenterX(),
                bounds.exactCenterY(),
                maxOf(w, h) * 0.72f,
                intArrayOf(
                    Color.argb(20, 120, 110, 210),
                    Color.argb(70, 10, 9, 24),
                    Color.argb(145, 5, 4, 14)
                ),
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        canvas.drawRect(b, tilePaint)
        canvas.drawRect(b, vignettePaint)
    }

    override fun setAlpha(alpha: Int) {
        tilePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        tilePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
