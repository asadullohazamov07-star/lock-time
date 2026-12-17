package com.locktime.security.service;

import android.accessibilityservice.AccessibilityService;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import com.locktime.security.core.SecurityPrefs;

public class LockAccessibilityService extends AccessibilityService {
    private static final long ACTION_COOLDOWN_MS = 500L;

    private SecurityPrefs prefs;
    private long lastShieldTimeMs = 0L;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = new SecurityPrefs(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || prefs == null) return;
        if (!prefs.isEnabled() || !prefs.isLocked()) return;
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;

        CharSequence pkgSeq = event.getPackageName();
        String pkg = pkgSeq != null ? pkgSeq.toString() : "";
        if (pkg.isEmpty() || getPackageName().equals(pkg)) return;

        // Allow incoming call screen when phone is actively ringing so calls can be answered
        if (isRingingCallWindow(pkg)) {
            return;
        }

        long now = SystemClock.elapsedRealtime();
        if (now - lastShieldTimeMs < ACTION_COOLDOWN_MS) {
            return;
        }
        lastShieldTimeMs = now;

        if ("com.android.systemui".equals(pkg)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            } else {
                performGlobalAction(GLOBAL_ACTION_BACK);
            }
        }
        // Bring overlay back without resetting user's typed digits
        LockOverlayManager.show(this, false);
    }

    private boolean isRingingCallWindow(String pkg) {
        if (!pkg.contains("incallui") && !pkg.contains("dialer") && !pkg.contains("telecom")) {
            return false;
        }
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            return am != null && am.getMode() == AudioManager.MODE_RINGTONE;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void onInterrupt() {
    }
}
