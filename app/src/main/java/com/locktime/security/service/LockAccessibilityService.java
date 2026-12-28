package com.locktime.security.service;

import android.accessibilityservice.AccessibilityService;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.locktime.security.core.SecurityPrefs;

public class LockAccessibilityService extends AccessibilityService {
    private static final long ACTION_COOLDOWN_MS = 500L;
    private static volatile String lastForegroundPackage = "";

    private SecurityPrefs prefs;
    private long lastShieldTimeMs = 0L;

    public static String getLastForegroundPackage() {
        return lastForegroundPackage;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = new SecurityPrefs(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || prefs == null) return;
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;

        CharSequence pkgSeq = event.getPackageName();
        String pkg = pkgSeq != null ? pkgSeq.toString() : "";
        if (pkg.isEmpty()) return;

        if (!"com.android.systemui".equals(pkg)) {
            lastForegroundPackage = pkg;
        }

        if (getPackageName().equals(pkg)) return;

        // 1. Full Screen Lock Mode
        if (prefs.isEnabled() && prefs.isLocked()) {
            if (isRingingCallWindow(pkg)) {
                return;
            }
            long now = SystemClock.elapsedRealtime();
            if (now - lastShieldTimeMs < ACTION_COOLDOWN_MS) return;
            lastShieldTimeMs = now;

            if ("com.android.systemui".equals(pkg)) {
                dismissShade();
            }
            LockOverlayManager.show(this, false);
            return;
        }

        // 2. Anti-Uninstall Guard when user tries to open Lock Time's uninstall / device admin page
        if (prefs.isEnabled() && prefs.isAntiUninstall() && isSelfTamperAttempt(pkg, event)) {
            if (!LockOverlayManager.isAppTempUnlocked("__ANTI_UNINSTALL__")) {
                long now = SystemClock.elapsedRealtime();
                if (now - lastShieldTimeMs < ACTION_COOLDOWN_MS) return;
                lastShieldTimeMs = now;
                prefs.addLog("log_anti_uninstall", pkg);
                performGlobalAction(GLOBAL_ACTION_BACK);
                LockOverlayManager.showAppShield(this, "__ANTI_UNINSTALL__", false);
                return;
            }
        }

        // 3. Blocked Spyware Apps Guard
        if (prefs.getBlockedSpyApps().contains(pkg)) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastShieldTimeMs < ACTION_COOLDOWN_MS) return;
            lastShieldTimeMs = now;
            prefs.addLog("log_spy_blocked", pkg);
            performGlobalAction(GLOBAL_ACTION_HOME);
            LockOverlayManager.showAppShield(this, pkg, true);
            return;
        }

        // 4. App Lock Guard (Selected Apps protected by Real-Time PIN)
        if (prefs.isEnabled() && prefs.getLockedApps().contains(pkg)) {
            if (!LockOverlayManager.isAppTempUnlocked(pkg)) {
                long now = SystemClock.elapsedRealtime();
                if (now - lastShieldTimeMs < ACTION_COOLDOWN_MS) return;
                lastShieldTimeMs = now;
                LockOverlayManager.showAppShield(this, pkg, false);
            }
        }
    }

    private boolean isSelfTamperAttempt(String pkg, AccessibilityEvent event) {
        boolean isSettingsOrInstaller = pkg.contains("packageinstaller")
                || pkg.contains("settings")
                || pkg.contains("phonemaster");
        if (!isSettingsOrInstaller) return false;

        String cls = event.getClassName() != null ? event.getClassName().toString() : "";
        boolean isSensitiveScreen = cls.contains("DeviceAdmin")
                || cls.contains("Uninstall")
                || cls.contains("InstalledAppDetails")
                || cls.contains("AppInfoDashboard")
                || cls.contains("SpaActivity")
                || cls.contains("SubSettings")
                || cls.contains("Accessibility");
        if (!isSensitiveScreen && !pkg.contains("packageinstaller")) return false;

        if (event.getText() != null) {
            for (CharSequence t : event.getText()) {
                if (t != null && matchesSelfTarget(t.toString())) {
                    return true;
                }
            }
        }

        // Inspect active window text nodes (capped) for modern Android / HiOS settings pages
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (root != null) {
                int[] visited = new int[]{0};
                return searchNodeForSelf(root, 0, visited);
            }
        } catch (Exception ignored) {
        } finally {
            if (root != null) {
                try {
                    root.recycle();
                } catch (Exception ignored) {
                }
            }
        }
        return false;
    }

    private boolean searchNodeForSelf(AccessibilityNodeInfo node, int depth, int[] visited) {
        if (node == null || depth > 8 || visited[0] > 60) return false;
        visited[0]++;

        CharSequence txt = node.getText();
        if (txt != null && matchesSelfTarget(txt.toString())) return true;

        CharSequence desc = node.getContentDescription();
        if (desc != null && matchesSelfTarget(desc.toString())) return true;

        int childCount = Math.min(node.getChildCount(), 20);
        for (int i = 0; i < childCount; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                boolean found = searchNodeForSelf(child, depth + 1, visited);
                try {
                    child.recycle();
                } catch (Exception ignored) {
                }
                if (found) return true;
            }
        }
        return false;
    }

    private boolean matchesSelfTarget(String s) {
        return s.contains("Lock Time") || s.contains("com.locktime.security");
    }

    private void dismissShade() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK);
        }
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
