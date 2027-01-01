package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/**
 * One row for all pages of the settings: an icon on a bright plate, a name with a line about it, and a green switch, a value
 * or a mark at the end. Drawn in dp. The card under it is the list's.
 */
@SuppressLint("ViewConstructor")
public final class PageRow extends View implements Theme.Colorable {

    private static final float SIDE = 15, PLATE = 34, GAP = 12, MIN = 58;
    private static final float SWITCH_WIDTH = 52, SWITCH_HEIGHT = 31;
    private static final long LENGTH = 700;

    private final Theme.ResourcesProvider resourcesProvider;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint valuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), letterPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private HomeColors colors;
    private RowLook look = new RowLook(RowLook.PLAIN);
    private int itemId = Integer.MIN_VALUE;
    private CharSequence titleText, subText, valueText;
    private boolean checked, divider, red, accent, available = true;
    private StaticLayout title, sub, value;
    private int madeWidth = -1;
    private Drawable picture;
    private int pictureRes;

    /** the place of the switch, which goes a little too far, and how far the colors are */
    private float thumb, shown;
    private float hit = -1, press;
    private ValueAnimator animator, pressAnimator;

    private LinearGradient plateShader, greenShader, markShader;
    private int plateColor;

    public PageRow(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        colors = new HomeColors(resourcesProvider);
    }

    public void setColors(HomeColors colors) {
        if (this.colors != colors) {
            this.colors = colors;
            markShader = null;
            invalidate();
        }
    }

    @Override
    public void updateColors() {
        setColors(new HomeColors(resourcesProvider, colors.a, colors.b));
    }

    public void bind(UItem item, boolean divider) {
        final RowLook next = item.object instanceof RowLook ? (RowLook) item.object : new RowLook(RowLook.PLAIN);
        final boolean same = itemId == item.id && look.kind == next.kind;
        itemId = item.id;
        final boolean texts = !same || !TextUtils.equals(titleText, item.text) || !TextUtils.equals(subText, item.subtext)
            || !TextUtils.equals(valueText, item.textValue) || !look.equals(next);
        look = next;
        titleText = item.text;
        subText = item.subtext;
        valueText = item.textValue;
        red = item.red;
        accent = item.accent;
        available = item.enabled;
        this.divider = divider;
        if (pictureRes != next.iconRes) {
            pictureRes = next.iconRes;
            picture = pictureRes == 0 ? null : ContextCompat.getDrawable(getContext(), pictureRes);
            if (picture != null) {
                picture = picture.mutate();
            }
        }
        if (texts) {
            updateFont();
        }
        setChecked(item.checked, same && isAttachedToWindow());
        setBar(Math.max(0, look.bar), same && isAttachedToWindow());
        setContentDescription(TextUtils.isEmpty(subText) ? titleText : TextUtils.concat(titleText, ", ", subText));
        invalidate();
    }

    /** Also when the font of the app is another one now. */
    void updateFont() {
        titlePaint.setTypeface(look.titleFace != null ? look.titleFace : AndroidUtilities.bold());
        subPaint.setTypeface(AndroidUtilities.regular());
        valuePaint.setTypeface(AndroidUtilities.regular());
        madeWidth = -1;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (subPaint.getTypeface() != AndroidUtilities.regular()) {
            updateFont();
        }
    }

    private float bar, barFrom, barTo;
    private long barSince;

    private void setBar(float value, boolean animated) {
        if (barTo == value) {
            return;
        }
        barFrom = animated && HomeMotion.isAllowed() ? bar : value;
        barTo = value;
        barSince = android.os.SystemClock.uptimeMillis();
    }

    /** How good something is: a line which is longer for the better. */
    private void drawBar(Canvas canvas, float left, float top, float width, boolean mirror) {
        final long now = android.os.SystemClock.uptimeMillis();
        final float height = dpf2(6), r = height / 2f;
        fill.setShader(null);
        fill.setColor(colors.soft);
        canvas.drawRoundRect(left, top, left + width, top + height, r, r, fill);
        float from = 0, to;
        if (look.busy) {
            final boolean moves = HomeMotion.isAllowed() && isAttachedToWindow();
            final float t = moves ? (float) (1 - Math.cos(now % 1400 / 1400.0 * Math.PI * 2)) / 2f : .4f;
            from = .7f * t;
            to = from + .3f;
            fill.setColor(colors.a);
            if (moves) {
                postInvalidateOnAnimation();
            }
        } else {
            final float t = HomeMotion.clamp((now - barSince) / 800f);
            to = bar = HomeMotion.mix(barFrom, barTo, HomeMotion.SPRING_SOFT.getInterpolation(t));
            if (t < 1 && barFrom != barTo) {
                postInvalidateOnAnimation();
            }
            fill.setColor(look.barColor);
        }
        if (to > 0) {
            final float a = mirror ? 1 - to : from, b = mirror ? 1 - from : to;
            canvas.drawRoundRect(left + width * Math.max(0, a), top, left + width * Math.min(1, b), top + height, r, r, fill);
        }
    }

    private boolean isSwitch() {
        return look.kind == RowLook.SWITCH;
    }

    /** The item of the list is changed by whoever calls this. */
    public void setChecked(boolean value, boolean animated) {
        if (checked == value) {
            if (animator == null) {
                thumb = shown = value ? 1 : 0;
            }
            return;
        }
        checked = value;
        if (animator != null) {
            animator.cancel();
        }
        final float to = value ? 1 : 0;
        if (!animated || !HomeMotion.isAllowed()) {
            thumb = shown = to;
            hit = -1;
            return;
        }
        final float fromThumb = thumb, fromShown = shown;
        final ValueAnimator running = animator = ValueAnimator.ofFloat(0f, LENGTH);
        running.setDuration(LENGTH);
        running.setInterpolator(null);
        running.addUpdateListener(a -> {
            final float ms = (float) a.getAnimatedValue();
            thumb = HomeMotion.mix(fromThumb, to, HomeMotion.SPRING.getInterpolation(HomeMotion.part(ms, 0, 480)));
            shown = HomeMotion.mix(fromShown, to, HomeMotion.EASE.getInterpolation(HomeMotion.part(ms, 0, 300)));
            hit = ms / LENGTH;
            invalidate();
        });
        running.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animator == animation) {
                    animator = null;
                    hit = -1;
                    thumb = shown = checked ? 1 : 0;
                    invalidate();
                }
            }
        });
        running.start();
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
        if (!HomeMotion.isAllowed()) {
            press = 0;
            return;
        }
        pressAnimator = ValueAnimator.ofFloat(press, pressed ? 1f : 0f);
        pressAnimator.setDuration(pressed ? 120 : 420);
        pressAnimator.setInterpolator(pressed ? HomeMotion.OUT : HomeMotion.SPRING);
        pressAnimator.addUpdateListener(a -> {
            press = (float) a.getAnimatedValue();
            invalidate();
        });
        pressAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
        }
        if (pressAnimator != null) {
            pressAnimator.cancel();
            pressAnimator = null;
        }
        press = 0;
    }

    // size

    private float textStart() {
        return look.hasPlate() ? SIDE + PLATE + GAP : SIDE + 2;
    }

    /** The room for what is at the end of the row, in dp. */
    private float endWidth() {
        switch (look.kind) {
            case RowLook.SWITCH:
                return SIDE + SWITCH_WIDTH + GAP;
            case RowLook.RADIO:
                return SIDE + 24 + GAP;
            case RowLook.LINK:
                return SIDE - 3 + 18 + 6;
            default:
                return SIDE;
        }
    }

    private static StaticLayout make(CharSequence text, TextPaint paint, float width, int lines, boolean end) {
        final int w = Math.max(1, (int) width);
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, w)
            .setAlignment(end ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(LocaleController.isRTL ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR)
            .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).setLineSpacing(dpf2(1), 1f).build();
    }

    private static float longestWord(CharSequence text, TextPaint paint) {
        float longest = 0;
        for (int i = 0, from = 0; i <= text.length(); i++) {
            if (i == text.length() || text.charAt(i) == ' ') {
                longest = Math.max(longest, paint.measureText(text, from, i));
                from = i + 1;
            }
        }
        return longest;
    }

    private void makeTexts(int width) {
        if (madeWidth == width) {
            return;
        }
        madeWidth = width;
        titlePaint.setTextSize(dpf2(16));
        subPaint.setTextSize(dpf2(13));
        valuePaint.setTextSize(dpf2(14));
        float space = width - dpf2(textStart() + endWidth());
        value = null;
        if (!TextUtils.isEmpty(valueText)) {
            final float wanted = Layout.getDesiredWidth(valueText, valuePaint) + 1;
            final float word = titleText == null ? 0 : Layout.getDesiredWidth(titleText, titlePaint);
            // a short name leaves its room to the value
            final float most = Math.max(space * .45f, space - word - dpf2(12));
            // and its longest word is never cut in two
            final float taken = Math.min(wanted, Math.max(most, Math.min(space * .6f, longestWord(valueText, valuePaint) + 1)));
            value = make(valueText, valuePaint, taken, 2, true);
            space -= taken + dpf2(10);
        }
        if (look.bar >= 0 && titleText != null) {
            // an address is one word: its end, with the port, has to be seen
            title = make(TextUtils.ellipsize(titleText, titlePaint, space - 1, TextUtils.TruncateAt.MIDDLE), titlePaint, space, 1, false);
        } else {
            title = make(titleText == null ? "" : titleText, titlePaint, space, 6, false);
        }
        sub = TextUtils.isEmpty(subText) ? null : make(subText, subPaint, space, 8, false);
    }

    private int textHeight() {
        return title.getHeight() + (sub == null ? 0 : Math.round(dpf2(3)) + sub.getHeight()) + (look.bar >= 0 ? Math.round(dpf2(13)) : 0);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        makeTexts(width);
        int height = textHeight();
        if (value != null) {
            height = Math.max(height, value.getHeight());
        }
        setMeasuredDimension(width, Math.round(Math.max(dpf2(MIN), height + dpf2(21))));
    }

    // drawing

    @Override
    protected void onDraw(Canvas canvas) {
        makeTexts(getWidth());
        final float density = AndroidUtilities.density, width = getWidth() / density, height = getHeight() / density, middle = height / 2f;
        final boolean mirror = LocaleController.isRTL;
        final float off = available ? 1f : .5f;

        canvas.save();
        final float scale = 1f - .022f * press;
        canvas.scale(scale, scale, getWidth() / 2f, getHeight() / 2f);

        if (look.hasPlate()) {
            canvas.save();
            canvas.scale(density, density);
            drawPlate(canvas, mirror ? width - SIDE - PLATE / 2f : SIDE + PLATE / 2f, middle, off);
            canvas.restore();
        }

        final int titleColor = red ? (colors.dark ? 0xFFFF6B70 : 0xFFD3232F) : accent ? colors.readable(colors.a, .15f) : colors.ink;
        titlePaint.setColor(HomeScene.alpha(titleColor, look.locked ? .7f : off));
        subPaint.setColor(HomeScene.alpha(look.badge ? colors.readable(0xFFFF8A00, .25f) : colors.sub, off));
        final float start = dpf2(textStart());
        final float y = (getHeight() - textHeight()) / 2f;
        drawText(canvas, title, mirror ? getWidth() - start - title.getWidth() : start, y);
        if (sub != null) {
            drawText(canvas, sub, mirror ? getWidth() - start - sub.getWidth() : start, y + title.getHeight() + Math.round(dpf2(3)));
        }
        if (look.bar >= 0) {
            drawBar(canvas, mirror ? getWidth() - start - title.getWidth() : start, y + textHeight() - dpf2(6), title.getWidth(), mirror);
        }
        if (value != null) {
            valuePaint.setColor(HomeScene.alpha(colors.sub, off));
            final float end = dpf2(endWidth());
            drawText(canvas, value, mirror ? end : getWidth() - end - value.getWidth(), (getHeight() - value.getHeight()) / 2f);
        }

        canvas.scale(density, density);
        if (mirror) {
            canvas.scale(-1, 1, width / 2f, 0);
        }
        switch (look.kind) {
            case RowLook.SWITCH:
                drawSwitch(canvas, width - SIDE - SWITCH_WIDTH, middle - SWITCH_HEIGHT / 2f, off);
                break;
            case RowLook.RADIO:
                drawMark(canvas, width - SIDE - 12, middle);
                break;
            case RowLook.LINK:
                line.setShader(null);
                line.setColor(HomeScene.alpha(colors.ink, .55f * off));
                PageIcon.CHEVRON.draw(canvas, width - SIDE + 3 - 9 + 4 * press, middle, 18, line);
                break;
        }
        canvas.restore();

        if (divider) {
            fill.setShader(null);
            fill.setColor(colors.soft);
            final float from = dpf2(textStart()), to = getWidth() - dpf2(SIDE), thick = Math.max(1, dpf2(.7f));
            canvas.drawRect(mirror ? getWidth() - to : from, getHeight() - thick, mirror ? getWidth() - from : to, getHeight(), fill);
        }
    }

    private static void drawText(Canvas canvas, StaticLayout text, float x, float y) {
        canvas.save();
        canvas.translate(x, y);
        text.draw(canvas);
        canvas.restore();
    }

    private void drawPlate(Canvas canvas, float x, float y, float alpha) {
        final int color = look.colorOr(colors.a);
        // a switch lights its plate up, a link is always lit
        final boolean turns = isSwitch() || look.kind == RowLook.RADIO;
        final float lit = turns ? shown : 1f;
        canvas.save();
        float turn = 0;
        if (hit >= 0) {
            final float big = HomeMotion.frames(hit, HomeMotion.EASE, 0, 1, .32f, 1.22f, .7f, .97f, 1, 1);
            canvas.scale(big, big, x, y);
            canvas.rotate(HomeMotion.frames(hit, HomeMotion.EASE, 0, 0, .32f, -9, .7f, 3, 1, 0), x, y);
            turn = HomeMotion.frames(hit, HomeMotion.EASE, 0, 0, .3f, 22, .6f, -13, 1, 0);
        }
        rect.set(x - PLATE / 2f, y - PLATE / 2f, x + PLATE / 2f, y + PLATE / 2f);
        final float radius = isSwitch() ? HomeMotion.mix(11, 17, HomeMotion.clamp(thumb)) : 11;
        fill.setShader(null);
        if (lit < 1) {
            fill.setColor(HomeScene.alpha(color, .2f * (1 - lit) * alpha));
            canvas.drawRoundRect(rect, radius, radius, fill);
            line.setShader(null);
            line.setColor(HomeScene.alpha(color, .55f * (1 - lit) * alpha));
            line.setStrokeWidth(1.1f);
            rect.inset(.55f, .55f);
            canvas.drawRoundRect(rect, radius - .55f, radius - .55f, line);
            rect.inset(-.55f, -.55f);
        }
        if (lit > 0) {
            if (plateShader == null || plateColor != color) {
                plateColor = color;
                plateShader = new LinearGradient(-14, -17, 14, 17, HomeColors.lit(color), color, Shader.TileMode.CLAMP);
            }
            canvas.save();
            canvas.translate(x, y);
            rect.offset(-x, -y);
            fill.setColor(0xFFFFFFFF);
            fill.setAlpha(Math.round(255 * lit * alpha));
            fill.setShader(plateShader);
            canvas.drawRoundRect(rect, radius, radius, fill);
            fill.setShader(null);
            canvas.restore();
        }
        final int ink = HomeScene.alpha(ColorUtils.blendARGB(colors.readable(color, .2f), 0xFFFFFFFF, lit), alpha);
        canvas.rotate(turn, x, y);
        if (look.letters != null) {
            letterPaint.setTypeface(look.face != null ? look.face : AndroidUtilities.bold());
            letterPaint.setTextSize(16);
            final float wide = letterPaint.measureText(look.letters, 0, look.letters.length());
            if (wide > 28) {
                letterPaint.setTextSize(16 * 28 / wide);
            }
            letterPaint.setColor(ink);
            letterPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(look.letters, 0, look.letters.length(), x, y - (letterPaint.ascent() + letterPaint.descent()) / 2f, letterPaint);
        } else if (look.icon != null) {
            line.setShader(null);
            line.setColor(ink);
            look.icon.draw(canvas, x, y, 20, line);
        } else if (picture != null) {
            picture.setColorFilter(new PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_IN));
            picture.setBounds(Math.round(x - 10), Math.round(y - 10), Math.round(x + 10), Math.round(y + 10));
            picture.draw(canvas);
        }
        canvas.restore();
    }

    private void drawSwitch(Canvas canvas, float x, float y, float alpha) {
        drawSwitch(canvas, x, y, thumb, shown, press, look.locked ? alpha * .6f : alpha);
        if (look.locked) {
            line.setShader(null);
            line.setColor(colors.dark ? 0xFF0C0C0D : 0xFFFFFFFF);
            PageIcon.LOCK.draw(canvas, x + 3.5f + 12, y + SWITCH_HEIGHT / 2f, 13, line);
        }
    }

    private void drawSwitch(Canvas canvas, float x, float y, float place, float on, float held, float alpha) {
        if (greenShader == null) {
            greenShader = new LinearGradient(6, 0, SWITCH_WIDTH - 6, SWITCH_HEIGHT, HomeColors.GREEN, HomeColors.GREEN_LIGHT, Shader.TileMode.CLAMP);
        }
        canvas.save();
        canvas.translate(x, y);
        rect.set(0, 0, SWITCH_WIDTH, SWITCH_HEIGHT);
        final float r = SWITCH_HEIGHT / 2f;
        if (on < 1) {
            fill.setShader(null);
            fill.setColor(HomeScene.alpha(colors.soft, (1 - on) * alpha));
            canvas.drawRoundRect(rect, r, r, fill);
            rect.inset(.6f, .6f);
            line.setShader(null);
            line.setStrokeWidth(1.2f);
            line.setColor(HomeScene.alpha(colors.line, (1 - on) * alpha));
            canvas.drawRoundRect(rect, r - .6f, r - .6f, line);
            rect.inset(-.6f, -.6f);
        }
        if (on > 0) {
            fill.setColor(0xFFFFFFFF);
            fill.setAlpha(Math.round(255 * on * alpha));
            fill.setShader(greenShader);
            canvas.drawRoundRect(rect, r, r, fill);
            fill.setShader(null);
        }
        final float wide = 24 + 6 * HomeMotion.clamp(held);
        final float left = HomeMotion.mix(3.5f, SWITCH_WIDTH - 3.5f - wide, place);
        rect.set(left, 3.5f, left + wide, 27.5f);
        fill.setColor(HomeScene.alpha(ColorUtils.blendARGB(colors.glass ? colors.ink : colors.solid, 0xFFFFFFFF, on), alpha));
        canvas.drawRoundRect(rect, 12, 12, fill);
        canvas.restore();
    }

    private void drawMark(Canvas canvas, float x, float y) {
        if (shown < 1) {
            line.setShader(null);
            line.setStrokeWidth(1.6f);
            line.setColor(HomeScene.alpha(colors.line, 1 - shown));
            canvas.drawCircle(x, y, 11.2f, line);
        }
        if (shown > 0) {
            if (markShader == null) {
                markShader = new LinearGradient(-12, -12, 12, 12, colors.a, colors.b, Shader.TileMode.CLAMP);
            }
            canvas.save();
            canvas.translate(x, y);
            final float size = HomeMotion.clamp(shown) * HomeMotion.mix(.6f, 1f, thumb);
            canvas.scale(size, size);
            fill.setColor(0xFFFFFFFF);
            fill.setShader(markShader);
            canvas.drawCircle(0, 0, 12, fill);
            fill.setShader(null);
            if (LocaleController.isRTL) {
                canvas.scale(-1, 1);
            }
            line.setShader(null);
            line.setColor(colors.onTint);
            PageIcon.CHECK.draw(canvas, 0, 0, 16, line);
            canvas.restore();
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setEnabled(available);
        if (isSwitch() || look.kind == RowLook.RADIO) {
            info.setClassName(isSwitch() ? "android.widget.Switch" : "android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(checked);
        } else {
            info.setClassName("android.widget.Button");
        }
        if (!TextUtils.isEmpty(valueText)) {
            info.setText(valueText);
        }
    }

    public static final class Factory extends UItem.UItemFactory<PageRow> {
        static {
            setup(new Factory());
        }

        public static UItem of(int id, RowLook look, CharSequence title, CharSequence subtitle, CharSequence value) {
            final UItem item = UItem.ofFactory(Factory.class);
            item.id = id;
            item.object = look;
            item.text = title;
            item.subtext = subtitle;
            item.textValue = value;
            return item;
        }

        @Override
        public PageRow createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new PageRow(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final PageRow row = (PageRow) view;
            final HomeColors colors = PageText.colorsOf(listView);
            if (colors != null) {
                row.setColors(colors);
            }
            row.bind(item, divider);
        }

        @Override
        public boolean equals(UItem a, UItem b) {
            return a.id == b.id;
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return a.checked == b.checked && a.enabled == b.enabled && a.red == b.red && a.accent == b.accent && a.hideDivider == b.hideDivider
                && TextUtils.equals(a.text, b.text) && TextUtils.equals(a.subtext, b.subtext) && TextUtils.equals(a.textValue, b.textValue)
                && (a.object == null ? b.object == null : a.object.equals(b.object));
        }
    }
}
