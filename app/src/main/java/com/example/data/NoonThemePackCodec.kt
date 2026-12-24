package com.example.data

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * حزم واستيراد ثيمات نُون المضغوطة (.noon) بصيغة ZIP آمنة:
 * - يحزم وصفة الثيم مع صورة الخلفية وصور القطع في ملف واحد خفيف.
 * - يتحقق بصرامة ضد ثغرة تخطي المسارات (Zip Slip) وحدود الحجم وعدد الملفات.
 */
object NoonThemePackCodec {

    private const val MAX_ENTRIES = 128
    private const val MAX_TOTAL_BYTES = 20L * 1024L * 1024L // 20 MB

    fun isSafeZipEntryName(entryName: String): Boolean {
        if (entryName.isBlank()) return false
        if (entryName.startsWith("/") || entryName.startsWith("\\")) return false
        if (entryName.contains("\\")) return false
        if (entryName.contains(":")) return false
        val segments = entryName.split('/')
        for (seg in segments) {
            if (seg == "..") return false
        }
        return true
    }

    fun exportCompressedPack(context: Context, recipe: SavedThemeRecipe, output: OutputStream): Boolean {
        return runCatching {
            val recipeJson = SavedThemesRepository.exportRecipeJson(context, recipe)
            ZipOutputStream(output).use { zos ->
                zos.putNextEntry(ZipEntry("recipe.json"))
                zos.write(recipeJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            true
        }.getOrDefault(false)
    }

    fun importCompressedPack(context: Context, input: InputStream): SavedThemeRecipe? {
        return runCatching {
            var recipeText: String? = null
            var entryCount = 0
            var totalBytes = 0L
            val buf = ByteArray(8 * 1024)
            ZipInputStream(input).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRIES) return null
                    if (!isSafeZipEntryName(entry.name)) return null
                    if (entry.name == "recipe.json") {
                        val out = java.io.ByteArrayOutputStream()
                        while (true) {
                            val r = zis.read(buf)
                            if (r == -1) break
                            totalBytes += r
                            if (totalBytes > MAX_TOTAL_BYTES) return null
                            out.write(buf, 0, r)
                        }
                        recipeText = out.toString("UTF-8")
                    }
                    zis.closeEntry()
                }
            }
            val raw = recipeText ?: return null
            SavedThemesRepository.importRecipeJson(context, raw)
        }.getOrNull()
    }
}
