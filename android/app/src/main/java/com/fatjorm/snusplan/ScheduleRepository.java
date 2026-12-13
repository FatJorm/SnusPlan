package com.fatjorm.snusplan;

import android.content.SharedPreferences;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

public final class ScheduleRepository {
    private static final String KEY_DOSE = "dose";
    private static final String KEY_NEXT_DOSE_AT = "nextDoseAt";
    private static final int DEFAULT_DOSE = 5;

    private final SharedPreferences preferences;

    public ScheduleRepository(SharedPreferences preferences) {
        this.preferences = Objects.requireNonNull(preferences, "preferences");
    }

    public SnuffSchedule loadSchedule() {
        Map<String, ?> storedValues = preferences.getAll();
        Object storedDose = storedValues.get(KEY_DOSE);
        Object storedTime = storedValues.get(KEY_NEXT_DOSE_AT);

        if (storedDose != null && !(storedDose instanceof Integer)) {
            throw new IllegalStateException("Saved dose has an invalid format");
        }
        if (storedTime != null && !(storedTime instanceof Long)) {
            throw new IllegalStateException("Saved next-dose time has an invalid format");
        }

        int dose = storedDose == null ? DEFAULT_DOSE : (Integer) storedDose;
        Instant nextDoseAt = storedTime == null
                ? Instant.now()
                : Instant.ofEpochMilli((Long) storedTime);

        try {
            return new SnuffSchedule(dose, nextDoseAt);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new IllegalStateException("Saved schedule contains invalid values", exception);
        }
    }

    public void saveSchedule(SnuffSchedule schedule) {
        Objects.requireNonNull(schedule, "schedule");
        preferences.edit()
                .putInt(KEY_DOSE, schedule.getDose())
                .putLong(KEY_NEXT_DOSE_AT, schedule.getNextDoseAt().toEpochMilli())
                .apply();
    }

    public void reset() {
        preferences.edit().clear().apply();
    }
}
