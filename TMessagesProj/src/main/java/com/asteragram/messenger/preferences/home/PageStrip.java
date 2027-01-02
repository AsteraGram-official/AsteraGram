package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;
import android.widget.HorizontalScrollView;

import org.telegram.messenger.LocaleController;

/** A line of chips that goes past the edge of the screen and is moved with the finger. */
@SuppressLint("ViewConstructor")
public final class PageStrip extends HorizontalScrollView {

    private final PageChips chips;
    private boolean placed;
    private int shown = -1;

    public PageStrip(Context context, PageChips chips) {
        super(context);
        this.chips = chips.single();
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setClipToPadding(false);
        setClipChildren(false);
        setPadding(dp(12), dp(4), dp(12), dp(4));
        org.telegram.messenger.AndroidUtilities.removeFromParent(chips);
        addView(chips, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    public PageChips chips() {
        return chips;
    }

    /** Brings the chip to the middle. */
    public void show(int index, boolean animated) {
        shown = index;
        if (getWidth() == 0 || index < 0 || index >= chips.getChildCount()) {
            return;
        }
        final View chip = chips.getChildAt(index);
        final int x = chip.getLeft() + chip.getWidth() / 2 + getPaddingLeft() - getWidth() / 2;
        if (animated) {
            smoothScrollTo(x, 0);
        } else {
            scrollTo(x, 0);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!placed && r > l) {
            placed = true;
            if (shown > 0) {
                show(shown, false);
            } else if (LocaleController.isRTL) {
                scrollTo(chips.getWidth(), 0);
            }
        }
    }
}
