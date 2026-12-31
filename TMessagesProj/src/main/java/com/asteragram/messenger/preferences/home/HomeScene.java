package com.asteragram.messenger.preferences.home;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;

/**
 * The drawing on a tile: what the page behind the tile is about. It is still, and moves for a moment when its turn comes,
 * see {@link HomeTilesLayout}. Drawn in dp.
 */
@SuppressLint("ViewConstructor")
abstract class HomeScene extends View {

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

    void setColors(HomeColors colors) {
        this.colors = colors;
        invalidate();
    }

    /** The settings may have changed on another page. */
    void refresh() {
    }

    /** Whether the drawing is on the screen of a page which is open. */
    void setRunning(boolean value) {
        if (running == value) {
            return;
        }
        running = value;
        if (!value) {
            startedAt = 0;
        }
        invalidate();
    }

    final boolean isRunning() {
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
        if (colors == null || getWidth() == 0) {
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
        canvas.save();
        if (width < minWidthDp) {
            scale *= width / minWidthDp;
            width = minWidthDp;
        }
        canvas.scale(scale, scale);
        render(canvas, width, time, endless && running ? now : 0);
        canvas.restore();
        if (time >= 0) {
            postInvalidateOnAnimation();
        } else if (endless && running) {
            // slow moves: 60 frames are enough on a screen of 120
            postInvalidateDelayed(16);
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

    protected static int alpha(int color, float alpha) {
        return color & 0xFFFFFF | Math.round((color >>> 24) * HomeMotion.clamp(alpha)) << 24;
    }
}
