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
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * Compact 3-Window Editorial Living-Room dashboard for Music Filter (Voice Only TV).
 * Matches musicfilter.org's Madinah Dusk & Crisp Minimal Olive design:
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
    private TvOsUi.TileCard reportTile;
    private android.app.AlertDialog activeDialog;

    // Window 1: Set Up
    private TvOsUi.MetricCard ethWarnCard;
    private TvOsUi.TileCard settingsTile;
    private TvOsUi.TileCard connectTile;

    // Window 2: Tools
    private TvOsUi.MetricCard memoryCard;
    private TvOsUi.MetricCard engineCard;
    private TvOsUi.TileCard selfCheckTile;
    private TvOsUi.TileCard updatesTile;
    private TvOsUi.TileCard creditsTile;
    private TvOsUi.TileCard fullGuideTile;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean firstRender = true;
    private boolean resumed;
    private boolean refocusLang;
    private boolean initialFocusPending;
    private View pendingInitialFocus;
    private boolean needsSetupAction;
    private final Runnable onStateChanged = () -> postShow(false);
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (!resumed || isFinishing() || isDestroyed()) return;
            show(false);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        int dir = TvOsUi.layoutDir(this);
        if (b != null) {
            activeTab = Math.max(0, Math.min(TAB_TOOLS, b.getInt(STATE_TAB, TAB_HOME)));
        }

        FrameLayout centerWrap = new FrameLayout(this);
        centerWrap.setClipChildren(false);
        centerWrap.setClipToPadding(false);
        int colW = TvOsUi.contentWidthPx(this, 820, 28);
        int padH = TvOsUi.dp(this, 28);
        int padV = TvOsUi.dp(this, 14);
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
        int iconBoxSz = TvOsUi.dp(this, 46);
        iconBox.setBackground(TvOsUi.pill(TvOsUi.BG_MID, iconBoxSz / 2f,
                Math.max(1, TvOsUi.dp(this, 1.3f)), TvOsUi.CARD_RIM_GOLD));
        int ip = TvOsUi.dp(this, 2f);
        iconBox.setPadding(ip, ip, ip, ip);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getPackageManager().getApplicationIcon(getApplicationInfo()));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconBox.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(iconBoxSz, iconBoxSz);
        ibLp.setMarginEnd(TvOsUi.dp(this, 12));
        topBar.addView(iconBox, ibLp);

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        brandRow.setLayoutDirection(dir);

        TextView title = TvOsUi.editorialTitle(this, Lang.t(this, "فلتر الموسيقى", "Music Filter"), 20.5f);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setMaxWidth(TvOsUi.dp(this, 235));
        title.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        brandRow.addView(title);

        TextView tvTag = TvOsUi.brandTag(this, "TV");
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(-2, -2);
        tagLp.setMarginStart(TvOsUi.dp(this, 8));
        brandRow.addView(tvTag, tagLp);

        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(0, -2, 1f);
        brLp.setMarginEnd(TvOsUi.dp(this, 10));
        topBar.addView(brandRow, brLp);

        langWheel = new TvOsUi.LangWheel(this, delta -> {
            refocusLang = true;
            Lang.step(this, delta);
            recreate();
        });
        langWheel.setId(View.generateViewId());
        topBar.addView(langWheel, new LinearLayout.LayoutParams(-2, -2));

        badge = new TvOsUi.StatusBadge(this);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(-2, -2);
        badgeLp.setMarginStart(TvOsUi.dp(this, 12));
        topBar.addView(badge, badgeLp);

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
        firstFocusInPane = new View[]{masterToggle, settingsTile, selfCheckTile};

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

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.addView(centerWrap, new FrameLayout.LayoutParams(-1, -2));
        setContentView(TvOsUi.stageRoot(this, scroll));

        show(false);
        final boolean focusLang = b != null && b.getBoolean(STATE_FOCUS_LANG, false);
        // Always start selection on the Home tab button (not LangWheel) so users never accidentally flip language on open.
        final View initialFocus = focusLang ? langWheel : windowDock.getTabView(activeTab);
        pendingInitialFocus = initialFocus;
        initialFocusPending = true;
        initialFocus.setFocusedByDefault(true);
        initialFocus.requestFocus();
        initialFocus.post(initialFocus::requestFocus);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && initialFocusPending && pendingInitialFocus != null) {
            initialFocusPending = false;
            if (!pendingInitialFocus.hasFocus()) {
                pendingInitialFocus.requestFocus();
            }
        }
    }

    private View buildHomePane(int dir) {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutDirection(dir);
        pane.setClipChildren(false);
        pane.setClipToPadding(false);

        // Clickable 1 (Top): Hero Master Filter Toggle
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
            masterToggle.pulseConfirm();
            Keeper.status = nextOn ? "Starting" : "Off";
            Keeper.set(this, nextOn);
            if (nextOn) KeeperJob.schedule(this);
            Keeper.ensure(this, true, () -> postShow(false));
            show(true);
        });
        pane.addView(masterToggle, rowLp(TvOsUi.dp(this, 8)));

        // Clickable 2 (Above non-clickables): Smart Quick Action + On-Demand Error Report Tile (hidden when healthy)
        reconnectTile = new TvOsUi.TileCard(this,
                Lang.t(this, "إجراء سريع", "Quick Action"),
                Lang.t(this, "إصلاح أو إعادة ربط الفلتر", "Reconnect & Verify Permissions"),
                Lang.t(this, "يعيد تشغيل مساعد الصوت المحلي ويتحقق من كل الصلاحيات المطلوبة",
                        "Restarts the local audio helper and checks all required permissions"),
                false);
        reconnectTile.setId(View.generateViewId());
        reconnectTile.setOnClickListener(v -> {
            if (SelfCheck.isHardwareBlocked(this)) {
                TvOsUi.openActivity(this, new Intent(this, SelfCheckActivity.class));
                return;
            }
            if (needsSetupAction) {
                windowDock.selectTab(TAB_SETUP, true);
                firstFocusInPane[TAB_SETUP].requestFocus();
                return;
            }
            Keeper.status = "Starting";
            Keeper.set(this, true);
            KeeperJob.schedule(this);
            Keeper.ensure(this, true, () -> postShow(false));
            show(false);
        });

        reportTile = new TvOsUi.TileCard(this,
                "MF",
                Lang.t(this, "الإبلاغ عن خطأ / المساعدة", "Report Error / Get Help"),
                Lang.t(this, "امسح QR أو انسخ رمز الخطأ المختصر", "Scan QR or share short anonymous code"),
                false);
        reportTile.setId(View.generateViewId());
        reportTile.setVisibility(View.GONE);
        reportTile.setOnClickListener(v -> {
            ErrorCode.Report err = ErrorCode.detect(this);
            if (err == null) return;
            dismissActiveDialog();
            activeDialog = ErrorCode.showReportDialog(this, err, () -> show(false));
        });

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setLayoutDirection(dir);
        actionRow.setClipChildren(false);
        actionRow.setClipToPadding(false);
        actionRow.addView(reconnectTile, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.35f));
        LinearLayout.LayoutParams repLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        repLp.setMarginStart(TvOsUi.dp(this, 10));
        actionRow.addView(reportTile, repLp);
        pane.addView(actionRow, rowLp(TvOsUi.dp(this, 10)));

        // Non-Clickable Live Telemetry & Diagnostic Strip (BELOW all clickables)
        statusCard = new TvOsUi.MetricCard(this, Lang.t(this, "حالة الفلتر الآن", "Filter Status"));
        setupCard = new TvOsUi.MetricCard(this, Lang.t(this, "الصلاحيات والاتصال", "Permissions & Link"));
        pane.addView(twoColRow(dir, statusCard, setupCard, TvOsUi.dp(this, 10)), rowLp(0));

        return pane;
    }

    private View buildSetupPane(int dir) {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutDirection(dir);
        pane.setClipChildren(false);
        pane.setClipToPadding(false);

        int gap = TvOsUi.dp(this, 8);

        // Clickable Action Bar AT THE TOP (ordered logically: Step 1 & 2 -> QR/Guide -> Final Step)
        settingsTile = new TvOsUi.TileCard(this,
                Lang.t(this, "الخطوة 1 و 2", "Step 1 & 2"),
                Lang.t(this, "افتح إعدادات التلفزيون", "Open TV Settings"),
                Lang.t(this, "ينقلك إلى «حول» أو «خيارات المطوّرين» مباشرة", "Jumps to About or Developer Options"),
                false);
        settingsTile.setId(View.generateViewId());
        settingsTile.setOnClickListener(v -> openTvSettings());

        TvOsUi.TileCard guideOrQrTile;
        if (Build.VERSION.SDK_INT >= 31) {
            guideOrQrTile = new TvOsUi.TileCard(this,
                    Lang.t(this, "Android TV 12–16", "Android TV 12–16"),
                    Lang.t(this, "اقتران لاسلكي عبر QR", "Wireless QR Pairing"),
                    Lang.t(this, "امسح الرمز بهاتفك لإدخال رمز الإقران", "Scan QR on phone to pair in 10 s"),
                    false);
            guideOrQrTile.setOnClickListener(v ->
                    TvOsUi.openActivity(this, new Intent(this, WirelessPairingActivity.class)));
        } else {
            guideOrQrTile = new TvOsUi.TileCard(this,
                    Lang.t(this, "دليل كامل", "Walkthrough"),
                    Lang.t(this, "شرح التفعيل خطوة بخطوة", "Full Easy Setup Guide"),
                    Lang.t(this, "عرض كل تفاصيل الصلاحيات والخصوصية", "Full permissions & easy steps"),
                    false);
            guideOrQrTile.setOnClickListener(v ->
                    TvOsUi.openActivity(this, new Intent(this, SetupGuideActivity.class)));
        }
        guideOrQrTile.setId(View.generateViewId());

        connectTile = new TvOsUi.TileCard(this,
                Lang.t(this, "الخطوة الأخيرة", "Final Step"),
                Lang.t(this, "ربط وتشغيل الفلتر الآن", "Connect & Start Filter"),
                Lang.t(this, "يبدأ الفلتر ويطلب الموافقة لمرة واحدة", "Links helper & starts filtering"),
                true);
        connectTile.setId(View.generateViewId());
        connectTile.setOnClickListener(v -> {
            if (SelfCheck.isHardwareBlocked(this)) {
                TvOsUi.openActivity(this, new Intent(this, SelfCheckActivity.class));
                return;
            }
            Keeper.status = "Starting";
            Keeper.set(this, true);
            KeeperJob.schedule(this);
            Keeper.ensure(this, true, () -> postShow(false));
            show(false);
        });

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setLayoutDirection(dir);
        actions.setClipChildren(false);
        actions.setClipToPadding(false);

        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        a1.setMarginEnd(gap);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        a2.setMarginEnd(gap);
        actions.addView(settingsTile, a1);
        actions.addView(guideOrQrTile, a2);
        actions.addView(connectTile, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        pane.addView(actions, rowLp(TvOsUi.dp(this, 10)));

        // Non-clickable Ethernet warning & ultra-simple from-scratch 4-step walkthrough BELOW clickables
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

        TvOsUi.StepCard s1 = new TvOsUi.StepCard(this, "01",
                Lang.t(this, "اضغط «افتح إعدادات التلفزيون» بالأعلى", "Press \"Open TV Settings\" Above"),
                Lang.t(this, "اذهب إلى «حول / About» ← انزل إلى «رقم الإصدار / Build» ← اضغط OK 7 مرات حتى تظهر «أصبحت مطوّرًا».",
                        "Go to About → scroll to Build → press OK 7 times until it says \"You are now a developer\"."));
        TvOsUi.StepCard s2 = new TvOsUi.StepCard(this, "02",
                Lang.t(this, "فعّل تصحيح USB (أو اللاسلكي)", "Turn ON USB / Wireless Debugging"),
                Lang.t(this, "ارجع خطوة ← افتح «خيارات المطوّرين» ← فعّل «تصحيح أخطاء USB» (أو «التصحيح اللاسلكي» مع زر QR بالأعلى).",
                        "Go back → open Developer Options → turn ON USB Debugging (or Wireless Debugging + QR button above)."));
        TvOsUi.StepCard s3 = new TvOsUi.StepCard(this, "03",
                Lang.t(this, "ارجع هنا واضغط «ربط وتشغيل»", "Come Back & Press \"Connect & Start\""),
                Lang.t(this, "ستظهر نافذة على التلفزيون: ضع صح على «السماح دائمًا» ثم اضغط OK. تم! يعمل تلقائيًا بعدها دائمًا.",
                        "A TV popup appears: tick \"Always allow\" and press OK. Done — it auto-starts after every reboot!"));
        TvOsUi.StepCard s4 = new TvOsUi.StepCard(this, "04",
                Lang.t(this, "إذا لديك ساوند بار: اختر PCM", "Have a Soundbar? Pick Stereo PCM"),
                Lang.t(this, "الإعدادات ← الصوت ← إخراج الصوت الرقمي ← PCM (حتى لا تتجاوز صيغة Dolby الفلتر).",
                        "TV Settings → Sound → Digital Audio Output → PCM (prevents Dolby bitstream from bypassing filter)."));

        pane.addView(twoColRow(dir, s1, s2, gap), rowLp(gap));
        pane.addView(twoColRow(dir, s3, s4, gap), rowLp(0));

        // Up from any action tile in Set Up goes cleanly to the active tab in WindowDock
        int setupTabId = windowDock.getTabView(TAB_SETUP).getId();
        connectTile.setNextFocusUpId(setupTabId);
        settingsTile.setNextFocusUpId(setupTabId);
        guideOrQrTile.setNextFocusUpId(setupTabId);

        return pane;
    }

    private View buildToolsPane(int dir) {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutDirection(dir);
        pane.setClipChildren(false);
        pane.setClipToPadding(false);

        int gap = TvOsUi.dp(this, 8);

        // 2x2 Clickable Action Grid AT THE TOP (above non-clickable telemetry cards)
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

        creditsTile = new TvOsUi.TileCard(this,
                Lang.t(this, "مفتوح المصدر · MIT", "Open Source · MIT"),
                Lang.t(this, "الخصوصية والتراخيص المفتوحة", "Privacy & Open-Source Licenses"),
                Lang.t(this, "ضمان عدم إرسال أي صوت + جميع التراخيص الـ 19",
                        "Zero-cloud guarantee & all 19 clean attributions"),
                false);
        creditsTile.setId(View.generateViewId());
        creditsTile.setOnClickListener(v ->
                TvOsUi.openActivity(this, new Intent(this, CreditsActivity.class)));

        fullGuideTile = new TvOsUi.TileCard(this,
                Lang.t(this, "الدليل السهل", "Easy Guide"),
                Lang.t(this, "شرح التفعيل خطوة بخطوة", "Step-by-Step Enable Guide"),
                Lang.t(this, "شاشة التجهيز الكاملة وشرح كل صلاحية",
                        "Full setup walkthrough & permission breakdown"),
                false);
        fullGuideTile.setId(View.generateViewId());
        fullGuideTile.setOnClickListener(v ->
                TvOsUi.openActivity(this, new Intent(this, SetupGuideActivity.class)));

        pane.addView(twoColRow(dir, selfCheckTile, updatesTile, gap), rowLp(gap));
        pane.addView(twoColRow(dir, creditsTile, fullGuideTile, gap), rowLp(TvOsUi.dp(this, 10)));

        // Non-clickable Hardware & Memory Telemetry Strip BELOW all clickables
        memoryCard = new TvOsUi.MetricCard(this, Lang.t(this, "ذاكرة التلفزيون (RAM)", "TV Memory (RAM)"));
        engineCard = new TvOsUi.MetricCard(this, Lang.t(this, "محرك الذكاء الاصطناعي", "On-TV AI Engine"));
        pane.addView(twoColRow(dir, memoryCard, engineCard, gap), rowLp(0));

        int toolsTabId = windowDock.getTabView(TAB_TOOLS).getId();
        selfCheckTile.setNextFocusUpId(toolsTabId);
        updatesTile.setNextFocusUpId(toolsTabId);
        selfCheckTile.setNextFocusDownId(creditsTile.getId());
        updatesTile.setNextFocusDownId(fullGuideTile.getId());
        creditsTile.setNextFocusUpId(selfCheckTile.getId());
        fullGuideTile.setNextFocusUpId(updatesTile.getId());

        return pane;
    }

    private void wireFocusRouting() {
        int dockActiveId = windowDock.getTabView(activeTab).getId();
        int firstId = firstFocusInPane[activeTab].getId();

        langWheel.setNextFocusDownId(dockActiveId);
        windowDock.setUpDownTargets(langWheel.getId(), firstId);
        masterToggle.setNextFocusUpId(windowDock.getTabView(TAB_HOME).getId());
        masterToggle.setNextFocusDownId(reconnectTile.getId());
        reconnectTile.setNextFocusUpId(masterToggle.getId());
        reportTile.setNextFocusUpId(masterToggle.getId());
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) { }
            activeDialog = null;
        }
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
            if (Lang.isRtl(this)) forward = !forward;
            float slidePx = TvOsUi.dp(this, 16) * (forward ? 1f : -1f);
            nextPane.setAlpha(0f);
            nextPane.setTranslationX(slidePx);
            nextPane.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(90)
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
            windowDock.getTabView(TAB_HOME).requestFocus();
            return;
        }
        super.onBackPressed();
    }

    private void postShow(boolean anim) {
        ui.post(() -> {
            if (!resumed || isFinishing() || isDestroyed()) return;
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

        SelfCheck.Result sc = SelfCheck.loadCached(this);
        boolean hwBlocked = SelfCheck.isHardwareBlocked(this);
        boolean ethWifiOff = AdbConnector.isEthernetWithWifiOff(this);
        boolean missingRecAudio = Build.VERSION.SDK_INT >= 30
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                   != android.content.pm.PackageManager.PERMISSION_GRANTED;
        boolean cantReach = raw.contains("Can't reach");
        boolean stuckPopup = "STUCK_ADB_PROMPT".equals(raw);
        boolean waitPopup = raw.contains("Waiting for you") || raw.contains("wasn't allowed");
        boolean refusedCap = raw.contains("refused audio capture");
        boolean hardErr = raw.startsWith("Can't start") || raw.startsWith("Set-up failed:") || raw.startsWith("The helper didn't start:");
        needsSetupAction = !healthy && !Keeper.adbReady && (cantReach || ethWifiOff);

        masterToggle.setChecked(on, anim);
        if (hwBlocked) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "متوقّف بأمان — هذا التلفزيون غير متوافق (اضغط للتفاصيل)",
                    "Blocked safely — this TV is not compatible (press OK for details)"));
            badge.setStatus(TvOsUi.STATE_DANGER, Lang.t(this, "غير متوافق", "Not Compatible"));
            String reason = !sc.apiOk
                    ? Lang.t(this, "النظام أقدم من Android 10 (API 29) ولا يدعم التقاط الصوت.",
                             "TV OS is older than Android 10 (API 29) and lacks audio capture.")
                    : !sc.nativeCrashStage.isEmpty()
                    ? Lang.t(this, "تعذّر تشغيل محرك الذكاء الاصطناعي على هذا التلفزيون",
                             "AI engine stopped safely during hardware check")
                            + " (stage=" + sc.nativeCrashStage + " · " + CrashLog.deviceTag() + ")"
                    : !sc.dynamicsOk
                    ? Lang.t(this, "التلفزيون يفتقد مكوّن الصوت DynamicsProcessing المطلوب لكتم الموسيقى.",
                             "TV is missing the DynamicsProcessing audio HAL required to mute music.")
                    : Lang.t(this, "معالج التلفزيون أبطأ من العزل الفوري (> 14 ms) لتفادي تقطّع الصوت.",
                             "TV processor is too slow for real-time AI (> 14 ms) — blocked to avoid stutter.");
            statusCard.setData(TvOsUi.STATE_DANGER, Lang.t(this, "لا يعمل على هذا التلفزيون", "Cannot Run on This TV"), reason);
        } else if (!on) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "متوقّف الآن — اضغط OK لتشغيل عزل الموسيقى محليًا",
                    "Currently off — press OK to start on-device music filtering"));
            badge.setStatus(TvOsUi.STATE_IDLE, Lang.t(this, "متوقّف", "Off"));
            statusCard.setData(TvOsUi.STATE_IDLE, Lang.t(this, "متوقّف · صوت عادي", "Off · Normal TV Sound"),
                    Lang.t(this, "الفلتر مغلق حاليًا. اضغط OK على الزر بالأعلى للتشغيل.",
                            "Filter is turned off. Press OK on the switch above to turn it on."));
        } else if (healthy && aside) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — متوقّف مؤقتًا لأن التطبيق الحالي محمي (DRM)",
                    "Enabled — paused safely on DRM-protected app"));
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "متوقّف مؤقتًا (DRM)", "Paused (DRM)"));
            statusCard.setData(TvOsUi.STATE_WARN, Lang.t(this, "تطبيق محمي (سياسة التطبيق)", "Capture Restricted by App"),
                    Lang.t(this, "بعض تطبيقات البث تمنع التقاط الصوت حسب سياستها؛ يعود الفلتر تلقائيًا عند فتح التطبيقات المدعومة.",
                            "Some streaming apps restrict audio capture by policy; filtering resumes automatically on supported apps."));
        } else if (healthy) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "متصل ويعمل الآن محليًا — اضغط OK للإيقاف",
                    "Connected & removing music live — press OK to turn off"));
            badge.setStatus(TvOsUi.STATE_ACTIVE, Lang.t(this, "متصل · يعمل", "Connected"));
            statusCard.setData(TvOsUi.STATE_ACTIVE, Lang.t(this, "يزيل الموسيقى الآن", "Removing Music Live"),
                    missingRecAudio
                            ? Lang.t(this, "تنبيه: صلاحية RECORD_AUDIO غير ممنوحة — اضغط إعادة الربط لضمان استمرار العمل بالخلفية.",
                                     "Note: RECORD_AUDIO not granted — press Reconnect so audio keeps filtering in background.")
                            : Lang.t(this, "عزل فوري محلي داخل ذاكرة التلفزيون (0 بايت للسحابة).",
                                     "Real-time on-device vocal isolation in TV RAM (0 bytes to cloud)."));
        } else if (cantReach) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "لا يعمل بعد — التصحيح مغلق في إعدادات التلفزيون",
                    "Not working yet — TV Debugging is turned OFF"));
            badge.setStatus(TvOsUi.STATE_DANGER, Lang.t(this, "يحتاج تفعيل", "Setup Needed"));
            statusCard.setData(TvOsUi.STATE_DANGER, Lang.t(this, "غير متصل — التصحيح مغلق", "Not Working · Debugging OFF"),
                    Lang.t(this, "يحتاج تفعيل «تصحيح USB» (أو التصحيح اللاسلكي) في إعدادات التلفزيون ليتمكن من كتم الموسيقى.",
                            "Needs USB Debugging (or Wireless Debugging) ON in TV Settings so it can mute background music."));
        } else if (stuckPopup) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "لا يعمل — نافذة السماح عالقة في نظام التلفزيون",
                    "Not working — TV Allow Debugging popup is stuck"));
            badge.setStatus(TvOsUi.STATE_DANGER, Lang.t(this, "النافذة عالقة", "Popup Stuck"));
            statusCard.setData(TvOsUi.STATE_DANGER, Lang.t(this, "نافذة السماح عالقة", "Allow Popup Stuck"),
                    Lang.t(this, "أطفئ «تصحيح USB» ثم أعد تشغيله في إعدادات التلفزيون ثم اضغط «إعادة الربط».",
                            "Turn USB Debugging OFF then ON in TV Settings, then press Reconnect above."));
        } else if (refusedCap || hardErr) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "لا يعمل — يحتاج صلاحية التقاط الصوت أو إعادة الربط",
                    "Not working — missing audio permission or helper failed"));
            badge.setStatus(TvOsUi.STATE_DANGER, Lang.t(this, "يحتاج صلاحية", "Permission Needed"));
            statusCard.setData(TvOsUi.STATE_DANGER,
                    refusedCap ? Lang.t(this, "صلاحية التقاط الصوت مرفوضة", "Audio Capture Refused")
                               : Lang.t(this, "تعذّر تشغيل الفلتر", "Not Working"),
                    Lang.localizeStatus(this, raw, active));
        } else if (waitPopup) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "بانتظار موافقتك على نافذة التلفزيون (السماح دائمًا)",
                    "Waiting for you to approve the TV Allow popup"));
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "وافق على النافذة", "Approve Popup"));
            statusCard.setData(TvOsUi.STATE_WARN, Lang.t(this, "يحتاج موافقة التلفزيون", "Waiting for Permission"),
                    Lang.localizeStatus(this, raw, active));
        } else if (ethWifiOff) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "تنبيه: فعّل Wi-Fi على التلفزيون للتصحيح اللاسلكي",
                    "Notice: turn Wi-Fi ON so Wireless Debugging stays active"));
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "فعّل Wi-Fi", "Turn Wi-Fi ON"));
            statusCard.setData(TvOsUi.STATE_WARN, Lang.t(this, "Wi-Fi مغلق مع كابل الشبكة", "Ethernet with Wi-Fi OFF"),
                    Lang.t(this, "Android TV 14 يوقف التصحيح اللاسلكي إذا كان Wi-Fi مغلقًا — فعّل Wi-Fi في إعدادات الشبكة.",
                            "Android TV 14 disables Wireless Debugging when Wi-Fi is OFF — turn Wi-Fi ON in Network Settings."));
        } else if (active) {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — جاري ربط مساعد كتم الموسيقى المحلي…",
                    "Enabled — connecting local music-muting helper…"));
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "جاري الربط…", "Connecting…"));
            statusCard.setData(TvOsUi.STATE_WARN, Lang.t(this, "جاري ربط مساعد الصوت", "Linking Audio Helper"),
                    Lang.localizeStatus(this, raw, true));
        } else {
            masterToggle.setSubtitleText(Lang.t(this,
                    "مفعّل — جاري التحقق من الصلاحيات والتشغيل…",
                    "Enabled — verifying permissions & starting…"));
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "جاري التشغيل…", "Starting…"));
            statusCard.setData(TvOsUi.STATE_WARN, Lang.localizeStatus(this, raw, false),
                    Lang.t(this, "يتحقق من اتصال التلفزيون وصلاحيات PROJECT_MEDIA و RECORD_AUDIO…",
                            "Checking TV link and PROJECT_MEDIA + RECORD_AUDIO permissions…"));
        }

        if (hwBlocked) {
            setupCard.setData(TvOsUi.STATE_DANGER,
                    sc.isSlowBlocked()
                            ? Lang.t(this, "معالج التلفزيون بطيء", "TV Processor Too Slow")
                            : Lang.t(this, "التلفزيون غير متوافق", "TV Not Compatible"),
                    Lang.t(this, "افتح «الأدوات ← فحص التلفزيون» للتفاصيل",
                            "Open Tools → Hardware Self-Check for details"));
        } else if (healthy || Keeper.adbReady) {
            setupCard.setData(missingRecAudio ? TvOsUi.STATE_WARN : TvOsUi.STATE_ACTIVE,
                    missingRecAudio
                            ? Lang.t(this, "تحتاج صلاحية RECORD_AUDIO", "Needs RECORD_AUDIO Permission")
                            : Lang.t(this, "كل الصلاحيات جاهزة", "All Permissions Granted"),
                    missingRecAudio
                            ? Lang.t(this, "اضغط «إعادة الربط» بالأعلى لمنح صلاحية العمل بالخلفية (لا يفتح الميكروفون أبدًا).",
                                     "Press Reconnect above to grant background capture permission (never opens mic).")
                            : Lang.t(this, "PROJECT_MEDIA + RECORD_AUDIO + ربط التلفزيون جاهزة · يعود تلقائيًا بعد إعادة التشغيل.",
                                     "PROJECT_MEDIA + RECORD_AUDIO + TV link OK · auto-resumes after TV reboot."));
        } else if (stuckPopup) {
            setupCard.setData(TvOsUi.STATE_DANGER,
                    Lang.t(this, "نافذة السماح عالقة", "Debugging Popup Stuck"),
                    Lang.t(this, "أطفئ تصحيح USB ثم أعد تشغيله في الإعدادات واضغط إعادة الربط بالأعلى",
                            "Toggle USB Debugging OFF → ON in Settings, then press Reconnect above"));
        } else if (waitPopup) {
            setupCard.setData(TvOsUi.STATE_WARN,
                    Lang.t(this, "صلاحية التصحيح مطلوبة", "Debugging Permission Needed"),
                    Lang.t(this, "اختر «السماح دائمًا» ثم اضغط موافق على رسالة التلفزيون",
                            "Tick \"Always allow\" then press OK on the TV popup"));
        } else if (ethWifiOff) {
            setupCard.setData(TvOsUi.STATE_WARN,
                    Lang.t(this, "فعّل Wi-Fi للتصحيح اللاسلكي", "Leave Wi-Fi ON"),
                    Lang.t(this, "Android TV 14 يوقف التصحيح اللاسلكي إذا كان Wi-Fi مغلقًا",
                            "Android TV 14 needs Wi-Fi ON for Wireless Debugging"));
        } else if (cantReach) {
            setupCard.setData(TvOsUi.STATE_DANGER,
                    Lang.t(this, "التصحيح مغلق — يحتاج تجهيزًا", "Debugging OFF — Setup Needed"),
                    Lang.t(this, "اضغط «افتح دليل التفعيل السهل» بالأعلى أو افتح نافذة «التجهيز».",
                            "Press \"Open Easy Step-by-Step Set Up\" above or open the Set Up tab."));
        } else if (refusedCap || hardErr) {
            setupCard.setData(TvOsUi.STATE_DANGER,
                    Lang.t(this, "صلاحية التقاط الصوت مفقودة", "Audio Permission Missing"),
                    Lang.t(this, "يحتاج PROJECT_MEDIA و RECORD_AUDIO — اضغط «إعادة الربط» بالأعلى.",
                            "Needs PROJECT_MEDIA & RECORD_AUDIO — press Reconnect above."));
        } else {
            setupCard.setData(TvOsUi.STATE_IDLE,
                    Lang.t(this, "جاهز للفحص عند التشغيل", "Ready to Check"),
                    Lang.t(this, "شغّل الفلتر بالأعلى أو افتح نافذة «التجهيز» لأول مرة.",
                            "Turn on the switch above, or open Set Up for first-time setup."));
        }

        if (reconnectTile != null) {
            if (hwBlocked) {
                reconnectTile.setBadgeText(Lang.t(this, "مطلوب فحص", "Check Details"));
                reconnectTile.title.setText(Lang.t(this, "عرض سبب عدم التوافق", "View Compatibility Report"));
                reconnectTile.setSubtitleText(Lang.t(this, "افتح فحص التلفزيون لمعرفة السبب الدقيق",
                        "Open Hardware Self-Check to see the exact failed requirement"));
            } else if (needsSetupAction) {
                reconnectTile.setBadgeText(Lang.t(this, "خطوة مطلوبة", "Action Required"));
                reconnectTile.title.setText(Lang.t(this, "افتح دليل التفعيل السهل (خطوة بخطوة)", "Open Easy Step-by-Step Set Up"));
                reconnectTile.setSubtitleText(Lang.t(this, "لتفعيل تصحيح USB أو الاقتران اللاسلكي لمرة واحدة",
                        "Turn on USB Debugging or Wireless QR Pairing in 3 simple steps"));
            } else {
                reconnectTile.setBadgeText(Lang.t(this, "إجراء سريع", "Quick Action"));
                reconnectTile.title.setText(Lang.t(this, "إصلاح أو إعادة ربط الفلتر", "Reconnect & Verify Permissions"));
                reconnectTile.setSubtitleText(Lang.t(this, "يعيد تشغيل مساعد الصوت المحلي ويتحقق من كل الصلاحيات المطلوبة",
                        "Restarts the local audio helper and checks all required permissions"));
            }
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

        // Window 2 (Tools) live memory & AI engine telemetry (only read /proc/meminfo when Tools tab is visible)
        if (memoryCard != null && activeTab == TAB_TOOLS) {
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
            } else if (!sc.nativeCrashStage.isEmpty()) {
                String diag = "stage=" + sc.nativeCrashStage + " · " + CrashLog.deviceTag();
                engineCard.setData(TvOsUi.STATE_DANGER,
                        Lang.t(this, "توقّف الفحص الأصلي بأمان", "Native Check Halted Safely"),
                        diag);
                selfCheckTile.setSubtitleText(diag);
            } else {
                engineCard.setData(TvOsUi.STATE_IDLE,
                        "clean_v5_75k",
                        Lang.t(this, "سيُفحص تلقائيًا خلال 5 ثوانٍ", "Auto-calibrates in ~5 s"));
                selfCheckTile.setSubtitleText(Lang.t(this, "اختبار صامت لسرعة معالج التلفزيون",
                        "5 s silent CPU & audio compatibility test"));
            }
        }
        if (healthy) CrashLog.markHealthy(this);
        ErrorCode.Report activeErr = ErrorCode.detect(this);
        if (reportTile != null) {
            if (activeErr != null) {
                reportTile.setBadgeText(activeErr.code);
                reportTile.setVisibility(View.VISIBLE);
            } else {
                if (reportTile.hasFocus() && masterToggle != null) masterToggle.requestFocus();
                reportTile.setVisibility(View.GONE);
            }
        }
        String lastReport = CrashLog.lastReport(this);
        if (!lastReport.isEmpty() && !healthy && !hwBlocked && !cantReach && !stuckPopup && !waitPopup && !ethWifiOff && !refusedCap && !hardErr && setupCard != null) {
            setupCard.setData(TvOsUi.STATE_WARN,
                    Lang.t(this, "تقرير خطأ سابق (محلي فقط)", "Previous Local Error Report"),
                    lastReport);
        }

        if (langWheel != null) langWheel.refreshLabels(this);

        // Zero-polling idle: only schedule a slow tick while actively connecting or viewing live Tools RAM.
        ui.removeCallbacks(refresh);
        if (resumed) {
            boolean transitioning = on && !healthy && !hwBlocked && !cantReach && !stuckPopup && !refusedCap && !hardErr;
            if (transitioning) {
                ui.postDelayed(refresh, 1000);
            } else if (activeTab == TAB_TOOLS) {
                ui.postDelayed(refresh, 2500);
            }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        Keeper.setUiForeground(true);
        Keeper.setUiListener(onStateChanged);
        if (Keeper.isOn(this) || Keeper.isLowRamGuardEnabled(this)) {
            KeeperJob.schedule(this);
        }
        // Featherweight launch: zero ONNX loading and zero :bench process until user starts filter or runs Self-Check.
        if (Keeper.isOn(this) || FilterService.active || Keeper.adbReady || Keeper.isAdbAuthorized(this)) {
            Keeper.ensure(this, false, () -> postShow(false));
        }
        show(false);
    }

    @Override protected void onPause() {
        resumed = false;
        Keeper.clearUiListener(onStateChanged);
        Keeper.setUiForeground(false);
        ui.removeCallbacks(refresh);
        super.onPause();
    }

    @Override protected void onDestroy() {
        dismissActiveDialog();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
