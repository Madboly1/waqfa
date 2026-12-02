#!/bin/sh
# Writes version.json for a release APK: version, apk url and the APK's SHA-256, computed here so nobody types a hash by hand.
# Usage: scripts/make-version-json.sh path/to/app-release.apk https://url/of/the/published/apk [out.json]
# It only writes a local file. Publishing it to the update channel is a separate, deliberate step.
set -e
APK="$1"; URL="$2"; OUT="${3:-version.json}"
[ -f "$APK" ] && [ -n "$URL" ] || { echo "usage: $0 app.apk https://apk-url [out.json]" >&2; exit 1; }
case "$URL" in https://*) ;; *) echo "apk url must be https" >&2; exit 1;; esac
AAPT=$(ls -d "${ANDROID_HOME:-$HOME/waqfa/sdk}"/build-tools/*/ | tail -1)aapt2
BADGE=$("$AAPT" dump badging "$APK" | head -1)
CODE=$(echo "$BADGE" | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p")
NAME=$(echo "$BADGE" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
SUM=$(sha256sum "$APK" | cut -d' ' -f1)
[ -n "$CODE" ] && [ -n "$NAME" ] || { echo "could not read version from apk" >&2; exit 1; }
printf '{"versionCode":%s,"versionName":"%s","apkUrl":"%s","apkSha256":"%s"}\n' "$CODE" "$NAME" "$URL" "$SUM" > "$OUT"
echo "wrote $OUT (code $CODE, $NAME, sha256 $SUM)"
