package com.example.keyboard

enum class ArabicStyleMode(val id: String, val labelAr: String) {
    NORMAL("normal", "عادي"),
    DOTLESS("dotless", "بدون نقاط"),
    KASHIDA("kashida", "مدّ"),
    ORNATE("ornate", "مزخرف"),
    MUSNAD("musnad", "𐩣 مسند");

    companion object {
        fun fromId(id: String?): ArabicStyleMode =
            entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

enum class KeyboardFontStyle(val id: String, val labelAr: String, val assetPath: String) {
    CAIRO("cairo", "القاهرة", "fonts/cairo.ttf"),
    IBM_ARABIC("ibm_arabic", "IBM عربي", "fonts/ibm_plex_sans_arabic.ttf"),
    AMIRI_NASKH("system", "أميري نسخ", "fonts/amiri.ttf"),
    RUQAA("ruqaa", "الرقعة", "fonts/aref_ruqaa.ttf"),
    KUFI("kufi", "الكوفي", "fonts/reem_kufi.ttf");

    companion object {
        fun fromId(id: String?): KeyboardFontStyle =
            entries.firstOrNull { it.id == id } ?: CAIRO
    }
}

/**
 * محرك خط المسند (Old South Arabian Unicode) والزخارف والأنماط العربية:
 * - خريطة كاملة للأحرف العربية إلى أحرف المسند اليماني الأصيل.
 * - أنماط زخرفة فورية تعمل أوفلاين وتظهر في جميع التطبيقات.
 */
object ArabicDecorators {

    val musnadMap: Map<String, String> = mapOf(
        "ا" to "𐩱",
        "أ" to "𐩱",
        "إ" to "𐩱",
        "آ" to "𐩱",
        "ب" to "𐩨",
        "ت" to "𐩩",
        "ة" to "𐩩",
        "ث" to "𐩻",
        "ج" to "𐩴",
        "ح" to "𐩢",
        "خ" to "𐩭",
        "د" to "𐩵",
        "ذ" to "𐩹",
        "ر" to "𐩧",
        "ز" to "𐩸",
        "س" to "𐩪",
        "ش" to "𐩦",
        "ص" to "𐩮",
        "ض" to "𐩳",
        "ط" to "𐩷",
        "ظ" to "𐩼",
        "ع" to "𐩲",
        "غ" to "𐩶",
        "ف" to "𐩰",
        "ق" to "𐩤",
        "ك" to "𐩫",
        "ل" to "𐩡",
        "م" to "𐩣",
        "ن" to "𐩬",
        "ه" to "𐩠",
        "و" to "𐩥",
        "ؤ" to "𐩥",
        "ي" to "𐩺",
        "ى" to "𐩺",
        "ئ" to "𐩺",
        "ء" to "𐩱"
    )

    val dotlessMap: Map<String, String> = mapOf(
        "أ" to "ا",
        "إ" to "ا",
        "آ" to "ا",
        "ٱ" to "ا",
        "ب" to "ٮ",
        "ت" to "ٮ",
        "ث" to "ٮ",
        "ج" to "ح",
        "خ" to "ح",
        "ذ" to "د",
        "ز" to "ر",
        "ش" to "س",
        "ض" to "ص",
        "ظ" to "ط",
        "غ" to "ع",
        "ف" to "ڡ",
        "ق" to "ٯ",
        "ن" to "ں",
        "ة" to "ه",
        "ؤ" to "و",
        "ي" to "ى",
        "ئ" to "ى"
    )

    private val kashidaConnectors = setOf(
        "ب", "ت", "ث", "ج", "ح", "خ", "س", "ش", "ص", "ض",
        "ط", "ظ", "ع", "غ", "ف", "ق", "ك", "ل", "م", "ن", "ه", "ي", "ئ"
    )

    private val ornateMarks = listOf("َ", "ُ", "ِ", "ْ", "ّ")
    private var ornateIndex = 0

    val decorativeSymbols: List<String> = listOf(
        "۞", "✦", "✧", "❖", "◈", "༺", "༻",
        "꧁", "꧂", "『", "』", "«", "»", "ـ",
        "ﷺ", "ﷻ", "﷽", "𐩽", "𐩱", "𐩣", "𐩪",
        "𐩬", "𐩵", "★", "☆", "•", "━", "═"
    )

    fun transformChar(text: String, mode: ArabicStyleMode): String {
        if (mode == ArabicStyleMode.NORMAL || text.isEmpty()) return text
        return when (mode) {
            ArabicStyleMode.NORMAL -> text
            ArabicStyleMode.DOTLESS -> dotlessMap[text] ?: text
            ArabicStyleMode.MUSNAD -> {
                if (text == " ") " 𐩽 "
                else musnadMap[text] ?: text
            }
            ArabicStyleMode.KASHIDA -> {
                if (text in kashidaConnectors) "${text}ـ" else text
            }
            ArabicStyleMode.ORNATE -> {
                if (text in kashidaConnectors) {
                    val mark = ornateMarks[ornateIndex % ornateMarks.size]
                    ornateIndex++
                    "${text}${mark}ـ"
                } else {
                    text
                }
            }
        }
    }
}
