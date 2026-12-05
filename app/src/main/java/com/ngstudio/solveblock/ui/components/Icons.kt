package com.ngstudio.solveblock.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ngstudio.solveblock.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Custom-drawn icon set: bold white glyphs with a dark outline, sized on a 24-unit grid. */
enum class GameIcon {
    BACK, CLOSE, CHECK, PLAY, PAUSE, UNDO, RESTART, HINT, SETTINGS, HOME, SHOP, LEVELS, DAILY, TROPHY,
    LOCK, STAR, SOUND, MUSIC, VIBRATE, GLOW, SPEED, GIFT, WHEEL, SHARE, DOC, SHIELD, FLAME, AD, BALL, HELP, PLUS, RESET, BELL
}

@Composable
fun Icon(icon: GameIcon, size: Dp = 24.dp, color: Color = Color.White, outline: Color = Palette.Outline, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawGameIcon(icon, color, outline) }
}

private fun star(cx: Float, cy: Float, r: Float, inner: Float = 0.45f): Path = Path().apply {
    for (k in 0 until 10) {
        val a = -PI / 2 + k * PI / 5
        val rr = if (k % 2 == 0) r else r * inner
        val x = cx + (cos(a) * rr).toFloat()
        val y = cy + (sin(a) * rr).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

fun DrawScope.drawGameIcon(icon: GameIcon, color: Color, outline: Color) {
    val u = size.minDimension / 24f
    val ow = 2.4f * u
    fun P(block: Path.() -> Unit) = Path().apply(block)
    fun fillWithOutline(p: Path) {
        drawPath(p, outline, style = Stroke(width = ow * 2, join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawPath(p, color)
    }
    fun strokeWithOutline(p: Path, w: Float = 3.2f) {
        drawPath(p, outline, style = Stroke(width = (w * u) + ow * 2, join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawPath(p, color, style = Stroke(width = w * u, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
        P { addRoundRect(RoundRect(Rect(Offset(x * u, y * u), Size(w * u, h * u)), CornerRadius(r * u))) }
    fun oval(cx: Float, cy: Float, r: Float) = P { addOval(Rect(Offset((cx - r) * u, (cy - r) * u), Size(2 * r * u, 2 * r * u))) }

    when (icon) {
        GameIcon.BACK -> strokeWithOutline(P { moveTo(15 * u, 5 * u); lineTo(8 * u, 12 * u); lineTo(15 * u, 19 * u) }, 3.6f)
        GameIcon.CLOSE -> strokeWithOutline(P { moveTo(6.5f * u, 6.5f * u); lineTo(17.5f * u, 17.5f * u); moveTo(17.5f * u, 6.5f * u); lineTo(6.5f * u, 17.5f * u) }, 3.6f)
        GameIcon.CHECK -> strokeWithOutline(P { moveTo(5 * u, 12.5f * u); lineTo(10 * u, 17.5f * u); lineTo(19 * u, 7 * u) }, 3.6f)
        GameIcon.PLUS -> strokeWithOutline(P { moveTo(12 * u, 5 * u); lineTo(12 * u, 19 * u); moveTo(5 * u, 12 * u); lineTo(19 * u, 12 * u) }, 3.8f)
        GameIcon.PLAY -> fillWithOutline(P { moveTo(8 * u, 4.5f * u); lineTo(19.5f * u, 12 * u); lineTo(8 * u, 19.5f * u); close() })
        GameIcon.PAUSE -> { fillWithOutline(rr(6.5f, 5f, 4f, 14f, 1.4f)); fillWithOutline(rr(13.5f, 5f, 4f, 14f, 1.4f)) }
        GameIcon.UNDO -> {
            strokeWithOutline(P { moveTo(9 * u, 9 * u); lineTo(14 * u, 9 * u); cubicTo(20.5f * u, 9 * u, 20.5f * u, 19 * u, 14 * u, 19 * u); lineTo(9 * u, 19 * u) }, 3.2f)
            fillWithOutline(P { moveTo(3.5f * u, 9 * u); lineTo(10 * u, 3.5f * u); lineTo(10 * u, 14.5f * u); close() })
        }
        GameIcon.RESTART -> {
            strokeWithOutline(P { arcTo(Rect(Offset(5 * u, 5 * u), Size(14 * u, 14 * u)), -60f, 290f, true) }, 3.2f)
            fillWithOutline(P { moveTo(15.2f * u, 2.5f * u); lineTo(20.5f * u, 7.8f * u); lineTo(13.4f * u, 9.6f * u); close() })
        }
        GameIcon.RESET -> {
            strokeWithOutline(P { arcTo(Rect(Offset(5 * u, 5 * u), Size(14 * u, 14 * u)), 120f, 290f, true) }, 3.2f)
            fillWithOutline(P { moveTo(8.8f * u, 21.5f * u); lineTo(3.5f * u, 16.2f * u); lineTo(10.6f * u, 14.4f * u); close() })
        }
        GameIcon.HINT -> {
            fillWithOutline(P {
                moveTo(12 * u, 2.5f * u)
                cubicTo(17.5f * u, 2.5f * u, 20 * u, 7.5f * u, 17 * u, 12 * u)
                cubicTo(15.6f * u, 14 * u, 15 * u, 15 * u, 15 * u, 16.5f * u)
                lineTo(9 * u, 16.5f * u)
                cubicTo(9 * u, 15 * u, 8.4f * u, 14 * u, 7 * u, 12 * u)
                cubicTo(4 * u, 7.5f * u, 6.5f * u, 2.5f * u, 12 * u, 2.5f * u)
                close()
            })
            fillWithOutline(rr(9f, 18f, 6f, 3.4f, 1.2f))
        }
        GameIcon.SETTINGS -> {
            val p = Path()
            fun rot(x: Float, y: Float, a: Double) = Offset(
                (12 + x * cos(a) - y * sin(a)).toFloat() * u,
                (12 + x * sin(a) + y * cos(a)).toFloat() * u,
            )
            for (k in 0 until 8) {
                val a = k * PI / 4
                val p0 = rot(-2.2f, -10.4f, a); val p1 = rot(2.2f, -10.4f, a)
                val p2 = rot(2.8f, -6f, a); val p3 = rot(-2.8f, -6f, a)
                p.moveTo(p0.x, p0.y); p.lineTo(p1.x, p1.y); p.lineTo(p2.x, p2.y); p.lineTo(p3.x, p3.y); p.close()
            }
            p.addOval(Rect(Offset(4.5f * u, 4.5f * u), Size(15 * u, 15 * u)))
            fillWithOutline(p)
            drawCircle(outline, radius = 3.4f * u, center = Offset(12 * u, 12 * u))
        }
        GameIcon.HOME -> fillWithOutline(P {
            moveTo(3.5f * u, 11.5f * u); lineTo(12 * u, 4 * u); lineTo(20.5f * u, 11.5f * u); lineTo(18.5f * u, 11.5f * u)
            lineTo(18.5f * u, 20 * u); lineTo(14 * u, 20 * u); lineTo(14 * u, 14.5f * u); lineTo(10 * u, 14.5f * u); lineTo(10 * u, 20 * u)
            lineTo(5.5f * u, 20 * u); lineTo(5.5f * u, 11.5f * u); close()
        })
        GameIcon.SHOP -> {
            strokeWithOutline(P { moveTo(8.5f * u, 9 * u); lineTo(8.5f * u, 6.5f * u); cubicTo(8.5f * u, 2.5f * u, 15.5f * u, 2.5f * u, 15.5f * u, 6.5f * u); lineTo(15.5f * u, 9 * u) }, 2.4f)
            fillWithOutline(rr(4.5f, 8f, 15f, 13f, 2.6f))
        }
        GameIcon.LEVELS -> {
            fillWithOutline(rr(4.5f, 4.5f, 6.5f, 6.5f, 1.6f)); fillWithOutline(rr(13f, 4.5f, 6.5f, 6.5f, 1.6f))
            fillWithOutline(rr(4.5f, 13f, 6.5f, 6.5f, 1.6f)); fillWithOutline(rr(13f, 13f, 6.5f, 6.5f, 1.6f))
        }
        GameIcon.DAILY -> {
            fillWithOutline(rr(3.5f, 5.5f, 17f, 15f, 2.6f))
            drawRect(outline, Offset(3.5f * u, 9.5f * u), Size(17f * u, 1.8f * u))
            fillWithOutline(rr(7f, 3f, 2.4f, 5f, 1f)); fillWithOutline(rr(14.6f, 3f, 2.4f, 5f, 1f))
            drawPath(star(12 * u, 15.4f * u, 3.4f * u), outline)
        }
        GameIcon.TROPHY -> {
            strokeWithOutline(P { moveTo(7 * u, 7 * u); cubicTo(2.5f * u, 7 * u, 3 * u, 13 * u, 8.5f * u, 12.5f * u); moveTo(17 * u, 7 * u); cubicTo(21.5f * u, 7 * u, 21 * u, 13 * u, 15.5f * u, 12.5f * u) }, 2.2f)
            fillWithOutline(P { moveTo(6.5f * u, 3.5f * u); lineTo(17.5f * u, 3.5f * u); lineTo(17.5f * u, 8.5f * u); cubicTo(17.5f * u, 15 * u, 6.5f * u, 15 * u, 6.5f * u, 8.5f * u); close() })
            fillWithOutline(rr(10.6f, 14f, 2.8f, 3.6f, 0.6f))
            fillWithOutline(rr(7.5f, 17.2f, 9f, 3.6f, 1.2f))
        }
        GameIcon.LOCK -> {
            strokeWithOutline(P { moveTo(8 * u, 11 * u); lineTo(8 * u, 8 * u); cubicTo(8 * u, 2.6f * u, 16 * u, 2.6f * u, 16 * u, 8 * u); lineTo(16 * u, 11 * u) }, 2.6f)
            fillWithOutline(rr(5f, 10.5f, 14f, 10.5f, 2.4f))
            drawCircle(outline, radius = 1.6f * u, center = Offset(12 * u, 15.4f * u))
        }
        GameIcon.STAR -> fillWithOutline(star(12 * u, 12.6f * u, 9.6f * u))
        GameIcon.SOUND -> {
            fillWithOutline(P { moveTo(3.5f * u, 9 * u); lineTo(7.5f * u, 9 * u); lineTo(12.5f * u, 4.5f * u); lineTo(12.5f * u, 19.5f * u); lineTo(7.5f * u, 15 * u); lineTo(3.5f * u, 15 * u); close() })
            strokeWithOutline(P { arcTo(Rect(Offset(10 * u, 7 * u), Size(10 * u, 10 * u)), -50f, 100f, true) }, 2.2f)
        }
        GameIcon.MUSIC -> {
            strokeWithOutline(P { moveTo(9 * u, 17 * u); lineTo(9 * u, 5 * u); lineTo(19 * u, 3.5f * u); lineTo(19 * u, 15 * u) }, 2.4f)
            fillWithOutline(oval(6.8f, 17.2f, 2.9f)); fillWithOutline(oval(16.8f, 15.2f, 2.9f))
        }
        GameIcon.VIBRATE -> {
            fillWithOutline(rr(7.5f, 3.5f, 9f, 17f, 2.2f))
            strokeWithOutline(P { moveTo(3.5f * u, 8 * u); lineTo(3.5f * u, 16 * u); moveTo(20.5f * u, 8 * u); lineTo(20.5f * u, 16 * u) }, 2.0f)
        }
        GameIcon.GLOW -> {
            fillWithOutline(P { moveTo(12 * u, 2 * u); quadraticTo(13.4f * u, 10.6f * u, 22 * u, 12 * u); quadraticTo(13.4f * u, 13.4f * u, 12 * u, 22 * u); quadraticTo(10.6f * u, 13.4f * u, 2 * u, 12 * u); quadraticTo(10.6f * u, 10.6f * u, 12 * u, 2 * u); close() })
        }
        GameIcon.SPEED -> fillWithOutline(P { moveTo(14 * u, 2.5f * u); lineTo(5.5f * u, 13.5f * u); lineTo(11.5f * u, 13.5f * u); lineTo(10 * u, 21.5f * u); lineTo(18.5f * u, 10.5f * u); lineTo(12.5f * u, 10.5f * u); close() })
        GameIcon.GIFT -> {
            fillWithOutline(rr(4.5f, 10.5f, 15f, 10f, 1.8f))
            fillWithOutline(rr(3f, 7f, 18f, 4.6f, 1.6f))
            drawRect(outline, Offset(10.9f * u, 7 * u), Size(2.2f * u, 13.5f * u))
            strokeWithOutline(P { moveTo(12 * u, 7 * u); cubicTo(9 * u, 1.5f * u, 5 * u, 5 * u, 12 * u, 7 * u); moveTo(12 * u, 7 * u); cubicTo(15 * u, 1.5f * u, 19 * u, 5 * u, 12 * u, 7 * u) }, 1.8f)
        }
        GameIcon.WHEEL -> {
            fillWithOutline(oval(12f, 12f, 9.5f))
            for (k in 0 until 8) {
                val a = k * PI / 4
                drawLine(outline, Offset(12 * u, 12 * u), Offset((12 + cos(a) * 9).toFloat() * u, (12 + sin(a) * 9).toFloat() * u), 1.6f * u)
            }
            drawCircle(outline, radius = 2.4f * u, center = Offset(12 * u, 12 * u))
        }
        GameIcon.SHARE -> {
            strokeWithOutline(P { moveTo(17 * u, 6 * u); lineTo(7 * u, 12 * u); lineTo(17 * u, 18 * u) }, 2.2f)
            fillWithOutline(oval(17.5f, 5.5f, 3.2f)); fillWithOutline(oval(6.5f, 12f, 3.2f)); fillWithOutline(oval(17.5f, 18.5f, 3.2f))
        }
        GameIcon.DOC -> {
            fillWithOutline(P { moveTo(5.5f * u, 3 * u); lineTo(14 * u, 3 * u); lineTo(18.5f * u, 7.5f * u); lineTo(18.5f * u, 21 * u); lineTo(5.5f * u, 21 * u); close() })
            for (y in listOf(10f, 13.5f, 17f)) drawLine(outline, Offset(8.5f * u, y * u), Offset(15.5f * u, y * u), 1.6f * u)
        }
        GameIcon.SHIELD -> {
            fillWithOutline(P { moveTo(12 * u, 2.5f * u); lineTo(19.5f * u, 5.5f * u); cubicTo(19.5f * u, 13 * u, 17 * u, 18.5f * u, 12 * u, 21.5f * u); cubicTo(7 * u, 18.5f * u, 4.5f * u, 13 * u, 4.5f * u, 5.5f * u); close() })
            drawPath(P { moveTo(8.5f * u, 12 * u); lineTo(11 * u, 14.5f * u); lineTo(15.8f * u, 9.4f * u) }, outline, style = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        GameIcon.FLAME -> fillWithOutline(P {
            moveTo(12 * u, 2 * u)
            cubicTo(14 * u, 7 * u, 19.5f * u, 9 * u, 19 * u, 15 * u)
            cubicTo(18.5f * u, 19.5f * u, 15 * u, 22 * u, 12 * u, 22 * u)
            cubicTo(8 * u, 22 * u, 5 * u, 19 * u, 5 * u, 15 * u)
            cubicTo(5 * u, 11.5f * u, 8 * u, 10 * u, 8.5f * u, 7 * u)
            cubicTo(10 * u, 9 * u, 10.5f * u, 10.5f * u, 10.5f * u, 12 * u)
            cubicTo(12.5f * u, 9 * u, 12.5f * u, 5.5f * u, 12 * u, 2 * u)
            close()
        })
        GameIcon.AD -> {
            fillWithOutline(rr(3f, 5.5f, 18f, 13f, 2.6f))
            drawPath(P { moveTo(10 * u, 9 * u); lineTo(15.5f * u, 12 * u); lineTo(10 * u, 15 * u); close() }, outline)
        }
        GameIcon.BALL -> {
            fillWithOutline(oval(12f, 12f, 8.5f))
            drawCircle(outline.copy(alpha = 0.35f), radius = 8.5f * u, center = Offset(13.5f * u, 13.5f * u), style = Stroke(2.4f * u))
            drawCircle(Color.White, radius = 2.4f * u, center = Offset(9 * u, 9 * u))
        }
        GameIcon.HELP -> {
            strokeWithOutline(P { moveTo(8.5f * u, 8.5f * u); cubicTo(8.5f * u, 3.5f * u, 16.5f * u, 3.5f * u, 16 * u, 8.5f * u); cubicTo(15.6f * u, 11.5f * u, 12 * u, 11.5f * u, 12 * u, 15 * u) }, 3f)
            fillWithOutline(oval(12f, 19.5f, 1.9f))
        }
        GameIcon.BELL -> {
            fillWithOutline(P {
                moveTo(12 * u, 3 * u)
                cubicTo(8 * u, 3 * u, 6.2f * u, 6 * u, 6.2f * u, 10.2f * u)
                lineTo(5.8f * u, 14.2f * u)
                lineTo(4 * u, 16.5f * u)
                lineTo(20 * u, 16.5f * u)
                lineTo(18.2f * u, 14.2f * u)
                lineTo(17.8f * u, 10.2f * u)
                cubicTo(17.8f * u, 6 * u, 16 * u, 3 * u, 12 * u, 3 * u)
                close()
            })
            fillWithOutline(oval(12f, 19.6f, 2.2f))
        }
    }
}

/** Shiny gold coin. */
@Composable
fun CoinIcon(size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        val c = center
        drawCircle(Color(0xFF121848), r, c)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFC93A), Color(0xFFE08A10)), center = c - Offset(r * 0.3f, r * 0.3f), radius = r * 1.3f), r * 0.88f, c)
        drawCircle(Color(0xFFE08A00), r * 0.62f, c, style = Stroke(r * 0.1f))
        drawPath(star(c.x, c.y + r * 0.03f, r * 0.42f), Color(0xFFFFF6CC))
        drawCircle(Color.White.copy(alpha = 0.7f), r * 0.14f, c - Offset(r * 0.42f, r * 0.42f))
    }
}

/** Faceted blue gem. */
@Composable
fun GemIcon(size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.25f, h * 0.12f); lineTo(w * 0.75f, h * 0.12f); lineTo(w * 0.97f, h * 0.38f)
            lineTo(w * 0.5f, h * 0.95f); lineTo(w * 0.03f, h * 0.38f); close()
        }
        drawPath(p, Color(0xFF0B3A7A), style = Stroke(w * 0.12f, join = StrokeJoin.Round))
        drawPath(p, Brush.linearGradient(listOf(Color(0xFFE8FFFF), Color(0xFF4FE3FF), Color(0xFF1166CC)), Offset.Zero, Offset(w, h)))
        drawLine(Color.White.copy(alpha = 0.8f), Offset(w * 0.05f, h * 0.38f), Offset(w * 0.95f, h * 0.38f), w * 0.05f)
        drawLine(Color.White.copy(alpha = 0.6f), Offset(w * 0.38f, h * 0.14f), Offset(w * 0.3f, h * 0.38f), w * 0.04f)
        drawLine(Color.White.copy(alpha = 0.6f), Offset(w * 0.62f, h * 0.14f), Offset(w * 0.7f, h * 0.38f), w * 0.04f)
    }
}

/** A gold star (filled) or a dark socket (empty). */
fun DrawScope.drawStar(center: Offset, r: Float, filled: Boolean, rotation: Float = 0f) {
    rotate(rotation, center) {
        val p = star(center.x, center.y, r, 0.48f)
        translate(r * 0.05f, r * 0.1f) { drawPath(p, Color.Black.copy(alpha = 0.35f)) }
        drawPath(p, Color(0xFF121848), style = Stroke(r * 0.22f, join = StrokeJoin.Round))
        if (filled) {
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF3A0), Color(0xFFFFC21A), Color(0xFFE08A00)), center.y - r, center.y + r))
            drawPath(star(center.x - r * 0.05f, center.y - r * 0.1f, r * 0.5f, 0.48f), Color.White.copy(alpha = 0.35f))
        } else {
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFF34408F), Color(0xFF1A2260)), center.y - r, center.y + r))
        }
    }
}
