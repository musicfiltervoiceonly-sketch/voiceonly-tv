package org.voiceonly.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * First-time on-TV setup checklist for Google TV & Android TV
 * (Espresso & Forged Gold 3-plane layout, zero brand names, plain human titles).
 */
public class SetupGuideActivity extends Activity {
    private TvOsUi.StatusBadge badge;
    private TvOsUi.MetricCard ethWarnCard;
    private TvOsUi.SettingRow connectRow;
    private String defaultConnectSub;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean resumed;
    private final Runnable onStateChanged = () -> ui.post(() -> {
        if (resumed) updateBadge();
    });
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (!resumed || isFinishing() || isDestroyed()) return;
            updateBadge();
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dir = TvOsUi.layoutDir(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout wrap = new FrameLayout(this);
        int colW = TvOsUi.contentWidthPx(this, 780, 24);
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
                Lang.t(this, "إعداد لمرة واحدة بالريموت · بدون كمبيوتر", "One-Time Remote Setup · No PC"),
                true));
        titleCol.addView(TvOsUi.editorialTitle(this,
                Lang.t(this, "تجهيز الفلتر على هذا التلفزيون", "Set Up on This TV"), 25));

        TextView sub = new TextView(this);
        sub.setText(Lang.t(this,
                "4 خطوات بسيطة بالريموت لمرة واحدة فقط — بدون كمبيوتر (Google TV / Android TV)",
                "4 simple remote-only steps done once — no computer required (Google TV / Android TV)"));
        sub.setTextSize(12.5f);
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

        // ---- Plane 3: Clickable Action Rows AT THE TOP (above all non-clickable guide cards) ----
        int gridGap = TvOsUi.dp(this, 8);
        defaultConnectSub = Lang.t(this,
                "يفحص اتصال التلفزيون المحلي، يطلب السماح لمرة واحدة، ويشغّل عزل الموسيقى",
                "Tests local TV connection, triggers the one-time Allow popup, and starts the audio filter");
        connectRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "ربط وتشغيل الفلتر الآن", "Connect & Start Filter"),
                defaultConnectSub,
                false, true);
        connectRow.setOnClickListener(v -> {
            if (SelfCheck.isHardwareBlocked(this)) {
                startActivity(new Intent(this, SelfCheckActivity.class));
                return;
            }
            if (!Keeper.isOn(this)) {
                Keeper.set(this, true);
                KeeperJob.schedule(this);
            }
            Keeper.status = "Starting";
            Keeper.ensure(this, true, () -> ui.post(() -> {
                if (!resumed || isFinishing() || isDestroyed()) return;
                updateBadge();
            }));
            updateBadge();
        });
        col.addView(connectRow, rowLp(TvOsUi.dp(this, 6)));

        TvOsUi.SettingRow settingsRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "افتح إعدادات التلفزيون الآن", "Open TV Settings Now"),
                Lang.t(this, "ينقلك مباشرة إلى «حول» أو «خيارات المطوّرين»",
                        "Jumps directly to About or Developer Options"),
                false, false);
        settingsRow.setOnClickListener(v -> openTvSettings());

        if (Build.VERSION.SDK_INT >= 31) {
            TvOsUi.SettingRow wirelessRow = new TvOsUi.SettingRow(this,
                    Lang.t(this, "الاقتران اللاسلكي عبر QR (Android TV 12–16)", "Wireless QR Pairing (Android TV 12–16)"),
                    Lang.t(this, "امسح رمز QR بهاتفك لإدخال رمز الإقران بسهولة",
                            "Scan QR on your phone to enter the 6-digit code + auto-reboot"),
                    false, false);
            wirelessRow.setOnClickListener(v -> startActivity(new Intent(this, WirelessPairingActivity.class)));
            col.addView(twoColRow(dir, settingsRow, wirelessRow, gridGap), rowLp(TvOsUi.dp(this, 8)));
        } else {
            col.addView(settingsRow, rowLp(TvOsUi.dp(this, 8)));
        }

        // ---- Non-clickable Warnings & Ultra-Simple From-Scratch Walkthrough BELOW clickables ----
        ethWarnCard = new TvOsUi.MetricCard(this,
                Lang.t(this, "تنبيه مهم لـ Android TV 14+ (كابل الشبكة مع Wi-Fi مغلق)",
                        "Important for Android TV 14+ (Ethernet with Wi-Fi OFF)"));
        ethWarnCard.setData(TvOsUi.STATE_DANGER,
                Lang.t(this, "اترك Wi-Fi مفعّلًا حتى أثناء استخدام كابل Ethernet",
                        "Keep Wi-Fi Turned ON Even While Using Ethernet"),
                Lang.t(this,
                        "نظام Android TV 14 يوقف «تصحيح الأخطاء اللاسلكي» تلقائيًا عندما يكون Wi-Fi مغلقًا. فعّل Wi-Fi في إعدادات الشبكة لضمان عمل الفلتر وعودته بعد إعادة التشغيل.",
                        "Android TV 14 disables Wireless Debugging whenever Wi-Fi is OFF. Leave Wi-Fi toggled ON in Network Settings even while plugged into Ethernet."));
        ethWarnCard.setVisibility(View.GONE);
        col.addView(ethWarnCard, rowLp(TvOsUi.dp(this, 6)));

        TvOsUi.StepCard step1 = new TvOsUi.StepCard(this, "01",
                Lang.t(this, "اضغط «افتح إعدادات التلفزيون» بالأعلى", "Press \"Open TV Settings\" Above"),
                Lang.t(this,
                        "افتح «النظام» (أو تفضيلات الجهاز) ← «حول / About» ← انزل إلى «رقم الإصدار / Build» ← اضغط OK 7 مرات متتالية حتى يظهر «أصبحت الآن مطوّرًا».",
                        "Open System (or Device Preferences) → About → scroll to Build → press OK 7 times in a row until it says \"You are now a developer\"."));
        TvOsUi.StepCard step2 = new TvOsUi.StepCard(this, "02",
                Lang.t(this, "فعّل تصحيح USB (أو التصحيح اللاسلكي)", "Turn ON USB (or Wireless) Debugging"),
                Lang.t(this,
                        "اضغط Back ← افتح «خيارات المطوّرين» ← فعّل «تصحيح أخطاء USB» (وإن وُجد «تصحيح الشبكة»). على Android TV 14–16 فعّل «تصحيح الأخطاء اللاسلكي» واستخدم زر QR بالأعلى.",
                        "Press Back → open Developer Options → turn ON USB Debugging (and Network Debugging if shown). On Android TV 14–16, turn ON Wireless Debugging and use the QR button above."));
        TvOsUi.StepCard step3 = new TvOsUi.StepCard(this, "03",
                Lang.t(this, "ارجع هنا واضغط «ربط وتشغيل» (الصلاحيات)", "Come Back & Press Connect (Permissions)"),
                Lang.t(this,
                        "اضغط «ربط وتشغيل الفلتر الآن» بالأعلى ← ضع علامة صح على «السماح دائمًا» ثم OK. يمنح التطبيق نفسه صلاحيات التقاط الصوت (PROJECT_MEDIA و RECORD_AUDIO بدون ميكروفون أبدًا) واستثناء الخمول، وكلها تُزال تلقائيًا عند الحذف الآمن.",
                        "Press \"Connect & Start Filter\" above → tick \"Always allow\" → press OK. Grants audio capture (PROJECT_MEDIA + RECORD_AUDIO, never opens mic) & Doze keep-alive — all reversed automatically on Safe Uninstall."));
        TvOsUi.StepCard step4 = new TvOsUi.StepCard(this, "04",
                Lang.t(this, "لديك ساوند بار؟ اضبط الصوت على PCM", "Using a Soundbar? Pick Stereo PCM"),
                Lang.t(this,
                        "لـ HDMI ARC أو Optical: إعدادات الصوت ← إخراج الصوت الرقمي ← PCM (حتى لا تتجاوز صيغ Dolby/DTS الفلتر؛ تطبيقات البث التي تمنع الالتقاط تعمل بصوتها الطبيعي تلقائيًا).",
                        "For HDMI ARC / Optical soundbars: Sound Settings → Digital Audio Output → PCM (Dolby/DTS bypasses filtering; streaming apps that restrict capture play normally automatically)."));

        col.addView(twoColRow(dir, step1, step2, gridGap), rowLp(TvOsUi.dp(this, 6)));
        col.addView(twoColRow(dir, step3, step4, gridGap), rowLp(0));

        scroll.addView(wrap);
        setContentView(TvOsUi.stageRoot(this, scroll));

        connectRow.requestFocus();
        updateBadge();
    }

    private void openTvSettings() {
        boolean devUnlocked = false;
        try {
            devUnlocked = Settings.Global.getInt(getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
        } catch (Throwable ignored) { }
        String[] actions = devUnlocked
                ? new String[]{Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, Settings.ACTION_SETTINGS}
                : new String[]{Settings.ACTION_DEVICE_INFO_SETTINGS, Settings.ACTION_SETTINGS};
        for (String act : actions) {
            try {
                startActivity(new Intent(act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Throwable ignored) { }
        }
    }

    private LinearLayout twoColRow(int dir, View startView, View endView, int gapPx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(dir);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp1.setMarginEnd(gapPx);
        row.addView(startView, lp1);
        row.addView(endView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        return row;
    }

    private void updateBadge() {
        if (isFinishing() || isDestroyed()) return;
        ethWarnCard.setVisibility(AdbConnector.isEthernetWithWifiOff(this) ? View.VISIBLE : View.GONE);
        boolean healthy = FilterService.isHealthy();
        boolean active = FilterService.active;
        String raw = Keeper.status == null ? "" : Keeper.status;
        if (healthy) {
            badge.setStatus(TvOsUi.STATE_ACTIVE, Lang.t(this, "متصل · يعمل", "Connected"));
            connectRow.setSubtitleText(Lang.t(this,
                    "تم التجهيز بنجاح! يمكنك العودة ومشاهدة أي تطبيق بدون موسيقى.",
                    "Setup complete! Press Back and enjoy any app with clean voices."));
        } else if (Keeper.adbReady) {
            badge.setStatus(TvOsUi.STATE_ACTIVE, Lang.t(this, "تم الربط", "TV Linked"));
            connectRow.setSubtitleText(!raw.isEmpty() && !"Off".equals(raw)
                    ? Lang.localizeStatus(this, raw, active)
                    : defaultConnectSub);
        } else if (raw.contains("Can't reach") || "STUCK_ADB_PROMPT".equals(raw)
                || raw.contains("refused audio capture") || raw.startsWith("Set-up failed:")
                || raw.startsWith("Can't start") || raw.startsWith("The helper didn't start:")) {
            badge.setStatus(TvOsUi.STATE_DANGER, Lang.t(this, "غير متصل", "Not Connected"));
            connectRow.setSubtitleText(Lang.localizeStatus(this, raw, active));
        } else {
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "بانتظار التجهيز", "Setup Needed"));
            if (!raw.isEmpty() && !"Off".equals(raw)) {
                connectRow.setSubtitleText(Lang.localizeStatus(this, raw, active));
            } else {
                connectRow.setSubtitleText(defaultConnectSub);
            }
        }
        ui.removeCallbacks(refresh);
        if (resumed && Keeper.isOn(this) && !healthy && !raw.contains("Can't reach") && !"STUCK_ADB_PROMPT".equals(raw)
                && !raw.contains("refused audio capture") && !raw.startsWith("Set-up failed:")
                && !raw.startsWith("Can't start") && !raw.startsWith("The helper didn't start:")) {
            ui.postDelayed(refresh, 1000);
        }
    }

    private static LinearLayout.LayoutParams rowLp(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        Keeper.setUiForeground(true);
        Keeper.setUiListener(onStateChanged);
        updateBadge();
    }

    @Override protected void onPause() {
        resumed = false;
        Keeper.clearUiListener(onStateChanged);
        Keeper.setUiForeground(false);
        ui.removeCallbacks(refresh);
        super.onPause();
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
