package dev.hy.dome

import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {
    private val vm: LauncherVM by viewModels()

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { vm.lockAll() }
    }
    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val pkg = i.data?.schemeSpecificPart
            if (i.action == Intent.ACTION_PACKAGE_REMOVED && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false) && pkg != null) {
                vm.onPackageRemoved(pkg)
            } else {
                vm.refreshApps()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        vm.bio = { ok -> showBio(ok) }
        vm.bioAvailable = BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS

        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        val pf = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, pkgReceiver, pf, ContextCompat.RECEIVER_NOT_EXPORTED)

        setContent { MaterialTheme(colorScheme = darkColorScheme()) { DomeApp(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.homeTick++
    }

    override fun onStart() {
        super.onStart()
        runCatching { vm.host.startListening() }
        vm.refreshApps()
    }

    override fun onStop() {
        runCatching { vm.host.stopListening() }
        vm.lockAll()
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOff) }
        runCatching { unregisterReceiver(pkgReceiver) }
        super.onDestroy()
    }

    // ------------------------------------------------------------ отпечаток

    private fun showBio(onOk: () -> Unit) {
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Dome")
            .setSubtitle("Подтверди отпечатком")
            .setNegativeButtonText("Ввести PIN")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
            },
        )
        runCatching { prompt.authenticate(info) }
    }

    // ------------------------------------------------------------ лаунчер по умолчанию

    fun askDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    vm.toast = "Dome уже главный экран"
                    return
                }
                @Suppress("DEPRECATION")
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE)
                return
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (e: Exception) {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    // ------------------------------------------------------------ виджеты

    fun addWidget(info: AppWidgetProviderInfo, parent: Long) {
        if (vm.beginWidget(info, parent)) {
            continueWidget()
        } else {
            val id = vm.pending?.id ?: return
            val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(i, REQ_BIND)
            } catch (e: Exception) {
                vm.cancelWidget()
                vm.toast = "Не удалось добавить виджет"
            }
        }
    }

    private fun continueWidget() {
        val p = vm.pending ?: return
        if (p.info.configure != null) {
            try {
                vm.host.startAppWidgetConfigureActivityForResult(this, p.id, 0, REQ_CONFIG, null)
            } catch (e: Exception) {
                vm.finishWidget()
            }
        } else {
            vm.finishWidget()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_BIND -> if (resultCode == RESULT_OK) continueWidget() else vm.cancelWidget()
            REQ_CONFIG -> if (resultCode == RESULT_OK) vm.finishWidget() else vm.cancelWidget()
        }
    }

    companion object {
        private const val REQ_BIND = 101
        private const val REQ_CONFIG = 102
        private const val REQ_ROLE = 103
    }
}
