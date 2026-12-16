# Lock Time — Real-Time Dynamic Screen Lock for Android

**Lock Time** is a 100% standalone, offline-first Android lock screen security application whose PIN code dynamically changes in real time according to the device's system clock.

Works **completely independently on the phone** — no PC, no USB cable, and no internet connection required.

## Features
- **Real-Time Clock Password Engine**
  - Updates immediately with `ACTION_TIME_TICK`, `ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED`, and second-precision ticker.
  - 6 Password Formulas: `HH:MM` (24h), `hh:MM` (12h), `MM:HH` (Reversed), `PIN + Time`, `Time + PIN`, `Hour + PIN + Minute`.
  - Secret Time Offset (`-59` to `+59` minutes).
- **Standalone Offline Protection**
  - Zero network permissions (`INTERNET` is not requested).
  - Persistent `specialUse` Foreground Service (`LockMonitorService`) + `AlarmManager` watchdog (`ServiceRestartReceiver`) + `BootReceiver` (`BOOT_COMPLETED` / `LOCKED_BOOT_COMPLETED`).
  - Full-screen `TYPE_APPLICATION_OVERLAY` glassmorphic lock screen (`LockOverlayManager` + `LockActivity` fallback).
  - Optional `LockAccessibilityService` shield to prevent Home/Recents/Notification shade bypass, and `DeviceAdminReceiver` for instant hardware screen lock.
- **Security Controls**
  - SHA-256 salted Backup Master PIN.
  - Brute-force cooldown timer (30s after 5 wrong attempts, 60s after 10+).
  - Local Security Activity Log.
  - App Settings PIN Gate.
- **UI & Languages**
  - 5 Glassmorphism themes (*Aurora Midnight*, *Cyber Emerald*, *Sunset Glass*, *Royal Sapphire*, *AMOLED Obsidian*).
  - Built-in **Uzbek (`UZ`)**, **Russian (`RU`)**, and **English (`EN`)** localization.

## Build
```bash
gradle assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

For signed Release APK and Play Store AAB (requires `keystore.properties` pointing to your `.jks` keystore):
```bash
gradle assembleRelease bundleRelease
```

