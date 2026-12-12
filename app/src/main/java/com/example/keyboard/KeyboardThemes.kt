package com.example.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

enum class KeyShapeStyle(val id: String, val labelAr: String) {
    CLASSIC("classic", "كلاسيكي"),
    ROUNDED("rounded", "دائري ناعم"),
    TACTILE_3D("tactile_3d", "ثلاثي الأبعاد"),
    BORDERLESS("borderless", "بلا حدود");

    companion object {
        fun fromId(id: String?): KeyShapeStyle =
            entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

enum class KeySoundStyle(val id: String, val labelAr: String) {
    MECHANICAL("mechanical", "ميكانيكي ناعم"),
    TYPEWRITER("typewriter", "آلة كاتبة"),
    WATER("water", "قطرة ماء"),
    WOOD("wood", "خشبي دافئ"),
    MEDICAL("medical", "نبض طبي هادئ");

    companion object {
        fun fromId(id: String?): KeySoundStyle =
            entries.firstOrNull { it.id == id } ?: MECHANICAL
    }
}

data class KeyboardThemeSpec(
    val id: String,
    val nameAr: String,
    val subtitleAr: String,
    val isDark: Boolean,
    val boardBg: Color,
    val toolbarBg: Color,
    val keyBg: Color,
    val keyPressedBg: Color,
    val actionKeyBg: Color,
    val accentColor: Color,
    val onAccentColor: Color,
    val keyTextColor: Color,
    val secondaryTextColor: Color,
    val keyBorderColor: Color,
    val popupBg: Color,
    val popupTextColor: Color
) {
    val boardBgArgb: Int get() = boardBg.toArgb()
    val toolbarBgArgb: Int get() = toolbarBg.toArgb()
    val keyBgArgb: Int get() = keyBg.toArgb()
    val keyPressedBgArgb: Int get() = keyPressedBg.toArgb()
    val actionKeyBgArgb: Int get() = actionKeyBg.toArgb()
    val accentArgb: Int get() = accentColor.toArgb()
    val onAccentArgb: Int get() = onAccentColor.toArgb()
    val keyTextArgb: Int get() = keyTextColor.toArgb()
    val secondaryTextArgb: Int get() = secondaryTextColor.toArgb()
    val keyBorderArgb: Int get() = keyBorderColor.toArgb()
    val popupBgArgb: Int get() = popupBg.toArgb()
    val popupTextArgb: Int get() = popupTextColor.toArgb()
}

object KeyboardThemes {

    val OBSIDIAN_EMERALD = KeyboardThemeSpec(
        id = "obsidian_emerald",
        nameAr = "سبج زمردي",
        subtitleAr = "فحمي عميق بلمسات تشفير زمردية",
        isDark = true,
        boardBg = Color(0xFF0A1014),
        toolbarBg = Color(0xFF101920),
        keyBg = Color(0xFF17232B),
        keyPressedBg = Color(0xFF10B981),
        actionKeyBg = Color(0xFF121D24),
        accentColor = Color(0xFF10B981),
        onAccentColor = Color(0xFF04261B),
        keyTextColor = Color(0xFFECFDF5),
        secondaryTextColor = Color(0xFF7FA69B),
        keyBorderColor = Color(0xFF233742),
        popupBg = Color(0xFF0F2D25),
        popupTextColor = Color(0xFF6EE7B7)
    )

    val SABAEAN_GOLD = KeyboardThemeSpec(
        id = "sabaean_gold",
        nameAr = "ذهب سبأ",
        subtitleAr = "هوية نُون الفاخرة: سبج داكن بلمسات ذهبية",
        isDark = true,
        boardBg = Color(0xFF0A0908),
        toolbarBg = Color(0xFF14120F),
        keyBg = Color(0xFF1D1A15),
        keyPressedBg = Color(0xFFD4AF37),
        actionKeyBg = Color(0xFF16130E),
        accentColor = Color(0xFFD4AF37),
        onAccentColor = Color(0xFF1E1603),
        keyTextColor = Color(0xFFFAF3E0),
        secondaryTextColor = Color(0xFFB59F6B),
        keyBorderColor = Color(0xFF332B1D),
        popupBg = Color(0xFF261F12),
        popupTextColor = Color(0xFFFDE68A)
    )

    val AMOLED_PURE = KeyboardThemeSpec(
        id = "amoled_pure",
        nameAr = "أسود خالص",
        subtitleAr = "أسود نقي 100% لشاشات AMOLED وتوفير البطارية",
        isDark = true,
        boardBg = Color(0xFF000000),
        toolbarBg = Color(0xFF080808),
        keyBg = Color(0xFF121212),
        keyPressedBg = Color(0xFF10B981),
        actionKeyBg = Color(0xFF0B0B0B),
        accentColor = Color(0xFF10B981),
        onAccentColor = Color(0xFF001F15),
        keyTextColor = Color(0xFFF5F5F5),
        secondaryTextColor = Color(0xFF8A8A8A),
        keyBorderColor = Color(0xFF222222),
        popupBg = Color(0xFF101816),
        popupTextColor = Color(0xFF6EE7B7)
    )

    val CLINICAL_TEAL = KeyboardThemeSpec(
        id = "clinical_teal",
        nameAr = "أزرق سريري",
        subtitleAr = "ثيم طبي ليلي هادئ مريح للعين أثناء المذاكرة",
        isDark = true,
        boardBg = Color(0xFF081419),
        toolbarBg = Color(0xFF0E2027),
        keyBg = Color(0xFF152C35),
        keyPressedBg = Color(0xFF14B8A6),
        actionKeyBg = Color(0xFF10242C),
        accentColor = Color(0xFF14B8A6),
        onAccentColor = Color(0xFF032320),
        keyTextColor = Color(0xFFE6FFFA),
        secondaryTextColor = Color(0xFF7FB3B8),
        keyBorderColor = Color(0xFF22424E),
        popupBg = Color(0xFF0D2B30),
        popupTextColor = Color(0xFF5EEAD4)
    )

    val CLINICAL_LIGHT = KeyboardThemeSpec(
        id = "clinical_light",
        nameAr = "معطف أبيض",
        subtitleAr = "ثيم طبي نهاري ناصع بلمسة فيروزية هادئة",
        isDark = false,
        boardBg = Color(0xFFEAF2F5),
        toolbarBg = Color(0xFFDFEBEE),
        keyBg = Color(0xFFFFFFFF),
        keyPressedBg = Color(0xFF0F766E),
        actionKeyBg = Color(0xFFD5E4E8),
        accentColor = Color(0xFF0F766E),
        onAccentColor = Color(0xFFFFFFFF),
        keyTextColor = Color(0xFF0F292E),
        secondaryTextColor = Color(0xFF4F727A),
        keyBorderColor = Color(0xFFC7DCE1),
        popupBg = Color(0xFF134E4A),
        popupTextColor = Color(0xFF99F6E4)
    )

    val WARM_PAPER = KeyboardThemeSpec(
        id = "warm_paper",
        nameAr = "حبر وورق",
        subtitleAr = "ورق كتابة دافئ بحبر كلاسيكي مريح للقراءة",
        isDark = false,
        boardBg = Color(0xFFF3ECE0),
        toolbarBg = Color(0xFFE9DFCE),
        keyBg = Color(0xFFFFFCF7),
        keyPressedBg = Color(0xFF8C3B2B),
        actionKeyBg = Color(0xFFE4D8C4),
        accentColor = Color(0xFF8C3B2B),
        onAccentColor = Color(0xFFFFF8F2),
        keyTextColor = Color(0xFF211A14),
        secondaryTextColor = Color(0xFF786858),
        keyBorderColor = Color(0xFFD8CBB7),
        popupBg = Color(0xFF2A2018),
        popupTextColor = Color(0xFFFCD9B6)
    )

    val CYBER_GLASS = KeyboardThemeSpec(
        id = "cyber_glass",
        nameAr = "زجاجي نيون",
        subtitleAr = "داكن عصري بإطارات سماوية متوهجة",
        isDark = true,
        boardBg = Color(0xFF070B14),
        toolbarBg = Color(0xFF0D1424),
        keyBg = Color(0xFF131D33),
        keyPressedBg = Color(0xFF00E5FF),
        actionKeyBg = Color(0xFF0E1629),
        accentColor = Color(0xFF00E5FF),
        onAccentColor = Color(0xFF021C24),
        keyTextColor = Color(0xFFE8F9FF),
        secondaryTextColor = Color(0xFF7398B8),
        keyBorderColor = Color(0xFF1F3B5C),
        popupBg = Color(0xFF0C2438),
        popupTextColor = Color(0xFF80F2FF)
    )

    val MIDNIGHT_SAPPHIRE = KeyboardThemeSpec(
        id = "midnight_sapphire",
        nameAr = "ياقوت ليلي",
        subtitleAr = "أزرق كحلي فاخر بتوهج سماوي نقي",
        isDark = true,
        boardBg = Color(0xFF0B1120),
        toolbarBg = Color(0xFF111B31),
        keyBg = Color(0xFF1B2742),
        keyPressedBg = Color(0xFF38BDF8),
        actionKeyBg = Color(0xFF141E36),
        accentColor = Color(0xFF38BDF8),
        onAccentColor = Color(0xFF042233),
        keyTextColor = Color(0xFFF0F9FF),
        secondaryTextColor = Color(0xFF8AA4C8),
        keyBorderColor = Color(0xFF283A61),
        popupBg = Color(0xFF0E2C47),
        popupTextColor = Color(0xFF7DD3FC)
    )

    val DESERT_SAND = KeyboardThemeSpec(
        id = "desert_sand",
        nameAr = "رمال عربية",
        subtitleAr = "نهاري دافئ بلون الرمال والبرونز",
        isDark = false,
        boardBg = Color(0xFFEDE6DA),
        toolbarBg = Color(0xFFE3D9C9),
        keyBg = Color(0xFFFDFBF7),
        keyPressedBg = Color(0xFFB45309),
        actionKeyBg = Color(0xFFDFD4C2),
        accentColor = Color(0xFFB45309),
        onAccentColor = Color(0xFFFFFBEB),
        keyTextColor = Color(0xFF271E16),
        secondaryTextColor = Color(0xFF756555),
        keyBorderColor = Color(0xFFD5C8B3),
        popupBg = Color(0xFF2E2218),
        popupTextColor = Color(0xFFFDE68A)
    )

    val ROYAL_AMETHYST = KeyboardThemeSpec(
        id = "royal_amethyst",
        nameAr = "جمشت ملكي",
        subtitleAr = "داكن أنيق بدرجات البنفسجي الحريري",
        isDark = true,
        boardBg = Color(0xFF120E1D),
        toolbarBg = Color(0xFF1B152C),
        keyBg = Color(0xFF261F3D),
        keyPressedBg = Color(0xFFA78BFA),
        actionKeyBg = Color(0xFF1D1731),
        accentColor = Color(0xFFA78BFA),
        onAccentColor = Color(0xFF1D0E3D),
        keyTextColor = Color(0xFFF5F3FF),
        secondaryTextColor = Color(0xFFA89CC8),
        keyBorderColor = Color(0xFF392F59),
        popupBg = Color(0xFF302352),
        popupTextColor = Color(0xFFDDD6FE)
    )

    val NORDIC_FROST = KeyboardThemeSpec(
        id = "nordic_frost",
        nameAr = "فولاذ نقي",
        subtitleAr = "فاتح عصري عالي الوضوح للقراءة",
        isDark = false,
        boardBg = Color(0xFFE6ECF3),
        toolbarBg = Color(0xFFDCE4EE),
        keyBg = Color(0xFFFFFFFF),
        keyPressedBg = Color(0xFF2563EB),
        actionKeyBg = Color(0xFFD3DDE9),
        accentColor = Color(0xFF2563EB),
        onAccentColor = Color(0xFFFFFFFF),
        keyTextColor = Color(0xFF0F172A),
        secondaryTextColor = Color(0xFF5A6B82),
        keyBorderColor = Color(0xFFC8D4E3),
        popupBg = Color(0xFF1E293B),
        popupTextColor = Color(0xFF93C5FD)
    )

    val CARBON_AMBER = KeyboardThemeSpec(
        id = "carbon_amber",
        nameAr = "كربون كهرماني",
        subtitleAr = "أسود OLED موفر للطاقة بلمسة ذهبية",
        isDark = true,
        boardBg = Color(0xFF050506),
        toolbarBg = Color(0xFF0E0E11),
        keyBg = Color(0xFF18181D),
        keyPressedBg = Color(0xFFF59E0B),
        actionKeyBg = Color(0xFF111115),
        accentColor = Color(0xFFF59E0B),
        onAccentColor = Color(0xFF241602),
        keyTextColor = Color(0xFFFEFCE8),
        secondaryTextColor = Color(0xFF9C9382),
        keyBorderColor = Color(0xFF2A2A32),
        popupBg = Color(0xFF2E2208),
        popupTextColor = Color(0xFFFCD34D)
    )

    val allThemes: List<KeyboardThemeSpec> = listOf(
        SABAEAN_GOLD,
        OBSIDIAN_EMERALD,
        AMOLED_PURE,
        CLINICAL_TEAL,
        CLINICAL_LIGHT,
        WARM_PAPER,
        CYBER_GLASS,
        MIDNIGHT_SAPPHIRE,
        DESERT_SAND,
        ROYAL_AMETHYST,
        NORDIC_FROST,
        CARBON_AMBER
    )

    fun byId(id: String): KeyboardThemeSpec =
        allThemes.firstOrNull { it.id == id } ?: OBSIDIAN_EMERALD
}
