package com.example.crypto

import android.content.Context
import com.example.data.KeyboardPreferencesRepository
import com.example.data.OfflineSuggestionEngine
import com.example.data.PasswordVaultRepository
import com.example.data.PrivateClipboardRepository
import com.example.security.VaultLockManager
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * مدير النسخة الاحتياطية الشاملة المشفّرة بالكامل لـ نُون (.ukey).
 * تشمل نسخة واحدة محمية بتشفير AES-256-GCM + PBKDF2-HMAC-SHA256 (أوفلاين 100%):
 * - كلمات المرور والنصوص المقفلة في الخزنة
 * - القاموس المتعلّم، الاختصارات المخصصة، وحالة الاختصارات المدمجة
 * - الحافظة العادية (مع النصوص المثبتة)
 * - جميع إعدادات وتصميم ومقاسات وألوان الكيبورد
 */
object VaultBackupManager {

    private const val BACKUP_SCHEMA_V1 = "ukey_backup_v1"
    private const val BACKUP_SCHEMA_V2 = "ukey_backup_v2"

    fun exportEncryptedBackup(
        context: Context,
        passphraseChars: CharArray,
        settingsJson: JSONObject? = null
    ): CryptoResult {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) {
            passphraseChars.fill('\u0000')
            return CryptoResult.Failure("افتح قفل الجهاز أولاً قبل التصدير")
        }
        val lockState = VaultLockManager.state.value
        if (lockState.hasPinConfigured && !lockState.isVaultUnlocked) {
            passphraseChars.fill('\u0000')
            return CryptoResult.Failure("افتح قفل الخزنة أولاً لتضمين كلمات المرور والنصوص المقفلة في النسخة الشاملة")
        }
        if (passphraseChars.size < 6) {
            passphraseChars.fill('\u0000')
            return CryptoResult.Failure("يرجى إدخال كلمة مرور قوية للنسخة المشفّرة (6 أحرف على الأقل)")
        }

        if (lockState.isVaultUnlocked) {
            PasswordVaultRepository.loadIfUnlocked(context)
        }
        PrivateClipboardRepository.refreshAll(context, 0)
        val resolvedSettings = settingsJson ?: runCatching {
            runBlocking { KeyboardPreferencesRepository(context).exportSettingsJson() }
        }.getOrNull()

        val root = JSONObject().apply {
            put("schema", BACKUP_SCHEMA_V2)
            put("exportedAt", System.currentTimeMillis())

            val pwArr = JSONArray()
            if (lockState.isVaultUnlocked) {
                PasswordVaultRepository.entries.value.forEach { e ->
                    pwArr.put(
                        JSONObject().apply {
                            put("title", e.title)
                            put("user", e.username)
                            put("pass", e.password)
                        }
                    )
                }
            }
            put("passwords", pwArr)

            val plainArr = JSONArray()
            PrivateClipboardRepository.plainClips.value.forEach { c ->
                plainArr.put(
                    JSONObject().apply {
                        put("content", c.content)
                        put("isPinned", c.isPinned)
                    }
                )
            }
            put("plainClips", plainArr)

            val encArr = JSONArray()
            if (lockState.isVaultUnlocked) {
                PrivateClipboardRepository.encryptedClips.value.forEach { c ->
                    encArr.put(c.content)
                }
            }
            put("encryptedClips", encArr)

            put("userFeed", OfflineSuggestionEngine.exportUserFeedJson(context))
            if (resolvedSettings != null) {
                put("settings", resolvedSettings)
            }
        }

        return LocalCryptoEngine.encrypt(
            plainText = root.toString(),
            passphraseChars = passphraseChars,
            armorMode = CipherArmorMode.STANDARD,
            expiryOption = ExpiryOption.NONE
        )
    }

    fun importEncryptedBackup(
        context: Context,
        encryptedPayload: String,
        passphraseChars: CharArray
    ): Result<String> {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) {
            passphraseChars.fill('\u0000')
            return Result.failure(IllegalStateException("افتح قفل الجهاز أولاً قبل الاستيراد"))
        }
        if (passphraseChars.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال كلمة مرور النسخة المشفّرة"))
        }

        val decrypted = LocalCryptoEngine.decrypt(encryptedPayload.trim(), passphraseChars)
        if (decrypted is CryptoResult.Failure) {
            return Result.failure(IllegalArgumentException(decrypted.reasonAr))
        }

        val jsonText = (decrypted as CryptoResult.Success).output
        return runCatching {
            val root = JSONObject(jsonText)
            val schema = root.optString("schema")
            if (schema != BACKUP_SCHEMA_V1 && schema != BACKUP_SCHEMA_V2) {
                throw IllegalArgumentException("تنسيق ملف النسخة الاحتياطية غير مدعوم")
            }

            val pwArr = root.optJSONArray("passwords") ?: JSONArray()
            val encArr = root.optJSONArray("encryptedClips") ?: JSONArray()
            val hasVaultSecrets = pwArr.length() > 0 || encArr.length() > 0
            val lockState = VaultLockManager.state.value
            if (hasVaultSecrets && !lockState.isVaultUnlocked) {
                val msg = if (lockState.hasPinConfigured) {
                    "تحتوي هذه النسخة على كلمات مرور أو نصوص مقفلة — افتح قفل الخزنة أولاً ثم أعد الاستيراد"
                } else {
                    "تحتوي هذه النسخة على بيانات الخزنة — أنشئ رمز PIN وافتح الخزنة أولاً ثم أعد الاستيراد"
                }
                throw IllegalStateException(msg)
            }

            var restoredPasswords = 0
            if (lockState.isVaultUnlocked && pwArr.length() > 0) {
                PasswordVaultRepository.loadIfUnlocked(context)
                val existingPasswords = PasswordVaultRepository.entries.value
                for (i in 0 until pwArr.length()) {
                    val o = pwArr.getJSONObject(i)
                    val t = o.optString("title", "").trim()
                    val u = o.optString("user", "").trim()
                    val p = o.optString("pass", "")
                    if (t.isNotEmpty() && p.isNotEmpty()) {
                        val exists = existingPasswords.any { it.title == t && it.username == u && it.password == p }
                        if (!exists) {
                            PasswordVaultRepository.saveEntry(context, t, u, p)
                            restoredPasswords++
                        }
                    }
                }
            }

            PrivateClipboardRepository.refreshAll(context, 0)
            val existingPlain = PrivateClipboardRepository.plainClips.value.map { it.content }.toHashSet()
            var restoredClips = 0
            val plainArr = root.optJSONArray("plainClips") ?: JSONArray()
            for (i in 0 until plainArr.length()) {
                val item = plainArr.opt(i)
                val txt = when (item) {
                    is JSONObject -> item.optString("content", "").trim()
                    is String -> item.trim()
                    else -> ""
                }
                val shouldPin = (item as? JSONObject)?.optBoolean("isPinned", false) == true
                if (txt.isNotEmpty() && txt !in existingPlain) {
                    PrivateClipboardRepository.savePlainClip(context, txt)
                    existingPlain.add(txt)
                    if (shouldPin) {
                        PrivateClipboardRepository.plainClips.value
                            .firstOrNull { it.content == txt && !it.isPinned }
                            ?.let { PrivateClipboardRepository.togglePin(context, it.id, encryptedTab = false) }
                    }
                    restoredClips++
                }
            }

            if (lockState.isVaultUnlocked && encArr.length() > 0) {
                val existingEnc = PrivateClipboardRepository.encryptedClips.value.map { it.content }.toHashSet()
                for (i in 0 until encArr.length()) {
                    val txt = encArr.optString(i, "").trim()
                    if (txt.isNotEmpty() && txt !in existingEnc) {
                        PrivateClipboardRepository.saveEncryptedClip(
                            context = context,
                            text = txt,
                            clearSystemClipboardAfterSave = false
                        )
                        existingEnc.add(txt)
                        restoredClips++
                    }
                }
            }

            var extraSummary = ""
            val feedObj = root.optJSONObject("userFeed")
            if (feedObj != null) {
                val (w, sc, _) = OfflineSuggestionEngine.importUserFeedJson(context, feedObj)
                extraSummary += " و$w كلمة و$sc اختصاراً"
            }
            val settingsObj = root.optJSONObject("settings")
            if (settingsObj != null) {
                runCatching {
                    runBlocking { KeyboardPreferencesRepository(context).importSettingsJson(settingsObj) }
                }
                extraSummary += " وإعدادات التصميم"
            }

            if (lockState.isVaultUnlocked) {
                PasswordVaultRepository.loadIfUnlocked(context)
            }
            PrivateClipboardRepository.refreshAll(context, 0)
            "تمت استعادة $restoredPasswords كلمة مرور و$restoredClips نصاً$extraSummary بنجاح"
        }
    }
}
