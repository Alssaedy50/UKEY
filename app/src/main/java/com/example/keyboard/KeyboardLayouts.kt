package com.example.keyboard

import android.view.inputmethod.EditorInfo

enum class KeyboardLanguage(val id: String, val labelAr: String, val shortBadge: String) {
    ARABIC("ar", "العربية", "ع"),
    ENGLISH("en", "الإنجليزية", "EN");

    fun toggle(): KeyboardLanguage = if (this == ARABIC) ENGLISH else ARABIC

    companion object {
        fun fromId(id: String?): KeyboardLanguage =
            entries.firstOrNull { it.id == id } ?: ARABIC
    }
}

enum class KeyboardLayer {
    LETTERS,
    SYMBOLS_1,
    SYMBOLS_2,
    NUMPAD
}

enum class InputFieldMode {
    TEXT,
    NUMBER,
    PHONE,
    EMAIL,
    URI,
    PASSWORD
}

enum class ImeActionType(val labelAr: String, val editorActionId: Int) {
    ENTER("⏎", EditorInfo.IME_ACTION_NONE),
    SEARCH("بحث", EditorInfo.IME_ACTION_SEARCH),
    SEND("إرسال", EditorInfo.IME_ACTION_SEND),
    NEXT("التالي", EditorInfo.IME_ACTION_NEXT),
    DONE("تم", EditorInfo.IME_ACTION_DONE),
    GO("انتقال", EditorInfo.IME_ACTION_GO),
    PREVIOUS("السابق", EditorInfo.IME_ACTION_PREVIOUS);

    companion object {
        fun fromEditorInfo(info: EditorInfo?): ImeActionType {
            if (info == null) return ENTER
            if ((info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
                return ENTER
            }
            return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
                EditorInfo.IME_ACTION_SEARCH -> SEARCH
                EditorInfo.IME_ACTION_SEND -> SEND
                EditorInfo.IME_ACTION_NEXT -> NEXT
                EditorInfo.IME_ACTION_DONE -> DONE
                EditorInfo.IME_ACTION_GO -> GO
                EditorInfo.IME_ACTION_PREVIOUS -> PREVIOUS
                else -> ENTER
            }
        }
    }
}

enum class KeyHeightPreset(val id: String, val labelAr: String, val keyHeightDp: Int) {
    COMPACT("compact", "مدمج", 42),
    STANDARD("standard", "قياسي", 48),
    COMFORT("comfort", "مريح", 54);

    companion object {
        fun fromId(id: String?): KeyHeightPreset =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

enum class ArabicLayoutPreset(val id: String, val labelAr: String) {
    GBOARD_STANDARD("gboard", "جوجل قياسي"),
    SAMSUNG_ARABIC("samsung", "سامسونج"),
    COMPACT_WIDE("compact", "مدمج واسع"),
    DOTLESS_ARABIC("dotless", "عربي بدون نقاط");

    companion object {
        fun fromId(id: String?): ArabicLayoutPreset =
            entries.firstOrNull { it.id == id } ?: GBOARD_STANDARD
    }
}

enum class KeyAction {
    CHAR,
    SHIFT,
    BACKSPACE,
    SPACE,
    ENTER,
    SWITCH_LANG,
    EMOJI_TOGGLE,
    SYMBOLS_TOGGLE,
    SYMBOLS_MORE,
    NUMPAD_TOGGLE,
    NUMPAD_DIGITS_TOGGLE
}

data class KeySpec(
    val label: String,
    val output: String = label,
    val action: KeyAction = KeyAction.CHAR,
    val weight: Float = 1f,
    val isAccent: Boolean = false,
    val isActionStyle: Boolean = false,
    val popupVariants: List<String> = emptyList(),
    val showCornerHint: Boolean = true
)

/**
 * محرك تخطيط لوحة المفاتيح الرسمية لـ نُون:
 * - تخطيط عربي مريح (11 مفتاحاً كحد أقصى في الصف الأول بدون ازدحام، ورموز ثانوية نظيفة بدون تكرار).
 * - تخطيط إنجليزي متوازن مع رموز ثانوية كاملة فوق جميع حروف الصف الأوسط والسفلي.
 * - شاشة رموز وأرقام منسجمة مع اللغة النشطة وبنفس عدد الصفوف (5 صفوف) لمنع تمدد الأزرار.
 */
object KeyboardLayouts {

    // خيارات خلفية منبثقة غنية لجميع الحروف العربية عند الضغط المطوّل (مع التشكيل الكامل على مفتاح النقطة)
    private val arabicVariants: Map<String, List<String>> = mapOf(
        "ا" to listOf("أ", "إ", "آ", "ٱ", "ـ"),
        "ل" to listOf("لا", "لأ", "لإ", "لآ"),
        "ي" to listOf("ئ", "ى"),
        "و" to listOf("ؤ"),
        "ه" to listOf("ة", "هـ"),
        "ة" to listOf("ه"),
        "ت" to listOf("ة", "ط"),
        "ب" to listOf("پ"),
        "ج" to listOf("چ"),
        "ف" to listOf("ڤ", "ڨ"),
        "ك" to listOf("گ", "ک"),
        "ز" to listOf("ژ"),
        "ض" to listOf("ص", "ظ"),
        "ص" to listOf("ض"),
        "س" to listOf("ش"),
        "ش" to listOf("س"),
        "ع" to listOf("غ"),
        "غ" to listOf("ع"),
        "ح" to listOf("خ", "ج"),
        "خ" to listOf("ح"),
        "د" to listOf("ذ"),
        "ذ" to listOf("د"),
        "ر" to listOf("ز", "ؤ"),
        "ط" to listOf("ظ"),
        "ظ" to listOf("ط"),
        "ى" to listOf("ي", "ئ"),
        "ء" to listOf("أ", "إ", "ئ", "ؤ", "آ"),
        "." to listOf("ً", "َ", "ُ", "ٌ", "ِ", "ٍ", "ْ", "ّ", "ـ", "؟", "!"),
        "،" to listOf("؛", "؟", "!", "«", "»", "﴿", "﴾", "۝", "۞", "﷽", "ﷺ", "ﷻ", "✦", "❖", "♥", "★")
    )

    // المفاتيح التي يظهر عليها تلميح زاوية صغير لمنع التشويش البصري مع بقاء الضغط المطوّل مفعّلاً على جميع الحروف
    private val arabicCornerHintKeys: Set<String> = setOf("ا", "ل", "ي", "و", ".", "،")

    // متغيرات ثانوية كاملة في الإنجليزية للصف الأوسط والسفلي
    private val englishVariants: Map<String, List<String>> = mapOf(
        "q" to listOf("1"),
        "w" to listOf("2"),
        "e" to listOf("3", "é", "è"),
        "r" to listOf("4"),
        "t" to listOf("5"),
        "y" to listOf("6"),
        "u" to listOf("7", "ü", "ú"),
        "i" to listOf("8", "í"),
        "o" to listOf("9", "ó", "ö"),
        "p" to listOf("0"),
        "a" to listOf("@", "á", "à"),
        "s" to listOf("#", "ß"),
        "d" to listOf("$"),
        "f" to listOf("_"),
        "g" to listOf("&"),
        "h" to listOf("-"),
        "j" to listOf("+"),
        "k" to listOf("("),
        "l" to listOf(")"),
        "z" to listOf("*"),
        "x" to listOf("\""),
        "c" to listOf("'"),
        "v" to listOf(":"),
        "b" to listOf(";"),
        "n" to listOf("!"),
        "m" to listOf("?"),
        "." to listOf("?", "!", ",", ":", ";", "-", "_", "@", "#"),
        "," to listOf(";", ":", "!", "?")
    )

    fun getNumberRow(language: KeyboardLanguage): List<KeySpec> {
        val digits = if (language == KeyboardLanguage.ARABIC) {
            listOf("١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "٠")
        } else {
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        }
        val altDigits = if (language == KeyboardLanguage.ARABIC) {
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        } else {
            listOf("١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "٠")
        }
        return digits.mapIndexed { idx, d ->
            KeySpec(label = d, output = d, popupVariants = listOf(altDigits[idx]), showCornerHint = false)
        }
    }

    fun getRows(
        language: KeyboardLanguage,
        layer: KeyboardLayer,
        shifted: Boolean,
        showNumberRow: Boolean,
        inputFieldMode: InputFieldMode = InputFieldMode.TEXT,
        imeAction: ImeActionType = ImeActionType.ENTER,
        arabicStyleMode: ArabicStyleMode = ArabicStyleMode.NORMAL,
        arabicLayoutPreset: ArabicLayoutPreset = ArabicLayoutPreset.GBOARD_STANDARD,
        cornerHintMode: String = "all",
        showArabicDiacriticsKey: Boolean = false,
        numpadArabicDigits: Boolean = false
    ): List<List<KeySpec>> {
        if (layer == KeyboardLayer.NUMPAD) {
            return numpadRows(
                language = language,
                isPhone = inputFieldMode == InputFieldMode.PHONE,
                imeAction = imeAction,
                useArabicDigits = numpadArabicDigits
            )
        }

        val rows = mutableListOf<List<KeySpec>>()
        if (showNumberRow && layer == KeyboardLayer.LETTERS) {
            rows.add(getNumberRow(language))
        }

        when (layer) {
            KeyboardLayer.LETTERS -> {
                if (language == KeyboardLanguage.ARABIC) {
                    rows.addAll(arabicLetterRows(shifted, arabicLayoutPreset, cornerHintMode, showArabicDiacriticsKey, arabicStyleMode))
                } else {
                    rows.addAll(englishLetterRows(shifted, showNumberRow, cornerHintMode))
                }
            }

            KeyboardLayer.SYMBOLS_1 -> rows.addAll(symbolsPage1(language))
            KeyboardLayer.SYMBOLS_2 -> rows.addAll(symbolsPage2(language))
            KeyboardLayer.NUMPAD -> Unit
        }

        rows.add(
            bottomRow(
                language = language,
                layer = layer,
                inputFieldMode = inputFieldMode,
                imeAction = imeAction,
                arabicStyleMode = arabicStyleMode,
                arabicLayoutPreset = arabicLayoutPreset
            )
        )
        return rows
    }

    private fun numpadRows(
        language: KeyboardLanguage,
        isPhone: Boolean,
        imeAction: ImeActionType,
        useArabicDigits: Boolean = false
    ): List<List<KeySpec>> {
        // الأرقام الإنجليزية (1..0) هي الافتراضية دائماً، مع زر تبديل فوري إلى الأرقام العربية (١..٠) عند الحاجة
        val ar = useArabicDigits && !isPhone
        fun dKey(w: String, a: String) = if (ar) {
            KeySpec(label = a, output = a, weight = 1.12f, popupVariants = listOf(w), showCornerHint = false)
        } else {
            KeySpec(label = w, output = w, weight = 1.12f, popupVariants = listOf(a), showCornerHint = false)
        }

        val r1 = listOf(
            KeySpec("+", weight = 0.86f, isActionStyle = true, popupVariants = listOf("=", "(", ")", "±"), showCornerHint = false),
            dKey("1", "١"),
            dKey("2", "٢"),
            dKey("3", "٣"),
            KeySpec("#", weight = 0.94f, isActionStyle = true, popupVariants = listOf("%", "@", "$", "&"), showCornerHint = false)
        )
        val r2 = listOf(
            KeySpec("-", weight = 0.86f, isActionStyle = true, popupVariants = listOf("_", "/", "\\"), showCornerHint = false),
            dKey("4", "٤"),
            dKey("5", "٥"),
            dKey("6", "٦"),
            KeySpec(".", weight = 0.94f, isActionStyle = true, popupVariants = listOf(",", "،", "/", ":", ";"), showCornerHint = false)
        )
        val r3 = listOf(
            KeySpec("*", weight = 0.86f, isActionStyle = true, popupVariants = listOf("×", "÷", "^"), showCornerHint = false),
            dKey("7", "٧"),
            dKey("8", "٨"),
            dKey("9", "٩"),
            KeySpec("⌫", action = KeyAction.BACKSPACE, weight = 0.94f, isActionStyle = true)
        )
        val backToLettersLabel = if (language == KeyboardLanguage.ARABIC) "أ ب ج" else "ABC"
        val digitToggleLabel = if (ar) "123" else "١٢٣"
        val r4 = listOf(
            KeySpec(backToLettersLabel, action = KeyAction.NUMPAD_TOGGLE, weight = 0.96f, isActionStyle = true),
            if (isPhone) {
                KeySpec("(", weight = 0.90f, isActionStyle = true, popupVariants = listOf(")", "،", ","), showCornerHint = false)
            } else {
                KeySpec(digitToggleLabel, action = KeyAction.NUMPAD_DIGITS_TOGGLE, weight = 0.90f, isActionStyle = true)
            },
            dKey("0", "٠"),
            KeySpec(
                label = if (language == KeyboardLanguage.ARABIC) "مسافة" else "Space",
                output = " ",
                weight = 1.0f,
                isActionStyle = true
            ),
            KeySpec(
                label = imeAction.labelAr,
                output = "\n",
                action = KeyAction.ENTER,
                weight = 1.12f,
                isAccent = true,
                isActionStyle = true
            )
        )
        return listOf(r1, r2, r3, r4)
    }

    private fun arabicLetterRows(
        shifted: Boolean,
        layoutPreset: ArabicLayoutPreset = ArabicLayoutPreset.GBOARD_STANDARD,
        cornerHintMode: String = "all",
        showArabicDiacriticsKey: Boolean = false,
        arabicStyleMode: ArabicStyleMode = ArabicStyleMode.NORMAL
    ): List<List<KeySpec>> {
        if (shifted) {
            val r1 = listOf("َ", "ً", "ُ", "ٌ", "ِ", "ٍ", "ْ", "ّ", "ـ", "آ", "أ")
                .map { KeySpec(label = it, output = it) }
            val r2 = listOf("إ", "لا", "لأ", "لإ", "لآ", "ء", "ؤ", "ئ", "ى", "«", "»")
                .map { KeySpec(label = it, output = it) }
            val r3 = buildList {
                add(
                    KeySpec(
                        label = "تشكيل",
                        action = KeyAction.SHIFT,
                        weight = 1.45f,
                        isAccent = true,
                        isActionStyle = true
                    )
                )
                listOf("؟", "!", "؛", ":", "،", "-", "(", ")", "\"").forEach {
                    add(KeySpec(label = it, output = it))
                }
                add(
                    KeySpec(
                        label = "⌫",
                        action = KeyAction.BACKSPACE,
                        weight = 1.45f,
                        isActionStyle = true
                    )
                )
            }
            return listOf(r1, r2, r3)
        }

        // لوحة الحروف العربية بدون نقاط (خيار مستقل يعرض الحروف الأساسية بدون إعجام مباشرة)
        val useDotlessLayout = layoutPreset == ArabicLayoutPreset.DOTLESS_ARABIC ||
            arabicStyleMode == ArabicStyleMode.DOTLESS
        val (row1Chars, row2Chars, row3Chars) = if (useDotlessLayout) {
            Triple(
                listOf("ص", "ٯ", "ڡ", "ع", "ه", "ح"),
                listOf("س", "ى", "ٮ", "ل", "ا", "ں", "م"),
                listOf("ك", "ط", "د", "ر", "و", "ـ")
            )
        } else {
            when (layoutPreset) {
                ArabicLayoutPreset.GBOARD_STANDARD -> Triple(
                    listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"),
                    listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"),
                    listOf("ذ", "د", "ظ", "ز", "و", "ة", "ى", "ر", "ء")
                )
                ArabicLayoutPreset.SAMSUNG_ARABIC -> Triple(
                    listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"),
                    listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"),
                    listOf("ء", "ر", "ى", "ة", "و", "ز", "ظ", "ذ", "د")
                )
                ArabicLayoutPreset.COMPACT_WIDE -> Triple(
                    listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"),
                    listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"),
                    listOf("ذ", "د", "ظ", "ز", "و", "ة", "ى", "ر", "ء")
                )
                ArabicLayoutPreset.DOTLESS_ARABIC -> Triple(
                    listOf("ص", "ٯ", "ڡ", "ع", "ه", "ح"),
                    listOf("س", "ى", "ٮ", "ل", "ا", "ں", "م"),
                    listOf("ك", "ط", "د", "ر", "و", "ـ")
                )
            }
        }

        val hintFor: (String) -> Boolean = { ch ->
            when (cornerHintMode) {
                "off" -> false
                "smart" -> ch in arabicCornerHintKeys
                else -> arabicVariants[ch].orEmpty().isNotEmpty()
            }
        }
        val r1 = row1Chars.map { ch ->
            KeySpec(
                label = ch,
                output = ch,
                popupVariants = arabicVariants[ch].orEmpty(),
                showCornerHint = hintFor(ch)
            )
        }
        val r2 = row2Chars.map { ch ->
            KeySpec(
                label = ch,
                output = ch,
                popupVariants = arabicVariants[ch].orEmpty(),
                showCornerHint = hintFor(ch)
            )
        }
        val r3 = buildList {
            if (showArabicDiacriticsKey) {
                add(
                    KeySpec(
                        label = "تشكيل",
                        action = KeyAction.SHIFT,
                        weight = 1.25f,
                        isActionStyle = true
                    )
                )
            }
            row3Chars.forEach { ch ->
                add(
                    KeySpec(
                        label = ch,
                        output = ch,
                        popupVariants = arabicVariants[ch].orEmpty(),
                        showCornerHint = hintFor(ch)
                    )
                )
            }
            add(
                KeySpec(
                    label = "⌫",
                    action = KeyAction.BACKSPACE,
                    weight = if (showArabicDiacriticsKey) 1.25f else 1.45f,
                    isActionStyle = true
                )
            )
        }
        return listOf(r1, r2, r3)
    }

    private fun englishLetterRows(shifted: Boolean, showNumberRow: Boolean, cornerHintMode: String = "all"): List<List<KeySpec>> {
        val t: (String) -> String = { if (shifted) it.uppercase() else it }
        val r1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { ch ->
            KeySpec(
                label = t(ch),
                output = t(ch),
                popupVariants = englishVariants[ch].orEmpty(),
                showCornerHint = !showNumberRow && cornerHintMode != "off"
            )
        }
        val r2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map { ch ->
            KeySpec(label = t(ch), output = t(ch), popupVariants = englishVariants[ch].orEmpty())
        }
        val r3 = buildList {
            add(
                KeySpec(
                    label = if (shifted) "⬆" else "⇧",
                    action = KeyAction.SHIFT,
                    weight = 1.45f,
                    isAccent = shifted,
                    isActionStyle = true
                )
            )
            listOf("z", "x", "c", "v", "b", "n", "m").forEach { ch ->
                add(KeySpec(label = t(ch), output = t(ch), popupVariants = englishVariants[ch].orEmpty()))
            }
            add(
                KeySpec(
                    label = "⌫",
                    action = KeyAction.BACKSPACE,
                    weight = 1.45f,
                    isActionStyle = true
                )
            )
        }
        return listOf(r1, r2, r3)
    }

    // 4 صفوف + الصف السفلي = 5 صفوف متطابقة في الارتفاع مع شاشة الحروف + أرقام منسجمة مع اللغة النشطة
    private fun symbolsPage1(language: KeyboardLanguage): List<List<KeySpec>> {
        val r0 = getNumberRow(language)
        val r1 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
            .map { KeySpec(label = it, output = it) }
        val r2 = if (language == KeyboardLanguage.ARABIC) {
            listOf("*", "\"", "'", ":", "؛", "!", "؟", "~", "\\", "|")
        } else {
            listOf("*", "\"", "'", ":", ";", "!", "?", "~", "\\", "|")
        }.map { KeySpec(label = it, output = it) }
        val r3 = buildList {
            add(
                KeySpec(
                    label = "=\\<",
                    action = KeyAction.SYMBOLS_MORE,
                    weight = 1.4f,
                    isActionStyle = true
                )
            )
            add(
                KeySpec(
                    label = if (language == KeyboardLanguage.ARABIC) "١٢٣" else "123",
                    action = KeyAction.NUMPAD_TOGGLE,
                    weight = 1.15f,
                    isActionStyle = true
                )
            )
            listOf("[", "]", "{", "}", "<", ">", "%").forEach {
                add(KeySpec(label = it, output = it))
            }
            add(
                KeySpec(
                    label = "⌫",
                    action = KeyAction.BACKSPACE,
                    weight = 1.4f,
                    isActionStyle = true
                )
            )
        }
        return listOf(r0, r1, r2, r3)
    }

    private fun symbolsPage2(language: KeyboardLanguage): List<List<KeySpec>> {
        val r0 = getNumberRow(language)
        val r1 = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "∆")
            .map { KeySpec(label = it, output = it) }
        val r2 = listOf("£", "€", "﷼", "¢", "^", "°", "=", "{", "}", "\\")
            .map { KeySpec(label = it, output = it) }
        val r3 = buildList {
            add(
                KeySpec(
                    label = if (language == KeyboardLanguage.ARABIC) "؟#!" else "!#1",
                    action = KeyAction.SYMBOLS_MORE,
                    weight = 1.45f,
                    isActionStyle = true
                )
            )
            listOf("%", "©", "®", "™", "✓", "«", "»").forEach {
                add(KeySpec(label = it, output = it))
            }
            add(
                KeySpec(
                    label = "⌫",
                    action = KeyAction.BACKSPACE,
                    weight = 1.45f,
                    isActionStyle = true
                )
            )
        }
        return listOf(r0, r1, r2, r3)
    }

    private fun bottomRow(
        language: KeyboardLanguage,
        layer: KeyboardLayer,
        inputFieldMode: InputFieldMode,
        imeAction: ImeActionType,
        arabicStyleMode: ArabicStyleMode = ArabicStyleMode.NORMAL,
        arabicLayoutPreset: ArabicLayoutPreset = ArabicLayoutPreset.GBOARD_STANDARD
    ): List<KeySpec> {
        val symLabel = when {
            layer != KeyboardLayer.LETTERS -> if (language == KeyboardLanguage.ARABIC) "أ ب ج" else "ABC"
            language == KeyboardLanguage.ARABIC -> "؟#!"
            else -> "!#1"
        }

        val leftUtilityKey = when (inputFieldMode) {
            InputFieldMode.EMAIL -> KeySpec(label = "@", output = "@", weight = 0.95f, isActionStyle = true)
            InputFieldMode.URI -> KeySpec(label = "/", output = "/", weight = 0.95f, isActionStyle = true)
            else -> {
                val comma = if (language == KeyboardLanguage.ARABIC) "،" else ","
                KeySpec(
                    label = comma,
                    output = comma,
                    weight = 0.95f,
                    isActionStyle = true,
                    popupVariants = if (language == KeyboardLanguage.ARABIC) {
                        arabicVariants[comma].orEmpty()
                    } else {
                        englishVariants[comma].orEmpty()
                    }
                )
            }
        }

        val rightUtilityKey = when (inputFieldMode) {
            InputFieldMode.EMAIL, InputFieldMode.URI -> KeySpec(
                label = ".com",
                output = ".com",
                weight = 1.1f,
                isActionStyle = true,
                popupVariants = listOf(".net", ".org", ".sa", ".ae", ".io"),
                showCornerHint = false
            )

            else -> KeySpec(
                label = ".",
                output = ".",
                weight = 0.95f,
                isActionStyle = true,
                popupVariants = if (language == KeyboardLanguage.ARABIC) {
                    arabicVariants["."].orEmpty()
                } else {
                    englishVariants["."].orEmpty()
                }
            )
        }

        val spaceLabel = if (language == KeyboardLanguage.ARABIC) {
            when {
                arabicStyleMode == ArabicStyleMode.DOTLESS || arabicLayoutPreset == ArabicLayoutPreset.DOTLESS_ARABIC ->
                    "◀ بدون نقاط • نُون ▶"
                arabicStyleMode == ArabicStyleMode.KASHIDA -> "◀ مدّ • نُون ▶"
                arabicStyleMode == ArabicStyleMode.ORNATE -> "◀ مزخرف • نُون ▶"
                arabicStyleMode == ArabicStyleMode.MUSNAD -> "◀ 𐩣 مسند • نُون ▶"
                else -> "◀ العربية • نُون ▶"
            }
        } else {
            "◀ English • نُون ▶"
        }

        // صف سفلي نظيف ومريح من 6 مفاتيح بدون تكرار أزرار التبديل، مما يوسّع المسافة والفاصلة والنقطة
        return listOf(
            KeySpec(
                label = symLabel,
                action = KeyAction.SYMBOLS_TOGGLE,
                weight = 1.35f,
                isActionStyle = true
            ),
            KeySpec(
                label = "EMOJI",
                action = KeyAction.EMOJI_TOGGLE,
                weight = 1.0f,
                isActionStyle = true
            ),
            leftUtilityKey,
            KeySpec(
                label = spaceLabel,
                output = " ",
                action = KeyAction.SPACE,
                weight = if (inputFieldMode == InputFieldMode.EMAIL || inputFieldMode == InputFieldMode.URI) 3.9f else 4.2f
            ),
            rightUtilityKey,
            KeySpec(
                label = imeAction.labelAr,
                output = "\n",
                action = KeyAction.ENTER,
                weight = 1.55f,
                isAccent = true,
                isActionStyle = true
            )
        )
    }
}
