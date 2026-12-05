package com.ngstudio.solveblock.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ngstudio.solveblock.BuildVariant
import com.ngstudio.solveblock.core.LocalApp
import com.ngstudio.solveblock.core.Sfx
import com.ngstudio.solveblock.data.Catalog
import com.ngstudio.solveblock.data.Economy
import com.ngstudio.solveblock.data.ItemType
import com.ngstudio.solveblock.data.ShopItem
import com.ngstudio.solveblock.engine.Dir
import com.ngstudio.solveblock.engine.Tile
import com.ngstudio.solveblock.render.BallPainter
import com.ngstudio.solveblock.render.Particles
import com.ngstudio.solveblock.render.RenderCache
import com.ngstudio.solveblock.render.TileAtlas
import com.ngstudio.solveblock.render.TrailKind
import com.ngstudio.solveblock.render.Textures
import com.ngstudio.solveblock.render.Themes
import com.ngstudio.solveblock.render.withAlpha
import com.ngstudio.solveblock.ui.components.CoinIcon
import com.ngstudio.solveblock.ui.components.CurrencyChip
import com.ngstudio.solveblock.ui.components.GameButton
import com.ngstudio.solveblock.ui.components.GameDialog
import com.ngstudio.solveblock.ui.components.GameIcon
import com.ngstudio.solveblock.ui.components.GoldBrush
import com.ngstudio.solveblock.ui.components.OutlinedText
import com.ngstudio.solveblock.ui.components.Toast
import com.ngstudio.solveblock.ui.components.UiArt
import com.ngstudio.solveblock.ui.components.WoodPanel
import com.ngstudio.solveblock.ui.components.formatNumber
import com.ngstudio.solveblock.ui.components.formatPrice
import com.ngstudio.solveblock.ui.components.inset
import com.ngstudio.solveblock.ui.theme.ButtonStyles
import com.ngstudio.solveblock.ui.theme.GameText
import com.ngstudio.solveblock.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun ShopTab() {
    val app = LocalApp.current
    val player by app.player.state.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<ShopItem?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    val items = when (section) { 0 -> Catalog.balls; 1 -> Catalog.boards; else -> Catalog.trails }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedText("SHOP", GameText.Title, brush = GoldBrush)
                Spacer(Modifier.weight(1f))
                CurrencyChip(player.coins)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("BALLS", "BOARDS", "TRAILS").forEachIndexed { i, label ->
                    val sel = i == section
                    Box(
                        Modifier.weight(1f).height(44.dp)
                            .clickable(remember { MutableInteractionSource() }, indication = null) { app.sound.play(Sfx.BUTTON); section = i }
                            .drawBehind {
                                val r = CornerRadius(14.dp.toPx())
                                drawRoundRect(Palette.Outline, cornerRadius = r)
                                if (sel) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFCB62), Color(0xFFF08A1C))), cornerRadius = r)
                                else drawRoundRect(UiArt.walnut, cornerRadius = r)
                                drawRoundRect(Color.White.copy(alpha = if (sel) 0.35f else 0.1f), cornerRadius = r, style = Stroke(1.5.dp.toPx()))
                            },
                        contentAlignment = Alignment.Center,
                    ) { OutlinedText(label, GameText.Label.copy(fontSize = 15.sp), outlineWidth = 2.dp) }
                }
            }
            LazyVerticalGrid(
                GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (app.ads.isAvailable) {
                    item(span = { GridItemSpan(2) }) {
                        WoodPanel(corner = 18.dp, padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CoinIcon(40.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    OutlinedText("FREE COINS", GameText.Heading, brush = GoldBrush)
                                    Text("Watch a short ad for +${Economy.AD_COINS} coins", style = GameText.Small, color = Palette.Cream)
                                }
                                GameButton("", {
                                    app.ads.showRewarded("free_coins") { ok ->
                                        if (ok) app.scope.launch {
                                            app.player.addCoins(Economy.AD_COINS)
                                            app.analytics.logEarnCoins(Economy.AD_COINS, "shop_free_coins_ad")
                                            app.sound.play(Sfx.COIN)
                                            toast = "+${Economy.AD_COINS} coins!"
                                        }
                                    }
                                }, Modifier.width(70.dp), colors = ButtonStyles.Purple, icon = GameIcon.AD, height = 46.dp)
                            }
                        }
                    }
                }
                items(items, key = { it.type.name + it.id }) { item ->
                    ShopCard(
                        item, Catalog.owned(player, item), Catalog.equipped(player, item),
                        onBuy = {
                            if (player.coins >= item.price) confirm = item
                            else toast = "You need ${formatNumber(item.price - player.coins)} more coins"
                        },
                        onEquip = {
                            app.scope.launch { app.player.equip(item) }
                            app.analytics.logShopEquip(item.id, item.type.name.lowercase())
                            app.sound.play(Sfx.UNLOCK)
                        },
                        onAdUnlock = if (BuildVariant.UNLOCK_WITH_AD && app.ads.isAvailable) {
                            {
                                app.ads.showRewarded("unlock_${item.type.name.lowercase()}_${item.id}") { ok ->
                                    if (ok) app.scope.launch {
                                        app.player.grant(item)
                                        app.player.equip(item)
                                        app.analytics.logShopEquip(item.id, item.type.name.lowercase())
                                        app.sound.play(Sfx.UNLOCK)
                                        toast = "${item.name} unlocked!"
                                    }
                                }
                            }
                        } else null,
                    )
                }
                item(span = { GridItemSpan(2) }) { Spacer(Modifier.height(80.dp)) }
            }
        }
        Toast(toast) { toast = null }
    }
    confirm?.let { item ->
        GameDialog("BUY ITEM", onDismiss = { confirm = null }) {
            Box(Modifier.fillMaxWidth().height(130.dp), contentAlignment = Alignment.Center) { Preview(item, 120) }
            OutlinedText(item.name, GameText.Title, Modifier.align(Alignment.CenterHorizontally), brush = GoldBrush)
            Spacer(Modifier.height(16.dp))
            GameButton("BUY  ${formatNumber(item.price)}", {
                app.scope.launch {
                    if (app.player.buy(item)) {
                        app.player.equip(item)
                        app.analytics.logShopPurchase(item.id, item.type.name.lowercase(), item.price)
                        app.sound.play(Sfx.PURCHASE)
                        toast = "${item.name} unlocked!"
                    }
                }
                confirm = null
            }, Modifier.fillMaxWidth(), colors = ButtonStyles.Orange, leading = { CoinIcon(28.dp) })
        }
    }
}

@Composable
private fun ShopCard(item: ShopItem, owned: Boolean, equipped: Boolean, onBuy: () -> Unit, onEquip: () -> Unit, onAdUnlock: (() -> Unit)?) {
    WoodPanel(corner = 18.dp, padding = 10.dp) {
        Box(Modifier.fillMaxWidth().height(120.dp).inset(14.dp), contentAlignment = Alignment.Center) {
            Preview(item, 110)
            if (equipped) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).background(Palette.Emerald, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                ) { Text("IN USE", style = GameText.Small.copy(fontSize = 10.sp), color = Palette.Ink) }
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedText(item.name, GameText.Label.copy(fontSize = 15.sp), Modifier.align(Alignment.CenterHorizontally), outlineWidth = 2.dp, maxLines = 1, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        when {
            equipped -> GameButton("EQUIPPED", {}, Modifier.fillMaxWidth(), colors = ButtonStyles.Green, enabled = false, height = 40.dp, textStyle = GameText.Label)
            owned -> GameButton("EQUIP", onEquip, Modifier.fillMaxWidth(), colors = ButtonStyles.Blue, height = 40.dp, textStyle = GameText.Label)
            else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GameButton(if (onAdUnlock != null) formatPrice(item.price) else formatNumber(item.price), onBuy, Modifier.weight(1f), colors = ButtonStyles.Orange, height = 40.dp, textStyle = GameText.Label, leading = { CoinIcon(20.dp) })
                if (onAdUnlock != null) GameButton("", onAdUnlock, Modifier.width(50.dp), colors = ButtonStyles.Purple, icon = GameIcon.AD, height = 40.dp)
            }
        }
    }
}

@Composable
private fun Preview(item: ShopItem, sizePx: Int) {
    when (item.type) {
        ItemType.BALL -> BallShowcase(item.id, 104.dp)
        ItemType.BOARD -> BoardPreview(item.id)
        ItemType.TRAIL -> TrailPreview(item.id)
    }
}

/** A 2×2 sample of the theme's real tiles. */
@Composable
private fun BoardPreview(themeId: String) {
    val theme = Themes.board(themeId)
    var tiles by remember(themeId) { mutableStateOf<List<ImageBitmap>?>(null) }
    LaunchedEffect(themeId) {
        tiles = withContext(Dispatchers.Default) {
            val atlas = TileAtlas(theme, 96, RenderCache.textures(theme))
            listOf(
                Tile.make(Tile.ES), Tile.make(Tile.H, fixed = true), Tile.make(Tile.NE), Tile.make(Tile.GOAL, dir = Dir.W, fixed = true),
            ).mapIndexed { i, t -> atlas.get(TileAtlas.keyOf(t, i)).asImageBitmap() }
        }
    }
    Box(
        Modifier.size(104.dp).background(Brush.verticalGradient(listOf(Color(theme.well.light), Color(theme.well.dark))), RoundedCornerShape(12.dp)).padding(4.dp),
    ) {
        val t = tiles
        if (t != null) {
            Column {
                Row { Image(t[0], null, Modifier.size(48.dp)); Image(t[1], null, Modifier.size(48.dp)) }
                Row { Image(t[2], null, Modifier.size(48.dp)); Image(t[3], null, Modifier.size(48.dp)) }
            }
        }
    }
}

/** A marble circling with the trail effect. */
@Composable
private fun TrailPreview(trailId: String) {
    val trail = Themes.trail(trailId)
    val painter = remember { BallPainter(Themes.ball("aqua")) }
    val particles = remember(trailId) { Particles(160).apply { gravity = 0f } }
    val t = remember { mutableFloatStateOf(0f) }
    val hist = remember { FloatArray(40) }
    LaunchedEffect(trailId) {
        var last = 0L
        while (isActive) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            t.floatValue += dt
            particles.update(dt)
        }
    }
    Canvas(Modifier.size(110.dp)) {
        val time = t.floatValue
        val r = size.minDimension * 0.3f
        val x = center.x + cos(time * 2.4f) * r
        val y = center.y + sin(time * 2.4f) * r * 0.75f
        val br = size.minDimension * 0.1f
        val j = { (Random.nextFloat() - 0.5f) * br }
        when (trail.kind) {
            TrailKind.SPARKLE -> particles.emit(Particles.Kind.SPARK, x + j(), y + j(), 0f, 0f, 0.5f, br * 0.45f, trail.color)
            TrailKind.BUBBLES -> if (Random.nextFloat() < 0.35f) particles.emit(Particles.Kind.BUBBLE, x + j(), y + j(), 0f, -br, 0.8f, br * 0.3f, trail.color)
            TrailKind.FIRE -> particles.emit(Particles.Kind.FIRE, x + j(), y + j(), j(), j(), 0.35f, br * 0.6f, trail.color)
            TrailKind.STARDUST -> particles.emit(Particles.Kind.GLITTER, x + j() * 2, y + j() * 2, 0f, 0f, 0.7f, br * 0.25f, trail.color)
            else -> {}
        }
        for (i in hist.size / 2 - 1 downTo 1) { hist[i * 2] = hist[i * 2 - 2]; hist[i * 2 + 1] = hist[i * 2 - 1] }
        hist[0] = x; hist[1] = y
        drawIntoCanvas { c ->
            val cv = c.nativeCanvas
            if (trail.kind == TrailKind.RAINBOW && time > 0.4f) {
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { strokeCap = android.graphics.Paint.Cap.ROUND; style = android.graphics.Paint.Style.STROKE }
                for (i in 1 until hist.size / 2) {
                    val k = 1f - i / (hist.size / 2f)
                    p.strokeWidth = br * 1.6f * k
                    p.color = withAlpha(Textures.hsv((time * 360f + i * 18f) % 360f, 0.7f, 1f), (200 * k).toInt())
                    cv.drawLine(hist[i * 2 - 2], hist[i * 2 - 1], hist[i * 2], hist[i * 2 + 1], p)
                }
            }
            particles.draw(cv)
            painter.draw(cv, x, y, br, time * br * 4f, 0f, time = time)
        }
    }
}
