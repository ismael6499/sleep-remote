package com.nitsutech.sleepremote.ui;

import android.annotation.SuppressLint;
import android.app.TimePickerDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.nitsutech.sleepremote.R;
import com.nitsutech.sleepremote.SleepRemoteApp;
import com.nitsutech.sleepremote.data.PrefsManager;
import com.nitsutech.sleepremote.sleep.SleepAlarmRepository;
import com.nitsutech.sleepremote.sleep.SleepCommandController;
import com.nitsutech.sleepremote.sleep.SleepConstants;
import com.nitsutech.sleepremote.sleep.SleepNotificationListenerService;
import com.nitsutech.sleepremote.wear.WearDataLayerManager;
import com.nitsutech.sleepremote.wear.WearProtocol;
import com.nitsutech.sleepremote.whitenoise.WhiteNoiseController;

import java.util.ArrayDeque;
import java.util.Calendar;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Watch-inspired mobile dashboard for controlling Sleep as Android & White Noise,
 * with a dedicated Watch Settings section and full navigation back-stack.
 */
public class MainActivity extends AppCompatActivity {

    private static final int SCREEN_HOME = 0;
    private static final int SCREEN_ALARMS = 1;
    private static final int SCREEN_TIMERS = 2;
    private static final int SCREEN_WHITE_NOISE = 3;
    private static final int SCREEN_CREATE_ALARM = 4;
    private static final int SCREEN_SETTINGS = 5;

    private static final int HOME_QUICK_TIMERS_LIMIT = 4;
    private static final long CONFIRM_WINDOW_MS = 3000L;

    private PrefsManager prefs;
    private AlarmsAdapter alarmsAdapter;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private String armedTimerKey = null;
    private long armedTimerExpiresAtMs = 0L;
    private final Runnable clearArmedTimerRunnable = () -> {
        armedTimerKey = null;
        armedTimerExpiresAtMs = 0L;
        renderUi();
    };

    private final Deque<Integer> backStack = new ArrayDeque<>();
    private int currentScreen = SCREEN_HOME;

    // Header & Navigation
    private ImageButton btnHeaderBack;
    private TextView tvHeaderTitle;
    private TextView tvHeaderStatus;
    private AppCompatButton btnOpenSettings;
    private ScrollView mainScroll;
    private LinearLayout layoutBottomNav;
    private LinearLayout navTabHome;
    private LinearLayout navTabAlarms;
    private LinearLayout navTabTimers;
    private LinearLayout navTabNoise;
    private ImageView ivNavHome;
    private ImageView ivNavAlarms;
    private ImageView ivNavTimers;
    private ImageView ivNavNoise;
    private TextView tvNavHome;
    private TextView tvNavAlarms;
    private TextView tvNavTimers;
    private TextView tvNavNoise;

    // Screen containers
    private LinearLayout screenHome;
    private LinearLayout screenAlarms;
    private LinearLayout screenTimers;
    private LinearLayout screenWhiteNoise;
    private LinearLayout screenCreateAlarm;
    private LinearLayout screenSettings;

    // Home views
    private LinearLayout cardHomePermWarning;
    private TextView tvHomeNextAlarm;
    private TextView tvHomeNextAlarmMeta;
    private AppCompatButton btnHomeAlarms;
    private AppCompatButton btnHomeDismissNotif;
    private LinearLayout cardHomeWn;
    private TextView tvHomeWnStatus;
    private TextView tvHomeWnTimer;
    private AppCompatButton btnHomeWnToggle;
    private TextView tvHomeWnVolume;
    private SeekBar seekHomeWnVolume;
    private LinearLayout llHomeQuickTimers;
    private AppCompatButton btnHomeSnooze;
    private AppCompatButton btnHomeDismissNotifCtrl;

    // Alarms tab views
    private TextView tvAlarmsDismissStatus;
    private AppCompatButton btnAlarmsDismissNotif;
    private TextView tvAlarmsEmpty;
    private AppCompatButton btnAlarmsGrantRead;
    private RecyclerView rvAlarms;

    // Timers tab views
    private LinearLayout cardTimersWn;
    private SwitchMaterial switchTimersAutoWn;
    private TextView tvTimersWnVolume;
    private SeekBar seekTimersWnVolume;
    private LinearLayout llTimersPresets;
    private TextView tvCustomTimerMinutes;
    private TextView tvCustomTimerRingAt;
    private SeekBar seekCustomTimer;
    private EditText etCustomTimerLabel;
    private AppCompatButton btnStartCustomTimer;
    private int customTimerMinutes = 25;

    // White Noise tab views
    private LinearLayout cardWnNotInstalled;
    private LinearLayout layoutWnContent;
    private TextView tvWnStatus;
    private TextView tvWnTimerStatus;
    private AppCompatButton btnWnPlayPause;
    private TextView tvWnVolume;
    private SeekBar seekWnVolume;
    private AppCompatButton btnWnTimer15;
    private AppCompatButton btnWnTimer30;
    private AppCompatButton btnWnTimer45;
    private AppCompatButton btnWnTimer60;
    private AppCompatButton btnWnTimer90;
    private AppCompatButton btnWnTimerNextAlarm;
    private SwitchMaterial switchWnStopOnDismiss;
    private LinearLayout llWnPresets;

    // Create Alarm screen views
    private TextView tvCreateHour;
    private TextView tvCreateMin;
    private TextView tvCreateRingPreview;
    private AppCompatButton btnDayMon;
    private AppCompatButton btnDayTue;
    private AppCompatButton btnDayWed;
    private AppCompatButton btnDayThu;
    private AppCompatButton btnDayFri;
    private AppCompatButton btnDaySat;
    private AppCompatButton btnDaySun;
    private TextView tvCreateLabelPreview;
    private SwitchMaterial switchCreateVibrate;
    private SwitchMaterial switchCreateStartWn;
    private SwitchMaterial switchCreateWnUntilAlarm;
    private AppCompatButton btnCreateSave;
    private int createHour = 8;
    private int createMinute = 0;
    private int createDaysMask = 0;
    private String createLabel = "";

    // Watch Settings views
    private TextView tvSleepStatus;
    private TextView tvWhiteNoiseStatus;
    private TextView tvReadPermStatus;
    private TextView tvOverlayPermStatus;
    private TextView tvNotifPermStatus;
    private TextView tvWatchStatus;
    private AppCompatButton btnGrantRead;
    private AppCompatButton btnGrantOverlay;
    private AppCompatButton btnGrantNotifAccess;
    private AppCompatButton btnSnooze5;
    private AppCompatButton btnSnooze10;
    private AppCompatButton btnSnooze15;
    private EditText etNewPreset;
    private ChipGroup cgNapPresets;
    private TextView tvSleepExtraValue;

    private boolean updatingAutoWnSwitch;
    private boolean updatingStopOnDismissSwitch;
    private boolean updatingVolumeSeek;
    private boolean updatingTimerSeek;

    private final ActivityResultLauncher<String> readPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted && getApplication() instanceof SleepRemoteApp app) {
                    app.tryRegisterAlarmObserver();
                }
                refreshAndSync();
            });

    private final ActivityResultLauncher<Intent> overlaySettingsLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> refreshAndSync());

    private final ActivityResultLauncher<Intent> notifAccessSettingsLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                SleepNotificationListenerService.ensureRebindIfGranted(this);
                refreshAndSync();
            });

    private final BroadcastReceiver stateUpdatedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            renderUi();
        }
    };

    private final BroadcastReceiver timeTickReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            renderUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new PrefsManager(this);
        initDefaultCreateTime();
        bindViews();
        setupNavigationBackStack();
        setupListeners();
        renderUi();
        WearDataLayerManager.syncStateAsync(this);
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter stateFilter = new IntentFilter(WearDataLayerManager.ACTION_LOCAL_STATE_UPDATED);
        IntentFilter tickFilter = new IntentFilter(Intent.ACTION_TIME_TICK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stateUpdatedReceiver, stateFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateUpdatedReceiver, stateFilter);
        }
        registerReceiver(timeTickReceiver, tickFilter);
        refreshAndSync();
    }

    @Override
    protected void onPause() {
        super.onPause();
        clearArmedTimer(false);
        try {
            unregisterReceiver(stateUpdatedReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        try {
            unregisterReceiver(timeTickReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void initDefaultCreateTime() {
        Calendar now = Calendar.getInstance();
        now.add(Calendar.HOUR_OF_DAY, 1);
        createHour = now.get(Calendar.HOUR_OF_DAY);
        createMinute = (now.get(Calendar.MINUTE) / 5) * 5;
        createLabel = getString(R.string.preset_label_sleep);
    }

    private void bindViews() {
        btnHeaderBack = findViewById(R.id.btn_header_back);
        tvHeaderTitle = findViewById(R.id.tv_header_title);
        tvHeaderStatus = findViewById(R.id.tv_header_status);
        btnOpenSettings = findViewById(R.id.btn_open_settings);
        mainScroll = findViewById(R.id.phone_main_scroll);
        layoutBottomNav = findViewById(R.id.layout_bottom_nav);
        navTabHome = findViewById(R.id.nav_tab_home);
        navTabAlarms = findViewById(R.id.nav_tab_alarms);
        navTabTimers = findViewById(R.id.nav_tab_timers);
        navTabNoise = findViewById(R.id.nav_tab_noise);
        ivNavHome = findViewById(R.id.iv_nav_home);
        ivNavAlarms = findViewById(R.id.iv_nav_alarms);
        ivNavTimers = findViewById(R.id.iv_nav_timers);
        ivNavNoise = findViewById(R.id.iv_nav_noise);
        tvNavHome = findViewById(R.id.tv_nav_home);
        tvNavAlarms = findViewById(R.id.tv_nav_alarms);
        tvNavTimers = findViewById(R.id.tv_nav_timers);
        tvNavNoise = findViewById(R.id.tv_nav_noise);

        screenHome = findViewById(R.id.screen_home);
        screenAlarms = findViewById(R.id.screen_alarms);
        screenTimers = findViewById(R.id.screen_timers);
        screenWhiteNoise = findViewById(R.id.screen_white_noise);
        screenCreateAlarm = findViewById(R.id.screen_create_alarm);
        screenSettings = findViewById(R.id.screen_settings);

        cardHomePermWarning = findViewById(R.id.card_home_perm_warning);
        tvHomeNextAlarm = findViewById(R.id.tv_home_next_alarm);
        tvHomeNextAlarmMeta = findViewById(R.id.tv_home_next_alarm_meta);
        btnHomeAlarms = findViewById(R.id.btn_home_alarms);
        btnHomeDismissNotif = findViewById(R.id.btn_home_dismiss_notif);
        cardHomeWn = findViewById(R.id.card_home_wn);
        tvHomeWnStatus = findViewById(R.id.tv_home_wn_status);
        tvHomeWnTimer = findViewById(R.id.tv_home_wn_timer);
        btnHomeWnToggle = findViewById(R.id.btn_home_wn_toggle);
        tvHomeWnVolume = findViewById(R.id.tv_home_wn_volume);
        seekHomeWnVolume = findViewById(R.id.seek_home_wn_volume);
        llHomeQuickTimers = findViewById(R.id.ll_home_quick_timers);
        btnHomeSnooze = findViewById(R.id.btn_home_snooze);
        btnHomeDismissNotifCtrl = findViewById(R.id.btn_home_dismiss_notif_ctrl);

        tvAlarmsDismissStatus = findViewById(R.id.tv_alarms_dismiss_status);
        btnAlarmsDismissNotif = findViewById(R.id.btn_alarms_dismiss_notif);
        tvAlarmsEmpty = findViewById(R.id.tv_alarms_empty);
        btnAlarmsGrantRead = findViewById(R.id.btn_alarms_grant_read);
        rvAlarms = findViewById(R.id.rv_alarms);

        alarmsAdapter = new AlarmsAdapter(new AlarmsAdapter.OnAlarmActionListener() {
            @Override
            public void onToggle(WearProtocol.AlarmDto alarm, boolean targetEnabled) {
                SleepCommandController.CommandResult res =
                        SleepCommandController.toggleAlarm(MainActivity.this, alarm.id, alarm.label, targetEnabled);
                Toast.makeText(MainActivity.this, res.detail, Toast.LENGTH_SHORT).show();
                WearDataLayerManager.syncStateDelayedAsync(MainActivity.this, 450);
            }

            @Override
            public void onEditAlias(WearProtocol.AlarmDto alarm) {
                showAlarmAliasDialog(alarm);
            }

            @Override
            public void onDismissNotification(
                    WearProtocol.AlarmDto alarm, WearProtocol.SleepDismissNotifDto notif) {
                dismissSpecificSleepNotif(notif);
            }
        });
        rvAlarms.setLayoutManager(new LinearLayoutManager(this));
        rvAlarms.setNestedScrollingEnabled(false);
        rvAlarms.setAdapter(alarmsAdapter);

        cardTimersWn = findViewById(R.id.card_timers_wn);
        switchTimersAutoWn = findViewById(R.id.switch_timers_auto_wn);
        tvTimersWnVolume = findViewById(R.id.tv_timers_wn_volume);
        seekTimersWnVolume = findViewById(R.id.seek_timers_wn_volume);
        llTimersPresets = findViewById(R.id.ll_timers_presets);
        tvCustomTimerMinutes = findViewById(R.id.tv_custom_timer_minutes);
        tvCustomTimerRingAt = findViewById(R.id.tv_custom_timer_ring_at);
        seekCustomTimer = findViewById(R.id.seek_custom_timer);
        etCustomTimerLabel = findViewById(R.id.et_custom_timer_label);
        btnStartCustomTimer = findViewById(R.id.btn_start_custom_timer);

        cardWnNotInstalled = findViewById(R.id.card_wn_not_installed);
        layoutWnContent = findViewById(R.id.layout_wn_content);
        tvWnStatus = findViewById(R.id.tv_wn_status);
        tvWnTimerStatus = findViewById(R.id.tv_wn_timer_status);
        btnWnPlayPause = findViewById(R.id.btn_wn_play_pause);
        tvWnVolume = findViewById(R.id.tv_wn_volume);
        seekWnVolume = findViewById(R.id.seek_wn_volume);
        btnWnTimer15 = findViewById(R.id.btn_wn_timer_15);
        btnWnTimer30 = findViewById(R.id.btn_wn_timer_30);
        btnWnTimer45 = findViewById(R.id.btn_wn_timer_45);
        btnWnTimer60 = findViewById(R.id.btn_wn_timer_60);
        btnWnTimer90 = findViewById(R.id.btn_wn_timer_90);
        btnWnTimerNextAlarm = findViewById(R.id.btn_wn_timer_next_alarm);
        switchWnStopOnDismiss = findViewById(R.id.switch_wn_stop_on_dismiss);
        llWnPresets = findViewById(R.id.ll_wn_presets);

        tvCreateHour = findViewById(R.id.tv_create_hour);
        tvCreateMin = findViewById(R.id.tv_create_min);
        tvCreateRingPreview = findViewById(R.id.tv_create_ring_preview);
        btnDayMon = findViewById(R.id.btn_day_mon);
        btnDayTue = findViewById(R.id.btn_day_tue);
        btnDayWed = findViewById(R.id.btn_day_wed);
        btnDayThu = findViewById(R.id.btn_day_thu);
        btnDayFri = findViewById(R.id.btn_day_fri);
        btnDaySat = findViewById(R.id.btn_day_sat);
        btnDaySun = findViewById(R.id.btn_day_sun);
        tvCreateLabelPreview = findViewById(R.id.tv_create_label_preview);
        switchCreateVibrate = findViewById(R.id.switch_create_vibrate);
        switchCreateStartWn = findViewById(R.id.switch_create_start_wn);
        switchCreateWnUntilAlarm = findViewById(R.id.switch_create_wn_until_alarm);
        btnCreateSave = findViewById(R.id.btn_create_save);

        tvSleepStatus = findViewById(R.id.tv_sleep_status);
        tvWhiteNoiseStatus = findViewById(R.id.tv_white_noise_status);
        tvReadPermStatus = findViewById(R.id.tv_read_perm_status);
        tvOverlayPermStatus = findViewById(R.id.tv_overlay_perm_status);
        tvNotifPermStatus = findViewById(R.id.tv_notif_perm_status);
        tvWatchStatus = findViewById(R.id.tv_watch_status);
        btnGrantRead = findViewById(R.id.btn_grant_read);
        btnGrantOverlay = findViewById(R.id.btn_grant_overlay);
        btnGrantNotifAccess = findViewById(R.id.btn_grant_notif_access);
        btnSnooze5 = findViewById(R.id.btn_snooze_5);
        btnSnooze10 = findViewById(R.id.btn_snooze_10);
        btnSnooze15 = findViewById(R.id.btn_snooze_15);
        etNewPreset = findViewById(R.id.et_new_nap_preset);
        cgNapPresets = findViewById(R.id.cg_nap_presets);
        tvSleepExtraValue = findViewById(R.id.tv_sleep_extra_value);
    }

    private void setupNavigationBackStack() {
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

    private void navigateTo(int targetScreen) {
        if (currentScreen == targetScreen) return;
        clearArmedTimer(false);
        backStack.push(currentScreen);
        currentScreen = targetScreen;
        renderUi();
        mainScroll.post(() -> mainScroll.scrollTo(0, 0));
    }

    private boolean navigateBack() {
        if (!backStack.isEmpty()) {
            clearArmedTimer(false);
            currentScreen = backStack.pop();
            renderUi();
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
            return true;
        }
        if (currentScreen != SCREEN_HOME) {
            clearArmedTimer(false);
            currentScreen = SCREEN_HOME;
            renderUi();
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
            return true;
        }
        return false;
    }

    private void setupListeners() {
        btnHeaderBack.setOnClickListener(v -> navigateBack());
        btnOpenSettings.setOnClickListener(v -> navigateTo(SCREEN_SETTINGS));
        findViewById(R.id.btn_home_open_settings).setOnClickListener(v -> navigateTo(SCREEN_SETTINGS));

        navTabHome.setOnClickListener(v -> navigateTo(SCREEN_HOME));
        navTabAlarms.setOnClickListener(v -> navigateTo(SCREEN_ALARMS));
        navTabTimers.setOnClickListener(v -> navigateTo(SCREEN_TIMERS));
        navTabNoise.setOnClickListener(v -> navigateTo(SCREEN_WHITE_NOISE));

        // Home
        btnHomeAlarms.setOnClickListener(v -> navigateTo(SCREEN_ALARMS));
        btnHomeDismissNotif.setOnClickListener(v -> handleDismissNotifButtonClick());
        findViewById(R.id.btn_home_new_alarm).setOnClickListener(v -> openCreateAlarmScreen());
        findViewById(R.id.btn_home_see_all_timers).setOnClickListener(v -> navigateTo(SCREEN_TIMERS));
        btnHomeWnToggle.setOnClickListener(v -> runPhoneWhiteNoiseAction(WearProtocol.WN_ACTION_TOGGLE));
        findViewById(R.id.btn_home_wn_stop).setOnClickListener(v -> runPhoneWhiteNoiseAction(WearProtocol.WN_ACTION_STOP));
        findViewById(R.id.btn_home_wn_stop_all).setOnClickListener(v -> runSleepAction(WearProtocol.ACTION_STOP_NOISE_AND_ALARM));
        setupVolumeSeekBar(seekHomeWnVolume, tvHomeWnVolume);

        findViewById(R.id.btn_home_start_track).setOnClickListener(v -> runSleepAction(WearProtocol.ACTION_START_TRACK));
        findViewById(R.id.btn_home_start_ideal).setOnClickListener(v -> runSleepAction(WearProtocol.ACTION_START_IDEAL));
        findViewById(R.id.btn_home_stop_track).setOnClickListener(v -> runSleepAction(WearProtocol.ACTION_STOP_TRACK));
        btnHomeSnooze.setOnClickListener(v -> runSleepAction(WearProtocol.ACTION_SNOOZE));
        findViewById(R.id.btn_home_skip_next).setOnClickListener(v -> runSleepAction(WearProtocol.ACTION_SKIP_NEXT));
        findViewById(R.id.btn_home_dismiss).setOnClickListener(v -> runSleepAction(WearProtocol.ACTION_DISMISS));
        btnHomeDismissNotifCtrl.setOnClickListener(v -> handleDismissNotifButtonClick());
        findViewById(R.id.btn_home_stop_noise_alarm).setOnClickListener(v -> runSleepAction(WearProtocol.ACTION_STOP_NOISE_AND_ALARM));

        // Alarms
        btnAlarmsDismissNotif.setOnClickListener(v -> handleDismissNotifButtonClick());
        findViewById(R.id.btn_alarms_refresh).setOnClickListener(v -> {
            refreshAndSync();
            Toast.makeText(this, R.string.toast_sync_triggered, Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btn_alarms_new).setOnClickListener(v -> openCreateAlarmScreen());
        btnAlarmsGrantRead.setOnClickListener(v ->
                readPermissionLauncher.launch(SleepConstants.PERMISSION_SLEEP_READ));

        // Timers
        switchTimersAutoWn.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingAutoWnSwitch) return;
            prefs.setAutoWhiteNoiseOnNap(isChecked);
            WearDataLayerManager.syncStateAsync(this);
        });
        setupVolumeSeekBar(seekTimersWnVolume, tvTimersWnVolume);
        findViewById(R.id.btn_timers_edit_presets).setOnClickListener(v -> navigateTo(SCREEN_SETTINGS));
        findViewById(R.id.layout_custom_timer_display).setOnClickListener(v -> showCustomTimerInputDialog());

        seekCustomTimer.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || updatingTimerSeek) return;
                clearArmedTimer(false);
                customTimerMinutes = progress + 1;
                renderCustomTimerPreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        findViewById(R.id.btn_timer_m15).setOnClickListener(v -> adjustCustomTimer(-15));
        findViewById(R.id.btn_timer_m5).setOnClickListener(v -> adjustCustomTimer(-5));
        findViewById(R.id.btn_timer_m1).setOnClickListener(v -> adjustCustomTimer(-1));
        findViewById(R.id.btn_timer_p1).setOnClickListener(v -> adjustCustomTimer(1));
        findViewById(R.id.btn_timer_p5).setOnClickListener(v -> adjustCustomTimer(5));
        findViewById(R.id.btn_timer_p15).setOnClickListener(v -> adjustCustomTimer(15));
        btnStartCustomTimer.setOnClickListener(v -> {
            String rawLabel = etCustomTimerLabel.getText() != null
                    ? etCustomTimerLabel.getText().toString().trim()
                    : "";
            handleTwoTapTimerClick("custom", customTimerMinutes, rawLabel);
        });

        // White Noise
        btnWnPlayPause.setOnClickListener(v -> runPhoneWhiteNoiseAction(WearProtocol.WN_ACTION_TOGGLE));
        findViewById(R.id.btn_wn_stop).setOnClickListener(v -> runPhoneWhiteNoiseAction(WearProtocol.WN_ACTION_STOP));
        setupVolumeSeekBar(seekWnVolume, tvWnVolume);
        bindWnTimerButton(btnWnTimer15, 15);
        bindWnTimerButton(btnWnTimer30, 30);
        bindWnTimerButton(btnWnTimer45, 45);
        bindWnTimerButton(btnWnTimer60, 60);
        bindWnTimerButton(btnWnTimer90, 90);
        findViewById(R.id.btn_wn_timer_off).setOnClickListener(v -> {
            runPhoneWhiteNoiseAction(WearProtocol.WN_ACTION_CANCEL_TIMER);
            Toast.makeText(this, R.string.toast_wn_timer_off, Toast.LENGTH_SHORT).show();
        });
        btnWnTimerNextAlarm.setOnClickListener(v -> triggerNextAlarmWhiteNoiseTimer());
        switchWnStopOnDismiss.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingStopOnDismissSwitch) return;
            prefs.setStopWhiteNoiseOnDismiss(isChecked);
            WhiteNoiseController.syncStopOnDismissToWhiteNoise(this, isChecked);
            WearDataLayerManager.syncStateAsync(this);
        });
        findViewById(R.id.btn_wn_refresh_presets).setOnClickListener(v -> refreshAndSync());

        // Create Alarm
        findViewById(R.id.layout_create_time_display).setOnClickListener(v -> showCreateTimePickerDialog());
        findViewById(R.id.btn_create_h_minus).setOnClickListener(v -> adjustCreateTime(-1, 0));
        findViewById(R.id.btn_create_h_plus).setOnClickListener(v -> adjustCreateTime(1, 0));
        findViewById(R.id.btn_create_m_minus5).setOnClickListener(v -> adjustCreateTime(0, -5));
        findViewById(R.id.btn_create_m_plus5).setOnClickListener(v -> adjustCreateTime(0, 5));
        findViewById(R.id.btn_create_m_minus1).setOnClickListener(v -> adjustCreateTime(0, -1));
        findViewById(R.id.btn_create_m_plus1).setOnClickListener(v -> adjustCreateTime(0, 1));

        bindDayToggle(btnDayMon, WearProtocol.BIT_MON);
        bindDayToggle(btnDayTue, WearProtocol.BIT_TUE);
        bindDayToggle(btnDayWed, WearProtocol.BIT_WED);
        bindDayToggle(btnDayThu, WearProtocol.BIT_THU);
        bindDayToggle(btnDayFri, WearProtocol.BIT_FRI);
        bindDayToggle(btnDaySat, WearProtocol.BIT_SAT);
        bindDayToggle(btnDaySun, WearProtocol.BIT_SUN);

        findViewById(R.id.btn_lbl_sleep).setOnClickListener(v -> setCreateLabel(getString(R.string.preset_label_sleep)));
        findViewById(R.id.btn_lbl_work).setOnClickListener(v -> setCreateLabel(getString(R.string.preset_label_work)));
        findViewById(R.id.btn_lbl_wake).setOnClickListener(v -> setCreateLabel(getString(R.string.preset_label_wake)));
        findViewById(R.id.btn_lbl_custom).setOnClickListener(v -> showCreateLabelDialog());
        switchCreateStartWn.setOnCheckedChangeListener((btn, isChecked) -> {
            switchCreateWnUntilAlarm.setVisibility(
                    WhiteNoiseController.isInstalled(this) && isChecked ? View.VISIBLE : View.GONE);
        });
        btnCreateSave.setOnClickListener(v -> saveNewAlarm());

        // Watch Settings
        btnGrantRead.setOnClickListener(v ->
                readPermissionLauncher.launch(SleepConstants.PERMISSION_SLEEP_READ));
        btnGrantOverlay.setOnClickListener(v -> {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            overlaySettingsLauncher.launch(intent);
        });
        btnGrantNotifAccess.setOnClickListener(v -> openNotificationAccessSettings());
        findViewById(R.id.btn_open_sleep_app).setOnClickListener(v -> openSleepApp());
        findViewById(R.id.btn_sync_now).setOnClickListener(v -> {
            WearDataLayerManager.syncStateAsync(this);
            Toast.makeText(this, R.string.toast_sync_triggered, Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btn_add_nap_preset).setOnClickListener(v -> addNapPresetFromInput());
        findViewById(R.id.btn_reset_nap_presets).setOnClickListener(v -> {
            prefs.resetDefaultNapPresets();
            refreshAndSync();
        });
        btnSnooze5.setOnClickListener(v -> updateDefaultSnooze(5));
        btnSnooze10.setOnClickListener(v -> updateDefaultSnooze(10));
        btnSnooze15.setOnClickListener(v -> updateDefaultSnooze(15));
        findViewById(R.id.btn_sleep_extra_minus).setOnClickListener(v -> adjustSleepExtraMinutes(-1));
        findViewById(R.id.btn_sleep_extra_plus).setOnClickListener(v -> adjustSleepExtraMinutes(1));
        tvSleepExtraValue.setOnClickListener(v -> showSleepExtraInputDialog());
    }

    private void openCreateAlarmScreen() {
        initDefaultCreateTime();
        createDaysMask = 0;
        switchCreateVibrate.setChecked(true);
        switchCreateStartWn.setChecked(false);
        switchCreateWnUntilAlarm.setChecked(false);
        navigateTo(SCREEN_CREATE_ALARM);
    }

    private void setupVolumeSeekBar(SeekBar seekBar, TextView label) {
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser || updatingVolumeSeek) return;
                label.setText(getString(R.string.label_phone_wn_volume_fmt, progress));
                WhiteNoiseController.setPhoneMediaVolumePercent(MainActivity.this, progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                refreshAndSync();
            }
        });
    }

    private void bindWnTimerButton(Button btn, int minutes) {
        btn.setOnClickListener(v -> {
            WearProtocol.WhiteNoiseActionRequest req = new WearProtocol.WhiteNoiseActionRequest();
            req.action = WearProtocol.WN_ACTION_SET_TIMER;
            req.minutes = minutes;
            SleepCommandController.CommandResult res = WhiteNoiseController.executeAction(this, req);
            if (res.ok) {
                String stopAt = formatClockAfterMinutes(minutes);
                Toast.makeText(this, getString(R.string.toast_wn_timer_set_fmt, minutes, stopAt),
                        Toast.LENGTH_SHORT).show();
            } else if (!TextUtils.isEmpty(res.detail)) {
                Toast.makeText(this, res.detail, Toast.LENGTH_SHORT).show();
            }
            schedulePostActionRefresh();
        });
    }

    private void bindDayToggle(Button btn, int bit) {
        btn.setOnClickListener(v -> {
            createDaysMask ^= bit;
            renderCreateAlarmScreen(WhiteNoiseController.isInstalled(this));
        });
    }

    private void adjustCustomTimer(int delta) {
        clearArmedTimer(false);
        customTimerMinutes = Math.max(1, Math.min(720, customTimerMinutes + delta));
        renderCustomTimerPreview();
    }

    private void adjustCreateTime(int hourDelta, int minDelta) {
        createHour = ((createHour + hourDelta) % 24 + 24) % 24;
        createMinute = ((createMinute + minDelta) % 60 + 60) % 60;
        renderCreateAlarmScreen(WhiteNoiseController.isInstalled(this));
    }

    private void setCreateLabel(String label) {
        createLabel = label;
        renderCreateAlarmScreen(WhiteNoiseController.isInstalled(this));
    }

    private void showCreateTimePickerDialog() {
        new TimePickerDialog(
                this,
                (view, hourOfDay, minute) -> {
                    createHour = hourOfDay;
                    createMinute = minute;
                    renderCreateAlarmScreen(WhiteNoiseController.isInstalled(this));
                },
                createHour,
                createMinute,
                DateFormat.is24HourFormat(this)
        ).show();
    }

    private void showCreateLabelDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(createLabel);
        input.setHint(R.string.hint_create_label);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_create_label_title)
                .setView(input)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String val = input.getText() != null ? input.getText().toString().trim() : "";
                    createLabel = TextUtils.isEmpty(val) ? getString(R.string.preset_label_sleep) : val;
                    renderCreateAlarmScreen(WhiteNoiseController.isInstalled(this));
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void showCustomTimerInputDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(customTimerMinutes));
        input.setHint(R.string.hint_new_nap_minutes);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_custom_timer_minutes_title)
                .setView(input)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String raw = input.getText() != null ? input.getText().toString().trim() : "";
                    try {
                        int val = Integer.parseInt(raw);
                        if (val < 1 || val > 720) {
                            Toast.makeText(this, R.string.toast_invalid_preset, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        clearArmedTimer(false);
                        customTimerMinutes = val;
                        renderCustomTimerPreview();
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, R.string.toast_invalid_preset, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void saveNewAlarm() {
        boolean vibrate = switchCreateVibrate.isChecked();
        boolean wnInstalled = WhiteNoiseController.isInstalled(this);
        boolean startWn = wnInstalled && switchCreateStartWn.isChecked();
        boolean wnUntilAlarm = startWn && switchCreateWnUntilAlarm.isChecked();

        SleepCommandController.CommandResult res = SleepCommandController.createAlarm(
                this, createHour, createMinute, createLabel, createDaysMask, vibrate);

        if (res.ok && startWn) {
            WhiteNoiseController.startOrResumeForNap(getApplicationContext());
            if (wnUntilAlarm) {
                long nowMs = System.currentTimeMillis();
                long nextMs = WearProtocol.computeNextAlarmMillis(createHour, createMinute, createDaysMask, nowMs);
                int mins = (int) Math.max(1, Math.min(720, Math.round((nextMs - nowMs) / 60_000.0)));
                mainHandler.postDelayed(() -> {
                    WearProtocol.WhiteNoiseActionRequest timerReq = new WearProtocol.WhiteNoiseActionRequest();
                    timerReq.action = WearProtocol.WN_ACTION_SET_TIMER;
                    timerReq.minutes = mins;
                    WhiteNoiseController.executeAction(getApplicationContext(), timerReq);
                    WearDataLayerManager.syncStateDelayedAsync(getApplicationContext(), 350);
                }, 450);
            }
        }

        Toast.makeText(this, res.detail, Toast.LENGTH_SHORT).show();
        WearDataLayerManager.syncStateDelayedAsync(this, 600);
        WearDataLayerManager.syncStateDelayedAsync(this, 1400);
        if (res.ok) {
            navigateBack();
        }
    }

    private void openSleepApp() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(SleepConstants.SLEEP_PACKAGE);
        if (launch != null) {
            startActivity(launch);
        } else {
            Toast.makeText(this, R.string.err_sleep_not_installed, Toast.LENGTH_SHORT).show();
        }
    }

    private void addNapPresetFromInput() {
        String raw = etNewPreset.getText() != null ? etNewPreset.getText().toString().trim() : "";
        if (TextUtils.isEmpty(raw)) return;
        try {
            int mins = Integer.parseInt(raw);
            if (mins < 1 || mins > 720) {
                Toast.makeText(this, R.string.toast_invalid_preset, Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.addNapPreset(mins);
            etNewPreset.setText("");
            refreshAndSync();
        } catch (NumberFormatException e) {
            Toast.makeText(this, R.string.toast_invalid_preset, Toast.LENGTH_SHORT).show();
        }
    }

    private void updateDefaultSnooze(int mins) {
        prefs.setDefaultSnoozeMinutes(mins);
        refreshAndSync();
    }

    private void adjustSleepExtraMinutes(int delta) {
        int next = Math.max(0, Math.min(30, prefs.getSleepExtraMinutes() + delta));
        prefs.setSleepExtraMinutes(next);
        refreshAndSync();
    }

    private void showSleepExtraInputDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(prefs.getSleepExtraMinutes()));
        input.setHint(R.string.hint_sleep_extra_input);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_sleep_extra_title)
                .setView(input)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String raw = input.getText() != null ? input.getText().toString().trim() : "";
                    try {
                        int val = Integer.parseInt(raw);
                        if (val < 0 || val > 30) {
                            Toast.makeText(this, R.string.toast_invalid_sleep_extra, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        prefs.setSleepExtraMinutes(val);
                        refreshAndSync();
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, R.string.toast_invalid_sleep_extra, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void runSleepAction(String action) {
        SleepCommandController.CommandResult res =
                SleepCommandController.executeSleepAction(this, action, prefs.getDefaultSnoozeMinutes());
        Toast.makeText(this, res.detail, Toast.LENGTH_SHORT).show();
        renderUi();
        WearDataLayerManager.syncStateDelayedAsync(this, 450);
        WearDataLayerManager.syncStateDelayedAsync(this, 1200);
    }

    private void openNotificationAccessSettings() {
        notifAccessSettingsLauncher.launch(
                SleepNotificationListenerService.buildNotificationAccessSettingsIntent(this));
    }

    private void handleDismissNotifButtonClick() {
        if (!SleepNotificationListenerService.isNotificationAccessEnabled(this)) {
            Toast.makeText(this, R.string.err_notif_access_missing, Toast.LENGTH_SHORT).show();
            openNotificationAccessSettings();
            return;
        }
        SleepNotificationListenerService.Snapshot snap =
                SleepNotificationListenerService.getLatestSnapshot(this);
        if (!snap.available || snap.items.isEmpty()) {
            Toast.makeText(this, R.string.err_no_dismiss_notif_active, Toast.LENGTH_SHORT).show();
            return;
        }
        if (snap.items.size() == 1) {
            dismissSpecificSleepNotif(snap.items.get(0));
            return;
        }
        showDismissNotificationPicker(snap.items);
    }

    private void showDismissNotificationPicker(List<WearProtocol.SleepDismissNotifDto> notifs) {
        String[] labels = new String[notifs.size()];
        for (int i = 0; i < notifs.size(); i++) {
            WearProtocol.SleepDismissNotifDto n = notifs.get(i);
            labels[i] = !TextUtils.isEmpty(n.summary)
                    ? n.summary
                    : (!TextUtils.isEmpty(n.timeHHmm) ? n.timeHHmm : getString(R.string.btn_dismiss_alarm));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_pick_dismiss_title)
                .setItems(labels, (d, which) -> {
                    if (which >= 0 && which < notifs.size()) {
                        dismissSpecificSleepNotif(notifs.get(which));
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void dismissSpecificSleepNotif(WearProtocol.SleepDismissNotifDto notif) {
        SleepCommandController.CommandResult res = SleepCommandController.executeSleepAction(
                this,
                WearProtocol.ACTION_DISMISS_NOTIF,
                prefs.getDefaultSnoozeMinutes(),
                notif != null ? notif.key : "",
                notif != null ? notif.timeHHmm : ""
        );
        Toast.makeText(this, res.detail, Toast.LENGTH_SHORT).show();
        renderUi();
        WearDataLayerManager.syncStateDelayedAsync(this, 450);
        WearDataLayerManager.syncStateDelayedAsync(this, 1200);
    }

    private void runPhoneWhiteNoiseAction(String action) {
        WearProtocol.WhiteNoiseActionRequest req = new WearProtocol.WhiteNoiseActionRequest();
        req.action = action;
        SleepCommandController.CommandResult res = WhiteNoiseController.executeAction(this, req);
        if (!res.ok && !TextUtils.isEmpty(res.detail)) {
            Toast.makeText(this, res.detail, Toast.LENGTH_SHORT).show();
        }
        schedulePostActionRefresh();
    }

    private void triggerNextAlarmWhiteNoiseTimer() {
        List<WearProtocol.AlarmDto> alarms = SleepAlarmRepository.loadAlarms(this);
        WearProtocol.AlarmDto nextEnabled = findFirstEnabledAlarm(alarms);
        if (nextEnabled == null) {
            Toast.makeText(this, R.string.err_no_enabled_alarm, Toast.LENGTH_SHORT).show();
            return;
        }
        long nowMs = System.currentTimeMillis();
        long nextMs = WearProtocol.computeNextAlarmMillis(
                nextEnabled.hour, nextEnabled.minutes, nextEnabled.daysOfWeek, nowMs);
        int mins = (int) Math.max(1, Math.min(720, Math.round((nextMs - nowMs) / 60_000.0)));
        String stopAt = String.format(Locale.US, "%02d:%02d", nextEnabled.hour, nextEnabled.minutes);
        SleepCommandController.CommandResult res =
                WhiteNoiseController.executeAction(this, buildSetTimerRequest(mins));
        if (res.ok) {
            Toast.makeText(this, getString(R.string.toast_wn_timer_set_fmt, mins, stopAt),
                    Toast.LENGTH_SHORT).show();
        } else if (!TextUtils.isEmpty(res.detail)) {
            Toast.makeText(this, res.detail, Toast.LENGTH_SHORT).show();
        }
        schedulePostActionRefresh();
    }

    private static WearProtocol.WhiteNoiseActionRequest buildSetTimerRequest(int mins) {
        WearProtocol.WhiteNoiseActionRequest req = new WearProtocol.WhiteNoiseActionRequest();
        req.action = WearProtocol.WN_ACTION_SET_TIMER;
        req.minutes = mins;
        return req;
    }

    private void schedulePostActionRefresh() {
        mainHandler.postDelayed(this::refreshAndSync, 280);
        mainHandler.postDelayed(this::refreshAndSync, 850);
    }

    private void refreshAndSync() {
        renderUi();
        WearDataLayerManager.syncStateAsync(this);
    }

    private void renderUi() {
        String sleepVersion = SleepAlarmRepository.getSleepVersionName(this);
        boolean sleepInstalled = !TextUtils.isEmpty(sleepVersion);
        boolean hasRead = SleepAlarmRepository.hasSleepReadPermission(this);
        boolean hasOverlay = SleepAlarmRepository.hasOverlayPermission(this);
        boolean hasNotifAccess = SleepNotificationListenerService.isNotificationAccessEnabled(this);
        SleepNotificationListenerService.Snapshot dismissSnap =
                SleepNotificationListenerService.getLatestSnapshot(this);
        List<WearProtocol.AlarmDto> alarms = SleepAlarmRepository.loadAlarms(this);
        Map<Long, String> aliases = prefs.getAlarmAliases();

        WearProtocol.StatePayload wnState = new WearProtocol.StatePayload();
        WhiteNoiseController.populateState(this, wnState);

        if (currentScreen == SCREEN_WHITE_NOISE && !wnState.whiteNoiseInstalled) {
            backStack.clear();
            currentScreen = SCREEN_HOME;
        }

        renderHeaderAndNav(sleepInstalled, hasRead, hasOverlay, hasNotifAccess, wnState.whiteNoiseInstalled);

        screenHome.setVisibility(currentScreen == SCREEN_HOME ? View.VISIBLE : View.GONE);
        screenAlarms.setVisibility(currentScreen == SCREEN_ALARMS ? View.VISIBLE : View.GONE);
        screenTimers.setVisibility(currentScreen == SCREEN_TIMERS ? View.VISIBLE : View.GONE);
        screenWhiteNoise.setVisibility(currentScreen == SCREEN_WHITE_NOISE ? View.VISIBLE : View.GONE);
        screenCreateAlarm.setVisibility(currentScreen == SCREEN_CREATE_ALARM ? View.VISIBLE : View.GONE);
        screenSettings.setVisibility(currentScreen == SCREEN_SETTINGS ? View.VISIBLE : View.GONE);

        if (currentScreen == SCREEN_HOME) {
            renderHomeScreen(sleepInstalled, hasRead, hasOverlay, hasNotifAccess, dismissSnap, alarms, aliases, wnState);
        } else if (currentScreen == SCREEN_ALARMS) {
            renderAlarmsScreen(hasRead, hasNotifAccess, dismissSnap, alarms, aliases);
        } else if (currentScreen == SCREEN_TIMERS) {
            renderTimersScreen(wnState);
        } else if (currentScreen == SCREEN_WHITE_NOISE) {
            renderWhiteNoiseScreen(wnState, alarms);
        } else if (currentScreen == SCREEN_CREATE_ALARM) {
            renderCreateAlarmScreen(wnState.whiteNoiseInstalled);
        } else if (currentScreen == SCREEN_SETTINGS) {
            renderSettingsScreen(sleepInstalled, sleepVersion, hasRead, hasOverlay, hasNotifAccess, wnState);
        }
    }

    private void renderHeaderAndNav(
            boolean sleepInstalled,
            boolean hasRead,
            boolean hasOverlay,
            boolean hasNotifAccess,
            boolean wnInstalled) {
        boolean isSubScreen = currentScreen == SCREEN_CREATE_ALARM || currentScreen == SCREEN_SETTINGS;
        btnHeaderBack.setVisibility(isSubScreen ? View.VISIBLE : View.GONE);
        btnOpenSettings.setVisibility(isSubScreen ? View.GONE : View.VISIBLE);
        layoutBottomNav.setVisibility(isSubScreen ? View.GONE : View.VISIBLE);
        navTabNoise.setVisibility(wnInstalled ? View.VISIBLE : View.GONE);

        if (currentScreen == SCREEN_CREATE_ALARM) {
            tvHeaderTitle.setText(R.string.title_create_alarm);
        } else if (currentScreen == SCREEN_SETTINGS) {
            tvHeaderTitle.setText(R.string.title_watch_settings);
        } else {
            tvHeaderTitle.setText(R.string.app_name);
        }

        boolean missingSetup = !sleepInstalled || !hasRead || !hasOverlay || !hasNotifAccess;
        String watchName = WearDataLayerManager.getLastConnectedWatchName();
        if (prefs.isTrackingActive()) {
            tvHeaderStatus.setText(R.string.header_status_tracking);
            tvHeaderStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_success));
        } else if (missingSetup) {
            tvHeaderStatus.setText(R.string.header_status_perms_needed);
            tvHeaderStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_warn));
        } else if (!TextUtils.isEmpty(watchName)) {
            tvHeaderStatus.setText(getString(R.string.header_status_watch_connected, watchName));
            tvHeaderStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_teal));
        } else {
            tvHeaderStatus.setText(R.string.header_status_watch_waiting);
            tvHeaderStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_text_muted));
        }

        btnOpenSettings.setBackgroundTintList(ContextCompat.getColorStateList(this,
                missingSetup ? R.color.sr_warn : R.color.sr_surface_alt));
        btnOpenSettings.setTextColor(ContextCompat.getColor(this,
                missingSetup ? R.color.sr_bg : R.color.sr_text));
        btnOpenSettings.setCompoundDrawableTintList(ContextCompat.getColorStateList(this,
                missingSetup ? R.color.sr_bg : R.color.sr_teal));

        styleBottomNavItem(ivNavHome, tvNavHome, currentScreen == SCREEN_HOME);
        styleBottomNavItem(ivNavAlarms, tvNavAlarms, currentScreen == SCREEN_ALARMS);
        styleBottomNavItem(ivNavTimers, tvNavTimers, currentScreen == SCREEN_TIMERS);
        styleBottomNavItem(ivNavNoise, tvNavNoise, currentScreen == SCREEN_WHITE_NOISE);
    }

    private void styleBottomNavItem(ImageView icon, TextView label, boolean active) {
        int color = ContextCompat.getColor(this, active ? R.color.sr_teal : R.color.sr_text_muted);
        ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(color));
        label.setTextColor(color);
        label.setTypeface(null, active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    private void renderHomeScreen(
            boolean sleepInstalled,
            boolean hasRead,
            boolean hasOverlay,
            boolean hasNotifAccess,
            SleepNotificationListenerService.Snapshot dismissSnap,
            List<WearProtocol.AlarmDto> alarms,
            Map<Long, String> aliases,
            WearProtocol.StatePayload wnState) {
        boolean missingSetup = !sleepInstalled || !hasRead || !hasOverlay || !hasNotifAccess;
        cardHomePermWarning.setVisibility(missingSetup ? View.VISIBLE : View.GONE);

        int enabledCount = 0;
        WearProtocol.AlarmDto nextEnabled = null;
        for (WearProtocol.AlarmDto a : alarms) {
            if (a.enabled) {
                if (nextEnabled == null) {
                    nextEnabled = a;
                }
                enabledCount++;
            }
        }

        long nowMs = System.currentTimeMillis();
        if (nextEnabled != null) {
            String timeStr = String.format(Locale.US, "%02d:%02d", nextEnabled.hour, nextEnabled.minutes);
            String label = AlarmsAdapter.resolveDisplayLabel(this, nextEnabled, aliases);
            tvHomeNextAlarm.setText(getString(R.string.home_next_alarm_fmt, timeStr, label));
            long nextMs = WearProtocol.computeNextAlarmMillis(
                    nextEnabled.hour, nextEnabled.minutes, nextEnabled.daysOfWeek, nowMs);
            String duration = AlarmsAdapter.formatDuration(this, nextMs - nowMs);
            tvHomeNextAlarmMeta.setText(getString(R.string.home_next_alarm_in_fmt, duration));
        } else {
            tvHomeNextAlarm.setText(R.string.home_no_active_alarms);
            tvHomeNextAlarmMeta.setText(prefs.isTrackingActive()
                    ? getString(R.string.header_status_tracking)
                    : getString(R.string.home_tracking_hint));
        }

        btnHomeAlarms.setText(getString(R.string.home_btn_view_alarms, enabledCount, alarms.size()));
        renderDismissNotifActionButton(btnHomeDismissNotif, hasNotifAccess, dismissSnap, true);
        renderDismissNotifActionButton(btnHomeDismissNotifCtrl, hasNotifAccess, dismissSnap, false);

        boolean showHomeWn = wnState.whiteNoiseInstalled
                && (wnState.whiteNoisePlaying || wnState.whiteNoiseHasActiveTracks);
        cardHomeWn.setVisibility(showHomeWn ? View.VISIBLE : View.GONE);
        if (showHomeWn) {
            String summary = !TextUtils.isEmpty(wnState.whiteNoiseSummary)
                    ? wnState.whiteNoiseSummary
                    : getString(R.string.label_white_noise_app);
            tvHomeWnStatus.setText(wnState.whiteNoisePlaying
                    ? getString(R.string.status_white_noise_playing, summary)
                    : getString(R.string.wn_status_paused, summary));
            tvHomeWnTimer.setText(formatWnTimerStatus(wnState));
            btnHomeWnToggle.setText(wnState.whiteNoisePlaying ? R.string.btn_wn_pause : R.string.btn_wn_play);
            btnHomeWnToggle.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    wnState.whiteNoisePlaying ? R.color.sr_warn : R.color.sr_success));
            btnHomeWnToggle.setTextColor(ContextCompat.getColor(this, R.color.sr_bg));
            syncVolumeSeekBar(seekHomeWnVolume, tvHomeWnVolume, wnState.whiteNoiseMasterVolume);
        }

        populateTimerPresetButtons(llHomeQuickTimers, prefs.getNapPresets(), HOME_QUICK_TIMERS_LIMIT);

        int snoozeMins = prefs.getDefaultSnoozeMinutes();
        btnHomeSnooze.setText(getString(R.string.btn_snooze_fmt, snoozeMins));
    }

    private void renderDismissNotifActionButton(
            AppCompatButton btn,
            boolean hasNotifAccess,
            SleepNotificationListenerService.Snapshot dismissSnap,
            boolean hideWhenInactive) {
        if (!hasNotifAccess) {
            btn.setVisibility(View.VISIBLE);
            btn.setText(R.string.btn_enable_notif_dismiss);
            btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_warn));
            btn.setTextColor(ContextCompat.getColor(this, R.color.sr_bg));
            return;
        }
        if (dismissSnap.available && !dismissSnap.items.isEmpty()) {
            btn.setVisibility(View.VISIBLE);
            if (dismissSnap.items.size() > 1) {
                btn.setText(getString(R.string.btn_dismiss_notif_multi_fmt, dismissSnap.items.size()));
            } else {
                btn.setText(getString(R.string.btn_dismiss_notif_fmt, dismissSnap.summaryText));
            }
            btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_danger));
            btn.setTextColor(ContextCompat.getColor(this, R.color.sr_text));
        } else if (hideWhenInactive) {
            btn.setVisibility(View.GONE);
        } else {
            btn.setVisibility(View.VISIBLE);
            btn.setText(R.string.btn_dismiss_notif_short);
            btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_surface_alt));
            btn.setTextColor(ContextCompat.getColor(this, R.color.sr_text_muted));
        }
    }

    private void renderAlarmsScreen(
            boolean hasRead,
            boolean hasNotifAccess,
            SleepNotificationListenerService.Snapshot dismissSnap,
            List<WearProtocol.AlarmDto> alarms,
            Map<Long, String> aliases) {
        if (!hasNotifAccess) {
            tvAlarmsDismissStatus.setText(R.string.alarms_notif_need_access);
            tvAlarmsDismissStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_warn));
            btnAlarmsDismissNotif.setVisibility(View.VISIBLE);
            btnAlarmsDismissNotif.setText(R.string.btn_grant_notif_access);
            btnAlarmsDismissNotif.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_warn));
            btnAlarmsDismissNotif.setTextColor(ContextCompat.getColor(this, R.color.sr_bg));
        } else if (dismissSnap.available && !dismissSnap.items.isEmpty()) {
            tvAlarmsDismissStatus.setText(getString(R.string.alarms_notif_ready_fmt, dismissSnap.summaryText));
            tvAlarmsDismissStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_teal));
            btnAlarmsDismissNotif.setVisibility(View.VISIBLE);
            btnAlarmsDismissNotif.setText(dismissSnap.items.size() > 1
                    ? getString(R.string.btn_dismiss_notif_multi_fmt, dismissSnap.items.size())
                    : getString(R.string.btn_dismiss_notif_fmt, dismissSnap.summaryText));
            btnAlarmsDismissNotif.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_danger));
            btnAlarmsDismissNotif.setTextColor(ContextCompat.getColor(this, R.color.sr_text));
        } else {
            tvAlarmsDismissStatus.setText(R.string.alarms_notif_waiting);
            tvAlarmsDismissStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_text_muted));
            btnAlarmsDismissNotif.setVisibility(View.GONE);
        }

        btnAlarmsGrantRead.setVisibility(hasRead ? View.GONE : View.VISIBLE);
        if (!hasRead) {
            alarmsAdapter.submitList(null, null, null);
            tvAlarmsEmpty.setText(R.string.alarms_need_permission);
            tvAlarmsEmpty.setVisibility(View.VISIBLE);
            return;
        }
        alarmsAdapter.submitList(alarms, aliases, dismissSnap.items);
        if (alarms.isEmpty()) {
            tvAlarmsEmpty.setText(R.string.alarms_empty);
            tvAlarmsEmpty.setVisibility(View.VISIBLE);
        } else {
            tvAlarmsEmpty.setVisibility(View.GONE);
        }
    }

    private void renderTimersScreen(WearProtocol.StatePayload wnState) {
        cardTimersWn.setVisibility(wnState.whiteNoiseInstalled ? View.VISIBLE : View.GONE);
        if (wnState.whiteNoiseInstalled) {
            updatingAutoWnSwitch = true;
            switchTimersAutoWn.setChecked(prefs.isAutoWhiteNoiseOnNap());
            updatingAutoWnSwitch = false;
            syncVolumeSeekBar(seekTimersWnVolume, tvTimersWnVolume, wnState.whiteNoiseMasterVolume);
        }

        populateTimerPresetButtons(llTimersPresets, prefs.getNapPresets(), Integer.MAX_VALUE);
        renderCustomTimerPreview();
    }

    private void renderCustomTimerPreview() {
        int extra = prefs.getSleepExtraMinutes();
        String wakeStr = formatClockAfterMinutes(customTimerMinutes);
        String sleepWakeStr = formatClockAfterMinutes(
                WearProtocol.computeEffectiveSleepTimerMinutes(customTimerMinutes, extra));
        tvCustomTimerMinutes.setText(getString(R.string.timer_minutes_fmt, customTimerMinutes));
        if (extra > 0) {
            tvCustomTimerRingAt.setText(getString(
                    R.string.timer_rings_at_extra_fmt, wakeStr, sleepWakeStr, extra));
        } else {
            tvCustomTimerRingAt.setText(getString(R.string.timer_rings_at_fmt, wakeStr));
        }

        if (isTimerKeyArmed("custom")) {
            btnStartCustomTimer.setText(buildInlineConfirmText(customTimerMinutes));
            btnStartCustomTimer.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_success));
            btnStartCustomTimer.setTextColor(ContextCompat.getColor(this, R.color.sr_bg));
        } else {
            btnStartCustomTimer.setText(extra > 0
                    ? getString(R.string.timer_start_btn_extra_fmt, customTimerMinutes, sleepWakeStr)
                    : getString(R.string.timer_start_btn_fmt, customTimerMinutes, wakeStr));
            btnStartCustomTimer.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_teal));
            btnStartCustomTimer.setTextColor(ContextCompat.getColor(this, R.color.sr_bg));
        }

        updatingTimerSeek = true;
        seekCustomTimer.setProgress(Math.max(0, Math.min(179, customTimerMinutes - 1)));
        updatingTimerSeek = false;
    }

    private void populateTimerPresetButtons(LinearLayout container, List<Integer> presets, int maxItems) {
        container.removeAllViews();
        int extra = prefs.getSleepExtraMinutes();
        int count = Math.min(presets.size(), maxItems);
        for (int i = 0; i < count; i++) {
            final int mins = presets.get(i);
            final String key = "preset_" + mins;
            boolean armed = isTimerKeyArmed(key);
            String wakeStr = formatClockAfterMinutes(mins);
            String sleepWakeStr = formatClockAfterMinutes(
                    WearProtocol.computeEffectiveSleepTimerMinutes(mins, extra));

            AppCompatButton btn = new AppCompatButton(this);
            if (armed) {
                btn.setText(buildInlineConfirmText(mins));
                btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_success));
                btn.setTextColor(ContextCompat.getColor(this, R.color.sr_bg));
            } else {
                btn.setText(extra > 0
                        ? getString(R.string.timer_preset_btn_extra_fmt, mins, wakeStr, sleepWakeStr)
                        : getString(R.string.timer_preset_btn_fmt, mins, wakeStr));
                btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_primary));
                btn.setTextColor(ContextCompat.getColor(this, R.color.sr_text));
            }
            btn.setBackgroundResource(R.drawable.bg_pill);
            btn.setStateListAnimator(null);
            btn.setAllCaps(false);
            btn.setTextSize(14f);
            btn.setTypeface(null, android.graphics.Typeface.BOLD);
            btn.setMinHeight(0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(46)
            );
            if (i < count - 1) {
                lp.bottomMargin = dp(8);
            }
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> handleTwoTapTimerClick(key, mins, null));
            container.addView(btn);
        }
    }

    private boolean isTimerKeyArmed(String key) {
        return armedTimerKey != null
                && armedTimerKey.equals(key)
                && System.currentTimeMillis() < armedTimerExpiresAtMs;
    }

    private void clearArmedTimer(boolean reRender) {
        mainHandler.removeCallbacks(clearArmedTimerRunnable);
        boolean had = armedTimerKey != null;
        armedTimerKey = null;
        armedTimerExpiresAtMs = 0L;
        if (reRender && had) {
            renderUi();
        }
    }

    private void handleTwoTapTimerClick(String key, int mins, String customLabel) {
        if (isTimerKeyArmed(key)) {
            clearArmedTimer(false);
            startQuickTimer(mins, customLabel);
            renderUi();
            return;
        }
        mainHandler.removeCallbacks(clearArmedTimerRunnable);
        armedTimerKey = key;
        armedTimerExpiresAtMs = System.currentTimeMillis() + CONFIRM_WINDOW_MS;
        mainHandler.postDelayed(clearArmedTimerRunnable, CONFIRM_WINDOW_MS);
        renderUi();
    }

    private String buildInlineConfirmText(int mins) {
        int extra = prefs.getSleepExtraMinutes();
        String displayTime = formatClockAfterMinutes(
                WearProtocol.computeEffectiveSleepTimerMinutes(mins, extra));
        boolean withWn = prefs.isAutoWhiteNoiseOnNap() && WhiteNoiseController.isInstalled(this);
        return getString(
                withWn ? R.string.timer_confirm_inline_wn_fmt : R.string.timer_confirm_inline_fmt,
                mins, displayTime);
    }

    private void startQuickTimer(int mins, String customLabel) {
        int extra = prefs.getSleepExtraMinutes();
        String wakeStr = formatClockAfterMinutes(mins);
        String sleepWakeStr = formatClockAfterMinutes(
                WearProtocol.computeEffectiveSleepTimerMinutes(mins, extra));
        boolean withWn = prefs.isAutoWhiteNoiseOnNap() && WhiteNoiseController.isInstalled(this);
        SleepCommandController.CommandResult res =
                SleepCommandController.createNapAlarm(this, mins, customLabel);
        if (res.ok && withWn) {
            mainHandler.postDelayed(() -> {
                WhiteNoiseController.startOrResumeForNap(getApplicationContext());
                WearDataLayerManager.syncStateDelayedAsync(getApplicationContext(), 350);
            }, 250);
        }
        if (res.ok) {
            String displayTime = extra > 0 ? sleepWakeStr : wakeStr;
            String toastMsg = getString(
                    withWn ? R.string.toast_timer_created_wn_fmt : R.string.toast_timer_created_fmt,
                    mins, displayTime);
            Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, res.detail, Toast.LENGTH_SHORT).show();
        }
        WearDataLayerManager.syncStateDelayedAsync(this, 600);
        WearDataLayerManager.syncStateDelayedAsync(this, 1400);
    }

    private void renderWhiteNoiseScreen(
            WearProtocol.StatePayload wnState, List<WearProtocol.AlarmDto> alarms) {
        if (!wnState.whiteNoiseInstalled) {
            cardWnNotInstalled.setVisibility(View.VISIBLE);
            layoutWnContent.setVisibility(View.GONE);
            return;
        }
        cardWnNotInstalled.setVisibility(View.GONE);
        layoutWnContent.setVisibility(View.VISIBLE);

        String summary = !TextUtils.isEmpty(wnState.whiteNoiseSummary)
                ? wnState.whiteNoiseSummary
                : getString(R.string.wn_status_stopped);
        if (wnState.whiteNoisePlaying) {
            tvWnStatus.setText(getString(R.string.status_white_noise_playing, summary));
            tvWnStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_teal));
        } else if (wnState.whiteNoiseHasActiveTracks) {
            tvWnStatus.setText(getString(R.string.wn_status_paused, summary));
            tvWnStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_warn));
        } else {
            tvWnStatus.setText(R.string.wn_status_stopped);
            tvWnStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_text_muted));
        }

        tvWnTimerStatus.setText(formatWnTimerStatus(wnState));
        tvWnTimerStatus.setTextColor(ContextCompat.getColor(this,
                (wnState.whiteNoiseTimerActive && wnState.whiteNoiseTimerRemainingMs > 0)
                        ? R.color.sr_teal
                        : R.color.sr_text_muted));

        btnWnPlayPause.setText(wnState.whiteNoisePlaying ? R.string.btn_wn_pause : R.string.btn_wn_play);
        btnWnPlayPause.setBackgroundTintList(ContextCompat.getColorStateList(this,
                wnState.whiteNoisePlaying ? R.color.sr_warn : R.color.sr_success));
        syncVolumeSeekBar(seekWnVolume, tvWnVolume, wnState.whiteNoiseMasterVolume);

        renderWnTimerChip(btnWnTimer15, 15);
        renderWnTimerChip(btnWnTimer30, 30);
        renderWnTimerChip(btnWnTimer45, 45);
        renderWnTimerChip(btnWnTimer60, 60);
        renderWnTimerChip(btnWnTimer90, 90);

        WearProtocol.AlarmDto nextEnabled = findFirstEnabledAlarm(alarms);
        if (nextEnabled != null) {
            long nowMs = System.currentTimeMillis();
            long nextMs = WearProtocol.computeNextAlarmMillis(
                    nextEnabled.hour, nextEnabled.minutes, nextEnabled.daysOfWeek, nowMs);
            int mins = (int) Math.max(1, Math.min(720, Math.round((nextMs - nowMs) / 60_000.0)));
            String timeStr = String.format(Locale.US, "%02d:%02d", nextEnabled.hour, nextEnabled.minutes);
            btnWnTimerNextAlarm.setText(getString(R.string.wn_timer_next_alarm_fmt, timeStr, mins));
            btnWnTimerNextAlarm.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_primary));
            btnWnTimerNextAlarm.setTextColor(ContextCompat.getColor(this, R.color.sr_text));
        } else {
            btnWnTimerNextAlarm.setText(R.string.wn_timer_no_alarm);
            btnWnTimerNextAlarm.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.sr_surface_alt));
            btnWnTimerNextAlarm.setTextColor(ContextCompat.getColor(this, R.color.sr_text_muted));
        }

        updatingStopOnDismissSwitch = true;
        switchWnStopOnDismiss.setChecked(prefs.isStopWhiteNoiseOnDismiss());
        updatingStopOnDismissSwitch = false;

        renderWnPresets(wnState);
    }

    private void renderWnTimerChip(AppCompatButton btn, int minutes) {
        String stopAt = formatClockAfterMinutes(minutes);
        btn.setText(getString(R.string.wn_timer_chip_fmt, minutes, stopAt));
    }

    private void renderWnPresets(WearProtocol.StatePayload wnState) {
        llWnPresets.removeAllViews();
        List<WearProtocol.WhiteNoisePresetDto> presets = wnState.whiteNoisePresets;
        if (presets == null || presets.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.wn_presets_empty);
            empty.setTextColor(ContextCompat.getColor(this, R.color.sr_text_muted));
            empty.setGravity(Gravity.CENTER);
            empty.setTextSize(13f);
            empty.setPadding(8, 12, 8, 12);
            llWnPresets.addView(empty);
            return;
        }

        for (int i = 0; i < presets.size(); i++) {
            WearProtocol.WhiteNoisePresetDto preset = presets.get(i);
            boolean isActive = wnState.whiteNoisePlaying
                    && !TextUtils.isEmpty(wnState.whiteNoiseActivePresetId)
                    && wnState.whiteNoiseActivePresetId.equals(preset.id);

            String label = preset.custom
                    ? getString(R.string.wn_preset_custom_fmt, preset.name)
                    : preset.name;
            if (isActive) {
                label = getString(R.string.wn_preset_active_fmt, label);
            }

            AppCompatButton btn = new AppCompatButton(this);
            btn.setText(label);
            btn.setTextColor(ContextCompat.getColor(this,
                    isActive ? R.color.sr_bg : R.color.sr_text));
            btn.setBackgroundResource(R.drawable.bg_pill);
            btn.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    isActive ? R.color.sr_teal : R.color.sr_surface_alt));
            btn.setStateListAnimator(null);
            btn.setAllCaps(false);
            btn.setTextSize(14f);
            btn.setTypeface(null, android.graphics.Typeface.BOLD);
            btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            btn.setPadding(dp(16), 0, dp(16), 0);
            btn.setMinHeight(0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(46)
            );
            if (i < presets.size() - 1) {
                lp.bottomMargin = dp(8);
            }
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> {
                WearProtocol.WhiteNoiseActionRequest req = new WearProtocol.WhiteNoiseActionRequest();
                req.action = WearProtocol.WN_ACTION_PLAY_PRESET;
                req.presetId = preset.id;
                SleepCommandController.CommandResult res = WhiteNoiseController.executeAction(this, req);
                if (res.ok) {
                    Toast.makeText(this, getString(R.string.toast_wn_preset, preset.name),
                            Toast.LENGTH_SHORT).show();
                } else if (!TextUtils.isEmpty(res.detail)) {
                    Toast.makeText(this, res.detail, Toast.LENGTH_SHORT).show();
                }
                schedulePostActionRefresh();
            });
            llWnPresets.addView(btn);
        }
    }

    private void renderCreateAlarmScreen(boolean wnInstalled) {
        String hourStr = String.format(Locale.US, "%02d", createHour);
        String minStr = String.format(Locale.US, "%02d", createMinute);
        String timeStr = hourStr + ":" + minStr;
        tvCreateHour.setText(hourStr);
        tvCreateMin.setText(minStr);

        long nowMs = System.currentTimeMillis();
        long nextMs = WearProtocol.computeNextAlarmMillis(createHour, createMinute, createDaysMask, nowMs);
        String durationStr = AlarmsAdapter.formatDuration(this, nextMs - nowMs);
        tvCreateRingPreview.setText(getString(R.string.create_ring_preview_fmt, timeStr, durationStr));
        btnCreateSave.setText(getString(R.string.btn_create_alarm_save_fmt, timeStr));

        styleDayBtn(btnDayMon, (createDaysMask & WearProtocol.BIT_MON) != 0);
        styleDayBtn(btnDayTue, (createDaysMask & WearProtocol.BIT_TUE) != 0);
        styleDayBtn(btnDayWed, (createDaysMask & WearProtocol.BIT_WED) != 0);
        styleDayBtn(btnDayThu, (createDaysMask & WearProtocol.BIT_THU) != 0);
        styleDayBtn(btnDayFri, (createDaysMask & WearProtocol.BIT_FRI) != 0);
        styleDayBtn(btnDaySat, (createDaysMask & WearProtocol.BIT_SAT) != 0);
        styleDayBtn(btnDaySun, (createDaysMask & WearProtocol.BIT_SUN) != 0);

        tvCreateLabelPreview.setText(getString(R.string.create_label_preview_fmt, createLabel));

        switchCreateStartWn.setVisibility(wnInstalled ? View.VISIBLE : View.GONE);
        switchCreateWnUntilAlarm.setVisibility(
                (wnInstalled && switchCreateStartWn.isChecked()) ? View.VISIBLE : View.GONE);
    }

    private void styleDayBtn(AppCompatButton btn, boolean active) {
        btn.setBackgroundTintList(ContextCompat.getColorStateList(this,
                active ? R.color.sr_primary : R.color.sr_surface_alt));
        btn.setTextColor(ContextCompat.getColor(this,
                active ? R.color.sr_text : R.color.sr_text_muted));
    }

    private void renderSettingsScreen(
            boolean sleepInstalled,
            String sleepVersion,
            boolean hasRead,
            boolean hasOverlay,
            boolean hasNotifAccess,
            WearProtocol.StatePayload wnState) {
        String watchName = WearDataLayerManager.getLastConnectedWatchName();
        long syncMs = prefs.getLastSyncMs();
        String syncTime = syncMs > 0
                ? java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new Date(syncMs))
                : getString(R.string.sync_never);
        if (!TextUtils.isEmpty(watchName)) {
            tvWatchStatus.setText(getString(R.string.status_watch_connected, watchName, syncTime));
            tvWatchStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_teal));
        } else {
            tvWatchStatus.setText(getString(R.string.status_watch_waiting, syncTime));
            tvWatchStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_text_muted));
        }

        tvSleepStatus.setText(sleepInstalled
                ? getString(R.string.status_sleep_installed, sleepVersion)
                : getString(R.string.status_sleep_missing));
        tvSleepStatus.setTextColor(ContextCompat.getColor(this,
                sleepInstalled ? R.color.sr_success : R.color.sr_danger));

        if (wnState.whiteNoiseInstalled) {
            String playback = wnState.whiteNoisePlaying
                    ? getString(R.string.status_white_noise_playing, wnState.whiteNoiseSummary)
                    : getString(R.string.status_white_noise_idle);
            tvWhiteNoiseStatus.setText(getString(
                    R.string.status_white_noise_installed, wnState.whiteNoiseVersion, playback));
            tvWhiteNoiseStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_success));
        } else {
            tvWhiteNoiseStatus.setText(R.string.status_white_noise_missing);
            tvWhiteNoiseStatus.setTextColor(ContextCompat.getColor(this, R.color.sr_text_muted));
        }

        tvReadPermStatus.setText(hasRead
                ? getString(R.string.status_perm_granted)
                : getString(R.string.status_perm_missing));
        tvReadPermStatus.setTextColor(ContextCompat.getColor(this,
                hasRead ? R.color.sr_success : R.color.sr_warn));
        btnGrantRead.setVisibility(hasRead ? View.GONE : View.VISIBLE);

        tvOverlayPermStatus.setText(hasOverlay
                ? getString(R.string.status_perm_granted)
                : getString(R.string.status_perm_overlay_missing));
        tvOverlayPermStatus.setTextColor(ContextCompat.getColor(this,
                hasOverlay ? R.color.sr_success : R.color.sr_warn));
        btnGrantOverlay.setVisibility(hasOverlay ? View.GONE : View.VISIBLE);

        tvNotifPermStatus.setText(hasNotifAccess
                ? getString(R.string.status_perm_granted)
                : getString(R.string.status_perm_notif_missing));
        tvNotifPermStatus.setTextColor(ContextCompat.getColor(this,
                hasNotifAccess ? R.color.sr_success : R.color.sr_warn));
        btnGrantNotifAccess.setVisibility(hasNotifAccess ? View.GONE : View.VISIBLE);

        renderNapPresetsEditor();
        renderSnoozeButtons();
        int extraMins = prefs.getSleepExtraMinutes();
        tvSleepExtraValue.setText(getString(
                extraMins > 0 ? R.string.sleep_extra_value_pos_fmt : R.string.sleep_extra_value_zero_fmt,
                extraMins));
    }

    private void renderNapPresetsEditor() {
        cgNapPresets.removeAllViews();
        List<Integer> presets = prefs.getNapPresets();
        for (Integer mins : presets) {
            final String key = "chip_" + mins;
            boolean armed = isTimerKeyArmed(key);
            Chip chip = new Chip(this);
            chip.setText(armed
                    ? buildInlineConfirmText(mins)
                    : getString(R.string.nap_preset_chip_fmt, mins));
            chip.setCloseIconVisible(presets.size() > 1);
            chip.setChipBackgroundColorResource(armed ? R.color.sr_success : R.color.sr_surface_alt);
            chip.setTextColor(ContextCompat.getColor(this, armed ? R.color.sr_bg : R.color.sr_text));
            chip.setCloseIconTintResource(armed ? R.color.sr_bg : R.color.sr_text_muted);
            chip.setOnCloseIconClickListener(v -> {
                clearArmedTimer(false);
                prefs.removeNapPreset(mins);
                refreshAndSync();
            });
            chip.setOnClickListener(v -> handleTwoTapTimerClick(key, mins, null));
            cgNapPresets.addView(chip);
        }
    }

    private void renderSnoozeButtons() {
        int active = prefs.getDefaultSnoozeMinutes();
        styleSnoozeBtn(btnSnooze5, active == 5);
        styleSnoozeBtn(btnSnooze10, active == 10);
        styleSnoozeBtn(btnSnooze15, active == 15);
    }

    private void styleSnoozeBtn(AppCompatButton btn, boolean selected) {
        btn.setBackgroundTintList(ContextCompat.getColorStateList(this,
                selected ? R.color.sr_primary : R.color.sr_surface_alt));
    }

    private void syncVolumeSeekBar(SeekBar seekBar, TextView label, int volumePercent) {
        label.setText(getString(R.string.label_phone_wn_volume_fmt, volumePercent));
        updatingVolumeSeek = true;
        seekBar.setProgress(volumePercent);
        updatingVolumeSeek = false;
    }

    private String formatWnTimerStatus(WearProtocol.StatePayload wnState) {
        if (wnState.whiteNoiseTimerActive && wnState.whiteNoiseTimerRemainingMs > 0) {
            int minsLeft = (int) Math.max(1, Math.ceil(wnState.whiteNoiseTimerRemainingMs / 60_000.0));
            long endMs = System.currentTimeMillis() + wnState.whiteNoiseTimerRemainingMs;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(endMs);
            String stopAt = String.format(Locale.US, "%02d:%02d",
                    cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
            return getString(R.string.wn_timer_active_fmt, minsLeft, stopAt);
        }
        return getString(R.string.wn_timer_off);
    }

    private static String formatClockAfterMinutes(int minutes) {
        Calendar target = Calendar.getInstance();
        target.add(Calendar.MINUTE, minutes);
        return String.format(Locale.US, "%02d:%02d",
                target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE));
    }

    private static WearProtocol.AlarmDto findFirstEnabledAlarm(List<WearProtocol.AlarmDto> alarms) {
        if (alarms == null) return null;
        for (WearProtocol.AlarmDto a : alarms) {
            if (a.enabled) return a;
        }
        return null;
    }

    private void showAlarmAliasDialog(WearProtocol.AlarmDto alarm) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        String current = prefs.getAlarmAliases().get(alarm.id);
        input.setText(current != null ? current : alarm.label);
        input.setHint(R.string.hint_alarm_alias);

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_alarm_alias_title)
                .setMessage(R.string.dialog_alarm_alias_note)
                .setView(input)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String val = input.getText() != null ? input.getText().toString().trim() : "";
                    prefs.setAlarmAlias(alarm.id, val);
                    refreshAndSync();
                })
                .setNeutralButton(R.string.btn_open_sleep_app, (d, w) -> openSleepApp())
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
