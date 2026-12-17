package com.locktime.security.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.locktime.security.core.LangManager;
import com.locktime.security.core.SecurityPrefs;
import com.locktime.security.core.TimePasswordEngine;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class LockScreenView extends FrameLayout {

    public interface UnlockListener {
        void onUnlocked(boolean usedMasterPin);
    }

    private final SecurityPrefs prefs;
    private final UnlockListener unlockListener;
    private final boolean testMode;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Vibrator vibrator;

    private LockTheme theme;
    private AuroraBackdropView backdropView;
    private TextView batteryText;
    private TextView badgeText;
    private TextView clockText;
    private TextView secondsText;
    private TextView dateText;
    private TextView promptText;
    private TextView statusErrorText;
    private LinearLayout dotsRow;
    private TextView modeToggleBtn;
    private View confirmMasterBtn;
    private TextView exitTestBtn;

    private final StringBuilder enteredPin = new StringBuilder();
    private final List<View> dotViews = new ArrayList<>();
    private final List<TextView> keyButtons = new ArrayList<>();

    private boolean masterPinMode = false;
    private boolean unlocking = false;
    private boolean appGateMode = false;
    private int currentDotCapacity = 4;
    private GradientDrawable keyNormalDrawable;
    private GradientDrawable keyPressedDrawable;
    private int keySizePx;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            updateClockAndState();
            long now = System.currentTimeMillis();
            long delay = 1000L - (now % 1000L) + 10L;
            handler.postDelayed(this, delay);
        }
    };

    public LockScreenView(Context context, boolean testMode, UnlockListener unlockListener) {
        super(context);
        this.prefs = new SecurityPrefs(context);
        this.testMode = testMode;
        this.unlockListener = unlockListener;
        this.vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        this.theme = LockTheme.get(prefs.getThemeIndex());

        setFocusable(true);
        setFocusableInTouchMode(true);
        setClickable(true);
        requestFocus();

        int screenH = getResources().getDisplayMetrics().heightPixels;
        float density = getResources().getDisplayMetrics().density;
        float heightDp = screenH / Math.max(1f, density);
        int keyDp = heightDp < 680 ? 60 : (heightDp < 780 ? 68 : 74);
        keySizePx = dp(keyDp);

        buildUi();
        refreshThemeAndConfig();
    }

    public void setAppGateMode(boolean gateMode) {
        this.appGateMode = gateMode;
        if (badgeText != null) {
            badgeText.setText(gateMode ? "APP LOCK" : (testMode ? "TEST LOCK" : "LOCK TIME"));
        }
        if (exitTestBtn != null) {
            exitTestBtn.setVisibility(gateMode ? GONE : (testMode ? VISIBLE : GONE));
        }
        resetInputState(false);
    }

    public void resetForNewLock() {
        animate().cancel();
        setAlpha(1f);
        setScaleX(1f);
        setScaleY(1f);
        unlocking = false;
        masterPinMode = false;
        refreshThemeAndConfig();
        requestFocus();
    }

    public void refreshThemeAndConfig() {
        this.theme = LockTheme.get(prefs.getThemeIndex());
        keyNormalDrawable = makeCircleKeyDrawable(false);
        keyPressedDrawable = makeCircleKeyDrawable(true);
        for (TextView btn : keyButtons) {
            btn.setBackground(keyNormalDrawable);
        }
        backdropView.setTheme(theme);
        if (badgeText != null) {
            badgeText.setText(appGateMode ? "APP LOCK" : (testMode ? "TEST LOCK" : "LOCK TIME"));
            badgeText.setTextColor(theme.accent);
        }
        if (secondsText != null) {
            secondsText.setVisibility(prefs.isShowSeconds() ? VISIBLE : GONE);
        }
        if (modeToggleBtn != null) {
            boolean showMasterOption = prefs.hasMasterPin();
            modeToggleBtn.setVisibility(showMasterOption ? VISIBLE : INVISIBLE);
        }
        masterPinMode = false;
        resetInputState(false);
        updateClockAndState();
    }

    private void buildUi() {
        Context ctx = getContext();

        backdropView = new AuroraBackdropView(ctx, theme);
        addView(backdropView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(42), dp(24), dp(32));
        addView(root, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // Top bar (Shield badge + battery)
        LinearLayout topBar = new LinearLayout(ctx);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        root.addView(topBar, topLp);

        badgeText = new TextView(ctx);
        badgeText.setText(testMode ? "TEST LOCK" : "LOCK TIME");
        badgeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badgeText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badgeText.setLetterSpacing(0.14f);
        badgeText.setTextColor(theme.accent);
        badgeText.setPadding(dp(12), dp(6), dp(12), dp(6));
        badgeText.setBackground(makePillDrawable(Color.parseColor("#24FFFFFF"), Color.parseColor("#38FFFFFF"), dp(20)));
        topBar.addView(badgeText);

        View topSpacer = new View(ctx);
        topBar.addView(topSpacer, new LinearLayout.LayoutParams(0, 1, 1f));

        batteryText = new TextView(ctx);
        batteryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        batteryText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        batteryText.setTextColor(Color.parseColor("#D9F8FAFC"));
        batteryText.setPadding(dp(10), dp(5), dp(10), dp(5));
        batteryText.setBackground(makePillDrawable(Color.parseColor("#18FFFFFF"), Color.parseColor("#28FFFFFF"), dp(16)));
        topBar.addView(batteryText);

        // Flexible spacer above clock
        View spacerTop = new View(ctx);
        root.addView(spacerTop, new LinearLayout.LayoutParams(1, 0, 0.7f));

        // Clock Container (Glass card subtle)
        LinearLayout clockRow = new LinearLayout(ctx);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        root.addView(clockRow, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        clockText = new TextView(ctx);
        clockText.setText("00:00");
        clockText.setTextSize(TypedValue.COMPLEX_UNIT_SP, keySizePx < dp(68) ? 56 : 68);
        clockText.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        clockText.setTextColor(Color.WHITE);
        clockText.setLetterSpacing(-0.02f);
        clockRow.addView(clockText);

        secondsText = new TextView(ctx);
        secondsText.setText(":00");
        secondsText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        secondsText.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        secondsText.setTextColor(Color.parseColor("#B3FFFFFF"));
        secondsText.setPadding(dp(4), 0, 0, dp(13));
        clockRow.addView(secondsText);

        dateText = new TextView(ctx);
        dateText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        dateText.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        dateText.setTextColor(Color.parseColor("#CCF1F5F9"));
        dateText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        dateLp.topMargin = dp(2);
        root.addView(dateText, dateLp);

        View spacerMid = new View(ctx);
        root.addView(spacerMid, new LinearLayout.LayoutParams(1, 0, 0.65f));

        // PIN prompt + dots
        promptText = new TextView(ctx);
        promptText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        promptText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        promptText.setTextColor(Color.parseColor("#F1F5F9"));
        promptText.setGravity(Gravity.CENTER);
        root.addView(promptText);

        dotsRow = new LinearLayout(ctx);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, dp(32));
        dotsLp.topMargin = dp(12);
        root.addView(dotsRow, dotsLp);

        statusErrorText = new TextView(ctx);
        statusErrorText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusErrorText.setTextColor(Color.parseColor("#FCA5A5"));
        statusErrorText.setGravity(Gravity.CENTER);
        statusErrorText.setMinHeight(dp(22));
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        errLp.topMargin = dp(6);
        root.addView(statusErrorText, errLp);

        // Keypad container
        LinearLayout keypad = new LinearLayout(ctx);
        keypad.setOrientation(LinearLayout.VERTICAL);
        keypad.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams kpLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        kpLp.topMargin = dp(16);
        root.addView(keypad, kpLp);

        String[][] rows = {
                {"1", "2", "3"},
                {"4", "5", "6"},
                {"7", "8", "9"}
        };

        keyNormalDrawable = makeCircleKeyDrawable(false);
        keyPressedDrawable = makeCircleKeyDrawable(true);
        int rowGap = keySizePx < dp(68) ? dp(10) : dp(14);
        int colGap = keySizePx < dp(68) ? dp(18) : dp(22);

        for (String[] rowDigits : rows) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = rowGap;
            keypad.addView(row, rLp);

            for (int c = 0; c < rowDigits.length; c++) {
                View key = createDigitKey(rowDigits[c]);
                LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(keySizePx, keySizePx);
                if (c < 2) kLp.rightMargin = colGap;
                row.addView(key, kLp);
            }
        }

        // Bottom keypad row: [Master PIN] [0] [Delete / Confirm]
        LinearLayout bottomRow = new LinearLayout(ctx);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER);
        keypad.addView(bottomRow);

        // Left action: toggle Master PIN
        modeToggleBtn = new TextView(ctx);
        modeToggleBtn.setGravity(Gravity.CENTER);
        modeToggleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        modeToggleBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        modeToggleBtn.setTextColor(Color.parseColor("#E2E8F0"));
        modeToggleBtn.setBackground(makePillDrawable(Color.parseColor("#18FFFFFF"), Color.parseColor("#33FFFFFF"), keySizePx / 2));
        modeToggleBtn.setOnClickListener(v -> toggleMasterMode());
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(keySizePx, keySizePx);
        leftLp.rightMargin = colGap;
        bottomRow.addView(modeToggleBtn, leftLp);

        // Center: 0
        View zeroKey = createDigitKey("0");
        LinearLayout.LayoutParams zeroLp = new LinearLayout.LayoutParams(keySizePx, keySizePx);
        zeroLp.rightMargin = colGap;
        bottomRow.addView(zeroKey, zeroLp);

        // Right: Delete
        TextView delBtn = createActionKey("⌫", () -> onDeletePressed());
        LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(keySizePx, keySizePx);
        bottomRow.addView(delBtn, delLp);

        // Confirm pill for Master PIN mode (since Master PIN is 4-8 digits)
        confirmMasterBtn = createConfirmButton();
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(dp(180), dp(44));
        okLp.topMargin = dp(16);
        root.addView(confirmMasterBtn, okLp);

        View spacerBottom = new View(ctx);
        root.addView(spacerBottom, new LinearLayout.LayoutParams(1, 0, 0.35f));

        if (testMode) {
            exitTestBtn = new TextView(ctx);
            exitTestBtn.setText("✕  Test");
            exitTestBtn.setTextColor(Color.parseColor("#B3FFFFFF"));
            exitTestBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            exitTestBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
            exitTestBtn.setBackground(makePillDrawable(Color.parseColor("#24FFFFFF"), Color.parseColor("#38FFFFFF"), dp(20)));
            exitTestBtn.setOnClickListener(v -> {
                if (unlockListener != null) unlockListener.onUnlocked(false);
            });
            LinearLayout.LayoutParams exitLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            exitLp.topMargin = dp(8);
            root.addView(exitTestBtn, exitLp);
        }
    }

    private TextView createDigitKey(final String digit) {
        TextView btn = new TextView(getContext());
        btn.setText(digit);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        btn.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        btn.setTextColor(Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(keyNormalDrawable);
        keyButtons.add(btn);

        btn.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.91f).scaleY(0.91f).setDuration(70).start();
                v.setBackground(keyPressedDrawable);
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(140)
                        .setInterpolator(new OvershootInterpolator(1.6f)).start();
                v.setBackground(keyNormalDrawable);
            }
            return false;
        });

        btn.setOnClickListener(v -> onDigitPressed(digit));
        return btn;
    }

    private TextView createActionKey(String label, final Runnable action) {
        TextView btn = new TextView(getContext());
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        btn.setTextColor(Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(keyNormalDrawable);

        btn.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.91f).scaleY(0.91f).setDuration(70).start();
                v.setBackground(keyPressedDrawable);
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                v.setBackground(keyNormalDrawable);
            }
            return false;
        });

        btn.setOnClickListener(v -> action.run());
        return btn;
    }

    private View createConfirmButton() {
        TextView btn = new TextView(getContext());
        btn.setText("✓  OK");
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setTextColor(Color.parseColor("#0F172A"));
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(makePillDrawable(Color.WHITE, Color.WHITE, dp(22)));
        btn.setVisibility(GONE);
        btn.setOnClickListener(v -> verifyMasterAttempt());
        return btn;
    }

    private void toggleMasterMode() {
        if (prefs.getRemainingCooldownSeconds() > 0 || unlocking) return;
        performKeyHaptic();
        masterPinMode = !masterPinMode;
        resetInputState(false);
    }

    private void resetInputState(boolean clearError) {
        enteredPin.setLength(0);
        String lang = prefs.getLang();
        if (masterPinMode) {
            promptText.setText(LangManager.get(lang, "lock_enter_master"));
            modeToggleBtn.setText(LangManager.get(lang, "lock_time_btn"));
            confirmMasterBtn.setVisibility(VISIBLE);
            currentDotCapacity = 8;
        } else {
            promptText.setText(appGateMode
                    ? LangManager.get(lang, "lock_app_gate")
                    : LangManager.get(lang, "lock_enter_pin"));
            modeToggleBtn.setText(LangManager.get(lang, "lock_master_btn"));
            confirmMasterBtn.setVisibility(GONE);
            currentDotCapacity = TimePasswordEngine.getExpectedTimePinLength(prefs);
        }
        if (clearError) {
            statusErrorText.setText("");
        }
        rebuildDots();
    }

    private void rebuildDots() {
        dotsRow.removeAllViews();
        dotViews.clear();
        int count = masterPinMode ? Math.max(4, enteredPin.length()) : currentDotCapacity;
        if (masterPinMode && enteredPin.length() == 0) count = 4;

        for (int i = 0; i < count; i++) {
            View dot = new View(getContext());
            boolean filled = i < enteredPin.length();
            dot.setBackground(makeDotDrawable(filled, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(13), dp(13));
            if (i < count - 1) lp.rightMargin = dp(14);
            dotsRow.addView(dot, lp);
            dotViews.add(dot);
        }
    }

    private void onDigitPressed(String digit) {
        if (unlocking) return;
        updateClockAndState();
        long cooldown = prefs.getRemainingCooldownSeconds();
        if (cooldown > 0) {
            shakeDots();
            return;
        }
        performKeyHaptic();
        statusErrorText.setText("");

        int maxLen = masterPinMode ? 8 : currentDotCapacity;
        if (enteredPin.length() >= maxLen) return;

        enteredPin.append(digit);
        rebuildDots();

        if (!dotViews.isEmpty()) {
            int idx = enteredPin.length() - 1;
            if (idx >= 0 && idx < dotViews.size()) {
                View d = dotViews.get(idx);
                d.setScaleX(0.6f);
                d.setScaleY(0.6f);
                d.animate().scaleX(1.15f).scaleY(1.15f).setDuration(90)
                        .withEndAction(() -> d.animate().scaleX(1f).scaleY(1f).setDuration(80).start())
                        .start();
            }
        }

        if (!masterPinMode && enteredPin.length() == currentDotCapacity) {
            verifyTimeAttempt();
        }
    }

    private void onDeletePressed() {
        if (unlocking) return;
        performKeyHaptic();
        if (enteredPin.length() > 0) {
            enteredPin.deleteCharAt(enteredPin.length() - 1);
            rebuildDots();
        }
    }

    private void verifyTimeAttempt() {
        String candidate = enteredPin.toString();
        Calendar now = Calendar.getInstance();
        updateClockAndState();
        if (TimePasswordEngine.matchesTimePassword(prefs, candidate, now)) {
            triggerSuccessUnlock(false);
        } else {
            // Never log raw PIN digits in security logs
            triggerWrongAttempt("TIME:" + candidate.length() + "d");
        }
    }

    private void verifyMasterAttempt() {
        if (unlocking) return;
        long cooldown = prefs.getRemainingCooldownSeconds();
        if (cooldown > 0) {
            shakeDots();
            return;
        }
        String candidate = enteredPin.toString();
        if (candidate.length() < 4) {
            shakeDots();
            return;
        }
        if (prefs.verifyMasterPin(candidate)) {
            triggerSuccessUnlock(true);
        } else {
            triggerWrongAttempt("MASTER:" + candidate.length() + "d");
        }
    }

    private void triggerSuccessUnlock(boolean usedMaster) {
        unlocking = true;
        prefs.resetFailedAttempts();
        if (!testMode) {
            prefs.setLocked(false);
            prefs.addLog(usedMaster ? "log_unlock_master" : "log_unlock_time", "");
        }

        for (View dot : dotViews) {
            dot.setBackground(makeDotDrawable(true, true));
        }
        statusErrorText.setTextColor(Color.parseColor("#6EE7B7"));
        statusErrorText.setText("✓");

        animate().alpha(0f).scaleX(1.04f).scaleY(1.04f)
                .setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (unlockListener != null) {
                            unlockListener.onUnlocked(usedMaster);
                        }
                    }
                }).start();
    }

    private void triggerWrongAttempt(String detail) {
        performErrorVibrate();
        int attempts = prefs.recordFailedAttempt();
        if (!testMode) {
            prefs.addLog("log_wrong_pin", detail + " (#" + attempts + ")");
        }
        shakeDots();

        long cooldown = prefs.getRemainingCooldownSeconds();
        String lang = prefs.getLang();
        statusErrorText.setTextColor(Color.parseColor("#FCA5A5"));
        if (cooldown > 0) {
            statusErrorText.setText(LangManager.format(lang, "lock_cooldown", cooldown));
        } else {
            statusErrorText.setText(LangManager.get(lang, "lock_wrong_pin"));
        }

        handler.postDelayed(() -> {
            enteredPin.setLength(0);
            rebuildDots();
        }, 280);
    }

    private void shakeDots() {
        ObjectAnimator anim = ObjectAnimator.ofFloat(dotsRow, "translationX",
                0f, -26f, 26f, -20f, 20f, -10f, 10f, 0f);
        anim.setDuration(360);
        anim.start();
    }

    public void updateClockAndState() {
        Calendar now = Calendar.getInstance();
        boolean use12h = prefs.getFormulaMode() == TimePasswordEngine.MODE_HHMM_12;
        int hour = use12h ? now.get(Calendar.HOUR) : now.get(Calendar.HOUR_OF_DAY);
        if (use12h && hour == 0) hour = 12;
        int min = now.get(Calendar.MINUTE);
        int sec = now.get(Calendar.SECOND);

        clockText.setText(String.format(Locale.US, "%02d:%02d", hour, min));
        secondsText.setText(String.format(Locale.US, ":%02d", sec));

        String lang = prefs.getLang();
        Locale dateLocale = LangManager.LANG_RU.equals(lang)
                ? new Locale("ru")
                : (LangManager.LANG_EN.equals(lang) ? Locale.ENGLISH : new Locale("uz"));
        SimpleDateFormat df = new SimpleDateFormat("EEEE, d MMMM", dateLocale);
        String formattedDate = df.format(now.getTime());
        if (!formattedDate.isEmpty()) {
            formattedDate = formattedDate.substring(0, 1).toUpperCase(dateLocale) + formattedDate.substring(1);
        }
        dateText.setText(formattedDate);

        // Battery info
        BatteryManager bm = (BatteryManager) getContext().getSystemService(Context.BATTERY_SERVICE);
        if (bm != null) {
            int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (pct >= 0 && pct <= 100) {
                boolean charging = bm.isCharging();
                batteryText.setText((charging ? "⚡ " : "") + pct + "%");
                batteryText.setVisibility(VISIBLE);
            } else {
                batteryText.setVisibility(INVISIBLE);
            }
        }

        // Cooldown countdown refresh
        long cooldown = prefs.getRemainingCooldownSeconds();
        if (cooldown > 0) {
            statusErrorText.setTextColor(Color.parseColor("#FCA5A5"));
            statusErrorText.setText(LangManager.format(lang, "lock_cooldown", cooldown));
            setKeypadEnabled(false);
        } else {
            setKeypadEnabled(true);
            String curErr = statusErrorText.getText() == null ? "" : statusErrorText.getText().toString();
            if (curErr.contains("kuting") || curErr.contains("Ждите") || curErr.contains("Wait")) {
                statusErrorText.setText("");
            }
        }
    }

    private void setKeypadEnabled(boolean enabled) {
        float alpha = enabled ? 1f : 0.42f;
        for (TextView btn : keyButtons) {
            btn.setAlpha(alpha);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setAlpha(1f);
        setScaleX(1f);
        setScaleY(1f);
        unlocking = false;
        backdropView.startAnimationLoop();
        handler.removeCallbacks(tickRunnable);
        handler.post(tickRunnable);
        requestFocus();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(tickRunnable);
        backdropView.stopAnimationLoop();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (!testMode && !appGateMode) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_BACK
                    || code == KeyEvent.KEYCODE_MENU
                    || code == KeyEvent.KEYCODE_APP_SWITCH
                    || code == KeyEvent.KEYCODE_SEARCH) {
                return true; // Consume navigation keys while locked
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void performKeyHaptic() {
        if (!prefs.isVibrateOnKey() || vibrator == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(18, 80));
        } else {
            vibrator.vibrate(18);
        }
    }

    private void performErrorVibrate() {
        if (vibrator == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0, 65, 55, 85}, -1));
        } else {
            vibrator.vibrate(160);
        }
    }

    private GradientDrawable makeCircleKeyDrawable(boolean pressed) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(pressed ? Color.parseColor("#4DFFFFFF") : theme.keyBg);
        d.setStroke(dp(1), theme.keyBorder);
        return d;
    }

    private GradientDrawable makePillDrawable(int fill, int stroke, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        d.setColor(fill);
        d.setStroke(dp(1), stroke);
        return d;
    }

    private GradientDrawable makeDotDrawable(boolean filled, boolean success) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        if (success) {
            d.setColor(Color.parseColor("#34D399"));
            d.setStroke(dp(1), Color.parseColor("#6EE7B7"));
        } else if (filled) {
            d.setColor(Color.WHITE);
            d.setStroke(dp(1), Color.WHITE);
        } else {
            d.setColor(Color.TRANSPARENT);
            d.setStroke(dp(1.5f), Color.parseColor("#99FFFFFF"));
        }
        return d;
    }

    private int dp(float val) {
        return (int) (val * getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * Procedural animated glassmorphism aurora backdrop.
     */
    private static class AuroraBackdropView extends View {
        private LockTheme theme;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean running = false;
        private float phase = 0f;
        private final Handler animHandler = new Handler(Looper.getMainLooper());

        private final Runnable frameLoop = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                phase += 0.015f;
                invalidate();
                animHandler.postDelayed(this, 33);
            }
        };

        AuroraBackdropView(Context context, LockTheme theme) {
            super(context);
            this.theme = theme;
        }

        void setTheme(LockTheme theme) {
            this.theme = theme;
            bgPaint.setShader(null);
            invalidate();
        }

        void startAnimationLoop() {
            if (running) return;
            running = true;
            animHandler.post(frameLoop);
        }

        void stopAnimationLoop() {
            running = false;
            animHandler.removeCallbacks(frameLoop);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            bgPaint.setShader(new LinearGradient(0, 0, w * 0.4f, h,
                    new int[]{theme.bgTop, theme.bgMid, theme.bgBottom},
                    null, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (bgPaint.getShader() == null) {
                bgPaint.setShader(new LinearGradient(0, 0, w * 0.4f, h,
                        new int[]{theme.bgTop, theme.bgMid, theme.bgBottom},
                        null, Shader.TileMode.CLAMP));
            }
            canvas.drawRect(0, 0, w, h, bgPaint);

            drawOrb(canvas,
                    w * (0.22f + 0.08f * (float) Math.sin(phase)),
                    h * (0.20f + 0.05f * (float) Math.cos(phase * 0.8f)),
                    w * 0.62f, theme.orb1);

            drawOrb(canvas,
                    w * (0.82f + 0.07f * (float) Math.cos(phase * 0.7f)),
                    h * (0.48f + 0.07f * (float) Math.sin(phase * 1.1f)),
                    w * 0.58f, theme.orb2);

            drawOrb(canvas,
                    w * (0.35f + 0.09f * (float) Math.sin(phase * 0.6f + 1.5f)),
                    h * (0.84f + 0.04f * (float) Math.cos(phase)),
                    w * 0.65f, theme.orb3);
        }

        private void drawOrb(Canvas canvas, float cx, float cy, float radius, int color) {
            orbPaint.setShader(new RadialGradient(cx, cy, radius,
                    new int[]{color, Color.TRANSPARENT},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius, orbPaint);
        }
    }
}
