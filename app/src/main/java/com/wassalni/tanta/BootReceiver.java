package com.wassalni.tanta;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Fb.prefs(c).getBoolean("online", false)) RingService.start(c);
    }
}
