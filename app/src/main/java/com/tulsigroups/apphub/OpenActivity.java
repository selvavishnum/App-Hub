package com.tulsigroups.apphub;

import android.app.Activity;
import android.os.Build;
import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/** Opens the app itself, never a web link. A notification opens the very chat or video that it is about. */
public class OpenActivity extends Activity {
    static final String APP = "app";
    static final String NOTE = "note";
    static final String PACKAGE = "package";
    static final String LINK = "link";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!open(getIntent())) Toast.makeText(this, R.string.not_installed, Toast.LENGTH_LONG).show();
        finish();
    }

    /**
     * Android 14 and later: the app that sends another app's PendingIntent says so, or the start may be refused.
     * The person has just tapped, so it is allowed. By reflection (API 34), so that the project also builds with the SDK 23.
     */
    private static Bundle allowStart() {
        if (Build.VERSION.SDK_INT < 34) return null;
        try {
            ActivityOptions options = ActivityOptions.makeBasic();
            ActivityOptions.class.getMethod("setPendingIntentBackgroundActivityStartMode", int.class).invoke(options, 1);
            return options.toBundle();
        } catch (Exception e) {
            return null;
        }
    }

    private boolean open(Intent asked) {
        String key = asked.getStringExtra(NOTE);
        NotifyService.Note note = key == null ? null : NotifyService.find(key);
        if (note != null) {
            // The person opened it: that is the sign that it matters. Banking apps are not learned.
            Priority.tapped(this, note, Groups.isBank(note.packageName, Apps.label(this, note.packageName)));
        }
        if (note != null && note.open != null) {
            try {
                startIntentSender(note.open.getIntentSender(), null, 0, 0, 0, allowStart());
                return true;
            } catch (Exception e) {
                // It has run out: open the app instead.
            }
        }
        String link = asked.getStringExtra(LINK);
        if (link != null) {
            try {
                // With its package set, this opens a page inside the app, never the browser.
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(asked.getStringExtra(PACKAGE))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (RuntimeException e) {
                // The app does not take it: open the app instead.
            }
        }
        Intent launch = null;
        String id = asked.getStringExtra(APP);
        ComponentName component = id == null ? null : ComponentName.unflattenFromString(id);
        if (component != null) launch = Apps.launchIntent(this, component);
        else if (asked.getStringExtra(PACKAGE) != null)
            launch = getPackageManager().getLaunchIntentForPackage(asked.getStringExtra(PACKAGE));
        if (launch == null) return false;
        try {
            startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (component != null) Usage.launched(this, component.getPackageName());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
