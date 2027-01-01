package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;
import static com.asteragram.messenger.preferences.home.HomeMotion.OUT;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING_SOFT;
import static com.asteragram.messenger.preferences.home.HomeMotion.frames;
import static com.asteragram.messenger.preferences.home.HomeMotion.mix;
import static com.asteragram.messenger.preferences.home.HomeMotion.part;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.MotionEvent;

import org.telegram.messenger.R;

/** The drawings of the page with the general settings. */
@SuppressLint("ViewConstructor")
public final class GeneralScenes {

    private GeneralScenes() {
    }

    /** A phone that shakes, with waves at its sides. */
    public static final class Vibration extends PageScene {

        private final Smooth on = new Smooth(0, 400, OUT);

        public Vibration(Context context, boolean enabled) {
            super(context, 100, 84);
            on.set(enabled ? 1 : 0);
        }

        public void setOn(boolean value) {
            on.set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float power = on.get(), x = width / 2f, y = 42;
            final float t = cycle(now, 2200, 1f);
            final float shake = t < .36f ? power * (1f - t / .36f) : 0;
            for (int i = 0; i < 2; i++) {
                for (int side = -1; side <= 1; side += 2) {
                    final float out = part(t, i * .08f, .5f + i * .08f);
                    final float seen = power * (out <= 0 || out >= 1 ? 0 : 1f - out);
                    rect.set(x - 27 - i * 9 - 8 * out, y - 13 - i * 6, x + 27 + i * 9 + 8 * out, y + 13 + i * 6);
                    canvas.drawArc(rect, side < 0 ? 150 : -30, 60, false, line(alpha(colors.b, seen), 2.6f));
                }
            }
            canvas.save();
            canvas.rotate((float) Math.sin(t * 120) * 7 * shake, x, y);
            rect.set(x - 18, y - 33, x + 18, y + 33);
            canvas.drawRoundRect(rect, 10, 10, fill(alpha(colors.a, .14f)));
            canvas.drawRoundRect(rect, 10, 10, line(colors.a, 2.4f));
            canvas.drawLine(x - 5, y + 26, x + 5, y + 26, line(colors.a, 2.4f));
            icon(canvas, PageIcon.BELL, x, y - 4, 22, colors.a, 2);
            canvas.restore();
        }
    }

    /** A bell that rings at once, and a clock around it that waits when the delay is on. */
    public static final class Fast extends PageScene {

        private final Smooth on = new Smooth(0, 500, OUT);

        public Fast(Context context, boolean enabled) {
            super(context, 100, 84);
            on.set(enabled ? 1 : 0);
        }

        public void setOn(boolean value) {
            on.set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float fast = on.get(), x = width / 2f, y = 42;
            if (fast < 1) {
                rect.set(x - 33, y - 33, x + 33, y + 33);
                canvas.drawCircle(x, y, 33, line(alpha(colors.line, .6f * (1 - fast)), 2.4f));
                canvas.drawArc(rect, -90 + 360 * cycle(now, 2600, .2f), 84, false, line(alpha(colors.b, 1 - fast), 2.8f));
            }
            final float t = cycle(now, 1900, 1f);
            final float swing = fast * frames(t, EASE, 0, 0, .1f, 20, .2f, -17, .3f, 12, .4f, -7, .5f, 0, 1, 0);
            if (fast > 0) {
                for (int i = 0; i < 3; i++) {
                    final float go = part(t, i * .07f, .34f + i * .07f);
                    if (go > 0 && go < 1) {
                        final float from = x - 48 + 30 * go, cy = y - 14 + i * 14;
                        canvas.drawLine(from, cy, from + 11, cy, line(alpha(colors.b, fast * (1 - go)), 2.6f));
                    }
                }
            }
            canvas.save();
            canvas.rotate(swing, x, y - 20);
            icon(canvas, PageIcon.BELL, x, y, 50, colors.a, 2);
            canvas.restore();
            if (fast > 0) {
                final float in = Math.max(0, SPRING.getInterpolation(fast));
                plate(canvas, PageIcon.BOLT, 0xFFFFB300, x + 20, y - 18, 22 * in, 11 * in, 1f);
            }
        }
    }

    /** A message that is translated, and back. A tap on the button does it too. */
    public static final class Translate extends PageScene {

        private static final long TURN = 3600;
        private final Smooth button = new Smooth(1, 420, EASE), turn = new Smooth(0, 440, EASE);
        private final CharSequence[] texts;
        private final CharSequence action, back;
        private boolean translated;
        private long changed;

        public Translate(Context context, CharSequence foreign, CharSequence own, boolean enabled) {
            super(context, 260, 96);
            texts = new CharSequence[] { foreign, own };
            action = getString(R.string.TranslateMessage);
            back = getString(R.string.AsteraSceneOriginal);
            button.set(enabled ? 1 : 0);
        }

        public void setOn(boolean value) {
            button.set(value ? 1 : 0);
        }

        private void flip() {
            translated = !translated;
            changed = SystemClock.uptimeMillis();
            turn.set(translated ? 1 : 0);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                return button.target() > 0;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                flip();
            }
            return true;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            if (now != 0 && button.target() > 0) {
                if (changed == 0) {
                    changed = now;
                } else if (now - changed > TURN) {
                    flip();
                }
            }
            final float t = turn.get(), left = 15;
            words(15.5f, false, colors.ink);
            final float first = text.measureText(texts[0], 0, texts[0].length()), second = text.measureText(texts[1], 0, texts[1].length());
            final float size = Math.min(width - 30, mix(first, second, t) + 26);
            bubble(canvas, left, 10, left + size, 46, 18, LEFT, false, 1f);
            canvas.save();
            canvas.clipRect(left, 11, left + size, 45);
            for (int i = 0; i < 2; i++) {
                final float seen = i == 0 ? 1f - t : t;
                if (seen > 0) {
                    words(15.5f, false, alpha(colors.ink, seen));
                    line(canvas, texts[i], left + 13, 28 + (i == 0 ? -1 : 1) * 24 * (1f - seen), width - 56);
                }
            }
            canvas.restore();

            final float in = button.get();
            if (in <= 0) {
                return;
            }
            words(14.5f, true, 0xFFFFFFFF);
            final float wide = 48 + mix(text.measureText(action, 0, action.length()), text.measureText(back, 0, back.length()), t);
            canvas.save();
            canvas.scale(.7f + .3f * in, .7f + .3f * in, left, 58);
            rect.set(left, 56, left + wide, 90);
            fill(0xFF1677FF, 0xFF2ECBFF, rect.left, rect.top, rect.right, rect.bottom).setAlpha(Math.round(255 * in));
            canvas.drawRoundRect(rect, 17, 17, fill);
            icon(canvas, PageIcon.TRANSLATE, left + 21, 73, 19, alpha(0xFFFFFFFF, in), 2);
            canvas.clipRect(rect);
            words(14.5f, true, alpha(0xFFFFFFFF, in * Math.abs(1 - 2 * t)));
            line(canvas, t < .5f ? action : back, left + 36, 73, 200);
            canvas.restore();
        }
    }

    /** When a person was online: the time turns into "5 minutes ago". */
    public static final class Seen extends PageScene {

        private final Smooth relative = new Smooth(0, 520, SPRING_SOFT);
        private final CharSequence name, was, exact, ago;

        public Seen(Context context, CharSequence exact, CharSequence ago, boolean enabled) {
            super(context, 240, 70, false);
            name = getString(R.string.AsteraSceneMaria);
            was = null;
            this.exact = exact;
            this.ago = ago;
            relative.set(enabled ? 1 : 0);
        }

        public void setOn(boolean value) {
            relative.set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            avatar(canvas, name.subSequence(0, 1), 0, 38, 39, 23);
            words(16, true, colors.ink);
            line(canvas, name, 73, 29, width - 90);
            final float t = relative.get();
            canvas.save();
            canvas.clipRect(70, 39, width, 61);
            words(14, false, alpha(colors.sub, 1 - t));
            line(canvas, exact, 73, 50 - 20 * t, width - 90);
            words(14, false, alpha(colors.readable(colors.a, .25f), t));
            line(canvas, ago, 73, 50 + 20 * (1 - t), width - 90);
            canvas.restore();
        }
    }

    /** More and more chats get a pin. */
    public static final class Pins extends PageScene {

        private static final int COUNT = 7;
        private final Smooth all = new Smooth(0, 900, EASE);
        private final CharSequence letters = getString(R.string.AsteraSceneLetters);

        public Pins(Context context, boolean enabled) {
            super(context, 250, 78);
            all.set(enabled ? 1 : 0);
        }

        public void setOn(boolean value) {
            all.set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float step = Math.min(44, (width - 30 - 46) / (COUNT - 1)), start = (width - step * (COUNT - 1)) / 2f;
            final float on = all.get();
            for (int i = 0; i < COUNT; i++) {
                final float x = start + i * step, y = 42 - 5 * wave(now, 3200, -i * .09f);
                canvas.drawCircle(x, y, 24.5f, fill(colors.glass ? (colors.dark ? 0xFF1A1A1B : 0xFFEDEDED) : colors.plain));
                avatar(canvas, letters.subSequence(i % letters.length(), i % letters.length() + 1), i, x, y, 22);
                // five pins are what Telegram gives, the rest needs the setting
                final float in = i < 3 ? 1f : Math.max(0, SPRING.getInterpolation(part(on, (i - 3) * .15f, .55f + (i - 3) * .15f)));
                if (in > 0) {
                    plate(canvas, PageIcon.PIN, 0xFFFF3B5C, x + 15, y - 16, 19 * in, 9.5f * in, 1f);
                }
            }
        }
    }

    /** The song that plays on the phone. */
    public static final class Playing extends PageScene {

        private final Smooth on = new Smooth(0, 500, EASE);
        private final CharSequence song, where;

        public Playing(Context context, boolean enabled) {
            super(context, 240, 76);
            song = getString(R.string.AsteraSceneSong);
            where = getString(R.string.AsteraSceneSongWhere);
            on.set(enabled ? 1 : 0);
        }

        public void setOn(boolean value) {
            on.set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float seen = .38f + .62f * on.get();
            rect.set(15, 14, width - 15, 70);
            canvas.drawRoundRect(rect, 20, 20, fill(alpha(0xFF16B34A, (colors.dark ? .26f : .18f) * seen)));
            canvas.drawRoundRect(rect, 20, 20, line(alpha(0xFF16B34A, .55f * seen), 1.1f));
            canvas.save();
            canvas.rotate(on.target() > 0 ? 360 * cycle(now, 6000, 0) : 0, 43, 42);
            plate(canvas, PageIcon.NOTE, 0xFF16B34A, 43, 42, 40, 20, seen);
            canvas.restore();
            words(15.5f, true, alpha(colors.ink, seen));
            line(canvas, song, 73, 33, width - 140);
            words(13, false, alpha(colors.sub, seen));
            line(canvas, where, 73, 52, width - 140);
            for (int i = 0; i < 4; i++) {
                final float h = 5 + 19 * on.get() * (now == 0 ? .5f : wave(now, 700 + i * 130, i * .3f));
                rect.set(width - 52 + i * 7, 53 - h, width - 52 + i * 7 + 4, 53);
                canvas.drawRoundRect(rect, 2, 2, fill(alpha(0xFF16B34A, seen)));
            }
        }
    }

    /** The panel at the bottom of the app with the tabs that are on. */
    public static final class Panel extends PageScene {

        private static final PageIcon[] ICONS = { PageIcon.CHAT, PageIcon.NEWS, PageIcon.PEOPLE, PageIcon.GEAR, PageIcon.USER };
        private static final int[] COLORS = { 0xFF16A34A, 0xFFFF5A1F, 0xFF0A9BD8, 0xFF5F7385, 0xFFFF2D78 };
        private final CharSequence[] names;
        private final Smooth[] shown = new Smooth[5];
        private final Smooth[] hit = new Smooth[5];

        public Panel(Context context, boolean news, boolean contacts) {
            super(context, 290, 90);
            names = new CharSequence[] { getString(R.string.MainTabsChats), getString(R.string.AsteraTabNews), getString(R.string.AsteraTabContactsShort), getString(R.string.MainTabsSettings), getString(R.string.MainTabsProfile) };
            for (int i = 0; i < 5; i++) {
                shown[i] = new Smooth(1, 460, SPRING_SOFT);
                hit[i] = new Smooth(0, 700, OUT);
            }
            setState(news, contacts);
        }

        public void setState(boolean news, boolean contacts) {
            show(1, news);
            show(2, contacts);
        }

        private void show(int index, boolean value) {
            if (value && shown[index].target() == 0) {
                hit[index].set(hit[index].target() + 1);
            }
            shown[index].set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            rect.set(12, 14, width - 12, 80);
            canvas.drawRoundRect(rect, 33, 33, fill(colors.glass && !colors.dark ? 0x73FFFFFF : colors.soft));
            canvas.drawRoundRect(rect, 33, 33, line(colors.line, 1.1f));
            float total = 0;
            for (Smooth one : shown) {
                total += Math.max(0, one.get());
            }
            final float cell = (width - 24 - 10) / total;
            float x = 17;
            for (int i = 0; i < 5; i++) {
                final float in = Math.max(0, shown[i].get()), middle = x + cell * in / 2f;
                if (in > .02f) {
                    final int color = colors.readable(COLORS[i], colors.dark ? .22f : .08f);
                    final float seen = HomeMotion.clamp(in), t = hit[i].progress();
                    canvas.save();
                    canvas.scale(seen, seen, middle, 47);
                    if (i == 0) {
                        rect.set(middle - cell / 2f, 18, middle + cell / 2f, 76);
                        canvas.drawRoundRect(rect, 29, 29, fill(alpha(COLORS[0], .16f)));
                        canvas.drawRoundRect(rect, 29, 29, line(alpha(COLORS[0], .5f), 1.1f));
                    }
                    final float size = 24 * bump(t, .35f);
                    icon(canvas, ICONS[i], middle, 39, size, alpha(color, seen), 2);
                    words(total > 4.3f ? 10 : 11.5f, true, alpha(color, seen));
                    center(canvas, names[i], middle, 61, cell - 2);
                    canvas.restore();
                }
                x += cell * in;
            }
        }
    }

    /** Files fly into a folder. */
    public static final class Folder extends PageScene {

        private static final int[] COLORS = { 0xFF1E9BFF, 0xFF16B34A, 0xFFFF2D78 };
        private static final PageIcon[] ICONS = { PageIcon.IMAGE, PageIcon.NOTE, PageIcon.PLAY };
        private final Path back = new Path(), lid = new Path();

        public Folder(Context context) {
            super(context, 200, 124);
            back.moveTo(8, 20);
            back.quadTo(8, 10, 18, 10);
            back.lineTo(44, 10);
            back.lineTo(54, 22);
            back.lineTo(106, 22);
            back.quadTo(116, 22, 116, 32);
            back.lineTo(112, 62);
            back.lineTo(12, 62);
            back.close();
            lid.moveTo(6, 36);
            lid.lineTo(118, 36);
            lid.lineTo(111, 86);
            lid.quadTo(110, 94, 102, 94);
            lid.lineTo(22, 94);
            lid.quadTo(14, 94, 13, 86);
            lid.close();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float x = width / 2f - 62, y = 22;
            canvas.save();
            canvas.translate(x, y);
            canvas.drawPath(back, fill(0xFFFFC53D));
            canvas.restore();
            final float t = cycle(now, 4500, .1f);
            float open = 0;
            for (int i = 0; i < 3; i++) {
                final float go = part(t, i * .27f, i * .27f + .3f);
                final float side = i == 1 ? 1 : -1;
                if (go <= 0 || go >= 1) {
                    continue;
                }
                final float in = EASE.getInterpolation(part(go, .3f, 1f));
                final float px = width / 2f + mix(side * 96, side * 6, in), py = mix(38, 78, in * in) - 26 * (float) Math.sin(in * Math.PI);
                canvas.save();
                canvas.rotate(side * 18 * (1 - in), px, py);
                plate(canvas, ICONS[i], COLORS[i], px, py, 36, 11, Math.min(1, go * 6));
                canvas.restore();
                open = Math.max(open, (float) Math.sin(part(go, .45f, 1f) * Math.PI));
            }
            canvas.save();
            canvas.translate(x, y);
            canvas.translate(62, 94);
            canvas.skew(-.22f * open, 0);
            canvas.scale(1, 1 - .16f * open);
            canvas.translate(-62, -94);
            canvas.drawPath(lid, fill(0xFFFFB52E, 0xFFFF8A00, 6, 36, 118, 94));
            canvas.restore();
        }
    }
}
