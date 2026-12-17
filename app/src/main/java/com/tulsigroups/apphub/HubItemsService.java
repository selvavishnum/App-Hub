package com.tulsigroups.apphub;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Fills the two lists of the widget: the apps and the notifications. */
public class HubItemsService extends RemoteViewsService {
    static final String APPS = "apps";
    static final String NOTES = "notes";

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        String[] asked = String.valueOf(intent.getData()).split(":"); // hub:apps:12
        int widget = 0;
        try {
            if (asked.length == 3) widget = Integer.parseInt(asked[2]);
        } catch (NumberFormatException e) {
            // Widget 0 shows the usual group.
        }
        return asked.length == 3 && APPS.equals(asked[1]) ? new AppItems(getApplicationContext(), widget)
                : new NoteItems(getApplicationContext(), widget);
    }

    private abstract static class Items<T> implements RemoteViewsFactory {
        final Context context;
        final int widget;
        final Map<String, Bitmap> icons = new HashMap<>();
        volatile List<T> items = new ArrayList<>();

        Items(Context context, int widget) {
            this.context = context;
            this.widget = widget;
        }

        /** Read anew each time: the person can give the widget another group. */
        String group() {
            return Groups.of(context, widget)[0];
        }

        abstract List<T> load();

        abstract int layout();

        abstract void fill(RemoteViews views, T item);

        abstract long id(T item);

        @Override
        public void onCreate() {
        }

        @Override
        public void onDataSetChanged() {
            items = load();
        }

        @Override
        public void onDestroy() {
            icons.clear();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public RemoteViews getViewAt(int position) {
            List<T> now = items;
            if (position < 0 || position >= now.size()) return null;
            RemoteViews views = new RemoteViews(context.getPackageName(), layout());
            fill(views, now.get(position));
            return views;
        }

        @Override
        public RemoteViews getLoadingView() {
            return null;
        }

        @Override
        public int getViewTypeCount() {
            return 1;
        }

        @Override
        public long getItemId(int position) {
            List<T> now = items;
            return position >= 0 && position < now.size() ? id(now.get(position)) : position;
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }
    }

    private static final class AppItems extends Items<ComponentName> {
        private Map<String, Integer> counts = new HashMap<>();

        AppItems(Context context, int widget) {
            super(context, widget);
        }

        @Override
        List<ComponentName> load() {
            counts = NotifyService.counts(context, group());
            List<ComponentName> list = new ArrayList<>();
            for (String id : Apps.picked(context, group())) {
                ComponentName component = ComponentName.unflattenFromString(id);
                if (component != null && Apps.launchIntent(context, component) != null) list.add(component);
            }
            return list;
        }

        @Override
        int layout() {
            return R.layout.item_app;
        }

        @Override
        void fill(RemoteViews views, ComponentName app) {
            String id = app.flattenToString();
            String name = Apps.label(context, app.getPackageName());
            Bitmap icon = icons.get(id);
            if (icon == null) icons.put(id, icon = Apps.icon(context, app.getPackageName(), app, 48));
            Integer count = Look.on(context, Look.BADGES) ? counts.get(app.getPackageName()) : null;
            views.setImageViewBitmap(R.id.icon, icon);
            views.setTextViewText(R.id.name, name);
            views.setViewVisibility(R.id.name, Look.on(context, Look.NAMES) ? View.VISIBLE : View.GONE);
            views.setViewVisibility(R.id.badge, count == null ? View.GONE : View.VISIBLE);
            if (count != null) views.setTextViewText(R.id.badge, count > 99 ? "99+" : String.valueOf(count));
            views.setContentDescription(R.id.cell, count == null ? name : name + ", " + count);
            views.setOnClickFillInIntent(R.id.cell, new Intent().putExtra(OpenActivity.APP, id));
        }

        @Override
        long id(ComponentName app) {
            return app.hashCode();
        }
    }

    private static final class NoteItems extends Items<NotifyService.Note> {
        NoteItems(Context context, int widget) {
            super(context, widget);
        }

        @Override
        List<NotifyService.Note> load() {
            List<NotifyService.Note> notes = new ArrayList<>();
            // The notes that the person pinned stand first.
            for (Notes.Note pinned : Notes.pinned(context)) {
                NotifyService.Note one = new NotifyService.Note();
                one.key = "pinned:" + pinned.id;
                one.packageName = context.getPackageName();
                one.title = context.getString(R.string.pinned_note);
                one.text = Notes.pretty(pinned.text);
                one.time = pinned.time > 0 ? pinned.time : System.currentTimeMillis();
                notes.add(one);
            }
            notes.addAll(NotifyService.notes(context, group()));
            return notes.size() > 40 ? new ArrayList<>(notes.subList(0, 40)) : notes;
        }

        @Override
        int layout() {
            return R.layout.item_note;
        }

        @Override
        void fill(RemoteViews views, NotifyService.Note note) {
            Bitmap icon = icons.get(note.packageName);
            if (icon == null) icons.put(note.packageName, icon = Apps.icon(context, note.packageName, null, 28));
            Date date = new Date(note.time);
            String label = Apps.label(context, note.packageName);
            boolean bank = !Look.on(context, Look.TEXTS) || Groups.isBank(note.packageName, label);
            String text = bank ? context.getString(R.string.bank_hidden) : note.text;
            views.setImageViewBitmap(R.id.icon, icon);
            views.setTextViewText(R.id.name, bank || note.title.isEmpty() ? label : note.title);
            views.setTextViewText(R.id.text, text);
            views.setViewVisibility(R.id.text, text.isEmpty() ? View.GONE : View.VISIBLE);
            boolean pictured = note.picture != null && !bank;
            views.setViewVisibility(R.id.thumb, pictured ? View.VISIBLE : View.GONE);
            if (pictured) views.setImageViewBitmap(R.id.thumb, note.picture);
            views.setTextViewText(R.id.time, DateUtils.isToday(note.time)
                    ? DateFormat.getTimeFormat(context).format(date)
                    : DateUtils.formatDateTime(context, note.time, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_ALL));
            views.setOnClickFillInIntent(R.id.cell, new Intent()
                    .putExtra(OpenActivity.NOTE, note.key).putExtra(OpenActivity.PACKAGE, note.packageName));
        }

        @Override
        long id(NotifyService.Note note) {
            return note.key.hashCode();
        }
    }
}
