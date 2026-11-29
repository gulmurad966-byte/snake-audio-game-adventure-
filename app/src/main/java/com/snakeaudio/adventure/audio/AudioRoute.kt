package com.snakeaudio.adventure.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

enum class RouteState { HEADPHONES, MONO_HEADSET, SPEAKER_ONLY }

/**
 * Watches the audio output devices (wired 3.5 mm, USB-C, Bluetooth). Calls [onChange] on the main thread
 * whenever devices are added or removed; `disconnected` is true when headphones were just unplugged.
 */
class AudioRouteMonitor(context: Context, private val onChange: (RouteState, Boolean) -> Unit) {
    private val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var hadHeadphones = false
    private var registered = false

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) { refresh() }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) { refresh() }
    }

    fun start() {
        if (registered) return
        hadHeadphones = current() != RouteState.SPEAKER_ONLY
        am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        registered = true
    }

    fun stop() {
        if (!registered) return
        am.unregisterAudioDeviceCallback(callback)
        registered = false
    }

    fun current(): RouteState {
        val phones = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { isHeadphone(it) }
        if (phones.isEmpty()) return RouteState.SPEAKER_ONLY
        val allMono = phones.all { d -> d.channelCounts.let { it.isNotEmpty() && it.all { c -> c < 2 } } }
        return if (allMono) RouteState.MONO_HEADSET else RouteState.HEADPHONES
    }

    private fun refresh() {
        val state = current()
        val has = state != RouteState.SPEAKER_ONLY
        val disconnected = hadHeadphones && !has
        hadHeadphones = has
        onChange(state, disconnected)
    }

    private fun isHeadphone(d: AudioDeviceInfo): Boolean {
        if (!d.isSink) return false
        return when (d.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_HEARING_AID -> true
            else -> Build.VERSION.SDK_INT >= 31 && d.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
    }
}

/** Requests audio focus while a game is active; [onLost] fires when another app takes the audio. */
class AudioFocusHelper(context: Context, private val onLost: () -> Unit) {
    private val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var request: AudioFocusRequest? = null

    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onLost()
    }

    fun request() {
        if (request != null) return
        val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setOnAudioFocusChangeListener(listener)
            .build()
        request = r
        am.requestAudioFocus(r)
    }

    fun abandon() {
        request?.let { am.abandonAudioFocusRequest(it) }
        request = null
    }
}
