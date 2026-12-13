package com.example.data

import android.content.Context
import java.util.Locale

data class TranslationResult(
    val source: String,
    val target: String,
    val direction: String, // "EN→AR" أو "AR→EN"
    val definition: String? = null
)

/**
 * محرك الترجمة الفورية الأوفلاين (إنجليزي ⇄ عربي) + الموسوعة الطبية بالتعريفات المفصّلة داخل تطبيق نُون.
 * يدعم أكثر من 87,000 مدخل ثنائي اللغة من assets/noon_translator_dict.txt
 * بالإضافة إلى التعريفات السريرية المفصّلة من assets/noon_medical_definitions.txt بزمن بحث O(1)
 * بدون أي اتصال بالإنترنت أو صلاحيات إضافية أو تسجيل لبيانات المستخدم.
 */
object OfflineTranslatorEngine {

    private val enToAr = HashMap<String, String>(100_000)
    private val arToEn = HashMap<String, String>(100_000)
    private val enDefinitions = HashMap<String, String>(1_024)
    private val arDefinitions = HashMap<String, String>(2_048)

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

            // 1. تحميل الموسوعة الطبية بالتعريفات المفصّلة أولاً لإعطاء الأولوية للمعنى الطبي الدقيق
            runCatching {
                context.assets.open("noon_medical_definitions.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (rawLine in lines) {
                        val line = rawLine.trim()
                        if (line.isEmpty() || line.startsWith("#")) continue
                        val parts = line.split('|', limit = 3)
                        if (parts.size < 3) continue
                        val en = parts[0].trim()
                        val ar = parts[1].trim()
                        val def = parts[2].trim()
                        if (en.isEmpty() || ar.isEmpty() || def.isEmpty()) continue

                        val enKey = en.lowercase(Locale.US)
                        enToAr[enKey] = ar
                        enDefinitions[enKey] = def

                        // فهرسة الاسم الإنجليزي الكامل الموجود بين قوسين داخل العمود العربي إن وجد
                        val parenStart = ar.indexOf('(')
                        val parenEnd = ar.indexOf(')', parenStart + 1)
                        if (parenStart in 0 until parenEnd) {
                            val inside = ar.substring(parenStart + 1, parenEnd).trim()
                            if (HAS_LATIN_REGEX.containsMatchIn(inside) && !HAS_ARABIC_REGEX.containsMatchIn(inside)) {
                                for (subEn in inside.split("/", ",")) {
                                    val subClean = subEn.trim()
                                    val subKey = subClean.lowercase(Locale.US)
                                    if (subKey.length >= 2) {
                                        if (!enToAr.containsKey(subKey)) enToAr[subKey] = ar
                                        if (!enDefinitions.containsKey(subKey)) enDefinitions[subKey] = def
                                    }
                                }
                            }
                        }

                        // فهرسة المصطلح العربي للبحث العكسي AR→EN مع التعريف الطبي
                        val arHead = ar.substringBefore("(").trim()
                        for (part in arHead.split("/", "،")) {
                            val cleanAr = normalizeArabic(part.trim())
                            if (cleanAr.length in 2..48) {
                                arToEn[cleanAr] = en
                                arDefinitions[cleanAr] = def
                                if (cleanAr.startsWith("ال") && cleanAr.length >= 4) {
                                    val stripped = cleanAr.substring(2)
                                    if (!arToEn.containsKey(stripped)) arToEn[stripped] = en
                                    if (!arDefinitions.containsKey(stripped)) arDefinitions[stripped] = def
                                }
                            }
                        }
                    }
                }
            }

            // 2. تحميل القاموس الثنائي العام (87,000+ مدخل)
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

                        // فهرسة المعاني العربية المختصرة للترجمة العكسية السريعة AR→EN
                        val arParts = ar.split("/", "،")
                        for (part in arParts) {
                            val cleanPart = part.substringBefore("(").trim()
                            val cleanAr = normalizeArabic(cleanPart)
                            if (cleanAr.length in 2..32) {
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

    fun getMedicalDefinitionCount(): Int = enDefinitions.size

    fun translate(context: Context, rawText: String): TranslationResult? {
        ensureLoaded(context)
        val cleaned = rawText.trim()
            .replace(EDGE_PUNCT_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (cleaned.length < 2 || cleaned.length > 64) return null
        if (cleaned.startsWith("DR2:", ignoreCase = true)) return null
        val words = cleaned.split(" ")
        if (words.size > 5) return null

        val hasArabic = HAS_ARABIC_REGEX.containsMatchIn(cleaned)
        val hasLatin = HAS_LATIN_REGEX.containsMatchIn(cleaned)

        if (hasLatin && !hasArabic) {
            val lower = cleaned.lowercase(Locale.US)
            lookupEnglishMatch(lower)?.let { (matchedKey, ar) ->
                val def = enDefinitions[matchedKey] ?: enDefinitions[lower]
                return TranslationResult(
                    source = cleaned,
                    target = ar,
                    direction = "EN→AR",
                    definition = def
                )
            }
            return null
        }

        if (hasArabic && !hasLatin) {
            val norm = normalizeArabic(cleaned)
            lookupArabicMatch(norm)?.let { (matchedKey, en) ->
                val def = arDefinitions[matchedKey]
                    ?: enDefinitions[en.lowercase(Locale.US)]
                return TranslationResult(
                    source = cleaned,
                    target = en,
                    direction = "AR→EN",
                    definition = def
                )
            }
            return null
        }

        return null
    }

    private fun lookupEnglishMatch(lower: String): Pair<String, String>? {
        enToAr[lower]?.let { return lower to it }
        if (lower.contains('-')) {
            val spaced = lower.replace('-', ' ')
            enToAr[spaced]?.let { return spaced to it }
            val compact = lower.replace("-", "")
            enToAr[compact]?.let { return compact to it }
        } else if (lower.contains(' ')) {
            val hyphened = lower.replace(' ', '-')
            enToAr[hyphened]?.let { return hyphened to it }
            return null
        }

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

        for (c in candidates) {
            enToAr[c]?.let { return c to it }
        }
        return null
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
