package com.fatjorm.snusplan;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public final class SnuffSchedule {
    private static final long HOURS_PER_DAY = 16;

    private int dose;
    private Instant nextDoseAt;

    public SnuffSchedule(int dose, Instant nextDoseAt) {
        setDose(dose);
        this.nextDoseAt = Objects.requireNonNull(nextDoseAt, "nextDoseAt");
    }

    public int getDose() {
        return dose;
    }

    public void setDose(int dose) {
        if (dose < 1) {
            throw new IllegalArgumentException("Dose must be greater than zero");
        }
        this.dose = dose;
    }

    public Instant getNextDoseAt() {
        return nextDoseAt;
    }

    public void scheduleNext(Clock clock) {
        nextDoseAt = Objects.requireNonNull(clock, "clock").instant()
                .plusSeconds(getIntervalSeconds());
    }

    public void startNewDay(Clock clock) {
        nextDoseAt = Objects.requireNonNull(clock, "clock").instant();
    }

    public long getIntervalSeconds() {
        double secondsPerDose = (double) HOURS_PER_DAY * Duration.ofHours(1).getSeconds() / dose;
        return Math.max(1, Math.round(secondsPerDose));
    }

    public boolean isReady(Clock clock) {
        return !Objects.requireNonNull(clock, "clock").instant().isBefore(nextDoseAt);
    }
}
