package com.tulsigroups.apphub;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** A short list of the sections of the shelf: move each up or down, show or hide it. Each tap is saved at once. */
final class Arranger {
    interface Host {
        /** All cards in shelf order, the hidden ones too. */
        List<Shelf.Card> cards();

        String title(Shelf.Card card);

        void move(Shelf.Card card, int to);

        void hide(Shelf.Card card, boolean hidden);
    }

    private Arranger() {
    }

    static Dialog show(final Activity activity, final Host host) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final LinearLayout box = Ui.column(activity);
        box.setBackground(Ui.round(activity, Ui.WHITE, 28));
        box.setPadding(0, Ui.dp(activity, 20), 0, Ui.dp(activity, 12));
        fill(activity, host, box, dialog);
        ScrollView scroll = new ScrollView(activity);
        scroll.setPadding(Ui.dp(activity, 12), 0, Ui.dp(activity, 12), Ui.dp(activity, 16));
        scroll.addView(box);
        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setLayout(-1, -2);
        window.setGravity(Gravity.BOTTOM);
        dialog.show();
        return dialog;
    }

    private static void fill(final Activity activity, final Host host, final LinearLayout box, final Dialog dialog) {
        box.removeAllViews();
        TextView head = Ui.words(activity, activity.getString(R.string.shelf_groups), 18, Ui.INK, true);
        head.setPadding(Ui.dp(activity, 24), 0, Ui.dp(activity, 24), Ui.dp(activity, 8));
        box.addView(head);
        final List<Shelf.Card> cards = host.cards();
        for (int i = 0; i < cards.size(); i++) {
            final Shelf.Card card = cards.get(i);
            final int at = i;
            LinearLayout line = Ui.row(activity);
            line.setMinimumHeight(Ui.dp(activity, 52));
            line.setPadding(Ui.dp(activity, 24), 0, Ui.dp(activity, 12), 0);
            TextView name = Ui.words(activity, host.title(card), 16, card.hidden ? Ui.SOFT : Ui.INK, false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            key(activity, line, "▲", activity.getString(R.string.move_up), at > 0, new Runnable() {
                @Override
                public void run() {
                    host.move(card, at - 1);
                    fill(activity, host, box, dialog);
                }
            });
            key(activity, line, "▼", activity.getString(R.string.move_down), at < cards.size() - 1, new Runnable() {
                @Override
                public void run() {
                    host.move(card, at + 1);
                    fill(activity, host, box, dialog);
                }
            });
            TextView toggle = Ui.words(activity, activity.getString(card.hidden ? R.string.shelf_show : R.string.shelf_hide),
                    14, Ui.GOLD, true);
            toggle.setGravity(Gravity.CENTER);
            toggle.setMinWidth(Ui.dp(activity, 52));
            toggle.setMinHeight(Ui.dp(activity, 44));
            line.addView(toggle);
            Ui.tap(toggle, new Runnable() {
                @Override
                public void run() {
                    host.hide(card, !card.hidden);
                    fill(activity, host, box, dialog);
                }
            });
            box.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
        TextView done = Ui.words(activity, activity.getString(R.string.finish), 16, Ui.INK, true);
        done.setGravity(Gravity.CENTER);
        done.setMinHeight(Ui.dp(activity, 52));
        box.addView(done, new LinearLayout.LayoutParams(-1, -2));
        Ui.tap(done, new Runnable() {
            @Override
            public void run() {
                dialog.dismiss();
            }
        });
    }

    private static void key(Activity activity, LinearLayout line, String sign, String says, boolean on, Runnable what) {
        TextView key = Ui.words(activity, sign, 16, Ui.INK, false);
        key.setGravity(Gravity.CENTER);
        key.setContentDescription(says);
        key.setAlpha(on ? 1f : 0.25f);
        line.addView(key, new LinearLayout.LayoutParams(Ui.dp(activity, 40), Ui.dp(activity, 44)));
        if (on) Ui.tap(key, what);
    }
}
