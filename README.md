# KittenTTS Android

<img src="icon.png" width="96" />

A fully offline Android TTS app powered by [KittenTTS](https://github.com/KittenML/KittenTTS) ONNX models and eSpeak-NG phonemization. No internet required — all model files are bundled in the APK.

## Features

- 8 expressive voices: Bella, Jasper, Luna, Bruno, Rosie, Hugo, Kiki, Leo
- Adjustable speed (0.5x – 2.0x)
- WAV export to Downloads
- ~60 MB APK (nano model, fp32)
- Supports Android API 26+ (Android 8.0)

## Architecture

```
Text Input
  → TextProcessor      (number/currency/abbreviation normalization)
  → TextChunker        (sentence splitting, max 400 chars/chunk)
  → EspeakPhonemizer   (JNI → libttsespeak.so → IPA phonemes)
  → TextCleaner        (IPA → token IDs)
  → OnnxInferenceSession (ONNX Runtime, inputs: input_ids / style / speed)
  → FloatArray audio   (24 kHz, trimmed)
  → AudioTrack playback / WAV export
```

The inference pipeline exactly mirrors the Python `KittenTTS_1_Onnx` class.

## Build

### Prerequisites

- Android Studio Hedgehog or later / Android SDK 34
- NDK 25+
- All model files and native libraries are already included in this repo

### Steps

```bash
git clone git@github.com:dodola/KittenTTS-Android.git
cd KittenTTS-Android
./gradlew assembleDebug
```

Install:

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Project Structure

```
app/src/main/
├── assets/models/nano/
│   ├── config.json                  # Model config (type, voices, speed priors)
│   ├── kitten_tts_nano_v0_8.onnx    # 15M param ONNX model (~56 MB fp32)
│   ├── voices.npz                   # Voice style embeddings
│   └── espeak-ng-data/              # eSpeak-NG phoneme data (English)
├── cpp/
│   ├── CMakeLists.txt
│   ├── espeak_jni.cpp               # JNI glue: espeak_Initialize + TextToPhonemes
│   └── include/espeak-ng/           # Minimal C API headers
├── jniLibs/{abi}/
│   └── libttsespeak.so              # Precompiled eSpeak-NG for Android
└── java/com/kittenml/tts/
    ├── MainActivity.kt
    ├── MainViewModel.kt
    ├── tts/
    │   ├── KittenTTSEngine.kt       # Main facade
    │   ├── EspeakPhonemizer.kt      # JNI interface
    │   ├── OnnxInferenceSession.kt  # ONNX Runtime wrapper
    │   ├── TextCleaner.kt           # IPA → token IDs
    │   ├── TextProcessor.kt         # Text normalization
    │   └── TextChunker.kt           # Sentence chunking
    ├── audio/
    │   ├── AudioPlayer.kt           # AudioTrack playback
    │   └── AudioExporter.kt         # WAV export
    └── util/
        ├── AssetExtractor.kt        # assets → filesDir on first launch
        └── NpzParser.kt             # Pure Kotlin NPZ/NPY parser
```

## Model

Uses `KittenML/kitten-tts-nano-0.8` from Hugging Face — 15M parameters, fp32.

| Model   | Params | Size   | Quality |
|---------|--------|--------|---------|
| nano    | 15M    | ~56 MB | Good    |
| micro   | 40M    | ~150 MB| Better  |
| mini    | 80M    | ~300 MB| Best    |

To switch models, run `setup_models.sh` with a different repo and replace the assets.

## Native Library

`libttsespeak.so` is extracted from the [eSpeak for Android](https://f-droid.org/packages/com.reecedunn.espeak/) APK (v1.52.0). Use `extract_espeak.sh` to regenerate it from a fresh APK download.

## License

- KittenTTS model weights: see [KittenML/kitten-tts-nano-0.8](https://huggingface.co/KittenML/kitten-tts-nano-0.8)
- eSpeak-NG: [GPL v3](https://github.com/espeak-ng/espeak-ng/blob/master/COPYING)
- Android app code: MIT

## Preview

<img src="intro.png" width="360" />
