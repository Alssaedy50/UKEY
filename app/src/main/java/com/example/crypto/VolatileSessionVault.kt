package com.example.crypto

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Arrays

data class VolatileMemoryState(
    val hasActiveSessionKey: Boolean = false,
    val sessionRemainingSeconds: Int = 0,
    val clipboardRemainingSeconds: Int = 0,
    val hasSensitiveRamData: Boolean = false
)

/**
 * خزنة ذاكرة مؤقتة في RAM فقط:
 * - لا تكتب أي مفتاح أو نص حساس على التخزين الداخلي إطلاقاً
 * - تصفر مصفوفة CharArray فوراً عند انتهاء المؤقت أو المسح اليدوي
 * - تمسح الحافظة تلقائياً بعد لصق النص المشفر في التطبيقات الأخرى
 */
object VolatileSessionVault {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    private var sessionKeyChars: CharArray? = null
    private var sessionWipeJob: Job? = null
    private var clipboardWipeJob: Job? = null

    private val _state = MutableStateFlow(VolatileMemoryState())
    val state: StateFlow<VolatileMemoryState> = _state.asStateFlow()

    fun setSessionPassphrase(passphrase: CharArray, ttlSeconds: Int) {
        synchronized(lock) {
            clearSessionKeyInternal()
            if (passphrase.isEmpty()) return
            sessionKeyChars = passphrase.copyOf()
            Arrays.fill(passphrase, '\u0000')
            _state.value = _state.value.copy(
                hasActiveSessionKey = true,
                sessionRemainingSeconds = ttlSeconds,
                hasSensitiveRamData = true
            )
            sessionWipeJob?.cancel()
            if (ttlSeconds > 0) {
                sessionWipeJob = scope.launch {
                    var left = ttlSeconds
                    while (left > 0) {
                        delay(1000L)
                        left -= 1
                        _state.value = _state.value.copy(sessionRemainingSeconds = left)
                    }
                    wipeSessionKeyOnly()
                }
            }
        }
    }

    /**
     * يُرجع نسخة جديدة من مفتاح الجلسة ليقوم المستدعي بتصفيرها فور انتهاء العملية
     */
    fun borrowSessionPassphraseCopy(): CharArray? {
        synchronized(lock) {
            return sessionKeyChars?.copyOf()
        }
    }

    fun hasSessionKey(): Boolean = synchronized(lock) {
        sessionKeyChars != null && sessionKeyChars!!.isNotEmpty()
    }

    fun wipeSessionKeyOnly() {
        synchronized(lock) {
            clearSessionKeyInternal()
            val clipLeft = _state.value.clipboardRemainingSeconds
            _state.value = _state.value.copy(
                hasActiveSessionKey = false,
                sessionRemainingSeconds = 0,
                hasSensitiveRamData = clipLeft > 0
            )
        }
    }

    fun copyToSecureClipboard(
        context: Context,
        label: String,
        text: String,
        autoClearSeconds: Int
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        val clip = ClipData.newPlainText(label, text)
        clip.description.extras = PersistableBundle().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            } else {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        clipboard.setPrimaryClip(clip)

        clipboardWipeJob?.cancel()
        if (autoClearSeconds > 0) {
            _state.value = _state.value.copy(
                clipboardRemainingSeconds = autoClearSeconds,
                hasSensitiveRamData = true
            )
            clipboardWipeJob = scope.launch {
                var left = autoClearSeconds
                while (left > 0) {
                    delay(1000L)
                    left -= 1
                    _state.value = _state.value.copy(clipboardRemainingSeconds = left)
                }
                clearClipboardNow(context.applicationContext)
            }
        }
    }

    fun readClipboardText(context: Context): String? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return null
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(context)?.toString()
    }

    fun clearClipboardNow(context: Context) {
        clipboardWipeJob?.cancel()
        clipboardWipeJob = null
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            } else {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
        val hasKey = hasSessionKey()
        _state.value = _state.value.copy(
            clipboardRemainingSeconds = 0,
            hasSensitiveRamData = hasKey
        )
    }

    fun wipeAllSensitiveMemory(context: Context) {
        wipeSessionKeyOnly()
        clearClipboardNow(context)
    }

    private fun clearSessionKeyInternal() {
        sessionWipeJob?.cancel()
        sessionWipeJob = null
        sessionKeyChars?.let { Arrays.fill(it, '\u0000') }
        sessionKeyChars = null
    }
}
