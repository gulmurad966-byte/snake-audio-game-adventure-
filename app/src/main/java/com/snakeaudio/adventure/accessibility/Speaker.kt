package com.snakeaudio.adventure.accessibility

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.accessibility.AccessibilityManager
import java.util.Locale

enum class SpeechPriority(val rank: Int) { LOW(1), NORMAL(2), HIGH(3), CRITICAL(4) }

/**
 * The game's own voice (Android TextToSpeech), independent of TalkBack.
 *
 * Overlap policy: speech never talks over itself. A new line interrupts the current one unless the current one
 * is MORE important (then the new line is dropped, unless it asks to be queued). Lines marked optional are
 * skipped when "speech guidance" is off; critical safety lines, menu lines and instructions are never optional.
 */
class Speaker(context: Context) {
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    private val lock = Any()
    private val activeIds = HashSet<String>()
    private var currentRank = 0
    private val preInit = ArrayList<Triple<String, SpeechPriority, Boolean>>()

    @Volatile var guidanceEnabled: Boolean = true
    @Volatile var volume: Float = 1f
    @Volatile var onSpeakingChanged: ((Boolean) -> Unit)? = null

    val isSpeaking: Boolean get() = synchronized(lock) { activeIds.isNotEmpty() }

    init {
        tts = TextToSpeech(context.applicationContext) { status -> onInit(status) }
    }

    private fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        // The game is English only. Use the device's English voice, otherwise fall back to US English.
        val device = Locale.getDefault()
        t.setLanguage(if (device.language == "en") device else Locale.US)
        t.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { notifyChange(true) }
            override fun onDone(utteranceId: String?) { finished(utteranceId) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finished(utteranceId) }
            override fun onError(utteranceId: String?, errorCode: Int) { finished(utteranceId) }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { finished(utteranceId) }
        })
        val queued: List<Triple<String, SpeechPriority, Boolean>>
        synchronized(lock) {
            ready = true
            queued = ArrayList(preInit)
            preInit.clear()
        }
        queued.forEachIndexed { i, (text, priority, queue) -> speakNow(text, priority, queue || i > 0) }
    }

    private fun finished(id: String?) {
        var idle = false
        synchronized(lock) {
            if (id != null) activeIds.remove(id)
            if (activeIds.isEmpty()) { currentRank = 0; idle = true }
        }
        if (idle) notifyChange(false)
    }

    private fun notifyChange(speaking: Boolean) { onSpeakingChanged?.invoke(speaking) }

    fun speak(
        text: String,
        priority: SpeechPriority = SpeechPriority.NORMAL,
        optional: Boolean = false,
        queue: Boolean = false
    ) {
        if (optional && !guidanceEnabled && priority != SpeechPriority.CRITICAL) return
        synchronized(lock) {
            if (!ready) { preInit.add(Triple(text, priority, queue)); return }
        }
        speakNow(text, priority, queue)
    }

    private fun speakNow(text: String, priority: SpeechPriority, queue: Boolean) {
        val t = tts ?: return
        val id = "snake-" + System.nanoTime()
        val mode: Int
        synchronized(lock) {
            if (activeIds.isNotEmpty() && currentRank > priority.rank && !queue) return
            mode = if (queue && activeIds.isNotEmpty()) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
            if (mode == TextToSpeech.QUEUE_FLUSH) { activeIds.clear(); currentRank = 0 }
            activeIds.add(id)
            currentRank = maxOf(currentRank, priority.rank)
        }
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
        }
        t.speak(text, mode, params, id)
    }

    fun stop() {
        synchronized(lock) { preInit.clear(); activeIds.clear(); currentRank = 0 }
        tts?.stop()
        notifyChange(false)
    }

    fun shutdown() {
        ready = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

/** True when TalkBack (or another touch-exploration service) is active. We only inform the player; we never change it. */
fun isTouchExplorationEnabled(context: Context): Boolean =
    (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager).isTouchExplorationEnabled
