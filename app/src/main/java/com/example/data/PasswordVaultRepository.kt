package com.example.data

import android.content.Context
import com.example.crypto.KeystoreCryptoBox
import com.example.security.VaultLockManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PasswordEntry(
    val id: String,
    val title: String,
    val username: String,
    val password: String,
    val updatedAtMillis: Long
)

/**
 * مستودع خزنة كلمات المرور المحلية المشفرة بالكامل عبر AES-256-GCM + Android Keystore.
 * لا تُحمل البيانات إلى الذاكرة إلا بعد فتح قفل البصمة/PIN وتُمسح من RAM فور القفل أو إغلاق الشاشة.
 */
object PasswordVaultRepository {

    private const val VAULT_FILE = "shield_passwords_vault_v1.enc"
    private val lock = Any()

    private val _entries = MutableStateFlow<List<PasswordEntry>>(emptyList())
    val entries: StateFlow<List<PasswordEntry>> = _entries.asStateFlow()

    fun loadIfUnlocked(context: Context) {
        if (!VaultLockManager.state.value.isVaultUnlocked || !KeystoreCryptoBox.isDeviceUnlocked(context)) {
            clearFromMemory()
            return
        }
        synchronized(lock) {
            _entries.value = readEntriesLocked(context)
        }
    }

    fun clearFromMemory() {
        synchronized(lock) {
            _entries.value = emptyList()
        }
    }

    fun saveEntry(
        context: Context,
        title: String,
        username: String,
        password: String,
        existingId: String? = null
    ): Result<PasswordEntry> {
        if (!VaultLockManager.state.value.isVaultUnlocked) {
            return Result.failure(IllegalStateException("الخزنة مقفلة"))
        }
        val cleanTitle = title.trim()
        val cleanUser = username.trim()
        if (cleanTitle.isEmpty() || password.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال الاسم وكلمة المرور"))
        }

        synchronized(lock) {
            val list = readEntriesLocked(context).toMutableList()
            val entry = PasswordEntry(
                id = existingId ?: UUID.randomUUID().toString(),
                title = cleanTitle,
                username = cleanUser,
                password = password,
                updatedAtMillis = System.currentTimeMillis()
            )
            val idx = list.indexOfFirst { it.id == entry.id }
            if (idx >= 0) {
                list[idx] = entry
            } else {
                list.add(0, entry)
            }
            val ok = writeEntriesLocked(context, list)
            return if (ok) {
                _entries.value = list.sortedByDescending { it.updatedAtMillis }
                Result.success(entry)
            } else {
                Result.failure(IllegalStateException("تعذر حفظ كلمة المرور مشفرة"))
            }
        }
    }

    fun deleteEntry(context: Context, id: String) {
        if (!VaultLockManager.state.value.isVaultUnlocked) return
        synchronized(lock) {
            val updated = readEntriesLocked(context).filterNot { it.id == id }
            if (writeEntriesLocked(context, updated)) {
                _entries.value = updated
            }
        }
    }

    fun search(query: String): List<PasswordEntry> {
        val q = query.trim()
        val list = _entries.value
        if (q.isEmpty()) return list
        return list.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.username.contains(q, ignoreCase = true)
        }
    }

    private fun readEntriesLocked(context: Context): List<PasswordEntry> {
        val raw = KeystoreCryptoBox.readEncryptedText(context, VAULT_FILE) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PasswordEntry(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            username = o.optString("user", ""),
                            password = o.getString("pass"),
                            updatedAtMillis = o.optLong("ts", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun writeEntriesLocked(context: Context, entries: List<PasswordEntry>): Boolean {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("user", e.username)
                    put("pass", e.password)
                    put("ts", e.updatedAtMillis)
                }
            )
        }
        return KeystoreCryptoBox.writeEncryptedText(context, VAULT_FILE, arr.toString())
    }
}
