package com.alamhardware.salah;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Plays the azan with a notification that has a Stop button. */
public class AzanService extends Service {

    static final String ACTION_STOP = "com.alamhardware.salah.AZAN_STOP";
    private static final String CHANNEL = "azan";
    private static final int NOTE_ID = 4101;

    private String key = "";
    private MediaPlayer player;
    private PowerManager.WakeLock lock;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            shutDown();
            return START_NOT_STICKY;
        }
        String name = intent != null ? intent.getStringExtra("name") : null;
        key = intent != null && intent.getStringExtra("key") != null ? intent.getStringExtra("key") : "";
        if (name == null || name.length() == 0) name = "Azan";

        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Azan", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Azan at the start of each salah");
            nm.createNotificationChannel(ch);
        }
        int pf = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent stopPi = PendingIntent.getService(this, 1,
                new Intent(this, AzanService.class).setAction(ACTION_STOP), pf);
        PendingIntent openPi = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class), pf);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(name + " time")
                .setContentText("Azan is playing")
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, android.R.drawable.ic_media_pause), "Stop", stopPi).build());
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTE_ID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTE_ID, n);
        }

        release();
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            setSource(player);
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) { shutDown(); }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer mp, int what, int extra) { shutDown(); return true; }
            });
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alamsalah:azan");
            lock.acquire(10 * 60 * 1000L);
            player.prepare();
            player.start();
        } catch (Exception e) {
            shutDown();
        }
        return START_NOT_STICKY;
    }

    // 1) the file the user chose, 2) the built-in azan (res/raw/azan_fajr or azan_other), 3) the phone's alarm sound
    private void setSource(MediaPlayer mp) throws Exception {
        SharedPreferences sp = getSharedPreferences(AzanScheduler.PREFS, MODE_PRIVATE);
        String uri = sp.getString(AzanScheduler.KEY_URI, null);
        if (uri != null) {
            try { mp.setDataSource(this, Uri.parse(uri)); return; } catch (Exception ignored) { mp.reset(); }
        }
        // Fajr has its own azan; the other four prayers use the second one
        int raw = getResources().getIdentifier("fajr".equals(key) ? "azan_fajr" : "azan_other", "raw", getPackageName());
        if (raw != 0) {
            AssetFileDescriptor fd = getResources().openRawResourceFd(raw);
            mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            fd.close();
            return;
        }
        mp.setDataSource(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
    }

    private void release() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
        if (lock != null && lock.isHeld()) lock.release();
        lock = null;
    }

    private void shutDown() {
        release();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        release();
        super.onDestroy();
    }
}
