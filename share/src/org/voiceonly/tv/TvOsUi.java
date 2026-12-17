package org.voiceonly.tv;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Editorial Living-Room TV UI kit (#02 Roman · Walnut — Espresso & Forged Gold).
 * Follows the 3 brand principles (100% pure Android views, zero blur shaders, silky on 1.5 GB TVs):
 *   1. Three overlapping Z-planes: Espresso stage + colossal serif watermark -> Subject header -> Walnut action dock
 *   2. Ink & Paper + ONE Signal Color: Forged Gold (#E3B352) strictly means "Tap This" / Active
 *   3. Extreme typographic scale: Roman editorial serif headlines + crisp tracked micro-eyebrows
 */
final class TvOsUi {
    // ---- Espresso & Walnut Paper Hierarchy ----
    static final int BG_TOP = 0xFF1A120C;
    static final int BG_MID = 0xFF110C08;
    static final int BG_BOT = 0xFF0A0705;

    static final int CARD_REST = 0xEB1B140E;
    static final int CARD_HERO_REST = 0xF2221912;
    static final int CARD_INSET = 0xDB150F0B;
    static final int CARD_QUIET_FOCUS = 0xF5261D15;
    static final int CARD_RIM = 0x26D6BE94;          // rgba(214, 190, 148, 0.15)
    static final int CARD_RIM_SUBTLE = 0x1CD6BE94;   // rgba(214, 190, 148, 0.11)
    static final int CARD_RIM_GOLD = 0x52E3B352;     // rgba(227, 179, 82, 0.32)
    static final int RULE_LINE = 0x24D6BE94;

    // ---- ONE Signal Color: Forged Gold ("Tap This" & Active) ----
    static final int SIGNAL_GOLD = 0xFFE3B352;
    static final int SIGNAL_GOLD_LIGHT = 0xFFF4D284;
    static final int SIGNAL_GOLD_DEEP = 0xFFBA8525;
    static final int SIGNAL_INK = 0xFF160E07;
    static final int SIGNAL_INK_SUB = 0xFF3E2D1B;

    // ---- Parchment Ink Scale ----
    static final int TEXT_PRIMARY = 0xFFFAF0DC;      // Parchment Ivory
    static final int TEXT_SECONDARY = 0xFFBCA88A;    // Warm Sandstone
    static final int TEXT_MUTED = 0xFF82705A;        // Quiet Walnut Bronze
    static final int TEXT_DARK_PRIMARY = SIGNAL_INK;
    static final int TEXT_DARK_SECONDARY = SIGNAL_INK_SUB;

    // ---- Distinct Living-Room Status Tones (high-contrast at 3 m viewing distance) ----
    static final int STATE_ACTIVE = 0xFF34D399;      // Emerald Green: Connected / Working / Compatible
    static final int STATE_WARN = 0xFFF59E0B;        // Bright Amber: Connecting / Waiting for Popup / DRM Paused
    static final int STATE_DANGER = 0xFFF87171;      // Coral Red: Not Working / Missing Permission / Error / Blocked
    static final int STATE_IDLE = 0xFF94A3B8;        // Cool Slate Grey: Turned Off / Idle

    // ---- Switch Track Surfaces ----
    static final int SWITCH_OFF_DARK = 0xFF2D2219;
    static final int SWITCH_OFF_ON_GOLD = 0x45160E07;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int contentWidthPx(Context c, int maxDp, int minPadDp) {
        return Math.max(dp(c, 320), Math.min(dp(c, maxDp),
                c.getResources().getDisplayMetrics().widthPixels - dp(c, minPadDp) * 2));
    }

    static AlertDialog.Builder dialogBuilder(Activity a) {
        return new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    static void applyDialogDirection(AlertDialog d, Context c) {
        if (d == null || d.getWindow() == null) return;
        View decor = d.getWindow().getDecorView();
        if (decor != null) decor.setLayoutDirection(layoutDir(c));
    }

    static int layoutDir(Context c) {
        return Lang.isArabic(c) ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
    }

    static int textDir(Context c) {
        return Lang.isArabic(c) ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR;
    }

    static Typeface displaySerif() {
        return Typeface.create("serif", Typeface.BOLD);
    }

    static Typeface bodyMedium(boolean bold) {
        return Typeface.create("sans-serif-medium", bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    /** Plane 1: Espresso paper backdrop with subtle top-center Forged Gold ambient keylight. */
    static Drawable espressoStageBg() {
        return new Drawable() {
            private final Paint basePaint = new Paint();
            private final Paint glowPaint = new Paint();
            private int lastW = -1, lastH = -1;

            private void ensureShaders(Rect b) {
                int w = b.width(), h = b.height();
                if (w <= 0 || h <= 0 || (w == lastW && h == lastH)) return;
                lastW = w;
                lastH = h;
                basePaint.setShader(new LinearGradient(
                        0, 0, 0, h,
                        new int[]{BG_TOP, BG_MID, BG_BOT},
                        new float[]{0f, 0.36f, 1f},
                        Shader.TileMode.CLAMP));
                glowPaint.setShader(new RadialGradient(
                        w * 0.5f, h * 0.04f, Math.max(w * 0.58f, 1f),
                        new int[]{0x1AE3B352, 0x08B57B4A, 0x00000000},
                        new float[]{0f, 0.52f, 1f},
                        Shader.TileMode.CLAMP));
            }

            @Override public void draw(Canvas canvas) {
                Rect b = getBounds();
                ensureShaders(b);
                canvas.drawRect(b, basePaint);
                canvas.drawRect(b, glowPaint);
            }

            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        };
    }

    /**
     * Wraps a screen's foreground ScrollView/content inside our 3-plane stage:
     *   Plane 1: Espresso paper gradient + ambient gold glow + colossal faint Roman watermark type
     *   Plane 2 & 3: Foreground content cleanly overlaid
     */
    static FrameLayout stageRoot(Context c, String backWord, View foreground) {
        FrameLayout outer = new FrameLayout(c);
        outer.setBackground(espressoStageBg());
        outer.setLayoutDirection(layoutDir(c));

        if (backWord != null && !backWord.isEmpty()) {
            TextView wm = new TextView(c);
            wm.setText(backWord);
            wm.setTypeface(displaySerif());
            wm.setTextSize(Lang.isArabic(c) ? 124 : 136);
            wm.setTextColor(0x09FAF0DC);
            wm.setSingleLine(true);
            wm.setIncludeFontPadding(false);
            wm.setFocusable(false);
            wm.setClickable(false);
            wm.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (!Lang.isArabic(c)) wm.setLetterSpacing(0.06f);
            FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            wlp.topMargin = Lang.isArabic(c) ? -dp(c, 4) : -dp(c, 18);
            outer.addView(wm, wlp);
        }

        outer.addView(foreground, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return outer;
    }

    /** Crisp micro-eyebrow label (extreme scale contrast above editorial serif titles). */
    static TextView eyebrow(Context c, String text, boolean goldTint) {
        TextView tv = new TextView(c);
        tv.setText(Lang.isArabic(c) ? text : text.toUpperCase(java.util.Locale.US));
        tv.setTextSize(10.5f);
        tv.setTypeface(bodyMedium(true));
        tv.setTextColor(goldTint ? SIGNAL_GOLD_LIGHT : TEXT_MUTED);
        tv.setTextDirection(textDir(c));
        tv.setGravity(Gravity.START);
        if (!Lang.isArabic(c)) tv.setLetterSpacing(0.14f);
        return tv;
    }

    /** Large Roman editorial serif display title in Parchment Ivory. */
    static TextView editorialTitle(Context c, String text, float sizeSp) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTypeface(displaySerif());
        tv.setTextColor(TEXT_PRIMARY);
        tv.setTextDirection(textDir(c));
        tv.setGravity(Gravity.START);
        return tv;
    }

    /** Subtle 1 dp editorial hairline divider rule. */
    static View hairlineRule(Context c, int verticalMarginDp) {
        View v = new View(c);
        v.setBackgroundColor(RULE_LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1)));
        int vm = dp(c, verticalMarginDp);
        lp.topMargin = vm;
        lp.bottomMargin = vm;
        v.setLayoutParams(lp);
        return v;
    }

    static GradientDrawable pill(int color, float radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) gd.setStroke(strokeWidthPx, strokeColor);
        return gd;
    }

    /** Forged-Gold focused card gradient with subtle luminous top bevel. */
    static GradientDrawable goldFocusPill(float radiusPx, int strokeWidthPx) {
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFEDBE60, SIGNAL_GOLD, 0xFFD4A03E});
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) gd.setStroke(strokeWidthPx, 0x99FFF3CE);
        return gd;
    }

    /** Animated pill toggle switch (58x34 dp) harmonized to Forged Gold & Espresso ink. */
    static final class PillSwitch extends FrameLayout {
        private final View thumb;
        private final int trackW, trackH, thumbSz, pad;
        private boolean checked;
        private boolean onGoldFocus;

        PillSwitch(Context c) {
            super(c);
            trackW = dp(c, 58);
            trackH = dp(c, 34);
            thumbSz = dp(c, 28);
            pad = dp(c, 3);
            setLayoutParams(new LinearLayout.LayoutParams(trackW, trackH));
            setClipChildren(false);
            setClipToPadding(false);

            thumb = new View(c);
            thumb.setElevation(dp(c, 2));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    thumbSz, thumbSz, Gravity.CENTER_VERTICAL | Gravity.START);
            lp.setMarginStart(pad);
            addView(thumb, lp);
            setLayoutDirection(layoutDir(c));
            applyStyle(false);
        }

        void setChecked(boolean on, boolean animate) {
            boolean changed = (checked != on);
            checked = on;
            applyStyle(animate && changed);
        }

        void setOnGoldFocus(boolean focused) {
            if (onGoldFocus == focused) return;
            onGoldFocus = focused;
            applyStyle(false);
        }

        private void applyStyle(boolean animate) {
            if (thumb == null) return;
            int strokePx = Math.max(1, dp(getContext(), 1));
            if (onGoldFocus) {
                if (checked) {
                    // Solid deep Espresso track + bright Ivory thumb on Forged Gold focus card
                    setBackground(pill(SIGNAL_INK, trackH / 2f, 0, 0));
                    thumb.setBackground(pill(TEXT_PRIMARY, thumbSz / 2f, 0, 0));
                } else {
                    // Hollow translucent bronze track + warm ivory thumb when OFF on Gold card
                    setBackground(pill(SWITCH_OFF_ON_GOLD, trackH / 2f, strokePx, 0x66160E07));
                    thumb.setBackground(pill(0xFFEAD7B7, thumbSz / 2f, 0, 0));
                }
            } else {
                if (checked) {
                    // Distinct Emerald Green track when ON at rest + Parchment Ivory thumb
                    setBackground(pill(STATE_ACTIVE, trackH / 2f, 0, 0));
                    thumb.setBackground(pill(TEXT_PRIMARY, thumbSz / 2f, 0, 0));
                } else {
                    // Cool dark slate track + neutral grey thumb when OFF
                    setBackground(pill(0xFF262A30, trackH / 2f, strokePx, 0x6694A3B8));
                    thumb.setBackground(pill(0xFFCBD5E1, thumbSz / 2f, 0, 0));
                }
            }
            float travel = trackW - thumbSz - pad * 2;
            boolean rtl = Lang.isArabic(getContext());
            float tx = checked ? (rtl ? -travel : travel) : 0f;
            if (animate) {
                thumb.animate().translationX(tx).setDuration(160).start();
            } else {
                thumb.animate().cancel();
                thumb.setTranslationX(tx);
            }
        }

        @Override public void onRtlPropertiesChanged(int layoutDirection) {
            super.onRtlPropertiesChanged(layoutDirection);
            applyStyle(false);
        }
    }

    /**
     * Plane 3 interactive action card:
     *   At rest: Elevated Walnut Paper with sandstone hairline (or subtle gold hairline for hero action)
     *   On D-pad focus: Luminous Forged Gold ("Tap This") with Deep Espresso Ink & subtle lift
     */
    static final class SettingRow extends LinearLayout {
        final TextView title;
        final TextView subtitle;
        final PillSwitch toggle;
        final TextView chevron;
        private final float radiusPx;
        private final int rimPx;
        private final boolean hero;

        SettingRow(Context c, String titleText, String subtitleText, boolean hasSwitch, boolean heroStyle) {
            super(c);
            this.hero = heroStyle;
            this.radiusPx = dp(c, heroStyle ? 18 : 14);
            this.rimPx = Math.max(1, dp(c, 1));
            boolean rtl = Lang.isArabic(c);

            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setLayoutDirection(layoutDir(c));
            setFocusable(true);
            setFocusableInTouchMode(false);
            setClickable(true);
            int hp = dp(c, heroStyle ? 24 : 20);
            int vp = dp(c, heroStyle ? 11.5f : 8.0f);
            setPadding(hp, vp, hp, vp);

            LinearLayout textCol = new LinearLayout(c);
            textCol.setOrientation(VERTICAL);
            textCol.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            colLp.setMarginEnd(dp(c, 16));

            title = new TextView(c);
            title.setText(titleText);
            title.setTextSize(heroStyle ? 20 : 15.5f);
            title.setTypeface(heroStyle ? displaySerif() : bodyMedium(false));
            title.setTextDirection(textDir(c));
            title.setGravity(Gravity.START);
            textCol.addView(title);

            subtitle = new TextView(c);
            subtitle.setText(subtitleText);
            subtitle.setTextSize(heroStyle ? 12.5f : 11.5f);
            subtitle.setTextDirection(textDir(c));
            subtitle.setGravity(Gravity.START);
            subtitle.setPadding(0, dp(c, 2), 0, 0);
            if (subtitleText == null || subtitleText.isEmpty()) subtitle.setVisibility(GONE);
            textCol.addView(subtitle);

            addView(textCol, colLp);

            if (hasSwitch) {
                toggle = new PillSwitch(c);
                addView(toggle);
                chevron = null;
            } else {
                toggle = null;
                chevron = new TextView(c);
                chevron.setTextDirection(View.TEXT_DIRECTION_LTR);
                chevron.setText(rtl ? "‹" : "›");
                chevron.setTextSize(25);
                chevron.setTypeface(Typeface.DEFAULT);
                addView(chevron);
            }

            setOnFocusChangeListener((v, focused) -> updateFocusVisual(focused, true));
            updateFocusVisual(false, false);
        }

        void setSubtitleText(String s) {
            subtitle.setText(s);
            subtitle.setVisibility(s == null || s.isEmpty() ? GONE : VISIBLE);
        }

        void setChecked(boolean on, boolean animate) {
            if (toggle != null) toggle.setChecked(on, animate);
        }

        private void updateFocusVisual(boolean focused, boolean animate) {
            if (focused) {
                setBackground(goldFocusPill(radiusPx, rimPx));
                title.setTextColor(SIGNAL_INK);
                subtitle.setTextColor(SIGNAL_INK_SUB);
                if (chevron != null) chevron.setTextColor(SIGNAL_INK);
                if (toggle != null) toggle.setOnGoldFocus(true);
                setElevation(dp(getContext(), hero ? 12 : 9));
            } else {
                setBackground(pill(
                        hero ? CARD_HERO_REST : CARD_REST,
                        radiusPx,
                        rimPx,
                        hero ? CARD_RIM_GOLD : CARD_RIM));
                title.setTextColor(TEXT_PRIMARY);
                subtitle.setTextColor(TEXT_SECONDARY);
                if (chevron != null) chevron.setTextColor(hero ? SIGNAL_GOLD_LIGHT : TEXT_MUTED);
                if (toggle != null) toggle.setOnGoldFocus(false);
                setElevation(0);
            }
            float sc = focused ? 1.022f : 1.0f;
            if (animate) {
                animate().scaleX(sc).scaleY(sc).setDuration(140).start();
            } else {
                setScaleX(sc);
                setScaleY(sc);
            }
        }
    }

    /** Compact non-focusable editorial status pill with harmonized indicator dot. */
    static final class StatusBadge extends LinearLayout {
        private final View dot;
        private final TextView label;

        StatusBadge(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setLayoutDirection(layoutDir(c));
            int hp = dp(c, 15), vp = dp(c, 7.5f);
            setPadding(hp, vp, hp, vp);

            dot = new View(c);
            int dsz = dp(c, 8);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
            dlp.setMarginEnd(dp(c, 8));
            addView(dot, dlp);

            label = new TextView(c);
            label.setTextSize(13);
            label.setTypeface(bodyMedium(true));
            label.setTextColor(TEXT_PRIMARY);
            addView(label);
            setStatus(STATE_WARN, "…");
        }

        void setStatus(int dotColor, String text) {
            Context c = getContext();
            int bg;
            int rim;
            int fg;
            if (dotColor == STATE_ACTIVE) {
                bg = 0xEB0E261C;
                rim = 0xB334D399;
                fg = 0xFF6EE7B7;
            } else if (dotColor == STATE_DANGER) {
                bg = 0xEB2C1214;
                rim = 0xB8F87171;
                fg = 0xFFFCA5A5;
            } else if (dotColor == STATE_WARN) {
                bg = 0xEB2A1C0A;
                rim = 0xB3F59E0B;
                fg = 0xFFFCD34D;
            } else {
                bg = 0xEB1A1E24;
                rim = 0x7394A3B8;
                fg = 0xFFCBD5E1;
            }
            setBackground(pill(bg, dp(c, 20), Math.max(2, dp(c, 1.3f)), rim));
            dot.setBackground(pill(dotColor, dp(c, 4), 0, 0));
            label.setTextColor(fg);
            label.setText(text);
        }
    }

    /** Recessed editorial walnut telemetry/status card (non-focusable, extreme scale value). */
    static final class MetricCard extends LinearLayout {
        final View dot;
        final TextView title;
        final TextView value;
        final TextView detail;

        MetricCard(Context c, String heading) {
            super(c);
            setOrientation(VERTICAL);
            setLayoutDirection(layoutDir(c));
            int hp = dp(c, 18), vp = dp(c, 10);
            setPadding(hp, vp, hp, vp);
            setBackground(pill(CARD_INSET, dp(c, 14), Math.max(1, dp(c, 1)), CARD_RIM_SUBTLE));

            LinearLayout top = new LinearLayout(c);
            top.setOrientation(HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.setLayoutDirection(layoutDir(c));

            dot = new View(c);
            int dsz = dp(c, 7.5f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
            dlp.setMarginEnd(dp(c, 7));
            top.addView(dot, dlp);

            title = new TextView(c);
            title.setText(Lang.isArabic(c) ? heading : heading.toUpperCase(java.util.Locale.US));
            title.setTextSize(10.5f);
            title.setTypeface(bodyMedium(true));
            title.setTextColor(TEXT_MUTED);
            if (!Lang.isArabic(c)) title.setLetterSpacing(0.10f);
            top.addView(title);
            addView(top);

            value = new TextView(c);
            value.setTextSize(17);
            value.setTypeface(displaySerif());
            value.setTextColor(TEXT_PRIMARY);
            value.setPadding(0, dp(c, 3), 0, 0);
            value.setTextDirection(textDir(c));
            value.setGravity(Gravity.START);
            addView(value);

            detail = new TextView(c);
            detail.setTextSize(11.5f);
            detail.setTextColor(TEXT_SECONDARY);
            detail.setPadding(0, dp(c, 2), 0, 0);
            detail.setTextDirection(textDir(c));
            detail.setGravity(Gravity.START);
            addView(detail);
        }

        void setData(int dotColor, String main, String sub) {
            Context c = getContext();
            int bg;
            int rim;
            int valColor;
            if (dotColor == STATE_ACTIVE) {
                bg = 0xE60F221A;
                rim = 0x8034D399;
                valColor = 0xFF6EE7B7;
            } else if (dotColor == STATE_DANGER) {
                bg = 0xE6281214;
                rim = 0x99F87171;
                valColor = 0xFFFCA5A5;
            } else if (dotColor == STATE_WARN) {
                bg = 0xE6261A0B;
                rim = 0x80F59E0B;
                valColor = 0xFFFCD34D;
            } else if (dotColor == STATE_IDLE) {
                bg = 0xE6181B20;
                rim = 0x5594A3B8;
                valColor = 0xFFCBD5E1;
            } else {
                bg = CARD_INSET;
                rim = CARD_RIM_SUBTLE;
                valColor = TEXT_PRIMARY;
            }
            setBackground(pill(bg, dp(c, 14), Math.max(1, dp(c, 1.2f)), rim));
            dot.setBackground(pill(dotColor, dp(c, 4), 0, 0));
            value.setTextColor(valColor);
            value.setText(main);
            detail.setText(sub);
            detail.setVisibility(sub == null || sub.isEmpty() ? GONE : VISIBLE);
        }
    }

    /** Numbered non-focusable editorial setup step card with Forged Gold numeral ring. */
    static final class StepCard extends LinearLayout {
        StepCard(Context c, String num, String heading, String body) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setLayoutDirection(layoutDir(c));
            int hp = dp(c, 18), vp = dp(c, 9);
            setPadding(hp, vp, hp, vp);
            setBackground(pill(CARD_INSET, dp(c, 14), Math.max(1, dp(c, 1)), CARD_RIM_SUBTLE));

            TextView badge = new TextView(c);
            badge.setText(num);
            badge.setTextSize(13);
            badge.setTypeface(displaySerif());
            badge.setTextColor(SIGNAL_GOLD_LIGHT);
            badge.setGravity(Gravity.CENTER);
            int sz = dp(c, 32);
            badge.setBackground(pill(BG_MID, sz / 2f, Math.max(1, dp(c, 1.2f)), CARD_RIM_GOLD));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(sz, sz);
            blp.setMarginEnd(dp(c, 14));
            addView(badge, blp);

            LinearLayout col = new LinearLayout(c);
            col.setOrientation(VERTICAL);
            col.setGravity(Gravity.START);

            TextView h = new TextView(c);
            h.setText(heading);
            h.setTextSize(15);
            h.setTypeface(bodyMedium(true));
            h.setTextColor(TEXT_PRIMARY);
            h.setTextDirection(textDir(c));
            h.setGravity(Gravity.START);
            col.addView(h);

            TextView b = new TextView(c);
            b.setText(body);
            b.setTextSize(12);
            b.setTextColor(TEXT_SECONDARY);
            b.setTextDirection(textDir(c));
            b.setGravity(Gravity.START);
            b.setPadding(0, dp(c, 2), 0, 0);
            col.addView(b);

            addView(col, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    /** Scroll-focusable read-only editorial card (for CreditsActivity) with quiet Forged Gold rim on focus. */
    static final class CreditCard extends LinearLayout {
        private final float radiusPx;
        private final int rimPx;

        CreditCard(Context c, String heading, String body) {
            super(c);
            this.radiusPx = dp(c, 13);
            this.rimPx = Math.max(1, dp(c, 1));
            setOrientation(VERTICAL);
            setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            setFocusable(true);
            setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10));

            TextView name = new TextView(c);
            name.setText(heading);
            name.setTextSize(14);
            name.setTypeface(bodyMedium(true));
            name.setTextColor(TEXT_PRIMARY);
            name.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            name.setTextDirection(View.TEXT_DIRECTION_LTR);
            name.setGravity(Gravity.START);
            addView(name);

            TextView desc = new TextView(c);
            desc.setText(body);
            desc.setTextSize(12);
            desc.setTextColor(TEXT_SECONDARY);
            desc.setPadding(0, dp(c, 2), 0, 0);
            desc.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            desc.setTextDirection(View.TEXT_DIRECTION_LTR);
            desc.setGravity(Gravity.START);
            addView(desc);

            setOnFocusChangeListener((v, focused) -> updateFocus(focused));
            updateFocus(false);
        }

        private void updateFocus(boolean focused) {
            if (focused) {
                setBackground(pill(CARD_QUIET_FOCUS, radiusPx, Math.max(2, dp(getContext(), 1.5f)), SIGNAL_GOLD));
            } else {
                setBackground(pill(CARD_INSET, radiusPx, rimPx, CARD_RIM_SUBTLE));
            }
        }
    }

    /** Launch a sub-activity with a subtle smooth cross-fade transition. */
    @SuppressWarnings("deprecation")
    static void openActivity(Activity from, Intent intent) {
        from.startActivity(intent);
        from.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    /** Compact brand "TV" pill tag matching the website header. */
    static TextView brandTag(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(9.5f);
        tv.setTypeface(bodyMedium(true));
        tv.setTextColor(SIGNAL_GOLD_LIGHT);
        tv.setLetterSpacing(0.14f);
        tv.setPadding(dp(c, 7), dp(c, 2), dp(c, 7), dp(c, 2));
        tv.setBackground(pill(0x1AE3B352, dp(c, 99), Math.max(1, dp(c, 1)), 0x5CE3B352));
        return tv;
    }

    /**
     * Centered infinite-looping 3-slot language wheel (Espresso & Forged Gold):
     *   ‹   [prev dim]   [ ACTIVE CENTER ]   [next dim]   ›
     * Pressing D-pad Left/Right or OK spins smoothly through العربية ↔ English ↔ Auto.
     */
    static final class LangWheel extends LinearLayout {
        interface Listener { void onStep(int delta); }

        private final TextView leftArrow;
        private final TextView prevLabel;
        private final TextView centerLabel;
        private final TextView nextLabel;
        private final TextView rightArrow;
        private final Listener listener;
        private final int rimPx;

        LangWheel(Context c, Listener onStep) {
            super(c);
            this.listener = onStep;
            this.rimPx = Math.max(1, dp(c, 1));

            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            setFocusable(true);
            setFocusableInTouchMode(false);
            setClickable(true);
            setPadding(dp(c, 8), dp(c, 4), dp(c, 8), dp(c, 4));

            leftArrow = arrowView(c, "‹");
            addView(leftArrow);

            prevLabel = sideSlotView(c);
            addView(prevLabel);

            centerLabel = new TextView(c);
            centerLabel.setTextSize(12f);
            centerLabel.setTypeface(bodyMedium(true));
            centerLabel.setSingleLine(true);
            centerLabel.setGravity(Gravity.CENTER);
            centerLabel.setPadding(dp(c, 13), dp(c, 4.5f), dp(c, 13), dp(c, 4.5f));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(c, 4);
            clp.rightMargin = dp(c, 4);
            addView(centerLabel, clp);

            nextLabel = sideSlotView(c);
            addView(nextLabel);

            rightArrow = arrowView(c, "›");
            addView(rightArrow);

            setOnClickListener(v -> { if (listener != null) listener.onStep(1); });
            setOnFocusChangeListener((v, focused) -> updateStyle(focused, true));
            refreshLabels(c);
            updateStyle(false, false);
        }

        private TextView arrowView(Context c, String glyph) {
            TextView tv = new TextView(c);
            tv.setText("\u200E" + glyph);
            tv.setTextDirection(View.TEXT_DIRECTION_LTR);
            tv.setTextSize(16f);
            tv.setTypeface(bodyMedium(true));
            tv.setPadding(dp(c, 5), 0, dp(c, 5), 0);
            return tv;
        }

        private TextView sideSlotView(Context c) {
            TextView tv = new TextView(c);
            tv.setTextSize(10.5f);
            tv.setTypeface(bodyMedium(false));
            tv.setSingleLine(true);
            tv.setGravity(Gravity.CENTER);
            tv.setAlpha(0.42f);
            tv.setTextColor(TEXT_SECONDARY);
            tv.setPadding(dp(c, 6), dp(c, 2), dp(c, 6), dp(c, 2));
            return tv;
        }

        void refreshLabels(Context c) {
            int idx = Lang.modeIndex(c);
            prevLabel.setText(Lang.shortLabel(c, Lang.modeAt(idx - 1)));
            centerLabel.setText(Lang.shortLabel(c, Lang.modeAt(idx)));
            nextLabel.setText(Lang.shortLabel(c, Lang.modeAt(idx + 1)));
        }

        private void updateStyle(boolean focused, boolean animate) {
            Context c = getContext();
            if (focused) {
                setBackground(pill(0xF21B140E, dp(c, 99), Math.max(2, dp(c, 1.5f)), SIGNAL_GOLD));
                centerLabel.setBackground(goldFocusPill(dp(c, 99), rimPx));
                centerLabel.setTextColor(SIGNAL_INK);
                leftArrow.setTextColor(SIGNAL_GOLD_LIGHT);
                rightArrow.setTextColor(SIGNAL_GOLD_LIGHT);
                prevLabel.setAlpha(0.56f);
                nextLabel.setAlpha(0.56f);
                setElevation(dp(c, 8));
            } else {
                setBackground(pill(0xDE100B08, dp(c, 99), rimPx, CARD_RIM));
                centerLabel.setBackground(pill(0x2EE3B352, dp(c, 99), rimPx, CARD_RIM_GOLD));
                centerLabel.setTextColor(SIGNAL_GOLD_LIGHT);
                leftArrow.setTextColor(TEXT_MUTED);
                rightArrow.setTextColor(TEXT_MUTED);
                prevLabel.setAlpha(0.38f);
                nextLabel.setAlpha(0.38f);
                setElevation(0);
            }
            float sc = focused ? 1.04f : 1.0f;
            if (animate) {
                animate().scaleX(sc).scaleY(sc).setDuration(140).start();
            } else {
                setScaleX(sc);
                setScaleY(sc);
            }
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (listener != null) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    listener.onStep(-1);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    listener.onStep(1);
                    return true;
                }
            }
            return super.onKeyDown(keyCode, event);
        }
    }

    /**
     * Smooth Gliding Forged-Gold Pill Window Dock (matches the website's App-Window Dock).
     * D-pad Left/Right moves between tabs and immediately glides the gold pill & active window.
     */
    static final class WindowDock extends FrameLayout {
        interface Listener { void onSelect(int index); }

        private final View pill;
        private final LinearLayout row;
        private final TextView[] tabViews;
        private final Listener listener;
        private final int padPx;
        private int selectedIndex;
        private int focusedIndex = -1;
        private ValueAnimator pillAnim;

        WindowDock(Context c, String[] labels, int initialIndex, Listener onSelect) {
            super(c);
            this.listener = onSelect;
            this.selectedIndex = Math.max(0, Math.min(labels.length - 1, initialIndex));
            this.padPx = dp(c, 4);
            int rimPx = Math.max(1, dp(c, 1));

            setLayoutDirection(layoutDir(c));
            setPadding(padPx, padPx, padPx, padPx);
            setClipChildren(false);
            setClipToPadding(false);
            setBackground(pill(0xE8130E0A, dp(c, 99), rimPx, 0x3DE3B352));

            pill = new View(c);
            pill.setBackground(goldFocusPill(dp(c, 99), rimPx));
            pill.setVisibility(INVISIBLE);
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                    dp(c, 90), LayoutParams.MATCH_PARENT, Gravity.LEFT | Gravity.TOP);
            addView(pill, plp);

            row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setLayoutDirection(layoutDir(c));
            addView(row, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

            tabViews = new TextView[labels.length];
            int hp = dp(c, 22);
            int vp = dp(c, 8);
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView tv = new TextView(c);
                tv.setId(View.generateViewId());
                tv.setText(labels[i]);
                tv.setTextSize(13f);
                tv.setTypeface(bodyMedium(true));
                tv.setSingleLine(true);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(hp, vp, hp, vp);
                tv.setFocusable(true);
                tv.setFocusableInTouchMode(false);
                tv.setClickable(true);
                tv.setOnClickListener(v -> selectTab(idx, true));
                tv.setOnFocusChangeListener((v, hasFocus) -> {
                    if (hasFocus) {
                        focusedIndex = idx;
                        if (selectedIndex != idx) {
                            selectTab(idx, true);
                        } else {
                            updateTabColors();
                            updatePillVisual();
                        }
                    } else if (focusedIndex == idx) {
                        focusedIndex = -1;
                        updateTabColors();
                        updatePillVisual();
                    }
                });
                row.addView(tv, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
                tabViews[i] = tv;
            }

            updateTabColors();
            post(() -> snapPillTo(selectedIndex, false));
        }

        int getSelectedIndex() { return selectedIndex; }

        View getTabView(int index) {
            return (index >= 0 && index < tabViews.length) ? tabViews[index] : tabViews[0];
        }

        void setUpDownTargets(int upId, int downId) {
            for (TextView tv : tabViews) {
                if (upId != View.NO_ID) tv.setNextFocusUpId(upId);
                if (downId != View.NO_ID) tv.setNextFocusDownId(downId);
            }
        }

        void selectTab(int index, boolean animate) {
            if (index < 0 || index >= tabViews.length) return;
            boolean changed = (selectedIndex != index);
            selectedIndex = index;
            updateTabColors();
            updatePillVisual();
            snapPillTo(index, animate);
            if (changed && listener != null) listener.onSelect(index);
        }

        private void updateTabColors() {
            boolean dockFocused = focusedIndex >= 0;
            for (int i = 0; i < tabViews.length; i++) {
                boolean active = (i == selectedIndex);
                if (active) {
                    tabViews[i].setTextColor(dockFocused ? SIGNAL_INK : SIGNAL_GOLD_LIGHT);
                } else {
                    tabViews[i].setTextColor(TEXT_SECONDARY);
                }
            }
        }

        private void updatePillVisual() {
            Context c = getContext();
            int rimPx = Math.max(1, dp(c, 1));
            boolean dockFocused = focusedIndex >= 0;
            if (dockFocused) {
                pill.setBackground(goldFocusPill(dp(c, 99), rimPx));
                setBackground(pill(0xF217110C, dp(c, 99), Math.max(2, dp(c, 1.3f)), SIGNAL_GOLD));
                setElevation(dp(c, 6));
            } else {
                pill.setBackground(pill(0x2EE3B352, dp(c, 99), rimPx, CARD_RIM_GOLD));
                setBackground(pill(0xE8130E0A, dp(c, 99), rimPx, 0x3DE3B352));
                setElevation(0);
            }
        }

        private void snapPillTo(int index, boolean animate) {
            TextView target = tabViews[index];
            int targetW = target.getWidth();
            int targetH = target.getHeight();
            if (targetW <= 0 || targetH <= 0) {
                post(() -> snapPillTo(index, false));
                return;
            }
            float targetX = target.getLeft();
            if (pill.getVisibility() != VISIBLE || !animate) {
                if (pillAnim != null) pillAnim.cancel();
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pill.getLayoutParams();
                lp.width = targetW;
                lp.height = targetH;
                pill.setLayoutParams(lp);
                pill.setTranslationX(targetX);
                pill.setVisibility(VISIBLE);
                updatePillVisual();
                return;
            }
            if (pillAnim != null) pillAnim.cancel();
            final float startX = pill.getTranslationX();
            final int startW = pill.getWidth();
            pillAnim = ValueAnimator.ofFloat(0f, 1f);
            pillAnim.setDuration(240);
            pillAnim.setInterpolator(new DecelerateInterpolator(2f));
            pillAnim.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                pill.setTranslationX(startX + (targetX - startX) * f);
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pill.getLayoutParams();
                lp.width = Math.round(startW + (targetW - startW) * f);
                lp.height = targetH;
                pill.setLayoutParams(lp);
            });
            pillAnim.start();
        }
    }

    /**
     * Compact 2x2 / action-bar focusable editorial tile (for Tools & Set Up windows).
     * Lifts cleanly into Forged Gold on D-pad focus with crisp hierarchy & zero scroll bloat.
     */
    static final class TileCard extends LinearLayout {
        final TextView badge;
        final TextView title;
        final TextView subtitle;
        private final float radiusPx;
        private final int rimPx;
        private final boolean accentRest;

        TileCard(Context c, String eyebrowText, String titleText, String subtitleText, boolean accentRest) {
            super(c);
            this.accentRest = accentRest;
            this.radiusPx = dp(c, 14);
            this.rimPx = Math.max(1, dp(c, 1));

            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            setLayoutDirection(layoutDir(c));
            setFocusable(true);
            setFocusableInTouchMode(false);
            setClickable(true);
            setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));

            badge = new TextView(c);
            if (eyebrowText != null && !eyebrowText.isEmpty()) {
                badge.setText(Lang.isArabic(c) ? eyebrowText : eyebrowText.toUpperCase(java.util.Locale.US));
                badge.setTextSize(9.5f);
                badge.setTypeface(bodyMedium(true));
                badge.setTextDirection(textDir(c));
                if (!Lang.isArabic(c)) badge.setLetterSpacing(0.12f);
                badge.setPadding(0, 0, 0, dp(c, 2));
                addView(badge);
            } else {
                badge.setVisibility(GONE);
            }

            title = new TextView(c);
            title.setText(titleText);
            title.setTextSize(14.5f);
            title.setTypeface(bodyMedium(true));
            title.setTextDirection(textDir(c));
            title.setGravity(Gravity.START);
            addView(title);

            subtitle = new TextView(c);
            subtitle.setText(subtitleText);
            subtitle.setTextSize(11.2f);
            subtitle.setTextDirection(textDir(c));
            subtitle.setGravity(Gravity.START);
            subtitle.setPadding(0, dp(c, 2), 0, 0);
            if (subtitleText == null || subtitleText.isEmpty()) subtitle.setVisibility(GONE);
            addView(subtitle);

            setOnFocusChangeListener((v, focused) -> updateFocusVisual(focused, true));
            updateFocusVisual(false, false);
        }

        void setSubtitleText(String s) {
            subtitle.setText(s);
            subtitle.setVisibility(s == null || s.isEmpty() ? GONE : VISIBLE);
        }

        void setBadgeText(String s) {
            if (s == null || s.isEmpty()) {
                badge.setVisibility(GONE);
                return;
            }
            badge.setText(Lang.isArabic(getContext()) ? s : s.toUpperCase(java.util.Locale.US));
            badge.setVisibility(VISIBLE);
        }

        private void updateFocusVisual(boolean focused, boolean animate) {
            if (focused) {
                setBackground(goldFocusPill(radiusPx, rimPx));
                badge.setTextColor(SIGNAL_INK_SUB);
                title.setTextColor(SIGNAL_INK);
                subtitle.setTextColor(SIGNAL_INK_SUB);
                setElevation(dp(getContext(), 9));
            } else {
                setBackground(pill(
                        accentRest ? CARD_HERO_REST : CARD_REST,
                        radiusPx, rimPx,
                        accentRest ? CARD_RIM_GOLD : CARD_RIM));
                badge.setTextColor(accentRest ? SIGNAL_GOLD_LIGHT : TEXT_MUTED);
                title.setTextColor(TEXT_PRIMARY);
                subtitle.setTextColor(TEXT_SECONDARY);
                setElevation(0);
            }
            float sc = focused ? 1.025f : 1.0f;
            if (animate) {
                animate().scaleX(sc).scaleY(sc).setDuration(140).start();
            } else {
                setScaleX(sc);
                setScaleY(sc);
            }
        }
    }
}
