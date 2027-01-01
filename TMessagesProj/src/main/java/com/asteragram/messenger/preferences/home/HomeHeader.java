package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

/**
 * The icon, the name and the version over the list. As the page is scrolled they go into a small glass capsule beside the
 * back button. The icon leans after the finger; a tap sends the plane off on a round and looks for an update.
 */
@SuppressLint("ViewConstructor")
public final class HomeHeader extends View implements Theme.Colorable {

    public interface Shape {
        /** The outline of an icon of this size in dp. */
        Path get(float size);
    }

    private static final float ICON = 112, SMALL = 32;
    private static final float SCROLL = 158;
    // where the plane lies on the icon
    private static final float PLANE_SIZE = .6081f, PLANE_X = .1775f, PLANE_Y = .2137f;

    private final Theme.ResourcesProvider resourcesProvider;
    private final Shape shapes;
    private Bitmap base, plane;
    private final String title, version;
    private final Drawable capsule;
    private final int capsulePadding;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint glint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint versionPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix(), glintMatrix = new Matrix();
    private final Camera camera = new Camera();
    private final LinearGradient glintShader;
    private Path shape;
    private HomeColors colors;

    private int insetTop, actionBarHeight;
    private float scrolled;
    private boolean active;

    // the lean of the icon, -1..1
    private float leanX, leanY;
    private ValueAnimator leanAnimator, flight, entrance;
    private float flightTime = -1, entranceTime = -1;
    private boolean held, longPressed;
    private final RectF iconPlace = new RectF();

    /**
     * @param capsule        the glass of the header, null for none
     * @param capsulePadding the room it keeps around itself for its shadow
     */
    public HomeHeader(Context context, Bitmap base, Bitmap plane, String title, String version, Shape shapes, int actionBarHeight, Theme.ResourcesProvider resourcesProvider, Capsule capsule, int capsulePadding) {
        super(context);
        this.base = base;
        this.plane = plane;
        this.title = title;
        this.version = version;
        this.shapes = shapes;
        this.actionBarHeight = actionBarHeight;
        this.resourcesProvider = resourcesProvider;
        this.capsulePadding = capsulePadding;
        this.capsule = capsule == null ? null : capsule.create(this);
        titlePaint.setTypeface(AndroidUtilities.bold());
        titlePaint.setTextSize(dpf2(32));
        titlePaint.setLetterSpacing(-.02f);
        versionPaint.setTypeface(AndroidUtilities.regular());
        versionPaint.setTextSize(dpf2(14));
        glintShader = new LinearGradient(0, 0, .34f, 0, new int[] { 0x00FFFFFF, 0x80FFFFFF, 0x00FFFFFF }, null, Shader.TileMode.CLAMP);
        glint.setShader(glintShader);
        shape = shapes.get(ICON);
        colors = new HomeColors(resourcesProvider);
        setContentDescription(title + ", " + version);
        setFocusable(true);
        setClickable(true);
        setLongClickable(true);
    }

    /** Makes the glass for this view. */
    public interface Capsule {
        Drawable create(View owner);
    }

    @Override
    public void updateColors() {
        colors = new HomeColors(resourcesProvider);
        if (capsule instanceof Theme.Colorable) {
            ((Theme.Colorable) capsule).updateColors();
        }
        invalidate();
    }

    public void setInsetTop(int value, int actionBarHeight) {
        if (insetTop != value || this.actionBarHeight != actionBarHeight) {
            insetTop = value;
            this.actionBarHeight = actionBarHeight;
            requestLayout();
            invalidate();
        }
    }

    public void setScrolled(float pixels) {
        final float value = Math.max(0, pixels);
        if (scrolled == value) {
            return;
        }
        final boolean same = Math.min(scrolled, dp(260)) == Math.min(value, dp(260));
        scrolled = value;
        if (!same) {
            invalidate();
        }
    }

    public void setActive(boolean value) {
        if (active != value) {
            active = value;
            invalidate();
        }
    }

    /** Another icon was picked for the app. The plane is null when it can't be taken apart from the rest. */
    public void setIcon(Bitmap base, Bitmap plane) {
        if (this.base == base && this.plane == plane) {
            return;
        }
        this.base = base;
        this.plane = plane;
        paint.setShader(null);
        invalidate();
    }

    /** The shape of the icon was changed. */
    public void updateShape() {
        shape = shapes.get(ICON);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), insetTop + dp(240));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float density = AndroidUtilities.density, width = getWidth();
        // the center of the row with the back button
        final float row = insetTop + actionBarHeight / 2f;
        final float way = dp(SCROLL);
        final float p = HomeMotion.clamp(scrolled / way);
        final float slow = smooth(p), fast = smooth(Math.min(1f, p * 1.32f));

        final float titleWidth = titlePaint.measureText(title);
        final float capsuleLeft = dp(12 + 46 + 6);
        final float smallTitle = .56f;

        // the capsule
        final float shown = HomeMotion.clamp((p - .7f) / .3f);
        if (shown > 0 && capsule != null) {
            final float full = dp(6 + SMALL + 9 + 18) + titleWidth * smallTitle;
            final float size = full * HomeMotion.mix(.5f, 1f, shown * (2 - shown));
            capsule.setBounds(Math.round(capsuleLeft - capsulePadding), Math.round(row - dp(23) - capsulePadding),
                Math.round(capsuleLeft + size + capsulePadding), Math.round(row + dp(23) + capsulePadding));
            capsule.setAlpha(Math.round(255 * Math.min(1f, shown * 1.6f)));
            capsule.draw(canvas);
        }

        final float enter = entranceTime < 0 ? 1f : HomeMotion.SPRING_SOFT.getInterpolation(HomeMotion.part(entranceTime, 0, 700));
        final float fade = entranceTime < 0 ? 1f : HomeMotion.part(entranceTime, 120, 520);

        // the icon
        final float iconX = HomeMotion.mix((width - dp(ICON)) / 2f, capsuleLeft + dp(6), fast);
        final float iconY = HomeMotion.mix(insetTop + dp(45), row - dp(SMALL) / 2f, fast);
        final float iconSize = HomeMotion.mix(dp(ICON), dp(SMALL), fast);
        iconPlace.set(iconX, iconY, iconX + iconSize, iconY + iconSize);
        drawHalo(canvas, iconPlace.centerX(), iconPlace.centerY(), (1f - HomeMotion.clamp(p * 1.9f)) * fade);
        canvas.save();
        canvas.translate(iconX, iconY);
        canvas.scale(iconSize / dp(ICON), iconSize / dp(ICON));
        drawIcon(canvas, dp(ICON), .5f + .5f * enter, HomeMotion.clamp(enter));
        canvas.restore();

        // the name
        final float titleX = HomeMotion.mix((width - titleWidth) / 2f, capsuleLeft + dp(6 + SMALL + 9), slow);
        final float middle = HomeMotion.mix(insetTop + dp(173 + 16), row, p);
        canvas.save();
        canvas.translate(titleX, middle);
        final float scale = HomeMotion.mix(1f, smallTitle, slow);
        canvas.scale(scale, scale);
        titlePaint.setColor(HomeScene.alpha(colors.ink, fade));
        canvas.drawText(title, 0, -(titlePaint.ascent() + titlePaint.descent()) / 2f, titlePaint);
        canvas.restore();

        // the version
        final float seen = HomeMotion.clamp(1f - p * 2.2f) * fade;
        if (seen > 0) {
            versionPaint.setColor(HomeScene.alpha(colors.sub, seen));
            canvas.drawText(version, (width - versionPaint.measureText(version)) / 2f, insetTop + dp(213) - scrolled - versionPaint.ascent(), versionPaint);
        }
    }

    private static final int[] HALO = { 0xFFFF2D78, 0xFFFF9A1F, 0xFFFFD02E, 0xFF2FD66F, 0xFF19C3FF, 0xFF1F6BFF, 0xFFFF2D78 };
    private final Paint haloPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap halo;

    /** A soft ring of all the colors turns behind the icon. It is blurred once, a small picture is enough for it. */
    private void drawHalo(Canvas canvas, float x, float y, float alpha) {
        if (alpha <= 0) {
            return;
        }
        if (halo == null) {
            final int size = 128;
            halo = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            final float c = size / 2f;
            p.setShader(new android.graphics.ComposeShader(new android.graphics.SweepGradient(c, c, HALO, null),
                new android.graphics.RadialGradient(c, c, c, new int[] { 0xFF000000, 0xFF000000, 0x73000000, 0 }, new float[] { 0, .55f, .76f, 1 }, Shader.TileMode.CLAMP),
                android.graphics.PorterDuff.Mode.DST_IN));
            new Canvas(halo).drawRect(0, 0, size, size, p);
        }
        final boolean turns = active && HomeMotion.isAllowed();
        canvas.save();
        canvas.rotate(turns ? SystemClock.uptimeMillis() % 9000 / 25f : 0, x, y);
        haloPaint.setAlpha(Math.round(255 * alpha * (colors.glass ? .55f : .35f)));
        rect.set(x - dp(96), y - dp(96), x + dp(96), y + dp(96));
        canvas.drawBitmap(halo, null, rect, haloPaint);
        canvas.restore();
        if (turns) {
            postInvalidateDelayed(16);
        }
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private void drawIcon(Canvas canvas, float size, float scale, float alpha) {
        final float half = size / 2f;
        canvas.save();
        canvas.scale(scale, scale, half, half);
        if (leanX != 0 || leanY != 0) {
            camera.save();
            camera.setLocation(0, 0, -12);
            camera.rotateX(leanY * 18);
            camera.rotateY(leanX * 18);
            camera.getMatrix(matrix);
            camera.restore();
            matrix.preTranslate(-half, -half);
            matrix.postTranslate(half, half);
            canvas.concat(matrix);
        }
        paint.setAlpha(Math.round(255 * alpha));
        if (paint.getShader() == null && base != null) {
            final BitmapShader shader = new BitmapShader(base, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            matrix.setScale(size / base.getWidth(), size / base.getHeight());
            shader.setLocalMatrix(matrix);
            paint.setShader(shader);
        }
        canvas.drawPath(shape, paint);

        // a glint goes over the icon from time to time
        if (active && alpha >= 1f && HomeMotion.isAllowed() && scrolled < dp(SCROLL)) {
            final long cycle = SystemClock.uptimeMillis() % 6500;
            if (cycle >= 4900) {
                final float t = (cycle - 4900) / 1600f;
                glintMatrix.setScale(size, size);
                glintMatrix.postRotate(18, half, half);
                glintMatrix.postTranslate(size * (-.8f + 2f * HomeMotion.EASE.getInterpolation(t)), 0);
                glintShader.setLocalMatrix(glintMatrix);
                canvas.drawPath(shape, glint);
                postInvalidateOnAnimation();
            } else {
                postInvalidateDelayed(4900 - cycle);
            }
        }

        if (plane != null) {
            float x = 0, y = 0, small = 1, visible = alpha;
            if (flightTime >= 0) {
                final float t = flightTime / 1500f;
                if (t < .38f) {
                    final float go = t / .38f;
                    // a step back, then off to the top right
                    final float k = go * go * (2.4f * go - 1.4f);
                    x = 1.28f * k;
                    y = -1.15f * k;
                    small = 1f - .5f * Math.max(0, k);
                    visible = HomeMotion.clamp((1f - go) * 6);
                } else if (t < .46f) {
                    visible = 0;
                } else {
                    final float back = 1f - HomeMotion.SPRING_SOFT.getInterpolation((t - .46f) / .54f);
                    x = -1.28f * back;
                    y = .95f * back;
                    small = 1f - .45f * back;
                    visible = HomeMotion.clamp((t - .46f) * 12);
                }
            } else if (entranceTime >= 0) {
                final float back = 1f - HomeMotion.SPRING_SOFT.getInterpolation(HomeMotion.part(entranceTime, 200, 1000));
                x = -1.28f * back;
                y = .95f * back;
                small = 1f - .45f * back;
                visible = HomeMotion.part(entranceTime, 200, 400);
            }
            // the plane is above the icon: it leans further
            x += leanX * .035f;
            y += leanY * .035f;
            if (visible > 0) {
                final float w = size * PLANE_SIZE;
                rect.set(size * PLANE_X, size * PLANE_Y, size * PLANE_X + w, size * PLANE_Y + w);
                canvas.save();
                canvas.translate(x * size, y * size);
                canvas.scale(small, small, rect.centerX(), rect.centerY());
                planePaint.setAlpha(Math.round(255 * visible));
                canvas.drawBitmap(plane, null, rect, planePaint);
                canvas.restore();
            }
        }
        canvas.restore();
    }

    private final Paint planePaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    // motion

    /** The page opens. */
    public void playEntrance() {
        if (!HomeMotion.isAllowed()) {
            return;
        }
        entrance = run(entrance, 1000, value -> entranceTime = value);
        entranceTime = 0;
    }

    private void fly() {
        if (!HomeMotion.isAllowed() || flightTime >= 0) {
            return;
        }
        flight = run(flight, 1500, value -> flightTime = value);
    }

    private interface Time {
        void set(float ms);
    }

    private ValueAnimator run(ValueAnimator before, long duration, Time time) {
        if (before != null) {
            before.cancel();
        }
        final ValueAnimator animator = ValueAnimator.ofFloat(0f, duration);
        animator.setDuration(duration);
        animator.setInterpolator(null);
        animator.addUpdateListener(a -> {
            time.set((float) a.getAnimatedValue());
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                time.set(-1);
                invalidate();
            }
        });
        animator.start();
        return animator;
    }

    // touches: only the icon takes them, the rest goes to the list

    private final Runnable longPress = () -> {
        if (held && performLongClick()) {
            longPressed = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
    };

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        final int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (!iconPlace.contains(ev.getX(), ev.getY())) {
                return false;
            }
            held = true;
            longPressed = false;
            postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
            lean(ev);
            return true;
        }
        if (!held) {
            return false;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            lean(ev);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            held = false;
            removeCallbacks(longPress);
            if (action == MotionEvent.ACTION_UP && !longPressed && iconPlace.contains(ev.getX(), ev.getY())) {
                performClick();
            }
            straighten();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        fly();
        return super.performClick();
    }

    private void lean(MotionEvent ev) {
        if (!HomeMotion.isAllowed()) {
            return;
        }
        if (leanAnimator != null) {
            leanAnimator.cancel();
            leanAnimator = null;
        }
        leanX = Math.max(-1.1f, Math.min(1.1f, (ev.getX() - iconPlace.centerX()) / (iconPlace.width() / 2f)));
        leanY = Math.max(-1.1f, Math.min(1.1f, (ev.getY() - iconPlace.centerY()) / (iconPlace.height() / 2f)));
        invalidate();
    }

    private void straighten() {
        final float x = leanX, y = leanY;
        if (x == 0 && y == 0) {
            return;
        }
        leanAnimator = ValueAnimator.ofFloat(1f, 0f);
        leanAnimator.setDuration(600);
        leanAnimator.setInterpolator(HomeMotion.SPRING);
        leanAnimator.addUpdateListener(a -> {
            final float value = (float) a.getAnimatedValue();
            leanX = x * value;
            leanY = y * value;
            invalidate();
        });
        leanAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(longPress);
        held = false;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Button");
    }
}
