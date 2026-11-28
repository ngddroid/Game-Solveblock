package com.ngstudio.solveblock.engine

import kotlin.math.ln
import kotlin.random.Random

/** Knobs for one difficulty tier of the level pack. */
data class TierSpec(
    val name: String,
    val levels: IntRange,
    val size: Int,
    val pathLen: IntRange,
    val empties: IntRange,
    val fixedPathFrac: Double,
    val decoys: IntRange,
    val fixedPipeFrac: Double = 0.35,
    val minPar: Int,
    val maxPar: Int = 99,
    val scramble: IntRange,
    val tries: Int = 2,
    val cross: Double = 0.0,
    val portal: Double = 0.0,
    val rotators: IntRange = 0..0,
    val oneway: Double = 0.0,
    val glide: Double = 0.0,
    val gems: IntRange = 0..0,
    val require: Int = 0,
    val stateCap: Int = 1_000_000,
    val turnBias: Double = 0.6,
)

class Candidate(
    val cells: IntArray,
    val size: Int,
    val par: Int,
    val solution: IntArray,
    val explored: Int,
    val difficulty: Int,
    val seed: Long,
) {
    val mechanics: Int get() = Mechanic.of(cells)
    fun toLevel(number: Int) = Level(number, size, cells, par, solution, difficulty, seed)
}

object Difficulty {
    /**
     * Human-difficulty estimate. Weighted toward the optimal move count, search effort
     * (how many positions a perfect solver needed to look at), "detours" (moving a tile that has
     * to move again later — the classic hard-for-humans pattern), clutter and special mechanics.
     */
    fun score(cells: IntArray, n: Int, res: SolveResult): Int {
        val ids = IntArray(cells.size) { if (Tile.isMovable(cells[it])) it else -1 }
        val movedIds = IntArray(res.moves.size)
        for ((i, m) in res.moves.withIndex()) {
            val from = Move.from(m)
            if (Move.isRotate(m)) {
                movedIds[i] = 1000 + from
            } else {
                val to = Move.to(m)
                movedIds[i] = ids[from]
                ids[to] = ids[from]
                ids[from] = -1
            }
        }
        var detours = 0
        for (i in movedIds.indices) {
            for (j in i + 1 until movedIds.size) if (movedIds[j] == movedIds[i]) { detours++; break }
        }
        val distinct = movedIds.distinct().size
        val movable = cells.count { Tile.isMovable(it) }
        var mech = 0
        var rotators = 0
        for (t in cells) {
            when (Tile.kind(t)) {
                Tile.CROSS -> mech += 2
                Tile.PORTAL -> mech += 3
                Tile.ONEWAY -> mech += 4
            }
            if (Tile.isRotator(t)) rotators++
            if (Tile.isGlide(t)) mech += 4
        }
        mech += 6 * minOf(rotators, 3)
        val effort = ln(maxOf(res.explored, 2).toDouble()) / ln(2.0)
        val d = 10.0 * res.par + 6.0 * effort + 4.0 * detours + 3.0 * distinct + 1.5 * movable + mech + 8.0 * (n - 4)
        return d.toInt()
    }
}

object Generator {
    private const val MAX_PATH_ATTEMPTS = 300

    /** Builds, scrambles and solves one candidate. Null when this seed didn't produce a valid level. */
    fun generate(spec: TierSpec, seed: Long): Candidate? {
        val rng = Random(seed)
        val n = spec.size
        val solved = buildSolved(spec, rng) ?: return null
        val start = Tracer.findStart(solved)
        check(Tracer.connects(solved, n, start)) { "Generated solved board does not connect" }
        var best: Candidate? = null
        repeat(spec.tries) {
            val steps = rng.nextInt(spec.scramble.first, spec.scramble.last + 1)
            val s = scramble(solved, n, steps, rng)
            if (Tracer.connects(s, n, start)) return@repeat
            if (spec.require != 0 && (Mechanic.of(s) and spec.require) != spec.require) return@repeat
            val res = Solver.solve(s, n, spec.stateCap).result ?: return@repeat
            if (res.par < spec.minPar || res.par > spec.maxPar) return@repeat
            val d = Difficulty.score(s, n, res)
            if (best == null || d > best!!.difficulty) best = Candidate(s, n, res.par, res.moves, res.explored, d, seed)
        }
        return best
    }

    // ---------------------------------------------------------------- path

    private class PathCell(val cell: Int, val inDir: Int, var outDir: Int, var kind: Int)

    private fun buildSolved(spec: TierSpec, rng: Random): IntArray? {
        val n = spec.size
        repeat(MAX_PATH_ATTEMPTS) {
            val path = walkPath(spec, rng) ?: return@repeat
            val cells = decorate(spec, path, rng) ?: return@repeat
            if (Tracer.connects(cells, n, Tracer.findStart(cells))) return cells
        }
        return null
    }

    /** Returns cell -> PathCell for every path cell, or null on a dead end. */
    private fun walkPath(spec: TierSpec, rng: Random): Map<Int, PathCell>? {
        val n = spec.size
        val target = rng.nextInt(spec.pathLen.first, spec.pathLen.last + 1)
        val byCell = LinkedHashMap<Int, PathCell>()
        val start = rng.nextInt(n * n)
        val startDirs = (0..3).filter { Dir.step(start, it, n) >= 0 }
        val d0 = startDirs[rng.nextInt(startDirs.size)]
        byCell[start] = PathCell(start, -1, d0, Tile.START)
        val allowCross = rng.nextDouble() < spec.cross
        val allowPortal = rng.nextDouble() < spec.portal
        var portalUsed = false
        var pos = start
        var d = d0
        var interior = 0
        var guard = 0
        while (guard++ < n * n * 4) {
            val nx = Dir.step(pos, d, n)
            if (nx < 0) return null
            val occupied = byCell[nx]
            if (interior >= target) {
                if (occupied != null) return null
                byCell[nx] = PathCell(nx, d, -1, Tile.GOAL)
                if (spec.require and Mechanic.PORTAL != 0 && !portalUsed) return null
                if (spec.require and Mechanic.CROSS != 0 && byCell.values.none { it.kind == Tile.CROSS }) {
                    // A cross piece doesn't need a real crossing: a straight run can use one.
                    val straight = byCell.values.filter { it.kind == Tile.H || it.kind == Tile.V }
                    if (straight.isEmpty()) return null
                    straight[rng.nextInt(straight.size)].kind = Tile.CROSS
                }
                return byCell
            }
            if (occupied != null) {
                if (allowCross && isPerpendicularStraight(occupied, d)) {
                    occupied.kind = Tile.CROSS
                    interior++
                    pos = nx
                    continue
                }
                return null
            }
            if (allowPortal && !portalUsed && interior in 1..(target - 3) && rng.nextDouble() < 0.35) {
                val twin = pickPortalTwin(n, nx, d, byCell, rng)
                if (twin >= 0) {
                    byCell[nx] = PathCell(nx, d, d, Tile.PORTAL)
                    byCell[twin] = PathCell(twin, d, d, Tile.PORTAL)
                    portalUsed = true
                    interior += 2
                    pos = twin
                    continue
                }
            }
            val options = ArrayList<Int>(3)
            val weights = ArrayList<Double>(3)
            for (o in intArrayOf(d, Dir.cw(d), Dir.ccw(d))) {
                val after = Dir.step(nx, o, n)
                if (after < 0) continue
                val occ = byCell[after]
                val ok = occ == null || (allowCross && isPerpendicularStraight(occ, o))
                if (!ok) continue
                options += o
                weights += if (o == d) 1.0 - spec.turnBias else spec.turnBias / 2
            }
            if (options.isEmpty()) return null
            var r = rng.nextDouble() * weights.sum()
            var choice = options.last()
            for (i in options.indices) {
                r -= weights[i]
                if (r <= 0) { choice = options[i]; break }
            }
            val kind = Tile.kindForConn(Dir.bit(Dir.opp(d)) or Dir.bit(choice))
            byCell[nx] = PathCell(nx, d, choice, kind)
            interior++
            pos = nx
            d = choice
        }
        return null
    }

    private fun isPerpendicularStraight(p: PathCell, travel: Int): Boolean {
        val k = p.kind
        return (k == Tile.H && (travel == Dir.N || travel == Dir.S)) ||
            (k == Tile.V && (travel == Dir.E || travel == Dir.W))
    }

    private fun pickPortalTwin(n: Int, a: Int, d: Int, used: Map<Int, PathCell>, rng: Random): Int {
        val ar = a / n
        val ac = a % n
        val options = (0 until n * n).filter { b ->
            if (b == a || used.containsKey(b)) return@filter false
            val br = b / n
            val bc = b % n
            if (kotlin.math.abs(br - ar) + kotlin.math.abs(bc - ac) < 3) return@filter false
            val after = Dir.step(b, d, n)
            after >= 0 && after != a && !used.containsKey(after)
        }
        return if (options.isEmpty()) -1 else options[rng.nextInt(options.size)]
    }

    // ---------------------------------------------------------------- tiles

    private fun decorate(spec: TierSpec, path: Map<Int, PathCell>, rng: Random): IntArray? {
        val n = spec.size
        val cells = IntArray(n * n) { -1 }
        val interior = ArrayList<Int>()
        for (p in path.values) {
            cells[p.cell] = when (p.kind) {
                Tile.START -> Tile.make(Tile.START, dir = p.outDir, fixed = true)
                Tile.GOAL -> Tile.make(Tile.GOAL, dir = Dir.opp(p.inDir), fixed = true)
                Tile.PORTAL -> Tile.make(Tile.PORTAL, fixed = true, pair = 0)
                else -> {
                    interior += p.cell
                    Tile.make(p.kind)
                }
            }
        }
        // Stone (fixed) path pieces.
        for (c in interior) if (rng.nextDouble() < spec.fixedPathFrac) cells[c] = cells[c] or Tile.FIXED
        // Rotators: fixed disks whose groove can be turned.
        val rotCount = rng.nextInt(spec.rotators.first, spec.rotators.last + 1)
        val rotCandidates = interior.filter { Tile.isPipeKind(Tile.kind(cells[it])) }.shuffled(rng)
        for (c in rotCandidates.take(rotCount)) cells[c] = cells[c] or Tile.FIXED or Tile.ROTATOR
        // One-way gates on straight runs.
        if (rng.nextDouble() < spec.oneway) {
            val straights = interior.filter {
                val k = Tile.kind(cells[it])
                (k == Tile.H || k == Tile.V) && !Tile.isRotator(cells[it])
            }.shuffled(rng)
            for (c in straights.take(1 + rng.nextInt(2))) {
                val travel = path.getValue(c).inDir
                cells[c] = Tile.make(Tile.ONEWAY, dir = travel, fixed = true)
            }
        }
        // Keep enough wooden path pieces that the puzzle is about sliding.
        val movablePath = interior.filter { Tile.isMovable(cells[it]) }
        val wantMovable = minOf(interior.size, maxOf(2, spec.minPar / 2 + 1))
        if (movablePath.size < wantMovable) {
            val fixedPlain = interior.filter {
                Tile.isFixed(cells[it]) && !Tile.isRotator(cells[it]) && Tile.kind(cells[it]) != Tile.ONEWAY
            }.shuffled(rng)
            for (c in fixedPlain.take(wantMovable - movablePath.size)) cells[c] = cells[c] and Tile.FIXED.inv()
        }
        if (interior.none { Tile.isMovable(cells[it]) }) return null
        // Ice (glide) tiles.
        if (rng.nextDouble() < spec.glide) {
            val mov = interior.filter { Tile.isMovable(cells[it]) }.shuffled(rng)
            for (c in mov.take(1 + rng.nextInt(2))) cells[c] = cells[c] or Tile.GLIDE
        }
        // Gems on path pieces.
        val gemCount = rng.nextInt(spec.gems.first, spec.gems.last + 1)
        val gemCells = interior.filter { Tile.kind(cells[it]) != Tile.PORTAL }.shuffled(rng)
        for (c in gemCells.take(gemCount)) cells[c] = cells[c] or Tile.GEM

        // Off-path cells: gaps, wooden decoys, stone.
        val free = (0 until n * n).filter { cells[it] == -1 }.shuffled(rng).toMutableList()
        val empties = rng.nextInt(spec.empties.first, spec.empties.last + 1)
        if (free.size < empties) return null
        repeat(empties) { cells[free.removeAt(0)] = Tile.EMPTY }
        val decoys = minOf(free.size, rng.nextInt(spec.decoys.first, spec.decoys.last + 1))
        val pathKinds = interior.map { Tile.kind(cells[it]) }.filter { Tile.isPipeKind(it) }
        repeat(decoys) {
            val c = free.removeAt(0)
            val roll = rng.nextDouble()
            val kind = when {
                roll < 0.12 -> Tile.BLOCK
                roll < 0.16 && spec.cross > 0 -> Tile.CROSS
                roll < 0.6 && pathKinds.isNotEmpty() -> pathKinds[rng.nextInt(pathKinds.size)]
                else -> Tile.PIPES[rng.nextInt(Tile.PIPES.size)]
            }
            val glide = spec.glide > 0 && rng.nextDouble() < 0.2
            cells[c] = Tile.make(kind, glide = glide)
        }
        for (c in free) {
            cells[c] = if (rng.nextDouble() < spec.fixedPipeFrac) {
                Tile.make(Tile.PIPES[rng.nextInt(Tile.PIPES.size)], fixed = true)
            } else {
                Tile.make(Tile.BLOCK, fixed = true)
            }
        }
        // Gaps must be reachable by at least one wooden tile, otherwise nothing can move.
        val probe = IntArray(Rules.maxMoves(n))
        if (Rules.legalMoves(cells, n, probe) == 0) return null
        return cells
    }

    // ---------------------------------------------------------------- scramble

    /** Random legal moves from the solved board. Slides are reversible, so the result stays solvable. */
    fun scramble(solved: IntArray, n: Int, steps: Int, rng: Random): IntArray {
        val cells = solved.copyOf()
        val buf = IntArray(Rules.maxMoves(n))
        var last = -1
        var sameRotations = 0
        repeat(steps) {
            val count = Rules.legalMoves(cells, n, buf)
            if (count == 0) return cells
            var pick = -1
            for (attempt in 0 until 6) {
                val m = buf[rng.nextInt(count)]
                if (last >= 0 && isUndoOf(m, last)) continue
                if (Move.isRotate(m) && last >= 0 && Move.isRotate(last) && Move.from(m) == Move.from(last) && sameRotations >= 2) continue
                pick = m
                break
            }
            if (pick < 0) pick = buf[rng.nextInt(count)]
            sameRotations = if (Move.isRotate(pick) && last >= 0 && Move.isRotate(last) && Move.from(pick) == Move.from(last)) sameRotations + 1 else 0
            Rules.apply(cells, pick)
            last = pick
        }
        return cells
    }

    private fun isUndoOf(m: Int, prev: Int): Boolean =
        !Move.isRotate(m) && !Move.isRotate(prev) && Move.from(m) == Move.to(prev) && Move.to(m) == Move.from(prev)
}
