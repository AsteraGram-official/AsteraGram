package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;

/** The drawings of the pages with the color of the name, the fonts and the icons. */
@SuppressLint("ViewConstructor")
public final class StyleScenes {

    private StyleScenes() {
    }

    /** The photo of the user. All sizes are pixels. */
    public interface Photo {
        /** @return the radius of its corners */
        float draw(Canvas canvas, float x, float y, float size);
    }

    /** The frame as it lies on a photo in the chats. */
    public interface Frame {
        void draw(Canvas canvas, int color, RectF bounds, float radius);
    }

    /** A scene with the own photo and name. */
    private abstract static class Own extends PageScene {

        final CharSequence name;
        private final Photo photo;
        int nameColor, frameColor;
        private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();

        Own(Context context, float heightDp, CharSequence name, Photo photo) {
            super(context, 300, heightDp);
            this.name = name;
            this.photo = photo;
        }

        public void setStyle(int name, int frame) {
            nameColor = name;
            frameColor = frame;
            invalidate();
        }

        /** In the units of the scene; the picture itself is drawn in pixels. */
        final void photo(Canvas canvas, float x, float y, float size, Frame frame) {
            final float density = AndroidUtilities.density;
            canvas.save();
            canvas.scale(1 / density, 1 / density);
            final float r = photo.draw(canvas, x * density, y * density, size * density);
            if (frame != null && frameColor != 0) {
                bounds.set(x * density, y * density, (x + size) * density, (y + size) * density);
                frame.draw(canvas, frameColor, bounds, r);
            }
            canvas.restore();
        }

        /** The name can have emoji, so it is laid out. */
        final StaticLayout name(float size, float room) {
            namePaint.setTypeface(AndroidUtilities.bold());
            namePaint.setTextSize(size * AndroidUtilities.density);
            final CharSequence shown = TextUtils.ellipsize(name, namePaint, room * AndroidUtilities.density, TextUtils.TruncateAt.END);
            return new StaticLayout(shown, namePaint, (int) Math.ceil(Layout.getDesiredWidth(shown, namePaint)) + 1, Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
        }

        static float widthOf(StaticLayout layout) {
            return layout.getWidth() / AndroidUtilities.density;
        }

        final void draw(Canvas canvas, StaticLayout layout, float x, float middle, int color, Shader shader) {
            final float density = AndroidUtilities.density;
            canvas.save();
            canvas.translate(x, middle - layout.getHeight() / density / 2f);
            canvas.scale(1 / density, 1 / density);
            layout.getPaint().setColor(color);
            layout.getPaint().setShader(shader);
            layout.draw(canvas);
            layout.getPaint().setShader(null);
            canvas.restore();
        }

        final int nameInk() {
            return nameColor == 0 ? colors.ink : nameColor;
        }
    }

    /** The photo in a ring that turns, and the name under it. */
    public static final class Me extends Own {

        private final Smooth jump = new Smooth(1, 620, t -> t);
        private StaticLayout title;
        private float titleRoom;
        private SweepGradient ring;
        private int ringColor;
        private final Matrix turn = new Matrix(), pass = new Matrix();
        private LinearGradient band;
        private int bandColor;
        private int jumps = 1;

        public Me(Context context, CharSequence name, Photo photo) {
            super(context, 232, name, photo);
        }

        @Override
        public void setStyle(int name, int frame) {
            if (name != nameColor || frame != frameColor) {
                jump.set(++jumps);
            }
            super.setStyle(name, frame);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            jump.get();
            final float t = jump.progress(), x = width / 2f, y = 92 - 3 * wave(now, 4200, 0);
            canvas.save();
            final float size = bump(t, .16f);
            canvas.scale(size, size, x, y);
            canvas.rotate(t < 1 ? 7 * (float) Math.sin(t * Math.PI * 2) * (1 - t) : 0, x, y);

            final int color = frameColor == 0 ? 0 : frameColor;
            if (color != 0) {
                for (int i = 4; i > 0; i--) {
                    canvas.drawCircle(x, y, 64 + i * 4, fill(alpha(color, .07f + .02f * wave(now, 2600, 0))));
                }
                if (ring == null || ringColor != color) {
                    ringColor = color;
                    final int light = androidx.core.graphics.ColorUtils.blendARGB(color, 0xFFFFFFFF, .55f), deep = androidx.core.graphics.ColorUtils.blendARGB(color, 0xFF000000, .22f);
                    ring = new SweepGradient(0, 0, new int[] { color, light, color, deep, color }, null);
                }
                turn.setRotate(cycle(now, 5200, .1f) * 360);
                turn.postTranslate(x, y);
                ring.setLocalMatrix(turn);
                line(0xFFFFFFFF, 7).setShader(ring);
                canvas.drawCircle(x, y, 60.5f, line);
                line.setShader(null);
            } else {
                canvas.drawCircle(x, y, 61, line(colors.line, 1.4f));
            }
            photo(canvas, x - 52, y - 52, 104, null);
            canvas.restore();

            if (title == null || titleRoom != width) {
                titleRoom = width;
                title = name(25, width - 50);
            }
            final int ink = nameInk();
            Shader shader = null;
            final float wide = title.getWidth();
            if (nameColor != 0 && now != 0) {
                if (band == null || bandColor != ink) {
                    bandColor = ink;
                    final int light = androidx.core.graphics.ColorUtils.blendARGB(ink, 0xFFFFFFFF, colors.dark ? .6f : .45f);
                    band = new LinearGradient(0, 0, 1, 0, new int[] { ink, ink, light, ink, ink }, new float[] { 0, .3f, .5f, .7f, 1 }, Shader.TileMode.CLAMP);
                }
                pass.setScale(Math.max(1, wide * .8f), 1);
                pass.postTranslate(wide * (-.9f + 2f * HomeMotion.clamp(cycle(now, 3000, 0) * 1.5f)), 0);
                band.setLocalMatrix(pass);
                shader = band;
            }
            canvas.save();
            final float pop = bump(Math.max(0, t - .12f) / .88f, .09f);
            canvas.scale(pop, pop, x, 196);
            draw(canvas, title, x - widthOf(title) / 2f, 196, ink, shader);
            canvas.restore();
        }
    }

    /** The same in the list of chats and in a group. */
    public static final class Uses extends Own {

        private final CharSequence inList = getString(R.string.AsteraStyleInList), inGroup = getString(R.string.AsteraStyleInGroup);
        private final Frame frame;
        private StaticLayout first, second;
        private float room;
        private int changes = 1;
        private final Smooth jump = new Smooth(1, 560, t -> t);

        public Uses(Context context, CharSequence name, Photo photo, Frame frame) {
            super(context, 152, name, photo);
            this.frame = frame;
        }

        @Override
        public void setStyle(int name, int frame) {
            if (name != nameColor || frame != frameColor) {
                jump.set(++changes);
            }
            super.setStyle(name, frame);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            jump.get();
            final float t = jump.progress();
            if (first == null || room != width) {
                room = width;
                first = name(16, width - 100);
                second = name(14, width - 120);
            }
            final float one = bump(t, .1f), two = bump(Math.max(0, t - .15f) / .85f, .1f);
            canvas.save();
            canvas.scale(one, one, 41, 41);
            photo(canvas, 15, 15, 52, frame);
            canvas.restore();
            draw(canvas, first, 80, 31, nameInk(), null);
            words(14, false, colors.sub);
            line(canvas, inList, 80, 52, width - 95);

            canvas.save();
            canvas.scale(two, two, 32, 120);
            photo(canvas, 15, 102, 35, frame);
            canvas.restore();
            words(15, false, colors.ink);
            final float wide = Math.max(widthOf(second), Math.min(width - 90, text.measureText(inGroup, 0, inGroup.length()))) + 24;
            bubble(canvas, 58, 82, 58 + wide, 137, 18, LEFT, false, 1f);
            draw(canvas, second, 70, 98, nameInk(), null);
            words(15, false, colors.ink);
            line(canvas, inGroup, 70, 120, width - 90);
        }
    }

    /** Whether the colors have reached the others: a line with a mark, in the middle. */
    public static final class State extends PageScene {

        private CharSequence title = "";
        private boolean busy, failed;
        private final Smooth done = new Smooth(1, 420, HomeMotion.SPRING);

        public State(Context context) {
            super(context, 300, 52);
        }

        public void setState(CharSequence title, boolean busy, boolean failed) {
            this.title = title;
            this.busy = busy;
            this.failed = failed;
            done.set(busy ? 0 : 1);
            setContentDescription(title);
            invalidate();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            words(14.5f, true, colors.sub);
            final CharSequence shown = TextUtils.ellipsize(title, text, width - 90, TextUtils.TruncateAt.END);
            final float wide = text.measureText(shown, 0, shown.length()) + 30, x = (width - wide) / 2f, y = 30;
            line(canvas, shown, x + 30, y, width);
            final float in = done.get();
            if (busy) {
                rect.set(x + 2, y - 8, x + 18, y + 8);
                canvas.drawArc(rect, now == 0 ? 0 : now % 900 / 900f * 360, 265, false, line(colors.ink, 2.2f));
            } else {
                final int color = failed ? 0xFFFF9500 : HomeColors.GREEN;
                canvas.save();
                canvas.scale(in, in, x + 10, y);
                bright(color, x, y - 10, x + 20, y + 10);
                canvas.drawCircle(x + 10, y, 10.5f, fill);
                if (failed) {
                    canvas.drawLine(x + 10, y - 5, x + 10, y + 1, line(0xFFFFFFFF, 2.2f));
                    canvas.drawPoint(x + 10, y + 5, line);
                } else {
                    icon(canvas, PageIcon.CHECK, x + 10, y, 14, 0xFFFFFFFF, 2.4f);
                }
                canvas.restore();
            }
        }
    }

    /** The letters of a font, each of its own color; with a new font they come flying. */
    public static final class Letters extends PageScene {

        private final String letters = getString(R.string.AsteraFontPreview);
        private final CharSequence phrase = getString(R.string.AsteraFontPhrase);
        private Typeface face, regular;
        private long shownAt;

        public Letters(Context context) {
            super(context, 300, 196);
        }

        public void setFace(Typeface bold, Typeface regular, boolean animated) {
            face = bold;
            this.regular = regular;
            shownAt = animated && HomeMotion.isAllowed() ? android.os.SystemClock.uptimeMillis() : 0;
            invalidate();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final Typeface used = face == null ? AndroidUtilities.bold() : face;
            words(54, used, 0xFFFFFFFF);
            float all = text.measureText(letters), size = 54;
            if (all > width - 44) {
                size *= (width - 44) / all;
                words(size, used, 0xFFFFFFFF);
                all = text.measureText(letters);
            }
            final long passed = shownAt == 0 ? 100_000 : android.os.SystemClock.uptimeMillis() - shownAt;
            final float y = 82 - (text.ascent() + text.descent()) / 2f;
            float x = (width - all) / 2f;
            for (int i = 0; i < letters.length(); i++) {
                final String letter = letters.substring(i, i + 1);
                final float wide = text.measureText(letter);
                if (letter.charAt(0) != ' ') {
                    final float t = HomeMotion.clamp((passed - i * 45) / 700f), go = 1 - HomeMotion.SPRING.getInterpolation(t);
                    final int color = PageTint.RAINBOW[i % PageTint.RAINBOW.length];
                    canvas.save();
                    canvas.translate(x + wide / 2f, y + (i % 2 == 0 ? 70 : -70) * go - (now == 0 ? 0 : 5 * wave(now, 2800, -i * .09f)));
                    canvas.rotate((i * 37 % 100 - 50) * go, 0, -size * .35f);
                    final float scale = 1 - .6f * go;
                    canvas.scale(scale, scale, 0, -size * .35f);
                    text.setColor(alpha(colors.glass || colors.dark ? HomeColors.lit(color) : color, HomeMotion.clamp(t * 3)));
                    canvas.drawText(letter, -wide / 2f, 0, text);
                    canvas.restore();
                }
                x += wide;
            }
            final float in = HomeMotion.clamp((passed - 260) / 420f);
            words(17, regular == null ? AndroidUtilities.regular() : regular, alpha(colors.sub, in));
            center(canvas, phrase, width / 2f, 148 + 10 * (1 - HomeMotion.OUT.getInterpolation(in)), width - 40);
            if (shownAt != 0) {
                if (passed < 700 + letters.length() * 45) {
                    postInvalidateOnAnimation();
                } else {
                    shownAt = 0;
                }
            }
        }
    }

    /** The icon of the app in its own light. */
    public static final class BigIcon extends PageScene {

        public static final int SIZE = 164;

        private Drawable icon, before;
        private CharSequence title = "", about = "";
        private int glow = 0xFF8E8E93;
        private long changedAt;
        private RadialGradient halo;
        private int haloColor;
        private final Matrix place = new Matrix();
        private final android.graphics.Camera camera = new android.graphics.Camera();
        private final Matrix tilt = new Matrix();

        public BigIcon(Context context) {
            super(context, 300, 300);
            camera.setLocation(0, 0, -14);
        }

        public void setIcon(Drawable drawable, CharSequence title, CharSequence about, boolean animated) {
            if (before != null) {
                before.setCallback(null);
            }
            before = icon;
            icon = drawable;
            icon.setCallback(this);
            this.title = title;
            this.about = about == null ? "" : about;
            changedAt = animated && HomeMotion.isAllowed() ? android.os.SystemClock.uptimeMillis() : 0;
            invalidate();
        }

        public void setGlow(int color) {
            glow = color == 0 ? 0xFF8E8E93 : color | 0xFF000000;
            invalidate();
        }

        @Override
        protected boolean verifyDrawable(Drawable who) {
            return who == icon || who == before || super.verifyDrawable(who);
        }

        private void picture(Canvas canvas, Drawable drawable, float x, float y, float scale, float turn, float alpha, float yaw, float pitch) {
            if (drawable == null || alpha <= 0) {
                return;
            }
            final float density = AndroidUtilities.density;
            final int size = drawable.getIntrinsicWidth() > 0 ? drawable.getIntrinsicWidth() : Math.round(SIZE * density);
            canvas.save();
            canvas.translate(x, y);
            camera.save();
            camera.rotateY(yaw);
            camera.rotateX(pitch);
            camera.getMatrix(tilt);
            camera.restore();
            canvas.concat(tilt);
            canvas.rotate(turn);
            final float fit = SIZE / (float) size * scale;
            canvas.scale(fit, fit);
            canvas.translate(-size / 2f, -size / 2f);
            drawable.setBounds(0, 0, size, size);
            drawable.setAlpha(Math.round(255 * alpha));
            drawable.draw(canvas);
            canvas.restore();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float passed = changedAt == 0 ? 10_000 : android.os.SystemClock.uptimeMillis() - changedAt;
            final float x = width / 2f, y = 110;
            if (halo == null || haloColor != glow) {
                haloColor = glow;
                halo = new RadialGradient(0, 0, 1, new int[] { alpha(glow, .75f), alpha(glow, .28f), glow & 0xFFFFFF }, new float[] { 0, .55f, 1 }, Shader.TileMode.CLAMP);
            }
            final float wide = 138 + 10 * wave(now, 3600, 0) + 26 * (float) Math.sin(Math.PI * HomeMotion.clamp(passed / 700f));
            place.setScale(wide, wide);
            place.postTranslate(x, y + 6);
            halo.setLocalMatrix(place);
            fill(0xFFFFFFFF).setShader(halo);
            canvas.drawCircle(x, y + 6, wide, fill);

            final float yaw = now == 0 ? 0 : 9 * (float) Math.sin(now % 6000 / 6000.0 * Math.PI * 2), pitch = now == 0 ? 0 : 5 * (float) Math.cos(now % 7600 / 7600.0 * Math.PI * 2);
            final float gone = HomeMotion.clamp(passed / 240f), in = HomeMotion.clamp((passed - 60) / 620f), spring = HomeMotion.SPRING.getInterpolation(in);
            if (gone < 1) {
                picture(canvas, before, x, y, 1 - .35f * gone, 14 * gone, 1 - gone, 0, 0);
            } else if (before != null) {
                before.setCallback(null);
                before = null;
            }
            picture(canvas, icon, x, y - 18 * (float) Math.sin(Math.PI * in), .45f + .55f * spring, -22 * (1 - spring), HomeMotion.clamp(in * 4), yaw + 40 * (1 - spring), pitch);

            final float words = HomeMotion.clamp((passed - 120) / 420f), rise = 14 * (1 - HomeMotion.SPRING_SOFT.getInterpolation(words));
            words(23, true, alpha(colors.ink, words));
            center(canvas, title, x, 236 + rise, width - 40);
            final float later = HomeMotion.clamp((passed - 190) / 420f);
            words(14.5f, false, alpha(colors.sub, later));
            center(canvas, about, x, 264 + 14 * (1 - HomeMotion.SPRING_SOFT.getInterpolation(later)), width - 36);
            if (changedAt != 0) {
                if (passed < 760) {
                    postInvalidateOnAnimation();
                } else {
                    changedAt = 0;
                }
            }
        }
    }
}
