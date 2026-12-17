package com.tulsigroups.apphub;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The installed apps, and the ones that the person picked, in their order. */
final class Apps {
    static final class App {
        final ComponentName component;
        final String label;
        Bitmap icon;

        App(ComponentName component, String label) {
            this.component = component;
            this.label = label;
        }

        String id() {
            return component.flattenToString();
        }
    }

    private Apps() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("hub", Context.MODE_PRIVATE);
    }

    static List<App> installed(Context context) {
        PackageManager pm = context.getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<App> apps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
            if (info.activityInfo.packageName.equals(context.getPackageName())) continue;
            App app = new App(new ComponentName(info.activityInfo.packageName, info.activityInfo.name),
                    String.valueOf(info.loadLabel(pm)));
            if (seen.add(app.id())) apps.add(app);
        }
        Collections.sort(apps, new Comparator<App>() {
            @Override
            public int compare(App a, App b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return apps;
    }

    /** The first version had one list, under "apps". It stays the group "my". */
    private static String key(String group) {
        return Groups.MY.equals(group) ? "apps" : "apps_" + group;
    }

    static synchronized List<String> picked(Context context, String group) {
        String saved = prefs(context).getString(key(group), null);
        if (saved != null) {
            return saved.isEmpty() ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(saved.split("\n")));
        }
        Groups.Group wanted = Groups.get(group);
        List<String> ids = new ArrayList<>();
        List<App> installed = installed(context);
        for (String name : wanted.known)
            for (App app : installed)
                if (app.component.getPackageName().equals(name) && !ids.contains(app.id())) {
                    ids.add(app.id());
                    break;
                }
        for (App app : installed)
            if (!wanted.known.contains(app.component.getPackageName())
                    && wanted.fits(app.component.getPackageName(), app.label)) ids.add(app.id());
        save(context, group, ids);
        return ids;
    }

    static void save(Context context, String group, List<String> ids) {
        prefs(context).edit().putString(key(group), TextUtils.join("\n", ids)).apply();
        Store.changed(context);
    }

    static Set<String> pickedPackages(Context context, String group) {
        Set<String> names = new HashSet<>();
        for (String id : picked(context, group)) {
            ComponentName component = ComponentName.unflattenFromString(id);
            if (component != null) names.add(component.getPackageName());
        }
        return names;
    }

    /** The full app, as from its icon. Null if it is gone. */
    static Intent launchIntent(Context context, ComponentName component) {
        Intent exact = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component);
        PackageManager pm = context.getPackageManager();
        // An update of an app can rename its first screen: then ask for the new one.
        Intent intent = pm.resolveActivity(exact, 0) != null ? exact : pm.getLaunchIntentForPackage(component.getPackageName());
        if (intent != null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return intent;
    }

    static String label(Context context, String packageName) {
        PackageManager pm = context.getPackageManager();
        try {
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    static Bitmap icon(Context context, String packageName, ComponentName component, int dp) {
        PackageManager pm = context.getPackageManager();
        Drawable drawable;
        try {
            drawable = component != null ? pm.getActivityIcon(component) : pm.getApplicationIcon(packageName);
        } catch (PackageManager.NameNotFoundException e) {
            drawable = pm.getDefaultActivityIcon();
        }
        int size = Math.min(144, Math.round(dp * context.getResources().getDisplayMetrics().density));
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, size, size);
        drawable.draw(new Canvas(bitmap));
        return bitmap;
    }

    static boolean canReadNotifications(Context context) {
        String on = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        if (on == null) return false;
        for (String name : on.split(":")) {
            ComponentName component = ComponentName.unflattenFromString(name);
            if (component != null && component.getPackageName().equals(context.getPackageName())) return true;
        }
        return false;
    }
}
