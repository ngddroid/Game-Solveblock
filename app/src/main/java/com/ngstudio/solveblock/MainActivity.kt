package com.ngstudio.solveblock

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ngstudio.solveblock.core.InAppUpdateManager
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.SolveBlockApp
import com.ngstudio.solveblock.notifications.NotificationHelper
import com.ngstudio.solveblock.ui.AppRoot
import com.ngstudio.solveblock.ui.Tabs
import com.ngstudio.solveblock.ui.theme.SolveBlockTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val app get() = (application as SolveBlockApp).container
    private lateinit var inAppUpdateManager: InAppUpdateManager
    private val pendingTab = MutableStateFlow<Int?>(null)
    private var notificationPermissionCallback: ((Boolean) -> Unit)? = null
    private var systemSplash by mutableStateOf(true)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            app.analytics.logNotificationPermission(granted)
            if (granted) {
                NotificationHelper.scheduleDailyReminder(this)
            }
            notificationPermissionCallback?.invoke(granted)
            notificationPermissionCallback = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) systemSplash = true else systemSplash = false
        installSplashScreen().setOnExitAnimationListener {
            it.remove()
            systemSplash = false
        }
        super.onCreate(savedInstanceState)
        inAppUpdateManager = InAppUpdateManager(this, app.analytics)
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        hideSystemBars()
        inAppUpdateManager.checkForUpdates()
        setContent {
            val updateDownloaded by inAppUpdateManager.updateDownloaded.collectAsStateWithLifecycle()
            val tabOverride by pendingTab.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalApp provides app) {
                SolveBlockTheme {
                    AppRoot(
                        studioStarted = !systemSplash,
                        updateDownloaded = updateDownloaded,
                        onCompleteUpdate = { inAppUpdateManager.completeFlexibleUpdate() },
                        onDismissUpdate = { inAppUpdateManager.dismissDownloadedPrompt() },
                        pendingTab = tabOverride,
                        onConsumePendingTab = { pendingTab.value = null },
                        onRequestNotificationPermission = ::requestNotificationPermission,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val tab = when (intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_TAB)) {
            NotificationHelper.TAB_SHOP -> Tabs.SHOP
            NotificationHelper.TAB_LEVELS -> Tabs.LEVELS
            NotificationHelper.TAB_DAILY -> Tabs.DAILY
            NotificationHelper.TAB_HOME -> Tabs.HOME
            else -> null
        }
        if (tab != null) {
            pendingTab.value = tab
            intent?.removeExtra(NotificationHelper.EXTRA_OPEN_TAB)
        }
    }

    private fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val enabled = NotificationHelper.hasNotificationPermission(this)
            onResult(enabled)
            return
        }
        if (NotificationHelper.hasNotificationPermission(this)) {
            onResult(true)
            return
        }
        notificationPermissionCallback = onResult
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Full-screen, game style; a swipe from the edge shows the bars briefly. */
    private fun hideSystemBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onStart() {
        super.onStart()
        app.sound.onForeground(true)
    }

    override fun onResume() {
        super.onResume()
        inAppUpdateManager.onResume()
    }

    override fun onStop() {
        app.sound.onForeground(false)
        super.onStop()
    }

    override fun onDestroy() {
        inAppUpdateManager.dispose()
        super.onDestroy()
    }
}
