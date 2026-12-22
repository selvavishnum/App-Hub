package com.tulsigroups.apphub;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Guesses which notifications matter to the person, from what they open.
 *
 * Each time a notification is opened from the Hub, two scores go up by 1: one for the app, one for the
 * chat or sender (its title). A score halves every 14 days. Nothing else is learned: a notification
 * that is never opened costs nothing. The names of senders are kept only as a hash, never as text.
 * Stored in cacheDir/note_priority_cache.json as {k: key, n: opens, t: last time, s: score at t}.
 * It is only a hint: a cleared cache starts the guess again. Banking apps are not learned.
 */
final class Priority {
    private static final String FILE = "note_priority_cache.json";
    private static final double HALF_LIFE_MS = 14d * 24 * 60 * 60 * 1000;
    private static final int MAX = 200;
    /** From this score on, a notification is "important" and stands first. */
    static final float THRESHOLD = 1f;
    private static final float SENDER_WEIGHT = 2f, APP_WEIGHT = 0.4f;

    private static final class Entry {
        int n;
        long t;
        double s;
    }

    private static final Map<String, Entry> entries = new HashMap<>();
    private static boolean loaded;
    /** One worker that ends when idle. */
    private static final ThreadPoolExecutor worker =
            new ThreadPoolExecutor(0, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>());

    private Priority() {
    }

    private static String appKey(String packageName) {
        return "a:" + packageName;
    }

    private static String senderKey(String packageName, String title) {
        return "s:" + packageName + "|" + Integer.toHexString(title == null ? 0 : title.trim().toLowerCase().hashCode());
    }

    private static double now(Entry e, long time) {
        return e.s * Math.pow(0.5, Math.max(0, time - e.t) / HALF_LIFE_MS);
    }

    private static synchronized void load(Context context) {
        if (loaded) return;
        loaded = true;
        File file = new File(context.getCacheDir(), FILE);
        if (!file.exists()) return;
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            JSONArray list = new JSONArray(new String(out.toByteArray(), StandardCharsets.UTF_8));
            for (int i = 0; i < list.length(); i++) {
                JSONObject one = list.optJSONObject(i);
                if (one == null || one.optString("k").isEmpty()) continue;
                Entry e = new Entry();
                e.n = one.optInt("n");
                e.t = one.optLong("t");
                e.s = one.optDouble("s");
                if (Double.isNaN(e.s) || e.s < 0) continue;
                entries.put(one.optString("k"), e);
            }
        } catch (IOException | JSONException e) {
            entries.clear(); // damaged: start again, it is only a guess
        }
    }

    /** The person opened this notification. */
    static void tapped(Context context, NotifyService.Note note, boolean bank) {
        if (bank || note == null) return;
        final Context app = context.getApplicationContext();
        worker.execute(new Runnable() {
            @Override
            public void run() {
                load(app);
                long time = System.currentTimeMillis();
                synchronized (Priority.class) {
                    bump(appKey(note.packageName), time);
                    bump(senderKey(note.packageName, note.title), time);
                    trim();
                }
                write(app);
            }
        });
    }

    private static void bump(String key, long time) {
        Entry e = entries.get(key);
        if (e == null) {
            e = new Entry();
            entries.put(key, e);
        }
        e.s = now(e, time) + 1;
        e.t = time;
        e.n++;
    }

    private static void trim() {
        while (entries.size() > MAX) {
            String worst = null;
            double low = Double.MAX_VALUE;
            long time = System.currentTimeMillis();
            for (Map.Entry<String, Entry> one : entries.entrySet()) {
                double value = now(one.getValue(), time);
                if (value < low) {
                    low = value;
                    worst = one.getKey();
                }
            }
            if (worst == null) return;
            entries.remove(worst);
        }
    }

    /** Written whole through a side file, so that a cut in the middle never leaves a damaged file. */
    private static synchronized void write(Context context) {
        JSONArray list = new JSONArray();
        try {
            for (Map.Entry<String, Entry> one : entries.entrySet())
                list.put(new JSONObject().put("k", one.getKey()).put("n", one.getValue().n).put("t", one.getValue().t).put("s", one.getValue().s));
            File file = new File(context.getCacheDir(), FILE);
            File side = new File(context.getCacheDir(), FILE + ".tmp");
            try (FileOutputStream out = new FileOutputStream(side)) {
                out.write(list.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (!side.renameTo(file)) side.delete();
        } catch (IOException | JSONException e) {
            // a cache: losing one write costs nothing
        }
    }

    /** How much this notification matters: what was learned, plus what the app says about it (call, alarm, message). */
    static synchronized float score(Context context, NotifyService.Note note) {
        load(context.getApplicationContext());
        long time = System.currentTimeMillis();
        Entry sender = entries.get(senderKey(note.packageName, note.title));
        Entry app = entries.get(appKey(note.packageName));
        double learned = (sender == null ? 0 : SENDER_WEIGHT * now(sender, time)) + (app == null ? 0 : APP_WEIGHT * now(app, time));
        return (float) (learned + note.base);
    }
}
