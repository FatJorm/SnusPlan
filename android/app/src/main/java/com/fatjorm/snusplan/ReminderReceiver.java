package com.fatjorm.snusplan;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.util.Log;
import java.time.Clock;

public final class ReminderReceiver extends BroadcastReceiver {
    private static final String TAG = "ReminderReceiver";
    static final String ACTION_LOG_DOSE = "com.fatjorm.snusplan.action.LOG_DOSE";
    static final String EXTRA_ACTION_NEXT_DOSE_AT = "actionNextDoseAt";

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

        if (ACTION_LOG_DOSE.equals(intent.getAction())) {
            long expectedTime = intent.getLongExtra(EXTRA_ACTION_NEXT_DOSE_AT, -1);
            if (shouldLogDose(schedule, expectedTime, Clock.systemUTC())) {
                schedule.scheduleNext(Clock.systemUTC());
                repository.saveSchedule(schedule);

                ReminderScheduler scheduler = new ReminderScheduler(context);
                scheduler.clearNotification();
                scheduler.schedule(schedule, Clock.systemUTC());
            }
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
        Intent logDoseIntent = new Intent(context, ReminderReceiver.class)
                .setAction(ACTION_LOG_DOSE)
                .putExtra(EXTRA_ACTION_NEXT_DOSE_AT, expectedTime);
        PendingIntent logDose = PendingIntent.getBroadcast(context, 1, logDoseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, ReminderScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_reminder),
                        context.getString(R.string.log_dose_action),
                        logDose).build())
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

    static boolean shouldLogDose(SnuffSchedule schedule, long expectedTime, Clock clock) {
        return schedule.getNextDoseAt().toEpochMilli() == expectedTime && schedule.isReady(clock);
    }
}
