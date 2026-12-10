package com.nitsutech.sleepremote.sleep;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import com.nitsutech.sleepremote.R;
import com.nitsutech.sleepremote.wear.WearDataLayerManager;
import com.nitsutech.sleepremote.wear.WearProtocol;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Monitors Sleep as Android notifications (especially {@code beforeAlarmChannel} and {@code alarmChannel})
 * so SleepRemote can detect all active Dismiss notifications and simulate tapping any specific one.
 */
public class SleepNotificationListenerService extends NotificationListenerService {

    public static final String CHANNEL_BEFORE_ALARM = "beforeAlarmChannel";
    public static final String CHANNEL_ALARM = "alarmChannel";
    private static final String CHANNEL_SLEEP_TRACKING = "sleepTrackingChannel";

    public static class Snapshot {
        public final boolean available;
        public final String summaryText;
        public final String channelId;
        public final List<WearProtocol.SleepDismissNotifDto> items;

        public Snapshot(
                boolean available,
                String summaryText,
                String channelId,
                List<WearProtocol.SleepDismissNotifDto> items) {
            this.available = available;
            this.summaryText = summaryText != null ? summaryText : "";
            this.channelId = channelId != null ? channelId : "";
            this.items = items != null ? items : Collections.emptyList();
        }
    }

    private static volatile SleepNotificationListenerService activeInstance;
    private static volatile Snapshot cachedSnapshot =
            new Snapshot(false, "", "", Collections.emptyList());

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        activeInstance = this;
        refreshSnapshotAndSync(false);
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        if (activeInstance == this) {
            activeInstance = null;
        }
        cachedSnapshot = new Snapshot(false, "", "", Collections.emptyList());
    }

    @Override
    public void onDestroy() {
        if (activeInstance == this) {
            activeInstance = null;
        }
        super.onDestroy();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn != null && SleepConstants.SLEEP_PACKAGE.equals(sbn.getPackageName())) {
            refreshSnapshotAndSync(true);
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn != null && SleepConstants.SLEEP_PACKAGE.equals(sbn.getPackageName())) {
            refreshSnapshotAndSync(true);
        }
    }

    public static boolean isNotificationAccessEnabled(Context context) {
        ComponentName cn = new ComponentName(context, SleepNotificationListenerService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.isNotificationListenerAccessGranted(cn)) {
                return true;
            }
        }
        String enabled = Settings.Secure.getString(
                context.getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(enabled)) {
            return false;
        }
        return enabled.contains(cn.flattenToString()) || enabled.contains(cn.flattenToShortString());
    }

    public static Intent buildNotificationAccessSettingsIntent(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent detail = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
            detail.putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    new ComponentName(context, SleepNotificationListenerService.class).flattenToString()
            );
            if (detail.resolveActivity(context.getPackageManager()) != null) {
                return detail;
            }
        }
        return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
    }

    public static void ensureRebindIfGranted(Context context) {
        if (activeInstance == null && isNotificationAccessEnabled(context)) {
            try {
                requestRebind(new ComponentName(context, SleepNotificationListenerService.class));
            } catch (Exception ignored) {
            }
        }
    }

    public static Snapshot getLatestSnapshot(Context context) {
        if (!isNotificationAccessEnabled(context)) {
            cachedSnapshot = new Snapshot(false, "", "", Collections.emptyList());
            return cachedSnapshot;
        }
        SleepNotificationListenerService svc = activeInstance;
        if (svc != null) {
            svc.updateSnapshotFromActive();
        } else {
            ensureRebindIfGranted(context);
        }
        return cachedSnapshot;
    }

    public static SleepCommandController.CommandResult dismissSleepNotification(
            Context context, String targetNotifKey, String targetTimeHHmm, boolean preferBeforeAlarm) {
        if (!isNotificationAccessEnabled(context)) {
            return new SleepCommandController.CommandResult(
                    false, context.getString(R.string.err_notif_access_missing));
        }

        SleepNotificationListenerService svc = activeInstance;
        if (svc == null) {
            ensureRebindIfGranted(context);
            return new SleepCommandController.CommandResult(
                    false, context.getString(R.string.err_notif_listener_connecting));
        }

        List<DismissTarget> targets = svc.collectDismissTargets(preferBeforeAlarm);
        DismissTarget chosen = selectTarget(targets, targetNotifKey, targetTimeHHmm);
        if (chosen == null || chosen.action == null || chosen.action.actionIntent == null) {
            return new SleepCommandController.CommandResult(
                    false, context.getString(R.string.err_no_dismiss_notif_active));
        }

        try {
            sendActionPendingIntent(context, chosen.action.actionIntent);
            String detail = !TextUtils.isEmpty(chosen.summaryText)
                    ? context.getString(R.string.toast_notif_dismissed_fmt, chosen.summaryText)
                    : context.getString(R.string.toast_notif_dismissed);
            return new SleepCommandController.CommandResult(true, detail);
        } catch (PendingIntent.CanceledException e) {
            return new SleepCommandController.CommandResult(
                    false, context.getString(R.string.err_no_dismiss_notif_active));
        } catch (Exception e) {
            return new SleepCommandController.CommandResult(
                    false, e.getMessage() != null ? e.getMessage() : "Dismiss PendingIntent failed");
        }
    }

    public static void dismissAllRingingOrFirstUpcoming(
            Context context, String targetNotifKey, String targetTimeHHmm) {
        if (!isNotificationAccessEnabled(context)) return;
        SleepNotificationListenerService svc = activeInstance;
        if (svc == null) {
            ensureRebindIfGranted(context);
            return;
        }
        List<DismissTarget> targets = svc.collectDismissTargets(false);
        if (targets.isEmpty()) return;

        if (!TextUtils.isEmpty(targetNotifKey) || !TextUtils.isEmpty(targetTimeHHmm)) {
            DismissTarget specific = selectTarget(targets, targetNotifKey, targetTimeHHmm);
            if (specific != null && specific.action != null && specific.action.actionIntent != null) {
                try {
                    sendActionPendingIntent(context, specific.action.actionIntent);
                } catch (Exception ignored) {
                }
                return;
            }
        }

        boolean dismissedAlarmChannel = false;
        for (DismissTarget t : targets) {
            if (CHANNEL_ALARM.equals(t.channelId) && t.action != null && t.action.actionIntent != null) {
                try {
                    sendActionPendingIntent(context, t.action.actionIntent);
                    dismissedAlarmChannel = true;
                } catch (Exception ignored) {
                }
            }
        }
        if (!dismissedAlarmChannel) {
            DismissTarget first = targets.get(0);
            if (first.action != null && first.action.actionIntent != null) {
                try {
                    sendActionPendingIntent(context, first.action.actionIntent);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static DismissTarget selectTarget(
            List<DismissTarget> targets, String targetNotifKey, String targetTimeHHmm) {
        if (targets == null || targets.isEmpty()) return null;
        if (!TextUtils.isEmpty(targetNotifKey)) {
            for (DismissTarget t : targets) {
                if (targetNotifKey.equals(t.key)) {
                    return t;
                }
            }
        }
        if (!TextUtils.isEmpty(targetTimeHHmm)) {
            for (DismissTarget t : targets) {
                if (targetTimeHHmm.equals(t.timeHHmm)) {
                    return t;
                }
            }
        }
        return targets.get(0);
    }

    private static void sendActionPendingIntent(Context context, PendingIntent pi)
            throws PendingIntent.CanceledException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Bundle opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle();
            pi.send(context, 0, null, null, null, null, opts);
        } else {
            pi.send();
        }
    }

    private void refreshSnapshotAndSync(boolean delaySync) {
        updateSnapshotFromActive();
        if (delaySync) {
            WearDataLayerManager.syncStateDelayedAsync(this, 120);
        } else {
            WearDataLayerManager.syncStateAsync(this);
        }
    }

    private void updateSnapshotFromActive() {
        List<DismissTarget> targets = collectDismissTargets(true);
        if (targets.isEmpty()) {
            cachedSnapshot = new Snapshot(false, "", "", Collections.emptyList());
            return;
        }
        List<WearProtocol.SleepDismissNotifDto> dtos = new ArrayList<>();
        for (DismissTarget t : targets) {
            WearProtocol.SleepDismissNotifDto dto = new WearProtocol.SleepDismissNotifDto();
            dto.key = t.key;
            dto.summary = t.summaryText;
            dto.timeHHmm = t.timeHHmm;
            dto.channelId = t.channelId;
            dtos.add(dto);
        }
        DismissTarget first = targets.get(0);
        cachedSnapshot = new Snapshot(true, first.summaryText, first.channelId, dtos);
    }

    private List<DismissTarget> collectDismissTargets(boolean preferBeforeAlarm) {
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (Exception e) {
            return Collections.emptyList();
        }
        if (active == null || active.length == 0) {
            return Collections.emptyList();
        }

        List<DismissTarget> list = new ArrayList<>();
        for (StatusBarNotification sbn : active) {
            if (sbn == null || !SleepConstants.SLEEP_PACKAGE.equals(sbn.getPackageName())) {
                continue;
            }
            Notification notif = sbn.getNotification();
            if (notif == null || notif.actions == null || notif.actions.length == 0) {
                continue;
            }
            String channelId = notif.getChannelId() != null ? notif.getChannelId() : "";
            if (CHANNEL_SLEEP_TRACKING.equals(channelId)) {
                continue;
            }

            Notification.Action dismissAction = findDismissAction(notif, channelId);
            if (dismissAction == null || dismissAction.actionIntent == null) {
                continue;
            }

            String key = sbn.getKey() != null ? sbn.getKey() : "";
            String summary = extractSummary(notif);
            String timeHHmm = WearProtocol.extractTimeHHmm(summary);
            int priority = channelPriority(channelId, preferBeforeAlarm);
            list.add(new DismissTarget(key, dismissAction, summary, timeHHmm, channelId, priority, sbn.getPostTime()));
        }

        list.sort(Comparator
                .comparingInt((DismissTarget t) -> t.priority)
                .thenComparingLong(t -> t.postTime));
        return list;
    }

    private static int channelPriority(String channelId, boolean preferBeforeAlarm) {
        if (preferBeforeAlarm) {
            if (CHANNEL_BEFORE_ALARM.equals(channelId)) return 0;
            if (CHANNEL_ALARM.equals(channelId)) return 1;
            return 2;
        } else {
            if (CHANNEL_ALARM.equals(channelId)) return 0;
            if (CHANNEL_BEFORE_ALARM.equals(channelId)) return 1;
            return 2;
        }
    }

    private static Notification.Action findDismissAction(Notification notif, String channelId) {
        for (Notification.Action action : notif.actions) {
            if (action == null || action.actionIntent == null) continue;
            String title = action.title != null
                    ? action.title.toString().trim().toLowerCase(Locale.ROOT)
                    : "";
            if (isSnoozeLabel(title)) continue;
            if (isDismissLabel(title)) {
                return action;
            }
        }
        if (CHANNEL_BEFORE_ALARM.equals(channelId) && notif.actions.length == 1
                && notif.actions[0] != null && notif.actions[0].actionIntent != null) {
            return notif.actions[0];
        }
        return null;
    }

    private static boolean isDismissLabel(String lowerTitle) {
        return lowerTitle.contains("dismiss")
                || lowerTitle.contains("descartar")
                || lowerTitle.contains("skip")
                || lowerTitle.contains("omitir")
                || lowerTitle.contains("stop")
                || lowerTitle.contains("detener")
                || lowerTitle.contains("apagar");
    }

    private static boolean isSnoozeLabel(String lowerTitle) {
        return lowerTitle.contains("snooze")
                || lowerTitle.contains("posponer")
                || lowerTitle.contains("aplazar");
    }

    private static String extractSummary(Notification notif) {
        Bundle extras = notif.extras;
        if (extras == null) return "";
        CharSequence textCs = extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence titleCs = extras.getCharSequence(Notification.EXTRA_TITLE);
        String text = textCs != null ? textCs.toString().trim() : "";
        String title = titleCs != null ? titleCs.toString().trim() : "";
        if (!TextUtils.isEmpty(text)) {
            return text;
        }
        return title;
    }

    private static class DismissTarget {
        final String key;
        final Notification.Action action;
        final String summaryText;
        final String timeHHmm;
        final String channelId;
        final int priority;
        final long postTime;

        DismissTarget(
                String key,
                Notification.Action action,
                String summaryText,
                String timeHHmm,
                String channelId,
                int priority,
                long postTime) {
            this.key = key;
            this.action = action;
            this.summaryText = summaryText;
            this.timeHHmm = timeHHmm;
            this.channelId = channelId;
            this.priority = priority;
            this.postTime = postTime;
        }
    }
}
