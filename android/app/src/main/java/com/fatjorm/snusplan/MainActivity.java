package com.fatjorm.snusplan;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final String TAG = "SnusStopper";
    private static final int DEFAULT_DOSE = 5;
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("EEE, MMM d  h:mm a", Locale.getDefault())
                    .withZone(ZoneId.systemDefault());

    private final Clock clock = Clock.systemDefaultZone();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshUi = new Runnable() {
        @Override
        public void run() {
            updateUi();
            handler.postDelayed(this, 1000);
        }
    };

    private SnuffSchedule schedule;
    private ScheduleRepository repository;
    private Button snusButton;
    private Button decreaseButton;
    private TextView doseLabel;
    private TextView nextDoseLabel;
    private TextView countdownLabel;
    private TextView statusLabel;
    private Boolean lastReadyState;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        repository = new ScheduleRepository(
                getSharedPreferences("schedule", MODE_PRIVATE));
        loadSchedule();
        bindViews();
        applySystemInsets();
        updateUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(refreshUi);
        handler.post(refreshUi);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refreshUi);
        super.onPause();
    }

    private void loadSchedule() {
        try {
            schedule = repository.loadSchedule();
        } catch (IllegalStateException exception) {
            Log.e(TAG, "Could not load the saved schedule; resetting it.", exception);
            repository.reset();
            schedule = new SnuffSchedule(DEFAULT_DOSE, Instant.now(clock));
            repository.saveSchedule(schedule);
            Toast.makeText(this, R.string.invalid_saved_schedule, Toast.LENGTH_LONG).show();
        }
    }

    private void bindViews() {
        snusButton = findViewById(R.id.snus_button);
        Button increaseButton = findViewById(R.id.increase_button);
        decreaseButton = findViewById(R.id.decrease_button);
        Button newDayButton = findViewById(R.id.new_day_button);
        doseLabel = findViewById(R.id.dose_label);
        nextDoseLabel = findViewById(R.id.next_dose_label);
        countdownLabel = findViewById(R.id.countdown_label);
        statusLabel = findViewById(R.id.status_label);

        increaseButton.setOnClickListener(view -> changeDose(1));
        decreaseButton.setOnClickListener(view -> changeDose(-1));
        snusButton.setOnClickListener(view -> {
            schedule.scheduleNext(clock);
            saveAndRefresh();
        });
        newDayButton.setOnClickListener(view -> {
            schedule.startNewDay(clock);
            saveAndRefresh();
        });
    }

    private void applySystemInsets() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }

        View root = findViewById(R.id.root);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsets.Type.systemBars());
            int padding = getResources().getDimensionPixelSize(R.dimen.screen_padding);
            view.setPadding(
                    padding + systemBars.left,
                    padding + systemBars.top,
                    padding + systemBars.right,
                    padding + systemBars.bottom);
            return insets;
        });
    }

    private void changeDose(int change) {
        long updatedDose = (long) schedule.getDose() + change;
        if (updatedDose < 1 || updatedDose > Integer.MAX_VALUE) {
            return;
        }
        schedule.setDose((int) updatedDose);
        saveAndRefresh();
    }

    private void saveAndRefresh() {
        repository.saveSchedule(schedule);
        updateUi();
    }

    private void updateUi() {
        if (schedule == null || snusButton == null) {
            return;
        }

        boolean ready = schedule.isReady(clock);
        snusButton.setEnabled(ready);
        decreaseButton.setEnabled(schedule.getDose() > 1);
        doseLabel.setText(getString(R.string.dose_value, schedule.getDose()));
        doseLabel.setContentDescription(
                getString(R.string.daily_target_description, schedule.getDose()));
        nextDoseLabel.setText(getString(
                R.string.next_dose,
                TIME_FORMATTER.format(schedule.getNextDoseAt())));
        updateActionAppearance(ready);

        if (ready) {
            countdownLabel.setText(R.string.countdown_ready);
        } else {
            long secondsRemaining = Duration.between(clock.instant(), schedule.getNextDoseAt())
                    .getSeconds();
            long minutesRemaining = Math.max(1, (secondsRemaining + 59) / 60);
            countdownLabel.setText(getString(
                    R.string.countdown_waiting,
                    (int) (minutesRemaining / 60),
                    (int) (minutesRemaining % 60)));
        }
    }

    private void updateActionAppearance(boolean ready) {
        if (lastReadyState != null && lastReadyState == ready) {
            return;
        }

        int actionDrawable = ready ? R.drawable.bg_action_ready : R.drawable.bg_action_waiting;
        int actionColor = ready ? R.color.action_text : R.color.text_primary;
        int stateColor = ready ? R.color.ready : R.color.waiting;
        int stateBackground = ready
                ? R.drawable.bg_status_ready
                : R.drawable.bg_status_waiting;
        int description = ready
                ? R.string.ready_description
                : R.string.waiting_description;

        snusButton.setBackground(new RippleDrawable(
                ColorStateList.valueOf(getColor(R.color.ripple)),
                getDrawable(actionDrawable),
                null));
        snusButton.setText(ready ? R.string.snus : R.string.wait);
        snusButton.setTextColor(getColor(actionColor));
        snusButton.setContentDescription(ready
                ? getString(description)
                : getString(description, TIME_FORMATTER.format(schedule.getNextDoseAt())));
        statusLabel.setText(ready ? R.string.status_ready : R.string.status_waiting);
        statusLabel.setTextColor(getColor(stateColor));
        statusLabel.setBackgroundResource(stateBackground);
        lastReadyState = ready;
    }
}
