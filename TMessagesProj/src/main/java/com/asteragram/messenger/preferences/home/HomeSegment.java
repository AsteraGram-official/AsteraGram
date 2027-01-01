package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

import com.asteragram.messenger.utils.ui.tabs.AsteraBubbleLens;
import com.asteragram.messenger.utils.ui.tabs.AsteraLiquidBubble;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;

/**
 * A few choices side by side under a clear bubble: it is dragged with a finger and stretches as it goes, or comes to a tap.
 * In the hand it grows over the edges, a drop of glass with the words in it.
 */
@SuppressLint("ViewConstructor")
public final class HomeSegment extends ViewGroup implements PageLive {

    public interface Delegate {
        void onPicked(int index, View from);
    }

    private static final int INSET_DP = 3;
    // black, white, the blue of Telegram: the light side and the dark side of the balls
    private static final int[][] BALLS = { { 0xFF777777, 0xFF000000 }, { 0xFFFFFFFF, 0xFFD2D2D2 }, { 0xFF7CC9FF, 0xFF1F86DC } };

    private final Theme.ResourcesProvider resourcesProvider;
    private final Delegate delegate;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF(), bubble = new RectF();
    private final AsteraBubbleLens lens = new AsteraBubbleLens();
    private final int heightDp;
    private final boolean balls;
    private HomeColors colors;
    private int selected;

    // the spring of the bubble, in pixels from the first place
    private float x = -1, velocity, target;
    private float press, pressTarget;
    private long lastFrame;

    private boolean tracking, dragging;
    private float downX, downY, startX;

    /** @param balls the little balls of the three themes before the words */
    public HomeSegment(Context context, CharSequence[] titles, boolean balls, int heightDp, Theme.ResourcesProvider resourcesProvider, Delegate delegate) {
        super(context);
        this.balls = balls;
        this.heightDp = heightDp;
        this.resourcesProvider = resourcesProvider;
        this.delegate = delegate;
        setWillNotDraw(false);
        setClipChildren(false);
        for (int i = 0; i < titles.length; i++) {
            addView(new Item(context, i, titles[i]));
        }
    }

    @Override
    public void setRunning(boolean running) {
    }

    @Override
    public void setColors(HomeColors colors) {
        this.colors = colors;
        invalidate();
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).invalidate();
        }
    }

    public int getSelected() {
        return selected;
    }

    public void setSelected(int index, boolean animated) {
        selected = index;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).setSelected(i == index);
        }
        if (!tracking) {
            moveTo(index * cell(), animated);
        }
    }

    private float cell() {
        return Math.max(0, (getWidth() - 2f * dp(INSET_DP)) / Math.max(1, getChildCount()));
    }

    /** The place of an item: the languages from right to left have the first one at the right. */
    private int placeOf(int index) {
        return LocaleController.isRTL ? getChildCount() - 1 - index : index;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec), height = dp(heightDp);
        final int cell = Math.max(0, (width - 2 * dp(INSET_DP)) / Math.max(1, getChildCount()));
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        lens.reset();
        tracking = false;
        press = pressTarget = 0;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        final float cell = cell();
        for (int i = 0; i < getChildCount(); i++) {
            final int left = Math.round(dp(INSET_DP) + placeOf(i) * cell);
            getChildAt(i).layout(left, 0, left + getChildAt(i).getMeasuredWidth(), b - t);
        }
        if (changed || x < 0) {
            x = target = placeOf(selected) * cell;
            velocity = 0;
        }
    }

    private void moveTo(float indexed, boolean animated) {
        final float cell = cell();
        target = cell <= 0 ? 0 : placeOf(Math.round(indexed / cell)) * cell;
        if (!animated || !HomeMotion.isAllowed()) {
            x = target;
            velocity = 0;
            press = pressTarget = 0;
        }
        invalidate();
    }

    private void step() {
        final long now = SystemClock.uptimeMillis();
        final float dt = lastFrame == 0 ? .016f : Math.min(.032f, (now - lastFrame) / 1000f);
        lastFrame = now;
        for (int i = 0; i < 4; i++) {
            final float h = dt / 4;
            velocity += ((target - x) * 420 - velocity * 26) * h;
            x += velocity * h;
        }
        press += (pressTarget - press) * Math.min(1f, dt * 16);
        if (Math.abs(target - x) < .5f && Math.abs(velocity) < 4 && Math.abs(pressTarget - press) < .01f) {
            x = target;
            velocity = 0;
            press = pressTarget;
            lastFrame = 0;
        } else {
            postInvalidateOnAnimation();
        }
    }

    private void drawContent(Canvas canvas) {
        rect.set(0, 0, getWidth(), getHeight());
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colors.soft);
        canvas.drawRoundRect(rect, getHeight() / 2f, getHeight() / 2f, paint);
        super.dispatchDraw(canvas);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (colors == null || getChildCount() == 0) {
            return;
        }
        step();
        final float inset = dp(INSET_DP);
        if (colors.glass && lens.isActive()) {
            bubble.set(inset + x, inset, inset + x + cell(), getHeight() - inset);
            if (lens.step(bubble.centerX())) {
                postInvalidateOnAnimation();
            }
        }
        if (colors.glass && lens.isActive()) {
            // in the hand: a clear drop over the edges, the words under it are seen closer
            lens.shape(bubble, 0, getHeight(), dp(5));
            lens.draw(canvas, bubble, this::drawContent, resourcesProvider);
            return;
        }
        drawContent(canvas);
        bubble.set(inset + x, inset, inset + x + cell(), getHeight() - inset);
        final float stretch = Math.min(.28f, Math.abs(velocity) / AndroidUtilities.density / 3600f);
        canvas.save();
        canvas.scale(1 + stretch + press * .06f, 1 - stretch * .55f + press * .12f, bubble.centerX(), bubble.centerY());
        if (colors.glass) {
            AsteraLiquidBubble.draw(canvas, bubble, 1f, resourcesProvider);
        } else {
            final float width = dpf2(1.6f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            paint.setColor(colors.solid);
            bubble.inset(width / 2f, width / 2f);
            canvas.drawRoundRect(bubble, bubble.height() / 2f, bubble.height() / 2f, paint);
        }
        canvas.restore();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        return true;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                tracking = true;
                dragging = false;
                downX = ev.getX();
                downY = ev.getY();
                startX = target;
                pressTarget = HomeMotion.isAllowed() ? 1 : 0;
                lens.setLifted(pressTarget > 0);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!tracking) {
                    return false;
                }
                final float dx = ev.getX() - downX;
                if (!dragging && Math.abs(dx) > ViewConfiguration.get(getContext()).getScaledTouchSlop() && Math.abs(dx) > Math.abs(ev.getY() - downY)) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) {
                    final float cell = cell(), edge = dp(6);
                    final int before = Math.round(target / cell);
                    target = Math.max(-edge, Math.min(cell * (getChildCount() - 1) + edge, startX + dx));
                    if (Math.round(target / cell) != before) {
                        haptic();
                    }
                    if (!HomeMotion.isAllowed()) {
                        x = target;
                    }
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (tracking) {
                    release();
                    final float cell = cell();
                    final int place = Math.round(dragging ? target / cell : (ev.getX() - dp(INSET_DP)) / cell - .5f);
                    pick(placeOf(Math.max(0, Math.min(getChildCount() - 1, place))));
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                release();
                moveTo(selected * cell(), true);
                return true;
        }
        return false;
    }

    private void release() {
        tracking = false;
        pressTarget = 0;
        lens.setLifted(false);
        invalidate();
    }

    private void pick(int index) {
        moveTo(index * cell(), true);
        if (index == selected) {
            return;
        }
        if (!dragging) {
            haptic();
        }
        setSelected(index, true);
        delegate.onPicked(index, getChildAt(index));
    }

    private void haptic() {
        try {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        } catch (Exception ignore) {
        }
    }

    private final class Item extends View {

        private final int index;
        private final CharSequence title;
        private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ball = new Paint(Paint.ANTI_ALIAS_FLAG);

        Item(Context context, int index, CharSequence title) {
            super(context);
            this.index = index;
            this.title = title;
            final int[] sides = BALLS[index % BALLS.length];
            final float size = dpf2(20);
            ball.setShader(new RadialGradient(size * .35f, size * .28f, size * .75f, sides, null, Shader.TileMode.CLAMP));
            text.setTypeface(AndroidUtilities.bold());
            setContentDescription(title);
            setSelected(index == selected);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (colors == null) {
                return;
            }
            final float size = balls ? dpf2(20) : 0, gap = balls ? dpf2(7) : 0;
            final float space = getWidth() - dp(12) - size - gap;
            // a long name in some language gets smaller, not cut
            float textSize = dpf2(14);
            text.setTextSize(textSize);
            final float full = text.measureText(title, 0, title.length());
            if (full > space && full > 0) {
                textSize = Math.max(dpf2(9), textSize * space / full);
                text.setTextSize(textSize);
            }
            final float width = text.measureText(title, 0, title.length());
            final boolean mirror = LocaleController.isRTL;
            final float left = (getWidth() - size - gap - width) / 2f, middle = getHeight() / 2f;
            if (balls) {
                canvas.save();
                canvas.translate(mirror ? left + width + gap : left, middle - size / 2f);
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, ball);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dpf2(1));
                paint.setColor(0x59808080);
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
                canvas.restore();
            }
            text.setColor(colors.ink);
            canvas.drawText(title, 0, title.length(), mirror ? left : left + size + gap, middle - (text.ascent() + text.descent()) / 2f, text);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(index == selected);
            info.setClickable(true);
            info.addAction(AccessibilityNodeInfo.ACTION_CLICK);
        }

        @Override
        public boolean performAccessibilityAction(int action, android.os.Bundle arguments) {
            if (action == AccessibilityNodeInfo.ACTION_CLICK) {
                pick(index);
                return true;
            }
            return super.performAccessibilityAction(action, arguments);
        }
    }
}
