package com.liquidglass.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Choreographer;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

import java.util.ArrayList;
import java.util.List;

/**
 * Core hardware-safe Home Screen View (NO app drawer — ALL apps live on 3D paginated pages!).
 *
 * Features:
 *   - Real-time 3D Depth Wallpaper + Dynamic Caustic/Orb/Aurora Effects
 *   - Transparent 3D Liquid Glass Clock Widget (5 styles)
 *   - Dual-layer Frosted Glass Icons with INDEPENDENT back/front 3D parallax tilt!
 *   - Zero square/card backgrounds behind icons
 *   - Continuous gentle idle icon animations (Float, Breathe, Swing, Tilt Only, Off)
 *   - Liquid tap bounce + expanding glass ring before app launch
 *   - Water drop ripples & splashing micro-droplets on EVERY touch and drag
 *   - 5 smooth 3D page transitions (Depth Zoom, Glass Cube, Parallax Fade, Floating Card, Slide)
 *   - Smooth 60Hz/120Hz frame pacing tuned automatically for 4GB vs 8GB RAM devices
 */
public final class GlassHomeView extends View implements Choreographer.FrameCallback {

    public interface Callbacks {
        void onAppClick(AppEntry entry, float cx, float cy);
        void onAppLongPress(AppEntry entry, float cx, float cy);
        void onClockClick();
        void onDoubleTapEmpty();
        void onTriggerHaptic();
    }

    private final Prefs prefs;
    private final DeviceProfile profile;
    private final GlassIconEngine iconEngine;
    private final WallpaperEngine wallpaperEngine;
    private final WaterDropOverlay waterDrops = new WaterDropOverlay();
    private final GlassClockRenderer clockRenderer = new GlassClockRenderer();
    private final Callbacks callbacks;

    private List<AppEntry> gridApps = new ArrayList<>();
    private List<AppEntry> dockApps = new ArrayList<>();
    private List<List<AppEntry>> pages = new ArrayList<>();

    // Safe system bar insets (handles notches, punch holes, gesture nav bars on Android 12-18+)
    private int insetTop = 0, insetBottom = 0, insetLeft = 0, insetRight = 0;

    // Smooth pagination & gesture tracking
    private int currentPage = 0;
    private float scrollX = 0f;
    private final OverScroller scroller;
    private VelocityTracker velocityTracker;
    private final int touchSlop;
    private final int minFlingVel;
    private boolean isDragging = false;
    private float downX = 0f, downY = 0f, lastMoveX = 0f;
    private long downTimeMs = 0L;
    private int activePointerId = -1;
    private boolean longPressFired = false;
    private AppEntry pressedEntry = null;
    private final RectF lastClockBounds = new RectF();
    private boolean pressedClock = false;

    // Tap spring launch animation
    private AppEntry launchingEntry = null;
    private long launchAnimStartMs = 0L;

    // 3D tilt state (smoothly interpolated from sensor or touch drag)
    private float targetTiltX = 0f, targetTiltY = 0f;
    private float smoothTiltX = 0f, smoothTiltY = 0f;

    // Double tap detector
    private final GestureDetector gestureDetector;

    // Long press runnable (initialized in constructor after callbacks is assigned)
    private final Runnable longPressRunnable;

    // Frame loop state
    private boolean running = false;
    private long startNano = System.nanoTime();
    private long lastFrameMs = 0L;

    // Reusable paints & rects (zero allocations inside hot onDraw loop!)
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint uiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF iconDst = new RectF();
    private final RectF dockBarRect = new RectF();

    // Hit-test cache rebuilt on draw for zero mismatch between rendered & tapped icon coordinates
    private static final class HitBox {
        final AppEntry entry;
        final RectF rect;
        final float cx, cy;
        HitBox(AppEntry e, float l, float t, float r, float b) {
            this.entry = e;
            this.rect = new RectF(l, t, r, b);
            this.cx = (l + r) * 0.5f;
            this.cy = (t + b) * 0.5f;
        }
    }
    private final List<HitBox> hitBoxes = new ArrayList<>();

    public GlassHomeView(Context ctx, Prefs prefs, DeviceProfile profile,
                         GlassIconEngine iconEngine, WallpaperEngine wallpaperEngine,
                         Callbacks callbacks) {
        super(ctx);
        this.prefs = prefs;
        this.profile = profile;
        this.iconEngine = iconEngine;
        this.wallpaperEngine = wallpaperEngine;
        this.callbacks = callbacks;

        this.longPressRunnable = () -> {
            if (!isDragging && pressedEntry != null && !longPressFired) {
                longPressFired = true;
                this.callbacks.onTriggerHaptic();
                this.callbacks.onAppLongPress(pressedEntry, downX, downY);
            }
        };

        this.scroller = new OverScroller(ctx);
        ViewConfiguration vc = ViewConfiguration.get(ctx);
        this.touchSlop = vc.getScaledTouchSlop();
        this.minFlingVel = vc.getScaledMinimumFlingVelocity();

        setClickable(true);
        setFocusable(true);
        setWillNotDraw(false);

        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        labelPaint.setTextAlign(Paint.Align.CENTER);

        this.gestureDetector = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (prefs.isDoubleTapSettings() && findHit(e.getX(), e.getY()) == null
                        && !lastClockBounds.contains(e.getX(), e.getY())) {
                    callbacks.onTriggerHaptic();
                    callbacks.onDoubleTapEmpty();
                    return true;
                }
                return false;
            }
        });
    }

    public void setSystemInsets(int left, int top, int right, int bottom) {
        if (insetLeft != left || insetTop != top || insetRight != right || insetBottom != bottom) {
            insetLeft = left;
            insetTop = top;
            insetBottom = bottom;
            insetRight = right;
            rebuildPages();
            invalidate();
        }
    }

    public void setApps(List<AppEntry> gridApps, List<AppEntry> dockApps) {
        this.gridApps = gridApps != null ? new ArrayList<>(gridApps) : new ArrayList<>();
        this.dockApps = dockApps != null ? new ArrayList<>(dockApps) : new ArrayList<>();
        rebuildPages();
        // Pre-warm visible Page 1 + Dock icons immediately for instant crisp glass display!
        for (AppEntry e : this.dockApps) iconEngine.requestIcon(e);
        if (!pages.isEmpty()) {
            for (AppEntry e : pages.get(Math.min(currentPage, pages.size() - 1))) {
                iconEngine.requestIcon(e);
            }
        }
        invalidate();
    }

    public void setTiltTarget(float tx, float ty) {
        targetTiltX = clamp(tx, -1f, 1f);
        targetTiltY = clamp(ty, -1f, 1f);
    }

    public void refreshLayout() {
        rebuildPages();
        invalidate();
    }

    public void startLoop() {
        if (!running) {
            running = true;
            startNano = System.nanoTime();
            lastFrameMs = 0L;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    public void stopLoop() {
        running = false;
        removeCallbacks(longPressRunnable);
        Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildPages();
        clampScrollToPage(currentPage);
    }

    private void rebuildPages() {
        pages.clear();
        int cols = prefs.getGridCols();
        int rows = prefs.getGridRows();
        int fullCap = Math.max(4, cols * rows);
        // Reserve top ~2 rows on Page 1 (and optionally all pages) when Clock Widget is enabled
        int clockReserveRows = prefs.isShowClock() ? (rows >= 6 ? 2 : (rows >= 5 ? 2 : 1)) : 0;
        int clockPageCap = Math.max(cols, cols * Math.max(1, rows - clockReserveRows));

        int idx = 0;
        int pageNum = 0;
        while (idx < gridApps.size()) {
            boolean hasClock = prefs.isShowClock() && (pageNum == 0 || prefs.isClockAllPages());
            int cap = hasClock ? clockPageCap : fullCap;
            int end = Math.min(gridApps.size(), idx + cap);
            pages.add(new ArrayList<>(gridApps.subList(idx, end)));
            idx = end;
            pageNum++;
        }
        if (pages.isEmpty()) {
            pages.add(new ArrayList<>());
        }
        if (currentPage >= pages.size()) {
            currentPage = Math.max(0, pages.size() - 1);
            clampScrollToPage(currentPage);
        }
    }

    private void clampScrollToPage(int page) {
        int w = getWidth();
        if (w > 0) {
            scrollX = page * w;
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        try {
            long nowMs = System.currentTimeMillis();
            boolean cap60 = profile.shouldCapTo60Fps(prefs.getPerfMode());
            if (!cap60 || nowMs - lastFrameMs >= 15L) {
                lastFrameMs = nowMs;

                // Smoothly interpolate device/touch tilt for buttery 3D depth parallax
                float lerpK = prefs.isTiltSensorEnabled() ? 0.10f : 0.08f;
                smoothTiltX += (targetTiltX - smoothTiltX) * lerpK;
                smoothTiltY += (targetTiltY - smoothTiltY) * lerpK;

                // Advance page fling/snap scroller
                if (scroller.computeScrollOffset()) {
                    scrollX = scroller.getCurrX();
                }

                // Trigger pending app launch after brief liquid squish animation
                if (launchingEntry != null && nowMs - launchAnimStartMs >= 135L) {
                    AppEntry e = launchingEntry;
                    launchingEntry = null;
                    callbacks.onAppClick(e, getWidth() * 0.5f, getHeight() * 0.5f);
                }

                invalidate();
            }
        } catch (Throwable ignored) {
            // Never kill frame loop on transient view state issue
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        double timeSec = (System.nanoTime() - startNano) / 1_000_000_000.0;
        long nowMs = System.currentTimeMillis();
        float pagePos = clamp(scrollX / w, 0f, Math.max(0f, pages.size() - 1f));
        boolean lightWp = prefs.isLightWallpaper();

        // 1. 3D Depth Dynamic Wallpaper
        try {
            wallpaperEngine.draw(canvas, w, h, smoothTiltX, smoothTiltY, pagePos, pages.size(), timeSec);
        } catch (Throwable ignored) {}

        // Safe inner content area
        float padTop = insetTop + Math.round(14 * profile.density);
        float padBot = insetBottom + Math.round(12 * profile.density);
        float padSide = Math.max(insetLeft, insetRight) + Math.round(16 * profile.density);

        boolean showDock = prefs.isShowDock() && !dockApps.isEmpty();
        float dockH = showDock ? Math.round(86 * profile.density * (0.85f + 0.15f * prefs.getIconSizePct() / 100f)) : 0f;
        float dotsH = pages.size() > 1 ? Math.round(24 * profile.density) : Math.round(8 * profile.density);

        float gridTop = padTop;
        float gridBottom = h - padBot - dockH - dotsH;
        float contentW = w - padSide * 2f;

        hitBoxes.clear();
        lastClockBounds.setEmpty();

        // 2. Render visible pages with 3D Page Transitions
        int leftIdx = Math.max(0, (int) Math.floor(pagePos));
        int rightIdx = Math.min(pages.size() - 1, leftIdx + 1);
        for (int p = leftIdx; p <= rightIdx; p++) {
            float offsetPages = p - pagePos; // -1..+1
            if (Math.abs(offsetPages) > 1.05f) continue;
            drawPage(canvas, p, offsetPages, w, gridTop, gridBottom, padSide, contentW,
                    timeSec, nowMs, lightWp);
        }

        // 3. Liquid Glass Page Indicator Pills
        if (pages.size() > 1) {
            drawPageIndicators(canvas, w * 0.5f, gridBottom + dotsH * 0.5f, pages.size(), pagePos, lightWp);
        }

        // 4. Floating Dock (ZERO box background by default; optional glass bar toggle!)
        if (showDock) {
            drawDock(canvas, w, h - padBot - dockH, dockH, padSide, timeSec, nowMs, lightWp);
        }

        // 5. Water Drop Touch Ripples & Splashing Droplets (always on top!)
        waterDrops.draw(canvas, nowMs);
    }

    private void drawPage(Canvas canvas, int pageIdx, float offsetPages, int w,
                          float gridTop, float gridBottom, float padSide, float contentW,
                          double timeSec, long nowMs, boolean lightWp) {
        int trans = prefs.getPageTransition();
        float absOff = Math.abs(offsetPages);

        canvas.save();
        // Apply 3D Page Transition transform
        float alphaPage = 1f;
        switch (trans) {
            case Prefs.TRANS_DEPTH_ZOOM: {
                float sc = 1f - absOff * 0.14f;
                canvas.translate(offsetPages * w * 0.92f, 0f);
                canvas.scale(sc, sc, w * 0.5f, (gridTop + gridBottom) * 0.5f);
                alphaPage = 1f - absOff * 0.35f;
                break;
            }
            case Prefs.TRANS_GLASS_CUBE: {
                canvas.translate(offsetPages * w, 0f);
                float tilt = -offsetPages * 10f;
                canvas.rotate(tilt, w * 0.5f, gridBottom);
                alphaPage = 1f - absOff * 0.28f;
                break;
            }
            case Prefs.TRANS_PARALLAX_FADE: {
                canvas.translate(offsetPages * w * 0.55f, 0f);
                alphaPage = 1f - absOff * 0.85f;
                break;
            }
            case Prefs.TRANS_FLOATING_CARD: {
                float sc = 1f - absOff * 0.10f;
                canvas.translate(offsetPages * w * 1.02f, absOff * 42f);
                canvas.scale(sc, sc, w * 0.5f, (gridTop + gridBottom) * 0.5f);
                alphaPage = 1f - absOff * 0.2f;
                break;
            }
            case Prefs.TRANS_SLIDE:
            default:
                canvas.translate(offsetPages * w, 0f);
                break;
        }

        boolean hasClock = prefs.isShowClock() && (pageIdx == 0 || prefs.isClockAllPages());
        int cols = prefs.getGridCols();
        int rows = prefs.getGridRows();
        float totalH = gridBottom - gridTop;
        float rowH = totalH / rows;
        float colW = contentW / cols;

        int startRow = 0;
        if (hasClock) {
            int clockRows = (rows >= 5 ? 2 : 1);
            RectF clockBox = new RectF(padSide, gridTop, padSide + contentW, gridTop + rowH * clockRows);
            RectF drawn = clockRenderer.draw(canvas, getContext(), clockBox, prefs,
                    smoothTiltX - offsetPages * 0.45f, smoothTiltY, timeSec, lightWp);
            if (pageIdx == currentPage && drawn != null && absOff < 0.25f) {
                lastClockBounds.set(drawn);
            }
            startRow = clockRows;
        }

        List<AppEntry> items = pages.get(pageIdx);
        boolean interactivePage = (pageIdx == currentPage && absOff < 0.3f);
        for (int i = 0; i < items.size(); i++) {
            AppEntry entry = items.get(i);
            int r = startRow + (i / cols);
            int c = i % cols;
            if (r >= rows) break;

            float cx = padSide + colW * (c + 0.5f);
            float cy = gridTop + rowH * (r + 0.46f);
            drawAnimatedDualLayerIcon(canvas, entry, cx, cy, colW, rowH,
                    true, interactivePage, alphaPage, timeSec, nowMs, lightWp);
        }

        canvas.restore();
    }

    private void drawDock(Canvas canvas, int w, float top, float dockH,
                          float padSide, double timeSec, long nowMs, boolean lightWp) {
        if (prefs.isDockGlassBar()) {
            // Optional frosted glass bar (OFF by default so icons have zero background!)
            dockBarRect.set(padSide, top + 6, w - padSide, top + dockH - 4);
            float rad = dockBarRect.height() * 0.46f;
            uiPaint.setStyle(Paint.Style.FILL);
            uiPaint.setShader(new LinearGradient(dockBarRect.left, dockBarRect.top,
                    dockBarRect.right, dockBarRect.bottom,
                    Color.argb(lightWp ? 120 : 62, 255, 255, 255),
                    Color.argb(lightWp ? 75 : 32, 230, 240, 255), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(dockBarRect, rad, rad, uiPaint);
            uiPaint.setShader(null);
            uiPaint.setStyle(Paint.Style.STROKE);
            uiPaint.setStrokeWidth(2f);
            uiPaint.setColor(Color.argb(170, 255, 255, 255));
            canvas.drawRoundRect(dockBarRect, rad, rad, uiPaint);
            uiPaint.setStyle(Paint.Style.FILL);
        }

        int count = dockApps.size();
        float availW = w - padSide * 2f;
        float slotW = availW / Math.max(1, count);
        for (int i = 0; i < count; i++) {
            AppEntry e = dockApps.get(i);
            float cx = padSide + slotW * (i + 0.5f);
            float cy = top + dockH * 0.48f;
            drawAnimatedDualLayerIcon(canvas, e, cx, cy, slotW, dockH,
                    false, true, 1f, timeSec, nowMs, lightWp);
        }
    }

    /**
     * Renders a single dual-layer frosted liquid glass app icon with:
     *   - Independent 3D parallax offset between BACK vibrant plate and FRONT frosted glass layer!
     *   - Continuous organic breathing / floating / swinging animation!
     *   - Liquid press squish + expanding ring animation!
     *   - ZERO outer square/card background!
     */
    private void drawAnimatedDualLayerIcon(Canvas canvas, AppEntry entry,
                                           float cx, float cy, float cellW, float cellH,
                                           boolean showLabel, boolean addHitBox,
                                           float pageAlpha, double timeSec, long nowMs,
                                           boolean lightWp) {
        float baseSize = Math.min(cellW * 0.78f, cellH * (showLabel ? 0.70f : 0.84f));
        float iconSize = baseSize * (prefs.getIconSizePct() / 104f);

        // Idle animation calculation
        int animStyle = prefs.getIconAnimStyle();
        double speed = 0.8 + (prefs.getIconAnimSpeed() / 60.0);
        float phase = (entry.phaseSeed % 628) / 100f;
        float animY = 0f;
        float animScale = 1f;
        float animRot = 0f;

        switch (animStyle) {
            case Prefs.ANIM_FLOAT:
                animY = (float) Math.sin(timeSec * speed * 1.45 + phase) * (iconSize * 0.042f);
                animRot = (float) Math.cos(timeSec * speed * 0.95 + phase) * 2.2f;
                break;
            case Prefs.ANIM_BREATHE:
                animScale = 1f + (float) Math.sin(timeSec * speed * 1.65 + phase) * 0.055f;
                break;
            case Prefs.ANIM_SWING:
                animRot = (float) Math.sin(timeSec * speed * 1.4 + phase) * 5.2f;
                break;
            case Prefs.ANIM_TILT_ONLY:
            case Prefs.ANIM_OFF:
            default:
                break;
        }

        // Touch press squish / spring feedback
        if (entry == pressedEntry && !isDragging) {
            animScale *= 0.88f;
        } else if (entry == launchingEntry) {
            float lt = Math.min(1f, (nowMs - launchAnimStartMs) / 135f);
            animScale *= (0.88f + 0.34f * lt);
            pageAlpha *= (1f - 0.35f * lt);
        }

        // Depth parallax offsets (back & front layers move in OPPOSITE directions!)
        float depthFactor = prefs.getDepthStrength() / 100f;
        float backShiftX = -smoothTiltX * iconSize * 0.11f * depthFactor;
        float backShiftY = -smoothTiltY * iconSize * 0.09f * depthFactor;
        float frontShiftX = smoothTiltX * iconSize * 0.08f * depthFactor;
        float frontShiftY = smoothTiltY * iconSize * 0.06f * depthFactor;

        GlassIconEngine.LayeredIcon layered = iconEngine.getIfCached(entry);
        if (layered == null) {
            iconEngine.requestIcon(entry);
        }

        int drawAlpha = Math.round(clamp(pageAlpha, 0f, 1f) * 255);
        float half = iconSize * 0.5f;
        float drawCy = cy - (showLabel && prefs.isShowLabels() ? iconSize * 0.12f : 0f) + animY;

        canvas.save();
        canvas.translate(cx, drawCy);
        canvas.rotate(animRot);
        canvas.scale(animScale, animScale);

        if (layered != null && layered.back != null && !layered.back.isRecycled()) {
            // Subtle floating ambient contact glow behind the glass icon (never a box!)
            uiPaint.setColor(Color.argb(Math.round((lightWp ? 18 : 34) * pageAlpha), 0, 12, 30));
            canvas.drawCircle(backShiftX * 0.4f, half * 0.62f, half * 0.55f, uiPaint);

            // LAYER 1: Vibrant saturated BACK shape (deeper in 3D space)
            iconPaint.setAlpha(drawAlpha);
            iconDst.set(-half + backShiftX, -half + backShiftY, half + backShiftX, half + backShiftY);
            canvas.drawBitmap(layered.back, null, iconDst, iconPaint);

            // LAYER 2: Frosted translucent glass FRONT shape (floating closer to viewer!)
            if (layered.front != null && !layered.front.isRecycled()) {
                iconDst.set(-half + frontShiftX, -half + frontShiftY, half + frontShiftX, half + frontShiftY);
                canvas.drawBitmap(layered.front, null, iconDst, iconPaint);
            }
        } else {
            // Lightweight translucent glass placeholder orb while async icon builds on first frame
            uiPaint.setColor(Color.argb(Math.round(90 * pageAlpha), 190, 220, 255));
            canvas.drawCircle(0, 0, half * 0.68f, uiPaint);
        }
        canvas.restore();

        // App Label (optional, cleanly readable on both light Pearl Marble and dark wallpapers!)
        if (showLabel && prefs.isShowLabels()) {
            float labelSp = prefs.getLabelSizeSp() * profile.density;
            labelPaint.setTextSize(labelSp);
            int mode = prefs.getLabelColorMode();
            boolean darkText = (mode == Prefs.LABEL_DARK) || (mode == Prefs.LABEL_AUTO && lightWp);
            if (darkText) {
                labelPaint.setColor(Color.argb(Math.round(230 * pageAlpha), 22, 30, 48));
                labelPaint.clearShadowLayer();
            } else {
                labelPaint.setColor(Color.argb(Math.round(245 * pageAlpha), 255, 255, 255));
                labelPaint.setShadowLayer(4f, 0f, 1.5f, Color.argb(Math.round(145 * pageAlpha), 0, 0, 0));
            }
            String txt = TextUtils.ellipsize(entry.label, labelPaint, cellW * 0.90f,
                    TextUtils.TruncateAt.END).toString();
            float ly = drawCy + half + labelSp * 1.12f;
            canvas.drawText(txt, cx, ly, labelPaint);
        }

        if (addHitBox) {
            hitBoxes.add(new HitBox(entry, cx - cellW * 0.46f, cy - cellH * 0.46f,
                    cx + cellW * 0.46f, cy + cellH * 0.46f));
        }
    }

    private void drawPageIndicators(Canvas canvas, float cx, float cy, int count,
                                    float pagePos, boolean lightWp) {
        float dotR = 3.6f * profile.density;
        float gap = 11f * profile.density;
        float totalW = (count - 1) * gap;
        float startX = cx - totalW * 0.5f;

        for (int i = 0; i < count; i++) {
            float dist = Math.min(1f, Math.abs(pagePos - i));
            float active = 1f - dist;
            float px = startX + i * gap;
            float pw = dotR * (1.8f + 2.6f * active);
            float ph = dotR * 1.8f;

            uiPaint.setColor(lightWp
                    ? Color.argb(Math.round(70 + 135 * active), 40, 95, 195)
                    : Color.argb(Math.round(85 + 165 * active), 255, 255, 255));
            canvas.drawRoundRect(new RectF(px - pw * 0.5f, cy - ph * 0.5f, px + pw * 0.5f, cy + ph * 0.5f),
                    ph * 0.5f, ph * 0.5f, uiPaint);
        }
    }

    private HitBox findHit(float x, float y) {
        for (int i = hitBoxes.size() - 1; i >= 0; i--) {
            HitBox hb = hitBoxes.get(i);
            if (hb.rect.contains(x, y)) return hb;
        }
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        gestureDetector.onTouchEvent(event);

        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(event);

        boolean lite = profile.isLiteMode(prefs.getPerfMode());
        float x = event.getX();
        float y = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (!scroller.isFinished()) scroller.abortAnimation();
                activePointerId = event.getPointerId(0);
                downX = lastMoveX = x;
                downY = y;
                downTimeMs = System.currentTimeMillis();
                isDragging = false;
                longPressFired = false;

                HitBox hb = findHit(x, y);
                pressedEntry = hb != null ? hb.entry : null;
                pressedClock = (pressedEntry == null && lastClockBounds.contains(x, y));

                // Instant water drop splash effect on EVERY screen touch!
                waterDrops.spawnTap(x, y, prefs, lite);

                if (pressedEntry != null) {
                    postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout());
                }
                invalidate();
                return true;
            }

            case MotionEvent.ACTION_MOVE: {
                float dxTotal = x - downX;
                float dyTotal = y - downY;

                // Liquid water drop trail while dragging finger!
                waterDrops.spawnTrail(x, y, prefs, lite);

                // Subtle touch-reactive 3D tilt when gyro isn't active
                if (!prefs.isTiltSensorEnabled() || (!profile.hasGyroscope && !profile.hasAccelerometer)) {
                    targetTiltX = clamp((x / Math.max(1f, getWidth()) - 0.5f) * 1.4f, -1f, 1f);
                    targetTiltY = clamp((y / Math.max(1f, getHeight()) - 0.5f) * 1.4f, -1f, 1f);
                }

                if (!isDragging && Math.hypot(dxTotal, dyTotal) > touchSlop) {
                    isDragging = true;
                    pressedEntry = null;
                    pressedClock = false;
                    removeCallbacks(longPressRunnable);
                }
                if (isDragging) {
                    float step = lastMoveX - x;
                    float maxScroll = Math.max(0, (pages.size() - 1) * getWidth());
                    float next = scrollX + step;
                    // Soft elastic rubber-band at first/last page edge
                    if (next < 0) next = scrollX + step * 0.25f;
                    else if (next > maxScroll) next = scrollX + step * 0.25f;
                    scrollX = next;
                }
                lastMoveX = x;
                invalidate();
                return true;
            }

            case MotionEvent.ACTION_UP: {
                removeCallbacks(longPressRunnable);
                if (isDragging) {
                    velocityTracker.computeCurrentVelocity(1000);
                    float vx = velocityTracker.getXVelocity(activePointerId);
                    int w = Math.max(1, getWidth());
                    int target = Math.round(scrollX / w);
                    if (vx < -minFlingVel * 3.5f) target = (int) Math.floor(scrollX / w) + 1;
                    else if (vx > minFlingVel * 3.5f) target = (int) Math.ceil(scrollX / w) - 1;
                    target = Math.max(0, Math.min(pages.size() - 1, target));
                    currentPage = target;
                    scroller.startScroll(Math.round(scrollX), 0,
                            target * w - Math.round(scrollX), 0, 340);
                } else if (!longPressFired) {
                    if (pressedEntry != null) {
                        callbacks.onTriggerHaptic();
                        launchingEntry = pressedEntry;
                        launchAnimStartMs = System.currentTimeMillis();
                    } else if (pressedClock) {
                        callbacks.onTriggerHaptic();
                        callbacks.onClockClick();
                    }
                }

                pressedEntry = null;
                pressedClock = false;
                isDragging = false;
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                invalidate();
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPressRunnable);
                pressedEntry = null;
                pressedClock = false;
                isDragging = false;
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
