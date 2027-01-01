package com.alamhardware.salah;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class JamatReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (JamatScheduler.ACTION.equals(intent.getAction())) {
            try {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (Build.VERSION.SDK_INT >= 26) {
                    NotificationChannel ch = new NotificationChannel("jamat", "Jamat reminder", NotificationManager.IMPORTANCE_HIGH);
                    ch.setDescription("Reminder before the jamat time of your local mosque");
                    nm.createNotificationChannel(ch);
                }
                PendingIntent open = PendingIntent.getActivity(c, 90, new Intent(c, MainActivity.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                Notification.Builder b = Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(c, "jamat") : new Notification.Builder(c);
                b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                        .setContentTitle(intent.getStringExtra("title"))
                        .setContentText(intent.getStringExtra("text"))
                        .setContentIntent(open)
                        .setAutoCancel(true);
                if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
                nm.notify((int) (System.currentTimeMillis() % 100000) + 200, b.build());
            } catch (Exception ignored) { }
        }
        // After a reminder, a reboot or an app update, set the next one.
        JamatScheduler.schedule(c);
    }
}
