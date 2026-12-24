package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import android.os.Build
import com.example.keyboard.KeyAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * تخصيص كامل لقطعة (مفتاح) واحدة بعينها:
 * الشكل، الخامة، العرض، الارتفاع، الموقع (X/Y)، اللون، لون النص، الشفافية، وصورة خلفية خاصة بالقطعة.
 */
data class KeyPieceOverride(
    val shapeId: String = "",
    val materialId: String = "",
    val widthScale: Float = 1.0f,
    val heightScale: Float = 1.0f,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    val bgHex: String = "",
    val textHex: String = "",
    val opacityPercent: Int = -1,
    val bgImageFile: String = ""
) {
    fun isEmpty(): Boolean =
        shapeId.isBlank() &&
            materialId.isBlank() &&
            widthScale in 0.99f..1.01f &&
            heightScale in 0.99f..1.01f &&
            offsetXDp in -0.5f..0.5f &&
            offsetYDp in -0.5f..0.5f &&
            bgHex.isBlank() &&
            textHex.isBlank() &&
            opacityPercent < 0 &&
            bgImageFile.isBlank()
}

/**
 * حالة استوديو نُون الاحترافي: تحكم شامل بمربعات النقر + تخصيصات كل قطعة منفردة.
 */
data class StudioProState(
    val keyOpacityPercent: Int = 100,
    val customKeyBgHex: String = "",
    val customActionKeyBgHex: String = "",
    val customEnterKeyBgHex: String = "",
    val customKeyTextHex: String = "",
    val pastelMultiColorMode: Boolean = false,
    val bgDimPercent: Int = 30,
    val bgBlurLevel: Int = 0,
    val customToolbarBgHex: String = "",
    val customToolbarIconHex: String = "",
    val keyGradientEndHex: String = "",
    val tapFxId: String = "none",
    val floatingDecorId: String = "none",
    val economyPerformanceMode: Boolean = false,
    val perKey: Map<String, KeyPieceOverride> = emptyMap(),
    val version: Long = 0L
)

object PerKeyStyleRepository {
    private const val STORE_FILE = "studio_pro_overrides.json"
    private const val KEY_IMAGES_DIR = "per_key_images"

    private val lock = Any()
    @Volatile
    private var loaded = false
    private val _state = MutableStateFlow(StudioProState())
    val state: StateFlow<StudioProState> = _state.asStateFlow()
    private val undoStack = ArrayDeque<StudioProState>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private fun pushUndoLocked(prev: StudioProState) {
        if (undoStack.lastOrNull() == prev) return
        if (undoStack.size >= 15) undoStack.removeFirst()
        undoStack.addLast(prev)
        _canUndo.value = undoStack.isNotEmpty()
    }

    fun undo(context: Context): Boolean {
        synchronized(lock) {
            if (undoStack.isEmpty()) return false
            val prev = undoStack.removeLast()
            _canUndo.value = undoStack.isNotEmpty()
            persistLocked(context, prev.copy(version = System.currentTimeMillis()))
            return true
        }
    }

    private fun safeContext(context: Context): Context =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.applicationContext.createDeviceProtectedStorageContext()
        } else {
            context.applicationContext
        }

    private fun storeFile(context: Context): File =
        File(safeContext(context).filesDir, STORE_FILE)

    fun keyImagesDir(context: Context): File =
        File(safeContext(context).filesDir, KEY_IMAGES_DIR).apply { mkdirs() }

    fun keyImageFile(context: Context, fileName: String): File =
        File(keyImagesDir(context), fileName)

    fun resolveKeyId(action: KeyAction, label: String): String = when (action) {
        KeyAction.SPACE -> "SPACE"
        KeyAction.ENTER -> "ENTER"
        KeyAction.BACKSPACE -> "BACKSPACE"
        KeyAction.SHIFT -> "SHIFT"
        KeyAction.EMOJI_TOGGLE -> "EMOJI"
        KeyAction.SYMBOLS_TOGGLE -> "SYMBOLS"
        KeyAction.SWITCH_LANG -> "LANG"
        else -> "CHAR:${label.trim()}"
    }

    fun parseColorOrNull(hex: String?): Int? {
        if (hex.isNullOrBlank()) return null
        return runCatching { Color.parseColor(hex.trim()) }.getOrNull()
    }

    fun ensureLoaded(context: Context): StudioProState {
        if (loaded) return _state.value
        return reload(context)
    }

    fun reload(context: Context): StudioProState {
        synchronized(lock) {
            val file = storeFile(context)
            val parsed = if (file.exists()) {
                runCatching { parseJson(file.readText(Charsets.UTF_8)) }.getOrElse { StudioProState() }
            } else {
                StudioProState()
            }
            loaded = true
            _state.value = parsed.copy(version = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis())
            return _state.value
        }
    }

    fun updateGlobal(context: Context, transform: (StudioProState) -> StudioProState) {
        synchronized(lock) {
            ensureLoaded(context)
            pushUndoLocked(_state.value)
            val next = transform(_state.value).copy(version = System.currentTimeMillis())
            persistLocked(context, next)
        }
    }

    fun updatePiece(context: Context, keyId: String, transform: (KeyPieceOverride) -> KeyPieceOverride) {
        synchronized(lock) {
            ensureLoaded(context)
            val current = _state.value
            pushUndoLocked(current)
            val prev = current.perKey[keyId] ?: KeyPieceOverride()
            pushUndoLocked(current)
            val rawUpdated = transform(prev)
            val updated = rawUpdated.copy(
                widthScale = rawUpdated.widthScale.coerceIn(0.60f, 1.80f),
                heightScale = rawUpdated.heightScale.coerceIn(0.75f, 1.25f),
                offsetXDp = rawUpdated.offsetXDp.coerceIn(-12f, 12f),
                offsetYDp = rawUpdated.offsetYDp.coerceIn(-12f, 12f)
            )
            val nextMap = current.perKey.toMutableMap()
            if (updated.isEmpty()) {
                nextMap.remove(keyId)
            } else {
                nextMap[keyId] = updated
            }
            val next = current.copy(perKey = nextMap, version = System.currentTimeMillis())
            persistLocked(context, next)
        }
    }

    fun resetPiece(context: Context, keyId: String) {
        synchronized(lock) {
            ensureLoaded(context)
            val current = _state.value
            val prev = current.perKey[keyId]
            if (prev != null && prev.bgImageFile.isNotBlank()) {
                runCatching { keyImageFile(context, prev.bgImageFile).delete() }
            }
            val nextMap = current.perKey.toMutableMap()
            nextMap.remove(keyId)
            persistLocked(context, current.copy(perKey = nextMap, version = System.currentTimeMillis()))
        }
    }

    fun resetAllPieces(context: Context) {
        synchronized(lock) {
            ensureLoaded(context)
            pushUndoLocked(_state.value)
            runCatching {
                keyImagesDir(context).listFiles()?.forEach { it.delete() }
            }
            persistLocked(context, _state.value.copy(perKey = emptyMap(), version = System.currentTimeMillis()))
        }
    }

    fun resetAllGlobalAndPieces(context: Context) {
        synchronized(lock) {
            runCatching {
                keyImagesDir(context).listFiles()?.forEach { it.delete() }
            }
            persistLocked(context, StudioProState(version = System.currentTimeMillis()))
        }
    }

    fun savePieceBackgroundImage(context: Context, keyId: String, uri: Uri): Boolean {
        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return false
            var sample = 1
            while (w / (sample * 2) >= 180 && h / (sample * 2) >= 180) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull() ?: return false

        val fileName = "piece_${keyId.hashCode().toUInt().toString(16)}_${System.currentTimeMillis() % 100000}.jpg"
        val outFile = keyImageFile(context, fileName)
        val saved = runCatching {
            val scaled = if (decoded.width > 200 || decoded.height > 200) {
                val ratio = minOf(200f / decoded.width, 200f / decoded.height)
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(32),
                    (decoded.height * ratio).toInt().coerceAtLeast(32),
                    true
                )
            } else decoded
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            if (scaled !== decoded) scaled.recycle()
            true
        }.getOrDefault(false)
        decoded.recycle()
        if (!saved) return false

        // Remove old image file if replaced
        val oldFile = _state.value.perKey[keyId]?.bgImageFile.orEmpty()
        if (oldFile.isNotBlank() && oldFile != fileName) {
            runCatching { keyImageFile(context, oldFile).delete() }
        }
        updatePiece(context, keyId) { it.copy(bgImageFile = fileName) }
        return true
    }

    /**
     * استخراج لوحة ألوان متناسقة تلقائياً أوفلاين من صورة خلفية الكيبورد الحالية.
     */
    fun applyPaletteFromBackground(context: Context): Boolean {
        val bgFile = KeyboardPreferencesRepository.customBackgroundFile(context)
        if (!bgFile.exists()) return false
        val bmp = runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
            BitmapFactory.decodeFile(bgFile.absolutePath, opts)
        }.getOrNull() ?: return false

        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        var bestAccent = Color.rgb(0x38, 0xBD, 0xF8)
        var bestSat = -1f
        val hsv = FloatArray(3)

        val stepX = (bmp.width / 24).coerceAtLeast(1)
        val stepY = (bmp.height / 24).coerceAtLeast(1)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val px = bmp.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                rSum += r
                gSum += g
                bSum += b
                count++
                Color.RGBToHSV(r, g, b, hsv)
                val vibrancy = hsv[1] * (0.4f + 0.6f * hsv[2])
                if (hsv[2] in 0.25f..0.95f && vibrancy > bestSat) {
                    bestSat = vibrancy
                    bestAccent = px
                }
                x += stepX
            }
            y += stepY
        }
        bmp.recycle()
        if (count == 0L) return false

        val avgR = (rSum / count).toInt()
        val avgG = (gSum / count).toInt()
        val avgB = (bSum / count).toInt()
        val lum = 0.299 * avgR + 0.587 * avgG + 0.114 * avgB
        val isDarkBg = lum < 135.0

        val keyBg = if (isDarkBg) {
            Color.rgb((avgR * 0.45 + 24).toInt().coerceIn(18, 85), (avgG * 0.45 + 24).toInt().coerceIn(18, 85), (avgB * 0.45 + 30).toInt().coerceIn(22, 95))
        } else {
            Color.rgb((avgR * 0.35 + 165).toInt().coerceIn(200, 250), (avgG * 0.35 + 165).toInt().coerceIn(200, 250), (avgB * 0.35 + 165).toInt().coerceIn(200, 250))
        }
        val actionBg = if (isDarkBg) {
            Color.rgb((avgR * 0.3 + 14).toInt().coerceIn(12, 65), (avgG * 0.3 + 14).toInt().coerceIn(12, 65), (avgB * 0.3 + 20).toInt().coerceIn(16, 75))
        } else {
            Color.rgb((avgR * 0.4 + 135).toInt().coerceIn(170, 232), (avgG * 0.4 + 135).toInt().coerceIn(170, 232), (avgB * 0.4 + 135).toInt().coerceIn(170, 232))
        }
        val textCol = if (isDarkBg) Color.rgb(245, 247, 252) else Color.rgb(20, 24, 34)

        fun toHex(c: Int): String = String.format("#%06X", 0xFFFFFF and c)
        updateGlobal(context) {
            it.copy(
                customKeyBgHex = toHex(keyBg),
                customActionKeyBgHex = toHex(actionBg),
                customEnterKeyBgHex = toHex(bestAccent),
                customKeyTextHex = toHex(textCol),
                keyOpacityPercent = if (it.keyOpacityPercent > 88) 78 else it.keyOpacityPercent
            )
        }
        return true
    }

    private fun toJsonObject(next: StudioProState): JSONObject = JSONObject().apply {
        put("keyOpacityPercent", next.keyOpacityPercent.coerceIn(0, 100))
        put("customKeyBgHex", next.customKeyBgHex)
        put("customActionKeyBgHex", next.customActionKeyBgHex)
        put("customEnterKeyBgHex", next.customEnterKeyBgHex)
        put("customKeyTextHex", next.customKeyTextHex)
        put("pastelMultiColorMode", next.pastelMultiColorMode)
        put("bgDimPercent", next.bgDimPercent.coerceIn(0, 85))
        put("bgBlurLevel", next.bgBlurLevel.coerceIn(0, 4))
        put("customToolbarBgHex", next.customToolbarBgHex)
        put("customToolbarIconHex", next.customToolbarIconHex)
        put("keyGradientEndHex", next.keyGradientEndHex)
        put("tapFxId", next.tapFxId)
        put("floatingDecorId", next.floatingDecorId)
        put("economyMode", next.economyPerformanceMode)
        val mapObj = JSONObject()
        next.perKey.forEach { (k, v) ->
            mapObj.put(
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
        put("perKey", mapObj)
    }

    private fun persistLocked(context: Context, next: StudioProState) {
        _state.value = next
        runCatching {
            storeFile(context).writeText(toJsonObject(next).toString(), Charsets.UTF_8)
        }
    }

    private fun parseJson(raw: String): StudioProState {
        val root = JSONObject(raw)
        val perKeyObj = root.optJSONObject("perKey")
        val map = LinkedHashMap<String, KeyPieceOverride>()
        if (perKeyObj != null) {
            val keys = perKeyObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = perKeyObj.optJSONObject(k) ?: continue
                val ov = KeyPieceOverride(
                    shapeId = o.optString("shapeId", ""),
                    materialId = o.optString("materialId", ""),
                    widthScale = o.optDouble("widthScale", 1.0).toFloat().coerceIn(0.65f, 1.6f),
                    heightScale = o.optDouble("heightScale", 1.0).toFloat().coerceIn(0.7f, 1.4f),
                    offsetXDp = o.optDouble("offsetXDp", 0.0).toFloat().coerceIn(-18f, 18f),
                    offsetYDp = o.optDouble("offsetYDp", 0.0).toFloat().coerceIn(-14f, 14f),
                    bgHex = o.optString("bgHex", ""),
                    textHex = o.optString("textHex", ""),
                    opacityPercent = o.optInt("opacityPercent", -1),
                    bgImageFile = o.optString("bgImageFile", "")
                )
                if (!ov.isEmpty()) map[k] = ov
            }
        }
        return StudioProState(
            keyOpacityPercent = root.optInt("keyOpacityPercent", 100).coerceIn(0, 100),
            customKeyBgHex = root.optString("customKeyBgHex", ""),
            customActionKeyBgHex = root.optString("customActionKeyBgHex", ""),
            customEnterKeyBgHex = root.optString("customEnterKeyBgHex", ""),
            customKeyTextHex = root.optString("customKeyTextHex", ""),
            pastelMultiColorMode = root.optBoolean("pastelMultiColorMode", false),
            bgDimPercent = root.optInt("bgDimPercent", 30).coerceIn(0, 85),
            bgBlurLevel = root.optInt("bgBlurLevel", 0).coerceIn(0, 4),
            customToolbarBgHex = root.optString("customToolbarBgHex", ""),
            customToolbarIconHex = root.optString("customToolbarIconHex", ""),
            keyGradientEndHex = root.optString("keyGradientEndHex", ""),
            tapFxId = root.optString("tapFxId", "none"),
            floatingDecorId = root.optString("floatingDecorId", "none"),
            economyPerformanceMode = root.optBoolean("economyMode", false),
            perKey = map
        )
    }

    fun exportStateJson(context: Context): JSONObject {
        synchronized(lock) {
            ensureLoaded(context)
            val s = _state.value
            val obj = toJsonObject(s)
            val imgMap = JSONObject()
            s.perKey.forEach { (k, v) ->
                if (v.bgImageFile.isNotBlank()) {
                    val f = keyImageFile(context, v.bgImageFile)
                    if (f.exists() && f.length() in 1L..180_000L) {
                        runCatching {
                            imgMap.put(k, Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
                        }
                    }
                }
            }
            if (imgMap.length() > 0) {
                obj.put("perKeyImagesBase64", imgMap)
            }
            return obj
        }
    }

    fun importStateJson(context: Context, obj: JSONObject) {
        synchronized(lock) {
            val parsed = runCatching { parseJson(obj.toString()) }.getOrNull() ?: return
            val imgMap = obj.optJSONObject("perKeyImagesBase64")
            val restoredPerKey = parsed.perKey.toMutableMap()
            if (imgMap != null) {
                val keys = imgMap.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val b64 = imgMap.optString(k, "")
                    if (b64.isNotBlank()) {
                        runCatching {
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            if (bytes.isNotEmpty()) {
                                val safeName = "key_${k.hashCode().toUInt().toString(16)}_${System.currentTimeMillis() % 10000}.jpg"
                                keyImageFile(context, safeName).writeBytes(bytes)
                                val prev = restoredPerKey[k] ?: KeyPieceOverride()
                                restoredPerKey[k] = prev.copy(bgImageFile = safeName)
                            }
                        }
                    }
                }
            }
            persistLocked(context, parsed.copy(perKey = restoredPerKey, version = System.currentTimeMillis()))
        }
    }

    /**
     * ضبابية سريعة وخفيفة لصورة خلفية الكيبورد أوفلاين (تعمل على جميع إصدارات أندرويد دون RenderScript).
     */
    fun applyFastBlur(src: Bitmap, level: Int): Bitmap {
        val lvl = level.coerceIn(0, 4)
        if (lvl == 0 || src.isRecycled || src.width < 16 || src.height < 16) return src
        val factor = when (lvl) {
            1 -> 4
            2 -> 7
            3 -> 11
            else -> 16
        }
        val smallW = (src.width / factor).coerceAtLeast(12)
        val smallH = (src.height / factor).coerceAtLeast(12)
        return runCatching {
            val down = Bitmap.createScaledBitmap(src, smallW, smallH, true)
            val up = Bitmap.createScaledBitmap(down, src.width, src.height, true)
            if (down !== up) down.recycle()
            up
        }.getOrDefault(src)
    }
}
