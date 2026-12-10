package com.nitsutech.sleepremote.wear;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared Wearable Data Layer contract between Phone (:app) and Galaxy Watch (:wear).
 */
public final class WearProtocol {

    private WearProtocol() {
    }

    public static final String PATH_STATE_DATA = "/sleepremote/state";
    public static final String PATH_SYNC_MSG = "/sleepremote/sync_state";
    public static final String PATH_ACTION_RESULT = "/sleepremote/action_result";

    public static final String PATH_REQUEST_SYNC = "/sleepremote/request_sync";
    public static final String PATH_TOGGLE_ALARM = "/sleepremote/toggle_alarm";
    public static final String PATH_CREATE_ALARM = "/sleepremote/create_alarm";
    public static final String PATH_CREATE_NAP = "/sleepremote/create_nap";
    public static final String PATH_SLEEP_ACTION = "/sleepremote/sleep_action";
    public static final String PATH_WHITE_NOISE_ACTION = "/sleepremote/wn_action";

    public static final String ACTION_START_TRACK = "START_TRACK";
    public static final String ACTION_START_IDEAL = "START_IDEAL";
    public static final String ACTION_STOP_TRACK = "STOP_TRACK";
    public static final String ACTION_SNOOZE = "SNOOZE";
    public static final String ACTION_SKIP_NEXT = "SKIP_NEXT";
    public static final String ACTION_DISMISS = "DISMISS";
    public static final String ACTION_DISMISS_NOTIF = "DISMISS_NOTIF";
    public static final String ACTION_STOP_NOISE_AND_ALARM = "STOP_NOISE_AND_ALARM";

    public static final String WN_ACTION_PLAY = "WN_PLAY";
    public static final String WN_ACTION_PAUSE = "WN_PAUSE";
    public static final String WN_ACTION_STOP = "WN_STOP";
    public static final String WN_ACTION_TOGGLE = "WN_TOGGLE";
    public static final String WN_ACTION_PLAY_PRESET = "WN_PLAY_PRESET";
    public static final String WN_ACTION_SET_TIMER = "WN_SET_TIMER";
    public static final String WN_ACTION_CANCEL_TIMER = "WN_CANCEL_TIMER";
    public static final String WN_ACTION_SET_VOLUME = "WN_SET_VOLUME";
    public static final String WN_ACTION_ADJUST_VOLUME = "WN_ADJUST_VOLUME";
    public static final String WN_ACTION_TIMER_NEXT_ALARM = "WN_TIMER_NEXT_ALARM";
    public static final String WN_ACTION_SET_STOP_ON_DISMISS = "WN_SET_STOP_ON_DISMISS";
    public static final String WN_ACTION_SET_AUTO_NAP = "WN_SET_AUTO_NAP";
    public static final String WN_ACTION_START_FOR_NAP = "WN_START_FOR_NAP";

    public static final int TARGET_WATCH_ONLY = 0;
    public static final int TARGET_WATCH_AND_PHONE = 1;
    public static final int TARGET_PHONE_ONLY = 2;

    public static int normalizeTargetMode(int mode) {
        if (mode == TARGET_WATCH_ONLY || mode == TARGET_WATCH_AND_PHONE || mode == TARGET_PHONE_ONLY) {
            return mode;
        }
        return TARGET_WATCH_AND_PHONE;
    }

    public static int computeEffectiveSleepTimerMinutes(int requestedMinutes, int extraMinutes) {
        int safeReq = Math.max(1, Math.min(720, requestedMinutes));
        int safeExtra = Math.max(0, Math.min(30, extraMinutes));
        return safeReq + safeExtra;
    }

    public static final int BIT_MON = 1;
    public static final int BIT_TUE = 2;
    public static final int BIT_WED = 4;
    public static final int BIT_THU = 8;
    public static final int BIT_FRI = 16;
    public static final int BIT_SAT = 32;
    public static final int BIT_SUN = 64;

    public static final String EXTRA_STATE_JSON = "state_json";
    public static final String EXTRA_TS = "ts";

    public static class AlarmDto {
        public long id;
        public int hour;
        public int minutes;
        public int daysOfWeek;
        public boolean enabled;
        public String label = "";
        public long alarmTime;
        public int smartPeriodMinutes;
    }

    public static class WatchAlarmDto {
        public long id;
        public int hour;
        public int minutes;
        public int daysOfWeek;
        public boolean enabled = true;
        public boolean vibrate = true;
        public boolean sound = true;
        public boolean linkedToPhone;
        public String label = "";
    }

    public static class SleepDismissNotifDto {
        public String key = "";
        public String summary = "";
        public String timeHHmm = "";
        public String channelId = "";
    }

    public static class StatePayload {
        public List<AlarmDto> alarms = new ArrayList<>();
        public List<Integer> napPresets = new ArrayList<>();
        public Map<Long, String> alarmAliases = new HashMap<>();
        public int defaultSnoozeMinutes = 10;
        public int sleepExtraMinutes = 1;
        public boolean sleepInstalled;
        public String sleepVersion = "";
        public boolean readPermissionGranted;
        public boolean overlayPermissionGranted;
        public boolean trackingActive;
        public long syncedAtMs;
        public String phoneName = "";

        public boolean whiteNoiseInstalled;
        public String whiteNoiseVersion = "";
        public boolean whiteNoisePlaying;
        public boolean whiteNoiseHasActiveTracks;
        public String whiteNoiseSummary = "";
        public String whiteNoiseActivePresetId = "";
        public boolean whiteNoiseTimerActive;
        public long whiteNoiseTimerRemainingMs;
        public int whiteNoiseMasterVolume = 100;
        public boolean stopWhiteNoiseOnDismiss;
        public boolean autoWhiteNoiseOnNap;
        public String lastWhiteNoisePresetId = "sailing_on_sea";
        public long nextAlarmTimeMs;
        public String nextAlarmLabel = "";
        public boolean notificationAccessGranted;
        public boolean sleepDismissNotifAvailable;
        public String sleepDismissNotifText = "";
        public List<SleepDismissNotifDto> sleepDismissNotifs = new ArrayList<>();
        public List<WhiteNoisePresetDto> whiteNoisePresets = new ArrayList<>();
    }

    public static class WhiteNoisePresetDto {
        public String id = "";
        public String name = "";
        public boolean custom;
    }

    public static class WhiteNoiseActionRequest {
        public String action = "";
        public String presetId = "";
        public int minutes;
        public int volume;
        public int delta;
        public boolean enabled;
    }

    public static class ToggleAlarmRequest {
        public long id;
        public String label = "";
        public boolean enabled;
    }

    public static class CreateAlarmRequest {
        public int hour;
        public int minutes;
        public String label = "";
        public int daysOfWeekMask;
        public boolean vibrate = true;
    }

    public static class CreateNapRequest {
        public int minutes;
        public String label = "";
        public boolean withWhiteNoise;
    }

    public static class SleepActionRequest {
        public String action = "";
        public int snoozeMinutes = 10;
        public String targetNotifKey = "";
        public String targetTimeHHmm = "";
    }

    public static class ActionResultPayload {
        public boolean ok;
        public String action = "";
        public String detail = "";
    }

    public static ArrayList<Integer> toCalendarDays(int mask) {
        ArrayList<Integer> days = new ArrayList<>();
        if ((mask & BIT_MON) != 0) days.add(Calendar.MONDAY);
        if ((mask & BIT_TUE) != 0) days.add(Calendar.TUESDAY);
        if ((mask & BIT_WED) != 0) days.add(Calendar.WEDNESDAY);
        if ((mask & BIT_THU) != 0) days.add(Calendar.THURSDAY);
        if ((mask & BIT_FRI) != 0) days.add(Calendar.FRIDAY);
        if ((mask & BIT_SAT) != 0) days.add(Calendar.SATURDAY);
        if ((mask & BIT_SUN) != 0) days.add(Calendar.SUNDAY);
        return days;
    }

    /**
     * Computes the next trigger epoch millis for an alarm so alarms sort identically
     * to Sleep as Android (soonest upcoming occurrence first).
     */
    public static long computeNextAlarmMillis(int hour, int minutes, int daysOfWeekMask, long nowMs) {
        Calendar candidate = Calendar.getInstance();
        candidate.setTimeInMillis(nowMs);
        candidate.set(Calendar.HOUR_OF_DAY, hour);
        candidate.set(Calendar.MINUTE, minutes);
        candidate.set(Calendar.SECOND, 0);
        candidate.set(Calendar.MILLISECOND, 0);

        if (daysOfWeekMask == 0) {
            if (candidate.getTimeInMillis() <= nowMs) {
                candidate.add(Calendar.DAY_OF_YEAR, 1);
            }
            return candidate.getTimeInMillis();
        }

        for (int offset = 0; offset <= 7; offset++) {
            Calendar check = (Calendar) candidate.clone();
            check.add(Calendar.DAY_OF_YEAR, offset);
            int bit = calendarDayToBit(check.get(Calendar.DAY_OF_WEEK));
            if ((daysOfWeekMask & bit) != 0 && check.getTimeInMillis() > nowMs) {
                return check.getTimeInMillis();
            }
        }
        return candidate.getTimeInMillis();
    }

    private static final Pattern TIME_HHMM_PATTERN =
            Pattern.compile("\\b(\\d{1,2}):(\\d{2})(?:\\s*([aApP])\\.?\\s*[mM]\\.?)?\\b");

    public static String extractTimeHHmm(String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher m = TIME_HHMM_PATTERN.matcher(text);
        if (!m.find()) return "";
        try {
            int hour = Integer.parseInt(m.group(1));
            int minute = Integer.parseInt(m.group(2));
            String ampm = m.group(3);
            if (ampm != null) {
                if ("p".equalsIgnoreCase(ampm) && hour < 12) {
                    hour += 12;
                } else if ("a".equalsIgnoreCase(ampm) && hour == 12) {
                    hour = 0;
                }
            }
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
                return "";
            }
            return String.format(Locale.US, "%02d:%02d", hour, minute);
        } catch (NumberFormatException e) {
            return "";
        }
    }

    private static int calendarDayToBit(int calendarDayOfWeek) {
        switch (calendarDayOfWeek) {
            case Calendar.MONDAY:
                return BIT_MON;
            case Calendar.TUESDAY:
                return BIT_TUE;
            case Calendar.WEDNESDAY:
                return BIT_WED;
            case Calendar.THURSDAY:
                return BIT_THU;
            case Calendar.FRIDAY:
                return BIT_FRI;
            case Calendar.SATURDAY:
                return BIT_SAT;
            case Calendar.SUNDAY:
                return BIT_SUN;
            default:
                return 0;
        }
    }
}
