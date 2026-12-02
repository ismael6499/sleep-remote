package com.nitsutech.sleepremote.ui;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import com.nitsutech.sleepremote.R;
import com.nitsutech.sleepremote.alarm.WatchAlarmScheduler;
import com.nitsutech.sleepremote.alarm.WatchAlarmService;
import com.nitsutech.sleepremote.wear.WatchHapticHelper;
import com.nitsutech.sleepremote.wear.WatchPrefsManager;
import com.nitsutech.sleepremote.wear.WearProtocol;

import java.util.Locale;

/**
 * Full-screen Wear OS ringing UI for local Watch alarms with Snooze and Dismiss actions.
 */
public class WatchAlarmRingActivity extends AppCompatActivity {

    private TextView tvRingTime;
    private TextView tvRingLabel;
    private Button btnRingSnooze;
    private Button btnRingDismiss;

    private final BroadcastReceiver finishedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON);

        setContentView(R.layout.activity_watch_alarm_ring);

        tvRingTime = findViewById(R.id.tv_ring_time);
        tvRingLabel = findViewById(R.id.tv_ring_label);
        btnRingSnooze = findViewById(R.id.btn_ring_snooze);
        btnRingDismiss = findViewById(R.id.btn_ring_dismiss);

        bindAlarmData(getIntent());

        btnRingDismiss.setOnClickListener(v -> {
            WatchHapticHelper.pulseConfirm(this);
            sendServiceAction(WatchAlarmService.ACTION_DISMISS);
            finish();
        });

        btnRingSnooze.setOnClickListener(v -> {
            WatchHapticHelper.pulseTap(this);
            sendServiceAction(WatchAlarmService.ACTION_SNOOZE);
            finish();
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                sendServiceAction(WatchAlarmService.ACTION_SNOOZE);
                finish();
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        bindAlarmData(intent);
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(WatchAlarmService.ACTION_ALARM_RING_FINISHED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(finishedReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(finishedReceiver, filter);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(finishedReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void bindAlarmData(Intent intent) {
        if (intent == null) return;
        int hour = intent.getIntExtra(WatchAlarmScheduler.EXTRA_ALARM_HOUR, 0);
        int minutes = intent.getIntExtra(WatchAlarmScheduler.EXTRA_ALARM_MINUTES, 0);
        String label = intent.getStringExtra(WatchAlarmScheduler.EXTRA_ALARM_LABEL);
        if (TextUtils.isEmpty(label)) {
            label = getString(R.string.default_watch_alarm_label);
        }
        tvRingTime.setText(String.format(Locale.US, "%02d:%02d", hour, minutes));
        tvRingLabel.setText(label);

        WearProtocol.StatePayload state = new WatchPrefsManager(this).getState();
        int snoozeMins = state.defaultSnoozeMinutes > 0 ? state.defaultSnoozeMinutes : 10;
        btnRingSnooze.setText(getString(R.string.wear_ctrl_snooze_fmt, snoozeMins));
    }

    private void sendServiceAction(String action) {
        Intent svc = new Intent(this, WatchAlarmService.class);
        svc.setAction(action);
        startService(svc);
    }
}
