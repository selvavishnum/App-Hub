package com.tulsigroups.apphub;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.util.Arrays;

/**
 * One place that ties saving to the Home screen widgets. Every store (Shelf, Look, Groups, Apps)
 * calls changed() after it saved, and the widgets redraw once. Also typed access to a widget's view and size.
 */
final class Store {
    static final String SMALL = "small", MEDIUM = "medium", LARGE = "large", FULL = "full";
    /** The same order as HubWidget.SIZES. */
    static final String[] SIZES = {SMALL, MEDIUM, LARGE, FULL};

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static volatile Context app;
    /** The shelf screen, while it is open: told after the widgets were drawn again. */
    static volatile Runnable listener;
    private static final Runnable PUSH = new Runnable() {
        @Override
        public void run() {
            Context context = app;
            if (context == null) return;
            try {
                HubWidget.refresh(context);
            } catch (RuntimeException e) {
                // A widget that cannot be drawn must never break a save.
            }
            Runnable screen = listener;
            if (screen != null) screen.run();
        }
    };

    private Store() {
    }

    /** Call after anything that a widget shows was saved. Safe from any thread; bursts make one redraw. */
    static void changed(Context context) {
        if (context == null) return;
        Context base = context.getApplicationContext();
        if (base == null) return; // never keep an Activity in a static
        app = base;
        HANDLER.removeCallbacks(PUSH);
        HANDLER.post(PUSH);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("store", Context.MODE_PRIVATE);
    }

    // ---- View of a widget: mix, apps or notes

    static String view(Context context, int widget) {
        String[] shown = Groups.of(context, widget);
        return shown.length > 1 ? shown[1] : Groups.MIX;
    }

    static void setView(Context context, int widget, String view) {
        if (!Arrays.asList(Groups.VIEWS).contains(view)) view = Groups.MIX;
        Groups.set(context, widget, Groups.of(context, widget)[0], view);
    }

    // ---- Size of a widget: the provider that it was added from

    static String size(Context context, int widget) {
        try {
            AppWidgetProviderInfo info = AppWidgetManager.getInstance(context).getAppWidgetInfo(widget);
            if (info != null && info.provider != null)
                for (int i = 0; i < HubWidget.SIZES.length; i++)
                    if (HubWidget.SIZES[i].getName().equals(info.provider.getClassName())) return SIZES[i];
        } catch (RuntimeException e) {
            // Fall through to the usual size.
        }
        return LARGE;
    }

    /** The size that the person chose last, as the place in SIZES. Large on the first run. */
    static int lastSizeIndex(Context context) {
        int at = Arrays.asList(SIZES).indexOf(prefs(context).getString("size", LARGE));
        return at < 0 ? Arrays.asList(SIZES).indexOf(LARGE) : at;
    }

    static void setLastSize(Context context, int index) {
        if (index < 0 || index >= SIZES.length) return;
        prefs(context).edit().putString("size", SIZES[index]).apply();
    }
}
