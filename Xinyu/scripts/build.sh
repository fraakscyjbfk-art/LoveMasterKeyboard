#!/usr/bin/env bash
# Run from a Linux host with JDK 17, Android SDK Platform 35, Build Tools 35.0.0, NDK r28c, CMake and Ninja.
set -euo pipefail
umask 077
BASE="$(cd "$(dirname "$0")/.." && pwd)"
cd "$BASE"
export ABI=arm64-v8a
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/28.2.13676358}"
export SDKJAR="$ANDROID_HOME/platforms/android-35/android.jar"
export BT="$ANDROID_HOME/build-tools/35.0.0"
export OUT="$BASE/out"
KIT="${KIT:-$BASE/.build}"
export ORTDIR="$KIT/ort"
export NATIVE="$KIT/n_$ABI/libxinyu.so"
export DEX="$KIT/dx/classes.dex"
mkdir -p "$KIT/dx" "$ORTDIR" "$OUT"
fetch(){
  local url="$1" filename="$2" expected="$3"
  if [ ! -e "$filename" ]; then
    curl --retry 3 --retry-delay 3 -fsSL "$url" -o "$filename.partial"
    mv "$filename.partial" "$filename"
  fi
  echo "$expected  $filename" | sha256sum -c -
}
if [ ! -f "$KIT/gradle-8.9/lib/kotlin-stdlib-1.9.23.jar" ]; then
  fetch https://services.gradle.org/distributions/gradle-8.9-bin.zip "$KIT/gradle.zip" d725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab
  unzip -qo "$KIT/gradle.zip" -d "$KIT"
fi
fetch https://codeload.github.com/ggml-org/llama.cpp/tar.gz/refs/tags/b5400 "$KIT/llama.tar.gz" 074f0a0a2a30d614c24dea746f4176122009d0ddb9e146727287d3b6a57d5514
if [ ! -d "$KIT/llama.cpp-b5400" ]; then tar xzf "$KIT/llama.tar.gz" -C "$KIT";fi
fetch https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar "$KIT/ort.aar" 04a4617a9c797cf49225595e45b5546081cb34c86ac817581141577d3b7dbfe2
unzip -qo "$KIT/ort.aar" 'classes.jar' 'jni/arm64-v8a/*' -d "$ORTDIR"
export MODEL=""
if [ "${BUNDLE_MODEL:-yes}" = yes ]; then
  export MODEL="$KIT/model.gguf"
  fetch 'https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/50968a4468ef4233ed78cd7c3de230dd1d61a56b/Qwen3-0.6B-Q4_K_M.gguf?download=true' "$MODEL" ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a
fi
S="$BASE/app/src/main"
cmake -G Ninja -S "$S/cpp" -B "$KIT/n_$ABI" -DCMAKE_BUILD_TYPE=Release   -DLLAMA_DIR="$KIT/llama.cpp-b5400" -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake"   -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-33 -DANDROID_STL=c++_static
cmake --build "$KIT/n_$ABI" --target xinyu --parallel "${JOBS:-3}"
G="$KIT/gradle-8.9/lib"
STD="$G/kotlin-stdlib-1.9.23.jar"
java -Xmx1500m -cp "$G/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler   -jvm-target 17 -no-stdlib -no-reflect -cp "$STD:$SDKJAR:$ORTDIR/classes.jar"   -d "$KIT/dx/app.jar" "$S"/java/cn/xinyu/ime/*.kt
"$BT/d8" --release --min-api 33 --lib "$SDKJAR" --output "$KIT/dx" "$KIT/dx/app.jar" "$STD" "$ORTDIR/classes.jar"
export KEYFILE="${KEYFILE:-$KIT/testing.jks}" PASSFILE="${PASSFILE:-$KIT/ks.pass}"
if [ ! -f "$KEYFILE" ]; then
  python3 -c 'import secrets; print(secrets.token_hex(28))' > "$PASSFILE"
  keytool -genkeypair -keystore "$KEYFILE" -storetype PKCS12 -storepass:file "$PASSFILE"     -alias xinyu -keyalg RSA -keysize 3072 -validity 7300 -dname "CN=Xinyu Local Test,O=Independent Android Build"
fi
bash "$BASE/scripts/package.sh"
