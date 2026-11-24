package com.nitsutech.sleepremote.whitenoise;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.nitsutech.sleepremote.wear.WearDataLayerManager;

/**
 * Receives live playback/timer/preset broadcasts from White Noise and pushes
 * updated state to the paired Galaxy Watch.
 */
public class WhiteNoiseStateReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !WhiteNoiseController.ACTION_STATE_CHANGED.equals(intent.getAction())) {
            return;
        }
        WhiteNoiseController.saveBroadcastSnapshot(context, intent);
        WearDataLayerManager.syncStateAsync(context);
    }
}
