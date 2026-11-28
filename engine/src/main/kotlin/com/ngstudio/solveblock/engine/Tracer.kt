package com.ngstudio.solveblock.engine

/**
 * One cell of the ball's route. [inDir] is the travel direction when entering (-1 for the launcher),
 * [outDir] the travel direction when leaving (-1 for the hole). For portals the ball enters
 * one portal ([teleportTo] = twin cell) and the next step starts at the twin.
 */
data class RouteStep(val cell: Int, val inDir: Int, val outDir: Int, val teleportTo: Int = -1)

/**
 * Result of rolling the ball from the launcher.
 * [route] is every cell reached while the groove stayed connected (launcher first).
 * When [success] is true the last step is the hole.
 */
class Trace(val success: Boolean, val route: List<RouteStep>, val gems: List<Int>)

object Tracer {
    fun findStart(cells: IntArray): Int = cells.indexOfFirst { Tile.kind(it) == Tile.START }
    fun findGoal(cells: IntArray): Int = cells.indexOfFirst { Tile.kind(it) == Tile.GOAL }

    private fun twinPortal(cells: IntArray, at: Int): Int {
        val p = Tile.pair(cells[at])
        for (i in cells.indices) {
            if (i != at && Tile.kind(cells[i]) == Tile.PORTAL && Tile.pair(cells[i]) == p) return i
        }
        return -1
    }

    /** Allocation-free connectivity check used by the solver. */
    fun connects(cells: IntArray, n: Int, start: Int): Boolean {
        var d = Tile.dir(cells[start])
        var cur = start
        // A deterministic walk; more than 2 visits per cell-side means a loop.
        var budget = cells.size * 4 + 8
        while (budget-- > 0) {
            val nx = Dir.step(cur, d, n)
            if (nx < 0) return false
            val t = cells[nx]
            val entrySide = Dir.opp(d)
            when (Tile.kind(t)) {
                Tile.GOAL -> return Tile.dir(t) == entrySide
                Tile.CROSS -> cur = nx
                Tile.ONEWAY -> {
                    if (Tile.dir(t) != d) return false
                    cur = nx
                }
                Tile.PORTAL -> {
                    val twin = twinPortal(cells, nx)
                    if (twin < 0) return false
                    cur = twin
                }
                Tile.H, Tile.V, Tile.NE, Tile.ES, Tile.SW, Tile.WN -> {
                    val c = Tile.conn(t)
                    if (c and Dir.bit(entrySide) == 0) return false
                    val exitMask = c and Dir.bit(entrySide).inv()
                    d = Integer.numberOfTrailingZeros(exitMask)
                    cur = nx
                }
                else -> return false
            }
        }
        return false
    }

    /** Full trace with the route, used for animation, Path Glow and gem collection. */
    fun trace(cells: IntArray, n: Int): Trace {
        val start = findStart(cells)
        if (start < 0) return Trace(false, emptyList(), emptyList())
        val route = ArrayList<RouteStep>()
        val gems = ArrayList<Int>()
        var d = Tile.dir(cells[start])
        var cur = start
        route += RouteStep(start, -1, d)
        var budget = cells.size * 4 + 8
        while (budget-- > 0) {
            val nx = Dir.step(cur, d, n)
            if (nx < 0) return Trace(false, route, gems)
            val t = cells[nx]
            val entrySide = Dir.opp(d)
            when (Tile.kind(t)) {
                Tile.GOAL -> {
                    return if (Tile.dir(t) == entrySide) {
                        route += RouteStep(nx, d, -1)
                        Trace(true, route, gems)
                    } else Trace(false, route, gems)
                }
                Tile.CROSS -> {
                    route += RouteStep(nx, d, d)
                    cur = nx
                }
                Tile.ONEWAY -> {
                    if (Tile.dir(t) != d) return Trace(false, route, gems)
                    route += RouteStep(nx, d, d)
                    cur = nx
                }
                Tile.PORTAL -> {
                    val twin = twinPortal(cells, nx)
                    if (twin < 0) return Trace(false, route, gems)
                    route += RouteStep(nx, d, d, teleportTo = twin)
                    route += RouteStep(twin, d, d)
                    cur = twin
                }
                Tile.H, Tile.V, Tile.NE, Tile.ES, Tile.SW, Tile.WN -> {
                    val c = Tile.conn(t)
                    if (c and Dir.bit(entrySide) == 0) return Trace(false, route, gems)
                    val out = Integer.numberOfTrailingZeros(c and Dir.bit(entrySide).inv())
                    route += RouteStep(nx, d, out)
                    d = out
                    cur = nx
                }
                else -> return Trace(false, route, gems)
            }
            if (Tile.hasGem(t) && nx !in gems) gems += nx
        }
        return Trace(false, route, gems)
    }
}
