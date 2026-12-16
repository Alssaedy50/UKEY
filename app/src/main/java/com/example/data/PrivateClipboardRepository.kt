package com.example.data

import android.content.Context
import com.example.crypto.KeystoreCryptoBox
import com.example.crypto.VolatileSessionVault
import com.example.security.VaultLockManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

data class ClipboardClip(
    val id: String,
    val content: String,
    val isPinned: Boolean,
    val isEncrypted: Boolean,
    val createdAtMillis: Long
)

/**
 * حافظة الكيبورد الخاصة بتحكم كامل للمستخدم:
 * - تبويب «نصوص عادية» محفوظة بشكل دائم حتى يحذفها المستخدم أو يثبّتها.
 * - تبويب «نصوص مشفرة» محفوظة مشفرة عبر AES-256-GCM + Android Keystore ومقفلة بالبصمة/PIN.
 * - لا يوجد حذف تلقائي إجباري؛ التنظيف التلقائي وتفريغ حافظة النظام خياران اختياريان بيد المستخدم فقط.
 */
object PrivateClipboardRepository {

    private const val PLAIN_CLIPS_FILE = "shield_plain_clips_v1.json"
    private const val ENCRYPTED_CLIPS_FILE = "shield_encrypted_clips_v1.enc"
    private val lock = Any()

    private val _plainClips = MutableStateFlow<List<ClipboardClip>>(emptyList())
    val plainClips: StateFlow<List<ClipboardClip>> = _plainClips.asStateFlow()

    private val _encryptedClips = MutableStateFlow<List<ClipboardClip>>(emptyList())
    val encryptedClips: StateFlow<List<ClipboardClip>> = _encryptedClips.asStateFlow()

    fun refreshAll(context: Context, optionalAutoDeleteMinutes: Int = 0) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) {
            _plainClips.value = emptyList()
            _encryptedClips.value = emptyList()
            return
        }
        synchronized(lock) {
            val rawPlain = readPlainLocked(context)
            val loadedPlain = pruneOptionalExpired(rawPlain, optionalAutoDeleteMinutes)
            if (loadedPlain.size != rawPlain.size) {
                writePlainLocked(context, loadedPlain)
            }
            _plainClips.value = sortClips(loadedPlain)
        }
        loadEncryptedIfUnlocked(context, 0)
    }

    fun loadEncryptedIfUnlocked(context: Context, optionalAutoDeleteMinutes: Int = 0) {
        if (!VaultLockManager.state.value.isVaultUnlocked || !KeystoreCryptoBox.isDeviceUnlocked(context)) {
            clearEncryptedFromMemory()
            return
        }
        synchronized(lock) {
            // النصوص المقفلة داخل الخزنة لا تُحذف تلقائياً أبداً
            val loadedEnc = readEncryptedLocked(context)
            _encryptedClips.value = sortClips(loadedEnc)
        }
    }

    fun clearEncryptedFromMemory() {
        synchronized(lock) {
            _encryptedClips.value = emptyList()
        }
    }

    fun savePlainClip(context: Context, text: String, optionalAutoDeleteMinutes: Int = 60): Boolean {
        val clean = text.trim()
        if (clean.isEmpty() || !KeystoreCryptoBox.isDeviceUnlocked(context)) return false
        synchronized(lock) {
            val list = pruneOptionalExpired(readPlainLocked(context), optionalAutoDeleteMinutes).toMutableList()
            if (list.any { it.content == clean }) {
                writePlainLocked(context, list)
                _plainClips.value = sortClips(list)
                return true
            }
            list.add(
                0,
                ClipboardClip(
                    id = UUID.randomUUID().toString(),
                    content = clean,
                    isPinned = false,
                    isEncrypted = false,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            writePlainLocked(context, list)
            _plainClips.value = sortClips(list)
            return true
        }
    }

    fun saveEncryptedClip(
        context: Context,
        text: String,
        clearSystemClipboardAfterSave: Boolean
    ): Result<Unit> {
        val clean = text.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("لا يوجد نص لحفظه"))
        }
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) {
            return Result.failure(IllegalStateException("الجهاز مقفل حالياً"))
        }
        synchronized(lock) {
            val list = readEncryptedLocked(context).toMutableList()
            if (list.none { it.content == clean }) {
                list.add(
                    0,
                    ClipboardClip(
                        id = UUID.randomUUID().toString(),
                        content = clean,
                        isPinned = false,
                        isEncrypted = true,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
            }
            val saved = writeEncryptedLocked(context, list)
            if (!saved) {
                return Result.failure(IllegalStateException("تعذر حفظ النص في الحافظة المشفرة"))
            }
            if (VaultLockManager.state.value.isVaultUnlocked) {
                _encryptedClips.value = sortClips(list)
            }
            if (clearSystemClipboardAfterSave) {
                VolatileSessionVault.clearClipboardNow(context)
            }
            return Result.success(Unit)
        }
    }

    fun togglePin(context: Context, clipId: String, encryptedTab: Boolean) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        synchronized(lock) {
            if (encryptedTab) {
                if (!VaultLockManager.state.value.isVaultUnlocked) return
                val updated = readEncryptedLocked(context).map {
                    if (it.id == clipId) it.copy(isPinned = !it.isPinned) else it
                }
                if (writeEncryptedLocked(context, updated)) {
                    _encryptedClips.value = sortClips(updated)
                }
            } else {
                val updated = readPlainLocked(context).map {
                    if (it.id == clipId) it.copy(isPinned = !it.isPinned) else it
                }
                writePlainLocked(context, updated)
                _plainClips.value = sortClips(updated)
            }
        }
    }

    fun updateClipContent(context: Context, clipId: String, newText: String, encryptedTab: Boolean): Boolean {
        val clean = newText.trim()
        if (clean.isEmpty() || !KeystoreCryptoBox.isDeviceUnlocked(context)) return false
        if (encryptedTab && !VaultLockManager.state.value.isVaultUnlocked) return false
        synchronized(lock) {
            if (encryptedTab) {
                val updated = readEncryptedLocked(context).map {
                    if (it.id == clipId) it.copy(content = clean) else it
                }
                if (writeEncryptedLocked(context, updated)) {
                    _encryptedClips.value = sortClips(updated)
                    return true
                }
            } else {
                val updated = readPlainLocked(context).map {
                    if (it.id == clipId) it.copy(content = clean) else it
                }
                writePlainLocked(context, updated)
                _plainClips.value = sortClips(updated)
                return true
            }
        }
        return false
    }

    fun moveClipBetweenTabs(context: Context, clipId: String, fromEncryptedTab: Boolean): Boolean {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return false
        if (fromEncryptedTab && !VaultLockManager.state.value.isVaultUnlocked) return false
        synchronized(lock) {
            if (!fromEncryptedTab) {
                // Move Plain -> Encrypted (hides immediately from plain tab and stores in Keystore)
                val plainList = readPlainLocked(context).toMutableList()
                val target = plainList.firstOrNull { it.id == clipId } ?: return false
                plainList.removeAll { it.id == clipId }
                val encList = readEncryptedLocked(context).toMutableList()
                if (encList.none { it.content == target.content }) {
                    encList.add(0, target.copy(isEncrypted = true))
                }
                if (writeEncryptedLocked(context, encList)) {
                    writePlainLocked(context, plainList)
                    _plainClips.value = sortClips(plainList)
                    if (VaultLockManager.state.value.isVaultUnlocked) {
                        _encryptedClips.value = sortClips(encList)
                    }
                    return true
                }
            } else {
                // Move Encrypted -> Plain
                val encList = readEncryptedLocked(context).toMutableList()
                val target = encList.firstOrNull { it.id == clipId } ?: return false
                encList.removeAll { it.id == clipId }
                val plainList = readPlainLocked(context).toMutableList()
                if (plainList.none { it.content == target.content }) {
                    plainList.add(0, target.copy(isEncrypted = false, createdAtMillis = System.currentTimeMillis()))
                }
                if (writeEncryptedLocked(context, encList)) {
                    writePlainLocked(context, plainList)
                    _encryptedClips.value = sortClips(encList)
                    _plainClips.value = sortClips(plainList)
                    return true
                }
            }
        }
        return false
    }

    fun deleteClip(context: Context, clipId: String, encryptedTab: Boolean) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        synchronized(lock) {
            if (encryptedTab) {
                if (!VaultLockManager.state.value.isVaultUnlocked) return
                val updated = readEncryptedLocked(context).filterNot { it.id == clipId }
                if (writeEncryptedLocked(context, updated)) {
                    _encryptedClips.value = sortClips(updated)
                }
            } else {
                val updated = readPlainLocked(context).filterNot { it.id == clipId }
                writePlainLocked(context, updated)
                _plainClips.value = sortClips(updated)
            }
        }
    }

    private fun pruneOptionalExpired(
        clips: List<ClipboardClip>,
        autoDeleteMinutes: Int
    ): List<ClipboardClip> {
        if (autoDeleteMinutes <= 0) return clips
        val cutoff = System.currentTimeMillis() - autoDeleteMinutes * 60_000L
        // العناصر المثبتة (Pinned) لا تُحذف أبداً تلقائياً
        return clips.filter { it.isPinned || it.createdAtMillis >= cutoff }
    }

    private fun sortClips(clips: List<ClipboardClip>): List<ClipboardClip> =
        clips.sortedWith(
            compareByDescending<ClipboardClip> { it.isPinned }
                .thenByDescending { it.createdAtMillis }
        )

    private fun readPlainLocked(context: Context): List<ClipboardClip> {
        val file = File(context.applicationContext.filesDir, PLAIN_CLIPS_FILE)
        if (!file.exists()) return emptyList()
        return parseJsonArray(file.readText(StandardCharsets.UTF_8), isEncrypted = false)
    }

    private fun writePlainLocked(context: Context, clips: List<ClipboardClip>) {
        val file = File(context.applicationContext.filesDir, PLAIN_CLIPS_FILE)
        file.writeText(toJsonArray(clips), StandardCharsets.UTF_8)
    }

    private fun readEncryptedLocked(context: Context): List<ClipboardClip> {
        val raw = KeystoreCryptoBox.readEncryptedText(context, ENCRYPTED_CLIPS_FILE)
            ?: return emptyList()
        return parseJsonArray(raw, isEncrypted = true)
    }

    private fun writeEncryptedLocked(context: Context, clips: List<ClipboardClip>): Boolean {
        return KeystoreCryptoBox.writeEncryptedText(
            context,
            ENCRYPTED_CLIPS_FILE,
            toJsonArray(clips)
        )
    }

    private fun parseJsonArray(raw: String, isEncrypted: Boolean): List<ClipboardClip> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ClipboardClip(
                            id = o.getString("id"),
                            content = o.getString("text"),
                            isPinned = o.optBoolean("pin", false),
                            isEncrypted = isEncrypted,
                            createdAtMillis = o.optLong("ts", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun toJsonArray(clips: List<ClipboardClip>): String {
        val arr = JSONArray()
        clips.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("text", c.content)
                    put("pin", c.isPinned)
                    put("ts", c.createdAtMillis)
                }
            )
        }
        return arr.toString()
    }
}
