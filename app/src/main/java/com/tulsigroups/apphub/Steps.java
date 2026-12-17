package com.tulsigroups.apphub;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Steps of today, from the step counter of the phone. The sensor counts by itself, also while this app is closed,
 * as a total since the phone started. So nothing runs in the background: the total is read when the shelf is open,
 * when a widget updates, and once near midnight, and today's steps are the change since the last reading.
 * Everything stays on the phone.
 */
final class Steps {
    static final String PERMISSION = "android.permission.ACTIVITY_RECOGNITION";
    static final int READY = 0, NO_SENSOR = 1, NEEDS_PERMISSION = 2;
    static final int[] GOALS = {5000, 8000, 10000, 12000, 15000};
    static final int DEFAULT_GOAL = 8000;

    private static final int DAYS = 14;
    private static final long PUSH_EVERY = 60000;
    private static long pushed;

    private Steps() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("steps", Context.MODE_PRIVATE);
    }

    // ---- State of the sensor and the permission

    private static Sensor sensor(Context context) {
        SensorManager manager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        return manager == null ? null : manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
    }

    static boolean granted(Context context) {
        // Before Android 10 there is nothing to ask.
        return Build.VERSION.SDK_INT < 29 || context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    static int status(Context context) {
        if (sensor(context) == null) return NO_SENSOR;
        return granted(context) ? READY : NEEDS_PERMISSION;
    }

    /** True once the person was asked. After two refusals Android does not ask again: then App info is the way. */
    static boolean asked(Context context) {
        return prefs(context).getBoolean("asked", false);
    }

    static void setAsked(Context context) {
        prefs(context).edit().putBoolean("asked", true).apply();
    }

    // ---- Goal

    static int goal(Context context) {
        int goal = prefs(context).getInt("goal", DEFAULT_GOAL);
        return goal < 1000 || goal > 100000 ? DEFAULT_GOAL : goal;
    }

    static void setGoal(Context context, int goal) {
        prefs(context).edit().putInt("goal", Math.max(1000, Math.min(100000, goal))).apply();
        Store.changed(context);
    }

    // ---- Steps by day

    private static String dayKey(long millis) {
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(millis);
        return String.valueOf(day.get(Calendar.YEAR) * 10000 + (day.get(Calendar.MONTH) + 1) * 100 + day.get(Calendar.DAY_OF_MONTH));
    }

    /** Steps of today. A new day reads 0 at once, before any reading has come in. */
    static int today(Context context) {
        SharedPreferences prefs = prefs(context);
        return dayKey(System.currentTimeMillis()).equals(prefs.getString("day", null)) ? Math.max(0, prefs.getInt("today", 0)) : 0;
    }

    static int percent(Context context) {
        return (int) Math.min(999, today(context) * 100L / goal(context));
    }

    /** The last seven days, today last. Days without a reading are 0. */
    static int[] week(Context context) {
        Map<String, Integer> days = history(prefs(context).getString("history", ""));
        int[] week = new int[7];
        Calendar day = Calendar.getInstance();
        for (int i = 6; i >= 0; i--) {
            Integer saved = days.get(dayKey(day.getTimeInMillis()));
            week[i] = saved == null ? 0 : saved;
            day.add(Calendar.DAY_OF_MONTH, -1);
        }
        week[6] = today(context);
        return week;
    }

    private static Map<String, Integer> history(String saved) {
        Map<String, Integer> days = new TreeMap<>();
        if (saved == null || saved.isEmpty()) return days;
        for (String one : saved.split(";")) {
            String[] part = one.split(":");
            if (part.length != 2) continue;
            try {
                days.put(part[0], Integer.parseInt(part[1]));
            } catch (NumberFormatException e) {
                // A damaged day is left out.
            }
        }
        return days;
    }

    private static String history(Map<String, Integer> days) {
        List<String> keys = new ArrayList<>(days.keySet());
        StringBuilder text = new StringBuilder();
        for (int i = Math.max(0, keys.size() - DAYS); i < keys.size(); i++)
            text.append(text.length() == 0 ? "" : ";").append(keys.get(i)).append(':').append(days.get(keys.get(i)));
        return text.toString();
    }

    /** Takes in one reading of the counter: the total of steps since the phone started. */
    static synchronized void record(Context context, long total) {
        if (total < 0) return;
        SharedPreferences prefs = prefs(context);
        long now = System.currentTimeMillis();
        String day = dayKey(now), stored = prefs.getString("day", null);
        int today = Math.max(0, prefs.getInt("today", 0));
        Map<String, Integer> days = history(prefs.getString("history", ""));
        boolean newDay = !day.equals(stored);
        if (newDay) {
            if (stored != null) days.put(stored, today);
            today = 0;
        }
        // The first reading only sets the start. A total below the last one means that the phone started again.
        long delta = !prefs.contains("last") ? 0 : total >= prefs.getLong("last", 0) ? total - prefs.getLong("last", 0) : total;
        today = (int) Math.min(999999L, today + delta);
        prefs.edit().putString("day", day).putInt("today", today).putLong("last", total)
                .putString("history", history(days)).apply();
        // The widgets are drawn again at most once a minute, or at once for a new day.
        if (newDay || delta > 0 && now - pushed > PUSH_EVERY) {
            pushed = now;
            Store.changed(context);
        }
    }

    static String format(int number) {
        return NumberFormat.getIntegerInstance().format(number);
    }

    // ---- Reading the sensor

    /**
     * Listens while a screen is open, then stops. The sensor sends its latest total when it is registered,
     * and again when steps are taken.
     */
    static final class Watch implements SensorEventListener {
        private final Context context;
        private final Runnable changed;
        private SensorManager manager;
        private boolean on;

        Watch(Context context, Runnable changed) {
            this.context = context.getApplicationContext();
            this.changed = changed;
        }

        void start() {
            if (on || status(context) != READY) return;
            try {
                manager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
                Sensor counter = sensor(context);
                on = manager != null && counter != null && manager.registerListener(this, counter, SensorManager.SENSOR_DELAY_NORMAL);
            } catch (RuntimeException e) {
                on = false; // a phone that refuses the sensor: the card shows the last total
            }
        }

        void stop() {
            if (!on) return;
            on = false;
            try {
                manager.unregisterListener(this);
            } catch (RuntimeException e) {
                // Already gone.
            }
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.values == null || event.values.length == 0) return;
            record(context, (long) event.values[0]);
            if (changed != null) changed.run();
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    }

    /** One reading, then it lets go of the sensor. For a widget or the alarm: done runs once, with or without a reading. */
    static void sampleOnce(final Context context, final Runnable done) {
        final Context app = context.getApplicationContext();
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] finished = {false};
        final SensorManager manager = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
        final Sensor counter = status(app) == READY ? sensor(app) : null;
        if (manager == null || counter == null) {
            done.run();
            return;
        }
        final SensorEventListener listener = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                if (finished[0] || event == null || event.values == null || event.values.length == 0) return;
                finished[0] = true;
                manager.unregisterListener(this);
                handler.removeCallbacksAndMessages(null);
                record(app, (long) event.values[0]);
                done.run();
            }

            @Override
            public void onAccuracyChanged(Sensor sensor, int accuracy) {
            }
        };
        boolean ok;
        try {
            ok = manager.registerListener(listener, counter, SensorManager.SENSOR_DELAY_NORMAL);
        } catch (RuntimeException e) {
            ok = false;
        }
        if (!ok) {
            done.run();
            return;
        }
        // Some phones send nothing until a step is taken: do not wait for it.
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (finished[0]) return;
                finished[0] = true;
                manager.unregisterListener(listener);
                done.run();
            }
        }, 4000);
    }

    // ---- The alarm near midnight, so that the steps of the evening stay with that day

    /** One inexact alarm at about 23:57. It needs no permission and does not wake the phone more than once a day. */
    static void schedule(Context context) {
        if (status(context) != READY) return;
        try {
            AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarms == null) return;
            Calendar at = Calendar.getInstance();
            at.set(Calendar.HOUR_OF_DAY, 23);
            at.set(Calendar.MINUTE, 57);
            at.set(Calendar.SECOND, 0);
            at.set(Calendar.MILLISECOND, 0);
            if (at.getTimeInMillis() <= System.currentTimeMillis() + 60000) at.add(Calendar.DAY_OF_MONTH, 1);
            PendingIntent fire = PendingIntent.getBroadcast(context, 5, new Intent(context, StepReceiver.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            alarms.setAndAllowWhileIdle(AlarmManager.RTC, at.getTimeInMillis(), fire);
        } catch (RuntimeException e) {
            // No alarm: the steps are still read when the app or a widget updates.
        }
    }

    // ---- Goal sheet

    static void chooseGoal(Activity activity, final Runnable after) {
        final Context context = activity.getApplicationContext();
        List<Ui.Choice> choices = new ArrayList<>();
        for (final int goal : GOALS)
            choices.add(new Ui.Choice(activity.getString(R.string.steps_goal_choice, format(goal)), Ui.INK, goal == goal(context), new Runnable() {
                @Override
                public void run() {
                    setGoal(context, goal);
                    if (after != null) after.run();
                }
            }));
        Ui.sheet(activity, activity.getString(R.string.s_goal), choices);
    }
}
