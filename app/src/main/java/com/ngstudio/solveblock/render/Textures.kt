package com.ngstudio.solveblock.render

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** Surface families the texture baker knows how to make. */
enum class Material { WOOD, WOOD_SOFT, STONE, ICE, MARBLE, CANDY, NEON, BASALT, NEBULA, FELT, METAL, CERAMIC }

/** A material plus the three tones it is painted with (light, mid, dark as 0xAARRGGBB). */
data class MaterialSpec(val material: Material, val light: Int, val mid: Int, val dark: Int, val accent: Int = mid)

object Textures {
    fun lerp(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val aa = (a ushr 24) and 0xFF; val ar = (a shr 16) and 0xFF; val ag = (a shr 8) and 0xFF; val ab = a and 0xFF
        val ba = (b ushr 24) and 0xFF; val br = (b shr 16) and 0xFF; val bg = (b shr 8) and 0xFF; val bb = b and 0xFF
        return ((aa + (ba - aa) * k).toInt() shl 24) or ((ar + (br - ar) * k).toInt() shl 16) or
            ((ag + (bg - ag) * k).toInt() shl 8) or (ab + (bb - ab) * k).toInt()
    }

    /** light (t=0) → mid (t=0.5) → dark (t=1). */
    fun tone(spec: MaterialSpec, t: Float): Int =
        if (t < 0.5f) lerp(spec.light, spec.mid, t * 2f) else lerp(spec.mid, spec.dark, (t - 0.5f) * 2f)

    fun scale(c: Int, f: Float): Int {
        val r = (((c shr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((c and 0xFF) * f).toInt().coerceIn(0, 255)
        return (c and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
    }

    /** Bakes a [w]×[h] texture. Tileable where it matters (patterns repeat when the shader repeats). */
    fun bake(spec: MaterialSpec, w: Int, h: Int, seed: Int): Bitmap {
        val px = IntArray(w * h)
        val s = seed
        for (y in 0 until h) {
            for (x in 0 until w) {
                val fx = x.toFloat()
                val fy = y.toFloat()
                px[y * w + x] = when (spec.material) {
                    Material.WOOD -> wood(spec, fx, fy, s, 1f)
                    Material.WOOD_SOFT -> wood(spec, fx, fy, s, 0.55f)
                    Material.STONE -> stone(spec, fx, fy, s)
                    Material.ICE -> ice(spec, fx, fy, s)
                    Material.MARBLE -> marble(spec, fx, fy, s)
                    Material.CANDY -> candy(spec, fx, fy, s)
                    Material.NEON -> neon(spec, fx, fy, s)
                    Material.BASALT -> basalt(spec, fx, fy, s)
                    Material.NEBULA -> nebula(spec, fx, fy, s)
                    Material.FELT -> felt(spec, fx, fy, s)
                    Material.METAL -> metal(spec, fx, fy, s)
                    Material.CERAMIC -> ceramic(spec, fx, fy, s)
                }
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun wood(spec: MaterialSpec, x: Float, y: Float, s: Int, contrast: Float): Int {
        // Long fibres along x, gentle growth rings bent by a low-frequency warp, soft colour drift.
        val warp = Noise.fbm(x * 0.004f, y * 0.02f, 4, s) * 6.5f
        val rings = y * 0.048f + warp + Noise.value(x * 0.0018f, y * 0.004f, s + 7) * 3.5f
        val ring = 0.5f + 0.5f * sin(rings * 6.2831855f)
        val ringSharp = ring * ring * ring
        val fibre = Noise.value(x * 0.9f, y * 0.07f, s + 13)
        val fine = Noise.value(x * 2.4f, y * 0.35f, s + 19)
        val blotch = Noise.fbm(x * 0.01f, y * 0.01f, 3, s + 29)
        var t = 0.3f + contrast * (ringSharp * 0.26f + (fibre - 0.5f) * 0.12f + (fine - 0.5f) * 0.05f) + (blotch - 0.5f) * 0.22f * contrast
        val streak = Noise.value(x * 0.01f, y * 0.25f, s + 41)
        if (streak > 0.86f) t += (streak - 0.86f) * 1.1f * contrast
        return tone(spec, t.coerceIn(0f, 1f))
    }

    private fun stone(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        // Fine, even granite: soft large-scale drift, tiny grain, rare faint veins.
        val base = Noise.fbm(x * 0.012f, y * 0.012f, 4, s)
        val grain = Noise.value(x * 0.7f, y * 0.7f, s + 3)
        val ridge = 1f - abs(Noise.fbm(x * 0.008f, y * 0.008f, 4, s + 9) * 2f - 1f)
        var t = 0.38f + (base - 0.5f) * 0.45f + (grain - 0.5f) * 0.1f
        if (ridge > 0.975f) t += (ridge - 0.975f) * 5f
        var c = tone(spec, t.coerceIn(0f, 1f))
        val speck = Noise.hash(x.toInt(), y.toInt(), s + 5)
        if (speck > 0.992f) c = lerp(c, spec.light, 0.45f)
        return c
    }

    private fun ice(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val streak = Noise.fbm((x + y) * 0.03f, (x - y) * 0.004f, 3, s)
        val frost = Noise.fbm(x * 0.05f, y * 0.05f, 4, s + 4)
        val crack = 1f - abs(Noise.fbm(x * 0.016f, y * 0.016f, 3, s + 8) * 2f - 1f)
        var t = 0.3f + (streak - 0.5f) * 0.7f + (frost - 0.5f) * 0.4f
        var c = tone(spec, t.coerceIn(0f, 1f))
        if (crack > 0.95f) c = lerp(c, 0xFFFFFFFF.toInt(), (crack - 0.95f) * 14f)
        if (Noise.hash(x.toInt(), y.toInt(), s + 11) > 0.992f) c = lerp(c, 0xFFFFFFFF.toInt(), 0.8f)
        return c
    }

    private fun marble(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val n = Noise.fbm(x * 0.012f, y * 0.012f, 5, s)
        val v = abs(sin((x * 0.018f + y * 0.006f + n * 7f)))
        val vein = Noise.smoothstep(0.08f, 0.0f, v)
        val cloud = Noise.fbm(x * 0.03f, y * 0.03f, 3, s + 2)
        var c = tone(spec, (0.15f + cloud * 0.55f).coerceIn(0f, 1f))
        c = lerp(c, spec.accent, vein * 0.8f)
        return c
    }

    private fun candy(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val stripe = 0.5f + 0.5f * sin((x + y) * 0.06f)
        val soft = Noise.fbm(x * 0.02f, y * 0.02f, 3, s)
        var c = tone(spec, (0.1f + stripe * 0.25f + (soft - 0.5f) * 0.25f).coerceIn(0f, 1f))
        val sugar = Noise.hash(x.toInt(), y.toInt(), s + 3)
        if (sugar > 0.985f) c = lerp(c, 0xFFFFFFFF.toInt(), 0.7f)
        return c
    }

    private fun neon(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val n = Noise.fbm(x * 0.02f, y * 0.02f, 3, s)
        var c = tone(spec, (0.55f + (n - 0.5f) * 0.5f).coerceIn(0f, 1f))
        val gx = abs(((x / 24f) % 1f) - 0.5f)
        val gy = abs(((y / 24f) % 1f) - 0.5f)
        val line = maxOf(Noise.smoothstep(0.47f, 0.5f, gx), Noise.smoothstep(0.47f, 0.5f, gy))
        c = lerp(c, spec.accent, line * 0.35f)
        return c
    }

    private fun basalt(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val base = Noise.fbm(x * 0.025f, y * 0.025f, 4, s)
        val ridge = 1f - abs(Noise.fbm(x * 0.009f, y * 0.009f, 4, s + 6) * 2f - 1f)
        var c = tone(spec, (0.55f + (base - 0.5f) * 0.8f).coerceIn(0f, 1f))
        if (ridge > 0.9f) c = lerp(c, spec.accent, ((ridge - 0.9f) * 10f).coerceIn(0f, 1f))
        return c
    }

    private fun nebula(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val n = Noise.fbm(x * 0.008f, y * 0.008f, 5, s)
        val m = Noise.fbm(x * 0.02f + 40f, y * 0.02f, 4, s + 5)
        var c = tone(spec, (0.85f - n * 0.6f).coerceIn(0f, 1f))
        c = lerp(c, spec.accent, Noise.smoothstep(0.55f, 0.8f, m) * 0.5f)
        val star = Noise.hash(x.toInt(), y.toInt(), s + 9)
        if (star > 0.996f) c = lerp(c, 0xFFFFFFFF.toInt(), 0.9f)
        return c
    }

    private fun felt(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val n = Noise.fbm(x * 0.05f, y * 0.05f, 3, s)
        val fibre = Noise.hash(x.toInt(), y.toInt(), s + 1)
        return tone(spec, (0.45f + (n - 0.5f) * 0.5f + (fibre - 0.5f) * 0.12f).coerceIn(0f, 1f))
    }

    /** Smooth glossy porcelain / lacquer: almost flat with a whisper of cloudiness. */
    private fun ceramic(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val cloud = Noise.fbm(x * 0.006f, y * 0.006f, 3, s)
        val fine = Noise.value(x * 0.5f, y * 0.5f, s + 3)
        return tone(spec, (0.28f + (cloud - 0.5f) * 0.22f + (fine - 0.5f) * 0.03f).coerceIn(0f, 1f))
    }

    private fun metal(spec: MaterialSpec, x: Float, y: Float, s: Int): Int {
        val brushed = Noise.value(x * 0.02f, y * 1.2f, s)
        val broad = Noise.fbm(x * 0.01f, y * 0.01f, 3, s + 2)
        return tone(spec, (0.35f + (brushed - 0.5f) * 0.3f + (broad - 0.5f) * 0.4f).coerceIn(0f, 1f))
    }

    /** Seamless square pattern for ball skins (repeats every [size] px in both axes). */
    fun ballPattern(kind: BallPattern, base: Int, accent: Int, size: Int, seed: Int): Bitmap {
        val px = IntArray(size * size)
        val cells = 4
        for (y in 0 until size) for (x in 0 until size) {
            val u = x.toFloat() / size
            val v = y.toFloat() / size
            val a: Float = when (kind) {
                BallPattern.NONE -> 0f
                BallPattern.SWIRL -> {
                    val w = sin((u * 2f + 0.18f * sin(v * 6.2831855f * 2f)) * 6.2831855f)
                    Noise.smoothstep(0.35f, 0.75f, w) * 0.95f
                }
                BallPattern.STRIPES -> Noise.smoothstep(0.1f, 0.35f, sin((u + v) * 6.2831855f * 2f))
                BallPattern.SPECKLE -> {
                    val n = Noise.fbmPeriodic(u * cells * 2, v * cells * 2, cells * 2, cells * 2, 3, seed)
                    Noise.smoothstep(0.58f, 0.68f, n) * 0.85f
                }
                BallPattern.CRACKS -> {
                    val n = Noise.fbmPeriodic(u * cells, v * cells, cells, cells, 4, seed)
                    val r = 1f - abs(n * 2f - 1f)
                    Noise.smoothstep(0.86f, 0.97f, r)
                }
                BallPattern.STARS -> {
                    val n = Noise.fbmPeriodic(u * cells, v * cells, cells, cells, 4, seed)
                    val star = if (Noise.hash(x, y, seed + 3) > 0.985f) 1f else 0f
                    maxOf(Noise.smoothstep(0.5f, 0.8f, n) * 0.55f, star)
                }
                BallPattern.GRID -> {
                    val gx = abs(((u * 4f) % 1f) - 0.5f)
                    val gy = abs(((v * 4f) % 1f) - 0.5f)
                    maxOf(Noise.smoothstep(0.42f, 0.5f, gx), Noise.smoothstep(0.42f, 0.5f, gy))
                }
                BallPattern.PRISM -> 1f
                BallPattern.CRYSTAL -> {
                    val n = Noise.periodic(u * 6, v * 6, 6, 6, seed)
                    val m = Noise.periodic(u * 6 + 0.5f, v * 6 + 0.5f, 6, 6, seed + 1)
                    Noise.smoothstep(0.02f, 0.0f, abs(n - m)) * 0.9f + 0.1f * n
                }
            }
            val color = if (kind == BallPattern.PRISM) {
                hsv(((u + v) * 360f * 2f) % 360f, 0.75f, 1f)
            } else accent
            val alpha = (a.coerceIn(0f, 1f) * 255).toInt()
            px[y * size + x] = (alpha shl 24) or (color and 0xFFFFFF)
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    fun hsv(h: Float, s: Float, v: Float): Int = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))

    fun length(x: Float, y: Float) = sqrt(x * x + y * y)
}
