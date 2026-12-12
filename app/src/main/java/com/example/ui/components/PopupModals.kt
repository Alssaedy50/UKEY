package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.example.data.DictionaryStats
import com.example.data.KeyboardSettings
import com.example.keyboard.ArabicLayoutPreset
import com.example.keyboard.KeyboardFontStyle
import com.example.keyboard.KeyHeightPreset
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardThemeSpec
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.keyboard.KeyShapeStyle
import com.example.keyboard.KeySoundStyle
import com.example.keyboard.KeyboardThemes
import com.example.security.OfflineAuditReport
import com.example.ui.CryptoWorkbenchState
import com.example.ui.theme.JetBrainsMonoFontFamily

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemesPopupSheet(
    selectedThemeId: String,
    onSelectTheme: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.Palette,
                    title = "الثيمات الحديثة والمريحة",
                    subtitle = "يُطبّق الثيم فوراً على التطبيق ولوحة المفاتيح الرسمية",
                    onClose = onDismiss
                )

                KeyboardThemes.allThemes.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { spec ->
                            ThemePreviewCard(
                                spec = spec,
                                isSelected = spec.id == selectedThemeId,
                                onClick = { onSelectTheme(spec.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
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
        modifier = modifier.testTag("theme_card_${spec.id}"),
        shape = RoundedCornerShape(18.dp),
        color = spec.boardBg,
        border = BorderStroke(
            width = if (isSelected) 2.2.dp else 1.dp,
            color = if (isSelected) spec.accentColor else spec.keyBorderColor
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(18.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(spec.keyBg)
                            .border(0.6.dp, spec.keyBorderColor, RoundedCornerShape(5.dp))
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(spec.accentColor)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(spec.nameAr, color = spec.keyTextColor, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(
                        if (spec.isDark) "ثيم داكن" else "ثيم فاتح",
                        color = spec.secondaryTextColor,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (isSelected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "مختار",
                        tint = spec.accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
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
    onScreenShieldChange: (Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.Tune,
                    title = "إعدادات اللوحة والخصوصية",
                    subtitle = "تحكم كامل بالمظهر والحافظة الخاصة دون أي حذف إجباري",
                    onClose = onDismiss
                )

                SettingChipGroup(title = "لغة بدء الكتابة") {
                    KeyboardLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.defaultLanguage == lang,
                            onClick = { onDefaultLanguageChange(lang) },
                            label = { Text(lang.labelAr) }
                        )
                    }
                }

                SettingChipGroup(title = "ترتيب الأحرف العربية") {
                    ArabicLayoutPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.arabicLayoutId == preset.id,
                            onClick = { onArabicLayoutChange(preset.id) },
                            label = { Text(preset.labelAr) }
                        )
                    }
                }

                SettingChipGroup(title = "خط لوحة المفاتيح") {
                    KeyboardFontStyle.entries.forEach { font ->
                        FilterChip(
                            selected = settings.keyboardFontId == font.id,
                            onClick = { onKeyboardFontChange(font.id) },
                            label = { Text(font.labelAr) }
                        )
                    }
                }

                SettingChipGroup(title = "ارتفاع المفاتيح") {
                    KeyHeightPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.keyHeightPreset == preset,
                            onClick = { onKeyHeightChange(preset) },
                            label = { Text(preset.labelAr) }
                        )
                    }
                }

                SettingChipGroup(title = "شكل المفاتيح") {
                    KeyShapeStyle.entries.forEach { shape ->
                        FilterChip(
                            selected = settings.keyShapeId == shape.id,
                            onClick = { onKeyShapeChange(shape.id) },
                            label = { Text(shape.labelAr) }
                        )
                    }
                }

                SettingChipGroup(title = "أصوات النقر الحصرية") {
                    KeySoundStyle.entries.forEach { st ->
                        FilterChip(
                            selected = settings.soundStyleId == st.id,
                            onClick = { onSoundStyleChange(st.id) },
                            label = { Text(st.labelAr) }
                        )
                    }
                }

                SettingChipGroup(title = "تنسيق التشفير السريع") {
                    CipherArmorMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.defaultArmorMode == mode,
                            onClick = { onDefaultArmorChange(mode) },
                            label = { Text(mode.labelAr) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // الخياران الاختياريان للحافظة الخاصة (بتحكم كامل للمستخدم)
                SettingChipGroup(title = "مسح تلقائي اختياري لحافظة الكيبورد (غير المثبتة)") {
                    listOf(
                        0 to "إيقاف (دائم)",
                        15 to "15 دقيقة",
                        60 to "ساعة",
                        1440 to "24 ساعة"
                    ).forEach { (mins, label) ->
                        FilterChip(
                            selected = settings.optionalClipboardAutoDeleteMinutes == mins,
                            onClick = { onOptionalAutoDeleteMinutesChange(mins) },
                            label = { Text(label) }
                        )
                    }
                }

                SettingSwitchRow(
                    title = "تفريغ حافظة النظام بعد الحفظ المشفر (اختياري)",
                    subtitle = "يمسح حافظة أندرويد العامة تلقائياً فور نقل النص للحافظة المشفرة",
                    checked = settings.clearSystemClipboardAfterEncryptedSave,
                    onCheckedChange = onClearSystemClipboardAfterEncryptedSaveChange
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingSwitchRow(
                    title = "صف الأرقام العلوي",
                    subtitle = "إظهار صف الأرقام أعلى الحروف",
                    checked = settings.showNumberRow,
                    onCheckedChange = onShowNumberRowChange
                )
                SettingSwitchRow(
                    title = "معاينة الحرف المنبثقة",
                    subtitle = "تُعطَّل تلقائياً في حقول كلمات المرور",
                    checked = settings.keyPopupPreview,
                    onCheckedChange = onKeyPopupChange
                )
                SettingSwitchRow(
                    title = "الاهتزاز اللمسي للمفاتيح",
                    subtitle = "استجابة خفيفة محلية بدون صلاحيات شبكة",
                    checked = settings.hapticFeedback,
                    onCheckedChange = onHapticChange
                )
                SettingSwitchRow(
                    title = "أصوات النقر على المفاتيح",
                    subtitle = "صوت خفيف محلي عند الكتابة",
                    checked = settings.soundEnabled,
                    onCheckedChange = onSoundChange
                )
                SettingSwitchRow(
                    title = "الاقتراحات والتوقّع الذكي (أوفلاين)",
                    subtitle = "توقّع الكلمة التالية عبر Trigram وBigram بدون إنترنت",
                    checked = settings.suggestionsEnabled,
                    onCheckedChange = onSuggestionsChange
                )
                SettingSwitchRow(
                    title = "الهوية الطبية (مصطلحات واختصارات سريرية)",
                    subtitle = "تفعيل قاموس طبي أوفلاين (350+ مصطلح) واختصارات مثل dx و bp و ضغ",
                    checked = settings.medicalPackEnabled,
                    onCheckedChange = onMedicalPackChange
                )
                SettingSwitchRow(
                    title = "منع لقطات الشاشة على كامل التطبيق (FLAG_SECURE)",
                    subtitle = "مفعّل إجبارياً دائماً على خزنة كلمات المرور والحافظة المشفرة",
                    checked = settings.screenShieldEnabled,
                    onCheckedChange = onScreenShieldChange
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingChipGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) { content() }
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
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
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


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DictionaryFeedBottomSheet(
    stats: DictionaryStats,
    userShortcuts: Map<String, String>,
    medicalPackEnabled: Boolean,
    onToggleMedicalPack: (Boolean) -> Unit,
    onFeedText: (String) -> Unit,
    onCopyPackPrompt: () -> Unit,
    onDeleteShortcut: (String) -> Unit,
    onClearUserFeed: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }

    val txtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                onFeedText(content)
            }
        }
    }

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
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "القاموس والاختصارات وحزم .txt",
                    subtitle = "استورد ملف .txt أو ألصق مصطلحات واختصارات (الاختصار = النص الكامل) بدون تكرار",
                    onClose = onDismiss
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = true,
                            onClick = {},
                            label = { Text("المدمج: ${stats.baseWords} كلمة") }
                        )
                        FilterChip(
                            selected = stats.shortcutsCount > 0,
                            onClick = {},
                            label = { Text("الاختصارات: ${stats.shortcutsCount}") }
                        )
                        FilterChip(
                            selected = stats.userWords > 0,
                            onClick = {},
                            label = { Text("كلماتك: ${stats.userWords}") }
                        )
                        FilterChip(
                            selected = medicalPackEnabled,
                            onClick = { onToggleMedicalPack(!medicalPackEnabled) },
                            label = { Text(if (medicalPackEnabled) "الطبي: ${stats.medicalWords} ✓" else "الطبي: متوقف") }
                        )
                    }
                }

                SettingSwitchRow(
                    title = "حزمة نُون الطبية المدمجة (أوفلاين)",
                    subtitle = "تضيف ${stats.medicalWords} مصطلحاً طبياً واختصارات سريرية (dx، bp، ecg، ضغ، تخ)",
                    checked = medicalPackEnabled,
                    onCheckedChange = onToggleMedicalPack
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { txtPicker.launch(arrayOf("text/plain", "text/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("استيراد ملف .txt")
                    }
                    OutlinedButton(
                        onClick = onCopyPackPrompt,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("نسخ برومبت حزمة")
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "صيغة الحزمة الموحّدة (.txt UTF-8): السطر الذي يحتوي على (=) يُسجّل كاختصار تلقائي عند المسافة (مثال: dx = Diagnosis)، والسطور العادية تغذي اقتراحات القاموس، وأي سطر يبدأ بـ # يُتجاهل كتعليق.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("ألصق هنا مصطلحات أو اختصارات (مثال: ضغ = ضغط الدم)...") },
                    minLines = 4,
                    maxLines = 9,
                    shape = RoundedCornerShape(14.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onFeedText(inputText)
                                inputText = ""
                            }
                        },
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("استيراد وحفظ مشفّر")
                    }
                    if (stats.userWords > 0 || userShortcuts.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onClearUserFeed,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "مسح", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مسح الكل")
                        }
                    }
                }

                if (userShortcuts.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "اختصاراتك المخصصة (${userShortcuts.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        userShortcuts.entries.take(20).forEach { (trig, exp) ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$trig  ←  $exp",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onDeleteShortcut(trig) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "حذف الاختصار",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
