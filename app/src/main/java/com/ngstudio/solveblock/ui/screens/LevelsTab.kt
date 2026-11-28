package com.ngstudio.solveblock.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ngstudio.solveblock.BuildVariant
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.data.LEVELS_PER_CHAPTER
import com.ngstudio.solveblock.data.TOTAL_LEVELS
import com.ngstudio.solveblock.data.Worlds
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameDialog
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.components.Icon
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.RoundButton
import com.ngstudio.solveblock.ui.components.UiArt
import com.ngstudio.solveblock.ui.components.breathing
import com.ngstudio.solveblock.ui.components.drawStar
import com.ngstudio.solveblock.ui.components.formatNumber
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.launch

private const val PER_ROW = 5
private const val ROWS_PER_CHAPTER = LEVELS_PER_CHAPTER / PER_ROW
private const val CHAPTERS = TOTAL_LEVELS / LEVELS_PER_CHAPTER

private fun listIndexOf(level: Int): Int {
    val chapter = (level - 1) / LEVELS_PER_CHAPTER
    val row = ((level - 1) % LEVELS_PER_CHAPTER) / PER_ROW
    return chapter * (ROWS_PER_CHAPTER + 1) + 1 + row
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LevelsTab(onPlay: (Int) -> Unit) {
    val app = LocalApp.current
    val version by app.progress.version.collectAsStateWithLifecycle()
    val current = remember(version) { app.progress.currentLevel() }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (listIndexOf(current) - 3).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    var locked by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedText("LEVELS", GameText.Title, brush = GoldBrush)
                Spacer(Modifier.weight(1f))
                androidx.compose.foundation.Canvas(Modifier.size(22.dp)) { drawStar(center, size.minDimension * 0.45f, true) }
                Spacer(Modifier.width(4.dp))
                OutlinedText("${formatNumber(app.progress.totalStars)}", GameText.Heading, outlineWidth = 2.dp)
            }
            LazyColumn(state = list, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 90.dp)) {
                for (chapter in 0 until CHAPTERS) {
                    stickyHeader(key = "h$chapter") { ChapterHeader(chapter, version) }
                    items(ROWS_PER_CHAPTER, key = { "r$chapter-$it" }) { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (k in 0 until PER_ROW) {
                                val n = chapter * LEVELS_PER_CHAPTER + row * PER_ROW + k + 1
                                LevelCell(n, current, version, Modifier.weight(1f)) {
                                    if (app.progress.isUnlocked(n)) onPlay(n) else { app.sound.play(Sfx.BLOCKED); locked = n }
                                }
                            }
                        }
                    }
                }
            }
        }
        RoundButton(
            GameIcon.PLAY, { scope.launch { list.animateScrollToItem((listIndexOf(current) - 3).coerceAtLeast(0)) } },
            Modifier.align(Alignment.BottomEnd).padding(16.dp), colors = ButtonStyles.Green, size = 56.dp,
        )
    }
    if (locked > 0) LockedDialog(locked, onClose = { locked = 0 }, onPlay = { n -> locked = 0; onPlay(n) })
}

@Composable
private fun ChapterHeader(chapter: Int, version: Int) {
    val app = LocalApp.current
    val first = chapter * LEVELS_PER_CHAPTER + 1
    val last = first + LEVELS_PER_CHAPTER - 1
    val stars = remember(version, chapter) { (first..last).sumOf { app.progress.stars(it) } }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .drawBehind {
                val r = CornerRadius(14.dp.toPx())
                drawRoundRect(Color.Black.copy(alpha = 0.4f), Offset(0f, 3.dp.toPx()), size, r)
                drawRoundRect(UiArt.walnut, cornerRadius = r)
                drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.3f))), cornerRadius = r)
                drawRoundRect(Palette.Brass, cornerRadius = r, style = Stroke(2.dp.toPx()))
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            OutlinedText(Worlds.of(first).uppercase(), GameText.Label.copy(fontSize = 16.sp), brush = GoldBrush, outlineWidth = 2.dp)
            Text("Chapter ${chapter + 1} · Levels $first–$last", style = GameText.Small, color = Palette.Cream.copy(alpha = 0.8f))
        }
        androidx.compose.foundation.Canvas(Modifier.size(18.dp)) { drawStar(center, size.minDimension * 0.45f, stars > 0) }
        Text(" $stars/${LEVELS_PER_CHAPTER * 3}", style = GameText.Label, color = Palette.Cream)
    }
}

@Composable
private fun LevelCell(n: Int, current: Int, version: Int, modifier: Modifier, onClick: () -> Unit) {
    val app = LocalApp.current
    val unlocked = remember(version, n) { app.progress.isUnlocked(n) }
    val stars = remember(version, n) { app.progress.stars(n) }
    val isCurrent = n == current
    Box(
        modifier
            .aspectRatio(0.92f)
            .then(if (isCurrent) Modifier.breathing(amount = 0.05f) else Modifier)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .drawBehind {
                val r = CornerRadius(14.dp.toPx())
                val lip = 4.dp.toPx()
                val face = Size(size.width, size.height - lip)
                drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(0f, lip), face, r)
                val faceBrush = when {
                    isCurrent -> Brush.verticalGradient(listOf(Color(0xFFFFF09A), Color(0xFFFFC21A), Color(0xFFFF9500)), 0f, face.height)
                    unlocked && stars == 3 -> Brush.verticalGradient(listOf(Color(0xFF9BF26E), Color(0xFF2DB84A)), 0f, face.height)
                    unlocked -> Brush.verticalGradient(listOf(Color(0xFF8BE0FF), Color(0xFF2E8CF2)), 0f, face.height)
                    else -> Brush.verticalGradient(listOf(Color(0xFF7A84C4), Color(0xFF424C96)), 0f, face.height)
                }
                drawRoundRect(Palette.Outline, Offset(-1.5.dp.toPx(), -1.5.dp.toPx()), Size(face.width + 3.dp.toPx(), face.height + 3.dp.toPx()), CornerRadius(r.x + 1.5.dp.toPx()))
                drawRoundRect(faceBrush, size = face, cornerRadius = r)
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = if (unlocked) 0.55f else 0.3f), Color.White.copy(alpha = 0.04f)), 0f, face.height * 0.5f),
                    Offset(face.width * 0.1f, 2.dp.toPx()), Size(face.width * 0.8f, face.height * 0.4f), CornerRadius(r.x * 0.8f),
                )
                drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)), face.height * 0.5f, face.height), size = face, cornerRadius = r)
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 4.dp)) {
            if (unlocked) {
                OutlinedText("$n", GameText.Label.copy(fontSize = if (n >= 1000) 14.sp else 18.sp), color = Color.White, outlineWidth = 2.dp, maxLines = 1)
                androidx.compose.foundation.Canvas(Modifier.size(42.dp, 12.dp)) {
                    val r = size.height * 0.48f
                    for (k in 0 until 3) drawStar(Offset(size.width * (0.18f + 0.32f * k), size.height / 2), r, stars > k)
                }
            } else {
                Icon(GameIcon.LOCK, 22.dp, color = Color(0xFFE4E8FF))
                Text("$n", style = GameText.Small.copy(fontSize = 11.sp), color = Color(0xFFE4E8FF), maxLines = 1)
            }
        }
    }
}

@Composable
private fun LockedDialog(level: Int, onClose: () -> Unit, onPlay: (Int) -> Unit) {
    val app = LocalApp.current
    GameDialog("LOCKED", onDismiss = onClose) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Icon(GameIcon.LOCK, 64.dp, color = Palette.BrassLight) }
        Spacer(Modifier.height(10.dp))
        if (BuildVariant.UNLOCK_WITH_AD && app.ads.isAvailable) {
            Text("Level $level is locked.\nWatch a short ad to unlock it now.", style = GameText.Body.copy(fontSize = 16.sp), color = Palette.Cream, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            GameButton("WATCH AD TO UNLOCK", {
                app.ads.showRewarded("unlock_level") { ok ->
                    if (ok) {
                        app.progress.unlockByAd(level)
                        app.sound.play(Sfx.UNLOCK)
                        onPlay(level)
                    }
                }
            }, Modifier.fillMaxWidth(), colors = ButtonStyles.Purple, icon = GameIcon.AD, textStyle = GameText.Label.copy(fontSize = 18.sp))
        } else {
            Text("Finish Level ${level - 1} to unlock Level $level.", style = GameText.Body.copy(fontSize = 16.sp), color = Palette.Cream, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            GameButton("OK", onClose, Modifier.fillMaxWidth(), icon = GameIcon.CHECK)
        }
    }
}
