package com.example.data

import android.content.Context
import com.example.crypto.KeystoreCryptoBox
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min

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
 * - القاموس الترددي المضغوط (noon_smart_dict.txt.gz: 45,000+ كلمة عربية و25,000 كلمة إنجليزية بالتكرار)
 *   + القاموس الأساسي (ukey_dict.txt) + الجمل الطبيعية (ukey_phrases.txt) + الحزمة الطبية (noon_medical_pack.txt).
 * - تصحيح إملائي ذكي بدون لصق إجباري: يعرض أقرب 3 كلمات مصححة حسب مواقع الحروف على لوحة المفاتيح
 *   (SymSpell 1-delete index + Damerau-Levenshtein الموزونة مكانياً حسب إحداثيات الأزرار).
 * - دعم Trigram + Bigram + أولوية الأحدث (Recency) + تعلّم مستمر مشفّر عبر Android Keystore.
 * - نظام اختصارات نصية تلقائية عند المسافة + مستورد حزم موحّد + حاسبة فورية داخل شريط الاقتراحات.
 */
object OfflineSuggestionEngine {

    private const val ASSET_SMART_DICT_GZ = "noon_smart_dict.txt.gz"
    private const val ASSET_DICT = "ukey_dict.txt"
    private const val ASSET_PHRASES = "ukey_phrases.txt"
    private const val ASSET_ARABIC_PHRASES_GZ = "noon_arabic_phrases_pack.txt.gz"
    private const val ASSET_MEDICAL_PACK = "noon_medical_pack.txt"
    private const val USER_FEED_FILE_V2 = "ukey_user_feed_v2.enc"
    private const val USER_FEED_FILE_V1 = "ukey_user_feed_v1.enc"

    private const val MAX_USER_WORDS = 10000
    private const val MAX_USER_BIGRAMS = 6000
    private const val MAX_USER_TRIGRAMS = 6000
    private const val MAX_USER_SHORTCUTS = 500
    private const val MIN_UNLISTED_WORD_FREQ = 2
    private const val SYMSPELL_INDEX_LIMIT = 24000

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

    // خرائط إحداثيات المفاتيح لحساب القرب المكاني عند الخطأ في النقر على حرف مجاور
    private val arabicGboardCoords: Map<Char, Pair<Float, Float>> = buildCoordMap(
        listOf(
            "ضصثقفغعهخحج" to 0.0f,
            "شسيبلاتنمكط" to 0.0f,
            "ذدظزوةىرء" to 0.6f
        ),
        extras = mapOf(
            'أ' to Pair(1f, 5f), 'إ' to Pair(1f, 5f), 'آ' to Pair(1f, 5f), 'ٱ' to Pair(1f, 5f),
            'ئ' to Pair(1f, 2f), 'ؤ' to Pair(2f, 4.6f)
        )
    )

    private val arabicSamsungCoords: Map<Char, Pair<Float, Float>> = buildCoordMap(
        listOf(
            "ضصثقفغعهخحج" to 0.0f,
            "شسيبلاتنمكط" to 0.0f,
            "ءرىةوزظذد" to 0.6f
        ),
        extras = mapOf(
            'أ' to Pair(1f, 5f), 'إ' to Pair(1f, 5f), 'آ' to Pair(1f, 5f), 'ٱ' to Pair(1f, 5f),
            'ئ' to Pair(1f, 2f), 'ؤ' to Pair(2f, 4.6f)
        )
    )

    private val englishQwertyCoords: Map<Char, Pair<Float, Float>> = buildCoordMap(
        listOf(
            "qwertyuiop" to 0.0f,
            "asdfghjkl" to 0.5f,
            "zxcvbnm" to 1.4f
        )
    )

    // أزواج الحروف المتشابهة رسماً أو نطقاً في العربية (تكلفة تصحيح منخفضة جداً)
    private val arabicConfusablePairs: Set<Int> = buildSet {
        val pairs = listOf(
            'ض' to 'ص', 'ت' to 'ث', 'ت' to 'ن', 'ب' to 'ت', 'ب' to 'ي', 'ب' to 'ن',
            'ج' to 'ح', 'ح' to 'خ', 'ج' to 'خ', 'د' to 'ذ', 'ر' to 'ز',
            'س' to 'ش', 'ط' to 'ظ', 'ع' to 'غ', 'ف' to 'ق', 'ه' to 'ة', 'ي' to 'ى',
            'ي' to 'ح', 'ي' to 'ت', 'ح' to 'ع'
        )
        for ((a, b) in pairs) {
            add(charPairKey(a, b))
            add(charPairKey(b, a))
        }
    }

    private fun charPairKey(a: Char, b: Char): Int = (a.code shl 16) or b.code

    private fun buildCoordMap(
        rows: List<Pair<String, Float>>,
        extras: Map<Char, Pair<Float, Float>> = emptyMap()
    ): Map<Char, Pair<Float, Float>> {
        val map = HashMap<Char, Pair<Float, Float>>(48)
        rows.forEachIndexed { rIdx, (chars, xOffset) ->
            chars.forEachIndexed { cIdx, ch ->
                map[ch] = Pair(rIdx.toFloat(), cIdx.toFloat() + xOffset)
            }
        }
        map.putAll(extras)
        return map
    }

    private val lock = Any()
    private var baseLoaded = false
    private var medicalLoaded = false
    private var medicalEnabled = false
    private var userFeedLoaded = false
    private var recencyClock: Long = 1L
    private var liveLearnDirtyCount = 0
    private var lastUserFeedModifiedMs: Long = 0L

    private val baseWords = ArrayList<String>(72000)
    private val baseNormalized = ArrayList<String>(72000)
    private val baseFreqs = ArrayList<Int>(72000)
    private val baseWordSet = HashSet<String>(80000)
    private val baseNormToIndex = HashMap<String, Int>(72000)
    private val basePrefixIndex = HashMap<String, MutableList<Int>>(4096)
    private val deleteIndex = HashMap<String, MutableList<Int>>(65536)
    private val baseBigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private val baseTrigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private var baseLinkCount = 0

    private val medicalWords = ArrayList<String>(900)
    private val medicalNormalized = ArrayList<String>(900)
    private val medicalWordSet = HashSet<String>(1000)
    private val medicalShortcuts = LinkedHashMap<String, String>()

    private val userWordFreq = LinkedHashMap<String, Int>()
    private val userWordNorm = HashMap<String, String>()
    private val userWordRecency = HashMap<String, Long>()
    private val userBigrams = LinkedHashMap<String, MutableMap<String, Int>>()
    private val userTrigrams = LinkedHashMap<String, MutableMap<String, Int>>()
    private val userShortcuts = LinkedHashMap<String, String>()
    private val blockedUserWords = LinkedHashSet<String>()
    private val disabledShortcuts = LinkedHashSet<String>()

    fun ensureLoaded(context: Context) {
        synchronized(lock) {
            if (!baseLoaded) {
                loadSmartDictionaryLocked(context)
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

    private fun registerBaseWordLocked(word: String, freq: Int, indexForFuzzy: Boolean) {
        if (word.length < 2) return
        if (!baseWordSet.add(word)) return
        val norm = normalize(word)
        if (norm.length < 2) return
        val idx = baseWords.size
        baseWords.add(word)
        baseNormalized.add(norm)
        baseFreqs.add(freq.coerceAtLeast(1))
        val prevIdx = baseNormToIndex[norm]
        if (prevIdx == null || freq > baseFreqs[prevIdx]) {
            baseNormToIndex[norm] = idx
        }
        // فهرس البادئات السريع (حرف وحرفان) لتسريع الاقتراحات وتجنب المسح الخطي للقاموس الكامل
        val p1 = norm.substring(0, 1)
        val b1 = basePrefixIndex.getOrPut(p1) { ArrayList(32) }
        if (b1.size < 80) b1.add(idx)
        if (norm.length >= 2) {
            val p2 = norm.substring(0, 2)
            val b2 = basePrefixIndex.getOrPut(p2) { ArrayList(16) }
            if (b2.size < 600) b2.add(idx)
        }
        if (indexForFuzzy && norm.length in 3..18 && idx < SYMSPELL_INDEX_LIMIT) {
            indexDeletesLocked(norm, idx)
        }
    }

    private fun indexDeletesLocked(norm: String, wordIdx: Int) {
        val len = norm.length
        val sb = StringBuilder(len - 1)
        for (i in 0 until len) {
            sb.setLength(0)
            sb.append(norm, 0, i)
            sb.append(norm, i + 1, len)
            val del = sb.toString()
            val bucket = deleteIndex.getOrPut(del) { ArrayList(2) }
            if (bucket.size < 10 && (bucket.isEmpty() || bucket.last() != wordIdx)) {
                bucket.add(wordIdx)
            }
        }
    }

    private fun loadSmartDictionaryLocked(context: Context) {
        runCatching {
            context.assets.open(ASSET_SMART_DICT_GZ).use { raw ->
                GZIPInputStream(raw).use { gz ->
                    BufferedReader(InputStreamReader(gz, StandardCharsets.UTF_8)).useLines { lines ->
                        var arIndexed = 0
                        var enIndexed = 0
                        lines.forEach { rawLine ->
                            val tab = rawLine.indexOf('\t')
                            if (tab <= 0) return@forEach
                            val w = rawLine.substring(0, tab).trim()
                            val f = rawLine.substring(tab + 1).trim().toIntOrNull() ?: 1
                            val isAr = w.isNotEmpty() && w[0] in '\u0600'..'\u06FF'
                            val shouldIndex = if (isAr) {
                                arIndexed < 18000
                            } else {
                                enIndexed < 6000
                            }
                            if (shouldIndex) {
                                if (isAr) arIndexed++ else enIndexed++
                            }
                            registerBaseWordLocked(w, f, indexForFuzzy = shouldIndex)
                        }
                    }
                }
            }
        }
    }

    private fun loadBaseDictionaryLocked(context: Context) {
        runCatching {
            context.assets.open(ASSET_DICT).use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).useLines { lines ->
                    lines.forEach { raw ->
                        val w = raw.trim()
                        if (w.length >= 2) {
                            registerBaseWordLocked(w, freq = 120, indexForFuzzy = true)
                        }
                    }
                }
            }
        }
    }

    private fun ingestPhraseLineLocked(line: String, weight: Int, registerWords: Boolean) {
        val tokens = tokenize(line)
        if (tokens.size < 2) return
        var prev2: String? = null
        var prev1: String? = null
        for (tok in tokens) {
            if (tok.length in 2..36 && !looksLikeSecret(tok)) {
                if (registerWords) {
                    registerBaseWordLocked(tok, freq = 400, indexForFuzzy = true)
                }
                if (prev1 != null) {
                    val np1 = normalize(prev1)
                    val bMap = baseBigrams.getOrPut(np1) { LinkedHashMap() }
                    val prevCnt = bMap[tok]
                    if (prevCnt == null) baseLinkCount++
                    bMap[tok] = (prevCnt ?: 0) + weight
                }
                if (prev2 != null && prev1 != null) {
                    val triKey = "${normalize(prev2)}|${normalize(prev1)}"
                    val tMap = baseTrigrams.getOrPut(triKey) { LinkedHashMap() }
                    val prevCnt = tMap[tok]
                    if (prevCnt == null) baseLinkCount++
                    tMap[tok] = (prevCnt ?: 0) + weight
                }
                prev2 = prev1
                prev1 = tok
            } else {
                prev2 = null
                prev1 = null
            }
        }
    }

    private fun loadBasePhrasesLocked(context: Context) {
        runCatching {
            context.assets.open(ASSET_PHRASES).use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).useLines { lines ->
                    lines.forEach { line ->
                        ingestPhraseLineLocked(line, weight = 4, registerWords = true)
                    }
                }
            }
        }
        runCatching {
            context.assets.open(ASSET_ARABIC_PHRASES_GZ).use { raw ->
                GZIPInputStream(raw).use { gz ->
                    BufferedReader(InputStreamReader(gz, StandardCharsets.UTF_8)).useLines { lines ->
                        lines.forEach { line ->
                            ingestPhraseLineLocked(line, weight = 1, registerWords = false)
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

    fun getDefaultShortcuts(): Map<String, String> = LinkedHashMap(defaultShortcuts)

    fun getMedicalShortcuts(context: Context): Map<String, String> {
        ensureLoaded(context)
        return synchronized(lock) { LinkedHashMap(medicalShortcuts) }
    }

    fun getDisabledShortcuts(context: Context): Set<String> {
        ensureLoaded(context)
        syncUserFeedIfChanged(context)
        return synchronized(lock) { LinkedHashSet(disabledShortcuts) }
    }

    fun setBuiltInShortcutDisabled(context: Context, trigger: String, disabled: Boolean) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        val clean = trigger.trim()
        if (clean.isEmpty()) return
        val lower = clean.lowercase(Locale.ROOT)
        ensureLoaded(context)
        synchronized(lock) {
            if (disabled) {
                disabledShortcuts.add(clean)
                disabledShortcuts.add(lower)
            } else {
                disabledShortcuts.remove(clean)
                disabledShortcuts.remove(lower)
            }
            saveUserFeedLocked(context)
        }
    }

    fun getAllUserShortcuts(context: Context): Map<String, String> {
        ensureLoaded(context)
        syncUserFeedIfChanged(context)
        return synchronized(lock) { LinkedHashMap(userShortcuts) }
    }

    fun saveUserShortcut(
        context: Context,
        trigger: String,
        expansion: String,
        previousTrigger: String? = null
    ): Boolean {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return false
        val cleanTrig = trigger.trim().replace(Regex("\\s+"), "")
        val cleanExp = expansion.trim()
        if (cleanTrig.isEmpty() || cleanTrig.length > 20 || cleanExp.isEmpty()) return false
        ensureLoaded(context)
        synchronized(lock) {
            if (!previousTrigger.isNullOrBlank() && previousTrigger != cleanTrig) {
                userShortcuts.remove(previousTrigger)
            }
            if (!userShortcuts.containsKey(cleanTrig) && userShortcuts.size >= MAX_USER_SHORTCUTS) {
                return false
            }
            userShortcuts[cleanTrig] = cleanExp
            disabledShortcuts.remove(cleanTrig)
            disabledShortcuts.remove(cleanTrig.lowercase(Locale.ROOT))
            saveUserFeedLocked(context)
            return true
        }
    }

    fun deleteUserShortcut(context: Context, trigger: String) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        ensureLoaded(context)
        synchronized(lock) {
            userShortcuts.remove(trigger)
            saveUserFeedLocked(context)
        }
    }

    private fun syncUserFeedIfChanged(context: Context) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        val f = File(context.filesDir, USER_FEED_FILE_V2)
        val mod = if (f.exists()) f.lastModified() else 0L
        if (mod > 0L && mod != lastUserFeedModifiedMs) {
            synchronized(lock) {
                if (mod != lastUserFeedModifiedMs) {
                    userShortcuts.clear()
                    disabledShortcuts.clear()
                    loadUserFeedLocked(context)
                    lastUserFeedModifiedMs = mod
                }
            }
        }
    }

    fun resolveShortcut(context: Context, token: String, isMedicalEnabled: Boolean = medicalEnabled): String? {
        ensureLoaded(context)
        syncUserFeedIfChanged(context)
        val clean = token.trim()
        if (clean.isEmpty() || clean.length > 20) return null
        val lower = clean.lowercase(Locale.ROOT)
        synchronized(lock) {
            userShortcuts[clean]?.let { return it }
            userShortcuts[lower]?.let { return it }
            val isDisabled = clean in disabledShortcuts || lower in disabledShortcuts
            if (!isDisabled) {
                if (isMedicalEnabled) {
                    medicalShortcuts[clean]?.let { return it }
                    medicalShortcuts[lower]?.let { return it }
                }
                defaultShortcuts[clean]?.let { return it }
                defaultShortcuts[lower]?.let { return it }
            }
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

    fun acceptUserWord(context: Context, word: String) {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return
        val clean = word.trim()
        if (clean.length !in 2..36 || looksLikeSecret(clean)) return
        ensureLoaded(context)
        synchronized(lock) {
            blockedUserWords.remove(clean)
            blockedUserWords.remove(normalize(clean))
            recordUserWordLocked(clean)
            recordUserWordLocked(clean)
            liveLearnDirtyCount = 0
            saveUserFeedLocked(context)
        }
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
            if (liveLearnDirtyCount >= 6) {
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
            userWordNorm.clear()
            userWordRecency.clear()
            userBigrams.clear()
            userTrigrams.clear()
            userShortcuts.clear()
            blockedUserWords.clear()
            disabledShortcuts.clear()
            liveLearnDirtyCount = 0
            if (KeystoreCryptoBox.isDeviceUnlocked(context)) {
                KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V2, "{}")
                KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V1, "{}")
            }
        }
    }

    fun forgetWord(context: Context, word: String) {
        val rawTrim = word.trim()
        val normTarget = normalize(rawTrim)
        if (normTarget.isEmpty()) return
        ensureLoaded(context)
        synchronized(lock) {
            blockedUserWords.add(normTarget)
            if (rawTrim.isNotEmpty()) blockedUserWords.add(rawTrim)
            userWordFreq.remove(rawTrim)
            userWordRecency.remove(rawTrim)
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
        if (norm.isEmpty() || norm in blockedUserWords || word in blockedUserWords) return false
        if (!fromUserLayer) return true
        if (norm in baseNormToIndex || word in medicalWordSet) return true
        return (userWordFreq[word] ?: 0) >= MIN_UNLISTED_WORD_FREQ
    }

    // توقعات محادثة عربية ويومية سريعة (فصحى + دارج شائع) لضمان عدم فراغ الشريط بعد المسافة
    private val everydayArabicNextWords: Map<String, List<String>> = mapOf(
        "السلام" to listOf("عليكم", "ورحمة"),
        "وعليكم" to listOf("السلام"),
        "صباح" to listOf("الخير", "النور", "الورد"),
        "مساء" to listOf("الخير", "النور", "الورد"),
        "كيف" to listOf("حالك", "الوضع", "أمورك", "الأخبار"),
        "الله" to listOf("يعطيك", "يسعدك", "يبارك", "يحفظك", "يجزاك"),
        "جزاك" to listOf("الله"),
        "الحمد" to listOf("لله"),
        "ان" to listOf("شاء", "كان", "الله"),
        "ما" to listOf("شاء", "في", "عندي", "أدري"),
        "شكرا" to listOf("لك", "جزيلاً", "يا"),
        "الف" to listOf("مبروك", "سلامة", "شكر"),
        "مبروك" to listOf("عليك", "الله", "يا"),
        "اهلا" to listOf("وسهلاً", "بك", "فيك"),
        "يا" to listOf("غالي", "رب", "أخي", "حبيبي", "الله"),
        "وين" to listOf("أنت", "رايح", "وصلت"),
        "ايش" to listOf("الأخبار", "صار", "في", "رأيك"),
        "متي" to listOf("نلتقي", "الوقت", "بتجي"),
        "بكره" to listOf("إن شاء الله", "الصباح", "المساء"),
        "اليوم" to listOf("إن شاء الله", "في", "المساء"),
        "تمام" to listOf("الحمدلله", "الله", "إن شاء الله"),
        "مع" to listOf("السلامة", "بعض", "أن"),
        "في" to listOf("البيت", "الطريق", "الوقت", "العمل"),
        "علي" to listOf("طول", "خير", "راسي", "بركة"),
        "لا" to listOf("تنسى", "بأس", "مشكلة", "تقلق"),
        "هل" to listOf("أنت", "يمكن", "تستطيع"),
        "كل" to listOf("عام", "شيء", "خير")
    )

    // ربط ذكي بين الكلمات الشائعة والإيموجي المناسب لعرضه كشريحة سريعة داخل شريط الاقتراحات
    private val smartEmojiSuggestions: Map<String, String> = mapOf(
        "مبروك" to "🎉", "تهانينا" to "🎉", "الفرح" to "🎉", "نجاح" to "🎓", "تخرج" to "🎓",
        "شكرا" to "🙏", "مشكور" to "🙏", "تسلم" to "🙏", "يعطيك" to "🙏", "جزاك" to "🤲",
        "امين" to "🤲", "يارب" to "🤲", "دعاء" to "🤲", "الله" to "🤲", "الحمدلله" to "🤲",
        "حبيبي" to "❤️", "قلبي" to "❤️", "احبك" to "❤️", "حب" to "❤️", "غالي" to "❤️",
        "ضحك" to "😂", "ههه" to "😂", "هههه" to "😂", "ههههه" to "😂", "مضحك" to "😂",
        "صباح" to "☀️", "الشمس" to "☀️", "مساء" to "🌙", "ليل" to "🌙", "رمضان" to "🌙",
        "ورد" to "🌹", "ورده" to "🌹", "زهور" to "🌹", "جميل" to "✨", "رائع" to "✨",
        "نار" to "🔥", "روعه" to "🔥", "ممتاز" to "🔥", "اسطوري" to "🔥", "قوي" to "💪",
        "تمام" to "👍", "اوكي" to "👍", "حاضر" to "👍", "موافق" to "👍", "صح" to "✅",
        "اسف" to "😔", "معذره" to "😔", "زعلان" to "😔", "حزين" to "😢", "تعبان" to "😓",
        "قهوه" to "☕", "شاي" to "🍵", "غداء" to "🍽️", "عشاء" to "🍽️", "اكل" to "🍽️",
        "مريض" to "🩺", "طبيب" to "🩺", "دكتور" to "🩺", "دواء" to "💊", "مستشفي" to "🏥",
        "سفر" to "✈️", "طياره" to "✈️", "سياره" to "🚗", "بيت" to "🏠", "عمل" to "💼",
        "وقت" to "⏰", "ساعه" to "⏰", "موعد" to "📅", "فلوس" to "💰", "راتب" to "💰",
        "عيد" to "🎊", "هديه" to "🎁", "مفاجاه" to "🎁", "تصفيق" to "👏", "كفو" to "👏",
        "thanks" to "🙏", "thank" to "🙏", "love" to "❤️", "congrats" to "🎉",
        "happy" to "😊", "lol" to "😂", "haha" to "😂", "fire" to "🔥",
        "ok" to "👍", "yes" to "✅", "sorry" to "😔", "coffee" to "☕", "doctor" to "🩺"
    )

    fun isEmojiChip(token: String): Boolean {
        if (token.isEmpty() || token.length > 6) return false
        val cp = token.codePointAt(0)
        return cp >= 0x2600 && !Character.isLetterOrDigit(cp)
    }

    private fun lookupSmartEmoji(rawWord: String?): String? {
        if (rawWord.isNullOrBlank()) return null
        val norm = normalize(rawWord.trim())
        if (norm.isEmpty()) return null
        smartEmojiSuggestions[norm]?.let { return it }
        if (norm.startsWith("ال") && norm.length > 3) {
            smartEmojiSuggestions[norm.substring(2)]?.let { return it }
        }
        return null
    }

    fun suggest(
        context: Context,
        prefix: String,
        previousWord: String?,
        previousWord2: String? = null,
        limit: Int = 5,
        arabicLayoutId: String = "gboard"
    ): List<String> {
        ensureLoaded(context)
        val cleanPrefix = prefix.trim()

        synchronized(lock) {
            val normPrev1 = previousWord?.trim()?.takeIf { it.isNotEmpty() }?.let { normalize(it) }
            val normPrev2 = previousWord2?.trim()?.takeIf { it.isNotEmpty() }?.let { normalize(it) }
            val triKey = if (normPrev2 != null && normPrev1 != null) "$normPrev2|$normPrev1" else null

            val scores = HashMap<String, Double>(32)
            fun addScore(word: String, points: Double) {
                if (word.isBlank()) return
                val nw = normalize(word)
                if (nw in blockedUserWords) return
                scores[word] = (scores[word] ?: 0.0) + points
            }

            // حالة توقع الكلمة التالية (بعد المسافة مباشرة)
            if (cleanPrefix.isEmpty()) {
                val maxRecency = recencyClock.coerceAtLeast(1L).toDouble()
                if (triKey != null) {
                    userTrigrams[triKey]?.forEach { (w, cnt) ->
                        if (isEligibleSuggestionLocked(w, fromUserLayer = true)) {
                            val rec = ((userWordRecency[w] ?: 0L).toDouble() / maxRecency) * 80.0
                            addScore(w, 600.0 + ln(cnt + 1.0) * 65.0 + rec)
                        }
                    }
                    baseTrigrams[triKey]?.forEach { (w, cnt) ->
                        addScore(w, 420.0 + ln(cnt + 1.0) * 45.0)
                    }
                }
                if (normPrev1 != null) {
                    userBigrams[normPrev1]?.forEach { (w, cnt) ->
                        if (isEligibleSuggestionLocked(w, fromUserLayer = true)) {
                            val rec = ((userWordRecency[w] ?: 0L).toDouble() / maxRecency) * 60.0
                            addScore(w, 450.0 + ln(cnt + 1.0) * 55.0 + rec)
                        }
                    }
                    baseBigrams[normPrev1]?.forEach { (w, cnt) ->
                        addScore(w, 280.0 + ln(cnt + 1.0) * 38.0)
                    }
                    everydayArabicNextWords[normPrev1]?.forEachIndexed { idx, w ->
                        addScore(w, 240.0 - idx * 18.0)
                    }
                }

                val ranked = scores.entries
                    .sortedByDescending { it.value }
                    .map { it.key }
                    .take(limit)
                    .toMutableList()

                // اقتراح إيموجي ذكي بعد المسافة للكلمة السابقة
                val emoji = lookupSmartEmoji(previousWord)
                if (emoji != null && emoji !in ranked) {
                    if (ranked.size >= limit) ranked[ranked.lastIndex] = emoji else ranked.add(emoji)
                }
                return ranked
            }

            // 1. اختصار نصي فوري (أعلى أولوية مطلقة)
            resolveShortcut(context, cleanPrefix, medicalEnabled)?.let { expanded ->
                addScore(expanded, 2500.0)
            }

            val normPrefix = normalize(cleanPrefix)
            if (normPrefix.isEmpty()) return scores.keys.take(limit)

            val maxRecency = recencyClock.coerceAtLeast(1L).toDouble()
            val exactDictIdx = baseNormToIndex[normPrefix]

            // 2. تصحيح إملائي تطبيعي فوري (مثل المدرسه -> المدرسة، او الهمزات)
            if (exactDictIdx != null) {
                val canonical = baseWords[exactDictIdx]
                val freqBonus = ln(baseFreqs[exactDictIdx].toDouble() + 1.0) * 26.0
                if (canonical != cleanPrefix && cleanPrefix !in baseWordSet) {
                    addScore(canonical, 780.0 + freqBonus)
                } else {
                    addScore(canonical, 260.0 + freqBonus)
                }
            }

            // 3. التطابق السياقي الموزون (Trigram ثم Bigram)
            if (triKey != null) {
                userTrigrams[triKey]?.forEach { (w, cnt) ->
                    if (isEligibleSuggestionLocked(w, fromUserLayer = true) && normalize(w).startsWith(normPrefix)) {
                        val rec = ((userWordRecency[w] ?: 0L).toDouble() / maxRecency) * 60.0
                        addScore(w, 560.0 + ln(cnt + 1.0) * 55.0 + rec)
                    }
                }
                baseTrigrams[triKey]?.forEach { (w, cnt) ->
                    if (normalize(w).startsWith(normPrefix)) {
                        addScore(w, 380.0 + ln(cnt + 1.0) * 40.0)
                    }
                }
            }
            if (normPrev1 != null) {
                userBigrams[normPrev1]?.forEach { (w, cnt) ->
                    if (isEligibleSuggestionLocked(w, fromUserLayer = true) && normalize(w).startsWith(normPrefix)) {
                        val rec = ((userWordRecency[w] ?: 0L).toDouble() / maxRecency) * 50.0
                        addScore(w, 420.0 + ln(cnt + 1.0) * 48.0 + rec)
                    }
                }
                baseBigrams[normPrev1]?.forEach { (w, cnt) ->
                    if (normalize(w).startsWith(normPrefix)) {
                        addScore(w, 260.0 + ln(cnt + 1.0) * 32.0)
                    }
                }
            }

            // 4. كلمات المستخدم المتعلّمة
            var userHits = 0
            for ((w, cnt) in userWordFreq) {
                if (!isEligibleSuggestionLocked(w, fromUserLayer = true)) continue
                val nw = userWordNorm.getOrPut(w) { normalize(w) }
                if (nw.startsWith(normPrefix)) {
                    val rec = ((userWordRecency[w] ?: 0L).toDouble() / maxRecency) * 55.0
                    val lenBonus = if (nw.length == normPrefix.length) 90.0 else (20.0 / (1 + (nw.length - normPrefix.length)))
                    addScore(w, 250.0 + ln(cnt + 1.0) * 42.0 + rec + lenBonus)
                    userHits++
                    if (userHits >= 24) break
                }
            }

            // 5. الحزمة الطبية الاختيارية
            if (medicalEnabled) {
                var medHits = 0
                for (i in medicalWords.indices) {
                    val mn = medicalNormalized[i]
                    if (mn.startsWith(normPrefix)) {
                        addScore(medicalWords[i], 230.0 - medHits * 8.0)
                        medHits++
                        if (medHits >= 6) break
                    }
                }
            }

            // 6. القاموس الترددي العام (بنقاط لوغاريتمية حقيقية + أفضلية الإكمال الأقرب)
            val bucketKey = if (normPrefix.length >= 2) normPrefix.substring(0, 2) else normPrefix.substring(0, 1)
            val bucket = basePrefixIndex[bucketKey]
            var baseHits = 0
            if (bucket != null) {
                for (idx in bucket) {
                    val candNorm = baseNormalized[idx]
                    if (candNorm.startsWith(normPrefix)) {
                        val freqScore = ln(baseFreqs[idx].toDouble() + 1.0) * 28.0
                        val extraLen = (candNorm.length - normPrefix.length).coerceAtLeast(0)
                        val tightness = 35.0 / (1.0 + extraLen * 0.45)
                        addScore(baseWords[idx], 110.0 + freqScore + tightness)
                        baseHits++
                        if (baseHits >= 18) break
                    }
                }
            }
            if (baseHits < limit && (bucket == null || bucket.size >= 600)) {
                for (i in baseWords.indices) {
                    val candNorm = baseNormalized[i]
                    if (candNorm.startsWith(normPrefix)) {
                        val freqScore = ln(baseFreqs[i].toDouble() + 1.0) * 28.0
                        addScore(baseWords[i], 100.0 + freqScore)
                        baseHits++
                        if (baseHits >= 12) break
                    }
                }
            }

            // 7. فصل الكلمات الملتصقة بدون مسافة (مثل السلامعليكم -> السلام عليكم)
            if (normPrefix.length in 5..24 && exactDictIdx == null) {
                findBestWordSplitLocked(normPrefix)?.let { splitPhrase ->
                    addScore(splitPhrase, 620.0)
                }
            }

            // 8. التصحيح الإملائي الذكي الموزون مكانياً — يعمل دائماً عند كتابة كلمة غير موجودة تماماً حتى لو وُجدت إكمالات نادرة
            val isKnownExact = exactDictIdx != null || cleanPrefix in baseWordSet || (userWordFreq[cleanPrefix] ?: 0) >= MIN_UNLISTED_WORD_FREQ
            if (!isKnownExact && normPrefix.length in 3..18) {
                val fuzzyMatches = scoreKeyboardProximityCorrectionsLocked(
                    rawQuery = cleanPrefix,
                    normQuery = normPrefix,
                    normPrev1 = normPrev1,
                    triKey = triKey,
                    arabicLayoutId = arabicLayoutId,
                    exclude = emptySet()
                )
                fuzzyMatches.take(4).forEach { cand ->
                    // تحويل درجة التصحيح الإملائي لتنافس الإكمالات الضعيفة بعدالة
                    val proxPoints = (520.0 - cand.dist * 170.0).coerceAtLeast(130.0) + cand.score * 6.5
                    addScore(cand.word, proxPoints)
                }
            }

            val ranked = scores.entries
                .sortedByDescending { it.value }
                .map { it.key }
                .take(limit)
                .toMutableList()

            // 9. شريحة الإيموجي الذكي المرافقة للكلمة المكتوبة
            val emoji = lookupSmartEmoji(cleanPrefix) ?: ranked.firstOrNull()?.let { lookupSmartEmoji(it) }
            if (emoji != null && emoji !in ranked) {
                if (ranked.size >= limit) ranked[ranked.lastIndex] = emoji else ranked.add(emoji)
            }
            return ranked
        }
    }

    /**
     * التصحيح التلقائي الذكي عند الضغط على المسافة:
     * - لا يعدّل أبداً أي كلمة صحيحة موجودة في القاموس أو كلمات المستخدم المتعلّمة.
     * - يصحح الهمزات والتاء المربوطة، ويفصل الكلمات الملتصقة، ويصحح الأخطاء الإملائية الواضحة (مثل السللم -> السلام).
     */
    private val arabicPrefixes = listOf("وال", "فال", "بال", "كال", "لل", "ال", "و", "ف", "ب", "ل", "ك", "س")
    private val arabicSuffixes = listOf("هما", "كما", "تها", "تهم", "تن", "تم", "نا", "ها", "هم", "هن", "كم", "ني", "ين", "ون", "ان", "ات", "ية", "ه", "ة", "ك", "ي")

    private fun isValidMorphologicalArabicWordLocked(norm: String): Boolean {
        if (norm.length < 4 || norm[0] !in '؀'..'ۿ') return false
        if (norm in baseNormToIndex) return true
        for (pre in arabicPrefixes) {
            if (norm.startsWith(pre) && norm.length - pre.length >= 3) {
                val stem = norm.substring(pre.length)
                if (stem in baseNormToIndex) return true
                for (suf in arabicSuffixes) {
                    if (stem.endsWith(suf) && stem.length - suf.length >= 3) {
                        if (stem.substring(0, stem.length - suf.length) in baseNormToIndex) return true
                    }
                }
            }
        }
        for (suf in arabicSuffixes) {
            if (norm.endsWith(suf) && norm.length - suf.length >= 3) {
                val stem = norm.substring(0, norm.length - suf.length)
                if (stem in baseNormToIndex) return true
            }
        }
        return false
    }

    fun autoCorrectWord(
        context: Context,
        word: String,
        previousWord: String? = null,
        previousWord2: String? = null,
        arabicLayoutId: String = "gboard"
    ): String? {
        ensureLoaded(context)
        val clean = word.trim()
        if (clean.length !in 3..24) return null
        if (clean.any { !it.isLetter() }) return null
        val norm = normalize(clean)
        if (norm.length < 3 || norm in blockedUserWords || clean in blockedUserWords) return null

        synchronized(lock) {
            // لا نعدّل أبداً أي كلمة صحيحة أو موجودة في القاموس أو المعجم الطبي أو متعلّمة من المستخدم
            if (clean in baseWordSet || clean in medicalWordSet || (userWordFreq[clean] ?: 0) >= 1) {
                return null
            }
            // تصحيح تطبيع عربي مباشر للهمزات والتاء المربوطة فقط (مثل المدرسه -> المدرسة)
            baseNormToIndex[norm]?.let { exactIdx ->
                val canonical = baseWords[exactIdx]
                if (canonical in blockedUserWords || normalize(canonical) in blockedUserWords) return null
                return if (canonical != clean && baseFreqs[exactIdx] >= 250) canonical else null
            }

            // إذا كانت الكلمة العربية صيغة صحيحة بسابقة/لاحقة (مثل باعتبار، ومسافة، مسافات) لا نستبدلها أبداً
            if (isValidMorphologicalArabicWordLocked(norm)) {
                return null
            }

            // فصل الكلمات الملتصقة عالية الثقة (مثل السلامعليكم -> السلام عليكم)
            if (norm.length in 5..24) {
                findBestWordSplitLocked(norm)?.let { return it }
            }

            if (norm.length > 18) return null
            val normPrev1 = previousWord?.trim()?.takeIf { it.isNotEmpty() }?.let { normalize(it) }
            val normPrev2 = previousWord2?.trim()?.takeIf { it.isNotEmpty() }?.let { normalize(it) }
            val triKey = if (normPrev2 != null && normPrev1 != null) "$normPrev2|$normPrev1" else null

            // التصحيح التلقائي يعتمد فقط على القاموس الرسمي عالي الشيوع (لا يستبدل بكلمات خاطئة متعلّمة)
            val candidates = scoreKeyboardProximityCorrectionsLocked(
                rawQuery = clean,
                normQuery = norm,
                normPrev1 = normPrev1,
                triKey = triKey,
                arabicLayoutId = arabicLayoutId,
                exclude = emptySet(),
                includeUserWords = false
            )
            val top = candidates.firstOrNull() ?: return null
            if (top.word == clean || top.word in blockedUserWords || normalize(top.word) in blockedUserWords) return null
            val topIdx = baseNormToIndex[normalize(top.word)] ?: return null
            val topFreq = baseFreqs[topIdx]
            // عتبة صارمة جداً: تصحيح تلقائي فقط للأخطاء الواضحة (مثل السللم -> السلام) دون مساس بالكلمات الصحيحة
            val isVeryHighConfidence =
                (top.dist <= 0.58 && topFreq >= 300) ||
                (top.dist <= 0.85 && topFreq >= 1500 && norm.length >= 5)
            return if (isVeryHighConfidence) top.word else null
        }
    }

    private fun findBestWordSplitLocked(normQuery: String): String? {
        val len = normQuery.length
        if (len !in 5..24) return null
        var bestScore = Double.NEGATIVE_INFINITY
        var bestLeft = -1
        var bestRight = -1
        for (i in 2..(len - 2)) {
            val leftNorm = normQuery.substring(0, i)
            val rightNorm = normQuery.substring(i)
            val idx1 = baseNormToIndex[leftNorm] ?: continue
            val idx2 = baseNormToIndex[rightNorm] ?: continue
            if (leftNorm in blockedUserWords || rightNorm in blockedUserWords) continue
            val f1 = baseFreqs[idx1]
            val f2 = baseFreqs[idx2]
            val minF1 = if (i <= 3) 400 else 150
            val minF2 = if (len - i <= 3) 400 else 150
            if (f1 < minF1 || f2 < minF2) continue
            val score = ln(f1.toDouble() + 1.0) + ln(f2.toDouble() + 1.0)
            if (score > bestScore) {
                bestScore = score
                bestLeft = idx1
                bestRight = idx2
            }
        }
        return if (bestLeft >= 0 && bestRight >= 0) "${baseWords[bestLeft]} ${baseWords[bestRight]}" else null
    }

    private data class ScoredCandidate(val word: String, val score: Double, val dist: Double)

    private fun scoreKeyboardProximityCorrectionsLocked(
        rawQuery: String,
        normQuery: String,
        normPrev1: String?,
        triKey: String?,
        arabicLayoutId: String,
        exclude: Set<String>,
        includeUserWords: Boolean = true
    ): List<ScoredCandidate> {
        val isArabic = normQuery[0] in '\u0600'..'\u06FF'
        val coords = when {
            !isArabic -> englishQwertyCoords
            arabicLayoutId == "samsung" -> arabicSamsungCoords
            else -> arabicGboardCoords
        }

        val candidateIndices = LinkedHashSet<Int>(48)

        // (أ) الكلمة بدون حذف تطابق حذفاً أحادياً لكلمة في القاموس (نقص حرف في الكتابة)
        deleteIndex[normQuery]?.forEach { candidateIndices.add(it) }

        // (ب) حذف حرف واحد من الكلمة المكتوبة:
        //     - يطابق كلمة تامة في القاموس (حرف زائد في الكتابة)
        //     - يطابق حذفاً أحادياً في القاموس (استبدال حرف خاطئ بحرف مجاور مثل البحانات -> البيانات)
        val qLen = normQuery.length
        val sb = StringBuilder(qLen - 1)
        for (i in 0 until qLen) {
            sb.setLength(0)
            sb.append(normQuery, 0, i)
            sb.append(normQuery, i + 1, qLen)
            val del = sb.toString()
            baseNormToIndex[del]?.let { candidateIndices.add(it) }
            deleteIndex[del]?.forEach { candidateIndices.add(it) }
        }

        // (ج) تبديل حرفين متجاورين (Transposition مثل البيناات -> البيانات)
        val chars = normQuery.toCharArray()
        for (i in 0 until qLen - 1) {
            val tmp = chars[i]
            chars[i] = chars[i + 1]
            chars[i + 1] = tmp
            val swapped = String(chars)
            baseNormToIndex[swapped]?.let { candidateIndices.add(it) }
            chars[i + 1] = chars[i]
            chars[i] = tmp
        }

        val scored = ArrayList<ScoredCandidate>(candidateIndices.size + 8)
        val seenNorms = HashSet<String>(candidateIndices.size + 8)
        val maxAllowedDist = if (qLen <= 4) 1.35 else 1.85

        val userBg = normPrev1?.let { userBigrams[it] }
        val baseBg = normPrev1?.let { baseBigrams[it] }
        val userTg = triKey?.let { userTrigrams[it] }
        val baseTg = triKey?.let { baseTrigrams[it] }

        fun evaluateCandidate(word: String, normCand: String, baseFreq: Int, userFreq: Int) {
            if (word in exclude || word in blockedUserWords || normCand in blockedUserWords || !seenNorms.add(normCand)) return
            if (abs(normCand.length - qLen) > 2) return
            val dist = weightedKeyboardDistance(rawQuery, word, normQuery, normCand, coords, isArabic)
            if (dist > maxAllowedDist) return

            val freqScore = ln((baseFreq + userFreq * 80 + 1).toDouble()) * 0.42
            val contextBoost =
                (if ((userTg?.get(word) ?: 0) > 0) 2.2 else 0.0) +
                (if ((baseTg?.get(word) ?: 0) > 0) 1.4 else 0.0) +
                (if ((userBg?.get(word) ?: 0) > 0) 1.2 else 0.0) +
                (if ((baseBg?.get(word) ?: 0) > 0) 0.7 else 0.0)
            val samePrefixBonus = if (normCand.firstOrNull() == normQuery.firstOrNull()) 0.35 else 0.0
            val sameLengthBonus = if (normCand.length == qLen) 0.25 else 0.0

            val total = -(dist * 3.6) + freqScore + contextBoost + samePrefixBonus + sameLengthBonus
            scored.add(ScoredCandidate(word, total, dist))
        }

        // تقييم مرشحي القاموس العام
        for (idx in candidateIndices) {
            val w = baseWords[idx]
            val n = baseNormalized[idx]
            val f = baseFreqs[idx]
            val uf = userWordFreq[w] ?: 0
            evaluateCandidate(w, n, f, uf)
        }

        // تقييم كلمات المستخدم المتعلمة في شريط الاقتراحات فقط (وليس للاستبدال الإجباري)
        if (includeUserWords) for ((uw, uf) in userWordFreq) {
            if (!isEligibleSuggestionLocked(uw, fromUserLayer = true)) continue
            val un = normalize(uw)
            if (abs(un.length - qLen) <= 1) {
                evaluateCandidate(uw, un, 80, uf)
            }
        }

        scored.sortByDescending { it.score }
        return scored
    }

    /**
     * مسافة Damerau-Levenshtein الموزونة بمواقع الحروف على لوحة المفاتيح:
     * - استبدال حرف بحرف مجاور على الكيبورد يأخذ تكلفة منخفضة جداً (0.38)
     * - الحروف المتشابهة في العربية تأخذ تكلفة منخفضة (0.45)
     * - تبديل حرفين متجاورين يأخذ تكلفة (0.55)
     * - الحذف/الإضافة تأخذ (0.85)
     */
    private fun weightedKeyboardDistance(
        rawA: String,
        rawB: String,
        a: String,
        b: String,
        coords: Map<Char, Pair<Float, Float>>,
        isArabic: Boolean
    ): Double {
        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { DoubleArray(n + 1) }
        for (i in 0..m) dp[i][0] = i * 0.85
        for (j in 0..n) dp[0][j] = j * 0.85

        for (i in 1..m) {
            val ca = a[i - 1]
            val rca = if (i - 1 < rawA.length) rawA[i - 1] else ca
            for (j in 1..n) {
                val cb = b[j - 1]
                val rcb = if (j - 1 < rawB.length) rawB[j - 1] else cb
                val subCost = if (ca == cb) {
                    0.0
                } else {
                    substitutionCost(rca, rcb, ca, cb, coords, isArabic)
                }

                var best = min(
                    dp[i - 1][j] + 0.85,          // حذف
                    min(
                        dp[i][j - 1] + 0.85,      // إضافة
                        dp[i - 1][j - 1] + subCost // استبدال
                    )
                )
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) {
                    best = min(best, dp[i - 2][j - 2] + 0.55) // تبديل حرفين متجاورين
                }
                dp[i][j] = best
            }
        }
        return dp[m][n]
    }

    private fun substitutionCost(
        rawA: Char,
        rawB: Char,
        normA: Char,
        normB: Char,
        coords: Map<Char, Pair<Float, Float>>,
        isArabic: Boolean
    ): Double {
        val pa = coords[rawA] ?: coords[normA]
        val pb = coords[rawB] ?: coords[normB]
        val keyCost = if (pa != null && pb != null) {
            val d = hypot((pa.first - pb.first).toDouble(), (pa.second - pb.second).toDouble())
            when {
                d <= 1.15 -> 0.35
                d <= 1.55 -> 0.48
                d <= 2.25 -> 0.72
                else -> 1.0
            }
        } else {
            1.0
        }
        if (isArabic && charPairKey(normA, normB) in arabicConfusablePairs) {
            return min(keyCost, 0.45)
        }
        return keyCost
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
            val v = parseExpr()
            if (pos != s.length) throw IllegalArgumentException("Unexpected trailing char")
            return v
        }

        private fun parseExpr(): Double {
            var v = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; v += parseTerm() }
                    '-' -> { pos++; v -= parseTerm() }
                    else -> break
                }
            }
            return v
        }

        private fun parseTerm(): Double {
            var v = parseFactor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; v *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        v /= d
                    }
                    else -> break
                }
            }
            return v
        }

        private fun parseFactor(): Double {
            if (pos < s.length && s[pos] == '+') { pos++; return parseFactor() }
            if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
            if (pos < s.length && s[pos] == '(') {
                pos++
                val v = parseExpr()
                if (pos < s.length && s[pos] == ')') pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos] in '0'..'9' || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Expected number")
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

            val disabledArr = root.optJSONArray("disabledShortcuts")
            if (disabledArr != null) {
                for (i in 0 until disabledArr.length()) {
                    val d = disabledArr.optString(i, "")
                    if (d.isNotEmpty()) disabledShortcuts.add(d)
                }
            }
        }
    }

    private fun buildUserFeedJsonLocked(): JSONObject {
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

        val disabledArr = JSONArray()
        disabledShortcuts.forEach { disabledArr.put(it) }
        root.put("disabledShortcuts", disabledArr)

        return root
    }

    fun exportUserFeedJson(context: Context): JSONObject {
        ensureLoaded(context)
        syncUserFeedIfChanged(context)
        return synchronized(lock) { buildUserFeedJsonLocked() }
    }

    fun importUserFeedJson(context: Context, root: JSONObject): Triple<Int, Int, Int> {
        if (!KeystoreCryptoBox.isDeviceUnlocked(context)) return Triple(0, 0, 0)
        ensureLoaded(context)
        syncUserFeedIfChanged(context)
        var wordsAdded = 0
        var shortcutsAdded = 0
        var disabledAdded = 0

        synchronized(lock) {
            val importedClock = root.optLong("clock", 1L)
            if (importedClock > recencyClock) recencyClock = importedClock

            val wordsObj = root.optJSONObject("words")
            if (wordsObj != null) {
                val keys = wordsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = wordsObj.optInt(k, 1).coerceAtLeast(1)
                    val cur = userWordFreq[k]
                    if (cur == null) {
                        if (userWordFreq.size < MAX_USER_WORDS) {
                            userWordFreq[k] = v
                            wordsAdded++
                        }
                    } else if (v > cur) {
                        userWordFreq[k] = v
                    }
                }
            }

            val recObj = root.optJSONObject("recency")
            if (recObj != null) {
                val keys = recObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = recObj.optLong(k, 1L)
                    if (v > (userWordRecency[k] ?: 0L)) userWordRecency[k] = v
                }
            }

            val bgObj = root.optJSONObject("bigrams")
            if (bgObj != null) {
                val keys = bgObj.keys()
                while (keys.hasNext()) {
                    val prev = keys.next()
                    val inner = bgObj.optJSONObject(prev) ?: continue
                    val target = userBigrams[prev] ?: if (userBigrams.size < MAX_USER_BIGRAMS) {
                        LinkedHashMap<String, Int>().also { userBigrams[prev] = it }
                    } else {
                        continue
                    }
                    val ik = inner.keys()
                    while (ik.hasNext()) {
                        val nw = ik.next()
                        val c = inner.optInt(nw, 1).coerceAtLeast(1)
                        target[nw] = maxOf(target[nw] ?: 0, c)
                    }
                }
            }

            val tgObj = root.optJSONObject("trigrams")
            if (tgObj != null) {
                val keys = tgObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val inner = tgObj.optJSONObject(key) ?: continue
                    val target = userTrigrams[key] ?: if (userTrigrams.size < MAX_USER_TRIGRAMS) {
                        LinkedHashMap<String, Int>().also { userTrigrams[key] = it }
                    } else {
                        continue
                    }
                    val ik = inner.keys()
                    while (ik.hasNext()) {
                        val nw = ik.next()
                        val c = inner.optInt(nw, 1).coerceAtLeast(1)
                        target[nw] = maxOf(target[nw] ?: 0, c)
                    }
                }
            }

            val scObj = root.optJSONObject("shortcuts")
            if (scObj != null) {
                val keys = scObj.keys()
                while (keys.hasNext()) {
                    val trig = keys.next().trim()
                    val exp = scObj.optString(trig, "").trim()
                    if (trig.isNotEmpty() && exp.isNotEmpty()) {
                        if (userShortcuts.containsKey(trig) || userShortcuts.size < MAX_USER_SHORTCUTS) {
                            if (userShortcuts[trig] != exp) shortcutsAdded++
                            userShortcuts[trig] = exp
                        }
                    }
                }
            }

            val blockedArr = root.optJSONArray("blocked")
            if (blockedArr != null) {
                for (i in 0 until blockedArr.length()) {
                    val b = blockedArr.optString(i, "").trim()
                    if (b.isNotEmpty()) blockedUserWords.add(b)
                }
            }

            val disabledArr = root.optJSONArray("disabledShortcuts")
            if (disabledArr != null) {
                for (i in 0 until disabledArr.length()) {
                    val d = disabledArr.optString(i, "").trim()
                    if (d.isNotEmpty() && disabledShortcuts.add(d)) {
                        disabledAdded++
                    }
                }
            }

            saveUserFeedLocked(context)
        }
        return Triple(wordsAdded, shortcutsAdded, disabledAdded)
    }

    private fun saveUserFeedLocked(context: Context) {
        val root = buildUserFeedJsonLocked()
        KeystoreCryptoBox.writeEncryptedText(context, USER_FEED_FILE_V2, root.toString())
        val f = File(context.filesDir, USER_FEED_FILE_V2)
        if (f.exists()) lastUserFeedModifiedMs = f.lastModified()
    }
}
