package com.nitsutech.sleepremote.ui;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.content.ContextCompat;
import androidx.core.view.InputDeviceCompat;
import androidx.wear.widget.SwipeDismissFrameLayout;

import com.google.gson.Gson;
import com.nitsutech.sleepremote.R;
import com.nitsutech.sleepremote.service.WatchWearListenerService;
import com.nitsutech.sleepremote.wear.WatchDataClient;
import com.nitsutech.sleepremote.wear.WatchHapticHelper;
import com.nitsutech.sleepremote.wear.WatchPrefsManager;
import com.nitsutech.sleepremote.wear.WearProtocol;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Galaxy Watch 8 Classic UI for controlling Sleep as Android remotely:
 * rotating bezel scroll, full back-stack navigation, real alarm toggles,
 * alarm creator, 1-tap nap presets, and sleep tracking controls.
 */
public class WearMainActivity extends AppCompatActivity {

    private static final int SCREEN_HOME = 0;
    private static final int SCREEN_ALARMS = 1;
    private static final int SCREEN_NAPS = 2;
    private static final int SCREEN_CREATE = 3;
    private static final int SCREEN_CONTROLS = 4;
    private static final int SCREEN_WHITE_NOISE = 5;

    private static final Gson GSON = new Gson();

    private WatchPrefsManager prefs;
    private WearProtocol.StatePayload state;

    private SwipeDismissFrameLayout swipeRoot;
    private ScrollView mainScroll;
    private LinearLayout screenHome;
    private LinearLayout screenAlarms;
    private LinearLayout screenNaps;
    private LinearLayout screenCreate;
    private LinearLayout screenControls;
    private LinearLayout screenWhiteNoise;

    private TextView tvNextAlarm;
    private TextView tvPhoneStatus;
    private LinearLayout cardHomeWn;
    private TextView tvHomeWnStatus;
    private Button btnHomeWnToggle;
    private Button btnOpenAlarms;
    private Button btnOpenWhiteNoise;
    private LinearLayout llAlarmsList;
    private LinearLayout llNapsList;

    private TextView tvWnStatus;
    private TextView tvWnTimer;
    private Button btnWnPlayPause;
    private TextView tvWnVolume;
    private HorizontalSliderView sliderWnVolume;
    private Button btnWnTimerNextAlarm;
    private Button btnWnStopOnDismiss;
    private LinearLayout llWnPresets;

    private HorizontalWheelView hwNapCustomMin;
    private Button btnNapCustomStart;
    private Button btnNapAutoWhiteNoise;
    private int customNapMinutes = 25;

    private HorizontalWheelView hwCreateHour;
    private HorizontalWheelView hwCreateMin;
    private TextView tvCreateLabel;
    private Button btnDayMon;
    private Button btnDayTue;
    private Button btnDayWed;
    private Button btnDayThu;
    private Button btnDayFri;
    private Button btnDaySat;
    private Button btnDaySun;
    private Button btnCreateVibrate;
    private Button btnCtrlSnooze;

    private GestureDetector backSwipeDetector;
    private final Deque<Integer> backStack = new ArrayDeque<>();
    private int currentScreen = SCREEN_HOME;

    private int createHour = 8;
    private int createMinute = 0;
    private int createDaysMask = 0;
    private boolean createVibrate = true;
    private String createLabel = "";

    private final BroadcastReceiver syncReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            state = prefs.getState();
            renderCurrentScreen();
        }
    };

    private final BroadcastReceiver actionResultReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String raw = intent.getStringExtra(WatchWearListenerService.EXTRA_RESULT_JSON);
            if (TextUtils.isEmpty(raw)) return;
            try {
                WearProtocol.ActionResultPayload res =
                        GSON.fromJson(raw, WearProtocol.ActionResultPayload.class);
                if (res != null && !res.ok && !TextUtils.isEmpty(res.detail)) {
                    Toast.makeText(WearMainActivity.this, res.detail, Toast.LENGTH_SHORT).show();
                }
            } catch (Exception ignored) {
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wear_main);

        prefs = new WatchPrefsManager(this);
        state = prefs.getState();
        initDefaultCreateTime();

        bindViews();
        setupNavigationBackStack();
        setupListeners();
        renderCurrentScreen();
        WatchDataClient.requestSync(this);
    }

    private void initDefaultCreateTime() {
        Calendar now = Calendar.getInstance();
        now.add(Calendar.HOUR_OF_DAY, 1);
        createHour = now.get(Calendar.HOUR_OF_DAY);
        createMinute = (now.get(Calendar.MINUTE) / 5) * 5;
        createLabel = getString(R.string.preset_label_sleep);
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter syncFilter = new IntentFilter(WatchWearListenerService.ACTION_STATE_SYNCED);
        IntentFilter resFilter = new IntentFilter(WatchWearListenerService.ACTION_RESULT_RECEIVED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(syncReceiver, syncFilter, Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(actionResultReceiver, resFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(syncReceiver, syncFilter);
            registerReceiver(actionResultReceiver, resFilter);
        }
        state = prefs.getState();
        renderCurrentScreen();
        WatchDataClient.requestSync(this);
        if (mainScroll != null) {
            mainScroll.requestFocus();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(syncReceiver);
            unregisterReceiver(actionResultReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (backSwipeDetector != null) {
            backSwipeDetector.onTouchEvent(ev);
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_SCROLL
                && event.isFromSource(InputDeviceCompat.SOURCE_ROTARY_ENCODER)) {
            float delta = -event.getAxisValue(MotionEvent.AXIS_SCROLL) * 140f;
            if (mainScroll != null) {
                mainScroll.smoothScrollBy(0, Math.round(delta));
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    private void bindViews() {
        swipeRoot = findViewById(R.id.wear_swipe_root);
        mainScroll = findViewById(R.id.wear_main_scroll);
        screenHome = findViewById(R.id.screen_home);
        screenAlarms = findViewById(R.id.screen_alarms);
        screenNaps = findViewById(R.id.screen_naps);
        screenCreate = findViewById(R.id.screen_create);
        screenControls = findViewById(R.id.screen_controls);
        screenWhiteNoise = findViewById(R.id.screen_white_noise);

        tvNextAlarm = findViewById(R.id.tv_wear_next_alarm);
        tvPhoneStatus = findViewById(R.id.tv_wear_phone_status);
        cardHomeWn = findViewById(R.id.card_home_wn);
        tvHomeWnStatus = findViewById(R.id.tv_home_wn_status);
        btnHomeWnToggle = findViewById(R.id.btn_home_wn_toggle);
        btnOpenAlarms = findViewById(R.id.btn_wear_open_alarms);
        btnOpenWhiteNoise = findViewById(R.id.btn_wear_open_white_noise);
        llAlarmsList = findViewById(R.id.ll_wear_alarms_list);
        llNapsList = findViewById(R.id.ll_wear_naps_list);

        tvWnStatus = findViewById(R.id.tv_wn_status);
        tvWnTimer = findViewById(R.id.tv_wn_timer);
        btnWnPlayPause = findViewById(R.id.btn_wn_play_pause);
        tvWnVolume = findViewById(R.id.tv_wn_volume);
        sliderWnVolume = findViewById(R.id.slider_wn_volume);
        btnWnTimerNextAlarm = findViewById(R.id.btn_wn_timer_next_alarm);
        btnWnStopOnDismiss = findViewById(R.id.btn_wn_stop_on_dismiss);
        llWnPresets = findViewById(R.id.ll_wear_wn_presets);

        hwNapCustomMin = findViewById(R.id.hw_nap_custom_minutes);
        btnNapCustomStart = findViewById(R.id.btn_nap_custom_start);
        btnNapAutoWhiteNoise = findViewById(R.id.btn_nap_auto_white_noise);

        hwCreateHour = findViewById(R.id.hw_create_hour);
        hwCreateMin = findViewById(R.id.hw_create_min);
        tvCreateLabel = findViewById(R.id.tv_create_label);
        btnDayMon = findViewById(R.id.btn_day_mon);
        btnDayTue = findViewById(R.id.btn_day_tue);
        btnDayWed = findViewById(R.id.btn_day_wed);
        btnDayThu = findViewById(R.id.btn_day_thu);
        btnDayFri = findViewById(R.id.btn_day_fri);
        btnDaySat = findViewById(R.id.btn_day_sat);
        btnDaySun = findViewById(R.id.btn_day_sun);
        btnCreateVibrate = findViewById(R.id.btn_create_vibrate);
        btnCtrlSnooze = findViewById(R.id.btn_ctrl_snooze);
    }

    private void setupNavigationBackStack() {
        swipeRoot.addCallback(new SwipeDismissFrameLayout.Callback() {
            @Override
            public void onDismissed(SwipeDismissFrameLayout layout) {
                finish();
            }
        });

        backSwipeDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) return false;
                if (currentScreen == SCREEN_CREATE) {
                    if (isTouchInsideView(hwCreateHour, e1) || isTouchInsideView(hwCreateMin, e1)) {
                        return false;
                    }
                    if (e1.getRawX() > dp(56)) {
                        return false;
                    }
                } else if (currentScreen == SCREEN_NAPS && isTouchInsideView(hwNapCustomMin, e1)) {
                    return false;
                } else if (currentScreen == SCREEN_WHITE_NOISE && isTouchInsideView(sliderWnVolume, e1)) {
                    return false;
                }
                float dx = e2.getX() - e1.getX();
                float dy = Math.abs(e2.getY() - e1.getY());
                if (currentScreen != SCREEN_HOME && dx > 75f && dx > dy * 1.4f) {
                    navigateBack();
                    return true;
                }
                return false;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (navigateBack()) {
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
    }

    private boolean navigateBack() {
        if (!backStack.isEmpty()) {
            currentScreen = backStack.pop();
            renderCurrentScreen();
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
            return true;
        }
        if (currentScreen != SCREEN_HOME) {
            currentScreen = SCREEN_HOME;
            renderCurrentScreen();
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
            return true;
        }
        return false;
    }

    private void navigateTo(int targetScreen) {
        if (currentScreen != targetScreen) {
            backStack.push(currentScreen);
        }
        currentScreen = targetScreen;
        renderCurrentScreen();
        mainScroll.post(() -> mainScroll.scrollTo(0, 0));
    }

    private void setupListeners() {
        btnOpenAlarms.setOnClickListener(v -> navigateTo(SCREEN_ALARMS));
        findViewById(R.id.btn_wear_open_naps).setOnClickListener(v -> navigateTo(SCREEN_NAPS));
        btnOpenWhiteNoise.setOnClickListener(v -> navigateTo(SCREEN_WHITE_NOISE));
        findViewById(R.id.btn_wear_open_create).setOnClickListener(v -> navigateTo(SCREEN_CREATE));
        findViewById(R.id.btn_wear_open_controls).setOnClickListener(v -> navigateTo(SCREEN_CONTROLS));
        findViewById(R.id.btn_wear_sync_now).setOnClickListener(v -> {
            WatchHapticHelper.pulseTap(this);
            WatchDataClient.requestSync(this);
            Toast.makeText(this, R.string.wear_toast_syncing, Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btn_back_alarms).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btn_back_naps).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btn_back_create).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btn_back_controls).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btn_back_white_noise).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btn_wn_refresh).setOnClickListener(v -> {
            WatchHapticHelper.pulseTap(this);
            WatchDataClient.requestSync(this);
            Toast.makeText(this, R.string.wear_toast_syncing, Toast.LENGTH_SHORT).show();
        });

        btnHomeWnToggle.setOnClickListener(v -> toggleWhiteNoisePlayback());
        findViewById(R.id.btn_home_wn_stop).setOnClickListener(v -> stopWhiteNoisePlayback());
        btnWnPlayPause.setOnClickListener(v -> toggleWhiteNoisePlayback());
        findViewById(R.id.btn_wn_stop).setOnClickListener(v -> stopWhiteNoisePlayback());

        sliderWnVolume.setRange(0, 100);
        sliderWnVolume.setOnSliderChangeListener(new HorizontalSliderView.OnSliderChangeListener() {
            @Override
            public void onChanging(int value) {
                tvWnVolume.setText(getString(R.string.wear_wn_volume_label_fmt, value));
            }

            @Override
            public void onCommit(int value) {
                WatchHapticHelper.pulseTap(WearMainActivity.this);
                state.whiteNoiseMasterVolume = value;
                prefs.saveState(state);
                tvWnVolume.setText(getString(R.string.wear_wn_volume_label_fmt, value));
                WatchDataClient.setWhiteNoiseVolume(WearMainActivity.this, value);
            }
        });

        findViewById(R.id.btn_wn_timer_15).setOnClickListener(v -> setWhiteNoiseTimer(15));
        findViewById(R.id.btn_wn_timer_30).setOnClickListener(v -> setWhiteNoiseTimer(30));
        findViewById(R.id.btn_wn_timer_45).setOnClickListener(v -> setWhiteNoiseTimer(45));
        findViewById(R.id.btn_wn_timer_60).setOnClickListener(v -> setWhiteNoiseTimer(60));
        findViewById(R.id.btn_wn_timer_off).setOnClickListener(v -> cancelWhiteNoiseTimer());
        btnWnTimerNextAlarm.setOnClickListener(v -> triggerNextAlarmTimer());
        btnWnStopOnDismiss.setOnClickListener(v -> toggleStopOnDismiss());

        btnNapAutoWhiteNoise.setOnClickListener(v -> toggleAutoWhiteNoiseOnNap());

        hwNapCustomMin.setRange(1, 180);
        hwNapCustomMin.setValue(customNapMinutes);
        hwNapCustomMin.setOnValueChangedListener(val -> {
            customNapMinutes = val;
            WatchHapticHelper.pulseTap(this);
            updateCustomNapButtonText();
        });
        btnNapCustomStart.setOnClickListener(v -> {
            triggerQuickNap(customNapMinutes);
        });

        findViewById(R.id.btn_wear_refresh_alarms).setOnClickListener(v -> {
            WatchHapticHelper.pulseTap(this);
            WatchDataClient.requestSync(this);
            Toast.makeText(this, R.string.wear_toast_syncing, Toast.LENGTH_SHORT).show();
        });

        // Create Alarm Horizontal Wheel Pickers
        hwCreateHour.setRange(0, 23);
        hwCreateHour.setOnValueChangedListener(val -> {
            createHour = val;
            WatchHapticHelper.pulseTap(this);
        });
        hwCreateMin.setRange(0, 59);
        hwCreateMin.setOnValueChangedListener(val -> {
            createMinute = val;
            WatchHapticHelper.pulseTap(this);
        });

        // Optional Day Toggles
        btnDayMon.setOnClickListener(v -> toggleDayBit(WearProtocol.BIT_MON));
        btnDayTue.setOnClickListener(v -> toggleDayBit(WearProtocol.BIT_TUE));
        btnDayWed.setOnClickListener(v -> toggleDayBit(WearProtocol.BIT_WED));
        btnDayThu.setOnClickListener(v -> toggleDayBit(WearProtocol.BIT_THU));
        btnDayFri.setOnClickListener(v -> toggleDayBit(WearProtocol.BIT_FRI));
        btnDaySat.setOnClickListener(v -> toggleDayBit(WearProtocol.BIT_SAT));
        btnDaySun.setOnClickListener(v -> toggleDayBit(WearProtocol.BIT_SUN));

        // Label Presets & Custom Input
        findViewById(R.id.btn_lbl_sleep).setOnClickListener(v -> setCreateLabel(getString(R.string.preset_label_sleep)));
        findViewById(R.id.btn_lbl_work).setOnClickListener(v -> setCreateLabel(getString(R.string.preset_label_work)));
        findViewById(R.id.btn_lbl_wake).setOnClickListener(v -> setCreateLabel(getString(R.string.preset_label_wake)));
        findViewById(R.id.btn_lbl_custom).setOnClickListener(v -> showLabelInputDialog());

        btnCreateVibrate.setOnClickListener(v -> {
            WatchHapticHelper.pulseTap(this);
            createVibrate = !createVibrate;
            renderCreateScreen();
        });

        findViewById(R.id.btn_create_save).setOnClickListener(v -> {
            WatchHapticHelper.pulseConfirm(this);
            WatchDataClient.createAlarm(
                    this, createHour, createMinute, createLabel, createDaysMask, createVibrate);
            String timeStr = String.format(Locale.US, "%02d:%02d", createHour, createMinute);
            Toast.makeText(this, getString(R.string.wear_toast_alarm_created, timeStr), Toast.LENGTH_SHORT).show();
            navigateBack();
        });

        // Quick Sleep Controls
        findViewById(R.id.btn_ctrl_start_track).setOnClickListener(v ->
                triggerSleepAction(WearProtocol.ACTION_START_TRACK, R.string.wear_toast_track_started, true));
        findViewById(R.id.btn_ctrl_start_ideal).setOnClickListener(v ->
                triggerSleepAction(WearProtocol.ACTION_START_IDEAL, R.string.wear_toast_track_ideal, true));
        findViewById(R.id.btn_ctrl_stop_track).setOnClickListener(v ->
                triggerSleepAction(WearProtocol.ACTION_STOP_TRACK, R.string.wear_toast_track_stopped, false));
        btnCtrlSnooze.setOnClickListener(v ->
                triggerSleepAction(WearProtocol.ACTION_SNOOZE, R.string.wear_toast_snoozed, null));
        findViewById(R.id.btn_ctrl_skip_next).setOnClickListener(v ->
                triggerSleepAction(WearProtocol.ACTION_SKIP_NEXT, R.string.wear_toast_skipped, null));
        findViewById(R.id.btn_ctrl_dismiss).setOnClickListener(v ->
                triggerSleepAction(WearProtocol.ACTION_DISMISS, R.string.wear_toast_dismissed, null));
    }

    private void triggerSleepAction(String action, int toastResId, Boolean trackingState) {
        WatchHapticHelper.pulseConfirm(this);
        if (trackingState != null) {
            state.trackingActive = trackingState;
            prefs.saveState(state);
        }
        WatchDataClient.sendSleepAction(this, action, state.defaultSnoozeMinutes);
        Toast.makeText(this, toastResId, Toast.LENGTH_SHORT).show();
        renderCurrentScreen();
    }

    private void toggleDayBit(int bit) {
        WatchHapticHelper.pulseTap(this);
        createDaysMask ^= bit;
        renderCreateScreen();
    }

    private void setCreateLabel(String label) {
        WatchHapticHelper.pulseTap(this);
        createLabel = label;
        renderCreateScreen();
    }

    private void showLabelInputDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(createLabel);
        input.setHint(R.string.wear_hint_alarm_label);
        new AlertDialog.Builder(this)
                .setTitle(R.string.wear_dialog_label_title)
                .setView(input)
                .setPositiveButton(R.string.wear_ok, (d, w) -> {
                    String val = input.getText() != null ? input.getText().toString().trim() : "";
                    createLabel = TextUtils.isEmpty(val) ? getString(R.string.preset_label_sleep) : val;
                    renderCreateScreen();
                })
                .setNegativeButton(R.string.wear_cancel, null)
                .show();
    }

    private void renderCurrentScreen() {
        if (currentScreen == SCREEN_WHITE_NOISE && !state.whiteNoiseInstalled) {
            backStack.clear();
            currentScreen = SCREEN_HOME;
        }
        swipeRoot.setSwipeable(currentScreen == SCREEN_HOME);

        screenHome.setVisibility(currentScreen == SCREEN_HOME ? View.VISIBLE : View.GONE);
        screenAlarms.setVisibility(currentScreen == SCREEN_ALARMS ? View.VISIBLE : View.GONE);
        screenNaps.setVisibility(currentScreen == SCREEN_NAPS ? View.VISIBLE : View.GONE);
        screenCreate.setVisibility(currentScreen == SCREEN_CREATE ? View.VISIBLE : View.GONE);
        screenControls.setVisibility(currentScreen == SCREEN_CONTROLS ? View.VISIBLE : View.GONE);
        screenWhiteNoise.setVisibility(currentScreen == SCREEN_WHITE_NOISE ? View.VISIBLE : View.GONE);

        if (currentScreen == SCREEN_HOME) {
            renderHomeScreen();
        } else if (currentScreen == SCREEN_ALARMS) {
            renderAlarmsScreen();
        } else if (currentScreen == SCREEN_NAPS) {
            renderNapsScreen();
        } else if (currentScreen == SCREEN_CREATE) {
            renderCreateScreen();
        } else if (currentScreen == SCREEN_CONTROLS) {
            renderControlsScreen();
        } else if (currentScreen == SCREEN_WHITE_NOISE) {
            renderWhiteNoiseScreen();
        }
    }

    private List<WearProtocol.AlarmDto> getSortedAlarms() {
        List<WearProtocol.AlarmDto> alarms = state.alarms != null
                ? new ArrayList<>(state.alarms)
                : new ArrayList<>();
        final long nowMs = System.currentTimeMillis();
        alarms.sort(Comparator
                .comparing((WearProtocol.AlarmDto a) -> !a.enabled)
                .thenComparingLong(a -> WearProtocol.computeNextAlarmMillis(
                        a.hour, a.minutes, a.daysOfWeek, nowMs))
                .thenComparingLong(a -> a.id));
        return alarms;
    }

    private String resolveDisplayLabel(WearProtocol.AlarmDto alarm) {
        if (!TextUtils.isEmpty(alarm.label)) {
            return alarm.label;
        }
        if (state.alarmAliases != null) {
            String alias = state.alarmAliases.get(alarm.id);
            if (!TextUtils.isEmpty(alias)) {
                return alias;
            }
        }
        return getString(R.string.alarm_default_id_fmt, alarm.id);
    }

    private void renderHomeScreen() {
        List<WearProtocol.AlarmDto> alarms = getSortedAlarms();
        int enabledCount = 0;
        WearProtocol.AlarmDto nextEnabled = null;
        for (WearProtocol.AlarmDto a : alarms) {
            if (a.enabled) {
                enabledCount++;
                if (nextEnabled == null) {
                    nextEnabled = a;
                }
            }
        }

        if (nextEnabled != null) {
            String time = String.format(Locale.US, "%02d:%02d", nextEnabled.hour, nextEnabled.minutes);
            tvNextAlarm.setText(getString(R.string.wear_next_alarm_fmt, time, resolveDisplayLabel(nextEnabled)));
        } else {
            tvNextAlarm.setText(R.string.wear_no_active_alarms);
        }

        if (!state.sleepInstalled && state.syncedAtMs > 0) {
            tvPhoneStatus.setText(R.string.wear_status_sleep_missing);
        } else if (state.syncedAtMs > 0 && !state.readPermissionGranted) {
            tvPhoneStatus.setText(R.string.wear_status_perm_needed);
        } else if (state.trackingActive) {
            tvPhoneStatus.setText(R.string.wear_status_tracking_on);
        } else if (state.syncedAtMs > 0) {
            tvPhoneStatus.setText(getString(R.string.wear_status_synced,
                    TextUtils.isEmpty(state.phoneName) ? "Phone" : state.phoneName));
        } else {
            tvPhoneStatus.setText(R.string.wear_status_waiting_sync);
        }

        btnOpenAlarms.setText(getString(R.string.wear_btn_alarms_count, enabledCount, alarms.size()));
        btnOpenWhiteNoise.setVisibility(state.whiteNoiseInstalled ? View.VISIBLE : View.GONE);

        boolean showHomeWn = state.whiteNoiseInstalled
                && (state.whiteNoisePlaying || state.whiteNoiseHasActiveTracks);
        cardHomeWn.setVisibility(showHomeWn ? View.VISIBLE : View.GONE);
        if (showHomeWn) {
            String summary = !TextUtils.isEmpty(state.whiteNoiseSummary)
                    ? state.whiteNoiseSummary
                    : getString(R.string.wear_btn_white_noise);
            tvHomeWnStatus.setText(getString(
                    state.whiteNoisePlaying ? R.string.wear_wn_home_playing : R.string.wear_wn_home_paused,
                    summary));
            btnHomeWnToggle.setText(state.whiteNoisePlaying ? R.string.wear_wn_pause : R.string.wear_wn_play);
            btnHomeWnToggle.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    state.whiteNoisePlaying ? R.color.wear_amber : R.color.wear_green));
        }
    }

    private void renderAlarmsScreen() {
        llAlarmsList.removeAllViews();
        List<WearProtocol.AlarmDto> alarms = getSortedAlarms();

        if (alarms.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(!state.readPermissionGranted && state.syncedAtMs > 0
                    ? R.string.wear_alarms_need_perm
                    : R.string.wear_alarms_empty);
            empty.setTextColor(ContextCompat.getColor(this, R.color.wear_text_muted));
            empty.setGravity(Gravity.CENTER);
            empty.setTextSize(13f);
            empty.setPadding(8, 16, 8, 16);
            llAlarmsList.addView(empty);
            return;
        }

        int padH = dp(12);
        int padV = dp(10);
        for (WearProtocol.AlarmDto alarm : alarms) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.bg_wear_card);
            card.setPadding(padH, padV, padH, padV);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = dp(8);
            card.setLayoutParams(lp);

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            );
            left.setLayoutParams(leftLp);

            TextView tvTime = new TextView(this);
            tvTime.setText(String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minutes));
            tvTime.setTextColor(ContextCompat.getColor(this,
                    alarm.enabled ? R.color.wear_text : R.color.wear_text_muted));
            tvTime.setTextSize(18f);
            tvTime.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView tvLbl = new TextView(this);
            tvLbl.setText(resolveDisplayLabel(alarm));
            tvLbl.setTextColor(ContextCompat.getColor(this,
                    alarm.enabled ? R.color.wear_teal : R.color.wear_text_muted));
            tvLbl.setTextSize(12f);

            String daysMeta = formatDaysCompact(alarm.daysOfWeek);
            if (alarm.smartPeriodMinutes > 0) {
                daysMeta = daysMeta + " · " + getString(R.string.wear_smart_period_fmt, alarm.smartPeriodMinutes);
            }
            TextView tvDays = new TextView(this);
            tvDays.setText(daysMeta);
            tvDays.setTextColor(ContextCompat.getColor(this, R.color.wear_text_muted));
            tvDays.setTextSize(11f);

            left.addView(tvTime);
            left.addView(tvLbl);
            left.addView(tvDays);

            TextView tvBadge = new TextView(this);
            tvBadge.setText(alarm.enabled ? R.string.wear_state_on : R.string.wear_state_off);
            tvBadge.setTextColor(ContextCompat.getColor(this,
                    alarm.enabled ? R.color.wear_bg : R.color.wear_text_muted));
            tvBadge.setBackgroundResource(R.drawable.bg_wear_chip);
            tvBadge.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    alarm.enabled ? R.color.wear_teal : R.color.wear_chip_off));
            tvBadge.setTextSize(11f);
            tvBadge.setTypeface(null, android.graphics.Typeface.BOLD);
            tvBadge.setGravity(Gravity.CENTER);
            tvBadge.setPadding(dp(12), dp(6), dp(12), dp(6));

            card.addView(left);
            card.addView(tvBadge);

            card.setOnClickListener(v -> {
                WatchHapticHelper.pulseConfirm(this);
                boolean target = !alarm.enabled;
                alarm.enabled = target;
                prefs.saveState(state);
                WatchDataClient.toggleAlarm(this, alarm.id, alarm.label, target);
                renderAlarmsScreen();
            });

            llAlarmsList.addView(card);
        }
    }

    private void renderNapsScreen() {
        btnNapAutoWhiteNoise.setVisibility(state.whiteNoiseInstalled ? View.VISIBLE : View.GONE);
        if (state.whiteNoiseInstalled) {
            btnNapAutoWhiteNoise.setText(state.autoWhiteNoiseOnNap
                    ? R.string.wear_nap_auto_wn_on
                    : R.string.wear_nap_auto_wn_off);
            btnNapAutoWhiteNoise.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    state.autoWhiteNoiseOnNap ? R.color.wear_teal : R.color.wear_chip_off));
            btnNapAutoWhiteNoise.setTextColor(ContextCompat.getColor(this,
                    state.autoWhiteNoiseOnNap ? R.color.wear_bg : R.color.wear_text));
        }

        llNapsList.removeAllViews();
        List<Integer> presets = state.napPresets;
        for (Integer mins : presets) {
            Calendar target = Calendar.getInstance();
            target.add(Calendar.MINUTE, mins);
            String wakeStr = String.format(Locale.US, "%02d:%02d",
                    target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE));

            AppCompatButton btn = new AppCompatButton(this);
            btn.setText(getString(R.string.wear_nap_btn_fmt, mins, wakeStr));
            btn.setTextColor(ContextCompat.getColor(this, R.color.wear_text));
            btn.setBackgroundResource(R.drawable.bg_wear_pill);
            btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_primary));
            btn.setStateListAnimator(null);
            btn.setAllCaps(false);
            btn.setTextSize(13f);
            btn.setTypeface(null, android.graphics.Typeface.BOLD);
            btn.setMaxLines(1);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(46)
            );
            lp.bottomMargin = dp(8);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> triggerQuickNap(mins));
            llNapsList.addView(btn);
        }
        if (hwNapCustomMin.getValue() != customNapMinutes) {
            hwNapCustomMin.setValue(customNapMinutes);
        }
        updateCustomNapButtonText();
    }

    private void toggleAutoWhiteNoiseOnNap() {
        WatchHapticHelper.pulseConfirm(this);
        boolean next = !state.autoWhiteNoiseOnNap;
        state.autoWhiteNoiseOnNap = next;
        prefs.saveState(state);
        WatchDataClient.setAutoWhiteNoiseOnNap(this, next);
        Toast.makeText(this,
                next ? R.string.wear_toast_nap_auto_wn_on : R.string.wear_toast_nap_auto_wn_off,
                Toast.LENGTH_SHORT).show();
        renderNapsScreen();
    }

    private void triggerQuickNap(int mins) {
        WatchHapticHelper.pulseConfirm(this);
        Calendar target = Calendar.getInstance();
        target.add(Calendar.MINUTE, mins);
        String wakeStr = String.format(Locale.US, "%02d:%02d",
                target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE));
        String label = getString(R.string.nap_alarm_label_fmt, mins);
        boolean withWn = state.whiteNoiseInstalled && state.autoWhiteNoiseOnNap;
        if (withWn) {
            state.whiteNoisePlaying = true;
            state.whiteNoiseHasActiveTracks = true;
            prefs.saveState(state);
        }
        WatchDataClient.createNap(this, mins, label, withWn);
        Toast.makeText(this, getString(
                withWn ? R.string.wear_toast_nap_created_with_wn : R.string.wear_toast_nap_created,
                mins, wakeStr), Toast.LENGTH_SHORT).show();
    }

    private void updateCustomNapButtonText() {
        Calendar target = Calendar.getInstance();
        target.add(Calendar.MINUTE, customNapMinutes);
        String wakeStr = String.format(Locale.US, "%02d:%02d",
                target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE));
        btnNapCustomStart.setText(getString(R.string.wear_nap_btn_fmt, customNapMinutes, wakeStr));
    }

    private boolean isTouchInsideView(View view, MotionEvent ev) {
        if (view == null || view.getVisibility() != View.VISIBLE) return false;
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        float rx = ev.getRawX();
        float ry = ev.getRawY();
        return rx >= loc[0] && rx <= loc[0] + view.getWidth()
                && ry >= loc[1] && ry <= loc[1] + view.getHeight();
    }

    private void renderCreateScreen() {
        if (hwCreateHour.getValue() != createHour) {
            hwCreateHour.setValue(createHour);
        }
        if (hwCreateMin.getValue() != createMinute) {
            hwCreateMin.setValue(createMinute);
        }
        tvCreateLabel.setText(getString(R.string.wear_label_preview_fmt, createLabel));

        styleDayBtn(btnDayMon, (createDaysMask & WearProtocol.BIT_MON) != 0);
        styleDayBtn(btnDayTue, (createDaysMask & WearProtocol.BIT_TUE) != 0);
        styleDayBtn(btnDayWed, (createDaysMask & WearProtocol.BIT_WED) != 0);
        styleDayBtn(btnDayThu, (createDaysMask & WearProtocol.BIT_THU) != 0);
        styleDayBtn(btnDayFri, (createDaysMask & WearProtocol.BIT_FRI) != 0);
        styleDayBtn(btnDaySat, (createDaysMask & WearProtocol.BIT_SAT) != 0);
        styleDayBtn(btnDaySun, (createDaysMask & WearProtocol.BIT_SUN) != 0);

        btnCreateVibrate.setText(createVibrate
                ? R.string.wear_vibrate_on
                : R.string.wear_vibrate_off);
        btnCreateVibrate.setBackgroundTintList(ContextCompat.getColorStateList(this,
                createVibrate ? R.color.wear_card_active : R.color.wear_chip_off));
    }

    private void renderControlsScreen() {
        int snooze = state.defaultSnoozeMinutes > 0 ? state.defaultSnoozeMinutes : 10;
        btnCtrlSnooze.setText(getString(R.string.wear_ctrl_snooze_fmt, snooze));
    }

    private void toggleWhiteNoisePlayback() {
        WatchHapticHelper.pulseConfirm(this);
        boolean nextPlaying = !state.whiteNoisePlaying;
        state.whiteNoisePlaying = nextPlaying;
        if (nextPlaying) {
            state.whiteNoiseHasActiveTracks = true;
        }
        prefs.saveState(state);
        WatchDataClient.sendWhiteNoiseSimple(this, WearProtocol.WN_ACTION_TOGGLE);
        Toast.makeText(this,
                nextPlaying ? R.string.wear_toast_wn_started : R.string.wear_toast_wn_paused,
                Toast.LENGTH_SHORT).show();
        renderCurrentScreen();
    }

    private void stopWhiteNoisePlayback() {
        WatchHapticHelper.pulseConfirm(this);
        state.whiteNoisePlaying = false;
        state.whiteNoiseHasActiveTracks = false;
        state.whiteNoiseActivePresetId = "";
        state.whiteNoiseTimerActive = false;
        state.whiteNoiseTimerRemainingMs = 0L;
        prefs.saveState(state);
        WatchDataClient.sendWhiteNoiseSimple(this, WearProtocol.WN_ACTION_STOP);
        Toast.makeText(this, R.string.wear_toast_wn_stopped, Toast.LENGTH_SHORT).show();
        renderCurrentScreen();
    }

    private void setWhiteNoiseTimer(int minutes) {
        WatchHapticHelper.pulseConfirm(this);
        state.whiteNoiseTimerActive = true;
        state.whiteNoiseTimerRemainingMs = minutes * 60_000L;
        prefs.saveState(state);
        WatchDataClient.setWhiteNoiseTimer(this, minutes);
        Toast.makeText(this, getString(R.string.wear_toast_wn_timer_set, minutes), Toast.LENGTH_SHORT).show();
        renderWhiteNoiseScreen();
    }

    private void triggerNextAlarmTimer() {
        long nextMs = resolveNextEnabledAlarmMillis();
        if (nextMs <= 0) {
            WatchHapticHelper.pulseTap(this);
            Toast.makeText(this, R.string.wear_wn_timer_no_alarm, Toast.LENGTH_SHORT).show();
            return;
        }
        int mins = (int) Math.max(1, Math.min(720, Math.round((nextMs - System.currentTimeMillis()) / 60_000.0)));
        WatchHapticHelper.pulseConfirm(this);
        state.whiteNoiseTimerActive = true;
        state.whiteNoiseTimerRemainingMs = mins * 60_000L;
        prefs.saveState(state);
        WatchDataClient.setWhiteNoiseTimerFromNextAlarm(this);
        Toast.makeText(this, getString(R.string.wear_toast_wn_timer_set, mins), Toast.LENGTH_SHORT).show();
        renderWhiteNoiseScreen();
    }

    private void toggleStopOnDismiss() {
        WatchHapticHelper.pulseConfirm(this);
        boolean next = !state.stopWhiteNoiseOnDismiss;
        state.stopWhiteNoiseOnDismiss = next;
        prefs.saveState(state);
        WatchDataClient.setStopWhiteNoiseOnDismiss(this, next);
        Toast.makeText(this,
                next ? R.string.wear_toast_wn_stop_dismiss_on : R.string.wear_toast_wn_stop_dismiss_off,
                Toast.LENGTH_SHORT).show();
        renderWhiteNoiseScreen();
    }

    private long resolveNextEnabledAlarmMillis() {
        long nowMs = System.currentTimeMillis();
        long best = 0L;
        if (state.alarms != null) {
            for (WearProtocol.AlarmDto a : state.alarms) {
                if (!a.enabled) continue;
                long candidate = WearProtocol.computeNextAlarmMillis(a.hour, a.minutes, a.daysOfWeek, nowMs);
                if (best == 0L || candidate < best) {
                    best = candidate;
                }
            }
        }
        if (best > nowMs) return best;
        return state.nextAlarmTimeMs > nowMs ? state.nextAlarmTimeMs : 0L;
    }

    private void cancelWhiteNoiseTimer() {
        WatchHapticHelper.pulseTap(this);
        state.whiteNoiseTimerActive = false;
        state.whiteNoiseTimerRemainingMs = 0L;
        prefs.saveState(state);
        WatchDataClient.sendWhiteNoiseSimple(this, WearProtocol.WN_ACTION_CANCEL_TIMER);
        Toast.makeText(this, R.string.wear_toast_wn_timer_off, Toast.LENGTH_SHORT).show();
        renderWhiteNoiseScreen();
    }

    private void renderWhiteNoiseScreen() {
        String summary = !TextUtils.isEmpty(state.whiteNoiseSummary)
                ? state.whiteNoiseSummary
                : getString(R.string.wear_wn_status_stopped);

        if (state.whiteNoisePlaying) {
            tvWnStatus.setText(getString(R.string.wear_wn_status_playing, summary));
            tvWnStatus.setTextColor(ContextCompat.getColor(this, R.color.wear_teal));
        } else if (state.whiteNoiseHasActiveTracks) {
            tvWnStatus.setText(getString(R.string.wear_wn_status_paused, summary));
            tvWnStatus.setTextColor(ContextCompat.getColor(this, R.color.wear_amber));
        } else {
            tvWnStatus.setText(R.string.wear_wn_status_stopped);
            tvWnStatus.setTextColor(ContextCompat.getColor(this, R.color.wear_text_muted));
        }

        if (state.whiteNoiseTimerActive && state.whiteNoiseTimerRemainingMs > 0) {
            int minsLeft = (int) Math.ceil(state.whiteNoiseTimerRemainingMs / 60_000.0);
            tvWnTimer.setText(getString(R.string.wear_wn_timer_fmt, Math.max(1, minsLeft)));
            tvWnTimer.setTextColor(ContextCompat.getColor(this, R.color.wear_teal));
        } else {
            tvWnTimer.setText(R.string.wear_wn_timer_off);
            tvWnTimer.setTextColor(ContextCompat.getColor(this, R.color.wear_text_muted));
        }

        btnWnPlayPause.setText(state.whiteNoisePlaying ? R.string.wear_wn_pause : R.string.wear_wn_play);
        btnWnPlayPause.setBackgroundTintList(ContextCompat.getColorStateList(this,
                state.whiteNoisePlaying ? R.color.wear_amber : R.color.wear_green));

        tvWnVolume.setText(getString(R.string.wear_wn_volume_label_fmt, state.whiteNoiseMasterVolume));
        if (!sliderWnVolume.isDragging()) {
            sliderWnVolume.setValue(state.whiteNoiseMasterVolume);
        }

        long nextMs = resolveNextEnabledAlarmMillis();
        if (nextMs > 0) {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(nextMs);
            String timeStr = String.format(Locale.US, "%02d:%02d",
                    cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
            int mins = (int) Math.max(1, Math.min(720, Math.round((nextMs - System.currentTimeMillis()) / 60_000.0)));
            btnWnTimerNextAlarm.setText(getString(R.string.wear_wn_timer_next_alarm_fmt, timeStr, mins));
            btnWnTimerNextAlarm.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_primary));
            btnWnTimerNextAlarm.setTextColor(ContextCompat.getColor(this, R.color.wear_text));
        } else {
            btnWnTimerNextAlarm.setText(R.string.wear_wn_timer_no_alarm);
            btnWnTimerNextAlarm.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_chip_off));
            btnWnTimerNextAlarm.setTextColor(ContextCompat.getColor(this, R.color.wear_text_muted));
        }

        btnWnStopOnDismiss.setText(state.stopWhiteNoiseOnDismiss
                ? R.string.wear_wn_stop_dismiss_on
                : R.string.wear_wn_stop_dismiss_off);
        btnWnStopOnDismiss.setBackgroundTintList(ContextCompat.getColorStateList(this,
                state.stopWhiteNoiseOnDismiss ? R.color.wear_teal : R.color.wear_chip_off));
        btnWnStopOnDismiss.setTextColor(ContextCompat.getColor(this,
                state.stopWhiteNoiseOnDismiss ? R.color.wear_bg : R.color.wear_text));

        llWnPresets.removeAllViews();
        List<WearProtocol.WhiteNoisePresetDto> presets = state.whiteNoisePresets;
        if (presets == null || presets.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.wear_wn_presets_empty);
            empty.setTextColor(ContextCompat.getColor(this, R.color.wear_text_muted));
            empty.setGravity(Gravity.CENTER);
            empty.setTextSize(12f);
            empty.setPadding(8, 12, 8, 12);
            llWnPresets.addView(empty);
            return;
        }

        for (WearProtocol.WhiteNoisePresetDto preset : presets) {
            boolean isActive = state.whiteNoisePlaying
                    && !TextUtils.isEmpty(state.whiteNoiseActivePresetId)
                    && state.whiteNoiseActivePresetId.equals(preset.id);

            String label = preset.custom
                    ? getString(R.string.wear_wn_preset_custom_fmt, preset.name)
                    : preset.name;
            if (isActive) {
                label = getString(R.string.wear_wn_preset_active_fmt, label);
            }

            AppCompatButton btn = new AppCompatButton(this);
            btn.setText(label);
            btn.setTextColor(ContextCompat.getColor(this,
                    isActive ? R.color.wear_bg : R.color.wear_text));
            btn.setBackgroundResource(R.drawable.bg_wear_pill);
            btn.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    isActive ? R.color.wear_teal : R.color.wear_primary));
            btn.setStateListAnimator(null);
            btn.setAllCaps(false);
            btn.setTextSize(13f);
            btn.setTypeface(null, android.graphics.Typeface.BOLD);
            btn.setMaxLines(1);
            btn.setEllipsize(TextUtils.TruncateAt.END);
            btn.setPadding(dp(12), 0, dp(12), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(44)
            );
            lp.bottomMargin = dp(8);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> {
                WatchHapticHelper.pulseConfirm(this);
                state.whiteNoisePlaying = true;
                state.whiteNoiseHasActiveTracks = true;
                state.whiteNoiseActivePresetId = preset.id;
                state.whiteNoiseSummary = preset.name;
                prefs.saveState(state);
                WatchDataClient.playWhiteNoisePreset(this, preset.id);
                Toast.makeText(this, getString(R.string.wear_toast_wn_preset, preset.name),
                        Toast.LENGTH_SHORT).show();
                renderWhiteNoiseScreen();
            });
            llWnPresets.addView(btn);
        }
    }

    private void styleDayBtn(Button btn, boolean active) {
        btn.setBackgroundTintList(ContextCompat.getColorStateList(this,
                active ? R.color.wear_primary : R.color.wear_chip_off));
    }

    private String formatDaysCompact(int mask) {
        if (mask == 0) return getString(R.string.days_one_time);
        if (mask == 0x7f) return getString(R.string.days_every_day);
        if (mask == (WearProtocol.BIT_MON | WearProtocol.BIT_TUE | WearProtocol.BIT_WED
                | WearProtocol.BIT_THU | WearProtocol.BIT_FRI)) {
            return getString(R.string.days_weekdays);
        }
        if (mask == (WearProtocol.BIT_SAT | WearProtocol.BIT_SUN)) {
            return getString(R.string.days_weekends);
        }
        List<String> parts = new ArrayList<>();
        if ((mask & WearProtocol.BIT_MON) != 0) parts.add(getString(R.string.day_short_mon));
        if ((mask & WearProtocol.BIT_TUE) != 0) parts.add(getString(R.string.day_short_tue));
        if ((mask & WearProtocol.BIT_WED) != 0) parts.add(getString(R.string.day_short_wed));
        if ((mask & WearProtocol.BIT_THU) != 0) parts.add(getString(R.string.day_short_thu));
        if ((mask & WearProtocol.BIT_FRI) != 0) parts.add(getString(R.string.day_short_fri));
        if ((mask & WearProtocol.BIT_SAT) != 0) parts.add(getString(R.string.day_short_sat));
        if ((mask & WearProtocol.BIT_SUN) != 0) parts.add(getString(R.string.day_short_sun));
        return TextUtils.join(" ", parts);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
