package io.rfsj.adiraiprayer;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Adaptive Apple-inspired Light/Dark UI primitives in pure Java. */
final class U {
    static boolean DARK = true;
    static int BG = 0xFF000000;
    static int CARD = 0xFF16181D;
    static int CARD_HI = 0xFF1E222A;
    static int STROKE = 0xFF272B34;
    static int DIVIDER = 0xFF232730;
    static int SEG_BG = 0xFF0E1014;
    static int ACCENT = 0xFF10B981;
    static int ACCENT_SOFT = 0x2610B981;
    static int ACCENT_TXT = 0xFF34D399;
    static int ACCENT_ON = 0xFF052E1E;
    static int WARN_BG = 0x22F59E0B;
    static int WARN_STROKE = 0x55F59E0B;
    static int WARN_TXT = 0xFFFBBF24;
    static int TXT = 0xFFF8FAFC;
    static int TXT_DIM = 0xFF94A3B8;
    static int TXT_MUTED = 0xFF8E8E93;
    static int RIPPLE = 0x22FFFFFF;

    /** Theme mode: 0 = Auto (system), 1 = Light, 2 = Dark. */
    static int themeMode(Context c) {
        return c.getSharedPreferences("p", 0).getInt("theme", 0);
    }

    static boolean isDark(Context c) {
        int m = themeMode(c);
        if (m == 1) return false;
        if (m == 2) return true;
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static void sync(Context c) {
        DARK = isDark(c);
        if (DARK) {
            BG = 0xFF000000;
            CARD = 0xFF16181D;
            CARD_HI = 0xFF1E222A;
            STROKE = 0xFF272B34;
            DIVIDER = 0xFF232730;
            SEG_BG = 0xFF0E1014;
            ACCENT = 0xFF10B981;
            ACCENT_SOFT = 0x2610B981;
            ACCENT_TXT = 0xFF34D399;
            ACCENT_ON = 0xFF052E1E;
            WARN_BG = 0x22F59E0B;
            WARN_STROKE = 0x55F59E0B;
            WARN_TXT = 0xFFFBBF24;
            TXT = 0xFFF8FAFC;
            TXT_DIM = 0xFF94A3B8;
            TXT_MUTED = 0xFF8E8E93;
            RIPPLE = 0x22FFFFFF;
        } else {
            BG = 0xFFF2F2F7;
            CARD = 0xFFFFFFFF;
            CARD_HI = 0xFFF0FBF6;
            STROKE = 0xFFE5E5EA;
            DIVIDER = 0xFFE5E5EA;
            SEG_BG = 0xFFE8E8ED;
            ACCENT = 0xFF059669;
            ACCENT_SOFT = 0x1A059669;
            ACCENT_TXT = 0xFF047857;
            ACCENT_ON = 0xFFFFFFFF;
            WARN_BG = 0x1AF59E0B;
            WARN_STROKE = 0x4DF59E0B;
            WARN_TXT = 0xFFB45309;
            TXT = 0xFF111827;
            TXT_DIM = 0xFF4B5563;
            TXT_MUTED = 0xFF8E8E93;
            RIPPLE = 0x14000000;
        }
    }

    static void applySystemBars(Activity a) {
        sync(a);
        try {
            a.getWindow().setStatusBarColor(BG);
            a.getWindow().setNavigationBarColor(BG);
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController ic = a.getWindow().getInsetsController();
                if (ic != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ic.setSystemBarsAppearance(DARK ? 0 : mask, mask);
                }
            } else {
                View decor = a.getWindow().getDecorView();
                int flags = decor.getSystemUiVisibility();
                int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) light |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                decor.setSystemUiVisibility(DARK ? (flags & ~light) : (flags | light));
            }
        } catch (Throwable ignored) {}
    }

    static int dp(Context c, float dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable round(int fill, int stroke, float rPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(rPx);
        if (stroke != 0) d.setStroke(1, stroke);
        return d;
    }

    static GradientDrawable heroBg(Context c, int accent) {
        int top = blend(DARK ? CARD_HI : CARD, accent, DARK ? 0.14f : 0.08f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{top, CARD});
        d.setCornerRadius(dp(c, 26));
        d.setStroke(dp(c, 1), blend(STROKE, accent, DARK ? 0.28f : 0.20f));
        return d;
    }

    static Drawable ripple(Context c, int fill, int stroke, float rDp) {
        GradientDrawable base = round(fill, stroke, dp(c, rDp));
        GradientDrawable mask = round(0xFFFFFFFF, 0, dp(c, rDp));
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), base, mask);
    }

    static int blend(int base, int overlay, float ratio) {
        int r = Math.round(Color.red(base) * (1 - ratio) + Color.red(overlay) * ratio);
        int g = Math.round(Color.green(base) * (1 - ratio) + Color.green(overlay) * ratio);
        int b = Math.round(Color.blue(base) * (1 - ratio) + Color.blue(overlay) * ratio);
        return Color.rgb(r, g, b);
    }

    static TextView txt(Context c, String s, float sp, int color, boolean bold) {
        TextView v = new TextView(c);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return v;
    }

    static TextView tnum(TextView v) {
        v.setFontFeatureSettings("tnum");
        return v;
    }

    static TextView pill(Context c, String s, int bg, int stroke, int txtColor, float sp) {
        TextView v = txt(c, s, sp, txtColor, true);
        v.setBackground(round(bg, stroke, dp(c, 99)));
        v.setPadding(dp(c, 11), dp(c, 5), dp(c, 11), dp(c, 5));
        return v;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(CARD, STROKE, dp(c, 22)));
        if (!DARK) l.setElevation(dp(c, 1.5f));
        return l;
    }

    static View divider(Context c) {
        return divider(c, 18);
    }

    static View divider(Context c, int leftDp) {
        View v = new View(c);
        v.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.leftMargin = dp(c, leftDp);
        lp.rightMargin = dp(c, 18);
        v.setLayoutParams(lp);
        return v;
    }

    static void styleSwitch(Switch sw) {
        ColorStateList thumb = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{0xFFFFFFFF, 0xFFFFFFFF}
        );
        ColorStateList track = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{ACCENT, DARK ? 0xFF39393D : 0xFFD1D5DB}
        );
        sw.setThumbTintList(thumb);
        sw.setTrackTintList(track);
        sw.setShowText(false);
    }

    static TextView sectionLabel(Context c, String title) {
        TextView v = txt(c, title.toUpperCase(java.util.Locale.ROOT), 11.5f, TXT_MUTED, true);
        v.setLetterSpacing(0.08f);
        v.setPadding(dp(c, 10), dp(c, 24), dp(c, 10), dp(c, 8));
        return v;
    }

    static LinearLayout.LayoutParams rowLp(Context c, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, bottomDp);
        return lp;
    }

    static TextView actionBtn(Context c, String label, boolean primary, View.OnClickListener onClick) {
        TextView b = txt(c, label, 14.5f, primary ? ACCENT_ON : TXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14));
        b.setBackground(ripple(c, primary ? ACCENT : (DARK ? CARD_HI : SEG_BG), primary ? 0 : STROKE, 16));
        b.setOnClickListener(onClick);
        return b;
    }
}
