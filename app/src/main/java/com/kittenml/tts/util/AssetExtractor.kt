package com.kittenml.tts.util

import android.content.Context
import java.io.File

/**
 * AssetExtractor: copies asset files to the app's filesDir for use by native code.
 *
 * ONNX Runtime requires a file path (not an InputStream), so model files must be
 * extracted from assets to internal storage before inference.
 */
object AssetExtractor {

    /**
     * Extract all files under [assetDir] to [destDir].
     * Skips extraction if file already exists with the same size.
     */
    fun extractDir(context: Context, assetDir: String, destDir: File) {
        destDir.mkdirs()
        val assets = context.assets.list(assetDir) ?: return
        for (name in assets) {
            val assetPath = "$assetDir/$name"
            val destFile = File(destDir, name)
            // Check if it's a directory
            val children = context.assets.list(assetPath)
            if (children != null && children.isNotEmpty()) {
                extractDir(context, assetPath, destFile)
            } else {
                extractFile(context, assetPath, destFile)
            }
        }
    }

    /**
     * Extract a single asset file to [destFile].
     * Skips if file exists with same size.
     */
    fun extractFile(context: Context, assetPath: String, destFile: File) {
        context.assets.open(assetPath).use { input ->
            val size = input.available()
            if (destFile.exists() && destFile.length() == size.toLong()) return
        }
        destFile.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
    }

    /**
     * Get the path where model files should be extracted to.
     */
    fun getModelDir(context: Context, modelName: String): File {
        return File(context.filesDir, "models/$modelName")
    }

    /**
     * Get the path where eSpeak-NG data should be extracted to.
     */
    fun getEspeakDataDir(context: Context): File {
        return File(context.filesDir, "espeak-ng-data")
    }

    /**
     * Check if a model is already extracted.
     */
    fun isModelExtracted(context: Context, modelName: String, modelFileName: String): Boolean {
        val modelFile = File(getModelDir(context, modelName), modelFileName)
        return modelFile.exists() && modelFile.length() > 0
    }
}
