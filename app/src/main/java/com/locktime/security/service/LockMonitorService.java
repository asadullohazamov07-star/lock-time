package com.locktime.security.service;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;

import com.locktime.security.LockTimeApp;
import com.locktime.security.core.LangManager;
import com.locktime.security.core.SecurityPrefs;
import com.locktime.security.receiver.LockDeviceAdminReceiver;
import com.locktime.security.receiver.ServiceRestartReceiver;
import com.locktime.security.ui.MainActivity;

public class LockMonitorService extends Service {
    public static final String ACTION_START = "com.locktime.security.START";
    public static final String ACTION_LOCK_NOW = "com.locktime.security.LOCK_NOW";
    public static final String ACTION_TEST_LOCK = "com.locktime.security.TEST_LOCK";
    public static final String ACTION_TIME_UPDATED_LOCAL = "com.locktime.security.TIME_UPDATED";

    private static final int WATCHDOG_REQ_CODE = 4401;
    private static final long WATCHDOG_INTERVAL_MS = 10 * 60 * 1000L;

    private SecurityPrefs prefs;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver systemReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();

            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                if (prefs.isEnabled()) {
                    acquireBriefWakeLock(context);
                    if (!prefs.isLocked()) {
                        prefs.setLocked(true);
                        prefs.addLog("log_locked", "");
                    }
                    LockOverlayManager.lockAndShow(context, false);
                }
            } else if (Intent.ACTION_SCREEN_ON.equals(action)
                    || Intent.ACTION_USER_PRESENT.equals(action)) {
                if (prefs.isEnabled() && prefs.isLocked()) {
                    LockOverlayManager.show(context, false);
                }
            } else if (Intent.ACTION_TIME_TICK.equals(action)
                    || Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
                LockOverlayManager.notifyTimeChanged();
                if (prefs.isEnabled() && prefs.isLocked() && !LockOverlayManager.isShowing()) {
                    LockOverlayManager.show(context, false);
                }
                Intent local = new Intent(ACTION_TIME_UPDATED_LOCAL);
                local.setPackage(getPackageName());
                sendBroadcast(local);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new SecurityPrefs(this);
        registerReceivers();
        startAsForeground();
        if (prefs.isEnabled()) {
            scheduleWatchdog(this, WATCHDOG_INTERVAL_MS);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startAsForeground();
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_TEST_LOCK.equals(action)) {
            LockOverlayManager.lockAndShow(this, true);
        } else if (ACTION_LOCK_NOW.equals(action)) {
            prefs.setLocked(true);
            prefs.addLog("log_locked", "Manual");
            LockOverlayManager.lockAndShow(this, false);
            lockHardwareScreenIfAdmin();
        } else if (prefs.isEnabled() && prefs.isLocked()) {
            LockOverlayManager.show(this, false);
        }

        if (prefs.isEnabled()) {
            scheduleWatchdog(this, WATCHDOG_INTERVAL_MS);
        } else {
            cancelWatchdog(this);
        }
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (prefs != null && prefs.isEnabled()) {
            scheduleWatchdog(this, 800L);
        }
        super.onTaskRemoved(rootIntent);
    }

    private void acquireBriefWakeLock(Context context) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                PowerManager.WakeLock wl = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK, "LockTime:AttachLock");
                wl.setReferenceCounted(false);
                wl.acquire(2500L);
            }
        } catch (Exception ignored) {
        }
    }

    private void lockHardwareScreenIfAdmin() {
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            ComponentName admin = new ComponentName(this, LockDeviceAdminReceiver.class);
            if (dpm != null && dpm.isAdminActive(admin)) {
                dpm.lockNow();
            }
        } catch (Exception ignored) {
        }
    }

    private void registerReceivers() {
        if (receiverRegistered) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(systemReceiver, filter);
        }
        receiverRegistered = true;
    }

    private void startAsForeground() {
        String lang = prefs.getLang();
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, LockTimeApp.CHANNEL_ID_MONITOR)
                : new Notification.Builder(this);

        Notification notif = builder
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle(LangManager.get(lang, "notif_title"))
                .setContentText(LangManager.get(lang, "notif_body"))
                .setOngoing(true)
                .setContentIntent(pi)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(LockTimeApp.NOTIF_ID_MONITOR, notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(LockTimeApp.NOTIF_ID_MONITOR, notif);
        }
    }

    @Override
    public void onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(systemReceiver);
            } catch (Exception ignored) {
            }
            receiverRegistered = false;
        }
        if (prefs != null && prefs.isEnabled()) {
            scheduleWatchdog(this, 1000L);
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public static void ensureStarted(Context context) {
        Intent i = new Intent(context, LockMonitorService.class);
        i.setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(i);
        } else {
            context.startService(i);
        }
    }

    public static void scheduleWatchdog(Context context, long delayMs) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent intent = new Intent(context, ServiceRestartReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context, WATCHDOG_REQ_CODE, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long triggerAt = SystemClock.elapsedRealtime() + delayMs;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
            }
        } catch (Exception ignored) {
        }
    }

    public static void cancelWatchdog(Context context) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent intent = new Intent(context, ServiceRestartReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context, WATCHDOG_REQ_CODE, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.cancel(pi);
        } catch (Exception ignored) {
        }
    }
}
