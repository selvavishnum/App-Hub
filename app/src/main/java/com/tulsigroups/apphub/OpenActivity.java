package com.tulsigroups.apphub;

import android.app.Activity;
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
    static final String COMPARE = "com.tulsigroups.aicompare";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!open(getIntent())) Toast.makeText(this, COMPARE.equals(getIntent().getStringExtra(PACKAGE))
                ? R.string.need_compare : R.string.not_installed, Toast.LENGTH_LONG).show();
        finish();
    }

    private boolean open(Intent asked) {
        String key = asked.getStringExtra(NOTE);
        NotifyService.Note note = key == null ? null : NotifyService.find(key);
        if (note != null && note.open != null) {
            try {
                startIntentSender(note.open.getIntentSender(), null, 0, 0, 0);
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
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
