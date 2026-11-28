package com.ngstudio.solveblock.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.render.AmbientLayer
import com.ngstudio.solveblock.render.BoardTheme
import com.ngstudio.solveblock.render.RenderCache
import com.ngstudio.solveblock.render.Themes
import com.ngstudio.solveblock.ui.theme.ButtonColors
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Shared brushes for UI chrome ("Royal Sky"): glossy royal-blue panels, white-ice highlights, navy bars. */
object UiArt {
    val walnut: Brush = Brush.verticalGradient(listOf(Palette.PanelTop, Color(0xFF4655E6), Palette.PanelBottom))
    val maple: Brush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE4F2FF), Color(0xFFB9DAFF)))
    val navy: Brush = Brush.verticalGradient(listOf(Color(0xFF2E3BA3), Color(0xFF1A2370), Color(0xFF111850)))
    val magenta: Brush = Brush.verticalGradient(listOf(Color(0xFFFFA0D2), Palette.Magenta, Palette.MagentaDark))
    val gold: Brush = Brush.linearGradient(listOf(Color(0xFFFFF7C2), Palette.BrassLight, Palette.Gold, Palette.GoldDark, Palette.Gold))

    /** Kept for the splash warm-up call; gradients need no baking. */
    fun warm() = Unit
}

/** Big game text with a thick dark outline and a drop shadow. */
@Composable
fun OutlinedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    brush: Brush? = null,
    outline: Color = Palette.Outline,
    outlineWidth: Dp = 3.dp,
    textAlign: TextAlign? = null,
    maxLines: Int = 2,
) {
    val w = with(androidx.compose.ui.platform.LocalDensity.current) { outlineWidth.toPx() }
    Box(modifier.clearAndSetSemantics { this.text = androidx.compose.ui.text.AnnotatedString(text) }) {
        Text(
            text, maxLines = maxLines, textAlign = textAlign, color = outline,
            style = style.copy(
                drawStyle = Stroke(width = w * 2, join = StrokeJoin.Round),
                shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, w * 1.2f), w),
            ),
        )
        if (brush != null) Text(text, maxLines = maxLines, textAlign = textAlign, style = style.copy(brush = brush))
        else Text(text, maxLines = maxLines, textAlign = textAlign, color = color, style = style)
    }
}

val GoldBrush = Brush.verticalGradient(listOf(Color(0xFFFFF6C2), Color(0xFFFFD34D), Color(0xFFF0A01A)))

/** Chunky glossy 3D button with a lip that presses down, plus a click sound and haptic. */
@Composable
fun GameButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: ButtonColors = ButtonStyles.Green,
    enabled: Boolean = true,
    icon: GameIcon? = null,
    height: Dp = 58.dp,
    textStyle: TextStyle = GameText.Button,
    leading: (@Composable () -> Unit)? = null,
    shine: Boolean = false,
) {
    val app = LocalApp.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "press")
    val c = if (enabled) colors else ButtonStyles.Disabled
    val lip = 7.dp
    val clock = remember { mutableLongStateOf(0L) }
    if (shine && enabled) LaunchedEffect(Unit) { while (isActive) withFrameNanos { clock.longValue = it } }
    Box(
        modifier
            .height(height + lip)
            .clickable(source, indication = null, enabled = enabled) {
                app.sound.play(Sfx.BUTTON)
                app.haptics.tick()
                onClick()
            }
            .drawBehind {
                val lipPx = lip.toPx()
                val faceH = size.height - lipPx
                val r = CornerRadius(faceH * 0.38f)
                val ow = 2.5.dp.toPx()
                // Drop shadow, dark lip, navy outline.
                drawRoundRect(Color.Black.copy(alpha = 0.3f), Offset(0f, lipPx + 3.dp.toPx()), Size(size.width, faceH), r)
                drawRoundRect(Palette.Outline, Offset(0f, 0f), Size(size.width, faceH + lipPx), r)
                drawRoundRect(c.lip, Offset(ow, lipPx * 0.5f + ow), Size(size.width - ow * 2, faceH + lipPx * 0.5f - ow * 2), CornerRadius(r.x - ow))
                val y = lipPx * press * 0.85f
                val faceTop = y + ow
                val faceSize = Size(size.width - ow * 2, faceH - ow * 2)
                val fr = CornerRadius(r.x - ow)
                drawRoundRect(c.face, Offset(ow, faceTop), faceSize, fr)
                // Inner bottom shade for roundness.
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)), faceTop + faceSize.height * 0.55f, faceTop + faceSize.height),
                    Offset(ow, faceTop), faceSize, fr,
                )
                // Big glossy shine band.
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.12f)), faceTop, faceTop + faceSize.height * 0.5f),
                    Offset(ow + faceSize.height * 0.18f, faceTop + 3.dp.toPx()), Size(faceSize.width - faceSize.height * 0.36f, faceSize.height * 0.4f), CornerRadius(faceSize.height * 0.22f),
                )
                // Small sparkle dot.
                drawCircle(Color.White.copy(alpha = 0.85f), faceSize.height * 0.06f, Offset(ow + faceSize.height * 0.34f, faceTop + faceSize.height * 0.24f))
                if (shine && enabled) {
                    val t = (clock.longValue / 1e9f) % 2.6f / 2.6f
                    val x = -faceSize.width * 0.4f + t * faceSize.width * 2.2f
                    clipRoundRectSweep(Offset(ow, faceTop), faceSize, fr, x)
                }
            },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = lip * press * 0.85f)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) { leading(); Spacer(Modifier.width(8.dp)) }
            if (icon != null) { Icon(icon, size = height * 0.42f); if (text.isNotEmpty()) Spacer(Modifier.width(8.dp)) }
            if (text.isNotEmpty()) OutlinedText(text, textStyle, color = c.text, outline = if (c.text == Palette.Ink) Color.Transparent else Palette.Outline, outlineWidth = 2.5.dp, maxLines = 1)
        }
    }
}

/** A diagonal light sweep clipped to a rounded rect (used for the shining Play button). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.clipRoundRectSweep(topLeft: Offset, size: Size, r: CornerRadius, x: Float) {
    val path = androidx.compose.ui.graphics.Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(topLeft, size), r))
    }
    clipPath(path) {
        val w = size.height * 0.9f
        val band = androidx.compose.ui.graphics.Path().apply {
            moveTo(topLeft.x + x, topLeft.y + size.height)
            lineTo(topLeft.x + x + w * 0.5f, topLeft.y)
            lineTo(topLeft.x + x + w * 0.5f + w * 0.45f, topLeft.y)
            lineTo(topLeft.x + x + w * 0.45f, topLeft.y + size.height)
            close()
        }
        drawPath(band, Color.White.copy(alpha = 0.32f))
    }
}

/** Round 3D icon button with an optional badge. */
@Composable
fun RoundButton(
    icon: GameIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: ButtonColors = ButtonStyles.Wood,
    size: Dp = 52.dp,
    enabled: Boolean = true,
    badge: String? = null,
    iconColor: Color = Color.White,
) {
    val app = LocalApp.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "press")
    val c = if (enabled) colors else ButtonStyles.Disabled
    val lip = size * 0.1f
    Box(modifier.size(size + lip / 2)) {
        Box(
            Modifier
                .size(size, size + lip)
                .clickable(source, indication = null, enabled = enabled) {
                    app.sound.play(Sfx.BUTTON); app.haptics.tick(); onClick()
                }
                .drawBehind {
                    val l = lip.toPx()
                    val d = this.size.width
                    val ow = 2.5.dp.toPx()
                    drawCircle(Color.Black.copy(alpha = 0.3f), d / 2, Offset(d / 2, d / 2 + l * 1.3f))
                    drawCircle(Palette.Outline, d / 2, Offset(d / 2, d / 2 + l))
                    drawCircle(c.lip, d / 2 - ow, Offset(d / 2, d / 2 + l))
                    val y = l * press * 0.85f
                    drawCircle(Palette.Outline, d / 2, Offset(d / 2, d / 2 + y))
                    drawCircle(c.face, d / 2 - ow, Offset(d / 2, d / 2 + y))
                    drawCircle(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)), y + d * 0.5f, y + d),
                        d / 2 - ow, Offset(d / 2, d / 2 + y),
                    )
                    drawOval(
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.05f)), y, y + d * 0.5f),
                        Offset(d * 0.2f, y + d * 0.09f), Size(d * 0.6f, d * 0.36f),
                    )
                    drawCircle(Color.White.copy(alpha = 0.85f), d * 0.045f, Offset(d * 0.32f, y + d * 0.24f))
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.size(size).offset(y = lip * press * 0.85f), contentAlignment = Alignment.Center) {
                Icon(icon, size = size * 0.5f, color = iconColor)
            }
        }
        if (badge != null) Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp))
    }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .widthIn(min = 22.dp)
            .height(22.dp)
            .background(Palette.Outline, CircleShape)
            .padding(2.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFFFF8A78), Color(0xFFE0392B))), CircleShape)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = GameText.Label.copy(fontSize = 12.sp), color = Color.White, maxLines = 1)
    }
}

/** Walnut panel with brass trim; the house style for cards and dialogs. */
@Composable
fun WoodPanel(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    corner: Dp = 22.dp,
    padding: Dp = 16.dp,
    rivets: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .drawBehind {
                val r = CornerRadius(corner.toPx())
                val trim = 3.5.dp.toPx()
                drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(0f, 6.dp.toPx()), size, r)
                drawRoundRect(Palette.Outline, Offset(-1.5.dp.toPx(), -1.5.dp.toPx()), Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()), CornerRadius(r.x + 1.5.dp.toPx()))
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF7C2), Palette.BrassLight, Palette.Gold, Palette.GoldDark, Palette.Gold), Offset.Zero, Offset(size.width * 0.6f, size.height)), cornerRadius = r)
                val inner = Size(size.width - trim * 2, size.height - trim * 2)
                val ir = CornerRadius(r.x - trim)
                drawRoundRect(Palette.Outline.copy(alpha = 0.8f), Offset(trim - 1f, trim - 1f), Size(inner.width + 2f, inner.height + 2f), ir)
                drawRoundRect(if (light) UiArt.maple else UiArt.walnut, Offset(trim, trim), inner, ir)
                drawRoundRect(
                    Brush.verticalGradient(
                        if (light) listOf(Color.White.copy(alpha = 0.3f), Color.Transparent, Color.Black.copy(alpha = 0.12f))
                        else listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color(0x33101850)),
                        trim, size.height - trim,
                    ),
                    Offset(trim, trim), inner, ir,
                )
                // Inner bevel: light top edge, shadowed bottom edge.
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent, Color.Black.copy(alpha = 0.35f)), trim, size.height - trim),
                    Offset(trim + 1.dp.toPx(), trim + 1.dp.toPx()), Size(inner.width - 2.dp.toPx(), inner.height - 2.dp.toPx()),
                    CornerRadius(ir.x - 1.dp.toPx()), style = Stroke(2.dp.toPx()),
                )
                if (rivets && size.width > 120.dp.toPx() && size.height > 80.dp.toPx()) {
                    val o = trim + 9.dp.toPx()
                    val rr = 3.6.dp.toPx()
                    for ((x, y) in listOf(o to o, size.width - o to o, o to size.height - o, size.width - o to size.height - o)) {
                        drawCircle(Color.Black.copy(alpha = 0.35f), rr * 1.1f, Offset(x + rr * 0.2f, y + rr * 0.4f))
                        drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF9FF0FF), Color(0xFF2EB6F0), Color(0xFF1560B0)), Offset(x - rr * 0.4f, y - rr * 0.4f), rr * 1.6f), rr, Offset(x, y))
                    }
                }
            }
            .padding(padding),
        content = content,
    )
}

/** Slowly rotating golden light burst, drawn behind rewards and showcases. */
@Composable
fun Sunburst(modifier: Modifier = Modifier, color: Color = Palette.Gold, rays: Int = 14, alpha: Float = 0.35f) {
    val t = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (isActive) withFrameNanos { t.longValue = it } }
    Canvas(modifier) {
        val angle = (t.longValue / 1e9f * 14f) % 360f
        val r = size.minDimension / 2
        val c = center
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha * 1.2f), color.copy(alpha = 0f)), c, r), r, c)
        rotate(angle, c) {
            for (k in 0 until rays) {
                val a0 = Math.toRadians((k * 360.0 / rays) - 360.0 / rays / 4)
                val a1 = Math.toRadians((k * 360.0 / rays) + 360.0 / rays / 4)
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(c.x, c.y)
                    lineTo(c.x + (Math.cos(a0) * r).toFloat(), c.y + (Math.sin(a0) * r).toFloat())
                    lineTo(c.x + (Math.cos(a1) * r).toFloat(), c.y + (Math.sin(a1) * r).toFloat())
                    close()
                }
                drawPath(path, Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), c, r))
            }
        }
    }
}

/** Recessed dark strip used for counters and stats. */
fun Modifier.inset(corner: Dp = 14.dp): Modifier = this.drawBehind {
    val r = CornerRadius(corner.toPx())
    drawRoundRect(Color(0xFF0E1550).copy(alpha = 0.55f), cornerRadius = r)
    drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent), 0f, size.height * 0.4f), cornerRadius = r)
    drawRoundRect(Color.White.copy(alpha = 0.22f), cornerRadius = r, style = Stroke(1.dp.toPx()))
}

@Composable
fun CurrencyChip(value: Int, gem: Boolean = false, onPlus: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val shown = remember { Animatable(value.toFloat()) }
    LaunchedEffect(value) { shown.animateTo(value.toFloat(), tween(700)) }
    Box(modifier.height(40.dp), contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier
                .padding(start = 14.dp)
                .height(32.dp)
                .inset(16.dp)
                .padding(start = 22.dp, end = if (onPlus != null) 4.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedText(formatNumber(shown.value.toInt()), GameText.Label.copy(fontSize = 17.sp), outlineWidth = 2.dp, maxLines = 1)
            if (onPlus != null) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.size(24.dp).background(Brush.verticalGradient(listOf(Color(0xFF8DEB6F), Color(0xFF34B04A))), CircleShape)
                        .clickable { onPlus() },
                    contentAlignment = Alignment.Center,
                ) { Icon(GameIcon.PLUS, 14.dp) }
            }
        }
        if (gem) GemIcon(30.dp) else CoinIcon(32.dp)
    }
}

/** Short price label: 600, 1.2K, 2.5K, 8K. */
fun formatPrice(n: Int): String = when {
    n < 1000 -> "$n"
    n % 1000 == 0 -> "${n / 1000}K"
    else -> "%.1fK".format(n / 1000f)
}

fun formatNumber(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000f)
    n >= 10_000 -> "%.1fK".format(n / 1000f)
    else -> "%,d".format(n)
}

/** Three stars, the middle one larger and raised. */
@Composable
fun StarRow(stars: Int, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier.size(size * 3.4f, size * 1.15f)) {
        val r = this.size.height * 0.45f
        val y = this.size.height * 0.55f
        drawStar(Offset(this.size.width * 0.17f, y + r * 0.12f), r * 0.82f, stars >= 1, -12f)
        drawStar(Offset(this.size.width * 0.5f, y - r * 0.05f), r, stars >= 2)
        drawStar(Offset(this.size.width * 0.83f, y + r * 0.12f), r * 0.82f, stars >= 3, 12f)
    }
}

/** Modal game dialog: dim scrim, pop-in walnut panel with a maple ribbon title. */
@Composable
fun GameDialog(
    title: String,
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scale = remember { Animatable(0.6f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(160))
    }
    LaunchedEffect(Unit) { scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
    BackHandler(enabled = true) { onDismiss?.invoke() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f * alpha.value))
            .clickable(remember { MutableInteractionSource() }, indication = null) { onDismiss?.invoke() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier
                .padding(horizontal = 22.dp)
                .widthIn(max = 420.dp)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value }
                .clickable(remember { MutableInteractionSource() }, indication = null) {},
        ) {
            WoodPanel(Modifier.padding(top = 26.dp).fillMaxWidth(), padding = 18.dp) {
                Spacer(Modifier.height(26.dp))
                content()
            }
            Ribbon(title, Modifier.align(Alignment.TopCenter))
            if (onDismiss != null) {
                RoundButton(GameIcon.CLOSE, onDismiss, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = 10.dp), colors = ButtonStyles.Red, size = 40.dp)
            }
        }
    }
}

/** Maple banner with folded ends, used for dialog and section titles. */
@Composable
fun Ribbon(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(54.dp)
            .widthIn(min = 200.dp)
            .drawBehind {
                val h = size.height
                val w = size.width
                val fold = h * 0.35f
                drawRoundRect(Palette.Outline, Offset(-fold - 2.dp.toPx(), h * 0.28f - 2.dp.toPx()), Size(fold * 2 + 4.dp.toPx(), h * 0.62f + 4.dp.toPx()), CornerRadius(7.dp.toPx()))
                drawRoundRect(Palette.Outline, Offset(w - fold - 2.dp.toPx(), h * 0.28f - 2.dp.toPx()), Size(fold * 2 + 4.dp.toPx(), h * 0.62f + 4.dp.toPx()), CornerRadius(7.dp.toPx()))
                drawRoundRect(Color(0xFF9E1C5E), Offset(-fold, h * 0.28f), Size(fold * 2, h * 0.62f), CornerRadius(6.dp.toPx()))
                drawRoundRect(Color(0xFF9E1C5E), Offset(w - fold, h * 0.28f), Size(fold * 2, h * 0.62f), CornerRadius(6.dp.toPx()))
                drawRoundRect(Color.Black.copy(alpha = 0.3f), Offset(0f, 4.dp.toPx()), size, CornerRadius(14.dp.toPx()))
                drawRoundRect(Palette.Outline, cornerRadius = CornerRadius(14.dp.toPx()))
                drawRoundRect(UiArt.magenta, Offset(2.5.dp.toPx(), 2.5.dp.toPx()), Size(w - 5.dp.toPx(), h - 5.dp.toPx()), CornerRadius(12.dp.toPx()))
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.05f)), 0f, h * 0.5f),
                    Offset(8.dp.toPx(), 4.dp.toPx()), Size(w - 16.dp.toPx(), h * 0.38f), CornerRadius(10.dp.toPx()),
                )
            }
            .padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        OutlinedText(text, GameText.Heading.copy(fontSize = 24.sp), color = Color.White, maxLines = 1)
    }
}

/** Animated themed background: baked art plus drifting ambient particles. */
@Composable
fun GameBackdrop(theme: BoardTheme, modifier: Modifier = Modifier) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var art by remember(theme.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(theme.id, size) {
        if (size.width > 0 && size.height > 0) {
            art = withContext(Dispatchers.Default) { RenderCache.backdrop(theme, size.width, size.height).asImageBitmap() }
        }
    }
    val ambient = remember(theme.id) { AmbientLayer(theme.ambient, theme.bgGlow, theme.id.hashCode()) }
    val tick = remember { mutableLongStateOf(0L) }
    LaunchedEffect(ambient) {
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                ambient.update(dt)
                tick.longValue++
            }
        }
    }
    Canvas(modifier.fillMaxSize().onSizeChanged { size = it }) {
        tick.longValue
        val a = art
        if (a != null && a.width == this.size.width.toInt()) drawImage(a)
        else drawRect(Brush.verticalGradient(listOf(Color(theme.bgTop), Color(theme.bgBottom))))
        drawIntoCanvas { ambient.draw(it.nativeCanvas, this.size.width, this.size.height) }
    }
}

/** Small floating message that fades out on its own. */
@Composable
fun BoxScope.Toast(message: String?, onDone: () -> Unit) {
    if (message == null) return
    val a = remember(message) { Animatable(0f) }
    LaunchedEffect(message) {
        a.animateTo(1f, tween(180)); delay(1800); a.animateTo(0f, tween(300)); onDone()
    }
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .padding(top = 120.dp, start = 32.dp, end = 32.dp)
            .graphicsLayer { alpha = a.value; translationY = (1f - a.value) * -30f }
            .background(Palette.Outline.copy(alpha = 0.92f), RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Text(message, style = GameText.Body, color = Palette.Cream, textAlign = TextAlign.Center)
    }
}

/** Gentle breathing scale for call-to-action elements. */
@Composable
fun Modifier.breathing(enabled: Boolean = true, amount: Float = 0.04f): Modifier {
    if (!enabled) return this
    val t = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (isActive) withFrameNanos { t.longValue = it } }
    return this.graphicsLayer {
        val s = 1f + amount * kotlin.math.sin(t.longValue / 1e9f * 3.2f).toFloat()
        scaleX = s; scaleY = s
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    OutlinedText(text, GameText.Heading, modifier, brush = GoldBrush, outlineWidth = 2.5.dp)
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val pos by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.6f), label = "toggle")
    Box(
        modifier
            .size(64.dp, 34.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null) { app.sound.play(Sfx.BUTTON); onChange(!checked) }
            .drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Palette.Outline, cornerRadius = r)
                val track = if (checked) Brush.verticalGradient(listOf(Color(0xFF2E9E3A), Color(0xFF6FD35A))) else Brush.verticalGradient(listOf(Color(0xFF3A2A20), Color(0xFF5A4636)))
                drawRoundRect(track, Offset(2.dp.toPx(), 2.dp.toPx()), Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()), CornerRadius(size.height / 2 - 2.dp.toPx()))
                val d = size.height - 6.dp.toPx()
                val x = 3.dp.toPx() + (size.width - d - 6.dp.toPx()) * pos
                drawCircle(Color.Black.copy(alpha = 0.3f), d / 2, Offset(x + d / 2, size.height / 2 + 2.dp.toPx()))
                drawCircle(Brush.verticalGradient(listOf(Color.White, Color(0xFFD6E4FF))), d / 2, Offset(x + d / 2, size.height / 2))
            },
    )
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 14.dp, color: Brush = Brush.horizontalGradient(listOf(Color(0xFF8DEB6F), Color(0xFF34B04A)))) {
    Box(
        modifier.height(height).drawBehind {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(Palette.Outline, cornerRadius = r)
            drawRoundRect(Color(0xFF0E1550), Offset(2.dp.toPx(), 2.dp.toPx()), Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()), CornerRadius(size.height / 2 - 2.dp.toPx()))
            val w = (size.width - 4.dp.toPx()) * fraction.coerceIn(0f, 1f)
            if (w > 0f) {
                drawRoundRect(color, Offset(2.dp.toPx(), 2.dp.toPx()), Size(w, size.height - 4.dp.toPx()), CornerRadius(size.height / 2 - 2.dp.toPx()))
                drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(4.dp.toPx(), 3.dp.toPx()), Size((w - 4.dp.toPx()).coerceAtLeast(0f), (size.height - 6.dp.toPx()) * 0.4f), CornerRadius(4.dp.toPx()))
            }
        },
    )
}

@Composable
fun PopIn(delayMs: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val s = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); s.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) }
    Box(modifier.scale(s.value)) { content() }
}
