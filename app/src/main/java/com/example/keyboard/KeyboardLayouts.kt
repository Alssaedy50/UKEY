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
    COMPACT_WIDE("compact", "مدمج واسع");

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
    NUMPAD_TOGGLE
}

data class KeySpec(
    val label: String,
    val output: String = label,
    val action: KeyAction = KeyAction.CHAR,
    val weight: Float = 1f,
    val isAccent: Boolean = false,
    val isActionStyle: Boolean = false,
    val popupVariants: List<String> = emptyList()
)

/**
 * محرك تخطيط لوحة المفاتيح الرسمية للنظام:
 * - العربية الكاملة (3 تخطيطات قياسية) مع الضغط المطول للهمزات والمسند والتشكيل.
 * - الإنجليزية (QWERTY) والرموز ولوحة الأرقام الكبيرة المدمجة في أسفل اليسار.
 */
object KeyboardLayouts {

    private val arabicVariants: Map<String, List<String>> = mapOf(
        "ا" to listOf("أ", "إ", "آ", "ء", "ى", "ـ", "𐩱"),
        "ب" to listOf("پ", "𐩨"),
        "ت" to listOf("ة", "ث", "ّ", "𐩩"),
        "ث" to listOf("ِ", "ٍ", "𐩻"),
        "ج" to listOf("چ", "𐩴"),
        "ح" to listOf("𐩢"),
        "خ" to listOf("𐩭"),
        "د" to listOf("ذ", "َ", "ُ", "ِ", "𐩵"),
        "ذ" to listOf("د", "𐩹"),
        "ر" to listOf("ز", "ّ", "ْ", "𐩧"),
        "ز" to listOf("ر", "ژ", "𐩸"),
        "س" to listOf("ش", "ص", "ْ", "𐩪"),
        "ش" to listOf("س", "𐩦"),
        "ص" to listOf("ُ", "ٌ", "𐩮"),
        "ض" to listOf("َ", "ً", "𐩳"),
        "ط" to listOf("ظ", "𐩷"),
        "ظ" to listOf("ط", "𐩼"),
        "ع" to listOf("غ", "𐩲"),
        "غ" to listOf("ع", "𐩶"),
        "ف" to listOf("ڤ", "𐩰"),
        "ق" to listOf("ّ", "ْ", "ـ", "𐩤"),
        "ك" to listOf("گ", "ک", "𐩫"),
        "ل" to listOf("لا", "لأ", "لإ", "لآ", "𐩡"),
        "م" to listOf("ّ", "ْ", "ـ", "𐩣"),
        "ن" to listOf("ً", "ٌ", "ٍ", "𐩬"),
        "ه" to listOf("ة", "َ", "ً", "𐩠"),
        "ة" to listOf("ه", "َ", "ً", "ُ", "ِ", "𐩩"),
        "و" to listOf("ؤ", "ُ", "ٌ", "𐩥"),
        "ي" to listOf("ئ", "ى", "ِ", "ٍ", "𐩺"),
        "ى" to listOf("ي", "أ", "𐩺"),
        "ئ" to listOf("ء", "ؤ", "أ", "إ", "آ", "𐩺"),
        "ؤ" to listOf("ء", "ئ", "و", "𐩥"),
        "." to listOf("،", "؛", "؟", "!", ":", "…", "𐩽"),
        "،" to listOf("؛", "؟", "!", "«", "»", "۞")
    )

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
        "s" to listOf("$", "ß"),
        "." to listOf("?", "!", ",", ":", ";", "-", "_", "@", "#")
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
            KeySpec(label = d, output = d, popupVariants = listOf(altDigits[idx]))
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
        arabicLayoutPreset: ArabicLayoutPreset = ArabicLayoutPreset.GBOARD_STANDARD
    ): List<List<KeySpec>> {
        if (layer == KeyboardLayer.NUMPAD) {
            return numpadRows(
                language = language,
                isPhone = inputFieldMode == InputFieldMode.PHONE,
                imeAction = imeAction
            )
        }

        val rows = mutableListOf<List<KeySpec>>()
        if (showNumberRow && layer == KeyboardLayer.LETTERS) {
            rows.add(getNumberRow(language))
        }

        when (layer) {
            KeyboardLayer.LETTERS -> {
                if (language == KeyboardLanguage.ARABIC) {
                    rows.addAll(arabicLetterRows(shifted, arabicLayoutPreset))
                } else {
                    rows.addAll(englishLetterRows(shifted))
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
                arabicStyleMode = arabicStyleMode
            )
        )
        return rows
    }

    private fun numpadRows(
        language: KeyboardLanguage,
        isPhone: Boolean,
        imeAction: ImeActionType
    ): List<List<KeySpec>> {
        val r1 = listOf(
            KeySpec("1", popupVariants = listOf("١")),
            KeySpec("2", popupVariants = listOf("٢")),
            KeySpec("3", popupVariants = listOf("٣")),
            KeySpec("-", isActionStyle = true)
        )
        val r2 = listOf(
            KeySpec("4", popupVariants = listOf("٤")),
            KeySpec("5", popupVariants = listOf("٥")),
            KeySpec("6", popupVariants = listOf("٦")),
            KeySpec(if (isPhone) "+" else ".", isActionStyle = true, popupVariants = listOf("،", ","))
        )
        val r3 = listOf(
            KeySpec("7", popupVariants = listOf("٧")),
            KeySpec("8", popupVariants = listOf("٨")),
            KeySpec("9", popupVariants = listOf("٩")),
            KeySpec("⌫", action = KeyAction.BACKSPACE, isActionStyle = true)
        )
        val backToLettersLabel = if (language == KeyboardLanguage.ARABIC) "أ ب ج" else "ABC"
        val r4 = listOf(
            if (isPhone) KeySpec("*", isActionStyle = true)
            else KeySpec(backToLettersLabel, action = KeyAction.NUMPAD_TOGGLE, isActionStyle = true),
            KeySpec("0", popupVariants = listOf("٠", "+")),
            KeySpec(
                label = if (isPhone) "#" else "مسافة",
                output = if (isPhone) "#" else " ",
                isActionStyle = true
            ),
            KeySpec(
                label = imeAction.labelAr,
                output = "\n",
                action = KeyAction.ENTER,
                isAccent = true,
                isActionStyle = true
            )
        )
        return listOf(r1, r2, r3, r4)
    }

    private fun arabicLetterRows(
        shifted: Boolean,
        layoutPreset: ArabicLayoutPreset = ArabicLayoutPreset.GBOARD_STANDARD
    ): List<List<KeySpec>> {
        if (shifted) {
            val r1 = listOf("َ", "ً", "ُ", "ٌ", "ِ", "ٍ", "ْ", "ّ", "ـ", "آ", "أ", "إ")
                .map { KeySpec(label = it, output = it) }
            val r2 = listOf("لا", "لأ", "لإ", "لآ", "ء", "ؤ", "ئ", "ى", "ة", "«", "»")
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

        val (row1Chars, row2Chars, row3Chars) = when (layoutPreset) {
            ArabicLayoutPreset.GBOARD_STANDARD -> Triple(
                listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج", "د"),
                listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"),
                listOf("ئ", "ء", "ر", "ى", "ة", "و", "ز", "ظ", "ذ")
            )
            ArabicLayoutPreset.SAMSUNG_ARABIC -> Triple(
                listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج", "د"),
                listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"),
                listOf("ئ", "ر", "لا", "ى", "ة", "و", "ز", "ظ", "ذ")
            )
            ArabicLayoutPreset.COMPACT_WIDE -> Triple(
                listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"),
                listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"),
                listOf("ئ", "ر", "ى", "ة", "و", "ز", "ظ", "د")
            )
        }

        val r1 = row1Chars.map { ch -> KeySpec(label = ch, output = ch, popupVariants = arabicVariants[ch].orEmpty()) }
        val r2 = row2Chars.map { ch -> KeySpec(label = ch, output = ch, popupVariants = arabicVariants[ch].orEmpty()) }
        val r3 = buildList {
            add(
                KeySpec(
                    label = "⇧",
                    action = KeyAction.SHIFT,
                    weight = 1.35f,
                    isActionStyle = true
                )
            )
            row3Chars.forEach { ch ->
                add(KeySpec(label = ch, output = ch, popupVariants = arabicVariants[ch].orEmpty()))
            }
            add(
                KeySpec(
                    label = "⌫",
                    action = KeyAction.BACKSPACE,
                    weight = 1.35f,
                    isActionStyle = true
                )
            )
        }
        return listOf(r1, r2, r3)
    }

    private fun englishLetterRows(shifted: Boolean): List<List<KeySpec>> {
        val t: (String) -> String = { if (shifted) it.uppercase() else it }
        val r1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { ch ->
            KeySpec(label = t(ch), output = t(ch), popupVariants = englishVariants[ch].orEmpty())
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
                add(KeySpec(label = t(ch), output = t(ch)))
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

    private fun symbolsPage1(language: KeyboardLanguage): List<List<KeySpec>> {
        val r1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            .map { KeySpec(label = it, output = it) }
        val r2 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
            .map { KeySpec(label = it, output = it) }
        val r3 = buildList {
            add(
                KeySpec(
                    label = "=\\<",
                    action = KeyAction.SYMBOLS_MORE,
                    weight = 1.45f,
                    isActionStyle = true
                )
            )
            val punctuation = if (language == KeyboardLanguage.ARABIC) {
                listOf("*", "\"", "'", ":", "؛", "!", "؟")
            } else {
                listOf("*", "\"", "'", ":", ";", "!", "?")
            }
            punctuation.forEach { add(KeySpec(label = it, output = it)) }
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

    private fun symbolsPage2(language: KeyboardLanguage): List<List<KeySpec>> {
        val r1 = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "∆")
            .map { KeySpec(label = it, output = it) }
        val r2 = listOf("£", "€", "﷼", "¢", "^", "°", "=", "{", "}", "\\")
            .map { KeySpec(label = it, output = it) }
        val r3 = buildList {
            add(
                KeySpec(
                    label = if (language == KeyboardLanguage.ARABIC) "١٢٣" else "123",
                    action = KeyAction.SYMBOLS_MORE,
                    weight = 1.45f,
                    isActionStyle = true
                )
            )
            listOf("%", "©", "®", "™", "✓", "[", "]").forEach {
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

    private fun bottomRow(
        language: KeyboardLanguage,
        layer: KeyboardLayer,
        inputFieldMode: InputFieldMode,
        imeAction: ImeActionType,
        arabicStyleMode: ArabicStyleMode = ArabicStyleMode.NORMAL
    ): List<KeySpec> {
        val symLabel = when {
            layer != KeyboardLayer.LETTERS -> if (language == KeyboardLanguage.ARABIC) "أ ب ج" else "ABC"
            language == KeyboardLanguage.ARABIC -> "؟#!"
            else -> "!#1"
        }

        val leftUtilityKey = when (inputFieldMode) {
            InputFieldMode.EMAIL -> KeySpec(label = "@", output = "@", weight = 0.85f, isActionStyle = true)
            InputFieldMode.URI -> KeySpec(label = "/", output = "/", weight = 0.85f, isActionStyle = true)
            else -> {
                val comma = if (language == KeyboardLanguage.ARABIC) "،" else ","
                KeySpec(
                    label = comma,
                    output = comma,
                    weight = 0.8f,
                    isActionStyle = true,
                    popupVariants = arabicVariants[comma].orEmpty()
                )
            }
        }

        val rightUtilityKey = when (inputFieldMode) {
            InputFieldMode.EMAIL, InputFieldMode.URI -> KeySpec(
                label = ".com",
                output = ".com",
                weight = 1.0f,
                isActionStyle = true,
                popupVariants = listOf(".net", ".org", ".sa", ".ae", ".io")
            )

            else -> KeySpec(
                label = ".",
                output = ".",
                weight = 0.8f,
                isActionStyle = true,
                popupVariants = if (language == KeyboardLanguage.ARABIC) {
                    arabicVariants["."].orEmpty()
                } else {
                    englishVariants["."].orEmpty()
                }
            )
        }

        val spaceLabel = if (language == KeyboardLanguage.ARABIC) {
            when (arabicStyleMode) {
                ArabicStyleMode.NORMAL -> "◀ العربية • UKEY ▶"
                ArabicStyleMode.KASHIDA -> "◀ مدّ • UKEY ▶"
                ArabicStyleMode.ORNATE -> "◀ مزخرف • UKEY ▶"
                ArabicStyleMode.MUSNAD -> "◀ 𐩣 مسند • UKEY ▶"
            }
        } else {
            "◀ English • UKEY ▶"
        }

        // دمج زر الأرقام الكبيرة (١٢٣/123) في أسفل يسار الكيبورد في موقعه القياسي
        return listOf(
            KeySpec(
                label = if (language == KeyboardLanguage.ARABIC) "١٢٣" else "123",
                action = KeyAction.NUMPAD_TOGGLE,
                weight = 1.15f,
                isActionStyle = true
            ),
            KeySpec(
                label = symLabel,
                action = KeyAction.SYMBOLS_TOGGLE,
                weight = 1.05f,
                isActionStyle = true
            ),
            KeySpec(
                label = "😊",
                action = KeyAction.EMOJI_TOGGLE,
                weight = 0.95f,
                isActionStyle = true
            ),
            leftUtilityKey,
            KeySpec(
                label = spaceLabel,
                output = " ",
                action = KeyAction.SPACE,
                weight = if (inputFieldMode == InputFieldMode.EMAIL || inputFieldMode == InputFieldMode.URI) 3.15f else 3.55f
            ),
            rightUtilityKey,
            KeySpec(
                label = imeAction.labelAr,
                output = "\n",
                action = KeyAction.ENTER,
                weight = 1.45f,
                isAccent = true,
                isActionStyle = true
            )
        )
    }
}
