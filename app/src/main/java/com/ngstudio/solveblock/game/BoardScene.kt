package com.ngstudio.solveblock.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.runtime.mutableLongStateOf
import com.ngstudio.solveblock.core.Haptics
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.core.SoundManager
import com.ngstudio.solveblock.engine.Dir
import com.ngstudio.solveblock.engine.Move
import com.ngstudio.solveblock.engine.RouteStep
import com.ngstudio.solveblock.engine.Rules
import com.ngstudio.solveblock.engine.Tile
import com.ngstudio.solveblock.engine.Trace
import com.ngstudio.solveblock.render.BallPainter
import com.ngstudio.solveblock.render.BallSkin
import com.ngstudio.solveblock.render.BoardTheme
import com.ngstudio.solveblock.render.FrameArt
import com.ngstudio.solveblock.render.Particles
import com.ngstudio.solveblock.render.RenderCache
import com.ngstudio.solveblock.render.TileAtlas
import com.ngstudio.solveblock.render.TrailKind
import com.ngstudio.solveblock.render.TrailStyle
import com.ngstudio.solveblock.render.Textures
import com.ngstudio.solveblock.render.withAlpha
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Everything visual about one board: layout, baked art, tile/drag/rotate animations, the rolling
 * marble, path glow, hints and particles. The [controller] stays the single source of truth for the
 * puzzle state; this class only animates it.
 */
class BoardScene(
    val controller: GameController,
    private val theme: BoardTheme,
    ballSkin: BallSkin,
    private val trail: TrailStyle,
    private val sound: SoundManager?,
    private val haptics: Haptics?,
    private val pathGlow: Boolean,
    fastBall: Boolean,
    private val listener: Listener,
) {
    interface Listener {
        fun onMoved()
        fun onRollStarted()
        fun onGem(cell: Int)
        fun onRollFinished(trace: Trace)
    }

    private val n = controller.n
    val tick = mutableLongStateOf(0L)

    // ---------------------------------------------------------------- layout
    var width = 0; private set
    var height = 0; private set
    private var boardPx = 0
    private var ox = 0f
    private var oy = 0f
    private var C = 0f
    private var gx = 0f
    private var gy = 0f
    @Volatile private var frame: FrameArt? = null
    @Volatile private var atlas: TileAtlas? = null
    val ready get() = frame != null && atlas != null

    fun needsLayout(w: Int, h: Int) = w != width || h != height

    /** Computes geometry for a [w]×[h] canvas, then bakes art. Call [bake] off the main thread. */
    fun layout(w: Int, h: Int) {
        width = w; height = h
        boardPx = (min(w, h) / 1.12f).toInt()
        ox = (w - boardPx) / 2f
        oy = (h - boardPx) / 2f
        frame = null; atlas = null
    }

    class Art(val frame: FrameArt, val atlas: TileAtlas, val board: Int)

    /** Heavy bitmap work; safe to run on a background thread. */
    fun bakeArt(): Art? {
        if (width == 0) return null
        val board = boardPx
        val f = RenderCache.frame(theme, board, n)
        val a = RenderCache.atlas(theme, f.cell)
        a.prepare(controller.level.cells, IntArray(controller.level.cells.size) { it })
        a.prepare(controller.cells, controller.ids)
        return Art(f, a, board)
    }

    /** Installs baked art (main thread). */
    fun install(art: Art) {
        if (art.board != boardPx) return
        val f = art.frame
        val a = art.atlas
        C = f.cell.toFloat()
        gx = ox + f.border
        gy = oy + f.border
        ballR = C * 0.155f
        atlas = a
        frame = f
        rebuildGlow()
        resetBall()
    }

    fun cellX(i: Int) = gx + (i % n) * C
    fun cellY(i: Int) = gy + (i / n) * C

    fun hitCell(x: Float, y: Float): Int {
        if (!ready) return -1
        val c = ((x - gx) / C).toInt()
        val r = ((y - gy) / C).toInt()
        if (x < gx || y < gy || c !in 0 until n || r !in 0 until n) return -1
        return r * n + c
    }

    val cellSize get() = C

    /** Debug QA: board origin and cell size in this view's pixels. */
    fun debugGeometry() = floatArrayOf(gx, gy, C)

    // ---------------------------------------------------------------- state
    private var time = 0f
    private val particles = Particles()
    private val painter = BallPainter(ballSkin)
    private val speedCells = if (fastBall) 7.5f else 5.2f

    private var slideCell = -1
    private var slideStartX = 0f
    private var slideStartY = 0f
    private var slideT = 0f
    private var slideDur = 0.13f
    private var slideSnap = false
    private var slideDir = 0

    private var dragCell = -1
    private var dragX = 0f
    private var dragY = 0f

    private var wobbleCell = -1
    private var wobbleT = 0f
    private var wobbleHoriz = true

    private var rotCell = -1
    private var rotFrom = 0f
    private var rotT = 0f

    private var hintMove = -1
    private var hintT = 0f
    var guideMove = -1
    private var waveT = -1f

    /** Demo mode (home screen): the marble rolls the solved route forever, no sounds or confetti. */
    var demo = false
    private var demoWait = 0f

    /** True while the marble is rolling or celebrating: input is locked. */
    val busy get() = ballState != BallState.IDLE

    // ---------------------------------------------------------------- input API

    /** Instantly completes short animations so a fast new gesture never fights an old one. */
    fun settleAnimations() {
        if (slideCell >= 0) finishSlide()
        if (rotCell >= 0) finishRotate()
        wobbleCell = -1
    }

    private fun slideTargets(cell: Int) = IntArray(4) { d -> Rules.slideTarget(controller.cells, n, cell, d) }

    fun canDrag(cell: Int) = !busy && cell >= 0 && Tile.isMovable(controller.cells[cell])

    fun beginDrag(cell: Int) {
        dragCell = cell; dragX = 0f; dragY = 0f
        hintMove = -1
        sound?.play(Sfx.SLIDE, 0.6f, 1.1f)
    }

    /** Moves the dragged tile with the finger along one axis, clamped to where it can go. */
    fun dragTo(cell: Int, totalX: Float, totalY: Float, horizontal: Boolean) {
        if (cell != dragCell) return
        val targets = slideTargets(cell)
        fun clampAxis(v: Float, plusDir: Int, minusDir: Int): Float {
            return if (v >= 0) {
                val t = targets[plusDir]
                if (t < 0) min(v * 0.12f, C * 0.08f) else min(v, distCells(cell, t) * C)
            } else {
                val t = targets[minusDir]
                if (t < 0) max(v * 0.12f, -C * 0.08f) else max(v, -distCells(cell, t) * C)
            }
        }
        if (horizontal) { dragX = clampAxis(totalX, Dir.E, Dir.W); dragY = 0f } else { dragY = clampAxis(totalY, Dir.S, Dir.N); dragX = 0f }
    }

    private fun distCells(from: Int, to: Int) = (abs(from % n - to % n) + abs(from / n - to / n)).toFloat()

    /** Ends a drag: commits the slide if dragged far/fast enough, otherwise springs back. */
    fun endDrag(cell: Int, vx: Float, vy: Float, horizontal: Boolean, rawX: Float, rawY: Float) {
        if (cell != dragCell) return
        val targets = slideTargets(cell)
        val off = if (horizontal) dragX else dragY
        val vel = if (horizontal) vx else vy
        val dir = if (horizontal) (if (off + vel * 0.05f >= 0) Dir.E else Dir.W) else (if (off + vel * 0.05f >= 0) Dir.S else Dir.N)
        val target = targets[dir]
        val raw = if (horizontal) rawX else rawY
        val fling = abs(vel) > C * 4f && (vel > 0) == (dir == Dir.E || dir == Dir.S)
        dragCell = -1
        if (target >= 0 && (abs(off) > C * 0.28f || fling)) {
            commitSlide(cell, target, dir, dragX, dragY)
        } else {
            if (target < 0 && abs(raw) > C * 0.25f) blocked(cell, horizontal)
            // Spring back from wherever the finger left it.
            startSlide(cell, dragX, dragY, snap = false, dur = 0.16f)
        }
        dragX = 0f; dragY = 0f
    }

    fun tap(cell: Int) {
        if (busy || cell < 0) return
        val t = controller.cells[cell]
        hintMove = -1
        if (Tile.isRotator(t)) {
            val m = Move.rotate(cell)
            if (controller.apply(m)) {
                rotCell = cell; rotFrom = -90f; rotT = 0f
                sound?.play(Sfx.ROTATE)
                haptics?.tick()
                listener.onMoved()
            }
            return
        }
        if (!Tile.isMovable(t)) {
            sound?.play(Sfx.BLOCKED, 0.5f, 1.3f)
            return
        }
        val targets = slideTargets(cell)
        val dirs = (0..3).filter { targets[it] >= 0 }
        if (dirs.size == 1) {
            val d = dirs[0]
            sound?.play(Sfx.SLIDE, 0.6f, 1.1f)
            commitSlide(cell, targets[d], d, 0f, 0f)
        } else if (dirs.isEmpty()) {
            blocked(cell, true)
        } else {
            // Several ways to go: a soft nudge says "drag me" without the blocked thud.
            wobbleCell = cell; wobbleT = 0.12f; wobbleHoriz = dirs[0] == Dir.E || dirs[0] == Dir.W
            haptics?.tick()
        }
    }

    private fun blocked(cell: Int, horizontal: Boolean) {
        wobbleCell = cell; wobbleT = 0f; wobbleHoriz = horizontal
        sound?.play(Sfx.BLOCKED)
        haptics?.click()
    }

    private fun commitSlide(from: Int, to: Int, dir: Int, offX: Float, offY: Float) {
        val m = Move.slide(from, to, dir)
        if (!controller.apply(m)) return
        val sx = cellX(from) - cellX(to) + offX
        val sy = cellY(from) - cellY(to) + offY
        val dist = hypot(sx, sy) / C
        startSlide(to, sx, sy, snap = true, dur = (0.09f + 0.05f * dist).coerceAtMost(0.26f))
        slideDir = dir
        listener.onMoved()
    }

    private fun startSlide(cell: Int, sx: Float, sy: Float, snap: Boolean, dur: Float) {
        slideCell = cell; slideStartX = sx; slideStartY = sy; slideT = 0f; slideSnap = snap; slideDur = dur
    }

    private fun finishSlide() {
        val cell = slideCell
        slideCell = -1
        if (!slideSnap) return
        sound?.play(Sfx.SNAP, 1f, 0.95f + Random.nextFloat() * 0.1f)
        haptics?.tick()
        // Wood dust puffs from the leading edge.
        val cx = cellX(cell) + C / 2 + Dir.DC[slideDir] * C * 0.48f
        val cy = cellY(cell) + C / 2 + Dir.DR[slideDir] * C * 0.48f
        val dust = intArrayOf(withAlpha(theme.tile.mid, 255), withAlpha(theme.tile.light, 255), withAlpha(theme.tile.dark, 255))
        repeat(9) {
            val spread = (Random.nextFloat() - 0.5f) * C * 0.8f
            val px = cx + if (Dir.DC[slideDir] == 0) spread else 0f
            val py = cy + if (Dir.DR[slideDir] == 0) spread else 0f
            particles.emit(
                Particles.Kind.DUST, px, py,
                Dir.DC[slideDir] * C * (0.4f + Random.nextFloat()) + (Random.nextFloat() - 0.5f) * C,
                Dir.DR[slideDir] * C * (0.4f + Random.nextFloat()) - C * Random.nextFloat() * 0.8f,
                0.35f + Random.nextFloat() * 0.3f, C * (0.015f + Random.nextFloat() * 0.02f), dust[Random.nextInt(dust.size)],
            )
        }
        afterBoardChange()
    }

    private fun finishRotate() {
        rotCell = -1
        sound?.play(Sfx.SNAP, 0.7f, 1.2f)
        afterBoardChange()
    }

    private fun afterBoardChange() {
        val tr = controller.trace()
        rebuildGlow(tr)
        if (tr.success) startRoll(tr)
    }

    // ---------------------------------------------------------------- external commands

    fun animateUndo(m: Int) {
        settleAnimations()
        hintMove = -1
        if (Move.isRotate(m)) {
            rotCell = Move.from(m); rotFrom = 90f; rotT = 0f
        } else {
            val from = Move.from(m)
            val to = Move.to(m)
            startSlide(from, cellX(to) - cellX(from), cellY(to) - cellY(from), snap = false, dur = 0.15f)
        }
        sound?.play(Sfx.UNDO)
        rebuildGlow()
    }

    fun reset() {
        slideCell = -1; dragCell = -1; wobbleCell = -1; rotCell = -1; hintMove = -1; waveT = -1f
        particles.clear()
        atlas?.prepare(controller.cells, controller.ids)
        resetBall()
        rebuildGlow()
    }

    fun showHint(m: Int) {
        hintMove = m; hintT = 0f
        sound?.play(Sfx.HINT)
    }

    // ---------------------------------------------------------------- path glow

    private var glowPath: Path? = null
    private var glowConnected = false
    private val glowMeasure = PathMeasure()
    private var glowLen = 0f

    private fun rebuildGlow(tr: Trace = controller.trace()) {
        if (!ready || C == 0f) return
        glowConnected = tr.success
        if (!pathGlow || tr.route.size < 2) { glowPath = null; return }
        val legs = buildLegs(tr.route)
        val p = Path()
        for (leg in legs) {
            p.moveTo(leg.pts[0], leg.pts[1])
            var i = 2
            while (i < leg.pts.size) { p.lineTo(leg.pts[i], leg.pts[i + 1]); i += 2 }
        }
        glowPath = p
        glowMeasure.setPath(p, false)
        glowLen = glowMeasure.length
    }

    // ---------------------------------------------------------------- marble

    private enum class BallState { IDLE, ROLLING, PORTAL_IN, PORTAL_OUT, DROPPING, WAVE, DONE }

    private class Leg(val pts: FloatArray, val cum: FloatArray, val gems: List<Pair<Float, Int>>) {
        val length get() = cum.last()
    }

    private var ballState = BallState.IDLE
    private var legs: List<Leg> = emptyList()
    private var legIdx = 0
    private var legS = 0f
    private var ballX = 0f
    private var ballY = 0f
    private var ballR = 0f
    private var rollX = 0f
    private var rollY = 0f
    private var phaseT = 0f
    private var ballScale = 1f
    private var ballAlpha = 1f
    private var gemsDone = 0
    private var rollTrace: Trace? = null
    private val collected = HashSet<Int>()
    private val trailX = FloatArray(24)
    private val trailY = FloatArray(24)
    private var trailCount = 0
    private var trailEmit = 0f

    private fun resetBall() {
        ballState = BallState.IDLE
        collected.clear()
        waveT = -1f
        val s = controller.start
        if (s >= 0 && C > 0f) { ballX = cellX(s) + C / 2; ballY = cellY(s) + C / 2 }
        ballScale = 1f; ballAlpha = 1f; trailCount = 0
    }

    private fun mid(i: Int) = cellX(i) + C / 2 to cellY(i) + C / 2
    private fun side(i: Int, s: Int) = cellX(i) + C / 2 + Dir.DC[s] * C / 2 to cellY(i) + C / 2 + Dir.DR[s] * C / 2

    /** Converts the route into continuous polylines (split at portals), with gem positions. */
    private fun buildLegs(route: List<RouteStep>): List<Leg> {
        val out = ArrayList<Leg>()
        var pts = ArrayList<Float>()
        var gems = ArrayList<Pair<Float, Int>>()
        fun len(): Float {
            var l = 0f
            var i = 2
            while (i < pts.size) { l += hypot(pts[i] - pts[i - 2], pts[i + 1] - pts[i - 1]); i += 2 }
            return l
        }
        fun add(x: Float, y: Float) {
            if (pts.size >= 2 && abs(pts[pts.size - 2] - x) < 0.01f && abs(pts[pts.size - 1] - y) < 0.01f) return
            pts += x; pts += y
        }
        fun close() {
            if (pts.size >= 4) {
                val arr = pts.toFloatArray()
                val cum = FloatArray(arr.size / 2)
                for (k in 1 until cum.size) cum[k] = cum[k - 1] + hypot(arr[k * 2] - arr[k * 2 - 2], arr[k * 2 + 1] - arr[k * 2 - 1])
                out += Leg(arr, cum, gems)
            }
            pts = ArrayList(); gems = ArrayList()
        }
        var afterTeleport = false
        for ((k, st) in route.withIndex()) {
            val cell = st.cell
            val (cx, cy) = mid(cell)
            when {
                k == 0 -> { add(cx, cy); val (ex, ey) = side(cell, st.outDir); add(ex, ey) }
                afterTeleport -> { add(cx, cy); val (ex, ey) = side(cell, st.outDir); add(ex, ey); afterTeleport = false }
                st.outDir < 0 || st.teleportTo >= 0 -> {
                    val (ex, ey) = side(cell, Dir.opp(st.inDir)); add(ex, ey); add(cx, cy)
                    if (st.teleportTo >= 0) { close(); afterTeleport = true }
                }
                st.inDir == st.outDir -> {
                    val (ax, ay) = side(cell, Dir.opp(st.inDir)); add(ax, ay)
                    if (Tile.hasGem(controller.cells[cell])) gems += (len() + C / 2) to cell
                    add(cx, cy)
                    val (bx, by) = side(cell, st.outDir); add(bx, by)
                }
                else -> {
                    val a = Dir.opp(st.inDir)
                    val b = st.outDir
                    val cornerX = cx + (Dir.DC[a] + Dir.DC[b]) * C / 2
                    val cornerY = cy + (Dir.DR[a] + Dir.DR[b]) * C / 2
                    val (ax, ay) = side(cell, a)
                    val (bx, by) = side(cell, b)
                    val a0 = atan2(ay - cornerY, ax - cornerX)
                    val a1 = atan2(by - cornerY, bx - cornerX)
                    var d = a1 - a0
                    while (d > PI) d -= (2 * PI).toFloat()
                    while (d < -PI) d += (2 * PI).toFloat()
                    if (Tile.hasGem(controller.cells[cell])) gems += (len() + C * 0.3927f) to cell
                    val steps = 12
                    for (s in 0..steps) {
                        val ang = a0 + d * s / steps
                        add(cornerX + cos(ang) * C / 2, cornerY + sin(ang) * C / 2)
                    }
                }
            }
        }
        close()
        return out
    }

    private fun startRoll(tr: Trace) {
        rollTrace = tr
        legs = buildLegs(tr.route)
        if (legs.isEmpty()) return
        legIdx = 0; legS = 0f; gemsDone = 0
        ballState = BallState.ROLLING
        hintMove = -1
        guideMove = -1
        sound?.play(Sfx.LAUNCH)
        sound?.startRoll()
        haptics?.click()
        listener.onRollStarted()
        val s = controller.start
        // Launcher kick puff.
        particles.burst(Particles.Kind.RING, cellX(s) + C / 2, cellY(s) + C / 2, 1, 0f, 0.4f, C * 0.3f, intArrayOf(theme.glow))
    }

    private fun posAt(leg: Leg, s: Float, out: FloatArray) {
        val cum = leg.cum
        var lo = 0
        var hi = cum.size - 1
        val d = s.coerceIn(0f, cum.last())
        while (lo < hi - 1) { val m = (lo + hi) ushr 1; if (cum[m] <= d) lo = m else hi = m }
        val seg = cum[hi] - cum[lo]
        val t = if (seg <= 0f) 0f else (d - cum[lo]) / seg
        out[0] = leg.pts[lo * 2] + (leg.pts[hi * 2] - leg.pts[lo * 2]) * t
        out[1] = leg.pts[lo * 2 + 1] + (leg.pts[hi * 2 + 1] - leg.pts[lo * 2 + 1]) * t
    }

    private val tmp = FloatArray(2)

    private fun updateBall(dt: Float) {
        when (ballState) {
            BallState.IDLE, BallState.DONE -> return
            BallState.ROLLING -> {
                val leg = legs[legIdx]
                val ramp = if (legIdx == 0) min(1f, 0.3f + 0.7f * legS / (C * 0.8f)) else 1f
                legS += speedCells * C * ramp * dt
                posAt(leg, legS, tmp)
                rollX += tmp[0] - ballX; rollY += tmp[1] - ballY
                ballX = tmp[0]; ballY = tmp[1]
                sound?.setRollRate(0.8f + 0.4f * ramp)
                while (gemsDone < leg.gems.size && legS >= leg.gems[gemsDone].first) {
                    val cell = leg.gems[gemsDone].second
                    gemsDone++
                    if (collected.add(cell)) {
                        sound?.play(Sfx.GEM)
                        particles.burst(Particles.Kind.SPARK, ballX, ballY, 10, C * 2.2f, 0.6f, C * 0.09f, intArrayOf(0xFF8FF3FF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFE27A.toInt()))
                        listener.onGem(cell)
                    }
                }
                emitTrail(dt)
                if (legS >= leg.length) {
                    if (legIdx < legs.size - 1) {
                        ballState = BallState.PORTAL_IN; phaseT = 0f
                        sound?.play(Sfx.PORTAL)
                    } else {
                        ballState = BallState.DROPPING; phaseT = 0f
                        sound?.stopRoll()
                        sound?.play(Sfx.DROP)
                        haptics?.heavy()
                        particles.burst(Particles.Kind.RING, ballX, ballY, 2, 0f, 0.6f, C * 0.45f, intArrayOf(theme.goal, theme.glow))
                    }
                }
            }
            BallState.PORTAL_IN -> {
                phaseT += dt
                ballScale = 1f - min(1f, phaseT / 0.16f)
                rollX += C * 3f * dt
                if (phaseT >= 0.16f) {
                    legIdx++; legS = 0f; gemsDone = 0
                    posAt(legs[legIdx], 0f, tmp)
                    ballX = tmp[0]; ballY = tmp[1]; trailCount = 0
                    ballState = BallState.PORTAL_OUT; phaseT = 0f
                    particles.burst(Particles.Kind.SPARK, ballX, ballY, 12, C * 2f, 0.5f, C * 0.08f, intArrayOf(theme.portalA, theme.portalB, 0xFFFFFFFF.toInt()))
                }
            }
            BallState.PORTAL_OUT -> {
                phaseT += dt
                ballScale = min(1f, phaseT / 0.16f)
                if (phaseT >= 0.16f) { ballScale = 1f; ballState = BallState.ROLLING }
            }
            BallState.DROPPING -> {
                phaseT += dt
                val e = min(1f, phaseT / 0.5f)
                ballScale = 1f - 0.55f * e
                ballAlpha = 1f - e * e
                rollX += C * 4f * dt * (1f - e); rollY += C * 2f * dt * (1f - e)
                if (phaseT >= 0.5f) {
                    ballState = BallState.WAVE; waveT = 0f
                    haptics?.success()
                }
            }
            BallState.WAVE -> {
                waveT += dt
                val steps = rollTrace?.route?.size ?: 1
                if (waveT >= 0.05f * steps + 0.45f) {
                    ballState = BallState.DONE
                    if (!demo) confetti()
                    rollTrace?.let { listener.onRollFinished(it) }
                }
            }
        }
    }

    private fun confetti() {
        val colors = intArrayOf(0xFFFFD34D.toInt(), 0xFFFF6A8A.toInt(), 0xFF6FD3FF.toInt(), 0xFF8DEB6F.toInt(), 0xFFC79BFF.toInt(), 0xFFFFFFFF.toInt())
        repeat(110) {
            val x = ox + Random.nextFloat() * boardPx
            particles.emit(
                Particles.Kind.CONFETTI, x, oy - C * 0.3f + Random.nextFloat() * C,
                (Random.nextFloat() - 0.5f) * C * 3f, -C * (1f + Random.nextFloat() * 4f),
                1.6f + Random.nextFloat(), C * (0.08f + Random.nextFloat() * 0.06f), colors[Random.nextInt(colors.size)],
                (Random.nextFloat() - 0.5f) * 900f,
            )
        }
    }

    private fun emitTrail(dt: Float) {
        if (trailCount < trailX.size) trailCount++
        for (i in trailCount - 1 downTo 1) { trailX[i] = trailX[i - 1]; trailY[i] = trailY[i - 1] }
        trailX[0] = ballX; trailY[0] = ballY
        trailEmit += dt
        val j = { (Random.nextFloat() - 0.5f) * C * 0.2f }
        when (trail.kind) {
            TrailKind.NONE, TrailKind.RAINBOW -> {}
            TrailKind.SPARKLE -> if (trailEmit > 0.02f) { trailEmit = 0f; particles.emit(Particles.Kind.SPARK, ballX + j(), ballY + j(), j() * 2, j() * 2, 0.5f, C * 0.07f, trail.color) }
            TrailKind.BUBBLES -> if (trailEmit > 0.05f) { trailEmit = 0f; particles.emit(Particles.Kind.BUBBLE, ballX + j(), ballY + j(), 0f, -C * 0.3f, 0.8f, C * 0.04f + Random.nextFloat() * C * 0.04f, trail.color) }
            TrailKind.FIRE -> repeat(2) { particles.emit(Particles.Kind.FIRE, ballX + j(), ballY + j(), j() * 3, j() * 3, 0.38f, C * 0.11f, trail.color) }
            TrailKind.STARDUST -> repeat(2) { particles.emit(Particles.Kind.GLITTER, ballX + j() * 2, ballY + j() * 2, j(), j(), 0.7f, C * 0.035f, if (Random.nextBoolean()) trail.color else 0xFFFFFFFF.toInt()) }
        }
    }

    // ---------------------------------------------------------------- frame update

    fun update(dt: Float) {
        time += dt
        if (slideCell >= 0) {
            slideT += dt
            if (slideT >= slideDur) finishSlide()
        }
        if (rotCell >= 0) {
            rotT += dt
            if (rotT >= 0.2f) finishRotate()
        }
        if (wobbleCell >= 0) {
            wobbleT += dt
            if (wobbleT > 0.3f) wobbleCell = -1
        }
        hintT += dt
        if (demo && ready && (ballState == BallState.IDLE || ballState == BallState.DONE)) {
            demoWait += dt
            if (demoWait > 0.9f) {
                demoWait = 0f
                resetBall()
                val tr = controller.trace()
                if (tr.success) startRoll(tr)
            }
        }
        updateBall(dt)
        particles.update(dt)
        tick.longValue++
    }

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.4f
        val c3 = c1 + 1f
        val x = t - 1f
        return 1f + c3 * x * x * x + c1 * x * x
    }

    private fun offsetOf(i: Int): Triple<Float, Float, Boolean> {
        if (i == dragCell) return Triple(dragX, dragY, true)
        if (i == slideCell) {
            val t = (slideT / slideDur).coerceIn(0f, 1f)
            val k = 1f - (if (slideSnap) easeOutBack(t) else 1f - (1f - t) * (1f - t))
            return Triple(slideStartX * k, slideStartY * k, t < 0.7f)
        }
        if (i == wobbleCell) {
            val a = sin(wobbleT * 46f) * C * 0.05f * (1f - wobbleT / 0.3f)
            return if (wobbleHoriz) Triple(a, 0f, false) else Triple(0f, a, false)
        }
        return Triple(0f, 0f, false)
    }

    // ---------------------------------------------------------------- drawing

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fx = Paint(Paint.ANTI_ALIAS_FLAG)
    private val addMode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val glowGrad = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP)
    private val glowMatrix = android.graphics.Matrix()
    private val rect = RectF()
    private val pos = FloatArray(2)

    fun draw(cv: Canvas) {
        val f = frame ?: return
        val a = atlas ?: return
        cv.drawBitmap(f.bitmap, ox - f.margin, oy - f.margin, bmpPaint)
        val cells = controller.cells
        val ids = controller.ids
        val pad = a.shadowPad.toFloat()
        val lifted = ArrayList<Int>(2)
        // Shadows first so they never cover a neighbour's face.
        for (i in cells.indices) {
            if (Tile.kind(cells[i]) == Tile.EMPTY) continue
            val (dx, dy, lift) = offsetOf(i)
            if (lift) { lifted += i; continue }
            cv.drawBitmap(a.shadow, cellX(i) + dx - pad + C * 0.02f, cellY(i) + dy - pad + C * 0.045f, bmpPaint)
        }
        for (i in cells.indices) {
            if (Tile.kind(cells[i]) == Tile.EMPTY || i in lifted) continue
            val (dx, dy, _) = offsetOf(i)
            drawTile(cv, a, i, cells[i], ids[i], cellX(i) + dx, cellY(i) + dy, 1f)
        }
        drawSpecials(cv, cells)
        drawGlow(cv)
        for (i in cells.indices) {
            val t = cells[i]
            if (!Tile.hasGem(t) || i in collected || i in lifted) continue
            val (dx, dy, _) = offsetOf(i)
            drawGem(cv, cellX(i) + dx + C / 2, cellY(i) + dy + C / 2, i)
        }
        for (i in lifted) {
            val (dx, dy, _) = offsetOf(i)
            val x = cellX(i) + dx
            val y = cellY(i) + dy
            cv.drawBitmap(a.shadow, x - pad + C * 0.06f, y - pad + C * 0.11f, bmpPaint)
            drawTile(cv, a, i, cells[i], ids[i], x, y, 1.045f, withGem = true)
        }
        drawHint(cv)
        drawGuide(cv)
        drawBallAndTrail(cv)
        drawWave(cv)
        particles.draw(cv)
    }

    private fun drawTile(cv: Canvas, a: TileAtlas, i: Int, t: Int, id: Int, x: Float, y: Float, scale: Float, withGem: Boolean = false) {
        if (scale != 1f) { cv.save(); cv.scale(scale, scale, x + C / 2, y + C / 2) }
        if (Tile.isRotator(t)) {
            cv.drawBitmap(a.get(TileAtlas.keyOf(t, 0)), x, y, bmpPaint)
            var ang = TileAtlas.diskAngle(t)
            if (i == rotCell) {
                val e = (rotT / 0.2f).coerceIn(0f, 1f)
                ang += rotFrom * (1f - easeOutBack(e))
            }
            cv.save(); cv.rotate(ang, x + C / 2, y + C / 2)
            cv.drawBitmap(a.get(TileAtlas.diskKeyOf(t)), x, y, bmpPaint)
            cv.restore()
        } else {
            cv.drawBitmap(a.get(TileAtlas.keyOf(t, a.variantOf(id, i))), x, y, bmpPaint)
        }
        if (withGem && Tile.hasGem(t) && i !in collected) drawGem(cv, x + C / 2, y + C / 2, i)
        if (scale != 1f) cv.restore()
    }

    private val gemPath = Path()

    private fun drawGem(cv: Canvas, cx: Float, cy: Float, seed: Int) {
        val bob = sin(time * 3f + seed) * C * 0.015f
        val s = C * 0.17f
        val y = cy + bob
        gemPath.reset()
        gemPath.moveTo(cx, y - s); gemPath.lineTo(cx + s * 0.85f, y - s * 0.2f); gemPath.lineTo(cx, y + s)
        gemPath.lineTo(cx - s * 0.85f, y - s * 0.2f); gemPath.close()
        fx.xfermode = null
        fx.style = Paint.Style.FILL
        fx.color = 0x66000000
        cv.save(); cv.translate(C * 0.015f, C * 0.03f); cv.drawPath(gemPath, fx); cv.restore()
        glowAt(cv, cx, y, s * 1.7f, 0xFF7FEFFF.toInt(), 70)
        fx.style = Paint.Style.STROKE
        fx.strokeWidth = C * 0.03f
        fx.strokeJoin = Paint.Join.ROUND
        fx.color = 0xFF0B3A7A.toInt()
        cv.drawPath(gemPath, fx)
        fx.style = Paint.Style.FILL
        fx.shader = android.graphics.LinearGradient(cx - s, y - s, cx + s, y + s, intArrayOf(0xFFE8FFFF.toInt(), 0xFF4FE3FF.toInt(), 0xFF1166CC.toInt()), null, Shader.TileMode.CLAMP)
        cv.drawPath(gemPath, fx)
        fx.shader = null
        fx.style = Paint.Style.STROKE
        fx.strokeWidth = C * 0.012f
        fx.color = 0xCCFFFFFF.toInt()
        cv.drawLine(cx - s * 0.85f, y - s * 0.2f, cx + s * 0.85f, y - s * 0.2f, fx)
        cv.drawLine(cx, y - s, cx - s * 0.3f, y - s * 0.2f, fx)
        cv.drawLine(cx, y - s, cx + s * 0.3f, y - s * 0.2f, fx)
        fx.style = Paint.Style.FILL
        val tw = sin(time * 2.2f + seed * 1.7f)
        if (tw > 0.85f) {
            val k = (tw - 0.85f) / 0.15f
            fx.xfermode = addMode
            fx.color = withAlpha(0xFFFFFFFF.toInt(), (230 * k).toInt())
            val r = s * 0.5f * k
            cv.drawRect(cx - s * 0.4f - r * 0.1f, y - s * 0.5f - r, cx - s * 0.4f + r * 0.1f, y - s * 0.5f + r, fx)
            cv.drawRect(cx - s * 0.4f - r, y - s * 0.5f - r * 0.1f, cx - s * 0.4f + r, y - s * 0.5f + r * 0.1f, fx)
            fx.xfermode = null
        }
    }

    private fun glowAt(cv: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Int) {
        glowMatrix.reset(); glowMatrix.setScale(r, r); glowMatrix.postTranslate(x, y)
        glowGrad.setLocalMatrix(glowMatrix)
        fx.shader = glowGrad
        fx.xfermode = addMode
        fx.colorFilter = android.graphics.PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        fx.alpha = alpha.coerceIn(0, 255)
        cv.drawCircle(x, y, r, fx)
        fx.shader = null; fx.xfermode = null; fx.colorFilter = null; fx.alpha = 255
    }

    private fun drawSpecials(cv: Canvas, cells: IntArray) {
        for (i in cells.indices) {
            val t = cells[i]
            val cx = cellX(i) + C / 2
            val cy = cellY(i) + C / 2
            when (Tile.kind(t)) {
                Tile.START -> {
                    if (ballState == BallState.IDLE) {
                        // Chevrons pulsing toward the exit.
                        val d = Tile.dir(t)
                        cv.save(); cv.rotate((d - Dir.E) * 90f, cx, cy)
                        fx.style = Paint.Style.STROKE; fx.strokeWidth = C * 0.04f; fx.strokeCap = Paint.Cap.ROUND
                        for (k in 0..1) {
                            val ph = ((time * 1.6f - k * 0.25f) % 1f + 1f) % 1f
                            fx.color = withAlpha(theme.glow, (255 * sin(ph * PI.toFloat())).toInt())
                            val x = cx + C * (0.26f + k * 0.12f)
                            cv.drawLine(x - C * 0.05f, cy - C * 0.08f, x + C * 0.02f, cy, fx)
                            cv.drawLine(x + C * 0.02f, cy, x - C * 0.05f, cy + C * 0.08f, fx)
                        }
                        fx.style = Paint.Style.FILL
                        cv.restore()
                    }
                }
                Tile.GOAL -> {
                    val pulse = 0.5f + 0.5f * sin(time * 3f)
                    val strength = if (glowConnected || ballState != BallState.IDLE) 1f else 0.45f
                    glowAt(cv, cx, cy, C * (0.42f + 0.06f * pulse), theme.goal, (110 * strength + 60 * pulse * strength).toInt())
                }
                Tile.PORTAL -> {
                    val color = if (Tile.pair(t) % 2 == 0) theme.portalA else theme.portalB
                    fx.style = Paint.Style.STROKE; fx.strokeWidth = C * 0.035f; fx.strokeCap = Paint.Cap.ROUND
                    fx.xfermode = addMode
                    for (k in 0..2) {
                        val r = C * (0.1f + k * 0.07f)
                        fx.color = withAlpha(color, 200 - k * 50)
                        rect.set(cx - r, cy - r, cx + r, cy + r)
                        cv.drawArc(rect, time * (220f - k * 60f) + k * 120f, 110f, false, fx)
                    }
                    fx.xfermode = null; fx.style = Paint.Style.FILL
                    glowAt(cv, cx, cy, C * 0.38f, color, 90)
                }
            }
        }
    }

    private fun drawGlow(cv: Canvas) {
        val p = glowPath ?: return
        if (ballState != BallState.IDLE && ballState != BallState.ROLLING) return
        fx.style = Paint.Style.STROKE
        fx.strokeCap = Paint.Cap.ROUND
        fx.strokeJoin = Paint.Join.ROUND
        fx.xfermode = addMode
        val base = if (glowConnected) 1.3f else 1f
        val widths = floatArrayOf(C * 0.26f, C * 0.13f, C * 0.045f)
        val alphas = intArrayOf(14, 28, 72)
        for (k in widths.indices) {
            fx.strokeWidth = widths[k]
            fx.color = withAlpha(theme.glow, (alphas[k] * base).toInt())
            cv.drawPath(p, fx)
        }
        fx.style = Paint.Style.FILL
        fx.xfermode = null
        // A light pulse running from the launcher along the connected groove.
        if (glowLen > 0f && ballState == BallState.IDLE) {
            val d = (time * C * 3.2f) % (glowLen + C * 2f)
            if (d <= glowLen) {
                glowMeasure.getPosTan(d, pos, null)
                glowAt(cv, pos[0], pos[1], C * 0.2f, theme.glow, 120)
            }
        }
    }

    private fun arrow(cv: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, color: Int) {
        val ang = atan2(y1 - y0, x1 - x0)
        fx.style = Paint.Style.STROKE; fx.strokeCap = Paint.Cap.ROUND; fx.strokeJoin = Paint.Join.ROUND
        fx.strokeWidth = C * 0.075f
        fx.color = 0x88000000.toInt()
        cv.save(); cv.translate(C * 0.01f, C * 0.02f)
        cv.drawLine(x0, y0, x1, y1, fx)
        cv.restore()
        fx.color = color
        cv.drawLine(x0, y0, x1, y1, fx)
        val h = C * 0.16f
        val p = Path().apply {
            moveTo(x1 + cos(ang) * h * 0.4f, y1 + sin(ang) * h * 0.4f)
            lineTo(x1 + cos(ang + 2.4f) * h, y1 + sin(ang + 2.4f) * h)
            lineTo(x1 + cos(ang - 2.4f) * h, y1 + sin(ang - 2.4f) * h)
            close()
        }
        fx.style = Paint.Style.FILL
        cv.drawPath(p, fx)
    }

    private fun drawHint(cv: Canvas) {
        val m = hintMove
        if (m < 0 || busy) return
        val from = Move.from(m)
        val pulse = 0.5f + 0.5f * sin(hintT * 6f)
        val x = cellX(from)
        val y = cellY(from)
        fx.style = Paint.Style.STROKE
        fx.strokeWidth = C * (0.05f + 0.03f * pulse)
        fx.color = withAlpha(0xFFFFD34D.toInt(), (160 + 95 * pulse).toInt())
        rect.set(x + C * 0.03f, y + C * 0.03f, x + C * 0.97f, y + C * 0.97f)
        cv.drawRoundRect(rect, C * 0.14f, C * 0.14f, fx)
        fx.style = Paint.Style.FILL
        val cx = x + C / 2
        val cy = y + C / 2
        if (Move.isRotate(m)) {
            fx.style = Paint.Style.STROKE; fx.strokeWidth = C * 0.07f; fx.color = 0xFFFFD34D.toInt(); fx.strokeCap = Paint.Cap.ROUND
            rect.set(cx - C * 0.3f, cy - C * 0.3f, cx + C * 0.3f, cy + C * 0.3f)
            cv.drawArc(rect, hintT * 200f, 250f, false, fx)
            fx.style = Paint.Style.FILL
        } else {
            val d = Move.dir(m)
            val nudge = C * 0.25f * ((hintT * 1.4f) % 1f)
            arrow(cv, cx + Dir.DC[d] * nudge * 0.3f, cy + Dir.DR[d] * nudge * 0.3f,
                cx + Dir.DC[d] * (C * 0.55f + nudge), cy + Dir.DR[d] * (C * 0.55f + nudge), 0xFFFFD34D.toInt())
        }
    }

    /** Tutorial hand: a fingertip that repeatedly drags the tile along the suggested move. */
    private fun drawGuide(cv: Canvas) {
        val m = guideMove
        if (m < 0 || busy || dragCell >= 0) return
        val from = Move.from(m)
        val x0 = cellX(from) + C / 2
        val y0 = cellY(from) + C / 2
        val ph = (time % 1.6f) / 1.6f
        val (x1, y1) = if (Move.isRotate(m)) x0 to y0 else cellX(Move.to(m)) + C / 2 to cellY(Move.to(m)) + C / 2
        val e = when {
            ph < 0.2f -> 0f
            ph < 0.7f -> { val t = (ph - 0.2f) / 0.5f; t * t * (3 - 2 * t) }
            else -> 1f
        }
        val alpha = when {
            ph < 0.1f -> ph / 0.1f
            ph > 0.85f -> (1f - ph) / 0.15f
            else -> 1f
        }
        val hx = x0 + (x1 - x0) * e
        val hy = y0 + (y1 - y0) * e
        fx.style = Paint.Style.FILL
        fx.color = withAlpha(0xFF000000.toInt(), (70 * alpha).toInt())
        cv.drawCircle(hx + C * 0.05f, hy + C * 0.08f, C * 0.17f, fx)
        fx.color = withAlpha(0xFFFFFFFF.toInt(), (235 * alpha).toInt())
        cv.drawCircle(hx, hy, C * 0.16f, fx)
        fx.style = Paint.Style.STROKE
        fx.strokeWidth = C * 0.03f
        fx.color = withAlpha(0xFFFFD34D.toInt(), (255 * alpha).toInt())
        cv.drawCircle(hx, hy, C * 0.16f, fx)
        if (ph < 0.25f) {
            fx.color = withAlpha(0xFFFFFFFF.toInt(), (200 * (1f - ph / 0.25f)).toInt())
            cv.drawCircle(x0, y0, C * (0.2f + ph), fx)
        }
        fx.style = Paint.Style.FILL
    }

    private fun drawBallAndTrail(cv: Canvas) {
        if (C == 0f || ballState == BallState.WAVE || ballState == BallState.DONE) return
        if (trail.kind == TrailKind.RAINBOW && trailCount > 2 && ballState == BallState.ROLLING) {
            fx.style = Paint.Style.STROKE; fx.strokeCap = Paint.Cap.ROUND
            for (i in 1 until trailCount) {
                val k = 1f - i / trailCount.toFloat()
                fx.strokeWidth = ballR * 1.6f * k
                fx.color = withAlpha(Textures.hsv((time * 360f + i * 18f) % 360f, 0.7f, 1f), (200 * k).toInt())
                cv.drawLine(trailX[i - 1], trailY[i - 1], trailX[i], trailY[i], fx)
            }
            fx.style = Paint.Style.FILL
        }
        val r = ballR * ballScale
        if (r <= 0.5f) return
        painter.draw(cv, ballX, ballY, r, rollX, rollY, ballAlpha, drawShadow = ballState != BallState.DROPPING, time = time)
    }

    private fun drawWave(cv: Canvas) {
        if (waveT < 0f) return
        val route = rollTrace?.route ?: return
        for ((k, st) in route.withIndex()) {
            val e = (waveT - k * 0.05f) / 0.35f
            if (e <= 0f || e >= 1f) continue
            val a = sin(e * PI.toFloat())
            val x = cellX(st.cell)
            val y = cellY(st.cell)
            fx.xfermode = addMode
            fx.color = withAlpha(theme.glow, (120 * a).toInt())
            rect.set(x + C * 0.04f, y + C * 0.04f, x + C * 0.96f, y + C * 0.96f)
            cv.drawRoundRect(rect, C * 0.12f, C * 0.12f, fx)
            fx.xfermode = null
        }
    }
}
