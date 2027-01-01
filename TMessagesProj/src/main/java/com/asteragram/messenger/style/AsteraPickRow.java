package com.asteragram.messenger.style;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.Paint.ColorPickerBottomSheet;

/** AsteraGram: a row of dots to pick a color (none, ready ones, any other) or an icon. Seven in a line. */
@SuppressLint("ViewConstructor")
public class AsteraPickRow extends View {

    private static final int IN_LINE = 7;
    public static final int[] COLORS = {
        0xffff3b30, 0xffff9500, 0xffffcc00, 0xff34c759, 0xff00c7be, 0xff32ade6, 0xff007aff, 0xff5856d6, 0xffaf52de, 0xffff2d55, 0xffffffff, 0xff000000
    };

    private final Theme.ResourcesProvider resourcesProvider;
    private final Utilities.Callback<Integer> onPick;
    private final int[] icons;
    private final Drawable[] drawables;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rainbow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int value;
    private float touchX, touchY;
    /** the last choice and how far its ring is, 0..1 */
    private int chosen = -1, before = -1;
    private float way = 1;
    private ValueAnimator wayAnimator;

    /** gives 0 for "as in the theme" or an opaque color */
    public static AsteraPickRow colors(Context context, int color, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Integer> onPick) {
        return new AsteraPickRow(context, null, color, resourcesProvider, onPick);
    }

    /** gives the index of the icon; an icon 0 is "no icon" */
    public static AsteraPickRow icons(Context context, int[] icons, int index, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Integer> onPick) {
        return new AsteraPickRow(context, icons, index, resourcesProvider, onPick);
    }

    private AsteraPickRow(Context context, int[] icons, int value, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Integer> onPick) {
        super(context);
        this.icons = icons;
        this.value = value;
        this.resourcesProvider = resourcesProvider;
        this.onPick = onPick;
        drawables = icons == null ? null : new Drawable[icons.length];
        if (icons != null) {
            for (int i = 0; i < icons.length; i++) {
                drawables[i] = icons[i] == 0 ? null : context.getResources().getDrawable(icons[i]).mutate();
            }
        }
        rainbow.setShader(new SweepGradient(0, 0, new int[] {0xffff3b30, 0xffffcc00, 0xff34c759, 0xff32ade6, 0xff5856d6, 0xffff2d55, 0xffff3b30}, null));
        setOnClickListener(v -> pick(indexAt(touchX, touchY)));
        setContentDescription(LocaleController.getString(icons == null ? R.string.AsteraPickColor : R.string.AsteraDeletedMarkIcon));
    }

    public void setValue(int value) {
        if (this.value != value) {
            this.value = value;
            invalidate();
        }
    }

    /** The ring goes from one dot to another: it closes on the old one and opens on the new one. */
    private void follow(int selected) {
        if (chosen == selected) {
            return;
        }
        final boolean first = chosen == -1;
        before = chosen;
        chosen = selected;
        if (wayAnimator != null) {
            wayAnimator.cancel();
        }
        if (first || !isAttachedToWindow() || !SharedConfig.animationsEnabled()) {
            way = 1;
            return;
        }
        way = 0;
        wayAnimator = ValueAnimator.ofFloat(0, 1);
        wayAnimator.setDuration(420);
        wayAnimator.setInterpolator(new OvershootInterpolator(2.2f));
        wayAnimator.addUpdateListener(a -> {
            way = (float) a.getAnimatedValue();
            invalidate();
        });
        wayAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (wayAnimator != null) {
            wayAnimator.cancel();
            wayAnimator = null;
        }
        way = 1;
    }

    private int count() {
        return icons != null ? icons.length : COLORS.length + 2;
    }

    private boolean isPicker(int index) {
        return icons == null && index == COLORS.length + 1;
    }

    private int selected() {
        if (icons != null || value == 0) {
            return value;
        }
        for (int i = 0; i < COLORS.length; i++) {
            if (COLORS[i] == value) {
                return i + 1;
            }
        }
        return COLORS.length + 1;
    }

    /** The sheet with every color there is; nothing is answered when none was picked. */
    public static void pickAny(Context context, int value, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Integer> onPick) {
        final int start = value != 0 ? value : COLORS[6];
        new ColorPickerBottomSheet(context, resourcesProvider)
            .setPipetteDelegate(new NoPipette())
            .setColor(start)
            .setColorListener(color -> {
                // the sheet answers also when it is closed with nothing picked
                if ((color | 0xff000000) != start) {
                    onPick.run(color | 0xff000000);
                }
            })
            .show();
    }

    private void pick(int index) {
        if (index < 0 || index >= count()) {
            return;
        }
        if (isPicker(index)) {
            pickAny(getContext(), value, resourcesProvider, this::set);
        } else {
            set(icons != null || index == 0 ? index : COLORS[index - 1]);
        }
    }

    private void set(int newValue) {
        if (value == newValue) {
            return;
        }
        value = newValue;
        invalidate();
        onPick.run(newValue);
    }

    private float cell() {
        return (getMeasuredWidth() - dp(16)) / (float) IN_LINE;
    }

    private int indexAt(float x, float y) {
        final int column = (int) ((x - dp(8)) / cell()), line = (int) ((y - dp(6)) / dp(46));
        return column < 0 || column >= IN_LINE || line < 0 ? -1 : line * IN_LINE + column;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int lines = (count() + IN_LINE - 1) / IN_LINE;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(12) + lines * dp(46));
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        touchX = event.getX();
        touchY = event.getY();
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        final int selected = selected();
        follow(selected);
        for (int i = 0; i < count(); i++) {
            final float cx = dp(8) + cell() * (i % IN_LINE + .5f), cy = dp(6) + dp(46) * (i / IN_LINE + .5f);
            final float in = i == selected ? way : i == before ? 1 - Math.min(1, way * 1.6f) : 0;
            final float radius = dpf2(15.5f - 3.5f * in);
            if (in > .01f) {
                stroke(Theme.multAlpha(text, Math.min(1, in)), 2);
                canvas.drawCircle(cx, cy, dpf2(13 + 5 * in), paint);
            }
            if (icons != null && drawables[i] != null) {
                final int half = dp(10);
                drawables[i].setBounds((int) cx - half, (int) cy - half, (int) cx + half, (int) cy + half);
                drawables[i].setColorFilter(new PorterDuffColorFilter(text, PorterDuff.Mode.SRC_IN));
                drawables[i].draw(canvas);
            } else if (i == 0) {
                stroke(Theme.multAlpha(text, .5f), 1.5f);
                canvas.drawCircle(cx, cy, radius - dpf2(1), paint);
                final float d = (radius - dpf2(1)) * .707f;
                canvas.drawLine(cx - d, cy + d, cx + d, cy - d, paint);
            } else if (isPicker(i)) {
                if (i == selected) {
                    fill(canvas, cx, cy, radius, value, text);
                } else {
                    canvas.save();
                    canvas.translate(cx, cy);
                    canvas.drawCircle(0, 0, radius, rainbow);
                    canvas.restore();
                }
                stroke(i == selected && Color.luminance(value) > .5f ? 0xff000000 : 0xffffffff, 2);
                canvas.drawLine(cx - dp(5), cy, cx + dp(5), cy, paint);
                canvas.drawLine(cx, cy - dp(5), cx, cy + dp(5), paint);
            } else {
                fill(canvas, cx, cy, radius, COLORS[i - 1], text);
            }
        }
    }

    private void stroke(int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dpf2(width));
        paint.setColor(color);
    }

    private void fill(Canvas canvas, float cx, float cy, float radius, int color, int text) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffffffff);
        // the light from above, as on all the shapes of these pages
        paint.setShader(new LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius, ColorUtils.blendARGB(color, 0xffffffff, .2f), color, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
        // so that black is seen on black and white on white
        stroke(Theme.multAlpha(text, .25f), 1);
        canvas.drawCircle(cx, cy, radius, paint);
    }

    /** the sheet asks for a pipette, which these pages do not have */
    private static final class NoPipette implements ColorPickerBottomSheet.PipetteDelegate {
        @Override
        public void onStartColorPipette() {
        }

        @Override
        public void onStopColorPipette() {
        }

        @Override
        public ViewGroup getContainerView() {
            return null;
        }

        @Override
        public View getSnapshotDrawingView() {
            return null;
        }

        @Override
        public void onDrawImageOverCanvas(Bitmap bitmap, Canvas canvas) {
        }

        @Override
        public boolean isPipetteVisible() {
            return false;
        }

        @Override
        public boolean isPipetteAvailable() {
            return false;
        }

        @Override
        public void onColorSelected(int color) {
        }
    }
}
