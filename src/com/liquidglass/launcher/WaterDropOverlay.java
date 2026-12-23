package com.liquidglass.launcher;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Physics-driven Liquid Water Drop & Glass Ripple touch effect overlay.
 *
 * Renders refracting concentric ripples, crisp specular crescent arcs, subtle
 * inner refraction shadows, and splashing micro water droplets anywhere the user
 * touches or drags on the home screen!
 */
public final class WaterDropOverlay {
    private static final int MAX_RIPPLES = 20;
    private static final int MAX_DROPLETS = 48;

    private static final class Ripple {
        float x, y;
        long startMs;
        float durationMs;
        float maxRadius;
        float strength;
        int color;
        int style;
    }

    private static final class Droplet {
        float x, y;
        float vx, vy;
        float radius;
        long startMs;
        float lifeMs;
        int color;
    }

    private final List<Ripple> ripples = new ArrayList<>();
    private final List<Droplet> droplets = new ArrayList<>();
    private final Random rng = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();
    private long lastTrailMs = 0L;

    public boolean hasActive() {
        return !ripples.isEmpty() || !droplets.isEmpty();
    }

    public void spawnTap(float x, float y, Prefs prefs, boolean isLite) {
        if (!prefs.isWaterDropEnabled()) return;
        float intensity = prefs.getWaterDropIntensity() / 100f;
        int style = prefs.getWaterDropStyle();
        int col = pickColor(prefs.getWaterDropColor(), x + y);

        addRipple(x, y, 760f + 240f * intensity, 145f + 165f * intensity, intensity, col, style);

        if (style == Prefs.DROP_WATER_SPLASH || style == Prefs.DROP_BURST_DROPS) {
            int count = (style == Prefs.DROP_BURST_DROPS) ? (isLite ? 8 : 13) : (isLite ? 5 : 8);
            spawnDroplets(x, y, count, intensity, col);
        }
    }

    public void spawnTrail(float x, float y, Prefs prefs, boolean isLite) {
        if (!prefs.isWaterDropEnabled()) return;
        long now = System.currentTimeMillis();
        if (now - lastTrailMs < (isLite ? 75L : 46L)) return;
        lastTrailMs = now;

        float intensity = prefs.getWaterDropIntensity() / 100f;
        int style = prefs.getWaterDropStyle();
        int col = pickColor(prefs.getWaterDropColor(), x * 0.7f + y);
        addRipple(x, y, 480f, 68f + 56f * intensity, intensity * 0.7f, col, style);
        if (style == Prefs.DROP_WATER_SPLASH && !isLite) {
            spawnDroplets(x, y, 2, intensity * 0.7f, col);
        }
    }

    private void addRipple(float x, float y, float durationMs, float maxRadius,
                           float strength, int color, int style) {
        if (ripples.size() >= MAX_RIPPLES) {
            ripples.remove(0);
        }
        Ripple r = new Ripple();
        r.x = x;
        r.y = y;
        r.startMs = System.currentTimeMillis();
        r.durationMs = durationMs;
        r.maxRadius = maxRadius;
        r.strength = strength;
        r.color = color;
        r.style = style;
        ripples.add(r);
    }

    private void spawnDroplets(float x, float y, int count, float intensity, int color) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < count; i++) {
            if (droplets.size() >= MAX_DROPLETS) {
                droplets.remove(0);
            }
            double angle = (Math.PI * 2.0 * i / count) + (rng.nextDouble() - 0.5) * 0.55;
            float speed = (0.14f + rng.nextFloat() * 0.24f) * (0.65f + 0.6f * intensity);
            Droplet d = new Droplet();
            d.x = x;
            d.y = y;
            d.vx = (float) Math.cos(angle) * speed;
            d.vy = (float) Math.sin(angle) * speed - 0.08f;
            d.radius = 3.2f + rng.nextFloat() * 5.8f * intensity;
            d.startMs = now;
            d.lifeMs = 420f + rng.nextFloat() * 340f;
            d.color = color;
            droplets.add(d);
        }
    }

    public void draw(Canvas canvas, long nowMs) {
        if (ripples.isEmpty() && droplets.isEmpty()) return;

        Iterator<Ripple> ri = ripples.iterator();
        while (ri.hasNext()) {
            Ripple r = ri.next();
            float elapsed = nowMs - r.startMs;
            if (elapsed >= r.durationMs) {
                ri.remove();
                continue;
            }
            float t = Math.max(0f, Math.min(1f, elapsed / r.durationMs));
            float ease = 1f - (1f - t) * (1f - t) * (1f - t);
            float rad = 12f + r.maxRadius * ease;
            float fade = (1f - t) * (1f - t * 0.5f) * r.strength;

            if (r.style == Prefs.DROP_LIQUID_WAVE) {
                drawLiquidWave(canvas, r, rad, fade, t);
            } else {
                drawGlassWaterRipple(canvas, r, rad, fade, t);
            }
        }

        // Draw floating splash water micro-droplets with specular dot
        Iterator<Droplet> di = droplets.iterator();
        while (di.hasNext()) {
            Droplet d = di.next();
            float elapsed = nowMs - d.startMs;
            if (elapsed >= d.lifeMs) {
                di.remove();
                continue;
            }
            float t = elapsed / d.lifeMs;
            float px = d.x + d.vx * elapsed * (1f - t * 0.35f);
            float py = d.y + d.vy * elapsed + 0.00048f * elapsed * elapsed;
            float rad = d.radius * (1f - t * 0.55f);
            int alpha = Math.round(220 * (1f - t));

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(px - rad * 0.3f, py - rad * 0.35f, Math.max(1f, rad * 1.25f),
                    Color.argb(alpha, 255, 255, 255),
                    withAlpha(d.color, Math.round(alpha * 0.55f)),
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, Math.max(1f, rad), paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.1f);
            paint.setColor(Color.argb(Math.round(alpha * 0.9f), 255, 255, 255));
            canvas.drawCircle(px, py, Math.max(1f, rad), paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
    }

    private void drawGlassWaterRipple(Canvas canvas, Ripple r, float rad, float fade, float t) {
        // 1. Soft translucent water lens interior flash (early frames only)
        if (t < 0.45f) {
            float lensAlpha = (1f - t / 0.45f) * fade;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(r.x, r.y, rad,
                    new int[]{ Color.TRANSPARENT, withAlpha(r.color, Math.round(52 * lensAlpha)), Color.TRANSPARENT },
                    new float[]{ 0.4f, 0.85f, 1f }, Shader.TileMode.CLAMP));
            canvas.drawCircle(r.x, r.y, rad, paint);
            paint.setShader(null);
        }

        // 2. Outer refraction shadow ring (gives real raised-water 3D thickness!)
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, 5.5f * (1f - t * 0.55f)));
        paint.setColor(Color.argb(Math.round(45 * fade), 10, 30, 60));
        canvas.drawCircle(r.x + 1.5f, r.y + 2f, rad, paint);

        // 3. Main liquid glass ring
        paint.setStrokeWidth(Math.max(1.2f, 4.2f * (1f - t * 0.45f)));
        paint.setColor(withAlpha(r.color, Math.round(165 * fade)));
        canvas.drawCircle(r.x, r.y, rad, paint);

        // 4. Crisp top-left specular crescent highlight (like real sunlight on water!)
        arcRect.set(r.x - rad, r.y - rad, r.x + rad, r.y + rad);
        paint.setStrokeWidth(Math.max(1.2f, 3.2f * (1f - t * 0.4f)));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Color.argb(Math.round(240 * fade), 255, 255, 255));
        canvas.drawArc(arcRect, 200f, 82f, false, paint);

        // 5. Secondary inner trailing ripple ring
        if (rad > 28f) {
            float innerRad = rad * 0.62f;
            paint.setStrokeWidth(Math.max(1f, 2.2f * (1f - t * 0.5f)));
            paint.setColor(Color.argb(Math.round(145 * fade), 255, 255, 255));
            canvas.drawCircle(r.x, r.y, innerRad, paint);
        }

        // 6. Central glossy bubble pop at instant of touch
        if (t < 0.25f) {
            float pop = 1f - t / 0.25f;
            float br = 12f + 16f * (1f - pop);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(r.x - br * 0.3f, r.y - br * 0.3f, br,
                    Color.argb(Math.round(200 * pop * r.strength), 255, 255, 255),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(r.x, r.y, br, paint);
            paint.setShader(null);
        }
    }

    private void drawLiquidWave(Canvas canvas, Ripple r, float rad, float fade, float t) {
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            float scale = 1f - i * 0.24f;
            float rr = rad * scale;
            if (rr < 8f) continue;
            float a = fade * (1f - i * 0.25f);
            paint.setStrokeWidth(Math.max(1f, (6f - i * 1.4f) * (1f - t * 0.4f)));
            paint.setColor(i == 0
                    ? Color.argb(Math.round(210 * a), 255, 255, 255)
                    : withAlpha(r.color, Math.round(150 * a)));
            canvas.drawCircle(r.x, r.y, rr, paint);
        }
    }

    private int pickColor(int mode, float seed) {
        switch (mode) {
            case Prefs.DROP_COLOR_AQUA:   return 0xFF38DDF8;
            case Prefs.DROP_COLOR_PEARL:  return 0xFFFFFFFF;
            case Prefs.DROP_COLOR_PINK:   return 0xFFFF88C6;
            case Prefs.DROP_COLOR_PRISM: {
                float hue = (Math.abs(seed * 0.35f) + (System.currentTimeMillis() / 18f)) % 360f;
                return Color.HSVToColor(new float[]{ hue, 0.55f, 1.0f });
            }
            case Prefs.DROP_COLOR_CRYSTAL:
            default:                      return 0xFFC7EBFF;
        }
    }

    private static int withAlpha(int c, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)), Color.red(c), Color.green(c), Color.blue(c));
    }
}
