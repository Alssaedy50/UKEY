package com.example.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.util.Calendar

enum class KeyShapeStyle(val id: String, val labelAr: String) {
    SCULPTED_CUBE_3D("sculpted_cube_3d", "مكعب 3D حقيقي"),
    CLASSIC("classic", "كلاسيكي"),
    SHARP_SQUARE("sharp_square", "مربّع حاد"),
    ROUNDED("rounded", "دائري ناعم"),
    SOFT_PILL("soft_pill", "كبسولة ناعمة"),
    TACTILE_3D("tactile_3d", "ثلاثي الأبعاد"),
    GLASS("glass", "زجاجي شفاف"),
    NEON_OUTLINE("neon_outline", "إطار متوهج"),
    BORDERLESS("borderless", "بلا حدود"),
    CIRCLE("circle", "دائري كامل"),
    HEXAGON("hexagon", "سداسي هندسي"),
    CHAMFERED("chamfered", "مشطوف الحواف");

    companion object {
        fun fromId(id: String?): KeyShapeStyle =
            entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

enum class KeyMaterialFinish(val id: String, val labelAr: String) {
    STANDARD("standard", "قياسي ناعم"),
    PLUSH_FUR("plush_fur", "فرو قطني"),
    FROSTED_GLASS("frosted_glass", "زجاج مصنفر"),
    BRUSHED_METAL("brushed_metal", "معدن مصقول"),
    CARBON_WEAVE("carbon_weave", "كربون مخطط"),
    PAPER_GRAIN("paper_grain", "ورق حبيبي");

    companion object {
        fun fromId(id: String?): KeyMaterialFinish =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

enum class KeySoundStyle(val id: String, val labelAr: String) {
    SAMSUNG("samsung", "سامسونج"),
    MECHANICAL("mechanical", "ميكانيكي ناعم"),
    LUBED_THOCK("lubed_thock", "ميكانيكي مدهون"),
    TYPEWRITER("typewriter", "آلة كاتبة"),
    WATER("water", "قطرة ماء"),
    WOOD("wood", "خشبي دافئ"),
    TASBIH("tasbih", "مسبحة خشبية"),
    REED_PEN("reed_pen", "قلم قصب"),
    STONE_CHISEL("stone_chisel", "نقش المسند"),
    MEDICAL("medical", "نبض طبي هادئ"),
    FEMTO_LASER("femto_laser", "ليزر فيمتو"),
    BIO_NANO_VALVE("bio_nano_valve", "صمام نانو"),
    CRYO_MRI("cryo_mri", "رنين مغناطيسي"),
    BIOSENSOR_TELEMETRY("biosensor_telemetry", "مستشعر حيوي"),
    ULTRASOUND_GEL("ultrasound_gel", "موجات صوتية"),
    OBSIDIAN_PULSE("obsidian_pulse", "نبض أوبسيديان"),
    LIQUID_QUARTZ("liquid_quartz", "كوارتز سائل"),
    ALABASTER_BASALT("alabaster_basalt", "مرمر وبازلت"),
    VELVET_PLASMA("velvet_plasma", "بلازما مخملية"),
    OUD_PEARL("oud_pearl", "عود ولؤلؤ");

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

    val ROYAL_EMERALD = KeyboardThemeSpec(
        id = "royal_emerald",
        nameAr = "زمرد ملكي",
        subtitleAr = "أخضر غابة عميق بلمسات ذهبية فاخرة",
        isDark = true,
        boardBg = Color(0xFF07130E),
        toolbarBg = Color(0xFF0C1F17),
        keyBg = Color(0xFF132D22),
        keyPressedBg = Color(0xFFD4AF37),
        actionKeyBg = Color(0xFF0E241B),
        accentColor = Color(0xFFD4AF37),
        onAccentColor = Color(0xFF1B1402),
        keyTextColor = Color(0xFFECFDF5),
        secondaryTextColor = Color(0xFF8AB5A2),
        keyBorderColor = Color(0xFF1E4434),
        popupBg = Color(0xFF1B3A2C),
        popupTextColor = Color(0xFFFDE68A)
    )

    val MIDNIGHT_ROSE = KeyboardThemeSpec(
        id = "midnight_rose",
        nameAr = "وردي ليلي",
        subtitleAr = "فحمي دافئ بلمسة وردية ناعمة",
        isDark = true,
        boardBg = Color(0xFF130D12),
        toolbarBg = Color(0xFF1C131B),
        keyBg = Color(0xFF281C26),
        keyPressedBg = Color(0xFFF472B6),
        actionKeyBg = Color(0xFF20151E),
        accentColor = Color(0xFFF472B6),
        onAccentColor = Color(0xFF2E081B),
        keyTextColor = Color(0xFFFDF2F8),
        secondaryTextColor = Color(0xFFB58EA4),
        keyBorderColor = Color(0xFF3E2A3B),
        popupBg = Color(0xFF381F32),
        popupTextColor = Color(0xFFFBCFE8)
    )

    val TITANIUM_SLATE = KeyboardThemeSpec(
        id = "titanium_slate",
        nameAr = "تيتانيوم معدني",
        subtitleAr = "رمادي معدني مصقول بلمسة جليدية",
        isDark = true,
        boardBg = Color(0xFF111317),
        toolbarBg = Color(0xFF181B21),
        keyBg = Color(0xFF232730),
        keyPressedBg = Color(0xFF94A3B8),
        actionKeyBg = Color(0xFF1B1F27),
        accentColor = Color(0xFF94A3B8),
        onAccentColor = Color(0xFF0F172A),
        keyTextColor = Color(0xFFF1F5F9),
        secondaryTextColor = Color(0xFF94A3B8),
        keyBorderColor = Color(0xFF333947),
        popupBg = Color(0xFF272D38),
        popupTextColor = Color(0xFFE2E8F0)
    )

    val CRIMSON_OBSIDIAN = KeyboardThemeSpec(
        id = "crimson_obsidian",
        nameAr = "ياقوت قرمزي",
        subtitleAr = "أسود مطفي بلمسة قرمزية جريئة",
        isDark = true,
        boardBg = Color(0xFF0D080A),
        toolbarBg = Color(0xFF160E11),
        keyBg = Color(0xFF221519),
        keyPressedBg = Color(0xFFF43F5E),
        actionKeyBg = Color(0xFF1A1013),
        accentColor = Color(0xFFF43F5E),
        onAccentColor = Color(0xFFFFFFFF),
        keyTextColor = Color(0xFFFFF1F2),
        secondaryTextColor = Color(0xFFB48790),
        keyBorderColor = Color(0xFF3A2229),
        popupBg = Color(0xFF38141E),
        popupTextColor = Color(0xFFFDA4AF)
    )

    val SOFT_LAVENDER = KeyboardThemeSpec(
        id = "soft_lavender",
        nameAr = "لافندر هادئ",
        subtitleAr = "نهاري ناعم بدرجات الخزامى المريحة",
        isDark = false,
        boardBg = Color(0xFFEEEAF6),
        toolbarBg = Color(0xFFE4DEF0),
        keyBg = Color(0xFFFFFFFF),
        keyPressedBg = Color(0xFF7C3AED),
        actionKeyBg = Color(0xFFDAD2EA),
        accentColor = Color(0xFF7C3AED),
        onAccentColor = Color(0xFFFFFFFF),
        keyTextColor = Color(0xFF1E1633),
        secondaryTextColor = Color(0xFF6B5E8A),
        keyBorderColor = Color(0xFFD0C5E4),
        popupBg = Color(0xFF2E1065),
        popupTextColor = Color(0xFFDDD6FE)
    )

    val MATCHA_CREAM = KeyboardThemeSpec(
        id = "matcha_cream",
        nameAr = "ماتشا كريمي",
        subtitleAr = "كريمي دافئ بلمسات خضراء طبيعية هادئة",
        isDark = false,
        boardBg = Color(0xFFECF0E8),
        toolbarBg = Color(0xFFE1E8DC),
        keyBg = Color(0xFFFCFDFB),
        keyPressedBg = Color(0xFF3F6212),
        actionKeyBg = Color(0xFFD8E2D1),
        accentColor = Color(0xFF3F6212),
        onAccentColor = Color(0xFFFFFFFF),
        keyTextColor = Color(0xFF1A2413),
        secondaryTextColor = Color(0xFF5D6E52),
        keyBorderColor = Color(0xFFC9D6C0),
        popupBg = Color(0xFF1A2E05),
        popupTextColor = Color(0xFFD9F99D)
    )

    data class AccentSwatch(val hex: String, val labelAr: String, val color: Color, val onColor: Color)

    val accentSwatches: List<AccentSwatch> = listOf(
        AccentSwatch("", "افتراضي", Color(0xFF64748B), Color.White),
        AccentSwatch("#10B981", "زمردي", Color(0xFF10B981), Color(0xFF04261B)),
        AccentSwatch("#D4AF37", "ذهبي", Color(0xFFD4AF37), Color(0xFF1E1603)),
        AccentSwatch("#38BDF8", "سماوي", Color(0xFF38BDF8), Color(0xFF042233)),
        AccentSwatch("#2563EB", "ملكي", Color(0xFF2563EB), Color.White),
        AccentSwatch("#A78BFA", "بنفسجي", Color(0xFFA78BFA), Color(0xFF1D0E3D)),
        AccentSwatch("#F43F5E", "قرمزي", Color(0xFFF43F5E), Color.White),
        AccentSwatch("#F59E0B", "عنبري", Color(0xFFF59E0B), Color(0xFF241602)),
        AccentSwatch("#14B8A6", "فيروزي", Color(0xFF14B8A6), Color(0xFF032320)),
        AccentSwatch("#EC4899", "وردي", Color(0xFFEC4899), Color.White)
    )

    val CUBE_OBSIDIAN_GOLD = KeyboardThemeSpec(
        id = "cube_obsidian_gold",
        nameAr = "مكعبات السبج والذهب 3D",
        subtitleAr = "مكعبات سبج مطفية ثلاثية الأبعاد بحروف ذهبية وزر إدخال ذهبي",
        isDark = true,
        boardBg = Color(0xFF0D0C0B),
        toolbarBg = Color(0xFF151311),
        keyBg = Color(0xFF211E1B),
        keyPressedBg = Color(0xFFD4AF37),
        actionKeyBg = Color(0xFF191714),
        accentColor = Color(0xFFD4AF37),
        onAccentColor = Color(0xFF1E1603),
        keyTextColor = Color(0xFFEBD089),
        secondaryTextColor = Color(0xFFA6905A),
        keyBorderColor = Color(0xFF3A3327),
        popupBg = Color(0xFF241E14),
        popupTextColor = Color(0xFFFDE68A)
    )

    val CUBE_FROSTED_CRYSTAL = KeyboardThemeSpec(
        id = "cube_frosted_crystal",
        nameAr = "مكعبات الكريستال الثلجي 3D",
        subtitleAr = "مكعبات زجاجية شفافة ثلاثية الأبعاد بتوهج سماوي سفلي",
        isDark = true,
        boardBg = Color(0xFF0B1117),
        toolbarBg = Color(0xFF0E151D),
        keyBg = Color(0xFF1E293B),
        keyPressedBg = Color(0xFF38BDF8),
        actionKeyBg = Color(0xFF151F2E),
        accentColor = Color(0xFF38BDF8),
        onAccentColor = Color(0xFFFFFFFF),
        keyTextColor = Color(0xFFF8FAFC),
        secondaryTextColor = Color(0xFF94A3B8),
        keyBorderColor = Color(0xFF38BDF8),
        popupBg = Color(0xFF0F172A),
        popupTextColor = Color(0xFFE0F2FE)
    )

    val CUBE_WARM_CERAMIC = KeyboardThemeSpec(
        id = "cube_warm_ceramic",
        nameAr = "مكعبات الخزف والخشب 3D",
        subtitleAr = "مكعبات خزفية كريمية ناعمة ثلاثية الأبعاد على قاعدة خشب دافئة",
        isDark = false,
        boardBg = Color(0xFFD8CBB6),
        toolbarBg = Color(0xFFCEBFA7),
        keyBg = Color(0xFFF8F3E9),
        keyPressedBg = Color(0xFFC26A46),
        actionKeyBg = Color(0xFFE7DBC8),
        accentColor = Color(0xFFC26A46),
        onAccentColor = Color(0xFFFFFBF7),
        keyTextColor = Color(0xFF2E1F17),
        secondaryTextColor = Color(0xFF7B6556),
        keyBorderColor = Color(0xFFCBBBA2),
        popupBg = Color(0xFF33231A),
        popupTextColor = Color(0xFFFDE2CE)
    )

    val CUBE_CARBON_EMERALD = KeyboardThemeSpec(
        id = "cube_carbon_emerald",
        nameAr = "مكعبات الكربون والنيون 3D",
        subtitleAr = "مكعبات كربونية داكنة ثلاثية الأبعاد بتوهج زمردي محيطي",
        isDark = true,
        boardBg = Color(0xFF040706),
        toolbarBg = Color(0xFF09100D),
        keyBg = Color(0xFF171E1B),
        keyPressedBg = Color(0xFF10B981),
        actionKeyBg = Color(0xFF101613),
        accentColor = Color(0xFF10B981),
        onAccentColor = Color(0xFF032117),
        keyTextColor = Color(0xFFEAFEF4),
        secondaryTextColor = Color(0xFF72B89B),
        keyBorderColor = Color(0xFF10B981),
        popupBg = Color(0xFF0A291F),
        popupTextColor = Color(0xFF6EE7B7)
    )

    val GBOARD_CLEAN_LIGHT = KeyboardThemeSpec(
        id = "gboard_clean_light",
        nameAr = "أبيض عصري (Gboard)",
        subtitleAr = "ثيم نهاري نقي بأزرار بيضاء ناصعة ولمسات زرقاء هادئة",
        isDark = false,
        boardBg = Color(0xFFF0F2F6),
        toolbarBg = Color(0xFFF0F2F6),
        keyBg = Color(0xFFFFFFFF),
        keyPressedBg = Color(0xFFD3E3FD),
        actionKeyBg = Color(0xFFDCE6F7),
        accentColor = Color(0xFFD3E3FD),
        onAccentColor = Color(0xFF1B1F24),
        keyTextColor = Color(0xFF1B1F24),
        secondaryTextColor = Color(0xFF5E6673),
        keyBorderColor = Color(0xFFDFE4EC),
        popupBg = Color(0xFFFFFFFF),
        popupTextColor = Color(0xFF1B1F24)
    )

    val CIRCADIAN_LIVING = KeyboardThemeSpec(
        id = "circadian_living",
        nameAr = "الحي التلقائي (حسب الوقت)",
        subtitleAr = "يتدرج تلقائياً: فجر دافئ، نهار واضح، غروب برونزي، وليل AMOLED",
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

    fun resolveCircadianPalette(hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): KeyboardThemeSpec {
        return when (hour24) {
            in 5..10 -> WARM_PAPER
            in 11..16 -> CLINICAL_LIGHT
            in 17..20 -> SABAEAN_GOLD
            else -> AMOLED_PURE
        }
    }

    fun applyStealthPrivacy(base: KeyboardThemeSpec): KeyboardThemeSpec {
        return base.copy(
            isDark = true,
            boardBg = Color(0xFF060607),
            toolbarBg = Color(0xFF0A0A0C),
            keyBg = Color(0xFF111214),
            keyPressedBg = Color(0xFF111214),
            actionKeyBg = Color(0xFF0D0E10),
            accentColor = Color(0xFF3A3F45),
            onAccentColor = Color(0xFF8A9099),
            keyTextColor = Color(0xFF5D636C),
            secondaryTextColor = Color(0xFF373B42),
            keyBorderColor = Color(0xFF1A1C20),
            popupBg = Color(0xFF111214),
            popupTextColor = Color(0xFF5D636C)
        )
    }

    fun applyMusnadMood(base: KeyboardThemeSpec): KeyboardThemeSpec {
        val gold = Color(0xFFD4AF37)
        return base.copy(
            accentColor = gold,
            keyPressedBg = gold,
            onAccentColor = Color(0xFF1E1603)
        )
    }

    fun is3DCubeTheme(themeId: String): Boolean = themeId.startsWith("cube_")

    val allThemes: List<KeyboardThemeSpec> = listOf(
        GBOARD_CLEAN_LIGHT,
        CIRCADIAN_LIVING,
        CUBE_OBSIDIAN_GOLD,
        CUBE_FROSTED_CRYSTAL,
        CUBE_WARM_CERAMIC,
        CUBE_CARBON_EMERALD,
        SABAEAN_GOLD,
        OBSIDIAN_EMERALD,
        AMOLED_PURE,
        ROYAL_EMERALD,
        CLINICAL_TEAL,
        CLINICAL_LIGHT,
        WARM_PAPER,
        DESERT_SAND,
        MATCHA_CREAM,
        SOFT_LAVENDER,
        NORDIC_FROST,
        CYBER_GLASS,
        MIDNIGHT_SAPPHIRE,
        ROYAL_AMETHYST,
        MIDNIGHT_ROSE,
        CRIMSON_OBSIDIAN,
        TITANIUM_SLATE,
        CARBON_AMBER
    )

    fun byId(id: String): KeyboardThemeSpec =
        allThemes.firstOrNull { it.id == id } ?: OBSIDIAN_EMERALD

    fun resolve(themeId: String, customAccentHex: String): KeyboardThemeSpec {
        val base = if (themeId == CIRCADIAN_LIVING.id) resolveCircadianPalette() else byId(themeId)
        if (customAccentHex.isBlank()) return base
        val swatch = accentSwatches.firstOrNull { it.hex.equals(customAccentHex, ignoreCase = true) }
            ?: return base
        return base.copy(
            accentColor = swatch.color,
            keyPressedBg = swatch.color,
            onAccentColor = swatch.onColor
        )
    }
}
