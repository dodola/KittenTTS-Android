#include <jni.h>
#include <string>
#include <android/log.h>

extern "C" {
#include "espeak-ng/speak_lib.h"
}

#define LOG_TAG "EspeakJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static int phoneme_callback(short* wav, int numsamples, espeak_EVENT* events) {
    (void)wav;
    (void)numsamples;
    (void)events;
    return 0;
}

extern "C" {

/**
 * Initialize eSpeak-NG with the given data directory path.
 * Uses espeak_Initialize(AUDIO_OUTPUT_SYNCHRONOUS, 0, dataPath, 0).
 * dataPath must be the *parent* of espeak-ng-data (the library appends /espeak-ng-data).
 *
 * Returns the sample rate on success (>0), -1 on failure.
 */
JNIEXPORT jboolean JNICALL
Java_com_kittenml_tts_tts_EspeakPhonemizer_nativeInit(
        JNIEnv *env, jobject /*thiz*/, jstring dataPath) {

    const char *path = env->GetStringUTFChars(dataPath, nullptr);

    LOGI("Initializing eSpeak-NG: path='%s' (will look for %s/espeak-ng-data)", path, path);

    // espeak_Initialize appends "/espeak-ng-data" to path internally.
    // Pass the *parent* directory of espeak-ng-data (e.g. filesDir), not the data dir itself.
    // Returns sample rate on success (e.g. 22050), -1 on failure.
    int sampleRate = espeak_Initialize(AUDIO_OUTPUT_SYNCHRONOUS, 0, path, 0);
    LOGI("espeak_Initialize returned: %d", sampleRate);
    if (sampleRate < 0) {
        LOGE("espeak_Initialize failed: returned %d", sampleRate);
        env->ReleaseStringUTFChars(dataPath, path);
        return JNI_FALSE;
    }

    // Set output mode: we want phoneme output only, no audio
    espeak_SetSynthCallback(phoneme_callback);

    env->ReleaseStringUTFChars(dataPath, path);
    LOGI("eSpeak-NG initialized successfully (sample rate: %d)", sampleRate);
    return JNI_TRUE;
}

/**
 * Convert text to IPA phonemes using eSpeak-NG.
 *
 * Mirrors Python EspeakBackend with:
 *   language="en-us", preserve_punctuation=True, with_stress=True
 *
 * Uses espeak_TextToPhonemes with phonememode=2 (IPA + stress).
 */
JNIEXPORT jstring JNICALL
Java_com_kittenml_tts_tts_EspeakPhonemizer_nativePhonemize(
        JNIEnv *env, jobject /*thiz*/, jstring text, jstring language) {

    const char *textChars = env->GetStringUTFChars(text, nullptr);
    const char *langChars = env->GetStringUTFChars(language, nullptr);

    // Set voice/language using the older speak_lib.h API
    int voiceResult = espeak_SetVoiceByName(langChars);
    if (voiceResult != 0) {
        LOGE("Failed to set voice '%s': %d, falling back to en", langChars, voiceResult);
        espeak_SetVoiceByName("en");
    }

    std::string result;
    const char *ptext = textChars;

    // phonememode=2: IPA phonemes with stress markers
    while (ptext != nullptr && *ptext != '\0') {
        const char *phoneme_result = espeak_TextToPhonemes(
            (const void **)&ptext,
            espeakCHARS_UTF8,
            2,  // IPA with stress
            nullptr,
            0
        );
        if (phoneme_result != nullptr) {
            result += phoneme_result;
        }
        if (ptext == nullptr) break;
    }

    env->ReleaseStringUTFChars(text, textChars);
    env->ReleaseStringUTFChars(language, langChars);

    return env->NewStringUTF(result.c_str());
}

} // extern "C"
