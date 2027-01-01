package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/** What lies between the cards of a page: the name of a group with a dot of the page's color, a note under a card, or a gap. */
@SuppressLint("ViewConstructor")
public final class PageText extends View implements Theme.Colorable {

    private static final int SECTION = 0, NOTE = 1, GAP = 2;

    private final Theme.ResourcesProvider resourcesProvider;
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private HomeColors colors;
    private int kind;
    private int gap;
    private CharSequence text;
    private StaticLayout layout;

    public PageText(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        colors = new HomeColors(resourcesProvider);
        setTag(RecyclerListView.TAG_NOT_SECTION);
    }

    static HomeColors colorsOf(UniversalRecyclerView listView) {
        return listView == null ? null : listView.pageColors;
    }

    void setColors(HomeColors colors) {
        if (this.colors != colors) {
            this.colors = colors;
            dot.setShader(null);
            invalidate();
        }
    }

    @Override
    public void updateColors() {
        setColors(new HomeColors(resourcesProvider, colors.a, colors.b));
    }

    private void bind(int kind, CharSequence text, int gap) {
        if (this.kind != kind || this.gap != gap || !TextUtils.equals(this.text, text)) {
            this.kind = kind;
            this.text = text;
            this.gap = gap;
            layout = null;
            requestLayout();
            invalidate();
        }
        setImportantForAccessibility(kind == GAP ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(text);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            setAccessibilityHeading(kind == SECTION);
        }
    }

    private float start() {
        return dpf2(kind == SECTION ? 22 + 16 : 24);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = dp(gap);
        if (kind != GAP && !TextUtils.isEmpty(text)) {
            paint.setTextSize(dpf2(kind == SECTION ? 14 : 13));
            paint.setTypeface(kind == SECTION ? AndroidUtilities.bold() : AndroidUtilities.regular());
            final int room = Math.max(1, (int) (width - start() - dpf2(24)));
            layout = StaticLayout.Builder.obtain(text, 0, text.length(), paint, room)
                .setTextDirection(LocaleController.isRTL ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR)
                .setIncludePad(false).setLineSpacing(dpf2(1.5f), 1f).build();
            height = layout.getHeight() + (kind == SECTION ? dp(21 + 8) : dp(8 + 11));
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (layout == null || kind == GAP) {
            return;
        }
        paint.setColor(colors.sub);
        final boolean mirror = LocaleController.isRTL;
        final float top = dp(kind == SECTION ? 21 : 8);
        canvas.save();
        canvas.translate(mirror ? getWidth() - start() - layout.getWidth() : start(), top);
        layout.draw(canvas);
        canvas.restore();
        if (kind == SECTION) {
            final float r = dpf2(4), x = mirror ? getWidth() - dpf2(22) - r : dpf2(22) + r;
            final float y = top + (layout.getLineTop(0) + layout.getLineBaseline(0)) / 2f + dpf2(1.5f);
            canvas.save();
            canvas.translate(x, y);
            if (dot.getShader() == null) {
                dot.setShader(colors.gradient(-r, -r, r, r));
            }
            canvas.drawCircle(0, 0, r, dot);
            canvas.restore();
        }
    }

    public static final class Factory extends UItem.UItemFactory<PageText> {
        static {
            setup(new Factory());
        }

        private static UItem of(int kind, CharSequence text, int gap) {
            final UItem item = UItem.ofFactory(Factory.class);
            item.intValue = kind;
            item.longValue = gap;
            item.text = text;
            return item;
        }

        /** The name of a group of cards. */
        public static UItem section(CharSequence text) {
            return of(SECTION, text, 0);
        }

        /** A word about the card above. */
        public static UItem note(CharSequence text) {
            return of(NOTE, text, 0);
        }

        public static UItem gap() {
            return of(GAP, null, 10);
        }

        public static UItem gap(int dp) {
            return of(GAP, null, dp);
        }

        @Override
        public PageText createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new PageText(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final PageText text = (PageText) view;
            final HomeColors colors = colorsOf(listView);
            if (colors != null) {
                text.setColors(colors);
            }
            text.bind(item.intValue, item.text, (int) item.longValue);
        }

        @Override
        public boolean isShadow() {
            return true;
        }

        @Override
        public boolean isClickable() {
            return false;
        }

        @Override
        public boolean equals(UItem a, UItem b) {
            return a.intValue == b.intValue && a.longValue == b.longValue && TextUtils.equals(a.text, b.text);
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return equals(a, b);
        }
    }
}
