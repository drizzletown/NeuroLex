package cn.neurolex.app.util;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class Ui {
    public static final int BLUE = Color.rgb(59, 130, 246);
    public static final int BLUE_DARK = Color.rgb(30, 64, 175);
    public static final int PURPLE = Color.rgb(109, 40, 217);
    public static final int CYAN = Color.rgb(8, 145, 178);
    public static final int GREEN = Color.rgb(5, 150, 105);
    public static final int AMBER = Color.rgb(217, 119, 6);
    public static final int RED = Color.rgb(220, 38, 38);
    public static final int BG = Color.rgb(246, 248, 252);
    public static final int CARD = Color.WHITE;
    public static final int TEXT = Color.rgb(15, 23, 42);
    public static final int MUTED = Color.rgb(100, 116, 139);
    public static final int BORDER = Color.rgb(203, 213, 225);
    public static final int SOFT_BLUE = Color.rgb(239, 246, 255);
    public static final int SOFT_PURPLE = Color.rgb(245, 243, 255);
    public static final int SOFT_GREEN = Color.rgb(236, 253, 245);
    public static final int SOFT_AMBER = Color.rgb(255, 251, 235);
    public static final int SOFT_RED = Color.rgb(254, 242, 242);

    private Ui() {}

    public static TextView text(Context c, String s, int sp, int color, int style) {
        TextView v = new TextView(c);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(Typeface.DEFAULT, style);
        v.setLineSpacing(0, 1.1f);
        return v;
    }

    public static Button button(Context c, String s) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setMinHeight(dp(c, 34));
        b.setMinWidth(0);
        b.setPadding(dp(c, 10), 0, dp(c, 10), 0);
        b.setTextColor(TEXT);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(chipDrawable(Color.WHITE, 14, BORDER, 1));
        return b;
    }

    public static Button primaryButton(Context c, String s) {
        Button b = button(c, s);
        b.setTextColor(BLUE_DARK);
        b.setBackground(chipDrawable(SOFT_BLUE, 14, Color.rgb(147, 197, 253), 1));
        return b;
    }

    public static Button successButton(Context c, String s) {
        Button b = button(c, s);
        b.setTextColor(GREEN);
        b.setBackground(chipDrawable(SOFT_GREEN, 14, Color.rgb(167, 243, 208), 1));
        return b;
    }

    public static Button dangerButton(Context c, String s) {
        Button b = button(c, s);
        b.setTextColor(RED);
        b.setBackground(chipDrawable(SOFT_RED, 14, Color.rgb(254, 202, 202), 1));
        return b;
    }

    public static Button navButton(Context c, String s, boolean active) {
        Button b = button(c, s);
        b.setTextSize(12);
        if (active) {
            b.setTextColor(BLUE_DARK);
            b.setBackground(chipDrawable(SOFT_BLUE, 14, Color.rgb(147, 197, 253), 1));
        } else {
            b.setTextColor(MUTED);
            b.setBackground(chipDrawable(Color.WHITE, 14, BORDER, 1));
        }
        return b;
    }

    public static TextView badge(Context c, String s, int bg, int textColor) {
        TextView v = text(c, s, 11, textColor, Typeface.BOLD);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(c, 10), dp(c, 5), dp(c, 10), dp(c, 5));
        v.setBackground(chipDrawable(bg, 14, Color.TRANSPARENT, 0));
        return v;
    }

    public static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        box.setBackground(panelDrawable(CARD, dp(c, 22), Color.rgb(226, 232, 240), 1));
        box.setElevation(dp(c, 3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(c, 10), dp(c, 7), dp(c, 10), dp(c, 7));
        box.setLayoutParams(lp);
        return box;
    }

    public static LinearLayout softCard(Context c, int fill, int stroke) {
        LinearLayout box = card(c);
        box.setBackground(panelDrawable(fill, dp(c, 22), stroke, 1));
        return box;
    }

    public static LinearLayout row(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static EditText input(Context c, String hint, String value) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setText(value == null ? "" : value);
        e.setSingleLine(false);
        e.setTextSize(14);
        e.setTextColor(TEXT);
        e.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        e.setBackground(panelDrawable(Color.WHITE, dp(c, 16), BORDER, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(c, 5), 0, dp(c, 5));
        e.setLayoutParams(lp);
        return e;
    }

    public static GradientDrawable panelDrawable(int fill, float radius, int stroke, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        if (strokeDp > 0) g.setStroke(strokeDp, stroke);
        return g;
    }

    public static GradientDrawable chipDrawable(int fill, float radius, int stroke, int strokeDp) {
        return panelDrawable(fill, radius, stroke, strokeDp);
    }

    public static int dp(Context c, int dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    public static void alert(Context c, String title, String msg) {
        new AlertDialog.Builder(c).setTitle(title).setMessage(msg).setPositiveButton("确定", null).show();
    }
}
