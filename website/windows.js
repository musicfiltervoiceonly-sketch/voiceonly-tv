/* Smooth zero-scroll App-Window switcher for Music Filter TV homepage.
 * Turns homepage sections into smooth cross-sliding windows with a gliding
 * Forged-Gold pill dock (top segmented bar on desktop, floating bottom dock on mobile),
 * swipe navigation, hash deep-linking, and automatic 20-language tab syncing. */
(function () {
  var stage = document.querySelector("[data-win-stage]");
  var dock = document.querySelector("[data-win-dock]");
  if (!stage || !dock) return;

  var panes = Array.prototype.slice.call(stage.querySelectorAll("[data-win-pane]"));
  var tabs = Array.prototype.slice.call(dock.querySelectorAll("[data-win-tab]"));
  var pill = dock.querySelector(".win-pill");
  if (!panes.length || !tabs.length) return;

  var paneById = {};
  var tabById = {};
  var order = [];

  for (var i = 0; i < panes.length; i++) {
    paneById[panes[i].dataset.winPane] = panes[i];
  }
  for (var j = 0; j < tabs.length; j++) {
    var tid = tabs[j].dataset.winTab;
    tabById[tid] = tabs[j];
    if (paneById[tid]) order.push(tid);
  }

  var activeId = order[0];
  var animTimer = null;
  var cleanupPrev = null;

  function prefersReducedMotion() {
    return window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  }

  function isRtl() {
    return document.documentElement.dir === "rtl";
  }

  function syncTabLabels() {
    var i18n = window.VoiceOnlyI18n;
    if (!i18n) return;
    var howTabLabel = dock.querySelector("[data-win-how-label]");
    if (howTabLabel) {
      var raw = i18n.t("home.howEyebrow", "02 · How It Works · 100% Local");
      var parts = String(raw).split("·");
      howTabLabel.textContent = (parts.length >= 2 ? parts[1] : raw).trim();
    }
    var faqTabLabel = dock.querySelector("[data-win-faq-label]");
    if (faqTabLabel) {
      var rawFaq = i18n.t("home.faqEyebrow", "04 · Quick Answers");
      var fParts = String(rawFaq).split("·");
      var shortFaq = (fParts.length >= 2 ? fParts[1] : i18n.t("home.faqTitle", "FAQ")).trim();
      faqTabLabel.textContent = shortFaq;
    }
  }

  function syncPill(animate) {
    if (!pill) return;
    var tab = tabById[activeId];
    if (!tab) return;
    var x = tab.offsetLeft;
    var w = tab.offsetWidth;
    if (!w) return;
    if (!animate) {
      pill.classList.add("no-anim");
      pill.style.width = w + "px";
      pill.style.transform = "translate3d(" + x + "px, 0, 0)";
      pill.style.opacity = "1";
      void pill.offsetWidth;
      requestAnimationFrame(function () {
        pill.classList.remove("no-anim");
      });
    } else {
      pill.style.width = w + "px";
      pill.style.transform = "translate3d(" + x + "px, 0, 0)";
      pill.style.opacity = "1";
    }
  }

  function syncNavActive(id) {
    var navLinks = document.querySelectorAll(".nav-links a[href^='#']");
    for (var k = 0; k < navLinks.length; k++) {
      var target = (navLinks[k].getAttribute("href") || "").replace(/^#/, "");
      navLinks[k].classList.toggle("active", target === id);
    }
  }

  function finishAnimationNow() {
    if (animTimer) {
      clearTimeout(animTimer);
      animTimer = null;
    }
    if (cleanupPrev) {
      cleanupPrev();
      cleanupPrev = null;
    }
    stage.style.height = "";
    for (var k = 0; k < panes.length; k++) {
      panes[k].classList.remove("is-entering", "is-leaving", "from-right", "from-left", "to-left", "to-right");
      if (panes[k].dataset.winPane !== activeId) {
        panes[k].classList.remove("is-active");
        panes[k].hidden = true;
      } else {
        panes[k].classList.add("is-active");
        panes[k].hidden = false;
      }
    }
  }

  function setWindow(nextId, opts) {
    opts = opts || {};
    if (!paneById[nextId]) nextId = order[0];

    var prevId = activeId;
    var animate = opts.animate !== false && !prefersReducedMotion() && prevId !== nextId;

    if (prevId === nextId && opts.force !== true) {
      syncPill(false);
      return;
    }

    finishAnimationNow();

    var prevPane = paneById[prevId];
    var nextPane = paneById[nextId];
    var prevIdx = order.indexOf(prevId);
    var nextIdx = order.indexOf(nextId);
    var forward = nextIdx >= prevIdx;
    if (isRtl()) forward = !forward;

    activeId = nextId;

    for (var t = 0; t < tabs.length; t++) {
      var isAct = tabs[t].dataset.winTab === nextId;
      tabs[t].classList.toggle("is-active", isAct);
      tabs[t].setAttribute("aria-selected", isAct ? "true" : "false");
      tabs[t].setAttribute("tabindex", isAct ? "0" : "-1");
    }
    syncNavActive(nextId);

    if (opts.updateHash !== false && window.history && window.history.replaceState) {
      var targetHash = nextId === "home" ? "" : "#" + nextId;
      var newUrl = location.pathname + location.search + targetHash;
      if (location.hash !== targetHash) {
        window.history.replaceState(null, "", newUrl);
      }
    }

    if (!animate || !prevPane) {
      for (var k = 0; k < panes.length; k++) {
        var show = panes[k].dataset.winPane === nextId;
        panes[k].classList.toggle("is-active", show);
        panes[k].hidden = !show;
      }
      requestAnimationFrame(function () { syncPill(false); });
      return;
    }

    // Smooth cross-slide + smooth height morph
    var fromH = prevPane.offsetHeight;
    stage.style.height = fromH + "px";

    prevPane.classList.add("is-leaving", forward ? "to-left" : "to-right");
    nextPane.hidden = false;
    nextPane.classList.add("is-active", "is-entering", forward ? "from-right" : "from-left");

    var toH = nextPane.offsetHeight;

    // Force initial transform frame before transitioning
    void nextPane.offsetWidth;

    requestAnimationFrame(function () {
      stage.style.height = toH + "px";
      nextPane.classList.remove("from-right", "from-left");
      syncPill(true);
    });

    cleanupPrev = function () {
      prevPane.classList.remove("is-active", "is-leaving", "to-left", "to-right");
      prevPane.hidden = true;
      nextPane.classList.remove("is-entering");
      stage.style.height = "";
    };

    animTimer = setTimeout(function () {
      animTimer = null;
      if (cleanupPrev) {
        cleanupPrev();
        cleanupPrev = null;
      }
    }, 360);

    if (window.scrollY > 40) {
      try {
        window.scrollTo({ top: 0, behavior: "smooth" });
      } catch (err) {
        window.scrollTo(0, 0);
      }
    }
  }

  // Click tab buttons
  for (var b = 0; b < tabs.length; b++) {
    (function (btn) {
      btn.addEventListener("click", function () {
        setWindow(btn.dataset.winTab, { animate: true });
      });
    })(tabs[b]);
  }

  // Keyboard ArrowLeft / ArrowRight on window dock
  dock.addEventListener("keydown", function (e) {
    if (e.key !== "ArrowLeft" && e.key !== "ArrowRight" && e.key !== "Home" && e.key !== "End") return;
    var idx = order.indexOf(activeId);
    if (idx === -1) return;
    e.preventDefault();
    var step = isRtl() ? -1 : 1;
    var nextIdx = idx;
    if (e.key === "ArrowRight") nextIdx = (idx + step + order.length) % order.length;
    else if (e.key === "ArrowLeft") nextIdx = (idx - step + order.length) % order.length;
    else if (e.key === "Home") nextIdx = 0;
    else if (e.key === "End") nextIdx = order.length - 1;
    var targetId = order[nextIdx];
    setWindow(targetId, { animate: true });
    if (tabById[targetId]) tabById[targetId].focus();
  });

  // Intercept in-page anchor links (#download, #checker, #how-it-works, #faq, #home) + brand logo on home
  document.addEventListener("click", function (e) {
    var link = e.target.closest && e.target.closest("a[href]");
    if (!link) return;
    var href = link.getAttribute("href") || "";
    if (href === "./" && link.classList.contains("brand")) {
      e.preventDefault();
      setWindow("home", { animate: true });
      return;
    }
    if (href.charAt(0) === "#") {
      var targetId = href.slice(1);
      if (paneById[targetId]) {
        e.preventDefault();
        setWindow(targetId, { animate: true });
      }
    }
  });

  // Keep FAQ accordion compact (opening one gently closes others)
  var faqItems = stage.querySelectorAll(".faq-item");
  for (var f = 0; f < faqItems.length; f++) {
    (function (det) {
      det.addEventListener("toggle", function () {
        if (!det.open) return;
        for (var o = 0; o < faqItems.length; o++) {
          if (faqItems[o] !== det && faqItems[o].open) {
            faqItems[o].open = false;
          }
        }
      });
    })(faqItems[f]);
  }

  // Smooth touch swipe left/right on stage to switch windows on iPhone/touchscreens
  var touchStartX = 0;
  var touchStartY = 0;
  var touchTracking = false;

  stage.addEventListener("touchstart", function (e) {
    if (!e.touches || e.touches.length !== 1) return;
    var tag = (e.target && e.target.tagName) || "";
    if (tag === "INPUT" || tag === "SELECT" || tag === "TEXTAREA") return;
    touchTracking = true;
    touchStartX = e.touches[0].clientX;
    touchStartY = e.touches[0].clientY;
  }, { passive: true });

  stage.addEventListener("touchend", function (e) {
    if (!touchTracking || !e.changedTouches || !e.changedTouches.length) return;
    touchTracking = false;
    var dx = e.changedTouches[0].clientX - touchStartX;
    var dy = e.changedTouches[0].clientY - touchStartY;
    if (Math.abs(dx) < 64 || Math.abs(dx) < Math.abs(dy) * 1.8) return;
    var idx = order.indexOf(activeId);
    var goNext = isRtl() ? dx > 0 : dx < 0;
    var targetIdx = goNext ? idx + 1 : idx - 1;
    if (targetIdx >= 0 && targetIdx < order.length) {
      setWindow(order[targetIdx], { animate: true });
    }
  }, { passive: true });

  // Sync on URL hashchange
  window.addEventListener("hashchange", function () {
    var h = (location.hash || "").replace(/^#/, "");
    if (h && paneById[h]) {
      setWindow(h, { animate: true, updateHash: false });
    } else if (!h) {
      setWindow("home", { animate: true, updateHash: false });
    }
  });

  // Sync labels + pill position whenever language changes or window resizes
  window.addEventListener("voiceonly:langchange", function () {
    syncTabLabels();
    requestAnimationFrame(function () { syncPill(false); });
  });

  var resizeTimer = null;
  window.addEventListener("resize", function () {
    clearTimeout(resizeTimer);
    resizeTimer = setTimeout(function () { syncPill(false); }, 60);
  });

  if (document.fonts && document.fonts.ready) {
    document.fonts.ready.then(function () { syncPill(false); });
  }

  // Activate smooth-window mode cleanly
  document.documentElement.classList.add("has-windows");
  syncTabLabels();
  var initHash = (location.hash || "").replace(/^#/, "");
  var startId = paneById[initHash] ? initHash : order[0];
  setWindow(startId, { animate: false, updateHash: false, force: true });
  if (initHash) {
    window.scrollTo(0, 0);
    requestAnimationFrame(function () { window.scrollTo(0, 0); });
    setTimeout(function () { window.scrollTo(0, 0); }, 60);
  }

  // Download section 3-platform switcher (TV · PC · Phones)
  var dlTablist = document.querySelector("[data-dl-tablist]");
  if (dlTablist) {
    var dlTabs = Array.prototype.slice.call(dlTablist.querySelectorAll("[data-dl-tab]"));
    var dlPanels = Array.prototype.slice.call(document.querySelectorAll("[data-dl-panel]"));

    function setDlPlatform(id) {
      for (var d = 0; d < dlTabs.length; d++) {
        var on = dlTabs[d].dataset.dlTab === id;
        dlTabs[d].classList.toggle("is-active", on);
        dlTabs[d].setAttribute("aria-selected", on ? "true" : "false");
        dlTabs[d].setAttribute("tabindex", on ? "0" : "-1");
      }
      for (var p = 0; p < dlPanels.length; p++) {
        var show = dlPanels[p].dataset.dlPanel === id;
        dlPanels[p].classList.toggle("is-active", show);
        dlPanels[p].hidden = !show;
      }
    }

    dlTablist.addEventListener("click", function (ev) {
      var btn = ev.target.closest("[data-dl-tab]");
      if (!btn) return;
      setDlPlatform(btn.dataset.dlTab);
    });

    dlTablist.addEventListener("keydown", function (ev) {
      var btn = ev.target.closest("[data-dl-tab]");
      if (!btn) return;
      var idx = dlTabs.indexOf(btn);
      if (idx === -1) return;
      var rtl = isRtl();
      var nextIdx = -1;
      if (ev.key === "ArrowRight") nextIdx = (idx + (rtl ? -1 : 1) + dlTabs.length) % dlTabs.length;
      else if (ev.key === "ArrowLeft") nextIdx = (idx + (rtl ? 1 : -1) + dlTabs.length) % dlTabs.length;
      else if (ev.key === "Home") nextIdx = 0;
      else if (ev.key === "End") nextIdx = dlTabs.length - 1;
      if (nextIdx !== -1) {
        ev.preventDefault();
        setDlPlatform(dlTabs[nextIdx].dataset.dlTab);
        dlTabs[nextIdx].focus();
      }
    });

    try {
      var initDl = new URLSearchParams(location.search).get("dl");
      if (initDl === "tv" || initDl === "pc" || initDl === "phones") {
        setDlPlatform(initDl);
      }
    } catch (e) {}
  }
})();
