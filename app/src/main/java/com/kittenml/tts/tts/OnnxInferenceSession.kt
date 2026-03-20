package com.kittenml.tts.tts

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * OnnxInferenceSession: wraps ONNX Runtime for TTS model inference.
 *
 * Input tensors (matching Python ort.InferenceSession.run):
 *   - input_ids: int64[1, N]       (phoneme token IDs)
 *   - style:     float32[1, D]     (voice embedding row)
 *   - speed:     float32[1]        (speed scalar)
 *
 * Output:
 *   - [0]: float32[1, 1, T]  or float32[T]  (audio samples at 24kHz)
 *   - Last 5000 samples trimmed (artifact removal)
 */
class OnnxInferenceSession(modelPath: String) : AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    // Actual input/output names discovered from the model
    val inputNames: List<String>
    val outputNames: List<String>

    init {
        val opts = OrtSession.SessionOptions().apply {
            setInterOpNumThreads(2)
            setIntraOpNumThreads(2)
        }
        session = env.createSession(modelPath, opts)
        inputNames = session.inputNames.toList()
        outputNames = session.outputNames.toList()
    }

    /**
     * Run inference with the given token IDs, style vector, and speed.
     *
     * @param tokenIds    1D array of token IDs (will be wrapped as [1, N])
     * @param styleVector 1D float array for voice style (will be wrapped as [1, D])
     * @param speed       Speech speed multiplier
     * @return FloatArray of audio samples (trimmed, ready for AudioTrack)
     */
    fun infer(tokenIds: IntArray, styleVector: FloatArray, speed: Float): FloatArray {
        val n = tokenIds.size
        val d = styleVector.size

        // Build input tensors
        val inputIdsLong = LongArray(n) { tokenIds[it].toLong() }
        val inputIdsTensor = OnnxTensor.createTensor(
            env,
            LongBuffer.wrap(inputIdsLong),
            longArrayOf(1, n.toLong())
        )
        val styleTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(styleVector),
            longArrayOf(1, d.toLong())
        )
        val speedTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(floatArrayOf(speed)),
            longArrayOf(1)
        )

        // Build input map by actual model input names
        val inputMap = buildMap {
            for (name in inputNames) {
                when {
                    name.contains("input_id") || name == "input_ids" -> put(name, inputIdsTensor)
                    name.contains("style") -> put(name, styleTensor)
                    name.contains("speed") -> put(name, speedTensor)
                    else -> {
                        // Try to infer by order: input_ids, style, speed
                        when (inputNames.indexOf(name)) {
                            0 -> put(name, inputIdsTensor)
                            1 -> put(name, styleTensor)
                            2 -> put(name, speedTensor)
                        }
                    }
                }
            }
        }

        inputIdsTensor.use { ids ->
            styleTensor.use { sty ->
                speedTensor.use { spd ->
                    val results = session.run(inputMap)
                    results.use { res ->
                        val output = res.get(0)
                        val rawAudio = (output.value as? Array<*>)?.let { arr ->
                            // Shape [1, 1, T] or [1, T]
                            flattenAudioOutput(arr)
                        } ?: (output.value as? FloatArray) ?: floatArrayOf()

                        // Trim last 5000 samples to remove trailing artifacts
                        val trimLen = maxOf(0, rawAudio.size - 5000)
                        return rawAudio.copyOf(trimLen)
                    }
                }
            }
        }
    }

    private fun flattenAudioOutput(arr: Array<*>): FloatArray {
        // Handle nested arrays: [1][1][T] or [1][T]
        return when {
            arr.isEmpty() -> floatArrayOf()
            arr[0] is Array<*> -> flattenAudioOutput(arr[0] as Array<*>)
            arr[0] is FloatArray -> arr[0] as FloatArray
            else -> floatArrayOf()
        }
    }

    override fun close() {
        session.close()
        env.close()
    }
}
