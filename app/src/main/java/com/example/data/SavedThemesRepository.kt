package com.example.data

import android.content.Context
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * وصفة ثيم متكاملة قابلة للحفظ والتطبيق والتصدير والاستيراد أوفلاين 100%.
 * تضم كل إعدادات المظهر، الخامات، الأبعاد، الإضاءة، الخط، الصوت، وتخصيصات كل قطعة منفردة.
 */
data class SavedThemeRecipe(
    val id: String,
    val name: String,
    val createdAt: Long,
    val accentPreviewHex: String = "#38BDF8",
    val themeId: String = "obsidian_emerald",
    val customAccentHex: String = "",
    val boardBackgroundId: String = "theme",
    val keyMaterialFinishId: String = "standard",
    val keyShapeId: String = "classic",
    val keyboardFontId: String = "cairo",
    val illuminatedKeyboardMode: Boolean = false,
    val glowIntensityLevel: Int = 2,
    val gyroLightingEnabled: Boolean = true,
    val ghostKeysMode: Boolean = false,
    val neighborLightRipple: Boolean = true,
    val customKeyHeightDp: Int = 0,
    val keyHorizontalGapDp: Int = 2,
    val keyVerticalGapDp: Int = 2,
    val keyCornerRadiusDp: Int = -1,
    val keyBorderWidthDp: Int = 1,
    val keyFontSizeSp: Int = 19,
    val soundEnabled: Boolean = false,
    val soundStyleId: String = "mechanical",
    val hapticFeedback: Boolean = true,
    val studioPro: StudioProState = StudioProState(),
    val bgSnapshotFile: String = ""
)

object SavedThemesRepository {
    private const val THEMES_DIR = "saved_themes"
    private const val INDEX_FILE = "recipes_index.json"
    private const val RECIPE_FORMAT = "NOON_THEME_V1"

    private val lock = Any()
    @Volatile
    private var loaded = false
    private val _recipes = MutableStateFlow<List<SavedThemeRecipe>>(emptyList())
    val recipes: StateFlow<List<SavedThemeRecipe>> = _recipes.asStateFlow()

    private fun safeContext(context: Context): Context =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.applicationContext.createDeviceProtectedStorageContext()
        } else {
            context.applicationContext
        }

    private fun dir(context: Context): File =
        File(safeContext(context).filesDir, THEMES_DIR).apply { mkdirs() }

    private fun indexFile(context: Context): File = File(dir(context), INDEX_FILE)

    fun ensureLoaded(context: Context): List<SavedThemeRecipe> {
        if (loaded) return _recipes.value
        return refresh(context)
    }

    fun refresh(context: Context): List<SavedThemeRecipe> {
        synchronized(lock) {
            val file = indexFile(context)
            val list = mutableListOf<SavedThemeRecipe>()
            if (file.exists()) {
                runCatching {
                    val arr = JSONArray(file.readText(Charsets.UTF_8))
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        parseRecipe(obj)?.let { list.add(it) }
                    }
                }
            }
            val sorted = list.sortedByDescending { it.createdAt }
            loaded = true
            _recipes.value = sorted
            return sorted
        }
    }

    fun saveCurrentAsTheme(
        context: Context,
        rawName: String,
        settings: KeyboardSettings,
        studioPro: StudioProState,
        fallbackAccentHex: String
    ): SavedThemeRecipe {
        synchronized(lock) {
            ensureLoaded(context)
            val id = UUID.randomUUID().toString().take(10)
            val cleanName = rawName.trim().take(28).ifEmpty { "ثيمي ${_recipes.value.size + 1}" }

            // نسخ لقطة من خلفية الكيبورد المخصصة إن وُجدت حتى تعود تلقائياً عند تطبيق الثيم لاحقاً
            var bgSnap = ""
            if (settings.boardBackgroundId == "custom_image") {
                val srcBg = KeyboardPreferencesRepository.customBackgroundFile(context)
                if (srcBg.exists() && srcBg.length() > 0L) {
                    val snapName = "bg_$id.jpg"
                    val dstBg = File(dir(context), snapName)
                    if (runCatching { srcBg.copyTo(dstBg, overwrite = true); true }.getOrDefault(false)) {
                        bgSnap = snapName
                    }
                }
            }

            val accentHex = settings.customAccentHex.ifBlank {
                studioPro.customEnterKeyBgHex.ifBlank { fallbackAccentHex }
            }

            val recipe = SavedThemeRecipe(
                id = id,
                name = cleanName,
                createdAt = System.currentTimeMillis(),
                accentPreviewHex = accentHex,
                themeId = settings.themeId,
                customAccentHex = settings.customAccentHex,
                boardBackgroundId = settings.boardBackgroundId,
                keyMaterialFinishId = settings.keyMaterialFinishId,
                keyShapeId = settings.keyShapeId,
                keyboardFontId = settings.keyboardFontId,
                illuminatedKeyboardMode = settings.illuminatedKeyboardMode,
                glowIntensityLevel = settings.glowIntensityLevel,
                gyroLightingEnabled = settings.gyroLightingEnabled,
                ghostKeysMode = settings.ghostKeysMode,
                neighborLightRipple = settings.neighborLightRipple,
                customKeyHeightDp = settings.customKeyHeightDp,
                keyHorizontalGapDp = settings.keyHorizontalGapDp,
                keyVerticalGapDp = settings.keyVerticalGapDp,
                keyCornerRadiusDp = settings.keyCornerRadiusDp,
                keyBorderWidthDp = settings.keyBorderWidthDp,
                keyFontSizeSp = settings.keyFontSizeSp,
                soundEnabled = settings.soundEnabled,
                soundStyleId = settings.soundStyleId,
                hapticFeedback = settings.hapticFeedback,
                studioPro = studioPro.copy(
                    perKey = studioPro.perKey.mapValues { (k, ov) ->
                        if (ov.bgImageFile.isNotBlank()) {
                            val srcPiece = PerKeyStyleRepository.keyImageFile(context, ov.bgImageFile)
                            if (srcPiece.exists() && srcPiece.length() > 0L) {
                                val snapPieceName = "pk_${id}_${k.hashCode().toUInt().toString(16)}.jpg"
                                val dstPiece = File(dir(context), snapPieceName)
                                if (runCatching { srcPiece.copyTo(dstPiece, overwrite = true); true }.getOrDefault(false)) {
                                    ov.copy(bgImageFile = snapPieceName)
                                } else ov
                            } else ov
                        } else ov
                    }
                ),
                bgSnapshotFile = bgSnap
            )

            val updated = _recipes.value.toMutableList().apply { add(0, recipe) }
            persistLocked(context, updated)
            return recipe
        }
    }

    /**
     * قالب جاهز فوري لمظهر الفرو القطني اللافندر (مطابق لألوان الفرو الباستيل على خلفية داكنة).
     */
    fun createPlushLavenderPreset(context: Context): SavedThemeRecipe {
        synchronized(lock) {
            ensureLoaded(context)
            val id = "plush_${UUID.randomUUID().toString().take(6)}"
            val recipe = SavedThemeRecipe(
                id = id,
                name = "فرو لافندر ليلي",
                createdAt = System.currentTimeMillis(),
                accentPreviewHex = "#A78BFA",
                themeId = "royal_amethyst",
                customAccentHex = "#B794F6",
                boardBackgroundId = "plush_night",
                keyMaterialFinishId = "plush_fur",
                keyShapeId = "rounded",
                keyboardFontId = "cairo",
                illuminatedKeyboardMode = false,
                glowIntensityLevel = 1,
                gyroLightingEnabled = true,
                ghostKeysMode = false,
                neighborLightRipple = true,
                customKeyHeightDp = 46,
                keyHorizontalGapDp = 1,
                keyVerticalGapDp = 1,
                keyCornerRadiusDp = 15,
                keyBorderWidthDp = 0,
                keyFontSizeSp = 19,
                soundEnabled = true,
                soundStyleId = "velvet_plasma",
                hapticFeedback = true,
                studioPro = StudioProState(
                    keyOpacityPercent = 100,
                    customKeyTextHex = "#15162B",
                    customActionKeyBgHex = "#C2C9FF",
                    customEnterKeyBgHex = "#B794F6",
                    pastelMultiColorMode = true
                )
            )
            val updated = _recipes.value.toMutableList().apply { add(0, recipe) }
            persistLocked(context, updated)
            return recipe
        }
    }

    suspend fun applyRecipe(
        context: Context,
        recipe: SavedThemeRecipe,
        prefsRepo: KeyboardPreferencesRepository
    ) {
        if (recipe.boardBackgroundId == "custom_image" && recipe.bgSnapshotFile.isNotBlank()) {
            val snap = File(dir(context), recipe.bgSnapshotFile)
            if (snap.exists()) {
                val dst = KeyboardPreferencesRepository.customBackgroundFile(context)
                runCatching { snap.copyTo(dst, overwrite = true) }
            }
        }
        val restoredPerKey = recipe.studioPro.perKey.mapValues { (k, ov) ->
            if (ov.bgImageFile.isNotBlank()) {
                val snapFile = File(dir(context), ov.bgImageFile)
                if (snapFile.exists()) {
                    val liveName = "key_${k.hashCode().toUInt().toString(16)}.jpg"
                    val liveDst = PerKeyStyleRepository.keyImageFile(context, liveName)
                    if (runCatching { snapFile.copyTo(liveDst, overwrite = true); true }.getOrDefault(false)) {
                        ov.copy(bgImageFile = liveName)
                    } else ov
                } else ov
            } else ov
        }
        PerKeyStyleRepository.updateGlobal(context) {
            recipe.studioPro.copy(perKey = restoredPerKey, version = System.currentTimeMillis())
        }
        prefsRepo.applyThemeRecipe(recipe)
    }

    fun deleteRecipe(context: Context, id: String) {
        synchronized(lock) {
            ensureLoaded(context)
            val target = _recipes.value.firstOrNull { it.id == id } ?: return
            if (target.bgSnapshotFile.isNotBlank()) {
                runCatching { File(dir(context), target.bgSnapshotFile).delete() }
            }
            val updated = _recipes.value.filterNot { it.id == id }
            persistLocked(context, updated)
        }
    }

    fun exportRecipeJson(context: Context, recipe: SavedThemeRecipe): String {
        val obj = serializeRecipe(recipe)
        obj.put("format", RECIPE_FORMAT)
        if (recipe.bgSnapshotFile.isNotBlank()) {
            val f = File(dir(context), recipe.bgSnapshotFile)
            if (f.exists() && f.length() in 1L..350_000L) {
                runCatching {
                    val b64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                    obj.put("bgSnapshotBase64", b64)
                }
            }
        }
        val perKeyImgs = JSONObject()
        recipe.studioPro.perKey.forEach { (k, ov) ->
            if (ov.bgImageFile.isNotBlank()) {
                val fSnap = File(dir(context), ov.bgImageFile)
                val fLive = PerKeyStyleRepository.keyImageFile(context, ov.bgImageFile)
                val src = when {
                    fSnap.exists() -> fSnap
                    fLive.exists() -> fLive
                    else -> null
                }
                if (src != null && src.length() in 1L..180_000L) {
                    runCatching {
                        perKeyImgs.put(k, Base64.encodeToString(src.readBytes(), Base64.NO_WRAP))
                    }
                }
            }
        }
        if (perKeyImgs.length() > 0) {
            obj.put("perKeyImagesBase64", perKeyImgs)
        }
        return obj.toString(2)
    }

    fun importRecipeJson(context: Context, rawText: String): SavedThemeRecipe? {
        return synchronized(lock) {
            ensureLoaded(context)
            val obj = runCatching { JSONObject(rawText.trim()) }.getOrNull() ?: return null
            val parsed = parseRecipe(obj) ?: return null
            val newId = UUID.randomUUID().toString().take(10)
            var snapName = ""
            val b64 = obj.optString("bgSnapshotBase64", "")
            if (b64.isNotBlank()) {
                runCatching {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    if (bytes.isNotEmpty()) {
                        snapName = "bg_$newId.jpg"
                        File(dir(context), snapName).writeBytes(bytes)
                    }
                }
            }
            val pkImgsObj = obj.optJSONObject("perKeyImagesBase64")
            val restoredPerKey = parsed.studioPro.perKey.toMutableMap()
            if (pkImgsObj != null) {
                val keys = pkImgsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val imgB64 = pkImgsObj.optString(k, "")
                    if (imgB64.isNotBlank()) {
                        runCatching {
                            val bytes = Base64.decode(imgB64, Base64.DEFAULT)
                            if (bytes.isNotEmpty()) {
                                val pkSnap = "pk_${newId}_${k.hashCode().toUInt().toString(16)}.jpg"
                                File(dir(context), pkSnap).writeBytes(bytes)
                                val prev = restoredPerKey[k] ?: KeyPieceOverride()
                                restoredPerKey[k] = prev.copy(bgImageFile = pkSnap)
                            }
                        }
                    }
                }
            }
            val imported = parsed.copy(
                id = newId,
                createdAt = System.currentTimeMillis(),
                studioPro = parsed.studioPro.copy(perKey = restoredPerKey),
                bgSnapshotFile = snapName
            )
            val updated = _recipes.value.toMutableList().apply { add(0, imported) }
            persistLocked(context, updated)
            imported
        }
    }

    private fun persistLocked(context: Context, list: List<SavedThemeRecipe>) {
        val sorted = list.sortedByDescending { it.createdAt }
        _recipes.value = sorted
        runCatching {
            val arr = JSONArray()
            sorted.forEach { arr.put(serializeRecipe(it)) }
            indexFile(context).writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    private fun serializeRecipe(r: SavedThemeRecipe): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("name", r.name)
        put("createdAt", r.createdAt)
        put("accentPreviewHex", r.accentPreviewHex)
        put("themeId", r.themeId)
        put("customAccentHex", r.customAccentHex)
        put("boardBackgroundId", r.boardBackgroundId)
        put("keyMaterialFinishId", r.keyMaterialFinishId)
        put("keyShapeId", r.keyShapeId)
        put("keyboardFontId", r.keyboardFontId)
        put("illuminatedKeyboardMode", r.illuminatedKeyboardMode)
        put("glowIntensityLevel", r.glowIntensityLevel)
        put("gyroLightingEnabled", r.gyroLightingEnabled)
        put("ghostKeysMode", r.ghostKeysMode)
        put("neighborLightRipple", r.neighborLightRipple)
        put("customKeyHeightDp", r.customKeyHeightDp)
        put("keyHorizontalGapDp", r.keyHorizontalGapDp)
        put("keyVerticalGapDp", r.keyVerticalGapDp)
        put("keyCornerRadiusDp", r.keyCornerRadiusDp)
        put("keyBorderWidthDp", r.keyBorderWidthDp)
        put("keyFontSizeSp", r.keyFontSizeSp)
        put("soundEnabled", r.soundEnabled)
        put("soundStyleId", r.soundStyleId)
        put("hapticFeedback", r.hapticFeedback)
        put("bgSnapshotFile", r.bgSnapshotFile)
        put(
            "studioPro",
            JSONObject().apply {
                put("keyOpacityPercent", r.studioPro.keyOpacityPercent)
                put("customKeyBgHex", r.studioPro.customKeyBgHex)
                put("customActionKeyBgHex", r.studioPro.customActionKeyBgHex)
                put("customEnterKeyBgHex", r.studioPro.customEnterKeyBgHex)
                put("customKeyTextHex", r.studioPro.customKeyTextHex)
                put("pastelMultiColorMode", r.studioPro.pastelMultiColorMode)
                put("bgDimPercent", r.studioPro.bgDimPercent)
                put("bgBlurLevel", r.studioPro.bgBlurLevel)
                put("customToolbarBgHex", r.studioPro.customToolbarBgHex)
                put("customToolbarIconHex", r.studioPro.customToolbarIconHex)
                put("keyGradientEndHex", r.studioPro.keyGradientEndHex)
                put("tapFxId", r.studioPro.tapFxId)
                put("floatingDecorId", r.studioPro.floatingDecorId)
                val pk = JSONObject()
                r.studioPro.perKey.forEach { (k, v) ->
                    pk.put(
                        k,
                        JSONObject().apply {
                            put("shapeId", v.shapeId)
                            put("materialId", v.materialId)
                            put("widthScale", v.widthScale.toDouble())
                            put("heightScale", v.heightScale.toDouble())
                            put("offsetXDp", v.offsetXDp.toDouble())
                            put("offsetYDp", v.offsetYDp.toDouble())
                            put("bgHex", v.bgHex)
                            put("textHex", v.textHex)
                            put("opacityPercent", v.opacityPercent)
                            put("bgImageFile", v.bgImageFile)
                        }
                    )
                }
                put("perKey", pk)
            }
        )
    }

    private fun parseRecipe(o: JSONObject): SavedThemeRecipe? {
        val name = o.optString("name", "").trim()
        if (name.isEmpty()) return null
        val spObj = o.optJSONObject("studioPro")
        val perKeyMap = LinkedHashMap<String, KeyPieceOverride>()
        val pkObj = spObj?.optJSONObject("perKey")
        if (pkObj != null) {
            val keys = pkObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val item = pkObj.optJSONObject(k) ?: continue
                val ov = KeyPieceOverride(
                    shapeId = item.optString("shapeId", ""),
                    materialId = item.optString("materialId", ""),
                    widthScale = item.optDouble("widthScale", 1.0).toFloat().coerceIn(0.65f, 1.6f),
                    heightScale = item.optDouble("heightScale", 1.0).toFloat().coerceIn(0.7f, 1.4f),
                    offsetXDp = item.optDouble("offsetXDp", 0.0).toFloat().coerceIn(-18f, 18f),
                    offsetYDp = item.optDouble("offsetYDp", 0.0).toFloat().coerceIn(-14f, 14f),
                    bgHex = item.optString("bgHex", ""),
                    textHex = item.optString("textHex", ""),
                    opacityPercent = item.optInt("opacityPercent", -1),
                    bgImageFile = item.optString("bgImageFile", "")
                )
                if (!ov.isEmpty()) perKeyMap[k] = ov
            }
        }
        val studioPro = StudioProState(
            keyOpacityPercent = (spObj?.optInt("keyOpacityPercent", 100) ?: 100).coerceIn(0, 100),
            customKeyBgHex = spObj?.optString("customKeyBgHex", "") ?: "",
            customActionKeyBgHex = spObj?.optString("customActionKeyBgHex", "") ?: "",
            customEnterKeyBgHex = spObj?.optString("customEnterKeyBgHex", "") ?: "",
            customKeyTextHex = spObj?.optString("customKeyTextHex", "") ?: "",
            pastelMultiColorMode = spObj?.optBoolean("pastelMultiColorMode", false) ?: false,
            bgDimPercent = spObj?.optInt("bgDimPercent", 30)?.coerceIn(0, 85) ?: 30,
            bgBlurLevel = spObj?.optInt("bgBlurLevel", 0)?.coerceIn(0, 4) ?: 0,
            customToolbarBgHex = spObj?.optString("customToolbarBgHex", "") ?: "",
            customToolbarIconHex = spObj?.optString("customToolbarIconHex", "") ?: "",
            keyGradientEndHex = spObj?.optString("keyGradientEndHex", "") ?: "",
            tapFxId = spObj?.optString("tapFxId", "none") ?: "none",
            floatingDecorId = spObj?.optString("floatingDecorId", "none") ?: "none",
            perKey = perKeyMap
        )
        return SavedThemeRecipe(
            id = o.optString("id", UUID.randomUUID().toString().take(10)),
            name = name,
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            accentPreviewHex = o.optString("accentPreviewHex", "#38BDF8"),
            themeId = o.optString("themeId", "obsidian_emerald"),
            customAccentHex = o.optString("customAccentHex", ""),
            boardBackgroundId = o.optString("boardBackgroundId", "theme"),
            keyMaterialFinishId = o.optString("keyMaterialFinishId", "standard"),
            keyShapeId = o.optString("keyShapeId", "classic"),
            keyboardFontId = o.optString("keyboardFontId", "cairo"),
            illuminatedKeyboardMode = o.optBoolean("illuminatedKeyboardMode", false),
            glowIntensityLevel = o.optInt("glowIntensityLevel", 2).coerceIn(0, 3),
            gyroLightingEnabled = o.optBoolean("gyroLightingEnabled", true),
            ghostKeysMode = o.optBoolean("ghostKeysMode", false),
            neighborLightRipple = o.optBoolean("neighborLightRipple", true),
            customKeyHeightDp = o.optInt("customKeyHeightDp", 0),
            keyHorizontalGapDp = o.optInt("keyHorizontalGapDp", 2).coerceIn(0, 6),
            keyVerticalGapDp = o.optInt("keyVerticalGapDp", 2).coerceIn(0, 6),
            keyCornerRadiusDp = o.optInt("keyCornerRadiusDp", -1).coerceIn(-1, 22),
            keyBorderWidthDp = o.optInt("keyBorderWidthDp", 1).coerceIn(0, 3),
            keyFontSizeSp = o.optInt("keyFontSizeSp", 19).coerceIn(15, 24),
            soundEnabled = o.optBoolean("soundEnabled", false),
            soundStyleId = o.optString("soundStyleId", "mechanical"),
            hapticFeedback = o.optBoolean("hapticFeedback", true),
            studioPro = studioPro,
            bgSnapshotFile = o.optString("bgSnapshotFile", "")
        )
    }

    fun exportAllRecipesJson(context: Context): JSONArray {
        synchronized(lock) {
            ensureLoaded(context)
            val arr = JSONArray()
            _recipes.value.forEach { r ->
                runCatching { arr.put(JSONObject(exportRecipeJson(context, r))) }
            }
            return arr
        }
    }

    fun importAllRecipesJson(context: Context, arr: JSONArray): Int {
        var count = 0
        val existingNames = ensureLoaded(context).map { it.name }.toHashSet()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            if (name.isNotEmpty() && name !in existingNames) {
                if (importRecipeJson(context, obj.toString()) != null) {
                    existingNames.add(name)
                    count++
                }
            }
        }
        return count
    }

    fun createStarterPreset(context: Context, presetId: String): SavedThemeRecipe {
        if (presetId == "plush_lavender") return createPlushLavenderPreset(context)
        synchronized(lock) {
            ensureLoaded(context)
            val id = "${presetId}_${UUID.randomUUID().toString().take(6)}"
            val recipe = when (presetId) {
                "crystal_glass" -> SavedThemeRecipe(
                    id = id,
                    name = "كريستال زجاجي",
                    createdAt = System.currentTimeMillis(),
                    accentPreviewHex = "#38BDF8",
                    themeId = "cyber_glass",
                    customAccentHex = "#38BDF8",
                    boardBackgroundId = "aurora_neon",
                    keyMaterialFinishId = "frosted_glass",
                    keyShapeId = "glass",
                    keyboardFontId = "ibm_plex_sans_arabic",
                    illuminatedKeyboardMode = true,
                    glowIntensityLevel = 2,
                    customKeyHeightDp = 46,
                    keyHorizontalGapDp = 2,
                    keyVerticalGapDp = 2,
                    keyCornerRadiusDp = 12,
                    keyBorderWidthDp = 1,
                    keyFontSizeSp = 19,
                    soundEnabled = true,
                    soundStyleId = "crystal_chime",
                    hapticFeedback = true,
                    studioPro = StudioProState(keyOpacityPercent = 82)
                )
                "neon_mech" -> SavedThemeRecipe(
                    id = id,
                    name = "ميكانيكي نيون",
                    createdAt = System.currentTimeMillis(),
                    accentPreviewHex = "#10B981",
                    themeId = "cube_carbon_emerald",
                    customAccentHex = "#10B981",
                    boardBackgroundId = "emerald_matrix",
                    keyMaterialFinishId = "carbon_weave",
                    keyShapeId = "sculpted_cube_3d",
                    keyboardFontId = "cairo",
                    illuminatedKeyboardMode = true,
                    glowIntensityLevel = 3,
                    customKeyHeightDp = 48,
                    keyHorizontalGapDp = 2,
                    keyVerticalGapDp = 2,
                    keyCornerRadiusDp = 8,
                    keyBorderWidthDp = 1,
                    keyFontSizeSp = 19,
                    soundEnabled = true,
                    soundStyleId = "mechanical",
                    hapticFeedback = true,
                    studioPro = StudioProState(keyOpacityPercent = 96)
                )
                "luxury_gold" -> SavedThemeRecipe(
                    id = id,
                    name = "معدن ذهبي فاخر",
                    createdAt = System.currentTimeMillis(),
                    accentPreviewHex = "#F59E0B",
                    themeId = "sabaean_gold",
                    customAccentHex = "#F59E0B",
                    boardBackgroundId = "midnight_gold",
                    keyMaterialFinishId = "brushed_metal",
                    keyShapeId = "tactile_3d",
                    keyboardFontId = "reem_kufi",
                    illuminatedKeyboardMode = false,
                    glowIntensityLevel = 1,
                    customKeyHeightDp = 47,
                    keyHorizontalGapDp = 2,
                    keyVerticalGapDp = 2,
                    keyCornerRadiusDp = 6,
                    keyBorderWidthDp = 1,
                    keyFontSizeSp = 19,
                    soundEnabled = true,
                    soundStyleId = "typewriter",
                    hapticFeedback = true,
                    studioPro = StudioProState(
                        keyOpacityPercent = 98,
                        customEnterKeyBgHex = "#F59E0B"
                    )
                )
                else -> SavedThemeRecipe(
                    id = id,
                    name = "ورق كلاسيكي هادئ",
                    createdAt = System.currentTimeMillis(),
                    accentPreviewHex = "#B45309",
                    themeId = "warm_paper",
                    customAccentHex = "#B45309",
                    boardBackgroundId = "theme",
                    keyMaterialFinishId = "paper_grain",
                    keyShapeId = "rounded",
                    keyboardFontId = "amiri",
                    illuminatedKeyboardMode = false,
                    glowIntensityLevel = 0,
                    customKeyHeightDp = 46,
                    keyHorizontalGapDp = 2,
                    keyVerticalGapDp = 2,
                    keyCornerRadiusDp = 10,
                    keyBorderWidthDp = 1,
                    keyFontSizeSp = 20,
                    soundEnabled = false,
                    soundStyleId = "soft_tap",
                    hapticFeedback = true,
                    studioPro = StudioProState(keyOpacityPercent = 100)
                )
            }
            val updated = _recipes.value.toMutableList().apply { add(0, recipe) }
            persistLocked(context, updated)
            return recipe
        }
    }
}
