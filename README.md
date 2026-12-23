# Liquid Glass Launcher

A lightweight, crash-shielded, **dual-layer frosted liquid glass** Android HOME launcher designed for universal compatibility across **32-bit and 64-bit** devices, **4 GB & 8 GB+ RAM** phones (tuned for both Realme C83 and Google Pixel 10a), and **Android 9 through Android 18+** (`minSdk 28`, `targetSdk 35`, `compileSdk 36`).

## Highlights

- **Dual-Layer Frosted Liquid Glass Icons (No Box Backgrounds)**
  - Hand-crafted dual-layer glass vector icons for 25 common app categories (Shopping, Gallery, Settings, Calendar, Messages, Camera, Phone, Contacts, Clock, Music, Video, Browser, Mail, Files, Calculator, Maps, Notes, Weather, WhatsApp, Pay/UPI, Games, Recorder, Security, Downloads, Compass).
  - Automatic procedural dual-layer glass converter for **every system and third-party app**, with corner-seeded uniform background stripping and vibrant dominant color extraction.
  - Independent **3D parallax** between each icon's vibrant back layer and frosted glass front layer.
  - Idle animations: *Float*, *Breathe*, *Swing*, *Tilt Only*, *Off* — plus liquid press/launch bounce.
- **No App Drawer — Home Screen Only**
  - All launchable apps live directly on paginated 3D home screen pages with live install/uninstall sync.
  - 5 page transitions (*Depth Zoom*, *Glass Cube*, *Parallax Fade*, *Floating Card*, *Slide*).
  - Floating dock (no background bar by default) and long-press liquid glass action menu (App Info, Pin/Unpin Dock, Move Left/Right, Custom Glass Color Tint, Uninstall).
- **3D Depth Wallpaper & Gallery Picker**
  - 7 built-in 3D wallpapers (default: *Pearl Marble Light*).
  - Zero-permission Gallery photo picker (`ACTION_OPEN_DOCUMENT`) with EXIF orientation fix, safe `inSampleSize` downsampling, and optional frosted blur.
  - Dynamic live effects: *Water Caustics*, *Floating Orbs*, *Aurora Flow*, *Glass Shimmer*, *Bokeh Dust*.
- **3D Transparent Liquid Glass Clock Widget**
  - 5 styles (*Dual Glass*, *Minimal 3D*, *Stacked Bold*, *Compact Pill*, *Analog Orb*) with 3D tilt depth, 12h/24h format, seconds, date, and battery `%` pill.
- **Water Drop Touch Effect**
  - Physics-based concentric refracting glass ripples and splashing micro-droplets on tap and drag (*Water Splash*, *Glass Ring*, *Liquid Wave*, *Droplet Burst*).
- **Crash Shield & Universal Compatibility**
  - Pure DEX APK with **zero native `.so` libraries** — runs on `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`, and is 16 KB page-size compliant.
  - Auto RAM profiling: ≤ 4.8 GB RAM uses Lite memory budgets (`10 MB` icon cache, `RGB_565` downsampled wallpaper, 60 fps cap); 8 GB+ RAM uses full quality up to 120 Hz.
  - Safe hardware-bitmap conversion, guarded Android 13–16+ APIs (`RECEIVER_EXPORTED`, `OnBackInvokedCallback`, `WindowInsets`), and an isolated `:recovery` crash screen (`SafeCrashActivity`).

## Download APK

Download the signed 85 KB universal APK directly:

- **[LiquidGlassLauncher.apk (v1.0.0)](https://github.com/nischaymagre28-commits/liquid-glass-dual-layer-launcher/raw/main/releases/LiquidGlassLauncher.apk)**

## Build from Source

Requires Android SDK (`platforms/android-36`, `build-tools/35.0.0`), JDK 11+, and Python 3.

```bash
chmod +x build.sh
./build.sh
```

Output: `LiquidGlassLauncher.apk` (signed with v1/v2/v3 signatures and zipaligned).
