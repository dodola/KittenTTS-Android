package com.kittenml.tts.tts

/**
 * TextCleaner: converts IPA phoneme strings to token IDs.
 *
 * Exactly mirrors Python TextCleaner:
 *   symbols = [pad] + [;:,.!?¡¿—..."«»"" ] + [A-Za-z] + [IPA chars]
 *   token 0  = $ (pad)
 *   token 10 = … (used as end-of-sequence marker in practice)
 *
 * Unknown characters are silently skipped.
 */
class TextCleaner {

    val wordIndexDictionary: Map<Char, Int>

    init {
        val pad = "$"
        val punctuation = ";:,.!?¡¿—…\"«»\u201c\u201d "
        val letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
        val lettersIpa = "ɑɐɒæɓʙβɔɕçɗɖðʤəɘɚɛɜɝɞɟʄɡɠɢʛɦɧħɥʜɨɪʝɭɬɫɮʟɱɯɰŋɳɲɴøɵɸθœɶʘɹɺɾɻʀʁɽʂʃʈʧʉʊʋⱱʌɣɤʍχʎʏʑʐʒʔʡʕʢǀǁǂǃˈˌːˑʼʴʰʱʲʷˠˤ˞↓↑→↗↘\u0329ᵻ"

        val symbols = pad + punctuation + letters + lettersIpa
        wordIndexDictionary = symbols.mapIndexed { index, char -> char to index }.toMap()
    }

    /**
     * Convert a phoneme string to a list of token IDs.
     * Unknown characters are silently skipped.
     */
    fun clean(text: String): List<Int> {
        return text.mapNotNull { char -> wordIndexDictionary[char] }
    }

    /**
     * Tokenize using basic_english_tokenize (split on word boundary and punctuation),
     * join with spaces, then clean to token IDs.
     * Inserts 0 at head and [10, 0] at tail.
     */
    fun textToIds(phonemes: String): IntArray {
        val tokens = basicEnglishTokenize(phonemes)
        val joined = tokens.joinToString(" ")
        val ids = clean(joined).toMutableList()
        ids.add(0, 0)    // prepend pad
        ids.add(10)       // append ellipsis token (EOS)
        ids.add(0)        // append pad
        return ids.toIntArray()
    }

    private fun basicEnglishTokenize(text: String): List<String> {
        // Mirrors Python: re.findall(r"\w+|[^\w\s]", text)
        val result = mutableListOf<String>()
        val regex = Regex("""\w+|[^\w\s]""")
        regex.findAll(text).forEach { result.add(it.value) }
        return result
    }
}
