package com.fatjorm.snusplan;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import java.time.Clock;

final class ReminderScheduler {
    static final String CHANNEL_ID = "next_dose";
    static final int NOTIFICATION_ID = 1;
    static final String EXTRA_NEXT_DOSE_AT = "nextDoseAt";
    private static final String PREFERENCES = "pending_reminder";
    private static final String KEY_PENDING_AT = "pendingAt";

    private final Context context;
    private final AlarmManager alarms;
    private final NotificationManager notifications;

    ReminderScheduler(Context context) {
        this.context = context;
        alarms = context.getSystemService(AlarmManager.class);
        notifications = context.getSystemService(NotificationManager.class);
    }

    void createChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.reminder_channel_description));
        notifications.createNotificationChannel(channel);
    }

    boolean notificationsEnabled() {
        NotificationChannel channel = notifications.getNotificationChannel(CHANNEL_ID);
        return notifications.areNotificationsEnabled()
                && channel != null
                && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    boolean exactAlarmsAllowed() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms();
    }

    void schedule(SnuffSchedule schedule, Clock clock) {
        long triggerAt = schedule.getNextDoseAt().toEpochMilli();
        PendingIntent operation = alarmIntent(triggerAt);
        alarms.cancel(operation);
        if (schedule.isReady(clock)) {
            if (isPending(triggerAt)) {
                context.sendBroadcast(new Intent(context, ReminderReceiver.class)
                        .putExtra(EXTRA_NEXT_DOSE_AT, triggerAt));
            } else {
                clearPending();
            }
            return;
        }
        pendingPreferences().edit().putLong(KEY_PENDING_AT, triggerAt).apply();
        if (exactAlarmsAllowed()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation);
                return;
            } catch (SecurityException exception) {
                Log.w("ReminderScheduler", "Exact alarm access was revoked; using an inexact alarm.",
                        exception);
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation);
    }

    void clearNotification() {
        notifications.cancel(NOTIFICATION_ID);
    }

    boolean isPending(long triggerAt) {
        return pendingPreferences().contains(KEY_PENDING_AT)
                && pendingPreferences().getLong(KEY_PENDING_AT, 0) == triggerAt;
    }

    void clearPending() {
        pendingPreferences().edit().remove(KEY_PENDING_AT).apply();
    }

    private SharedPreferences pendingPreferences() {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    private PendingIntent alarmIntent(long nextDoseAt) {
        Intent intent = new Intent(context, ReminderReceiver.class)
                .putExtra(EXTRA_NEXT_DOSE_AT, nextDoseAt);
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
