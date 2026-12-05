package com.ngstudio.solveblock.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Music
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.engine.Dir
import com.ngstudio.solveblock.engine.Level
import com.ngstudio.solveblock.engine.Move
import com.ngstudio.solveblock.engine.Tile
import com.ngstudio.solveblock.engine.Trace
import com.ngstudio.solveblock.game.BoardScene
import com.ngstudio.solveblock.game.BoardView
import com.ngstudio.solveblock.game.GameController
import com.ngstudio.solveblock.render.BallPainter
import com.ngstudio.solveblock.render.RenderCache
import com.ngstudio.solveblock.render.Themes
import com.ngstudio.solveblock.render.TileAtlas
import com.ngstudio.solveblock.ui.components.CoinIcon
import com.ngstudio.solveblock.ui.components.GameBackdrop
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.GemIcon
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.ProgressBar
import com.ngstudio.solveblock.ui.components.StarRow
import com.ngstudio.solveblock.ui.components.UiArt
import com.ngstudio.solveblock.ui.components.WoodPanel
import com.ngstudio.solveblock.ui.components.breathing
import com.ngstudio.solveblock.ui.components.inset
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/** A marble spinning in place, for showcases (home, shop, onboarding). */
@Composable
fun BallShowcase(skinId: String, size: Dp, modifier: Modifier = Modifier, speed: Float = 1f) {
    val painter = remember(skinId) { BallPainter(Themes.ball(skinId)) }
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) withFrameNanos { now -> if (last != 0L) t.floatValue += (now - last) / 1e9f; last = now }
    }
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension * 0.36f
        val time = t.floatValue
        drawIntoCanvas { painter.draw(it.nativeCanvas, center.x, center.y - r * 0.08f, r, time * r * 1.4f * speed, time * r * 0.35f * speed, time = time) }
    }
}

@Composable
fun GameLogo(modifier: Modifier = Modifier, big: Boolean = true) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedText("SOLVE", GameText.Hero.copy(fontSize = if (big) 58.sp else 40.sp, letterSpacing = 3.sp), brush = GoldBrush, outlineWidth = 4.dp)
        OutlinedText("BLOCK", GameText.Hero.copy(fontSize = if (big) 46.sp else 32.sp, letterSpacing = 8.sp), color = Palette.MapleLight, outlineWidth = 4.dp, modifier = Modifier.graphicsLayer { translationY = -14f })
    }
}

/** Animated splash: tiles slide into a groove, the marble rolls home, while assets load. */
@Composable
fun SplashScreen(onDone: (onboarded: Boolean) -> Unit) {
    val app = LocalApp.current
    val theme = Themes.board("royal")
    var progress by remember { mutableFloatStateOf(0.05f) }
    val shownProgress by animateFloatAsState(progress, tween(400), label = "load")
    var tiles by remember { mutableStateOf<List<ImageBitmap>?>(null) }
    val painter = remember { BallPainter(Themes.ball("ruby")) }
    val logo = remember { Animatable(0f) }
    var clock by remember { mutableFloatStateOf(0f) }
    var tilesAt by remember { mutableFloatStateOf(-1f) }

    LaunchedEffect(Unit) { logo.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow)) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) withFrameNanos { now -> if (last != 0L) clock += (now - last) / 1e9f; last = now }
    }
    LaunchedEffect(Unit) {
        val started = System.currentTimeMillis()
        tiles = withContext(Dispatchers.Default) {
            val atlas = RenderCache.atlas(theme, 220)
            progress = 0.3f
            listOf(
                Tile.make(Tile.START, dir = Dir.E, fixed = true), Tile.make(Tile.H), Tile.make(Tile.H, fixed = true), Tile.make(Tile.GOAL, dir = Dir.W, fixed = true),
            ).mapIndexed { i, t -> atlas.get(TileAtlas.keyOf(t, i)).asImageBitmap() }
        }
        tilesAt = clock
        progress = 0.45f
        withContext(Dispatchers.Default) { UiArt.warm() }
        progress = 0.6f
        app.warmUp()
        progress = 0.8f
        val p = app.player.state.value
        withContext(Dispatchers.Default) {
            val tex = RenderCache.textures(Themes.board(p.board))
            tex.tile; tex.stone; tex.frame; tex.well
        }
        progress = 1f
        app.sound.playMusic(Music.MENU)
        val elapsed = System.currentTimeMillis() - started
        delay(max(0L, 2700L - elapsed))
        // Let the marble finish its roll into the hole before leaving.
        while (tilesAt < 0f || clock - tilesAt < 2.6f) delay(50)
        onDone(p.onboardingDone)
    }

    Box(Modifier.fillMaxSize()) {
        GameBackdrop(theme)
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.weight(1f))
            GameLogo(Modifier.graphicsLayer { scaleX = logo.value; scaleY = logo.value; alpha = min(1f, logo.value * 1.5f) })
            Spacer(Modifier.height(28.dp))
            Canvas(Modifier.fillMaxWidth(0.86f).aspectRatio(4f)) {
                val list = tiles ?: return@Canvas
                val cell = size.width / 4f
                val t0 = tilesAt
                if (t0 < 0f) return@Canvas
                val t = clock - t0
                val px = cell.toInt()
                for (k in 0 until 4) {
                    val local = ((t - k * 0.12f) / 0.45f).coerceIn(0f, 1f)
                    val e = if (local >= 1f) 1f else 1f + 2.4f * (local - 1f) * (local - 1f) * (local - 1f) + 1.4f * (local - 1f) * (local - 1f)
                    val y = (1f - e) * cell * 1.6f
                    val a = local.coerceIn(0f, 1f)
                    drawImage(list[k], dstOffset = IntOffset((k * cell).toInt(), y.toInt()), dstSize = IntSize(px, px), alpha = a)
                }
                // Marble rolls from the launcher into the hole.
                val rollStart = 1.0f
                val rollT = ((t - rollStart) / 0.9f).coerceIn(0f, 1f)
                val ease = rollT * rollT * (3 - 2 * rollT)
                val x = cell * 0.5f + ease * cell * 3f
                val dropT = ((t - rollStart - 0.9f) / 0.4f).coerceIn(0f, 1f)
                val r = cell * 0.17f * (1f - 0.6f * dropT)
                if (dropT < 1f && t > 0.4f) {
                    drawIntoCanvas { painter.draw(it.nativeCanvas, x, cell / 2, r, x, 0f, alpha = 1f - dropT * dropT, drawShadow = dropT == 0f, time = t) }
                }
                if (dropT >= 1f) {
                    val glow = ((t - rollStart - 1.3f) / 0.6f).coerceIn(0f, 1f)
                    drawCircle(
                        Brush.radialGradient(listOf(Palette.Emerald.copy(alpha = 0.7f * (1f - glow)), Color.Transparent), center = Offset(cell * 3.5f, cell / 2), radius = cell * (0.4f + glow * 0.6f)),
                        radius = cell * (0.4f + glow * 0.6f), center = Offset(cell * 3.5f, cell / 2),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            ProgressBar(shownProgress, Modifier.fillMaxWidth(0.7f), height = 16.dp, color = Brush.horizontalGradient(listOf(Palette.BrassLight, Palette.Brass, Palette.Gold)))
            Spacer(Modifier.height(8.dp))
            Text("Polishing the marbles…", style = GameText.Small, color = Palette.Cream.copy(alpha = 0.75f))
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Four-page first-run introduction. There is deliberately no Skip button. */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { 4 }
    var solved by remember { mutableStateOf(false) }
    val theme = Themes.board("royal")
    BackHandler(enabled = pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
    LaunchedEffect(Unit) {
        app.sound.playMusic(Music.MENU)
        app.analytics.logTutorialBegin()
    }

    Box(Modifier.fillMaxSize()) {
        GameBackdrop(theme)
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            GameLogo(big = false)
            HorizontalPager(
                pager, Modifier.weight(1f).fillMaxWidth(),
                userScrollEnabled = pager.currentPage != 1 || solved,
            ) { page ->
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (page) {
                        0 -> {
                            Box(contentAlignment = Alignment.Center) {
                                com.ngstudio.solveblock.ui.components.Sunburst(Modifier.size(280.dp), alpha = 0.3f)
                                BallShowcase("ruby", 190.dp)
                            }
                            PageText("Welcome to the Workshop", "A cozy puzzle of wood, brass and one very curious glass marble.")
                        }
                        1 -> {
                            TutorialBoard(Modifier.fillMaxWidth(0.82f).aspectRatio(1f)) { solved = true }
                            PageText(if (solved) "Brilliant!" else "Try it: slide to connect", if (solved) "That's all it takes. Every level is a new route to open." else "Drag the wooden tile up so the groove runs from the launcher to the hole.")
                        }
                        2 -> {
                            StarsIllustration()
                            PageText("Beat the par", "Solve in the fewest moves for 3 stars. Roll over gems for bonus coins.")
                        }
                        else -> {
                            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                                for (id in listOf("ruby", "gold", "galaxy", "emerald")) BallShowcase(id, 86.dp, speed = 0.7f)
                            }
                            Spacer(Modifier.height(12.dp))
                            ThemeSwatches()
                            PageText("Make it yours", "Earn coins to unlock balls, boards and trails. 10,000 levels are waiting!")
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until 4) {
                    val active = pager.currentPage == i
                    Box(
                        Modifier.size(if (active) 28.dp else 12.dp, 12.dp)
                            .background(if (active) GoldBrush else Brush.linearGradient(listOf(Palette.WalnutHighlight, Palette.WalnutHighlight)), CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            val last = pager.currentPage == 3
            GameButton(
                text = if (last) "LET'S PLAY!" else "NEXT",
                onClick = {
                    if (last) {
                        scope.launch {
                            app.player.setOnboardingDone(true)
                            app.analytics.logTutorialComplete()
                            onFinish()
                        }
                    } else {
                        scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    }
                },
                modifier = Modifier.fillMaxWidth(0.78f).breathing(enabled = last || (pager.currentPage == 1 && solved)),
                enabled = pager.currentPage != 1 || solved,
                icon = if (last) GameIcon.PLAY else null,
                height = 60.dp,
            )
        }
    }
}

@Composable
private fun PageText(title: String, body: String) {
    Spacer(Modifier.height(22.dp))
    OutlinedText(title, GameText.Title, brush = GoldBrush, textAlign = TextAlign.Center)
    Spacer(Modifier.height(10.dp))
    Text(body, style = GameText.Body.copy(fontSize = 16.sp), color = Palette.Cream, textAlign = TextAlign.Center)
}

/** The interactive 3×3 practice board on onboarding page 2. */
@Composable
private fun TutorialBoard(modifier: Modifier, onSolved: () -> Unit) {
    val app = LocalApp.current
    val theme = Themes.board("royal")
    val scene = remember {
        val n = 3
        val cells = IntArray(9) { Tile.make(Tile.BLOCK, fixed = true) }
        cells[0] = Tile.make(Tile.START, dir = Dir.E, fixed = true)
        cells[1] = Tile.EMPTY
        cells[2] = Tile.make(Tile.GOAL, dir = Dir.W, fixed = true)
        cells[4] = Tile.make(Tile.H, gem = true)
        cells[7] = Tile.EMPTY
        val move = Move.slide(4, 1, Dir.N)
        val level = Level(0, n, cells, 1, intArrayOf(move), 0, 0)
        val controller = GameController(level)
        BoardScene(
            controller, theme, Themes.ball("ruby"), Themes.trail("sparkle"), app.sound, app.haptics, pathGlow = true, fastBall = false,
            listener = object : BoardScene.Listener {
                override fun onMoved() {}
                override fun onRollStarted() {}
                override fun onGem(cell: Int) {}
                override fun onRollFinished(trace: Trace) { onSolved() }
            },
        ).also { it.guideMove = move }
    }
    BoardView(scene, modifier)
}

@Composable
private fun StarsIllustration() {
    var stars by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (isActive) {
            for (s in 1..3) { delay(450); stars = s.toFloat() }
            delay(1400); stars = 0f
        }
    }
    WoodPanel(Modifier.width(260.dp), padding = 14.dp) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { StarRow(stars.toInt(), size = 40.dp) }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().inset().padding(10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            OutlinedText("MOVES 5", GameText.Label)
            OutlinedText("PAR 5", GameText.Label, brush = GoldBrush)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            GemIcon(30.dp); Spacer(Modifier.width(6.dp)); OutlinedText("+5", GameText.Heading)
            Spacer(Modifier.width(18.dp))
            CoinIcon(30.dp); Spacer(Modifier.width(6.dp)); OutlinedText("+25", GameText.Heading, brush = GoldBrush)
        }
    }
}

@Composable
private fun ThemeSwatches() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (b in Themes.boards.take(6)) {
            Box(
                Modifier.size(38.dp).background(
                    Brush.linearGradient(listOf(Color(b.tile.light), Color(b.tile.mid), Color(b.stone.mid))),
                    androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                ),
            )
        }
    }
}
