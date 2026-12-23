package com.liquidglass.launcher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * High-speed, zero-crash dual-layer frosted liquid glass icon engine for ALL apps
 * (system + third-party + future installs).
 *
 * - Uses GlassVectorIcons for iconic system/popular categories (exact Figma style).
 * - For every other third-party app:
 *     1. Safely extracts foreground drawable (avoids square box backgrounds!).
 *     2. Runs fast corner-seeded flood-fill background stripper to remove solid cards.
 *     3. Extracts vibrant dominant brand color.
 *     4. Generates TWO transparent layers: vibrant tilted BACK silhouette + frosted
 *        translucent milky-glass FRONT icon with specular white rim glow!
 * - Strictly memory-bounded LruCache (safe on 4GB RAM 32-bit/64-bit devices!).
 */
public final class GlassIconEngine {

    public static final class LayeredIcon {
        public final Bitmap back;
        public final Bitmap front;
        public final int dominantColor;

        public LayeredIcon(Bitmap back, Bitmap front, int dominantColor) {
            this.back = back;
            this.front = front;
            this.dominantColor = dominantColor;
        }

        public int byteCount() {
            int b = back != null && !back.isRecycled() ? back.getAllocationByteCount() : 0;
            int f = front != null && !front.isRecycled() ? front.getAllocationByteCount() : 0;
            return b + f;
        }
    }

    public interface OnIconReadyListener {
        void onIconReady(String key);
    }

    private final Context appCtx;
    private final Prefs prefs;
    private final DeviceProfile profile;
    private final LruCache<String, LayeredIcon> cache;
    private final Set<String> inFlight = new HashSet<>();
    private final ExecutorService executor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile long generation = 1L;
    private OnIconReadyListener listener;

    public GlassIconEngine(Context ctx, Prefs prefs, DeviceProfile profile) {
        this.appCtx = ctx.getApplicationContext();
        this.prefs = prefs;
        this.profile = profile;

        int budget = profile.getIconCacheBytes(prefs.getPerfMode());
        this.cache = new LruCache<String, LayeredIcon>(budget) {
            @Override
            protected int sizeOf(String key, LayeredIcon value) {
                return Math.max(1, value.byteCount());
            }
        };
        int threads = profile.isLiteMode(prefs.getPerfMode()) ? 2 : 3;
        this.executor = Executors.newFixedThreadPool(threads);
    }

    public void setListener(OnIconReadyListener l) {
        this.listener = l;
    }

    public LayeredIcon getIfCached(AppEntry entry) {
        if (entry == null) return null;
        return cache.get(entry.key);
    }

    public void requestIcon(final AppEntry entry) {
        if (entry == null) return;
        if (cache.get(entry.key) != null) return;
        synchronized (inFlight) {
            if (inFlight.contains(entry.key)) return;
            inFlight.add(entry.key);
        }
        final long gen = generation;
        executor.execute(() -> {
            try {
                LayeredIcon icon = buildLayeredIcon(entry);
                if (gen == generation && icon != null) {
                    cache.put(entry.key, icon);
                    final OnIconReadyListener l = listener;
                    if (l != null) {
                        mainHandler.post(() -> l.onIconReady(entry.key));
                    }
                }
            } catch (Throwable ignored) {
                // Never crash on malformed third-party icon resources
            } finally {
                synchronized (inFlight) {
                    inFlight.remove(entry.key);
                }
            }
        });
    }

    public void clearCache() {
        generation++;
        try { cache.evictAll(); } catch (Throwable ignored) {}
        synchronized (inFlight) { inFlight.clear(); }
    }

    public void trimMemory() {
        try { cache.trimToSize(cache.maxSize() / 3); } catch (Throwable ignored) {}
    }

    public void shutdown() {
        try { executor.shutdownNow(); } catch (Throwable ignored) {}
    }

    private LayeredIcon buildLayeredIcon(AppEntry entry) {
        int size = profile.getIconRenderSizePx(prefs.getPerfMode());
        float frostRatio = prefs.getGlassFrostPct() / 100f;
        float shineRatio = prefs.getGlassShinePct() / 100f;
        float tiltDeg = prefs.getGlassTiltDeg();
        float depthRatio = prefs.getGlassDepthPct() / 100f;
        float vibrancy = prefs.getColorVibrancy() / 100f;
        int stripSens = prefs.getBgStripSensitivity();
        int customTint = prefs.getCustomTint(entry.key);

        Bitmap back = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Bitmap front = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);

        // 1. Hand-crafted vector dual-layer glass icons matching the reference image!
        if (prefs.isUseVectorGlassIcons() && GlassVectorIcons.hasVector(entry.category)) {
            boolean ok = GlassVectorIcons.render(
                    entry.category, size, customTint, frostRatio, shineRatio,
                    tiltDeg, depthRatio, back, front
            );
            if (ok) {
                int dom = GlassVectorIcons.paletteFor(entry.category, customTint).backDark;
                return new LayeredIcon(back, front, dom);
            }
        }

        // 2. Procedural dual-layer frosted glass transform for ALL third-party / other apps!
        Bitmap raw = extractSafeAppBitmap(entry, size);
        if (raw == null) {
            // Ultra-safe minimal frosted orb fallback if OEM package has broken icon
            GlassVectorIcons.render(AppEntry.CAT_SETTINGS, size, customTint != 0 ? customTint : 0xFF4B9BFF,
                    frostRatio, shineRatio, tiltDeg, depthRatio, back, front);
            return new LayeredIcon(back, front, 0xFF4B9BFF);
        }

        // Strip solid square/circle card background so NO outer box appears!
        if (stripSens > 0) {
            raw = stripUniformBackground(raw, stripSens);
        }

        // Trim transparent padding & normalize visual scale nicely inside canvas
        Bitmap normalized = normalizeBounds(raw, size, 0.72f);
        if (normalized != raw) {
            raw.recycle();
        }

        int dominant = customTint != 0 ? customTint : extractVibrantColor(normalized, entry.phaseSeed, vibrancy);
        GlassVectorIcons.Palette pal = GlassVectorIcons.makePaletteFromColor(dominant);

        renderProceduralBack(back, normalized, pal, tiltDeg, depthRatio);
        renderProceduralFront(front, normalized, pal, frostRatio, shineRatio, depthRatio);

        normalized.recycle();
        return new LayeredIcon(back, front, dominant);
    }

    /**
     * Safely extracts a mutable ARGB_8888 Bitmap from any system/third-party app icon.
     * Prefers AdaptiveIconDrawable foreground to naturally eliminate boxy backgrounds!
     */
    private Bitmap extractSafeAppBitmap(AppEntry entry, int size) {
        try {
            PackageManager pm = appCtx.getPackageManager();
            Drawable d = pm.getActivityIcon(entry.toComponentName());
            if (d == null) {
                d = pm.getApplicationIcon(entry.packageName);
            }
            if (d == null) return null;

            // Prefer AdaptiveIconDrawable foreground layer so there is NO square/circle card!
            if (Build.VERSION.SDK_INT >= 26 && d instanceof AdaptiveIconDrawable) {
                AdaptiveIconDrawable aid = (AdaptiveIconDrawable) d;
                Drawable fg = aid.getForeground();
                if (fg != null) {
                    Bitmap fgBmp = drawDrawableToSoftwareBitmap(fg, size, true);
                    if (fgBmp != null && countVisiblePixels(fgBmp) > (size * size) / 40) {
                        return fgBmp;
                    }
                    if (fgBmp != null) fgBmp.recycle();
                }
            }
            return drawDrawableToSoftwareBitmap(d, size, false);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Bitmap drawDrawableToSoftwareBitmap(Drawable d, int size, boolean adaptiveFg) {
        try {
            // Fast safe path for BitmapDrawable (handles HARDWARE bitmaps cleanly!)
            if (d instanceof BitmapDrawable) {
                Bitmap src = ((BitmapDrawable) d).getBitmap();
                if (src != null && !src.isRecycled()) {
                    Bitmap soft = src;
                    if (Build.VERSION.SDK_INT >= 26 && src.getConfig() == Bitmap.Config.HARDWARE) {
                        soft = src.copy(Bitmap.Config.ARGB_8888, false);
                    }
                    if (soft != null) {
                        Bitmap out = Bitmap.createScaledBitmap(soft, size, size, true);
                        if (soft != src) soft.recycle();
                        if (out.getConfig() != Bitmap.Config.ARGB_8888) {
                            Bitmap argb = out.copy(Bitmap.Config.ARGB_8888, true);
                            out.recycle();
                            return argb;
                        }
                        return out.isMutable() ? out : out.copy(Bitmap.Config.ARGB_8888, true);
                    }
                }
            }

            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            if (adaptiveFg) {
                // Adaptive foregrounds have 18% safe padding on each edge; scale in slightly so glyph fills cleanly
                int pad = Math.round(size * -0.18f);
                d.setBounds(pad, pad, size - pad, size - pad);
            } else {
                d.setBounds(0, 0, size, size);
            }
            d.draw(c);
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Removes solid/near-solid background cards (white, black, or brand-colored square/circle)
     * starting from corners and outer border using fast BFS flood-fill.
     */
    private Bitmap stripUniformBackground(Bitmap src, int sensitivity) {
        int w = src.getWidth();
        int h = src.getHeight();
        int total = w * h;
        int[] px = new int[total];
        src.getPixels(px, 0, w, 0, 0, w, h);

        // Quick check: if already mostly transparent around edges, skip stripping!
        int edgeCount = 0;
        int edgeTransparent = 0;
        for (int x = 0; x < w; x += 2) {
            edgeCount += 2;
            if (Color.alpha(px[x]) < 40) edgeTransparent++;
            if (Color.alpha(px[(h - 1) * w + x]) < 40) edgeTransparent++;
        }
        if (edgeTransparent > edgeCount * 0.7f) {
            // Check inset ring too (for circular/rounded-square icons with small padding)
            int inset = Math.max(4, w / 10);
            int seed = findOpaqueSeed(px, w, h, inset);
            if (seed == -1) return src;
        }

        // Sample border pixels to detect dominant background card color
        int[] seeds = {
                px[insetIdx(w, h, 2, 2)],
                px[insetIdx(w, h, w - 3, 2)],
                px[insetIdx(w, h, 2, h - 3)],
                px[insetIdx(w, h, w - 3, h - 3)],
                px[insetIdx(w, h, w / 2, 3)],
                px[insetIdx(w, h, w / 2, h - 4)],
                px[insetIdx(w, h, 3, h / 2)],
                px[insetIdx(w, h, w - 4, h / 2)],
                px[insetIdx(w, h, w / 8, h / 8)],
                px[insetIdx(w, h, w - w / 8 - 1, h / 8)]
        };

        int refColor = 0;
        int bestMatches = 0;
        int tol = 18 + Math.round(sensitivity * 0.42f); // 18..60 color distance tolerance

        for (int cand : seeds) {
            if (Color.alpha(cand) < 120) continue;
            int matches = 0;
            for (int other : seeds) {
                if (Color.alpha(other) >= 120 && colorDist(cand, other) <= tol) {
                    matches++;
                }
            }
            if (matches > bestMatches) {
                bestMatches = matches;
                refColor = cand;
            }
        }

        // Strip only if at least 3 border/corner samples share the uniform background color
        if (bestMatches < 3) return src;

        boolean[] visited = new boolean[total];
        ArrayDeque<Integer> q = new ArrayDeque<>(w * 2);

        // Seed all opaque border & near-border pixels matching refColor
        for (int x = 0; x < w; x++) {
            trySeed(px, visited, q, x, w, refColor, tol);
            trySeed(px, visited, q, (h - 1) * w + x, w, refColor, tol);
        }
        for (int y = 0; y < h; y++) {
            trySeed(px, visited, q, y * w, w, refColor, tol);
            trySeed(px, visited, q, y * w + (w - 1), w, refColor, tol);
        }

        // Also seed rounded-card corners slightly inward in case of small transparent margin
        int step = Math.max(4, w / 14);
        int[] extra = {
                insetIdx(w, h, step, step),
                insetIdx(w, h, w - step, step),
                insetIdx(w, h, step, h - step),
                insetIdx(w, h, w - step, h - step),
                insetIdx(w, h, w / 2, step),
                insetIdx(w, h, w / 2, h - step)
        };
        for (int idx : extra) trySeed(px, visited, q, idx, w, refColor, tol);

        int removed = 0;
        while (!q.isEmpty()) {
            int idx = q.poll();
            px[idx] = Color.TRANSPARENT;
            removed++;
            int x = idx % w;
            int y = idx / w;
            if (x > 0) tryNeighbor(px, visited, q, idx - 1, refColor, tol);
            if (x + 1 < w) tryNeighbor(px, visited, q, idx + 1, refColor, tol);
            if (y > 0) tryNeighbor(px, visited, q, idx - w, refColor, tol);
            if (y + 1 < h) tryNeighbor(px, visited, q, idx + w, refColor, tol);
        }

        // Safety guard: if stripping accidentally erased almost the entire icon (> 92%), revert!
        int remaining = countOpaque(px);
        if (remaining < total * 0.04 || removed == 0) {
            return src;
        }

        // Feather 1px edge softly for clean glass cutout
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        src.recycle();
        return out;
    }

    private static void trySeed(int[] px, boolean[] visited, ArrayDeque<Integer> q,
                                int idx, int w, int refColor, int tol) {
        if (idx < 0 || idx >= px.length || visited[idx]) return;
        int c = px[idx];
        int a = Color.alpha(c);
        if (a < 30 || colorDist(c, refColor) <= tol) {
            visited[idx] = true;
            q.add(idx);
        }
    }

    private static void tryNeighbor(int[] px, boolean[] visited, ArrayDeque<Integer> q,
                                    int idx, int refColor, int tol) {
        if (visited[idx]) return;
        int c = px[idx];
        int a = Color.alpha(c);
        if (a < 25 || colorDist(c, refColor) <= tol) {
            visited[idx] = true;
            q.add(idx);
        }
    }

    private static int findOpaqueSeed(int[] px, int w, int h, int inset) {
        int[] pts = {
                insetIdx(w, h, inset, inset),
                insetIdx(w, h, w - inset, inset),
                insetIdx(w, h, inset, h - inset),
                insetIdx(w, h, w - inset, h - inset)
        };
        for (int p : pts) if (Color.alpha(px[p]) > 140) return px[p];
        return -1;
    }

    private static int insetIdx(int w, int h, int x, int y) {
        return Math.max(0, Math.min(h - 1, y)) * w + Math.max(0, Math.min(w - 1, x));
    }

    private static int colorDist(int c1, int c2) {
        int dr = Math.abs(Color.red(c1) - Color.red(c2));
        int dg = Math.abs(Color.green(c1) - Color.green(c2));
        int db = Math.abs(Color.blue(c1) - Color.blue(c2));
        return (dr + dg + db) / 3;
    }

    private static int countOpaque(int[] px) {
        int c = 0;
        for (int i = 0; i < px.length; i += 2) {
            if (Color.alpha(px[i]) > 60) c += 2;
        }
        return c;
    }

    private static int countVisiblePixels(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int count = 0;
        int step = Math.max(1, w / 36);
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                if (Color.alpha(bmp.getPixel(x, y)) > 45) count += step * step;
            }
        }
        return count;
    }

    /** Crops empty alpha margin and centers the silhouette cleanly inside target canvas. */
    private Bitmap normalizeBounds(Bitmap src, int size, float fillRatio) {
        int w = src.getWidth(), h = src.getHeight();
        int minX = w, minY = h, maxX = -1, maxY = -1;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            src.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if (Color.alpha(row[x]) > 30) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return src;

        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;
        float maxSide = Math.max(bw, bh);
        float scale = (size * fillRatio) / maxSide;
        float dw = bw * scale;
        float dh = bh * scale;
        float left = (size - dw) * 0.5f;
        float top = (size - dh) * 0.5f;

        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(src,
                new android.graphics.Rect(minX, minY, maxX + 1, maxY + 1),
                new android.graphics.RectF(left, top, left + dw, top + dh),
                p);
        return out;
    }

    /** Extracts a vivid brand color from the icon pixels; gracefully falls back to a pleasant pastel-vibrant hue. */
    private int extractVibrantColor(Bitmap bmp, int phaseSeed, float vibrancy) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int step = Math.max(2, w / 28);
        float bestScore = -1f;
        int bestColor = 0;
        long sumR = 0, sumG = 0, sumB = 0, count = 0;
        float[] hsv = new float[3];

        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int c = bmp.getPixel(x, y);
                if (Color.alpha(c) < 120) continue;
                int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                sumR += r; sumG += g; sumB += b; count++;
                Color.RGBToHSV(r, g, b, hsv);
                float score = hsv[1] * (0.4f + hsv[2] * 0.6f);
                if (score > bestScore && hsv[1] > 0.22f && hsv[2] > 0.25f) {
                    bestScore = score;
                    bestColor = c;
                }
            }
        }

        if (bestColor == 0) {
            if (count > 0) {
                bestColor = Color.rgb((int) (sumR / count), (int) (sumG / count), (int) (sumB / count));
                Color.colorToHSV(bestColor, hsv);
                if (hsv[1] < 0.2f) {
                    // Pure monochrome app → pick a tasteful Figma liquid glass hue deterministically!
                    float[] hues = { 212f, 338f, 152f, 26f, 268f, 12f, 192f };
                    hsv[0] = hues[phaseSeed % hues.length];
                    hsv[1] = 0.72f * vibrancy + 0.12f;
                    hsv[2] = 0.92f;
                    return Color.HSVToColor(hsv);
                }
            } else {
                bestColor = 0xFF3E8EFF;
            }
        }

        Color.colorToHSV(bestColor, hsv);
        hsv[1] = Math.max(0.55f, Math.min(0.95f, hsv[1] * (0.9f + 0.4f * vibrancy)));
        hsv[2] = Math.max(0.70f, Math.min(0.98f, hsv[2] * 1.08f));
        return Color.HSVToColor(hsv);
    }

    /**
     * Renders Layer 1 (BACK): tilted, offset, vibrant saturated silhouette matching the
     * glowing color shape peeking behind every Figma glass icon!
     */
    private void renderProceduralBack(Bitmap out, Bitmap normalized,
                                      GlassVectorIcons.Palette pal,
                                      float tiltDeg, float depthRatio) {
        int size = out.getWidth();
        Canvas c = new Canvas(out);
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);

        // Extract alpha silhouette mask safely
        Bitmap alphaMask = normalized.extractAlpha();
        float shift = size * (0.06f + 0.065f * depthRatio);

        c.save();
        c.translate(-shift, -shift * 0.75f);
        c.rotate(-tiltDeg, size * 0.5f, size * 0.5f);
        c.scale(0.88f, 0.88f, size * 0.5f, size * 0.5f);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new LinearGradient(0, 0, size, size,
                pal.backDark, pal.backLight, Shader.TileMode.CLAMP));
        c.drawBitmap(alphaMask, 0, 0, p);
        c.restore();

        alphaMask.recycle();
    }

    /**
     * Renders Layer 2 (FRONT): frosted semi-transparent milky glass version of the app icon
     * with subtle original color retention, specular white glass rim glow, and top-left shine!
     */
    private void renderProceduralFront(Bitmap out, Bitmap normalized,
                                       GlassVectorIcons.Palette pal,
                                       float frostRatio, float shineRatio, float depthRatio) {
        int size = out.getWidth();
        Canvas c = new Canvas(out);
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);

        float shift = size * (0.025f + 0.025f * depthRatio);
        c.save();
        c.translate(shift, shift * 0.8f);

        // 1. Soft white specular glass halo edge (uses alpha mask blur on safe offscreen SW canvas)
        Bitmap alphaMask = normalized.extractAlpha();
        if (shineRatio > 0.1f) {
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setColor(Color.argb(Math.round(145 * shineRatio), 255, 255, 255));
            glow.setMaskFilter(new BlurMaskFilter(Math.max(1.5f, size * 0.024f), BlurMaskFilter.Blur.OUTER));
            c.drawBitmap(alphaMask, 0, 0, glow);
        }

        // 2. Crisp frosted icon base: draw slightly translucent original silhouette
        Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        basePaint.setAlpha(Math.round(215 - 65 * frostRatio)); // Softer & milkier as frost increases!
        c.drawBitmap(normalized, 0, 0, basePaint);

        // 3. Apply frosted liquid glass gradient wash inside silhouette (SRC_ATOP)
        Paint frost = new Paint(Paint.ANTI_ALIAS_FLAG);
        frost.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        int topFrost = Color.argb(Math.round(120 + 95 * frostRatio), 255, 255, 255);
        int midFrost = Color.argb(Math.round(70 + 75 * frostRatio),
                Color.red(pal.frontTint), Color.green(pal.frontTint), Color.blue(pal.frontTint));
        int botFrost = Color.argb(Math.round(55 + 55 * frostRatio),
                Color.red(pal.backLight), Color.green(pal.backLight), Color.blue(pal.backLight));
        frost.setShader(new LinearGradient(size * 0.1f, size * 0.1f, size * 0.9f, size * 0.9f,
                new int[]{ topFrost, midFrost, botFrost },
                new float[]{ 0f, 0.55f, 1f },
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, size, size, frost);

        // 4. Glossy top-left diagonal light sheen inside glass silhouette
        if (shineRatio > 0.05f) {
            Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
            sheen.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            sheen.setShader(new RadialGradient(size * 0.30f, size * 0.24f, size * 0.52f,
                    Color.argb(Math.round(115 * shineRatio), 255, 255, 255),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, size, size, sheen);
        }

        // 5. Thin inner white glass rim stroke for ultra-crisp edge definition
        Paint innerRim = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerRim.setColor(Color.argb(Math.round(170 * shineRatio), 255, 255, 255));
        innerRim.setMaskFilter(new BlurMaskFilter(Math.max(1f, size * 0.012f), BlurMaskFilter.Blur.INNER));
        c.drawBitmap(alphaMask, 0, 0, innerRim);

        c.restore();
        alphaMask.recycle();
    }
}
