package com.tulsigroups.apphub;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** All settings on one page. */
public class SettingsActivity extends Activity {
    private LinearLayout page;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Shelf.GROUNDS[0]);
        page = Ui.column(this);
        page.setPadding(dp(16), dp(8), dp(16), dp(32));
        scroll.addView(page);
        setContentView(scroll);
        Ui.bars(this, Shelf.GROUNDS[0]);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private void build() {
        page.removeAllViews();
        LinearLayout top = Ui.row(this);
        TextView back = Ui.words(this, "‹", 34, Ui.INK, false);
        back.setGravity(android.view.Gravity.CENTER);
        back.setPadding(0, 0, 0, dp(6));
        back.setContentDescription(getString(R.string.back));
        top.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        top.addView(Ui.words(this, getString(R.string.settings_title), 26, Ui.INK, true));
        page.addView(top);
        Ui.tap(back, new Runnable() {
            @Override
            public void run() {
                finish();
            }
        });

        LinearLayout box = section(R.string.s_notifications);
        final boolean allowed = Apps.canReadNotifications(this);
        line(box, R.string.s_access, getString(allowed ? R.string.s_access_on : R.string.s_access_off), new Runnable() {
            @Override
            public void run() {
                if (!Apps.openAccess(SettingsActivity.this)) Toast.makeText(SettingsActivity.this, R.string.not_installed, Toast.LENGTH_SHORT).show();
            }
        });
        if (!allowed)
            line(box, R.string.notify_restricted, getString(R.string.notify_restricted_more), new Runnable() {
                @Override
                public void run() {
                    Apps.openAppInfo(SettingsActivity.this);
                }
            });
        toggle(box, R.string.s_texts, R.string.s_texts_more, Look.TEXTS);
        toggle(box, R.string.s_badges, 0, Look.BADGES);

        box = section(R.string.s_look);
        colors(box);
        steps(box, R.string.s_corners, Look.CORNER, R.string.s_sharp, R.string.s_soft, R.string.s_round);
        steps(box, R.string.s_icons, Look.ICON, R.string.s_small, R.string.s_medium, R.string.s_large);
        toggle(box, R.string.s_names, 0, Look.NAMES);
        line(box, R.string.s_white, getString(R.string.s_white_more), shelf(ShelfActivity.ALL_WHITE));

        box = section(R.string.s_shelf);
        line(box, R.string.shelf_groups, getString(R.string.shelf_groups_more), shelf(ShelfActivity.SECTIONS));
        line(box, R.string.s_arrange, getString(R.string.s_arrange_more), shelf(ShelfActivity.ARRANGE));
        line(box, R.string.shelf_add, getString(R.string.s_add_more), shelf(ShelfActivity.ADD));
        toggle(box, R.string.s_usage, R.string.s_usage_more, Look.USAGE);
        line(box, R.string.s_usage_reset, getString(R.string.s_usage_reset_more), new Runnable() {
            @Override
            public void run() {
                List<Ui.Choice> sure = new ArrayList<>();
                sure.add(new Ui.Choice(getString(R.string.s_usage_reset_yes), Ui.RED, false, new Runnable() {
                    @Override
                    public void run() {
                        Usage.reset(SettingsActivity.this);
                    }
                }));
                sure.add(new Ui.Choice(getString(R.string.cancel), Ui.INK, false, new Runnable() {
                    @Override
                    public void run() {
                    }
                }));
                Ui.sheet(SettingsActivity.this, getString(R.string.s_usage_reset), sure);
            }
        });
        line(box, R.string.s_goal, getString(R.string.steps_goal_choice, Steps.format(Steps.goal(this))), new Runnable() {
            @Override
            public void run() {
                Steps.chooseGoal(SettingsActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        build();
                    }
                });
            }
        });
        line(box, R.string.s_reset, getString(R.string.s_reset_more), new Runnable() {
            @Override
            public void run() {
                List<Ui.Choice> sure = new ArrayList<>();
                sure.add(new Ui.Choice(getString(R.string.s_reset_yes), Ui.RED, false, shelf(ShelfActivity.RESET)));
                sure.add(new Ui.Choice(getString(R.string.cancel), Ui.INK, false, new Runnable() {
                    @Override
                    public void run() {
                    }
                }));
                Ui.sheet(SettingsActivity.this, getString(R.string.s_reset_ask), sure);
            }
        });

        box = section(R.string.s_home);
        line(box, R.string.s_groups, getString(R.string.s_groups_more), new Runnable() {
            @Override
            public void run() {
                open(new Intent(SettingsActivity.this, MainActivity.class));
            }
        });

        box = section(R.string.s_about);
        line(box, R.string.app_name, getString(R.string.s_about_more, versionName()), null);

        // The privacy policy, in the app, at the bottom. Pairs of heading and words, from the strings.
        box = section(R.string.privacy_title);
        String[] policy = getResources().getStringArray(R.array.privacy);
        for (int i = 0; i + 1 < policy.length; i += 2) {
            TextView head = Ui.words(this, policy[i], 15, Ui.INK, true);
            head.setPadding(dp(20), dp(i == 0 ? 10 : 14), dp(20), dp(2));
            box.addView(head);
            TextView body = Ui.words(this, policy[i + 1], 14, Ui.SOFT, false);
            body.setLineSpacing(0, 1.15f);
            body.setPadding(dp(20), 0, dp(20), dp(6));
            box.addView(body);
        }
    }

    private String versionName() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (Exception e) {
            return "";
        }
    }

    private LinearLayout section(int title) {
        TextView head = Ui.words(this, getString(title), 14, Ui.GOLD, true);
        head.setPadding(dp(8), dp(22), dp(8), dp(8));
        page.addView(head);
        LinearLayout box = Ui.column(this);
        box.setBackground(Ui.round(this, Ui.WHITE, 24));
        box.setElevation(dp(1));
        box.setPadding(0, dp(6), 0, dp(6));
        page.addView(box, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    private LinearLayout line(LinearLayout box, int title, String more, Runnable what) {
        if (box.getChildCount() > 0) {
            View rule = new View(this);
            rule.setBackgroundColor(Ui.LINE);
            LinearLayout.LayoutParams thin = new LinearLayout.LayoutParams(-1, 1);
            thin.setMargins(dp(20), 0, dp(20), 0);
            box.addView(rule, thin);
        }
        LinearLayout line = Ui.row(this);
        line.setMinimumHeight(dp(60));
        line.setPadding(dp(20), dp(10), dp(16), dp(10));
        LinearLayout two = Ui.column(this);
        two.addView(Ui.words(this, getString(title), 16, Ui.INK, false));
        if (more != null) two.addView(Ui.words(this, more, 13, Ui.SOFT, false));
        line.addView(two, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(line, new LinearLayout.LayoutParams(-1, -2));
        if (what != null) Ui.tap(line, what);
        return line;
    }

    private void toggle(LinearLayout box, int title, int more, final String key) {
        final Switch on = new Switch(this);
        LinearLayout line = line(box, title, more == 0 ? null : getString(more), new Runnable() {
            @Override
            public void run() {
                Look.set(SettingsActivity.this, key, !Look.on(SettingsActivity.this, key));
                on.setChecked(Look.on(SettingsActivity.this, key));
                HubWidget.refresh(SettingsActivity.this);
            }
        });
        on.setChecked(Look.on(this, key));
        on.setClickable(false); // the whole line is the switch
        on.setFocusable(false);
        line.addView(on);
    }

    private void steps(LinearLayout box, final int title, final String key, int... names) {
        final List<String> words = new ArrayList<>();
        for (int name : names) words.add(getString(name));
        line(box, title, words.get(Look.step(this, key)), new Runnable() {
            @Override
            public void run() {
                List<Ui.Choice> choices = new ArrayList<>();
                for (int i = 0; i < words.size(); i++) {
                    final int step = i;
                    choices.add(new Ui.Choice(words.get(i), Ui.INK, i == Look.step(SettingsActivity.this, key), new Runnable() {
                        @Override
                        public void run() {
                            Look.setStep(SettingsActivity.this, key, step);
                            build();
                        }
                    }));
                }
                Ui.sheet(SettingsActivity.this, getString(title), choices);
            }
        });
    }

    private void colors(LinearLayout box) {
        String[] names = getResources().getStringArray(R.array.grounds);
        int now = 0;
        for (int i = 0; i < Shelf.GROUNDS.length; i++) if (Shelf.GROUNDS[i] == Shelf.ground(this)) now = i;
        line(box, R.string.shelf_color, names[now], null);
        LinearLayout dots = Ui.row(this);
        dots.setPadding(dp(16), 0, dp(16), dp(12));
        for (int i = 0; i < Shelf.GROUNDS.length; i++) {
            final int color = Shelf.GROUNDS[i];
            android.widget.FrameLayout room = new android.widget.FrameLayout(this);
            room.setContentDescription(names[i]);
            View dot = new View(this);
            GradientDrawable shape = Ui.round(this, color, 15);
            shape.setStroke(dp(i == now ? 3 : 1), i == now ? Ui.GOLD : 0xFFC9C5BB);
            dot.setBackground(shape);
            room.addView(dot, new android.widget.FrameLayout.LayoutParams(dp(30), dp(30), android.view.Gravity.CENTER));
            dots.addView(room, new LinearLayout.LayoutParams(0, dp(48), 1));
            Ui.tap(room, new Runnable() {
                @Override
                public void run() {
                    Shelf.setGround(SettingsActivity.this, color);
                    build();
                }
            });
        }
        box.addView(dots);
    }

    /** The shelf does it itself: it holds the cards while it is open. */
    private Runnable shelf(final String what) {
        return new Runnable() {
            @Override
            public void run() {
                open(new Intent(SettingsActivity.this, ShelfActivity.class).putExtra(ShelfActivity.DO, what)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                finish();
            }
        };
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            Toast.makeText(this, R.string.not_installed, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(float n) {
        return Ui.dp(this, n);
    }
}
