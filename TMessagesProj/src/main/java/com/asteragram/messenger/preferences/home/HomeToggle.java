package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;

/** The switch on a tile. */
public final class HomeToggle extends View {

    static final int WIDTH_DP = 62, HEIGHT_DP = 36;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private HomeColors colors;
    private boolean checked;
    private float progress;
    private ValueAnimator animator;
    private LinearGradient green;

    public HomeToggle(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
    }

    public void setColors(HomeColors colors) {
        this.colors = colors;
        invalidate();
    }

    private float size = 1;

    /** For a tile of half the width. */
    public void setSmall() {
        size = 48f / WIDTH_DP;
        requestLayout();
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value, boolean animated) {
        if (checked == value) {
            return;
        }
        checked = value;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        final float to = value ? 1f : 0f;
        if (!animated || !HomeMotion.isAllowed()) {
            progress = to;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(progress, to);
        animator.setDuration(420);
        animator.setInterpolator(HomeMotion.SPRING_SOFT);
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(dp(WIDTH_DP * size), dp(HEIGHT_DP * size));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (colors == null) {
            return;
        }
        final float on = HomeMotion.clamp(progress);
        canvas.save();
        canvas.scale(AndroidUtilities.density * size, AndroidUtilities.density * size);
        if (LocaleController.isRTL) {
            canvas.scale(-1, 1, WIDTH_DP / 2f, 0);
        }
        rect.set(0, 0, WIDTH_DP, HEIGHT_DP);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colors.soft);
        canvas.drawRoundRect(rect, 18, 18, paint);
        if (on > 0) {
            if (green == null) {
                green = new LinearGradient(0, 0, WIDTH_DP, HEIGHT_DP, HomeColors.GREEN, HomeColors.GREEN_LIGHT, Shader.TileMode.CLAMP);
            }
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(Math.round(255 * on));
            paint.setShader(green);
            canvas.drawRoundRect(rect, 18, 18, paint);
            paint.setShader(null);
        }
        if (on < 1) {
            rect.inset(.65f, .65f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f);
            paint.setColor(HomeScene.alpha(colors.line, 1 - on));
            canvas.drawRoundRect(rect, 17.4f, 17.4f, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        final float wide = isPressed() ? 33 : 28;
        final float left = HomeMotion.mix(4, WIDTH_DP - 4 - wide, progress);
        rect.set(left, 4, left + wide, 32);
        paint.setColor(ColorUtils.blendARGB(colors.glass ? colors.ink : colors.solid, 0xFFFFFFFF, on));
        canvas.drawRoundRect(rect, 14, 14, paint);
        canvas.restore();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(checked);
    }
}
