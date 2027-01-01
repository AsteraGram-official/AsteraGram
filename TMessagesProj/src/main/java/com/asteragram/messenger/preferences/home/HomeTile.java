package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import com.asteragram.messenger.utils.ui.AsteraTileGlass;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;

/** A tile of clear glass: the name of a page, a line about it, and a drawing or a control of its own. */
@SuppressLint("ViewConstructor")
public final class HomeTile extends ViewGroup {

    /** the drawing above the text; beside it; the text above a control; one line with a picture and an arrow; a switch under the drawing */
    static final int ABOVE = 0, GHOST = 1, BESIDE = 2, CONTROL = 3, LINE = 4, SWITCH = 5;

    private static final int PAD_DP = 15;

    final HomeScene scene;
    private final int kind;
    private final int minHeightDp;
    private final View control;
    private final TextView title, subtitle;
    private final AsteraTileGlass glass = new AsteraTileGlass();
    private final RectF rect = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Bitmap picture;
    private HomeColors colors;

    // the light, from the left top of the tile
    private float lightX, lightY, touchX, touchY, touched;
    private ValueAnimator touchAnimator, pressAnimator;

    private float scrollAlpha = 1, scrollShift, scrollScale = 1, press, entrance = 1, entranceShift;

    final PageTint tint;

    HomeTile(Context context, PageTint tint, int kind, int minHeightDp, CharSequence name, CharSequence about, HomeScene scene, View control) {
        super(context);
        this.tint = tint;
        this.kind = kind;
        this.minHeightDp = minHeightDp;
        this.scene = scene;
        this.control = control;
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        setFocusable(true);
        setClickable(true);
        if (scene != null) {
            addView(scene);
        }
        title = label(context, name, 16, true);
        subtitle = TextUtils.isEmpty(about) ? null : label(context, about, 13, false);
        if (control != null) {
            addView(control);
        }
        setContentDescription(subtitle == null ? name : TextUtils.concat(name, ". ", about));
    }

    private TextView label(Context context, CharSequence value, int size, boolean bold) {
        final TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setTypeface(bold ? AndroidUtilities.bold() : AndroidUtilities.regular());
        view.setText(value);
        // the app does not take the direction of the system, see supportsRtl in the manifest
        view.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(1), 1f);
        view.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(view);
        return view;
    }

    void setPicture(Bitmap picture) {
        this.picture = picture;
        invalidate();
    }

    void setColors(HomeColors colors) {
        this.colors = colors;
        title.setTextColor(colors.ink);
        if (subtitle != null) {
            subtitle.setTextColor(colors.sub);
        }
        if (scene != null) {
            scene.setColors(colors);
        }
        if (control instanceof HomeSegment) {
            ((HomeSegment) control).setColors(colors);
        } else if (control instanceof HomeToggle) {
            ((HomeToggle) control).setColors(colors);
        }
        invalidate();
    }

    View control() {
        return control;
    }

    private boolean checked;

    /** For those who listen to the screen: the whole tile is a switch. */
    void setSwitch(boolean checked) {
        this.checked = checked;
        setSelected(false);
        sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
    }

    public float getRadius() {
        return Math.min(dp(28), getHeight() / 2f);
    }

    // size and place

    private int textHeight() {
        return title.getMeasuredHeight() + (subtitle == null ? 0 : dp(4) + subtitle.getMeasuredHeight());
    }

    private void measureText(int width) {
        final int w = MeasureSpec.makeMeasureSpec(Math.max(0, width), MeasureSpec.EXACTLY), h = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        if (kind == SWITCH) {
            // beside the switch there is little room: a long word gets smaller, it is not broken
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            float word = 0;
            for (String part : title.getText().toString().split("\\s+")) {
                word = Math.max(word, title.getPaint().measureText(part));
            }
            if (word > width && width > 0) {
                title.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(dp(11), title.getTextSize() * width / word * .98f));
            }
        }
        title.measure(w, h);
        if (subtitle != null) {
            subtitle.measure(w, h);
        }
    }

    /** The height this tile takes at this width: more than usual for a long text in some language. */
    int heightFor(int width) {
        final int pad = dp(PAD_DP);
        final int sceneHeight = scene == null ? 0 : dp(scene.heightDp);
        int need = 0;
        switch (kind) {
            case ABOVE:
                measureText(width - 2 * pad);
                need = pad + sceneHeight + dp(10) + textHeight() + pad;
                break;
            case GHOST:
                measureText(width - 2 * pad - dp(118));
                need = dp(104) + textHeight() + pad;
                break;
            case BESIDE:
                measureText(width - 2 * pad - dp(scene.heightDp) - dp(16));
                need = Math.max(sceneHeight, textHeight()) + dp(28);
                break;
            case CONTROL:
                measureText(width - 2 * pad);
                need = pad + textHeight() + dp(14) + dp(54) + dp(11);
                break;
            case SWITCH:
                measureText(width - dp(14 + 10 + 48 + 13));
                need = dp(12) + sceneHeight + dp(8) + Math.max(dp(30), textHeight()) + dp(14);
                break;
            case LINE:
                measureText(width - dp(14 + 40 + 12 + 12 + 34 + 16));
                need = textHeight() + dp(24);
                break;
        }
        return Math.max(dp(minHeightDp), need);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec), pad = dp(PAD_DP);
        heightFor(width);
        if (scene != null) {
            final int sceneWidth = kind == BESIDE ? dp(scene.heightDp) : width - 2 * pad;
            scene.measure(MeasureSpec.makeMeasureSpec(sceneWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(scene.heightDp), MeasureSpec.EXACTLY));
        }
        if (control != null) {
            control.measure(MeasureSpec.makeMeasureSpec(width - 2 * dp(11), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        setMeasuredDimension(width, MeasureSpec.getSize(heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        final int width = r - l, height = b - t, pad = dp(PAD_DP);
        final boolean mirror = LocaleController.isRTL;
        int textX = pad, textY = height - pad - textHeight();
        switch (kind) {
            case ABOVE:
                place(scene, width, pad, pad, mirror);
                break;
            case GHOST:
                place(scene, width, pad, pad, mirror);
                place(control, width, pad, pad, mirror);
                break;
            case BESIDE:
                place(scene, width, width - scene.getMeasuredWidth() - dp(16), (height - scene.getMeasuredHeight()) / 2, mirror);
                textY = (height - textHeight()) / 2;
                break;
            case CONTROL:
                textY = pad;
                place(control, width, dp(11), height - dp(11) - control.getMeasuredHeight(), mirror);
                break;
            case SWITCH:
                place(scene, width, pad, dp(12), mirror);
                textX = dp(14);
                textY = height - dp(14) - Math.max(dp(30), textHeight()) + (Math.max(dp(30), textHeight()) - textHeight()) / 2;
                place(control, width, width - dp(13) - control.getMeasuredWidth(), height - dp(14) - (Math.max(dp(30), textHeight()) + control.getMeasuredHeight()) / 2, mirror);
                break;
            case LINE:
                textX = dp(14 + 40 + 12);
                textY = (height - textHeight()) / 2;
                break;
        }
        place(title, width, textX, textY, mirror);
        if (subtitle != null) {
            place(subtitle, width, textX, textY + title.getMeasuredHeight() + dp(4), mirror);
        }
        setPivotX(width / 2f);
        setPivotY(height / 2f);
    }

    private static void place(View view, int parentWidth, int x, int y, boolean mirror) {
        final int left = mirror ? parentWidth - x - view.getMeasuredWidth() : x;
        view.layout(left, y, left + view.getMeasuredWidth(), y + view.getMeasuredHeight());
    }

    // drawing

    @Override
    protected void onDraw(Canvas canvas) {
        if (colors == null) {
            return;
        }
        rect.set(0, 0, getWidth(), getHeight());
        glass.draw(canvas, rect, getRadius(), colors.glass, colors.dark, colors.plain,
            HomeMotion.mix(lightX, touchX, touched), HomeMotion.mix(lightY, touchY, touched), colors.a, colors.b);
        if (kind == LINE) {
            final boolean mirror = LocaleController.isRTL;
            final float middle = getHeight() / 2f;
            if (picture != null) {
                final float left = mirror ? getWidth() - dp(14 + 40) : dp(14);
                rect.set(left, middle - dp(20), left + dp(40), middle + dp(20));
                canvas.drawBitmap(picture, null, rect, paint);
            }
            final float x = mirror ? dp(14 + 17) : getWidth() - dp(14 + 17);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(colors.solid);
            canvas.drawCircle(x, middle, dp(17), paint);
            paint.setColor(colors.on);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.save();
            if (mirror) {
                canvas.scale(-1, 1, x, middle);
            }
            HomeIcon.ARROW.draw(canvas, x, middle, dp(20), paint);
            canvas.restore();
            paint.setColor(0xFFFFFFFF);
        }
    }

    // motion

    /** The light stands still on the screen. */
    void setLight(float x, float y) {
        if (lightX == x && lightY == y) {
            return;
        }
        final float reach = dp(172);
        final boolean seen = isLit(lightX, lightY, reach) || isLit(x, y, reach);
        lightX = x;
        lightY = y;
        if (seen && colors != null && colors.glass) {
            invalidate();
        }
    }

    private boolean isLit(float x, float y, float reach) {
        return x > -reach && x < getWidth() + reach && y > -reach && y < getHeight() + reach;
    }

    void setScroll(float alpha, float shift, float scale) {
        if (scrollAlpha != alpha || scrollShift != shift || scrollScale != scale) {
            scrollAlpha = alpha;
            scrollShift = shift;
            scrollScale = scale;
            applyMotion();
        }
    }

    /** The page opens: the tile comes from below. */
    void setEntrance(float progress, float from) {
        entrance = progress;
        entranceShift = from;
        applyMotion();
    }

    private void applyMotion() {
        setAlpha(scrollAlpha * HomeMotion.clamp(entrance * 1.6f));
        setTranslationY(scrollShift + entranceShift * (1f - entrance));
        final float scale = scrollScale * (1f - .035f * press) * (.94f + .06f * entrance);
        setScaleX(scale);
        setScaleY(scale);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        final boolean result = super.dispatchTouchEvent(ev);
        // the light comes to the finger
        final int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (control != null && ev.getX() >= control.getLeft() && ev.getX() <= control.getRight() && ev.getY() >= control.getTop() && ev.getY() <= control.getBottom()) {
                return result;
            }
            touchX = ev.getX();
            touchY = ev.getY();
            animateTouch(1f, 160);
        } else if (action == MotionEvent.ACTION_MOVE && touched > 0) {
            touchX = ev.getX();
            touchY = ev.getY();
            invalidate();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            animateTouch(0f, 600);
        }
        return result;
    }

    private void animateTouch(float to, long duration) {
        if (touchAnimator != null) {
            touchAnimator.cancel();
        }
        if (!HomeMotion.isAllowed() || colors == null || !colors.glass || touched == to) {
            touched = 0;
            return;
        }
        touchAnimator = ValueAnimator.ofFloat(touched, to);
        touchAnimator.setDuration(duration);
        touchAnimator.setInterpolator(HomeMotion.OUT);
        touchAnimator.addUpdateListener(a -> {
            touched = (float) a.getAnimatedValue();
            invalidate();
        });
        touchAnimator.start();
    }

    @Override
    public void setPressed(boolean pressed) {
        final boolean changed = pressed != isPressed();
        super.setPressed(pressed);
        if (!changed) {
            return;
        }
        if (pressAnimator != null) {
            pressAnimator.cancel();
        }
        final float to = pressed ? 1f : 0f;
        if (!HomeMotion.isAllowed()) {
            press = to;
            applyMotion();
            return;
        }
        pressAnimator = ValueAnimator.ofFloat(press, to);
        pressAnimator.setDuration(pressed ? 140 : 480);
        pressAnimator.setInterpolator(pressed ? HomeMotion.OUT : HomeMotion.SPRING);
        pressAnimator.addUpdateListener(a -> {
            press = (float) a.getAnimatedValue();
            applyMotion();
        });
        pressAnimator.start();
    }

    /** Shows which tile a link has led to. */
    public void blink() {
        setPressed(true);
        postDelayed(() -> setPressed(false), 260);
    }

    @Override
    protected void dispatchSetPressed(boolean pressed) {
        // the switch on the tile is not pressed with it
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(kind == SWITCH ? "android.widget.Switch" : "android.widget.Button");
        if (kind == SWITCH) {
            info.setCheckable(true);
            info.setChecked(checked);
        }
    }
}
