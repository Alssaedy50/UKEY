package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.ui.components.OfflineGalleryPickerDialog
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.example.data.KeyboardPreferencesRepository
import com.example.data.PerKeyStyleRepository
import com.example.keyboard.KeySoundStyle
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.crypto.LocalCryptoEngine
import com.example.keyboard.ImeActionType
import com.example.keyboard.InputFieldMode
import com.example.ui.components.CryptoWorkbenchBottomSheet
import com.example.ui.components.OfflineAuditPopupCard
import com.example.ui.components.PasswordVaultBottomSheet
import com.example.ui.components.PrivateClipboardBottomSheet
import com.example.data.OfflineSuggestionEngine
import com.example.data.SavedThemesRepository
import com.example.ui.components.GitHubUpdateBottomSheet
import com.example.ui.components.SecurityGateBottomSheet
import com.example.ui.components.SettingsPopupSheet
import com.example.ui.components.ShortcutsManagerBottomSheet
import com.example.ui.components.StickerStudioBottomSheet
import com.example.ui.components.MyThemesLibraryDialog
import com.example.ui.components.ThemesPopupSheet

@Composable
fun ShieldKeyboardMainScreen(
    viewModel: ShieldKeyboardViewModel,
    onOpenImeSettings: () -> Unit,
    onOpenImePicker: () -> Unit,
    onRequestBiometric: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeTheme by viewModel.activeTheme.collectAsStateWithLifecycle()
    val auditReport by viewModel.auditReport.collectAsStateWithLifecycle()
    val vaultLock by viewModel.vaultLockState.collectAsStateWithLifecycle()
    val passwordEntries by viewModel.passwordEntries.collectAsStateWithLifecycle()
    val plainClips by viewModel.plainClips.collectAsStateWithLifecycle()
    val encryptedClips by viewModel.encryptedClips.collectAsStateWithLifecycle()
    val userShortcuts by viewModel.userShortcuts.collectAsStateWithLifecycle()
    val stickers by viewModel.stickers.collectAsStateWithLifecycle()
    val disabledShortcuts by viewModel.disabledShortcuts.collectAsStateWithLifecycle()
    val medicalShortcuts by viewModel.medicalShortcuts.collectAsStateWithLifecycle()
    val keyVault by viewModel.keyVaultSnapshot.collectAsStateWithLifecycle()
    val activePopup by viewModel.activePopup.collectAsStateWithLifecycle()
    val playgroundLang by viewModel.playgroundLanguage.collectAsStateWithLifecycle()
    val playgroundFieldMode by viewModel.playgroundFieldMode.collectAsStateWithLifecycle()
    val playgroundText by viewModel.playgroundText.collectAsStateWithLifecycle()
    val inlineDecryptPreview by viewModel.inlineDecryptPreview.collectAsStateWithLifecycle()
    val inlineDecryptSeconds by viewModel.inlineDecryptSecondsLeft.collectAsStateWithLifecycle()
    val cryptoState by viewModel.cryptoState.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val backupStatusMsg by viewModel.backupStatusMessage.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        viewModel.writePendingBackupToUri(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.importBackupFromUri(uri)
    }

    val rootCtx = LocalContext.current
    val rootScope = rememberCoroutineScope()
    val testFieldFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val openRealKeyboardTester: () -> Unit = {
        viewModel.dismissPopup()
        rootScope.launch {
            delay(180L)
            runCatching {
                testFieldFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    fun handlePickedBackgroundUri(uri: Uri?) {
        if (uri == null) return
        rootScope.launch {
            val saved = withContext(Dispatchers.IO) {
                try {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    rootCtx.contentResolver.openInputStream(uri)?.use { s1 ->
                        BitmapFactory.decodeStream(s1, null, boundsOpts)
                    }
                    val srcW = boundsOpts.outWidth
                    val srcH = boundsOpts.outHeight
                    if (srcW <= 0 || srcH <= 0) return@withContext false
                    var sample = 1
                    val maxTarget = 1080
                    while (srcW / (sample * 2) >= maxTarget || srcH / (sample * 2) >= maxTarget) {
                        sample *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val sampled = rootCtx.contentResolver.openInputStream(uri)?.use { s2 ->
                        BitmapFactory.decodeStream(s2, null, decodeOpts)
                    } ?: return@withContext false
                    val scale = minOf(1f, maxTarget.toFloat() / maxOf(sampled.width, sampled.height).toFloat())
                    val outBmp = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            sampled,
                            (sampled.width * scale).toInt().coerceAtLeast(1),
                            (sampled.height * scale).toInt().coerceAtLeast(1),
                            true
                        ).also { if (it !== sampled) sampled.recycle() }
                    } else {
                        sampled
                    }
                    val outFile = KeyboardPreferencesRepository.customBackgroundFile(rootCtx)
                    FileOutputStream(outFile).use { fos ->
                        outBmp.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                    }
                    outBmp.recycle()
                    true
                } catch (_: Throwable) {
                    false
                }
            }
            if (saved) {
                viewModel.updateBoardBackgroundId("custom_image")
                Toast.makeText(rootCtx, "تم تعيين صورة خلفية لوحة المفاتيح بنجاح", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(rootCtx, "تعذر قراءة الصورة المختارة، جرب صورة أخرى", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val studioProState by PerKeyStyleRepository.state.collectAsStateWithLifecycle()
    val savedThemes by SavedThemesRepository.recipes.collectAsStateWithLifecycle()
    var showMyThemesDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        PerKeyStyleRepository.ensureLoaded(rootCtx)
        SavedThemesRepository.ensureLoaded(rootCtx)
    }

    var pickedStickerPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPieceKeyId by remember { mutableStateOf<String?>(null) }
    var offlineGalleryTarget by remember { mutableStateOf<String?>(null) }
    var pendingPermissionTarget by remember { mutableStateOf<String?>(null) }

    fun handlePickedPieceImageUri(keyId: String, uri: Uri?) {
        if (uri == null) return
        rootScope.launch {
            val saved = withContext(Dispatchers.IO) {
                PerKeyStyleRepository.savePieceBackgroundImage(rootCtx, keyId, uri)
            }
            Toast.makeText(
                rootCtx,
                if (saved) "تم تعيين صورة خلفية للقطعة بنجاح" else "تعذر قراءة الصورة المختارة",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val bgIntentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: result.data?.clipData?.let { clip ->
            if (clip.itemCount > 0) clip.getItemAt(0).uri else null
        }
        val pieceId = pendingPieceKeyId
        if (pieceId != null && uri != null) {
            pendingPieceKeyId = null
            handlePickedPieceImageUri(pieceId, uri)
        } else if (uri != null) {
            handlePickedBackgroundUri(uri)
        }
    }

    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedBackgroundUri(uri) }

    val stickerIntentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: result.data?.clipData?.let { clip ->
            if (clip.itemCount > 0) clip.getItemAt(0).uri else null
        }
        if (uri != null) pickedStickerPhotoUri = uri
    }

    val pickStickerPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pickedStickerPhotoUri = uri }

    fun launchSystemImagePicker(isSticker: Boolean) {
        val intentLauncher = if (isSticker) stickerIntentPickerLauncher else bgIntentPickerLauncher
        val visualLauncher = if (isSticker) pickStickerPhotoLauncher else pickVisualMediaLauncher
        val chooserTitle = if (isSticker) "اختيار صورة للملصق" else "اختيار صورة للخلفية"
        val launched = runCatching {
            val pickGallery = Intent(Intent.ACTION_PICK).apply {
                setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
            }
            intentLauncher.launch(pickGallery)
            true
        }.getOrElse {
            runCatching {
                val getContent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }
                intentLauncher.launch(Intent.createChooser(getContent, chooserTitle))
                true
            }.getOrElse {
                runCatching {
                    visualLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                    true
                }.getOrDefault(false)
            }
        }
        if (!launched) {
            Toast.makeText(rootCtx, "امنح صلاحية الصور لفتح المعرض الداخلي", Toast.LENGTH_LONG).show()
        }
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingPermissionTarget
        pendingPermissionTarget = null
        if (granted && target != null) {
            offlineGalleryTarget = target
        } else if (target != null) {
            launchSystemImagePicker(isSticker = target == "sticker")
        }
    }

    fun requestImageFor(target: String) {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val hasPerm = ContextCompat.checkSelfPermission(rootCtx, perm) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            offlineGalleryTarget = target
        } else {
            pendingPermissionTarget = target
            runCatching {
                mediaPermissionLauncher.launch(perm)
            }.onFailure {
                pendingPermissionTarget = null
                launchSystemImagePicker(isSticker = target == "sticker")
            }
        }
    }

    val launchBackgroundImagePicker: () -> Unit = {
        pendingPieceKeyId = null
        requestImageFor("background")
    }
    val launchStickerPhotoPicker: () -> Unit = {
        pendingPieceKeyId = null
        requestImageFor("sticker")
    }
    val launchPieceImagePicker: (String) -> Unit = { keyId ->
        pendingPieceKeyId = keyId
        requestImageFor("piece:$keyId")
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMsg) {
        if (!snackbarMsg.isNullOrEmpty()) {
            snackbarMsg?.let { snackbarHostState.showSnackbar(it) }
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = activePopup != ActivePopup.NONE) {
        viewModel.dismissPopup()
    }

    val previewImeAction = remember(playgroundFieldMode) {
        when (playgroundFieldMode) {
            InputFieldMode.EMAIL, InputFieldMode.URI -> ImeActionType.GO
            InputFieldMode.NUMBER, InputFieldMode.PHONE -> ImeActionType.DONE
            InputFieldMode.PASSWORD -> ImeActionType.SEND
            InputFieldMode.TEXT -> ImeActionType.SEARCH
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 620.dp)
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                    // 1. بطاقة الهوية وشارة العزل الرسمية القابلة للنقر
                    HeroShieldBanner(
                        isFullyIsolated = auditReport.isFullyIsolated,
                        isVaultUnlocked = vaultLock.isVaultUnlocked,
                        onOpenAuditPopup = { viewModel.openPopup(ActivePopup.AUDIT) }
                    )

                    // 2. شاشة إعداد أولي سريعة من خطوتين لتفعيل الكيبورد وتعيينه كافتراضي
                    QuickTwoStepSetupCard(
                        isEnabled = auditReport.isImeEnabled,
                        isSelected = auditReport.isImeSelected,
                        onEnableClick = onOpenImeSettings,
                        onSelectClick = onOpenImePicker
                    )

                    // 3. بطائق رئيسية منظمة بمصطلحات مختصرة واضحة بدون تداخل
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PopupHubCard(
                            title = "الأمان",
                            subtitle = "الخزنة والتشفير",
                            badge = "محمي 🔒",
                            icon = Icons.Rounded.Security,
                            isHighlighted = true,
                            testTag = "hub_security_gate_card",
                            onClick = { viewModel.openPopup(ActivePopup.SECURITY_GATE) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PopupHubCard(
                                title = "الحافظة",
                                subtitle = "النصوص المحفوظة",
                                badge = "${plainClips.size}",
                                icon = Icons.Rounded.ContentPaste,
                                isHighlighted = false,
                                testTag = "hub_clipboard_card",
                                onClick = { viewModel.openPopup(ActivePopup.PRIVATE_CLIPBOARD) },
                                modifier = Modifier.weight(1f)
                            )
                            PopupHubCard(
                                title = "الإعدادات",
                                subtitle = "اللغة والصوت",
                                badge = "التحكم",
                                icon = Icons.Rounded.Tune,
                                isHighlighted = false,
                                testTag = "hub_settings_card",
                                onClick = { viewModel.openPopup(ActivePopup.SETTINGS) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PopupHubCard(
                                title = "الاستوديو",
                                subtitle = "الثيم والإضاءة",
                                badge = "التصميم",
                                icon = Icons.Rounded.Palette,
                                isHighlighted = false,
                                testTag = "hub_design_studio_card",
                                onClick = { viewModel.openPopup(ActivePopup.THEMES) },
                                modifier = Modifier.weight(1f)
                            )
                            PopupHubCard(
                                title = "الاختصارات",
                                subtitle = "نصوص سريعة",
                                badge = "${userShortcuts.size}",
                                icon = Icons.Rounded.AutoFixHigh,
                                isHighlighted = false,
                                testTag = "hub_shortcuts_card",
                                onClick = { viewModel.openPopup(ActivePopup.SHORTCUTS) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PopupHubCard(
                                title = "الملصقات",
                                subtitle = "ثابتة ومتحركة",
                                badge = "${stickers.size}",
                                icon = Icons.Rounded.AutoAwesome,
                                isHighlighted = false,
                                testTag = "hub_stickers_card",
                                onClick = { viewModel.openPopup(ActivePopup.STICKERS) },
                                modifier = Modifier.weight(1f)
                            )
                            PopupHubCard(
                                title = "التحديثات",
                                subtitle = "فحص وتحميل GitHub",
                                badge = "v${com.example.BuildConfig.VERSION_NAME}",
                                icon = Icons.Rounded.CloudDownload,
                                isHighlighted = false,
                                testTag = "hub_updates_card",
                                onClick = { viewModel.openPopup(ActivePopup.UPDATES) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 4. مساحة اختبار كيبورد نُون الحقيقي (تفتح كيبورد النظام الفعلي بالإعدادات الحقيقية بالملي)
                    PlaygroundDisplayCard(
                        text = playgroundText,
                        fieldMode = playgroundFieldMode,
                        focusRequester = testFieldFocusRequester,
                        isImeSelected = auditReport.isImeSelected,
                        onOpenImePicker = onOpenImePicker,
                        onTextChange = { viewModel.setPlaygroundText(it) },
                        onSelectFieldMode = { viewModel.setPlaygroundFieldMode(it) },
                        onClear = { viewModel.clearPlaygroundText() }
                    )
                    }
                }
            }

            // --- البطائق والنوافذ المنبثقة ---
            when (activePopup) {
                ActivePopup.UPDATES -> {
                    GitHubUpdateBottomSheet(onDismiss = { viewModel.openPopup(ActivePopup.NONE) })
                }

                ActivePopup.SECURITY_GATE -> {
                    SecurityGateBottomSheet(
                        lockState = vaultLock,
                        settings = settings,
                        backupStatusMessage = backupStatusMsg,
                        isBackupBusy = isBackupBusy,
                        onSetupPin = { viewModel.setupVaultPin(it) },
                        onVerifyPin = { viewModel.unlockWithPin(it) },
                        onLockNow = { viewModel.lockVaultNow() },
                        onOpenVault = { viewModel.openPopup(ActivePopup.PASSWORD_VAULT) },
                        onOpenCryptoWorkbench = {
                            viewModel.openPopup(
                                ActivePopup.CRYPTO_WORKBENCH,
                                prefillFromPlayground = true
                            )
                        },
                        onDefaultArmorChange = { viewModel.updateDefaultArmorMode(it) },
                        onClearSystemClipboardAfterEncryptedSaveChange = {
                            viewModel.updateClearSystemClipboardAfterEncryptedSave(it)
                        },
                        onScreenShieldChange = { viewModel.updateScreenShield(it) },
                        onExportFullBackup = { pass ->
                            viewModel.prepareFullEncryptedBackup(pass) {
                                runCatching {
                                    exportBackupLauncher.launch("Noon_Full_Backup.ukey")
                                }.onFailure {
                                    viewModel.savePendingBackupDirectlyToDownloads()
                                }
                            }
                        },
                        onImportFullBackup = { pass ->
                            viewModel.prepareFullEncryptedImport(pass) {
                                runCatching {
                                    importBackupLauncher.launch(arrayOf("*/*"))
                                }.onFailure {
                                    viewModel.reportBackupPickerError("تعذر فتح مدير الملفات على هذا الجهاز")
                                }
                            }
                        },
                        onDismiss = { viewModel.dismissPopup() }
                    )
                }

                ActivePopup.PASSWORD_VAULT -> {
                    PasswordVaultBottomSheet(
                        lockState = vaultLock,
                        entries = passwordEntries,
                        lockedClips = encryptedClips,
                        onSetupPin = { viewModel.setupVaultPin(it) },
                        onVerifyPin = { viewModel.unlockWithPin(it) },
                        onRequestBiometric = onRequestBiometric,
                        onLockNow = { viewModel.lockVaultNow() },
                        onSaveEntry = { t, u, p, id -> viewModel.savePasswordEntry(t, u, p, id) },
                        onDeleteEntry = { viewModel.deletePasswordEntry(it) },
                        onSaveLockedClip = { viewModel.saveClipAsEncrypted(it) },
                        onEditLockedClip = { id, txt -> viewModel.updateClipContent(id, txt, true) },
                        onUnlockClipToClipboard = { id -> viewModel.moveClipBetweenTabs(id, true) },
                        onDeleteLockedClip = { id -> viewModel.deleteClip(id, true) },
                        onDirectInsert = { value, hidden ->
                            viewModel.injectDirectIntoPlayground(value, hidden)
                        },
                        onDismiss = { viewModel.dismissPopup() }
                    )
                }

                ActivePopup.PRIVATE_CLIPBOARD -> {
                    PrivateClipboardBottomSheet(
                        plainClips = plainClips,
                        systemClipboardPreview = viewModel.readCurrentSystemClipboard(),
                        onSavePlain = { viewModel.saveClipAsPlain(it) },
                        onTogglePin = { id -> viewModel.togglePinClip(id, false) },
                        onEditClip = { id, txt -> viewModel.updateClipContent(id, txt, false) },
                        onLockClipToVault = { id -> viewModel.moveClipBetweenTabs(id, false) },
                        onDeleteClip = { id -> viewModel.deleteClip(id, false) },
                        onInsertClip = { viewModel.injectDirectIntoPlayground(it, false) },
                        onDismiss = { viewModel.dismissPopup() }
                    )
                }

                ActivePopup.CRYPTO_WORKBENCH -> {
                    CryptoWorkbenchBottomSheet(
                        state = cryptoState,
                        keyVault = keyVault,
                        onDismiss = { viewModel.dismissPopup() },
                        onSwitchTab = { viewModel.switchCryptoTab(it) },
                        onInputChange = { viewModel.updateCryptoInput(it) },
                        onPassphraseChange = { viewModel.updateCryptoPassphrase(it) },
                        onGeneratePassphrase = { viewModel.generateRandomPassphrase() },
                        onArmorModeChange = { viewModel.updateCryptoArmorMode(it) },
                        onExpiryChange = { viewModel.updateCryptoExpiry(it) },
                        onStealthCoverChange = { viewModel.updateStealthCover(it) },
                        onCreateKeystoreKey = { n, p -> viewModel.createKeystoreEncryptionKey(n, p) },
                        onActivateRamKey = { p -> viewModel.activateRamEncryptionKey(p) },
                        onSelectKey = { viewModel.selectEncryptionKey(it) },
                        onDeleteKey = { viewModel.deleteEncryptionKey(it) },
                        onExecute = { viewModel.executeCryptoOperation() },
                        onSaveOutputToEncryptedClip = { viewModel.saveClipAsEncrypted(it) },
                        onClearAll = { viewModel.clearCryptoSensitiveFields() }
                    )
                }

                ActivePopup.THEMES -> {
                    ThemesPopupSheet(
                        settings = settings,
                        activeTheme = activeTheme,
                        onSelectTheme = { viewModel.selectTheme(it) },
                        onSelectAccentHex = { viewModel.updateCustomAccentHex(it) },
                        onBoardBackgroundChange = { viewModel.updateBoardBackgroundId(it) },
                        onKeyMaterialFinishChange = { viewModel.updateKeyMaterialFinish(it) },
                        onKeyShapeChange = { viewModel.updateKeyShape(it) },
                        onKeyboardFontChange = { viewModel.updateKeyboardFont(it) },
                        onIlluminatedModeChange = { viewModel.updateIlluminatedKeyboardMode(it) },
                        onGlowIntensityChange = { viewModel.updateGlowIntensityLevel(it) },
                        onGyroLightingChange = { viewModel.updateGyroLightingEnabled(it) },
                        onGhostKeysChange = { viewModel.updateGhostKeysMode(it) },
                        onNeighborLightRippleChange = { viewModel.updateNeighborLightRipple(it) },
                        onStealthPrivacyModeChange = { viewModel.updateStealthPrivacyMode(it) },
                        onCustomKeyHeightChange = { viewModel.updateCustomKeyHeightDp(it) },
                        onHorizontalGapChange = { viewModel.updateKeyHorizontalGapDp(it) },
                        onVerticalGapChange = { viewModel.updateKeyVerticalGapDp(it) },
                        onCornerRadiusChange = { viewModel.updateKeyCornerRadiusDp(it) },
                        onBorderWidthChange = { viewModel.updateKeyBorderWidthDp(it) },
                        onFontSizeChange = { viewModel.updateKeyFontSizeSp(it) },
                        onPickBackgroundImage = launchBackgroundImagePicker,
                        studioProState = studioProState,
                        onPickPieceImage = launchPieceImagePicker,
                        savedThemesCount = savedThemes.size,
                        onOpenMyThemes = { showMyThemesDialog = true },
                        onSoundChange = { viewModel.updateSoundEnabled(it) },
                        onSoundStyleChange = { viewModel.updateSoundStyle(it) },
                        onSoundVolumeChange = { viewModel.updateSoundVolumePercent(it) },
                        onSoundPitchProfileChange = { viewModel.updateSoundPitchProfile(it) },
                        onRespectSystemSilentModeChange = { viewModel.updateRespectSystemSilentMode(it) },
                        onHapticChange = { viewModel.updateHapticFeedback(it) },
                        onResetDesign = {
                            PerKeyStyleRepository.resetAllGlobalAndPieces(rootCtx)
                            viewModel.resetDesignDefaults()
                        },
                        onTestKeyboardNow = openRealKeyboardTester,
                        onDismiss = { viewModel.dismissPopup() }
                    )
                }

                ActivePopup.SETTINGS -> {
                    SettingsPopupSheet(
                        settings = settings,
                        onDismiss = { viewModel.dismissPopup() },
                        onDefaultLanguageChange = { viewModel.updateDefaultLanguage(it) },
                        onArabicLayoutChange = { viewModel.updateArabicLayout(it) },
                        onOptionalAutoDeleteMinutesChange = {
                            viewModel.updateOptionalClipboardAutoDeleteMinutes(it)
                        },
                        onShowNumberRowChange = { viewModel.updateShowNumberRow(it) },
                        onKeyPopupChange = { viewModel.updateKeyPopupPreview(it) },
                        onHapticChange = { viewModel.updateHapticFeedback(it) },
                        onSoundChange = { viewModel.updateSoundEnabled(it) },
                        onSoundStyleChange = { viewModel.updateSoundStyle(it) },
                        onMedicalPackChange = { viewModel.updateMedicalPackEnabled(it) },
                        onSuggestionsChange = { viewModel.updateSuggestionsEnabled(it) },
                        onTranslatorChange = { viewModel.updateTranslatorEnabled(it) },
                        onScreenShieldChange = { viewModel.updateScreenShield(it) },
                        onStealthPrivacyModeChange = { viewModel.updateStealthPrivacyMode(it) },
                        onCornerHintModeChange = { viewModel.updateCornerHintMode(it) },
                        onShowArabicDiacriticsKeyChange = { viewModel.updateShowArabicDiacriticsKey(it) },
                        onOpenSecurityGate = { viewModel.openPopup(ActivePopup.SECURITY_GATE) },
                        onTestKeyboardNow = openRealKeyboardTester
                    )
                }

                ActivePopup.SHORTCUTS -> {
                    ShortcutsManagerBottomSheet(
                        userShortcuts = userShortcuts,
                        defaultShortcuts = remember { OfflineSuggestionEngine.getDefaultShortcuts() },
                        medicalShortcuts = medicalShortcuts,
                        disabledShortcuts = disabledShortcuts,
                        onSaveShortcut = { trig, exp, oldTrig ->
                            viewModel.saveUserShortcut(trig, exp, oldTrig)
                        },
                        onDeleteShortcut = { trig -> viewModel.deleteUserShortcut(trig) },
                        onToggleBuiltInDisabled = { trig -> viewModel.toggleBuiltInShortcutDisabled(trig) },
                        onDismiss = { viewModel.dismissPopup() }
                    )
                }

                ActivePopup.STICKERS -> {
                    StickerStudioBottomSheet(
                        stickers = stickers,
                        pickedPhotoUri = pickedStickerPhotoUri,
                        onPickPhoto = launchStickerPhotoPicker,
                        onClearPickedPhoto = { pickedStickerPhotoUri = null },
                        onStickersChanged = { viewModel.refreshStickers() },
                        onDismiss = { viewModel.dismissPopup() }
                    )
                }

                ActivePopup.AUDIT -> {
                    OfflineAuditPopupCard(
                        report = auditReport,
                        onLockAndWipeMemory = { viewModel.wipeVolatileMemoryNow() },
                        onDismiss = { viewModel.dismissPopup() }
                    )
                }

                ActivePopup.NONE -> Unit
            }

            offlineGalleryTarget?.let { target ->
                val pieceKey = if (target.startsWith("piece:")) target.removePrefix("piece:") else null
                OfflineGalleryPickerDialog(
                    title = when {
                        pieceKey != null -> "اختر صورة لهذه القطعة"
                        target == "sticker" -> "اختر صورة للملصق"
                        else -> "اختر خلفية للكيبورد"
                    },
                    onSelectUri = { uri ->
                        when {
                            pieceKey != null -> {
                                pendingPieceKeyId = null
                                handlePickedPieceImageUri(pieceKey, uri)
                            }
                            target == "sticker" -> pickedStickerPhotoUri = uri
                            else -> handlePickedBackgroundUri(uri)
                        }
                    },
                    onOpenSystemPicker = {
                        launchSystemImagePicker(isSticker = target == "sticker")
                    },
                    onDismiss = { offlineGalleryTarget = null }
                )
            }

            if (showMyThemesDialog) {
                MyThemesLibraryDialog(
                    recipes = savedThemes,
                    onSaveCurrentTheme = { name ->
                        val fallbackHex = String.format("#%06X", activeTheme.accentColor.toArgb() and 0xFFFFFF)
                        val saved = SavedThemesRepository.saveCurrentAsTheme(
                            context = rootCtx,
                            rawName = name,
                            settings = settings,
                            studioPro = studioProState,
                            fallbackAccentHex = fallbackHex
                        )
                        Toast.makeText(rootCtx, "تم حفظ ثيم «${saved.name}» في مكتبتك", Toast.LENGTH_SHORT).show()
                    },
                    onApplyRecipe = { recipe ->
                        viewModel.applySavedThemeRecipe(recipe)
                        showMyThemesDialog = false
                    },
                    onCreateStarterPreset = { presetId ->
                        val preset = SavedThemesRepository.createStarterPreset(rootCtx, presetId)
                        viewModel.applySavedThemeRecipe(preset)
                        showMyThemesDialog = false
                    },
                    onDeleteRecipe = { id ->
                        SavedThemesRepository.deleteRecipe(rootCtx, id)
                        Toast.makeText(rootCtx, "تم حذف الثيم", Toast.LENGTH_SHORT).show()
                    },
                    onImportJsonText = { rawJson ->
                        val imported = SavedThemesRepository.importRecipeJson(rootCtx, rawJson)
                        if (imported != null) {
                            viewModel.applySavedThemeRecipe(imported)
                            showMyThemesDialog = false
                            true
                        } else {
                            false
                        }
                    },
                    onDismiss = { showMyThemesDialog = false }
                )
            }
        }
    }
}

@Composable
private fun HeroShieldBanner(
    isFullyIsolated: Boolean,
    isVaultUnlocked: Boolean,
    onOpenAuditPopup: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(136.dp),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        shadowElevation = 4.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_shield_banner_1797088900716),
                contentDescription = stringResource(R.string.cd_shield_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xEA070D11), Color(0xCC091318), Color(0x55070D11))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onOpenAuditPopup,
                        modifier = Modifier.testTag("hero_audit_badge"),
                        color = Color(0xFF10B981).copy(alpha = 0.24f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.75f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = "فحص العزل",
                                tint = Color(0xFF6EE7B7),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isFullyIsolated) "معزول 100% • فحص الأمان" else "فحص العزل",
                                color = Color(0xFFD1FAE5),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    Surface(
                        color = if (isVaultUnlocked) Color(0xFF38BDF8).copy(alpha = 0.22f)
                        else Color(0xFF334155).copy(alpha = 0.5f),
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isVaultUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (isVaultUnlocked) "الخزنة مفتوحة" else "الخزنة مقفلة",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.hero_subtitle),
                        color = Color(0xFFCBD5E1),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickTwoStepSetupCard(
    isEnabled: Boolean,
    isSelected: Boolean,
    onEnableClick: () -> Unit,
    onSelectClick: () -> Unit
) {
    if (isEnabled && isSelected) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.status_keyboard_ready),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("two_step_setup_card"),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Keyboard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.setup_needed_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                // الخطوة 1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.setup_step_1),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onEnableClick,
                        enabled = !isEnabled,
                        modifier = Modifier.testTag("enable_ime_settings_btn"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (isEnabled) "تم ✓" else stringResource(R.string.action_enable_in_settings))
                    }
                }

                // الخطوة 2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.setup_step_2),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onSelectClick,
                        enabled = isEnabled && !isSelected,
                        modifier = Modifier.testTag("select_ime_picker_btn"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(stringResource(R.string.action_select_keyboard))
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupHubCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    isHighlighted: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isHighlighted) 1.4.dp else 1.dp,
            color = if (isHighlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (isHighlighted) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (isHighlighted) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaygroundDisplayCard(
    text: String,
    fieldMode: InputFieldMode,
    focusRequester: FocusRequester,
    isImeSelected: Boolean,
    onOpenImePicker: () -> Unit,
    onTextChange: (String) -> Unit,
    onSelectFieldMode: (InputFieldMode) -> Unit,
    onClear: () -> Unit
) {
    val isCipher = remember(text) { LocalCryptoEngine.isEncryptedPayload(text) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("playground_text_box"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isCipher) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isCipher) Icons.Rounded.VerifiedUser else Icons.Rounded.Keyboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isCipher) "نص مشفر" else "اختبار الكيبورد",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (text.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("playground_clear_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = stringResource(R.string.action_clear_all),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    InputFieldMode.TEXT to "نص",
                    InputFieldMode.NUMBER to "أرقام",
                    InputFieldMode.EMAIL to "بريد",
                    InputFieldMode.URI to "رابط",
                    InputFieldMode.PASSWORD to "كلمة مرور"
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = fieldMode == mode,
                        onClick = { onSelectFieldMode(mode) },
                        modifier = Modifier.height(28.dp),
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            val kbType = when (fieldMode) {
                InputFieldMode.NUMBER -> KeyboardType.Number
                InputFieldMode.PHONE -> KeyboardType.Phone
                InputFieldMode.EMAIL -> KeyboardType.Email
                InputFieldMode.URI -> KeyboardType.Uri
                InputFieldMode.PASSWORD -> KeyboardType.Password
                InputFieldMode.TEXT -> KeyboardType.Text
            }
            if (!isImeSelected) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "اختر كيبورد نُون كافتراضي لتظهر إعداداتك هنا فوراً",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenImePicker) {
                            Text("اختيار نُون")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                placeholder = { Text("اكتب هنا لتجربة كيبورد نُون...") },
                keyboardOptions = KeyboardOptions(keyboardType = kbType),
                visualTransformation = if (fieldMode == InputFieldMode.PASSWORD) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}
