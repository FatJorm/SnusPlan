package com.fatjorm.snusplan;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import java.time.Clock;

public final class ReminderReceiver extends BroadcastReceiver {
    private static final String TAG = "ReminderReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        ScheduleRepository repository = new ScheduleRepository(
                context.getSharedPreferences("schedule", Context.MODE_PRIVATE));
        SnuffSchedule schedule;
        try {
            schedule = repository.loadSchedule();
        } catch (IllegalStateException exception) {
            Log.e(TAG, "Cannot show reminder: saved schedule is invalid.", exception);
            return;
        }

        long expectedTime = intent.getLongExtra(ReminderScheduler.EXTRA_NEXT_DOSE_AT, -1);
        if (!shouldNotify(schedule, expectedTime, Clock.systemUTC())) {
            return;
        }

        ReminderScheduler scheduler = new ReminderScheduler(context);
        if (!scheduler.isPending(expectedTime)) {
            return;
        }
        scheduler.createChannel();
        if (!scheduler.notificationsEnabled()) {
            Log.w(TAG, "Cannot show reminder: notifications are disabled.");
            return;
        }
        PendingIntent openApp = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, ReminderScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build();
        try {
            context.getSystemService(NotificationManager.class)
                    .notify(ReminderScheduler.NOTIFICATION_ID, notification);
            scheduler.clearPending();
        } catch (SecurityException exception) {
            Log.w(TAG, "Cannot show reminder: notification access was revoked.", exception);
        }
    }

    static boolean shouldNotify(SnuffSchedule schedule, long expectedTime, Clock clock) {
        return schedule.getNextDoseAt().toEpochMilli() == expectedTime && schedule.isReady(clock);
    }
}
