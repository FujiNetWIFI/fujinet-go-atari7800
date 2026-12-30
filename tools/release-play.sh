#!/usr/bin/env bash
# Build the signed release: the APK for GitHub and the bundle for Google Play.
set -euo pipefail
cd "$(dirname "$0")/.."
roms="${A7800_ROMS:?set A7800_ROMS to a directory with the 7800 BIOS images (or a7800.zip) and commercial cartridges, to look for in the packages}"
[[ -f keystore.properties ]] || { echo "keystore.properties missing (see docs/play-checklist.md)" >&2; exit 1; }
tools/build.sh :app:testDebugUnitTest :app:assembleRelease :app:bundleRelease
apk=app/build/outputs/apk/release/app-release.apk
aab=app/build/outputs/bundle/release/app-release.aab
for f in "$apk" "$aab"; do
    [[ -f "$f" ]] || { echo "not built: $f" >&2; exit 1; }
    if unzip -Z1 "$f" | grep -iE '\.(rom|a78|u7|7z)$|highscre|keystore'; then
        echo "should not ship in $f" >&2; exit 1
    fi
    python3 tools/no_embedded_roms.py "$f" "$roms"
done
keytool -printcert -jarfile "$aab" | head -5
echo "GitHub: $apk"
echo "Play:   $aab"
