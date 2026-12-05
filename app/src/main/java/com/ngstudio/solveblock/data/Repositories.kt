package com.ngstudio.solveblock.data

import android.content.Context
import androidx.core.util.AtomicFile
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ngstudio.solveblock.engine.Level
import com.ngstudio.solveblock.engine.LevelCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.TimeZone

const val TOTAL_LEVELS = 10_000
const val LEVELS_PER_CHAPTER = 50

/** Local calendar day number, used for dailies and streaks (no java.time needed on API 24). */
object DayClock {
    fun today(): Long {
        val now = System.currentTimeMillis()
        return (now + TimeZone.getDefault().getOffset(now)) / 86_400_000L
    }

    /** Day 1 of the daily-challenge pack is 2026-01-01. */
    private const val BASE_DAY = 20_454L

    fun dailyIndex(day: Long, count: Int): Int = (Math.floorMod(day - BASE_DAY, count.toLong()) + 1).toInt()

    fun millisToNextDay(): Long {
        val now = System.currentTimeMillis()
        val local = now + TimeZone.getDefault().getOffset(now)
        return 86_400_000L - (local % 86_400_000L)
    }
}

/** The two level packs shipped in assets. */
class LevelRepository(private val context: Context) {
    @Volatile private var main: LevelCodec.Pack? = null
    @Volatile private var daily: LevelCodec.Pack? = null

    suspend fun load() = withContext(Dispatchers.IO) {
        if (main == null) main = LevelCodec.Pack(context.assets.open("levels/levels.sblv").use { it.readBytes() })
        if (daily == null) daily = LevelCodec.Pack(context.assets.open("levels/daily.sblv").use { it.readBytes() })
    }

    val count: Int get() = main?.count ?: TOTAL_LEVELS
    val dailyCount: Int get() = daily?.count ?: 2000

    fun level(n: Int): Level = (main ?: error("levels not loaded")).level(n)
    fun daily(index: Int): Level = (daily ?: error("daily not loaded")).level(index)
    fun sizeOf(n: Int): Int = main?.sizeOf(n) ?: 4
}

/**
 * Per-level progress: 2 bytes per level — [stars (2 bits) | unlockedByAd (bit 2) | gemsTaken (bit 3)]
 * and best move count. Held in memory, saved atomically after each change.
 */
class ProgressRepository(context: Context, private val scope: CoroutineScope) {
    private val file = AtomicFile(java.io.File(context.filesDir, "progress.bin"))
    private val data = ByteArray((TOTAL_LEVELS + 1) * 2)
    private val mutex = Mutex()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    var solvedCount = 0; private set
    var perfectCount = 0; private set
    var totalStars = 0; private set

    suspend fun load() = withContext(Dispatchers.IO) {
        try {
            val bytes = file.readFully()
            System.arraycopy(bytes, 0, data, 0, minOf(bytes.size, data.size))
        } catch (_: java.io.FileNotFoundException) {
        }
        recount()
        _version.value++
    }

    private fun recount() {
        var s = 0; var p = 0; var st = 0
        for (n in 1..TOTAL_LEVELS) {
            val stars = stars(n)
            if (stars > 0) { s++; st += stars }
            if (stars == 3) p++
        }
        solvedCount = s; perfectCount = p; totalStars = st
    }

    fun stars(n: Int): Int = if (n in 1..TOTAL_LEVELS) data[n * 2].toInt() and 3 else 0
    fun bestMoves(n: Int): Int = if (n in 1..TOTAL_LEVELS) data[n * 2 + 1].toInt() and 0xFF else 0
    fun isSolved(n: Int) = stars(n) > 0
    private fun adUnlocked(n: Int) = n in 1..TOTAL_LEVELS && (data[n * 2].toInt() and 4) != 0
    fun gemsTaken(n: Int) = n in 1..TOTAL_LEVELS && (data[n * 2].toInt() and 8) != 0

    /** Only level 1 starts unlocked; each clear unlocks the next. Debug builds can unlock any level via an ad. */
    fun isUnlocked(n: Int): Boolean = n == 1 || (n in 2..TOTAL_LEVELS && (isSolved(n - 1) || adUnlocked(n) || isSolved(n)))

    /** The level the big Play button opens: the first unlocked, unsolved level after the furthest progress. */
    fun currentLevel(): Int {
        var furthest = 0
        for (n in TOTAL_LEVELS downTo 1) if (isSolved(n)) { furthest = n; break }
        // Prefer the first gap if the player skipped ahead via an ad unlock.
        for (n in 1..furthest) if (!isSolved(n) && isUnlocked(n)) return n
        return (furthest + 1).coerceAtMost(TOTAL_LEVELS)
    }

    class Record(val previousStars: Int, val firstClear: Boolean, val newBest: Boolean)

    fun record(n: Int, stars: Int, moves: Int, gemsTaken: Boolean): Record {
        val prev = stars(n)
        val prevBest = bestMoves(n)
        var b = data[n * 2].toInt()
        b = (b and 3.inv()) or maxOf(prev, stars)
        if (gemsTaken) b = b or 8
        data[n * 2] = b.toByte()
        val newBest = prevBest == 0 || moves < prevBest
        if (newBest) data[n * 2 + 1] = moves.coerceIn(1, 255).toByte()
        recount()
        persist()
        return Record(prev, prev == 0, newBest)
    }

    fun unlockByAd(n: Int) {
        if (n !in 1..TOTAL_LEVELS) return
        data[n * 2] = (data[n * 2].toInt() or 4).toByte()
        persist()
    }

    fun unlockAll() {
        for (n in 1..TOTAL_LEVELS) data[n * 2] = (data[n * 2].toInt() or 4).toByte()
        persist()
    }

    fun reset() {
        data.fill(0)
        recount()
        persist()
    }

    private fun persist() {
        _version.value++
        val snapshot = data.copyOf()
        scope.launch(Dispatchers.IO) {
            mutex.withLock {
                val out = file.startWrite()
                try {
                    out.write(snapshot)
                    file.finishWrite(out)
                } catch (e: Exception) {
                    file.failWrite(out)
                }
            }
        }
    }
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "player")

data class Settings(
    val sfx: Boolean = true,
    val music: Boolean = true,
    val vibration: Boolean = true,
    val pathGlow: Boolean = true,
    val fastBall: Boolean = false,
    val notifications: Boolean = true,
)

data class PlayerState(
    val loaded: Boolean = false,
    val coins: Int = 200,
    val gemsTotal: Int = 0,
    val freeHints: Int = 3,
    val ownedBalls: Set<String> = setOf("steel", "aqua", "ruby"),
    val ownedBoards: Set<String> = setOf("royal"),
    val ownedTrails: Set<String> = setOf("none"),
    val ball: String = "ruby",
    val board: String = "royal",
    val trail: String = "none",
    val settings: Settings = Settings(),
    val onboardingDone: Boolean = false,
    val notificationPrompted: Boolean = false,
    val seenMechanics: Int = 0,
    val loginNextIndex: Int = 0,
    val loginLastDay: Long = -1,
    val loginDays: Int = 0,
    val loginCycles: Int = 0,
    val wheelLastDay: Long = -1,
    val dailyDone: Set<Long> = emptySet(),
    val dailyStreak: Int = 0,
    val dailyLastDay: Long = -1,
    val dailyTotal: Int = 0,
    val claimed: Set<String> = emptySet(),
    val hintsUsed: Int = 0,
    val purchases: Int = 0,
    val noHintSolves: Int = 0,
    val playSeconds: Long = 0,
) {
    val ownedCount get() = ownedBalls.size + ownedBoards.size + ownedTrails.size
}

/** Coins, inventory, settings, dailies and stats in Preferences DataStore. */
class PlayerRepository(private val context: Context, scope: CoroutineScope) {
    private object K {
        val coins = intPreferencesKey("coins")
        val gems = intPreferencesKey("gems")
        val freeHints = intPreferencesKey("free_hints")
        val balls = stringSetPreferencesKey("balls")
        val boards = stringSetPreferencesKey("boards")
        val trails = stringSetPreferencesKey("trails")
        val ball = stringPreferencesKey("ball")
        val board = stringPreferencesKey("board")
        val trail = stringPreferencesKey("trail")
        val sfx = booleanPreferencesKey("sfx")
        val music = booleanPreferencesKey("music")
        val vibration = booleanPreferencesKey("vibration")
        val pathGlow = booleanPreferencesKey("path_glow")
        val fastBall = booleanPreferencesKey("fast_ball")
        val notifications = booleanPreferencesKey("notifications")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val notificationPrompted = booleanPreferencesKey("notification_prompted")
        val seenMech = intPreferencesKey("seen_mechanics")
        val loginNext = intPreferencesKey("login_next")
        val loginLast = longPreferencesKey("login_last")
        val loginDays = intPreferencesKey("login_days")
        val loginCycles = intPreferencesKey("login_cycles")
        val wheelLast = longPreferencesKey("wheel_last")
        val dailyDone = stringSetPreferencesKey("daily_done")
        val dailyStreak = intPreferencesKey("daily_streak")
        val dailyLast = longPreferencesKey("daily_last")
        val dailyTotal = intPreferencesKey("daily_total")
        val claimed = stringSetPreferencesKey("claimed")
        val hintsUsed = intPreferencesKey("hints_used")
        val purchases = intPreferencesKey("purchases")
        val noHint = intPreferencesKey("no_hint_solves")
        val playSeconds = longPreferencesKey("play_seconds")
    }

    private val store = context.dataStore
    private val defaults = PlayerState()

    val state: StateFlow<PlayerState> = store.data.map { p ->
        PlayerState(
            loaded = true,
            coins = p[K.coins] ?: defaults.coins,
            gemsTotal = p[K.gems] ?: 0,
            freeHints = p[K.freeHints] ?: defaults.freeHints,
            ownedBalls = p[K.balls] ?: defaults.ownedBalls,
            ownedBoards = p[K.boards] ?: defaults.ownedBoards,
            ownedTrails = p[K.trails] ?: defaults.ownedTrails,
            ball = p[K.ball] ?: defaults.ball,
            board = p[K.board] ?: defaults.board,
            trail = p[K.trail] ?: defaults.trail,
            settings = Settings(
                sfx = p[K.sfx] ?: true, music = p[K.music] ?: true, vibration = p[K.vibration] ?: true,
                pathGlow = p[K.pathGlow] ?: true, fastBall = p[K.fastBall] ?: false,
                notifications = p[K.notifications] ?: true,
            ),
            onboardingDone = p[K.onboarding] ?: false,
            notificationPrompted = p[K.notificationPrompted] ?: false,
            seenMechanics = p[K.seenMech] ?: 0,
            loginNextIndex = p[K.loginNext] ?: 0,
            loginLastDay = p[K.loginLast] ?: -1,
            loginDays = p[K.loginDays] ?: 0,
            loginCycles = p[K.loginCycles] ?: 0,
            wheelLastDay = p[K.wheelLast] ?: -1,
            dailyDone = (p[K.dailyDone] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet(),
            dailyStreak = p[K.dailyStreak] ?: 0,
            dailyLastDay = p[K.dailyLast] ?: -1,
            dailyTotal = p[K.dailyTotal] ?: 0,
            claimed = p[K.claimed] ?: emptySet(),
            hintsUsed = p[K.hintsUsed] ?: 0,
            purchases = p[K.purchases] ?: 0,
            noHintSolves = p[K.noHint] ?: 0,
            playSeconds = p[K.playSeconds] ?: 0,
        )
    }.stateIn(scope, SharingStarted.Eagerly, defaults)

    suspend fun awaitLoaded(): PlayerState = state.first { it.loaded }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        store.edit { block(it) }
    }

    private fun MutablePreferences.coins() = this[K.coins] ?: defaults.coins

    suspend fun addCoins(n: Int) = edit { it[K.coins] = (it.coins() + n).coerceAtLeast(0) }

    /** Returns false (and changes nothing) when the player can't afford it. */
    suspend fun spend(n: Int): Boolean {
        var ok = false
        edit {
            val c = it.coins()
            if (c >= n) { it[K.coins] = c - n; ok = true }
        }
        return ok
    }

    suspend fun addGems(n: Int) = edit { it[K.gems] = (it[K.gems] ?: 0) + n }

    suspend fun useHint(paidWithCoins: Int): Boolean {
        var ok = false
        edit {
            val free = it[K.freeHints] ?: defaults.freeHints
            if (free > 0) {
                it[K.freeHints] = free - 1; ok = true
            } else if (it.coins() >= paidWithCoins) {
                it[K.coins] = it.coins() - paidWithCoins; ok = true
            }
            if (ok) it[K.hintsUsed] = (it[K.hintsUsed] ?: 0) + 1
        }
        return ok
    }

    suspend fun addFreeHints(n: Int) = edit { it[K.freeHints] = (it[K.freeHints] ?: defaults.freeHints) + n }

    suspend fun buy(item: ShopItem): Boolean {
        var ok = false
        edit {
            val c = it.coins()
            if (c < item.price) return@edit
            it[K.coins] = c - item.price
            val key = when (item.type) { ItemType.BALL -> K.balls; ItemType.BOARD -> K.boards; ItemType.TRAIL -> K.trails }
            val def = when (item.type) { ItemType.BALL -> defaults.ownedBalls; ItemType.BOARD -> defaults.ownedBoards; ItemType.TRAIL -> defaults.ownedTrails }
            it[key] = (it[key] ?: def) + item.id
            it[K.purchases] = (it[K.purchases] ?: 0) + 1
            ok = true
        }
        return ok
    }

    suspend fun grant(item: ShopItem) = edit {
        val key = when (item.type) { ItemType.BALL -> K.balls; ItemType.BOARD -> K.boards; ItemType.TRAIL -> K.trails }
        val def = when (item.type) { ItemType.BALL -> defaults.ownedBalls; ItemType.BOARD -> defaults.ownedBoards; ItemType.TRAIL -> defaults.ownedTrails }
        it[key] = (it[key] ?: def) + item.id
    }

    suspend fun equip(item: ShopItem) = edit {
        when (item.type) {
            ItemType.BALL -> it[K.ball] = item.id
            ItemType.BOARD -> it[K.board] = item.id
            ItemType.TRAIL -> it[K.trail] = item.id
        }
    }

    suspend fun updateSettings(s: Settings) = edit {
        it[K.sfx] = s.sfx; it[K.music] = s.music; it[K.vibration] = s.vibration
        it[K.pathGlow] = s.pathGlow; it[K.fastBall] = s.fastBall
        it[K.notifications] = s.notifications
    }

    suspend fun setOnboardingDone(done: Boolean) = edit { it[K.onboarding] = done }

    suspend fun setNotificationPrompted(prompted: Boolean) = edit { it[K.notificationPrompted] = prompted }

    suspend fun markMechanicSeen(flags: Int) = edit { it[K.seenMech] = (it[K.seenMech] ?: 0) or flags }

    /** Claims today's login reward. Returns the reward index claimed (0..6) or -1 if already claimed today. */
    suspend fun claimLogin(today: Long): Int {
        var claimedIndex = -1
        edit {
            val last = it[K.loginLast] ?: -1
            if (last == today) return@edit
            var next = it[K.loginNext] ?: 0
            if (last >= 0 && today - last > 1) next = 0 // streak broken
            claimedIndex = next
            it[K.coins] = it.coins() + LoginRewards.coins[next]
            it[K.loginLast] = today
            it[K.loginDays] = (it[K.loginDays] ?: 0) + 1
            if (next == 6) it[K.loginCycles] = (it[K.loginCycles] ?: 0) + 1
            it[K.loginNext] = (next + 1) % 7
        }
        return claimedIndex
    }

    suspend fun markWheelSpun(today: Long) = edit { it[K.wheelLast] = today }

    /** Records today's daily challenge; returns the streak after it (0 if it was already done today). */
    suspend fun completeDaily(day: Long): Int {
        var streak = 0
        edit {
            val done = (it[K.dailyDone] ?: emptySet()).toMutableSet()
            if (!done.add(day.toString())) return@edit
            // Keep the set small.
            val keep = done.mapNotNull { s -> s.toLongOrNull() }.filter { d -> day - d < 60 }.map { d -> d.toString() }.toSet()
            it[K.dailyDone] = keep
            val last = it[K.dailyLast] ?: -1
            streak = if (last == day - 1) (it[K.dailyStreak] ?: 0) + 1 else 1
            it[K.dailyStreak] = streak
            it[K.dailyLast] = day
            it[K.dailyTotal] = (it[K.dailyTotal] ?: 0) + 1
        }
        return streak
    }

    suspend fun claimAchievement(id: String, reward: Int): Boolean {
        var ok = false
        edit {
            val set = it[K.claimed] ?: emptySet()
            if (id in set) return@edit
            it[K.claimed] = set + id
            it[K.coins] = it.coins() + reward
            ok = true
        }
        return ok
    }

    suspend fun addNoHintSolve() = edit { it[K.noHint] = (it[K.noHint] ?: 0) + 1 }
    suspend fun addPlaySeconds(s: Long) = edit { it[K.playSeconds] = (it[K.playSeconds] ?: 0) + s }

    suspend fun resetAll() = store.edit { p ->
        val keepSettings = listOf(K.sfx, K.music, K.vibration, K.pathGlow, K.fastBall, K.notifications, K.onboarding, K.notificationPrompted)
        val saved = keepSettings.associateWith { k -> p[k] }
        p.clear()
        for ((k, v) in saved) if (v != null) p[k] = v
    }
}

object LoginRewards {
    val coins = intArrayOf(30, 50, 80, 100, 150, 200, 500)
}
