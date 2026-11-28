package com.ngstudio.solveblock.engine

/**
 * Levels 1-5: hand-designed so a brand-new player always wins while learning one idea per level.
 * Notation per cell: tile letter + 'f' (fixed stone) or 'm' (wood). S/G = launcher/hole with
 * their direction letter (N/E/S/W): launcher exit side, hole opening side.
 * Pipes: H V, a = N-E, b = E-S, c = S-W, d = W-N, # block, . gap, * adds a gem.
 */
object Tutorials {
    val hints = listOf(
        "Drag the wooden tile into the gap",
        "Two slides make a turn",
        "Stone tiles never move",
        "Order matters — plan before you slide",
        "Match the par to earn 3 stars",
    )

    private val layouts = listOf(
        listOf("SE Hf .  GW", "#f #f Hm #f", "#f #f #f #f", "#f #f #f #f"),
        listOf("SS #f #f #f", "Vf #f #f #f", ".  .  Hf GW", "am Hm* #f #f"),
        listOf("#f SS #f #f", "Vm Vf .  #f", "am* .  .  cf", "#f #f Hm GN"),
        listOf("SE Hf .  cm*", "#f #f Vf #f", "am Hm .  Vm", "GE .  df #f"),
        listOf("GS Hm .  #f", "Vm am* Hm cf", ".  #f .  Vf", "#f #f #f SN"),
    )

    val count get() = layouts.size

    fun parse(rows: List<String>): Pair<Int, IntArray> {
        val n = rows.size
        val cells = IntArray(n * n)
        for ((r, row) in rows.withIndex()) {
            val tokens = row.trim().split(Regex("\\s+"))
            require(tokens.size == n) { "Row $r has ${tokens.size} cells, expected $n" }
            for ((c, tok) in tokens.withIndex()) cells[r * n + c] = parseCell(tok)
        }
        return n to cells
    }

    private fun parseCell(tok: String): Int {
        val gem = tok.endsWith("*")
        val t = tok.removeSuffix("*")
        val dirOf = { ch: Char -> "NESW".indexOf(ch).also { require(it >= 0) { "Bad dir in $tok" } } }
        return when (t[0]) {
            '.' -> Tile.EMPTY
            'S' -> Tile.make(Tile.START, dir = dirOf(t[1]), fixed = true)
            'G' -> Tile.make(Tile.GOAL, dir = dirOf(t[1]), fixed = true)
            else -> {
                val kind = when (t[0]) {
                    '#' -> Tile.BLOCK
                    'H' -> Tile.H
                    'V' -> Tile.V
                    'a' -> Tile.NE
                    'b' -> Tile.ES
                    'c' -> Tile.SW
                    'd' -> Tile.WN
                    '+' -> Tile.CROSS
                    else -> error("Unknown tile $tok")
                }
                Tile.make(kind, fixed = t.getOrNull(1) == 'f', gem = gem)
            }
        }
    }

    /** Builds tutorial level [number] (1-based) with its verified optimal solution. */
    fun level(number: Int): Level {
        val (n, cells) = parse(layouts[number - 1])
        val res = Solver.solveOrNull(cells, n) ?: error("Tutorial $number is unsolvable")
        val d = Difficulty.score(cells, n, res)
        return Level(number, n, cells, res.par, res.moves, d, seed = number.toLong())
    }
}
