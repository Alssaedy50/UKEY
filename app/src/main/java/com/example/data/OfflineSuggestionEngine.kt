package com.example.data

import android.content.Context
import com.example.crypto.KeystoreCryptoBox
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

data class DictionaryStats(
    val baseWords: Int = 0,
    val baseLinks: Int = 0,
    val userWords: Int = 0,
    val userLinks: Int = 0
)

/**
 * محرك الاقتراحات الأوفلاين الاحترافي لـ UKEY:
 * - قاعدة مدمجة بآلاف الكلمات (ukey_dict.txt) ومئات الجمل الطبيعية (ukey_phrases.txt).
 * - دعم Trigram (آخر كلمتين -> الكلمة التالية) + Bigram (الكلمة السابقة -> التالية) + أولوية الأحدث (Recency).
 * - تطبيع ذكي للهمزات والألف والتاء المربوطة عند البحث.
 * - تعلّم تلقائي خفيف أثناء الكتابة العادية (يتجاهل الأرقام وكلمات المرور تلقائياً) وحفظ مشفّر عبر Android Keystore.
 */
object OfflineSuggestionEngine {

    private const val ASSET_DICT = "ukey_dict.txt"
    private const val ASSET_PHRASES = "ukey_phrases.txt"
    private const val USER_FEED_FILE_V2 = "ukey_user_feed_v2.enc"
    private const val USER_FEED_FILE_V1 = "ukey_user_feed_v1.enc"

    private const val MAX_USER_WORDS = 6000
    private const val MAX_USER_BIGRAMS = 4000
    private const val MAX_USER_TRIGRAMS = 4000

    private val lock = Any()
    private var baseLoaded = false
    private var userFeedLoaded = false
    private var recencyClock: Long = 1L
    private var liveLearnDirtyCount = 0

    private val baseWords = ArrayList<String>(5000)
    private val baseNormalized = ArrayList<String>(5000)
    private val baseWordSet = HashSet<String>(6000)
    private val baseBigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private val baseTrigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private var baseLinkCount = 0

    private val userWordFreq = LinkedHashMap<String, Int>()
    private val userWordRecency = HashMap<String, Long>()
    private val userBigrams = LinkedHashMap<String, MutableMap<String, Int>>()
    private val userTrigrams = LinkedHashMap<String, MutableMap<String, Int>>()

    fun ensureLoaded(context: Context) {
        synchronized(lock) {
            if (!baseLoaded) {
                loadBaseDictionaryLocked(context)
                loadBasePhrasesLocked(context)
                baseLoaded = true
            }
            if (!userFeedLoaded && KeystoreCryptoBox.isDeviceUnlocked(context)) {
                loadUserFeedLocked(context)
                userFeedLoaded = true
            }
        }
    }

    private fun loadBaseDictionaryLocked(context: Context) {
        runCatching {
            context.assets.open(ASSET_DICT).use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).useLines { lines ->
                    lines.forEach { raw ->
                        val w = raw.trim()
                        if (w.length >= 2 && baseWordSet.add(w)) {
                            baseWords.add(w)
                            baseNormalized.add(normalize(w))
                        }
                    }
                }
            }
        }
    }

    private fun loadBasePhrasesLocked(context: Context) {
        runCatching {
            context.assets.open(ASSET_PHRASES).use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).useLines { lines ->
                    lines.forEach { line ->
                        val tokens = tokenize(line)
                        if (tokens.size < 2) return@forEach
                        var prev2: String? = null
                        var prev1: String? = null
                        for (tok in tokens) {
                            if (tok.length in 2..36 && !looksLikeSecret(tok)) {
                                if (baseWordSet.add(tok)) {
                                    baseWords.add(tok)
                                    baseNormalized.add(normalize(tok))
                                }
                                if (prev1 != null) {
                                    val np1 = normalize(prev1)
                                    val bMap = baseBigrams.getOrPut(np1) { LinkedHashMap() }
                                    val prevCnt = bMap[tok]
                                    if (prevCnt == null) baseLinkCount++
                                    bMap[tok] = (prevCnt ?: 0) + 1
                                }
                                if (prev2 != null && prev1 != null) {
                                    val triKey = "${normalize(prev2)}|${normalize(prev1)}"
                                    val tMap = baseTrigrams.getOrPut(triKey) { LinkedHashMap() }
                                    val prevCnt = tMap[tok]
                                    if (prevCnt == null) baseLinkCount++
                                    tMap[tok] = (prevCnt ?: 0) + 1
                                }
                                prev2 = prev1
                                prev1 = tok
                            } else {
                                prev2 = null
                                prev1 = null
                            }
                        }
                    }
                }
            }
        }
    }

    fun getUserFeedWordCount(): Int = synchronized(lock) { userWordFreq.size }

    fun getStats(context: Context): DictionaryStats {
        ensureLoaded(context)
        return synchronized(lock) {
            val userLinkTotal = userBigrams.values.sumOf { it.size } + userTrigrams.values.sumOf { it.size }
            DictionaryStats(
                baseWords = baseWords.size,
                baseLinks = baseLinkCount,
                userWords = userWordFreq.size,
                userLinks = userLinkTotal
            )
        }
    }

    fun feedText(context: Context, rawText: String): Pair<Int, Int> {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return 0 to 0
        ensureLoaded(context)
        val lines = rawText.split('\n', '\r', '.', '؟', '!', '،', '؛', ',')
        var wordsAdded = 0
        var linksAdded = 0

        synchronized(lock) {
            for (segment in lines) {
                val tokens = tokenize(segment)
                if (tokens.isEmpty()) continue
                var prev2: String? = null
                var prev1: String? = null
                for (tok in tokens) {
                    if (tok.length in 2..36 && !looksLikeSecret(tok)) {
                        val addedW = recordUserWordLocked(tok)
                        if (addedW) wordsAdded++

                        if (prev1 != null) {
                            if (recordUserBigramLocked(prev1, tok)) linksAdded++
                        }
                        if (prev2 != null && prev1 != null) {
                            if (recordUserTrigramLocked(prev2, prev1, tok)) linksAdded++
                        }
                        prev2 = prev1
                        prev1 = tok
                    } else {
                        prev2 = null
                        prev1 = null
                    }
                }
            }
            liveLearnDirtyCount = 0
            saveUserFeedLocked(context)
        }
        return wordsAdded to linksAdded
    }

    /**
     * تعلّم تلقائي خفيف أثناء الكتابة العادية لرفع دقة التوقع وترجيح الأحدث.
     */
    fun learnCommittedWord(
        context: Context,
        word: String,
        previousWord: String?,
        previousWord2: String?
    ) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        val clean = word.trim()
        if (clean.length !in 2..36 || looksLikeSecret(clean)) return
        if (!clean.all { it.isLetter() || it == 'ـ' }) return
        ensureLoaded(context)

        synchronized(lock) {
            recordUserWordLocked(clean)
            val p1 = previousWord?.trim()?.takeIf { it.length in 2..36 && !looksLikeSecret(it) }
            val p2 = previousWord2?.trim()?.takeIf { it.length in 2..36 && !looksLikeSecret(it) }
            if (p1 != null) recordUserBigramLocked(p1, clean)
            if (p2 != null && p1 != null) recordUserTrigramLocked(p2, p1, clean)
            liveLearnDirtyCount++
            if (liveLearnDirtyCount >= 12) {
                liveLearnDirtyCount = 0
                saveUserFeedLocked(context)
            }
        }
    }

    fun flushPendingLearning(context: Context) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        synchronized(lock) {
            if (liveLearnDirtyCount > 0) {
                liveLearnDirtyCount = 0
                saveUserFeedLocked(context)
            }
        }
    }

    private fun recordUserWordLocked(tok: String): Boolean {
        recencyClock++
        userWordRecency[tok] = recencyClock
        val existing = userWordFreq[tok]
        return if (existing == null) {
            if (userWordFreq.size < MAX_USER_WORDS) {
                userWordFreq[tok] = 1
                true
            } else {
                false
            }
        } else {
            userWordFreq[tok] = existing + 1
            false
        }
    }

    private fun recordUserBigramLocked(prev1: String, next: String): Boolean {
        val normPrev = normalize(prev1)
        val nextMap = userBigrams.getOrPut(normPrev) {
            if (userBigrams.size >= MAX_USER_BIGRAMS) return false
            LinkedHashMap()
        }
        val prevCount = nextMap[next]
        return if (prevCount == null) {
            nextMap[next] = 1
            true
        } else {
            nextMap[next] = prevCount + 1
            false
        }
    }

    private fun recordUserTrigramLocked(prev2: String, prev1: String, next: String): Boolean {
        val triKey = "${normalize(prev2)}|${normalize(prev1)}"
        val nextMap = userTrigrams.getOrPut(triKey) {
            if (userTrigrams.size >= MAX_USER_TRIGRAMS) return false
            LinkedHashMap()
        }
        val prevCount = nextMap[next]
        return if (prevCount == null) {
            nextMap[next] = 1
            true
        } else {
            nextMap[next] = prevCount + 1
            false
        }
    }

    fun clearUserFeed(context: Context) {
        synchronized(lock) {
            userWordFreq.clear()
            userWordRecency.clear()
            userBigrams.clear()
            userTrigrams.clear()
            liveLearnDirtyCount = 0
            if (KeystoreCryptoBox.isDeviceUnlocked(context)) {
                KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V2, "{}")
                KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V1, "{}")
            }
        }
    }

    fun suggest(
        context: Context,
        prefix: String,
        previousWord: String?,
        previousWord2: String? = null,
        limit: Int = 3
    ): List<String> {
        ensureLoaded(context)
        val cleanPrefix = prefix.trim()
        val results = LinkedHashSet<String>()

        synchronized(lock) {
            val normPrev1 = previousWord?.trim()?.takeIf { it.isNotEmpty() }?.let { normalize(it) }
            val normPrev2 = previousWord2?.trim()?.takeIf { it.isNotEmpty() }?.let { normalize(it) }
            val triKey = if (normPrev2 != null && normPrev1 != null) "$normPrev2|$normPrev1" else null

            // 1. وضع توقّع الكلمة التالية بعد المسافة (Trigram > Base Trigram > User Bigram > Base Bigram)
            if (cleanPrefix.isEmpty()) {
                if (triKey != null) {
                    addRankedEntries(userTrigrams[triKey], results, limit, useRecency = true)
                    if (results.size < limit) {
                        addRankedEntries(baseTrigrams[triKey], results, limit, useRecency = false)
                    }
                }
                if (results.size < limit && normPrev1 != null) {
                    addRankedEntries(userBigrams[normPrev1], results, limit, useRecency = true)
                }
                if (results.size < limit && normPrev1 != null) {
                    addRankedEntries(baseBigrams[normPrev1], results, limit, useRecency = false)
                }
                return results.toList()
            }

            val normPrefix = normalize(cleanPrefix)
            if (normPrefix.isEmpty()) return emptyList()

            // 2. إكمال الكلمة بذكاء سياقي: المطابقات التي تناسب Trigram/Bigram مع البادئة أولاً
            if (triKey != null) {
                addRankedPrefixEntries(userTrigrams[triKey], normPrefix, results, limit, useRecency = true)
                if (results.size < limit) {
                    addRankedPrefixEntries(baseTrigrams[triKey], normPrefix, results, limit, useRecency = false)
                }
            }
            if (results.size < limit && normPrev1 != null) {
                addRankedPrefixEntries(userBigrams[normPrev1], normPrefix, results, limit, useRecency = true)
                if (results.size < limit) {
                    addRankedPrefixEntries(baseBigrams[normPrev1], normPrefix, results, limit, useRecency = false)
                }
            }

            // 3. كلمات المستخدم (مرتبة حسب التكرار ثم الأحدث Recency)
            if (results.size < limit) {
                userWordFreq.entries
                    .asSequence()
                    .filter { (w, _) -> normalize(w).startsWith(normPrefix) }
                    .sortedWith(
                        compareByDescending<Map.Entry<String, Int>> { it.value }
                            .thenByDescending { userWordRecency[it.key] ?: 0L }
                    )
                    .forEach { (w, _) ->
                        if (results.size < limit) results.add(w)
                    }
            }

            // 4. استكمال من القاموس الأوفلاين المدمج
            if (results.size < limit) {
                for (i in baseWords.indices) {
                    if (baseNormalized[i].startsWith(normPrefix)) {
                        results.add(baseWords[i])
                        if (results.size >= limit) break
                    }
                }
            }
        }
        return results.toList()
    }

    private fun addRankedEntries(
        map: Map<String, Int>?,
        out: LinkedHashSet<String>,
        limit: Int,
        useRecency: Boolean
    ) {
        if (map.isNullOrEmpty() || out.size >= limit) return
        val sorted = if (useRecency) {
            map.entries.sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { userWordRecency[it.key] ?: 0L }
            )
        } else {
            map.entries.sortedByDescending { it.value }
        }
        for ((w, _) in sorted) {
            out.add(w)
            if (out.size >= limit) break
        }
    }

    private fun addRankedPrefixEntries(
        map: Map<String, Int>?,
        normPrefix: String,
        out: LinkedHashSet<String>,
        limit: Int,
        useRecency: Boolean
    ) {
        if (map.isNullOrEmpty() || out.size >= limit) return
        val filtered = map.entries.filter { (w, _) -> normalize(w).startsWith(normPrefix) }
        if (filtered.isEmpty()) return
        val sorted = if (useRecency) {
            filtered.sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { userWordRecency[it.key] ?: 0L }
            )
        } else {
            filtered.sortedByDescending { it.value }
        }
        for ((w, _) in sorted) {
            out.add(w)
            if (out.size >= limit) break
        }
    }

    private fun tokenize(text: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in text) {
            if (ch.isLetter() || ch == 'ـ') {
                sb.append(ch)
            } else if (sb.isNotEmpty()) {
                out.add(sb.toString())
                sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }

    private fun looksLikeSecret(token: String): Boolean {
        return token.any { it.isDigit() }
    }

    private fun normalize(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase()) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ة' -> sb.append('ه')
                'ى' -> sb.append('ي')
                'ً', 'ٌ', 'ٍ', 'َ', 'ُ', 'ِ', 'ّ', 'ْ', 'ـ' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun loadUserFeedLocked(context: Context) {
        val raw = KeystoreCryptoBox.readEncryptedText(context, USER_FEED_FILE_V2)
            ?: KeystoreCryptoBox.readEncryptedText(context, USER_FEED_FILE_V1)
            ?: return
        runCatching {
            val root = JSONObject(raw)
            recencyClock = root.optLong("clock", 1L).coerceAtLeast(1L)

            val wordsObj = root.optJSONObject("words")
            if (wordsObj != null) {
                val keys = wordsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    userWordFreq[k] = wordsObj.optInt(k, 1)
                }
            }

            val recObj = root.optJSONObject("recency")
            if (recObj != null) {
                val keys = recObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    userWordRecency[k] = recObj.optLong(k, 1L)
                }
            }

            val bgObj = root.optJSONObject("bigrams")
            if (bgObj != null) {
                val keys = bgObj.keys()
                while (keys.hasNext()) {
                    val prev = keys.next()
                    val inner = bgObj.optJSONObject(prev) ?: continue
                    val map = LinkedHashMap<String, Int>()
                    val ik = inner.keys()
                    while (ik.hasNext()) {
                        val nw = ik.next()
                        map[nw] = inner.optInt(nw, 1)
                    }
                    userBigrams[prev] = map
                }
            }

            val tgObj = root.optJSONObject("trigrams")
            if (tgObj != null) {
                val keys = tgObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val inner = tgObj.optJSONObject(key) ?: continue
                    val map = LinkedHashMap<String, Int>()
                    val ik = inner.keys()
                    while (ik.hasNext()) {
                        val nw = ik.next()
                        map[nw] = inner.optInt(nw, 1)
                    }
                    userTrigrams[key] = map
                }
            }
        }
    }

    private fun saveUserFeedLocked(context: Context) {
        val root = JSONObject()
        root.put("clock", recencyClock)

        val wordsObj = JSONObject()
        userWordFreq.forEach { (k, v) -> wordsObj.put(k, v) }
        root.put("words", wordsObj)

        val recObj = JSONObject()
        userWordRecency.forEach { (k, v) -> recObj.put(k, v) }
        root.put("recency", recObj)

        val bgObj = JSONObject()
        userBigrams.forEach { (prev, nexts) ->
            val inner = JSONObject()
            nexts.forEach { (nw, c) -> inner.put(nw, c) }
            bgObj.put(prev, inner)
        }
        root.put("bigrams", bgObj)

        val tgObj = JSONObject()
        userTrigrams.forEach { (triKey, nexts) ->
            val inner = JSONObject()
            nexts.forEach { (nw, c) -> inner.put(nw, c) }
            tgObj.put(triKey, inner)
        }
        root.put("trigrams", tgObj)

        KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V2, root.toString())
    }
}
