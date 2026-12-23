package com.liquidglass.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Safely discovers ALL launchable system and third-party apps across Android 9-18+
 * (Pixel, Realme, Oppo, Samsung, Xiaomi, etc.), applies saved user ordering and dock pins,
 * and ensures zero duplicates and zero crashes on bad OEM metadata.
 */
public final class AppRepository {
    private AppRepository() {}

    public static class LoadedApps {
        public final List<AppEntry> gridApps;
        public final List<AppEntry> dockApps;

        public LoadedApps(List<AppEntry> gridApps, List<AppEntry> dockApps) {
            this.gridApps = gridApps;
            this.dockApps = dockApps;
        }
    }

    public static LoadedApps loadAllApps(Context ctx, Prefs prefs) {
        PackageManager pm = ctx.getPackageManager();
        String selfPkg = ctx.getPackageName();
        Map<String, AppEntry> byKey = new HashMap<>();

        try {
            Intent intent = new Intent(Intent.ACTION_MAIN, null);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);

            List<ResolveInfo> infos;
            if (Build.VERSION.SDK_INT >= 33) {
                infos = pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L));
            } else {
                infos = pm.queryIntentActivities(intent, 0);
            }

            if (infos != null) {
                for (ResolveInfo ri : infos) {
                    try {
                        if (ri == null || ri.activityInfo == null) continue;
                        String pkg = ri.activityInfo.packageName;
                        String act = ri.activityInfo.name;
                        if (pkg == null || act == null) continue;
                        // Hide our own launcher entry because we provide a dedicated Glass Settings icon!
                        if (pkg.equals(selfPkg)) continue;

                        CharSequence cs = null;
                        try { cs = ri.loadLabel(pm); } catch (Throwable ignored) {}
                        String label = (cs != null && cs.length() > 0) ? cs.toString().trim() : pkg;

                        boolean isSys = false;
                        try {
                            ApplicationInfo ai = ri.activityInfo.applicationInfo;
                            if (ai != null) {
                                isSys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                                        || (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                            }
                        } catch (Throwable ignored) {}

                        int cat = AppEntry.detectCategory(pkg, label);
                        AppEntry entry = new AppEntry(pkg, act, label, isSys, false, cat);
                        byKey.put(entry.key, entry);
                    } catch (Throwable ignored) {
                        // Skip any single corrupted OEM package metadata without failing the scan
                    }
                }
            }
        } catch (Throwable ignored) {}

        // Always include the dedicated Liquid Glass Settings icon on Home Screen!
        AppEntry settingsEntry = new AppEntry(
                selfPkg, GlassSettingsActivity.class.getName(),
                "Glass Settings", false, true, AppEntry.CAT_SETTINGS
        );
        byKey.put(settingsEntry.key, settingsEntry);

        // Sort new/unsorted apps: put iconic reference apps first so Page 1 immediately looks stunning!
        List<AppEntry> all = new ArrayList<>(byKey.values());
        Collections.sort(all, (a, b) -> {
            int pa = showcasePriority(a);
            int pb = showcasePriority(b);
            if (pa != pb) return Integer.compare(pa, pb);
            return a.label.toLowerCase(Locale.US).compareTo(b.label.toLowerCase(Locale.US));
        });

        // Apply saved custom order if present
        List<String> savedOrder = prefs.getSavedOrder();
        List<AppEntry> ordered = new ArrayList<>(all.size());
        Set<String> placed = new HashSet<>();
        for (String key : savedOrder) {
            AppEntry e = byKey.get(key);
            if (e != null && placed.add(key)) {
                ordered.add(e);
            }
        }
        for (AppEntry e : all) {
            if (placed.add(e.key)) {
                ordered.add(e);
            }
        }

        // Build dock (4 or 5 pinned favorites)
        int dockSize = prefs.isShowDock() ? prefs.getDockCount() : 0;
        List<AppEntry> dockApps = new ArrayList<>();
        Set<String> dockSet = new HashSet<>();

        if (dockSize > 0) {
            List<String> savedDock = prefs.getSavedDock();
            for (String key : savedDock) {
                if (dockApps.size() >= dockSize) break;
                AppEntry e = byKey.get(key);
                if (e != null && dockSet.add(key)) {
                    dockApps.add(e);
                }
            }
            // Auto-populate dock with classic essentials if empty/short
            if (dockApps.size() < dockSize) {
                int[] preferredCats = {
                        AppEntry.CAT_PHONE,
                        AppEntry.CAT_MESSAGES,
                        AppEntry.CAT_BROWSER,
                        AppEntry.CAT_CAMERA,
                        AppEntry.CAT_WHATSAPP,
                        AppEntry.CAT_GALLERY
                };
                for (int cat : preferredCats) {
                    if (dockApps.size() >= dockSize) break;
                    for (AppEntry e : ordered) {
                        if (e.category == cat && !dockSet.contains(e.key) && !e.isVirtualSettings) {
                            dockApps.add(e);
                            dockSet.add(e.key);
                            break;
                        }
                    }
                }
            }
            if (dockApps.size() < dockSize) {
                for (AppEntry e : ordered) {
                    if (dockApps.size() >= dockSize) break;
                    if (!dockSet.contains(e.key)) {
                        dockApps.add(e);
                        dockSet.add(e.key);
                    }
                }
            }
        }

        // Home screen grid contains ALL remaining apps (zero app drawer!)
        List<AppEntry> gridApps = new ArrayList<>(ordered.size());
        for (AppEntry e : ordered) {
            if (!dockSet.contains(e.key)) {
                gridApps.add(e);
            }
        }

        return new LoadedApps(gridApps, dockApps);
    }

    private static int showcasePriority(AppEntry e) {
        if (e.isVirtualSettings) return 2;
        switch (e.category) {
            case AppEntry.CAT_SHOP:     return 0;
            case AppEntry.CAT_GALLERY:  return 1;
            case AppEntry.CAT_SETTINGS: return 3;
            case AppEntry.CAT_CALENDAR: return 4;
            case AppEntry.CAT_MESSAGES: return 5;
            case AppEntry.CAT_CAMERA:   return 6;
            case AppEntry.CAT_WHATSAPP: return 7;
            case AppEntry.CAT_MUSIC:    return 8;
            case AppEntry.CAT_VIDEO:    return 9;
            case AppEntry.CAT_MAPS:     return 10;
            case AppEntry.CAT_FILES:    return 11;
            case AppEntry.CAT_CLOCK:    return 12;
            case AppEntry.CAT_MAIL:     return 13;
            case AppEntry.CAT_CALC:     return 14;
            case AppEntry.CAT_NOTES:    return 15;
            case AppEntry.CAT_PHONE:    return 16;
            case AppEntry.CAT_CONTACTS: return 17;
            case AppEntry.CAT_BROWSER:  return 18;
            case AppEntry.CAT_WEATHER:  return 19;
            case AppEntry.CAT_PAY:      return 20;
            case AppEntry.CAT_GAMES:    return 21;
            case AppEntry.CAT_SECURITY: return 22;
            case AppEntry.CAT_RECORDER: return 23;
            case AppEntry.CAT_DOWNLOAD: return 24;
            case AppEntry.CAT_COMPASS:  return 25;
            default:                    return e.isSystemApp ? 50 : 40;
        }
    }
}
