package org.voiceonly.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * 100% Silent Hardware Self-Check screen (Espresso & Forged Gold 3-plane layout).
 * Verifies real Android API >= 29, DynamicsProcessing HAL, and ~5 s silent ONNX CPU speed
 * (Low-Latency K=1, Lite K=4, or Fail-Safe Slow-TV Block), plus Stereo PCM soundbar guidance.
 */
public class SelfCheckActivity extends Activity {
    private TvOsUi.StatusBadge badge;
    private TvOsUi.MetricCard apiCard;
    private TvOsUi.MetricCard dpCard;
    private TvOsUi.MetricCard cpuCard;
    private TvOsUi.MetricCard pcmCard;
    private TvOsUi.SettingRow rerunRow;
    private TvOsUi.SettingRow reportRow;
    private android.app.AlertDialog activeDialog;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dir = TvOsUi.layoutDir(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout wrap = new FrameLayout(this);
        int colW = TvOsUi.contentWidthPx(this, 780, 24);
        int padH = TvOsUi.dp(this, 24);
        wrap.setPadding(padH, TvOsUi.dp(this, 16), padH, TvOsUi.dp(this, 16));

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
                Lang.t(this, "فحص عتاد صامت 100% · بدون أي صوت", "100% Silent Hardware Diagnostic"),
                true));
        titleCol.addView(TvOsUi.editorialTitle(this,
                Lang.t(this, "فحص توافق وسرعة التلفزيون", "TV Hardware Self-Check"), 25));

        TextView sub = new TextView(this);
        sub.setText(Lang.t(this,
                "يتحقق بصمت كامل من إصدار النظام الحقيقي، مكوّن الصوت، وسرعة المعالج خلال 5 ثوانٍ لاختيار الوضع الأنسب",
                "Silently verifies real Android version, DynamicsProcessing audio HAL & 5 s ONNX CPU speed"));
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

        col.addView(TvOsUi.hairlineRule(this, 8));

        // ---- Clickable Primary Hero Action AT THE TOP (above non-clickable diagnostic cards) ----
        rerunRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "إعادة الفحص الصامت لسرعة التلفزيون (5 ثوانٍ)", "Re-Run Silent Hardware Check (5 s)"),
                Lang.t(this,
                        "يقيس سرعة المعالج بصمت تام ويختار الوضع الأنسب (منخفض التأخير K=1 أو خفيف K=4)",
                        "Silently re-measures CPU speed to select Low-Latency (K=1), Lite (K=4), or fail-safe block"),
                false, true);
        rerunRow.setOnClickListener(v -> startCheck());
        col.addView(rerunRow, rowLp(TvOsUi.dp(this, 8)));

        reportRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "الإبلاغ عن خطأ / المساعدة", "Report Error / Get Help"),
                Lang.t(this, "امسح QR أو انسخ رمز الخطأ المختصر", "Scan QR or share short anonymous code"),
                false, false);
        reportRow.setVisibility(android.view.View.GONE);
        reportRow.setOnClickListener(v -> {
            ErrorCode.Report err = ErrorCode.detect(this);
            if (err == null) return;
            dismissActiveDialog();
            activeDialog = ErrorCode.showReportDialog(this, err, () -> render(SelfCheck.loadCached(this)));
        });
        col.addView(reportRow, rowLp(TvOsUi.dp(this, 10)));

        // ---- Non-Clickable Diagnostic Cards BELOW clickable action ----
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setLayoutDirection(dir);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(-1, -2);
        r1Lp.bottomMargin = TvOsUi.dp(this, 8);

        apiCard = new TvOsUi.MetricCard(this, Lang.t(this, "نظام Android الحقيقي", "Real Android API"));
        dpCard = new TvOsUi.MetricCard(this, Lang.t(this, "مكوّن كتم الموسيقى (HAL)", "Audio Dynamics HAL"));
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, -1, 1f);
        leftLp.setMarginEnd(TvOsUi.dp(this, 12));
        row1.addView(apiCard, leftLp);
        row1.addView(dpCard, new LinearLayout.LayoutParams(0, -1, 1f));
        col.addView(row1, r1Lp);

        cpuCard = new TvOsUi.MetricCard(this, Lang.t(this, "اختبار سرعة المعالج الصامت (5 ثوانٍ)", "5-Second Silent CPU Benchmark"));
        col.addView(cpuCard, rowLp(TvOsUi.dp(this, 8)));

        pcmCard = new TvOsUi.MetricCard(this, Lang.t(this, "تذكير للساوند بار (HDMI ARC / Optical)", "Soundbar Tip (HDMI ARC / Optical)"));
        pcmCard.setData(TvOsUi.STATE_IDLE,
                Lang.t(this, "اضبط إخراج الصوت الرقمي على Stereo PCM", "Set Digital Audio Output to Stereo PCM"),
                Lang.t(this,
                        "إذا كان تلفزيونك موصولًا بساوند بار: الإعدادات ← الصوت ← إخراج الصوت الرقمي ← PCM (صيغ Dolby/DTS تتجاوز الفلتر). تذكير ثابت فقط — لا يتيح نظام التلفزيون للتطبيق قراءة هذا الإعداد.",
                        "If using an external soundbar: TV Sound Settings → Digital Audio Output → PCM (Dolby/DTS bitstream bypasses filtering). Static tip only — Android TV doesn't report this setting to apps."));
        col.addView(pcmCard, rowLp(0));

        scroll.addView(wrap);
        setContentView(TvOsUi.stageRoot(this, scroll));

        SelfCheck.Result cached = SelfCheck.loadCached(this);
        render(cached);
        if ((!cached.completed && cached.nativeCrashStage.isEmpty()) || SelfCheck.isRunning()) {
            attachOrStartCheck();
        }
        rerunRow.requestFocus();
    }

    private void showCheckingState(String rowSub) {
        badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "جاري الفحص…", "Checking…"));
        cpuCard.setData(TvOsUi.STATE_WARN,
                Lang.t(this, "جاري اختبار معالج التلفزيون بصمت (5 ثوانٍ)…", "Silently benchmarking TV processor (~5 s)…"),
                Lang.t(this, "يقيس سرعة نموذج الذكاء الاصطناعي الحقيقي (XNNPACK)", "Measuring real ONNX model frame time (XNNPACK)"));
        rerunRow.setSubtitleText(rowSub);
    }

    private void resetRerunSubtitle() {
        rerunRow.setSubtitleText(Lang.t(this,
                "يقيس سرعة المعالج بصمت تام ويختار الوضع الأنسب (منخفض التأخير K=1 أو خفيف K=4)",
                "Silently re-measures CPU speed to select Low-Latency (K=1), Lite (K=4), or fail-safe block"));
    }

    private void attachOrStartCheck() {
        showCheckingState(Lang.t(this, "جاري الفحص الصامت الآن…", "Silent benchmark running…"));
        SelfCheck.attachOrRun(this, r -> ui.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            render(r);
            resetRerunSubtitle();
        }));
    }

    private void startCheck() {
        if (SelfCheck.isRunning()) {
            attachOrStartCheck();
            return;
        }
        if (FilterService.active) {
            final boolean resumeAfter = Keeper.isOn(this);
            final android.content.Context app = getApplicationContext();
            stopService(new Intent(this, FilterService.class));
            showCheckingState(Lang.t(this,
                    "تم إيقاف الفلتر مؤقتًا لقياس سرعة المعالج بدقة…",
                    "Paused audio filter briefly for an accurate CPU benchmark…"));
            ui.postDelayed(() -> {
                if (isFinishing() || isDestroyed()) {
                    if (resumeAfter && Keeper.isOn(app)) Keeper.ensure(app, false, null);
                    return;
                }
                runFreshBenchmark(resumeAfter);
            }, 350);
            return;
        }
        runFreshBenchmark(false);
    }

    private void runFreshBenchmark(boolean resumeAfter) {
        CrashLog.clear(this);
        showCheckingState(Lang.t(this, "جاري الفحص الصامت الآن…", "Silent benchmark running…"));
        SelfCheck.runAsync(this, r -> {
            if (resumeAfter && r.isCompatible()) {
                Keeper.ensure(getApplicationContext(), false, null);
            }
            ui.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                render(r);
                resetRerunSubtitle();
            });
        });
    }

    private void render(SelfCheck.Result r) {
        if (r.apiOk) {
            apiCard.setData(TvOsUi.STATE_ACTIVE,
                    "Android " + r.release + " (API " + r.sdkInt + ")",
                    Lang.t(this, "متوافق (يتطلب Android 10 / API 29 فأحدث)", "Compatible (requires Android 10 / API 29+)"));
        } else {
            apiCard.setData(TvOsUi.STATE_DANGER,
                    "API " + r.sdkInt + Lang.t(this, " (غير مدعوم)", " (Unsupported)"),
                    Lang.t(this, "النظام الحقيقي أقدم من Android 10 ولا يدعم التقاط الصوت",
                            "Real OS is older than Android 10 (API 29) and lacks audio capture"));
        }

        if (r.dynamicsOk) {
            dpCard.setData(TvOsUi.STATE_ACTIVE,
                    Lang.t(this, "متوفّر وجاهز", "Supported"),
                    "DynamicsProcessing AudioEffect HAL OK");
        } else {
            dpCard.setData(TvOsUi.STATE_DANGER,
                    Lang.t(this, "غير متوفّر على هذا التلفزيون", "Missing on This TV"),
                    Lang.t(this, "نظام الصوت في هذا التلفزيون يفتقد مكوّن DynamicsProcessing المطلوب لكتم الموسيقى",
                            "This TV's audio system is missing the required DynamicsProcessing component"));
        }

        renderReportRow();
        if (!r.nativeCrashStage.isEmpty()) {
            badge.setStatus(TvOsUi.STATE_DANGER, Lang.t(this, "توقّف الفحص بأمان", "Stopped Safely"));
            cpuCard.setData(TvOsUi.STATE_DANGER,
                    Lang.t(this, "تعذّر تشغيل محرك الذكاء الاصطناعي على هذا التلفزيون",
                            "AI engine stopped safely during hardware check"),
                    "stage=" + r.nativeCrashStage + " · " + CrashLog.deviceTag());
            return;
        }
        if (!r.completed) {
            badge.setStatus(TvOsUi.STATE_WARN, Lang.t(this, "لم يُفحص بعد", "Not Checked"));
            String prevErr = CrashLog.lastReport(this);
            cpuCard.setData(TvOsUi.STATE_IDLE,
                    Lang.t(this, "اضغط إعادة فحص لقياس سرعة المعالج", "Press Re-Run to benchmark CPU speed"),
                    prevErr.isEmpty() ? CrashLog.deviceTag() : prevErr);
            return;
        }

        String xnnLabel = r.xnnpack ? "XNNPACK" : (SelfCheck.isXnnpackDisabled(this) ? "CPU Safe" : "CPU");
        if (SelfCheck.MODE_K1.equals(r.mode)) {
            String detail = r.k4P95Ms > 0f
                    ? String.format(Locale.US, "K=1 p90: %.1f ms · K=4 p90: %.1f ms/step (%s)", r.k1P95Ms, r.k4P95Ms, xnnLabel)
                    : String.format(Locale.US, "K=1 p90: %.1f ms (%s)", r.k1P95Ms, xnnLabel);
            cpuCard.setData(TvOsUi.STATE_ACTIVE,
                    Lang.t(this, "سريع — الوضع الفوري (منخفض التأخير K=1)", "Fast — Low-Latency Mode (K=1)"),
                    detail);
        } else if (SelfCheck.MODE_K4.equals(r.mode)) {
            cpuCard.setData(TvOsUi.STATE_ACTIVE,
                    Lang.t(this, "متوافق — الوضع الخفيف (Lite K=4)", "Compatible — Lite Mode (K=4)"),
                    String.format(Locale.US, "K=4 p90: %.1f ms/step · K=1 p90: %.1f ms (%s)", r.k4P95Ms, r.k1P95Ms, xnnLabel));
        } else {
            cpuCard.setData(TvOsUi.STATE_DANGER,
                    Lang.t(this, "معالج التلفزيون أبطأ من العزل الفوري (تم الإيقاف الآمن)",
                            "TV Processor Too Slow for Real-Time Filtering (Blocked Safely)"),
                    String.format(Locale.US, "K=4 p90: %.1f ms/step (> 14 ms limit, %s) — ", r.k4P95Ms, xnnLabel)
                            + Lang.t(this, "تم منع التشغيل تلقائيًا لتفادي تقطّع الصوت",
                            "Blocked fail-safely to prevent stuttering audio"));
        }

        if (r.isCompatible()) {
            badge.setStatus(TvOsUi.STATE_ACTIVE, Lang.t(this, "متوافق وجاهز", "TV Compatible"));
        } else if (r.isSlowBlocked()) {
            badge.setStatus(TvOsUi.STATE_DANGER, Lang.t(this, "معالج بطيء", "Too Slow"));
        } else {
            badge.setStatus(TvOsUi.STATE_DANGER, Lang.t(this, "غير متوافق", "Incompatible"));
        }
    }

    private void renderReportRow() {
        if (reportRow == null) return;
        ErrorCode.Report err = ErrorCode.detect(this);
        if (err != null) {
            reportRow.title.setText(Lang.t(this, "الإبلاغ عن خطأ / المساعدة", "Report Error / Get Help") + " · " + err.code);
            reportRow.setSubtitleText(err.summaryLine);
            reportRow.setVisibility(android.view.View.VISIBLE);
        } else {
            if (reportRow.hasFocus() && rerunRow != null) rerunRow.requestFocus();
            reportRow.setVisibility(android.view.View.GONE);
        }
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) { }
            activeDialog = null;
        }
    }

    private static LinearLayout.LayoutParams rowLp(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    @Override protected void onDestroy() {
        dismissActiveDialog();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
