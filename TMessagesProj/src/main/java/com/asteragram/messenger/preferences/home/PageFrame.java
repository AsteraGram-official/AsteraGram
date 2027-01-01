package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalRecyclerView;

/**
 * What the pages of the settings have in common: a big name as the first thing in the list, which goes to the bar with the
 * scroll, a bright pair of colors, and drawings that move only while they are on the screen.
 */
public final class PageFrame {

    public static final int HEAD_ID = -7001;

    private final UniversalRecyclerView list;
    private final ActionBar actionBar;
    private final Theme.ResourcesProvider resourcesProvider;
    private final PageHead head;
    private final UItem headItem;
    private HomeColors colors;
    private boolean resumed, entered;
    private ValueAnimator entrance;

    public PageFrame(UniversalRecyclerView list, ActionBar actionBar, CharSequence title, PageTint tint, Theme.ResourcesProvider resourcesProvider) {
        this.list = list;
        this.actionBar = actionBar;
        this.resourcesProvider = resourcesProvider;
        colors = new HomeColors(resourcesProvider, tint);
        list.pageColors = colors;
        list.setSections(dp(12), dp(26), false);
        head = new PageHead(list.getContext(), title, colors, resourcesProvider);
        head.setTag(RecyclerListView.TAG_NOT_SECTION);
        headItem = UItem.asCustomShadow(head, LayoutHelper.WRAP_CONTENT).setChecked(true).setId(HEAD_ID);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
                update();
            }
        });
        list.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> update());
        if (actionBar != null) {
            actionBar.setGlassTitleAlpha(0f);
        }
    }

    /** The big name, the first item of the list. */
    public UItem head() {
        return headItem;
    }

    public void setTitle(CharSequence title) {
        head.setTitle(title);
        if (actionBar != null) {
            actionBar.setTitle(title);
        }
    }

    public HomeColors colors() {
        return colors;
    }

    /** The page takes other colors, e.g. those the user picks on it. */
    public void setTint(int a, int b) {
        if (colors.a == (a | 0xFF000000) && colors.b == (b | 0xFF000000)) {
            return;
        }
        apply(new HomeColors(resourcesProvider, a, b));
    }

    /** The theme was changed. */
    public void updateColors() {
        apply(new HomeColors(resourcesProvider, colors.a, colors.b));
    }

    private void apply(HomeColors value) {
        colors = value;
        list.pageColors = value;
        head.setColors(value);
        for (int i = 0; i < list.getChildCount(); i++) {
            recolor(list.getChildAt(i));
        }
        list.invalidate();
    }

    private void recolor(View view) {
        if (view instanceof PageLive) {
            ((PageLive) view).setColors(colors);
        } else if (view instanceof PageRow) {
            ((PageRow) view).setColors(colors);
        } else if (view instanceof PageText) {
            ((PageText) view).setColors(colors);
        }
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                recolor(group.getChildAt(i));
            }
        }
    }

    /** The font of the app is another one now. */
    public void updateFonts() {
        for (int i = 0; i < list.getChildCount(); i++) {
            updateFont(list.getChildAt(i));
        }
        if (actionBar != null && actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(AndroidUtilities.bold());
        }
    }

    private static void updateFont(View view) {
        if (view instanceof PageRow) {
            ((PageRow) view).updateFont();
        } else {
            view.requestLayout();
        }
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                updateFont(group.getChildAt(i));
            }
        }
    }

    /** The page is open and seen. */
    public void setResumed(boolean value) {
        resumed = value;
        update();
    }

    /** After a scroll: the name, and which drawings move. */
    public void update() {
        final int top = list.getPaddingTop();
        float scrolled = dp(200);
        if (head.getParent() != null) {
            View item = head;
            while (item.getParent() instanceof View && item.getParent() != list) {
                item = (View) item.getParent();
            }
            if (item.getParent() == list) {
                scrolled = Math.max(0, top - item.getTop());
            }
        }
        head.setScrolled(scrolled);
        if (actionBar != null) {
            actionBar.setGlassTitleAlpha(HomeMotion.clamp((scrolled - dpf2(20)) / dpf2(24)));
        }
        final boolean moves = resumed && HomeMotion.isAllowed();
        for (int i = 0; i < list.getChildCount(); i++) {
            final View child = list.getChildAt(i);
            run(child, child.getTop(), moves);
        }
    }

    private void run(View view, int y, boolean moves) {
        if (view instanceof PageLive) {
            ((PageLive) view).setRunning(moves && view.getVisibility() == View.VISIBLE && y < list.getHeight() && y + view.getHeight() > 0);
        }
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                final View child = group.getChildAt(i);
                run(child, y + child.getTop(), moves);
            }
        }
    }

    /** The cards come from below one after another when the page opens. */
    public void playEntrance() {
        if (entered || !HomeMotion.isAllowed()) {
            return;
        }
        entered = true;
        head.playEntrance();
        final long length = 820;
        entrance = ValueAnimator.ofFloat(0f, length);
        entrance.setDuration(length);
        entrance.setInterpolator(null);
        entrance.addUpdateListener(a -> place((float) a.getAnimatedValue()));
        entrance.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                place(10_000);
                entrance = null;
            }
        });
        entrance.start();
        place(0);
    }

    private void place(float ms) {
        for (int i = 0; i < list.getChildCount(); i++) {
            final View child = list.getChildAt(i);
            if (child == head || isHead(child)) {
                continue;
            }
            final float delay = Math.min(320, Math.max(0, child.getTop() - list.getPaddingTop()) / dpf2(1) * .42f);
            final float t = HomeMotion.clamp((ms - delay) / 480f);
            child.setTranslationY(dpf2(46) * (1f - HomeMotion.OUT.getInterpolation(t)));
            child.setAlpha(HomeMotion.clamp(t * 1.8f));
        }
        list.invalidate();
    }

    private boolean isHead(View child) {
        return child instanceof ViewGroup && head.getParent() == child;
    }

    /** The page is closed in the middle of something. */
    public void stop() {
        if (entrance != null) {
            entrance.cancel();
        }
        setResumed(false);
    }
}
