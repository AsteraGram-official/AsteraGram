package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING_SOFT;
import static com.asteragram.messenger.preferences.home.HomeMotion.clamp;
import static com.asteragram.messenger.preferences.home.HomeMotion.mix;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.util.Random;

/** The drawings of the page with the mode of a ghost. */
@SuppressLint("ViewConstructor")
public final class GhostScenes {

    /** online, typing, read, stories */
    static final PageIcon[] ICONS = { PageIcon.ONLINE, PageIcon.TYPING, PageIcon.READ, PageIcon.EYE };

    private GhostScenes() {
    }

    /** The ghost eats what is hidden, and goes pale when nothing is left. The eyes look at the finger. */
    public static final class Hero extends PageScene {

        private static final float[][] PLACES = { { -122, -62 }, { 122, -62 }, { -134, 26 }, { 134, 26 } };
        private final Smooth[] eaten = new Smooth[4];
        private final Smooth gone = new Smooth(0, 800, EASE), gulp = new Smooth(0, 620, EASE), count = new Smooth(0, 420, SPRING_SOFT);
        private final Smooth eyeX = new Smooth(0, 420, EASE), eyeY = new Smooth(0, 420, EASE);
        private final Path body = new Path();
        private final DashPathEffect dash = new DashPathEffect(new float[] { 4, 5 }, 0);
        private final Random random = new Random();
        private LinearGradient shine;
        private CharSequence said = "", before = "";
        private long looked, gulpAt;
        private boolean held;

        public Hero(Context context, boolean[] hidden) {
            super(context, 340, 292);
            for (int i = 0; i < 4; i++) {
                eaten[i] = new Smooth(0, 700, EASE);
            }
            setState(hidden);
            before = said;
        }

        public void setState(boolean[] hidden) {
            int n = 0;
            for (int i = 0; i < 4; i++) {
                n += hidden[i] ? 1 : 0;
                if (hidden[i] && eaten[i].target() == 0) {
                    gulpAt = android.os.SystemClock.uptimeMillis() + 430;
                }
                eaten[i].set(hidden[i] ? 1 : 0);
            }
            gone.set(n == 4 ? 1 : 0);
            final CharSequence text = n == 0 ? getString(R.string.AsteraGhostSeen) : n == 4 ? getString(R.string.AsteraGhostUnseen) : LocaleController.formatString(R.string.AsteraGhostHiddenCount, n);
            if (!TextUtils.equals(text, said)) {
                before = said;
                said = text;
                count.set(count.target() + 1);
            }
            setContentDescription(said);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        @Override
        protected void onColors() {
            shine = null;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            final int action = event.getActionMasked();
            final float density = AndroidUtilities.density;
            final float x = (event.getX() - getWidth() / 2f) / density, y = event.getY() / density - 110;
            if (action == MotionEvent.ACTION_DOWN) {
                if (Math.abs(x) > 104 || Math.abs(y - 20) > 120) {
                    return false;
                }
                held = true;
                gulpAt = android.os.SystemClock.uptimeMillis();
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                held = false;
            }
            eyeX.set(Math.max(-7, Math.min(7, x / 13)));
            eyeY.set(Math.max(-5, Math.min(6, y / 13)));
            invalidate();
            return true;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float middle = width / 2f;
            if (now != 0 && !held && now - looked > 2600) {
                looked = now;
                eyeX.set(random.nextFloat() * 12 - 6);
                eyeY.set(random.nextFloat() * 8 - 3);
            }
            if (gulpAt != 0 && android.os.SystemClock.uptimeMillis() >= gulpAt) {
                gulpAt = 0;
                gulp.set(gulp.target() + 1);
            }
            // what is seen of the user, each goes into the ghost
            final float spread = Math.min(1f, (width - 80) / 2f / 134f);
            for (int i = 0; i < 4; i++) {
                final float in = eaten[i].get();
                if (in >= 1) {
                    continue;
                }
                final float x = middle + PLACES[i][0] * spread * (1 - in), y = 128 + mix(PLACES[i][1], 22, in) - 5 * wave(now, 4200, i * .25f);
                final float size = 52 * mix(1f, .16f, in), seen = clamp((1 - in) * 2.4f);
                plate(canvas, ICONS[i], ICONS[i].color, x, y, size, size / 2f, seen);
            }

            final float sway = wave(now, 4600, 0), hem = wave(now, 4800, .2f), k = gulp.progress(), pale = gone.get();
            final float wide = k >= 1 ? 1 : 1 + .14f * (float) Math.sin(k * Math.PI * 2) * (1 - k), high = 2 - wide;
            canvas.save();
            canvas.translate(middle, 240);
            canvas.scale(wide * 1.63f, high * 1.63f);
            canvas.rotate(-1.5f + 3 * sway);
            canvas.translate(-60, -126 - 4 * sway);
            HomeScenes.Ghost.shape(body, hem);
            if (shine == null) {
                shine = new LinearGradient(20, 14, 100, 120, new int[] { 0xF7FFFFFF, colors.b & 0xFFFFFF | 0xA6000000, colors.a & 0xFFFFFF | 0x8C000000 }, new float[] { 0, .55f, 1 }, Shader.TileMode.CLAMP);
            }
            fill.setColor(0xFFFFFFFF);
            fill.setAlpha(Math.round(255 * mix(1f, .3f, pale)));
            fill.setShader(shine);
            canvas.drawPath(body, fill);
            fill.setShader(null);
            final int edge = colors.readable(colors.a, .45f);
            if (pale < 1) {
                canvas.drawPath(body, line(alpha(edge, 1 - pale), 1.3f));
            }
            if (pale > 0) {
                line(alpha(edge, .7f * pale), 1.3f);
                line.setPathEffect(dash);
                line.setStrokeCap(Paint.Cap.BUTT);
                canvas.drawPath(body, line);
                line.setPathEffect(null);
                line.setStrokeCap(Paint.Cap.ROUND);
            }
            float open = mix(1f, .16f, pale);
            if (now != 0) {
                open *= 1f - .9f * HomeMotion.frames(now % 5200 / 5200f, EASE, .94f, 0, .97f, 1, 1, 0);
            }
            final float ex = eyeX.get(), ey = eyeY.get(), half = Math.max(.9f, 7.5f * open);
            fill(colors.glass ? (colors.dark ? 0xFFFFFFFF : 0xFF0C0C0D) : 0xFF141414);
            if (colors.dark) {
                fill(androidx.core.graphics.ColorUtils.blendARGB(colors.a, 0xFF000000, .78f));
            }
            rect.set(42 + ex, 57 + ey - half, 52 + ex, 57 + ey + half);
            canvas.drawOval(rect, fill);
            rect.offset(26, 0);
            canvas.drawOval(rect, fill);
            if (k < 1) {
                final float mouth = (float) Math.sin(k * Math.PI);
                rect.set(60 + ex / 2 - 6 * mouth, 76 - 7 * mouth, 60 + ex / 2 + 6 * mouth, 76 + 7 * mouth);
                canvas.drawOval(rect, fill);
            }
            canvas.restore();

            final float t = clamp(count.progress());
            final float up = SPRING_SOFT.getInterpolation(t);
            if (t < 1) {
                words(15, false, alpha(colors.sub, 1 - t * 1.6f));
                center(canvas, before, middle, 275 - 14 * up, width - 40);
            }
            words(15, gone.target() > 0, alpha(gone.target() > 0 ? colors.ink : colors.readable(colors.a, .35f), t));
            center(canvas, said, middle, 275 + 14 * (1 - up), width - 40);
        }
    }

    /** What the other one sees: the line under the name, the two ticks, and those who have seen a story. */
    public static final class Seen extends PageScene {

        private final Smooth ticks = new Smooth(0, 500, EASE), viewer = new Smooth(0, 560, SPRING), turn = new Smooth(0, 480, EASE);
        private final CharSequence you, question, watched;
        private boolean online, typing;
        private CharSequence shown, before = "";
        private long changed;
        private int step;

        public Seen(Context context, boolean[] hidden) {
            super(context, 300, 182);
            you = getString(R.string.AsteraGhostYou);
            question = getString(R.string.AsteraGhostQuestion);
            watched = getString(R.string.AsteraGhostWatched);
            setState(hidden);
        }

        public void setState(boolean[] hidden) {
            online = hidden[0];
            typing = hidden[1];
            ticks.set(hidden[2] ? 0 : 1);
            viewer.set(hidden[3] ? 0 : 1);
            say();
        }

        private void say() {
            final CharSequence text = !typing && step % 2 == 1 ? getString(R.string.AsteraGhostTyping) : getString(online ? R.string.Lately : R.string.Online);
            if (!TextUtils.equals(text, shown)) {
                before = shown == null ? "" : shown;
                shown = text;
                turn.set(turn.target() + 1);
            }
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            if (now != 0 && now - changed > 2100) {
                changed = now;
                step++;
                say();
            }
            plate(canvas, PageIcon.USER, 0xFF1E9BFF, 37, 39, 44, 22, 1f);
            words(16, true, colors.ink);
            line(canvas, you, 70, 29, width - 90);
            final float t = clamp(turn.progress()), go = EASE.getInterpolation(t);
            canvas.save();
            canvas.clipRect(66, 39, width, 61);
            words(14, false, alpha(colors.sub, 1 - t));
            line(canvas, before, 70, 50 - 18 * go, width - 90);
            words(14, false, alpha(online && !(step % 2 == 1 && !typing) ? colors.sub : colors.readable(colors.a, .2f), t));
            line(canvas, shown, 70, 50 + 18 * (1 - go), width - 90);
            canvas.restore();

            words(15, false, colors.on);
            final float size = text.measureText(question, 0, question.length()) + 12 + 12 + 60, left = Math.max(15, width - 15 - size);
            bubble(canvas, left, 72, width - 15, 108, 18, RIGHT, true, 1f);
            words(15, false, colors.on);
            line(canvas, question, left + 12, 90, width - left - 90);
            words(11.5f, false, alpha(colors.on, .7f));
            line(canvas, "11:54", width - 62, 93, 40);
            final float seen = ticks.get();
            canvas.save();
            canvas.clipRect(width - 84, 80, width - 84 + 13 + 7 * seen, 106);
            icon(canvas, PageIcon.READ, width - 75, 93, 17, seen > .5f ? HomeColors.GREEN_LIGHT : alpha(colors.on, .7f), 2);
            canvas.restore();

            final CharSequence letters = getString(R.string.AsteraSceneLetters);
            avatar(canvas, letters.subSequence(0, 1), 0, 31, 148, 16);
            avatar(canvas, letters.subSequence(2, 3), 3, 53, 148, 16);
            final float in = Math.max(0, viewer.get());
            if (in > 0) {
                plate(canvas, PageIcon.USER, 0xFF1E9BFF, 75, 148, 32 * in, 16 * in, 1f);
            }
            words(14, false, colors.sub);
            line(canvas, watched, 75 + 24 * Math.min(1, in), 148, width - 115);
        }
    }
}
