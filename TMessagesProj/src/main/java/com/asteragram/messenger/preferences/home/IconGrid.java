package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

/** The icons to choose from: a ring goes round the chosen one. */
@SuppressLint("ViewConstructor")
public final class IconGrid extends ViewGroup implements PageLive {

    public interface Listener {
        void onPick(int index);
    }

    /** the side of a picture, dp */
    public static final int SIZE = 62;

    private HomeColors colors;
    private final Listener listener;
    private int selected = -1, columns = 4;

    public IconGrid(Context context, HomeColors colors, Listener listener) {
        super(context);
        this.colors = colors;
        this.listener = listener;
        setClipChildren(false);
        setClipToPadding(false);
        setPadding(dp(8), dp(10), dp(8), dp(10));
    }

    public IconGrid add(Drawable picture, CharSequence name) {
        final int index = getChildCount();
        final Cell cell = new Cell(getContext(), picture);
        cell.setContentDescription(name);
        cell.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            listener.onPick(index);
        });
        addView(cell);
        return this;
    }

    public void setSelected(int index, boolean animated) {
        if (selected == index) {
            return;
        }
        final int before = selected;
        selected = index;
        if (getChildAt(before) != null) {
            ((Cell) getChildAt(before)).ring(0, animated);
        }
        if (getChildAt(index) != null) {
            ((Cell) getChildAt(index)).ring(1, animated);
        }
    }

    @Override
    public void setRunning(boolean running) {
    }

    @Override
    public void setColors(HomeColors colors) {
        this.colors = colors;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec), room = width - getPaddingLeft() - getPaddingRight();
        columns = Math.max(3, Math.min(8, Math.round(room / dpf2(84))));
        final int cell = room / columns, height = Math.min(cell, dp(SIZE + 24)), lines = (getChildCount() + columns - 1) / columns;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(width, getPaddingTop() + getPaddingBottom() + lines * height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            final View child = getChildAt(i);
            final int x = getPaddingLeft() + i % columns * child.getMeasuredWidth(), y = getPaddingTop() + i / columns * child.getMeasuredHeight();
            child.layout(x, y, x + child.getMeasuredWidth(), y + child.getMeasuredHeight());
        }
    }

    private final class Cell extends View {

        private final Drawable picture;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float ring, press;
        private ValueAnimator ringAnimator, pressAnimator;

        Cell(Context context, Drawable picture) {
            super(context);
            this.picture = picture;
            picture.setCallback(this);
            line.setStyle(Paint.Style.STROKE);
            setFocusable(true);
        }

        @Override
        protected boolean verifyDrawable(Drawable who) {
            return who == picture || super.verifyDrawable(who);
        }

        void ring(float to, boolean animated) {
            if (ringAnimator != null) {
                ringAnimator.cancel();
            }
            if (!animated || !HomeMotion.isAllowed()) {
                ring = to;
                invalidate();
                return;
            }
            ringAnimator = ValueAnimator.ofFloat(ring, to);
            ringAnimator.setDuration(to > 0 ? 480 : 220);
            ringAnimator.setInterpolator(to > 0 ? HomeMotion.SPRING : HomeMotion.EASE);
            ringAnimator.addUpdateListener(a -> {
                ring = (float) a.getAnimatedValue();
                invalidate();
            });
            ringAnimator.start();
        }

        @Override
        public void setPressed(boolean pressed) {
            final boolean changed = pressed != isPressed();
            super.setPressed(pressed);
            if (!changed || !HomeMotion.isAllowed()) {
                return;
            }
            if (pressAnimator != null) {
                pressAnimator.cancel();
            }
            pressAnimator = ValueAnimator.ofFloat(press, pressed ? 1 : 0);
            pressAnimator.setDuration(pressed ? 120 : 420);
            pressAnimator.setInterpolator(pressed ? HomeMotion.OUT : HomeMotion.SPRING);
            pressAnimator.addUpdateListener(a -> {
                press = (float) a.getAnimatedValue();
                invalidate();
            });
            pressAnimator.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int own = picture.getIntrinsicWidth() > 0 ? picture.getIntrinsicWidth() : dp(SIZE);
            final float side = Math.min(dpf2(SIZE), getWidth() - dpf2(12)), cx = getWidth() / 2f, cy = getHeight() / 2f;
            final float scale = side / own * (1 - .1f * ring) * (1 - .08f * press);
            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(scale, scale);
            canvas.translate(-own / 2f, -own / 2f);
            picture.setBounds(0, 0, own, own);
            picture.draw(canvas);
            canvas.restore();
            if (ring > .01f) {
                final float half = side / 2f + dpf2(1.5f) - dpf2(6) * (1 - ring);
                rect.set(cx - half, cy - half, cx + half, cy + half);
                line.setStrokeWidth(dpf2(2.4f));
                line.setColor(HomeScene.alpha(colors.ink, ring));
                final float r = half * 2 * .29f;
                canvas.drawRoundRect(rect, r, r, line);
            }
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(indexOfChild(this) == selected);
        }
    }
}
