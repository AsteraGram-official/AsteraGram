package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;

/** The big name on top of a page. It goes away with the scroll before it reaches the back button. */
@SuppressLint("ViewConstructor")
public final class PageHead extends View implements Theme.Colorable {

    private final Theme.ResourcesProvider resourcesProvider;
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private CharSequence title;
    private HomeColors colors;
    private StaticLayout layout;
    private float entrance = 1;

    public PageHead(Context context, CharSequence title, HomeColors colors, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.title = title;
        this.colors = colors;
        this.resourcesProvider = resourcesProvider;
        paint.setLetterSpacing(-.02f);
        setContentDescription(title);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            setAccessibilityHeading(true);
        }
    }

    public void setTitle(CharSequence value) {
        if (!android.text.TextUtils.equals(title, value)) {
            title = value;
            setContentDescription(value);
            requestLayout();
            invalidate();
        }
    }

    public void setColors(HomeColors colors) {
        this.colors = colors;
        paint.setShader(null);
        invalidate();
    }

    @Override
    public void updateColors() {
        setColors(new HomeColors(resourcesProvider, colors.a, colors.b));
    }

    /** How far the page is scrolled, in pixels. */
    public void setScrolled(float pixels) {
        final float gone = HomeMotion.clamp(pixels / dpf2(30));
        setAlpha(1f - gone);
        final float scale = 1f - .05f * gone;
        setPivotX(LocaleController.isRTL ? getWidth() : 0);
        setPivotY(getHeight());
        setScaleX(scale);
        setScaleY(scale);
    }

    public void playEntrance() {
        if (!HomeMotion.isAllowed()) {
            return;
        }
        final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(620);
        animator.setInterpolator(HomeMotion.SPRING_SOFT);
        animator.addUpdateListener(a -> {
            entrance = (float) a.getAnimatedValue();
            invalidate();
        });
        entrance = 0;
        animator.start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final int room = Math.max(1, width - 2 * dp(18));
        paint.setTypeface(AndroidUtilities.bold());
        paint.setTextSize(dpf2(32));
        // a long word in some language gets smaller, not broken
        float word = 0;
        for (String part : title.toString().split("\\s+")) {
            word = Math.max(word, paint.measureText(part));
        }
        if (word > room) {
            paint.setTextSize(dpf2(32) * room / word * .99f);
        }
        layout = StaticLayout.Builder.obtain(title, 0, title.length(), paint, room)
            .setTextDirection(LocaleController.isRTL ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR)
            .setIncludePad(false).setLineSpacing(0, .98f).build();
        paint.setShader(null);
        setMeasuredDimension(width, layout.getHeight() + dp(10 + 14));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (layout == null) {
            return;
        }
        if (paint.getShader() == null) {
            float wide = 1;
            for (int i = 0; i < layout.getLineCount(); i++) {
                wide = Math.max(wide, layout.getLineWidth(i));
            }
            // the last letters go into the color of the page
            final int end = ColorUtils.blendARGB(colors.ink, colors.a, .85f);
            final float from = LocaleController.isRTL ? layout.getWidth() : 0, to = LocaleController.isRTL ? layout.getWidth() - wide : wide;
            paint.setShader(new LinearGradient(from, 0, to, 0, new int[] { colors.ink, colors.ink, end }, new float[] { 0, .3f, 1 }, Shader.TileMode.CLAMP));
        }
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(Math.round(255 * HomeMotion.clamp(entrance * 1.4f)));
        canvas.save();
        canvas.translate(dp(18), dp(10) + dpf2(26) * (1f - entrance));
        layout.draw(canvas);
        canvas.restore();
    }
}
