package com.liquidglass.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * Hand-crafted dual-layer frosted liquid glass vector icons matching the attached
 * Figma Glass Effect style exactly:
 *   - ZERO outer square card/box background (100% transparent around silhouette)
 *   - Layer 1 (back): vibrant saturated tilted/offset shape behind
 *   - Layer 2 (front): milky frosted translucent glass shape with specular rim & crisp details
 *
 * Returning separate back & front Bitmaps lets GlassHomeView apply REAL 3D depth parallax
 * independently between the two glass layers!
 */
public final class GlassVectorIcons {
    private GlassVectorIcons() {}

    public static final class Palette {
        public final int backDark;
        public final int backLight;
        public final int frontTint;
        public final int accentGlow;

        public Palette(int backDark, int backLight, int frontTint, int accentGlow) {
            this.backDark = backDark;
            this.backLight = backLight;
            this.frontTint = frontTint;
            this.accentGlow = accentGlow;
        }
    }

    public static Palette paletteFor(int category, int customTint) {
        if (customTint != 0) {
            return makePaletteFromColor(customTint);
        }
        switch (category) {
            case AppEntry.CAT_SHOP:
                return new Palette(0xFF0FB55A, 0xFF42E07A, 0xFF9DF2B6, 0xFFE8FFF0);
            case AppEntry.CAT_GALLERY:
                return new Palette(0xFF1D74FF, 0xFF56B0FF, 0xFF9BD0FF, 0xFFEBF6FF);
            case AppEntry.CAT_SETTINGS:
                return new Palette(0xFFEC2F78, 0xFFFF6BA3, 0xFFFFB2D0, 0xFFFFEDF4);
            case AppEntry.CAT_CALENDAR:
                return new Palette(0xFFFF6A1A, 0xFFFFA043, 0xFFFFCAA1, 0xFFFFF2E6);
            case AppEntry.CAT_MESSAGES:
                return new Palette(0xFF8B3DFF, 0xFFB87BFF, 0xFFD9BEFF, 0xFFF5EEFF);
            case AppEntry.CAT_CAMERA:
                return new Palette(0xFFFF5F49, 0xFFFF9380, 0xFFFFC5B8, 0xFFFFF0EC);
            case AppEntry.CAT_PHONE:
                return new Palette(0xFF08B16F, 0xFF3CE09B, 0xFF9AF3CC, 0xFFE9FFF6);
            case AppEntry.CAT_CONTACTS:
                return new Palette(0xFF4557F5, 0xFF7B8BFF, 0xFFBCC4FF, 0xFFEEF0FF);
            case AppEntry.CAT_CLOCK:
                return new Palette(0xFF00A7CE, 0xFF45D2F5, 0xFFA4E9FB, 0xFFECFBFF);
            case AppEntry.CAT_MUSIC:
                return new Palette(0xFFD9238C, 0xFFFF5BB8, 0xFFFFA8DB, 0xFFFFECF7);
            case AppEntry.CAT_VIDEO:
                return new Palette(0xFFE62B45, 0xFFFF6B7E, 0xFFFFB4BE, 0xFFFFECEF);
            case AppEntry.CAT_BROWSER:
                return new Palette(0xFF0E8DF5, 0xFF4CC6FF, 0xFFA8E2FF, 0xFFEDF9FF);
            case AppEntry.CAT_MAIL:
                return new Palette(0xFFEB4638, 0xFFFF7F73, 0xFFFFC2BC, 0xFFFFF0EE);
            case AppEntry.CAT_FILES:
                return new Palette(0xFFF58A07, 0xFFFFB845, 0xFFFFDDA1, 0xFFFFF6E6);
            case AppEntry.CAT_CALC:
                return new Palette(0xFF0EA5A0, 0xFF40D3CE, 0xFF9EEAE7, 0xFFEBFCFB);
            case AppEntry.CAT_MAPS:
                return new Palette(0xFF159E7A, 0xFF4FD8B0, 0xFFA4EED8, 0xFFECFCF7);
            case AppEntry.CAT_NOTES:
                return new Palette(0xFFEF9B0F, 0xFFFFC74F, 0xFFFFE29E, 0xFFFFF9E8);
            case AppEntry.CAT_WEATHER:
                return new Palette(0xFF2890FF, 0xFF70BFFF, 0xFFB8DEFF, 0xFFF0F8FF);
            case AppEntry.CAT_WHATSAPP:
                return new Palette(0xFF10B954, 0xFF4CE386, 0xFF9CF3BC, 0xFFE9FFF2);
            case AppEntry.CAT_PAY:
                return new Palette(0xFF2D5BFF, 0xFF6B93FF, 0xFFB0C6FF, 0xFFEEF3FF);
            case AppEntry.CAT_GAMES:
                return new Palette(0xFF7B3EFF, 0xFFAA7DFF, 0xFFD2B8FF, 0xFFF4EEFF);
            case AppEntry.CAT_RECORDER:
                return new Palette(0xFFDC2A63, 0xFFFF6896, 0xFFFFB1C9, 0xFFFFEEF3);
            case AppEntry.CAT_SECURITY:
                return new Palette(0xFF0099D6, 0xFF41CCF7, 0xFFA2E6FC, 0xFFECFAFF);
            case AppEntry.CAT_DOWNLOAD:
                return new Palette(0xFF247BFF, 0xFF64ACFF, 0xFFB0D5FF, 0xFFEFF6FF);
            case AppEntry.CAT_COMPASS:
                return new Palette(0xFFE03E4D, 0xFFFF7A85, 0xFFFFB8BE, 0xFFFFEEF0);
            default:
                return new Palette(0xFF3E7BFA, 0xFF78A8FF, 0xFFBACFFF, 0xFFF0F5FF);
        }
    }

    public static Palette makePaletteFromColor(int baseColor) {
        float[] hsv = new float[3];
        Color.colorToHSV(baseColor, hsv);
        float sat = Math.max(0.58f, Math.min(0.92f, hsv[1] * 1.25f));
        hsv[1] = sat;
        hsv[2] = Math.max(0.68f, Math.min(0.96f, hsv[2]));
        int backDark = Color.HSVToColor(hsv);

        float[] hsvLight = { hsv[0], Math.max(0.40f, sat * 0.72f), Math.min(1f, hsv[2] + 0.14f) };
        int backLight = Color.HSVToColor(hsvLight);

        float[] hsvFront = { hsv[0], Math.max(0.18f, sat * 0.42f), 0.99f };
        int frontTint = Color.HSVToColor(hsvFront);

        float[] hsvGlow = { hsv[0], 0.08f, 1.0f };
        int accentGlow = Color.HSVToColor(hsvGlow);

        return new Palette(backDark, backLight, frontTint, accentGlow);
    }

    public static boolean hasVector(int category) {
        return category != AppEntry.CAT_GENERIC;
    }

    public static boolean render(int category, int size, int customTint,
                                 float frostRatio, float shineRatio, float tiltDeg,
                                 float depthRatio, Bitmap backOut, Bitmap frontOut) {
        if (!hasVector(category)) return false;

        Palette p = paletteFor(category, customTint);
        Canvas bc = new Canvas(backOut);
        Canvas fc = new Canvas(frontOut);
        bc.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        fc.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);

        // Normalize coordinate space to 100x100 virtual canvas
        float s = size / 100f;
        bc.save();
        bc.scale(s, s);
        fc.save();
        fc.scale(s, s);

        Paint backPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        backPaint.setShader(new LinearGradient(12, 12, 78, 82,
                p.backDark, p.backLight, Shader.TileMode.CLAMP));

        int frontAlpha = Math.round(lerp(135, 222, frostRatio));
        int brightTop = withAlpha(lerpColor(p.frontTint, Color.WHITE, 0.42f), Math.min(242, frontAlpha + 26));
        int midTint = withAlpha(p.frontTint, frontAlpha);
        int softBottom = withAlpha(lerpColor(p.frontTint, p.backLight, 0.25f), Math.max(105, frontAlpha - 25));

        Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        glassPaint.setShader(new LinearGradient(28, 22, 82, 86,
                new int[]{ brightTop, midTint, softBottom },
                new float[]{ 0f, 0.55f, 1f },
                Shader.TileMode.CLAMP));

        Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(1.55f);
        rimPaint.setShader(new LinearGradient(26, 20, 82, 86,
                withAlpha(Color.WHITE, Math.round(230 * shineRatio)),
                withAlpha(p.accentGlow, Math.round(95 * shineRatio)),
                Shader.TileMode.CLAMP));

        Paint detailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        detailPaint.setColor(withAlpha(Color.WHITE, 238));

        Paint detailSoft = new Paint(Paint.ANTI_ALIAS_FLAG);
        detailSoft.setColor(withAlpha(Color.WHITE, 185));

        float off = lerp(5f, 13f, depthRatio); // Offset amount between back & front shapes

        switch (category) {
            case AppEntry.CAT_SHOP:
                drawShop(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, off);
                break;
            case AppEntry.CAT_GALLERY:
                drawGallery(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_SETTINGS:
                drawSettings(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_CALENDAR:
                drawCalendar(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_MESSAGES:
                drawMessages(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, off);
                break;
            case AppEntry.CAT_WHATSAPP:
                drawWhatsApp(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, off);
                break;
            case AppEntry.CAT_CAMERA:
                drawCamera(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_PHONE:
                drawPhone(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_CONTACTS:
                drawContacts(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_CLOCK:
                drawClock(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_MUSIC:
                drawMusic(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_VIDEO:
                drawVideo(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_BROWSER:
                drawBrowser(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_MAIL:
                drawMail(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_FILES:
                drawFiles(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_CALC:
                drawCalc(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_MAPS:
                drawMaps(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_NOTES:
                drawNotes(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_WEATHER:
                drawWeather(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_PAY:
                drawPay(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_GAMES:
                drawGames(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_RECORDER:
                drawRecorder(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_SECURITY:
                drawSecurity(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_DOWNLOAD:
                drawDownload(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            case AppEntry.CAT_COMPASS:
                drawCompass(bc, fc, p, backPaint, glassPaint, rimPaint, detailPaint, tiltDeg, off);
                break;
            default:
                bc.restore();
                fc.restore();
                return false;
        }

        // Add subtle top-left glossy diagonal sheen clipped to front glass silhouette
        if (shineRatio > 0.05f) {
            Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
            sheen.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            sheen.setShader(new RadialGradient(36, 26, 48,
                    withAlpha(Color.WHITE, Math.round(92 * shineRatio)),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            fc.drawRect(0, 0, 100, 100, sheen);
        }

        bc.restore();
        fc.restore();
        return true;
    }

    // -------------------------------------------------------------------------
    // Exact signature icons matching the attached Figma Glass Effect photo!
    // -------------------------------------------------------------------------

    private static void drawShop(Canvas bc, Canvas fc, Palette p,
                                 Paint backPaint, Paint glassPaint, Paint rimPaint,
                                 Paint detailPaint, float off) {
        // Back solid green shopping cart shifted up-left
        bc.save();
        bc.translate(-off * 0.65f, -off * 0.65f);
        Path backCart = buildCartPath(44, 46, 0.88f);
        bc.drawPath(backCart, backPaint);
        bc.restore();

        // Front frosted glass cart with handle bar and two glowing wheels
        fc.save();
        fc.translate(off * 0.4f, off * 0.35f);
        Path frontCart = buildCartPath(52, 54, 0.96f);
        fc.drawPath(frontCart, glassPaint);
        fc.drawPath(frontCart, rimPaint);

        // Cart handle stroke
        Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
        handle.setStyle(Paint.Style.STROKE);
        handle.setStrokeWidth(4.5f);
        handle.setStrokeCap(Paint.Cap.ROUND);
        handle.setShader(new LinearGradient(68, 28, 86, 42,
                withAlpha(Color.WHITE, 235), withAlpha(p.frontTint, 200), Shader.TileMode.CLAMP));
        Path hp = new Path();
        hp.moveTo(74, 42);
        hp.lineTo(79, 32);
        hp.lineTo(88, 32);
        fc.drawPath(hp, handle);

        // Inner pill cutout highlight
        Paint slot = new Paint(Paint.ANTI_ALIAS_FLAG);
        slot.setColor(withAlpha(Color.WHITE, 215));
        fc.drawRoundRect(new RectF(44, 52, 58, 56.5f), 2.5f, 2.5f, slot);

        // Two frosted wheels
        Paint wheel = new Paint(Paint.ANTI_ALIAS_FLAG);
        wheel.setShader(new RadialGradient(36, 79, 7,
                withAlpha(Color.WHITE, 240), withAlpha(p.frontTint, 220), Shader.TileMode.CLAMP));
        fc.drawCircle(37, 79, 5.2f, wheel);
        fc.drawCircle(66, 79, 5.2f, wheel);
        fc.restore();
    }

    private static Path buildCartPath(float cx, float cy, float scale) {
        Path p = new Path();
        float x0 = cx - 26 * scale;
        float y0 = cy - 14 * scale;
        p.moveTo(x0, y0);
        p.lineTo(cx + 26 * scale, y0);
        p.cubicTo(cx + 29 * scale, y0, cx + 30 * scale, y0 + 3 * scale, cx + 28 * scale, y0 + 7 * scale);
        p.lineTo(cx + 21 * scale, cy + 16 * scale);
        p.cubicTo(cx + 19 * scale, cy + 19 * scale, cx + 16 * scale, cy + 20 * scale, cx + 12 * scale, cy + 20 * scale);
        p.lineTo(cx - 14 * scale, cy + 20 * scale);
        p.cubicTo(cx - 19 * scale, cy + 20 * scale, cx - 22 * scale, cy + 17 * scale, cx - 23 * scale, cy + 12 * scale);
        p.lineTo(x0 - 2 * scale, y0 + 4 * scale);
        p.cubicTo(x0 - 3 * scale, y0 + 1 * scale, x0 - 2 * scale, y0, x0, y0);
        p.close();
        return p;
    }

    private static void drawGallery(Canvas bc, Canvas fc, Palette p,
                                    Paint backPaint, Paint glassPaint, Paint rimPaint,
                                    Paint detailPaint, float tiltDeg, float off) {
        // Vibrant blue tilted rounded square back plate
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.35f, 25, 11, -tiltDeg, backPaint);

        // Front frosted glass photo frame
        RectF front = new RectF(32 + off * 0.25f, 32 + off * 0.3f, 84 + off * 0.25f, 80 + off * 0.3f);
        fc.drawRoundRect(front, 13, 13, glassPaint);
        fc.drawRoundRect(front, 13, 13, rimPaint);

        // Soft sky sun dot
        fc.drawCircle(front.left + 16, front.top + 15, 6.2f, detailPaint);

        // Soft curved white glass mountain peaks clipped nicely inside bottom
        fc.save();
        Path clip = new Path();
        clip.addRoundRect(front, 13, 13, Path.Direction.CW);
        fc.clipPath(clip);
        Path mtn = new Path();
        mtn.moveTo(front.left - 2, front.bottom + 2);
        mtn.lineTo(front.left + 4, front.bottom - 14);
        mtn.cubicTo(front.left + 13, front.bottom - 22, front.left + 21, front.bottom - 18, front.left + 27, front.bottom - 11);
        mtn.cubicTo(front.left + 35, front.bottom - 20, front.left + 43, front.bottom - 26, front.right + 2, front.bottom - 12);
        mtn.lineTo(front.right + 2, front.bottom + 2);
        mtn.close();
        Paint mtnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mtnPaint.setShader(new LinearGradient(front.left, front.bottom - 24, front.right, front.bottom,
                withAlpha(Color.WHITE, 238), withAlpha(p.accentGlow, 175), Shader.TileMode.CLAMP));
        fc.drawPath(mtn, mtnPaint);
        fc.restore();
    }

    private static void drawSettings(Canvas bc, Canvas fc, Palette p,
                                     Paint backPaint, Paint glassPaint, Paint rimPaint,
                                     Paint detailPaint, float tiltDeg, float off) {
        // Hot-pink back gear offset up-left
        Path backGear = buildGearPath(41 - off * 0.4f, 44 - off * 0.4f, 22.5f, 16.5f, 6, -tiltDeg * 0.8f);
        bc.drawPath(backGear, backPaint);

        // Frosted pastel-pink front gear
        Path frontGear = buildGearPath(58 + off * 0.25f, 54 + off * 0.25f, 27.5f, 20.5f, 7, 10f);
        fc.drawPath(frontGear, glassPaint);
        fc.drawPath(frontGear, rimPaint);

        // Glowing pearlescent center sphere orb
        float gcx = 58 + off * 0.25f;
        float gcy = 54 + off * 0.25f;
        Paint orb = new Paint(Paint.ANTI_ALIAS_FLAG);
        orb.setShader(new RadialGradient(gcx - 2.5f, gcy - 3f, 11.5f,
                withAlpha(Color.WHITE, 250), withAlpha(p.frontTint, 210), Shader.TileMode.CLAMP));
        fc.drawCircle(gcx, gcy, 9.2f, orb);
        Paint orbRim = new Paint(Paint.ANTI_ALIAS_FLAG);
        orbRim.setStyle(Paint.Style.STROKE);
        orbRim.setStrokeWidth(1.2f);
        orbRim.setColor(withAlpha(Color.WHITE, 220));
        fc.drawCircle(gcx, gcy, 9.2f, orbRim);
    }

    private static Path buildGearPath(float cx, float cy, float rOuter, float rInner, int teeth, float rotDeg) {
        Path p = new Path();
        int steps = teeth * 12;
        double rot = Math.toRadians(rotDeg);
        for (int i = 0; i <= steps; i++) {
            double a = (2 * Math.PI * i) / steps;
            double wave = Math.cos(teeth * a);
            double smooth = Math.tanh(2.4 * wave) / Math.tanh(2.4);
            double r = (rOuter + rInner) * 0.5 + (rOuter - rInner) * 0.5 * smooth;
            float x = cx + (float) (Math.cos(a + rot) * r);
            float y = cy + (float) (Math.sin(a + rot) * r);
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    private static void drawCalendar(Canvas bc, Canvas fc, Palette p,
                                     Paint backPaint, Paint glassPaint, Paint rimPaint,
                                     Paint detailPaint, float tiltDeg, float off) {
        // Vivid orange tilted rounded square back plate
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 24.5f, 11, -tiltDeg, backPaint);

        // Front frosted peach calendar card
        RectF front = new RectF(32 + off * 0.25f, 34 + off * 0.3f, 82 + off * 0.25f, 82 + off * 0.3f);
        fc.drawRoundRect(front, 12.5f, 12.5f, glassPaint);
        fc.drawRoundRect(front, 12.5f, 12.5f, rimPaint);

        // Two frosted glass ring tabs at top
        Paint tab = new Paint(Paint.ANTI_ALIAS_FLAG);
        tab.setColor(withAlpha(Color.WHITE, 232));
        fc.drawRoundRect(new RectF(front.left + 11, front.top - 5.5f, front.left + 17, front.top + 8), 3, 3, tab);
        fc.drawRoundRect(new RectF(front.right - 17, front.top - 5.5f, front.right - 11, front.top + 8), 3, 3, tab);

        // Subtle horizontal divider tint
        Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        bar.setColor(withAlpha(p.backLight, 95));
        fc.drawRoundRect(new RectF(front.left + 7, front.top + 14, front.right - 7, front.top + 18), 2, 2, bar);

        // Clean 3x2 white date dots (exact Figma reference look!)
        float startX = front.left + 13;
        float startY = front.top + 27;
        float dx = 12f;
        float dy = 11f;
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 3; c++) {
                fc.drawCircle(startX + c * dx, startY + r * dy, 2.9f, detailPaint);
            }
        }
    }

    private static void drawMessages(Canvas bc, Canvas fc, Palette p,
                                     Paint backPaint, Paint glassPaint, Paint rimPaint,
                                     Paint detailPaint, float off) {
        // Purple back chat bubble shifted down-right (matching reference!)
        bc.save();
        bc.translate(off * 0.65f, off * 0.6f);
        Path backBubble = buildBubblePath(56, 54, 24, true);
        bc.drawPath(backBubble, backPaint);
        bc.restore();

        // Frosted lavender front chat bubble with 3 glowing dots
        fc.save();
        fc.translate(-off * 0.35f, -off * 0.25f);
        Path frontBubble = buildBubblePath(47, 46, 26.5f, false);
        fc.drawPath(frontBubble, glassPaint);
        fc.drawPath(frontBubble, rimPaint);

        fc.drawCircle(35, 46, 3.6f, detailPaint);
        fc.drawCircle(47, 46, 3.6f, detailPaint);
        fc.drawCircle(59, 46, 3.6f, detailPaint);
        fc.restore();
    }

    private static void drawWhatsApp(Canvas bc, Canvas fc, Palette p,
                                     Paint backPaint, Paint glassPaint, Paint rimPaint,
                                     Paint detailPaint, float off) {
        bc.save();
        bc.translate(off * 0.6f, off * 0.5f);
        bc.drawPath(buildBubblePath(56, 54, 24, true), backPaint);
        bc.restore();

        fc.save();
        fc.translate(-off * 0.3f, -off * 0.25f);
        Path fb = buildBubblePath(47, 46, 26.5f, false);
        fc.drawPath(fb, glassPaint);
        fc.drawPath(fb, rimPaint);
        drawHandsetGlyph(fc, 47, 45, 0.95f, detailPaint);
        fc.restore();
    }

    private static Path buildBubblePath(float cx, float cy, float r, boolean tailRight) {
        Path p = new Path();
        RectF oval = new RectF(cx - r, cy - r * 0.88f, cx + r, cy + r * 0.88f);
        p.addOval(oval, Path.Direction.CW);
        Path tail = new Path();
        if (tailRight) {
            tail.moveTo(cx + r * 0.35f, cy + r * 0.65f);
            tail.quadTo(cx + r * 0.95f, cy + r * 0.95f, cx + r * 0.85f, cy + r * 0.42f);
            tail.lineTo(cx + r * 0.55f, cy + r * 0.25f);
        } else {
            tail.moveTo(cx - r * 0.35f, cy + r * 0.65f);
            tail.quadTo(cx - r * 0.96f, cy + r * 0.98f, cx - r * 0.82f, cy + r * 0.40f);
            tail.lineTo(cx - r * 0.55f, cy + r * 0.25f);
        }
        tail.close();
        p.op(tail, Path.Op.UNION);
        return p;
    }

    private static void drawCamera(Canvas bc, Canvas fc, Palette p,
                                   Paint backPaint, Paint glassPaint, Paint rimPaint,
                                   Paint detailPaint, float tiltDeg, float off) {
        // Vivid coral tilted rounded square back plate
        drawTiltedBackPlate(bc, 40 - off * 0.35f, 44 - off * 0.3f, 22.5f, 10, -tiltDeg * 1.15f, backPaint);

        // Front frosted blush camera body with top bump
        float ox = off * 0.25f;
        float oy = off * 0.3f;
        Path body = new Path();
        RectF main = new RectF(29 + ox, 39 + oy, 83 + ox, 80 + oy);
        body.addRoundRect(main, 12, 12, Path.Direction.CW);
        Path bump = new Path();
        bump.addRoundRect(new RectF(44 + ox, 30 + oy, 68 + ox, 45 + oy), 6.5f, 6.5f, Path.Direction.CW);
        body.op(bump, Path.Op.UNION);

        fc.drawPath(body, glassPaint);
        fc.drawPath(body, rimPaint);

        // Glossy circular lens ring
        float lcx = 56 + ox;
        float lcy = 59 + oy;
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(4.8f);
        ring.setShader(new RadialGradient(lcx - 3, lcy - 3, 14,
                withAlpha(Color.WHITE, 245), withAlpha(p.frontTint, 195), Shader.TileMode.CLAMP));
        fc.drawCircle(lcx, lcy, 10.5f, ring);

        // Flash dot
        fc.drawCircle(73 + ox, 48 + oy, 2.8f, detailPaint);

        // Crisp coral lightning bolt floating above right (signature detail from photo!)
        Path bolt = new Path();
        float bx = 76 + ox;
        float by = 17 + oy;
        bolt.moveTo(bx + 3, by);
        bolt.lineTo(bx - 5, by + 11);
        bolt.lineTo(bx + 0.5f, by + 11);
        bolt.lineTo(bx - 2.5f, by + 21);
        bolt.lineTo(bx + 6, by + 9);
        bolt.lineTo(bx + 0.5f, by + 9);
        bolt.close();
        Paint boltPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boltPaint.setShader(new LinearGradient(bx - 4, by, bx + 4, by + 20,
                p.backLight, p.backDark, Shader.TileMode.CLAMP));
        fc.drawPath(bolt, boltPaint);
    }

    // -------------------------------------------------------------------------
    // Extended cohesive dual-layer glass system & popular app icons
    // -------------------------------------------------------------------------

    private static void drawPhone(Canvas bc, Canvas fc, Palette p,
                                  Paint backPaint, Paint glassPaint, Paint rimPaint,
                                  Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23.5f, 11, -tiltDeg, backPaint);
        RectF front = new RectF(32 + off * 0.25f, 32 + off * 0.3f, 82 + off * 0.25f, 80 + off * 0.3f);
        fc.drawRoundRect(front, 14, 14, glassPaint);
        fc.drawRoundRect(front, 14, 14, rimPaint);
        drawHandsetGlyph(fc, front.centerX(), front.centerY(), 1.1f, detailPaint);
    }

    private static void drawHandsetGlyph(Canvas c, float cx, float cy, float scale, Paint paint) {
        c.save();
        c.translate(cx, cy);
        c.scale(scale, scale);
        c.rotate(-12);
        Path p = new Path();
        p.moveTo(-11, -11);
        p.cubicTo(-13, -6, -9, 3, -2, 8);
        p.cubicTo(4, 13, 10, 12, 12, 8);
        p.lineTo(9, 3);
        p.cubicTo(7, 2, 5, 4, 3, 5);
        p.cubicTo(-1, 3, -4, 0, -5, -4);
        p.cubicTo(-3, -6, -2, -8, -4, -10);
        p.lineTo(-9, -12);
        p.close();
        c.drawPath(p, paint);
        c.restore();
    }

    private static void drawContacts(Canvas bc, Canvas fc, Palette p,
                                     Paint backPaint, Paint glassPaint, Paint rimPaint,
                                     Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23.5f, 11, -tiltDeg, backPaint);
        RectF front = new RectF(32 + off * 0.25f, 32 + off * 0.3f, 82 + off * 0.25f, 80 + off * 0.3f);
        fc.drawRoundRect(front, 14, 14, glassPaint);
        fc.drawRoundRect(front, 14, 14, rimPaint);
        fc.drawCircle(front.centerX(), front.top + 17, 7.5f, detailPaint);
        Path sh = new Path();
        sh.addArc(new RectF(front.centerX() - 14, front.top + 26, front.centerX() + 14, front.top + 52), 180, 180);
        sh.close();
        fc.drawPath(sh, detailPaint);
    }

    private static void drawClock(Canvas bc, Canvas fc, Palette p,
                                  Paint backPaint, Paint glassPaint, Paint rimPaint,
                                  Paint detailPaint, float tiltDeg, float off) {
        bc.drawCircle(42 - off * 0.35f, 45 - off * 0.3f, 24, backPaint);
        float cx = 56 + off * 0.25f;
        float cy = 55 + off * 0.25f;
        fc.drawCircle(cx, cy, 26, glassPaint);
        fc.drawCircle(cx, cy, 26, rimPaint);
        Paint hand = new Paint(Paint.ANTI_ALIAS_FLAG);
        hand.setColor(withAlpha(Color.WHITE, 245));
        hand.setStrokeWidth(4f);
        hand.setStrokeCap(Paint.Cap.ROUND);
        fc.drawLine(cx, cy, cx, cy - 13, hand);
        fc.drawLine(cx, cy, cx + 10, cy + 5, hand);
        fc.drawCircle(cx, cy, 3.2f, detailPaint);
    }

    private static void drawMusic(Canvas bc, Canvas fc, Palette p,
                                  Paint backPaint, Paint glassPaint, Paint rimPaint,
                                  Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23.5f, 12, -tiltDeg, backPaint);
        RectF front = new RectF(32 + off * 0.25f, 32 + off * 0.3f, 82 + off * 0.25f, 80 + off * 0.3f);
        fc.drawRoundRect(front, 14, 14, glassPaint);
        fc.drawRoundRect(front, 14, 14, rimPaint);
        // Music note
        Paint stem = new Paint(Paint.ANTI_ALIAS_FLAG);
        stem.setColor(withAlpha(Color.WHITE, 240));
        stem.setStrokeWidth(4.2f);
        stem.setStrokeCap(Paint.Cap.ROUND);
        fc.drawLine(front.left + 19, front.top + 33, front.left + 19, front.top + 15, stem);
        fc.drawLine(front.left + 35, front.top + 29, front.left + 35, front.top + 11, stem);
        fc.drawLine(front.left + 19, front.top + 15, front.left + 35, front.top + 11, stem);
        fc.drawCircle(front.left + 15, front.top + 34, 5f, detailPaint);
        fc.drawCircle(front.left + 31, front.top + 30, 5f, detailPaint);
    }

    private static void drawVideo(Canvas bc, Canvas fc, Palette p,
                                  Paint backPaint, Paint glassPaint, Paint rimPaint,
                                  Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 46 - off * 0.3f, 23.5f, 11, -tiltDeg, backPaint);
        RectF front = new RectF(30 + off * 0.25f, 35 + off * 0.3f, 84 + off * 0.25f, 77 + off * 0.3f);
        fc.drawRoundRect(front, 13, 13, glassPaint);
        fc.drawRoundRect(front, 13, 13, rimPaint);
        Path play = new Path();
        float cx = front.centerX() + 1.5f;
        float cy = front.centerY();
        play.moveTo(cx - 8, cy - 10);
        play.lineTo(cx + 11, cy);
        play.lineTo(cx - 8, cy + 10);
        play.close();
        fc.drawPath(play, detailPaint);
    }

    private static void drawBrowser(Canvas bc, Canvas fc, Palette p,
                                    Paint backPaint, Paint glassPaint, Paint rimPaint,
                                    Paint detailPaint, float tiltDeg, float off) {
        bc.drawCircle(42 - off * 0.35f, 45 - off * 0.3f, 24, backPaint);
        float cx = 56 + off * 0.25f;
        float cy = 55 + off * 0.25f;
        fc.drawCircle(cx, cy, 26, glassPaint);
        fc.drawCircle(cx, cy, 26, rimPaint);
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setStyle(Paint.Style.STROKE);
        g.setStrokeWidth(2.6f);
        g.setColor(withAlpha(Color.WHITE, 228));
        fc.drawCircle(cx, cy, 13.5f, g);
        fc.drawOval(new RectF(cx - 6.8f, cy - 13.5f, cx + 6.8f, cy + 13.5f), g);
        fc.drawLine(cx - 13.5f, cy, cx + 13.5f, cy, g);
    }

    private static void drawMail(Canvas bc, Canvas fc, Palette p,
                                 Paint backPaint, Paint glassPaint, Paint rimPaint,
                                 Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        RectF front = new RectF(30 + off * 0.25f, 36 + off * 0.3f, 84 + off * 0.25f, 77 + off * 0.3f);
        fc.drawRoundRect(front, 11, 11, glassPaint);
        fc.drawRoundRect(front, 11, 11, rimPaint);
        Paint env = new Paint(Paint.ANTI_ALIAS_FLAG);
        env.setStyle(Paint.Style.STROKE);
        env.setStrokeWidth(3.5f);
        env.setStrokeJoin(Paint.Join.ROUND);
        env.setStrokeCap(Paint.Cap.ROUND);
        env.setColor(withAlpha(Color.WHITE, 235));
        Path flap = new Path();
        flap.moveTo(front.left + 8, front.top + 11);
        flap.lineTo(front.centerX(), front.centerY() + 3);
        flap.lineTo(front.right - 8, front.top + 11);
        fc.drawPath(flap, env);
    }

    private static void drawFiles(Canvas bc, Canvas fc, Palette p,
                                  Paint backPaint, Paint glassPaint, Paint rimPaint,
                                  Paint detailPaint, float tiltDeg, float off) {
        // Back tilted folder
        bc.save();
        bc.translate(-off * 0.5f, -off * 0.5f);
        bc.rotate(-tiltDeg * 0.6f, 45, 48);
        Path bf = new Path();
        bf.addRoundRect(new RectF(21, 30, 68, 68), 9, 9, Path.Direction.CW);
        bc.drawPath(bf, backPaint);
        bc.restore();

        // Front frosted folder with tab
        float ox = off * 0.2f;
        float oy = off * 0.3f;
        Path folder = new Path();
        folder.addRoundRect(new RectF(30 + ox, 39 + oy, 83 + ox, 78 + oy), 10, 10, Path.Direction.CW);
        Path tab = new Path();
        tab.addRoundRect(new RectF(30 + ox, 32 + oy, 54 + ox, 47 + oy), 6, 6, Path.Direction.CW);
        folder.op(tab, Path.Op.UNION);
        fc.drawPath(folder, glassPaint);
        fc.drawPath(folder, rimPaint);
        fc.drawRoundRect(new RectF(42 + ox, 58 + oy, 71 + ox, 62.5f + oy), 2.5f, 2.5f, detailPaint);
    }

    private static void drawCalc(Canvas bc, Canvas fc, Palette p,
                                 Paint backPaint, Paint glassPaint, Paint rimPaint,
                                 Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        RectF front = new RectF(33 + off * 0.25f, 30 + off * 0.3f, 81 + off * 0.25f, 82 + off * 0.3f);
        fc.drawRoundRect(front, 12, 12, glassPaint);
        fc.drawRoundRect(front, 12, 12, rimPaint);
        fc.drawRoundRect(new RectF(front.left + 8, front.top + 8, front.right - 8, front.top + 18), 4, 4, detailPaint);
        float x1 = front.left + 14;
        float x2 = front.right - 14;
        float y1 = front.top + 28;
        float y2 = front.top + 40;
        fc.drawCircle(x1, y1, 3.6f, detailPaint);
        fc.drawCircle(x2, y1, 3.6f, detailPaint);
        fc.drawCircle(x1, y2, 3.6f, detailPaint);
        fc.drawCircle(x2, y2, 3.6f, detailPaint);
    }

    private static void drawMaps(Canvas bc, Canvas fc, Palette p,
                                 Paint backPaint, Paint glassPaint, Paint rimPaint,
                                 Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 46 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        float cx = 57 + off * 0.25f;
        float cy = 50 + off * 0.25f;
        Path pin = new Path();
        pin.addCircle(cx, cy - 4, 19, Path.Direction.CW);
        Path tip = new Path();
        tip.moveTo(cx - 14, cy + 7);
        tip.quadTo(cx, cy + 29, cx, cy + 29);
        tip.quadTo(cx, cy + 29, cx + 14, cy + 7);
        tip.close();
        pin.op(tip, Path.Op.UNION);
        fc.drawPath(pin, glassPaint);
        fc.drawPath(pin, rimPaint);
        fc.drawCircle(cx, cy - 4, 7.2f, detailPaint);
    }

    private static void drawNotes(Canvas bc, Canvas fc, Palette p,
                                  Paint backPaint, Paint glassPaint, Paint rimPaint,
                                  Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        RectF front = new RectF(33 + off * 0.25f, 32 + off * 0.3f, 81 + off * 0.25f, 80 + off * 0.3f);
        fc.drawRoundRect(front, 12, 12, glassPaint);
        fc.drawRoundRect(front, 12, 12, rimPaint);
        fc.drawRoundRect(new RectF(front.left + 10, front.top + 13, front.right - 10, front.top + 17.5f), 2.5f, 2.5f, detailPaint);
        fc.drawRoundRect(new RectF(front.left + 10, front.top + 23, front.right - 10, front.top + 27.5f), 2.5f, 2.5f, detailPaint);
        fc.drawRoundRect(new RectF(front.left + 10, front.top + 33, front.right - 19, front.top + 37.5f), 2.5f, 2.5f, detailPaint);
    }

    private static void drawWeather(Canvas bc, Canvas fc, Palette p,
                                    Paint backPaint, Paint glassPaint, Paint rimPaint,
                                    Paint detailPaint, float tiltDeg, float off) {
        // Warm golden sun behind frosted blue glass cloud
        Paint sun = new Paint(Paint.ANTI_ALIAS_FLAG);
        sun.setShader(new RadialGradient(40, 36, 20, 0xFFFFE56B, 0xFFFF981A, Shader.TileMode.CLAMP));
        bc.drawCircle(44 - off * 0.3f, 41 - off * 0.3f, 18.5f, sun);

        // Frosted cloud silhouette
        float ox = off * 0.25f;
        float oy = off * 0.25f;
        Path cloud = new Path();
        cloud.addRoundRect(new RectF(27 + ox, 52 + oy, 84 + ox, 78 + oy), 13, 13, Path.Direction.CW);
        Path c1 = new Path();
        c1.addCircle(48 + ox, 51 + oy, 15, Path.Direction.CW);
        Path c2 = new Path();
        c2.addCircle(66 + ox, 54 + oy, 12, Path.Direction.CW);
        cloud.op(c1, Path.Op.UNION);
        cloud.op(c2, Path.Op.UNION);
        fc.drawPath(cloud, glassPaint);
        fc.drawPath(cloud, rimPaint);
        fc.drawCircle(48 + ox, 52 + oy, 4.5f, detailPaint);
    }

    private static void drawPay(Canvas bc, Canvas fc, Palette p,
                                Paint backPaint, Paint glassPaint, Paint rimPaint,
                                Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        RectF front = new RectF(30 + off * 0.25f, 36 + off * 0.3f, 84 + off * 0.25f, 76 + off * 0.3f);
        fc.drawRoundRect(front, 12, 12, glassPaint);
        fc.drawRoundRect(front, 12, 12, rimPaint);
        fc.drawRoundRect(new RectF(front.left + 8, front.top + 10, front.right - 8, front.top + 16), 3, 3, detailPaint);
        fc.drawCircle(front.right - 13, front.bottom - 12, 4.6f, detailPaint);
    }

    private static void drawGames(Canvas bc, Canvas fc, Palette p,
                                  Paint backPaint, Paint glassPaint, Paint rimPaint,
                                  Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        RectF front = new RectF(28 + off * 0.25f, 39 + off * 0.3f, 86 + off * 0.25f, 75 + off * 0.3f);
        fc.drawRoundRect(front, 18, 18, glassPaint);
        fc.drawRoundRect(front, 18, 18, rimPaint);
        // D-pad plus
        fc.drawRoundRect(new RectF(front.left + 11, front.centerY() - 2, front.left + 25, front.centerY() + 2), 2, 2, detailPaint);
        fc.drawRoundRect(new RectF(front.left + 16, front.centerY() - 7, front.left + 20, front.centerY() + 7), 2, 2, detailPaint);
        // Buttons
        fc.drawCircle(front.right - 14, front.centerY() - 4.5f, 3.3f, detailPaint);
        fc.drawCircle(front.right - 20, front.centerY() + 4.5f, 3.3f, detailPaint);
    }

    private static void drawRecorder(Canvas bc, Canvas fc, Palette p,
                                     Paint backPaint, Paint glassPaint, Paint rimPaint,
                                     Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        float cx = 56 + off * 0.25f;
        float cy = 51 + off * 0.25f;
        RectF mic = new RectF(cx - 10, cy - 19, cx + 10, cy + 9);
        fc.drawRoundRect(mic, 10, 10, glassPaint);
        fc.drawRoundRect(mic, 10, 10, rimPaint);
        Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(3.8f);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(withAlpha(Color.WHITE, 232));
        fc.drawArc(new RectF(cx - 16, cy - 4, cx + 16, cy + 17), 15, 150, false, arc);
        fc.drawLine(cx, cy + 17, cx, cy + 25, arc);
        fc.drawLine(cx - 8, cy + 25, cx + 8, cy + 25, arc);
    }

    private static void drawSecurity(Canvas bc, Canvas fc, Palette p,
                                     Paint backPaint, Paint glassPaint, Paint rimPaint,
                                     Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        float cx = 56 + off * 0.25f;
        float cy = 55 + off * 0.25f;
        Path shield = new Path();
        shield.moveTo(cx, cy - 26);
        shield.lineTo(cx + 22, cy - 17);
        shield.cubicTo(cx + 22, cy + 6, cx + 12, cy + 20, cx, cy + 27);
        shield.cubicTo(cx - 12, cy + 20, cx - 22, cy + 6, cx - 22, cy - 17);
        shield.close();
        fc.drawPath(shield, glassPaint);
        fc.drawPath(shield, rimPaint);
        Paint ck = new Paint(Paint.ANTI_ALIAS_FLAG);
        ck.setStyle(Paint.Style.STROKE);
        ck.setStrokeWidth(4.5f);
        ck.setStrokeCap(Paint.Cap.ROUND);
        ck.setStrokeJoin(Paint.Join.ROUND);
        ck.setColor(withAlpha(Color.WHITE, 240));
        Path cp = new Path();
        cp.moveTo(cx - 8, cy + 1);
        cp.lineTo(cx - 2, cy + 7);
        cp.lineTo(cx + 9, cy - 6);
        fc.drawPath(cp, ck);
    }

    private static void drawDownload(Canvas bc, Canvas fc, Palette p,
                                     Paint backPaint, Paint glassPaint, Paint rimPaint,
                                     Paint detailPaint, float tiltDeg, float off) {
        drawTiltedBackPlate(bc, 42 - off * 0.35f, 45 - off * 0.3f, 23, 11, -tiltDeg, backPaint);
        RectF front = new RectF(32 + off * 0.25f, 32 + off * 0.3f, 82 + off * 0.25f, 80 + off * 0.3f);
        fc.drawRoundRect(front, 14, 14, glassPaint);
        fc.drawRoundRect(front, 14, 14, rimPaint);
        Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
        arrow.setStyle(Paint.Style.STROKE);
        arrow.setStrokeWidth(4.5f);
        arrow.setStrokeCap(Paint.Cap.ROUND);
        arrow.setStrokeJoin(Paint.Join.ROUND);
        arrow.setColor(withAlpha(Color.WHITE, 242));
        float cx = front.centerX();
        fc.drawLine(cx, front.top + 13, cx, front.bottom - 16, arrow);
        Path head = new Path();
        head.moveTo(cx - 9, front.bottom - 23);
        head.lineTo(cx, front.bottom - 14);
        head.lineTo(cx + 9, front.bottom - 23);
        fc.drawPath(head, arrow);
        fc.drawLine(cx - 12, front.bottom - 10, cx + 12, front.bottom - 10, arrow);
    }

    private static void drawCompass(Canvas bc, Canvas fc, Palette p,
                                    Paint backPaint, Paint glassPaint, Paint rimPaint,
                                    Paint detailPaint, float tiltDeg, float off) {
        bc.drawCircle(42 - off * 0.35f, 45 - off * 0.3f, 24, backPaint);
        float cx = 56 + off * 0.25f;
        float cy = 55 + off * 0.25f;
        fc.drawCircle(cx, cy, 26, glassPaint);
        fc.drawCircle(cx, cy, 26, rimPaint);
        Path n1 = new Path();
        n1.moveTo(cx + 9, cy - 12);
        n1.lineTo(cx - 4, cy - 3);
        n1.lineTo(cx + 4, cy + 4);
        n1.close();
        fc.drawPath(n1, detailPaint);
        Path n2 = new Path();
        n2.moveTo(cx - 9, cy + 12);
        n2.lineTo(cx - 4, cy - 3);
        n2.lineTo(cx + 4, cy + 4);
        n2.close();
        Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
        soft.setColor(withAlpha(Color.WHITE, 140));
        fc.drawPath(n2, soft);
    }

    private static void drawTiltedBackPlate(Canvas c, float cx, float cy, float halfSize,
                                            float corner, float angleDeg, Paint paint) {
        c.save();
        c.rotate(angleDeg, cx, cy);
        RectF r = new RectF(cx - halfSize, cy - halfSize, cx + halfSize, cy + halfSize);
        c.drawRoundRect(r, corner, corner, paint);
        c.restore();
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)),
                Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int lerpColor(int a, int b, float t) {
        return Color.argb(
                Math.round(lerp(Color.alpha(a), Color.alpha(b), t)),
                Math.round(lerp(Color.red(a), Color.red(b), t)),
                Math.round(lerp(Color.green(a), Color.green(b), t)),
                Math.round(lerp(Color.blue(a), Color.blue(b), t))
        );
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
