/* speak_lib.h - minimal eSpeak-NG C API header for Android JNI
 * Based on eSpeak-NG public API.
 * Full headers available from: https://github.com/espeak-ng/espeak-ng
 */
#pragma once

#ifdef __cplusplus
extern "C" {
#endif

#define espeakCHARS_AUTO    0
#define espeakCHARS_UTF8    1
#define espeakCHARS_8BIT    2
#define espeakCHARS_WCHAR   3
#define espeakCHARS_16BIT   4

#define espeakSSML          0x10
#define espeakPHONEMES_IPA  4

typedef enum {
    espeakEVENT_LIST_TERMINATED = 0,
    espeakEVENT_WORD = 1,
    espeakEVENT_SENTENCE = 2,
    espeakEVENT_MARK = 3,
    espeakEVENT_PLAY = 4,
    espeakEVENT_END = 5,
    espeakEVENT_MSG_TERMINATED = 6,
    espeakEVENT_PHONEME = 7,
    espeakEVENT_SAMPLERATE = 8
} espeak_EVENT_TYPE;

typedef struct {
    espeak_EVENT_TYPE type;
    unsigned int unique_identifier;
    int text_position;
    int length;
    int audio_position;
    int sample;
    void *user_data;
    union {
        int number;
        const char *name;
        unsigned int string_id;
    } id;
} espeak_EVENT;

typedef enum {
    AUDIO_OUTPUT_PLAYBACK,
    AUDIO_OUTPUT_RETRIEVAL,
    AUDIO_OUTPUT_SYNCHRONOUS,
    AUDIO_OUTPUT_SYNCH_PLAYBACK
} espeak_AUDIO_OUTPUT;

typedef int (*t_espeak_callback)(short*, int, espeak_EVENT*);

int espeak_Initialize(espeak_AUDIO_OUTPUT output, int buflength, const char *path, int options);
void espeak_SetSynthCallback(t_espeak_callback SynthCallback);
int espeak_SetVoiceByName(const char *name);
const char *espeak_TextToPhonemes(const void **textptr, int textmode, int phonememode, int *endpos, int flags);
int espeak_Synchronize(void);
int espeak_Terminate(void);

#ifdef __cplusplus
}
#endif
