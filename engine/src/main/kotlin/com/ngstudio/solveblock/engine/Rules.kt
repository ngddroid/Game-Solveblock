package com.ngstudio.solveblock.engine

/** Mechanic flags, stored per level so the game can show first-time tutorials. */
object Mechanic {
    const val GEM = 1
    const val CROSS = 2
    const val PORTAL = 4
    const val ROTATOR = 8
    const val ONEWAY = 16
    const val GLIDE = 32

    fun of(cells: IntArray): Int {
        var m = 0
        for (t in cells) {
            if (Tile.hasGem(t)) m = m or GEM
            if (Tile.isGlide(t)) m = m or GLIDE
            if (Tile.isRotator(t)) m = m or ROTATOR
            when (Tile.kind(t)) {
                Tile.CROSS -> m = m or CROSS
                Tile.PORTAL -> m = m or PORTAL
                Tile.ONEWAY -> m = m or ONEWAY
            }
        }
        return m
    }
}

/**
 * A move packed into an Int:
 * bit 0      type (0 = slide, 1 = rotate)
 * bits 1-6   from cell
 * bits 7-12  to cell (slides)
 * bits 13-14 direction (slides)
 */
object Move {
    fun slide(from: Int, to: Int, dir: Int) = (from shl 1) or (to shl 7) or (dir shl 13)
    fun rotate(cell: Int) = 1 or (cell shl 1)

    fun isRotate(m: Int) = (m and 1) == 1
    fun from(m: Int) = (m shr 1) and 0x3F
    fun to(m: Int) = (m shr 7) and 0x3F
    fun dir(m: Int) = (m shr 13) and 3

    fun describe(m: Int, n: Int): String =
        if (isRotate(m)) "rotate(${from(m) / n},${from(m) % n})"
        else "(${from(m) / n},${from(m) % n})${"NESW"[dir(m)]}"
}

object Rules {
    /**
     * Where a tile at [from] ends up when pushed in [dir], or -1 when it can't move.
     * Normal tiles move exactly one cell into an empty neighbour; glide (ice) tiles keep
     * sliding while the next cell is empty.
     */
    fun slideTarget(cells: IntArray, n: Int, from: Int, dir: Int): Int {
        val t = cells[from]
        if (!Tile.isMovable(t)) return -1
        var cur = Dir.step(from, dir, n)
        if (cur < 0 || !Tile.isEmpty(cells[cur])) return -1
        if (!Tile.isGlide(t)) return cur
        while (true) {
            val nx = Dir.step(cur, dir, n)
            if (nx < 0 || !Tile.isEmpty(cells[nx])) return cur
            cur = nx
        }
    }

    /** Writes every legal move into [out] and returns how many there are. */
    fun legalMoves(cells: IntArray, n: Int, out: IntArray): Int {
        var count = 0
        for (i in cells.indices) {
            val t = cells[i]
            if (Tile.isRotator(t)) {
                out[count++] = Move.rotate(i)
                continue
            }
            if (!Tile.isMovable(t)) continue
            for (d in 0..3) {
                val to = slideTarget(cells, n, i, d)
                if (to >= 0) out[count++] = Move.slide(i, to, d)
            }
        }
        return count
    }

    fun maxMoves(n: Int) = n * n * 4

    fun apply(cells: IntArray, m: Int) {
        val from = Move.from(m)
        if (Move.isRotate(m)) {
            cells[from] = Tile.rotateCw(cells[from])
        } else {
            val to = Move.to(m)
            cells[to] = cells[from]
            cells[from] = Tile.EMPTY
        }
    }

    /** Exactly reverses [apply] (glide moves can't always be undone by a legal move, so this is direct). */
    fun applyInverse(cells: IntArray, m: Int) {
        val from = Move.from(m)
        if (Move.isRotate(m)) {
            cells[from] = Tile.rotateCcw(cells[from])
        } else {
            val to = Move.to(m)
            cells[from] = cells[to]
            cells[to] = Tile.EMPTY
        }
    }

    fun isLegal(cells: IntArray, n: Int, m: Int): Boolean {
        val from = Move.from(m)
        if (from >= cells.size) return false
        if (Move.isRotate(m)) return Tile.isRotator(cells[from])
        return slideTarget(cells, n, from, Move.dir(m)) == Move.to(m)
    }
}
