package com.alamhardware.salah;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Home-screen widget: date, time left in the current prayer, a button to tick that prayer,
 * prayers left today, qaza and achievement.
 *
 * The page sends a snapshot (prayer windows, achievement, qaza, ticks) whenever it changes.
 * The widget works out the live values from that snapshot, so it keeps ticking even when the
 * app is closed. Ticks made on the widget are kept in "pending" until the app opens and
 * copies them into the tracker.
 */
public class SalahWidget extends AppWidgetProvider {

    static final String PREFS = "salah_widget";
    static final String KEY = "snapshot";
    static final String KEY_PENDING = "pending";
    static final String ACTION_REFRESH = "com.alamhardware.salah.REFRESH";
    static final String ACTION_TOGGLE = "com.alamhardware.salah.TOGGLE";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        refreshAll(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent == null || intent.getAction() == null) return;
        if (ACTION_REFRESH.equals(intent.getAction())
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            refreshAll(context);
        } else if (ACTION_TOGGLE.equals(intent.getAction())) {
            toggle(context, intent.getStringExtra("k"), intent.getStringExtra("p"));
            refreshAll(context);
        }
    }

    @Override
    public void onDisabled(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(refreshIntent(context));
    }

    private static PendingIntent refreshIntent(Context c) {
        Intent i = new Intent(c, SalahWidget.class);
        i.setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, SalahWidget.class));
        if (ids == null || ids.length == 0) return;
        long[] nextBoundary = new long[]{0L};
        RemoteViews views = build(context, nextBoundary);
        manager.updateAppWidget(ids, views);
        schedule(context, nextBoundary[0]);
    }

    private static void schedule(Context c, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = refreshIntent(c);
        am.cancel(pi);
        if (at > 0) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + 1500L, pi);
        }
    }

    /** Ticks or un-ticks one prayer from the widget. It is stored until the app opens. */
    private static void toggle(Context c, String day, String key) {
        if (day == null || key == null) return;
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONObject snap = new JSONObject(sp.getString(KEY, "{}"));
            JSONObject pend = new JSONObject(sp.getString(KEY_PENDING, "{}"));
            boolean doneNow = isDone(snap.optJSONObject("done"), pend, day, key);
            JSONObject d = pend.optJSONObject(day);
            if (d == null) {
                d = new JSONObject();
                pend.put(day, d);
            }
            d.put(key, !doneNow);
            sp.edit().putString(KEY_PENDING, pend.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** A tick made on the widget wins over what the page last reported. */
    private static boolean isDone(JSONObject done, JSONObject pend, String day, String key) {
        if (pend != null) {
            JSONObject pd = pend.optJSONObject(day);
            if (pd != null && pd.has(key)) return pd.optBoolean(key, false);
        }
        if (done == null) return false;
        JSONArray a = done.optJSONArray(day);
        if (a == null) return false;
        for (int i = 0; i < a.length(); i++) {
            if (key.equals(a.optString(i))) return true;
        }
        return false;
    }

    private static int themeFor(String key) {
        if ("fajr".equals(key)) return R.drawable.widget_bg_fajr;
        if ("dhuhr".equals(key)) return R.drawable.widget_bg_dhuhr;
        if ("asr".equals(key)) return R.drawable.widget_bg_asr;
        if ("maghrib".equals(key)) return R.drawable.widget_bg_maghrib;
        if ("isha".equals(key)) return R.drawable.widget_bg_isha;
        return R.drawable.widget_bg;
    }

    private static final String[] HIJRI_MONTHS = {"Muharram", "Safar", "Rabi' al-awwal", "Rabi' al-thani",
            "Jumada al-awwal", "Jumada al-thani", "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"};

    private static String arabicDigits(int n) {
        StringBuilder b = new StringBuilder();
        for (char c : String.valueOf(n).toCharArray()) b.append((char) ('\u0660' + (c - '0')));
        return b.toString();
    }

    // Hijri date with our own month names (the phone's names can be wrong) and Arabic digits
    private static String hijriText(long nowMs, String zoneId, int offsetDays) {
        try {
            android.icu.text.SimpleDateFormat hf = new android.icu.text.SimpleDateFormat(
                    "d M y", new android.icu.util.ULocale("en@calendar=islamic-umalqura;numbers=latn"));
            hf.setTimeZone(android.icu.util.TimeZone.getTimeZone(zoneId));
            String[] p = hf.format(new Date(nowMs + offsetDays * 86400000L)).trim().split("\\s+");
            int d = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]), y = Integer.parseInt(p[2]);
            if (d >= 1 && d <= 30 && m >= 1 && m <= 12 && y > 1300 && y < 1700) {
                return arabicDigits(d) + " " + HIJRI_MONTHS[m - 1] + " " + arabicDigits(y);
            }
        } catch (Exception ignored) { }
        return "";
    }

    private static void showMessage(RemoteViews rv, String message) {
        rv.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg);
        rv.setTextViewText(R.id.widget_name, "Alam Salah");
        rv.setTextViewText(R.id.widget_date, "");
        rv.setTextViewText(R.id.widget_pct_ontime, "-");
        rv.setTextViewText(R.id.widget_pct_qaza, "-");
        rv.setTextViewText(R.id.widget_label, message);
        rv.setViewVisibility(R.id.widget_timer, View.GONE);
        rv.setViewVisibility(R.id.widget_check_box, View.INVISIBLE);
        rv.setTextViewText(R.id.widget_left, "-");
        rv.setTextViewText(R.id.widget_qaza, "-");
        rv.setViewVisibility(R.id.widget_warn, View.GONE);
        rv.setTextViewText(R.id.widget_next_name, "Next");
        rv.setTextViewText(R.id.widget_next_time, "-");
        rv.setTextViewText(R.id.widget_pct, "-");
        rv.setTextColor(R.id.widget_pct, Color.parseColor("#8FB1B0"));
        rv.setProgressBar(R.id.widget_bar, 100, 0, false);
    }

    private static RemoteViews build(Context c, long[] nextBoundary) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_salah);

        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_root, open);

        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String json = sp.getString(KEY, null);
        if (json == null) {
            showMessage(rv, "Open the Alam Salah app once to load your data");
            return rv;
        }

        try {
            JSONObject o = new JSONObject(json);
            JSONArray windows = o.getJSONArray("windows");
            JSONObject done = o.optJSONObject("done");
            JSONObject pend;
            try {
                pend = new JSONObject(sp.getString(KEY_PENDING, "{}"));
            } catch (Exception e) {
                pend = new JSONObject();
            }

            String zoneId = o.optString("zone", "Asia/Dhaka");
            SimpleDateFormat dayFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            dayFmt.setTimeZone(TimeZone.getTimeZone(zoneId));
            long now = System.currentTimeMillis();
            String today = dayFmt.format(new Date(now));

            // Numbers the page reported at time "at"; the widget adds what changed since then.
            long at = o.optLong("at", 0L);
            String start = o.optString("start", "");
            boolean hasCounts = o.has("doneN") && o.has("missedN") && at > 0L;
            int endedMissed = 0;

            String curName = null, curKey = null, curDay = null, nextName = null;
            long curEnd = 0L, nextStart = 0L, boundary = 0L;
            int left = 0;
            boolean any = false;

            for (int i = 0; i < windows.length(); i++) {
                JSONObject w = windows.getJSONObject(i);
                long s = w.getLong("s");
                long e = w.getLong("e");
                if (e <= now) {                               // this prayer's time is over
                    // If it ended after the page last reported and was never ticked, it is now missed
                    if (hasCounts && e > at && w.getString("k").compareTo(start) >= 0
                            && !isDone(done, pend, w.getString("k"), w.getString("p"))) {
                        endedMissed++;
                    }
                    continue;
                }
                any = true;

                if (s <= now) {                               // its time is on right now
                    curName = w.getString("n");
                    curKey = w.getString("p");
                    curDay = w.getString("k");
                    curEnd = e;
                } else if (nextName == null || s < nextStart) {
                    nextName = w.getString("n");
                    nextStart = s;
                }

                long b = (s > now) ? s : e;                   // next moment something changes
                if (boundary == 0L || b < boundary) boundary = b;

                // Prayers still open that are not ticked (today's, plus last night's Isha before Fajr)
                if (w.getString("k").compareTo(today) <= 0
                        && !isDone(done, pend, w.getString("k"), w.getString("p"))) {
                    left++;
                }
            }

            // Ticks made on the widget since the page last reported (+1 for a new tick, -1 for an undo)
            int deltaDone = 0;
            java.util.Iterator<String> pendDays = pend.keys();
            while (pendDays.hasNext()) {
                String d = pendDays.next();
                if (d.compareTo(start) < 0) continue;
                JSONObject pd = pend.optJSONObject(d);
                if (pd == null) continue;
                java.util.Iterator<String> pendKeys = pd.keys();
                while (pendKeys.hasNext()) {
                    String pk = pendKeys.next();
                    boolean wantDone = pd.optBoolean(pk, false);
                    boolean wasDone = isDone(done, null, d, pk);
                    if (wantDone && !wasDone) deltaDone++;
                    else if (!wantDone && wasDone) deltaDone--;
                }
            }

            Double pctVal = null, onTimeVal = null, qazaVal = null;
            if (hasCounts) {
                int dn = o.optInt("doneN", 0) + deltaDone;
                int ms = o.optInt("missedN", 0) + endedMissed;
                // Final achievement = on time (jamat + alone) + qaza prayed, out of all prayers due
                int fin = Math.min(dn + o.optInt("qazaN", 0), dn + ms);
                if (dn + ms > 0) {
                    pctVal = fin / (double) (dn + ms);
                    onTimeVal = dn / (double) (dn + ms);
                    qazaVal = Math.min(o.optInt("qazaN", 0), dn + ms) / (double) (dn + ms);
                }
            } else if (!o.isNull("pct")) {
                pctVal = o.getDouble("pct");
            }

            if (!any) {
                showMessage(rv, "Open the Alam Salah app to refresh");
                return rv;
            }

            // Date line: Gregorian and Hijri
            SimpleDateFormat gf = new SimpleDateFormat("EEE, d MMM yyyy", Locale.ENGLISH);
            gf.setTimeZone(TimeZone.getTimeZone(zoneId));
            String dateLine = gf.format(new Date(now));
            String hijri = hijriText(now, zoneId, o.optInt("hoff", 0));
            if (hijri.length() > 0) dateLine = dateLine + "  \u2022  " + hijri;
            rv.setTextViewText(R.id.widget_date, dateLine);
            String who = o.optString("who", "");
            rv.setTextViewText(R.id.widget_name, who.length() > 0 ? who : "Alam Salah");

            // Background changes with the current prayer
            rv.setInt(R.id.widget_root, "setBackgroundResource", themeFor(curKey));

            // Countdown
            long target;
            String label;
            if (curName != null) {
                label = curName.toUpperCase(Locale.ENGLISH) + "  \u2022  time left";
                target = curEnd;
            } else {
                label = "NEXT: " + nextName.toUpperCase(Locale.ENGLISH) + "  \u2022  starts in";
                target = nextStart;
            }
            rv.setTextViewText(R.id.widget_label, label);
            rv.setViewVisibility(R.id.widget_timer, View.VISIBLE);
            rv.setChronometerCountDown(R.id.widget_timer, true);
            rv.setChronometer(R.id.widget_timer, SystemClock.elapsedRealtime() + (target - now), null, true);

            // Tick button for the current prayer
            if (curKey != null) {
                boolean ok = isDone(done, pend, curDay, curKey);
                rv.setViewVisibility(R.id.widget_check_box, View.VISIBLE);
                rv.setInt(R.id.widget_check, "setBackgroundResource",
                        ok ? R.drawable.widget_check_on : R.drawable.widget_check_off);
                rv.setTextColor(R.id.widget_check, Color.parseColor(ok ? "#0B1C1F" : "#F2B84B"));
                rv.setContentDescription(R.id.widget_check_box, ok ? "Prayed. Tap to undo" : "Mark prayed");

                Intent t = new Intent(c, SalahWidget.class);
                t.setAction(ACTION_TOGGLE);
                t.putExtra("k", curDay);
                t.putExtra("p", curKey);
                PendingIntent tick = PendingIntent.getBroadcast(c, 2, t,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                rv.setOnClickPendingIntent(R.id.widget_check_box, tick);
            } else {
                rv.setViewVisibility(R.id.widget_check_box, View.INVISIBLE);   // no fard time right now
            }

            // Stats
            rv.setTextViewText(R.id.widget_left, String.valueOf(left));
            int qazaNow = o.optInt("qaza", 0) + (hasCounts ? endedMissed : 0);
            rv.setTextViewText(R.id.widget_qaza, String.valueOf(qazaNow));
            // Red warning when there is qaza to make up
            if (qazaNow > 0) {
                rv.setTextViewText(R.id.widget_warn, "\u26A0 Warning: you have missed " + qazaNow + " salah");
                rv.setViewVisibility(R.id.widget_warn, View.VISIBLE);
            } else {
                rv.setViewVisibility(R.id.widget_warn, View.GONE);
            }

            // When the next prayer starts (uses the 12/24-hour choice from the page)
            if (nextName != null) {
                SimpleDateFormat tf = new SimpleDateFormat(
                        o.optBoolean("h24", false) ? "HH:mm" : "hh:mm a", Locale.ENGLISH);
                tf.setTimeZone(TimeZone.getTimeZone(zoneId));
                rv.setTextViewText(R.id.widget_next_name, "Next " + nextName);
                rv.setTextViewText(R.id.widget_next_time, tf.format(new Date(nextStart)));
            } else {
                rv.setTextViewText(R.id.widget_next_name, "Next");
                rv.setTextViewText(R.id.widget_next_time, "-");
            }

            setPct(rv, R.id.widget_pct_ontime, onTimeVal);
            if (qazaVal == null) { setPct(rv, R.id.widget_pct_qaza, null); }
            else {
                rv.setTextViewText(R.id.widget_pct_qaza, Math.round(qazaVal * 100.0) + "%");
                rv.setTextColor(R.id.widget_pct_qaza, Color.parseColor("#E6A244"));   // amber: qaza is not a good/bad scale
            }

            if (pctVal == null) {
                rv.setTextViewText(R.id.widget_pct, "--");
                rv.setTextColor(R.id.widget_pct, Color.parseColor("#8FB1B0"));
                rv.setProgressBar(R.id.widget_bar, 100, 0, false);
            } else {
                double p = pctVal;
                int pct = (int) Math.round(p * 100.0);
                rv.setTextViewText(R.id.widget_pct, pct + "%");
                rv.setTextColor(R.id.widget_pct,
                        Color.HSVToColor(new float[]{(float) (p * 120.0), 0.70f, 0.90f}));   // red to green
                rv.setProgressBar(R.id.widget_bar, 100, pct, false);
            }

            nextBoundary[0] = boundary;
        } catch (Exception ex) {
            showMessage(rv, "Open the Alam Salah app to refresh");
        }
        return rv;
    }

    private static void setPct(RemoteViews rv, int id, Double v) {
        if (v == null) {
            rv.setTextViewText(id, "--");
            rv.setTextColor(id, Color.parseColor("#8FB1B0"));
        } else {
            rv.setTextViewText(id, Math.round(v * 100.0) + "%");
            rv.setTextColor(id, Color.HSVToColor(new float[]{(float) (v * 120.0), 0.70f, 0.90f}));
        }
    }
}
