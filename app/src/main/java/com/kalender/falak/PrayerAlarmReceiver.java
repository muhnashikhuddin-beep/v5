package com.kalender.falak;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class PrayerAlarmReceiver extends BroadcastReceiver {

    public static final String ACTION_PRAYER_ALARM = "com.kalender.falak.ACTION_PRAYER_ALARM";
    public static final String ACTION_STOP_PRAYER_SOUND = "com.kalender.falak.ACTION_STOP_PRAYER_SOUND";
    private static final String CHANNEL_ID = "kalender_falak_prayer_ch_v1";
    private static final int NOTIF_ID = 4201;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();

        if (ACTION_STOP_PRAYER_SOUND.equals(action)) {
            PrayerSoundPlayer.stop();
            try {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(NOTIF_ID);
            } catch (Exception ignored) {
            }
            return;
        }

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || Intent.ACTION_DATE_CHANGED.equals(action)) {
            PrayerAlarmScheduler.scheduleNextAlarm(context);
            FalakWidgetProvider.updateAllWidgets(context);
            return;
        }

        if (ACTION_PRAYER_ALARM.equals(action)) {
            String prayerKey = intent.getStringExtra("prayerKey");
            String prayerName = intent.getStringExtra("prayerName");
            String timeStr = intent.getStringExtra("timeStr");
            String location = intent.getStringExtra("location");
            String toneId = intent.getStringExtra("toneId");

            if (prayerName == null || prayerName.isEmpty()) prayerName = "Sholat";
            if (timeStr == null) timeStr = "";
            if (location == null || location.isEmpty()) location = "Kalender Falak";
            if (toneId == null || toneId.isEmpty()) toneId = "default";

            showPrayerNotification(context, prayerKey, prayerName, timeStr, location);
            PrayerSoundPlayer.playTone(context, toneId, false);

            FalakWidgetProvider.updateAllWidgets(context);
            FalakWidgetProvider.ensureBackgroundSchedules(context);
            PrayerAlarmScheduler.scheduleNextAlarm(context);
        }
    }

    private void showPrayerNotification(Context context, String prayerKey, String prayerName, String timeStr, String location) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID,
                        "Notifikasi Waktu Sholat",
                        NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Pengingat otomatis waktu Imsak dan Sholat 5 Waktu");
                ch.setSound(null, null);
                ch.enableVibration(true);
                nm.createNotificationChannel(ch);
            }

            Intent openIntent = new Intent(context, MainActivity.class);
            openIntent.putExtra(FalakWidgetProvider.EXTRA_OPEN_TAB, "sholat");
            openIntent.putExtra("stop_prayer_sound", true);
            openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent openPi = PendingIntent.getActivity(
                    context, 4202, openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Intent stopIntent = new Intent(context, PrayerAlarmReceiver.class);
            stopIntent.setAction(ACTION_STOP_PRAYER_SOUND);
            PendingIntent stopPi = PendingIntent.getBroadcast(
                    context, 4203, stopIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            String title = "imsak".equals(prayerKey)
                    ? ("Waktu Imsak • " + timeStr)
                    : ("Waktu " + prayerName + " Telah Tiba • " + timeStr);
            String body = location + " • Ketuk untuk membuka Jadwal Sholat";

            Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    ? new Notification.Builder(context, CHANNEL_ID)
                    : new Notification.Builder(context);

            b.setSmallIcon(R.drawable.ic_cal_gold)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .setContentIntent(openPi)
                    .setDeleteIntent(stopPi)
                    .addAction(0, "Matikan Suara", stopPi);

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                b.setPriority(Notification.PRIORITY_HIGH);
            }

            nm.notify(NOTIF_ID, b.build());
        } catch (Exception ignored) {
        }
    }
}
