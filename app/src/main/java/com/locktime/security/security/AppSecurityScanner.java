package com.locktime.security.security;

import android.Manifest;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.accessibility.AccessibilityManager;

import com.locktime.security.core.SecurityPrefs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Offline heuristic Antivirus, Spyware Detector, and Installed App Inspector.
 */
public final class AppSecurityScanner {

    public static final int RISK_SAFE = 0;
    public static final int RISK_SUSPICIOUS = 1;
    public static final int RISK_DANGEROUS = 2;

    public static class AppAuditItem {
        public final String packageName;
        public final String appName;
        public final boolean isSystem;
        public final boolean isAdminActive;
        public final boolean isAccessibilityActive;
        public final boolean hasLauncher;
        public final boolean fromUnknownSource;
        public final boolean hasCamera;
        public final boolean hasMic;
        public final boolean hasLocation;
        public final boolean hasOverlay;
        public final boolean hasSmsOrCalls;
        public final int riskScore;
        public final int riskLevel;
        public final List<String> riskTags;

        public AppAuditItem(String packageName, String appName, boolean isSystem,
                            boolean isAdminActive, boolean isAccessibilityActive,
                            boolean hasLauncher, boolean fromUnknownSource,
                            boolean hasCamera, boolean hasMic, boolean hasLocation,
                            boolean hasOverlay, boolean hasSmsOrCalls,
                            int riskScore, int riskLevel, List<String> riskTags) {
            this.packageName = packageName;
            this.appName = appName;
            this.isSystem = isSystem;
            this.isAdminActive = isAdminActive;
            this.isAccessibilityActive = isAccessibilityActive;
            this.hasLauncher = hasLauncher;
            this.fromUnknownSource = fromUnknownSource;
            this.hasCamera = hasCamera;
            this.hasMic = hasMic;
            this.hasLocation = hasLocation;
            this.hasOverlay = hasOverlay;
            this.hasSmsOrCalls = hasSmsOrCalls;
            this.riskScore = riskScore;
            this.riskLevel = riskLevel;
            this.riskTags = riskTags;
        }
    }

    public static class ScanSummary {
        public final List<AppAuditItem> items;
        public final int totalScanned;
        public final int highRiskCount;
        public final int suspiciousCount;

        public ScanSummary(List<AppAuditItem> items, int totalScanned,
                           int highRiskCount, int suspiciousCount) {
            this.items = items;
            this.totalScanned = totalScanned;
            this.highRiskCount = highRiskCount;
            this.suspiciousCount = suspiciousCount;
        }
    }

    private AppSecurityScanner() {
    }

    public static AppAuditItem scanPackage(Context context, String pkg) {
        if (pkg == null || pkg.isEmpty() || context.getPackageName().equals(pkg)) return null;
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS);
            SecurityPrefs prefs = new SecurityPrefs(context);
            return auditPackageInfo(
                    pm, pi, prefs.getTrustedApps(),
                    getActiveAdminPackages(context),
                    getActiveAccessibilityPackages(context),
                    true);
        } catch (Exception e) {
            return null;
        }
    }

    public static ScanSummary scanAll(Context context, boolean includeSystem) {
        PackageManager pm = context.getPackageManager();
        String selfPkg = context.getPackageName();
        SecurityPrefs prefs = new SecurityPrefs(context);
        Set<String> trusted = prefs.getTrustedApps();

        Set<String> activeAdmins = getActiveAdminPackages(context);
        Set<String> activeAccessibility = getActiveAccessibilityPackages(context);

        List<PackageInfo> packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
        List<AppAuditItem> result = new ArrayList<>();
        int highRisk = 0;
        int suspicious = 0;

        for (PackageInfo pi : packages) {
            if (pi == null || selfPkg.equals(pi.packageName)) continue;
            AppAuditItem item = auditPackageInfo(
                    pm, pi, trusted, activeAdmins, activeAccessibility, includeSystem);
            if (item == null) continue;
            if (item.riskLevel == RISK_DANGEROUS) highRisk++;
            else if (item.riskLevel == RISK_SUSPICIOUS) suspicious++;
            result.add(item);
        }

        Collections.sort(result, (a, b) -> {
            int cmp = Integer.compare(b.riskScore, a.riskScore);
            if (cmp != 0) return cmp;
            return a.appName.compareToIgnoreCase(b.appName);
        });

        return new ScanSummary(result, result.size(), highRisk, suspicious);
    }

    private static AppAuditItem auditPackageInfo(PackageManager pm, PackageInfo pi,
                                                 Set<String> trusted,
                                                 Set<String> activeAdmins,
                                                 Set<String> activeAccessibility,
                                                 boolean includeSystem) {
        ApplicationInfo ai = pi.applicationInfo;
        if (ai == null) return null;
        String pkg = pi.packageName;

        boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                || (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
        if (isSystem && !includeSystem) return null;

        String label;
        try {
            label = ai.loadLabel(pm).toString();
        } catch (Exception e) {
            label = pkg;
        }

        boolean hasLauncher = pm.getLaunchIntentForPackage(pkg) != null;
        boolean isAdmin = activeAdmins.contains(pkg);
        boolean isAccess = activeAccessibility.contains(pkg);
        boolean unknownSource = !isSystem && isSideloaded(pm, pkg);

        Set<String> grantedPerms = extractGrantedPermissions(pi);
        boolean hasCam = grantedPerms.contains(Manifest.permission.CAMERA);
        boolean hasMic = grantedPerms.contains(Manifest.permission.RECORD_AUDIO);
        boolean hasLoc = grantedPerms.contains(Manifest.permission.ACCESS_FINE_LOCATION)
                || grantedPerms.contains(Manifest.permission.ACCESS_BACKGROUND_LOCATION);
        boolean hasOverlay = grantedPerms.contains(Manifest.permission.SYSTEM_ALERT_WINDOW);
        boolean hasSms = grantedPerms.contains(Manifest.permission.READ_SMS)
                || grantedPerms.contains(Manifest.permission.RECEIVE_SMS);
        boolean hasCallLog = grantedPerms.contains(Manifest.permission.READ_CALL_LOG);
        boolean hasInternet = grantedPerms.contains(Manifest.permission.INTERNET);
        boolean hasInstallPkgs = grantedPerms.contains(Manifest.permission.REQUEST_INSTALL_PACKAGES);

        int score = 0;
        List<String> tags = new ArrayList<>();

        if (isAdmin) {
            score += 38;
            tags.add("Device Admin");
        }
        if (isAccess) {
            score += 38;
            tags.add("Accessibility");
        }
        if (hasCam && hasMic && hasInternet) {
            score += 24;
            tags.add("Cam+Mic+Net");
        } else {
            if (hasCam && hasInternet) {
                score += 10;
                tags.add("Camera+Net");
            }
            if (hasMic && hasInternet) {
                score += 10;
                tags.add("Mic+Net");
            }
        }
        if (hasSms && hasInternet) {
            score += 24;
            tags.add("SMS+Net");
        } else if (hasCallLog && hasInternet) {
            score += 10;
            tags.add("Calls+Net");
        }
        if (hasLoc && hasInternet) {
            score += 10;
            tags.add("GPS+Net");
        }
        if (hasOverlay && hasInternet) {
            score += 10;
            tags.add("Overlay");
        }
        if (hasInstallPkgs && unknownSource) {
            score += 18;
            tags.add("Dropper/Installer");
        }
        if (!isSystem && !hasLauncher && (hasCam || hasMic || hasLoc || hasSms || hasCallLog || isAdmin || isAccess)) {
            score += 30;
            tags.add("Hidden Icon");
        }
        if (unknownSource && (isAdmin || isAccess || hasSms || !hasLauncher || (hasCam && hasMic))) {
            score += 14;
            tags.add("Unknown APK");
        }

        if (trusted.contains(pkg)) {
            score = Math.min(score, 15);
        }

        int clampedScore = Math.min(100, score);
        int level = clampedScore >= 60 ? RISK_DANGEROUS : (clampedScore >= 35 ? RISK_SUSPICIOUS : RISK_SAFE);

        return new AppAuditItem(
                pkg, label, isSystem, isAdmin, isAccess, hasLauncher, unknownSource,
                hasCam, hasMic, hasLoc, hasOverlay, (hasSms || hasCallLog), clampedScore, level, tags);
    }

    private static Set<String> extractGrantedPermissions(PackageInfo pi) {
        Set<String> set = new HashSet<>();
        if (pi.requestedPermissions == null || pi.requestedPermissionsFlags == null) {
            return set;
        }
        for (int i = 0; i < pi.requestedPermissions.length; i++) {
            if (i < pi.requestedPermissionsFlags.length
                    && (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) {
                set.add(pi.requestedPermissions[i]);
            }
        }
        return set;
    }

    private static boolean isSideloaded(PackageManager pm, String pkg) {
        try {
            String installer;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                InstallSourceInfo info = pm.getInstallSourceInfo(pkg);
                installer = info.getInstallingPackageName();
            } else {
                installer = pm.getInstallerPackageName(pkg);
            }
            if (installer == null || installer.isEmpty()) return true;
            return !installer.contains("vending")
                    && !installer.contains("transsion")
                    && !installer.contains("xiaomi")
                    && !installer.contains("samsung")
                    && !installer.contains("huawei")
                    && !installer.contains("oppo")
                    && !installer.contains("vivo");
        } catch (Exception e) {
            return false;
        }
    }

    private static Set<String> getActiveAdminPackages(Context ctx) {
        Set<String> set = new HashSet<>();
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) ctx.getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm != null) {
                List<ComponentName> admins = dpm.getActiveAdmins();
                if (admins != null) {
                    for (ComponentName cn : admins) {
                        set.add(cn.getPackageName());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return set;
    }

    private static Set<String> getActiveAccessibilityPackages(Context ctx) {
        Set<String> set = new HashSet<>();
        try {
            AccessibilityManager am = (AccessibilityManager) ctx.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am != null) {
                List<AccessibilityServiceInfo> list =
                        am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
                if (list != null) {
                    for (AccessibilityServiceInfo info : list) {
                        if (info.getResolveInfo() != null && info.getResolveInfo().serviceInfo != null) {
                            set.add(info.getResolveInfo().serviceInfo.packageName);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return set;
    }
}
