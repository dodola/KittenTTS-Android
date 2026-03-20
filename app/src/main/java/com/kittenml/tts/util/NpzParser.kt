package com.kittenml.tts.util

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

/**
 * NpzParser: pure Kotlin parser for NumPy's NPZ (ZIP of NPY) format.
 *
 * Supports dtype float32 (`<f4`) arrays of any shape.
 * Returns Map<String, FloatArray> from array name to flat float data.
 * Shape information is also returned for indexing.
 */
object NpzParser {

    data class NpyArray(val data: FloatArray, val shape: IntArray)

    /**
     * Parse an NPZ file (ZIP archive of .npy files).
     * The .npy extension is stripped from key names to match Python behavior.
     */
    fun parseNpz(input: InputStream): Map<String, NpyArray> {
        val result = mutableMapOf<String, NpyArray>()
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".npy")) {
                    val name = entry.name.removeSuffix(".npy")
                    val bytes = zip.readBytes()
                    result[name] = parseNpy(bytes)
                }
                entry = zip.nextEntry
            }
        }
        return result
    }

    /**
     * Parse a single NPY file from byte array.
     * Supports only float32 (`<f4`) dtype arrays.
     */
    fun parseNpy(bytes: ByteArray): NpyArray {
        // Magic: \x93NUMPY
        require(bytes[0].toInt() and 0xFF == 0x93) { "Not a numpy file: bad magic" }
        require(bytes[1].toInt().toChar() == 'N') { "Not a numpy file" }
        require(bytes[2].toInt().toChar() == 'U') { "Not a numpy file" }
        require(bytes[3].toInt().toChar() == 'M') { "Not a numpy file" }
        require(bytes[4].toInt().toChar() == 'P') { "Not a numpy file" }
        require(bytes[5].toInt().toChar() == 'Y') { "Not a numpy file" }

        val majorVersion = bytes[6].toInt() and 0xFF
        val headerLen = if (majorVersion == 1) {
            // v1.0: 2-byte little-endian header length at bytes[8:10]
            (bytes[8].toInt() and 0xFF) or ((bytes[9].toInt() and 0xFF) shl 8)
        } else {
            // v2.0+: 4-byte little-endian header length at bytes[8:12]
            (bytes[8].toInt() and 0xFF) or
                ((bytes[9].toInt() and 0xFF) shl 8) or
                ((bytes[10].toInt() and 0xFF) shl 16) or
                ((bytes[11].toInt() and 0xFF) shl 24)
        }

        val headerStart = if (majorVersion == 1) 10 else 12
        val headerEnd = headerStart + headerLen
        val header = String(bytes, headerStart, headerLen, Charsets.US_ASCII)

        // Parse dtype from header
        val dtypeMatch = Regex("""'descr'\s*:\s*'([^']+)'""").find(header)
        val dtype = dtypeMatch?.groupValues?.get(1)?.trim() ?: "<f4"
        require(dtype == "<f4" || dtype == "float32") {
            "Unsupported dtype: $dtype. Only float32 (<f4) is supported."
        }

        // Parse shape from header - e.g. "(256, 512)" or "(256,)"
        val shapeMatch = Regex("""'shape'\s*:\s*\(([^)]*)\)""").find(header)
        val shapeStr = shapeMatch?.groupValues?.get(1) ?: ""
        val shape = shapeStr.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { it.toInt() }
            .toIntArray()

        val totalElements = if (shape.isEmpty()) 1 else shape.fold(1) { acc, v -> acc * v }
        val dataStart = headerEnd

        val buffer = ByteBuffer.wrap(bytes, dataStart, bytes.size - dataStart)
        buffer.order(ByteOrder.LITTLE_ENDIAN)

        val floats = FloatArray(totalElements)
        for (i in 0 until totalElements) {
            floats[i] = buffer.getFloat()
        }

        return NpyArray(floats, shape)
    }
}
