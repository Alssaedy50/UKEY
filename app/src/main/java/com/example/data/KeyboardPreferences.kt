package com.example.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.crypto.CipherArmorMode
import com.example.keyboard.KeyHeightPreset
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardThemes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    val optionalClipboardAutoDeleteMinutes: Int = 0,
    val clearSystemClipboardAfterEncryptedSave: Boolean = false,
    val soundEnabled: Boolean = false,
    val soundStyleId: String = "mechanical",
    val keyShapeId: String = "classic",
    val medicalPackEnabled: Boolean = false,
    val suggestionsEnabled: Boolean = true,
    val translatorEnabled: Boolean = true,
    val keyboardFontId: String = "cairo",
    val customKeyHeightDp: Int = 0,
    val arabicLayoutId: String = "gboard"
)

class KeyboardPreferencesRepository(context: Context) {

    private val safeContext: Context = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        context.applicationContext.createDeviceProtectedStorageContext()
    } else {
        context.applicationContext
    }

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
        val KEY_SHAPE_ID = stringPreferencesKey("key_shape_id")
        val MEDICAL_PACK_ENABLED = booleanPreferencesKey("medical_pack_enabled")
        val SUGGESTIONS_ENABLED = booleanPreferencesKey("suggestions_enabled")
        val TRANSLATOR_ENABLED = booleanPreferencesKey("translator_enabled")
        val KEYBOARD_FONT_ID = stringPreferencesKey("keyboard_font_id")
        val CUSTOM_KEY_HEIGHT_DP = intPreferencesKey("custom_key_height_dp")
        val ARABIC_LAYOUT_ID = stringPreferencesKey("arabic_layout_id")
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
            optionalClipboardAutoDeleteMinutes = prefs[Keys.OPTIONAL_CLIP_AUTO_DELETE_MIN] ?: 0,
            clearSystemClipboardAfterEncryptedSave = prefs[Keys.CLEAR_SYS_CLIP_AFTER_ENC_SAVE] ?: false,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
            soundStyleId = prefs[Keys.SOUND_STYLE_ID] ?: "mechanical",
            keyShapeId = prefs[Keys.KEY_SHAPE_ID] ?: "classic",
            medicalPackEnabled = prefs[Keys.MEDICAL_PACK_ENABLED] ?: false,
            suggestionsEnabled = prefs[Keys.SUGGESTIONS_ENABLED] ?: true,
            translatorEnabled = prefs[Keys.TRANSLATOR_ENABLED] ?: true,
            keyboardFontId = prefs[Keys.KEYBOARD_FONT_ID] ?: "cairo",
            customKeyHeightDp = prefs[Keys.CUSTOM_KEY_HEIGHT_DP] ?: 0,
            arabicLayoutId = prefs[Keys.ARABIC_LAYOUT_ID] ?: "gboard"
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
        safeContext.deviceProtectedSettingsStore.edit { it[Keys.ARABIC_LAYOUT_ID] = layoutId }
    }
}
