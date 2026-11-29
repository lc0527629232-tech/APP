#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mkdir -p external

SMOL_DIR="external/SmolChat-Android"
WHISPER_DIR="external/whisper.cpp"

if [ ! -d "$SMOL_DIR/.git" ]; then
  git clone https://github.com/shubham0204/SmolChat-Android.git "$SMOL_DIR"
fi
git -C "$SMOL_DIR" fetch --depth=1 origin af1ad0a686a4fea8bd4d0f7bc05995a11c219fd3
git -C "$SMOL_DIR" checkout --detach af1ad0a686a4fea8bd4d0f7bc05995a11c219fd3
git -C "$SMOL_DIR" submodule update --init --recursive

if [ ! -d "$WHISPER_DIR/.git" ]; then
  git clone https://github.com/ggml-org/whisper.cpp.git "$WHISPER_DIR"
fi
git -C "$WHISPER_DIR" fetch --depth=1 origin 79b11911d9d38c4be2fc7dc8b4efeff3324c090f
git -C "$WHISPER_DIR" checkout --detach 79b11911d9d38c4be2fc7dc8b4efeff3324c090f

# The upstream Android JNI demo defaults to English. This app is for Hebrew speech,
# so force Whisper's decoding language to Hebrew before compiling the native library.
python3 - <<'PY'
from pathlib import Path

jni = Path("external/whisper.cpp/examples/whisper.android/lib/src/main/jni/whisper/jni.c")
text = jni.read_text(encoding="utf-8")
old = 'params.language = "en";'
new = 'params.language = "he";'
if new not in text:
    if old not in text:
        raise SystemExit("Could not find the Whisper language setting to patch")
    text = text.replace(old, new, 1)
    jni.write_text(text, encoding="utf-8")

gradle_file = Path("external/whisper.cpp/examples/whisper.android/lib/build.gradle")
gradle_text = gradle_file.read_text(encoding="utf-8")
dep = "implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.1'"
if dep not in gradle_text:
    gradle_text = gradle_text.replace(
        "dependencies {",
        "dependencies {\n    " + dep,
        1
    )
    gradle_file.write_text(gradle_text, encoding="utf-8")
PY

echo "Native offline engines are ready."
