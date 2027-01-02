package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.core.graphics.ColorUtils;

/** A small button with an icon on a card. */
@SuppressLint("ViewConstructor")
public final class PageTool extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final PageIcon icon;
    private HomeColors colors;
    private float on, press;
    private boolean active;
    private ValueAnimator onAnimator, pressAnimator;

    public PageTool(Context context, PageIcon icon, CharSequence name, OnClickListener listener) {
        super(context);
        this.icon = icon;
        setContentDescription(name);
        setFocusable(true);
        setOnClickListener(v -> {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            listener.onClick(v);
        });
    }

    public void setColors(HomeColors colors) {
        this.colors = colors;
        invalidate();
    }

    public void setActive(boolean value, boolean animated) {
        if (active == value) {
            return;
        }
        active = value;
        setSelected(value);
        if (onAnimator != null) {
            onAnimator.cancel();
        }
        if (!animated || !HomeMotion.isAllowed()) {
            on = value ? 1 : 0;
            invalidate();
            return;
        }
        onAnimator = ValueAnimator.ofFloat(on, value ? 1 : 0);
        onAnimator.setDuration(300);
        onAnimator.setInterpolator(HomeMotion.EASE);
        onAnimator.addUpdateListener(a -> {
            on = (float) a.getAnimatedValue();
            invalidate();
        });
        onAnimator.start();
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
        pressAnimator.setDuration(pressed ? 110 : 460);
        pressAnimator.setInterpolator(pressed ? HomeMotion.OUT : HomeMotion.SPRING);
        pressAnimator.addUpdateListener(a -> {
            press = (float) a.getAnimatedValue();
            invalidate();
        });
        pressAnimator.start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(dp(40), dp(40));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (colors == null) {
            return;
        }
        final float w = getWidth(), h = getHeight(), r = dpf2(14), scale = 1f - .16f * press;
        canvas.save();
        canvas.scale(scale, scale, w / 2f, h / 2f);
        rect.set(0, 0, w, h);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colors.soft);
        canvas.drawRoundRect(rect, r, r, paint);
        if (on > 0) {
            paint.setColor(HomeScene.alpha(colors.a, on));
            canvas.drawRoundRect(rect, r, r, paint);
        }
        final int still = icon == PageIcon.BIN ? HomeColors.RED : colors.ink;
        paint.setColor(ColorUtils.blendARGB(still, colors.onTint, on));
        icon.draw(canvas, w / 2f, h / 2f, dpf2(20), paint);
        canvas.restore();
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return "android.widget.Button";
    }
}
