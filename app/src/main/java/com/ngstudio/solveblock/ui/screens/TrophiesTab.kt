package com.ngstudio.solveblock.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.data.Achievements
import com.ngstudio.solveblock.ui.components.CoinIcon
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.components.Icon
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.ProgressBar
import com.ngstudio.solveblock.ui.components.Toast
import com.ngstudio.solveblock.ui.components.WoodPanel
import com.ngstudio.solveblock.ui.components.formatNumber
import com.ngstudio.solveblock.ui.components.inset
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
fun TrophiesTab() {
    val app = LocalApp.current
    val player by app.player.state.collectAsStateWithLifecycle()
    val version by app.progress.version.collectAsStateWithLifecycle()
    val solved = remember(version) { app.progress.solvedCount }
    val perfect = remember(version) { app.progress.perfectCount }
    var toast by remember { mutableStateOf<String?>(null) }
    val sorted = remember(player, version) {
        Achievements.all.sortedBy { d ->
            val done = Achievements.progress(d, player, solved, perfect) >= d.target
            val claimed = d.id in player.claimed
            when { done && !claimed -> 0; !done -> 1; else -> 2 }
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { OutlinedText("TROPHIES", GameText.Title, brush = GoldBrush) }
            item {
                WoodPanel(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Stat("Solved", formatNumber(solved))
                        Stat("Perfect", formatNumber(perfect))
                        Stat("Stars", formatNumber(app.progress.totalStars))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Stat("Gems", formatNumber(player.gemsTotal))
                        Stat("Dailies", formatNumber(player.dailyTotal))
                        Stat("Play time", "${player.playSeconds / 3600}h ${(player.playSeconds / 60) % 60}m")
                    }
                }
            }
            items(sorted, key = { it.id }) { d ->
                val prog = Achievements.progress(d, player, solved, perfect)
                val done = prog >= d.target
                val claimed = d.id in player.claimed
                WoodPanel(Modifier.fillMaxWidth(), corner = 18.dp, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(50.dp).inset(25.dp), contentAlignment = Alignment.Center) {
                            Icon(GameIcon.TROPHY, 32.dp, color = if (done) Palette.Gold else Color(0xFF7A6A5A))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            OutlinedText(d.title, GameText.Label.copy(fontSize = 17.sp), outlineWidth = 2.dp, color = if (done) Color.White else Palette.Cream.copy(alpha = 0.85f))
                            Text(d.desc, style = GameText.Small, color = Palette.Cream.copy(alpha = 0.8f))
                            Spacer(Modifier.height(6.dp))
                            ProgressBar(prog / d.target.toFloat(), Modifier.fillMaxWidth(), height = 12.dp)
                            Text("${formatNumber(prog)} / ${formatNumber(d.target)}", style = GameText.Small.copy(fontSize = 11.sp), color = Palette.MapleLight)
                        }
                        Spacer(Modifier.width(10.dp))
                        when {
                            claimed -> Icon(GameIcon.CHECK, 30.dp, color = Palette.Emerald)
                            done -> GameButton("${d.reward}", {
                                app.scope.launch {
                                    if (app.player.claimAchievement(d.id, d.reward)) {
                                        app.analytics.logAchievementClaimed(d.id, d.reward)
                                        app.sound.play(Sfx.CHEST); app.haptics.success(); toast = "+${d.reward} coins!"
                                    }
                                }
                            }, Modifier.width(96.dp), colors = ButtonStyles.Green, height = 44.dp, textStyle = GameText.Label, leading = { CoinIcon(20.dp) })
                            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CoinIcon(22.dp)
                                Text("${d.reward}", style = GameText.Small, color = Palette.Cream)
                            }
                        }
                    }
                }
            }
        }
        Toast(toast) { toast = null }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedText(value, GameText.Heading, brush = GoldBrush, outlineWidth = 2.dp)
        Text(label, style = GameText.Small, color = Palette.Cream)
    }
}
