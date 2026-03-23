package com.kittenml.tts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.kittenml.tts.audio.AudioExporter
import com.kittenml.tts.audio.AudioPlayer
import com.kittenml.tts.download.ModelDownloadManager
import com.kittenml.tts.model.ModelInfo
import com.kittenml.tts.model.ModelRegistry
import com.kittenml.tts.tts.KittenTTSEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

    sealed class ModelUiState {
        object Idle : ModelUiState()
        data class Downloading(
            val modelId: String,
            val progress: Int,
            val phase: String
        ) : ModelUiState()
        data class Error(val modelId: String, val message: String) : ModelUiState()
    }

    private val _state = MutableLiveData<State>(State.Loading("Initializing…"))
    val state: LiveData<State> = _state

    private val _currentAudio = MutableLiveData<FloatArray?>(null)
    val currentAudio: LiveData<FloatArray?> = _currentAudio

    private val _modelUiState = MutableLiveData<ModelUiState>(ModelUiState.Idle)
    val modelUiState: LiveData<ModelUiState> = _modelUiState

    private val engine = KittenTTSEngine(application)
    private val audioPlayer = AudioPlayer()
    private val modelRegistry = ModelRegistry(application)
    private val downloadManager = ModelDownloadManager(application)

    private var activeDownloadJob: Job? = null

    init {
        initialize()
    }

    private fun initialize() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val selectedModelId = modelRegistry.getSelectedModelId()
                // Fall back to nano if the selected model files are missing
                val modelToLoad = if (modelRegistry.isDownloaded(selectedModelId)) selectedModelId else "nano"
                if (modelToLoad != selectedModelId) {
                    modelRegistry.setSelectedModelId("nano")
                }
                engine.initialize(modelToLoad) { msg ->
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
            kotlinx.coroutines.delay(2000)
            _state.postValue(State.Idle)
        }
    }

    fun getVoices(): List<String> = KittenTTSEngine.VOICE_NAMES

    fun getModelList(): List<ModelInfo> = ModelInfo.ALL

    fun getSelectedModelId(): String = modelRegistry.getSelectedModelId()

    fun isModelDownloaded(modelId: String): Boolean = modelRegistry.isDownloaded(modelId)

    fun startDownload(model: ModelInfo) {
        if (activeDownloadJob?.isActive == true) {
            _modelUiState.value = ModelUiState.Error(model.id, "Another download is already in progress")
            return
        }
        activeDownloadJob = viewModelScope.launch {
            downloadManager.download(model).collect { state ->
                when (state) {
                    is ModelDownloadManager.DownloadState.Progress -> {
                        _modelUiState.postValue(
                            ModelUiState.Downloading(state.modelId, state.percent, state.phase)
                        )
                    }
                    is ModelDownloadManager.DownloadState.Success -> {
                        modelRegistry.markDownloaded(state.modelId)
                        _modelUiState.postValue(ModelUiState.Idle)
                    }
                    is ModelDownloadManager.DownloadState.Failed -> {
                        _modelUiState.postValue(ModelUiState.Error(state.modelId, state.error))
                    }
                    is ModelDownloadManager.DownloadState.Cancelled -> {
                        _modelUiState.postValue(ModelUiState.Idle)
                    }
                }
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
    }

    fun switchModel(modelId: String) {
        val currentState = _state.value
        if (currentState is State.Synthesizing || currentState is State.Playing) return
        if (activeDownloadJob?.isActive == true) return
        if (!modelRegistry.isDownloaded(modelId)) return
        if (modelRegistry.getSelectedModelId() == modelId && engine.isReady) return

        modelRegistry.setSelectedModelId(modelId)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _state.postValue(State.Loading("Loading $modelId model…"))
                engine.reinitialize(modelId) { msg ->
                    _state.postValue(State.Loading(msg))
                }
                _state.postValue(State.Idle)
            } catch (e: Exception) {
                _state.postValue(State.Error("Failed to switch model: ${e.message}"))
            }
        }
    }

    fun deleteModel(modelId: String) {
        if (modelId == "nano") return // Cannot delete the bundled model
        if (activeDownloadJob?.isActive == true) {
            val downloadingState = _modelUiState.value
            if (downloadingState is ModelUiState.Downloading && downloadingState.modelId == modelId) {
                cancelDownload()
            }
        }
        // If deleting the currently active model, switch to nano first
        if (modelRegistry.getSelectedModelId() == modelId) {
            switchModel("nano")
        }
        viewModelScope.launch(Dispatchers.IO) {
            modelRegistry.deleteModelFiles(modelId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.release()
        engine.close()
    }
}
