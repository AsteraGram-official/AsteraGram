package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.asteragram.messenger.utils.ui.AsteraTileGlass;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;

/**
 * The tiles of the settings' main page, all of them in one item of the list. The tiles play their scenes one after another,
 * only those that are seen, and nothing moves when the page is not open or the animations are off.
 */
@SuppressLint("ViewConstructor")
public final class HomeTilesLayout extends ViewGroup implements Theme.Colorable {

    /** The room above the first tile for the icon and the name, see {@link HomeHeader}. */
    private static final int TOP_DP = 199;
    private static final int SIDE_DP = 12, GAP_DP = 10, MAX_WIDTH_DP = 560;
    private static final long TURN_MS = 1700;

    private final Theme.ResourcesProvider resourcesProvider;
    private final ArrayList<HomeTile> tiles = new ArrayList<>();
    /** the column of a tile: 0 both, 1 the first, 2 the second, 3 the first and two rows high */
    private final ArrayList<Integer> columns = new ArrayList<>();
    private final TextView footer;
    private final RectF rect = new RectF();
    private HomeColors colors;

    private View list;
    private boolean active;
    private int turn;
    private ValueAnimator entrance;

    public HomeTilesLayout(Context context, CharSequence version, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        footer = new TextView(context);
        footer.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        footer.setTypeface(AndroidUtilities.regular());
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(dp(2), 1f);
        footer.setText(version);
        addView(footer);
        colors = new HomeColors(resourcesProvider);
    }

    public static final int WIDE = 0, FIRST = 1, SECOND = 2, FIRST_TALL = 3;

    void add(HomeTile tile, int column) {
        tiles.add(tile);
        columns.add(column);
        addView(tile);
    }

    /** All tiles are added. */
    public void done() {
        updateColors();
    }

    @Override
    public void updateColors() {
        colors = new HomeColors(resourcesProvider);
        footer.setTextColor(colors.sub);
        for (int i = 0; i < tiles.size(); i++) {
            tiles.get(i).setColors(new HomeColors(resourcesProvider, tiles.get(i).tint));
        }
        invalidate();
    }

    /** The settings may have changed on another page. */
    public void refresh() {
        for (int i = 0; i < tiles.size(); i++) {
            if (tiles.get(i).scene != null) {
                tiles.get(i).scene.refresh();
            }
        }
    }

    // size and place

    private int contentWidth(int width) {
        return Math.min(width - 2 * dp(SIDE_DP), dp(MAX_WIDTH_DP));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final int full = contentWidth(width), gap = dp(GAP_DP), half = (full - gap) / 2;
        int y = dp(TOP_DP);
        for (int i = 0; i < tiles.size(); ) {
            final int column = columns.get(i);
            if (column == WIDE || i + 1 >= tiles.size()) {
                y += measure(tiles.get(i), full, tiles.get(i).heightFor(full)) + gap;
                i++;
            } else if (column == FIRST_TALL && i + 2 < tiles.size()) {
                // one high tile beside two low ones
                final HomeTile a = tiles.get(i), b = tiles.get(i + 1), c = tiles.get(i + 2);
                final int low = Math.max(b.heightFor(half), c.heightFor(half));
                final int high = Math.max(a.heightFor(half), low * 2 + gap);
                measure(a, half, high);
                measure(b, half, (high - gap) / 2);
                measure(c, half, high - gap - (high - gap) / 2);
                y += high + gap;
                i += 3;
            } else {
                final HomeTile a = tiles.get(i), b = tiles.get(i + 1);
                final int height = Math.max(a.heightFor(half), b.heightFor(half));
                measure(a, half, height);
                measure(b, half, height);
                y += height + gap;
                i += 2;
            }
        }
        footer.measure(MeasureSpec.makeMeasureSpec(full, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        setMeasuredDimension(width, y + dp(10) + footer.getMeasuredHeight() + dp(20));
    }

    private static int measure(HomeTile tile, int width, int height) {
        tile.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        return height;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        final int width = r - l, full = contentWidth(width), gap = dp(GAP_DP), half = (full - gap) / 2;
        final int side = (width - full) / 2;
        final boolean mirror = LocaleController.isRTL;
        final int start = mirror ? side + full - half : side, end = mirror ? side : side + full - half;
        int y = dp(TOP_DP);
        for (int i = 0; i < tiles.size(); ) {
            final int column = columns.get(i);
            final HomeTile a = tiles.get(i);
            if (column == WIDE || i + 1 >= tiles.size()) {
                place(a, side, y);
                i++;
            } else if (column == FIRST_TALL && i + 2 < tiles.size()) {
                place(a, start, y);
                place(tiles.get(i + 1), end, y);
                place(tiles.get(i + 2), end, y + tiles.get(i + 1).getMeasuredHeight() + gap);
                i += 3;
            } else {
                place(a, start, y);
                place(tiles.get(i + 1), end, y);
                i += 2;
            }
            y += a.getMeasuredHeight() + gap;
        }
        footer.layout(side, y + dp(10), side + full, y + dp(10) + footer.getMeasuredHeight());
        onScroll();
    }

    private static void place(View view, int x, int y) {
        view.layout(x, y, x + view.getMeasuredWidth(), y + view.getMeasuredHeight());
    }

    // drawing: only the shadows, the tiles draw themselves

    @Override
    protected void onDraw(Canvas canvas) {
        if (!colors.glass) {
            return;
        }
        for (int i = 0; i < tiles.size(); i++) {
            final HomeTile tile = tiles.get(i);
            // an entering tile has no shadow yet: it would be drawn at another place
            if (tile.getAlpha() < 1f) {
                continue;
            }
            rect.set(tile.getLeft(), tile.getTop(), tile.getRight(), tile.getBottom());
            AsteraTileGlass.drawShadow(canvas, rect, tile.getRadius(), colors.dark);
        }
    }

    // motion

    /** The list that scrolls the tiles. */
    public void setList(View list) {
        this.list = list;
    }

    /** The place of this view in the list, without the item it lies in. */
    private float topInList() {
        float y = 0;
        View view = this;
        while (view != list && view != null) {
            y += view.getY();
            view = view.getParent() instanceof View ? (View) view.getParent() : null;
        }
        return view == null ? 0 : y;
    }

    /** How far the page is scrolled from its start, for the header. */
    public float getScrolled(int paddingTop) {
        return list == null || getParent() == null || !isAttachedToWindow() ? 0 : paddingTop - topInList();
    }

    /** The list has scrolled: the light stays, the tiles at the edges fade, the scenes that are not seen stop. */
    public void onScroll() {
        if (list == null || list.getHeight() == 0) {
            return;
        }
        final float top = topInList();
        final float height = list.getHeight(), lightX = getWidth() * .84f, lightY = height * .2f;
        final boolean moves = HomeMotion.isAllowed();
        boolean shadows = false;
        for (int i = 0; i < tiles.size(); i++) {
            final HomeTile tile = tiles.get(i);
            final float y = top + tile.getTop();
            final float size = Math.max(1, tile.getHeight());
            final boolean seen = y < height && y + size > 0;
            if (tile.scene != null) {
                tile.scene.setRunning(active && moves && seen);
            }
            if (!seen) {
                continue;
            }
            tile.setLight(lightX - tile.getLeft(), lightY - y);
            final boolean solid = tile.getAlpha() >= 1f;
            if (moves) {
                final float in = HomeMotion.clamp((height - y) / (size * .9f));
                final float out = HomeMotion.clamp((-y / size - .1f) / .9f);
                tile.setScroll((.25f + .75f * in) * (1f - out), dp(26) * (1f - in), (.93f + .07f * in) * (1f - .08f * out));
            } else {
                tile.setScroll(1, 0, 1);
            }
            shadows |= solid != tile.getAlpha() >= 1f;
        }
        if (shadows) {
            invalidate();
        }
    }

    /** The page is open and seen. */
    public void setActive(boolean value) {
        if (active == value) {
            return;
        }
        active = value;
        removeCallbacks(next);
        onScroll();
        if (value) {
            postDelayed(next, 900);
        }
    }

    private final Runnable next = new Runnable() {
        @Override
        public void run() {
            if (!active || !isAttachedToWindow()) {
                return;
            }
            if (HomeMotion.isAllowed() && hasWindowFocus() && list != null) {
                playNext();
            }
            postDelayed(this, TURN_MS);
        }
    };

    private void playNext() {
        final float top = topInList();
        for (int i = 0; i < tiles.size(); i++) {
            turn = (turn + 1) % tiles.size();
            final HomeTile tile = tiles.get(turn);
            final float y = top + tile.getTop();
            // most of it is seen
            if (tile.scene != null && tile.scene.canPlay() && y > -tile.getHeight() * .2f && y + tile.getHeight() * .6f < list.getHeight() && tile.scene.play()) {
                return;
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(next);
        if (active) {
            // the list may take the item off for a while
            wasActive = true;
            setActive(false);
        }
    }

    private boolean wasActive;

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (wasActive) {
            wasActive = false;
            setActive(true);
        }
    }

    /** The page was closed or covered: it does not go on by itself. */
    public void stop() {
        wasActive = false;
        setActive(false);
    }

    /** The tiles come from below, one after another. */
    public void playEntrance() {
        if (!HomeMotion.isAllowed()) {
            return;
        }
        if (entrance != null) {
            entrance.cancel();
        }
        final int count = tiles.size();
        final float length = 620 + 45 * count;
        entrance = ValueAnimator.ofFloat(0f, length);
        entrance.setDuration((long) length);
        entrance.setInterpolator(null);
        entrance.addUpdateListener(a -> applyEntrance((float) a.getAnimatedValue()));
        entrance.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                applyEntrance(length);
                invalidate();
            }
        });
        applyEntrance(0);
        entrance.start();
    }

    private void applyEntrance(float ms) {
        for (int i = 0; i < tiles.size(); i++) {
            final float t = HomeMotion.SPRING_SOFT.getInterpolation(HomeMotion.part(ms, i * 45, i * 45 + 620));
            tiles.get(i).setEntrance(t, dp(60 + 8 * i));
        }
        footer.setAlpha(HomeMotion.part(ms, 300, 700));
    }

    /** The tile of a page, for a link to it: its middle, from the top of this view. */
    public int middleOf(View tile) {
        return tile.getTop() + tile.getHeight() / 2;
    }
}
