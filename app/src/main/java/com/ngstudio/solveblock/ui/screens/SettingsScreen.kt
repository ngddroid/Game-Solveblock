package com.ngstudio.solveblock.ui.screens

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewAssetLoader
import com.ngstudio.solveblock.BuildConfig
import com.ngstudio.solveblock.BuildVariant
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.data.Settings
import com.ngstudio.solveblock.notifications.NotificationHelper
import com.ngstudio.solveblock.render.Themes
import com.ngstudio.solveblock.ui.components.GameBackdrop
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameDialog
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.components.Icon
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.RoundButton
import com.ngstudio.solveblock.ui.components.Toast
import com.ngstudio.solveblock.ui.components.Toggle
import com.ngstudio.solveblock.ui.components.UiArt
import com.ngstudio.solveblock.ui.components.WoodPanel
import com.ngstudio.solveblock.ui.components.inset
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLegal: (String) -> Unit,
    onHowToPlay: () -> Unit,
    onDevPanel: () -> Unit,
    onRequestNotificationPermission: ((Boolean) -> Unit) -> Unit = { it(true) },
) {
    val app = LocalApp.current
    val context = LocalContext.current
    val player by app.player.state.collectAsStateWithLifecycle()
    val s = player.settings
    var confirmReset by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    fun update(n: Settings) { app.scope.launch { app.player.updateSettings(n) } }

    Box(Modifier.fillMaxSize()) {
        GameBackdrop(Themes.board(player.board))
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(GameIcon.BACK, onBack, size = 46.dp)
                Spacer(Modifier.width(14.dp))
                OutlinedText("SETTINGS", GameText.Title, brush = GoldBrush)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                WoodPanel(Modifier.fillMaxWidth()) {
                    ToggleRow(GameIcon.SOUND, "Sound Effects", s.sfx) { update(s.copy(sfx = it)) }
                    ToggleRow(GameIcon.MUSIC, "Music", s.music) { update(s.copy(music = it)) }
                    ToggleRow(GameIcon.VIBRATE, "Vibration", s.vibration) { update(s.copy(vibration = it)); if (it) app.haptics.click() }
                    ToggleRow(GameIcon.GLOW, "Path Glow", s.pathGlow, "Light up the groove as you connect it") { update(s.copy(pathGlow = it)) }
                    ToggleRow(GameIcon.BELL, "Daily Reminders", s.notifications, "Remind you when today's puzzle is ready") { enabled ->
                        if (enabled) {
                            onRequestNotificationPermission { granted ->
                                if (granted) {
                                    update(s.copy(notifications = true))
                                    NotificationHelper.scheduleDailyReminder(context, replaceExisting = true)
                                } else {
                                    update(s.copy(notifications = false))
                                    toast = "Enable notifications in Android Settings"
                                }
                            }
                        } else {
                            update(s.copy(notifications = false))
                            NotificationHelper.cancelDailyReminder(context)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(GameIcon.SPEED, 28.dp, color = Palette.Gold)
                        Spacer(Modifier.width(12.dp))
                        Text("Ball Speed", style = GameText.Body.copy(fontSize = 17.sp), color = Palette.Cream, modifier = Modifier.weight(1f))
                        Segmented(listOf("Normal", "Fast"), if (s.fastBall) 1 else 0) { update(s.copy(fastBall = it == 1)) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                WoodPanel(Modifier.fillMaxWidth()) {
                    LinkRow(GameIcon.HELP, "How to Play", onClick = onHowToPlay)
                    LinkRow(GameIcon.STAR, "Rate Solve Block") { openStore(context) }
                    LinkRow(GameIcon.SHARE, "Share with Friends") {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "I'm rolling marbles through 10,000 puzzles in Solve Block! https://play.google.com/store/apps/details?id=${context.packageName.removeSuffix(".debug")}")
                        }
                        context.startActivity(Intent.createChooser(send, "Share Solve Block"))
                    }
                    LinkRow(GameIcon.DOC, "Terms of Use") { onLegal("terms") }
                    LinkRow(GameIcon.SHIELD, "Privacy Policy") { onLegal("privacy") }
                    LinkRow(GameIcon.RESET, "Reset Progress", danger = true) { confirmReset = true }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "Solve Block v${BuildConfig.VERSION_NAME}",
                    style = GameText.Small, color = Palette.Cream.copy(alpha = 0.6f), textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { if (BuildVariant.DEV_TOOLS) onDevPanel() }).padding(12.dp),
                )
            }
        }
        Toast(toast) { toast = null }
    }
    if (confirmReset) {
        GameDialog("RESET?", onDismiss = { confirmReset = false }) {
            Text("This erases all level progress, coins, purchases and trophies. It cannot be undone.", style = GameText.Body.copy(fontSize = 16.sp), color = Palette.Cream, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            GameButton("RESET EVERYTHING", {
                app.progress.reset()
                app.scope.launch { app.player.resetAll() }
                confirmReset = false
            }, Modifier.fillMaxWidth(), colors = ButtonStyles.Red, icon = GameIcon.RESET)
            Spacer(Modifier.height(10.dp))
            GameButton("CANCEL", { confirmReset = false }, Modifier.fillMaxWidth(), colors = ButtonStyles.Blue)
        }
    }
}

private fun openStore(context: android.content.Context) {
    val id = context.packageName.removeSuffix(".debug")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")))
    }
}

@Composable
private fun ToggleRow(icon: GameIcon, label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, 28.dp, color = Palette.Gold)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = GameText.Body.copy(fontSize = 17.sp), color = Palette.Cream)
            if (hint != null) Text(hint, style = GameText.Small, color = Palette.Cream.copy(alpha = 0.6f))
        }
        Toggle(checked, onChange)
    }
}

@Composable
private fun LinkRow(icon: GameIcon, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val app = LocalApp.current
    Row(
        Modifier.fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, indication = null) { app.sound.play(Sfx.BUTTON); onClick() }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, 28.dp, color = if (danger) Color(0xFFFF8A78) else Palette.Gold)
        Spacer(Modifier.width(12.dp))
        Text(label, style = GameText.Body.copy(fontSize = 17.sp), color = if (danger) Color(0xFFFFB0A6) else Palette.Cream, modifier = Modifier.weight(1f))
        Icon(GameIcon.PLAY, 16.dp, color = Palette.Cream.copy(alpha = 0.6f))
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val app = LocalApp.current
    Row(Modifier.inset(12.dp).padding(3.dp)) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier
                    .clickable(remember { MutableInteractionSource() }, indication = null) { app.sound.play(Sfx.BUTTON); onSelect(i) }
                    .drawBehind {
                        if (sel) {
                            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFCB62), Color(0xFFF08A1C))), cornerRadius = CornerRadius(10.dp.toPx()))
                            drawRoundRect(Palette.Outline, cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) { Text(o, style = GameText.Label, color = if (sel) Color.White else Palette.Cream.copy(alpha = 0.7f)) }
        }
    }
}

/** Terms of Use / Privacy Policy: game-themed HTML from assets, shown in a sandboxed WebView. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LegalScreen(doc: String, onBack: () -> Unit) {
    val title = if (doc == "privacy") "PRIVACY POLICY" else "TERMS OF USE"
    val file = if (doc == "privacy") "privacy_policy.html" else "terms_conditions.html"
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Palette.WalnutDark) }) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().drawBehind {
                    drawRect(UiArt.walnut)
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.1f), Color.Black.copy(alpha = 0.35f))))
                    drawRect(Palette.Brass, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 3.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx()))
                }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(GameIcon.BACK, onBack, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                OutlinedText(title, GameText.Heading, brush = GoldBrush)
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val loader = WebViewAssetLoader.Builder()
                        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                        .addPathHandler("/res/", WebViewAssetLoader.ResourcesPathHandler(ctx))
                        .build()
                    WebView(ctx).apply {
                        setBackgroundColor(Palette.WalnutDark.toArgb())
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                                loader.shouldInterceptRequest(request.url)

                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val url = request.url
                                if (url.host == "appassets.androidplatform.net") return false
                                // External links (e.g. mailto) open outside the app.
                                try { view.context.startActivity(Intent(Intent.ACTION_VIEW, url)) } catch (_: Exception) {}
                                return true
                            }
                        }
                        loadUrl("https://appassets.androidplatform.net/assets/legal/$file")
                    }
                },
            )
        }
    }
}
