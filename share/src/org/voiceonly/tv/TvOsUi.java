package org.voiceonly.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Lightweight Apple tvOS obsidian UI building blocks (pure Android views, zero blur shaders,
 * silky-smooth on low-RAM Android TVs, bilingual RTL/LTR aware).
 */
final class TvOsUi {
    static final int BG_TOP = 0xFF161820;
    static final int BG_MID = 0xFF0B0C10;
    static final int BG_BOT = 0xFF050507;

    static final int CARD_REST = 0xCC1C1C1E;
    static final int CARD_RIM = 0x26FFFFFF;
    static final int CARD_FOCUS = 0xFFF5F5F7;

    static final int TEXT_PRIMARY = 0xFFF5F5F7;
    static final int TEXT_SECONDARY = 0xFF98989D;
    static final int TEXT_MUTED = 0xFF6E6E73;
    static final int TEXT_DARK_PRIMARY = 0xFF111113;
    static final int TEXT_DARK_SECONDARY = 0xFF48484A;

    static final int APPLE_GREEN = 0xFF34C759;
    static final int APPLE_AMBER = 0xFFFFD60A;
    static final int APPLE_RED = 0xFFFF453A;
    static final int APPLE_BLUE = 0xFF0A84FF;
    static final int SWITCH_OFF_DARK = 0xFF3A3A3C;
    static final int SWITCH_OFF_LIGHT = 0xFFD1D1D6;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int layoutDir(Context c) {
        return Lang.isArabic(c) ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
    }

    static int textDir(Context c) {
        return Lang.isArabic(c) ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR;
    }

    static GradientDrawable obsidianBg() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BG_TOP, BG_MID, BG_BOT});
    }

    static GradientDrawable pill(int color, float radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) gd.setStroke(strokeWidthPx, strokeColor);
        return gd;
    }

    /** Authentic Apple iOS/tvOS animated pill toggle switch (58x34 dp). */
    static final class PillSwitch extends FrameLayout {
        private final View thumb;
        private final int trackW, trackH, thumbSz, pad;
        private boolean checked;
        private boolean onLightSurface;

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
            thumb.setBackground(pill(Color.WHITE, thumbSz / 2f, 0, 0));
            thumb.setElevation(dp(c, 2));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(thumbSz, thumbSz, Gravity.CENTER_VERTICAL | Gravity.START);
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

        void setOnLightSurface(boolean light) {
            if (onLightSurface == light) return;
            onLightSurface = light;
            applyStyle(false);
        }

        private void applyStyle(boolean animate) {
            if (thumb == null) return;
            int trackColor = checked ? APPLE_GREEN : (onLightSurface ? SWITCH_OFF_LIGHT : SWITCH_OFF_DARK);
            setBackground(pill(trackColor, trackH / 2f, 0, 0));
            // In RTL, START is right (off) and moving left is negative X; in LTR, moving right is positive X.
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

    /** Apple tvOS Settings card row: obsidian glass at rest, crisp luminous white pill with scale on D-pad focus. */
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
            this.radiusPx = dp(c, heroStyle ? 20 : 16);
            this.rimPx = Math.max(1, dp(c, 1));
            boolean rtl = Lang.isArabic(c);

            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setLayoutDirection(layoutDir(c));
            setFocusable(true);
            setFocusableInTouchMode(false);
            setClickable(true);
            int hp = dp(c, heroStyle ? 24 : 20);
            int vp = dp(c, heroStyle ? 12 : 9);
            setPadding(hp, vp, hp, vp);

            LinearLayout textCol = new LinearLayout(c);
            textCol.setOrientation(VERTICAL);
            textCol.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            colLp.setMarginEnd(dp(c, 16));

            title = new TextView(c);
            title.setText(titleText);
            title.setTextSize(heroStyle ? 20 : 16);
            title.setTypeface(Typeface.create("sans-serif-medium", heroStyle ? Typeface.BOLD : Typeface.NORMAL));
            title.setTextDirection(textDir(c));
            title.setGravity(Gravity.START);
            textCol.addView(title);

            subtitle = new TextView(c);
            subtitle.setText(subtitleText);
            subtitle.setTextSize(heroStyle ? 13 : 12);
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
                chevron.setTextSize(26);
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
                setBackground(pill(CARD_FOCUS, radiusPx, 0, 0));
                title.setTextColor(TEXT_DARK_PRIMARY);
                subtitle.setTextColor(TEXT_DARK_SECONDARY);
                if (chevron != null) chevron.setTextColor(TEXT_DARK_SECONDARY);
                if (toggle != null) toggle.setOnLightSurface(true);
                setElevation(dp(getContext(), hero ? 10 : 8));
            } else {
                setBackground(pill(CARD_REST, radiusPx, rimPx, CARD_RIM));
                title.setTextColor(TEXT_PRIMARY);
                subtitle.setTextColor(TEXT_SECONDARY);
                if (chevron != null) chevron.setTextColor(TEXT_MUTED);
                if (toggle != null) toggle.setOnLightSurface(false);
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

    /** Compact non-focusable status pill with colored status dot. */
    static final class StatusBadge extends LinearLayout {
        private final View dot;
        private final TextView label;

        StatusBadge(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setLayoutDirection(layoutDir(c));
            int hp = dp(c, 16), vp = dp(c, 8);
            setPadding(hp, vp, hp, vp);
            setBackground(pill(0xB31C1C1E, dp(c, 20), Math.max(1, dp(c, 1)), CARD_RIM));

            dot = new View(c);
            int dsz = dp(c, 9);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
            dlp.setMarginEnd(dp(c, 8));
            addView(dot, dlp);

            label = new TextView(c);
            label.setTextSize(14);
            label.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            label.setTextColor(TEXT_PRIMARY);
            addView(label);
            setStatus(APPLE_AMBER, "…");
        }

        void setStatus(int dotColor, String text) {
            dot.setBackground(pill(dotColor, dp(getContext(), 5), 0, 0));
            label.setText(text);
        }
    }

    /** Small frosted glass info card for telemetry (non-focusable). */
    static final class MetricCard extends LinearLayout {
        final View dot;
        final TextView title;
        final TextView value;
        final TextView detail;

        MetricCard(Context c, String heading) {
            super(c);
            setOrientation(VERTICAL);
            setLayoutDirection(layoutDir(c));
            int hp = dp(c, 18), vp = dp(c, 9);
            setPadding(hp, vp, hp, vp);
            setBackground(pill(0x991C1C1E, dp(c, 15), Math.max(1, dp(c, 1)), 0x1AFFFFFF));

            LinearLayout top = new LinearLayout(c);
            top.setOrientation(HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.setLayoutDirection(layoutDir(c));

            dot = new View(c);
            int dsz = dp(c, 8);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
            dlp.setMarginEnd(dp(c, 7));
            top.addView(dot, dlp);

            title = new TextView(c);
            title.setText(heading);
            title.setTextSize(12);
            title.setTextColor(TEXT_SECONDARY);
            top.addView(title);
            addView(top);

            value = new TextView(c);
            value.setTextSize(16);
            value.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            value.setTextColor(TEXT_PRIMARY);
            value.setPadding(0, dp(c, 3), 0, 0);
            value.setTextDirection(textDir(c));
            value.setGravity(Gravity.START);
            addView(value);

            detail = new TextView(c);
            detail.setTextSize(11);
            detail.setTextColor(TEXT_MUTED);
            detail.setPadding(0, dp(c, 1), 0, 0);
            detail.setTextDirection(textDir(c));
            detail.setGravity(Gravity.START);
            addView(detail);
        }

        void setData(int dotColor, String main, String sub) {
            dot.setBackground(pill(dotColor, dp(getContext(), 4), 0, 0));
            value.setText(main);
            detail.setText(sub);
            detail.setVisibility(sub == null || sub.isEmpty() ? GONE : VISIBLE);
        }
    }

    /** Numbered non-focusable setup step card for SetupGuideActivity. */
    static final class StepCard extends LinearLayout {
        StepCard(Context c, String num, String heading, String body) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setLayoutDirection(layoutDir(c));
            int hp = dp(c, 18), vp = dp(c, 8);
            setPadding(hp, vp, hp, vp);
            setBackground(pill(0x991C1C1E, dp(c, 15), Math.max(1, dp(c, 1)), 0x1AFFFFFF));

            TextView badge = new TextView(c);
            badge.setText(num);
            badge.setTextSize(14);
            badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            badge.setTextColor(TEXT_PRIMARY);
            badge.setGravity(Gravity.CENTER);
            int sz = dp(c, 30);
            badge.setBackground(pill(APPLE_BLUE, sz / 2f, 0, 0));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(sz, sz);
            blp.setMarginEnd(dp(c, 14));
            addView(badge, blp);

            LinearLayout col = new LinearLayout(c);
            col.setOrientation(VERTICAL);
            col.setGravity(Gravity.START);

            TextView h = new TextView(c);
            h.setText(heading);
            h.setTextSize(15);
            h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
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
}
