#!/bin/bash
# setup_models.sh - Download KittenTTS nano model and prepare Android assets
#
# Run this script once before building the APK.
# Requires: python3, pip, huggingface_hub

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ASSETS_DIR="$SCRIPT_DIR/app/src/main/assets/models/nano"

echo "=== KittenTTS Android - Model Setup ==="
echo ""

# Check dependencies
if ! command -v python3 &> /dev/null; then
    echo "ERROR: python3 not found. Please install Python 3."
    exit 1
fi

# Download model files from HuggingFace
echo "Downloading model files from HuggingFace Hub..."
ASSETS_DIR="$ASSETS_DIR" python3 - <<'EOF'
from huggingface_hub import hf_hub_download
import os, shutil, json

model_repo = "KittenML/kitten-tts-nano-0.8"
assets_dir = os.environ.get("ASSETS_DIR", "app/src/main/assets/models/nano")
os.makedirs(assets_dir, exist_ok=True)

# Step 1: download config.json first to discover actual filenames
print(f"  Downloading config.json...")
config_path = hf_hub_download(repo_id=model_repo, filename="config.json")
dest = os.path.join(assets_dir, "config.json")
shutil.copy2(config_path, dest)
print(f"  -> {dest} ({os.path.getsize(dest)} bytes)")

with open(config_path) as f:
    config = json.load(f)

model_file  = config["model_file"]   # e.g. "model.onnx" or "kitten_tts_nano.onnx"
voices_file = config["voices"]       # e.g. "voices.npz"

# Step 2: download the actual model and voices files
for filename in [model_file, voices_file]:
    print(f"  Downloading {filename}...")
    path = hf_hub_download(repo_id=model_repo, filename=filename)
    dest = os.path.join(assets_dir, filename)
    shutil.copy2(path, dest)
    print(f"  -> {dest} ({os.path.getsize(dest) // 1024} KB)")

print("Model files downloaded successfully!")
EOF

echo ""
echo "=== eSpeak-NG Setup ==="
echo ""
echo "To add eSpeak-NG support, you need to:"
echo ""
echo "Option A: Extract from eSpeak NG APK (recommended for quick setup)"
echo "  1. Download eSpeak for Android APK from:"
echo "     https://github.com/espeak-ng/espeak-ng/releases"
echo "     or F-Droid: https://f-droid.org/packages/com.reecedunn.espeak/"
echo "  2. Run: ./extract_espeak.sh /path/to/espeak.apk"
echo ""
echo "Option B: Cross-compile eSpeak-NG from source"
echo "  See: https://github.com/espeak-ng/espeak-ng/blob/master/docs/building.md"
echo "  Use the Android NDK toolchain"
echo ""
echo "Option C: Use espeak-ng Android library (check GitHub releases)"
echo "  Copy libespeak-ng.so to:"
echo "    app/jniLibs/arm64-v8a/"
echo "    app/jniLibs/armeabi-v7a/"
echo ""

# Check if espeak data exists
ESPEAK_DATA="$ASSETS_DIR/espeak-ng-data"
if [ -d "$ESPEAK_DATA" ]; then
    echo "✓ eSpeak-NG data found at: $ESPEAK_DATA"
else
    echo "✗ eSpeak-NG data NOT found at: $ESPEAK_DATA"
    echo "  Extract en_dict, phondata, phonindex, phontab, intonations"
    echo "  from the eSpeak-NG APK to that directory."
fi

# Check if .so files exist
JNILIB_ARM64="$SCRIPT_DIR/app/jniLibs/arm64-v8a/libespeak-ng.so"
if [ -f "$JNILIB_ARM64" ]; then
    echo "✓ libespeak-ng.so found (arm64-v8a)"
else
    echo "✗ libespeak-ng.so NOT found at: app/jniLibs/arm64-v8a/"
fi

echo ""
echo "Model setup complete!"
echo "Next: Add eSpeak-NG .so and data files, then run: ./gradlew assembleDebug"
