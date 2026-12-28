package com.locktime.security.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import com.locktime.security.LockTimeApp;
import com.locktime.security.core.LangManager;
import com.locktime.security.core.SecurityPrefs;
import com.locktime.security.ui.LockActivity;
import com.locktime.security.ui.LockScreenView;

import java.util.HashSet;
import java.util.Set;

public final class LockOverlayManager {
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final String FALLBACK_CHANNEL_ID = "lock_time_fullscreen_fallback";
    private static final int FALLBACK_NOTIF_ID = 2002;

    private static final Set<String> TEMP_UNLOCKED_APPS = new HashSet<>();
    private static LockScreenView activeView;
    private static WindowManager windowManager;

    private LockOverlayManager() {
    }

    public static void show(final Context context, final boolean testMode) {
        showInternal(context, testMode, false, false, null, null);
    }

    public static void lockAndShow(final Context context, final boolean testMode) {
        showInternal(context, testMode, true, false, null, null);
    }

    public static void showAppShield(final Context context, final String pkg, final boolean isSpyBlocked) {
        final Context appCtx = context.getApplicationContext();
        SecurityPrefs prefs = new SecurityPrefs(appCtx);
        String lang = prefs.getLang();
        String prompt = isSpyBlocked
                ? LangManager.get(lang, "lock_spy_blocked")
                : LangManager.get(lang, "lock_app_shield");
        showInternal(appCtx, false, true, true, pkg, prompt);
    }

    public static boolean isAppTempUnlocked(String pkg) {
        synchronized (TEMP_UNLOCKED_APPS) {
            return TEMP_UNLOCKED_APPS.contains(pkg);
        }
    }

    public static void clearTempUnlockedApps() {
        synchronized (TEMP_UNLOCKED_APPS) {
            TEMP_UNLOCKED_APPS.clear();
        }
    }

    public static void completeExternalBiometricUnlock(Context context) {
        final Context appCtx = context.getApplicationContext();
        MAIN_HANDLER.post(() -> {
            SecurityPrefs prefs = new SecurityPrefs(appCtx);
            prefs.resetFailedAttempts();
            if (activeView != null && activeView.isAppShieldMode()) {
                String pkg = activeView.getShieldPkg();
                if (pkg != null) {
                    synchronized (TEMP_UNLOCKED_APPS) {
                        TEMP_UNLOCKED_APPS.add(pkg);
                    }
                }
            } else {
                prefs.setLocked(false);
                prefs.addLog("log_unlock_bio", "");
            }
            hideImmediate();
        });
    }

    private static void showInternal(final Context context, final boolean testMode,
                                     final boolean resetInput, final boolean appShieldMode,
                                     final String shieldPkg, final String shieldPrompt) {
        final Context appCtx = context.getApplicationContext();
        MAIN_HANDLER.post(() -> {
            if (!Settings.canDrawOverlays(appCtx)) {
                launchLockActivityFallback(appCtx, testMode);
                return;
            }

            if (windowManager == null) {
                windowManager = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
            }
            if (windowManager == null) return;

            if (activeView != null && activeView.isAttachedToWindow()) {
                applyImmersiveFlags(activeView);
                if (resetInput) {
                    activeView.setAppShieldMode(appShieldMode, shieldPkg, shieldPrompt);
                    activeView.resetForNewLock();
                } else {
                    activeView.bringToFront();
                    activeView.requestFocus();
                }
                LockTimeApp.setOverlayShowing(true);
                return;
            }

            activeView = new LockScreenView(appCtx, testMode, usedMasterPin -> {
                if (activeView != null && activeView.isAppShieldMode()) {
                    String pkg = activeView.getShieldPkg();
                    if (pkg != null) {
                        synchronized (TEMP_UNLOCKED_APPS) {
                            TEMP_UNLOCKED_APPS.add(pkg);
                        }
                    }
                }
                hideImmediate();
            });
            activeView.setAppShieldMode(appShieldMode, shieldPkg, shieldPrompt);

            WindowManager.LayoutParams lp = createLayoutParams(testMode);
            try {
                windowManager.addView(activeView, lp);
                applyImmersiveFlags(activeView);
                LockTimeApp.setOverlayShowing(true);
            } catch (Exception e) {
                activeView = null;
                LockTimeApp.setOverlayShowing(false);
                launchLockActivityFallback(appCtx, testMode);
            }
        });
    }

    private static void launchLockActivityFallback(Context appCtx, boolean testMode) {
        Intent i = new Intent(appCtx, LockActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.putExtra(LockActivity.EXTRA_TEST_MODE, testMode);
        try {
            appCtx.startActivity(i);
        } catch (Exception ignored) {
        }

        try {
            NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(
                        FALLBACK_CHANNEL_ID, "Lock Screen Guard", NotificationManager.IMPORTANCE_HIGH);
                ch.setSound(null, null);
                nm.createNotificationChannel(ch);
            }
            PendingIntent fsi = PendingIntent.getActivity(
                    appCtx, FALLBACK_NOTIF_ID, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(appCtx, FALLBACK_CHANNEL_ID)
                    : new Notification.Builder(appCtx);
            Notification notif = b
                    .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                    .setContentTitle("Lock Time")
                    .setContentText("Screen locked")
                    .setFullScreenIntent(fsi, true)
                    .setAutoCancel(true)
                    .build();
            nm.notify(FALLBACK_NOTIF_ID, notif);
        } catch (Exception ignored) {
        }
    }

    public static void hide() {
        MAIN_HANDLER.post(LockOverlayManager::hideImmediate);
    }

    private static void hideImmediate() {
        if (activeView != null) {
            try {
                if (windowManager != null && activeView.isAttachedToWindow()) {
                    windowManager.removeViewImmediate(activeView);
                }
            } catch (Exception ignored) {
            }
            activeView = null;
        }
        LockTimeApp.setOverlayShowing(false);
    }

    public static void notifyTimeChanged() {
        MAIN_HANDLER.post(() -> {
            if (activeView != null && activeView.isAttachedToWindow()) {
                activeView.updateClockAndState();
            }
        });
    }

    public static boolean isShowing() {
        return activeView != null && activeView.isAttachedToWindow();
    }

    private static WindowManager.LayoutParams createLayoutParams(boolean testMode) {
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_SYSTEM_ERROR;

        int flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;

        if (!testMode) {
            flags |= WindowManager.LayoutParams.FLAG_SECURE;
        }

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                flags,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.screenOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return lp;
    }

    @SuppressWarnings("deprecation")
    private static void applyImmersiveFlags(View v) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController ctrl = v.getWindowInsetsController();
            if (ctrl != null) {
                ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        v.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
        );
    }
}
