# Security Policy — Music Filter (`org.voiceonly.tv`)

## Security Architecture

Music Filter is designed with strict local-only isolation, transparent permissions, and fail-safe audio behavior:

1. **Loopback-only ADB & helper link:**
   - **Route A** connects strictly to `127.0.0.1:5555` (never scans or connects to remote devices).
   - **Route B** (Android TV 11–14+ Wireless Debugging) discovers `_adb-tls-connect._tcp` via `NsdManager`, rejects any non-local IP address (`ownAddresses()` / `isLocalAddress()`), and authenticates using mutual TLS 1.3 with a per-TV RSA-2048 keypair and BoringSSL-compatible Ed25519 SPAKE2 pairing. *(Note: per AOSP `adbd` design, `adbd` generates an ephemeral self-signed server certificate on each boot, so Route B binds the pairing session via RFC 5705 `exportKeyingMaterial` + SPAKE2 and restricts subsequent reconnects to the TV's own local IP addresses.)*
   - On first Route B connect, Music Filter saves the TV's prior `adb_allowed_connection_time` value before setting it to `0` (so local pairing does not auto-expire every 7 days) and grants `WRITE_SECURE_SETTINGS` for cold-reboot recovery; **Uninstall Safely** restores the original `adb_allowed_connection_time` value.
   - The local helper link (`127.0.0.1:47812`) requires mutual **HMAC-SHA256** authentication using a per-install random 256-bit secret stored in app-private storage (`allowBackup="false"`, mode `0600`) and verified with `MessageDigest.isEqual`.
   - A read-only loopback status socket (`127.0.0.1:47816`) reports only `"on <delayMs>"` or `"off"` to local players on the same TV for optional lip-sync alignment (no audio, no commands, no external interface binding).
2. **Temporary Phone QR Pairing server (`:47815`):**
   - Runs **only** while `WirelessPairingActivity` is open (or temporarily while the user clicks *Open TV Settings* to view the 6-digit code), requires a fresh cryptographically random **128-bit** URL token verified in constant time (`HTTP 403` on mismatch), enforces `POST` on `/pair` (`HTTP 405` otherwise), bounds concurrency (4-thread pool + 32-header cap), and shuts down immediately on pairing success, leaving the screen, or after 5 minutes.
   - *Home-LAN HTTP trade-off:* Because phone browsers reject untrusted self-signed HTTPS certificates on LAN IPs, `:47815` serves plain HTTP on your local home Wi-Fi during the temporary 5-minute pairing window; only use it on a trusted home network.
3. **Cryptographically verified manual updates:**
   - Strictly user-triggered (zero background polling).
   - Validates parsed URL authority (`new URL()`, rejecting any `userInfo` bypass and enforcing `https://` for all remote URLs; `http://127.0.0.1` is accepted solely for offline loopback testing), caps download size, verifies constant-time **SHA-256** before calling Android's package installer via a non-exported, single-path `UpdateFileProvider`, deletes mismatched downloads immediately, and relies on Android's release signing-key verification (`org.voiceonly.tv`).
4. **Fail-safe audio & Safe Uninstall:**
   - Never amplifies original audio; caps output spectrum `<=` original per frequency bin, attenuates original sessions (`-60 dB`) only while clean output is actively confirmed, and restores normal TV audio immediately if the service or helper stops.
   - Never opens the hardware microphone (`RECORD_AUDIO` + `FOREGROUND_SERVICE_MICROPHONE` are declared solely because Android 11+ silences background `AudioPlaybackCapture` otherwise).
   - **Uninstall Safely** stops all background helpers, removes all `/data/local/tmp/voiceonly-*` temporary files, removes `org.voiceonly.tv` from the Doze whitelist, restores any saved `adb_allowed_connection_time`, and opens Android's standard uninstaller.
5. **Release APK Signing Certificate Fingerprint (SHA-256):**
   - `3F:CF:42:6F:CB:DC:8E:29:5D:E7:9C:78:6E:2E:9B:B7:9A:31:63:C5:9D:70:05:CA:B5:3B:4B:E1:C9:3A:73:0B`
   - Always verify downloaded APKs with `apksigner verify --print-certs MusicFilter-TV-*.apk` or `sha256sum -c SHA256SUMS.txt`.

## Reporting a Vulnerability

If you discover a security vulnerability in Music Filter (`org.voiceonly.tv`), please report it privately via **GitHub Security Advisories** ("Report a vulnerability" in the Security tab of this repository) rather than opening a public issue.

Please include:
- Affected version (`versionName` / `versionCode`) and Android TV / Google TV version
- Clear reproduction steps or proof of concept
- Impact assessment (e.g., loopback boundary, QR pairing server, updater verification, or helper permissions)

We aim to acknowledge reports within 72 hours and publish a verified fix with updated SHA-256 checksums as quickly as possible.
