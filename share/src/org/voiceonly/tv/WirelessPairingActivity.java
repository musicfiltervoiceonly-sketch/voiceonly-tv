package org.voiceonly.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;

/**
 * Route B Wireless Debugging pairing screen (Android 11–16, Espresso & Forged Gold 3-plane layout):
 *  - Primary: Phone QR Pairing (local-LAN HTTP server on :47815 with random token & 5 min timeout;
 *    stays alive while the user opens TV Settings -> Wireless Debugging -> Pair device with pairing code).
 *  - Fallback: Remote-only 6-digit pairing code + port entry dialog.
 *  - Ethernet/Wi-Fi-OFF warning banner when Android 14 disables Wireless Debugging on Ethernet-only TVs.
 */
public class WirelessPairingActivity extends Activity {
    private static volatile PairingServer activeServer;
    private static volatile boolean pairedSuccess;
    private static volatile long pairedAtNs;
    private static volatile int lastSeenPort;
    private static volatile String lastStatus = "";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private TvOsUi.StatusBadge badge;
    private TvOsUi.MetricCard ethWarnCard;
    private TvOsUi.MetricCard statusCard;
    private ImageView qrView;
    private TextView urlText;
    private AlertDialog activeDialog;
    private String renderedQrUrl;
    private boolean leavingForSettings;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dir = TvOsUi.layoutDir(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout wrap = new FrameLayout(this);
        int colW = TvOsUi.contentWidthPx(this, 800, 24);
        int padH = TvOsUi.dp(this, 24), padV = TvOsUi.dp(this, 10);
        wrap.setPadding(padH, padV, padH, padV);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(dir);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        wrap.addView(col, new FrameLayout.LayoutParams(
                colW, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // ---- Plane 2: Editorial Header ----
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutDirection(dir);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutDirection(dir);
        titleCol.setGravity(Gravity.START);

        titleCol.addView(TvOsUi.eyebrow(this,
                Lang.t(this, "اقتران محلي آمن عبر الهاتف · TLS 1.3", "Local Phone QR Pairing · TLS 1.3"),
                true));
        titleCol.addView(TvOsUi.editorialTitle(this,
                Lang.t(this, "الاقتران اللاسلكي (Android TV 12–16)", "Wireless Debugging Pairing (Android TV 12–16)"), 23));

        TextView sub = new TextView(this);
        sub.setText(Lang.t(this,
                "امسح رمز QR بهاتفك (نفس شبكة Wi-Fi)، ثم افتح إعدادات التلفزيون وأدخل الرمز المكوّن من 6 أرقام من هاتفك",
                "Scan the QR code with your phone (same Wi-Fi), open TV Settings, and type the 6-digit pairing code on your phone"));
        sub.setTextSize(11.5f);
        sub.setTextColor(TvOsUi.TEXT_SECONDARY);
        sub.setTextDirection(TvOsUi.textDir(this));
        sub.setGravity(Gravity.START);
        titleCol.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, -2, 1f);
        tcLp.setMarginEnd(TvOsUi.dp(this, 12));
        header.addView(titleCol, tcLp);

        badge = new TvOsUi.StatusBadge(this);
        header.addView(badge);
        col.addView(header, new LinearLayout.LayoutParams(-1, -2));

        col.addView(TvOsUi.hairlineRule(this, 6));

        // ---- Compact 2-Column Landscape Stage: Left = QR + Steps, Right = Clickable Actions ABOVE Live Status ----
        LinearLayout mainRow = new LinearLayout(this);
        mainRow.setOrientation(LinearLayout.HORIZONTAL);
        mainRow.setGravity(Gravity.CENTER_VERTICAL);
        mainRow.setLayoutDirection(dir);
        mainRow.setClipChildren(false);
        mainRow.setClipToPadding(false);

        // Left column: QR + concise steps card
        LinearLayout qrCard = new LinearLayout(this);
        qrCard.setOrientation(LinearLayout.VERTICAL);
        qrCard.setGravity(Gravity.CENTER_HORIZONTAL);
        qrCard.setLayoutDirection(dir);
        qrCard.setPadding(TvOsUi.dp(this, 14), TvOsUi.dp(this, 12), TvOsUi.dp(this, 14), TvOsUi.dp(this, 12));
        qrCard.setBackground(TvOsUi.pill(TvOsUi.CARD_INSET, TvOsUi.dp(this, 15), Math.max(1, TvOsUi.dp(this, 1)), TvOsUi.CARD_RIM));

        int qrPx = TvOsUi.dp(this, 140);
        qrView = new ImageView(this);
        qrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrView.setBackground(TvOsUi.pill(TvOsUi.TEXT_PRIMARY, TvOsUi.dp(this, 11), Math.max(1, TvOsUi.dp(this, 1.5f)), TvOsUi.CARD_RIM_GOLD));
        int qp = TvOsUi.dp(this, 5);
        qrView.setPadding(qp, qp, qp, qp);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(qrPx, qrPx);
        qLp.bottomMargin = TvOsUi.dp(this, 6);
        qrCard.addView(qrView, qLp);

        urlText = new TextView(this);
        urlText.setTextSize(10.5f);
        urlText.setTypeface(Typeface.MONOSPACE);
        urlText.setTextColor(TvOsUi.SIGNAL_GOLD_LIGHT);
        urlText.setGravity(Gravity.CENTER_HORIZONTAL);
        urlText.setTextDirection(View.TEXT_DIRECTION_LTR);
        LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(-1, -2);
        urlLp.bottomMargin = TvOsUi.dp(this, 6);
        qrCard.addView(urlText, urlLp);

        TextView stepsTitle = new TextView(this);
        stepsTitle.setText(Lang.t(this, "خطوات الاقتران بالهاتف", "Phone QR Pairing Steps"));
        stepsTitle.setTextSize(13.5f);
        stepsTitle.setTypeface(TvOsUi.bodyMedium(true));
        stepsTitle.setTextColor(TvOsUi.TEXT_PRIMARY);
        stepsTitle.setTextDirection(TvOsUi.textDir(this));
        stepsTitle.setGravity(Gravity.START);
        qrCard.addView(stepsTitle, new LinearLayout.LayoutParams(-1, -2));

        TextView stepsBody = new TextView(this);
        stepsBody.setText(Lang.t(this,
                "1. امسح رمز QR بكاميرا هاتفك لفتح صفحة الاقتران.\n"
                + "2. اضغط «افتح إعدادات التلفزيون» ← خيارات المطوّرين ← فعّل «تصحيح الأخطاء اللاسلكي».\n"
                + "3. اختر «إقران الجهاز برمز الإقران» وأبقِ النافذة مفتوحة.\n"
                + "4. أدخل الرمز (6 أرقام) في هاتفك واضغط إقران.",
                "1. Scan the QR code with your phone to open the pairing page.\n"
                + "2. Press \"Open TV Settings\" → Developer Options → turn ON \"Wireless debugging\".\n"
                + "3. Choose \"Pair device with pairing code\" and KEEP it open.\n"
                + "4. Enter the 6-digit code on your phone and tap Pair."));
        stepsBody.setTextSize(11f);
        stepsBody.setTextColor(TvOsUi.TEXT_SECONDARY);
        stepsBody.setTextDirection(TvOsUi.textDir(this));
        stepsBody.setGravity(Gravity.START);
        stepsBody.setPadding(0, TvOsUi.dp(this, 3), 0, 0);
        qrCard.addView(stepsBody, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout.LayoutParams leftColLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        leftColLp.setMarginEnd(TvOsUi.dp(this, 12));
        mainRow.addView(qrCard, leftColLp);

        // Right column: Clickable actions AT THE TOP, non-clickable Live Status BELOW
        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setLayoutDirection(dir);
        rightCol.setClipChildren(false);
        rightCol.setClipToPadding(false);

        int gap = TvOsUi.dp(this, 6);
        TvOsUi.SettingRow openSettingsRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "افتح إعدادات التلفزيون (تصحيح الأخطاء اللاسلكي)", "Open TV Settings (Wireless Debugging)"),
                Lang.t(this, "يبقي خادم الاقتران نشطًا لـ 5 دقائق بينما تفتح نافذة رمز الإقران",
                        "Keeps the phone QR server running for 5 min while you open the pairing dialog"),
                false, true);
        openSettingsRow.setOnClickListener(v -> {
            if (openDevSettings()) {
                leavingForSettings = true;
            } else {
                lastStatus = Lang.t(this,
                        "تعذر فتح إعدادات التلفزيون تلقائيًا — افتح الإعدادات ← خيارات المطوّرين يدويًا",
                        "Could not open TV Settings automatically — open Settings → Developer Options manually");
                updateUi();
            }
        });
        rightCol.addView(openSettingsRow, rowLp(gap));

        TvOsUi.SettingRow manualRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "إدخال الرمز بالريموت فقط (بديل بدون هاتف)", "Enter 6-Digit Code & Port on TV (Remote)"),
                Lang.t(this, "للأجهزة التي تُبقي منفذ الإقران مفتوحًا بعد الرجوع من الإعدادات",
                        "For TVs that keep the pairing port active after returning from Settings"),
                false, false);
        manualRow.setOnClickListener(v -> showManualEntryDialog());
        rightCol.addView(manualRow, rowLp(TvOsUi.dp(this, 8)));

        statusCard = new TvOsUi.MetricCard(this, Lang.t(this, "حالة الاقتران المباشرة", "Live Pairing Status"));
        rightCol.addView(statusCard, rowLp(0));

        mainRow.addView(rightCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.05f));
        col.addView(mainRow, rowLp(TvOsUi.dp(this, 6)));

        // Non-clickable Ethernet + Wi-Fi OFF Warning Banner BELOW clickables
        ethWarnCard = new TvOsUi.MetricCard(this,
                Lang.t(this, "تنبيه مهم — كابل الشبكة مع Wi-Fi مغلق", "Important — Ethernet with Wi-Fi Turned OFF"));
        ethWarnCard.setData(TvOsUi.STATE_DANGER,
                Lang.t(this, "فعّل Wi-Fi على التلفزيون حتى يعمل الاقتران اللاسلكي",
                        "Keep Wi-Fi Switched ON for Wireless Debugging"),
                Lang.t(this,
                        "نظام Android TV 14 يعطّل «تصحيح الأخطاء اللاسلكي» عند إغلاق Wi-Fi حتى مع كابل Ethernet. اترك Wi-Fi مفعّلًا.",
                        "Android TV 14 disables Wireless Debugging whenever Wi-Fi is OFF — even over Ethernet. Leave Wi-Fi ON in Network Settings."));
        col.addView(ethWarnCard, rowLp(0));

        scroll.addView(wrap);
        setContentView(TvOsUi.stageRoot(this, scroll));

        startOrAttachServer();
        updateUi();
        openSettingsRow.requestFocus();
    }

    private static final class ServerCallback implements PairingServer.Callback {
        private final Context app;
        private final WeakReference<WirelessPairingActivity> ref;

        ServerCallback(Context app, WirelessPairingActivity activity) {
            this.app = app.getApplicationContext();
            this.ref = activity != null ? new WeakReference<>(activity) : null;
        }

        private void postUi() {
            if (ref == null) return;
            WirelessPairingActivity a = ref.get();
            if (a != null) a.postUpdateUi();
        }

        @Override public void onPairingPortSeen(int port) {
            lastSeenPort = port;
            postUi();
        }

        @Override public void onPairingSuccess() {
            pairedSuccess = true;
            pairedAtNs = System.nanoTime();
            lastStatus = "PAIRED";
            AdbConnector.markRouteBPaired(app);
            playChime();
            MAIN.postDelayed(() -> stopServer(app), 500);
            Keeper.set(app, true);
            KeeperJob.schedule(app);
            Keeper.ensure(app, true, false, this::postUi);
            postUi();
        }

        @Override public void onStatusText(String msg) {
            lastStatus = msg;
            postUi();
        }
    }

    private void postUpdateUi() {
        ui.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            updateUi();
        });
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) { }
            activeDialog = null;
        }
    }

    private void resetStalePairedFlag() {
        if (!pairedSuccess) return;
        if (Keeper.adbReady || FilterService.isHealthy()) return;
        String raw = Keeper.status == null ? "" : Keeper.status;
        boolean adbBroken = raw.contains("Can't reach") || raw.contains("wasn't allowed") || "STUCK_ADB_PROMPT".equals(raw);
        if (adbBroken || (System.nanoTime() - pairedAtNs) > 15_000_000_000L) {
            pairedSuccess = false;
        }
    }

    private void startOrAttachServer() {
        resetStalePairedFlag();
        if (pairedSuccess) {
            refreshQr(activeServer);
            return;
        }
        PairingServer srv = activeServer;
        if (srv != null && !srv.isRunning()) {
            stopServer(getApplicationContext());
            srv = null;
        }
        if (srv != null) {
            srv.setCallback(new ServerCallback(getApplicationContext(), this));
            srv.refreshLanIp();
        } else {
            lastSeenPort = 0;
            lastStatus = "";
            try {
                srv = new PairingServer(this, new ServerCallback(getApplicationContext(), this));
                srv.start();
                activeServer = srv;
            } catch (Exception e) {
                lastStatus = "Server error: " + e.getMessage();
            }
        }
        refreshQr(srv);
    }

    private void refreshQr(PairingServer srv) {
        if (isFinishing() || isDestroyed()) return;
        if (pairedSuccess) {
            renderedQrUrl = null;
            qrView.setVisibility(View.GONE);
            urlText.setTextDirection(TvOsUi.textDir(this));
            urlText.setText(Lang.t(this,
                    "✓ تم الاقتران اللاسلكي بنجاح",
                    "✓ Wireless Debugging paired"));
            return;
        }
        String url = srv != null ? srv.pairingUrl() : null;
        if (url == null || url.isEmpty()) {
            renderedQrUrl = null;
            qrView.setVisibility(View.GONE);
            urlText.setTextDirection(TvOsUi.textDir(this));
            urlText.setText(Lang.t(this,
                    "وصّل التلفزيون بشبكة Wi-Fi أو Ethernet أولًا لعرض رمز QR",
                    "Connect TV to Wi-Fi / LAN first to display the QR code"));
            return;
        }
        qrView.setVisibility(View.VISIBLE);
        urlText.setTextDirection(View.TEXT_DIRECTION_LTR);
        urlText.setText(url);
        if (!url.equals(renderedQrUrl)) {
            renderedQrUrl = url;
            try {
                Bitmap bmp = QrCode.encode(url).toBitmap(TvOsUi.dp(this, 160));
                qrView.setImageBitmap(bmp);
            } catch (Throwable ignored) { }
        }
    }

    private static void stopServer(Context app) {
        PairingServer s = activeServer;
        activeServer = null;
        if (s != null) {
            // Preserve app-only callback so any in-flight SPAKE2 pairing still completes & enables filter.
            s.setCallback(app != null ? new ServerCallback(app.getApplicationContext(), null) : null);
            s.close();
        }
    }

    private static void playChime() {
        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55);
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 250);
            MAIN.postDelayed(tg::release, 400);
        } catch (Throwable ignored) { }
    }

    private boolean openDevSettings() {
        String[] actions = {Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, Settings.ACTION_SETTINGS};
        for (String a : actions) {
            try {
                startActivity(new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (Throwable ignored) { }
        }
        return false;
    }

    private static String normalizeDigits(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (Character.isDigit(ch)) {
                int d = Character.digit(ch, 10);
                if (d >= 0 && d <= 9) sb.append((char) ('0' + d));
            }
        }
        return sb.toString();
    }

    private void showManualEntryDialog() {
        if (isFinishing() || isDestroyed()) return;
        dismissActiveDialog();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = TvOsUi.dp(this, 20);
        box.setPadding(pad, TvOsUi.dp(this, 10), pad, TvOsUi.dp(this, 10));

        EditText codeInput = new EditText(this);
        codeInput.setHint(Lang.t(this, "رمز الإقران (6 أرقام)", "6-digit pairing code"));
        codeInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        codeInput.setSingleLine(true);
        codeInput.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        box.addView(codeInput);

        EditText portInput = new EditText(this);
        int detected = activeServer != null ? activeServer.detectedPairingPort() : lastSeenPort;
        portInput.setHint(Lang.t(this, "المنفذ (مثل 37123)", "Pairing port (e.g. 37123)"));
        if (detected > 0) portInput.setText(String.valueOf(detected));
        portInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        portInput.setSingleLine(true);
        portInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        box.addView(portInput);

        activeDialog = TvOsUi.dialogBuilder(this)
                .setTitle(Lang.t(this, "إقران لاسلكي بالريموت", "Remote Wireless Pairing"))
                .setView(box)
                .setPositiveButton(Lang.t(this, "إقران الآن", "Pair Now"), (d, w) -> {
                    String cleanCode = normalizeDigits(codeInput.getText().toString());
                    if (cleanCode.length() != 6) {
                        lastStatus = Lang.t(this,
                                "أدخل رمز الإقران المكوّن من 6 أرقام بالضبط",
                                "Please enter the exact 6-digit pairing code");
                        updateUi();
                        return;
                    }
                    String rawPort = portInput.getText().toString().trim();
                    String cleanPort = normalizeDigits(rawPort);
                    int port = 0;
                    if (!rawPort.isEmpty()) {
                        try {
                            port = cleanPort.isEmpty() ? -1 : Integer.parseInt(cleanPort);
                        } catch (NumberFormatException ignored) {
                            port = -1;
                        }
                        if (port < 1 || port > 65535) {
                            lastStatus = Lang.t(this,
                                    "رقم المنفذ غير صالح (يجب أن يكون بين 1 و 65535)",
                                    "Invalid port number (must be between 1 and 65535)");
                            updateUi();
                            return;
                        }
                    } else if (activeServer == null) {
                        lastStatus = Lang.t(this,
                                "أدخل رقم المنفذ الظاهر على التلفزيون (1–65535)",
                                "Enter the pairing port shown on your TV (1–65535)");
                        updateUi();
                        return;
                    }
                    final int finalPort = port;
                    final Context app = getApplicationContext();
                    lastStatus = Lang.t(this, "جاري الاقتران…", "Pairing…");
                    updateUi();
                    new Thread(() -> {
                        PairingServer srv = activeServer;
                        String err;
                        if (srv != null && srv.isRunning()) {
                            err = srv.attemptPair(cleanCode, finalPort);
                        } else if (finalPort <= 0) {
                            err = Lang.t(app,
                                    "أدخل رقم المنفذ الظاهر على التلفزيون (1–65535)",
                                    "Enter the pairing port shown on your TV (1–65535)");
                        } else {
                            String lanIp = PairingServer.findLanIpv4(app);
                            String[] hosts = (lanIp != null && !lanIp.isEmpty() && !"127.0.0.1".equals(lanIp))
                                    ? new String[]{"127.0.0.1", lanIp} : new String[]{"127.0.0.1"};
                            err = null;
                            boolean ok = false;
                            for (String h : hosts) {
                                try {
                                    AdbTlsClient.pair(app.getFilesDir(), h, finalPort, cleanCode);
                                    ok = true;
                                    break;
                                } catch (Exception e) {
                                    err = e.getMessage();
                                    if (!(e instanceof java.net.ConnectException || e instanceof java.net.NoRouteToHostException)) break;
                                }
                            }
                            if (ok) {
                                pairedSuccess = true;
                                pairedAtNs = System.nanoTime();
                                lastStatus = "PAIRED";
                                AdbConnector.markRouteBPaired(app);
                                playChime();
                                err = null;
                                Keeper.set(app, true);
                                KeeperJob.schedule(app);
                                Keeper.ensure(app, true, false, this::postUpdateUi);
                            }
                        }
                        if (err != null) lastStatus = err;
                        postUpdateUi();
                    }, "pair-manual").start();
                })
                .setNegativeButton(Lang.t(this, "إلغاء", "Cancel"), null)
                .show();
        TvOsUi.applyDialogDirection(activeDialog, this);
    }

    private void updateUi() {
        if (isFinishing() || isDestroyed()) return;
        boolean ethWarn = AdbConnector.isEthernetWithWifiOff(this);
        ethWarnCard.setVisibility(ethWarn ? View.VISIBLE : View.GONE);

        if (pairedSuccess || Keeper.adbReady) {
            badge.setStatus(TvOsUi.STATE_ACTIVE, Lang.t(this, "تم الاقتران!", "Paired!"));
            statusCard.setData(TvOsUi.STATE_ACTIVE,
                    Lang.t(this, "تم الاقتران اللاسلكي بنجاح!", "Wireless Debugging Paired Successfully!"),
                    Lang.t(this, "يتم الآن تفعيل التشغيل التلقائي بعد إعادة التشغيل وتشغيل الفلتر…",
                            "Enabling unattended reboot recovery and starting the filter…"));
        } else if (lastSeenPort > 0) {
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "تم رصد المنفذ", "Port Ready"));
            statusCard.setData(TvOsUi.STATE_WARN,
                    Lang.fmt(this, "تم اكتشاف منفذ الاقتران تلقائيًا (%d)",
                            "Pairing port detected automatically (%d)", lastSeenPort),
                    Lang.t(this, "أدخل الرمز المكوّن من 6 أرقام في هاتفك الآن",
                            "Enter the 6-digit pairing code on your phone now"));
        } else if (lastStatus != null && !lastStatus.isEmpty() && !"PAIRED".equals(lastStatus)) {
            boolean isErr = lastStatus.toLowerCase(java.util.Locale.US).contains("error")
                    || lastStatus.toLowerCase(java.util.Locale.US).contains("fail")
                    || lastStatus.toLowerCase(java.util.Locale.US).contains("invalid")
                    || lastStatus.contains("تعذر") || lastStatus.contains("غير صالح");
            int st = isErr ? TvOsUi.STATE_DANGER : TvOsUi.STATE_WARN;
            badge.setStatus(st, isErr ? Lang.t(this, "تعذّر الاقتران", "Pairing Error") : Lang.t(this, "جاري الانتظار", "Waiting"));
            statusCard.setData(st, lastStatus,
                    Lang.t(this, "تأكد أن هاتفك والتلفزيون على نفس الشبكة المحلية",
                            "Ensure your phone and TV are on the same local Wi-Fi/LAN"));
        } else {
            badge.setStatus(TvOsUi.STATE_IDLE, Lang.t(this, "جاهز للمسح", "Ready to Scan"));
            statusCard.setData(TvOsUi.STATE_IDLE,
                    Lang.t(this, "خادم الاقتران المحلي جاهز (يُغلق تلقائيًا بعد 5 دقائق)",
                            "Local pairing server active (auto-closes after 5 minutes)"),
                    Lang.t(this, "امسح رمز QR بهاتفك ثم افتح إعدادات التلفزيون",
                            "Scan the QR code with your phone, then open TV Settings"));
        }
    }

    private static LinearLayout.LayoutParams rowLp(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    @Override protected void onResume() {
        super.onResume();
        leavingForSettings = false;
        Keeper.setUiForeground(true);
        resetStalePairedFlag();
        PairingServer srv = activeServer;
        if (!pairedSuccess && (srv == null || !srv.isRunning())) {
            startOrAttachServer();
        } else if (srv != null && srv.isRunning()) {
            srv.setCallback(new ServerCallback(getApplicationContext(), this));
            srv.refreshLanIp();
            refreshQr(srv);
        }
        updateUi();
    }

    @Override protected void onPause() {
        Keeper.setUiForeground(false);
        super.onPause();
    }

    @Override protected void onStop() {
        super.onStop();
        if (!leavingForSettings) {
            stopServer(getApplicationContext());
        }
    }

    @Override protected void onDestroy() {
        dismissActiveDialog();
        ui.removeCallbacksAndMessages(null);
        PairingServer srv = activeServer;
        if (srv != null) {
            srv.setCallback(new ServerCallback(getApplicationContext(), null));
        }
        if (!leavingForSettings && isFinishing()) {
            stopServer(getApplicationContext());
        }
        super.onDestroy();
    }
}
