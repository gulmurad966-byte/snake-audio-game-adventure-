package com.snakeaudio.adventure.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snakeaudio.adventure.accessibility.SpeechPriority
import com.snakeaudio.adventure.controls.excludeSystemGestures
import com.snakeaudio.adventure.controls.swipeGestures
import com.snakeaudio.adventure.controls.tapGestures
import com.snakeaudio.adventure.controls.twoFingerTap
import com.snakeaudio.adventure.game.Direction

/**
 * One line in an audio menu.
 * @param value current value, spoken after the label ("Game speed, Slow")
 * @param hint spoken the first time the item is reached in this menu
 * @param onActivate run on double-tap or swipe right (items without onAdjust)
 * @param onAdjust change the value by +1 / -1; returns the new value text to speak
 */
data class MenuItem(
    val label: String,
    val value: String? = null,
    val hint: String? = null,
    val onActivate: (() -> Unit)? = null,
    val onAdjust: ((Int) -> String)? = null
)

/**
 * The game's own gesture-driven, spoken menu. Works with TalkBack OFF:
 *   swipe up / down = previous / next item (spoken)
 *   swipe right or double-tap = select, or increase a value
 *   swipe left = decrease a value
 *   tap = repeat the current item, two-finger tap = back
 * Rows can also be tapped to focus them, so sighted players can use it by touch.
 */
@Composable
fun AudioMenu(
    vm: GameViewModel,
    title: String,
    intro: String,
    items: List<MenuItem>,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null
) {
    var index by rememberSaveable(title) { mutableStateOf(0) }
    val latestItems by rememberUpdatedState(items)
    val latestBack by rememberUpdatedState(onBack)
    val hinted = remember { HashSet<Int>() }
    val listState = rememberLazyListState()

    fun clamp(i: Int) = i.coerceIn(0, (latestItems.size - 1).coerceAtLeast(0))

    fun spokenFor(i: Int, firstTime: Boolean): String {
        val item = latestItems[clamp(i)]
        val base = if (item.value != null) "${item.label}, ${item.value}" else item.label
        val hint = when {
            !firstTime -> null
            item.hint != null -> item.hint
            item.onAdjust != null -> "Swipe left or right to change."
            else -> null
        }
        return if (hint != null) "$base. $hint" else base
    }

    fun speakCurrent() {
        val i = clamp(index)
        val first = hinted.add(i)
        vm.say(spokenFor(i, first), SpeechPriority.NORMAL)
    }

    fun move(delta: Int) {
        val n = latestItems.size
        if (n == 0) return
        index = (clamp(index) + delta).mod(n)
        speakCurrent()
    }

    fun adjust(i: Int, delta: Int) {
        val item = latestItems[clamp(i)]
        val change = item.onAdjust ?: return
        val newValue = change(delta)
        vm.say("${item.label}, $newValue", SpeechPriority.NORMAL)
    }

    fun activate(i: Int) {
        val item = latestItems[clamp(i)]
        when {
            item.onActivate != null -> item.onActivate.invoke()
            item.onAdjust != null -> adjust(i, +1)
            else -> speakCurrent()
        }
    }

    val onSwipe: (Direction) -> Unit = { d ->
        if (latestItems.isNotEmpty()) {
            val cur = clamp(index)
            val item = latestItems[cur]
            when (d) {
                Direction.DOWN -> move(+1)
                Direction.UP -> move(-1)
                Direction.RIGHT -> if (item.onAdjust != null) adjust(cur, +1) else activate(cur)
                Direction.LEFT -> if (item.onAdjust != null) adjust(cur, -1) else latestBack?.invoke()
            }
        }
    }

    LaunchedEffect(title) {
        if (intro.isNotBlank()) {
            vm.say(intro, SpeechPriority.NORMAL, queue = true)
            if (latestItems.isNotEmpty()) {
                hinted.add(0)
                vm.say(spokenFor(0, true), SpeechPriority.NORMAL, queue = true)
            }
        }
    }
    LaunchedEffect(index) { runCatching { listState.animateScrollToItem(clamp(index)) } }

    val itemCount = items.size
    val rows = items
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Column(
        modifier
            .fillMaxSize()
            .excludeSystemGestures()
            .swipeGestures(true, onSwipe)
            .tapGestures(onTaps = { count -> if (count >= 2) activate(clamp(index)) else speakCurrent() })
            .twoFingerTap { latestBack?.invoke() }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val menuContent: @Composable () -> Unit = {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
        LazyColumn(
            state = listState,
            userScrollEnabled = false, // vertical swipes are menu commands, not scrolling
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(itemCount) { i ->
                val focused = i == clamp(index)
                val item = rows[i]
                val colors = MaterialTheme.colorScheme
                val shape = RoundedCornerShape(12.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .background(if (focused) colors.primary else colors.surfaceVariant, shape)
                        .border(2.dp, colors.primary, shape)
                        .pointerInput(i) {
                            detectTapGestures(
                                onTap = { index = i; speakCurrent() },
                                onDoubleTap = { index = i; activate(i) }
                            )
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = if (item.value != null) "${item.label}, ${item.value}" else item.label
                            selected = focused
                            onClick(label = "Select") { activate(i); true }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val fg = if (focused) colors.onPrimary else colors.onSurfaceVariant
                    Text(item.label, color = fg, fontSize = 20.sp, modifier = Modifier.weight(1f))
                    if (item.value != null) Text(item.value, color = fg, fontSize = 20.sp)
                }
            }
        }
        }
        if (landscape && header != null) {
            // Landscape: board on the left, menu on the right, so the menu stays usable in the short screen height.
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f)) { header.invoke() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { menuContent() }
            }
        } else {
            header?.invoke()
            menuContent()
        }
    }
}
