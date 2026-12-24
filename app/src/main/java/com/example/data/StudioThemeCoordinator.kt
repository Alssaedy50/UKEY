package com.example.data

import android.content.Context

/**
 * منسّق الثيمات الموحّد لاستوديو نُون:
 * يجمع قراءة وحفظ وتطبيق وإعادة ضبط حالة التصميم بين DataStore (KeyboardPreferences)
 * وملف تخصيص القطع (PerKeyStyleRepository) ومكتبة ثيماتي (SavedThemesRepository)
 * في واجهة موحّدة ذرية.
 */
object StudioThemeCoordinator {

    suspend fun applySavedRecipe(
        context: Context,
        recipe: SavedThemeRecipe,
        prefsRepo: KeyboardPreferencesRepository
    ) {
        SavedThemesRepository.applyRecipe(context, recipe, prefsRepo)
    }

    suspend fun saveCurrentTheme(
        context: Context,
        rawName: String,
        prefsRepo: KeyboardPreferencesRepository,
        fallbackAccentHex: String
    ): SavedThemeRecipe {
        val settings = prefsRepo.currentSettings()
        val studioPro = PerKeyStyleRepository.ensureLoaded(context)
        return SavedThemesRepository.saveCurrentAsTheme(
            context = context,
            rawName = rawName,
            settings = settings,
            studioPro = studioPro,
            fallbackAccentHex = fallbackAccentHex
        )
    }

    suspend fun resetStudioStyling(
        context: Context,
        prefsRepo: KeyboardPreferencesRepository
    ) {
        PerKeyStyleRepository.resetAllGlobalAndPieces(context)
        prefsRepo.updateCustomAccentHex("")
        prefsRepo.updateBoardBackgroundId("theme")
    }
}
