package com.tulsigroups.apphub;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Looper;
import android.os.Process;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Which apps the person opens from the Hub, most and lately, kept in the cache folder (app_usage_cache.json).
 * A cache can be wiped by Android or by "Clear cache": then the list starts again, and nothing the person chose is lost,
 * since pins, hidden apps and the switch live in the normal preferences.
 *
 * Score: each launch adds 1, and a score halves every 7 days (s = s * 2^(-days/7) + 1). So an app that is opened
 * often stands high, and one that was opened often long ago falls behind a new favorite within days.
 * Writing and scoring run on one worker thread, never on the screen thread.
 */
final class Usage {
    private static final String FILE = "app_usage_cache.json";
    private static final double HALF_LIFE_DAYS = 7;
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final int KEEP = 60, SLOTS = 8, MAX_BYTES = 100000;

    static final class Entry {
        final String pkg;
        int count;
        long last;
        /** The score at the time "last". */
        double score;

        Entry(String pkg, int count, long last, double score) {
            this.pkg = pkg;
            this.count = count;
            this.last = last;
            this.score = score;
        }

        double now(long now) {
            return score * Math.pow(0.5, Math.max(0, now - last) / (double) DAY / HALF_LIFE_DAYS);
        }
    }

    private static final Object LOCK = new Object();
    /** Null until read. Changed only under LOCK. */
    private static Map<String, Entry> model;
    private static volatile boolean warming;
    private static final ThreadPoolExecutor WORK = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>());

    static {
        WORK.allowCoreThreadTimeOut(true); // no thread stays when there is nothing to do
    }

    private Usage() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("usage", Context.MODE_PRIVATE);
    }

    static boolean tracking(Context context) {
        return Look.on(context, Look.USAGE); // on from the first start
    }

    // ---- Cache file

    private static File file(Context context) {
        return new File(context.getCacheDir(), FILE);
    }

    /** A missing, damaged or too large file reads as an empty list. */
    private static Map<String, Entry> read(Context context) {
        Map<String, Entry> entries = new LinkedHashMap<>();
        File file = file(context);
        if (!file.isFile()) return entries;
        try {
            if (file.length() > MAX_BYTES) throw new IOException("too large");
            InputStream in = new FileInputStream(file);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try {
                byte[] buffer = new byte[4096];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            } finally {
                in.close();
            }
            JSONArray list = new JSONObject(new String(out.toByteArray(), Charset.forName("UTF-8"))).getJSONArray("apps");
            for (int i = 0; i < list.length(); i++) {
                JSONObject one = list.optJSONObject(i);
                if (one == null) continue;
                String pkg = one.optString("p");
                double score = one.optDouble("s", 0);
                if (pkg.isEmpty() || Double.isNaN(score) || score <= 0) continue;
                entries.put(pkg, new Entry(pkg, Math.max(1, one.optInt("n", 1)), one.optLong("t", 0), score));
            }
        } catch (IOException | JSONException | RuntimeException e) {
            entries.clear();
            //noinspection ResultOfMethodCallIgnored
            file.delete(); // start again with a clean file
        }
        return entries;
    }

    /** Whole file or nothing: written to a side file, then renamed. Call with LOCK held. */
    private static void write(Context context) {
        if (model == null) return;
        long now = System.currentTimeMillis();
        List<Entry> list = new ArrayList<>(model.values());
        Collections.sort(list, byScore(now));
        while (list.size() > KEEP || !list.isEmpty() && list.get(list.size() - 1).now(now) < 0.02) list.remove(list.size() - 1);
        model.clear();
        JSONArray apps = new JSONArray();
        try {
            for (Entry e : list) {
                model.put(e.pkg, e);
                apps.put(new JSONObject().put("p", e.pkg).put("n", e.count).put("t", e.last).put("s", Math.round(e.score * 1000) / 1000.0));
            }
            byte[] bytes = new JSONObject().put("v", 1).put("apps", apps).toString().getBytes(Charset.forName("UTF-8"));
            File side = new File(context.getCacheDir(), FILE + ".tmp");
            FileOutputStream out = new FileOutputStream(side);
            try {
                out.write(bytes);
            } finally {
                out.close();
            }
            File target = file(context);
            if (!side.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                //noinspection ResultOfMethodCallIgnored
                side.renameTo(target);
            }
        } catch (IOException | JSONException | RuntimeException e) {
            // The list stays in memory. It is tried again at the next change.
        }
    }

    private static Comparator<Entry> byScore(final long now) {
        return new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int order = Double.compare(b.now(now), a.now(now));
                if (order != 0) return order;
                order = Long.compare(b.last, a.last);
                return order != 0 ? order : a.pkg.compareTo(b.pkg);
            }
        };
    }

    private static boolean onScreenThread() {
        return Looper.myLooper() == Looper.getMainLooper();
    }

    /** Reads the cache off the screen thread, so that the first draw does not wait for the disk. */
    static void warm(final Context context) {
        final Context app = context.getApplicationContext();
        if (app == null) return;
        synchronized (LOCK) {
            if (model != null || warming) return;
            warming = true;
        }
        WORK.execute(new Runnable() {
            @Override
            public void run() {
                synchronized (LOCK) {
                    if (model == null) model = read(app);
                }
                warming = false;
                Store.changed(app);
            }
        });
    }

    // ---- Counting

    /** An app was opened from the Hub. Counted off the screen thread; the shelf and widgets are drawn again after. */
    static void launched(final Context context, final String pkg) {
        final Context app = context.getApplicationContext();
        if (app == null || pkg == null || pkg.isEmpty() || pkg.equals(app.getPackageName()) || !tracking(app)) return;
        WORK.execute(new Runnable() {
            @Override
            public void run() {
                synchronized (LOCK) {
                    if (model == null) model = read(app);
                    long now = System.currentTimeMillis();
                    Entry entry = model.get(pkg);
                    if (entry == null) model.put(pkg, new Entry(pkg, 1, now, 1));
                    else {
                        entry.score = entry.now(now) + 1;
                        entry.count++;
                        entry.last = now;
                    }
                    write(app);
                }
                Store.changed(app);
            }
        });
    }

    /** Apps that are gone leave the list. */
    private static void forget(final Context context, final List<String> gone) {
        if (gone.isEmpty()) return;
        WORK.execute(new Runnable() {
            @Override
            public void run() {
                synchronized (LOCK) {
                    if (model == null) return;
                    for (String pkg : gone) model.remove(pkg);
                    write(context);
                }
            }
        });
    }

    static void reset(final Context context) {
        final Context app = context.getApplicationContext();
        if (app == null) return;
        prefs(app).edit().remove("hidden").remove("seededAt").apply();
        WORK.execute(new Runnable() {
            @Override
            public void run() {
                synchronized (LOCK) {
                    model = new LinkedHashMap<>();
                    //noinspection ResultOfMethodCallIgnored
                    file(app).delete();
                }
                Store.changed(app);
            }
        });
    }

    /** The cache as a list, best first, as of now. Empty while the cache is still being read on the screen thread. */
    private static List<Entry> ranked(Context context) {
        synchronized (LOCK) {
            if (model == null) {
                if (onScreenThread()) {
                    warm(context);
                    return new ArrayList<>();
                }
                model = read(context);
            }
            List<Entry> list = new ArrayList<>();
            for (Entry e : model.values()) list.add(new Entry(e.pkg, e.count, e.last, e.score));
            Collections.sort(list, byScore(System.currentTimeMillis()));
            return list;
        }
    }

    // ---- Hidden apps: a choice of the person, so in preferences, not in the cache

    static Set<String> hidden(Context context) {
        return new HashSet<>(prefs(context).getStringSet("hidden", new HashSet<String>()));
    }

    static void hide(Context context, String pkg) {
        Set<String> hidden = hidden(context);
        hidden.add(pkg);
        prefs(context).edit().putStringSet("hidden", hidden).apply();
        Store.changed(context);
    }

    static void showAll(Context context) {
        prefs(context).edit().remove("hidden").apply();
        Store.changed(context);
    }

    // ---- The Frequent group

    /**
     * The apps of the group "Frequent", as component names: first the ones that the person pinned, then the best ranked,
     * then the apps of "My apps" for a start that has no history yet. Never more than SLOTS. Apps that are gone are skipped.
     */
    static List<String> frequent(Context context) {
        PackageManager pm = context.getPackageManager();
        Set<String> hidden = hidden(context);
        List<String> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (String id : Apps.pinned(context, Groups.FREQUENT)) {
            ComponentName component = ComponentName.unflattenFromString(id);
            if (component == null || pm.getLaunchIntentForPackage(component.getPackageName()) == null) continue;
            if (used.add(component.getPackageName())) out.add(id);
        }
        List<String> gone = new ArrayList<>();
        for (Entry entry : ranked(context)) {
            if (out.size() >= SLOTS) break;
            if (hidden.contains(entry.pkg) || used.contains(entry.pkg)) continue;
            Intent launch = pm.getLaunchIntentForPackage(entry.pkg);
            if (launch == null || launch.getComponent() == null) {
                gone.add(entry.pkg); // uninstalled: leaves the cache
                continue;
            }
            used.add(entry.pkg);
            out.add(launch.getComponent().flattenToString());
        }
        forget(context.getApplicationContext(), gone);
        if (out.size() < SLOTS) {
            for (String id : Apps.picked(context, Groups.MY)) {
                ComponentName component = ComponentName.unflattenFromString(id);
                if (out.size() >= SLOTS) break;
                if (component == null || hidden.contains(component.getPackageName())) continue;
                if (used.add(component.getPackageName())) out.add(id);
            }
        }
        return out;
    }

    // ---- System usage data: optional, and only if the person gave the access in Settings

    static boolean systemAccess(Context context) {
        try {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            return ops != null && ops.checkOpNoThrow("android:get_usage_stats", Process.myUid(), context.getPackageName())
                    == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** At most once in 12 hours: apps that the system saw in use in the last 7 days, and the cache does not know yet. */
    static void seed(Context context) {
        final Context app = context.getApplicationContext();
        if (app == null || !tracking(app) || !systemAccess(app)) return;
        long now = System.currentTimeMillis();
        if (now - prefs(app).getLong("seededAt", 0) < 12 * 60 * 60 * 1000L) return;
        prefs(app).edit().putLong("seededAt", now).apply();
        WORK.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    UsageStatsManager manager = (UsageStatsManager) app.getSystemService(Context.USAGE_STATS_SERVICE);
                    if (manager == null) return;
                    long end = System.currentTimeMillis();
                    Map<String, UsageStats> stats = manager.queryAndAggregateUsageStats(end - 7 * DAY, end);
                    if (stats == null) return;
                    List<UsageStats> used = new ArrayList<>();
                    for (UsageStats one : stats.values())
                        if (one != null && one.getTotalTimeInForeground() >= 60000 && one.getLastTimeUsed() > 0) used.add(one);
                    Collections.sort(used, new Comparator<UsageStats>() {
                        @Override
                        public int compare(UsageStats a, UsageStats b) {
                            return Long.compare(b.getTotalTimeInForeground(), a.getTotalTimeInForeground());
                        }
                    });
                    PackageManager pm = app.getPackageManager();
                    synchronized (LOCK) {
                        if (model == null) model = read(app);
                        int added = 0;
                        for (UsageStats one : used) {
                            if (added >= 20) break;
                            String pkg = one.getPackageName();
                            if (pkg == null || pkg.equals(app.getPackageName()) || model.containsKey(pkg)) continue;
                            if (pm.getLaunchIntentForPackage(pkg) == null) continue;
                            // One point, and one more for each 10 minutes in the foreground, at most 6.
                            double score = Math.min(6, 1 + one.getTotalTimeInForeground() / 600000.0);
                            model.put(pkg, new Entry(pkg, 1, one.getLastTimeUsed(), score));
                            added++;
                        }
                        if (added > 0) write(app);
                    }
                    Store.changed(app);
                } catch (RuntimeException e) {
                    // The access was taken back, or the phone refuses: the cache works without it.
                }
            }
        });
    }
}
