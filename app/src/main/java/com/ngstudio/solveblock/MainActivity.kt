package com.ngstudio.solveblock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.SolveBlockApp
import com.ngstudio.solveblock.ui.AppRoot
import com.ngstudio.solveblock.ui.theme.SolveBlockTheme

class MainActivity : ComponentActivity() {
    private val app get() = (application as SolveBlockApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()
        setContent {
            CompositionLocalProvider(LocalApp provides app) {
                SolveBlockTheme { AppRoot() }
            }
        }
    }

    /** Full-screen, game style; a swipe from the edge shows the bars briefly. */
    private fun hideSystemBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onStart() {
        super.onStart()
        app.sound.onForeground(true)
    }

    override fun onStop() {
        app.sound.onForeground(false)
        super.onStop()
    }
}
