package com.ngstudio.solveblock.engine

/**
 * The 8 symmetries of a square board (4 rotations × optional mirror). Used to make sure no two
 * levels in a pack are the same puzzle seen rotated or mirrored.
 */
object Symmetry {
    /** Maps a side/direction under symmetry [s] (0..7). */
    fun mapDir(d: Int, s: Int): Int {
        var x = d
        if (s >= 4) x = if (x == Dir.E) Dir.W else if (x == Dir.W) Dir.E else x // mirror left-right
        return (x + (s and 3)) and 3
    }

    fun mapCell(cell: Int, n: Int, s: Int): Int {
        var r = cell / n
        var c = cell % n
        if (s >= 4) c = n - 1 - c
        repeat(s and 3) {
            val nr = c
            val nc = n - 1 - r
            r = nr; c = nc
        }
        return r * n + c
    }

    fun mapTile(t: Int, s: Int): Int {
        val k = Tile.kind(t)
        return when {
            Tile.isPipeKind(k) -> {
                var m = 0
                val conn = Tile.conn(t)
                for (d in 0..3) if (conn and Dir.bit(d) != 0) m = m or Dir.bit(mapDir(d, s))
                Tile.withKind(t, Tile.kindForConn(m))
            }
            k == Tile.START || k == Tile.GOAL || k == Tile.ONEWAY -> Tile.withDir(t, mapDir(Tile.dir(t), s))
            else -> t
        }
    }

    fun transform(cells: IntArray, n: Int, s: Int): IntArray {
        val out = IntArray(cells.size)
        for (i in cells.indices) out[mapCell(i, n, s)] = mapTile(cells[i], s)
        return out
    }

    /** Order-independent fingerprint: the smallest hash over all 8 symmetric variants. */
    fun canonicalHash(cells: IntArray, n: Int): Long {
        var best = Long.MAX_VALUE
        for (s in 0 until 8) {
            val v = transform(cells, n, s)
            var h = 1125899906842597L + n
            for (t in v) h = 31 * h + (t and Tile.GEM.inv())
            if (h < best) best = h
        }
        return best
    }
}
