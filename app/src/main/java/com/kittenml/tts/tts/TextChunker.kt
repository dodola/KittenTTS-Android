package com.kittenml.tts.tts

/**
 * TextChunker: splits long text into sentence chunks for TTS inference.
 * Mirrors Python chunk_text() and ensure_punctuation().
 */
object TextChunker {

    private const val MAX_LEN = 400
    private val SENTENCE_SPLIT = Regex("""[.!?]+""")
    private val END_PUNCTUATION = setOf('.', '!', '?', ',', ';', ':')

    fun ensurePunctuation(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return trimmed
        return if (trimmed.last() in END_PUNCTUATION) trimmed else "$trimmed,"
    }

    fun chunkText(text: String, maxLen: Int = MAX_LEN): List<String> {
        val sentences = SENTENCE_SPLIT.split(text)
        val chunks = mutableListOf<String>()

        for (sentence in sentences) {
            val trimmedSentence = sentence.trim()
            if (trimmedSentence.isEmpty()) continue

            if (trimmedSentence.length <= maxLen) {
                chunks.add(ensurePunctuation(trimmedSentence))
            } else {
                // Split long sentences by words
                val words = trimmedSentence.split(" ")
                var tempChunk = StringBuilder()
                for (word in words) {
                    val addLen = if (tempChunk.isEmpty()) word.length else tempChunk.length + 1 + word.length
                    if (addLen <= maxLen) {
                        if (tempChunk.isNotEmpty()) tempChunk.append(" ")
                        tempChunk.append(word)
                    } else {
                        if (tempChunk.isNotEmpty()) {
                            chunks.add(ensurePunctuation(tempChunk.toString().trim()))
                        }
                        tempChunk = StringBuilder(word)
                    }
                }
                if (tempChunk.isNotEmpty()) {
                    chunks.add(ensurePunctuation(tempChunk.toString().trim()))
                }
            }
        }

        return chunks
    }
}
