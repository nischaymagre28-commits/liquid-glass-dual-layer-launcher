package com.liquidglass.launcher;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;
import android.util.Log;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Global application entry point with a defensive crash shield so unexpected OEM
 * quirks (e.g., on budget Realme/Unisoc/ColorOS ROMs) are captured cleanly rather
 * than causing an endless launcher crash loop.
 */
public class GlassApplication extends Application {
    private static final String TAG = "LiquidGlassLauncher";
    private static final String CRASH_PREFS = "glass_crash_log";
    private static final String KEY_LAST_LOG = "last_crash_log";
    private static final String KEY_LAST_TIME = "last_crash_time_ms";

    private static volatile GlassApplication sInstance;

    public static GlassApplication get() {
        return sInstance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sInstance = this;
        installCrashShield();
    }

    private void installCrashShield() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                String report = buildCrashReport(thread, throwable);
                Log.e(TAG, report);
                saveCrashLog(this, report);

                long now = System.currentTimeMillis();
                SharedPreferences sp = getSharedPreferences(CRASH_PREFS, MODE_PRIVATE);
                long lastRecovery = sp.getLong("last_recovery_launch", 0L);

                // Launch recovery screen in isolated :recovery process only if not loop-crashing
                if (now - lastRecovery > 4000L && thread == getMainLooper().getThread()) {
                    sp.edit().putLong("last_recovery_launch", now).apply();
                    Intent i = new Intent(this, SafeCrashActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    i.putExtra("crash_report", report);
                    startActivity(i);
                }
            } catch (Throwable ignored) {
                // Never crash inside crash handler
            }
            if (thread == getMainLooper().getThread()) {
                try {
                    Process.killProcess(Process.myPid());
                } catch (Throwable ignored) {}
            } else if (previous != null) {
                // Swallow non-fatal background thread errors safely after logging!
                Log.w(TAG, "Recovered from background thread error: " + throwable.getMessage());
            }
        });
    }

    private String buildCrashReport(Thread t, Throwable e) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        pw.println("Liquid Glass Launcher Crash Report");
        pw.println("Time: " + time);
        pw.println("Device: " + Build.MANUFACTURER + " " + Build.MODEL);
        pw.println("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        pw.println("ABIs: " + DeviceProfile.formatAbis());
        pw.println("Thread: " + (t != null ? t.getName() : "unknown"));
        pw.println("---");
        e.printStackTrace(pw);
        return sw.toString();
    }

    public static void saveCrashLog(Context ctx, String report) {
        try {
            if (report.length() > 8000) {
                report = report.substring(0, 8000);
            }
            ctx.getSharedPreferences(CRASH_PREFS, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_LOG, report)
                    .putLong(KEY_LAST_TIME, System.currentTimeMillis())
                    .apply();
        } catch (Throwable ignored) {}
    }

    public static String getLastCrashLog(Context ctx) {
        try {
            return ctx.getSharedPreferences(CRASH_PREFS, MODE_PRIVATE)
                    .getString(KEY_LAST_LOG, "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static void clearCrashLog(Context ctx) {
        try {
            ctx.getSharedPreferences(CRASH_PREFS, MODE_PRIVATE)
                    .edit()
                    .remove(KEY_LAST_LOG)
                    .remove(KEY_LAST_TIME)
                    .apply();
        } catch (Throwable ignored) {}
    }
}
