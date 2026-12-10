package com.nitsutech.sleepremote.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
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
import com.nitsutech.sleepremote.alarm.WatchAlarmScheduler;
import com.nitsutech.sleepremote.alarm.WatchAlarmService;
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
    private Button btnHomeDismissNotif;
    private LinearLayout cardHomeWn;
    private TextView tvHomeWnStatus;
    private Button btnHomeWnToggle;
    private TextView tvHomeWnVolume;
    private HorizontalSliderView sliderHomeWnVolume;
    private Button btnAlarmPerms;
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
    private LinearLayout layoutNapWnVolume;
    private TextView tvNapWnVolume;
    private HorizontalSliderView sliderNapWnVolume;
    private Button btnNapTargetWatch;
    private Button btnNapTargetBoth;
    private Button btnNapTargetPhone;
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
    private Button btnCreateTargetWatch;
    private Button btnCreateTargetBoth;
    private Button btnCreateTargetPhone;
    private Button btnCreateVibrate;
    private Button btnCreateWatchSound;
    private Button btnCtrlSnooze;
    private Button btnCtrlDismissNotif;

    private GestureDetector backSwipeDetector;
    private final Deque<Integer> backStack = new ArrayDeque<>();
    private int currentScreen = SCREEN_HOME;

    private static final long CONFIRM_WINDOW_MS = 3000L;

    private int createHour = 8;
    private int createMinute = 0;
    private int createDaysMask = 0;
    private boolean createVibrate = true;
    private boolean createWatchSound = true;
    private String createLabel = "";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private String armedNapKey = null;
    private long armedNapExpiresAtMs = 0L;
    private final Runnable clearArmedNapRunnable = () -> {
        armedNapKey = null;
        armedNapExpiresAtMs = 0L;
        if (currentScreen == SCREEN_NAPS) {
            renderNapsScreen();
        }
    };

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
        if (WatchAlarmService.isRinging()) {
            startActivity(WatchAlarmService.buildActiveRingIntent(this));
        }
        if (mainScroll != null) {
            mainScroll.requestFocus();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        clearArmedNap();
        try {
            unregisterReceiver(syncReceiver);
            unregisterReceiver(actionResultReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (currentScreen == SCREEN_HOME && swipeRoot != null) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN && isTouchInsideView(sliderHomeWnVolume, ev)) {
                swipeRoot.setSwipeable(false);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                swipeRoot.setSwipeable(true);
            }
        }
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
        btnHomeDismissNotif = findViewById(R.id.btn_wear_home_dismiss_notif);
        cardHomeWn = findViewById(R.id.card_home_wn);
        tvHomeWnStatus = findViewById(R.id.tv_home_wn_status);
        btnHomeWnToggle = findViewById(R.id.btn_home_wn_toggle);
        tvHomeWnVolume = findViewById(R.id.tv_home_wn_volume);
        sliderHomeWnVolume = findViewById(R.id.slider_home_wn_volume);
        btnAlarmPerms = findViewById(R.id.btn_wear_alarm_perms);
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
        layoutNapWnVolume = findViewById(R.id.layout_nap_wn_volume);
        tvNapWnVolume = findViewById(R.id.tv_nap_wn_volume);
        sliderNapWnVolume = findViewById(R.id.slider_nap_wn_volume);
        btnNapTargetWatch = findViewById(R.id.btn_nap_target_watch);
        btnNapTargetBoth = findViewById(R.id.btn_nap_target_both);
        btnNapTargetPhone = findViewById(R.id.btn_nap_target_phone);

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
        btnCreateTargetWatch = findViewById(R.id.btn_create_target_watch);
        btnCreateTargetBoth = findViewById(R.id.btn_create_target_both);
        btnCreateTargetPhone = findViewById(R.id.btn_create_target_phone);
        btnCreateVibrate = findViewById(R.id.btn_create_vibrate);
        btnCreateWatchSound = findViewById(R.id.btn_create_watch_sound);
        btnCtrlSnooze = findViewById(R.id.btn_ctrl_snooze);
        btnCtrlDismissNotif = findViewById(R.id.btn_ctrl_dismiss_notif);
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
                } else if (currentScreen == SCREEN_NAPS
                        && (isTouchInsideView(hwNapCustomMin, e1) || isTouchInsideView(sliderNapWnVolume, e1))) {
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
            clearArmedNap();
            currentScreen = backStack.pop();
            renderCurrentScreen();
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
            return true;
        }
        if (currentScreen != SCREEN_HOME) {
            clearArmedNap();
            currentScreen = SCREEN_HOME;
            renderCurrentScreen();
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
            return true;
        }
        return false;
    }

    private void navigateTo(int targetScreen) {
        if (currentScreen != targetScreen) {
            clearArmedNap();
            backStack.push(currentScreen);
        }
        currentScreen = targetScreen;
        renderCurrentScreen();
        mainScroll.post(() -> mainScroll.scrollTo(0, 0));
    }

    private void setupListeners() {
        btnAlarmPerms.setOnClickListener(v -> requestMissingWatchAlarmPermission());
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

        btnHomeDismissNotif.setOnClickListener(v -> handleWatchDismissNotifClick());
        btnHomeWnToggle.setOnClickListener(v -> toggleWhiteNoisePlayback());
        findViewById(R.id.btn_home_wn_stop).setOnClickListener(v -> stopWhiteNoisePlayback());
        findViewById(R.id.btn_home_wn_stop_all).setOnClickListener(v -> triggerStopNoiseAndAlarm());
        btnWnPlayPause.setOnClickListener(v -> toggleWhiteNoisePlayback());
        findViewById(R.id.btn_wn_stop).setOnClickListener(v -> stopWhiteNoisePlayback());

        setupVolumeSlider(sliderWnVolume, tvWnVolume);
        setupVolumeSlider(sliderHomeWnVolume, tvHomeWnVolume);
        setupVolumeSlider(sliderNapWnVolume, tvNapWnVolume);

        findViewById(R.id.btn_wn_timer_15).setOnClickListener(v -> setWhiteNoiseTimer(15));
        findViewById(R.id.btn_wn_timer_30).setOnClickListener(v -> setWhiteNoiseTimer(30));
        findViewById(R.id.btn_wn_timer_45).setOnClickListener(v -> setWhiteNoiseTimer(45));
        findViewById(R.id.btn_wn_timer_60).setOnClickListener(v -> setWhiteNoiseTimer(60));
        findViewById(R.id.btn_wn_timer_off).setOnClickListener(v -> cancelWhiteNoiseTimer());
        btnWnTimerNextAlarm.setOnClickListener(v -> triggerNextAlarmTimer());
        btnWnStopOnDismiss.setOnClickListener(v -> toggleStopOnDismiss());

        btnNapAutoWhiteNoise.setOnClickListener(v -> toggleAutoWhiteNoiseOnNap());
        bindTargetSelector(btnNapTargetWatch, btnNapTargetBoth, btnNapTargetPhone);

        hwNapCustomMin.setRange(1, 180);
        hwNapCustomMin.setValue(customNapMinutes);
        hwNapCustomMin.setOnValueChangedListener(val -> {
            clearArmedNap();
            customNapMinutes = val;
            WatchHapticHelper.pulseTap(this);
            updateCustomNapButtonText();
        });
        btnNapCustomStart.setOnClickListener(v -> handleTwoTapNapClick("custom", customNapMinutes));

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

        bindTargetSelector(btnCreateTargetWatch, btnCreateTargetBoth, btnCreateTargetPhone);

        btnCreateVibrate.setOnClickListener(v -> {
            WatchHapticHelper.pulseTap(this);
            createVibrate = !createVibrate;
            renderCreateScreen();
        });

        btnCreateWatchSound.setOnClickListener(v -> {
            WatchHapticHelper.pulseTap(this);
            createWatchSound = !createWatchSound;
            renderCreateScreen();
        });

        findViewById(R.id.btn_create_save).setOnClickListener(v -> {
            WatchHapticHelper.pulseConfirm(this);
            int targetMode = prefs.getAlarmTargetMode();
            boolean onWatch = targetMode != WearProtocol.TARGET_PHONE_ONLY;
            boolean onPhone = targetMode != WearProtocol.TARGET_WATCH_ONLY;
            if (onWatch) {
                ensureNotificationPermissionIfNeeded();
                WatchAlarmScheduler.createAndSchedule(
                        this, createHour, createMinute, createDaysMask,
                        createVibrate, createWatchSound, onPhone, createLabel);
                WatchWearListenerService.notifyStateRefreshed(this);
            }
            if (onPhone) {
                WatchDataClient.createAlarm(
                        this, createHour, createMinute, createLabel, createDaysMask, createVibrate);
            }
            String timeStr = String.format(Locale.US, "%02d:%02d", createHour, createMinute);
            int toastRes = onWatch && onPhone
                    ? R.string.wear_toast_alarm_created_both
                    : (onWatch ? R.string.wear_toast_alarm_created_watch : R.string.wear_toast_alarm_created);
            Toast.makeText(this, getString(toastRes, timeStr), Toast.LENGTH_SHORT).show();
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
        btnCtrlDismissNotif.setOnClickListener(v -> handleWatchDismissNotifClick());
        findViewById(R.id.btn_ctrl_stop_noise_alarm).setOnClickListener(v -> triggerStopNoiseAndAlarm());
    }

    private void handleWatchDismissNotifClick() {
        if (!state.notificationAccessGranted) {
            WatchHapticHelper.pulseTap(this);
            Toast.makeText(this, R.string.wear_toast_notif_access_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        List<WearProtocol.SleepDismissNotifDto> notifs = getActiveDismissNotifs();
        if (notifs.isEmpty()) {
            WatchHapticHelper.pulseTap(this);
            Toast.makeText(this, R.string.wear_toast_no_dismiss_notif, Toast.LENGTH_SHORT).show();
            return;
        }
        if (notifs.size() == 1) {
            triggerDismissSpecificNotif(notifs.get(0));
            return;
        }
        WatchHapticHelper.pulseTap(this);
        String[] labels = new String[notifs.size()];
        for (int i = 0; i < notifs.size(); i++) {
            WearProtocol.SleepDismissNotifDto n = notifs.get(i);
            labels[i] = !TextUtils.isEmpty(n.summary)
                    ? n.summary
                    : (!TextUtils.isEmpty(n.timeHHmm) ? n.timeHHmm : getString(R.string.wear_btn_dismiss));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.wear_dialog_pick_dismiss_title)
                .setItems(labels, (d, which) -> {
                    if (which >= 0 && which < notifs.size()) {
                        triggerDismissSpecificNotif(notifs.get(which));
                    }
                })
                .setNegativeButton(R.string.wear_cancel, null)
                .show();
    }

    private void triggerDismissSpecificNotif(WearProtocol.SleepDismissNotifDto notif) {
        WatchHapticHelper.pulseConfirm(this);
        WatchDataClient.dismissSleepNotification(
                this,
                notif != null ? notif.key : "",
                notif != null ? notif.timeHHmm : ""
        );
        Toast.makeText(this, R.string.wear_toast_notif_dismissed, Toast.LENGTH_SHORT).show();
    }

    private void triggerStopNoiseAndAlarm() {
        WatchHapticHelper.pulseConfirm(this);
        if (WatchAlarmService.isRinging()) {
            startService(new Intent(this, WatchAlarmService.class).setAction(WatchAlarmService.ACTION_DISMISS));
        }
        state.whiteNoisePlaying = false;
        state.whiteNoiseHasActiveTracks = false;
        state.whiteNoiseActivePresetId = "";
        state.whiteNoiseTimerActive = false;
        state.whiteNoiseTimerRemainingMs = 0L;
        prefs.saveState(state);
        WatchDataClient.stopNoiseAndAlarm(this);
        Toast.makeText(this, R.string.wear_toast_stop_noise_and_alarm, Toast.LENGTH_SHORT).show();
        renderCurrentScreen();
    }

    private List<WearProtocol.SleepDismissNotifDto> getActiveDismissNotifs() {
        if (state.sleepDismissNotifs != null && !state.sleepDismissNotifs.isEmpty()) {
            return state.sleepDismissNotifs;
        }
        List<WearProtocol.SleepDismissNotifDto> fallback = new ArrayList<>();
        if (state.sleepDismissNotifAvailable) {
            WearProtocol.SleepDismissNotifDto dto = new WearProtocol.SleepDismissNotifDto();
            dto.summary = state.sleepDismissNotifText != null ? state.sleepDismissNotifText : "";
            dto.timeHHmm = WearProtocol.extractTimeHHmm(dto.summary);
            fallback.add(dto);
        }
        return fallback;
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

    private List<WearProtocol.WatchAlarmDto> getSortedWatchAlarms() {
        List<WearProtocol.WatchAlarmDto> alarms = prefs.getWatchAlarms();
        final long nowMs = System.currentTimeMillis();
        alarms.sort(Comparator
                .comparing((WearProtocol.WatchAlarmDto a) -> !a.enabled)
                .thenComparingLong(a -> WearProtocol.computeNextAlarmMillis(
                        a.hour, a.minutes, a.daysOfWeek, nowMs))
                .thenComparingLong(a -> a.id));
        return alarms;
    }

    private String resolveWatchAlarmLabel(WearProtocol.WatchAlarmDto alarm) {
        return !TextUtils.isEmpty(alarm.label)
                ? alarm.label
                : getString(R.string.default_watch_alarm_label);
    }

    private void renderHomeScreen() {
        List<WearProtocol.AlarmDto> phoneAlarms = getSortedAlarms();
        List<WearProtocol.WatchAlarmDto> watchAlarms = getSortedWatchAlarms();
        final long nowMs = System.currentTimeMillis();

        int enabledCount = 0;
        long bestTriggerMs = Long.MAX_VALUE;
        String bestTime = null;
        String bestLabel = null;

        for (WearProtocol.AlarmDto a : phoneAlarms) {
            if (!a.enabled) continue;
            enabledCount++;
            long triggerMs = WearProtocol.computeNextAlarmMillis(a.hour, a.minutes, a.daysOfWeek, nowMs);
            if (triggerMs < bestTriggerMs) {
                bestTriggerMs = triggerMs;
                bestTime = String.format(Locale.US, "%02d:%02d", a.hour, a.minutes);
                bestLabel = resolveDisplayLabel(a);
            }
        }
        for (WearProtocol.WatchAlarmDto w : watchAlarms) {
            if (!w.enabled) continue;
            enabledCount++;
            long triggerMs = WearProtocol.computeNextAlarmMillis(w.hour, w.minutes, w.daysOfWeek, nowMs);
            if (triggerMs < bestTriggerMs) {
                bestTriggerMs = triggerMs;
                bestTime = String.format(Locale.US, "%02d:%02d", w.hour, w.minutes);
                bestLabel = resolveWatchAlarmLabel(w);
            }
        }

        if (bestTime != null) {
            tvNextAlarm.setText(getString(R.string.wear_next_alarm_fmt, bestTime, bestLabel));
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

        List<WearProtocol.SleepDismissNotifDto> activeNotifs = getActiveDismissNotifs();
        if (!activeNotifs.isEmpty()) {
            btnHomeDismissNotif.setVisibility(View.VISIBLE);
            btnHomeDismissNotif.setText(activeNotifs.size() > 1
                    ? getString(R.string.wear_btn_dismiss_notif_multi_fmt, activeNotifs.size())
                    : getString(R.string.wear_btn_dismiss_notif_fmt, activeNotifs.get(0).summary));
        } else {
            btnHomeDismissNotif.setVisibility(View.GONE);
        }

        int totalCount = phoneAlarms.size() + watchAlarms.size();
        btnAlarmPerms.setVisibility(hasMissingWatchAlarmPermission() ? View.VISIBLE : View.GONE);
        btnOpenAlarms.setText(getString(R.string.wear_btn_alarms_count, enabledCount, totalCount));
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
            syncVolumeControl(sliderHomeWnVolume, tvHomeWnVolume);
        }
    }

    private void renderAlarmsScreen() {
        llAlarmsList.removeAllViews();
        List<WearProtocol.WatchAlarmDto> watchAlarms = getSortedWatchAlarms();
        List<WearProtocol.AlarmDto> phoneAlarms = getSortedAlarms();

        if (watchAlarms.isEmpty() && phoneAlarms.isEmpty()) {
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

        if (!watchAlarms.isEmpty()) {
            addAlarmsSectionHeader(R.string.wear_section_watch_alarms);
            for (WearProtocol.WatchAlarmDto wAlarm : watchAlarms) {
                addWatchAlarmCard(wAlarm);
            }
        }

        if (!phoneAlarms.isEmpty()) {
            if (!watchAlarms.isEmpty()) {
                addAlarmsSectionHeader(R.string.wear_section_phone_alarms);
            }
            List<WearProtocol.SleepDismissNotifDto> activeNotifs = getActiveDismissNotifs();
            for (int i = 0; i < phoneAlarms.size(); i++) {
                addPhoneAlarmCard(phoneAlarms.get(i), i, phoneAlarms, activeNotifs);
            }
        }
    }

    private void addAlarmsSectionHeader(int stringResId) {
        TextView header = new TextView(this);
        header.setText(stringResId);
        header.setTextColor(ContextCompat.getColor(this, R.color.wear_teal));
        header.setTextSize(11f);
        header.setTypeface(null, android.graphics.Typeface.BOLD);
        header.setPadding(dp(4), dp(4), dp(4), dp(6));
        llAlarmsList.addView(header);
    }

    private void addWatchAlarmCard(WearProtocol.WatchAlarmDto alarm) {
        LinearLayout card = buildBaseAlarmCard();
        String timeText = String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minutes);
        String sourceTag = getString(alarm.linkedToPhone
                ? R.string.wear_badge_watch_linked
                : R.string.wear_badge_watch_only);
        String meta = formatDaysCompact(alarm.daysOfWeek) + " · " + sourceTag;
        LinearLayout left = buildAlarmCardLeft(timeText, resolveWatchAlarmLabel(alarm), meta, alarm.enabled);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);

        TextView tvBadge = buildStateBadge(alarm.enabled);
        TextView tvDelete = buildAlarmDangerChip(R.string.wear_btn_delete);
        tvDelete.setOnClickListener(v -> {
            WatchHapticHelper.pulseTap(this);
            WatchAlarmScheduler.deleteAlarm(this, alarm.id);
            WatchWearListenerService.notifyStateRefreshed(this);
            renderAlarmsScreen();
        });

        right.addView(tvBadge);
        right.addView(tvDelete);
        card.addView(left);
        card.addView(right);

        card.setOnClickListener(v -> {
            WatchHapticHelper.pulseConfirm(this);
            boolean target = !alarm.enabled;
            if (target) {
                ensureNotificationPermissionIfNeeded();
            }
            WatchAlarmScheduler.setEnabled(this, alarm.id, target);
            WatchWearListenerService.notifyStateRefreshed(this);
            renderAlarmsScreen();
        });

        llAlarmsList.addView(card);
    }

    private void addPhoneAlarmCard(
            WearProtocol.AlarmDto alarm,
            int position,
            List<WearProtocol.AlarmDto> phoneAlarms,
            List<WearProtocol.SleepDismissNotifDto> activeNotifs) {
        LinearLayout card = buildBaseAlarmCard();
        String timeText = String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minutes);
        String daysMeta = formatDaysCompact(alarm.daysOfWeek);
        if (alarm.smartPeriodMinutes > 0) {
            daysMeta = daysMeta + " · " + getString(R.string.wear_smart_period_fmt, alarm.smartPeriodMinutes);
        }
        LinearLayout left = buildAlarmCardLeft(timeText, resolveDisplayLabel(alarm), daysMeta, alarm.enabled);
        TextView tvBadge = buildStateBadge(alarm.enabled);

        WearProtocol.SleepDismissNotifDto matchedNotif =
                findMatchingDismissNotif(alarm, position, phoneAlarms, activeNotifs);
        if (matchedNotif != null) {
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.END);
            TextView tvDismiss = buildAlarmDangerChip(R.string.wear_btn_dismiss);
            tvDismiss.setOnClickListener(v -> triggerDismissSpecificNotif(matchedNotif));
            right.addView(tvBadge);
            right.addView(tvDismiss);
            card.addView(left);
            card.addView(right);
        } else {
            card.addView(left);
            card.addView(tvBadge);
        }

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

    private WearProtocol.SleepDismissNotifDto findMatchingDismissNotif(
            WearProtocol.AlarmDto alarm,
            int position,
            List<WearProtocol.AlarmDto> phoneAlarms,
            List<WearProtocol.SleepDismissNotifDto> activeNotifs) {
        if (!alarm.enabled || activeNotifs == null || activeNotifs.isEmpty()) {
            return null;
        }
        String timeStr = String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minutes);
        boolean anyHasTime = false;
        for (WearProtocol.SleepDismissNotifDto n : activeNotifs) {
            if (!TextUtils.isEmpty(n.timeHHmm)) {
                anyHasTime = true;
                if (n.timeHHmm.equals(timeStr)) {
                    return n;
                }
            }
        }
        if (!anyHasTime) {
            for (int i = 0; i < phoneAlarms.size(); i++) {
                if (phoneAlarms.get(i).enabled) {
                    return i == position ? activeNotifs.get(0) : null;
                }
            }
        }
        return null;
    }

    private TextView buildAlarmDangerChip(int textResId) {
        TextView chip = new TextView(this);
        chip.setText(textResId);
        chip.setTextColor(ContextCompat.getColor(this, R.color.wear_text));
        chip.setBackgroundResource(R.drawable.bg_wear_chip);
        chip.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_red));
        chip.setTextSize(10f);
        chip.setTypeface(null, android.graphics.Typeface.BOLD);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(8), dp(4), dp(8), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(6);
        chip.setLayoutParams(lp);
        return chip;
    }

    private LinearLayout buildBaseAlarmCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.bg_wear_card);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        return card;
    }

    private LinearLayout buildAlarmCardLeft(String timeText, String labelText, String metaText, boolean enabled) {
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ));

        TextView tvTime = new TextView(this);
        tvTime.setText(timeText);
        tvTime.setTextColor(ContextCompat.getColor(this,
                enabled ? R.color.wear_text : R.color.wear_text_muted));
        tvTime.setTextSize(18f);
        tvTime.setTypeface(null, android.graphics.Typeface.BOLD);

        TextView tvLbl = new TextView(this);
        tvLbl.setText(labelText);
        tvLbl.setTextColor(ContextCompat.getColor(this,
                enabled ? R.color.wear_teal : R.color.wear_text_muted));
        tvLbl.setTextSize(12f);

        TextView tvDays = new TextView(this);
        tvDays.setText(metaText);
        tvDays.setTextColor(ContextCompat.getColor(this, R.color.wear_text_muted));
        tvDays.setTextSize(11f);

        left.addView(tvTime);
        left.addView(tvLbl);
        left.addView(tvDays);
        return left;
    }

    private TextView buildStateBadge(boolean enabled) {
        TextView tvBadge = new TextView(this);
        tvBadge.setText(enabled ? R.string.wear_state_on : R.string.wear_state_off);
        tvBadge.setTextColor(ContextCompat.getColor(this,
                enabled ? R.color.wear_bg : R.color.wear_text_muted));
        tvBadge.setBackgroundResource(R.drawable.bg_wear_chip);
        tvBadge.setBackgroundTintList(ContextCompat.getColorStateList(this,
                enabled ? R.color.wear_teal : R.color.wear_chip_off));
        tvBadge.setTextSize(11f);
        tvBadge.setTypeface(null, android.graphics.Typeface.BOLD);
        tvBadge.setGravity(Gravity.CENTER);
        tvBadge.setPadding(dp(12), dp(6), dp(12), dp(6));
        return tvBadge;
    }

    private void renderNapsScreen() {
        btnNapAutoWhiteNoise.setVisibility(state.whiteNoiseInstalled ? View.VISIBLE : View.GONE);
        layoutNapWnVolume.setVisibility(state.whiteNoiseInstalled ? View.VISIBLE : View.GONE);
        if (state.whiteNoiseInstalled) {
            btnNapAutoWhiteNoise.setText(state.autoWhiteNoiseOnNap
                    ? R.string.wear_nap_auto_wn_on
                    : R.string.wear_nap_auto_wn_off);
            btnNapAutoWhiteNoise.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    state.autoWhiteNoiseOnNap ? R.color.wear_teal : R.color.wear_chip_off));
            btnNapAutoWhiteNoise.setTextColor(ContextCompat.getColor(this,
                    state.autoWhiteNoiseOnNap ? R.color.wear_bg : R.color.wear_text));
            syncVolumeControl(sliderNapWnVolume, tvNapWnVolume);
        }
        renderTargetSelector(btnNapTargetWatch, btnNapTargetBoth, btnNapTargetPhone, prefs.getAlarmTargetMode());

        llNapsList.removeAllViews();
        List<Integer> presets = state.napPresets;
        for (Integer mins : presets) {
            final String key = "preset_" + mins;
            boolean armed = isNapKeyArmed(key);
            String wakeStr = formatClockAfterMinutes(mins);

            AppCompatButton btn = new AppCompatButton(this);
            if (armed) {
                btn.setText(buildInlineNapConfirmText(mins, wakeStr));
                btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_green));
            } else {
                btn.setText(getString(R.string.wear_nap_btn_fmt, mins, wakeStr));
                btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_primary));
            }
            btn.setTextColor(ContextCompat.getColor(this, R.color.wear_text));
            btn.setBackgroundResource(R.drawable.bg_wear_pill);
            btn.setStateListAnimator(null);
            btn.setAllCaps(false);
            btn.setTextSize(13f);
            btn.setTypeface(null, android.graphics.Typeface.BOLD);
            btn.setMaxLines(1);
            btn.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(46)
            );
            lp.bottomMargin = dp(8);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> handleTwoTapNapClick(key, mins));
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
        renderNapsScreen();
    }

    private boolean isNapKeyArmed(String key) {
        return armedNapKey != null
                && armedNapKey.equals(key)
                && System.currentTimeMillis() < armedNapExpiresAtMs;
    }

    private void clearArmedNap() {
        mainHandler.removeCallbacks(clearArmedNapRunnable);
        armedNapKey = null;
        armedNapExpiresAtMs = 0L;
    }

    private void handleTwoTapNapClick(String key, int mins) {
        if (isNapKeyArmed(key)) {
            clearArmedNap();
            triggerQuickNap(mins);
            renderNapsScreen();
            return;
        }
        WatchHapticHelper.pulseTap(this);
        mainHandler.removeCallbacks(clearArmedNapRunnable);
        armedNapKey = key;
        armedNapExpiresAtMs = System.currentTimeMillis() + CONFIRM_WINDOW_MS;
        mainHandler.postDelayed(clearArmedNapRunnable, CONFIRM_WINDOW_MS);
        renderNapsScreen();
    }

    private String buildInlineNapConfirmText(int mins, String wakeStr) {
        boolean withWn = state.whiteNoiseInstalled && state.autoWhiteNoiseOnNap;
        return withWn
                ? getString(R.string.wear_nap_confirm_inline_wn_fmt, mins)
                : getString(R.string.wear_nap_confirm_inline_fmt, mins, wakeStr);
    }

    private static String formatClockAfterMinutes(int mins) {
        Calendar target = Calendar.getInstance();
        target.add(Calendar.MINUTE, mins);
        return String.format(Locale.US, "%02d:%02d",
                target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE));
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

        int targetMode = prefs.getAlarmTargetMode();
        boolean onWatch = targetMode != WearProtocol.TARGET_PHONE_ONLY;
        boolean onPhone = targetMode != WearProtocol.TARGET_WATCH_ONLY;
        if (onWatch) {
            ensureNotificationPermissionIfNeeded();
            WatchAlarmScheduler.createNapAndSchedule(this, mins, label, true, true, onPhone);
            WatchWearListenerService.notifyStateRefreshed(this);
        }
        if (onPhone) {
            WatchDataClient.createNap(this, mins, label, withWn);
        } else if (withWn) {
            WatchDataClient.sendWhiteNoiseSimple(this, WearProtocol.WN_ACTION_START_FOR_NAP);
        }

        int toastRes;
        if (onWatch && !onPhone) {
            toastRes = withWn ? R.string.wear_toast_nap_created_watch_wn : R.string.wear_toast_nap_created_watch;
        } else {
            toastRes = withWn ? R.string.wear_toast_nap_created_with_wn : R.string.wear_toast_nap_created;
        }
        Toast.makeText(this, getString(toastRes, mins, wakeStr), Toast.LENGTH_SHORT).show();
    }

    private void updateCustomNapButtonText() {
        String wakeStr = formatClockAfterMinutes(customNapMinutes);
        if (isNapKeyArmed("custom")) {
            btnNapCustomStart.setText(buildInlineNapConfirmText(customNapMinutes, wakeStr));
            btnNapCustomStart.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_green));
            btnNapCustomStart.setTextColor(ContextCompat.getColor(this, R.color.wear_text));
        } else {
            btnNapCustomStart.setText(getString(R.string.wear_nap_btn_fmt, customNapMinutes, wakeStr));
            btnNapCustomStart.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_teal));
            btnNapCustomStart.setTextColor(ContextCompat.getColor(this, R.color.wear_bg));
        }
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

        int targetMode = prefs.getAlarmTargetMode();
        renderTargetSelector(btnCreateTargetWatch, btnCreateTargetBoth, btnCreateTargetPhone, targetMode);

        btnCreateVibrate.setText(createVibrate
                ? R.string.wear_vibrate_on
                : R.string.wear_vibrate_off);
        btnCreateVibrate.setBackgroundTintList(ContextCompat.getColorStateList(this,
                createVibrate ? R.color.wear_card_active : R.color.wear_chip_off));

        boolean showWatchSound = targetMode != WearProtocol.TARGET_PHONE_ONLY;
        btnCreateWatchSound.setVisibility(showWatchSound ? View.VISIBLE : View.GONE);
        btnCreateWatchSound.setText(createWatchSound
                ? R.string.wear_sound_on
                : R.string.wear_sound_off);
        btnCreateWatchSound.setBackgroundTintList(ContextCompat.getColorStateList(this,
                createWatchSound ? R.color.wear_card_active : R.color.wear_chip_off));
    }

    private void bindTargetSelector(Button btnWatch, Button btnBoth, Button btnPhone) {
        btnWatch.setOnClickListener(v -> selectAlarmTargetMode(WearProtocol.TARGET_WATCH_ONLY));
        btnBoth.setOnClickListener(v -> selectAlarmTargetMode(WearProtocol.TARGET_WATCH_AND_PHONE));
        btnPhone.setOnClickListener(v -> selectAlarmTargetMode(WearProtocol.TARGET_PHONE_ONLY));
    }

    private void selectAlarmTargetMode(int mode) {
        WatchHapticHelper.pulseTap(this);
        prefs.setAlarmTargetMode(mode);
        WatchWearListenerService.notifyStateRefreshed(this);
        renderCurrentScreen();
    }

    private void renderTargetSelector(Button btnWatch, Button btnBoth, Button btnPhone, int activeMode) {
        styleTargetChip(btnWatch, activeMode == WearProtocol.TARGET_WATCH_ONLY);
        styleTargetChip(btnBoth, activeMode == WearProtocol.TARGET_WATCH_AND_PHONE);
        styleTargetChip(btnPhone, activeMode == WearProtocol.TARGET_PHONE_ONLY);
    }

    private void styleTargetChip(Button btn, boolean active) {
        btn.setBackgroundTintList(ContextCompat.getColorStateList(this,
                active ? R.color.wear_teal : R.color.wear_chip_off));
        btn.setTextColor(ContextCompat.getColor(this,
                active ? R.color.wear_bg : R.color.wear_text));
    }

    private void ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 501);
        }
    }

    private boolean hasMissingWatchAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && !nm.canUseFullScreenIntent()) {
                return true;
            }
        }
        return false;
    }

    private void requestMissingWatchAlarmPermission() {
        WatchHapticHelper.pulseTap(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 501);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && !nm.canUseFullScreenIntent()) {
                Intent fsiIntent = new Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:" + getPackageName())
                );
                if (fsiIntent.resolveActivity(getPackageManager()) != null) {
                    startActivity(fsiIntent);
                    return;
                }
            }
        }
        Intent details = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())
        );
        startActivity(details);
    }

    private void renderControlsScreen() {
        int snooze = state.defaultSnoozeMinutes > 0 ? state.defaultSnoozeMinutes : 10;
        btnCtrlSnooze.setText(getString(R.string.wear_ctrl_snooze_fmt, snooze));

        List<WearProtocol.SleepDismissNotifDto> activeNotifs = getActiveDismissNotifs();
        if (!activeNotifs.isEmpty()) {
            btnCtrlDismissNotif.setText(activeNotifs.size() > 1
                    ? getString(R.string.wear_btn_dismiss_notif_multi_fmt, activeNotifs.size())
                    : getString(R.string.wear_btn_dismiss_notif_fmt, activeNotifs.get(0).summary));
            btnCtrlDismissNotif.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_red));
            btnCtrlDismissNotif.setTextColor(ContextCompat.getColor(this, R.color.wear_text));
        } else {
            btnCtrlDismissNotif.setText(R.string.wear_ctrl_dismiss_notif);
            btnCtrlDismissNotif.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.wear_card_active));
            btnCtrlDismissNotif.setTextColor(ContextCompat.getColor(
                    this, state.notificationAccessGranted ? R.color.wear_text_muted : R.color.wear_amber));
        }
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
        long nowMs = System.currentTimeMillis();
        long phoneNextMs = resolveNextPhoneAlarmMillis(nowMs);
        long watchNextMs = resolveNextWatchAlarmMillis(nowMs);
        long nextMs;
        boolean watchIsSoonest = false;
        if (watchNextMs > nowMs && (phoneNextMs <= nowMs || watchNextMs < phoneNextMs)) {
            nextMs = watchNextMs;
            watchIsSoonest = true;
        } else {
            nextMs = phoneNextMs;
        }
        if (nextMs <= nowMs) {
            WatchHapticHelper.pulseTap(this);
            Toast.makeText(this, R.string.wear_wn_timer_no_alarm, Toast.LENGTH_SHORT).show();
            return;
        }
        int mins = (int) Math.max(1, Math.min(720, Math.round((nextMs - nowMs) / 60_000.0)));
        WatchHapticHelper.pulseConfirm(this);
        state.whiteNoiseTimerActive = true;
        state.whiteNoiseTimerRemainingMs = mins * 60_000L;
        prefs.saveState(state);
        if (watchIsSoonest) {
            WatchDataClient.setWhiteNoiseTimer(this, mins);
        } else {
            WatchDataClient.setWhiteNoiseTimerFromNextAlarm(this);
        }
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
        long phoneNextMs = resolveNextPhoneAlarmMillis(nowMs);
        long watchNextMs = resolveNextWatchAlarmMillis(nowMs);
        if (watchNextMs > nowMs && (phoneNextMs <= nowMs || watchNextMs < phoneNextMs)) {
            return watchNextMs;
        }
        return phoneNextMs;
    }

    private long resolveNextPhoneAlarmMillis(long nowMs) {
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

    private long resolveNextWatchAlarmMillis(long nowMs) {
        WearProtocol.WatchAlarmDto w = WatchAlarmScheduler.findNextEnabledWatchAlarm(this, nowMs);
        if (w == null) return 0L;
        return WearProtocol.computeNextAlarmMillis(w.hour, w.minutes, w.daysOfWeek, nowMs);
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

        syncVolumeControl(sliderWnVolume, tvWnVolume);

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

    private void setupVolumeSlider(HorizontalSliderView slider, TextView label) {
        slider.setRange(0, 100);
        slider.setOnSliderChangeListener(new HorizontalSliderView.OnSliderChangeListener() {
            @Override
            public void onChanging(int value) {
                label.setText(getString(R.string.wear_wn_volume_label_fmt, value));
            }

            @Override
            public void onCommit(int value) {
                WatchHapticHelper.pulseTap(WearMainActivity.this);
                state.whiteNoiseMasterVolume = value;
                prefs.saveState(state);
                label.setText(getString(R.string.wear_wn_volume_label_fmt, value));
                WatchDataClient.setWhiteNoiseVolume(WearMainActivity.this, value);
            }
        });
    }

    private void syncVolumeControl(HorizontalSliderView slider, TextView label) {
        label.setText(getString(R.string.wear_wn_volume_label_fmt, state.whiteNoiseMasterVolume));
        if (!slider.isDragging()) {
            slider.setValue(state.whiteNoiseMasterVolume);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
