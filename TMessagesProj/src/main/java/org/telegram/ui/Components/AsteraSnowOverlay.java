package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;

import com.asteragram.messenger.ExteraConfig;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** One isolated, non-interactive snow layer per app window. */
public final class AsteraSnowOverlay extends View implements View.OnAttachStateChangeListener,
        View.OnLayoutChangeListener, SharedPreferences.OnSharedPreferenceChangeListener {
    private static final WeakHashMap<View, WeakReference<AsteraSnowOverlay>> installed = new WeakHashMap<>();
    private static final String SNOW_ENABLED = "showFallingCapsuleSnow";
    private static final String SNOW_STYLE = "fallingCapsuleSnowStyle";
    private static final String SNOW_SIZE = "fallingCapsuleSnowSize";
    private static final String SNOW_DENSITY = "fallingCapsuleSnowDensity";
    private static final int FLAKES = 1;
    private static final int SPARSE = 2;
    private static final int CUSTOM = 3;
    private static final int CUSTOM_VARIANTS = 4;
    private static final int CUSTOM_MAX_COUNT = 90;
    // Fixed margin that fits the largest custom flake, so resizing never shifts the snowfall.
    private static final float CUSTOM_OFFSCREEN_DP = 12f;
    private static final long MOTION_CHECK_INTERVAL_MS = 1000L;
    private static final long MAX_FRAME_DELTA_NANOS = 100_000_000L;
    private static final long MIN_DRAW_INTERVAL_NANOS = 12_000_000L;
    private static final float[] FLAKE_X = {1f, .5f, -.5f, -1f, -.5f, .5f};
    private static final float[] FLAKE_Y = {0f, .8660254f, .8660254f, 0f, -.8660254f, -.8660254f};

    private static boolean activityHooksInstalled;

    public static void installActivityHooks(Application app) {
        if (activityHooksInstalled) return;
        activityHooksInstalled = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityCreated(Activity activity, Bundle state) {}
            @Override public void onActivityResumed(Activity activity) {
                Window window = activity.getWindow();
                install(window);
                setActivitySuspended(window, false);
            }
            @Override public void onActivityPaused(Activity activity) {
                setActivitySuspended(activity.getWindow(), true);
            }
            @Override public void onActivityStopped(Activity activity) {
                setActivitySuspended(activity.getWindow(), true);
            }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
            @Override public void onActivityDestroyed(Activity activity) {
                Window window = activity.getWindow();
                View host = window == null ? null : window.peekDecorView();
                if (host == null) return;
                WeakReference<AsteraSnowOverlay> reference = installed.remove(host);
                AsteraSnowOverlay snow = reference == null ? null : reference.get();
                if (snow != null) snow.uninstall();
            }
        });
    }

    private static void setActivitySuspended(Window window, boolean suspended) {
        View host = window == null ? null : window.peekDecorView();
        WeakReference<AsteraSnowOverlay> reference = installed.get(host);
        AsteraSnowOverlay snow = reference == null ? null : reference.get();
        if (snow != null) {
            snow.activitySuspended = suspended;
            snow.restartAnimation();
        }
    }

    public static void install(Window window) {
        if (window != null) installRoot(window.getDecorView());
    }

    public static void installRoot(View host) {
        if (!(host instanceof ViewGroup)) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            host.post(() -> installRoot(host));
            return;
        }
        ViewGroup root = (ViewGroup) host;
        WeakReference<AsteraSnowOverlay> reference = installed.get(root);
        AsteraSnowOverlay previous = reference == null ? null : reference.get();
        if (previous != null) {
            if (previous.getParent() == null) root.getOverlay().add(previous);
            previous.syncLayout(root.getWidth(), root.getHeight());
            previous.restartAnimation();
            return;
        }
        AsteraSnowOverlay snow = new AsteraSnowOverlay(root);
        installed.put(root, new WeakReference<>(snow));
        root.addOnAttachStateChangeListener(snow);
        root.addOnLayoutChangeListener(snow);
        root.getOverlay().add(snow);
        snow.syncLayout(root.getWidth(), root.getHeight());
        if (root.isAttachedToWindow()) snow.onViewAttachedToWindow(root);
    }

    private final ViewGroup host;
    private final float density;
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path flakePath = new Path();
    private final Paint customPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Bitmap[] customFlakes = new Bitmap[CUSTOM_VARIANTS];
    private int customFlakesSize = -1;
    private final Choreographer choreographer = Choreographer.getInstance();
    private final Choreographer.FrameCallback nextFrame = this::onFrame;
    private final Runnable motionRetry = () -> {
        motionRetryScheduled = false;
        refreshAnimation();
    };
    private final ViewTreeObserver.OnWindowFocusChangeListener focusListener =
            hasFocus -> refreshAnimation();
    private ViewTreeObserver observer;
    private boolean listening;
    private boolean activitySuspended;
    private boolean frameScheduled;
    private boolean motionRetryScheduled;
    private long lastFrameNanos;
    private long lastDrawNanos;
    private long animationTimeNanos;
    private long lastMotionCheck = -1;
    private boolean motionAllowed;

    private AsteraSnowOverlay(ViewGroup host) {
        super(host.getContext());
        this.host = host;
        density = host.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        // Keep translucent particles off the host's hardware canvas. A separate software
        // layer is fully repainted each frame, so rapid window transitions cannot leave
        // vertical dirty-region artifacts behind the particles.
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setVisibility(INVISIBLE);
        edgePaint.setColor(0x88556880);
        edgePaint.setStrokeCap(Paint.Cap.ROUND);
        snowPaint.setColor(0xFFFFFFFF);
        snowPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    private void syncLayout(int width, int height) {
        width = Math.max(0, width);
        height = Math.max(0, height);
        if (getWidth() == width && getHeight() == height) return;
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        layout(0, 0, width, height);
    }

    private void uninstall() {
        onViewDetachedFromWindow(host);
        host.removeOnAttachStateChangeListener(this);
        host.removeOnLayoutChangeListener(this);
        host.getOverlay().remove(this);
        host.invalidate();
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        if (!listening) {
            listening = true;
            observer = view.getViewTreeObserver();
            if (observer.isAlive()) observer.addOnWindowFocusChangeListener(focusListener);
            ExteraConfig.getPreferences().registerOnSharedPreferenceChangeListener(this);
        }
        syncLayout(view.getWidth(), view.getHeight());
        restartAnimation();
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        stopAnimation();
        setLayerVisible(false);
        if (listening) {
            listening = false;
            if (observer != null && observer.isAlive()) observer.removeOnWindowFocusChangeListener(focusListener);
            else {
                ViewTreeObserver current = view.getViewTreeObserver();
                if (current.isAlive()) current.removeOnWindowFocusChangeListener(focusListener);
            }
            observer = null;
            ExteraConfig.getPreferences().unregisterOnSharedPreferenceChangeListener(this);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refreshAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimation();
        setLayerVisible(false);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (host != null) refreshAnimation();
    }

    @Override
    public void onLayoutChange(View view, int l, int t, int r, int b, int oldL, int oldT, int oldR, int oldB) {
        syncLayout(r - l, b - t);
        refreshAnimation();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null || SNOW_ENABLED.equals(key) || SNOW_STYLE.equals(key)
                || SNOW_SIZE.equals(key) || SNOW_DENSITY.equals(key)) {
            restartAnimation();
        }
    }

    private boolean canAnimate() {
        return !activitySuspended && isAttachedToWindow() && getParent() != null
                && host.isAttachedToWindow() && host.getRootView() == host && host.isShown()
                && host.getWindowVisibility() == View.VISIBLE && host.hasWindowFocus()
                && ExteraConfig.getShowFallingCapsuleSnow()
                && getWidth() >= 36f * density && getHeight() > 0;
    }

    private void setLayerVisible(boolean visible) {
        int target = visible ? VISIBLE : INVISIBLE;
        if (getVisibility() != target) {
            setVisibility(target);
            // Clear the old composite when a window loses focus or snow is disabled.
            host.invalidate();
        }
    }

    private void restartAnimation() {
        lastMotionCheck = -1;
        refreshAnimation();
        invalidate();
    }

    private void refreshAnimation() {
        if (!canAnimate()) {
            stopAnimation();
            setLayerVisible(false);
        } else if (shouldAnimate()) {
            cancelMotionRetry();
            setLayerVisible(true);
            requestFrame();
        } else {
            stopFrames();
            setLayerVisible(false);
            scheduleMotionRetry();
        }
    }

    private void onFrame(long frameTimeNanos) {
        frameScheduled = false;
        if (!canAnimate() || !shouldAnimate()) {
            refreshAnimation();
            return;
        }
        if (lastFrameNanos != 0) {
            animationTimeNanos += Math.min(MAX_FRAME_DELTA_NANOS, Math.max(0L, frameTimeNanos - lastFrameNanos));
        }
        lastFrameNanos = frameTimeNanos;
        // Repaint the entire separate layer, not particle dirty rects. Do not upload
        // a full-screen software layer twice per 60 Hz interval on 120 Hz displays.
        if (lastDrawNanos == 0 || frameTimeNanos - lastDrawNanos >= MIN_DRAW_INTERVAL_NANOS) {
            lastDrawNanos = frameTimeNanos;
            invalidate();
        }
        requestFrame();
    }

    private void requestFrame() {
        if (!frameScheduled) {
            frameScheduled = true;
            choreographer.postFrameCallback(nextFrame);
        }
    }

    private void scheduleMotionRetry() {
        if (!motionRetryScheduled) {
            motionRetryScheduled = true;
            host.postDelayed(motionRetry, MOTION_CHECK_INTERVAL_MS);
        }
    }

    private void cancelMotionRetry() {
        if (motionRetryScheduled) {
            host.removeCallbacks(motionRetry);
            motionRetryScheduled = false;
        }
    }

    private void stopAnimation() {
        cancelMotionRetry();
        stopFrames();
    }

    private void stopFrames() {
        if (frameScheduled) {
            choreographer.removeFrameCallback(nextFrame);
            frameScheduled = false;
        }
        lastFrameNanos = 0;
        lastDrawNanos = 0;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!canAnimate() || !shouldAnimate()) return;
        final int width = getWidth();
        final int height = getHeight();
        final double frame = animationTimeNanos / 1_000_000.0;
        final int style = ExteraConfig.getFallingCapsuleSnowStyle();
        if (style == CUSTOM) {
            drawCustomSnow(canvas, width, height, frame);
            return;
        }
        final float offscreen = (style == FLAKES ? 6f : 2f) * density;
        final float distance = height + 2f * offscreen;
        final int count = switch (style) {
            case FLAKES -> Math.max(8, Math.min(18, Math.round(width / (27f * density))));
            case SPARSE -> Math.max(7, Math.min(16, Math.round(width / (34f * density))));
            default -> Math.max(14, Math.min(36, Math.round(width / (17f * density))));
        };
        for (int i = 0; i < count; i++) {
            final float speed = style == FLAKES ? 19f + (i % 5) * 3f
                    : style == SPARSE ? 18f + (i % 7) * 2f : 27f + (i % 7) * 4f;
            final int cycle = Math.round(distance * 1000f / (speed * density));
            final long offset = (long) cycle * ((i * 73) % 101) / 101L;
            final float phase = (float) (((frame + offset) % cycle) / cycle);
            final float drift = (style == FLAKES ? 5f : 2.8f) * density;
            final float x = width * (i + .5f) / count + (float) Math.sin(phase * 12f + i * 2.4f) * drift;
            final float y = distance * phase - offscreen;
            if (style == FLAKES) {
                drawFlake(canvas, x, y, (2f + (i % 4) * .35f) * density, 1.2f * density, .75f * density);
            } else {
                final float radius = (style == SPARSE ? .65f + (i % 4) * .17f : .75f + (i % 4) * .19f) * density;
                canvas.drawCircle(x, y, radius + .36f * density, edgePaint);
                canvas.drawCircle(x, y, radius, snowPaint);
            }
        }
    }

    private boolean shouldAnimate() {
        long now = SystemClock.elapsedRealtime();
        if (lastMotionCheck < 0 || now - lastMotionCheck >= MOTION_CHECK_INTERVAL_MS) {
            motionAllowed = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
            lastMotionCheck = now;
        }
        return motionAllowed;
    }

    private void drawCustomSnow(Canvas canvas, int width, int height, double frame) {
        prepareCustomFlakes(ExteraConfig.getFallingCapsuleSnowSize());
        final float offscreen = CUSTOM_OFFSCREEN_DP * density;
        final float distance = height + 2f * offscreen;
        // Six flakes per density level on a phone-sized window; small popups get fewer.
        final float area = width / (400f * density) * Math.max(.35f, Math.min(1f, height / (500f * density)));
        final int count = Math.max(3, Math.min(CUSTOM_MAX_COUNT,
                Math.round(ExteraConfig.getFallingCapsuleSnowDensity() * 6f * area)));
        for (int i = 0; i < count; i++) {
            // Everything depends only on the index: a new density adds or removes flakes without
            // moving the others. Lanes and speeds are spread evenly for any count, start heights
            // are scattered, so flakes never fall in step and leave an empty band.
            final double lane = (.5 + i * .7548776662) % 1.0;
            final double pace = (.5 + i * .5698402910) % 1.0;
            final double scatter = Math.sin(i * 12.9898 + 4.1) * 43758.5453;
            final double start = scatter - Math.floor(scatter);
            final double cycle = distance * 1000.0 / ((20.0 + pace * 15.0) * density);
            final float phase = (float) ((frame / cycle + start) % 1.0);
            final float x = (float) (width * lane) + (float) Math.sin(phase * 12f + i * 2.4f) * 5f * density;
            final float y = distance * phase - offscreen;
            // Not i % 4: that would put all flakes of one size into neighbouring lanes.
            final Bitmap flake = customFlakes[(int) (i * .6180339887 % 1.0 * CUSTOM_VARIANTS)];
            canvas.drawBitmap(flake, x - flake.getWidth() / 2f, y - flake.getHeight() / 2f, customPaint);
        }
    }

    /** Pre-renders the flakes: up to 90 large vector flakes per frame would be too slow in software. */
    private void prepareCustomFlakes(int size) {
        if (customFlakesSize == size) return;
        customFlakesSize = size;
        for (int i = 0; i < CUSTOM_VARIANTS; i++) {
            // Size 1 matches fine snow, 3 the large snowflakes, 10 is about three times larger.
            final float radius = (1f + (size - 1) * .78f) * (.78f + i * .145f) * density;
            final float stroke = Math.max(.5f * density, Math.min(2.2f * density, radius * .3f));
            final float edge = stroke + .45f * density;
            final int center = (int) Math.ceil(radius + edge) + 1;
            final Bitmap bitmap = Bitmap.createBitmap(center * 2, center * 2, Bitmap.Config.ARGB_8888);
            bitmap.setDensity(Bitmap.DENSITY_NONE);
            drawFlake(new Canvas(bitmap), center, center, radius, edge, stroke);
            customFlakes[i] = bitmap;
        }
    }

    private void drawFlake(Canvas canvas, float x, float y, float radius, float edgeWidth, float snowWidth) {
        flakePath.rewind();
        for (int i = 0; i < FLAKE_X.length; i++) {
            float dx = FLAKE_X[i];
            float dy = FLAKE_Y[i];
            float tipX = x + radius * dx;
            float tipY = y + radius * dy;
            float bendX = x + radius * .58f * dx;
            float bendY = y + radius * .58f * dy;
            float branch = .32f * radius;
            float branchX = bendX + branch * dx;
            float branchY = bendY + branch * dy;
            flakePath.moveTo(x, y);
            flakePath.lineTo(tipX, tipY);
            flakePath.moveTo(branchX - branch * dy, branchY + branch * dx);
            flakePath.lineTo(bendX, bendY);
            flakePath.lineTo(branchX + branch * dy, branchY - branch * dx);
        }
        edgePaint.setStyle(Paint.Style.STROKE);
        snowPaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(edgeWidth);
        snowPaint.setStrokeWidth(snowWidth);
        canvas.drawPath(flakePath, edgePaint);
        canvas.drawPath(flakePath, snowPaint);
        edgePaint.setStyle(Paint.Style.FILL);
        snowPaint.setStyle(Paint.Style.FILL);
    }

}
