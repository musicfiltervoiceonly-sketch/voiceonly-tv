/* Music Filter TV — Zero-server, zero-injection #fragment error code decoder.
 * Reads ONLY window.location.hash (never sent to web server logs), validates every
 * field against strict allow-lists/regexes, and renders exclusively via textContent. */
(function () {
  "use strict";

  var CATALOG = {
    "MF-101": {
      enTitle: "TV OS Older Than Android 10",
      arTitle: "نظام التلفزيون أقدم من Android 10",
      enFix: "Android TV audio capture requires Android 10 (API 29) or newer. Plugging in an HDMI Google TV / Android TV 10+ streaming box solves this completely.",
      arFix: "التقاط الصوت يتطلب Android 10 (API 29) فأحدث. توصيل جهاز بث Google TV / Android TV عبر HDMI يحل المشكلة بالكامل."
    },
    "MF-102": {
      enTitle: "Missing DynamicsProcessing Audio HAL",
      arTitle: "مكوّن الصوت DynamicsProcessing غير متوفر",
      enFix: "This TV's firmware omits Android's DynamicsProcessing audio effect needed to mute original music. An HDMI Google TV streaming box works on this TV.",
      arFix: "نظام الصوت في هذا التلفزيون لا يتضمن DynamicsProcessing المطلوب لكتم الموسيقى الأصلية. يمكن استخدام جهاز بث Android/Google TV عبر HDMI."
    },
    "MF-103": {
      enTitle: "TV Processor Too Slow (> 14 ms/step)",
      arTitle: "معالج التلفزيون أبطأ من العزل الفوري",
      enFix: "Even in Lite K=4 mode, this TV's CPU took longer than 14 ms per frame. Filtering was blocked safely to prevent audio stuttering.",
      arFix: "تجاوز المعالج 14 مللي ثانية للإطار حتى في الوضع الخفيف K=4. تم الإيقاف الآمن لتفادي تقطّع الصوت."
    },
    "MF-201": {
      enTitle: "TV Debugging Service Unreachable",
      arTitle: "خدمة التصحيح غير متاحة (مغلقة)",
      enFix: "Enable Developer Options → USB Debugging (or Wireless Debugging + QR Pairing on Android TV 12–16), then press Connect & Start.",
      arFix: "فعّل خيارات المطوّرين ← تصحيح أخطاء USB (أو التصحيح اللاسلكي + الاقتران عبر QR في Android TV 12–16)، ثم اضغط ربط وتشغيل."
    },
    "MF-202": {
      enTitle: "Debugging Approval Denied or Stuck",
      arTitle: "نافذة السماح بالتصحيح مرفوضة أو عالقة",
      enFix: "In TV Settings → Developer Options, toggle USB Debugging OFF then ON again, return to Music Filter, press Reconnect, and tick 'Always allow'.",
      arFix: "في إعدادات التلفزيون ← خيارات المطوّرين، أطفئ «تصحيح أخطاء USB» ثم أعد تشغيله، ثم ارجع واضغط إعادة الربط وضع صح على «السماح دائمًا»."
    },
    "MF-203": {
      enTitle: "Ethernet with Wi-Fi OFF (Android TV 14+)",
      arTitle: "كابل Ethernet مع Wi-Fi مغلق (Android TV 14+)",
      enFix: "Android TV 14 disables Wireless Debugging whenever the Wi-Fi toggle is OFF, even on Ethernet. Leave Wi-Fi toggled ON in TV Network Settings.",
      arFix: "نظام Android TV 14 يوقف التصحيح اللاسلكي عندما يكون Wi-Fi مغلقًا حتى مع كابل الشبكة. اترك Wi-Fi مفعّلًا في إعدادات الشبكة."
    },
    "MF-204": {
      enTitle: "Local Audio Helper Failed to Start",
      arTitle: "تعذّر تشغيل مساعد كتم الموسيقى المحلي",
      enFix: "Restart the TV (hold Power → Restart), open Music Filter, and press Reconnect & Verify Permissions.",
      arFix: "أعد تشغيل التلفزيون بالكامل، ثم افتح فلتر الموسيقى واضغط «إصلاح أو إعادة ربط الفلتر»."
    },
    "MF-301": {
      enTitle: "Audio Capture Permission Refused (PROJECT_MEDIA)",
      arTitle: "رفض التلفزيون صلاحية التقاط الصوت (PROJECT_MEDIA)",
      enFix: "Press Reconnect & Verify Permissions so the TV re-grants PROJECT_MEDIA and RECORD_AUDIO cleanly.",
      arFix: "اضغط «إصلاح أو إعادة ربط الفلتر» لإعادة منح صلاحيات التقاط الصوت PROJECT_MEDIA و RECORD_AUDIO."
    },
    "MF-302": {
      enTitle: "Filter Foreground Service Failed to Start",
      arTitle: "تعذّر بدء خدمة الفلتر",
      enFix: "Verify RECORD_AUDIO & PROJECT_MEDIA via Reconnect. On strict OEM TVs, disable battery/app restrictions for Music Filter in TV Settings → Apps.",
      arFix: "اضغط إعادة الربط للتحقق من الصلاحيات، وتأكد من عدم تقييد التطبيق في الخلفية من إعدادات التلفزيون ← التطبيقات."
    },
    "MF-401": {
      enTitle: "AI Engine Stopped Safely During Hardware Check",
      arTitle: "توقّف محرك الذكاء الاصطناعي بأمان أثناء الفحص",
      enFix: "The isolated :bench process exited natively while testing ONNX Runtime. Please share this short code so we can add support for your TV chipset.",
      arFix: "توقّف فحص العتاد المعزول بأمان أثناء اختبار محرك الذكاء الاصطناعي. شارك هذا الكود المختصر معنا لإضافة دعم معالج تلفزيونك."
    },
    "MF-402": {
      enTitle: "Hardware Self-Check Interrupted Early",
      arTitle: "تقطّع فحص العتاد قبل اكتماله",
      enFix: "The TV closed the short self-check process early (low RAM or OEM task killer like Daily Manage). Close heavy apps or whitelist Music Filter and retry.",
      arFix: "أغلق التلفزيون عملية الفحص المؤقتة بسبب انخفاض الذاكرة أو مدير المهام (مثل Daily Manage). أضف التطبيق للاستثناءات ثم أعد المحاولة."
    },
    "MF-501": {
      enTitle: "Previous App Exception",
      arTitle: "خطأ داخلي سابق في التطبيق",
      enFix: "The previous session ended with an unhandled Java exception. Share the short anonymous code below so we can pinpoint and fix it.",
      arFix: "حدث خطأ داخلي في الجلسة السابقة. شارك الكود المختصر المجهول بالأسفل لمساعدتنا في إصلاحه سريعًا."
    },
    "MF-502": {
      enTitle: "Previous Native Process Crash",
      arTitle: "توقّف أصلي سابق في النظام",
      enFix: "The previous session exited with a native OS signal (e.g. SIGILL/SIGSEGV). Share the short code below so we can inspect your TV's chipset compatibility.",
      arFix: "أُغلق التطبيق سابقًا بإشارة أصلية من النظام (مثل SIGILL/SIGSEGV). شارك الكود المختصر معنا لفحص توافق معالج التلفزيون."
    },
    "MF-503": {
      enTitle: "Closed by Low TV Memory (LMKD)",
      arTitle: "أُغلق التطبيق بسبب انخفاض ذاكرة التلفزيون",
      enFix: "Android terminated the active filter because TV RAM ran low. Enable optional 'Low-RAM Guard' inside Tools → Updates, Low-RAM & Safe Uninstall.",
      arFix: "أغلق النظام الفلتر لنفاد ذاكرة التلفزيون. فعّل خيار «حماية الذاكرة المنخفضة» من تبويب الأدوات ← التحديثات والذاكرة."
    },
    "MF-504": {
      enTitle: "Closed by TV System / Task Killer",
      arTitle: "أُغلق التطبيق بواسطة مدير مهام التلفزيون",
      enFix: "A TV optimizer (such as Skyworth/Panasonic Daily Manage or TCL T-Guard) closed Music Filter while active. Whitelist Music Filter inside it or disable the optimizer in TV Settings → Apps.",
      arFix: "أغلق مدير مهام التلفزيون (مثل Daily Manage أو T-Guard) التطبيق أثناء عمله. أضف فلتر الموسيقى لقائمة الاستثناءات أو أوقف المدير من إعدادات التلفزيون ← التطبيقات."
    }
  };

  var ABI_MAP = {
    v7a: "armeabi-v7a",
    v8a: "arm64-v8a",
    x64: "x86_64",
    x86: "x86",
    unk: "unknown"
  };

  function parseSafeHash() {
    var raw = window.location.hash || "";
    if (!raw || raw.charAt(0) !== "#") return null;
    raw = raw.slice(1);
    if (raw.length > 256) return null;
    var parts = raw.split("&");
    var kv = Object.create(null);
    for (var i = 0; i < parts.length && i < 12; i++) {
      var eq = parts[i].indexOf("=");
      if (eq <= 0) continue;
      var k = parts[i].slice(0, eq);
      var v = parts[i].slice(eq + 1);
      if (k === "c" || k === "v" || k === "a" || k === "b" || k === "d" || k === "x") {
        try { v = decodeURIComponent(v); } catch (e) { continue; }
        kv[k] = v;
      }
    }
    var code = kv.c || "";
    if (!/^MF-[1-5]\d{2}$/.test(code) || !Object.prototype.hasOwnProperty.call(CATALOG, code)) {
      return null;
    }
    var ver = /^[0-9]{1,2}\.[0-9]{1,2}(\.[0-9]{1,2})?$/.test(kv.v || "") ? kv.v : "";
    var api = /^[1-9]\d?$/.test(kv.a || "") ? kv.a : "";
    var abi = Object.prototype.hasOwnProperty.call(ABI_MAP, kv.b || "") ? ABI_MAP[kv.b] : "";
    var dev = /^[A-Za-z0-9-]{1,20}$/.test(kv.d || "") ? kv.d : "";
    var detail = /^[A-Za-z0-9_.-]{1,16}$/.test(kv.x || "") ? kv.x : "";

    var segs = [code];
    if (ver) segs.push("v" + ver);
    if (api) segs.push("API" + api);
    if (abi) segs.push(abi);
    if (dev) segs.push(dev);
    if (detail) segs.push("x=" + detail);

    return {
      code: code,
      entry: CATALOG[code],
      summary: segs.join(" · ")
    };
  }

  function render() {
    var host = document.getElementById("mf-error-decoder");
    if (!host) return;
    var parsed = parseSafeHash();
    if (!parsed) {
      host.hidden = true;
      host.textContent = "";
      return;
    }
    var isAr = (document.documentElement.lang || "").toLowerCase().indexOf("ar") === 0;
    var cfg = window.VOICEONLY_CONFIG || {};
    var supportEmail = (typeof cfg.supportEmail === "string" && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cfg.supportEmail))
      ? cfg.supportEmail : "support@musicfilter.org";
    var repoUrl = (typeof cfg.repoUrl === "string" && /^https:\/\/github\.com\/[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(cfg.repoUrl))
      ? cfg.repoUrl : "https://github.com/musicfiltervoiceonly-sketch/voiceonly-tv";

    host.textContent = "";
    host.hidden = false;

    var card = document.createElement("div");
    card.className = "card";
    card.style.marginBottom = "22px";
    card.style.borderColor = "var(--accent, #1d503d)";

    var tag = document.createElement("span");
    tag.className = "card-tag tag-amber";
    tag.textContent = (isAr ? "تقرير خطأ التلفزيون · " : "TV Error Code · ") + parsed.code;
    card.appendChild(tag);

    var h2 = document.createElement("h2");
    h2.style.margin = "8px 0 6px";
    h2.textContent = isAr ? parsed.entry.arTitle : parsed.entry.enTitle;
    card.appendChild(h2);

    var fix = document.createElement("p");
    fix.style.margin = "0 0 12px";
    fix.style.color = "var(--muted)";
    fix.textContent = isAr ? parsed.entry.arFix : parsed.entry.enFix;
    card.appendChild(fix);

    var box = document.createElement("div");
    box.className = "code-box";
    var row = document.createElement("div");
    row.className = "copy-row";

    var codeText = document.createElement("div");
    codeText.className = "code-digits";
    codeText.dir = "ltr";
    codeText.style.fontSize = "14px";
    codeText.textContent = parsed.summary;
    row.appendChild(codeText);

    var copyBtn = document.createElement("button");
    copyBtn.type = "button";
    copyBtn.className = "copy-btn";
    copyBtn.textContent = isAr ? "نسخ الكود" : "Copy Code";
    copyBtn.addEventListener("click", function () {
      var done = function () {
        copyBtn.textContent = isAr ? "✓ تم النسخ" : "✓ Copied";
        setTimeout(function () { copyBtn.textContent = isAr ? "نسخ الكود" : "Copy Code"; }, 1800);
      };
      var fallbackCopy = function () {
        try {
          var ta = document.createElement("textarea");
          ta.value = parsed.summary;
          ta.setAttribute("readonly", "");
          ta.style.position = "fixed";
          ta.style.opacity = "0";
          document.body.appendChild(ta);
          ta.select();
          var ok = document.execCommand && document.execCommand("copy");
          document.body.removeChild(ta);
          if (ok) done();
        } catch (e) {}
      };
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(parsed.summary).then(done, fallbackCopy);
      } else {
        fallbackCopy();
      }
    });
    row.appendChild(copyBtn);
    box.appendChild(row);
    card.appendChild(box);

    var actions = document.createElement("div");
    actions.style.display = "flex";
    actions.style.flexWrap = "wrap";
    actions.style.gap = "10px";
    actions.style.marginTop = "12px";

    var mailLink = document.createElement("a");
    mailLink.className = "btn btn-primary";
    mailLink.href = "mailto:" + supportEmail
      + "?subject=" + encodeURIComponent("Music Filter TV Error " + parsed.code)
      + "&body=" + encodeURIComponent("Error code (anonymous): " + parsed.summary + "\n\nWhat happened:\n");
    mailLink.textContent = isAr ? "إرسال الكود عبر البريد" : "Send Code by Email";
    actions.appendChild(mailLink);

    var ghLink = document.createElement("a");
    ghLink.className = "btn btn-ghost";
    ghLink.target = "_blank";
    ghLink.rel = "noopener noreferrer";
    ghLink.href = repoUrl + "/issues/new?title="
      + encodeURIComponent("[" + parsed.code + "] TV Error Report")
      + "&body=" + encodeURIComponent("Anonymous code from TV:\n`" + parsed.summary + "`\n\nWhat happened:\n");
    ghLink.textContent = isAr ? "فتح بلاغ على GitHub" : "Open GitHub Issue";
    actions.appendChild(ghLink);

    card.appendChild(actions);

    var note = document.createElement("p");
    note.style.margin = "10px 0 0";
    note.style.fontSize = "12px";
    note.style.color = "var(--muted)";
    note.textContent = isAr
      ? "خصوصية 100%: يُقرأ هذا الرمز محليًا في متصفحك فقط ولا يُرسل إلى أي خادم إلا إذا اخترت إرساله بنفسك."
      : "100% private: this code is decoded locally in your browser (#fragment) and never sent anywhere unless you choose to send it.";
    card.appendChild(note);

    host.appendChild(card);
  }

  document.addEventListener("DOMContentLoaded", render);
  window.addEventListener("hashchange", render);
  // Re-render if user spins the language wheel
  if (typeof MutationObserver !== "undefined") {
    new MutationObserver(render).observe(document.documentElement, { attributes: true, attributeFilter: ["lang"] });
  }
})();
