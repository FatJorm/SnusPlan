package com.fatjorm.snusplan;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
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
    private static final int REQUEST_NOTIFICATIONS = 1;
    private static final String REMINDER_PREFERENCES = "reminders";
    private static final String KEY_NOTIFICATION_REQUESTED = "notificationRequested";
    private static final String KEY_EXACT_PROMPT_SHOWN = "exactPromptShown";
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
    private ReminderScheduler reminders;
    private Button snusButton;
    private Button decreaseButton;
    private Button reminderSettingsButton;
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
        reminders = new ReminderScheduler(this);
        reminders.createChannel();
        loadSchedule();
        bindViews();
        applySystemInsets();
        updateUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        reminders.schedule(schedule, clock);
        updateReminderSettings();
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
        reminderSettingsButton = findViewById(R.id.reminder_settings_button);
        doseLabel = findViewById(R.id.dose_label);
        nextDoseLabel = findViewById(R.id.next_dose_label);
        countdownLabel = findViewById(R.id.countdown_label);
        statusLabel = findViewById(R.id.status_label);

        increaseButton.setOnClickListener(view -> changeDose(1));
        decreaseButton.setOnClickListener(view -> changeDose(-1));
        snusButton.setOnClickListener(view -> {
            schedule.scheduleNext(clock);
            saveAndRefresh();
            requestReminderAccess();
        });
        newDayButton.setOnClickListener(view -> {
            schedule.startNewDay(clock);
            reminders.clearPending();
            saveAndRefresh();
        });
        reminderSettingsButton.setOnClickListener(view -> openReminderSettings());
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
        reminders.clearNotification();
        reminders.schedule(schedule, clock);
        updateUi();
    }

    private void updateReminderSettings() {
        if (!reminders.notificationsEnabled()) {
            reminderSettingsButton.setText(R.string.enable_notifications);
            reminderSettingsButton.setVisibility(View.VISIBLE);
        } else if (!reminders.exactAlarmsAllowed()) {
            reminderSettingsButton.setText(R.string.enable_precise_reminders);
            reminderSettingsButton.setVisibility(View.VISIBLE);
        } else {
            reminderSettingsButton.setVisibility(View.GONE);
        }
    }

    private void requestReminderAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            if (!getSharedPreferences(REMINDER_PREFERENCES, MODE_PRIVATE)
                    .getBoolean(KEY_NOTIFICATION_REQUESTED, false)) {
                getSharedPreferences(REMINDER_PREFERENCES, MODE_PRIVATE).edit()
                        .putBoolean(KEY_NOTIFICATION_REQUESTED, true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        REQUEST_NOTIFICATIONS);
            }
        } else {
            maybePromptForExactAlarms();
        }
        updateReminderSettings();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
            int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS) {
            updateReminderSettings();
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                maybePromptForExactAlarms();
            }
        }
    }

    private void maybePromptForExactAlarms() {
        if (reminders.notificationsEnabled() && !reminders.exactAlarmsAllowed()
                && !getSharedPreferences(REMINDER_PREFERENCES, MODE_PRIVATE)
                        .getBoolean(KEY_EXACT_PROMPT_SHOWN, false)) {
            getSharedPreferences(REMINDER_PREFERENCES, MODE_PRIVATE).edit()
                    .putBoolean(KEY_EXACT_PROMPT_SHOWN, true).apply();
            new AlertDialog.Builder(this)
                    .setTitle(R.string.exact_alarm_title)
                    .setMessage(R.string.exact_alarm_message)
                    .setPositiveButton(R.string.open_settings,
                            (dialog, which) -> openExactAlarmSettings())
                    .setNegativeButton(R.string.not_now, null)
                    .show();
        }
    }

    private void openReminderSettings() {
        if (reminders.notificationsEnabled()) {
            openExactAlarmSettings();
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                && (!getSharedPreferences(REMINDER_PREFERENCES, MODE_PRIVATE)
                        .getBoolean(KEY_NOTIFICATION_REQUESTED, false)
                        || shouldShowRequestPermissionRationale(
                                Manifest.permission.POST_NOTIFICATIONS))) {
            getSharedPreferences(REMINDER_PREFERENCES, MODE_PRIVATE).edit()
                    .putBoolean(KEY_NOTIFICATION_REQUESTED, true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_NOTIFICATIONS);
        } else {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(intent);
        }
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName())));
        }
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
