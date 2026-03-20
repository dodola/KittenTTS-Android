package com.kittenml.tts.audio

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * AudioExporter: saves float PCM audio to WAV file in Downloads folder.
 */
object AudioExporter {

    private const val SAMPLE_RATE = 24000
    private const val CHANNELS = 1
    private const val BITS_PER_SAMPLE = 32  // float32

    /**
     * Export audio samples as WAV file to Downloads directory.
     *
     * @param context Android context
     * @param samples FloatArray of audio samples at 24kHz
     * @param fileName Output filename (without extension)
     * @return Absolute path of saved file, or null on failure
     */
    fun exportToDownloads(context: Context, samples: FloatArray, fileName: String = "kittentts_output"): String? {
        val wavName = "$fileName.wav"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+: use MediaStore
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, wavName)
                put(MediaStore.Downloads.MIME_TYPE, "audio/wav")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null

            try {
                resolver.openOutputStream(uri)?.use { stream ->
                    writeWav(stream, samples)
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri.toString()
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                null
            }
        } else {
            // Android 9 and below: direct file access
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloadsDir.mkdirs()
            val file = File(downloadsDir, wavName)
            try {
                file.outputStream().use { stream ->
                    writeWav(stream, samples)
                }
                // Notify media scanner
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
                file.absolutePath
            } catch (e: Exception) {
                null
            }
        }
    }

    /**
     * Write float PCM samples as a valid WAV file.
     * Format: IEEE 754 float32, mono, 24kHz.
     */
    private fun writeWav(output: OutputStream, samples: FloatArray) {
        val dataSize = samples.size * 4  // 4 bytes per float32
        val headerSize = 44
        val fileSize = headerSize + dataSize

        val header = ByteBuffer.allocate(headerSize).apply {
            order(ByteOrder.LITTLE_ENDIAN)
            // RIFF chunk
            put("RIFF".toByteArray())
            putInt(fileSize - 8)            // chunk size
            put("WAVE".toByteArray())
            // fmt chunk
            put("fmt ".toByteArray())
            putInt(18)                       // fmt chunk size (18 for float)
            putShort(3)                      // audio format: IEEE float = 3
            putShort(CHANNELS.toShort())
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * CHANNELS * (BITS_PER_SAMPLE / 8))  // byte rate
            putShort((CHANNELS * (BITS_PER_SAMPLE / 8)).toShort())   // block align
            putShort(BITS_PER_SAMPLE.toShort())
            putShort(0)                      // extra param size (for float format)
            // data chunk
            put("data".toByteArray())
            putInt(dataSize)
        }

        output.write(header.array())

        // Write samples as little-endian float32
        val sampleBuf = ByteBuffer.allocate(dataSize).apply {
            order(ByteOrder.LITTLE_ENDIAN)
            samples.forEach { putFloat(it) }
        }
        output.write(sampleBuf.array())
    }
}
