package com.example.security

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.crypto.KeystoreCryptoBox
import com.example.data.PasswordVaultRepository
import com.example.data.PrivateClipboardRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class VaultLockState(
    val isDeviceUnlocked: Boolean = true,
    val hasPinConfigured: Boolean = false,
    val isVaultUnlocked: Boolean = false,
    val isBiometricAvailable: Boolean = false,
    val lockoutRemainingSeconds: Int = 0
)

/**
 * مدير قفل الخزنة والحافظة المشفرة:
 * - يدعم المصادقة بالبصمة (BiometricPrompt) أو رمز PIN مشفر بـ PBKDF2-HMAC-SHA256 داخل Android Keystore.
 * - يقفل تلقائياً فوراً عند إغلاق الشاشة (ACTION_SCREEN_OFF) ويُفرّغ البيانات الحساسة من RAM.
 * - يحترم وضع Direct Boot فلا يسمح بفتح الخزنة قبل فتح قفل الجهاز.
 */
object VaultLockManager {

    private const val PIN_FILE = "shield_vault_pin_verifier_v1.enc"
    private const val LOCKOUT_FILE = "shield_vault_pin_lockout_v1.enc"
    private const val PIN_ITERATIONS = 100_000
    private const val PIN_KEY_BITS = 256
    private const val MAX_FREE_ATTEMPTS = 5

    private val lock = Any()
    private val secureRandom = SecureRandom()
    private var screenOffRegistered = false
    @Volatile
    private var cachedFailedAttempts: Int = 0
    @Volatile
    private var cachedLockoutUntilElapsedMs: Long = 0L
    @Volatile
    private var cachedLockoutUntilWallMs: Long = 0L
    @Volatile
    private var lockoutLoaded: Boolean = false

    private val _state = MutableStateFlow(VaultLockState())
    val state: StateFlow<VaultLockState> = _state.asStateFlow()

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        synchronized(lock) {
            if (!screenOffRegistered) {
                val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
                ContextCompat.registerReceiver(
                    appCtx,
                    object : BroadcastReceiver() {
                        override fun onReceive(ctx: Context?, intent: Intent?) {
                            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                                lockNow()
                            }
                        }
                    },
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                screenOffRegistered = true
            }
        }
        refreshState(appCtx)
    }

    fun refreshState(context: Context) {
        val deviceUnlocked = KeystoreCryptoBox.isDeviceUnlocked(context)
        val hasPin = if (deviceUnlocked) {
            KeystoreCryptoBox.readEncryptedText(context, PIN_FILE) != null
        } else {
            false
        }
        val bioAvailable = deviceUnlocked && canUseBiometrics(context)
        val currentlyUnlocked = if (deviceUnlocked) _state.value.isVaultUnlocked else false

        val remSec = if (deviceUnlocked) getRemainingLockoutSeconds(context) else 0
        _state.value = VaultLockState(
            isDeviceUnlocked = deviceUnlocked,
            hasPinConfigured = hasPin,
            isVaultUnlocked = currentlyUnlocked,
            isBiometricAvailable = bioAvailable,
            lockoutRemainingSeconds = remSec
        )
    }

    fun canUseBiometrics(context: Context): Boolean {
        val bm = BiometricManager.from(context)
        val res = bm.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        return res == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun setupPin(context: Context, pinChars: CharArray): Result<Unit> {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) {
            Arrays.fill(pinChars, '\u0000')
            return Result.failure(IllegalStateException("يرجى فتح قفل الجهاز أولاً"))
        }
        if (pinChars.size < 4) {
            Arrays.fill(pinChars, '\u0000')
            return Result.failure(IllegalArgumentException("يجب أن تتكون كلمة المرور من 4 أحرف أو أرقام على الأقل"))
        }
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val hash = derivePinHash(pinChars, salt)
        return try {
            val payload = JSONObject().apply {
                put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                put("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            }.toString()
            val saved = KeystoreCryptoBox.writeEncryptedText(context, PIN_FILE, payload)
            if (!saved) {
                Result.failure(IllegalStateException("تعذر حفظ رمز PIN داخل Keystore"))
            } else {
                markUnlocked(context)
                Result.success(Unit)
            }
        } finally {
            Arrays.fill(salt, 0.toByte())
            Arrays.fill(hash, 0.toByte())
        }
    }

    fun getRemainingLockoutSeconds(context: Context): Int {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return 0
        ensureLockoutLoaded(context)
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val remElapsed = if (cachedLockoutUntilElapsedMs > 0L && nowElapsed <= cachedLockoutUntilElapsedMs) {
            cachedLockoutUntilElapsedMs - nowElapsed
        } else {
            0L
        }
        val remWall = if (cachedLockoutUntilWallMs > 0L && nowWall < cachedLockoutUntilWallMs) {
            cachedLockoutUntilWallMs - nowWall
        } else {
            0L
        }
        // نستخدم الحد الأكبر لمنع التحايل بتغيير ساعة الجهاز مع دعم ما بعد إعادة التشغيل
        val remMs = maxOf(remElapsed, remWall).coerceAtMost(300_000L)
        return ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
    }

    private fun ensureLockoutLoaded(context: Context) {
        if (lockoutLoaded) return
        synchronized(lock) {
            if (lockoutLoaded) return
            val raw = KeystoreCryptoBox.readEncryptedText(context, LOCKOUT_FILE)
            if (raw != null) {
                runCatching {
                    val obj = JSONObject(raw)
                    cachedFailedAttempts = obj.optInt("attempts", 0).coerceAtLeast(0)
                    cachedLockoutUntilElapsedMs = obj.optLong("untilElapsed", 0L).coerceAtLeast(0L)
                    cachedLockoutUntilWallMs = obj.optLong("untilWall", 0L).coerceAtLeast(0L)
                    // في حال أعيد تشغيل الجهاز (elapsedRealtime أصغر من وقت التسجيل) نعتمد وقت النظام فقط
                    val recordedElapsed = obj.optLong("recordedElapsed", 0L)
                    if (recordedElapsed > SystemClock.elapsedRealtime()) {
                        cachedLockoutUntilElapsedMs = 0L
                    }
                }
            }
            lockoutLoaded = true
        }
    }

    private fun persistLockoutState(context: Context) {
        val payload = JSONObject().apply {
            put("attempts", cachedFailedAttempts)
            put("untilElapsed", cachedLockoutUntilElapsedMs)
            put("untilWall", cachedLockoutUntilWallMs)
            put("recordedElapsed", SystemClock.elapsedRealtime())
        }.toString()
        KeystoreCryptoBox.writeEncryptedText(context, LOCKOUT_FILE, payload)
    }

    private fun recordFailedAttempt(context: Context) {
        synchronized(lock) {
            ensureLockoutLoaded(context)
            cachedFailedAttempts += 1
            val durationMs = when {
                cachedFailedAttempts < MAX_FREE_ATTEMPTS -> 0L
                cachedFailedAttempts <= 6 -> 30_000L
                cachedFailedAttempts <= 8 -> 120_000L
                else -> 300_000L
            }
            if (durationMs > 0L) {
                cachedLockoutUntilElapsedMs = SystemClock.elapsedRealtime() + durationMs
                cachedLockoutUntilWallMs = System.currentTimeMillis() + durationMs
            }
            persistLockoutState(context)
            val remSec = ((durationMs + 999L) / 1000L).toInt()
            _state.value = _state.value.copy(lockoutRemainingSeconds = remSec)
        }
    }

    private fun clearLockoutState(context: Context) {
        synchronized(lock) {
            cachedFailedAttempts = 0
            cachedLockoutUntilElapsedMs = 0L
            cachedLockoutUntilWallMs = 0L
            lockoutLoaded = true
            persistLockoutState(context)
            _state.value = _state.value.copy(lockoutRemainingSeconds = 0)
        }
    }

    fun verifyPinAndUnlock(context: Context, pinChars: CharArray): Boolean {
        try {
            if (!KeystoreCryptoBox.isDeviceUnlocked(context)) {
                return false
            }
            if (getRemainingLockoutSeconds(context) > 0) {
                _state.value = _state.value.copy(lockoutRemainingSeconds = getRemainingLockoutSeconds(context))
                return false
            }
            val raw = KeystoreCryptoBox.readEncryptedText(context, PIN_FILE) ?: return false
            val obj = JSONObject(raw)
            val salt = Base64.decode(obj.getString("salt"), Base64.NO_WRAP)
            val expectedHash = Base64.decode(obj.getString("hash"), Base64.NO_WRAP)
            val actualHash = derivePinHash(pinChars, salt)
            val matches = MessageDigest.isEqual(expectedHash, actualHash)
            Arrays.fill(salt, 0.toByte())
            Arrays.fill(expectedHash, 0.toByte())
            Arrays.fill(actualHash, 0.toByte())
            if (matches) {
                clearLockoutState(context)
                markUnlocked(context)
            } else {
                recordFailedAttempt(context)
            }
            return matches
        } catch (_: Exception) {
            return false
        } finally {
            Arrays.fill(pinChars, '\u0000')
        }
    }

    fun authenticateWithBiometric(
        activity: FragmentActivity,
        title: String = "فتح خزنة درع المفاتيح",
        subtitle: String = "استخدم البصمة للوصول إلى كلمات المرور والحافظة المشفرة",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit = {}
    ) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(activity)) {
            onError("الجهاز مقفل حالياً — افتح قفل الجهاز أولاً")
            return
        }
        if (!canUseBiometrics(activity)) {
            onError("البصمة غير مفعّلة على هذا الجهاز — استخدم رمز PIN")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    markUnlocked(activity.applicationContext)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        onCancel()
                    } else {
                        onError("تعذر التحقق بالبصمة، يمكنك استخدام رمز PIN")
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("استخدام رمز PIN")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()

        prompt.authenticate(promptInfo)
    }

    fun markUnlocked(context: Context) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        clearLockoutState(context)
        _state.value = _state.value.copy(
            isDeviceUnlocked = true,
            hasPinConfigured = KeystoreCryptoBox.readEncryptedText(context, PIN_FILE) != null,
            isVaultUnlocked = true,
            isBiometricAvailable = canUseBiometrics(context),
            lockoutRemainingSeconds = 0
        )
        PasswordVaultRepository.loadIfUnlocked(context)
        PrivateClipboardRepository.loadEncryptedIfUnlocked(context)
    }

    fun lockNow() {
        _state.value = _state.value.copy(isVaultUnlocked = false)
        // تفريغ البيانات الحساسة من ذاكرة التطبيق فوراً عند القفل أو إغلاق الشاشة
        PasswordVaultRepository.clearFromMemory()
        PrivateClipboardRepository.clearEncryptedFromMemory()
    }

    private fun derivePinHash(pinChars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pinChars, salt, PIN_ITERATIONS, PIN_KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            Arrays.fill(pinChars, '\u0000')
        }
    }
}
