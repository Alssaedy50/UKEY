package com.example.ui

import android.app.Application
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.CipherArmorMode
import com.example.crypto.CryptoResult
import com.example.crypto.ExpiryOption
import com.example.crypto.KeyVaultManager
import com.example.crypto.KeyVaultSnapshot
import com.example.crypto.LocalCryptoEngine
import com.example.crypto.VaultBackupManager
import com.example.crypto.VolatileSessionVault
import com.example.data.ClipboardClip
import com.example.data.OfflineSuggestionEngine
import com.example.data.KeyboardPreferencesRepository
import com.example.data.SavedThemeRecipe
import com.example.data.SavedThemesRepository
import com.example.data.KeyboardSettings
import com.example.data.PasswordEntry
import com.example.data.PasswordVaultRepository
import com.example.data.PrivateClipboardRepository
import com.example.keyboard.InputFieldMode
import com.example.keyboard.KeyHeightPreset
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardThemeSpec
import com.example.keyboard.KeyboardThemes
import com.example.security.OfflineAuditEngine
import com.example.security.OfflineAuditReport
import com.example.security.VaultLockManager
import com.example.security.VaultLockState
import com.example.stickers.StickerItem
import com.example.stickers.StickerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ActivePopup {
    NONE,
    SECURITY_GATE,
    PASSWORD_VAULT,
    PRIVATE_CLIPBOARD,
    CRYPTO_WORKBENCH,
    THEMES,
    SETTINGS,
    SHORTCUTS,
    STICKERS,
    UPDATES,
    AUDIT
}

data class CryptoWorkbenchState(
    val isDecryptTab: Boolean = false,
    val inputText: String = "",
    val passphrase: String = "",
    val armorMode: CipherArmorMode = CipherArmorMode.STANDARD,
    val expiryOption: ExpiryOption = ExpiryOption.NONE,
    val stealthCoverText: String = "السلام عليكم، أرجو أن تكون بخير",
    val isProcessing: Boolean = false,
    val outputText: String = "",
    val outputDetectedMode: CipherArmorMode = CipherArmorMode.STANDARD,
    val errorMessage: String? = null
)

class ShieldKeyboardViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = KeyboardPreferencesRepository(application.applicationContext)

    val settings: StateFlow<KeyboardSettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = KeyboardSettings()
    )

    val activeTheme: StateFlow<KeyboardThemeSpec> = settings.map {
        KeyboardThemes.resolve(it.themeId, it.customAccentHex)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = KeyboardThemes.OBSIDIAN_EMERALD
    )

    val vaultLockState: StateFlow<VaultLockState> = VaultLockManager.state
    val passwordEntries: StateFlow<List<PasswordEntry>> = PasswordVaultRepository.entries
    val plainClips: StateFlow<List<ClipboardClip>> = PrivateClipboardRepository.plainClips
    val encryptedClips: StateFlow<List<ClipboardClip>> = PrivateClipboardRepository.encryptedClips
    val stickers: StateFlow<List<StickerItem>> = StickerRepository.stickers
    private val _userShortcuts = MutableStateFlow<Map<String, String>>(emptyMap())
    val userShortcuts: StateFlow<Map<String, String>> = _userShortcuts.asStateFlow()
    private val _disabledShortcuts = MutableStateFlow<Set<String>>(emptySet())
    val disabledShortcuts: StateFlow<Set<String>> = _disabledShortcuts.asStateFlow()
    private val _medicalShortcuts = MutableStateFlow<Map<String, String>>(emptyMap())
    val medicalShortcuts: StateFlow<Map<String, String>> = _medicalShortcuts.asStateFlow()
    val keyVaultSnapshot: StateFlow<KeyVaultSnapshot> = KeyVaultManager.snapshot

    private val _auditReport = MutableStateFlow(
        OfflineAuditEngine.runAudit(application.applicationContext)
    )
    val auditReport: StateFlow<OfflineAuditReport> = _auditReport.asStateFlow()

    private val _activePopup = MutableStateFlow(ActivePopup.NONE)
    val activePopup: StateFlow<ActivePopup> = _activePopup.asStateFlow()

    private val _playgroundLanguage = MutableStateFlow(KeyboardLanguage.ARABIC)
    val playgroundLanguage: StateFlow<KeyboardLanguage> = _playgroundLanguage.asStateFlow()

    private val _playgroundFieldMode = MutableStateFlow(InputFieldMode.TEXT)
    val playgroundFieldMode: StateFlow<InputFieldMode> = _playgroundFieldMode.asStateFlow()

    private val _playgroundText = MutableStateFlow("")
    val playgroundText: StateFlow<String> = _playgroundText.asStateFlow()

    private val _inlineDecryptPreview = MutableStateFlow<String?>(null)
    val inlineDecryptPreview: StateFlow<String?> = _inlineDecryptPreview.asStateFlow()

    private val _inlineDecryptSecondsLeft = MutableStateFlow(0)
    val inlineDecryptSecondsLeft: StateFlow<Int> = _inlineDecryptSecondsLeft.asStateFlow()

    private var inlineDecryptTimerJob: Job? = null

    private val _cryptoState = MutableStateFlow(CryptoWorkbenchState())
    val cryptoState: StateFlow<CryptoWorkbenchState> = _cryptoState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _backupStatusMessage = MutableStateFlow<String?>(null)
    val backupStatusMessage: StateFlow<String?> = _backupStatusMessage.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    @Volatile
    private var pendingExportPayload: String? = null

    @Volatile
    private var pendingImportPassphrase: String? = null

    init {
        val ctx = application.applicationContext
        runCatching {
            VaultLockManager.initialize(ctx)
            KeyVaultManager.refresh(ctx)
            PrivateClipboardRepository.refreshAll(ctx)
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                OfflineSuggestionEngine.setMedicalPackEnabled(ctx, settings.value.medicalPackEnabled)
            StickerRepository.refresh(ctx)
            }
        }
    }

    fun refreshStatus() {
        val ctx = getApplication<Application>().applicationContext
        _auditReport.value = OfflineAuditEngine.runAudit(ctx)
        VaultLockManager.refreshState(ctx)
        val autoDel = settings.value.optionalClipboardAutoDeleteMinutes
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { KeyVaultManager.refresh(ctx) }
            runCatching { PrivateClipboardRepository.refreshAll(ctx, autoDel) }
            runCatching { PasswordVaultRepository.loadIfUnlocked(ctx) }
            _userShortcuts.value = OfflineSuggestionEngine.getAllUserShortcuts(ctx)
            _disabledShortcuts.value = OfflineSuggestionEngine.getDisabledShortcuts(ctx)
        }
    }

    fun openPopup(popup: ActivePopup, prefillFromPlayground: Boolean = false) {
        val ctx = getApplication<Application>().applicationContext
        when (popup) {
            ActivePopup.SECURITY_GATE -> {
                VaultLockManager.refreshState(ctx)
                KeyVaultManager.refresh(ctx)
            }

            ActivePopup.PASSWORD_VAULT -> {
                VaultLockManager.refreshState(ctx)
                PasswordVaultRepository.loadIfUnlocked(ctx)
                PrivateClipboardRepository.loadEncryptedIfUnlocked(ctx, 0)
            }

            ActivePopup.PRIVATE_CLIPBOARD -> {
                VaultLockManager.refreshState(ctx)
                val autoDel = settings.value.optionalClipboardAutoDeleteMinutes
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { PrivateClipboardRepository.refreshAll(ctx, autoDel) }
                }
            }

            ActivePopup.CRYPTO_WORKBENCH -> {
                KeyVaultManager.refresh(ctx)
                val currentPg = _playgroundText.value
                val looksCipher = LocalCryptoEngine.isEncryptedPayload(currentPg)
                _cryptoState.update {
                    it.copy(
                        isDecryptTab = if (prefillFromPlayground) looksCipher else it.isDecryptTab,
                        inputText = if (prefillFromPlayground && currentPg.isNotEmpty()) currentPg else it.inputText,
                        armorMode = settings.value.defaultArmorMode,
                        errorMessage = null
                    )
                }
            }

            ActivePopup.SHORTCUTS -> {
                _userShortcuts.value = OfflineSuggestionEngine.getAllUserShortcuts(ctx)
                _disabledShortcuts.value = OfflineSuggestionEngine.getDisabledShortcuts(ctx)
                if (_medicalShortcuts.value.isEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        _medicalShortcuts.value = OfflineSuggestionEngine.getMedicalShortcuts(ctx)
                    }
                }
            }
            ActivePopup.AUDIT -> refreshStatus()
            else -> Unit
        }
        _activePopup.value = popup
    }

    fun dismissPopup() {
        val wasCrypto = _activePopup.value == ActivePopup.CRYPTO_WORKBENCH
        _activePopup.value = ActivePopup.NONE
        if (wasCrypto) {
            clearCryptoSensitiveFields()
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    // --- قفل البصمة و PIN للخزنة والحافظة المشفرة ---

    fun setupVaultPin(pin: String) {
        val result = VaultLockManager.setupPin(getApplication(), pin.toCharArray())
        result.onSuccess {
            _snackbarMessage.value = "تم إعداد رمز PIN وحماية الخزنة بنجاح"
        }.onFailure { err ->
            _snackbarMessage.value = err.message ?: "تعذر حفظ رمز PIN"
        }
    }

    fun unlockWithPin(pin: String): Boolean {
        val ok = VaultLockManager.verifyPinAndUnlock(getApplication(), pin.toCharArray())
        if (!ok) {
            val rem = VaultLockManager.getRemainingLockoutSeconds(getApplication())
            _snackbarMessage.value = if (rem > 0) {
                "تم قفل المحاولات مؤقتاً — حاول بعد $rem ثانية"
            } else {
                "رمز PIN غير صحيح"
            }
        }
        return ok
    }

    fun unlockWithBiometric(activity: FragmentActivity) {
        VaultLockManager.authenticateWithBiometric(
            activity = activity,
            onSuccess = { _snackbarMessage.value = "تم فتح الخزنة بالبصمة" },
            onError = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun lockVaultNow() {
        VaultLockManager.lockNow()
        _snackbarMessage.value = "تم قفل الخزنة وتفريغ البيانات الحساسة من الذاكرة"
    }

    // --- خزنة كلمات المرور ---

    fun savePasswordEntry(title: String, username: String, password: String, existingId: String? = null) {
        val res = PasswordVaultRepository.saveEntry(
            context = getApplication(),
            title = title,
            username = username,
            password = password
        )
        res.onSuccess {
            _snackbarMessage.value = "تم حفظ كلمة المرور مشفرة عبر Android Keystore"
        }.onFailure { err ->
            _snackbarMessage.value = err.message ?: "تعذر حفظ كلمة المرور"
        }
    }

    fun deletePasswordEntry(id: String) {
        PasswordVaultRepository.deleteEntry(getApplication(), id)
        _snackbarMessage.value = "تم حذف السجل من الخزنة"
    }

    fun injectDirectIntoPlayground(value: String, isHiddenPassword: Boolean) {
        _playgroundText.update { it + value }
        _activePopup.value = ActivePopup.NONE
        _snackbarMessage.value = if (isHiddenPassword) {
            "تم إدراج كلمة المرور مباشرة بدون الحافظة ودون عرضها"
        } else {
            "تم إدراج النص مباشرة في حقل الإدخال"
        }
    }

    // --- حافظة الكيبورد الخاصة ---

    fun readCurrentSystemClipboard(): String? =
        VolatileSessionVault.readClipboardText(getApplication())

    fun saveClipAsPlain(text: String) {
        if (PrivateClipboardRepository.savePlainClip(getApplication(), text)) {
            _snackbarMessage.value = "تم الحفظ في النصوص العادية"
        }
    }

    fun saveClipAsEncrypted(text: String) {
        val clearPublic = settings.value.clearSystemClipboardAfterEncryptedSave
        val res = PrivateClipboardRepository.saveEncryptedClip(
            context = getApplication(),
            text = text,
            clearSystemClipboardAfterSave = clearPublic
        )
        res.onSuccess {
            _snackbarMessage.value = if (clearPublic) {
                "تم الحفظ مشفراً وتفريغ حافظة النظام العامة تلقائياً"
            } else {
                "تم الحفظ مشفراً داخل Android Keystore"
            }
        }.onFailure { err ->
            _snackbarMessage.value = err.message ?: "تعذر حفظ النص المشفر"
        }
    }

    fun togglePinClip(clipId: String, encryptedTab: Boolean) {
        PrivateClipboardRepository.togglePin(getApplication(), clipId, encryptedTab)
    }

    fun deleteClip(clipId: String, encryptedTab: Boolean) {
        PrivateClipboardRepository.deleteClip(getApplication(), clipId, encryptedTab)
    }

    fun updateClipContent(clipId: String, newContent: String, encryptedTab: Boolean) {
        if (PrivateClipboardRepository.updateClipContent(getApplication(), clipId, newContent, encryptedTab)) {
            _snackbarMessage.value = "تم تحديث النص بنجاح"
        }
    }

    fun moveClipBetweenTabs(clipId: String, fromEncrypted: Boolean) {
        if (PrivateClipboardRepository.moveClipBetweenTabs(getApplication(), clipId, fromEncrypted)) {
            _snackbarMessage.value = if (fromEncrypted) "تم فك القفل ونقل النص إلى الحافظة" else "تم قفل النص ونقله إلى الخزنة"
        }
    }

    // --- الاختصارات النصية (عربي / إنجليزي) ---

    fun saveUserShortcut(trigger: String, expansion: String, previousTrigger: String? = null) {
        val ctx = getApplication<Application>().applicationContext
        if (OfflineSuggestionEngine.saveUserShortcut(ctx, trigger, expansion, previousTrigger)) {
            _userShortcuts.value = OfflineSuggestionEngine.getAllUserShortcuts(ctx)
            _disabledShortcuts.value = OfflineSuggestionEngine.getDisabledShortcuts(ctx)
            _snackbarMessage.value = if (previousTrigger != null) "تم تحديث الاختصار بنجاح" else "تمت إضافة الاختصار بنجاح"
        } else {
            _snackbarMessage.value = "تعذر حفظ الاختصار — تأكد من إدخال الاختصار والنص بدون مسافات في الاختصار"
        }
    }

    fun deleteUserShortcut(trigger: String) {
        val ctx = getApplication<Application>().applicationContext
        OfflineSuggestionEngine.deleteUserShortcut(ctx, trigger)
        _userShortcuts.value = OfflineSuggestionEngine.getAllUserShortcuts(ctx)
        _disabledShortcuts.value = OfflineSuggestionEngine.getDisabledShortcuts(ctx)
        _snackbarMessage.value = "تم حذف الاختصار"
    }

    fun toggleBuiltInShortcutDisabled(trigger: String) {
        val ctx = getApplication<Application>().applicationContext
        val clean = trigger.trim()
        val lower = clean.lowercase()
        val currentlyDisabled = clean in _disabledShortcuts.value || lower in _disabledShortcuts.value
        OfflineSuggestionEngine.setBuiltInShortcutDisabled(ctx, clean, !currentlyDisabled)
        _disabledShortcuts.value = OfflineSuggestionEngine.getDisabledShortcuts(ctx)
        _snackbarMessage.value = if (!currentlyDisabled) "تم تعطيل الاختصار المدمج" else "تم إعادة تفعيل الاختصار المدمج"
    }

    fun prepareFullEncryptedBackup(passphrase: String, onReadyToSave: () -> Unit) {
        if (passphrase.length < 8) {
            _backupStatusMessage.value = "أدخل كلمة مرور قوية (8 أحرف على الأقل) أولاً"
            return
        }
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupStatusMessage.value = "جاري تشفير جميع بياناتك..."
            val ctx = getApplication<Application>().applicationContext
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val settingsJson = prefsRepo.exportSettingsJson()
                    VaultBackupManager.exportEncryptedBackup(ctx, passphrase.toCharArray(), settingsJson)
                }.getOrElse { err ->
                    CryptoResult.Failure("تعذر التشفير: ${err.localizedMessage ?: "خطأ غير متوقع"}")
                }
            }
            _isBackupBusy.value = false
            when (res) {
                is CryptoResult.Success -> {
                    pendingExportPayload = res.output
                    onReadyToSave()
                }
                is CryptoResult.Failure -> {
                    pendingExportPayload = null
                    _backupStatusMessage.value = res.reasonAr
                }
            }
        }
    }

    fun writePendingBackupToUri(uri: android.net.Uri?) {
        val payload = pendingExportPayload
        pendingExportPayload = null
        if (payload.isNullOrEmpty()) return
        if (uri == null) {
            _backupStatusMessage.value = "تم إلغاء الحفظ"
            return
        }
        viewModelScope.launch {
            _isBackupBusy.value = true
            val ctx = getApplication<Application>().applicationContext
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: throw IllegalStateException("تعذر فتح مسار الحفظ")
                    "تم حفظ النسخة الشاملة المشفّرة (Noon_Full_Backup.ukey) بنجاح"
                }.getOrElse {
                    VaultBackupManager.saveBackupDirectlyToDownloads(ctx, payload).fold(
                        onSuccess = { path -> "تم حفظ النسخة المشفّرة في مجلد التنزيلات ($path)" },
                        onFailure = { e -> "تعذر حفظ ملف النسخة المشفّرة: ${e.localizedMessage ?: ""}" }
                    )
                }
            }
            _isBackupBusy.value = false
            _backupStatusMessage.value = msg
            _snackbarMessage.value = msg
        }
    }

    fun savePendingBackupDirectlyToDownloads() {
        val payload = pendingExportPayload
        pendingExportPayload = null
        if (payload.isNullOrEmpty()) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val ctx = getApplication<Application>().applicationContext
            val msg = withContext(Dispatchers.IO) {
                VaultBackupManager.saveBackupDirectlyToDownloads(ctx, payload).fold(
                    onSuccess = { path -> "تم حفظ النسخة المشفّرة مباشرة في مجلد التنزيلات ($path)" },
                    onFailure = { e -> "تعذر حفظ ملف النسخة المشفّرة: ${e.localizedMessage ?: ""}" }
                )
            }
            _isBackupBusy.value = false
            _backupStatusMessage.value = msg
            _snackbarMessage.value = msg
        }
    }

    fun prepareFullEncryptedImport(passphrase: String, onReadyToPick: () -> Unit) {
        if (passphrase.isEmpty()) {
            _backupStatusMessage.value = "أدخل كلمة مرور النسخة أولاً قبل الاستيراد"
            return
        }
        pendingImportPassphrase = passphrase
        onReadyToPick()
    }

    fun importBackupFromUri(uri: android.net.Uri?) {
        val passphrase = pendingImportPassphrase
        pendingImportPassphrase = null
        if (passphrase.isNullOrEmpty()) return
        if (uri == null) {
            _backupStatusMessage.value = "تم إلغاء الاستيراد"
            return
        }
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupStatusMessage.value = "جاري فك التشفير واستعادة البيانات..."
            val ctx = getApplication<Application>().applicationContext
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = ctx.contentResolver.openInputStream(uri)?.use { inp ->
                        inp.readBytes().toString(Charsets.UTF_8)
                    }.orEmpty()
                    val result = VaultBackupManager.importEncryptedBackup(ctx, raw, passphrase.toCharArray())
                    result.fold(
                        onSuccess = { summary ->
                            val refreshed = prefsRepo.currentSettings()
                            OfflineSuggestionEngine.setMedicalPackEnabled(ctx, refreshed.medicalPackEnabled)
                            PrivateClipboardRepository.refreshAll(ctx, refreshed.optionalClipboardAutoDeleteMinutes)
                            PasswordVaultRepository.loadIfUnlocked(ctx)
                            _userShortcuts.value = OfflineSuggestionEngine.getAllUserShortcuts(ctx)
                            _disabledShortcuts.value = OfflineSuggestionEngine.getDisabledShortcuts(ctx)
                            summary
                        },
                        onFailure = { err ->
                            err.message ?: "تعذر فك تشفير واستيراد النسخة الاحتياطية"
                        }
                    )
                }.getOrElse { err ->
                    "تعذر قراءة ملف النسخة: ${err.localizedMessage ?: ""}"
                }
            }
            _isBackupBusy.value = false
            _backupStatusMessage.value = msg
            _snackbarMessage.value = msg
        }
    }

    fun reportBackupPickerError(message: String) {
        pendingImportPassphrase = null
        _backupStatusMessage.value = message
    }

    // --- مساحة التجربة الحية ---

    fun setPlaygroundLanguage(lang: KeyboardLanguage) {
        _playgroundLanguage.value = lang
    }

    fun setPlaygroundFieldMode(mode: InputFieldMode) {
        _playgroundFieldMode.value = mode
        if (mode == InputFieldMode.EMAIL || mode == InputFieldMode.URI) {
            _playgroundLanguage.value = KeyboardLanguage.ENGLISH
        }
    }

    fun appendPlaygroundText(text: String) {
        _playgroundText.update { it + text }
    }

    fun setPlaygroundText(text: String) {
        _playgroundText.value = text
    }

    fun backspacePlayground() {
        _playgroundText.update { if (it.isEmpty()) it else it.dropLast(1) }
    }

    fun clearPlaygroundText() {
        _playgroundText.value = ""
        wipeInlineDecryptPreview()
    }

    fun quickEncryptOrDecryptPlayground() {
        val current = _playgroundText.value
        if (current.isBlank()) {
            openPopup(ActivePopup.CRYPTO_WORKBENCH, prefillFromPlayground = false)
            return
        }
        val passCopy = KeyVaultManager.borrowActivePassphraseCopy(getApplication())
        if (passCopy == null) {
            openPopup(ActivePopup.CRYPTO_WORKBENCH, prefillFromPlayground = true)
            return
        }

        if (LocalCryptoEngine.isEncryptedPayload(current)) {
            viewModelScope.launch {
                val res = withContext(Dispatchers.Default) {
                    LocalCryptoEngine.decrypt(current, passCopy)
                }
                when (res) {
                    is CryptoResult.Success -> start15SecInlinePreview(res.output)
                    is CryptoResult.Failure -> _snackbarMessage.value = res.reasonAr
                }
            }
        } else {
            val mode = settings.value.defaultArmorMode
            viewModelScope.launch {
                val res = withContext(Dispatchers.Default) {
                    LocalCryptoEngine.encrypt(current, passCopy, armorMode = mode)
                }
                when (res) {
                    is CryptoResult.Success -> {
                        _playgroundText.value = res.output
                        _snackbarMessage.value = "تم التشفير والحقن المباشر بدون الحافظة"
                    }

                    is CryptoResult.Failure -> _snackbarMessage.value = res.reasonAr
                }
            }
        }
    }

    private fun start15SecInlinePreview(plainText: String) {
        inlineDecryptTimerJob?.cancel()
        _inlineDecryptPreview.value = plainText
        _inlineDecryptSecondsLeft.value = 15
        inlineDecryptTimerJob = viewModelScope.launch {
            var left = 15
            while (left > 0) {
                delay(1000L)
                left -= 1
                _inlineDecryptSecondsLeft.value = left
            }
            wipeInlineDecryptPreview()
        }
    }

    fun wipeInlineDecryptPreview() {
        inlineDecryptTimerJob?.cancel()
        inlineDecryptTimerJob = null
        _inlineDecryptPreview.value = null
        _inlineDecryptSecondsLeft.value = 0
    }

    // --- أداة التشفير السريعة والمفاتيح ---

    fun switchCryptoTab(decrypt: Boolean) {
        _cryptoState.update { it.copy(isDecryptTab = decrypt, outputText = "", errorMessage = null) }
    }

    fun updateCryptoInput(text: String) {
        _cryptoState.update { it.copy(inputText = text, errorMessage = null) }
    }

    fun updateCryptoPassphrase(value: String) {
        _cryptoState.update { it.copy(passphrase = value, errorMessage = null) }
    }

    fun generateRandomPassphrase() {
        _cryptoState.update {
            it.copy(passphrase = LocalCryptoEngine.generateStrongPassphrase(16), errorMessage = null)
        }
    }

    fun updateCryptoArmorMode(mode: CipherArmorMode) {
        _cryptoState.update { it.copy(armorMode = mode) }
    }

    fun updateCryptoExpiry(expiry: ExpiryOption) {
        _cryptoState.update { it.copy(expiryOption = expiry) }
    }

    fun updateStealthCover(cover: String) {
        _cryptoState.update { it.copy(stealthCoverText = cover) }
    }

    fun createKeystoreEncryptionKey(name: String, passphrase: String) {
        val res = KeyVaultManager.addKeystoreKey(getApplication(), name, passphrase.toCharArray())
        res.onSuccess {
            _snackbarMessage.value = "تم حفظ مفتاح التشفير «${it.name}» داخل Android Keystore"
        }.onFailure { err ->
            _snackbarMessage.value = err.message ?: "تعذر حفظ المفتاح"
        }
    }

    fun activateRamEncryptionKey(passphrase: String) {
        val res = KeyVaultManager.activateRamOnlySessionKey(
            getApplication(),
            passphrase.toCharArray(),
            ttlSeconds = 300
        )
        res.onSuccess {
            _snackbarMessage.value = "تم تفعيل مفتاح جلسة مؤقت في الذاكرة فقط"
        }.onFailure { err ->
            _snackbarMessage.value = err.message ?: "تعذر تفعيل المفتاح"
        }
    }

    fun selectEncryptionKey(id: String) {
        KeyVaultManager.selectActiveKey(getApplication(), id)
    }

    fun deleteEncryptionKey(id: String) {
        KeyVaultManager.deleteKey(getApplication(), id)
    }

    fun executeCryptoOperation() {
        val current = _cryptoState.value
        val activePass = if (current.passphrase.isNotEmpty()) {
            current.passphrase.toCharArray()
        } else {
            KeyVaultManager.borrowActivePassphraseCopy(getApplication())
        }

        if (activePass == null || activePass.isEmpty()) {
            _cryptoState.update { it.copy(errorMessage = "أدخل مفتاحاً أو اختر مفتاحاً نشطاً أولاً") }
            return
        }

        _cryptoState.update { it.copy(isProcessing = true, errorMessage = null, outputText = "") }

        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                if (current.isDecryptTab) {
                    LocalCryptoEngine.decrypt(current.inputText, activePass)
                } else {
                    LocalCryptoEngine.encrypt(
                        plainText = current.inputText,
                        passphraseChars = activePass,
                        armorMode = current.armorMode,
                        expiryOption = current.expiryOption,
                        stealthCoverText = current.stealthCoverText
                    )
                }
            }
            when (res) {
                is CryptoResult.Success -> {
                    _cryptoState.update {
                        it.copy(
                            isProcessing = false,
                            outputText = res.output,
                            outputDetectedMode = res.detectedMode,
                            errorMessage = null
                        )
                    }
                    if (!current.isDecryptTab) {
                        _playgroundText.value = res.output
                    }
                }

                is CryptoResult.Failure -> {
                    _cryptoState.update { it.copy(isProcessing = false, errorMessage = res.reasonAr) }
                }
            }
        }
    }

    fun clearCryptoSensitiveFields() {
        _cryptoState.update {
            it.copy(inputText = "", passphrase = "", outputText = "", errorMessage = null, isProcessing = false)
        }
    }

    fun wipeVolatileMemoryNow() {
        clearCryptoSensitiveFields()
        wipeInlineDecryptPreview()
        VaultLockManager.lockNow()
        VolatileSessionVault.wipeAllSensitiveMemory(getApplication())
        KeyVaultManager.refresh(getApplication())
        _snackbarMessage.value = "تم قفل الخزنة وتصفير الذاكرة المؤقتة بالكامل"
    }

    // --- الإعدادات والثيمات ---

    fun selectTheme(themeId: String) {
        viewModelScope.launch {
            prefsRepo.updateTheme(themeId)
        }
    }

    fun updateDefaultLanguage(lang: KeyboardLanguage) {
        _playgroundLanguage.value = lang
        viewModelScope.launch { prefsRepo.updateDefaultLanguage(lang) }
    }

    fun updateShowNumberRow(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowNumberRow(enabled) }
    }

    fun updateKeyPopupPreview(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateKeyPopupPreview(enabled) }
    }

    fun updateHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateHapticFeedback(enabled) }
    }

    fun updateKeyHeight(preset: KeyHeightPreset) {
        viewModelScope.launch { prefsRepo.updateKeyHeight(preset) }
    }

    fun updateScreenShield(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateScreenShield(enabled) }
    }

    fun updateDefaultArmorMode(mode: CipherArmorMode) {
        viewModelScope.launch { prefsRepo.updateDefaultArmorMode(mode) }
    }

    fun updateOptionalClipboardAutoDeleteMinutes(minutes: Int) {
        viewModelScope.launch {
            prefsRepo.updateOptionalClipboardAutoDeleteMinutes(minutes)
            PrivateClipboardRepository.refreshAll(getApplication(), minutes)
        }
    }

    fun updateClearSystemClipboardAfterEncryptedSave(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateClearSystemClipboardAfterEncryptedSave(enabled) }
    }

    fun updateArabicLayout(layoutId: String) {
        viewModelScope.launch { prefsRepo.updateArabicLayout(layoutId) }
    }

    fun updateKeyboardFont(fontId: String) {
        viewModelScope.launch { prefsRepo.updateKeyboardFont(fontId) }
    }

    fun updateSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateSoundEnabled(enabled) }
    }

    fun updateSuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateSuggestionsEnabled(enabled) }
    }

    fun updateTranslatorEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateTranslatorEnabled(enabled) }
    }

    fun updateSoundStyle(styleId: String) {
        viewModelScope.launch {
            prefsRepo.updateSoundEnabled(true)
            prefsRepo.updateSoundStyle(styleId)
        }
    }

    fun updateSoundVolumePercent(percent: Int) {
        viewModelScope.launch { prefsRepo.updateSoundVolumePercent(percent) }
    }

    fun updateRespectSystemSilentMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateRespectSystemSilentMode(enabled) }
    }

    fun updateSoundPitchProfile(profile: String) {
        viewModelScope.launch { prefsRepo.updateSoundPitchProfile(profile) }
    }

    fun updateKeyShape(shapeId: String) {
        viewModelScope.launch { prefsRepo.updateKeyShape(shapeId) }
    }

    fun updateCustomKeyHeightDp(heightDp: Int) {
        viewModelScope.launch { prefsRepo.updateCustomKeyHeightDp(heightDp) }
    }

    fun updateKeyHorizontalGapDp(gapDp: Int) {
        viewModelScope.launch { prefsRepo.updateKeyHorizontalGapDp(gapDp) }
    }

    fun updateKeyVerticalGapDp(gapDp: Int) {
        viewModelScope.launch { prefsRepo.updateKeyVerticalGapDp(gapDp) }
    }

    fun updateKeyCornerRadiusDp(radiusDp: Int) {
        viewModelScope.launch { prefsRepo.updateKeyCornerRadiusDp(radiusDp) }
    }

    fun updateKeyBorderWidthDp(widthDp: Int) {
        viewModelScope.launch { prefsRepo.updateKeyBorderWidthDp(widthDp) }
    }

    fun updateKeyFontSizeSp(sizeSp: Int) {
        viewModelScope.launch { prefsRepo.updateKeyFontSizeSp(sizeSp) }
    }

    fun updateCustomAccentHex(hex: String) {
        viewModelScope.launch { prefsRepo.updateCustomAccentHex(hex) }
    }

    fun updateCornerHintMode(mode: String) {
        viewModelScope.launch { prefsRepo.updateCornerHintMode(mode) }
    }

    fun updateShowArabicDiacriticsKey(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowArabicDiacriticsKey(enabled) }
    }

    fun updateBoardBackgroundId(bgId: String) {
        viewModelScope.launch { prefsRepo.updateBoardBackgroundId(bgId) }
    }

    fun updateKeyMaterialFinish(finishId: String) {
        viewModelScope.launch { prefsRepo.updateKeyMaterialFinish(finishId) }
    }

    fun updateIlluminatedKeyboardMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateIlluminatedKeyboardMode(enabled) }
    }

    fun updateGlowIntensityLevel(level: Int) {
        viewModelScope.launch { prefsRepo.updateGlowIntensityLevel(level) }
    }

    fun updateGyroLightingEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateGyroLightingEnabled(enabled) }
    }

    fun updateGhostKeysMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateGhostKeysMode(enabled) }
    }

    fun updateNeighborLightRipple(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateNeighborLightRipple(enabled) }
    }

    fun refreshStickers() {
        viewModelScope.launch(Dispatchers.IO) {
            StickerRepository.refresh(getApplication())
        }
    }

    fun updateStealthPrivacyMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateStealthPrivacyMode(enabled) }
    }

    fun resetDesignDefaults() {
        viewModelScope.launch {
            prefsRepo.resetDesignDefaults()
            _snackbarMessage.value = "تمت إعادة ضبط أبعاد وشكل الكيبورد للوضع الافتراضي"
        }
    }

    fun applySavedThemeRecipe(recipe: SavedThemeRecipe) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                SavedThemesRepository.applyRecipe(getApplication(), recipe, prefsRepo)
            }
            _snackbarMessage.value = "تم تطبيق ثيم «${recipe.name}» بنجاح"
        }
    }

    fun updateMedicalPackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateMedicalPackEnabled(enabled)
            withContext(Dispatchers.IO) {
                OfflineSuggestionEngine.setMedicalPackEnabled(getApplication(), enabled)
            }
            _snackbarMessage.value = if (enabled) "تم تفعيل المعجم الطبي الموحّد الأوفلاين (153,000+ مصطلح طبي واختصار كامل)" else "تم إيقاف الحزمة الطبية"
        }
    }
}
