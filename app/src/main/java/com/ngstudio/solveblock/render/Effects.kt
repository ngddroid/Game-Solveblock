package com.ngstudio.solveblock.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Draws one ball skin. Shaders are unit-sized and positioned with local matrices (no per-frame allocation). */
class BallPainter(val skin: BallSkin) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val m = Matrix()
    private val pattern: Bitmap? =
        if (skin.pattern == BallPattern.NONE) null else Textures.ballPattern(skin.pattern, skin.base, skin.accent, 128, skin.id.hashCode())
    private val patternShader = pattern?.let { BitmapShader(it, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }

    private val shadow = RadialGradient(0f, 0f, 1f, intArrayOf(0x80000000.toInt(), 0x30000000, 0x00000000), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    private val body: Shader = when (skin.finish) {
        BallFinish.METAL -> LinearGradient(0f, -1f, 0f, 1f,
            intArrayOf(skin.light, Textures.lerp(skin.light, skin.base, 0.55f), skin.base, Textures.scale(skin.dark, 0.9f), skin.dark, Textures.lerp(skin.dark, skin.base, 0.6f)),
            floatArrayOf(0f, 0.3f, 0.47f, 0.5f, 0.75f, 1f), Shader.TileMode.CLAMP)
        else -> RadialGradient(-0.35f, -0.4f, 1.45f, intArrayOf(skin.light, skin.base, skin.dark), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }
    private val shade = RadialGradient(-0.22f, -0.28f, 1.32f,
        intArrayOf(0x00000000, 0x00000000, withAlpha(skin.dark, if (skin.finish == BallFinish.GLOW) 0x70 else 0xA8)),
        floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    private val inner = RadialGradient(0.38f, 0.42f, 0.7f, intArrayOf(withAlpha(skin.light, 0x70), withAlpha(skin.light, 0)), null, Shader.TileMode.CLAMP)
    private val spec = RadialGradient(0f, 0f, 1f, intArrayOf(0xF0FFFFFF.toInt(), 0x60FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    private val glow = RadialGradient(0f, 0f, 1f, intArrayOf(withAlpha(skin.accent, 0x90), withAlpha(skin.accent, 0)), null, Shader.TileMode.CLAMP)

    private fun place(s: Shader, x: Float, y: Float, scale: Float) {
        m.reset(); m.setScale(scale, scale); m.postTranslate(x, y); s.setLocalMatrix(m)
    }

    /**
     * [rollX]/[rollY] are the distance rolled so far (px); the surface pattern slides with it so
     * the ball visibly rotates. [alpha] 0..1, [drawShadow] off while dropping into the hole.
     */
    fun draw(cv: Canvas, x: Float, y: Float, r: Float, rollX: Float, rollY: Float, alpha: Float = 1f, drawShadow: Boolean = true, time: Float = 0f) {
        val a = (alpha * 255).toInt().coerceIn(0, 255)
        paint.alpha = 255
        if (drawShadow) {
            place(shadow, x + r * 0.22f, y + r * 0.38f, r * 1.15f)
            paint.shader = shadow; paint.alpha = a
            cv.save(); cv.scale(1f, 0.72f, x + r * 0.22f, y + r * 0.38f)
            cv.drawCircle(x + r * 0.22f, y + r * 0.38f, r * 1.15f, paint)
            cv.restore()
        }
        if (skin.finish == BallFinish.GLOW) {
            val pulse = 1.55f + 0.12f * sin(time * 4f)
            place(glow, x, y, r * pulse)
            paint.shader = glow; paint.alpha = (a * 0.9f).toInt()
            cv.drawCircle(x, y, r * pulse, paint)
        }
        place(body, x, y, r)
        paint.shader = body; paint.alpha = a
        cv.drawCircle(x, y, r, paint)
        if (patternShader != null) {
            m.reset()
            val s = (r * 2.3f) / 128f
            m.setScale(s, s)
            m.postTranslate(x + rollX % (r * 2.3f), y + rollY % (r * 2.3f))
            patternShader.setLocalMatrix(m)
            paint.shader = patternShader
            paint.alpha = when (skin.finish) {
                BallFinish.GLASS -> (a * 0.78f).toInt()
                BallFinish.GLOW -> a
                else -> (a * 0.92f).toInt()
            }
            cv.drawCircle(x, y, r * 0.97f, paint)
        }
        place(shade, x, y, r)
        paint.shader = shade; paint.alpha = a
        cv.drawCircle(x, y, r, paint)
        if (skin.finish == BallFinish.GLASS) {
            place(inner, x, y, r)
            paint.shader = inner
            cv.drawCircle(x, y, r, paint)
        }
        // Soft specular, then a tiny sharp glint.
        cv.save()
        cv.translate(x - r * 0.36f, y - r * 0.42f)
        cv.rotate(-35f)
        cv.scale(1.25f, 0.78f)
        place(spec, 0f, 0f, r * 0.36f)
        paint.shader = spec
        paint.alpha = if (skin.finish == BallFinish.SOLID) (a * 0.7f).toInt() else a
        cv.drawCircle(0f, 0f, r * 0.36f, paint)
        cv.restore()
        paint.shader = null
        paint.color = 0xFFFFFFFF.toInt(); paint.alpha = (a * 0.95f).toInt()
        cv.drawCircle(x - r * 0.42f, y - r * 0.46f, r * 0.085f, paint)
        // Thin rim light on the shadow side.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.06f
        paint.color = withAlpha(skin.light, (a * 0.35f).toInt())
        cv.drawArc(RectF(x - r * 0.93f, y - r * 0.93f, x + r * 0.93f, y + r * 0.93f), 20f, 80f, false, paint)
        paint.style = Paint.Style.FILL
    }
}

/** Lightweight particle pool (struct-of-arrays, no allocation per frame). */
class Particles(private val cap: Int = 600) {
    enum class Kind { DUST, SPARK, CONFETTI, BUBBLE, FIRE, GLITTER, RING }

    private val x = FloatArray(cap); private val y = FloatArray(cap)
    private val vx = FloatArray(cap); private val vy = FloatArray(cap)
    private val life = FloatArray(cap); private val max = FloatArray(cap)
    private val size = FloatArray(cap); private val rot = FloatArray(cap); private val spin = FloatArray(cap)
    private val color = IntArray(cap); private val kind = IntArray(cap)
    var count = 0; private set
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val star = Path().apply {
        moveTo(0f, -1f); quadTo(0.12f, -0.12f, 1f, 0f); quadTo(0.12f, 0.12f, 0f, 1f)
        quadTo(-0.12f, 0.12f, -1f, 0f); quadTo(-0.12f, -0.12f, 0f, -1f); close()
    }
    private val rect = RectF()
    var gravity = 900f

    fun emit(k: Kind, px: Float, py: Float, pvx: Float, pvy: Float, lifeS: Float, sz: Float, col: Int, sp: Float = 0f) {
        if (count >= cap) return
        val i = count++
        x[i] = px; y[i] = py; vx[i] = pvx; vy[i] = pvy; life[i] = lifeS; max[i] = lifeS
        size[i] = sz; color[i] = col; kind[i] = k.ordinal; rot[i] = Random.nextFloat() * 360f; spin[i] = sp
    }

    fun burst(k: Kind, px: Float, py: Float, n: Int, speed: Float, lifeS: Float, sz: Float, colors: IntArray) {
        repeat(n) {
            val a = Random.nextFloat() * 2f * PI.toFloat()
            val s = speed * (0.35f + Random.nextFloat() * 0.65f)
            emit(k, px, py, cos(a) * s, sin(a) * s, lifeS * (0.6f + Random.nextFloat() * 0.6f), sz * (0.6f + Random.nextFloat() * 0.7f),
                colors[Random.nextInt(colors.size)], (Random.nextFloat() - 0.5f) * 720f)
        }
    }

    fun clear() { count = 0 }

    fun update(dt: Float) {
        var i = 0
        while (i < count) {
            life[i] -= dt
            if (life[i] <= 0f) {
                val last = --count
                x[i] = x[last]; y[i] = y[last]; vx[i] = vx[last]; vy[i] = vy[last]; life[i] = life[last]; max[i] = max[last]
                size[i] = size[last]; color[i] = color[last]; kind[i] = kind[last]; rot[i] = rot[last]; spin[i] = spin[last]
                continue
            }
            when (kind[i]) {
                Kind.DUST.ordinal -> { vy[i] += gravity * 0.5f * dt; vx[i] *= 0.96f }
                Kind.CONFETTI.ordinal -> { vy[i] += gravity * 0.55f * dt; vx[i] *= 0.985f; vy[i] *= 0.985f; vx[i] += sin(life[i] * 9f + i) * 30f * dt }
                Kind.BUBBLE.ordinal -> { vy[i] -= 60f * dt; vx[i] += sin(life[i] * 6f + i) * 40f * dt }
                Kind.FIRE.ordinal -> { vy[i] -= 120f * dt; vx[i] *= 0.95f }
                Kind.SPARK.ordinal, Kind.GLITTER.ordinal -> { vx[i] *= 0.92f; vy[i] *= 0.92f }
            }
            x[i] += vx[i] * dt; y[i] += vy[i] * dt
            rot[i] += spin[i] * dt
            i++
        }
    }

    fun draw(cv: Canvas) {
        for (i in 0 until count) {
            val t = life[i] / max[i]
            val c = color[i]
            paint.xfermode = null
            paint.style = Paint.Style.FILL
            when (kind[i]) {
                Kind.DUST.ordinal -> {
                    paint.color = withAlpha(c, (200 * t).toInt())
                    cv.drawCircle(x[i], y[i], size[i] * (0.6f + 0.4f * t), paint)
                }
                Kind.SPARK.ordinal -> {
                    paint.xfermode = add
                    paint.color = withAlpha(c, (255 * t).toInt())
                    val s = size[i] * (0.4f + 0.6f * sin(t * PI.toFloat()))
                    cv.save(); cv.translate(x[i], y[i]); cv.rotate(rot[i] * 0.2f); cv.scale(s, s); cv.drawPath(star, paint); cv.restore()
                }
                Kind.GLITTER.ordinal -> {
                    paint.xfermode = add
                    val tw = 0.5f + 0.5f * sin(rot[i] * 0.05f)
                    paint.color = withAlpha(c, (255 * t * tw).toInt())
                    val s = size[i]
                    cv.save(); cv.translate(x[i], y[i]); cv.scale(s, s); cv.drawPath(star, paint); cv.restore()
                }
                Kind.CONFETTI.ordinal -> {
                    paint.color = withAlpha(c, (255 * minOf(1f, t * 3f)).toInt())
                    val w = size[i]
                    val h = size[i] * 0.55f * (0.3f + 0.7f * kotlin.math.abs(sin(rot[i] * 0.03f)))
                    cv.save(); cv.translate(x[i], y[i]); cv.rotate(rot[i])
                    rect.set(-w / 2, -h / 2, w / 2, h / 2); cv.drawRect(rect, paint); cv.restore()
                }
                Kind.BUBBLE.ordinal -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = size[i] * 0.18f
                    paint.color = withAlpha(c, (200 * t).toInt())
                    cv.drawCircle(x[i], y[i], size[i], paint)
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), (160 * t).toInt())
                    cv.drawCircle(x[i] - size[i] * 0.35f, y[i] - size[i] * 0.35f, size[i] * 0.2f, paint)
                }
                Kind.FIRE.ordinal -> {
                    paint.xfermode = add
                    val col = Textures.lerp(0xFFFFE08A.toInt(), c, 1f - t)
                    paint.color = withAlpha(col, (220 * t).toInt())
                    cv.drawCircle(x[i], y[i], size[i] * (0.4f + 0.6f * t), paint)
                }
                Kind.RING.ordinal -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = size[i] * 0.12f * t + 1f
                    paint.color = withAlpha(c, (230 * t).toInt())
                    cv.drawCircle(x[i], y[i], size[i] * (1.6f - t), paint)
                }
            }
        }
        paint.xfermode = null
        paint.style = Paint.Style.FILL
    }
}

/** Slow ambient particles over a themed background (dust motes, snow, fireflies...). */
class AmbientLayer(private val kind: Ambient, private val glow: Int, seed: Int = 1) {
    private val n = when (kind) {
        Ambient.STARS -> 70
        Ambient.SNOW -> 55
        Ambient.CLOUDS -> 30
        else -> 34
    }
    private val rnd = Random(seed)
    private val px = FloatArray(n) { rnd.nextFloat() }
    private val py = FloatArray(n) { rnd.nextFloat() }
    private val sz = FloatArray(n) { 0.4f + rnd.nextFloat() }
    private val ph = FloatArray(n) { rnd.nextFloat() * 6.28f }
    private val sp = FloatArray(n) { 0.5f + rnd.nextFloat() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private var t = 0f

    fun update(dt: Float) {
        t += dt
        for (i in 0 until n) {
            when (kind) {
                Ambient.DUST, Ambient.POLLEN -> { py[i] -= 0.008f * sp[i] * dt; px[i] += 0.004f * sin(t * 0.5f + ph[i]) * dt }
                Ambient.SNOW -> { py[i] += 0.05f * sp[i] * dt; px[i] += 0.01f * sin(t + ph[i]) * dt }
                Ambient.BUBBLES -> { py[i] -= 0.035f * sp[i] * dt; px[i] += 0.008f * sin(t * 1.5f + ph[i]) * dt }
                Ambient.NEON -> { py[i] -= 0.02f * sp[i] * dt }
                Ambient.FIREFLIES -> { px[i] += 0.02f * sin(t * 0.7f * sp[i] + ph[i]) * dt; py[i] += 0.02f * cos(t * 0.6f * sp[i] + ph[i]) * dt }
                Ambient.STARS -> {}
                Ambient.CLOUDS -> if (i < 7) px[i] += 0.006f * sp[i] * dt else py[i] -= 0.006f * sp[i] * dt
                Ambient.EMBERS -> { py[i] -= 0.06f * sp[i] * dt; px[i] += 0.015f * sin(t * 2f + ph[i]) * dt }
            }
            if (py[i] < -0.05f) py[i] = 1.05f
            if (py[i] > 1.05f) py[i] = -0.05f
            if (px[i] < -0.05f) px[i] = 1.05f
            if (px[i] > 1.05f) px[i] = -0.05f
        }
    }

    fun draw(cv: Canvas, w: Float, h: Float) {
        val unit = w / 400f
        for (i in 0 until n) {
            val x = px[i] * w
            val y = py[i] * h
            val tw = 0.5f + 0.5f * sin(t * 1.7f * sp[i] + ph[i])
            paint.xfermode = null
            when (kind) {
                Ambient.DUST -> { paint.xfermode = add; paint.color = withAlpha(glow, (40 + 60 * tw).toInt()); cv.drawCircle(x, y, unit * (0.9f + sz[i]), paint) }
                Ambient.POLLEN -> { paint.color = withAlpha(0xFFFFFFFF.toInt(), (70 + 80 * tw).toInt()); cv.drawCircle(x, y, unit * (1f + sz[i]), paint) }
                Ambient.SNOW -> { paint.color = withAlpha(0xFFFFFFFF.toInt(), (120 + 100 * tw).toInt()); cv.drawCircle(x, y, unit * (1.2f + sz[i] * 1.6f), paint) }
                Ambient.BUBBLES -> {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = unit * 0.8f
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), (60 + 60 * tw).toInt())
                    cv.drawCircle(x, y, unit * (3f + sz[i] * 5f), paint)
                    paint.style = Paint.Style.FILL
                }
                Ambient.NEON -> {
                    paint.xfermode = add
                    paint.color = withAlpha(if (i % 2 == 0) glow else 0xFF00E5FF.toInt(), (40 + 80 * tw).toInt())
                    val s = unit * (2f + sz[i] * 3f)
                    cv.drawRect(x - s, y - s, x + s, y + s, paint)
                }
                Ambient.FIREFLIES -> {
                    paint.xfermode = add
                    paint.color = withAlpha(glow, (30 + 200 * tw * tw).toInt())
                    cv.drawCircle(x, y, unit * (1.4f + sz[i]), paint)
                    paint.color = withAlpha(glow, (20 * tw).toInt())
                    cv.drawCircle(x, y, unit * (6f + sz[i] * 3f), paint)
                }
                Ambient.STARS -> {
                    paint.xfermode = add
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), (60 + 190 * tw * tw).toInt())
                    cv.drawCircle(x, y, unit * (0.5f + sz[i] * 0.9f), paint)
                }
                Ambient.CLOUDS -> {
                    if (i < 7) {
                        // Soft cumulus puffs drifting sideways.
                        val r = w * (0.07f + sz[i] * 0.06f)
                        paint.color = withAlpha(0xFFFFFFFF.toInt(), 26)
                        cv.drawCircle(x, y, r, paint)
                        cv.drawCircle(x + r * 0.9f, y + r * 0.15f, r * 0.8f, paint)
                        cv.drawCircle(x - r * 0.9f, y + r * 0.2f, r * 0.7f, paint)
                        cv.drawCircle(x + r * 0.2f, y - r * 0.45f, r * 0.7f, paint)
                    } else {
                        paint.xfermode = add
                        val k = tw * tw
                        paint.color = withAlpha(0xFFFFFFFF.toInt(), (40 + 200 * k).toInt())
                        val s = unit * (1.2f + sz[i] * 2.4f) * (0.5f + k)
                        cv.drawRect(x - s * 0.18f, y - s, x + s * 0.18f, y + s, paint)
                        cv.drawRect(x - s, y - s * 0.18f, x + s, y + s * 0.18f, paint)
                    }
                }
                Ambient.EMBERS -> {
                    paint.xfermode = add
                    paint.color = withAlpha(0xFFFF8A2A.toInt(), (80 + 150 * tw).toInt())
                    cv.drawCircle(x, y, unit * (0.8f + sz[i] * 1.2f), paint)
                }
            }
        }
        paint.xfermode = null
    }
}
