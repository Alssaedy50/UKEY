package com.example.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import com.example.data.OfflineSuggestionEngine
import com.example.data.PrivateClipboardRepository
import com.example.keyboard.ArabicDecorators
import com.example.keyboard.ArabicStyleMode
import com.example.keyboard.ImeActionType
import com.example.keyboard.KeyboardFontStyle
import com.example.keyboard.InputFieldMode
import com.example.keyboard.KeyAction
import com.example.keyboard.KeySpec
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardLayer
import com.example.keyboard.KeyboardLayouts
import com.example.keyboard.KeyboardThemeSpec
import com.example.keyboard.KeyboardThemes
import com.example.security.BiometricUnlockActivity
import com.example.security.VaultLockManager
import com.example.security.VaultLockState
import kotlin.math.abs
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
    private var currentImeAction: ImeActionType = ImeActionType.ENTER
    private var isShifted: Boolean = false
    private var isCapsLocked: Boolean = false
    private var lastShiftTapTime: Long = 0L
    private var hasUserSelectedLanguage: Boolean = false
    private var selectedEmojiCategory: Int = 0
    private val recentEmojis = ArrayDeque<String>()
    private var arabicStyleMode: ArabicStyleMode = ArabicStyleMode.NORMAL
    private var audioManager: AudioManager? = null
    private var suggestionBarContainer: LinearLayout? = null
    private var ibmArabicTypeface: Typeface? = null
    private var feedStatusBanner: String? = null

    private enum class PanelMode {
        NONE,
        CLIPBOARD_PLAIN,
        CLIPBOARD_ENCRYPTED,
        PASSWORDS,
        CRYPTO_TOOL,
        CRYPTO_SET_RAM_KEY,
        EMOJI,
        THEMES_AND_SETTINGS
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
    private var arabicTypeface: Typeface? = null

    override fun onCreate() {
        super.onCreate()
        prefsRepo = KeyboardPreferencesRepository(applicationContext)
        VaultLockManager.initialize(applicationContext)
        arabicTypeface = runCatching { ResourcesCompat.getFont(this, R.font.cairo) }.getOrNull()
        ibmArabicTypeface = runCatching { ResourcesCompat.getFont(this, R.font.ibm_plex_sans_arabic) }.getOrNull()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        serviceScope.launch(Dispatchers.IO) {
            OfflineSuggestionEngine.ensureLoaded(applicationContext)
        }

        serviceScope.launch {
            prefsRepo.settingsFlow.collectLatest { loaded ->
                val langChanged = settings.defaultLanguage != loaded.defaultLanguage
                settings = loaded
                activeTheme = KeyboardThemes.byId(loaded.themeId)
                if (langChanged && inputFieldMode == InputFieldMode.TEXT) {
                    currentLanguage = loaded.defaultLanguage
                }
                rebuildKeyboardUi()
            }
        }

        serviceScope.launch {
            VaultLockManager.state.collectLatest { lockState ->
                vaultLock = lockState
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
                plainClips = list
                if (panelMode == PanelMode.CLIPBOARD_PLAIN) buildInlinePanel()
            }
        }

        serviceScope.launch {
            PrivateClipboardRepository.encryptedClips.collectLatest { list ->
                encryptedClips = list
                if (panelMode == PanelMode.CLIPBOARD_ENCRYPTED) buildInlinePanel()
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
            setPadding(dp(2), dp(3), dp(2), dp(6))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(dp(2), dp(3), dp(2), dp(6) + navBottom)
            insets
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
            )
            setPadding(dp(4), dp(2), dp(4), dp(4))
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

        root.addView(toolbar)
        root.addView(suggBar)
        root.addView(panel)
        root.addView(keys)

        rootContainer = root
        toolbarContainer = toolbar
        panelContainer = panel
        keysContainer = keys

        rebuildKeyboardUi()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        dismissPopups()
        VaultLockManager.refreshState(applicationContext)
        if (KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
            KeyVaultManager.refresh(applicationContext)
            PrivateClipboardRepository.refreshAll(
                applicationContext,
                settings.optionalClipboardAutoDeleteMinutes
            )
            PasswordVaultRepository.loadIfUnlocked(applicationContext)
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
                currentLayer = KeyboardLayer.LETTERS
            }

            InputFieldMode.TEXT -> {
                currentLayer = KeyboardLayer.LETTERS
                if (!hasUserSelectedLanguage) {
                    currentLanguage = settings.defaultLanguage
                }
            }
        }

        clearTransientInlineState()
        rebuildKeyboardUi()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        dismissPopups()
        clearTransientInlineState()
    }

    override fun onDestroy() {
        super.onDestroy()
        dismissPopups()
        clearTransientInlineState()
        serviceScope.cancel()
    }

    private fun detectInputFieldMode(info: EditorInfo?): InputFieldMode {
        val inputType = info?.inputType ?: return InputFieldMode.TEXT
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (klass) {
            InputType.TYPE_CLASS_PHONE -> InputFieldMode.PHONE
            InputType.TYPE_CLASS_NUMBER -> {
                if (variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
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

    private fun rebuildKeyboardUi() {
        val root = rootContainer ?: return
        root.setBackgroundColor(activeTheme.boardBgArgb)
        updateNavigationBarTheme()
        buildToolbar()
        buildInlinePanel()
        buildKeyRows()
        updateSuggestionStrip()
    }

    private fun buildToolbar() {
        val toolbar = toolbarContainer ?: return
        toolbar.removeAllViews()
        toolbar.background = roundedRect(activeTheme.toolbarBgArgb, dp(12).toFloat(), activeTheme.keyBorderArgb)

        val clipBtn = createToolbarChip(
            label = "📋 الحافظة",
            highlighted = panelMode == PanelMode.CLIPBOARD_PLAIN || panelMode == PanelMode.CLIPBOARD_ENCRYPTED
        ) {
            performKeyHaptic(it)
            if (panelMode == PanelMode.CLIPBOARD_PLAIN || panelMode == PanelMode.CLIPBOARD_ENCRYPTED) {
                clearTransientInlineState()
            } else {
                clearTransientInlineState()
                if (KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
                    PrivateClipboardRepository.refreshAll(
                        applicationContext,
                        settings.optionalClipboardAutoDeleteMinutes
                    )
                }
                panelMode = PanelMode.CLIPBOARD_PLAIN
            }
            rebuildKeyboardUi()
        }

        val passBtn = createToolbarChip(
            label = "🔑 خزنة",
            highlighted = panelMode == PanelMode.PASSWORDS
        ) {
            performKeyHaptic(it)
            if (panelMode == PanelMode.PASSWORDS) {
                clearTransientInlineState()
            } else {
                clearTransientInlineState()
                VaultLockManager.refreshState(applicationContext)
                PasswordVaultRepository.loadIfUnlocked(applicationContext)
                panelMode = PanelMode.PASSWORDS
            }
            rebuildKeyboardUi()
        }

        val cryptoBtn = createToolbarChip(
            label = if (decryptSecondsLeft > 0) "🔐 فك (${decryptSecondsLeft}ث)" else "🔐 تشفير",
            highlighted = panelMode == PanelMode.CRYPTO_TOOL || panelMode == PanelMode.CRYPTO_SET_RAM_KEY
        ) {
            performKeyHaptic(it)
            if (panelMode == PanelMode.CRYPTO_TOOL || panelMode == PanelMode.CRYPTO_SET_RAM_KEY) {
                clearTransientInlineState()
            } else {
                clearTransientInlineState()
                if (KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
                    KeyVaultManager.refresh(applicationContext)
                }
                panelMode = PanelMode.CRYPTO_TOOL
            }
            rebuildKeyboardUi()
        }

        val themeBtn = createToolbarChip(
            label = "🎨",
            highlighted = panelMode == PanelMode.THEMES_AND_SETTINGS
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

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        val numpadBtn = createToolbarChip(
            label = "🔢",
            highlighted = currentLayer == KeyboardLayer.NUMPAD && panelMode == PanelMode.NONE
        ) {
            performKeyHaptic(it)
            clearTransientInlineState()
            currentLayer = if (currentLayer == KeyboardLayer.NUMPAD) {
                KeyboardLayer.LETTERS
            } else {
                KeyboardLayer.NUMPAD
            }
            isShifted = false
            isCapsLocked = false
            rebuildKeyboardUi()
        }

        toolbar.addView(numpadBtn)
        toolbar.addView(clipBtn)
        toolbar.addView(passBtn)
        toolbar.addView(cryptoBtn)
        toolbar.addView(spacer)
        toolbar.addView(themeBtn)
    }

    private fun updateSecureWindowFlag() {
        val win = window?.window ?: return
        val isSensitive = panelMode == PanelMode.PASSWORDS ||
            panelMode == PanelMode.CLIPBOARD_ENCRYPTED ||
            panelMode == PanelMode.CRYPTO_TOOL ||
            panelMode == PanelMode.CRYPTO_SET_RAM_KEY
        if (isSensitive) {
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            win.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun buildInlinePanel() {
        updateSecureWindowFlag()
        val panel = panelContainer ?: return
        panel.removeAllViews()
        if (panelMode == PanelMode.NONE) {
            panel.visibility = View.GONE
            keysContainer?.visibility = View.VISIBLE
            return
        }

        val replaceKeysWithPanel = panelMode == PanelMode.EMOJI ||
            panelMode == PanelMode.CLIPBOARD_PLAIN ||
            panelMode == PanelMode.THEMES_AND_SETTINGS ||
            (panelMode == PanelMode.CLIPBOARD_ENCRYPTED && vaultLock.isVaultUnlocked)
        keysContainer?.visibility = if (replaceKeysWithPanel) View.GONE else View.VISIBLE
        panel.visibility = View.VISIBLE
        panel.setPadding(dp(8), dp(6), dp(8), dp(6))
        panel.background = roundedRect(activeTheme.popupBgArgb, dp(12).toFloat(), activeTheme.accentArgb)
        (panel.layoutParams as? LinearLayout.LayoutParams)?.setMargins(dp(2), dp(4), dp(2), dp(4))

        when (panelMode) {
            PanelMode.CLIPBOARD_PLAIN, PanelMode.CLIPBOARD_ENCRYPTED -> buildClipboardPanel(panel)
            PanelMode.PASSWORDS -> buildPasswordsPanel(panel)
            PanelMode.CRYPTO_TOOL -> buildCryptoToolPanel(panel)
            PanelMode.CRYPTO_SET_RAM_KEY -> buildSetRamKeyPanel(panel)
            PanelMode.EMOJI -> buildEmojiPanel(panel)
            PanelMode.THEMES_AND_SETTINGS -> buildThemeSettingsPanel(panel)
            PanelMode.NONE -> Unit
        }
    }

    private fun buildEmojiPanel(panel: LinearLayout) {
        val categories = listOf(
            "🕒" to (if (recentEmojis.isNotEmpty()) recentEmojis.toList() else listOf("😊", "😂", "❤️", "👍", "🙏", "🔥", "🎉", "🌹")),
            "😀" to listOf(
                "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "😇", "🙂", "😉", "😍", "🥰",
                "😘", "😋", "😎", "🤩", "🥳", "😏", "😌", "😔", "😢", "😭", "😤", "😡", "🤔", "🫡",
                "🤗", "🤭", "🤫", "🤐", "😴", "🤒", "🤕", "😷"
            ),
            "❤️" to listOf(
                "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔", "❣️", "💕", "💞", "💓",
                "💗", "💖", "💘", "💝", "✨", "⭐", "🌟", "💫", "🔥", "💯", "✅", "❌", "⚠️", "🔒"
            ),
            "👍" to listOf(
                "👍", "👎", "👌", "🤌", "✌️", "🤞", "🤟", "🤘", "🤙", "👏", "🙌", "👐", "🤲", "🤝",
                "🙏", "💪", "✍️", "👋", "🤚", "🖐️", "✋", "🫶", "☝️", "👆", "👇", "👈", "👉", "👊"
            ),
            "🌹" to listOf(
                "🌹", "🌺", "🌸", "💐", "🌷", "🌻", "🌙", "☀️", "☁️", "🌧️", "⚡", "🎉", "🎊", "🎁",
                "🏆", "📌", "📎", "📝", "📚", "💻", "📱", "🔑", "🛡️", "☕", "🍵", "🕌", "🕋", "✨"
            ),
            "✦" to ArabicDecorators.decorativeSymbols
        )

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
        val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }
        val closeBtn = createToolbarChip("✕", highlighted = false) {
            clearTransientInlineState()
            rebuildKeyboardUi()
        }
        catRow.addView(spacer)
        catRow.addView(closeBtn)
        panel.addView(catRow)

        val emojis = categories.getOrElse(selectedEmojiCategory) { categories[1] }.second
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(210)
            ).apply { topMargin = dp(3) }
        }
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
                        while (recentEmojis.size > 16) recentEmojis.removeLast()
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

    private fun buildClipboardPanel(panel: LinearLayout) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
            panel.addView(
                makePanelText(
                    "الجهاز في وضع التشغيل المباشر — الحافظة الخاصة مقفلة حتى فتح قفل الجهاز.",
                    12f,
                    true,
                    activeTheme.popupTextArgb
                )
            )
            return
        }

        val isEncTab = panelMode == PanelMode.CLIPBOARD_ENCRYPTED

        // تبويبا الحافظة الخاصة: عادية | مشفرة
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tabRow.addView(
            createToolbarChip("نصوص عادية (${plainClips.size})", highlighted = !isEncTab) {
                panelMode = PanelMode.CLIPBOARD_PLAIN
                zeroStringBuilder(inlinePinBuffer)
                buildInlinePanel()
            }
        )
        tabRow.addView(
            createToolbarChip("🔒 نصوص مشفرة", highlighted = isEncTab) {
                panelMode = PanelMode.CLIPBOARD_ENCRYPTED
                VaultLockManager.refreshState(applicationContext)
                PrivateClipboardRepository.loadEncryptedIfUnlocked(
                    applicationContext,
                    settings.optionalClipboardAutoDeleteMinutes
                )
                buildInlinePanel()
            }
        )
        panel.addView(tabRow)

        // شريط حفظ النص المنسوخ حالياً من حافظة النظام كـ «عادي» أو «مشفر»
        val systemClip = VolatileSessionVault.readClipboardText(applicationContext)?.trim()
        if (!systemClip.isNullOrEmpty()) {
            val saveRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val preview = makePanelText(
                "منسوخ: ${systemClip.take(26)}${if (systemClip.length > 26) "…" else ""}",
                11f,
                false,
                activeTheme.keyTextArgb
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val savePlainBtn = createToolbarChip("حفظ كعادي", highlighted = false) {
                PrivateClipboardRepository.savePlainClip(applicationContext, systemClip)
                inlineStatusMessage = "تم الحفظ في النصوص العادية"
                buildInlinePanel()
            }
            val saveEncBtn = createToolbarChip("حفظ كمشفر 🔒", highlighted = true) {
                PrivateClipboardRepository.saveEncryptedClip(
                    context = applicationContext,
                    text = systemClip,
                    clearSystemClipboardAfterSave = settings.clearSystemClipboardAfterEncryptedSave
                )
                inlineStatusMessage = if (settings.clearSystemClipboardAfterEncryptedSave) {
                    "حُفظ مشفراً وتم تفريغ حافظة النظام"
                } else {
                    "تم الحفظ في الحافظة المشفرة"
                }
                buildInlinePanel()
            }
            saveRow.addView(preview)
            saveRow.addView(savePlainBtn)
            saveRow.addView(saveEncBtn)
            panel.addView(saveRow)
        }

        inlineStatusMessage?.let { msg ->
            panel.addView(makePanelText(msg, 11f, true, activeTheme.popupTextArgb))
        }

        if (isEncTab && !vaultLock.isVaultUnlocked) {
            buildVaultUnlockControls(panel, "الحافظة المشفرة مقفلة — افتح بالبصمة أو رمز PIN:")
            return
        }

        val clips = if (isEncTab) encryptedClips else plainClips
        if (clips.isEmpty()) {
            panel.addView(
                makePanelText(
                    if (isEncTab) "لا توجد نصوص مشفرة محفوظة بعد."
                    else "لا توجد نصوص محفوظة — انسخ أي نص واضغط «حفظ كعادي» أو «حفظ كمشفر».",
                    12f,
                    false,
                    activeTheme.keyTextArgb
                )
            )
            return
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(130)
            )
        }
        val listCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        clips.forEach { clip ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedRect(activeTheme.keyBgArgb, dp(10).toFloat(), activeTheme.keyBorderArgb)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            val textTv = TextView(this).apply {
                text = (if (clip.isPinned) "📌 " else "") + clip.content
                setTextColor(activeTheme.keyTextArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = arabicTypeface ?: Typeface.DEFAULT
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    performKeyHaptic(it)
                    // حقن مباشر في حقل الإدخال بدون تسريب للحافظة العامة
                    currentInputConnection?.commitText(clip.content, 1)
                }
            }

            val pinBtn = createToolbarChip(if (clip.isPinned) "مثبّت" else "تثبيت", highlighted = clip.isPinned) {
                PrivateClipboardRepository.togglePin(applicationContext, clip.id, encryptedTab = isEncTab)
            }
            val delBtn = createToolbarChip("✕", highlighted = false) {
                PrivateClipboardRepository.deleteClip(applicationContext, clip.id, encryptedTab = isEncTab)
            }

            row.addView(textTv)
            row.addView(pinBtn)
            row.addView(delBtn)
            listCol.addView(row)
        }

        scroll.addView(listCol)
        panel.addView(scroll)
    }

    private fun buildPasswordsPanel(panel: LinearLayout) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(applicationContext)) {
            panel.addView(
                makePanelText(
                    "خزنة كلمات المرور مقفلة في وضع التشغيل المباشر حتى فتح قفل الجهاز.",
                    12f,
                    true,
                    activeTheme.popupTextArgb
                )
            )
            return
        }

        if (!vaultLock.isVaultUnlocked) {
            buildVaultUnlockControls(panel, "خزنة كلمات المرور مقفلة — افتح بالبصمة أو رمز PIN:")
            return
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val searchHint = makePanelText(
            if (inlineInputBuffer.isEmpty()) "بحث سريع: اكتب باللوحة لتصفية الحسابات..."
            else "بحث: $inlineInputBuffer",
            12f,
            true,
            activeTheme.popupTextArgb
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val lockBtn = createToolbarChip("قفل 🔒", highlighted = false) {
            VaultLockManager.lockNow()
            zeroStringBuilder(inlineInputBuffer)
            buildInlinePanel()
        }
        headerRow.addView(searchHint)
        headerRow.addView(lockBtn)
        panel.addView(headerRow)

        val filtered = PasswordVaultRepository.search(inlineInputBuffer.toString())
        if (filtered.isEmpty()) {
            panel.addView(
                makePanelText(
                    if (savedPasswords.isEmpty()) "لا توجد كلمات مرور محفوظة بعد — أضفها من التطبيق الرئيسي."
                    else "لا توجد نتائج مطابقة للبحث.",
                    12f,
                    false,
                    activeTheme.keyTextArgb
                )
            )
            return
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(135)
            )
        }
        val listCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        filtered.forEach { entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedRect(activeTheme.keyBgArgb, dp(10).toFloat(), activeTheme.keyBorderArgb)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            infoCol.addView(makePanelText(entry.title, 12.5f, true, activeTheme.keyTextArgb))
            if (entry.username.isNotEmpty()) {
                infoCol.addView(makePanelText(entry.username, 10.5f, false, activeTheme.secondaryTextArgb))
            }

            if (entry.username.isNotEmpty()) {
                val userBtn = createToolbarChip("المستخدم", highlighted = false) {
                    performKeyHaptic(it)
                    // حقن مباشر عبر InputConnection.commitText دون استخدام الحافظة
                    currentInputConnection?.commitText(entry.username, 1)
                }
                row.addView(infoCol)
                row.addView(userBtn)
            } else {
                row.addView(infoCol)
            }

            val passBtn = createToolbarChip("•••• كلمة المرور", highlighted = true) {
                performKeyHaptic(it)
                // حقن مباشر عبر InputConnection.commitText دون عرض كلمة المرور ودون الحافظة
                currentInputConnection?.commitText(entry.password, 1)
            }
            row.addView(passBtn)
            listCol.addView(row)
        }

        scroll.addView(listCol)
        panel.addView(scroll)
    }

    private fun buildVaultUnlockControls(panel: LinearLayout, titleText: String) {
        panel.addView(makePanelText(titleText, 12f, true, activeTheme.popupTextArgb))

        if (!vaultLock.hasPinConfigured) {
            panel.addView(
                makePanelText(
                    "لم يتم إعداد رمز PIN بعد — افتح التطبيق لإعداد رمز PIN وتفعيل الخزنة.",
                    12f,
                    false,
                    activeTheme.keyTextArgb
                )
            )
            val openAppBtn = createToolbarChip("فتح إعداد الخزنة في التطبيق", highlighted = true) {
                openCompanionApp()
            }
            panel.addView(openAppBtn)
            return
        }

        val masked = "•".repeat(inlinePinBuffer.length)
        panel.addView(
            makePanelText(
                if (masked.isEmpty()) "أدخل رمز PIN باستخدام اللوحة بالأسفل..." else "رمز PIN: $masked",
                13.5f,
                false,
                activeTheme.keyTextArgb
            )
        )
        inlineStatusMessage?.let {
            panel.addView(makePanelText(it, 11.5f, true, activeTheme.accentArgb))
        }

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        if (vaultLock.isBiometricAvailable) {
            val bioBtn = createToolbarChip("👆 فتح بالبصمة", highlighted = true) {
                val intent = Intent(this, BiometricUnlockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { startActivity(intent) }
            }
            actionRow.addView(bioBtn)
        }
        val pinSubmitBtn = createToolbarChip("فتح بـ PIN ✓", highlighted = !vaultLock.isBiometricAvailable) {
            verifyInlinePin()
        }
        actionRow.addView(pinSubmitBtn)
        panel.addView(actionRow)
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
            inlineStatusMessage = "رمز PIN غير صحيح"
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
        panel.addView(
            makePanelText(
                "تشفير/فك تشفير AES-256-GCM • المفتاح النشط: $activeKeyName",
                11.5f,
                true,
                activeTheme.popupTextArgb
            )
        )

        val draftPreview = if (inlineInputBuffer.isEmpty()) {
            "اكتب نصاً هنا للتشفير المباشر عبر commitText (أو حدّد نصاً في الحقل)..."
        } else {
            inlineInputBuffer.toString()
        }
        panel.addView(makePanelText(draftPreview, 13f, false, activeTheme.keyTextArgb))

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

    private fun resolveActiveTypeface(): Typeface {
        return when (KeyboardFontStyle.fromId(settings.keyboardFontId)) {
            KeyboardFontStyle.CAIRO -> arabicTypeface ?: Typeface.DEFAULT_BOLD
            KeyboardFontStyle.IBM_ARABIC -> ibmArabicTypeface ?: arabicTypeface ?: Typeface.DEFAULT_BOLD
            KeyboardFontStyle.SYSTEM_NASKH -> Typeface.SERIF
        }
    }

    private fun currentKeyHeightDp(): Int {
        return if (settings.customKeyHeightDp in 38..62) {
            settings.customKeyHeightDp
        } else {
            settings.keyHeightPreset.keyHeightDp
        }
    }

    private fun buildThemeSettingsPanel(panel: LinearLayout) {
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(215)
            )
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // 1. الحجم السريع + الصوت + الاقتراحات
        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val hNow = currentKeyHeightDp()
        quickRow.addView(createToolbarChip("حجم -", highlighted = false) {
            val next = (hNow - 3).coerceAtLeast(38)
            serviceScope.launch { prefsRepo.updateCustomKeyHeightDp(next) }
        })
        quickRow.addView(makePanelText("${hNow}dp", 11f, true, activeTheme.popupTextArgb))
        quickRow.addView(createToolbarChip("حجم +", highlighted = false) {
            val next = (hNow + 3).coerceAtMost(62)
            serviceScope.launch { prefsRepo.updateCustomKeyHeightDp(next) }
        })
        quickRow.addView(createToolbarChip(if (settings.soundEnabled) "🔊 صوت" else "🔇 صامت", highlighted = settings.soundEnabled) {
            serviceScope.launch { prefsRepo.updateSoundEnabled(!settings.soundEnabled) }
        })
        quickRow.addView(createToolbarChip(if (settings.suggestionsEnabled) "💡 اقتراحات" else "اقتراحات", highlighted = settings.suggestionsEnabled) {
            serviceScope.launch { prefsRepo.updateSuggestionsEnabled(!settings.suggestionsEnabled) }
        })
        box.addView(quickRow)

        // 2. الخط العربي (3 خطوط)
        val fontRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fontRow.addView(makePanelText("الخط:", 11f, true, activeTheme.secondaryTextArgb))
        KeyboardFontStyle.entries.forEach { f ->
            fontRow.addView(createToolbarChip(f.labelAr, highlighted = settings.keyboardFontId == f.id) {
                serviceScope.launch { prefsRepo.updateKeyboardFont(f.id) }
            })
        }
        box.addView(fontRow)

        // 3. نمط الكتابة العربية والزخرفة والمسند
        val styleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        styleRow.addView(makePanelText("النمط:", 11f, true, activeTheme.secondaryTextArgb))
        ArabicStyleMode.entries.forEach { mode ->
            styleRow.addView(createToolbarChip(mode.labelAr, highlighted = arabicStyleMode == mode) {
                arabicStyleMode = mode
                rebuildKeyboardUi()
            })
        }
        box.addView(styleRow)

        // 4. تغذية القاموس الأوفلاين بالجمل والكلمات من الحافظة
        val feedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        feedRow.addView(createToolbarChip("📥 تغذية القاموس من الحافظة", highlighted = true) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            if (clip.isNullOrBlank()) {
                feedStatusBanner = "انسخ جمل أو كلمات أولاً ثم اضغط تغذية"
            } else {
                val (wAdded, bAdded) = OfflineSuggestionEngine.feedText(applicationContext, clip)
                val total = OfflineSuggestionEngine.getUserFeedWordCount()
                feedStatusBanner = "تمت تغذية $wAdded كلمة و $bAdded رابط جمل (الإجمالي: $total)"
            }
            buildInlinePanel()
        })
        if (OfflineSuggestionEngine.getUserFeedWordCount() > 0) {
            feedRow.addView(createToolbarChip("مسح التغذية", highlighted = false) {
                OfflineSuggestionEngine.clearUserFeed(applicationContext)
                feedStatusBanner = "تم مسح قاموس التغذية"
                buildInlinePanel()
            })
        }
        box.addView(feedRow)

        feedStatusBanner?.let { msg ->
            box.addView(makePanelText(msg, 11f, false, activeTheme.accentArgb))
        }

        // 5. الثيمات
        box.addView(makePanelText("الثيم:", 11f, true, activeTheme.secondaryTextArgb))
        KeyboardThemes.allThemes.chunked(3).forEach { chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            chunk.forEach { spec ->
                row.addView(
                    createToolbarChip(spec.nameAr, highlighted = spec.id == activeTheme.id) {
                        serviceScope.launch { prefsRepo.updateTheme(spec.id) }
                    }
                )
            }
            box.addView(row)
        }

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        footer.addView(createToolbarChip("⚙ التطبيق", highlighted = false) { openCompanionApp() })
        footer.addView(createToolbarChip("إغلاق", highlighted = true) {
            feedStatusBanner = null
            clearTransientInlineState()
            rebuildKeyboardUi()
        })
        box.addView(footer)

        scroll.addView(box)
        panel.addView(scroll)
    }

    private fun openCompanionApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
    }

    private fun buildKeyRows() {
        val container = keysContainer ?: return
        container.removeAllViews()

        val rows = KeyboardLayouts.getRows(
            language = currentLanguage,
            layer = currentLayer,
            shifted = isShifted,
            showNumberRow = settings.showNumberRow,
            inputFieldMode = inputFieldMode,
            imeAction = currentImeAction,
            arabicStyleMode = arabicStyleMode
        )

        val baseH = currentKeyHeightDp()
        val keyHeightPx = dp(baseH)
        val numRowHeightPx = dp((baseH * 0.78f).toInt())

        rows.forEachIndexed { rowIndex, row ->
            val isNumberRow = settings.showNumberRow &&
                currentLayer == KeyboardLayer.LETTERS &&
                rowIndex == 0

            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    if (isNumberRow) numRowHeightPx else keyHeightPx
                ).apply { topMargin = dp(4) }
            }

            row.forEach { keySpec ->
                rowLayout.addView(createKeyButton(keySpec, isNumberRow))
            }
            container.addView(rowLayout)
        }
    }

    private fun createKeyButton(spec: KeySpec, isNumberRow: Boolean): View {
        val suppressPopups = inputFieldMode == InputFieldMode.PASSWORD ||
            panelMode == PanelMode.CRYPTO_SET_RAM_KEY ||
            ((panelMode == PanelMode.PASSWORDS || panelMode == PanelMode.CLIPBOARD_ENCRYPTED) && !vaultLock.isVaultUnlocked)

        val bgArgb = when {
            spec.isAccent -> activeTheme.accentArgb
            spec.isActionStyle -> activeTheme.actionKeyBgArgb
            else -> activeTheme.keyBgArgb
        }
        val textArgb = if (spec.isAccent) activeTheme.onAccentArgb else activeTheme.keyTextArgb

        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                spec.weight
            ).apply { setMargins(dp(1), 0, dp(1), 0) }
            background = roundedRect(bgArgb, dp(7).toFloat(), activeTheme.keyBorderArgb)
            isClickable = true
            isFocusable = true
        }

        val labelView = TextView(this).apply {
            text = spec.label
            setTextColor(textArgb)
            gravity = Gravity.CENTER
            typeface = resolveActiveTypeface()
            setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                when {
                    spec.action == KeyAction.SPACE -> 12f
                    spec.label.length > 2 -> 12f
                    isNumberRow -> 15.5f
                    else -> 19.5f
                }
            )
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        frame.addView(labelView)

        val firstHint = spec.popupVariants.firstOrNull()
        val isRedundantDigitHint = settings.showNumberRow &&
            firstHint != null && firstHint.length == 1 && firstHint[0].isDigit()
        if (!suppressPopups && firstHint != null && !isRedundantDigitHint) {
            val hint = TextView(this).apply {
                text = firstHint
                setTextColor(activeTheme.secondaryTextArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                ).apply {
                    topMargin = dp(1)
                    marginEnd = dp(3)
                }
            }
            frame.addView(hint)
        }

        var longPressTriggered = false
        var isRepeatingBackspace = false
        var spaceDownX = 0f
        var spaceSwiped = false
        val spaceSwipeStepPx = dp(36).toFloat()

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
            } else if (!suppressPopups && spec.popupVariants.isNotEmpty()) {
                longPressTriggered = true
                dismissKeyPreview()
                showVariantPopup(frame, spec.popupVariants)
            }
        }

        frame.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    longPressTriggered = false
                    isRepeatingBackspace = false
                    spaceDownX = event.rawX
                    spaceSwiped = false
                    v.background = roundedRect(activeTheme.keyPressedBgArgb, dp(9).toFloat(), activeTheme.accentArgb)
                    labelView.setTextColor(activeTheme.onAccentArgb)
                    performKeyHaptic(v)
                    if (!suppressPopups && settings.keyPopupPreview && spec.action == KeyAction.CHAR) {
                        showKeyPreview(v, spec.label)
                    }
                    mainHandler.postDelayed(longPressRunnable, 320L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (spec.action == KeyAction.SPACE && panelMode == PanelMode.NONE && !spaceSwiped) {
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
                            rebuildKeyboardUi()
                        }
                        true
                    } else {
                        false
                    }
                }

                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.removeCallbacks(repeatBackspaceRunnable)
                    isRepeatingBackspace = false
                    v.background = roundedRect(bgArgb, dp(9).toFloat(), activeTheme.keyBorderArgb)
                    labelView.setTextColor(textArgb)
                    dismissKeyPreview()
                    if (!longPressTriggered && !spaceSwiped) {
                        handleKeyPress(spec)
                    }
                    spaceSwiped = false
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.removeCallbacks(repeatBackspaceRunnable)
                    isRepeatingBackspace = false
                    v.background = roundedRect(bgArgb, dp(9).toFloat(), activeTheme.keyBorderArgb)
                    labelView.setTextColor(textArgb)
                    dismissKeyPreview()
                    true
                }

                else -> false
            }
        }
        return frame
    }

    private fun playKeyClickSound(action: KeyAction) {
        if (!settings.soundEnabled) return
        val effect = when (action) {
            KeyAction.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            KeyAction.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
            KeyAction.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        runCatching { audioManager?.playSoundEffect(effect, -1f) }
    }

    private fun updateSuggestionStrip() {
        val bar = suggestionBarContainer ?: return
        val allow = settings.suggestionsEnabled &&
            panelMode == PanelMode.NONE &&
            inputFieldMode == InputFieldMode.TEXT &&
            (currentLanguage != KeyboardLanguage.ARABIC || arabicStyleMode == ArabicStyleMode.NORMAL)
        if (!allow) {
            bar.visibility = View.GONE
            return
        }
        val before = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString().orEmpty()
        val endsWithSpace = before.isEmpty() || before.last().isWhitespace()
        val words = before.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val prefix = if (endsWithSpace) "" else words.lastOrNull().orEmpty()
        val prevWord = if (endsWithSpace) words.lastOrNull() else if (words.size >= 2) words[words.size - 2] else null

        val suggestions = OfflineSuggestionEngine.suggest(
            context = applicationContext,
            prefix = prefix,
            previousWord = prevWord,
            limit = 3
        )
        bar.removeAllViews()
        if (suggestions.isEmpty()) {
            bar.visibility = View.GONE
            return
        }
        bar.visibility = View.VISIBLE
        suggestions.forEach { word ->
            val chip = createToolbarChip(word, highlighted = false) {
                performKeyHaptic(it)
                playKeyClickSound(KeyAction.SPACE)
                val ic = currentInputConnection ?: return@createToolbarChip
                if (prefix.isNotEmpty()) {
                    ic.deleteSurroundingText(prefix.length, 0)
                }
                ic.commitText("$word ", 1)
                updateSuggestionStrip()
            }
            (chip.layoutParams as? LinearLayout.LayoutParams)?.apply {
                width = 0
                weight = 1f
            }
            bar.addView(chip)
        }
    }

    private fun handleKeyPress(spec: KeySpec) {
        playKeyClickSound(spec.action)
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
        }
    }

    private fun isWaitingForInlinePin(): Boolean {
        return panelMode == PanelMode.CRYPTO_SET_RAM_KEY ||
            ((panelMode == PanelMode.PASSWORDS || panelMode == PanelMode.CLIPBOARD_ENCRYPTED) &&
                !vaultLock.isVaultUnlocked && vaultLock.hasPinConfigured)
    }

    private fun commitCharacter(text: String) {
        when {
            isWaitingForInlinePin() -> {
                inlinePinBuffer.append(text)
                buildInlinePanel()
            }

            panelMode == PanelMode.CRYPTO_TOOL && decryptedPreviewText == null -> {
                inlineInputBuffer.append(text)
                buildInlinePanel()
            }

            panelMode == PanelMode.PASSWORDS && vaultLock.isVaultUnlocked -> {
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

            (panelMode == PanelMode.CRYPTO_TOOL && decryptedPreviewText == null) ||
                (panelMode == PanelMode.PASSWORDS && vaultLock.isVaultUnlocked) -> {
                if (inlineInputBuffer.isNotEmpty()) {
                    inlineInputBuffer.deleteCharAt(inlineInputBuffer.length - 1)
                    buildInlinePanel()
                }
            }

            else -> {
                val ic = currentInputConnection ?: return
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
            panelMode == PanelMode.CRYPTO_TOOL && inlineInputBuffer.isNotEmpty() -> runInlineEncrypt()
            else -> {
                val ic = currentInputConnection ?: return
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

    private fun showVariantPopup(anchor: View, variants: List<String>) {
        dismissPopups()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = roundedRect(activeTheme.popupBgArgb, dp(14).toFloat(), activeTheme.accentArgb)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        variants.forEach { variant ->
            val btn = TextView(this).apply {
                text = variant
                setTextColor(activeTheme.keyTextArgb)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.5f)
                typeface = Typeface.create(resolveActiveTypeface(), Typeface.BOLD)
                gravity = Gravity.CENTER
                minWidth = dp(40)
                minHeight = dp(42)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                background = roundedRect(activeTheme.keyBgArgb, dp(8).toFloat(), activeTheme.accentArgb)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(3), 0, dp(3), 0) }
                setOnClickListener {
                    performKeyHaptic(it)
                    commitCharacter(variant)
                    dismissPopups()
                }
            }
            row.addView(btn)
        }
        val popup = PopupWindow(
            row,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            isClippingEnabled = true
        }
        runCatching { popup.showAsDropDown(anchor, -dp(24), -(anchor.height + dp(58))) }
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
            typeface = if (bold) Typeface.create(arabicTypeface, Typeface.BOLD)
            else arabicTypeface ?: Typeface.DEFAULT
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

    private fun performKeyHaptic(view: View) {
        if (settings.hapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
