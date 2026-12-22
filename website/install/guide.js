/* Interactive 3-Tab Visual TV Install Guide (Google TV 14 · AR RTL + EN LTR)
 * Automatically syncs videos & screenshots with website/i18n.js language wheel. */
(function () {
  var COPY = {
    ar: {
      osReady: "<bdi dir=\"ltr\">Google TV 14</bdi> · متوفر الآن",
      osNote: "فيديوهات حقيقية ١٠٨٠p صامتة · بدون كمبيوتر أو فلاشة",
      tabs: [
        { id: "tab-1", num: "١", title: "تثبيت التطبيق" },
        { id: "tab-2", num: "٢", title: "وضع المطوّر" },
        { id: "tab-3", num: "٣", title: "تشغيل الفلتر" }
      ],
      t1PlayTitle: "أولاً: ثبّت تطبيقي المساعدة من متجر Google Play على التلفزيون",
      t1PlayTag: "مرة واحدة فقط · مجانيان",
      t1PlayLead: "افتح متجر Google Play على تلفزيونك وثبّت هذين التطبيقين المجانيين (لتحميل وتثبيت التطبيق بالريموت وحده):",
      t1PlayShots: [
        { file: "t1-01-play-file-manager.webp", title: "١. مدير الملفات + (<bdi dir=\"ltr\">File Manager+</bdi>)", desc: "لفتح مجلد التحميلات وتثبيت ملف APK على التلفزيون (<bdi dir=\"ltr\">com.alphainventor.filemanager</bdi>)" },
        { file: "t1-02-play-tv-bro.webp", title: "٢. متصفح <bdi dir=\"ltr\">TV Bro Browser</bdi>", desc: "لفتح <bdi dir=\"ltr\">musicfilter.org</bdi> وتحميل ملف التطبيق مباشرة من التلفزيون (<bdi dir=\"ltr\">com.phlox.tvwebbrowser</bdi>)" }
      ],
      t1VidTitle: "ثانياً: تحميل وتثبيت فلتر الموسيقى (فيديو حقيقي + اللقطات)",
      t1VidTag: "فيديو ١٠٨٠p · 30fps · ١:٠١ د · صامت",
      t1VidLead: "افتح TV Bro ← ادخل إلى musicfilter.org ← حمّل {APK} ← افتح مدير الملفات + ← اسمح بالتثبيت ← اضغط تثبيت.",
      t1VidMeta: "<strong>تسجيل شاشة حقيقي (Google TV 14)</strong><span>متصفح TV Bro ← musicfilter.org ← مدير الملفات + ← تثبيت</span>",
      t1Shots: [
        { file: "t1-03-tvbro-download.webp", title: "١. تحميل APK من متصفح TV Bro", desc: "افتح musicfilter.org واضغط Download لتحميل {APK} (22 MB)." },
        { file: "t1-04-fm-downloads.webp", title: "٢. فتح «التحميلات» في مدير الملفات +", desc: "بعد منح صلاحية الملفات، افتح مجلد التحميلات واضغط على {APK}." },
        { file: "t1-05-unknown-apps.webp", title: "٣. السماح بتثبيت التطبيقات غير المعروفة", desc: "اضغط الإعدادات ← فعّل خيار «مدير الملفات +» للسماح بتثبيت التطبيقات." },
        { file: "t1-06-install-apk.webp", title: "٤. تثبيت «فلتر الموسيقى»", desc: "اضغط «تثبيت» ليظهر تطبيق فلتر الموسيقى فوراً ضمن تطبيقات التلفزيون." }
      ],
      t1AltSummary: "طرق بديلة للتثبيت (فلاشة USB بنظام FAT32 أو الإرسال من الهاتف)",

      t2Title: "تفعيل وضع المطوّر وتصحيح أخطاء USB",
      t2Tag: "فيديو ١٠٨٠p · 30fps · ٤٠ ث · لمرة واحدة",
      t2Lead: "افتح الإعدادات ← النظام ← لمحة ← اضغط OK سبع مرات على «إصدار نظام تشغيل Android TV» ← افتح «خيارات مطور البرامج» ← فعّل «تصحيح أخطاء USB».",
      t2VidMeta: "<strong>تسجيل شاشة حقيقي (Google TV 14)</strong><span>النظام ← لمحة ← ٧ ضغطات ← خيارات المطورين ← تصحيح أخطاء USB</span>",
      t2Shots: [
        { file: "t2-01-open-settings.webp", title: "١. الإعدادات ← النظام", desc: "افتح إعدادات Google TV واختر «النظام» ثم «لمحة»." },
        { file: "t2-02-build-7x.webp", title: "٢. اضغط OK ٧ مرات على «إصدار نظام التشغيل»", desc: "استمر بالضغط حتى تظهر رسالة «لقد أصبحت الآن مطور برامج!»." },
        { file: "t2-03-dev-options.webp", title: "٣. ارجع للنظام ← افتح «خيارات مطور البرامج»", desc: "اضغط زر الرجوع في الريموت وستجد قائمة «خيارات مطور البرامج» قد ظهرت." },
        { file: "t2-04-usb-debugging.webp", title: "٤. فعّل «تصحيح أخطاء USB»", desc: "شغّل «تصحيح أخطاء USB» (وعلى أجهزة Android 12–16 لاحظ «تصحيح الأخطاء اللاسلكي» أسفله مباشرة)." }
      ],
      t2WirelessNote: "<strong>ملاحظة لأجهزة Android TV / Google TV 12–16 (مثل Xiaomi Box S و Google TV Streamer):</strong> إذا كان تلفزيونك لا يقبل الربط المحلي عبر USB، فعّل «تصحيح الأخطاء اللاسلكي» الظاهر أسفل تصحيح USB مباشرة واستخدم الاقتران السريع بالهاتف (QR) في التبويب ٣.",

      t3Title: "تشغيل فلتر الموسيقى من داخل التطبيق",
      t3Tag: "فيديو ١٠٨٠p · 30fps · ٢٥ ث · يعمل تلقائياً بعد إعادة التشغيل",
      t3Lead: "افتح «فلتر الموسيقى» ← انتقل إلى «التجهيز» ← اضغط «ربط وتشغيل الفلتر الآن» ← ضع صح على «السماح دائماً» واضغط «سماح» ← تأكد من الشارة الخضراء.",
      t3VidMeta: "<strong>تسجيل شاشة حقيقي (Google TV 14)</strong><span>ربط وتشغيل الفلتر الآن ← السماح دائماً ← متصل · يزيل الموسيقى الآن</span>",
      t3Shots: [
        { file: "t3-01-setup-connect.webp", title: "١. التجهيز ← ربط وتشغيل الفلتر الآن", desc: "افتح تطبيق فلتر الموسيقى، انتقل لتبويب «التجهيز»، واضغط «ربط وتشغيل الفلتر الآن»." },
        { file: "t3-02-allow-popup.webp", title: "٢. السماح دائماً على نافذة التلفزيون", desc: "ضع صح على «السماح دائماً من هذا الكمبيوتر» ثم اضغط «سماح»." },
        { file: "t3-03-connected-green.webp", title: "٣. متصل · يعمل ويزيل الموسيقى الآن", desc: "تتحول الشارة العلوية للأخضر «متصل · يعمل» مع «يزيل الموسيقى الآن» و«كل الصلاحيات جاهزة»." }
      ],
      t3RouteBSummary: "المسار ب — الاقتران اللاسلكي عبر QR لأجهزة Android TV / Google TV 12–16",

      trTitle: "حل المشاكل الشائعة (لقطات وحلول فورية)",
      trTag: "٥ حلول سريعة",
      trLead: "أكثر المشاكل شيوعاً وكيفية حلها خلال ثوانٍ:",
      trShots: [
        { file: "t3-04-sound-pcm.webp", title: "الساوند بار / المسرح المنزلي: اضبط الصوت على Stereo PCM", desc: "العرض والصوت ← إعدادات الصوت المتقدمة ← اختيار الصيغ ← «بدون صيغ» حتى لا تتجاوز صيغ Dolby/DTS الفلتر." },
        { file: "t3-05-tools-selfcheck.webp", title: "فحص توافق وسرعة التلفزيون الصامت (٥ ثوانٍ)", desc: "الأدوات ← «فحص توافق وسرعة التلفزيون» للتحقق بصمت كامل من النظام وسرعة المعالج (K=1 أو K=4)." }
      ],
      fixes: [
        { t: "الساوند بار أو المسرح المنزلي لا يزال يشغّل الموسيقى", p: "افتح إعدادات التلفزيون ← الصوت ← إخراج الصوت الرقمي ← اختر Stereo PCM (أو «بدون صيغ: عدم استخدام الصوت المحيطي»)." },
        { t: "نافذة السماح لم تظهر أو علّقت", p: "افتح خيارات المطورين ← أطفئ «تصحيح أخطاء USB» ثم شغّله مجدداً ← ارجع لتطبيق فلتر الموسيقى واضغط «ربط وتشغيل الفلتر الآن»." },
        { t: "التلفزيون يمنع تصحيح USB المحلي (Android 12–16)", p: "استخدم «اقتران لاسلكي عبر QR» (المسار ب) على نفس شبكة Wi-Fi — وتأكد من بقاء Wi-Fi مفعّلاً حتى مع كيبل الإيثرنت." },
        { t: "توقف الفلتر بعد فصل سلك الكهرباء بالكامل", p: "افتح تطبيق فلتر الموسيقى مرة واحدة أو فعّل مفتاح «إزالة الموسيقى من التلفزيون»؛ بعدها يعود للعمل تلقائياً بعد كل إعادة تشغيل عادية." },
        { t: "لست متأكداً إن كان تلفزيوني سريعاً بما يكفي؟", p: "افتح الأدوات ← «فحص توافق وسرعة التلفزيون» — فحص صامت ١٠٠٪ لمدة ٥ ثوانٍ يختار الوضع الأنسب تلقائياً." }
      ]
    },
    en: {
      osReady: "Google TV 14 (Available Now)",
      osNote: "Real 1080p silent screen recordings · TV & remote only (no PC or USB)",
      tabs: [
        { id: "tab-1", num: "1", title: "Install APK" },
        { id: "tab-2", num: "2", title: "Developer Mode" },
        { id: "tab-3", num: "3", title: "Enable & Fix" }
      ],
      t1PlayTitle: "Part 1: Install the Two Free Helper Apps from Google Play",
      t1PlayTag: "One-Time · Free on Play Store",
      t1PlayLead: "Open Google Play Store on your TV and install these two free helper apps (so you can download and install with your TV remote alone):",
      t1PlayShots: [
        { file: "t1-01-play-file-manager.webp", title: "1. File Manager+", desc: "Browse Downloads and install the APK on your TV (com.alphainventor.filemanager)." },
        { file: "t1-02-play-tv-bro.webp", title: "2. TV Bro Browser", desc: "Visit musicfilter.org and download the APK right on your TV (com.phlox.tvwebbrowser)." }
      ],
      t1VidTitle: "Part 2: Download & Install Music Filter (Live Video + Screenshots)",
      t1VidTag: "1080p 30fps · 1:01 · Silent",
      t1VidLead: "Open TV Bro → visit musicfilter.org → download {APK} → open File Manager+ → allow Install unknown apps → tap Install.",
      t1VidMeta: "<strong>Real Screen Recording (Google TV 14)</strong><span>TV Bro → musicfilter.org → File Manager+ → Install</span>",
      t1Shots: [
        { file: "t1-03-tvbro-download.webp", title: "1. Download in TV Bro Browser", desc: "Visit musicfilter.org and press Download to save {APK} (22 MB)." },
        { file: "t1-04-fm-downloads.webp", title: "2. Open Downloads in File Manager+", desc: "Allow All files access, open Downloads, and select {APK}." },
        { file: "t1-05-unknown-apps.webp", title: "3. Allow Install Unknown Apps", desc: "Press Settings → toggle File Manager+ ON so it is allowed to install APKs." },
        { file: "t1-06-install-apk.webp", title: "4. Install Music Filter", desc: "Press Install so Music Filter appears immediately as an installed TV app." }
      ],
      t1AltSummary: "Alternative Install Methods (FAT32 USB Drive or Phone Transfer)",

      t2Title: "Enable Developer Mode & USB Debugging",
      t2Tag: "1080p 30fps · 0:40 · One-Time Setup",
      t2Lead: "Open TV Settings → System → About → press OK 7 times on Android TV OS build → open Developer options → turn USB debugging ON.",
      t2VidMeta: "<strong>Real Screen Recording (Google TV 14)</strong><span>System → About → 7× Build → Developer options → USB debugging</span>",
      t2Shots: [
        { file: "t2-01-open-settings.webp", title: "1. Settings → System", desc: "Open Google TV Settings, select System, then select About." },
        { file: "t2-02-build-7x.webp", title: "2. Press OK 7× on Android TV OS Build", desc: "Keep pressing OK until 'You are now a developer!' appears." },
        { file: "t2-03-dev-options.webp", title: "3. Back to System → Developer Options", desc: "Press Back to return to System and open Developer options." },
        { file: "t2-04-usb-debugging.webp", title: "4. Turn USB Debugging ON", desc: "Enable USB debugging (note Wireless debugging directly below for Android 12–16 Route B)." }
      ],
      t2WirelessNote: "<strong>Note for Android TV / Google TV 12–16 TVs & boxes (Xiaomi Box S, Google TV Streamer, etc.):</strong> If your device blocks local :5555 USB debugging, turn ON Wireless debugging right below USB debugging and use 10-second Phone QR Pairing (Route B) in Tab 3.",

      t3Title: "Enable Music Filter Inside the App",
      t3Tag: "1080p 30fps · 0:25 · Auto-Resumes on Reboot",
      t3Lead: "Open Music Filter → Set Up → press Connect & Start Filter → tick 'Always allow from this computer' → press Allow → confirm Green Connected.",
      t3VidMeta: "<strong>Real Screen Recording (Google TV 14)</strong><span>Connect & Start Filter → Always Allow → Green Connected</span>",
      t3Shots: [
        { file: "t3-01-setup-connect.webp", title: "1. Set Up → Connect & Start Filter", desc: "Open Music Filter, switch to Set Up, and press Connect & Start Filter." },
        { file: "t3-02-allow-popup.webp", title: "2. Approve the TV Popup", desc: "Tick 'Always allow from this computer' and press Allow." },
        { file: "t3-03-connected-green.webp", title: "3. Green Connected & Removing Music Live", desc: "Top pill turns Green ('Connected') with 'Removing Music Live' & 'All Permissions Granted'." }
      ],
      t3RouteBSummary: "Route B — Wireless Phone QR Pairing (Android TV / Google TV 12–16)",

      trTitle: "Troubleshooting & Quick Fixes",
      trTag: "5 Quick Fixes",
      trLead: "The 5 most common issues and their 10-second fixes:",
      trShots: [
        { file: "t3-04-sound-pcm.webp", title: "Soundbar / AVR: Set Stereo PCM", desc: "Display & Sound → Advanced sound settings → Select formats → None (prevents Dolby/DTS passthrough from bypassing the filter)." },
        { file: "t3-05-tools-selfcheck.webp", title: "Silent TV Hardware Self-Check (5 s)", desc: "Tools → TV Hardware Self-Check silently checks Android API, DynamicsProcessing HAL, and TV CPU speed (K=1 or K=4)." }
      ],
      fixes: [
        { t: "Soundbar / AVR still plays music", p: "TV Settings → Sound → Digital Audio Output → Stereo PCM (or Select formats → None: Never use surround sound)." },
        { t: "Allow popup never appeared or got stuck", p: "Open Developer options → toggle USB debugging OFF → ON → return to Music Filter and press Connect & Start Filter again." },
        { t: "TV blocks local USB Debugging (Android 12–16)", p: "Use Wireless QR Pairing (Route B) on Wi-Fi — leave Wi-Fi toggled ON in TV Network Settings even when using Ethernet." },
        { t: "Stopped after a full power unplug", p: "Open Music Filter once or flip 'Remove Music from TV' ON; afterwards it auto-resumes after normal TV reboots." },
        { t: "Unsure if your TV is fast enough?", p: "Open Tools → TV Hardware Self-Check — a 100% silent 5-second test that automatically chooses Low-Latency K=1 or Lite K=4." }
      ]
    }
  };

  var GUIDE_BASE = (function () {
    var scripts = document.getElementsByTagName("script");
    for (var s = scripts.length - 1; s >= 0; s--) {
      var raw = scripts[s].getAttribute("src") || "";
      if (/(^|\/)guide\.js(\?.*)?$/.test(raw)) {
        var abs = scripts[s].src || raw;
        return abs.replace(/guide\.js(\?.*)?$/, "");
      }
    }
    return "";
  })();

  var activeTab = "tab-1";
  var currentMediaLang = null;

  function mediaLang() {
    var l = (document.documentElement.lang || "ar").toLowerCase().split("-")[0];
    return l === "ar" ? "ar" : "en";
  }

  function apkFilename() {
    return (window.VOICEONLY_CONFIG && window.VOICEONLY_CONFIG.apkFilename) || "MusicFilter-TV-v2.3.3.apk";
  }

  function fillApk(str) {
    return String(str || "").replace(/\{APK\}/g, apkFilename());
  }

  function shotHtml(ml, s) {
    var src = GUIDE_BASE + "media/google-tv-14/" + ml + "/shots/" + s.file;
    var plainAlt = s.title.replace(/<[^>]+>/g, "");
    return '<figure class="shot-card">' +
      '<img src="' + src + '" alt="' + plainAlt.replace(/"/g, "&quot;") + '" decoding="async">' +
      '<figcaption><strong>' + fillApk(s.title) + '</strong><span>' + fillApk(s.desc) + '</span></figcaption>' +
      '</figure>';
  }

  function pauseAllVideos() {
    document.querySelectorAll(".guide-panel video").forEach(function (v) {
      try { v.pause(); } catch (e) {}
    });
  }

  function setText(id, txt) {
    var el = document.getElementById(id);
    if (el) el.textContent = txt;
  }
  function setHtml(id, html) {
    var el = document.getElementById(id);
    if (el) el.innerHTML = html;
  }

  function bindLightbox() {
    var lb = document.getElementById("guide-lightbox");
    var lbImg = document.getElementById("guide-lb-img");
    var lbCap = document.getElementById("guide-lb-cap");
    if (!lb || !lbImg) return;
    document.querySelectorAll(".shot-card img").forEach(function (img) {
      img.onclick = function () {
        lbImg.src = img.src;
        lbImg.alt = img.alt;
        var cap = img.closest("figure") && img.closest("figure").querySelector("figcaption");
        if (lbCap) lbCap.textContent = cap ? cap.textContent : img.alt;
        lb.classList.add("open");
      };
    });
  }

  function renderMedia(force) {
    var ml = mediaLang();
    if (!force && ml === currentMediaLang) return;
    currentMediaLang = ml;
    var c = COPY[ml];

    pauseAllVideos();
    setHtml("g-os-ready", c.osReady);
    setText("g-os-note", c.osNote);

    c.tabs.forEach(function (t) {
      setText("g-" + t.id + "-num", t.num);
      setText("g-" + t.id + "-title", t.title);
    });

    // Tab 1
    setText("g-t1-play-title", c.t1PlayTitle);
    setText("g-t1-play-tag", c.t1PlayTag);
    setText("g-t1-play-lead", c.t1PlayLead);
    setHtml("g-t1-play-shots", c.t1PlayShots.map(function (s) { return shotHtml(ml, s); }).join(""));
    setText("g-t1-vid-title", c.t1VidTitle);
    setText("g-t1-vid-tag", c.t1VidTag);
    setText("g-t1-vid-lead", fillApk(c.t1VidLead));
    setHtml("g-t1-vid-meta", c.t1VidMeta);
    setHtml("g-t1-shots", c.t1Shots.map(function (s) { return shotHtml(ml, s); }).join(""));
    setText("g-t1-alt-summary", c.t1AltSummary);

    // Tab 2
    setText("g-t2-title", c.t2Title);
    setText("g-t2-tag", c.t2Tag);
    setText("g-t2-lead", c.t2Lead);
    setHtml("g-t2-vid-meta", c.t2VidMeta);
    setHtml("g-t2-shots", c.t2Shots.map(function (s) { return shotHtml(ml, s); }).join(""));
    setHtml("g-t2-wireless-note", c.t2WirelessNote);

    // Tab 3
    setText("g-t3-title", c.t3Title);
    setText("g-t3-tag", c.t3Tag);
    setText("g-t3-lead", c.t3Lead);
    setHtml("g-t3-vid-meta", c.t3VidMeta);
    setHtml("g-t3-shots", c.t3Shots.map(function (s) { return shotHtml(ml, s); }).join(""));
    setText("g-t3-routeb-summary", c.t3RouteBSummary);

    // Troubleshooting
    setText("g-tr-title", c.trTitle);
    setText("g-tr-tag", c.trTag);
    setText("g-tr-lead", c.trLead);
    setHtml("g-tr-shots", c.trShots.map(function (s) { return shotHtml(ml, s); }).join(""));
    setHtml("g-tr-fixes", c.fixes.map(function (f) {
      return '<div class="fix-item"><strong>' + f.t + '</strong><p>' + f.p + '</p></div>';
    }).join(""));

    // Swap video sources + posters cleanly (?v=6 cache-busted for cross-faded app transitions)
    var vids = [
      { id: "g-vid-t1", src: GUIDE_BASE + "media/google-tv-14/" + ml + "/tab1-install-apk.mp4?v=6", poster: GUIDE_BASE + "media/google-tv-14/" + ml + "/shots/t1-03-tvbro-download.webp" },
      { id: "g-vid-t2", src: GUIDE_BASE + "media/google-tv-14/" + ml + "/tab2-developer-usb.mp4?v=6", poster: GUIDE_BASE + "media/google-tv-14/" + ml + "/shots/t2-02-build-7x.webp" },
      { id: "g-vid-t3", src: GUIDE_BASE + "media/google-tv-14/" + ml + "/tab3-enable-filter.mp4?v=6", poster: GUIDE_BASE + "media/google-tv-14/" + ml + "/shots/t3-03-connected-green.webp" }
    ];
    vids.forEach(function (v) {
      var el = document.getElementById(v.id);
      if (el) {
        el.poster = v.poster;
        if (el.getAttribute("src") !== v.src) {
          el.setAttribute("src", v.src);
          el.load();
        }
      }
    });

    bindLightbox();
  }

  function activateTab(id, focusBtn) {
    activeTab = id;
    pauseAllVideos();
    var btns = Array.prototype.slice.call(document.querySelectorAll('.guide-tab[role="tab"]'));
    var panels = Array.prototype.slice.call(document.querySelectorAll('.guide-panel[role="tabpanel"]'));
    btns.forEach(function (b) {
      var on = b.dataset.tab === id;
      b.classList.toggle("active", on);
      b.setAttribute("aria-selected", on ? "true" : "false");
      b.setAttribute("tabindex", on ? "0" : "-1");
      if (on && focusBtn) b.focus();
    });
    panels.forEach(function (p) {
      var on = p.id === id;
      p.classList.toggle("active", on);
      p.hidden = !on;
    });
  }

  function syncHash() {
    var h = (location.hash || "").toLowerCase();
    if (h === "#tab-1" || h === "#tab-2" || h === "#tab-3") {
      activateTab(h.slice(1), false);
    } else if (h === "#route-b" || h === "#routes") {
      activateTab("tab-3", false);
      var rb = document.getElementById("route-b-details");
      if (rb && h === "#route-b") {
        rb.open = true;
        rb.scrollIntoView({ behavior: "auto" });
      }
    } else if (h === "#route-a") {
      activateTab("tab-2", false);
    }
  }

  function init() {
    var btns = Array.prototype.slice.call(document.querySelectorAll('.guide-tab[role="tab"]'));
    btns.forEach(function (b, idx) {
      b.addEventListener("click", function () {
        activateTab(b.dataset.tab, false);
        if (history && history.replaceState) history.replaceState(null, "", "#" + b.dataset.tab);
      });
      b.addEventListener("keydown", function (e) {
        var rtl = document.documentElement.dir === "rtl";
        var nextIdx = null;
        if (e.key === "ArrowRight") nextIdx = (idx + (rtl ? -1 : 1) + btns.length) % btns.length;
        else if (e.key === "ArrowLeft") nextIdx = (idx + (rtl ? 1 : -1) + btns.length) % btns.length;
        else if (e.key === "Home") nextIdx = 0;
        else if (e.key === "End") nextIdx = btns.length - 1;
        if (nextIdx !== null) {
          e.preventDefault();
          activateTab(btns[nextIdx].dataset.tab, true);
        }
      });
    });

    var lb = document.getElementById("guide-lightbox");
    if (lb) {
      lb.addEventListener("click", function () { lb.classList.remove("open"); });
      document.addEventListener("keydown", function (e) {
        if (e.key === "Escape") lb.classList.remove("open");
      });
    }

    // Watch <html lang> changes triggered by website/i18n.js language wheel
    var obs = new MutationObserver(function () { renderMedia(false); });
    obs.observe(document.documentElement, { attributes: true, attributeFilter: ["lang", "dir"] });

    renderMedia(true);
    syncHash();
    window.addEventListener("hashchange", syncHash);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
