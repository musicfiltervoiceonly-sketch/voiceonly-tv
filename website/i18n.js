/* Lightweight zero-dependency Arabic (RTL) / English (LTR) language switcher + config binder. */
(function () {
  var KEY = "voiceonly_lang";

  function detectLang() {
    try {
      var m = /[?&]lang=(ar|en)(?:&|$)/i.exec(location.search || "");
      if (m) return m[1].toLowerCase();
      var saved = localStorage.getItem(KEY);
      if (saved === "ar" || saved === "en") return saved;
    } catch (e) {}
    var nav = (navigator.language || navigator.userLanguage || "en").toLowerCase();
    return nav.indexOf("ar") === 0 ? "ar" : "en";
  }

  function applyLang(lang) {
    var html = document.documentElement;
    html.lang = lang;
    html.dir = lang === "ar" ? "rtl" : "ltr";
    try { localStorage.setItem(KEY, lang); } catch (e) {}
    var btns = document.querySelectorAll("[data-lang-toggle]");
    for (var i = 0; i < btns.length; i++) {
      btns[i].textContent = lang === "ar" ? "English" : "العربية";
      btns[i].setAttribute("aria-label", lang === "ar" ? "Switch to English" : "التبديل إلى العربية");
    }
    var titleEl = document.querySelector("title");
    if (titleEl && titleEl.dataset.ar && titleEl.dataset.en) {
      titleEl.textContent = lang === "ar" ? titleEl.dataset.ar : titleEl.dataset.en;
    }
    var phEls = document.querySelectorAll("[data-placeholder-ar][data-placeholder-en]");
    for (var j = 0; j < phEls.length; j++) {
      phEls[j].setAttribute("placeholder", lang === "ar" ? phEls[j].dataset.placeholderAr : phEls[j].dataset.placeholderEn);
    }
    var copyBtns = document.querySelectorAll("[data-copy], [data-copy-cfg]");
    for (var k = 0; k < copyBtns.length; k++) {
      if (!copyBtns[k].classList.contains("copied")) {
        copyBtns[k].textContent = lang === "ar" ? "نسخ" : "Copy";
      }
      if (copyBtns[k].dataset.labelAr && copyBtns[k].dataset.labelEn) {
        copyBtns[k].setAttribute("aria-label", lang === "ar" ? copyBtns[k].dataset.labelAr : copyBtns[k].dataset.labelEn);
      }
    }
    window.dispatchEvent(new CustomEvent("voiceonly:langchange", { detail: { lang: lang } }));
  }

  function bindConfig() {
    var cfg = window.VOICEONLY_CONFIG;
    if (!cfg) return;
    var map = {
      version: "v" + cfg.version,
      shortDisplayUrl: cfg.shortDisplayUrl,
      shortApkUrl: cfg.shortApkUrl,
      apkFilename: cfg.apkFilename,
      apkSha256: cfg.apkSha256,
      signingFingerprint: cfg.signingFingerprint,
      domain: cfg.domain
    };
    Object.keys(map).forEach(function (k) {
      var els = document.querySelectorAll('[data-cfg="' + k + '"]');
      for (var i = 0; i < els.length; i++) els[i].textContent = map[k];
    });
    var hrefMap = {
      apkUrl: cfg.apkUrl,
      usbKitUrl: cfg.usbKitUrl,
      repoUrl: cfg.repoUrl,
      shortApkUrl: cfg.shortApkUrl
    };
    Object.keys(hrefMap).forEach(function (k) {
      var links = document.querySelectorAll('[data-cfg-href="' + k + '"]');
      for (var i = 0; i < links.length; i++) links[i].setAttribute("href", hrefMap[k]);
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

  window.VoiceOnlyI18n = {
    getLang: function () { return document.documentElement.lang === "ar" ? "ar" : "en"; },
    setLang: applyLang,
    toggle: function () { applyLang(this.getLang() === "ar" ? "en" : "ar"); },
    announce: announce
  };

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
            var ar = window.VoiceOnlyI18n.getLang() === "ar";
            btn.classList.add("copied");
            btn.textContent = ar ? "تم النسخ ✓" : "Copied ✓";
            var label = ar ? (btn.dataset.labelAr || "") : (btn.dataset.labelEn || "");
            announce(ar ? (label ? "تم النسخ: " + label : "تم النسخ إلى الحافظة") : (label ? "Copied: " + label : "Copied to clipboard"));
            clearTimeout(btn._copyTimer);
            btn._copyTimer = setTimeout(function () {
              btn.classList.remove("copied");
              var isAr = window.VoiceOnlyI18n.getLang() === "ar";
              btn.textContent = isAr ? "نسخ" : "Copy";
            }, 1800);
          }).catch(function () {
            var ar = window.VoiceOnlyI18n.getLang() === "ar";
            announce(ar ? "تعذّر النسخ تلقائيًا — انسخ النص يدويًا" : "Copy failed — please copy the text manually");
          });
        });
      })(btns[i]);
    }
  }

  applyLang(detectLang());
  document.addEventListener("DOMContentLoaded", function () {
    applyLang(detectLang());
    bindConfig();
    bindCopyButtons();
    var btns = document.querySelectorAll("[data-lang-toggle]");
    for (var i = 0; i < btns.length; i++) {
      btns[i].addEventListener("click", function () { window.VoiceOnlyI18n.toggle(); });
    }
  });
})();
