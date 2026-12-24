#!/usr/bin/env bash
# Checks the native libraries of a built Play App Bundle against two Google Play rules:
# every 32-bit library ships with its 64-bit version, and 64-bit libraries support 16 KB pages.
# https://developer.android.com/google/play/requirements/64-bit
# https://developer.android.com/guide/practices/page-sizes
set -euo pipefail

bundle="${1:-app/build/outputs/bundle/release/app-release.aab}"
if [[ ! -f "$bundle" ]]; then
  printf 'RELEASE-BUNDLE: %s not found, run ./gradlew bundleRelease first\n' "$bundle" >&2
  exit 1
fi

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
unzip -q "$bundle" -d "$work"

errors=0
report() {
  printf 'RELEASE-BUNDLE: %s\n' "$*" >&2
  errors=1
}

count=0
while IFS= read -r lib; do
  count=$((count + 1))
  name="${lib#"$work"/}"
  case "$lib" in
    */lib/armeabi-v7a/*) twin="${lib/\/armeabi-v7a\//\/arm64-v8a\/}" ;;
    */lib/x86/*) twin="${lib/\/x86\//\/x86_64\/}" ;;
    *)
      # 64-bit: every LOAD segment must be aligned to at least 16 KB (0x4000).
      alignments="$(readelf -lW "$lib" | awk '$1 == "LOAD" { print $NF }' | sort -u)"
      [[ -n "$alignments" ]] || report "$name has no readable LOAD segment"
      for alignment in $alignments; do
        (( alignment >= 0x4000 )) || report "$name is aligned to $alignment, not 16 KB"
      done
      continue
      ;;
  esac
  [[ -f "$twin" ]] || report "$name has no 64-bit version"
done < <(find "$work" -path '*/lib/*' -name '*.so' | sort)

(( errors == 0 )) || exit 1
printf 'RELEASE-BUNDLE: %d native libraries passed\n' "$count"
