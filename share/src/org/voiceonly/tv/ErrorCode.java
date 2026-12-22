package org.voiceonly.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Privacy-first, zero-network, zero-injection error code catalog (MF-101 .. MF-504)
 * and local QR report dialog.
 *
 * Security & privacy invariants:
 *  - ZERO bytes ever leave the TV: QR code is generated locally in RAM via QrCode.java.
 *  - Diagnostic tokens live strictly inside the URL #fragment (never sent to web server logs).
 *  - Only allow-listed MF-xxx codes + strictly sanitized ASCII tokens (version, API, ABI, brand, short token)
 *    are ever encoded — zero personal data, zero audio, zero IPs/Wi-Fi names, zero raw stack traces.
 */
final class ErrorCode {
    static final String MF_101 = "MF-101"; // Android < 10 (API < 29)
    static final String MF_102 = "MF-102"; // Missing DynamicsProcessing HAL
    static final String MF_103 = "MF-103"; // CPU too slow (> 14 ms/step)
    static final String MF_201 = "MF-201"; // Debugging unreachable (USB/Wireless OFF)
    static final String MF_202 = "MF-202"; // Debugging popup denied or stuck
    static final String MF_203 = "MF-203"; // Ethernet with Wi-Fi OFF on Android 14+
    static final String MF_204 = "MF-204"; // Local helper failed to start / setup failed
    static final String MF_301 = "MF-301"; // Audio capture refused (PROJECT_MEDIA / getMediaProjection)
    static final String MF_302 = "MF-302"; // Filter service failed to start (FGS / RECORD_AUDIO)
    static final String MF_401 = "MF-401"; // AI engine stopped natively in :bench
    static final String MF_402 = "MF-402"; // Hardware check interrupted early (low RAM / OEM)
    static final String MF_501 = "MF-501"; // Previous process died: Java crash
    static final String MF_502 = "MF-502"; // Previous process died: Native crash (SIGILL/SIGSEGV/etc.)
    static final String MF_503 = "MF-503"; // Previous process died: Low memory kill (LMKD)
    static final String MF_504 = "MF-504"; // Previous process died: Killed by TV/system (e.g. Daily Manage)

    private static final int MAX_QR_BYTES = 104; // QrCode.java Version 6 EC-M supports up to 106 UTF-8 bytes

    static final class Report {
        final String code;
        final String titleAr;
        final String titleEn;
        final String fixAr;
        final String fixEn;
        final String detailToken;
        final boolean historical;
        final String summaryLine;
        final String supportUrl;

        Report(String code, String titleAr, String titleEn, String fixAr, String fixEn,
               String detailToken, boolean historical, String summaryLine, String supportUrl) {
            this.code = code;
            this.titleAr = titleAr;
            this.titleEn = titleEn;
            this.fixAr = fixAr;
            this.fixEn = fixEn;
            this.detailToken = detailToken;
            this.historical = historical;
            this.summaryLine = summaryLine;
            this.supportUrl = supportUrl;
        }
    }

    /**
     * Detects the highest-priority active or previous error on this TV, or returns {@code null}
     * when the app is healthy or cleanly idle with zero errors.
     */
    static Report detect(Context c) {
        if (FilterService.isHealthy()) return null;

        SelfCheck.Result sc = SelfCheck.loadCached(c);
        boolean on = Keeper.isOn(c);
        String raw = Keeper.status == null ? "" : Keeper.status;

        // 1. Permanent hardware / OS incompatibility
        if (Build.VERSION.SDK_INT < 29 || !sc.apiOk) {
            return make(c, MF_101,
                    "النظام أقدم من Android 10",
                    "TV OS Older Than Android 10",
                    "يلتقط التطبيق الصوت عبر Android 10 (API 29) فأحدث فقط. الحل: استخدم جهاز بث Android/Google TV عبر HDMI.",
                    "Requires Android 10 (API 29) or newer for audio capture. Use an HDMI Google TV / Android TV box.",
                    "api" + Build.VERSION.SDK_INT, false);
        }
        if (!sc.nativeCrashStage.isEmpty()) {
            return make(c, MF_401,
                    "توقّف محرك الذكاء الاصطناعي بأمان",
                    "AI Engine Stopped Safely",
                    "توقّف فحص العتاد المعزول عند المرحلة (" + safeToken(sc.nativeCrashStage, 14) + ") لحماية التطبيق من الإغلاق.",
                    "Isolated hardware check stopped at stage (" + safeToken(sc.nativeCrashStage, 14) + ") to protect the app.",
                    sc.nativeCrashStage, false);
        }
        if (sc.completed && !sc.dynamicsOk) {
            return make(c, MF_102,
                    "مكوّن الصوت DynamicsProcessing مفقود",
                    "Missing DynamicsProcessing Audio HAL",
                    "نظام الصوت في هذا التلفزيون لا يتضمن DynamicsProcessing المطلوب لكتم الموسيقى الأصلية.",
                    "This TV's audio firmware lacks Android's DynamicsProcessing effect required to mute original music.",
                    "nodp", false);
        }
        if (sc.completed && sc.isSlowBlocked()) {
            return make(c, MF_103,
                    "معالج التلفزيون أبطأ من العزل الفوري",
                    "TV Processor Too Slow for Real-Time AI",
                    "تجاوز زمن الإطار 14 مللي ثانية حتى في الوضع الخفيف K=4. تم الإيقاف الآمن لتفادي تقطّع الصوت.",
                    "Frame time exceeded 14 ms even in Lite K=4 mode. Blocked safely to avoid stuttering audio.",
                    "slow", false);
        }

        // 2. Active setup / capture / service errors
        if (raw.contains("Hardware check failed:")) {
            CrashLog.Structured st = CrashLog.lastStructured(c);
            String tok = (st != null && !st.token.isEmpty()) ? st.token : "bench";
            return make(c, MF_401,
                    "توقّف محرك الذكاء الاصطناعي بأمان",
                    "AI Engine Stopped Safely",
                    "تعذّر تشغيل محرك الذكاء الاصطناعي (" + safeToken(tok, 14) + "). امسح رمز QR لإرسال الكود المختصر لنا.",
                    "AI engine failed to initialize (" + safeToken(tok, 14) + "). Scan QR to share this short code.",
                    tok, false);
        }
        if (raw.contains("Hardware check was interrupted")) {
            return make(c, MF_402,
                    "تقطّع فحص العتاد قبل اكتماله",
                    "Hardware Check Interrupted Early",
                    "أغلق التلفزيون عملية الفحص المؤقتة بسبب انخفاض الذاكرة أو مدير المهام. أعد المحاولة أو عطّل «Daily Manage».",
                    "The TV closed the isolated self-check early (low RAM or OEM task killer). Retry or whitelist in Daily Manage.",
                    "early", false);
        }
        if ("STUCK_ADB_PROMPT".equals(raw) || raw.contains("wasn't allowed")) {
            return make(c, MF_202,
                    "نافذة السماح بالتصحيح مرفوضة أو عالقة",
                    "Debugging Approval Denied or Stuck",
                    "أطفئ «تصحيح أخطاء USB» ثم أعد تشغيله في إعدادات التلفزيون، ثم اضغط إعادة الربط واختر «السماح دائمًا».",
                    "Toggle USB Debugging OFF then ON in TV Settings, press Reconnect, and tick \"Always allow\".",
                    "STUCK_ADB_PROMPT".equals(raw) ? "stuck" : "denied", false);
        }
        if (AdbConnector.isEthernetWithWifiOff(c) && on) {
            return make(c, MF_203,
                    "Wi-Fi مغلق مع كابل Ethernet (Android 14+)",
                    "Ethernet with Wi-Fi OFF (Android 14+)",
                    "نظام Android TV 14 يوقف التصحيح اللاسلكي عند إغلاق Wi-Fi. فعّل Wi-Fi في إعدادات الشبكة.",
                    "Android TV 14 disables Wireless Debugging whenever Wi-Fi is OFF. Turn Wi-Fi ON in Network Settings.",
                    "ethwifi", false);
        }
        if (raw.contains("Can't reach")) {
            return make(c, MF_201,
                    "خدمة التصحيح غير متاحة (مغلقة)",
                    "TV Debugging Service Unreachable",
                    "فعّل «تصحيح أخطاء USB» أو «التصحيح اللاسلكي» مع الاقتران عبر QR من تبويب التجهيز.",
                    "Enable USB Debugging or Wireless Debugging (with QR pairing) in the Set Up tab.",
                    "noadb", false);
        }
        if (raw.contains("refused audio capture")) {
            return make(c, MF_301,
                    "رفض التلفزيون صلاحية التقاط الصوت",
                    "TV Refused Audio Capture (PROJECT_MEDIA)",
                    "اضغط «إعادة الربط» لمنح صلاحية PROJECT_MEDIA و RECORD_AUDIO مجددًا.",
                    "Press Reconnect to re-grant PROJECT_MEDIA & RECORD_AUDIO capture permissions.",
                    "proj", false);
        }
        if (raw.startsWith("The helper didn't start:") || raw.startsWith("Set-up failed:")) {
            return make(c, MF_204,
                    "تعذّر تشغيل مساعد كتم الموسيقى المحلي",
                    "Local Audio Helper Failed to Start",
                    "أعد تشغيل التلفزيون أو اضغط «إعادة الربط» لإعادة تشغيل مساعد الصوت المحلي.",
                    "Restart the TV or press Reconnect to relaunch the local music-muting helper.",
                    raw.startsWith("Set-up failed:") ? "setup" : "helper", false);
        }
        if (raw.startsWith("Can't start")) {
            boolean isProj = raw.toLowerCase(Locale.US).contains("projection");
            return make(c, isProj ? MF_301 : MF_302,
                    isProj ? "تعذّر تهيئة التقاط الصوت" : "تعذّر بدء خدمة الفلتر",
                    isProj ? "Audio Capture Init Failed" : "Filter Service Failed to Start",
                    "تحقق من منح صلاحية RECORD_AUDIO و PROJECT_MEDIA ثم اضغط «إعادة الربط».",
                    "Verify RECORD_AUDIO & PROJECT_MEDIA permissions and press Reconnect.",
                    isProj ? "getmp" : "fgs", false);
        }

        // 3. Recorded Java crash or previous abnormal OS process exit (API 30+)
        CrashLog.Structured st = CrashLog.lastStructured(c);
        if (st != null && !st.code.isEmpty()) {
            return fromCrashCode(c, st.code, st.token);
        }
        return null;
    }

    private static Report fromCrashCode(Context c, String code, String token) {
        if (MF_401.equals(code)) {
            return make(c, MF_401,
                    "توقّف محرك الذكاء الاصطناعي بأمان",
                    "AI Engine Stopped Safely",
                    "تعذّر تشغيل محرك الذكاء الاصطناعي (" + safeToken(token, 14) + "). امسح رمز QR لإرسال الكود المختصر لنا.",
                    "AI engine failed to initialize (" + safeToken(token, 14) + "). Scan QR to share this short code.",
                    token, true);
        }
        if (MF_502.equals(code)) {
            return make(c, MF_502,
                    "أُغلق التطبيق سابقًا بخطأ أصلي في النظام",
                    "Previous Native Process Crash",
                    "توقّف التطبيق سابقًا بإشارة أصلية (" + safeToken(token, 14) + "). امسح رمز QR لإرسال الكود المختصر لنا.",
                    "The previous session ended with a native signal (" + safeToken(token, 14) + "). Scan QR to share this short code.",
                    token, true);
        }
        if (MF_503.equals(code)) {
            return make(c, MF_503,
                    "أُغلق التطبيق بسبب انخفاض ذاكرة التلفزيون",
                    "Closed by Low TV Memory (LMKD)",
                    "أغلق النظام التطبيق لنفاد الذاكرة أثناء العمل. جرّب تفعيل «حماية الذاكرة المنخفضة» من الأدوات.",
                    "Android closed the active filter due to low TV RAM. Try enabling Low-RAM Guard in Tools.",
                    token, true);
        }
        if (MF_504.equals(code)) {
            return make(c, MF_504,
                    "أُغلق التطبيق بواسطة مدير مهام التلفزيون",
                    "Closed by TV System / Task Killer",
                    "أغلق مدير مهام التلفزيون (مثل Daily Manage أو T-Guard) التطبيق أثناء عمله. أضف التطبيق لقائمة الاستثناءات أو أوقف المدير.",
                    "A TV task killer (e.g. Daily Manage / T-Guard) closed the app while active. Whitelist or disable it in TV Settings.",
                    token, true);
        }
        return make(c, MF_501,
                "تقرير خطأ سابق في التطبيق",
                "Previous App Exception",
                "حدث خطأ داخلي سابق (" + safeToken(token, 14) + "). امسح رمز QR لمساعدتنا في إصلاحه سريعًا.",
                "A previous Java error occurred (" + safeToken(token, 14) + "). Scan QR so we can fix it fast.",
                token, true);
    }

    private static Report make(Context c, String code, String titleAr, String titleEn,
                               String fixAr, String fixEn, String detail, boolean historical) {
        String ver = safeVersion(Updater.currentVersionName(c));
        String abi = abiTag();
        String dev = deviceSlug();
        String tok = safeToken(detail, 14);
        String summary = code + " · v" + ver + " · API" + Build.VERSION.SDK_INT + " · " + abi
                + (dev.isEmpty() ? "" : " · " + dev)
                + (tok.isEmpty() ? "" : " · x=" + tok);
        String url = buildSupportUrl(c, code, ver, Build.VERSION.SDK_INT, abi, dev, tok);
        return new Report(code, titleAr, titleEn, fixAr, fixEn, tok, historical, summary, url);
    }

    /** Short canonical ABI identifier safe for QR payloads. */
    static String abiTag() {
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0 && Build.SUPPORTED_ABIS[0] != null)
                ? Build.SUPPORTED_ABIS[0].toLowerCase(Locale.US) : "";
        if (abi.contains("arm64")) return "v8a";
        if (abi.contains("armeabi")) return "v7a";
        if (abi.contains("x86_64")) return "x64";
        if (abi.contains("x86")) return "x86";
        return "unk";
    }

    /** Strictly sanitized ASCII manufacturer/model slug (max 18 chars, zero personal data). */
    static String deviceSlug() {
        String mfr = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String mdl = Build.MODEL == null ? "" : Build.MODEL.trim();
        String raw = mfr.isEmpty() ? mdl
                : (mdl.isEmpty() || mdl.toLowerCase(Locale.US).startsWith(mfr.toLowerCase(Locale.US)))
                ? mdl : (mfr + "-" + mdl);
        return safeSlug(raw, 18);
    }

    static String safeVersion(String v) {
        if (v == null) return "0";
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < v.length() && sb.length() < 10; i++) {
            char ch = v.charAt(i);
            if ((ch >= '0' && ch <= '9') || ch == '.') sb.append(ch);
        }
        return sb.length() > 0 ? sb.toString() : "0";
    }

    static String safeSlug(String s, int maxLen) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(maxLen);
        boolean lastDash = true;
        for (int i = 0; i < s.length() && sb.length() < maxLen; i++) {
            char ch = s.charAt(i);
            if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                sb.append(ch);
                lastDash = false;
            } else if (!lastDash && (ch == ' ' || ch == '-' || ch == '_')) {
                sb.append('-');
                lastDash = true;
            }
        }
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '-') sb.setLength(sb.length() - 1);
        return sb.toString();
    }

    static String safeToken(String s, int maxLen) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(maxLen);
        for (int i = 0; i < s.length() && sb.length() < maxLen; i++) {
            char ch = s.charAt(i);
            if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')
                    || (ch >= '0' && ch <= '9') || ch == '_' || ch == '.' || ch == '-') {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    /**
     * Builds a strictly #fragment-only static support URL (guaranteed <= 104 UTF-8 bytes for QrCode V1-V6).
     * Because all parameters sit after '#', the phone browser keeps them local — zero web server logs.
     */
    static String buildSupportUrl(Context c, String code, String ver, int api, String abi, String dev, String tok) {
        String lang = c != null ? Lang.mode(c) : "en";
        String base = "ar".equals(lang)
                ? "https://musicfilter.org/support/#"
                : "https://musicfilter.org/" + lang + "/support/#";
        String core = base + "c=" + code + "&v=" + ver + "&a=" + api + "&b=" + abi;
        String withDev = (!dev.isEmpty() && (core.length() + 3 + dev.length()) <= MAX_QR_BYTES)
                ? core + "&d=" + dev : core;
        if (!tok.isEmpty() && (withDev.length() + 3 + tok.length()) <= MAX_QR_BYTES) {
            return withDev + "&x=" + tok;
        }
        if (!dev.isEmpty() && withDev.equals(core)) {
            int avail = MAX_QR_BYTES - core.length() - 3;
            if (avail >= 4) return core + "&d=" + dev.substring(0, Math.min(dev.length(), avail));
        }
        byte[] bytes = withDev.getBytes(StandardCharsets.UTF_8);
        return bytes.length <= MAX_QR_BYTES ? withDev : core;
    }

    /** Displays a clean, 100% local QR + error-code dialog on TV (zero network calls from TV). */
    static AlertDialog showReportDialog(Activity a, Report r, Runnable onCleared) {
        if (a == null || r == null || a.isFinishing() || a.isDestroyed()) return null;
        int dir = TvOsUi.layoutDir(a);

        LinearLayout outer = new LinearLayout(a);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setLayoutDirection(dir);
        int om = TvOsUi.dp(a, 14);
        outer.setPadding(om, TvOsUi.dp(a, 8), om, TvOsUi.dp(a, 6));

        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setLayoutDirection(dir);
        // Explicit warm parchment card surface guarantees WCAG AAA ink contrast on both dark & light OEM TV dialogs.
        root.setBackground(TvOsUi.pill(TvOsUi.CARD_HERO_REST, TvOsUi.dp(a, 14),
                Math.max(1, TvOsUi.dp(a, 1)), TvOsUi.CARD_RIM_GOLD));
        int pad = TvOsUi.dp(a, 16);
        root.setPadding(pad, pad, pad, pad);

        // Left: Crisp locally generated QR code
        try {
            int qrSz = TvOsUi.dp(a, 148);
            Bitmap bmp = QrCode.encode(r.supportUrl).toBitmap(qrSz);
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(bmp);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setBackgroundColor(0xFFFFFFFF);
            int qp = TvOsUi.dp(a, 6);
            iv.setPadding(qp, qp, qp, qp);
            LinearLayout.LayoutParams qrLp = new LinearLayout.LayoutParams(qrSz, qrSz);
            qrLp.setMarginEnd(TvOsUi.dp(a, 16));
            root.addView(iv, qrLp);
        } catch (Throwable ignored) { }

        // Right: Big code, plain-language explanation, anonymous 1-line code & privacy promise
        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutDirection(dir);
        info.setGravity(Gravity.START);

        TextView codeTv = new TextView(a);
        codeTv.setText(r.code + " — " + Lang.t(a, r.titleAr, r.titleEn));
        codeTv.setTextSize(15.5f);
        codeTv.setTypeface(TvOsUi.bodyMedium(true));
        codeTv.setTextColor(TvOsUi.STATE_DANGER);
        codeTv.setTextDirection(TvOsUi.textDir(a));
        info.addView(codeTv, new LinearLayout.LayoutParams(-1, -2));

        TextView fixTv = new TextView(a);
        fixTv.setText(Lang.t(a, r.fixAr, r.fixEn));
        fixTv.setTextSize(13f);
        fixTv.setTextColor(TvOsUi.TEXT_PRIMARY);
        fixTv.setTextDirection(TvOsUi.textDir(a));
        fixTv.setPadding(0, TvOsUi.dp(a, 6), 0, TvOsUi.dp(a, 8));
        info.addView(fixTv, new LinearLayout.LayoutParams(-1, -2));

        TextView codeBox = new TextView(a);
        codeBox.setText(r.summaryLine);
        codeBox.setTextSize(11.5f);
        codeBox.setTypeface(Typeface.MONOSPACE);
        codeBox.setTextColor(TvOsUi.TEXT_PRIMARY);
        codeBox.setTextDirection(View.TEXT_DIRECTION_LTR);
        codeBox.setBackground(TvOsUi.pill(TvOsUi.CARD_INSET, TvOsUi.dp(a, 8), 1, TvOsUi.CARD_RIM));
        int bp = TvOsUi.dp(a, 8);
        codeBox.setPadding(bp, TvOsUi.dp(a, 6), bp, TvOsUi.dp(a, 6));
        info.addView(codeBox, new LinearLayout.LayoutParams(-1, -2));

        TextView privTv = new TextView(a);
        privTv.setText(Lang.t(a,
                "امسح رمز QR بهاتفك لرؤية الحل وإرسال الكود المختصر اختياريًا — التلفزيون لا يرسل أي بيانات أو صوت أبدًا.",
                "Scan QR with your phone for steps & optional 1-tap code copy — zero personal data, zero audio, and zero bytes leave this TV."));
        privTv.setTextSize(11f);
        privTv.setTextColor(TvOsUi.TEXT_SECONDARY);
        privTv.setTextDirection(TvOsUi.textDir(a));
        privTv.setPadding(0, TvOsUi.dp(a, 7), 0, 0);
        info.addView(privTv, new LinearLayout.LayoutParams(-1, -2));

        root.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        outer.addView(root, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog.Builder b = TvOsUi.dialogBuilder(a)
                .setTitle(Lang.t(a, "الإبلاغ عن خطأ", "Error Report") + " · " + r.code)
                .setView(outer)
                .setPositiveButton(Lang.t(a, "إغلاق", "Close"), null);
        if (r.historical) {
            b.setNegativeButton(Lang.t(a, "مسح التقرير", "Clear Report"), (d, w) -> {
                CrashLog.clear(a);
                if (onCleared != null) onCleared.run();
            });
        }
        AlertDialog dialog = b.show();
        TvOsUi.applyDialogDirection(dialog, a);
        return dialog;
    }

    private ErrorCode() {}
}
