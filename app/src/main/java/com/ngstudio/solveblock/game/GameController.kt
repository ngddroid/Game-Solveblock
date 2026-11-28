package com.ngstudio.solveblock.game

import com.ngstudio.solveblock.engine.Level
import com.ngstudio.solveblock.engine.Rules
import com.ngstudio.solveblock.engine.Solver
import com.ngstudio.solveblock.engine.Tile
import com.ngstudio.solveblock.engine.Trace
import com.ngstudio.solveblock.engine.Tracer

/**
 * Pure game state for one level: the board, tile identities (so wood grain stays with its tile),
 * the move history for undo, and hint logic. Main-thread only.
 */
class GameController(val level: Level) {
    val n = level.size
    val cells: IntArray = level.copyCells()
    val ids: IntArray = IntArray(cells.size) { if (Tile.kind(cells[it]) != Tile.EMPTY) it else -1 }
    private val history = ArrayList<Int>()
    val start = Tracer.findStart(cells)

    val moves get() = history.size
    val canUndo get() = history.isNotEmpty()

    fun isLegal(m: Int) = Rules.isLegal(cells, n, m)

    fun apply(m: Int): Boolean {
        if (!Rules.isLegal(cells, n, m)) return false
        Rules.apply(cells, m)
        moveIds(m, forward = true)
        history += m
        return true
    }

    /** Reverts the last move and returns it, or null. */
    fun undo(): Int? {
        if (history.isEmpty()) return null
        val m = history.removeAt(history.size - 1)
        Rules.applyInverse(cells, m)
        moveIds(m, forward = false)
        return m
    }

    fun restart() {
        level.cells.copyInto(cells)
        for (i in ids.indices) ids[i] = if (Tile.kind(cells[i]) != Tile.EMPTY) i else -1
        history.clear()
    }

    private fun moveIds(m: Int, forward: Boolean) {
        if (com.ngstudio.solveblock.engine.Move.isRotate(m)) return
        val from = com.ngstudio.solveblock.engine.Move.from(m)
        val to = com.ngstudio.solveblock.engine.Move.to(m)
        if (forward) { ids[to] = ids[from]; ids[from] = -1 } else { ids[from] = ids[to]; ids[to] = -1 }
    }

    fun trace(): Trace = Tracer.trace(cells, n)
    fun solved(): Boolean = Tracer.connects(cells, n, start)

    /** Next move of the stored optimal solution when the player is still on it. */
    fun hintFromSolution(): Int? {
        if (history.size >= level.solution.size) return null
        for (i in history.indices) if (history[i] != level.solution[i]) return null
        return level.solution[history.size]
    }

    /** Fresh search from the current board (call off the main thread with a copy). */
    companion object {
        fun searchHint(cells: IntArray, n: Int): Int? {
            val res = Solver.solve(cells, n, 250_000).result ?: return null
            return res.moves.firstOrNull()
        }
    }
}
