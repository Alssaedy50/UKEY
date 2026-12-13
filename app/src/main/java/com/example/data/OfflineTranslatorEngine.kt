package com.example.data

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.zip.GZIPInputStream

data class TranslationResult(
    val source: String,
    val target: String,
    val direction: String, // "EN→AR" أو "AR→EN"
    val fullForm: String? = null // الاسم الإنجليزي الكامل عند البحث عن اختصار طبي
)

/**
 * محرك الترجمة الفورية الأوفلاين (إنجليزي ⇄ عربي) + القاموس الطبي الشامل (المعجم الطبي الموحّد WHO + 11 معجماً تخصصياً).
 * يضم أكثر من 153,000 مصطلح طبي مفرد ومركّب واختصار كامل من assets/noon_medical_glossary.txt.gz
 * بالإضافة إلى أكثر من 88,000 مدخل عام من assets/noon_translator_dict.txt بزمن بحث O(1)
 * بدون أي اتصال بالإنترنت أو صلاحيات إضافية أو تسجيل لبيانات المستخدم.
 */
object OfflineTranslatorEngine {

    private val enToAr = HashMap<String, String>(260_000)
    private val arToEn = HashMap<String, String>(260_000)
    private val enFullForms = HashMap<String, String>(1_500)
    private val arFullForms = HashMap<String, String>(1_500)

    @Volatile
    private var loaded = false

    private val AR_DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val EDGE_PUNCT_REGEX = Regex("^[\\p{Punct}«»\"'()\\[\\]{}،؛؟!.,:;\\-–—\\s]+|[\\p{Punct}«»\"'()\\[\\]{}،؛؟!.,:;\\-–—\\s]+$")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val HAS_ARABIC_REGEX = Regex("[\\u0600-\\u06FF]")
    private val HAS_LATIN_REGEX = Regex("[a-zA-Z]")

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return

            // 1. تحميل القاموس الطبي الشامل المضغوط (153,000+ مدخل: المعجم الطبي الموحّد + الاختصارات السريرية) أولاً
            runCatching {
                val gzStream = GZIPInputStream(BufferedInputStream(context.assets.open("noon_medical_glossary.txt.gz"), 32_768))
                BufferedReader(InputStreamReader(gzStream, Charsets.UTF_8), 32_768).useLines { lines ->
                    for (rawLine in lines) {
                        val line = rawLine.trim()
                        if (line.isEmpty() || line.startsWith("#")) continue
                        val parts = line.split('|', limit = 3)
                        if (parts.size < 3) continue
                        val key = parts[0].trim()
                        val fullEn = parts[1].trim()
                        val ar = parts[2].trim()
                        if (key.isEmpty() || ar.isEmpty()) continue

                        val enKey = key.lowercase(Locale.US)
                        if (!enToAr.containsKey(enKey)) {
                            enToAr[enKey] = ar
                        }
                        if (fullEn.isNotEmpty()) {
                            if (!enFullForms.containsKey(enKey)) {
                                enFullForms[enKey] = fullEn
                            }
                            for (subFull in fullEn.split("/")) {
                                val cleanFull = subFull.substringBefore("(").trim()
                                val fullKey = cleanFull.lowercase(Locale.US)
                                if (fullKey.length >= 3 && !enToAr.containsKey(fullKey)) {
                                    enToAr[fullKey] = ar
                                }
                            }
                        }

                        // فهرسة المصطلح العربي للترجمة العكسية AR→EN
                        val enTargetForArabic = if (fullEn.isNotEmpty()) "$fullEn ($key)" else key
                        val arParts = ar.split("/", "،")
                        for (part in arParts) {
                            val cleanPart = part.substringBefore("(").substringBefore("[").trim()
                            val cleanAr = normalizeArabic(cleanPart)
                            if (cleanAr.length in 2..56) {
                                if (!arToEn.containsKey(cleanAr)) {
                                    arToEn[cleanAr] = enTargetForArabic
                                }
                                if (fullEn.isNotEmpty() && !arFullForms.containsKey(cleanAr)) {
                                    arFullForms[cleanAr] = key
                                }
                                if (cleanAr.startsWith("ال") && cleanAr.length >= 4) {
                                    val stripped = cleanAr.substring(2)
                                    if (!arToEn.containsKey(stripped)) {
                                        arToEn[stripped] = enTargetForArabic
                                    }
                                    if (fullEn.isNotEmpty() && !arFullForms.containsKey(stripped)) {
                                        arFullForms[stripped] = key
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. تحميل القاموس الثنائي العام (88,000+ مدخل)
            runCatching {
                context.assets.open("noon_translator_dict.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (rawLine in lines) {
                        val line = rawLine.trim()
                        if (line.isEmpty() || line.startsWith("#")) continue
                        val sep = line.indexOf('|')
                        if (sep <= 0 || sep >= line.length - 1) continue
                        val en = line.substring(0, sep).trim()
                        val ar = line.substring(sep + 1).trim()
                        if (en.isEmpty() || ar.isEmpty()) continue
                        val enKey = en.lowercase(Locale.US)
                        if (!enToAr.containsKey(enKey)) {
                            enToAr[enKey] = ar
                        }

                        val arParts = ar.split("/", "،")
                        for (part in arParts) {
                            val cleanPart = part.substringBefore("(").trim()
                            val cleanAr = normalizeArabic(cleanPart)
                            if (cleanAr.length in 2..36) {
                                if (!arToEn.containsKey(cleanAr)) {
                                    arToEn[cleanAr] = en
                                }
                                if (cleanAr.startsWith("ال") && cleanAr.length >= 4) {
                                    val stripped = cleanAr.substring(2)
                                    if (!arToEn.containsKey(stripped)) {
                                        arToEn[stripped] = en
                                    }
                                }
                            }
                        }
                    }
                }
            }
            loaded = true
        }
    }

    fun getEntryCount(): Int = enToAr.size

    fun translate(context: Context, rawText: String): TranslationResult? {
        ensureLoaded(context)
        val cleaned = rawText.trim()
            .replace(EDGE_PUNCT_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (cleaned.length < 2 || cleaned.length > 120) return null
        if (cleaned.startsWith("DR2:", ignoreCase = true)) return null
        val words = cleaned.split(" ")
        if (words.size > 10) return null

        val hasArabic = HAS_ARABIC_REGEX.containsMatchIn(cleaned)
        val hasLatin = HAS_LATIN_REGEX.containsMatchIn(cleaned)

        if (hasLatin && !hasArabic) {
            val lower = cleaned.lowercase(Locale.US)
            lookupEnglishMatch(lower)?.let { (matchedKey, ar) ->
                val full = enFullForms[matchedKey] ?: enFullForms[lower]
                return TranslationResult(
                    source = cleaned,
                    target = ar,
                    direction = "EN→AR",
                    fullForm = full
                )
            }
            return null
        }

        if (hasArabic && !hasLatin) {
            val norm = normalizeArabic(cleaned)
            lookupArabicMatch(norm)?.let { (matchedKey, en) ->
                return TranslationResult(
                    source = cleaned,
                    target = en,
                    direction = "AR→EN",
                    fullForm = arFullForms[matchedKey]
                )
            }
            return null
        }

        return null
    }

    private fun lookupEnglishMatch(lower: String): Pair<String, String>? {
        // 1. مطابقة العبارة الكاملة (مفردة أو مركّبة من عدة كلمات) أولاً
        enToAr[lower]?.let { return lower to it }

        if (lower.contains('-')) {
            val spaced = lower.replace('-', ' ')
            enToAr[spaced]?.let { return spaced to it }
            val compact = lower.replace("-", "")
            enToAr[compact]?.let { return compact to it }
        }
        if (lower.contains(' ')) {
            val hyphened = lower.replace(' ', '-')
            enToAr[hyphened]?.let { return hyphened to it }
            // معالجة جمع الكلمة الأخيرة في المصطلحات المركّبة (مثل Myocardial Infarctions)
            val lastSpace = lower.lastIndexOf(' ')
            if (lastSpace > 0 && lastSpace < lower.length - 3) {
                val prefix = lower.substring(0, lastSpace + 1)
                val lastWord = lower.substring(lastSpace + 1)
                for (stem in englishWordStems(lastWord)) {
                    val phraseCandidate = prefix + stem
                    enToAr[phraseCandidate]?.let { return phraseCandidate to it }
                }
            }
            return null
        }

        for (c in englishWordStems(lower)) {
            enToAr[c]?.let { return c to it }
        }
        return null
    }

    private fun englishWordStems(lower: String): List<String> {
        val candidates = ArrayList<String>(8)
        if (lower.endsWith("ies") && lower.length > 4) {
            candidates.add(lower.dropLast(3) + "y")
        }
        if (lower.endsWith("es") && lower.length > 3) {
            candidates.add(lower.dropLast(2))
            candidates.add(lower.dropLast(1))
        } else if (lower.endsWith("s") && !lower.endsWith("ss") && lower.length > 3) {
            candidates.add(lower.dropLast(1))
        }
        if (lower.endsWith("ied") && lower.length > 4) {
            candidates.add(lower.dropLast(3) + "y")
        }
        if (lower.endsWith("ed") && lower.length > 4) {
            candidates.add(lower.dropLast(2))
            candidates.add(lower.dropLast(1))
            val stem = lower.dropLast(2)
            if (stem.length >= 3 && stem[stem.length - 1] == stem[stem.length - 2]) {
                candidates.add(stem.dropLast(1))
            }
        }
        if (lower.endsWith("ing") && lower.length > 5) {
            val stem = lower.dropLast(3)
            candidates.add(stem)
            candidates.add(stem + "e")
            if (stem.length >= 3 && stem[stem.length - 1] == stem[stem.length - 2]) {
                candidates.add(stem.dropLast(1))
            }
        }
        if (lower.endsWith("ly") && lower.length > 4) {
            candidates.add(lower.dropLast(2))
        }
        if (lower.endsWith("er") && lower.length > 4) {
            candidates.add(lower.dropLast(2))
            candidates.add(lower.dropLast(1))
        }
        if (lower.endsWith("est") && lower.length > 5) {
            candidates.add(lower.dropLast(3))
            candidates.add(lower.dropLast(2))
        }
        return candidates
    }

    private fun lookupArabicMatch(norm: String): Pair<String, String>? {
        arToEn[norm]?.let { return norm to it }
        if (norm.startsWith("ال") && norm.length >= 4) {
            val stripped = norm.substring(2)
            arToEn[stripped]?.let { return stripped to it }
        }
        if (!norm.startsWith("ال") && !norm.contains(' ')) {
            val prefixed = "ال$norm"
            arToEn[prefixed]?.let { return prefixed to it }
        }
        if (norm.startsWith("و") && norm.length >= 4) {
            val withoutWaw = norm.substring(1)
            arToEn[withoutWaw]?.let { return withoutWaw to it }
            if (withoutWaw.startsWith("ال") && withoutWaw.length >= 4) {
                val stripped = withoutWaw.substring(2)
                arToEn[stripped]?.let { return stripped to it }
            }
        }
        if (norm.startsWith("ب") && norm.length >= 4) {
            val withoutBa = norm.substring(1)
            arToEn[withoutBa]?.let { return withoutBa to it }
            if (withoutBa.startsWith("ال") && withoutBa.length >= 4) {
                val stripped = withoutBa.substring(2)
                arToEn[stripped]?.let { return stripped to it }
            }
        }
        return null
    }

    private fun normalizeArabic(input: String): String {
        val stripped = input.replace(AR_DIACRITICS_REGEX, "")
        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ة' -> 'ه'
                    'ى' -> 'ي'
                    else -> ch
                }
            )
        }
        return sb.toString().trim()
    }
}
