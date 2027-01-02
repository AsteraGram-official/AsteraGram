package com.asteragram.messenger.preferences.home;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.View;

import com.asteragram.messenger.debug.CrashReport;

import org.telegram.messenger.AndroidUtilities;

/**
 * The drawing on a tile: what the page behind the tile is about. It is still, and moves for a moment when its turn comes,
 * see {@link HomeTilesLayout}. Drawn in dp.
 */
@SuppressLint("ViewConstructor")
public abstract class HomeScene extends View implements PageLive {

    protected final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    protected final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    protected final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    protected final RectF rect = new RectF();
    protected HomeColors colors;

    final float heightDp;
    private final float minWidthDp;
    private final long duration;
    /** moves all the time while it is seen */
    private final boolean endless;

    private long startedAt;
    private boolean running;
    private boolean broken;

    HomeScene(Context context, float minWidthDp, float heightDp, long duration, boolean endless) {
        super(context);
        this.minWidthDp = minWidthDp;
        this.heightDp = heightDp;
        this.duration = duration;
        this.endless = endless;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    public void setColors(HomeColors colors) {
        this.colors = colors;
        broken = false;
        onColors();
        invalidate();
    }

    /** The shaders of the old colors are of no use. */
    protected void onColors() {
    }

    /** The settings may have changed on another page. */
    public void refresh() {
    }

    /** Whether the drawing is on the screen of a page which is open. */
    @Override
    public void setRunning(boolean value) {
        if (running == value) {
            return;
        }
        running = value;
        if (!value) {
            startedAt = 0;
        }
        onRunning(value);
        invalidate();
    }

    protected void onRunning(boolean running) {
    }

    public final boolean isRunning() {
        return running;
    }

    boolean canPlay() {
        return duration > 0;
    }

    /** Plays the short scene once, false if it is on already. */
    boolean play() {
        if (!running || duration <= 0 || startedAt != 0) {
            return false;
        }
        startedAt = SystemClock.uptimeMillis();
        invalidate();
        return true;
    }

    @Override
    protected final void onDraw(Canvas canvas) {
        if (colors == null || getWidth() == 0 || broken) {
            return;
        }
        final long now = SystemClock.uptimeMillis();
        float time = -1;
        if (startedAt != 0) {
            time = now - startedAt;
            if (time >= duration) {
                startedAt = 0;
                time = -1;
                onPlayed();
            }
        }
        float scale = AndroidUtilities.density;
        float width = getWidth() / scale;
        final int saved = canvas.save();
        if (width < minWidthDp) {
            scale *= width / minWidthDp;
            width = minWidthDp;
        }
        canvas.scale(scale, scale);
        again = false;
        try {
            render(canvas, width, time, endless && running ? now : 0);
        } catch (Exception e) {
            // a drawing is not worth the whole app: this one stays as it is, and the report has the reason
            broken = true;
            CrashReport.caught(e);
        }
        canvas.restoreToCount(saved);
        if (broken) {
            return;
        }
        if (time >= 0 || again) {
            postInvalidateOnAnimation();
        } else if (endless && running) {
            // slow moves: 60 frames are enough on a screen of 120
            postInvalidateDelayed(16);
        }
    }

    /** As high as it is made, as wide as there is room: a scene on a page lies in a list. */
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        } else {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), AndroidUtilities.dp(heightDp));
        }
    }

    private boolean again;

    /** A number that goes to its next value by itself while the scene is drawn. */
    protected final class Smooth {

        private final long length;
        private final android.view.animation.Interpolator curve;
        private float from, to;
        private long since;

        Smooth(float value, long length, android.view.animation.Interpolator curve) {
            from = to = value;
            this.length = length;
            this.curve = curve;
        }

        void set(float value) {
            if (to == value) {
                return;
            }
            from = get();
            to = value;
            since = isAttachedToWindow() && HomeMotion.isAllowed() ? SystemClock.uptimeMillis() : 0;
            if (since == 0) {
                from = to;
            }
            invalidate();
        }

        /** Is there at once. */
        void jump(float value) {
            from = to = value;
            since = 0;
        }

        float target() {
            return to;
        }

        /** 0..1, how long ago the value was changed. */
        float progress() {
            return since == 0 ? 1f : HomeMotion.clamp((SystemClock.uptimeMillis() - since) / (float) length);
        }

        float get() {
            if (since == 0) {
                return to;
            }
            final float t = progress();
            if (t >= 1f) {
                since = 0;
                from = to;
                return to;
            }
            again = true;
            return HomeMotion.mix(from, to, curve.getInterpolation(t));
        }
    }

    protected void onPlayed() {
    }

    /**
     * @param time milliseconds from the start of the scene, -1: still
     * @param now  the clock for what moves all the time, 0: still
     */
    protected abstract void render(Canvas canvas, float width, float time, long now);

    protected final Paint fill(int color) {
        fill.setShader(null);
        fill.setColor(color);
        return fill;
    }

    protected final Paint line(int color, float width) {
        line.setShader(null);
        line.setPathEffect(null);
        line.setColor(color);
        line.setStrokeWidth(width);
        return line;
    }

    private final android.util.LongSparseArray<android.graphics.LinearGradient> pairs = new android.util.LongSparseArray<>();
    private final android.graphics.Matrix pairMatrix = new android.graphics.Matrix();

    /** From one color at the left top of the shape to the other at the right bottom. */
    protected final Paint fill(int first, int second, float left, float top, float right, float bottom) {
        fill.setColor(0xFFFFFFFF);
        fill.setShader(pair(first, second, left, top, right, bottom));
        return fill;
    }

    protected final android.graphics.Shader pair(int first, int second, float left, float top, float right, float bottom) {
        final long key = (long) first << 32 | second & 0xFFFFFFFFL;
        android.graphics.LinearGradient shader = pairs.get(key);
        if (shader == null) {
            if (pairs.size() > 24) {
                pairs.clear();
            }
            pairs.put(key, shader = new android.graphics.LinearGradient(0, 0, 1, 1, first, second, android.graphics.Shader.TileMode.CLAMP));
        }
        pairMatrix.setScale(Math.max(.1f, right - left), Math.max(.1f, bottom - top));
        pairMatrix.postTranslate(left, top);
        shader.setLocalMatrix(pairMatrix);
        return shader;
    }

    /** A shape of one color with the light from above. */
    protected final Paint bright(int color, float left, float top, float right, float bottom) {
        return fill(HomeColors.lit(color), color | 0xFF000000, left, top, right, bottom);
    }

    protected static int alpha(int color, float alpha) {
        return color & 0xFFFFFF | Math.round((color >>> 24) * HomeMotion.clamp(alpha)) << 24;
    }
}
