package com.spoofgps.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.concurrent.ThreadLocalRandom;

public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "reminders";
    private static final long DAY = 24L * 60 * 60 * 1000;

    public static void schedule(Context context) {
        if (!Prefs.bool(context, "reminders", true)) return;
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        Intent intent = new Intent(context, ReminderReceiver.class);
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long delay = ThreadLocalRandom.current().nextLong(4 * DAY, 8 * DAY);
        alarms.set(AlarmManager.RTC, System.currentTimeMillis() + delay, pending);
    }

    public static void cancel(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, ReminderReceiver.class);
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (alarms != null) alarms.cancel(pending);
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.cancel(2);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (!Prefs.bool(context, "reminders", true)) return;
        schedule(context);
        if (Prefs.bool(context, "active", false)) return;
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Erinnerungen", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Gelegentliche Erinnerungen an Fusch");
        manager.createNotificationChannel(channel);
        Intent open = new Intent(context, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String[] messages = {"Lust auf einen neuen Standort?", "Entdecke einen neuen Ort mit Fusch.",
                "Bereit für eine neue Route?"};
        String message = messages[ThreadLocalRandom.current().nextInt(messages.length)];
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_pin).setContentTitle("Fusch")
                .setContentText(message).setContentIntent(content).setAutoCancel(true).build();
        manager.notify(2, notification);
    }
}
