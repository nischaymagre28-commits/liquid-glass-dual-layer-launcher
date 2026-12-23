package com.liquidglass.launcher;

import android.content.ComponentName;

/**
 * Lightweight immutable-ish entry representing a launchable system or third-party app
 * displayed on the home screen (no app drawer).
 */
public final class AppEntry {
    public static final String SETTINGS_KEY = "__liquid_glass_settings__";

    // Semantic icon categories matching the dual-layer frosted glass design language
    public static final int CAT_GENERIC = 0;
    public static final int CAT_SHOP = 1;      // Green cart (exact match to reference)
    public static final int CAT_GALLERY = 2;   // Blue photos (exact match to reference)
    public static final int CAT_SETTINGS = 3;  // Pink gear (exact match to reference)
    public static final int CAT_CALENDAR = 4;  // Orange calendar (exact match to reference)
    public static final int CAT_MESSAGES = 5;  // Purple bubble (exact match to reference)
    public static final int CAT_CAMERA = 6;    // Coral camera (exact match to reference)
    public static final int CAT_PHONE = 7;     // Emerald handset
    public static final int CAT_CONTACTS = 8;  // Indigo person
    public static final int CAT_CLOCK = 9;     // Cyan clock
    public static final int CAT_MUSIC = 10;    // Magenta-violet note
    public static final int CAT_VIDEO = 11;    // Crimson play
    public static final int CAT_BROWSER = 12;  // Sky-blue globe
    public static final int CAT_MAIL = 13;     // Coral-red envelope
    public static final int CAT_FILES = 14;    // Amber folder
    public static final int CAT_CALC = 15;     // Teal calculator
    public static final int CAT_MAPS = 16;     // Mint-blue pin
    public static final int CAT_NOTES = 17;    // Golden notepad
    public static final int CAT_WEATHER = 18;  // Sun-blue cloud
    public static final int CAT_WHATSAPP = 19; // Vibrant emerald chat
    public static final int CAT_PAY = 20;      // Royal blue wallet/UPI
    public static final int CAT_GAMES = 21;    // Neon purple controller
    public static final int CAT_RECORDER = 22; // Ruby microphone
    public static final int CAT_SECURITY = 23; // Aqua shield
    public static final int CAT_DOWNLOAD = 24; // Azure arrow
    public static final int CAT_COMPASS = 25;  // Scarlet compass

    public final String key;
    public final String packageName;
    public final String activityName;
    public final String label;
    public final boolean isSystemApp;
    public final boolean isVirtualSettings;
    public final int category;
    public final int phaseSeed; // Unique deterministic animation offset per app

    public AppEntry(String packageName, String activityName, String label,
                    boolean isSystemApp, boolean isVirtualSettings, int category) {
        this.packageName = packageName;
        this.activityName = activityName;
        this.label = label != null ? label : packageName;
        this.isSystemApp = isSystemApp;
        this.isVirtualSettings = isVirtualSettings;
        this.category = category;
        this.key = isVirtualSettings ? SETTINGS_KEY : (packageName + "/" + activityName);
        this.phaseSeed = Math.abs(this.key.hashCode());
    }

    public ComponentName toComponentName() {
        return new ComponentName(packageName, activityName);
    }

    public static int detectCategory(String pkg, String label) {
        String p = (pkg == null ? "" : pkg).toLowerCase(java.util.Locale.US);
        String l = (label == null ? "" : label).toLowerCase(java.util.Locale.US);

        if (p.equals("com.liquidglass.launcher")) return CAT_SETTINGS;

        // Exact reference-style flagship categories first
        if (containsAny(p, "whatsapp") || containsAny(l, "whatsapp")) return CAT_WHATSAPP;
        if (containsAny(p, "vending", "shopping", "amazon", "flipkart", "myntra", "meesho", "store", "shop", "market")
                || containsAny(l, "play store", "shop", "store", "amazon", "flipkart", "cart")) return CAT_SHOP;
        if (containsAny(p, "gallery", "photos", "album", "pic", "imageviewer")
                || containsAny(l, "gallery", "photos", "albums")) return CAT_GALLERY;
        if (containsAny(p, "settings", "android.settings")
                || l.equals("settings")) return CAT_SETTINGS;
        if (containsAny(p, "calendar", "calender")
                || containsAny(l, "calendar")) return CAT_CALENDAR;
        if (containsAny(p, "camera", "gcam", "opencamera")
                || containsAny(l, "camera")) return CAT_CAMERA;
        if (containsAny(p, "messaging", "mms", "sms", "telegram", "signal", "messenger", "orca", "chat")
                || containsAny(l, "messages", "messaging", "sms", "telegram", "signal", "chat")) return CAT_MESSAGES;

        // Rich extended system & popular app icons
        if (containsAny(p, "dialer", "telecom", "incallui", "phone", "call")
                || l.equals("phone") || l.equals("dialer")) return CAT_PHONE;
        if (containsAny(p, "contacts", "people")
                || containsAny(l, "contacts")) return CAT_CONTACTS;
        if (containsAny(p, "deskclock", "alarm", "clock", "timer")
                || l.equals("clock")) return CAT_CLOCK;
        if (containsAny(p, "music", "spotify", "saavn", "gaana", "audio", "wynk", "sound")
                || containsAny(l, "music", "spotify")) return CAT_MUSIC;
        if (containsAny(p, "youtube", "vlc", "mxplayer", "video", "netflix", "hotstar", "primevideo")
                || containsAny(l, "youtube", "videos", "video")) return CAT_VIDEO;
        if (containsAny(p, "chrome", "browser", "firefox", "opera", "brave", "edge", "heytap.browser")
                || containsAny(l, "chrome", "browser", "internet")) return CAT_BROWSER;
        if (containsAny(p, "gm", "gmail", "email", "mail", "outlook")
                || containsAny(l, "gmail", "mail", "email")) return CAT_MAIL;
        if (containsAny(p, "filemanager", "documentsui", "files", "nbu.files", "myfiles", "explorer")
                || containsAny(l, "files", "file manager", "my files")) return CAT_FILES;
        if (containsAny(p, "calculator", "calc")
                || containsAny(l, "calculator")) return CAT_CALC;
        if (containsAny(p, "maps", "navigation", "waze", "uber", "ola")
                || containsAny(l, "maps", "navigation")) return CAT_MAPS;
        if (containsAny(p, "keep", "notes", "memo", "notebook")
                || containsAny(l, "notes", "keep notes", "memo")) return CAT_NOTES;
        if (containsAny(p, "weather")
                || containsAny(l, "weather")) return CAT_WEATHER;
        if (containsAny(p, "paisa", "gpay", "paytm", "phonepe", "wallet", "bhim", "upi", "bank")
                || containsAny(l, "gpay", "paytm", "phonepe", "wallet")) return CAT_PAY;
        if (containsAny(p, "game", "play.games", "pubg", "bgmi", "freefire", "cod")
                || containsAny(l, "games", "game space")) return CAT_GAMES;
        if (containsAny(p, "recorder", "soundrecorder", "voicenote")
                || containsAny(l, "recorder", "voice")) return CAT_RECORDER;
        if (containsAny(p, "security", "safecenter", "phonemanager", "cleaner", "guard", "antivirus")
                || containsAny(l, "security", "phone manager", "cleaner")) return CAT_SECURITY;
        if (containsAny(p, "downloads", "downloadui")
                || containsAny(l, "downloads")) return CAT_DOWNLOAD;
        if (containsAny(p, "compass")
                || containsAny(l, "compass")) return CAT_COMPASS;

        return CAT_GENERIC;
    }

    private static boolean containsAny(String haystack, String... needles) {
        if (haystack.isEmpty()) return false;
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }
}
