package com.ngstudio.solveblock.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ngstudio.solveblock.R

/**
 * "Royal Sky" palette shared by every screen. Token names are historical (the first build was
 * wooden); values are now navy / royal blue / sky / gold.
 */
object Palette {
    val WalnutDeep = Color(0xFF0A0E2E)       // deepest navy
    val WalnutDark = Color(0xFF2F55D4)       // app background (matches the launch splash)
    val Walnut = Color(0xFF1D2873)           // panel dark
    val WalnutLight = Color(0xFF2D3CA6)      // panel mid
    val WalnutHighlight = Color(0xFF4A5CD8)  // panel light
    val Maple = Color(0xFF7CCBFF)            // sky accent
    val MapleLight = Color(0xFFCFE6FF)       // secondary text (ice blue)
    val MapleDark = Color(0xFF3E86E0)
    val Brass = Color(0xFFF5B820)            // gold trim
    val BrassLight = Color(0xFFFFEB94)
    val BrassDark = Color(0xFFB86E00)
    val Cream = Color(0xFFF4F8FF)            // body text
    val Parchment = Color(0xFFEAF2FF)
    val Ink = Color(0xFF1A1F5C)
    val Emerald = Color(0xFF2EE59D)
    val EmeraldDark = Color(0xFF0E7A4E)
    val Gold = Color(0xFFFFD23F)
    val GoldDark = Color(0xFFF29A00)
    val Gem = Color(0xFF4FE3FF)
    val Danger = Color(0xFFE0392B)
    val Outline = Color(0xFF121848)
    val Shade = Color(0x99000000)
    val Magenta = Color(0xFFFF6FB8)
    val MagentaDark = Color(0xFFD62E86)
    val PanelTop = Color(0xFF5E70FF)
    val PanelBottom = Color(0xFF3240C4)
}

/** Colors for a chunky 3D game button: top & bottom of the face, then the darker lip. */
data class ButtonColors(val top: Color, val bottom: Color, val lip: Color, val text: Color = Color.White) {
    val face get() = Brush.verticalGradient(listOf(top, bottom))
}

object ButtonStyles {
    val Green = ButtonColors(Color(0xFF9BF26E), Color(0xFF2DB84A), Color(0xFF15803A))
    val Orange = ButtonColors(Color(0xFFFFD45C), Color(0xFFFF8A1C), Color(0xFFC2530A))
    val Blue = ButtonColors(Color(0xFF7FE0FF), Color(0xFF2B8CF2), Color(0xFF1A55B8))
    val Red = ButtonColors(Color(0xFFFF8F86), Color(0xFFEC3A4C), Color(0xFFA51E33))
    val Purple = ButtonColors(Color(0xFFD9A8FF), Color(0xFF9150F5), Color(0xFF5B27B0))
    val Pink = ButtonColors(Color(0xFFFFA3D6), Color(0xFFEF3F98), Color(0xFFA81E66))
    val Wood = ButtonColors(Color(0xFF9FE4FF), Color(0xFF3E9BF0), Color(0xFF1D58B5))
    val Brass = ButtonColors(Color(0xFFFFEE8A), Color(0xFFFFB300), Color(0xFFB86A00), Palette.Ink)
    val Disabled = ButtonColors(Color(0xFFC3CCE4), Color(0xFF8E9AC0), Color(0xFF5A6690))
}

val Lilita = FontFamily(Font(R.font.lilita_one))

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Nunito = FontFamily(
    Font(R.font.nunito, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.nunito, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.nunito, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.nunito, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
    Font(R.font.nunito, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
)

object GameText {
    val Hero = TextStyle(fontFamily = Lilita, fontSize = 44.sp, letterSpacing = 1.sp)
    val Title = TextStyle(fontFamily = Lilita, fontSize = 30.sp, letterSpacing = 0.5.sp)
    val Heading = TextStyle(fontFamily = Lilita, fontSize = 22.sp, letterSpacing = 0.5.sp)
    val Button = TextStyle(fontFamily = Lilita, fontSize = 22.sp, letterSpacing = 0.8.sp)
    val Label = TextStyle(fontFamily = Lilita, fontSize = 15.sp, letterSpacing = 0.4.sp)
    val Body = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 21.sp)
    val Small = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp)
}

@Composable
fun SolveBlockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Maple,
            secondary = Palette.Brass,
            background = Palette.WalnutDark,
            surface = Palette.Walnut,
            onPrimary = Palette.Ink,
            onBackground = Palette.Cream,
            onSurface = Palette.Cream,
        ),
        typography = Typography(bodyLarge = GameText.Body, titleLarge = GameText.Title),
        content = content,
    )
}
