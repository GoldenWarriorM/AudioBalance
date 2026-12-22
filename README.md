# Audio Balance

System-wide stereo balance (L/R) for Android 13+. No audio capture, no added latency.

**[Download APK 1.1.0](https://github.com/GoldenWarriorM/AudioBalance/releases/latest/download/AudioBalance-1.1.0.apk)** · [Releases](https://github.com/GoldenWarriorM/AudioBalance/releases)

<p align="center">
  <img src="screenshots/main-en.png" width="220" alt="Main screen, R +40%">
  <img src="screenshots/main-en-max.png" width="220" alt="Main screen, R +100%">
  <img src="screenshots/access-mode.png" width="220" alt="Access mode">
  <img src="screenshots/main-ru.png" width="220" alt="Russian UI">
</p>

## Features

- **System-wide**: writes the hidden `master_balance` setting, which AudioFlinger applies inside the system mixer. Works in every app that plays through the system mixer.
- **No added latency**: no MediaProjection, no re-encoding.
- **Per-device profiles**: separate balance for each Bluetooth headset, wired headset, USB DAC or speaker; switches automatically on connect/disconnect.
- **Material 3 Expressive UI**: gradient slider and value text, live L/R waves driven by channel gain, ±1 / ±10 / Center buttons, test tone, profiles toggle, English and Russian locales, dark and light themes.
- **Access help**: tap the `Root` pill to see the active access mode (Root / System / None).
- **Test tone**: identical L/R stereo tone routed through the same system balance.

## Install

```bash
adb install -r AudioBalance-1.1.0.apk
adb shell pm grant gwm.audiobalance android.permission.BLUETOOTH_CONNECT
```

Root (Magisk / KernelSU) is required. Allow the app in Magisk → Superuser, or pre-authorize its UID:

```bash
adb shell dumpsys package gwm.audiobalance | grep -m1 userId=
adb shell su -c "sqlite3 /data/adb/magisk.db \"INSERT OR REPLACE INTO policies (uid, policy, until, logging, notification) VALUES (<UID>, 2, 0, 1, 1);\""
```

The APK is a release build (R8, ~1.7 MB) signed with the local debug key for easy sideloading.

## How it works

`master_balance` is a float from −1.0 to 1.0. On recent Android versions direct writes are rejected even with `WRITE_SECURE_SETTINGS`, so the app keeps a persistent `su -c sh` shell and runs `settings put system master_balance <value>` (~10 ms). A manifest `BroadcastReceiver` plus `AudioDeviceCallback` track output devices and restore the matching profile. Left/right gains follow the AOSP `audio_utils::Balance` curve.

## Build

Requires JDK 17, Android SDK platform `android-37`, Gradle 9.9.3.

```bash
gradle assembleRelease
```

## Notes

- On Bluetooth devices with absolute volume (A2DP offload) the louder channel stays at 100 % and the quieter one is attenuated, same as the system `master_balance`.
- A2DP and SCO/LE Audio of the same headset are tracked as separate profile keys.
- No foreground service or persistent notification.
