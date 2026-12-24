@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.crypto.CipherArmorMode
import com.example.data.KeyboardSettings
import com.example.security.NoonUninstallGuardReceiver
import com.example.security.VaultLockState

/**
 * بوابة الأمان والخصوصية الموحّدة:
 * تجمع إخفاء التطبيق، منع إلغاء التثبيت، الخزنة، التشفير، حماية الشاشة، والنسخة الاحتياطية المشفّرة
 * خلف كلمة مرور التطبيق فقط — بدون بصمة نهائياً.
 */
@Composable
fun SecurityGateBottomSheet(
    lockState: VaultLockState,
    settings: KeyboardSettings,
    backupStatusMessage: String?,
    isBackupBusy: Boolean,
    onSetupPin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onLockNow: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenCryptoWorkbench: () -> Unit,
    onDefaultArmorChange: (CipherArmorMode) -> Unit,
    onClearSystemClipboardAfterEncryptedSaveChange: (Boolean) -> Unit,
    onScreenShieldChange: (Boolean) -> Unit,
    onExportFullBackup: (passphrase: String) -> Unit,
    onImportFullBackup: (passphrase: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // تقفل البوابة دائماً عند كل فتح جديد ولا تفتح إلا بإدخال كلمة المرور يدوياً (بدون بصمة)
    var gateUnlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirmInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }

    var showChangePassword by remember { mutableStateOf(false) }
    var newPassInput by remember { mutableStateOf("") }
    var newPassConfirm by remember { mutableStateOf("") }
    var changePassMsg by remember { mutableStateOf<String?>(null) }

    var backupPassInput by remember { mutableStateOf("") }
    var showBackupPass by remember { mutableStateOf(false) }

    var uninstallGuardEnabled by remember {
        mutableStateOf(NoonUninstallGuardReceiver.isUninstallProtectionEnabled(context))
    }
    var appIconHidden by remember {
        mutableStateOf(NoonUninstallGuardReceiver.isAppIconHidden(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                uninstallGuardEnabled = NoonUninstallGuardReceiver.isUninstallProtectionEnabled(context)
                appIconHidden = NoonUninstallGuardReceiver.isAppIconHidden(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var guardFeedbackMsg by remember { mutableStateOf<String?>(null) }

    val adminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val active = NoonUninstallGuardReceiver.isUninstallProtectionEnabled(context)
        uninstallGuardEnabled = active
        guardFeedbackMsg = if (active) {
            "تم تفعيل الحماية من إلغاء التثبيت بنجاح."
        } else {
            "لم يتم تفعيل الحماية من إلغاء التثبيت."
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.Security,
                    title = "بوابة الأمان والخصوصية",
                    subtitle = if (gateUnlocked) {
                        "تحكم كامل بالإخفاء، منع الحذف، الخزنة، التشفير والنسخ المشفّر"
                    } else {
                        "محمية بكلمة مرور التطبيق فقط (بدون بصمة)"
                    },
                    onClose = onDismiss
                )

                if (!gateUnlocked) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (lockState.hasPinConfigured) {
                                        "أدخل كلمة مرور التطبيق للدخول"
                                    } else {
                                        "عيّن كلمة مرور التطبيق أولاً"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = if (lockState.hasPinConfigured) {
                                    "تُفتح هذه البوابة بكلمة المرور المعيّنة للتطبيق فقط (لا تعمل بالبصمة) لضمان أعلى حماية لخيارات الإخفاء ومنع إلغاء التثبيت والخزنة والتشفير."
                                } else {
                                    "قم بتعيين كلمة مرور خاصة بالتطبيق (4 أحرف أو أرقام على الأقل) لحماية بوابة الأمان والخزنة والتشفير وإخفاء التطبيق."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = {
                                    pinInput = it
                                    pinError = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("كلمة مرور التطبيق") },
                                singleLine = true,
                                visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPin = !showPin }) {
                                        Icon(
                                            imageVector = if (showPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showPin) "إخفاء" else "إظهار"
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp)
                            )

                            if (!lockState.hasPinConfigured) {
                                OutlinedTextField(
                                    value = pinConfirmInput,
                                    onValueChange = {
                                        pinConfirmInput = it
                                        pinError = null
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("تأكيد كلمة المرور") },
                                    singleLine = true,
                                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }

                            pinError?.takeIf { it.isNotBlank() }?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Button(
                                onClick = {
                                    val entered = pinInput.trim()
                                    if (!lockState.hasPinConfigured) {
                                        if (entered.length < 4) {
                                            pinError = "يجب أن تتكون كلمة المرور من 4 أحرف أو أرقام على الأقل."
                                        } else if (entered != pinConfirmInput.trim()) {
                                            pinError = "كلمتا المرور غير متطابقتين."
                                        } else {
                                            onSetupPin(entered)
                                            pinInput = ""
                                            pinConfirmInput = ""
                                            pinError = null
                                            gateUnlocked = true
                                        }
                                    } else {
                                        if (entered.isEmpty()) {
                                            pinError = "أدخل كلمة مرور التطبيق أولاً."
                                        } else if (onVerifyPin(entered)) {
                                            pinInput = ""
                                            pinError = null
                                            gateUnlocked = true
                                        } else {
                                            pinError = "كلمة المرور غير صحيحة."
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(if (lockState.hasPinConfigured) "فتح بوابة الأمان" else "حفظ كلمة المرور والدخول")
                            }
                        }
                    }
                } else {
                    // 1. حماية التطبيق وإخفاء الأيقونة
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "حماية التطبيق وإخفاء الأيقونة",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            GateSwitchRow(
                                title = "الحماية من إلغاء التثبيت",
                                subtitle = "يمنع حذف كيبورد نُون بالخطأ عبر صلاحية مسؤول الجهاز، ويمكنك إيقافه من هنا في أي وقت.",
                                checked = uninstallGuardEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        runCatching {
                                            adminLauncher.launch(NoonUninstallGuardReceiver.buildEnableAdminIntent(context))
                                        }.onFailure {
                                            guardFeedbackMsg = "تعذّر فتح شاشة تفعيل مسؤول الجهاز على هذا الهاتف."
                                        }
                                    } else {
                                        NoonUninstallGuardReceiver.disableUninstallProtection(context)
                                        uninstallGuardEnabled = NoonUninstallGuardReceiver.isUninstallProtectionEnabled(context)
                                        guardFeedbackMsg = "تم إيقاف الحماية من إلغاء التثبيت — يمكنك الآن حذف التطبيق بحرية."
                                    }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            GateSwitchRow(
                                title = "إخفاء أيقونة التطبيق من واجهة الهاتف",
                                subtitle = "يُخفي أيقونة نُون من الشاشة الرئيسية وقائمة التطبيقات مع بقاء الكيبورد يعمل طبيعياً. لفتح الإعدادات لاحقاً: افتح أيقونة المظهر داخل الكيبورد ← الإعدادات الكاملة، أو من إعدادات الهاتف ← اللغات والإدخال ← نُون.",
                                checked = appIconHidden,
                                onCheckedChange = { hide ->
                                    val ok = NoonUninstallGuardReceiver.setAppIconHidden(context, hide)
                                    appIconHidden = NoonUninstallGuardReceiver.isAppIconHidden(context)
                                    guardFeedbackMsg = when {
                                        !ok -> "لم يسمح نظام الهاتف بتغيير حالة الأيقونة."
                                        appIconHidden -> "تم إخفاء أيقونة نُون من واجهة الهاتف (قد يستغرق اختفاؤها بضع ثوانٍ)."
                                        else -> "تمت إعادة إظهار أيقونة نُون في واجهة الهاتف."
                                    }
                                }
                            )
                            guardFeedbackMsg?.takeIf { it.isNotBlank() }?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // 2. الخزنة والتشفير وإدارة كلمة المرور
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "الخزنة والتشفير السريع",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onOpenVault,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.VpnKey, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("فتح الخزنة", maxLines = 1)
                                }
                                Button(
                                    onClick = onOpenCryptoWorkbench,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary
                                    )
                                ) {
                                    Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("التشفير والمفاتيح", maxLines = 1)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showChangePassword = !showChangePassword
                                        changePassMsg = null
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تغيير كلمة المرور", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onLockNow()
                                        gateUnlocked = false
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("قفل فوري", maxLines = 1)
                                }
                            }

                            if (showChangePassword) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = newPassInput,
                                        onValueChange = { newPassInput = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("كلمة المرور الجديدة (4 أحرف+)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    OutlinedTextField(
                                        value = newPassConfirm,
                                        onValueChange = { newPassConfirm = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("تأكيد كلمة المرور الجديدة") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    Button(
                                        onClick = {
                                            val np = newPassInput.trim()
                                            if (np.length < 4) {
                                                changePassMsg = "يجب أن تكون كلمة المرور 4 أحرف أو أرقام على الأقل."
                                            } else if (np != newPassConfirm.trim()) {
                                                changePassMsg = "كلمتا المرور غير متطابقتين."
                                            } else {
                                                onSetupPin(np)
                                                newPassInput = ""
                                                newPassConfirm = ""
                                                showChangePassword = false
                                                changePassMsg = "تم تحديث كلمة مرور التطبيق بنجاح."
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("حفظ كلمة المرور الجديدة")
                                    }
                                }
                            }
                            changePassMsg?.takeIf { it.isNotBlank() }?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // 3. إعدادات التشفير والخصوصية المتقدمة
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "إعدادات التشفير والخصوصية المتقدمة",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "تنسيق التشفير السريع",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CipherArmorMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = settings.defaultArmorMode == mode,
                                            onClick = { onDefaultArmorChange(mode) },
                                            label = { Text(mode.labelAr) }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            GateSwitchRow(
                                title = "منع لقطات الشاشة على كامل التطبيق",
                                subtitle = "مفعّل إجبارياً دائماً على الخزنة والحافظة المشفّرة",
                                checked = settings.screenShieldEnabled,
                                onCheckedChange = onScreenShieldChange
                            )
                            GateSwitchRow(
                                title = "تفريغ حافظة النظام بعد الحفظ المشفّر",
                                subtitle = "يمسح حافظة أندرويد العامة تلقائياً فور نقل النص للخزنة",
                                checked = settings.clearSystemClipboardAfterEncryptedSave,
                                onCheckedChange = onClearSystemClipboardAfterEncryptedSaveChange
                            )
                        }
                    }

                    // 4. النسخة الاحتياطية الشاملة المشفّرة (.ukey)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "النسخة الاحتياطية الشاملة المشفّرة (.ukey)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "نسخة واحدة مشفّرة بالكامل (AES-256) تجمع كل بياناتك: كلمات المرور، النصوص المقفلة، القاموس المتعلّم، الاختصارات، الحافظة، وإعدادات التصميم لنقلها لأي هاتف أو بعد إعادة التثبيت.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = backupPassInput,
                                onValueChange = { backupPassInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("كلمة مرور تشفير/فك تشفير النسخة (8 أحرف+)") },
                                singleLine = true,
                                visualTransformation = if (showBackupPass) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showBackupPass = !showBackupPass }) {
                                        Icon(
                                            imageVector = if (showBackupPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showBackupPass) "إخفاء" else "إظهار"
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val pass = backupPassInput
                                        onExportFullBackup(pass)
                                        if (pass.length >= 6) backupPassInput = ""
                                    },
                                    enabled = !isBackupBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("تصدير مشفّر", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val pass = backupPassInput
                                        onImportFullBackup(pass)
                                        if (pass.isNotEmpty()) backupPassInput = ""
                                    },
                                    enabled = !isBackupBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("استيراد نسخة", maxLines = 1)
                                }
                            }
                            if (isBackupBusy) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            if (!backupStatusMessage.isNullOrBlank()) {
                                Text(
                                    text = backupStatusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GateSwitchRow(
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
