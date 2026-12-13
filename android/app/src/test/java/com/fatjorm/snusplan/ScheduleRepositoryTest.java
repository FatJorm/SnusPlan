package com.fatjorm.snusplan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import android.content.SharedPreferences;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;

public class ScheduleRepositoryTest {
    private SharedPreferences preferences;
    private ScheduleRepository repository;

    @Before
    public void setUp() {
        preferences = mock(SharedPreferences.class);
        repository = new ScheduleRepository(preferences);
    }

    @Test
    public void constructorRequiresPreferences() {
        assertThrows(NullPointerException.class, () -> new ScheduleRepository(null));
    }

    @Test
    public void loadUsesDefaultsWhenPreferencesAreEmpty() {
        doReturn(Collections.emptyMap()).when(preferences).getAll();
        Instant beforeLoad = Instant.now();

        SnuffSchedule schedule = repository.loadSchedule();

        Instant afterLoad = Instant.now();
        assertEquals(5, schedule.getDose());
        assertNotNull(schedule.getNextDoseAt());
        assertFalse(schedule.getNextDoseAt().isBefore(beforeLoad));
        assertFalse(schedule.getNextDoseAt().isAfter(afterLoad));
    }

    @Test
    public void loadRestoresStoredDoseAndNextDoseTime() {
        Instant nextDoseAt = Instant.parse("2025-02-03T04:05:06Z");
        doReturn(storedValues(4, nextDoseAt.toEpochMilli())).when(preferences).getAll();

        SnuffSchedule schedule = repository.loadSchedule();

        assertEquals(4, schedule.getDose());
        assertEquals(nextDoseAt, schedule.getNextDoseAt());
    }

    @Test
    public void loadDefaultsDoseWhenOnlyNextDoseTimeWasSaved() {
        Instant nextDoseAt = Instant.parse("2025-02-03T04:05:06Z");
        doReturn(storedValues(null, nextDoseAt.toEpochMilli())).when(preferences).getAll();

        SnuffSchedule schedule = repository.loadSchedule();

        assertEquals(5, schedule.getDose());
        assertEquals(nextDoseAt, schedule.getNextDoseAt());
    }

    @Test
    public void loadDefaultsNextDoseTimeWhenOnlyDoseWasSaved() {
        doReturn(storedValues(3, null)).when(preferences).getAll();
        Instant beforeLoad = Instant.now();

        SnuffSchedule schedule = repository.loadSchedule();

        Instant afterLoad = Instant.now();
        assertEquals(3, schedule.getDose());
        assertFalse(schedule.getNextDoseAt().isBefore(beforeLoad));
        assertFalse(schedule.getNextDoseAt().isAfter(afterLoad));
    }

    @Test
    public void loadRejectsValuesWithWrongTypes() {
        Map<String, Object> invalidDose = new HashMap<>();
        invalidDose.put("dose", "4");
        doReturn(invalidDose).when(preferences).getAll();
        assertThrows(IllegalStateException.class, repository::loadSchedule);

        Map<String, Object> invalidTime = new HashMap<>();
        invalidTime.put("nextDoseAt", "2025-02-03T04:05:06Z");
        doReturn(invalidTime).when(preferences).getAll();
        assertThrows(IllegalStateException.class, repository::loadSchedule);
    }

    @Test
    public void loadRejectsNonPositiveStoredDose() {
        doReturn(storedValues(0, null)).when(preferences).getAll();

        IllegalStateException exception =
                assertThrows(IllegalStateException.class, repository::loadSchedule);

        assertEquals(IllegalArgumentException.class, exception.getCause().getClass());
    }

    @Test
    public void saveWritesDoseAndTimeAndAppliesChanges() {
        SharedPreferences.Editor editor = mock(SharedPreferences.Editor.class);
        when(preferences.edit()).thenReturn(editor);
        when(editor.putInt(anyString(), anyInt())).thenReturn(editor);
        when(editor.putLong(anyString(), anyLong())).thenReturn(editor);
        Instant nextDoseAt = Instant.parse("2025-02-03T04:05:06Z");

        repository.saveSchedule(new SnuffSchedule(6, nextDoseAt));

        verify(editor).putInt("dose", 6);
        verify(editor).putLong("nextDoseAt", nextDoseAt.toEpochMilli());
        verify(editor).apply();
    }

    @Test
    public void saveRejectsNullScheduleWithoutEditingPreferences() {
        assertThrows(NullPointerException.class, () -> repository.saveSchedule(null));

        verifyNoInteractions(preferences);
    }

    @Test
    public void resetClearsAndAppliesPreferences() {
        SharedPreferences.Editor editor = mock(SharedPreferences.Editor.class);
        when(preferences.edit()).thenReturn(editor);
        when(editor.clear()).thenReturn(editor);

        repository.reset();

        verify(editor).clear();
        verify(editor).apply();
    }

    private Map<String, Object> storedValues(Integer dose, Long nextDoseAt) {
        Map<String, Object> values = new HashMap<>();
        if (dose != null) {
            values.put("dose", dose);
        }
        if (nextDoseAt != null) {
            values.put("nextDoseAt", nextDoseAt);
        }
        return values;
    }
}
