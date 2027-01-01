/*

 AsteraGram: the bubble of the selected tab is dragged with a finger along its strip, as in the bottom panel of the
 main screen: it follows the finger, the strip scrolls at its edges, and the tab under the bubble opens on release.

 A drag starts on the bubble only: from any other tab the strip scrolls as before, and a vertical move is left to the
 screen (a sheet is swiped down from its tabs).

*/

package com.asteragram.messenger.utils.ui.tabs;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;

public final class AsteraBubbleDrag {

    public interface Host {
        /** The tabs are the children of it. */
        ViewGroup getTabs();

        /** The tab under the bubble, null when it can't be dragged now. */
        View getSelectedTab();

        void openTab(View tab);

        void scrollTabs(int dx);

        /** The bubble has moved. */
        void redraw();

        default boolean isTab(View view) {
            return true;
        }

        /** From the touched view to the container of the tabs. */
        default float toTabsX(float x) {
            return x;
        }

        /** Whether holding the tab does something of its own: a drag starts before that only. */
        default boolean hasLongPress() {
            return true;
        }
    }

    public interface Dispatch {
        boolean run(MotionEvent ev);
    }

    private static final long RELEASE_MS = 300;

    private final View view;
    private final Host host;

    private boolean pending;
    private boolean dragging;
    private boolean swallow;
    private float startX, startY;
    private float touchX;
    private float grabOffset;
    private View hovered;
    private View startedFrom;

    // the bubble as the strip itself draws it
    private boolean hasDrawn;
    private float drawnLeft, drawnRight;
    // what the strip adds to the tab: the bubble's shift from the tab's center and the difference of their widths
    private float shift, extraWidth;

    private float heldLeft, heldRight;
    private float release;
    private ValueAnimator releaseAnimator;

    /** @param view the one that gets the touches of the strip */
    public AsteraBubbleDrag(View view, Host host) {
        this.view = view;
        this.host = host;
    }

    /** The bubble is not where the strip has it: it is dragged, or on its way back. */
    public boolean isActive() {
        return dragging || release > 0f || lens.isActive();
    }

    // the bubble in the hand, see AsteraBubbleLens

    private final AsteraBubbleLens lens = new AsteraBubbleLens();
    private final RectF lensRect = new RectF();
    private final RectF resting = new RectF();
    private boolean hasResting;
    private Theme.ResourcesProvider provider;

    /**
     * For {@link View#dispatchDraw} of the strip: while the bubble is in the hand, the strip is drawn around it and closer in
     * it. The strip's own bubble is not drawn then, {@link #apply} leaves it empty. It is given to apply as it lies on this canvas.
     */
    public void draw(Canvas canvas, AsteraBubbleLens.Content content, Theme.ResourcesProvider resourcesProvider) {
        provider = resourcesProvider;
        if (!lens.isActive()) {
            content.draw(canvas);
            return;
        }
        final boolean placed = hasResting && resting.height() > 0;
        if (!AsteraLiquidBubble.isEnabled(resourcesProvider) || !placed) {
            lens.reset();
            content.draw(canvas);
            return;
        }
        if (dragging) {
            place();
            lensRect.set(heldLeft, resting.top, heldRight, resting.bottom);
        } else if (hasDrawn) {
            lensRect.set(AndroidUtilities.lerp(drawnLeft, heldLeft, release), resting.top, AndroidUtilities.lerp(drawnRight, heldRight, release), resting.bottom);
        } else {
            lensRect.set(heldLeft, resting.top, heldRight, resting.bottom);
        }
        final boolean moves = lens.step(lensRect.centerX());
        final float top = view.getScrollY(), bottom = top + view.getHeight();
        final float room = Math.max(0, Math.min(Math.min(resting.top - top, bottom - resting.bottom) - 1, dp(7)));
        lens.shape(lensRect, resting.top, resting.bottom, room);
        // the strip is cut by its parents
        final float left = view.getScrollX() + 1, right = view.getScrollX() + view.getWidth() - 1;
        if (lensRect.left < left) {
            lensRect.right = Math.max(lensRect.right + (left - lensRect.left) * .5f, left + lensRect.height());
            lensRect.left = left;
        }
        if (lensRect.right > right) {
            lensRect.left = Math.min(lensRect.left - (lensRect.right - right) * .5f, right - lensRect.height());
            lensRect.right = right;
        }
        lens.draw(canvas, lensRect, content, resourcesProvider);
        if (moves || !lens.isActive()) {
            view.postOnAnimation(host::redraw);
        }
    }

    /** The tab under the dragged bubble, null without a drag. */
    public View getHoveredTab() {
        return dragging ? hovered : null;
    }

    /** Moves the bubble the strip is about to draw to where the finger has it. */
    public void apply(RectF bubble) {
        if (bubble.height() > 0) {
            resting.top = bubble.top;
            resting.bottom = bubble.bottom;
            hasResting = true;
        }
        if (lens.isActive() && hasResting) {
            if (bubble.width() > 0) {
                hasDrawn = true;
                drawnLeft = bubble.left;
                drawnRight = bubble.right;
            }
            bubble.left = bubble.right = bubble.centerX();
            return;
        }
        if (dragging) {
            place();
            bubble.left = heldLeft;
            bubble.right = heldRight;
            return;
        }
        hasDrawn = bubble.width() > 0;
        drawnLeft = bubble.left;
        drawnRight = bubble.right;
        if (release > 0f) {
            if (!hasDrawn) {
                bubble.left = heldLeft;
                bubble.right = heldRight;
            } else {
                bubble.left = AndroidUtilities.lerp(bubble.left, heldLeft, release);
                bubble.right = AndroidUtilities.lerp(bubble.right, heldRight, release);
            }
        }
    }

    /** For {@link View#dispatchTouchEvent} of the strip, children is its super. */
    public boolean dispatch(MotionEvent ev, Dispatch children) {
        final int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (dragging) {
                finish(false);
            }
            swallow = false;
            final View selected = host.getSelectedTab();
            pending = false;
            if (selected != null) {
                final float x = host.toTabsX(ev.getX());
                pending = x >= selected.getX() && x <= selected.getX() + selected.getWidth();
                startX = ev.getX();
                startY = ev.getY();
            }
        } else if (dragging || swallow) {
            if (dragging) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    touchX = ev.getX();
                    updateHovered();
                    finish(action == MotionEvent.ACTION_UP);
                } else {
                    touchX = ev.getX();
                    updateHovered();
                    host.redraw();
                }
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                swallow = false;
            }
            return true;
        } else if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            pending = false;
        } else if (action == MotionEvent.ACTION_MOVE && pending) {
            final float dx = Math.abs(ev.getX() - startX), dy = Math.abs(ev.getY() - startY);
            final float slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
            if (dy > slop && dy >= dx || host.hasLongPress() && ev.getEventTime() - ev.getDownTime() >= ViewConfiguration.getLongPressTimeout()) {
                pending = false;
            } else if (dx > slop && dx > dy) {
                pending = false;
                if (start(ev)) {
                    final MotionEvent cancel = MotionEvent.obtain(ev);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    children.run(cancel);
                    cancel.recycle();
                    return true;
                }
            }
        }
        return children.run(ev);
    }

    private boolean start(MotionEvent ev) {
        final View selected = host.getSelectedTab();
        if (selected == null) {
            return false;
        }
        if (releaseAnimator != null) {
            releaseAnimator.cancel();
        }
        release = 0f;
        final float center = centerOf(selected);
        shift = hasDrawn ? (drawnLeft + drawnRight) / 2f - center : 0f;
        extraWidth = hasDrawn ? (drawnRight - drawnLeft) - selected.getWidth() : 0f;
        if (Math.abs(shift) > dp(24)) {
            // it was drawn elsewhere, e.g. before a scroll
            shift = 0f;
        }
        startedFrom = hovered = selected;
        touchX = ev.getX();
        grabOffset = center - host.toTabsX(startX);
        dragging = true;
        if (AsteraLiquidBubble.isEnabled(provider)) {
            lens.setLifted(true);
        }
        if (view.getParent() != null) {
            view.getParent().requestDisallowInterceptTouchEvent(true);
        }
        haptic(HapticFeedbackConstants.LONG_PRESS);
        place();
        view.removeCallbacks(frame);
        view.postOnAnimation(frame);
        host.redraw();
        return true;
    }

    private void finish(boolean open) {
        place();
        dragging = false;
        lens.setLifted(false);
        swallow = true;
        view.removeCallbacks(frame);
        final View target = hovered, from = startedFrom;
        hovered = startedFrom = null;

        release = 1f;
        releaseAnimator = ValueAnimator.ofFloat(1f, 0f);
        releaseAnimator.setDuration(RELEASE_MS);
        releaseAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        releaseAnimator.addUpdateListener(a -> {
            release = (float) a.getAnimatedValue();
            host.redraw();
        });
        releaseAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (releaseAnimator == animation) {
                    releaseAnimator = null;
                    release = 0f;
                    host.redraw();
                }
            }
        });
        releaseAnimator.start();

        if (open && target != null && target != from && target.getParent() == host.getTabs()) {
            host.openTab(target);
        }
        host.redraw();
    }

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            if (!dragging) {
                return;
            }
            if (!view.isAttachedToWindow()) {
                finish(false);
                return;
            }
            // the bubble comes to stand under the finger, wherever it was taken
            grabOffset *= 0.86f;
            final float edge = Math.min(dp(56), view.getWidth() / 5f);
            float speed = 0;
            if (touchX < edge) {
                speed = -(edge - touchX) / edge;
            } else if (touchX > view.getWidth() - edge) {
                speed = (touchX - (view.getWidth() - edge)) / edge;
            }
            if (speed != 0) {
                final int dx = Math.round(Math.max(-1f, Math.min(1f, speed)) * dp(9));
                if (dx != 0) {
                    host.scrollTabs(dx);
                }
            }
            updateHovered();
            host.redraw();
            view.postOnAnimation(this);
        }
    };

    private static float centerOf(View tab) {
        return tab.getX() + tab.getWidth() / 2f;
    }

    private float getCenter() {
        return host.toTabsX(touchX) + grabOffset;
    }

    private void updateHovered() {
        final ViewGroup tabs = host.getTabs();
        final float x = getCenter();
        View nearest = null;
        float distance = Float.MAX_VALUE;
        for (int i = 0; i < tabs.getChildCount(); i++) {
            final View tab = tabs.getChildAt(i);
            if (tab.getVisibility() != View.VISIBLE || tab.getWidth() == 0 || !host.isTab(tab)) {
                continue;
            }
            final float d = Math.abs(centerOf(tab) - x);
            if (d < distance) {
                distance = d;
                nearest = tab;
            }
        }
        if (nearest != null && nearest != hovered) {
            hovered = nearest;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
        }
    }

    /** Between the centers of two tabs the bubble goes from the width of one to the width of the other. */
    private void place() {
        final ViewGroup tabs = host.getTabs();
        float x = getCenter();
        View before = null, after = null;
        for (int i = 0; i < tabs.getChildCount(); i++) {
            final View tab = tabs.getChildAt(i);
            if (tab.getVisibility() != View.VISIBLE || tab.getWidth() == 0 || !host.isTab(tab)) {
                continue;
            }
            final float center = centerOf(tab);
            if (center <= x && (before == null || center > centerOf(before))) {
                before = tab;
            }
            if (center >= x && (after == null || center < centerOf(after))) {
                after = tab;
            }
        }
        if (before == null && after == null) {
            return;
        }
        final float width;
        if (before == null || after == null) {
            final View last = before != null ? before : after;
            x = centerOf(last);
            width = last.getWidth();
        } else {
            final float from = centerOf(before), to = centerOf(after);
            width = to - from < 1f ? before.getWidth() : AndroidUtilities.lerp((float) before.getWidth(), (float) after.getWidth(), (x - from) / (to - from));
        }
        final float half = Math.max(dp(8), (width + extraWidth) / 2f);
        heldLeft = x + shift - half;
        heldRight = x + shift + half;
    }

    private void haptic(int type) {
        try {
            view.performHapticFeedback(type);
        } catch (Exception ignore) {
        }
    }
}
