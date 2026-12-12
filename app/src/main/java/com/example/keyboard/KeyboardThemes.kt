package com.example.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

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
        OBSIDIAN_EMERALD,
        MIDNIGHT_SAPPHIRE,
        DESERT_SAND,
        ROYAL_AMETHYST,
        NORDIC_FROST,
        CARBON_AMBER
    )

    fun byId(id: String): KeyboardThemeSpec =
        allThemes.firstOrNull { it.id == id } ?: OBSIDIAN_EMERALD
}
