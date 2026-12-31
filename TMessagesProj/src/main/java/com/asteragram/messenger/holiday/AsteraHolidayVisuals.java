package com.asteragram.messenger.holiday;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.PowerManager;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.LinearInterpolator;

import org.telegram.messenger.LiteMode;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;

public final class AsteraHolidayVisuals implements View.OnAttachStateChangeListener, View.OnLayoutChangeListener, ViewTreeObserver.OnWindowFocusChangeListener {

    private static final String PREFS = "astera_holiday_events";
    private static final String NEW_YEAR_SEEN = "new_year_2027_seen";
    private static final long FIRST_FRAME_DELAY_MS = 180;
    private static final int LOGO_DURATION = 1100;
    private static final int FIREWORK_DURATION = 2300;

    private static boolean launchHandled;

    private BaseFragment fragment;
    private View host;
    private ViewTreeObserver observer;
    private HolidayOverlay overlay;
    private ValueAnimator animator;
    private Bulletin greeting;
    private final Runnable show = this::showIfReady;

    public void onVisibleFragment(BaseFragment home) {
        if (!AsteraHolidaySeason.isVisualsActive() || host != null || home == null
                || home.isPaused() || !home.isLastFragment() || SharedConfig.appLocked || SharedConfig.isWaitingForPasscodeEnter) {
            return;
        }

        View view = home.getFragmentView();
        Activity activity = home.getParentActivity();
        if (view == null || activity == null || activity.isFinishing()) {
            return;
        }
        if (launchHandled && (!AsteraHolidaySeason.isNewYearDay() || preferences(view).getBoolean(NEW_YEAR_SEEN, false))) {
            return;
        }

        fragment = home;
        host = view;
        host.addOnAttachStateChangeListener(this);
        host.addOnLayoutChangeListener(this);
        if (host.isAttachedToWindow()) {
            onViewAttachedToWindow(host);
        }
    }

    public static boolean animationsAllowed(Context context) {
        if (!SharedConfig.animationsEnabled()
                || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())
                || LiteMode.isPowerSaverApplied()) {
            return false;
        }
        PowerManager manager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return manager == null || !manager.isPowerSaveMode();
    }

    private static SharedPreferences preferences(View view) {
        return view.getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private void showIfReady() {
        if (host == null || fragment == null || !host.isAttachedToWindow() || !host.isShown()
                || !host.hasWindowFocus() || host.getWidth() == 0 || host.getHeight() == 0
                || fragment.isPaused() || !fragment.isLastFragment()
                || SharedConfig.appLocked || SharedConfig.isWaitingForPasscodeEnter) {
            return;
        }
        if (!AsteraHolidaySeason.isVisualsActive()) {
            stop();
            return;
        }

        SharedPreferences prefs = preferences(host);
        boolean newYear = AsteraHolidaySeason.isNewYearDay() && !prefs.getBoolean(NEW_YEAR_SEEN, false);
        if (newYear && !BulletinFactory.canShowBulletin(fragment)) {
            return;
        }
        boolean motion = animationsAllowed(host.getContext());
        boolean logo = false; // the app opens straight on the chats
        boolean firework = newYear && motion;
        launchHandled = true;

        if (newYear) {
            greeting = BulletinFactory.of(fragment).createSimpleBulletin(
                    LocaleController.getString(R.string.AsteraHolidayGreetingTitle),
                    LocaleController.getString(R.string.AsteraHolidayGreetingText),
                    LocaleController.getString(R.string.Close),
                    () -> {});
            if (!motion) {
                greeting.skipShowAnimation();
            }
            greeting.show();
            if (!greeting.isShowing()) {
                greeting = null;
                return;
            }
            prefs.edit().putBoolean(NEW_YEAR_SEEN, true).apply();
        }

        if (!logo && !firework) {
            clearHost();
            return;
        }

        int duration = firework ? FIREWORK_DURATION : LOGO_DURATION;
        overlay = new HolidayOverlay(host.getContext(), logo, firework);
        overlay.setBounds(0, 0, host.getWidth(), host.getHeight());
        host.getOverlay().add(overlay);
        animator = ValueAnimator.ofFloat(0f, duration);
        animator.setInterpolator(new LinearInterpolator());
        animator.setDuration(duration);
        animator.addUpdateListener(valueAnimator -> {
            if (overlay != null && host != null) {
                overlay.setBounds(0, 0, host.getWidth(), host.getHeight());
                overlay.setElapsed((Float) valueAnimator.getAnimatedValue());
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                clearAnimation();
                clearHost();
            }
        });
        animator.start();
    }

    private void clearAnimation() {
        if (overlay != null && host != null) {
            host.getOverlay().remove(overlay);
        }
        if (overlay != null) {
            overlay.release();
            overlay = null;
        }
        ValueAnimator running = animator;
        animator = null;
        if (running != null) {
            running.removeAllListeners();
            running.removeAllUpdateListeners();
            if (running.isRunning()) {
                running.cancel();
            }
        }
    }

    private void clearHost() {
        if (host != null) {
            host.removeCallbacks(show);
            host.removeOnAttachStateChangeListener(this);
            host.removeOnLayoutChangeListener(this);
        }
        if (observer != null && observer.isAlive()) {
            observer.removeOnWindowFocusChangeListener(this);
        }
        observer = null;
        host = null;
        fragment = null;
    }

    public void stop() {
        clearAnimation();
        clearHost();
        if (greeting != null) {
            greeting.hide();
            greeting = null;
        }
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        observer = view.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        view.postDelayed(show, FIRST_FRAME_DELAY_MS);
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        stop();
    }

    @Override
    public void onLayoutChange(View view, int left, int top, int right, int bottom,
                               int oldLeft, int oldTop, int oldRight, int oldBottom) {
        if (host == view && animator == null && view.hasWindowFocus()
                && (oldRight - oldLeft <= 0 || oldBottom - oldTop <= 0)) {
            view.removeCallbacks(show);
            view.postDelayed(show, FIRST_FRAME_DELAY_MS);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (host == null) {
            return;
        }
        host.removeCallbacks(show);
        if (hasFocus && animator == null) {
            host.postDelayed(show, FIRST_FRAME_DELAY_MS);
        } else if (!hasFocus && animator != null) {
            stop();
        }
    }

    private static final class HolidayOverlay extends Drawable {
        private static final int PARTICLES_PER_BURST = 18;
        private static final float BURST_DURATION = 1050f;
        private static final float[] BURST_X = {.25f, .76f, .50f};
        private static final float[] BURST_Y = {.20f, .30f, .14f};
        private static final float[] BURST_START = {80f, 530f, 1000f};
        private static final int[] COLORS = {0xFFA89CFF, 0xFFFFD283, 0xFF76DFFF, 0xFFFFA6C8, 0xFFE7F1FF};
        private static final float[] DIRECTION_X = new float[PARTICLES_PER_BURST];
        private static final float[] DIRECTION_Y = new float[PARTICLES_PER_BURST];

        static {
            for (int i = 0; i < PARTICLES_PER_BURST; i++) {
                double angle = i * Math.PI * 2d / PARTICLES_PER_BURST;
                DIRECTION_X[i] = (float) Math.cos(angle);
                DIRECTION_Y[i] = (float) Math.sin(angle);
            }
        }

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF logoBounds = new RectF();
        private final float density;
        private final boolean firework;
        private Bitmap logoBitmap;
        private float elapsed;

        HolidayOverlay(Context context, boolean logo, boolean firework) {
            density = context.getResources().getDisplayMetrics().density;
            this.firework = firework;
            if (logo) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 4;
                options.inScaled = false;
                logoBitmap = BitmapFactory.decodeResource(context.getResources(), R.drawable.asteragram_rounded, options);
            }
        }

        void setElapsed(float value) {
            elapsed = value;
            invalidateSelf();
        }

        void release() {
            logoBitmap = null;
        }

        @Override
        public void draw(Canvas canvas) {
            if (firework) {
                drawFireworks(canvas);
            }
            if (logoBitmap != null && elapsed < LOGO_DURATION) {
                drawLogo(canvas);
            }
        }

        private void drawLogo(Canvas canvas) {
            float progress = elapsed / LOGO_DURATION;
            float opacity = Math.min(1f, Math.min(progress * 6f, (1f - progress) * 3f));
            float scale = .82f + .18f * Math.min(1f, progress * 5f);
            scale += .05f * (float) Math.sin(progress * Math.PI);
            float x = getBounds().exactCenterX();
            float y = getBounds().top + Math.min(getBounds().height() * .24f, 132f * density);
            float half = 34f * density * scale;

            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(Math.round(opacity * 255));
            logoBounds.set(x - half, y - half, x + half, y + half);
            canvas.drawBitmap(logoBitmap, null, logoBounds, paint);

            float sparkleProgress = Math.min(1f, progress * 1.6f);
            for (int i = 0; i < 6; i++) {
                double angle = i * Math.PI / 3d + .4d;
                float radius = half + (6f + 14f * sparkleProgress) * density;
                float sx = x + (float) Math.cos(angle) * radius;
                float sy = y + (float) Math.sin(angle) * radius;
                paint.setColor(COLORS[i % COLORS.length]);
                paint.setAlpha(Math.round(opacity * 205));
                paint.setStrokeWidth(density);
                float length = (2.5f + i % 2) * density;
                canvas.drawLine(sx - length, sy, sx + length, sy, paint);
                canvas.drawLine(sx, sy - length, sx, sy + length, paint);
            }
        }

        private void drawFireworks(Canvas canvas) {
            float maxRadius = Math.min(getBounds().width() * .22f, 108f * density);

            for (int burst = 0; burst < BURST_START.length; burst++) {
                float progress = (elapsed - BURST_START[burst]) / BURST_DURATION;
                if (progress < 0f || progress >= 1f) {
                    continue;
                }

                float cx = getBounds().left + getBounds().width() * BURST_X[burst];
                float cy = getBounds().top + getBounds().height() * BURST_Y[burst];
                float expansion = progress * (2f - progress);
                float opacity = Math.min(1f, progress * 5f) * (1f - progress);
                float gravity = 35f * density * progress * progress;

                for (int i = 0; i < PARTICLES_PER_BURST; i++) {
                    float radius = maxRadius * (.76f + .08f * (i % 3)) * expansion;
                    float dx = DIRECTION_X[(i + burst) % PARTICLES_PER_BURST];
                    float dy = DIRECTION_Y[(i + burst) % PARTICLES_PER_BURST];
                    float x = cx + radius * dx;
                    float y = cy + radius * dy + gravity;
                    float tail = 9f * density * (1f - progress * .45f);

                    paint.setColor(COLORS[(i + burst) % COLORS.length]);
                    paint.setAlpha(Math.round(130f * opacity));
                    paint.setStrokeWidth(1.25f * density);
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    canvas.drawLine(x - tail * dx, y - tail * dy, x, y, paint);
                    paint.setAlpha(Math.round(230f * opacity));
                    canvas.drawCircle(x, y, 1.65f * density, paint);
                }
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
