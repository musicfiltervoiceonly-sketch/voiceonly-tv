# Music Filter («فلتر الموسيقى», `org.voiceonly.tv`)

Free, open-source (MIT) real-time on-device music-removal app for **Android TV & Google TV** (Android 10–16, API 29+). Keeps spoken voices and singing while stripping background instrumental music — 100% locally on the TV with zero cloud audio, zero accounts, and zero analytics.

## How it works
- Captures media audio locally via Android's standard `AudioPlaybackCapture` API (audio only, zero screen recording, never opens the TV microphone; strictly respects DRM `ALLOW_CAPTURE_BY_NONE`).
- Runs a compact streaming GTCRN neural model (`assets/gtcrn_k1.onnx` Low-Latency `K=1` or `assets/gtcrn_simple.onnx` Lite `K=4`, both `clean_v5_75k` `16 ch, la=2`) on-device via ONNX Runtime + XNNPACK (1 thread, no busy-spinning, automatic plain-CPU fallback) selected automatically by a 100% silent hardware `SelfCheck`.
- Connects locally via **Route A** (`127.0.0.1:5555`) or **Route B** (Android 11–16 Wireless Debugging with pure-Java TLS 1.3 + Ed25519 SPAKE2 Phone QR Pairing on temporary `:47815`), links over `127.0.0.1:47812` (mutual HMAC-SHA256) to its local `Quiet` helper (`app_process` from this APK) to attenuate original media sessions by `-60 dB` only while clean voice output is confirmed, and reports read-only lip-sync delay (`on <ms>` / `off`) on `127.0.0.1:47816`.
- Includes 20-language localization (built-in `en`/`ar` + 18 on-demand JSON packs in `assets/lang/`, first-run TV locale detection + user-saved language wheel), an optional off-by-default **Low-RAM Guard** (`assets/lowram.sh`), strictly user-triggered HTTPS + SHA-256 **Check for Updates** (`Updater`), a **Privacy, Terms & Open-Source Licenses** screen (`CreditsActivity`), and one-click **Uninstall Safely**.

## Build
```bash
share/build.sh newkey   # once (creates ~/.config/voiceonly/signing.properties outside the repo)
share/build.sh          # runs public-safety audit and builds share/voiceonly.apk
share/pack_usb.sh       # packages dist/MusicFilter-TV-v2.3.1-USB-Kit/ with manuals & SHA256SUMS.txt
TV=<ip>:5555 share/build.sh install
```
