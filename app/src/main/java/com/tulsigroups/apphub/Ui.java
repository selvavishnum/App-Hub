package com.tulsigroups.apphub;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Colors and small parts that the screens share. */
final class Ui {
    static final int WHITE = 0xFFFFFFFF, INK = 0xFF16181D, SOFT = 0xFF6B6F78, LINE = 0xFFE8E5DE, GOLD = 0xFF8A6A3B, RED = 0xFFB3261E;

    static final class Choice {
        final String title;
        final int color;
        final boolean chosen;
        final Runnable what;

        Choice(String title, int color, boolean chosen, Runnable what) {
            this.title = title;
            this.color = color;
            this.chosen = chosen;
            this.what = what;
        }
    }

    private Ui() {
    }

    static boolean dark(int color) {
        return Color.red(color) * 0.299 + Color.green(color) * 0.587 + Color.blue(color) * 0.114 < 128;
    }

    static int ink(int ground) {
        return dark(ground) ? WHITE : INK;
    }

    static int soft(int ground) {
        return dark(ground) ? 0xFFB9BCC3 : 0xFF5F636C;
    }

    static int dp(Context context, float n) {
        return Math.round(n * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable round(Context context, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radius));
        return shape;
    }

    static LinearLayout column(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    static LinearLayout row(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    static TextView words(Context context, String text, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    static void tap(View view, final Runnable what) {
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View tapped) {
                what.run();
            }
        });
    }

    /** Both bars in the color of the page, with signs that can be read on it. */
    static void bars(Activity activity, int color) {
        activity.getWindow().setStatusBarColor(color);
        activity.getWindow().setNavigationBarColor(color);
        // 0x10 is SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR, since API 26.
        activity.getWindow().getDecorView().setSystemUiVisibility(dark(color) ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10);
    }

    /** A white sheet from the bottom edge, with one line for each choice. */
    static Dialog sheet(Activity activity, String title, List<Choice> choices) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = column(activity);
        box.setBackground(round(activity, WHITE, 28));
        box.setPadding(0, dp(activity, 20), 0, dp(activity, 12));
        TextView head = words(activity, title, 18, INK, true);
        head.setPadding(dp(activity, 24), 0, dp(activity, 24), dp(activity, 8));
        box.addView(head);
        for (final Choice choice : choices) {
            LinearLayout line = row(activity);
            line.setMinimumHeight(dp(activity, 52));
            line.setPadding(dp(activity, 24), 0, dp(activity, 24), 0);
            line.addView(words(activity, choice.title, 16, choice.color, false), new LinearLayout.LayoutParams(0, -2, 1));
            if (choice.chosen) line.addView(words(activity, "✓", 18, GOLD, true));
            box.addView(line, new LinearLayout.LayoutParams(-1, -2));
            tap(line, new Runnable() {
                @Override
                public void run() {
                    dialog.dismiss();
                    choice.what.run();
                }
            });
        }
        ScrollView scroll = new ScrollView(activity);
        scroll.setPadding(dp(activity, 12), 0, dp(activity, 12), dp(activity, 16));
        scroll.addView(box);
        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setLayout(-1, -2);
        window.setGravity(Gravity.BOTTOM);
        dialog.show();
        return dialog;
    }
}
