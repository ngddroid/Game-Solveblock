package com.ngstudio.solveblock.render

import kotlin.math.floor

/** Small, fast value-noise toolkit for baking textures (deterministic per seed). */
object Noise {
    fun hash(ix: Int, iy: Int, seed: Int): Float {
        var h = ix * 374761393 + iy * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777216f
    }

    private fun fade(t: Float) = t * t * (3f - 2f * t)

    fun value(x: Float, y: Float, seed: Int): Float {
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = fade(x - x0)
        val fy = fade(y - y0)
        val a = hash(x0, y0, seed)
        val b = hash(x0 + 1, y0, seed)
        val c = hash(x0, y0 + 1, seed)
        val d = hash(x0 + 1, y0 + 1, seed)
        val top = a + (b - a) * fx
        val bot = c + (d - c) * fx
        return top + (bot - top) * fy
    }

    /** Value noise that repeats every [px]×[py] lattice cells (for seamless tiling patterns). */
    fun periodic(x: Float, y: Float, px: Int, py: Int, seed: Int): Float {
        val x0f = floor(x).toInt()
        val y0f = floor(y).toInt()
        val fx = fade(x - x0f)
        val fy = fade(y - y0f)
        val x0 = Math.floorMod(x0f, px)
        val y0 = Math.floorMod(y0f, py)
        val x1 = (x0 + 1) % px
        val y1 = (y0 + 1) % py
        val a = hash(x0, y0, seed)
        val b = hash(x1, y0, seed)
        val c = hash(x0, y1, seed)
        val d = hash(x1, y1, seed)
        val top = a + (b - a) * fx
        val bot = c + (d - c) * fx
        return top + (bot - top) * fy
    }

    fun fbm(x: Float, y: Float, octaves: Int, seed: Int): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (o in 0 until octaves) {
            sum += value(x * freq, y * freq, seed + o * 101) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2.03f
        }
        return sum / norm
    }

    fun fbmPeriodic(x: Float, y: Float, px: Int, py: Int, octaves: Int, seed: Int): Float {
        var sum = 0f
        var amp = 0.5f
        var mult = 1
        var norm = 0f
        for (o in 0 until octaves) {
            sum += periodic(x * mult, y * mult, px * mult, py * mult, seed + o * 101) * amp
            norm += amp
            amp *= 0.5f
            mult *= 2
        }
        return sum / norm
    }

    fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
