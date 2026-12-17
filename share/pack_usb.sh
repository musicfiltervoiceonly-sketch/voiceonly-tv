#!/bin/bash
# Packages the v2.0 bilingual USB flash-drive release kit for Voice Only (org.voiceonly.tv),
# including print/WhatsApp-ready Arabic & English PDF manuals and SHA-256 checksums.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="v2.0"
KIT_NAME="VoiceOnly-TV-${VERSION}-USB-Kit"
OUT="$ROOT/dist/$KIT_NAME"

"$ROOT/share/build.sh"

rm -rf "$ROOT/dist/usb" "$OUT"
mkdir -p "$OUT"
cp "$ROOT/share/voiceonly.apk" "$OUT/VoiceOnly-TV-${VERSION}.apk"
cp "$ROOT/docs/usb-manual/MANUAL-AR.html" "$OUT/MANUAL-AR.html"
cp "$ROOT/docs/usb-manual/MANUAL-EN.html" "$OUT/MANUAL-EN.html"
cp "$ROOT/docs/usb-manual/README.txt" "$OUT/README-START-HERE.txt"

BROWSER=""
for b in brave-browser google-chrome chromium chromium-browser; do
    if command -v "$b" >/dev/null 2>&1; then BROWSER="$b"; break; fi
done
if [ -n "$BROWSER" ]; then
    "$BROWSER" --headless=new --disable-gpu --no-pdf-header-footer --print-to-pdf-no-header \
        --print-to-pdf="$OUT/MANUAL-AR.pdf" "file://$ROOT/docs/usb-manual/MANUAL-AR.html" 2>/dev/null
    "$BROWSER" --headless=new --disable-gpu --no-pdf-header-footer --print-to-pdf-no-header \
        --print-to-pdf="$OUT/MANUAL-EN.pdf" "file://$ROOT/docs/usb-manual/MANUAL-EN.html" 2>/dev/null
else
    echo "WARN: no Chromium/Brave browser found; skipping PDF manual generation." >&2
fi

(cd "$OUT" && sha256sum "VoiceOnly-TV-${VERSION}.apk" > SHA256SUMS.txt)

echo ""
echo "Kit ready: $OUT"
ls -lh "$OUT"
