package com.kittenml.tts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.kittenml.tts.audio.AudioExporter
import com.kittenml.tts.audio.AudioPlayer
import com.kittenml.tts.tts.KittenTTSEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    sealed class State {
        object Idle : State()
        data class Loading(val message: String) : State()
        object Synthesizing : State()
        object Playing : State()
        data class Error(val message: String) : State()
        data class ExportSuccess(val path: String) : State()
    }

    private val _state = MutableLiveData<State>(State.Loading("Initializing…"))
    val state: LiveData<State> = _state

    private val _currentAudio = MutableLiveData<FloatArray?>(null)
    val currentAudio: LiveData<FloatArray?> = _currentAudio

    private val engine = KittenTTSEngine(application)
    private val audioPlayer = AudioPlayer()

    init {
        initialize()
    }

    private fun initialize() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                engine.initialize { msg ->
                    _state.postValue(State.Loading(msg))
                }
                _state.postValue(State.Idle)
            } catch (e: Exception) {
                _state.postValue(State.Error("Initialization failed: ${e.message}"))
            }
        }
    }

    fun synthesize(text: String, voice: String, speed: Float) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _state.value = State.Synthesizing
            try {
                val audio = withContext(Dispatchers.Default) {
                    engine.generate(text.trim(), voice, speed)
                }
                _currentAudio.value = audio
                _state.value = State.Playing
                audioPlayer.play(audio)
                _state.value = State.Idle
            } catch (e: Exception) {
                _state.value = State.Error("Synthesis failed: ${e.message}")
            }
        }
    }

    fun stop() {
        audioPlayer.stop()
        _state.value = State.Idle
    }

    fun exportWav(voice: String) {
        val audio = _currentAudio.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val path = AudioExporter.exportToDownloads(
                getApplication(),
                audio,
                "kittentts_${voice}_${System.currentTimeMillis()}"
            )
            if (path != null) {
                _state.postValue(State.ExportSuccess(path))
            } else {
                _state.postValue(State.Error("Export failed"))
            }
            // Reset to idle after a short delay
            kotlinx.coroutines.delay(2000)
            _state.postValue(State.Idle)
        }
    }

    fun getVoices(): List<String> = KittenTTSEngine.VOICE_NAMES

    override fun onCleared() {
        super.onCleared()
        audioPlayer.release()
        engine.close()
    }
}
