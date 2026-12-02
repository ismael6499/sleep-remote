package com.nitsutech.sleepremote.wear;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Caches synced phone state locally on the Watch for instant UI and Tile rendering.
 */
public class WatchPrefsManager {

    private static final String PREF_NAME = "sleep_remote_wear_prefs";
    private static final String KEY_STATE_JSON = "state_json";
    private static final String KEY_ALARM_TARGET_MODE = "alarm_target_mode";
    private static final String KEY_WATCH_ALARMS_JSON = "watch_alarms_json";
    private static final String KEY_NEXT_WATCH_ALARM_ID = "next_watch_alarm_id";
    private static final Gson GSON = new Gson();
    private static final Type WATCH_ALARM_LIST_TYPE =
            new TypeToken<List<WearProtocol.WatchAlarmDto>>() {
            }.getType();

    private final SharedPreferences prefs;

    public WatchPrefsManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveStateJson(String json) {
        if (json == null || json.isEmpty()) return;
        prefs.edit().putString(KEY_STATE_JSON, json).apply();
    }

    public void saveState(WearProtocol.StatePayload payload) {
        if (payload == null) return;
        saveStateJson(GSON.toJson(payload));
    }

    public WearProtocol.StatePayload getState() {
        String raw = prefs.getString(KEY_STATE_JSON, null);
        WearProtocol.StatePayload state = null;
        if (raw != null && !raw.isEmpty()) {
            try {
                state = GSON.fromJson(raw, WearProtocol.StatePayload.class);
            } catch (Exception ignored) {
            }
        }
        if (state == null) {
            state = new WearProtocol.StatePayload();
        }
        if (state.napPresets == null || state.napPresets.isEmpty()) {
            state.napPresets = Arrays.asList(20, 30, 45, 60, 90);
        }
        if (state.defaultSnoozeMinutes <= 0) {
            state.defaultSnoozeMinutes = 10;
        }
        return state;
    }

    public int getAlarmTargetMode() {
        int raw = prefs.getInt(KEY_ALARM_TARGET_MODE, WearProtocol.TARGET_WATCH_AND_PHONE);
        return WearProtocol.normalizeTargetMode(raw);
    }

    public void setAlarmTargetMode(int mode) {
        prefs.edit().putInt(KEY_ALARM_TARGET_MODE, WearProtocol.normalizeTargetMode(mode)).apply();
    }

    public List<WearProtocol.WatchAlarmDto> getWatchAlarms() {
        String raw = prefs.getString(KEY_WATCH_ALARMS_JSON, null);
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            List<WearProtocol.WatchAlarmDto> list = GSON.fromJson(raw, WATCH_ALARM_LIST_TYPE);
            return list != null ? list : new ArrayList<>();
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    public void saveWatchAlarms(List<WearProtocol.WatchAlarmDto> alarms) {
        prefs.edit()
                .putString(KEY_WATCH_ALARMS_JSON, GSON.toJson(alarms != null ? alarms : new ArrayList<>()))
                .apply();
    }

    public synchronized long nextWatchAlarmId() {
        long next = prefs.getLong(KEY_NEXT_WATCH_ALARM_ID, 1L);
        prefs.edit().putLong(KEY_NEXT_WATCH_ALARM_ID, next + 1L).apply();
        return next;
    }
}
