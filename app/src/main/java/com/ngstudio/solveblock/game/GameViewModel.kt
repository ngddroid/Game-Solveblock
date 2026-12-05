package com.ngstudio.solveblock.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ngstudio.solveblock.BuildVariant
import com.ngstudio.solveblock.core.AppContainer
import com.ngstudio.solveblock.data.DayClock
import com.ngstudio.solveblock.data.Economy
import com.ngstudio.solveblock.data.MechanicIntro
import com.ngstudio.solveblock.data.Worlds
import com.ngstudio.solveblock.engine.Level
import com.ngstudio.solveblock.engine.Trace
import com.ngstudio.solveblock.engine.Tutorials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface GameMode {
    data class Campaign(val level: Int) : GameMode
    data class Daily(val day: Long) : GameMode
}

data class WinResult(
    val stars: Int,
    val moves: Int,
    val par: Int,
    val coins: Int,
    val gemCoins: Int,
    val chestCoins: Int,
    val gems: Int,
    val firstClear: Boolean,
    val newBest: Boolean,
    val dailyStreak: Int = 0,
    val doubled: Boolean = false,
) {
    val total get() = coins + gemCoins + chestCoins
}

data class GameUi(
    val loading: Boolean = true,
    val title: String = "",
    val subtitle: String = "",
    val levelNumber: Int = 0,
    val daily: Boolean = false,
    val par: Int = 0,
    val moves: Int = 0,
    val rolling: Boolean = false,
    val win: WinResult? = null,
    val paused: Boolean = false,
    val intro: MechanicIntro.Info? = null,
    val tutorial: String? = null,
    val toast: String? = null,
    val canUndo: Boolean = false,
    val hasNext: Boolean = false,
    val hintBusy: Boolean = false,
)

class GameViewModel(private val app: AppContainer, val mode: GameMode) : ViewModel(), BoardScene.Listener {
    private val _ui = MutableStateFlow(GameUi())
    val ui: StateFlow<GameUi> = _ui.asStateFlow()

    var controller: GameController? = null
        private set
    private var scene: BoardScene? = null
    private var gemsThisRun = 0
    private var hintsThisLevel = 0
    private var startedAt = System.currentTimeMillis()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        app.levels.load()
        val level: Level = when (mode) {
            is GameMode.Campaign -> app.levels.level(mode.level)
            is GameMode.Daily -> app.levels.daily(DayClock.dailyIndex(mode.day, app.levels.dailyCount))
        }
        controller = GameController(level)
        val player = app.player.awaitLoaded()
        val (title, subtitle) = when (mode) {
            is GameMode.Campaign -> "LEVEL ${mode.level}" to "${Worlds.of(mode.level)} · Chapter ${Worlds.chapterOf(mode.level)}"
            is GameMode.Daily -> "DAILY" to "Daily Challenge #${DayClock.dailyIndex(mode.day, app.levels.dailyCount)}"
        }
        val tutorial = (mode as? GameMode.Campaign)?.level?.takeIf { it <= Tutorials.count }?.let { Tutorials.hints[it - 1] }
        _ui.value = GameUi(
            loading = false,
            title = title,
            subtitle = subtitle,
            levelNumber = (mode as? GameMode.Campaign)?.level ?: 0,
            daily = mode is GameMode.Daily,
            par = level.par,
            tutorial = tutorial,
            hasNext = mode is GameMode.Campaign && mode.level < app.levels.count,
            intro = MechanicIntro.firstUnseen(level.mechanics, player.seenMechanics),
        )
        startedAt = System.currentTimeMillis()
        val levelId = when (mode) {
            is GameMode.Campaign -> mode.level
            is GameMode.Daily -> DayClock.dailyIndex(mode.day, app.levels.dailyCount)
        }
        app.analytics.logLevelStart(levelId, isDaily = mode is GameMode.Daily)
    }

    fun attach(scene: BoardScene) {
        this.scene = scene
        updateGuide()
    }

    private fun updateGuide() {
        val c = controller ?: return
        val s = scene ?: return
        val m = mode
        s.guideMove = if (m is GameMode.Campaign && m.level <= 2) c.hintFromSolution() ?: -1 else -1
    }

    // ---------------------------------------------------------------- board callbacks

    override fun onMoved() {
        val c = controller ?: return
        _ui.update { it.copy(moves = c.moves, canUndo = c.canUndo) }
        updateGuide()
    }

    override fun onRollStarted() {
        _ui.update { it.copy(rolling = true, canUndo = false) }
    }

    override fun onGem(cell: Int) {
        gemsThisRun++
    }

    override fun onRollFinished(trace: Trace) {
        val c = controller ?: return
        viewModelScope.launch {
            val moves = c.moves
            val par = c.level.par
            val stars = Economy.stars(moves, par)
            val gems = trace.gems.size
            val result = when (val m = mode) {
                is GameMode.Campaign -> {
                    val rec = app.progress.record(m.level, stars, moves, gemsTaken = gems > 0)
                    val coins = Economy.clearCoins(stars, rec.previousStars)
                    val gemCoins = if (rec.firstClear) gems * 5 else 0
                    val chest = if (rec.firstClear) Economy.chestCoins(m.level) else 0
                    app.player.addCoins(coins + gemCoins + chest)
                    if (rec.firstClear) {
                        app.player.addGems(gems)
                        if (hintsThisLevel == 0) app.player.addNoHintSolve()
                    }
                    WinResult(stars, moves, par, coins, gemCoins, chest, if (rec.firstClear) gems else 0, rec.firstClear, rec.newBest && !rec.firstClear)
                }
                is GameMode.Daily -> {
                    val streak = app.player.completeDaily(m.day)
                    val coins = if (streak > 0) Economy.dailyCoins(streak) else 0
                    app.player.addCoins(coins)
                    if (streak > 0) app.player.addGems(gems)
                    WinResult(stars, moves, par, coins, 0, 0, if (streak > 0) gems else 0, streak > 0, false, dailyStreak = streak)
                }
            }
            app.player.addPlaySeconds((System.currentTimeMillis() - startedAt) / 1000)
            app.analytics.logLevelComplete(
                level = c.level.number,
                isDaily = mode is GameMode.Daily,
                stars = result.stars,
                moves = result.moves,
                par = result.par,
                hintsUsed = hintsThisLevel,
                firstClear = result.firstClear,
            )
            app.analytics.logEarnCoins(result.total, if (mode is GameMode.Daily) "daily_win" else "level_win")
            app.analytics.logEarnGems(result.gems, if (mode is GameMode.Daily) "daily_win" else "level_win")
            _ui.update { it.copy(rolling = false, win = result) }
            if (com.ngstudio.solveblock.BuildConfig.DEBUG) {
                android.util.Log.w("SBQA", "win level=${c.level.number} stars=${result.stars} moves=${result.moves} par=${result.par} coins=${result.total}")
            }
        }
    }

    // ---------------------------------------------------------------- actions

    fun undo() {
        val c = controller ?: return
        val s = scene ?: return
        if (s.busy) return
        val m = c.undo() ?: return
        s.animateUndo(m)
        _ui.update { it.copy(moves = c.moves, canUndo = c.canUndo) }
        updateGuide()
    }

    fun restart() {
        val c = controller ?: return
        c.restart()
        scene?.reset()
        gemsThisRun = 0
        _ui.update { it.copy(moves = 0, canUndo = false, rolling = false, win = null, paused = false) }
        updateGuide()
    }

    fun hint() {
        val c = controller ?: return
        val s = scene ?: return
        if (s.busy || _ui.value.hintBusy) return
        _ui.update { it.copy(hintBusy = true) }
        viewModelScope.launch {
            val fromSolution = c.hintFromSolution()
            val move = fromSolution ?: withContext(Dispatchers.Default) { GameController.searchHint(c.cells.copyOf(), c.n) }
            if (move == null || !c.isLegal(move)) {
                _ui.update { it.copy(hintBusy = false, toast = "You're far off the path — try Undo or Restart") }
                return@launch
            }
            if (!app.player.useHint(Economy.HINT_COST)) {
                if (BuildVariant.UNLOCK_WITH_AD && app.ads.isAvailable) {
                    // Debug: any locked thing can be unlocked with the (fake) rewarded ad.
                    _ui.update { it.copy(hintBusy = false) }
                    app.ads.showRewarded("free_hint") { ok ->
                        if (ok) {
                            hintsThisLevel++
                            app.analytics.logHintUsed(_ui.value.levelNumber, _ui.value.daily, viaAd = true)
                            s.showHint(move)
                        }
                    }
                    return@launch
                }
                _ui.update { it.copy(hintBusy = false, toast = "Not enough coins for a hint (${Economy.HINT_COST})") }
                return@launch
            }
            hintsThisLevel++
            app.analytics.logHintUsed(_ui.value.levelNumber, _ui.value.daily, viaAd = false)
            s.showHint(move)
            _ui.update { it.copy(hintBusy = false) }
        }
    }

    fun setPaused(p: Boolean) = _ui.update { it.copy(paused = p) }

    fun clearToast() = _ui.update { it.copy(toast = null) }

    fun dismissIntro() {
        val info = _ui.value.intro ?: return
        viewModelScope.launch {
            app.player.markMechanicSeen(info.flag)
            val seen = app.player.state.value.seenMechanics or info.flag
            val next = controller?.level?.let { MechanicIntro.firstUnseen(it.mechanics, seen) }
            _ui.update { it.copy(intro = next) }
        }
    }

    /** Rewarded ad doubles the base coin reward once. */
    fun doubleReward() {
        val win = _ui.value.win ?: return
        if (win.doubled || win.total == 0 || !app.ads.isAvailable) return
        app.ads.showRewarded("double_reward") { ok ->
            if (!ok) return@showRewarded
            viewModelScope.launch {
                app.player.addCoins(win.total)
                app.analytics.logEarnCoins(win.total, "double_reward_ad")
                _ui.update { it.copy(win = win.copy(doubled = true)) }
            }
        }
    }
}
