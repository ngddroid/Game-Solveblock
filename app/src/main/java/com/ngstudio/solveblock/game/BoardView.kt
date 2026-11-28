package com.ngstudio.solveblock.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.mutableStateOf
import com.ngstudio.solveblock.BuildConfig
import com.ngstudio.solveblock.engine.Move
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Hosts a [BoardScene]: sizes and bakes it, runs its frame clock, and turns touches into moves. */
@Composable
fun BoardView(scene: BoardScene, modifier: Modifier = Modifier) {
    val bakeKey = remember(scene) { mutableIntStateOf(0) }
    val origin = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(scene, bakeKey.intValue) {
        if (bakeKey.intValue == 0) return@LaunchedEffect
        val art = withContext(Dispatchers.Default) { scene.bakeArt() }
        if (art != null) {
            scene.install(art)
            if (BuildConfig.DEBUG) {
                // Wait for screen transitions to settle so the logged position is final.
                var last = Offset(-1f, -1f)
                var stable = 0
                while (stable < 6) {
                    kotlinx.coroutines.delay(50)
                    if (origin.value == last) stable++ else { stable = 0; last = origin.value }
                }
                logForQa(scene, origin.value)
            }
        }
    }
    LaunchedEffect(scene) {
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                scene.update(dt)
            }
        }
    }
    Canvas(
        modifier
            .onSizeChanged {
                if (it.width > 0 && scene.needsLayout(it.width, it.height)) {
                    scene.layout(it.width, it.height)
                    bakeKey.intValue++
                }
            }
            .onGloballyPositioned { origin.value = it.positionInWindow() }
            .pointerInput(scene) { boardGestures(scene) },
    ) {
        scene.tick.longValue
        drawIntoCanvas { scene.draw(it.nativeCanvas) }
    }
}

private suspend fun PointerInputScope.boardGestures(scene: BoardScene) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (scene.busy || !scene.ready) return@awaitEachGesture
        scene.settleAnimations()
        if (scene.busy) return@awaitEachGesture
        val cell = scene.hitCell(down.position.x, down.position.y)
        if (cell < 0) return@awaitEachGesture
        val canDrag = scene.canDrag(cell)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var total = Offset.Zero
        var dragging = false
        var horizontal = true
        val slop = viewConfiguration.touchSlop * 0.8f
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            total += change.positionChange()
            tracker.addPosition(change.uptimeMillis, change.position)
            if (!dragging && total.getDistance() > slop) {
                dragging = true
                horizontal = abs(total.x) >= abs(total.y)
                if (canDrag) scene.beginDrag(cell)
            }
            if (dragging && canDrag) {
                scene.dragTo(cell, total.x, total.y, horizontal)
                change.consume()
            }
        }
        when {
            !dragging -> scene.tap(cell)
            canDrag -> {
                val v = tracker.calculateVelocity()
                scene.endDrag(cell, v.x, v.y, horizontal, total.x, total.y)
            }
        }
    }
}

/** Debug builds log the board's screen geometry and optimal solution so an adb script can play it. */
private fun logForQa(scene: BoardScene, origin: Offset) {
    val g = scene.debugGeometry()
    val lvl = scene.controller.level
    val moves = lvl.solution.joinToString(";") { m ->
        if (Move.isRotate(m)) "r${Move.from(m)}" else "${Move.from(m)}>${Move.to(m)}"
    }
    android.util.Log.w("SBQA", "level=${lvl.number} n=${lvl.size} x=${origin.x + g[0]} y=${origin.y + g[1]} cell=${g[2]} par=${lvl.par} sol=$moves")
}
