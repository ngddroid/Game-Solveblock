package com.ngstudio.solveblock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameDialog
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.launch

/** Debug-only developer tools (this file does not exist in release builds). */
@Composable
fun DevPanel(onPlay: (Int) -> Unit, onClose: () -> Unit) {
    val app = LocalApp.current
    var level by remember { mutableStateOf("100") }
    GameDialog("DEV TOOLS", onDismiss = onClose) {
        GameButton("+1000 COINS", { app.scope.launch { app.player.addCoins(1000) } }, Modifier.fillMaxWidth(), colors = ButtonStyles.Orange, height = 48.dp)
        Spacer(Modifier.height(8.dp))
        GameButton("UNLOCK ALL LEVELS", { app.progress.unlockAll() }, Modifier.fillMaxWidth(), colors = ButtonStyles.Blue, height = 48.dp)
        Spacer(Modifier.height(8.dp))
        GameButton("REPLAY ONBOARDING", { app.scope.launch { app.player.setOnboardingDone(false) } }, Modifier.fillMaxWidth(), colors = ButtonStyles.Purple, height = 48.dp)
        Spacer(Modifier.height(12.dp))
        Text("Jump to level", style = GameText.Small, color = Palette.Cream)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                level, { v -> level = v.filter { it.isDigit() }.take(5) },
                textStyle = GameText.Heading.copy(color = Color.White, fontSize = 22.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).padding(12.dp),
            )
            GameButton("GO", { level.toIntOrNull()?.coerceIn(1, 10_000)?.let(onPlay) }, Modifier.weight(0.6f), height = 48.dp)
        }
    }
}
