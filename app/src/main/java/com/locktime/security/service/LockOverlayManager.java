package com.locktime.security.service;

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
import android.view.WindowManager;

import com.locktime.security.LockTimeApp;
import com.locktime.security.ui.LockActivity;
import com.locktime.security.ui.LockScreenView;

public final class LockOverlayManager {
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static LockScreenView activeView;
    private static WindowManager windowManager;

    private LockOverlayManager() {
    }

    public static void show(final Context context, final boolean testMode) {
        final Context appCtx = context.getApplicationContext();
        MAIN_HANDLER.post(() -> {
            if (!Settings.canDrawOverlays(appCtx)) {
                Intent i = new Intent(appCtx, LockActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                i.putExtra(LockActivity.EXTRA_TEST_MODE, testMode);
                try {
                    appCtx.startActivity(i);
                } catch (Exception ignored) {
                }
                return;
            }

            if (windowManager == null) {
                windowManager = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
            }
            if (windowManager == null) return;

            if (activeView != null && activeView.isAttachedToWindow()) {
                applyImmersiveFlags(activeView);
                activeView.refreshThemeAndConfig();
                LockTimeApp.setOverlayShowing(true);
                return;
            }

            activeView = new LockScreenView(appCtx, testMode, usedMasterPin -> hide());

            WindowManager.LayoutParams lp = createLayoutParams();
            applyImmersiveFlags(activeView);
            try {
                windowManager.addView(activeView, lp);
                LockTimeApp.setOverlayShowing(true);
            } catch (Exception e) {
                activeView = null;
                LockTimeApp.setOverlayShowing(false);
            }
        });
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
