package com.tulsigroups.apphub;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.List;

/** The widget, 4 by 4. The sizes below differ only in the room that they ask for. */
public class HubWidget extends AppWidgetProvider {
    public static class HubSmall extends HubWidget {
    }

    public static class HubMedium extends HubWidget {
    }

    public static class HubFull extends HubWidget {
    }

    static final Class<?>[] SIZES = {HubSmall.class, HubMedium.class, HubWidget.class, HubFull.class};

    /** PendingIntent.FLAG_MUTABLE. A list needs it from Android 12 on, so that each row can add its app. */
    private static final int MUTABLE = Build.VERSION.SDK_INT >= 31 ? 1 << 25 : 0;
    /** In dp. Below this height there is room for the apps alone. */
    private static final int MIXED = 170;
    private static final int HEAD = 56, CHIPS = 44, CELL = 80, COLUMN = 68;

    /** Pages inside the social apps: package, word on the key, address. */
    private static final String[][] SHORTS = {
            {"com.instagram.android", "Reels", "https://www.instagram.com/reels/"},
            {"com.google.android.youtube", "Shorts", "https://www.youtube.com/shorts/"},
            {"com.facebook.katana", "FB Reels", "https://www.facebook.com/reel/"},
    };

    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (Class<?> size : SIZES) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, size));
            if (ids.length == 0) continue;
            for (int id : ids) {
                try {
                    draw(context, manager, id);
                } catch (RuntimeException e) {
                    // One widget that fails must not stop the others.
                }
            }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.apps);
            manager.notifyAppWidgetViewDataChanged(ids, R.id.notes);
        }
    }

    @Override
    public void onUpdate(final Context context, AppWidgetManager manager, int[] ids) {
        NotifyService.reconnect(context);
        refresh(context);
        // One reading of the step counter, then the widgets are drawn with the new count. Nothing stays running.
        final PendingResult result = goAsync();
        Steps.schedule(context);
        Steps.sampleOnce(context, new Runnable() {
            @Override
            public void run() {
                try {
                    refresh(context);
                } finally {
                    result.finish();
                }
            }
        });
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        draw(context, manager, id);
    }

    @Override
    public void onDeleted(Context context, int[] ids) {
        Groups.forget(context, ids);
    }

    private static void draw(Context context, AppWidgetManager manager, int id) {
        String[] shows = Groups.of(context, id);
        String group = shows[0], view = shows[1];
        Bundle options = manager.getAppWidgetOptions(id);
        boolean upright = context.getResources().getConfiguration().orientation != Configuration.ORIENTATION_LANDSCAPE;
        int height = options.getInt(upright ? AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        int width = options.getInt(upright ? AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
        if (height == 0) height = 250;
        if (width == 0) width = 250;

        List<String[]> chips = chips(context, group);
        boolean chipped = !chips.isEmpty() && !view.equals(Groups.NOTES) && height >= HEAD + CELL + CHIPS;
        boolean noted = view.equals(Groups.NOTES) || view.equals(Groups.MIX) && height >= MIXED + (chipped ? CHIPS : 0);
        boolean mixed = noted && view.equals(Groups.MIX);

        int layout = R.layout.widget;
        if (mixed) {
            int columns = Math.max(1, (width - 16) / COLUMN);
            int rows = (Apps.picked(context, group).size() + columns - 1) / columns;
            boolean room = height - HEAD - (chipped ? CHIPS : 0) - 2 * CELL >= 100;
            layout = rows > 1 && room ? R.layout.widget_r2 : R.layout.widget_r1;
        }
        RemoteViews views = new RemoteViews(context.getPackageName(), layout);

        int count = NotifyService.notes(context, group).size() + Notes.pinned(context).size();
        String title = Groups.get(group).title;
        String line = count == 0 ? title : title + " · " + count;
        // A widget with no room for the keys shows the steps in its title instead.
        if (group.equals(Groups.MY) && !chipped && Steps.status(context) == Steps.READY)
            line += " · " + context.getString(R.string.steps_title, Steps.format(Steps.today(context)));
        views.setTextViewText(R.id.title, line);

        // One key for each widget, so that each opens its own settings.
        PendingIntent settings = PendingIntent.getActivity(context, 1000 + id,
                new Intent(context, MainActivity.class).setData(Uri.parse("hub:settings:" + id))
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.settings, settings);
        views.setOnClickPendingIntent(R.id.apps_empty, settings);

        PendingIntent open = PendingIntent.getActivity(context, 2,
                new Intent(context, OpenActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | MUTABLE);

        views.setViewVisibility(R.id.apps_area, view.equals(Groups.NOTES) ? View.GONE : View.VISIBLE);
        views.setRemoteAdapter(R.id.apps, items(context, HubItemsService.APPS, id));
        views.setPendingIntentTemplate(R.id.apps, open);
        views.setEmptyView(R.id.apps, R.id.apps_empty);

        views.setViewVisibility(R.id.chips, chipped ? View.VISIBLE : View.GONE);
        int[] keys = {R.id.chip1, R.id.chip2, R.id.chip3};
        int shown = Math.min(chips.size(), width < 200 ? 1 : keys.length);
        for (int i = 0; i < keys.length; i++) {
            views.setViewVisibility(keys[i], i < shown ? View.VISIBLE : View.GONE);
            if (i >= shown) continue;
            String[] chip = chips.get(i);
            Intent go = new Intent(context, OpenActivity.class).setAction("open:" + chip[0] + ":" + chip[2])
                    .putExtra(OpenActivity.PACKAGE, chip[0]).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (chip[0].equals(context.getPackageName()))
                // The steps key: the shelf asks for the permission there, since a widget cannot.
                go = new Intent(context, ShelfActivity.class).setAction("hub.steps").putExtra(ShelfActivity.DO, ShelfActivity.STEPS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            else if (chip[2] != null) go.putExtra(OpenActivity.LINK, chip[2]);
            views.setTextViewText(keys[i], chip[1]);
            views.setOnClickPendingIntent(keys[i], PendingIntent.getActivity(context, 3, go,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }

        views.setViewVisibility(R.id.notify_area, noted ? View.VISIBLE : View.GONE);
        views.setRemoteAdapter(R.id.notes, items(context, HubItemsService.NOTES, id));
        views.setPendingIntentTemplate(R.id.notes, open);
        views.setEmptyView(R.id.notes, R.id.notes_empty);
        views.setTextViewText(R.id.notes_empty, context.getString(Apps.canReadNotifications(context)
                ? R.string.no_notifications : R.string.allow_notifications));
        views.setOnClickPendingIntent(R.id.notes_empty, Apps.canReadNotifications(context)
                ? settings
                : PendingIntent.getActivity(context, 4, Apps.accessIntent(context), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        manager.updateAppWidget(id, views);
    }

    private static List<String[]> chips(Context context, String group) {
        List<String[]> chips = new ArrayList<>();
        if (group.equals(Groups.AI)) {
            chips.add(new String[]{OpenActivity.COMPARE, context.getString(R.string.ask_all), null});
        } else if (group.equals(Groups.MY)) {
            int status = Steps.status(context);
            if (status != Steps.NO_SENSOR)
                chips.add(new String[]{context.getPackageName(), status == Steps.READY
                        ? context.getString(R.string.steps_chip, Steps.format(Steps.today(context)))
                        : context.getString(R.string.steps_chip_allow), null});
        } else if (group.equals(Groups.SOCIAL)) {
            for (String[] one : SHORTS)
                if (context.getPackageManager().getLaunchIntentForPackage(one[0]) != null) chips.add(one);
        }
        return chips;
    }

    private static Intent items(Context context, String kind, int id) {
        // The data makes two intents differ. Extras do not.
        return new Intent(context, HubItemsService.class).setData(Uri.parse("hub:" + kind + ":" + id));
    }
}
