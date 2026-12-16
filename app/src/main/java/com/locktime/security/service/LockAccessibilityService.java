package com.locktime.security.service;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

import com.locktime.security.core.SecurityPrefs;

public class LockAccessibilityService extends AccessibilityService {
    private SecurityPrefs prefs;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = new SecurityPrefs(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || prefs == null) return;
        if (!prefs.isEnabled() || !prefs.isLocked()) return;

        CharSequence pkgSeq = event.getPackageName();
        String pkg = pkgSeq != null ? pkgSeq.toString() : "";
        if (!getPackageName().equals(pkg)) {
            // Re-assert lock overlay if user attempts to navigate to launcher, shade, or recents
            if ("com.android.systemui".equals(pkg)) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
                } else {
                    performGlobalAction(GLOBAL_ACTION_BACK);
                }
            }
            LockOverlayManager.show(this, false);
        }
    }

    @Override
    public void onInterrupt() {
    }
}
