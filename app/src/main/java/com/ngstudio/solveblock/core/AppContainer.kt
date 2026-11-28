package com.ngstudio.solveblock.core

import android.app.Application
import androidx.compose.runtime.staticCompositionLocalOf
import com.ngstudio.solveblock.BuildVariant
import com.ngstudio.solveblock.data.LevelRepository
import com.ngstudio.solveblock.data.PlayerRepository
import com.ngstudio.solveblock.data.ProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** App-wide singletons (manual DI keeps the dependency list short). */
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val levels = LevelRepository(app)
    val progress = ProgressRepository(app, scope)
    val player = PlayerRepository(app, scope)
    val sound = SoundManager(app)
    val haptics = Haptics(app)
    val ads: AdService = BuildVariant.createAdService()

    init {
        scope.launch {
            player.state.collectLatest { s ->
                sound.sfxEnabled = s.settings.sfx
                sound.musicEnabled = s.settings.music
                haptics.enabled = s.settings.vibration
            }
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
