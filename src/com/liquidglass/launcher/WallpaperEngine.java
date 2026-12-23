package com.liquidglass.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Random;

/**
 * 3D Depth & Dynamic Liquid Wallpaper Engine.
 *
 * - 7 built-in curated liquid glass wallpapers (default: clean Pearl Marble matching
 *   the attached Figma glass effect reference image!).
 * - Zero-permission safe Gallery wallpaper loader (downsampled with inSampleSize +
 *   EXIF orientation fix + optional fast downscale blur — zero OOM on 4GB RAM!).
 * - Real-time 3D parallax tilt + swipe depth + dynamic animated effects (Water Caustics,
 *   Floating Glass Orbs, Aurora Flow, Glass Shimmer, Bokeh Dust) rendered with safe
 *   Canvas gradients so it runs flawlessly on both Pixel 10a and Realme C83 GPUs.
 */
public final class WallpaperEngine {
    public static final String GALLERY_FILE = "user_wallpaper.img";

    public static final String[] PRESET_NAMES = {
            "Pearl Marble (Light)",
            "Crystal Aurora",
            "Ocean Caustic",
            "Rose Quartz",
            "Emerald Silk",
            "Sunset Pearl",
            "Obsidian Prism"
    };

    private static final class FloatingOrb {
        float x, y;         // normalized 0..1
        float radius;       // normalized min(w,h) fraction
        float speedX, speedY;
        float phase;
        float depth;        // 0.3..1.4 parallax multiplier
        int colorIdx;
    }

    private final Context appCtx;
    private final Prefs prefs;
    private final DeviceProfile profile;

    private Bitmap cachedGalleryBmp;
    private Bitmap cachedBlurredBmp;
    private long loadedGalleryVer = -1L;
    private int loadedBlurLevel = -1;

    private final FloatingOrb[] orbs;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();

    private int cachedW = -1, cachedH = -1, cachedPreset = -99;
    private Shader presetBgShader;

    public WallpaperEngine(Context ctx, Prefs prefs, DeviceProfile profile) {
        this.appCtx = ctx.getApplicationContext();
        this.prefs = prefs;
        this.profile = profile;

        Random rng = new Random(20261223L);
        int count = 18;
        orbs = new FloatingOrb[count];
        for (int i = 0; i < count; i++) {
            FloatingOrb o = new FloatingOrb();
            o.x = rng.nextFloat();
            o.y = rng.nextFloat();
            o.radius = (i < 6) ? (0.14f + rng.nextFloat() * 0.16f) : (0.015f + rng.nextFloat() * 0.045f);
            o.speedX = (rng.nextFloat() - 0.5f) * 0.018f;
            o.speedY = (rng.nextFloat() - 0.5f) * 0.016f;
            o.phase = rng.nextFloat() * 6.28318f;
            o.depth = (i < 6) ? (0.45f + rng.nextFloat() * 0.45f) : (0.85f + rng.nextFloat() * 0.65f);
            o.colorIdx = i % 4;
            orbs[i] = o;
        }
    }

    public boolean hasCustomGalleryWallpaper() {
        File f = new File(appCtx.getFilesDir(), GALLERY_FILE);
        return f.exists() && f.length() > 128;
    }

    /** Copies user-picked gallery photo into private app storage safely (no runtime storage permission needed!). */
    public static boolean importGalleryWallpaper(Context ctx, Uri uri, Prefs prefs) {
        if (uri == null) return false;
        File dst = new File(ctx.getFilesDir(), GALLERY_FILE);
        File tmp = new File(ctx.getFilesDir(), GALLERY_FILE + ".tmp");
        InputStream in = null;
        FileOutputStream out = null;
        try {
            in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) return false;
            out = new FileOutputStream(tmp);
            byte[] buf = new byte[16 * 1024];
            int n;
            long total = 0;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > 35L * 1024L * 1024L) {
                    // Safety cap against huge raw files
                    break;
                }
                out.write(buf, 0, n);
            }
            out.flush();
            if (total < 128) {
                tmp.delete();
                return false;
            }
            if (dst.exists()) dst.delete();
            if (!tmp.renameTo(dst)) return false;
            prefs.setWallpaperPreset(Prefs.WP_GALLERY);
            prefs.setUseSystemWallpaper(false);
            prefs.bumpGalleryWpVersion();
            prefs.bumpSettingsRevision();
            return true;
        } catch (Throwable ignored) {
            try { tmp.delete(); } catch (Throwable ignored2) {}
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) {}
            try { if (out != null) out.close(); } catch (Throwable ignored) {}
        }
    }

    public void reloadIfNeeded() {
        int preset = prefs.getWallpaperPreset();
        long ver = prefs.getGalleryWpVersion();
        int blur = prefs.getWallpaperBlur();

        if (preset == Prefs.WP_GALLERY) {
            if (cachedGalleryBmp == null || loadedGalleryVer != ver || cachedGalleryBmp.isRecycled()) {
                loadGalleryBitmap();
                loadedGalleryVer = ver;
                loadedBlurLevel = -1;
            }
            if (cachedGalleryBmp != null && blur > 0 && loadedBlurLevel != blur) {
                rebuildBlurredGallery(blur);
                loadedBlurLevel = blur;
            } else if (blur == 0 && cachedBlurredBmp != null) {
                cachedBlurredBmp.recycle();
                cachedBlurredBmp = null;
                loadedBlurLevel = 0;
            }
        }
    }

    private void loadGalleryBitmap() {
        try {
            File f = new File(appCtx.getFilesDir(), GALLERY_FILE);
            if (!f.exists()) return;

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return;

            int maxDim = profile.getMaxWallpaperDim(prefs.getPerfMode());
            int sample = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (longest / (sample * 2) >= maxDim) {
                sample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = profile.isLiteMode(prefs.getPerfMode())
                    ? Bitmap.Config.RGB_565 : Bitmap.Config.ARGB_8888;
            opts.inDither = true;

            Bitmap decoded = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            if (decoded == null) return;

            // Correct EXIF rotation so camera photos are always upright
            int rot = readExifRotation(f.getAbsolutePath());
            if (rot != 0) {
                Matrix m = new Matrix();
                m.postRotate(rot);
                Bitmap rotated = Bitmap.createBitmap(decoded, 0, 0,
                        decoded.getWidth(), decoded.getHeight(), m, true);
                if (rotated != decoded) decoded.recycle();
                decoded = rotated;
            }

            if (cachedGalleryBmp != null && !cachedGalleryBmp.isRecycled()) {
                cachedGalleryBmp.recycle();
            }
            cachedGalleryBmp = decoded;
        } catch (Throwable ignored) {
            // Safe OOM/decode fallback
        }
    }

    private int readExifRotation(String path) {
        try {
            ExifInterface ei = new ExifInterface(path);
            int o = ei.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (o) {
                case ExifInterface.ORIENTATION_ROTATE_90:  return 90;
                case ExifInterface.ORIENTATION_ROTATE_180: return 180;
                case ExifInterface.ORIENTATION_ROTATE_270: return 270;
                default: return 0;
            }
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** Fast, crash-free box blur via downscale/upscale pyramid — zero GPU RenderEffect risk! */
    private void rebuildBlurredGallery(int blurPct) {
        try {
            if (cachedGalleryBmp == null || cachedGalleryBmp.isRecycled()) return;
            float factor = 0.25f - (blurPct / 100f) * 0.21f; // 0.25 .. 0.04
            int sw = Math.max(16, Math.round(cachedGalleryBmp.getWidth() * factor));
            int sh = Math.max(16, Math.round(cachedGalleryBmp.getHeight() * factor));
            Bitmap tiny = Bitmap.createScaledBitmap(cachedGalleryBmp, sw, sh, true);
            Bitmap smooth = Bitmap.createScaledBitmap(tiny, sw * 2, sh * 2, true);
            tiny.recycle();
            if (cachedBlurredBmp != null && !cachedBlurredBmp.isRecycled()) {
                cachedBlurredBmp.recycle();
            }
            cachedBlurredBmp = smooth;
        } catch (Throwable ignored) {}
    }

    public void releaseBitmaps() {
        try {
            if (cachedBlurredBmp != null) { cachedBlurredBmp.recycle(); cachedBlurredBmp = null; }
            if (cachedGalleryBmp != null) { cachedGalleryBmp.recycle(); cachedGalleryBmp = null; }
            loadedGalleryVer = -1L;
            loadedBlurLevel = -1;
        } catch (Throwable ignored) {}
    }

    /**
     * Draws the full 3D depth wallpaper + dynamic liquid effects.
     *
     * @param tiltX   normalized device/touch tilt -1..+1
     * @param tiltY   normalized device/touch tilt -1..+1
     * @param pagePos continuous horizontal page position (0..N-1)
     * @param pageCnt total number of pages
     * @param timeSec monotonic animation time in seconds
     */
    public void draw(Canvas canvas, int w, int h,
                     float tiltX, float tiltY,
                     float pagePos, int pageCnt, double timeSec) {
        if (w <= 0 || h <= 0) return;

        int preset = prefs.getWallpaperPreset();
        float depth = prefs.getDepthStrength() / 100f;
        float swipeShift = 0f;
        if (prefs.isSwipeParallax() && pageCnt > 1) {
            float norm = pagePos / Math.max(1f, pageCnt - 1f); // 0..1
            swipeShift = (norm - 0.5f) * 2f; // -1..+1
        }

        // Extra zoom margin for smooth 3D parallax pan without showing black borders
        float overscan = 0.08f * depth + (prefs.isSwipeParallax() ? 0.04f : 0f);
        float maxPanX = w * overscan * 0.85f;
        float maxPanY = h * overscan * 0.72f;
        float panX = clamp(-tiltX * maxPanX - swipeShift * w * 0.032f, -maxPanX * 1.3f, maxPanX * 1.3f);
        float panY = clamp(-tiltY * maxPanY, -maxPanY * 1.2f, maxPanY * 1.2f);

        // 1. Base Wallpaper (Gallery Photo OR Curated Preset)
        boolean drewBitmap = false;
        if (preset == Prefs.WP_GALLERY) {
            reloadIfNeeded();
            Bitmap bmp = (prefs.getWallpaperBlur() > 0 && cachedBlurredBmp != null && !cachedBlurredBmp.isRecycled())
                    ? cachedBlurredBmp : cachedGalleryBmp;
            if (bmp != null && !bmp.isRecycled()) {
                drawCenterCropWithParallax(canvas, bmp, w, h, overscan + 0.02f, panX, panY);
                drewBitmap = true;
            }
        }

        if (!drewBitmap && !prefs.isUseSystemWallpaper()) {
            drawPresetBase(canvas, w, h, preset == Prefs.WP_GALLERY ? Prefs.WP_MARBLE_LIGHT : preset,
                    panX, panY, timeSec);
        }

        // 2. Dynamic Live 3D Effects layer (always gives awesome 3D liquid depth even over gallery photos!)
        int fxStyle = prefs.getDynamicFxStyle();
        float fxInt = prefs.getDynamicFxIntensity() / 100f;
        if (fxStyle != Prefs.FX_NONE && fxInt > 0.02f) {
            double t = timeSec * (0.4f + prefs.getDynamicFxSpeed() / 65f);
            boolean lightBg = isLightBg(preset);
            int[] fxColors = getEffectColors(preset == Prefs.WP_GALLERY ? Prefs.WP_AURORA_CRYSTAL : preset);
            boolean lite = profile.isLiteMode(prefs.getPerfMode());

            switch (fxStyle) {
                case Prefs.FX_FLOATING_ORBS:
                    drawFloatingOrbs(canvas, w, h, t, fxInt, fxColors, tiltX, tiltY, swipeShift, depth, lite, lightBg);
                    break;
                case Prefs.FX_WATER_CAUSTICS:
                    drawWaterCaustics(canvas, w, h, t, fxInt, fxColors, tiltX, tiltY, depth, lite, lightBg);
                    break;
                case Prefs.FX_AURORA_FLOW:
                    drawAuroraFlow(canvas, w, h, t, fxInt, fxColors, tiltX, tiltY, depth, lightBg);
                    break;
                case Prefs.FX_GLASS_SHIMMER:
                    drawGlassShimmer(canvas, w, h, t, fxInt, tiltX, tiltY, depth, lightBg);
                    break;
                case Prefs.FX_BOKEH_DUST:
                    drawBokehDust(canvas, w, h, t, fxInt, fxColors, tiltX, tiltY, depth, lite, lightBg);
                    break;
            }
        }

        // 3. Subtle 3D specular light sheen reacting to device tilt (gives glass depth feel on ANY photo!)
        if (depth > 0.1f && !prefs.isUseSystemWallpaper()) {
            float sx = w * (0.5f + tiltX * 0.35f);
            float sy = h * (0.28f + tiltY * 0.25f);
            paint.setShader(new RadialGradient(sx, sy, Math.max(w, h) * 0.65f,
                    Color.argb(Math.round(28 * depth), 255, 255, 255),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }

        // 4. Optional dim / contrast overlay for crisp legibility
        int dim = prefs.getWallpaperDim();
        if (dim > 0) {
            paint.setColor(Color.argb(Math.round(dim * 2.55f), 6, 10, 20));
            canvas.drawRect(0, 0, w, h, paint);
        }
    }

    private void drawCenterCropWithParallax(Canvas canvas, Bitmap bmp, int w, int h,
                                            float overscan, float panX, float panY) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        float dw = w * (1f + overscan * 2f);
        float dh = h * (1f + overscan * 2f);

        float scale = Math.max(dw / bw, dh / bh);
        float cropW = dw / scale;
        float cropH = dh / scale;
        float left = (bw - cropW) * 0.5f;
        float top = (bh - cropH) * 0.5f;
        srcRect.set(Math.round(left), Math.round(top), Math.round(left + cropW), Math.round(top + cropH));

        float ox = (w - dw) * 0.5f + panX;
        float oy = (h - dh) * 0.5f + panY;
        dstRect.set(ox, oy, ox + dw, oy + dh);
        canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint);
    }

    private void drawPresetBase(Canvas canvas, int w, int h, int preset,
                                float panX, float panY, double timeSec) {
        if (cachedW != w || cachedH != h || cachedPreset != preset || presetBgShader == null) {
            cachedW = w;
            cachedH = h;
            cachedPreset = preset;
            presetBgShader = buildPresetShader(w, h, preset);
        }
        paint.setShader(presetBgShader);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // Soft drifting background marble/liquid blobs for rich organic 3D depth
        int[] cols = getEffectColors(preset);
        float t = (float) timeSec * 0.16f;
        float minDim = Math.min(w, h);
        boolean light = isLightBg(preset);
        int baseAlpha = light ? 48 : 88;

        for (int i = 0; i < 3; i++) {
            float cx = w * (0.25f + 0.5f * ((float) Math.sin(t + i * 2.1f) * 0.5f + 0.5f)) + panX * (0.4f + i * 0.2f);
            float cy = h * (0.2f + 0.6f * ((float) Math.cos(t * 0.8f + i * 1.7f) * 0.5f + 0.5f)) + panY * (0.4f + i * 0.2f);
            float r = minDim * (0.62f + 0.18f * i);
            paint.setShader(new RadialGradient(cx, cy, r,
                    withAlpha(cols[i % cols.length], baseAlpha),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);
        }
        paint.setShader(null);
    }

    private Shader buildPresetShader(int w, int h, int preset) {
        switch (preset) {
            case Prefs.WP_AURORA_CRYSTAL:
                return new LinearGradient(0, 0, w, h,
                        new int[]{ 0xFF0A1633, 0xFF142E63, 0xFF1F4E8C, 0xFF0D1E42 },
                        new float[]{ 0f, 0.35f, 0.72f, 1f }, Shader.TileMode.CLAMP);
            case Prefs.WP_OCEAN_CAUSTIC:
                return new LinearGradient(0, 0, w * 0.6f, h,
                        new int[]{ 0xFF06324B, 0xFF0A5E82, 0xFF128BB0, 0xFF073A54 },
                        new float[]{ 0f, 0.4f, 0.75f, 1f }, Shader.TileMode.CLAMP);
            case Prefs.WP_ROSE_QUARTZ:
                return new LinearGradient(0, 0, w, h,
                        new int[]{ 0xFFFFF2F7, 0xFFFFE3EE, 0xFFF2E6FF, 0xFFFFF5FA },
                        new float[]{ 0f, 0.38f, 0.75f, 1f }, Shader.TileMode.CLAMP);
            case Prefs.WP_EMERALD_SILK:
                return new LinearGradient(0, 0, w, h,
                        new int[]{ 0xFF073832, 0xFF0C5F54, 0xFF198C7A, 0xFF0A423A },
                        new float[]{ 0f, 0.42f, 0.78f, 1f }, Shader.TileMode.CLAMP);
            case Prefs.WP_SUNSET_PEARL:
                return new LinearGradient(0, 0, w, h,
                        new int[]{ 0xFFFFF3E8, 0xFFFFDFD0, 0xFFF7DDF5, 0xFFE8EDFF },
                        new float[]{ 0f, 0.35f, 0.7f, 1f }, Shader.TileMode.CLAMP);
            case Prefs.WP_OBSIDIAN_PRISM:
                return new LinearGradient(0, 0, w, h,
                        new int[]{ 0xFF07090F, 0xFF121826, 0xFF18142C, 0xFF0A0D16 },
                        new float[]{ 0f, 0.4f, 0.75f, 1f }, Shader.TileMode.CLAMP);
            case Prefs.WP_MARBLE_LIGHT:
            default:
                // Clean soft pearl-marble light canvas matching attached reference image!
                return new LinearGradient(0, 0, w, h,
                        new int[]{ 0xFFF8F9FC, 0xFFF0F3FA, 0xFFF5F3F9, 0xFFEFF5FA },
                        new float[]{ 0f, 0.38f, 0.72f, 1f }, Shader.TileMode.CLAMP);
        }
    }

    private void drawFloatingOrbs(Canvas canvas, int w, int h, double t, float fxInt,
                                  int[] cols, float tiltX, float tiltY, float swipeShift,
                                  float depth, boolean lite, boolean lightBg) {
        int count = lite ? 10 : orbs.length;
        float minDim = Math.min(w, h);
        for (int i = 0; i < count; i++) {
            FloatingOrb o = orbs[i];
            float x = frac(o.x + (float) Math.sin(t * 0.4 + o.phase) * 0.08f + (float) (t * o.speedX * 0.35));
            float y = frac(o.y + (float) Math.cos(t * 0.33 + o.phase * 1.3) * 0.06f + (float) (t * o.speedY * 0.35));
            float px = x * w + tiltX * minDim * 0.08f * o.depth * depth - swipeShift * w * 0.03f * o.depth;
            float py = y * h + tiltY * minDim * 0.07f * o.depth * depth;
            float r = o.radius * minDim;
            int col = cols[o.colorIdx % cols.length];
            int alpha = Math.round((lightBg ? 52 : 68) * fxInt);

            paint.setShader(new RadialGradient(px, py, r,
                    withAlpha(col, alpha), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, r, paint);

            // Tiny crisp glass bubble rim for small foreground orbs
            if (i >= 6) {
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f);
                paint.setColor(withAlpha(Color.WHITE, Math.round(90 * fxInt)));
                canvas.drawCircle(px, py, r * 0.55f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
        paint.setShader(null);
    }

    private void drawWaterCaustics(Canvas canvas, int w, int h, double t, float fxInt,
                                   int[] cols, float tiltX, float tiltY, float depth,
                                   boolean lite, boolean lightBg) {
        int layers = lite ? 3 : 5;
        float minDim = Math.min(w, h);
        for (int i = 0; i < layers; i++) {
            float phase = (float) (t * (0.45 + i * 0.12) + i * 1.35);
            float cx = w * (0.5f + 0.36f * (float) Math.sin(phase)) + tiltX * minDim * 0.09f * (0.5f + i * 0.15f) * depth;
            float cy = h * (0.18f + 0.68f * ((i + 0.5f) / layers) + 0.08f * (float) Math.cos(phase * 0.8f))
                    + tiltY * minDim * 0.07f * depth;
            float rx = minDim * (0.48f + 0.1f * (float) Math.sin(phase * 0.7f));
            int alpha = Math.round((lightBg ? 46 : 70) * fxInt);
            int c = (i % 2 == 0) ? cols[i % cols.length] : Color.WHITE;
            paint.setShader(new RadialGradient(cx, cy, rx,
                    withAlpha(c, alpha), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.save();
            canvas.scale(1.35f, 0.65f, cx, cy);
            canvas.drawCircle(cx, cy, rx, paint);
            canvas.restore();
        }
        paint.setShader(null);
    }

    private void drawAuroraFlow(Canvas canvas, int w, int h, double t, float fxInt,
                                int[] cols, float tiltX, float tiltY, float depth, boolean lightBg) {
        float minDim = Math.min(w, h);
        for (int i = 0; i < 3; i++) {
            float cx = w * (0.25f + 0.25f * i) + (float) Math.sin(t * 0.4 + i * 1.8) * w * 0.18f + tiltX * 42f * depth;
            float cy = h * (0.22f + 0.28f * i) + (float) Math.cos(t * 0.32 + i * 2.1) * h * 0.12f + tiltY * 32f * depth;
            float r = minDim * 0.75f;
            int alpha = Math.round((lightBg ? 44 : 78) * fxInt);
            paint.setShader(new RadialGradient(cx, cy, r,
                    withAlpha(cols[i % cols.length], alpha), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);
        }
        paint.setShader(null);
    }

    private void drawGlassShimmer(Canvas canvas, int w, int h, double t, float fxInt,
                                  float tiltX, float tiltY, float depth, boolean lightBg) {
        float sweep = (float) ((t * 0.18) % 1.8) - 0.4f;
        float pos = sweep * (w + h) + (tiltX * 180f + tiltY * 90f) * depth;
        int alpha = Math.round((lightBg ? 75 : 52) * fxInt);
        paint.setShader(new LinearGradient(pos - 220f, 0, pos + 220f, h * 0.65f,
                new int[]{ Color.TRANSPARENT, withAlpha(Color.WHITE, alpha), Color.TRANSPARENT },
                new float[]{ 0f, 0.5f, 1f }, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private void drawBokehDust(Canvas canvas, int w, int h, double t, float fxInt,
                               int[] cols, float tiltX, float tiltY, float depth,
                               boolean lite, boolean lightBg) {
        int count = lite ? 10 : orbs.length;
        float minDim = Math.min(w, h);
        for (int i = 0; i < count; i++) {
            FloatingOrb o = orbs[i];
            float y = frac(o.y - (float) (t * 0.025 * (0.4f + o.depth)));
            float x = frac(o.x + (float) Math.sin(t * 0.5 + o.phase) * 0.025f);
            float px = x * w + tiltX * minDim * 0.09f * o.depth * depth;
            float py = y * h + tiltY * minDim * 0.06f * o.depth * depth;
            float pulse = 0.55f + 0.45f * (float) Math.sin(t * 1.4 + o.phase * 2.0);
            float r = (i < 6 ? 0.055f : 0.014f + 0.01f * (i % 3)) * minDim * pulse;
            int c = (i % 2 == 0) ? Color.WHITE : cols[o.colorIdx % cols.length];
            paint.setShader(new RadialGradient(px, py, Math.max(2f, r),
                    withAlpha(c, Math.round((lightBg ? 95 : 135) * fxInt * pulse)),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, Math.max(2f, r), paint);
        }
        paint.setShader(null);
    }

    private int[] getEffectColors(int preset) {
        switch (preset) {
            case Prefs.WP_AURORA_CRYSTAL:
                return new int[]{ 0xFF38BDF8, 0xFFA855F7, 0xFF34D399, 0xFF60A5FA };
            case Prefs.WP_OCEAN_CAUSTIC:
                return new int[]{ 0xFF22D3EE, 0xFF38BDF8, 0xFF2DD4BF, 0xFF93C5FD };
            case Prefs.WP_ROSE_QUARTZ:
                return new int[]{ 0xFFFF8EC4, 0xFFC084FC, 0xFFFFB4A2, 0xFF93C5FD };
            case Prefs.WP_EMERALD_SILK:
                return new int[]{ 0xFF34D399, 0xFF2DD4BF, 0xFFA7F3D0, 0xFF38BDF8 };
            case Prefs.WP_SUNSET_PEARL:
                return new int[]{ 0xFFFF9E6D, 0xFFFF7EB6, 0xFFA78BFA, 0xFF7DD3FC };
            case Prefs.WP_OBSIDIAN_PRISM:
                return new int[]{ 0xFF60A5FA, 0xFFF472B6, 0xFFA78BFA, 0xFF34D399 };
            case Prefs.WP_MARBLE_LIGHT:
            default:
                return new int[]{ 0xFF70B8FF, 0xFFFF8CC6, 0xFF9D7BFF, 0xFF6EE7B7 };
        }
    }

    private boolean isLightBg(int preset) {
        return preset == Prefs.WP_MARBLE_LIGHT
                || preset == Prefs.WP_ROSE_QUARTZ
                || preset == Prefs.WP_SUNSET_PEARL;
    }

    private static float frac(float v) {
        v = v % 1f;
        return v < 0 ? v + 1f : v;
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int withAlpha(int c, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)), Color.red(c), Color.green(c), Color.blue(c));
    }
}
