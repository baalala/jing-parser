package com.mingyue.jing;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** 界面零件：白底、大字、按钮够大。 */
public class Ui {

    public static final int BG = 0xFFF4F6FA;
    public static final int CARD = 0xFFFFFFFF;
    public static final int INK = 0xFF1A1D24;
    public static final int TEXT = 0xFF2B3038;
    public static final int DIM = 0xFF7A8391;
    public static final int FAINT = 0xFFA8AFBA;
    public static final int LINE = 0xFFE6EAF0;

    public static final int BLUE = 0xFF2F7BF6;
    public static final int GREEN = 0xFF17A96A;
    public static final int RED = 0xFFE0453A;
    public static final int ORANGE = 0xFFF08A24;

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static GradientDrawable round(int color, int radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable round(int color, int radiusPx, int strokePx, int strokeColor) {
        GradientDrawable g = round(color, radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    /** 按下去会暗一点，老人也好看出点到了 */
    public static StateListDrawable press(int color, int radiusPx) {
        StateListDrawable s = new StateListDrawable();
        int dark = 0xFF000000 | ((color & 0xFFFFFF) >>> 1);
        s.addState(new int[]{android.R.attr.state_pressed}, round(dark, radiusPx));
        s.addState(new int[]{}, round(color, radiusPx));
        return s;
    }

    public static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s == null ? "" : s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    public static TextView bold(Context c, String s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        return t;
    }

    public static TextView button(Context c, String s, int bg, float sp) {
        TextView t = bold(c, s, sp, 0xFFFFFFFF);
        t.setGravity(android.view.Gravity.CENTER);
        t.setBackground(press(bg, dp(c, 14)));
        t.setClickable(true);
        return t;
    }

    /** 淡底的次级按钮 */
    public static TextView medium(Context c, String s, int bg, int fg, View.OnClickListener click) {
        TextView t = bold(c, s, 17, fg);
        t.setGravity(android.view.Gravity.CENTER);
        t.setBackground(press(bg, dp(c, 14)));
        t.setClickable(true);
        t.setPadding(dp(c, 12), dp(c, 14), dp(c, 12), dp(c, 14));
        t.setOnClickListener(click);
        return t;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams wide(int h) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h);
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_LONG).show();
    }

    public static boolean blank(String s) {
        return s == null || s.trim().length() == 0;
    }

    public static void gone(View v) {
        if (v != null) v.setVisibility(View.GONE);
    }

    public static void show(View v) {
        if (v != null) v.setVisibility(View.VISIBLE);
    }
}
