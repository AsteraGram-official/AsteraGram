package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;

import com.asteragram.messenger.ExteraConfig;

import java.util.WeakHashMap;

/** One drawable per app window. The overlay never participates in input or accessibility. */
public final class AsteraSnowOverlay extends Drawable implements View.OnAttachStateChangeListener,
        View.OnLayoutChangeListener, ViewTreeObserver.OnWindowFocusChangeListener,
        SharedPreferences.OnSharedPreferenceChangeListener {
    private static final WeakHashMap<View, Boolean> installed = new WeakHashMap<>();

    public static void installActivityHooks(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity activity) { install(activity.getWindow()); }
            @Override public void onActivityCreated(Activity activity, Bundle state) {}
            @Override public void onActivityResumed(Activity activity) {}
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
        if (host == null || installed.put(host, Boolean.TRUE) != null) return;
        AsteraSnowOverlay snow = new AsteraSnowOverlay(host);
        host.getOverlay().add(snow);
        host.addOnAttachStateChangeListener(snow);
        host.addOnLayoutChangeListener(snow);
        if (host.isAttachedToWindow()) snow.onViewAttachedToWindow(host);
    }

    private final View host;
    private final float density;
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Choreographer choreographer = Choreographer.getInstance();
    private final Choreographer.FrameCallback nextFrame = this::onFrame;
    private ViewTreeObserver observer;
    private boolean frameScheduled;
    private long lastFrameNanos;
    private long animationTimeNanos;

    private AsteraSnowOverlay(View host) {
        this.host = host;
        density = host.getResources().getDisplayMetrics().density;
        edgePaint.setColor(0x88556880);
        snowPaint.setColor(0xFFFFFFFF);
        setBounds(0, 0, host.getWidth(), host.getHeight());
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        observer = view.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        ExteraConfig.getPreferences().registerOnSharedPreferenceChangeListener(this);
        invalidateSelf();
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        stopFrames();
        if (observer != null && observer.isAlive()) observer.removeOnWindowFocusChangeListener(this);
        observer = null;
        ExteraConfig.getPreferences().unregisterOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (hasFocus) invalidateSelf();
        else stopFrames();
    }

    @Override
    public void onLayoutChange(View view, int l, int t, int r, int b, int oldL, int oldT, int oldR, int oldB) {
        setBounds(0, 0, r - l, b - t);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null || "showFallingCapsuleSnow".equals(key)) {
            // Let delegated preferences finish updating their cached value first.
            host.post(this::invalidateSelf);
        }
    }

    private void onFrame(long frameTimeNanos) {
        frameScheduled = false;
        if (lastFrameNanos != 0) {
            animationTimeNanos += Math.max(0L, frameTimeNanos - lastFrameNanos);
        }
        lastFrameNanos = frameTimeNanos;
        invalidateSelf();
    }

    private void requestFrame() {
        if (!frameScheduled) {
            frameScheduled = true;
            choreographer.postFrameCallback(nextFrame);
        }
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
        // A full-screen viewer may be reparented into the activity; then it shares that window's overlay.
        if (!host.isAttachedToWindow() || host.getRootView() != host || !host.isShown()
                || host.getWindowVisibility() != View.VISIBLE || !ExteraConfig.getShowFallingCapsuleSnow()) {
            stopFrames();
            return;
        }
        final int width = getBounds().width();
        final int height = getBounds().height();
        if (width < 36f * density || height <= 0) {
            stopFrames();
            return;
        }

        final boolean motion = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
        final double frame = motion ? animationTimeNanos / 1_000_000.0 : 0.0;
        final float offscreen = 2f * density;
        final float distance = height + 2f * offscreen;
        final int count = Math.max(14, Math.min(36, Math.round(width / (17f * density))));
        for (int i = 0; i < count; i++) {
            final int cycle = Math.round(distance * 1000f / ((27f + (i % 7) * 4f) * density));
            final long offset = (long) cycle * ((i * 73) % 101) / 101L;
            final float phase = (float) (((frame + offset) % cycle) / cycle);
            final float x = width * (i + .5f) / count + (float) Math.sin(phase * 12f + i * 2.4f) * 2.8f * density;
            final float y = distance * phase - offscreen;
            final float radius = (.75f + (i % 4) * .19f) * density;
            canvas.drawCircle(x, y, radius + .36f * density, edgePaint);
            canvas.drawCircle(x, y, radius, snowPaint);
        }
        if (motion && host.hasWindowFocus()) {
            requestFrame();
        } else {
            stopFrames();
        }
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
