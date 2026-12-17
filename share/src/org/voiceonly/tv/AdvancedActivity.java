package org.voiceonly.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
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
 * Hardware Check, Manual SHA-256 Updates, Low-RAM Guard, Licenses & Safe Uninstall screen for Voice Only.
 * Focused strictly on audio filter reliability, transparency, zero background pings, and clean removal.
 */
public class AdvancedActivity extends Activity {
    private TvOsUi.MetricCard memoryCard;
    private TvOsUi.SettingRow selfCheckRow;
    private TvOsUi.SettingRow updateRow;
    private TvOsUi.SettingRow lowRamRow;
    private TvOsUi.SettingRow creditsRow;
    private TvOsUi.SettingRow uninstallRow;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean firstRender = true;
    private boolean uninstalling;
    private boolean updating;
    private Updater.Release readyRelease;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { show(false); ui.postDelayed(this, 1000); }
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
        int padH = TvOsUi.dp(this, 44), padV = TvOsUi.dp(this, 18);
        wrap.setPadding(padH, padV, padH, padV);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(dir);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        wrap.addView(col, new FrameLayout.LayoutParams(
                TvOsUi.dp(this, 760), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        // ---- Header ----
        TextView title = new TextView(this);
        title.setText(Lang.t(this, "الإعدادات، التراخيص والحذف الآمن", "Settings, Licenses & Safe Uninstall"));
        title.setTextSize(23);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(TvOsUi.TEXT_PRIMARY);
        title.setTextDirection(TvOsUi.textDir(this));
        col.addView(title);

        TextView about = new TextView(this);
        about.setText(Lang.t(this,
                "خيارات استقرار الفلتر على التلفزيونات ذات الذاكرة المحدودة، التراخيص المفتوحة، والحذف النظيف",
                "Low-RAM stability option for 1.5–2 GB TVs, open-source licenses, privacy info, and clean uninstall"));
        about.setTextSize(13);
        about.setTextColor(TvOsUi.TEXT_SECONDARY);
        about.setTextDirection(TvOsUi.textDir(this));
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(-1, -2);
        aLp.bottomMargin = TvOsUi.dp(this, 12);
        col.addView(about, aLp);

        // ---- RAM Card ----
        memoryCard = new TvOsUi.MetricCard(this, Lang.t(this, "ذاكرة التلفزيون الحرة (RAM)", "Available TV Memory (RAM)"));
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(-1, -2);
        mLp.bottomMargin = TvOsUi.dp(this, 10);
        col.addView(memoryCard, mLp);

        int gap = TvOsUi.dp(this, 8);

        selfCheckRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "فحص التلفزيون وتجربة الفلتر (5 ثوانٍ)", "TV Hardware Self-Check & 5 s Sound Test"),
                "", false, false);
        selfCheckRow.setOnClickListener(v -> startActivity(new Intent(this, SelfCheckActivity.class)));
        col.addView(selfCheckRow, rowLp(gap));

        updateRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "التحقق من التحديثات (يدوي · SHA-256)", "Check for Updates (Manual · SHA-256)"),
                Lang.t(this, "الإصدار الحالي v" + Updater.currentVersionName(this) + " — لا يوجد أي اتصال خلفي؛ يتحقق فقط عند الضغط",
                        "Current version v" + Updater.currentVersionName(this) + " — zero background pings; checks only when pressed"),
                false, false);
        updateRow.setOnClickListener(v -> onUpdateClicked());
        col.addView(updateRow, rowLp(gap));

        lowRamRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "حماية الذاكرة المنخفضة (اختياري)", "Low-RAM Guard (Optional)"),
                "", true, false);
        lowRamRow.setOnClickListener(v -> {
            Keeper.setLowRamGuardEnabled(this, !Keeper.isLowRamGuardEnabled(this));
            Keeper.ensure(this, false, () -> ui.post(() -> show(false)));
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
        col.addView(uninstallRow, rowLp(0));

        scroll.addView(wrap);
        outer.addView(scroll);
        setContentView(outer);

        show(false);
        selfCheckRow.requestFocus();
    }

    private void onUpdateClicked() {
        if (updating) return;
        if (readyRelease != null && UpdateFileProvider.apkFile(this).isFile()) {
            launchInstaller();
            return;
        }
        updating = true;
        updateRow.setSubtitleText(Lang.t(this, "جاري التحقق من وجود إصدار جديد…", "Checking for updates…"));
        Updater.check(this, new Updater.CheckCallback() {
            @Override public void onUpToDate(String currentName) {
                ui.post(() -> {
                    updating = false;
                    updateRow.setSubtitleText(Lang.t(AdvancedActivity.this,
                            "✓ لديك أحدث إصدار بالفعل (v" + currentName + ")",
                            "✓ You are on the latest version (v" + currentName + ")"));
                });
            }

            @Override public void onUpdateAvailable(Updater.Release rel) {
                ui.post(() -> {
                    updating = false;
                    updateRow.setSubtitleText(Lang.t(AdvancedActivity.this,
                            "يتوفر إصدار جديد v" + rel.versionName + " — اضغط للتنزيل والتثبيت",
                            "Update available: v" + rel.versionName + " — press OK to download & install"));
                    showUpdateDialog(rel);
                });
            }

            @Override public void onError(String message) {
                ui.post(() -> {
                    updating = false;
                    updateRow.setSubtitleText(message);
                });
            }
        });
    }

    private void showUpdateDialog(Updater.Release rel) {
        String notes = Lang.isArabic(this) ? rel.notesAr : rel.notesEn;
        new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "تحديث متاح — الإصدار v" + rel.versionName, "Update Available — v" + rel.versionName))
                .setMessage((notes != null && !notes.isEmpty() ? notes + "\n\n" : "")
                        + Lang.t(this,
                        "سيتم التحقق الصارم من بصمة SHA-256 قبل فتح مثبّت أندرويد (تُحفظ كل إعداداتك وموافقة التلفزيون).",
                        "SHA-256 checksum is strictly verified before opening Android's installer (your settings & TV approval stay intact)."))
                .setPositiveButton(Lang.t(this, "تنزيل وتثبيت", "Download & Install"), (d, w) -> startDownload(rel))
                .setNegativeButton(Lang.t(this, "لاحقًا", "Later"), null)
                .show();
    }

    private void startDownload(Updater.Release rel) {
        updating = true;
        readyRelease = null;
        updateRow.setSubtitleText(Lang.t(this, "جاري التنزيل (0%)…", "Downloading update (0%)…"));
        Updater.downloadAndVerify(this, rel, new Updater.DownloadCallback() {
            @Override public void onProgress(int percent, long got, long total) {
                ui.post(() -> {
                    if (percent >= 0) {
                        updateRow.setSubtitleText(Lang.t(AdvancedActivity.this,
                                "جاري التنزيل والتحقق (" + percent + "%)…",
                                "Downloading & verifying (" + percent + "%)…"));
                    } else {
                        updateRow.setSubtitleText(String.format(Locale.US,
                                Lang.t(AdvancedActivity.this, "جاري التنزيل (%.1f MB)…", "Downloading (%.1f MB)…"),
                                got / (1024.0 * 1024.0)));
                    }
                });
            }

            @Override public void onVerified(File apkFile) {
                ui.post(() -> {
                    updating = false;
                    readyRelease = rel;
                    launchInstaller();
                });
            }

            @Override public void onError(String message) {
                ui.post(() -> {
                    updating = false;
                    readyRelease = null;
                    updateRow.setSubtitleText(message);
                });
            }
        });
    }

    private void launchInstaller() {
        if (Updater.installVerifiedApk(this)) {
            updateRow.setSubtitleText(Lang.t(this,
                    "✓ تم التحقق من SHA-256 — اختر «تحديث / Update» في نافذة أندرويد",
                    "✓ SHA-256 verified — choose Update in Android's installer dialog"));
        } else {
            updateRow.setSubtitleText(Lang.t(this,
                    "فعّل «السماح من هذا المصدر» لتطبيق فلتر الموسيقى ثم ارجع واضغط هنا للتثبيت",
                    "Enable \"Allow from this source\" for Voice Only, press Back, then click here to install"));
        }
    }

    private void confirmCleanUninstall() {
        if (uninstalling) return;
        new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "حذف التطبيق بأمان؟", "Uninstall Safely?"))
                .setMessage(Lang.t(this,
                        "سيتم قبل الحذف:\n"
                        + "• إيقاف الفلتر وإرجاع صوت التلفزيون طبيعيًا فورًا\n"
                        + "• إيقاف وحذف مساعد الصوت المحلي والملفات المؤقتة\n\n"
                        + "هل تريد المتابعة؟",
                        "Before uninstalling, Voice Only will:\n"
                        + "• Stop filtering and restore normal TV sound immediately\n"
                        + "• Stop the local audio helper and remove temporary files\n\n"
                        + "Continue to uninstall?"))
                .setPositiveButton(Lang.t(this, "نعم، إيقاف وحذف", "Clean Up & Uninstall"), (d, w) -> runCleanUninstall())
                .setNegativeButton(Lang.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void runCleanUninstall() {
        if (uninstalling) return;
        uninstalling = true;
        uninstallRow.setSubtitleText(Lang.t(this,
                "جاري إيقاف الفلتر وتنظيف الملفات المؤقتة…",
                "Stopping filter and cleaning temporary files…"));
        Keeper.prepareCleanUninstall(this, () -> ui.post(() -> {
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
        int memColor = m[0] >= 250 ? TvOsUi.APPLE_GREEN : m[0] >= 120 ? TvOsUi.APPLE_AMBER : TvOsUi.APPLE_RED;
        String totStr = tot > 0 ? " / " + tot + " MB" : "";
        memoryCard.setData(memColor,
                Lang.t(this, m[0] + " MB متاحة" + totStr, m[0] + " MB usable" + totStr),
                Lang.t(this, "حرة " + m[1] + " MB · المبدّلة " + m[3] + " MB",
                        "Free " + m[1] + " MB · Swap " + m[3] + " MB"));

        SelfCheck.Result sc = SelfCheck.loadCached(this);
        if (!sc.completed) {
            selfCheckRow.setSubtitleText(Lang.t(this,
                    "تحقق من API ≥ 29 و DynamicsProcessing وسرعة المعالج (5 ثوانٍ) وجرّب المقطع الصوتي",
                    "Check API >= 29, DynamicsProcessing HAL, 5 s CPU benchmark & play built-in audio demo"));
        } else if (SelfCheck.MODE_K1.equals(sc.mode)) {
            selfCheckRow.setSubtitleText(String.format(Locale.US,
                    Lang.t(this, "✓ متوافق — وضع منخفض التأخير K=1 (%.1f ms) · اضغط لتجربة المقطع (5 ثوانٍ)",
                            "✓ Compatible — Low-Latency K=1 (%.1f ms p95) · press OK for 5 s audio demo"),
                    sc.k1P95Ms));
        } else if (SelfCheck.MODE_K4.equals(sc.mode)) {
            selfCheckRow.setSubtitleText(String.format(Locale.US,
                    Lang.t(this, "✓ متوافق — الوضع الخفيف K=4 (%.1f ms/خطوة) · اضغط لتجربة المقطع (5 ثوانٍ)",
                            "✓ Compatible — Lite Mode K=4 (%.1f ms/step) · press OK for 5 s audio demo"),
                    sc.k4P95Ms));
        } else {
            selfCheckRow.setSubtitleText(Lang.t(this,
                    "⚠ غير متوافق أو المعالج أبطأ من العزل الفوري — اضغط لعرض التقرير التفصيلي",
                    "⚠ Incompatible or TV CPU too slow for real-time filtering — press OK for details"));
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
        ui.post(refresh);
    }

    @Override protected void onPause() {
        ui.removeCallbacks(refresh);
        super.onPause();
    }
}
