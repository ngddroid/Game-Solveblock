package com.ngstudio.solveblock.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ngstudio.solveblock.R
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.data.DayClock
import com.ngstudio.solveblock.data.Economy
import com.ngstudio.solveblock.data.LoginRewards
import com.ngstudio.solveblock.ui.components.CoinIcon
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameDialog
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.components.Icon
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.Toast
import com.ngstudio.solveblock.ui.components.WoodPanel
import com.ngstudio.solveblock.ui.components.breathing
import com.ngstudio.solveblock.ui.components.inset
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun DailyTab(onDaily: (Long) -> Unit) {
    val app = LocalApp.current
    val player by app.player.state.collectAsStateWithLifecycle()
    val today = DayClock.today()
    val scope = rememberCoroutineScope()
    var toast by remember { mutableStateOf<String?>(null) }
    var wheel by remember { mutableStateOf(false) }
    val doneToday = today in player.dailyDone

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            OutlinedText("DAILY", GameText.Title, brush = GoldBrush)
            Spacer(Modifier.height(10.dp))
            // Daily challenge
            WoodPanel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(GameIcon.DAILY, 40.dp, color = Color(0xFF7ED8FF))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        OutlinedText("Daily Challenge", GameText.Heading)
                        Text("#${DayClock.dailyIndex(today, app.levels.dailyCount)} · a fresh 5×5 or 6×6 puzzle every day", style = GameText.Small, color = Palette.Cream)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().inset().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(GameIcon.FLAME, 26.dp, color = Color(0xFFFF9A3C))
                    Text(" Streak ${if (player.dailyLastDay >= today - 1) player.dailyStreak else 0}", style = GameText.Body, color = Palette.Gold)
                    Spacer(Modifier.weight(1f))
                    CoinIcon(22.dp)
                    Text(" +${Economy.dailyCoins(player.dailyStreak + 1)}", style = GameText.Body, color = Palette.Cream)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (k in 6 downTo 0) {
                        val d = today - k
                        val done = d in player.dailyDone
                        Box(
                            Modifier.size(34.dp).drawBehind {
                                drawCircle(Palette.Outline)
                                drawCircle(if (done) Brush.verticalGradient(listOf(Color(0xFF8DEB6F), Color(0xFF2FA845))) else Brush.verticalGradient(listOf(Palette.WalnutLight, Palette.Walnut)), size.minDimension / 2 - 2.dp.toPx())
                                if (k == 0) drawCircle(Palette.Gold, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (done) Icon(GameIcon.CHECK, 18.dp) else Text(if (k == 0) "!" else "", style = GameText.Label, color = Palette.Cream)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (doneToday) {
                    GameButton("SOLVED TODAY", { onDaily(today) }, Modifier.fillMaxWidth(), colors = ButtonStyles.Blue, icon = GameIcon.CHECK, height = 52.dp)
                    Text("New puzzle in ${hoursLeft()}", style = GameText.Small, color = Palette.Cream.copy(alpha = 0.8f), modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.Center)
                } else {
                    GameButton("PLAY TODAY'S PUZZLE", { onDaily(today) }, Modifier.fillMaxWidth().breathing(amount = 0.03f), icon = GameIcon.PLAY, height = 56.dp, textStyle = GameText.Label.copy(fontSize = 19.sp))
                }
            }
            Spacer(Modifier.height(14.dp))
            // Login rewards
            WoodPanel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(GameIcon.GIFT, 36.dp, color = Color(0xFFFFB347))
                    Spacer(Modifier.width(10.dp))
                    OutlinedText("Daily Rewards", GameText.Heading)
                }
                Spacer(Modifier.height(10.dp))
                val claimedToday = player.loginLastDay == today
                val streakBroken = player.loginLastDay >= 0 && today - player.loginLastDay > 1
                val next = if (streakBroken) 0 else player.loginNextIndex
                val currentIdx = if (claimedToday) (player.loginNextIndex + 6) % 7 else next
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0 until 7) {
                        val claimed = if (claimedToday) i <= currentIdx else i < next
                        val isToday = i == currentIdx
                        Column(
                            Modifier.weight(1f).aspectRatio(0.62f).drawBehind {
                                val r = CornerRadius(10.dp.toPx())
                                drawRoundRect(Palette.Outline, cornerRadius = r)
                                val face = when {
                                    claimed -> Brush.verticalGradient(listOf(Color(0xFF8DEB6F), Color(0xFF2FA845)))
                                    isToday -> Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFF0A01A)))
                                    else -> Brush.verticalGradient(listOf(Palette.WalnutLight, Palette.Walnut))
                                }
                                drawRoundRect(face, Offset(2.dp.toPx(), 2.dp.toPx()), Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()), CornerRadius(8.dp.toPx()))
                            }.padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            Text("D${i + 1}", style = GameText.Small.copy(fontSize = 11.sp), color = Color.White)
                            if (claimed) Icon(GameIcon.CHECK, 18.dp) else CoinIcon(if (i == 6) 22.dp else 18.dp)
                            Text("${LoginRewards.coins[i]}", style = GameText.Small.copy(fontSize = 10.sp), color = Color.White, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                GameButton(
                    if (claimedToday) "COME BACK TOMORROW" else "CLAIM ${LoginRewards.coins[next]}",
                    {
                        scope.launch {
                            val idx = app.player.claimLogin(today)
                            if (idx >= 0) {
                                app.analytics.logEarnCoins(LoginRewards.coins[idx], "daily_login_day_${idx + 1}")
                                app.sound.play(if (idx == 6) Sfx.CHEST else Sfx.COIN)
                                toast = "+${LoginRewards.coins[idx]} coins!"
                            }
                        }
                    },
                    Modifier.fillMaxWidth(), enabled = !claimedToday, colors = ButtonStyles.Orange, height = 52.dp,
                    textStyle = GameText.Label.copy(fontSize = 18.sp), leading = if (claimedToday) null else ({ CoinIcon(24.dp) }),
                )
            }
            Spacer(Modifier.height(14.dp))
            // Lucky wheel
            WoodPanel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(GameIcon.WHEEL, 38.dp, color = Color(0xFFC79BFF))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        OutlinedText("Lucky Spin", GameText.Heading)
                        Text("Coins and hints — one free spin every day", style = GameText.Small, color = Palette.Cream)
                    }
                }
                Spacer(Modifier.height(12.dp))
                GameButton(
                    if (player.wheelLastDay != today) "SPIN FOR FREE" else "OPEN WHEEL", { wheel = true },
                    Modifier.fillMaxWidth().breathing(enabled = player.wheelLastDay != today, amount = 0.03f),
                    colors = ButtonStyles.Purple, icon = GameIcon.WHEEL, height = 54.dp, textStyle = GameText.Label.copy(fontSize = 19.sp),
                )
            }
            Spacer(Modifier.height(90.dp))
        }
        Toast(toast) { toast = null }
    }
    if (wheel) WheelDialog { wheel = false }
}

private fun hoursLeft(): String {
    val ms = DayClock.millisToNextDay()
    val h = ms / 3_600_000
    val m = (ms / 60_000) % 60
    return "${h}h ${m}m"
}

@Composable
private fun WheelDialog(onClose: () -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val player by app.player.state.collectAsStateWithLifecycle()
    val today = DayClock.today()
    val free = player.wheelLastDay != today
    val rotation = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Economy.WheelPrize?>(null) }
    val scope = rememberCoroutineScope()
    val prizes = Economy.wheel
    val seg = 360f / prizes.size
    val typeface = remember { ResourcesCompat.getFont(context, R.font.lilita_one) ?: Typeface.DEFAULT_BOLD }
    val textPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textAlign = Paint.Align.CENTER; color = android.graphics.Color.WHITE } }
    val strokePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; color = Palette.Outline.toArgb(); strokeJoin = Paint.Join.ROUND } }

    LaunchedEffect(Unit) {
        var lastSeg = 0
        snapshotFlow { (rotation.value / seg).toInt() }.collect { s -> if (s != lastSeg) { lastSeg = s; if (spinning) app.sound.play(Sfx.TICK, 0.8f, 0.9f + Random.nextFloat() * 0.2f) } }
    }

    fun spin() {
        if (spinning) return
        spinning = true
        result = null
        val total = prizes.sumOf { it.weight }
        var roll = Random.nextInt(total)
        var idx = 0
        for ((i, p) in prizes.withIndex()) { roll -= p.weight; if (roll < 0) { idx = i; break } }
        val current = rotation.value
        val targetMod = ((-idx * seg) % 360f + 360f) % 360f
        val jitter = (Random.nextFloat() - 0.5f) * seg * 0.6f
        val base = current - (current % 360f) + 360f * 6
        val final = base + targetMod + jitter
        scope.launch {
            if (free) app.player.markWheelSpun(today)
            rotation.animateTo(final, tween(4300, easing = CubicBezierEasing(0.12f, 0.75f, 0.12f, 1f)))
            val prize = prizes[idx]
            if (prize.coins > 0) {
                app.player.addCoins(prize.coins)
                app.analytics.logEarnCoins(prize.coins, "lucky_wheel")
            }
            if (prize.hints > 0) app.player.addFreeHints(prize.hints)
            app.sound.play(Sfx.UNLOCK)
            app.haptics.success()
            result = prize
            spinning = false
        }
    }

    GameDialog("LUCKY SPIN", onDismiss = { if (!spinning) onClose() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize(0.94f)) {
                val r = size.minDimension / 2
                val c = center
                drawCircle(Color.Black.copy(alpha = 0.45f), r, c + Offset(0f, 6.dp.toPx()))
                drawCircle(Brush.linearGradient(listOf(Palette.BrassLight, Palette.Brass, Palette.BrassDark), Offset.Zero, Offset(size.width, size.height)), r, c)
                val inner = r * 0.88f
                rotate(rotation.value, c) {
                    for ((i, p) in prizes.withIndex()) {
                        val start = -90f - seg / 2 + i * seg
                        val col = Color(p.color)
                        drawArc(
                            Brush.radialGradient(listOf(col.copy(alpha = 0.75f), col), c, inner),
                            start, seg, true, Offset(c.x - inner, c.y - inner), Size(inner * 2, inner * 2),
                        )
                        drawArc(Palette.Outline.copy(alpha = 0.5f), start, seg, true, Offset(c.x - inner, c.y - inner), Size(inner * 2, inner * 2), style = Stroke(2.dp.toPx()))
                    }
                    drawIntoCanvas { canvas ->
                        val cv = canvas.nativeCanvas
                        for ((i, p) in prizes.withIndex()) {
                            val ang = Math.toRadians((-90f + i * seg).toDouble())
                            val tx = c.x + (cos(ang) * inner * 0.66f).toFloat()
                            val ty = c.y + (sin(ang) * inner * 0.66f).toFloat()
                            cv.save()
                            cv.rotate(i * seg, tx, ty)
                            val ts = if (p.label.length > 4) inner * 0.13f else inner * 0.2f
                            textPaint.textSize = ts; strokePaint.textSize = ts; strokePaint.strokeWidth = ts * 0.22f
                            cv.drawText(p.label, tx, ty + ts * 0.35f, strokePaint)
                            cv.drawText(p.label, tx, ty + ts * 0.35f, textPaint)
                            cv.restore()
                        }
                    }
                }
                // Bulbs around the rim.
                for (k in 0 until 16) {
                    val a = Math.toRadians(k * 22.5)
                    val on = ((rotation.value / 20f).toInt() + k) % 2 == 0 || !spinning
                    val pos = Offset(c.x + (cos(a) * r * 0.94f).toFloat(), c.y + (sin(a) * r * 0.94f).toFloat())
                    drawCircle(if (on) Color(0xFFFFF6C2) else Color(0xFF8A6420), r * 0.035f, pos)
                }
                drawCircle(Brush.radialGradient(listOf(Palette.BrassLight, Palette.BrassDark), c, r * 0.16f), r * 0.14f, c)
                drawCircle(Palette.Outline, r * 0.14f, c, style = Stroke(2.dp.toPx()))
                // Pointer.
                val pointer = Path().apply {
                    moveTo(c.x, c.y - r * 0.74f)
                    lineTo(c.x - r * 0.1f, c.y - r * 1.02f)
                    lineTo(c.x + r * 0.1f, c.y - r * 1.02f)
                    close()
                }
                drawPath(pointer, Palette.Outline, style = Stroke(5.dp.toPx()))
                drawPath(pointer, Brush.verticalGradient(listOf(Color(0xFFFF8A78), Color(0xFFE0392B)), c.y - r, c.y - r * 0.74f))
            }
        }
        Spacer(Modifier.height(8.dp))
        val res = result
        if (res != null) {
            OutlinedText(if (res.coins > 0) "+${res.coins} COINS!" else "+${res.hints} FREE HINT${if (res.hints > 1) "S" else ""}!", GameText.Title, Modifier.align(Alignment.CenterHorizontally), brush = GoldBrush)
            Spacer(Modifier.height(10.dp))
        }
        when {
            spinning -> GameButton("SPINNING…", {}, Modifier.fillMaxWidth(), enabled = false)
            player.wheelLastDay != today -> GameButton("SPIN!", { spin() }, Modifier.fillMaxWidth().breathing(), colors = ButtonStyles.Purple, icon = GameIcon.WHEEL)
            app.ads.isAvailable -> GameButton("SPIN AGAIN", { app.ads.showRewarded("extra_spin") { ok -> if (ok) spin() } }, Modifier.fillMaxWidth(), colors = ButtonStyles.Orange, icon = GameIcon.AD)
            else -> GameButton("NEXT FREE SPIN IN ${hoursLeft()}", onClose, Modifier.fillMaxWidth(), colors = ButtonStyles.Blue, textStyle = GameText.Label.copy(fontSize = 16.sp))
        }
    }
}
