package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import org.telegram.messenger.AndroidUtilities;

/** The main button of a page, in its colors. A tap sends a glint over it. */
@SuppressLint("ViewConstructor")
public final class PageButton extends View implements PageLive {

    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), glint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix();
    private final LinearGradient glintShader = new LinearGradient(0, 0, 1, 0, new int[] { 0x00FFFFFF, 0x73FFFFFF, 0x00FFFFFF }, null, Shader.TileMode.CLAMP);
    private HomeColors colors;
    private CharSequence title;
    private Shader shader;
    private float press, shine = -1;
    private ValueAnimator pressAnimator;

    public PageButton(Context context, CharSequence title, HomeColors colors, Runnable onTap) {
        super(context);
        this.title = title;
        this.colors = colors;
        text.setTypeface(AndroidUtilities.bold());
        text.setTextAlign(Paint.Align.CENTER);
        setContentDescription(title);
        setFocusable(true);
        setOnClickListener(v -> {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            playShine();
            onTap.run();
        });
    }

    public void setTitle(CharSequence title) {
        if (!TextUtils.equals(this.title, title)) {
            this.title = title;
            setContentDescription(title);
            invalidate();
        }
    }

    @Override
    public void setRunning(boolean running) {
    }

    @Override
    public void setColors(HomeColors colors) {
        this.colors = colors;
        shader = null;
        invalidate();
    }

    private void playShine() {
        if (!HomeMotion.isAllowed()) {
            return;
        }
        final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(900);
        animator.setInterpolator(HomeMotion.EASE);
        animator.addUpdateListener(a -> {
            shine = (float) a.getAnimatedValue();
            if (shine >= 1f) {
                shine = -1;
            }
            invalidate();
        });
        animator.start();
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
        pressAnimator.setDuration(pressed ? 120 : 460);
        pressAnimator.setInterpolator(pressed ? HomeMotion.OUT : HomeMotion.SPRING);
        pressAnimator.addUpdateListener(a -> {
            press = (float) a.getAnimatedValue();
            invalidate();
        });
        pressAnimator.start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(52 + 10));
        shader = null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float side = dpf2(12), top = dpf2(10), height = dpf2(52), r = height / 2f;
        rect.set(side, top, getWidth() - side, top + height);
        canvas.save();
        final float scale = 1f - .04f * press;
        canvas.scale(scale, scale, rect.centerX(), rect.centerY());
        if (shader == null) {
            shader = new LinearGradient(rect.left, 0, rect.right, rect.bottom, colors.a, androidx.core.graphics.ColorUtils.blendARGB(colors.a, colors.b, .62f), Shader.TileMode.CLAMP);
        }
        paint.setColor(0xFFFFFFFF);
        paint.setShader(shader);
        canvas.drawRoundRect(rect, r, r, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dpf2(1.2f));
        paint.setColor(0x4DFFFFFF);
        rect.inset(dpf2(.6f), dpf2(.6f));
        canvas.drawRoundRect(rect, r, r, paint);
        rect.inset(-dpf2(.6f), -dpf2(.6f));
        paint.setStyle(Paint.Style.FILL);
        if (shine >= 0) {
            final float wide = rect.width() * .4f;
            matrix.setScale(wide, 1);
            matrix.postTranslate(rect.left - wide + (rect.width() + wide) * shine, 0);
            glintShader.setLocalMatrix(matrix);
            glint.setShader(glintShader);
            canvas.drawRoundRect(rect, r, r, glint);
        }
        text.setTextSize(dpf2(16));
        final float room = rect.width() - dpf2(32), wide = text.measureText(title, 0, title.length());
        if (wide > room) {
            text.setTextSize(Math.max(dpf2(11), dpf2(16) * room / wide));
        }
        text.setColor(colors.onTint);
        canvas.drawText(title, 0, title.length(), rect.centerX(), rect.centerY() - (text.ascent() + text.descent()) / 2f, text);
        canvas.restore();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Button");
    }
}
