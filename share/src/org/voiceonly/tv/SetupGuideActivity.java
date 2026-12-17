package org.voiceonly.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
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
 * First-time on-TV setup checklist for Google TV & Android TV (zero brand names, plain human titles,
 * accurate technical descriptions underneath).
 */
public class SetupGuideActivity extends Activity {
    private TvOsUi.StatusBadge badge;
    private TvOsUi.MetricCard ethWarnCard;
    private TvOsUi.SettingRow connectRow;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() { updateBadge(); ui.postDelayed(this, 600); }
    };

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
        int padH = TvOsUi.dp(this, 44), padV = TvOsUi.dp(this, 14);
        wrap.setPadding(padH, padV, padH, padV);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(dir);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        wrap.addView(col, new FrameLayout.LayoutParams(
                TvOsUi.dp(this, 780), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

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
        title.setText(Lang.t(this, "تجهيز الفلتر على هذا التلفزيون", "Set Up on This TV"));
        title.setTextSize(24);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(TvOsUi.TEXT_PRIMARY);
        title.setTextDirection(TvOsUi.textDir(this));
        titleCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText(Lang.t(this,
                "4 خطوات بسيطة بالريموت لمرة واحدة فقط — بدون كمبيوتر (Google TV / Android TV)",
                "4 simple remote-only steps done once — no computer required (Google TV / Android TV)"));
        sub.setTextSize(13);
        sub.setTextColor(TvOsUi.TEXT_SECONDARY);
        sub.setTextDirection(TvOsUi.textDir(this));
        titleCol.addView(sub);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        badge = new TvOsUi.StatusBadge(this);
        header.addView(badge);
        col.addView(header, hLp);

        // ---- Android 14+ Ethernet + Wi-Fi OFF Warning Banner ----
        ethWarnCard = new TvOsUi.MetricCard(this,
                Lang.t(this, "تنبيه مهم لـ Android TV 14+ (كابل الشبكة مع Wi-Fi مغلق)",
                        "Important for Android TV 14+ (Ethernet with Wi-Fi OFF)"));
        ethWarnCard.setData(TvOsUi.APPLE_RED,
                Lang.t(this, "اترك Wi-Fi مفعّلًا حتى أثناء استخدام كابل Ethernet",
                        "Keep Wi-Fi Turned ON Even While Using Ethernet"),
                Lang.t(this,
                        "نظام Android TV 14 يوقف «تصحيح الأخطاء اللاسلكي» تلقائيًا عندما يكون Wi-Fi مغلقًا. فعّل Wi-Fi في إعدادات الشبكة لضمان عمل الفلتر وعودته بعد إعادة التشغيل.",
                        "Android TV 14 disables Wireless Debugging whenever Wi-Fi is OFF. Leave Wi-Fi toggled ON in Network Settings even while plugged into Ethernet."));
        ethWarnCard.setVisibility(View.GONE);
        col.addView(ethWarnCard, rowLp(TvOsUi.dp(this, 8)));

        // ---- 4 Steps ----
        int stepGap = TvOsUi.dp(this, 6);
        col.addView(new TvOsUi.StepCard(this, "1",
                Lang.t(this, "افتح القائمة المخفية في التلفزيون", "Unlock the Hidden TV Menu"),
                Lang.t(this,
                        "الإعدادات ← النظام (في Google TV) أو تفضيلات الجهاز (في Android TV) ← حول ← اضغط OK سبع مرات على «رقم الإصدار / Build» لتفعيل خيارات المطوّرين.",
                        "Settings → System (Google TV) or Device Preferences (Android TV) → About → press OK 7 times on Build to enable Developer Options.")),
                rowLp(stepGap));

        col.addView(new TvOsUi.StepCard(this, "2",
                Lang.t(this, "اسمح للتلفزيون بالتحكم بالصوت", "Allow Local Audio Control"),
                Lang.t(this,
                        "في خيارات المطوّرين: فعّل «تصحيح أخطاء USB» (و«تصحيح الشبكة» إن وُجد). على أجهزة Android TV 11–14+ الأحدث يمكنك أيضًا تفعيل «تصحيح الأخطاء اللاسلكي» واستخدام الاقتران عبر QR أدناه.",
                        "In Developer Options: turn ON USB Debugging (and Network Debugging if listed). On newer Android TV 11–14+ devices, turn ON Wireless Debugging and use Phone QR Pairing below.")),
                rowLp(stepGap));

        col.addView(new TvOsUi.StepCard(this, "3",
                Lang.t(this, "وافق على الرسالة لمرة واحدة (الشفافية والخصوصية)", "Approve Once on Screen (Permissions & Privacy)"),
                Lang.t(this,
                        "اضغط «ربط وتشغيل الفلتر الآن» ثم «السماح دائمًا». يمنح التطبيق نفسه عبر ADB المحلي: PROJECT_MEDIA و RECORD_AUDIO (لا يفتح الميكروفون أبدًا — متطلب Android 11+ لالتقاط الصوت بالخلفية) واستثناء الخمول/التشغيل التلقائي (و WRITE_SECURE_SETTINGS + adb_allowed_connection_time=0 في الاقتران اللاسلكي)، ويُعيدها «الحذف الآمن».",
                        "Press \"Connect & Start Filtering\" and tick \"Always allow\". Via local ADB this grants PROJECT_MEDIA, RECORD_AUDIO (never opens TV mic — Android 11+ background capture rule), auto-start/Doze exemption (plus WRITE_SECURE_SETTINGS & adb_allowed_connection_time=0 on Route B), all reversed on Safe Uninstall.")),
                rowLp(stepGap));

        col.addView(new TvOsUi.StepCard(this, "4",
                Lang.t(this, "توافق الساوند بار (اختياري ومهم)", "Soundbar Compatibility (Recommended)"),
                Lang.t(this,
                        "للصوت عبر HDMI ARC أو Optical: إعدادات الصوت ← إخراج الصوت الرقمي ← PCM (يتجاوز ضغط Dolby/Bitstream؛ وتطبيقات DRM تعمل بصوتها الطبيعي).",
                        "For soundbars / HDMI ARC / Optical: Sound Settings → Digital Audio Output → PCM (avoids Dolby/Bitstream bypass; DRM apps play normally).")),
                rowLp(TvOsUi.dp(this, 10)));

        // ---- Action Rows ----
        connectRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "ربط وتشغيل الفلتر الآن", "Connect & Start Filtering"),
                Lang.t(this, "يفحص اتصال التلفزيون المحلي، يطلب السماح لمرة واحدة، ويشغّل عزل الموسيقى (local ADB)",
                        "Tests local debugging, triggers the one-time Allow popup, and starts the audio filter (local ADB)"),
                false, true);
        connectRow.setOnClickListener(v -> {
            if (!Keeper.isOn(this)) {
                Keeper.set(this, true);
                KeeperJob.schedule(this);
            }
            Keeper.status = "Starting";
            Keeper.ensure(this, true, () -> ui.post(this::updateBadge));
            updateBadge();
        });
        col.addView(connectRow, rowLp(TvOsUi.dp(this, 6)));

        if (Build.VERSION.SDK_INT >= 30) {
            TvOsUi.SettingRow wirelessRow = new TvOsUi.SettingRow(this,
                    Lang.t(this, "الاقتران اللاسلكي عبر QR (Android TV 11–14+)", "Pair with Wireless Debugging (Android 11–14+ QR)"),
                    Lang.t(this, "امسح رمز QR بهاتفك لإدخال رمز الإقران ذي 6 أرقام بدون تقسيم شاشة، مع عودة تلقائية بعد إعادة التشغيل",
                            "Scan a QR code on your phone to enter the 6-digit pairing code (no split-screen needed) + auto reboot recovery"),
                    false, false);
            wirelessRow.setOnClickListener(v -> startActivity(new Intent(this, WirelessPairingActivity.class)));
            col.addView(wirelessRow, rowLp(TvOsUi.dp(this, 6)));
        }

        TvOsUi.SettingRow settingsRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "افتح إعدادات التلفزيون الآن", "Open TV Settings Now"),
                Lang.t(this, "ينقلك مباشرة إلى خيارات المطوّرين أو إعدادات النظام (Google TV / Android TV)",
                        "Jumps directly to Developer Options or TV System Settings (Google TV / Android TV)"),
                false, false);
        settingsRow.setOnClickListener(v -> openTvSettings());
        col.addView(settingsRow, rowLp(0));

        scroll.addView(wrap);
        outer.addView(scroll);
        setContentView(outer);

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

    private void updateBadge() {
        ethWarnCard.setVisibility(AdbConnector.isEthernetWithWifiOff(this) ? View.VISIBLE : View.GONE);
        boolean healthy = FilterService.isHealthy();
        boolean active = FilterService.active;
        String raw = Keeper.status == null ? "" : Keeper.status;
        if (healthy) {
            badge.setStatus(TvOsUi.APPLE_GREEN, Lang.t(this, "جاهز ويعمل", "Ready & Active"));
            connectRow.setSubtitleText(Lang.t(this,
                    "تم التجهيز بنجاح! يمكنك العودة ومشاهدة أي تطبيق بدون موسيقى.",
                    "Setup complete! Press Back and enjoy any app with clean voices."));
        } else if (Keeper.adbReady) {
            badge.setStatus(TvOsUi.APPLE_GREEN, Lang.t(this, "تم الربط", "TV Linked"));
            connectRow.setSubtitleText(Lang.localizeStatus(this, raw, active));
        } else {
            badge.setStatus(TvOsUi.APPLE_AMBER, Lang.t(this, "بانتظار التجهيز", "Setup Needed"));
            if (!raw.isEmpty()) connectRow.setSubtitleText(Lang.localizeStatus(this, raw, active));
        }
    }

    private static LinearLayout.LayoutParams rowLp(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    @Override protected void onResume() {
        super.onResume();
        Keeper.setUiForeground(true);
        ui.post(refresh);
    }

    @Override protected void onPause() {
        Keeper.setUiForeground(false);
        ui.removeCallbacks(refresh);
        super.onPause();
    }
}
