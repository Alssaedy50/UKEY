package com.example.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class StickerItem(
    val id: String,
    val label: String,
    val fileName: String,
    val animated: Boolean,
    val createdAt: Long
)

enum class TextStickerStyle(val id: String, val labelAr: String) {
    TRANSPARENT_OUTLINE("outline", "شفاف"),
    GLOW_PILL("neon", "نيون"),
    BUBBLE("bubble", "فقاعة"),
    GOLD_BADGE("gold", "ذهبي")
}

enum class StickerAnimation(val id: String, val labelAr: String) {
    NONE("none", "ثابت"),
    PULSE("pulse", "نبض"),
    SHAKE("shake", "اهتزاز"),
    NEON_RGB("rgb", "RGB"),
    WAVE("wave", "موجة")
}

enum class PhotoStickerShape(val id: String, val labelAr: String) {
    CIRCLE("circle", "دائري"),
    ROUNDED("rounded", "ناعم"),
    OVAL("oval", "بيضاوي")
}

object StickerRepository {
    private const val STICKERS_DIR = "stickers"
    private const val INDEX_FILE = "stickers_index.json"
    private const val SIZE = 512

    private val _stickers = MutableStateFlow<List<StickerItem>>(emptyList())
    val stickers: StateFlow<List<StickerItem>> = _stickers.asStateFlow()

    fun stickersDir(context: Context): File =
        File(context.applicationContext.filesDir, STICKERS_DIR).apply { mkdirs() }

    fun stickerFile(context: Context, item: StickerItem): File =
        File(stickersDir(context), item.fileName)

    fun stickerUri(context: Context, item: StickerItem): Uri =
        stickerUriForFile(context, stickerFile(context, item))

    fun stickerUriForFile(context: Context, file: File): Uri {
        val appCtx = context.applicationContext
        return FileProvider.getUriForFile(
            appCtx,
            "${appCtx.packageName}.stickers",
            file
        )
    }

    private fun companionFile(context: Context, item: StickerItem, ext: String): File {
        val base = item.fileName.substringBeforeLast('.')
        return File(stickersDir(context), "$base.$ext")
    }

    private fun savePngFile(bitmap: Bitmap, outFile: File): Boolean = runCatching {
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
    }.getOrDefault(false)

    /**
     * يُرجع الملف الأنسب لصيغة MIME المطلوبة (WebP لتيليجرام، GIF/PNG لواتساب وبقية التطبيقات)،
     * ويولّد ملف PNG مرافقاً تلقائياً عند الحاجة للملصقات المحفوظة مسبقاً.
     */
    fun stickerFileForMime(context: Context, item: StickerItem, mimeType: String): File? {
        return when (mimeType.lowercase()) {
            "image/webp" -> stickerFile(context, item).takeIf { it.exists() && it.length() > 0L }
            "image/gif" -> {
                val gif = companionFile(context, item, "gif")
                if (gif.exists() && gif.length() > 0L) gif else null
            }
            "image/png" -> {
                val png = companionFile(context, item, "png")
                if (png.exists() && png.length() > 0L) return png
                val webp = stickerFile(context, item)
                if (!webp.exists()) return null
                val bmp = runCatching { BitmapFactory.decodeFile(webp.absolutePath) }.getOrNull() ?: return null
                val ok = savePngFile(bmp, png)
                bmp.recycle()
                if (ok && png.exists() && png.length() > 0L) png else null
            }
            else -> null
        }
    }

    fun refresh(context: Context): List<StickerItem> {
        val dir = stickersDir(context)
        val idx = File(dir, INDEX_FILE)
        val loaded = mutableListOf<StickerItem>()
        if (idx.exists()) {
            runCatching {
                val arr = JSONArray(idx.readText(Charsets.UTF_8))
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val fn = o.optString("fileName")
                    if (fn.isNotBlank() && File(dir, fn).exists()) {
                        loaded.add(
                            StickerItem(
                                id = o.optString("id"),
                                label = o.optString("label", "ملصق"),
                                fileName = fn,
                                animated = o.optBoolean("animated", false),
                                createdAt = o.optLong("createdAt", 0L)
                            )
                        )
                    }
                }
            }
        }
        val sorted = loaded.sortedByDescending { it.createdAt }
        _stickers.value = sorted
        return sorted
    }

    private fun saveIndex(context: Context, list: List<StickerItem>) {
        val dir = stickersDir(context)
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("label", item.label)
                    put("fileName", item.fileName)
                    put("animated", item.animated)
                    put("createdAt", item.createdAt)
                }
            )
        }
        File(dir, INDEX_FILE).writeText(arr.toString(), Charsets.UTF_8)
        _stickers.value = list.sortedByDescending { it.createdAt }
    }

    fun deleteSticker(context: Context, id: String) {
        val current = refresh(context).toMutableList()
        val target = current.firstOrNull { it.id == id } ?: return
        runCatching { stickerFile(context, target).delete() }
        runCatching { companionFile(context, target, "png").delete() }
        runCatching { companionFile(context, target, "gif").delete() }
        current.removeAll { it.id == id }
        saveIndex(context, current)
    }

    /**
     * رسم إطار واحد لملصق نصي بدقة 512×512 (يُستخدم للمعاينة الحية وللتصدير الثابت/المتحرك).
     */
    fun renderTextStickerFrame(
        text: String,
        style: TextStickerStyle,
        colorArgb: Int,
        animation: StickerAnimation,
        phase: Float = 0f,
        size: Int = SIZE
    ): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val clean = text.trim().ifEmpty { "نُون" }

        val effectiveColor = if (animation == StickerAnimation.NEON_RGB) {
            val hue = (phase * 360f) % 360f
            Color.HSVToColor(floatArrayOf(hue, 0.85f, 1f))
        } else {
            colorArgb
        }

        var scale = 1f
        var rotDeg = 0f
        var dy = 0f
        when (animation) {
            StickerAnimation.PULSE -> scale = 0.88f + 0.14f * sin(phase * 2.0 * PI).toFloat()
            StickerAnimation.SHAKE -> rotDeg = 7.5f * sin(phase * 2.0 * PI).toFloat()
            StickerAnimation.WAVE -> {
                dy = (size * 0.055f) * sin(phase * 2.0 * PI).toFloat()
                rotDeg = 3.5f * cos(phase * 2.0 * PI).toFloat()
            }
            StickerAnimation.NEON_RGB -> scale = 0.96f + 0.05f * sin(phase * 2.0 * PI).toFloat()
            StickerAnimation.NONE -> Unit
        }

        canvas.save()
        canvas.translate(size / 2f, size / 2f + dy)
        canvas.rotate(rotDeg)
        canvas.scale(scale, scale)
        canvas.translate(-size / 2f, -size / 2f)

        val pad = size * 0.11f
        val rect = RectF(pad, size * 0.18f, size - pad, size * 0.82f)

        when (style) {
            TextStickerStyle.GLOW_PILL -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(232, 16, 20, 32)
                    setShadowLayer(size * 0.045f, 0f, 0f, effectiveColor)
                }
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = size * 0.022f
                    color = effectiveColor
                }
                canvas.drawRoundRect(rect, size * 0.14f, size * 0.14f, bgPaint)
                canvas.drawRoundRect(rect, size * 0.14f, size * 0.14f, strokePaint)
            }
            TextStickerStyle.BUBBLE -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = effectiveColor
                    setShadowLayer(size * 0.03f, 0f, size * 0.015f, Color.argb(95, 0, 0, 0))
                }
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = size * 0.02f
                    color = Color.WHITE
                }
                canvas.drawRoundRect(rect, size * 0.16f, size * 0.16f, bgPaint)
                canvas.drawRoundRect(rect, size * 0.16f, size * 0.16f, strokePaint)
                val tail = Path().apply {
                    moveTo(rect.right - size * 0.16f, rect.bottom - size * 0.02f)
                    lineTo(rect.right - size * 0.06f, rect.bottom + size * 0.09f)
                    lineTo(rect.right - size * 0.28f, rect.bottom - size * 0.02f)
                    close()
                }
                canvas.drawPath(tail, bgPaint)
            }
            TextStickerStyle.GOLD_BADGE -> {
                val grad = android.graphics.LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(Color.rgb(42, 31, 14), Color.rgb(92, 66, 22), Color.rgb(34, 24, 10)),
                    null,
                    Shader.TileMode.CLAMP
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = grad
                    setShadowLayer(size * 0.035f, 0f, size * 0.015f, Color.argb(120, 0, 0, 0))
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = size * 0.024f
                    color = Color.rgb(245, 198, 72)
                }
                canvas.drawRoundRect(rect, size * 0.12f, size * 0.12f, bgPaint)
                canvas.drawRoundRect(rect, size * 0.12f, size * 0.12f, borderPaint)
            }
            TextStickerStyle.TRANSPARENT_OUTLINE -> Unit
        }

        val maxTextW = (size * 0.74f).toInt().coerceAtLeast(120)
        val baseSize = when {
            clean.length <= 4 -> size * 0.24f
            clean.length <= 10 -> size * 0.165f
            clean.length <= 22 -> size * 0.125f
            else -> size * 0.095f
        }

        val textColor = when (style) {
            TextStickerStyle.BUBBLE -> if (isLightColor(effectiveColor)) Color.rgb(22, 24, 30) else Color.WHITE
            TextStickerStyle.GOLD_BADGE -> Color.rgb(255, 224, 130)
            else -> effectiveColor
        }
        val outlineColor = when (style) {
            TextStickerStyle.TRANSPARENT_OUTLINE -> if (isLightColor(effectiveColor)) Color.rgb(18, 22, 32) else Color.WHITE
            TextStickerStyle.GLOW_PILL -> Color.argb(180, 0, 0, 0)
            else -> Color.TRANSPARENT
        }

        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = baseSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            if (style == TextStickerStyle.GLOW_PILL || animation == StickerAnimation.NEON_RGB) {
                setShadowLayer(size * 0.03f, 0f, 0f, effectiveColor)
            }
        }

        val layout = StaticLayout.Builder
            .obtain(clean, 0, clean.length, fillPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setMaxLines(4)
            .build()

        val textX = (size - layout.width) / 2f
        val textY = (size - layout.height) / 2f

        canvas.save()
        canvas.translate(textX, textY)
        if (outlineColor != Color.TRANSPARENT) {
            val strokePaint = TextPaint(fillPaint).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = size * 0.028f
                strokeJoin = Paint.Join.ROUND
                color = outlineColor
                clearShadowLayer()
            }
            val strokeLayout = StaticLayout.Builder
                .obtain(clean, 0, clean.length, strokePaint, maxTextW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setMaxLines(4)
                .build()
            strokeLayout.draw(canvas)
        }
        layout.draw(canvas)
        canvas.restore()

        canvas.restore()
        return bmp
    }

    fun createTextSticker(
        context: Context,
        text: String,
        style: TextStickerStyle,
        colorArgb: Int,
        animation: StickerAnimation
    ): StickerItem? {
        val id = UUID.randomUUID().toString().take(10)
        val animated = animation != StickerAnimation.NONE
        val fileName = "stk_${id}.webp"
        val outFile = File(stickersDir(context), fileName)

        val pngFile = File(stickersDir(context), "stk_${id}.png")
        val gifFile = File(stickersDir(context), "stk_${id}.gif")
        val ok = if (!animated) {
            val bmp = renderTextStickerFrame(text, style, colorArgb, StickerAnimation.NONE, 0f, SIZE)
            val encoded = AnimatedWebpMuxer.encodeStaticWebp(bmp, outFile)
            savePngFile(bmp, pngFile)
            bmp.recycle()
            encoded
        } else {
            val frameCount = 12
            val frames = List(frameCount) { idx ->
                renderTextStickerFrame(text, style, colorArgb, animation, idx.toFloat() / frameCount, SIZE)
            }
            val encoded = AnimatedWebpMuxer.encodeAnimatedWebp(frames, frameDurationMs = 80, outputFile = outFile)
            AnimatedGifEncoder.encodeAnimatedGif(frames, delayMs = 80, outputFile = gifFile)
            frames.firstOrNull()?.let { savePngFile(it, pngFile) }
            frames.forEach { it.recycle() }
            encoded
        }

        if (!ok) return null
        val item = StickerItem(
            id = id,
            label = text.trim().take(24).ifEmpty { "ملصق" },
            fileName = fileName,
            animated = animated,
            createdAt = System.currentTimeMillis()
        )
        val list = refresh(context).toMutableList()
        list.add(0, item)
        saveIndex(context, list)
        return item
    }

    fun decodeSampledPhoto(context: Context, uri: Uri, maxDim: Int = SIZE): Bitmap? {
        return runCatching {
            val opts1 = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts1) }
            val w = opts1.outWidth
            val h = opts1.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while (w / (sample * 2) >= maxDim && h / (sample * 2) >= maxDim) sample *= 2
            val opts2 = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts2) }
        }.getOrNull()
    }

    fun renderPhotoStickerFrame(
        source: Bitmap,
        shape: PhotoStickerShape,
        whiteBorder: Boolean,
        caption: String,
        animation: StickerAnimation,
        phase: Float = 0f,
        size: Int = SIZE
    ): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        var scale = 1f
        var rotDeg = 0f
        var dy = 0f
        when (animation) {
            StickerAnimation.PULSE -> scale = 0.90f + 0.10f * sin(phase * 2.0 * PI).toFloat()
            StickerAnimation.SHAKE -> rotDeg = 6.5f * sin(phase * 2.0 * PI).toFloat()
            StickerAnimation.WAVE -> {
                dy = (size * 0.045f) * sin(phase * 2.0 * PI).toFloat()
                rotDeg = 3f * cos(phase * 2.0 * PI).toFloat()
            }
            StickerAnimation.NEON_RGB -> scale = 0.95f + 0.05f * sin(phase * 2.0 * PI).toFloat()
            StickerAnimation.NONE -> Unit
        }

        canvas.save()
        canvas.translate(size / 2f, size / 2f + dy)
        canvas.rotate(rotDeg)
        canvas.scale(scale, scale)
        canvas.translate(-size / 2f, -size / 2f)

        val margin = size * 0.08f
        val rect = when (shape) {
            PhotoStickerShape.OVAL -> RectF(margin * 1.4f, margin, size - margin * 1.4f, size - margin)
            else -> RectF(margin, margin, size - margin, size - margin)
        }

        // Center-crop shader
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val matrix = Matrix()
        val scaleCrop = maxOf(rect.width() / source.width, rect.height() / source.height)
        val tx = rect.centerX() - (source.width * scaleCrop) / 2f
        val ty = rect.centerY() - (source.height * scaleCrop) / 2f
        matrix.setScale(scaleCrop, scaleCrop)
        matrix.postTranslate(tx, ty)
        shader.setLocalMatrix(matrix)

        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
        val borderColor = if (animation == StickerAnimation.NEON_RGB) {
            Color.HSVToColor(floatArrayOf((phase * 360f) % 360f, 0.85f, 1f))
        } else {
            Color.WHITE
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.032f
            color = borderColor
            setShadowLayer(size * 0.03f, 0f, size * 0.01f, Color.argb(110, 0, 0, 0))
        }

        when (shape) {
            PhotoStickerShape.CIRCLE -> {
                val r = rect.width() / 2f
                canvas.drawCircle(rect.centerX(), rect.centerY(), r, photoPaint)
                if (whiteBorder || animation == StickerAnimation.NEON_RGB) {
                    canvas.drawCircle(rect.centerX(), rect.centerY(), r, borderPaint)
                }
            }
            PhotoStickerShape.ROUNDED -> {
                val cr = size * 0.16f
                canvas.drawRoundRect(rect, cr, cr, photoPaint)
                if (whiteBorder || animation == StickerAnimation.NEON_RGB) {
                    canvas.drawRoundRect(rect, cr, cr, borderPaint)
                }
            }
            PhotoStickerShape.OVAL -> {
                canvas.drawOval(rect, photoPaint)
                if (whiteBorder || animation == StickerAnimation.NEON_RGB) {
                    canvas.drawOval(rect, borderPaint)
                }
            }
        }

        // Optional caption at bottom
        val cap = caption.trim()
        if (cap.isNotEmpty()) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = size * 0.11f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val stroke = Paint(fill).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.025f
                strokeJoin = Paint.Join.ROUND
                color = Color.rgb(18, 20, 28)
            }
            val capY = size - size * 0.13f
            canvas.drawText(cap.take(18), size / 2f, capY, stroke)
            canvas.drawText(cap.take(18), size / 2f, capY, fill)
        }

        canvas.restore()
        return bmp
    }

    fun createPhotoSticker(
        context: Context,
        uri: Uri,
        shape: PhotoStickerShape,
        whiteBorder: Boolean,
        caption: String,
        animation: StickerAnimation
    ): StickerItem? {
        val src = decodeSampledPhoto(context, uri, SIZE) ?: return null
        val id = UUID.randomUUID().toString().take(10)
        val animated = animation != StickerAnimation.NONE
        val fileName = "stk_${id}.webp"
        val outFile = File(stickersDir(context), fileName)

        val pngFile = File(stickersDir(context), "stk_${id}.png")
        val gifFile = File(stickersDir(context), "stk_${id}.gif")
        val ok = try {
            if (!animated) {
                val bmp = renderPhotoStickerFrame(src, shape, whiteBorder, caption, StickerAnimation.NONE, 0f, SIZE)
                val enc = AnimatedWebpMuxer.encodeStaticWebp(bmp, outFile)
                savePngFile(bmp, pngFile)
                bmp.recycle()
                enc
            } else {
                val frameCount = 12
                val frames = List(frameCount) { idx ->
                    renderPhotoStickerFrame(src, shape, whiteBorder, caption, animation, idx.toFloat() / frameCount, SIZE)
                }
                val enc = AnimatedWebpMuxer.encodeAnimatedWebp(frames, frameDurationMs = 85, outputFile = outFile)
                AnimatedGifEncoder.encodeAnimatedGif(frames, delayMs = 85, outputFile = gifFile)
                frames.firstOrNull()?.let { savePngFile(it, pngFile) }
                frames.forEach { it.recycle() }
                enc
            }
        } finally {
            src.recycle()
        }

        if (!ok) return null
        val item = StickerItem(
            id = id,
            label = caption.trim().take(20).ifEmpty { "ملصق صورة" },
            fileName = fileName,
            animated = animated,
            createdAt = System.currentTimeMillis()
        )
        val list = refresh(context).toMutableList()
        list.add(0, item)
        saveIndex(context, list)
        return item
    }

    private fun isLightColor(argb: Int): Boolean {
        val lum = 0.299 * Color.red(argb) + 0.587 * Color.green(argb) + 0.114 * Color.blue(argb)
        return lum > 165.0
    }
}
