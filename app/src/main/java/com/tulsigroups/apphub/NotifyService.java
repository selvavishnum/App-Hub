package com.tulsigroups.apphub;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads the notifications that stand in the shade. Kept in memory only: nothing is stored or sent. */
public class NotifyService extends NotificationListenerService {
    public static final class Note {
        String key;
        String packageName;
        String title;
        String text;
        long time;
        PendingIntent open;
        Bitmap picture;
        /** What the app itself says: a call or an alarm weighs more than a promotion. */
        float base;
        /** Learned from what the person opens (see Priority). Set when the list is asked for. */
        float score;
        boolean important;
    }

    private static volatile List<Note> all = Collections.emptyList();
    private static volatile boolean connected;
    /** The shelf, while it is open. */
    static volatile Runnable watcher;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            read();
        }
    };

    /** The notes of the picked apps, the newest first. */
    static List<Note> notes(Context context, String group) {
        Set<String> picked = Apps.pickedPackages(context, group);
        List<Note> notes = new ArrayList<>();
        for (Note note : all) if (picked.contains(note.packageName)) notes.add(note);
        // The important ones first (most important on top), the rest by time. A notification that is
        // opened often, or from a chat that is opened often, is the one that is guessed to matter.
        for (Note note : notes) {
            note.score = Priority.score(context, note);
            note.important = note.score >= Priority.THRESHOLD;
        }
        Collections.sort(notes, new Comparator<Note>() {
            @Override
            public int compare(Note a, Note b) {
                if (a.important != b.important) return a.important ? -1 : 1;
                if (a.important && Float.compare(a.score, b.score) != 0) return Float.compare(b.score, a.score);
                return Long.compare(b.time, a.time);
            }
        });
        return notes;
    }

    /** The notes of one app, important first. */
    static List<Note> ofPackage(Context context, String packageName) {
        List<Note> notes = new ArrayList<>();
        for (Note note : all) if (note.packageName.equals(packageName)) notes.add(note);
        for (Note note : notes) {
            note.score = Priority.score(context, note);
            note.important = note.score >= Priority.THRESHOLD;
        }
        Collections.sort(notes, new Comparator<Note>() {
            @Override
            public int compare(Note a, Note b) {
                if (a.important != b.important) return a.important ? -1 : 1;
                return Long.compare(b.time, a.time);
            }
        });
        return notes;
    }

    static Map<String, Integer> counts(Context context, String group) {
        Map<String, Integer> counts = new HashMap<>();
        for (Note note : notes(context, group)) {
            Integer n = counts.get(note.packageName);
            counts.put(note.packageName, n == null ? 1 : n + 1);
        }
        return counts;
    }

    static Note find(String key) {
        for (Note note : all) if (note.key.equals(key)) return note;
        return null;
    }

    /** After an update of this app Android can leave the listener unbound: ask for it again. */
    static void reconnect(Context context) {
        if (connected || !Apps.canReadNotifications(context)) return;
        try {
            // Public since API 24, by reflection so that the project also builds with the SDK 23.
            NotificationListenerService.class.getMethod("requestRebind", ComponentName.class)
                    .invoke(null, new ComponentName(context, NotifyService.class));
        } catch (Exception ignored) {
            // Android binds it by itself later.
        }
    }

    @Override
    public void onListenerConnected() {
        connected = true;
        read();
    }

    // Called since API 24. No @Override, for the SDK 23.
    public void onListenerDisconnected() {
        connected = false;
        all = Collections.emptyList();
        tell();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification posted) {
        later();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification removed) {
        later();
    }

    @Override
    public void onDestroy() {
        connected = false;
        handler.removeCallbacks(refresh);
        super.onDestroy();
    }

    /** A burst of notifications makes one update. */
    private void later() {
        handler.removeCallbacks(refresh);
        handler.postDelayed(refresh, 400);
    }

    private void tell() {
        HubWidget.refresh(this);
        Runnable open = watcher;
        if (open != null) handler.post(open);
    }

    private void read() {
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (RuntimeException e) {
            return; // not bound any more
        }
        if (active == null) return;
        Set<String> withItems = new HashSet<>();
        for (StatusBarNotification item : active) {
            if (useful(item) && !isSummary(item)) withItems.add(item.getPackageName());
        }
        List<Note> notes = new ArrayList<>();
        for (StatusBarNotification item : active) {
            if (!useful(item)) continue;
            // "5 messages from 2 chats" repeats the items below it: take it only if it stands alone.
            if (isSummary(item) && withItems.contains(item.getPackageName())) continue;
            Notification n = item.getNotification();
            Note note = new Note();
            note.key = item.getKey();
            note.packageName = item.getPackageName();
            note.title = words(n, Notification.EXTRA_TITLE);
            note.text = words(n, Notification.EXTRA_TEXT);
            note.time = item.getPostTime();
            note.open = n.contentIntent;
            note.base = base(n);
            if (note.title.isEmpty() && note.text.isEmpty()) continue;
            if (notes.size() < 60) note.picture = picture(n);
            notes.add(note);
        }
        Collections.sort(notes, new Comparator<Note>() {
            @Override
            public int compare(Note a, Note b) {
                return Long.compare(b.time, a.time);
            }
        });
        all = notes;
        tell();
    }

    /** The picture that the app sent along: the still of a video, a photo, a face. Small, to be light to send. */
    private Bitmap picture(Notification n) {
        try {
            Object big = n.extras == null ? null : n.extras.get(Notification.EXTRA_PICTURE);
            if (big == null && n.extras != null) big = n.extras.get("android.pictureIcon"); // since API 31
            if (big == null) big = n.getLargeIcon();
            Drawable drawable = big instanceof Bitmap ? new BitmapDrawable(getResources(), (Bitmap) big)
                    : big instanceof Icon ? ((Icon) big).loadDrawable(this) : null;
            if (drawable == null || drawable.getIntrinsicWidth() <= 0 || drawable.getIntrinsicHeight() <= 0) return null;
            float shape = drawable.getIntrinsicWidth() / (float) drawable.getIntrinsicHeight();
            int high = 96, wide = Math.round(high * Math.max(0.75f, Math.min(shape, 1.78f)));
            // Fill the box and cut what sticks out, with no stretch.
            float scale = Math.max(wide / (float) drawable.getIntrinsicWidth(), high / (float) drawable.getIntrinsicHeight());
            int w = Math.round(drawable.getIntrinsicWidth() * scale), h = Math.round(drawable.getIntrinsicHeight() * scale);
            Bitmap bitmap = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888);
            drawable.setBounds((wide - w) / 2, (high - h) / 2, (wide + w) / 2, (high + h) / 2);
            drawable.draw(new Canvas(bitmap));
            return bitmap;
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    /** Calls, alarms and reminders weigh most, then messages. The rest weighs nothing until the person opens it. */
    private static float base(Notification n) {
        String category = n.category;
        if (category == null) return 0f;
        switch (category) {
            case Notification.CATEGORY_CALL:
            case Notification.CATEGORY_ALARM:
            case Notification.CATEGORY_REMINDER:
                return 1.5f;
            case Notification.CATEGORY_MESSAGE:
            case Notification.CATEGORY_EMAIL:
                return 0.5f;
            default:
                return 0f;
        }
    }

    private static boolean useful(StatusBarNotification item) {
        return !item.isOngoing(); // no calls, downloads or music players
    }

    private static boolean isSummary(StatusBarNotification item) {
        return (item.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0;
    }

    private static String words(Notification n, String key) {
        CharSequence value = n.extras == null ? null : n.extras.getCharSequence(key);
        if (value == null) return "";
        String text = value.toString().replace('\n', ' ').trim();
        return text.length() > 200 ? text.substring(0, 200) : text;
    }
}
