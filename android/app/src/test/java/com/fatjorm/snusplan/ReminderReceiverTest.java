package com.fatjorm.snusplan;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

public class ReminderReceiverTest {
    private static final Instant DUE = Instant.parse("2025-02-03T04:05:06Z");

    @Test
    public void matchingReminderNotifiesAtAndAfterDueTime() {
        SnuffSchedule schedule = new SnuffSchedule(5, DUE);

        assertTrue(ReminderReceiver.shouldNotify(schedule, DUE.toEpochMilli(), clockAt(DUE)));
        assertTrue(ReminderReceiver.shouldNotify(
                schedule, DUE.toEpochMilli(), clockAt(DUE.plusSeconds(60))));
    }

    @Test
    public void reminderDoesNotNotifyEarly() {
        SnuffSchedule schedule = new SnuffSchedule(5, DUE);

        assertFalse(ReminderReceiver.shouldNotify(
                schedule, DUE.toEpochMilli(), clockAt(DUE.minusSeconds(1))));
    }

    @Test
    public void obsoleteOrMissingReminderDoesNotNotify() {
        SnuffSchedule schedule = new SnuffSchedule(5, DUE);

        assertFalse(ReminderReceiver.shouldNotify(
                schedule, DUE.minusSeconds(1).toEpochMilli(), clockAt(DUE)));
        assertFalse(ReminderReceiver.shouldNotify(schedule, -1, clockAt(DUE)));
    }

    @Test
    public void logDoseActionOnlyAcceptsTheCurrentDueReminder() {
        SnuffSchedule schedule = new SnuffSchedule(5, DUE);

        assertTrue(ReminderReceiver.shouldLogDose(schedule, DUE.toEpochMilli(), clockAt(DUE)));
        assertFalse(ReminderReceiver.shouldLogDose(
                schedule, DUE.minusSeconds(1).toEpochMilli(), clockAt(DUE)));
    }

    private Clock clockAt(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }
}
