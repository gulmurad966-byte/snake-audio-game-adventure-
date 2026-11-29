package com.snakeaudio.adventure.controls

import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.snakeaudio.adventure.game.Direction
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * One-finger swipes in ABSOLUTE screen directions. Rules that keep steering reliable:
 *  - the finger must travel at least [minDistanceDp] (small finger movements are ignored),
 *  - [diagonalToDominant]: a diagonal movement counts as its dominant axis (gameplay); menus keep the stricter clear-axis rule,
 *  - ONE direction event per touch: after it fires, the same touch cannot fire again (no duplicates),
 *  - only one finger; two-finger touches are handled separately.
 */
@Composable
fun Modifier.swipeGestures(
    enabled: Boolean,
    onSwipe: (Direction) -> Unit,
    minDistanceDp: Int = 56,
    diagonalToDominant: Boolean = false
): Modifier {
    val latest by rememberUpdatedState(onSwipe)
    if (!enabled) return this
    return this.pointerInput(minDistanceDp, diagonalToDominant) {
        val threshold = minDistanceDp.dp.toPx()
        var dx = 0f
        var dy = 0f
        var fired = false
        detectDragGestures(
            onDragStart = { dx = 0f; dy = 0f; fired = false },
            onDragEnd = { },
            onDragCancel = { },
            onDrag = { change, amount ->
                change.consume()
                if (!fired) {
                    dx += amount.x
                    dy += amount.y
                    val d = SwipeMath.classify(dx, dy, threshold, diagonalToDominant)
                    if (d != null) {
                        fired = true
                        latest(d)
                    }
                }
            }
        )
    }
}

/**
 * Counts quick taps (a short pause after the last tap decides the count) and detects touch-and-hold.
 * onTaps(1) single tap, onTaps(2) double tap, onTaps(3) triple tap.
 */
@Composable
fun Modifier.tapGestures(onTaps: (Int) -> Unit, onLongPress: (() -> Unit)? = null): Modifier {
    val latestTaps by rememberUpdatedState(onTaps)
    val latestLong by rememberUpdatedState(onLongPress)
    return this.pointerInput(Unit) {
        coroutineScope {
            var count = 0
            var job: Job? = null
            detectTapGestures(
                onLongPress = { count = 0; job?.cancel(); latestLong?.invoke() },
                onTap = {
                    count++
                    job?.cancel()
                    job = launch {
                        delay(320)
                        val c = count
                        count = 0
                        latestTaps(c)
                    }
                }
            )
        }
    }
}

/** A short tap with exactly two fingers that do not move. Used for Pause (game) and Back (menus). */
@Composable
fun Modifier.twoFingerTap(onTap: () -> Unit): Modifier {
    val latest by rememberUpdatedState(onTap)
    return this.pointerInput(Unit) {
        val slop = 24.dp.toPx()
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val start = System.currentTimeMillis()
            val origin = HashMap<PointerId, Offset>()
            var maxPointers = 1
            var moved = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                for (c in event.changes) {
                    if (c.pressed) {
                        val o = origin.getOrPut(c.id) { c.position }
                        if ((c.position - o).getDistance() > slop) moved = true
                    }
                }
                maxPointers = max(maxPointers, event.changes.count { it.pressed })
                if (event.changes.none { it.pressed }) break
            }
            if (!moved && maxPointers == 2 && System.currentTimeMillis() - start < 400) latest()
        }
    }
}

/**
 * Asks Android not to use edge swipes inside this area as system gestures (back, home) where the system allows it.
 * Android caps how much it will exclude, so a full-screen game surface cannot be guaranteed; gesture navigation
 * edges may still win near the screen edge.
 */
@Composable
fun Modifier.excludeSystemGestures(): Modifier {
    val view = LocalView.current
    return this.onGloballyPositioned { c ->
        if (Build.VERSION.SDK_INT >= 29) {
            val b = c.boundsInWindow()
            view.systemGestureExclusionRects =
                listOf(android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()))
        }
    }
}
