package com.nitsutech.sleepremote.alarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.nitsutech.sleepremote.ui.WearMainActivity;
import com.nitsutech.sleepremote.wear.WatchPrefsManager;
import com.nitsutech.sleepremote.wear.WearProtocol;

import java.util.Calendar;
import java.util.Iterator;
import java.util.List;

/**
 * Schedules, toggles, snoozes, and cancels local Wear OS alarms via AlarmManager.
 */
public final class WatchAlarmScheduler {

    public static final String ACTION_ALARM_TRIGGER = "com.nitsutech.sleepremote.WATCH_ALARM_TRIGGER";
    public static final String EXTRA_ALARM_ID = "watch_alarm_id";
    public static final String EXTRA_ALARM_LABEL = "watch_alarm_label";
    public static final String EXTRA_ALARM_HOUR = "watch_alarm_hour";
    public static final String EXTRA_ALARM_MINUTES = "watch_alarm_minutes";
    public static final String EXTRA_ALARM_VIBRATE = "watch_alarm_vibrate";
    public static final String EXTRA_ALARM_SOUND = "watch_alarm_sound";
    public static final String EXTRA_ALARM_LINKED = "watch_alarm_linked";
    public static final String EXTRA_IS_SNOOZE = "watch_alarm_is_snooze";

    private WatchAlarmScheduler() {
    }

    public static WearProtocol.WatchAlarmDto createAndSchedule(
            Context context,
            int hour,
            int minutes,
            int daysMask,
            boolean vibrate,
            boolean sound,
            boolean linkedToPhone,
            String label) {
        WatchPrefsManager prefs = new WatchPrefsManager(context);
        WearProtocol.WatchAlarmDto alarm = new WearProtocol.WatchAlarmDto();
        alarm.id = prefs.nextWatchAlarmId();
        alarm.hour = ((hour % 24) + 24) % 24;
        alarm.minutes = ((minutes % 60) + 60) % 60;
        alarm.daysOfWeek = daysMask;
        alarm.enabled = true;
        alarm.vibrate = vibrate;
        alarm.sound = sound;
        alarm.linkedToPhone = linkedToPhone;
        alarm.label = label != null ? label.trim() : "";

        List<WearProtocol.WatchAlarmDto> list = prefs.getWatchAlarms();
        list.add(alarm);
        prefs.saveWatchAlarms(list);
        schedule(context, alarm);
        return alarm;
    }

    public static WearProtocol.WatchAlarmDto createNapAndSchedule(
            Context context,
            int offsetMinutes,
            String label,
            boolean vibrate,
            boolean sound,
            boolean linkedToPhone) {
        int safeOffset = Math.max(1, Math.min(720, offsetMinutes));
        Calendar target = Calendar.getInstance();
        target.add(Calendar.MINUTE, safeOffset);
        return createAndSchedule(
                context,
                target.get(Calendar.HOUR_OF_DAY),
                target.get(Calendar.MINUTE),
                0,
                vibrate,
                sound,
                linkedToPhone,
                label
        );
    }

    public static void setEnabled(Context context, long alarmId, boolean enabled) {
        WatchPrefsManager prefs = new WatchPrefsManager(context);
        List<WearProtocol.WatchAlarmDto> list = prefs.getWatchAlarms();
        WearProtocol.WatchAlarmDto target = null;
        for (WearProtocol.WatchAlarmDto item : list) {
            if (item.id == alarmId) {
                item.enabled = enabled;
                target = item;
                break;
            }
        }
        prefs.saveWatchAlarms(list);
        if (target != null) {
            if (enabled) {
                schedule(context, target);
            } else {
                cancel(context, alarmId);
            }
        }
    }

    public static void deleteAlarm(Context context, long alarmId) {
        cancel(context, alarmId);
        WatchPrefsManager prefs = new WatchPrefsManager(context);
        List<WearProtocol.WatchAlarmDto> list = prefs.getWatchAlarms();
        Iterator<WearProtocol.WatchAlarmDto> it = list.iterator();
        while (it.hasNext()) {
            if (it.next().id == alarmId) {
                it.remove();
            }
        }
        prefs.saveWatchAlarms(list);
    }

    public static WearProtocol.WatchAlarmDto findById(Context context, long alarmId) {
        List<WearProtocol.WatchAlarmDto> list = new WatchPrefsManager(context).getWatchAlarms();
        for (WearProtocol.WatchAlarmDto item : list) {
            if (item.id == alarmId) {
                return item;
            }
        }
        return null;
    }

    public static void schedule(Context context, WearProtocol.WatchAlarmDto alarm) {
        if (alarm == null || !alarm.enabled) return;
        long triggerAtMs = WearProtocol.computeNextAlarmMillis(
                alarm.hour, alarm.minutes, alarm.daysOfWeek, System.currentTimeMillis());
        scheduleAtMillis(context, alarm, triggerAtMs, false);
    }

    public static void scheduleSnooze(Context context, WearProtocol.WatchAlarmDto alarm, int snoozeMinutes) {
        int safeSnooze = Math.max(1, Math.min(60, snoozeMinutes));
        long triggerAtMs = System.currentTimeMillis() + safeSnooze * 60_000L;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(triggerAtMs);

        WearProtocol.WatchAlarmDto snoozeDto = new WearProtocol.WatchAlarmDto();
        snoozeDto.id = alarm.id;
        snoozeDto.hour = cal.get(Calendar.HOUR_OF_DAY);
        snoozeDto.minutes = cal.get(Calendar.MINUTE);
        snoozeDto.daysOfWeek = 0;
        snoozeDto.enabled = true;
        snoozeDto.vibrate = alarm.vibrate;
        snoozeDto.sound = alarm.sound;
        snoozeDto.linkedToPhone = alarm.linkedToPhone;
        snoozeDto.label = alarm.label;
        scheduleAtMillis(context, snoozeDto, triggerAtMs, true);
    }

    public static void cancel(Context context, long alarmId) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.cancel(buildTriggerPendingIntent(context, alarmId, null, false));
        am.cancel(buildTriggerPendingIntent(context, alarmId, null, true));
    }

    public static void rescheduleAll(Context context) {
        List<WearProtocol.WatchAlarmDto> list = new WatchPrefsManager(context).getWatchAlarms();
        for (WearProtocol.WatchAlarmDto alarm : list) {
            if (alarm.enabled) {
                schedule(context, alarm);
            }
        }
    }

    public static WearProtocol.WatchAlarmDto findNextEnabledWatchAlarm(Context context, long nowMs) {
        List<WearProtocol.WatchAlarmDto> list = new WatchPrefsManager(context).getWatchAlarms();
        WearProtocol.WatchAlarmDto best = null;
        long bestMs = 0L;
        for (WearProtocol.WatchAlarmDto alarm : list) {
            if (!alarm.enabled) continue;
            long candidate = WearProtocol.computeNextAlarmMillis(
                    alarm.hour, alarm.minutes, alarm.daysOfWeek, nowMs);
            if (best == null || candidate < bestMs) {
                best = alarm;
                bestMs = candidate;
            }
        }
        return best;
    }

    private static void scheduleAtMillis(
            Context context, WearProtocol.WatchAlarmDto alarm, long triggerAtMs, boolean isSnooze) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        PendingIntent triggerPi = buildTriggerPendingIntent(context, alarm.id, alarm, isSnooze);
        Intent showIntent = new Intent(context, WearMainActivity.class);
        showIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent showPi = PendingIntent.getActivity(
                context,
                requestCodeFor(alarm.id, isSnooze) + 100_000,
                showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAtMs, showPi), triggerPi);
        } catch (SecurityException e) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, triggerPi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, triggerPi);
            }
        }
    }

    private static PendingIntent buildTriggerPendingIntent(
            Context context, long alarmId, WearProtocol.WatchAlarmDto alarm, boolean isSnooze) {
        Intent intent = new Intent(context, WatchAlarmReceiver.class);
        intent.setAction(ACTION_ALARM_TRIGGER);
        intent.putExtra(EXTRA_ALARM_ID, alarmId);
        intent.putExtra(EXTRA_IS_SNOOZE, isSnooze);
        if (alarm != null) {
            intent.putExtra(EXTRA_ALARM_LABEL, alarm.label);
            intent.putExtra(EXTRA_ALARM_HOUR, alarm.hour);
            intent.putExtra(EXTRA_ALARM_MINUTES, alarm.minutes);
            intent.putExtra(EXTRA_ALARM_VIBRATE, alarm.vibrate);
            intent.putExtra(EXTRA_ALARM_SOUND, alarm.sound);
            intent.putExtra(EXTRA_ALARM_LINKED, alarm.linkedToPhone);
        }
        return PendingIntent.getBroadcast(
                context,
                requestCodeFor(alarmId, isSnooze),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static int requestCodeFor(long alarmId, boolean isSnooze) {
        int base = (int) ((alarmId & 0x0FFFFFFFL) % 100_000L);
        return isSnooze ? 200_000 + base : 100_000 + base;
    }
}
