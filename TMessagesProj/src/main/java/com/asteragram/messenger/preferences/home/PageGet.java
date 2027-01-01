package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;

/** The button of a plugin in the catalog: a bright pill, a ring while the plugin is on its way, a quiet pill when it is here. */
@SuppressLint("ViewConstructor")
public final class PageGet extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private HomeColors colors;
    private Shader shader;
    private CharSequence title = "", last = "";
    private boolean quiet, busy;
    private float calm, ring, change = 1, press;
    private ValueAnimator animator, pressAnimator;

    public PageGet(Context context) {
        super(context);
        text.setTypeface(AndroidUtilities.bold());
        text.setTextSize(dpf2(14));
        setFocusable(true);
    }

    public void setColors(HomeColors colors) {
        this.colors = colors;
        shader = null;
        invalidate();
    }

    public void setOnPress(Runnable action) {
        setOnClickListener(v -> {
            if (!busy) {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                action.run();
            }
        });
    }

    /** @param quiet the plugin is installed already */
    public void set(CharSequence title, boolean quiet, boolean busy, boolean animated) {
        if (this.title.toString().contentEquals(title) && this.quiet == quiet && this.busy == busy) {
            return;
        }
        last = this.title;
        final float calmFrom = calm, ringFrom = ring, calmTo = quiet ? 1 : 0, ringTo = busy ? 1 : 0;
        final boolean other = !this.title.toString().contentEquals(title);
        this.title = title;
        this.quiet = quiet;
        this.busy = busy;
        setContentDescription(title);
        if (other) {
            requestLayout();
        }
        if (animator != null) {
            animator.cancel();
        }
        if (!animated || !HomeMotion.isAllowed()) {
            calm = calmTo;
            ring = ringTo;
            change = 1;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(460);
        animator.setInterpolator(HomeMotion.SPRING_SOFT);
        animator.addUpdateListener(a -> {
            final float t = (float) a.getAnimatedValue();
            calm = HomeMotion.mix(calmFrom, calmTo, t);
            ring = HomeMotion.mix(ringFrom, ringTo, t);
            change = other ? t : 1;
            invalidate();
        });
        animator.start();
    }

    @Override
    public void setPressed(boolean pressed) {
        final boolean changed = pressed != isPressed();
        super.setPressed(pressed);
        if (!changed || busy || !HomeMotion.isAllowed()) {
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
        setMeasuredDimension(Math.max(dp(96), (int) Math.ceil(text.measureText(title, 0, title.length()) + dpf2(28))), dp(40));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (colors == null) {
            return;
        }
        final float w = getWidth(), h = getHeight(), still = HomeMotion.clamp(calm), round = HomeMotion.clamp(ring), scale = 1f - .1f * press;
        canvas.save();
        canvas.scale(scale, scale, w / 2f, h / 2f);
        final float half = HomeMotion.mix(w / 2f, h / 2f, ring);
        rect.set(w / 2f - half, 0, w / 2f + half, h);
        final float r = h / 2f, soft = Math.max(still, round);
        paint.setStyle(Paint.Style.FILL);
        if (soft > 0) {
            paint.setShader(null);
            paint.setColor(HomeScene.alpha(colors.soft, soft));
            canvas.drawRoundRect(rect, r, r, paint);
            final float line = dpf2(1.1f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(line);
            paint.setColor(HomeScene.alpha(colors.line, soft));
            rect.inset(line / 2, line / 2);
            canvas.drawRoundRect(rect, r, r, paint);
            rect.inset(-line / 2, -line / 2);
            paint.setStyle(Paint.Style.FILL);
        }
        if (soft < 1) {
            if (shader == null) {
                shader = colors.gradient(0, 0, w, h);
            }
            paint.setColor(0xFFFFFFFF);
            paint.setShader(shader);
            paint.setAlpha(Math.round(255 * (1 - soft)));
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setShader(null);
        }
        if (round > 0) {
            final long now = SystemClock.uptimeMillis();
            final float in = dpf2(9);
            rect.set(w / 2f - r + in, in, w / 2f + r - in, h - in);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(dpf2(2.6f));
            paint.setColor(HomeScene.alpha(colors.a, round));
            canvas.drawArc(rect, now % 1100 / 1100f * 360f, 90 + 90 * (float) Math.sin(now % 1700 / 1700f * Math.PI * 2), false, paint);
            paint.setStyle(Paint.Style.FILL);
            postInvalidateOnAnimation();
        }
        final float shown = HomeMotion.clamp(change);
        final int ink = ColorUtils.blendARGB(colors.onTint, colors.ink, still);
        for (int i = 0; i < 2; i++) {
            final CharSequence value = i == 0 ? last : title;
            final float alpha = (i == 0 ? 1 - shown : shown) * (1 - round);
            if (alpha <= 0 || value.length() == 0) {
                continue;
            }
            text.setColor(HomeScene.alpha(ink, alpha));
            canvas.drawText(value, 0, value.length(), (w - text.measureText(value, 0, value.length())) / 2f, h / 2f - (text.ascent() + text.descent()) / 2f, text);
        }
        canvas.restore();
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return "android.widget.Button";
    }
}
