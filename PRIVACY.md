# Privacy Policy — Music Filter (`org.voiceonly.tv`)

*Last updated: 2026-12-18*

## Plain-Language Summary (English)

**Music Filter processes all TV audio 100% locally on your TV. Zero audio is ever recorded, stored, or sent over the internet.**

- **No audio recording or upload:** Media audio captured through Android's `AudioPlaybackCapture` API is processed in RAM frame-by-frame (16 ms frames) by an on-device neural network (`gtcrn_k1.onnx` / `gtcrn_simple.onnx`) and discarded immediately after playback.
- **No microphone access:** Although Android requires declaring `RECORD_AUDIO` and `FOREGROUND_SERVICE_MICROPHONE` so Android 11+ does not silence background `AudioPlaybackCapture` when you switch to another app, **Music Filter never opens or records from your TV's or remote's hardware microphone**.
- **No screen capture or video access:** Although Android groups `AudioPlaybackCapture` under the `MediaProjection` permission framework, Music Filter never creates a `VirtualDisplay` and never reads a single pixel of your screen.
- **No accounts, ads, analytics, or telemetry:** The app does not ask you to sign in, collects no device identifiers, includes zero third-party ad/analytics SDKs, and sends zero crash reports or usage pings.
- **Zero background internet access:** During normal filtering, Music Filter makes **zero outbound internet connections**. Network permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`) are used strictly in these cases:
  1. **Manual "Check for Updates" (`REQUEST_INSTALL_PACKAGES`):** Only when you explicitly press *Check for Updates* does the app fetch `latest.json` over HTTPS and (if you press *Download & Install*) download the APK, verify its SHA-256 hash, and hand it to Android's package installer.
  2. **Temporary Phone QR Pairing (`:47815` on home Wi-Fi):** Only while you open the *Pair with Wireless Debugging* screen does the app start a temporary local-LAN HTTP server (`:47815`, 128-bit random URL token, auto-closes on success, leaving the screen, or after 5 minutes) so your phone on the same Wi-Fi can send the 6-digit pairing code to your TV. No pairing data ever leaves your home network.
  3. **Localhost-only IPC (`127.0.0.1`):** Loopback ADB (`127.0.0.1:5555` or local mDNS `_adb-tls-connect._tcp`), the HMAC-SHA256 helper link (`127.0.0.1:47812`), and a local-only lip-sync delay status socket (`127.0.0.1:47816`, reporting `"on <ms>"` or `"off"` to local players on the same TV).
- **Transparent local ADB setup & Safe Uninstall (`REQUEST_DELETE_PACKAGES`):** After you explicitly enable Developer Options and approve the local debugging prompt, Music Filter runs only local commands on your TV to:
  - Grant itself `RECORD_AUDIO`, `PROJECT_MEDIA`, `APP_AUTO_START` (where supported), and `dumpsys deviceidle whitelist +org.voiceonly.tv` so background filtering and boot recovery stay reliable.
  - Start the local `voiceonly-quiet` shell helper (which reads `dumpsys media.audio_flinger` into a private per-call temp file and applies `-60 dB` `DynamicsProcessing` to active media sessions while filtering) and check `mResumedActivity` via `dumpsys activity activities` when deciding whether to wait before starting during active playback.
  - On **Route B (Wireless Debugging)** only: grant `WRITE_SECURE_SETTINGS` (to re-enable `adb_wifi_enabled=1` after a cold reboot) and save the previous `adb_allowed_connection_time` before setting it to `0` so your local pairing does not expire every 7 days.
  - If you explicitly opt in to **Low-RAM Guard** (off by default): run `/data/local/tmp/voiceonly-lowram.sh`, which runs `am kill-all` and `am send-trim-memory` (`com.google.android.gms`, `com.android.systemui`) only when free RAM drops low.
  - **Uninstall Safely** stops the filter, helper, and opt-in Low-RAM Guard, removes all `/data/local/tmp/voiceonly-*` files, removes `org.voiceonly.tv` from the Doze whitelist, restores any saved `adb_allowed_connection_time`, and opens Android's standard uninstall dialog.
- **Local-only device settings:** Language choice, benchmark results (`K=1` / `K=4`), opt-in Low-RAM Guard toggle, and your TV's local ADB keypair live strictly in app-private storage (`allowBackup="false"`) and are removed when you uninstall the app.
- **Respects app capture policies:** Whether a streaming app is filtered depends on its own Android audio policy; apps that disallow audio capture (`ALLOW_CAPTURE_BY_NONE`) are never bypassed, and Music Filter steps aside automatically so normal audio plays uninterrupted.

### Terms of Use & Disclaimer
- **Free, open-source software ("as-is"):** Music Filter is released free of charge under the MIT License without warranty of any kind. You install and use it at your own discretion.
- **Best-effort live filtering:** Real-time background music reduction depends on the audio mix, each app's playback-capture policy, and your device hardware; results vary by video and app.
- **Independent project:** Music Filter is an independent community project and is not affiliated with, sponsored by, or endorsed by Google, Android TV, or any TV manufacturer or streaming service. Support: `support@musicfilter.org` or `https://musicfilter.org/support/`.

---

## ملخص سياسة الخصوصية (العربية)

**يعالج تطبيق «فلتر الموسيقى» (Music Filter) جميع الأصوات محليًا بنسبة 100% على جهاز التلفزيون فقط. لا يتم تسجيل أو حفظ أو إرسال أي صوت عبر الإنترنت مطلقًا.**

- **لا تسجيل ولا رفع للصوت:** تتم معالجة الصوت لحظيًا في الذاكرة المؤقتة (إطارات مدتها 16 مللي ثانية) بواسطة نموذج ذكاء اصطناعي يعمل محليًا داخل التلفزيون ويُحذف فور تشغيله.
- **لا وصول للميكروفون:** رغم أن نظام Android 11+ يتطلب التصريح بصلاحية `RECORD_AUDIO` و`FOREGROUND_SERVICE_MICROPHONE` كي لا يكتم التقاط صوت التطبيقات في الخلفية، إلا أن **التطبيق لا يفتح ولا يستخدم ميكروفون التلفزيون أو الريموت أبدًا**.
- **لا تصوير للشاشة:** رغم أن نظام أندرويد يضع واجهة التقاط الصوت تحت إذن `MediaProjection`، إلا أن التطبيق لا ينشئ أي شاشة افتراضية ولا يقرأ أي بكسل من شاشة التلفزيون.
- **لا حسابات، لا إعلانات، لا تتبّع:** التطبيق مجاني ومفتوح المصدر بالكامل ولا يجمع أي بيانات استخدام أو معرّفات جهاز.
- **لا اتصال بالإنترنت في الخلفية:** أثناء الفلترة اليومية لا يجري التطبيق أي اتصال خارجي. تُستخدم الشبكة فقط عند الضغط يدويًا على **«التحقق من التحديثات»** (مع تحقق صارم من بصمة SHA-256)، أو مؤقتًا على الشبكة المنزلية المحلية (`:47815`) عند فتح شاشة **«اقتران QR عبر الهاتف»**، بالإضافة إلى المنافذ الداخلية على نفس التلفزيون فقط (`127.0.0.1:47812` و`127.0.0.1:47816`).
- **شفافية أوامر الإعداد المحلي والحذف الآمن:** بعد موافقتك لمرة واحدة على تصحيح الأخطاء المحلي، يمنح التطبيق نفسه صلاحيات التقاط الصوت المحلي (`PROJECT_MEDIA` و`RECORD_AUDIO`) واستثناء الخمول (`deviceidle whitelist`) والتشغيل التلقائي (`APP_AUTO_START`) — وفي وضع الاقتران اللاسلكي فقط يمنح `WRITE_SECURE_SETTINGS` ويضبط `adb_allowed_connection_time=0` (مع حفظ القيمة السابقة). عند استخدام **«الحذف الآمن»** يتم إيقاف المساعدين وحذف جميع الملفات المؤقتة وإزالة استثناء الخمول وإعادة `adb_allowed_connection_time` إلى قيمته الأصلية.
- **احترام سياسات التطبيقات:** يعتمد تصفية تطبيقات البث على سياسة الصوت لكل تطبيق؛ التطبيقات التي تمنع التقاط الصوت (`ALLOW_CAPTURE_BY_NONE`) لا يتم تجاوزها، ويتنحّى الفلتر تلقائيًا ليترك الصوت الطبيعي يعمل.

### شروط الاستخدام وإخلاء المسؤولية
- **برنامج مجاني ومفتوح المصدر («كما هو»):** يُوزَّع فلتر الموسيقى مجاناً بموجب رخصة MIT دون أي ضمانات من أي نوع، ويكون التثبيت والاستخدام على مسؤوليتك الشخصية.
- **تصفية فورية بأفضل جهد ممكن:** تعتمد جودة تقليل موسيقى الخلفية في الوقت الحقيقي على مزيج الصوت وسياسة التقاط الصوت لكل تطبيق وعتاد جهازك.
- **مشروع مستقل:** فلتر الموسيقى مشروع مجتمعي مستقل ولا يتبع Google أو Android TV أو أي شركة مصنّعة للتلفزيونات أو خدمة بث. الدعم الفني: `support@musicfilter.org` أو `https://musicfilter.org/support/`.
