package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

/** Three phones, one for each theme: turned with the finger like cards, the one in front is chosen. */
@SuppressLint("ViewConstructor")
public final class ThemePhones extends PageScene {

    public interface Listener {
        void onPick(int index);
    }

    private static final float WIDTH = 198, HEIGHT = 372, STEP = 142;
    private static final int COUNT = 3;
    private static final long TALK = 9000;

    /** a theme as it is on its phone */
    private static final class Look {
        final int top, bottom, edge, bar, ink, sub, in, inInk, inLine, out, outInk, send, arrow;

        Look(int top, int bottom, int edge, int bar, int ink, int sub, int in, int inInk, int inLine, int out, int outInk, int send, int arrow) {
            this.top = top;
            this.bottom = bottom;
            this.edge = edge;
            this.bar = bar;
            this.ink = ink;
            this.sub = sub;
            this.in = in;
            this.inInk = inInk;
            this.inLine = inLine;
            this.out = out;
            this.outInk = outInk;
            this.send = send;
            this.arrow = arrow;
        }
    }

    private final Look[] looks = {
        new Look(0xFF404044, 0xFF050506, 0xFF6E6E74, 0, 0xFFFFFFFF, 0xFFB4B4BA, 0x26FFFFFF, 0xFFFFFFFF, 0x57FFFFFF, 0xFFFFFFFF, 0xFF0C0C0D, 0xFFFFFFFF, 0xFF0C0C0D),
        new Look(0xFFF6F6F7, 0xFFC9C9CC, 0xFF2A2A2C, 0, 0xFF0C0C0D, 0xFF5A5A60, 0x8CFFFFFF, 0xFF0C0C0D, 0x2E000000, 0xFF0C0C0D, 0xFFFFFFFF, 0xFF0C0C0D, 0xFFFFFFFF),
        new Look(0xFFCFE2EE, 0xFFA9CBB8, 0xFF2A2A2C, Theme.getDefaultColor(Theme.key_actionBarDefault) | 0xFF000000, 0xFFFFFFFF, 0xFFD5E8F7, 0xFFFFFFFF, 0xFF1B1B1D, 0, 0xFFE4FCCF, 0xFF1B1B1D, 0xFF2E9BEA, 0xFFFFFFFF),
    };
    private final CharSequence[] names = { getString(R.string.AsteraThemePickerNoir), getString(R.string.AsteraThemePickerCloud), getString(R.string.AsteraThemePickerTelegram) };
    private final CharSequence[] abouts = { getString(R.string.AsteraThemeNoirInfo), getString(R.string.AsteraThemeCloudInfo), getString(R.string.AsteraThemeTelegramInfo) };
    private final CharSequence[] talk = { getString(R.string.AsteraThemeTalk1), getString(R.string.AsteraThemeTalk2), getString(R.string.AsteraThemeTalk3), getString(R.string.AsteraLookFriendText) };
    private final CharSequence friend = getString(R.string.AsteraLookFriend), online = getString(R.string.Online), hint = getString(R.string.TypeMessage);
    private final Listener listener;
    private final Camera camera = new Camera();
    private final Matrix matrix = new Matrix();
    private final int slop;

    private int chosen;
    /** which phone is in front, and where it goes */
    private float at, to, speed;
    private long last;
    private float downX, downY, downAt;
    private boolean dragged, down;

    public ThemePhones(Context context, int chosen, Listener listener) {
        super(context, 300, 452);
        this.listener = listener;
        this.chosen = chosen;
        at = to = chosen;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        camera.setLocation(0, 0, -13);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(names[chosen]);
    }

    /** The theme is another one now: its phone comes to the front. */
    public void setChosen(int index) {
        chosen = index;
        setContentDescription(names[index]);
        go(index);
    }

    private void go(float value) {
        to = value;
        if (!isAttachedToWindow() || !HomeMotion.isAllowed()) {
            at = to;
            speed = 0;
        }
        invalidate();
    }

    /** A spring to the next place. */
    private void move() {
        final long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? .016f : Math.min(.05f, (now - last) / 1000f);
        last = now;
        for (; dt > 0; dt -= .008f) {
            final float step = Math.min(dt, .008f);
            speed += ((to - at) * 200 - speed * 20) * step;
            at += speed * step;
        }
        if (Math.abs(to - at) < .0008f && Math.abs(speed) < .004f) {
            at = to;
            speed = 0;
            last = 0;
        } else {
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void render(Canvas canvas, float width, float time, long now) {
        if (at != to || speed != 0) {
            move();
        }
        final int front = Math.round(HomeMotion.clamp(at / (COUNT - 1)) * (COUNT - 1));
        for (int far = COUNT; far >= 0; far--) {
            for (int i = 0; i < COUNT; i++) {
                if (Math.abs(i - front) == far) {
                    phone(canvas, i, width / 2f, 8, now);
                }
            }
        }
        for (int i = 0; i < COUNT; i++) {
            final float shown = HomeMotion.clamp(1f - Math.abs(i - at) * 2f);
            if (shown <= 0) {
                continue;
            }
            final float x = width / 2f + (i - at) * 60;
            words(23, true, alpha(colors.ink, shown));
            center(canvas, names[i], x, 406, width - 40);
            words(14.5f, false, alpha(colors.sub, shown));
            center(canvas, abouts[i], x, 431, width - 30);
        }
    }

    private void phone(Canvas canvas, int index, float x, float y, long now) {
        final float d = index - at, away = Math.min(1.6f, Math.abs(d));
        if (away > 1.55f && Math.abs(d) > 2.2f) {
            return;
        }
        final Look look = looks[index];
        canvas.save();
        canvas.translate(x + d * STEP, y + HEIGHT / 2f);
        camera.save();
        camera.translate(0, 0, away * 150);
        camera.rotateY(Math.max(-50, Math.min(50, d * 34)));
        camera.getMatrix(matrix);
        camera.restore();
        canvas.concat(matrix);
        canvas.translate(-WIDTH / 2f, -HEIGHT / 2f);

        // the light of the page under the phone
        for (int i = 3; i > 0; i--) {
            rect.set(-i * 3, 6, WIDTH + i * 3, HEIGHT + 4 + i * 4);
            canvas.drawRoundRect(rect, 40 + i * 2, 40 + i * 2, fill(alpha(colors.dark ? 0xFF000000 : 0xFF202024, .09f)));
        }
        rect.set(0, 0, WIDTH, HEIGHT);
        canvas.drawRoundRect(rect, 38, 38, fill(0xFF0B0B0C));
        rect.inset(.8f, .8f);
        canvas.drawRoundRect(rect, 37.2f, 37.2f, line(look.edge, 1.6f));
        rect.set(6, 6, WIDTH - 6, HEIGHT - 6);
        canvas.drawRoundRect(rect, 32, 32, fill(look.top, look.bottom, 6, 6, WIDTH * .7f, HEIGHT * .9f));

        if (look.bar != 0) {
            canvas.save();
            canvas.clipRect(0, 0, WIDTH, 62);
            rect.set(6, 6, WIDTH - 6, 120);
            canvas.drawRoundRect(rect, 32, 32, fill(look.bar));
            canvas.restore();
        }
        avatar(canvas, friend.subSequence(0, 1), 0, 32, 39, 14);
        words(13, true, look.ink);
        line(canvas, friend, 53, 32, 110);
        words(10.5f, false, look.sub);
        line(canvas, online, 53, 47, 110);

        // the talk goes on on the phone in front
        final boolean talks = now != 0 && Math.abs(d) < .5f;
        final float ms = talks ? now % TALK : TALK;
        float top = 74;
        for (int i = 0; i < talk.length; i++) {
            final float in = talks ? HomeMotion.part(ms, 250 + i * 1150, 700 + i * 1150) : 1f;
            final float out = talks ? 1f - HomeMotion.part(ms, TALK - 450, TALK - 100) : 1f;
            top += message(canvas, look, talk[i], top, i % 2 == 1, in, out) + 8;
        }
        if (talks) {
            final float in = HomeMotion.part(ms, 250 + talk.length * 1150, 600 + talk.length * 1150), out = 1f - HomeMotion.part(ms, TALK - 450, TALK - 100);
            if (in * out > 0) {
                shape(canvas, look, 14, top, 62, top + 27, false, in * out);
                for (int i = 0; i < 3; i++) {
                    canvas.drawCircle(28 + i * 10, top + 13.5f - 3 * wave(now, 900, -i * .16f), 2.4f, fill(alpha(look.inInk, .75f * in * out)));
                }
            }
        }

        final float bottom = HEIGHT - 16;
        rect.set(14, bottom - 34, WIDTH - 14, bottom);
        canvas.drawRoundRect(rect, 17, 17, fill(look.bar != 0 ? 0xFFFFFFFF : look.in));
        if (look.inLine != 0) {
            rect.inset(.5f, .5f);
            canvas.drawRoundRect(rect, 16.5f, 16.5f, line(look.inLine, 1f));
        }
        words(12, false, look.bar != 0 ? 0xFF8E9399 : look.sub);
        line(canvas, hint, 27, bottom - 17, 106);
        canvas.drawCircle(WIDTH - 31, bottom - 17, 13, fill(look.send));
        icon(canvas, PageIcon.SEND, WIDTH - 31, bottom - 17, 16, look.arrow, 2);

        if (away > .02f) {
            rect.set(0, 0, WIDTH, HEIGHT);
            canvas.drawRoundRect(rect, 38, 38, fill(alpha(0xFF000000, away * .2f)));
        }
        canvas.restore();
    }

    private void shape(Canvas canvas, Look look, float left, float top, float right, float bottom, boolean mine, float alpha) {
        rect.set(left, top, right, bottom);
        final float r = Math.min(13.5f, (bottom - top) / 2f);
        canvas.drawRoundRect(rect, r, r, fill(alpha(mine ? look.out : look.in, alpha)));
        if (!mine && look.inLine != 0) {
            rect.inset(.5f, .5f);
            canvas.drawRoundRect(rect, r - .5f, r - .5f, line(alpha(look.inLine, alpha), 1f));
        }
    }

    /** A bubble with its words in one or two lines; it jumps out of its corner. */
    private float message(Canvas canvas, Look look, CharSequence value, float top, boolean mine, float in, float out) {
        words(12.5f, false, 0xFF000000);
        final float room = 122;
        final int cut = text.breakText(value, 0, value.length(), true, room, null);
        int first = value.length();
        if (cut < value.length()) {
            first = cut;
            while (first > 1 && value.charAt(first - 1) != ' ') {
                first--;
            }
            if (first <= 1) {
                first = cut;
            }
        }
        final boolean two = first < value.length();
        final CharSequence one = value.subSequence(0, first), other = two ? value.subSequence(first, value.length()) : "";
        final float wide = Math.min(room, Math.max(text.measureText(one, 0, one.length()), text.measureText(other, 0, other.length()))) + 20;
        final float height = two ? 43 : 27, left = mine ? WIDTH - 14 - wide : 14;
        final float shown = HomeMotion.clamp(in * 2.5f) * out;
        if (shown > 0) {
            canvas.save();
            final float size = .5f + .5f * HomeMotion.SPRING.getInterpolation(in);
            canvas.scale(size, size, mine ? WIDTH - 14 : 14, top + height);
            shape(canvas, look, left, top, left + wide, top + height, mine, shown);
            words(12.5f, false, alpha(mine ? look.outInk : look.inInk, shown));
            line(canvas, one, left + 10, top + 13.5f, room + 4);
            if (two) {
                line(canvas, other, left + 10, top + 29.5f, room + 4);
            }
            canvas.restore();
        }
        return height;
    }

    // touch

    private float unit() {
        return Math.min(AndroidUtilities.density, getWidth() / 300f);
    }

    /** So that the page isn't closed by the swipe that turns the phones back. */
    @Override
    public boolean canScrollHorizontally(int direction) {
        return direction < 0 ? to > .01f : to < COUNT - 1.01f;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (event.getY() > 388 * unit()) {
                    return false;
                }
                down = true;
                dragged = false;
                downX = event.getX();
                downY = event.getY();
                downAt = at;
                return true;
            case MotionEvent.ACTION_MOVE: {
                final float dx = event.getX() - downX;
                if (down && !dragged && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(event.getY() - downY) && (dx < 0 || downAt > .01f)) {
                    dragged = true;
                    downX = event.getX();
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragged) {
                    go(Math.max(-.3f, Math.min(COUNT - .7f, downAt - (event.getX() - downX) / (150 * unit()))));
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (!down) {
                    return false;
                }
                down = false;
                int index;
                if (dragged) {
                    index = Math.round(HomeMotion.clamp(to / (COUNT - 1)) * (COUNT - 1));
                } else {
                    final float x = (event.getX() - getWidth() / 2f) / unit();
                    index = Math.round(at) + (x > WIDTH / 2f ? 1 : x < -WIDTH / 2f ? -1 : 0);
                    index = Math.max(0, Math.min(COUNT - 1, index));
                }
                dragged = false;
                pick(index);
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                down = dragged = false;
                go(chosen);
                return true;
        }
        return true;
    }

    private void pick(int index) {
        go(index);
        if (index != chosen) {
            chosen = index;
            setContentDescription(names[index]);
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            listener.onPick(index);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        at = to;
        speed = 0;
        last = 0;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            pick(Math.max(0, Math.min(COUNT - 1, chosen + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1))));
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }
}
