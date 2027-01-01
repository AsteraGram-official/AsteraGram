package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;

import com.asteragram.messenger.utils.ui.AsteraTileGlass;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.Components.RecyclerListView;

/** Two tiles of glass side by side on a page: each has a drawing, a name, and a switch of its own or a way further. */
@SuppressLint("ViewConstructor")
public final class PagePair extends ViewGroup implements PageLive {

    public interface OnSwitch {
        /** @return what the switch shows now */
        boolean toggle();
    }

    private final android.graphics.RectF rect = new android.graphics.RectF();
    private HomeColors colors;

    public PagePair(Context context, HomeColors colors) {
        super(context);
        this.colors = colors;
        setTag(RecyclerListView.TAG_NOT_SECTION);
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
    }

    private HomeTile put(HomeTile tile) {
        tile.setColors(colors);
        addView(tile);
        return tile;
    }

    /** A tile that is a switch as a whole. */
    public PagePair addSwitch(HomeScene scene, CharSequence name, boolean checked, OnSwitch onSwitch) {
        final HomeToggle toggle = new HomeToggle(getContext());
        toggle.setSmall();
        toggle.setChecked(checked, false);
        final HomeTile tile = put(new HomeTile(getContext(), PageTint.NONE, HomeTile.SWITCH, 128, name, null, scene, toggle));
        toggle.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        toggle.setClickable(false);
        toggle.setFocusable(false);
        tile.setSwitch(checked);
        tile.setOnClickListener(v -> {
            final boolean value = onSwitch.toggle();
            toggle.setChecked(value, true);
            tile.setSwitch(value);
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        });
        return this;
    }

    /** A tile that opens something. */
    public PagePair addLink(HomeScene scene, CharSequence name, CharSequence about, OnClickListener listener) {
        put(new HomeTile(getContext(), PageTint.NONE, HomeTile.ABOVE, 128, name, about, scene, null)).setOnClickListener(listener);
        return this;
    }

    /** The settings may have been changed elsewhere. */
    public void setChecked(int index, boolean value) {
        final HomeTile tile = (HomeTile) getChildAt(index);
        tile.setSwitch(value);
        if (tile.control() instanceof HomeToggle) {
            ((HomeToggle) tile.control()).setChecked(value, isAttachedToWindow());
        }
    }

    public View tile(int index) {
        return getChildAt(index);
    }

    @Override
    public void setRunning(boolean running) {
        for (int i = 0; i < getChildCount(); i++) {
            final HomeTile tile = (HomeTile) getChildAt(i);
            if (tile.scene != null) {
                tile.scene.setRunning(running);
            }
        }
        light();
    }

    @Override
    public void setColors(HomeColors colors) {
        this.colors = colors;
        for (int i = 0; i < getChildCount(); i++) {
            ((HomeTile) getChildAt(i)).setColors(colors);
        }
        invalidate();
    }

    /** The light of the page stands still while the tiles are scrolled. */
    private void light() {
        View item = this;
        float y = 0;
        while (item != null && !(item instanceof RecyclerListView)) {
            y += item.getY();
            item = item.getParent() instanceof View ? (View) item.getParent() : null;
        }
        if (item == null) {
            return;
        }
        for (int i = 0; i < getChildCount(); i++) {
            final HomeTile tile = (HomeTile) getChildAt(i);
            tile.setLight(item.getWidth() * .84f - tile.getLeft(), item.getHeight() * .2f - y - tile.getTop());
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec), count = Math.max(1, getChildCount());
        final int one = (width - 2 * dp(12) - (count - 1) * dp(10)) / count;
        int height = 0;
        for (int i = 0; i < getChildCount(); i++) {
            height = Math.max(height, ((HomeTile) getChildAt(i)).heightFor(one));
        }
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(one, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        final int count = getChildCount();
        for (int i = 0; i < count; i++) {
            final View child = getChildAt(LocaleController.isRTL ? count - 1 - i : i);
            final int x = dp(12) + i * (child.getMeasuredWidth() + dp(10));
            child.layout(x, 0, x + child.getMeasuredWidth(), child.getMeasuredHeight());
        }
        light();
    }

    @Override
    protected void onDraw(android.graphics.Canvas canvas) {
        if (!colors.glass) {
            return;
        }
        for (int i = 0; i < getChildCount(); i++) {
            final HomeTile tile = (HomeTile) getChildAt(i);
            rect.set(tile.getLeft(), tile.getTop(), tile.getRight(), tile.getBottom());
            AsteraTileGlass.drawShadow(canvas, rect, tile.getRadius(), colors.dark);
        }
    }
}
