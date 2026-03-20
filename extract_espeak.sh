#!/bin/bash
# extract_espeak.sh - Extract eSpeak-NG .so and data files from APK
#
# Usage: ./extract_espeak.sh /path/to/espeak-1.52.0-signed.apk
#
# Extracts:
#   - libttsespeak.so → app/jniLibs/{abi}/libespeak-ng.so  (renamed)
#   - espeak-ng-data/ → app/src/main/assets/models/nano/espeak-ng-data/

set -e

if [ -z "$1" ]; then
    echo "Usage: $0 /path/to/espeak.apk"
    echo ""
    echo "Download eSpeak for Android APK from:"
    echo "  https://f-droid.org/packages/com.reecedunn.espeak/"
    echo "  or https://github.com/espeak-ng/espeak-ng/releases"
    exit 1
fi

APK_PATH="$1"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP_DIR=$(mktemp -d)
trap 'rm -rf "$TMP_DIR"' EXIT

echo "Extracting APK: $APK_PATH"
unzip -q "$APK_PATH" -d "$TMP_DIR"

# ── 1. Extract .so files ─────────────────────────────────────────────
# APK ships as libttsespeak.so; we rename it to libespeak-ng.so
echo ""
echo "Extracting native libraries..."
for ABI in arm64-v8a armeabi-v7a x86_64 x86; do
    SO_SRC="$TMP_DIR/lib/$ABI/libttsespeak.so"
    if [ -f "$SO_SRC" ]; then
        DEST_DIR="$SCRIPT_DIR/app/src/main/jniLibs/$ABI"
        mkdir -p "$DEST_DIR"
        # Keep original filename: libttsespeak.so (SONAME must match at runtime)
        cp "$SO_SRC" "$DEST_DIR/libttsespeak.so"
        SIZE=$(du -k "$DEST_DIR/libttsespeak.so" | cut -f1)
        echo "  ✓ $ABI/libttsespeak.so (${SIZE} KB)"
    fi
done

# ── 2. Extract espeak-ng-data from nested res/t8.zip ─────────────────
echo ""
echo "Extracting espeak-ng-data (from res/t8.zip)..."
T8_ZIP="$TMP_DIR/res/t8.zip"

if [ ! -f "$T8_ZIP" ]; then
    echo "  ERROR: res/t8.zip not found in APK. Unexpected APK structure."
    exit 1
fi

DEST_DATA="$SCRIPT_DIR/app/src/main/assets/models/nano/espeak-ng-data"
mkdir -p "$DEST_DATA"

# Extract only English-relevant files to keep APK size small (~4MB vs ~9MB full)
# Core phoneme tables (required for all languages)
CORE_FILES=(
    "espeak-ng-data/phondata"
    "espeak-ng-data/phondata-manifest"
    "espeak-ng-data/phonindex"
    "espeak-ng-data/phontab"
    "espeak-ng-data/intonations"
    "espeak-ng-data/en_dict"
)

echo "  Extracting core phoneme tables..."
for item in "${CORE_FILES[@]}"; do
    unzip -q "$T8_ZIP" "$item" -d "$TMP_DIR/t8" 2>/dev/null || true
    if [ -f "$TMP_DIR/t8/$item" ]; then
        dest="$DEST_DATA/$(basename "$item")"
        cp "$TMP_DIR/t8/$item" "$dest"
        SIZE=$(du -k "$dest" | cut -f1)
        echo "    ✓ $(basename "$item") (${SIZE} KB)"
    else
        echo "    ✗ WARNING: $item not found"
    fi
done

# English language definitions (under lang/gmw/ in this APK version)
echo "  Extracting English language definitions..."
mkdir -p "$DEST_DATA/lang/gmw"
EN_LANGS=(
    "espeak-ng-data/lang/gmw/en"
    "espeak-ng-data/lang/gmw/en-US"
    "espeak-ng-data/lang/gmw/en-GB-scotland"
    "espeak-ng-data/lang/gmw/en-029"
)
for item in "${EN_LANGS[@]}"; do
    unzip -q "$T8_ZIP" "$item" -d "$TMP_DIR/t8" 2>/dev/null || true
    fname=$(basename "$item")
    if [ -f "$TMP_DIR/t8/$item" ]; then
        cp "$TMP_DIR/t8/$item" "$DEST_DATA/lang/gmw/$fname"
        echo "    ✓ lang/gmw/$fname"
    fi
done

# Variant voices (optional, used for voice selection)
echo "  Extracting variant voices..."
mkdir -p "$DEST_DATA/voices/!v"
unzip -q "$T8_ZIP" "espeak-ng-data/voices/!v/*" -d "$TMP_DIR/t8" 2>/dev/null || true
if [ -d "$TMP_DIR/t8/espeak-ng-data/voices/!v" ]; then
    cp -r "$TMP_DIR/t8/espeak-ng-data/voices/!v/." "$DEST_DATA/voices/!v/"
    COUNT=$(ls "$DEST_DATA/voices/!v" | wc -l)
    echo "    ✓ $COUNT variant voice files"
fi

# ── 3. Summary ────────────────────────────────────────────────────────
echo ""
echo "=== Extraction Summary ==="
echo ""
echo "JNI libraries:"
for ABI in arm64-v8a armeabi-v7a x86_64 x86; do
    SO="$SCRIPT_DIR/app/src/main/jniLibs/$ABI/libttsespeak.so"
    [ -f "$SO" ] && echo "  ✓ src/main/jniLibs/$ABI/libttsespeak.so" || echo "  ✗ src/main/jniLibs/$ABI/ (missing)"
done

echo ""
echo "eSpeak-NG data: $DEST_DATA"
TOTAL=$(du -sh "$DEST_DATA" 2>/dev/null | cut -f1)
echo "  Total size: $TOTAL"
echo ""
echo "Extraction complete!"
echo "Next: run setup_models.sh (if not done), then ./gradlew assembleDebug"
