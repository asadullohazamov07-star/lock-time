# Lock Time — Real-Time Dynamic Screen Lock & Device Security Suite

**Lock Time** (`v1.2.0`) is a 100% standalone, offline-first Android lock screen and device security application whose PIN code dynamically changes in real time according to the device's system clock.

Works **completely independently on the phone** — no PC, no USB cable, and no internet connection required (`INTERNET` permission is not requested).

## Features
- **Real-Time Clock Password Engine**
  - Updates immediately with `ACTION_TIME_TICK`, `ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED`, and second-precision ticker.
  - 8 Password Formulas: `HH:MM` (24h), `hh:MM` (12h), `MM:HH` (Reversed), `PIN + Time`, `Time + PIN`, `Hour + PIN + Minute`, **Digit Shift (`+N` Caesar)**, and **`DDHHMM`**.
  - Secret Time Offset (`-59` to `+59` minutes).
- **Advanced Lock Screen Protection**
  - **Scramble Keypad** (shuffles `0–9` digits on each lock).
  - **Stealth Clock Mode** (hides the displayed clock so onlookers cannot guess the PIN).
  - **Intruder Selfie** (silent front-camera photo on every 3rd wrong attempt, saved in private internal storage).
  - **Anti-Uninstall Guard** (blocks unauthorized uninstall / Device Admin removal via Accessibility Shield).
  - **Biometric Backup** (`BiometricPrompt` fingerprint/face unlock option).
  - **Screenshot & Recording Block** (`FLAG_SECURE` on both `LockOverlayManager` and `LockActivity`).
  - **Exponential Cooldown** (30s → 2m → 5m).
- **Antivirus, Spyware Guard & App Manager**
  - Offline heuristic **Antivirus & Spyware Scanner** (detects Device Admins, Accessibility watchers, Camera+Mic+Net, SMS/Call readers, hidden launcherless apps, unknown APKs).
  - **Live Silent Sensor Monitor** (`CameraManager.AvailabilityCallback` + `AudioRecordingCallback` — logs & alerts silently without sound).
  - **Installed Apps Manager** with **Trust/Allow**, **Block**, **App Lock**, and guided **Prepare Uninstall** helper.
- **Cryptography & Localization**
  - Hardware-backed **Android Keystore AES-256-GCM** encryption for stored secret PIN + SHA-256 salted Master PIN.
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
