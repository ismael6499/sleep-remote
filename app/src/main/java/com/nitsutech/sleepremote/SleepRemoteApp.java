package com.nitsutech.sleepremote;

import android.app.AlarmManager;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import com.nitsutech.sleepremote.data.PrefsManager;
import com.nitsutech.sleepremote.sleep.SleepAlarmRepository;
import com.nitsutech.sleepremote.sleep.SleepConstants;
import com.nitsutech.sleepremote.sleep.SleepDismissReceiver;
import com.nitsutech.sleepremote.wear.WearDataLayerManager;
import com.nitsutech.sleepremote.wear.WearProtocol;
import com.nitsutech.sleepremote.whitenoise.WhiteNoiseController;

import java.util.List;

/**
 * Application entry point that watches Sleep as Android's AlarmProvider for live changes.
 */
public class SleepRemoteApp extends Application {

    private boolean observerRegistered;
    private ContentObserver alarmObserver;
    private final SleepDismissReceiver dismissReceiver = new SleepDismissReceiver();
    private final BroadcastReceiver nextAlarmChangedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (checkDismissedAlarmFallback()) {
                WearDataLayerManager.syncStateDelayedAsync(SleepRemoteApp.this, 250);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        ContextCompat.registerReceiver(
                this,
                dismissReceiver,
                new IntentFilter(SleepConstants.ACTION_ALARM_ALERT_DISMISS),
                ContextCompat.RECEIVER_EXPORTED
        );
        ContextCompat.registerReceiver(
                this,
                nextAlarmChangedReceiver,
                new IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
        );
        tryRegisterAlarmObserver();
        WearDataLayerManager.syncStateAsync(this);
    }

    public void tryRegisterAlarmObserver() {
        if (observerRegistered || !SleepAlarmRepository.hasSleepReadPermission(this)) {
            return;
        }
        try {
            alarmObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    checkDismissedAlarmFallback();
                    WearDataLayerManager.syncStateDelayedAsync(SleepRemoteApp.this, 250);
                }
            };
            getContentResolver().registerContentObserver(
                    SleepConstants.ALARM_CONTENT_URI,
                    true,
                    alarmObserver
            );
            observerRegistered = true;
        } catch (SecurityException ignored) {
        }
    }

    private boolean checkDismissedAlarmFallback() {
        PrefsManager prefs = new PrefsManager(this);
        if (!prefs.isStopWhiteNoiseOnDismiss()) return false;

        long armedId = prefs.getArmedAlarmId();
        long armedTimeMs = prefs.getArmedAlarmTimeMs();
        if (armedId <= 0 || armedTimeMs <= 0) return false;

        long now = System.currentTimeMillis();
        if (now < armedTimeMs - 90_000L || now > armedTimeMs + 30 * 60_000L) {
            return false;
        }

        List<WearProtocol.AlarmDto> alarms = SleepAlarmRepository.loadAlarms(this);
        boolean stillPendingAtArmedTime = false;
        for (WearProtocol.AlarmDto alarm : alarms) {
            if (alarm.id == armedId && alarm.enabled && Math.abs(alarm.alarmTime - armedTimeMs) < 3_600_000L) {
                stillPendingAtArmedTime = true;
                break;
            }
        }
        if (!stillPendingAtArmedTime) {
            WhiteNoiseController.stopPlayback(this);
            prefs.setArmedNextAlarm(0L, 0L);
            return true;
        }
        return false;
    }
}
