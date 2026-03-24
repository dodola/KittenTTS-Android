package com.kittenml.tts.model

import android.content.Context
import com.kittenml.tts.util.AssetExtractor
import java.io.File

class ModelRegistry(private val context: Context) {

    private val prefs = context.getSharedPreferences("model_registry", Context.MODE_PRIVATE)

    init {
        cleanupTempFiles()
    }

    fun getSelectedModelId(): String = prefs.getString("selected_model", "nano") ?: "nano"

    fun setSelectedModelId(id: String) {
        prefs.edit().putString("selected_model", id).apply()
    }

    fun isDownloaded(modelId: String): Boolean {
        val info = ModelInfo.findById(modelId) ?: return false
        if (info.isBundled) return true
        if (!prefs.getBoolean("downloaded_$modelId", false)) return false
        // Verify files actually exist
        val dir = getModelDir(modelId)
        val configFile = File(dir, "config.json")
        if (!configFile.exists()) return false
        // Check at least one .onnx and one .npz file exists
        val hasOnnx = dir.listFiles()?.any { it.extension == "onnx" } ?: false
        val hasNpz = dir.listFiles()?.any { it.extension == "npz" } ?: false
        return hasOnnx && hasNpz
    }

    fun markDownloaded(modelId: String) {
        prefs.edit().putBoolean("downloaded_$modelId", true).apply()
    }

    fun markDeleted(modelId: String) {
        prefs.edit().remove("downloaded_$modelId").apply()
    }

    fun getModelDir(modelId: String): File = AssetExtractor.getModelDir(context, modelId)

    fun deleteModelFiles(modelId: String) {
        val dir = getModelDir(modelId)
        dir.deleteRecursively()
        markDeleted(modelId)
    }

    fun getDownloadedSizeMb(modelId: String): Long {
        val dir = getModelDir(modelId)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } / (1024 * 1024)
    }

    private fun cleanupTempFiles() {
        ModelInfo.ALL.filter { !it.isBundled }.forEach { info ->
            val dir = getModelDir(info.id)
            if (dir.exists()) {
                dir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.delete() }
            }
        }
    }
}
