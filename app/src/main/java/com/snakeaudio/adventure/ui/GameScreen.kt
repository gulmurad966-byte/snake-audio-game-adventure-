package com.snakeaudio.adventure.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snakeaudio.adventure.accessibility.isTouchExplorationEnabled
import com.snakeaudio.adventure.controls.DirectionPad
import com.snakeaudio.adventure.controls.excludeSystemGestures
import com.snakeaudio.adventure.controls.swipeGestures
import com.snakeaudio.adventure.controls.tapGestures
import com.snakeaudio.adventure.controls.twoFingerTap
import com.snakeaudio.adventure.game.DeathCause
import com.snakeaudio.adventure.game.Direction
import com.snakeaudio.adventure.game.GameMode
import com.snakeaudio.adventure.game.GameStatus
import com.snakeaudio.adventure.rendering.GameBoard

/**
 * While the snake is moving the whole screen is one gesture surface (swipe to steer, double-tap guidance,
 * hold to scan, triple-tap status, two-finger tap to pause). When paused or finished the same spoken audio
 * menu used everywhere else takes over. Nothing here needs TalkBack.
 */
@Composable
fun GameScreen(vm: GameViewModel, onSettings: () -> Unit, onMenu: () -> Unit, onExit: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val touchExploration = remember { isTouchExplorationEnabled(context) }
    val focusRequester = remember { FocusRequester() }
    val view = LocalView.current

    DisposableEffect(ui.status) {
        view.keepScreenOn = ui.status == GameStatus.RUNNING
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) { if (!touchExploration) runCatching { focusRequester.requestFocus() } }

    val onSwipe = remember(vm) { { d: Direction -> vm.onDirection(d) } }
    val onTaps = remember(vm) { { count: Int -> vm.onTaps(count) } }
    val onLong = remember(vm) { { vm.onLongPress() } }
    val onPauseTap = remember(vm) { { vm.pause() } }

    when (ui.status) {
        GameStatus.PAUSED -> {
            AudioMenu(
                vm, "Pause menu", vm.menuIntro("Pause menu"),
                listOf(
                    MenuItem("Resume", onActivate = { vm.resume() }),
                    MenuItem("Restart", onActivate = { vm.restart() }),
                    MenuItem("Settings", onActivate = onSettings),
                    MenuItem("Main menu", onActivate = { vm.leaveGame(); onMenu() }),
                    MenuItem("Exit game", onActivate = onExit)
                ),
                onBack = { vm.resume() },
                header = { CompactBoard(ui) }
            )
        }
        GameStatus.GAME_OVER, GameStatus.WON -> {
            AudioMenu(
                vm, "Game over menu", "", // the final score is spoken by the game; no intro so it is not cut off
                listOf(
                    MenuItem("Play again", onActivate = { vm.restart() }),
                    MenuItem("Settings", onActivate = onSettings),
                    MenuItem("Main menu", onActivate = { vm.leaveGame(); onMenu() }),
                    MenuItem("Exit game", onActivate = onExit)
                ),
                onBack = null,
                header = { CompactBoard(ui) }
            )
        }
        else -> {
            val running = ui.status == GameStatus.RUNNING
            BoxWithConstraints(
                Modifier.fillMaxSize()
                    .onPreviewKeyEvent { handleKey(it, vm, ui.status) }
                    .focusRequester(focusRequester)
                    .focusable()
                    .excludeSystemGestures()
                    .swipeGestures(running && settings.swipeControls, onSwipe, minDistanceDp = 32, diagonalToDominant = true)
                    .tapGestures(onTaps, onLong)
                    .twoFingerTap { if (running) onPauseTap() }
                    .padding(12.dp)
            ) {
                val landscape = maxWidth > maxHeight
                // Landscape: the direction pad shrinks (never below 56 dp) so pad + buttons always fit the height.
                val padSize = if (landscape) ((maxHeight - 56.dp - 40.dp) / 3).coerceIn(56.dp, 88.dp) else 88.dp
                val board: @Composable (Modifier) -> Unit = { m ->
                    GameBoard(ui, m.semantics { contentDescription = "Game board. ${statusLine(ui)}" })
                }
                val controls: @Composable () -> Unit = {
                    if (running) {
                        if (settings.directionButtons) DirectionPad(onSwipe, buttonSize = padSize)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SmallButton("Guide", { vm.guidance() }, Modifier.weight(1f))
                            SmallButton("Scan", { vm.scan() }, Modifier.weight(1f))
                            SmallButton("Status", { vm.speakStatus() }, Modifier.weight(1f))
                            SmallButton("Pause", { vm.pause() }, Modifier.weight(1f))
                        }
                    } else {
                        Text(
                            if (ui.countdown != null) "${ui.countdown}" else "Get ready",
                            fontSize = 40.sp, fontFamily = FontFamily.Monospace
                        )
                        Text("Double-tap to skip the instructions", fontSize = 16.sp)
                    }
                }
                if (landscape) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        // Board on the left, as large as the height allows; score, level and high score stay above it.
                        Column(Modifier.weight(1.35f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InfoRow(ui)
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                board(Modifier)
                            }
                        }
                        // Direction buttons and gameplay buttons on the right.
                        Column(
                            Modifier.weight(1f).fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                        ) { controls() }
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InfoRow(ui)
                        board(Modifier.fillMaxWidth())
                        controls()
                    }
                }
            }
        }
    }
}

private fun statusLine(ui: UiState) = when (ui.status) {
    GameStatus.RUNNING -> "Playing. Score ${ui.score}. Level ${ui.level}."
    GameStatus.READY -> "Getting ready."
    GameStatus.PAUSED -> "Paused."
    GameStatus.GAME_OVER ->
        (if (ui.deathCause == DeathCause.WALL) "Game over, hit the wall." else "Game over, hit your own body.") +
            " Final score ${ui.score}."
    GameStatus.WON -> "Board full. Final score ${ui.score}."
}

@Composable
private fun CompactBoard(ui: UiState) {
    Column(Modifier.fillMaxWidth().heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        InfoRow(ui)
        GameBoard(ui, Modifier.heightIn(max = 190.dp))
        if (ui.status != GameStatus.PAUSED) {
            val text = when {
                ui.status == GameStatus.WON -> "You filled the board! Score ${ui.score}."
                ui.deathCause == DeathCause.WALL -> "GAME OVER - hit the wall"
                else -> "GAME OVER - hit your own body"
            }
            Text(text + if (ui.newHighScore) " NEW HIGH SCORE" else "", fontSize = 16.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun InfoRow(ui: UiState) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "Score ${ui.score}. Level ${ui.level}. High score ${ui.highScore}."
        },
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val mono = FontFamily.Monospace
        Text("SCORE ${ui.score}", fontSize = 18.sp, fontFamily = mono)
        Text("LEVEL ${ui.level}", fontSize = 18.sp, fontFamily = mono)
        Text("HI ${ui.highScore}", fontSize = 18.sp, fontFamily = mono)
    }
}

@Composable
private fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = 56.dp)) { Text(text, fontSize = 16.sp) }
}

/** Hardware keyboard: arrows or WASD steer, G guidance, C scan, I status, P or Space pause. */
private fun handleKey(e: KeyEvent, vm: GameViewModel, status: GameStatus): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val running = status == GameStatus.RUNNING
    if (running) {
        val dir = when (e.key) {
            Key.DirectionUp, Key.W -> Direction.UP
            Key.DirectionDown, Key.S -> Direction.DOWN
            Key.DirectionLeft, Key.A -> Direction.LEFT
            Key.DirectionRight, Key.D -> Direction.RIGHT
            else -> null
        }
        if (dir != null) { vm.onDirection(dir); return true }
        when (e.key) {
            Key.G -> { vm.guidance(); return true }
            Key.C -> { vm.scan(); return true }
            Key.I -> { vm.speakStatus(); return true }
            Key.Spacebar -> { vm.pause(); return true }
            else -> Unit
        }
    }
    if (e.key == Key.P && running) { vm.pause(); return true }
    return false
}
