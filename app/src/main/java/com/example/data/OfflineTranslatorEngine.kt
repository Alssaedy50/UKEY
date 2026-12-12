package com.example.data

import android.content.Context
import java.util.Locale

data class TranslationResult(
    val source: String,
    val target: String,
    val direction: String // "EN→AR" أو "AR→EN"
)

/**
 * محرك الترجمة الفورية الأوفلاين (إنجليزي ⇄ عربي) المدمج داخل تطبيق نُون.
 * يدعم أكثر من 87,000 مدخل ثنائي اللغة من assets/noon_translator_dict.txt بزمن بحث O(1)
 * بدون أي اتصال بالإنترنت أو صلاحيات إضافية أو تسجيل لبيانات المستخدم.
 */
object OfflineTranslatorEngine {

    private val enToAr = HashMap<String, String>(100_000)
    private val arToEn = HashMap<String, String>(100_000)

    @Volatile
    private var loaded = false

    private val AR_DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val EDGE_PUNCT_REGEX = Regex("^[\\p{Punct}«»\"'()\\[\\]{}،؛؟!.,:;\\-–—\\s]+|[\\p{Punct}«»\"'()\\[\\]{}،؛؟!.,:;\\-–—\\s]+$")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val HAS_ARABIC_REGEX = Regex("[\\u0600-\\u06FF]")
    private val HAS_LATIN_REGEX = Regex("[a-zA-Z]")
    private val HAS_DIGIT_REGEX = Regex("[0-9\\u0660-\\u0669]")

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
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

    fun translate(context: Context, rawText: String): TranslationResult? {
        ensureLoaded(context)
        val cleaned = rawText.trim()
            .replace(EDGE_PUNCT_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (cleaned.length < 2 || cleaned.length > 48) return null
        if (cleaned.startsWith("DR2:", ignoreCase = true)) return null
        if (HAS_DIGIT_REGEX.containsMatchIn(cleaned)) return null
        val words = cleaned.split(" ")
        if (words.size > 4) return null

        val hasArabic = HAS_ARABIC_REGEX.containsMatchIn(cleaned)
        val hasLatin = HAS_LATIN_REGEX.containsMatchIn(cleaned)

        if (hasLatin && !hasArabic) {
            val lower = cleaned.lowercase(Locale.US)
            lookupEnglish(lower)?.let { ar ->
                return TranslationResult(source = cleaned, target = ar, direction = "EN→AR")
            }
            return null
        }

        if (hasArabic && !hasLatin) {
            val norm = normalizeArabic(cleaned)
            lookupArabic(norm)?.let { en ->
                return TranslationResult(source = cleaned, target = en, direction = "AR→EN")
            }
            return null
        }

        return null
    }

    private fun lookupEnglish(lower: String): String? {
        enToAr[lower]?.let { return it }
        if (lower.contains('-')) {
            enToAr[lower.replace('-', ' ')]?.let { return it }
            enToAr[lower.replace("-", "")]?.let { return it }
        } else if (lower.contains(' ')) {
            enToAr[lower.replace(' ', '-')]?.let { return it }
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
            enToAr[c]?.let { return it }
        }
        return null
    }

    private fun lookupArabic(norm: String): String? {
        arToEn[norm]?.let { return it }
        if (norm.startsWith("ال") && norm.length >= 4) {
            arToEn[norm.substring(2)]?.let { return it }
        }
        if (!norm.startsWith("ال") && !norm.contains(' ')) {
            arToEn["ال$norm"]?.let { return it }
        }
        if (norm.startsWith("و") && norm.length >= 4) {
            val withoutWaw = norm.substring(1)
            arToEn[withoutWaw]?.let { return it }
            if (withoutWaw.startsWith("ال") && withoutWaw.length >= 4) {
                arToEn[withoutWaw.substring(2)]?.let { return it }
            }
        }
        if (norm.startsWith("ب") && norm.length >= 4) {
            val withoutBa = norm.substring(1)
            arToEn[withoutBa]?.let { return it }
            if (withoutBa.startsWith("ال") && withoutBa.length >= 4) {
                arToEn[withoutBa.substring(2)]?.let { return it }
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
