package com.liquidglass.launcher;

import android.app.ActivityManager;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;

/**
 * Hardware profile detector that automatically tunes bitmap memory, icon resolution,
 * cache budgets, and particle counts for both 4GB RAM budget devices (e.g., Realme C83)
 * and 8GB+ high-refresh flagships (e.g., Google Pixel 10a), on 32-bit and 64-bit CPUs.
 */
public final class DeviceProfile {
    public final long totalRamMb;
    public final boolean isLowRam;
    public final boolean is64Bit;
    public final float refreshRate;
    public final boolean hasGyroscope;
    public final boolean hasAccelerometer;
    public final boolean hasRotationVector;
    public final int screenWidth;
    public final int screenHeight;
    public final float density;

    private DeviceProfile(Context ctx) {
        long ramMb = 4096;
        boolean lowRamFlag = false;
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                lowRamFlag = am.isLowRamDevice();
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                if (mi.totalMem > 0) {
                    ramMb = mi.totalMem / (1024L * 1024L);
                }
            }
        } catch (Throwable ignored) {}

        this.totalRamMb = ramMb;
        this.isLowRam = lowRamFlag || ramMb <= 4800L;
        this.is64Bit = Build.SUPPORTED_64_BIT_ABIS != null && Build.SUPPORTED_64_BIT_ABIS.length > 0;

        float hz = 60f;
        int w = 1080;
        int h = 2400;
        float d = 2.75f;
        try {
            DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
            if (dm != null) {
                w = Math.max(480, dm.widthPixels);
                h = Math.max(800, dm.heightPixels);
                d = dm.density > 0 ? dm.density : 2.75f;
            }
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                Display display = wm.getDefaultDisplay();
                if (display != null && display.getRefreshRate() > 20f) {
                    hz = display.getRefreshRate();
                }
            }
        } catch (Throwable ignored) {}
        this.refreshRate = hz;
        this.screenWidth = w;
        this.screenHeight = h;
        this.density = d;

        boolean gyro = false;
        boolean accel = false;
        boolean rot = false;
        try {
            SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
            if (sm != null) {
                gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null;
                accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
                rot = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null
                        || sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null;
            }
        } catch (Throwable ignored) {}
        this.hasGyroscope = gyro;
        this.hasAccelerometer = accel;
        this.hasRotationVector = rot;
    }

    public static DeviceProfile detect(Context ctx) {
        return new DeviceProfile(ctx.getApplicationContext());
    }

    /** Returns safe cache budget in bytes for dual-layer glass icons. */
    public int getIconCacheBytes(int perfMode) {
        if (perfMode == Prefs.PERF_LITE || (perfMode == Prefs.PERF_AUTO && isLowRam)) {
            return 10 * 1024 * 1024; // 10 MB ultra-safe for 4GB RAM
        }
        return 22 * 1024 * 1024; // 22 MB crisp for 8GB+ RAM
    }

    /** Max dimension when decoding gallery wallpapers (prevents OOM). */
    public int getMaxWallpaperDim(int perfMode) {
        int target = Math.max(screenWidth, screenHeight);
        if (perfMode == Prefs.PERF_LITE || (perfMode == Prefs.PERF_AUTO && isLowRam)) {
            return Math.min(1440, target);
        }
        return Math.min(2048, Math.max(1600, target));
    }

    /** Icon bitmap pixel resolution for crisp frosted edges without wasting RAM. */
    public int getIconRenderSizePx(int perfMode) {
        if (perfMode == Prefs.PERF_LITE || (perfMode == Prefs.PERF_AUTO && isLowRam)) {
            return 144;
        }
        return 192;
    }

    /** Frame interval hint in milliseconds based on user preference & hardware. */
    public boolean shouldCapTo60Fps(int perfMode) {
        return perfMode == Prefs.PERF_BALANCED
                || perfMode == Prefs.PERF_LITE
                || (perfMode == Prefs.PERF_AUTO && isLowRam);
    }

    public boolean isLiteMode(int perfMode) {
        return perfMode == Prefs.PERF_LITE || (perfMode == Prefs.PERF_AUTO && isLowRam);
    }

    public static String formatAbis() {
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis == null || abis.length == 0) return "unknown";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < abis.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(abis[i]);
        }
        return sb.toString();
    }

    public String getSummaryLine() {
        return "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") • "
                + (is64Bit ? "64-bit" : "32-bit") + " • "
                + String.format(java.util.Locale.US, "%.1f GB RAM", totalRamMb / 1024f) + " • "
                + Math.round(refreshRate) + "Hz";
    }
}
