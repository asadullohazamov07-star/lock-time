package com.locktime.security.service;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import com.locktime.security.LockTimeApp;
import com.locktime.security.core.LangManager;
import com.locktime.security.core.SecurityPrefs;
import com.locktime.security.receiver.LockDeviceAdminReceiver;
import com.locktime.security.receiver.ServiceRestartReceiver;
import com.locktime.security.security.AppSecurityScanner;
import com.locktime.security.security.IntruderCameraManager;
import com.locktime.security.ui.MainActivity;

import java.util.List;

public class LockMonitorService extends Service {
    public static final String ACTION_START = "com.locktime.security.START";
    public static final String ACTION_LOCK_NOW = "com.locktime.security.LOCK_NOW";
    public static final String ACTION_TEST_LOCK = "com.locktime.security.TEST_LOCK";
    public static final String ACTION_TIME_UPDATED_LOCAL = "com.locktime.security.TIME_UPDATED";

    private static final String CHANNEL_SILENT_ALERTS = "lock_time_silent_alerts";
    private static final int WATCHDOG_REQ_CODE = 4401;
    private static final long WATCHDOG_INTERVAL_MS = 10 * 60 * 1000L;

    private SecurityPrefs prefs;
    private boolean receiverRegistered = false;
    private boolean packageReceiverRegistered = false;
    private CameraManager cameraManager;
    private AudioManager audioManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private long lastCamAlertMs = 0L;
    private long lastMicAlertMs = 0L;

    private final CameraManager.AvailabilityCallback camCallback = new CameraManager.AvailabilityCallback() {
        @Override
        public void onCameraUnavailable(String cameraId) {
            if (prefs == null || !prefs.isSensorMonitorEnabled()) return;
            if (IntruderCameraManager.isCapturing()) return; // Ignore Lock Time's own intruder selfie
            long now = SystemClock.elapsedRealtime();
            if (now - lastCamAlertMs < 6_000L) return;
            lastCamAlertMs = now;

            String fg = LockAccessibilityService.getLastForegroundPackage();
            if (getPackageName().equals(fg)) return;
            String label = fg.isEmpty() ? "Background / Unknown" : resolveAppLabel(fg);
            prefs.addLog("log_cam_sensor", label);
            if (!prefs.getTrustedApps().contains(fg) && !isTrustedSystemCamera(fg)) {
                postSilentAlert(LangManager.format(prefs.getLang(), "alert_cam_used", label), 3001);
            }
        }
    };

    private final AudioManager.AudioRecordingCallback micCallback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
            ? new AudioManager.AudioRecordingCallback() {
        @Override
        public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs) {
            if (prefs == null || !prefs.isSensorMonitorEnabled()) return;
            if (configs == null || configs.isEmpty()) return;
            long now = SystemClock.elapsedRealtime();
            if (now - lastMicAlertMs < 8_000L) return;
            lastMicAlertMs = now;

            String fg = LockAccessibilityService.getLastForegroundPackage();
            if (getPackageName().equals(fg)) return;
            String label = fg.isEmpty() ? "Background / Unknown" : resolveAppLabel(fg);
            prefs.addLog("log_mic_sensor", label);
            if (!prefs.getTrustedApps().contains(fg) && !isTrustedSystemCamera(fg)) {
                postSilentAlert(LangManager.format(prefs.getLang(), "alert_mic_used", label), 3002);
            }
        }
    } : null;

    private final BroadcastReceiver systemReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();

            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                LockOverlayManager.clearTempUnlockedApps();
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

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getData() == null) return;
            String pkg = intent.getData().getSchemeSpecificPart();
            if (pkg == null || getPackageName().equals(pkg)) return;
            mainHandler.postDelayed(() -> inspectNewOrUpdatedApp(pkg), 1200L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new SecurityPrefs(this);
        registerReceivers();
        registerSensorMonitors();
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

    private void inspectNewOrUpdatedApp(String pkg) {
        new Thread(() -> {
            try {
                AppSecurityScanner.AppAuditItem item = AppSecurityScanner.scanPackage(this, pkg);
                if (item != null && item.riskLevel >= AppSecurityScanner.RISK_SUSPICIOUS) {
                    postSilentAlert(item.appName + " (" + String.join(", ", item.riskTags) + ")",
                            3100 + Math.abs(pkg.hashCode() % 500));
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    private boolean isTrustedSystemCamera(String pkg) {
        return pkg.contains("camera") || pkg.contains("transsion.camera");
    }

    private String resolveAppLabel(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "Unknown";
        try {
            PackageManager pm = getPackageManager();
            PackageInfo pi = pm.getPackageInfo(pkg, 0);
            if (pi.applicationInfo != null) {
                return pi.applicationInfo.loadLabel(pm).toString();
            }
        } catch (Exception ignored) {
        }
        return pkg;
    }

    private void postSilentAlert(String bodyText, int notifId) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_SILENT_ALERTS,
                        "Lock Time Security Alerts",
                        NotificationManager.IMPORTANCE_LOW);
                ch.setSound(null, null);
                ch.enableVibration(false);
                nm.createNotificationChannel(ch);
            }
            Intent openIntent = new Intent(this, MainActivity.class);
            openIntent.putExtra("open_tab", 1);
            PendingIntent pi = PendingIntent.getActivity(
                    this, notifId, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(this, CHANNEL_SILENT_ALERTS)
                    : new Notification.Builder(this);

            Notification notif = b
                    .setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setContentTitle(LangManager.get(prefs.getLang(), "alert_spy_notif_title"))
                    .setContentText(bodyText)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(pi)
                    .build();
            nm.notify(notifId, notif);
        } catch (Exception ignored) {
        }
    }

    private void registerSensorMonitors() {
        try {
            cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            if (cameraManager != null) {
                cameraManager.registerAvailabilityCallback(camCallback, mainHandler);
            }
        } catch (Exception ignored) {
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && micCallback != null) {
                audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (audioManager != null) {
                    audioManager.registerAudioRecordingCallback(micCallback, mainHandler);
                }
            }
        } catch (Exception ignored) {
        }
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
        if (!receiverRegistered) {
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
        if (!packageReceiverRegistered) {
            IntentFilter pf = new IntentFilter();
            pf.addAction(Intent.ACTION_PACKAGE_ADDED);
            pf.addAction(Intent.ACTION_PACKAGE_REPLACED);
            pf.addDataScheme("package");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(packageReceiver, pf, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(packageReceiver, pf);
            }
            packageReceiverRegistered = true;
        }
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
        if (packageReceiverRegistered) {
            try {
                unregisterReceiver(packageReceiver);
            } catch (Exception ignored) {
            }
            packageReceiverRegistered = false;
        }
        try {
            if (cameraManager != null) cameraManager.unregisterAvailabilityCallback(camCallback);
        } catch (Exception ignored) {
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && audioManager != null && micCallback != null) {
                audioManager.unregisterAudioRecordingCallback(micCallback);
            }
        } catch (Exception ignored) {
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
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i);
            } else {
                context.startService(i);
            }
        } catch (Exception ignored) {
            // Android 12+ may restrict background FGS starts when battery optimization is active;
            // watchdog AlarmManager or next screen/user event will retry.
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
