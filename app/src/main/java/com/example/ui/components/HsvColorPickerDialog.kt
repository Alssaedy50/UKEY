package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.PerKeyStyleRepository

/**
 * منتقي ألوان حر (HSV + Hex) أوفلاين 100% يسمح للمستخدم باختيار أي درجة لونية بدقة
 * للوحة المفاتيح أو الشريط العلوي أو أي قطعة فردية.
 */
@Composable
fun HsvColorPickerDialog(
    title: String,
    initialHex: String,
    onColorSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val startArgb = remember(initialHex) {
        PerKeyStyleRepository.parseColorOrNull(initialHex) ?: AndroidColor.rgb(0xA7, 0x8B, 0xFA)
    }
    val initialHsv = remember(startArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(startArgb, it) }
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }

    val currentArgb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
    val currentHex = String.format("#%06X", currentArgb and 0xFFFFFF)
    var hexInput by remember(currentHex) { mutableStateOf(currentHex) }

    val hueRainbow = remember {
        Brush.horizontalGradient(
            listOf(
                Color(0xFFFF0000),
                Color(0xFFFFFF00),
                Color(0xFF00FF00),
                Color(0xFF00FFFF),
                Color(0xFF0000FF),
                Color(0xFFFF00FF),
                Color(0xFFFF0000)
            )
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(currentArgb))
                            .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }

                // شريط طيف الألوان (Hue)
                Text("درجة اللون", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(hueRainbow)
                )
                Slider(
                    value = hue,
                    onValueChange = { hue = it },
                    valueRange = 0f..360f
                )

                // شريط التشبع (Saturation)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("التشبع", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("${(saturation * 100).toInt()}%", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = saturation,
                    onValueChange = { saturation = it },
                    valueRange = 0f..1f
                )

                // شريط الإضاءة (Brightness / Value)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("الإضاءة", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("${(value * 100).toInt()}%", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = 0.05f..1f
                )

                // إدخال كود Hex مباشر
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.trim().take(7)
                        hexInput = cleaned
                        PerKeyStyleRepository.parseColorOrNull(cleaned)?.let { parsed ->
                            val outHsv = FloatArray(3)
                            AndroidColor.colorToHSV(parsed, outHsv)
                            hue = outHsv[0]
                            saturation = outHsv[1]
                            value = outHsv[2]
                        }
                    },
                    label = { Text("كود اللون (Hex)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("إلغاء")
                    }
                    Button(
                        onClick = { onColorSelected(currentHex) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("تطبيق اللون")
                    }
                }
            }
        }
    }
}
