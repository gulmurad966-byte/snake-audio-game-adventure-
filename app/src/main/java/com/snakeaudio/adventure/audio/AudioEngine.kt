package com.snakeaudio.adventure.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.os.SystemClock
import com.snakeaudio.adventure.game.RelativePosition
import com.snakeaudio.adventure.settings.AudioMode
import com.snakeaudio.adventure.settings.Settings
import com.snakeaudio.adventure.spatial.SpatialMath
import com.snakeaudio.adventure.spatial.SpatialParams
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.LockSupport
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.tanh

enum class VolumeGroup { FOOD, MOVE, WALL, BODY, BACKGROUND, MASTER }

/**
 * Software mixer on a single low-latency AudioTrack (float stereo, streamed from a dedicated thread).
 * Not Oboe/AAudio: AudioTrack with PERFORMANCE_MODE_LOW_LATENCY uses the same fast path on most devices
 * and needs no native build. Real latency depends on the device and on Bluetooth (often 100+ ms).
 *
 * All public methods are safe to call from the main thread and never block.
 */
class AudioEngine(context: Context) {

    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    val sampleRate: Int =
        audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            ?.takeIf { it in 8000..192000 } ?: 48000
    private val frames: Int =
        (audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 256)
            .coerceIn(128, 1024)

    private val bank = SoundBank(sampleRate)
    private val realHrtf = RealHrtf()
    val priority = PriorityManager()

    @Volatile var settings: Settings = Settings()
    /** 3D Audio game mode forces spatial + binaural processing regardless of the setting. */
    @Volatile var forceBinaural: Boolean = false
    /** True while text-to-speech is talking: music-like and ambient sounds are lowered so speech stays clear. */
    @Volatile var speechActive: Boolean = false
    @Volatile var available: Boolean = true
        private set

    @Volatile private var running = false
    @Volatile private var ambienceWanted = false
    @Volatile private var clearBeforeSeq = 0L
    private val seqCounter = AtomicLong(0)
    private val incoming = ConcurrentLinkedQueue<Voice>()
    private var thread: Thread? = null
    private class HumTarget(val params: SpatialParams, val gain: Float)
    private val humTargets = java.util.concurrent.atomic.AtomicReferenceArray<HumTarget?>(3)

    private class Voice(
        val seq: Long,
        val samples: FloatArray,
        val category: SoundCategory,
        val group: VolumeGroup,
        var params: SpatialParams,
        val gain: Float,
        val rate: Float,
        val loop: Boolean,
        val forced: Boolean,
        val ambience: Boolean = false
    ) {
        var targetGain = 1f
        var curGain = 1f
        var pos = 0f
        var lpL = 0f
        var lpR = 0f
        var xl1 = 0f
        var yl1 = 0f
        var xr1 = 0f
        var yr1 = 0f
        var duck = 1f
        var started = false
        var fadeOut = false
        var finished = false
    }

    @Synchronized
    fun start() {
        if (running) return
        try {
            val minBytes = AudioTrack.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT
            )
            val bytes = max(minBytes, frames * 2 * 4 * 3)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
            running = true
            available = true
            // OpenAL Soft owns the real HRTF one-shot path. Failure is non-fatal:
            // the Kotlin mixer below remains the device-compatible fallback.
            realHrtf.start(sampleRate)
            thread = Thread({ runLoop(track) }, "SnakeAudioMixer").also { it.start() }
        } catch (e: Exception) {
            running = false
            available = false
        }
    }

    @Synchronized
    fun stop() {
        running = false
        ambienceWanted = false
        thread?.let {
            LockSupport.unpark(it)
            try { it.join(600) } catch (_: InterruptedException) { }
        }
        thread = null
        incoming.clear()
        clearHum()
        realHrtf.stop()
    }

    fun release() = stop()

    /**
     * Steady wall hum in slot 0 (ahead), 1 (left) or 2 (right). A null position or zero gain turns that slot off.
     * The hum is a live loop whose position and level are updated each game step, not retriggered.
     */
    fun setHum(slot: Int, position: RelativePosition?, gain: Float) {
        if (slot !in 0..2) return
        if (position == null || gain <= 0f || !running) { humTargets.set(slot, null); return }
        val s = settings
        val mode = if (forceBinaural) AudioMode.BINAURAL else s.audioMode
        val spatial = s.spatialAudio || forceBinaural
        humTargets.set(slot, HumTarget(SpatialMath.compute(position, mode, spatial, sampleRate), gain))
        LockSupport.unpark(thread)
    }

    fun clearHum() { for (i in 0..2) humTargets.set(i, null) }

    fun startAmbience() { ambienceWanted = true; LockSupport.unpark(thread) }
    fun stopAmbience() { ambienceWanted = false }

    /** Fades out every sound that is already playing or queued (not future ones, not ambience). */
    fun clearTransient() {
        clearBeforeSeq = seqCounter.get()
        realHrtf.stopAll()
    }

    /**
     * Plays a sound at a head-relative position. Returns false if it was suppressed by the priority
     * manager or the engine is not running. [force] bypasses priority/ducking (used by tests and scan).
     */
    fun play(
        id: SoundId,
        category: SoundCategory,
        position: RelativePosition = RelativePosition(0, 0),
        gain: Float = 1f,
        rate: Float = 1f,
        force: Boolean = false,
        raw: SpatialParams? = null
    ): Boolean {
        if (!running) return false
        val now = SystemClock.elapsedRealtime()
        if (!force && !priority.allows(category, now)) return false
        val s = settings
        val mode = if (forceBinaural) AudioMode.BINAURAL else s.audioMode
        val spatial = s.spatialAudio || forceBinaural
        val useRealHrtf = s.realHrtf && spatial && mode == AudioMode.BINAURAL && raw == null
        if (useRealHrtf) {
            // OpenAL voices are not in the Kotlin mixer, so apply the same ducking once, when the sound starts.
            var duck = if (force) 1f else priority.gainFor(category, now)
            if (speechActive && !force && category.priority >= 5) duck *= 0.45f
            val send = SpatialMath.hrtfSend(position)
            val level = gain * volumeFor(groupOf(id), s) * duck * send.gain
            if (realHrtf.play(bank.get(id), position, level, rate, send.lowpassHf)) {
                if (!force) priority.notifyPlayed(category, now)
                return true
            }
        }
        val params = raw ?: SpatialMath.compute(position, mode, spatial, sampleRate)
        incoming.add(
            Voice(
                seqCounter.incrementAndGet(), bank.get(id), category, groupOf(id),
                params, gain, rate, loop = false, forced = force
            )
        )
        if (!force) priority.notifyPlayed(category, now)
        LockSupport.unpark(thread)
        return true
    }

    private fun groupOf(id: SoundId) = when (id) {
        SoundId.FOOD_BEACON, SoundId.FOOD_EAT, SoundId.LOCKED_ON -> VolumeGroup.FOOD
        SoundId.MOVE_1, SoundId.MOVE_2, SoundId.MOVE_3 -> VolumeGroup.MOVE
        SoundId.WALL_WARN, SoundId.WALL_WARN_CRITICAL, SoundId.WALL_HUM -> VolumeGroup.WALL
        SoundId.BODY_WARN, SoundId.BODY_WARN_CRITICAL -> VolumeGroup.BODY
        SoundId.AMBIENCE -> VolumeGroup.BACKGROUND
        else -> VolumeGroup.MASTER
    }

    private fun volumeFor(group: VolumeGroup, s: Settings): Float {
        val v = when (group) {
            VolumeGroup.FOOD -> s.foodVolume
            VolumeGroup.MOVE -> if (s.moveSoundEnabled) s.moveVolume else 0f
            VolumeGroup.WALL -> s.wallVolume
            VolumeGroup.BODY -> s.bodyVolume
            VolumeGroup.BACKGROUND -> s.backgroundVolume
            VolumeGroup.MASTER -> 1f
        }
        return v * v // perceptual taper
    }

    // ---- mixer thread -------------------------------------------------------------------------

    private fun runLoop(track: AudioTrack) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            bank.preload()
            val buf = FloatArray(frames * 2)
            val voices = ArrayList<Voice>()
            val humVoices = arrayOfNulls<Voice>(3)
            val idleLimit = (sampleRate * 2) / frames
            var idle = 0
            track.play()
            while (running) {
                while (true) { voices.add(incoming.poll() ?: break) }

                val clearSeq = clearBeforeSeq
                if (ambienceWanted) {
                    if (voices.none { it.ambience && !it.fadeOut }) {
                        voices.add(
                            Voice(seqCounter.incrementAndGet(), bank.get(SoundId.AMBIENCE), SoundCategory.AMBIENCE,
                                VolumeGroup.BACKGROUND, SpatialParams(0.7071f, 0.7071f), 1f, 1f,
                                loop = true, forced = false, ambience = true)
                        )
                    }
                }
                for (slot in 0..2) {
                    val t = humTargets.get(slot)
                    var hv = humVoices[slot]
                    if (hv != null && hv.finished) { humVoices[slot] = null; hv = null }
                    if (t != null) {
                        if (hv == null) {
                            hv = Voice(seqCounter.incrementAndGet(), bank.get(SoundId.WALL_HUM), SoundCategory.DANGER_WARNING,
                                VolumeGroup.WALL, t.params, 1f, 1f, loop = true, forced = true)
                            hv.curGain = 0f
                            humVoices[slot] = hv
                            voices.add(hv)
                        }
                        hv.params = t.params
                        hv.targetGain = t.gain
                    } else if (hv != null) {
                        hv.targetGain = 0f
                        if (hv.curGain < 0.002f) { hv.fadeOut = true; humVoices[slot] = null }
                    }
                }
                for (v in voices) {
                    if (v.ambience && !ambienceWanted) v.fadeOut = true
                    if (!v.loop && v.seq <= clearSeq) v.fadeOut = true
                }
                while (voices.size > MAX_VOICES) {
                    val victim = voices.filter { !it.loop }
                        .maxWithOrNull(compareBy<Voice>({ it.category.priority }, { -it.seq })) ?: break
                    voices.remove(victim)
                }

                if (voices.isEmpty()) {
                    idle++
                    if (idle > idleLimit) { // save battery: stop streaming silence
                        track.pause()
                        track.flush()
                        while (running && incoming.isEmpty() && !ambienceWanted) LockSupport.parkNanos(40_000_000L)
                        if (!running) break
                        track.play()
                        idle = 0
                        continue
                    }
                } else idle = 0

                java.util.Arrays.fill(buf, 0f)
                val now = SystemClock.elapsedRealtime()
                val s = settings
                for (v in voices) mixVoice(v, buf, frames, now, s)
                for (i in buf.indices) buf[i] = tanh(buf[i] * 0.9f)
                voices.removeAll { it.finished }

                val written = track.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
                if (written < 0) { available = false; break }
            }
        } catch (_: Exception) {
            available = false
        } finally {
            running = false
            try { track.stop() } catch (_: Exception) { }
            track.release()
        }
    }

    private fun mixVoice(v: Voice, out: FloatArray, n: Int, now: Long, s: Settings) {
        val p = v.params
        val vol = v.gain * volumeFor(v.group, s)
        var duckTarget = if (v.forced) 1f else priority.gainFor(v.category, now)
        if (speechActive && !v.forced && v.category.priority >= 5) duckTarget *= 0.45f
        if (!v.started) { v.duck = duckTarget; v.started = true }
        val lpAmount = max(p.rearAmount, p.dullness)
        val lpA = if (lpAmount > 0.01f) lowpassCoef(lpAmount) else 1f
        val delayL = p.delayL * v.rate
        val delayR = p.delayR * v.rate
        val fadeStep = if (v.fadeOut) 1f / n else 0f
        var fade = 1f
        var pos = v.pos
        for (i in 0 until n) {
            v.duck += (duckTarget - v.duck) * 0.002f
            v.curGain += (v.targetGain - v.curGain) * 0.002f
            var l = read(v, pos - delayL)
            var r = read(v, pos - delayR)
            val hsL = p.shadowL
            if (hsL != null) {
                val y = hsL.b0 * l + hsL.b1 * v.xl1 - hsL.a1 * v.yl1
                v.xl1 = l; v.yl1 = y; l = y
            }
            val hsR = p.shadowR
            if (hsR != null) {
                val y = hsR.b0 * r + hsR.b1 * v.xr1 - hsR.a1 * v.yr1
                v.xr1 = r; v.yr1 = y; r = y
            }
            if (lpA < 1f) {
                v.lpL += lpA * (l - v.lpL); v.lpR += lpA * (r - v.lpR)
                l = v.lpL; r = v.lpR
            }
            val g = vol * v.duck * v.curGain * fade
            out[2 * i] += l * p.gainL * g
            out[2 * i + 1] += r * p.gainR * g
            pos += v.rate
            fade -= fadeStep
        }
        v.pos = pos
        if (v.fadeOut) v.finished = true
        else if (!v.loop && pos - max(delayL, delayR) >= v.samples.size) v.finished = true
    }

    private fun read(v: Voice, p: Float): Float {
        val len = v.samples.size
        var q = p
        if (v.loop) {
            q %= len
            if (q < 0f) q += len
        } else if (q < 0f || q >= len - 1) return 0f
        val i0 = q.toInt()
        val frac = q - i0
        val i1 = if (i0 + 1 >= len) 0 else i0 + 1
        return v.samples[i0] * (1f - frac) + v.samples[i1] * frac
    }

    private fun lowpassCoef(rear: Float): Float {
        val fc = 16000f - rear * (16000f - 2500f)
        return 1f - exp(-2f * PI.toFloat() * fc / sampleRate)
    }

    private companion object {
        const val MAX_VOICES = 14
    }
}
