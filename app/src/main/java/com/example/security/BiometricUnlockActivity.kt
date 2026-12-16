package com.example.security

import android.os.Bundle
import android.view.WindowManager
import androidx.fragment.app.FragmentActivity

/**
 * نافذة شفافة محمية بـ FLAG_SECURE تُطلق من لوحة المفاتيح لعرض BiometricPrompt
 * وفتح خزنة كلمات المرور أو الحافظة المشفرة دون مغادرة التطبيق الذي يكتب فيه المستخدم.
 */
class BiometricUnlockActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        VaultLockManager.initialize(applicationContext)

        VaultLockManager.authenticateWithBiometric(
            activity = this,
            onSuccess = { finishSilently() },
            onError = { finishSilently() },
            onCancel = { finishSilently() }
        )
    }

    @Suppress("DEPRECATION")
    private fun finishSilently() {
        finish()
        overridePendingTransition(0, 0)
    }
}
