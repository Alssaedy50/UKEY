package com.example.data

import android.content.Context
import com.example.crypto.KeystoreCryptoBox
import com.example.crypto.VolatileSessionVault
import com.example.ime.KeyboardStabilityHelper
import com.example.security.VaultLockManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID

data class ClipboardClip(
    val id: String,
    val content: String,
    val isPinned: Boolean,
    val isEncrypted: Boolean,
    val createdAtMillis: Long,
    val blobFile: String? = null,
    val fullLength: Int = content.length,
    val contentHash: String = ""
) {
    val isExternalBlob: Boolean get() = !blobFile.isNullOrBlank()
}

/**
 * حافظة الكيبورد الخاصة بتحكم كامل للمستخدم — معمارية الفهرس الخفيف + الملفات الخارجية (v1.0.113):
 * - تحفظ النصوص بأي طول (حتى ملايين الأحرف) بدون أي اقتطاع للنص الأصلي.
 * - أي نص يتجاوز 2,048 حرفاً يُخزّن كاملاً في ملف مستقل داخل clipboard_blobs، بينما يحفظ الفهرس فقط
 *   المعاينة القصيرة والطول الكامل وبصمة SHA-256 لضمان فتح فوري وصفر تهنيج في الذاكرة والقرص.
 * - تبويب «نصوص مشفرة» يستخدم تشفيراً ثنائياً مباشراً عبر AES-256-GCM + Android Keystore.
 */
object PrivateClipboardRepository {

    private const val PLAIN_CLIPS_FILE = "shield_plain_clips_v1.json"
    private const val ENCRYPTED_CLIPS_FILE = "shield_encrypted_clips_v1.enc"
    private const val BLOBS_DIR_NAME = "clipboard_blobs"
    const val INLINE_THRESHOLD_CHARS = 2_048
    const val PREVIEW_MAX_CHARS = 240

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
            val (migratedPlain, didMigrate) = migrateOversizedClipsLocked(context, rawPlain, encrypted = false)
            val loadedPlain = pruneOptionalExpiredLocked(context, migratedPlain, optionalAutoDeleteMinutes)
            if (didMigrate || loadedPlain.size != migratedPlain.size) {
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
            val rawEnc = readEncryptedLocked(context)
            val (migratedEnc, didMigrate) = migrateOversizedClipsLocked(context, rawEnc, encrypted = true)
            if (didMigrate) {
                writeEncryptedLocked(context, migratedEnc)
            }
            _encryptedClips.value = sortClips(migratedEnc)
        }
    }

    fun clearEncryptedFromMemory() {
        synchronized(lock) {
            _encryptedClips.value = emptyList()
        }
    }

    fun savePlainClip(context: Context, text: String, optionalAutoDeleteMinutes: Int = 60): Boolean {
        return savePlainClipAndReturn(context, text, optionalAutoDeleteMinutes) != null
    }

    fun savePlainClipAndReturn(
        context: Context,
        text: String,
        optionalAutoDeleteMinutes: Int = 60
    ): ClipboardClip? {
        val clean = text.trim()
        if (clean.isEmpty() || !KeystoreCryptoBox.isDeviceUnlocked(context)) return null
        val hash = sha256Hex(clean)
        synchronized(lock) {
            val raw = readPlainLocked(context)
            val (migrated, didMigrate) = migrateOversizedClipsLocked(context, raw, encrypted = false)
            val list = pruneOptionalExpiredLocked(context, migrated, optionalAutoDeleteMinutes).toMutableList()
            val existingIdx = list.indexOfFirst { clipMatchesHashOrContent(it, hash, clean) }
            if (existingIdx >= 0) {
                val existing = list[existingIdx].let {
                    if (it.contentHash.isBlank()) it.copy(contentHash = hash, fullLength = clean.length) else it
                }
                list[existingIdx] = existing
                if (didMigrate || list.size != migrated.size) {
                    writePlainLocked(context, list)
                }
                _plainClips.value = sortClips(list)
                return existing
            }
            val newClip = buildClipForStorageLocked(
                context = context,
                id = UUID.randomUUID().toString(),
                fullText = clean,
                hash = hash,
                isPinned = false,
                isEncrypted = false,
                createdAtMillis = System.currentTimeMillis()
            ) ?: return null
            list.add(0, newClip)
            writePlainLocked(context, list)
            _plainClips.value = sortClips(list)
            return newClip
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
        val hash = sha256Hex(clean)
        synchronized(lock) {
            val raw = readEncryptedLocked(context)
            val (migrated, _) = migrateOversizedClipsLocked(context, raw, encrypted = true)
            val list = migrated.toMutableList()
            if (list.none { clipMatchesHashOrContent(it, hash, clean) }) {
                val newClip = buildClipForStorageLocked(
                    context = context,
                    id = UUID.randomUUID().toString(),
                    fullText = clean,
                    hash = hash,
                    isPinned = false,
                    isEncrypted = true,
                    createdAtMillis = System.currentTimeMillis()
                ) ?: return Result.failure(IllegalStateException("تعذر حفظ النص في الحافظة المشفرة"))
                list.add(0, newClip)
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

    /**
     * قراءة النص الكامل للعنصر (سواء كان مضمّناً في الفهرس أو مخزناً في ملف خارجي مهما كان طوله).
     */
    fun resolveFullContent(context: Context, clip: ClipboardClip): String {
        val blobName = clip.blobFile
        if (blobName.isNullOrBlank()) return clip.content
        val file = File(blobsDir(context), blobName)
        if (!file.exists()) return clip.content
        return runCatching {
            if (clip.isEncrypted) {
                KeystoreCryptoBox.readEncryptedBinaryFile(context, file) ?: clip.content
            } else {
                file.readText(StandardCharsets.UTF_8)
            }
        }.getOrDefault(clip.content)
    }

    /**
     * قراءة متدفقة على دفعات آمنة (BufferedReader للملفات العادية) حتى لا يُحمّل نص ضخم بحجم عدة ميجابايت
     * دفعة واحدة في الذاكرة أثناء اللصق.
     * تعيد الدالة true للمتابعة أو false للإيقاف المبكر عند الإلغاء.
     */
    suspend fun streamContentChunks(
        context: Context,
        clip: ClipboardClip,
        chunkSize: Int = KeyboardStabilityHelper.DEFAULT_PASTE_CHUNK_SIZE,
        onChunk: suspend (chunk: String, processedChars: Int, totalChars: Int) -> Boolean
    ) {
        val safeChunk = chunkSize.coerceAtLeast(256)
        val blobName = clip.blobFile
        if (!blobName.isNullOrBlank() && !clip.isEncrypted) {
            val file = File(blobsDir(context), blobName)
            if (file.exists()) {
                val totalChars = clip.fullLength.coerceAtLeast(1)
                BufferedReader(InputStreamReader(FileInputStream(file), StandardCharsets.UTF_8), safeChunk * 2).use { reader ->
                    val buf = CharArray(safeChunk)
                    var carryHighSurrogate: Char? = null
                    var processed = 0
                    while (true) {
                        val read = reader.read(buf, 0, safeChunk)
                        if (read <= 0) {
                            if (carryHighSurrogate != null) {
                                processed += 1
                                onChunk(carryHighSurrogate.toString(), processed, maxOf(totalChars, processed))
                                carryHighSurrogate = null
                            }
                            break
                        }
                        val sb = StringBuilder(read + 1)
                        if (carryHighSurrogate != null) {
                            sb.append(carryHighSurrogate)
                            carryHighSurrogate = null
                        }
                        var end = read
                        if (end > 0 && Character.isHighSurrogate(buf[end - 1])) {
                            carryHighSurrogate = buf[end - 1]
                            end -= 1
                        }
                        if (end > 0) {
                            sb.append(buf, 0, end)
                        }
                        if (sb.isNotEmpty()) {
                            processed += sb.length
                            val keepGoing = onChunk(sb.toString(), processed, maxOf(totalChars, processed))
                            if (!keepGoing) return
                        }
                    }
                }
                return
            }
        }

        val full = resolveFullContent(context, clip)
        val chunks = KeyboardStabilityHelper.splitIntoPasteChunks(full, safeChunk)
        var processed = 0
        val total = full.length.coerceAtLeast(1)
        for (chunk in chunks) {
            processed += chunk.length
            if (!onChunk(chunk, processed, total)) return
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
        val hash = sha256Hex(clean)
        synchronized(lock) {
            if (encryptedTab) {
                val current = readEncryptedLocked(context)
                val target = current.firstOrNull { it.id == clipId } ?: return false
                val replacement = buildClipForStorageLocked(
                    context = context,
                    id = target.id,
                    fullText = clean,
                    hash = hash,
                    isPinned = target.isPinned,
                    isEncrypted = true,
                    createdAtMillis = target.createdAtMillis
                ) ?: return false
                val updated = current.map { if (it.id == clipId) replacement else it }
                if (writeEncryptedLocked(context, updated)) {
                    if (target.blobFile != null && target.blobFile != replacement.blobFile) {
                        deleteBlobQuietly(context, target.blobFile)
                    }
                    _encryptedClips.value = sortClips(updated)
                    return true
                }
            } else {
                val current = readPlainLocked(context)
                val target = current.firstOrNull { it.id == clipId } ?: return false
                val replacement = buildClipForStorageLocked(
                    context = context,
                    id = target.id,
                    fullText = clean,
                    hash = hash,
                    isPinned = target.isPinned,
                    isEncrypted = false,
                    createdAtMillis = target.createdAtMillis
                ) ?: return false
                val updated = current.map { if (it.id == clipId) replacement else it }
                writePlainLocked(context, updated)
                if (target.blobFile != null && target.blobFile != replacement.blobFile) {
                    deleteBlobQuietly(context, target.blobFile)
                }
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
                val plainList = readPlainLocked(context).toMutableList()
                val target = plainList.firstOrNull { it.id == clipId } ?: return false
                val fullText = resolveFullContent(context, target)
                val hash = target.contentHash.ifBlank { sha256Hex(fullText) }
                plainList.removeAll { it.id == clipId }
                val encList = readEncryptedLocked(context).toMutableList()
                if (encList.none { clipMatchesHashOrContent(it, hash, fullText) }) {
                    val movedClip = buildClipForStorageLocked(
                        context = context,
                        id = target.id,
                        fullText = fullText,
                        hash = hash,
                        isPinned = target.isPinned,
                        isEncrypted = true,
                        createdAtMillis = target.createdAtMillis
                    ) ?: return false
                    encList.add(0, movedClip)
                }
                if (writeEncryptedLocked(context, encList)) {
                    writePlainLocked(context, plainList)
                    deleteBlobQuietly(context, target.blobFile)
                    _plainClips.value = sortClips(plainList)
                    if (VaultLockManager.state.value.isVaultUnlocked) {
                        _encryptedClips.value = sortClips(encList)
                    }
                    return true
                }
            } else {
                val encList = readEncryptedLocked(context).toMutableList()
                val target = encList.firstOrNull { it.id == clipId } ?: return false
                val fullText = resolveFullContent(context, target)
                val hash = target.contentHash.ifBlank { sha256Hex(fullText) }
                encList.removeAll { it.id == clipId }
                val plainList = readPlainLocked(context).toMutableList()
                if (plainList.none { clipMatchesHashOrContent(it, hash, fullText) }) {
                    val movedClip = buildClipForStorageLocked(
                        context = context,
                        id = target.id,
                        fullText = fullText,
                        hash = hash,
                        isPinned = target.isPinned,
                        isEncrypted = false,
                        createdAtMillis = System.currentTimeMillis()
                    ) ?: return false
                    plainList.add(0, movedClip)
                }
                if (writeEncryptedLocked(context, encList)) {
                    writePlainLocked(context, plainList)
                    deleteBlobQuietly(context, target.blobFile)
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
                val current = readEncryptedLocked(context)
                val removed = current.filter { it.id == clipId }
                val updated = current.filterNot { it.id == clipId }
                if (writeEncryptedLocked(context, updated)) {
                    removed.forEach { deleteBlobQuietly(context, it.blobFile) }
                    _encryptedClips.value = sortClips(updated)
                }
            } else {
                val current = readPlainLocked(context)
                val removed = current.filter { it.id == clipId }
                val updated = current.filterNot { it.id == clipId }
                writePlainLocked(context, updated)
                removed.forEach { deleteBlobQuietly(context, it.blobFile) }
                _plainClips.value = sortClips(updated)
            }
        }
    }

    private fun buildClipForStorageLocked(
        context: Context,
        id: String,
        fullText: String,
        hash: String,
        isPinned: Boolean,
        isEncrypted: Boolean,
        createdAtMillis: Long
    ): ClipboardClip? {
        if (fullText.length <= INLINE_THRESHOLD_CHARS) {
            return ClipboardClip(
                id = id,
                content = fullText,
                isPinned = isPinned,
                isEncrypted = isEncrypted,
                createdAtMillis = createdAtMillis,
                blobFile = null,
                fullLength = fullText.length,
                contentHash = hash
            )
        }
        val dir = blobsDir(context)
        if (!dir.exists()) dir.mkdirs()
        val blobName = if (isEncrypted) "enc_${id}.enc" else "plain_${id}.txt"
        val targetFile = File(dir, blobName)
        val ok = if (isEncrypted) {
            KeystoreCryptoBox.writeEncryptedBinaryFile(context, targetFile, fullText)
        } else {
            runCatching {
                val tmp = File(dir, "${blobName}.tmp")
                tmp.writeText(fullText, StandardCharsets.UTF_8)
                if (!tmp.renameTo(targetFile)) {
                    tmp.copyTo(targetFile, overwrite = true)
                    tmp.delete()
                }
                true
            }.getOrDefault(false)
        }
        if (!ok) return null
        val preview = KeyboardStabilityHelper.buildQuickPreview(fullText, PREVIEW_MAX_CHARS)
        return ClipboardClip(
            id = id,
            content = preview,
            isPinned = isPinned,
            isEncrypted = isEncrypted,
            createdAtMillis = createdAtMillis,
            blobFile = blobName,
            fullLength = fullText.length,
            contentHash = hash
        )
    }

    private fun migrateOversizedClipsLocked(
        context: Context,
        clips: List<ClipboardClip>,
        encrypted: Boolean
    ): Pair<List<ClipboardClip>, Boolean> {
        var migratedAny = false
        val out = clips.map { clip ->
            if (!clip.isExternalBlob && clip.content.length > INLINE_THRESHOLD_CHARS) {
                val hash = clip.contentHash.ifBlank { sha256Hex(clip.content) }
                val externalized = buildClipForStorageLocked(
                    context = context,
                    id = clip.id,
                    fullText = clip.content,
                    hash = hash,
                    isPinned = clip.isPinned,
                    isEncrypted = encrypted,
                    createdAtMillis = clip.createdAtMillis
                )
                if (externalized != null) {
                    migratedAny = true
                    externalized
                } else {
                    clip
                }
            } else {
                clip
            }
        }
        return out to migratedAny
    }

    private fun clipMatchesHashOrContent(clip: ClipboardClip, targetHash: String, cleanText: String): Boolean {
        if (clip.contentHash.isNotBlank()) {
            return clip.contentHash == targetHash
        }
        return !clip.isExternalBlob && clip.content == cleanText
    }

    private fun pruneOptionalExpiredLocked(
        context: Context,
        clips: List<ClipboardClip>,
        autoDeleteMinutes: Int
    ): List<ClipboardClip> {
        if (autoDeleteMinutes <= 0) return clips
        val cutoff = System.currentTimeMillis() - autoDeleteMinutes * 60_000L
        val kept = ArrayList<ClipboardClip>(clips.size)
        clips.forEach { clip ->
            if (clip.isPinned || clip.createdAtMillis >= cutoff) {
                kept.add(clip)
            } else {
                deleteBlobQuietly(context, clip.blobFile)
            }
        }
        return kept
    }

    private fun blobsDir(context: Context): File =
        File(context.applicationContext.filesDir, BLOBS_DIR_NAME)

    private fun deleteBlobQuietly(context: Context, blobName: String?) {
        if (blobName.isNullOrBlank()) return
        runCatching { File(blobsDir(context), blobName).delete() }
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(StandardCharsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            if (v < 16) sb.append('0')
            sb.append(v.toString(16))
        }
        return sb.toString()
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
        val tmp = File(context.applicationContext.filesDir, "$PLAIN_CLIPS_FILE.tmp")
        tmp.writeText(toJsonArray(clips), StandardCharsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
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
                    val text = o.getString("text")
                    val blob = o.optString("blob", "").ifBlank { null }
                    val len = o.optInt("len", text.length).coerceAtLeast(text.length)
                    val hash = o.optString("hash", "")
                    add(
                        ClipboardClip(
                            id = o.getString("id"),
                            content = text,
                            isPinned = o.optBoolean("pin", false),
                            isEncrypted = isEncrypted,
                            createdAtMillis = o.optLong("ts", 0L),
                            blobFile = blob,
                            fullLength = len,
                            contentHash = hash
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
                    if (!c.blobFile.isNullOrBlank()) {
                        put("blob", c.blobFile)
                    }
                    put("len", c.fullLength)
                    if (c.contentHash.isNotBlank()) {
                        put("hash", c.contentHash)
                    }
                }
            )
        }
        return arr.toString()
    }
}
