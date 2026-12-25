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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.ime.KeyboardAudioController
import com.example.keyboard.KeyAction
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.keyboard.KeyStyleRenderer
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
    onSelectKey: (keyId: String, label: String) -> Unit,
    liveTestMode: Boolean = false,
    onToggleLiveTestMode: ((Boolean) -> Unit)? = null
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val previewScope = rememberCoroutineScope()
    val audioController = remember(ctx) { KeyboardAudioController(ctx.applicationContext, previewScope) }
    DisposableEffect(audioController) {
        audioController.init(settings.soundStyleId)
        onDispose { audioController.release() }
    }
    LaunchedEffect(settings.soundStyleId) {
        audioController.ensureSoundPackLoaded(settings.soundStyleId)
    }
    var tappedKeyId by remember { mutableStateOf<String?>(null) }
    var tapSeq by remember { mutableIntStateOf(0) }
    val tapPulse = remember { Animatable(0f) }
    LaunchedEffect(tapSeq) {
        if (tapSeq > 0) {
            tapPulse.snapTo(1f)
            tapPulse.animateTo(0f, animationSpec = tween(durationMillis = 260))
        }
    }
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
                val hasCustomBoardBg = settings.boardBackgroundId != "theme" && !settings.stealthPrivacyMode
                val resolvedTbBg = KeyStyleRenderer.resolveToolbarBgArgb(
                    toolbarBgArgb = activeTheme.toolbarBgArgb,
                    customToolbarBgArgb = customTbBg,
                    isPlushBoard = isPlushBoard,
                    hasCustomBg = hasCustomBoardBg,
                    stealthPrivacyMode = settings.stealthPrivacyMode
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .then(if (resolvedTbBg != AndroidColor.TRANSPARENT) Modifier.background(Color(resolvedTbBg)) else Modifier)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (liveTestMode) {
                            "وضع التجربة • انقر لسماع الصوت والضوء"
                        } else if (!selectedKeyId.isNullOrBlank()) {
                            "المحدد: ${selectedKeyId.removePrefix("CHAR:")}"
                        } else {
                            "معاينة حية • انقر أي زر لتعديله"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (customTbIcon != null) {
                            Color(customTbIcon)
                        } else if (isPlushBoard || activeTheme.isDark || customBgBitmap != null) {
                            Color.White.copy(alpha = 0.90f)
                        } else {
                            Color(0xFF1F2437).copy(alpha = 0.86f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (onToggleLiveTestMode != null) {
                        Surface(
                            onClick = { onToggleLiveTestMode(!liveTestMode) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (liveTestMode) activeTheme.accentColor else Color.Black.copy(alpha = 0.28f),
                            border = BorderStroke(
                                0.8.dp,
                                if (liveTestMode) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.25f)
                            )
                        ) {
                            Text(
                                text = if (liveTestMode) "تجربة نشطة" else "تجربة الصوت",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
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
                        val rowCount = row.size.coerceAtLeast(1)
                        row.forEachIndexed { colIdx, spec ->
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
                            val isIlluminated = settings.illuminatedKeyboardMode && !settings.stealthPrivacyMode
                            val rawGradEnd = if (!settings.stealthPrivacyMode) {
                                PerKeyStyleRepository.parseColorOrNull(studioProState.keyGradientEndHex)
                            } else null

                            val pieceImgBmp: Bitmap? = remember(piece?.bgImageFile, studioProState.version) {
                                val fn = piece?.bgImageFile.orEmpty()
                                if (fn.isNotBlank()) {
                                    val f = PerKeyStyleRepository.keyImageFile(ctx, fn)
                                    if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
                                } else null
                            }

                            val keyDrawable = remember(
                                fillArgb, effFinish, effShape, effOpacity,
                                hasCustomBoardBg, isIlluminated, settings.stealthPrivacyMode,
                                activeTheme.id, activeTheme.accentArgb, settings.keyCornerRadiusDp,
                                settings.keyBorderWidthDp, pieceImgBmp, rawGradEnd
                            ) {
                                KeyStyleRenderer.buildKeyDrawable(
                                    fillArgb = fillArgb,
                                    isPressed = false,
                                    isAccent = spec.isAccent,
                                    shape = effShape,
                                    finish = effFinish,
                                    opacityPercent = effOpacity,
                                    hasCustomBg = hasCustomBoardBg,
                                    isIlluminated = isIlluminated,
                                    stealthPrivacyMode = settings.stealthPrivacyMode,
                                    activeTheme = activeTheme,
                                    customCornerRadiusDp = settings.keyCornerRadiusDp,
                                    keyBorderWidthDp = settings.keyBorderWidthDp,
                                    rawGradientEndArgb = rawGradEnd,
                                    density = density,
                                    radiusScale = 0.82f,
                                    piecePhotoBitmap = pieceImgBmp
                                )
                            }

                            val isBursting = liveTestMode && tappedKeyId == spec.keyId && tapPulse.value > 0.01f
                            val burstAlpha = if (isBursting) tapPulse.value else 0f
                            Box(
                                modifier = Modifier
                                    .weight(wWeight)
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val pressScale = if (isBursting) 1f - (0.06f * burstAlpha) else 1f
                                        scaleX = pressScale
                                        scaleY = (piece?.heightScale?.coerceIn(0.75f, 1.25f) ?: 1f) * pressScale
                                        if (piece != null) {
                                            translationX = (piece.offsetXDp * 0.6f) * density
                                            translationY = (piece.offsetYDp * 0.6f) * density
                                        }
                                    }
                                    .then(
                                        if (isSelected && !liveTestMode) {
                                            Modifier.border(
                                                width = 1.8.dp,
                                                color = Color(0xFF38BDF8),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                        } else Modifier
                                    )
                                    .clickable {
                                        if (liveTestMode) {
                                            tappedKeyId = spec.keyId
                                            tapSeq++
                                            val keyAct = when (spec.keyId) {
                                                "SPACE" -> KeyAction.SPACE
                                                "BACKSPACE" -> KeyAction.BACKSPACE
                                                "ENTER" -> KeyAction.ENTER
                                                else -> KeyAction.CHAR
                                            }
                                            val xRatio = (colIdx + 0.5f) / rowCount.toFloat()
                                            audioController.playKeyClickSound(
                                                action = keyAct,
                                                soundStyleId = settings.soundStyleId,
                                                soundEnabled = settings.soundEnabled,
                                                masked = false,
                                                xRatio = xRatio,
                                                volumePercent = settings.soundVolumePercent,
                                                pitchProfile = settings.soundPitchProfile,
                                                respectSilentMode = false
                                            )
                                            if (settings.hapticFeedback) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        } else {
                                            onSelectKey(spec.keyId, spec.selectTitle)
                                        }
                                    },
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
                                        if (burstAlpha > 0.01f) {
                                            val glowClr = Color(activeTheme.accentArgb)
                                            drawRoundRect(
                                                color = glowClr.copy(alpha = 0.42f * burstAlpha),
                                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                            )
                                            val ringRadius = (minOf(size.width, size.height) * (0.45f + (1f - burstAlpha) * 0.55f))
                                            drawCircle(
                                                color = glowClr.copy(alpha = 0.65f * burstAlpha),
                                                radius = ringRadius,
                                                center = center,
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
                                            )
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
