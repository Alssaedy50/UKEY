package com.example.data

import android.content.Context
import com.example.crypto.KeystoreCryptoBox
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

data class DictionaryStats(
    val baseWords: Int = 0,
    val baseLinks: Int = 0,
    val userWords: Int = 0,
    val userLinks: Int = 0,
    val shortcutsCount: Int = 0,
    val medicalWords: Int = 0
)

data class PackImportResult(
    val wordsAdded: Int,
    val linksAdded: Int,
    val shortcutsAdded: Int
)

/**
 * محرك الذكاء الأوفلاين الموحّد لـ نُون (Noon):
 * - القاموس الأساسي (ukey_dict.txt) + الجمل الطبيعية (ukey_phrases.txt) + حزمة المصطلحات الطبية الاختيارية (noon_medical_pack.txt).
 * - دعم Trigram + Bigram + أولوية الأحدث (Recency) + تعلّم تلقائي مشفّر عبر Android Keystore.
 * - نظام اختصارات نصية تلقائية عند المسافة (مدمجة + طبية اختيارية + مخصصة من المستخدم).
 * - مستورد حزم موحّد (.txt UTF-8 أو لصق مباشر) بلا تكرار: السطر المحتوي على (=) اختصار، والسطور العادية تغذي القاموس، و(#) تعليق.
 * - حاسبة فورية داخل شريط الاقتراحات عند كتابة عملية حسابية تنتهي بـ (=).
 */
object OfflineSuggestionEngine {

    private const val ASSET_DICT = "ukey_dict.txt"
    private const val ASSET_PHRASES = "ukey_phrases.txt"
    private const val ASSET_MEDICAL_PACK = "noon_medical_pack.txt"
    private const val USER_FEED_FILE_V2 = "ukey_user_feed_v2.enc"
    private const val USER_FEED_FILE_V1 = "ukey_user_feed_v1.enc"

    private const val MAX_USER_WORDS = 8000
    private const val MAX_USER_BIGRAMS = 5000
    private const val MAX_USER_TRIGRAMS = 5000
    private const val MAX_USER_SHORTCUTS = 500
    private const val MIN_UNLISTED_WORD_FREQ = 3

    val PACK_CREATOR_PROMPT: String = """
أنشئ لي حزمة مصطلحات واختصارات مخصصة للوحة مفاتيح «نُون» بصيغة نص عادي (UTF-8) جاهزة للحفظ كملف .txt أو للصق المباشر، وفق القواعد التالية بدقة:
1. أي سطر يبدأ بـ # هو تعليق للتنظيم فقط.
2. لإنشاء اختصار يتوسع تلقائياً عند الضغط على المسافة، اكتبه بصيغة:
الاختصار = النص الكامل
(مثال: dx = Diagnosis أو ضغ = ضغط الدم أو سس = السلام عليكم ورحمة الله وبركاته)
3. لإضافة مصطلحات أو جمل لتغذية الاقتراحات (Trigram/Bigram)، اكتبها في سطور عادية بدون علامة (=).
4. لا تستخدم JSON أو XML أو جداول أو ترقيم، وتجنب تكرار نفس الاختصار.

المجال المطلوب للحزمة: [اكتب تخصصك هنا، مثل: طب القلب / جراحة / قانون / برمجة / رسائل يومية]
""".trimIndent()

    private val defaultShortcuts: Map<String, String> = linkedMapOf(
        "سس" to "السلام عليكم ورحمة الله وبركاته",
        "جج" to "جزاك الله خيراً",
        "بإ" to "بإذن الله تعالى",
        "شج" to "شكراً جزيلاً لك",
        "تمم" to "تم الاستلام، شكراً لك"
    )

    private val lock = Any()
    private var baseLoaded = false
    private var medicalLoaded = false
    private var medicalEnabled = false
    private var userFeedLoaded = false
    private var recencyClock: Long = 1L
    private var liveLearnDirtyCount = 0

    private val baseWords = ArrayList<String>(5200)
    private val baseNormalized = ArrayList<String>(5200)
    private val baseWordSet = HashSet<String>(6200)
    private val baseBigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private val baseTrigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private var baseLinkCount = 0

    private val medicalWords = ArrayList<String>(500)
    private val medicalNormalized = ArrayList<String>(500)
    private val medicalWordSet = HashSet<String>(600)
    private val medicalShortcuts = LinkedHashMap<String, String>()

    private val userWordFreq = LinkedHashMap<String, Int>()
    private val userWordRecency = HashMap<String, Long>()
    private val userBigrams = LinkedHashMap<String, MutableMap<String, Int>>()
    private val userTrigrams = LinkedHashMap<String, MutableMap<String, Int>>()
    private val userShortcuts = LinkedHashMap<String, String>()
    private val blockedUserWords = LinkedHashSet<String>()

    fun ensureLoaded(context: Context) {
        synchronized(lock) {
            if (!baseLoaded) {
                loadBaseDictionaryLocked(context)
                loadBasePhrasesLocked(context)
                baseLoaded = true
            }
            if (!medicalLoaded) {
                loadMedicalPackLocked(context)
                medicalLoaded = true
            }
            if (!userFeedLoaded && KeystoreCryptoBox.isDeviceUnlocked(context)) {
                loadUserFeedLocked(context)
                userFeedLoaded = true
            }
        }
    }

    fun setMedicalPackEnabled(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        synchronized(lock) {
            medicalEnabled = enabled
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

    private fun loadMedicalPackLocked(context: Context) {
        runCatching {
            context.assets.open(ASSET_MEDICAL_PACK).use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).useLines { lines ->
                    lines.forEach { rawLine ->
                        val line = rawLine.trim()
                        if (line.isEmpty() || line.startsWith("#")) return@forEach
                        val eqIdx = line.indexOf('=')
                        if (eqIdx > 0) {
                            val trigger = line.substring(0, eqIdx).trim()
                            val expansion = line.substring(eqIdx + 1).trim()
                            if (trigger.length in 1..20 && !trigger.any { it.isWhitespace() } && expansion.isNotEmpty()) {
                                medicalShortcuts[trigger.lowercase(Locale.ROOT)] = expansion
                                return@forEach
                            }
                        }
                        val tokens = tokenize(line)
                        for (tok in tokens) {
                            if (tok.length in 2..40 && !looksLikeSecret(tok) && medicalWordSet.add(tok)) {
                                medicalWords.add(tok)
                                medicalNormalized.add(normalize(tok))
                            }
                        }
                    }
                }
            }
        }
    }

    fun getUserFeedWordCount(): Int = synchronized(lock) { userWordFreq.size }

    fun getAllUserShortcuts(context: Context): Map<String, String> {
        ensureLoaded(context)
        return synchronized(lock) { LinkedHashMap(userShortcuts) }
    }

    fun deleteUserShortcut(context: Context, trigger: String) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        ensureLoaded(context)
        synchronized(lock) {
            userShortcuts.remove(trigger)
            saveUserFeedLocked(context)
        }
    }

    fun resolveShortcut(context: Context, token: String, isMedicalEnabled: Boolean = medicalEnabled): String? {
        ensureLoaded(context)
        val clean = token.trim()
        if (clean.isEmpty() || clean.length > 20) return null
        val lower = clean.lowercase(Locale.ROOT)
        synchronized(lock) {
            userShortcuts[clean]?.let { return it }
            userShortcuts[lower]?.let { return it }
            if (isMedicalEnabled) {
                medicalShortcuts[clean]?.let { return it }
                medicalShortcuts[lower]?.let { return it }
            }
            defaultShortcuts[clean]?.let { return it }
            defaultShortcuts[lower]?.let { return it }
        }
        return null
    }

    fun getStats(context: Context): DictionaryStats {
        ensureLoaded(context)
        return synchronized(lock) {
            val userLinkTotal = userBigrams.values.sumOf { it.size } + userTrigrams.values.sumOf { it.size }
            val activeShortcuts = defaultShortcuts.size + userShortcuts.size + if (medicalEnabled) medicalShortcuts.size else 0
            DictionaryStats(
                baseWords = baseWords.size,
                baseLinks = baseLinkCount,
                userWords = userWordFreq.size,
                userLinks = userLinkTotal,
                shortcutsCount = activeShortcuts,
                medicalWords = medicalWords.size
            )
        }
    }

    /**
     * مستورد الحزم الموحّد (.txt أو لصق مباشر):
     * - يتجاهل الأسطر الفارغة والأسطر التي تبدأ بـ #
     * - السطر المحتوي على (=) يُسجّل كاختصار تلقائي بدون تكرار
     * - باقي الأسطر تغذي القاموس والروابط (Trigram + Bigram) بدون تكرار
     */
    fun importPackText(context: Context, rawText: String): PackImportResult {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return PackImportResult(0, 0, 0)
        ensureLoaded(context)
        var wordsAdded = 0
        var linksAdded = 0
        var shortcutsAdded = 0

        synchronized(lock) {
            rawText.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEach

                val eqIdx = line.indexOf('=')
                if (eqIdx > 0) {
                    val trigger = line.substring(0, eqIdx).trim()
                    val expansion = line.substring(eqIdx + 1).trim()
                    if (trigger.length in 1..20 && !trigger.any { it.isWhitespace() } && expansion.isNotEmpty()) {
                        val key = trigger.lowercase(Locale.ROOT)
                        val existed = userShortcuts.containsKey(key)
                        if (existed || userShortcuts.size < MAX_USER_SHORTCUTS) {
                            userShortcuts[key] = expansion
                            if (!existed) shortcutsAdded++
                        }
                        return@forEach
                    }
                }

                val segments = line.split('.', '؟', '!', '،', '؛', ',')
                for (segment in segments) {
                    val tokens = tokenize(segment)
                    if (tokens.isEmpty()) continue
                    var prev2: String? = null
                    var prev1: String? = null
                    for (tok in tokens) {
                        if (tok.length in 2..36 && !looksLikeSecret(tok)) {
                            if (recordUserWordLocked(tok)) wordsAdded++
                            if (prev1 != null && recordUserBigramLocked(prev1, tok)) linksAdded++
                            if (prev2 != null && prev1 != null && recordUserTrigramLocked(prev2, prev1, tok)) linksAdded++
                            prev2 = prev1
                            prev1 = tok
                        } else {
                            prev2 = null
                            prev1 = null
                        }
                    }
                }
            }
            liveLearnDirtyCount = 0
            saveUserFeedLocked(context)
        }
        return PackImportResult(wordsAdded, linksAdded, shortcutsAdded)
    }

    fun feedText(context: Context, rawText: String): Pair<Int, Int> {
        val res = importPackText(context, rawText)
        return res.wordsAdded to res.linksAdded
    }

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
            if (normalize(clean) in blockedUserWords) return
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
            userShortcuts.clear()
            blockedUserWords.clear()
            liveLearnDirtyCount = 0
            if (KeystoreCryptoBox.isDeviceUnlocked(context)) {
                KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V2, "{}")
                KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V1, "{}")
            }
        }
    }

    fun forgetWord(context: Context, word: String) {
        val normTarget = normalize(word.trim())
        if (normTarget.isEmpty()) return
        ensureLoaded(context)
        synchronized(lock) {
            blockedUserWords.add(normTarget)
            val freqIter = userWordFreq.entries.iterator()
            while (freqIter.hasNext()) {
                if (normalize(freqIter.next().key) == normTarget) freqIter.remove()
            }
            val recIter = userWordRecency.entries.iterator()
            while (recIter.hasNext()) {
                if (normalize(recIter.next().key) == normTarget) recIter.remove()
            }
            userBigrams.values.forEach { inner ->
                val it = inner.entries.iterator()
                while (it.hasNext()) {
                    if (normalize(it.next().key) == normTarget) it.remove()
                }
            }
            userTrigrams.values.forEach { inner ->
                val it = inner.entries.iterator()
                while (it.hasNext()) {
                    if (normalize(it.next().key) == normTarget) it.remove()
                }
            }
            if (KeystoreCryptoBox.isDeviceUnlocked(context)) {
                saveUserFeedLocked(context)
            }
        }
    }

    private fun isEligibleSuggestionLocked(word: String, fromUserLayer: Boolean): Boolean {
        val norm = normalize(word)
        if (norm.isEmpty() || norm in blockedUserWords) return false
        if (!fromUserLayer) return true
        if (norm in baseWordSet || norm in medicalWordSet) return true
        return (userWordFreq[word] ?: 0) >= MIN_UNLISTED_WORD_FREQ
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

            // إذا طابق البادئة اختصاراً جاهزاً نعرضه كأول اقتراح فوري
            resolveShortcut(context, cleanPrefix, medicalEnabled)?.let { expanded ->
                results.add(expanded)
            }

            val normPrefix = normalize(cleanPrefix)
            if (normPrefix.isEmpty()) return results.toList()

            if (triKey != null && results.size < limit) {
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

            if (results.size < limit) {
                userWordFreq.entries
                    .asSequence()
                    .filter { (w, _) ->
                        isEligibleSuggestionLocked(w, fromUserLayer = true) &&
                            normalize(w).startsWith(normPrefix)
                    }
                    .sortedWith(
                        compareByDescending<Map.Entry<String, Int>> { it.value }
                            .thenByDescending { userWordRecency[it.key] ?: 0L }
                    )
                    .forEach { (w, _) ->
                        if (results.size < limit) results.add(w)
                    }
            }

            if (medicalEnabled && results.size < limit) {
                for (i in medicalWords.indices) {
                    if (medicalNormalized[i].startsWith(normPrefix) && medicalNormalized[i] !in blockedUserWords) {
                        results.add(medicalWords[i])
                        if (results.size >= limit) break
                    }
                }
            }

            if (results.size < limit) {
                for (i in baseWords.indices) {
                    if (baseNormalized[i].startsWith(normPrefix) && baseNormalized[i] !in blockedUserWords) {
                        results.add(baseWords[i])
                        if (results.size >= limit) break
                    }
                }
            }
        }
        return results.toList()
    }

    /**
     * حاسبة فورية أوفلاين: عند انتهاء النص بعلامة (=) تحسب العملية الحسابية الأخيرة وتعيد الناتج.
     */
    fun evaluateInlineMath(textBeforeCursor: String): String? {
        val trimmed = textBeforeCursor.trimEnd()
        if (!trimmed.endsWith("=")) return null
        val beforeEq = trimmed.dropLast(1).trimEnd()
        if (beforeEq.isEmpty()) return null

        val sb = StringBuilder()
        var idx = beforeEq.length - 1
        var hasOperator = false
        while (idx >= 0) {
            val ch = normalizeMathChar(beforeEq[idx])
            if (ch in '0'..'9' || ch == '.' || ch == '+' || ch == '-' || ch == '*' || ch == '/' || ch == '(' || ch == ')' || ch == ' ') {
                if (ch == '+' || ch == '-' || ch == '*' || ch == '/') hasOperator = true
                sb.append(ch)
                idx--
            } else {
                break
            }
        }
        if (!hasOperator) return null
        val expr = sb.reverse().toString().replace(" ", "")
        if (expr.length < 3) return null

        return runCatching {
            val parser = SimpleMathParser(expr)
            val result = parser.parse()
            if (result.isNaN() || result.isInfinite()) return null
            val df = DecimalFormat("#.####", DecimalFormatSymbols(Locale.US))
            df.format(result)
        }.getOrNull()
    }

    private fun normalizeMathChar(ch: Char): Char = when (ch) {
        '٠' -> '0'
        '١' -> '1'
        '٢' -> '2'
        '٣' -> '3'
        '٤' -> '4'
        '٥' -> '5'
        '٦' -> '6'
        '٧' -> '7'
        '٨' -> '8'
        '٩' -> '9'
        '×', 'x', 'X' -> '*'
        '÷' -> '/'
        '−' -> '-'
        else -> ch
    }

    private class SimpleMathParser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val v = parseExpression()
            if (pos != s.length) throw IllegalArgumentException("Unexpected char")
            return v
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Div0")
                        x /= d
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < s.length && s[pos] == '+') { pos++; return parseFactor() }
            if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
            if (pos < s.length && s[pos] == '(') {
                pos++
                val v = parseExpression()
                if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("Unclosed paren")
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos] in '0'..'9' || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Number expected")
            return s.substring(start, pos).toDouble()
        }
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
            if (!isEligibleSuggestionLocked(w, fromUserLayer = useRecency)) continue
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
            if (!isEligibleSuggestionLocked(w, fromUserLayer = useRecency)) continue
            out.add(w)
            if (out.size >= limit) break
        }
    }

    private fun tokenize(text: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in text) {
            if (ch.isLetter() || ch == 'ـ' || ch == '-') {
                sb.append(ch)
            } else if (sb.isNotEmpty()) {
                val t = sb.toString().trim('-')
                if (t.isNotEmpty()) out.add(t)
                sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) {
            val t = sb.toString().trim('-')
            if (t.isNotEmpty()) out.add(t)
        }
        return out
    }

    private fun looksLikeSecret(token: String): Boolean {
        return token.any { it.isDigit() }
    }

    private fun normalize(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase(Locale.ROOT)) {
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

            val scObj = root.optJSONObject("shortcuts")
            if (scObj != null) {
                val keys = scObj.keys()
                while (keys.hasNext()) {
                    val trig = keys.next()
                    val exp = scObj.optString(trig, "")
                    if (trig.isNotEmpty() && exp.isNotEmpty()) {
                        userShortcuts[trig] = exp
                    }
                }
            }

            val blockedArr = root.optJSONArray("blocked")
            if (blockedArr != null) {
                for (i in 0 until blockedArr.length()) {
                    val b = blockedArr.optString(i, "")
                    if (b.isNotEmpty()) blockedUserWords.add(b)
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

        val scObj = JSONObject()
        userShortcuts.forEach { (k, v) -> scObj.put(k, v) }
        root.put("shortcuts", scObj)

        val blockedArr = JSONArray()
        blockedUserWords.forEach { blockedArr.put(it) }
        root.put("blocked", blockedArr)

        KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V2, root.toString())
    }
}
