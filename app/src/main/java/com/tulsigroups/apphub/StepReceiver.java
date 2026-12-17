package com.tulsigroups.apphub;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The alarm near midnight: reads the step counter once, so that the evening stays with its day. Then sets the next alarm. */
public class StepReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        final PendingResult result = goAsync();
        Steps.sampleOnce(app, new Runnable() {
            @Override
            public void run() {
                try {
                    Steps.schedule(app);
                    HubWidget.refresh(app);
                } finally {
                    result.finish();
                }
            }
        });
    }
}
