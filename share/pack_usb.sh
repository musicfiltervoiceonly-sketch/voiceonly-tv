#!/bin/bash
# Packages the v2.1 bilingual USB flash-drive release kit for Voice Only (org.voiceonly.tv),
# including print/WhatsApp-ready Arabic & English PDF manuals and SHA-256 checksums.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="v2.1"
KIT_NAME="VoiceOnly-TV-${VERSION}-USB-Kit"
OUT="$ROOT/dist/$KIT_NAME"
ZIP_OUT="$ROOT/dist/${KIT_NAME}.zip"

"$ROOT/share/build.sh"

rm -rf "$ROOT/dist/usb" "$OUT" "$ZIP_OUT"
mkdir -p "$OUT"
cp "$ROOT/share/voiceonly.apk" "$OUT/VoiceOnly-TV-${VERSION}.apk"
cp "$ROOT/docs/usb-manual/MANUAL-AR.html" "$OUT/MANUAL-AR.html"
cp "$ROOT/docs/usb-manual/MANUAL-EN.html" "$OUT/MANUAL-EN.html"
cp "$ROOT/docs/usb-manual/README.txt" "$OUT/README-START-HERE.txt"

file_url() {
    python3 -c 'import pathlib, sys; print(pathlib.Path(sys.argv[1]).resolve().as_uri())' "$1"
}

render_pdf() {
    local src_html="$1" out_pdf="$2" err_log
    err_log="$(mktemp)"
    if ! "$BROWSER" --headless=new --disable-gpu --no-pdf-header-footer --print-to-pdf-no-header \
        --print-to-pdf="$out_pdf" "$(file_url "$src_html")" 2>"$err_log"; then
        echo "ERROR: PDF generation failed for $src_html" >&2
        cat "$err_log" >&2
        rm -f "$err_log"
        exit 1
    fi
    rm -f "$err_log"
}

BROWSER=""
for b in brave-browser google-chrome chromium chromium-browser; do
    if command -v "$b" >/dev/null 2>&1; then BROWSER="$b"; break; fi
done
if [ -n "$BROWSER" ]; then
    render_pdf "$ROOT/docs/usb-manual/MANUAL-AR.html" "$OUT/MANUAL-AR.pdf"
    render_pdf "$ROOT/docs/usb-manual/MANUAL-EN.html" "$OUT/MANUAL-EN.pdf"
else
    echo "WARN: no Chromium/Brave browser found; skipping PDF manual generation." >&2
fi

(cd "$OUT" && sha256sum "VoiceOnly-TV-${VERSION}.apk" > SHA256SUMS.txt)
(cd "$ROOT/dist" && zip -q -r "${KIT_NAME}.zip" "$KIT_NAME")

echo ""
echo "Kit ready:"
echo "  Dir: $OUT"
echo "  Zip: $ZIP_OUT"
ls -lh "$OUT" "$ZIP_OUT"
echo ""
echo "SHA-256 checksums:"
sha256sum "$OUT/VoiceOnly-TV-${VERSION}.apk" "$ZIP_OUT"
