package com.snakeaudio.adventure

import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.snakeaudio.adventure.ui.AppRoot
import com.snakeaudio.adventure.ui.GameViewModel

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC // hardware volume keys control game audio
        setContent { AppRoot(vm, onExit = { finishAffinity() }) }
    }
}
