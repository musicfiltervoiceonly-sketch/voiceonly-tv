package org.voiceonly.tv;

import android.app.Activity;
import android.graphics.Typeface;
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
 * Hardware Self-Check & 5-Second Live Audio Filter Test screen.
 * Verifies real Android API >= 29, DynamicsProcessing HAL, ~5 s ONNX CPU speed (K=1 / K=4 / Fail-Safe Block),
 * and plays a built-in 100% CC0/MIT speech+music clip (2.5 s original -> 2.5 s live-filtered) with PCM reminder.
 */
public class SelfCheckActivity extends Activity {
    private TvOsUi.StatusBadge badge;
    private TvOsUi.MetricCard apiCard;
    private TvOsUi.MetricCard dpCard;
    private TvOsUi.MetricCard cpuCard;
    private TvOsUi.MetricCard pcmCard;
    private TvOsUi.SettingRow testClipRow;
    private TvOsUi.SettingRow rerunRow;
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
        wrap.setPadding(TvOsUi.dp(this, 44), TvOsUi.dp(this, 16), TvOsUi.dp(this, 44), TvOsUi.dp(this, 16));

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
        title.setText(Lang.t(this, "فحص التلفزيون وتجربة الصوت", "TV Hardware Check & Sound Test"));
        title.setTextSize(24);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(TvOsUi.TEXT_PRIMARY);
        title.setTextDirection(TvOsUi.textDir(this));
        titleCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText(Lang.t(this,
                "يتحقق من النظام الحقيقي، مكوّن الصوت، وسرعة المعالج (5 ثوانٍ) مع مقطع تجريبي فوري",
                "Verifies real Android version, DynamicsProcessing audio HAL, 5 s CPU speed & built-in audio test"));
        sub.setTextSize(13);
        sub.setTextColor(TvOsUi.TEXT_SECONDARY);
        sub.setTextDirection(TvOsUi.textDir(this));
        titleCol.addView(sub);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        badge = new TvOsUi.StatusBadge(this);
        header.addView(badge);
        col.addView(header, hLp);

        // ---- Row 1: API + DynamicsProcessing cards ----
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

        // ---- CPU Benchmark Card ----
        cpuCard = new TvOsUi.MetricCard(this, Lang.t(this, "اختبار سرعة المعالج (5 ثوانٍ)", "5-Second CPU Benchmark"));
        col.addView(cpuCard, rowLp(TvOsUi.dp(this, 8)));

        // ---- PCM Reminder Card ----
        pcmCard = new TvOsUi.MetricCard(this, Lang.t(this, "تذكير مهم للساوند بار (HDMI ARC / Optical)", "Soundbar Reminder (HDMI ARC / Optical)"));
        pcmCard.setData(TvOsUi.APPLE_BLUE,
                Lang.t(this, "اضبط إخراج الصوت الرقمي على Stereo PCM", "Set Digital Audio Output to Stereo PCM"),
                Lang.t(this,
                        "إذا كان تلفزيونك موصولًا بساوند بار: الإعدادات ← الصوت ← إخراج الصوت الرقمي ← PCM (صيغ Dolby/DTS تتجاوز الفلتر).",
                        "If using an external soundbar: TV Sound Settings → Digital Audio Output → PCM (Dolby/DTS bitstream bypasses filtering)."));
        col.addView(pcmCard, rowLp(TvOsUi.dp(this, 10)));

        // ---- Interactive Buttons ----
        int gap = TvOsUi.dp(this, 8);
        testClipRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "تجربة الفلتر الآن (5 ثوانٍ)", "Test Filter Now (5 s Audio Demo)"),
                Lang.t(this,
                        "يُشغّل مقطعًا مجانيًا (CC0/MIT): 2.5 ثانية مع موسيقى ثم 2.5 ثانية بعد العزل الفوري بالذكاء الاصطناعي",
                        "Plays a built-in CC0/MIT clip: 2.5 s original Voice+Music, then 2.5 s live AI-filtered Voice Only"),
                false, true);
        testClipRow.setOnClickListener(v -> toggleTestClip());
        col.addView(testClipRow, rowLp(gap));

        rerunRow = new TvOsUi.SettingRow(this,
                Lang.t(this, "إعادة فحص سرعة التلفزيون (5 ثوانٍ)", "Re-Run Hardware Self-Check (5 s)"),
                Lang.t(this,
                        "يعيد قياس سرعة المعالج واختيار الوضع الأنسب (منخفض التأخير K=1 أو خفيف K=4)",
                        "Re-measures CPU speed to select Low-Latency (K=1), Lite (K=4), or fail-safe block"),
                false, false);
        rerunRow.setOnClickListener(v -> startCheck());
        col.addView(rerunRow, rowLp(0));

        scroll.addView(wrap);
        outer.addView(scroll);
        setContentView(outer);

        SelfCheck.Result cached = SelfCheck.loadCached(this);
        render(cached);
        if (!cached.completed && !SelfCheck.isRunning()) {
            startCheck();
        }
        testClipRow.requestFocus();
    }

    private void startCheck() {
        if (SelfCheck.isRunning()) return;
        badge.setStatus(TvOsUi.APPLE_AMBER, Lang.t(this, "جاري الفحص…", "Checking…"));
        cpuCard.setData(TvOsUi.APPLE_AMBER,
                Lang.t(this, "جاري اختبار معالج التلفزيون (5 ثوانٍ)…", "Benchmarking TV processor (~5 s)…"),
                Lang.t(this, "يقيس سرعة نموذج الذكاء الاصطناعي الحقيقي (XNNPACK)", "Measuring real ONNX model frame time (XNNPACK)"));
        rerunRow.setSubtitleText(Lang.t(this, "جاري الفحص الآن…", "Benchmark running…"));
        SelfCheck.runAsync(this, r -> ui.post(() -> {
            render(r);
            rerunRow.setSubtitleText(Lang.t(this,
                    "يعيد قياس سرعة المعالج واختيار الوضع الأنسب (منخفض التأخير K=1 أو خفيف K=4)",
                    "Re-measures CPU speed to select Low-Latency (K=1), Lite (K=4), or fail-safe block"));
        }));
    }

    private void toggleTestClip() {
        if (SelfCheck.isTestClipPlaying()) {
            SelfCheck.stopTestClip();
            testClipRow.setSubtitleText(Lang.t(this, "تم الإيقاف", "Stopped"));
            return;
        }
        SelfCheck.playTestClip(this, stage -> ui.post(() -> {
            if ("preparing".equals(stage)) {
                testClipRow.setSubtitleText(Lang.t(this,
                        "جاري تجهيز المقطع وتمريره عبر نموذج الذكاء الاصطناعي…",
                        "Preparing audio clip through on-device AI model…"));
            } else if ("before".equals(stage)) {
                testClipRow.setSubtitleText(Lang.t(this,
                        "▶ الجزء 1/2 (الأصلي): صوت + موسيقى خلفية…",
                        "▶ Part 1/2 (Original): Voice + background music…"));
            } else if ("after".equals(stage)) {
                testClipRow.setSubtitleText(Lang.t(this,
                        "▶ الجزء 2/2 (بعد الفلتر): صوت نقي بدون موسيقى!",
                        "▶ Part 2/2 (Filtered): Clean voice only — music removed!"));
            } else if ("done".equals(stage)) {
                testClipRow.setSubtitleText(Lang.t(this,
                        "انتهى الاختبار! اضغط OK للإعادة (إذا لم تسمع صوتًا عبر الساوند بار، اضبط الصوت على PCM)",
                        "Demo finished! Press OK to replay (if silent on a soundbar, set Digital Audio Output to PCM)"));
            } else if (stage != null && stage.startsWith("error:")) {
                testClipRow.setSubtitleText(Lang.t(this, "تعذر التشغيل: ", "Playback error: ") + stage.substring(6));
            }
        }));
    }

    private void render(SelfCheck.Result r) {
        if (r.apiOk) {
            apiCard.setData(TvOsUi.APPLE_GREEN,
                    "Android " + r.release + " (API " + r.sdkInt + ")",
                    Lang.t(this, "متوافق (يتطلب Android 10 / API 29 فأحدث)", "Compatible (requires Android 10 / API 29+)"));
        } else {
            apiCard.setData(TvOsUi.APPLE_RED,
                    "API " + r.sdkInt + Lang.t(this, " (غير مدعوم)", " (Unsupported)"),
                    Lang.t(this, "النظام الحقيقي أقدم من Android 10 ولا يدعم التقاط الصوت",
                            "Real OS is older than Android 10 (API 29) and lacks audio capture"));
        }

        if (r.dynamicsOk) {
            dpCard.setData(TvOsUi.APPLE_GREEN,
                    Lang.t(this, "متوفّر وجاهز", "Supported"),
                    "DynamicsProcessing AudioEffect HAL OK");
        } else {
            dpCard.setData(TvOsUi.APPLE_RED,
                    Lang.t(this, "غير متوفّر على هذا التلفزيون", "Missing on This TV"),
                    Lang.t(this, "نظام الصوت في هذا التلفزيون يفتقد مكوّن DynamicsProcessing المطلوب لكتم الموسيقى",
                            "This TV's audio system is missing the required DynamicsProcessing component"));
        }

        if (!r.completed) {
            badge.setStatus(TvOsUi.APPLE_AMBER, Lang.t(this, "لم يُفحص بعد", "Not Checked"));
            cpuCard.setData(TvOsUi.TEXT_SECONDARY,
                    Lang.t(this, "اضغط إعادة فحص لقياس سرعة المعالج", "Press Re-Run to benchmark CPU speed"),
                    "");
            return;
        }

        String xnnLabel = r.xnnpack ? "XNNPACK" : "CPU";
        if (SelfCheck.MODE_K1.equals(r.mode)) {
            cpuCard.setData(TvOsUi.APPLE_GREEN,
                    Lang.t(this, "سريع — الوضع الفوري (منخفض التأخير K=1)", "Fast — Low-Latency Mode (K=1)"),
                    String.format(Locale.US, "K=1 p95: %.1f ms · K=4 p95: %.1f ms/step (%s)", r.k1P95Ms, r.k4P95Ms, xnnLabel));
        } else if (SelfCheck.MODE_K4.equals(r.mode)) {
            cpuCard.setData(TvOsUi.APPLE_GREEN,
                    Lang.t(this, "متوافق — الوضع الخفيف (Lite K=4)", "Compatible — Lite Mode (K=4)"),
                    String.format(Locale.US, "K=4 p95: %.1f ms/step · K=1 p95: %.1f ms (%s)", r.k4P95Ms, r.k1P95Ms, xnnLabel));
        } else {
            cpuCard.setData(TvOsUi.APPLE_RED,
                    Lang.t(this, "معالج التلفزيون أبطأ من العزل الفوري (تم الإيقاف الآمن)",
                            "TV Processor Too Slow for Real-Time Filtering (Blocked Safely)"),
                    String.format(Locale.US, "K=4 p95: %.1f ms/step (> 14 ms limit, %s) — ", r.k4P95Ms, xnnLabel)
                            + Lang.t(this, "تم منع التشغيل تلقائيًا لتفادي تقطّع الصوت",
                            "Blocked fail-safely to prevent stuttering audio"));
        }

        if (r.isCompatible()) {
            badge.setStatus(TvOsUi.APPLE_GREEN, Lang.t(this, "متوافق وجاهز", "TV Compatible"));
        } else if (r.isSlowBlocked()) {
            badge.setStatus(TvOsUi.APPLE_RED, Lang.t(this, "معالج بطيء", "Too Slow"));
        } else {
            badge.setStatus(TvOsUi.APPLE_RED, Lang.t(this, "غير متوافق", "Incompatible"));
        }
    }

    private static LinearLayout.LayoutParams rowLp(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    @Override protected void onPause() {
        SelfCheck.stopTestClip();
        super.onPause();
    }
}
