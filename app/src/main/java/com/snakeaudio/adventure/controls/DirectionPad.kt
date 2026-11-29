package com.snakeaudio.adventure.controls

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snakeaudio.adventure.game.Direction

/**
 * Four large labelled buttons (88 dp). They fire on touch-down for fast response when TalkBack is off,
 * and on click, which is how TalkBack's double-tap activates them. Repeats are harmless because the game
 * rejects a direction that equals the last queued one.
 */
@Composable
fun DirectionPad(onDirection: (Direction) -> Unit, modifier: Modifier = Modifier, buttonSize: Dp = 88.dp) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PadButton("Up", "\u25B2", Direction.UP, buttonSize, onDirection)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PadButton("Left", "\u25C0", Direction.LEFT, buttonSize, onDirection)
            Spacer(Modifier.size(buttonSize))
            PadButton("Right", "\u25B6", Direction.RIGHT, buttonSize, onDirection)
        }
        PadButton("Down", "\u25BC", Direction.DOWN, buttonSize, onDirection)
    }
}

@Composable
private fun PadButton(label: String, symbol: String, direction: Direction, size: Dp, onDirection: (Direction) -> Unit) {
    val source = remember { MutableInteractionSource() }
    LaunchedEffect(source) {
        source.interactions.collect { if (it is PressInteraction.Press) onDirection(direction) }
    }
    Button(
        onClick = { onDirection(direction) },
        interactionSource = source,
        modifier = Modifier.size(size).semantics { contentDescription = "Move $label" }
    ) {
        Text(symbol, fontSize = 32.sp)
    }
}
