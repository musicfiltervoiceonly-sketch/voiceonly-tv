package org.voiceonly.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Apple tvOS obsidian screen for Voice Only: plain-language bilingual UI with technical subtitles. */
public class MainActivity extends Activity {
    private TvOsUi.StatusBadge badge;
    private TvOsUi.SettingRow masterToggle;
    private TvOsUi.MetricCard statusCard;
    private TvOsUi.MetricCard setupCard;
    private TvOsUi.SettingRow guideRow;
    private TvOsUi.SettingRow reconnectRow;
    private TvOsUi.SettingRow langRow;
    private TvOsUi.SettingRow advancedRow;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean firstRender = true;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { show(false); ui.postDelayed(this, 600); }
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

        FrameLayout centerWrap = new FrameLayout(this);
        int padH = TvOsUi.dp(this, 44);
        int padV = TvOsUi.dp(this, 14);
        centerWrap.setPadding(padH, padV, padH, padV);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(dir);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        FrameLayout.LayoutParams colLp = new FrameLayout.LayoutParams(
                TvOsUi.dp(this, 760), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        centerWrap.addView(col, colLp);

        // ---- Header ----
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutDirection(dir);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = TvOsUi.dp(this, 10);

        FrameLayout iconBox = new FrameLayout(this);
        int iconBoxSz = TvOsUi.dp(this, 50);
        iconBox.setBackground(TvOsUi.pill(0xD91C1C1E, TvOsUi.dp(this, 14), Math.max(1, TvOsUi.dp(this, 1.2f)), 0x2EFFFFFF));
        int ip = TvOsUi.dp(this, 5);
        iconBox.setPadding(ip, ip, ip, ip);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getPackageManager().getApplicationIcon(getApplicationInfo()));
        icon.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), TvOsUi.dp(MainActivity.this, 10));
            }
        });
        icon.setClipToOutline(true);
        iconBox.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(iconBoxSz, iconBoxSz);
        ibLp.setMarginEnd(TvOsUi.dp(this, 14));
        header.addView(iconBox, ibLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        TextView title = new TextView(this);
        title.setText(Lang.t(this, "فلتر الموسيقى", "Voice Only"));
        title.setTextSize(25);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(TvOsUi.TEXT_PRIMARY);
        title.setTextDirection(TvOsUi.textDir(this));
        titleCol.addView(title);

        TextView about = new TextView(this);
        about.setText(Lang.t(this,
                "يزيل الموسيقى الخلفية ويُبقي الصوت والكلام تلقائيًا داخل التلفزيون",
                "Automatically removes background music and keeps voices across your TV"));
        about.setTextSize(13);
        about.setTextColor(TvOsUi.TEXT_SECONDARY);
        about.setTextDirection(TvOsUi.textDir(this));
        titleCol.addView(about);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        badge = new TvOsUi.StatusBadge(this);
        header.addView(badge);
        col.addView(header, hLp);

        // ---- Hero Master On/Off Switch ----
        masterToggle = new TvOsUi.SettingRow(this,
                Lang.t(this, "إزالة الموسيقى من التلفزيون", "Remove Music from TV"),
                Lang.t(this, "اضغط OK للتشغيل أو الإيقاف", "Press OK to turn on or off"),
                true, true);
        masterToggle.setOnClickListener(v -> {
            if (!Keeper.isOn(this) && SelfCheck.isHardwareBlocked(this)) {
                startActivity(new Intent(this, SelfCheckActivity.class));
                return;
            }
            boolean nextOn = !Keeper.isOn(this);
            Keeper.status = nextOn ? "Starting" : "Off";
            Keeper.set(this, nextOn);
            if (nextOn) KeeperJob.schedule(this);
            Keeper.ensure(this, true, () -> ui.post(() -> show(false)));
            ui.postDelayed(() -> Keeper.ensure(this, true, () -> ui.post(() -> show(false))), 700);
            show(true);
        });
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        heroLp.bottomMargin = TvOsUi.dp(this, 8);
        col.addView(masterToggle, heroLp);

        // ---- Live Telemetry Strip ----
        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        metrics.setLayoutDirection(dir);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mLp.bottomMargin = TvOsUi.dp(this, 8);

        statusCard = new TvOsUi.MetricCard(this, Lang.t(this, "الصوت الآن", "Audio Filter"));
        setupCard = new TvOsUi.MetricCard(this, Lang.t(this, "جاهزية التلفزيون", "TV Readiness"));
        LinearLayout.LayoutParams leftCardLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        leftCardLp.setMarginEnd(TvOsUi.dp(this, 12));
        metrics.addView(statusCard, leftCardLp);
        metrics.addView(setupCard, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        col.addView(metrics, mLp);

        // ---- Section Label ----
        TextView secLabel = new TextView(this);
        secLabel.setText(Lang.t(this, "الخيارات والمساعدة", "Controls & Help"));
        secLabel.setTextSize(12);
        secLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        secLabel.setTextColor(TvOsUi.TEXT_MUTED);
        secLabel.setTextDirection(TvOsUi.textDir(this));
        secLabel.setPadding(TvOsUi.dp(this, 6), 0, TvOsUi.dp(this, 6), TvOsUi.dp(this, 4));
        col.addView(secLabel);

        // ---- Secondary Rows (Plain human title + clear technical subtitle) ----
        int gap = TvOsUi.dp(this, 6);

        guideRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "تجهيز الفلتر على هذا التلفزيون", "Set Up on This TV"),
                Lang.t(this, "دليل خطوة بخطوة لمرة واحدة (خيارات المطوّرين، تصحيح USB/الشبكة، وصوت PCM)",
                        "One-time checklist (Developer Options, USB/Network Debugging & Digital Audio PCM)"),
                false, false);
        guideRow.setOnClickListener(v -> startActivity(new Intent(this, SetupGuideActivity.class)));
        col.addView(guideRow, rowLp(gap));

        reconnectRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "إصلاح أو إعادة ربط الصوت", "Reconnect Sound Filter"),
                Lang.t(this, "يعيد تشغيل مساعد كتم الصوت المحلي ويتحقق من الصلاحيات (local ADB / Quiet helper)",
                        "Restarts the local quiet audio helper and verifies capture permissions (local ADB)"),
                false, false);
        reconnectRow.setOnClickListener(v -> {
            Keeper.status = "Starting";
            Keeper.ensure(this, true, () -> ui.post(() -> show(false)));
            show(false);
        });
        col.addView(reconnectRow, rowLp(gap));

        langRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "تغيير اللغة · Change Language", "Change Language · تغيير اللغة"),
                Lang.modeSummary(this),
                false, false);
        langRow.setOnClickListener(v -> {
            Lang.cycle(this);
            recreate();
        });
        col.addView(langRow, rowLp(gap));

        advancedRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "فحص التلفزيون، التحديثات، التراخيص والحذف الآمن", "Hardware Check, Updates, Licenses & Safe Uninstall"),
                Lang.t(this, "اختبار 5 ثوانٍ للفلتر، التحقق اليدوي من التحديثات (SHA-256)، حماية الذاكرة، التراخيص والحذف الآمن",
                        "5 s sound & CPU test, one-click SHA-256 updates, low-RAM guard, open-source licenses & clean uninstall"),
                false, false);
        advancedRow.setOnClickListener(v -> startActivity(new Intent(this, AdvancedActivity.class)));
        col.addView(advancedRow, rowLp(TvOsUi.dp(this, 6)));

        // ---- Quiet Footer Hint ----
        TextView hint = new TextView(this);
        hint.setText(Lang.t(this,
                "عزل الصوت يعمل 100% محليًا بدون إنترنت (الشبكة فقط للتحديث اليدوي أو اقتران QR المحلي) · Android TV 10+",
                "Audio filtering runs 100% locally with no internet (network used only for manual updates or local QR pairing) · Android TV 10+"));
        hint.setTextSize(11);
        hint.setTextColor(TvOsUi.TEXT_MUTED);
        hint.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(hint);

        scroll.addView(centerWrap);
        outer.addView(scroll);
        setContentView(outer);

        show(false);
        masterToggle.requestFocus();
    }

    private static LinearLayout.LayoutParams rowLp(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    /** Reads /proc/meminfo in MB: {usable, free, idleFile, swapUsed}. */
    static long[] memory() {
        long free = 0, idle = 0, avail = 0, total = 0, swapTotal = 0, swapFree = 0;
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/meminfo"))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] p = line.split("\\s+");
                if (p.length < 2) continue;
                long mb = Long.parseLong(p[1]) / 1024;
                switch (p[0]) {
                    case "MemTotal:": total = mb; break;
                    case "MemAvailable:": avail = mb; break;
                    case "MemFree:": free = mb; break;
                    case "Inactive(file):": idle = mb; break;
                    case "SwapTotal:": swapTotal = mb; break;
                    case "SwapFree:": swapFree = mb; break;
                    default: break;
                }
            }
        } catch (Exception e) { /* shows zeros */ }
        // Guard against kernels reporting bogus MemAvailable (> MemTotal) by falling back to free + idle.
        long usable = (avail > 0 && avail <= total) ? avail : (free + idle);
        return new long[]{usable, free, idle, Math.max(0, swapTotal - swapFree)};
    }

    private void show(boolean animateSwitches) {
        boolean anim = animateSwitches && !firstRender;
        firstRender = false;

        boolean on = Keeper.isOn(this);
        boolean healthy = FilterService.isHealthy();
        boolean active = FilterService.active;
        boolean aside = FilterService.isSteppedAside();
        String raw = Keeper.status == null ? "" : Keeper.status;

        masterToggle.setChecked(on, anim);
        if (!on) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "متوقّف الآن — اضغط OK لتشغيل عزل الموسيقى محليًا",
                    "Currently off — press OK to start on-device music filtering"));
            badge.setStatus(TvOsUi.TEXT_MUTED, Lang.t(this, "متوقّف", "Off"));
            statusCard.setData(TvOsUi.TEXT_MUTED, Lang.t(this, "صوت التلفزيون العادي", "Normal TV Sound"),
                    Lang.t(this, "الفلتر متوقّف (passthrough)", "Music filter is turned off"));
        } else if (healthy && aside) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — اضغط OK للإيقاف",
                    "Enabled — press OK to turn off"));
            badge.setStatus(TvOsUi.APPLE_AMBER, Lang.t(this, "تطبيق محمي", "Protected App"));
            statusCard.setData(TvOsUi.APPLE_AMBER, Lang.t(this, "صوت عادي لهذا التطبيق", "Normal Audio (Protected App)"),
                    Lang.t(this, "التطبيق الحالي يمنع التقاط الصوت (DRM) فيتوقّف الفلتر مؤقتًا",
                            "Current app blocks Android audio capture (DRM); filter pauses safely"));
        } else if (healthy) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "يعمل الآن على تطبيقات التلفزيون (معالجة محلية فورية) — اضغط OK للإيقاف",
                    "Active across TV apps (real-time on-device AI filter) — press OK to turn off"));
            badge.setStatus(TvOsUi.APPLE_GREEN, Lang.t(this, "يعمل الآن", "Active"));
            statusCard.setData(TvOsUi.APPLE_GREEN, Lang.t(this, "يزيل الموسيقى الآن", "Removing Music"),
                    Lang.t(this, "عزل فوري محلي على Android TV / Google TV",
                            "Real-time on-device vocal isolation (Android TV / Google TV)"));
        } else if (active) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — جاري ربط مساعد الصوت المحلي…",
                    "Enabled — connecting local audio helper…"));
            badge.setStatus(TvOsUi.APPLE_AMBER, Lang.t(this, "جاري الربط…", "Connecting…"));
            statusCard.setData(TvOsUi.APPLE_AMBER, Lang.t(this, "جاري تجهيز الصوت", "Linking Audio Helper"),
                    Lang.localizeStatus(this, raw, true));
        } else {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — اضغط OK للإيقاف",
                    "Enabled — press OK to turn off"));
            badge.setStatus(TvOsUi.APPLE_AMBER, Lang.t(this, "قيد التجهيز…", "Starting…"));
            statusCard.setData(TvOsUi.APPLE_AMBER, Lang.localizeStatus(this, raw, false),
                    Lang.t(this, "يبدأ تلقائيًا فور اكتمال الربط", "Starts automatically once linked"));
        }

        if (SelfCheck.isHardwareBlocked(this)) {
            SelfCheck.Result sc = SelfCheck.loadCached(this);
            setupCard.setData(TvOsUi.APPLE_RED,
                    sc.isSlowBlocked()
                            ? Lang.t(this, "معالج التلفزيون بطيء جدًا", "TV Processor Too Slow")
                            : Lang.t(this, "التلفزيون غير متوافق", "TV Not Compatible"),
                    Lang.t(this, "اضغط هنا أو افتح «فحص التلفزيون» للتفاصيل (تم الإيقاف الآمن لمنع تقطّع الصوت)",
                            "Open \"Hardware Check\" below for details (blocked safely to avoid stuttering audio)"));
        } else if (healthy || Keeper.adbReady) {
            setupCard.setData(TvOsUi.APPLE_GREEN,
                    Lang.t(this, "التلفزيون جاهز ومربوط", "TV Ready & Linked"),
                    Lang.t(this, "صلاحية التصحيح مفعّلة · يعود تلقائيًا بعد إعادة التشغيل",
                            "Local debugging authorized · auto-resumes after TV reboot"));
        } else if (AdbConnector.isEthernetWithWifiOff(this)) {
            setupCard.setData(TvOsUi.APPLE_AMBER,
                    Lang.t(this, "فعّل Wi-Fi للتصحيح اللاسلكي", "Leave Wi-Fi ON for Pairing"),
                    Lang.t(this, "Android TV 14 يوقف التصحيح اللاسلكي إذا كان Wi-Fi مغلقًا مع Ethernet",
                            "Android TV 14 disables Wireless Debugging when Wi-Fi is OFF over Ethernet"));
        } else if (raw.contains("Can't reach")) {
            setupCard.setData(TvOsUi.APPLE_RED,
                    Lang.t(this, "يحتاج تجهيزًا لمرة واحدة", "One-Time Setup Needed"),
                    Lang.t(this, "افتح «تجهيز الفلتر» أدناه (تصحيح USB/الشبكة مغلق)",
                            "Open \"Set Up on This TV\" below (USB/Network Debugging is off)"));
        } else if ("STUCK_ADB_PROMPT".equals(raw)) {
            setupCard.setData(TvOsUi.APPLE_AMBER,
                    Lang.t(this, "لم تظهر نافذة السماح؟", "Didn't See the Popup?"),
                    Lang.t(this, "أطفئ «تصحيح أخطاء USB» ثم أعد تشغيله في خيارات المطوّرين (أو أعد تشغيل التلفزيون)، ثم اضغط إعادة الربط",
                            "Toggle USB Debugging OFF & back ON in Developer Options (or restart TV), then tap Reconnect"));
        } else if (raw.contains("Waiting for you") || raw.contains("wasn't allowed")) {
            setupCard.setData(TvOsUi.APPLE_AMBER,
                    Lang.t(this, "وافق على رسالة التلفزيون", "Approve TV Popup"),
                    Lang.t(this, "اختر «السماح دائمًا» ثم موافق في نافذة تصحيح الأخطاء",
                            "Tick \"Always allow\" then OK on the debugging prompt"));
        } else {
            setupCard.setData(TvOsUi.TEXT_SECONDARY,
                    Lang.t(this, "اضغط التشغيل للفحص", "Turn On to Check"),
                    Lang.t(this, "أو افتح «تجهيز الفلتر على هذا التلفزيون» لأول مرة",
                            "Or open \"Set Up on This TV\" for first-time setup"));
        }

        langRow.setSubtitleText(Lang.modeSummary(this));
    }

    @Override protected void onResume() {
        super.onResume();
        Keeper.setUiForeground(true);
        KeeperJob.schedule(this);
        SelfCheck.runIfNeeded(this, r -> ui.post(() -> show(false)));
        // Avoid triggering a 5-second debugging popup before a brand-new user has pressed anything;
        // once the filter is on, active, or previously authorized, keep checking automatically.
        if (Keeper.isOn(this) || FilterService.active || Keeper.adbReady || Keeper.isAdbAuthorized(this)) {
            Keeper.ensure(this, false, () -> ui.post(() -> show(false)));
        }
        ui.post(refresh);
    }

    @Override protected void onPause() {
        Keeper.setUiForeground(false);
        ui.removeCallbacks(refresh);
        super.onPause();
    }
}
