package com.alamhardware.salah;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONObject;

/** One alarm for the next "jamat is coming" reminder the page has sent. */
public class JamatScheduler {

    static final String PREFS = "salah_jamat";
    static final String KEY_LIST = "list";   // [{t: epoch ms to remind, n: title, d: text}]
    static final String ACTION = "com.alamhardware.salah.JAMAT";

    static void schedule(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            Intent in = new Intent(c, JamatReceiver.class).setAction(ACTION);

            String raw = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LIST, "[]");
            JSONArray a = new JSONArray(raw);
            long limit = System.currentTimeMillis() + 1500L;
            long best = 0L; String title = "", text = "";
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                long t = o.optLong("t", 0L);
                if (t > limit && (best == 0L || t < best)) {
                    best = t; title = o.optString("n", "Jamat"); text = o.optString("d", "");
                }
            }
            if (best == 0L) {
                am.cancel(PendingIntent.getBroadcast(c, 88, in, flags));
                return;
            }
            in.putExtra("title", title).putExtra("text", text);
            PendingIntent pi = PendingIntent.getBroadcast(c, 88, in, flags);
            PendingIntent show = PendingIntent.getActivity(c, 89, new Intent(c, MainActivity.class), flags);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(best, show), pi);
        } catch (Exception ignored) { }
    }
}
