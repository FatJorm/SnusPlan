package com.fatjorm.snusplan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Before;
import org.junit.Test;

public class SnuffScheduleTest {
    private static final Instant NOW = Instant.parse("2025-01-02T03:04:05Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private SnuffSchedule schedule;

    @Before
    public void setUp() {
        schedule = new SnuffSchedule(5, NOW);
    }

    @Test
    public void intervalUsesSixteenHoursDividedByDose() {
        assertEquals(57_600, new SnuffSchedule(1, NOW).getIntervalSeconds());
        assertEquals(19_200, new SnuffSchedule(3, NOW).getIntervalSeconds());
        assertEquals(11_520, schedule.getIntervalSeconds());
        assertEquals(8_229, new SnuffSchedule(7, NOW).getIntervalSeconds());
    }

    @Test
    public void intervalNeverFallsBelowOneSecond() {
        assertEquals(1, new SnuffSchedule(Integer.MAX_VALUE, NOW).getIntervalSeconds());
    }

    @Test
    public void constructorRequiresPositiveDoseAndNextDoseTime() {
        assertThrows(IllegalArgumentException.class, () -> new SnuffSchedule(0, NOW));
        assertThrows(IllegalArgumentException.class, () -> new SnuffSchedule(-1, NOW));
        assertThrows(NullPointerException.class, () -> new SnuffSchedule(1, null));
    }

    @Test
    public void settingDoseRequiresPositiveValueAndPreservesCurrentDoseOnFailure() {
        schedule.setDose(3);
        assertEquals(3, schedule.getDose());

        assertThrows(IllegalArgumentException.class, () -> schedule.setDose(0));
        assertThrows(IllegalArgumentException.class, () -> schedule.setDose(-1));
        assertEquals(3, schedule.getDose());
    }

    @Test
    public void settingDoseDoesNotChangeTheExistingNextDoseTime() {
        schedule.setDose(8);

        assertEquals(NOW, schedule.getNextDoseAt());
        assertEquals(8, schedule.getDose());
    }

    @Test
    public void schedulingNextDoseUsesTheCurrentTimeRatherThanThePreviousDeadline() {
        schedule = new SnuffSchedule(5, NOW.plusSeconds(50_000));

        schedule.scheduleNext(clock);

        assertEquals(NOW.plusSeconds(11_520), schedule.getNextDoseAt());
    }

    @Test
    public void startingNewDaySetsNextDoseToCurrentTime() {
        schedule.startNewDay(clock);

        assertEquals(NOW, schedule.getNextDoseAt());
        assertTrue(schedule.isReady(clock));
    }

    @Test
    public void scheduleIsReadyAtOrAfterItsDeadlineOnly() {
        assertTrue(schedule.isReady(clock));

        schedule = new SnuffSchedule(5, NOW.plusSeconds(1));
        assertFalse(schedule.isReady(clock));

        Clock afterDeadline = Clock.fixed(NOW.plusSeconds(2), ZoneOffset.UTC);
        assertTrue(schedule.isReady(afterDeadline));
    }

    @Test
    public void timeOperationsRequireAClock() {
        assertThrows(NullPointerException.class, () -> schedule.scheduleNext(null));
        assertThrows(NullPointerException.class, () -> schedule.startNewDay(null));
        assertThrows(NullPointerException.class, () -> schedule.isReady(null));
    }
}
