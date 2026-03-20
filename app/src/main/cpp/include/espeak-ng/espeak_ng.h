/* espeak_ng.h - eSpeak-NG extended API header for Android JNI */
#pragma once

#ifdef __cplusplus
extern "C" {
#endif

typedef int espeak_ng_STATUS;

#define ENS_OK                    0
#define ENS_COMPILE_ERROR         0x0001
#define ENS_VERSION_MISMATCH      0x0002
#define ENS_FIFO_BUFFER_FULL      0x0003
#define ENS_NOT_SUPPORTED         0x000C
#define ENS_VOICE_NOT_FOUND       0x0005

espeak_ng_STATUS espeak_ng_InitializePath(const char *path);
espeak_ng_STATUS espeak_ng_Initialize(void *error);
espeak_ng_STATUS espeak_ng_SetVoiceByName(const char *name);
espeak_ng_STATUS espeak_ng_Synthesize(const void *text, size_t size, unsigned int position,
                                       int position_type, unsigned int end_position,
                                       unsigned int flags, unsigned int *unique_identifier,
                                       void *user_data);
espeak_ng_STATUS espeak_ng_Synchronize(void);
espeak_ng_STATUS espeak_ng_Terminate(void);

#ifdef __cplusplus
}
#endif
