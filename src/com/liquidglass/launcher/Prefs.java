package com.liquidglass.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Typed SharedPreferences store for all Liquid Glass Launcher customization options.
 */
public final class Prefs {
    private static final String NAME = "liquid_glass_prefs";

    // Wallpaper presets
    public static final int WP_GALLERY = -1;
    public static final int WP_MARBLE_LIGHT = 0;    // Clean bright marble aesthetic matching reference image!
    public static final int WP_AURORA_CRYSTAL = 1;
    public static final int WP_OCEAN_CAUSTIC = 2;
    public static final int WP_ROSE_QUARTZ = 3;
    public static final int WP_EMERALD_SILK = 4;
    public static final int WP_SUNSET_PEARL = 5;
    public static final int WP_OBSIDIAN_PRISM = 6;

    // Dynamic wallpaper effect styles
    public static final int FX_FLOATING_ORBS = 0;
    public static final int FX_GLASS_SHIMMER = 1;
    public static final int FX_AURORA_FLOW = 2;
    public static final int FX_WATER_CAUSTICS = 3;
    public static final int FX_BOKEH_DUST = 4;
    public static final int FX_NONE = 5;

    // Icon animation styles
    public static final int ANIM_FLOAT = 0;
    public static final int ANIM_BREATHE = 1;
    public static final int ANIM_SWING = 2;
    public static final int ANIM_TILT_ONLY = 3;
    public static final int ANIM_OFF = 4;

    // Clock widget styles
    public static final int CLOCK_DUAL_GLASS = 0;
    public static final int CLOCK_MINIMAL_3D = 1;
    public static final int CLOCK_STACKED_BOLD = 2;
    public static final int CLOCK_COMPACT_PILL = 3;
    public static final int CLOCK_ANALOG_ORB = 4;

    // Water drop ripple styles
    public static final int DROP_WATER_SPLASH = 0;
    public static final int DROP_GLASS_RING = 1;
    public static final int DROP_LIQUID_WAVE = 2;
    public static final int DROP_BURST_DROPS = 3;

    // Ripple tint colors
    public static final int DROP_COLOR_CRYSTAL = 0;
    public static final int DROP_COLOR_AQUA = 1;
    public static final int DROP_COLOR_PEARL = 2;
    public static final int DROP_COLOR_PRISM = 3;
    public static final int DROP_COLOR_PINK = 4;

    // Page transition styles
    public static final int TRANS_DEPTH_ZOOM = 0;
    public static final int TRANS_GLASS_CUBE = 1;
    public static final int TRANS_PARALLAX_FADE = 2;
    public static final int TRANS_FLOATING_CARD = 3;
    public static final int TRANS_SLIDE = 4;

    // Performance modes
    public static final int PERF_AUTO = 0;
    public static final int PERF_ULTRA_120 = 1;
    public static final int PERF_BALANCED = 2;
    public static final int PERF_LITE = 3;

    // Label color modes
    public static final int LABEL_AUTO = 0;
    public static final int LABEL_LIGHT = 1;
    public static final int LABEL_DARK = 2;

    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        this.sp = ctx.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() {
        return sp;
    }

    // --- Wallpaper & 3D Depth ---
    public int getWallpaperPreset() { return sp.getInt("wp_preset", WP_MARBLE_LIGHT); }
    public void setWallpaperPreset(int v) { sp.edit().putInt("wp_preset", v).apply(); }

    public int getDepthStrength() { return sp.getInt("depth_strength", 75); } // 0..100
    public void setDepthStrength(int v) { sp.edit().putInt("depth_strength", clamp(v, 0, 100)).apply(); }

    public int getDynamicFxStyle() { return sp.getInt("wp_fx_style", FX_WATER_CAUSTICS); }
    public void setDynamicFxStyle(int v) { sp.edit().putInt("wp_fx_style", v).apply(); }

    public int getDynamicFxIntensity() { return sp.getInt("wp_fx_intensity", 70); }
    public void setDynamicFxIntensity(int v) { sp.edit().putInt("wp_fx_intensity", clamp(v, 0, 100)).apply(); }

    public int getDynamicFxSpeed() { return sp.getInt("wp_fx_speed", 55); }
    public void setDynamicFxSpeed(int v) { sp.edit().putInt("wp_fx_speed", clamp(v, 10, 100)).apply(); }

    public int getWallpaperDim() { return sp.getInt("wp_dim", 0); } // 0..70
    public void setWallpaperDim(int v) { sp.edit().putInt("wp_dim", clamp(v, 0, 70)).apply(); }

    public int getWallpaperBlur() { return sp.getInt("wp_blur", 0); } // 0..100
    public void setWallpaperBlur(int v) { sp.edit().putInt("wp_blur", clamp(v, 0, 100)).apply(); }

    public boolean isSwipeParallax() { return sp.getBoolean("swipe_parallax", true); }
    public void setSwipeParallax(boolean v) { sp.edit().putBoolean("swipe_parallax", v).apply(); }

    public boolean isUseSystemWallpaper() { return sp.getBoolean("use_sys_wp", false); }
    public void setUseSystemWallpaper(boolean v) { sp.edit().putBoolean("use_sys_wp", v).apply(); }

    public long getGalleryWpVersion() { return sp.getLong("gallery_wp_ver", 0L); }
    public void bumpGalleryWpVersion() { sp.edit().putLong("gallery_wp_ver", System.currentTimeMillis()).apply(); }

    // --- Icons & Dual-Layer Glass ---
    public int getGridCols() { return sp.getInt("grid_cols", 4); }
    public void setGridCols(int v) { sp.edit().putInt("grid_cols", clamp(v, 3, 6)).apply(); }

    public int getGridRows() { return sp.getInt("grid_rows", 5); }
    public void setGridRows(int v) { sp.edit().putInt("grid_rows", clamp(v, 4, 7)).apply(); }

    public int getIconSizePct() { return sp.getInt("icon_size", 104); } // 70..130
    public void setIconSizePct(int v) { sp.edit().putInt("icon_size", clamp(v, 70, 130)).apply(); }

    public int getGlassDepthPct() { return sp.getInt("glass_depth", 72); } // 15..100
    public void setGlassDepthPct(int v) { sp.edit().putInt("glass_depth", clamp(v, 15, 100)).apply(); }

    public int getGlassFrostPct() { return sp.getInt("glass_frost", 70); } // 20..100
    public void setGlassFrostPct(int v) { sp.edit().putInt("glass_frost", clamp(v, 20, 100)).apply(); }

    public int getGlassShinePct() { return sp.getInt("glass_shine", 85); } // 0..100
    public void setGlassShinePct(int v) { sp.edit().putInt("glass_shine", clamp(v, 0, 100)).apply(); }

    public int getGlassTiltDeg() { return sp.getInt("glass_tilt", 14); } // 0..24
    public void setGlassTiltDeg(int v) { sp.edit().putInt("glass_tilt", clamp(v, 0, 24)).apply(); }

    public int getColorVibrancy() { return sp.getInt("icon_vibrancy", 85); } // 20..100
    public void setColorVibrancy(int v) { sp.edit().putInt("icon_vibrancy", clamp(v, 20, 100)).apply(); }

    public int getBgStripSensitivity() { return sp.getInt("bg_strip_sens", 75); } // 0..100
    public void setBgStripSensitivity(int v) { sp.edit().putInt("bg_strip_sens", clamp(v, 0, 100)).apply(); }

    public int getIconAnimStyle() { return sp.getInt("icon_anim_style", ANIM_FLOAT); }
    public void setIconAnimStyle(int v) { sp.edit().putInt("icon_anim_style", v).apply(); }

    public int getIconAnimSpeed() { return sp.getInt("icon_anim_speed", 55); } // 15..100
    public void setIconAnimSpeed(int v) { sp.edit().putInt("icon_anim_speed", clamp(v, 15, 100)).apply(); }

    public boolean isShowLabels() { return sp.getBoolean("show_labels", true); }
    public void setShowLabels(boolean v) { sp.edit().putBoolean("show_labels", v).apply(); }

    public int getLabelColorMode() { return sp.getInt("label_color", LABEL_AUTO); }
    public void setLabelColorMode(int v) { sp.edit().putInt("label_color", v).apply(); }

    public int getLabelSizeSp() { return sp.getInt("label_size", 11); } // 9..15
    public void setLabelSizeSp(int v) { sp.edit().putInt("label_size", clamp(v, 9, 15)).apply(); }

    public boolean isShowDock() { return sp.getBoolean("show_dock", true); }
    public void setShowDock(boolean v) { sp.edit().putBoolean("show_dock", v).apply(); }

    public int getDockCount() { return sp.getInt("dock_count", 4); } // 3..5
    public void setDockCount(int v) { sp.edit().putInt("dock_count", clamp(v, 3, 5)).apply(); }

    public boolean isDockGlassBar() { return sp.getBoolean("dock_glass_bar", false); } // default OFF so zero background!
    public void setDockGlassBar(boolean v) { sp.edit().putBoolean("dock_glass_bar", v).apply(); }

    public boolean isUseVectorGlassIcons() { return sp.getBoolean("use_vector_glass", true); }
    public void setUseVectorGlassIcons(boolean v) { sp.edit().putBoolean("use_vector_glass", v).apply(); }

    // --- Clock Widget ---
    public boolean isShowClock() { return sp.getBoolean("show_clock", true); }
    public void setShowClock(boolean v) { sp.edit().putBoolean("show_clock", v).apply(); }

    public int getClockStyle() { return sp.getInt("clock_style", CLOCK_DUAL_GLASS); }
    public void setClockStyle(int v) { sp.edit().putInt("clock_style", v).apply(); }

    public boolean isClockAllPages() { return sp.getBoolean("clock_all_pages", false); }
    public void setClockAllPages(boolean v) { sp.edit().putBoolean("clock_all_pages", v).apply(); }

    public boolean isClock24Hour() { return sp.getBoolean("clock_24h", false); }
    public void setClock24Hour(boolean v) { sp.edit().putBoolean("clock_24h", v).apply(); }

    public boolean isClockShowSeconds() { return sp.getBoolean("clock_seconds", false); }
    public void setClockShowSeconds(boolean v) { sp.edit().putBoolean("clock_seconds", v).apply(); }

    public boolean isClockShowDate() { return sp.getBoolean("clock_date", true); }
    public void setClockShowDate(boolean v) { sp.edit().putBoolean("clock_date", v).apply(); }

    public boolean isClockShowBattery() { return sp.getBoolean("clock_battery", true); }
    public void setClockShowBattery(boolean v) { sp.edit().putBoolean("clock_battery", v).apply(); }

    public int getClockGlassOpacity() { return sp.getInt("clock_glass_opacity", 42); } // 10..90
    public void setClockGlassOpacity(int v) { sp.edit().putInt("clock_glass_opacity", clamp(v, 10, 90)).apply(); }

    public int getClockScalePct() { return sp.getInt("clock_scale", 100); } // 75..125
    public void setClockScalePct(int v) { sp.edit().putInt("clock_scale", clamp(v, 75, 125)).apply(); }

    // --- Water Drop Touch Effect ---
    public boolean isWaterDropEnabled() { return sp.getBoolean("water_drop_on", true); }
    public void setWaterDropEnabled(boolean v) { sp.edit().putBoolean("water_drop_on", v).apply(); }

    public int getWaterDropStyle() { return sp.getInt("water_drop_style", DROP_WATER_SPLASH); }
    public void setWaterDropStyle(int v) { sp.edit().putInt("water_drop_style", v).apply(); }

    public int getWaterDropIntensity() { return sp.getInt("water_drop_intensity", 80); } // 20..100
    public void setWaterDropIntensity(int v) { sp.edit().putInt("water_drop_intensity", clamp(v, 20, 100)).apply(); }

    public int getWaterDropColor() { return sp.getInt("water_drop_color", DROP_COLOR_CRYSTAL); }
    public void setWaterDropColor(int v) { sp.edit().putInt("water_drop_color", v).apply(); }

    public boolean isHapticsEnabled() { return sp.getBoolean("haptics_on", true); }
    public void setHapticsEnabled(boolean v) { sp.edit().putBoolean("haptics_on", v).apply(); }

    // --- Motion, Performance & Stability ---
    public int getPerfMode() { return sp.getInt("perf_mode", PERF_AUTO); }
    public void setPerfMode(int v) { sp.edit().putInt("perf_mode", v).apply(); }

    public int getPageTransition() { return sp.getInt("page_transition", TRANS_DEPTH_ZOOM); }
    public void setPageTransition(int v) { sp.edit().putInt("page_transition", v).apply(); }

    public boolean isTiltSensorEnabled() { return sp.getBoolean("tilt_sensor", true); }
    public void setTiltSensorEnabled(boolean v) { sp.edit().putBoolean("tilt_sensor", v).apply(); }

    public boolean isHideStatusBar() { return sp.getBoolean("hide_status_bar", false); }
    public void setHideStatusBar(boolean v) { sp.edit().putBoolean("hide_status_bar", v).apply(); }

    public boolean isDoubleTapSettings() { return sp.getBoolean("double_tap_settings", true); }
    public void setDoubleTapSettings(boolean v) { sp.edit().putBoolean("double_tap_settings", v).apply(); }

    // --- Custom Icon Tint Overrides ---
    public int getCustomTint(String componentKey) {
        return sp.getInt("tint_" + componentKey, 0);
    }

    public void setCustomTint(String componentKey, int color) {
        if (color == 0) {
            sp.edit().remove("tint_" + componentKey).apply();
        } else {
            sp.edit().putInt("tint_" + componentKey, color).apply();
        }
    }

    // --- Custom App Order & Dock Persistence ---
    public List<String> getSavedOrder() {
        String raw = sp.getString("app_order", "");
        if (raw == null || raw.trim().isEmpty()) return new ArrayList<>();
        return new ArrayList<>(Arrays.asList(raw.split("\\|")));
    }

    public void saveOrder(List<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) sb.append('|');
            sb.append(keys.get(i));
        }
        sp.edit().putString("app_order", sb.toString()).apply();
    }

    public List<String> getSavedDock() {
        String raw = sp.getString("dock_keys", "");
        if (raw == null || raw.trim().isEmpty()) return new ArrayList<>();
        return new ArrayList<>(Arrays.asList(raw.split("\\|")));
    }

    public void saveDock(List<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) sb.append('|');
            sb.append(keys.get(i));
        }
        sp.edit().putString("dock_keys", sb.toString()).apply();
    }

    /** Version counter bumped on every visual setting change so views refresh immediately. */
    public long getSettingsRevision() {
        return sp.getLong("settings_rev", 0L);
    }

    public void bumpSettingsRevision() {
        sp.edit().putLong("settings_rev", System.currentTimeMillis()).apply();
    }

    public void resetAll() {
        sp.edit().clear().apply();
        bumpSettingsRevision();
    }

    public void resetLayoutOnly() {
        sp.edit().remove("app_order").remove("dock_keys").apply();
        bumpSettingsRevision();
    }

    public boolean isLightWallpaper() {
        int wp = getWallpaperPreset();
        return wp == WP_MARBLE_LIGHT || wp == WP_ROSE_QUARTZ || wp == WP_SUNSET_PEARL;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
