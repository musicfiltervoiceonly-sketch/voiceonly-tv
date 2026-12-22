# Smart TV, OS & Streaming Box Compatibility Matrix (Music Filter TV v2.3.3)

*Last verified: 2026-12-20 (survey across global OEMs, streaming boxes, GCC retail lineups, and Android TV 10–16 / Fire OS / Vega OS platform support).*

---

## 1. Technical Requirements Evaluated

`Music Filter` (`org.voiceonly.tv`, built in [share/](../share/)) relies on three hard platform capabilities:

| # | Requirement | v1.0 Baseline | v2.3.3 Shipped |
|---|---|---|---|
| **1** | **Android APK Sideloading** | `minSdk 29` (Android 10+), `targetSdk 31`, fat APK (`armeabi-v7a` + `arm64-v8a` + `x86_64`). USB FAT32 / Downloader / Send Files to TV. | **`targetSdk 34`**, keeps `armeabi-v7a` (mandatory: most 64-bit Google TV boxes run 32-bit userspace), plus Google Android Developer Console signing-key registration for 2026–2027 Developer Verification. |
| **2** | **Audio Capture & Attenuation** | `AudioPlaybackCapture` (`MediaProjection` + `PROJECT_MEDIA` appop + `RECORD_AUDIO`) + shell-side `DynamicsProcessing` `AudioEffect` (`app_process` UID 2000). Stereo PCM output required; DRM (`ALLOW_CAPTURE_BY_NONE`), Live TV tuners, and HDMI-IN cannot be captured. | Probes `AudioEffect.queryEffects()` for `DynamicsProcessing` UUID (`fac208f0-99f9-11e8-9eb6-529269fb1459`), supports single-use Android 14+ `MediaProjection` tokens + `FOREGROUND_SERVICE_MEDIA_PROJECTION | FOREGROUND_SERVICE_MICROPHONE`, and runs a ~5 s first-run CPU speed benchmark (`K=1` / `K=4` / Slow-TV fail-safe). |
| **3** | **On-Device Local ADB** | **Route A:** Legacy TCP ADB on `127.0.0.1:5555` opened via *Developer Options → USB / Network Debugging*. | **Route A + Route B:** Adds **Android 11–16 Wireless Debugging** (pure-Java TLS 1.3 + Ed25519 SPAKE2 6-digit Phone QR Pairing + mDNS `_adb-tls-pairing._tcp` / `_adb-tls-connect._tcp`) + `WRITE_SECURE_SETTINGS` (`adb_wifi_enabled=1`, `adb_allowed_connection_time=0`, restored on Safe Uninstall) for unattended cold-reboot recovery. |

---

## 2. Executive Summary & Real-World Reach

### Compatibility Tiers at a Glance

| Tier | Definition | Global TV Shipment Share (Est.) | Kuwait / GCC Household Share (Est.) | Examples |
|---|---|---|---|---|
| **Tier 1** | **Works out of the box (Route A)** — Certified Android TV / Google TV 10–12 (or AOSP 10–12) with local TCP ADB `:5555` | **~20%–28%** of Smart TVs (shrinking as OTAs push Android 14) | **~15%–22%** of TVs | Sony BRAVIA (2020–2026 MediaTek Android 10/12), TCL Android 11/12, Skyworth/Haier/Sharp/Wansa/Nikai Google TV 11/12, Nvidia Shield TV (Android 11), Xiaomi Stick 4K 1st Gen, EQ KM7 Plus / QVWi LEAP S3 |
| **Tier 2** | **Supported in v2.3.3 via Wireless Debugging (Route B)** — Certified Android TV / Google TV **14+** (and strict Android 12+ builds) where `:5555` is closed or resets on reboot | **~12%–18%** of TVs & **~75%+ of new 2025–2026 Google TV streaming boxes** (growing rapidly) | **~8%–12%** of TVs + **most new boxes** sold at Xcite/Best/Blink | Google TV Streamer 4K, Chromecast w/ Google TV (Android 14 OTA), Walmart Onn 4K/Pro/Plus (Android 14), Xiaomi TV Box S 2nd/3rd Gen & Stick 4K 2nd Gen, TCL 2024–2026 Android 14 OTA, Sony BRAVIA 2/3/X75L (Android 14), Philips OLED809+/9xx (Android 14), Mecool/Homatics/Nokia 8010/Thomson 270 |
| **Tier 3** | **Special Android-based cases to verify** — Fire OS 8 (local ADB blocked since Feb 2024!), uncertified GCC/Chinese AOSP boards, legacy HarmonyOS 2–4 | **~5%–8%** | **~5%–10%** (budget GCC AOSP TVs) | Fire TV Stick 4K / 4K Max 2nd Gen & Panasonic/Toshiba Fire OS 8 TVs; uncertified AOSP SKUs (Impex Gloria, Krypton, Super General, Aftron, Elekta, Star Track, General Gold, KMC, Nikai SLED, X96/T95); Huawei Vision HarmonyOS 2–4 |
| **Tier 4** | **Cannot run natively** — Non-Android OSes + Android ≤ 9 (API ≤ 28). **100% solvable via a $20–$80 HDMI Android/Google TV box!** | **~58%–76%** (Samsung Tizen ~16–17%, LG webOS ~11–12%, Roku ~9%, VIDAA ~6–8%, Vega/Fire OS ≤7, Titan, TiVo, Vizio, Coolita, Whale, tvOS) | **~65%–75%** (Samsung Tizen #1, LG webOS + webOS Hub house brands, Hisense/Toshiba VIDAA) | Samsung TVs, LG TVs, Hisense/Toshiba VIDAA (GCC/EU), Wansa/Nikai/Impex/Dansat/ClassPro webOS SKUs, Philips Titan OS, Roku TVs/sticks, Apple TV, Fire TV Cube/4K Max 1st Gen (Fire OS 7 = Android 9), 2025–2026 Fire TV Vega OS, HarmonyOS NEXT 5.0+, Coolita, Whale Linux |

> **Key Strategic Takeaway:**
> 1. **Natively**, Android TV / Google TV covers **~32%–42% of Smart TVs globally** (and **~25%–35% in Kuwait/GCC**), and that entire base is rapidly migrating from **Tier 1 (Android 10–12, `:5555`) → Tier 2 (Android 14, Wireless Debugging)**.
> 2. **v2.3.3 Wireless Debugging (Route B) unlocks Android TV 14+** — enabling on-device auto-bootstrap on the **Google TV Streamer**, **Chromecast w/ Google TV (Android 14)**, **Xiaomi TV Box S 3rd Gen** (Kuwait's best-value local box), **Walmart Onn 4K/Pro/Plus**, and **2024–2026 TCL/Sony/Philips Android 14 TVs**.
> 3. **For the ~65%–75% of GCC households on Tier 4 TVs** (Samsung, LG, Hisense/Toshiba VIDAA, Wansa/Nikai/Impex webOS), plugging a **Xiaomi TV Box S 3rd Gen (24.9 KWD at Xcite)** or **Google TV Streamer (36.9–39.9 KWD)** into HDMI with CEC + PCM output turns **every TV ever made** into a Tier 2 compatible display.

---

## 3. Tier 1 — Route A Out-of-the-Box (Android TV / Google TV 10–12, Port `5555`)

Devices running certified Android TV / Google TV 10, 11, or 12 (or clean AOSP 10–12) where *Developer Options → USB / Network Debugging* exposes local TCP ADB on `127.0.0.1:5555`.

### Tier 1 Smart TVs

| Brand | Compatible Models / Years | Android Version | Port `5555` & Reboot Notes | Caveats |
|---|---|---|---|---|
| **Sony BRAVIA** | 2020–2026 MediaTek models (`XH/AH` updated to 10; `J/K` series on 10; `L` / `A95L` / `BRAVIA 5/7/8/9/8 II` on **12**) | **10 / 12** | **Verified live** (`org.voiceonly.tv`): `:5555` survives reboot cleanly | Pre-2020 `XG/AG` stuck on Android 9 = Tier 4. Budget Realtek `X75L` / `BRAVIA 2/3` moving to Android 14 = Tier 2. |
| **TCL** | 2021–2024 Google TV / Android TV models still on Android 11/12 (e.g., `C645/C745/C845`, GCC `P/C/S`-series, TCL Smart TV Pro) | **11 / 12** | **Verified live** (`org.voiceonly.tv` on TCL Android 11): `:5555` survives reboot | 2024+ Pentonic 700 models taking the **Android 14 OTA (`v590+`)** move to **Tier 2**. US budget Roku/Fire TV SKUs are Tier 4/3. |
| **Skyworth & Metz** | Certified Google TV / Android TV lines (`32STD6500`, SUE/Q-series, Metz Blue/Classic) | **10 / 11 / 12** | USB/ADB Debugging exposes `:5555` | Avoid budget **Coolita OS** SKUs (Tier 4). Low-RAM SKUs benefit from the opt-in Low-RAM Guard (`lowram.sh`). |
| **Hisense** *(Google TV SKUs only)* | US `U6/U7/U8/UX` Google TV models & rare GCC `UX` Google TV flagships | **10 / 11 / 12** | Standard `:5555` on Android 11/12; Hisense rarely pushes major Android OS upgrades | **GCC/EU Trap:** Almost all Hisense TVs sold in Kuwait/GCC/EU run **VIDAA OS (Tier 4)**, not Google TV! |
| **Sharp (Aquos)** | Google TV / Android TV 4K QLED/MiniLED lines (`FQ/FQ5/JR/JT`, GCC Xcite/Best/Wibi models) | **11 / 12** | Standard Google TV ADB `:5555` | EU/US budget Vestel **TiVo OS** & **Roku** SKUs = Tier 4. |
| **Haier** | GCC / Global Google TV & Android TV lines (`K`-series, `K800/K85`, Xcite Kuwait) | **11 / 12** | Standard Google TV ADB `:5555` | Verify newer 2025–2026 models for Android 14 (Tier 2). |
| **Xiaomi / Redmi TV** | Global/India Android TV / Google TV models on Android 11/12 (PatchWall + Google TV) | **11 / 12** | Standard USB/Network Debugging (watch for extra *MiTV ADB* security prompt) | 2025–2026 Android 14 models → Tier 2. China HyperOS models → Tier 3. |
| **Philips (TP Vision)** | 2021–2024 Android TV / Google TV models still on Android 11/12 (before Android 14 OTA) | **11 / 12** | Standard ADB `:5555` | `OLED809+/9xx` updating to Android 14 → **Tier 2**; mid/entry `PUS/PML/MLED/OLED760` run **Titan OS (Tier 4)**. |
| **Panasonic** *(Google TV SKUs)* | Select EU/GCC QLED/Mini-LED Google TV models (`W70A`, `Z85C`, GCC Best Al-Yousifi SKUs) | **11 / 12** | Standard Google TV ADB `:5555` | Flagship `Z95A/B`, `Z90A/B`, `W95A/B` = **Fire OS 8 (Tier 3)**; `W60A` = **TiVo OS (Tier 4)**; older = **My Home Screen (Tier 4)**. |
| **Toshiba** *(Google TV SKUs)* | Select Google TV `C350` / Android TV regional SKUs | **11 / 12** | Standard ADB `:5555` | **GCC/EU Trap:** Most GCC Toshiba TVs run **VIDAA OS (Tier 4)**; US runs **Fire TV (Tier 3/4)**. |
| **Wansa** *(Xcite Kuwait — Google/Android TV SKUs)* | `*OGT63*`, `*PGT63*`, `*NGT63*` (Google TV) & `*KOA63*` (Android TV) | **11 / 12** | Certified Google/Android TV ADB `:5555` | Check model suffix! `*NWO*` = **webOS (Tier 4)**; `*J77*` = **Linux NetRange (Tier 4)**. |
| **Nikai** *(Google TV SKUs)* | `*NIKGOOGLE` (50"–100" QLED Google TV) | **11 / 12** | Certified Google TV ADB `:5555` | `*SLED` = AOSP (Tier 3); `*MEU4*` = **webOS (Tier 4)**. |
| **iFFALCON** *(TCL)* / **Coocaa** *(Google TV)* / **Impex `evoQ`** | Certified Google TV lines | **11 / 12** | Standard Google TV ADB `:5555` | Avoid Coocaa **Coolita OS** & Impex **Fiesta/Platina Neo** (Tier 4) / **Gloria** (Tier 3). |
| **GCC Split-OS Google TV SKUs** | **Dansat** `DTD85U`, **General Supreme** `GSG*`, **Arrow** `RO-*LCQ120`, **Geepas** `*GTQLD*`, **ClassPro** Android/Google TV, **JVC** GCC Google TV, **Hitachi** KSA `LD*CHS/HTS*`, **Aiwa** Z/A-Series Google TV, **Konka/Nobel/Sansui** Google TV SKUs | **11 / 12** *(some newer 14 → Tier 2)* | Standard Google TV ADB `:5555` (on Android 11–12) | **Always verify exact SKU** — every one of these brands also sells webOS/VIDAA/AOSP models under the same brand name! |
| **Global Value Google TV Brands** | **Thomson** (`QG6C/QG7C/OG8S`), **Changhong / CHiQ**, **Nokia TV** (EU/India Android 10–12), **OnePlus / Realme / Motorola TV** (Android 10–12 models), **Acer / Kodak / Vu**, **Blaupunkt** (Google TV), **Vestel / Grundig / RCA** (Google TV SKUs only) | **10 / 11 / 12** | Standard Google TV ADB `:5555` | Avoid pre-2021 Android 9 SKUs (Tier 4) and Vestel TiVo/Titan/VIDAA or US Roku SKUs (Tier 4). |

### Tier 1 Streaming Boxes & Sticks (Route A Ready)

| Device | OS / ABI | Port `5555` & Reboot Persistence | Kuwait / GCC Availability & Notes |
|---|---|---|---|
| **Nvidia Shield TV / Pro (2015/2017/2019)** | **Android TV 11** (`arm64-v8a` on Pro; **32-bit `armeabi-v7a` only** on 2019 "Tube") | Native Network Debugging on `:5555` — **⚠️ resets/closes on reboot** (re-toggle Network Debugging after power cycle, or use Route B Wireless Debugging in v2.3.3) | Cross-border/Noon/Amazon.ae (~$204–$450). Best audio HAL; disable passthrough (use PCM). |
| **EQ KM7 Plus** *(Mecool KM7 Plus OEM)* | **Google TV 11** (S905Y4, 2GB/16GB, 32-bit) | Standard `:5555` while on Android 11 *(moves to Tier 2 if OTA'd to Android 14)* | **Stocked locally in Kuwait** at Xcite & Wibi. |
| **QVWi LEAP S3** *(Skyworth LEAP S3 OEM)* | **Google TV 11** (S905Y4, 2GB/16GB, 32-bit) | Standard `:5555` while on Android 11 *(moves to Tier 2 if updated to Android 14)* | **Stocked locally in Kuwait** at Best Al-Yousifi. |
| **Xiaomi TV Stick 4K (1st Gen)** | **Android TV 11** (Cortex-A35, 2GB/8GB, 32-bit) | Standard Network/USB ADB `:5555` | Widely available; older 1st Gen only (2nd Gen 2025 = Android 14 → Tier 2). |
| **Nokia Streaming Box 8000** | **Android TV 10 → 12** (S905X3, 2GB/8GB) | Standard `:5555` (unless regional Android 14 build) | EU/import. |
| **TiVo Stream 4K** | **Android TV 10 → 12** (S905Y2, 2GB/8GB) | Standard Android 12 ADB | US import. |
| **Formuler Z11 Pro Max / Z Mini** | **Android 11 / 12** AOSP-ATV hybrid (Realtek RTD1319C/1325) | Native Network ADB `:5555` | Popular IPTV boxes in GCC/EU; verify `DynamicsProcessing` on Realtek HAL. |
| **BuzzTV** (Android 11/12 models) | **Android 11 / 12** custom AOSP | Native Network ADB `:5555` | Newer S905X5M Android 14 models → Tier 2. |
| **Ugoos (AM8, SK1, X4Q)** / **Beelink / Minix** | **AOSP Android 10–12** (some 13–14) | Native `:5555` (**Ugoos has a built-in Root toggle** in Settings!) | Best enthusiast AOSP boxes; zero Google TV ADB friction. |

---

## 4. Tier 2 — Supported in v2.3.3 via Wireless Debugging (Android TV / Google TV 14+ & Strict Android 12+)

**Why Tier 2 uses Route B in v2.3.3:** On **Android TV 14**, Google dropped persistent static port `5555`. Instead:
- *Wireless Debugging* uses **TLS 1.3 + SPAKE2 6-digit pairing** and **randomizes the TCP port** (e.g., `34xxx`) advertised over mDNS (`_adb-tls-connect._tcp`).
- **Wireless Debugging turns OFF automatically on every reboot** (and `adb tcpip 5555` also resets on reboot).
- **v2.3.3 Recovery Pattern (proven by Shizuku / `tvQuickActions` / `adb-auto-enable`):** Pair once → auto-grant `WRITE_SECURE_SETTINGS` + `adb_allowed_connection_time 0` → on `BOOT_COMPLETED`, run `settings put global adb_wifi_enabled 1`, discover the ephemeral port via mDNS, reconnect with saved TLS keys, and launch `Quiet` (or switch session to `tcpip 5555`).
- **⚠️ Ethernet-Only Gotcha:** On Android TV 14 (confirmed on **Google TV Streamer** and **Sony BRAVIA Android 14**), Wireless Debugging **will not start if Wi-Fi is turned off**. Users on Ethernet must leave Wi-Fi enabled so `adbd` initializes.

### Tier 2 Smart TVs (Android TV 14 Native or OTA)

| Brand | Affected Models | Android Version | Key v2.3.3 Notes |
|---|---|---|---|
| **TCL** | 2024 Pentonic 700 models updated via **Android 14 OTA (`v590+`)**; 2025–2026 `C6K/C7K/C8K` & `QM6K/QM7K/QM8K` | **14** | Random ephemeral ADB port on reboot; needs v2.3.3 mDNS + `WRITE_SECURE_SETTINGS`. |
| **Sony BRAVIA** | 2025–2026 Realtek/entry lines (`X75L`, `BRAVIA 2`, `BRAVIA 3`) + future flagship Android 14 OTAs | **14** | Ethernet quirk disables Wireless Debugging if Wi-Fi is OFF. |
| **Philips (TP Vision)** | 2023–2026 flagship Google TV OLEDs (`OLED809/810/909/910/950`) | **12 → 14 OTA / 14 native** | Needs v2.3.3 Wireless Debugging; remember mid/entry Philips TVs are Titan OS (Tier 4). |
| **Xiaomi / Redmi TV** | 2025–2026 global Google TV lineup | **14** | Needs v2.3.3 Wireless Debugging. |
| **Newer GCC Google TVs** | 2025–2026 Android 14 SKUs from **Haier**, **Wansa**, **Geepas** (`GLED4325GTQLD`), **Arrow**, **Skyworth** | **14** | Ship Android 14 out of the box. |

### Tier 2 Streaming Boxes & Sticks (Almost Every Current 2025–2026 Box!)

| Device | OS & Userspace ABI | Price & Kuwait/GCC Availability | Key Notes |
|---|---|---|---|
| **Xiaomi TV Box S (3rd Gen, 2025)** ⭐ *Best GCC value* | **Google TV Android 14** (S905X5M, 2GB/32GB, Wi-Fi 6) | **24.900 KWD** (~$81) at Xcite Kuwait; **180–250 AED/SAR** (~$49–$68) on Amazon.ae/Noon | Top local box recommendation for Kuwait/GCC Tier 4 TVs (fully supported in v2.3.3)! |
| **Xiaomi TV Box S (2nd Gen)** & **TV Stick 4K (2nd Gen, 2025)** | **Android 14** (2nd Gen Box via OTA; 2nd Gen Stick OOB, S905X5M) | Widely sold across GCC/globally | Both use v2.3.3 Route B Wireless Debugging on Android 14. |
| **Google TV Streamer (4K)** ⭐ *Best flagship box* | **Google TV Android 14** (4GB/32GB, GbE, **32-bit `armeabi-v7a`!**) | **36.900–39.900 KWD** at Xcite/Blink Kuwait; **350–400+ SAR/AED** at Jarir/Noon | Ethernet-only breaks Wireless Debugging unless Wi-Fi stays enabled. |
| **Chromecast with Google TV (HD & 4K)** | Updated Android 12 → **Android 14** (June 2025 re-release, **32-bit**) | Legacy stock at Xcite/Blink | Un-updated Android 12 units work via Route A; Android 14 units use v2.3.3 Route B. |
| **Walmart Onn 4K (2021/2023), FHD Stick, 4K Pro (2024), 4K Plus (2025)** | **Google TV Android 14** (all models! **32-bit `armeabi-v7a`** even on S905X5M 4K Plus) | $20–$50 US; ~120–170 AED (~$33–$46) import on Noon UAE | **⚠️ US/Canada/PR Regional Activation Lock** on setup/factory reset (requires US-routed hotspot once). |
| **Mecool KM2 Plus / Deluxe / KM7 Plus** | Updated Android 11 → **Android 14** (**32-bit** on KM2 Plus/KM7 Plus) | Online / GCC (`EQ KM7 Plus`) | Verified boot prevents official rollback from Android 14 to 11. |
| **Homatics Box R 4K Plus / Dune HD Homatics / RockTek G2 / Nokia 8010** | SEI S905X4 platform updated Android 11/12 → **Android 14** (`v14.8.x`, 32-bit on Homatics) | Online / import | Force **PCM output** (Android 14 enables DTS-HD/DTS:X passthrough). |
| **Thomson Streaming Box Plus 270** | **Google TV 12 → 14** (S905X4-B, 3GB/32GB) | EU retail | Certified Google TV; v2.3.3 Wireless Debugging. |
| **Strong Leap-S3 & Leap-S3 Pro** | **Android 14** (S3: S905Y4 32-bit; S3 Pro: **Realtek RTD1325** 4GB/32GB) | EU / GCC (`QVWi LEAP S3` OEM) | Verify `DynamicsProcessing` on S3 Pro's Realtek Dolby MS12 stack. |
| **Kickpi KP1 / KinHank G1 / Dynalink (newer)** | **Android TV 11/12 → 14** | Online | Standard Android 14 Wireless Debugging. |

---

## 5. Tier 3 — Special Android-Based Cases to Verify (Caveats / Blockers)

These devices run Android (or an Android compatibility layer), so APK installation may succeed, **but hard blockers or hardware/ROM quirks must be verified or worked around.**

### A. Amazon Fire TV (Fire OS 8 ONLY — Android 10/11, API 29–30)

- **Eligible Hardware:** Fire TV Stick 4K (2nd Gen, 2023), Fire TV Stick 4K Max (2nd Gen, 2023), Fire TV Stick 4K Plus (2025), 2025 Amazon Fire TV Omni QLED / 4-Series / 2-Series, and **Fire OS 8 OEM TVs** (2024–2026 **Panasonic** `Z95A/B`, `Z90A/B`, `W95A/B`, `W80A`; newer **Toshiba** / **JVC** / **TCL** Fire TV editions). *(Note: Fire TV Stick 4K is sold at Xcite Kuwait for 14.9–24.9 KWD.)*
- **❌ Hard Blocker #1 — Local ADB Permanently Blocked (Feb 2024):** **CVE-2024-27350** (`Fire OS 8.1.0.3+` & `7.6.6.9+`) permanently blocks on-device apps from connecting to `127.0.0.1:5555`.
  - **Impact:** **Neither v1.0 nor v2.3.3 can self-bootstrap on-device with the remote alone!**
  - **Only workaround:** External ADB over LAN (`<fire-tv-ip>:5555`) from a companion phone or PC app still works — meaning a Fire OS 8 user would need a phone/PC helper to restart `Quiet` after every reboot.
- **⚠️ Blocker #2 — Unverified Audio HAL & Sideloading Risks:** `AudioPlaybackCapture` exists in Fire OS 8 (API 30), but `DynamicsProcessing` (`libdynamicsprocessing.so`) presence varies by OEM and needs live testing; Amazon also runs server-side sideload blacklists.
- **❌ NOT Eligible (Actually Tier 4!):**
  - **Fire OS 6 (API 25 / Android 7.1)** and **Fire OS 7 (API 28 / Android 9)** — including **Fire TV Cube (2nd & 3rd Gen)** and **Fire TV Stick 4K Max (1st Gen)** — **fail `minSdk 29`** (no `AudioPlaybackCapture` API).
  - **Amazon Vega OS (2025–2026)** — Fire TV Stick 4K Select, 2026 Fire TV Stick HD & 4K (3rd Gen) — is **Linux, NOT Android** (zero APK/ADB support → Tier 4).

### B. Uncertified AOSP Android TVs & White-Label Budget Boxes (Kuwait/GCC & Global)

- **GCC / Regional TV SKUs (Uncertified AOSP lines):** **Impex `Gloria`**, **Krypton** (`KRYPTON40TV`/`KLED`), **Super General** (`SGLED`/`SGQLED`), **Aftron** (`AFLED*`), **Elekta** (`ELED32SMART`), **Nikai** (`*SLED`), **Star Track** (Android SKUs), **General Gold** (Android SKUs), **KMC** (Android SKUs), **Arrow** (`RO-32LPS`/`LSH`), **Dansat** (`DTD70BU`), **Geepas** (`GLED3202SEHD`), **Nobel / Akai / Daewoo** (budget AOSP SKUs).
- **Generic White-Label Boxes:** **Tanix**, **HK1**, **X96**, **T95**, **MXQ**.
- **4 Mandatory Verification Checks / App Guards:**
  1. **Fake OS Version (`build.prop` Spoofing):** Many budget GCC TVs and white-label boxes advertise "Android 13/14/15" in retail listings while actual `Build.VERSION.SDK_INT` is **API 25 (Android 7.1) or API 28 (Android 9)** — the APK will fail to parse/install.
  2. **Stripped `DynamicsProcessing` Effect HAL:** Low-cost Allwinner / Rockchip / MStar / MediaTek BSPs frequently omit `libdynamicsprocessing.so` from `/vendor/etc/audio_effects.xml`. Calling `new DynamicsProcessing(...)` throws `RuntimeException` / `UnsupportedOperationException` unless probed first with `AudioEffect.queryEffects()`.
  3. **Severe CPU / RAM Constraints:** Many GCC AOSP TVs (e.g., Impex Gloria) ship with **1 GB RAM** and slow 32-bit Cortex-A35/A53 CPUs that may exceed the 16 ms inference budget. Covered by v2.3.3's on-demand crash-isolated `:bench` speed Self-Check (plus featherweight ~31 MB launch PSS), which fails safe gracefully ("This TV is too slow").
  4. **ADB & Tablet-AOSP Quirks:** Some OEM boards hide the TCP ADB toggle in Settings (or ship unauthenticated `:5555` wide open, plus BadBox malware risk on shady white-label boxes), and tablet-derived AOSP ROMs may lack a D-pad-usable `MediaProjection` consent dialog.

### C. Other Niche Android-Derived Platforms

| Platform | Hardware | Status / Verification Needed |
|---|---|---|
| **Huawei HarmonyOS 2–4** *(Legacy only)* | Older **Huawei Vision / Smart Screen** (pre-5.0) & early **Honor Smart Screen** | Contained an AOSP/ART compatibility layer allowing USB/ADB APK sideloading; real API level, `MediaProjection`, and `DynamicsProcessing` are unverified. *(New **HarmonyOS NEXT 5.0+** drops Android completely → Tier 4.)* |
| **China-Market Android TV Forks** | **Xiaomi China HyperOS TV**, **TCL China UI**, **Hisense China** | Android-based underneath, no Google Play Services, often hide ADB/Developer Options behind secret remote button sequences (`Up/Down/Left/Right`). |

*(GCC brand cleanup notes from retail verification: **UGUR** makes refrigerators/freezers, not TVs; **Olsenmark** listings in UAE/GCC are TV mounts/stands/speakers, not Smart TVs; **Syinix** is primarily an African-market brand with negligible GCC presence.)*

---

## 6. Tier 4 — Cannot Run Natively (Non-Android OSes + Android ≤ 9)

**None of these platforms can run `org.voiceonly.tv` natively** (either non-Android architecture with zero APK/ART support, or Android API ≤ 28 lacking `AudioPlaybackCapture`).

| OS / Platform | Brands & Devices | Why Incompatible | HDMI Box Workaround? |
|---|---|---|---|
| **Samsung Tizen OS** | All **Samsung** TVs (#1 globally & #1 in GCC) + **Tizen Licensing Program** OEMs (**Akai, Bauhn, Linsar, Sunny, EKO, QBELL, RCA, AIWA, Loewe `Stellar ti`**) | Linux `.tpk`/web apps; no Android runtime | ✅ **Yes** — plug box into HDMI, enable **Anynet+ (CEC)**, set audio to **PCM** |
| **LG webOS & webOS Hub** | All **LG** TVs + **700+ licensee brands**, heavily used in GCC house brands: **Wansa** (`*NWO*`), **Nikai** (`*MEU4*`), **Impex** (`Fiesta`), **Dansat** (`*UW*`/`*UWS*`), **ClassPro** (`*WOS*`), **General Supreme** (`*WOST`), **Arrow** (`*LPWQ`), **Geepas** (`*SWUHD`), **Aftron** (`*WEB`), **Elekta** (`*SMARTWEB`), **Konka, Nobel, Star Track, KMC, General Gold, Super General, Aiwa, Akai, Sansui** (webOS SKUs) | Linux Enact `.ipk` web apps; no Android runtime | ✅ **Yes** — enable **Simplink (CEC)**, set Digital Sound Out to **PCM** |
| **Hisense VIDAA OS** | **Hisense** (dominant OS in Kuwait/GCC, EU, AU), **Toshiba** (dominant in GCC/EU), **Loewe `Stellar vi`**, **Schneider, Nordmende**, select **Nobel/Geepas/Sansui** SKUs | Lightweight Linux/HTML5 OS (even MediaTek VIDAA diagnostic `:5555` cannot run Android apps) | ✅ **Yes** — enable HDMI-CEC + PCM output |
| **Roku OS** | All **Roku** sticks/boxes & **Roku TVs** (Roku Select/Plus/Pro, TCL/Hisense/Onn/Sharp/Philips/Element/Westinghouse/RCA Roku editions) | Proprietary Linux (BrightScript/SceneGraph) | ✅ **Yes** — HDMI box on Roku TVs *(not applicable to Roku sticks themselves)* |
| **Apple tvOS** | **Apple TV HD / 4K** | iOS-derived `.ipa` / SwiftUI; no Android runtime | N/A (streaming box — replace or switch HDMI input to Android box) |
| **Titan OS** | **Philips** 2024–2026 entry/mid/MiniLED (`PUS8909`, `PML9009`, `MLED950`, `OLED760`), **JVC** (UK/EU), **Vestel**, select 2026 **Sharp**. *(Note: Sony's Titan OS deal is FAST channels only — Sony TVs remain Google TV!)* | Lightweight Linux/Chromium web apps | ✅ **Yes** — HDMI box |
| **TiVo OS** | **Vestel** OEMs (~17 brands): **Sharp** (EU & 2025 US QLEDs), **Panasonic `W60A`**, **Bush, Daewoo, Telefunken, Digihome, Hitachi, JVC, Grundig, Regal** | Proprietary Linux content OS | ✅ **Yes** — HDMI box |
| **Amazon Vega OS** *(2025–2026)* | **Fire TV Stick 4K Select**, **Fire TV Stick HD (2026)**, **Fire TV Stick 4K (3rd Gen, 2026)** | Proprietary Linux (*Kepler* / React Native `.vpkg`); **no ART, no APKs, no ADB** | N/A (streaming stick — replace with Google TV box) |
| **Amazon Fire OS 6 & 7** | **Fire TV Cube (2nd & 3rd Gen)**, **Fire TV Stick 4K Max (1st Gen)**, older Fire TV Sticks & Fire OS 7 TVs | Android 7.1 (API 25) / Android 9 (API 28) — **below `minSdk 29`**, lacks `AudioPlaybackCapture` | ✅ **Yes** on Fire OS 7 TVs via HDMI box *(replace sticks/cubes)* |
| **Legacy Android TV 7 / 8 / 9** | Pre-2020 **Sony BRAVIA** (`XG/AG` un-updated), **Xiaomi Mi Box S (1st Gen)** on Android 9, early OnePlus/Realme/Nokia/Motorola Android 9 TVs | API ≤ 28 — lacks `AudioPlaybackCapture` | ✅ **Yes** on TVs via HDMI box |
| **Huawei HarmonyOS NEXT (5.0+)** | New **Huawei Vision / Smart Screen** running HarmonyOS 5.0+ | Pure HongMeng microkernel (`.hap`/ArkTS); **Android APK support removed completely** | ✅ **Yes** — HDMI box |
| **Vizio Home / SmartCast (`VIZIO OS`)** | **Vizio** TVs (Walmart-owned) + expanding onto Walmart **Onn** TVs | Proprietary Linux/HTML5 | ✅ **Yes** — HDMI box |
| **Coolita OS** | Budget **Skyworth**, **Coocaa**, **Impex `Platina Neo`**, budget **Sansui** | Lightweight Linux web OS | ✅ **Yes** — HDMI box |
| **Whale OS / Whale TV (Linux)** | Former ZEASN + Foxxum merged; budget MENA/EU/LATAM OEMs (select **Blaupunkt, Aiwa, JVC, Philips** entry) | Turnkey Linux web OS *(only separate Android-board models run Android)* | ✅ **Yes** — HDMI box |
| **Xumo TV / Stream Box** | **Hisense / Element / Pioneer** Xumo TVs & Xumo Stream Box (Comcast/Charter) | RDK Linux (closed cloud catalog) | ✅ **Yes** on TVs via HDMI box |
| **Legacy Linux Portals** | **Panasonic My Home Screen**, **Philips Saphi**, **NetRange** (`Wansa WLE40J7763S`), legacy **Foxxum** | Legacy Firefox-OS / HTML5 Linux | ✅ **Yes** — HDMI box |

### The Universal HDMI Box Workaround (Covers 100% of Tier 4 TVs)

Any Tier 4 TV with an HDMI port becomes fully compatible by plugging in a certified Android TV / Google TV streaming box:

1. **Best Box Picks (Kuwait/GCC & Global):**
   - **Route A boxes (Android 11, port `5555`):** **EQ KM7 Plus** (Xcite Kuwait), **QVWi LEAP S3** (Best Al-Yousifi Kuwait), **Xiaomi TV Stick 4K 1st Gen** (also supported via Route B in v2.3.3 if OTA'd to Android 14).
   - **Top v2.3.3 Route B boxes (Android 14+):** **Xiaomi TV Box S (3rd Gen)** (24.9 KWD at Xcite / ~$49–$68 UAE/KSA), **Google TV Streamer 4K** (36.9–39.9 KWD at Xcite/Blink), or **Walmart Onn 4K / 4K Plus / 4K Pro** ($20–$50 US — note US initial-activation lock for buyers outside the US).
2. **One-Remote Setup (HDMI-CEC):** Enable HDMI-CEC on the box and **Anynet+ (Samsung)** / **Simplink (LG)** / **Bravia Sync (Sony)** on the TV for One-Touch Play, power, and volume. *(If CEC causes standby loops or soundbar volume desync, switch the box remote's power/volume control from CEC to IR.)*
3. **Mandatory PCM Audio Rule:** Set the **streaming box** audio output to **Stereo PCM** (disable Dolby Digital / DD+ / Atmos / DTS passthrough — bitstream bypasses Android's software mixer so `AudioPlaybackCapture` hears silence). Set the **TV** Digital Audio Out to **PCM** or **Pass-through** (never "Auto" transcoding) to avoid lip-sync lag; both HDMI **ARC** and **eARC** carry 2.0 PCM cleanly to soundbars.

---

## 7. v2.3.3 Engineering Capabilities & Future-Proofing Status

1. **Shipped — Android 11–16 Wireless Debugging (Route B) + Auto-Boot Recovery:**
   - Covers **all of Tier 2**: Xiaomi TV Box S 3rd Gen, Google TV Streamer, Chromecast w/ Google TV (Android 14), Walmart Onn 4K/Pro/Plus, and 2024–2026 TCL/Sony/Philips Android 14 TVs.
   - Pure-Java TLS 1.3 + Ed25519 SPAKE2 pairing with temporary local-LAN Phone QR Pairing (`:47815`) + `WRITE_SECURE_SETTINGS` (`adb_wifi_enabled=1`, `adb_allowed_connection_time=0` saved & restored on Safe Uninstall) + mDNS `_adb-tls-connect._tcp` cold-reboot recovery.
   - Automatic **Wi-Fi required for Ethernet TVs** warning banner on Android 14+ when Wi-Fi is off.
2. **Shipped — Android 14/15/16 Hardening (`targetSdk 34`) & Featherweight Low-RAM Architecture:**
   - Declares `FOREGROUND_SERVICE_MEDIA_PROJECTION | FOREGROUND_SERVICE_MICROPHONE`, registers `MediaProjection.Callback`, requests fresh single-use projection tokens per session on API 34+, and verified `PROJECT_MEDIA` on API 36.
   - Retains fat APK (`armeabi-v7a` + `arm64-v8a` + `x86_64`) with ONNX Runtime `v1.23.2` (`0x4000` 16 KB ELF alignment) for 32-bit userspace boxes (Google TV Streamer, Onn 4K Plus, CCwGTV, Shield Tube, Mecool, Homatics), and runs with ~31 MB launch PSS / 0.0% idle UI CPU on 1–1.5 GB low-RAM TVs.
3. **Shipped — On-Demand Crash-Isolated Hardware Self-Check (`:bench`):**
   - Probes real `Build.VERSION.SDK_INT >= 29`, `AudioEffect.queryEffects()` for `DynamicsProcessing` UUID (`fac208f0-99f9-11e8-9eb6-529269fb1459`), and silent ONNX CPU latency (`K=1` Low-Latency with short-circuit / `K=4` Lite / Slow-TV fail-safe block) inside an isolated `:bench` process with automatic XNNPACK-to-CPU fallback on demand (first filter start or Hardware Self-Check).
4. **Shipped / Active — Clean Model & Google ADC Registration:**
   - Ships `clean_v5_75k` (`16 ch`, `la=2`) trained from scratch on 56 SHA-256-verified open-licensed archives (see [DATA.md](../DATA.md) and [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)).
   - Signing key registration for `org.voiceonly.tv` via Google's Android Developer Console keeps certified Android/Google TV sideloading smooth under 2026–2027 Developer Verification.
5. **Future Optional (Tier 3 — Fire OS 8):**
   - Fire TV Stick 4K/Max 2nd Gen and Fire OS 8 TVs permanently block on-device `127.0.0.1:5555`; recommend a **Xiaomi TV Box S 3rd Gen** or Google TV box instead of Fire TV.
