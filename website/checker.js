/* Interactive "Will It Work on My TV?" compatibility checker
 * Fully localized across all 20 languages via window.VoiceOnlyI18n. */
(function () {
  var DEVICES = [
    {
      id: "sony-atv12",
      tier: 1,
      brands: ["sony", "bravia", "سوني", "сони", "索尼", "ソニー", "소니"],
      name: "Sony BRAVIA (2020–2026 MediaTek — Android TV 10 / 12)",
      os: "Google TV / Android TV 10–12 (XH/AH, J/K/L, A95L, BRAVIA 5/7/8/9)",
      route: "Route A (Standard Local ADB :5555) — Verified live on Sony BRAVIA",
      notes: "Works out of the box with Low-Latency K=1 mode and survives reboots cleanly. Budget Realtek X75L / BRAVIA 2 / BRAVIA 3 on Android 14 use Route B (QR Pairing); pre-2020 Android 9 models need an HDMI box."
    },
    {
      id: "tcl-atv11",
      tier: 1,
      brands: ["tcl", "تي سي ال", "iffalcon", "تيسيل"],
      name: "TCL / iFFALCON (Google TV / Android TV 11–12)",
      os: "Google TV / Android TV 11–12 (C645/C745/C845, P/C/S-series)",
      route: "Route A (Standard :5555) — Verified live on TCL Android 11",
      notes: "Works out of the box and survives reboots. If your 2024–2026 TCL updated to Android 14 (e.g., C6K/C7K/C8K or Pentonic v590+ OTA), choose Route B (Wireless Debugging QR Pairing) in v2.3.1."
    },
    {
      id: "skyworth-metz",
      tier: 1,
      brands: ["skyworth", "metz", "coocaa", "سكاي وورث", "创维"],
      name: "Skyworth / Metz / Coocaa (Certified Google TV / Android TV 10–12)",
      os: "Google TV / Android TV 10–12 (e.g., 32STD6500, SUE/Q-series)",
      route: "Route A (Standard :5555) — Lite K=4 + optional Low-RAM Guard",
      notes: "Works cleanly on certified Android/Google TV models. Budget Skyworth/Coocaa models running Coolita OS (Linux) are Tier 4 and require an HDMI Google TV box."
    },
    {
      id: "gcc-googletv",
      tier: 1,
      brands: ["wansa", "nikai", "haier", "sharp", "impex", "dansat", "geepas", "arrow", "classpro", "jvc", "hitachi", "aiwa", "konka", "nobel", "sansui", "ونسا", "نيكاي", "هاير", "شارب", "امبكس", "海尔", "夏普", "シャープ"],
      name: "Haier / Sharp / Wansa / Nikai / Impex / JVC (Google TV / Android TV 11–12)",
      os: "Certified Google TV / Android TV 11–12 SKUs",
      route: "Route A (Android 11–12) or Route B QR Pairing (2025–2026 Android 14 SKUs)",
      notes: "Important: these brands sell multiple operating systems under the same name. Verify your TV says Google TV or Android TV in Settings → About. Models running webOS or VIDAA cannot run natively (use an HDMI box)."
    },
    {
      id: "shield-box11",
      tier: 1,
      brands: ["nvidia", "shield", "eq", "km7", "qvwi", "leap", "xiaomi stick", "nokia 8000", "tivo stream", "formuler", "ugoos", "انفيديا", "شيلد"],
      name: "Nvidia Shield TV / Pro · EQ KM7 Plus · QVWi LEAP S3 · Xiaomi Stick 4K (1st Gen)",
      os: "Android TV / Google TV 10–12 Streaming Boxes",
      route: "Route A (Standard :5555)",
      notes: "Works directly. Set box audio output to Stereo PCM (disable Dolby/DTS passthrough). Note: Nvidia Shield resets Network Debugging on full power cycle (re-toggle once after unplugging)."
    },
    {
      id: "xiaomi-box-s3",
      tier: 2,
      brands: ["xiaomi", "mi box", "tv box s", "stick 4k 2nd", "redmi", "شاومي", "сяоми", "小米", "샤오미"],
      name: "Xiaomi TV Box S (2nd / 3rd Gen) · Xiaomi Stick 4K (2nd Gen) · Xiaomi TV (Android 14)",
      os: "Google TV — Android TV 14",
      route: "Route B — Built-in Wireless Debugging + Phone QR Pairing (v2.3.1)",
      notes: "Fully supported in v2.3.1. Pair once with your phone via QR code; Music Filter auto-grants WRITE_SECURE_SETTINGS for unattended reboot recovery. Set audio output to Stereo PCM."
    },
    {
      id: "google-streamer",
      tier: 2,
      brands: ["google", "streamer", "chromecast", "onn", "walmart", "قوقل", "جوجل", "كروم كاست", "гугл", "谷歌", "グーグル", "구글"],
      name: "Google TV Streamer 4K · Chromecast with Google TV (Android 14) · Walmart Onn 4K / Pro / Plus",
      os: "Google TV — Android TV 14 (32-bit & 64-bit fully bundled)",
      route: "Route B — Wireless Debugging + Phone QR Pairing (v2.3.1)",
      notes: "Ethernet tip: on Android TV 14, Wireless Debugging shuts down if Wi-Fi is switched OFF — keep Wi-Fi toggled ON even while using an Ethernet cable. (Walmart Onn boxes require US-region initial activation once.)"
    },
    {
      id: "atv14-tvs",
      tier: 2,
      brands: ["tcl 14", "sony 14", "bravia 2", "bravia 3", "x75l", "philips", "mecool", "homatics", "thomson", "strong", "فيليبس", "филипс", "飞利浦"],
      name: "Android TV 14 TVs & Boxes (TCL C6K/C7K/C8K · Sony BRAVIA 2/3/X75L · Philips OLED · Homatics/Mecool)",
      os: "Google TV — Android TV 14 / 15 / 16",
      route: "Route B — Wireless Debugging + Phone QR Pairing (v2.3.1)",
      notes: "Use Route B QR Pairing in v2.3.1. Leave Wi-Fi toggled ON if using Ethernet. Note: entry/mid Philips TVs (PUS/PML/OLED760) run Titan OS (Tier 4), not Google TV."
    },
    {
      id: "firetv-os8",
      tier: 3,
      brands: ["amazon", "fire", "firestick", "fire tv", "panasonic z95", "فاير", "امازون", "باناسونيك"],
      name: "Amazon Fire TV Stick 4K / Max (2nd Gen, Fire OS 8) & Fire OS 8 TVs",
      os: "Fire OS 8 (Android 10/11) — Local ADB Blocked by Amazon",
      route: "Not recommended for remote-only setup (Amazon blocked 127.0.0.1 ADB in Feb 2024)",
      notes: "Fire OS 8 blocks on-device local ADB, so automatic remote-only setup cannot run without an external PC/phone ADB helper after every reboot. Older Fire OS 6/7 sticks and Vega OS sticks cannot run it at all. Switch to a Google TV box."
    },
    {
      id: "aosp-budget",
      tier: 3,
      brands: ["aosp", "krypton", "super general", "aftron", "elekta", "star track", "general gold", "kmc", "x96", "t95", "mxq", "tanix", "huawei", "harmony", "سوبر جنرال", "كريبتون", "اليكتا", "هواوي", "华为"],
      name: "Uncertified Budget Android TVs / Generic Boxes (X96/T95, HarmonyOS 2–4, Generic AOSP)",
      os: "Uncertified AOSP Android (varies widely)",
      route: "Test with v2.3.1 Built-in Hardware Self-Check first",
      notes: "Many budget AOSP TVs advertise Android 13/14 while actually running Android 9 (API 28), or omit the DynamicsProcessing audio HAL. Install v2.3.1 — its 5-second silent Self-Check tells you immediately if your TV passes or needs an HDMI box."
    },
    {
      id: "samsung-tizen",
      tier: 4,
      brands: ["samsung", "tizen", "سامسونج", "تيزن", "самсунг", "三星", "サムスン", "삼성"],
      name: "Samsung Smart TV (All Models — Tizen OS)",
      os: "Samsung Tizen OS (Non-Android)",
      route: "Cannot install natively — 100% solvable with an HDMI Google TV box!",
      notes: "Samsung TVs do not run Android apps. Plug a Xiaomi TV Box S (3rd Gen) or Google TV Streamer into any HDMI port, turn ON Anynet+ (HDMI-CEC) for one-remote control, and set Digital Output Audio Format to PCM."
    },
    {
      id: "lg-webos",
      tier: 4,
      brands: ["lg", "webos", "ال جي", "إل جي", "ويب او اس", "элджи", "엘지"],
      name: "LG Smart TV & webOS Hub TVs (All webOS Models)",
      os: "LG webOS (Non-Android)",
      route: "Cannot install natively — 100% solvable with an HDMI Google TV box!",
      notes: "webOS cannot run Android APKs. Plug an affordable Google TV box into HDMI, enable Simplink (HDMI-CEC) on your LG TV, and set Digital Sound Out to PCM."
    },
    {
      id: "hisense-vidaa",
      tier: 4,
      brands: ["hisense", "vidaa", "toshiba", "هايسنس", "توشيبا", "فيدا", "хайсенс", "海信", "東芝", "ハイセンス"],
      name: "Hisense & Toshiba TVs (VIDAA OS — International)",
      os: "VIDAA OS (Linux — Non-Android)",
      route: "Cannot install natively — 100% solvable with an HDMI Google TV box!",
      notes: "Most international Hisense and Toshiba TVs run VIDAA OS rather than Android TV. (Some North American / flagship Google TV SKUs work as Tier 1 — check Settings → About.) For VIDAA TVs, plug in a Google TV HDMI box + enable CEC & PCM."
    },
    {
      id: "other-non-android",
      tier: 4,
      brands: ["apple", "tvos", "roku", "titan", "tivo", "vizio", "coolita", "whale", "vega", "xumo", "android 9", "android 8", "ابل", "روكو"],
      name: "Apple TV (tvOS) · Roku TV · Philips Titan OS · TiVo OS · Vizio · Coolita · Vega OS · Android TV ≤ 9",
      os: "Non-Android OS or Android API ≤ 28 (lacks AudioPlaybackCapture)",
      route: "Cannot install natively — use an HDMI Google TV box on any TV!",
      notes: "Android's AudioPlaybackCapture API was introduced in Android 10 (API 29). Any non-Android TV or older Android 7/8/9 TV becomes 100% compatible the moment you plug a Google TV streaming box into an HDMI port."
    }
  ];

  function tr(key, fallback) {
    return (window.VoiceOnlyI18n && window.VoiceOnlyI18n.t)
      ? window.VoiceOnlyI18n.t(key, fallback)
      : fallback;
  }

  function devField(item, field) {
    return tr("checker.dev." + item.id + "." + field, item[field]);
  }

  function escHtml(s) {
    return String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
  }

  function renderVerdict(item) {
    var box = document.getElementById("checker-result");
    if (!box) return;
    if (!item) {
      box.className = "verdict";
      box.innerHTML = "<p>" + escHtml(tr("checker.empty", "Select your TV / streaming box or search by brand above to see compatibility and the exact setup path.")) + "</p>";
      return;
    }

    var badgeMap = {
      1: { cls: "green", text: tr("checker.tier1Badge", "Tier 1 — Works Out of the Box (Route A)") },
      2: { cls: "blue",  text: tr("checker.tier2Badge", "Tier 2 — Works with v2.3.1 (Wireless QR Pairing)") },
      3: { cls: "amber", text: tr("checker.tier3Badge", "Tier 3 — Special Case / Verify with Self-Check") },
      4: { cls: "coral", text: tr("checker.tier4Badge", "Tier 4 — Not Native (100% Solvable via HDMI Box!)") }
    };
    var badge = badgeMap[item.tier] || { cls: "", text: "" };

    var hdmiHtml = "";
    if (item.tier === 4 || item.id === "firetv-os8") {
      hdmiHtml =
        '<div class="box-picks"><strong>' + escHtml(tr("checker.hdmiTitle", "Best HDMI Google TV Box Picks (Works on Any TV Ever Made):")) + '</strong>' +
        '<ul class="step-list">' +
        '<li>' + tr("checker.hdmiItem1Html", "<strong>Xiaomi TV Box S (3rd Gen, 2025)</strong> — Best value worldwide (Android 14, full v2.3.1 support).") + '</li>' +
        '<li>' + tr("checker.hdmiItem2Html", "<strong>Google TV Streamer 4K</strong> — Flagship pick (4 GB RAM, Android 14, full v2.3.1 support).") + '</li>' +
        '<li>' + tr("checker.hdmiItem3Html", "<strong>Walmart Onn 4K / 4K Plus / 4K Pro</strong> — Budget pick in North America (note: initial US-region activation required).") + '</li>' +
        '<li>' + tr("checker.hdmiItem4Html", "<strong>EQ KM7 Plus / QVWi LEAP S3 / Homatics Box R</strong> — Certified Google TV 11/14 streaming boxes available internationally.") + '</li>' +
        '</ul><p>' + tr("checker.hdmiTipHtml", "<strong>One-remote tip:</strong> Enable HDMI-CEC (Anynet+ / Simplink) and set both box &amp; TV audio output to <strong>Stereo PCM</strong>.") + '</p></div>';
    }

    var installCta = item.tier <= 2
      ? '<p style="margin-top:12px"><a class="btn btn-primary" href="install/#' + (item.tier === 2 ? 'route-b' : 'route-a') + '">' +
        escHtml(item.tier === 2
          ? tr("checker.ctaRouteB", "Open Install Guide (Route B — QR Pairing)")
          : tr("checker.ctaRouteA", "Open Install Guide (Route A)")) +
        '</a></p>'
      : '';

    box.className = "verdict tier" + item.tier;
    box.innerHTML =
      '<div class="pill-row" style="justify-content:flex-start;margin-bottom:10px"><span class="pill ' + badge.cls + '"><span class="pill-dot" aria-hidden="true"></span>' + escHtml(badge.text) + '</span></div>' +
      '<h3>' + escHtml(devField(item, "name")) + '</h3>' +
      '<p><strong>' + escHtml(tr("checker.osLabel", "OS:")) + ' </strong>' + escHtml(devField(item, "os")) + '</p>' +
      '<p><strong>' + escHtml(tr("checker.routeLabel", "Setup Path:")) + ' </strong>' + escHtml(devField(item, "route")) + '</p>' +
      '<p>' + escHtml(devField(item, "notes")) + '</p>' +
      hdmiHtml + installCta;
  }

  function updateSearchStatus(count, query, announceOnly) {
    var statusEl = document.getElementById("checker-status");
    if (!statusEl) return;
    if (!query) {
      statusEl.textContent = announceOnly
        ? ""
        : tr("checker.statusAll", "Showing all {n} TV & box categories").replace("{n}", String(count));
      return;
    }
    if (count === 0) {
      statusEl.textContent = tr("checker.statusZero", "No matching TVs found — try a brand name (e.g., Sony, Samsung, Xiaomi)");
    } else if (count === 1) {
      statusEl.textContent = tr("checker.statusOne", "1 matching TV / box category");
    } else {
      statusEl.textContent = tr("checker.statusMany", "{n} matching TV / box categories").replace("{n}", String(count));
    }
  }

  function matchScore(d, q) {
    var best = null;
    for (var i = 0; i < d.brands.length; i++) {
      var b = d.brands[i].toLowerCase();
      var rank = -1;
      if (b === q) rank = 0;
      else if (b.indexOf(q) === 0) rank = 1;
      else if (b.indexOf(q) !== -1) rank = 2;
      if (rank !== -1) {
        if (!best || rank < best.rank || (rank === best.rank && b.length < best.len)) {
          best = { rank: rank, len: b.length };
        }
      }
    }
    if (best) return best;
    var nameHay = (d.name + " " + devField(d, "name")).toLowerCase();
    if (nameHay.indexOf(q) !== -1) return { rank: 3, len: nameHay.length };
    var osHay = (d.os + " " + devField(d, "os")).toLowerCase();
    if (osHay.indexOf(q) !== -1) return { rank: 4, len: osHay.length };
    return null;
  }

  function populateSelect(filterText, userTriggered) {
    var sel = document.getElementById("tv-select");
    if (!sel) return;
    var q = (filterText || "").trim().toLowerCase();
    var prev = sel.value;
    var matches;
    if (!q) {
      matches = DEVICES.slice();
    } else {
      var scored = [];
      for (var i = 0; i < DEVICES.length; i++) {
        var score = matchScore(DEVICES[i], q);
        if (score) scored.push({ device: DEVICES[i], rank: score.rank, len: score.len, idx: i });
      }
      scored.sort(function (a, b) {
        if (a.rank !== b.rank) return a.rank - b.rank;
        if (a.len !== b.len) return a.len - b.len;
        return a.idx - b.idx;
      });
      matches = scored.map(function (s) { return s.device; });
    }
    sel.innerHTML = "";
    updateSearchStatus(matches.length, q, !userTriggered && !q);
    if (!matches.length) {
      var opt0 = document.createElement("option");
      opt0.value = "";
      opt0.textContent = tr("checker.noMatchOpt", "No exact match — try brand name (e.g., Sony, Samsung, Xiaomi)");
      sel.appendChild(opt0);
      renderVerdict(null);
      return;
    }
    matches.forEach(function (d) {
      var o = document.createElement("option");
      o.value = d.id;
      o.textContent = devField(d, "name");
      sel.appendChild(o);
    });
    var chosen = (userTriggered && q)
      ? matches[0]
      : (matches.find(function (d) { return d.id === prev; }) || matches[0]);
    sel.value = chosen.id;
    renderVerdict(chosen);
  }

  document.addEventListener("DOMContentLoaded", function () {
    var search = document.getElementById("tv-search");
    var sel = document.getElementById("tv-select");
    var chips = Array.prototype.slice.call(document.querySelectorAll("[data-brand-chip]"));
    if (!sel) return;

    function syncChips(query) {
      var q = (query || "").trim().toLowerCase();
      chips.forEach(function (btn) {
        var active = q !== "" && btn.dataset.brandChip.toLowerCase() === q;
        btn.classList.toggle("active", active);
        btn.setAttribute("aria-pressed", active ? "true" : "false");
      });
    }

    populateSelect("", false);
    syncChips("");

    chips.forEach(function (btn) {
      btn.setAttribute("aria-pressed", "false");
      btn.addEventListener("click", function () {
        var next = btn.classList.contains("active") ? "" : btn.dataset.brandChip;
        if (search) search.value = next;
        syncChips(next);
        populateSelect(next, true);
      });
    });

    if (search) {
      search.addEventListener("input", function () {
        syncChips(search.value);
        populateSelect(search.value, true);
      });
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
