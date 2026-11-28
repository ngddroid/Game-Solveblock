package com.ngstudio.solveblock.engine

/** An optimal solution: [moves] has length [par]. [explored] counts the states the search visited. */
class SolveResult(val par: Int, val moves: IntArray, val explored: Int)

/** [result] is null when the search ran out of budget ([exhausted] = false) or proved there is no solution. */
class SolveOutcome(val result: SolveResult?, val explored: Int, val exhausted: Boolean)

/**
 * Breadth-first search over board states, so the first solution found is optimal.
 * Only the cells that can change (non-fixed slots and rotators) are packed into the key,
 * a few bits per cell, which keeps millions of states in memory cheaply.
 */
object Solver {
    fun solve(cells: IntArray, n: Int, cap: Int = 2_000_000): SolveOutcome = Search(cells, n, cap).run()

    fun solveOrNull(cells: IntArray, n: Int, cap: Int = 2_000_000): SolveResult? = solve(cells, n, cap).result
}

private class Search(initial: IntArray, private val n: Int, private val cap: Int) {
    private val start = Tracer.findStart(initial)
    private val base = initial.copyOf()
    private val dyn: IntArray
    private val extraFlags: IntArray
    private val codeToValue: IntArray
    // Indexed by (tile and STATE_MASK); -1 = not a dynamic value. Avoids boxing in the hot loop.
    private val valueToCode = IntArray(Tile.STATE_MASK + 1) { -1 }
    private val bits: Int
    private val words: Int

    private var keys: LongArray
    private var parent: IntArray
    private var moveOf: IntArray
    private var count = 0
    private var table: IntArray
    private var tableMask: Int

    init {
        val dynList = ArrayList<Int>()
        for (i in initial.indices) {
            val t = initial[i]
            if (!Tile.isFixed(t) || Tile.isRotator(t)) dynList += i
        }
        dyn = dynList.toIntArray()
        extraFlags = IntArray(dyn.size)
        val values = ArrayList<Int>()
        fun addValue(v: Int) {
            if (valueToCode[v] < 0) {
                valueToCode[v] = values.size
                values += v
            }
        }
        addValue(Tile.EMPTY)
        for ((k, i) in dyn.withIndex()) {
            val t = initial[i]
            if (Tile.isRotator(t)) {
                extraFlags[k] = t and (Tile.FIXED or Tile.ROTATOR)
                var r = t and Tile.STATE_MASK
                repeat(4) { addValue(r); r = Tile.rotateCw(r) }
            } else {
                addValue(t and Tile.STATE_MASK)
            }
        }
        codeToValue = values.toIntArray()
        var b = 1
        while ((1 shl b) < values.size) b++
        bits = b
        words = maxOf(1, (dyn.size * bits + 63) / 64)
        val initCap = 1 shl 12
        keys = LongArray(initCap * words)
        parent = IntArray(initCap)
        moveOf = IntArray(initCap)
        table = IntArray(initCap * 2)
        tableMask = table.size - 1
        for (i in dyn) base[i] = Tile.EMPTY
    }

    private fun encode(cells: IntArray, out: LongArray) {
        java.util.Arrays.fill(out, 0L)
        var bitPos = 0
        for (i in dyn) {
            val code = valueToCode[cells[i] and Tile.STATE_MASK]
            check(code >= 0) { "Unexpected tile value ${cells[i]} at $i" }
            val w = bitPos ushr 6
            val off = bitPos and 63
            out[w] = out[w] or (code.toLong() shl off)
            if (off + bits > 64) out[w + 1] = out[w + 1] or (code.toLong() ushr (64 - off))
            bitPos += bits
        }
    }

    private fun decode(index: Int, out: IntArray) {
        System.arraycopy(base, 0, out, 0, base.size)
        var bitPos = 0
        val mask = (1L shl bits) - 1
        val o = index * words
        for ((k, i) in dyn.withIndex()) {
            val w = bitPos ushr 6
            val off = bitPos and 63
            var v = keys[o + w] ushr off
            if (off + bits > 64) v = v or (keys[o + w + 1] shl (64 - off))
            out[i] = codeToValue[(v and mask).toInt()] or extraFlags[k]
            bitPos += bits
        }
    }

    private fun hash(key: LongArray, offset: Int): Int {
        var h = -0x61c8864680b583ebL
        for (w in 0 until words) {
            h = (h xor key[offset + w]) * -0x40a7b892e31b1a47L
            h = h xor (h ushr 29)
        }
        return (h xor (h ushr 32)).toInt()
    }

    private fun sameKey(index: Int, key: LongArray): Boolean {
        val o = index * words
        for (w in 0 until words) if (keys[o + w] != key[w]) return false
        return true
    }

    private fun grow() {
        val newCap = parent.size * 2
        keys = keys.copyOf(newCap * words)
        parent = parent.copyOf(newCap)
        moveOf = moveOf.copyOf(newCap)
    }

    private fun rehash() {
        table = IntArray(table.size * 2)
        tableMask = table.size - 1
        for (idx in 0 until count) {
            var slot = hash(keys, idx * words) and tableMask
            while (table[slot] != 0) slot = (slot + 1) and tableMask
            table[slot] = idx + 1
        }
    }

    /** Adds [key] unless present. Returns true when it was new. */
    private fun insert(key: LongArray, par: Int, move: Int): Boolean {
        var slot = hash(key, 0) and tableMask
        while (true) {
            val e = table[slot]
            if (e == 0) break
            if (sameKey(e - 1, key)) return false
            slot = (slot + 1) and tableMask
        }
        if (count == parent.size) grow()
        System.arraycopy(key, 0, keys, count * words, words)
        parent[count] = par
        moveOf[count] = move
        table[slot] = count + 1
        count++
        if (count * 2 > table.size) rehash()
        return true
    }

    private fun reconstruct(index: Int): IntArray {
        val path = ArrayList<Int>()
        var i = index
        while (parent[i] >= 0) {
            path += moveOf[i]
            i = parent[i]
        }
        path.reverse()
        return path.toIntArray()
    }

    fun run(): SolveOutcome {
        if (start < 0) return SolveOutcome(null, 0, true)
        val cur = IntArray(base.size)
        val key = LongArray(words)
        val buf = IntArray(Rules.maxMoves(n))
        decodeInitial(cur)
        encode(cur, key)
        insert(key, -1, 0)
        if (Tracer.connects(cur, n, start)) return SolveOutcome(SolveResult(0, IntArray(0), 1), 1, false)
        var head = 0
        while (head < count) {
            decode(head, cur)
            val m = Rules.legalMoves(cur, n, buf)
            for (k in 0 until m) {
                val mv = buf[k]
                Rules.apply(cur, mv)
                encode(cur, key)
                if (insert(key, head, mv)) {
                    if (Tracer.connects(cur, n, start)) {
                        val moves = reconstruct(count - 1)
                        return SolveOutcome(SolveResult(moves.size, moves, count), count, false)
                    }
                    if (count >= cap) return SolveOutcome(null, count, false)
                }
                Rules.applyInverse(cur, mv)
            }
            head++
        }
        return SolveOutcome(null, count, true)
    }

    private fun decodeInitial(out: IntArray) {
        System.arraycopy(base, 0, out, 0, base.size)
        // Re-insert the dynamic tiles (without the cosmetic gem flag) exactly as decode() would.
        for ((k, i) in dyn.withIndex()) out[i] = codeToValue[valueToCode[initialValue(i)]] or extraFlags[k]
    }

    private val initialCells = initial.copyOf()
    private fun initialValue(i: Int) = initialCells[i] and Tile.STATE_MASK
}
