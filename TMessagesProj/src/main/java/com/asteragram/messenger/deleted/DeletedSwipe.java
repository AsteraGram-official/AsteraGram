package com.asteragram.messenger.deleted;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.asteragram.messenger.ExteraConfig;
import com.asteragram.messenger.preferences.home.HomeColors;
import com.asteragram.messenger.preferences.home.PageIcon;
import com.asteragram.messenger.utils.system.VibratorUtils;
import com.asteragram.messenger.utils.ui.AsteraGlassShape;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.RecyclerListView;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * AsteraGram: a message of the archive goes to the right under the finger, with its card, and a glass plate with a bin opens
 * in its place. Past the threshold the message is erased. The very edge of the screen stays for the way back.
 */
public final class DeletedSwipe extends RecyclerView.ItemDecoration implements RecyclerView.OnItemTouchListener {

    public interface Listener {
        /** The row has left the screen. Its place stays empty until the list is updated. */
        void onSwiped(View row);
    }

    private final RecyclerListView list;
    private final Theme.ResourcesProvider resourcesProvider;
    private final Listener listener;
    private final int slop, minVelocity;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF(), card = new RectF();
    private final Set<View> described = Collections.newSetFromMap(new WeakHashMap<>());

    // the finger
    private View candidate;
    private int pointer;
    private float downX, downY;
    private VelocityTracker velocity;
    // the row that is moved by the finger, or goes back or away after it
    private View row;
    private boolean swiping, armed;
    private ValueAnimator settle, arming;
    private float arm;
    // the plate of a row which has gone
    private ValueAnimator closing;
    private float ghostTop, ghostHeight, ghost;

    public DeletedSwipe(RecyclerListView list, Theme.ResourcesProvider resourcesProvider, Listener listener) {
        this.list = list;
        this.resourcesProvider = resourcesProvider;
        this.listener = listener;
        final ViewConfiguration configuration = ViewConfiguration.get(list.getContext());
        slop = configuration.getScaledTouchSlop();
        minVelocity = dp(900);
        list.addItemDecoration(this);
        list.addOnItemTouchListener(this);
        list.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
            @Override
            public void onChildViewAttachedToWindow(@NonNull View view) {
                describe(view);
            }

            @Override
            public void onChildViewDetachedFromWindow(@NonNull View view) {
                if (view instanceof DeletedEntryCell) {
                    reset(view);
                }
            }
        });
        // the card belongs to the list: it has to go with the row
        list.setSectionsBackgroundDrawer((canvas, place, topRadius, bottomRadius, alpha) -> {
            card.set(place);
            if (row != null && card.centerY() > row.getY() && card.centerY() < row.getY() + row.getHeight()) {
                card.offset(row.getTranslationX(), 0);
            }
            list.drawBackgroundRect(canvas, card, topRadius, bottomRadius, alpha);
        });
    }

    /** Whether this touch is for the rows and not for the way back to the last page. */
    public boolean takes(MotionEvent event) {
        final int[] place = new int[2];
        list.getLocationOnScreen(place);
        return rowAt(event.getRawX() - place[0], event.getRawY() - place[1]) != null;
    }

    private View rowAt(float x, float y) {
        if (x <= edge() || y < list.getPaddingTop()) {
            return null;
        }
        final View view = list.findChildViewUnder(x, y);
        return view instanceof DeletedEntryCell ? view : null;
    }

    /** The gesture of Android itself begins here, if the phone has it on. */
    private int edge() {
        int edge = dp(24);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            final WindowInsets insets = list.getRootWindowInsets();
            if (insets != null) {
                edge = Math.max(edge, insets.getSystemGestureInsets().left);
            }
        }
        return edge;
    }

    private float threshold() {
        return Math.min(list.getWidth() * .36f, dp(132));
    }

    // the finger

    @Override
    public boolean onInterceptTouchEvent(@NonNull RecyclerView view, @NonNull MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                candidate = null;
                swiping = false;
                if (row != null || list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE || list.isAnimating()) {
                    break;
                }
                candidate = rowAt(event.getX(), event.getY());
                if (candidate != null) {
                    pointer = event.getPointerId(0);
                    downX = event.getX();
                    downY = event.getY();
                    if (velocity == null) {
                        velocity = VelocityTracker.obtain();
                    }
                    velocity.clear();
                    velocity.addMovement(event);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                final int index = candidate == null ? -1 : event.findPointerIndex(pointer);
                if (index < 0) {
                    break;
                }
                velocity.addMovement(event);
                final float dx = event.getX(index) - downX, dy = Math.abs(event.getY(index) - downY);
                if (dx < -slop || dy > slop && dy > dx || list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
                    candidate = null;
                } else if (dx > slop && dx > dy * 1.4f && candidate.getParent() == list) {
                    row = candidate;
                    candidate = null;
                    swiping = true;
                    armed = false;
                    arm = 0;
                    downX += slop;
                    // takes the touch from the press of the row and from all that is above the list
                    list.requestDisallowInterceptTouchEvent(true);
                    move(event.getX(index) - downX);
                    return true;
                }
                break;
            default:
                candidate = null;
        }
        return false;
    }

    @Override
    public void onTouchEvent(@NonNull RecyclerView view, @NonNull MotionEvent event) {
        if (!swiping || row == null) {
            return;
        }
        velocity.addMovement(event);
        final int index = event.findPointerIndex(pointer);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (index >= 0) {
                    move(event.getX(index) - downX);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == pointer) {
                    release(0);
                }
                break;
            case MotionEvent.ACTION_UP:
                velocity.computeCurrentVelocity(1000);
                release(velocity.getXVelocity(pointer));
                break;
            case MotionEvent.ACTION_CANCEL:
                setArmed(false);
                release(0);
                break;
        }
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
    }

    private void move(float x) {
        row.setTranslationX(Math.max(0, x));
        setArmed(x > threshold());
        list.invalidate();
    }

    private void setArmed(boolean value) {
        if (armed == value) {
            return;
        }
        armed = value;
        if (value && ExteraConfig.getInAppVibration()) {
            list.performHapticFeedback(VibratorUtils.getType(HapticFeedbackConstants.KEYBOARD_TAP), HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        }
        if (arming != null) {
            arming.cancel();
        }
        arming = ValueAnimator.ofFloat(arm, value ? 1f : 0f);
        arming.setDuration(value ? 260 : 180);
        arming.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        arming.addUpdateListener(a -> {
            arm = (float) a.getAnimatedValue();
            list.invalidate();
        });
        arming.start();
    }

    private void release(float speed) {
        swiping = false;
        final boolean away = armed ? speed > -minVelocity / 3f : speed > minVelocity && row.getTranslationX() > dp(36);
        if (away) {
            setArmed(true);
        }
        finish(away);
    }

    private void finish(boolean away) {
        final View view = row;
        final float from = view.getTranslationX(), to = away ? list.getWidth() : 0;
        settle = ValueAnimator.ofFloat(from, to);
        settle.setDuration(away ? 240 : 320);
        settle.setInterpolator(away ? CubicBezierInterpolator.EASE_OUT : CubicBezierInterpolator.EASE_OUT_QUINT);
        settle.addUpdateListener(a -> {
            view.setTranslationX((float) a.getAnimatedValue());
            list.invalidate();
        });
        settle.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (row != view) {
                    return; // the list has taken the row meanwhile
                }
                settle = null;
                row = null;
                if (away) {
                    // the list fades what it removes, with its card: of this one nothing is left to see
                    view.setAlpha(0f);
                    close(view.getTop(), view.getHeight());
                    listener.onSwiped(view);
                } else {
                    view.setTranslationX(0);
                }
                list.invalidate();
            }
        });
        settle.start();
    }

    /** Erases the row without the finger. */
    private boolean erase(View view) {
        if (row != null || view.getParent() != list) {
            return false;
        }
        row = view;
        arm = 0;
        armed = false;
        setArmed(true);
        finish(true);
        return true;
    }

    private void describe(View view) {
        if (view instanceof DeletedEntryCell && described.add(view)) {
            ViewCompat.addAccessibilityAction(view, LocaleController.getString(R.string.Delete), (v, arguments) -> erase(v));
        }
    }

    /** The view goes back to the list and may become any other message. */
    private void reset(View view) {
        if (row == view) {
            row = null;
            swiping = false;
            if (settle != null) {
                settle.cancel();
                settle = null;
            }
        }
        if (view.getTranslationX() != 0) {
            view.setTranslationX(0);
            view.setAlpha(1f);
        }
    }

    // the plate

    private void close(float top, float height) {
        if (closing != null) {
            closing.cancel();
        }
        ghostTop = top;
        ghostHeight = height;
        ghost = 1f;
        closing = ValueAnimator.ofFloat(1f, 0f);
        closing.setDuration(300);
        closing.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        closing.addUpdateListener(a -> {
            ghost = (float) a.getAnimatedValue();
            list.invalidate();
        });
        closing.start();
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (ghost > 0) {
            rect.set(dp(12), ghostTop, parent.getWidth() - dp(12), ghostTop + ghostHeight * ghost);
            canvas.saveLayerAlpha(rect, (int) (255 * Math.min(1f, ghost * 1.4f)));
            drawPlate(canvas, rect, 1f);
            canvas.restore();
        }
        if (row != null && row.getTranslationX() > 0) {
            rect.set(row.getLeft(), row.getY(), Math.min(row.getX() - dp(6), row.getRight()), row.getY() + row.getHeight());
            drawPlate(canvas, rect, arm);
        }
    }

    private void drawPlate(Canvas canvas, RectF plate, float arm) {
        if (plate.width() <= dp(2) || plate.height() <= dp(2)) {
            return;
        }
        final HomeColors colors = new HomeColors(resourcesProvider);
        final float radius = Math.min(dp(ExteraConfig.getSectionRadiusDp()), Math.min(plate.width(), plate.height()) / 2f);
        final int clear = colors.dark ? 0x80262626 : 0x80ffffff, red = ColorUtils.setAlphaComponent(HomeColors.RED, colors.dark ? 0xB3 : 0xE6);
        final int color = ColorUtils.blendARGB(clear, red, arm);
        if (!AsteraGlassShape.draw(canvas, plate, radius, color)) {
            paint.setColor(ColorUtils.blendARGB(colors.plain, HomeColors.RED, arm));
            canvas.drawRoundRect(plate, radius, radius, paint);
        }
        // the bin comes when there is room for it, and jumps a little when it is time to let go
        final float shown = Math.max(0, Math.min(1f, (plate.width() - dp(20)) / dp(34)));
        if (shown <= 0) {
            return;
        }
        final float jump = (float) Math.sin(Math.PI * arm);
        paint.setColor(ColorUtils.setAlphaComponent(ColorUtils.blendARGB(colors.ink, 0xFFFFFFFF, arm), (int) (255 * shown)));
        canvas.save();
        canvas.clipRect(plate);
        canvas.rotate(-9f * jump, plate.centerX(), plate.centerY());
        PageIcon.BIN.draw(canvas, plate.centerX(), plate.centerY(), dpf2(24) * (.6f + .4f * shown + .1f * arm + .12f * jump), paint);
        canvas.restore();
    }
}
