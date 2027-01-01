package com.alamhardware.salah;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AzanReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (AzanScheduler.ACTION_AZAN.equals(intent.getAction())) {
            try {
                AzanScheduler.play(context, intent.getStringExtra("name"), intent.getStringExtra("key"));
            } catch (Exception ignored) { }
        }
        // After an alarm, a reboot or an app update, set the next one.
        AzanScheduler.schedule(context);
    }
}
