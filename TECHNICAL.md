# KittenTTS Android — Technical Documentation

## Inference Pipeline

The Android pipeline exactly mirrors the Python `KittenTTS_1_Onnx.generate()` method.

### 1. TextProcessor (`TextProcessor.kt`)

Ports `kittentts/preprocess.py` → `TextPreprocessor` class. Applied when `cleanText=true` (default).

Sequential normalization steps:
1. HTML tag removal
2. URL removal
3. Contraction expansion (`won't` → `will not`, etc.)
4. IP address normalization (before decimal handling)
5. Phone number normalization
6. Currency expansion (`$1.5M` → `one point five million dollars`)
7. Scale suffixes (K/M/B/T)
8. Scientific notation
9. Integer/float numbers
10. Ordinals (`1st`, `2nd`, etc.)
11. Fractions (`3/4` → `three quarters`)
12. Time expressions
13. Ranges (`3-5` → `3 to 5`)
14. Percentage
15. Unit abbreviations (km, kg, GHz, etc.)
16. Roman numerals
17. Decades (`80s` → `eighties`)
18. Whitespace normalization

`remove_punctuation` defaults to `false` for TTS (punctuation affects prosody).

### 2. TextChunker (`TextChunker.kt`)

Ports `chunk_text()` from `kittentts/onnx_model.py`.

- Splits on sentence-ending punctuation: `[.!?]+`
- Maximum chunk size: 400 characters
- `ensure_punctuation()`: appends `.` to chunks lacking terminal punctuation (required for correct eSpeak prosody)
- Returns `List<String>` — each chunk is phonemized and inferred independently, then audio is concatenated

### 3. EspeakPhonemizer (`EspeakPhonemizer.kt` + `espeak_jni.cpp`)

JNI interface to `libttsespeak.so`.

**Initialization:**
```kotlin
EspeakPhonemizer.init(context.filesDir.absolutePath)
// → espeak_Initialize(AUDIO_OUTPUT_SYNCHRONOUS, 0, filesDir, 0)
// The library appends "/espeak-ng-data" to the path internally
```

**Phonemization:**
```kotlin
EspeakPhonemizer.phonemize("Hello world.", "en-us")
// → espeak_SetVoiceByName("en-us")
// → loop: espeak_TextToPhonemes(&ptr, espeakCHARS_UTF8, 2, null, 0)
//   phonememode=2 → IPA with stress markers
```

**Library loading order** (critical for Android linker):
```kotlin
System.loadLibrary("ttsespeak")   // libttsespeak.so (SONAME must match!)
System.loadLibrary("espeak_jni")  // libespeak_jni.so (our JNI glue)
```

**`libttsespeak.so` source:** Extracted from `espeak-1.52.0-signed.apk` (F-Droid). The SONAME embedded in the ELF is `libttsespeak.so` — renaming the file breaks the linker.

**`espeak-ng-data` contents required:**
```
espeak-ng-data/
├── phontab         # phoneme table binary
├── phondata        # phoneme data
├── phondata-manifest
├── phonindex       # phoneme index
├── intonations     # intonation patterns
├── en_dict         # English dictionary
├── lang/gmw/
│   ├── en          # English (British) voice definition
│   ├── en-US       # English (American) voice definition
│   └── ...
└── voices/!v/      # variant voice files (optional)
```

Files are in `assets/models/nano/espeak-ng-data/` and extracted to `filesDir/espeak-ng-data/` on first launch via `AssetExtractor`.

### 4. TextCleaner (`TextCleaner.kt`)

Ports Python `TextCleaner` from `kittentts/onnx_model.py`.

Symbol table (matches Python exactly):
```
index 0  = '$'  (pad)
index 1-14  = ';:,.!?¡¿—…"«»"" '  (punctuation)
index 15-66 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz'
index 67+   = IPA characters (~70 Unicode chars, e.g. ɑɐɒæɓʙβ...)
```

`textToIds(phonemes: String): IntArray`:
- Maps each character to its symbol table index (unknown chars skipped)
- Prepends `[0]` (pad)
- Appends `[10, 0]` (EOS = `…`, pad)

Token 10 corresponds to `…` (HORIZONTAL ELLIPSIS, U+2026) which serves as the end-of-sequence marker.

### 5. OnnxInferenceSession (`OnnxInferenceSession.kt`)

Wraps `onnxruntime-android:1.20.0`.

**Input tensors:**

| Name | Type | Shape | Description |
|------|------|-------|-------------|
| `input_ids` | int64 | `[1, N]` | Token IDs from TextCleaner |
| `style` | float32 | `[1, D]` | Voice embedding row (D=256 typically) |
| `speed` | float32 | `[1]` | Speed multiplier (adjusted by speed prior) |

Input names are discovered at runtime from the loaded model (`session.inputNames`) and matched by substring (`input_id`, `style`, `speed`).

**Output:** `float32[1, 1, T]` or `float32[T]` — audio samples at 24 kHz.

**Trimming:** Last 5000 samples removed to eliminate trailing synthesis artifacts (mirrors Python).

### 6. Voice Style Vectors (`NpzParser.kt`)

`voices.npz` is a ZIP archive where each entry is a `.npy` file (float32, shape `[rows, dims]`).

Voice selection by text length:
```kotlin
val rowIdx = minOf(text.length, numRows - 1)
val styleVector = voiceMatrix.data.copyOfRange(rowIdx * dimSize, (rowIdx + 1) * dimSize)
```

This mirrors the Python indexing: longer text selects a higher-index row, giving different prosodic styles. Voice IDs map to NPZ entry names (e.g. `expr-voice-3-m` for Bruno).

**Speed adjustment:**
```kotlin
val adjustedSpeed = speed * (speedPriors[resolvedVoice] ?: 1.0f)
```

Each voice has a per-voice speed prior from `config.json` (e.g. 0.8–0.9) that scales the user-supplied speed.

### 7. AudioTrack Playback (`AudioPlayer.kt`)

- Format: `AudioFormat.ENCODING_PCM_FLOAT`
- Sample rate: 24000 Hz
- Channel: `CHANNEL_OUT_MONO`
- Mode: `MODE_STATIC` for full synthesis, plays after complete generation

### 8. Asset Extraction (`AssetExtractor.kt`)

On first launch, all files from `assets/models/nano/` are copied to `context.filesDir/models/nano/`.
eSpeak-NG data: `assets/models/nano/espeak-ng-data/` → `context.filesDir/espeak-ng-data/`.

ONNX Runtime requires a file-system path (not an InputStream), so this extraction step is mandatory.

The extraction is skipped if the target file already exists (size > 0), keeping re-launch fast.

---

## Build System

- **AGP**: 8.2.2
- **Kotlin**: 1.9.22
- **NDK**: resolves from local.properties or `ANDROID_NDK_HOME`
- **CMake**: 3.22.1+
- **ONNX Runtime**: `com.microsoft.onnxruntime:onnxruntime-android:1.20.0`
- **Serialization**: `kotlinx-serialization-json:1.6.3` (Kotlin 1.9 compatible; 1.7.x requires Kotlin 2.0)

### CMake configuration

`app/src/main/cpp/CMakeLists.txt` links `espeak_jni` against `ttsespeak` (IMPORTED SHARED) and `log`:

```cmake
add_library(ttsespeak SHARED IMPORTED)
set_target_properties(ttsespeak PROPERTIES
    IMPORTED_LOCATION "${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libttsespeak.so"
)
target_link_libraries(espeak_jni ttsespeak ${log-lib})
```

`${CMAKE_SOURCE_DIR}` = `app/src/main/cpp`, so `../jniLibs/` = `app/src/main/jniLibs/`.

---

## Known Issues & Debugging

### espeak_Initialize fails

If logcat shows `espeak_Initialize failed: returned -1`:

1. Confirm the espeak-ng-data directory was extracted: `adb shell ls /data/data/com.kittenml.tts/files/espeak-ng-data/`
2. Confirm required files exist: `phontab`, `phondata`, `phonindex`, `intonations`, `en_dict`, `lang/gmw/en`
3. The path passed to `espeak_Initialize` must be the **parent** of `espeak-ng-data/`

### Voice not found

If `espeak_SetVoiceByName("en-us")` fails, it falls back to `"en"`. Ensure `lang/gmw/en-US` and `lang/gmw/en` exist in the extracted data.

### ONNX inference mismatch

If phonemes are produced but audio sounds wrong:
- Check `inputNames` in logcat — the model input order matters
- The `style` dimension D must match the NPZ voice matrix column count
- Verify `speed_priors` values in `config.json` are applied correctly

### UnsatisfiedLinkError

If `dlopen failed: library "libttsespeak.so" not found`:
- The SONAME embedded in the ELF is `libttsespeak.so` — do **not** rename the file
- `System.loadLibrary("ttsespeak")` must come before `System.loadLibrary("espeak_jni")`

---

## Refreshing Assets

### Re-download model

```bash
cd android/
./setup_models.sh
```

Downloads `config.json` from HuggingFace first, then fetches the model and voices files listed in it.

### Re-extract eSpeak-NG

```bash
cd android/
./extract_espeak.sh /path/to/espeak-1.52.0-signed.apk
```

Downloads APK from: https://f-droid.org/packages/com.reecedunn.espeak/

Extracts:
- `libttsespeak.so` → `app/src/main/jniLibs/{abi}/`
- `espeak-ng-data/` (English only, ~4 MB) → `app/src/main/assets/models/nano/espeak-ng-data/`
