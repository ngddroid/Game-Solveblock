package com.ngstudio.solveblock.engine

/** Grid directions. A "travel direction" is where the ball is heading; a "side" is an edge of a cell. */
object Dir {
    const val N = 0
    const val E = 1
    const val S = 2
    const val W = 3

    val DR = intArrayOf(-1, 0, 1, 0)
    val DC = intArrayOf(0, 1, 0, -1)

    fun opp(d: Int) = (d + 2) and 3
    fun cw(d: Int) = (d + 1) and 3
    fun ccw(d: Int) = (d + 3) and 3
    fun bit(d: Int) = 1 shl d

    /** Neighbour cell index of [cell] in direction [d] on an [n]×[n] board, or -1 when off the board. */
    fun step(cell: Int, d: Int, n: Int): Int {
        val r = cell / n + DR[d]
        val c = cell % n + DC[d]
        return if (r < 0 || r >= n || c < 0 || c >= n) -1 else r * n + c
    }
}

/**
 * A tile is packed into an Int so boards are plain IntArrays (fast to copy, hash and store).
 *
 * bits 0-4  kind
 * bits 5-6  dir   (launcher exit side, hole opening side, one-way travel direction)
 * bit  7    fixed (stone: never slides)
 * bit  8    gem   (collectible carried by the tile)
 * bit  9    glide (ice: slides until it hits something)
 * bit  10   rotator (fixed disk; tap rotates the groove 90° clockwise)
 * bits 11-12 portal pair id
 */
object Tile {
    const val EMPTY = 0
    const val BLOCK = 1
    const val H = 2
    const val V = 3
    const val NE = 4
    const val ES = 5
    const val SW = 6
    const val WN = 7
    const val CROSS = 8
    const val START = 9
    const val GOAL = 10
    const val PORTAL = 11
    const val ONEWAY = 12

    const val KIND_MASK = 0x1F
    private const val DIR_SHIFT = 5
    const val FIXED = 1 shl 7
    const val GEM = 1 shl 8
    const val GLIDE = 1 shl 9
    const val ROTATOR = 1 shl 10
    private const val PAIR_SHIFT = 11

    /** Bits that matter for the puzzle state (everything except the cosmetic gem flag). */
    const val STATE_MASK = (KIND_MASK or (3 shl DIR_SHIFT) or GLIDE)

    val PIPES = intArrayOf(H, V, NE, ES, SW, WN)
    val CURVES = intArrayOf(NE, ES, SW, WN)

    fun make(
        kind: Int,
        dir: Int = 0,
        fixed: Boolean = false,
        gem: Boolean = false,
        glide: Boolean = false,
        rotator: Boolean = false,
        pair: Int = 0,
    ): Int {
        var t = (kind and KIND_MASK) or ((dir and 3) shl DIR_SHIFT) or ((pair and 3) shl PAIR_SHIFT)
        if (fixed) t = t or FIXED
        if (gem) t = t or GEM
        if (glide) t = t or GLIDE
        if (rotator) t = t or ROTATOR
        return t
    }

    fun kind(t: Int) = t and KIND_MASK
    fun dir(t: Int) = (t shr DIR_SHIFT) and 3
    fun pair(t: Int) = (t shr PAIR_SHIFT) and 3
    fun isFixed(t: Int) = (t and FIXED) != 0
    fun hasGem(t: Int) = (t and GEM) != 0
    fun isGlide(t: Int) = (t and GLIDE) != 0
    fun isRotator(t: Int) = (t and ROTATOR) != 0
    fun isEmpty(t: Int) = kind(t) == EMPTY
    fun isMovable(t: Int) = kind(t) != EMPTY && !isFixed(t)

    fun withDir(t: Int, d: Int) = (t and (3 shl DIR_SHIFT).inv()) or ((d and 3) shl DIR_SHIFT)
    fun withKind(t: Int, k: Int) = (t and KIND_MASK.inv()) or (k and KIND_MASK)

    /** Groove openings as a side bitmask (N=1, E=2, S=4, W=8). */
    fun conn(t: Int): Int = when (kind(t)) {
        H -> 0b1010
        V -> 0b0101
        NE -> 0b0011
        ES -> 0b0110
        SW -> 0b1100
        WN -> 0b1001
        CROSS, PORTAL -> 0b1111
        START, GOAL -> Dir.bit(dir(t))
        ONEWAY -> Dir.bit(dir(t)) or Dir.bit(Dir.opp(dir(t)))
        else -> 0
    }

    /** Pipe kind joining exactly the two sides in [mask], or -1. */
    fun kindForConn(mask: Int): Int = when (mask) {
        0b1010 -> H
        0b0101 -> V
        0b0011 -> NE
        0b0110 -> ES
        0b1100 -> SW
        0b1001 -> WN
        0b1111 -> CROSS
        else -> -1
    }

    fun isPipeKind(k: Int) = k in H..WN
    fun isCurveKind(k: Int) = k in NE..WN

    /** Rotates the groove 90° clockwise (kind and orientation), keeping every flag. */
    fun rotateCw(t: Int): Int {
        val k = kind(t)
        return when {
            isPipeKind(k) || k == CROSS -> withKind(t, kindForConn(rotateMask(conn(t), 1)))
            k == START || k == GOAL || k == ONEWAY -> withDir(t, Dir.cw(dir(t)))
            else -> t
        }
    }

    fun rotateCcw(t: Int): Int = rotateCw(rotateCw(rotateCw(t)))

    /** Rotates a side bitmask clockwise by [quarterTurns]. */
    fun rotateMask(mask: Int, quarterTurns: Int): Int {
        var m = mask
        repeat(quarterTurns and 3) { m = ((m shl 1) or (m shr 3)) and 0xF }
        return m
    }
}
