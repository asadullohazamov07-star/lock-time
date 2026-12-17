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
import com.locktime.security.ui.LockActivity;
import com.locktime.security.ui.LockScreenView;

public final class LockOverlayManager {
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final String FALLBACK_CHANNEL_ID = "lock_time_fullscreen_fallback";
    private static final int FALLBACK_NOTIF_ID = 2002;

    private static LockScreenView activeView;
    private static WindowManager windowManager;

    private LockOverlayManager() {
    }

    /**
     * Shows or brings the lock overlay to front WITHOUT wiping digits already typed.
     */
    public static void show(final Context context, final boolean testMode) {
        showInternal(context, testMode, false);
    }

    /**
     * Starts a fresh lock session and resets any partially entered PIN or fade animation.
     */
    public static void lockAndShow(final Context context, final boolean testMode) {
        showInternal(context, testMode, true);
    }

    private static void showInternal(final Context context, final boolean testMode, final boolean resetInput) {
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
                    activeView.resetForNewLock();
                } else {
                    activeView.bringToFront();
                    activeView.requestFocus();
                }
                LockTimeApp.setOverlayShowing(true);
                return;
            }

            activeView = new LockScreenView(appCtx, testMode, usedMasterPin -> hide());

            WindowManager.LayoutParams lp = createLayoutParams();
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

        // High-priority FullScreenIntent fallback for Android 10+ background launch restrictions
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
        MAIN_HANDLER.post(() -> {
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
        });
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

    private static WindowManager.LayoutParams createLayoutParams() {
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_SYSTEM_ERROR;

        int flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;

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
