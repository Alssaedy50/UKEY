package com.example.security

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * مستقبل حماية إلغاء التثبيت (مسؤول جهاز بدون أي صلاحيات قفل أو مسح)
 * وإدارة إخفاء/إظهار أيقونة التطبيق من الشاشة الرئيسية بأمان.
 */
class NoonUninstallGuardReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "إيقاف حماية نُون سيسمح بإلغاء تثبيت الكيبورد وحذف بياناته المحلية. يُنصح بحفظ نسخة احتياطية مشفّرة أولاً."
    }

    companion object {
        const val LAUNCHER_ALIAS_CLASS = "com.example.LauncherAlias"

        fun adminComponent(context: Context): ComponentName =
            ComponentName(context.applicationContext, NoonUninstallGuardReceiver::class.java)

        fun isUninstallProtectionEnabled(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return false
            return runCatching { dpm.isAdminActive(adminComponent(context)) }.getOrDefault(false)
        }

        fun buildEnableAdminIntent(context: Context): Intent {
            return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "يمنع هذا الخيار حذف كيبورد نُون عن طريق الخطأ للحفاظ على الخزنة وبياناتك. يمكنك إيقافه في أي وقت من إعدادات التطبيق."
                )
            }
        }

        fun disableUninstallProtection(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return false
            return runCatching {
                val comp = adminComponent(context)
                if (dpm.isAdminActive(comp)) {
                    dpm.removeActiveAdmin(comp)
                }
                true
            }.getOrDefault(false)
        }

        fun isAppIconHidden(context: Context): Boolean {
            val pm = context.packageManager
            val alias = ComponentName(context.packageName, LAUNCHER_ALIAS_CLASS)
            val state = runCatching { pm.getComponentEnabledSetting(alias) }
                .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }

        fun setAppIconHidden(context: Context, hidden: Boolean): Boolean {
            val pm = context.packageManager
            val alias = ComponentName(context.packageName, LAUNCHER_ALIAS_CLASS)
            val newState = if (hidden) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            return runCatching {
                pm.setComponentEnabledSetting(alias, newState, PackageManager.DONT_KILL_APP)
                true
            }.getOrDefault(false)
        }
    }
}
