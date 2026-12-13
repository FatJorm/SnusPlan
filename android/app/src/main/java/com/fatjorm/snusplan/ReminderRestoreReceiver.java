package com.fatjorm.snusplan;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import java.time.Clock;

public final class ReminderRestoreReceiver extends BroadcastReceiver {
    private static final String TAG = "ReminderRestore";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
                        .equals(action)) {
            Log.w(TAG, "Ignoring unexpected reminder restore broadcast.");
            return;
        }
        try {
            ScheduleRepository repository = new ScheduleRepository(
                    context.getSharedPreferences("schedule", Context.MODE_PRIVATE));
            new ReminderScheduler(context).schedule(repository.loadSchedule(), Clock.systemUTC());
        } catch (IllegalStateException exception) {
            Log.e(TAG, "Cannot restore reminder: saved schedule is invalid.", exception);
        }
    }
}
