package org.voiceonly.tv;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Route B Wireless Debugging pairing screen (Android 11–16):
 *  - Primary: Phone QR Pairing (local-LAN HTTP server on :47815 with random token & 5 min timeout;
 *    stays alive while the user opens TV Settings -> Wireless Debugging -> Pair device with pairing code).
 *  - Fallback: Remote-only 6-digit pairing code + port entry dialog.
 *  - Ethernet/Wi-Fi-OFF warning banner when Android 14 disables Wireless Debugging on Ethernet-only TVs.
 */
public class WirelessPairingActivity extends Activity {
    private static volatile PairingServer activeServer;
    private static volatile boolean pairedSuccess;
    private static volatile int lastSeenPort;
    private static volatile String lastStatus = "";

    private TvOsUi.StatusBadge badge;
    private TvOsUi.MetricCard ethWarnCard;
    private TvOsUi.MetricCard statusCard;
    private ImageView qrView;
    private TextView urlText;
    private boolean leavingForSettings;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dir = TvOsUi.layoutDir(this);

        FrameLayout outer = new FrameLayout(this);
        outer.setBackground(TvOsUi.obsidianBg());
        outer.setLayoutDirection(dir);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(TvOsUi.dp(this, 44), TvOsUi.dp(this, 14), TvOsUi.dp(this, 44), TvOsUi.dp(this, 14));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(dir);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        wrap.addView(col, new FrameLayout.LayoutParams(
                TvOsUi.dp(this, 800), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // ---- Header ----
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutDirection(dir);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(-1, -2);
        hLp.bottomMargin = TvOsUi.dp(this, 10);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setGravity(Gravity.START);

        TextView title = new TextView(this);
        title.setText(Lang.t(this, "الاقتران اللاسلكي (Android TV 11–14+)", "Wireless Debugging Pairing (Android 11–14+)"));
        title.setTextSize(23);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(TvOsUi.TEXT_PRIMARY);
        title.setTextDirection(TvOsUi.textDir(this));
        titleCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText(Lang.t(this,
                "امسح رمز QR بهاتفك (نفس شبكة Wi-Fi)، ثم افتح إعدادات التلفزيون وأدخل الرمز المكوّن من 6 أرقام من هاتفك",
                "Scan the QR code with your phone (same Wi-Fi), open TV Settings, and type the 6-digit pairing code on your phone"));
        sub.setTextSize(12);
        sub.setTextColor(TvOsUi.TEXT_SECONDARY);
        sub.setTextDirection(TvOsUi.textDir(this));
        titleCol.addView(sub);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        badge = new TvOsUi.StatusBadge(this);
        header.addView(badge);
        col.addView(header, hLp);

        // ---- Ethernet + Wi-Fi OFF Warning Banner ----
        ethWarnCard = new TvOsUi.MetricCard(this,
                Lang.t(this, "تنبيه مهم — كابل الشبكة مع Wi-Fi مغلق", "Important — Ethernet with Wi-Fi Turned OFF"));
        ethWarnCard.setData(TvOsUi.APPLE_RED,
                Lang.t(this, "فعّل Wi-Fi على التلفزيون حتى يعمل الاقتران اللاسلكي",
                        "Keep Wi-Fi Switched ON for Wireless Debugging"),
                Lang.t(this,
                        "نظام Android TV 14 يعطّل «تصحيح الأخطاء اللاسلكي» عند إغلاق Wi-Fi حتى لو كان التلفزيون موصولًا بكابل Ethernet. اترك Wi-Fi مفعّلًا.",
                        "Android TV 14 disables Wireless Debugging whenever Wi-Fi is OFF — even when plugged into Ethernet. Leave Wi-Fi ON in TV Network Settings."));
        col.addView(ethWarnCard, rowLp(TvOsUi.dp(this, 8)));

        // ---- QR + Instructions Side-by-Side Card ----
        LinearLayout qrCard = new LinearLayout(this);
        qrCard.setOrientation(LinearLayout.HORIZONTAL);
        qrCard.setGravity(Gravity.CENTER_VERTICAL);
        qrCard.setLayoutDirection(dir);
        qrCard.setPadding(TvOsUi.dp(this, 18), TvOsUi.dp(this, 14), TvOsUi.dp(this, 18), TvOsUi.dp(this, 14));
        qrCard.setBackground(TvOsUi.pill(0x991C1C1E, TvOsUi.dp(this, 16), Math.max(1, TvOsUi.dp(this, 1)), 0x1AFFFFFF));

        int qrPx = TvOsUi.dp(this, 168);
        qrView = new ImageView(this);
        qrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrView.setBackground(TvOsUi.pill(0xFFFFFFFF, TvOsUi.dp(this, 12), 0, 0));
        int qp = TvOsUi.dp(this, 6);
        qrView.setPadding(qp, qp, qp, qp);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(qrPx, qrPx);
        qLp.setMarginEnd(TvOsUi.dp(this, 18));
        qrCard.addView(qrView, qLp);

        LinearLayout stepsCol = new LinearLayout(this);
        stepsCol.setOrientation(LinearLayout.VERTICAL);
        stepsCol.setGravity(Gravity.START);

        TextView stepsTitle = new TextView(this);
        stepsTitle.setText(Lang.t(this, "خطوات الاقتران بالهاتف (تعمل بدون تقسيم الشاشة)", "Phone QR Pairing Steps (No Split-Screen Needed)"));
        stepsTitle.setTextSize(15);
        stepsTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        stepsTitle.setTextColor(TvOsUi.TEXT_PRIMARY);
        stepsTitle.setTextDirection(TvOsUi.textDir(this));
        stepsCol.addView(stepsTitle);

        TextView stepsBody = new TextView(this);
        stepsBody.setText(Lang.t(this,
                "1. امسح رمز QR بكاميرا هاتفك لفتح صفحة الاقتران المحلية.\n"
                + "2. اضغط «افتح إعدادات التلفزيون» أدناه ← خيارات المطوّرين ← فعّل «تصحيح الأخطاء اللاسلكي».\n"
                + "3. اختر «إقران الجهاز برمز الإقران» وأبقِ النافذة مفتوحة على التلفزيون.\n"
                + "4. أدخل الرمز المكوّن من 6 أرقام في هاتفك واضغط إقران — سيعود التطبيق للعمل تلقائيًا!",
                "1. Scan the QR code with your phone camera to open the local pairing page.\n"
                + "2. Press \"Open TV Settings\" below → Developer Options → turn ON \"Wireless debugging\".\n"
                + "3. Choose \"Pair device with pairing code\" and KEEP that popup open on the TV.\n"
                + "4. Type the 6-digit code on your phone and tap Pair — the TV pairs automatically!"));
        stepsBody.setTextSize(12);
        stepsBody.setTextColor(TvOsUi.TEXT_SECONDARY);
        stepsBody.setTextDirection(TvOsUi.textDir(this));
        stepsBody.setPadding(0, TvOsUi.dp(this, 4), 0, TvOsUi.dp(this, 6));
        stepsCol.addView(stepsBody);

        urlText = new TextView(this);
        urlText.setTextSize(11);
        urlText.setTypeface(Typeface.MONOSPACE);
        urlText.setTextColor(TvOsUi.APPLE_BLUE);
        urlText.setTextDirection(View.TEXT_DIRECTION_LTR);
        stepsCol.addView(urlText);

        qrCard.addView(stepsCol, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(qrCard, rowLp(TvOsUi.dp(this, 8)));

        // ---- Live Pairing Status Card ----
        statusCard = new TvOsUi.MetricCard(this, Lang.t(this, "حالة الاقتران المباشرة", "Live Pairing Status"));
        col.addView(statusCard, rowLp(TvOsUi.dp(this, 8)));

        // ---- Action Buttons ----
        int gap = TvOsUi.dp(this, 6);
        TvOsUi.SettingRow openSettingsRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "افتح إعدادات التلفزيون (تصحيح الأخطاء اللاسلكي)", "Open TV Settings (Wireless Debugging)"),
                Lang.t(this, "يبقي خادم الاقتران نشطًا في الخلفية لـ 5 دقائق بينما تفتح نافذة رمز الإقران",
                        "Keeps the phone QR pairing server running for 5 min while you open the pairing code dialog"),
                false, true);
        openSettingsRow.setOnClickListener(v -> {
            leavingForSettings = true;
            openDevSettings();
        });
        col.addView(openSettingsRow, rowLp(gap));

        TvOsUi.SettingRow manualRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "إدخال الرمز بالريموت فقط (بديل بدون هاتف)", "Enter 6-Digit Code & Port on TV (Remote Fallback)"),
                Lang.t(this, "للأجهزة التي تُبقي منفذ الإقران مفتوحًا بعد الرجوع من الإعدادات",
                        "For TVs that keep the pairing port active after returning from Settings"),
                false, false);
        manualRow.setOnClickListener(v -> showManualEntryDialog());
        col.addView(manualRow, rowLp(0));

        scroll.addView(wrap);
        outer.addView(scroll);
        setContentView(outer);

        startOrAttachServer();
        updateUi();
        openSettingsRow.requestFocus();
    }

    private void startOrAttachServer() {
        pairedSuccess = false;
        PairingServer srv = activeServer;
        if (srv != null && !srv.isRunning()) {
            stopServer();
            srv = null;
        }
        if (srv == null) {
            lastSeenPort = 0;
            lastStatus = "";
            try {
                srv = new PairingServer(this, new PairingServer.Callback() {
                    @Override public void onPairingPortSeen(int port) {
                        lastSeenPort = port;
                        ui.post(() -> updateUi());
                    }

                    @Override public void onPairingSuccess() {
                        pairedSuccess = true;
                        lastStatus = "PAIRED";
                        AdbConnector.markRouteBPaired(getApplicationContext());
                        playChime();
                        ui.postDelayed(WirelessPairingActivity::stopServer, 500);
                        Keeper.set(getApplicationContext(), true);
                        KeeperJob.schedule(getApplicationContext());
                        Keeper.ensure(getApplicationContext(), true, false, () -> ui.post(() -> updateUi()));
                        ui.post(() -> updateUi());
                    }

                    @Override public void onStatusText(String msg) {
                        lastStatus = msg;
                        ui.post(() -> updateUi());
                    }
                });
                srv.start();
                activeServer = srv;
            } catch (Exception e) {
                lastStatus = "Server error: " + e.getMessage();
            }
        }
        if (srv != null) {
            String url = srv.pairingUrl();
            urlText.setText(url);
            try {
                Bitmap bmp = QrCode.encode(url).toBitmap(TvOsUi.dp(this, 180));
                qrView.setImageBitmap(bmp);
            } catch (Throwable ignored) { }
        }
    }

    private static void stopServer() {
        PairingServer s = activeServer;
        activeServer = null;
        if (s != null) s.close();
    }

    private void playChime() {
        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55);
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 250);
            ui.postDelayed(tg::release, 400);
        } catch (Throwable ignored) { }
    }

    private void openDevSettings() {
        String[] actions = {Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, Settings.ACTION_SETTINGS};
        for (String a : actions) {
            try {
                startActivity(new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Throwable ignored) { }
        }
    }

    private void showManualEntryDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = TvOsUi.dp(this, 20);
        box.setPadding(pad, TvOsUi.dp(this, 10), pad, TvOsUi.dp(this, 10));

        EditText codeInput = new EditText(this);
        codeInput.setHint(Lang.t(this, "رمز الإقران (6 أرقام)", "6-digit pairing code"));
        codeInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(codeInput);

        EditText portInput = new EditText(this);
        int detected = activeServer != null ? activeServer.detectedPairingPort() : lastSeenPort;
        portInput.setHint(Lang.t(this, "المنفذ (مثل 37123)", "Pairing port (e.g. 37123)"));
        if (detected > 0) portInput.setText(String.valueOf(detected));
        portInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(portInput);

        new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "إقران لاسلكي بالريموت", "Remote Wireless Pairing"))
                .setView(box)
                .setPositiveButton(Lang.t(this, "إقران الآن", "Pair Now"), (d, w) -> {
                    String code = codeInput.getText().toString().trim();
                    int port = 0;
                    try {
                        String ps = portInput.getText().toString().trim();
                        if (!ps.isEmpty()) port = Integer.parseInt(ps);
                    } catch (NumberFormatException ignored) {}
                    final int finalPort = port;
                    lastStatus = Lang.t(this, "جاري الاقتران…", "Pairing…");
                    updateUi();
                    new Thread(() -> {
                        PairingServer srv = activeServer;
                        String err;
                        if (srv != null) {
                            err = srv.attemptPair(code, finalPort);
                        } else {
                            try {
                                AdbTlsClient.pair(getFilesDir(), "127.0.0.1", finalPort, code);
                                pairedSuccess = true;
                                AdbConnector.markRouteBPaired(getApplicationContext());
                                err = null;
                                Keeper.set(getApplicationContext(), true);
                                Keeper.ensure(getApplicationContext(), true, false, () -> ui.post(this::updateUi));
                            } catch (Exception e) {
                                err = e.getMessage();
                            }
                        }
                        if (err != null) lastStatus = err;
                        ui.post(this::updateUi);
                    }, "pair-manual").start();
                })
                .setNegativeButton(Lang.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void updateUi() {
        boolean ethWarn = AdbConnector.isEthernetWithWifiOff(this);
        ethWarnCard.setVisibility(ethWarn ? View.VISIBLE : View.GONE);

        if (pairedSuccess || Keeper.adbReady) {
            badge.setStatus(TvOsUi.APPLE_GREEN, Lang.t(this, "تم الاقتران!", "Paired!"));
            statusCard.setData(TvOsUi.APPLE_GREEN,
                    Lang.t(this, "تم الاقتران اللاسلكي بنجاح!", "Wireless Debugging Paired Successfully!"),
                    Lang.t(this, "يتم الآن تفعيل التشغيل التلقائي بعد إعادة التشغيل وتشغيل الفلتر…",
                            "Enabling unattended reboot recovery and starting the filter…"));
        } else if (lastSeenPort > 0) {
            badge.setStatus(TvOsUi.APPLE_BLUE, Lang.t(this, "تم رصد المنفذ", "Port Ready"));
            statusCard.setData(TvOsUi.APPLE_BLUE,
                    Lang.t(this, "تم اكتشاف منفذ الاقتران تلقائيًا (" + lastSeenPort + ")",
                            "Pairing port detected automatically (" + lastSeenPort + ")"),
                    Lang.t(this, "أدخل الرمز المكوّن من 6 أرقام في هاتفك الآن",
                            "Enter the 6-digit pairing code on your phone now"));
        } else if (lastStatus != null && !lastStatus.isEmpty() && !"PAIRED".equals(lastStatus)) {
            badge.setStatus(TvOsUi.APPLE_AMBER, Lang.t(this, "جاري الانتظار", "Waiting"));
            statusCard.setData(TvOsUi.APPLE_AMBER, lastStatus,
                    Lang.t(this, "تأكد أن هاتفك والتلفزيون على نفس الشبكة المحلية",
                            "Ensure your phone and TV are on the same local Wi-Fi/LAN"));
        } else {
            badge.setStatus(TvOsUi.APPLE_AMBER, Lang.t(this, "جاهز للمسح", "Ready to Scan"));
            statusCard.setData(TvOsUi.TEXT_SECONDARY,
                    Lang.t(this, "خادم الاقتران المحلي جاهز (يُغلق تلقائيًا بعد 5 دقائق)",
                            "Local pairing server active (auto-closes after 5 minutes)"),
                    Lang.t(this, "امسح رمز QR أعلاه بهاتفك ثم افتح إعدادات التلفزيون",
                            "Scan the QR code above with your phone, then open TV Settings"));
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
        if (!pairedSuccess && (activeServer == null || !activeServer.isRunning())) startOrAttachServer();
        updateUi();
    }

    @Override protected void onPause() {
        Keeper.setUiForeground(false);
        super.onPause();
    }

    @Override protected void onStop() {
        super.onStop();
        if (!leavingForSettings) {
            stopServer();
        }
    }

    @Override protected void onDestroy() {
        if (!leavingForSettings && isFinishing()) {
            stopServer();
        }
        super.onDestroy();
    }
}
