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

import com.asteragram.messenger.utils.ui.tabs.AsteraLiquidBubble;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;

/** The themes side by side under a clear bubble: it is dragged with a finger and stretches as it goes, or comes to a tap. */
@SuppressLint("ViewConstructor")
final class HomeThemeSwitch extends ViewGroup {

    interface Delegate {
        void onThemePicked(int index, View from);
    }

    private static final int HEIGHT_DP = 54, INSET_DP = 3;
    // black, white, the blue of Telegram: the light side and the dark side of the balls
    private static final int[][] BALLS = { { 0xFF777777, 0xFF000000 }, { 0xFFFFFFFF, 0xFFD2D2D2 }, { 0xFF7CC9FF, 0xFF1F86DC } };

    private final Theme.ResourcesProvider resourcesProvider;
    private final Delegate delegate;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private HomeColors colors;
    private int selected;

    // the spring of the bubble, in pixels from the first place
    private float x = -1, velocity, target;
    private float press, pressTarget;
    private long lastFrame;

    private boolean tracking, dragging;
    private float downX, downY, startX;

    HomeThemeSwitch(Context context, CharSequence[] titles, Theme.ResourcesProvider resourcesProvider, Delegate delegate) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.delegate = delegate;
        setWillNotDraw(false);
        setClipChildren(false);
        for (int i = 0; i < titles.length; i++) {
            addView(new Item(context, i, titles[i]));
        }
    }

    void setColors(HomeColors colors) {
        this.colors = colors;
        invalidate();
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).invalidate();
        }
    }

    void setSelected(int index, boolean animated) {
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
        final int width = MeasureSpec.getSize(widthMeasureSpec), height = dp(HEIGHT_DP);
        final int cell = Math.max(0, (width - 2 * dp(INSET_DP)) / Math.max(1, getChildCount()));
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(width, height);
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

    @Override
    protected void onDraw(Canvas canvas) {
        if (colors == null) {
            return;
        }
        rect.set(0, 0, getWidth(), getHeight());
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colors.soft);
        canvas.drawRoundRect(rect, getHeight() / 2f, getHeight() / 2f, paint);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (colors == null || getChildCount() == 0) {
            return;
        }
        step();
        final float inset = dp(INSET_DP);
        rect.set(inset + x, inset, inset + x + cell(), getHeight() - inset);
        final float stretch = Math.min(.28f, Math.abs(velocity) / AndroidUtilities.density / 3600f);
        canvas.save();
        canvas.scale(1 + stretch + press * .06f, 1 - stretch * .55f + press * .12f, rect.centerX(), rect.centerY());
        if (colors.glass) {
            AsteraLiquidBubble.draw(canvas, rect, 1f, resourcesProvider);
        } else {
            final float width = dpf2(1.6f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            paint.setColor(colors.solid);
            rect.inset(width / 2f, width / 2f);
            canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint);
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
        delegate.onThemePicked(index, getChildAt(index));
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
            final float size = dpf2(20), gap = dpf2(7);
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
            canvas.save();
            canvas.translate(mirror ? left + width + gap : left, middle - size / 2f);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, ball);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dpf2(1));
            paint.setColor(0x59808080);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
            canvas.restore();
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
