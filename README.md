# SleepRemote

Native **Android + Wear OS** remote controller for **Sleep as Android** (`com.urbandroid.sleep`), built in **Java 17** with bi-directional **Play Services Wearable Data Layer** sync and a native **Wear OS Tile**.

## Features

### Watch (`:wear`)
- **Live Alarm List**: Reads alarms from Sleep as Android on the phone, sorted chronologically by next trigger time (enabled first, disabled at the bottom), alongside local Watch-only / Watch+Phone alarms with toggle and delete controls.
- **Alarm Target Selector (`Watch` / `Both` / `Phone`)**: Persistent 3-way target toggle on New Alarm, Quick Naps, and the Wear OS Tile to schedule alarms locally on the watch (`AlarmManager` + full-screen Snooze/Dismiss ringing UI with vibration and optional watch alarm sound), on Sleep as Android on the phone, or coordinated on both.
- **1-Tap Alarm Toggle**: Enables or disables any alarm remotely via `ALARM_STATE_CHANGE` (supporting both labeled alarms and unlabeled alarms via `alarm_id`, with local display aliases).
- **Alarm Creator with Horizontal Slide Wheels**: Custom `HorizontalWheelView` slide pickers (`00–23` hours, `00–59` minutes) for left/right time selection without blocking vertical scrolling, live current-time clock (`Now: HH:mm`) on Home and New Alarm, optional repeat days, preset/custom labels (auto-tagged with unique `#ID`), vibration toggle, and optional watch sound toggle.
- **Quick Nap Presets**: 1-tap configurable nap buttons (e.g. `+20m`, `+30m`, `+45m`, `+60m`, `+90m`) with live wake-up time preview, custom nap duration wheel, and optional White Noise auto-start.
- **Sleep Tracking & Alarm Controls**: Start Tracking, Start with Ideal Alarm, Stop Tracking, Snooze, Skip Next Alarm, and Dismiss Alarm.
- **Native Wear OS Tile**: Quick-access Tile for 1-tap naps, tracking toggle, skip next alarm, and launching the app.
- **Wear Navigation**: `windowSwipeToDismiss=false`, `SwipeDismissFrameLayout` only on root, physical rotating bezel scrolling, and full screen back-stack.

### Phone Companion (`:app`)
- **Watch-Adapted Mobile Dashboard**: Bottom-navigated mobile interface (`Home`, `Alarms`, `Timers`, `Noise`) with live clock (`Now: HH:mm`), Next Alarm hero card with countdown, live White Noise mini-player, and full Sleep Controls (`Start Tracking`, `Ideal Alarm`, `Stop Tracking`, `Snooze`, `Skip Next`, `Dismiss`).
- **Alarm Creator & Quick Timers with Exact Ring Time**: Dedicated `New Alarm` screen (repeat days, labels, vibration, optional White Noise auto-start & fade-out at alarm time) and `Timers` tab with 1-tap presets + custom timer picker that always display both duration and exact clock ring time (`+25 min → HH:mm`).
- **Full White Noise Remote**: Play/Pause/Stop, media volume slider, preset browser, `Stop on alarm dismiss` toggle, and auto fade-out timers (`15m`–`90m` with exact stop times + `Use next alarm`).
- **Dedicated Watch Settings Section**: Separate `Watch Settings` screen (with `OnBackPressedDispatcher` back-stack) housing Watch connection/sync, Sleep as Android & White Noise install checks, `com.urbandroid.sleep.READ` and `SYSTEM_ALERT_WINDOW` permissions, Intent API setup guide, configurable Watch timer presets, and default snooze duration.
- **Full Localization**: English default (`values/strings.xml`) and Spanish (`values-es/strings.xml`) with zero hardcoded layout strings.

## Architecture

```text
+---------------------------+        Wearable Data Layer        +---------------------------+
|   Wear OS Watch (:wear)   | <==============================> |    Android Phone (:app)   |
|                           |   DataClient (/sleepremote/state) |                           |
| - WearMainActivity        |   MessageClient (RPC commands)    | - MainActivity            |
| - SleepRemoteTileService  |                                   | - PhoneWearListenerService|
| - WatchWearListenerService|                                   | - SleepAlarmRepository    |
+---------------------------+                                   | - SleepCommandController  |
                                                                +-------------+-------------+
                                                                              |
                                                           ContentProvider + Intent API
                                                                              v
                                                                +---------------------------+
                                                                |  Sleep as Android         |
                                                                |  (com.urbandroid.sleep)   |
                                                                +---------------------------+
```

## Setup

1. Install `:app` on your Android phone and `:wear` on your Wear OS watch (both share `applicationId = "com.nitsutech.sleepremote"`).
2. Open **Sleep as Android** → **Settings** → **Services** → **Automation** → enable **Intent API**.
3. Open **SleepRemote** on the phone and grant:
   - `com.urbandroid.sleep.READ` (to sync your alarms)
   - **Display over other apps** (`SYSTEM_ALERT_WINDOW`, required on Android 10+ for silent background alarm creation from the Watch)
4. Add the **SleepRemote** Tile on your watch for one-turn quick controls.

## Verification

```bash
# Virtual DOM XML & EN/ES i18n parity audit
node test-ui-audit.js

# Unit tests & debug APKs
./gradlew testDebugUnitTest assembleDebug
```

## License

This project is licensed under the [MIT License](LICENSE).

