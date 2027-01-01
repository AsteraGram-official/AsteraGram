package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING_SOFT;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.PathParser;

import org.telegram.messenger.R;

/** The drawings of the pages with the deleted messages. */
@SuppressLint("ViewConstructor")
public final class DeletedScenes {

    private DeletedScenes() {
    }

    /** What the mark of a deleted message is now. */
    public static final class Mark {
        public CharSequence text = "";
        /** 0: none */
        public int icon;
        /** 0: as in the theme */
        public int color;
        /** of the message, 0..1 */
        public float alpha = 1;
        public boolean shown = true;
    }

    private static final String[] PATHS = {
        "M3,13 L13,3",
        "M7.2,2.4 V5.4 H13.4 C14.1,5.4 14.6,5.9 14.6,6.6 V9.4 C14.6,10.1 14.1,10.6 13.4,10.6 H7.2 V13.6 L1.4,8 Z",
        "M2.5,4.5 H13.5 M6,4.5 V2.5 H10 V4.5 M4,4.5 L4.7,13.5 H11.3 L12,4.5 M6.75,7 V11 M9.25,7 V11",
        "M3.5,3.5 L12.5,12.5 M12.5,3.5 L3.5,12.5",
        "M8,2 A6,6 0 1,1 8,14 A6,6 0 1,1 8,2 Z M3.8,3.8 L12.2,12.2",
        "M1.6,8 C3.2,5 5.4,3.6 8,3.6 C10.6,3.6 12.8,5 14.4,8 C12.8,11 10.6,12.4 8,12.4 C5.4,12.4 3.2,11 1.6,8 Z M8,6.2 A1.8,1.8 0 1,1 8,9.8 A1.8,1.8 0 1,1 8,6.2 Z M2.6,13.6 L13.4,2.4"
    };
    private static final Path[] icons = new Path[PATHS.length];

    /** A scene that shows the mark. */
    public abstract static class Marked extends PageScene {

        Mark mark = new Mark();
        private long changedAt;
        private CharSequence lastText = "";
        private int lastIcon = -1, lastColor;

        Marked(Context context, float heightDp) {
            super(context, 300, heightDp);
        }

        /** The same object is changed by the page; this says that it was. */
        public void setMark(Mark mark) {
            this.mark = mark;
            if (!TextUtils.equals(lastText, mark.text) || lastIcon != mark.icon || lastColor != mark.color) {
                final boolean first = lastIcon == -1;
                lastText = mark.text;
                lastIcon = mark.icon;
                lastColor = mark.color;
                changedAt = first || !HomeMotion.isAllowed() ? 0 : SystemClock.uptimeMillis();
                onMark(first);
            }
            invalidate();
        }

        void onMark(boolean first) {
        }

        /** 0..1 since the mark became another one */
        final float changed(float length) {
            if (changedAt == 0) {
                return 1;
            }
            final float t = (SystemClock.uptimeMillis() - changedAt) / length;
            if (t >= 1) {
                return 1;
            }
            postInvalidateOnAnimation();
            return t;
        }

        final int markColor() {
            return mark.color == 0 ? colors.sub : mark.color;
        }

        final void icon(Canvas canvas, int index, float x, float y, float size, int color) {
            if (index < 0 || index >= PATHS.length) {
                return;
            }
            if (icons[index] == null) {
                icons[index] = PathParser.createPathFromPathData(PATHS[index]);
            }
            canvas.save();
            canvas.translate(x - size / 2f, y - size / 2f);
            canvas.scale(size / 16f, size / 16f);
            canvas.drawPath(icons[index], index == 1 ? fill(color) : line(color, index == 2 ? 1.4f : 1.6f));
            canvas.restore();
        }

        final float markWidth(float size, CharSequence after, float room) {
            words(size, true, 0);
            return Math.min(room, (mark.icon == 0 ? 0 : size * 1.4f) + text.measureText(mark.text, 0, mark.text.length()) + (after == null ? 0 : text.measureText(after, 0, after.length()) + 4));
        }

        /** The icon, the text and the time. */
        final void mark(Canvas canvas, float x, float y, float size, CharSequence after, float room, float alpha) {
            final int color = alpha(markColor(), alpha);
            float at = x;
            if (mark.icon != 0) {
                final float jump = bump(changed(600), .5f);
                canvas.save();
                canvas.scale(jump, jump, x + size * .55f, y);
                icon(canvas, mark.icon, x + size * .55f, y, size * 1.12f, color);
                canvas.restore();
                at += size * 1.4f;
            }
            words(size, true, color);
            final float tail = after == null ? 0 : text.measureText(after, 0, after.length()) + 4;
            at += line(canvas, mark.text, at, y, room - (at - x) - tail);
            if (after != null) {
                text.setColor(alpha(colors.sub, alpha));
                line(canvas, after, at + 4, y, 100);
            }
        }

        /** The name of a setting under its drawing. */
        final void caption(Canvas canvas, CharSequence title, CharSequence about, float y, float room) {
            words(16, true, colors.ink);
            line(canvas, title, 15, y, room);
            words(13, false, colors.sub);
            line(canvas, about, 15, y + 20, room);
        }

        /** The bubble of a deleted message takes the color of the page. */
        final void bubbleOfPage(Canvas canvas, float left, float top, float right, float bottom, float radius, float alpha) {
            final float r = Math.min(radius, (bottom - top) / 2f);
            rect.set(left, top, right, bottom);
            final int base = colors.glass ? alpha(colors.a, .26f) : ColorUtils.blendARGB(colors.plain, colors.a, .2f);
            canvas.drawRoundRect(rect, r, r, fill(alpha(base, alpha)));
            rect.inset(.6f, .6f);
            canvas.drawRoundRect(rect, r - .6f, r - .6f, line(alpha(colors.a, .7f * alpha), 1.2f));
        }
    }

    /** The name of the page's colors: with a color of the mark the page takes it, and one that goes well with it. */
    public static int[] tintOf(int color) {
        if (color == 0 || (color & 0xFFFFFF) == 0xFFFFFF || (color & 0xFFFFFF) == 0) {
            return new int[] { PageTint.DELETED_LOOK.a, PageTint.DELETED_LOOK.b };
        }
        final int r = color >> 16 & 0xFF, g = color >> 8 & 0xFF, b = color & 0xFF;
        return new int[] { color | 0xFF000000, ColorUtils.blendARGB(color | 0xFF000000, b >= r && b >= g ? 0xFF46F0FF : 0xFFFFD650, .48f) };
    }

    /** On the page of the archive: a message falls apart and comes back. */
    public static final class Archive extends PageScene {

        private final CharSequence[] words = { getString(R.string.AsteraDustGone), getString(R.string.AsteraDustStays) };
        private final Dust[] dust = new Dust[2];
        private final float[] widths = new float[2];
        private long since;

        public Archive(Context context) {
            super(context, 300, 128);
        }

        @Override
        protected void onRunning(boolean running) {
            since = 0;
        }

        @Override
        protected void onColors() {
            dust[0] = dust[1] = null;
        }

        private void message(Canvas canvas, int index) {
            bubble(canvas, 0, 0, widths[index], 46, 23, LEFT, false, 1);
            words(17, false, colors.ink);
            line(canvas, words[index], 18, 23, widths[index]);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            if (now != 0 && since == 0) {
                since = now;
            }
            final long length = 5600, passed = now == 0 ? 0 : now - since;
            final float ms = passed % length;
            final int step = (int) (passed / length % 2);
            // one goes, and the other one comes in its place
            final boolean back = ms > 3000;
            final int index = back ? 1 - step : step;
            final float part = ms < 1500 ? 0 : ms < 2800 ? (ms - 1500) / 1300f : ms < 3000 ? 1 : ms < 4200 ? 1 - (ms - 3000) / 1200f : 0;
            if (dust[index] == null) {
                words(17, false, 0);
                widths[index] = text.measureText(words[index], 0, words[index].length()) + 36;
                dust[index] = new Dust(widths[index], 46, c -> message(c, index));
            }
            dust[index].draw(canvas, (width - widths[index]) / 2f, 42, part, colors.a, colors.b, HomeColors.lit(colors.a), c -> message(c, index));
        }
    }

    /** On top of the page with the look: a message is written, deleted, and comes back with the mark. */
    public static final class Story extends Marked {

        private static final long LENGTH = 13600;
        private final CharSequence name = getString(R.string.AsteraSceneMaria), before = getString(R.string.AsteraStoryBefore), secret = getString(R.string.AsteraStorySecret), after = getString(R.string.AsteraStoryAfter);
        private final CharSequence online = getString(R.string.Online), writes = getString(R.string.AsteraStoryWrites), deletes = getString(R.string.AsteraStoryDeletes), thinks = getString(R.string.AsteraStoryThinks);
        private final Smooth shown = new Smooth(1, 420, EASE), opacity = new Smooth(1, 220, EASE);
        private Dust fresh, marked;
        private float roomFor;
        private long since;

        public Story(Context context) {
            super(context, 276);
        }

        @Override
        public void setMark(Mark mark) {
            super.setMark(mark);
            shown.set(mark.shown ? 1 : 0);
            opacity.set(mark.alpha);
        }

        @Override
        void onMark(boolean first) {
            marked = null;
        }

        @Override
        protected void onColors() {
            fresh = marked = null;
        }

        @Override
        protected void onRunning(boolean running) {
            since = 0;
        }

        private float wide(float width) {
            words(15.5f, false, 0);
            return Math.min(width - 60, text.measureText(secret, 0, secret.length()) + 30);
        }

        private void message(Canvas canvas, float wide, boolean deleted, float alpha, boolean withMark) {
            bubbleOfPage(canvas, 0, 0, wide, 56, 20, alpha);
            words(15.5f, false, alpha(colors.ink, alpha));
            line(canvas, secret, 14, 19, wide - 24);
            if (deleted) {
                if (withMark) {
                    mark(canvas, 14, 40, 12.5f, "11:55", wide - 24, alpha);
                }
            } else {
                words(12.5f, true, alpha(colors.sub, alpha));
                line(canvas, "11:55", 14, 40, 60);
            }
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            if (now != 0 && since == 0) {
                since = now;
            }
            final float ms = now == 0 ? 0 : (now - since) % LENGTH, wide = wide(width), stays = shown.get(), faded = opacity.get();
            if (roomFor != wide) {
                roomFor = wide;
                fresh = marked = null;
            }

            avatar(canvas, name.subSequence(0, 1), 0, 36, 34, 21);
            words(16, true, colors.ink);
            line(canvas, name, 68, 25, width - 130);
            final CharSequence[] says = { online, writes, deletes, mark.shown ? thinks : online, online };
            final float[] from = { 0, 2600, 5000, 7250, 10900 };
            for (int i = 0; i < says.length; i++) {
                final float in = i == 0 ? 1 : HomeMotion.clamp((ms - from[i]) / 380f), out = i == says.length - 1 ? 0 : HomeMotion.clamp((ms - from[i + 1]) / 380f);
                final float seen = in * (1 - out);
                if (seen > 0) {
                    words(13.5f, false, alpha(colors.sub, seen));
                    line(canvas, says[i], 68, 45 + 12 * (1 - SPRING_SOFT.getInterpolation(in)) - 12 * out, width - 140);
                }
            }
            final float bin = HomeMotion.part(ms, 5000, 5450) * (1 - HomeMotion.part(ms, 6800, 7050));
            if (bin > 0) {
                canvas.save();
                final float pop = SPRING.getInterpolation(bin);
                canvas.scale(pop, pop, width - 36, 34);
                canvas.rotate(-90 * (1 - bin) + (bin >= 1 ? 9 * (float) Math.sin(ms / 60f) : 0), width - 36, 34);
                plate(canvas, PageIcon.BIN, 0xFFFF3B30, width - 36, 34, 42, 21, 1);
                canvas.restore();
            }
            rect.set(0, 66, width, 67);
            canvas.drawRect(rect, fill(colors.soft));

            // how much room the message takes: it is gone for a moment before it is written again
            final float gone = HomeMotion.part(ms, 2700, 3100), came = HomeMotion.part(ms, 3300, 3700);
            float room = HomeMotion.mix(stays, 0, EASE.getInterpolation(gone));
            room = HomeMotion.mix(room, 1, EASE.getInterpolation(came));
            if (ms > 6800) {
                room = HomeMotion.mix(1, stays, EASE.getInterpolation(HomeMotion.part(ms, 6800, 7200)));
            }
            final float block = 64 * room, top = 67 + (209 - (36 + 8 + block + 36)) / 2f;
            words(15.5f, false, 0);
            final float first = Math.min(width - 60, text.measureText(before, 0, before.length()) + 28);
            bubble(canvas, 14, top, 14 + first, top + 36, 18, LEFT, false, 1);
            words(15.5f, false, colors.ink);
            line(canvas, before, 28, top + 18, first);

            final float y = top + 44;
            if (ms < 3300) {
                final float seen = stays * (1 - gone);
                if (seen > .01f) {
                    canvas.save();
                    canvas.translate(14, y);
                    message(canvas, wide, true, faded * seen, true);
                    canvas.restore();
                }
            } else if (ms < 5500) {
                final float t = HomeMotion.part(ms, 3500, 3950);
                if (t > 0) {
                    canvas.save();
                    canvas.translate(14, y);
                    final float size = .5f + .5f * SPRING.getInterpolation(t);
                    canvas.scale(size, size, 0, 56);
                    message(canvas, wide, false, HomeMotion.clamp(t * 3), true);
                    canvas.restore();
                }
            } else if (ms < 6900) {
                if (fresh == null) {
                    fresh = new Dust(wide, 56, c -> message(c, wide, false, 1, true));
                }
                fresh.draw(canvas, 14, y, (ms - 5500) / 1300f, colors.a, colors.b, colors.ink, c -> message(c, wide, false, 1, true));
            } else if (mark.shown && ms > 7350) {
                if (ms < 8650) {
                    if (marked == null) {
                        marked = new Dust(wide, 56, c -> message(c, wide, true, 1, false));
                    }
                    marked.draw(canvas, 14, y, 1 - (ms - 7350) / 1300f, colors.a, colors.b, colors.ink, c -> message(c, wide, true, faded, false));
                } else {
                    canvas.save();
                    canvas.translate(14, y);
                    message(canvas, wide, true, faded, false);
                    final float t = HomeMotion.part(ms, 8650, 9110), size = 1 + 1.6f * (1 - SPRING.getInterpolation(t));
                    canvas.scale(size, size, 20, 40);
                    canvas.rotate(-14 * (1 - SPRING.getInterpolation(t)), 20, 40);
                    mark(canvas, 14, 40, 12.5f, "11:55", wide - 24, faded * t);
                    canvas.restore();
                }
            }

            words(15.5f, false, 0);
            final float own = text.measureText(after, 0, after.length()), last = Math.min(width - 50, own + 92), bottom = y + block + 0;
            bubble(canvas, width - 14 - last, bottom, width - 14, bottom + 36, 18, RIGHT, true, 1);
            words(15.5f, false, colors.on);
            line(canvas, after, width - last, bottom + 18, last - 78);
            icon(canvas, PageIcon.READ, width - 68, bottom + 19, 15, alpha(colors.on, .7f), 1.8f);
            words(12.5f, false, alpha(colors.on, .7f));
            line(canvas, "11:57", width - 57, bottom + 19, 40);
        }
    }

    /** The same message at the others, where it is gone, and here. */
    public static final class Both extends Marked {

        private final CharSequence title = getString(R.string.AsteraDeletedInChat), about = getString(R.string.AsteraBothInfo), secret = getString(R.string.AsteraBothText);
        private final CharSequence theirs = getString(R.string.AsteraBothTheirs), yours = getString(R.string.AsteraBothYours);
        private final Smooth shown = new Smooth(1, 460, EASE);

        public Both(Context context) {
            super(context, 214);
        }

        @Override
        public void setMark(Mark mark) {
            super.setMark(mark);
            shown.set(mark.shown ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            caption(canvas, title, about, 26, width - 30);
            final float t = cycle(now, 5400, .3f), each = (width - 40) / 2f, on = shown.get();
            pane(canvas, 15, each, theirs, t, 0);
            pane(canvas, 25 + each, each, yours, t, on);
        }

        private void pane(Canvas canvas, float left, float wide, CharSequence name, float t, float on) {
            final float top = 62, height = 138, middle = left + wide / 2f;
            rect.set(left, top, left + wide, top + height);
            canvas.drawRoundRect(rect, 20, 20, fill(ColorUtils.blendARGB(colors.soft, alpha(colors.a, .24f), on)));
            rect.inset(.75f, .75f);
            canvas.drawRoundRect(rect, 19.3f, 19.3f, line(ColorUtils.blendARGB(colors.line, colors.a, on), 1.3f));
            words(13, true, colors.ink);
            center(canvas, name, middle, top + height - 18, wide - 16);

            final float y = top + 56, in = HomeMotion.part(t, .02f, .1f), deleted = HomeMotion.part(t, .46f, .56f), end = 1 - HomeMotion.part(t, .95f, 1);
            words(14, false, 0);
            final float word = text.measureText(secret, 0, secret.length()), marked = markWidth(12.5f, null, wide - 30);
            final float with = HomeMotion.clamp(deleted * 1.6f) * on, half = Math.min(wide / 2f - 6, HomeMotion.mix(word, Math.max(word, marked), with) / 2f + 13), tall = 17 + 9 * with;
            final float gone = deleted * (1 - on);
            if (gone > 0) {
                rect.set(middle - half, y - 18, middle + half, y + 18);
                line(alpha(colors.line, gone * end), 1.4f).setPathEffect(new android.graphics.DashPathEffect(new float[] { 5, 5 }, 0));
                canvas.drawRoundRect(rect, 17, 17, line);
                line.setPathEffect(null);
            }
            final float seen = HomeMotion.clamp(in * 3) * (1 - gone) * end;
            if (seen <= 0) {
                return;
            }
            canvas.save();
            final float size = (.6f + .4f * SPRING.getInterpolation(in)) * (1 - .4f * gone);
            canvas.scale(size, size, middle, y);
            canvas.rotate(on * 5 * (float) Math.sin(Math.PI * 3 * HomeMotion.part(t, .5f, .7f)) * (1 - HomeMotion.part(t, .5f, .7f)) - 3 * with, middle, y);
            bubble(canvas, middle - half, y - tall, middle + half, y + tall, 18, LEFT, false, seen);
            words(14, false, alpha(colors.ink, seen));
            line(canvas, secret, middle - half + 13, y - 9 * with, half * 2 - 20);
            if (with > 0) {
                mark(canvas, middle - half + 13, y + 11, 12.5f, null, half * 2 - 22, seen * with);
            }
            canvas.restore();
        }
    }

    /** A message over balls: how far one can see through it. */
    public static final class Through extends Marked {

        private final CharSequence title = getString(R.string.AsteraDeletedOpacity), about = getString(R.string.AsteraThroughInfo);
        private final CharSequence[] words = { getString(R.string.AsteraThroughLow), getString(R.string.AsteraThroughMiddle), getString(R.string.AsteraThroughHigh) };
        private static final int[][] BALLS = { { 0xFFFFF6C2, 0xFFFFB300, 0xFFFF5A1F }, { 0xFFC9F7FF, 0xFF1E9BFF, 0xFF1447D6 }, { 0xFFD9FFC9, 0xFF16B34A, 0xFF0B7A30 } };
        private static final float[] SIZES = { 56, 42, 32 };
        private final RadialGradient[] shaders = new RadialGradient[3];
        private final android.graphics.Matrix matrix = new android.graphics.Matrix();
        private final Smooth opacity = new Smooth(1, 200, EASE), percent = new Smooth(0, 420, SPRING_SOFT);

        public Through(Context context) {
            super(context, 214);
        }

        @Override
        public void setMark(Mark mark) {
            super.setMark(mark);
            opacity.set(mark.alpha);
            percent.set(Math.round(100 - mark.alpha * 100));
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float x = width / 2f, y = 80;
            for (int i = 0; i < 3; i++) {
                final double turn = now == 0 ? i * 2.1 : now / (1500.0 + i * 420) + i * 2.1;
                final float cx = x + (float) Math.cos(turn) * (54 + i * 16), cy = y + (float) Math.sin(turn * (i == 1 ? -1 : 1)) * (16 + i * 7), r = SIZES[i];
                if (shaders[i] == null) {
                    shaders[i] = new RadialGradient(-.3f, -.4f, 1.5f, BALLS[i], new float[] { 0, .5f, 1 }, Shader.TileMode.CLAMP);
                }
                matrix.setScale(r, r);
                matrix.postTranslate(cx, cy);
                shaders[i].setLocalMatrix(matrix);
                fill(0xFFFFFFFF).setShader(shaders[i]);
                canvas.drawCircle(cx, cy, r, fill);
            }
            fill.setShader(null);

            final float seen = opacity.get();
            final CharSequence word = words[mark.alpha < .35f ? 0 : mark.alpha < .8f ? 1 : 2];
            words(17, false, 0);
            final float half = Math.min(width / 2f - 20, Math.max(text.measureText(word, 0, word.length()), markWidth(12.5f, null, 200)) / 2f + 18);
            rect.set(x - half, y - 31, x + half, y + 31);
            canvas.drawRoundRect(rect, 24, 24, fill(alpha(colors.dark ? 0xFF1B1B1D : 0xFFFFFFFF, seen)));
            rect.inset(.6f, .6f);
            canvas.drawRoundRect(rect, 23.4f, 23.4f, line(alpha(colors.dark ? 0x66FFFFFF : 0x2E000000, seen), 1.2f));
            words(17, false, alpha(colors.dark ? 0xFFFFFFFF : 0xFF111111, seen));
            line(canvas, word, x - half + 18, y - 9, half * 2 - 30);
            mark(canvas, x - half + 18, y + 15, 12.5f, null, half * 2 - 36, seen);

            caption(canvas, title, about, 176, width - 105);
            // the number rolls like that of a counter
            final float value = Math.max(0, percent.get());
            words(29, true, colors.readable(colors.a, .18f));
            final float digit = text.measureText("0"), end = width - 16, sign = text.measureText("%");
            canvas.drawText("%", end - sign, 194, text);
            canvas.save();
            canvas.clipRect(end - sign - digit * 2 - 2, 168, end, 200);
            final float ones = value % 10, tens = (float) Math.floor(value / 10) + Math.max(0, ones - 9);
            roll(canvas, ones, end - sign - digit, 194);
            if (value >= 9) {
                roll(canvas, tens, end - sign - digit * 2, 194);
            }
            canvas.restore();
        }

        private void roll(Canvas canvas, float value, float x, float y) {
            final int low = (int) Math.floor(value);
            final float part = value - low;
            canvas.drawText(String.valueOf(low % 10), x, y - 34 * part, text);
            if (part > 0) {
                canvas.drawText(String.valueOf((low + 1) % 10), x, y + 34 * (1 - part), text);
            }
        }
    }

    /** The text of the mark in big letters which jump in place of the old ones. */
    public static final class Word extends Marked {

        private final CharSequence title = getString(R.string.AsteraDeletedMarkText), about = getString(R.string.AsteraWordInfo);
        private String shown = "";
        private long[] since = new long[0];

        public Word(Context context) {
            super(context, 182);
        }

        @Override
        void onMark(boolean first) {
            final String next = mark.text.toString();
            final long[] times = new long[next.length()];
            for (int i = 0; i < times.length; i++) {
                if (i < shown.length() && shown.charAt(i) == next.charAt(i)) {
                    times[i] = since[i];
                } else {
                    times[i] = first || !HomeMotion.isAllowed() ? 0 : SystemClock.uptimeMillis() + i * 30;
                }
            }
            shown = next;
            since = times;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final int color = mark.color == 0 ? colors.ink : mark.color;
            final float icon = mark.icon == 0 ? 0 : 42;
            words(46, true, color);
            float size = 46, all = text.measureText(shown);
            if (all > width - 50 - icon) {
                size *= (width - 50 - icon) / all;
                words(size, true, color);
                all = text.measureText(shown);
            }
            float x = (width - all - icon) / 2f;
            final float y = 66 - (text.ascent() + text.descent()) / 2f;
            if (mark.icon != 0) {
                icon(canvas, mark.icon, x + 15, 66 - 4 * wave(now, 3600, 0), 32, color);
                x += icon;
                words(size, true, color);
            }
            final long clock = SystemClock.uptimeMillis();
            boolean moves = false;
            for (int i = 0; i < shown.length(); i++) {
                final String letter = shown.substring(i, i + 1);
                final float wide = text.measureText(letter), t = since[i] == 0 ? 1 : HomeMotion.clamp((clock - since[i]) / 560f);
                moves |= t < 1;
                if (t > 0) {
                    final float go = 1 - SPRING.getInterpolation(t);
                    canvas.save();
                    canvas.translate(x + wide / 2f, y + (i % 2 == 0 ? 46 : -46) * go - (now == 0 ? 0 : 7 * wave(now, 2800, i * .25f)));
                    canvas.rotate((i * 41 % 100 - 50) * go, 0, -size * .35f);
                    canvas.scale(1 - .7f * go, 1 - .7f * go, 0, -size * .35f);
                    text.setColor(alpha(color, HomeMotion.clamp(t * 3)));
                    canvas.drawText(letter, -wide / 2f, 0, text);
                    canvas.restore();
                }
                x += wide;
            }
            if (moves) {
                postInvalidateOnAnimation();
            }
            if (now == 0 || now % 1000 < 500) {
                rect.set(x + 3, 66 - size * .4f, x + 6, 66 + size * .4f);
                canvas.drawRoundRect(rect, 1.5f, 1.5f, fill(colors.a));
            }
            caption(canvas, title, about, 140, width - 30);
        }
    }

    /** The icon of the mark, big; each one has a move of its own. */
    public static final class BigMark extends Marked {

        private final CharSequence title = getString(R.string.AsteraDeletedMarkIcon), about = getString(R.string.AsteraMarkInfo);
        private final CharSequence[] names = {
            getString(R.string.AsteraMarkNone), getString(R.string.AsteraMarkArrow), getString(R.string.AsteraMarkBin), getString(R.string.AsteraMarkCross), getString(R.string.AsteraMarkBan), getString(R.string.AsteraMarkEye)
        };
        private final CharSequence[] tales = {
            getString(R.string.AsteraMarkNoneInfo), getString(R.string.AsteraMarkArrowInfo), getString(R.string.AsteraMarkBinInfo), getString(R.string.AsteraMarkCrossInfo), getString(R.string.AsteraMarkBanInfo), getString(R.string.AsteraMarkEyeInfo)
        };
        private final Path clip = new Path();
        private long changedAt;
        private int last = -1;

        public BigMark(Context context) {
            super(context, 198);
        }

        @Override
        void onMark(boolean first) {
            if (last != mark.icon) {
                last = mark.icon;
                changedAt = first || !HomeMotion.isAllowed() ? 0 : SystemClock.uptimeMillis();
            }
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float x = 78, y = 76;
            final int index = Math.max(0, Math.min(PATHS.length - 1, mark.icon));
            final float t = changedAt == 0 ? 1 : HomeMotion.clamp((SystemClock.uptimeMillis() - changedAt) / 620f);
            if (t < 1) {
                postInvalidateOnAnimation();
            }
            for (int i = 0; i < 2 && now != 0; i++) {
                final float p = (now % 2800 / 2800f + i * .5f) % 1f, half = 52 * (1 + .5f * p);
                rect.set(x - half, y - half, x + half, y + half);
                canvas.drawRoundRect(rect, 36 * (1 + .5f * p), 36 * (1 + .5f * p), line(alpha(colors.a, .8f * (1 - p)), 2));
            }
            canvas.save();
            final float size = t < .5f ? HomeMotion.mix(.6f, 1.14f, HomeMotion.OUT.getInterpolation(t * 2)) : HomeMotion.mix(1.14f, 1, EASE.getInterpolation(t * 2 - 1));
            canvas.scale(size, size, x, y);
            rect.set(x - 52, y - 52, x + 52, y + 52);
            canvas.drawRoundRect(rect, 36, 36, fill(colors.a, colors.b, rect.left, rect.top, rect.right, rect.bottom));
            rect.inset(1, 1);
            canvas.drawRoundRect(rect, 35, 35, line(0x59FFFFFF, 1.4f));
            clip.rewind();
            clip.addRoundRect(rect, 35, 35, Path.Direction.CW);
            canvas.clipPath(clip);
            final float p = now == 0 ? 0 : now % 2400 / 2400f;
            float seen = index == 0 ? .6f : 1;
            switch (index) {
                case 1:
                    if (p > .46f && p <= .6f) {
                        canvas.translate(-76 * HomeMotion.part(p, .46f, .6f), 0);
                    } else if (p > .6f) {
                        canvas.translate(76 * (1 - HomeMotion.OUT.getInterpolation(HomeMotion.part(p, .6f, .78f))), 0);
                    }
                    break;
                case 2:
                    canvas.rotate(p > .4f && p < .8f ? 13 * (float) Math.sin((p - .4f) / .4f * Math.PI * 4) : 0, x, y + 24);
                    break;
                case 3:
                    canvas.rotate(180 * SPRING_SOFT.getInterpolation(HomeMotion.part(p, .35f, .65f)), x, y);
                    break;
                case 4: {
                    final float s = 1 - .28f * (float) Math.sin(Math.PI * HomeMotion.part(p, .3f, .8f));
                    canvas.scale(s, s, x, y);
                    canvas.rotate(360 * EASE.getInterpolation(HomeMotion.part(p, .4f, .85f)), x, y);
                    break;
                }
                case 5: {
                    final float a = (float) Math.sin(Math.PI * HomeMotion.part(p, .44f, .56f)), b = (float) Math.sin(Math.PI * HomeMotion.part(p, .56f, .68f));
                    canvas.scale(1, 1 - .92f * Math.max(a, b), x, y);
                    break;
                }
                default:
                    canvas.translate(0, -5 * wave(now, 3000, 0));
            }
            icon(canvas, index, x, y, 60, alpha(colors.onTint, seen));
            canvas.restore();

            final float in = HomeMotion.clamp(t * 1.5f), slide = 26 * (1 - SPRING_SOFT.getInterpolation(in)), room = width - 176;
            words(21, true, alpha(colors.ink, in));
            line(canvas, names[index], 160 + slide, 64, room);
            words(14, false, alpha(colors.sub, in));
            line(canvas, tales[index], 160 + slide, 90, room);
            caption(canvas, title, about, 158, width - 30);
        }
    }

    public interface Picked {
        void onPick(int value);
    }

    /** The icons in a row, a ball of the page's colors goes to the chosen one. */
    public static final class MarkRow extends Marked {

        private static final int COUNT = PATHS.length;
        private final Picked listener;
        private final Smooth place = new Smooth(0, 560, SPRING);
        private int pressed = -1;

        public MarkRow(Context context, Picked listener) {
            super(context, 70);
            this.listener = listener;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setContentDescription(getString(R.string.AsteraDeletedMarkIcon));
        }

        @Override
        void onMark(boolean first) {
            place.set(mark.icon);
        }

        private float cell(float width) {
            return (width - 30 - 6 * (COUNT - 1)) / COUNT;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float cell = cell(width), at = place.get();
            for (int i = 0; i < COUNT; i++) {
                final float left = 15 + i * (cell + 6), near = HomeMotion.clamp(1 - Math.abs(at - i));
                rect.set(left, 4, left + cell, 56);
                canvas.drawRoundRect(rect, 17, 17, fill(alpha(colors.soft, 1 - near)));
            }
            final float left = 15 + at * (cell + 6);
            rect.set(left, 4, left + cell, 56);
            canvas.drawRoundRect(rect, 26, 26, fill(colors.a, colors.b, rect.left, rect.top, rect.right, rect.bottom));
            for (int i = 0; i < COUNT; i++) {
                final float near = HomeMotion.clamp(1 - Math.abs(at - i)), x = 15 + i * (cell + 6) + cell / 2f;
                icon(canvas, i, x, 30, i == pressed ? 20 : 24, ColorUtils.blendARGB(colors.ink, colors.onTint, near));
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            final float unit = Math.min(org.telegram.messenger.AndroidUtilities.density, getWidth() / 300f), cell = cell(getWidth() / unit);
            final int index = (int) Math.floor((event.getX() / unit - 12) / (cell + 6));
            final boolean inside = index >= 0 && index < COUNT && event.getY() >= 0 && event.getY() < getHeight();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressed = inside ? index : -1;
                    invalidate();
                    return inside;
                case MotionEvent.ACTION_UP:
                    if (inside && index == pressed) {
                        pick(index);
                    }
                    // fall through
                case MotionEvent.ACTION_CANCEL:
                    pressed = -1;
                    invalidate();
                    return true;
            }
            return true;
        }

        private void pick(int index) {
            if (index != mark.icon) {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                listener.onPick(index);
            }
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
                pick(Math.max(0, Math.min(COUNT - 1, mark.icon + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1))));
                return true;
            }
            return super.performAccessibilityAction(action, arguments);
        }
    }

    /** The colors stand in a circle that turns the chosen one to the top. */
    public static final class Wheel extends Marked {

        private static final float RADIUS = 124, MIDDLE = 164;
        private final int[] list;
        private final CharSequence[] names;
        private final CharSequence title = getString(R.string.AsteraDeletedMarkColor), about = getString(R.string.AsteraWheelInfo);
        private final Picked listener;
        private final Runnable onAny;
        private final Smooth turn = new Smooth(0, 900, SPRING_SOFT);
        private final SweepGradient rainbow = new SweepGradient(0, 0, new int[] { 0xFFFF3B30, 0xFFFFCC00, 0xFF34C759, 0xFF32ADE6, 0xFF5856D6, 0xFFFF2D55, 0xFFFF3B30 }, null);
        private RadialGradient ray;
        private final android.graphics.Matrix matrix = new android.graphics.Matrix();
        private int pressed = -1;

        /** @param colors the ready ones, as many as names without the first and the last */
        public Wheel(Context context, int[] colors, Picked listener, Runnable onAny) {
            super(context, 384);
            list = colors;
            names = getString(R.string.AsteraWheelNames).split(",");
            this.listener = listener;
            this.onAny = onAny;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setContentDescription(title);
        }

        private int count() {
            return list.length + 2;
        }

        private int indexOf(int color) {
            if (color == 0) {
                return 0;
            }
            for (int i = 0; i < list.length; i++) {
                if ((list[i] | 0xFF000000) == (color | 0xFF000000)) {
                    return i + 1;
                }
            }
            return list.length + 1;
        }

        @Override
        void onMark(boolean first) {
            final float step = 360f / count(), to = -indexOf(mark.color) * step, now = turn.target();
            turn.set(to + 360 * Math.round((now - to) / 360f));
        }

        @Override
        protected void onColors() {
            ray = null;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float x = width / 2f, step = 360f / count(), rotation = turn.get();
            if (ray == null) {
                ray = new RadialGradient(0, 0, 1, alpha(colors.a, .44f), colors.a & 0xFFFFFF, Shader.TileMode.CLAMP);
            }
            final float glow = 98 * (1 + .1f * wave(now, 3400, 0));
            matrix.setScale(glow, glow);
            matrix.postTranslate(x, MIDDLE);
            ray.setLocalMatrix(matrix);
            fill(0xFFFFFFFF).setShader(ray);
            canvas.drawCircle(x, MIDDLE, glow, fill);
            fill.setShader(null);

            final int selected = indexOf(mark.color);
            for (int i = 0; i < count(); i++) {
                final double angle = Math.toRadians(i * step + rotation - 90);
                final float cx = x + (float) Math.cos(angle) * RADIUS, cy = MIDDLE + (float) Math.sin(angle) * RADIUS;
                final float chosen = i == selected ? SPRING.getInterpolation(changed(520)) : 0;
                float r = 17.5f + 3 * chosen - (i == pressed ? 3 : 0);
                if (chosen > 0) {
                    canvas.drawCircle(cx, cy, r + 4.5f, line(alpha(colors.ink, chosen), 2.4f));
                }
                if (i == 0) {
                    canvas.drawCircle(cx, cy, r - .7f, line(alpha(colors.ink, .5f), 1.5f));
                    canvas.drawLine(cx - 6, cy + 6, cx + 6, cy - 6, line);
                } else if (i == count() - 1) {
                    matrix.setTranslate(cx, cy);
                    rainbow.setLocalMatrix(matrix);
                    fill(0xFFFFFFFF).setShader(rainbow);
                    canvas.drawCircle(cx, cy, r, fill);
                    fill.setShader(null);
                    if (i == selected) {
                        canvas.drawCircle(cx, cy, r * .6f, fill(mark.color | 0xFF000000));
                    }
                } else {
                    final int color = list[i - 1] | 0xFF000000;
                    bright(color, cx - r, cy - r, cx + r, cy + r);
                    canvas.drawCircle(cx, cy, r, fill);
                    // black is seen on black, and white on white
                    canvas.drawCircle(cx, cy, r - .5f, line(alpha(colors.ink, .2f), 1));
                }
            }

            final int color = mark.color == 0 ? colors.ink : mark.color;
            final float t = changed(520), pop = bump(t, .18f);
            words(21, true, color);
            final float icon = mark.icon == 0 ? 0 : 32, wide = Math.min(190, text.measureText(mark.text, 0, mark.text.length()) + icon);
            canvas.save();
            canvas.scale(pop, pop, x, MIDDLE - 8);
            if (mark.icon != 0) {
                icon(canvas, mark.icon, x - wide / 2f + 12, MIDDLE - 8, 25, color);
                words(21, true, color);
            }
            line(canvas, mark.text, x - wide / 2f + icon, MIDDLE - 8, 190 - icon);
            canvas.restore();
            if (selected < names.length) {
                words(14, false, alpha(colors.sub, t));
                center(canvas, names[selected].toString().trim(), x, MIDDLE + 20, 180);
            }
            caption(canvas, title, about, 342, width - 30);
        }

        private int indexAt(MotionEvent event) {
            final float unit = Math.min(org.telegram.messenger.AndroidUtilities.density, getWidth() / 300f);
            final float dx = (event.getX() - getWidth() / 2f) / unit, dy = event.getY() / unit - MIDDLE;
            if (Math.abs(Math.hypot(dx, dy) - RADIUS) > 27) {
                return -1;
            }
            final double angle = Math.toDegrees(Math.atan2(dy, dx)) + 90 - turn.target();
            return (int) Math.round(((angle % 360 + 360) % 360) / (360.0 / count())) % count();
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressed = indexAt(event);
                    invalidate();
                    return pressed >= 0;
                case MotionEvent.ACTION_UP:
                    if (pressed >= 0 && pressed == indexAt(event)) {
                        pick(pressed);
                    }
                    // fall through
                case MotionEvent.ACTION_CANCEL:
                    pressed = -1;
                    invalidate();
                    return true;
            }
            return true;
        }

        private void pick(int index) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (index == count() - 1) {
                onAny.run();
            } else if (index != indexOf(mark.color)) {
                listener.onPick(index == 0 ? 0 : list[index - 1] | 0xFF000000);
            }
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.SeekBar");
            final int selected = indexOf(mark.color);
            info.setText(selected < names.length ? names[selected].toString().trim() : "");
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        }

        @Override
        public boolean performAccessibilityAction(int action, Bundle arguments) {
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                pick((indexOf(mark.color) + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : count() - 1)) % count());
                return true;
            }
            return super.performAccessibilityAction(action, arguments);
        }
    }

    /** Everything goes back: an arrow makes a turn. */
    public static final class Back extends PageScene {

        private static final int[] BARS = { 0xFFFFC53D, 0xFFFF8A00, 0xFFFF5A1F };

        public Back(Context context) {
            super(context, 130, 72);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float t = now == 0 ? 0 : now % 5000 / 5000f;
            canvas.save();
            canvas.rotate(-360 * EASE.getInterpolation(HomeMotion.part(t, .5f, .8f)), 30, 34);
            icon(canvas, PageIcon.RESET, 30, 34, 56, colors.readable(0xFFFF8A00, .08f), 2);
            canvas.restore();
            final float[] wide = { 46, 30, 38 };
            for (int i = 0; i < 3; i++) {
                final float go = (float) Math.sin(Math.PI * HomeMotion.part(t, .5f + i * .03f, .84f + i * .03f));
                final float left = 74 + 24 * go;
                rect.set(left, 13 + i * 16, left + wide[i], 22 + i * 16);
                canvas.drawRoundRect(rect, 4.5f, 4.5f, fill(alpha(BARS[i], 1 - .8f * go)));
            }
        }
    }

    /** Messages fall into the bin. */
    public static final class Clean extends PageScene {

        private static final int[] MESSAGES = { 0xFF1E9BFF, 0xFF16B34A, 0xFFFF8A00 };

        public Clean(Context context) {
            super(context, 130, 72);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            float shake = 0;
            for (int i = 0; i < 3; i++) {
                final float t = now == 0 ? (i == 0 ? .2f : 1) : (now % 4500 / 4500f + 1 - i / 3f) % 1f;
                final float in = HomeMotion.part(t, 0, .1f), go = EASE.getInterpolation(HomeMotion.part(t, .16f, .34f));
                if (go >= 1) {
                    shake = Math.max(shake, 1 - HomeMotion.part(t, .34f, .44f));
                    continue;
                }
                final float cx = HomeMotion.mix(106, 30, go), cy = 32 - 26 * (float) Math.sin(Math.PI * go) + 4 * go, size = (1 - .7f * go) * SPRING.getInterpolation(in);
                rect.set(cx - 22 * size, cy - 10 * size, cx + 22 * size, cy + 10 * size);
                canvas.drawRoundRect(rect, 11 * size, 11 * size, fill(alpha(MESSAGES[i], HomeMotion.clamp(in * 2) * (1 - HomeMotion.part(go, .8f, 1)))));
            }
            canvas.save();
            canvas.rotate(8 * shake * (float) Math.sin(shake * 14), 30, 56);
            icon(canvas, PageIcon.BIN, 30, 36, 54, colors.readable(0xFFFF3B30, .08f), 2);
            canvas.restore();
        }
    }
}
