# KittenTTS Android

<img src="icon.png" width="96" />

完全离线的 Android 文字转语音（TTS）应用，基于 [KittenTTS](https://github.com/KittenML/KittenTTS) ONNX 模型和 eSpeak-NG 音素化技术。无需联网——所有模型文件均内置于 APK 中。

## 功能特性

- 8 种富有表现力的声音：Bella、Jasper、Luna、Bruno、Rosie、Hugo、Kiki、Leo
- 可调节语速（0.5x – 2.0x）
- 导出 WAV 文件到下载目录
- APK 约 60 MB（nano 模型，fp32）
- 支持 Android API 26+（Android 8.0）

## 推理架构

```
文本输入
  → TextProcessor      （数字/货币/缩写规范化）
  → TextChunker        （句子分割，每段最多 400 字符）
  → EspeakPhonemizer   （JNI → libttsespeak.so → IPA 音素）
  → TextCleaner        （IPA → Token ID）
  → OnnxInferenceSession（ONNX Runtime，输入：input_ids / style / speed）
  → FloatArray 音频    （24 kHz，已裁剪）
  → AudioTrack 播放 / WAV 导出
```

推理流程与 Python 版 `KittenTTS_1_Onnx` 类完全一致。

## 构建

### 环境要求

- Android Studio Hedgehog 或更高版本 / Android SDK 34
- NDK 25+
- 所有模型文件和原生库已包含在本仓库中

### 构建步骤

```bash
git clone git@github.com:dodola/KittenTTS-Android.git
cd KittenTTS-Android
./gradlew assembleDebug
```

安装：

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## 项目结构

```
app/src/main/
├── assets/models/nano/
│   ├── config.json                  # 模型配置（类型、声音、速度先验）
│   ├── kitten_tts_nano_v0_8.onnx    # 15M 参数 ONNX 模型（~56 MB fp32）
│   ├── voices.npz                   # 声音风格嵌入
│   └── espeak-ng-data/              # eSpeak-NG 音素数据（英语）
├── cpp/
│   ├── CMakeLists.txt
│   ├── espeak_jni.cpp               # JNI 桥接：espeak_Initialize + TextToPhonemes
│   └── include/espeak-ng/           # 最小化 C API 头文件
├── jniLibs/{abi}/
│   └── libttsespeak.so              # 预编译的 Android eSpeak-NG
└── java/com/kittenml/tts/
    ├── MainActivity.kt
    ├── MainViewModel.kt
    ├── tts/
    │   ├── KittenTTSEngine.kt       # 主入口
    │   ├── EspeakPhonemizer.kt      # JNI 接口
    │   ├── OnnxInferenceSession.kt  # ONNX Runtime 封装
    │   ├── TextCleaner.kt           # IPA → Token ID
    │   ├── TextProcessor.kt         # 文本规范化
    │   └── TextChunker.kt           # 句子分割
    ├── audio/
    │   ├── AudioPlayer.kt           # AudioTrack 播放
    │   └── AudioExporter.kt         # WAV 导出
    └── util/
        ├── AssetExtractor.kt        # 首次启动时将 assets 解压到 filesDir
        └── NpzParser.kt             # 纯 Kotlin NPZ/NPY 解析器
```

## 模型

使用来自 Hugging Face 的 `KittenML/kitten-tts-nano-0.8`——15M 参数，fp32。

| 模型  | 参数量 | 大小    | 质量 |
|-------|--------|---------|------|
| nano  | 15M    | ~56 MB  | 良好 |
| micro | 40M    | ~150 MB | 更好 |
| mini  | 80M    | ~300 MB | 最佳 |

如需切换模型，使用不同仓库运行 `setup_models.sh` 并替换 assets 文件。

## 原生库

`libttsespeak.so` 从 [eSpeak for Android](https://f-droid.org/packages/com.reecedunn.espeak/) APK（v1.52.0）中提取。使用 `extract_espeak.sh` 可从新下载的 APK 重新生成。

## 许可证

- KittenTTS 模型权重：参见 [KittenML/kitten-tts-nano-0.8](https://huggingface.co/KittenML/kitten-tts-nano-0.8)
- eSpeak-NG：[GPL v3](https://github.com/espeak-ng/espeak-ng/blob/master/COPYING)
- Android 应用代码：MIT

## 预览

<img src="intro.png" width="360" />
