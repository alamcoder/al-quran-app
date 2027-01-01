package com.alamhardware.salah;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** Sets one alarm for the next prayer start that has azan turned on. */
public class AzanScheduler {

    static final String PREFS = "salah_azan";
    static final String KEY_ON = "on";        // comma list, e.g. "fajr,dhuhr,asr"
    static final String KEY_URI = "uri";      // azan file chosen by the user
    static final String KEY_FILE = "file";    // its display name
    static final String ACTION_AZAN = "com.alamhardware.salah.AZAN";

    static void schedule(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            Intent in = new Intent(c, AzanReceiver.class).setAction(ACTION_AZAN);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;

            String on = "," + c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ON, "") + ",";
            String snap = c.getSharedPreferences(SalahWidget.PREFS, Context.MODE_PRIVATE).getString(SalahWidget.KEY, null);

            long best = 0L; String bestName = "", bestKey = "";
            if (snap != null && on.length() > 2) {
                JSONArray w = new JSONObject(snap).optJSONArray("windows");
                long limit = System.currentTimeMillis() + 2000L;
                for (int i = 0; w != null && i < w.length(); i++) {
                    JSONObject o = w.getJSONObject(i);
                    long s = o.optLong("s", 0L);
                    if (s > limit && on.contains("," + o.optString("p") + ",") && (best == 0L || s < best)) {
                        best = s; bestName = o.optString("n", "Salah"); bestKey = o.optString("p", "");
                    }
                }
            }
            if (best == 0L) {
                PendingIntent old = PendingIntent.getBroadcast(c, 77, in, flags);
                am.cancel(old);
                return;
            }
            in.putExtra("name", bestName).putExtra("key", bestKey);
            PendingIntent pi = PendingIntent.getBroadcast(c, 77, in, flags);
            PendingIntent show = PendingIntent.getActivity(c, 78, new Intent(c, MainActivity.class), flags);
            // An alarm-clock alarm is exact and needs no special permission.
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(best, show), pi);
        } catch (Exception ignored) { }
    }

    static void play(Context c, String name, String key) {
        Intent s = new Intent(c, AzanService.class).putExtra("name", name).putExtra("key", key);
        if (android.os.Build.VERSION.SDK_INT >= 26) c.startForegroundService(s);
        else c.startService(s);
    }

    static void stop(Context c) {
        c.startService(new Intent(c, AzanService.class).setAction(AzanService.ACTION_STOP));
    }
}
