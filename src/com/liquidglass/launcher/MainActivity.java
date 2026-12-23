package com.liquidglass.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Main HOME Launcher Activity.
 *
 * Engineered for rock-solid zero-crash execution across Android 9-18+,
 * 32-bit and 64-bit CPUs, 4GB RAM (Realme C83) and 8GB+ RAM (Google Pixel 10a).
 */
public final class MainActivity extends Activity implements SensorEventListener, GlassHomeView.Callbacks {

    private Prefs prefs;
    private DeviceProfile profile;
    private GlassIconEngine iconEngine;
    private WallpaperEngine wallpaperEngine;
    private GlassHomeView homeView;

    private SensorManager sensorManager;
    private Sensor tiltSensor;
    private boolean usingRotationVector = false;
    private Vibrator vibrator;

    private final ExecutorService loaderExec = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private long appliedSettingsRev = -1L;
    private boolean receiverRegistered = false;

    private List<AppEntry> currentGrid = new ArrayList<>();
    private List<AppEntry> currentDock = new ArrayList<>();

    private final float[] rotMatrix = new float[9];
    private final float[] orientation = new float[3];
    private float basePitch = Float.NaN;
    private float baseRoll = Float.NaN;

    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (iconEngine != null) {
                iconEngine.clearCache();
            }
            reloadAppsAsync();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new Prefs(this);
        profile = DeviceProfile.detect(this);
        iconEngine = new GlassIconEngine(this, prefs, profile);
        wallpaperEngine = new WallpaperEngine(this, prefs, profile);

        setupEdgeToEdgeWindow();

        homeView = new GlassHomeView(this, prefs, profile, iconEngine, wallpaperEngine, this);
        iconEngine.setListener(key -> homeView.postInvalidate());

        homeView.setOnApplyWindowInsetsListener((v, insets) -> {
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    homeView.setSystemInsets(bars.left, bars.top, bars.right, bars.bottom);
                } else {
                    homeView.setSystemInsets(
                            insets.getSystemWindowInsetLeft(),
                            insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom()
                    );
                }
            } catch (Throwable ignored) {}
            return insets;
        });

        setContentView(homeView);

        // Defensive vibrator lookup
        try {
            vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        } catch (Throwable ignored) {}

        // Defensive sensor setup (falls back cleanly if device lacks gyro/rotation vector)
        setupSensors();

        // Android 13+ predictive back support (never exits HOME launcher on back press!)
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                        () -> { /* Stay safely on home screen */ }
                );
            } catch (Throwable ignored) {}
        }

        registerPackageReceiverSafe();
        appliedSettingsRev = prefs.getSettingsRevision();
        reloadAppsAsync();
    }

    private void setupEdgeToEdgeWindow() {
        try {
            Window w = getWindow();
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);

            if (Build.VERSION.SDK_INT >= 29) {
                w.setStatusBarContrastEnforced(false);
                w.setNavigationBarContrastEnforced(false);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
                WindowInsetsController ctrl = w.getInsetsController();
                if (ctrl != null) {
                    if (prefs.isHideStatusBar()) {
                        ctrl.hide(WindowInsets.Type.statusBars());
                        ctrl.setSystemBarsBehavior(
                                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    } else {
                        ctrl.show(WindowInsets.Type.statusBars());
                    }
                    int lightFlag = prefs.isLightWallpaper() && !prefs.isUseSystemWallpaper()
                            ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0;
                    ctrl.setSystemBarsAppearance(lightFlag,
                            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                }
            } else {
                View decor = w.getDecorView();
                int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                if (prefs.isLightWallpaper() && !prefs.isUseSystemWallpaper()) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                }
                decor.setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {}
    }

    private void setupSensors() {
        try {
            sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
            if (sensorManager == null) return;

            Sensor rot = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (rot == null) rot = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rot != null) {
                tiltSensor = rot;
                usingRotationVector = true;
            } else {
                tiltSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                usingRotationVector = false;
            }
        } catch (Throwable ignored) {
            tiltSensor = null;
        }
    }

    private void registerPackageReceiverSafe() {
        if (receiverRegistered) return;
        try {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_PACKAGE_ADDED);
            f.addAction(Intent.ACTION_PACKAGE_REMOVED);
            f.addAction(Intent.ACTION_PACKAGE_CHANGED);
            f.addAction(Intent.ACTION_PACKAGE_REPLACED);
            f.addDataScheme("package");

            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(pkgReceiver, f, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(pkgReceiver, f);
            }
            receiverRegistered = true;
        } catch (Throwable ignored) {}
    }

    private void reloadAppsAsync() {
        loaderExec.execute(() -> {
            try {
                AppRepository.LoadedApps loaded = AppRepository.loadAllApps(MainActivity.this, prefs);
                mainHandler.post(() -> {
                    currentGrid = loaded.gridApps;
                    currentDock = loaded.dockApps;
                    if (homeView != null) {
                        homeView.setApps(currentGrid, currentDock);
                    }
                });
            } catch (Throwable ignored) {}
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            long rev = prefs.getSettingsRevision();
            if (rev != appliedSettingsRev) {
                appliedSettingsRev = rev;
                setupEdgeToEdgeWindow();
                iconEngine.clearCache();
                wallpaperEngine.reloadIfNeeded();
                reloadAppsAsync();
                if (homeView != null) homeView.refreshLayout();
            }

            if (sensorManager != null && tiltSensor != null && prefs.isTiltSensorEnabled()) {
                basePitch = Float.NaN;
                baseRoll = Float.NaN;
                int delay = profile.isLiteMode(prefs.getPerfMode())
                        ? SensorManager.SENSOR_DELAY_UI : SensorManager.SENSOR_DELAY_GAME;
                sensorManager.registerListener(this, tiltSensor, delay);
            }
            if (homeView != null) homeView.startLoop();
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            if (sensorManager != null) sensorManager.unregisterListener(this);
            if (homeView != null) homeView.stopLoop();
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (receiverRegistered) {
                unregisterReceiver(pkgReceiver);
                receiverRegistered = false;
            }
            if (homeView != null) homeView.stopLoop();
            if (iconEngine != null) iconEngine.shutdown();
            if (wallpaperEngine != null) wallpaperEngine.releaseBitmaps();
            loaderExec.shutdownNow();
        } catch (Throwable ignored) {}
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_MODERATE && iconEngine != null) {
            iconEngine.trimMemory();
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (iconEngine != null) iconEngine.trimMemory();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Never close HOME launcher when pressing back
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null || !prefs.isTiltSensorEnabled()) return;
        try {
            float tx = 0f;
            float ty = 0f;
            if (usingRotationVector && event.values.length >= 3) {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values);
                SensorManager.getOrientation(rotMatrix, orientation);
                float pitch = orientation[1];
                float roll = orientation[2];
                if (Float.isNaN(basePitch)) {
                    basePitch = pitch;
                    baseRoll = roll;
                }
                // Recenter slowly so holding phone at any comfortable angle stays balanced!
                basePitch += (pitch - basePitch) * 0.015f;
                baseRoll += (roll - baseRoll) * 0.015f;
                tx = (roll - baseRoll) * 3.1f;
                ty = (pitch - basePitch) * 3.1f;
            } else if (event.values.length >= 2) {
                tx = -event.values[0] / 5.2f;
                ty = (event.values[1] - 4.5f) / 5.2f;
            }
            if (homeView != null) {
                homeView.setTiltTarget(tx, ty);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op
    }

    @Override
    public void onAppClick(AppEntry entry, float cx, float cy) {
        if (entry == null) return;
        if (entry.isVirtualSettings) {
            openSettings();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setComponent(entry.toComponentName());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Throwable e) {
            try {
                Intent fallback = getPackageManager().getLaunchIntentForPackage(entry.packageName);
                if (fallback != null) {
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(fallback);
                } else {
                    Toast.makeText(this, "Could not open " + entry.label, Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable ignored) {
                Toast.makeText(this, "Could not open " + entry.label, Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onAppLongPress(AppEntry entry, float cx, float cy) {
        if (entry == null) return;
        showGlassAppMenu(entry);
    }

    @Override
    public void onClockClick() {
        try {
            Intent i = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) {
            try {
                // Fallback: open Liquid Glass Settings clock options
                openSettings();
            } catch (Throwable ignored2) {}
        }
    }

    @Override
    public void onDoubleTapEmpty() {
        openSettings();
    }

    @Override
    public void onTriggerHaptic() {
        if (!prefs.isHapticsEnabled() || vibrator == null) return;
        try {
            if (!vibrator.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 29) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Throwable ignored) {}
    }

    private void openSettings() {
        try {
            startActivity(new Intent(this, GlassSettingsActivity.class));
        } catch (Throwable ignored) {}
    }

    private void showGlassAppMenu(final AppEntry entry) {
        try {
            boolean inDock = false;
            for (AppEntry d : currentDock) {
                if (d.key.equals(entry.key)) { inDock = true; break; }
            }

            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            int pad = Math.round(18 * profile.density);
            box.setPadding(pad, pad, pad, pad);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xE8162138);
            bg.setCornerRadius(24 * profile.density);
            bg.setStroke(Math.round(1.5f * profile.density), 0x80FFFFFF);
            box.setBackground(bg);

            TextView title = new TextView(this);
            title.setText(entry.label);
            title.setTextColor(Color.WHITE);
            title.setTextSize(17);
            title.setPadding(8, 0, 8, Math.round(12 * profile.density));
            box.addView(title);

            final AlertDialog dlg = new AlertDialog.Builder(this)
                    .setView(box)
                    .create();
            if (dlg.getWindow() != null) {
                dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }

            addMenuButton(box, dlg, "Open App", () -> onAppClick(entry, 0, 0));

            final boolean isInDock = inDock;
            if (entry.isVirtualSettings) {
                addMenuButton(box, dlg, "Choose Wallpaper from Gallery", () -> {
                    Intent i = new Intent(this, GlassSettingsActivity.class);
                    i.putExtra("auto_pick_wallpaper", true);
                    startActivity(i);
                });
            } else {
                addMenuButton(box, dlg, isInDock ? "Remove from Dock" : "Pin to Dock",
                        () -> toggleDock(entry, !isInDock));
                if (!isInDock) {
                    addMenuButton(box, dlg, "Move Left", () -> moveGridEntry(entry, -1));
                    addMenuButton(box, dlg, "Move Right", () -> moveGridEntry(entry, 1));
                }
                addMenuButton(box, dlg, "Change Glass Icon Color", () -> showTintPicker(entry));
                addMenuButton(box, dlg, "App Info", () -> {
                    try {
                        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        i.setData(Uri.parse("package:" + entry.packageName));
                        startActivity(i);
                    } catch (Throwable ignored) {}
                });
                if (!entry.isSystemApp) {
                    addMenuButton(box, dlg, "Uninstall", () -> {
                        try {
                            Intent i = new Intent(Intent.ACTION_DELETE);
                            i.setData(Uri.parse("package:" + entry.packageName));
                            startActivity(i);
                        } catch (Throwable ignored) {}
                    });
                }
            }

            addMenuButton(box, dlg, "Liquid Glass Settings", this::openSettings);
            dlg.show();
        } catch (Throwable ignored) {}
    }

    private void addMenuButton(LinearLayout box, AlertDialog dlg, String text, Runnable action) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextColor(0xF0FFFFFF);
        btn.setTextSize(15);
        btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        int ph = Math.round(14 * profile.density);
        int pv = Math.round(12 * profile.density);
        btn.setPadding(ph, pv, ph, pv);

        GradientDrawable bd = new GradientDrawable();
        bd.setColor(0x22FFFFFF);
        bd.setCornerRadius(14 * profile.density);
        bd.setStroke(1, 0x33FFFFFF);
        btn.setBackground(bd);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(8 * profile.density);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(v -> {
            dlg.dismiss();
            action.run();
        });
        box.addView(btn);
    }

    private void toggleDock(AppEntry entry, boolean add) {
        List<String> dockKeys = new ArrayList<>();
        for (AppEntry e : currentDock) dockKeys.add(e.key);

        if (add) {
            if (!dockKeys.contains(entry.key)) {
                int max = prefs.getDockCount();
                if (dockKeys.size() >= max && !dockKeys.isEmpty()) {
                    dockKeys.remove(dockKeys.size() - 1);
                }
                dockKeys.add(entry.key);
            }
        } else {
            dockKeys.remove(entry.key);
        }
        prefs.saveDock(dockKeys);
        reloadAppsAsync();
    }

    private void moveGridEntry(AppEntry entry, int delta) {
        List<String> order = new ArrayList<>();
        for (AppEntry e : currentGrid) order.add(e.key);
        int idx = order.indexOf(entry.key);
        if (idx < 0) return;
        int next = Math.max(0, Math.min(order.size() - 1, idx + delta));
        if (next == idx) return;
        order.remove(idx);
        order.add(next, entry.key);
        // Append dock keys so order list stays complete
        for (AppEntry d : currentDock) order.add(d.key);
        prefs.saveOrder(order);
        reloadAppsAsync();
    }

    private void showTintPicker(final AppEntry entry) {
        final String[] names = { "Auto (Original)", "Emerald Green", "Crystal Blue", "Hot Pink",
                "Sunset Orange", "Glass Purple", "Coral Red", "Aqua Cyan", "Golden Amber" };
        final int[] colors = { 0, 0xFF15C965, 0xFF2888FF, 0xFFFF3E88,
                0xFFFF7A26, 0xFF944BFF, 0xFFFF5F49, 0xFF00C2DF, 0xFFFFB21A };
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Glass Color for " + entry.label)
                .setItems(names, (d, which) -> {
                    prefs.setCustomTint(entry.key, colors[which]);
                    iconEngine.clearCache();
                    if (homeView != null) homeView.invalidate();
                })
                .show();
    }
}
