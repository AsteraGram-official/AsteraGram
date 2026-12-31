/*

 AsteraGram: a page opens out of the tile that was pressed, and goes back into it.

*/

package com.asteragram.messenger.utils.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.LiteMode;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;

import java.lang.ref.WeakReference;

/**
 * Set on a fragment before it is presented. The page is laid out at once and only its outline grows, so nothing is measured
 * on the way. With no tile to go back to (it was scrolled away, the screen was turned) the usual transition is played.
 */
public final class AsteraReveal {

    private static final long OPEN_MS = 480, CLOSE_MS = 380;

    private final WeakReference<View> tile;
    private final WeakReference<View> content, header;
    private final float radius;

    /**
     * @param content what lies on the page with the tile, without its background
     * @param header  what lies over it
     */
    public AsteraReveal(View tile, float radius, View content, View header) {
        this.tile = new WeakReference<>(tile);
        this.radius = radius;
        this.content = new WeakReference<>(content);
        this.header = new WeakReference<>(header);
    }

    /** The place of a view on the layout that both pages lie on, null if it isn't there. */
    @Nullable
    private static RectF placeOf(View view, ViewParent layout) {
        if (view == null || view.getWidth() == 0) {
            return null;
        }
        float x = 0, y = 0;
        View v = view;
        while (true) {
            x += v.getLeft();
            y += v.getTop();
            final ViewParent parent = v.getParent();
            if (parent == layout) {
                return new RectF(x, y, x + view.getWidth(), y + view.getHeight());
            }
            if (!(parent instanceof View)) {
                return null;
            }
            v = (View) parent;
            x -= v.getScrollX();
            y -= v.getScrollY();
        }
    }

    @Nullable
    public AnimatorSet create(@Nullable View root, boolean open, Runnable done) {
        if (!SharedConfig.animationsEnabled() || LiteMode.isPowerSaverApplied() || root == null || !(root.getParent() instanceof ViewGroup)) {
            return null;
        }
        final ViewGroup page = (ViewGroup) root.getParent();
        if (!(page.getParent() instanceof View)) {
            return null;
        }
        final View layout = (View) page.getParent();
        final RectF from = placeOf(tile.get(), page.getParent());
        final int width = layout.getWidth(), height = layout.getHeight();
        if (from == null || width <= 0 || height <= 0 || from.bottom <= 0 || from.top >= height || from.right <= 0 || from.left >= width) {
            return null;
        }
        final View list = findList(root);
        final Frame frame = new Frame();
        final Outliner outliner = new Outliner();
        page.setOutlineProvider(outliner);
        page.setClipToOutline(true);
        page.getOverlay().add(frame);

        final Frames frames = p -> {
            final Rect rect = outliner.rect;
            rect.set(Math.round(from.left * (1 - p)), Math.round(from.top * (1 - p)),
                Math.round(from.right + (width - from.right) * p), Math.round(from.bottom + (height - from.bottom) * p));
            final float corner = radius + (dp(34) - radius) * p;
            // the corners go at the very end, or they would jump
            outliner.radius = p > .9f ? corner * Math.max(0, (1 - p) / .1f) : corner;
            page.invalidateOutline();
            frame.set(rect, outliner.radius, 1f - p);
            // the drawing of the tile gives way to the page, not at once
            page.setAlpha(clamp(p * 5f));
            if (list != null) {
                list.setAlpha(clamp((p - .12f) / .45f));
            }
            under(content.get(), p);
            under(header.get(), p);
        };
        // the page is laid out in the first frames, and they take long: a step is never longer than this, or the start is lost
        final Interpolator curve = new PathInterpolator(.32f, .82f, .18f, 1f);
        final float length = open ? OPEN_MS : CLOSE_MS;
        final AnimatorSet set = new AnimatorSet();
        final ValueAnimator clock = ValueAnimator.ofFloat(0f, 1f);
        clock.setDuration(6000);
        clock.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            private long last;
            private float passed;
            private boolean over;

            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (over) {
                    return;
                }
                final long now = SystemClock.uptimeMillis();
                if (last != 0) {
                    passed += Math.min(32, now - last);
                }
                last = now;
                if (passed >= length) {
                    over = true;
                    page.post(set::end);
                    passed = length;
                }
                final float p = curve.getInterpolation(passed / length);
                frames.show(open ? p : 1 - p);
            }
        });
        set.play(clock);
        set.addListener(new AnimatorListenerAdapter() {
            private boolean ended;

            @Override
            public void onAnimationEnd(Animator animation) {
                if (ended) {
                    return;
                }
                ended = true;
                page.setClipToOutline(false);
                page.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
                page.getOverlay().remove(frame);
                page.setAlpha(1f);
                if (list != null) {
                    list.setAlpha(1f);
                }
                under(content.get(), 0);
                under(header.get(), 0);
                done.run();
            }
        });
        frames.show(open ? 0f : 1f);
        set.start();
        return set;
    }

    private interface Frames {
        void show(float progress);
    }

    private static void under(View view, float p) {
        if (view == null) {
            return;
        }
        view.setAlpha(1f - .75f * p);
        view.setScaleX(1f - .06f * p);
        view.setScaleY(1f - .06f * p);
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    /** The list of the new page comes a little later than its background. */
    @Nullable
    private static View findList(View view) {
        if (view instanceof RecyclerView) {
            return view;
        }
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                final View child = group.getChildAt(i);
                if (child instanceof RecyclerView && child.getVisibility() == View.VISIBLE && child.getAlpha() == 1f) {
                    return child;
                }
            }
        }
        return null;
    }

    private static final class Outliner extends ViewOutlineProvider {
        final Rect rect = new Rect();
        float radius;

        @Override
        public void getOutline(View view, Outline outline) {
            outline.setRoundRect(rect, radius);
        }
    }

    /** The edge of the glass while it grows. */
    private static final class Frame extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float radius;

        Frame() {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dpf2(1.4f));
        }

        void set(Rect bounds, float radius, float alpha) {
            rect.set(bounds);
            rect.inset(paint.getStrokeWidth() / 2f, paint.getStrokeWidth() / 2f);
            this.radius = Math.max(0, radius - paint.getStrokeWidth() / 2f);
            final boolean dark = AsteraGlassTint.isDark(Theme.getColor(Theme.key_windowBackgroundWhite));
            paint.setColor(dark ? 0xFFFFFFFF : 0xFF000000);
            paint.setAlpha(Math.round(110 * clamp(alpha)));
            setBounds(bounds);
            invalidateSelf();
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            canvas.drawRoundRect(rect, radius, radius, paint);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
