package com.tulsigroups.apphub;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** Opens the shelf from the quick settings: swipe down, 1 tap. */
public class ShelfTile extends TileService {
    @Override
    public void onClick() {
        Intent open = new Intent(this, ShelfActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            // From Android 14 an app that aims at 34 or higher may not pass an Intent here: it throws. A PendingIntent is the way.
            // By reflection, so that the project also builds with the SDK 23.
            try {
                PendingIntent pending = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                TileService.class.getMethod("startActivityAndCollapse", PendingIntent.class).invoke(this, pending);
            } catch (Exception e) {
                try {
                    startActivity(open);
                } catch (RuntimeException ignored) {
                    // The shelf can still be opened from the launcher.
                }
            }
            return;
        }
        startActivityAndCollapse(open);
    }
}
