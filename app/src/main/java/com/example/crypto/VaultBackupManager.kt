package com.example.crypto

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.example.data.KeyboardPreferencesRepository
import java.io.File
import java.nio.charset.StandardCharsets
import com.example.data.OfflineSuggestionEngine
import com.example.data.PasswordVaultRepository
import com.example.data.PerKeyStyleRepository
import com.example.data.PrivateClipboardRepository
import com.example.data.SavedThemesRepository
import com.example.security.VaultLockManager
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

    suspend fun exportEncryptedBackup(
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
        if (passphraseChars.size < 8) {
            passphraseChars.fill('\u0000')
            return CryptoResult.Failure("يرجى إدخال كلمة مرور قوية للنسخة المشفّرة (8 أحرف على الأقل)")
        }

        return try {
        if (lockState.isVaultUnlocked) {
            PasswordVaultRepository.loadIfUnlocked(context)
        }
        PrivateClipboardRepository.refreshAll(context, 0)
        val resolvedSettings = settingsJson ?: runCatching {
            KeyboardPreferencesRepository(context).exportSettingsJson()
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
                        put("content", PrivateClipboardRepository.resolveFullContent(context, c))
                        put("isPinned", c.isPinned)
                    }
                )
            }
            put("plainClips", plainArr)

            val encArr = JSONArray()
            if (lockState.isVaultUnlocked) {
                PrivateClipboardRepository.encryptedClips.value.forEach { c ->
                    encArr.put(PrivateClipboardRepository.resolveFullContent(context, c))
                }
            }
            put("encryptedClips", encArr)

            put("userFeed", OfflineSuggestionEngine.exportUserFeedJson(context))
            if (resolvedSettings != null) {
                put("settings", resolvedSettings)
            }
            runCatching { put("studioPro", PerKeyStyleRepository.exportStateJson(context)) }
            runCatching { put("savedThemes", SavedThemesRepository.exportAllRecipesJson(context)) }
            runCatching {
                val bgFile = KeyboardPreferencesRepository.customBackgroundFile(context)
                if (bgFile.exists() && bgFile.length() in 1L..450_000L) {
                    put("customBgBase64", Base64.encodeToString(bgFile.readBytes(), Base64.NO_WRAP))
                }
            }
        }

        LocalCryptoEngine.encrypt(
            plainText = root.toString(),
            passphraseChars = passphraseChars,
            armorMode = CipherArmorMode.STANDARD,
            expiryOption = ExpiryOption.NONE
        )
        } catch (t: Throwable) {
            passphraseChars.fill('\u0000')
            CryptoResult.Failure("تعذر تجهيز النسخة المشفّرة: ${t.localizedMessage ?: "خطأ غير متوقع"}")
        }
    }

    fun saveBackupDirectlyToDownloads(
        context: Context,
        encryptedPayload: String,
        fileName: String = "Noon_Full_Backup.ukey"
    ): Result<String> = runCatching {
        val bytes = encryptedPayload.toByteArray(StandardCharsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("تعذر إنشاء الملف في مجلد التنزيلات")
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException("تعذر الكتابة إلى مجلد التنزيلات")
            "Downloads/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            outFile.writeBytes(bytes)
            outFile.absolutePath
        }
    }

    suspend fun importEncryptedBackup(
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
            val existingPlain = PrivateClipboardRepository.plainClips.value
                .map { PrivateClipboardRepository.resolveFullContent(context, it) }
                .toHashSet()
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
                    val savedClip = PrivateClipboardRepository.savePlainClipAndReturn(context, txt)
                    existingPlain.add(txt)
                    if (shouldPin && savedClip != null && !savedClip.isPinned) {
                        PrivateClipboardRepository.togglePin(context, savedClip.id, encryptedTab = false)
                    }
                    restoredClips++
                }
            }

            if (lockState.isVaultUnlocked && encArr.length() > 0) {
                val existingEnc = PrivateClipboardRepository.encryptedClips.value
                    .map { PrivateClipboardRepository.resolveFullContent(context, it) }
                    .toHashSet()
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
                    KeyboardPreferencesRepository(context).importSettingsJson(settingsObj)
                }
                extraSummary += " وإعدادات التصميم"
            }
            val studioProObj = root.optJSONObject("studioPro")
            if (studioProObj != null) {
                runCatching { PerKeyStyleRepository.importStateJson(context, studioProObj) }
            }
            val savedThemesArr = root.optJSONArray("savedThemes")
            if (savedThemesArr != null && savedThemesArr.length() > 0) {
                val restoredThemes = runCatching { SavedThemesRepository.importAllRecipesJson(context, savedThemesArr) }.getOrDefault(0)
                if (restoredThemes > 0) extraSummary += " و$restoredThemes ثيم محفوظ"
            }
            val bgB64 = root.optString("customBgBase64", "")
            if (bgB64.isNotBlank()) {
                runCatching {
                    val bytes = Base64.decode(bgB64, Base64.DEFAULT)
                    if (bytes.isNotEmpty()) {
                        KeyboardPreferencesRepository.customBackgroundFile(context).writeBytes(bytes)
                    }
                }
            }

            if (lockState.isVaultUnlocked) {
                PasswordVaultRepository.loadIfUnlocked(context)
            }
            PrivateClipboardRepository.refreshAll(context, 0)
            "تمت استعادة $restoredPasswords كلمة مرور و$restoredClips نصاً$extraSummary بنجاح"
        }
    }
}
