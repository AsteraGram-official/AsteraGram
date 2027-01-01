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
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;

/** Words in pills, one or several of them chosen. They go to the next line when there is no room. */
@SuppressLint("ViewConstructor")
public final class PageChips extends ViewGroup implements PageLive {

    public interface Listener {
        void onChip(int index, View chip);
    }

    private static final int GAP_DP = 8, HEIGHT_DP = 40;

    private final Listener listener;
    private HomeColors colors;
    private boolean single;

    public PageChips(Context context, HomeColors colors, Listener listener) {
        super(context);
        this.colors = colors;
        this.listener = listener;
        setClipChildren(false);
        setClipToPadding(false);
        setPadding(dp(15), dp(12), dp(15), dp(15));
    }

    public PageChips add(CharSequence title, PageIcon icon) {
        addView(new Chip(getContext(), getChildCount(), title, icon));
        return this;
    }

    public PageChips add(CharSequence title) {
        return add(title, null);
    }

    /** All in one line which is as wide as they need, see {@link PageStrip}. */
    PageChips single() {
        single = true;
        setPadding(0, 0, 0, 0);
        return this;
    }

    public View chip(int index) {
        return getChildAt(index);
    }

    /** One of them. */
    public void setSelected(int index, boolean animated) {
        for (int i = 0; i < getChildCount(); i++) {
            ((Chip) getChildAt(i)).choose(i == index, animated);
        }
    }

    public void setSelected(int index, boolean selected, boolean animated) {
        ((Chip) getChildAt(index)).choose(selected, animated);
    }

    @Override
    public void setRunning(boolean running) {
    }

    @Override
    public void setColors(HomeColors colors) {
        this.colors = colors;
        for (int i = 0; i < getChildCount(); i++) {
            final Chip chip = (Chip) getChildAt(i);
            chip.shader = null;
            chip.invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (single) {
            int wide = 0;
            for (int i = 0; i < getChildCount(); i++) {
                final View chip = getChildAt(i);
                chip.measure(MeasureSpec.makeMeasureSpec(dp(280), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(HEIGHT_DP), MeasureSpec.EXACTLY));
                wide += chip.getMeasuredWidth() + (i > 0 ? dp(GAP_DP) : 0);
            }
            setMeasuredDimension(Math.max(wide, getSuggestedMinimumWidth()), dp(HEIGHT_DP));
            return;
        }
        final int width = MeasureSpec.getSize(widthMeasureSpec), room = width - getPaddingLeft() - getPaddingRight(), gap = dp(GAP_DP);
        int x = 0, lines = getChildCount() == 0 ? 0 : 1;
        for (int i = 0; i < getChildCount(); i++) {
            final View chip = getChildAt(i);
            chip.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(HEIGHT_DP), MeasureSpec.EXACTLY));
            if (x > 0 && x + chip.getMeasuredWidth() > room) {
                x = 0;
                lines++;
            }
            x += chip.getMeasuredWidth() + gap;
        }
        setMeasuredDimension(width, getPaddingTop() + getPaddingBottom() + lines * dp(HEIGHT_DP) + Math.max(0, lines - 1) * gap);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        final int width = r - l, room = width - getPaddingLeft() - getPaddingRight(), gap = dp(GAP_DP);
        int x = 0, y = getPaddingTop();
        for (int i = 0; i < getChildCount(); i++) {
            final View chip = getChildAt(i);
            if (!single && x > 0 && x + chip.getMeasuredWidth() > room) {
                x = 0;
                y += dp(HEIGHT_DP) + gap;
            }
            final int left = LocaleController.isRTL ? width - getPaddingRight() - x - chip.getMeasuredWidth() : getPaddingLeft() + x;
            chip.layout(left, y, left + chip.getMeasuredWidth(), y + chip.getMeasuredHeight());
            x += chip.getMeasuredWidth() + gap;
        }
    }

    private final class Chip extends View {

        private final int index;
        private final CharSequence title;
        private final PageIcon icon;
        private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private Shader shader;
        private boolean chosen;
        private float shown, press;
        private ValueAnimator animator, pressAnimator;

        Chip(Context context, int index, CharSequence title, PageIcon icon) {
            super(context);
            this.index = index;
            this.title = title;
            this.icon = icon;
            text.setTypeface(AndroidUtilities.bold());
            text.setTextSize(dpf2(14));
            setContentDescription(title);
            setFocusable(true);
            setOnClickListener(v -> {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                listener.onChip(index, this);
            });
        }

        void choose(boolean value, boolean animated) {
            if (chosen == value) {
                return;
            }
            chosen = value;
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            if (!animated || !HomeMotion.isAllowed()) {
                shown = value ? 1 : 0;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(shown, value ? 1 : 0);
            animator.setDuration(260);
            animator.setInterpolator(HomeMotion.EASE);
            animator.addUpdateListener(a -> {
                shown = (float) a.getAnimatedValue();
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
            pressAnimator.setDuration(pressed ? 110 : 460);
            pressAnimator.setInterpolator(pressed ? HomeMotion.OUT : HomeMotion.SPRING);
            pressAnimator.addUpdateListener(a -> {
                press = (float) a.getAnimatedValue();
                setScaleX(1f - .1f * press);
                setScaleY(1f - .1f * press);
            });
            pressAnimator.start();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int wanted = (int) Math.ceil(text.measureText(title, 0, title.length()) + dpf2(30 + (icon == null ? 0 : 24)));
            setMeasuredDimension(Math.min(wanted, MeasureSpec.getSize(widthMeasureSpec)), MeasureSpec.getSize(heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight(), r = h / 2f;
            rect.set(0, 0, w, h);
            paint.setStyle(Paint.Style.FILL);
            if (shown < 1) {
                paint.setShader(null);
                paint.setColor(HomeScene.alpha(colors.soft, 1 - shown));
                canvas.drawRoundRect(rect, r, r, paint);
                final float width = dpf2(1.1f);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(width);
                paint.setColor(HomeScene.alpha(colors.line, 1 - shown));
                rect.inset(width / 2, width / 2);
                canvas.drawRoundRect(rect, r, r, paint);
                rect.inset(-width / 2, -width / 2);
                paint.setStyle(Paint.Style.FILL);
            }
            if (shown > 0) {
                if (shader == null) {
                    shader = colors.gradient(0, 0, w, h);
                }
                paint.setColor(0xFFFFFFFF);
                paint.setAlpha(Math.round(255 * shown));
                paint.setShader(shader);
                canvas.drawRoundRect(rect, r, r, paint);
                paint.setShader(null);
            }
            final int ink = ColorUtils.blendARGB(colors.ink, colors.onTint, shown);
            float x = dpf2(15), room = w - dpf2(30);
            if (icon != null) {
                paint.setColor(ColorUtils.blendARGB(colors.readable(icon.color, .15f), colors.onTint, shown));
                canvas.save();
                final float size = dpf2(18), cx = LocaleController.isRTL ? w - x - size / 2 : x + size / 2;
                icon.draw(canvas, cx, h / 2f, size, paint);
                canvas.restore();
                x += size + dpf2(6);
                room -= size + dpf2(6);
            }
            text.setColor(ink);
            final CharSequence shownTitle = text.measureText(title, 0, title.length()) > room + 1 ? TextUtils.ellipsize(title, text, room, TextUtils.TruncateAt.END) : title;
            final float left = LocaleController.isRTL ? w - x - text.measureText(shownTitle, 0, shownTitle.length()) : x;
            canvas.drawText(shownTitle, 0, shownTitle.length(), left, h / 2f - (text.ascent() + text.descent()) / 2f, text);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.CheckBox");
            info.setCheckable(true);
            info.setChecked(chosen);
        }
    }
}
