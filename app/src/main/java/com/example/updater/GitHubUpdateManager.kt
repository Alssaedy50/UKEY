package com.example.updater

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

data class ReleaseAssetInfo(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val isApk: Boolean,
    val isZip: Boolean
)

data class ReleaseCheckInfo(
    val tagName: String,
    val releaseName: String,
    val body: String,
    val htmlUrl: String,
    val assets: List<ReleaseAssetInfo>
)

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data class UpToDate(val currentVersion: String, val latestTag: String) : UpdateUiState()
    data class UpdateAvailable(
        val currentVersion: String,
        val release: ReleaseCheckInfo,
        val selectedAsset: ReleaseAssetInfo,
        val existingPartialBytes: Long = 0L,
        val alreadyDownloadedFile: File? = null
    ) : UpdateUiState()
    data class Downloading(
        val release: ReleaseCheckInfo,
        val asset: ReleaseAssetInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateUiState()
    data class Paused(
        val release: ReleaseCheckInfo,
        val asset: ReleaseAssetInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val message: String
    ) : UpdateUiState()
    data class ReadyToInstall(
        val release: ReleaseCheckInfo,
        val asset: ReleaseAssetInfo,
        val file: File
    ) : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
}

/**
 * مدير فحص وتحميل التحديثات من GitHub Releases يدوياً عند الطلب فقط:
 * - مقارنة دلالية صارمة للإصدارات (لا إشعارات تحديث وهمية ولا إعادة تحميل لنفس الإصدار).
 * - دعم ملفات APK و ZIP مع المواصلة من نفس البايت عند انقطاع الإنترنت (HTTP Range / 206).
 * - لا يعمل في الخلفية ولا يُستدعى أبداً من خدمة الكيبورد.
 */
object GitHubUpdateManager {

    private const val REPO_OWNER = "Alssaedy50"
    private const val REPO_NAME = "UKEY"
    private const val LATEST_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private val cancelFlag = AtomicBoolean(false)

    fun currentInstalledVersion(): String = BuildConfig.VERSION_NAME.ifBlank { "1.0.0" }

    /**
     * مقارنة دلالية رقمية صارمة:
     * تُرجع > 0 فقط إذا كان remoteTag أحدث فعلياً من currentVersion،
     * و 0 إذا كانا متطابقين (مثل v1.0.101 و 1.0.101)،
     * و < 0 إذا كان المثبّت أحدث أو كان الوسم غير صالح.
     */
    fun compareVersions(remoteTag: String, currentVersion: String): Int {
        val remoteParts = parseNumericVersion(remoteTag)
        val currentParts = parseNumericVersion(currentVersion)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return -1
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    private fun parseNumericVersion(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (cleaned.isBlank()) return emptyList()
        val parts = cleaned.split('.')
        val nums = ArrayList<Int>(parts.size)
        for (p in parts) {
            val digits = p.takeWhile { it.isDigit() }
            if (digits.isEmpty()) return emptyList()
            nums.add(digits.toIntOrNull() ?: return emptyList())
        }
        return nums
    }

    private fun updatesDir(context: Context): File =
        File(context.applicationContext.cacheDir, "updates").apply { mkdirs() }

    private fun safeFileName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "update.apk" }

    private fun finalFile(context: Context, assetName: String): File =
        File(updatesDir(context), safeFileName(assetName))

    private fun partFile(context: Context, assetName: String): File =
        File(updatesDir(context), "${safeFileName(assetName)}.part")

    private fun metaFile(context: Context, assetName: String): File =
        File(updatesDir(context), "${safeFileName(assetName)}.meta")

    private fun readMatchingPartialBytes(context: Context, asset: ReleaseAssetInfo, tag: String): Long {
        val pf = partFile(context, asset.name)
        val mf = metaFile(context, asset.name)
        if (!pf.exists() || !mf.exists()) return 0L
        return runCatching {
            val obj = JSONObject(mf.readText(Charsets.UTF_8))
            val sameUrl = obj.optString("url") == asset.downloadUrl
            val sameTag = obj.optString("tag") == tag
            if (sameUrl && sameTag) pf.length().coerceAtLeast(0L) else 0L
        }.getOrDefault(0L)
    }

    private fun findAlreadyDownloaded(context: Context, asset: ReleaseAssetInfo): File? {
        val f = finalFile(context, asset.name)
        if (!f.exists() || f.length() <= 0L) return null
        if (asset.sizeBytes > 0L && f.length() != asset.sizeBytes) return null
        return f
    }

    suspend fun checkLatestRelease(context: Context) = withContext(Dispatchers.IO) {
        _state.value = UpdateUiState.Checking
        val installed = currentInstalledVersion()
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "NoonKeyboard-Android/$installed")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                _state.value = UpdateUiState.Error("تعذر فحص التحديثات من GitHub (رمز الاستجابة: $code)")
                return@withContext
            }
            val bodyText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(bodyText)
            val tag = json.optString("tag_name", "").trim()
            val relName = json.optString("name", tag).ifBlank { tag }
            val notes = json.optString("body", "").trim()
            val htmlUrl = json.optString("html_url", "https://github.com/$REPO_OWNER/$REPO_NAME/releases")

            if (tag.isBlank() || compareVersions(tag, installed) <= 0) {
                _state.value = UpdateUiState.UpToDate(
                    currentVersion = installed,
                    latestTag = tag.ifBlank { "v$installed" }
                )
                return@withContext
            }

            val assetsArr = json.optJSONArray("assets")
            val assets = mutableListOf<ReleaseAssetInfo>()
            if (assetsArr != null) {
                for (i in 0 until assetsArr.length()) {
                    val a = assetsArr.optJSONObject(i) ?: continue
                    val name = a.optString("name", "")
                    val url = a.optString("browser_download_url", "")
                    val size = a.optLong("size", 0L)
                    val lower = name.lowercase()
                    val isApk = lower.endsWith(".apk")
                    val isZip = lower.endsWith(".zip")
                    if ((isApk || isZip) && url.startsWith("https://")) {
                        assets.add(ReleaseAssetInfo(name, url, size, isApk, isZip))
                    }
                }
            }
            if (assets.isEmpty()) {
                _state.value = UpdateUiState.Error("تتوفر نسخة $tag لكن لا يوجد ملف APK أو ZIP مرفق بها بعد")
                return@withContext
            }
            val preferred = assets.firstOrNull { it.isApk } ?: assets.first()
            val release = ReleaseCheckInfo(tag, relName, notes, htmlUrl, assets)
            val downloaded = findAlreadyDownloaded(context, preferred)
            val partial = if (downloaded == null) readMatchingPartialBytes(context, preferred, tag) else 0L
            _state.value = UpdateUiState.UpdateAvailable(
                currentVersion = installed,
                release = release,
                selectedAsset = preferred,
                existingPartialBytes = partial,
                alreadyDownloadedFile = downloaded
            )
        } catch (_: IOException) {
            _state.value = UpdateUiState.Error("تعذر الاتصال بـ GitHub — تأكد من توفر الإنترنت ثم حاول مجدداً")
        } catch (e: Exception) {
            _state.value = UpdateUiState.Error("حدث خطأ أثناء فحص التحديثات: ${e.localizedMessage ?: "غير معروف"}")
        } finally {
            conn?.disconnect()
        }
    }

    fun selectAsset(context: Context, asset: ReleaseAssetInfo) {
        val cur = _state.value
        if (cur is UpdateUiState.UpdateAvailable) {
            val downloaded = findAlreadyDownloaded(context, asset)
            val partial = if (downloaded == null) readMatchingPartialBytes(context, asset, cur.release.tagName) else 0L
            _state.value = cur.copy(
                selectedAsset = asset,
                existingPartialBytes = partial,
                alreadyDownloadedFile = downloaded
            )
        }
    }

    fun pauseDownload() {
        cancelFlag.set(true)
    }

    suspend fun downloadOrResume(
        context: Context,
        release: ReleaseCheckInfo,
        asset: ReleaseAssetInfo
    ) = withContext(Dispatchers.IO) {
        // منع إعادة تحميل نفس الإصدار المثبت
        if (compareVersions(release.tagName, currentInstalledVersion()) <= 0) {
            _state.value = UpdateUiState.UpToDate(currentInstalledVersion(), release.tagName)
            return@withContext
        }
        // إذا كان الملف مكتملاً مسبقاً نعرضه مباشرة للتثبيت دون إعادة التحميل
        findAlreadyDownloaded(context, asset)?.let { existing ->
            _state.value = UpdateUiState.ReadyToInstall(release, asset, existing)
            return@withContext
        }

        cancelFlag.set(false)
        val pf = partFile(context, asset.name)
        val mf = metaFile(context, asset.name)
        val ff = finalFile(context, asset.name)

        var existingBytes = readMatchingPartialBytes(context, asset, release.tagName)
        if (existingBytes <= 0L && pf.exists()) {
            pf.delete()
            existingBytes = 0L
        }
        if (asset.sizeBytes > 0L && existingBytes > asset.sizeBytes) {
            pf.delete()
            existingBytes = 0L
        }

        // حفظ بيانات الجلسة لدعم المواصلة الآمنة بعد انقطاع الشبكة
        runCatching {
            mf.writeText(
                JSONObject().apply {
                    put("url", asset.downloadUrl)
                    put("tag", release.tagName)
                    put("totalBytes", asset.sizeBytes)
                }.toString(),
                Charsets.UTF_8
            )
        }

        var conn: HttpURLConnection? = null
        var downloaded = existingBytes
        var total = asset.sizeBytes
        _state.value = UpdateUiState.Downloading(release, asset, downloaded, total)

        try {
            conn = (URL(asset.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 20_000
                readTimeout = 25_000
                setRequestProperty("User-Agent", "NoonKeyboard-Android/${currentInstalledVersion()}")
                if (existingBytes > 0L) {
                    setRequestProperty("Range", "bytes=$existingBytes-")
                }
            }
            val code = conn.responseCode
            val appendMode = when (code) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    val contentLen = conn.contentLengthLong
                    if (total <= 0L && contentLen > 0L) total = existingBytes + contentLen
                    true
                }
                HttpURLConnection.HTTP_OK -> {
                    downloaded = 0L
                    val contentLen = conn.contentLengthLong
                    if (contentLen > 0L) total = contentLen
                    false
                }
                416 -> {
                    // النطاق مكتمل مسبقاً
                    if (total > 0L && pf.length() == total) {
                        if (ff.exists()) ff.delete()
                        if (pf.renameTo(ff)) {
                            mf.delete()
                            _state.value = UpdateUiState.ReadyToInstall(release, asset, ff)
                            return@withContext
                        }
                    }
                    pf.delete()
                    mf.delete()
                    _state.value = UpdateUiState.Paused(release, asset, 0L, total, "أُعيد تصفير الملف الجزئي — اضغط مواصلة للبدء من جديد")
                    return@withContext
                }
                else -> {
                    _state.value = UpdateUiState.Paused(
                        release,
                        asset,
                        downloaded,
                        total,
                        "تعذر التحميل من الخادم (رمز: $code) — يمكنك المحاولة والمواصلة مجدداً"
                    )
                    return@withContext
                }
            }

            val buf = ByteArray(16 * 1024)
            var lastEmit = 0L
            conn.inputStream.use { input ->
                FileOutputStream(pf, appendMode).use { out ->
                    while (true) {
                        if (cancelFlag.get()) {
                            out.flush()
                            _state.value = UpdateUiState.Paused(
                                release,
                                asset,
                                downloaded,
                                total,
                                "تم إيقاف التحميل مؤقتاً — يمكنك المواصلة من نفس النقطة"
                            )
                            return@withContext
                        }
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120L) {
                            lastEmit = now
                            _state.value = UpdateUiState.Downloading(release, asset, downloaded, total)
                        }
                    }
                    out.flush()
                }
            }

            if (total > 0L && pf.length() < total) {
                _state.value = UpdateUiState.Paused(
                    release,
                    asset,
                    pf.length(),
                    total,
                    "انقطع الاتصال قبل اكتمال الملف — تم حفظ التقدم ويمكنك المواصلة"
                )
                return@withContext
            }

            if (ff.exists()) ff.delete()
            if (pf.renameTo(ff)) {
                mf.delete()
                _state.value = UpdateUiState.ReadyToInstall(release, asset, ff)
            } else {
                _state.value = UpdateUiState.Error("تعذر حفظ ملف التحديث بعد اكتمال التحميل")
            }
        } catch (_: IOException) {
            _state.value = UpdateUiState.Paused(
                release,
                asset,
                pf.length().coerceAtLeast(downloaded),
                total,
                "توقف الإنترنت — تم حفظ التقدم ويمكنك المواصلة من حيث توقفت"
            )
        } catch (e: Exception) {
            _state.value = UpdateUiState.Paused(
                release,
                asset,
                pf.length().coerceAtLeast(downloaded),
                total,
                "توقف التحميل: ${e.localizedMessage ?: "خطأ غير متوقع"} — يمكنك المواصلة"
            )
        } finally {
            conn?.disconnect()
        }
    }

    fun openApkInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.stickers", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    fun saveZipToDownloads(context: Context, zipFile: File): Result<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, zipFile.name)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NoonUpdates")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("تعذر إنشاء الملف في مجلد التنزيلات")
            resolver.openOutputStream(uri)?.use { out ->
                zipFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: throw IOException("تعذر الكتابة إلى مجلد التنزيلات")
            "تم حفظ ${zipFile.name} في Downloads/NoonUpdates"
        } else {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.stickers", zipFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/zip")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            "تم فتح ملف ${zipFile.name}"
        }
    }

    fun resetState() {
        cancelFlag.set(true)
        _state.value = UpdateUiState.Idle
    }
}
