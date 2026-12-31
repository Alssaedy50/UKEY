package com.example.crypto

import android.content.Context
import android.os.Build
import android.os.UserManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * طبقة تشفير محلية موحدة تعتمد على AES-256-GCM ومفتاح رئيسي غير قابل للتصدير داخل Android Keystore.
 * تتحقق تلقائياً من حالة Direct Boot (isUserUnlocked) قبل لمس التخزين المشفر أو Keystore.
 */
object KeystoreCryptoBox {

    private const val PROVIDER = "AndroidKeyStore"
    private const val MASTER_ALIAS = "shield_vault_aes256_master_v1"
    private const val GCM_TAG_BITS = 128
    private val BINARY_MAGIC = byteArrayOf('U'.code.toByte(), 'K'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())

    fun isDeviceUnlocked(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
        val um = context.getSystemService(Context.USER_SERVICE) as? UserManager ?: return true
        return um.isUserUnlocked
    }

    fun writeEncryptedText(context: Context, fileName: String, plainText: String): Boolean {
        if (!isDeviceUnlocked(context)) return false
        val plainBytes = plainText.toByteArray(StandardCharsets.UTF_8)
        return try {
            val key = getOrCreateMasterKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainBytes)
            val envelope = JSONObject().apply {
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("ct", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
            }
            val file = File(context.applicationContext.filesDir, fileName)
            file.writeText(envelope.toString(), StandardCharsets.UTF_8)
            true
        } catch (_: Exception) {
            false
        } finally {
            Arrays.fill(plainBytes, 0.toByte())
        }
    }

    fun readEncryptedText(context: Context, fileName: String): String? {
        if (!isDeviceUnlocked(context)) return null
        val file = File(context.applicationContext.filesDir, fileName)
        if (!file.exists()) return null
        var decrypted: ByteArray? = null
        return try {
            val envelope = JSONObject(file.readText(StandardCharsets.UTF_8))
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val ct = Base64.decode(envelope.getString("ct"), Base64.NO_WRAP)
            val key = getOrCreateMasterKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            decrypted = cipher.doFinal(ct)
            String(decrypted, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            decrypted?.let { Arrays.fill(it, 0.toByte()) }
        }
    }

    /**
     * تشفير ملف ثنائي مباشر (بدون تضخم Base64/JSON) لتخزين النصوص المشفرة الطويلة جداً بكفاءة عالية.
     * الصيغة: [4 بايت UKB1][1 بايت طول IV][IV][البيانات المشفرة]
     */
    fun writeEncryptedBinaryFile(context: Context, targetFile: File, plainText: String): Boolean {
        if (!isDeviceUnlocked(context)) return false
        val plainBytes = plainText.toByteArray(StandardCharsets.UTF_8)
        return try {
            val key = getOrCreateMasterKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainBytes)
            targetFile.parentFile?.mkdirs()
            val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
            tmp.outputStream().buffered().use { out ->
                out.write(BINARY_MAGIC)
                out.write(iv.size and 0xFF)
                out.write(iv)
                out.write(cipherBytes)
            }
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            Arrays.fill(plainBytes, 0.toByte())
        }
    }

    fun readEncryptedBinaryFile(context: Context, targetFile: File): String? {
        if (!isDeviceUnlocked(context) || !targetFile.exists()) return null
        var decrypted: ByteArray? = null
        return try {
            val all = targetFile.readBytes()
            if (all.size < 6) return null
            if (all[0] != BINARY_MAGIC[0] || all[1] != BINARY_MAGIC[1] ||
                all[2] != BINARY_MAGIC[2] || all[3] != BINARY_MAGIC[3]
            ) {
                return null
            }
            val ivLen = all[4].toInt() and 0xFF
            if (ivLen <= 0 || all.size <= 5 + ivLen) return null
            val iv = all.copyOfRange(5, 5 + ivLen)
            val ct = all.copyOfRange(5 + ivLen, all.size)
            val key = getOrCreateMasterKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            decrypted = cipher.doFinal(ct)
            String(decrypted, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            decrypted?.let { Arrays.fill(it, 0.toByte()) }
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        val existing = ks.getKey(MASTER_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
