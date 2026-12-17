package org.voiceonly.tv;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Bilingual Open-Source Licenses, Privacy Guarantee, and AI Model Data Provenance screen
 * (attributions matching DATA.md for MIT, CC BY 4.0, CC0 1.0, and Apache 2.0 sources).
 */
public class CreditsActivity extends Activity {

    private static final String[][] CREDITS = {
        {"Voice Only (App)", "Copyright (c) 2026 Voice Only Contributors — MIT License (opensource.org/licenses/MIT)."},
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
        {"FluidR3_GM SoundFont", "Copyright (c) 2000–2002, 2008 Frank Wen (Debian fluid-soundfont-gm) — MIT License. Used to render training/demo audio."},
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dir = TvOsUi.layoutDir(this);

        FrameLayout outer = new FrameLayout(this);
        outer.setBackground(TvOsUi.obsidianBg());
        outer.setLayoutDirection(dir);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setFocusable(true);

        FrameLayout wrap = new FrameLayout(this);
        int padH = TvOsUi.dp(this, 44), padV = TvOsUi.dp(this, 22);
        wrap.setPadding(padH, padV, padH, padV);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(dir);
        wrap.addView(col, new FrameLayout.LayoutParams(
                TvOsUi.dp(this, 780), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        TextView title = new TextView(this);
        title.setText(Lang.t(this, "الخصوصية والتراخيص مفتوحة المصدر", "Privacy & Open-Source Licenses"));
        title.setTextSize(24);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(TvOsUi.TEXT_PRIMARY);
        title.setTextDirection(TvOsUi.textDir(this));
        col.addView(title);

        TextView sub = new TextView(this);
        sub.setText(Lang.t(this,
                "شفافية كاملة حول خصوصية الصوت ومصادر التدريب والبرمجيات مفتوحة المصدر المستخدمة",
                "Full transparency on audio privacy, open-source software, and clean-licensed AI training datasets"));
        sub.setTextSize(13);
        sub.setTextColor(TvOsUi.TEXT_SECONDARY);
        sub.setTextDirection(TvOsUi.textDir(this));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(-1, -2);
        sLp.bottomMargin = TvOsUi.dp(this, 14);
        col.addView(sub, sLp);

        // ---- Privacy Guarantee Card ----
        TvOsUi.MetricCard privacy = new TvOsUi.MetricCard(this,
                Lang.t(this, "ضمان الخصوصية (100% محلي)", "Privacy Guarantee (100% On-Device)"));
        privacy.setData(TvOsUi.APPLE_GREEN,
                Lang.t(this, "لا يتم تسجيل أو إرسال أي صوت خارج التلفزيون مطلقًا",
                        "Zero audio is ever recorded, saved, or sent off your TV"),
                Lang.t(this,
                        "تتم معالجة الصوت لحظيًا في الذاكرة فقط · لا يُفتح ميكروفون التلفزيون أبدًا (صلاحية RECORD_AUDIO مطلوبة لالتقاط صوت Android 11+ بالخلفية فقط) · لا حسابات أو تتبّع · الشبكة فقط للتحديث اليدوي أو اقتران QR المحلي.",
                        "Audio is processed transiently in memory only · TV microphone is NEVER opened (RECORD_AUDIO is required by Android 11+ for background audio capture only) · No accounts or tracking · Network used only for manual updates or local QR pairing."));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-1, -2);
        pLp.bottomMargin = TvOsUi.dp(this, 14);
        col.addView(privacy, pLp);

        // ---- Attribution Rows ----
        int gap = TvOsUi.dp(this, 6);
        for (String[] item : CREDITS) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setLayoutDirection(dir);
            card.setFocusable(true);
            card.setPadding(TvOsUi.dp(this, 18), TvOsUi.dp(this, 9), TvOsUi.dp(this, 18), TvOsUi.dp(this, 9));
            card.setBackground(TvOsUi.pill(0x991C1C1E, TvOsUi.dp(this, 14), Math.max(1, TvOsUi.dp(this, 1)), 0x1AFFFFFF));

            TextView name = new TextView(this);
            name.setText(item[0]);
            name.setTextSize(14);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            name.setTextColor(TvOsUi.TEXT_PRIMARY);
            card.addView(name);

            TextView desc = new TextView(this);
            desc.setText(item[1]);
            desc.setTextSize(12);
            desc.setTextColor(TvOsUi.TEXT_SECONDARY);
            desc.setPadding(0, TvOsUi.dp(this, 2), 0, 0);
            card.addView(desc);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = gap;
            col.addView(card, lp);
        }

        scroll.addView(wrap);
        outer.addView(scroll);
        setContentView(outer);
    }
}
