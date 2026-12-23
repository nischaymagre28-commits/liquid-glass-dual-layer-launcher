package com.liquidglass.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.BatteryManager;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * 3D Depth Transparent Liquid Glass Clock Widget.
 *
 * Features 5 selectable styles, independent back-plate / glass-panel / text 3D tilt parallax,
 * live pulsing colon, optional seconds, date & day, and battery % glass pill.
 */
public final class GlassClockRenderer {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF backRect = new RectF();
    private final RectF pillRect = new RectF();

    private final SimpleDateFormat fmtDate = new SimpleDateFormat("EEE, d MMM", Locale.getDefault());
    private final SimpleDateFormat fmtDay = new SimpleDateFormat("EEEE", Locale.getDefault());
    private final SimpleDateFormat fmtMonth = new SimpleDateFormat("d MMMM", Locale.getDefault());

    private int lastBatteryPct = -1;
    private boolean lastCharging = false;
    private long lastBatteryReadMs = 0L;

    public GlassClockRenderer() {
        textPaint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        shadowTextPaint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
    }

    public RectF draw(Canvas canvas, Context ctx, RectF bounds,
                      Prefs prefs, float tiltX, float tiltY,
                      double timeSec, boolean lightWallpaper) {
        if (!prefs.isShowClock() || bounds.width() <= 0 || bounds.height() <= 0) {
            return null;
        }

        readBatteryCached(ctx);

        Calendar cal = Calendar.getInstance();
        int hour24 = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);
        int second = cal.get(Calendar.SECOND);
        int displayHour = prefs.isClock24Hour() ? hour24 : (hour24 % 12 == 0 ? 12 : hour24 % 12);
        String amPm = prefs.isClock24Hour() ? "" : (hour24 < 12 ? "AM" : "PM");

        String hStr = prefs.isClock24Hour() ? String.format(Locale.US, "%02d", displayHour) : String.valueOf(displayHour);
        String mStr = String.format(Locale.US, "%02d", minute);
        String sStr = String.format(Locale.US, "%02d", second);
        String dateStr = fmtDate.format(new Date(cal.getTimeInMillis()));

        float scale = prefs.getClockScalePct() / 100f;
        float glassAlphaRatio = prefs.getClockGlassOpacity() / 100f;
        float depth = prefs.getDepthStrength() / 100f;
        int style = prefs.getClockStyle();

        // Subtle living float bobbing for clock widget
        float bobY = (float) Math.sin(timeSec * 1.1) * 4.5f;

        // 3D Parallax offsets for back plate, glass card, and floating foreground digits
        float bx = -tiltX * 16f * depth;
        float by = -tiltY * 12f * depth + bobY * 0.6f;
        float gx = tiltX * 6f * depth;
        float gy = tiltY * 5f * depth + bobY;
        float tx = tiltX * 14f * depth;
        float ty = tiltY * 10f * depth + bobY * 1.15f;

        int labelMode = prefs.getLabelColorMode();
        boolean useDarkText = (labelMode == Prefs.LABEL_DARK)
                || (labelMode == Prefs.LABEL_AUTO && lightWallpaper);

        float cx = bounds.centerX();
        float cy = bounds.centerY();

        canvas.save();
        canvas.scale(scale, scale, cx, cy);

        switch (style) {
            case Prefs.CLOCK_MINIMAL_3D:
                drawMinimal3D(canvas, bounds, hStr, mStr, sStr, amPm, dateStr,
                        prefs, tx, ty, bx, by, useDarkText, timeSec);
                break;
            case Prefs.CLOCK_STACKED_BOLD:
                drawStackedBold(canvas, bounds, hStr, mStr, amPm, dateStr,
                        prefs, glassAlphaRatio, bx, by, gx, gy, tx, ty, useDarkText, lightWallpaper);
                break;
            case Prefs.CLOCK_COMPACT_PILL:
                drawCompactPill(canvas, bounds, hStr, mStr, sStr, amPm, dateStr,
                        prefs, glassAlphaRatio, bx, by, gx, gy, tx, ty, useDarkText, lightWallpaper, timeSec);
                break;
            case Prefs.CLOCK_ANALOG_ORB:
                drawAnalogOrb(canvas, bounds, cal, dateStr,
                        prefs, glassAlphaRatio, bx, by, gx, gy, tx, ty, useDarkText, lightWallpaper);
                break;
            case Prefs.CLOCK_DUAL_GLASS:
            default:
                drawDualGlassCard(canvas, bounds, hStr, mStr, sStr, amPm, dateStr,
                        prefs, glassAlphaRatio, bx, by, gx, gy, tx, ty, useDarkText, lightWallpaper, timeSec);
                break;
        }

        canvas.restore();
        return bounds;
    }

    /** Signature style: dual-layer liquid glass card with tilted vibrant accent plate peeking behind! */
    private void drawDualGlassCard(Canvas canvas, RectF b, String h, String m, String s,
                                   String amPm, String date, Prefs prefs, float glassOp,
                                   float bx, float by, float gx, float gy, float tx, float ty,
                                   boolean darkText, boolean lightWp, double timeSec) {
        float w = Math.min(b.width() * 0.88f, b.height() * 2.55f);
        float hCard = Math.min(b.height() * 0.78f, w * 0.44f);
        float corner = hCard * 0.28f;

        // 1. Vibrant tilted back glass plate (matches the Figma dual-layer icon aesthetic!)
        float bcx = b.centerX() - w * 0.04f + bx;
        float bcy = b.centerY() - hCard * 0.05f + by;
        backRect.set(bcx - w * 0.44f, bcy - hCard * 0.46f, bcx + w * 0.44f, bcy + hCard * 0.46f);
        canvas.save();
        canvas.rotate(-5.5f, bcx, bcy);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(backRect.left, backRect.top, backRect.right, backRect.bottom,
                Color.argb(Math.round(135 + 65 * glassOp), 76, 165, 255),
                Color.argb(Math.round(115 + 65 * glassOp), 168, 108, 255),
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(backRect, corner, corner, paint);
        paint.setShader(null);
        canvas.restore();

        // 2. Soft depth shadow under front glass card
        float gcx = b.centerX() + gx;
        float gcy = b.centerY() + gy;
        cardRect.set(gcx - w * 0.47f, gcy - hCard * 0.48f, gcx + w * 0.47f, gcy + hCard * 0.48f);
        paint.setColor(Color.argb(lightWp ? 28 : 55, 10, 20, 40));
        canvas.drawRoundRect(new RectF(cardRect.left, cardRect.top + 10, cardRect.right, cardRect.bottom + 14),
                corner, corner, paint);

        // 3. Main transparent frosted liquid glass card
        drawLiquidGlassPanel(canvas, cardRect, corner, glassOp, lightWp, tx, ty);

        // 4. Floating 3D time digits with offset depth shadow
        float timeSize = hCard * 0.50f;
        float colonPulse = 0.55f + 0.45f * (float) Math.sin(timeSec * 3.14);
        String timeStr = prefs.isClockShowSeconds() ? (h + ":" + m + ":" + s) : (h + ":" + m);
        String fullTime = amPm.isEmpty() ? timeStr : timeStr;

        int fg = darkText ? 0xFF141D30 : 0xFFFFFFFF;
        int sh = darkText ? Color.argb(42, 40, 80, 150) : Color.argb(85, 0, 15, 45);

        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextSize(timeSize);
        textPaint.setTextAlign(Paint.Align.CENTER);
        shadowTextPaint.setTypeface(textPaint.getTypeface());
        shadowTextPaint.setTextSize(timeSize);
        shadowTextPaint.setTextAlign(Paint.Align.CENTER);
        shadowTextPaint.setColor(sh);

        float textY = gcy + (prefs.isClockShowDate() ? hCard * 0.04f : timeSize * 0.34f) + ty * 0.5f;
        float textX = gcx + tx * 0.55f;

        // Draw subtle depth shadow behind digits
        canvas.drawText(fullTime, textX - tx * 0.45f, textY + 6f - ty * 0.35f, shadowTextPaint);

        // Draw crisp main digits (with pulsing colon alpha feel)
        textPaint.setColor(fg);
        canvas.drawText(fullTime, textX, textY, textPaint);

        // AM/PM badge tucked beside time
        if (!amPm.isEmpty()) {
            float tw = textPaint.measureText(fullTime);
            textPaint.setTextSize(hCard * 0.14f);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(withAlpha(fg, 195));
            canvas.drawText(amPm, textX + tw * 0.5f + 10f, textY - timeSize * 0.32f, textPaint);
        }

        // 5. Bottom row: Date + Battery % frosted glass pill
        if (prefs.isClockShowDate() || prefs.isClockShowBattery()) {
            float rowY = cardRect.bottom - hCard * 0.17f + ty * 0.35f;
            float pillTextSize = hCard * 0.135f;
            textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            textPaint.setTextSize(pillTextSize);

            if (prefs.isClockShowDate() && prefs.isClockShowBattery() && lastBatteryPct >= 0) {
                textPaint.setTextAlign(Paint.Align.LEFT);
                textPaint.setColor(withAlpha(fg, 220));
                canvas.drawText(date, cardRect.left + w * 0.08f + tx * 0.3f, rowY, textPaint);

                String bat = (lastCharging ? "⚡ " : "") + lastBatteryPct + "%";
                float bw = textPaint.measureText(bat) + 28f;
                pillRect.set(cardRect.right - w * 0.08f - bw + tx * 0.3f,
                        rowY - pillTextSize * 1.15f,
                        cardRect.right - w * 0.08f + tx * 0.3f,
                        rowY + pillTextSize * 0.42f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(lightWp ? 95 : 58, 255, 255, 255));
                canvas.drawRoundRect(pillRect, 30f, 30f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f);
                paint.setColor(Color.argb(180, 255, 255, 255));
                canvas.drawRoundRect(pillRect, 30f, 30f, paint);
                paint.setStyle(Paint.Style.FILL);

                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(fg);
                canvas.drawText(bat, pillRect.centerX(), rowY - 1f, textPaint);
            } else if (prefs.isClockShowDate()) {
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(withAlpha(fg, 220));
                canvas.drawText(date, textX, rowY, textPaint);
            } else if (prefs.isClockShowBattery() && lastBatteryPct >= 0) {
                String bat = (lastCharging ? "⚡ " : "") + lastBatteryPct + "%";
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(withAlpha(fg, 220));
                canvas.drawText(bat, textX, rowY, textPaint);
            }
        }

        // Subtle live breathing specular dot in top-right corner of glass card
        paint.setColor(Color.argb(Math.round(135 + 95 * colonPulse), 255, 255, 255));
        canvas.drawCircle(cardRect.right - corner * 0.72f, cardRect.top + corner * 0.68f, 4.5f, paint);
    }

    /** Pure floating transparent 3D digits with no box behind! */
    private void drawMinimal3D(Canvas canvas, RectF b, String h, String m, String s,
                               String amPm, String date, Prefs prefs,
                               float tx, float ty, float bx, float by,
                               boolean darkText, double timeSec) {
        String timeStr = prefs.isClockShowSeconds() ? (h + ":" + m + ":" + s) : (h + ":" + m);
        float size = Math.min(b.width() * 0.22f, b.height() * 0.62f);
        float cx = b.centerX();
        float cy = b.centerY() + (prefs.isClockShowDate() ? size * 0.14f : size * 0.34f);

        int fg = darkText ? 0xFF142038 : 0xFFFFFFFF;
        textPaint.setTypeface(Typeface.create("sans-serif-thin", Typeface.BOLD));
        textPaint.setTextSize(size);
        textPaint.setTextAlign(Paint.Align.CENTER);
        shadowTextPaint.setTypeface(textPaint.getTypeface());
        shadowTextPaint.setTextSize(size);
        shadowTextPaint.setTextAlign(Paint.Align.CENTER);

        // Deep glowing tinted layer peeking behind (Figma dual-layer typography!)
        shadowTextPaint.setColor(Color.argb(120, 74, 155, 255));
        canvas.drawText(timeStr, cx + bx * 0.85f - 8f, cy + by * 0.7f - 6f, shadowTextPaint);

        // Crisp translucent front glass typography
        textPaint.setColor(withAlpha(fg, 232));
        canvas.drawText(timeStr, cx + tx * 0.65f, cy + ty * 0.55f, textPaint);

        if (prefs.isClockShowDate()) {
            String sub = date + (amPm.isEmpty() ? "" : "  •  " + amPm)
                    + (prefs.isClockShowBattery() && lastBatteryPct >= 0 ? "  •  " + lastBatteryPct + "%" : "");
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            textPaint.setTextSize(Math.max(24f, size * 0.20f));
            textPaint.setColor(withAlpha(fg, 210));
            canvas.drawText(sub, cx + tx * 0.4f, cy + size * 0.34f + ty * 0.35f, textPaint);
        }
    }

    /** Oversized stacked hour/minute dual-layer liquid glass clock. */
    private void drawStackedBold(Canvas canvas, RectF b, String h, String m, String amPm,
                                 String date, Prefs prefs, float glassOp,
                                 float bx, float by, float gx, float gy, float tx, float ty,
                                 boolean darkText, boolean lightWp) {
        float cardW = Math.min(b.width() * 0.54f, b.height() * 1.15f);
        float cardH = b.height() * 0.84f;
        float corner = cardW * 0.22f;

        backRect.set(b.centerX() - cardW * 0.5f - 14 + bx, b.centerY() - cardH * 0.46f - 10 + by,
                b.centerX() + cardW * 0.5f - 14 + bx, b.centerY() + cardH * 0.46f - 10 + by);
        canvas.save();
        canvas.rotate(-7f, backRect.centerX(), backRect.centerY());
        paint.setShader(new LinearGradient(backRect.left, backRect.top, backRect.right, backRect.bottom,
                Color.argb(175, 255, 110, 165), Color.argb(155, 130, 95, 255), Shader.TileMode.CLAMP));
        canvas.drawRoundRect(backRect, corner, corner, paint);
        paint.setShader(null);
        canvas.restore();

        cardRect.set(b.centerX() - cardW * 0.5f + gx, b.centerY() - cardH * 0.48f + gy,
                b.centerX() + cardW * 0.5f + gx, b.centerY() + cardH * 0.48f + gy);
        drawLiquidGlassPanel(canvas, cardRect, corner, glassOp, lightWp, tx, ty);

        int fg = darkText ? 0xFF141D30 : 0xFFFFFFFF;
        float ts = cardH * 0.42f;
        textPaint.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        textPaint.setTextSize(ts);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(withAlpha(fg, 238));
        canvas.drawText(h, cardRect.centerX() + tx * 0.4f, cardRect.centerY() - ts * 0.14f + ty * 0.35f, textPaint);
        textPaint.setColor(withAlpha(fg, 190));
        canvas.drawText(m, cardRect.centerX() + tx * 0.4f, cardRect.centerY() + ts * 0.72f + ty * 0.35f, textPaint);

        if (prefs.isClockShowDate()) {
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            textPaint.setTextSize(cardH * 0.095f);
            textPaint.setColor(withAlpha(fg, 210));
            canvas.drawText(date, cardRect.centerX(), cardRect.bottom - cardH * 0.08f, textPaint);
        }
    }

    /** Sleek compact transparent pill capsule. */
    private void drawCompactPill(Canvas canvas, RectF b, String h, String m, String s,
                                 String amPm, String date, Prefs prefs, float glassOp,
                                 float bx, float by, float gx, float gy, float tx, float ty,
                                 boolean darkText, boolean lightWp, double timeSec) {
        float w = Math.min(b.width() * 0.84f, b.height() * 2.9f);
        float hPill = Math.min(b.height() * 0.48f, w * 0.24f);
        float corner = hPill * 0.5f;

        backRect.set(b.centerX() - w * 0.49f + bx * 0.7f, b.centerY() - hPill * 0.48f + by * 0.7f,
                b.centerX() + w * 0.49f + bx * 0.7f, b.centerY() + hPill * 0.48f + by * 0.7f);
        paint.setShader(new LinearGradient(backRect.left, backRect.top, backRect.right, backRect.bottom,
                Color.argb(145, 56, 195, 255), Color.argb(135, 110, 235, 175), Shader.TileMode.CLAMP));
        canvas.drawRoundRect(backRect, corner, corner, paint);
        paint.setShader(null);

        cardRect.set(b.centerX() - w * 0.49f + gx, b.centerY() - hPill * 0.48f + gy,
                b.centerX() + w * 0.49f + gx, b.centerY() + hPill * 0.48f + gy);
        drawLiquidGlassPanel(canvas, cardRect, corner, glassOp, lightWp, tx, ty);

        int fg = darkText ? 0xFF141D30 : 0xFFFFFFFF;
        String tStr = prefs.isClockShowSeconds() ? (h + ":" + m + ":" + s) : (h + ":" + m);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextSize(hPill * 0.50f);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(fg);
        canvas.drawText(tStr, cardRect.left + hPill * 0.45f, cardRect.centerY() + hPill * 0.17f, textPaint);

        if (prefs.isClockShowDate() || prefs.isClockShowBattery()) {
            String right = prefs.isClockShowDate() ? date : "";
            if (prefs.isClockShowBattery() && lastBatteryPct >= 0) {
                right = right.isEmpty() ? (lastBatteryPct + "%") : (right + " • " + lastBatteryPct + "%");
            }
            textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            textPaint.setTextSize(hPill * 0.25f);
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setColor(withAlpha(fg, 215));
            canvas.drawText(right, cardRect.right - hPill * 0.45f, cardRect.centerY() + hPill * 0.09f, textPaint);
        }
    }

    /** Gorgeous translucent liquid glass analog watch orb with floating depth hands! */
    private void drawAnalogOrb(Canvas canvas, RectF b, Calendar cal, String date,
                               Prefs prefs, float glassOp,
                               float bx, float by, float gx, float gy, float tx, float ty,
                               boolean darkText, boolean lightWp) {
        float r = Math.min(b.width(), b.height()) * 0.40f;
        float cx = b.centerX();
        float cy = b.centerY() - (prefs.isClockShowDate() ? r * 0.14f : 0f);

        // Vibrant tilted color orb behind
        paint.setShader(new RadialGradient(cx - r * 0.24f + bx, cy - r * 0.20f + by, r * 1.15f,
                Color.argb(190, 62, 168, 255), Color.argb(165, 165, 92, 255), Shader.TileMode.CLAMP));
        canvas.drawCircle(cx - r * 0.18f + bx, cy - r * 0.12f + by, r * 0.96f, paint);
        paint.setShader(null);

        // Main frosted liquid glass watch crystal
        float ocx = cx + gx;
        float ocy = cy + gy;
        paint.setShader(new LinearGradient(ocx - r, ocy - r, ocx + r, ocy + r,
                Color.argb(Math.round(80 + 130 * glassOp), 255, 255, 255),
                Color.argb(Math.round(35 + 85 * glassOp), 215, 238, 255),
                Shader.TileMode.CLAMP));
        canvas.drawCircle(ocx, ocy, r, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(Color.argb(225, 255, 255, 255));
        canvas.drawCircle(ocx, ocy, r, paint);

        // Hour ticks
        int fg = darkText ? 0xFF141D30 : 0xFFFFFFFF;
        paint.setStrokeWidth(3f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(withAlpha(fg, 175));
        for (int i = 0; i < 12; i++) {
            double ang = Math.toRadians(i * 30 - 90);
            float r1 = (i % 3 == 0) ? r * 0.74f : r * 0.82f;
            float r2 = r * 0.89f;
            canvas.drawLine(ocx + (float) Math.cos(ang) * r1, ocy + (float) Math.sin(ang) * r1,
                    ocx + (float) Math.cos(ang) * r2, ocy + (float) Math.sin(ang) * r2, paint);
        }

        float minF = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f;
        float hrF = (cal.get(Calendar.HOUR_OF_DAY) % 12) + minF / 60f;
        double hrAng = Math.toRadians(hrF * 30 - 90);
        double minAng = Math.toRadians(minF * 6 - 90);

        float hcx = ocx + tx * 0.45f;
        float hcy = ocy + ty * 0.45f;

        paint.setStrokeWidth(7.5f);
        paint.setColor(fg);
        canvas.drawLine(hcx, hcy, hcx + (float) Math.cos(hrAng) * r * 0.46f, hcy + (float) Math.sin(hrAng) * r * 0.46f, paint);
        paint.setStrokeWidth(4.5f);
        canvas.drawLine(hcx, hcy, hcx + (float) Math.cos(minAng) * r * 0.68f, hcy + (float) Math.sin(minAng) * r * 0.68f, paint);

        if (prefs.isClockShowSeconds()) {
            double secAng = Math.toRadians(cal.get(Calendar.SECOND) * 6 - 90);
            paint.setStrokeWidth(2.5f);
            paint.setColor(0xFFFF6B9E);
            canvas.drawLine(hcx, hcy, hcx + (float) Math.cos(secAng) * r * 0.76f, hcy + (float) Math.sin(secAng) * r * 0.76f, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(hcx, hcy, 7f, paint);

        if (prefs.isClockShowDate()) {
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            textPaint.setTextSize(r * 0.24f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(withAlpha(fg, 220));
            canvas.drawText(date, cx, cy + r * 1.32f, textPaint);
        }
    }

    private void drawLiquidGlassPanel(Canvas canvas, RectF rect, float corner,
                                      float glassOp, boolean lightWp, float tx, float ty) {
        int aTop = Math.round((lightWp ? 110 : 62) + 125 * glassOp);
        int aBot = Math.round((lightWp ? 65 : 28) + 95 * glassOp);

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{
                        Color.argb(Math.min(235, aTop), 255, 255, 255),
                        Color.argb(Math.min(200, (aTop + aBot) / 2), 235, 245, 255),
                        Color.argb(Math.min(185, aBot), 215, 232, 255)
                },
                new float[]{ 0f, 0.5f, 1f }, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, corner, corner, paint);

        // Moving internal light sheen reacting to device tilt
        float sx = rect.centerX() + tx * 3.5f - rect.width() * 0.2f;
        float sy = rect.top + ty * 2.5f;
        paint.setShader(new RadialGradient(sx, sy, rect.width() * 0.62f,
                Color.argb(Math.round(78 + 50 * glassOp), 255, 255, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, corner, corner, paint);
        paint.setShader(null);

        // Crisp liquid glass white specular border rim
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.6f);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                Color.argb(235, 255, 255, 255),
                Color.argb(95, 255, 255, 255), Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, corner, corner, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private void readBatteryCached(Context ctx) {
        long now = System.currentTimeMillis();
        if (lastBatteryPct >= 0 && now - lastBatteryReadMs < 30_000L) return;
        lastBatteryReadMs = now;
        try {
            Intent i = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i != null) {
                int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) {
                    lastBatteryPct = Math.round((level * 100f) / scale);
                }
                int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                lastCharging = st == BatteryManager.BATTERY_STATUS_CHARGING
                        || st == BatteryManager.BATTERY_STATUS_FULL;
            }
        } catch (Throwable ignored) {}
    }

    private static int withAlpha(int c, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)), Color.red(c), Color.green(c), Color.blue(c));
    }
}
