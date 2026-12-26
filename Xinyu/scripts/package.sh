#!/usr/bin/env bash
set -euo pipefail
# Inputs are public SDK/NDK build products. The key and password stay outside the repository.
: "${SDKJAR:?}" "${BT:?}" "${OUT:?}" "${NATIVE:?}" "${ORTDIR:?}" "${DEX:?}" "${KEYFILE:?}" "${PASSFILE:?}"
BASE="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$BASE/app/src/main"
ABI="${ABI:-arm64-v8a}"
MODEL="${MODEL:-}"
STRIP=${STRIP:-"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"}
mkdir -p "$OUT"
DIR="$(mktemp -d "$OUT/pack.XXXXXX")"
trap 'rm -rf "$DIR"' EXIT
"$BT/aapt2" compile --dir "$SRC/res" -o "$DIR/res.zip"
"$BT/aapt2" link -I "$SDKJAR" --manifest "$SRC/AndroidManifest.xml" -A "$SRC/assets" -o "$DIR/base.apk" "$DIR/res.zip"
"$STRIP" --strip-unneeded -o "$DIR/libxinyu.so" "$NATIVE"
python3 - "$DIR" "$ABI" "$ORTDIR" "$DEX" "$MODEL" <<'PY'
import os,sys,zipfile,hashlib
from pathlib import Path
d,abi,ort,dex,model=sys.argv[1:]
with zipfile.ZipFile(Path(d)/"base.apk","a",compression=zipfile.ZIP_DEFLATED,compresslevel=3) as z:
    z.write(dex,"classes.dex")
    for path in [Path(d)/"libxinyu.so",Path(ort)/"jni"/abi/"libonnxruntime.so",Path(ort)/"jni"/abi/"libonnxruntime4j_jni.so"]:
        z.write(path,'lib/'+abi+'/'+path.name)
    if model:
        h=hashlib.sha256()
        with open(model,'rb') as f:
            for b in iter(lambda:f.read(1024*1024),b''): h.update(b)
        assert h.hexdigest()=='ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a'
        z.write(model,'assets/starter.gguf',compress_type=zipfile.ZIP_STORED)
PY
"$BT/zipalign" -P 16 -f 4 "$DIR/base.apk" "$DIR/aligned.apk"
rm "$DIR/base.apk"
APK="$OUT/Xinyu-$ABI.apk"
"$BT/apksigner" sign --v4-signing-enabled false --ks "$KEYFILE" --ks-key-alias xinyu --ks-pass "file:$PASSFILE" --out "$APK" "$DIR/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$APK"
"$BT/zipalign" -c -P 16 4 "$APK"
"$BT/aapt" dump permissions "$APK" | tee "$OUT/permissions.log"
if grep -qi 'uses-permission:' "$OUT/permissions.log"; then echo 'Unexpected permission';exit 1;fi
sha256sum "$APK"
