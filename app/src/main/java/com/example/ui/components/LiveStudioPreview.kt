package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyPieceOverride
import com.example.data.KeyboardPreferencesRepository
import com.example.data.KeyboardSettings
import com.example.data.PerKeyStyleRepository
import com.example.data.StudioProState
import com.example.keyboard.KeyMaterialFinish
import com.example.keyboard.KeyShapeStyle
import com.example.keyboard.KeyboardThemeSpec
import com.example.keyboard.CustomShapeKeyDrawable
import com.example.keyboard.MaterialSurfaceDrawable
import com.example.keyboard.PlushFurBoardDrawable
import com.example.keyboard.PlushFurKeyDrawable
import com.example.keyboard.SculptedCube3DDrawable

private data class PreviewKeySpec(
    val keyId: String,
    val displayLabel: String,
    val selectTitle: String,
    val weight: Float = 1f,
    val isAccent: Boolean = false,
    val isAction: Boolean = false,
    val isNumberRow: Boolean = false
)

private val PREVIEW_ROWS: List<List<PreviewKeySpec>> = listOf(
    listOf("١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "٠").map {
        PreviewKeySpec("CHAR:$it", it, "رقم $it", isNumberRow = true)
    },
    listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج").map {
        PreviewKeySpec("CHAR:$it", it, "حرف $it")
    },
    listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط").map {
        PreviewKeySpec("CHAR:$it", it, "حرف $it")
    },
    listOf(
        PreviewKeySpec("SYMBOLS", "؟#!", "الرموز", weight = 1.35f, isAction = true),
        PreviewKeySpec("EMOJI", "☺", "الإيموجي", weight = 1.05f, isAction = true),
        PreviewKeySpec("SPACE", "العربية • نُون", "المسافة", weight = 3.8f),
        PreviewKeySpec("BACKSPACE", "⌫", "الحذف", weight = 1.35f, isAction = true),
        PreviewKeySpec("ENTER", "⏎", "الإدخال", weight = 1.55f, isAccent = true)
    )
)

/**
 * معاينة حية تفاعلية مثبتة أعلى الاستوديو تستخدم نفس محركات الرسم الحقيقية للكيبورد
 * (الفرو 3D، الخامات، المكعب 3D، صورة الخلفية، وتخصيص كل قطعة) وتدعم النقر المباشر على أي زر لتحديده.
 */
@Composable
fun LiveStudioKeyboardPreview(
    settings: KeyboardSettings,
    activeTheme: KeyboardThemeSpec,
    studioProState: StudioProState,
    selectedKeyId: String?,
    onSelectKey: (keyId: String, label: String) -> Unit
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val globalFinish = KeyMaterialFinish.fromId(settings.keyMaterialFinishId)
    val isPlushBoard = !settings.stealthPrivacyMode && (
        settings.boardBackgroundId == "plush_night" ||
            (globalFinish == KeyMaterialFinish.PLUSH_FUR && settings.boardBackgroundId == "theme")
    )

    val customBgBitmap: Bitmap? = remember(settings.boardBackgroundId, settings.boardBackgroundVersion, studioProState.bgBlurLevel) {
        if (settings.boardBackgroundId == "custom_image") {
            val file = KeyboardPreferencesRepository.customBackgroundFile(ctx)
            if (file.exists()) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    val raw = BitmapFactory.decodeFile(file.absolutePath, opts)
                    if (raw != null && studioProState.bgBlurLevel > 0) {
                        PerKeyStyleRepository.applyFastBlur(raw, studioProState.bgBlurLevel)
                    } else raw
                }.getOrNull()
            } else null
        } else null
    }

    val boardDrawable = remember(settings.boardBackgroundId, settings.keyMaterialFinishId, activeTheme.id, settings.stealthPrivacyMode) {
        when {
            settings.stealthPrivacyMode -> null
            isPlushBoard -> PlushFurBoardDrawable(density)
            settings.boardBackgroundId == "aurora_neon" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(AndroidColor.rgb(0x09, 0x12, 0x24), AndroidColor.rgb(0x11, 0x35, 0x4E), AndroidColor.rgb(0x1D, 0x11, 0x3B))
            )
            settings.boardBackgroundId == "midnight_gold" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(AndroidColor.rgb(0x0D, 0x0B, 0x08), AndroidColor.rgb(0x28, 0x1F, 0x0E), AndroidColor.rgb(0x12, 0x0F, 0x0A))
            )
            settings.boardBackgroundId == "cyber_purple" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(AndroidColor.rgb(0x13, 0x07, 0x26), AndroidColor.rgb(0x2C, 0x0E, 0x4E), AndroidColor.rgb(0x0B, 0x1D, 0x3A))
            )
            settings.boardBackgroundId == "emerald_matrix" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(AndroidColor.rgb(0x04, 0x17, 0x12), AndroidColor.rgb(0x09, 0x38, 0x29), AndroidColor.rgb(0x05, 0x1B, 0x1A))
            )
            settings.boardBackgroundId == "sunset_amber" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(AndroidColor.rgb(0x22, 0x0E, 0x14), AndroidColor.rgb(0x45, 0x1C, 0x14), AndroidColor.rgb(0x1A, 0x10, 0x24))
            )
            else -> null
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(activeTheme.boardBgArgb))
        ) {
            // رسم خلفية اللوحة الحقيقية
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width.toInt()
                val h = size.height.toInt()
                if (w > 0 && h > 0) {
                    if (customBgBitmap != null && !customBgBitmap.isRecycled) {
                        val bw = customBgBitmap.width
                        val bh = customBgBitmap.height
                        val dstAspect = w.toFloat() / h.toFloat()
                        val bmpAspect = bw.toFloat() / bh.toFloat()
                        val src = if (bmpAspect > dstAspect) {
                            val cw = (bh * dstAspect).toInt().coerceIn(1, bw)
                            val left = (bw - cw) / 2
                            Rect(left, 0, left + cw, bh)
                        } else {
                            val ch = (bw / dstAspect).toInt().coerceIn(1, bh)
                            val top = (bh - ch) / 2
                            Rect(0, top, bw, top + ch)
                        }
                        val dimAlpha = ((studioProState.bgDimPercent.coerceIn(0, 85) / 100f) * 255f).toInt()
                        val dimPaint = android.graphics.Paint().apply { color = AndroidColor.argb(dimAlpha, 0, 0, 0) }
                        drawIntoCanvas { c ->
                            c.nativeCanvas.drawBitmap(customBgBitmap, src, Rect(0, 0, w, h), null)
                            if (dimAlpha > 0) {
                                c.nativeCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), dimPaint)
                            }
                        }
                    } else if (boardDrawable != null) {
                        drawIntoCanvas { c ->
                            boardDrawable.setBounds(0, 0, w, h)
                            boardDrawable.draw(c.nativeCanvas)
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // شريط معاينة مصغّر يوضح تفاعل النقر
                val customTbBg = PerKeyStyleRepository.parseColorOrNull(studioProState.customToolbarBgHex)
                val customTbIcon = PerKeyStyleRepository.parseColorOrNull(studioProState.customToolbarIconHex)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .then(if (customTbBg != null) Modifier.background(Color(customTbBg)) else Modifier)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "معاينة حية • انقر أي زر لتعديله",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (customTbIcon != null) {
                            Color(customTbIcon)
                        } else if (isPlushBoard || activeTheme.isDark || customBgBitmap != null) {
                            Color.White.copy(alpha = 0.85f)
                        } else {
                            Color(0xFF1F2437).copy(alpha = 0.82f)
                        }
                    )
                    if (!selectedKeyId.isNullOrBlank()) {
                        Text(
                            text = "المحدد: ${selectedKeyId.removePrefix("CHAR:")}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = activeTheme.accentColor
                        )
                    }
                }

                val vGap = (settings.keyVerticalGapDp.coerceIn(0, 5) * 0.7f).dp
                val hGap = (settings.keyHorizontalGapDp.coerceIn(0, 5) * 0.7f).dp

                PREVIEW_ROWS.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (row.first().isNumberRow) 27.dp else 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(hGap)
                    ) {
                        row.forEach { spec ->
                            val piece: KeyPieceOverride? = studioProState.perKey[spec.keyId]
                            val wWeight = (spec.weight * (piece?.widthScale ?: 1f)).coerceIn(0.55f, 4.4f)
                            val isSelected = selectedKeyId == spec.keyId

                            val pastelBg: Int? = if (studioProState.pastelMultiColorMode && !settings.stealthPrivacyMode) {
                                if (spec.isNumberRow) {
                                    val numPal = intArrayOf(
                                        AndroidColor.rgb(0xF0, 0xF2, 0xFF),
                                        AndroidColor.rgb(0xE7, 0xEC, 0xFF)
                                    )
                                    numPal[kotlin.math.abs(spec.keyId.hashCode()) % numPal.size]
                                } else {
                                    val pal = intArrayOf(
                                        AndroidColor.rgb(0xB4, 0xCE, 0xFF),
                                        AndroidColor.rgb(0xD3, 0xB8, 0xFF),
                                        AndroidColor.rgb(0xC3, 0xCD, 0xFF),
                                        AndroidColor.rgb(0xE8, 0xED, 0xFF)
                                    )
                                    pal[kotlin.math.abs(spec.keyId.hashCode()) % pal.size]
                                }
                            } else null

                            val fillArgb = PerKeyStyleRepository.parseColorOrNull(piece?.bgHex)
                                ?: when {
                                    spec.isAccent -> PerKeyStyleRepository.parseColorOrNull(studioProState.customEnterKeyBgHex)
                                        ?: activeTheme.accentArgb
                                    pastelBg != null && !spec.isAction -> pastelBg
                                    spec.isAction -> PerKeyStyleRepository.parseColorOrNull(studioProState.customActionKeyBgHex)
                                        ?: pastelBg
                                        ?: activeTheme.actionKeyBgArgb
                                    else -> PerKeyStyleRepository.parseColorOrNull(studioProState.customKeyBgHex)
                                        ?: activeTheme.keyBgArgb
                                }

                            val textArgb = PerKeyStyleRepository.parseColorOrNull(piece?.textHex)
                                ?: PerKeyStyleRepository.parseColorOrNull(studioProState.customKeyTextHex)
                                ?: if (pastelBg != null && !spec.isAccent) AndroidColor.rgb(0x16, 0x17, 0x2C)
                                else if (spec.isAccent) activeTheme.onAccentArgb else activeTheme.keyTextArgb

                            val effFinish = KeyMaterialFinish.fromId(
                                piece?.materialId.orEmpty().ifBlank { settings.keyMaterialFinishId }
                            )
                            val effShape = KeyShapeStyle.fromId(
                                piece?.shapeId.orEmpty().ifBlank { settings.keyShapeId }
                            )
                            val effOpacity = piece?.opacityPercent?.takeIf { it >= 0 }
                                ?: studioProState.keyOpacityPercent
                            val alphaInt = ((effOpacity.coerceIn(0, 100) / 100f) * 255f).toInt().coerceIn(0, 255)
                            val effFill = if (effOpacity < 100) {
                                AndroidColor.argb(
                                    alphaInt,
                                    AndroidColor.red(fillArgb),
                                    AndroidColor.green(fillArgb),
                                    AndroidColor.blue(fillArgb)
                                )
                            } else fillArgb

                            val radPx = if (settings.keyCornerRadiusDp >= 0) {
                                (settings.keyCornerRadiusDp.coerceIn(0, 20) * 0.72f) * density
                            } else {
                                when (effShape) {
                                    KeyShapeStyle.SHARP_SQUARE -> 2f * density
                                    KeyShapeStyle.ROUNDED -> 10f * density
                                    KeyShapeStyle.SOFT_PILL -> 15f * density
                                    else -> 6f * density
                                }
                            }

                            val pieceImgBmp: Bitmap? = remember(piece?.bgImageFile, studioProState.version) {
                                val fn = piece?.bgImageFile.orEmpty()
                                if (fn.isNotBlank()) {
                                    val f = PerKeyStyleRepository.keyImageFile(ctx, fn)
                                    if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
                                } else null
                            }

                            val keyDrawable = remember(
                                effFill, effFinish, effShape, radPx, activeTheme.id,
                                settings.keyBorderWidthDp, settings.illuminatedKeyboardMode, pieceImgBmp, studioProState.keyGradientEndHex
                            ) {
                                if (effFinish == KeyMaterialFinish.PLUSH_FUR && !settings.stealthPrivacyMode) {
                                    PlushFurKeyDrawable(
                                        fillArgb = effFill,
                                        isPressed = false,
                                        cornerRadiusPx = radPx,
                                        density = density,
                                        photoBitmap = pieceImgBmp
                                    )
                                } else if (effShape == KeyShapeStyle.SCULPTED_CUBE_3D) {
                                    SculptedCube3DDrawable(
                                        fillArgb = effFill,
                                        accentArgb = activeTheme.accentArgb,
                                        isPressed = false,
                                        isAccent = spec.isAccent,
                                        isDark = activeTheme.isDark,
                                        themeId = activeTheme.id,
                                        cornerRadiusPx = radPx,
                                        density = density,
                                        customBorderPx = settings.keyBorderWidthDp * density
                                    )
                                } else if (effShape == KeyShapeStyle.CIRCLE || effShape == KeyShapeStyle.HEXAGON || effShape == KeyShapeStyle.CHAMFERED) {
                                    val gEnd = PerKeyStyleRepository.parseColorOrNull(studioProState.keyGradientEndHex)
                                    CustomShapeKeyDrawable(
                                        shapeStyle = effShape,
                                        fillArgb = effFill,
                                        gradientEndArgb = gEnd,
                                        strokeArgb = if (settings.illuminatedKeyboardMode) activeTheme.accentArgb else activeTheme.keyBorderArgb,
                                        borderPx = settings.keyBorderWidthDp.coerceIn(0, 3) * density,
                                        density = density
                                    )
                                } else {
                                    val gEnd = PerKeyStyleRepository.parseColorOrNull(studioProState.keyGradientEndHex)
                                    val base = GradientDrawable().apply {
                                        shape = GradientDrawable.RECTANGLE
                                        cornerRadius = radPx
                                        if (gEnd != null && effShape != KeyShapeStyle.BORDERLESS) {
                                            orientation = GradientDrawable.Orientation.TL_BR
                                            colors = intArrayOf(effFill, gEnd)
                                        } else {
                                            setColor(if (effShape == KeyShapeStyle.BORDERLESS && !spec.isAccent) AndroidColor.TRANSPARENT else effFill)
                                        }
                                        val bw = (settings.keyBorderWidthDp.coerceIn(0, 3) * density).toInt()
                                        if (bw > 0) {
                                            setStroke(bw, if (settings.illuminatedKeyboardMode) activeTheme.accentArgb else activeTheme.keyBorderArgb)
                                        }
                                    }
                                    if (effFinish == KeyMaterialFinish.STANDARD) base
                                    else MaterialSurfaceDrawable(base, effFinish, activeTheme.isDark, radPx, density)
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(wWeight)
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (piece != null) {
                                            scaleY = piece.heightScale.coerceIn(0.75f, 1.25f)
                                            translationX = (piece.offsetXDp * 0.6f) * density
                                            translationY = (piece.offsetYDp * 0.6f) * density
                                        }
                                    }
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                width = 1.8.dp,
                                                color = Color(0xFF38BDF8),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                        } else Modifier
                                    )
                                    .clickable { onSelectKey(spec.keyId, spec.selectTitle) },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width.toInt()
                                    val h = size.height.toInt()
                                    if (w > 2 && h > 2) {
                                        drawIntoCanvas { c ->
                                            keyDrawable.setBounds(0, 0, w, h)
                                            keyDrawable.draw(c.nativeCanvas)
                                        }
                                    }
                                }
                                Text(
                                    text = spec.displayLabel,
                                    color = Color(textArgb),
                                    fontSize = if (spec.keyId == "SPACE") 9.sp else if (spec.isNumberRow) 11.sp else 12.sp,
                                    fontWeight = if (pastelBg != null || effFinish == KeyMaterialFinish.PLUSH_FUR) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (vGap > 0.dp) {
                        Box(modifier = Modifier.height(vGap))
                    }
                }
            }
            if (studioProState.floatingDecorId != "none") {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    when (studioProState.floatingDecorId) {
                        "stars_night" -> {
                            val pts = listOf(0.08f to 0.14f, 0.92f to 0.16f, 0.14f to 0.84f, 0.88f to 0.82f)
                            pts.forEach { (fx, fy) ->
                                val cx = w * fx
                                val cy = h * fy
                                val s = 4.dp.toPx()
                                drawLine(Color.White.copy(alpha = 0.65f), androidx.compose.ui.geometry.Offset(cx - s, cy), androidx.compose.ui.geometry.Offset(cx + s, cy), strokeWidth = 1.4.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.65f), androidx.compose.ui.geometry.Offset(cx, cy - s), androidx.compose.ui.geometry.Offset(cx, cy + s), strokeWidth = 1.4.dp.toPx())
                            }
                        }
                        "neon_rings" -> {
                            drawCircle(Color(activeTheme.accentArgb).copy(alpha = 0.45f), radius = 14.dp.toPx(), center = androidx.compose.ui.geometry.Offset(w * 0.08f, h * 0.20f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()))
                            drawCircle(Color(activeTheme.accentArgb).copy(alpha = 0.45f), radius = 16.dp.toPx(), center = androidx.compose.ui.geometry.Offset(w * 0.92f, h * 0.80f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()))
                        }
                        "sakura_petals" -> {
                            listOf(0.09f to 0.18f, 0.91f to 0.20f, 0.12f to 0.82f, 0.89f to 0.82f).forEach { (fx, fy) ->
                                drawOval(
                                    color = Color(0xFFF9A8D4).copy(alpha = 0.55f),
                                    topLeft = androidx.compose.ui.geometry.Offset(w * fx - 5.dp.toPx(), h * fy - 3.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(10.dp.toPx(), 6.dp.toPx())
                                )
                            }
                        }
                        "aurora_waves" -> {
                            val wavePath = androidx.compose.ui.graphics.Path().apply {
                                moveTo(0f, h * 0.16f)
                                quadraticBezierTo(w * 0.30f, h * 0.04f, w * 0.60f, h * 0.14f)
                                quadraticBezierTo(w * 0.82f, h * 0.22f, w, h * 0.09f)
                            }
                            drawPath(wavePath, Color(activeTheme.accentArgb).copy(alpha = 0.50f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                        }
                    }
                }
            }
        }
    }
}
