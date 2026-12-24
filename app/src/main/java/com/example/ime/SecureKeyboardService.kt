package com.example.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.graphics.Typeface
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.example.stickers.StickerItem
import com.example.stickers.StickerRepository
import com.example.MainActivity
import com.example.R
import com.example.crypto.CryptoResult
import com.example.crypto.KeyVaultManager
import com.example.crypto.KeyVaultSnapshot
import com.example.crypto.KeystoreCryptoBox
import com.example.crypto.LocalCryptoEngine
import com.example.crypto.VolatileSessionVault
import com.example.data.ClipboardClip
import com.example.data.KeyboardPreferencesRepository
import com.example.data.KeyboardSettings
import com.example.data.PasswordEntry
import com.example.data.PasswordVaultRepository
import com.example.data.KeyPieceOverride
import com.example.data.OfflineSuggestionEngine
import com.example.data.PerKeyStyleRepository
import com.example.data.SavedThemesRepository
import com.example.data.StudioProState
import com.example.data.OfflineTranslatorEngine
import com.example.data.TranslationResult
import com.example.data.PrivateClipboardRepository
import com.example.keyboard.ArabicDecorators
import com.example.keyboard.KeyMaterialFinish
import com.example.keyboard.KeyboardGlowOverlayView
import com.example.keyboard.CustomShapeKeyDrawable
import com.example.keyboard.MaterialSurfaceDrawable
import com.example.keyboard.PlushFurBoardDrawable
import com.example.keyboard.PlushFurCache
import com.example.keyboard.PlushFurKeyDrawable
import com.example.keyboard.SculptedCube3DDrawable
import android.graphics.Color
import com.example.keyboard.ArabicLayoutPreset
import com.example.keyboard.ArabicStyleMode
import com.example.keyboard.ImeActionType
import com.example.keyboard.KeyboardFontStyle
import com.example.keyboard.InputFieldMode
import com.example.keyboard.KeyAction
import com.example.keyboard.KeySpec
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardLayer
import com.example.keyboard.KeyboardLayouts
import com.example.keyboard.KeyShapeStyle
import com.example.keyboard.KeySoundStyle
import com.example.keyboard.KeyboardThemeSpec
import com.example.keyboard.KeyboardThemes
import com.example.security.BiometricUnlockActivity
import com.example.security.VaultLockManager
import com.example.security.VaultLockState
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * خدمة لوحة المفاتيح الرسمية للنظام (Direct Boot Aware • أوفلاين بالكامل • بدون Accessibility Service):
 * - شريط علوي مختصر: الحافظة (عادية/مشفرة)، كلمات المرور (إدراج مباشر بدون حافظة)، تشفير/فك تشفير AES-256، والمظهر/الإعدادات.
 * - دعم جميع أوضاع الإدخال (نصوص، أرقام/هاتف، بريد، روابط، كلمات مرور) وجميع أزرار IME Actions.
 * - تعطيل تلقائي للبطائق المنبثقة في حقول كلمات المرور، وحذف مستمر عند الضغط المطول على المسح.
 */
class SecureKeyboardService : InputMethodService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var prefsRepo: KeyboardPreferencesRepository
    private val mainHandler = Handler(Looper.getMainLooper())

    private var settings: KeyboardSettings = KeyboardSettings()
    private var activeTheme: KeyboardThemeSpec = KeyboardThemes.OBSIDIAN_EMERALD
    private var vaultLock: VaultLockState = VaultLockState()
    private var keyVaultSnapshot: KeyVaultSnapshot = KeyVaultSnapshot()
    private var savedPasswords: List<PasswordEntry> = emptyList()
    private var plainClips: List<ClipboardClip> = emptyList()
    private var encryptedClips: List<ClipboardClip> = emptyList()

    private var currentLanguage: KeyboardLanguage = KeyboardLanguage.ARABIC
    private var currentLayer: KeyboardLayer = KeyboardLayer.LETTERS
    private var inputFieldMode: InputFieldMode = InputFieldMode.TEXT
    private var isNumericPassword: Boolean = false
    private var currentImeAction: ImeActionType = ImeActionType.ENTER
    private var isShifted: Boolean = false
    private var isCapsLocked: Boolean = false
    private var lastShiftTapTime: Long = 0L
    private var hasUserSelectedLanguage: Boolean = false
    private var selectedEmojiCategory: Int = 0
    private val recentEmojis = ArrayDeque<String>()
    private var arabicStyleMode: ArabicStyleMode = ArabicStyleMode.NORMAL
    private var audioManager: AudioManager? = null
    private var vibrator: Vibrator? = null
    private var soundPool: SoundPool? = null
    private val customSoundIds = HashMap<String, Int>()
    private val packSpaceSoundIds = HashMap<String, Int>()
    private val packBackspaceSoundIds = HashMap<String, Int>()
    private val packEnterSoundIds = HashMap<String, Int>()
    private val loadedSoundIds = HashSet<Int>()
    private var activeLoadedSoundStyleId: String? = null
    private var soundSpaceId: Int = 0
    private var soundBackspaceId: Int = 0
    private var soundEnterId: Int = 0
    private var themeSettingsScrollView: ScrollView? = null
    private var themeSettingsScrollY: Int = 0
    private var cachedCustomBgBitmap: android.graphics.Bitmap? = null
    private var cachedCustomBgLastMod: Long = -1L
    private var cachedCustomBgBlurLevel: Int = -1
    @Volatile
    private var customBgLoadGen: Long = 0L
    private var studioProState: StudioProState = StudioProState()
    private val pieceBitmapCache = object : android.util.LruCache<String, android.graphics.Bitmap>(4 * 1024) {
        override fun sizeOf(key: String, value: android.graphics.Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
    private val stickerThumbCache = object : android.util.LruCache<String, android.graphics.Bitmap>(4 * 1024) {
        override fun sizeOf(key: String, value: android.graphics.Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
    private var lastSoundStreamId: Int = 0
    private var lastKeySoundTimeMs: Long = 0L
    private var sensorManager: SensorManager? = null
    private var tiltSensor: Sensor? = null
    private var tiltSensorRegistered: Boolean = false
    private var isKeyboardVisible: Boolean = false
    private var filteredTiltX: Float = 0f
    private var filteredTiltY: Float = 0f
    private val activeCubeDrawables = mutableListOf<SculptedCube3DDrawable>()
    private val activeCubeViews = mutableListOf<View>()
    private var keysWrapperContainer: FrameLayout? = null
    private var glowOverlayView: KeyboardGlowOverlayView? = null
    private val tiltSensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val vals = event?.values ?: return
            if (vals.size < 2) return
            val rawX = (-vals[0] / 5.5f).coerceIn(-1f, 1f)
            val rawY = ((vals[1] - 4.5f) / 5.5f).coerceIn(-1f, 1f)
            val nextX = filteredTiltX + 0.24f * (rawX - filteredTiltX)
            val nextY = filteredTiltY + 0.24f * (rawY - filteredTiltY)
            if (abs(nextX - filteredTiltX) >= 0.02f || abs(nextY - filteredTiltY) >= 0.02f) {
                filteredTiltX = nextX
                filteredTiltY = nextY
                glowOverlayView?.updateTilt(filteredTiltX, filteredTiltY)
                if (activeCubeDrawables.isNotEmpty()) {
                    activeCubeDrawables.forEach { it.updateTilt(filteredTiltX, filteredTiltY) }
                    activeCubeViews.forEach { it.invalidate() }
                }
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    private var suggestionBarContainer: LinearLayout? = null
    private val fontCache = mutableMapOf<KeyboardFontStyle, Typeface>()
    private var feedStatusBanner: String? = null
    private var suggestionJob: Job? = null
    private var currentSuggestions: List<String> = emptyList()
    private var currentSuggestionPrefix: String = ""
    private var inlineMathResult: String? = null
    private var showToolbarOverride: Boolean = false
    private var activeVariantList: List<String> = emptyList()
    private var activeVariantViews: List<TextView> = emptyList()
    private var selectedVariantIndex: Int = 0
    private var viewingClip: ClipboardClip? = null
    private var viewingClipEncryptedTab: Boolean = false
    private var inlineCursorPos: Int = 0
    private var activeInlineEditorView: TextView? = null
    private var vaultSubTab: Int = 0 // 0 = الكل, 1 = كلمات المرور, 2 = نصوص مقفلة
    private var editingPasswordEntry: PasswordEntry? = null
    private var editingPasswordField: Int = 0 // 0 = title, 1 = username, 2 = password
    private val pwEditTitle = StringBuilder()
    private val pwEditUser = StringBuilder()
    private val pwEditPass = StringBuilder()
    private var clipboardToastMsg: String? = null
    private var clipboardDisplayLimit: Int = 25
    private var isSearchingVault: Boolean = false
    private var isTypingCryptoDraft: Boolean = false
    private var leftMenuPopup: PopupWindow? = null

    private var clipboardManager: ClipboardManager? = null
    private var recentCopiedText: String? = null
    private var recentTranslation: TranslationResult? = null
    private var selectedTextTranslation: TranslationResult? = null
    private var lastSelectedTextQuery: String = ""
    private data class AutoReplaceRecord(val original: String, val inserted: String)
    private var lastAutoReplace: AutoReplaceRecord? = null
    private var pendingOpenVaultAfterBiometric: Boolean = false
    private var pendingOpenVaultTimestampMs: Long = 0L
    private var vaultReopenGuardUntilMs: Long = 0L
    private val sessionProtectedWords = HashSet<String>()
    private var inlineSuggestionNotice: String? = null
    private var suggestionNoticeJob: Job? = null
    private var translatorCursorWord: String? = null
    private var recentCopiedAtMs: Long = 0L
    private var lastSeenClipSignature: String = ""
    private var recentClipDismissed: Boolean = false
    private var numpadArabicDigits: Boolean = false
    private val clipBannerTimeoutMs: Long = 60_000L
    private val clipExpiryRunnable = Runnable {
        recentCopiedText = null
        recentTranslation = null
        recentClipDismissed = true
        buildToolbar()
    }
    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        captureRecentClipboard(fromListener = true)
    }

    private enum class PanelMode {
        NONE,
        CLIPBOARD_PLAIN,
        PASSWORDS,
        CRYPTO_TOOL,
        CRYPTO_SET_RAM_KEY,
        EMOJI,
        THEMES_AND_SETTINGS,
        TRANSLATOR
    }

    private var panelMode: PanelMode = PanelMode.NONE
    private val inlineInputBuffer = StringBuilder()
    private val inlinePinBuffer = StringBuilder()
    private var inlineStatusMessage: String? = null
    private var decryptedPreviewText: String? = null
    private var decryptSecondsLeft: Int = 0
    private var decryptCountdownJob: Job? = null

    private var rootContainer: LinearLayout? = null
    private var toolbarContainer: LinearLayout? = null
    private var panelContainer: LinearLayout? = null
    private var keysContainer: LinearLayout? = null

    private var keyPreviewPopup: PopupWindow? = null
    private var variantPopup: PopupWindow? = null

    override fun onCreate() {
        super.onCreate()
        prefsRepo = KeyboardPreferencesRepository(applicationContext)
        VaultLockManager.initialize(applicationContext)
        preloadKeyboardFonts()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        tiltSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        vibrator = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        runCatching { clipboardManager?.addPrimaryClipChangedListener(clipChangedListener) }
        initCustomSoundPool()
        serviceScope.launch(Dispatchers.IO) {
            OfflineSuggestionEngine.ensureLoaded(applicationContext)
            OfflineTranslatorEngine.ensureLoaded(applicationContext)
        }

        studioProState = PerKeyStyleRepository.ensureLoaded(applicationContext)
        serviceScope.launch {
            PerKeyStyleRepository.state.collectLatest { pro ->
                studioProState = pro
                rebuildKeyboardUi()
            }
        }

        serviceScope.launch {
            prefsRepo.settingsFlow.collectLatest { loaded ->
                val langChanged = settings.defaultLanguage != loaded.defaultLanguage
                settings = loaded
                arabicStyleMode = ArabicStyleMode.fromId(loaded.arabicStyleModeId)
                activeTheme = resolveEffectiveTheme(loaded)
                OfflineSuggestionEngine.setMedicalPackEnabled(applicationContext, loaded.medicalPackEnabled)
                ensureSoundPackLoaded(loaded.soundStyleId)
                if (langChanged && inputFieldMode == InputFieldMode.TEXT) {
                    currentLanguage = loaded.defaultLanguage
                }
                updateTiltSensorRegistration(isKeyboardVisible)
                rebuildKeyboardUi()
            }
        }

        serviceScope.launch {
            VaultLockManager.state.collectLatest { lockState ->
                vaultLock = lockState
                if (lockState.isVaultUnlocked) {
                    withContext(Dispatchers.IO) {
                        runCatching { PasswordVaultRepository.loadIfUnlocked(applicationContext) }
                        runCatching { PrivateClipboardRepository.loadEncryptedIfUnlocked(applicationContext, 0) }
                    }
                    if (pendingOpenVaultAfterBiometric &&
                        System.currentTimeMillis() - pendingOpenVaultTimestampMs <= 60_000L
                    ) {
                        vaultReopenGuardUntilMs = System.currentTimeMillis() + 5_000L
                        panelMode = PanelMode.PASSWORDS
                        mainHandler.postDelayed({
                            if (vaultLock.isVaultUnlocked && System.currentTimeMillis() <= vaultReopenGuardUntilMs) {
                                panelMode = PanelMode.PASSWORDS
                                runCatching { requestShowSelf(0) }
                                rebuildKeyboardUi()
                            }
                        }, 180L)
                        mainHandler.postDelayed({
                            if (vaultLock.isVaultUnlocked && !isInputViewShown && System.currentTimeMillis() <= vaultReopenGuardUntilMs) {
                                panelMode = PanelMode.PASSWORDS
                                runCatching { requestShowSelf(0) }
                                rebuildKeyboardUi()
                            }
                        }, 450L)
                    }
                }
                rebuildKeyboardUi()
            }
        }

        serviceScope.launch {
            PasswordVaultRepository.entries.collectLatest { list ->
                savedPasswords = list
                if (panelMode == PanelMode.PASSWORDS) buildInlinePanel()
            }
        }

        serviceScope.launch {
            PrivateClipboardRepository.plainClips.collectLatest { list ->
                val changed = list != plainClips
                plainClips = list
                if (changed && panelMode == PanelMode.CLIPBOARD_PLAIN) buildInlinePanel()
            }
        }

        serviceScope.launch {
            PrivateClipboardRepository.encryptedClips.collectLatest { list ->
                encryptedClips = list
                if (panelMode == PanelMode.PASSWORDS) buildInlinePanel()
            }
        }

        serviceScope.launch {
            KeyVaultManager.snapshot.collectLatest { snap ->
                keyVaultSnapshot = snap
                if (panelMode == PanelMode.CRYPTO_TOOL) buildInlinePanel()
            }
        }
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, 0, 0, dp(6))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(0, 0, 0, dp(6) + navBottom)
            insets
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            minimumHeight = dp(42)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            val hGap = dp(settings.keyHorizontalGapDp.coerceIn(0, 6))
            val vGap = dp(settings.keyVerticalGapDp.coerceIn(0, 6))
            setPadding(hGap, vGap, hGap, vGap)
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            visibility = View.GONE
        }

        val keys = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            isMotionEventSplittingEnabled = true
            setPadding(dp(2), dp(1), dp(2), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val suggBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(34)
            ).apply { topMargin = dp(2) }
            visibility = View.GONE
        }
        suggestionBarContainer = suggBar

        val keysWrapper = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            clipChildren = false
            clipToPadding = false
        }
        val glowOverlay = KeyboardGlowOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        keysWrapper.addView(keys)
        keysWrapper.addView(glowOverlay)

        root.addView(toolbar)
        root.addView(panel)
        root.addView(keysWrapper)

        rootContainer = root
        toolbarContainer = toolbar
        panelContainer = panel
        keysContainer = keys
        keysWrapperContainer = keysWrapper
        glowOverlayView = glowOverlay

        rebuildKeyboardUi()
        return root
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val prevMode = inputFieldMode
        val prevPin = isNumericPassword
        val newMode = detectInputFieldMode(attribute)
        if (restarting && (newMode != prevMode || isNumericPassword != prevPin)) {
            inputFieldMode = newMode
            currentImeAction = ImeActionType.fromEditorInfo(attribute)
            if (newMode == InputFieldMode.NUMBER || newMode == InputFieldMode.PHONE || (newMode == InputFieldMode.PASSWORD && isNumericPassword)) {
                currentLayer = KeyboardLayer.NUMPAD
            } else if (currentLayer == KeyboardLayer.NUMPAD) {
                currentLayer = KeyboardLayer.LETTERS
            }
            if (isInputViewShown) {
                rebuildKeyboardUi()
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        studioProState = PerKeyStyleRepository.reload(applicationContext)
        dismissPopups()
        VaultLockManager.refreshState(applicationContext)
        if (KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
            val autoDelMins = settings.optionalClipboardAutoDeleteMinutes
            serviceScope.launch(Dispatchers.IO) {
                runCatching { KeyVaultManager.refresh(applicationContext) }
                runCatching { PrivateClipboardRepository.refreshAll(applicationContext, autoDelMins) }
                runCatching { PasswordVaultRepository.loadIfUnlocked(applicationContext) }
            }
        }

        inputFieldMode = detectInputFieldMode(info)
        currentImeAction = ImeActionType.fromEditorInfo(info)
        isShifted = false
        isCapsLocked = false

        when (inputFieldMode) {
            InputFieldMode.NUMBER, InputFieldMode.PHONE -> {
                currentLayer = KeyboardLayer.NUMPAD
            }

            InputFieldMode.EMAIL, InputFieldMode.URI -> {
                currentLayer = KeyboardLayer.LETTERS
                currentLanguage = KeyboardLanguage.ENGLISH
            }

            InputFieldMode.PASSWORD -> {
                currentLayer = if (isNumericPassword) KeyboardLayer.NUMPAD else KeyboardLayer.LETTERS
            }

            InputFieldMode.TEXT -> {
                currentLayer = KeyboardLayer.LETTERS
                if (!hasUserSelectedLanguage) {
                    currentLanguage = settings.defaultLanguage
                }
            }
        }

        val nowMs = System.currentTimeMillis()
        val shouldReopenVault = (pendingOpenVaultAfterBiometric && (nowMs - pendingOpenVaultTimestampMs <= 60_000L)) ||
            (nowMs <= vaultReopenGuardUntilMs)
        if (!restarting && !shouldReopenVault) {
            clearTransientInlineState()
        }
        if (shouldReopenVault) {
            pendingOpenVaultAfterBiometric = false
            vaultReopenGuardUntilMs = nowMs + 1_500L
            VaultLockManager.refreshState(applicationContext)
            vaultLock = VaultLockManager.state.value
            if (vaultLock.isVaultUnlocked) {
                serviceScope.launch(Dispatchers.IO) {
                    runCatching { PasswordVaultRepository.loadIfUnlocked(applicationContext) }
                    runCatching { PrivateClipboardRepository.loadEncryptedIfUnlocked(applicationContext, 0) }
                }
            }
            panelMode = PanelMode.PASSWORDS
        }
        if (inputFieldMode != InputFieldMode.PASSWORD) {
            captureRecentClipboard(fromListener = false)
        }
        serviceScope.launch {
            runCatching { prefsRepo.currentSettings() }.onSuccess { latest ->
                if (latest != settings) {
                    settings = latest
                    activeTheme = resolveEffectiveTheme(latest)
                    rebuildKeyboardUi()
                }
            }
        }
        isKeyboardVisible = true
        activeTheme = resolveEffectiveTheme(settings)
        rebuildKeyboardUi()
        updateTiltSensorRegistration(active = true)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (!settings.translatorEnabled || panelMode != PanelMode.NONE || inputFieldMode == InputFieldMode.PASSWORD) {
            if (selectedTextTranslation != null) {
                selectedTextTranslation = null
                lastSelectedTextQuery = ""
        lastAutoReplace = null
                buildToolbar()
            }
            return
        }
        if (newSelStart != newSelEnd) {
            val sel = runCatching {
                currentInputConnection?.getSelectedText(0)?.toString()?.trim().orEmpty()
            }.getOrDefault("")
            if (sel.isNotEmpty() && sel.length <= 60) {
                if (sel != lastSelectedTextQuery) {
                    lastSelectedTextQuery = sel
                    val tr = OfflineTranslatorEngine.translate(applicationContext, sel)
                    if (tr != selectedTextTranslation) {
                        selectedTextTranslation = tr
                        buildToolbar()
                    }
                }
            } else if (selectedTextTranslation != null) {
                selectedTextTranslation = null
                lastSelectedTextQuery = ""
                buildToolbar()
            }
        } else if (selectedTextTranslation != null || lastSelectedTextQuery.isNotEmpty()) {
            selectedTextTranslation = null
            lastSelectedTextQuery = ""
            buildToolbar()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        isKeyboardVisible = false
        glowOverlayView?.clearRipples()
        updateTiltSensorRegistration(active = false)
        dismissPopups()
        val nowMs = System.currentTimeMillis()
        val keepingVaultForBiometric = (pendingOpenVaultAfterBiometric && (nowMs - pendingOpenVaultTimestampMs <= 60_000L)) ||
            (nowMs <= vaultReopenGuardUntilMs)
        if (!keepingVaultForBiometric) {
            clearTransientInlineState()
        }
        serviceScope.launch(Dispatchers.IO) {
            OfflineSuggestionEngine.flushPendingLearning(applicationContext)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_MODERATE) {
            PlushFurCache.clearKeyCache()
            stickerThumbCache.evictAll()
            pieceBitmapCache.evictAll()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isKeyboardVisible = false
        updateTiltSensorRegistration(active = false)
        mainHandler.removeCallbacks(clipExpiryRunnable)
        runCatching { clipboardManager?.removePrimaryClipChangedListener(clipChangedListener) }
        runCatching { soundPool?.release() }
        soundPool = null
        customSoundIds.clear()
        packSpaceSoundIds.clear()
        packBackspaceSoundIds.clear()
        packEnterSoundIds.clear()
        loadedSoundIds.clear()
        activeLoadedSoundStyleId = null
        lastSoundStreamId = 0
        customBgLoadGen++
        pieceBitmapCache.evictAll()
        stickerThumbCache.evictAll()
        cachedCustomBgBitmap = null
        cachedCustomBgLastMod = -1L
        cachedCustomBgBlurLevel = -1
        dismissPopups()
        clearTransientInlineState()
        serviceScope.cancel()
    }

    private fun captureRecentClipboard(fromListener: Boolean) {
        if (inputFieldMode == InputFieldMode.PASSWORD) return
        val clip = runCatching { clipboardManager?.primaryClip }.getOrNull() ?: return
        if (clip.itemCount <= 0) return
        val text = runCatching { clip.getItemAt(0).coerceToText(this)?.toString()?.trim() }.getOrNull()
        if (text.isNullOrBlank()) return
        val sig = "${text.length}:${text.hashCode()}"
        if (sig == lastSeenClipSignature) return
        lastSeenClipSignature = sig
        // عند فتح الكيبورد أو إعادة تشغيله لا نعرض شريط الترجمة تلقائياً لنصوص منسوخة قديماً في حافظة النظام
        if (!fromListener) {
            val isFreshCopy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ts = runCatching { clip.description?.timestamp ?: 0L }.getOrDefault(0L)
                ts > 0L && (System.currentTimeMillis() - ts) in 0L..45_000L
            } else {
                false
            }
            if (!isFreshCopy) return
        }
        recentCopiedText = text
        recentTranslation = if (settings.translatorEnabled && text.length <= 160) {
            OfflineTranslatorEngine.translate(applicationContext, text)
        } else {
            null
        }
        recentCopiedAtMs = System.currentTimeMillis()
        recentClipDismissed = false
        if (KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
            serviceScope.launch(Dispatchers.IO) {
                PrivateClipboardRepository.savePlainClip(applicationContext, text, settings.optionalClipboardAutoDeleteMinutes)
            }
        }
        mainHandler.removeCallbacks(clipExpiryRunnable)
        mainHandler.postDelayed(clipExpiryRunnable, clipBannerTimeoutMs)
        if (fromListener) {
            mainHandler.post { buildToolbar() }
        }
    }

    private fun hasActiveRecentClip(): Boolean {
        val text = recentCopiedText ?: return false
        if (text.isBlank() || recentClipDismissed) return false
        if (inputFieldMode == InputFieldMode.PASSWORD) return false
        return (System.currentTimeMillis() - recentCopiedAtMs) < clipBannerTimeoutMs
    }

    private fun detectInputFieldMode(info: EditorInfo?): InputFieldMode {
        isNumericPassword = false
        val inputType = info?.inputType ?: return InputFieldMode.TEXT
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (klass) {
            InputType.TYPE_CLASS_PHONE -> InputFieldMode.PHONE
            InputType.TYPE_CLASS_DATETIME -> InputFieldMode.NUMBER
            InputType.TYPE_CLASS_NUMBER -> {
                if (variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
                    isNumericPassword = true
                    InputFieldMode.PASSWORD
                } else {
                    InputFieldMode.NUMBER
                }
            }

            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD -> InputFieldMode.PASSWORD

                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> InputFieldMode.EMAIL

                InputType.TYPE_TEXT_VARIATION_URI -> InputFieldMode.URI
                else -> InputFieldMode.TEXT
            }

            else -> InputFieldMode.TEXT
        }
    }

    private fun clearTransientInlineState() {
        decryptCountdownJob?.cancel()
        decryptCountdownJob = null
        decryptSecondsLeft = 0
        decryptedPreviewText = null
        inlineStatusMessage = null
        zeroStringBuilder(inlineInputBuffer)
        zeroStringBuilder(inlinePinBuffer)
        isSearchingVault = false
        isTypingCryptoDraft = false
        translatorCursorWord = null
        selectedTextTranslation = null
        lastSelectedTextQuery = ""
        viewingClip = null
        viewingClipEncryptedTab = false
        inlineCursorPos = 0
        activeInlineEditorView = null
        editingPasswordEntry = null
        editingPasswordField = 0
        zeroStringBuilder(pwEditTitle)
        zeroStringBuilder(pwEditUser)
        zeroStringBuilder(pwEditPass)
        clipboardToastMsg = null
        dismissLeftMenu()
        panelMode = PanelMode.NONE
    }

    private fun zeroStringBuilder(sb: StringBuilder) {
        for (i in 0 until sb.length) sb.setCharAt(i, '\u0000')
        sb.setLength(0)
    }

    private fun updateNavigationBarTheme() {
        val win = window?.window ?: return
        @Suppress("DEPRECATION")
        win.navigationBarColor = activeTheme.boardBgArgb
        WindowInsetsControllerCompat(win, win.decorView).isAppearanceLightNavigationBars = !activeTheme.isDark
    }

    private fun resolveEffectiveTheme(s: KeyboardSettings = settings): KeyboardThemeSpec {
        val base = KeyboardThemes.resolve(s.themeId, s.customAccentHex)
        return when {
            s.stealthPrivacyMode -> KeyboardThemes.applyStealthPrivacy(base)
            arabicStyleMode == ArabicStyleMode.MUSNAD && currentLanguage == KeyboardLanguage.ARABIC ->
                KeyboardThemes.applyMusnadMood(base)
            else -> base
        }
    }

    private fun updateTiltSensorRegistration(active: Boolean) {
        val sm = sensorManager ?: return
        val sensor = tiltSensor ?: return
        val shouldRun = active &&
            settings.gyroLightingEnabled &&
            !settings.stealthPrivacyMode
        glowOverlayView?.configureTilt(
            enabled = shouldRun,
            accentArgb = activeTheme.accentArgb,
            isDark = activeTheme.isDark,
            intensityLevel = if (settings.stealthPrivacyMode) 0 else settings.glowIntensityLevel,
            illuminated = settings.illuminatedKeyboardMode && !settings.stealthPrivacyMode
        )
        glowOverlayView?.configureDecor(if (settings.stealthPrivacyMode) "none" else studioProState.floatingDecorId)
        if (shouldRun && !tiltSensorRegistered) {
            runCatching {
                sm.registerListener(tiltSensorListener, sensor, SensorManager.SENSOR_DELAY_GAME)
                tiltSensorRegistered = true
            }
        } else if (!shouldRun && tiltSensorRegistered) {
            runCatching { sm.unregisterListener(tiltSensorListener) }
            tiltSensorRegistered = false
        }
    }

    private fun resolveBoardBackgroundDrawable(): Drawable? {
        if (settings.stealthPrivacyMode) return null
        val isPlushFinish = KeyMaterialFinish.fromId(settings.keyMaterialFinishId) == KeyMaterialFinish.PLUSH_FUR
        if (settings.boardBackgroundId == "plush_night" || (isPlushFinish && settings.boardBackgroundId == "theme")) {
            return PlushFurBoardDrawable(resources.displayMetrics.density)
        }
        return when (settings.boardBackgroundId) {
            "aurora_neon" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0x09, 0x12, 0x24), Color.rgb(0x11, 0x35, 0x4E), Color.rgb(0x1D, 0x11, 0x3B))
            )
            "midnight_gold" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0x0D, 0x0B, 0x08), Color.rgb(0x28, 0x1F, 0x0E), Color.rgb(0x12, 0x0F, 0x0A))
            )
            "cyber_purple" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0x13, 0x07, 0x26), Color.rgb(0x2C, 0x0E, 0x4E), Color.rgb(0x0B, 0x1D, 0x3A))
            )
            "emerald_matrix" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0x04, 0x17, 0x12), Color.rgb(0x09, 0x38, 0x29), Color.rgb(0x05, 0x1B, 0x1A))
            )
            "sunset_amber" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0x22, 0x0E, 0x14), Color.rgb(0x45, 0x1C, 0x14), Color.rgb(0x1A, 0x10, 0x24))
            )
            "custom_image" -> {
                val file = KeyboardPreferencesRepository.customBackgroundFile(this)
                if (file.exists()) {
                    val lastMod = file.lastModified()
                    val reqBlur = studioProState.bgBlurLevel.coerceIn(0, 4)
                    if (cachedCustomBgBitmap == null || cachedCustomBgBitmap?.isRecycled == true || cachedCustomBgLastMod != lastMod || cachedCustomBgBlurLevel != reqBlur) {
                        val gen = ++customBgLoadGen
                        serviceScope.launch(Dispatchers.IO) {
                            val loaded = runCatching {
                                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeFile(file.absolutePath, bounds)
                                var sample = 1
                                while (bounds.outWidth / (sample * 2) >= 1280 || bounds.outHeight / (sample * 2) >= 1280) {
                                    sample *= 2
                                }
                                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                                val raw = BitmapFactory.decodeFile(file.absolutePath, opts)
                                if (raw != null && reqBlur > 0) {
                                    PerKeyStyleRepository.applyFastBlur(raw, reqBlur).also { if (it !== raw) raw.recycle() }
                                } else raw
                            }.getOrNull()
                            if (loaded != null) {
                                withContext(Dispatchers.Main) {
                                    if (gen == customBgLoadGen) {
                                        cachedCustomBgBitmap = loaded
                                        cachedCustomBgLastMod = lastMod
                                        cachedCustomBgBlurLevel = reqBlur
                                        if (settings.boardBackgroundId == "custom_image" && !settings.stealthPrivacyMode) {
                                            rootContainer?.background = resolveBoardBackgroundDrawable()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    cachedCustomBgBitmap?.let { bmp ->
                        val dimAlpha = ((studioProState.bgDimPercent.coerceIn(0, 85) / 100f) * 255f).toInt()
                        val scrimColor = Color.argb(dimAlpha, 0, 0, 0)
                        object : Drawable() {
                            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
                            private val scrimPaint = android.graphics.Paint().apply { color = scrimColor }
                            private val srcRect = android.graphics.Rect()

                            override fun getIntrinsicWidth(): Int = -1
                            override fun getIntrinsicHeight(): Int = -1
                            override fun getMinimumWidth(): Int = 0
                            override fun getMinimumHeight(): Int = 0

                            override fun draw(canvas: android.graphics.Canvas) {
                                if (bmp.isRecycled) return
                                val dst = bounds
                                val dstW = dst.width()
                                val dstH = dst.height()
                                if (dstW <= 0 || dstH <= 0) return

                                val bw = bmp.width
                                val bh = bmp.height
                                if (bw <= 0 || bh <= 0) return

                                val dstAspect = dstW.toFloat() / dstH.toFloat()
                                val bmpAspect = bw.toFloat() / bh.toFloat()
                                if (bmpAspect > dstAspect) {
                                    val cropW = (bh * dstAspect).toInt().coerceIn(1, bw)
                                    val left = (bw - cropW) / 2
                                    srcRect.set(left, 0, left + cropW, bh)
                                } else {
                                    val cropH = (bw / dstAspect).toInt().coerceIn(1, bh)
                                    val top = (bh - cropH) / 2
                                    srcRect.set(0, top, bw, top + cropH)
                                }
                                canvas.drawBitmap(bmp, srcRect, dst, paint)
                                canvas.drawRect(dst, scrimPaint)
                            }

                            override fun setAlpha(alpha: Int) { paint.alpha = alpha }
                            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
                            @Deprecated("Deprecated in Java")
                            override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
                        }
                    }
                } else null
            }
            else -> null
        }
    }

    private fun rebuildKeyboardUi() {
        activeTheme = resolveEffectiveTheme(settings)
        val root = rootContainer ?: return
        val customBoardBg = resolveBoardBackgroundDrawable()
        if (customBoardBg != null) {
            root.background = customBoardBg
        } else {
            root.setBackgroundColor(activeTheme.boardBgArgb)
        }
        glowOverlayView?.configureTilt(
            enabled = isKeyboardVisible && settings.gyroLightingEnabled && !settings.stealthPrivacyMode,
            accentArgb = activeTheme.accentArgb,
            isDark = activeTheme.isDark,
            intensityLevel = if (settings.stealthPrivacyMode) 0 else settings.glowIntensityLevel,
            illuminated = settings.illuminatedKeyboardMode && !settings.stealthPrivacyMode
        )
        glowOverlayView?.configureDecor(if (settings.stealthPrivacyMode) "none" else studioProState.floatingDecorId)
        updateNavigationBarTheme()
        buildToolbar()
        buildInlinePanel()
        buildKeyRows()
        updateSuggestionStrip()
    }

    private fun buildToolbar() {
        val toolbar = toolbarContainer ?: return
        toolbar.removeAllViews()
        val isPlushBoard = !settings.stealthPrivacyMode && (
            settings.boardBackgroundId == "plush_night" ||
            KeyMaterialFinish.fromId(settings.keyMaterialFinishId) == KeyMaterialFinish.PLUSH_FUR
        )
        val hasCustomBg = settings.boardBackgroundId != "theme" && !settings.stealthPrivacyMode
        val customTbBg = if (!settings.stealthPrivacyMode) PerKeyStyleRepository.parseColorOrNull(studioProState.customToolbarBgHex) else null
        if (customTbBg != null) {
            toolbar.setBackgroundColor(customTbBg)
        } else if (isPlushBoard) {
            toolbar.setBackgroundColor(Color.TRANSPARENT)
        } else if (hasCustomBg) {
            toolbar.setBackgroundColor(
                Color.argb(
                    155,
                    Color.red(activeTheme.toolbarBgArgb),
                    Color.green(activeTheme.toolbarBgArgb),
                    Color.blue(activeTheme.toolbarBgArgb)
                )
            )
        } else {
            toolbar.setBackgroundColor(activeTheme.toolbarBgArgb)
        }

        toolbar.visibility = View.VISIBLE

        // وضع الترجمة الفورية الحصري عند نسخ كلمة: يُخفي بقية الأزرار مؤقتاً لعرض الكلمة وترجمتها كاملة بدون قصّ
        val activeTr = if (panelMode == PanelMode.NONE && settings.translatorEnabled) {
            selectedTextTranslation ?: if (hasActiveRecentClip()) recentTranslation else null
        } else {
            null
        }
        if (activeTr != null) {
            val bannerCard = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = roundedRect(activeTheme.keyBgArgb, dp(11).toFloat(), activeTheme.accentArgb)
                setPadding(dp(10), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener {
                    performKeyHaptic(it)
                    currentInputConnection?.commitText(activeTr.target, 1)
                    selectedTextTranslation = null
                    lastSelectedTextQuery = ""
                    recentClipDismissed = true
                    recentCopiedText = null
                    recentTranslation = null
                    mainHandler.removeCallbacks(clipExpiryRunnable)
                    buildToolbar()
                }
            }

            val srcLine = TextView(this).apply {
                text = "${activeTr.source}  •  ${activeTr.direction}"
                setTextColor(activeTheme.secondaryTextArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = resolveActiveTypeface()
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val tgtLine = TextView(this).apply {
                text = activeTr.target
                setTextColor(activeTheme.accentArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                setTypeface(resolveActiveTypeface(), Typeface.BOLD)
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            }
            textCol.addView(srcLine)
            textCol.addView(tgtLine)
            bannerCard.addView(textCol)

            val insertBtn = createToolbarChip("إدراج", highlighted = true) {
                performKeyHaptic(it)
                currentInputConnection?.commitText(activeTr.target, 1)
                selectedTextTranslation = null
                lastSelectedTextQuery = ""
                recentClipDismissed = true
                recentCopiedText = null
                recentTranslation = null
                mainHandler.removeCallbacks(clipExpiryRunnable)
                buildToolbar()
            }
            val dismissBtn = createToolbarChip("✕", highlighted = false) {
                performKeyHaptic(it)
                selectedTextTranslation = null
                recentClipDismissed = true
                recentCopiedText = null
                recentTranslation = null
                mainHandler.removeCallbacks(clipExpiryRunnable)
                buildToolbar()
            }
            bannerCard.addView(insertBtn)
            bannerCard.addView(dismissBtn)
            toolbar.addView(bannerCard)
            return
        }

        val mathRes = inlineMathResult
        if (mathRes != null && panelMode == PanelMode.NONE) {
            val backBtn = TextView(this).apply {
                text = "≡"
                setTextColor(activeTheme.accentArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(2), dp(10), dp(2))
                setOnClickListener {
                    inlineMathResult = null
                    buildToolbar()
                }
            }
            val mathChip = createToolbarChip("🧮 = $mathRes", highlighted = true) {
                performKeyHaptic(it)
                playKeyClickSound(KeyAction.SPACE)
                currentInputConnection?.commitText(mathRes, 1)
                inlineMathResult = null
                updateSuggestionStrip()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(dp(4), dp(2), dp(4), dp(2))
                }
            }
            toolbar.addView(backBtn)
            toolbar.addView(mathChip)
            return
        }

        val noticeText = inlineSuggestionNotice
        if (noticeText != null && (panelMode == PanelMode.NONE || panelMode == PanelMode.TRANSLATOR)) {
            val noticeTv = TextView(this).apply {
                text = noticeText
                typeface = resolveActiveTypeface()
                setTextColor(activeTheme.accentArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener {
                    inlineSuggestionNotice = null
                    suggestionNoticeJob?.cancel()
                    buildToolbar()
                }
            }
            toolbar.addView(noticeTv)
            return
        }

        val showInlineSuggestions = settings.suggestionsEnabled &&
            (panelMode == PanelMode.NONE || panelMode == PanelMode.TRANSLATOR) &&
            inputFieldMode == InputFieldMode.TEXT &&
            isStandardArabicSuggestionsAllowed() &&
            currentSuggestions.isNotEmpty() &&
            !showToolbarOverride

        if (showInlineSuggestions) {
            val backToTools = TextView(this).apply {
                text = "≡"
                setTextColor(activeTheme.accentArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(2), dp(10), dp(2))
                setOnClickListener {
                    performKeyHaptic(it)
                    showToolbarOverride = true
                    buildToolbar()
                }
            }
            toolbar.addView(backToTools)

            val typedPrefix = currentSuggestionPrefix
            val showLiteralChip = typedPrefix.length >= 2 &&
                currentSuggestions.none { it == typedPrefix }

            if (showLiteralChip) {
                val literalTv = TextView(this).apply {
                    text = "«$typedPrefix»"
                    typeface = resolveActiveTypeface()
                    setTextColor(activeTheme.secondaryTextArgb)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(10), 0, dp(10), 0)
                    maxWidth = dp(96)
                    setBackgroundColor(Color.TRANSPARENT)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setOnClickListener {
                        performKeyHaptic(it)
                        playKeyClickSound(KeyAction.SPACE)
                        sessionProtectedWords.add(typedPrefix)
                        if (panelMode == PanelMode.TRANSLATOR) {
                            inlineInputBuffer.append(" ")
                            buildInlinePanel()
                        } else {
                            val ic = currentInputConnection ?: return@setOnClickListener
                            ic.commitText(" ", 1)
                        }
                        serviceScope.launch(Dispatchers.IO) {
                            OfflineSuggestionEngine.acceptUserWord(applicationContext, typedPrefix)
                        }
                        updateSuggestionStrip()
                    }
                }
                toolbar.addView(literalTv)
                val sep = View(this).apply {
                    setBackgroundColor(activeTheme.keyBorderArgb)
                    layoutParams = LinearLayout.LayoutParams(dp(1), dp(18)).apply {
                        gravity = Gravity.CENTER_VERTICAL
                    }
                }
                toolbar.addView(sep)
            }

            val hScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                isFillViewport = true
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            val stripRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            val useWeighted = currentSuggestions.size <= 3
            currentSuggestions.forEachIndexed { idx, word ->
                val isEmoji = OfflineSuggestionEngine.isEmojiChip(word)
                if (idx > 0) {
                    val divider = View(this).apply {
                        setBackgroundColor(activeTheme.keyBorderArgb)
                        layoutParams = LinearLayout.LayoutParams(dp(1), dp(18)).apply {
                            gravity = Gravity.CENTER_VERTICAL
                        }
                    }
                    stripRow.addView(divider)
                }
                val tv = TextView(this).apply {
                    text = word
                    typeface = resolveActiveTypeface()
                    setTextColor(if (idx == 0 && !isEmoji) activeTheme.accentArgb else activeTheme.keyTextArgb)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isEmoji) 17f else 14f)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    isClickable = true
                    isLongClickable = !isEmoji
                    setPadding(dp(if (isEmoji) 12 else 14), 0, dp(if (isEmoji) 12 else 14), 0)
                    setBackgroundColor(Color.TRANSPARENT)
                    layoutParams = if (useWeighted) {
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, if (isEmoji) 0.65f else 1f)
                    } else {
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    }
                    setOnClickListener {
                        performKeyHaptic(it)
                        playKeyClickSound(KeyAction.SPACE)
                        if (panelMode == PanelMode.TRANSLATOR) {
                            if (isEmoji) {
                                inlineInputBuffer.append(" $word ")
                            } else {
                                val prefLen = currentSuggestionPrefix.length
                                if (prefLen > 0 && inlineInputBuffer.length >= prefLen) {
                                    inlineInputBuffer.delete(inlineInputBuffer.length - prefLen, inlineInputBuffer.length)
                                }
                                inlineInputBuffer.append("$word ")
                            }
                            buildInlinePanel()
                        } else {
                            val ic = currentInputConnection ?: return@setOnClickListener
                            val beforeText = ic.getTextBeforeCursor(44, 0)?.toString().orEmpty()
                            if (isEmoji) {
                                val lead = if (beforeText.isNotEmpty() && !beforeText.last().isWhitespace()) " " else ""
                                ic.commitText("$lead$word ", 1)
                            } else {
                                if (currentSuggestionPrefix.isNotEmpty()) {
                                    ic.deleteSurroundingText(currentSuggestionPrefix.length, 0)
                                }
                                ic.commitText("$word ", 1)
                                // تعلّم فوري عند قبول الاقتراح لتحسين الترتيب الشخصي
                                val prevTokens = beforeText.trim().split(Regex("\\s+")).filter { t -> t.isNotEmpty() }
                                val shift = if (currentSuggestionPrefix.isNotEmpty()) 1 else 0
                                val p1 = prevTokens.getOrNull(prevTokens.size - 1 - shift)
                                val p2 = prevTokens.getOrNull(prevTokens.size - 2 - shift)
                                serviceScope.launch(Dispatchers.IO) {
                                    OfflineSuggestionEngine.learnCommittedWord(applicationContext, word, p1, p2)
                                }
                            }
                        }
                        updateSuggestionStrip()
                    }
                    if (!isEmoji) {
                        setOnLongClickListener {
                            performKeyHaptic(it)
                            currentSuggestions = currentSuggestions.filterNot { item -> item == word }
                            OfflineSuggestionEngine.forgetWord(applicationContext, word)
                            inlineSuggestionNotice = "🗑 تم حذف «$word» من الاقتراحات نهائياً"
                            buildToolbar()
                            suggestionNoticeJob?.cancel()
                            suggestionNoticeJob = serviceScope.launch {
                                delay(2000L)
                                inlineSuggestionNotice = null
                                updateSuggestionStrip()
                                buildToolbar()
                            }
                            true
                        }
                    }
                }
                stripRow.addView(tv)
            }
            hScroll.addView(stripRow)
            toolbar.addView(hScroll)
            return
        }

        val isSecurityOpen = panelMode == PanelMode.PASSWORDS ||
            panelMode == PanelMode.CRYPTO_TOOL ||
            panelMode == PanelMode.CRYPTO_SET_RAM_KEY

        // إذا كان هناك نص منسوخ حديثاً (غير مترجم) نعرض شريط اللصق بجانب أيقونة الحافظة الموحدة
        if (hasActiveRecentClip() && panelMode == PanelMode.NONE) {
            val clipVal = recentCopiedText.orEmpty()
            val preview = clipVal.replace("\\s+".toRegex(), " ").take(24) + if (clipVal.length > 24) "…" else ""
            toolbar.addView(
                createIconToolbarChip(R.drawable.ic_kb_clipboard, null, false) {
                    performKeyHaptic(it)
                    clearTransientInlineState()
                    if (KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
                        PrivateClipboardRepository.refreshAll(applicationContext, settings.optionalClipboardAutoDeleteMinutes)
                    }
                    panelMode = PanelMode.CLIPBOARD_PLAIN
                    rebuildKeyboardUi()
                }
            )
            val pasteChip = createToolbarChip(label = preview, highlighted = true) {
                performKeyHaptic(it)
                currentInputConnection?.commitText(clipVal, 1)
                recentClipDismissed = true
                recentCopiedText = null
                recentTranslation = null
                mainHandler.removeCallbacks(clipExpiryRunnable)
                buildToolbar()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(4), dp(2), dp(2), dp(2))
                }
            }
            val dismissClipBtn = createToolbarChip("✕", highlighted = false) {
                recentClipDismissed = true
                recentCopiedText = null
                recentTranslation = null
                mainHandler.removeCallbacks(clipExpiryRunnable)
                buildToolbar()
            }
            toolbar.addView(pasteChip)
            toolbar.addView(dismissClipBtn)
            return
        }

        // توزيع متوازن للأزرار الأربعة الموحدة بأيقونات خطية أحادية اللون (بدون فراغ مهدر في المنتصف)
        val clipBtn = createIconToolbarChip(
            iconRes = R.drawable.ic_kb_clipboard,
            label = null,
            highlighted = panelMode == PanelMode.CLIPBOARD_PLAIN,
            expandWeight = 1f
        ) {
            performKeyHaptic(it)
            if (panelMode == PanelMode.CLIPBOARD_PLAIN) {
                clearTransientInlineState()
                rebuildKeyboardUi()
            } else {
                clearTransientInlineState()
                clipboardDisplayLimit = 25
                panelMode = PanelMode.CLIPBOARD_PLAIN
                rebuildKeyboardUi()
                if (KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
                    val autoDelMins = settings.optionalClipboardAutoDeleteMinutes
                    serviceScope.launch(Dispatchers.IO) {
                        runCatching {
                            PrivateClipboardRepository.refreshAll(applicationContext, autoDelMins)
                        }
                    }
                }
            }
        }

        val themeBtn = createIconToolbarChip(
            iconRes = R.drawable.ic_kb_palette,
            label = null,
            highlighted = panelMode == PanelMode.THEMES_AND_SETTINGS,
            expandWeight = 1f
        ) {
            performKeyHaptic(it)
            if (panelMode == PanelMode.THEMES_AND_SETTINGS) {
                clearTransientInlineState()
            } else {
                clearTransientInlineState()
                panelMode = PanelMode.THEMES_AND_SETTINGS
            }
            rebuildKeyboardUi()
        }

        val translateBtn = createIconToolbarChip(
            iconRes = R.drawable.ic_kb_translate,
            label = null,
            highlighted = panelMode == PanelMode.TRANSLATOR,
            expandWeight = 1f
        ) {
            performKeyHaptic(it)
            if (panelMode == PanelMode.TRANSLATOR) {
                clearTransientInlineState()
            } else {
                val ic = currentInputConnection
                val selected = ic?.getSelectedText(0)?.toString()?.trim().orEmpty()
                var fromCursor: String? = null
                val initialQuery = if (selected.isNotEmpty() && selected.length <= 48) {
                    selected
                } else {
                    val before = ic?.getTextBeforeCursor(40, 0)?.toString().orEmpty()
                    val lastToken = before.trimEnd().substringAfterLast(' ').substringAfterLast('\n').trim()
                    if (lastToken.length in 2..36 && !lastToken.startsWith("DR2:", ignoreCase = true)) {
                        fromCursor = lastToken
                        lastToken
                    } else ""
                }
                clearTransientInlineState()
                panelMode = PanelMode.TRANSLATOR
                translatorCursorWord = fromCursor
                if (initialQuery.isNotEmpty()) {
                    inlineInputBuffer.append(initialQuery)
                }
            }
            rebuildKeyboardUi()
        }

        val vaultBtn = createIconToolbarChip(
            iconRes = R.drawable.ic_kb_shield_lock,
            label = if (decryptSecondsLeft > 0) "${decryptSecondsLeft}ث" else null,
            highlighted = isSecurityOpen,
            expandWeight = 1f
        ) { anchor ->
            performKeyHaptic(anchor)
            if (isSecurityOpen) {
                clearTransientInlineState()
                rebuildKeyboardUi()
            } else {
                showLeftQuickMenu(anchor)
            }
        }

        val isNumpadOpen = currentLayer == KeyboardLayer.NUMPAD
        val numpadBtn = createIconToolbarChip(
            iconRes = R.drawable.ic_kb_numpad,
            label = null,
            highlighted = isNumpadOpen,
            expandWeight = 1f
        ) {
            performKeyHaptic(it)
            playKeyClickSound(KeyAction.NUMPAD_TOGGLE)
            currentLayer = if (currentLayer == KeyboardLayer.NUMPAD) {
                KeyboardLayer.LETTERS
            } else {
                KeyboardLayer.NUMPAD
            }
            isShifted = false
            isCapsLocked = false
            if (currentLayer == KeyboardLayer.NUMPAD) {
                currentSuggestions = emptyList()
                currentSuggestionPrefix = ""
            }
            buildToolbar()
            buildKeyRows()
        }

        toolbar.addView(clipBtn)
        toolbar.addView(numpadBtn)
        toolbar.addView(themeBtn)
        toolbar.addView(translateBtn)
        toolbar.addView(vaultBtn)
    }

    private fun createIconToolbarChip(
        iconRes: Int,
        label: String?,
        highlighted: Boolean,
        expandWeight: Float = 0f,
        onClick: (View) -> Unit
    ): View {
        val isPlushToolbar = !settings.stealthPrivacyMode &&
            KeyMaterialFinish.fromId(settings.keyMaterialFinishId) == KeyMaterialFinish.PLUSH_FUR
        val customTbIcon = if (!settings.stealthPrivacyMode) PerKeyStyleRepository.parseColorOrNull(studioProState.customToolbarIconHex) else null
        val fgColor = when {
            customTbIcon != null -> customTbIcon
            isPlushToolbar -> Color.rgb(0x16, 0x17, 0x2E)
            highlighted -> activeTheme.accentArgb
            else -> activeTheme.keyTextArgb
        }
        val activeBg = Color.argb(
            38,
            Color.red(activeTheme.accentArgb),
            Color.green(activeTheme.accentArgb),
            Color.blue(activeTheme.accentArgb)
        )
        val plushPillBg = if (isPlushToolbar) {
            PlushFurKeyDrawable(
                fillArgb = if (highlighted) Color.rgb(0xC9, 0xB3, 0xFF) else Color.rgb(0xD2, 0xDB, 0xFF),
                isPressed = false,
                cornerRadiusPx = dp(18).toFloat(),
                density = resources.displayMetrics.density
            )
        } else null
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = when {
                plushPillBg != null -> plushPillBg
                highlighted -> roundedRect(activeBg, dp(8).toFloat(), Color.TRANSPARENT)
                else -> null
            }
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = if (expandWeight > 0f) {
                LinearLayout.LayoutParams(0, dp(34), expandWeight).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) }
            } else {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) }
            }
            val iconView = ImageView(this@SecureKeyboardService).apply {
                setImageResource(iconRes)
                setColorFilter(fgColor)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(if (label.isNullOrEmpty()) 19 else 17), dp(if (label.isNullOrEmpty()) 19 else 17))
            }
            addView(iconView)
            if (!label.isNullOrEmpty()) {
                val tv = TextView(this@SecureKeyboardService).apply {
                    text = label
                    setTextColor(fgColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setTypeface(resolveActiveTypeface(), Typeface.BOLD)
                    includeFontPadding = false
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(5) }
                }
                addView(tv)
            }
            setOnClickListener(onClick)
        }
    }

    private fun dismissLeftMenu() {
        runCatching { leftMenuPopup?.dismiss() }
        leftMenuPopup = null
    }

    private fun showLeftQuickMenu(anchor: View) {
        dismissLeftMenu()
        val menuBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = roundedRect(activeTheme.popupBgArgb, dp(12).toFloat(), activeTheme.accentArgb)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        val vaultItem = createToolbarChip("🔑 الخزنة", highlighted = panelMode == PanelMode.PASSWORDS) {
            dismissLeftMenu()
            clearTransientInlineState()
            VaultLockManager.refreshState(applicationContext)
            vaultLock = VaultLockManager.state.value
            PasswordVaultRepository.loadIfUnlocked(applicationContext)
            PrivateClipboardRepository.loadEncryptedIfUnlocked(applicationContext, 0)
            panelMode = PanelMode.PASSWORDS
            rebuildKeyboardUi()
            if (!vaultLock.isVaultUnlocked && vaultLock.hasPinConfigured && vaultLock.isBiometricAvailable) {
                pendingOpenVaultAfterBiometric = true
                pendingOpenVaultTimestampMs = System.currentTimeMillis()
                val intent = Intent(this, BiometricUnlockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { startActivity(intent) }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(155), dp(36)).apply { bottomMargin = dp(6) }
        }

        val cryptoItem = createToolbarChip(
            if (decryptSecondsLeft > 0) "🔐 فك تشفير (${decryptSecondsLeft}ث)" else "🔐 التشفير السريع",
            highlighted = panelMode == PanelMode.CRYPTO_TOOL
        ) {
            dismissLeftMenu()
            clearTransientInlineState()
            if (KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
                KeyVaultManager.refresh(applicationContext)
            }
            panelMode = PanelMode.CRYPTO_TOOL
            rebuildKeyboardUi()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(155), dp(36))
        }

        val stealthItem = createToolbarChip(
            if (settings.stealthPrivacyMode) "🕶 إيقاف التمويه البصري" else "🕶 وضع التمويه البصري",
            highlighted = settings.stealthPrivacyMode
        ) {
            dismissLeftMenu()
            serviceScope.launch { prefsRepo.updateStealthPrivacyMode(!settings.stealthPrivacyMode) }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(155), dp(36)).apply { topMargin = dp(6) }
        }

        menuBox.addView(vaultItem)
        menuBox.addView(cryptoItem)
        menuBox.addView(stealthItem)

        val popup = PopupWindow(
            menuBox,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            isClippingEnabled = true
        }
        runCatching { popup.showAsDropDown(anchor, 0, dp(4)) }
        leftMenuPopup = popup
    }

    private fun updateSecureWindowFlag() {
        val win = window?.window ?: return
        val isSensitive = panelMode == PanelMode.PASSWORDS ||
            panelMode == PanelMode.CRYPTO_TOOL ||
            panelMode == PanelMode.CRYPTO_SET_RAM_KEY
        if (settings.screenShieldEnabled && isSensitive) {
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            win.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun targetFullPanelHeightPx(): Int {
        val baseH = currentKeyHeightDp()
        val numRowH = if (settings.showNumberRow) (baseH * 0.76f).toInt() + 3 else 0
        val bottomH = (baseH * 0.84f).toInt().coerceAtLeast(36) + 3
        val totalDp = numRowH + (baseH + 3) * 3 + bottomH
        return dp(totalDp.coerceIn(220, 310))
    }

    private fun buildInlinePanel() {
        updateSecureWindowFlag()
        activeInlineEditorView = null
        val panel = panelContainer ?: return
        if (panelMode == PanelMode.THEMES_AND_SETTINGS) {
            themeSettingsScrollView?.let { themeSettingsScrollY = it.scrollY }
        }
        themeSettingsScrollView = null
        panel.removeAllViews()
        if (panelMode == PanelMode.NONE) {
            themeSettingsScrollY = 0
            panel.visibility = View.GONE
            keysWrapperContainer?.visibility = View.VISIBLE
            keysContainer?.visibility = View.VISIBLE
            return
        }

        val replaceKeysWithPanel = panelMode == PanelMode.EMOJI ||
            panelMode == PanelMode.THEMES_AND_SETTINGS ||
            (panelMode == PanelMode.CLIPBOARD_PLAIN && viewingClip == null) ||
            (panelMode == PanelMode.PASSWORDS && !isSearchingVault && viewingClip == null && editingPasswordEntry == null) ||
            (panelMode == PanelMode.CRYPTO_TOOL && !isTypingCryptoDraft)
        val keysVis = if (replaceKeysWithPanel) View.GONE else View.VISIBLE
        keysWrapperContainer?.visibility = keysVis
        keysContainer?.visibility = keysVis
        panel.visibility = View.VISIBLE
        panel.setPadding(dp(8), dp(6), dp(8), dp(6))
        panel.background = roundedRect(activeTheme.popupBgArgb, dp(12).toFloat(), activeTheme.accentArgb)
        val lp = (panel.layoutParams as? LinearLayout.LayoutParams)
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.height = if (replaceKeysWithPanel) targetFullPanelHeightPx() else ViewGroup.LayoutParams.WRAP_CONTENT
        lp.setMargins(dp(2), dp(4), dp(2), dp(4))
        panel.layoutParams = lp

        when (panelMode) {
            PanelMode.CLIPBOARD_PLAIN -> buildClipboardPanel(panel)
            PanelMode.PASSWORDS -> buildPasswordsPanel(panel)
            PanelMode.CRYPTO_TOOL -> buildCryptoToolPanel(panel)
            PanelMode.CRYPTO_SET_RAM_KEY -> buildSetRamKeyPanel(panel)
            PanelMode.EMOJI -> buildEmojiPanel(panel)
            PanelMode.THEMES_AND_SETTINGS -> buildThemeSettingsPanel(panel)
            PanelMode.TRANSLATOR -> buildTranslatorPanel(panel)
            PanelMode.NONE -> Unit
        }
    }

    private fun sendStickerViaCommitContent(item: StickerItem) {
        val ic = currentInputConnection
        val info = currentInputEditorInfo
        if (ic == null || info == null) {
            Toast.makeText(this, "افتح محادثة لإرسال الملصق", Toast.LENGTH_SHORT).show()
            return
        }
        val mimeTypes = EditorInfoCompat.getContentMimeTypes(info)
        fun acceptsMime(target: String): Boolean = mimeTypes.any {
            it.equals(target, ignoreCase = true) ||
                it.equals("image/*", ignoreCase = true) ||
                it.equals("*/*", ignoreCase = true)
        }

        val pkg = info.packageName.orEmpty()
        val isWhatsApp = pkg.startsWith("com.whatsapp", ignoreCase = true)
        val preferred = if (isWhatsApp) {
            if (item.animated) listOf("image/gif", "image/png", "image/webp")
            else listOf("image/png", "image/webp")
        } else {
            if (item.animated) listOf("image/webp", "image/gif", "image/png")
            else listOf("image/webp", "image/png")
        }

        val candidates = preferred.filter { acceptsMime(it) }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "هذا الحقل يقبل النصوص فقط — جرّب الإرسال في واتساب أو تيليجرام", Toast.LENGTH_SHORT).show()
            return
        }

        var delivered = false
        for (mime in candidates) {
            val file = StickerRepository.stickerFileForMime(applicationContext, item, mime) ?: continue
            val ok = runCatching {
                val uri = StickerRepository.stickerUriForFile(applicationContext, file)
                if (pkg.isNotBlank()) {
                    grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val desc = android.content.ClipDescription(item.label, arrayOf(mime))
                val contentInfo = InputContentInfoCompat(uri, desc, null)
                InputConnectionCompat.commitContent(
                    ic,
                    info,
                    contentInfo,
                    InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                    null
                )
            }.getOrDefault(false)
            if (ok) {
                delivered = true
                break
            }
        }
        if (!delivered) {
            Toast.makeText(this, "لم يقبل التطبيق استلام الملصق هنا", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildEmojiPanel(panel: LinearLayout) {
        val categories = listOf(
            "🕒" to (if (recentEmojis.isNotEmpty()) recentEmojis.toList() else listOf("😊", "😂", "❤️", "👍", "🙏", "🔥", "🎉", "🌹", "✨", "🤲", "😍", "🥰", "🫡", "💯")),
            "🎨" to emptyList(),
            "🩺" to listOf(
                "°C", "°F", "μg", "mg", "mL", "mmHg", "bpm",
                "SpO₂", "±", "≥", "≤", "≈", "≠", "↑",
                "↓", "→", "←", "↔", "♂", "♀", "α",
                "β", "γ", "Δ", "μ", "π", "∞", "√",
                "²", "³", "🩺", "💊", "💉", "🧬", "🫀",
                "🫁", "🧠", "🦴", "🩸", "🧪", "🔬", "🩹",
                "🏥", "❤️‍🩹", "⚕️", "📋", "🌡️", "🩻", "🧫"
            ),
            "😀" to listOf(
                "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃", "😉", "😊", "😇", "🥰",
                "😍", "🤩", "😘", "😗", "☺️", "😚", "😙", "🥲", "😋", "😛", "😜", "🤪", "😝", "🤑",
                "🤗", "🤭", "🫢", "🫣", "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑", "😶", "😏", "😒",
                "🙄", "😬", "😮‍💨", "🤥", "😌", "😔", "😪", "🤤", "😴", "😷", "🤒", "🤕", "🤢", "🤮",
                "🤧", "🥵", "🥶", "🥴", "😵", "🤯", "🤠", "🥳", "🥸", "😎", "🤓", "🧐", "😕", "🫤",
                "😟", "🙁", "☹️", "😮", "😯", "😲", "😳", "🥺", "🥹", "😦", "😧", "😨", "😰", "😥",
                "😢", "😭", "😱", "😖", "😣", "😞", "😓", "😩", "😫", "🥱", "😤", "😡", "😠", "🤬"
            ),
            "👍" to listOf(
                "👋", "🤚", "🖐️", "✋", "🖖", "🫱", "🫲", "🫳", "🫴", "👌", "🤌", "🤏", "✌️", "🤞",
                "🫰", "🤟", "🤘", "🤙", "👈", "👉", "👆", "🖕", "👇", "☝️", "🫵", "👍", "👎", "✊",
                "👊", "🤛", "🤜", "👏", "🙌", "🫶", "👐", "🤲", "🤝", "🙏", "✍️", "💅", "💪", "🦾",
                "👂", "👃", "🧠", "👀", "👁️", "👶", "👧", "🧒", "👦", "👩", "🧑", "👨", "👵", "👴",
                "🧕", "👳", "👮", "👷", "💂", "🕵️", "👩‍⚕️", "👨‍⚕️", "👩‍🎓", "👨‍🎓", "👩‍💻", "👨‍💻", "🧑‍🚀", "🏃"
            ),
            "❤️" to listOf(
                "❤️", "🩷", "🧡", "💛", "💚", "💙", "🩵", "💜", "🤎", "🖤", "🩶", "🤍", "💔", "❤️‍🔥",
                "❤️‍🩹", "❣️", "💕", "💞", "💓", "💗", "💖", "💘", "💝", "💟", "☮️", "☪️", "🕉️", "☸️",
                "✨", "⭐", "🌟", "💫", "⚡", "🔥", "💥", "💢", "💯", "✅", "☑️", "✔️", "❌", "❎",
                "➕", "➖", "➗", "✖️", "❗", "❓", "‼️", "⁉️", "⚠️", "🚫", "🔒", "🔓", "🔑", "🛡️"
            ),
            "🌿" to listOf(
                "🌹", "🥀", "🌺", "🌸", "🌼", "🌻", "💐", "🌷", "🪻", "🪷", "🌱", "🪴", "🌲", "🌳",
                "🌴", "🌵", "🌾", "🌿", "☘️", "🍀", "🍁", "🍂", "🍃", "☀️", "🌤️", "⛅", "🌥️", "☁️",
                "🌦️", "🌧️", "⛈️", "🌩️", "🌨️", "❄️", "🌬️", "💨", "🌈", "🌙", "🌛", "🌜", "🌕", "🌊",
                "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🦁", "🐯", "🐴", "🦄", "🐝", "🦋",
                "🦅", "🦉", "🕊️", "🐪", "🐫", "🐘", "🐬", "🐳", "🐢", "🦜", "🦢", "🦩", "🐇", "🦌"
            ),
            "☕" to listOf(
                "🍏", "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🫐", "🍈", "🍒", "🍑", "🥭",
                "🍍", "🥥", "🥝", "🍅", "🥑", "🍆", "🥦", "🥬", "🥒", "🌶️", "🌽", "🥕", "🧄", "🧅",
                "🥔", "🍞", "🥐", "🥖", "🫓", "🧀", "🥚", "🍳", "🥞", "🍗", "🍖", "🍔", "🍟", "🍕",
                "🥪", "🌮", "🌯", "🥙", "🧆", "🥗", "🍲", "🍛", "🍜", "🍝", "🍚", "🍰", "🎂", "🍪",
                "🍫", "🍯", "🥛", "☕", "🫖", "🍵", "🧃", "🥤", "🧋", "🧊", "🍽️", "🥄", "🍴"
            ),
            "⚽" to listOf(
                "⚽", "🏀", "🏈", "⚾", "🎾", "🏐", "🎱", "🏓", "🏸", "🥊", "🎯", "🎮", "🕹️", "🎲",
                "♟️", "🧩", "🎨", "🎬", "🎤", "🎧", "🎼", "🎹", "🎸", "🏆", "🥇", "🥈", "🥉", "🏅",
                "🎉", "🎊", "🎈", "🎁", "🎀", "🕌", "🕋", "🏠", "🏢", "🏥", "🏫", "🏛️", "✈️", "🚗",
                "🚕", "🚌", "🚆", "🚢", "🚀", "⌚", "📱", "💻", "⌨️", "🖥️", "🖨️", "📷", "📹", "🔋",
                "🔌", "💡", "🔦", "🕯️", "📚", "📖", "📝", "✏️", "✒️", "📌", "📍", "📎", "✂️", "🗂️"
            ),
            "🇾🇪" to listOf(
                "🇾🇪", "🇸🇦", "🇦🇪", "🇶🇦", "🇰🇼", "🇧🇭", "🇴🇲", "🇪🇬", "🇯🇴", "🇵🇸", "🇱🇧", "🇸🇾", "🇮🇶", "🇸🇩",
                "🇱🇾", "🇹🇳", "🇩🇿", "🇲🇦", "🇲🇷", "🇸🇴", "🇩🇯", "🇰🇲", "🇹🇷", "🇲🇾", "🇮🇩", "🇵🇰", "🇬🇧", "🇺🇸",
                "🇫🇷", "🇩🇪", "🇮🇹", "🇪🇸", "🇨🇦", "🇦🇺", "🇯🇵", "🇰🇷", "🇨🇳", "🇮🇳", "🇧🇷", "🇷🇺", "🏁", "🚩"
            ),
            "✦" to ArabicDecorators.decorativeSymbols
        )

        val headerBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val catScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val catRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        categories.forEachIndexed { idx, (icon, _) ->
            catRow.addView(
                createToolbarChip(icon, highlighted = selectedEmojiCategory == idx) {
                    performKeyHaptic(it)
                    selectedEmojiCategory = idx
                    buildInlinePanel()
                }
            )
        }
        catScroll.addView(catRow)

        val closeBtn = createToolbarChip("✕", highlighted = false) {
            clearTransientInlineState()
            rebuildKeyboardUi()
        }
        headerBar.addView(catScroll)
        headerBar.addView(closeBtn)
        panel.addView(headerBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { topMargin = dp(3) }
        }
        if (selectedEmojiCategory == 1) {
            val savedStickers = StickerRepository.refresh(applicationContext)
            val stkContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(4), dp(4), dp(4), dp(6))
            }
            val openStudioBtn = createToolbarChip("صناعة ملصق جديد (نص / صورة / متحرك) +", highlighted = true) {
                runCatching {
                    val intent = Intent(this, com.example.MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
            }
            stkContainer.addView(openStudioBtn)
            if (savedStickers.isEmpty()) {
                stkContainer.addView(
                    makePanelText(
                        "لا توجد ملصقات بعد — افتح بطاقة «الملصقات» في التطبيق لصنع ملصقاتك الثابتة والمتحركة.",
                        12f,
                        false,
                        activeTheme.secondaryTextArgb
                    ).apply { setPadding(dp(8), dp(16), dp(8), dp(16)) }
                )
            } else {
                savedStickers.chunked(4).forEach { chunk ->
                    val sRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(6) }
                    }
                    chunk.forEach { item ->
                        val card = FrameLayout(this).apply {
                            background = roundedRect(activeTheme.keyBgArgb, dp(10).toFloat(), activeTheme.keyBorderArgb)
                            setPadding(dp(4), dp(4), dp(4), dp(4))
                            layoutParams = LinearLayout.LayoutParams(0, dp(72), 1f).apply {
                                setMargins(dp(3), 0, dp(3), 0)
                            }
                            setOnClickListener {
                                performKeyHaptic(it)
                                sendStickerViaCommitContent(item)
                            }
                        }
                        val img = ImageView(this).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val f = StickerRepository.stickerFile(applicationContext, item)
                            val cacheKey = "${f.absolutePath}_${f.lastModified()}"
                            tag = cacheKey
                            val cached = stickerThumbCache.get(cacheKey)?.takeIf { !it.isRecycled }
                            if (cached != null) {
                                setImageBitmap(cached)
                            } else if (f.exists()) {
                                val targetImg = this
                                serviceScope.launch(Dispatchers.IO) {
                                    val bmp = runCatching {
                                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                        BitmapFactory.decodeFile(f.absolutePath, bounds)
                                        var sample = 1
                                        while (bounds.outWidth / (sample * 2) >= 144 && bounds.outHeight / (sample * 2) >= 144) {
                                            sample *= 2
                                        }
                                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                                        BitmapFactory.decodeFile(f.absolutePath, opts)
                                    }.getOrNull()
                                    if (bmp != null) {
                                        stickerThumbCache.put(cacheKey, bmp)
                                        withContext(Dispatchers.Main) {
                                            if (targetImg.tag == cacheKey && !bmp.isRecycled) {
                                                targetImg.setImageBitmap(bmp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        card.addView(img)
                        if (item.animated) {
                            val badge = TextView(this).apply {
                                text = "▶"
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                                setTextColor(Color.WHITE)
                                background = roundedRect(activeTheme.accentArgb, dp(6).toFloat(), Color.TRANSPARENT)
                                setPadding(dp(4), dp(1), dp(4), dp(1))
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    Gravity.TOP or Gravity.END
                                )
                            }
                            card.addView(badge)
                        }
                        sRow.addView(card)
                    }
                    repeat(4 - chunk.size) {
                        sRow.addView(View(this).apply {
                            layoutParams = LinearLayout.LayoutParams(0, dp(72), 1f)
                        })
                    }
                    stkContainer.addView(sRow)
                }
            }
            scroll.addView(stkContainer)
            panel.addView(scroll)
            return
        }
        val emojis = categories.getOrElse(selectedEmojiCategory) { categories[2] }.second
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val cols = 7
        emojis.chunked(cols).forEach { chunk ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            chunk.forEach { emo ->
                val cell = TextView(this).apply {
                    text = emo
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                    setPadding(dp(2), dp(6), dp(2), dp(6))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        performKeyHaptic(it)
                        commitCharacter(emo)
                        recentEmojis.remove(emo)
                        recentEmojis.addFirst(emo)
                        while (recentEmojis.size > 21) recentEmojis.removeLast()
                    }
                }
                row.addView(cell)
            }
            repeat(cols - chunk.size) {
                row.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
            }
            grid.addView(row)
        }
        scroll.addView(grid)
        panel.addView(scroll)
    }

    private fun makeMiniActionIcon(
        symbol: String,
        highlighted: Boolean,
        sizeDp: Int = 21,
        textSp: Float = 9.5f,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = symbol
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
            setTextColor(if (highlighted) activeTheme.onAccentArgb else activeTheme.keyTextArgb)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(0, 0, 0, 0)
            background = roundedRect(
                if (highlighted) activeTheme.accentArgb else activeTheme.actionKeyBgArgb,
                dp(5).toFloat(),
                if (highlighted) activeTheme.accentArgb else activeTheme.keyBorderArgb
            )
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply {
                marginStart = dp(2)
            }
            setOnClickListener {
                performKeyHaptic(it)
                onClick()
            }
        }
    }

    private fun makeCompactPill(
        label: String,
        highlighted: Boolean,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTypeface(resolveActiveTypeface(), if (highlighted) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(if (highlighted) activeTheme.onAccentArgb else activeTheme.keyTextArgb)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(7), dp(3), dp(7), dp(3))
            background = roundedRect(
                if (highlighted) activeTheme.accentArgb else activeTheme.actionKeyBgArgb,
                dp(6).toFloat(),
                if (highlighted) activeTheme.accentArgb else activeTheme.keyBorderArgb
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(22)
            ).apply { marginStart = dp(3) }
            setOnClickListener {
                performKeyHaptic(it)
                onClick()
            }
        }
    }

    private fun renderInlineEditorText(
        tv: TextView,
        buf: StringBuilder,
        cursor: Int,
        placeholder: String
    ) {
        val pos = cursor.coerceIn(0, buf.length)
        if (buf.isEmpty()) {
            val ssb = SpannableStringBuilder("│ $placeholder")
            ssb.setSpan(ForegroundColorSpan(activeTheme.accentArgb), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(StyleSpan(Typeface.BOLD), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(ForegroundColorSpan(activeTheme.secondaryTextArgb), 1, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            tv.text = ssb
            return
        }
        val ssb = SpannableStringBuilder()
        ssb.append(buf, 0, pos)
        val markerStart = ssb.length
        ssb.append("│")
        ssb.setSpan(ForegroundColorSpan(activeTheme.accentArgb), markerStart, markerStart + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        ssb.setSpan(StyleSpan(Typeface.BOLD), markerStart, markerStart + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        ssb.append(buf, pos, buf.length)
        tv.text = ssb
    }

    private fun buildInlineClipEditor(
        panel: LinearLayout,
        editingClip: ClipboardClip,
        isVaultClip: Boolean
    ) {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        header.addView(
            makePanelText(
                if (isVaultClip) "تعديل نص مقفل:" else "تعديل النص:",
                11f,
                true,
                activeTheme.popupTextArgb
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        header.addView(makeMiniActionIcon("◀", highlighted = false, sizeDp = 22, textSp = 9f) {
            if (inlineCursorPos < inlineInputBuffer.length) {
                inlineCursorPos++
                activeInlineEditorView?.let { renderInlineEditorText(it, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...") }
            }
        })
        header.addView(makeMiniActionIcon("▶", highlighted = false, sizeDp = 22, textSp = 9f) {
            if (inlineCursorPos > 0) {
                inlineCursorPos--
                activeInlineEditorView?.let { renderInlineEditorText(it, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...") }
            }
        })
        header.addView(makeMiniActionIcon("🧹", highlighted = false, sizeDp = 22, textSp = 9.5f) {
            zeroStringBuilder(inlineInputBuffer)
            inlineCursorPos = 0
            activeInlineEditorView?.let { renderInlineEditorText(it, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...") }
        })
        header.addView(makeCompactPill("✓ حفظ", highlighted = true) {
            val updated = inlineInputBuffer.toString().trim()
            if (updated.isNotEmpty()) {
                PrivateClipboardRepository.updateClipContent(
                    applicationContext,
                    editingClip.id,
                    updated,
                    isVaultClip
                )
                if (isVaultClip) {
                    encryptedClips = PrivateClipboardRepository.encryptedClips.value
                } else {
                    plainClips = PrivateClipboardRepository.plainClips.value
                }
            }
            viewingClip = null
            viewingClipEncryptedTab = false
            inlineCursorPos = 0
            activeInlineEditorView = null
            zeroStringBuilder(inlineInputBuffer)
            rebuildKeyboardUi()
        })
        header.addView(makeMiniActionIcon("✕", highlighted = false, sizeDp = 22, textSp = 10f) {
            viewingClip = null
            viewingClipEncryptedTab = false
            inlineCursorPos = 0
            activeInlineEditorView = null
            zeroStringBuilder(inlineInputBuffer)
            rebuildKeyboardUi()
        })
        panel.addView(header)

        val editorBox = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(88)
            ).apply { topMargin = dp(4) }
            background = roundedRect(activeTheme.keyBgArgb, dp(8).toFloat(), activeTheme.accentArgb)
        }
        val editorTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(activeTheme.keyTextArgb)
            typeface = resolveActiveTypeface()
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_UP) {
                    val tv = v as TextView
                    val lay = tv.layout
                    if (lay != null && inlineInputBuffer.isNotEmpty()) {
                        val x = (ev.x - tv.totalPaddingLeft + tv.scrollX).coerceAtLeast(0f)
                        val y = (ev.y - tv.totalPaddingTop + tv.scrollY).toInt().coerceAtLeast(0)
                        val line = lay.getLineForVertical(y)
                        val rawOffset = lay.getOffsetForHorizontal(line, x)
                        val adjusted = if (rawOffset > inlineCursorPos) rawOffset - 1 else rawOffset
                        inlineCursorPos = adjusted.coerceIn(0, inlineInputBuffer.length)
                        renderInlineEditorText(tv, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...")
                    }
                }
                true
            }
        }
        renderInlineEditorText(editorTv, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...")
        activeInlineEditorView = editorTv
        editorBox.addView(editorTv)
        panel.addView(editorBox)
        editorBox.post { editorBox.fullScroll(View.FOCUS_DOWN) }
    }

    private fun buildInlinePasswordEditor(panel: LinearLayout, entry: PasswordEntry) {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        header.addView(makePanelText("تعديل حساب في الخزنة:", 11f, true, activeTheme.popupTextArgb).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(makeCompactPill("✓ حفظ", highlighted = true) {
            val t = pwEditTitle.toString().trim()
            val u = pwEditUser.toString().trim()
            val pw = pwEditPass.toString()
            if (t.isNotEmpty() && pw.isNotEmpty()) {
                PasswordVaultRepository.saveEntry(applicationContext, t, u, pw, entry.id)
                savedPasswords = PasswordVaultRepository.entries.value
            }
            editingPasswordEntry = null
            zeroStringBuilder(pwEditTitle)
            zeroStringBuilder(pwEditUser)
            zeroStringBuilder(pwEditPass)
            rebuildKeyboardUi()
        })
        header.addView(makeMiniActionIcon("✕", highlighted = false, sizeDp = 22, textSp = 10f) {
            editingPasswordEntry = null
            zeroStringBuilder(pwEditTitle)
            zeroStringBuilder(pwEditUser)
            zeroStringBuilder(pwEditPass)
            rebuildKeyboardUi()
        })
        panel.addView(header)

        fun fieldRow(label: String, buf: StringBuilder, fieldIdx: Int): TextView {
            val selected = editingPasswordField == fieldIdx
            val display = if (selected) "$label: ${buf}│" else "$label: $buf"
            return TextView(this).apply {
                text = display
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(activeTheme.keyTextArgb)
                setTypeface(resolveActiveTypeface(), if (selected) Typeface.BOLD else Typeface.NORMAL)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                background = roundedRect(
                    activeTheme.keyBgArgb,
                    dp(7).toFloat(),
                    if (selected) activeTheme.accentArgb else activeTheme.keyBorderArgb
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
                setOnClickListener {
                    performKeyHaptic(it)
                    editingPasswordField = fieldIdx
                    buildInlinePanel()
                }
            }
        }

        panel.addView(fieldRow("الاسم", pwEditTitle, 0))
        panel.addView(fieldRow("المستخدم", pwEditUser, 1))
        panel.addView(fieldRow("كلمة المرور", pwEditPass, 2))
    }

    private fun buildClipboardPanel(panel: LinearLayout) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
            panel.addView(
                makePanelText(
                    "الحافظة الخاصة مقفلة حتى فتح قفل الجهاز.",
                    12f,
                    true,
                    activeTheme.popupTextArgb
                )
            )
            return
        }

        val editingClip = viewingClip
        if (editingClip != null) {
            buildInlineClipEditor(panel, editingClip, isVaultClip = false)
            return
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val titleText = clipboardToastMsg ?: "📋 الحافظة (${plainClips.size})"
        headerRow.addView(
            makePanelText(
                titleText,
                11f,
                true,
                if (clipboardToastMsg != null) activeTheme.accentArgb else activeTheme.popupTextArgb
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        headerRow.addView(makeMiniActionIcon("✕", highlighted = false, sizeDp = 22, textSp = 10f) {
            clearTransientInlineState()
            rebuildKeyboardUi()
        })
        panel.addView(headerRow)

        if (plainClips.isEmpty()) {
            val emptyBox = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(205)
                ).apply { topMargin = dp(4) }
            }
            val emptyText = makePanelText(
                "الحافظة فارغة — أي نص تنسخه سيظهر هنا تلقائياً",
                12f,
                false,
                activeTheme.secondaryTextArgb
            ).apply {
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            }
            emptyBox.addView(emptyText)
            panel.addView(emptyBox)
            return
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { topMargin = dp(4) }
        }
        val listCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val autoDeleteMins = settings.optionalClipboardAutoDeleteMinutes
        val nowMs = System.currentTimeMillis()

        val visibleClips = plainClips.take(clipboardDisplayLimit)
        visibleClips.forEach { clip ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = roundedRect(activeTheme.keyBgArgb, dp(7).toFloat(), activeTheme.keyBorderArgb)
                setPadding(dp(6), dp(3), dp(5), dp(3))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(3) }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(4)
                }
                setOnClickListener {
                    performKeyHaptic(it)
                    currentInputConnection?.commitText(clip.content, 1)
                    recentClipDismissed = true
                    recentCopiedText = null
                    recentTranslation = null
                    mainHandler.removeCallbacks(clipExpiryRunnable)
                    clearTransientInlineState()
                    rebuildKeyboardUi()
                }
            }

            val previewText = if (clip.content.length > 140) {
                clip.content.substring(0, 140).replace('\n', ' ').trimEnd() + "…"
            } else {
                clip.content.replace('\n', ' ')
            }
            val textView = TextView(this).apply {
                text = previewText
                setTextColor(activeTheme.keyTextArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = resolveActiveTypeface()
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            textCol.addView(textView)

            if (!clip.isPinned && autoDeleteMins > 0 && clip.createdAtMillis > 0L) {
                val expiresAt = clip.createdAtMillis + autoDeleteMins * 60_000L
                val remMins = ((expiresAt - nowMs) / 60_000L).coerceAtLeast(1L)
                val timerText = if (remMins >= 60L) "⏱ ${remMins / 60L}س" else "⏱ ${remMins}د"
                val metaView = TextView(this).apply {
                    text = timerText
                    setTextColor(activeTheme.secondaryTextArgb)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                    typeface = resolveActiveTypeface()
                }
                textCol.addView(metaView)
            }
            card.addView(textCol)

            val actionsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            actionsRow.addView(makeMiniActionIcon("✏️", highlighted = false) {
                clipboardToastMsg = null
                viewingClip = clip
                viewingClipEncryptedTab = false
                zeroStringBuilder(inlineInputBuffer)
                inlineInputBuffer.append(clip.content)
                inlineCursorPos = inlineInputBuffer.length
                rebuildKeyboardUi()
            })
            actionsRow.addView(makeMiniActionIcon("📌", highlighted = clip.isPinned) {
                clipboardToastMsg = null
                serviceScope.launch(Dispatchers.IO) {
                    runCatching { PrivateClipboardRepository.togglePin(applicationContext, clip.id, false) }
                    withContext(Dispatchers.Main) {
                        plainClips = PrivateClipboardRepository.plainClips.value
                        if (panelMode == PanelMode.CLIPBOARD_PLAIN) buildInlinePanel()
                    }
                }
            })
            actionsRow.addView(makeMiniActionIcon("🔒", highlighted = false) {
                serviceScope.launch(Dispatchers.IO) {
                    val moved = runCatching {
                        PrivateClipboardRepository.moveClipBetweenTabs(applicationContext, clip.id, false)
                    }.getOrDefault(false)
                    withContext(Dispatchers.Main) {
                        if (moved) {
                            if (settings.clearSystemClipboardAfterEncryptedSave) {
                                runCatching {
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                        clipboardManager?.clearPrimaryClip()
                                    } else {
                                        clipboardManager?.setPrimaryClip(android.content.ClipData.newPlainText("", ""))
                                    }
                                }
                            }
                            plainClips = PrivateClipboardRepository.plainClips.value
                            encryptedClips = PrivateClipboardRepository.encryptedClips.value
                            clipboardToastMsg = "تم نقل النص إلى الخزنة 🔒"
                        }
                        if (panelMode == PanelMode.CLIPBOARD_PLAIN) buildInlinePanel()
                    }
                }
            })
            actionsRow.addView(makeMiniActionIcon("🗑️", highlighted = false) {
                clipboardToastMsg = null
                serviceScope.launch(Dispatchers.IO) {
                    runCatching { PrivateClipboardRepository.deleteClip(applicationContext, clip.id, false) }
                    withContext(Dispatchers.Main) {
                        plainClips = PrivateClipboardRepository.plainClips.value
                        if (panelMode == PanelMode.CLIPBOARD_PLAIN) buildInlinePanel()
                    }
                }
            })
            card.addView(actionsRow)
            listCol.addView(card)
        }
        if (plainClips.size > visibleClips.size) {
            val remaining = plainClips.size - visibleClips.size
            val moreBtn = createToolbarChip("عرض المزيد (+$remaining)", highlighted = false) {
                performKeyHaptic(it)
                clipboardDisplayLimit += 25
                buildInlinePanel()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(32)
                ).apply { topMargin = dp(4) }
            }
            listCol.addView(moreBtn)
        }
        scroll.addView(listCol)
        panel.addView(scroll)
    }

    private fun buildPasswordsPanel(panel: LinearLayout) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
            panel.addView(
                makePanelText(
                    "الخزنة مقفلة في وضع التشغيل المباشر حتى فتح قفل الجهاز.",
                    12f,
                    true,
                    activeTheme.popupTextArgb
                )
            )
            return
        }

        if (!vaultLock.isVaultUnlocked) {
            buildVaultUnlockControls(panel, "الخزنة مقفلة — افتح بالبصمة أو رمز PIN:")
            return
        }

        val editingClip = viewingClip
        if (editingClip != null) {
            buildInlineClipEditor(panel, editingClip, isVaultClip = true)
            return
        }

        val editPw = editingPasswordEntry
        if (editPw != null) {
            buildInlinePasswordEditor(panel, editPw)
            return
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val searchHint = makePanelText(
            when {
                inlineInputBuffer.isNotEmpty() -> "بحث: $inlineInputBuffer"
                isSearchingVault -> "اكتب للبحث في الخزنة..."
                else -> "🔑 الخزنة"
            },
            11.5f,
            true,
            activeTheme.popupTextArgb
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerRow.addView(searchHint)
        headerRow.addView(makeMiniActionIcon("🔍", highlighted = isSearchingVault, sizeDp = 22, textSp = 10f) {
            isSearchingVault = !isSearchingVault
            if (!isSearchingVault) zeroStringBuilder(inlineInputBuffer)
            buildInlinePanel()
        })
        headerRow.addView(makeMiniActionIcon("🔒", highlighted = false, sizeDp = 22, textSp = 10f) {
            VaultLockManager.lockNow()
            isSearchingVault = false
            zeroStringBuilder(inlineInputBuffer)
            buildInlinePanel()
        })
        headerRow.addView(makeMiniActionIcon("✕", highlighted = false, sizeDp = 22, textSp = 10f) {
            clearTransientInlineState()
            rebuildKeyboardUi()
        })
        panel.addView(headerRow)

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        filterRow.addView(makeCompactPill("الكل (${savedPasswords.size + encryptedClips.size})", vaultSubTab == 0) {
            vaultSubTab = 0
            buildInlinePanel()
        })
        filterRow.addView(makeCompactPill("🔑 (${savedPasswords.size})", vaultSubTab == 1) {
            vaultSubTab = 1
            buildInlinePanel()
        })
        filterRow.addView(makeCompactPill("📝 مقفل (${encryptedClips.size})", vaultSubTab == 2) {
            vaultSubTab = 2
            buildInlinePanel()
        })
        panel.addView(filterRow)

        val q = inlineInputBuffer.toString().trim()
        val filteredPasswords = if (vaultSubTab == 2) emptyList() else PasswordVaultRepository.search(q)
        val filteredLocked = if (vaultSubTab == 1) emptyList() else {
            if (q.isEmpty()) encryptedClips else encryptedClips.filter { it.content.contains(q, ignoreCase = true) }
        }

        if (filteredPasswords.isEmpty() && filteredLocked.isEmpty()) {
            panel.addView(
                makePanelText(
                    when {
                        q.isNotEmpty() -> "لا توجد نتائج مطابقة للبحث."
                        vaultSubTab == 2 -> "لا توجد نصوص مقفلة — أي نص تقفله من الحافظة سينتقل إلى هنا."
                        vaultSubTab == 1 -> "لا توجد كلمات مرور محفوظة بعد."
                        else -> "الخزنة فارغة — أضف كلمات مرور أو اقفل نصوصاً من الحافظة."
                    },
                    11.5f,
                    false,
                    activeTheme.secondaryTextArgb
                ).apply { setPadding(dp(4), dp(12), dp(4), dp(8)) }
            )
            return
        }

        val scroll = ScrollView(this).apply {
            layoutParams = if (isSearchingVault) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)).apply { topMargin = dp(4) }
            } else {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(4) }
            }
        }
        val listCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        filteredPasswords.forEach { entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = roundedRect(activeTheme.keyBgArgb, dp(7).toFloat(), activeTheme.keyBorderArgb)
                setPadding(dp(6), dp(4), dp(5), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(3) }
            }

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(4)
                }
            }
            infoCol.addView(makePanelText("🔑 ${entry.title}", 11.5f, true, activeTheme.keyTextArgb))
            if (entry.username.isNotEmpty()) {
                infoCol.addView(makePanelText(entry.username, 9.5f, false, activeTheme.secondaryTextArgb))
            }
            row.addView(infoCol)

            if (entry.username.isNotEmpty()) {
                row.addView(makeMiniActionIcon("👤", highlighted = false) {
                    currentInputConnection?.commitText(entry.username, 1)
                })
            }
            row.addView(makeMiniActionIcon("🔑", highlighted = true) {
                currentInputConnection?.commitText(entry.password, 1)
            })
            row.addView(makeMiniActionIcon("✏️", highlighted = false) {
                editingPasswordEntry = entry
                editingPasswordField = 0
                zeroStringBuilder(pwEditTitle); pwEditTitle.append(entry.title)
                zeroStringBuilder(pwEditUser); pwEditUser.append(entry.username)
                zeroStringBuilder(pwEditPass); pwEditPass.append(entry.password)
                rebuildKeyboardUi()
            })
            row.addView(makeMiniActionIcon("🗑️", highlighted = false) {
                PasswordVaultRepository.deleteEntry(applicationContext, entry.id)
                savedPasswords = PasswordVaultRepository.entries.value
                buildInlinePanel()
            })
            listCol.addView(row)
        }

        filteredLocked.forEach { clip ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = roundedRect(activeTheme.keyBgArgb, dp(7).toFloat(), activeTheme.keyBorderArgb)
                setPadding(dp(6), dp(4), dp(5), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(3) }
            }

            val textView = TextView(this).apply {
                text = "🔒 ${clip.content}"
                setTextColor(activeTheme.keyTextArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = resolveActiveTypeface()
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(4)
                }
                setOnClickListener {
                    performKeyHaptic(it)
                    currentInputConnection?.commitText(clip.content, 1)
                    clearTransientInlineState()
                    rebuildKeyboardUi()
                }
            }
            card.addView(textView)

            card.addView(makeMiniActionIcon("✏️", highlighted = false) {
                viewingClip = clip
                viewingClipEncryptedTab = true
                zeroStringBuilder(inlineInputBuffer)
                inlineInputBuffer.append(clip.content)
                inlineCursorPos = inlineInputBuffer.length
                rebuildKeyboardUi()
            })
            card.addView(makeMiniActionIcon("🔓", highlighted = false) {
                if (PrivateClipboardRepository.moveClipBetweenTabs(applicationContext, clip.id, true)) {
                    encryptedClips = PrivateClipboardRepository.encryptedClips.value
                    plainClips = PrivateClipboardRepository.plainClips.value
                }
                buildInlinePanel()
            })
            card.addView(makeMiniActionIcon("🗑️", highlighted = false) {
                PrivateClipboardRepository.deleteClip(applicationContext, clip.id, true)
                encryptedClips = PrivateClipboardRepository.encryptedClips.value
                buildInlinePanel()
            })
            listCol.addView(card)
        }

        scroll.addView(listCol)
        panel.addView(scroll)
    }

    private fun buildVaultUnlockControls(panel: LinearLayout, titleText: String) {
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(makePanelText(titleText, 11.5f, true, activeTheme.popupTextArgb).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (vaultLock.isBiometricAvailable && vaultLock.hasPinConfigured) {
            topRow.addView(createToolbarChip("👆 البصمة", highlighted = true) {
                pendingOpenVaultAfterBiometric = true
                pendingOpenVaultTimestampMs = System.currentTimeMillis()
                val intent = Intent(this, BiometricUnlockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { startActivity(intent) }
            })
        }
        topRow.addView(createToolbarChip("✕", highlighted = false) {
            clearTransientInlineState()
            rebuildKeyboardUi()
        })
        panel.addView(topRow)

        if (!vaultLock.hasPinConfigured) {
            val centerCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            centerCol.addView(
                makePanelText(
                    "لم يتم إعداد رمز PIN بعد — افتح التطبيق لإعداد رمز PIN وتفعيل القفل.",
                    12f,
                    false,
                    activeTheme.keyTextArgb
                ).apply { gravity = Gravity.CENTER }
            )
            centerCol.addView(createToolbarChip("فتح إعداد الخزنة في التطبيق", highlighted = true) {
                openCompanionApp()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply {
                    topMargin = dp(8)
                }
            })
            panel.addView(centerCol)
            return
        }

        val masked = "•".repeat(inlinePinBuffer.length)
        val statusText = inlineStatusMessage ?: if (masked.isEmpty()) "أدخل رمز PIN" else masked
        panel.addView(
            makePanelText(
                statusText,
                if (masked.isEmpty()) 12.5f else 18f,
                true,
                if (inlineStatusMessage != null) activeTheme.accentArgb else activeTheme.keyTextArgb
            ).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        )

        // لوحة أرقام PIN مدمجة داخل الصفحة نفسها بدون الحاجة لإظهار الكيبورد بالأسفل
        val keypad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(4)
            }
        }
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("⌫", "0", "✓")
        )
        rows.forEach { digits ->
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    topMargin = dp(3)
                }
            }
            digits.forEach { d ->
                val isSubmit = d == "✓"
                val btn = TextView(this).apply {
                    text = d
                    gravity = Gravity.CENTER
                    typeface = resolveActiveTypeface()
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTextColor(if (isSubmit) activeTheme.onAccentArgb else activeTheme.keyTextArgb)
                    background = roundedRect(
                        if (isSubmit) activeTheme.accentArgb else activeTheme.keyBgArgb,
                        dp(8).toFloat(),
                        activeTheme.keyBorderArgb
                    )
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                    setOnClickListener {
                        performKeyHaptic(it)
                        inlineStatusMessage = null
                        when (d) {
                            "⌫" -> {
                                if (inlinePinBuffer.isNotEmpty()) {
                                    inlinePinBuffer.deleteCharAt(inlinePinBuffer.length - 1)
                                }
                                buildInlinePanel()
                            }
                            "✓" -> verifyInlinePin()
                            else -> {
                                inlinePinBuffer.append(d)
                                buildInlinePanel()
                            }
                        }
                    }
                }
                r.addView(btn)
            }
            keypad.addView(r)
        }
        panel.addView(keypad)
    }

    private fun verifyInlinePin() {
        if (inlinePinBuffer.length < 4) {
            inlineStatusMessage = "أدخل 4 أرقام على الأقل"
            buildInlinePanel()
            return
        }
        val chars = CharArray(inlinePinBuffer.length) { inlinePinBuffer[it] }
        zeroStringBuilder(inlinePinBuffer)
        val ok = VaultLockManager.verifyPinAndUnlock(applicationContext, chars)
        if (!ok) {
            val rem = VaultLockManager.getRemainingLockoutSeconds(applicationContext)
            inlineStatusMessage = if (rem > 0) {
                "تم القفل مؤقتاً بعد محاولات متكررة — انتظر $rem ثانية"
            } else {
                "رمز PIN غير صحيح"
            }
        } else {
            inlineStatusMessage = null
        }
        buildInlinePanel()
    }

    private fun buildCryptoToolPanel(panel: LinearLayout) {
        if (decryptedPreviewText != null) {
            panel.addView(
                makePanelText(
                    "معاينة النص المفكوك (تختفي تلقائياً خلال $decryptSecondsLeft ثانية):",
                    11.5f,
                    true,
                    activeTheme.popupTextArgb
                )
            )
            panel.addView(makePanelText(decryptedPreviewText.orEmpty(), 14f, false, activeTheme.keyTextArgb))
            val wipeBtn = createToolbarChip("مسح فوري ✕", highlighted = true) {
                clearTransientInlineState()
                rebuildKeyboardUi()
            }
            panel.addView(wipeBtn)
            return
        }

        val activeKeyName = keyVaultSnapshot.activeKey?.name ?: "لا يوجد مفتاح نشط"
        val topCryptoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topCryptoRow.addView(
            makePanelText(
                "🔐 التشفير • $activeKeyName",
                12f,
                true,
                activeTheme.popupTextArgb
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        topCryptoRow.addView(
            createToolbarChip("⌨️", highlighted = isTypingCryptoDraft) {
                isTypingCryptoDraft = !isTypingCryptoDraft
                buildInlinePanel()
            }
        )
        topCryptoRow.addView(
            createToolbarChip("✕", highlighted = false) {
                clearTransientInlineState()
                rebuildKeyboardUi()
            }
        )
        panel.addView(topCryptoRow)

        val draftPreview = if (inlineInputBuffer.isEmpty()) {
            "اضغط ⌨️ لكتابة نص للتشفير، أو حدّد نصاً في الحقل، أو اضغط فك تشفير..."
        } else {
            inlineInputBuffer.toString()
        }
        val draftBox = ScrollView(this).apply {
            background = roundedRect(activeTheme.keyBgArgb, dp(10).toFloat(), activeTheme.keyBorderArgb)
            layoutParams = if (isTypingCryptoDraft) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply {
                    topMargin = dp(4)
                    bottomMargin = dp(4)
                }
            } else {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    topMargin = dp(6)
                    bottomMargin = dp(6)
                }
            }
        }
        draftBox.addView(
            makePanelText(draftPreview, 13f, false, activeTheme.keyTextArgb).apply {
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
        )
        panel.addView(draftBox)

        inlineStatusMessage?.let {
            panel.addView(makePanelText(it, 11f, true, activeTheme.popupTextArgb))
        }

        // تبديل سريع بين المفاتيح المتاحة
        if (keyVaultSnapshot.keys.isNotEmpty()) {
            val keyRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            keyVaultSnapshot.keys.take(3).forEach { meta ->
                keyRow.addView(
                    createToolbarChip(
                        label = (if (meta.isRamOnly) "⚡ " else "🔑 ") + meta.name.take(10),
                        highlighted = meta.id == keyVaultSnapshot.activeKeyId
                    ) {
                        KeyVaultManager.selectActiveKey(applicationContext, meta.id)
                        buildInlinePanel()
                    }
                )
            }
            panel.addView(keyRow)
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        actions.addView(
            createToolbarChip("+ مفتاح RAM", highlighted = false) {
                zeroStringBuilder(inlinePinBuffer)
                panelMode = PanelMode.CRYPTO_SET_RAM_KEY
                buildInlinePanel()
            }
        )
        actions.addView(
            createToolbarChip("🔓 فك تشفير", highlighted = false) {
                runInlineDecrypt()
            }
        )
        actions.addView(
            createToolbarChip("🔐 تشفير وحقن ✓", highlighted = true) {
                runInlineEncrypt()
            }
        )
        panel.addView(actions)
    }

    private fun buildSetRamKeyPanel(panel: LinearLayout) {
        panel.addView(
            makePanelText(
                "أدخل مفتاح جلسة مؤقت في الذاكرة فقط (RAM — لا يُحفظ):",
                11.5f,
                true,
                activeTheme.popupTextArgb
            )
        )
        val masked = "•".repeat(inlinePinBuffer.length)
        panel.addView(
            makePanelText(
                if (masked.isEmpty()) "اكتب المفتاح (4 أحرف فأكثر)..." else masked,
                14f,
                false,
                activeTheme.keyTextArgb
            )
        )
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        actions.addView(
            createToolbarChip("رجوع", highlighted = false) {
                zeroStringBuilder(inlinePinBuffer)
                panelMode = PanelMode.CRYPTO_TOOL
                buildInlinePanel()
            }
        )
        actions.addView(
            createToolbarChip("تفعيل ✓", highlighted = true) {
                activateInlineRamKey()
            }
        )
        panel.addView(actions)
    }

    private fun activateInlineRamKey() {
        if (inlinePinBuffer.length < 4) return
        val chars = CharArray(inlinePinBuffer.length) { inlinePinBuffer[it] }
        zeroStringBuilder(inlinePinBuffer)
        KeyVaultManager.activateRamOnlySessionKey(applicationContext, chars, ttlSeconds = 180)
        panelMode = PanelMode.CRYPTO_TOOL
        buildInlinePanel()
    }

    private fun runInlineEncrypt() {
        val passCopy = KeyVaultManager.borrowActivePassphraseCopy(applicationContext)
        if (passCopy == null) {
            panelMode = PanelMode.CRYPTO_SET_RAM_KEY
            buildInlinePanel()
            return
        }
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
        val textToEncrypt = when {
            inlineInputBuffer.isNotEmpty() -> inlineInputBuffer.toString()
            selected.isNotEmpty() -> selected
            else -> ""
        }
        if (textToEncrypt.isEmpty()) {
            java.util.Arrays.fill(passCopy, '\u0000')
            inlineStatusMessage = "اكتب نصاً أو حدّد نصاً أولاً"
            buildInlinePanel()
            return
        }
        val mode = settings.defaultArmorMode
        serviceScope.launch {
            val result = withContext(Dispatchers.Default) {
                LocalCryptoEngine.encrypt(textToEncrypt, passCopy, armorMode = mode)
            }
            when (result) {
                is CryptoResult.Success -> {
                    // حقن مباشر عبر InputConnection.commitText دون استخدام الحافظة
                    currentInputConnection?.commitText(result.output, 1)
                    clearTransientInlineState()
                    rebuildKeyboardUi()
                }

                is CryptoResult.Failure -> {
                    inlineStatusMessage = result.reasonAr
                    buildInlinePanel()
                }
            }
        }
    }

    private fun runInlineDecrypt() {
        val ic = currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString().orEmpty()
        val fieldText = buildString {
            append(ic?.getTextBeforeCursor(2048, 0)?.toString().orEmpty())
            append(ic?.getTextAfterCursor(2048, 0)?.toString().orEmpty())
        }
        val candidate = when {
            LocalCryptoEngine.isEncryptedPayload(inlineInputBuffer.toString()) -> inlineInputBuffer.toString()
            LocalCryptoEngine.isEncryptedPayload(selected) -> selected
            LocalCryptoEngine.isEncryptedPayload(fieldText) -> fieldText
            else -> VolatileSessionVault.readClipboardText(applicationContext).orEmpty()
        }
        if (!LocalCryptoEngine.isEncryptedPayload(candidate)) {
            inlineStatusMessage = "لا يوجد نص مشفر (DR2:) في الحقل أو الحافظة"
            buildInlinePanel()
            return
        }
        val passCopy = KeyVaultManager.borrowActivePassphraseCopy(applicationContext)
        if (passCopy == null) {
            panelMode = PanelMode.CRYPTO_SET_RAM_KEY
            buildInlinePanel()
            return
        }
        serviceScope.launch {
            val result = withContext(Dispatchers.Default) {
                LocalCryptoEngine.decrypt(candidate, passCopy)
            }
            when (result) {
                is CryptoResult.Success -> {
                    start15SecondDecryptPreview(result.output)
                }

                is CryptoResult.Failure -> {
                    inlineStatusMessage = result.reasonAr
                    buildInlinePanel()
                }
            }
        }
    }

    private fun start15SecondDecryptPreview(plainText: String) {
        decryptCountdownJob?.cancel()
        decryptedPreviewText = plainText
        decryptSecondsLeft = 15
        panelMode = PanelMode.CRYPTO_TOOL
        rebuildKeyboardUi()

        decryptCountdownJob = serviceScope.launch {
            var left = 15
            while (left > 0) {
                delay(1000L)
                left -= 1
                decryptSecondsLeft = left
                if (panelMode == PanelMode.CRYPTO_TOOL && decryptedPreviewText != null) {
                    buildToolbar()
                    buildInlinePanel()
                }
            }
            clearTransientInlineState()
            rebuildKeyboardUi()
        }
    }

    private fun loadTypefaceForStyle(style: KeyboardFontStyle): Typeface? {
        fontCache[style]?.let { return it }
        val fromRes = runCatching {
            val resId = when (style) {
                KeyboardFontStyle.CAIRO -> R.font.cairo
                KeyboardFontStyle.IBM_ARABIC -> R.font.ibm_plex_sans_arabic
                KeyboardFontStyle.AMIRI_NASKH -> R.font.amiri
                KeyboardFontStyle.RUQAA -> R.font.aref_ruqaa
                KeyboardFontStyle.KUFI -> R.font.reem_kufi
            }
            ResourcesCompat.getFont(this, resId)
        }.getOrNull()
        if (fromRes != null) {
            fontCache[style] = fromRes
        }
        return fromRes
    }

    private fun preloadKeyboardFonts() {
        KeyboardFontStyle.entries.forEach { loadTypefaceForStyle(it) }
    }

    private fun resolveActiveTypeface(): Typeface {
        val style = KeyboardFontStyle.fromId(settings.keyboardFontId)
        return loadTypefaceForStyle(style)
            ?: loadTypefaceForStyle(KeyboardFontStyle.CAIRO)
            ?: Typeface.DEFAULT
    }

    private fun currentKeyHeightDp(): Int {
        return if (settings.customKeyHeightDp in 34..58) {
            settings.customKeyHeightDp
        } else {
            settings.keyHeightPreset.keyHeightDp
        }
    }

    private fun commitTranslatorResult(target: String) {
        val ic = currentInputConnection ?: return
        val curWord = translatorCursorWord
        if (curWord != null && inlineInputBuffer.toString().trim() == curWord) {
            val before = ic.getTextBeforeCursor(curWord.length + 2, 0)?.toString().orEmpty()
            if (before.endsWith(curWord)) {
                ic.deleteSurroundingText(curWord.length, 0)
            } else if (before.trimEnd().endsWith(curWord)) {
                val trailingSpaces = before.length - before.trimEnd().length
                ic.deleteSurroundingText(curWord.length + trailingSpaces, 0)
            }
        }
        ic.commitText("$target ", 1)
        clearTransientInlineState()
        rebuildKeyboardUi()
    }

    private fun buildTranslatorPanel(panel: LinearLayout) {
        val query = inlineInputBuffer.toString().trim()
        val result = if (query.isNotEmpty()) {
            OfflineTranslatorEngine.translate(applicationContext, query)
        } else {
            null
        }

        // تحديد المربع النشط تلقائياً حسب لغة الكيبورد (أو حسب النص المكتوب)
        val hasArabicChars = query.any { it in '\u0600'..'\u06FF' }
        val hasLatinChars = query.any { it in 'A'..'Z' || it in 'a'..'z' }
        val isArabicActive = when {
            hasArabicChars && !hasLatinChars -> true
            hasLatinChars && !hasArabicChars -> false
            else -> currentLanguage == KeyboardLanguage.ARABIC
        }

        val arabicText = if (isArabicActive) query else (result?.target ?: "")
        val englishText = if (!isArabicActive) query else (result?.target ?: "")

        val displayArabic = if (!isArabicActive && result != null && !result.fullForm.isNullOrBlank()) {
            "${arabicText}  (${result.fullForm})"
        } else {
            arabicText
        }
        val displayEnglish = if (isArabicActive && result != null && !result.fullForm.isNullOrBlank()) {
            "${englishText}  (${result.fullForm})"
        } else {
            englishText
        }

        // مربعان عريضان بعرض الشاشة بالكامل واحد فوق الآخر (بدون أزرار جانبية أو سفلية)
        val boxesCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        fun createStackedLangBox(
            title: String,
            content: String,
            placeholder: String,
            isInputBox: Boolean,
            isRtlText: Boolean,
            addBottomGap: Boolean,
            onBoxTap: (() -> Unit)?
        ): LinearLayout {
            val hasContent = content.isNotEmpty()
            val borderColor = if (isInputBox) activeTheme.accentArgb
            else if (hasContent) activeTheme.accentArgb
            else activeTheme.keyBorderArgb
            val textColor = when {
                !hasContent -> activeTheme.secondaryTextArgb
                isInputBox -> activeTheme.keyTextArgb
                else -> activeTheme.accentArgb
            }
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = if (isRtlText) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                background = roundedRect(activeTheme.keyBgArgb, dp(10).toFloat(), borderColor)
                setPadding(dp(11), dp(5), dp(11), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (addBottomGap) bottomMargin = dp(5)
                }
                addView(
                    TextView(this@SecureKeyboardService).apply {
                        text = title
                        setTextColor(if (isInputBox) activeTheme.accentArgb else activeTheme.secondaryTextArgb)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                        setTypeface(resolveActiveTypeface(), Typeface.BOLD)
                        maxLines = 1
                    }
                )
                addView(
                    TextView(this@SecureKeyboardService).apply {
                        text = if (hasContent) content else placeholder
                        setTextColor(textColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (hasContent) 14f else 11.5f)
                        setTypeface(resolveActiveTypeface(), if (hasContent) Typeface.BOLD else Typeface.NORMAL)
                        maxLines = 4
                        ellipsize = TextUtils.TruncateAt.END
                        minHeight = dp(24)
                        gravity = Gravity.CENTER_VERTICAL
                    }
                )
                if (onBoxTap != null) {
                    setOnClickListener {
                        performKeyHaptic(it)
                        onBoxTap()
                    }
                }
            }
        }

        val pasteFromClipboardAction: () -> Unit = {
            val pasted = runCatching {
                clipboardManager?.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            }.getOrNull()
            if (!pasted.isNullOrBlank()) {
                translatorCursorWord = null
                zeroStringBuilder(inlineInputBuffer)
                inlineInputBuffer.append(pasted.take(240))
                buildInlinePanel()
            }
        }

        val arabicBox = createStackedLangBox(
            title = "العربية",
            content = displayArabic,
            placeholder = if (isArabicActive) "اكتب هنا..." else if (query.isNotEmpty()) "لا توجد ترجمة" else "الترجمة العربية",
            isInputBox = isArabicActive,
            isRtlText = true,
            addBottomGap = true,
            onBoxTap = when {
                !isArabicActive && result != null -> ({ commitTranslatorResult(result.target) })
                isArabicActive && query.isEmpty() -> pasteFromClipboardAction
                else -> null
            }
        )

        val englishBox = createStackedLangBox(
            title = "English",
            content = displayEnglish,
            placeholder = if (!isArabicActive) "Type here..." else if (query.isNotEmpty()) "No match" else "Translation",
            isInputBox = !isArabicActive,
            isRtlText = false,
            addBottomGap = false,
            onBoxTap = when {
                isArabicActive && result != null -> ({ commitTranslatorResult(result.target) })
                !isArabicActive && query.isEmpty() -> pasteFromClipboardAction
                else -> null
            }
        )

        boxesCol.addView(arabicBox)
        boxesCol.addView(englishBox)
        panel.addView(boxesCol)
    }

    private fun buildThemeSettingsPanel(panel: LinearLayout) {
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        themeSettingsScrollView = scroll
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }

        fun addSection(title: String, buildContent: (LinearLayout) -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedRect(activeTheme.keyBgArgb, dp(10).toFloat(), activeTheme.keyBorderArgb)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
            }
            val titleColor = if (!activeTheme.isDark && activeTheme.id == KeyboardThemes.GBOARD_CLEAN_LIGHT.id) {
                Color.rgb(0x1A, 0x73, 0xE8)
            } else {
                activeTheme.accentArgb
            }
            card.addView(makePanelText(title, 11f, true, titleColor))
            buildContent(card)
            box.addView(card)
        }

        val savedRecipes = SavedThemesRepository.ensureLoaded(applicationContext)
        if (savedRecipes.isNotEmpty()) {
            addSection("ثيماتي المحفوظة (${savedRecipes.size})") { card ->
                val hsv = HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                savedRecipes.forEach { recipe ->
                    val pillColor = PerKeyStyleRepository.parseColorOrNull(recipe.accentPreviewHex) ?: activeTheme.accentArgb
                    val chip = TextView(this).apply {
                        text = recipe.name
                        setTextColor(activeTheme.keyTextArgb)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        setTypeface(resolveActiveTypeface(), Typeface.BOLD)
                        setPadding(dp(10), dp(6), dp(10), dp(6))
                        background = roundedRect(activeTheme.actionKeyBgArgb, dp(10).toFloat(), pillColor)
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(6) }
                        setOnClickListener { v ->
                            performKeyHaptic(v)
                            serviceScope.launch(Dispatchers.IO) {
                                SavedThemesRepository.applyRecipe(applicationContext, recipe, prefsRepo)
                            }
                            android.widget.Toast.makeText(applicationContext, "تم تطبيق ثيم «${recipe.name}»", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    row.addView(chip)
                }
                hsv.addView(row)
                card.addView(hsv)
            }
        }

        // لوحة التحكم السريعة المختصرة أثناء الكتابة (التخصيص العميق موحّد داخل استوديو التطبيق)
        addSection("تحكم سريع أثناء الكتابة") { card ->
            val r1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            r1.addView(createToolbarChip(
                if (settings.soundEnabled) "الصوت: مفعّل" else "الصوت: صامت",
                highlighted = settings.soundEnabled
            ) {
                serviceScope.launch { prefsRepo.updateSoundEnabled(!settings.soundEnabled) }
            }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) } })
            r1.addView(createToolbarChip(
                if (settings.suggestionsEnabled) "الاقتراحات ✓" else "الاقتراحات",
                highlighted = settings.suggestionsEnabled
            ) {
                serviceScope.launch { prefsRepo.updateSuggestionsEnabled(!settings.suggestionsEnabled) }
            }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) } })
            r1.addView(createToolbarChip(
                if (settings.translatorEnabled) "الترجمة ✓" else "الترجمة",
                highlighted = settings.translatorEnabled
            ) {
                serviceScope.launch { prefsRepo.updateTranslatorEnabled(!settings.translatorEnabled) }
            }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) } })
            card.addView(r1)

            val r2 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            r2.addView(createToolbarChip(
                if (settings.medicalPackEnabled) "القاموس الطبي ✓" else "القاموس الطبي",
                highlighted = settings.medicalPackEnabled
            ) {
                serviceScope.launch { prefsRepo.updateMedicalPackEnabled(!settings.medicalPackEnabled) }
            }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) } })
            r2.addView(createToolbarChip(
                if (settings.stealthPrivacyMode) "تمويه بصري ✓" else "تمويه بصري",
                highlighted = settings.stealthPrivacyMode
            ) {
                serviceScope.launch { prefsRepo.updateStealthPrivacyMode(!settings.stealthPrivacyMode) }
            }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) } })
            r2.addView(createToolbarChip(
                if (settings.illuminatedKeyboardMode) "مضيء RGB ✓" else "مضيء RGB",
                highlighted = settings.illuminatedKeyboardMode
            ) {
                serviceScope.launch { prefsRepo.updateIlluminatedKeyboardMode(!settings.illuminatedKeyboardMode) }
            }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) } })
            card.addView(r2)
        }

        // نمط الكتابة الفورية (يُحفظ دائماً في التفضيلات)
        addSection("نمط الكتابة الفوري (عادي / بدون نقاط / المسند)") { card ->
            ArabicStyleMode.entries.chunked(3).forEach { chunk ->
                val sRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                chunk.forEach { mode ->
                    sRow.addView(createToolbarChip(mode.labelAr, highlighted = arabicStyleMode == mode) {
                        arabicStyleMode = mode
                        serviceScope.launch { prefsRepo.updateArabicStyleMode(mode.id) }
                        rebuildKeyboardUi()
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(dp(2), dp(2), dp(2), dp(2))
                        }
                    })
                }
                card.addView(sRow)
            }
        }

        // زر موحّد لفتح استوديو التصميم والأصوات والخلفيات الكامل داخل التطبيق
        val studioBtn = createToolbarChip("استوديو التصميم والأصوات والخلفيات والمقاسات (في التطبيق)", highlighted = true) {
            clearTransientInlineState()
            rebuildKeyboardUi()
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra("open_popup", "design_studio")
                    }
                )
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(2), dp(2), dp(2), dp(4)) }
        }
        box.addView(studioBtn)

        scroll.addView(box)
        panel.addView(scroll)
        val savedScrollY = themeSettingsScrollY
        if (savedScrollY > 0) {
            scroll.post { scroll.scrollTo(0, savedScrollY) }
        }

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        val saveCloseBtn = createToolbarChip("✓ حفظ وإغلاق", highlighted = true) {
            feedStatusBanner = null
            clearTransientInlineState()
            rebuildKeyboardUi()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
        }
        val appBtn = createToolbarChip("⚙", highlighted = false) { openCompanionApp() }
        footer.addView(saveCloseBtn)
        footer.addView(appBtn)
        panel.addView(footer)
    }

    private fun openCompanionApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
    }

    private fun initCustomSoundPool() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sp = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(attrs)
            .build()
        sp.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loadedSoundIds.add(sampleId)
        }
        soundPool = sp
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                soundSpaceId = sp.load(this@SecureKeyboardService, R.raw.click_key_space, 1)
                soundBackspaceId = sp.load(this@SecureKeyboardService, R.raw.click_key_backspace, 1)
                soundEnterId = sp.load(this@SecureKeyboardService, R.raw.click_key_enter, 1)
            }
            ensureSoundPackLoaded(settings.soundStyleId)
        }
    }

    private fun resolveSoundPackResources(styleId: String): IntArray {
        return when (styleId) {
            KeySoundStyle.SAMSUNG.id -> intArrayOf(R.raw.click_samsung)
            KeySoundStyle.MECHANICAL.id -> intArrayOf(R.raw.click_mechanical)
            KeySoundStyle.LUBED_THOCK.id -> intArrayOf(R.raw.click_lubed_thock)
            KeySoundStyle.TYPEWRITER.id -> intArrayOf(R.raw.click_typewriter)
            KeySoundStyle.WATER.id -> intArrayOf(R.raw.click_water)
            KeySoundStyle.WOOD.id -> intArrayOf(R.raw.click_wood)
            KeySoundStyle.TASBIH.id -> intArrayOf(R.raw.click_tasbih)
            KeySoundStyle.REED_PEN.id -> intArrayOf(R.raw.click_reed_pen)
            KeySoundStyle.STONE_CHISEL.id -> intArrayOf(R.raw.click_stone_chisel)
            KeySoundStyle.MEDICAL.id -> intArrayOf(R.raw.click_medical)
            KeySoundStyle.FEMTO_LASER.id -> intArrayOf(R.raw.click_femto_laser, R.raw.space_femto_laser, R.raw.delete_femto_laser, R.raw.enter_femto_laser)
            KeySoundStyle.BIO_NANO_VALVE.id -> intArrayOf(R.raw.click_bio_nano_valve, R.raw.space_bio_nano_valve, R.raw.delete_bio_nano_valve, R.raw.enter_bio_nano_valve)
            KeySoundStyle.CRYO_MRI.id -> intArrayOf(R.raw.click_cryo_mri, R.raw.space_cryo_mri, R.raw.delete_cryo_mri, R.raw.enter_cryo_mri)
            KeySoundStyle.BIOSENSOR_TELEMETRY.id -> intArrayOf(R.raw.click_biosensor_telemetry, R.raw.space_biosensor_telemetry, R.raw.delete_biosensor_telemetry, R.raw.enter_biosensor_telemetry)
            KeySoundStyle.ULTRASOUND_GEL.id -> intArrayOf(R.raw.click_ultrasound_gel, R.raw.space_ultrasound_gel, R.raw.delete_ultrasound_gel, R.raw.enter_ultrasound_gel)
            KeySoundStyle.OBSIDIAN_PULSE.id -> intArrayOf(R.raw.click_obsidian_pulse, R.raw.space_obsidian_pulse, R.raw.delete_obsidian_pulse, R.raw.enter_obsidian_pulse)
            KeySoundStyle.LIQUID_QUARTZ.id -> intArrayOf(R.raw.click_liquid_quartz, R.raw.space_liquid_quartz, R.raw.delete_liquid_quartz, R.raw.enter_liquid_quartz)
            KeySoundStyle.ALABASTER_BASALT.id -> intArrayOf(R.raw.click_alabaster_basalt, R.raw.space_alabaster_basalt, R.raw.delete_alabaster_basalt, R.raw.enter_alabaster_basalt)
            KeySoundStyle.VELVET_PLASMA.id -> intArrayOf(R.raw.click_velvet_plasma, R.raw.space_velvet_plasma, R.raw.delete_velvet_plasma, R.raw.enter_velvet_plasma)
            KeySoundStyle.OUD_PEARL.id -> intArrayOf(R.raw.click_oud_pearl, R.raw.space_oud_pearl, R.raw.delete_oud_pearl, R.raw.enter_oud_pearl)
            else -> intArrayOf(R.raw.click_mechanical)
        }
    }

    private fun ensureSoundPackLoaded(styleId: String) {
        val sp = soundPool ?: return
        if (activeLoadedSoundStyleId == styleId && customSoundIds.containsKey(styleId)) return
        val prevId = activeLoadedSoundStyleId
        activeLoadedSoundStyleId = styleId
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                if (prevId != null && prevId != styleId) {
                    customSoundIds.remove(prevId)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                    packSpaceSoundIds.remove(prevId)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                    packBackspaceSoundIds.remove(prevId)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                    packEnterSoundIds.remove(prevId)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                }
                val resIds = resolveSoundPackResources(styleId)
                customSoundIds[styleId] = sp.load(this@SecureKeyboardService, resIds[0], 1)
                if (resIds.size >= 4) {
                    packSpaceSoundIds[styleId] = sp.load(this@SecureKeyboardService, resIds[1], 1)
                    packBackspaceSoundIds[styleId] = sp.load(this@SecureKeyboardService, resIds[2], 1)
                    packEnterSoundIds[styleId] = sp.load(this@SecureKeyboardService, resIds[3], 1)
                }
            }
        }
    }

    private fun playCustomSoundById(styleId: String, pitch: Float) {
        val sp = soundPool ?: return
        ensureSoundPackLoaded(styleId)
        val sid = customSoundIds[styleId] ?: return
        if (sid !in loadedSoundIds) return
        if (lastSoundStreamId != 0) runCatching { sp.stop(lastSoundStreamId) }
        lastSoundStreamId = runCatching { sp.play(sid, 0.55f, 0.55f, 1, 0, pitch) }.getOrDefault(0)
    }

    private fun loadPieceBitmap(fileName: String): android.graphics.Bitmap? {
        if (fileName.isBlank()) return null
        pieceBitmapCache.get(fileName)?.takeIf { !it.isRecycled }?.let { return it }
        val file = PerKeyStyleRepository.keyImageFile(applicationContext, fileName)
        if (!file.exists()) return null
        val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        pieceBitmapCache.put(fileName, bmp)
        return bmp
    }

    private fun makePiecePhotoDrawable(
        bmp: android.graphics.Bitmap,
        cornerRadiusPx: Float,
        alphaInt: Int,
        strokeArgb: Int,
        borderPx: Int
    ): Drawable = object : Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
            alpha = alphaInt
        }
        private val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = borderPx.toFloat()
            color = strokeArgb
        }
        private val clipPath = android.graphics.Path()
        private val boundsF = android.graphics.RectF()
        private val srcRect = android.graphics.Rect()

        override fun getIntrinsicWidth(): Int = -1
        override fun getIntrinsicHeight(): Int = -1
        override fun getMinimumWidth(): Int = 0
        override fun getMinimumHeight(): Int = 0

        override fun onBoundsChange(bounds: android.graphics.Rect) {
            super.onBoundsChange(bounds)
            boundsF.set(bounds)
            clipPath.reset()
            clipPath.addRoundRect(boundsF, cornerRadiusPx, cornerRadiusPx, android.graphics.Path.Direction.CW)
        }

        override fun draw(canvas: android.graphics.Canvas) {
            if (bmp.isRecycled || boundsF.width() <= 0f || boundsF.height() <= 0f) return
            val bw = bmp.width
            val bh = bmp.height
            if (bw <= 0 || bh <= 0) return
            val dstAspect = boundsF.width() / boundsF.height()
            val bmpAspect = bw.toFloat() / bh.toFloat()
            if (bmpAspect > dstAspect) {
                val cw = (bh * dstAspect).toInt().coerceIn(1, bw)
                val left = (bw - cw) / 2
                srcRect.set(left, 0, left + cw, bh)
            } else {
                val ch = (bw / dstAspect).toInt().coerceIn(1, bh)
                val top = (bh - ch) / 2
                srcRect.set(0, top, bw, top + ch)
            }
            val save = canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(bmp, srcRect, bounds, paint)
            canvas.restoreToCount(save)
            if (borderPx > 0 && strokeArgb != Color.TRANSPARENT) {
                canvas.drawRoundRect(boundsF, cornerRadiusPx, cornerRadiusPx, borderPaint)
            }
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun makeKeyBackground(
        fillArgb: Int,
        isPressed: Boolean,
        isAccent: Boolean,
        shapeOverrideId: String = "",
        finishOverrideId: String = "",
        opacityPercent: Int = 100,
        pieceImageFile: String = ""
    ): Drawable {
        val shape = KeyShapeStyle.fromId(shapeOverrideId.ifBlank { settings.keyShapeId })
        val isIlluminated = settings.illuminatedKeyboardMode && !settings.stealthPrivacyMode
        val hasCustomBg = settings.boardBackgroundId != "theme" && !settings.stealthPrivacyMode
        val userAlpha = ((opacityPercent.coerceIn(0, 100) / 100f) * 255f).toInt().coerceIn(0, 255)
        val effectiveFill = when {
            isPressed -> fillArgb
            opacityPercent < 100 -> Color.argb(userAlpha, Color.red(fillArgb), Color.green(fillArgb), Color.blue(fillArgb))
            isAccent -> fillArgb
            hasCustomBg -> Color.argb(if (activeTheme.isDark) 178 else 208, Color.red(fillArgb), Color.green(fillArgb), Color.blue(fillArgb))
            isIlluminated && activeTheme.isDark -> Color.argb(215, Color.red(fillArgb), Color.green(fillArgb), Color.blue(fillArgb))
            else -> fillArgb
        }
        val strokeArgb = when {
            isPressed -> activeTheme.accentArgb
            isIlluminated -> Color.argb(
                if (isAccent) 245 else 210,
                Color.red(activeTheme.accentArgb),
                Color.green(activeTheme.accentArgb),
                Color.blue(activeTheme.accentArgb)
            )
            else -> activeTheme.keyBorderArgb
        }
        val borderPx = if (isIlluminated) {
            dp(settings.keyBorderWidthDp.coerceIn(1, 3))
        } else {
            dp(settings.keyBorderWidthDp.coerceIn(0, 3))
        }
        val customRadius = if (settings.keyCornerRadiusDp >= 0) dp(settings.keyCornerRadiusDp.coerceIn(0, 22)).toFloat() else null

        val gradEndRaw = if (!isPressed && !settings.stealthPrivacyMode) {
            PerKeyStyleRepository.parseColorOrNull(studioProState.keyGradientEndHex)
        } else null
        val gradEndArgb = gradEndRaw?.let { g ->
            if (opacityPercent < 100) Color.argb(userAlpha, Color.red(g), Color.green(g), Color.blue(g)) else g
        }

        fun styledRect(fill: Int, defaultRadDp: Int, stroke: Int, forceBorderPx: Int = borderPx): GradientDrawable {
            return GradientDrawable().apply {
                this.shape = GradientDrawable.RECTANGLE
                cornerRadius = customRadius ?: dp(defaultRadDp).toFloat()
                if (gradEndArgb != null && fill != Color.TRANSPARENT) {
                    orientation = GradientDrawable.Orientation.TL_BR
                    colors = intArrayOf(fill, gradEndArgb)
                } else {
                    setColor(fill)
                }
                if (forceBorderPx > 0 && stroke != Color.TRANSPARENT) {
                    setStroke(forceBorderPx, stroke)
                }
            }
        }

        return when (shape) {
            KeyShapeStyle.CLASSIC -> styledRect(effectiveFill, 7, strokeArgb)
            KeyShapeStyle.SHARP_SQUARE -> styledRect(effectiveFill, 2, strokeArgb)
            KeyShapeStyle.ROUNDED -> styledRect(effectiveFill, 14, strokeArgb)
            KeyShapeStyle.SOFT_PILL -> styledRect(effectiveFill, 22, strokeArgb)
            KeyShapeStyle.BORDERLESS -> {
                val fill = if (isPressed || isAccent) effectiveFill else Color.TRANSPARENT
                val border = if (isPressed || isAccent) strokeArgb else Color.TRANSPARENT
                styledRect(fill, 10, border)
            }
            KeyShapeStyle.GLASS -> {
                val alphaFill = if (isPressed || isAccent) {
                    fillArgb
                } else {
                    Color.argb(if (activeTheme.isDark) 130 else 175, Color.red(fillArgb), Color.green(fillArgb), Color.blue(fillArgb))
                }
                val glassBorder = if (isPressed) activeTheme.accentArgb else Color.argb(if (activeTheme.isDark) 95 else 130, 255, 255, 255)
                styledRect(alphaFill, 12, glassBorder, forceBorderPx = borderPx.coerceAtLeast(dp(1)))
            }
            KeyShapeStyle.NEON_OUTLINE -> {
                val neonFill = if (isPressed || isAccent) {
                    fillArgb
                } else {
                    Color.argb(45, Color.red(activeTheme.accentArgb), Color.green(activeTheme.accentArgb), Color.blue(activeTheme.accentArgb))
                }
                val neonStroke = if (isPressed || isAccent) activeTheme.accentArgb else Color.argb(175, Color.red(activeTheme.accentArgb), Color.green(activeTheme.accentArgb), Color.blue(activeTheme.accentArgb))
                styledRect(neonFill, 10, neonStroke, forceBorderPx = borderPx.coerceAtLeast(dp(1)))
            }
            KeyShapeStyle.SCULPTED_CUBE_3D -> {
                SculptedCube3DDrawable(
                    fillArgb = effectiveFill,
                    accentArgb = activeTheme.accentArgb,
                    isPressed = isPressed,
                    isAccent = isAccent,
                    isDark = activeTheme.isDark,
                    themeId = activeTheme.id,
                    cornerRadiusPx = customRadius ?: dp(8).toFloat(),
                    density = resources.displayMetrics.density,
                    customBorderPx = borderPx.toFloat()
                ).also {
                    if (!isPressed) {
                        it.updateTilt(filteredTiltX, filteredTiltY)
                        activeCubeDrawables.add(it)
                    }
                }
            }
            KeyShapeStyle.TACTILE_3D -> {
                val rad = customRadius ?: dp(8).toFloat()
                val shadowColor = if (activeTheme.isDark) Color.argb(170, 0, 0, 0) else Color.argb(65, 0, 0, 0)
                val baseShadow = GradientDrawable().apply {
                    this.shape = GradientDrawable.RECTANGLE
                    cornerRadius = rad
                    setColor(shadowColor)
                }
                val topFace = styledRect(effectiveFill, 8, strokeArgb)
                LayerDrawable(arrayOf(baseShadow, topFace)).apply {
                    val bottomInset = if (isPressed) dp(1) else dp(3)
                    setLayerInset(1, 0, 0, 0, bottomInset)
                }
            }
            KeyShapeStyle.CIRCLE, KeyShapeStyle.HEXAGON, KeyShapeStyle.CHAMFERED -> {
                CustomShapeKeyDrawable(
                    shapeStyle = shape,
                    fillArgb = effectiveFill,
                    gradientEndArgb = gradEndArgb,
                    strokeArgb = strokeArgb,
                    borderPx = borderPx.toFloat(),
                    density = resources.displayMetrics.density
                )
            }
        }.let { shapeDrawable ->
            val photoBmp = if (!isPressed && pieceImageFile.isNotBlank() && !settings.stealthPrivacyMode) {
                loadPieceBitmap(pieceImageFile)
            } else null
            val baseDrawable = if (photoBmp != null) {
                makePiecePhotoDrawable(
                    bmp = photoBmp,
                    cornerRadiusPx = customRadius ?: dp(8).toFloat(),
                    alphaInt = userAlpha.coerceAtLeast(185),
                    strokeArgb = strokeArgb,
                    borderPx = borderPx
                )
            } else shapeDrawable
            val finish = KeyMaterialFinish.fromId(finishOverrideId.ifBlank { settings.keyMaterialFinishId })
            if (finish == KeyMaterialFinish.STANDARD || settings.stealthPrivacyMode) {
                baseDrawable
            } else if (finish == KeyMaterialFinish.PLUSH_FUR) {
                PlushFurKeyDrawable(
                    fillArgb = effectiveFill,
                    isPressed = isPressed,
                    cornerRadiusPx = customRadius ?: dp(14).toFloat(),
                    density = resources.displayMetrics.density,
                    photoBitmap = photoBmp
                )
            } else {
                MaterialSurfaceDrawable(
                    baseDrawable = baseDrawable,
                    finish = finish,
                    isDark = activeTheme.isDark,
                    cornerRadiusPx = customRadius ?: dp(8).toFloat(),
                    density = resources.displayMetrics.density
                )
            }
        }
    }

    private fun buildKeyRows() {
        val container = keysContainer ?: return
        container.removeAllViews()
        activeCubeDrawables.clear()
        activeCubeViews.clear()
        glowOverlayView?.clearRipples()
        container.isMotionEventSplittingEnabled = true
        container.clipChildren = false
        container.clipToPadding = false

        val isSecurityHalo = panelMode == PanelMode.PASSWORDS ||
            panelMode == PanelMode.CRYPTO_TOOL ||
            panelMode == PanelMode.CRYPTO_SET_RAM_KEY
        val isMusnadHalo = arabicStyleMode == ArabicStyleMode.MUSNAD && currentLanguage == KeyboardLanguage.ARABIC
        val hairlineHeightDp = when {
            isSecurityHalo -> 2
            isMusnadHalo && !settings.stealthPrivacyMode -> 2
            else -> 1
        }
        val hairlineColor = when {
            settings.stealthPrivacyMode -> Color.argb(24, 90, 96, 104)
            isSecurityHalo -> Color.rgb(0x10, 0xB9, 0x81)
            isMusnadHalo -> Color.rgb(0xD4, 0xAF, 0x37)
            activeTheme.isDark -> Color.argb(28, 255, 255, 255)
            else -> Color.argb(26, 0, 0, 0)
        }
        val hairline = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(hairlineHeightDp)
            ).apply {
                setMargins(dp(8), 0, dp(8), dp(4))
            }
            setBackgroundColor(hairlineColor)
        }
        container.addView(hairline)

        val rows = KeyboardLayouts.getRows(
            language = currentLanguage,
            layer = currentLayer,
            shifted = isShifted,
            showNumberRow = settings.showNumberRow,
            inputFieldMode = inputFieldMode,
            imeAction = currentImeAction,
            arabicStyleMode = arabicStyleMode,
            arabicLayoutPreset = ArabicLayoutPreset.fromId(settings.arabicLayoutId),
            cornerHintMode = settings.cornerHintMode,
            showArabicDiacriticsKey = settings.showArabicDiacriticsKey,
            numpadArabicDigits = numpadArabicDigits
        )

        val baseH = currentKeyHeightDp()
        val keyHeightPx = dp(baseH + 4)
        val numRowHeightPx = dp((baseH * 0.78f).toInt() + 3)
        val bottomRowHeightPx = dp((baseH * 0.86f).toInt().coerceAtLeast(37) + 3)

        rows.forEachIndexed { rowIndex, row ->
            val isNumberRow = rowIndex == 0 && (
                (settings.showNumberRow && currentLayer == KeyboardLayer.LETTERS) ||
                currentLayer == KeyboardLayer.SYMBOLS_1 ||
                currentLayer == KeyboardLayer.SYMBOLS_2
            )
            val isBottomRow = currentLayer != KeyboardLayer.NUMPAD &&
                rowIndex == rows.lastIndex
            val isEnglishHomeRow = currentLayer == KeyboardLayer.LETTERS &&
                currentLanguage == KeyboardLanguage.ENGLISH &&
                row.size == 9 &&
                row.firstOrNull()?.action == KeyAction.CHAR

            val rowHeightPx = when {
                isNumberRow -> numRowHeightPx
                isBottomRow -> bottomRowHeightPx
                else -> keyHeightPx
            }

            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                gravity = Gravity.CENTER
                isMotionEventSplittingEnabled = true
                clipChildren = false
                clipToPadding = false
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    rowHeightPx
                )
            }

            if (isEnglishHomeRow) {
                rowLayout.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.32f)
                })
            }
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
            var accWeight = 0f
            row.forEach { keySpec ->
                val centerRatio = ((accWeight + keySpec.weight * 0.5f) / totalWeight).coerceIn(0f, 1f)
                accWeight += keySpec.weight
                rowLayout.addView(createKeyButton(keySpec, isNumberRow, centerRatio, rowLayout))
            }
            if (isEnglishHomeRow) {
                rowLayout.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.32f)
                })
            }
            container.addView(rowLayout)
        }
        updateTiltSensorRegistration(active = isKeyboardVisible)
    }

    private fun createKeyButton(
        spec: KeySpec,
        isNumberRow: Boolean,
        keyXRatio: Float = 0.5f,
        parentRow: View? = null
    ): View {
        val suppressPopups = settings.stealthPrivacyMode ||
            inputFieldMode == InputFieldMode.PASSWORD ||
            panelMode == PanelMode.CRYPTO_SET_RAM_KEY ||
            (panelMode == PanelMode.PASSWORDS && !vaultLock.isVaultUnlocked)

        val pro = studioProState
        val keyId = PerKeyStyleRepository.resolveKeyId(spec.action, spec.label)
        val piece: KeyPieceOverride? = pro.perKey[keyId]

        val pastelBg: Int? = if (pro.pastelMultiColorMode && !settings.stealthPrivacyMode) {
            if (isNumberRow) {
                val numPalette = intArrayOf(
                    Color.rgb(0xF0, 0xF2, 0xFF),
                    Color.rgb(0xE7, 0xEC, 0xFF)
                )
                numPalette[kotlin.math.abs(keyId.hashCode()) % numPalette.size]
            } else {
                val palette = intArrayOf(
                    Color.rgb(0xB4, 0xCE, 0xFF), // أزرق ثلجي مشبع
                    Color.rgb(0xD3, 0xB8, 0xFF), // لافندر ناعم
                    Color.rgb(0xC3, 0xCD, 0xFF), // سماوي بنفسجي
                    Color.rgb(0xE8, 0xED, 0xFF)  // أبيض ثلجي
                )
                palette[kotlin.math.abs(keyId.hashCode()) % palette.size]
            }
        } else null

        val bgArgb = PerKeyStyleRepository.parseColorOrNull(piece?.bgHex)
            ?: when {
                spec.isAccent -> PerKeyStyleRepository.parseColorOrNull(pro.customEnterKeyBgHex) ?: activeTheme.accentArgb
                pastelBg != null && !spec.isActionStyle -> pastelBg
                spec.isActionStyle -> PerKeyStyleRepository.parseColorOrNull(pro.customActionKeyBgHex) ?: pastelBg ?: activeTheme.actionKeyBgArgb
                else -> PerKeyStyleRepository.parseColorOrNull(pro.customKeyBgHex) ?: activeTheme.keyBgArgb
            }

        val textArgb = PerKeyStyleRepository.parseColorOrNull(piece?.textHex)
            ?: PerKeyStyleRepository.parseColorOrNull(pro.customKeyTextHex)
            ?: if (pastelBg != null && !spec.isAccent) Color.rgb(0x18, 0x1D, 0x2E)
            else if (spec.isAccent) activeTheme.onAccentArgb else activeTheme.keyTextArgb

        val effShapeId = piece?.shapeId.orEmpty()
        val effFinishId = piece?.materialId.orEmpty()
        val effOpacity = piece?.opacityPercent?.takeIf { it >= 0 } ?: pro.keyOpacityPercent
        val effImageFile = piece?.bgImageFile.orEmpty()

        val isSculpted3D = KeyShapeStyle.fromId(effShapeId.ifBlank { settings.keyShapeId }) == KeyShapeStyle.SCULPTED_CUBE_3D
        val widthWeight = (spec.weight * (piece?.widthScale ?: 1f)).coerceIn(0.45f, 4.5f)
        val touchCell = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                widthWeight
            )
            val hGapDp = settings.keyHorizontalGapDp.coerceIn(0, 6)
            val vGapDp = settings.keyVerticalGapDp.coerceIn(0, 6)
            setPadding(dp(hGapDp), dp(vGapDp), dp(hGapDp), dp(vGapDp))
            clipChildren = false
            clipToPadding = false
            isClickable = true
            isFocusable = false
        }

        val normalBg = makeKeyBackground(
            fillArgb = bgArgb,
            isPressed = false,
            isAccent = spec.isAccent,
            shapeOverrideId = effShapeId,
            finishOverrideId = effFinishId,
            opacityPercent = effOpacity,
            pieceImageFile = effImageFile
        )
        val pressedBg = if (settings.stealthPrivacyMode) normalBg else makeKeyBackground(
            fillArgb = activeTheme.keyPressedBgArgb,
            isPressed = true,
            isAccent = spec.isAccent,
            shapeOverrideId = effShapeId,
            finishOverrideId = effFinishId,
            opacityPercent = 100,
            pieceImageFile = ""
        )
        val rippleRad = if (settings.keyCornerRadiusDp >= 0) dp(settings.keyCornerRadiusDp.coerceIn(0, 22)).toFloat() else dp(8).toFloat()
        // توهج ساطع خاص بالمربع المستهدف نفسه (أعلى سطوعاً من موجة الوهج الدائرية المحيطة)
        val targetHighlightColor = Color.argb(
            255,
            ((Color.red(activeTheme.accentArgb) * 2 + 255) / 3).coerceIn(0, 255),
            ((Color.green(activeTheme.accentArgb) * 2 + 255) / 3).coerceIn(0, 255),
            ((Color.blue(activeTheme.accentArgb) * 2 + 255) / 3).coerceIn(0, 255)
        )
        val rippleOverlay = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = rippleRad
                setColor(targetHighlightColor)
            }
            alpha = 0f
            visibility = View.INVISIBLE
        }
        val keyCap = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
            if (isSculpted3D && Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            }
            background = normalBg
            if (piece != null) {
                scaleY = piece.heightScale.coerceIn(0.75f, 1.25f)
                translationX = piece.offsetXDp * resources.displayMetrics.density
                translationY = piece.offsetYDp * resources.displayMetrics.density
            }
        }
        if (isSculpted3D) {
            activeCubeViews.add(keyCap)
        }
        keyCap.addView(rippleOverlay)
        touchCell.addView(keyCap)

        val vectorIconRes: Int? = when (spec.action) {
            KeyAction.EMOJI_TOGGLE -> R.drawable.ic_kb_emoji
            KeyAction.BACKSPACE -> R.drawable.ic_kb_backspace
            KeyAction.SHIFT -> if (currentLanguage == KeyboardLanguage.ENGLISH) {
                if (isShifted || isCapsLocked) R.drawable.ic_kb_shift_filled else R.drawable.ic_kb_shift
            } else null
            KeyAction.ENTER -> if (spec.label == "⏎") R.drawable.ic_kb_enter else null
            else -> null
        }

        var iconView: ImageView? = null
        var labelView: TextView? = null

        if (vectorIconRes != null) {
            iconView = ImageView(this).apply {
                setImageResource(vectorIconRes)
                setColorFilter(textArgb)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER)
            }
            keyCap.addView(iconView)
        } else {
            val isElevatedGlyph = spec.label in setOf("\"", "'", "*", "^", "`")
            labelView = TextView(this).apply {
                text = spec.label
                setTextColor(textArgb)
                gravity = Gravity.CENTER
                includeFontPadding = false
                typeface = if (pastelBg != null || KeyMaterialFinish.fromId(effFinishId.ifBlank { settings.keyMaterialFinishId }) == KeyMaterialFinish.PLUSH_FUR) {
                    Typeface.create(resolveActiveTypeface(), Typeface.BOLD)
                } else {
                    resolveActiveTypeface()
                }
                if (isElevatedGlyph) {
                    setPadding(0, dp(4), 0, 0)
                }
                setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    when {
                        spec.action == KeyAction.SPACE -> 12f
                        spec.label.length > 2 -> 11.5f
                        isNumberRow -> 15.5f
                        else -> settings.keyFontSizeSp.coerceIn(15, 24).toFloat()
                    }
                )
                maxLines = 1
                if (spec.label.length > 2) {
                    ellipsize = TextUtils.TruncateAt.END
                }
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                if (settings.illuminatedKeyboardMode && !settings.stealthPrivacyMode) {
                    setShadowLayer(
                        dp(4).toFloat(),
                        0f,
                        0f,
                        Color.argb(if (activeTheme.isDark) 215 else 155, Color.red(activeTheme.accentArgb), Color.green(activeTheme.accentArgb), Color.blue(activeTheme.accentArgb))
                    )
                } else if (isSculpted3D) {
                    when (activeTheme.id) {
                        KeyboardThemes.CUBE_FROSTED_CRYSTAL.id ->
                            setShadowLayer(dp(3).toFloat(), 0f, 0f, Color.argb(140, 145, 224, 255))
                        KeyboardThemes.CUBE_CARBON_EMERALD.id ->
                            setShadowLayer(dp(3).toFloat(), 0f, 0f, Color.argb(135, 16, 185, 129))
                        KeyboardThemes.CUBE_OBSIDIAN_GOLD.id ->
                            setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), if (spec.isAccent) Color.argb(75, 255, 245, 200) else Color.argb(200, 0, 0, 0))
                        KeyboardThemes.CUBE_WARM_CERAMIC.id ->
                            setShadowLayer(dp(1).toFloat(), 0f, dp(1).toFloat(), Color.argb(95, 255, 255, 255))
                        else ->
                            setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), if (activeTheme.isDark) Color.argb(165, 0, 0, 0) else Color.argb(65, 255, 255, 255))
                    }
                }
            }
            if (settings.ghostKeysMode && currentLayer == KeyboardLayer.LETTERS && spec.action == KeyAction.CHAR) {
                labelView.alpha = 0.15f
            }
            keyCap.addView(labelView)
        }

        val firstHint = spec.popupVariants.firstOrNull()
        val isRedundantDigitHint = settings.showNumberRow &&
            firstHint != null && firstHint.length == 1 && firstHint[0].isDigit()
        if (!suppressPopups && spec.showCornerHint && firstHint != null && !isRedundantDigitHint) {
            val hint = TextView(this).apply {
                text = firstHint
                setTextColor(if (pastelBg != null) Color.rgb(0x3F, 0x43, 0x68) else activeTheme.secondaryTextArgb)
                alpha = 0.68f
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                ).apply {
                    topMargin = dp(2)
                    marginEnd = dp(4)
                }
            }
            keyCap.addView(hint)
        }

        var longPressTriggered = false
        var isRepeatingBackspace = false
        var spaceDownX = 0f
        var spaceLastCursorX = 0f
        var spaceSwiped = false
        var spaceCursorMode = false
        var downSoundPlayed = false
        val spaceSwipeStepPx = dp(40).toFloat()
        val spaceCursorStepPx = dp(14).toFloat()

        val repeatBackspaceRunnable = object : Runnable {
            override fun run() {
                if (!isRepeatingBackspace) return
                handleBackspace()
                mainHandler.postDelayed(this, 55L)
            }
        }

        val longPressRunnable = Runnable {
            if (spec.action == KeyAction.BACKSPACE) {
                longPressTriggered = true
                isRepeatingBackspace = true
                handleBackspace()
                mainHandler.postDelayed(repeatBackspaceRunnable, 55L)
            } else if (spec.action == KeyAction.SPACE && panelMode == PanelMode.NONE && !spaceSwiped) {
                longPressTriggered = true
                spaceCursorMode = true
                spaceLastCursorX = spaceDownX
                performKeyHaptic(touchCell)
            } else if (!suppressPopups && spec.popupVariants.isNotEmpty()) {
                longPressTriggered = true
                dismissKeyPreview()
                showVariantPopup(keyCap, spec.popupVariants)
            }
        }

        touchCell.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    longPressTriggered = false
                    isRepeatingBackspace = false
                    spaceDownX = event.rawX
                    spaceLastCursorX = event.rawX
                    spaceSwiped = false
                    spaceCursorMode = false
                    keyCap.background = pressedBg
                    keyCap.animate().cancel()
                    keyCap.animate()
                        .translationY(dp(1).toFloat())
                        .scaleX(0.98f)
                        .scaleY(0.98f)
                        .setDuration(35L)
                        .start()
                    val pressedFg = if (isSculpted3D && !spec.isAccent) textArgb else activeTheme.onAccentArgb
                    labelView?.setTextColor(pressedFg)
                    iconView?.setColorFilter(pressedFg)
                    performKeyHaptic(v)
                    playKeyClickSound(spec.action, xRatio = keyXRatio)
                    if (settings.neighborLightRipple && settings.glowIntensityLevel > 0 && !settings.stealthPrivacyMode && !isAcousticMaskedContext()) {
                        // إضاءة المربع المستهدف بسطوع أعلى بوضوح من الوهج الدائري المحيط وبحسب شدة التوهج المختارة
                        val targetKeyAlpha = when (settings.glowIntensityLevel) {
                            1 -> 0.52f
                            2 -> 0.72f
                            else -> 0.88f
                        }
                        rippleOverlay.animate().cancel()
                        rippleOverlay.visibility = View.VISIBLE
                        rippleOverlay.alpha = targetKeyAlpha
                        // إطلاق موجة وهج دائري ناعمة من مركز المفتاح المضغوط
                        val cx = touchCell.left + touchCell.width * 0.5f + (keysContainer?.paddingLeft ?: 0)
                        val cy = (parentRow?.top ?: 0) + touchCell.top + touchCell.height * 0.5f + (keysContainer?.paddingTop ?: 0)
                        glowOverlayView?.spawnCircularRipple(cx, cy, activeTheme.accentArgb)
                    }
                    if (!settings.stealthPrivacyMode && studioProState.tapFxId != "none") {
                        val parentRowFx = touchCell.parent as? View
                        val fxX = touchCell.left + touchCell.width * 0.5f + (keysContainer?.paddingLeft ?: 0)
                        val fxY = (parentRowFx?.top ?: 0) + touchCell.top + touchCell.height * 0.5f + (keysContainer?.paddingTop ?: 0)
                        glowOverlayView?.spawnTapParticles(fxX, fxY, activeTheme.accentArgb, studioProState.tapFxId)
                    }
                    downSoundPlayed = true
                    if (!suppressPopups && settings.keyPopupPreview && spec.action == KeyAction.CHAR) {
                        showKeyPreview(keyCap, spec.label)
                    }
                    mainHandler.postDelayed(longPressRunnable, 320L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (longPressTriggered && variantPopup != null && activeVariantList.isNotEmpty()) {
                        updateSelectedVariantByRawPos(event.rawX, event.rawY)
                    } else if (spec.action == KeyAction.SPACE && spaceCursorMode) {
                        val dx = event.rawX - spaceLastCursorX
                        if (abs(dx) >= spaceCursorStepPx) {
                            val steps = (dx / spaceCursorStepPx).toInt()
                            if (viewingClip != null) {
                                inlineCursorPos = (inlineCursorPos - steps).coerceIn(0, inlineInputBuffer.length)
                                activeInlineEditorView?.let { renderInlineEditorText(it, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...") }
                            } else {
                                val keyCode = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                                repeat(abs(steps)) { sendDownUpKeyEvents(keyCode) }
                            }
                            spaceLastCursorX += steps * spaceCursorStepPx
                        }
                    } else if (spec.action == KeyAction.SPACE && (panelMode == PanelMode.NONE || panelMode == PanelMode.TRANSLATOR) && !spaceSwiped && !spaceCursorMode) {
                        val deltaX = event.rawX - spaceDownX
                        if (abs(deltaX) >= spaceSwipeStepPx) {
                            mainHandler.removeCallbacks(longPressRunnable)
                            spaceSwiped = true
                            performKeyHaptic(v)
                            playKeyClickSound(KeyAction.SWITCH_LANG)
                            hasUserSelectedLanguage = true
                            currentLanguage = currentLanguage.toggle()
                            currentLayer = KeyboardLayer.LETTERS
                            isShifted = false
                            isCapsLocked = false
                            if (panelMode == PanelMode.TRANSLATOR) {
                                translatorCursorWord = null
                                zeroStringBuilder(inlineInputBuffer)
                            }
                            rebuildKeyboardUi()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.removeCallbacks(repeatBackspaceRunnable)
                    isRepeatingBackspace = false
                    keyCap.background = normalBg
                    keyCap.animate().cancel()
                    keyCap.animate()
                        .translationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(95L)
                        .setInterpolator(OvershootInterpolator(1.6f))
                        .start()
                    if (settings.neighborLightRipple && settings.glowIntensityLevel > 0 && !settings.stealthPrivacyMode && !isAcousticMaskedContext()) {
                        rippleOverlay.animate().cancel()
                        rippleOverlay.visibility = View.VISIBLE
                        rippleOverlay.alpha = when (settings.glowIntensityLevel) {
                            1 -> 0.42f
                            2 -> 0.58f
                            else -> 0.72f
                        }
                        rippleOverlay.animate()
                            .alpha(0f)
                            .setDuration(145L)
                            .withEndAction { rippleOverlay.visibility = View.INVISIBLE }
                            .start()
                    }
                    labelView?.setTextColor(textArgb)
                    iconView?.setColorFilter(textArgb)
                    dismissKeyPreview()
                    if (longPressTriggered && variantPopup != null && activeVariantList.isNotEmpty()) {
                        val chosen = activeVariantList.getOrNull(selectedVariantIndex)
                        dismissPopups()
                        if (chosen != null) {
                            performKeyHaptic(v)
                            playKeyClickSound(KeyAction.CHAR)
                            commitCharacter(chosen)
                        }
                    } else if (!longPressTriggered && !spaceSwiped && !spaceCursorMode) {
                        handleKeyPress(spec, playSound = !downSoundPlayed)
                    }
                    downSoundPlayed = false
                    spaceSwiped = false
                    spaceCursorMode = false
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.removeCallbacks(repeatBackspaceRunnable)
                    isRepeatingBackspace = false
                    spaceSwiped = false
                    spaceCursorMode = false
                    downSoundPlayed = false
                    rippleOverlay.animate().cancel()
                    rippleOverlay.alpha = 0f
                    rippleOverlay.visibility = View.INVISIBLE
                    keyCap.background = normalBg
                    keyCap.animate().cancel()
                    keyCap.animate()
                        .translationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(95L)
                        .setInterpolator(OvershootInterpolator(1.6f))
                        .start()
                    labelView?.setTextColor(textArgb)
                    iconView?.setColorFilter(textArgb)
                    dismissPopups()
                    true
                }

                else -> true
            }
        }
        return touchCell
    }

    private fun isStandardArabicSuggestionsAllowed(): Boolean {
        if (currentLanguage != KeyboardLanguage.ARABIC) return true
        return arabicStyleMode == ArabicStyleMode.NORMAL &&
            settings.arabicLayoutId != ArabicLayoutPreset.DOTLESS_ARABIC.id
    }

    private fun isAcousticMaskedContext(): Boolean {
        return inputFieldMode == InputFieldMode.PASSWORD ||
            panelMode == PanelMode.PASSWORDS ||
            panelMode == PanelMode.CRYPTO_TOOL ||
            panelMode == PanelMode.CRYPTO_SET_RAM_KEY
    }

    private fun playKeyClickSound(
        action: KeyAction,
        xRatio: Float = 0.5f
    ) {
        if (!settings.soundEnabled) return
        val masked = isAcousticMaskedContext()

        val baseSid = customSoundIds[settings.soundStyleId]
        val specialSid = if (!masked) {
            when (action) {
                KeyAction.SPACE -> packSpaceSoundIds[settings.soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                    ?: soundSpaceId.takeIf { it != 0 && it in loadedSoundIds }
                KeyAction.BACKSPACE -> packBackspaceSoundIds[settings.soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                    ?: soundBackspaceId.takeIf { it != 0 && it in loadedSoundIds }
                KeyAction.ENTER -> packEnterSoundIds[settings.soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                    ?: soundEnterId.takeIf { it != 0 && it in loadedSoundIds }
                else -> null
            }
        } else null
        val sid = specialSid ?: baseSid
        val sp = soundPool
        if (sp != null && sid != null && sid in loadedSoundIds) {
            if (masked) {
                // وضع التمويه الصوتي الأمني: نبرة ومستوى صوت موحّدان تماماً بلا توزيع مكاني لمنع تمييز المفاتيح بالصوت
                if (lastSoundStreamId != 0) runCatching { sp.stop(lastSoundStreamId) }
                lastSoundStreamId = runCatching { sp.play(sid, 0.30f, 0.30f, 1, 0, 1.0f) }.getOrDefault(0)
                return
            }

            val now = SystemClock.elapsedRealtime()
            val dtMs = if (lastKeySoundTimeMs > 0L) (now - lastKeySoundTimeMs).coerceAtLeast(0L) else 500L
            lastKeySoundTimeMs = now

            // التفاعل مع سرعة الكتابة: صوت أعمق وأوضح في الكتابة الهادئة، وأنعم وأخف في الكتابة السريعة جداً
            val (velVol, velPitchOffset) = when {
                dtMs < 110L -> 0.72f to 0.03f
                dtMs < 220L -> 0.86f to 0.01f
                else -> 1.00f to 0.00f
            }

            // شخصية صوتية مميزة لمفاتيح المسافة والمسح والإدخال
            val (actionPitch, actionVol) = if (specialSid != null) {
                when (action) {
                    KeyAction.SPACE -> 1.00f to 1.12f
                    KeyAction.BACKSPACE -> 1.00f to 1.06f
                    KeyAction.ENTER -> 1.00f to 1.10f
                    else -> 1.00f to 1.00f
                }
            } else {
                when (action) {
                    KeyAction.SPACE -> 0.86f to 1.08f
                    KeyAction.BACKSPACE -> 0.90f to 0.96f
                    KeyAction.ENTER -> 1.08f to 1.06f
                    else -> 1.00f to 1.00f
                }
            }

            // تنويع فيزيائي حي دقيق لمنع التكرار الآلي الممل
            val pitchJitter = 0.965f + Random.nextFloat() * 0.07f
            val volJitter = 0.95f + Random.nextFloat() * 0.10f

            // توزيع صوتي مكاني مجسّم (Stereo Panning) حسب موقع المفتاح الأفقي
            val pan = (xRatio.coerceIn(0f, 1f) - 0.5f) * 0.56f
            val leftGain = (1f - pan).coerceIn(0.65f, 1.15f)
            val rightGain = (1f + pan).coerceIn(0.65f, 1.15f)

            val baseVol = (0.56f * velVol * actionVol * volJitter).coerceIn(0.18f, 0.85f)
            val finalPitch = ((actionPitch + velPitchOffset) * pitchJitter).coerceIn(0.70f, 1.45f)
            if (lastSoundStreamId != 0) runCatching { sp.stop(lastSoundStreamId) }
            lastSoundStreamId = runCatching {
                sp.play(sid, (baseVol * leftGain).coerceAtMost(1f), (baseVol * rightGain).coerceAtMost(1f), 1, 0, finalPitch)
            }.getOrDefault(0)
            return
        }
        val effect = when {
            masked -> AudioManager.FX_KEYPRESS_STANDARD
            action == KeyAction.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            action == KeyAction.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
            action == KeyAction.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        runCatching { audioManager?.playSoundEffect(effect, -1f) }
    }

    private fun updateSuggestionStrip() {
        suggestionJob?.cancel()
        if (currentLayer == KeyboardLayer.NUMPAD || inputFieldMode == InputFieldMode.PASSWORD) {
            var needsToolbarRefresh = false
            if (inlineMathResult != null) {
                inlineMathResult = null
                needsToolbarRefresh = true
            }
            if (currentSuggestions.isNotEmpty()) {
                currentSuggestions = emptyList()
                currentSuggestionPrefix = ""
                needsToolbarRefresh = true
            }
            if (needsToolbarRefresh) buildToolbar()
            return
        }
        val before = if (panelMode == PanelMode.TRANSLATOR) {
            inlineInputBuffer.toString().takeLast(44)
        } else {
            currentInputConnection?.getTextBeforeCursor(44, 0)?.toString().orEmpty()
        }
        val mathVal = if (panelMode == PanelMode.NONE) {
            OfflineSuggestionEngine.evaluateInlineMath(before)
        } else null
        if (mathVal != inlineMathResult) {
            inlineMathResult = mathVal
            buildToolbar()
        }
        if (mathVal != null) return

        val allow = settings.suggestionsEnabled &&
            (panelMode == PanelMode.NONE || panelMode == PanelMode.TRANSLATOR) &&
            inputFieldMode == InputFieldMode.TEXT &&
            (currentLanguage != KeyboardLanguage.ARABIC || arabicStyleMode == ArabicStyleMode.NORMAL)
        if (!allow) {
            if (currentSuggestions.isNotEmpty()) {
                currentSuggestions = emptyList()
                currentSuggestionPrefix = ""
                buildToolbar()
            }
            return
        }
        showToolbarOverride = false
        suggestionJob = serviceScope.launch {
            delay(18L)
            val computed = withContext(Dispatchers.Default) {
                val endsWithSpace = before.isEmpty() || before.last().isWhitespace()
                val words = before.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                val prefix = if (endsWithSpace) "" else words.lastOrNull().orEmpty()
                val prevWord = if (endsWithSpace) words.lastOrNull() else if (words.size >= 2) words[words.size - 2] else null
                val prevWord2 = if (endsWithSpace) {
                    if (words.size >= 2) words[words.size - 2] else null
                } else {
                    if (words.size >= 3) words[words.size - 3] else null
                }
                val list = OfflineSuggestionEngine.suggest(
                    context = applicationContext,
                    prefix = prefix,
                    previousWord = prevWord,
                    previousWord2 = prevWord2,
                    limit = 5,
                    arabicLayoutId = settings.arabicLayoutId
                )
                prefix to list
            }
            if (computed.second != currentSuggestions || computed.first != currentSuggestionPrefix) {
                currentSuggestionPrefix = computed.first
                currentSuggestions = computed.second
                buildToolbar()
            }
        }
    }

    private fun handleKeyPress(spec: KeySpec, playSound: Boolean = true) {
        if (playSound) playKeyClickSound(spec.action)
        when (spec.action) {
            KeyAction.CHAR, KeyAction.SPACE -> commitCharacter(spec.output)
            KeyAction.BACKSPACE -> handleBackspace()
            KeyAction.ENTER -> handleEnterOrImeAction()
            KeyAction.SHIFT -> {
                val now = System.currentTimeMillis()
                if (isCapsLocked) {
                    isCapsLocked = false
                    isShifted = false
                } else if (isShifted && (now - lastShiftTapTime) <= 350L) {
                    isCapsLocked = true
                    isShifted = true
                } else {
                    isShifted = !isShifted
                    isCapsLocked = false
                }
                lastShiftTapTime = now
                buildKeyRows()
            }

            KeyAction.SWITCH_LANG -> {
                hasUserSelectedLanguage = true
                currentLanguage = currentLanguage.toggle()
                currentLayer = KeyboardLayer.LETTERS
                isShifted = false
                isCapsLocked = false
                if (panelMode == PanelMode.TRANSLATOR) {
                    translatorCursorWord = null
                    zeroStringBuilder(inlineInputBuffer)
                    buildInlinePanel()
                }
                buildKeyRows()
            }

            KeyAction.EMOJI_TOGGLE -> {
                if (panelMode == PanelMode.EMOJI) {
                    clearTransientInlineState()
                } else {
                    clearTransientInlineState()
                    panelMode = PanelMode.EMOJI
                }
                rebuildKeyboardUi()
            }

            KeyAction.SYMBOLS_TOGGLE -> {
                currentLayer = if (currentLayer == KeyboardLayer.LETTERS) {
                    KeyboardLayer.SYMBOLS_1
                } else {
                    KeyboardLayer.LETTERS
                }
                isShifted = false
                isCapsLocked = false
                buildKeyRows()
            }

            KeyAction.SYMBOLS_MORE -> {
                currentLayer = if (currentLayer == KeyboardLayer.SYMBOLS_1) {
                    KeyboardLayer.SYMBOLS_2
                } else {
                    KeyboardLayer.SYMBOLS_1
                }
                buildKeyRows()
            }

            KeyAction.NUMPAD_TOGGLE -> {
                currentLayer = if (currentLayer == KeyboardLayer.NUMPAD) {
                    KeyboardLayer.LETTERS
                } else {
                    KeyboardLayer.NUMPAD
                }
                isShifted = false
                isCapsLocked = false
                if (currentLayer == KeyboardLayer.NUMPAD) {
                    currentSuggestions = emptyList()
                    currentSuggestionPrefix = ""
                }
                buildToolbar()
                buildKeyRows()
            }

            KeyAction.NUMPAD_DIGITS_TOGGLE -> {
                numpadArabicDigits = !numpadArabicDigits
                buildToolbar()
                buildKeyRows()
            }
        }
    }

    private fun isWaitingForInlinePin(): Boolean {
        return panelMode == PanelMode.CRYPTO_SET_RAM_KEY ||
            (panelMode == PanelMode.PASSWORDS &&
                !vaultLock.isVaultUnlocked && vaultLock.hasPinConfigured)
    }

    private fun commitCharacter(text: String) {
        when {
            isWaitingForInlinePin() -> {
                inlinePinBuffer.append(text)
                buildInlinePanel()
            }

            panelMode == PanelMode.TRANSLATOR -> {
                inlineInputBuffer.append(text)
                buildInlinePanel()
                updateSuggestionStrip()
            }

            panelMode == PanelMode.CRYPTO_TOOL && decryptedPreviewText == null -> {
                inlineInputBuffer.append(text)
                buildInlinePanel()
            }

            editingPasswordEntry != null -> {
                val target = when (editingPasswordField) {
                    0 -> pwEditTitle
                    1 -> pwEditUser
                    else -> pwEditPass
                }
                target.append(text)
                buildInlinePanel()
            }

            viewingClip != null -> {
                val pos = inlineCursorPos.coerceIn(0, inlineInputBuffer.length)
                inlineInputBuffer.insert(pos, text)
                inlineCursorPos = pos + text.length
                val tv = activeInlineEditorView
                if (tv != null) {
                    renderInlineEditorText(tv, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...")
                } else {
                    buildInlinePanel()
                }
            }

            panelMode == PanelMode.PASSWORDS && vaultLock.isVaultUnlocked && isSearchingVault -> {
                inlineInputBuffer.append(text)
                buildInlinePanel()
            }

            else -> {
                val out = if (currentLanguage == KeyboardLanguage.ARABIC &&
                    inputFieldMode == InputFieldMode.TEXT &&
                    arabicStyleMode != ArabicStyleMode.NORMAL
                ) {
                    ArabicDecorators.transformChar(text, arabicStyleMode)
                } else {
                    text
                }
                if (out == " " && inputFieldMode == InputFieldMode.TEXT &&
                    isStandardArabicSuggestionsAllowed()
                ) {
                    val ic = currentInputConnection
                    val beforeSpace = ic?.getTextBeforeCursor(60, 0)?.toString().orEmpty()
                    val endsWithToken = beforeSpace.isNotEmpty() && !beforeSpace.last().isWhitespace()
                    val ws = beforeSpace.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                    val lastW = ws.lastOrNull()
                    val p1 = if (ws.size >= 2) ws[ws.size - 2] else null
                    val p2 = if (ws.size >= 3) ws[ws.size - 3] else null
                    if (endsWithToken && lastW != null && ic != null) {
                        val expanded = OfflineSuggestionEngine.resolveShortcut(
                            applicationContext,
                            lastW,
                            settings.medicalPackEnabled
                        )
                        if (expanded != null) {
                            val inserted = "$expanded "
                            ic.deleteSurroundingText(lastW.length, 0)
                            ic.commitText(inserted, 1)
                            lastAutoReplace = AutoReplaceRecord(lastW, inserted)
                            updateSuggestionStrip()
                            return
                        }
                        if (settings.suggestionsEnabled && lastW !in sessionProtectedWords) {
                            val corrected = OfflineSuggestionEngine.autoCorrectWord(
                                context = applicationContext,
                                word = lastW,
                                previousWord = p1,
                                previousWord2 = p2,
                                arabicLayoutId = settings.arabicLayoutId
                            )
                            if (corrected != null && corrected != lastW) {
                                val inserted = "$corrected "
                                ic.deleteSurroundingText(lastW.length, 0)
                                ic.commitText(inserted, 1)
                                lastAutoReplace = AutoReplaceRecord(lastW, inserted)
                                serviceScope.launch(Dispatchers.IO) {
                                    OfflineSuggestionEngine.learnCommittedWord(applicationContext, corrected, p1, p2)
                                }
                                updateSuggestionStrip()
                                return
                            }
                        }
                    }
                    lastAutoReplace = null
                    if (settings.suggestionsEnabled && lastW != null) {
                        serviceScope.launch(Dispatchers.IO) {
                            OfflineSuggestionEngine.learnCommittedWord(applicationContext, lastW, p1, p2)
                        }
                    }
                } else {
                    lastAutoReplace = null
                }
                currentInputConnection?.commitText(out, 1)
                updateSuggestionStrip()
            }
        }

        if (isShifted && !isCapsLocked && currentLanguage == KeyboardLanguage.ENGLISH) {
            isShifted = false
            buildKeyRows()
        }
    }

    private fun handleBackspace() {
        when {
            isWaitingForInlinePin() -> {
                if (inlinePinBuffer.isNotEmpty()) {
                    inlinePinBuffer.deleteCharAt(inlinePinBuffer.length - 1)
                    buildInlinePanel()
                }
            }

            editingPasswordEntry != null -> {
                val target = when (editingPasswordField) {
                    0 -> pwEditTitle
                    1 -> pwEditUser
                    else -> pwEditPass
                }
                if (target.isNotEmpty()) {
                    target.deleteCharAt(target.length - 1)
                    buildInlinePanel()
                }
            }

            viewingClip != null -> {
                val pos = inlineCursorPos.coerceIn(0, inlineInputBuffer.length)
                if (pos > 0) {
                    inlineInputBuffer.deleteCharAt(pos - 1)
                    inlineCursorPos = pos - 1
                    val tv = activeInlineEditorView
                    if (tv != null) {
                        renderInlineEditorText(tv, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...")
                    } else {
                        buildInlinePanel()
                    }
                }
            }

            panelMode == PanelMode.TRANSLATOR ||
                (panelMode == PanelMode.CRYPTO_TOOL && decryptedPreviewText == null) ||
                (panelMode == PanelMode.PASSWORDS && vaultLock.isVaultUnlocked && isSearchingVault) -> {
                if (inlineInputBuffer.isNotEmpty()) {
                    inlineInputBuffer.deleteCharAt(inlineInputBuffer.length - 1)
                    buildInlinePanel()
                    if (panelMode == PanelMode.TRANSLATOR) {
                        updateSuggestionStrip()
                    }
                }
            }

            else -> {
                val ic = currentInputConnection ?: return
                val undoRec = lastAutoReplace
                if (undoRec != null) {
                    val tail = ic.getTextBeforeCursor(undoRec.inserted.length, 0)?.toString()
                    lastAutoReplace = null
                    if (tail == undoRec.inserted) {
                        ic.deleteSurroundingText(undoRec.inserted.length, 0)
                        ic.commitText(undoRec.original, 1)
                        sessionProtectedWords.add(undoRec.original)
                        serviceScope.launch(Dispatchers.IO) {
                            OfflineSuggestionEngine.acceptUserWord(applicationContext, undoRec.original)
                        }
                        mainHandler.postDelayed({ updateSuggestionStrip() }, 30L)
                        return
                    }
                }
                val selected = ic.getSelectedText(0)
                if (!selected.isNullOrEmpty()) {
                    ic.commitText("", 1)
                } else {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                }
                mainHandler.postDelayed({ updateSuggestionStrip() }, 30L)
            }
        }
    }

    private fun handleEnterOrImeAction() {
        when {
            panelMode == PanelMode.CRYPTO_SET_RAM_KEY -> activateInlineRamKey()
            isWaitingForInlinePin() -> verifyInlinePin()
            panelMode == PanelMode.TRANSLATOR -> {
                val q = inlineInputBuffer.toString().trim()
                val tr = if (q.isNotEmpty()) OfflineTranslatorEngine.translate(applicationContext, q) else null
                if (tr != null) {
                    commitTranslatorResult(tr.target)
                }
            }
            editingPasswordEntry != null -> {
                editingPasswordField = (editingPasswordField + 1) % 3
                buildInlinePanel()
            }
            viewingClip != null -> {
                val pos = inlineCursorPos.coerceIn(0, inlineInputBuffer.length)
                inlineInputBuffer.insert(pos, "\n")
                inlineCursorPos = pos + 1
                val tv = activeInlineEditorView
                if (tv != null) {
                    renderInlineEditorText(tv, inlineInputBuffer, inlineCursorPos, "اكتب لتعديل النص...")
                } else {
                    buildInlinePanel()
                }
            }
            panelMode == PanelMode.CRYPTO_TOOL && inlineInputBuffer.isNotEmpty() -> runInlineEncrypt()
            else -> {
                lastAutoReplace = null
                val ic = currentInputConnection ?: return
                if (settings.suggestionsEnabled && inputFieldMode == InputFieldMode.TEXT) {
                    val beforeEnter = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
                    val ws = beforeEnter.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                    val lastW = ws.lastOrNull()
                    if (lastW != null) {
                        val p1 = if (ws.size >= 2) ws[ws.size - 2] else null
                        val p2 = if (ws.size >= 3) ws[ws.size - 3] else null
                        serviceScope.launch(Dispatchers.IO) {
                            OfflineSuggestionEngine.learnCommittedWord(applicationContext, lastW, p1, p2)
                        }
                    }
                }
                if (currentImeAction != ImeActionType.ENTER) {
                    val handled = ic.performEditorAction(currentImeAction.editorActionId)
                    if (!handled) {
                        ic.commitText("\n", 1)
                    }
                } else {
                    ic.commitText("\n", 1)
                }
            }
        }
    }

    private fun showKeyPreview(anchor: View, label: String) {
        dismissKeyPreview()
        val tv = TextView(this).apply {
            text = label
            setTextColor(activeTheme.popupTextArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = resolveActiveTypeface()
            gravity = Gravity.CENTER
            background = roundedRect(activeTheme.popupBgArgb, dp(12).toFloat(), activeTheme.accentArgb)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        val popup = PopupWindow(tv, dp(46), dp(52), false).apply {
            isTouchable = false
            isClippingEnabled = false
        }
        val xOffset = (anchor.width - dp(46)) / 2
        val yOffset = -(anchor.height + dp(56))
        runCatching { popup.showAsDropDown(anchor, xOffset, yOffset) }
        keyPreviewPopup = popup
    }

    private fun updateSelectedVariantByRawPos(rawX: Float, rawY: Float) {
        if (activeVariantViews.isEmpty()) return
        var hitIdx = -1
        var bestIdx = selectedVariantIndex
        var bestDistSq = Float.MAX_VALUE
        val loc = IntArray(2)
        val pad = dp(3).toFloat()
        activeVariantViews.forEachIndexed { idx, tv ->
            tv.getLocationOnScreen(loc)
            val left = loc[0] - pad
            val top = loc[1] - pad
            val right = loc[0] + tv.width + pad
            val bottom = loc[1] + tv.height + pad
            if (rawX in left..right && rawY in top..bottom) {
                hitIdx = idx
            }
            val centerX = loc[0] + tv.width / 2f
            val centerY = loc[1] + tv.height / 2f
            val dx = rawX - centerX
            val dy = rawY - centerY
            val distSq = dx * dx + dy * dy
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestIdx = idx
            }
        }
        val targetIdx = if (hitIdx >= 0) hitIdx else bestIdx
        if (targetIdx != selectedVariantIndex) {
            selectedVariantIndex = targetIdx
            applyVariantHighlight()
            activeVariantViews.getOrNull(targetIdx)?.let { performKeyHaptic(it) }
        }
    }

    private fun applyVariantHighlight() {
        activeVariantViews.forEachIndexed { idx, tv ->
            val selected = idx == selectedVariantIndex
            tv.background = if (selected) {
                roundedRect(
                    fillArgb = activeTheme.accentArgb,
                    radiusPx = dp(8).toFloat(),
                    strokeArgb = activeTheme.onAccentArgb
                )
            } else {
                makeKeyBackground(activeTheme.keyBgArgb, isPressed = false, isAccent = false)
            }
            tv.setTextColor(if (selected) activeTheme.onAccentArgb else activeTheme.keyTextArgb)
            tv.scaleX = if (selected) 1.08f else 1f
            tv.scaleY = if (selected) 1.08f else 1f
            tv.elevation = if (selected) dp(3).toFloat() else 0f
        }
    }

    private fun showVariantPopup(anchor: View, variants: List<String>) {
        dismissPopups()
        activeVariantList = variants
        selectedVariantIndex = 0
        val createdViews = ArrayList<TextView>(variants.size)

        val screenW = resources.displayMetrics.widthPixels
        val maxCardWidth = (screenW - dp(20)).coerceAtLeast(dp(200))
        val primaryHeightDp = currentKeyHeightDp().coerceIn(34, 58)
        val tileHDp = (primaryHeightDp * 0.78f).toInt().coerceIn(30, 40)
        val tileWDp = (primaryHeightDp * 0.80f).toInt().coerceIn(32, 42)
        val tileH = dp(tileHDp)
        val tileW = dp(tileWDp)
        val tileGap = dp(3)
        val innerMaxRowW = (maxCardWidth - dp(18)).coerceAtLeast(tileW * 4)

        val maxColsByScreen = (innerMaxRowW / (tileW + tileGap * 2)).coerceIn(4, 6)
        val targetCols = when {
            variants.size <= maxColsByScreen -> variants.size
            variants.size <= maxColsByScreen * 2 -> ((variants.size + 1) / 2).coerceAtMost(maxColsByScreen)
            else -> maxColsByScreen
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = roundedRect(activeTheme.popupBgArgb, dp(16).toFloat(), activeTheme.accentArgb)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = dp(12).toFloat()
        }

        fun newGridRow(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = if (currentLanguage == KeyboardLanguage.ARABIC) {
                View.LAYOUT_DIRECTION_RTL
            } else {
                View.LAYOUT_DIRECTION_LTR
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, dp(2), 0, dp(2))
            }
        }

        val baseSp = (settings.keyFontSizeSp * 0.84f).coerceIn(14f, 18.5f)
        val multiSp = (settings.keyFontSizeSp * 0.70f).coerceIn(12f, 15f)
        var currentRow = newGridRow()
        var currentRowCount = 0
        var currentRowWidthEst = 0

        variants.forEach { variant ->
            val isWide = variant.length >= 2
            val btn = TextView(this).apply {
                text = variant
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isWide) multiSp else baseSp)
                typeface = Typeface.create(resolveActiveTypeface(), Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
                minWidth = tileW
                minHeight = tileH
                setPadding(if (isWide) dp(7) else dp(4), dp(2), if (isWide) dp(7) else dp(4), dp(2))
                layoutParams = LinearLayout.LayoutParams(
                    if (isWide) ViewGroup.LayoutParams.WRAP_CONTENT else tileW,
                    tileH
                ).apply {
                    setMargins(tileGap, 0, tileGap, 0)
                }
                setOnClickListener {
                    performKeyHaptic(it)
                    playKeyClickSound(KeyAction.CHAR)
                    commitCharacter(variant)
                    dismissPopups()
                }
            }
            val estW = if (isWide) {
                btn.measure(
                    View.MeasureSpec.makeMeasureSpec(innerMaxRowW, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(tileH, View.MeasureSpec.EXACTLY)
                )
                btn.measuredWidth.coerceAtLeast(tileW) + tileGap * 2
            } else {
                tileW + tileGap * 2
            }
            if (currentRowCount > 0 && (currentRowCount >= targetCols || currentRowWidthEst + estW > innerMaxRowW)) {
                card.addView(currentRow)
                currentRow = newGridRow()
                currentRowCount = 0
                currentRowWidthEst = 0
            }
            createdViews.add(btn)
            currentRow.addView(btn)
            currentRowCount++
            currentRowWidthEst += estW
        }
        if (currentRowCount > 0) {
            card.addView(currentRow)
        }

        activeVariantViews = createdViews
        applyVariantHighlight()

        card.measure(
            View.MeasureSpec.makeMeasureSpec(maxCardWidth, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val cardW = card.measuredWidth.coerceAtMost(maxCardWidth)
        val cardH = card.measuredHeight

        val anchorLoc = IntArray(2)
        anchor.getLocationOnScreen(anchorLoc)
        val desiredScreenX = (anchorLoc[0] + anchor.width / 2 - cardW / 2)
            .coerceIn(dp(8), (screenW - cardW - dp(8)).coerceAtLeast(dp(8)))
        val xOff = desiredScreenX - anchorLoc[0]
        val yOff = -(anchor.height + cardH + dp(8))

        val popup = PopupWindow(
            card,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            isClippingEnabled = true
            elevation = dp(12).toFloat()
        }
        runCatching { popup.showAsDropDown(anchor, xOff, yOff) }
        variantPopup = popup
    }

    private fun dismissKeyPreview() {
        runCatching { keyPreviewPopup?.dismiss() }
        keyPreviewPopup = null
    }

    private fun dismissPopups() {
        dismissKeyPreview()
        runCatching { variantPopup?.dismiss() }
        variantPopup = null
        activeVariantList = emptyList()
        activeVariantViews = emptyList()
        selectedVariantIndex = 0
    }

    private fun createToolbarChip(
        label: String,
        highlighted: Boolean,
        onClick: (View) -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            typeface = resolveActiveTypeface()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(if (highlighted) activeTheme.onAccentArgb else activeTheme.keyTextArgb)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = roundedRect(
                fillArgb = if (highlighted) activeTheme.accentArgb else activeTheme.keyBgArgb,
                radiusPx = dp(9).toFloat(),
                strokeArgb = if (highlighted) activeTheme.accentArgb else activeTheme.keyBorderArgb
            )
            setPadding(dp(8), dp(5), dp(8), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
            setOnClickListener(onClick)
        }
    }

    private fun makePanelText(text: String, sizeSp: Float, bold: Boolean, colorArgb: Int): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(colorArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            val activeTf = resolveActiveTypeface()
            typeface = if (bold) Typeface.create(activeTf, Typeface.BOLD) else activeTf
            setPadding(dp(4), dp(2), dp(4), dp(4))
        }
    }

    private fun roundedRect(fillArgb: Int, radiusPx: Float, strokeArgb: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillArgb)
            setStroke(dp(1), strokeArgb)
        }
    }

    private fun performKeyHaptic(view: View, styleOverride: KeySoundStyle? = null) {
        if (!settings.hapticFeedback) return
        val vib = vibrator
        if (!isAcousticMaskedContext() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vib != null && vib.hasVibrator()) {
            val style = styleOverride ?: KeySoundStyle.fromId(settings.soundStyleId)
            val (durationMs, amplitude) = when (style) {
                KeySoundStyle.SAMSUNG -> 10L to 105
                KeySoundStyle.WATER -> 8L to 70
                KeySoundStyle.REED_PEN -> 7L to 55
                KeySoundStyle.MEDICAL -> 10L to 85
                KeySoundStyle.WOOD -> 12L to 115
                KeySoundStyle.TASBIH -> 13L to 125
                KeySoundStyle.MECHANICAL -> 14L to 145
                KeySoundStyle.LUBED_THOCK -> 16L to 155
                KeySoundStyle.STONE_CHISEL -> 14L to 175
                KeySoundStyle.TYPEWRITER -> 12L to 190
                KeySoundStyle.FEMTO_LASER -> 8L to 95
                KeySoundStyle.BIO_NANO_VALVE -> 10L to 105
                KeySoundStyle.CRYO_MRI -> 13L to 120
                KeySoundStyle.BIOSENSOR_TELEMETRY -> 9L to 90
                KeySoundStyle.ULTRASOUND_GEL -> 11L to 85
                KeySoundStyle.OBSIDIAN_PULSE -> 14L to 150
                KeySoundStyle.LIQUID_QUARTZ -> 10L to 100
                KeySoundStyle.ALABASTER_BASALT -> 15L to 160
                KeySoundStyle.VELVET_PLASMA -> 12L to 110
                KeySoundStyle.OUD_PEARL -> 12L to 115
            }
            val played = runCatching {
                val amp = if (vib.hasAmplitudeControl()) amplitude else VibrationEffect.DEFAULT_AMPLITUDE
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amp))
                true
            }.getOrDefault(false)
            if (played) return
        }
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
