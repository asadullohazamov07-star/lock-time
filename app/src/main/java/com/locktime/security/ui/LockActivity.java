package com.locktime.security.ui;

import android.app.Activity;
import android.content.DialogInterface;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import com.locktime.security.core.LangManager;
import com.locktime.security.core.SecurityPrefs;
import com.locktime.security.service.LockOverlayManager;

public class LockActivity extends Activity {
    public static final String EXTRA_TEST_MODE = "extra_test_mode";
    public static final String EXTRA_BIOMETRIC_ONLY = "extra_biometric_only";

    private SecurityPrefs prefs;
    private boolean testMode;
    private boolean biometricOnly;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new SecurityPrefs(this);
        testMode = getIntent().getBooleanExtra(EXTRA_TEST_MODE, false);
        biometricOnly = getIntent().getBooleanExtra(EXTRA_BIOMETRIC_ONLY, false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        int flags = WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD;
        if (!testMode) {
            flags |= WindowManager.LayoutParams.FLAG_SECURE;
        }
        getWindow().addFlags(flags);

        if (biometricOnly) {
            launchBiometricOnly();
            return;
        }

        LockScreenView lockView = new LockScreenView(this, testMode, usedMasterPin -> finish());
        setContentView(lockView);
        hideSystemBars();
    }

    private void launchBiometricOnly() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            finish();
            return;
        }
        String lang = prefs.getLang();
        try {
            BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                    .setTitle(LangManager.get(lang, "bio_prompt_title"))
                    .setSubtitle(LangManager.get(lang, "bio_prompt_sub"))
                    .setNegativeButton(LangManager.get(lang, "bio_cancel"),
                            getMainExecutor(),
                            (DialogInterface dialog, int which) -> finish())
                    .build();

            prompt.authenticate(new CancellationSignal(), getMainExecutor(),
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                            LockOverlayManager.completeExternalBiometricUnlock(LockActivity.this);
                            finish();
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, CharSequence errString) {
                            finish();
                        }
                    });
        } catch (Exception e) {
            finish();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !biometricOnly) {
            hideSystemBars();
        }
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController ctrl = getWindow().getInsetsController();
            if (ctrl != null) {
                ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
        );
    }

    @Override
    public void onBackPressed() {
        if (testMode || biometricOnly || !prefs.isLocked()) {
            super.onBackPressed();
        }
    }
}
