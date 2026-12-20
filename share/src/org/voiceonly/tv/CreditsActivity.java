package org.voiceonly.tv;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Bilingual Open-Source Licenses, Privacy Guarantee, Terms & Support, and AI Model Data Provenance screen
 * (Madinah Dusk 3-plane layout; attributions matching DATA.md & THIRD_PARTY_NOTICES.md).
 */
public class CreditsActivity extends Activity {

    private static final String[][] CREDITS = {
        {"Music Filter TV", "Copyright (c) 2026 Music Filter Contributors — MIT License (opensource.org/licenses/MIT)."},
        {"GTCRN Architecture", "Copyright (c) 2024 Rong Xiaobin et al., ICASSP 2024 — MIT License (github.com/Xiaobin-Rong/gtcrn)."},
        {"ONNX Runtime & XNNPACK", "Copyright (c) Microsoft Corporation — MIT License (includes XNNPACK BSD-3-Clause & third-party notices in THIRD_PARTY_NOTICES.md)."},
        {"LibriSpeech (English Speech)", "Vassil Panayotov et al., OpenSLR SLR12 — CC BY 4.0 (creativecommons.org/licenses/by/4.0/). Resampled/mixed for model training."},
        {"Mozilla Common Voice (Arabic)", "Mozilla Foundation & contributors — CC0 1.0 Public Domain (creativecommons.org/publicdomain/zero/1.0/)."},
        {"Google FLEURS (Arabic)", "Conneau et al., Google Research — CC BY 4.0 (creativecommons.org/licenses/by/4.0/). Resampled/mixed for training."},
        {"MBZUAI ClArTTS (Classical Arabic)", "Kulkarni et al., MBZUAI — CC BY 4.0 (creativecommons.org/licenses/by/4.0/). Resampled/mixed for training."},
        {"VocalSet (Singing Voice)", "Julia Wilkins, Prem Seetharaman, Alison Wahl, Bryan Pardo — CC BY 4.0 (creativecommons.org/licenses/by/4.0/)."},
        {"Vocadito (Solo Singing)", "Rachel Bittner et al. (Zenodo 5578807) — CC BY 4.0 (creativecommons.org/licenses/by/4.0/)."},
        {"Voices of the Mountains (Maqam Vocals)", "Darvan Shvan Khairaldeen & Hossein Hassani, University of Kurdistan Hewler (Zenodo 21628262) — CC BY 4.0."},
        {"Kevin MacLeod / Incompetech (Music)", "Music by Kevin MacLeod (incompetech.com) — Licensed under CC BY 4.0 (creativecommons.org/licenses/by/4.0/). Non-vocal subset, resampled/mixed."},
        {"MusicNet (Classical & Orchestral)", "John Thickstun et al. (Zenodo 5120004) — CC BY 4.0 (creativecommons.org/licenses/by/4.0/) / Public Domain."},
        {"WaivOps EDM-HSE (Electronic Music)", "Studio electronic/house loops (Zenodo 13769544) — CC BY 4.0 (creativecommons.org/licenses/by/4.0/)."},
        {"Google Magenta Groove MIDI Dataset", "Jon Gillick et al., real acoustic drum performances — CC BY 4.0 (creativecommons.org/licenses/by/4.0/)."},
        {"GuitarSet (Acoustic Guitar)", "Qingyang Xi et al., NYU MARL (Zenodo 3371780) — CC BY 4.0 (creativecommons.org/licenses/by/4.0/)."},
        {"MUSAN Music Subset", "David Snyder et al., OpenSLR SLR17 (non-vocal CC BY / PD tracks only) — CC BY 4.0 / Public Domain."},
        {"Google Magenta NSynth", "Jesse Engel et al., Google Magenta (non-vocal instruments only) — CC BY 4.0 (creativecommons.org/licenses/by/4.0/)."},
        {"RIRS_NOISES (Room Reverb)", "Tom Ko et al., OpenSLR SLR28 (room impulse responses only) — Apache License 2.0 (apache.org/licenses/LICENSE-2.0)."},
        {"FluidR3_GM SoundFont", "Copyright (c) 2000–2002, 2008 Frank Wen (Debian fluid-soundfont-gm) — MIT License. Used offline to render training audio."},
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dir = TvOsUi.layoutDir(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);

        FrameLayout wrap = new FrameLayout(this);
        int colW = TvOsUi.contentWidthPx(this, 780, 24);
        int padH = TvOsUi.dp(this, 24), padV = TvOsUi.dp(this, 20);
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
                Lang.t(this, "مفتوح المصدر (MIT) · بيانات تدريب نظيفة", "MIT Open Source · Clean Data Provenance"),
                true));
        col.addView(TvOsUi.editorialTitle(this,
                Lang.t(this, "الخصوصية والتراخيص مفتوحة المصدر", "Privacy & Open-Source Licenses"), 25));

        TextView sub = new TextView(this);
        sub.setText(Lang.t(this,
                "شفافية كاملة حول خصوصية الصوت ومصادر التدريب والبرمجيات مفتوحة المصدر المستخدمة",
                "Full transparency on audio privacy, open-source software, and clean-licensed AI training datasets"));
        sub.setTextSize(12.5f);
        sub.setTextColor(TvOsUi.TEXT_SECONDARY);
        sub.setTextDirection(TvOsUi.textDir(this));
        sub.setGravity(Gravity.START);
        col.addView(sub, new LinearLayout.LayoutParams(-1, -2));

        col.addView(TvOsUi.hairlineRule(this, 8));

        // ---- Plane 3: Privacy Guarantee Card ----
        TvOsUi.MetricCard privacy = new TvOsUi.MetricCard(this,
                Lang.t(this, "ضمان الخصوصية (100% محلي)", "Privacy Guarantee (100% On-Device)"));
        privacy.setData(TvOsUi.STATE_ACTIVE,
                Lang.t(this, "لا يتم تسجيل أو إرسال أي صوت خارج التلفزيون مطلقًا",
                        "Zero audio is ever recorded, saved, or sent off your TV"),
                Lang.t(this,
                        "تتم معالجة الصوت لحظيًا في الذاكرة فقط · لا يُفتح ميكروفون التلفزيون أبدًا (صلاحية RECORD_AUDIO مطلوبة لالتقاط صوت Android 11+ بالخلفية فقط) · لا حسابات أو تتبّع · الشبكة فقط للتحديث اليدوي أو اقتران QR المحلي.",
                        "Audio is processed transiently in memory only · TV microphone is NEVER opened (RECORD_AUDIO is required by Android 11+ for background audio capture only) · No accounts or tracking · Network used only for manual updates or local QR pairing."));
        final android.graphics.drawable.GradientDrawable focusCardBg = TvOsUi.pill(
                TvOsUi.CARD_QUIET_FOCUS, TvOsUi.dp(this, 14), Math.max(2, TvOsUi.dp(this, 1.5f)), TvOsUi.SIGNAL_GOLD);
        final android.graphics.drawable.GradientDrawable restCardBg = TvOsUi.pill(
                TvOsUi.CARD_INSET, TvOsUi.dp(this, 14), Math.max(1, TvOsUi.dp(this, 1)), TvOsUi.CARD_RIM_SUBTLE);
        privacy.setFocusable(true);
        privacy.setOnFocusChangeListener((v, focused) -> v.setBackground(focused ? focusCardBg : restCardBg));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-1, -2);
        pLp.bottomMargin = TvOsUi.dp(this, 8);
        col.addView(privacy, pLp);

        // ---- Plane 3: Terms, Disclaimer & Support Card ----
        TvOsUi.MetricCard terms = new TvOsUi.MetricCard(this,
                Lang.t(this, "شروط الاستخدام والدعم الفني", "Terms, Disclaimer & Support"));
        terms.setData(TvOsUi.STATE_IDLE,
                Lang.t(this, "مجاني ومفتوح المصدر (MIT) · support@musicfilter.org",
                        "Free Open Source (MIT) · support@musicfilter.org"),
                Lang.t(this,
                        "يُوزَّع «كما هو» دون ضمانات · جودة العزل بأفضل جهد ممكن وتعتمد على المحتوى وسياسة كل تطبيق · مشروع مجتمعي مستقل · للمساعدة: musicfilter.org/support",
                        "Provided \"as-is\" without warranty · Best-effort live filtering depends on audio mix and each app's capture policy · Independent project · Help: musicfilter.org/support"));
        final android.graphics.drawable.GradientDrawable focusTermsBg = TvOsUi.pill(
                TvOsUi.CARD_QUIET_FOCUS, TvOsUi.dp(this, 14), Math.max(2, TvOsUi.dp(this, 1.5f)), TvOsUi.SIGNAL_GOLD);
        final android.graphics.drawable.GradientDrawable restTermsBg = TvOsUi.pill(
                TvOsUi.CARD_INSET, TvOsUi.dp(this, 14), Math.max(1, TvOsUi.dp(this, 1)), TvOsUi.CARD_RIM_SUBTLE);
        terms.setFocusable(true);
        terms.setOnFocusChangeListener((v, focused) -> v.setBackground(focused ? focusTermsBg : restTermsBg));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(-1, -2);
        tLp.bottomMargin = TvOsUi.dp(this, 12);
        col.addView(terms, tLp);

        TextView secLabel = TvOsUi.eyebrow(this,
                Lang.t(this, "المكوّنات مفتوحة المصدر ومصادر التدريب (19)", "Open-Source Components & Training Datasets (19)"),
                false);
        secLabel.setPadding(TvOsUi.dp(this, 4), 0, TvOsUi.dp(this, 4), TvOsUi.dp(this, 6));
        col.addView(secLabel);

        // ---- Attribution Cards (D-pad scroll-focusable with quiet Forged Gold hairline focus) ----
        int gap = TvOsUi.dp(this, 6);
        for (String[] item : CREDITS) {
            TvOsUi.CreditCard card = new TvOsUi.CreditCard(this, item[0], item[1]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = gap;
            col.addView(card, lp);
        }

        scroll.addView(wrap);
        setContentView(TvOsUi.stageRoot(this, scroll));
        privacy.requestFocus();
    }
}
