package com.example.security

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

data class OfflineAuditReport(
    val hasNoInternetPermission: Boolean,
    val hasNoNetworkStatePermission: Boolean,
    val isCloudBackupDisabled: Boolean,
    val requestedPermissions: List<String>,
    val isImeEnabled: Boolean,
    val isImeSelected: Boolean
) {
    val isFullyIsolated: Boolean
        get() = hasNoInternetPermission && hasNoNetworkStatePermission && isCloudBackupDisabled
}

/**
 * مدقق حقيقي يتحقق مباشرة من Android PackageManager و InputMethodManager
 * لإثبات غياب أي صلاحيات اتصال بالإنترنت أو نسخ احتياطي سحابي.
 */
object OfflineAuditEngine {

    fun runAudit(context: Context): OfflineAuditReport {
        val pm = context.packageManager
        val pkgName = context.packageName

        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                pkgName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_PERMISSIONS)
        }

        val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
        val hasInternet = perms.contains(Manifest.permission.INTERNET)
        val hasNetState = perms.contains(Manifest.permission.ACCESS_NETWORK_STATE)

        val appFlags = context.applicationInfo.flags
        val allowBackup = (appFlags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0

        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val enabledImes = imm?.enabledInputMethodList.orEmpty()
        val isEnabled = enabledImes.any { it.packageName == pkgName }

        val defaultIme = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ).orEmpty()
        val isSelected = defaultIme.startsWith("$pkgName/")

        return OfflineAuditReport(
            hasNoInternetPermission = !hasInternet,
            hasNoNetworkStatePermission = !hasNetState,
            isCloudBackupDisabled = !allowBackup,
            requestedPermissions = perms,
            isImeEnabled = isEnabled,
            isImeSelected = isSelected
        )
    }
}
