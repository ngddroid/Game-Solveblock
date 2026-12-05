package com.ngstudio.solveblock.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ngstudio.solveblock.BuildVariant
import com.ngstudio.solveblock.DevPanel
import com.ngstudio.solveblock.core.FakeAdService
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.game.GameMode
import com.ngstudio.solveblock.game.GameNav
import com.ngstudio.solveblock.game.GameScreen
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameDialog
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.screens.LegalScreen
import com.ngstudio.solveblock.ui.screens.MainShell
import com.ngstudio.solveblock.ui.screens.OnboardingScreen
import com.ngstudio.solveblock.ui.screens.SettingsScreen
import com.ngstudio.solveblock.ui.screens.SplashScreen
import com.ngstudio.solveblock.ui.screens.StudioIntroScreen
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.delay

object Routes {
    const val STUDIO = "studio"
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding?replay={replay}"
    const val MAIN = "main?tab={tab}"
    const val GAME = "game/{level}"
    const val DAILY = "daily/{day}"
    const val SETTINGS = "settings"
    const val LEGAL = "legal/{doc}"

    fun main(tab: Int = 2) = "main?tab=$tab"
    fun game(level: Int) = "game/$level"
    fun daily(day: Long) = "daily/$day"
    fun legal(doc: String) = "legal/$doc"
    fun onboarding(replay: Boolean) = "onboarding?replay=$replay"
}

object Tabs {
    const val SHOP = 0
    const val LEVELS = 1
    const val HOME = 2
    const val DAILY = 3
    const val TROPHIES = 4
}

@Composable
fun AppRoot(
    studioStarted: Boolean = true,
    updateDownloaded: Boolean = false,
    onCompleteUpdate: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    pendingTab: Int? = null,
    onConsumePendingTab: () -> Unit = {},
    onRequestNotificationPermission: ((Boolean) -> Unit) -> Unit = { it(true) },
) {
    val app = LocalApp.current
    val nav = rememberNavController()
    var devPanel by remember { mutableIntStateOf(0) }
    LaunchedEffect(nav) {
        nav.currentBackStackEntryFlow.collect { entry ->
            val route = entry.destination.route?.substringBefore('?')?.substringBefore('/') ?: "unknown"
            app.analytics.logScreen(route)
        }
    }
    Box(Modifier.fillMaxSize().background(Palette.WalnutDark)) {
        NavHost(
            nav, startDestination = Routes.STUDIO,
            enterTransition = { fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.96f) },
            exitTransition = { fadeOut(tween(200)) },
            popEnterTransition = { fadeIn(tween(260)) },
            popExitTransition = { fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.96f) },
        ) {
            composable(Routes.STUDIO) {
                var waited by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { delay(3500); waited = true }
                StudioIntroScreen(started = studioStarted || waited) {
                    nav.navigate(Routes.SPLASH) {
                        popUpTo(Routes.STUDIO) { inclusive = true }
                    }
                }
            }
            composable(Routes.SPLASH) {
                SplashScreen { onboarded ->
                    nav.navigate(if (onboarded) Routes.main() else Routes.onboarding(false)) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                }
            }
            composable(Routes.ONBOARDING, arguments = listOf(navArgument("replay") { type = NavType.BoolType; defaultValue = false })) { entry ->
                val replay = entry.arguments?.getBoolean("replay") ?: false
                OnboardingScreen {
                    if (replay) nav.popBackStack()
                    else nav.navigate(Routes.main()) { popUpTo(0) { inclusive = true } }
                }
            }
            composable(Routes.MAIN, arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = Tabs.HOME })) { entry ->
                MainShell(
                    initialTab = entry.arguments?.getInt("tab") ?: Tabs.HOME,
                    pendingTab = pendingTab,
                    onConsumePendingTab = onConsumePendingTab,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onPlay = { nav.navigate(Routes.game(it)) },
                    onDaily = { nav.navigate(Routes.daily(it)) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                )
            }
            composable(
                Routes.GAME, arguments = listOf(navArgument("level") { type = NavType.IntType }),
                enterTransition = { slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300)) },
                exitTransition = { slideOutHorizontally(tween(250)) { -it / 3 } + fadeOut(tween(250)) },
            ) { entry ->
                val level = entry.arguments?.getInt("level") ?: 1
                GameScreen(GameMode.Campaign(level), gameNav(nav))
            }
            composable(Routes.DAILY, arguments = listOf(navArgument("day") { type = NavType.LongType })) { entry ->
                GameScreen(GameMode.Daily(entry.arguments?.getLong("day") ?: 0L), gameNav(nav))
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { nav.popBackStack() },
                    onLegal = { nav.navigate(Routes.legal(it)) },
                    onHowToPlay = { nav.navigate(Routes.onboarding(true)) },
                    onDevPanel = { devPanel++ },
                    onRequestNotificationPermission = onRequestNotificationPermission,
                )
            }
            composable(Routes.LEGAL, arguments = listOf(navArgument("doc") { type = NavType.StringType })) { entry ->
                LegalScreen(entry.arguments?.getString("doc") ?: "terms") { nav.popBackStack() }
            }
        }
        if (updateDownloaded) {
            GameDialog("UPDATE READY", onDismiss = onDismissUpdate) {
                Text(
                    "A new version of Solve Block has been downloaded and is ready to install.",
                    style = GameText.Body,
                    color = Palette.Cream,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                GameButton("RESTART & UPDATE", onCompleteUpdate, Modifier.fillMaxWidth(), icon = GameIcon.CHECK)
                Spacer(Modifier.height(10.dp))
                GameButton("LATER", onDismissUpdate, Modifier.fillMaxWidth(), colors = ButtonStyles.Blue)
            }
        }
        if (BuildVariant.DEV_TOOLS && devPanel > 0) {
            DevPanel(onPlay = { lvl -> devPanel = 0; nav.navigate(Routes.game(lvl)) }, onClose = { devPanel = 0 })
        }
        (app.ads as? FakeAdService)?.request?.let { FakeAdOverlay(it.placement) { ok -> (app.ads as FakeAdService).finish(ok) } }
    }
}

private fun gameNav(nav: NavHostController) = object : GameNav {
    override fun back() { nav.popBackStack() }
    override fun next(level: Int) {
        nav.navigate(Routes.game(level)) { popUpTo(Routes.GAME) { inclusive = true } }
    }
    override fun levels() {
        nav.navigate(Routes.main(Tabs.LEVELS)) { popUpTo(0) { inclusive = true } }
    }
    override fun home() {
        nav.navigate(Routes.main(Tabs.HOME)) { popUpTo(0) { inclusive = true } }
    }
}

/** Debug-only stand-in for a rewarded video: a 3-second countdown, then the reward. */
@Composable
private fun FakeAdOverlay(placement: String, onDone: (Boolean) -> Unit) {
    var left by remember(placement) { mutableIntStateOf(3) }
    LaunchedEffect(placement) {
        while (left > 0) { delay(1000); left-- }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1B1036), Color(0xFF05020C)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.padding(32.dp)) {
            OutlinedText("TEST AD", GameText.Hero, brush = GoldBrush)
            Spacer(Modifier.height(8.dp))
            Text(
                "Debug build only — a real rewarded ad will play here once an ad network is added.\nPlacement: $placement",
                style = GameText.Body, color = Palette.Cream, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            if (left > 0) {
                OutlinedText("Reward in $left…", GameText.Title)
            } else {
                GameButton("CLAIM REWARD", { onDone(true) }, Modifier.fillMaxWidth(), icon = GameIcon.CHECK)
            }
            Spacer(Modifier.height(14.dp))
            GameButton("CLOSE", { onDone(false) }, Modifier.fillMaxWidth(0.6f), colors = ButtonStyles.Red, height = 46.dp)
        }
    }
}
