package com.tulsigroups.apphub;

import android.content.Intent;
import android.service.quicksettings.TileService;

/** Opens the shelf from the quick settings: swipe down, 1 tap. */
public class ShelfTile extends TileService {
    @Override
    public void onClick() {
        startActivityAndCollapse(new Intent(this, ShelfActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
