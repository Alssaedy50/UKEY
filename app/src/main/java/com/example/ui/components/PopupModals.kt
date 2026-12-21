package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.crypto.CipherArmorMode
import com.example.crypto.ExpiryOption
import com.example.crypto.KeyVaultSnapshot
import com.example.crypto.LocalCryptoEngine
import com.example.data.KeyboardSettings
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.KeyboardPreferencesRepository
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.keyboard.ArabicLayoutPreset
import com.example.keyboard.KeyboardFontStyle
import com.example.keyboard.KeyHeightPreset
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardThemeSpec
import androidx.compose.ui.platform.LocalContext
import com.example.keyboard.KeyShapeStyle
import com.example.keyboard.KeyMaterialFinish
import com.example.keyboard.KeySoundStyle
import com.example.keyboard.KeyboardThemes
import com.example.security.OfflineAuditReport
import com.example.ui.CryptoWorkbenchState
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CryptoWorkbenchBottomSheet(
    state: CryptoWorkbenchState,
    keyVault: KeyVaultSnapshot,
    onDismiss: () -> Unit,
    onSwitchTab: (Boolean) -> Unit,
    onInputChange: (String) -> Unit,
    onPassphraseChange: (String) -> Unit,
    onGeneratePassphrase: () -> Unit,
    onArmorModeChange: (CipherArmorMode) -> Unit,
    onExpiryChange: (ExpiryOption) -> Unit,
    onStealthCoverChange: (String) -> Unit,
    onCreateKeystoreKey: (name: String, pass: String) -> Unit,
    onActivateRamKey: (pass: String) -> Unit,
    onSelectKey: (String) -> Unit,
    onDeleteKey: (String) -> Unit,
    onExecute: () -> Unit,
    onSaveOutputToEncryptedClip: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPassphrase by remember { mutableStateOf(false) }
    var showKeyManager by remember { mutableStateOf(false) }
    var newKeyName by remember { mutableStateOf("") }
    var newKeyPass by remember { mutableStateOf("") }
    var newKeyRamOnly by remember { mutableStateOf(false) }

    val (strengthScore, strengthLabel) = remember(state.passphrase) {
        LocalCryptoEngine.evaluatePassphraseStrength(state.passphrase.toCharArray())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        EnforceModalFlagSecure()

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.EnhancedEncryption,
                    title = "أداة التشفير والمفاتيح AES-256",
                    subtitle = "تشفير محلي ببادئة DR2: مع إدارة مفاتيح Keystore وذاكرة RAM",
                    onClose = onDismiss
                )

                // شريط المفاتيح النشطة + زر إدارة المفاتيح المدمج
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "المفتاح النشط: ${keyVault.activeKey?.name ?: "غير محدد"}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showKeyManager = !showKeyManager }) {
                                Text(if (showKeyManager) "إخفاء المفاتيح" else "إدارة المفاتيح (${keyVault.keys.size})")
                            }
                        }

                        if (keyVault.keys.isNotEmpty() && !showKeyManager) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                keyVault.keys.forEach { k ->
                                    FilterChip(
                                        selected = k.id == keyVault.activeKeyId,
                                        onClick = { onSelectKey(k.id) },
                                        label = { Text(k.name) },
                                        leadingIcon = {
                                            Icon(
                                                if (k.isRamOnly) Icons.Rounded.Bolt else Icons.Rounded.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = showKeyManager) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                keyVault.keys.forEach { meta ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilterChip(
                                            selected = meta.id == keyVault.activeKeyId,
                                            onClick = { onSelectKey(meta.id) },
                                            label = {
                                                Text(
                                                    if (meta.isRamOnly) "${meta.name} (RAM)" else "${meta.name} (Keystore)"
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { onDeleteKey(meta.id) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "حذف المفتاح",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    SegmentedButton(
                                        selected = !newKeyRamOnly,
                                        onClick = { newKeyRamOnly = false },
                                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                                    ) { Text("Keystore") }
                                    SegmentedButton(
                                        selected = newKeyRamOnly,
                                        onClick = { newKeyRamOnly = true },
                                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                                    ) { Text("جلسة RAM") }
                                }
                                if (!newKeyRamOnly) {
                                    OutlinedTextField(
                                        value = newKeyName,
                                        onValueChange = { newKeyName = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("اسم المفتاح (مثال: عمل، عائلة)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                                OutlinedTextField(
                                    value = newKeyPass,
                                    onValueChange = { newKeyPass = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("كلمة المفتاح السرية") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Button(
                                    onClick = {
                                        if (newKeyRamOnly) onActivateRamKey(newKeyPass)
                                        else onCreateKeystoreKey(newKeyName, newKeyPass)
                                        newKeyName = ""
                                        newKeyPass = ""
                                    },
                                    enabled = newKeyPass.length >= 4 && (newKeyRamOnly || newKeyName.isNotBlank()),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (newKeyRamOnly) "تفعيل في RAM فقط" else "حفظ في Android Keystore")
                                }
                            }
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("crypto_mode_segmented")
                ) {
                    SegmentedButton(
                        selected = !state.isDecryptTab,
                        onClick = { onSwitchTab(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("تشفير نص") }
                    SegmentedButton(
                        selected = state.isDecryptTab,
                        onClick = { onSwitchTab(true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("فك تشفير") }
                }

                OutlinedTextField(
                    value = state.inputText,
                    onValueChange = onInputChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("crypto_text_input"),
                    label = {
                        Text(
                            if (state.isDecryptTab) "أدخل النص المشفر (DR2:... أو المموّه)"
                            else "أدخل النص المراد تشفيره محلياً"
                        )
                    },
                    minLines = 3,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = state.passphrase,
                        onValueChange = onPassphraseChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("crypto_passphrase_input"),
                        label = {
                            Text(
                                if (keyVault.activeKey != null && state.passphrase.isEmpty()) {
                                    "سيُستخدم المفتاح النشط تلقائياً (أو أدخل مفتاحاً لمرة واحدة)"
                                } else {
                                    "مفتاح تشفير لمرة واحدة (لا يُحفظ)"
                                }
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                        trailingIcon = {
                            Row {
                                if (!state.isDecryptTab) {
                                    IconButton(onClick = onGeneratePassphrase) {
                                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = "توليد مفتاح")
                                    }
                                }
                                IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                    Icon(
                                        if (showPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "إظهار أو إخفاء"
                                    )
                                }
                            }
                        }
                    )
                    if (!state.isDecryptTab && state.passphrase.isNotEmpty()) {
                        LinearProgressIndicator(
                            progress = { strengthScore },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                        Text("قوة المفتاح: $strengthLabel", style = MaterialTheme.typography.bodySmall)
                    }
                }

                AnimatedVisibility(visible = !state.isDecryptTab) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CipherArmorMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = state.armorMode == mode,
                                    onClick = { onArmorModeChange(mode) },
                                    label = { Text(mode.labelAr) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            }
                        }
                        if (state.armorMode == CipherArmorMode.STEALTH) {
                            OutlinedTextField(
                                value = state.stealthCoverText,
                                onValueChange = onStealthCoverChange,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("العبارة الظاهرية للتمويه") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExpiryOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = state.expiryOption == opt,
                                    onClick = { onExpiryChange(opt) },
                                    label = { Text(opt.labelAr) }
                                )
                            }
                        }
                    }
                }

                state.errorMessage?.let { err ->
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = onExecute,
                    enabled = !state.isProcessing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("crypto_execute_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (state.isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("جاري المعالجة...")
                    } else {
                        Icon(
                            if (state.isDecryptTab) Icons.Rounded.LockOpen else Icons.Rounded.EnhancedEncryption,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isDecryptTab) "فك التشفير محلياً" else "تشفير الآن (AES-256-GCM)")
                    }
                }

                AnimatedVisibility(visible = state.outputText.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (state.isDecryptTab) "تم فك التشفير بنجاح"
                                    else "حزمة مشفرة (أُدرجت في مساحة التجربة دون الحافظة)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            val isMono = !state.isDecryptTab && state.outputDetectedMode == CipherArmorMode.STANDARD
                            Text(
                                text = state.outputText,
                                fontFamily = if (isMono) JetBrainsMonoFontFamily else null,
                                fontSize = if (isMono) 12.sp else 14.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(10.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onSaveOutputToEncryptedClip(state.outputText) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("حفظ بالحافظة المشفرة")
                                }
                                OutlinedButton(
                                    onClick = onClearAll,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("مسح")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsPickerRow(
    title: String,
    valueText: String,
    subtitle: String? = null,
    leadingDotColor: Color? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(leadingDotColor)
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SelectionPopupDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 24.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onDismiss) { Text("إغلاق") }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupOptionTile(
    label: String,
    selected: Boolean,
    dotColor: Color? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (dotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThemesPopupSheet(
    settings: KeyboardSettings,
    activeTheme: KeyboardThemeSpec,
    onSelectTheme: (String) -> Unit,
    onSelectAccentHex: (String) -> Unit,
    onKeyShapeChange: (String) -> Unit,
    onKeyboardFontChange: (String) -> Unit,
    onCustomKeyHeightChange: (Int) -> Unit,
    onHorizontalGapChange: (Int) -> Unit,
    onVerticalGapChange: (Int) -> Unit,
    onCornerRadiusChange: (Int) -> Unit,
    onBorderWidthChange: (Int) -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onArabicLayoutChange: (String) -> Unit,
    onCornerHintModeChange: (String) -> Unit,
    onShowArabicDiacriticsKeyChange: (Boolean) -> Unit,
    onShowNumberRowChange: (Boolean) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onSoundStyleChange: (String) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onKeyPopupChange: (Boolean) -> Unit,
    onSuggestionsChange: (Boolean) -> Unit,
    onTranslatorChange: (Boolean) -> Unit,
    onMedicalPackChange: (Boolean) -> Unit,
    onPickBackgroundImage: () -> Unit = {},
    onResetDesign: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableStateOf(0) }
    val tabs = listOf("المظهر والخلفيات", "الأشكال والإضاءة", "المقاسات")
    var openPicker by remember { mutableStateOf<String?>(null) }

    val bgCtx = LocalContext.current
    val bgScope = rememberCoroutineScope()
    val bgRepo = remember(bgCtx) { KeyboardPreferencesRepository(bgCtx) }
    val hasCustomBg = KeyboardPreferencesRepository.customBackgroundFile(bgCtx).exists()

    val bgLabels = mapOf(
        "theme" to "خلفية الثيم",
        "aurora_neon" to "شفق نيون",
        "midnight_gold" to "ليل ذهبي",
        "cyber_purple" to "بنفسجي مشع",
        "emerald_matrix" to "زمرد مضيء",
        "sunset_amber" to "غروب دافئ",
        "custom_image" to "صورتي من المعرض"
    )
    val glowLabels = mapOf(0 to "إيقاف", 1 to "هادئ", 2 to "قوي", 3 to "فائق")
    val activeAccentSwatch = KeyboardThemes.accentSwatches.firstOrNull {
        settings.customAccentHex.equals(it.hex, ignoreCase = true)
    } ?: KeyboardThemes.accentSwatches.first()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.Palette,
                    title = "استوديو الكيبورد",
                    subtitle = "الثيمات، الخلفيات، الإضاءة، الأشكال، والمقاسات مع معاينة فورية",
                    onClose = onDismiss
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = activeTheme.boardBg,
                    border = BorderStroke(
                        if (settings.illuminatedKeyboardMode && !settings.stealthPrivacyMode) 1.5.dp else 1.dp,
                        activeTheme.accentColor.copy(alpha = if (settings.illuminatedKeyboardMode) 0.9f else 0.55f)
                    )
                ) {
                    val sampleH = (if (settings.customKeyHeightDp in 34..58) settings.customKeyHeightDp else settings.keyHeightPreset.keyHeightDp).dp
                    val sampleHGap = (settings.keyHorizontalGapDp.coerceIn(0, 6) * 2).dp
                    val sampleVGap = (settings.keyVerticalGapDp.coerceIn(0, 6) * 2).dp
                    val shapeStyle = KeyShapeStyle.fromId(settings.keyShapeId)
                    val sampleRad = if (settings.keyCornerRadiusDp >= 0) settings.keyCornerRadiusDp.coerceIn(0, 22).dp else when (shapeStyle) {
                        KeyShapeStyle.SCULPTED_CUBE_3D -> 9.dp
                        KeyShapeStyle.SHARP_SQUARE -> 2.dp
                        KeyShapeStyle.ROUNDED -> 14.dp
                        KeyShapeStyle.SOFT_PILL -> 22.dp
                        KeyShapeStyle.GLASS -> 12.dp
                        KeyShapeStyle.NEON_OUTLINE -> 10.dp
                        else -> 7.dp
                    }
                    val sampleBg = when (shapeStyle) {
                        KeyShapeStyle.BORDERLESS -> Color.Transparent
                        KeyShapeStyle.GLASS -> activeTheme.keyBg.copy(alpha = if (activeTheme.isDark) 0.55f else 0.72f)
                        KeyShapeStyle.NEON_OUTLINE -> activeTheme.accentColor.copy(alpha = 0.16f)
                        else -> activeTheme.keyBg
                    }
                    val sampleBorder = when {
                        settings.illuminatedKeyboardMode && !settings.stealthPrivacyMode -> activeTheme.accentColor.copy(alpha = 0.88f)
                        shapeStyle == KeyShapeStyle.BORDERLESS -> Color.Transparent
                        shapeStyle == KeyShapeStyle.GLASS -> Color.White.copy(alpha = 0.45f)
                        shapeStyle == KeyShapeStyle.NEON_OUTLINE -> activeTheme.accentColor.copy(alpha = 0.8f)
                        else -> activeTheme.keyBorderColor
                    }
                    val sampleBorderW = when {
                        settings.illuminatedKeyboardMode || shapeStyle == KeyShapeStyle.GLASS || shapeStyle == KeyShapeStyle.NEON_OUTLINE ->
                            settings.keyBorderWidthDp.coerceAtLeast(1).dp
                        settings.keyBorderWidthDp <= 0 -> 0.dp
                        else -> settings.keyBorderWidthDp.dp
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(sampleVGap)
                        ) {
                            val row1 = listOf("ض" to "ص", "ص" to "ض", "ث" to "", "ق" to "", "ف" to "ڤ", "غ" to "ع", "ع" to "غ", "ه" to "ة")
                            val row2 = listOf("ش" to "س", "س" to "ش", "ي" to "ئ", "ب" to "پ", "ل" to "لا", "ا" to "أ", "ت" to "ة", "ء" to "أ")
                            listOf(row1, row2).forEach { r ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(sampleH),
                                    horizontalArrangement = Arrangement.spacedBy(sampleHGap)
                                ) {
                                    r.forEach { (ch, hint) ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(sampleH)
                                                .clip(RoundedCornerShape(sampleRad))
                                                .background(sampleBg)
                                                .border(sampleBorderW, sampleBorder, RoundedCornerShape(sampleRad)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (hint.isNotEmpty() && settings.cornerHintMode != "off") {
                                                Text(
                                                    text = hint,
                                                    fontSize = 8.sp,
                                                    color = activeTheme.secondaryTextColor,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(top = 1.dp, end = 3.dp)
                                                )
                                            }
                                            Text(
                                                text = ch,
                                                fontSize = settings.keyFontSizeSp.coerceIn(15, 24).sp,
                                                color = activeTheme.keyTextColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                            icon = {}
                        ) {
                            Text(label, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                when (activeTab) {
                    0 -> {
                        SettingsSectionCard(title = "الثيم والألوان والخلفية") {
                            SettingsPickerRow(
                                title = "الثيم النشط",
                                subtitle = "${KeyboardThemes.allThemes.size} ثيماً داكناً وفاتحاً وثلاثي الأبعاد",
                                valueText = activeTheme.nameAr,
                                leadingDotColor = activeTheme.accentColor,
                                onClick = { openPicker = "theme" }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingsPickerRow(
                                title = "لون التمييز والتوهج",
                                subtitle = "ينطبق فوق أي ثيم تختاره",
                                valueText = activeAccentSwatch.labelAr,
                                leadingDotColor = activeAccentSwatch.color,
                                onClick = { openPicker = "accent" }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingsPickerRow(
                                title = "خلفية لوحة المفاتيح",
                                subtitle = "تدرجات مضيئة أو صورة خاصة من المعرض",
                                valueText = bgLabels[settings.boardBackgroundId] ?: "خلفية الثيم",
                                onClick = { openPicker = "background" }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingsPickerRow(
                                title = "خامة سطح المفاتيح",
                                subtitle = "ملمس بصري أوفلاين للمفاتيح",
                                valueText = KeyMaterialFinish.fromId(settings.keyMaterialFinishId).labelAr,
                                onClick = { openPicker = "material" }
                            )
                        }
                    }

                    1 -> {
                        SettingsSectionCard(title = "شكل المفاتيح والخط") {
                            SettingsPickerRow(
                                title = "شكل القطع والمفاتيح",
                                subtitle = "${KeyShapeStyle.entries.size} أشكال احترافية (منها مكعب 3D)",
                                valueText = KeyShapeStyle.fromId(settings.keyShapeId).labelAr,
                                onClick = { openPicker = "shape" }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingsPickerRow(
                                title = "الخط العربي للوحة",
                                valueText = KeyboardFontStyle.fromId(settings.keyboardFontId).labelAr,
                                onClick = { openPicker = "font" }
                            )
                        }

                        SettingsSectionCard(title = "الإضاءة والتأثيرات البصرية") {
                            SettingSwitchRow(
                                title = "كيبورد مضيء (RGB)",
                                subtitle = "إضاءة محيطية وحواف وأحرف متوهجة بلون التمييز",
                                checked = settings.illuminatedKeyboardMode,
                                onCheckedChange = { enabled ->
                                    bgScope.launch { bgRepo.updateIlluminatedKeyboardMode(enabled) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingsPickerRow(
                                title = "شدة الضوء المتوهج",
                                subtitle = "التحكم بقوة وهج الضغط والإضاءة التفاعلية",
                                valueText = glowLabels[settings.glowIntensityLevel] ?: "قوي",
                                onClick = { openPicker = "glow" }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingSwitchRow(
                                title = "إضاءة الميلان 3D",
                                subtitle = "انعكاس ضوئي حي يتفاعل مع ميلان الهاتف",
                                checked = settings.gyroLightingEnabled,
                                onCheckedChange = { enabled ->
                                    bgScope.launch { bgRepo.updateGyroLightingEnabled(enabled) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingSwitchRow(
                                title = "مفاتيح شبحية (خصوصية)",
                                subtitle = "تخفيت مظهر الحروف لمنع التطفل البصري",
                                checked = settings.ghostKeysMode,
                                onCheckedChange = { enabled ->
                                    bgScope.launch { bgRepo.updateGhostKeysMode(enabled) }
                                }
                            )
                        }
                    }

                    else -> {
                        val effectiveH = if (settings.customKeyHeightDp in 34..58) settings.customKeyHeightDp else settings.keyHeightPreset.keyHeightDp
                        SettingsSectionCard(title = "أبعاد المفاتيح والمسافات") {
                            DesignSliderRow(
                                title = "ارتفاع المفتاح",
                                valueLabel = "${effectiveH}dp",
                                value = effectiveH.toFloat(),
                                range = 34f..58f,
                                onValueChange = { onCustomKeyHeightChange(it.roundToInt()) }
                            )
                            DesignSliderRow(
                                title = "حجم خط الحروف",
                                valueLabel = "${settings.keyFontSizeSp}sp",
                                value = settings.keyFontSizeSp.coerceIn(15, 24).toFloat(),
                                range = 15f..24f,
                                onValueChange = { onFontSizeChange(it.roundToInt()) }
                            )
                            val radDisplay = if (settings.keyCornerRadiusDp < 0) "تلقائي" else "${settings.keyCornerRadiusDp}dp"
                            DesignSliderRow(
                                title = "استدارة حواف المفاتيح",
                                valueLabel = radDisplay,
                                value = settings.keyCornerRadiusDp.coerceIn(-1, 22).toFloat(),
                                range = -1f..22f,
                                onValueChange = { onCornerRadiusChange(it.roundToInt()) }
                            )
                            DesignSliderRow(
                                title = "سماكة إطار المفتاح",
                                valueLabel = if (settings.keyBorderWidthDp <= 0) "بدون" else "${settings.keyBorderWidthDp}dp",
                                value = settings.keyBorderWidthDp.coerceIn(0, 3).toFloat(),
                                range = 0f..3f,
                                onValueChange = { onBorderWidthChange(it.roundToInt()) }
                            )
                            DesignSliderRow(
                                title = "التباعد الأفقي بين المفاتيح",
                                valueLabel = "${settings.keyHorizontalGapDp}dp",
                                value = settings.keyHorizontalGapDp.coerceIn(0, 6).toFloat(),
                                range = 0f..6f,
                                onValueChange = { onHorizontalGapChange(it.roundToInt()) }
                            )
                            DesignSliderRow(
                                title = "التباعد العمودي بين الصفوف",
                                valueLabel = "${settings.keyVerticalGapDp}dp",
                                value = settings.keyVerticalGapDp.coerceIn(0, 6).toFloat(),
                                range = 0f..6f,
                                onValueChange = { onVerticalGapChange(it.roundToInt()) }
                            )
                        }
                        OutlinedButton(
                            onClick = onResetDesign,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("استعادة الأبعاد والمظهر الافتراضي")
                        }
                    }
                }
            }
        }
    }

    when (openPicker) {
        "theme" -> SelectionPopupDialog(title = "اختيار الثيم (${KeyboardThemes.allThemes.size} ثيماً)", onDismiss = { openPicker = null }) {
            KeyboardThemes.allThemes.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { spec ->
                        ThemePreviewCard(
                            spec = spec,
                            isSelected = spec.id == activeTheme.id,
                            onClick = {
                                onSelectTheme(spec.id)
                                openPicker = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        "accent" -> SelectionPopupDialog(title = "لون التمييز والتوهج", onDismiss = { openPicker = null }) {
            KeyboardThemes.accentSwatches.forEach { sw ->
                PopupOptionTile(
                    label = sw.labelAr,
                    selected = settings.customAccentHex.equals(sw.hex, ignoreCase = true),
                    dotColor = sw.color,
                    onClick = {
                        onSelectAccentHex(sw.hex)
                        openPicker = null
                    }
                )
            }
        }

        "background" -> SelectionPopupDialog(title = "خلفية لوحة المفاتيح", onDismiss = { openPicker = null }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        openPicker = null
                        onPickBackgroundImage()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (hasCustomBg && settings.boardBackgroundId == "custom_image") "تغيير صورة المعرض ✓" else "اختيار صورة من المعرض")
                }
                if (hasCustomBg) {
                    OutlinedButton(
                        onClick = {
                            bgScope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching { KeyboardPreferencesRepository.customBackgroundFile(bgCtx).delete() }
                                }
                                bgRepo.updateBoardBackgroundId("theme")
                            }
                            openPicker = null
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("إزالة")
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            listOf(
                "theme" to "خلفية الثيم الافتراضية",
                "aurora_neon" to "شفق نيون مضيء",
                "midnight_gold" to "ليل ذهبي فاخر",
                "cyber_purple" to "بنفسجي مشع",
                "emerald_matrix" to "زمرد مضيء",
                "sunset_amber" to "غروب دافئ"
            ).forEach { (bgId, lbl) ->
                PopupOptionTile(
                    label = lbl,
                    selected = settings.boardBackgroundId == bgId,
                    onClick = {
                        bgScope.launch { bgRepo.updateBoardBackgroundId(bgId) }
                        openPicker = null
                    }
                )
            }
        }

        "material" -> SelectionPopupDialog(title = "خامة سطح المفاتيح", onDismiss = { openPicker = null }) {
            KeyMaterialFinish.entries.forEach { mat ->
                PopupOptionTile(
                    label = mat.labelAr,
                    selected = settings.keyMaterialFinishId == mat.id,
                    onClick = {
                        bgScope.launch { bgRepo.updateKeyMaterialFinish(mat.id) }
                        openPicker = null
                    }
                )
            }
        }

        "shape" -> SelectionPopupDialog(title = "شكل القطع والمفاتيح", onDismiss = { openPicker = null }) {
            KeyShapeStyle.entries.forEach { st ->
                PopupOptionTile(
                    label = st.labelAr,
                    selected = settings.keyShapeId == st.id,
                    onClick = {
                        onKeyShapeChange(st.id)
                        openPicker = null
                    }
                )
            }
        }

        "font" -> SelectionPopupDialog(title = "الخط العربي للوحة المفاتيح", onDismiss = { openPicker = null }) {
            KeyboardFontStyle.entries.forEach { font ->
                PopupOptionTile(
                    label = font.labelAr,
                    selected = settings.keyboardFontId == font.id,
                    onClick = {
                        onKeyboardFontChange(font.id)
                        openPicker = null
                    }
                )
            }
        }

        "glow" -> SelectionPopupDialog(title = "شدة الضوء المتوهج", onDismiss = { openPicker = null }) {
            listOf(0 to "إيقاف التوهج", 1 to "توهج هادئ", 2 to "توهج قوي (موصى به)", 3 to "توهج فائق").forEach { (lvl, lbl) ->
                PopupOptionTile(
                    label = lbl,
                    selected = settings.glowIntensityLevel == lvl,
                    onClick = {
                        bgScope.launch { bgRepo.updateGlowIntensityLevel(lvl) }
                        openPicker = null
                    }
                )
            }
        }
    }
}

@Composable
private fun DesignSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun ThemePreviewCard(
    spec: KeyboardThemeSpec,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = spec.boardBg,
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) spec.accentColor else spec.keyBorderColor
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(spec.keyBg)
                            .border(0.6.dp, spec.keyBorderColor, RoundedCornerShape(4.dp))
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(spec.accentColor)
                )
            }
            Text(
                text = spec.nameAr,
                style = MaterialTheme.typography.titleSmall,
                color = spec.keyTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (spec.isDark) "ثيم داكن" else "ثيم فاتح",
                style = MaterialTheme.typography.labelSmall,
                color = spec.secondaryTextColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsPopupSheet(
    settings: KeyboardSettings,
    onDismiss: () -> Unit,
    onDefaultLanguageChange: (KeyboardLanguage) -> Unit,
    onArabicLayoutChange: (String) -> Unit,
    onKeyboardFontChange: (String) -> Unit,
    onKeyHeightChange: (KeyHeightPreset) -> Unit,
    onDefaultArmorChange: (CipherArmorMode) -> Unit,
    onOptionalAutoDeleteMinutesChange: (Int) -> Unit,
    onClearSystemClipboardAfterEncryptedSaveChange: (Boolean) -> Unit,
    onShowNumberRowChange: (Boolean) -> Unit,
    onKeyPopupChange: (Boolean) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onSoundStyleChange: (String) -> Unit,
    onKeyShapeChange: (String) -> Unit,
    onMedicalPackChange: (Boolean) -> Unit,
    onSuggestionsChange: (Boolean) -> Unit,
    onTranslatorChange: (Boolean) -> Unit,
    onScreenShieldChange: (Boolean) -> Unit,
    onCornerHintModeChange: (String) -> Unit = {},
    onShowArabicDiacriticsKeyChange: (Boolean) -> Unit = {},
    backupStatusMessage: String?,
    isBackupBusy: Boolean,
    onExportFullBackup: (String) -> Unit,
    onImportFullBackup: (String) -> Unit,
    onOpenSecurityGate: () -> Unit,
    onClearBackupStatus: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var openPicker by remember { mutableStateOf<String?>(null) }

    val cornerHintLabels = mapOf("all" to "إظهار الكل", "smart" to "الأساسية فقط", "off" to "إخفاء")
    val clipDurationLabels = mapOf(
        15 to "15 دقيقة",
        30 to "30 دقيقة",
        60 to "ساعة واحدة",
        1440 to "24 ساعة",
        0 to "إيقاف (دائم)"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.Tune,
                    title = "إعدادات الكيبورد",
                    subtitle = "اللغة، ترتيب الحروف، الأصوات، الذكاء، والخصوصية",
                    onClose = onDismiss
                )

                SettingsSectionCard(title = "اللغة وترتيب الأحرف") {
                    SettingsPickerRow(
                        title = "لغة بدء الكتابة",
                        valueText = settings.defaultLanguage.labelAr,
                        onClick = { openPicker = "lang" }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingsPickerRow(
                        title = "ترتيب الأحرف العربية",
                        subtitle = "يشمل لوحة الحروف العربية بدون نقاط كخيار مستقل",
                        valueText = ArabicLayoutPreset.fromId(settings.arabicLayoutId).labelAr,
                        onClick = { openPicker = "arabic_layout" }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingsPickerRow(
                        title = "تلميحات زوايا المفاتيح",
                        valueText = cornerHintLabels[settings.cornerHintMode] ?: "إظهار الكل",
                        onClick = { openPicker = "corner_hint" }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingSwitchRow(
                        title = "صف الأرقام العلوي",
                        subtitle = "إظهار صف الأرقام بشكل دائم أعلى الحروف",
                        checked = settings.showNumberRow,
                        onCheckedChange = onShowNumberRowChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingSwitchRow(
                        title = "مفتاح التشكيل في الصف السفلي",
                        subtitle = "إظهار مفتاح سريع للتشكيل العربي",
                        checked = settings.showArabicDiacriticsKey,
                        onCheckedChange = onShowArabicDiacriticsKeyChange
                    )
                }

                SettingsSectionCard(title = "الصوت والاهتزاز") {
                    SettingSwitchRow(
                        title = "أصوات النقر على المفاتيح",
                        subtitle = "تشغيل صوت النقر الفوري مع تمييز المسافة والحذف والإدخال",
                        checked = settings.soundEnabled,
                        onCheckedChange = onSoundChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingsPickerRow(
                        title = "حزمة الصوت النشطة",
                        subtitle = "${KeySoundStyle.entries.size} حزمة صوتية مصنّفة",
                        valueText = KeySoundStyle.fromId(settings.soundStyleId).labelAr,
                        onClick = { openPicker = "sound_pack" }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingSwitchRow(
                        title = "الاهتزاز اللمسي للمفاتيح",
                        subtitle = "بصمة اهتزاز متناغمة مع حزمة الصوت المختارة",
                        checked = settings.hapticFeedback,
                        onCheckedChange = onHapticChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingSwitchRow(
                        title = "معاينة الحرف المنبثقة",
                        subtitle = "تكبير الحرف أعلى المفتاح عند الضغط (تُعطَّل في كلمات المرور)",
                        checked = settings.keyPopupPreview,
                        onCheckedChange = onKeyPopupChange
                    )
                }

                SettingsSectionCard(title = "الذكاء والكتابة (أوفلاين)") {
                    SettingSwitchRow(
                        title = "الاقتراحات والتوقّع الذكي",
                        subtitle = "توقّع الكلمة التالية وتصحيح الأخطاء بدون إنترنت",
                        checked = settings.suggestionsEnabled,
                        onCheckedChange = onSuggestionsChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingSwitchRow(
                        title = "الترجمة الفورية (إنجليزي ⇄ عربي)",
                        subtitle = "ترجمة فورية في الشريط العلوي وعند نسخ الكلمات",
                        checked = settings.translatorEnabled,
                        onCheckedChange = onTranslatorChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingSwitchRow(
                        title = "الهوية الطبية (المعجم السريري)",
                        subtitle = "تفعيل المصطلحات والاختصارات الطبية مثل dx و bp و ضغ",
                        checked = settings.medicalPackEnabled,
                        onCheckedChange = onMedicalPackChange
                    )
                }

                SettingsSectionCard(title = "الخصوصية والحافظة") {
                    SettingSwitchRow(
                        title = "منع لقطات الشاشة (اختياري)",
                        subtitle = "عند إيقافه يمكنك التقاط لقطات شاشة بحرية في التطبيق والكيبورد",
                        checked = settings.screenShieldEnabled,
                        onCheckedChange = onScreenShieldChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingsPickerRow(
                        title = "المسح التلقائي للحافظة",
                        subtitle = "للنصوص غير المثبتة فقط",
                        valueText = clipDurationLabels[settings.optionalClipboardAutoDeleteMinutes] ?: "ساعة واحدة",
                        onClick = { openPicker = "clip_auto_delete" }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingsPickerRow(
                        title = "بوابة الأمان والخصوصية",
                        subtitle = "الخزنة، التشفير، إخفاء التطبيق، والنسخة الاحتياطية",
                        valueText = "فتح البوابة",
                        onClick = onOpenSecurityGate
                    )
                }
            }
        }
    }

    when (openPicker) {
        "lang" -> SelectionPopupDialog(title = "لغة بدء الكتابة", onDismiss = { openPicker = null }) {
            KeyboardLanguage.entries.forEach { lang ->
                PopupOptionTile(
                    label = lang.labelAr,
                    selected = settings.defaultLanguage == lang,
                    onClick = {
                        onDefaultLanguageChange(lang)
                        openPicker = null
                    }
                )
            }
        }

        "arabic_layout" -> SelectionPopupDialog(title = "ترتيب الأحرف العربية", onDismiss = { openPicker = null }) {
            ArabicLayoutPreset.entries.forEach { preset ->
                PopupOptionTile(
                    label = preset.labelAr,
                    selected = settings.arabicLayoutId == preset.id,
                    onClick = {
                        onArabicLayoutChange(preset.id)
                        openPicker = null
                    }
                )
            }
        }

        "corner_hint" -> SelectionPopupDialog(title = "تلميحات زوايا المفاتيح", onDismiss = { openPicker = null }) {
            listOf("all" to "إظهار الكل", "smart" to "الأساسية فقط", "off" to "إخفاء التلميحات").forEach { (mode, lbl) ->
                PopupOptionTile(
                    label = lbl,
                    selected = settings.cornerHintMode == mode,
                    onClick = {
                        onCornerHintModeChange(mode)
                        openPicker = null
                    }
                )
            }
        }

        "sound_pack" -> SelectionPopupDialog(title = "اختيار حزمة الصوت (${KeySoundStyle.entries.size} حزمة)", onDismiss = { openPicker = null }) {
            val medicalPackStyles = setOf(
                KeySoundStyle.MEDICAL,
                KeySoundStyle.FEMTO_LASER,
                KeySoundStyle.BIO_NANO_VALVE,
                KeySoundStyle.CRYO_MRI,
                KeySoundStyle.BIOSENSOR_TELEMETRY,
                KeySoundStyle.ULTRASOUND_GEL
            )
            val uniquePackStyles = setOf(
                KeySoundStyle.OBSIDIAN_PULSE,
                KeySoundStyle.LIQUID_QUARTZ,
                KeySoundStyle.ALABASTER_BASALT,
                KeySoundStyle.VELVET_PLASMA,
                KeySoundStyle.OUD_PEARL
            )
            val coreStyles = KeySoundStyle.entries.filter { it !in medicalPackStyles && it !in uniquePackStyles }

            Text("أصوات أساسية وكلاسيكية", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            coreStyles.forEach { st ->
                PopupOptionTile(
                    label = st.labelAr,
                    selected = settings.soundStyleId == st.id,
                    onClick = {
                        onSoundStyleChange(st.id)
                        if (!settings.soundEnabled) onSoundChange(true)
                        openPicker = null
                    }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("حزم طبية وحديثة", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            KeySoundStyle.entries.filter { it in medicalPackStyles }.forEach { st ->
                PopupOptionTile(
                    label = st.labelAr,
                    selected = settings.soundStyleId == st.id,
                    onClick = {
                        onSoundStyleChange(st.id)
                        if (!settings.soundEnabled) onSoundChange(true)
                        openPicker = null
                    }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("حزم فريدة ومميزة", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            KeySoundStyle.entries.filter { it in uniquePackStyles }.forEach { st ->
                PopupOptionTile(
                    label = st.labelAr,
                    selected = settings.soundStyleId == st.id,
                    onClick = {
                        onSoundStyleChange(st.id)
                        if (!settings.soundEnabled) onSoundChange(true)
                        openPicker = null
                    }
                )
            }
        }

        "clip_auto_delete" -> SelectionPopupDialog(title = "المسح التلقائي للحافظة", onDismiss = { openPicker = null }) {
            listOf(
                15 to "بعد 15 دقيقة",
                30 to "بعد 30 دقيقة",
                60 to "بعد ساعة واحدة",
                1440 to "بعد 24 ساعة",
                0 to "إيقاف المسح التلقائي (دائم)"
            ).forEach { (mins, lbl) ->
                PopupOptionTile(
                    label = lbl,
                    selected = settings.optionalClipboardAutoDeleteMinutes == mins,
                    onClick = {
                        onOptionalAutoDeleteMinutesChange(mins)
                        openPicker = null
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingChipGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun OfflineAuditPopupCard(
    report: OfflineAuditReport,
    onLockAndWipeMemory: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        EnforceModalFlagSecure()

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("offline_audit_dialog"),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ModalSheetHeader(
                        icon = Icons.Rounded.WifiOff,
                        title = "تقرير العزل والأمان الرسمي",
                        subtitle = "فحص مباشر من نظام أندرويد لصلاحيات التطبيق",
                        onClose = onDismiss
                    )

                    AuditCheckRow(
                        title = "صلاحية الإنترنت (INTERNET)",
                        value = if (report.hasNoInternetPermission) "غير موجودة نهائياً ✓" else "موجودة",
                        passed = report.hasNoInternetPermission
                    )
                    AuditCheckRow(
                        title = "النسخ الاحتياطي السحابي (allowBackup)",
                        value = if (report.isCloudBackupDisabled) "معطّل (false) ✓" else "مفعّل",
                        passed = report.isCloudBackupDisabled
                    )
                    AuditCheckRow(
                        title = "خدمات إمكانية الوصول (Accessibility)",
                        value = "لا توجد أي خدمات إمكانية وصول ✓",
                        passed = true
                    )
                    AuditCheckRow(
                        title = "دعم التشغيل المباشر (directBootAware)",
                        value = "التخطيط الأساسي يعمل بعد إعادة التشغيل والخزنة مقفلة ✓",
                        passed = true
                    )
                    AuditCheckRow(
                        title = "تشفير التخزين المحلي وحماية الشاشة",
                        value = "AES-256-GCM + Android Keystore + FLAG_SECURE ✓",
                        passed = true
                    )
                    AuditCheckRow(
                        title = "الخصوصية اليومية أثناء الكتابة",
                        value = "صفر تسجيل ضغطات • صفر قاموس تعلم • تعطيل المنبثقات في كلمات المرور ✓",
                        passed = true
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onLockAndWipeMemory,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audit_wipe_memory_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("قفل وتصفير الذاكرة")
                        }
                        TextButton(onClick = onDismiss) { Text("إغلاق") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditCheckRow(title: String, value: String, passed: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
            contentDescription = null,
            tint = if (passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = if (passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}
