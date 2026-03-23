package com.kittenml.tts.tts

import android.content.Context
import com.kittenml.tts.model.ModelConfig
import com.kittenml.tts.util.AssetExtractor
import com.kittenml.tts.util.NpzParser
import kotlinx.serialization.json.Json
import java.io.File

/**
 * KittenTTSEngine: facade class that coordinates all TTS components.
 *
 * Inference pipeline (mirrors Python KittenTTS_1_Onnx):
 *   text → TextProcessor → TextChunker → EspeakPhonemizer (JNI)
 *       → TextCleaner (tokens) → OnnxInferenceSession → float[] audio
 *
 * Voice loading from NPZ:
 *   voices[voiceName][min(textLen, numRows-1)] → style vector row
 */
class KittenTTSEngine(private val context: Context) : AutoCloseable {

    companion object {
        const val SAMPLE_RATE = 24000

        val VOICE_NAMES = listOf("Bella", "Jasper", "Luna", "Bruno", "Rosie", "Hugo", "Kiki", "Leo")
        val VOICE_IDS = listOf(
            "expr-voice-2-f", "expr-voice-2-m", "expr-voice-3-f", "expr-voice-3-m",
            "expr-voice-4-f", "expr-voice-4-m", "expr-voice-5-f", "expr-voice-5-m"
        )
    }

    private var config: ModelConfig? = null
    private var session: OnnxInferenceSession? = null
    private val textProcessor = TextProcessor(removePunctuation = false)
    private val textCleaner = TextCleaner()

    // voice name → 2D voice matrix [rows x dims]
    private val voiceMatrices = mutableMapOf<String, NpzParser.NpyArray>()
    private var voiceAliases: Map<String, String> = emptyMap()
    private var speedPriors: Map<String, Float> = emptyMap()

    var isReady = false
        private set

    /**
     * Initialize the engine: extract assets, load config, load model.
     * Call from a background coroutine.
     *
     * @param modelName The model variant to load: "nano", "micro", or "mini"
     * @param onProgress Callback with progress message
     */
    suspend fun initialize(modelName: String = "nano", onProgress: (String) -> Unit = {}) {
        if (modelName == "nano") {
            onProgress("Extracting model files…")
        }
        val modelDir = AssetExtractor.getModelDir(context, modelName)
        // Only extract from assets for the bundled nano model
        if (modelName == "nano") {
            AssetExtractor.extractDir(context, "models/nano", modelDir)
        }

        // eSpeak-NG data is model-agnostic; always extracted from the bundled nano assets
        onProgress("Extracting eSpeak-NG data…")
        val espeakDir = AssetExtractor.getEspeakDataDir(context)
        AssetExtractor.extractDir(context, "models/nano/espeak-ng-data", espeakDir)

        onProgress("Loading config…")
        val configFile = File(modelDir, "config.json")
        val configJson = configFile.readText()
        val json = Json { ignoreUnknownKeys = true }
        val cfg = json.decodeFromString<ModelConfig>(configJson)
        config = cfg
        voiceAliases = cfg.voiceAliases
        speedPriors = cfg.speedPriors

        onProgress("Initializing eSpeak-NG…")
        // espeak_ng_InitializePath(path) appends "/espeak-ng-data" to the path it receives,
        // so pass the *parent* of espeak-ng-data (i.e. filesDir), not the directory itself.
        val espeakDataPath = espeakDir.parentFile!!.absolutePath
        val espeakOk = EspeakPhonemizer.init(espeakDataPath)
        if (!espeakOk) {
            throw RuntimeException("Failed to initialize eSpeak-NG")
        }

        onProgress("Loading voice embeddings…")
        val voicesFile = File(modelDir, cfg.voices)
        voicesFile.inputStream().use { stream ->
            val npzData = NpzParser.parseNpz(stream)
            voiceMatrices.putAll(npzData)
        }

        onProgress("Loading ONNX model…")
        val modelFile = File(modelDir, cfg.modelFile)
        session = OnnxInferenceSession(modelFile.absolutePath)

        isReady = true
        onProgress("Ready")
    }

    /**
     * Synthesize speech from text.
     *
     * @param text Input text (will be preprocessed)
     * @param voiceName Friendly voice name (e.g. "Bruno") or internal ID
     * @param speed Speed multiplier (1.0 = normal)
     * @param cleanText Whether to apply TextProcessor
     * @return FloatArray of audio samples at 24kHz
     */
    fun generate(
        text: String,
        voiceName: String = "Bruno",
        speed: Float = 1.0f,
        cleanText: Boolean = true
    ): FloatArray {
        check(isReady) { "Engine not initialized. Call initialize() first." }

        val processedText = if (cleanText) textProcessor(text) else text
        val chunks = TextChunker.chunkText(processedText)

        val audioChunks = chunks.map { chunk ->
            generateChunk(chunk, voiceName, speed)
        }

        // Concatenate all chunks
        val totalSize = audioChunks.sumOf { it.size }
        val combined = FloatArray(totalSize)
        var offset = 0
        for (chunk in audioChunks) {
            chunk.copyInto(combined, offset)
            offset += chunk.size
        }
        return combined
    }

    private fun generateChunk(text: String, voiceName: String, speed: Float): FloatArray {
        // Resolve voice alias
        val resolvedVoice = voiceAliases[voiceName] ?: run {
            // Try exact match in internal IDs
            val internalIds = VOICE_IDS
            if (voiceName in internalIds) voiceName
            else {
                // Map friendly name to internal ID
                val idx = VOICE_NAMES.indexOf(voiceName)
                if (idx >= 0) VOICE_IDS[idx] else VOICE_IDS[3] // default Bruno
            }
        }

        // Apply speed prior
        val adjustedSpeed = speed * (speedPriors[resolvedVoice] ?: 1.0f)

        // Phonemize
        val phonemes = EspeakPhonemizer.phonemize(text)

        // Tokenize: basic_english_tokenize → join → clean → prepend 0, append 10, 0
        val tokenIds = textCleaner.textToIds(phonemes)

        // Get style vector: row index = min(textLen, numRows-1)
        val voiceMatrix = voiceMatrices[resolvedVoice]
            ?: throw IllegalArgumentException("Voice '$resolvedVoice' not found in voices.npz")

        val numRows = voiceMatrix.shape[0]
        val dimSize = voiceMatrix.shape[1]
        val rowIdx = minOf(text.length, numRows - 1)
        val styleVector = voiceMatrix.data.copyOfRange(rowIdx * dimSize, (rowIdx + 1) * dimSize)

        // ONNX inference
        return session!!.infer(tokenIds, styleVector, adjustedSpeed)
    }

    fun getAvailableVoices(): List<String> = VOICE_NAMES

    /**
     * Reinitialize the engine with a different model.
     * Closes the current session before loading the new model.
     */
    suspend fun reinitialize(modelName: String, onProgress: (String) -> Unit = {}) {
        close()
        initialize(modelName, onProgress)
    }

    override fun close() {
        session?.close()
        session = null
        voiceMatrices.clear()
        config = null
        voiceAliases = emptyMap()
        speedPriors = emptyMap()
        isReady = false
    }
}
