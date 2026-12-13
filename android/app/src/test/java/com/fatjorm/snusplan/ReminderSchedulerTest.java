package com.fatjorm.snusplan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

public class ReminderSchedulerTest {
    private static final Instant DUE = Instant.parse("2025-02-03T04:05:06Z");
    private Context context;
    private AlarmManager alarms;
    private SharedPreferences preferences;
    private SharedPreferences.Editor editor;
    private PendingIntent operation;
    private ReminderScheduler scheduler;

    @Before
    public void setUp() {
        context = mock(Context.class);
        alarms = mock(AlarmManager.class);
        preferences = mock(SharedPreferences.class);
        editor = mock(SharedPreferences.Editor.class);
        operation = mock(PendingIntent.class);
        when(context.getSystemService(AlarmManager.class)).thenReturn(alarms);
        when(context.getSystemService(NotificationManager.class))
                .thenReturn(mock(NotificationManager.class));
        when(context.getSharedPreferences(anyString(), anyInt())).thenReturn(preferences);
        when(preferences.edit()).thenReturn(editor);
        when(editor.putLong(anyString(), anyLong())).thenReturn(editor);
        when(editor.remove(anyString())).thenReturn(editor);
        scheduler = new ReminderScheduler(context);
    }

    @Test
    public void futureReminderReplacesAlarmAndPersistsPendingTime() {
        try (MockedConstruction<Intent> intents = mockConstruction(Intent.class,
                     withSettings().defaultAnswer(RETURNS_SELF));
             MockedStatic<PendingIntent> pendingIntents = mockStatic(PendingIntent.class)) {
            pendingIntents.when(() -> PendingIntent.getBroadcast(
                    eq(context), eq(0), any(Intent.class), anyInt())).thenReturn(operation);

            scheduler.schedule(new SnuffSchedule(5, DUE), clockAt(DUE.minusSeconds(1)));

            verify(alarms).cancel(operation);
            verify(alarms).setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, DUE.toEpochMilli(), operation);
            verify(editor).putLong("pendingAt", DUE.toEpochMilli());
            verify(editor).apply();
            verify(context, never()).sendBroadcast(any(Intent.class));
        }
    }

    @Test
    public void revokedExactAccessFallsBackToInexactAlarm() {
        org.mockito.Mockito.doThrow(new SecurityException("revoked")).when(alarms)
                .setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, DUE.toEpochMilli(), operation);
        try (MockedConstruction<Intent> intents = mockConstruction(Intent.class,
                     withSettings().defaultAnswer(RETURNS_SELF));
             MockedStatic<PendingIntent> pendingIntents = mockStatic(PendingIntent.class);
             MockedStatic<Log> log = mockStatic(Log.class)) {
            pendingIntents.when(() -> PendingIntent.getBroadcast(
                    eq(context), eq(0), any(Intent.class), anyInt())).thenReturn(operation);

            scheduler.schedule(new SnuffSchedule(5, DUE), clockAt(DUE.minusSeconds(1)));

            verify(alarms).setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, DUE.toEpochMilli(), operation);
        }
    }

    @Test
    public void overduePendingReminderIsDeliveredInsteadOfRescheduled() {
        when(preferences.contains("pendingAt")).thenReturn(true);
        when(preferences.getLong("pendingAt", 0)).thenReturn(DUE.toEpochMilli());
        try (MockedConstruction<Intent> intents = mockConstruction(Intent.class,
                     withSettings().defaultAnswer(RETURNS_SELF));
             MockedStatic<PendingIntent> pendingIntents = mockStatic(PendingIntent.class)) {
            pendingIntents.when(() -> PendingIntent.getBroadcast(
                    eq(context), eq(0), any(Intent.class), anyInt())).thenReturn(operation);

            scheduler.schedule(new SnuffSchedule(5, DUE), clockAt(DUE.plusSeconds(1)));

            verify(alarms).cancel(operation);
            verify(context).sendBroadcast(any(Intent.class));
            verify(alarms, never()).setExactAndAllowWhileIdle(anyInt(),
                    anyLong(), any(PendingIntent.class));
        }
    }

    @Test
    public void readyScheduleDiscardsObsoletePendingReminder() {
        when(preferences.contains("pendingAt")).thenReturn(true);
        when(preferences.getLong("pendingAt", 0)).thenReturn(DUE.minusSeconds(1).toEpochMilli());
        try (MockedConstruction<Intent> intents = mockConstruction(Intent.class,
                     withSettings().defaultAnswer(RETURNS_SELF));
             MockedStatic<PendingIntent> pendingIntents = mockStatic(PendingIntent.class)) {
            pendingIntents.when(() -> PendingIntent.getBroadcast(
                    eq(context), eq(0), any(Intent.class), anyInt())).thenReturn(operation);

            scheduler.schedule(new SnuffSchedule(5, DUE), clockAt(DUE));

            verify(alarms).cancel(operation);
            verify(editor).remove("pendingAt");
            verify(context, never()).sendBroadcast(any(Intent.class));
        }
    }

    private Clock clockAt(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }
}
