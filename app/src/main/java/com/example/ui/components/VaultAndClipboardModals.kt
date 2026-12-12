package com.example.ui.components

import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.crypto.CryptoResult
import com.example.crypto.VaultBackupManager
import java.nio.charset.StandardCharsets
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.example.crypto.LocalCryptoEngine
import com.example.data.ClipboardClip
import com.example.data.PasswordEntry
import com.example.security.VaultLockState

@Composable
internal fun EnforceModalFlagSecure() {
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
    }
}

@Composable
internal fun ModalSheetHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onClose) {
            Icon(imageVector = Icons.Rounded.Close, contentDescription = "إغلاق")
        }
    }
}

@Composable
private fun VaultLockGateSection(
    lockState: VaultLockState,
    subtitleAr: String,
    onSetupPin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                    text = if (lockState.hasPinConfigured) "الخزنة مقفلة" else "إعداد رمز PIN للخزنة",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(
                text = subtitleAr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!lockState.hasPinConfigured) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 12) pinInput = it; localError = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_setup_pin_input"),
                    label = { Text("أدخل رمز PIN جديد (4 أرقام فأكثر)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = pinConfirm,
                    onValueChange = { if (it.length <= 12) pinConfirm = it; localError = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_setup_pin_confirm"),
                    label = { Text("تأكيد رمز PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(14.dp)
                )
                localError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        when {
                            pinInput.length < 4 -> localError = "رمز PIN يجب أن يكون 4 أرقام على الأقل"
                            pinInput != pinConfirm -> localError = "الرمزان غير متطابقين"
                            else -> {
                                onSetupPin(pinInput)
                                pinInput = ""
                                pinConfirm = ""
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("vault_setup_pin_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("حفظ الرمز وتفعيل الخزنة")
                }
            } else {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 12) pinInput = it; localError = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_unlock_pin_input"),
                    label = { Text("أدخل رمز PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(14.dp)
                )
                localError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val ok = onVerifyPin(pinInput)
                            if (!ok) localError = "رمز PIN غير صحيح"
                            pinInput = ""
                        },
                        enabled = pinInput.length >= 4,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vault_unlock_pin_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("فتح بـ PIN")
                    }
                    if (lockState.isBiometricAvailable) {
                        OutlinedButton(
                            onClick = onRequestBiometric,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("vault_unlock_bio_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("البصمة")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordVaultBottomSheet(
    lockState: VaultLockState,
    entries: List<PasswordEntry>,
    onSetupPin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit,
    onLockNow: () -> Unit,
    onSaveEntry: (title: String, username: String, password: String, existingId: String?) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onDirectInsert: (value: String, isHiddenPassword: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var showAddForm by remember { mutableStateOf(false) }
    var editingEntryId by remember { mutableStateOf<String?>(null) }
    var showBackupPanel by remember { mutableStateOf(false) }
    var backupPassInput by remember { mutableStateOf("") }
    var backupStatusMsg by remember { mutableStateOf<String?>(null) }
    val modalContext = LocalContext.current

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val res = VaultBackupManager.exportEncryptedBackup(modalContext, backupPassInput.toCharArray())
            backupStatusMsg = when (res) {
                is CryptoResult.Success -> {
                    runCatching {
                        modalContext.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(res.output.toByteArray(StandardCharsets.UTF_8))
                        }
                        backupPassInput = ""
                        "تم حفظ النسخة الاحتياطية المشفرة (.ukey) بنجاح"
                    }.getOrElse { "تعذر كتابة ملف النسخة الاحتياطية" }
                }
                is CryptoResult.Failure -> res.reasonAr
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            backupStatusMsg = runCatching {
                val payload = modalContext.contentResolver.openInputStream(uri)?.use { inp ->
                    inp.readBytes().toString(StandardCharsets.UTF_8)
                }.orEmpty()
                val res = VaultBackupManager.importEncryptedBackup(
                    modalContext,
                    payload,
                    backupPassInput.toCharArray()
                )
                backupPassInput = ""
                res.getOrElse { it.message ?: "تعذر فك تشفير النسخة الاحتياطية" }
            }.getOrElse { "تعذر قراءة الملف المحدد" }
        }
    }
    var titleInput by remember { mutableStateOf("") }
    var userInput by remember { mutableStateOf("") }
    var passInput by remember { mutableStateOf("") }
    var showPassWhileTyping by remember { mutableStateOf(false) }

    val filtered = remember(entries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) entries
        else entries.filter {
            it.title.contains(q, ignoreCase = true) || it.username.contains(q, ignoreCase = true)
        }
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
                    icon = Icons.Rounded.VpnKey,
                    title = "خزنة كلمات المرور المشفرة",
                    subtitle = "تخزين AES-256-GCM عبر Keystore • إدراج مباشر بدون حافظة • FLAG_SECURE",
                    onClose = onDismiss
                )

                if (!lockState.isVaultUnlocked) {
                    VaultLockGateSection(
                        lockState = lockState,
                        subtitleAr = "محمية بالبصمة ورمز PIN مع قفل تلقائي فوري عند إغلاق الشاشة.",
                        onSetupPin = onSetupPin,
                        onVerifyPin = onVerifyPin,
                        onRequestBiometric = onRequestBiometric
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_search_input"),
                            placeholder = { Text("بحث سريع بالاسم أو المستخدم...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedButton(
                            onClick = onLockNow,
                            modifier = Modifier.testTag("vault_lock_now_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = "قفل", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("قفل")
                        }
                    }

                    OutlinedButton(
                        onClick = { showBackupPanel = !showBackupPanel },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (showBackupPanel) "إخفاء النسخ الاحتياطي المشفر" else "نسخ احتياطي / استعادة مشفرة (.ukey)")
                    }

                    AnimatedVisibility(visible = showBackupPanel) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "تصدير أو استيراد كلمات المرور والحافظة كملف مشفر بـ AES-256-GCM",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                OutlinedTextField(
                                    value = backupPassInput,
                                    onValueChange = { backupPassInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("كلمة مرور ملف النسخة الاحتياطية (6+ أحرف)") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { exportBackupLauncher.launch("UKEY_Backup.ukey") },
                                        enabled = backupPassInput.length >= 6,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("تصدير .ukey")
                                    }
                                    OutlinedButton(
                                        onClick = { importBackupLauncher.launch(arrayOf("*/*")) },
                                        enabled = backupPassInput.isNotEmpty(),
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("استيراد .ukey")
                                    }
                                }
                                backupStatusMsg?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (showAddForm) {
                                showAddForm = false
                                editingEntryId = null
                                titleInput = ""
                                userInput = ""
                                passInput = ""
                            } else {
                                editingEntryId = null
                                showAddForm = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_toggle_add_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(if (showAddForm) Icons.Rounded.Close else Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (showAddForm) (if (editingEntryId != null) "إلغاء التعديل" else "إلغاء الإضافة") else "إضافة كلمة مرور جديدة")
                    }

                    AnimatedVisibility(visible = showAddForm) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = titleInput,
                                    onValueChange = { titleInput = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("vault_entry_title"),
                                    label = { Text("اسم الحساب أو التطبيق") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = userInput,
                                    onValueChange = { userInput = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("vault_entry_user"),
                                    label = { Text("اسم المستخدم أو البريد") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = passInput,
                                    onValueChange = { passInput = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("vault_entry_pass"),
                                    label = { Text("كلمة المرور") },
                                    singleLine = true,
                                    visualTransformation = if (showPassWhileTyping) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { passInput = LocalCryptoEngine.generateStrongPassphrase(16) }
                                            ) {
                                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = "توليد كلمة مرور قوية")
                                            }
                                            IconButton(onClick = { showPassWhileTyping = !showPassWhileTyping }) {
                                                Icon(
                                                    if (showPassWhileTyping) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = "إظهار أو إخفاء"
                                                )
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Button(
                                    onClick = {
                                        onSaveEntry(titleInput, userInput, passInput, editingEntryId)
                                        editingEntryId = null
                                        titleInput = ""
                                        userInput = ""
                                        passInput = ""
                                        showAddForm = false
                                    },
                                    enabled = titleInput.isNotBlank() && passInput.isNotEmpty(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("vault_save_entry_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (editingEntryId != null) "حفظ التعديلات مشفّرة" else "حفظ مشفّر داخل Keystore")
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (filtered.isEmpty()) {
                        Text(
                            text = if (entries.isEmpty()) "لا توجد كلمات مرور محفوظة بعد."
                            else "لا توجد نتائج مطابقة للبحث.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        filtered.forEach { entry ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.title, style = MaterialTheme.typography.titleSmall)
                                            if (entry.username.isNotEmpty()) {
                                                Text(
                                                    entry.username,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(
                                                onClick = {
                                                    editingEntryId = entry.id
                                                    titleInput = entry.title
                                                    userInput = entry.username
                                                    passInput = entry.password
                                                    showAddForm = true
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Edit,
                                                    contentDescription = "تعديل",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(
                                            onClick = { onDeleteEntry(entry.id) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "حذف",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (entry.username.isNotEmpty()) {
                                            OutlinedButton(
                                                onClick = { onDirectInsert(entry.username, false) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("إدراج المستخدم", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Button(
                                            onClick = { onDirectInsert(entry.password, true) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.VpnKey, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("•••• إدراج مباشر", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateClipboardBottomSheet(
    lockState: VaultLockState,
    plainClips: List<ClipboardClip>,
    encryptedClips: List<ClipboardClip>,
    systemClipboardPreview: String?,
    onSetupPin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit,
    onSavePlain: (String) -> Unit,
    onSaveEncrypted: (String) -> Unit,
    onTogglePin: (clipId: String, encryptedTab: Boolean) -> Unit,
    onEditClip: (clipId: String, newContent: String, encryptedTab: Boolean) -> Unit,
    onMoveClip: (clipId: String, fromEncrypted: Boolean) -> Unit,
    onDeleteClip: (clipId: String, encryptedTab: Boolean) -> Unit,
    onInsertClip: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isEncryptedTab by remember { mutableStateOf(false) }
    var draftClip by remember { mutableStateOf(systemClipboardPreview.orEmpty()) }
    var editingClipId by remember { mutableStateOf<String?>(null) }
    var editingClipText by remember { mutableStateOf("") }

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
                    icon = Icons.Rounded.ContentPaste,
                    title = "حافظة الكيبورد الخاصة",
                    subtitle = "تحكم كامل بدون حذف إجباري • تثبيت دائم • نصوص عادية ومشفرة",
                    onClose = onDismiss
                )

                // حفظ أي نص (أو النص المنسوخ حالياً) كـ «عادي» أو «مشفر»
                OutlinedTextField(
                    value = draftClip,
                    onValueChange = { draftClip = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clipboard_draft_input"),
                    label = { Text("نص جديد أو منسوخ من النظام") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (draftClip.isNotBlank()) {
                                onSavePlain(draftClip)
                                draftClip = ""
                            }
                        },
                        enabled = draftClip.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clipboard_save_plain_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("حفظ كعادي")
                    }
                    Button(
                        onClick = {
                            if (draftClip.isNotBlank()) {
                                onSaveEncrypted(draftClip)
                                draftClip = ""
                            }
                        },
                        enabled = draftClip.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clipboard_save_enc_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("حفظ كمشفر")
                    }
                }

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clipboard_tabs_segmented")
                ) {
                    SegmentedButton(
                        selected = !isEncryptedTab,
                        onClick = { isEncryptedTab = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) {
                        Text("نصوص عادية (${plainClips.size})")
                    }
                    SegmentedButton(
                        selected = isEncryptedTab,
                        onClick = { isEncryptedTab = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    ) {
                        Text("نصوص مشفرة")
                    }
                }

                if (isEncryptedTab && !lockState.isVaultUnlocked) {
                    VaultLockGateSection(
                        lockState = lockState,
                        subtitleAr = "الحافظة المشفرة محمية بالبصمة ورمز PIN وبـ AES-256-GCM داخل Android Keystore.",
                        onSetupPin = onSetupPin,
                        onVerifyPin = onVerifyPin,
                        onRequestBiometric = onRequestBiometric
                    )
                } else {
                    if (editingClipId != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = editingClipText,
                                    onValueChange = { editingClipText = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("تعديل النص المحفوظ") },
                                    minLines = 3,
                                    maxLines = 8,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val id = editingClipId
                                            if (id != null && editingClipText.isNotBlank()) {
                                                onEditClip(id, editingClipText.trim(), isEncryptedTab)
                                            }
                                            editingClipId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text("حفظ التعديل") }
                                    OutlinedButton(
                                        onClick = { editingClipId = null },
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text("إلغاء") }
                                }
                            }
                        }
                    }
                    val items = if (isEncryptedTab) encryptedClips else plainClips
                    if (items.isEmpty()) {
                        Text(
                            text = if (isEncryptedTab) "لا توجد نصوص مشفرة محفوظة بعد."
                            else "لا توجد نصوص عادية محفوظة بعد.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        items.forEach { clip ->
                            Surface(
                                onClick = { onInsertClip(clip.content) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    width = if (clip.isPinned) 1.3.dp else 1.dp,
                                    color = if (clip.isPinned) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = clip.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            editingClipId = clip.id
                                            editingClipText = clip.content
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "تعديل",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onTogglePin(clip.id, isEncryptedTab) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PushPin,
                                            contentDescription = "تثبيت",
                                            tint = if (clip.isPinned) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveClip(clip.id, isEncryptedTab) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isEncryptedTab) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                            contentDescription = if (isEncryptedTab) "نقل للعامة" else "نقل للمقفلة",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteClip(clip.id, isEncryptedTab) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "حذف",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(17.dp)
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
