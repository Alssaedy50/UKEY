package com.example.data

import android.content.Context
import com.example.crypto.KeystoreCryptoBox
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * محرك الاقتراحات الأوفلاين بالكامل لـ UKEY:
 * - قاعدة جاهزة مدمجة بأكثر من 2,500 كلمة عربية وإنجليزية (تُحمّل مرة واحدة محلياً).
 * - تطبيع ذكي للهمزات والألف والتاء المربوطة عند البحث (مثلاً: الى -> إلى، ان -> أن/إن).
 * - دعم «التغذية اليدوية بالجمل والكلمات»: يستخرج الكلمات وثنائيات الجمل (Bigrams) ويحفظها
 *   مشفرة محلياً عبر AES-256-GCM + Android Keystore، ويتنبأ بالكلمة التالية تلقائياً.
 */
object OfflineSuggestionEngine {

    private const val ASSET_DICT = "ukey_dict.txt"
    private const val USER_FEED_FILE = "ukey_user_feed_v1.enc"
    private const val MAX_USER_WORDS = 2000
    private const val MAX_USER_BIGRAMS = 1500

    private val lock = Any()
    private var baseLoaded = false
    private var userFeedLoaded = false

    private val baseWords = ArrayList<String>(3000)
    private val baseNormalized = ArrayList<String>(3000)

    private val userWordFreq = LinkedHashMap<String, Int>()
    private val userBigrams = LinkedHashMap<String, MutableMap<String, Int>>()

    private val defaultBigrams: Map<String, List<String>> = mapOf(
        "السلام" to listOf("عليكم", "عليكم ورحمة"),
        "عليكم" to listOf("ورحمة", "السلام"),
        "ورحمة" to listOf("الله"),
        "الله" to listOf("وبركاته", "خيراً", "فيك", "يسعدك", "يحفظك"),
        "ان" to listOf("شاء", "الله"),
        "إن" to listOf("شاء", "الله"),
        "شاء" to listOf("الله"),
        "ما" to listOf("شاء", "في", "رايك"),
        "جزاك" to listOf("الله"),
        "بارك" to listOf("الله"),
        "صباح" to listOf("الخير", "النور"),
        "مساء" to listOf("الخير", "النور"),
        "كيف" to listOf("حالك", "الحال", "الأمور"),
        "الحمد" to listOf("لله"),
        "شكرا" to listOf("جزيلاً", "لك"),
        "شكراً" to listOf("جزيلاً", "لك"),
        "يعطيك" to listOf("العافية"),
        "تحت" to listOf("أمرك"),
        "لو" to listOf("سمحت"),
        "من" to listOf("فضلك", "جديد"),
        "على" to listOf("خير", "طول"),
        "لا" to listOf("بأس", "إله", "توجد")
    )

    fun ensureLoaded(context: Context) {
        synchronized(lock) {
            if (!baseLoaded) {
                runCatching {
                    context.assets.open(ASSET_DICT).use { stream ->
                        BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).useLines { lines ->
                            lines.forEach { raw ->
                                val w = raw.trim()
                                if (w.length >= 2) {
                                    baseWords.add(w)
                                    baseNormalized.add(normalize(w))
                                }
                            }
                        }
                    }
                }
                baseLoaded = true
            }
            if (!userFeedLoaded && KeystoreCryptoBox.isDeviceUnlocked(context)) {
                loadUserFeedLocked(context)
                userFeedLoaded = true
            }
        }
    }

    fun getUserFeedWordCount(): Int = synchronized(lock) { userWordFreq.size }

    fun feedText(context: Context, rawText: String): Pair<Int, Int> {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return 0 to 0
        ensureLoaded(context)
        val tokens = tokenize(rawText)
        if (tokens.isEmpty()) return 0 to 0

        var wordsAdded = 0
        var bigramsAdded = 0
        synchronized(lock) {
            var prev: String? = null
            for (tok in tokens) {
                if (tok.length in 2..36 && !looksLikeSecret(tok)) {
                    val existing = userWordFreq[tok]
                    if (existing == null) {
                        if (userWordFreq.size < MAX_USER_WORDS) {
                            userWordFreq[tok] = 1
                            wordsAdded++
                        }
                    } else {
                        userWordFreq[tok] = existing + 1
                    }

                    if (prev != null) {
                        val normPrev = normalize(prev)
                        val nextMap = userBigrams.getOrPut(normPrev) { LinkedHashMap() }
                        val prevCount = nextMap[tok]
                        if (prevCount == null) {
                            if (userBigrams.size < MAX_USER_BIGRAMS) {
                                nextMap[tok] = 1
                                bigramsAdded++
                            }
                        } else {
                            nextMap[tok] = prevCount + 1
                        }
                    }
                    prev = tok
                } else {
                    prev = null
                }
            }
            saveUserFeedLocked(context)
        }
        return wordsAdded to bigramsAdded
    }

    fun clearUserFeed(context: Context) {
        synchronized(lock) {
            userWordFreq.clear()
            userBigrams.clear()
            if (KeystoreCryptoBox.isDeviceUnlocked(context)) {
                KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE, "{}")
            }
        }
    }

    fun suggest(
        context: Context,
        prefix: String,
        previousWord: String?,
        limit: Int = 3
    ): List<String> {
        ensureLoaded(context)
        val cleanPrefix = prefix.trim()
        val results = LinkedHashSet<String>()

        synchronized(lock) {
            // 1. إذا كان المستخدم أنهى الكلمة للتو (مسافة) -> تنبؤ بالكلمة التالية (Bigrams)
            if (cleanPrefix.isEmpty()) {
                val prev = previousWord?.trim().orEmpty()
                if (prev.isNotEmpty()) {
                    val normPrev = normalize(prev)
                    userBigrams[normPrev]
                        ?.entries
                        ?.sortedByDescending { it.value }
                        ?.forEach { (w, _) ->
                            if (results.size < limit) results.add(w)
                        }
                    defaultBigrams[prev]?.forEach { w ->
                        if (results.size < limit) results.add(w)
                    }
                    defaultBigrams[normPrev]?.forEach { w ->
                        if (results.size < limit) results.add(w)
                    }
                }
                return results.toList()
            }

            val normPrefix = normalize(cleanPrefix)
            if (normPrefix.isEmpty()) return emptyList()

            // 2. أولوية لكلمات التغذية اليدوية للمستخدم (مرتبة حسب التكرار)
            userWordFreq.entries
                .asSequence()
                .filter { (w, _) -> normalize(w).startsWith(normPrefix) }
                .sortedByDescending { it.value }
                .forEach { (w, _) ->
                    if (results.size < limit) results.add(w)
                }

            // 3. استكمال من القاموس الأوفلاين المدمج (2,500+ كلمة)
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
        val raw = KeystoreCryptoBox.readEncryptedText(context, USER_FEED_FILE) ?: return
        runCatching {
            val root = JSONObject(raw)
            val wordsObj = root.optJSONObject("words")
            if (wordsObj != null) {
                val keys = wordsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    userWordFreq[k] = wordsObj.optInt(k, 1)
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
        }
    }

    private fun saveUserFeedLocked(context: Context) {
        val root = JSONObject()
        val wordsObj = JSONObject()
        userWordFreq.forEach { (k, v) -> wordsObj.put(k, v) }
        root.put("words", wordsObj)

        val bgObj = JSONObject()
        userBigrams.forEach { (prev, nexts) ->
            val inner = JSONObject()
            nexts.forEach { (nw, c) -> inner.put(nw, c) }
            bgObj.put(prev, inner)
        }
        root.put("bigrams", bgObj)
        KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE, root.toString())
    }
}
