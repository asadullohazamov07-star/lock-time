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
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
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
import com.locktime.security.security.AppSecurityScanner;
import com.locktime.security.security.IntruderCameraManager;
import com.locktime.security.service.LockAccessibilityService;
import com.locktime.security.service.LockMonitorService;
import com.locktime.security.service.LockOverlayManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQ_POST_NOTIF = 201;
    private static final int REQ_CAMERA = 202;

    private static final int TAB_LOCK = 0;
    private static final int TAB_SHIELD = 1;
    private static final int TAB_APPS = 2;

    private SecurityPrefs prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout rootContainer;
    private boolean sessionAuthenticated = false;
    private boolean leavingForSettings = false;
    private boolean suppressSwitchEvent = false;
    private boolean pinRevealed = true;
    private int currentTab = TAB_LOCK;

    // Scanner & apps state
    private AppSecurityScanner.ScanSummary cachedScan;
    private boolean isScanning = false;
    private String appSearchQuery = "";
    private int appFilterMode = 0; // 0=All, 1=Risky, 2=Locked
    private LinearLayout appsListContainer;
    private ScrollView mainScrollView;
    private final int[] tabScrollY = new int[3];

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
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        prefs = new SecurityPrefs(this);
        currentTab = getIntent().getIntExtra("open_tab", TAB_LOCK);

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
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && intent.hasExtra("open_tab")) {
            currentTab = intent.getIntExtra("open_tab", TAB_LOCK);
            if (sessionAuthenticated) renderDashboard();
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
            if ((currentTab == TAB_SHIELD || currentTab == TAB_APPS) && cachedScan == null && !isScanning) {
                runSecurityScanAsync();
            }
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
        if (requestCode == REQ_CAMERA && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            prefs.setIntruderSelfie(true);
        }
        if (sessionAuthenticated) {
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
        if (mainScrollView != null) {
            tabScrollY[currentTab] = mainScrollView.getScrollY();
        }
        handler.removeCallbacks(liveTicker);
        rootContainer.removeAllViews();
        liveClockView = null;
        livePasswordView = null;
        appsListContainer = null;

        String lang = prefs.getLang();
        LockTheme theme = LockTheme.get(prefs.getThemeIndex());

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(makeVerticalBg(theme));
        rootContainer.addView(shell, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Top Header & Navigation Tabs
        LinearLayout topArea = new LinearLayout(this);
        topArea.setOrientation(LinearLayout.VERTICAL);
        topArea.setPadding(dp(18), dp(38), dp(18), dp(10));
        topArea.addView(buildHeaderRow(lang, theme));
        topArea.addView(buildTabBar(lang, theme), cardMargins(dp(12)));
        shell.addView(topArea, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        mainScrollView = new ScrollView(this);
        mainScrollView.setFillViewport(true);
        shell.addView(mainScrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(6), dp(18), dp(32));
        mainScrollView.addView(content);

        if (currentTab == TAB_LOCK) {
            content.addView(buildHeroCard(lang, theme));
            content.addView(buildFormulaCard(lang, theme), cardMargins(dp(14)));
            content.addView(buildMasterPinCard(lang, theme), cardMargins(dp(14)));
            content.addView(buildPermissionsCard(lang, theme), cardMargins(dp(14)));
            content.addView(buildThemeAndOptionsCard(lang, theme), cardMargins(dp(14)));
            updateLiveHero();
            handler.post(liveTicker);
        } else if (currentTab == TAB_SHIELD) {
            content.addView(buildAntivirusCard(lang, theme));
            content.addView(buildDeviceControlCard(lang, theme), cardMargins(dp(14)));
            content.addView(buildIntruderGalleryCard(lang, theme), cardMargins(dp(14)));
            content.addView(buildSecurityLogsCard(lang, theme), cardMargins(dp(14)));
        } else {
            content.addView(buildAppsManagerCard(lang, theme));
        }

        final int restoreY = tabScrollY[currentTab];
        if (restoreY > 0) {
            mainScrollView.post(() -> {
                if (mainScrollView != null) mainScrollView.scrollTo(0, restoreY);
            });
        }
    }

    private View buildTabBar(String lang, LockTheme theme) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        bar.setBackground(makeCardDrawable(Color.parseColor("#111A2E"), Color.parseColor("#263554"), dp(16)));

        String[] titles = {
                "🔒 " + LangManager.get(lang, "tab_lock"),
                "🛡️ " + LangManager.get(lang, "tab_shield"),
                "📱 " + LangManager.get(lang, "tab_apps")
        };
        for (int i = 0; i < 3; i++) {
            final int tabIdx = i;
            boolean sel = (currentTab == tabIdx);
            TextView tv = new TextView(this);
            tv.setText(titles[i]);
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setPadding(dp(6), dp(9), dp(6), dp(9));
            tv.setTextColor(sel ? Color.parseColor("#090D16") : Color.parseColor("#CBD5E1"));
            if (sel) {
                tv.setBackground(makeCardDrawable(theme.accent, theme.accent, dp(12)));
            }
            tv.setOnClickListener(v -> {
                if (currentTab != tabIdx) {
                    if (mainScrollView != null) {
                        tabScrollY[currentTab] = mainScrollView.getScrollY();
                    }
                    currentTab = tabIdx;
                    if ((currentTab == TAB_SHIELD || currentTab == TAB_APPS) && cachedScan == null && !isScanning) {
                        runSecurityScanAsync();
                    }
                    renderDashboard();
                }
            });
            bar.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        return bar;
    }

    private View buildHeaderRow(String lang, LockTheme theme) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        row.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(LangManager.get(lang, "app_title") + "  v1.3");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(Color.WHITE);
        titleCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText(LangManager.get(lang, "subtitle_realtime"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub.setTextColor(Color.parseColor("#94A3B8"));
        titleCol.addView(sub);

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
        livePasswordView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36);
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
        GradientDrawable track = makeCardDrawable(Color.parseColor("#22FFFFFF"), Color.TRANSPARENT, dp(4));
        GradientDrawable fill = makeCardDrawable(theme.accent, Color.TRANSPARENT, dp(4));
        android.graphics.drawable.ClipDrawable clip = new android.graphics.drawable.ClipDrawable(
                fill, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new Drawable[]{track, clip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        countdownProgress.setProgressDrawable(layers);
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
        progLp.topMargin = dp(10);
        passBox.addView(countdownProgress, progLp);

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
            LockOverlayManager.hide();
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
                TimePasswordEngine.MODE_HOUR_PIN_MIN,
                TimePasswordEngine.MODE_SHIFT_24,
                TimePasswordEngine.MODE_DATE_TIME
        };
        String[] keys = {
                "formula_hhmm24",
                "formula_hhmm12",
                "formula_mmhh",
                "formula_pin_time",
                "formula_time_pin",
                "formula_hour_pin_min",
                "formula_shift_24",
                "formula_date_time"
        };

        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            boolean selected = (mode == currentMode);
            TextView item = new TextView(this);
            item.setText((selected ? "●  " : "○  ") + LangManager.get(lang, keys[i]));
            item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            item.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
            item.setTextColor(selected ? Color.WHITE : Color.parseColor("#CBD5E1"));
            item.setPadding(dp(14), dp(10), dp(14), dp(10));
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

        // Offset Stepper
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

        // Digit Shift Stepper (+1..+9)
        LinearLayout shiftRow = new LinearLayout(this);
        shiftRow.setOrientation(LinearLayout.HORIZONTAL);
        shiftRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        shLp.topMargin = dp(10);
        card.addView(shiftRow, shLp);

        TextView shiftLabel = new TextView(this);
        shiftLabel.setText(LangManager.format(lang, "shift_label", prefs.getPinShift()));
        shiftLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        shiftLabel.setTextColor(Color.parseColor("#E2E8F0"));
        shiftRow.addView(shiftLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView sMinus = makeSmallStepBtn("−");
        sMinus.setOnClickListener(v -> {
            prefs.setPinShift(prefs.getPinShift() - 1);
            renderDashboard();
        });
        shiftRow.addView(sMinus, new LinearLayout.LayoutParams(dp(38), dp(34)));

        TextView sPlus = makeSmallStepBtn("+");
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(38), dp(34));
        spLp.leftMargin = dp(8);
        sPlus.setOnClickListener(v -> {
            prefs.setPinShift(prefs.getPinShift() + 1);
            renderDashboard();
        });
        shiftRow.addView(sPlus, spLp);

        // Secret Extra PIN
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
        String curSecret = prefs.getSecretPin();
        pinInput.setText(curSecret == null ? "" : curSecret);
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

        addPermRow(card, LangManager.get(lang, "perm_overlay"),
                Settings.canDrawOverlays(this),
                LangManager.get(lang, Settings.canDrawOverlays(this) ? "granted" : "missing"),
                v -> openOverlayPermission());

        boolean notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        addPermRow(card, LangManager.get(lang, "perm_notif"),
                notifGranted,
                LangManager.get(lang, notifGranted ? "granted" : "missing"),
                v -> requestPostNotificationsIfNeeded());

        boolean camGranted = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        addPermRow(card, LangManager.get(lang, "perm_camera"),
                camGranted,
                LangManager.get(lang, camGranted ? "granted" : "missing"),
                v -> requestCameraPermission());

        boolean batteryIgnored = isBatteryOptimizationIgnored();
        addPermRow(card, LangManager.get(lang, "perm_battery"),
                batteryIgnored,
                LangManager.get(lang, batteryIgnored ? "granted" : "missing"),
                v -> requestIgnoreBatteryOptimization());

        boolean adminActive = isDeviceAdminActive();
        addPermRow(card, LangManager.get(lang, "perm_admin"),
                adminActive,
                LangManager.get(lang, adminActive ? "granted" : "missing"),
                v -> requestDeviceAdmin());

        boolean accessActive = isAccessibilityEnabled();
        addPermRow(card, LangManager.get(lang, "perm_access"),
                accessActive,
                LangManager.get(lang, accessActive ? "granted" : "missing"),
                v -> launchExternalSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        addPermRow(card, LangManager.get(lang, "perm_autostart"),
                false,
                LangManager.get(lang, "open_settings"),
                v -> openAutoStartOrAppInfo());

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

    private View buildThemeAndOptionsCard(String lang, LockTheme currentTheme) {
        LinearLayout card = createGlassCard();
        card.addView(makeSectionTitle(LangManager.get(lang, "sec_theme")));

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

        addOptionSwitch(card, LangManager.get(lang, "opt_scramble"), prefs.isScrambleKeypad(),
                checked -> prefs.setScrambleKeypad(checked));
        addOptionSwitch(card, LangManager.get(lang, "opt_stealth"), prefs.isStealthClock(),
                checked -> prefs.setStealthClock(checked));
        addOptionSwitch(card, LangManager.get(lang, "opt_intruder"), prefs.isIntruderSelfie(),
                checked -> {
                    if (checked && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        requestCameraPermission();
                    } else {
                        prefs.setIntruderSelfie(checked);
                    }
                });
        addOptionSwitch(card, LangManager.get(lang, "opt_anti_uninstall"), prefs.isAntiUninstall(),
                checked -> {
                    if (checked && !isAccessibilityEnabled()) {
                        Toast.makeText(this, LangManager.get(lang, "need_access_msg"), Toast.LENGTH_LONG).show();
                    }
                    prefs.setAntiUninstall(checked);
                });
        addOptionSwitch(card, LangManager.get(lang, "opt_biometric"), prefs.isBiometricEnabled(),
                checked -> prefs.setBiometricEnabled(checked));
        addOptionSwitch(card, LangManager.get(lang, "opt_sensor_mon"), prefs.isSensorMonitorEnabled(),
                checked -> prefs.setSensorMonitorEnabled(checked));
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

    // ==================== TAB 1: ANTIVIRUS & SECURITY CENTER ====================

    private View buildAntivirusCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();
        card.addView(makeSectionTitle("🛡️ " + LangManager.get(lang, "sec_av_title")));

        TextView scanBtn = makeActionButton(
                isScanning ? LangManager.get(lang, "av_scanning") : LangManager.get(lang, "av_scan_btn"),
                theme.accent, Color.parseColor("#090D16"), theme.accent);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        sbLp.topMargin = dp(12);
        scanBtn.setOnClickListener(v -> {
            if (!isScanning) {
                runSecurityScanAsync();
                renderDashboard();
            }
        });
        card.addView(scanBtn, sbLp);

        if (isScanning) {
            ProgressBar pb = new ProgressBar(this);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(28), dp(28));
            pLp.gravity = Gravity.CENTER_HORIZONTAL;
            pLp.topMargin = dp(12);
            card.addView(pb, pLp);
        } else if (cachedScan != null) {
            TextView summaryTv = new TextView(this);
            summaryTv.setText(LangManager.format(lang, "av_summary",
                    cachedScan.totalScanned, cachedScan.highRiskCount, cachedScan.suspiciousCount));
            summaryTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            summaryTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            summaryTv.setTextColor(cachedScan.highRiskCount > 0
                    ? Color.parseColor("#FCA5A5")
                    : (cachedScan.suspiciousCount > 0 ? Color.parseColor("#FBBF24") : Color.parseColor("#6EE7B7")));
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(12);
            card.addView(summaryTv, sLp);

            int shown = 0;
            for (AppSecurityScanner.AppAuditItem item : cachedScan.items) {
                if (item.riskLevel == AppSecurityScanner.RISK_SAFE) continue;
                card.addView(buildAppAuditRow(item, lang, theme, true), cardMargins(dp(10)));
                shown++;
                if (shown >= 8) break;
            }
            if (shown == 0) {
                TextView cleanTv = new TextView(this);
                cleanTv.setText("✓ " + LangManager.get(lang, "av_clean"));
                cleanTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                cleanTv.setTextColor(Color.parseColor("#6EE7B7"));
                card.addView(cleanTv, cardMargins(dp(8)));
            }
        }
        return card;
    }

    private View buildDeviceControlCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();
        card.addView(makeSectionTitle(LangManager.get(lang, "sec_device_ctrl")));

        int adminCount = 0;
        int accessCount = 0;
        if (cachedScan != null) {
            for (AppSecurityScanner.AppAuditItem it : cachedScan.items) {
                if (it.isAdminActive) adminCount++;
                if (it.isAccessibilityActive) accessCount++;
            }
        }

        addPermRow(card, "Device Admin (" + adminCount + ")", adminCount == 0,
                LangManager.get(lang, "open_settings"),
                v -> launchExternalSettings(new Intent(Settings.ACTION_SECURITY_SETTINGS)));
        addPermRow(card, "Accessibility (" + accessCount + ")", accessCount == 0,
                LangManager.get(lang, "open_settings"),
                v -> launchExternalSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addPermRow(card, LangManager.get(lang, "opt_sensor_mon"), prefs.isSensorMonitorEnabled(),
                LangManager.get(lang, prefs.isSensorMonitorEnabled() ? "granted" : "missing"),
                v -> {
                    prefs.setSensorMonitorEnabled(!prefs.isSensorMonitorEnabled());
                    renderDashboard();
                });

        return card;
    }

    private View buildIntruderGalleryCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(hdr);

        hdr.addView(makeSectionTitle(LangManager.get(lang, "sec_intruders")),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        List<File> photos = IntruderCameraManager.listIntruderPhotos(this);
        if (!photos.isEmpty()) {
            TextView clear = new TextView(this);
            clear.setText(LangManager.get(lang, "clear_logs"));
            clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            clear.setTextColor(theme.accent);
            clear.setOnClickListener(v -> {
                IntruderCameraManager.clearAllPhotos(this);
                renderDashboard();
            });
            hdr.addView(clear);
        }

        if (photos.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(LangManager.get(lang, "intruders_empty"));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setTextColor(Color.parseColor("#64748B"));
            card.addView(empty, cardMargins(dp(8)));
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault());
            int count = Math.min(photos.size(), 5);
            for (int i = 0; i < count; i++) {
                final File f = photos.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackground(makeCardDrawable(Color.parseColor("#0DFFFFFF"), Color.parseColor("#24FFFFFF"), dp(12)));

                ImageView thumb = new ImageView(this);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Bitmap bmp = decodeSampledBitmap(f.getAbsolutePath(), 160, 160);
                if (bmp != null) thumb.setImageBitmap(bmp);
                row.addView(thumb, new LinearLayout.LayoutParams(dp(44), dp(44)));

                TextView timeTv = new TextView(this);
                timeTv.setText("📸 " + fmt.format(new Date(f.lastModified())));
                timeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                timeTv.setTextColor(Color.parseColor("#F1F5F9"));
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                tLp.leftMargin = dp(12);
                row.addView(timeTv, tLp);

                TextView viewBtn = makeActionButton(LangManager.get(lang, "view_btn"),
                        Color.parseColor("#1E293B"), theme.accent, theme.accent);
                viewBtn.setOnClickListener(v -> showPhotoDialog(f));
                row.addView(viewBtn, new LinearLayout.LayoutParams(dp(74), dp(34)));

                card.addView(row, cardMargins(dp(8)));
            }
        }
        return card;
    }

    private void showPhotoDialog(File f) {
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        Bitmap bmp = decodeSampledBitmap(f.getAbsolutePath(), 800, 800);
        if (bmp != null) iv.setImageBitmap(bmp);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Intruder Selfie")
                .setView(iv)
                .setPositiveButton("OK", null)
                .show();
    }

    // ==================== TAB 2: DEVICE APPS & APP LOCK ====================

    private View buildAppsManagerCard(String lang, LockTheme theme) {
        LinearLayout card = createGlassCard();
        card.addView(makeSectionTitle("📱 " + LangManager.get(lang, "apps_title")));

        EditText search = new EditText(this);
        search.setText(appSearchQuery);
        search.setHint(LangManager.get(lang, "apps_search_hint"));
        search.setHintTextColor(Color.parseColor("#64748B"));
        search.setTextColor(Color.WHITE);
        search.setSingleLine(true);
        search.setPadding(dp(12), dp(10), dp(12), dp(10));
        search.setBackground(makeCardDrawable(Color.parseColor("#0E172A"), Color.parseColor("#334155"), dp(12)));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                appSearchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                populateAppsList(lang, theme);
            }
        });
        card.addView(search, cardMargins(dp(10)));

        // Filter pills
        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        String[] fLabels = {
                LangManager.get(lang, "filter_all"),
                LangManager.get(lang, "filter_risky"),
                LangManager.get(lang, "filter_locked")
        };
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            boolean sel = (appFilterMode == mode);
            TextView pill = new TextView(this);
            pill.setText(fLabels[i]);
            pill.setSingleLine(true);
            pill.setGravity(Gravity.CENTER);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            pill.setPadding(dp(8), dp(8), dp(8), dp(8));
            pill.setTextColor(sel ? Color.parseColor("#090D16") : Color.parseColor("#CBD5E1"));
            pill.setBackground(makeCardDrawable(
                    sel ? theme.accent : Color.parseColor("#18FFFFFF"),
                    sel ? theme.accent : Color.parseColor("#2AFFFFFF"), dp(12)));
            pill.setOnClickListener(v -> {
                appFilterMode = mode;
                renderDashboard();
            });
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            if (i < 2) pLp.rightMargin = dp(8);
            filters.addView(pill, pLp);
        }
        card.addView(filters, cardMargins(dp(10)));

        appsListContainer = new LinearLayout(this);
        appsListContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(appsListContainer, cardMargins(dp(6)));

        populateAppsList(lang, theme);
        return card;
    }

    private void populateAppsList(String lang, LockTheme theme) {
        if (appsListContainer == null) return;
        appsListContainer.removeAllViews();

        if (cachedScan == null || isScanning) {
            ProgressBar pb = new ProgressBar(this);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(28), dp(28));
            pLp.gravity = Gravity.CENTER_HORIZONTAL;
            pLp.topMargin = dp(14);
            appsListContainer.addView(pb, pLp);

            TextView loading = new TextView(this);
            loading.setText(LangManager.get(lang, "av_scanning"));
            loading.setGravity(Gravity.CENTER);
            loading.setTextColor(Color.parseColor("#94A3B8"));
            appsListContainer.addView(loading, cardMargins(dp(8)));
            return;
        }

        Set<String> lockedApps = prefs.getLockedApps();
        int added = 0;
        for (AppSecurityScanner.AppAuditItem item : cachedScan.items) {
            if (!appSearchQuery.isEmpty()) {
                boolean matchName = item.appName.toLowerCase(Locale.US).contains(appSearchQuery);
                boolean matchPkg = item.packageName.toLowerCase(Locale.US).contains(appSearchQuery);
                if (!matchName && !matchPkg) continue;
            }
            if (appFilterMode == 1 && item.riskLevel == AppSecurityScanner.RISK_SAFE) continue;
            if (appFilterMode == 2 && !lockedApps.contains(item.packageName)) continue;

            appsListContainer.addView(buildAppAuditRow(item, lang, theme, false), cardMargins(dp(10)));
            added++;
            if (added >= 200) break;
        }
    }

    private View buildAppAuditRow(AppSecurityScanner.AppAuditItem item, String lang,
                                  LockTheme theme, boolean compact) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        box.setBackground(makeCardDrawable(Color.parseColor("#0DFFFFFF"), Color.parseColor("#24FFFFFF"), dp(14)));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(top);

        try {
            Drawable icon = getPackageManager().getApplicationIcon(item.packageName);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(34), dp(34));
            iLp.rightMargin = dp(10);
            top.addView(iv, iLp);
        } catch (Exception ignored) {
        }

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        top.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView nameTv = new TextView(this);
        nameTv.setText(item.appName);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setTextColor(Color.WHITE);
        info.addView(nameTv);

        TextView pkgTv = new TextView(this);
        pkgTv.setText(item.packageName);
        pkgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        pkgTv.setTextColor(Color.parseColor("#94A3B8"));
        info.addView(pkgTv);

        TextView riskBadge = new TextView(this);
        boolean isDanger = item.riskLevel == AppSecurityScanner.RISK_DANGEROUS;
        boolean isWarn = item.riskLevel == AppSecurityScanner.RISK_SUSPICIOUS;
        riskBadge.setText(LangManager.get(lang,
                isDanger ? "risk_danger" : (isWarn ? "risk_warn" : "risk_safe")) + " " + item.riskScore);
        riskBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        riskBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        riskBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        int fg = isDanger ? Color.parseColor("#FCA5A5")
                : (isWarn ? Color.parseColor("#FBBF24") : Color.parseColor("#6EE7B7"));
        int bg = isDanger ? Color.parseColor("#28EF4444")
                : (isWarn ? Color.parseColor("#28F59E0B") : Color.parseColor("#2210B981"));
        riskBadge.setTextColor(fg);
        riskBadge.setBackground(makeCardDrawable(bg, fg, dp(10)));
        top.addView(riskBadge);

        if (!item.riskTags.isEmpty()) {
            TextView tagsTv = new TextView(this);
            tagsTv.setText("⚠ " + String.join(" • ", item.riskTags));
            tagsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tagsTv.setTextColor(Color.parseColor("#FDE68A"));
            box.addView(tagsTv, cardMargins(dp(6)));
        }

        // Actions row: [App Lock] [Allow / Block] [Prep Uninstall]
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(actions, cardMargins(dp(8)));

        boolean isLocked = prefs.getLockedApps().contains(item.packageName);
        boolean isBlocked = prefs.getBlockedSpyApps().contains(item.packageName);
        boolean isTrusted = prefs.getTrustedApps().contains(item.packageName);

        TextView lockBtn = makeMiniChip(
                (isLocked ? "🔒 " : "🔓 ") + LangManager.get(lang, "app_lock_label"),
                isLocked ? theme.accent : Color.parseColor("#CBD5E1"),
                isLocked ? Color.parseColor("#2438BDF8") : Color.parseColor("#16FFFFFF"));
        lockBtn.setOnClickListener(v -> {
            if (!isLocked && !isAccessibilityEnabled()) {
                Toast.makeText(this, LangManager.get(lang, "need_access_msg"), Toast.LENGTH_LONG).show();
            }
            prefs.setAppLocked(item.packageName, !isLocked);
            renderDashboard();
        });
        actions.addView(lockBtn, new LinearLayout.LayoutParams(0, dp(32), 1f));

        TextView trustBtn = makeMiniChip(
                LangManager.get(lang, isTrusted ? "app_trusted_btn" : "app_allow_btn"),
                isTrusted ? Color.parseColor("#6EE7B7") : Color.parseColor("#E2E8F0"),
                isTrusted ? Color.parseColor("#2410B981") : Color.parseColor("#16FFFFFF"));
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(0, dp(32), 1f);
        trLp.leftMargin = dp(6);
        trustBtn.setOnClickListener(v -> {
            prefs.setSpyAppBlocked(item.packageName, false);
            prefs.setAppTrusted(item.packageName, !isTrusted);
            cachedScan = null;
            runSecurityScanAsync();
            renderDashboard();
        });
        actions.addView(trustBtn, trLp);

        TextView blockBtn = makeMiniChip(
                LangManager.get(lang, isBlocked ? "app_blocked_btn" : "app_block_btn"),
                isBlocked ? Color.parseColor("#FCA5A5") : Color.parseColor("#FCA5A5"),
                isBlocked ? Color.parseColor("#44EF4444") : Color.parseColor("#1AEF4444"));
        LinearLayout.LayoutParams blLp = new LinearLayout.LayoutParams(0, dp(32), 0.9f);
        blLp.leftMargin = dp(6);
        blockBtn.setOnClickListener(v -> {
            if (!isBlocked && !isAccessibilityEnabled()) {
                Toast.makeText(this, LangManager.get(lang, "need_access_msg"), Toast.LENGTH_LONG).show();
            }
            prefs.setAppTrusted(item.packageName, false);
            prefs.setSpyAppBlocked(item.packageName, !isBlocked);
            renderDashboard();
        });
        actions.addView(blockBtn, blLp);

        if (!compact && !item.isSystem) {
            TextView prepBtn = makeActionButton(
                    "🧹 " + LangManager.get(lang, "app_prep_uninstall"),
                    Color.parseColor("#1E293B"), Color.parseColor("#E2E8F0"), Color.parseColor("#475569"));
            prepBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            prepBtn.setOnClickListener(v -> showPrepareUninstallDialog(item));
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
            pLp.topMargin = dp(6);
            box.addView(prepBtn, pLp);
        }

        return box;
    }

    private void showPrepareUninstallDialog(AppSecurityScanner.AppAuditItem item) {
        String lang = prefs.getLang();
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(12), dp(18), dp(8));

        TextView desc = new TextView(this);
        desc.setText(LangManager.get(lang, "prep_desc") + "\n\n• " + item.appName
                + (item.isAdminActive ? " [Device Admin ACTIVE]" : "")
                + (item.isAccessibilityActive ? " [Accessibility ACTIVE]" : ""));
        desc.setTextColor(Color.parseColor("#CBD5E1"));
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        col.addView(desc);

        TextView b1 = makeActionButton(LangManager.get(lang, "prep_open_admin"),
                Color.parseColor("#1E293B"), Color.WHITE, Color.parseColor("#475569"));
        b1.setOnClickListener(v -> launchExternalSettings(new Intent(Settings.ACTION_SECURITY_SETTINGS)));
        col.addView(b1, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40)));

        TextView b2 = makeActionButton(LangManager.get(lang, "prep_open_access"),
                Color.parseColor("#1E293B"), Color.WHITE, Color.parseColor("#475569"));
        b2.setOnClickListener(v -> launchExternalSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        lp2.topMargin = dp(8);
        col.addView(b2, lp2);

        TextView b3 = makeActionButton(LangManager.get(lang, "prep_open_perms"),
                Color.parseColor("#1E293B"), Color.WHITE, Color.parseColor("#475569"));
        b3.setOnClickListener(v -> launchExternalSettings(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + item.packageName))));
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        lp3.topMargin = dp(8);
        col.addView(b3, lp3);

        TextView b4 = makeActionButton(LangManager.get(lang, "prep_do_uninstall"),
                Color.parseColor("#EF4444"), Color.WHITE, Color.parseColor("#F87171"));
        b4.setOnClickListener(v -> {
            prefs.setSpyAppBlocked(item.packageName, true);
            Intent del = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + item.packageName));
            launchExternalSettings(del);
            cachedScan = null;
        });
        LinearLayout.LayoutParams lp4 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        lp4.topMargin = dp(10);
        col.addView(b4, lp4);

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(LangManager.get(lang, "prep_title"))
                .setView(col)
                .setNegativeButton("✕", null)
                .show();
    }

    private void runSecurityScanAsync() {
        isScanning = true;
        new Thread(() -> {
            AppSecurityScanner.ScanSummary summary = AppSecurityScanner.scanAll(getApplicationContext(), false);
            handler.post(() -> {
                cachedScan = summary;
                isScanning = false;
                if (currentTab == TAB_SHIELD || currentTab == TAB_APPS) {
                    renderDashboard();
                }
            });
        }).start();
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
            card.addView(empty, cardMargins(dp(10)));
        } else {
            int max = Math.min(logs.size(), 15);
            for (int i = 0; i < max; i++) {
                SecurityPrefs.LogEntry e = logs.get(i);
                TextView row = new TextView(this);
                boolean isAlert = "log_wrong_pin".equals(e.typeKey)
                        || "log_spy_blocked".equals(e.typeKey)
                        || "log_anti_uninstall".equals(e.typeKey)
                        || "log_intruder_photo".equals(e.typeKey);
                String desc = LangManager.get(lang, e.typeKey);
                if (!e.detail.isEmpty()) desc += " (" + e.detail + ")";
                row.setText(e.timeFormatted + "  •  " + desc);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                row.setTextColor(isAlert ? Color.parseColor("#FCA5A5") : Color.parseColor("#CBD5E1"));
                card.addView(row, cardMargins(dp(6)));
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
        if (currentPass == null) {
            livePasswordView.setText("••••");
        } else if (pinRevealed) {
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

    private void requestCameraPermission() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            leavingForSettings = true;
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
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
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } catch (Exception ignored) {
        }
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

        parent.addView(row, cardMargins(dp(8)));
    }

    private interface BoolCallback {
        void onChanged(boolean checked);
    }

    private void addOptionSwitch(LinearLayout parent, String label, boolean initial, BoolCallback cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(Color.parseColor("#E2E8F0"));
        row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> cb.onChanged(isChecked));
        row.addView(sw);

        parent.addView(row, cardMargins(dp(10)));
    }

    private Bitmap decodeSampledBitmap(String path, int reqW, int reqH) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, opts);
            int inSample = 1;
            while ((opts.outHeight / inSample) > reqH && (opts.outWidth / inSample) > reqW) {
                inSample *= 2;
            }
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = inSample;
            return BitmapFactory.decodeFile(path, opts);
        } catch (Exception e) {
            return null;
        }
    }

    private TextView makeMiniChip(String text, int fg, int bg) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(fg);
        tv.setBackground(makeCardDrawable(bg, Color.parseColor("#33FFFFFF"), dp(10)));
        return tv;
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
