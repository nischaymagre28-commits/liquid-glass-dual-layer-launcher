package com.liquidglass.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Rich, transparent Liquid Glass Settings Activity with live sliders, toggles,
 * zero-permission Gallery Wallpaper Picker, Default Launcher helper, Device
 * Diagnostics (for verifying 32/64-bit, RAM & sensors on Pixel 10a & Realme C83),
 * and Crash Log Viewer.
 */
public final class GlassSettingsActivity extends Activity {
    private static final int REQ_PICK_WALLPAPER = 401;
    private static final int REQ_HOME_ROLE = 402;

    private Prefs prefs;
    private DeviceProfile profile;
    private LinearLayout content;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        profile = DeviceProfile.detect(this);
        d = profile.density;

        setupWindow();
        buildUi();

        if (getIntent() != null && getIntent().getBooleanExtra("auto_pick_wallpaper", false)) {
            pickGalleryWallpaper();
        }
    }

    private void setupWindow() {
        try {
            Window w = getWindow();
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
                WindowInsetsController c = w.getInsetsController();
                if (c != null) c.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            }
        } catch (Throwable ignored) {}
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{ 0xFF0E1B3A, 0xFF1D2352, 0xFF0B2545, 0xFF11182E });
        scroll.setBackground(bg);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        content.setPadding(pad, dp(42), pad, dp(48));

        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    content.setPadding(pad + bars.left, dp(16) + bars.top,
                            pad + bars.right, dp(32) + bars.bottom);
                }
            } catch (Throwable ignored) {}
            return insets;
        });

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(16));

        TextView title = new TextView(this);
        title.setText("Liquid Glass Settings");
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, tlp);

        TextView done = makePillButton("Done", 0xFF3DA2FF, this::finish);
        header.addView(done);
        content.addView(header);

        // Subtitle badge
        TextView sub = new TextView(this);
        sub.setText(profile.getSummaryLine());
        sub.setTextColor(0xCCBEE4FF);
        sub.setTextSize(12);
        sub.setPadding(dp(2), 0, 0, dp(14));
        content.addView(sub);

        // 1. QUICK ACTIONS CARD
        LinearLayout quickCard = addCard("Quick Setup");
        addActionButton(quickCard, "Choose Wallpaper from Gallery (3D Depth)", 0xFF2F8CFF, this::pickGalleryWallpaper);
        addActionButton(quickCard, "Set as Default Home Launcher", 0xFF10B981, this::requestDefaultHome);
        addActionButton(quickCard, "Refresh & Rebuild All Glass Icons", 0xFF8B5CF6, () -> {
            prefs.bumpSettingsRevision();
            Toast.makeText(this, "Refreshing dual-layer glass icons...", Toast.LENGTH_SHORT).show();
        });

        // 2. WALLPAPER & 3D DEPTH CARD
        LinearLayout wpCard = addCard("Wallpaper & 3D Depth Effects");
        addChoiceRow(wpCard, "Wallpaper Theme",
                new String[]{ "Pearl Marble", "Aurora", "Ocean", "Rose", "Emerald", "Sunset", "Obsidian" },
                prefs.getWallpaperPreset() == Prefs.WP_GALLERY ? 0 : prefs.getWallpaperPreset(),
                idx -> {
                    prefs.setWallpaperPreset(idx);
                    prefs.setUseSystemWallpaper(false);
                    prefs.bumpSettingsRevision();
                });
        if (new WallpaperEngine(this, prefs, profile).hasCustomGalleryWallpaper()) {
            addActionButton(wpCard, "Use My Gallery Wallpaper", 0xFF0EA5E9, () -> {
                prefs.setWallpaperPreset(Prefs.WP_GALLERY);
                prefs.setUseSystemWallpaper(false);
                prefs.bumpSettingsRevision();
                Toast.makeText(this, "Gallery wallpaper applied with 3D depth!", Toast.LENGTH_SHORT).show();
            });
        }
        addChoiceRow(wpCard, "Dynamic Live Effect",
                new String[]{ "Orbs", "Shimmer", "Aurora", "Caustics", "Bokeh", "Off" },
                prefs.getDynamicFxStyle(),
                idx -> { prefs.setDynamicFxStyle(idx); prefs.bumpSettingsRevision(); });
        addSlider(wpCard, "3D Depth Parallax Strength", 0, 100, prefs.getDepthStrength(), "%",
                v -> { prefs.setDepthStrength(v); prefs.bumpSettingsRevision(); });
        addSlider(wpCard, "Dynamic Effect Intensity", 0, 100, prefs.getDynamicFxIntensity(), "%",
                v -> { prefs.setDynamicFxIntensity(v); prefs.bumpSettingsRevision(); });
        addSlider(wpCard, "Dynamic Effect Speed", 10, 100, prefs.getDynamicFxSpeed(), "%",
                v -> { prefs.setDynamicFxSpeed(v); prefs.bumpSettingsRevision(); });
        addSlider(wpCard, "Wallpaper Blur (Gallery Photo)", 0, 100, prefs.getWallpaperBlur(), "%",
                v -> { prefs.setWallpaperBlur(v); prefs.bumpSettingsRevision(); });
        addSlider(wpCard, "Wallpaper Dim Overlay", 0, 70, prefs.getWallpaperDim(), "%",
                v -> { prefs.setWallpaperDim(v); prefs.bumpSettingsRevision(); });
        addSwitch(wpCard, "Swipe Parallax on Pages", prefs.isSwipeParallax(),
                v -> { prefs.setSwipeParallax(v); prefs.bumpSettingsRevision(); });
        addSwitch(wpCard, "Show System Wallpaper Behind Effects", prefs.isUseSystemWallpaper(),
                v -> { prefs.setUseSystemWallpaper(v); prefs.bumpSettingsRevision(); });

        // 3. DUAL-LAYER GLASS ICONS CARD
        LinearLayout iconCard = addCard("Dual-Layer Glass Icons & Animations");
        addSwitch(iconCard, "Signature Figma Glass Vector Icons", prefs.isUseVectorGlassIcons(),
                v -> { prefs.setUseVectorGlassIcons(v); prefs.bumpSettingsRevision(); });
        addChoiceRow(iconCard, "Icon Idle Animation",
                new String[]{ "Float", "Breathe", "Swing", "Tilt Only", "Off" },
                prefs.getIconAnimStyle(),
                idx -> { prefs.setIconAnimStyle(idx); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Animation Speed", 15, 100, prefs.getIconAnimSpeed(), "%",
                v -> { prefs.setIconAnimSpeed(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Icon Size", 70, 130, prefs.getIconSizePct(), "%",
                v -> { prefs.setIconSizePct(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Grid Columns", 3, 6, prefs.getGridCols(), "",
                v -> { prefs.setGridCols(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Grid Rows", 4, 7, prefs.getGridRows(), "",
                v -> { prefs.setGridRows(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Back-Layer 3D Depth Offset", 15, 100, prefs.getGlassDepthPct(), "%",
                v -> { prefs.setGlassDepthPct(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Glass Frost Milkiness", 20, 100, prefs.getGlassFrostPct(), "%",
                v -> { prefs.setGlassFrostPct(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Glass Rim Specular Shine", 0, 100, prefs.getGlassShinePct(), "%",
                v -> { prefs.setGlassShinePct(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Back-Layer Tilt Angle", 0, 24, prefs.getGlassTiltDeg(), "°",
                v -> { prefs.setGlassTiltDeg(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Color Vibrancy Boost", 20, 100, prefs.getColorVibrancy(), "%",
                v -> { prefs.setColorVibrancy(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Auto Background Removal (3rd-Party Apps)", 0, 100, prefs.getBgStripSensitivity(), "%",
                v -> { prefs.setBgStripSensitivity(v); prefs.bumpSettingsRevision(); });
        addSwitch(iconCard, "Show App Labels", prefs.isShowLabels(),
                v -> { prefs.setShowLabels(v); prefs.bumpSettingsRevision(); });
        addChoiceRow(iconCard, "Label Color",
                new String[]{ "Auto", "White", "Dark" },
                prefs.getLabelColorMode(),
                idx -> { prefs.setLabelColorMode(idx); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Label Font Size", 9, 15, prefs.getLabelSizeSp(), "sp",
                v -> { prefs.setLabelSizeSp(v); prefs.bumpSettingsRevision(); });
        addSwitch(iconCard, "Show Bottom Dock", prefs.isShowDock(),
                v -> { prefs.setShowDock(v); prefs.bumpSettingsRevision(); });
        addSlider(iconCard, "Dock Icon Count", 3, 5, prefs.getDockCount(), "",
                v -> { prefs.setDockCount(v); prefs.bumpSettingsRevision(); });
        addSwitch(iconCard, "Show Translucent Bar Behind Dock", prefs.isDockGlassBar(),
                v -> { prefs.setDockGlassBar(v); prefs.bumpSettingsRevision(); });

        // 4. CLOCK WIDGET CARD
        LinearLayout clockCard = addCard("3D Liquid Glass Clock Widget");
        addSwitch(clockCard, "Show Clock Widget", prefs.isShowClock(),
                v -> { prefs.setShowClock(v); prefs.bumpSettingsRevision(); });
        addChoiceRow(clockCard, "Clock Style",
                new String[]{ "Dual Glass", "Minimal 3D", "Stacked", "Compact Pill", "Analog Orb" },
                prefs.getClockStyle(),
                idx -> { prefs.setClockStyle(idx); prefs.bumpSettingsRevision(); });
        addSwitch(clockCard, "Show Clock on All Pages", prefs.isClockAllPages(),
                v -> { prefs.setClockAllPages(v); prefs.bumpSettingsRevision(); });
        addSwitch(clockCard, "24-Hour Format", prefs.isClock24Hour(),
                v -> { prefs.setClock24Hour(v); prefs.bumpSettingsRevision(); });
        addSwitch(clockCard, "Show Seconds", prefs.isClockShowSeconds(),
                v -> { prefs.setClockShowSeconds(v); prefs.bumpSettingsRevision(); });
        addSwitch(clockCard, "Show Date & Day", prefs.isClockShowDate(),
                v -> { prefs.setClockShowDate(v); prefs.bumpSettingsRevision(); });
        addSwitch(clockCard, "Show Battery % Pill", prefs.isClockShowBattery(),
                v -> { prefs.setClockShowBattery(v); prefs.bumpSettingsRevision(); });
        addSlider(clockCard, "Clock Glass Opacity", 10, 90, prefs.getClockGlassOpacity(), "%",
                v -> { prefs.setClockGlassOpacity(v); prefs.bumpSettingsRevision(); });
        addSlider(clockCard, "Clock Size", 75, 125, prefs.getClockScalePct(), "%",
                v -> { prefs.setClockScalePct(v); prefs.bumpSettingsRevision(); });

        // 5. WATER DROP EFFECT CARD
        LinearLayout dropCard = addCard("Water Drop Touch Effect");
        addSwitch(dropCard, "Enable Water Drop Effect on Touch", prefs.isWaterDropEnabled(),
                v -> { prefs.setWaterDropEnabled(v); prefs.bumpSettingsRevision(); });
        addChoiceRow(dropCard, "Ripple Style",
                new String[]{ "Water Splash", "Glass Ring", "Liquid Wave", "Droplet Burst" },
                prefs.getWaterDropStyle(),
                idx -> { prefs.setWaterDropStyle(idx); prefs.bumpSettingsRevision(); });
        addChoiceRow(dropCard, "Water Drop Color",
                new String[]{ "Crystal", "Aqua", "Pearl", "Prism", "Rose" },
                prefs.getWaterDropColor(),
                idx -> { prefs.setWaterDropColor(idx); prefs.bumpSettingsRevision(); });
        addSlider(dropCard, "Ripple Intensity & Size", 20, 100, prefs.getWaterDropIntensity(), "%",
                v -> { prefs.setWaterDropIntensity(v); prefs.bumpSettingsRevision(); });
        addSwitch(dropCard, "Touch Haptic Feedback", prefs.isHapticsEnabled(),
                v -> { prefs.setHapticsEnabled(v); prefs.bumpSettingsRevision(); });

        // 6. MOTION, PERFORMANCE & STABILITY CARD
        LinearLayout perfCard = addCard("Performance, Transitions & Stability");
        addChoiceRow(perfCard, "Performance Mode",
                new String[]{ "Auto", "Ultra 120Hz", "Balanced 60Hz", "Lite (4GB RAM)" },
                prefs.getPerfMode(),
                idx -> { prefs.setPerfMode(idx); prefs.bumpSettingsRevision(); });
        addChoiceRow(perfCard, "Page Transition Effect",
                new String[]{ "Depth Zoom", "Glass Cube", "Parallax Fade", "Floating Card", "Slide" },
                prefs.getPageTransition(),
                idx -> { prefs.setPageTransition(idx); prefs.bumpSettingsRevision(); });
        addSwitch(perfCard, "Gyro / Accelerometer 3D Tilt", prefs.isTiltSensorEnabled(),
                v -> { prefs.setTiltSensorEnabled(v); prefs.bumpSettingsRevision(); });
        addSwitch(perfCard, "Hide Status Bar (Full Screen)", prefs.isHideStatusBar(),
                v -> { prefs.setHideStatusBar(v); prefs.bumpSettingsRevision(); });
        addSwitch(perfCard, "Double-Tap Wallpaper for Settings", prefs.isDoubleTapSettings(),
                v -> { prefs.setDoubleTapSettings(v); prefs.bumpSettingsRevision(); });

        // 7. DEVICE DIAGNOSTICS & RESET CARD
        LinearLayout diagCard = addCard("Device Compatibility & Diagnostics");
        addInfoLine(diagCard, "Model: " + Build.MANUFACTURER + " " + Build.MODEL);
        addInfoLine(diagCard, "OS: Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        addInfoLine(diagCard, "CPU ABI: " + DeviceProfile.formatAbis() + (profile.is64Bit ? " (64-bit)" : " (32-bit)"));
        addInfoLine(diagCard, "Memory: " + String.format(java.util.Locale.US, "%.1f GB", profile.totalRamMb / 1024f)
                + (profile.isLowRam ? " • Lite Mode Auto-Ready" : " • Full Quality Auto-Ready"));
        addInfoLine(diagCard, "Display: " + profile.screenWidth + "×" + profile.screenHeight + " @ " + Math.round(profile.refreshRate) + "Hz");
        addInfoLine(diagCard, "Sensors: Gyro=" + (profile.hasGyroscope ? "Yes" : "No")
                + ", RotVec=" + (profile.hasRotationVector ? "Yes" : "No")
                + ", Accel=" + (profile.hasAccelerometer ? "Yes" : "No"));
        addInfoLine(diagCard, "Native .so Libraries: None (100% Universal 32/64-bit & 16KB page safe)");

        addActionButton(diagCard, "View Crash Shield Log", 0xFF475569, this::showCrashLogDialog);
        addActionButton(diagCard, "Reset App Layout Order", 0xFFD97706, () -> {
            prefs.resetLayoutOnly();
            Toast.makeText(this, "Home screen layout reset!", Toast.LENGTH_SHORT).show();
        });
        addActionButton(diagCard, "Reset All Launcher Settings", 0xFFDC2626, () -> {
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Reset All Settings?")
                    .setMessage("All Liquid Glass preferences will return to defaults.")
                    .setPositiveButton("Reset", (dlg, w) -> {
                        prefs.resetAll();
                        recreate();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        setContentView(scroll);
    }

    private void pickGalleryWallpaper() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_PICK_WALLPAPER);
        } catch (Throwable e) {
            try {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.setType("image/*");
                startActivityForResult(fallback, REQ_PICK_WALLPAPER);
            } catch (Throwable ignored) {
                Toast.makeText(this, "No gallery picker found on this device", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void requestDefaultHome() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)
                        && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_HOME_ROLE);
                    return;
                }
            }
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (Throwable ignored) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            } catch (Throwable ignored2) {
                Toast.makeText(this, "Open Settings → Apps → Default Apps → Home App", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_WALLPAPER && resultCode == RESULT_OK && data != null) {
            final Uri uri = data.getData();
            if (uri != null) {
                Toast.makeText(this, "Applying 3D depth wallpaper...", Toast.LENGTH_SHORT).show();
                new Thread(() -> {
                    boolean ok = WallpaperEngine.importGalleryWallpaper(this, uri, prefs);
                    runOnUiThread(() -> {
                        if (ok) {
                            Toast.makeText(this, "Gallery wallpaper set! Return home to enjoy 3D depth.", Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(this, "Could not load selected image. Try another photo.", Toast.LENGTH_SHORT).show();
                        }
                    });
                }).start();
            }
        }
    }

    private void showCrashLogDialog() {
        String log = GlassApplication.getLastCrashLog(this);
        if (log == null || log.isEmpty()) {
            log = "No crashes recorded! Liquid Glass Crash Shield is active and running cleanly.";
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Crash Shield Log")
                .setMessage(log)
                .setPositiveButton("OK", null)
                .setNeutralButton("Clear Log", (dlg, w) -> GlassApplication.clearCrashLog(this))
                .show();
    }

    // -------------------------------------------------------------------------
    // Translucent Liquid Glass UI helper builders
    // -------------------------------------------------------------------------

    private LinearLayout addCard(String heading) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        card.setPadding(p, p, p, dp(10));

        GradientDrawable gd = new GradientDrawable();
        gd.setColor(0x26FFFFFF);
        gd.setCornerRadius(dp(22));
        gd.setStroke(dp(1), 0x4DFFFFFF);
        card.setBackground(gd);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        content.addView(card, lp);

        TextView h = new TextView(this);
        h.setText(heading);
        h.setTextColor(0xFF9AD4FF);
        h.setTextSize(13);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        h.setPadding(0, 0, 0, dp(10));
        card.addView(h);
        return card;
    }

    private void addActionButton(LinearLayout card, String label, int color, Runnable onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor((color & 0x00FFFFFF) | 0xCC000000);
        gd.setCornerRadius(dp(14));
        gd.setStroke(dp(1), 0x66FFFFFF);
        b.setBackground(gd);
        b.setOnClickListener(v -> onClick.run());

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        lp.bottomMargin = dp(8);
        card.addView(b, lp);
    }

    private TextView makePillButton(String text, int color, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(18), dp(8), dp(18), dp(8));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor((color & 0x00FFFFFF) | 0xCC000000);
        gd.setCornerRadius(dp(20));
        gd.setStroke(dp(1), 0x80FFFFFF);
        tv.setBackground(gd);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private interface IntCb { void onChanged(int v); }
    private interface BoolCb { void onChanged(boolean v); }

    private void addSwitch(LinearLayout card, String label, boolean initial, BoolCb cb) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(0xF0FFFFFF);
        sw.setTextSize(14);
        sw.setChecked(initial);
        sw.setPadding(0, dp(6), 0, dp(6));
        try {
            android.content.res.ColorStateList thumbTint = new android.content.res.ColorStateList(
                    new int[][]{ new int[]{ android.R.attr.state_checked }, new int[]{} },
                    new int[]{ 0xFFFFFFFF, 0xFFCBD5E1 }
            );
            android.content.res.ColorStateList trackTint = new android.content.res.ColorStateList(
                    new int[][]{ new int[]{ android.R.attr.state_checked }, new int[]{} },
                    new int[]{ 0xFF3B9EFF, 0x55FFFFFF }
            );
            sw.setThumbTintList(thumbTint);
            sw.setTrackTintList(trackTint);
        } catch (Throwable ignored) {}
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> cb.onChanged(isChecked));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(4);
        card.addView(sw, lp);
    }

    private void addSlider(LinearLayout card, String label, int min, int max,
                           int initial, String suffix, IntCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(0xE8FFFFFF);
        lbl.setTextSize(13);
        row.addView(lbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView val = new TextView(this);
        val.setText(initial + suffix);
        val.setTextColor(0xFF9AD4FF);
        val.setTextSize(13);
        val.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        row.addView(val);
        card.addView(row);

        SeekBar sb = new SeekBar(this);
        sb.setMax(Math.max(1, max - min));
        sb.setProgress(Math.max(0, Math.min(max - min, initial - min)));
        try {
            sb.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF56B8FF));
            sb.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
            sb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x44FFFFFF));
        } catch (Throwable ignored) {}
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                val.setText(v + suffix);
                if (fromUser) cb.onChanged(v);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.addView(sb, lp);
    }

    private void addChoiceRow(LinearLayout card, String label, String[] options,
                              int selected, IntCb cb) {
        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(0xE8FFFFFF);
        lbl.setTextSize(13);
        lbl.setPadding(0, dp(4), 0, dp(6));
        card.addView(lbl);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] views = new TextView[options.length];

        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(options[i]);
            tv.setTextSize(12);
            tv.setPadding(dp(12), dp(7), dp(12), dp(7));
            styleChip(tv, i == selected);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(8);
            tv.setOnClickListener(v -> {
                for (int j = 0; j < views.length; j++) styleChip(views[j], j == idx);
                cb.onChanged(idx);
            });
            views[i] = tv;
            chips.addView(tv, clp);
        }
        hsv.addView(chips);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(10);
        card.addView(hsv, slp);
    }

    private void styleChip(TextView tv, boolean active) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(active ? 0xCC3B9EFF : 0x22FFFFFF);
        gd.setCornerRadius(dp(16));
        gd.setStroke(dp(1), active ? 0xFFFFFFFF : 0x44FFFFFF);
        tv.setBackground(gd);
        tv.setTextColor(active ? Color.WHITE : 0xD8FFFFFF);
        tv.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
    }

    private void addInfoLine(LinearLayout card, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xD8E8F4FF);
        tv.setTextSize(12);
        tv.setPadding(0, dp(2), 0, dp(3));
        card.addView(tv);
    }

    private int dp(int v) {
        return Math.round(v * d);
    }
}
