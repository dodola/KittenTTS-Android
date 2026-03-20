package com.kittenml.tts.tts

import java.util.regex.Pattern

/**
 * TextProcessor: Kotlin port of Python TextPreprocessor.
 * Applies the same ordered pipeline of text normalization steps.
 *
 * Default config mirrors Python's KittenTTS_1_Onnx constructor:
 *   TextPreprocessor(remove_punctuation=False)
 */
class TextProcessor(
    private val lowercase: Boolean = true,
    private val replaceNumbers: Boolean = true,
    private val replaceFloats: Boolean = true,
    private val expandContractions: Boolean = true,
    private val expandModelNames: Boolean = true,
    private val expandOrdinals: Boolean = true,
    private val expandPercentages: Boolean = true,
    private val expandCurrency: Boolean = true,
    private val expandTime: Boolean = true,
    private val expandRanges: Boolean = true,
    private val expandUnits: Boolean = true,
    private val expandScaleSuffixes: Boolean = true,
    private val expandScientificNotation: Boolean = true,
    private val expandFractions: Boolean = true,
    private val expandDecades: Boolean = true,
    private val expandPhoneNumbers: Boolean = true,
    private val expandIpAddresses: Boolean = true,
    private val normalizeLeadingDecimals: Boolean = true,
    private val expandRomanNumerals: Boolean = false,
    private val removeUrls: Boolean = true,
    private val removeEmails: Boolean = true,
    private val removeHtml: Boolean = true,
    private val removeHashtags: Boolean = false,
    private val removeMentions: Boolean = false,
    private val removePunctuation: Boolean = false,  // false for TTS
    private val removeExtraWhitespace: Boolean = true,
) {

    fun process(text: String): String {
        var t = text

        t = normalizeUnicode(t)
        if (removeHtml) t = removeHtmlTags(t)
        if (removeUrls) t = removeUrls(t)
        if (removeEmails) t = removeEmails(t)
        if (removeHashtags) t = removeHashtags(t)
        if (removeMentions) t = removeMentions(t)
        if (expandContractions) t = expandContractions(t)
        if (expandIpAddresses) t = expandIpAddresses(t)
        if (normalizeLeadingDecimals) t = normalizeLeadingDecimals(t)
        if (expandCurrency) t = expandCurrency(t)
        if (expandPercentages) t = expandPercentages(t)
        if (expandScientificNotation) t = expandScientificNotation(t)
        if (expandTime) t = expandTime(t)
        if (expandOrdinals) t = expandOrdinals(t)
        if (expandUnits) t = expandUnits(t)
        if (expandScaleSuffixes) t = expandScaleSuffixes(t)
        if (expandFractions) t = expandFractions(t)
        if (expandDecades) t = expandDecades(t)
        if (expandPhoneNumbers) t = expandPhoneNumbers(t)
        if (expandRanges) t = expandRanges(t)
        if (expandModelNames) t = expandModelNames(t)
        if (expandRomanNumerals) t = expandRomanNumerals(t)
        if (replaceNumbers) t = replaceNumbers(t, replaceFloats)
        if (removePunctuation) t = removePunctuation(t)
        if (lowercase) t = t.lowercase()
        if (removeExtraWhitespace) t = removeExtraWhitespace(t)

        return t
    }

    operator fun invoke(text: String): String = process(text)

    // ─── Number helpers ───────────────────────────────────────────────

    companion object {
        private val ONES = listOf(
            "", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
            "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen",
            "seventeen", "eighteen", "nineteen"
        )
        private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
        private val SCALE = listOf("", "thousand", "million", "billion", "trillion")

        private val ORDINAL_EXCEPTIONS = mapOf(
            "one" to "first", "two" to "second", "three" to "third", "four" to "fourth",
            "five" to "fifth", "six" to "sixth", "seven" to "seventh", "eight" to "eighth",
            "nine" to "ninth", "twelve" to "twelfth"
        )

        private val CURRENCY_SYMBOLS = mapOf(
            '$' to "dollar", '€' to "euro", '£' to "pound", '¥' to "yen",
            '₹' to "rupee", '₩' to "won", '₿' to "bitcoin"
        )

        private val SCALE_MAP = mapOf('K' to "thousand", 'M' to "million", 'B' to "billion", 'T' to "trillion")

        private val UNIT_MAP = mapOf(
            "km" to "kilometers", "kg" to "kilograms", "mg" to "milligrams",
            "ml" to "milliliters", "gb" to "gigabytes", "mb" to "megabytes",
            "kb" to "kilobytes", "tb" to "terabytes",
            "hz" to "hertz", "khz" to "kilohertz", "mhz" to "megahertz", "ghz" to "gigahertz",
            "mph" to "miles per hour", "kph" to "kilometers per hour",
            "ms" to "milliseconds", "ns" to "nanoseconds", "µs" to "microseconds",
            "°c" to "degrees Celsius", "c°" to "degrees Celsius",
            "°f" to "degrees Fahrenheit", "f°" to "degrees Fahrenheit"
        )

        private val DECADE_MAP = mapOf(
            0 to "hundreds", 1 to "tens", 2 to "twenties", 3 to "thirties", 4 to "forties",
            5 to "fifties", 6 to "sixties", 7 to "seventies", 8 to "eighties", 9 to "nineties"
        )

        private val DIGIT_WORDS = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")

        fun threeDigitsToWords(n: Int): String {
            if (n == 0) return ""
            val parts = mutableListOf<String>()
            val hundreds = n / 100
            val remainder = n % 100
            if (hundreds > 0) parts.add("${ONES[hundreds]} hundred")
            if (remainder < 20) {
                if (remainder > 0) parts.add(ONES[remainder])
            } else {
                val tensWord = TENS[remainder / 10]
                val onesWord = ONES[remainder % 10]
                parts.add(if (onesWord.isNotEmpty()) "$tensWord-$onesWord" else tensWord)
            }
            return parts.joinToString(" ")
        }

        fun numberToWords(n: Long): String {
            if (n == 0L) return "zero"
            if (n < 0) return "negative ${numberToWords(-n)}"

            // X00-X999 read as "X hundred" e.g. 1200 → "twelve hundred"
            if (n in 100..9999 && n % 100 == 0L && n % 1000 != 0L) {
                val hundreds = (n / 100).toInt()
                if (hundreds < 20) return "${ONES[hundreds]} hundred"
            }

            val parts = mutableListOf<String>()
            var num = n
            for (i in SCALE.indices) {
                val chunk = (num % 1000).toInt()
                if (chunk != 0) {
                    val chunkWords = threeDigitsToWords(chunk)
                    val scale = SCALE[i]
                    parts.add(if (scale.isNotEmpty()) "$chunkWords $scale" else chunkWords)
                }
                num /= 1000
                if (num == 0L) break
            }
            return parts.reversed().joinToString(" ")
        }

        fun floatToWords(value: String, decimalSep: String = "point"): String {
            val negative = value.startsWith("-")
            val text = if (negative) value.substring(1) else value

            return if ("." in text) {
                val (intPart, decPart) = text.split(".", limit = 2)
                val intWords = if (intPart.isNotEmpty()) numberToWords(intPart.toLong()) else "zero"
                val digitMap = listOf("zero") + ONES.drop(1)
                val decWords = decPart.map { digitMap[it.digitToInt()] }.joinToString(" ")
                val result = "$intWords $decimalSep $decWords"
                if (negative) "negative $result" else result
            } else {
                val result = numberToWords(text.toLong())
                if (negative) "negative $result" else result
            }
        }

        fun ordinalSuffix(n: Int): String {
            val word = numberToWords(n.toLong())
            val (prefix, last, joiner) = when {
                "-" in word -> {
                    val idx = word.lastIndexOf('-')
                    Triple(word.substring(0, idx), word.substring(idx + 1), "-")
                }
                " " in word -> {
                    val idx = word.lastIndexOf(' ')
                    Triple(word.substring(0, idx), word.substring(idx + 1), " ")
                }
                else -> Triple("", word, "")
            }

            val lastOrd = ORDINAL_EXCEPTIONS[last] ?: when {
                last.endsWith("t") -> last + "h"
                last.endsWith("e") -> last.dropLast(1) + "th"
                else -> last + "th"
            }

            return if (prefix.isNotEmpty()) "$prefix$joiner$lastOrd" else lastOrd
        }

        fun romanToInt(s: String): Int {
            val val_ = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
            var result = 0
            var prev = 0
            for (ch in s.reversed()) {
                val curr = val_[ch] ?: 0
                result += if (curr >= prev) curr else -curr
                prev = curr
            }
            return result
        }
    }

    // ─── Regex patterns ───────────────────────────────────────────────

    private val RE_URL = Regex("""https?://\S+|www\.\S+""")
    private val RE_EMAIL = Regex("""\b[\w.+-]+@[\w-]+\.[a-z]{2,}\b""", RegexOption.IGNORE_CASE)
    private val RE_HTML = Regex("""<[^>]+>""")
    private val RE_HASHTAG = Regex("""#\w+""")
    private val RE_MENTION = Regex("""@\w+""")
    private val RE_PUNCT = Regex("""[^\w\s.,?!;:\-\u2014\u2013\u2026]""")
    private val RE_SPACES = Regex("""\s+""")
    private val RE_NUMBER = Regex("""(?<![a-zA-Z])-?[\d,]+(?:\.\d+)?""")
    private val RE_ORDINAL = Regex("""\b(\d+)(st|nd|rd|th)\b""", RegexOption.IGNORE_CASE)
    private val RE_PERCENT = Regex("""(-?[\d,]+(?:\.\d+)?)\s*%""")
    private val RE_CURRENCY = Regex("""([$€£¥₹₩₿])\s*([\d,]+(?:\.\d+)?)\s*([KMBT])?(?![a-zA-Z\d])""")
    private val RE_TIME = Regex("""\b(\d{1,2}):(\d{2})(?::(\d{2}))?\s*(am|pm)?\b""", RegexOption.IGNORE_CASE)
    private val RE_RANGE = Regex("""(?<!\w)(\d+)-(\d+)(?!\w)""")
    private val RE_MODEL_VER = Regex("""\b([a-zA-Z][a-zA-Z0-9]*)-(\d[\d.]*)(?=[^\d.]|$)""")
    private val RE_UNIT = Regex("""(\d+(?:\.\d+)?)\s*(km|kg|mg|ml|gb|mb|kb|tb|hz|khz|mhz|ghz|mph|kph|°[cCfF]|[cCfF]°|ms|ns|µs)\b""", RegexOption.IGNORE_CASE)
    private val RE_SCALE = Regex("""(?<![a-zA-Z])(\d+(?:\.\d+)?)\s*([KMBT])(?![a-zA-Z\d])""")
    private val RE_SCI = Regex("""(?<![a-zA-Z\d])(-?\d+(?:\.\d+)?)[eE]([+-]?\d+)(?![a-zA-Z\d])""")
    private val RE_FRACTION = Regex("""\b(\d+)\s*/\s*(\d+)\b""")
    private val RE_DECADE = Regex("""\b(\d{1,3})0s\b""")
    private val RE_LEAD_DEC = Regex("""(?<!\d)\.([\d])""")

    // ─── Transform functions ───────────────────────────────────────────

    private fun normalizeUnicode(text: String): String {
        // Java's Normalizer.normalize with NFC
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC)
    }

    private fun removeHtmlTags(text: String): String = RE_HTML.replace(text, " ")

    private fun removeUrls(text: String): String = RE_URL.replace(text, "").trim()

    private fun removeEmails(text: String): String = RE_EMAIL.replace(text, "").trim()

    private fun removeHashtags(text: String): String = RE_HASHTAG.replace(text, "")

    private fun removeMentions(text: String): String = RE_MENTION.replace(text, "")

    private fun removePunctuation(text: String): String = RE_PUNCT.replace(text, " ")

    private fun removeExtraWhitespace(text: String): String = RE_SPACES.replace(text, " ").trim()

    private fun expandContractions(text: String): String {
        val contractions = mapOf(
            Regex("""\bcan't\b""", RegexOption.IGNORE_CASE) to "cannot",
            Regex("""\bwon't\b""", RegexOption.IGNORE_CASE) to "will not",
            Regex("""\bshan't\b""", RegexOption.IGNORE_CASE) to "shall not",
            Regex("""\bain't\b""", RegexOption.IGNORE_CASE) to "is not",
            Regex("""\blet's\b""", RegexOption.IGNORE_CASE) to "let us",
            Regex("""\bit's\b""", RegexOption.IGNORE_CASE) to "it is",
            Regex("""\b(\w+)n't\b""", RegexOption.IGNORE_CASE) to "$1 not",
            Regex("""\b(\w+)'re\b""", RegexOption.IGNORE_CASE) to "$1 are",
            Regex("""\b(\w+)'ve\b""", RegexOption.IGNORE_CASE) to "$1 have",
            Regex("""\b(\w+)'ll\b""", RegexOption.IGNORE_CASE) to "$1 will",
            Regex("""\b(\w+)'d\b""", RegexOption.IGNORE_CASE) to "$1 would",
            Regex("""\b(\w+)'m\b""", RegexOption.IGNORE_CASE) to "$1 am"
        )
        var t = text
        for ((pattern, replacement) in contractions) {
            t = pattern.replace(t, replacement)
        }
        return t
    }

    private fun expandIpAddresses(text: String): String {
        return Regex("""\b(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})\b""").replace(text) { mr ->
            mr.groupValues.drop(1).joinToString(" dot ") { octet ->
                octet.map { DIGIT_WORDS[it.digitToInt()] }.joinToString(" ")
            }
        }
    }

    private fun normalizeLeadingDecimals(text: String): String {
        var t = Regex("""(?<!\d)(-)\.(\d)""").replace(text) { "${it.groupValues[1]}0.${it.groupValues[2]}" }
        t = RE_LEAD_DEC.replace(t) { "0.${it.groupValues[1]}" }
        return t
    }

    private fun expandCurrency(text: String): String {
        return RE_CURRENCY.replace(text) { mr ->
            val symbol = mr.groupValues[1][0]
            val raw = mr.groupValues[2].replace(",", "")
            val scaleSuffix = mr.groupValues[3].ifEmpty { null }
            val unit = CURRENCY_SYMBOLS[symbol] ?: ""

            if (scaleSuffix != null) {
                val scaleWord = SCALE_MAP[scaleSuffix[0]] ?: ""
                val num = if ("." in raw) floatToWords(raw) else numberToWords(raw.toLong())
                "$num $scaleWord ${unit}s".trim()
            } else if ("." in raw) {
                val (intPart, decPart) = raw.split(".", limit = 2)
                val decVal = decPart.take(2).padEnd(2, '0').toInt()
                val intWords = numberToWords(intPart.toLong())
                val result = if (unit.isNotEmpty()) "${intWords} ${unit}s" else intWords
                if (decVal > 0) {
                    val cents = numberToWords(decVal.toLong())
                    "$result and $cents cent${if (decVal != 1) "s" else ""}"
                } else result
            } else {
                val v = raw.toLong()
                val words = numberToWords(v)
                if (unit.isNotEmpty()) "$words $unit${if (v != 1L) "s" else ""}" else words
            }
        }
    }

    private fun expandPercentages(text: String): String {
        return RE_PERCENT.replace(text) { mr ->
            val raw = mr.groupValues[1].replace(",", "")
            val words = if ("." in raw) floatToWords(raw) else numberToWords(raw.toLong())
            "$words percent"
        }
    }

    private fun expandScientificNotation(text: String): String {
        return RE_SCI.replace(text) { mr ->
            val coeffRaw = mr.groupValues[1]
            val exp = mr.groupValues[2].toInt()
            val coeffWords = if ("." in coeffRaw) floatToWords(coeffRaw) else numberToWords(coeffRaw.toLong())
            val expWords = numberToWords(Math.abs(exp).toLong())
            val sign = if (exp < 0) "negative " else ""
            "$coeffWords times ten to the $sign$expWords"
        }
    }

    private fun expandTime(text: String): String {
        return RE_TIME.replace(text) { mr ->
            val h = mr.groupValues[1].toInt()
            val mins = mr.groupValues[2].toInt()
            val suffix = mr.groupValues[4].ifEmpty { null }?.let { " ${it.lowercase()}" } ?: ""
            val hWords = numberToWords(h.toLong())
            when {
                mins == 0 -> if (suffix.isEmpty()) "${hWords} hundred" else "$hWords$suffix"
                mins < 10 -> "$hWords oh ${numberToWords(mins.toLong())}$suffix"
                else -> "$hWords ${numberToWords(mins.toLong())}$suffix"
            }
        }
    }

    private fun expandOrdinals(text: String): String {
        return RE_ORDINAL.replace(text) { mr ->
            ordinalSuffix(mr.groupValues[1].toInt())
        }
    }

    private fun expandUnits(text: String): String {
        return RE_UNIT.replace(text) { mr ->
            val raw = mr.groupValues[1]
            val unit = mr.groupValues[2].lowercase()
            val expanded = UNIT_MAP[unit] ?: mr.groupValues[2]
            val num = if ("." in raw) floatToWords(raw) else numberToWords(raw.toLong())
            "$num $expanded"
        }
    }

    private fun expandScaleSuffixes(text: String): String {
        return RE_SCALE.replace(text) { mr ->
            val raw = mr.groupValues[1]
            val suffix = mr.groupValues[2][0]
            val scaleWord = SCALE_MAP[suffix] ?: mr.groupValues[2]
            val num = if ("." in raw) floatToWords(raw) else numberToWords(raw.toLong())
            "$num $scaleWord"
        }
    }

    private fun expandFractions(text: String): String {
        return RE_FRACTION.replace(text) { mr ->
            val num = mr.groupValues[1].toInt()
            val den = mr.groupValues[2].toInt()
            if (den == 0) return@replace mr.value
            val numWords = numberToWords(num.toLong())
            val denomWord = when (den) {
                2 -> if (num == 1) "half" else "halves"
                4 -> if (num == 1) "quarter" else "quarters"
                else -> {
                    val ord = ordinalSuffix(den)
                    if (num != 1) "${ord}s" else ord
                }
            }
            "$numWords $denomWord"
        }
    }

    private fun expandDecades(text: String): String {
        return RE_DECADE.replace(text) { mr ->
            val base = mr.groupValues[1].toInt()
            val decadeDigit = base % 10
            val decadeWord = DECADE_MAP[decadeDigit] ?: ""
            if (base < 10) decadeWord
            else {
                val centuryPart = base / 10
                "${numberToWords(centuryPart.toLong())} $decadeWord"
            }
        }
    }

    private fun expandPhoneNumbers(text: String): String {
        fun digitWords(s: String): String = s.map { DIGIT_WORDS[it.digitToInt()] }.joinToString(" ")
        fun joinGroups(vararg groups: String): String = groups.joinToString(" ") { digitWords(it) }

        var t = text
        // 11-digit: 1-800-555-0199
        t = Regex("""(?<!\d-)(?<!\d)\b(\d{1,2})-(\d{3})-(\d{3})-(\d{4})\b(?!-\d)""").replace(t) { mr ->
            joinGroups(mr.groupValues[1], mr.groupValues[2], mr.groupValues[3], mr.groupValues[4])
        }
        // 10-digit: 555-123-4567
        t = Regex("""(?<!\d-)(?<!\d)\b(\d{3})-(\d{3})-(\d{4})\b(?!-\d)""").replace(t) { mr ->
            joinGroups(mr.groupValues[1], mr.groupValues[2], mr.groupValues[3])
        }
        // 7-digit: 555-1234
        t = Regex("""(?<!\d-)\b(\d{3})-(\d{4})\b(?!-\d)""").replace(t) { mr ->
            joinGroups(mr.groupValues[1], mr.groupValues[2])
        }
        return t
    }

    private fun expandRanges(text: String): String {
        return RE_RANGE.replace(text) { mr ->
            val lo = numberToWords(mr.groupValues[1].toLong())
            val hi = numberToWords(mr.groupValues[2].toLong())
            "$lo to $hi"
        }
    }

    private fun expandModelNames(text: String): String {
        return RE_MODEL_VER.replace(text) { mr -> "${mr.groupValues[1]} ${mr.groupValues[2]}" }
    }

    private fun expandRomanNumerals(text: String): String {
        // Simplified: only expand when preceded by title words
        val titleWords = Regex(
            """\b(war|chapter|part|volume|act|scene|book|section|article|king|queen|pope|louis|henry|edward|george|william|james|phase|round|level|stage|class|type|version|episode|season)\b""",
            RegexOption.IGNORE_CASE
        )
        val romanPattern = Regex("""\b(M{0,4})(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})\b""")

        return romanPattern.replace(text) { mr ->
            val roman = mr.value
            if (roman.isBlank()) return@replace roman
            if (roman.length == 1 && roman[0] in listOf('I', 'V', 'X')) {
                val start = mr.range.first
                val preceding = text.substring(maxOf(0, start - 30), start)
                if (!titleWords.containsMatchIn(preceding)) return@replace roman
            }
            try {
                val v = romanToInt(roman)
                if (v == 0) roman else numberToWords(v.toLong())
            } catch (e: Exception) {
                roman
            }
        }
    }

    private fun replaceNumbers(text: String, replaceF: Boolean): String {
        return RE_NUMBER.replace(text) { mr ->
            val raw = mr.value.replace(",", "")
            try {
                if ("." in raw && replaceF) floatToWords(raw)
                else numberToWords(raw.replace("-", "").toLongOrNull()?.let {
                    if (raw.startsWith("-")) -it else it
                } ?: 0L)
            } catch (e: Exception) {
                mr.value
            }
        }
    }
}
