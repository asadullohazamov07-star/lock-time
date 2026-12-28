package com.locktime.security.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.os.UserManager;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class SecurityPrefs {
    private static final String PREF_NAME = "lock_time_secure_prefs";
    private static final long MAX_COOLDOWN_MS = 300_000L;

    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_IS_LOCKED = "is_locked";
    private static final String KEY_FORMULA_MODE = "formula_mode";
    private static final String KEY_OFFSET_MINUTES = "offset_minutes";
    private static final String KEY_PIN_SHIFT = "pin_shift";
    private static final String KEY_SECRET_PIN = "secret_pin";
    private static final String KEY_MASTER_HASH = "master_hash";
    private static final String KEY_MASTER_SALT = "master_salt";
    private static final String KEY_THEME_INDEX = "theme_index";
    private static final String KEY_SHOW_SECONDS = "show_seconds";
    private static final String KEY_VIBRATE = "vibrate";
    private static final String KEY_LOCK_ON_BOOT = "lock_on_boot";
    private static final String KEY_REQUIRE_APP_PIN = "require_app_pin";
    private static final String KEY_SCRAMBLE_KEYPAD = "scramble_keypad";
    private static final String KEY_STEALTH_CLOCK = "stealth_clock";
    private static final String KEY_INTRUDER_SELFIE = "intruder_selfie";
    private static final String KEY_ANTI_UNINSTALL = "anti_uninstall";
    private static final String KEY_BIOMETRIC = "biometric_unlock";
    private static final String KEY_SENSOR_MONITOR = "sensor_monitor";
    private static final String KEY_LOCKED_APPS = "locked_apps";
    private static final String KEY_BLOCKED_SPY_APPS = "blocked_spy_apps";
    private static final String KEY_TRUSTED_APPS = "trusted_apps";
    private static final String KEY_LANG = "lang";
    private static final String KEY_FAILED_ATTEMPTS = "failed_attempts";
    private static final String KEY_COOLDOWN_UNTIL_ELAPSED = "cooldown_until_elapsed";
    private static final String KEY_LOGS = "security_logs";
    private static final String KEY_MIGRATED_DE = "migrated_to_de";

    private final SharedPreferences prefs;

    public SecurityPrefs(Context context) {
        Context appCtx = context.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Context deCtx = appCtx.createDeviceProtectedStorageContext();
            SharedPreferences dePrefs = deCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            if (!dePrefs.getBoolean(KEY_MIGRATED_DE, false)) {
                UserManager um = (UserManager) appCtx.getSystemService(Context.USER_SERVICE);
                if (um != null && um.isUserUnlocked()) {
                    try {
                        deCtx.moveSharedPreferencesFrom(appCtx, PREF_NAME);
                    } catch (Exception ignored) {
                    }
                    dePrefs = deCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
                    dePrefs.edit().putBoolean(KEY_MIGRATED_DE, true).apply();
                }
            }
            this.prefs = dePrefs;
        } else {
            this.prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        }
    }

    public boolean isEnabled() {
        return prefs.getBoolean(KEY_ENABLED, false);
    }

    public void setEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).commit();
    }

    public boolean isLocked() {
        return prefs.getBoolean(KEY_IS_LOCKED, false);
    }

    public void setLocked(boolean locked) {
        prefs.edit().putBoolean(KEY_IS_LOCKED, locked).commit();
    }

    public int getFormulaMode() {
        return prefs.getInt(KEY_FORMULA_MODE, TimePasswordEngine.MODE_HHMM_24);
    }

    public void setFormulaMode(int mode) {
        prefs.edit().putInt(KEY_FORMULA_MODE, mode).apply();
    }

    public int getOffsetMinutes() {
        return prefs.getInt(KEY_OFFSET_MINUTES, 0);
    }

    public void setOffsetMinutes(int offset) {
        int clamped = Math.max(-59, Math.min(59, offset));
        prefs.edit().putInt(KEY_OFFSET_MINUTES, clamped).apply();
    }

    public int getPinShift() {
        return prefs.getInt(KEY_PIN_SHIFT, 3);
    }

    public void setPinShift(int shift) {
        int clamped = Math.max(1, Math.min(9, shift));
        prefs.edit().putInt(KEY_PIN_SHIFT, clamped).apply();
    }

    public String getSecretPin() {
        String raw = prefs.getString(KEY_SECRET_PIN, "");
        if (raw.isEmpty()) return "77";
        String dec = KeystoreCrypto.decryptOrNull(raw);
        return dec; // null means encrypted pin exists but Keystore is currently unavailable
    }

    public void setSecretPin(String pin) {
        prefs.edit().putString(KEY_SECRET_PIN, KeystoreCrypto.encrypt(pin)).commit();
    }

    public boolean hasMasterPin() {
        return !prefs.getString(KEY_MASTER_HASH, "").isEmpty();
    }

    public void setMasterPin(String masterPin) {
        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        String salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP);
        String hash = sha256(salt + ":" + masterPin);
        prefs.edit()
                .putString(KEY_MASTER_SALT, salt)
                .putString(KEY_MASTER_HASH, hash)
                .commit();
    }

    public boolean verifyMasterPin(String candidate) {
        String storedHash = prefs.getString(KEY_MASTER_HASH, "");
        String salt = prefs.getString(KEY_MASTER_SALT, "");
        if (storedHash.isEmpty() || salt.isEmpty() || candidate == null) {
            return false;
        }
        String candidateHash = sha256(salt + ":" + candidate);
        return MessageDigest.isEqual(
                storedHash.getBytes(StandardCharsets.UTF_8),
                candidateHash.getBytes(StandardCharsets.UTF_8)
        );
    }

    public int getThemeIndex() {
        return prefs.getInt(KEY_THEME_INDEX, 0);
    }

    public void setThemeIndex(int index) {
        prefs.edit().putInt(KEY_THEME_INDEX, Math.max(0, Math.min(4, index))).apply();
    }

    public boolean isShowSeconds() {
        return prefs.getBoolean(KEY_SHOW_SECONDS, true);
    }

    public void setShowSeconds(boolean show) {
        prefs.edit().putBoolean(KEY_SHOW_SECONDS, show).apply();
    }

    public boolean isVibrateOnKey() {
        return prefs.getBoolean(KEY_VIBRATE, true);
    }

    public void setVibrateOnKey(boolean vibrate) {
        prefs.edit().putBoolean(KEY_VIBRATE, vibrate).apply();
    }

    public boolean isLockOnBoot() {
        return prefs.getBoolean(KEY_LOCK_ON_BOOT, true);
    }

    public void setLockOnBoot(boolean lockOnBoot) {
        prefs.edit().putBoolean(KEY_LOCK_ON_BOOT, lockOnBoot).apply();
    }

    public boolean isRequirePinForApp() {
        return prefs.getBoolean(KEY_REQUIRE_APP_PIN, true);
    }

    public void setRequirePinForApp(boolean require) {
        prefs.edit().putBoolean(KEY_REQUIRE_APP_PIN, require).apply();
    }

    public boolean isScrambleKeypad() {
        return prefs.getBoolean(KEY_SCRAMBLE_KEYPAD, false);
    }

    public void setScrambleKeypad(boolean scramble) {
        prefs.edit().putBoolean(KEY_SCRAMBLE_KEYPAD, scramble).apply();
    }

    public boolean isStealthClock() {
        return prefs.getBoolean(KEY_STEALTH_CLOCK, false);
    }

    public void setStealthClock(boolean stealth) {
        prefs.edit().putBoolean(KEY_STEALTH_CLOCK, stealth).apply();
    }

    public boolean isIntruderSelfie() {
        return prefs.getBoolean(KEY_INTRUDER_SELFIE, false);
    }

    public void setIntruderSelfie(boolean enabled) {
        prefs.edit().putBoolean(KEY_INTRUDER_SELFIE, enabled).apply();
    }

    public boolean isAntiUninstall() {
        return prefs.getBoolean(KEY_ANTI_UNINSTALL, false);
    }

    public void setAntiUninstall(boolean enabled) {
        prefs.edit().putBoolean(KEY_ANTI_UNINSTALL, enabled).apply();
    }

    public boolean isBiometricEnabled() {
        return prefs.getBoolean(KEY_BIOMETRIC, false);
    }

    public void setBiometricEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply();
    }

    public boolean isSensorMonitorEnabled() {
        return prefs.getBoolean(KEY_SENSOR_MONITOR, true);
    }

    public void setSensorMonitorEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SENSOR_MONITOR, enabled).apply();
    }

    public Set<String> getLockedApps() {
        return new HashSet<>(prefs.getStringSet(KEY_LOCKED_APPS, new HashSet<>()));
    }

    public void setAppLocked(String pkg, boolean locked) {
        Set<String> set = getLockedApps();
        if (locked) set.add(pkg);
        else set.remove(pkg);
        prefs.edit().putStringSet(KEY_LOCKED_APPS, set).apply();
    }

    public Set<String> getBlockedSpyApps() {
        return new HashSet<>(prefs.getStringSet(KEY_BLOCKED_SPY_APPS, new HashSet<>()));
    }

    public void setSpyAppBlocked(String pkg, boolean blocked) {
        Set<String> set = getBlockedSpyApps();
        if (blocked) set.add(pkg);
        else set.remove(pkg);
        prefs.edit().putStringSet(KEY_BLOCKED_SPY_APPS, set).apply();
    }

    public Set<String> getTrustedApps() {
        return new HashSet<>(prefs.getStringSet(KEY_TRUSTED_APPS, new HashSet<>()));
    }

    public void setAppTrusted(String pkg, boolean trusted) {
        Set<String> set = getTrustedApps();
        if (trusted) set.add(pkg);
        else set.remove(pkg);
        prefs.edit().putStringSet(KEY_TRUSTED_APPS, set).apply();
    }

    public String getLang() {
        return prefs.getString(KEY_LANG, LangManager.LANG_UZ);
    }

    public void setLang(String lang) {
        prefs.edit().putString(KEY_LANG, lang).apply();
    }

    public int getFailedAttempts() {
        return prefs.getInt(KEY_FAILED_ATTEMPTS, 0);
    }

    public long getRemainingCooldownSeconds() {
        long until = prefs.getLong(KEY_COOLDOWN_UNTIL_ELAPSED, 0L);
        if (until <= 0L) return 0L;
        long now = SystemClock.elapsedRealtime();
        long diff = until - now;
        if (diff > MAX_COOLDOWN_MS + 5_000L) {
            prefs.edit().putLong(KEY_COOLDOWN_UNTIL_ELAPSED, 0L).apply();
            return 0L;
        }
        return diff > 0 ? (diff + 999) / 1000 : 0;
    }

    public int recordFailedAttempt() {
        int attempts = getFailedAttempts() + 1;
        long cooldownUntil = prefs.getLong(KEY_COOLDOWN_UNTIL_ELAPSED, 0L);
        long now = SystemClock.elapsedRealtime();
        if (attempts >= 15 && attempts % 5 == 0) {
            cooldownUntil = now + 300_000L; // 5 min
        } else if (attempts >= 10 && attempts % 5 == 0) {
            cooldownUntil = now + 120_000L; // 2 min
        } else if (attempts >= 5 && attempts % 5 == 0) {
            cooldownUntil = now + 30_000L; // 30 sec
        }
        prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, attempts)
                .putLong(KEY_COOLDOWN_UNTIL_ELAPSED, cooldownUntil)
                .commit();
        return attempts;
    }

    public void resetFailedAttempts() {
        prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_COOLDOWN_UNTIL_ELAPSED, 0L)
                .commit();
    }

    public void addLog(String typeKey, String detail) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_LOGS, "[]"));
            JSONObject obj = new JSONObject();
            obj.put("ts", System.currentTimeMillis());
            obj.put("type", typeKey);
            obj.put("detail", detail == null ? "" : detail);

            JSONArray next = new JSONArray();
            next.put(obj);
            int limit = Math.min(arr.length(), 79);
            for (int i = 0; i < limit; i++) {
                next.put(arr.get(i));
            }
            prefs.edit().putString(KEY_LOGS, next.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public List<LogEntry> getLogs() {
        List<LogEntry> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_LOGS, "[]"));
            SimpleDateFormat fmt = new SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                long ts = o.optLong("ts", 0L);
                String type = o.optString("type", "");
                String detail = o.optString("detail", "");
                list.add(new LogEntry(fmt.format(new Date(ts)), type, detail));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void clearLogs() {
        prefs.edit().putString(KEY_LOGS, "[]").apply();
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static class LogEntry {
        public final String timeFormatted;
        public final String typeKey;
        public final String detail;

        public LogEntry(String timeFormatted, String typeKey, String detail) {
            this.timeFormatted = timeFormatted;
            this.typeKey = typeKey;
            this.detail = detail;
        }
    }
}
