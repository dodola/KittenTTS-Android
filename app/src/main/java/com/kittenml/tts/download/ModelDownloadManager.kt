package com.kittenml.tts.download

import android.content.Context
import com.kittenml.tts.model.ModelConfig
import com.kittenml.tts.model.ModelInfo
import com.kittenml.tts.model.ModelRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class ModelDownloadManager(private val context: Context) {

    sealed class DownloadState {
        data class Progress(
            val modelId: String,
            val bytesDownloaded: Long,
            val totalBytes: Long,
            val percent: Int,
            val phase: String
        ) : DownloadState()

        data class Success(val modelId: String) : DownloadState()
        data class Failed(val modelId: String, val error: String) : DownloadState()
        data class Cancelled(val modelId: String) : DownloadState()
    }

    private val registry = ModelRegistry(context)
    private val json = Json { ignoreUnknownKeys = true }

    fun download(model: ModelInfo): Flow<DownloadState> = flow {
        val modelDir = registry.getModelDir(model.id).also { it.mkdirs() }

        // Check free space
        val requiredBytes = model.approximateSizeMb * 1024L * 1024L * 11 / 10 // 110%
        if (context.filesDir.freeSpace < requiredBytes) {
            emit(DownloadState.Failed(model.id, "Not enough storage space. Need ~${model.approximateSizeMb} MB free."))
            return@flow
        }

        try {
            // Phase 1: Download config.json
            val configUrl = "https://huggingface.co/${model.repoId}/resolve/main/config.json"
            val configFile = File(modelDir, "config.json")
            emit(DownloadState.Progress(model.id, 0, -1, 0, "Downloading config…"))
            downloadFile(configUrl, configFile)

            // Parse config to get model and voice filenames
            val configText = configFile.readText()
            val config = json.decodeFromString<ModelConfig>(configText)

            // Phase 2: Download ONNX model file
            val onnxUrl = "https://huggingface.co/${model.repoId}/resolve/main/${config.modelFile}"
            val onnxFile = File(modelDir, config.modelFile)
            downloadFileWithProgress(model.id, onnxUrl, onnxFile, "Downloading model…") { progress ->
                emit(progress)
            }

            // Phase 3: Download voices NPZ file
            val voicesUrl = "https://huggingface.co/${model.repoId}/resolve/main/${config.voices}"
            val voicesFile = File(modelDir, config.voices)
            downloadFileWithProgress(model.id, voicesUrl, voicesFile, "Downloading voices…") { progress ->
                emit(progress)
            }

            emit(DownloadState.Success(model.id))

        } catch (e: kotlinx.coroutines.CancellationException) {
            modelDir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.delete() }
            emit(DownloadState.Cancelled(model.id))
            throw e
        } catch (e: Exception) {
            modelDir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.delete() }
            emit(DownloadState.Failed(model.id, e.message ?: "Unknown error"))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun downloadFileWithProgress(
        modelId: String,
        url: String,
        dest: File,
        phase: String,
        emit: suspend (DownloadState.Progress) -> Unit
    ) {
        val tempFile = File(dest.parent, "${dest.name}.tmp")
        val connection = openConnection(url)
        try {
            val totalBytes = connection.contentLengthLong
            var bytesDownloaded = 0L
            val buffer = ByteArray(65536)

            connection.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        bytesDownloaded += read
                        val percent = if (totalBytes > 0) (bytesDownloaded * 100 / totalBytes).toInt() else -1
                        emit(DownloadState.Progress(modelId, bytesDownloaded, totalBytes, percent, phase))
                    }
                }
            }

            if (dest.exists()) dest.delete()
            tempFile.renameTo(dest)
        } finally {
            connection.disconnect()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun downloadFile(url: String, dest: File) {
        val tempFile = File(dest.parent, "${dest.name}.tmp")
        val connection = openConnection(url)
        try {
            val buffer = ByteArray(8192)
            connection.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output, buffer.size)
                }
            }
            if (dest.exists()) dest.delete()
            tempFile.renameTo(dest)
        } finally {
            connection.disconnect()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun openConnection(url: String): HttpURLConnection {
        var connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true

        // Handle cross-domain redirects manually (HuggingFace CDN)
        val responseCode = connection.responseCode
        if (responseCode in 301..302) {
            val location = connection.getHeaderField("Location")
            if (location != null) {
                connection.disconnect()
                connection = URL(location).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 60_000
            }
        }
        return connection
    }
}
