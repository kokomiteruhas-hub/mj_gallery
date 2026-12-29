#!/usr/bin/env bash
# APK untuk HP arm64 saja (mis. Infinix Zero 5G): R8 + resource shrinking aktif,
# ditandatangani kunci debug sehingga bisa langsung diinstal.
set -euo pipefail
cd "$(dirname "$0")"
./gradlew :app:assembleDev -PmjAbi=arm64-v8a "$@"
find . -path '*outputs/apk/dev/*.apk' -exec ls -lh {} +
