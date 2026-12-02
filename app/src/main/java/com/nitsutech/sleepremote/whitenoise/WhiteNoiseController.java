package com.nitsutech.sleepremote.whitenoise;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nitsutech.sleepremote.R;
import com.nitsutech.sleepremote.data.PrefsManager;
import com.nitsutech.sleepremote.sleep.SleepAlarmRepository;
import com.nitsutech.sleepremote.sleep.SleepCommandController;
import com.nitsutech.sleepremote.wear.WearProtocol;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * Queries installation/live state and dispatches playback commands to White Noise.
 */
public final class WhiteNoiseController {

    public static final String WHITE_NOISE_PACKAGE = "com.agustin.whitenoise";
    public static final String ACTION_STATE_CHANGED = "com.agustin.whitenoise.STATE_CHANGED";

    private static final Uri PROVIDER_URI = Uri.parse("content://com.agustin.whitenoise.control");
    private static final String METHOD_GET_STATE = "get_state";
    private static final String METHOD_COMMAND = "command";
    private static final String KEY_OK = "ok";
    private static final String KEY_NEEDS_FOREGROUND_LAUNCH = "needs_foreground_launch";
    private static final String KEY_PRESETS_JSON = "presets_json";

    private static final String TASKER_RECEIVER_CLASS = "com.agustin.whitenoise.receiver.TaskerReceiver";
    private static final String REMOTE_START_ACTIVITY = "com.agustin.whitenoise.receiver.RemoteStartActivity";

    private static final String ACTION_PLAY = "com.agustin.whitenoise.ACTION_PLAY";
    private static final String ACTION_PAUSE = "com.agustin.whitenoise.ACTION_PAUSE";
    private static final String ACTION_STOP = "com.agustin.whitenoise.ACTION_STOP";
    private static final String ACTION_TOGGLE = "com.agustin.whitenoise.ACTION_TOGGLE";
    private static final String ACTION_PLAY_PRESET = "com.agustin.whitenoise.ACTION_PLAY_PRESET";
    private static final String ACTION_SET_TIMER = "com.agustin.whitenoise.ACTION_SET_TIMER";
    private static final String ACTION_CANCEL_TIMER = "com.agustin.whitenoise.ACTION_CANCEL_TIMER";
    private static final String ACTION_SET_MASTER_VOLUME = "com.agustin.whitenoise.ACTION_SET_MASTER_VOLUME";
    private static final String ACTION_ADJUST_MASTER_VOLUME = "com.agustin.whitenoise.ACTION_ADJUST_MASTER_VOLUME";
    private static final String ACTION_SET_STOP_ON_DISMISS = "com.agustin.whitenoise.ACTION_SET_STOP_ON_DISMISS";

    private static final String EXTRA_PRESET = "preset";
    private static final String EXTRA_MINUTES = "minutes";
    private static final String EXTRA_VOLUME = "volume";
    private static final String EXTRA_DELTA = "delta";
    private static final String EXTRA_ENABLED = "enabled";

    private static final String PREFS_CACHE = "white_noise_cache";
    private static final String KEY_PLAYING = "is_playing";
    private static final String KEY_HAS_ACTIVE = "has_active_tracks";
    private static final String KEY_SUMMARY = "active_summary";
    private static final String KEY_PRESET_ID = "active_preset_id";
    private static final String KEY_TIMER_ACTIVE = "timer_active";
    private static final String KEY_TIMER_MS = "timer_ms";
    private static final String KEY_MASTER_VOLUME = "master_volume";

    private static final Gson GSON = new Gson();
    private static final Type PRESET_LIST_TYPE = new TypeToken<List<WearProtocol.WhiteNoisePresetDto>>() {
    }.getType();

    private WhiteNoiseController() {
    }

    public static boolean isInstalled(Context context) {
        return !TextUtils.isEmpty(getVersionName(context));
    }

    public static String getVersionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(WHITE_NOISE_PACKAGE, 0);
            return info != null && info.versionName != null ? info.versionName : "installed";
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    public static void saveBroadcastSnapshot(Context context, Intent intent) {
        if (intent == null) return;
        String presetId = intent.getStringExtra(KEY_PRESET_ID);
        if (!TextUtils.isEmpty(presetId)) {
            new PrefsManager(context).setLastWhiteNoisePresetId(presetId);
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_PLAYING, intent.getBooleanExtra(KEY_PLAYING, false))
                .putBoolean(KEY_HAS_ACTIVE, intent.getBooleanExtra(KEY_HAS_ACTIVE, false))
                .putString(KEY_SUMMARY, intent.getStringExtra(KEY_SUMMARY))
                .putString(KEY_PRESET_ID, presetId)
                .putBoolean(KEY_TIMER_ACTIVE, intent.getBooleanExtra(KEY_TIMER_ACTIVE, false))
                .putLong(KEY_TIMER_MS, intent.getLongExtra(KEY_TIMER_MS, 0L))
                .putInt(KEY_MASTER_VOLUME, intent.getIntExtra(KEY_MASTER_VOLUME, 100))
                .apply();
    }

    public static void populateState(Context context, WearProtocol.StatePayload state) {
        String version = getVersionName(context);
        state.whiteNoiseVersion = version;
        state.whiteNoiseInstalled = !TextUtils.isEmpty(version);
        if (!state.whiteNoiseInstalled) {
            state.whiteNoisePlaying = false;
            state.whiteNoiseHasActiveTracks = false;
            state.whiteNoiseSummary = "";
            state.whiteNoiseActivePresetId = "";
            state.whiteNoiseTimerActive = false;
            state.whiteNoiseTimerRemainingMs = 0L;
            state.whiteNoiseMasterVolume = 100;
            state.whiteNoisePresets = new ArrayList<>();
            return;
        }

        try {
            Bundle bundle = context.getContentResolver().call(PROVIDER_URI, METHOD_GET_STATE, null, null);
            if (bundle != null) {
                state.whiteNoisePlaying = bundle.getBoolean(KEY_PLAYING, false);
                state.whiteNoiseHasActiveTracks = bundle.getBoolean(KEY_HAS_ACTIVE, false);
                String summary = bundle.getString(KEY_SUMMARY, "");
                state.whiteNoiseSummary = summary != null ? summary : "";
                String presetId = bundle.getString(KEY_PRESET_ID, "");
                state.whiteNoiseActivePresetId = presetId != null ? presetId : "";
                if (!TextUtils.isEmpty(state.whiteNoiseActivePresetId)) {
                    new PrefsManager(context).setLastWhiteNoisePresetId(state.whiteNoiseActivePresetId);
                }
                state.whiteNoiseTimerActive = bundle.getBoolean(KEY_TIMER_ACTIVE, false);
                state.whiteNoiseTimerRemainingMs = bundle.getLong(KEY_TIMER_MS, 0L);
                state.whiteNoiseMasterVolume = getPhoneMediaVolumePercent(context);

                String presetsJson = bundle.getString(KEY_PRESETS_JSON, "");
                if (!TextUtils.isEmpty(presetsJson)) {
                    List<WearProtocol.WhiteNoisePresetDto> parsed = GSON.fromJson(presetsJson, PRESET_LIST_TYPE);
                    state.whiteNoisePresets = parsed != null ? parsed : buildFallbackPresets(context);
                } else {
                    state.whiteNoisePresets = buildFallbackPresets(context);
                }
                return;
            }
        } catch (Exception ignored) {
        }

        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE);
        state.whiteNoisePlaying = prefs.getBoolean(KEY_PLAYING, false);
        state.whiteNoiseHasActiveTracks = prefs.getBoolean(KEY_HAS_ACTIVE, false);
        String summary = prefs.getString(KEY_SUMMARY, "");
        state.whiteNoiseSummary = summary != null ? summary : "";
        String presetId = prefs.getString(KEY_PRESET_ID, "");
        state.whiteNoiseActivePresetId = presetId != null ? presetId : "";
        state.whiteNoiseTimerActive = prefs.getBoolean(KEY_TIMER_ACTIVE, false);
        state.whiteNoiseTimerRemainingMs = prefs.getLong(KEY_TIMER_MS, 0L);
        state.whiteNoiseMasterVolume = getPhoneMediaVolumePercent(context);
        state.whiteNoisePresets = buildFallbackPresets(context);
    }

    public static int getPhoneMediaVolumePercent(Context context) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return 100;
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int min = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? am.getStreamMinVolume(AudioManager.STREAM_MUSIC)
                : 0;
        if (max <= min) return 100;
        int current = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        return Math.max(0, Math.min(100, Math.round((current - min) * 100f / (max - min))));
    }

    private static boolean adjustPhoneMediaVolume(Context context, int deltaPercent) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return false;
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int min = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? am.getStreamMinVolume(AudioManager.STREAM_MUSIC)
                : 0;
        if (max <= min) return false;
        int current = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        int span = max - min;
        int steps = Math.max(1, Math.round(Math.abs(deltaPercent) * span / 100f));
        int next = deltaPercent >= 0
                ? Math.min(max, current + steps)
                : Math.max(min, current - steps);
        try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    private static boolean setPhoneMediaVolumePercent(Context context, int targetPercent) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return false;
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int min = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? am.getStreamMinVolume(AudioManager.STREAM_MUSIC)
                : 0;
        if (max <= min) return false;
        int clamped = Math.max(0, Math.min(100, targetPercent));
        int next = min + Math.round((clamped / 100f) * (max - min));
        try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    public static SleepCommandController.CommandResult stopPlayback(Context context) {
        WearProtocol.WhiteNoiseActionRequest req = new WearProtocol.WhiteNoiseActionRequest();
        req.action = WearProtocol.WN_ACTION_STOP;
        return executeAction(context, req);
    }

    public static void syncStopOnDismissToWhiteNoise(Context context, boolean enabled) {
        if (!isInstalled(context)) return;
        Bundle extras = new Bundle();
        extras.putBoolean(EXTRA_ENABLED, enabled);
        try {
            context.getContentResolver().call(PROVIDER_URI, METHOD_COMMAND, ACTION_SET_STOP_ON_DISMISS, extras);
        } catch (Exception ignored) {
        }
    }

    public static void startOrResumeForNap(Context context) {
        if (!isInstalled(context)) return;
        WearProtocol.StatePayload current = new WearProtocol.StatePayload();
        populateState(context, current);
        if (current.whiteNoisePlaying) {
            syncStopOnDismissToWhiteNoise(context, new PrefsManager(context).isStopWhiteNoiseOnDismiss());
            return;
        }
        WearProtocol.WhiteNoiseActionRequest req = new WearProtocol.WhiteNoiseActionRequest();
        if (current.whiteNoiseHasActiveTracks) {
            req.action = WearProtocol.WN_ACTION_PLAY;
        } else {
            req.action = WearProtocol.WN_ACTION_PLAY_PRESET;
            req.presetId = new PrefsManager(context).getLastWhiteNoisePresetId();
        }
        executeAction(context, req);
    }

    public static SleepCommandController.CommandResult executeAction(
            Context context, WearProtocol.WhiteNoiseActionRequest req) {
        if (WearProtocol.WN_ACTION_ADJUST_VOLUME.equals(req.action)) {
            boolean ok = adjustPhoneMediaVolume(context, req.delta);
            return new SleepCommandController.CommandResult(
                    ok, ok ? (getPhoneMediaVolumePercent(context) + "%") : "AudioManager failed");
        }
        if (WearProtocol.WN_ACTION_SET_VOLUME.equals(req.action)) {
            boolean ok = setPhoneMediaVolumePercent(context, req.volume);
            return new SleepCommandController.CommandResult(
                    ok, ok ? (getPhoneMediaVolumePercent(context) + "%") : "AudioManager failed");
        }
        if (WearProtocol.WN_ACTION_SET_STOP_ON_DISMISS.equals(req.action)) {
            new PrefsManager(context).setStopWhiteNoiseOnDismiss(req.enabled);
            syncStopOnDismissToWhiteNoise(context, req.enabled);
            return new SleepCommandController.CommandResult(true, req.enabled ? "ON" : "OFF");
        }
        if (WearProtocol.WN_ACTION_SET_AUTO_NAP.equals(req.action)) {
            new PrefsManager(context).setAutoWhiteNoiseOnNap(req.enabled);
            return new SleepCommandController.CommandResult(true, req.enabled ? "ON" : "OFF");
        }
        if (WearProtocol.WN_ACTION_START_FOR_NAP.equals(req.action)) {
            if (!isInstalled(context)) {
                return new SleepCommandController.CommandResult(
                        false, context.getString(R.string.err_white_noise_not_installed));
            }
            startOrResumeForNap(context);
            return new SleepCommandController.CommandResult(true, "OK");
        }

        if (!isInstalled(context)) {
            return new SleepCommandController.CommandResult(
                    false, context.getString(R.string.err_white_noise_not_installed));
        }

        if (WearProtocol.WN_ACTION_TIMER_NEXT_ALARM.equals(req.action)) {
            List<WearProtocol.AlarmDto> alarms = SleepAlarmRepository.loadAlarms(context);
            WearProtocol.AlarmDto nextEnabled = null;
            for (WearProtocol.AlarmDto a : alarms) {
                if (a.enabled) {
                    nextEnabled = a;
                    break;
                }
            }
            if (nextEnabled == null) {
                return new SleepCommandController.CommandResult(
                        false, context.getString(R.string.err_no_enabled_alarm));
            }
            long diffMs = nextEnabled.alarmTime - System.currentTimeMillis();
            int mins = (int) Math.max(1, Math.min(720, Math.round(diffMs / 60_000.0)));
            WearProtocol.WhiteNoiseActionRequest timerReq = new WearProtocol.WhiteNoiseActionRequest();
            timerReq.action = WearProtocol.WN_ACTION_SET_TIMER;
            timerReq.minutes = mins;
            return executeAction(context, timerReq);
        }

        if (WearProtocol.WN_ACTION_PLAY.equals(req.action)
                || WearProtocol.WN_ACTION_TOGGLE.equals(req.action)
                || WearProtocol.WN_ACTION_PLAY_PRESET.equals(req.action)) {
            syncStopOnDismissToWhiteNoise(context, new PrefsManager(context).isStopWhiteNoiseOnDismiss());
        }

        String wnAction = mapAction(req.action);
        if (wnAction == null) {
            return new SleepCommandController.CommandResult(false, "Unknown White Noise action: " + req.action);
        }

        Bundle extras = new Bundle();
        if (WearProtocol.WN_ACTION_PLAY_PRESET.equals(req.action) && !TextUtils.isEmpty(req.presetId)) {
            new PrefsManager(context).setLastWhiteNoisePresetId(req.presetId);
            extras.putString(EXTRA_PRESET, req.presetId);
        } else if (WearProtocol.WN_ACTION_SET_TIMER.equals(req.action)) {
            extras.putInt(EXTRA_MINUTES, Math.max(1, req.minutes));
        } else if (WearProtocol.WN_ACTION_SET_VOLUME.equals(req.action)) {
            extras.putInt(EXTRA_VOLUME, Math.max(0, Math.min(100, req.volume)));
        } else if (WearProtocol.WN_ACTION_ADJUST_VOLUME.equals(req.action)) {
            extras.putInt(EXTRA_DELTA, req.delta);
        }

        try {
            Bundle res = context.getContentResolver().call(PROVIDER_URI, METHOD_COMMAND, wnAction, extras);
            if (res != null) {
                if (res.getBoolean(KEY_OK, false)) {
                    return new SleepCommandController.CommandResult(true, req.action);
                }
                if (res.getBoolean(KEY_NEEDS_FOREGROUND_LAUNCH, false)) {
                    Intent trampoline = new Intent();
                    trampoline.setComponent(new ComponentName(WHITE_NOISE_PACKAGE, REMOTE_START_ACTIVITY));
                    trampoline.setAction(wnAction);
                    trampoline.putExtras(extras);
                    trampoline.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
                    context.startActivity(trampoline);
                    return new SleepCommandController.CommandResult(true, req.action);
                }
            }
        } catch (Exception ignored) {
        }

        try {
            Intent intent = new Intent(wnAction);
            intent.setComponent(new ComponentName(WHITE_NOISE_PACKAGE, TASKER_RECEIVER_CLASS));
            intent.putExtras(extras);
            context.sendBroadcast(intent);
            return new SleepCommandController.CommandResult(true, req.action);
        } catch (Exception e) {
            return new SleepCommandController.CommandResult(
                    false, e.getMessage() != null ? e.getMessage() : "White Noise dispatch failed");
        }
    }

    private static String mapAction(String action) {
        if (WearProtocol.WN_ACTION_PLAY.equals(action)) return ACTION_PLAY;
        if (WearProtocol.WN_ACTION_PAUSE.equals(action)) return ACTION_PAUSE;
        if (WearProtocol.WN_ACTION_STOP.equals(action)) return ACTION_STOP;
        if (WearProtocol.WN_ACTION_TOGGLE.equals(action)) return ACTION_TOGGLE;
        if (WearProtocol.WN_ACTION_PLAY_PRESET.equals(action)) return ACTION_PLAY_PRESET;
        if (WearProtocol.WN_ACTION_SET_TIMER.equals(action)) return ACTION_SET_TIMER;
        if (WearProtocol.WN_ACTION_CANCEL_TIMER.equals(action)) return ACTION_CANCEL_TIMER;
        if (WearProtocol.WN_ACTION_SET_VOLUME.equals(action)) return ACTION_SET_MASTER_VOLUME;
        if (WearProtocol.WN_ACTION_ADJUST_VOLUME.equals(action)) return ACTION_ADJUST_MASTER_VOLUME;
        return null;
    }

    private static List<WearProtocol.WhiteNoisePresetDto> buildFallbackPresets(Context context) {
        List<WearProtocol.WhiteNoisePresetDto> list = new ArrayList<>();
        addFallbackPreset(list, "sailing_on_sea", context.getString(R.string.wn_preset_sailing_on_sea));
        addFallbackPreset(list, "summer_night", context.getString(R.string.wn_preset_summer_night));
        addFallbackPreset(list, "in_forest", context.getString(R.string.wn_preset_in_forest));
        addFallbackPreset(list, "raining_frogs", context.getString(R.string.wn_preset_raining_frogs));
        addFallbackPreset(list, "rain", context.getString(R.string.wn_preset_rain));
        addFallbackPreset(list, "fireplace", context.getString(R.string.wn_preset_fireplace));
        addFallbackPreset(list, "wind_chimes", context.getString(R.string.wn_preset_wind_chimes));
        addFallbackPreset(list, "white_noise", context.getString(R.string.wn_preset_white_noise));
        addFallbackPreset(list, "pink_noise", context.getString(R.string.wn_preset_pink_noise));
        addFallbackPreset(list, "brown_noise", context.getString(R.string.wn_preset_brown_noise));
        addFallbackPreset(list, "sea_side", context.getString(R.string.wn_preset_sea_side));
        addFallbackPreset(list, "deep_focus", context.getString(R.string.wn_preset_deep_focus));
        addFallbackPreset(list, "lullaby", context.getString(R.string.wn_preset_lullaby));
        return list;
    }

    private static void addFallbackPreset(List<WearProtocol.WhiteNoisePresetDto> list, String id, String name) {
        WearProtocol.WhiteNoisePresetDto dto = new WearProtocol.WhiteNoisePresetDto();
        dto.id = id;
        dto.name = name;
        dto.custom = false;
        list.add(dto);
    }
}
