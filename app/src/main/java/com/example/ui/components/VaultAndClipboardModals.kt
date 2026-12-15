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
    lockedClips: List<ClipboardClip>,
    onSetupPin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit,
    onLockNow: () -> Unit,
    onSaveEntry: (title: String, username: String, password: String, existingId: String?) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onSaveLockedClip: (String) -> Unit,
    onEditLockedClip: (clipId: String, newContent: String) -> Unit,
    onUnlockClipToClipboard: (clipId: String) -> Unit,
    onDeleteLockedClip: (clipId: String) -> Unit,
    onDirectInsert: (value: String, isHiddenPassword: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeVaultTab by remember { mutableStateOf(0) } // 0 = كلمات المرور, 1 = النصوص المقفلة
    var searchQuery by remember { mutableStateOf("") }
    var showAddForm by remember { mutableStateOf(false) }
    var editingEntryId by remember { mutableStateOf<String?>(null) }
    var newLockedText by remember { mutableStateOf("") }
    var editingLockedClipId by remember { mutableStateOf<String?>(null) }
    var editingLockedClipText by remember { mutableStateOf("") }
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

    val filteredPasswords = remember(entries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) entries
        else entries.filter {
            it.title.contains(q, ignoreCase = true) || it.username.contains(q, ignoreCase = true)
        }
    }

    val filteredLockedClips = remember(lockedClips, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) lockedClips
        else lockedClips.filter { it.content.contains(q, ignoreCase = true) }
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
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.VpnKey,
                    title = "الخزنة المشفرة",
                    subtitle = "كلمات المرور والنصوص المقفلة • AES-256-GCM • FLAG_SECURE",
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
                            placeholder = { Text("بحث في الخزنة...") },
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

                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_tabs_segmented")
                    ) {
                        SegmentedButton(
                            selected = activeVaultTab == 0,
                            onClick = { activeVaultTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) {
                            Text("كلمات المرور (${entries.size})")
                        }
                        SegmentedButton(
                            selected = activeVaultTab == 1,
                            onClick = { activeVaultTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) {
                            Text("نصوص مقفلة (${lockedClips.size})")
                        }
                    }

                    OutlinedButton(
                        onClick = { showBackupPanel = !showBackupPanel },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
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
                                    text = "تصدير أو استيراد كلمات المرور والنصوص المقفلة كملف مشفر بـ AES-256-GCM",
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

                    if (activeVaultTab == 0) {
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

                        if (filteredPasswords.isEmpty()) {
                            Text(
                                text = if (entries.isEmpty()) "لا توجد كلمات مرور محفوظة بعد."
                                else "لا توجد نتائج مطابقة للبحث.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            filteredPasswords.forEach { entry ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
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
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Edit,
                                                    contentDescription = "تعديل",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteEntry(entry.id) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "حذف",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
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
                                                    Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("إدراج المستخدم", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                            Button(
                                                onClick = { onDirectInsert(entry.password, true) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Rounded.VpnKey, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("•••• إدراج مباشر", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // تبويب النصوص المقفلة داخل الخزنة
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newLockedText,
                                onValueChange = { newLockedText = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("أضف نصاً مقفلاً جديداً...") },
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp)
                            )
                            Button(
                                onClick = {
                                    if (newLockedText.isNotBlank()) {
                                        onSaveLockedClip(newLockedText)
                                        newLockedText = ""
                                    }
                                },
                                enabled = newLockedText.isNotBlank(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("حفظ")
                            }
                        }

                        if (editingLockedClipId != null) {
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
                                        value = editingLockedClipText,
                                        onValueChange = { editingLockedClipText = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("تعديل النص المقفل") },
                                        minLines = 3,
                                        maxLines = 8,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val id = editingLockedClipId
                                                if (id != null && editingLockedClipText.isNotBlank()) {
                                                    onEditLockedClip(id, editingLockedClipText.trim())
                                                }
                                                editingLockedClipId = null
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp)
                                        ) { Text("حفظ التعديل") }
                                        OutlinedButton(
                                            onClick = { editingLockedClipId = null },
                                            shape = RoundedCornerShape(10.dp)
                                        ) { Text("إلغاء") }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        if (filteredLockedClips.isEmpty()) {
                            Text(
                                text = if (lockedClips.isEmpty()) "لا توجد نصوص مقفلة بعد — أي نص تقفله من الحافظة سينتقل إلى هنا."
                                else "لا توجد نتائج مطابقة للبحث.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            filteredLockedClips.forEach { clip ->
                                Surface(
                                    onClick = { onDirectInsert(clip.content, false) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = clip.content,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                editingLockedClipId = clip.id
                                                editingLockedClipText = clip.content
                                            },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "تعديل",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onUnlockClipToClipboard(clip.id) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.LockOpen,
                                                contentDescription = "فك القفل ونقل للحافظة",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteLockedClip(clip.id) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "حذف",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(15.dp)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateClipboardBottomSheet(
    plainClips: List<ClipboardClip>,
    systemClipboardPreview: String?,
    onSavePlain: (String) -> Unit,
    onTogglePin: (clipId: String) -> Unit,
    onEditClip: (clipId: String, newContent: String) -> Unit,
    onLockClipToVault: (clipId: String) -> Unit,
    onDeleteClip: (clipId: String) -> Unit,
    onInsertClip: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.ContentPaste,
                    title = "الحافظة",
                    subtitle = "النصوص المنسوخة • تثبيت • تعديل • قفل ونقل مباشر إلى الخزنة",
                    onClose = onDismiss
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draftClip,
                        onValueChange = { draftClip = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clipboard_draft_input"),
                        label = { Text("نص جديد أو منسوخ من النظام") },
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = {
                            if (draftClip.isNotBlank()) {
                                onSavePlain(draftClip)
                                draftClip = ""
                            }
                        },
                        enabled = draftClip.isNotBlank(),
                        modifier = Modifier.testTag("clipboard_save_plain_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("حفظ")
                    }
                }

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
                                            onEditClip(id, editingClipText.trim())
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

                if (plainClips.isEmpty()) {
                    Text(
                        text = "الحافظة فارغة — أي نص تنسخه سيظهر هنا تلقائياً.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    plainClips.forEach { clip ->
                        Surface(
                            onClick = { onInsertClip(clip.content) },
                            shape = RoundedCornerShape(12.dp),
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
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = clip.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        editingClipId = clip.id
                                        editingClipText = clip.content
                                    },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "تعديل",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onTogglePin(clip.id) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "تثبيت",
                                        tint = if (clip.isPinned) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onLockClipToVault(clip.id) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "قفل ونقل إلى الخزنة",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteClip(clip.id) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "حذف",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(14.dp)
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


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutsManagerBottomSheet(
    userShortcuts: Map<String, String>,
    defaultShortcuts: Map<String, String>,
    medicalShortcuts: Map<String, String>,
    disabledShortcuts: Set<String>,
    onSaveShortcut: (trigger: String, expansion: String, previousTrigger: String?) -> Unit,
    onDeleteShortcut: (trigger: String) -> Unit,
    onToggleBuiltInDisabled: (trigger: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var triggerInput by remember { mutableStateOf("") }
    var expansionInput by remember { mutableStateOf("") }
    var editingOriginalTrigger by remember { mutableStateOf<String?>(null) }
    var filterTab by remember { mutableStateOf(0) } // 0 = الكل, 1 = عربي, 2 = English
    var searchQuery by remember { mutableStateOf("") }
    var showDefaults by remember { mutableStateOf(true) }
    var showMedical by remember { mutableStateOf(false) }
    var medicalLimit by remember { mutableStateOf(40) }

    fun isArabicText(t: String): Boolean = t.any { it in '\u0600'..'\u06FF' }

    val allList = remember(userShortcuts) { userShortcuts.entries.toList() }
    val arCount = remember(allList) { allList.count { isArabicText(it.key) || isArabicText(it.value) } }
    val enCount = remember(allList) { allList.count { !isArabicText(it.key) && !isArabicText(it.value) } }

    val filteredList = remember(allList, filterTab, searchQuery) {
        val q = searchQuery.trim()
        allList.filter { (k, v) ->
            val langOk = when (filterTab) {
                1 -> isArabicText(k) || isArabicText(v)
                2 -> !isArabicText(k) && !isArabicText(v)
                else -> true
            }
            val qOk = q.isEmpty() || k.contains(q, ignoreCase = true) || v.contains(q, ignoreCase = true)
            langOk && qOk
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
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "الاختصارات النصية (عربي / إنجليزي)",
                    subtitle = "اكتب الاختصار ليظهر في الاقتراحات أو يتوسّع تلقائياً عند المسافة",
                    onClose = onDismiss
                )

                // نموذج إضافة أو تعديل اختصار
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(
                        1.dp,
                        if (editingOriginalTrigger != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = triggerInput,
                            onValueChange = { triggerInput = it.replace(" ", "") },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("الاختصار (مثال: سس أو addr)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = expansionInput,
                            onValueChange = { expansionInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("الجملة أو النص الكامل (عربي أو إنجليزي)") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val t = triggerInput.trim()
                                    val e = expansionInput.trim()
                                    if (t.isNotEmpty() && e.isNotEmpty()) {
                                        onSaveShortcut(t, e, editingOriginalTrigger)
                                        triggerInput = ""
                                        expansionInput = ""
                                        editingOriginalTrigger = null
                                    }
                                },
                                enabled = triggerInput.isNotBlank() && expansionInput.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (editingOriginalTrigger != null) "حفظ التعديل" else "إضافة اختصار")
                            }
                            if (editingOriginalTrigger != null) {
                                OutlinedButton(
                                    onClick = {
                                        editingOriginalTrigger = null
                                        triggerInput = ""
                                        expansionInput = ""
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("إلغاء")
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("بحث في جميع الاختصارات (المخصصة والمدمجة والطبية)...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                if (allList.isNotEmpty()) {

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = filterTab == 0,
                            onClick = { filterTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 3)
                        ) { Text("الكل (${allList.size})") }
                        SegmentedButton(
                            selected = filterTab == 1,
                            onClick = { filterTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 3)
                        ) { Text("عربي ($arCount)") }
                        SegmentedButton(
                            selected = filterTab == 2,
                            onClick = { filterTab = 2 },
                            shape = SegmentedButtonDefaults.itemShape(2, 3)
                        ) { Text("EN ($enCount)") }
                    }
                }

                if (filteredList.isEmpty()) {
                    Text(
                        text = if (allList.isEmpty()) "لم تضف اختصارات مخصصة بعد — أضف اختصاراً عربياً أو إنجليزياً من الأعلى."
                        else "لا توجد اختصارات مطابقة للبحث.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    filteredList.forEach { (trig, exp) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = trig,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = exp,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        editingOriginalTrigger = trig
                                        triggerInput = trig
                                        expansionInput = exp
                                    },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "تعديل",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteShortcut(trig) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "حذف",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val filteredDefaults = remember(defaultShortcuts, searchQuery) {
                    val q = searchQuery.trim()
                    defaultShortcuts.entries.filter { (k, v) ->
                        q.isEmpty() || k.contains(q, ignoreCase = true) || v.contains(q, ignoreCase = true)
                    }
                }

                OutlinedButton(
                    onClick = { showDefaults = !showDefaults },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (showDefaults) "إخفاء الاختصارات المدمجة اليومية (${filteredDefaults.size})"
                        else "عرض الاختصارات المدمجة اليومية (${filteredDefaults.size})"
                    )
                }

                AnimatedVisibility(visible = showDefaults) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        filteredDefaults.forEach { (trig, exp) ->
                            val isDisabled = trig in disabledShortcuts || trig.lowercase() in disabledShortcuts
                            val isOverridden = userShortcuts.containsKey(trig) || userShortcuts.containsKey(trig.lowercase())
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDisabled) 0.25f else 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = trig,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isDisabled) MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = exp,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isDisabled || isOverridden) {
                                            Text(
                                                text = if (isOverridden) "معدّل في اختصاراتك" else "معطّل",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isOverridden) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            editingOriginalTrigger = null
                                            triggerInput = trig
                                            expansionInput = userShortcuts[trig] ?: exp
                                        },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "تعديل الاختصار المدمج",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onToggleBuiltInDisabled(trig) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isDisabled) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (isDisabled) "تفعيل" else "تعطيل",
                                            tint = if (isDisabled) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val filteredMedical = remember(medicalShortcuts, searchQuery) {
                    val q = searchQuery.trim()
                    medicalShortcuts.entries.filter { (k, v) ->
                        q.isEmpty() || k.contains(q, ignoreCase = true) || v.contains(q, ignoreCase = true)
                    }
                }

                if (medicalShortcuts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showMedical = !showMedical },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (showMedical) "إخفاء الاختصارات الطبية المدمجة (${filteredMedical.size})"
                            else "عرض الاختصارات الطبية المدمجة (${filteredMedical.size})"
                        )
                    }

                    AnimatedVisibility(visible = showMedical) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val visibleMedical = filteredMedical.take(medicalLimit)
                            visibleMedical.forEach { (trig, exp) ->
                                val isDisabled = trig in disabledShortcuts || trig.lowercase() in disabledShortcuts
                                val isOverridden = userShortcuts.containsKey(trig) || userShortcuts.containsKey(trig.lowercase())
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDisabled) 0.25f else 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = trig,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isDisabled) MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = exp,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isDisabled || isOverridden) {
                                                Text(
                                                    text = if (isOverridden) "معدّل في اختصاراتك" else "معطّل",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isOverridden) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                editingOriginalTrigger = null
                                                triggerInput = trig
                                                expansionInput = userShortcuts[trig] ?: exp
                                            },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "تعديل الاختصار الطبي",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onToggleBuiltInDisabled(trig) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isDisabled) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (isDisabled) "تفعيل" else "تعطيل",
                                                tint = if (isDisabled) MaterialTheme.colorScheme.error
                                                else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (filteredMedical.size > medicalLimit) {
                                OutlinedButton(
                                    onClick = { medicalLimit += 60 },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("عرض المزيد (${filteredMedical.size - medicalLimit} متبقي)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
