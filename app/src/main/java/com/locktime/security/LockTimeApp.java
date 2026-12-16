package com.locktime.security;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

public class LockTimeApp extends Application {
    public static final String CHANNEL_ID_MONITOR = "lock_time_monitor";
    public static final int NOTIF_ID_MONITOR = 1001;

    private static volatile boolean overlayShowing = false;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannels();
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID_MONITOR,
                        "Lock Time Security Service",
                        NotificationManager.IMPORTANCE_LOW
                );
                channel.setDescription("Keeps dynamic real-time screen lock active");
                channel.setShowBadge(false);
                channel.setSound(null, null);
                nm.createNotificationChannel(channel);
            }
        }
    }

    public static boolean isOverlayShowing() {
        return overlayShowing;
    }

    public static void setOverlayShowing(boolean showing) {
        overlayShowing = showing;
    }
}
