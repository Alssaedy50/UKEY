package com.example.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Arrays
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ManagedKeyMeta(
    val id: String,
    val name: String,
    val isRamOnly: Boolean,
    val createdAtMillis: Long
)

data class KeyVaultSnapshot(
    val keys: List<ManagedKeyMeta> = emptyList(),
    val activeKeyId: String? = null
) {
    val activeKey: ManagedKeyMeta?
        get() = keys.firstOrNull { it.id == activeKeyId } ?: keys.firstOrNull()
}

/**
 * مدير تعدد المفاتيح المحمي عبر Android Keystore + خيار مفتاح جلسة مؤقت في الذاكرة فقط (RAM).
 * - المفاتيح المحفوظة تُشفّر محلياً بمفتاح AES-256-GCM غير قابل للتصدير داخل AndroidKeyStore.
 * - مفتاح الجلسة المؤقت يعيش في VolatileSessionVault (RAM فقط) ولا يُكتب على القرص إطلاقاً.
 * - جميع المصفوفات الحساسة تُصفّر فور الاستخدام.
 */
object KeyVaultManager {

    const val RAM_SESSION_KEY_ID = "ram_ephemeral_session_key"
    private const val ANDROID_KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "shield_keyboard_keystore_master_v1"
    private const val VAULT_FILE_NAME = "keystore_wrapped_keys_v1.json"
    private const val ACTIVE_PREF_FILE = "shield_active_key_meta"
    private const val ACTIVE_KEY_PREF = "active_key_id"
    private const val GCM_TAG_BITS = 128

    private val lock = Any()
    private val _snapshot = MutableStateFlow(KeyVaultSnapshot())
    val snapshot: StateFlow<KeyVaultSnapshot> = _snapshot.asStateFlow()

    private data class WrappedKeyEntry(
        val id: String,
        val name: String,
        val ivBase64: String,
        val cipherBase64: String,
        val createdAtMillis: Long
    )

    fun refresh(context: Context) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) {
            _snapshot.value = KeyVaultSnapshot()
            return
        }
        synchronized(lock) {
            val persisted = readEntriesLocked(context)
            val metas = buildMetaListLocked(persisted)
            val savedActive = context.getSharedPreferences(ACTIVE_PREF_FILE, Context.MODE_PRIVATE)
                .getString(ACTIVE_KEY_PREF, null)
            val resolvedActive = when {
                savedActive != null && metas.any { it.id == savedActive } -> savedActive
                metas.isNotEmpty() -> metas.first().id
                else -> null
            }
            _snapshot.value = KeyVaultSnapshot(keys = metas, activeKeyId = resolvedActive)
        }
    }

    fun addKeystoreKey(context: Context, name: String, passphraseChars: CharArray): Result<ManagedKeyMeta> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            Arrays.fill(passphraseChars, '\u0000')
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم للمفتاح"))
        }
        if (passphraseChars.size < 4) {
            Arrays.fill(passphraseChars, '\u0000')
            return Result.failure(IllegalArgumentException("كلمة المفتاح قصيرة جداً (4 أحرف على الأقل)"))
        }

        val plainBytes = String(passphraseChars).toByteArray(StandardCharsets.UTF_8)
        Arrays.fill(passphraseChars, '\u0000')

        return try {
            synchronized(lock) {
                val masterKey = getOrCreateMasterKey()
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, masterKey)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plainBytes)

                val entry = WrappedKeyEntry(
                    id = UUID.randomUUID().toString(),
                    name = cleanName,
                    ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
                    cipherBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP),
                    createdAtMillis = System.currentTimeMillis()
                )

                val current = readEntriesLocked(context).toMutableList()
                current.add(0, entry)
                writeEntriesLocked(context, current)

                context.getSharedPreferences(ACTIVE_PREF_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putString(ACTIVE_KEY_PREF, entry.id)
                    .apply()

                val metas = buildMetaListLocked(current)
                _snapshot.value = KeyVaultSnapshot(keys = metas, activeKeyId = entry.id)

                Result.success(
                    ManagedKeyMeta(
                        id = entry.id,
                        name = entry.name,
                        isRamOnly = false,
                        createdAtMillis = entry.createdAtMillis
                    )
                )
            }
        } catch (_: Exception) {
            Result.failure(IllegalStateException("تعذر حفظ المفتاح داخل Android Keystore"))
        } finally {
            Arrays.fill(plainBytes, 0.toByte())
        }
    }

    fun activateRamOnlySessionKey(
        context: Context,
        passphraseChars: CharArray,
        ttlSeconds: Int
    ): Result<ManagedKeyMeta> {
        if (passphraseChars.size < 4) {
            Arrays.fill(passphraseChars, '\u0000')
            return Result.failure(IllegalArgumentException("مفتاح الجلسة قصير جداً (4 أحرف على الأقل)"))
        }
        VolatileSessionVault.setSessionPassphrase(passphraseChars, ttlSeconds)
        synchronized(lock) {
            val persisted = readEntriesLocked(context)
            context.getSharedPreferences(ACTIVE_PREF_FILE, Context.MODE_PRIVATE)
                .edit()
                .putString(ACTIVE_KEY_PREF, RAM_SESSION_KEY_ID)
                .apply()
            val metas = buildMetaListLocked(persisted)
            _snapshot.value = KeyVaultSnapshot(keys = metas, activeKeyId = RAM_SESSION_KEY_ID)
            val meta = metas.first { it.id == RAM_SESSION_KEY_ID }
            return Result.success(meta)
        }
    }

    fun selectActiveKey(context: Context, keyId: String) {
        synchronized(lock) {
            val persisted = readEntriesLocked(context)
            val metas = buildMetaListLocked(persisted)
            if (metas.none { it.id == keyId }) return
            context.getSharedPreferences(ACTIVE_PREF_FILE, Context.MODE_PRIVATE)
                .edit()
                .putString(ACTIVE_KEY_PREF, keyId)
                .apply()
            _snapshot.value = KeyVaultSnapshot(keys = metas, activeKeyId = keyId)
        }
    }

    fun deleteKey(context: Context, keyId: String) {
        synchronized(lock) {
            if (keyId == RAM_SESSION_KEY_ID) {
                VolatileSessionVault.wipeSessionKeyOnly()
            } else {
                val updated = readEntriesLocked(context).filterNot { it.id == keyId }
                writeEntriesLocked(context, updated)
            }
            refresh(context)
        }
    }

    /**
     * يستخرج نسخة مؤقتة (CharArray) من المفتاح النشط للاستخدام الفوري ثم يجب على المستدعي تصفيرها.
     */
    fun borrowActivePassphraseCopy(context: Context): CharArray? {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return null
        synchronized(lock) {
            if (_snapshot.value.keys.isEmpty()) {
                refresh(context)
            }
            val activeId = _snapshot.value.activeKeyId
            if (activeId == RAM_SESSION_KEY_ID) {
                return VolatileSessionVault.borrowSessionPassphraseCopy()
            }
            if (activeId != null) {
                val entry = readEntriesLocked(context).firstOrNull { it.id == activeId }
                if (entry != null) {
                    return unwrapKeyEntryLocked(entry)
                }
            }
            // احتياطي: إن وجد مفتاح جلسة نشط في الذاكرة
            return VolatileSessionVault.borrowSessionPassphraseCopy()
        }
    }

    fun getActiveKeyName(context: Context): String? {
        synchronized(lock) {
            if (_snapshot.value.keys.isEmpty()) {
                refresh(context)
            }
            return _snapshot.value.activeKey?.name
        }
    }

    private fun buildMetaListLocked(persisted: List<WrappedKeyEntry>): List<ManagedKeyMeta> {
        val list = mutableListOf<ManagedKeyMeta>()
        if (VolatileSessionVault.hasSessionKey()) {
            list.add(
                ManagedKeyMeta(
                    id = RAM_SESSION_KEY_ID,
                    name = "مفتاح الجلسة (ذاكرة فقط)",
                    isRamOnly = true,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        persisted.forEach {
            list.add(
                ManagedKeyMeta(
                    id = it.id,
                    name = it.name,
                    isRamOnly = false,
                    createdAtMillis = it.createdAtMillis
                )
            )
        }
        return list
    }

    private fun unwrapKeyEntryLocked(entry: WrappedKeyEntry): CharArray? {
        var decryptedBytes: ByteArray? = null
        return try {
            val masterKey = getOrCreateMasterKey()
            val iv = Base64.decode(entry.ivBase64, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(entry.cipherBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            decryptedBytes = cipher.doFinal(cipherBytes)
            String(decryptedBytes, StandardCharsets.UTF_8).toCharArray()
        } catch (_: Exception) {
            null
        } finally {
            decryptedBytes?.let { Arrays.fill(it, 0.toByte()) }
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE_PROVIDER
        )
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun readEntriesLocked(context: Context): List<WrappedKeyEntry> {
        val file = File(context.filesDir, VAULT_FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText(StandardCharsets.UTF_8)
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        WrappedKeyEntry(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            ivBase64 = obj.getString("iv"),
                            cipherBase64 = obj.getString("ct"),
                            createdAtMillis = obj.optLong("ts", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeEntriesLocked(context: Context, entries: List<WrappedKeyEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            val obj = JSONObject().apply {
                put("id", entry.id)
                put("name", entry.name)
                put("iv", entry.ivBase64)
                put("ct", entry.cipherBase64)
                put("ts", entry.createdAtMillis)
            }
            array.put(obj)
        }
        val file = File(context.filesDir, VAULT_FILE_NAME)
        file.writeText(array.toString(), StandardCharsets.UTF_8)
    }
}
