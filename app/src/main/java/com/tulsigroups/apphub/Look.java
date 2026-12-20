package com.tulsigroups.apphub;

import android.content.Context;
import android.content.SharedPreferences;

/** The choices of the settings page. */
final class Look {
    static final String NAMES = "names", BADGES = "badges", TEXTS = "texts", CORNER = "corner", ICON = "icon", USAGE = "usage", DARK = "dark";
    static final int[] CORNERS = {12, 24, 34};
    static final int[] ICONS = {38, 44, 52};

    private Look() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("look", Context.MODE_PRIVATE);
    }

    static boolean on(Context context, String key) {
        return prefs(context).getBoolean(key, true);
    }

    static void set(Context context, String key, boolean on) {
        prefs(context).edit().putBoolean(key, on).apply();
        Store.changed(context);
    }

    /** 0, 1 or 2. */
    static int step(Context context, String key) {
        return Math.max(0, Math.min(2, prefs(context).getInt(key, 1)));
    }

    /** The dark look is optional: white is the default, so this is off until the person turns it on. */
    static boolean dark(Context context) {
        return prefs(context).getBoolean(DARK, false);
    }

    static void setDark(Context context, boolean on) {
        prefs(context).edit().putBoolean(DARK, on).apply();
    }

    static void setStep(Context context, String key, int step) {
        prefs(context).edit().putInt(key, step).apply();
        Store.changed(context);
    }
}
