package com.ngstudio.solveblock.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Music
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.data.Economy
import com.ngstudio.solveblock.data.MechanicIntro
import com.ngstudio.solveblock.engine.Dir
import com.ngstudio.solveblock.engine.Mechanic
import com.ngstudio.solveblock.engine.Tile
import com.ngstudio.solveblock.render.RenderCache
import com.ngstudio.solveblock.render.Themes
import com.ngstudio.solveblock.render.TileAtlas
import com.ngstudio.solveblock.ui.components.CoinIcon
import com.ngstudio.solveblock.ui.components.CurrencyChip
import com.ngstudio.solveblock.ui.components.GameBackdrop
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameDialog
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.GemIcon
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.components.Icon
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.RoundButton
import com.ngstudio.solveblock.ui.components.StarRow
import com.ngstudio.solveblock.ui.components.Toast
import com.ngstudio.solveblock.ui.components.Toggle
import com.ngstudio.solveblock.ui.components.WoodPanel
import com.ngstudio.solveblock.ui.components.breathing
import com.ngstudio.solveblock.ui.components.drawStar
import com.ngstudio.solveblock.ui.components.inset
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

interface GameNav {
    fun back()
    fun next(level: Int)
    fun levels()
    fun home()
}

@Composable
fun GameScreen(mode: GameMode, nav: GameNav) {
    val app = LocalApp.current
    val vm: GameViewModel = viewModel(key = mode.toString()) { GameViewModel(app, mode) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val player by app.player.state.collectAsStateWithLifecycle()
    val theme = Themes.board(player.board)
    LaunchedEffect(Unit) { app.sound.playMusic(Music.GAME) }

    val controller = if (ui.loading) null else vm.controller
    val scene = remember(controller, theme.id, player.ball, player.trail) {
        controller?.let {
            BoardScene(
                it, theme, Themes.ball(player.ball), Themes.trail(player.trail), app.sound, app.haptics,
                pathGlow = player.settings.pathGlow && !ui.daily, fastBall = player.settings.fastBall, listener = vm,
            ).also { s -> vm.attach(s) }
        }
    }

    BackHandler(enabled = ui.win == null && !ui.paused && ui.intro == null) { vm.setPaused(true) }

    Box(Modifier.fillMaxSize()) {
        GameBackdrop(theme)
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(GameIcon.BACK, nav::back, size = 46.dp)
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OutlinedText(ui.title, GameText.Title, brush = GoldBrush, maxLines = 1)
                    Text(ui.subtitle, style = GameText.Small, color = Palette.Cream.copy(alpha = 0.8f), maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                CurrencyChip(player.coins)
            }
            Spacer(Modifier.height(10.dp))
            MovesPlaque(ui.moves, ui.par)
            if (ui.tutorial != null) {
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .background(Brush.verticalGradient(listOf(Palette.MapleLight, Palette.Maple)), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(ui.tutorial!!, style = GameText.Body.copy(fontSize = 15.sp), color = Palette.Ink, textAlign = TextAlign.Center)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (scene != null) BoardView(scene, Modifier.fillMaxWidth().aspectRatio(1f))
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top,
            ) {
                ToolButton(GameIcon.UNDO, "Undo", ui.canUndo && !ui.rolling, ButtonStyles.Blue) { vm.undo() }
                ToolButton(GameIcon.RESTART, "Restart", ui.moves > 0 && !ui.rolling, ButtonStyles.Purple) { vm.restart() }
                ToolButton(
                    GameIcon.HINT, "Hint", !ui.rolling && !ui.hintBusy, ButtonStyles.Orange,
                    badge = if (player.freeHints > 0) "${player.freeHints}" else "${Economy.HINT_COST}",
                ) { vm.hint() }
                ToolButton(GameIcon.PAUSE, "Pause", true, ButtonStyles.Green) { vm.setPaused(true) }
            }
        }

        Toast(ui.toast) { vm.clearToast() }

        ui.intro?.let { IntroDialog(it, theme.id) { vm.dismissIntro() } }
        if (ui.paused) PauseDialog(vm, nav)
        ui.win?.let { WinDialog(it, ui, vm, nav) }
    }
}

@Composable
private fun MovesPlaque(moves: Int, par: Int) {
    val preview = if (moves == 0) 3 else Economy.stars(moves, par)
    WoodPanel(Modifier.fillMaxWidth(), corner = 18.dp, padding = 8.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).inset().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("MOVES", style = GameText.Small, color = Palette.MapleLight)
                OutlinedText("$moves", GameText.Heading, outlineWidth = 2.dp)
            }
            StarRow(preview, Modifier.padding(horizontal = 10.dp), size = 26.dp)
            Column(Modifier.weight(1f).inset().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("PAR", style = GameText.Small, color = Palette.MapleLight)
                OutlinedText("$par", GameText.Heading, brush = GoldBrush, outlineWidth = 2.dp)
            }
        }
    }
}

@Composable
private fun ToolButton(icon: GameIcon, label: String, enabled: Boolean, colors: com.ngstudio.solveblock.ui.theme.ButtonColors, badge: String? = null, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(icon, onClick, colors = colors, size = 58.dp, enabled = enabled, badge = badge)
        OutlinedText(label, GameText.Label.copy(fontSize = 13.sp), outlineWidth = 2.dp, maxLines = 1)
    }
}

@Composable
private fun PauseDialog(vm: GameViewModel, nav: GameNav) {
    val app = LocalApp.current
    val player by app.player.state.collectAsStateWithLifecycle()
    GameDialog("PAUSED", onDismiss = { vm.setPaused(false) }) {
        GameButton("RESUME", { vm.setPaused(false) }, Modifier.fillMaxWidth(), icon = GameIcon.PLAY)
        Spacer(Modifier.height(10.dp))
        GameButton("RESTART", { vm.restart() }, Modifier.fillMaxWidth(), colors = ButtonStyles.Orange, icon = GameIcon.RESTART)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GameButton("LEVELS", { vm.setPaused(false); nav.levels() }, Modifier.weight(1f), colors = ButtonStyles.Blue, icon = GameIcon.LEVELS, textStyle = GameText.Label.copy(fontSize = 17.sp))
            GameButton("HOME", { vm.setPaused(false); nav.home() }, Modifier.weight(1f), colors = ButtonStyles.Purple, icon = GameIcon.HOME, textStyle = GameText.Label.copy(fontSize = 17.sp))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().inset().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(GameIcon.SOUND, 26.dp)
            Spacer(Modifier.width(8.dp))
            Toggle(player.settings.sfx, { v -> app.scope.launchSettings { app.player.updateSettings(player.settings.copy(sfx = v)) } })
            Spacer(Modifier.weight(1f))
            Icon(GameIcon.MUSIC, 26.dp)
            Spacer(Modifier.width(8.dp))
            Toggle(player.settings.music, { v -> app.scope.launchSettings { app.player.updateSettings(player.settings.copy(music = v)) } })
        }
    }
}

fun kotlinx.coroutines.CoroutineScope.launchSettings(block: suspend () -> Unit) {
    launch { block() }
}

@Composable
private fun IntroDialog(info: MechanicIntro.Info, themeId: String, onDone: () -> Unit) {
    val theme = Themes.board(themeId)
    val images = remember(info.flag, themeId) {
        val atlas = RenderCache.atlas(theme, 200)
        val t = when (info.flag) {
            Mechanic.GEM -> Tile.make(Tile.H)
            Mechanic.CROSS -> Tile.make(Tile.CROSS)
            Mechanic.PORTAL -> Tile.make(Tile.PORTAL, fixed = true)
            Mechanic.ROTATOR -> Tile.make(Tile.NE, fixed = true, rotator = true)
            Mechanic.ONEWAY -> Tile.make(Tile.ONEWAY, dir = Dir.E, fixed = true)
            else -> Tile.make(Tile.H, glide = true)
        }
        val base = atlas.get(TileAtlas.keyOf(t, 1)).asImageBitmap()
        val disk = if (Tile.isRotator(t)) atlas.get(TileAtlas.diskKeyOf(t)).asImageBitmap() else null
        base to disk
    }
    val wobble = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            wobble.animateTo(if (info.flag == Mechanic.ROTATOR) wobble.value + 90f else 1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow))
            delay(900)
            if (info.flag != Mechanic.ROTATOR) { wobble.animateTo(0f, tween(400)); delay(500) }
        }
    }
    GameDialog("NEW: ${info.title.uppercase()}", onDismiss = onDone) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(130.dp).graphicsLayer {
                if (info.flag != Mechanic.ROTATOR) { val s = 1f + 0.06f * wobble.value; scaleX = s; scaleY = s }
            }) {
                Image(images.first, null, Modifier.fillMaxSize())
                images.second?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { rotationZ = wobble.value }) }
                if (info.flag == Mechanic.GEM) GemIcon(40.dp, Modifier.align(Alignment.Center))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(info.text, style = GameText.Body.copy(fontSize = 16.sp), color = Palette.Cream, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        GameButton("GOT IT!", onDone, Modifier.fillMaxWidth(), icon = GameIcon.CHECK)
    }
}

@Composable
private fun WinDialog(win: WinResult, ui: GameUi, vm: GameViewModel, nav: GameNav) {
    val app = LocalApp.current
    val starScale = remember { List(3) { Animatable(0f) } }
    val coins = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        app.sound.play(Sfx.WIN)
        delay(250)
        // Stars stamp in with overlapping bounces (each one doesn't wait for the previous to settle),
        // so the reward count is visible within about a second.
        for (i in 0 until 3) {
            if (i < win.stars) {
                app.sound.play(listOf(Sfx.STAR1, Sfx.STAR2, Sfx.STAR3)[i])
                app.haptics.click()
            }
            launch { starScale[i].animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)) }
            delay(220)
        }
        delay(150)
        if (win.total > 0) {
            app.sound.play(Sfx.COIN)
            coins.animateTo(win.total.toFloat(), tween(700))
            if (win.chestCoins > 0) app.sound.play(Sfx.CHEST)
        }
    }
    val title = when {
        ui.daily -> "DAILY DONE!"
        win.stars == 3 -> "PERFECT!"
        win.stars == 2 -> "GREAT!"
        else -> "SOLVED!"
    }
    GameDialog(title, onDismiss = null) {
        Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
            com.ngstudio.solveblock.ui.components.Sunburst(Modifier.requiredSize(250.dp), alpha = 0.3f)
            androidx.compose.foundation.Canvas(Modifier.size(260.dp, 96.dp)) {
                val r = size.height * 0.42f
                val y = size.height * 0.55f
                val xs = floatArrayOf(size.width * 0.2f, size.width * 0.5f, size.width * 0.8f)
                for (i in 0 until 3) {
                    val k = starScale[i].value
                    val rr = (if (i == 1) r else r * 0.8f)
                    val yy = if (i == 1) y - r * 0.12f else y + r * 0.1f
                    drawStar(androidx.compose.ui.geometry.Offset(xs[i], yy), rr, false, (i - 1) * 12f)
                    if (i < win.stars && k > 0f) {
                        drawStar(androidx.compose.ui.geometry.Offset(xs[i], yy), rr * (2.2f - 1.2f * k).coerceAtLeast(0.01f) * k.coerceAtMost(1f), true, (i - 1) * 12f + (1f - k) * 120f)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Text("Moves ${win.moves}  ·  Par ${win.par}", style = GameText.Body, color = Palette.Cream)
            if (win.newBest) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.background(Palette.Emerald, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp)) {
                    Text("NEW BEST", style = GameText.Small, color = Palette.Ink)
                }
            }
        }
        if (ui.daily && win.dailyStreak > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(GameIcon.FLAME, 22.dp, color = Color(0xFFFF9A3C))
                Text(" ${win.dailyStreak}-day streak!", style = GameText.Body, color = Palette.Gold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().inset().padding(12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoinIcon(34.dp)
            Spacer(Modifier.width(8.dp))
            OutlinedText("+${coins.value.toInt() * (if (win.doubled) 2 else 1)}", GameText.Title, brush = GoldBrush)
            if (win.gems > 0) {
                Spacer(Modifier.width(18.dp))
                GemIcon(28.dp)
                Spacer(Modifier.width(6.dp))
                OutlinedText("×${win.gems}", GameText.Heading)
            }
        }
        if (win.chestCoins > 0 || win.gemCoins > 0) {
            Text(
                listOfNotNull(
                    if (win.gemCoins > 0) "Gems +${win.gemCoins}" else null,
                    if (win.chestCoins > 0) "Chapter chest +${win.chestCoins}" else null,
                ).joinToString("  ·  "),
                style = GameText.Small, color = Palette.MapleLight, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        if (!win.firstClear && win.total == 0 && !ui.daily) {
            Text("Replay rewards come from beating your star score", style = GameText.Small, color = Palette.MapleLight, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        Spacer(Modifier.height(16.dp))
        if (ui.hasNext) {
            GameButton("NEXT LEVEL", { nav.next(ui.levelNumber + 1) }, Modifier.fillMaxWidth().breathing(), icon = GameIcon.PLAY, height = 62.dp)
        } else {
            GameButton("CONTINUE", { nav.back() }, Modifier.fillMaxWidth().breathing(), icon = GameIcon.CHECK, height = 62.dp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(GameIcon.RESTART, { vm.restart() }, colors = ButtonStyles.Purple, size = 54.dp)
            RoundButton(GameIcon.LEVELS, { if (ui.daily) nav.back() else nav.levels() }, colors = ButtonStyles.Blue, size = 54.dp)
            RoundButton(GameIcon.HOME, { nav.home() }, colors = ButtonStyles.Wood, size = 54.dp)
            if (app.ads.isAvailable && win.total > 0 && !win.doubled) {
                GameButton("×2", { vm.doubleReward() }, Modifier.width(96.dp), colors = ButtonStyles.Orange, icon = GameIcon.AD, height = 50.dp)
            }
        }
    }
}
