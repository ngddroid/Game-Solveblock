package com.ngstudio.solveblock.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Music
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.data.Achievements
import com.ngstudio.solveblock.data.DayClock
import com.ngstudio.solveblock.data.TOTAL_LEVELS
import com.ngstudio.solveblock.data.Worlds
import com.ngstudio.solveblock.render.Themes
import com.ngstudio.solveblock.engine.Dir
import com.ngstudio.solveblock.engine.Level
import com.ngstudio.solveblock.engine.Tile
import com.ngstudio.solveblock.engine.Trace
import com.ngstudio.solveblock.game.BoardScene
import com.ngstudio.solveblock.game.BoardView
import com.ngstudio.solveblock.game.GameController
import com.ngstudio.solveblock.ui.Tabs
import com.ngstudio.solveblock.ui.components.Badge
import com.ngstudio.solveblock.ui.components.CurrencyChip
import com.ngstudio.solveblock.ui.components.GameBackdrop
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameDialog
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.components.Icon
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.RoundButton
import com.ngstudio.solveblock.ui.components.UiArt
import com.ngstudio.solveblock.ui.components.WoodPanel
import com.ngstudio.solveblock.ui.components.breathing
import com.ngstudio.solveblock.ui.components.drawStar
import com.ngstudio.solveblock.ui.components.formatNumber
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
fun MainShell(
    initialTab: Int,
    pendingTab: Int? = null,
    onConsumePendingTab: () -> Unit = {},
    onRequestNotificationPermission: ((Boolean) -> Unit) -> Unit = { it(true) },
    onPlay: (Int) -> Unit,
    onDaily: (Long) -> Unit,
    onSettings: () -> Unit,
) {
    val app = LocalApp.current
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var showExitDialog by remember { mutableStateOf(false) }
    val player by app.player.state.collectAsStateWithLifecycle()
    val version by app.progress.version.collectAsStateWithLifecycle()
    val theme = Themes.board(player.board)
    LaunchedEffect(Unit) { app.sound.playMusic(Music.MENU) }
    LaunchedEffect(pendingTab) {
        if (pendingTab != null) {
            tab = pendingTab
            onConsumePendingTab()
        }
    }
    LaunchedEffect(player.loaded, player.notificationPrompted) {
        if (player.loaded && !player.notificationPrompted && player.settings.notifications) {
            app.player.setNotificationPrompted(true)
            onRequestNotificationPermission { granted ->
                if (!granted) {
                    app.scope.launch { app.player.updateSettings(player.settings.copy(notifications = false)) }
                }
            }
        }
    }
    LaunchedEffect(tab) {
        val tabName = when (tab) {
            Tabs.SHOP -> "shop"
            Tabs.LEVELS -> "levels"
            Tabs.DAILY -> "daily"
            Tabs.TROPHIES -> "trophies"
            else -> "home"
        }
        app.analytics.logScreen("tab_$tabName")
    }
    BackHandler(enabled = !showExitDialog) {
        app.analytics.logExitDialogShown()
        showExitDialog = true
    }
    val today = DayClock.today()
    val dailyBadge = (if (player.loginLastDay != today) 1 else 0) + (if (player.wheelLastDay != today) 1 else 0) + (if (today !in player.dailyDone) 1 else 0)
    val trophyBadge = remember(player, version) { Achievements.claimableCount(player, app.progress.solvedCount, app.progress.perfectCount) }

    Box(Modifier.fillMaxSize()) {
        GameBackdrop(theme)
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(tab, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "tab") { t ->
                    when (t) {
                        Tabs.SHOP -> ShopTab()
                        Tabs.LEVELS -> LevelsTab(onPlay)
                        Tabs.DAILY -> DailyTab(onDaily)
                        Tabs.TROPHIES -> TrophiesTab()
                        else -> HomeTab(onPlay, onSettings, onShop = { tab = Tabs.SHOP }, onDailyTab = { tab = Tabs.DAILY })
                    }
                }
            }
            GameBottomBar(tab, dailyBadge, trophyBadge) { if (it != tab) { app.sound.play(Sfx.BUTTON); app.haptics.tick(); tab = it } }
        }
        if (showExitDialog) {
            GameDialog("QUIT GAME?", onDismiss = { showExitDialog = false }) {
                Text(
                    "Ready to take a break? Your puzzle progress and coins are saved automatically.",
                    style = GameText.Body.copy(fontSize = 16.sp),
                    color = Palette.Cream,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                GameButton(
                    "KEEP PLAYING",
                    { showExitDialog = false },
                    Modifier.fillMaxWidth(),
                    colors = ButtonStyles.Green,
                    icon = GameIcon.PLAY,
                )
                Spacer(Modifier.height(10.dp))
                GameButton(
                    "EXIT GAME",
                    {
                        app.analytics.logExitConfirmed()
                        showExitDialog = false
                        (context as? Activity)?.finish()
                    },
                    Modifier.fillMaxWidth(),
                    colors = ButtonStyles.Red,
                    icon = GameIcon.CLOSE,
                )
            }
        }
    }
}

@Composable
private fun GameBottomBar(selected: Int, dailyBadge: Int, trophyBadge: Int, onSelect: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().height(92.dp)) {
        Box(
            Modifier.fillMaxWidth().height(74.dp).align(Alignment.BottomCenter).drawBehind {
                drawRect(Color.Black.copy(alpha = 0.4f), Offset(0f, -6.dp.toPx()), Size(size.width, 6.dp.toPx()))
                drawRect(Brush.verticalGradient(listOf(Palette.BrassLight, Palette.Brass, Palette.BrassDark)), size = Size(size.width, 4.dp.toPx()))
                drawRect(UiArt.navy, Offset(0f, 4.dp.toPx()), Size(size.width, size.height - 4.dp.toPx()))
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.1f), Color.Black.copy(alpha = 0.35f))), Offset(0f, 4.dp.toPx()), Size(size.width, size.height - 4.dp.toPx()))
            },
        )
        Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).height(92.dp), verticalAlignment = Alignment.Bottom) {
            BarItem(GameIcon.SHOP, "Shop", selected == Tabs.SHOP, null) { onSelect(Tabs.SHOP) }
            BarItem(GameIcon.LEVELS, "Levels", selected == Tabs.LEVELS, null) { onSelect(Tabs.LEVELS) }
            Box(Modifier.weight(1.2f).height(92.dp), contentAlignment = Alignment.TopCenter) {
                val lift by animateFloatAsState(if (selected == Tabs.HOME) 1f else 0f, spring(dampingRatio = 0.5f), label = "home")
                Box(
                    Modifier
                        .offset(y = (2 - 4 * lift).dp)
                        .size(72.dp)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(Tabs.HOME) }
                        .drawBehind {
                            val r = size.minDimension / 2
                            drawCircle(Color.Black.copy(alpha = 0.45f), r, center + Offset(0f, 4.dp.toPx()))
                            drawCircle(Brush.linearGradient(listOf(Palette.BrassLight, Palette.Brass, Palette.BrassDark), Offset.Zero, Offset(size.width, size.height)), r)
                            drawCircle(
                                if (selected == Tabs.HOME) Brush.verticalGradient(listOf(Color(0xFF8DEB6F), Color(0xFF2FA845))) else Brush.verticalGradient(listOf(Palette.WalnutHighlight, Palette.Walnut)),
                                r - 5.dp.toPx(),
                            )
                            drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), 0f, size.height * 0.5f), Offset(size.width * 0.22f, size.height * 0.1f), Size(size.width * 0.56f, size.height * 0.32f))
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(GameIcon.HOME, 34.dp) }
                OutlinedText("Home", GameText.Label.copy(fontSize = 12.sp), Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), color = if (selected == Tabs.HOME) Palette.Gold else Palette.Cream, outlineWidth = 1.5.dp)
            }
            BarItem(GameIcon.DAILY, "Daily", selected == Tabs.DAILY, dailyBadge.takeIf { it > 0 }?.toString()) { onSelect(Tabs.DAILY) }
            BarItem(GameIcon.TROPHY, "Trophies", selected == Tabs.TROPHIES, trophyBadge.takeIf { it > 0 }?.toString()) { onSelect(Tabs.TROPHIES) }
        }
    }
}

@Composable
private fun RowScope.BarItem(icon: GameIcon, label: String, selected: Boolean, badge: String?, onClick: () -> Unit) {
    val lift by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.5f), label = "lift")
    Column(
        Modifier
            .weight(1f)
            .height(74.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Box(
                Modifier
                    .size(44.dp)
                    .graphicsLayer { translationY = -8f * lift; scaleX = 1f + 0.12f * lift; scaleY = 1f + 0.12f * lift }
                    .background(if (selected) Brush.radialGradient(listOf(Palette.Gold.copy(alpha = 0.45f), Color.Transparent)) else Brush.radialGradient(listOf(Color.Transparent, Color.Transparent)), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, 30.dp, color = if (selected) Palette.Gold else Palette.Cream) }
            if (badge != null) Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp))
        }
        OutlinedText(label, GameText.Label.copy(fontSize = 12.sp), color = if (selected) Palette.Gold else Palette.Cream, outlineWidth = 1.5.dp, maxLines = 1)
    }
}

@Composable
private fun HomeTab(onPlay: (Int) -> Unit, onSettings: () -> Unit, onShop: () -> Unit, onDailyTab: () -> Unit) {
    val app = LocalApp.current
    val player by app.player.state.collectAsStateWithLifecycle()
    val version by app.progress.version.collectAsStateWithLifecycle()
    val current = remember(version) { app.progress.currentLevel() }
    val today = DayClock.today()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CurrencyChip(player.coins, onPlus = onShop)
            Spacer(Modifier.width(8.dp))
            CurrencyChip(player.gemsTotal, gem = true)
            Spacer(Modifier.weight(1f))
            RoundButton(GameIcon.SETTINGS, onSettings, size = 48.dp, colors = com.ngstudio.solveblock.ui.theme.ButtonStyles.Purple)
        }
        Spacer(Modifier.weight(0.25f))
        GameLogo(big = false)
        Spacer(Modifier.weight(0.2f))
        Box(Modifier.size(236.dp), contentAlignment = Alignment.Center) {
            com.ngstudio.solveblock.ui.components.Sunburst(Modifier.requiredSize(340.dp), color = Color.White, alpha = 0.28f)
            Box(
                Modifier.requiredSize(250.dp, 34.dp).offset(y = 112.dp).drawBehind {
                    drawOval(Color(0xFF0B1550).copy(alpha = 0.45f), Offset(0f, size.height * 0.25f), Size(size.width, size.height * 0.75f))
                },
            )
            DemoBoard(player.board, player.ball, player.trail, Modifier.size(226.dp))
        }
        Spacer(Modifier.weight(0.25f))
        Box(
            Modifier
                .drawBehind {
                    drawRoundRect(Color(0xFF0E1550).copy(alpha = 0.5f), cornerRadius = CornerRadius(size.height / 2))
                }
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Text("${Worlds.of(current)} · Chapter ${Worlds.chapterOf(current)}", style = GameText.Body, color = Palette.MapleLight)
        }
        Spacer(Modifier.height(8.dp))
        GameButton(
            "PLAY  LEVEL $current", { onPlay(current) },
            Modifier.fillMaxWidth(0.9f).breathing(amount = 0.025f), icon = GameIcon.PLAY, height = 72.dp,
            textStyle = GameText.Button.copy(fontSize = 27.sp), shine = true,
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FeatureCard(GameIcon.GIFT, "Reward", player.loginLastDay != today, ButtonStyles.Orange, Modifier.weight(1f), onDailyTab)
            FeatureCard(GameIcon.WHEEL, "Lucky Spin", player.wheelLastDay != today, ButtonStyles.Pink, Modifier.weight(1f), onDailyTab)
            FeatureCard(GameIcon.DAILY, "Challenge", today !in player.dailyDone, ButtonStyles.Blue, Modifier.weight(1f), onDailyTab)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Canvas(Modifier.size(20.dp)) { drawStar(center, size.minDimension * 0.45f, true) }
            Text(
                "  ${formatNumber(app.progress.totalStars)} / ${formatNumber(TOTAL_LEVELS * 3)}   ·   ${app.progress.solvedCount} solved",
                style = GameText.Small, color = Color.White, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.weight(0.15f))
    }
}

/** A tiny real board where the equipped marble loops into the hole forever (no sound). */
@Composable
private fun DemoBoard(boardId: String, ballId: String, trailId: String, modifier: Modifier) {
    val scene = remember(boardId, ballId, trailId) {
        val cells = IntArray(9)
        cells[0] = Tile.make(Tile.ES)
        cells[1] = Tile.make(Tile.H, gem = true)
        cells[2] = Tile.make(Tile.SW)
        cells[3] = Tile.make(Tile.V, fixed = true)
        cells[4] = Tile.make(Tile.BLOCK, fixed = true)
        cells[5] = Tile.make(Tile.V)
        cells[6] = Tile.make(Tile.START, dir = Dir.N, fixed = true)
        cells[7] = Tile.make(Tile.BLOCK)
        cells[8] = Tile.make(Tile.GOAL, dir = Dir.N, fixed = true)
        val level = Level(0, 3, cells, 0, IntArray(0), 0, 0)
        BoardScene(
            GameController(level), Themes.board(boardId), Themes.ball(ballId), Themes.trail(trailId), null, null,
            pathGlow = true, fastBall = false,
            listener = object : BoardScene.Listener {
                override fun onMoved() {}
                override fun onRollStarted() {}
                override fun onGem(cell: Int) {}
                override fun onRollFinished(trace: Trace) {}
            },
        ).also { it.demo = true }
    }
    Box(modifier) { BoardView(scene, Modifier.fillMaxSize()) }
}

@Composable
private fun FeatureCard(icon: GameIcon, label: String, ready: Boolean, colors: com.ngstudio.solveblock.ui.theme.ButtonColors, modifier: Modifier, onClick: () -> Unit) {
    WoodPanel(modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick), corner = 18.dp, padding = 10.dp, rivets = false) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(52.dp).breathing(enabled = ready, amount = 0.07f).drawBehind {
                    val r = size.minDimension / 2
                    drawCircle(Palette.Outline, r)
                    drawCircle(colors.face, r - 2.5.dp.toPx())
                    drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.65f), Color.Transparent), 0f, size.height * 0.5f), Offset(size.width * 0.2f, size.height * 0.08f), Size(size.width * 0.6f, size.height * 0.36f))
                },
                contentAlignment = Alignment.Center,
            ) { Icon(icon, 30.dp) }
            if (ready) Badge("!", Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(4.dp))
        OutlinedText(label, GameText.Label.copy(fontSize = 13.sp), Modifier.align(Alignment.CenterHorizontally), outlineWidth = 1.5.dp, maxLines = 1)
    }
}
