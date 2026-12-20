package org.voiceonly.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/**
 * Hardware Check, Manual SHA-256 Updates, Low-RAM Guard, Licenses & Safe Uninstall screen
 * (Espresso & Forged Gold 3-plane layout).
 */
public class AdvancedActivity extends Activity {
    private static final String PREF_VOICEONLY = "voiceonly";
    private static final String KEY_VERIFIED_VC = "verified_apk_vc";
    private static final String KEY_VERIFIED_SHA = "verified_apk_sha";

    private TvOsUi.MetricCard memoryCard;
    private TvOsUi.SettingRow selfCheckRow;
    private TvOsUi.SettingRow updateRow;
    private TvOsUi.SettingRow lowRamRow;
    private TvOsUi.SettingRow creditsRow;
    private TvOsUi.SettingRow uninstallRow;
    private AlertDialog activeDialog;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean firstRender = true;
    private boolean resumed;
    private boolean uninstalling;
    private boolean updating;
    private Updater.Release readyRelease;
    private final Runnable onStateChanged = () -> ui.post(() -> {
        if (resumed && !isFinishing() && !isDestroyed()) show(false);
    });
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (!resumed || isFinishing() || isDestroyed()) return;
            show(false);
            if (resumed) ui.postDelayed(this, 3000);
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
        int padH = TvOsUi.dp(this, 24), padV = TvOsUi.dp(this, 16);
        wrap.setPadding(padH, padV, padH, padV);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(dir);
        col.setGravity(Gravity.START);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        wrap.addView(col, new FrameLayout.LayoutParams(
                colW, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        // ---- Plane 2: Editorial Header ----
        col.addView(TvOsUi.eyebrow(this,
                Lang.t(this, "الفحص · التحديثات · الخصوصية · الحذف الآمن", "Diagnostics · Updates · Privacy"),
                true));
        col.addView(TvOsUi.editorialTitle(this,
                Lang.t(this, "الإعدادات، التراخيص والحذف الآمن", "Settings, Licenses & Safe Uninstall"), 25));

        TextView about = new TextView(this);
        about.setText(Lang.t(this,
                "فحص توافق التلفزيون، التحديثات اليدوية، خيار استقرار الذاكرة المحدودة، التراخيص المفتوحة، والحذف النظيف",
                "Silent hardware check, manual SHA-256 updates, low-RAM stability, open-source licenses & clean uninstall"));
        about.setTextSize(12.5f);
        about.setTextColor(TvOsUi.TEXT_SECONDARY);
        about.setTextDirection(TvOsUi.textDir(this));
        about.setGravity(Gravity.START);
        col.addView(about, new LinearLayout.LayoutParams(-1, -2));

        col.addView(TvOsUi.hairlineRule(this, 8));

        // ---- Clickable Action Dock AT THE TOP (above non-clickable RAM telemetry card) ----
        int gap = TvOsUi.dp(this, 7);

        selfCheckRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "فحص توافق وسرعة التلفزيون", "TV Hardware Self-Check"),
                "", false, false);
        selfCheckRow.setOnClickListener(v -> startActivity(new Intent(this, SelfCheckActivity.class)));
        col.addView(selfCheckRow, rowLp(gap));

        updateRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "التحقق من التحديثات (يدوي · SHA-256)", "Check for Updates (Manual · SHA-256)"),
                Lang.fmt(this, "الإصدار الحالي v%s — لا يوجد أي اتصال خلفي؛ يتحقق فقط عند الضغط",
                        "Current version v%s — zero background pings; checks only when pressed",
                        Updater.currentVersionName(this)),
                false, false);
        updateRow.setOnClickListener(v -> onUpdateClicked());
        col.addView(updateRow, rowLp(gap));

        lowRamRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "حماية الذاكرة المنخفضة (اختياري)", "Low-RAM Guard (Optional)"),
                "", true, false);
        lowRamRow.setOnClickListener(v -> {
            boolean next = !Keeper.isLowRamGuardEnabled(this);
            Keeper.setLowRamGuardEnabled(this, next);
            if (next) KeeperJob.schedule(this);
            Keeper.ensure(this, next, () -> ui.post(() -> {
                if (!resumed || isFinishing() || isDestroyed()) return;
                show(false);
            }));
            show(true);
        });
        col.addView(lowRamRow, rowLp(gap));

        creditsRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "الخصوصية والتراخيص مفتوحة المصدر", "Privacy & Open-Source Licenses"),
                Lang.t(this, "سياسة الخصوصية المحلية، رخصة MIT، ومصادر بيانات نموذج الذكاء الاصطناعي",
                        "On-device privacy guarantee, MIT license, and AI model dataset attributions"),
                false, false);
        creditsRow.setOnClickListener(v -> startActivity(new Intent(this, CreditsActivity.class)));
        col.addView(creditsRow, rowLp(gap));

        uninstallRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "حذف التطبيق بأمان", "Uninstall Safely"),
                Lang.t(this, "يوقف الفلتر ومساعد الصوت المحلي ويحذف الملفات المؤقتة قبل فتح نافذة الحذف",
                        "Stops the audio filter & local helper, removes temporary files, then opens Android uninstall"),
                false, false);
        uninstallRow.setOnClickListener(v -> confirmCleanUninstall());
        col.addView(uninstallRow, rowLp(TvOsUi.dp(this, 10)));

        // ---- Non-Clickable Live RAM Card BELOW all clickables ----
        memoryCard = new TvOsUi.MetricCard(this, Lang.t(this, "ذاكرة التلفزيون الحرة (RAM)", "Available TV Memory (RAM)"));
        col.addView(memoryCard, rowLp(0));

        scroll.addView(wrap);
        setContentView(TvOsUi.stageRoot(this, scroll));

        show(false);
        selfCheckRow.requestFocus();
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) { }
            activeDialog = null;
        }
    }

    private void clearVerifiedApkMeta() {
        getApplicationContext().getSharedPreferences(PREF_VOICEONLY, MODE_PRIVATE).edit()
                .remove(KEY_VERIFIED_VC)
                .remove(KEY_VERIFIED_SHA)
                .apply();
    }

    private void onUpdateClicked() {
        if (updating) return;
        File cachedApk = UpdateFileProvider.apkFile(this);
        if (readyRelease != null && cachedApk.isFile()) {
            launchInstaller(cachedApk);
            return;
        }
        SharedPreferences sp = getSharedPreferences(PREF_VOICEONLY, MODE_PRIVATE);
        long savedVc = sp.getLong(KEY_VERIFIED_VC, 0L);
        String savedSha = sp.getString(KEY_VERIFIED_SHA, "");
        long curVc = Updater.currentVersionCode(this);
        if (cachedApk.isFile() && savedVc > curVc && savedSha != null && savedSha.length() == 64) {
            updating = true;
            updateRow.setSubtitleText(Lang.t(this,
                    "جاري التحقق من التحديث المحفوظ…",
                    "Verifying downloaded update…"));
            new Thread(() -> {
                boolean ok = false;
                try {
                    ok = Updater.verifySha256(cachedApk, savedSha);
                } catch (Throwable ignored) { }
                final boolean verified = ok;
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    updating = false;
                    if (verified) {
                        launchInstaller(cachedApk);
                    } else {
                        cachedApk.delete();
                        clearVerifiedApkMeta();
                        startUpdateCheck();
                    }
                });
            }, "updater-reverify").start();
            return;
        }
        if (savedVc > 0 && savedVc <= curVc) {
            cachedApk.delete();
            clearVerifiedApkMeta();
        }
        startUpdateCheck();
    }

    private void startUpdateCheck() {
        updating = true;
        updateRow.setSubtitleText(Lang.t(this, "جاري التحقق من وجود إصدار جديد…", "Checking for updates…"));
        Updater.check(this, new Updater.CheckCallback() {
            @Override public void onUpToDate(String currentName) {
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    updating = false;
                    updateRow.setSubtitleText(Lang.fmt(AdvancedActivity.this,
                            "✓ لديك أحدث إصدار بالفعل (v%s)",
                            "✓ You are on the latest version (v%s)",
                            currentName));
                });
            }

            @Override public void onUpdateAvailable(Updater.Release rel) {
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    updating = false;
                    updateRow.setSubtitleText(Lang.fmt(AdvancedActivity.this,
                            "يتوفر إصدار جديد v%s — اضغط للتنزيل والتثبيت",
                            "Update available: v%s — press OK to download & install",
                            rel.versionName));
                    showUpdateDialog(rel);
                });
            }

            @Override public void onError(String message) {
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    updating = false;
                    updateRow.setSubtitleText(message);
                });
            }
        });
    }

    private void showUpdateDialog(Updater.Release rel) {
        if (isFinishing() || isDestroyed()) return;
        dismissActiveDialog();
        String notes = Lang.isArabic(this) ? rel.notesAr : rel.notesEn;
        activeDialog = TvOsUi.dialogBuilder(this)
                .setTitle(Lang.fmt(this, "تحديث متاح — الإصدار v%s", "Update Available — v%s", rel.versionName))
                .setMessage((notes != null && !notes.isEmpty() ? notes + "\n\n" : "")
                        + Lang.t(this,
                        "سيتم التحقق الصارم من بصمة SHA-256 قبل فتح مثبّت أندرويد (تُحفظ كل إعداداتك وموافقة التلفزيون).",
                        "SHA-256 checksum is strictly verified before opening Android's installer (your settings & TV approval stay intact)."))
                .setPositiveButton(Lang.t(this, "تنزيل وتثبيت", "Download & Install"), (d, w) -> startDownload(rel))
                .setNegativeButton(Lang.t(this, "لاحقًا", "Later"), null)
                .show();
        TvOsUi.applyDialogDirection(activeDialog, this);
    }

    private void startDownload(Updater.Release rel) {
        updating = true;
        readyRelease = null;
        clearVerifiedApkMeta();
        updateRow.setSubtitleText(Lang.t(this, "جاري التنزيل (0%)…", "Downloading update (0%)…"));
        Updater.downloadAndVerify(this, rel, new Updater.DownloadCallback() {
            @Override public void onProgress(int percent, long got, long total) {
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (percent >= 0) {
                        updateRow.setSubtitleText(Lang.fmt(AdvancedActivity.this,
                                "جاري التنزيل والتحقق (%d%%)…",
                                "Downloading & verifying (%d%%)…",
                                percent));
                    } else {
                        updateRow.setSubtitleText(String.format(Locale.US,
                                Lang.t(AdvancedActivity.this, "جاري التنزيل (%.1f MB)…", "Downloading (%.1f MB)…"),
                                got / (1024.0 * 1024.0)));
                    }
                });
            }

            @Override public void onVerified(File apkFile) {
                getApplicationContext().getSharedPreferences(PREF_VOICEONLY, MODE_PRIVATE).edit()
                        .putLong(KEY_VERIFIED_VC, rel.versionCode)
                        .putString(KEY_VERIFIED_SHA, rel.sha256)
                        .commit();
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    updating = false;
                    readyRelease = rel;
                    launchInstaller(apkFile);
                });
            }

            @Override public void onError(String message) {
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    updating = false;
                    readyRelease = null;
                    updateRow.setSubtitleText(message);
                });
            }
        });
    }

    private void launchInstaller(File apkFile) {
        Updater.InstallResult res = Updater.installVerifiedApkResult(this, apkFile);
        switch (res) {
            case LAUNCHED:
                updateRow.setSubtitleText(Lang.t(this,
                        "✓ تم التحقق من SHA-256 — اختر «تحديث / Update» في نافذة أندرويد",
                        "✓ SHA-256 verified — choose Update in Android's installer dialog"));
                break;
            case NEEDS_PERMISSION:
                updateRow.setSubtitleText(Lang.t(this,
                        "فعّل «السماح من هذا المصدر» لتطبيق فلتر الموسيقى ثم ارجع واضغط هنا للتثبيت",
                        "Enable \"Allow from this source\" for Music Filter, press Back, then click here to install"));
                break;
            case NO_HANDLER:
                updateRow.setSubtitleText(Lang.t(this,
                        "هذا التلفزيون لا يدعم تثبيت APK من داخل التطبيق — ثبّت التحديث عبر USB أو الكمبيوتر",
                        "This TV cannot launch an APK installer — please install the update via USB or ADB"));
                break;
            case NO_FILE:
            default:
                readyRelease = null;
                clearVerifiedApkMeta();
                updateRow.setSubtitleText(Lang.t(this,
                        "ملف التحديث غير موجود — اضغط OK مرة أخرى لإعادة التحقق والتنزيل",
                        "Update file is no longer cached — press OK again to check and download"));
                break;
        }
    }

    private void confirmCleanUninstall() {
        if (uninstalling || isFinishing() || isDestroyed()) return;
        dismissActiveDialog();
        activeDialog = TvOsUi.dialogBuilder(this)
                .setTitle(Lang.t(this, "حذف التطبيق بأمان؟", "Uninstall Safely?"))
                .setMessage(Lang.t(this,
                        "سيتم قبل الحذف:\n"
                        + "• إيقاف الفلتر وإرجاع صوت التلفزيون طبيعيًا فورًا\n"
                        + "• إيقاف وحذف مساعد الصوت المحلي والملفات المؤقتة\n\n"
                        + "هل تريد المتابعة؟",
                        "Before uninstalling, Music Filter will:\n"
                        + "• Stop filtering and restore normal TV sound immediately\n"
                        + "• Stop the local audio helper and remove temporary files\n\n"
                        + "Continue to uninstall?"))
                .setPositiveButton(Lang.t(this, "نعم، إيقاف وحذف", "Clean Up & Uninstall"), (d, w) -> runCleanUninstall())
                .setNegativeButton(Lang.t(this, "إلغاء", "Cancel"), null)
                .show();
        TvOsUi.applyDialogDirection(activeDialog, this);
    }

    private void runCleanUninstall() {
        if (uninstalling) return;
        uninstalling = true;
        uninstallRow.setSubtitleText(Lang.t(this,
                "جاري إيقاف الفلتر وتنظيف الملفات المؤقتة…",
                "Stopping filter and cleaning temporary files…"));
        Keeper.prepareCleanUninstall(this, () -> ui.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            uninstalling = false;
            try {
                Intent del = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + getPackageName()));
                del.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(del);
            } catch (Throwable t) {
                uninstallRow.setSubtitleText(Lang.t(this,
                        "تم التنظيف بنجاح — يمكنك الآن الحذف من إعدادات التلفزيون ← التطبيقات",
                        "Cleanup complete — now uninstall from TV Settings → Apps"));
            }
        }));
    }

    private void show(boolean animateSwitches) {
        boolean anim = animateSwitches && !firstRender;
        firstRender = false;

        long[] m = MainActivity.memory();
        long tot = Keeper.totalRamMb();
        int memColor = m[0] >= 250 ? TvOsUi.STATE_ACTIVE : m[0] >= 120 ? TvOsUi.STATE_WARN : TvOsUi.STATE_DANGER;
        String totStr = tot > 0 ? " / " + tot + " MB" : "";
        memoryCard.setData(memColor,
                Lang.fmt(this, "%d MB متاحة%s", "%d MB usable%s", m[0], totStr),
                Lang.fmt(this, "حرة %d MB · المبدّلة %d MB",
                        "Free %d MB · Swap %d MB", m[1], m[3]));

        SelfCheck.Result sc = SelfCheck.loadCached(this);
        if (!sc.completed && sc.nativeCrashStage.isEmpty()) {
            selfCheckRow.setSubtitleText(Lang.t(this,
                    "تحقق صامت من API ≥ 29 و DynamicsProcessing وسرعة المعالج (5 ثوانٍ)",
                    "Silent check of API >= 29, DynamicsProcessing HAL & 5 s CPU speed benchmark"));
        } else if (!sc.isCompatible()) {
            selfCheckRow.setSubtitleText(Lang.t(this,
                    "⚠ غير متوافق أو المعالج أبطأ من العزل الفوري — اضغط لعرض التقرير التفصيلي",
                    "⚠ Incompatible or TV CPU too slow for real-time filtering — press OK for details"));
        } else if (SelfCheck.MODE_K1.equals(sc.mode)) {
            selfCheckRow.setSubtitleText(String.format(Locale.US,
                    Lang.t(this, "✓ متوافق — وضع منخفض التأخير K=1 (%.1f ms) · اضغط لعرض التقرير الكامل",
                            "✓ Compatible — Low-Latency K=1 (%.1f ms p90) · press OK for full report"),
                    sc.k1P95Ms));
        } else {
            selfCheckRow.setSubtitleText(String.format(Locale.US,
                    Lang.t(this, "✓ متوافق — الوضع الخفيف K=4 (%.1f ms/خطوة) · اضغط لعرض التقرير الكامل",
                            "✓ Compatible — Lite Mode K=4 (%.1f ms/step) · press OK for full report"),
                    sc.k4P95Ms));
        }

        boolean guard = Keeper.isLowRamGuardEnabled(this);
        lowRamRow.setChecked(guard, anim);
        if (guard) {
            lowRamRow.setSubtitleText(Lang.t(this,
                    "مفعّل — يرسل أمر تفريغ ذاكرة الخلفية (am kill-all و trim-memory لـ gms/systemui) عند انخفاض RAM فقط",
                    "Enabled — trims idle cached apps (am kill-all + trim-memory on gms/systemui) only when free RAM drops low"));
        } else if (Keeper.isLowRamTv()) {
            lowRamRow.setSubtitleText(Lang.t(this,
                    "متوقّف — يُنصح بتفعيله لأن ذاكرة هذا التلفزيون ≤ 2.5 GB لمنع إغلاق الفلتر أثناء المشاهدة",
                    "Off — recommended on TVs with <= 2.5 GB RAM so Android does not close the filter during playback"));
        } else {
            lowRamRow.setSubtitleText(Lang.t(this,
                    "متوقّف — اختياري للتلفزيونات ذات الذاكرة المحدودة فقط (يُفرّغ التطبيقات الخاملة عند الحاجة)",
                    "Off — optional for low-RAM TVs only (gently trims idle cached apps when RAM gets low)"));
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
        Keeper.setUiListener(onStateChanged);
        ui.removeCallbacks(refresh);
        ui.post(refresh);
    }

    @Override protected void onPause() {
        resumed = false;
        Keeper.clearUiListener(onStateChanged);
        ui.removeCallbacks(refresh);
        super.onPause();
    }

    @Override protected void onDestroy() {
        dismissActiveDialog();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
