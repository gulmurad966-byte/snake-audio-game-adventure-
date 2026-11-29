package com.snakeaudio.adventure.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snakeaudio.adventure.accessibility.isTouchExplorationEnabled
import com.snakeaudio.adventure.game.GameStatus

private enum class Screen { MENU, GAME, SETTINGS, CALIBRATION, TUTORIAL, ABOUT }

@Composable
fun AppRoot(vm: GameViewModel, onExit: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.MENU) }
    var settingsReturn by rememberSaveable { mutableStateOf(Screen.MENU) }
    var subReturn by rememberSaveable { mutableStateOf(Screen.MENU) }
    val context = LocalContext.current
    val touchExploration = remember { isTouchExplorationEnabled(context) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.onForeground()
                Lifecycle.Event.ON_STOP -> vm.onBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Welcome + developer attribution once per launch. If TalkBack is on we only advise, never change it.
    LaunchedEffect(Unit) { vm.announceStartup(touchExploration) }

    fun openSettings(from: Screen) { settingsReturn = from; screen = Screen.SETTINGS }
    fun openSub(to: Screen, from: Screen) { subReturn = from; screen = to }

    // Gameplay is landscape; all other screens get the previous orientation back. The activity handles orientation
    // changes itself (configChanges in the manifest), so rotating never restarts it and never resets the game.
    val activity = remember(context) {
        var c = context
        while (c is ContextWrapper && c !is Activity) c = c.baseContext
        c as? Activity
    }
    val orientation = remember { OrientationController(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) }
    LaunchedEffect(screen) {
        val a = activity ?: return@LaunchedEffect
        orientation.onScreenChanged(screen == Screen.GAME, a.requestedOrientation)?.let { a.requestedOrientation = it }
    }
    DisposableEffect(activity) {
        onDispose {
            val a = activity
            if (a != null) orientation.onScreenChanged(false, a.requestedOrientation)?.let { a.requestedOrientation = it }
        }
    }

    BackHandler(enabled = screen != Screen.MENU) {
        when (screen) {
            Screen.GAME -> when (status) {
                GameStatus.RUNNING -> vm.pause()
                GameStatus.PAUSED -> vm.resume()
                else -> { vm.leaveGame(); screen = Screen.MENU }
            }
            Screen.SETTINGS -> screen = settingsReturn
            Screen.CALIBRATION, Screen.TUTORIAL, Screen.ABOUT -> screen = subReturn
            else -> screen = Screen.MENU
        }
    }

    SnakeTheme(settings.theme) {
        Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
            when (screen) {
                Screen.MENU -> MainMenuScreen(
                    vm,
                    onStart = { mode -> vm.startGame(mode); screen = Screen.GAME },
                    onSettings = { openSettings(Screen.MENU) },
                    onCalibration = { openSub(Screen.CALIBRATION, Screen.MENU) },
                    onTutorial = { openSub(Screen.TUTORIAL, Screen.MENU) },
                    onAbout = { openSub(Screen.ABOUT, Screen.MENU) },
                    onExit = onExit
                )
                Screen.GAME -> GameScreen(
                    vm,
                    onSettings = { openSettings(Screen.GAME) },
                    onMenu = { screen = Screen.MENU },
                    onExit = onExit
                )
                Screen.SETTINGS -> SettingsScreen(
                    vm,
                    onCalibration = { openSub(Screen.CALIBRATION, Screen.SETTINGS) },
                    onTutorial = { openSub(Screen.TUTORIAL, Screen.SETTINGS) },
                    onBack = { screen = settingsReturn }
                )
                Screen.CALIBRATION -> CalibrationScreen(vm, onBack = { screen = subReturn })
                Screen.TUTORIAL -> TutorialScreen(vm, onBack = { screen = subReturn })
                Screen.ABOUT -> AboutScreen(vm, onBack = { screen = subReturn })
            }
        }
    }
}
