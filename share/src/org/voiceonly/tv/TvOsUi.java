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
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Editorial Living-Room TV UI kit (Madinah Dusk — Warm Desert Clay & Deep Cypress Olive).
 * Matches musicfilter.org (100% pure Android views, zero blur shaders, silky on 1.5 GB TVs):
 *   1. Three overlapping Z-planes: Madinah Dusk stage + subtle 8-point star geometry + serif watermark
 *   2. Warm Travertine Paper + ONE Signal Color: Deep Cypress Olive (#1D503D) strictly means "Focused / Tap This"
 *   3. Extreme typographic scale: Editorial serif headlines + crisp tracked micro-eyebrows
 */
final class TvOsUi {
    // ---- Madinah Dusk Warm Desert Clay & Travertine Paper Hierarchy ----
    static final int BG_TOP = 0xFFCCC0AB;
    static final int BG_MID = 0xFFC5B8A2;
    static final int BG_BOT = 0xFFB8AA93;

    static final int CARD_REST = 0xF0D4C8B4;
    static final int CARD_HERO_REST = 0xF5D9CEBC;
    static final int CARD_INSET = 0xCEB8AA93;
    static final int CARD_QUIET_FOCUS = 0xFCE0D6C4;
    static final int CARD_RIM = 0x33221A10;          // rgba(34, 26, 16, 0.20)
    static final int CARD_RIM_SUBTLE = 0x26221A10;   // rgba(34, 26, 16, 0.15)
    static final int CARD_RIM_GOLD = 0x6B8C6620;     // Antique Burnished Gold hairline
    static final int RULE_LINE = 0x2E221A10;

    // ---- ONE Signal Color: Deep Cypress Olive ("Tap This" & Focused) ----
    static final int SIGNAL_GOLD = 0xFF1D503D;       // Primary Cypress Olive
    static final int SIGNAL_GOLD_LIGHT = 0xFF27684F; // Luminous top olive edge
    static final int SIGNAL_GOLD_DEEP = 0xFF143A2C;  // Deep cypress edge
    static final int SIGNAL_INK = 0xFFF7F3EA;        // Crisp Parchment Ivory on Olive focus
    static final int SIGNAL_INK_SUB = 0xFFD8E4DE;    // Soft sage-ivory subtitle on Olive focus

    // ---- Deep Espresso Ink Scale (high-contrast on warm dusk clay — WCAG AA) ----
    static final int TEXT_PRIMARY = 0xFF191510;      // Deep Espresso Ink
    static final int TEXT_SECONDARY = 0xFF3F362A;    // Warm Umber
    static final int TEXT_MUTED = 0xFF4F4437;        // Quiet Stone (4.86:1 on bg, 5.61:1 on card)
    static final int TEXT_DARK_PRIMARY = SIGNAL_INK;
    static final int TEXT_DARK_SECONDARY = SIGNAL_INK_SUB;

    // ---- Distinct Living-Room Status Tones (high-contrast on warm dusk clay at 3 m) ----
    static final int STATE_ACTIVE = 0xFF157347;      // Rich Emerald Green: Connected / Working / Compatible
    static final int STATE_WARN = 0xFFB45309;        // Rich Burnt Amber: Connecting / Waiting / DRM Paused
    static final int STATE_DANGER = 0xFFB91C1C;      // Rich Terracotta Crimson: Not Working / Error / Blocked
    static final int STATE_IDLE = 0xFF57534E;        // Warm Stone Slate: Turned Off / Idle

    // ---- Switch Track Surfaces ----
    static final int SWITCH_OFF_DARK = 0xFFA89B84;
    static final int SWITCH_OFF_ON_GOLD = 0x550C241B;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int contentWidthPx(Context c, int maxDp, int minPadDp) {
        return Math.max(dp(c, 320), Math.min(dp(c, maxDp),
                c.getResources().getDisplayMetrics().widthPixels - dp(c, minPadDp) * 2));
    }

    static AlertDialog.Builder dialogBuilder(Activity a) {
        return new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    static void applyDialogDirection(AlertDialog d, Context c) {
        if (d == null || d.getWindow() == null) return;
        View decor = d.getWindow().getDecorView();
        if (decor != null) decor.setLayoutDirection(layoutDir(c));
    }

    static int layoutDir(Context c) {
        return Lang.isRtl(c) ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
    }

    static int textDir(Context c) {
        return Lang.isRtl(c) ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR;
    }

    static Typeface displaySerif() {
        return Typeface.create("serif", Typeface.BOLD);
    }

    static Typeface bodyMedium(boolean bold) {
        return Typeface.create("sans-serif-medium", bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    /** Plane 1: Madinah Dusk clay backdrop with warm antique-gold keylight & whisper-quiet 8-point geometry. */
    static Drawable espressoStageBg() {
        return new Drawable() {
            private final Paint basePaint = new Paint();
            private final Paint glowPaint = new Paint();
            private final Paint patPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private int lastW = -1, lastH = -1;

            private void ensureShaders(Rect b) {
                int w = b.width(), h = b.height();
                if (w <= 0 || h <= 0 || (w == lastW && h == lastH)) return;
                lastW = w;
                lastH = h;
                basePaint.setShader(new LinearGradient(
                        0, 0, 0, h,
                        new int[]{BG_TOP, BG_MID, BG_BOT},
                        new float[]{0f, 0.42f, 1f},
                        Shader.TileMode.CLAMP));
                glowPaint.setShader(new RadialGradient(
                        w * 0.5f, h * 0.04f, Math.max(w * 0.62f, 1f),
                        new int[]{0x249A7226, 0x121D503D, 0x00000000},
                        new float[]{0f, 0.55f, 1f},
                        Shader.TileMode.CLAMP));
                patPaint.setStyle(Paint.Style.STROKE);
                patPaint.setStrokeWidth(Math.max(1f, w / 1280f));
                patPaint.setColor(0x138C6620);
            }

            @Override public void draw(Canvas canvas) {
                Rect b = getBounds();
                ensureShaders(b);
                canvas.drawRect(b, basePaint);
                canvas.drawRect(b, glowPaint);
                // Subtle architectural 8-point star lattice across top half
                int w = b.width(), h = b.height();
                float step = Math.max(72f, w / 14f);
                float r = step * 0.36f;
                float rIn = step * 0.13f;
                int maxY = (int) (h * 0.72f);
                for (float cy = step * 0.5f; cy < maxY; cy += step) {
                    for (float cx = step * 0.5f; cx < w + step; cx += step) {
                        canvas.drawLine(cx, cy - r, cx + rIn, cy - rIn, patPaint);
                        canvas.drawLine(cx + rIn, cy - rIn, cx + r, cy, patPaint);
                        canvas.drawLine(cx + r, cy, cx + rIn, cy + rIn, patPaint);
                        canvas.drawLine(cx + rIn, cy + rIn, cx, cy + r, patPaint);
                        canvas.drawLine(cx, cy + r, cx - rIn, cy + rIn, patPaint);
                        canvas.drawLine(cx - rIn, cy + rIn, cx - r, cy, patPaint);
                        canvas.drawLine(cx - r, cy, cx - rIn, cy - rIn, patPaint);
                        canvas.drawLine(cx - rIn, cy - rIn, cx, cy - r, patPaint);
                    }
                }
            }

            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        };
    }

    /**
     * Wraps a screen's foreground ScrollView/content inside our 3-plane stage:
     *   Plane 1: Madinah Dusk clay gradient + antique-gold glow + 8-point geometry + faint serif watermark
     *   Plane 2 & 3: Foreground content cleanly overlaid
     */
    static FrameLayout stageRoot(Context c, View foreground) {
        FrameLayout outer = new FrameLayout(c);
        outer.setBackground(espressoStageBg());
        outer.setLayoutDirection(layoutDir(c));
        outer.setClipChildren(false);
        outer.setClipToPadding(false);
        if (foreground instanceof android.view.ViewGroup) {
            android.view.ViewGroup fg = (android.view.ViewGroup) foreground;
            fg.setClipChildren(false);
            fg.setClipToPadding(false);
            for (int i = 0; i < fg.getChildCount(); i++) {
                View ch = fg.getChildAt(i);
                if (ch instanceof android.view.ViewGroup) {
                    ((android.view.ViewGroup) ch).setClipChildren(false);
                    ((android.view.ViewGroup) ch).setClipToPadding(false);
                }
            }
        }

        outer.addView(foreground, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return outer;
    }

    /** Crisp micro-eyebrow label (extreme scale contrast above editorial serif titles). */
    static TextView eyebrow(Context c, String text, boolean goldTint) {
        TextView tv = new TextView(c);
        boolean uc = Lang.usesUppercase(c);
        tv.setText(uc ? text.toUpperCase(java.util.Locale.US) : text);
        tv.setTextSize(10.5f);
        tv.setTypeface(bodyMedium(true));
        tv.setTextColor(goldTint ? SIGNAL_GOLD_LIGHT : TEXT_MUTED);
        tv.setLayoutDirection(layoutDir(c));
        tv.setTextDirection(textDir(c));
        tv.setGravity(Gravity.START);
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        if (uc) tv.setLetterSpacing(0.14f);
        return tv;
    }

    /** Large Roman editorial serif display title in Parchment Ivory. */
    static TextView editorialTitle(Context c, String text, float sizeSp) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTypeface(displaySerif());
        tv.setTextColor(TEXT_PRIMARY);
        tv.setLayoutDirection(layoutDir(c));
        tv.setTextDirection(textDir(c));
        tv.setGravity(Gravity.START);
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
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

    /** Deep Cypress Olive focused card gradient with subtle antique-gold rim. */
    static GradientDrawable goldFocusPill(float radiusPx, int strokeWidthPx) {
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{SIGNAL_GOLD_LIGHT, SIGNAL_GOLD, SIGNAL_GOLD_DEEP});
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) gd.setStroke(strokeWidthPx, 0x88E5BB5F);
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
            // Always position thumb using deterministic LTR coordinates so RTL switching never misplaces it.
            setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    thumbSz, thumbSz, Gravity.CENTER_VERTICAL | Gravity.LEFT);
            lp.leftMargin = pad;
            addView(thumb, lp);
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
                    // Warm Forged-Gold ON track + Deep Olive thumb on focused Cypress Olive card
                    setBackground(pill(0xFFE3B85B, trackH / 2f, 0, 0));
                    thumb.setBackground(pill(SIGNAL_GOLD_DEEP, thumbSz / 2f, 0, 0));
                } else {
                    // Translucent deep-olive track + parchment thumb when OFF on focused card
                    setBackground(pill(SWITCH_OFF_ON_GOLD, trackH / 2f, strokePx, 0x80F7F3EA));
                    thumb.setBackground(pill(0xFFE6DEC9, thumbSz / 2f, 0, 0));
                }
            } else {
                if (checked) {
                    // Rich Emerald Green track when ON at rest + Parchment Ivory thumb
                    setBackground(pill(STATE_ACTIVE, trackH / 2f, 0, 0));
                    thumb.setBackground(pill(SIGNAL_INK, thumbSz / 2f, 0, 0));
                } else {
                    // Warm stone track + cream thumb when OFF at rest
                    setBackground(pill(SWITCH_OFF_DARK, trackH / 2f, strokePx, 0x663F362A));
                    thumb.setBackground(pill(0xFFF3EDE0, thumbSz / 2f, 0, 0));
                }
            }
            float travel = trackW - thumbSz - pad * 2;
            boolean rtl = Lang.isRtl(getContext());
            // LTR: OFF=left(0), ON=right(travel). RTL: OFF=right(travel), ON=left(0).
            float tx = (checked != rtl) ? travel : 0f;
            if (animate) {
                thumb.animate().cancel();
                thumb.animate()
                        .translationX(tx)
                        .setDuration(140)
                        .setInterpolator(new OvershootInterpolator(1.35f))
                        .start();
                animate().cancel();
                animate().scaleX(1.07f).scaleY(1.07f).setDuration(85)
                        .withEndAction(() -> animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                        .start();
            } else {
                thumb.animate().cancel();
                thumb.setTranslationX(tx);
                animate().cancel();
                setScaleX(1f);
                setScaleY(1f);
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
            boolean rtl = Lang.isRtl(c);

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
            textCol.setLayoutDirection(layoutDir(c));
            textCol.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            colLp.setMarginEnd(dp(c, 16));

            title = new TextView(c);
            title.setText(titleText);
            title.setTextSize(heroStyle ? 20 : 15.5f);
            title.setTypeface(heroStyle ? displaySerif() : bodyMedium(false));
            title.setTextDirection(textDir(c));
            title.setGravity(Gravity.START);
            textCol.addView(title, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

            subtitle = new TextView(c);
            subtitle.setText(subtitleText);
            subtitle.setTextSize(heroStyle ? 12.5f : 11.5f);
            subtitle.setTextDirection(textDir(c));
            subtitle.setGravity(Gravity.START);
            subtitle.setPadding(0, dp(c, 2), 0, 0);
            if (subtitleText == null || subtitleText.isEmpty()) subtitle.setVisibility(GONE);
            textCol.addView(subtitle, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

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

        /** Instant tactile press-confirm pulse (<160ms) when toggled via TV remote OK. */
        void pulseConfirm() {
            float rest = isFocused() ? 1.015f : 1.0f;
            float press = rest * 0.985f;
            animate().cancel();
            setScaleX(press);
            setScaleY(press);
            animate().scaleX(rest).scaleY(rest).setDuration(150)
                    .setInterpolator(new OvershootInterpolator(1.6f))
                    .start();
        }

        private void updateFocusVisual(boolean focused, boolean animate) {
            if (focused) {
                setBackground(goldFocusPill(radiusPx, Math.max(2, dp(getContext(), 1.8f))));
                title.setTextColor(SIGNAL_INK);
                subtitle.setTextColor(SIGNAL_INK_SUB);
                if (chevron != null) chevron.setTextColor(SIGNAL_INK);
                if (toggle != null) toggle.setOnGoldFocus(true);
                setElevation(dp(getContext(), hero ? 10 : 8));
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
            float sc = focused ? 1.015f : 1.0f;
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
        private int lastDotColor = 0;
        private boolean hasStatus = false;

        StatusBadge(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            setLayoutDirection(layoutDir(c));
            int hp = dp(c, 14), vp = dp(c, 7.5f);
            setPadding(hp, vp, hp, vp);

            dot = new View(c);
            int dsz = dp(c, 8);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
            dlp.setMarginEnd(dp(c, 8));
            addView(dot, dlp);

            label = new TextView(c);
            label.setTextSize(12.5f);
            label.setTypeface(bodyMedium(true));
            label.setTextColor(TEXT_PRIMARY);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setMaxWidth(dp(c, 185));
            label.setTextDirection(textDir(c));
            addView(label);
            setStatus(STATE_WARN, "…");
        }

        void setStatus(int dotColor, String text) {
            Context c = getContext();
            int bg;
            int rim;
            int fg;
            if (dotColor == STATE_ACTIVE) {
                bg = 0xEBD2E3D7;
                rim = 0xB3157347;
                fg = 0xFF0E4D30;
            } else if (dotColor == STATE_DANGER) {
                bg = 0xEBEAD4CF;
                rim = 0xB8B91C1C;
                fg = 0xFF7F1D1D;
            } else if (dotColor == STATE_WARN) {
                bg = 0xEBEADBC2;
                rim = 0xB3B45309;
                fg = 0xFF7C3505;
            } else {
                bg = 0xEBCBC1B0;
                rim = 0x8057534E;
                fg = 0xFF3D3833;
            }
            setBackground(pill(bg, dp(c, 20), Math.max(2, dp(c, 1.3f)), rim));
            dot.setBackground(pill(dotColor, dp(c, 4), 0, 0));
            label.setTextColor(fg);
            label.setText(text);
            if (hasStatus && dotColor != lastDotColor) {
                animate().cancel();
                animate().scaleX(1.06f).scaleY(1.06f).setDuration(90)
                        .withEndAction(() -> animate().scaleX(1f).scaleY(1f).setDuration(140).start())
                        .start();
            }
            lastDotColor = dotColor;
            hasStatus = true;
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
            setGravity(Gravity.START);
            setLayoutDirection(layoutDir(c));
            int hp = dp(c, 18), vp = dp(c, 10);
            setPadding(hp, vp, hp, vp);
            setBackground(pill(CARD_INSET, dp(c, 14), Math.max(1, dp(c, 1)), CARD_RIM_SUBTLE));

            LinearLayout top = new LinearLayout(c);
            top.setOrientation(HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            top.setLayoutDirection(layoutDir(c));

            dot = new View(c);
            int dsz = dp(c, 7.5f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
            dlp.setMarginEnd(dp(c, 7));
            top.addView(dot, dlp);

            title = new TextView(c);
            boolean uc = Lang.usesUppercase(c);
            title.setText(uc ? heading.toUpperCase(java.util.Locale.US) : heading);
            title.setTextSize(10.5f);
            title.setTypeface(bodyMedium(true));
            title.setTextColor(TEXT_MUTED);
            title.setTextDirection(textDir(c));
            title.setGravity(Gravity.START);
            if (uc) title.setLetterSpacing(0.10f);
            top.addView(title, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
            addView(top, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

            value = new TextView(c);
            value.setTextSize(17);
            value.setTypeface(displaySerif());
            value.setTextColor(TEXT_PRIMARY);
            value.setPadding(0, dp(c, 3), 0, 0);
            value.setTextDirection(textDir(c));
            value.setGravity(Gravity.START);
            addView(value, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

            detail = new TextView(c);
            detail.setTextSize(11.5f);
            detail.setTextColor(TEXT_SECONDARY);
            detail.setPadding(0, dp(c, 2), 0, 0);
            detail.setTextDirection(textDir(c));
            detail.setGravity(Gravity.START);
            addView(detail, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }

        void setData(int dotColor, String main, String sub) {
            Context c = getContext();
            int bg;
            int rim;
            int valColor;
            if (dotColor == STATE_ACTIVE) {
                bg = 0xE6CFDFD3;
                rim = 0x88157347;
                valColor = 0xFF0E4D30;
            } else if (dotColor == STATE_DANGER) {
                bg = 0xE6E7CFC9;
                rim = 0x99B91C1C;
                valColor = 0xFF7F1D1D;
            } else if (dotColor == STATE_WARN) {
                bg = 0xE6E7D7BC;
                rim = 0x88B45309;
                valColor = 0xFF7C3505;
            } else if (dotColor == STATE_IDLE) {
                bg = 0xE6C9BFAE;
                rim = 0x6657534E;
                valColor = 0xFF3D3833;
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
            setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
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
            col.setLayoutDirection(layoutDir(c));
            col.setGravity(Gravity.START);

            TextView h = new TextView(c);
            h.setText(heading);
            h.setTextSize(15);
            h.setTypeface(bodyMedium(true));
            h.setTextColor(TEXT_PRIMARY);
            h.setTextDirection(textDir(c));
            h.setGravity(Gravity.START);
            col.addView(h, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

            TextView b = new TextView(c);
            b.setText(body);
            b.setTextSize(12);
            b.setTextColor(TEXT_SECONDARY);
            b.setTextDirection(textDir(c));
            b.setGravity(Gravity.START);
            b.setPadding(0, dp(c, 2), 0, 0);
            col.addView(b, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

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
        tv.setTextColor(0xFF7C5818);
        tv.setLetterSpacing(0.14f);
        tv.setPadding(dp(c, 7), dp(c, 2), dp(c, 7), dp(c, 2));
        tv.setBackground(pill(0x1F8C6620, dp(c, 99), Math.max(1, dp(c, 1)), 0x668C6620));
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
            centerLabel.setEllipsize(TextUtils.TruncateAt.END);
            centerLabel.setMinWidth(dp(c, 74));
            centerLabel.setMaxWidth(dp(c, 108));
            centerLabel.setGravity(Gravity.CENTER);
            centerLabel.setPadding(dp(c, 11), dp(c, 4.5f), dp(c, 11), dp(c, 4.5f));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(c, 3);
            clp.rightMargin = dp(c, 3);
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
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setMaxWidth(dp(c, 74));
            tv.setGravity(Gravity.CENTER);
            tv.setAlpha(0.42f);
            tv.setTextColor(TEXT_SECONDARY);
            tv.setPadding(dp(c, 4), dp(c, 2), dp(c, 4), dp(c, 2));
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
                setBackground(pill(0xF5D9CEBC, dp(c, 99), Math.max(2, dp(c, 1.8f)), 0xFF8C6620));
                centerLabel.setBackground(goldFocusPill(dp(c, 99), rimPx));
                centerLabel.setTextColor(SIGNAL_INK);
                leftArrow.setTextColor(SIGNAL_GOLD);
                rightArrow.setTextColor(SIGNAL_GOLD);
                prevLabel.setAlpha(0.68f);
                nextLabel.setAlpha(0.68f);
                setElevation(dp(c, 8));
            } else {
                setBackground(pill(0xE8B9AC96, dp(c, 99), rimPx, CARD_RIM));
                centerLabel.setBackground(pill(0x261D503D, dp(c, 99), rimPx, 0x551D503D));
                centerLabel.setTextColor(SIGNAL_GOLD_DEEP);
                leftArrow.setTextColor(TEXT_MUTED);
                rightArrow.setTextColor(TEXT_MUTED);
                prevLabel.setAlpha(0.45f);
                nextLabel.setAlpha(0.45f);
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
            setBackground(pill(0xE8D1C6B2, dp(c, 99), rimPx, CARD_RIM));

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
            int hp = dp(c, 18);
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
            row.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or2, ob) -> snapPillTo(selectedIndex, false));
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
                setBackground(pill(0xF5D9CEBC, dp(c, 99), Math.max(2, dp(c, 1.6f)), 0xFF8C6620));
                setElevation(dp(c, 6));
            } else {
                pill.setBackground(pill(0x241D503D, dp(c, 99), rimPx, 0x551D503D));
                setBackground(pill(0xE8D1C6B2, dp(c, 99), rimPx, CARD_RIM));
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
                boolean uc = Lang.usesUppercase(c);
                badge.setText(uc ? eyebrowText.toUpperCase(java.util.Locale.US) : eyebrowText);
                badge.setTextSize(9.5f);
                badge.setTypeface(bodyMedium(true));
                badge.setTextDirection(textDir(c));
                badge.setGravity(Gravity.START);
                if (uc) badge.setLetterSpacing(0.12f);
                badge.setPadding(0, 0, 0, dp(c, 2));
                addView(badge, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            } else {
                badge.setVisibility(GONE);
            }

            title = new TextView(c);
            title.setText(titleText);
            title.setTextSize(14.5f);
            title.setTypeface(bodyMedium(true));
            title.setTextDirection(textDir(c));
            title.setGravity(Gravity.START);
            addView(title, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

            subtitle = new TextView(c);
            subtitle.setText(subtitleText);
            subtitle.setTextSize(11.2f);
            subtitle.setTextDirection(textDir(c));
            subtitle.setGravity(Gravity.START);
            subtitle.setPadding(0, dp(c, 2), 0, 0);
            if (subtitleText == null || subtitleText.isEmpty()) subtitle.setVisibility(GONE);
            addView(subtitle, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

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
            badge.setText(Lang.usesUppercase(getContext()) ? s.toUpperCase(java.util.Locale.US) : s);
            badge.setVisibility(VISIBLE);
        }

        private void updateFocusVisual(boolean focused, boolean animate) {
            if (focused) {
                setBackground(goldFocusPill(radiusPx, Math.max(2, dp(getContext(), 1.8f))));
                badge.setTextColor(SIGNAL_INK_SUB);
                title.setTextColor(SIGNAL_INK);
                subtitle.setTextColor(SIGNAL_INK_SUB);
                setElevation(dp(getContext(), 8));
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
            float sc = focused ? 1.018f : 1.0f;
            if (animate) {
                animate().scaleX(sc).scaleY(sc).setDuration(140).start();
            } else {
                setScaleX(sc);
                setScaleY(sc);
            }
        }
    }
}
