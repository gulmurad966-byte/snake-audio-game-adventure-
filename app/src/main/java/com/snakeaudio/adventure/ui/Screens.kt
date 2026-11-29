package com.snakeaudio.adventure.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snakeaudio.adventure.accessibility.SpeechPriority
import com.snakeaudio.adventure.game.Difficulty
import com.snakeaudio.adventure.game.GameMode
import com.snakeaudio.adventure.game.GameSpeed
import com.snakeaudio.adventure.settings.AudioMode
import com.snakeaudio.adventure.settings.BeaconRate
import com.snakeaudio.adventure.settings.Sensitivity
import com.snakeaudio.adventure.settings.Settings
import com.snakeaudio.adventure.settings.ThemeMode
import kotlin.math.roundToInt

const val APP_VERSION = "1.0.0"
const val DEVELOPER = "Awais Lovely"

@Composable
fun MainMenuScreen(
    vm: GameViewModel,
    onStart: (GameMode) -> Unit,
    onSettings: () -> Unit,
    onCalibration: () -> Unit,
    onTutorial: () -> Unit,
    onAbout: () -> Unit,
    onExit: () -> Unit
) {
    val classic by vm.highScore(GameMode.CLASSIC).collectAsStateWithLifecycle(0)
    val audio3d by vm.highScore(GameMode.AUDIO_3D).collectAsStateWithLifecycle(0)
    val challenge by vm.highScore(GameMode.CHALLENGE).collectAsStateWithLifecycle(0)

    val items = listOf(
        MenuItem("Start Classic Mode", "high score $classic", onActivate = { onStart(GameMode.CLASSIC) }),
        MenuItem("Start 3D Audio Mode", "high score $audio3d", onActivate = { onStart(GameMode.AUDIO_3D) }),
        MenuItem("Start Practice Mode", "very slow, cannot crash", onActivate = { onStart(GameMode.PRACTICE) }),
        MenuItem("Start Challenge Mode", "high score $challenge", onActivate = { onStart(GameMode.CHALLENGE) }),
        MenuItem("Settings", onActivate = onSettings),
        MenuItem("Audio Calibration", onActivate = onCalibration),
        MenuItem("Tutorial", onActivate = onTutorial),
        MenuItem("About", onActivate = onAbout),
        MenuItem("Exit Game", onActivate = onExit)
    )
    AudioMenu(vm, "Main menu", vm.menuIntro("Main menu"), items, onBack = null)
}

private fun pct(v: Float) = "${(v * 100).roundToInt()} percent"
private fun stepVolume(cur: Float, d: Int) = (((cur * 10).roundToInt() + d).coerceIn(0, 10)) / 10f
private fun onOff(b: Boolean) = if (b) "On" else "Off"
private fun <T> cycle(values: List<T>, cur: T, d: Int): T = values[(values.indexOf(cur) + d).mod(values.size)]

private val SENSITIVITIES = listOf(Sensitivity.LOW, Sensitivity.MEDIUM, Sensitivity.HIGH)
private fun sensText(s: Sensitivity) = when (s) {
    Sensitivity.LOW -> "Low, warns later"
    Sensitivity.MEDIUM -> "Medium"
    Sensitivity.HIGH -> "High, warns earlier"
}

@Composable
fun SettingsScreen(vm: GameViewModel, onCalibration: () -> Unit, onTutorial: () -> Unit, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()

    fun volume(label: String, get: (Settings) -> Float, set: (Settings, Float) -> Settings, preview: () -> Unit) =
        MenuItem(label, pct(get(s)), onAdjust = { d ->
            val n = stepVolume(get(vm.settings.value), d)
            vm.updateSettings { set(it, n) }
            preview()
            pct(n)
        })

    fun toggle(label: String, get: (Settings) -> Boolean, set: (Settings, Boolean) -> Settings) =
        MenuItem(label, onOff(get(s)), onAdjust = { d ->
            val n = d > 0
            vm.updateSettings { set(it, n) }
            onOff(n)
        })

    fun <T> choice(label: String, values: List<T>, get: (Settings) -> T, set: (Settings, T) -> Settings, text: (T) -> String) =
        MenuItem(label, text(get(s)), onAdjust = { d ->
            val n = cycle(values, get(vm.settings.value), d)
            vm.updateSettings { set(it, n) }
            text(n)
        })

    val controls = listOf("Swipe and buttons", "Swipe only", "Buttons only")
    val controlIndex = if (s.swipeControls && s.directionButtons) 0 else if (s.swipeControls) 1 else 2

    val items = listOf(
        choice("Game speed", GameSpeed.values().toList(), { it.gameSpeed }, { c, v -> c.copy(gameSpeed = v) }) {
            when (it) {
                GameSpeed.VERY_SLOW -> "Very slow"
                GameSpeed.SLOW -> "Slow"
                GameSpeed.NORMAL -> "Normal"
                GameSpeed.FAST -> "Fast"
            }
        },
        choice("Difficulty", Difficulty.values().toList(), { it.difficulty }, { c, v -> c.copy(difficulty = v) }) {
            when (it) {
                Difficulty.EASY -> "Easy"
                Difficulty.NORMAL -> "Normal"
                Difficulty.ADVANCED -> "Advanced"
            }
        },
        MenuItem("Controls", controls[controlIndex], onAdjust = { d ->
            val cur = vm.settings.value
            val i = if (cur.swipeControls && cur.directionButtons) 0 else if (cur.swipeControls) 1 else 2
            val n = (i + d).mod(3)
            vm.updateSettings {
                when (n) {
                    0 -> it.copy(swipeControls = true, directionButtons = true)
                    1 -> it.copy(swipeControls = true, directionButtons = false)
                    else -> it.copy(swipeControls = false, directionButtons = true)
                }
            }
            controls[n]
        }),
        volume("Food sound volume", { it.foodVolume }, { c, v -> c.copy(foodVolume = v) }) { vm.previewFood() },
        toggle("Food guidance audio", { it.foodGuidance }, { c, v -> c.copy(foodGuidance = v) }),
        choice("Food beacon speed", BeaconRate.values().toList(), { it.beaconRate }, { c, v -> c.copy(beaconRate = v) }) {
            when (it) { BeaconRate.SLOW -> "Slow"; BeaconRate.NORMAL -> "Normal"; BeaconRate.FAST -> "Fast" }
        },
        toggle("Spatial audio", { it.spatialAudio }, { c, v -> c.copy(spatialAudio = v) }),
        choice("Audio mode", AudioMode.values().toList(), { it.audioMode }, { c, v -> c.copy(audioMode = v) }) {
            if (it == AudioMode.BINAURAL) "Binaural 3D" else "Stereo panning"
        },
        toggle("Speech guidance", { it.speechGuidance }, { c, v -> c.copy(speechGuidance = v) }),
        volume("Speech volume", { it.speechVolume }, { c, v -> c.copy(speechVolume = v) }) {
            vm.say("This is the speech volume.", SpeechPriority.HIGH)
        },
        toggle("Safe direction guidance", { it.safeGuidance }, { c, v -> c.copy(safeGuidance = v) }),
        choice("Wall warning sensitivity", SENSITIVITIES, { it.wallSensitivity }, { c, v -> c.copy(wallSensitivity = v) }, ::sensText),
        choice("Body warning sensitivity", SENSITIVITIES, { it.bodySensitivity }, { c, v -> c.copy(bodySensitivity = v) }, ::sensText),
        volume("Wall warning volume", { it.wallVolume }, { c, v -> c.copy(wallVolume = v) }) { vm.previewWall() },
        volume("Body warning volume", { it.bodyVolume }, { c, v -> c.copy(bodyVolume = v) }) { vm.previewBody() },
        toggle("Snake movement sound", { it.moveSoundEnabled }, { c, v -> c.copy(moveSoundEnabled = v) }),
        volume("Snake movement volume", { it.moveVolume }, { c, v -> c.copy(moveVolume = v) }) { vm.previewMove() },
        volume("Background sound volume", { it.backgroundVolume }, { c, v -> c.copy(backgroundVolume = v) }) { vm.previewBackground() },
        choice("Theme", ThemeMode.values().toList(), { it.theme }, { c, v -> c.copy(theme = v) }) {
            when (it) { ThemeMode.SYSTEM -> "Follow system"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" }
        },
        MenuItem("Audio Calibration", onActivate = onCalibration),
        MenuItem("Tutorial", onActivate = onTutorial),
        MenuItem("Reset Settings", onActivate = {
            vm.resetSettings()
            vm.say("Settings reset to defaults.", SpeechPriority.HIGH)
        }),
        MenuItem("Back", onActivate = onBack)
    )
    AudioMenu(vm, "Settings", vm.menuIntro("Settings"), items, onBack)
}

@Composable
fun CalibrationScreen(vm: GameViewModel, onBack: () -> Unit) {
    fun play(label: String, k: TestSound) = MenuItem(label, onActivate = { vm.calibrate(k) })
    val dirIndex = remember { mutableStateMapOf<DemoSound, Int>() }
    fun demo(k: DemoSound) = MenuItem(
        k.label, DEMO_DIRECTIONS[dirIndex[k] ?: 0],
        hint = "Swipe left or right to choose front, right, back or left and hear it. Double-tap to play again.",
        onActivate = { vm.demoSound(k, dirIndex[k] ?: 0) },
        onAdjust = { d ->
            val n = ((dirIndex[k] ?: 0) + d).mod(4)
            dirIndex[k] = n
            vm.demoSound(k, n)
            DEMO_DIRECTIONS[n]
        }
    )
    val items = listOf(
        MenuItem("Headphone check", onActivate = { vm.headphoneCheck() }),
        play("Direct left", TestSound.DIRECT_LEFT),
        play("Direct right", TestSound.DIRECT_RIGHT),
        play("Front center", TestSound.FRONT_CENTER),
        play("Rear center", TestSound.REAR_CENTER),
        play("Front left", TestSound.FRONT_LEFT),
        play("Front right", TestSound.FRONT_RIGHT),
        play("Rear left", TestSound.REAR_LEFT),
        play("Rear right", TestSound.REAR_RIGHT),
        MenuItem("Play all directions in order", onActivate = { vm.calibrateAll() }),
        demo(DemoSound.FOOD_CHIME),
        demo(DemoSound.LOCKED_ON),
        demo(DemoSound.WALL_HUM),
        demo(DemoSound.SNAKE_SLITHER),
        demo(DemoSound.TURN_WHOOSH),
        demo(DemoSound.WALL_WARNING),
        demo(DemoSound.BODY_WARNING),
        play("Food sound", TestSound.FOOD),
        play("Wall danger sound", TestSound.WALL_WARNING),
        play("Body danger sound", TestSound.BODY_WARNING),
        play("Wall crash sound", TestSound.WALL_COLLISION),
        play("Body crash sound", TestSound.BODY_COLLISION),
        play("Game over sound", TestSound.GAME_OVER),
        MenuItem("Back", onActivate = onBack)
    )
    AudioMenu(
        vm, "Audio calibration",
        "Audio calibration. Use stereo headphones. Mono audio cannot provide reliable directional positioning. " +
            "Front and rear are harder to tell apart than left and right. This game uses a computed head model, " +
            "not a measured H R T F, so results differ between people. Double-tap an item to hear it.",
        items, onBack
    )
}

@Composable
fun TutorialScreen(vm: GameViewModel, onBack: () -> Unit) {
    fun section(label: String, text: String) =
        MenuItem(label, onActivate = { vm.say(text, SpeechPriority.NORMAL) })
    val items = listOf(
        section("The goal", "Guide the snake to the food. Every food makes the snake longer and raises your score. Avoid the walls and your own body. Use stereo headphones."),
        section("Menus", "Swipe up or down to browse. Swipe right or double-tap to select or change a value. Swipe left to change a value back. Tap once to hear the current item again. Tap with two fingers to go back."),
        section("Steering", "Swipe up, down, left or right with one finger, anywhere on the screen, to turn. You cannot turn straight back on yourself. You hear a short click when a turn is accepted. Four large buttons are also on screen."),
        section("Other gestures", "Double-tap for safe direction guidance. Touch and hold for a scan. Triple-tap for status. Tap with two fingers to pause."),
        section("Food guidance", "The food chime comes from where the food really is. The closer you get, the louder and higher it becomes. Moving away makes it quieter and lower. Your own snake sound comes from straight ahead, so when the two sounds line up you are heading at the food. A short bright chime means the food is exactly in line with the snake."),
        section("Wall hum", "A low steady hum starts when a wall is three steps away and gets louder as you get closer. It also plays on the left or right if a wall is close on that side."),
        section("Food sound", "Food makes a bright two-note bloop that comes from the food's direction. It repeats faster as you get closer. A lower-pitched bloop means the food is behind you."),
        section("Wall warnings", "A low hollow buzz comes from the wall ahead. It speeds up and rises in pitch as the wall gets closer, and the game says how many steps remain."),
        section("Body warnings", "A higher rasping rattle comes from the direction of your own body. The game also says when a left or right turn is unsafe. Your tail cell is safe to enter while you are not eating."),
        section("Safe direction guidance", "Double-tap during play. The game tells you whether forward is clear and which turns are safe. It never turns the snake for you."),
        section("Scan and status", "Scan plays one sound to the left, ahead and right, then tells you what is there. Status tells you your score, level, length, direction, where the food is, and which directions are safe."),
        section("Crash sounds", "A deep thud means you hit a wall. A crunchy crackle means you hit your own body."),
        section("Practice mode", "In practice mode the snake moves very slowly and cannot crash. If you bump into something, the game explains how to continue."),
        MenuItem("Back", onActivate = onBack)
    )
    AudioMenu(vm, "Tutorial", vm.menuIntro("Tutorial"), items, onBack)
}

@Composable
fun AboutScreen(vm: GameViewModel, onBack: () -> Unit) {
    val items = listOf(
        MenuItem("Snake Audio Adventure", "version $APP_VERSION", onActivate = {
            vm.say("Snake Audio Adventure, version $APP_VERSION. An audio-first Snake game for blind and visually impaired players.")
        }),
        MenuItem("Developer", DEVELOPER, onActivate = { vm.say("This game is developed by $DEVELOPER.") }),
        MenuItem("Audio engine", "OpenAL Soft", onActivate = {
            vm.say("3D sound uses OpenAL Soft with its built-in head-related transfer function data. OpenAL Soft is licensed under the GNU Lesser General Public License, and its source code is included with the project. HRTF is not personalized, so front and back hearing varies between people.")
        }),
        MenuItem("Back", onActivate = onBack)
    )
    AudioMenu(vm, "About", "About. Snake Audio Adventure is developed by $DEVELOPER.", items, onBack)
}
