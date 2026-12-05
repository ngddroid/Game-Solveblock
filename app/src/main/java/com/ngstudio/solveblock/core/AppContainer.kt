package com.ngstudio.solveblock.core

import android.app.Application
import android.util.Log
import androidx.compose.runtime.staticCompositionLocalOf
import com.google.firebase.messaging.FirebaseMessaging
import com.ngstudio.solveblock.BuildVariant
import com.ngstudio.solveblock.data.LevelRepository
import com.ngstudio.solveblock.data.PlayerRepository
import com.ngstudio.solveblock.data.ProgressRepository
import com.ngstudio.solveblock.notifications.NotificationHelper
import com.ngstudio.solveblock.notifications.SolveBlockMessagingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** App-wide singletons (manual DI keeps the dependency list short). */
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val analytics = AnalyticsManager(app)
    val levels = LevelRepository(app)
    val progress = ProgressRepository(app, scope)
    val player = PlayerRepository(app, scope)
    val sound = SoundManager(app)
    val haptics = Haptics(app)
    val ads: AdService = BuildVariant.createAdService()

    private val _fcmToken = MutableStateFlow<String?>(null)
    val fcmToken: StateFlow<String?> = _fcmToken.asStateFlow()

    init {
        NotificationHelper.ensureChannels(app)
        refreshFcmToken()

        scope.launch {
            player.state.collectLatest { s ->
                sound.sfxEnabled = s.settings.sfx
                sound.musicEnabled = s.settings.music
                haptics.enabled = s.settings.vibration
                if (s.loaded) {
                    analytics.updatePlayerState(
                        currentLevel = progress.currentLevel(),
                        solvedCount = progress.solvedCount,
                        totalStars = progress.totalStars,
                        boardTheme = s.board,
                        ballSkin = s.ball,
                    )
                    if (s.settings.notifications && NotificationHelper.hasNotificationPermission(app)) {
                        NotificationHelper.scheduleDailyReminder(app)
                    } else if (!s.settings.notifications) {
                        NotificationHelper.cancelDailyReminder(app)
                    }
                }
            }
        }
    }

    fun updateFcmToken(token: String) {
        _fcmToken.value = token
    }

    fun refreshFcmToken() {
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result
                    _fcmToken.value = token
                    Log.w(SolveBlockMessagingService.TAG, "FCM_TOKEN=$token")
                } else {
                    task.exception?.let { analytics.recordException(it, "FCM token fetch failed") }
                }
            }
        } catch (t: Throwable) {
            analytics.recordException(t, "FirebaseMessaging.getInstance() failed")
        }
    }

    /** Loads everything the first screen needs; called from the splash. */
    suspend fun warmUp() {
        levels.load()
        progress.load()
        player.awaitLoaded()
    }
}

class SolveBlockApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

val LocalApp = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }
