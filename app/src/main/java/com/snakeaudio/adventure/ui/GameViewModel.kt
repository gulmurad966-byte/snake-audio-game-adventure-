package com.snakeaudio.adventure.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.snakeaudio.adventure.accessibility.Speaker
import com.snakeaudio.adventure.accessibility.SpeechPriority
import com.snakeaudio.adventure.audio.AudioEngine
import com.snakeaudio.adventure.audio.AudioFocusHelper
import com.snakeaudio.adventure.audio.AudioRouteMonitor
import com.snakeaudio.adventure.audio.AudioRules
import com.snakeaudio.adventure.audio.DangerCue
import com.snakeaudio.adventure.audio.FoodGuidance
import com.snakeaudio.adventure.audio.WallHum
import com.snakeaudio.adventure.game.DangerReport
import com.snakeaudio.adventure.audio.RouteState
import com.snakeaudio.adventure.audio.SoundCategory
import com.snakeaudio.adventure.audio.SoundId
import com.snakeaudio.adventure.audio.SpokenWarningPlanner
import com.snakeaudio.adventure.audio.WarningPlanner
import com.snakeaudio.adventure.game.DangerPredictor
import com.snakeaudio.adventure.game.DeathCause
import com.snakeaudio.adventure.game.Direction
import com.snakeaudio.adventure.game.GameConfig
import com.snakeaudio.adventure.game.GameMode
import com.snakeaudio.adventure.game.GameStatus
import com.snakeaudio.adventure.game.GuidanceAdvisor
import com.snakeaudio.adventure.game.Hazard
import com.snakeaudio.adventure.game.Relative
import com.snakeaudio.adventure.game.RelativePosition
import com.snakeaudio.adventure.game.SnakeGame
import com.snakeaudio.adventure.game.StepResult
import com.snakeaudio.adventure.game.TurnTiming
import com.snakeaudio.adventure.game.relativePosition
import com.snakeaudio.adventure.settings.AudioMode
import com.snakeaudio.adventure.settings.Settings
import com.snakeaudio.adventure.spatial.SpatialParams
import com.snakeaudio.adventure.storage.SettingsRepository
import com.snakeaudio.adventure.storage.Stats
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Glue between the pure game logic and Android. Runs the fixed-timestep loop on the main thread (so game state is
 * never touched concurrently), turns game events into audio cues and speech, and exposes UI state.
 * Gameplay never depends on TalkBack: all information comes from the game's own sound engine and voice.
 */
class GameViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = SettingsRepository(app)
    val audio = AudioEngine(app)
    private val speaker = Speaker(app)
    private val planner = WarningPlanner()
    private val spokenPlanner = SpokenWarningPlanner()
    private val focus = AudioFocusHelper(app) { onFocusLost() }
    private val routeMonitor = AudioRouteMonitor(app) { state, disconnected -> onRouteChange(state, disconnected) }

    // The ViewModel is the source of truth for settings; DataStore is loaded once and written on every change.
    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()
    val stats: StateFlow<Stats> = repo.stats.stateIn(viewModelScope, SharingStarted.Eagerly, Stats())
    fun highScore(mode: GameMode): Flow<Int> = repo.highScore(mode)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()
    val status: StateFlow<GameStatus> =
        ui.map { it.status }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, GameStatus.READY)
    private val _route = MutableStateFlow(RouteState.SPEAKER_ONLY)
    val route: StateFlow<RouteState> = _route.asStateFlow()

    private var game = SnakeGame(GameConfig())
    private var mode = GameMode.CLASSIC
    private var active = false
    private var highScore = 0
    private var newHigh = false
    private var countdown: Int? = null
    private var skipIntro = false
    private var instructionsGiven = false
    private var forwardDanger = false
    private var bumpStreak = 0
    private var lastStepAt = 0L
    private var moveIndex = 0
    private var welcomed = false
    private var menuHintCount = 0
    private var restartOnForeground = false
    private var lastFoodDist = -1
    private var foodTrend = 0
    private var lastTrendSpoken = 0
    private var wasLocked = false

    private var loopJob: Job? = null
    private var beaconJob: Job? = null
    private var deathJob: Job? = null
    private var scanJob: Job? = null
    private var introJob: Job? = null
    private var calibJob: Job? = null

    init {
        viewModelScope.launch {
            val s = repo.settings.first()
            _settings.value = s
            applySettings(s)
        }
        speaker.onSpeakingChanged = { speaking -> audio.speechActive = speaking }
        routeMonitor.start()
        _route.value = routeMonitor.current()
    }

    private fun applySettings(s: Settings) {
        audio.settings = s
        speaker.guidanceEnabled = s.speechGuidance
        speaker.volume = s.speechVolume
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        val next = transform(_settings.value)
        _settings.value = next
        applySettings(next)
        viewModelScope.launch { repo.update { transform(it) } }
    }

    fun resetSettings() = updateSettings { Settings() }

    // ---- speech helpers ------------------------------------------------------------------------

    fun say(
        text: String,
        priority: SpeechPriority = SpeechPriority.NORMAL,
        optional: Boolean = false,
        queue: Boolean = false
    ) = speaker.speak(text, priority, optional, queue)

    fun stopSpeech() = speaker.stop()

    /** Welcome and developer attribution once per app launch; TalkBack advice if touch exploration is on. */
    fun announceStartup(talkBackOn: Boolean) {
        if (welcomed) return
        welcomed = true
        say("Welcome to Snake Audio Adventure. This game is developed by Awais Lovely.")
        if (talkBackOn) {
            say(
                "For the best gaming experience, please turn off TalkBack. Snake Audio Adventure has its own " +
                    "built-in audio guidance and gesture controls.",
                queue = true
            )
        }
    }

    /** Menu title, with gesture instructions for the first couple of menus only. */
    fun menuIntro(title: String): String {
        menuHintCount++
        return if (menuHintCount <= 2) {
            "$title. Swipe up or down to browse. Swipe right or double-tap to select. Two-finger tap to go back."
        } else title
    }

    private suspend fun awaitSpeech(maxMs: Int = 20_000) {
        delay(150)
        var waited = 0
        while (speaker.isSpeaking && waited < maxMs) { delay(50); waited += 50 }
    }

    // ---- lifecycle -----------------------------------------------------------------------------

    fun onForeground() {
        audio.start()
        _route.value = routeMonitor.current()
        if (restartOnForeground) {
            restartOnForeground = false
            if (active) startGame(mode)
        }
    }

    /** App no longer visible: pause silently, stop speech, release the audio thread. */
    fun onBackground() {
        if (game.status == GameStatus.RUNNING) {
            game.pause()
            loopJob?.cancel(); beaconJob?.cancel()
            publish()
        } else if (active && game.status == GameStatus.READY) {
            introJob?.cancel()
            restartOnForeground = true
        }
        scanJob?.cancel(); calibJob?.cancel()
        speaker.stop()
        audio.stop()
    }

    override fun onCleared() {
        cancelJobs()
        routeMonitor.stop()
        focus.abandon()
        audio.release()
        speaker.shutdown()
    }

    // ---- game flow -----------------------------------------------------------------------------

    fun startGame(mode: GameMode) {
        cancelJobs()
        this.mode = mode
        val s = _settings.value
        game = SnakeGame(GameConfig(difficulty = s.difficulty, mode = mode, speed = s.gameSpeed))
        planner.reset()
        spokenPlanner.reset()
        audio.priority.reset()
        audio.forceBinaural = mode == GameMode.AUDIO_3D
        newHigh = false
        bumpStreak = 0
        forwardDanger = false
        resetFoodGuidance()
        skipIntro = false
        countdown = null
        active = true
        focus.request()
        audio.clearTransient()
        viewModelScope.launch {
            highScore = repo.highScore(mode).first()
            publish()
        }
        publish()
        introJob = viewModelScope.launch { runIntroAndCountdown(mode) }
    }

    fun restart() = startGame(mode)

    private fun modeIntro(m: GameMode) = when (m) {
        GameMode.CLASSIC -> "Classic mode."
        GameMode.AUDIO_3D -> "3D audio mode. Listen to where each sound comes from."
        GameMode.PRACTICE ->
            "Practice mode. The snake moves very slowly and cannot crash. If you bump into something, I will tell you how to continue."
        GameMode.CHALLENGE -> "Challenge mode. The game speeds up quickly."
    }

    private suspend fun runIntroAndCountdown(m: GameMode) {
        val text = StringBuilder(modeIntro(m))
        if (_route.value == RouteState.SPEAKER_ONLY) {
            text.append(" No headphones detected. For directional audio, please use stereo headphones.")
        }
        if (!instructionsGiven) {
            instructionsGiven = true
            text.append(
                " Swipe up, down, left or right to turn the snake. Double-tap for safe direction guidance." +
                    " Touch and hold for a scan. Triple-tap for status. Tap with two fingers to pause." +
                    " Double-tap now to skip these instructions."
            )
        }
        say(text.toString())
        delay(200)
        var waited = 0
        while (speaker.isSpeaking && !skipIntro && waited < 60_000) { delay(50); waited += 50 }
        if (skipIntro) speaker.stop()

        for (n in 3 downTo 1) {
            countdown = n
            publish()
            audio.play(SoundId.UI_CLICK, SoundCategory.UI, force = true)
            say(AudioRules.word(n).replaceFirstChar { it.uppercase() }, SpeechPriority.HIGH)
            delay(1000)
        }
        countdown = null
        say("Go!", SpeechPriority.HIGH)
        game.start()
        lastStepAt = SystemClock.elapsedRealtime()
        audio.startAmbience()
        publish()
        launchLoop()
        launchBeacon()
    }

    fun pause() {
        if (game.status != GameStatus.RUNNING) return
        game.pause()
        loopJob?.cancel(); beaconJob?.cancel(); scanJob?.cancel()
        audio.clearHum()
        audio.clearTransient()
        audio.stopAmbience()
        say("Paused. Score ${game.score}.", SpeechPriority.HIGH)
        publish()
    }

    fun resume() {
        if (game.status != GameStatus.PAUSED) return
        game.resume()
        bumpStreak = 0
        resetFoodGuidance()
        audio.startAmbience()
        say("Resumed.", SpeechPriority.HIGH)
        lastStepAt = SystemClock.elapsedRealtime()
        publish()
        launchLoop()
        launchBeacon()
    }

    fun togglePause() { if (game.status == GameStatus.RUNNING) pause() else resume() }

    fun leaveGame() {
        cancelJobs()
        active = false
        restartOnForeground = false
        audio.clearHum()
        audio.stopAmbience()
        audio.clearTransient()
        audio.forceBinaural = false
        focus.abandon()
        speaker.stop()
        game = SnakeGame(GameConfig())
        publish()
    }

    private fun cancelJobs() {
        loopJob?.cancel(); beaconJob?.cancel(); deathJob?.cancel()
        scanJob?.cancel(); introJob?.cancel(); calibJob?.cancel()
    }

    // ---- input ---------------------------------------------------------------------------------

    fun onDirection(d: Direction) {
        if (!game.queueDirection(d)) return
        val h = game.heading
        val pos = when (d) {
            h.turnLeft -> RelativePosition(0, -3)
            h.turnRight -> RelativePosition(0, 3)
            else -> RelativePosition(3, 0)
        }
        // Short whoosh toward the new side: the listener's frame turns with the snake, so this tells the player
        // which way the front is about to move.
        audio.play(SoundId.WHOOSH, SoundCategory.UI, pos, gain = 0.8f)
        if (mode == GameMode.PRACTICE) say(d.name.lowercase(), SpeechPriority.LOW, optional = true)

        // Responsive turns: do not make the player wait for the scheduled tick. Once 40% of the step has passed, take the
        // step now (still exactly one cell) and restart the timer. See TurnTiming.
        val now = SystemClock.elapsedRealtime()
        if (game.status == GameStatus.RUNNING && TurnTiming.shouldStepNow(now - lastStepAt, game.tickIntervalMs)) {
            loopJob?.cancel()
            tick()
            if (game.status == GameStatus.RUNNING) launchLoop()
        }
    }

    /** Taps on the game surface: 2 = safe direction guidance (or skip the intro), 3 = status. */
    fun onTaps(count: Int) {
        when (game.status) {
            GameStatus.RUNNING -> when (count) {
                2 -> guidance()
                3 -> speakStatus()
            }
            GameStatus.READY -> if (active && count >= 2) skipIntro = true
            else -> Unit
        }
    }

    fun onLongPress() { if (game.status == GameStatus.RUNNING) scan() }

    // ---- game loop -----------------------------------------------------------------------------

    private fun launchLoop() {
        loopJob?.cancel()
        loopJob = viewModelScope.launch {
            var next = SystemClock.elapsedRealtime() + game.tickIntervalMs
            while (isActive && game.status == GameStatus.RUNNING) {
                val wait = next - SystemClock.elapsedRealtime()
                if (wait > 0) delay(wait)
                if (!isActive || game.status != GameStatus.RUNNING) break
                tick()
                val interval = game.tickIntervalMs
                next += interval
                val now = SystemClock.elapsedRealtime()
                if (next < now - 2 * interval) next = now // never "catch up" with a burst of steps
            }
        }
    }

    private fun tick() {
        lastStepAt = SystemClock.elapsedRealtime()
        when (val r = game.step()) {
            is StepResult.Moved -> { bumpStreak = 0; afterMove() }
            is StepResult.AteFood -> {
                bumpStreak = 0
                resetFoodGuidance()
                audio.play(SoundId.FOOD_EAT, SoundCategory.FOOD_COLLECT)
                if (r.levelUp) {
                    viewModelScope.launch {
                        delay(380)
                        if (game.status == GameStatus.RUNNING) {
                            audio.play(SoundId.LEVEL_UP, SoundCategory.FOOD_COLLECT)
                            say("Level ${r.level}. Score ${r.score}.", SpeechPriority.HIGH, queue = true)
                        }
                    }
                }
                afterMove()
            }
            is StepResult.Bumped -> onBump(r)
            is StepResult.Died -> onDeath(r)
            is StepResult.Won -> onWin(r)
            StepResult.Ignored -> Unit
        }
        publish()
    }

    private fun afterMove() {
        val s = _settings.value
        val interval = game.tickIntervalMs
        val report = DangerPredictor.predict(game)
        val cues = planner.plan(report, game.head, game.heading, s.wallSensitivity, s.bodySensitivity, interval)

        // 1. danger sounds first so they win the priority race
        for (c in cues) playCue(c)
        forwardDanger = cues.any { it.relative == Relative.FORWARD }

        // 2. spoken warnings (the one-step warning is critical and always spoken)
        val guidance = GuidanceAdvisor.advise(report)
        for (w in spokenPlanner.plan(cues, guidance, s.safeGuidance)) {
            say(w.text, if (w.critical) SpeechPriority.CRITICAL else SpeechPriority.HIGH, optional = !w.critical)
        }

        // 3. snake movement sound (every other step when the game is fast so it never becomes a buzz)
        if (s.moveSoundEnabled && (interval >= 400 || moveIndex % 2 == 0)) {
            val ids = arrayOf(SoundId.MOVE_1, SoundId.MOVE_2, SoundId.MOVE_3)
            // With food guidance the snake's own sound comes from the heading side (ahead), so it can be compared
            // with the food chime. Without it, the sound stays just behind the head as before.
            val slither = if (s.foodGuidance) RelativePosition(2, 0) else RelativePosition(-1, 0)
            audio.play(ids[moveIndex % 3], SoundCategory.MOVEMENT, slither)
        }
        moveIndex++

        updateFoodGuidance(s)
        updateWallHum(report)
    }

    /** The food beacon runs on its own timer so its rhythm does not depend on the snake's slow step rate. */
    private fun launchBeacon() {
        beaconJob?.cancel()
        beaconJob = viewModelScope.launch {
            delay(1200)
            while (isActive) {
                var wait = 1000L
                val food = game.food
                if (game.status == GameStatus.RUNNING && food != null && !forwardDanger) {
                    val s = _settings.value
                    val rel = relativePosition(game.head, game.heading, food)
                    val dist = AudioRules.manhattan(rel)
                    val practice = mode == GameMode.PRACTICE
                    if (s.foodGuidance) {
                        val gp = FoodGuidance.params(dist, game.config.width + game.config.height, foodTrend, practice)
                        // Plain stereo panning cannot separate front from back, so add a mild pitch drop for "behind".
                        val behind = if (rel.ahead < 0 && s.audioMode == AudioMode.STEREO_PAN) 0.85f else 1f
                        audio.play(SoundId.FOOD_BEACON, SoundCategory.FOOD_LOCATION, rel, gain = gp.gain, rate = gp.rate * behind)
                    } else {
                        audio.play(SoundId.FOOD_BEACON, SoundCategory.FOOD_LOCATION, rel, rate = if (rel.ahead < 0) 0.75f else 1f)
                    }
                    val base = AudioRules.beaconIntervalMs(dist, s.beaconRate)
                    wait = if (practice) (base * 0.8f).toLong().coerceAtLeast(350L) else base
                }
                delay(wait)
            }
        }
    }

    private fun resetFoodGuidance() {
        lastFoodDist = -1
        foodTrend = 0
        lastTrendSpoken = 0
        wasLocked = false
    }

    /** After every step: work out whether the snake is getting closer, and play the "locked on" chime once. */
    private fun updateFoodGuidance(s: Settings) {
        val food = game.food
        if (food == null) { resetFoodGuidance(); return }
        val rel = relativePosition(game.head, game.heading, food)
        val d = AudioRules.manhattan(rel)
        foodTrend = if (lastFoodDist < 0) 0 else (d - lastFoodDist).coerceIn(-1, 1)
        lastFoodDist = d
        if (!s.foodGuidance) { wasLocked = false; return }
        val locked = FoodGuidance.isLockedOn(rel)
        if (locked && !wasLocked && !forwardDanger) {
            audio.play(SoundId.LOCKED_ON, SoundCategory.FOOD_LOCATION, rel)
            if (mode == GameMode.PRACTICE) say("Food is straight ahead.", SpeechPriority.LOW, optional = true)
        }
        wasLocked = locked
        if (mode == GameMode.PRACTICE && foodTrend != 0 && foodTrend != lastTrendSpoken) {
            lastTrendSpoken = foodTrend
            say(if (foodTrend < 0) "Getting closer." else "Moving away from the food.", SpeechPriority.LOW, optional = true)
        }
    }

    /** Low steady hum from walls within three steps: ahead, left and right. Off (silent) when the walls are farther. */
    private fun updateWallHum(report: DangerReport) {
        val f = report.forward.wallSteps
        val l = report.left.wallSteps
        val r = report.right.wallSteps
        audio.setHum(0, RelativePosition(f, 0), WallHum.gain(f, true))
        audio.setHum(1, RelativePosition(0, -l), WallHum.gain(l, false))
        audio.setHum(2, RelativePosition(0, r), WallHum.gain(r, false))
    }

    private fun playCue(c: DangerCue) {
        val id = when (c.hazard) {
            Hazard.WALL -> if (c.critical) SoundId.WALL_WARN_CRITICAL else SoundId.WALL_WARN
            Hazard.BODY -> if (c.critical) SoundId.BODY_WARN_CRITICAL else SoundId.BODY_WARN
        }
        val category = if (c.critical) SoundCategory.IMMEDIATE_DANGER else SoundCategory.DANGER_WARNING
        audio.play(id, category, c.position, gain = 0.55f + 0.45f * c.urgency, rate = 1f + 0.4f * c.urgency)
    }

    private fun causeWord(c: DeathCause) = if (c == DeathCause.WALL) "the wall" else "your own body"

    /** Practice mode: the snake stayed put. Explain what happened and how to continue. */
    private fun onBump(r: StepResult.Bumped) {
        bumpStreak++
        val advice = GuidanceAdvisor.advise(DangerPredictor.predict(game)).turnAdvice
        if (bumpStreak == 1) {
            audio.play(if (r.cause == DeathCause.WALL) SoundId.WALL_CRASH else SoundId.BODY_CRASH, SoundCategory.COLLISION, RelativePosition(1, 0))
            say("You hit ${causeWord(r.cause)}. $advice", SpeechPriority.CRITICAL)
        } else if (bumpStreak % 4 == 0) {
            say("Still blocked. $advice", SpeechPriority.HIGH)
        }
    }

    private fun onDeath(r: StepResult.Died) {
        loopJob?.cancel(); beaconJob?.cancel()
        audio.clearHum()
        audio.stopAmbience()
        audio.clearTransient()
        val crash = if (r.cause == DeathCause.WALL) SoundId.WALL_CRASH else SoundId.BODY_CRASH
        audio.play(crash, SoundCategory.COLLISION, RelativePosition(1, 0))
        val eaten = game.foodEaten
        deathJob = viewModelScope.launch {
            newHigh = repo.submitScore(mode, r.finalScore, eaten)
            highScore = maxOf(highScore, r.finalScore)
            publish()
            delay(800)
            audio.play(SoundId.GAME_OVER, SoundCategory.COLLISION)
            delay(1500)
            say(
                "Game over. You hit ${causeWord(r.cause)}. Final score ${r.finalScore}." +
                    (if (newHigh) " New high score!" else " High score is $highScore.") +
                    " Swipe up or down for options.",
                SpeechPriority.CRITICAL
            )
        }
    }

    private fun onWin(r: StepResult.Won) {
        loopJob?.cancel(); beaconJob?.cancel()
        audio.clearHum()
        audio.stopAmbience()
        audio.clearTransient()
        audio.play(SoundId.LEVEL_UP, SoundCategory.COLLISION)
        val eaten = game.foodEaten
        deathJob = viewModelScope.launch {
            newHigh = repo.submitScore(mode, r.finalScore, eaten)
            highScore = maxOf(highScore, r.finalScore)
            publish()
            delay(900)
            say("You filled the entire board! Final score ${r.finalScore}." + if (newHigh) " New high score!" else "", SpeechPriority.CRITICAL)
        }
    }

    // ---- on-demand audio commands --------------------------------------------------------------

    private fun dirWord(d: Direction) = d.name.lowercase()

    private fun safeList(g: com.snakeaudio.adventure.game.Guidance): String {
        val l = ArrayList<String>(3)
        if (g.forwardClear) l.add("forward")
        if (g.leftSafe) l.add("left")
        if (g.rightSafe) l.add("right")
        return if (l.isEmpty()) "none" else l.joinToString(", ")
    }

    /** Safe Direction Guidance: describes and recommends; never turns the snake by itself. */
    fun guidance() {
        if (game.status != GameStatus.RUNNING) return
        if (!_settings.value.safeGuidance) {
            say("Safe direction guidance is turned off in settings.", SpeechPriority.HIGH)
            return
        }
        val g = GuidanceAdvisor.advise(DangerPredictor.predict(game))
        val rec = g.recommended
        if (rec != null) {
            val pos = when (rec) {
                Relative.LEFT -> RelativePosition(0, -3)
                Relative.FORWARD -> RelativePosition(3, 0)
                Relative.RIGHT -> RelativePosition(0, 3)
            }
            audio.play(SoundId.SCAN_CLEAR, SoundCategory.SAFE_DIRECTION, pos, rate = 1.5f)
        }
        val food = game.food
        val foodText = if (food != null && g.forwardClear) {
            " Food is ${AudioRules.describeFood(relativePosition(game.head, game.heading, food))}."
        } else ""
        say(g.message + foodText, SpeechPriority.HIGH)
    }

    fun speakStatus() {
        if (game.status != GameStatus.RUNNING && game.status != GameStatus.PAUSED) return
        val report = DangerPredictor.predict(game)
        val g = GuidanceAdvisor.advise(report)
        val food = game.food
        val foodText = if (food != null) {
            AudioRules.describeFood(relativePosition(game.head, game.heading, food))
        } else "none"
        say(
            "Score ${game.score}. Level ${game.level}. Length ${game.length}. Moving ${dirWord(game.heading)}. " +
                "Food is $foodText. Forward: ${GuidanceAdvisor.describe(report.forward)}. " +
                "Safe directions: ${safeList(g)}.",
            SpeechPriority.HIGH
        )
    }

    /** Spatial scan: one cue to the left, ahead and right (pitch rises left to right), then a spoken summary. */
    fun scan() {
        if (game.status != GameStatus.RUNNING) return
        scanJob?.cancel()
        val report = DangerPredictor.predict(game)
        val g = GuidanceAdvisor.advise(report)
        scanJob = viewModelScope.launch {
            val order = listOf(report.left to 1.0f, report.forward to 1.26f, report.right to 1.5f)
            for ((d, pitch) in order) {
                val pos = when (d.relative) {
                    Relative.LEFT -> RelativePosition(0, -3)
                    Relative.FORWARD -> RelativePosition(3, 0)
                    Relative.RIGHT -> RelativePosition(0, 3)
                }
                val body = d.bodySteps
                when {
                    body != null && body <= 4 -> audio.play(SoundId.BODY_WARN, SoundCategory.SAFE_DIRECTION, pos, force = true)
                    d.wallSteps <= 3 -> audio.play(SoundId.WALL_WARN, SoundCategory.SAFE_DIRECTION, pos, force = true)
                    else -> audio.play(SoundId.SCAN_CLEAR, SoundCategory.SAFE_DIRECTION, pos, rate = pitch, force = true)
                }
                delay(380)
            }
            say(
                "Left: ${GuidanceAdvisor.describe(report.left)}. Ahead: ${GuidanceAdvisor.describe(report.forward)}. " +
                    "Right: ${GuidanceAdvisor.describe(report.right)}. Safe paths: ${safeList(g)}.",
                SpeechPriority.HIGH
            )
        }
    }

    // ---- calibration and previews ----------------------------------------------------------------

    fun previewFood() { audio.play(SoundId.FOOD_BEACON, SoundCategory.UI, RelativePosition(3, 0), force = true) }
    fun previewMove() { audio.play(SoundId.MOVE_1, SoundCategory.UI, RelativePosition(-1, 0), force = true) }
    fun previewWall() { audio.play(SoundId.WALL_WARN, SoundCategory.UI, RelativePosition(3, 0), force = true) }
    fun previewBody() { audio.play(SoundId.BODY_WARN, SoundCategory.UI, RelativePosition(0, 2), force = true) }

    fun previewBackground() {
        audio.startAmbience()
        viewModelScope.launch {
            delay(1500)
            if (!active || game.status != GameStatus.RUNNING) audio.stopAmbience()
        }
    }

    private fun demoPosition(dir: Int) = when (dir.mod(4)) {
        0 -> RelativePosition(4, 0)
        1 -> RelativePosition(0, 4)
        2 -> RelativePosition(-4, 0)
        else -> RelativePosition(0, -4)
    }

    /** Plays one sound from front (0), right (1), back (2) or left (3). Waits for the menu's speech to finish first. */
    fun demoSound(kind: DemoSound, dir: Int) {
        calibJob?.cancel()
        calibJob = viewModelScope.launch {
            awaitSpeech(3000)
            val pos = demoPosition(dir)
            val ids = when (kind) {
                DemoSound.FOOD_CHIME -> listOf(SoundId.FOOD_BEACON)
                DemoSound.LOCKED_ON -> listOf(SoundId.LOCKED_ON)
                DemoSound.WALL_HUM -> listOf(SoundId.WALL_HUM)
                DemoSound.SNAKE_SLITHER -> listOf(SoundId.MOVE_1, SoundId.MOVE_2, SoundId.MOVE_3, SoundId.MOVE_1)
                DemoSound.TURN_WHOOSH -> listOf(SoundId.WHOOSH)
                DemoSound.WALL_WARNING -> listOf(SoundId.WALL_WARN)
                DemoSound.BODY_WARNING -> listOf(SoundId.BODY_WARN)
            }
            for (id in ids) {
                audio.play(id, SoundCategory.UI, pos, force = true)
                if (ids.size > 1) delay(450)
            }
        }
    }

    fun headphoneCheck() {
        say(
            when (_route.value) {
                RouteState.HEADPHONES -> "Headphones detected. Directional audio should work."
                RouteState.MONO_HEADSET ->
                    "The connected audio device is mono. Mono audio cannot provide reliable directional positioning."
                RouteState.SPEAKER_ONLY ->
                    "No headphones detected. The phone speaker cannot provide reliable directional positioning. Please connect stereo headphones."
            }
        )
    }

    private fun calibrationPosition(k: TestSound): RelativePosition? = when (k) {
        TestSound.DIRECT_LEFT -> RelativePosition(0, -4)
        TestSound.DIRECT_RIGHT -> RelativePosition(0, 4)
        TestSound.FRONT_CENTER -> RelativePosition(4, 0)
        TestSound.REAR_CENTER -> RelativePosition(-4, 0)
        TestSound.FRONT_LEFT -> RelativePosition(3, -3)
        TestSound.FRONT_RIGHT -> RelativePosition(3, 3)
        TestSound.REAR_LEFT -> RelativePosition(-3, -3)
        TestSound.REAR_RIGHT -> RelativePosition(-3, 3)
        else -> null
    }

    private fun calibrationSpeech(k: TestSound) = when (k) {
        TestSound.DIRECT_LEFT -> "Direct left. The sound should be at your left ear."
        TestSound.DIRECT_RIGHT -> "Direct right. The sound should be at your right ear."
        TestSound.FRONT_CENTER -> "Front center. The sound should seem ahead of you, in the middle."
        TestSound.REAR_CENTER -> "Rear center. The sound should seem behind you and a little duller. This is the hardest direction to hear."
        TestSound.FRONT_LEFT -> "Front left. The sound should seem ahead of you and to the left."
        TestSound.FRONT_RIGHT -> "Front right. The sound should seem ahead of you and to the right."
        TestSound.REAR_LEFT -> "Rear left. The sound should seem behind you and to the left."
        TestSound.REAR_RIGHT -> "Rear right. The sound should seem behind you and to the right."
        TestSound.FOOD -> "Food sound."
        TestSound.WALL_WARNING -> "Wall danger sound."
        TestSound.BODY_WARNING -> "Body danger sound."
        TestSound.WALL_COLLISION -> "Wall crash sound."
        TestSound.BODY_COLLISION -> "Body crash sound."
        TestSound.GAME_OVER -> "Game over sound."
    }

    private fun playTestSound(k: TestSound) {
        val ui = SoundCategory.UI
        val pos = calibrationPosition(k)
        when {
            k == TestSound.DIRECT_LEFT -> audio.play(SoundId.TEST_TONE, ui, force = true, raw = SpatialParams(1f, 0f))
            k == TestSound.DIRECT_RIGHT -> audio.play(SoundId.TEST_TONE, ui, force = true, raw = SpatialParams(0f, 1f))
            pos != null -> audio.play(SoundId.TEST_TONE, ui, pos, force = true)
            k == TestSound.FOOD -> audio.play(SoundId.FOOD_BEACON, ui, RelativePosition(3, -2), force = true)
            k == TestSound.WALL_WARNING -> audio.play(SoundId.WALL_WARN, ui, RelativePosition(3, 0), force = true)
            k == TestSound.BODY_WARNING -> audio.play(SoundId.BODY_WARN, ui, RelativePosition(0, 2), force = true)
            k == TestSound.WALL_COLLISION -> audio.play(SoundId.WALL_CRASH, ui, RelativePosition(1, 0), force = true)
            k == TestSound.BODY_COLLISION -> audio.play(SoundId.BODY_CRASH, ui, RelativePosition(1, 0), force = true)
            else -> audio.play(SoundId.GAME_OVER, ui, force = true)
        }
    }

    /** Explains the direction in speech, then plays the sound twice. */
    fun calibrate(k: TestSound) {
        calibJob?.cancel()
        calibJob = viewModelScope.launch { runCalibration(k) }
    }

    private suspend fun runCalibration(k: TestSound) {
        say(calibrationSpeech(k))
        awaitSpeech(8000)
        repeat(2) {
            playTestSound(k)
            delay(if (k == TestSound.GAME_OVER) 1500 else 900)
        }
    }

    fun calibrateAll() {
        calibJob?.cancel()
        calibJob = viewModelScope.launch {
            val order = listOf(
                TestSound.DIRECT_LEFT, TestSound.DIRECT_RIGHT, TestSound.FRONT_CENTER, TestSound.REAR_CENTER,
                TestSound.FRONT_LEFT, TestSound.FRONT_RIGHT, TestSound.REAR_LEFT, TestSound.REAR_RIGHT
            )
            for (k in order) {
                runCalibration(k)
                delay(400)
            }
            say("Calibration finished.")
        }
    }

    // ---- callbacks -----------------------------------------------------------------------------

    private fun onRouteChange(state: RouteState, disconnected: Boolean) {
        _route.value = state
        if (disconnected) {
            val wasRunning = game.status == GameStatus.RUNNING
            if (wasRunning) pause()
            say("Headphones disconnected." + if (wasRunning) " Game paused." else "", SpeechPriority.CRITICAL)
        }
    }

    private fun onFocusLost() {
        if (game.status == GameStatus.RUNNING) pause()
    }

    private fun publish() {
        _ui.value = UiState(
            width = game.config.width,
            height = game.config.height,
            snake = game.snake,
            food = game.food,
            heading = game.heading,
            score = game.score,
            level = game.level,
            highScore = maxOf(highScore, game.score),
            status = game.status,
            countdown = countdown,
            deathCause = game.deathCause,
            mode = mode,
            newHighScore = newHigh,
            active = active
        )
    }
}
