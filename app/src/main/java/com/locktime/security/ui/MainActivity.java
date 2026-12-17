package com.locktime.security.ui;

import android.Manifest;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.locktime.security.core.LangManager;
import com.locktime.security.core.SecurityPrefs;
import com.locktime.security.core.TimePasswordEngine;
import com.locktime.security.receiver.LockDeviceAdminReceiver;
import com.locktime.security.service.LockAccessibilityService;
import com.locktime.security.service.LockMonitorService;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_POST_NOTIF = 201;

    private SecurityPrefs prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout rootContainer;
    private boolean sessionAuthenticated = false;
    private boolean leavingForSettings = false;
    private boolean suppressSwitchEvent = false;
    private boolean pinRevealed = true;

    // Live dashboard widgets
    private TextView liveClockView;
    private TextView livePasswordView;
    private TextView countdownTextView;
    private ProgressBar countdownProgress;
    private TextView statusBadgeView;
    private Switch masterEnableSwitch;

    private final Runnable liveTicker = new Runnable() {
        @Override
        public void run() {
            updateLiveHero();
            long now = System.currentTimeMillis();
            handler.postDelayed(this, 1000L - (now % 1000L) + 15L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new SecurityPrefs(this);

        if (prefs.isEnabled()) {
            LockMonitorService.ensureStarted(this);
        }

        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(Color.parseColor("#070B14"));
        setContentView(rootContainer);

        if (prefs.isEnabled() && prefs.isRequirePinForApp() && !sessionAuthenticated) {
            showAppGate();
        } else {
            sessionAuthenticated = true;
            renderDashboard();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        leavingForSettings = false;
        if (prefs.isEnabled() && prefs.isRequirePinForApp() && !sessionAuthenticated) {
            showAppGate();
            return;
        }
        if (sessionAuthenticated) {
            renderDashboard();
            handler.removeCallbacks(liveTicker);
            handler.post(liveTicker);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(liveTicker);
        if (livePasswordView != null && prefs.isEnabled() && prefs.isRequirePinForApp()) {
            livePasswordView.setText("••••");
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!leavingForSettings && !isChangingConfigurations()
                && prefs.isEnabled() && prefs.isRequirePinForApp()) {
            sessionAuthenticated = false;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_POST_NOTIF && sessionAuthenticated) {
            renderDashboard();
        }
    }

    private void showAppGate() {
        rootContainer.removeAllViews();
        LockScreenView gate = new LockScreenView(this, true, usedMasterPin -> {
            sessionAuthenticated = true;
            renderDashboard();
            handler.removeCallbacks(liveTicker);
            handler.post(liveTicker);
        });
        gate.setAppGateMode(true);
        rootContainer.addView(gate, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void renderDashboard() {
        handler.removeCallbacks(liveTicker);
        rootContainer.removeAllViews();

        String lang = prefs.getLang();
        LockTheme theme = LockTheme.get(prefs.getThemeIndex());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(makeVerticalBg(theme));
        rootContainer.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(40), dp(18), dp(34));
        scroll.addView(content);

        // 1. Header + Language Selector
        content.addView(buildHeaderRow(lang, theme));

        // 2. Hero Live Clock & Real-Time Password Card
        content.addView(buildHeroCard(lang, theme), cardMargins(dp(14)));

        // 3. Password Formula & Offset Card
        content.addView(buildFormulaCard(lang, theme), cardMargins(dp(14)));

        // 4. Backup Master PIN Card
        content.addView(buildMasterPinCard(lang, theme), cardMargins(dp(14)));

        // 5. System Permissions Checklist Card
        content.addView(buildPermissionsCard(lang, theme), cardMargins(dp(14)));

        // 6. Theme & Options Card
        content.addView(buildThemeAndOptionsCard(lang, theme), cardMargins(dp(14)));

        // 7. Security Activity Log Card
        content.addView(buildSecurityLogsCard(lang, theme), cardMargins(dp(14)));

        updateLiveHero();
        handler.post(liveTicker);
    }

    private View buildHeaderRow(String lang, LockTheme theme) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        row.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(LangManager.get(lang, "app_title"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(Color.WHITE);
        titleCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText(LangManager.get(lang, "subtitle_realtime"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(Color.parseColor("#94A3B8"));
        titleCol.addView(sub);

        // Language chips: UZ / RU / EN
        LinearLayout langBox = new LinearLayout(this);
        langBox.setOrientation(LinearLayout.HORIZONTAL);
        langBox.setPadding(dp(3), dp(3), dp(3), dp(3));
        langBox.setBackground(makeCardDrawable(Color.parseColor("#141E33"), Color.parseColor("#2A3B5E"), dp(20)));
        row.addView(langBox);

        String[] langs = {LangManager.LANG_UZ, LangManager.LANG_RU, LangManager.LANG_EN};
        String[] labels = {"UZ", "RU", "EN"};
        for (int i = 0; i < langs.length; i++) {
            final String code = langs[i];
            boolean selected = code.equals(lang);
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            chip.setPadding(dp(10), dp(6), dp(10), dp(6));
            chip.setTextColor(selected ? Color.parseColor("#090D16") : Color.parseColor("#CBD5E1"));
            if (selected) {
                chip.setBackground(makeCardDrawable(theme.accent, theme.accent, dp(16)));
            }
            chip.setOnClickListener(v -> {
                if (!code.equals(prefs.getLang())) {
                    prefs.setLang(code);
                    if (prefs.isEnabled()) LockMonitorService.ensureStarted(this);
                    renderDashboard();
                }
            });
            langBox.addView(chip);
        }
        return row;
    }

    private View buildHeroCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();

        // Status pill + Enable Switch row
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(topRow);

        statusBadgeView = new TextView(this);
        boolean active = prefs.isEnabled();
        statusBadgeView.setText(LangManager.get(lang, active ? "status_active" : "status_inactive"));
        statusBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        statusBadgeView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        statusBadgeView.setLetterSpacing(0.08f);
        statusBadgeView.setPadding(dp(10), dp(5), dp(10), dp(5));
        statusBadgeView.setTextColor(active ? Color.parseColor("#34D399") : Color.parseColor("#94A3B8"));
        statusBadgeView.setBackground(makeCardDrawable(
                active ? Color.parseColor("#2210B981") : Color.parseColor("#1A94A3B8"),
                active ? Color.parseColor("#5534D399") : Color.parseColor("#3394A3B8"),
                dp(14)));
        topRow.addView(statusBadgeView);

        View sp = new View(this);
        topRow.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        liveClockView = new TextView(this);
        liveClockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        liveClockView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        liveClockView.setTextColor(Color.parseColor("#E2E8F0"));
        topRow.addView(liveClockView);

        // Live Password Display Box
        LinearLayout passBox = new LinearLayout(this);
        passBox.setOrientation(LinearLayout.VERTICAL);
        passBox.setPadding(dp(16), dp(14), dp(16), dp(14));
        passBox.setBackground(makeCardDrawable(Color.parseColor("#1AFFFFFF"), theme.keyBorder, dp(16)));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = dp(14);
        card.addView(passBox, pbLp);

        LinearLayout passHeader = new LinearLayout(this);
        passHeader.setOrientation(LinearLayout.HORIZONTAL);
        passHeader.setGravity(Gravity.CENTER_VERTICAL);
        passBox.addView(passHeader);

        TextView lbl = new TextView(this);
        lbl.setText(LangManager.get(lang, "live_password"));
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        lbl.setTextColor(Color.parseColor("#CBD5E1"));
        passHeader.addView(lbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView eyeBtn = new TextView(this);
        eyeBtn.setText(pinRevealed ? "👁" : "🔒");
        eyeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        eyeBtn.setPadding(dp(8), dp(2), dp(4), dp(2));
        eyeBtn.setOnClickListener(v -> {
            pinRevealed = !pinRevealed;
            eyeBtn.setText(pinRevealed ? "👁" : "🔒");
            updateLiveHero();
        });
        passHeader.addView(eyeBtn);

        livePasswordView = new TextView(this);
        livePasswordView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 38);
        livePasswordView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        livePasswordView.setLetterSpacing(0.18f);
        livePasswordView.setTextColor(theme.accent);
        livePasswordView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpvLp.topMargin = dp(6);
        passBox.addView(livePasswordView, lpvLp);

        countdownTextView = new TextView(this);
        countdownTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        countdownTextView.setTextColor(Color.parseColor("#94A3B8"));
        countdownTextView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ctLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ctLp.topMargin = dp(4);
        passBox.addView(countdownTextView, ctLp);

        countdownProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        countdownProgress.setMax(60);
        android.graphics.drawable.GradientDrawable track = makeCardDrawable(
                Color.parseColor("#22FFFFFF"), Color.TRANSPARENT, dp(4));
        android.graphics.drawable.GradientDrawable fill = makeCardDrawable(
                theme.accent, Color.TRANSPARENT, dp(4));
        android.graphics.drawable.ClipDrawable clip = new android.graphics.drawable.ClipDrawable(
                fill, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{track, clip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        countdownProgress.setProgressDrawable(layers);
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
        progLp.topMargin = dp(10);
        passBox.addView(countdownProgress, progLp);

        // Master Enable Switch Row
        LinearLayout switchRow = new LinearLayout(this);
        switchRow.setOrientation(LinearLayout.HORIZONTAL);
        switchRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(16);
        card.addView(switchRow, srLp);

        LinearLayout swTextCol = new LinearLayout(this);
        swTextCol.setOrientation(LinearLayout.VERTICAL);
        switchRow.addView(swTextCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView swTitle = new TextView(this);
        swTitle.setText(LangManager.get(lang, "toggle_enable"));
        swTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        swTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        swTitle.setTextColor(Color.WHITE);
        swTextCol.addView(swTitle);

        TextView swDesc = new TextView(this);
        swDesc.setText(LangManager.get(lang, "toggle_enable_desc"));
        swDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        swDesc.setTextColor(Color.parseColor("#94A3B8"));
        swTextCol.addView(swDesc);

        masterEnableSwitch = new Switch(this);
        suppressSwitchEvent = true;
        masterEnableSwitch.setChecked(prefs.isEnabled());
        suppressSwitchEvent = false;
        masterEnableSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppressSwitchEvent) handleMasterToggle(isChecked);
        });
        switchRow.addView(masterEnableSwitch);

        // Action buttons: Test Lock | Lock Now
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(14);
        card.addView(btnRow, brLp);

        TextView testBtn = makeActionButton(
                LangManager.get(lang, "test_lock_btn"),
                Color.parseColor("#1E293B"), Color.WHITE, Color.parseColor("#475569"));
        testBtn.setOnClickListener(v -> {
            leavingForSettings = true;
            Intent i = new Intent(this, LockActivity.class);
            i.putExtra(LockActivity.EXTRA_TEST_MODE, true);
            startActivity(i);
        });
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        tLp.rightMargin = dp(10);
        btnRow.addView(testBtn, tLp);

        TextView lockNowBtn = makeActionButton(
                LangManager.get(lang, "lock_now_btn"),
                theme.accent, Color.parseColor("#090D16"), theme.accent);
        lockNowBtn.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, LangManager.get(lang, "need_overlay_msg"), Toast.LENGTH_LONG).show();
                openOverlayPermission();
                return;
            }
            if (!prefs.hasMasterPin()) {
                Toast.makeText(this, LangManager.get(lang, "need_master_msg"), Toast.LENGTH_LONG).show();
                showMasterPinDialog(true);
                return;
            }
            if (!prefs.isEnabled()) {
                prefs.setEnabled(true);
            }
            Intent i = new Intent(this, LockMonitorService.class);
            i.setAction(LockMonitorService.ACTION_LOCK_NOW);
            startServiceCompat(i);
            renderDashboard();
        });
        btnRow.addView(lockNowBtn, new LinearLayout.LayoutParams(0, dp(46), 1f));

        TextView standaloneNote = new TextView(this);
        standaloneNote.setText(LangManager.get(lang, "standalone_badge"));
        standaloneNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        standaloneNote.setTextColor(Color.parseColor("#6EE7B7"));
        standaloneNote.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams snLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        snLp.topMargin = dp(12);
        card.addView(standaloneNote, snLp);

        return card;
    }

    private void handleMasterToggle(boolean wantEnable) {
        String lang = prefs.getLang();
        if (wantEnable) {
            if (!Settings.canDrawOverlays(this)) {
                suppressSwitchEvent = true;
                masterEnableSwitch.setChecked(false);
                suppressSwitchEvent = false;
                Toast.makeText(this, LangManager.get(lang, "need_overlay_msg"), Toast.LENGTH_LONG).show();
                openOverlayPermission();
                return;
            }
            if (!prefs.hasMasterPin()) {
                suppressSwitchEvent = true;
                masterEnableSwitch.setChecked(false);
                suppressSwitchEvent = false;
                Toast.makeText(this, LangManager.get(lang, "need_master_msg"), Toast.LENGTH_LONG).show();
                showMasterPinDialog(true);
                return;
            }
            prefs.setEnabled(true);
            LockMonitorService.ensureStarted(this);
            requestPostNotificationsIfNeeded();
        } else {
            prefs.setEnabled(false);
            prefs.setLocked(false);
            LockMonitorService.cancelWatchdog(this);
            com.locktime.security.service.LockOverlayManager.hide();
            stopService(new Intent(this, LockMonitorService.class));
        }
        renderDashboard();
    }

    private View buildFormulaCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();
        card.addView(makeSectionTitle(LangManager.get(lang, "sec_formula")));

        int currentMode = prefs.getFormulaMode();
        int[] modes = {
                TimePasswordEngine.MODE_HHMM_24,
                TimePasswordEngine.MODE_HHMM_12,
                TimePasswordEngine.MODE_MMHH_REV,
                TimePasswordEngine.MODE_PIN_PLUS_TIME,
                TimePasswordEngine.MODE_TIME_PLUS_PIN,
                TimePasswordEngine.MODE_HOUR_PIN_MIN
        };
        String[] keys = {
                "formula_hhmm24",
                "formula_hhmm12",
                "formula_mmhh",
                "formula_pin_time",
                "formula_time_pin",
                "formula_hour_pin_min"
        };

        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            boolean selected = (mode == currentMode);
            TextView item = new TextView(this);
            item.setText((selected ? "●  " : "○  ") + LangManager.get(lang, keys[i]));
            item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            item.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
            item.setTextColor(selected ? Color.WHITE : Color.parseColor("#CBD5E1"));
            item.setPadding(dp(14), dp(11), dp(14), dp(11));
            item.setBackground(makeCardDrawable(
                    selected ? Color.parseColor("#2638BDF8") : Color.parseColor("#0DFFFFFF"),
                    selected ? theme.accent : Color.parseColor("#1FFFFFFF"),
                    dp(12)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            item.setOnClickListener(v -> {
                prefs.setFormulaMode(mode);
                renderDashboard();
            });
            card.addView(item, lp);
        }

        // Time Offset Stepper (-59 .. +59 min)
        LinearLayout offsetRow = new LinearLayout(this);
        offsetRow.setOrientation(LinearLayout.HORIZONTAL);
        offsetRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams orLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        orLp.topMargin = dp(14);
        card.addView(offsetRow, orLp);

        int offset = prefs.getOffsetMinutes();
        String offsetStr = (offset > 0 ? "+" : "") + offset;
        TextView offsetLabel = new TextView(this);
        offsetLabel.setText(LangManager.format(lang, "offset_label", offsetStr));
        offsetLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        offsetLabel.setTextColor(Color.parseColor("#E2E8F0"));
        offsetRow.addView(offsetLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView minusBtn = makeSmallStepBtn("−");
        minusBtn.setOnClickListener(v -> {
            prefs.setOffsetMinutes(prefs.getOffsetMinutes() - 1);
            renderDashboard();
        });
        offsetRow.addView(minusBtn, new LinearLayout.LayoutParams(dp(38), dp(34)));

        TextView plusBtn = makeSmallStepBtn("+");
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(38), dp(34));
        pLp.leftMargin = dp(8);
        plusBtn.setOnClickListener(v -> {
            prefs.setOffsetMinutes(prefs.getOffsetMinutes() + 1);
            renderDashboard();
        });
        offsetRow.addView(plusBtn, pLp);

        // Secret Extra PIN editor (used in PIN+Time, Time+PIN, Hour+PIN+Min)
        TextView pinLabel = new TextView(this);
        pinLabel.setText(LangManager.get(lang, "secret_pin_label"));
        pinLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pinLabel.setTextColor(Color.parseColor("#94A3B8"));
        LinearLayout.LayoutParams plLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plLp.topMargin = dp(14);
        card.addView(pinLabel, plLp);

        LinearLayout pinRow = new LinearLayout(this);
        pinRow.setOrientation(LinearLayout.HORIZONTAL);
        pinRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = dp(6);
        card.addView(pinRow, prLp);

        EditText pinInput = new EditText(this);
        pinInput.setText(prefs.getSecretPin());
        pinInput.setHint(LangManager.get(lang, "secret_pin_hint"));
        pinInput.setHintTextColor(Color.parseColor("#64748B"));
        pinInput.setTextColor(Color.WHITE);
        pinInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        pinInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        pinInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        pinInput.setBackground(makeCardDrawable(Color.parseColor("#0E172A"), Color.parseColor("#334155"), dp(10)));
        LinearLayout.LayoutParams piLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        piLp.rightMargin = dp(10);
        pinRow.addView(pinInput, piLp);

        TextView savePinBtn = makeActionButton(LangManager.get(lang, "save_btn"),
                Color.parseColor("#1E293B"), theme.accent, theme.accent);
        savePinBtn.setOnClickListener(v -> {
            String digits = TimePasswordEngine.sanitizeDigits(pinInput.getText().toString());
            if (digits.length() < 2) {
                Toast.makeText(this, LangManager.get(lang, "pin_invalid_len"), Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.setSecretPin(digits);
            Toast.makeText(this, LangManager.get(lang, "saved_ok"), Toast.LENGTH_SHORT).show();
            updateLiveHero();
        });
        pinRow.addView(savePinBtn, new LinearLayout.LayoutParams(dp(96), dp(42)));

        return card;
    }

    private View buildMasterPinCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();
        card.addView(makeSectionTitle(LangManager.get(lang, "sec_master")));

        boolean hasMaster = prefs.hasMasterPin();
        TextView status = new TextView(this);
        status.setText(LangManager.get(lang, hasMaster ? "master_set" : "master_not_set"));
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        status.setTextColor(hasMaster ? Color.parseColor("#6EE7B7") : Color.parseColor("#FBBF24"));
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = dp(6);
        card.addView(status, stLp);

        TextView btn = makeActionButton(
                LangManager.get(lang, "set_master_btn"),
                Color.parseColor("#1E293B"), Color.WHITE, Color.parseColor("#475569"));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        bLp.topMargin = dp(12);
        btn.setOnClickListener(v -> showMasterPinDialog(false));
        card.addView(btn, bLp);
        return card;
    }

    private View buildPermissionsCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();
        card.addView(makeSectionTitle(LangManager.get(lang, "sec_permissions")));

        // 1. Overlay
        addPermRow(card, LangManager.get(lang, "perm_overlay"),
                Settings.canDrawOverlays(this),
                LangManager.get(lang, Settings.canDrawOverlays(this) ? "granted" : "missing"),
                v -> openOverlayPermission());

        // 2. Notifications
        boolean notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        addPermRow(card, LangManager.get(lang, "perm_notif"),
                notifGranted,
                LangManager.get(lang, notifGranted ? "granted" : "missing"),
                v -> requestPostNotificationsIfNeeded());

        // 3. Battery optimization
        boolean batteryIgnored = isBatteryOptimizationIgnored();
        addPermRow(card, LangManager.get(lang, "perm_battery"),
                batteryIgnored,
                LangManager.get(lang, batteryIgnored ? "granted" : "missing"),
                v -> requestIgnoreBatteryOptimization());

        // 4. Device Admin
        boolean adminActive = isDeviceAdminActive();
        addPermRow(card, LangManager.get(lang, "perm_admin"),
                adminActive,
                LangManager.get(lang, adminActive ? "granted" : "missing"),
                v -> requestDeviceAdmin());

        // 5. Accessibility Enhanced Shield
        boolean accessActive = isAccessibilityEnabled();
        addPermRow(card, LangManager.get(lang, "perm_access"),
                accessActive,
                LangManager.get(lang, accessActive ? "granted" : "missing"),
                v -> launchExternalSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        // 6. OEM Auto-start / Background protection (TECNO HiOS etc.)
        addPermRow(card, LangManager.get(lang, "perm_autostart"),
                false,
                LangManager.get(lang, "open_settings"),
                v -> openAutoStartOrAppInfo());

        // 7. System lock screen shortcut
        addPermRow(card, LangManager.get(lang, "perm_system_lock"),
                false,
                LangManager.get(lang, "open_settings"),
                v -> {
                    try {
                        launchExternalSettings(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                    } catch (Exception e) {
                        launchExternalSettings(new Intent(Settings.ACTION_SETTINGS));
                    }
                });

        return card;
    }

    private void addPermRow(LinearLayout parent, String label, boolean granted,
                            String badgeText, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(makeCardDrawable(Color.parseColor("#0DFFFFFF"), Color.parseColor("#1DFFFFFF"), dp(12)));
        row.setOnClickListener(onClick);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(Color.parseColor("#E2E8F0"));
        row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(this);
        badge.setText(badgeText);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        badge.setTextColor(granted ? Color.parseColor("#34D399") : Color.parseColor("#38BDF8"));
        badge.setBackground(makeCardDrawable(
                granted ? Color.parseColor("#2210B981") : Color.parseColor("#2238BDF8"),
                granted ? Color.parseColor("#4434D399") : Color.parseColor("#4438BDF8"),
                dp(10)));
        row.addView(badge);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        parent.addView(row, lp);
    }

    private View buildThemeAndOptionsCard(String lang, LockTheme currentTheme) {
        LinearLayout card = createGlassCard();
        card.addView(makeSectionTitle(LangManager.get(lang, "sec_theme")));

        // Swatches
        LinearLayout swatchRow = new LinearLayout(this);
        swatchRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        swLp.topMargin = dp(10);
        swLp.bottomMargin = dp(6);
        card.addView(swatchRow, swLp);

        int selIdx = prefs.getThemeIndex();
        for (int i = 0; i < LockTheme.THEMES.length; i++) {
            final int idx = i;
            LockTheme t = LockTheme.THEMES[i];
            View circle = new View(this);
            GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{t.bgMid, t.accent});
            gd.setShape(GradientDrawable.OVAL);
            gd.setStroke(dp(idx == selIdx ? 3 : 1),
                    idx == selIdx ? Color.WHITE : Color.parseColor("#44FFFFFF"));
            circle.setBackground(gd);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(42), dp(42));
            if (i < LockTheme.THEMES.length - 1) cLp.rightMargin = dp(12);
            circle.setOnClickListener(v -> {
                prefs.setThemeIndex(idx);
                renderDashboard();
            });
            swatchRow.addView(circle, cLp);
        }

        addOptionSwitch(card, LangManager.get(lang, "opt_seconds"), prefs.isShowSeconds(),
                checked -> prefs.setShowSeconds(checked));
        addOptionSwitch(card, LangManager.get(lang, "opt_vibrate"), prefs.isVibrateOnKey(),
                checked -> prefs.setVibrateOnKey(checked));
        addOptionSwitch(card, LangManager.get(lang, "opt_boot"), prefs.isLockOnBoot(),
                checked -> prefs.setLockOnBoot(checked));
        addOptionSwitch(card, LangManager.get(lang, "opt_app_lock"), prefs.isRequirePinForApp(),
                checked -> prefs.setRequirePinForApp(checked));

        return card;
    }

    private interface BoolCallback {
        void onChanged(boolean checked);
    }

    private void addOptionSwitch(LinearLayout parent, String label, boolean initial, BoolCallback cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        parent.addView(row, lp);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(Color.parseColor("#E2E8F0"));
        row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> cb.onChanged(isChecked));
        row.addView(sw);
    }

    private View buildSecurityLogsCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(hdr);

        TextView title = makeSectionTitle(LangManager.get(lang, "sec_logs"));
        hdr.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView clearBtn = new TextView(this);
        clearBtn.setText(LangManager.get(lang, "clear_logs"));
        clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        clearBtn.setTextColor(theme.accent);
        clearBtn.setOnClickListener(v -> {
            prefs.clearLogs();
            renderDashboard();
        });
        hdr.addView(clearBtn);

        List<SecurityPrefs.LogEntry> logs = prefs.getLogs();
        if (logs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(LangManager.get(lang, "logs_empty"));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setTextColor(Color.parseColor("#64748B"));
            LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            eLp.topMargin = dp(10);
            card.addView(empty, eLp);
        } else {
            int max = Math.min(logs.size(), 10);
            for (int i = 0; i < max; i++) {
                SecurityPrefs.LogEntry e = logs.get(i);
                TextView row = new TextView(this);
                boolean isWrong = "log_wrong_pin".equals(e.typeKey);
                String desc = LangManager.get(lang, e.typeKey);
                if (!e.detail.isEmpty()) desc += " (" + e.detail + ")";
                row.setText(e.timeFormatted + "  •  " + desc);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                row.setTextColor(isWrong ? Color.parseColor("#FCA5A5") : Color.parseColor("#CBD5E1"));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rLp.topMargin = dp(6);
                card.addView(row, rLp);
            }
        }
        return card;
    }

    private void updateLiveHero() {
        if (liveClockView == null || livePasswordView == null) return;
        Calendar now = Calendar.getInstance();
        liveClockView.setText(String.format(Locale.US, "%02d:%02d:%02d",
                now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE),
                now.get(Calendar.SECOND)));

        String currentPass = TimePasswordEngine.computeCurrentPassword(prefs, now);
        if (pinRevealed) {
            livePasswordView.setText(currentPass);
        } else {
            StringBuilder masked = new StringBuilder();
            for (int i = 0; i < currentPass.length(); i++) masked.append("•");
            livePasswordView.setText(masked.toString());
        }

        int secLeft = TimePasswordEngine.getSecondsUntilNextChange(now);
        countdownTextView.setText(LangManager.format(prefs.getLang(), "next_change_in", secLeft));
        countdownProgress.setProgress(60 - secLeft);
    }

    private void showMasterPinDialog(boolean enableAfterSave) {
        String lang = prefs.getLang();
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint(LangManager.get(lang, "master_hint"));
        input.setHintTextColor(Color.parseColor("#64748B"));
        input.setTextColor(Color.WHITE);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        input.setBackground(makeCardDrawable(Color.parseColor("#0E172A"), Color.parseColor("#334155"), dp(10)));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});

        EditText confirm = new EditText(this);
        confirm.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        confirm.setHint(LangManager.get(lang, "master_confirm_hint"));
        confirm.setHintTextColor(Color.parseColor("#64748B"));
        confirm.setTextColor(Color.WHITE);
        confirm.setPadding(dp(12), dp(10), dp(12), dp(10));
        confirm.setBackground(makeCardDrawable(Color.parseColor("#0E172A"), Color.parseColor("#334155"), dp(10)));
        confirm.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(12), dp(20), dp(4));
        wrap.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = dp(10);
        wrap.addView(confirm, cLp);

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(LangManager.get(lang, "set_master_btn"))
                .setView(wrap)
                .setPositiveButton(LangManager.get(lang, "save_btn"), (d, which) -> {
                    String digits = TimePasswordEngine.sanitizeDigits(input.getText().toString());
                    String confirmDigits = TimePasswordEngine.sanitizeDigits(confirm.getText().toString());
                    if (digits.length() < 4 || digits.length() > 8) {
                        Toast.makeText(this, LangManager.get(lang, "master_invalid_len"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (!digits.equals(confirmDigits)) {
                        Toast.makeText(this, LangManager.get(lang, "master_mismatch"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    prefs.setMasterPin(digits);
                    Toast.makeText(this, LangManager.get(lang, "master_saved_ok"), Toast.LENGTH_SHORT).show();
                    if (enableAfterSave && Settings.canDrawOverlays(this)) {
                        prefs.setEnabled(true);
                        LockMonitorService.ensureStarted(this);
                        requestPostNotificationsIfNeeded();
                    }
                    renderDashboard();
                })
                .setNegativeButton("✕", null)
                .show();
    }

    private void launchExternalSettings(Intent i) {
        leavingForSettings = true;
        startActivity(i);
    }

    private void openOverlayPermission() {
        launchExternalSettings(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private void requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                leavingForSettings = true;
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIF);
            }
        }
    }

    private boolean isBatteryOptimizationIgnored() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void requestIgnoreBatteryOptimization() {
        try {
            launchExternalSettings(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            launchExternalSettings(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private boolean isDeviceAdminActive() {
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, LockDeviceAdminReceiver.class);
        return dpm != null && dpm.isAdminActive(admin);
    }

    private void requestDeviceAdmin() {
        ComponentName admin = new ComponentName(this, LockDeviceAdminReceiver.class);
        Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
        i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
        i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                LangManager.get(prefs.getLang(), "perm_admin"));
        launchExternalSettings(i);
    }

    private boolean isAccessibilityEnabled() {
        AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am == null) return false;
        List<AccessibilityServiceInfo> list = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
        String target = getPackageName() + "/" + LockAccessibilityService.class.getName();
        for (AccessibilityServiceInfo info : list) {
            if (target.equals(info.getId()) || info.getId().contains(LockAccessibilityService.class.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    private void openAutoStartOrAppInfo() {
        Intent[] oemIntents = new Intent[]{
                new Intent().setComponent(new ComponentName(
                        "com.transsion.phonemaster",
                        "com.cyin.himgr.autostart.AutoStartActivity")),
                new Intent().setComponent(new ComponentName(
                        "com.transsion.phonemaster",
                        "com.transsion.phonemaster.autostart.AutoStartActivity")),
                new Intent().setComponent(new ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        };
        for (Intent candidate : oemIntents) {
            try {
                if (getPackageManager().resolveActivity(candidate, 0) != null) {
                    launchExternalSettings(candidate);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        Intent appInfo = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
        launchExternalSettings(appInfo);
    }

    private void startServiceCompat(Intent i) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(i);
        } else {
            startService(i);
        }
    }

    private LinearLayout createGlassCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(makeCardDrawable(Color.parseColor("#131D33"), Color.parseColor("#263554"), dp(20)));
        return card;
    }

    private TextView makeSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(Color.WHITE);
        return tv;
    }

    private TextView makeActionButton(String text, int bg, int fg, int stroke) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setTextColor(fg);
        btn.setBackground(makeCardDrawable(bg, stroke, dp(14)));
        return btn;
    }

    private TextView makeSmallStepBtn(String text) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(Color.WHITE);
        btn.setBackground(makeCardDrawable(Color.parseColor("#1E293B"), Color.parseColor("#334155"), dp(10)));
        return btn;
    }

    private GradientDrawable makeVerticalBg(LockTheme theme) {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{theme.bgTop, theme.bgMid, theme.bgBottom});
    }

    private GradientDrawable makeCardDrawable(int fill, int stroke, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        d.setColor(fill);
        d.setStroke(dp(1), stroke);
        return d;
    }

    private LinearLayout.LayoutParams cardMargins(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topDp;
        return lp;
    }

    private int dp(float val) {
        return (int) (val * getResources().getDisplayMetrics().density + 0.5f);
    }
}
