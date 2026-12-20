/* Global 20-language zero-dependency i18n engine + release config binder.
 * Arabic (ar) is the primary default language; supports LTR & RTL scripts,
 * override detection (?lang -> localStorage -> Arabic default),
 * on-demand locale script loading with cache-busting (works on https://, http://, and file://),
 * native Share / Copy actions, and full accessibility announcements. */
(function () {
  var KEY = "voiceonly_lang";
  var LOCALE_VER = "10";

  var LANGUAGES = [
    { code: "ar", label: "العربية",          dir: "rtl" },
    { code: "en", label: "English",          dir: "ltr" },
    { code: "es", label: "Español",          dir: "ltr" },
    { code: "fr", label: "Français",         dir: "ltr" },
    { code: "de", label: "Deutsch",          dir: "ltr" },
    { code: "pt", label: "Português",        dir: "ltr" },
    { code: "it", label: "Italiano",         dir: "ltr" },
    { code: "nl", label: "Nederlands",       dir: "ltr" },
    { code: "pl", label: "Polski",           dir: "ltr" },
    { code: "tr", label: "Türkçe",           dir: "ltr" },
    { code: "ru", label: "Русский",          dir: "ltr" },
    { code: "ur", label: "اردو",             dir: "rtl" },
    { code: "fa", label: "فارسی",            dir: "rtl" },
    { code: "id", label: "Bahasa Indonesia", dir: "ltr" },
    { code: "ms", label: "Bahasa Melayu",    dir: "ltr" },
    { code: "hi", label: "हिन्दी",            dir: "ltr" },
    { code: "bn", label: "বাংলা",            dir: "ltr" },
    { code: "zh", label: "简体中文",          dir: "ltr" },
    { code: "ja", label: "日本語",            dir: "ltr" },
    { code: "ko", label: "한국어",            dir: "ltr" }
  ];

  var LANG_MAP = {};
  for (var i = 0; i < LANGUAGES.length; i++) {
    LANG_MAP[LANGUAGES[i].code] = LANGUAGES[i];
  }

  // Resolve absolute site root URL from the i18n.js <script> tag so subpages (/en/, /en/install/, etc.)
  // and history.replaceState URL switches always load locales/ and root links cleanly (HTTP, HTTPS, or file://).
  var BASE_URL = (function () {
    var scripts = document.getElementsByTagName("script");
    for (var s = scripts.length - 1; s >= 0; s--) {
      var raw = scripts[s].getAttribute("src") || "";
      if (/(^|\/)i18n\.js(\?.*)?$/.test(raw)) {
        var abs = scripts[s].src || raw;
        return abs.replace(/i18n\.js(\?.*)?$/, "");
      }
    }
    return "";
  })();

  var LOCALES = {};
  var INFLIGHT = {};
  var DEFAULT_SNAPSHOT = { text: [], html: [], placeholder: [], aria: [], title: null };
  var snapshotCaptured = false;
  var currentLang = "ar";
  var requestSeq = 0;
  var renderedSeq = 0;

  window.__VO_LOCALE = function (code, dict) {
    LOCALES[code] = dict || {};
  };

  function normalizeLang(raw) {
    if (!raw) return null;
    var clean = String(raw).trim().toLowerCase().replace(/_/g, "-");
    if (LANG_MAP[clean]) return clean;
    var base = clean.split("-")[0];
    if (LANG_MAP[base]) return base;
    // Regional aliases
    if (base === "in") return "id"; // legacy Indonesian ISO code
    return null;
  }

  function detectPathLang() {
    var attr = document.documentElement && document.documentElement.getAttribute("data-page-lang");
    if (attr) {
      var fromAttr = normalizeLang(attr);
      if (fromAttr) return fromAttr;
    }
    try {
      var seg = (location.pathname || "/").replace(/^\/+/, "").split("/")[0];
      if (seg && seg !== "ar" && LANG_MAP[seg]) return seg;
    } catch (e) {}
    return null;
  }

  function isLocalizedPage() {
    return Boolean(document.documentElement && document.documentElement.getAttribute("data-page-lang"));
  }

  function buildLocalizedPath(lang) {
    var path = location.pathname || "/";
    // Strip leading /<lang>/ prefix if present
    var parts = path.replace(/^\/+/, "").split("/");
    if (parts[0] && parts[0] !== "ar" && LANG_MAP[parts[0]]) {
      parts.shift();
    }
    var rest = parts.join("/");
    if (rest && !/\/$/.test(rest) && !/\.[a-z0-9]+$/i.test(rest)) {
      rest += "/";
    }
    if (lang === "ar") {
      return "/" + rest;
    }
    return "/" + lang + "/" + rest;
  }

  function detectLang() {
    try {
      var m = /[?&]lang=([a-zA-Z_-]+)(?:&|$)/.exec(location.search || "");
      if (m) {
        var fromQuery = normalizeLang(m[1]);
        if (fromQuery) return fromQuery;
      }
      var fromPage = detectPathLang();
      if (fromPage) return fromPage;
      var saved = normalizeLang(localStorage.getItem(KEY));
      if (saved) return saved;
    } catch (e) {}
    return "ar";
  }

  function captureEnglishSnapshot() {
    if (snapshotCaptured || !document.body) return;
    snapshotCaptured = true;
    var titleEl = document.querySelector("title");
    if (titleEl) DEFAULT_SNAPSHOT.title = titleEl.textContent;

    var textEls = document.querySelectorAll("[data-i18n]");
    for (var i = 0; i < textEls.length; i++) {
      DEFAULT_SNAPSHOT.text.push({ el: textEls[i], key: textEls[i].dataset.i18n, val: textEls[i].textContent });
    }
    var htmlEls = document.querySelectorAll("[data-i18n-html]");
    for (var j = 0; j < htmlEls.length; j++) {
      DEFAULT_SNAPSHOT.html.push({ el: htmlEls[j], key: htmlEls[j].dataset.i18nHtml, val: htmlEls[j].innerHTML });
    }
    var phEls = document.querySelectorAll("[data-i18n-placeholder]");
    for (var k = 0; k < phEls.length; k++) {
      DEFAULT_SNAPSHOT.placeholder.push({
        el: phEls[k],
        key: phEls[k].dataset.i18nPlaceholder,
        val: phEls[k].getAttribute("placeholder") || ""
      });
    }
    var ariaEls = document.querySelectorAll("[data-i18n-aria]");
    for (var m = 0; m < ariaEls.length; m++) {
      DEFAULT_SNAPSHOT.aria.push({
        el: ariaEls[m],
        key: ariaEls[m].dataset.i18nAria,
        val: ariaEls[m].getAttribute("aria-label") || ""
      });
    }
    var copyBtns = document.querySelectorAll("[data-copy], [data-copy-cfg]");
    for (var c = 0; c < copyBtns.length; c++) {
      var initAria = copyBtns[c].getAttribute("aria-label");
      if (initAria && !copyBtns[c].dataset.enAriaLabel) {
        copyBtns[c].dataset.enAriaLabel = initAria;
      }
    }
  }

  function loadLocale(code) {
    if (LOCALES[code] && Object.keys(LOCALES[code]).length > 0) {
      return Promise.resolve(LOCALES[code]);
    }
    if (INFLIGHT[code]) return INFLIGHT[code];
    INFLIGHT[code] = new Promise(function (resolve) {
      var script = document.createElement("script");
      script.src = BASE_URL + "locales/" + code + ".js?v=" + LOCALE_VER;
      script.async = true;
      script.onload = function () {
        delete INFLIGHT[code];
        resolve(LOCALES[code] || {});
      };
      script.onerror = function () {
        delete INFLIGHT[code];
        resolve({});
      };
      (document.head || document.documentElement).appendChild(script);
    });
    return INFLIGHT[code];
  }

  function t(key, fallback) {
    var dict = LOCALES[currentLang];
    if (dict && Object.prototype.hasOwnProperty.call(dict, key)) {
      return dict[key];
    }
    return fallback !== undefined ? fallback : key;
  }

  function bindConfig() {
    var cfg = window.VOICEONLY_CONFIG;
    if (!cfg) return;
    var map = {
      version: "v" + cfg.version,
      versionCode: String(cfg.versionCode),
      shortDisplayUrl: cfg.shortDisplayUrl,
      shortApkUrl: cfg.shortApkUrl,
      apkFilename: cfg.apkFilename,
      usbKitFilename: cfg.usbKitFilename,
      apkSha256: cfg.apkSha256,
      signingFingerprint: cfg.signingFingerprint,
      domain: cfg.domain,
      supportEmail: cfg.supportEmail,
      instagramHandle: cfg.instagramHandle
    };
    Object.keys(map).forEach(function (k) {
      var els = document.querySelectorAll('[data-cfg="' + k + '"]');
      for (var i = 0; i < els.length; i++) els[i].textContent = map[k];
    });
    var hrefMap = {
      apkUrl: cfg.apkUrl,
      usbKitUrl: cfg.usbKitUrl,
      repoUrl: cfg.repoUrl,
      shortApkUrl: cfg.shortApkUrl,
      supportMailto: cfg.supportMailto,
      issuesUrl: cfg.issuesUrl,
      discussionsUrl: cfg.discussionsUrl,
      instagramUrl: cfg.instagramUrl
    };
    Object.keys(hrefMap).forEach(function (k) {
      var links = document.querySelectorAll('[data-cfg-href="' + k + '"]');
      for (var i = 0; i < links.length; i++) links[i].setAttribute("href", hrefMap[k]);
    });
    // Keep non-localized root links (e.g. apk/) stable across / and /<lang>/ history switches
    var rootLinks = document.querySelectorAll("[data-root-href]");
    for (var r = 0; r < rootLinks.length; r++) {
      var rel = rootLinks[r].getAttribute("data-root-href") || "";
      if (rel) rootLinks[r].setAttribute("href", BASE_URL + rel.replace(/^\/+/, ""));
    }
  }

  function createChevronSvg(direction) {
    var ns = "http://www.w3.org/2000/svg";
    var svg = document.createElementNS(ns, "svg");
    svg.setAttribute("viewBox", "0 0 24 24");
    svg.setAttribute("fill", "none");
    svg.setAttribute("stroke", "currentColor");
    svg.setAttribute("stroke-width", "2.4");
    svg.setAttribute("stroke-linecap", "round");
    svg.setAttribute("stroke-linejoin", "round");
    svg.setAttribute("aria-hidden", "true");
    var poly = document.createElementNS(ns, "polyline");
    poly.setAttribute("points", direction === "prev" ? "15 18 9 12 15 6" : "9 18 15 12 9 6");
    svg.appendChild(poly);
    return svg;
  }

  function wrapIndex(idx) {
    var n = LANGUAGES.length;
    return ((idx % n) + n) % n;
  }

  function getLangIndex(code) {
    for (var i = 0; i < LANGUAGES.length; i++) {
      if (LANGUAGES[i].code === code) return i;
    }
    return 0;
  }

  function layoutLanguageWheel(strip, animate, dragDx) {
    var stage = strip._wheelStage;
    var pill = strip._sliderPill;
    if (!stage || !pill) return;

    var centerIdx = getLangIndex(currentLang);
    var prevIdx = typeof strip._wheelCenterIdx === "number" ? strip._wheelCenterIdx : centerIdx;
    var n = LANGUAGES.length;
    var rawDelta = centerIdx - prevIdx;
    if (rawDelta > n / 2) rawDelta -= n;
    if (rawDelta < -n / 2) rawDelta += n;

    // Only animate smooth stepping for nearby shifts (<= 3 slots); distant jumps snap cleanly
    var doAnim = Boolean(animate) && Math.abs(rawDelta) > 0 && Math.abs(rawDelta) <= 3;
    var dx = typeof dragDx === "number" ? dragDx : 0;

    // Build target 7-slot circular window (-3..+3):
    //   0 = active center, -1/+1 = 2 clear neighbors, -2/+2 = 2 blurred edge items, -3/+3 = smooth enter/exit buffers
    var wantedOffsets = [-3, -2, -1, 0, 1, 2, 3];
    var wantedByCode = {};
    for (var i = 0; i < wantedOffsets.length; i++) {
      var off = wantedOffsets[i];
      var item = LANGUAGES[wrapIndex(centerIdx + off)];
      wantedByCode[item.code] = { offset: off, item: item };
    }

    var pool = strip._wheelButtons || {};
    var existingCodes = Object.keys(pool);
    var leavingBtns = [];

    for (var e = 0; e < existingCodes.length; e++) {
      var code = existingCodes[e];
      if (!wantedByCode[code]) {
        var oldBtn = pool[code];
        if (doAnim) {
          leavingBtns.push(oldBtn);
        } else {
          if (oldBtn.parentNode === stage) stage.removeChild(oldBtn);
          delete pool[code];
        }
      }
    }

    var newlyAdded = [];
    for (var w = 0; w < wantedOffsets.length; w++) {
      var offW = wantedOffsets[w];
      var langItem = LANGUAGES[wrapIndex(centerIdx + offW)];
      var btn = pool[langItem.code];
      if (!btn) {
        btn = document.createElement("button");
        btn.type = "button";
        btn.className = "lang-chip";
        btn.dataset.langCode = langItem.code;
        btn.lang = langItem.code;
        btn.dir = langItem.dir;
        btn.textContent = langItem.label;
        (function (li) {
          btn.addEventListener("click", function (ev) {
            if (Date.now() < (strip._suppressClickUntil || 0)) {
              ev.preventDefault();
              return;
            }
            if (li.code === currentLang) return;
            strip._animateNextSync = true;
            applyLang(li.code, true);
          });
        })(langItem);
        stage.appendChild(btn);
        pool[langItem.code] = btn;
        newlyAdded.push({ btn: btn, offset: offW });
      }
    }

    strip._wheelButtons = pool;

    // Measure natural widths of all 7 slots
    var gap = window.innerWidth <= 780 ? 6 : 12;
    var widths = {};
    for (var m = 0; m < wantedOffsets.length; m++) {
      var offM = wantedOffsets[m];
      var cM = LANGUAGES[wrapIndex(centerIdx + offM)].code;
      widths[offM] = pool[cM].offsetWidth || 72;
    }

    var pos = {};
    pos[0] = 0;
    pos[1] = widths[0] / 2 + gap + widths[1] / 2;
    pos[-1] = -(widths[0] / 2 + gap + widths[-1] / 2);
    pos[2] = pos[1] + widths[1] / 2 + gap + widths[2] / 2;
    pos[-2] = pos[-1] - (widths[-1] / 2 + gap + widths[-2] / 2);
    pos[3] = pos[2] + widths[2] / 2 + gap + widths[3] / 2;
    pos[-3] = pos[-2] - (widths[-2] / 2 + gap + widths[-3] / 2);

    function slotStyle(offset) {
      var abs = Math.abs(offset);
      if (abs === 0) return { scale: 1, cls: "slot-0" };
      if (abs === 1) return { scale: 0.95, cls: "slot-1" };
      if (abs === 2) return { scale: 0.87, cls: "slot-2" };
      return { scale: 0.78, cls: "slot-3" };
    }

    // Place newly entering buttons at their off-stage start position before animating in
    if (doAnim && newlyAdded.length) {
      for (var na = 0; na < newlyAdded.length; na++) {
        var nb = newlyAdded[na].btn;
        var nOff = newlyAdded[na].offset;
        var startOff = nOff + rawDelta;
        var startX = startOff > 0 ? (pos[3] + 40) : (pos[-3] - 40);
        nb.classList.add("no-anim", "slot-3");
        nb.style.transform = "translate3d(calc(-50% + " + startX.toFixed(1) + "px), -50%, 0) scale(0.78)";
      }
      void stage.offsetWidth;
      for (var nb2 = 0; nb2 < newlyAdded.length; nb2++) {
        newlyAdded[nb2].btn.classList.remove("no-anim");
      }
    }

    // Animate leaving buttons smoothly off-stage then remove
    for (var lv = 0; lv < leavingBtns.length; lv++) {
      (function (lbtn) {
        var lCode = lbtn.dataset.langCode;
        var exitX = rawDelta > 0 ? (pos[-3] - 40) : (pos[3] + 40);
        lbtn.classList.remove("active", "slot-0", "slot-1", "slot-2");
        lbtn.classList.add("slot-3");
        lbtn.setAttribute("tabindex", "-1");
        lbtn.style.transform = "translate3d(calc(-50% + " + exitX.toFixed(1) + "px), -50%, 0) scale(0.78)";
        delete pool[lCode];
        setTimeout(function () {
          if (lbtn.parentNode === stage) stage.removeChild(lbtn);
        }, 360);
      })(leavingBtns[lv]);
    }

    // Position all 7 active circular slots
    for (var p = 0; p < wantedOffsets.length; p++) {
      var offP = wantedOffsets[p];
      var codeP = LANGUAGES[wrapIndex(centerIdx + offP)].code;
      var el = pool[codeP];
      var st = slotStyle(offP);
      var isCenter = offP === 0;
      var isInteractive = Math.abs(offP) <= 2;

      if (!doAnim && dx === 0) el.classList.add("no-anim");
      else if (dx !== 0) el.classList.add("no-anim");
      else el.classList.remove("no-anim");

      el.classList.remove("slot-0", "slot-1", "slot-2", "slot-3");
      el.classList.add(st.cls);
      el.classList.toggle("active", isCenter);
      el.setAttribute("aria-pressed", isCenter ? "true" : "false");
      el.setAttribute("aria-hidden", isInteractive ? "false" : "true");
      el.setAttribute("tabindex", isCenter ? "0" : (isInteractive ? "-1" : "-1"));

      var xVal = pos[offP] + dx;
      el.style.transform = "translate3d(calc(-50% + " + xVal.toFixed(1) + "px), -50%, 0) scale(" + st.scale + ")";
    }

    // Center Forged-Gold pill hugs the centered language seamlessly
    var pillW = widths[0];
    if (!doAnim && dx === 0) {
      pill.classList.add("no-anim");
    } else if (dx !== 0) {
      pill.classList.add("no-anim");
    } else {
      pill.classList.remove("no-anim");
    }
    pill.style.width = pillW + "px";
    pill.style.transform = "translate3d(calc(-50% + " + (dx * 0.16).toFixed(1) + "px), 0, 0)";
    pill.style.opacity = "1";

    if (!doAnim && dx === 0) {
      void stage.offsetWidth;
      requestAnimationFrame(function () {
        pill.classList.remove("no-anim");
        var keys = Object.keys(pool);
        for (var k = 0; k < keys.length; k++) {
          pool[keys[k]].classList.remove("no-anim");
        }
      });
    }

    strip._wheelCenterIdx = centerIdx;
  }

  function stepLanguage(strip, delta) {
    var nextIdx = wrapIndex(getLangIndex(currentLang) + delta);
    strip._animateNextSync = true;
    applyLang(LANGUAGES[nextIdx].code, true);
  }

  function initLanguageSlider(strip) {
    strip.innerHTML = "";

    var shell = document.createElement("div");
    shell.className = "lang-slider-shell";
    shell.setAttribute("dir", "ltr");

    var prevBtn = document.createElement("button");
    prevBtn.type = "button";
    prevBtn.className = "lang-slider-btn lang-slider-prev";
    prevBtn.setAttribute("aria-label", "Previous language");
    prevBtn.appendChild(createChevronSvg("prev"));

    var frame = document.createElement("div");
    frame.className = "lang-slider-frame";

    var viewport = document.createElement("div");
    viewport.className = "lang-slider-viewport";
    viewport.setAttribute("tabindex", "-1");

    var pill = document.createElement("span");
    pill.className = "lang-slider-pill";
    pill.setAttribute("aria-hidden", "true");

    var stage = document.createElement("div");
    stage.className = "lang-wheel-stage";

    viewport.appendChild(pill);
    viewport.appendChild(stage);
    frame.appendChild(viewport);

    var nextBtn = document.createElement("button");
    nextBtn.type = "button";
    nextBtn.className = "lang-slider-btn lang-slider-next";
    nextBtn.setAttribute("aria-label", "Next language");
    nextBtn.appendChild(createChevronSvg("next"));

    shell.appendChild(prevBtn);
    shell.appendChild(frame);
    shell.appendChild(nextBtn);
    strip.appendChild(shell);

    strip._sliderShell = shell;
    strip._sliderFrame = frame;
    strip._sliderViewport = viewport;
    strip._wheelStage = stage;
    strip._sliderPill = pill;
    strip._sliderPrev = prevBtn;
    strip._sliderNext = nextBtn;
    strip._wheelButtons = {};
    strip._suppressClickUntil = 0;
    strip._sliderInitialized = true;

    prevBtn.addEventListener("click", function () { stepLanguage(strip, -1); });
    nextBtn.addEventListener("click", function () { stepLanguage(strip, 1); });

    // Smooth debounced mouse-wheel stepping through the infinite loop
    var lastWheelAt = 0;
    viewport.addEventListener("wheel", function (e) {
      var delta = Math.abs(e.deltaX) > Math.abs(e.deltaY) ? e.deltaX : e.deltaY;
      if (Math.abs(delta) < 6) return;
      e.preventDefault();
      var now = Date.now();
      if (now - lastWheelAt < 110) return;
      lastWheelAt = now;
      stepLanguage(strip, delta > 0 ? 1 : -1);
    }, { passive: false });

    // Silky live drag / swipe on mouse & touch (iPhone) with infinite looping
    var dragging = false;
    var dragged = false;
    var startX = 0;
    var currentDx = 0;
    var stepThreshold = 46;

    function onDragStart(clientX) {
      dragging = true;
      dragged = false;
      startX = clientX;
      currentDx = 0;
    }

    function onDragMove(clientX) {
      if (!dragging) return;
      var dx = clientX - startX;
      if (!dragged && Math.abs(dx) > 6) {
        dragged = true;
        viewport.classList.add("is-dragging");
      }
      if (!dragged) return;
      // Step continuously when dragging past threshold so you can spin through languages smoothly
      if (dx <= -stepThreshold) {
        startX = clientX;
        currentDx = 0;
        stepLanguage(strip, 1);
      } else if (dx >= stepThreshold) {
        startX = clientX;
        currentDx = 0;
        stepLanguage(strip, -1);
      } else {
        currentDx = dx;
        layoutLanguageWheel(strip, false, currentDx);
      }
    }

    function onDragEnd() {
      if (!dragging) return;
      dragging = false;
      if (dragged) {
        viewport.classList.remove("is-dragging");
        strip._suppressClickUntil = Date.now() + 120;
        if (currentDx <= -22) {
          stepLanguage(strip, 1);
        } else if (currentDx >= 22) {
          stepLanguage(strip, -1);
        } else {
          layoutLanguageWheel(strip, true, 0);
        }
      }
      dragged = false;
      currentDx = 0;
    }

    viewport.addEventListener("pointerdown", function (e) {
      if (e.pointerType !== "mouse" || e.button !== 0) return;
      onDragStart(e.clientX);
    });
    window.addEventListener("pointermove", function (e) {
      if (e.pointerType !== "mouse") return;
      onDragMove(e.clientX);
    });
    window.addEventListener("pointerup", function (e) {
      if (e.pointerType !== "mouse") return;
      onDragEnd();
    });
    window.addEventListener("pointercancel", function () { onDragEnd(); });

    viewport.addEventListener("touchstart", function (e) {
      if (!e.touches || e.touches.length !== 1) return;
      onDragStart(e.touches[0].clientX);
    }, { passive: true });
    viewport.addEventListener("touchmove", function (e) {
      if (!dragging || !e.touches || e.touches.length !== 1) return;
      onDragMove(e.touches[0].clientX);
    }, { passive: true });
    viewport.addEventListener("touchend", function () { onDragEnd(); }, { passive: true });
    viewport.addEventListener("touchcancel", function () { onDragEnd(); }, { passive: true });

    // Keyboard ArrowLeft / ArrowRight spins the loop cleanly
    shell.addEventListener("keydown", function (e) {
      if (e.key === "ArrowLeft") {
        e.preventDefault();
        stepLanguage(strip, -1);
      } else if (e.key === "ArrowRight") {
        e.preventDefault();
        stepLanguage(strip, 1);
      }
    });

    var resizeTimer = null;
    window.addEventListener("resize", function () {
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(function () {
        layoutLanguageWheel(strip, false, 0);
      }, 60);
    });

    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(function () {
        layoutLanguageWheel(strip, false, 0);
      });
    }
  }

  function populateLanguageSelects() {
    var strips = document.querySelectorAll("[data-lang-strip]");
    for (var s = 0; s < strips.length; s++) {
      var strip = strips[s];
      if (!strip._sliderInitialized) {
        initLanguageSlider(strip);
      }
      strip.setAttribute("aria-label", t("nav.languageAria", "Select language"));
      var shouldAnimate = Boolean(strip._animateNextSync);
      strip._animateNextSync = false;
      (function (st, anim) {
        requestAnimationFrame(function () {
          layoutLanguageWheel(st, anim, 0);
        });
      })(strip, shouldAnimate);
    }
  }

  function renderDom(lang, dict) {
    var meta = LANG_MAP[lang] || LANG_MAP.ar;
    var html = document.documentElement;
    html.lang = meta.code;
    html.dir = meta.dir;

    if (!document.body) return;
    captureEnglishSnapshot();

    var hasDict = dict && Object.keys(dict).length > 0;
    var titleEl = document.querySelector("title");
    if (titleEl && titleEl.dataset.i18n) {
      var titleVal = (hasDict && Object.prototype.hasOwnProperty.call(dict, titleEl.dataset.i18n))
        ? dict[titleEl.dataset.i18n]
        : DEFAULT_SNAPSHOT.title;
      if (titleVal) titleEl.textContent = titleVal;
    }

    for (var i = 0; i < DEFAULT_SNAPSHOT.text.length; i++) {
      var item = DEFAULT_SNAPSHOT.text[i];
      if (item.el.tagName === "TITLE") continue;
      item.el.textContent = (hasDict && Object.prototype.hasOwnProperty.call(dict, item.key)) ? dict[item.key] : item.val;
    }
    for (var j = 0; j < DEFAULT_SNAPSHOT.html.length; j++) {
      var hItem = DEFAULT_SNAPSHOT.html[j];
      hItem.el.innerHTML = (hasDict && Object.prototype.hasOwnProperty.call(dict, hItem.key)) ? dict[hItem.key] : hItem.val;
    }
    for (var k = 0; k < DEFAULT_SNAPSHOT.placeholder.length; k++) {
      var pItem = DEFAULT_SNAPSHOT.placeholder[k];
      pItem.el.setAttribute("placeholder", (hasDict && Object.prototype.hasOwnProperty.call(dict, pItem.key)) ? dict[pItem.key] : pItem.val);
    }
    for (var m = 0; m < DEFAULT_SNAPSHOT.aria.length; m++) {
      var aItem = DEFAULT_SNAPSHOT.aria[m];
      aItem.el.setAttribute("aria-label", (hasDict && Object.prototype.hasOwnProperty.call(dict, aItem.key)) ? dict[aItem.key] : aItem.val);
    }

    // Re-bind dynamic release version / URLs / SHA-256 inside freshly replaced HTML
    bindConfig();

    // Update copy buttons
    var copyLabel = t("common.copy", "Copy");
    var copyBtns = document.querySelectorAll("[data-copy], [data-copy-cfg]");
    for (var c = 0; c < copyBtns.length; c++) {
      if (!copyBtns[c].classList.contains("copied")) {
        copyBtns[c].textContent = copyLabel;
      }
      if (copyBtns[c].dataset.copyLabelKey) {
        var fallbackAria = copyBtns[c].dataset.enAriaLabel || copyLabel;
        copyBtns[c].setAttribute("aria-label", t(copyBtns[c].dataset.copyLabelKey, fallbackAria));
      }
    }

    populateLanguageSelects();
    window.dispatchEvent(new CustomEvent("voiceonly:langchange", { detail: { lang: meta.code, dir: meta.dir } }));
  }

  function applyLang(rawLang, userInitiated) {
    var lang = normalizeLang(rawLang) || "ar";
    var meta = LANG_MAP[lang];
    currentLang = lang;
    document.documentElement.lang = meta.code;
    document.documentElement.dir = meta.dir;

    if (userInitiated) {
      try { localStorage.setItem(KEY, lang); } catch (e) {}
    }
    if (userInitiated && window.history && window.history.replaceState) {
      if (isLocalizedPage() && /^https?:$/i.test(location.protocol || "")) {
        var nextPath = buildLocalizedPath(lang);
        var cleanSearch = (location.search || "")
          .replace(/([?&])lang=[^&]*(&|$)/, function (_, sep, tail) { return tail ? sep : ""; })
          .replace(/^\?$/, "");
        document.documentElement.setAttribute("data-page-lang", lang);
        window.history.replaceState(null, "", nextPath + cleanSearch + location.hash);
      } else if (/[?&]lang=/.test(location.search)) {
        var nextSearch = location.search.replace(/([?&])lang=[^&]*/, "$1lang=" + lang);
        window.history.replaceState(null, "", location.pathname + nextSearch + location.hash);
      }
    }

    var seq = ++requestSeq;
    loadLocale(lang).then(function (dict) {
      if (seq !== requestSeq) return;
      if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", function () {
          if (seq === requestSeq && renderedSeq !== seq) {
            renderedSeq = seq;
            renderDom(lang, dict);
          }
        }, { once: true });
      } else if (renderedSeq !== seq) {
        renderedSeq = seq;
        renderDom(lang, dict);
      }
    });
  }

  function ensureLiveRegion() {
    var el = document.getElementById("vo-live-status");
    if (!el && document.body) {
      el = document.createElement("div");
      el.id = "vo-live-status";
      el.className = "sr-only";
      el.setAttribute("role", "status");
      el.setAttribute("aria-live", "polite");
      el.setAttribute("aria-atomic", "true");
      document.body.appendChild(el);
    }
    return el;
  }

  function announce(msg) {
    var el = ensureLiveRegion();
    if (!el) return;
    el.textContent = "";
    setTimeout(function () { el.textContent = msg; }, 20);
  }

  function copyText(text) {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      return navigator.clipboard.writeText(text);
    }
    return new Promise(function (resolve, reject) {
      try {
        var ta = document.createElement("textarea");
        ta.value = text;
        ta.style.position = "fixed";
        ta.style.opacity = "0";
        document.body.appendChild(ta);
        ta.select();
        document.execCommand("copy");
        document.body.removeChild(ta);
        resolve();
      } catch (err) { reject(err); }
    });
  }

  function bindCopyButtons() {
    var btns = document.querySelectorAll("[data-copy], [data-copy-cfg]");
    for (var i = 0; i < btns.length; i++) {
      (function (btn) {
        btn.addEventListener("click", function () {
          var cfg = window.VOICEONLY_CONFIG || {};
          var val = btn.dataset.copyCfg ? cfg[btn.dataset.copyCfg] : btn.dataset.copy;
          if (!val) return;
          copyText(String(val)).then(function () {
            btn.classList.add("copied");
            btn.textContent = t("common.copied", "Copied ✓");
            var labelFallback = btn.dataset.enAriaLabel || "";
            var label = btn.dataset.copyLabelKey
              ? t(btn.dataset.copyLabelKey, labelFallback)
              : "";
            announce(label ? (t("common.copiedPrefix", "Copied:") + " " + label) : t("common.copiedClipboard", "Copied to clipboard"));
            clearTimeout(btn._copyTimer);
            btn._copyTimer = setTimeout(function () {
              btn.classList.remove("copied");
              btn.textContent = t("common.copy", "Copy");
            }, 1800);
          }).catch(function () {
            announce(t("common.copyFailed", "Copy failed — please copy the text manually"));
          });
        });
      })(btns[i]);
    }
  }

  function bindShareButtons() {
    var btns = document.querySelectorAll("[data-share-site]");
    for (var i = 0; i < btns.length; i++) {
      (function (btn) {
        btn.addEventListener("click", function () {
          var cfg = window.VOICEONLY_CONFIG || {};
          var shareUrl = "https://" + (cfg.domain || "musicfilter.org") + (currentLang === "ar" ? "/" : ("/" + currentLang + "/"));
          var shareTitle = t("brand.name", "Music Filter") + " TV";
          var shareText = t("home.heroLead", "You don't have to listen to music on your TV anymore.");
          var labelEl = btn.querySelector("[data-share-label]") || btn;

          function showFeedback() {
            btn.classList.add("copied");
            labelEl.textContent = t("home.shareCopied", "Link copied ✓");
            announce(t("home.shareCopied", "Link copied ✓"));
            clearTimeout(btn._shareTimer);
            btn._shareTimer = setTimeout(function () {
              btn.classList.remove("copied");
              labelEl.textContent = t("home.shareBtn", "Share Website");
            }, 2000);
          }

          if (navigator.share) {
            navigator.share({ title: shareTitle, text: shareText, url: shareUrl }).catch(function (err) {
              if (err && err.name === "AbortError") return;
              copyText(shareUrl).then(showFeedback).catch(function () {});
            });
          } else {
            copyText(shareUrl).then(showFeedback).catch(function () {
              announce(t("common.copyFailed", "Copy failed — please copy the text manually"));
            });
          }
        });
      })(btns[i]);
    }
  }

  window.VoiceOnlyI18n = {
    LANGUAGES: LANGUAGES,
    getLang: function () { return currentLang; },
    getDir: function () { return (LANG_MAP[currentLang] || LANG_MAP.ar).dir; },
    setLang: function (code) { applyLang(code, true); },
    t: t,
    getDict: function () { return LOCALES[currentLang] || {}; },
    announce: announce
  };

  // Set direction immediately before paint to prevent RTL/LTR shift.
  // Preload active locale early only when it differs from the statically preloaded page locale.
  var initial = detectLang();
  var pagePreloaded = detectPathLang() || "ar";
  var initialMeta = LANG_MAP[initial] || LANG_MAP.ar;
  currentLang = initialMeta.code;
  document.documentElement.lang = initialMeta.code;
  document.documentElement.dir = initialMeta.dir;
  if (initialMeta.code !== pagePreloaded && (!LOCALES[initialMeta.code] || Object.keys(LOCALES[initialMeta.code]).length === 0)) {
    loadLocale(initialMeta.code);
  }

  document.addEventListener("DOMContentLoaded", function () {
    captureEnglishSnapshot();
    bindConfig();
    bindCopyButtons();
    bindShareButtons();
    applyLang(currentLang, false);
  });
})();
