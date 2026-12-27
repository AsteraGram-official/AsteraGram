package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;

import com.asteragram.messenger.ExteraConfig;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** One drawable per app window. The overlay never participates in input or accessibility. */
public final class AsteraSnowOverlay extends Drawable implements View.OnAttachStateChangeListener,
        View.OnLayoutChangeListener, ViewTreeObserver.OnWindowFocusChangeListener,
        SharedPreferences.OnSharedPreferenceChangeListener {
    private static final WeakHashMap<View, WeakReference<AsteraSnowOverlay>> installed = new WeakHashMap<>();
    private static final String SNOW_ENABLED = "showFallingCapsuleSnow";
    private static final String SNOW_STYLE = "fallingCapsuleSnowStyle";
    private static final int FLAKES = 1;
    private static final int SPARSE = 2;
    private static final long MOTION_CHECK_INTERVAL_MS = 1000L;
    private static final long MAX_FRAME_DELTA_NANOS = 100_000_000L;
    private static final float[] FLAKE_X = {1f, .5f, -.5f, -1f, -.5f, .5f};
    private static final float[] FLAKE_Y = {0f, .8660254f, .8660254f, 0f, -.8660254f, -.8660254f};

    public static void installActivityHooks(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity activity) { install(activity.getWindow()); }
            @Override public void onActivityCreated(Activity activity, Bundle state) {}
            @Override public void onActivityResumed(Activity activity) { install(activity.getWindow()); }
            @Override public void onActivityPaused(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
    }

    public static void install(Window window) {
        if (window != null) installRoot(window.getDecorView());
    }

    public static void installRoot(View host) {
        if (host == null) return;
        WeakReference<AsteraSnowOverlay> reference = installed.get(host);
        AsteraSnowOverlay previous = reference == null ? null : reference.get();
        if (previous != null) {
            previous.restartAnimation();
            return;
        }
        AsteraSnowOverlay snow = new AsteraSnowOverlay(host);
        installed.put(host, new WeakReference<>(snow));
        host.getOverlay().add(snow);
        host.addOnAttachStateChangeListener(snow);
        host.addOnLayoutChangeListener(snow);
        if (host.isAttachedToWindow()) snow.onViewAttachedToWindow(host);
    }

    private final View host;
    private final float density;
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path flakePath = new Path();
    private final Choreographer choreographer = Choreographer.getInstance();
    private final Choreographer.FrameCallback nextFrame = this::onFrame;
    private final Runnable motionRetry = () -> {
        motionRetryScheduled = false;
        refreshAnimation();
    };
    private ViewTreeObserver observer;
    private boolean frameScheduled;
    private boolean motionRetryScheduled;
    private long lastFrameNanos;
    private long animationTimeNanos;
    private long lastMotionCheck = -1;
    private boolean motionAllowed;

    private AsteraSnowOverlay(View host) {
        this.host = host;
        density = host.getResources().getDisplayMetrics().density;
        edgePaint.setColor(0x88556880);
        edgePaint.setStrokeCap(Paint.Cap.ROUND);
        snowPaint.setColor(0xFFFFFFFF);
        snowPaint.setStrokeCap(Paint.Cap.ROUND);
        setBounds(0, 0, host.getWidth(), host.getHeight());
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        observer = view.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        ExteraConfig.getPreferences().registerOnSharedPreferenceChangeListener(this);
        restartAnimation();
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        stopAnimation();
        if (observer != null && observer.isAlive()) observer.removeOnWindowFocusChangeListener(this);
        observer = null;
        ExteraConfig.getPreferences().unregisterOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (hasFocus) {
            host.post(this::restartAnimation);
        } else {
            stopAnimation();
            invalidateSelf();
        }
    }

    @Override
    public void onLayoutChange(View view, int l, int t, int r, int b, int oldL, int oldT, int oldR, int oldB) {
        setBounds(0, 0, r - l, b - t);
        refreshAnimation();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null || SNOW_ENABLED.equals(key) || SNOW_STYLE.equals(key)) {
            host.post(this::restartAnimation);
        }
    }

    private boolean canAnimate() {
        return host.isAttachedToWindow() && host.getRootView() == host && host.isShown()
                && host.getWindowVisibility() == View.VISIBLE && host.hasWindowFocus()
                && ExteraConfig.getShowFallingCapsuleSnow()
                && getBounds().width() >= 36f * density && getBounds().height() > 0;
    }

    private void restartAnimation() {
        lastMotionCheck = -1;
        stopAnimation();
        refreshAnimation();
        host.postInvalidateOnAnimation();
    }

    private void refreshAnimation() {
        if (!canAnimate()) {
            stopAnimation();
        } else if (shouldAnimate()) {
            cancelMotionRetry();
            requestFrame();
        } else {
            stopFrames();
            scheduleMotionRetry();
        }
        invalidateSelf();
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
        requestFrame();
        invalidateSelf();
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
    }

    @Override
    public void draw(Canvas canvas) {
        if (!canAnimate()) {
            stopAnimation();
            return;
        }
        if (!shouldAnimate()) {
            stopFrames();
            scheduleMotionRetry();
            return;
        }
        cancelMotionRetry();
        requestFrame();
        final int width = getBounds().width();
        final int height = getBounds().height();
        final double frame = animationTimeNanos / 1_000_000.0;
        final int style = ExteraConfig.getFallingCapsuleSnowStyle();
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
                drawFlake(canvas, x, y, (2f + (i % 4) * .35f) * density);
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

    private void drawFlake(Canvas canvas, float x, float y, float radius) {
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
        edgePaint.setStrokeWidth(1.2f * density);
        snowPaint.setStrokeWidth(.75f * density);
        canvas.drawPath(flakePath, edgePaint);
        canvas.drawPath(flakePath, snowPaint);
        edgePaint.setStyle(Paint.Style.FILL);
        snowPaint.setStyle(Paint.Style.FILL);
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
