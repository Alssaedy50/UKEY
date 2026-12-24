package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.updater.GitHubUpdateManager
import com.example.updater.UpdateUiState
import kotlinx.coroutines.launch
import java.util.Locale

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0.0 MB"
    return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubUpdateBottomSheet(
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by GitHubUpdateManager.state.collectAsStateWithLifecycle()
    var actionNotice by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = "التحديثات (GitHub)",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "الإصدار المثبّت حالياً: v${GitHubUpdateManager.currentInstalledVersion()}",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Text(
                    text = "لا يتصل التطبيق بالإنترنت تلقائياً أبداً ولا يرسل إشعارات تحديث وهمية. يتم الفحص والتحميل فقط عند ضغطك يدوياً، مع دعم المواصلة من نفس النقطة عند انقطاع الإنترنت.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            when (val st = state) {
                is UpdateUiState.Idle -> {
                    Button(
                        onClick = {
                            actionNotice = null
                            scope.launch { GitHubUpdateManager.checkLatestRelease(ctx) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("فحص آخر إصدار متوفر في GitHub")
                    }
                }

                is UpdateUiState.Checking -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("جاري التحقق من آخر إصدار في GitHub...", fontSize = 13.5.sp)
                    }
                }

                is UpdateUiState.UpToDate -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "أنت تستخدم أحدث إصدار بالفعل",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "المثبّت: v${st.currentVersion} • الأحدث في GitHub: ${st.latestTag}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { scope.launch { GitHubUpdateManager.checkLatestRelease(ctx) } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("إعادة الفحص")
                    }
                }

                is UpdateUiState.UpdateAvailable -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "يتوفر إصدار أحدث: ${st.release.tagName}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (st.release.body.isNotBlank()) {
                                Text(
                                    text = st.release.body.take(360),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (st.release.assets.size > 1) {
                                Text("اختر نوع الملف (APK أو ZIP):", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    st.release.assets.forEach { a ->
                                        FilterChip(
                                            selected = st.selectedAsset.name == a.name,
                                            onClick = { GitHubUpdateManager.selectAsset(ctx, a) },
                                            label = {
                                                Text(
                                                    "${if (a.isApk) "APK" else "ZIP"} (${formatMb(a.sizeBytes)})",
                                                    fontSize = 12.sp
                                                )
                                            }
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "الملف: ${st.selectedAsset.name} (${formatMb(st.selectedAsset.sizeBytes)})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (st.alreadyDownloadedFile != null) {
                        Button(
                            onClick = {
                                val res = if (st.selectedAsset.isApk) {
                                    GitHubUpdateManager.openApkInstaller(ctx, st.alreadyDownloadedFile).map { "تم فتح مثبّت أندرويد" }
                                } else {
                                    GitHubUpdateManager.saveZipToDownloads(ctx, st.alreadyDownloadedFile)
                                }
                                actionNotice = res.fold(onSuccess = { it }, onFailure = { it.localizedMessage })
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(if (st.selectedAsset.isApk) "الملف جاهز — تثبيت الآن" else "الملف جاهز — حفظ ZIP في التنزيلات")
                        }
                    } else {
                        val hasPartial = st.existingPartialBytes > 0L
                        Button(
                            onClick = {
                                actionNotice = null
                                scope.launch {
                                    GitHubUpdateManager.downloadOrResume(ctx, st.release, st.selectedAsset)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                if (hasPartial) Icons.Rounded.PlayArrow else Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (hasPartial) {
                                    "مواصلة التحميل من ${formatMb(st.existingPartialBytes)}"
                                } else {
                                    "تحميل ${if (st.selectedAsset.isApk) "APK" else "ZIP"} الآن"
                                }
                            )
                        }
                    }
                }

                is UpdateUiState.Downloading -> {
                    val progress = if (st.totalBytes > 0L) {
                        (st.downloadedBytes.toFloat() / st.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Text(
                        text = "جاري تحميل ${st.asset.name}...",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp
                    )
                    if (st.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                        Text(
                            text = "${formatMb(st.downloadedBytes)} / ${formatMb(st.totalBytes)} (${(progress * 100).toInt()}%)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(text = "تم تحميل ${formatMb(st.downloadedBytes)}", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { GitHubUpdateManager.pauseDownload() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إيقاف مؤقت (مع حفظ التقدم)")
                    }
                }

                is UpdateUiState.Paused -> {
                    val progress = if (st.totalBytes > 0L) {
                        (st.downloadedBytes.toFloat() / st.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Text(
                        text = st.message,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
                    if (st.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                        Text(
                            text = "المحفوظ: ${formatMb(st.downloadedBytes)} / ${formatMb(st.totalBytes)} (${(progress * 100).toInt()}%)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            actionNotice = null
                            scope.launch {
                                GitHubUpdateManager.downloadOrResume(ctx, st.release, st.asset)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("مواصلة التحميل من حيث توقف")
                    }
                }

                is UpdateUiState.ReadyToInstall -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("اكتمل تحميل ${st.release.tagName} بنجاح", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("${st.asset.name} (${formatMb(st.file.length())})", fontSize = 12.sp)
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val res = if (st.asset.isApk) {
                                GitHubUpdateManager.openApkInstaller(ctx, st.file).map { "تم فتح مثبّت أندرويد" }
                            } else {
                                GitHubUpdateManager.saveZipToDownloads(ctx, st.file)
                            }
                            actionNotice = res.fold(onSuccess = { it }, onFailure = { it.localizedMessage })
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (st.asset.isApk) "تثبيت التحديث الآن" else "حفظ ملف ZIP في التنزيلات")
                    }
                }

                is UpdateUiState.Error -> {
                    Text(
                        text = st.message,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = { scope.launch { GitHubUpdateManager.checkLatestRelease(ctx) } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("إعادة المحاولة")
                    }
                }
            }

            actionNotice?.let { msg ->
                Text(
                    text = msg,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
