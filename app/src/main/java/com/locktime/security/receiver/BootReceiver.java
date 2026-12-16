package com.locktime.security.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.locktime.security.core.SecurityPrefs;
import com.locktime.security.service.LockMonitorService;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        SecurityPrefs prefs = new SecurityPrefs(context);
        if (prefs.isEnabled()) {
            if (prefs.isLockOnBoot()) {
                prefs.setLocked(true);
                prefs.addLog("log_locked", "Boot");
            }
            LockMonitorService.ensureStarted(context);
        }
    }
}
