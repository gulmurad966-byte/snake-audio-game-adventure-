package com.snakeaudio.adventure.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.snakeaudio.adventure.game.Difficulty
import com.snakeaudio.adventure.game.GameMode
import com.snakeaudio.adventure.game.GameSpeed
import com.snakeaudio.adventure.settings.BeaconRate
import com.snakeaudio.adventure.settings.AudioMode
import com.snakeaudio.adventure.settings.Sensitivity
import com.snakeaudio.adventure.settings.Settings
import com.snakeaudio.adventure.settings.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.snakeStore: DataStore<Preferences> by preferencesDataStore(name = "snake_audio")

data class Stats(val gamesPlayed: Int = 0, val totalFood: Int = 0)

private val K_SPATIAL = booleanPreferencesKey("spatial_audio")
private val K_AUDIO_MODE = stringPreferencesKey("audio_mode")
private val K_REAL_HRTF = booleanPreferencesKey("real_hrtf")
private val K_FOOD_VOL = floatPreferencesKey("food_volume")
private val K_BEACON = stringPreferencesKey("beacon_rate")
private val K_FOOD_GUIDE = booleanPreferencesKey("food_guidance")
private val K_MOVE_ON = booleanPreferencesKey("move_sound_enabled")
private val K_MOVE_VOL = floatPreferencesKey("move_volume")
private val K_WALL_VOL = floatPreferencesKey("wall_volume")
private val K_BODY_VOL = floatPreferencesKey("body_volume")
private val K_BG_VOL = floatPreferencesKey("background_volume")
private val K_SPEECH_ON = booleanPreferencesKey("speech_guidance")
private val K_SAFE_GUIDE = booleanPreferencesKey("safe_guidance")
private val K_SPEECH_VOL = floatPreferencesKey("speech_volume")
private val K_SWIPE = booleanPreferencesKey("swipe_controls")
private val K_BUTTONS = booleanPreferencesKey("direction_buttons")
private val K_DIFFICULTY = stringPreferencesKey("difficulty")
private val K_GAME_SPEED = stringPreferencesKey("game_speed")
private val K_WALL_SENS = stringPreferencesKey("wall_sensitivity")
private val K_BODY_SENS = stringPreferencesKey("body_sensitivity")
private val K_THEME = stringPreferencesKey("theme")
private val K_GAMES = intPreferencesKey("stats_games_played")
private val K_FOOD_TOTAL = intPreferencesKey("stats_total_food")

private fun highKey(mode: GameMode) = intPreferencesKey("high_score_${mode.name.lowercase()}")

private inline fun <reified E : Enum<E>> enumOf(name: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default

private fun Preferences.toSettings(): Settings {
    val d = Settings()
    fun vol(k: Preferences.Key<Float>, def: Float) = (this[k] ?: def).coerceIn(0f, 1f)
    return Settings(
        spatialAudio = this[K_SPATIAL] ?: d.spatialAudio,
        audioMode = enumOf(this[K_AUDIO_MODE], d.audioMode),
        realHrtf = this[K_REAL_HRTF] ?: d.realHrtf,
        foodVolume = vol(K_FOOD_VOL, d.foodVolume),
        beaconRate = enumOf(this[K_BEACON], d.beaconRate),
        foodGuidance = this[K_FOOD_GUIDE] ?: d.foodGuidance,
        moveSoundEnabled = this[K_MOVE_ON] ?: d.moveSoundEnabled,
        moveVolume = vol(K_MOVE_VOL, d.moveVolume),
        wallVolume = vol(K_WALL_VOL, d.wallVolume),
        bodyVolume = vol(K_BODY_VOL, d.bodyVolume),
        backgroundVolume = vol(K_BG_VOL, d.backgroundVolume),
        speechGuidance = this[K_SPEECH_ON] ?: d.speechGuidance,
        speechVolume = vol(K_SPEECH_VOL, d.speechVolume),
        safeGuidance = this[K_SAFE_GUIDE] ?: d.safeGuidance,
        swipeControls = this[K_SWIPE] ?: d.swipeControls,
        directionButtons = this[K_BUTTONS] ?: d.directionButtons,
        difficulty = enumOf(this[K_DIFFICULTY], d.difficulty),
        gameSpeed = enumOf(this[K_GAME_SPEED], d.gameSpeed),
        wallSensitivity = enumOf(this[K_WALL_SENS], d.wallSensitivity),
        bodySensitivity = enumOf(this[K_BODY_SENS], d.bodySensitivity),
        theme = enumOf(this[K_THEME], d.theme)
    )
}

private fun MutablePreferences.writeSettings(s: Settings) {
    this[K_SPATIAL] = s.spatialAudio
    this[K_AUDIO_MODE] = s.audioMode.name
    this[K_REAL_HRTF] = s.realHrtf
    this[K_FOOD_VOL] = s.foodVolume
    this[K_BEACON] = s.beaconRate.name
    this[K_FOOD_GUIDE] = s.foodGuidance
    this[K_MOVE_ON] = s.moveSoundEnabled
    this[K_MOVE_VOL] = s.moveVolume
    this[K_WALL_VOL] = s.wallVolume
    this[K_BODY_VOL] = s.bodyVolume
    this[K_BG_VOL] = s.backgroundVolume
    this[K_SPEECH_ON] = s.speechGuidance
    this[K_SAFE_GUIDE] = s.safeGuidance
    this[K_SPEECH_VOL] = s.speechVolume
    this[K_SWIPE] = s.swipeControls
    this[K_BUTTONS] = s.directionButtons
    this[K_DIFFICULTY] = s.difficulty.name
    this[K_GAME_SPEED] = s.gameSpeed.name
    this[K_WALL_SENS] = s.wallSensitivity.name
    this[K_BODY_SENS] = s.bodySensitivity.name
    this[K_THEME] = s.theme.name
}

/** All persistence is local (Jetpack DataStore). No network, no personal data. */
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.snakeStore

    private val data: Flow<Preferences> = store.data.catch {
        if (it is IOException) emit(emptyPreferences()) else throw it
    }

    val settings: Flow<Settings> = data.map { it.toSettings() }.distinctUntilChanged()
    val stats: Flow<Stats> = data.map { Stats(it[K_GAMES] ?: 0, it[K_FOOD_TOTAL] ?: 0) }

    fun highScore(mode: GameMode): Flow<Int> = data.map { it[highKey(mode)] ?: 0 }.distinctUntilChanged()

    suspend fun update(transform: (Settings) -> Settings) {
        store.edit { prefs -> prefs.writeSettings(transform(prefs.toSettings())) }
    }

    /** Records a finished game. Returns true when [score] is a new high score for [mode]. */
    suspend fun submitScore(mode: GameMode, score: Int, foodEaten: Int): Boolean {
        var isNewHigh = false
        store.edit { prefs ->
            val old = prefs[highKey(mode)] ?: 0
            if (score > old) {
                prefs[highKey(mode)] = score
                isNewHigh = true
            }
            prefs[K_GAMES] = (prefs[K_GAMES] ?: 0) + 1
            prefs[K_FOOD_TOTAL] = (prefs[K_FOOD_TOTAL] ?: 0) + foodEaten
        }
        return isNewHigh
    }
}
