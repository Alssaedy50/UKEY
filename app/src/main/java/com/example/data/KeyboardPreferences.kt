package com.example.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.crypto.CipherArmorMode
import com.example.keyboard.KeyHeightPreset
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardThemes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.File

private val Context.deviceProtectedSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "shield_keyboard_direct_boot_prefs"
)

/**
 * إعدادات الواجهة والمظهر غير الحساسة المخزنة في Device-Protected Storage
 * لضمان عمل لوحة المفاتيح الأساسية وتصميمها وثيمها بسلاسة في وضع Direct Boot بعد إعادة التشغيل.
 */
data class KeyboardSettings(
    val themeId: String = KeyboardThemes.OBSIDIAN_EMERALD.id,
    val defaultLanguage: KeyboardLanguage = KeyboardLanguage.ARABIC,
    val showNumberRow: Boolean = true,
    val keyPopupPreview: Boolean = true,
    val hapticFeedback: Boolean = true,
    val keyHeightPreset: KeyHeightPreset = KeyHeightPreset.STANDARD,
    val screenShieldEnabled: Boolean = true,
    val defaultArmorMode: CipherArmorMode = CipherArmorMode.STANDARD,
    val optionalClipboardAutoDeleteMinutes: Int = 60,
    val clearSystemClipboardAfterEncryptedSave: Boolean = false,
    val soundEnabled: Boolean = false,
    val soundStyleId: String = "mechanical",
    val soundVolumePercent: Int = 75,
    val respectSystemSilentMode: Boolean = true,
    val soundPitchProfile: String = "balanced",
    val keyShapeId: String = "classic",
    val medicalPackEnabled: Boolean = false,
    val suggestionsEnabled: Boolean = true,
    val translatorEnabled: Boolean = true,
    val keyboardFontId: String = "cairo",
    val customKeyHeightDp: Int = 0,
    val arabicLayoutId: String = "gboard",
    val keyHorizontalGapDp: Int = 2,
    val keyVerticalGapDp: Int = 2,
    val keyCornerRadiusDp: Int = -1,
    val keyBorderWidthDp: Int = 1,
    val keyFontSizeSp: Int = 19,
    val customAccentHex: String = "",
    val cornerHintMode: String = "all",
    val showArabicDiacriticsKey: Boolean = false,
    val keyMaterialFinishId: String = "standard",
    val stealthPrivacyMode: Boolean = false,
    val ghostKeysMode: Boolean = false,
    val neighborLightRipple: Boolean = true,
    val gyroLightingEnabled: Boolean = true,
    val glowIntensityLevel: Int = 2,
    val illuminatedKeyboardMode: Boolean = false,
    val boardBackgroundId: String = "theme",
    val arabicStyleModeId: String = "normal",
    val boardBackgroundVersion: Long = 0L
)

class KeyboardPreferencesRepository(context: Context) {

    companion object {
        @Volatile
        private var cachedSafeContext: Context? = null

        private fun resolveSafeContext(context: Context): Context {
            return cachedSafeContext ?: synchronized(this) {
                cachedSafeContext ?: (
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        context.applicationContext.createDeviceProtectedStorageContext()
                    } else {
                        context.applicationContext
                    }
                ).also { cachedSafeContext = it }
            }
        }

        fun customBackgroundFile(context: Context): File =
            File(resolveSafeContext(context).filesDir, "custom_kb_bg.jpg")
    }

    private val safeContext: Context = resolveSafeContext(context)

    suspend fun currentSettings(): KeyboardSettings = settingsFlow.first()

    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val DEFAULT_LANG = stringPreferencesKey("default_lang")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val KEY_POPUP = booleanPreferencesKey("key_popup")
        val HAPTIC = booleanPreferencesKey("haptic")
        val KEY_HEIGHT = stringPreferencesKey("key_height")
        val SCREEN_SHIELD = booleanPreferencesKey("screen_shield")
        val ARMOR_MODE = stringPreferencesKey("armor_mode")
        val OPTIONAL_CLIP_AUTO_DELETE_MIN = intPreferencesKey("optional_clip_auto_delete_min")
        val CLEAR_SYS_CLIP_AFTER_ENC_SAVE = booleanPreferencesKey("clear_sys_clip_after_enc_save")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val SOUND_STYLE_ID = stringPreferencesKey("sound_style_id")
        val SOUND_VOLUME_PERCENT = intPreferencesKey("sound_volume_percent")
        val RESPECT_SYSTEM_SILENT_MODE = booleanPreferencesKey("respect_system_silent_mode")
        val SOUND_PITCH_PROFILE = stringPreferencesKey("sound_pitch_profile")
        val KEY_SHAPE_ID = stringPreferencesKey("key_shape_id")
        val MEDICAL_PACK_ENABLED = booleanPreferencesKey("medical_pack_enabled")
        val SUGGESTIONS_ENABLED = booleanPreferencesKey("suggestions_enabled")
        val TRANSLATOR_ENABLED = booleanPreferencesKey("translator_enabled")
        val KEYBOARD_FONT_ID = stringPreferencesKey("keyboard_font_id")
        val CUSTOM_KEY_HEIGHT_DP = intPreferencesKey("custom_key_height_dp")
        val ARABIC_LAYOUT_ID = stringPreferencesKey("arabic_layout_id")
        val KEY_H_GAP_DP = intPreferencesKey("key_h_gap_dp")
        val KEY_V_GAP_DP = intPreferencesKey("key_v_gap_dp")
        val KEY_CORNER_RADIUS_DP = intPreferencesKey("key_corner_radius_dp")
        val KEY_BORDER_WIDTH_DP = intPreferencesKey("key_border_width_dp")
        val KEY_FONT_SIZE_SP = intPreferencesKey("key_font_size_sp")
        val CUSTOM_ACCENT_HEX = stringPreferencesKey("custom_accent_hex")
        val CORNER_HINT_MODE = stringPreferencesKey("corner_hint_mode")
        val SHOW_ARABIC_DIACRITICS_KEY = booleanPreferencesKey("show_arabic_diacritics_key")
        val KEY_MATERIAL_FINISH_ID = stringPreferencesKey("key_material_finish_id")
        val STEALTH_PRIVACY_MODE = booleanPreferencesKey("stealth_privacy_mode")
        val GHOST_KEYS_MODE = booleanPreferencesKey("ghost_keys_mode")
        val NEIGHBOR_LIGHT_RIPPLE = booleanPreferencesKey("neighbor_light_ripple")
        val GYRO_LIGHTING_ENABLED = booleanPreferencesKey("gyro_lighting_enabled")
        val GLOW_INTENSITY_LEVEL = intPreferencesKey("glow_intensity_level")
        val ILLUMINATED_KEYBOARD_MODE = booleanPreferencesKey("illuminated_keyboard_mode")
        val BOARD_BACKGROUND_ID = stringPreferencesKey("board_background_id")
        val ARABIC_STYLE_MODE_ID = stringPreferencesKey("arabic_style_mode_id")
        val BOARD_BACKGROUND_VERSION = longPreferencesKey("board_background_version")
    }

    val settingsFlow: Flow<KeyboardSettings> = safeContext.deviceProtectedSettingsStore.data.map { prefs ->
        KeyboardSettings(
            themeId = prefs[Keys.THEME_ID] ?: KeyboardThemes.OBSIDIAN_EMERALD.id,
            defaultLanguage = KeyboardLanguage.fromId(prefs[Keys.DEFAULT_LANG]),
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: true,
            keyPopupPreview = prefs[Keys.KEY_POPUP] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC] ?: true,
            keyHeightPreset = KeyHeightPreset.fromId(prefs[Keys.KEY_HEIGHT]),
            screenShieldEnabled = prefs[Keys.SCREEN_SHIELD] ?: true,
            defaultArmorMode = CipherArmorMode.entries.firstOrNull {
                it.id == prefs[Keys.ARMOR_MODE]
            } ?: CipherArmorMode.STANDARD,
            optionalClipboardAutoDeleteMinutes = prefs[Keys.OPTIONAL_CLIP_AUTO_DELETE_MIN] ?: 60,
            clearSystemClipboardAfterEncryptedSave = prefs[Keys.CLEAR_SYS_CLIP_AFTER_ENC_SAVE] ?: false,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
            soundStyleId = prefs[Keys.SOUND_STYLE_ID] ?: "mechanical",
            soundVolumePercent = (prefs[Keys.SOUND_VOLUME_PERCENT] ?: 75).coerceIn(15, 100),
            respectSystemSilentMode = prefs[Keys.RESPECT_SYSTEM_SILENT_MODE] ?: true,
            soundPitchProfile = prefs[Keys.SOUND_PITCH_PROFILE] ?: "balanced",
            keyShapeId = prefs[Keys.KEY_SHAPE_ID] ?: "classic",
            medicalPackEnabled = prefs[Keys.MEDICAL_PACK_ENABLED] ?: false,
            suggestionsEnabled = prefs[Keys.SUGGESTIONS_ENABLED] ?: true,
            translatorEnabled = prefs[Keys.TRANSLATOR_ENABLED] ?: true,
            keyboardFontId = prefs[Keys.KEYBOARD_FONT_ID] ?: "cairo",
            customKeyHeightDp = prefs[Keys.CUSTOM_KEY_HEIGHT_DP] ?: 0,
            arabicLayoutId = prefs[Keys.ARABIC_LAYOUT_ID] ?: "gboard",
            keyHorizontalGapDp = prefs[Keys.KEY_H_GAP_DP] ?: 2,
            keyVerticalGapDp = prefs[Keys.KEY_V_GAP_DP] ?: 2,
            keyCornerRadiusDp = prefs[Keys.KEY_CORNER_RADIUS_DP] ?: -1,
            keyBorderWidthDp = prefs[Keys.KEY_BORDER_WIDTH_DP] ?: 1,
            keyFontSizeSp = prefs[Keys.KEY_FONT_SIZE_SP] ?: 19,
            customAccentHex = prefs[Keys.CUSTOM_ACCENT_HEX] ?: "",
            cornerHintMode = prefs[Keys.CORNER_HINT_MODE] ?: "all",
            showArabicDiacriticsKey = prefs[Keys.SHOW_ARABIC_DIACRITICS_KEY] ?: false,
            keyMaterialFinishId = prefs[Keys.KEY_MATERIAL_FINISH_ID] ?: "standard",
            stealthPrivacyMode = prefs[Keys.STEALTH_PRIVACY_MODE] ?: false,
            ghostKeysMode = prefs[Keys.GHOST_KEYS_MODE] ?: false,
            neighborLightRipple = prefs[Keys.NEIGHBOR_LIGHT_RIPPLE] ?: true,
            gyroLightingEnabled = prefs[Keys.GYRO_LIGHTING_ENABLED] ?: true,
            glowIntensityLevel = (prefs[Keys.GLOW_INTENSITY_LEVEL] ?: 2).coerceIn(0, 3),
            illuminatedKeyboardMode = prefs[Keys.ILLUMINATED_KEYBOARD_MODE] ?: false,
            boardBackgroundId = prefs[Keys.BOARD_BACKGROUND_ID] ?: "theme",
            arabicStyleModeId = prefs[Keys.ARABIC_STYLE_MODE_ID] ?: "normal",
            boardBackgroundVersion = prefs[Keys.BOARD_BACKGROUND_VERSION] ?: 0L
        )
    }

    suspend fun updateTheme(themeId: String) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.THEME_ID] = themeId }
    }

    suspend fun updateDefaultLanguage(language: KeyboardLanguage) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.DEFAULT_LANG] = language.id }
    }

    suspend fun updateShowNumberRow(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.SHOW_NUMBER_ROW] = enabled }
    }

    suspend fun updateKeyPopupPreview(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_POPUP] = enabled }
    }

    suspend fun updateHapticFeedback(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.HAPTIC] = enabled }
    }

    suspend fun updateKeyHeight(preset: KeyHeightPreset) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_HEIGHT] = preset.id }
    }

    suspend fun updateScreenShield(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.SCREEN_SHIELD] = enabled }
    }

    suspend fun updateDefaultArmorMode(mode: CipherArmorMode) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.ARMOR_MODE] = mode.id }
    }

    suspend fun updateOptionalClipboardAutoDeleteMinutes(minutes: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.OPTIONAL_CLIP_AUTO_DELETE_MIN] = minutes }
    }

    suspend fun updateClearSystemClipboardAfterEncryptedSave(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.CLEAR_SYS_CLIP_AFTER_ENC_SAVE] = enabled }
    }

    suspend fun updateSoundEnabled(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun updateSoundStyle(soundStyleId: String) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.SOUND_STYLE_ID] = soundStyleId }
    }

    suspend fun updateSoundVolumePercent(percent: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.SOUND_VOLUME_PERCENT] = percent.coerceIn(15, 100) }
    }

    suspend fun updateRespectSystemSilentMode(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.RESPECT_SYSTEM_SILENT_MODE] = enabled }
    }

    suspend fun updateSoundPitchProfile(profile: String) {
        val clean = if (profile in setOf("deep", "balanced", "crisp")) profile else "balanced"
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.SOUND_PITCH_PROFILE] = clean }
    }

    suspend fun updateKeyShape(keyShapeId: String) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_SHAPE_ID] = keyShapeId }
    }

    suspend fun updateMedicalPackEnabled(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.MEDICAL_PACK_ENABLED] = enabled }
    }

    suspend fun updateSuggestionsEnabled(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.SUGGESTIONS_ENABLED] = enabled }
    }

    suspend fun updateTranslatorEnabled(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.TRANSLATOR_ENABLED] = enabled }
    }

    suspend fun updateKeyboardFont(fontId: String) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEYBOARD_FONT_ID] = fontId }
    }

    suspend fun updateCustomKeyHeightDp(heightDp: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.CUSTOM_KEY_HEIGHT_DP] = heightDp }
    }

    suspend fun updateArabicLayout(layoutId: String) {
        safeContext.deviceProtectedSettingsStore.edit {
            it[Keys.ARABIC_LAYOUT_ID] = layoutId
            if (layoutId == com.example.keyboard.ArabicLayoutPreset.DOTLESS_ARABIC.id) {
                it[Keys.ARABIC_STYLE_MODE_ID] = "normal"
            }
        }
    }

    suspend fun updateKeyHorizontalGapDp(gapDp: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_H_GAP_DP] = gapDp.coerceIn(0, 6) }
    }

    suspend fun updateKeyVerticalGapDp(gapDp: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_V_GAP_DP] = gapDp.coerceIn(0, 6) }
    }

    suspend fun updateKeyCornerRadiusDp(radiusDp: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_CORNER_RADIUS_DP] = radiusDp.coerceIn(-1, 22) }
    }

    suspend fun updateKeyBorderWidthDp(widthDp: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_BORDER_WIDTH_DP] = widthDp.coerceIn(0, 3) }
    }

    suspend fun updateKeyFontSizeSp(sizeSp: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_FONT_SIZE_SP] = sizeSp.coerceIn(15, 24) }
    }

    suspend fun updateCustomAccentHex(hex: String) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.CUSTOM_ACCENT_HEX] = hex }
    }

    suspend fun updateCornerHintMode(mode: String) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.CORNER_HINT_MODE] = mode }
    }

    suspend fun updateShowArabicDiacriticsKey(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.SHOW_ARABIC_DIACRITICS_KEY] = enabled }
    }

    suspend fun updateKeyMaterialFinish(finishId: String) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.KEY_MATERIAL_FINISH_ID] = finishId }
    }

    suspend fun updateStealthPrivacyMode(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.STEALTH_PRIVACY_MODE] = enabled }
    }

    suspend fun updateGhostKeysMode(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.GHOST_KEYS_MODE] = enabled }
    }

    suspend fun updateNeighborLightRipple(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.NEIGHBOR_LIGHT_RIPPLE] = enabled }
    }

    suspend fun updateGyroLightingEnabled(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.GYRO_LIGHTING_ENABLED] = enabled }
    }

    suspend fun updateGlowIntensityLevel(level: Int) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.GLOW_INTENSITY_LEVEL] = level.coerceIn(0, 3) }
    }

    suspend fun updateIlluminatedKeyboardMode(enabled: Boolean) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.ILLUMINATED_KEYBOARD_MODE] = enabled }
    }

    suspend fun updateBoardBackgroundId(bgId: String) {
        safeContext.deviceProtectedSettingsStore.edit {
            it[Keys.BOARD_BACKGROUND_ID] = bgId
            it[Keys.BOARD_BACKGROUND_VERSION] = System.currentTimeMillis()
        }
    }

    suspend fun updateArabicStyleMode(modeId: String) {
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.ARABIC_STYLE_MODE_ID] = modeId.ifBlank { "normal" } }
    }

    suspend fun resetDesignDefaults() {
        safeContext.deviceProtectedSettingsStore.edit {
            it[Keys.CUSTOM_KEY_HEIGHT_DP] = 0
            it[Keys.KEY_HEIGHT] = KeyHeightPreset.STANDARD.id
            it[Keys.KEY_H_GAP_DP] = 2
            it[Keys.KEY_V_GAP_DP] = 2
            it[Keys.KEY_CORNER_RADIUS_DP] = -1
            it[Keys.KEY_BORDER_WIDTH_DP] = 1
            it[Keys.KEY_FONT_SIZE_SP] = 19
            it[Keys.KEY_SHAPE_ID] = "classic"
            it[Keys.CUSTOM_ACCENT_HEX] = ""
            it[Keys.CORNER_HINT_MODE] = "all"
            it[Keys.SHOW_ARABIC_DIACRITICS_KEY] = false
            it[Keys.KEY_MATERIAL_FINISH_ID] = "standard"
            it[Keys.STEALTH_PRIVACY_MODE] = false
            it[Keys.GHOST_KEYS_MODE] = false
            it[Keys.NEIGHBOR_LIGHT_RIPPLE] = true
            it[Keys.GYRO_LIGHTING_ENABLED] = true
            it[Keys.GLOW_INTENSITY_LEVEL] = 2
            it[Keys.ILLUMINATED_KEYBOARD_MODE] = false
            it[Keys.BOARD_BACKGROUND_ID] = "theme"
        }
    }

    suspend fun applyThemeRecipe(recipe: SavedThemeRecipe) {
        safeContext.deviceProtectedSettingsStore.edit {
            it[Keys.THEME_ID] = recipe.themeId
            it[Keys.CUSTOM_ACCENT_HEX] = recipe.customAccentHex
            it[Keys.BOARD_BACKGROUND_ID] = recipe.boardBackgroundId
            it[Keys.BOARD_BACKGROUND_VERSION] = System.currentTimeMillis()
            it[Keys.KEY_MATERIAL_FINISH_ID] = recipe.keyMaterialFinishId
            it[Keys.KEY_SHAPE_ID] = recipe.keyShapeId
            it[Keys.KEYBOARD_FONT_ID] = recipe.keyboardFontId
            it[Keys.ILLUMINATED_KEYBOARD_MODE] = recipe.illuminatedKeyboardMode
            it[Keys.GLOW_INTENSITY_LEVEL] = recipe.glowIntensityLevel.coerceIn(0, 3)
            it[Keys.GYRO_LIGHTING_ENABLED] = recipe.gyroLightingEnabled
            it[Keys.GHOST_KEYS_MODE] = recipe.ghostKeysMode
            it[Keys.NEIGHBOR_LIGHT_RIPPLE] = recipe.neighborLightRipple
            it[Keys.CUSTOM_KEY_HEIGHT_DP] = recipe.customKeyHeightDp
            it[Keys.KEY_H_GAP_DP] = recipe.keyHorizontalGapDp.coerceIn(0, 8)
            it[Keys.KEY_V_GAP_DP] = recipe.keyVerticalGapDp.coerceIn(0, 8)
            it[Keys.KEY_CORNER_RADIUS_DP] = recipe.keyCornerRadiusDp.coerceIn(-1, 24)
            it[Keys.KEY_BORDER_WIDTH_DP] = recipe.keyBorderWidthDp.coerceIn(0, 4)
            it[Keys.KEY_FONT_SIZE_SP] = recipe.keyFontSizeSp.coerceIn(13, 28)
            it[Keys.SOUND_ENABLED] = recipe.soundEnabled
            it[Keys.SOUND_STYLE_ID] = recipe.soundStyleId
            it[Keys.HAPTIC] = recipe.hapticFeedback
        }
    }

    suspend fun exportSettingsJson(): JSONObject {
        val s = currentSettings()
        return JSONObject().apply {
            put("themeId", s.themeId)
            put("defaultLanguage", s.defaultLanguage.id)
            put("showNumberRow", s.showNumberRow)
            put("keyPopupPreview", s.keyPopupPreview)
            put("hapticFeedback", s.hapticFeedback)
            put("keyHeightPreset", s.keyHeightPreset.id)
            put("screenShieldEnabled", s.screenShieldEnabled)
            put("defaultArmorMode", s.defaultArmorMode.id)
            put("optionalClipboardAutoDeleteMinutes", s.optionalClipboardAutoDeleteMinutes)
            put("clearSystemClipboardAfterEncryptedSave", s.clearSystemClipboardAfterEncryptedSave)
            put("soundEnabled", s.soundEnabled)
            put("soundStyleId", s.soundStyleId)
            put("soundVolumePercent", s.soundVolumePercent)
            put("respectSystemSilentMode", s.respectSystemSilentMode)
            put("soundPitchProfile", s.soundPitchProfile)
            put("keyShapeId", s.keyShapeId)
            put("medicalPackEnabled", s.medicalPackEnabled)
            put("suggestionsEnabled", s.suggestionsEnabled)
            put("translatorEnabled", s.translatorEnabled)
            put("keyboardFontId", s.keyboardFontId)
            put("customKeyHeightDp", s.customKeyHeightDp)
            put("arabicLayoutId", s.arabicLayoutId)
            put("keyHorizontalGapDp", s.keyHorizontalGapDp)
            put("keyVerticalGapDp", s.keyVerticalGapDp)
            put("keyCornerRadiusDp", s.keyCornerRadiusDp)
            put("keyBorderWidthDp", s.keyBorderWidthDp)
            put("keyFontSizeSp", s.keyFontSizeSp)
            put("customAccentHex", s.customAccentHex)
            put("cornerHintMode", s.cornerHintMode)
            put("showArabicDiacriticsKey", s.showArabicDiacriticsKey)
            put("keyMaterialFinishId", s.keyMaterialFinishId)
            put("stealthPrivacyMode", s.stealthPrivacyMode)
            put("ghostKeysMode", s.ghostKeysMode)
            put("neighborLightRipple", s.neighborLightRipple)
            put("gyroLightingEnabled", s.gyroLightingEnabled)
            put("glowIntensityLevel", s.glowIntensityLevel)
            put("illuminatedKeyboardMode", s.illuminatedKeyboardMode)
            put("boardBackgroundId", s.boardBackgroundId)
            put("arabicStyleModeId", s.arabicStyleModeId)
        }
    }

    suspend fun importSettingsJson(obj: JSONObject) {
        safeContext.deviceProtectedSettingsStore.edit { prefs ->
            if (obj.has("themeId")) prefs[Keys.THEME_ID] = obj.optString("themeId", KeyboardThemes.OBSIDIAN_EMERALD.id)
            if (obj.has("defaultLanguage")) prefs[Keys.DEFAULT_LANG] = KeyboardLanguage.fromId(obj.optString("defaultLanguage")).id
            if (obj.has("showNumberRow")) prefs[Keys.SHOW_NUMBER_ROW] = obj.optBoolean("showNumberRow", true)
            if (obj.has("keyPopupPreview")) prefs[Keys.KEY_POPUP] = obj.optBoolean("keyPopupPreview", true)
            if (obj.has("hapticFeedback")) prefs[Keys.HAPTIC] = obj.optBoolean("hapticFeedback", true)
            if (obj.has("keyHeightPreset")) prefs[Keys.KEY_HEIGHT] = KeyHeightPreset.fromId(obj.optString("keyHeightPreset")).id
            if (obj.has("screenShieldEnabled")) prefs[Keys.SCREEN_SHIELD] = obj.optBoolean("screenShieldEnabled", true)
            if (obj.has("defaultArmorMode")) {
                val modeId = obj.optString("defaultArmorMode", CipherArmorMode.STANDARD.id)
                val valid = CipherArmorMode.entries.firstOrNull { it.id == modeId } ?: CipherArmorMode.STANDARD
                prefs[Keys.ARMOR_MODE] = valid.id
            }
            if (obj.has("optionalClipboardAutoDeleteMinutes")) {
                prefs[Keys.OPTIONAL_CLIP_AUTO_DELETE_MIN] = obj.optInt("optionalClipboardAutoDeleteMinutes", 60)
            }
            if (obj.has("clearSystemClipboardAfterEncryptedSave")) {
                prefs[Keys.CLEAR_SYS_CLIP_AFTER_ENC_SAVE] = obj.optBoolean("clearSystemClipboardAfterEncryptedSave", false)
            }
            if (obj.has("soundEnabled")) prefs[Keys.SOUND_ENABLED] = obj.optBoolean("soundEnabled", false)
            if (obj.has("soundStyleId")) prefs[Keys.SOUND_STYLE_ID] = obj.optString("soundStyleId", "mechanical")
            if (obj.has("soundVolumePercent")) prefs[Keys.SOUND_VOLUME_PERCENT] = obj.optInt("soundVolumePercent", 75).coerceIn(15, 100)
            if (obj.has("respectSystemSilentMode")) prefs[Keys.RESPECT_SYSTEM_SILENT_MODE] = obj.optBoolean("respectSystemSilentMode", true)
            if (obj.has("soundPitchProfile")) prefs[Keys.SOUND_PITCH_PROFILE] = obj.optString("soundPitchProfile", "balanced")
            if (obj.has("keyShapeId")) prefs[Keys.KEY_SHAPE_ID] = obj.optString("keyShapeId", "classic")
            if (obj.has("medicalPackEnabled")) prefs[Keys.MEDICAL_PACK_ENABLED] = obj.optBoolean("medicalPackEnabled", false)
            if (obj.has("suggestionsEnabled")) prefs[Keys.SUGGESTIONS_ENABLED] = obj.optBoolean("suggestionsEnabled", true)
            if (obj.has("translatorEnabled")) prefs[Keys.TRANSLATOR_ENABLED] = obj.optBoolean("translatorEnabled", true)
            if (obj.has("keyboardFontId")) prefs[Keys.KEYBOARD_FONT_ID] = obj.optString("keyboardFontId", "cairo")
            if (obj.has("customKeyHeightDp")) prefs[Keys.CUSTOM_KEY_HEIGHT_DP] = obj.optInt("customKeyHeightDp", 0)
            if (obj.has("arabicLayoutId")) prefs[Keys.ARABIC_LAYOUT_ID] = obj.optString("arabicLayoutId", "gboard")
            if (obj.has("keyHorizontalGapDp")) prefs[Keys.KEY_H_GAP_DP] = obj.optInt("keyHorizontalGapDp", 2).coerceIn(0, 6)
            if (obj.has("keyVerticalGapDp")) prefs[Keys.KEY_V_GAP_DP] = obj.optInt("keyVerticalGapDp", 2).coerceIn(0, 6)
            if (obj.has("keyCornerRadiusDp")) prefs[Keys.KEY_CORNER_RADIUS_DP] = obj.optInt("keyCornerRadiusDp", -1).coerceIn(-1, 22)
            if (obj.has("keyBorderWidthDp")) prefs[Keys.KEY_BORDER_WIDTH_DP] = obj.optInt("keyBorderWidthDp", 1).coerceIn(0, 3)
            if (obj.has("keyFontSizeSp")) prefs[Keys.KEY_FONT_SIZE_SP] = obj.optInt("keyFontSizeSp", 19).coerceIn(15, 24)
            if (obj.has("customAccentHex")) prefs[Keys.CUSTOM_ACCENT_HEX] = obj.optString("customAccentHex", "")
            if (obj.has("cornerHintMode")) prefs[Keys.CORNER_HINT_MODE] = obj.optString("cornerHintMode", "all")
            if (obj.has("showArabicDiacriticsKey")) prefs[Keys.SHOW_ARABIC_DIACRITICS_KEY] = obj.optBoolean("showArabicDiacriticsKey", false)
            if (obj.has("keyMaterialFinishId")) prefs[Keys.KEY_MATERIAL_FINISH_ID] = obj.optString("keyMaterialFinishId", "standard")
            if (obj.has("stealthPrivacyMode")) prefs[Keys.STEALTH_PRIVACY_MODE] = obj.optBoolean("stealthPrivacyMode", false)
            if (obj.has("ghostKeysMode")) prefs[Keys.GHOST_KEYS_MODE] = obj.optBoolean("ghostKeysMode", false)
            if (obj.has("neighborLightRipple")) prefs[Keys.NEIGHBOR_LIGHT_RIPPLE] = obj.optBoolean("neighborLightRipple", true)
            if (obj.has("gyroLightingEnabled")) prefs[Keys.GYRO_LIGHTING_ENABLED] = obj.optBoolean("gyroLightingEnabled", true)
            if (obj.has("glowIntensityLevel")) prefs[Keys.GLOW_INTENSITY_LEVEL] = obj.optInt("glowIntensityLevel", 2).coerceIn(0, 3)
            if (obj.has("illuminatedKeyboardMode")) prefs[Keys.ILLUMINATED_KEYBOARD_MODE] = obj.optBoolean("illuminatedKeyboardMode", false)
            if (obj.has("boardBackgroundId")) prefs[Keys.BOARD_BACKGROUND_ID] = obj.optString("boardBackgroundId", "theme")
            if (obj.has("arabicStyleModeId")) prefs[Keys.ARABIC_STYLE_MODE_ID] = obj.optString("arabicStyleModeId", "normal")
        }
    }
}
