package com.kittenml.tts.tts

/**
 * EspeakPhonemizer: JNI interface to eSpeak-NG for text-to-phoneme conversion.
 *
 * Mirrors Python: phonemizer.backend.EspeakBackend(
 *     language="en-us", preserve_punctuation=True, with_stress=True
 * )
 *
 * Usage:
 *   EspeakPhonemizer.init(espeakDataPath)
 *   val ipa = EspeakPhonemizer.phonemize("Hello world.")
 */
object EspeakPhonemizer {

    private var initialized = false

    init {
        // Load the eSpeak-NG library first (libttsespeak.so), then our JNI glue.
        // Both names must match the actual .so filenames without "lib" prefix and ".so" suffix.
        System.loadLibrary("ttsespeak")
        System.loadLibrary("espeak_jni")
    }

    /**
     * Initialize eSpeak-NG with the path to espeak-ng-data directory.
     * Must be called before phonemize().
     *
     * @param dataPath Absolute path to espeak-ng-data directory
     * @return true if initialization succeeded
     */
    fun init(dataPath: String): Boolean {
        if (initialized) return true
        val result = nativeInit(dataPath)
        initialized = result
        return result
    }

    /**
     * Convert text to IPA phonemes using eSpeak-NG.
     * Equivalent to Python EspeakBackend.phonemize([text]) with en-us, preserve_punctuation=True, with_stress=True.
     *
     * @param text Input text to phonemize
     * @param language Language code (default: "en-us")
     * @return IPA string
     */
    fun phonemize(text: String, language: String = "en-us"): String {
        check(initialized) { "EspeakPhonemizer not initialized. Call init() first." }
        return nativePhonemize(text, language)
    }

    fun isInitialized(): Boolean = initialized

    // JNI native methods - implemented in espeak_jni.cpp
    private external fun nativeInit(dataPath: String): Boolean
    private external fun nativePhonemize(text: String, language: String): String
}
