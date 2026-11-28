package com.ngstudio.solveblock.core

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ngstudio.solveblock.R

/** Every sound effect in the game. */
enum class Sfx(val res: Int, val volume: Float = 1f) {
    SLIDE(R.raw.sfx_tile_slide, 0.7f),
    SNAP(R.raw.sfx_tile_snap, 0.9f),
    BLOCKED(R.raw.sfx_blocked, 0.8f),
    ROTATE(R.raw.sfx_rotate, 0.9f),
    LAUNCH(R.raw.sfx_launch),
    ROLL(R.raw.sfx_roll_loop, 0.55f),
    GEM(R.raw.sfx_gem, 0.85f),
    PORTAL(R.raw.sfx_portal, 0.85f),
    DROP(R.raw.sfx_goal_drop),
    STAR1(R.raw.sfx_star_1),
    STAR2(R.raw.sfx_star_2),
    STAR3(R.raw.sfx_star_3),
    WIN(R.raw.sfx_win, 0.9f),
    BUTTON(R.raw.sfx_button, 0.7f),
    COIN(R.raw.sfx_coin, 0.8f),
    UNLOCK(R.raw.sfx_unlock),
    TICK(R.raw.sfx_wheel_tick, 0.8f),
    PURCHASE(R.raw.sfx_purchase),
    HINT(R.raw.sfx_hint),
    UNDO(R.raw.sfx_undo, 0.8f),
    CHEST(R.raw.sfx_chest),
}

enum class Music(val res: Int) { MENU(R.raw.music_menu), GAME(R.raw.music_game) }

/**
 * Sound effects through SoundPool (low latency) and music through two MediaPlayers chained with
 * setNextMediaPlayer for gapless looping.
 */
class SoundManager(private val context: Context) {
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val pool = SoundPool.Builder().setMaxStreams(10).setAudioAttributes(attrs).build()
    private val ids = HashMap<Sfx, Int>()
    private val loaded = HashSet<Int>()

    var sfxEnabled = true
    var musicEnabled = true
        set(value) {
            field = value
            if (value) resumeMusic() else pauseMusic()
        }

    private var rollStream = 0
    private var wanted: Music? = null
    private var current: MediaPlayer? = null
    private var next: MediaPlayer? = null
    private var playing: Music? = null
    private var foreground = true
    private val musicVolume = 0.42f

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(loaded) { loaded += id } }
        for (s in Sfx.entries) ids[s] = pool.load(context, s.res, 1)
    }

    fun play(s: Sfx, volume: Float = 1f, rate: Float = 1f) {
        if (!sfxEnabled) return
        val id = ids[s] ?: return
        if (synchronized(loaded) { id !in loaded }) return
        val v = (s.volume * volume).coerceIn(0f, 1f)
        pool.play(id, v, v, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun startRoll() {
        if (!sfxEnabled) return
        stopRoll()
        val id = ids[Sfx.ROLL] ?: return
        rollStream = pool.play(id, Sfx.ROLL.volume, Sfx.ROLL.volume, 2, -1, 1f)
    }

    fun setRollRate(rate: Float) {
        if (rollStream != 0) pool.setRate(rollStream, rate.coerceIn(0.5f, 2f))
    }

    fun stopRoll() {
        if (rollStream != 0) pool.stop(rollStream)
        rollStream = 0
    }

    // ---------------------------------------------------------------- music

    fun playMusic(m: Music) {
        wanted = m
        if (!musicEnabled || !foreground) return
        if (playing == m && current?.isPlaying == true) return
        releasePlayers()
        playing = m
        current = create(m)?.also { p ->
            p.start()
            chainNext(p, m)
        }
    }

    private fun create(m: Music): MediaPlayer? = try {
        MediaPlayer.create(context, m.res, attrs, 0)?.apply { setVolume(musicVolume, musicVolume) }
    } catch (_: Exception) {
        null
    }

    private fun chainNext(p: MediaPlayer, m: Music) {
        val n = create(m) ?: run { p.isLooping = true; return }
        next = n
        p.setNextMediaPlayer(n)
        p.setOnCompletionListener { done ->
            done.release()
            current = n
            chainNext(n, m)
        }
    }

    private fun releasePlayers() {
        current?.setOnCompletionListener(null)
        current?.release(); next?.release()
        current = null; next = null; playing = null
    }

    private fun pauseMusic() {
        current?.takeIf { it.isPlaying }?.pause()
    }

    private fun resumeMusic() {
        if (!musicEnabled || !foreground) return
        val p = current
        if (p != null && playing == wanted) p.start() else wanted?.let { playMusic(it) }
    }

    fun onForeground(fg: Boolean) {
        foreground = fg
        if (fg) resumeMusic() else { pauseMusic(); stopRoll() }
    }
}

/** Short, tasteful haptics. */
class Haptics(context: Context) {
    var enabled = true
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private fun fire(predefined: Int, ms: Long, amp: Int) {
        val v = vibrator ?: return
        if (!enabled || !v.hasVibrator()) return
        try {
            when {
                Build.VERSION.SDK_INT >= 29 -> v.vibrate(VibrationEffect.createPredefined(predefined))
                Build.VERSION.SDK_INT >= 26 -> v.vibrate(VibrationEffect.createOneShot(ms, amp))
                else -> @Suppress("DEPRECATION") v.vibrate(ms)
            }
        } catch (_: Exception) {
        }
    }

    fun tick() = fire(if (Build.VERSION.SDK_INT >= 29) VibrationEffect.EFFECT_TICK else 0, 8, 60)
    fun click() = fire(if (Build.VERSION.SDK_INT >= 29) VibrationEffect.EFFECT_CLICK else 0, 14, 120)
    fun heavy() = fire(if (Build.VERSION.SDK_INT >= 29) VibrationEffect.EFFECT_HEAVY_CLICK else 0, 24, 200)

    fun success() {
        val v = vibrator ?: return
        if (!enabled || !v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 18, 70, 18, 70, 40), intArrayOf(0, 120, 0, 160, 0, 255), -1))
            } else {
                @Suppress("DEPRECATION") v.vibrate(longArrayOf(0, 18, 70, 18, 70, 40), -1)
            }
        } catch (_: Exception) {
        }
    }
}

/** Rewarded-ad abstraction. Debug builds use [FakeAdService]; release has none until a real SDK is added. */
interface AdService {
    val isAvailable: Boolean
    fun showRewarded(placement: String, onResult: (rewarded: Boolean) -> Unit)
}

object NoAdService : AdService {
    override val isAvailable = false
    override fun showRewarded(placement: String, onResult: (Boolean) -> Unit) = onResult(false)
}

/** Debug-only stand-in: shows a 3-second full-screen "Test Ad" (rendered by the root UI) then rewards. */
class FakeAdService : AdService {
    override val isAvailable = true

    class Request(val placement: String, val onResult: (Boolean) -> Unit)

    var request by mutableStateOf<Request?>(null)
        private set

    override fun showRewarded(placement: String, onResult: (Boolean) -> Unit) {
        request = Request(placement, onResult)
    }

    fun finish(rewarded: Boolean) {
        val r = request ?: return
        request = null
        r.onResult(rewarded)
    }
}
