package com.nitsutech.sleepremote.alarm;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.nitsutech.sleepremote.R;
import com.nitsutech.sleepremote.ui.WatchAlarmRingActivity;
import com.nitsutech.sleepremote.wear.WatchDataClient;
import com.nitsutech.sleepremote.wear.WatchPrefsManager;
import com.nitsutech.sleepremote.wear.WearProtocol;

import java.util.Locale;

/**
 * Foreground service that plays vibration and optional alarm sound on the Watch
 * and shows the full-screen Dismiss / Snooze UI.
 */
public class WatchAlarmService extends Service {

    public static final String ACTION_START_RINGING = "com.nitsutech.sleepremote.WATCH_ALARM_START";
    public static final String ACTION_SNOOZE = "com.nitsutech.sleepremote.WATCH_ALARM_SNOOZE";
    public static final String ACTION_DISMISS = "com.nitsutech.sleepremote.WATCH_ALARM_DISMISS";
    public static final String ACTION_ALARM_RING_FINISHED = "com.nitsutech.sleepremote.WATCH_ALARM_FINISHED";

    private static final String CHANNEL_ID = "sleepremote_watch_alarm";
    private static final int NOTIFICATION_ID = 4102;
    private static final long AUTO_TIMEOUT_MS = 10 * 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoTimeoutRunnable = this::handleDismiss;

    private static volatile boolean ringingActive = false;
    private static volatile long activeAlarmId = -1L;
    private static volatile int activeHour = 0;
    private static volatile int activeMinutes = 0;
    private static volatile String activeLabel = "";
    private static volatile boolean activeLinkedToPhone = false;

    private MediaPlayer mediaPlayer;
    private Vibrator vibrator;
    private PowerManager.WakeLock screenWakeLock;

    private long currentAlarmId = -1L;
    private int currentHour = 0;
    private int currentMinutes = 0;
    private String currentLabel = "";
    private boolean currentVibrate = true;
    private boolean currentSound = true;
    private boolean currentLinkedToPhone = false;

    public static boolean isRinging() {
        return ringingActive;
    }

    public static Intent buildActiveRingIntent(Context context) {
        Intent intent = new Intent(context, WatchAlarmRingActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_ID, activeAlarmId);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_HOUR, activeHour);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_MINUTES, activeMinutes);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_LABEL, activeLabel);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_LINKED, activeLinkedToPhone);
        return intent;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String action = intent.getAction();
        if (ACTION_DISMISS.equals(action)) {
            handleDismiss();
            return START_NOT_STICKY;
        }
        if (ACTION_SNOOZE.equals(action)) {
            handleSnooze();
            return START_NOT_STICKY;
        }

        currentAlarmId = intent.getLongExtra(WatchAlarmScheduler.EXTRA_ALARM_ID, -1L);
        currentHour = intent.getIntExtra(WatchAlarmScheduler.EXTRA_ALARM_HOUR, 0);
        currentMinutes = intent.getIntExtra(WatchAlarmScheduler.EXTRA_ALARM_MINUTES, 0);
        String lbl = intent.getStringExtra(WatchAlarmScheduler.EXTRA_ALARM_LABEL);
        currentLabel = !TextUtils.isEmpty(lbl) ? lbl : getString(R.string.default_watch_alarm_label);
        currentVibrate = intent.getBooleanExtra(WatchAlarmScheduler.EXTRA_ALARM_VIBRATE, true);
        currentSound = intent.getBooleanExtra(WatchAlarmScheduler.EXTRA_ALARM_SOUND, true);
        currentLinkedToPhone = intent.getBooleanExtra(WatchAlarmScheduler.EXTRA_ALARM_LINKED, false);

        ringingActive = true;
        activeAlarmId = currentAlarmId;
        activeHour = currentHour;
        activeMinutes = currentMinutes;
        activeLabel = currentLabel;
        activeLinkedToPhone = currentLinkedToPhone;

        wakeScreenBriefly();
        PendingIntent fullScreenPi = startForegroundAlarmNotification();
        stopAlertOutputs();
        if (currentVibrate) {
            startVibration();
        }
        if (currentSound) {
            startAlarmSound();
        }

        launchRingActivity(fullScreenPi);
        handler.removeCallbacks(autoTimeoutRunnable);
        handler.postDelayed(autoTimeoutRunnable, AUTO_TIMEOUT_MS);
        return START_NOT_STICKY;
    }

    @SuppressWarnings("deprecation")
    private void wakeScreenBriefly() {
        try {
            if (screenWakeLock != null && screenWakeLock.isHeld()) {
                screenWakeLock.release();
            }
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                screenWakeLock = pm.newWakeLock(
                        PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                                | PowerManager.ACQUIRE_CAUSES_WAKEUP
                                | PowerManager.ON_AFTER_RELEASE,
                        "sleepremote:WatchAlarmWake");
                screenWakeLock.acquire(15_000L);
            }
        } catch (Exception ignored) {
        }
    }

    private PendingIntent startForegroundAlarmNotification() {
        ensureNotificationChannel();

        Intent ringIntent = buildRingIntent();
        PendingIntent fullScreenPi = PendingIntent.getActivity(
                this,
                4103,
                ringIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        PendingIntent dismissPi = PendingIntent.getService(
                this,
                4104,
                new Intent(this, WatchAlarmService.class).setAction(ACTION_DISMISS),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        PendingIntent snoozePi = PendingIntent.getService(
                this,
                4105,
                new Intent(this, WatchAlarmService.class).setAction(ACTION_SNOOZE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String timeStr = String.format(Locale.US, "%02d:%02d", currentHour, currentMinutes);
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(timeStr + " · " + currentLabel)
                .setContentText(getString(R.string.wear_alarm_ringing_notif))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setFullScreenIntent(fullScreenPi, true)
                .setContentIntent(fullScreenPi)
                .addAction(0, getString(R.string.wear_ctrl_snooze), snoozePi)
                .addAction(0, getString(R.string.wear_btn_dismiss), dismissPi)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        return fullScreenPi;
    }

    private void ensureNotificationChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel existing = nm.getNotificationChannel(CHANNEL_ID);
        if (existing != null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wear_alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(getString(R.string.wear_alarm_channel_desc));
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        channel.setBypassDnd(true);
        nm.createNotificationChannel(channel);
    }

    private void launchRingActivity(PendingIntent fullScreenPi) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ActivityOptions options = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                fullScreenPi.send(this, 0, null, null, null, null, options.toBundle());
            } else {
                startActivity(buildRingIntent());
            }
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(buildRingIntent());
        } catch (Exception ignored) {
        }
    }

    private Intent buildRingIntent() {
        Intent intent = new Intent(this, WatchAlarmRingActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_ID, currentAlarmId);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_HOUR, currentHour);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_MINUTES, currentMinutes);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_LABEL, currentLabel);
        intent.putExtra(WatchAlarmScheduler.EXTRA_ALARM_LINKED, currentLinkedToPhone);
        return intent;
    }

    private void startVibration() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            vibrator = vm != null ? vm.getDefaultVibrator() : null;
        } else {
            vibrator = getSystemService(Vibrator.class);
        }
        if (vibrator == null || !vibrator.hasVibrator()) return;

        VibrationEffect effect = VibrationEffect.createWaveform(new long[]{0, 600, 350, 600, 500}, 0);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            VibrationAttributes attrs = new VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build();
            vibrator.vibrate(effect, attrs);
        } else {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            vibrator.vibrate(effect, attrs);
        }
    }

    private void startAlarmSound() {
        Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (uri == null) {
            uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        if (uri == null) {
            uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        }
        if (uri == null) return;

        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mediaPlayer.setDataSource(this, uri);
            mediaPlayer.setLooping(true);
            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (Exception e) {
            releaseMediaPlayer();
        }
    }

    private void handleSnooze() {
        handler.removeCallbacks(autoTimeoutRunnable);
        stopAlertOutputs();

        WatchPrefsManager prefs = new WatchPrefsManager(this);
        WearProtocol.StatePayload state = prefs.getState();
        int snoozeMins = state.defaultSnoozeMinutes > 0 ? state.defaultSnoozeMinutes : 10;

        WearProtocol.WatchAlarmDto dto = WatchAlarmScheduler.findById(this, currentAlarmId);
        if (dto == null) {
            dto = new WearProtocol.WatchAlarmDto();
            dto.id = currentAlarmId;
            dto.hour = currentHour;
            dto.minutes = currentMinutes;
            dto.label = currentLabel;
            dto.vibrate = currentVibrate;
            dto.sound = currentSound;
            dto.linkedToPhone = currentLinkedToPhone;
        }
        WatchAlarmScheduler.scheduleSnooze(this, dto, snoozeMins);
        if (currentLinkedToPhone) {
            WatchDataClient.sendSleepAction(this, WearProtocol.ACTION_SNOOZE, snoozeMins);
        }

        finishRinging();
    }

    private void handleDismiss() {
        handler.removeCallbacks(autoTimeoutRunnable);
        stopAlertOutputs();

        WatchPrefsManager prefs = new WatchPrefsManager(this);
        WearProtocol.StatePayload state = prefs.getState();
        if (currentLinkedToPhone) {
            WatchDataClient.sendSleepAction(this, WearProtocol.ACTION_DISMISS, state.defaultSnoozeMinutes);
        } else if (state.stopWhiteNoiseOnDismiss && state.whiteNoiseInstalled) {
            WatchDataClient.sendWhiteNoiseSimple(this, WearProtocol.WN_ACTION_STOP);
        }

        finishRinging();
    }

    private void finishRinging() {
        ringingActive = false;
        Intent done = new Intent(ACTION_ALARM_RING_FINISHED);
        done.setPackage(getPackageName());
        sendBroadcast(done);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void stopAlertOutputs() {
        if (vibrator != null) {
            try {
                vibrator.cancel();
            } catch (Exception ignored) {
            }
        }
        if (screenWakeLock != null && screenWakeLock.isHeld()) {
            try {
                screenWakeLock.release();
            } catch (Exception ignored) {
            }
        }
        releaseMediaPlayer();
    }

    private void releaseMediaPlayer() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
    }

    @Override
    public void onDestroy() {
        ringingActive = false;
        handler.removeCallbacks(autoTimeoutRunnable);
        stopAlertOutputs();
        super.onDestroy();
    }
}
