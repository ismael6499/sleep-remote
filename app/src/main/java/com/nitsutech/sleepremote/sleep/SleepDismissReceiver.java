package com.nitsutech.sleepremote.sleep;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.nitsutech.sleepremote.data.PrefsManager;
import com.nitsutech.sleepremote.wear.WearDataLayerManager;
import com.nitsutech.sleepremote.whitenoise.WhiteNoiseController;

/**
 * Stops White Noise playback when Sleep as Android broadcasts alarm dismissal.
 */
public class SleepDismissReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !SleepConstants.ACTION_ALARM_ALERT_DISMISS.equals(intent.getAction())) {
            return;
        }
        if (new PrefsManager(context).isStopWhiteNoiseOnDismiss()) {
            WhiteNoiseController.stopPlayback(context);
            WearDataLayerManager.syncStateDelayedAsync(context, 300);
        }
    }
}
