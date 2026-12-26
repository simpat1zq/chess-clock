package com.simpat1zq.chessclock;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colors and the few view shapes the app uses. */
final class Ui {
    static final int BG = 0xFF111820, PANEL = 0xFF1B2430, KEY = 0xFF2F3B4A, TEXT = 0xFFF4EBDB,
            DIM = 0xFFA3AEBB, CREAM = 0xFFF1E6D2, INK = 0xFF161C24, RED = 0xFFC8553D;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static TextView button(Context c, String s, boolean strong, View.OnClickListener l) {
        TextView t = text(c, s, 16, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 48));
        t.setMinWidth(dp(c, 56));
        t.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        paint(t, strong);
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(l);
        return t;
    }

    static void paint(TextView t, boolean strong) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(strong ? RED : KEY);
        d.setCornerRadius(dp(t.getContext(), 12));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), d, null));
        t.setSelected(strong);
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams gap(Context c, int w, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, -2, weight);
        int m = dp(c, 4);
        p.setMargins(m, m, m, m);
        return p;
    }

    private Ui() { }
}
