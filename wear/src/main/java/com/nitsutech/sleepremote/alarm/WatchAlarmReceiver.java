package com.nitsutech.sleepremote.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

import androidx.core.content.ContextCompat;

import com.nitsutech.sleepremote.service.WatchWearListenerService;
import com.nitsutech.sleepremote.wear.WatchPrefsManager;
import com.nitsutech.sleepremote.wear.WearProtocol;

import java.util.List;

/**
 * Receives scheduled Wear OS alarm triggers and starts WatchAlarmService.
 */
public class WatchAlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !WatchAlarmScheduler.ACTION_ALARM_TRIGGER.equals(intent.getAction())) {
            return;
        }

        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = pm != null
                ? pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sleepremote:WatchAlarmTrigger")
                : null;
        if (wl != null) {
            wl.acquire(10_000L);
        }

        try {
            long alarmId = intent.getLongExtra(WatchAlarmScheduler.EXTRA_ALARM_ID, -1L);
            boolean isSnooze = intent.getBooleanExtra(WatchAlarmScheduler.EXTRA_IS_SNOOZE, false);

            WatchPrefsManager prefs = new WatchPrefsManager(context);
            List<WearProtocol.WatchAlarmDto> list = prefs.getWatchAlarms();
            WearProtocol.WatchAlarmDto stored = null;
            for (WearProtocol.WatchAlarmDto item : list) {
                if (item.id == alarmId) {
                    stored = item;
                    break;
                }
            }

            if (stored != null && !isSnooze) {
                if (stored.daysOfWeek == 0) {
                    stored.enabled = false;
                    prefs.saveWatchAlarms(list);
                } else {
                    WatchAlarmScheduler.schedule(context, stored);
                }
                WatchWearListenerService.notifyStateRefreshed(context);
            }

            Intent svcIntent = new Intent(context, WatchAlarmService.class);
            svcIntent.setAction(WatchAlarmService.ACTION_START_RINGING);
            svcIntent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_ID, alarmId);
            svcIntent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_LABEL,
                    stored != null ? stored.label : intent.getStringExtra(WatchAlarmScheduler.EXTRA_ALARM_LABEL));
            svcIntent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_HOUR,
                    stored != null ? stored.hour : intent.getIntExtra(WatchAlarmScheduler.EXTRA_ALARM_HOUR, 0));
            svcIntent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_MINUTES,
                    stored != null ? stored.minutes : intent.getIntExtra(WatchAlarmScheduler.EXTRA_ALARM_MINUTES, 0));
            svcIntent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_VIBRATE,
                    stored != null ? stored.vibrate : intent.getBooleanExtra(WatchAlarmScheduler.EXTRA_ALARM_VIBRATE, true));
            svcIntent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_SOUND,
                    stored != null ? stored.sound : intent.getBooleanExtra(WatchAlarmScheduler.EXTRA_ALARM_SOUND, true));
            svcIntent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_LINKED,
                    stored != null ? stored.linkedToPhone : intent.getBooleanExtra(WatchAlarmScheduler.EXTRA_ALARM_LINKED, false));
            ContextCompat.startForegroundService(context, svcIntent);
        } finally {
            if (wl != null && wl.isHeld()) {
                wl.release();
            }
        }
    }
}
