#!/usr/bin/env bash
# Reproduce the two already-signed APKs without a signing key.
set -euo pipefail
cd "$(dirname "$0")"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p out
cat Xinyu-signed-1.1.tar.xz.01 Xinyu-signed-1.1.tar.xz.02 > "$work/Xinyu-signed-1.1.tar.xz"
echo "4fd5d441c44172d81bd5920f961f6f6e7ecc12e4c5434975bb1f58a6cc344ecf  $work/Xinyu-signed-1.1.tar.xz" | sha256sum -c -
tar -xJf "$work/Xinyu-signed-1.1.tar.xz" -C "$work" Xinyu-1.1-Lite.apk full.before-model full.after-model
model="${1:-}"
if [[ -z "$model" ]]; then
  model="$work/model.gguf"
  curl --fail --location --silent --show-error --retry 3 --max-time 420 \
    'https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/50968a4468ef4233ed78cd7c3de230dd1d61a56b/Qwen3-0.6B-Q4_K_M.gguf?download=true' -o "$model"
fi
echo "ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a  $model" | sha256sum -c -
cat "$work/full.before-model" "$model" "$work/full.after-model" > "$work/Xinyu-1.1.apk"
cp SHA256SUMS "$work/"
(cd "$work" && sha256sum --check SHA256SUMS)
signer="${ANDROID_HOME:?}/build-tools/35.0.0/apksigner"
if [[ ! -x "$signer" ]]; then
  signer="$(find -L "$ANDROID_HOME/build-tools" -name apksigner -type f -print | sort -V | tail -1)"
fi
if [[ ! -x "$signer" ]]; then echo 'No Android SDK apksigner installed' >&2; exit 1; fi
echo "Verifying with $signer"
fingerprint=17ea10076ace416788563f838fbc564de8a0cbab7a4531dceaae8f5f4892b812
for file in Xinyu-1.1.apk Xinyu-1.1-Lite.apk; do
  echo "Checking $file"
  "$signer" verify --print-certs --verbose "$work/$file" | tee "$work/cert.txt"
  # Different build tools label the same signer differently. Compare the fingerprint itself.
  if ! tr -d ': ' < "$work/cert.txt" | grep -iF "$fingerprint"; then
    echo 'Unexpected Android signing certificate digest' >&2; exit 1
  fi
  mv "$work/$file" out/
done
