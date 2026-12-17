# Music Filter («فلتر الموسيقى», `org.voiceonly.tv`)

**Keep voices. Remove background music — live on your Android TV & Google TV.**  
**احتفظ بالأصوات وأزِل الموسيقى الخلفية — مباشرةً على تلفزيون Android TV وGoogle TV.**

100% free, open-source (**MIT**), and on-device. Zero cloud audio, zero accounts, zero analytics, and a 100% clean-licensed neural model documented in `DATA.md`.

---

## Highlights (v2.1)

- **Real-time on-device neural filtering:** Runs a compact streaming GTCRN model (`clean_v5_75k`, `16 ch`, `2`-frame look-ahead) locally via ONNX Runtime + XNNPACK (1 thread, no busy-spinning).
- **Automatic TV speed detection (`SelfCheck`):** On first launch, silently probes Android API (`>= 29`), `DynamicsProcessing` HAL support, and CPU latency in ~5 seconds — automatically picking **Low-Latency (`K=1`)** on fast TVs, **Lite (`K=4`)** on slower TVs, or failing safe on underpowered hardware.
- **Works on Android TV 10–16 (Route A & Route B):**
  - **Route A (Android TV 10–12):** One-time local ADB (`127.0.0.1:5555`).
  - **Route B (Android TV 11–16 / Google TV 14+):** Built-in pure-Java TLS 1.3 + Ed25519 SPAKE2 Wireless Debugging with **Phone QR Pairing** and unattended reboot recovery (`WRITE_SECURE_SETTINGS`).
- **One-click SHA-256 manual updater:** Zero background network pings — checks `latest.json` only when you press *Check for Updates* and verifies SHA-256 strictly before launching Android's installer.
- **Bilingual Arabic (RTL) + English (LTR):** 3-window Espresso & Forged Gold editorial TV dashboard (`Home` · `Set Up` · `Tools`) with looping language wheel, built-in Privacy & Open-Source Licenses screen (`CreditsActivity`), opt-in Low-RAM Guard, 16 KB page-size alignment, and one-click **Uninstall Safely**.
- **Fail-safe & DRM-respecting:** Original TV audio returns immediately if anything stops; DRM-protected apps (`ALLOW_CAPTURE_BY_NONE`, e.g., Netflix, Disney+, Shahid) are never bypassed.

---

## Repository Contents

| Path | Description |
|---|---|
| `share/` | Android TV / Google TV app source (`org.voiceonly.tv`), ONNX models (`gtcrn_k1.onnx`, `gtcrn_simple.onnx`), `build.sh`, and `pack_usb.sh` |
| `website/` | 20-language static website (silent visual signal diagram, TV compatibility checker, Route A/B install guides, `/privacy`, `/licenses`, `/latest.json`) |
| `docs/tv-compatibility-matrix.md` | Smart TV, OS, and streaming box compatibility matrix (Tiers 1–4 + HDMI box workarounds) |
| `docs/usb-manual/` | Print-ready bilingual Arabic & English FAT32 USB installation manuals |
| `DATA.md` | Complete clean-licensed AI training dataset provenance, SHA-256 checksums, and attributions |
| `PRIVACY.md` | Plain-language Arabic & English privacy guarantee and full permission/port/ADB disclosure |
| `SECURITY.md` | Security architecture, release signing certificate fingerprint, and vulnerability reporting |
| `THIRD_PARTY_NOTICES.md` | Full MIT, BSD-3-Clause (XNNPACK), Apache 2.0, and CC BY 4.0 notices and copyright texts |
| `LICENSE` | MIT License |

---

## Verify Official Releases

Official release APKs are signed with `org.voiceonly.tv` certificate SHA-256:
```
3F:CF:42:6F:CB:DC:8E:29:5D:E7:9C:78:6E:2E:9B:B7:9A:31:63:C5:9D:70:05:CA:B5:3B:4B:E1:C9:3A:73:0B
```

## Building from Source

Requires Android SDK (`build-tools;36.0.0`, `platforms;android-37.0` — configurable via `ANDROID_SDK_ROOT` / `ANDROID_HOME`), JDK 21 (`JAVA_HOME`), and ONNX Runtime Android AAR unpacked under `ort/aar/`.

```bash
share/build.sh newkey   # creates a local signing key outside this repo (one time)
share/build.sh          # runs public-safety audit and builds share/voiceonly.apk
```
