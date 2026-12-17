/* Interactive "Will It Work on My TV?" compatibility checker
 * Derived directly from docs/tv-compatibility-matrix.md (Tiers 1-4). */
(function () {
  var DEVICES = [
    // Tier 1 — Android TV / Google TV 10-12 (Route A)
    {
      id: "sony-atv12",
      tier: 1,
      brands: ["sony", "bravia", "سوني"],
      nameEn: "Sony BRAVIA (2020–2026 MediaTek — Android TV 10 / 12)",
      nameAr: "سوني BRAVIA (موديلات 2020–2026 — Android TV 10 / 12)",
      osEn: "Google TV / Android TV 10–12 (XH/AH, J/K/L, A95L, BRAVIA 5/7/8/9)",
      osAr: "Google TV / Android TV 10–12 (سلاسل J/K/L وBRAVIA 5/7/8/9)",
      routeEn: "Route A (Standard Local ADB :5555) — Verified live on Sony BRAVIA",
      routeAr: "المسار A (تصحيح الأخطاء المحلي :5555) — مُختبر فعليًا على سوني BRAVIA",
      notesEn: "Works out of the box with Low-Latency K=1 mode and survives reboots cleanly. Note: budget Realtek X75L / BRAVIA 2 / BRAVIA 3 on Android 14 use Route B (QR Pairing); pre-2020 Android 9 models need an HDMI box.",
      notesAr: "يعمل مباشرةً بوضع التأخير المنخفض (K=1) ويستعيد العمل تلقائيًا بعد إعادة التشغيل. ملاحظة: موديلات BRAVIA 2/3/X75L على Android 14 تستخدم المسار B (اقتران QR)، والموديلات الأقدم من 2020 على Android 9 تحتاج صندوق HDMI."
    },
    {
      id: "tcl-atv11",
      tier: 1,
      brands: ["tcl", "تي سي ال", "iffalcon"],
      nameEn: "TCL / iFFALCON (Google TV / Android TV 11–12)",
      nameAr: "TCL / iFFALCON (موديلات Google TV / Android TV 11–12)",
      osEn: "Google TV / Android TV 11–12 (C645/C745/C845, P/C/S-series)",
      osAr: "Google TV / Android TV 11–12 (سلاسل P/C/S وC645/C745/C845)",
      routeEn: "Route A (Standard :5555) — Verified live on TCL Android 11",
      routeAr: "المسار A (:5555) — مُختبر فعليًا على تلفزيون TCL",
      notesEn: "Works out of the box and survives reboots. If your 2024–2026 TCL updated to Android 14 (e.g., C6K/C7K/C8K or Pentonic v590+ OTA), choose Route B (Wireless Debugging QR Pairing) in v2.0.",
      notesAr: "يعمل مباشرةً ويستعيد العمل بعد إعادة التشغيل. إذا كان تلفزيونك محدّثًا إلى Android 14 (مثل C6K/C7K/C8K) فاستخدم المسار B (اقتران QR) المدمج في الإصدار 2.0."
    },
    {
      id: "skyworth-metz",
      tier: 1,
      brands: ["skyworth", "metz", "coocaa", "سكاي وورث"],
      nameEn: "Skyworth / Metz / Coocaa (Certified Google TV / Android TV 10–12)",
      nameAr: "Skyworth / Metz / Coocaa (موديلات Google TV / Android TV 10–12)",
      osEn: "Google TV / Android TV 10–12 (e.g., 32STD6500, SUE/Q-series)",
      osAr: "Google TV / Android TV 10–12",
      routeEn: "Route A (Standard :5555) — Lite K=4 + optional Low-RAM Guard",
      routeAr: "المسار A (:5555) — وضع Lite K=4 مع حماية الذاكرة الاختيارية",
      notesEn: "Works cleanly on certified Android/Google TV models. Budget Skyworth/Coocaa models running Coolita OS (Linux) are Tier 4 and require an HDMI Google TV box.",
      notesAr: "يعمل بسلاسة على الموديلات المعتمدة بنظام Google TV / Android TV. أما موديلات Coolita OS الاقتصادية فلا تدعم تطبيقات أندرويد وتحتاج صندوق HDMI."
    },
    {
      id: "gcc-googletv",
      tier: 1,
      brands: ["wansa", "nikai", "haier", "sharp", "impex", "dansat", "geepas", "arrow", "classpro", "jvc", "hitachi", "aiwa", "konka", "nobel", "sansui", "ونسا", "نيكاي", "هاير", "شارب", "امبكس"],
      nameEn: "Wansa / Nikai / Haier / Sharp / Impex / Dansat (Google TV / Android TV 11–12 SKUs)",
      nameAr: "Wansa / Nikai / Haier / Sharp / Impex / Dansat (نسخ Google TV 11–12)",
      osEn: "Certified Google TV / Android TV 11–12 (e.g., Wansa *OGT63/*PGT63, Nikai *NIKGOOGLE, Impex evoQ)",
      osAr: "نسخ Google TV المعتمدة (مثل Wansa *OGT63/*PGT63 وNikai *NIKGOOGLE وImpex evoQ)",
      routeEn: "Route A (Android 11–12) or Route B QR Pairing (2025–2026 Android 14 SKUs)",
      routeAr: "المسار A لنظام Android 11–12 أو المسار B (اقتران QR) لموديلات Android 14",
      notesEn: "Important: these brands sell multiple operating systems under the same brand name! Verify your TV says Google TV / Android TV in Settings → About. Models running webOS (e.g., Wansa *NWO*, Nikai *MEU4*, Impex Fiesta) or VIDAA cannot run natively (use an HDMI box).",
      notesAr: "مهم جدًا: هذه العلامات تبيع أنظمة مختلفة بنفس الاسم! تأكد من الإعدادات → حول (About) أن النظام هو Google TV أو Android TV. أما نسخ webOS (مثل Wansa *NWO* أو Nikai *MEU4* أو Impex Fiesta) فتحتاج صندوق HDMI."
    },
    {
      id: "shield-box11",
      tier: 1,
      brands: ["nvidia", "shield", "eq", "km7", "qvwi", "leap", "xiaomi stick", "nokia 8000", "tivo stream", "formuler", "ugoos", "انفيديا", "شيلد"],
      nameEn: "Nvidia Shield TV / Pro · EQ KM7 Plus · QVWi LEAP S3 · Xiaomi Stick 4K (1st Gen)",
      nameAr: "Nvidia Shield TV/Pro · EQ KM7 Plus · QVWi LEAP S3 · Xiaomi Stick 4K (الجيل 1)",
      osEn: "Android TV / Google TV 10–12 Streaming Boxes",
      osAr: "صناديق بث Android TV / Google TV 10–12",
      routeEn: "Route A (Standard :5555)",
      routeAr: "المسار A (:5555)",
      notesEn: "Works directly! Set box audio output to Stereo PCM (disable Dolby/DTS passthrough). Note: Nvidia Shield resets Network Debugging on full reboot (re-toggle once after power cycle).",
      notesAr: "يعمل مباشرةً! اضبط مخرج صوت الصندوق على Stereo PCM (أوقف Dolby/DTS Passthrough). ملاحظة: جهاز Nvidia Shield يوقف Network Debugging بعد فصل الكهرباء ويحتاج إعادة تفعيله."
    },

    // Tier 2 — Android TV / Google TV 14+ (Route B Wireless Debugging + QR Pairing)
    {
      id: "xiaomi-box-s3",
      tier: 2,
      brands: ["xiaomi", "mi box", "tv box s", "stick 4k 2nd", "redmi", "شاومي"],
      nameEn: "Xiaomi TV Box S (2nd / 3rd Gen) · Xiaomi Stick 4K (2nd Gen) · Xiaomi TV (Android 14)",
      nameAr: "Xiaomi TV Box S (الجيل الثاني والثالث) · Xiaomi Stick 4K (الجيل 2) · تلفزيون شاومي 14",
      osEn: "Google TV — Android TV 14",
      osAr: "Google TV — Android TV 14",
      routeEn: "Route B — Built-in Wireless Debugging + Phone QR Pairing (v2.0)",
      routeAr: "المسار B — تصحيح الأخطاء اللاسلكي مع اقتران QR عبر الهاتف (v2.0)",
      notesEn: "Fully supported in v2.0! Pair once with your phone via QR code; Voice Only auto-grants WRITE_SECURE_SETTINGS for unattended reboot recovery. Set audio output to Stereo PCM.",
      notesAr: "مدعوم بالكامل في الإصدار 2.0! اقترن مرة واحدة عبر رمز QR بالهاتف وسيستعيد التطبيق عمله تلقائيًا بعد كل إعادة تشغيل. تأكد من ضبط الصوت على Stereo PCM."
    },
    {
      id: "google-streamer",
      tier: 2,
      brands: ["google", "streamer", "chromecast", "onn", "walmart", "قوقل", "جوجل", "كروم كاست"],
      nameEn: "Google TV Streamer 4K · Chromecast with Google TV (Android 14) · Walmart Onn 4K / Pro / Plus",
      nameAr: "Google TV Streamer 4K · Chromecast with Google TV (14) · Walmart Onn 4K/Pro/Plus",
      osEn: "Google TV — Android TV 14 (32-bit armeabi-v7a fully bundled)",
      osAr: "Google TV — Android TV 14 (دعم كامل لمعالجات 32-bit و64-bit)",
      routeEn: "Route B — Wireless Debugging + Phone QR Pairing (v2.0)",
      routeAr: "المسار B — تصحيح الأخطاء اللاسلكي واقتران QR (v2.0)",
      notesEn: "Ethernet tip: on Android TV 14, Wireless Debugging shuts down if Wi-Fi is switched OFF — keep Wi-Fi toggled ON even while using an Ethernet cable! (Walmart Onn boxes require US-region initial activation once.)",
      notesAr: "تنبيه سلك الشبكة (Ethernet): في Android TV 14 يتعطل التصحيح اللاسلكي إذا أطفأت الـ Wi-Fi — اترك الـ Wi-Fi مُفعّلًا حتى أثناء استخدام سلك الإيثرنت."
    },
    {
      id: "atv14-tvs",
      tier: 2,
      brands: ["tcl 14", "sony 14", "bravia 2", "bravia 3", "x75l", "philips", "mecool", "homatics", "thomson", "strong", "فيليبس"],
      nameEn: "Android TV 14 TVs & Boxes (TCL C6K/C7K/C8K · Sony BRAVIA 2/3/X75L · Philips OLED809+/9xx · Homatics/Mecool/Thomson)",
      nameAr: "تلفزيونات وصناديق Android TV 14 (TCL الحديثة · Sony BRAVIA 2/3 · Philips OLED · Homatics/Mecool)",
      osEn: "Google TV — Android TV 14 / 15 / 16",
      osAr: "Google TV — Android TV 14 / 15 / 16",
      routeEn: "Route B — Wireless Debugging + Phone QR Pairing (v2.0)",
      routeAr: "المسار B — تصحيح الأخطاء اللاسلكي واقتران QR (v2.0)",
      notesEn: "Use Route B QR Pairing in v2.0. Leave Wi-Fi toggled ON if using Ethernet. Note: entry/mid Philips TVs (PUS/PML/OLED760) run Titan OS (Tier 4), not Google TV.",
      notesAr: "استخدم المسار B (اقتران QR) في الإصدار 2.0، واترك الـ Wi-Fi مُفعّلًا عند استخدام الإيثرنت. ملاحظة: موديلات Philips الاقتصادية تعمل بنظام Titan OS وتحتاج صندوق HDMI."
    },

    // Tier 3 — Special Android-based cases
    {
      id: "firetv-os8",
      tier: 3,
      brands: ["amazon", "fire", "firestick", "fire tv", "panasonic z95", "فاير", "امازون", "باناسونيك"],
      nameEn: "Amazon Fire TV Stick 4K / Max (2nd Gen, Fire OS 8) & Fire OS 8 TVs",
      nameAr: "Amazon Fire TV Stick 4K / Max (الجيل 2 — Fire OS 8) وتلفزيونات Fire OS 8",
      osEn: "Fire OS 8 (Android 10/11) — Local ADB Blocked by Amazon",
      osAr: "Fire OS 8 — أمازون أغلقت التصحيح المحلي داخل الجهاز",
      routeEn: "Not recommended for remote-only setup (Amazon blocked 127.0.0.1 ADB in Feb 2024)",
      routeAr: "غير موصى به للتشغيل التلقائي (حظرت أمازون ADB المحلي منذ فبراير 2024)",
      notesEn: "Fire OS 8 blocks on-device local ADB (CVE-2024-27350), so automatic remote-only setup cannot run without an external PC/phone ADB helper after every reboot. Older Fire OS 6/7 sticks and 2025–2026 Vega OS sticks cannot run Voice Only at all. Switch to a Google TV box (e.g., Xiaomi TV Box S 3rd Gen).",
      notesAr: "يحظر نظام Fire OS 8 الاتصال المحلي بـ ADB داخل الجهاز، لذا لا يمكن التفعيل التلقائي بالريموت فقط. أما أجهزة Fire OS 6/7 وأجهزة Vega OS الجديدة فلا تدعم التطبيق إطلاقًا. الحل الأفضل هو صندوق Google TV مثل Xiaomi TV Box S (الجيل 3)."
    },
    {
      id: "aosp-budget",
      tier: 3,
      brands: ["aosp", "krypton", "super general", "aftron", "elekta", "star track", "general gold", "kmc", "x96", "t95", "mxq", "tanix", "huawei", "harmony", "سوبر جنرال", "كريبتون", "اليكتا", "هواوي"],
      nameEn: "Uncertified Budget Android TVs / Generic Boxes (Impex Gloria, Krypton, Super General, X96/T95, HarmonyOS 2–4)",
      nameAr: "تلفزيونات أندرويد الاقتصادية غير المعتمدة (Impex Gloria، Krypton، Super General، X96/T95، HarmonyOS 2–4)",
      osEn: "Uncertified AOSP Android (varies widely)",
      osAr: "نظام أندرويد غير معتمد (تختلف المواصفات بشكل كبير)",
      routeEn: "Test with v2.0 Built-in Hardware Self-Check first",
      routeAr: "اختبره أولًا بالفحص التلقائي المدمج في الإصدار 2.0",
      notesEn: "Many budget AOSP TVs advertise 'Android 13/14' while actually running Android 9 (API 28), or omit the DynamicsProcessing audio HAL or have only 1 GB RAM. Install Voice Only v2.0 — its 5-second Self-Check tells you immediately whether your TV passes or needs an HDMI Google TV box.",
      notesAr: "كثير من التلفزيونات الاقتصادية تعرض Android 13/14 شكليًا بينما النظام الحقيقي Android 9 أو ينقصه مكوّن DynamicsProcessing أو معالجها بطيء. ثبّت الإصدار 2.0 وسيخبرك الفحص التلقائي خلال 5 ثوانٍ إن كان يعمل أم يحتاج صندوق HDMI."
    },

    // Tier 4 — Non-Android OSes + Android <= 9 (100% Solvable via HDMI Box)
    {
      id: "samsung-tizen",
      tier: 4,
      brands: ["samsung", "tizen", "سامسونج", "تيزن"],
      nameEn: "Samsung Smart TV (All Models — Tizen OS)",
      nameAr: "تلفزيونات سامسونج (جميع الموديلات — نظام Tizen)",
      osEn: "Samsung Tizen OS (Non-Android)",
      osAr: "نظام Tizen (ليس أندرويد)",
      routeEn: "Cannot install natively — 100% solvable with an HDMI Google TV box!",
      routeAr: "لا يمكن التثبيت مباشرةً — يُحلّ بنسبة 100% بصندوق Google TV عبر HDMI!",
      notesEn: "Samsung TVs do not run Android apps. Plug a Xiaomi TV Box S (3rd Gen) or Google TV Streamer into any HDMI port, turn ON Anynet+ (HDMI-CEC) for one-remote control, and set Digital Output Audio Format to PCM.",
      notesAr: "تلفزيونات سامسونج لا تشغّل تطبيقات أندرويد. وصّل صندوق Xiaomi TV Box S (الجيل 3) أو Google TV Streamer في منفذ HDMI، وفعّل Anynet+ للتحكم بريموت واحد، واضبط إخراج الصوت الرقمي على PCM."
    },
    {
      id: "lg-webos",
      tier: 4,
      brands: ["lg", "webos", "ال جي", "إل جي", "ويب او اس"],
      nameEn: "LG Smart TV & webOS Hub TVs (Wansa *NWO*, Nikai *MEU4*, Impex Fiesta, ClassPro *WOS*)",
      nameAr: "تلفزيونات LG وتلفزيونات webOS Hub (مثل Wansa *NWO* وNikai *MEU4* وImpex Fiesta)",
      osEn: "LG webOS (Non-Android)",
      osAr: "نظام webOS (ليس أندرويد)",
      routeEn: "Cannot install natively — 100% solvable with an HDMI Google TV box!",
      routeAr: "لا يمكن التثبيت مباشرةً — يُحلّ بنسبة 100% بصندوق Google TV عبر HDMI!",
      notesEn: "webOS cannot run Android APKs. Plug an affordable Google TV box into HDMI, enable Simplink (HDMI-CEC) on your LG TV, and set Digital Sound Out to PCM.",
      notesAr: "نظام webOS لا يشغّل ملفات APK. وصّل صندوق Google TV في منفذ HDMI، وفعّل Simplink (HDMI-CEC) واضبط مخرج الصوت الرقمي على PCM."
    },
    {
      id: "hisense-vidaa",
      tier: 4,
      brands: ["hisense", "vidaa", "toshiba", "هايسنس", "توشيبا", "فيدا"],
      nameEn: "Hisense & Toshiba TVs (VIDAA OS — GCC / EU / Global)",
      nameAr: "تلفزيونات هايسنس وتوشيبا (نظام VIDAA المنتشر في الخليج وأوروبا)",
      osEn: "VIDAA OS (Linux — Non-Android)",
      osAr: "نظام VIDAA (لينكس — ليس أندرويد)",
      routeEn: "Cannot install natively — 100% solvable with an HDMI Google TV box!",
      routeAr: "لا يمكن التثبيت مباشرةً — يُحلّ بنسبة 100% بصندوق Google TV عبر HDMI!",
      notesEn: "Most Hisense and Toshiba TVs sold in Kuwait/GCC/EU run VIDAA OS, not Android TV. (Rare US/flagship Google TV SKUs work as Tier 1 — check Settings → About.) For VIDAA TVs, plug in a Google TV HDMI box + enable CEC & PCM.",
      notesAr: "معظم تلفزيونات هايسنس وتوشيبا في الخليج وأوروبا تعمل بنظام VIDAA وليس أندرويد (إلا بعض النسخ النادرة بنظام Google TV). للتشغيل على VIDAA وصّل صندوق Google TV عبر HDMI مع تفعيل CEC وPCM."
    },
    {
      id: "other-non-android",
      tier: 4,
      brands: ["apple", "tvos", "roku", "titan", "tivo", "vizio", "coolita", "whale", "vega", "xumo", "android 9", "android 8", "ابل", "روكو"],
      nameEn: "Apple TV (tvOS) · Roku TV · Philips Titan OS · TiVo OS · Vizio · Coolita · Vega OS · Android TV ≤ 9",
      nameAr: "Apple TV · Roku · Philips Titan OS · TiVo OS · Vizio · Coolita · Vega OS · Android TV 9 وأقدم",
      osEn: "Non-Android OS or Android API ≤ 28 (lacks AudioPlaybackCapture)",
      osAr: "أنظمة غير أندرويد أو أندرويد 9 وأقدم (لا يدعم التقاط الصوت)",
      routeEn: "Cannot install natively — use an HDMI Google TV box on any TV!",
      routeAr: "لا يمكن التثبيت مباشرةً — استخدم صندوق Google TV عبر HDMI على أي تلفزيون!",
      notesEn: "Android's AudioPlaybackCapture API was introduced in Android 10 (API 29). Any non-Android TV or older Android 7/8/9 TV becomes 100% compatible the moment you plug a Google TV streaming box into an HDMI port.",
      notesAr: "ميزة التقاط الصوت في أندرويد تبدأ من Android 10 (API 29) فقط. أي تلفزيون غير أندرويد أو قديم يصبح متوافقًا 100% فور توصيل صندوق بث Google TV في منفذ HDMI."
    }
  ];

  function renderVerdict(item) {
    var box = document.getElementById("checker-result");
    if (!box) return;
    var ar = window.VoiceOnlyI18n && window.VoiceOnlyI18n.getLang() === "ar";
    if (!item) {
      box.className = "verdict";
      box.innerHTML = ar
        ? "<p>اختر علامة تلفزيونك أو ابحث بالاسم أعلاه لمعرفة التوافق وطريقة التثبيت المناسبة فورًا.</p>"
        : "<p>Select your TV / streaming box or search by brand above to see compatibility and the exact setup path.</p>";
      return;
    }

    var badgeMap = {
      1: ar ? "✅ المستوى 1 — يعمل مباشرةً (المسار A)" : "✅ Tier 1 — Works Out of the Box (Route A)",
      2: ar ? "🔵 المستوى 2 — يعمل مع الإصدار 2.0 (اقتران QR اللاسلكي)" : "🔵 Tier 2 — Works with v2.0 (Wireless QR Pairing)",
      3: ar ? "⚠️ المستوى 3 — حالة خاصة / يتطلب الفحص التلقائي" : "⚠️ Tier 3 — Special Case / Verify with Self-Check",
      4: ar ? "🔌 المستوى 4 — لا يعمل مباشرةً (يُحلّ 100% بصندوق HDMI!)" : "🔌 Tier 4 — Not Native (100% Solvable via HDMI Box!)"
    };

    var hdmiHtml = "";
    if (item.tier === 4 || item.id === "firetv-os8") {
      hdmiHtml = ar
        ? '<div class="box-picks"><strong>أفضل صناديق Google TV عبر HDMI (تعمل على أي تلفزيون):</strong>' +
          '<ul class="step-list">' +
          '<li><strong>Xiaomi TV Box S (الجيل الثالث، 2025)</strong> — أفضل قيمة في الكويت والخليج (Android 14، يدعم v2.0 بالكامل).</li>' +
          '<li><strong>Google TV Streamer 4K</strong> — الخيار الرائد (4GB RAM، Android 14، يدعم v2.0 بالكامل).</li>' +
          '<li><strong>EQ KM7 Plus / QVWi LEAP S3</strong> — متوفرة محليًا في الكويت (Google TV 11/14).</li>' +
          '<li><strong>Walmart Onn 4K / 4K Plus / 4K Pro</strong> — اقتصادي عالميًا (تنبيه: يحتاج تفعيلًا أوليًا بمنطقة أمريكا).</li>' +
          '</ul><p><strong>إعداد ريموت واحد:</strong> فعّل HDMI-CEC واضبط الصوت في الصندوق والتلفزيون على <strong>Stereo PCM</strong>.</p></div>'
        : '<div class="box-picks"><strong>Best HDMI Google TV Box Picks (Works on Any TV Ever Made):</strong>' +
          '<ul class="step-list">' +
          '<li><strong>Xiaomi TV Box S (3rd Gen, 2025)</strong> — Best value across Kuwait/GCC &amp; globally (Android 14, full v2.0 support).</li>' +
          '<li><strong>Google TV Streamer 4K</strong> — Flagship pick (4 GB RAM, Android 14, full v2.0 support).</li>' +
          '<li><strong>Walmart Onn 4K / 4K Plus / 4K Pro</strong> — $20–$50 US budget pick (note: US initial activation lock).</li>' +
          '<li><strong>EQ KM7 Plus / QVWi LEAP S3</strong> — Stocked locally in Kuwait/GCC (Google TV 11/14).</li>' +
          '</ul><p><strong>One-remote tip:</strong> Enable HDMI-CEC (Anynet+ / Simplink) and set both box &amp; TV audio output to <strong>Stereo PCM</strong>.</p></div>';
    }

    var installCta = item.tier <= 2
      ? '<p style="margin-top:12px"><a class="btn btn-primary" href="install/#' + (item.tier === 2 ? 'route-b' : 'route-a') + '">' +
        (ar ? (item.tier === 2 ? 'افتح دليل التثبيت (المسار B — اقتران QR)' : 'افتح دليل التثبيت (المسار A)')
            : (item.tier === 2 ? 'Open Install Guide (Route B — QR Pairing)' : 'Open Install Guide (Route A)')) +
        '</a></p>'
      : '';

    box.className = "verdict tier" + item.tier;
    box.innerHTML =
      '<div class="pill-row" style="margin-bottom:8px"><span class="pill">' + badgeMap[item.tier] + '</span></div>' +
      '<h3>' + (ar ? item.nameAr : item.nameEn) + '</h3>' +
      '<p><strong>' + (ar ? 'النظام: ' : 'OS: ') + '</strong>' + (ar ? item.osAr : item.osEn) + '</p>' +
      '<p><strong>' + (ar ? 'طريقة التشغيل: ' : 'Setup Path: ') + '</strong>' + (ar ? item.routeAr : item.routeEn) + '</p>' +
      '<p>' + (ar ? item.notesAr : item.notesEn) + '</p>' +
      hdmiHtml + installCta;
  }

  function updateSearchStatus(count, query, announceOnly) {
    var statusEl = document.getElementById("checker-status");
    if (!statusEl) return;
    var ar = window.VoiceOnlyI18n && window.VoiceOnlyI18n.getLang() === "ar";
    if (!query) {
      statusEl.textContent = announceOnly
        ? ""
        : (ar ? ("يعرض جميع الفئات المدعومة (" + count + ")") : ("Showing all " + count + " TV & box categories"));
      return;
    }
    if (count === 0) {
      statusEl.textContent = ar
        ? "لا توجد نتائج مطابقة — جرّب اسم الشركة (مثل Sony أو Samsung أو Xiaomi)"
        : "No matching TVs found — try a brand name (e.g., Sony, Samsung, Xiaomi)";
    } else if (count === 1) {
      statusEl.textContent = ar ? "نتيجة واحدة مطابقة" : "1 matching TV / box category";
    } else {
      statusEl.textContent = ar ? (count + " نتائج مطابقة") : (count + " matching TV / box categories");
    }
  }

  function populateSelect(filterText, userTriggered) {
    var sel = document.getElementById("tv-select");
    if (!sel) return;
    var ar = window.VoiceOnlyI18n && window.VoiceOnlyI18n.getLang() === "ar";
    var q = (filterText || "").trim().toLowerCase();
    var prev = sel.value;
    var matches = DEVICES.filter(function (d) {
      if (!q) return true;
      var hay = (d.nameEn + " " + d.nameAr + " " + d.osEn + " " + d.osAr + " " + d.brands.join(" ")).toLowerCase();
      return hay.indexOf(q) !== -1;
    });
    sel.innerHTML = "";
    updateSearchStatus(matches.length, q, !userTriggered && !q);
    if (!matches.length) {
      var opt0 = document.createElement("option");
      opt0.value = "";
      opt0.textContent = ar ? "لم يتم العثور على طراز مطابق — جرّب اسم الشركة (مثل Sony أو Samsung)" : "No exact match — try brand name (e.g., Sony, Samsung, Xiaomi)";
      sel.appendChild(opt0);
      renderVerdict(null);
      return;
    }
    matches.forEach(function (d) {
      var o = document.createElement("option");
      o.value = d.id;
      o.textContent = ar ? d.nameAr : d.nameEn;
      sel.appendChild(o);
    });
    var chosen = matches.find(function (d) { return d.id === prev; }) || matches[0];
    sel.value = chosen.id;
    renderVerdict(chosen);
  }

  document.addEventListener("DOMContentLoaded", function () {
    var search = document.getElementById("tv-search");
    var sel = document.getElementById("tv-select");
    if (!sel) return;
    populateSelect("", false);
    if (search) {
      search.addEventListener("input", function () { populateSelect(search.value, true); });
    }
    sel.addEventListener("change", function () {
      var found = DEVICES.find(function (d) { return d.id === sel.value; });
      renderVerdict(found || null);
    });
    window.addEventListener("voiceonly:langchange", function () {
      populateSelect(search ? search.value : "", false);
    });
  });
})();
