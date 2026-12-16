package com.locktime.security.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.locktime.security.core.SecurityPrefs;
import com.locktime.security.service.LockMonitorService;

public class ServiceRestartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        SecurityPrefs prefs = new SecurityPrefs(context);
        if (prefs.isEnabled()) {
            LockMonitorService.ensureStarted(context);
        }
    }
}
