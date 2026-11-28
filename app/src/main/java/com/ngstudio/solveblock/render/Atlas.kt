package com.ngstudio.solveblock.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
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
import com.ngstudio.solveblock.engine.Dir
import com.ngstudio.solveblock.engine.Tile
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/** Shared, lazily baked textures for one theme. */
class ThemeTextures(val theme: BoardTheme) {
    private val size = 512
    val tile: Bitmap by lazy { Textures.bake(theme.tile, size, size, 11) }
    val stone: Bitmap by lazy { Textures.bake(theme.stone, size, size, 23) }
    val ice: Bitmap by lazy { Textures.bake(theme.ice, size, size, 37) }
    val frame: Bitmap by lazy { Textures.bake(theme.frame, size, size, 51) }
    val well: Bitmap by lazy { Textures.bake(theme.well, size, size, 67) }
}

fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

/**
 * Pre-rendered tile images for one theme at one cell size (pixels). Each image is the full cell,
 * so the board just blits them. Keys come from [keyOf].
 *
 * Look: raised blocks with a lit chamfer and glossy sheen; grooves are half-pipe channels with a
 * shaded cross-section and polished brass lips. Wood tiles move; metal/stone tiles are fixed.
 */
class TileAtlas(val theme: BoardTheme, val cell: Int, private val tex: ThemeTextures) {
    private val images = ConcurrentHashMap<Int, Bitmap>()
    private val C = cell.toFloat()
    private val half = C / 2f
    private val inset = C * 0.035f
    private val radius = C * 0.15f
    private val bevel = C * 0.06f
    private val grooveW = C * 0.34f
    private val rim = C * 0.045f
    private val ext = C * 0.1f

    /** Soft drop shadow for a tile, [shadowPad] px larger on every side. */
    val shadowPad = (C * 0.12f).toInt()
    val shadow: Bitmap by lazy { bakeShadow() }

    companion object {
        const val VARIANTS = 4
        private const val F_FIXED = 1 shl 5
        private const val F_GLIDE = 1 shl 6
        private const val F_ROT_BASE = 1 shl 13
        private const val F_ROT_DISK = 1 shl 14

        /** Image key for a tile value; [variant] picks one of several grain offsets for wood. */
        fun keyOf(t: Int, variant: Int): Int {
            val kind = Tile.kind(t)
            if (Tile.isRotator(t)) return F_ROT_BASE
            var k = kind
            if (Tile.isFixed(t)) k = k or F_FIXED
            if (Tile.isGlide(t)) k = k or F_GLIDE
            if (kind == Tile.START || kind == Tile.GOAL || kind == Tile.ONEWAY) k = k or (Tile.dir(t) shl 7)
            if (kind == Tile.PORTAL) k = k or (Tile.pair(t) shl 11)
            val v = if (Tile.isFixed(t)) variant % 2 else if (Tile.isGlide(t)) 0 else variant % VARIANTS
            return k or (v shl 9)
        }

        /** Disk image for a rotator: grooves are baked in a base orientation and rotated when drawn. */
        fun diskKeyOf(t: Int): Int = F_ROT_DISK or (if (Tile.isCurveKind(Tile.kind(t))) Tile.NE else Tile.H)

        /** Rotation (degrees) to draw the disk at, for the rotator's current groove. */
        fun diskAngle(t: Int): Float = when (Tile.kind(t)) {
            Tile.H, Tile.NE -> 0f
            Tile.V, Tile.ES -> 90f
            Tile.SW -> 180f
            Tile.WN -> 270f
            else -> 0f
        }
    }

    fun get(key: Int): Bitmap = images.getOrPut(key) { bake(key) }

    fun prepare(cells: IntArray, ids: IntArray) {
        for (i in cells.indices) {
            val t = cells[i]
            if (Tile.kind(t) == Tile.EMPTY) continue
            get(keyOf(t, variantOf(ids[i], i)))
            if (Tile.isRotator(t)) get(diskKeyOf(t))
        }
        shadow
    }

    fun variantOf(id: Int, cellIndex: Int) = ((if (id >= 0) id else cellIndex) * 7 + 3) % VARIANTS

    // ------------------------------------------------------------------ baking

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private fun newCanvas(): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(cell, cell, Bitmap.Config.ARGB_8888)
        return b to Canvas(b)
    }

    private fun bake(key: Int): Bitmap = synchronized(this) {
        if (key and F_ROT_DISK != 0) return bakeDisk(key and 0x1F)
        if (key and F_ROT_BASE != 0) return bakeRotatorBase()
        val kind = key and 0x1F
        val fixed = key and F_FIXED != 0
        val glide = key and F_GLIDE != 0
        val dir = (key shr 7) and 3
        val variant = (key shr 9) and 3
        val pair = (key shr 11) and 3
        val (bmp, cv) = newCanvas()
        val face = RectF(inset, inset, C - inset, C - inset)
        val facePath = Path().apply { addRoundRect(face, radius, radius, Path.Direction.CW) }
        val metalTile = fixed || kind == Tile.START || kind == Tile.GOAL || kind == Tile.PORTAL || kind == Tile.ONEWAY
        val texture = when {
            glide -> tex.ice
            metalTile -> tex.stone
            else -> tex.tile
        }
        drawBlock(cv, facePath, face, texture, variant, glide, metalTile)
        cv.save()
        cv.clipPath(facePath)
        when (kind) {
            Tile.BLOCK -> if (metalTile) drawPlate(cv, texture) else drawWoodEmblem(cv)
            Tile.H, Tile.V, Tile.NE, Tile.ES, Tile.SW, Tile.WN, Tile.CROSS ->
                drawGroove(cv, segmentsOf(kind), if (metalTile) Channel.CHROME else if (glide) Channel.ICE else Channel.WOOD, texture)
            Tile.START -> drawLauncher(cv, dir)
            Tile.GOAL -> drawGoal(cv, dir)
            Tile.PORTAL -> drawPortal(cv, if (pair % 2 == 0) theme.portalA else theme.portalB)
            Tile.ONEWAY -> drawOneWay(cv, dir)
        }
        if (glide) drawIceSheen(cv, face)
        cv.restore()
        drawEdge(cv, face)
        if (metalTile && kind != Tile.START && kind != Tile.GOAL) drawRivets(cv)
        return bmp
    }

    private fun shaderFor(texture: Bitmap, variant: Int): BitmapShader {
        val s = BitmapShader(texture, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
        val rnd = Random(variant * 977 + 13)
        val maxOff = (texture.width - C).coerceAtLeast(1f)
        val m = Matrix()
        if (variant % 2 == 1) m.postRotate(180f, half, half)
        m.postTranslate(-rnd.nextFloat() * maxOff, -rnd.nextFloat() * maxOff)
        s.setLocalMatrix(m)
        return s
    }

    /** Raised block: textured face, glossy sheen, then a lit chamfer all round. */
    private fun drawBlock(cv: Canvas, path: Path, face: RectF, texture: Bitmap, variant: Int, glide: Boolean, metal: Boolean) {
        fill.reset(); fill.isAntiAlias = true; fill.isFilterBitmap = true
        fill.shader = shaderFor(texture, variant)
        cv.drawPath(path, fill)
        // Glossy lacquer: bright top, soft bottom shade.
        fill.shader = LinearGradient(
            0f, face.top, 0f, face.bottom,
            intArrayOf(if (metal) 0x48FFFFFF else 0x40FFFFFF, 0x14FFFFFF, 0x00FFFFFF, 0x10000000, 0x38000000),
            floatArrayOf(0f, 0.22f, 0.5f, 0.75f, 1f), Shader.TileMode.CLAMP,
        )
        cv.drawPath(path, fill)
        if (glide || metal) {
            // Diagonal reflection band.
            fill.shader = LinearGradient(face.left, face.top, face.right, face.bottom,
                intArrayOf(0x00FFFFFF, if (metal) 0x22FFFFFF else 0x40FFFFFF, 0x00FFFFFF), floatArrayOf(0.25f, 0.38f, 0.5f), Shader.TileMode.CLAMP)
            cv.drawPath(path, fill)
        }
        fill.shader = null
        // Chamfer: a band just inside the edge, lit top-left and shaded bottom-right.
        cv.save()
        cv.clipPath(path)
        stroke.reset(); stroke.isAntiAlias = true; stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = bevel * 2f
        stroke.shader = LinearGradient(
            face.left, face.top, face.right, face.bottom,
            intArrayOf(0xA6FFFFFF.toInt(), 0x40FFFFFF, 0x08FFFFFF, 0x10000000, 0x50000000, 0x8C000000.toInt()),
            floatArrayOf(0f, 0.25f, 0.45f, 0.55f, 0.75f, 1f), Shader.TileMode.CLAMP,
        )
        cv.drawRoundRect(face, radius, radius, stroke)
        stroke.shader = null
        // Crisp inner crease where chamfer meets the face.
        val inner = RectF(face.left + bevel, face.top + bevel, face.right - bevel, face.bottom - bevel)
        stroke.strokeWidth = C * 0.008f
        stroke.shader = LinearGradient(inner.left, inner.top, inner.right, inner.bottom, intArrayOf(0x33000000, 0x40FFFFFF), null, Shader.TileMode.CLAMP)
        cv.drawRoundRect(inner, radius * 0.6f, radius * 0.6f, stroke)
        stroke.shader = null
        cv.restore()
    }

    private fun drawEdge(cv: Canvas, face: RectF) {
        stroke.reset(); stroke.isAntiAlias = true; stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = C * 0.016f
        stroke.color = 0xA0000000.toInt()
        cv.drawRoundRect(face, radius, radius, stroke)
        // Hairline highlight on the top lip.
        val hl = RectF(face.left + C * 0.012f, face.top + C * 0.012f, face.right - C * 0.012f, face.bottom - C * 0.012f)
        stroke.strokeWidth = C * 0.01f
        stroke.shader = LinearGradient(0f, hl.top, 0f, hl.bottom, intArrayOf(0xB0FFFFFF.toInt(), 0x00FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        cv.drawRoundRect(hl, radius * 0.9f, radius * 0.9f, stroke)
        stroke.shader = null
    }

    private fun drawRivets(cv: Canvas) {
        val off = inset + C * 0.115f
        val rr = C * 0.038f
        for ((x, y) in listOf(off to off, C - off to off, off to C - off, C - off to C - off)) {
            fill.reset(); fill.isAntiAlias = true
            fill.color = 0x66000000
            cv.drawCircle(x + rr * 0.2f, y + rr * 0.4f, rr * 1.1f, fill)
            fill.shader = RadialGradient(
                x - rr * 0.4f, y - rr * 0.45f, rr * 1.5f,
                intArrayOf(0xFFFFFFFF.toInt(), theme.metalLight, theme.metalMid, theme.metalDark), floatArrayOf(0f, 0.2f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            cv.drawCircle(x, y, rr, fill)
            fill.shader = null
        }
    }

    private fun drawWoodEmblem(cv: Canvas) {
        // A carved rounded-square ring: tells the eye "a wooden block you can push".
        val p = C * 0.27f
        val r = RectF(p, p, C - p, C - p)
        stroke.reset(); stroke.isAntiAlias = true; stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = C * 0.035f
        stroke.color = 0x40FFFFFF
        cv.drawRoundRect(RectF(r.left + C * 0.012f, r.top + C * 0.016f, r.right + C * 0.012f, r.bottom + C * 0.016f), C * 0.07f, C * 0.07f, stroke)
        stroke.color = 0x59000000
        cv.drawRoundRect(r, C * 0.07f, C * 0.07f, stroke)
        fill.reset(); fill.isAntiAlias = true
        fill.color = 0x40000000
        cv.drawCircle(half, half, C * 0.04f, fill)
        fill.color = 0x30FFFFFF
        cv.drawCircle(half + C * 0.008f, half + C * 0.012f, C * 0.03f, fill)
    }

    /** Fixed blank block: a crisp raised centre plate. */
    private fun drawPlate(cv: Canvas, texture: Bitmap) {
        val p = C * 0.26f
        val plate = RectF(p, p, C - p, C - p)
        val pr = C * 0.07f
        fill.reset(); fill.isAntiAlias = true
        fill.color = 0x66000000
        fill.maskFilter = BlurMaskFilter(C * 0.025f, BlurMaskFilter.Blur.NORMAL)
        cv.drawRoundRect(RectF(plate.left + C * 0.01f, plate.top + C * 0.025f, plate.right + C * 0.01f, plate.bottom + C * 0.025f), pr, pr, fill)
        fill.maskFilter = null
        fill.shader = shaderFor(texture, 3)
        cv.drawRoundRect(plate, pr, pr, fill)
        fill.shader = LinearGradient(0f, plate.top, 0f, plate.bottom, intArrayOf(0x50FFFFFF, 0x00FFFFFF, 0x30000000), null, Shader.TileMode.CLAMP)
        cv.drawRoundRect(plate, pr, pr, fill)
        fill.shader = null
        stroke.reset(); stroke.isAntiAlias = true; stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = C * 0.022f
        stroke.shader = LinearGradient(plate.left, plate.top, plate.right, plate.bottom, intArrayOf(0xB0FFFFFF.toInt(), 0x10FFFFFF, 0x80000000.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        cv.drawRoundRect(RectF(plate.left + C * 0.011f, plate.top + C * 0.011f, plate.right - C * 0.011f, plate.bottom - C * 0.011f), pr, pr, stroke)
        stroke.shader = null
        stroke.strokeWidth = C * 0.01f
        stroke.color = 0x80000000.toInt()
        cv.drawRoundRect(plate, pr, pr, stroke)
    }

    // ------------------------------------------------------------------ grooves

    private enum class Channel { WOOD, CHROME, ICE }

    /** One groove segment: a straight run or a quarter arc around a corner (radius = half a cell). */
    private sealed class Seg {
        class Line(val x0: Float, val y0: Float, val x1: Float, val y1: Float) : Seg() {
            val horizontal get() = y0 == y1
        }
        class Arc(val cx: Float, val cy: Float, val start: Float) : Seg()
    }

    private fun sidePoint(side: Int, outward: Float): Pair<Float, Float> = when (side) {
        Dir.N -> half to -outward
        Dir.E -> C + outward to half
        Dir.S -> half to C + outward
        else -> -outward to half
    }

    private fun segmentsOf(kind: Int): List<Seg> = when (kind) {
        Tile.H -> listOf(Seg.Line(-ext, half, C + ext, half))
        Tile.V -> listOf(Seg.Line(half, -ext, half, C + ext))
        Tile.CROSS -> listOf(Seg.Line(half, -ext, half, C + ext), Seg.Line(-ext, half, C + ext, half))
        Tile.NE -> listOf(Seg.Arc(C, 0f, 180f))
        Tile.ES -> listOf(Seg.Arc(C, C, 270f))
        Tile.SW -> listOf(Seg.Arc(0f, C, 0f))
        Tile.WN -> listOf(Seg.Arc(0f, 0f, 90f))
        else -> emptyList()
    }

    private fun halfSegment(side: Int): Seg {
        val (x, y) = sidePoint(side, ext)
        // Start just past the centre so the channel end tucks under the launcher / hole.
        return if (side == Dir.N || side == Dir.S) Seg.Line(half, half, half, y) else Seg.Line(half, half, x, half)
    }

    private fun pathOf(seg: Seg): Path = Path().apply {
        when (seg) {
            is Seg.Line -> { moveTo(seg.x0, seg.y0); lineTo(seg.x1, seg.y1) }
            is Seg.Arc -> addArc(RectF(seg.cx - half, seg.cy - half, seg.cx + half, seg.cy + half), seg.start, -90f)
        }
    }

    /** Gradient across a segment's width ([colors] from one edge to the other). */
    private fun across(seg: Seg, width: Float, colors: IntArray, stops: FloatArray): Shader = when (seg) {
        is Seg.Line -> if (seg.horizontal) {
            LinearGradient(0f, seg.y0 - width / 2, 0f, seg.y0 + width / 2, colors, stops, Shader.TileMode.CLAMP)
        } else {
            LinearGradient(seg.x0 - width / 2, 0f, seg.x0 + width / 2, 0f, colors, stops, Shader.TileMode.CLAMP)
        }
        is Seg.Arc -> {
            val outer = half + width / 2
            val t0 = (half - width / 2) / outer
            val c2 = IntArray(colors.size + 1)
            val s2 = FloatArray(stops.size + 1)
            c2[0] = colors[0]; s2[0] = 0f
            for (i in colors.indices) { c2[i + 1] = colors[i]; s2[i + 1] = t0 + stops[i] * (1f - t0) }
            RadialGradient(seg.cx, seg.cy, outer, c2, s2, Shader.TileMode.CLAMP)
        }
    }

    private val multiply = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)

    private fun drawGroove(cv: Canvas, segs: List<Seg>, channel: Channel, texture: Bitmap) {
        val w = grooveW
        val lip = w + rim * 2
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT; strokeJoin = Paint.Join.ROUND
        }
        // Soft contact shadow and dark outline around the lips.
        p.strokeWidth = lip + C * 0.05f
        p.color = 0x40000000
        p.maskFilter = BlurMaskFilter(C * 0.02f, BlurMaskFilter.Blur.NORMAL)
        for (s in segs) cv.drawPath(pathOf(s), p)
        p.maskFilter = null
        p.strokeWidth = lip + C * 0.018f
        p.color = 0x9A000000.toInt()
        for (s in segs) cv.drawPath(pathOf(s), p)
        // Polished brass lips: bright on the upper lip, deeper on the lower one.
        // (Paint alpha multiplies shaders, so reset to opaque after the translucent outline pass.)
        p.color = 0xFFFFFFFF.toInt()
        p.strokeWidth = lip
        for (s in segs) {
            p.shader = across(s, lip,
                intArrayOf(0xFFFFFFFF.toInt(), theme.metalLight, theme.metalMid, theme.metalDark, theme.metalMid, theme.metalLight),
                floatArrayOf(0f, 0.04f, 0.1f, 0.5f, 0.92f, 1f))
            cv.drawPath(pathOf(s), p)
        }
        // The half-pipe channel.
        val profile: IntArray = when (channel) {
            Channel.WOOD -> if (theme.channelMid != 0) intArrayOf(
                theme.grooveShadow,
                Textures.scale(theme.channelDark, 0.8f),
                theme.channelDark,
                theme.channelLight,
                theme.channelMid,
                Textures.scale(theme.channelDark, 0.85f),
            ) else intArrayOf(
                theme.grooveShadow,
                Textures.scale(theme.tile.dark, 0.6f),
                Textures.scale(theme.tile.dark, 0.98f),
                Textures.scale(theme.tile.mid, 1.1f),
                Textures.scale(theme.tile.mid, 0.92f),
                Textures.scale(theme.tile.dark, 0.72f),
            )
            Channel.CHROME -> if (theme.fixedMid != 0) intArrayOf(
                Textures.scale(theme.fixedDark, 0.45f), theme.fixedDark, theme.fixedMid, theme.fixedLight, theme.fixedMid, Textures.scale(theme.fixedDark, 0.8f),
            ) else intArrayOf(0xFF14171B.toInt(), 0xFF3A414A.toInt(), 0xFF7A8590.toInt(), 0xFFEFF4F8.toInt(), 0xFF9AA4AE.toInt(), 0xFF3B424C.toInt())
            Channel.ICE -> intArrayOf(
                Textures.scale(theme.ice.dark, 0.45f), theme.ice.dark, theme.ice.mid, 0xFFFFFFFF.toInt(), theme.ice.light, Textures.scale(theme.ice.dark, 0.7f),
            )
        }
        val stops = floatArrayOf(0f, 0.13f, 0.42f, 0.7f, 0.86f, 1f)
        p.strokeWidth = w
        for (s in segs) {
            p.shader = across(s, w, profile, stops)
            cv.drawPath(pathOf(s), p)
        }
        if (channel == Channel.WOOD && (theme.tile.material == Material.WOOD || theme.tile.material == Material.WOOD_SOFT)) {
            // Keep the wood grain running through the carving.
            p.shader = BitmapShader(texture, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
            p.xfermode = multiply
            p.alpha = 150
            for (s in segs) cv.drawPath(pathOf(s), p)
            p.xfermode = null
            p.alpha = 255
        }
        // A thin specular line on the lit wall.
        p.shader = null
        p.strokeWidth = C * 0.016f
        p.color = if (channel == Channel.WOOD) 0x50FFF2D8 else 0x99FFFFFF.toInt()
        p.maskFilter = BlurMaskFilter(C * 0.006f, BlurMaskFilter.Blur.NORMAL)
        for (s in segs) {
            when (s) {
                is Seg.Line -> {
                    val o = w * 0.2f
                    if (s.horizontal) cv.drawLine(s.x0, s.y0 + o, s.x1, s.y1 + o, p) else cv.drawLine(s.x0 + o, s.y0, s.x1 + o, s.y1, p)
                }
                is Seg.Arc -> {
                    val r = half + w * 0.2f
                    cv.drawArc(RectF(s.cx - r, s.cy - r, s.cx + r, s.cy + r), s.start, -90f, false, p)
                }
            }
        }
        p.maskFilter = null
    }

    // ------------------------------------------------------------------ special tiles

    private fun rotated(cv: Canvas, degrees: Float, block: () -> Unit) {
        cv.save(); cv.rotate(degrees, half, half); block(); cv.restore()
    }

    private fun metalShader(x0: Float, y0: Float, x1: Float, y1: Float) =
        LinearGradient(x0, y0, x1, y1, intArrayOf(0xFFFFFFFF.toInt(), theme.metalLight, theme.metalMid, theme.metalDark), floatArrayOf(0f, 0.15f, 0.55f, 1f), Shader.TileMode.CLAMP)

    private fun drawLauncher(cv: Canvas, dir: Int) {
        drawGroove(cv, listOf(halfSegment(dir)), Channel.CHROME, tex.stone)
        rotated(cv, (dir - Dir.E) * 90f) {
            // Spring coils behind the ball.
            val back = inset + C * 0.1f
            stroke.reset(); stroke.isAntiAlias = true; stroke.style = Paint.Style.STROKE
            stroke.strokeCap = Paint.Cap.ROUND
            stroke.strokeWidth = C * 0.026f
            for (k in 0 until 4) {
                val x = back + C * 0.03f + k * (half - C * 0.22f - back) / 4
                val o = RectF(x - C * 0.022f, half - C * 0.1f, x + C * 0.022f, half + C * 0.1f)
                stroke.color = 0xFF000000.toInt() and 0x80FFFFFF.toInt()
                cv.drawOval(RectF(o.left + C * 0.006f, o.top + C * 0.01f, o.right + C * 0.006f, o.bottom + C * 0.01f), stroke)
                stroke.shader = metalShader(o.left, o.top, o.right, o.bottom)
                cv.drawOval(o, stroke)
                stroke.shader = null
            }
            // Plunger cap.
            fill.reset(); fill.isAntiAlias = true
            fill.shader = LinearGradient(0f, half - C * 0.13f, 0f, half + C * 0.13f,
                intArrayOf(0xFFFFFFFF.toInt(), theme.metalLight, theme.metalMid, theme.metalDark), floatArrayOf(0f, 0.2f, 0.55f, 1f), Shader.TileMode.CLAMP)
            cv.drawRoundRect(RectF(half - C * 0.21f, half - C * 0.13f, half - C * 0.13f, half + C * 0.13f), C * 0.03f, C * 0.03f, fill)
            fill.shader = null
            // Socket where the ball rests.
            fill.shader = RadialGradient(half, half, C * 0.2f, intArrayOf(0xE0000000.toInt(), 0x80000000.toInt(), 0x00000000), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(half, half, C * 0.2f, fill)
            fill.shader = null
            // Brass ring mount, open toward the exit.
            stroke.strokeWidth = C * 0.075f
            stroke.color = 0x80000000.toInt()
            cv.drawArc(RectF(half - C * 0.235f, half - C * 0.225f, half + C * 0.235f, half + C * 0.245f), 45f, 270f, false, stroke)
            stroke.shader = metalShader(half - C * 0.3f, half - C * 0.3f, half + C * 0.3f, half + C * 0.3f)
            stroke.strokeWidth = C * 0.06f
            cv.drawArc(RectF(half - C * 0.235f, half - C * 0.235f, half + C * 0.235f, half + C * 0.235f), 45f, 270f, false, stroke)
            stroke.shader = null
        }
    }

    private fun drawGoal(cv: Canvas, dir: Int) {
        drawGroove(cv, listOf(halfSegment(dir)), Channel.CHROME, tex.stone)
        val r = C * 0.28f
        fill.reset(); fill.isAntiAlias = true
        fill.shader = RadialGradient(half, half, r * 1.4f, intArrayOf(withAlpha(theme.goal, 0x70), withAlpha(theme.goal, 0)), null, Shader.TileMode.CLAMP)
        cv.drawCircle(half, half, r * 1.4f, fill)
        // Deep well: dark core, glowing walls.
        fill.shader = RadialGradient(half, half + r * 0.08f, r,
            intArrayOf(0xFF000000.toInt(), 0xFF020403.toInt(), theme.goalDark, theme.goal, Textures.lerp(theme.goal, 0xFFFFFFFF.toInt(), 0.35f)),
            floatArrayOf(0f, 0.4f, 0.72f, 0.92f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(half, half, r, fill)
        fill.shader = LinearGradient(0f, half - r, 0f, half + r, intArrayOf(0xC0000000.toInt(), 0x00000000), floatArrayOf(0f, 0.55f), Shader.TileMode.CLAMP)
        cv.drawCircle(half, half, r * 0.97f, fill)
        fill.shader = null
        // Two thin concentric depth rings.
        stroke.reset(); stroke.isAntiAlias = true; stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = C * 0.008f
        stroke.color = withAlpha(theme.goal, 0x80)
        cv.drawCircle(half, half + r * 0.06f, r * 0.62f, stroke)
        stroke.color = withAlpha(theme.goal, 0x40)
        cv.drawCircle(half, half + r * 0.1f, r * 0.38f, stroke)
        // Polished rim.
        stroke.strokeWidth = C * 0.05f
        stroke.color = 0x90000000.toInt()
        cv.drawCircle(half + C * 0.006f, half + C * 0.012f, r + C * 0.025f, stroke)
        stroke.shader = metalShader(half - r, half - r, half + r, half + r)
        cv.drawCircle(half, half, r + C * 0.022f, stroke)
        stroke.shader = null
    }

    private fun drawPortal(cv: Canvas, color: Int) {
        val r = C * 0.31f
        fill.reset(); fill.isAntiAlias = true
        fill.shader = RadialGradient(half, half, r, intArrayOf(0xFF05020A.toInt(), Textures.scale(color, 0.35f), color, Textures.lerp(color, 0xFFFFFFFF.toInt(), 0.4f)), floatArrayOf(0f, 0.6f, 0.9f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(half, half, r, fill)
        fill.shader = null
        stroke.reset(); stroke.isAntiAlias = true; stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = C * 0.05f
        stroke.color = 0x90000000.toInt()
        cv.drawCircle(half + C * 0.006f, half + C * 0.012f, r + C * 0.025f, stroke)
        stroke.shader = metalShader(half - r, half - r, half + r, half + r)
        cv.drawCircle(half, half, r + C * 0.022f, stroke)
        stroke.shader = null
    }

    private fun drawOneWay(cv: Canvas, dir: Int) {
        val axis = if (dir == Dir.E || dir == Dir.W) Tile.H else Tile.V
        drawGroove(cv, segmentsOf(axis), Channel.CHROME, tex.stone)
        rotated(cv, (dir - Dir.E) * 90f) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = C * 0.045f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            for (k in 0..1) {
                val x = half - C * 0.1f + k * C * 0.18f
                val path = Path().apply { moveTo(x - C * 0.05f, half - C * 0.085f); lineTo(x + C * 0.04f, half); lineTo(x - C * 0.05f, half + C * 0.085f) }
                p.color = 0x90000000.toInt()
                cv.save(); cv.translate(C * 0.008f, C * 0.012f); cv.drawPath(path, p); cv.restore()
                p.color = theme.glow
                cv.drawPath(path, p)
            }
        }
    }

    private fun drawIceSheen(cv: Canvas, face: RectF) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(face.left, face.top, face.right, face.bottom,
                intArrayOf(0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x35FFFFFF, 0x00FFFFFF),
                floatArrayOf(0.15f, 0.22f, 0.3f, 0.62f, 0.67f, 0.72f), Shader.TileMode.CLAMP)
        }
        cv.drawRect(face, p)
        val rnd = Random(5)
        p.shader = null
        p.color = 0xCCFFFFFF.toInt()
        repeat(10) { cv.drawCircle(face.left + rnd.nextFloat() * face.width(), face.top + rnd.nextFloat() * face.height(), C * 0.008f, p) }
    }

    private fun bakeRotatorBase(): Bitmap {
        val (bmp, cv) = newCanvas()
        val face = RectF(inset, inset, C - inset, C - inset)
        val facePath = Path().apply { addRoundRect(face, radius, radius, Path.Direction.CW) }
        drawBlock(cv, facePath, face, tex.stone, 1, false, true)
        val r = C * 0.445f
        fill.reset(); fill.isAntiAlias = true
        fill.shader = RadialGradient(half, half - C * 0.02f, r, intArrayOf(theme.grooveShadow, 0xFF000000.toInt()), floatArrayOf(0.7f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(half, half, r, fill)
        fill.shader = null
        drawEdge(cv, face)
        drawRivets(cv)
        return bmp
    }

    private fun bakeDisk(kind: Int): Bitmap {
        val (bmp, cv) = newCanvas()
        val r = C * 0.415f
        val circle = Path().apply { addCircle(half, half, r, Path.Direction.CW) }
        fill.reset(); fill.isAntiAlias = true; fill.isFilterBitmap = true
        fill.color = 0x70000000
        cv.drawCircle(half + C * 0.015f, half + C * 0.03f, r, fill)
        fill.shader = shaderFor(tex.tile, 2)
        cv.drawPath(circle, fill)
        fill.shader = RadialGradient(half - r * 0.3f, half - r * 0.35f, r * 1.6f, intArrayOf(0x40FFFFFF, 0x00000000, 0x48000000), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        cv.drawPath(circle, fill)
        fill.shader = null
        cv.save()
        cv.clipPath(circle)
        drawGroove(cv, segmentsOf(kind), Channel.WOOD, tex.tile)
        cv.restore()
        stroke.reset(); stroke.isAntiAlias = true; stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = C * 0.045f
        stroke.shader = metalShader(half - r, half - r, half + r, half + r)
        cv.drawCircle(half, half, r, stroke)
        stroke.shader = null
        stroke.strokeWidth = C * 0.022f
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.color = theme.metalLight
        val ar = r * 0.8f
        for (start in listOf(200f, 20f)) {
            val oval = RectF(half - ar, half - ar, half + ar, half + ar)
            cv.drawArc(oval, if (kind == Tile.H) start + 25f else start + 75f, 40f, false, stroke)
        }
        return bmp
    }

    private fun bakeShadow(): Bitmap {
        val size = cell + shadowPad * 2
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB0000000.toInt()
            maskFilter = BlurMaskFilter(C * 0.055f, BlurMaskFilter.Blur.NORMAL)
        }
        val o = shadowPad.toFloat()
        cv.drawRoundRect(RectF(o + inset, o + inset, o + C - inset, o + C - inset), radius, radius, p)
        return b
    }
}

/** Baked board frame (with its own drop shadow and cell sockets) for one theme, board size and grid size. */
class FrameArt(val theme: BoardTheme, val board: Int, val n: Int, tex: ThemeTextures) {
    val margin = (board * 0.06f).toInt()
    val border: Int
    val cell: Int
    val bitmap: Bitmap

    init {
        val raw = board * 0.055f
        cell = ((board - 2 * raw) / n).toInt()
        border = (board - cell * n) / 2
        val size = board + margin * 2
        bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bitmap)
        val m = margin.toFloat()
        val B = board.toFloat()
        val F = border.toFloat()
        val outer = RectF(m, m, m + B, m + B)
        val rr = B * 0.05f
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        // Drop shadow under the whole board.
        p.color = 0xC0000000.toInt()
        p.maskFilter = BlurMaskFilter(m * 0.75f, BlurMaskFilter.Blur.NORMAL)
        cv.drawRoundRect(RectF(outer.left + m * 0.1f, outer.top + m * 0.4f, outer.right + m * 0.1f, outer.bottom + m * 0.5f), rr, rr, p)
        p.maskFilter = null
        // Lacquered frame body.
        p.shader = BitmapShader(tex.frame, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
            setLocalMatrix(Matrix().apply { setScale(B / 700f + 0.6f, B / 700f + 0.6f) })
        }
        cv.drawRoundRect(outer, rr, rr, p)
        p.shader = LinearGradient(0f, outer.top, 0f, outer.bottom,
            intArrayOf(0x60FFFFFF, 0x18FFFFFF, 0x00000000, 0x00000000, 0x50000000), floatArrayOf(0f, 0.06f, 0.2f, 0.8f, 1f), Shader.TileMode.CLAMP)
        cv.drawRoundRect(outer, rr, rr, p)
        // Frame chamfer.
        val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        s.strokeWidth = F * 0.3f
        val br = RectF(outer.left + s.strokeWidth / 2, outer.top + s.strokeWidth / 2, outer.right - s.strokeWidth / 2, outer.bottom - s.strokeWidth / 2)
        s.shader = LinearGradient(outer.left, outer.top, outer.right, outer.bottom,
            intArrayOf(0x99FFFFFF.toInt(), 0x22FFFFFF, 0x00000000, 0x80000000.toInt()), floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.CLAMP)
        cv.drawRoundRect(br, rr, rr, s)
        s.shader = null
        s.strokeWidth = B * 0.005f
        s.color = 0xB0000000.toInt()
        cv.drawRoundRect(outer, rr, rr, s)
        // Recessed well.
        val well = RectF(m + F, m + F, m + B - F, m + B - F)
        val wr = F * 0.45f
        // Brass inlay line around the well.
        val inlay = RectF(well.left - F * 0.28f, well.top - F * 0.28f, well.right + F * 0.28f, well.bottom + F * 0.28f)
        s.strokeWidth = B * 0.006f
        s.shader = LinearGradient(inlay.left, inlay.top, inlay.right, inlay.bottom,
            intArrayOf(theme.metalLight, theme.metalMid, theme.metalDark, theme.metalMid), null, Shader.TileMode.CLAMP)
        cv.drawRoundRect(inlay, wr * 1.4f, wr * 1.4f, s)
        s.shader = null
        val wellPath = Path().apply { addRoundRect(well, wr, wr, Path.Direction.CW) }
        p.shader = BitmapShader(tex.well, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
        cv.drawPath(wellPath, p)
        p.shader = null
        cv.save()
        cv.clipPath(wellPath)
        // Cell sockets so the grid reads even where tiles are missing.
        val sock = Paint(Paint.ANTI_ALIAS_FLAG)
        val cs = cell.toFloat()
        for (r in 0 until n) for (c in 0 until n) {
            val x = well.left + c * cs
            val y = well.top + r * cs
            val rect = RectF(x + cs * 0.06f, y + cs * 0.06f, x + cs * 0.94f, y + cs * 0.94f)
            sock.style = Paint.Style.FILL
            sock.color = 0x38000000
            cv.drawRoundRect(rect, cs * 0.13f, cs * 0.13f, sock)
            sock.style = Paint.Style.STROKE
            sock.strokeWidth = cs * 0.03f
            sock.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x70000000, 0x00000000, 0x22FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            cv.drawRoundRect(rect, cs * 0.13f, cs * 0.13f, sock)
            sock.shader = null
        }
        // Inner shadow along the top and left of the well.
        val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = F * 1.4f; color = 0xE0000000.toInt()
            maskFilter = BlurMaskFilter(F * 0.55f, BlurMaskFilter.Blur.NORMAL)
        }
        cv.save(); cv.translate(F * 0.18f, F * 0.25f)
        cv.drawRoundRect(RectF(well.left - F * 0.5f, well.top - F * 0.5f, well.right + F * 0.5f, well.bottom + F * 0.5f), wr, wr, inner)
        cv.restore()
        cv.restore()
        s.strokeWidth = B * 0.003f
        s.shader = LinearGradient(well.left, well.top, well.right, well.bottom, intArrayOf(0x00FFFFFF, 0x00FFFFFF, 0x60FFFFFF), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        cv.drawRoundRect(well, wr, wr, s)
        s.shader = null
        // Brass corner brackets with screws.
        val arm = B * 0.12f
        val th = F * 0.62f
        val metal = LinearGradient(outer.left, outer.top, outer.right, outer.bottom,
            intArrayOf(theme.metalLight, theme.metalMid, theme.metalDark, theme.metalMid), null, Shader.TileMode.CLAMP)
        for (corner in 0 until 4) {
            cv.save()
            cv.rotate(corner * 90f, m + B / 2, m + B / 2)
            val x = outer.left + F * 0.14f
            val y = outer.top + F * 0.14f
            val bracket = Path().apply {
                moveTo(x, y + rr * 0.5f)
                quadTo(x, y, x + rr * 0.5f, y)
                lineTo(x + arm, y)
                lineTo(x + arm, y + th)
                lineTo(x + th, y + th)
                lineTo(x + th, y + arm)
                lineTo(x, y + arm)
                close()
            }
            p.color = 0x80000000.toInt()
            cv.save(); cv.translate(B * 0.003f, B * 0.006f); cv.drawPath(bracket, p); cv.restore()
            p.shader = metal
            cv.drawPath(bracket, p)
            p.shader = LinearGradient(x, y, x, y + th, intArrayOf(0x80FFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            cv.drawPath(bracket, p)
            p.shader = null
            val sx = x + th * 0.5f
            val sy = y + th * 0.5f
            p.shader = RadialGradient(sx - th * 0.08f, sy - th * 0.08f, th * 0.26f, intArrayOf(0xFFFFFFFF.toInt(), theme.metalLight, theme.metalDark), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(sx, sy, th * 0.2f, p)
            p.shader = null
            s.strokeWidth = th * 0.06f
            s.color = 0x99000000.toInt()
            cv.drawLine(sx - th * 0.12f, sy, sx + th * 0.12f, sy, s)
            cv.restore()
        }
    }
}

/** Full-screen themed backdrop: gradient, warm light rays, bokeh and a vignette. */
object BackdropArt {
    fun bake(theme: BoardTheme, tex: ThemeTextures, w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val W = w.toFloat()
        val H = h.toFloat()
        p.shader = LinearGradient(0f, 0f, 0f, H, intArrayOf(Textures.lerp(theme.bgTop, theme.bgGlow, 0.12f), theme.bgTop, theme.bgBottom), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, p)
        // Faint material texture (planks / ice / nebula) for depth.
        p.shader = BitmapShader(tex.frame, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
            setLocalMatrix(Matrix().apply { setScale(W / 260f, W / 260f) })
        }
        p.alpha = 40
        cv.drawRect(0f, 0f, W, H, p)
        p.alpha = 255
        // Light rays from above.
        val cx = W * 0.5f
        val cy = -H * 0.08f
        val len = H * 1.25f
        for (k in 0 until 9) {
            val ang = Math.toRadians((-48.0 + k * 12.0))
            val spread = Math.toRadians(if (k % 2 == 0) 4.5 else 2.5)
            val ray = Path().apply {
                moveTo(cx, cy)
                lineTo(cx + (Math.sin(ang - spread) * len).toFloat(), cy + (Math.cos(ang - spread) * len).toFloat())
                lineTo(cx + (Math.sin(ang + spread) * len).toFloat(), cy + (Math.cos(ang + spread) * len).toFloat())
                close()
            }
            p.shader = LinearGradient(cx, cy, cx, cy + len * 0.85f, intArrayOf(withAlpha(theme.bgGlow, if (k % 2 == 0) 0x2C else 0x1C), withAlpha(theme.bgGlow, 0)), null, Shader.TileMode.CLAMP)
            cv.drawPath(ray, p)
        }
        p.shader = RadialGradient(W * 0.5f, H * 0.3f, W * 0.95f, intArrayOf(withAlpha(theme.bgGlow, 0x50), withAlpha(theme.bgGlow, 0)), null, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, p)
        val rnd = Random(theme.id.hashCode())
        repeat(30) {
            val x = rnd.nextFloat() * W
            val y = rnd.nextFloat() * H
            val r = W * (0.015f + rnd.nextFloat() * 0.07f)
            val a = 12 + rnd.nextInt(30)
            p.shader = RadialGradient(x, y, r, intArrayOf(withAlpha(theme.bgGlow, a), withAlpha(theme.bgGlow, a / 2), withAlpha(theme.bgGlow, 0)), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, r, p)
        }
        p.shader = RadialGradient(W * 0.5f, H * 0.42f, maxOf(W, H) * 0.72f, intArrayOf(0x00000000, 0x00000000, 0xB8000000.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, p)
        return b
    }
}

/** Process-wide cache of baked art so screens and levels reuse it. */
object RenderCache {
    private val textures = ConcurrentHashMap<String, ThemeTextures>()
    private val atlases = ConcurrentHashMap<String, TileAtlas>()
    private val frames = ConcurrentHashMap<String, FrameArt>()
    private val backdrops = ConcurrentHashMap<String, Bitmap>()

    fun textures(theme: BoardTheme) = textures.getOrPut(theme.id) { ThemeTextures(theme) }

    fun atlas(theme: BoardTheme, cell: Int): TileAtlas = atlases.getOrPut("${theme.id}:$cell") {
        if (atlases.size > 6) atlases.clear()
        TileAtlas(theme, cell, textures(theme))
    }

    fun frame(theme: BoardTheme, board: Int, n: Int): FrameArt = frames.getOrPut("${theme.id}:$board:$n") {
        if (frames.size > 6) frames.clear()
        FrameArt(theme, board, n, textures(theme))
    }

    fun backdrop(theme: BoardTheme, w: Int, h: Int): Bitmap = backdrops.getOrPut("${theme.id}:$w:$h") {
        if (backdrops.size > 3) backdrops.clear()
        BackdropArt.bake(theme, textures(theme), w, h)
    }
}
