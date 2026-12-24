package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyPieceOverride
import com.example.data.PerKeyStyleRepository
import com.example.data.StudioProState
import com.example.keyboard.KeyMaterialFinish
import com.example.keyboard.KeyShapeStyle
import kotlin.math.roundToInt

private data class ColorSwatchItem(val hex: String, val label: String, val color: Color)

private val PIECE_SWATCHES = listOf(
    ColorSwatchItem("", "تلقائي", Color.Transparent),
    ColorSwatchItem("#FFFFFF", "أبيض", Color(0xFFFFFFFF)),
    ColorSwatchItem("#141824", "أسود", Color(0xFF141824)),
    ColorSwatchItem("#DBEAFE", "سماوي", Color(0xFFDBEAFE)),
    ColorSwatchItem("#EDE9FE", "لافندر", Color(0xFFEDE9FE)),
    ColorSwatchItem("#FCE7F3", "وردي", Color(0xFFFCE7F3)),
    ColorSwatchItem("#FEF3C7", "كريمي", Color(0xFFFEF3C7)),
    ColorSwatchItem("#DCFCE7", "نعناعي", Color(0xFFDCFCE7)),
    ColorSwatchItem("#3B82F6", "أزرق", Color(0xFF3B82F6)),
    ColorSwatchItem("#8B5CF6", "بنفسجي", Color(0xFF8B5CF6)),
    ColorSwatchItem("#EC4899", "فوشي", Color(0xFFEC4899)),
    ColorSwatchItem("#10B981", "زمردي", Color(0xFF10B981)),
    ColorSwatchItem("#F59E0B", "ذهبي", Color(0xFFF59E0B)),
    ColorSwatchItem("#EF4444", "أحمر", Color(0xFFEF4444))
)

private val SPECIAL_KEYS = listOf(
    "SPACE" to "المسافة",
    "ENTER" to "الإرسال",
    "BACKSPACE" to "الحذف",
    "EMOJI" to "الإيموجي",
    "SYMBOLS" to "الرموز",
    "SHIFT" to "التحويل"
)

private val ARABIC_LETTER_KEYS = listOf(
    "ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج",
    "ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط",
    "ذ", "د", "ظ", "ز", "و", "ة", "ى", "ر", "ء"
)

private val NUMBER_KEYS = listOf("١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "٠")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PerKeyStudioTabContent(
    studioState: StudioProState,
    onPickPieceImage: (String) -> Unit,
    selectedKeyId: String = "SPACE",
    selectedKeyLabel: String = "المسافة",
    onSelectKey: (String, String) -> Unit = { _, _ -> }
) {
    val ctx = LocalContext.current

    val activeOverride = studioState.perKey[selectedKeyId] ?: KeyPieceOverride()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Global Keycap Controls
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "التحكم الشامل بالقطع",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                // Key opacity slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("شفافية القطع", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "${studioState.keyOpacityPercent}%",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = studioState.keyOpacityPercent.toFloat(),
                    onValueChange = { v ->
                        PerKeyStyleRepository.updateGlobal(ctx) { it.copy(keyOpacityPercent = v.roundToInt().coerceIn(0, 100)) }
                    },
                    valueRange = 0f..100f
                )

                // Alternating pastel multi-color switch (like fluffy fur theme!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ألوان باستيل متناوبة", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "توزيع ناعم (أبيض، سماوي، لافندر)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = studioState.pastelMultiColorMode,
                        onCheckedChange = { enabled ->
                            PerKeyStyleRepository.updateGlobal(ctx) { it.copy(pastelMultiColorMode = enabled) }
                        }
                    )
                }

                CompactSliderRow(
                    label = "تعتيم صورة الخلفية",
                    valueText = "${studioState.bgDimPercent}%",
                    value = studioState.bgDimPercent.toFloat(),
                    range = 0f..85f,
                    onChange = { v ->
                        PerKeyStyleRepository.updateGlobal(ctx) { it.copy(bgDimPercent = v.roundToInt().coerceIn(0, 85)) }
                    }
                )

                CompactSliderRow(
                    label = "ضبابية صورة الخلفية",
                    valueText = if (studioState.bgBlurLevel == 0) "إيقاف" else "مستوى ${studioState.bgBlurLevel}",
                    value = studioState.bgBlurLevel.toFloat(),
                    range = 0f..4f,
                    onChange = { v ->
                        PerKeyStyleRepository.updateGlobal(ctx) { it.copy(bgBlurLevel = v.roundToInt().coerceIn(0, 4)) }
                    }
                )

                SwatchRowSelector(
                    title = "لون خلفية الشريط العلوي",
                    selectedHex = studioState.customToolbarBgHex,
                    onSelect = { hex -> PerKeyStyleRepository.updateGlobal(ctx) { it.copy(customToolbarBgHex = hex) } }
                )

                SwatchRowSelector(
                    title = "لون أيقونات الشريط العلوي",
                    selectedHex = studioState.customToolbarIconHex,
                    onSelect = { hex -> PerKeyStyleRepository.updateGlobal(ctx) { it.copy(customToolbarIconHex = hex) } }
                )

                SwatchRowSelector(
                    title = "تدرج لوني إضافي داخل الزر (Gradient)",
                    selectedHex = studioState.keyGradientEndHex,
                    onSelect = { hex -> PerKeyStyleRepository.updateGlobal(ctx) { it.copy(keyGradientEndHex = hex) } }
                )

                Text("تأثير اللمس (الجسيمات)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "none" to "إيقاف",
                        "sparkles" to "نجوم متلألئة ✨",
                        "bubbles" to "فقاعات 🫧",
                        "hearts" to "قلوب 🩷",
                        "neon_burst" to "شرر نيون ⚡",
                        "snow" to "ندَف ثلج ❄️"
                    ).forEach { (fxId, fxLabel) ->
                        val isSel = studioState.tapFxId == fxId
                        Surface(
                            onClick = { PerKeyStyleRepository.updateGlobal(ctx) { it.copy(tapFxId = fxId) } },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                if (isSel) 1.5.dp else 1.dp,
                                if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = fxLabel,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Text("زخارف طافية على الخلفية", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "none" to "بدون",
                        "stars_night" to "نجوم ليلية ⭐",
                        "neon_rings" to "حلقات نيون ⭕",
                        "sakura_petals" to "بتلات وردية 🌸",
                        "aurora_waves" to "موجات شفق 🌊"
                    ).forEach { (decId, decLabel) ->
                        val isSel = studioState.floatingDecorId == decId
                        Surface(
                            onClick = { PerKeyStyleRepository.updateGlobal(ctx) { it.copy(floatingDecorId = decId) } },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                if (isSel) 1.5.dp else 1.dp,
                                if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = decLabel,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Auto extract palette from background photo
                OutlinedButton(
                    onClick = {
                        val ok = PerKeyStyleRepository.applyPaletteFromBackground(ctx)
                        Toast.makeText(
                            ctx,
                            if (ok) "تم استخراج وتطبيق ألوان الخلفية بنجاح" else "اختر صورة خلفية من المعرض أولاً",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("استخراج الألوان من الخلفية", fontSize = 12.5.sp)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "الوضع الاقتصادي السلس",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "يخفف كثافة الجزيئات والضبابية للأجهزة المتوسطة",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = studioState.economyPerformanceMode,
                        onCheckedChange = { enabled ->
                            PerKeyStyleRepository.updateGlobal(ctx) { it.copy(economyPerformanceMode = enabled) }
                        }
                    )
                }

                SwatchRowSelector(
                    title = "لون مفاتيح الحروف",
                    selectedHex = studioState.customKeyBgHex,
                    onSelect = { hex ->
                        PerKeyStyleRepository.updateGlobal(ctx) { it.copy(customKeyBgHex = hex) }
                    }
                )
                SwatchRowSelector(
                    title = "لون المفاتيح الوظيفية",
                    selectedHex = studioState.customActionKeyBgHex,
                    onSelect = { hex ->
                        PerKeyStyleRepository.updateGlobal(ctx) { it.copy(customActionKeyBgHex = hex) }
                    }
                )
                SwatchRowSelector(
                    title = "لون زر الإرسال",
                    selectedHex = studioState.customEnterKeyBgHex,
                    onSelect = { hex ->
                        PerKeyStyleRepository.updateGlobal(ctx) { it.copy(customEnterKeyBgHex = hex) }
                    }
                )
                SwatchRowSelector(
                    title = "لون الحروف (النص)",
                    selectedHex = studioState.customKeyTextHex,
                    onSelect = { hex ->
                        PerKeyStyleRepository.updateGlobal(ctx) { it.copy(customKeyTextHex = hex) }
                    }
                )
            }
        }

        // 2. Per-Key Piece Picker
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تخصيص قطعة واحدة (${studioState.perKey.size})",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (studioState.perKey.isNotEmpty()) {
                        TextButton(onClick = { PerKeyStyleRepository.resetAllPieces(ctx) }) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("تصفير الكل", fontSize = 11.5.sp)
                        }
                    }
                }

                // Special keys chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SPECIAL_KEYS.forEach { (id, lbl) ->
                        PieceSelectChip(
                            label = lbl,
                            selected = selectedKeyId == id,
                            customized = studioState.perKey.containsKey(id),
                            onClick = { onSelectKey(id, lbl) }
                        )
                    }
                }

                // Arabic letters horizontal strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ARABIC_LETTER_KEYS.forEach { ch ->
                        val id = "CHAR:$ch"
                        PieceSelectChip(
                            label = ch,
                            selected = selectedKeyId == id,
                            customized = studioState.perKey.containsKey(id),
                            onClick = { onSelectKey(id, "حرف $ch") }
                        )
                    }
                }

                // Number row horizontal strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    NUMBER_KEYS.forEach { num ->
                        val id = "CHAR:$num"
                        PieceSelectChip(
                            label = num,
                            selected = selectedKeyId == id,
                            customized = studioState.perKey.containsKey(id),
                            onClick = { onSelectKey(id, "رقم $num") }
                        )
                    }
                }
            }
        }

        // 3. Dedicated Inspector for the Selected Piece
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تحرير: $selectedKeyLabel",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!activeOverride.isEmpty()) {
                        TextButton(onClick = { PerKeyStyleRepository.resetPiece(ctx, selectedKeyId) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("إعادة تعيين", fontSize = 11.5.sp)
                        }
                    }
                }

                // Shape override
                Text("الشكل", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = activeOverride.shapeId.isBlank(),
                        onClick = { PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(shapeId = "") } },
                        label = { Text("افتراضي", fontSize = 11.5.sp) }
                    )
                    KeyShapeStyle.entries.forEach { shape ->
                        FilterChip(
                            selected = activeOverride.shapeId == shape.id,
                            onClick = { PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(shapeId = shape.id) } },
                            label = { Text(shape.labelAr, fontSize = 11.5.sp) }
                        )
                    }
                }

                // Material override
                Text("الخامة", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = activeOverride.materialId.isBlank(),
                        onClick = { PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(materialId = "") } },
                        label = { Text("افتراضي", fontSize = 11.5.sp) }
                    )
                    KeyMaterialFinish.entries.forEach { mat ->
                        FilterChip(
                            selected = activeOverride.materialId == mat.id,
                            onClick = { PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(materialId = mat.id) } },
                            label = { Text(mat.labelAr, fontSize = 11.5.sp) }
                        )
                    }
                }

                // Size controls (Width & Height)
                CompactSliderRow(
                    label = "عرض القطعة",
                    valueText = "${(activeOverride.widthScale * 100).roundToInt()}%",
                    value = activeOverride.widthScale,
                    range = 0.70f..1.50f,
                    onChange = { v -> PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(widthScale = v) } }
                )
                CompactSliderRow(
                    label = "ارتفاع القطعة",
                    valueText = "${(activeOverride.heightScale * 100).roundToInt()}%",
                    value = activeOverride.heightScale,
                    range = 0.75f..1.35f,
                    onChange = { v -> PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(heightScale = v) } }
                )

                // Position controls (Offset X & Offset Y)
                CompactSliderRow(
                    label = "الموقع الأفقي (يمين / يسار)",
                    valueText = "${activeOverride.offsetXDp.roundToInt()} dp",
                    value = activeOverride.offsetXDp,
                    range = -16f..16f,
                    onChange = { v -> PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(offsetXDp = v) } }
                )
                CompactSliderRow(
                    label = "الموقع الرأسي (أعلى / أسفل)",
                    valueText = "${activeOverride.offsetYDp.roundToInt()} dp",
                    value = activeOverride.offsetYDp,
                    range = -12f..12f,
                    onChange = { v -> PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(offsetYDp = v) } }
                )

                // Per-piece Opacity
                CompactSliderRow(
                    label = "شفافية هذه القطعة",
                    valueText = if (activeOverride.opacityPercent < 0) "افتراضي" else "${activeOverride.opacityPercent}%",
                    value = if (activeOverride.opacityPercent < 0) studioState.keyOpacityPercent.toFloat() else activeOverride.opacityPercent.toFloat(),
                    range = 0f..100f,
                    onChange = { v ->
                        PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) {
                            it.copy(opacityPercent = v.roundToInt().coerceIn(0, 100))
                        }
                    }
                )

                // Per-piece Colors
                SwatchRowSelector(
                    title = "لون خلفية القطعة",
                    selectedHex = activeOverride.bgHex,
                    onSelect = { hex -> PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(bgHex = hex) } }
                )
                SwatchRowSelector(
                    title = "لون حرف القطعة",
                    selectedHex = activeOverride.textHex,
                    onSelect = { hex -> PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(textHex = hex) } }
                )

                // Per-piece Photo Background
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onPickPieceImage(selectedKeyId) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (activeOverride.bgImageFile.isBlank()) "صورة للقطعة" else "تغيير الصورة",
                            fontSize = 12.sp
                        )
                    }
                    if (activeOverride.bgImageFile.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                PerKeyStyleRepository.updatePiece(ctx, selectedKeyId) { it.copy(bgImageFile = "") }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("حذف الصورة", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PieceSelectChip(
    label: String,
    selected: Boolean,
    customized: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected || customized) 1.4.dp else 1.dp,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                customized -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (customized) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else MaterialTheme.colorScheme.tertiary)
                )
            }
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.height(30.dp)
        )
    }
}

@Composable
private fun SwatchRowSelector(
    title: String,
    selectedHex: String,
    onSelect: (String) -> Unit
) {
    var showHsvPicker by remember { mutableStateOf(false) }
    if (showHsvPicker) {
        HsvColorPickerDialog(
            title = title,
            initialHex = selectedHex,
            onColorSelected = { pickedHex ->
                onSelect(pickedHex)
                showHsvPicker = false
            },
            onDismiss = { showHsvPicker = false }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PIECE_SWATCHES.forEach { sw ->
                val isSel = selectedHex.equals(sw.hex, ignoreCase = true)
                if (sw.hex.isEmpty()) {
                    Surface(
                        onClick = { onSelect("") },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = sw.label,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(sw.color)
                            .border(
                                width = if (isSel) 2.5.dp else 1.dp,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable { onSelect(sw.hex) }
                    )
                }
            }
            Surface(
                onClick = { showHsvPicker = true },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
            ) {
                Text(
                    text = "لون حر 🎨",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}
