package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.text.TextUtils;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.util.ArrayList;

/** The way through the proxy: off, connecting, on, and a radar while a proxy is looked for. */
@SuppressLint("ViewConstructor")
public final class ProxyRadar extends PageScene {

    public static final int OFF = 0, CONNECTING = 1, ON = 2, FINDING = 3;

    private static final float MIDDLE = 138;
    private static final float[][] PLACES = { { -104, -76 }, { 108, -68 }, { -128, 52 }, { 130, 58 }, { -42, -108 }, { 70, 108 }, { -72, 114 }, { 52, -112 } };

    private static final class Blip {
        final int place, ping;
        final long since;

        Blip(int place, int ping) {
            this.place = place;
            this.ping = ping;
            since = SystemClock.uptimeMillis();
        }
    }

    private final ArrayList<Blip> blips = new ArrayList<>();
    private final Smooth on = new Smooth(0, 620, HomeMotion.SPRING), round = new Smooth(0, 480, HomeMotion.SPRING_SOFT), sweep = new Smooth(0, 400, EASE), connecting = new Smooth(0, 300, EASE);
    private final Matrix turn = new Matrix();
    private SweepGradient ray;
    private int state;
    private CharSequence words = "", wordsBefore = "";
    private long wordsSince;
    private int answers;
    /** the best of the found goes into the middle */
    private long wonAt;
    private Blip winner;

    public ProxyRadar(Context context) {
        super(context, 300, 312);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        }
    }

    public void setState(int state, CharSequence words) {
        if (this.state != state) {
            if (this.state == FINDING) {
                winner = null;
                if (state == ON || state == CONNECTING) {
                    for (Blip blip : blips) {
                        if (blip.ping >= 0 && (winner == null || blip.ping < winner.ping)) {
                            winner = blip;
                        }
                    }
                }
                wonAt = SystemClock.uptimeMillis();
            }
            if (state == FINDING) {
                blips.clear();
                winner = null;
                wonAt = 0;
                answers = 0;
            }
            this.state = state;
            on.set(state == ON ? 1 : 0);
            round.set(state == ON ? 1 : 0);
            sweep.set(state == FINDING ? 1 : 0);
            connecting.set(state == CONNECTING ? 1 : 0);
        }
        if (!TextUtils.equals(this.words, words)) {
            wordsBefore = this.words;
            this.words = words;
            wordsSince = isAttachedToWindow() && HomeMotion.isAllowed() ? SystemClock.uptimeMillis() : 0;
            setContentDescription(words);
        }
        invalidate();
    }

    /** One more proxy was checked: its ping, or less than 0 if it doesn't work. */
    public void addAnswer(int ping) {
        if (state != FINDING) {
            return;
        }
        if (blips.size() >= PLACES.length) {
            // those that don't work make room first
            int old = 0;
            for (int i = 0; i < blips.size(); i++) {
                if (blips.get(i).ping < 0) {
                    old = i;
                    break;
                }
            }
            blips.remove(old);
        }
        int place = answers++ % PLACES.length;
        for (int tries = 0; tries < PLACES.length && isTaken(place); tries++) {
            place = (place + 1) % PLACES.length;
        }
        blips.add(new Blip(place, ping));
        invalidate();
    }

    private boolean isTaken(int place) {
        for (Blip blip : blips) {
            if (blip.place == place) {
                return true;
            }
        }
        return false;
    }

    /** From green to red. */
    public static int colorOf(long ping) {
        return ping < 120 ? 0xFF16B34A : ping < 300 ? 0xFFF59A00 : 0xFFFF3B30;
    }

    /** How long the bar of a proxy is. */
    public static float partOf(long ping) {
        return Math.max(.08f, Math.min(1f, 1.06f - ping / 700f));
    }

    @Override
    protected void onColors() {
        ray = null;
    }

    @Override
    protected void render(Canvas canvas, float width, float time, long now) {
        final float x = width / 2f, y = MIDDLE, live = on.get(), rounded = HomeMotion.clamp(round.get()), finds = sweep.get(), waits = connecting.get();
        final int[] rings = { 45, 88, 131 };
        for (int i = 0; i < 3; i++) {
            final float beat = now == 0 ? 0 : wave(now, 2400, -i * .1f) * HomeMotion.clamp(live);
            final float r = rings[i] * (1 + .05f * beat);
            canvas.drawCircle(x, y, r, line(alpha(i == 1 ? colors.b : colors.a, (i == 2 ? .42f : .75f) * (1 - .3f * beat)), 1.5f));
        }
        if (now != 0 && finds > 0) {
            if (ray == null) {
                ray = new SweepGradient(0, 0, new int[] { colors.b & 0xFFFFFF, colors.b & 0xFFFFFF, alpha(colors.b, .6f) }, new float[] { 0, .58f, 1 });
            }
            turn.setRotate(now % 1500 / 1500f * 360);
            turn.postTranslate(x, y);
            ray.setLocalMatrix(turn);
            fill(alpha(0xFFFFFFFF, finds)).setShader(ray);
            canvas.drawCircle(x, y, 131, fill);
            fill.setShader(null);
        }
        if (now != 0 && waits > 0) {
            rect.set(x - 45, y - 45, x + 45, y + 45);
            canvas.drawArc(rect, now % 1100 / 1100f * 360, 90, false, line(alpha(colors.b, waits), 4));
        }

        // the phone, the line and the plane
        if (live > .01f) {
            final float shown = HomeMotion.clamp(live), side = Math.min(x - 30, 150);
            final float from = x - side + 24, to = x + side - 24;
            for (float d = 0; d < 1; d += 6 / (to - from)) {
                if (d <= shown) {
                    canvas.drawCircle(from + (to - from) * d, y, 1.1f, fill(alpha(colors.a, .8f * shown)));
                }
            }
            if (now != 0) {
                for (int i = 0; i < 3; i++) {
                    final float t = (now % 1500 / 1500f + i / 3f) % 1f, px = from + (to - from) * t, seen = shown * HomeMotion.clamp(Math.min(t, 1 - t) * 8);
                    canvas.drawCircle(px, y, 7, fill(alpha(colors.b, .28f * seen)));
                    canvas.drawCircle(px, y, 4, fill(alpha(colors.b, seen)));
                }
            }
            for (int i = 0; i < 2; i++) {
                final float px = x + (i == 0 ? -1 : 1) * (side - 70 * (1 - live)), r = 26 * (.3f + .7f * live);
                rect.set(px - r, y - r, px + r, y + r);
                fill(0xFF45C8FF, 0xFF1677FF, rect.left, rect.top, rect.right, rect.bottom).setAlpha(Math.round(255 * shown));
                canvas.drawCircle(px, y, r, fill);
                icon(canvas, i == 0 ? PageIcon.PHONE : PageIcon.PLANE, px, y, r, alpha(0xFFFFFFFF, shown), 2);
            }
        }

        final float half = 33 * (1 + .12f * live);
        rect.set(x - half, y - half, x + half, y + half);
        final float corner = HomeMotion.mix(22, half, rounded);
        canvas.drawRoundRect(rect, corner, corner, fill(colors.glass ? alpha(colors.a, .22f) : androidx.core.graphics.ColorUtils.blendARGB(colors.plain, colors.a, .18f)));
        if (rounded > 0) {
            fill(colors.a, colors.b, rect.left, rect.top, rect.right, rect.bottom).setAlpha(Math.round(255 * rounded));
            canvas.drawRoundRect(rect, corner, corner, fill);
        }
        canvas.drawRoundRect(rect, corner, corner, line(alpha(colors.a, 1 - rounded), 1.5f));
        icon(canvas, PageIcon.SHIELD, x, y, 33, androidx.core.graphics.ColorUtils.blendARGB(colors.readable(colors.a, .2f), 0xFFFFFFFF, rounded), 2);

        drawBlips(canvas, x, y);

        final float in = wordsSince == 0 ? 1 : HomeMotion.clamp((SystemClock.uptimeMillis() - wordsSince) / 340f);
        if (in < 1) {
            words(15, false, alpha(colors.sub, 1 - in));
            center(canvas, wordsBefore, x, 296 - 8 * in, width - 30);
            postInvalidateOnAnimation();
        }
        words(15, state == ON, alpha(state == ON ? colors.ink : colors.sub, in));
        center(canvas, words, x, 296 + 8 * (1 - in), width - 30);
    }

    private void drawBlips(Canvas canvas, float x, float y) {
        final long time = SystemClock.uptimeMillis();
        final float end = wonAt == 0 ? 0 : HomeMotion.clamp((time - wonAt) / (HomeMotion.isAllowed() ? 820f : 1f));
        if (end >= 1) {
            blips.clear();
            wonAt = 0;
            return;
        }
        boolean moves = wonAt != 0;
        for (Blip blip : blips) {
            final float t = HomeMotion.clamp((time - blip.since) / 420f);
            moves |= t < 1;
            float px = x + PLACES[blip.place][0], py = y + PLACES[blip.place][1], scale = HomeMotion.SPRING.getInterpolation(t), shown = HomeMotion.clamp(t * 3);
            if (wonAt != 0) {
                if (blip == winner) {
                    final float go = HomeMotion.EASE.getInterpolation(HomeMotion.part(end, .35f, 1));
                    px = HomeMotion.mix(px, x, go);
                    py = HomeMotion.mix(py, y, go);
                    scale = (1 + .5f * HomeMotion.part(end, 0, .35f)) * (1 - .85f * go);
                } else {
                    shown *= 1 - HomeMotion.clamp(end * 2.2f);
                    scale *= 1 - .6f * HomeMotion.clamp(end * 2.2f);
                }
            }
            if (shown <= 0) {
                continue;
            }
            canvas.save();
            canvas.scale(scale, scale, px, py);
            if (blip.ping < 0) {
                canvas.drawCircle(px, py, 4, fill(alpha(colors.sub, .55f * shown)));
            } else {
                final int color = colorOf(blip.ping);
                words(13, true, alpha(0xFFFFFFFF, shown));
                final CharSequence value = LocaleController.formatString(R.string.AsteraProxyMs, blip.ping);
                final float half = text.measureText(value, 0, value.length()) / 2f + 10;
                rect.set(px - half, py - 14, px + half, py + 14);
                bright(color, rect.left, rect.top, rect.right, rect.bottom).setAlpha(Math.round(255 * shown));
                canvas.drawRoundRect(rect, 14, 14, fill);
                center(canvas, value, px, py, 100);
            }
            canvas.restore();
        }
        if (moves) {
            postInvalidateOnAnimation();
        }
    }
}
