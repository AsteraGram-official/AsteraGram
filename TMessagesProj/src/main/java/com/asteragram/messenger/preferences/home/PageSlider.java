package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;

/** A slider with a name and its value over it, or two words under its ends. The knob turns to clear glass in the hand. */
@SuppressLint("ViewConstructor")
public final class PageSlider extends View implements PageLive {

    public interface Listener {
        /** @param done the finger is off */
        void onValue(int value, boolean done);
    }

    public interface Format {
        CharSequence get(int value);
    }

    private final int min, max;
    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private HomeColors colors;
    private CharSequence title, first, last;
    private Format format = String::valueOf;
    private int value;

    private float place = -1, velocity, press;
    private long lastFrame;
    private boolean tracking, dragging;
    private float downX, downY;
    private Shader shader;

    public PageSlider(Context context, int min, int max, int value, HomeColors colors, Listener listener) {
        super(context);
        this.min = min;
        this.max = max;
        this.colors = colors;
        this.listener = listener;
        this.value = Math.max(min, Math.min(max, value));
        setFocusable(true);
    }

    public PageSlider title(CharSequence title) {
        this.title = title;
        setContentDescription(title);
        return this;
    }

    public PageSlider format(Format format) {
        this.format = format;
        return this;
    }

    public PageSlider ends(CharSequence first, CharSequence last) {
        this.first = first;
        this.last = last;
        return this;
    }

    public void setValue(int value) {
        if (this.value != value && !tracking) {
            this.value = Math.max(min, Math.min(max, value));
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

    private float trackTop() {
        return title == null ? dpf2(4) : dpf2(38);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.round(trackTop()) + dp(44) + dp(first == null ? 8 : 26));
        shader = null;
    }

    private boolean step(float target) {
        final long now = SystemClock.uptimeMillis();
        final float dt = lastFrame == 0 ? .016f : Math.min(.032f, (now - lastFrame) / 1000f);
        if (place < 0 || !HomeMotion.isAllowed()) {
            place = target;
            velocity = 0;
            press = tracking ? 1 : 0;
            return false;
        }
        lastFrame = now;
        for (int i = 0; i < 4; i++) {
            final float h = dt / 4;
            velocity += ((target - place) * 620 - velocity * 40) * h;
            place += velocity * h;
        }
        press += ((tracking ? 1 : 0) - press) * Math.min(1f, dt * 16);
        if (Math.abs(target - place) < .0008f && Math.abs(velocity) < .01f && Math.abs(press - (tracking ? 1 : 0)) < .01f) {
            place = target;
            velocity = 0;
            press = tracking ? 1 : 0;
            lastFrame = 0;
            return false;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (step((value - min) / (float) (max - min))) {
            postInvalidateOnAnimation();
        }
        final boolean mirror = LocaleController.isRTL;
        final float side = dpf2(15), width = getWidth(), middle = trackTop() + dpf2(22);
        if (title != null) {
            text.setTypeface(AndroidUtilities.bold());
            text.setTextSize(dpf2(15));
            text.setColor(colors.ink);
            final CharSequence shown = format.get(value);
            final float y = dpf2(25);
            canvas.drawText(title, 0, title.length(), mirror ? width - side - text.measureText(title, 0, title.length()) : side, y, text);
            text.setTypeface(AndroidUtilities.regular());
            text.setColor(colors.sub);
            canvas.drawText(shown, 0, shown.length(), mirror ? side : width - side - text.measureText(shown, 0, shown.length()), y, text);
        }
        if (first != null) {
            text.setTypeface(AndroidUtilities.regular());
            text.setTextSize(dpf2(13));
            text.setColor(colors.sub);
            final float y = middle + dpf2(34);
            final CharSequence left = mirror ? last : first, right = mirror ? first : last;
            canvas.drawText(left, 0, left.length(), side, y, text);
            canvas.drawText(right, 0, right.length(), width - side - text.measureText(right, 0, right.length()), y, text);
        }

        canvas.save();
        if (mirror) {
            canvas.scale(-1, 1, width / 2f, 0);
        }
        final float knob = dpf2(17), from = side + knob, to = width - side - knob;
        final float x = HomeMotion.mix(from, to, HomeMotion.clamp(place));
        final float half = dpf2(4);
        rect.set(side, middle - half, width - side, middle + half);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(colors.soft);
        canvas.drawRoundRect(rect, half, half, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dpf2(1));
        paint.setColor(HomeScene.alpha(colors.line, .7f));
        rect.inset(dpf2(.5f), dpf2(.5f));
        canvas.drawRoundRect(rect, half, half, paint);
        paint.setStyle(Paint.Style.FILL);
        if (shader == null) {
            shader = new LinearGradient(side, 0, width - side, 0, colors.a, colors.b, Shader.TileMode.CLAMP);
        }
        rect.set(side, middle - half, x, middle + half);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(shader);
        canvas.drawRoundRect(rect, half, half, paint);
        paint.setShader(null);

        // the knob: white with a dot of the page's color, clear glass in the hand; it stretches as it goes
        final float pull = Math.min(.3f, Math.abs(velocity) / 14f);
        canvas.save();
        canvas.translate(x, middle);
        canvas.scale(1 + pull + .26f * press, 1 - pull * .4f + .13f * press);
        paint.setColor(HomeScene.alpha(0xFFFFFFFF, 1 - .88f * press));
        paint.setShadowLayer(dpf2(5), 0, dpf2(2), 0x52000000);
        if (press < .98f) {
            canvas.drawCircle(0, 0, knob, paint);
        }
        paint.clearShadowLayer();
        if (press > 0) {
            paint.setColor(HomeScene.alpha(colors.a, .30f * press));
            canvas.drawCircle(0, 0, knob, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dpf2(1.8f));
            paint.setColor(HomeScene.alpha(colors.a, press));
            canvas.drawCircle(0, 0, knob - dpf2(.9f), paint);
            paint.setColor(HomeScene.alpha(0xB3FFFFFF, press));
            paint.setStrokeWidth(dpf2(1.3f));
            rect.set(-knob + dpf2(4), -knob + dpf2(4), knob - dpf2(4), knob - dpf2(4));
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawArc(rect, 200, 75, false, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        paint.setColor(HomeScene.alpha(colors.a, 1 - press));
        canvas.drawCircle(0, 0, dpf2(5), paint);
        canvas.restore();
        canvas.restore();
    }

    private void moveTo(float touch, boolean done) {
        final float side = dpf2(15 + 17);
        float part = HomeMotion.clamp((touch - side) / Math.max(1f, getWidth() - 2 * side));
        if (LocaleController.isRTL) {
            part = 1 - part;
        }
        change(Math.round(min + part * (max - min)), done);
    }

    private void change(int next, boolean done) {
        final boolean other = next != value;
        value = next;
        if (other && max - min <= 20) {
            try {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            } catch (Exception ignore) {
            }
        }
        if (other || done) {
            listener.onValue(value, done);
        }
        invalidate();
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (ev.getY() < trackTop() - dp(4)) {
                    return false;
                }
                tracking = true;
                dragging = false;
                downX = ev.getX();
                downY = ev.getY();
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!tracking) {
                    return false;
                }
                if (!dragging) {
                    final float dx = Math.abs(ev.getX() - downX), dy = Math.abs(ev.getY() - downY);
                    final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                    if (dx > slop * .5f && dx > dy) {
                        dragging = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }
                if (dragging) {
                    moveTo(ev.getX(), false);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (tracking) {
                    tracking = false;
                    moveTo(ev.getX(), true);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (tracking) {
                    tracking = false;
                    if (dragging) {
                        listener.onValue(value, true);
                    }
                    invalidate();
                }
                return true;
        }
        return false;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setText(format.get(value));
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            final int by = Math.max(1, (max - min) / 20);
            change(Math.max(min, Math.min(max, value + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? by : -by))), true);
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }
}
