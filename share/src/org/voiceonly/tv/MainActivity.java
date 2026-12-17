package org.voiceonly.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Outline;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Compact 3-Window Editorial Living-Room dashboard for Music Filter (Voice Only TV).
 * Matches musicfilter.org's Espresso & Forged Gold design:
 *   - Top bar with centered brand, infinite-looping 3-slot LangWheel, and live StatusBadge
 *   - Gliding Forged-Gold WindowDock switching smoothly between Home, Set Up, and Tools
 *   - Zero-scroll single-screen windows engineered for TV D-pad ergonomics (720p / 1080p / 4K)
 */
public class MainActivity extends Activity {
    private static final String STATE_FOCUS_LANG = "focus_lang";
    private static final String STATE_TAB = "active_tab";
    private static final int TAB_HOME = 0;
    private static final int TAB_SETUP = 1;
    private static final int TAB_TOOLS = 2;

    private TvOsUi.LangWheel langWheel;
    private TvOsUi.StatusBadge badge;
    private TvOsUi.WindowDock windowDock;
    private FrameLayout windowStage;
    private View[] panes;
    private View[] firstFocusInPane;
    private int activeTab = TAB_HOME;

    // Window 0: Home
    private TvOsUi.SettingRow masterToggle;
    private TvOsUi.MetricCard statusCard;
    private TvOsUi.MetricCard setupCard;
    private TvOsUi.TileCard reconnectTile;

    // Window 1: Set Up
    private TvOsUi.MetricCard ethWarnCard;
    private TvOsUi.TileCard connectTile;

    // Window 2: Tools
    private TvOsUi.MetricCard memoryCard;
    private TvOsUi.MetricCard engineCard;
    private TvOsUi.TileCard selfCheckTile;
    private TvOsUi.TileCard updatesTile;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean firstRender = true;
    private boolean refocusLang;
    private final Runnable delayedEnsure = () -> Keeper.ensure(this, true, () -> postShow(false));
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            show(false);
            ui.postDelayed(this, 600);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dir = TvOsUi.layoutDir(this);
        if (b != null) {
            activeTab = Math.max(0, Math.min(TAB_TOOLS, b.getInt(STATE_TAB, TAB_HOME)));
        }

        FrameLayout centerWrap = new FrameLayout(this);
        int colW = TvOsUi.contentWidthPx(this, 820, 22);
        int padH = TvOsUi.dp(this, 22);
        int padV = TvOsUi.dp(this, 10);
        centerWrap.setPadding(padH, padV, padH, padV);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(dir);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        centerWrap.addView(root, new FrameLayout.LayoutParams(
                colW, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // ---- Row 1: Compact Editorial Top Bar (Brand + Looping Language Wheel + Live Badge) ----
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setLayoutDirection(dir);
        topBar.setClipChildren(false);
        topBar.setClipToPadding(false);

        FrameLayout iconBox = new FrameLayout(this);
        int iconBoxSz = TvOsUi.dp(this, 44);
        iconBox.setBackground(TvOsUi.pill(TvOsUi.BG_MID, TvOsUi.dp(this, 12),
                Math.max(1, TvOsUi.dp(this, 1.2f)), TvOsUi.CARD_RIM_GOLD));
        int ip = TvOsUi.dp(this, 2.5f);
        iconBox.setPadding(ip, ip, ip, ip);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getPackageManager().getApplicationIcon(getApplicationInfo()));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), TvOsUi.dp(MainActivity.this, 10));
            }
        });
        icon.setClipToOutline(true);
        iconBox.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(iconBoxSz, iconBoxSz);
        ibLp.setMarginEnd(TvOsUi.dp(this, 12));
        topBar.addView(iconBox, ibLp);

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        brandRow.setLayoutDirection(dir);

        TextView title = TvOsUi.editorialTitle(this, Lang.t(this, "فلتر الموسيقى", "Music Filter"), 22);
        title.setSingleLine(true);
        brandRow.addView(title);

        TextView tvTag = TvOsUi.brandTag(this, "TV");
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(-2, -2);
        tagLp.setMarginStart(TvOsUi.dp(this, 8));
        brandRow.addView(tvTag, tagLp);

        topBar.addView(brandRow, new LinearLayout.LayoutParams(0, -2, 1f));

        langWheel = new TvOsUi.LangWheel(this, delta -> {
            refocusLang = true;
            Lang.step(this, delta);
            recreate();
        });
        langWheel.setId(View.generateViewId());
        LinearLayout.LayoutParams lwLp = new LinearLayout.LayoutParams(-2, -2);
        lwLp.setMarginEnd(TvOsUi.dp(this, 10));
        topBar.addView(langWheel, lwLp);

        badge = new TvOsUi.StatusBadge(this);
        topBar.addView(badge);

        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(-1, -2);
        tbLp.bottomMargin = TvOsUi.dp(this, 10);
        root.addView(topBar, tbLp);

        // ---- Row 2: Centered Gliding Forged-Gold 3-Window Dock ----
        windowDock = new TvOsUi.WindowDock(this, new String[]{
                Lang.t(this, "الرئيسية", "Home"),
                Lang.t(this, "التجهيز", "Set Up"),
                Lang.t(this, "الأدوات", "Tools")
        }, activeTab, idx -> switchWindow(idx, true));
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(-2, -2);
        dockLp.gravity = Gravity.CENTER_HORIZONTAL;
        dockLp.bottomMargin = TvOsUi.dp(this, 12);
        root.addView(windowDock, dockLp);

        // ---- Row 3: Smooth Cross-Sliding Window Stage ----
        windowStage = new FrameLayout(this);
        windowStage.setClipChildren(false);
        windowStage.setClipToPadding(false);

        View homePane = buildHomePane(dir);
        View setupPane = buildSetupPane(dir);
        View toolsPane = buildToolsPane(dir);
        panes = new View[]{homePane, setupPane, toolsPane};
        firstFocusInPane = new View[]{masterToggle, connectTile, selfCheckTile};

        for (int i = 0; i < panes.length; i++) {
            panes[i].setVisibility(i == activeTab ? View.VISIBLE : View.GONE);
            windowStage.addView(panes[i], new FrameLayout.LayoutParams(-1, -2));
        }

        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(-1, -2);
        stageLp.bottomMargin = TvOsUi.dp(this, 8);
        root.addView(windowStage, stageLp);

        // ---- Quiet Single-Line Footer ----
        TextView hint = new TextView(this);
        hint.setText(Lang.t(this,
                "100% محلي داخل التلفزيون · بدون ميكروفون · بدون سحابة · Android TV 10–16",
                "100% on-device in TV RAM · zero mic · zero cloud · Android TV 10–16"));
        hint.setTextSize(10.5f);
        hint.setTextColor(TvOsUi.TEXT_MUTED);
        hint.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(hint);

        wireFocusRouting();

        setContentView(TvOsUi.stageRoot(this, Lang.t(this, "صوت نقي", "MUSIC FILTER"), centerWrap));

        show(false);
        final boolean focusLang = b != null && b.getBoolean(STATE_FOCUS_LANG, false);
        final View initialFocus = focusLang ? langWheel : firstFocusInPane[activeTab];
        initialFocus.setFocusedByDefault(true);
        initialFocus.requestFocus();
        initialFocus.post(initialFocus::requestFocus);
    }

    private View buildHomePane(int dir) {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutDirection(dir);
        pane.setClipChildren(false);
        pane.setClipToPadding(false);

        // Hero Master Filter Toggle
        masterToggle = new TvOsUi.SettingRow(this,
                Lang.t(this, "إزالة الموسيقى من التلفزيون", "Remove Music from TV"),
                Lang.t(this, "اضغط OK للتشغيل أو الإيقاف", "Press OK to turn on or off"),
                true, true);
        masterToggle.setId(View.generateViewId());
        masterToggle.setOnClickListener(v -> {
            if (!Keeper.isOn(this) && SelfCheck.isHardwareBlocked(this)) {
                TvOsUi.openActivity(this, new Intent(this, SelfCheckActivity.class));
                return;
            }
            boolean nextOn = !Keeper.isOn(this);
            Keeper.status = nextOn ? "Starting" : "Off";
            Keeper.set(this, nextOn);
            if (nextOn) KeeperJob.schedule(this);
            ui.removeCallbacks(delayedEnsure);
            Keeper.ensure(this, true, () -> postShow(false));
            ui.postDelayed(delayedEnsure, 700);
            show(true);
        });
        pane.addView(masterToggle, rowLp(TvOsUi.dp(this, 10)));

        // 2-Column Live Telemetry Strip
        statusCard = new TvOsUi.MetricCard(this, Lang.t(this, "الصوت الآن", "Audio Filter"));
        setupCard = new TvOsUi.MetricCard(this, Lang.t(this, "جاهزية التلفزيون", "TV Readiness"));
        pane.addView(twoColRow(dir, statusCard, setupCard, TvOsUi.dp(this, 10)), rowLp(TvOsUi.dp(this, 10)));

        // Single Compact Quick Action (no duplicate nav buttons!)
        reconnectTile = new TvOsUi.TileCard(this,
                Lang.t(this, "إجراء سريع", "Quick Action"),
                Lang.t(this, "إصلاح أو إعادة ربط مساعد الصوت", "Reconnect Sound Filter"),
                Lang.t(this, "يعيد تشغيل مساعد الصوت المحلي ويتحقق من صلاحيات العزل",
                        "Restarts the local audio helper and verifies filter permissions"),
                false);
        reconnectTile.setId(View.generateViewId());
        reconnectTile.setOnClickListener(v -> {
            Keeper.status = "Starting";
            Keeper.ensure(this, true, () -> postShow(false));
            show(false);
        });
        pane.addView(reconnectTile, rowLp(0));

        return pane;
    }

    private View buildSetupPane(int dir) {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutDirection(dir);
        pane.setClipChildren(false);
        pane.setClipToPadding(false);

        int gap = TvOsUi.dp(this, 8);

        ethWarnCard = new TvOsUi.MetricCard(this,
                Lang.t(this, "تنبيه Android TV 14+ (Ethernet مع Wi-Fi مغلق)",
                        "Android TV 14+ Notice (Ethernet with Wi-Fi OFF)"));
        ethWarnCard.setData(TvOsUi.STATE_DANGER,
                Lang.t(this, "اترك Wi-Fi مفعّلًا للتصحيح اللاسلكي",
                        "Leave Wi-Fi ON for Wireless Debugging"),
                Lang.t(this, "نظام Android TV 14 يوقف التصحيح اللاسلكي عندما يكون Wi-Fi مغلقًا.",
                        "Android TV 14 disables Wireless Debugging whenever Wi-Fi is OFF."));
        ethWarnCard.setVisibility(View.GONE);
        pane.addView(ethWarnCard, rowLp(gap));

        // Compact 2x2 Editorial Checklist
        TvOsUi.StepCard s1 = new TvOsUi.StepCard(this, "01",
                Lang.t(this, "افتح خيارات المطوّرين", "Unlock Developer Options"),
                Lang.t(this, "الإعدادات ← حول ← اضغط OK 7 مرات على «رقم الإصدار»",
                        "Settings → About → press OK 7 times on Build"));
        TvOsUi.StepCard s2 = new TvOsUi.StepCard(this, "02",
                Lang.t(this, "فعّل تصحيح USB / الشبكة", "Enable USB / Wireless Debugging"),
                Lang.t(this, "في خيارات المطوّرين فعّل التصحيح (أو الاقتران اللاسلكي QR)",
                        "Turn ON USB Debugging (or Wireless Debugging QR on TV 12–16)"));
        TvOsUi.StepCard s3 = new TvOsUi.StepCard(this, "03",
                Lang.t(this, "وافق «السماح دائمًا»", "Approve \"Always Allow\""),
                Lang.t(this, "اضغط «ربط وتشغيل» أدناه ثم وافق على نافذة التلفزيون",
                        "Press Connect below and tick Always allow on the TV prompt"));
        TvOsUi.StepCard s4 = new TvOsUi.StepCard(this, "04",
                Lang.t(this, "الساوند بار: Stereo PCM", "Soundbar: Stereo PCM"),
                Lang.t(this, "اضبط خرج الصوت الرقمي إلى PCM إذا كان التلفزيون متصلاً بساوند بار",
                        "Set Digital Audio Output to PCM when using a soundbar"));

        pane.addView(twoColRow(dir, s1, s2, gap), rowLp(gap));
        pane.addView(twoColRow(dir, s3, s4, gap), rowLp(TvOsUi.dp(this, 10)));

        // Action Bar (Connect & Start · Wireless QR / Full Guide · TV Settings)
        connectTile = new TvOsUi.TileCard(this,
                Lang.t(this, "الخطوة الأخيرة", "Final Step"),
                Lang.t(this, "ربط وتشغيل الفلتر الآن", "Connect & Start Filter"),
                Lang.t(this, "يبدأ الفلتر ويطلب الموافقة لمرة واحدة", "Links helper & starts filtering"),
                true);
        connectTile.setId(View.generateViewId());
        connectTile.setOnClickListener(v -> {
            Keeper.status = "Starting";
            Keeper.set(this, true);
            KeeperJob.schedule(this);
            Keeper.ensure(this, true, () -> postShow(false));
            show(false);
        });

        TvOsUi.TileCard guideOrQrTile;
        if (Build.VERSION.SDK_INT >= 31) {
            guideOrQrTile = new TvOsUi.TileCard(this,
                    Lang.t(this, "Android TV 12–16", "Android TV 12–16"),
                    Lang.t(this, "اقتران لاسلكي عبر QR", "Wireless QR Pairing"),
                    Lang.t(this, "أدخل الرمز من هاتفك بالمسح الضوئي", "Scan QR on phone to pair"),
                    false);
            guideOrQrTile.setOnClickListener(v ->
                    TvOsUi.openActivity(this, new Intent(this, WirelessPairingActivity.class)));
        } else {
            guideOrQrTile = new TvOsUi.TileCard(this,
                    Lang.t(this, "شرح مفصّل", "Detailed Guide"),
                    Lang.t(this, "دليل الإعداد الكامل", "Full Setup Checklist"),
                    Lang.t(this, "عرض كل تفاصيل الصلاحيات والخصوصية", "Full permissions & privacy details"),
                    false);
            guideOrQrTile.setOnClickListener(v ->
                    TvOsUi.openActivity(this, new Intent(this, SetupGuideActivity.class)));
        }
        guideOrQrTile.setId(View.generateViewId());

        TvOsUi.TileCard settingsTile = new TvOsUi.TileCard(this,
                Lang.t(this, "اختصار النظام", "System Shortcut"),
                Lang.t(this, "فتح إعدادات التلفزيون", "Open TV Settings"),
                Lang.t(this, "ينقلك إلى خيارات المطوّرين أو حول", "Jumps to Developer Options / About"),
                false);
        settingsTile.setId(View.generateViewId());
        settingsTile.setOnClickListener(v -> openTvSettings());

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setLayoutDirection(dir);
        actions.setClipChildren(false);
        actions.setClipToPadding(false);

        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        a1.setMarginEnd(gap);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        a2.setMarginEnd(gap);
        actions.addView(connectTile, a1);
        actions.addView(guideOrQrTile, a2);
        actions.addView(settingsTile, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        pane.addView(actions, rowLp(0));

        // Up from any action tile in Set Up goes cleanly to the active tab in WindowDock
        int setupTabId = windowDock.getTabView(TAB_SETUP).getId();
        connectTile.setNextFocusUpId(setupTabId);
        guideOrQrTile.setNextFocusUpId(setupTabId);
        settingsTile.setNextFocusUpId(setupTabId);

        return pane;
    }

    private View buildToolsPane(int dir) {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutDirection(dir);
        pane.setClipChildren(false);
        pane.setClipToPadding(false);

        int gap = TvOsUi.dp(this, 8);

        // 2-Column Live Hardware & Memory Strip
        memoryCard = new TvOsUi.MetricCard(this, Lang.t(this, "ذاكرة التلفزيون (RAM)", "TV Memory (RAM)"));
        engineCard = new TvOsUi.MetricCard(this, Lang.t(this, "محرك الذكاء الاصطناعي", "On-TV AI Engine"));
        pane.addView(twoColRow(dir, memoryCard, engineCard, gap), rowLp(TvOsUi.dp(this, 10)));

        // 2x2 Compact Action Grid
        selfCheckTile = new TvOsUi.TileCard(this,
                Lang.t(this, "فحص صامت · 5 ثوانٍ", "Silent · 5 Seconds"),
                Lang.t(this, "فحص توافق وسرعة التلفزيون", "TV Hardware Self-Check"),
                "", true);
        selfCheckTile.setId(View.generateViewId());
        selfCheckTile.setOnClickListener(v ->
                TvOsUi.openActivity(this, new Intent(this, SelfCheckActivity.class)));

        updatesTile = new TvOsUi.TileCard(this,
                "v" + Updater.currentVersionName(this) + " · SHA-256",
                Lang.t(this, "التحديثات، الذاكرة والحذف الآمن", "Updates, Low-RAM & Safe Uninstall"),
                Lang.t(this, "تحقق يدوي من التحديثات، حماية الذاكرة، وحذف التطبيق بأمان",
                        "Manual SHA-256 updates, Low-RAM guard & clean uninstall"),
                false);
        updatesTile.setId(View.generateViewId());
        updatesTile.setOnClickListener(v ->
                TvOsUi.openActivity(this, new Intent(this, AdvancedActivity.class)));

        TvOsUi.TileCard creditsTile = new TvOsUi.TileCard(this,
                Lang.t(this, "مفتوح المصدر · MIT", "Open Source · MIT"),
                Lang.t(this, "الخصوصية والتراخيص المفتوحة", "Privacy & Open-Source Licenses"),
                Lang.t(this, "ضمان عدم إرسال أي صوت + جميع التراخيص الـ 19",
                        "Zero-cloud guarantee & all 19 clean attributions"),
                false);
        creditsTile.setId(View.generateViewId());
        creditsTile.setOnClickListener(v ->
                TvOsUi.openActivity(this, new Intent(this, CreditsActivity.class)));

        TvOsUi.TileCard fullGuideTile = new TvOsUi.TileCard(this,
                Lang.t(this, "الدليل الكامل", "Full Guide"),
                Lang.t(this, "صفحة الإعداد الكاملة", "Full Setup Guide"),
                Lang.t(this, "عرض شاشة التجهيز الكاملة واختصارات الإعداد",
                        "Open the dedicated full-screen setup checklist"),
                false);
        fullGuideTile.setId(View.generateViewId());
        fullGuideTile.setOnClickListener(v ->
                TvOsUi.openActivity(this, new Intent(this, SetupGuideActivity.class)));

        pane.addView(twoColRow(dir, selfCheckTile, updatesTile, gap), rowLp(gap));
        pane.addView(twoColRow(dir, creditsTile, fullGuideTile, gap), rowLp(0));

        int toolsTabId = windowDock.getTabView(TAB_TOOLS).getId();
        selfCheckTile.setNextFocusUpId(toolsTabId);
        updatesTile.setNextFocusUpId(toolsTabId);

        return pane;
    }

    private void wireFocusRouting() {
        int dockActiveId = windowDock.getTabView(activeTab).getId();
        int firstId = firstFocusInPane[activeTab].getId();

        langWheel.setNextFocusDownId(dockActiveId);
        windowDock.setUpDownTargets(langWheel.getId(), firstId);
        masterToggle.setNextFocusUpId(windowDock.getTabView(TAB_HOME).getId());
    }

    private void switchWindow(int nextTab, boolean animate) {
        if (nextTab < 0 || nextTab >= panes.length || nextTab == activeTab) return;
        int prevTab = activeTab;
        activeTab = nextTab;

        View prevPane = panes[prevTab];
        View nextPane = panes[nextTab];
        prevPane.animate().cancel();
        nextPane.animate().cancel();
        prevPane.setVisibility(View.GONE);
        prevPane.setAlpha(1f);
        prevPane.setTranslationX(0f);

        nextPane.setVisibility(View.VISIBLE);
        if (animate) {
            boolean forward = nextTab > prevTab;
            if (Lang.isArabic(this)) forward = !forward;
            float slidePx = TvOsUi.dp(this, 24) * (forward ? 1f : -1f);
            nextPane.setAlpha(0f);
            nextPane.setTranslationX(slidePx);
            nextPane.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator(2f))
                    .start();
        } else {
            nextPane.setAlpha(1f);
            nextPane.setTranslationX(0f);
        }

        wireFocusRouting();
        show(false);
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

    @Override public void onBackPressed() {
        if (activeTab != TAB_HOME) {
            windowDock.selectTab(TAB_HOME, true);
            masterToggle.requestFocus();
            return;
        }
        super.onBackPressed();
    }

    private void postShow(boolean anim) {
        ui.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            show(anim);
        });
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, activeTab);
        outState.putBoolean(STATE_FOCUS_LANG, refocusLang || (langWheel != null && langWheel.hasFocus()));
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
            badge.setStatus(TvOsUi.STATE_IDLE, Lang.t(this, "متوقّف", "Off"));
            statusCard.setData(TvOsUi.STATE_IDLE, Lang.t(this, "صوت التلفزيون العادي", "Normal TV Sound"),
                    Lang.t(this, "الفلتر متوقّف حاليًا", "Music filter is turned off"));
        } else if (healthy && aside) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — اضغط OK للإيقاف", "Enabled — press OK to turn off"));
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "تطبيق محمي", "Protected App"));
            statusCard.setData(TvOsUi.STATE_WARN, Lang.t(this, "صوت عادي (DRM)", "Normal Audio (DRM)"),
                    Lang.t(this, "التطبيق الحالي محمي؛ يتوقّف الفلتر مؤقتًا بأمان",
                            "Current app blocks audio capture; filter pauses safely"));
        } else if (healthy) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "يعمل الآن محليًا على تطبيقات التلفزيون — اضغط OK للإيقاف",
                    "Active locally across TV apps — press OK to turn off"));
            badge.setStatus(TvOsUi.STATE_ACTIVE, Lang.t(this, "يعمل الآن", "Active"));
            statusCard.setData(TvOsUi.STATE_ACTIVE, Lang.t(this, "يزيل الموسيقى الآن", "Removing Music"),
                    Lang.t(this, "عزل فوري محلي داخل ذاكرة التلفزيون",
                            "Real-time on-device vocal isolation"));
        } else if (active) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — جاري ربط مساعد الصوت المحلي…",
                    "Enabled — connecting local audio helper…"));
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "جاري الربط…", "Connecting…"));
            statusCard.setData(TvOsUi.STATE_WARN, Lang.t(this, "جاري تجهيز الصوت", "Linking Audio Helper"),
                    Lang.localizeStatus(this, raw, true));
        } else {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — اضغط OK للإيقاف", "Enabled — press OK to turn off"));
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "قيد التجهيز…", "Starting…"));
            statusCard.setData(TvOsUi.STATE_WARN, Lang.localizeStatus(this, raw, false),
                    Lang.t(this, "يبدأ تلقائيًا فور اكتمال الربط", "Starts automatically once linked"));
        }

        SelfCheck.Result sc = SelfCheck.loadCached(this);
        if (SelfCheck.isHardwareBlocked(this)) {
            setupCard.setData(TvOsUi.STATE_DANGER,
                    sc.isSlowBlocked()
                            ? Lang.t(this, "معالج التلفزيون بطيء", "TV Processor Too Slow")
                            : Lang.t(this, "التلفزيون غير متوافق", "TV Not Compatible"),
                    Lang.t(this, "افتح «الأدوات ← فحص التلفزيون» للتفاصيل",
                            "Open Tools → Hardware Self-Check for details"));
        } else if (healthy || Keeper.adbReady) {
            setupCard.setData(TvOsUi.STATE_ACTIVE,
                    Lang.t(this, "التلفزيون جاهز ومربوط", "TV Ready & Linked"),
                    Lang.t(this, "يعود تلقائيًا بعد إعادة تشغيل التلفزيون",
                            "Auto-resumes cleanly after TV reboot"));
        } else if ("STUCK_ADB_PROMPT".equals(raw)) {
            setupCard.setData(TvOsUi.STATE_WARN,
                    Lang.t(this, "لم تظهر نافذة السماح؟", "No Debugging Popup?"),
                    Lang.t(this, "أطفئ تصحيح USB ثم أعد تشغيله واضغط إعادة الربط",
                            "Toggle USB Debugging OFF → ON in Settings, then retry"));
        } else if (raw.contains("Waiting for you") || raw.contains("wasn't allowed")) {
            setupCard.setData(TvOsUi.STATE_WARN,
                    Lang.t(this, "وافق على رسالة التلفزيون", "Approve TV Popup"),
                    Lang.t(this, "اختر «السماح دائمًا» ثم موافق",
                            "Tick \"Always allow\" then press OK"));
        } else if (AdbConnector.isEthernetWithWifiOff(this)) {
            setupCard.setData(TvOsUi.STATE_WARN,
                    Lang.t(this, "فعّل Wi-Fi للتصحيح اللاسلكي", "Leave Wi-Fi ON"),
                    Lang.t(this, "Android TV 14 يوقف التصحيح اللاسلكي إذا كان Wi-Fi مغلقًا",
                            "Android TV 14 needs Wi-Fi ON for Wireless Debugging"));
        } else if (raw.contains("Can't reach")) {
            setupCard.setData(TvOsUi.STATE_DANGER,
                    Lang.t(this, "يحتاج تجهيزًا لمرة واحدة", "One-Time Setup Needed"),
                    Lang.t(this, "انتقل إلى نافذة «التجهيز» بالأعلى (تصحيح USB مغلق)",
                            "Switch to the Set Up window above (Debugging is off)"));
        } else {
            setupCard.setData(TvOsUi.TEXT_SECONDARY,
                    Lang.t(this, "اضغط التشغيل للفحص", "Turn On to Check"),
                    Lang.t(this, "أو انتقل إلى نافذة «التجهيز» للإعداد الأول",
                            "Or switch to Set Up above for first-time setup"));
        }

        // Window 1 (Set Up) live banner & connect status
        if (ethWarnCard != null) {
            ethWarnCard.setVisibility(AdbConnector.isEthernetWithWifiOff(this) ? View.VISIBLE : View.GONE);
        }
        if (connectTile != null) {
            if (healthy) {
                connectTile.setSubtitleText(Lang.t(this, "تم التجهيز ويعمل بنجاح!", "Linked and filtering live!"));
            } else if (Keeper.adbReady) {
                connectTile.setSubtitleText(Lang.t(this, "التلفزيون مربوط — اضغط لتشغيل الفلتر", "TV linked — press to start"));
            } else {
                connectTile.setSubtitleText(Lang.t(this, "يبدأ الفلتر ويطلب الموافقة لمرة واحدة", "Links helper & starts filtering"));
            }
        }

        // Window 2 (Tools) live memory & AI engine telemetry
        if (memoryCard != null) {
            long[] mem = memory();
            long totalMb = Keeper.totalRamMb();
            int memState = (mem[0] > 0 && mem[0] < 320) ? TvOsUi.STATE_WARN : TvOsUi.STATE_ACTIVE;
            String main = totalMb > 0
                    ? String.format(Locale.US, "%d / %d MB", mem[0], totalMb)
                    : String.format(Locale.US, "%d MB", mem[0]);
            memoryCard.setData(memState, main,
                    Keeper.isLowRamGuardEnabled(this)
                            ? Lang.t(this, "حماية الذاكرة المنخفضة مفعّلة", "Low-RAM Guard enabled")
                            : Lang.t(this, "ذاكرة متاحة للاستخدام الآن", "Usable memory right now"));
        }
        if (engineCard != null && selfCheckTile != null) {
            if (sc.completed) {
                if (!sc.isCompatible()) {
                    engineCard.setData(TvOsUi.STATE_DANGER,
                            Lang.t(this, "غير متوافق / بطيء", "Blocked Safely"),
                            Lang.t(this, "افتح فحص التلفزيون للتفاصيل", "Open Hardware Self-Check"));
                    selfCheckTile.setSubtitleText(Lang.t(this, "التلفزيون غير متوافق — اضغط للتفاصيل",
                            "Blocked safely — press for details"));
                } else {
                    String modeLabel = SelfCheck.MODE_K1.equals(sc.mode)
                            ? Lang.t(this, "كمون منخفض K=1", "Low-Latency K=1")
                            : Lang.t(this, "خفيف K=4", "Lite Mode K=4");
                    float ms = SelfCheck.MODE_K1.equals(sc.mode) ? sc.k1P95Ms : sc.k4P95Ms;
                    String detail = ms > 0f
                            ? String.format(Locale.US, "clean_v5_75k · %.1f ms / 16 ms", ms)
                            : "clean_v5_75k · ONNX XNNPACK";
                    engineCard.setData(TvOsUi.STATE_ACTIVE, modeLabel, detail);
                    selfCheckTile.setSubtitleText(detail);
                }
            } else {
                engineCard.setData(TvOsUi.TEXT_SECONDARY,
                        "clean_v5_75k",
                        Lang.t(this, "سيُفحص تلقائيًا خلال 5 ثوانٍ", "Auto-calibrates in ~5 s"));
                selfCheckTile.setSubtitleText(Lang.t(this, "اختبار صامت لسرعة معالج التلفزيون",
                        "5 s silent CPU & audio compatibility test"));
            }
        }

        if (langWheel != null) langWheel.refreshLabels(this);
    }

    @Override protected void onResume() {
        super.onResume();
        Keeper.setUiForeground(true);
        KeeperJob.schedule(this);
        SelfCheck.runIfNeeded(this, r -> postShow(false));
        if (Keeper.isOn(this) || FilterService.active || Keeper.adbReady || Keeper.isAdbAuthorized(this)) {
            Keeper.ensure(this, false, () -> postShow(false));
        }
        ui.post(refresh);
    }

    @Override protected void onPause() {
        Keeper.setUiForeground(false);
        ui.removeCallbacks(refresh);
        ui.removeCallbacks(delayedEnsure);
        super.onPause();
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
