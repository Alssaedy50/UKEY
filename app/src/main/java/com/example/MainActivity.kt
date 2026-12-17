package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.VaultLockManager
import com.example.ui.ActivePopup
import com.example.ui.ShieldKeyboardMainScreen
import com.example.ui.ShieldKeyboardViewModel
import com.example.ui.theme.ShieldKeyboardTheme

class MainActivity : FragmentActivity() {

    private val viewModel: ShieldKeyboardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VaultLockManager.initialize(applicationContext)
        handleLaunchIntent(intent)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val activeTheme by viewModel.activeTheme.collectAsStateWithLifecycle()
            val activePopup by viewModel.activePopup.collectAsStateWithLifecycle()

            // فرض FLAG_SECURE دائماً على شاشات كلمات المرور والحافظة المشفرة وأداة التشفير
            val requiresForcedFlagSecure = activePopup == ActivePopup.SECURITY_GATE ||
                activePopup == ActivePopup.PASSWORD_VAULT ||
                activePopup == ActivePopup.PRIVATE_CLIPBOARD ||
                activePopup == ActivePopup.CRYPTO_WORKBENCH

            LaunchedEffect(settings.screenShieldEnabled, requiresForcedFlagSecure) {
                if (settings.screenShieldEnabled || requiresForcedFlagSecure) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            ShieldKeyboardTheme(keyboardTheme = activeTheme) {
                ShieldKeyboardMainScreen(
                    viewModel = viewModel,
                    onOpenImeSettings = {
                        runCatching {
                            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        }
                    },
                    onOpenImePicker = {
                        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showInputMethodPicker()
                    },
                    onRequestBiometric = {
                        viewModel.unlockWithBiometric(this)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(launchIntent: Intent?) {
        when (launchIntent?.getStringExtra("open_popup")) {
            "design_studio" -> viewModel.openPopup(ActivePopup.THEMES)
            "settings" -> viewModel.openPopup(ActivePopup.SETTINGS)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStatus()
    }
}
