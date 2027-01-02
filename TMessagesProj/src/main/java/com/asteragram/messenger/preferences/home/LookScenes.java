package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;
import static com.asteragram.messenger.preferences.home.HomeMotion.OUT;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING_SOFT;
import static com.asteragram.messenger.preferences.home.HomeMotion.clamp;
import static com.asteragram.messenger.preferences.home.HomeMotion.frames;
import static com.asteragram.messenger.preferences.home.HomeMotion.mix;
import static com.asteragram.messenger.preferences.home.HomeMotion.part;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;

import java.util.Random;

/** The drawings of the page with the look of the app. */
@SuppressLint("ViewConstructor")
public final class LookScenes {

    private LookScenes() {
    }

    /** Snow for a small place. The styles are those of the real one: fine, flakes, sparse, own. */
    private static final class Snow {

        private final Random random = new Random(3);
        private float[] x = new float[0], y, size, speed, turn;
        private int count, style = -1, ownSize, ownDensity;
        private boolean flakes;
        private long last;

        void set(int style, int ownSize, int ownDensity, float share) {
            if (this.style == style && this.ownSize == ownSize && this.ownDensity == ownDensity) {
                return;
            }
            this.style = style;
            this.ownSize = ownSize;
            this.ownDensity = ownDensity;
            count = Math.round(share * (style == 0 ? 70 : style == 1 ? 30 : style == 2 ? 22 : ownDensity * 13));
            flakes = style == 1 || style == 3 && ownSize > 4;
            final float base = style == 0 ? 1.5f : style == 1 ? 6 : style == 2 ? 2.4f : 1 + ownSize * .85f;
            final float fast = style == 0 ? 1 : style == 1 ? .7f : style == 2 ? .8f : .6f + ownSize * .05f;
            x = new float[count];
            y = new float[count];
            size = new float[count];
            speed = new float[count];
            turn = new float[count];
            for (int i = 0; i < count; i++) {
                x[i] = random.nextFloat();
                y[i] = random.nextFloat();
                size[i] = base * (.6f + random.nextFloat() * .7f);
                speed[i] = fast * (.6f + random.nextFloat() * .7f);
                turn[i] = random.nextFloat() * 6;
            }
        }

        void draw(Canvas canvas, PageScene scene, float width, float height, long now, float alpha) {
            final float dt = now == 0 || last == 0 ? 0 : Math.min(.05f, (now - last) / 1000f);
            last = now;
            final int color = HomeScene.alpha(scene.colors.dark ? 0xFFFFFFFF : 0xFF8E8E94, .9f * alpha);
            for (int i = 0; i < count; i++) {
                y[i] += speed[i] * dt * 22 / height;
                turn[i] += dt * speed[i];
                if (y[i] > 1.05f) {
                    y[i] = -.05f;
                    x[i] = random.nextFloat();
                }
                final float cx = x[i] * width + (float) Math.sin(turn[i]) * 9, cy = y[i] * height;
                if (flakes) {
                    scene.line(color, Math.max(.8f, size[i] * .2f));
                    for (int k = 0; k < 3; k++) {
                        final double a = turn[i] * .5 + k * 1.047;
                        final float dx = (float) Math.cos(a) * size[i], dy = (float) Math.sin(a) * size[i];
                        canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, scene.line);
                    }
                } else {
                    canvas.drawCircle(cx, cy, size[i], scene.fill(color));
                }
            }
        }
    }

    /** Lights on a wire, they blink in turn. */
    private static void garland(Canvas canvas, PageScene scene, Path wire, float width, long now, float in) {
        if (in <= 0) {
            return;
        }
        final int spans = Math.max(3, Math.round(width / 84));
        final float span = (width + 20) / spans;
        canvas.save();
        canvas.translate(-10, -34 * (1 - in));
        wire.rewind();
        wire.moveTo(0, 3);
        for (int i = 0; i < spans; i++) {
            wire.quadTo(span * (i + .5f), 31, span * (i + 1), 3);
        }
        canvas.drawPath(wire, scene.line(HomeScene.alpha(scene.colors.ink, .5f), 1.4f));
        for (int i = 0; i < spans; i++) {
            for (int k = 0; k < 3; k++) {
                final float q = .2f + k * .3f, x = span * (i + q), y = 3 + 56 * q * (1 - q) + 4;
                final int color = scene.colors.ink;
                final float glow = now == 0 ? .6f : PageScene.wave(now, 1800, (i * 3 + k) * .37f);
                canvas.drawCircle(x, y, 8.5f, scene.fill(HomeScene.alpha(color, .32f * glow)));
                canvas.drawCircle(x, y, 4.2f, scene.fill(HomeScene.alpha(color, .55f + .45f * glow)));
            }
        }
        canvas.restore();
    }

    /** The list of chats, as it is set now. */
    public static final class Chats extends PageScene {

        private final CharSequence[] titles = { getString(R.string.exteraAppName), getString(R.string.FilterChats) };
        private final CharSequence[] names = { getString(R.string.AsteraSceneMaria), getString(R.string.AsteraLookGroup), getString(R.string.AsteraLookFriend) };
        private final CharSequence[] texts = { getString(R.string.AsteraSceneOwn), getString(R.string.AsteraLookGroupText), getString(R.string.AsteraLookFriendText) };
        private final CharSequence author = getString(R.string.AsteraLookAuthor);
        private final Smooth title = new Smooth(0, 420, EASE), center = new Smooth(0, 560, SPRING_SOFT), mini = new Smooth(0, 460, SPRING_SOFT);
        private final Smooth snowing = new Smooth(0, 500, EASE), lights = new Smooth(0, 700, SPRING_SOFT), corner = new Smooth(1, 160, EASE);
        private final Snow snow = new Snow();
        private final Path wire = new Path();

        public Chats(Context context) {
            super(context, 300, 246);
        }

        public void setState(boolean chatsTitle, boolean centered, boolean miniAvatars, float corners) {
            title.set(chatsTitle ? 1 : 0);
            center.set(centered ? 1 : 0);
            mini.set(miniAvatars ? 1 : 0);
            corner.set(corners);
        }

        public void setWinter(boolean snowOn, int style, int size, int density, boolean garlandOn) {
            snow.set(style, size, density, 1);
            snowing.set(snowOn ? 1 : 0);
            lights.set(garlandOn ? 1 : 0);
            invalidate();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float t = title.get(), mid = center.get();
            for (int i = 0; i < 2; i++) {
                final float seen = i == 0 ? 1 - t : t;
                if (seen <= 0) {
                    continue;
                }
                words(20, true, alpha(colors.ink, seen));
                final float size = text.measureText(titles[i], 0, titles[i].length());
                line(canvas, titles[i], mix(16, (width - size) / 2f, mid), 43 + (i == 0 ? -12 * t : 12 * (1 - t)), width - 70);
            }
            icon(canvas, PageIcon.SEARCH, width - 26, 43, 22, colors.ink, 2);

            final String[] times = { "11:54", "11:40", "10:02" };
            final int[] people = { 0, 1, 3 };
            final float in = Math.max(0, mini.get());
            for (int i = 0; i < 3; i++) {
                final float y = 90 + i * 57;
                avatar(canvas, names[i].subSequence(0, 1), people[i], 38, y, 22.5f, 22.5f * corner.get(), 1f);
                words(12.5f, false, colors.sub);
                final float clock = text.measureText(times[i]);
                line(canvas, times[i], width - 15 - clock, y - 10, clock + 2);
                words(15.5f, true, colors.ink);
                line(canvas, names[i], 72, y - 10, width - 100 - clock);
                float x = 72;
                if (i == 1) {
                    if (in > 0) {
                        avatar(canvas, author.subSequence(0, 1), 2, x + 8.5f, y + 11, 8.5f * in, 8.5f * in * corner.get(), 1f);
                    }
                    x += 22 * in;
                    words(13.5f, false, colors.readable(colors.a, .2f));
                    x += line(canvas, author + ": ", x, y + 11, 100);
                }
                words(13.5f, false, colors.sub);
                line(canvas, texts[i], x, y + 11, width - 15 - x);
            }
            final float falls = snowing.get();
            if (falls > 0) {
                snow.draw(canvas, this, width, heightDp, now, falls);
            }
            garland(canvas, this, wire, width, now, lights.get());
        }
    }

    /** Five avatars go from squares to circles with the slider. */
    public static final class Avatars extends PageScene {

        private final CharSequence letters = getString(R.string.AsteraSceneLetters);
        private final Smooth corner = new Smooth(1, 90, OUT);

        public Avatars(Context context) {
            super(context, 290, 82);
        }

        public void setCorners(float value) {
            corner.set(value);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float step = Math.min(66, (width - 30 - 52) / 4f);
            for (int i = 0; i < 5; i++) {
                avatar(canvas, letters.subSequence(i, i + 1), i, width / 2f + (i - 2) * step, 46 - 4 * wave(now, 3400, -i * .12f), 26, 26 * corner.get(), 1f);
            }
        }
    }

    /** Two balls roll under two messages: with the glass they are seen through. */
    public static final class Glass extends PageScene {

        private final Smooth on = new Smooth(0, 520, EASE);
        private final CharSequence first = getString(R.string.AsteraLookGlass1), second = getString(R.string.AsteraLookGlass2);
        private RadialGradient sun, sea;
        private final android.graphics.Matrix matrix = new android.graphics.Matrix();

        public Glass(Context context, boolean enabled) {
            super(context, 300, 150);
            on.set(enabled ? 1 : 0);
        }

        public void setOn(boolean value) {
            on.set(value ? 1 : 0);
        }

        private void ball(Canvas canvas, RadialGradient shader, float x, float y, float r) {
            matrix.setScale(r, r);
            matrix.postTranslate(x - r * .3f, y - r * .4f);
            shader.setLocalMatrix(matrix);
            fill.setColor(0xFFFFFFFF);
            fill.setShader(shader);
            canvas.drawCircle(x, y, r, fill);
        }

        private void message(Canvas canvas, CharSequence value, boolean mine, float width, float y, float glass) {
            words(15.5f, false, 0);
            final float size = Math.min(width - 50, text.measureText(value, 0, value.length()) + 28), left = mine ? width - 14 - size : 14;
            bubble(canvas, left, y, left + size, y + 38, 19, mine ? RIGHT : LEFT, false, 0);
            rect.set(left, y, left + size, y + 38);
            final int plain = mine ? (colors.dark ? 0xFFFFFFFF : 0xFF111111) : colors.dark ? 0xFF2A2A2C : 0xFFF7F7F7;
            canvas.drawRoundRect(rect, 19, 19, fill(alpha(plain, 1 - glass)));
            canvas.drawRoundRect(rect, 19, 19, fill(alpha(colors.dark ? 0xFF000000 : 0xFFFFFFFF, .34f * glass)));
            if (glass > 0) {
                canvas.drawRoundRect(rect, 19, 19, fill(alpha(0xFFFFFFFF, .5f * glass), 0x08FFFFFF, left, y, left + size * .5f, y + 38));
                if (!colors.dark) {
                    canvas.drawRoundRect(rect, 19, 19, line(alpha(0xFF000000, .2f * glass), 1f));
                }
                rect.inset(.7f, .7f);
                canvas.drawRoundRect(rect, 18.3f, 18.3f, line(alpha(0xFFFFFFFF, .7f * glass), 1.3f));
            }
            final int solid = mine ? (colors.dark ? 0xFF111111 : 0xFFFFFFFF) : colors.dark ? 0xFFFFFFFF : 0xFF111111;
            words(15.5f, false, androidx.core.graphics.ColorUtils.blendARGB(solid, colors.dark ? 0xFFFFFFFF : 0xFF111111, glass));
            line(canvas, value, left + 14, y + 19, size - 26);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            if (sun == null) {
                sun = new RadialGradient(0, 0, 1.5f, colors.dark ? new int[] { 0xFFFFFFFF, 0xFFA9A9B0, 0xFF55555A } : new int[] { 0xFFB9B9BF, 0xFF5B5B60, 0xFF1C1C1E }, new float[] { 0, .55f, 1 }, Shader.TileMode.CLAMP);
                sea = new RadialGradient(0, 0, 1.5f, colors.dark ? new int[] { 0xFFD0D0D6, 0xFF7C7C83, 0xFF3A3A3E } : new int[] { 0xFFD5D5DA, 0xFF8C8C93, 0xFF44444A }, new float[] { 0, .55f, 1 }, Shader.TileMode.CLAMP);
            }
            canvas.save();
            canvas.clipRect(0, 0, width, 150);
            final float a = wave(now, 21000, .22f), b = wave(now, 15000, .4f);
            ball(canvas, sun, mix(60, width * .62f, a), 84 - 24 * wave(now, 9000, .1f), 66);
            ball(canvas, sea, mix(width - 50, width * .4f, b), 92 + 18 * wave(now, 7000, .3f), 38);
            final float glass = on.get();
            message(canvas, first, false, width, 20, glass);
            message(canvas, second, true, width, 94, glass);
            canvas.restore();
        }
    }

    /** Two letters in one font after another, for a tile. */
    public static final class Fonts extends PageScene {

        private static final String[] FILES = { "LiberationSerif.ttf", "DejaVuMono.ttf", "FreeSans.ttf" };
        private final CharSequence sample = getString(R.string.AsteraTileSample);
        private final Typeface[] faces = new Typeface[FILES.length + 1];

        public Fonts(Context context) {
            super(context, 90, 62);
            faces[0] = AndroidUtilities.bold();
            final android.content.res.AssetManager assets = context.getAssets();
            Utilities.globalQueue.postRunnable(() -> {
                for (int i = 0; i < FILES.length; i++) {
                    try {
                        final Typeface face = Typeface.createFromAsset(assets, "astera_fonts/" + FILES[i]);
                        final int index = i + 1;
                        AndroidUtilities.runOnUIThread(() -> faces[index] = face);
                    } catch (Throwable ignore) {
                    }
                }
            });
        }

        @Override
        public void refresh() {
            faces[0] = AndroidUtilities.bold();
            invalidate();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final long length = 2400;
            final int step = now == 0 ? 0 : (int) (now / length % faces.length);
            final float t = now == 0 ? 1 : part(now % length, 0, 620), go = SPRING_SOFT.getInterpolation(t);
            canvas.save();
            canvas.clipRect(-4, 0, width + 4, 62);
            for (int i = 0; i < 2; i++) {
                final int index = i == 0 ? (step + faces.length - 1) % faces.length : step;
                final float seen = i == 0 ? 1 - t * 1.6f : t * 1.6f;
                if (seen <= 0) {
                    continue;
                }
                words(46, faces[index] != null ? faces[index] : faces[0], 0xFFFFFFFF);
                text.setShader(pair(colors.a, colors.b, 0, 12, 76, 52));
                text.setAlpha(Math.round(255 * clamp(seen)));
                canvas.drawText(sample, 0, sample.length(), 0, 47 + (i == 0 ? -54 * go : 54 * (1 - go)), text);
                text.setShader(null);
            }
            canvas.restore();
        }
    }

    /** The icon of the app, for a tile. */
    public static final class Icon extends PageScene {

        private Drawable drawable;

        public Icon(Context context) {
            super(context, 90, 62);
        }

        public void setIcon(Drawable drawable) {
            this.drawable = drawable;
            drawable.setCallback(this);
            invalidate();
        }

        @Override
        protected boolean verifyDrawable(Drawable who) {
            return who == drawable || super.verifyDrawable(who);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            if (drawable == null) {
                return;
            }
            final float t = cycle(now, 5200, 1), turn = frames(t, EASE, 0, 0, .05f, -9, .1f, 7, .15f, -4, .2f, 0, 1, 0);
            final float density = AndroidUtilities.density;
            canvas.save();
            canvas.rotate(turn, 29, 31);
            final float scale = 1 + .05f * wave(now, 5200, 0);
            canvas.scale(scale / density, scale / density, 29, 31);
            canvas.translate(29 - 29 * density, 31 - 31 * density);
            final int size = Math.round(56 * density), left = Math.round(density), top = Math.round(3 * density);
            drawable.setBounds(left, top, left + size, top + size);
            drawable.draw(canvas);
            canvas.restore();
        }
    }

    /** Winter on a strip of its own. */
    public static final class Winter extends PageScene {

        private final Smooth snowing = new Smooth(0, 500, EASE), lights = new Smooth(0, 700, SPRING_SOFT);
        private final Snow snow = new Snow();
        private final Path wire = new Path();

        public Winter(Context context) {
            super(context, 300, 96);
        }

        public void setWinter(boolean snowOn, int style, int size, int density, boolean garlandOn) {
            snow.set(style, size, density, .6f);
            snowing.set(snowOn ? 1 : 0);
            lights.set(garlandOn ? 1 : 0);
            invalidate();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float falls = snowing.get();
            // drifts
            final int drift = colors.dark ? 0xFFFFFFFF : 0xFF9C9CA2;
            canvas.save();
            canvas.clipRect(0, 0, width, 96);
            canvas.drawCircle(width * .22f, 96 + 150, 176 - 8 * (1 - falls), fill(alpha(drift, .16f + .1f * falls)));
            canvas.drawCircle(width * .8f, 96 + 190, 212 - 10 * (1 - falls), fill(alpha(drift, .2f + .14f * falls)));
            if (falls > 0) {
                snow.draw(canvas, this, width, 96, now, falls);
            }
            garland(canvas, this, wire, width, now, lights.get());
            canvas.restore();
        }
    }

    /** A page opens over another: with the springs it goes a little too far and comes back. */
    public static final class Springs extends PageScene {

        private final Smooth on = new Smooth(0, 300, EASE);

        public Springs(Context context, boolean enabled) {
            super(context, 200, 100);
            on.set(enabled ? 1 : 0);
        }

        public void setOn(boolean value) {
            on.set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float t = cycle(now, 3400, .5f), springy = on.get(), x = width / 2f;
            final float go = part(t, .08f, .08f + mix(.14f, .26f, springy)), back = part(t, .62f, .62f + mix(.14f, .22f, springy));
            final float in = mix(EASE.getInterpolation(go), HomeMotion.SPRING.getInterpolation(go), springy) - EASE.getInterpolation(back);
            canvas.save();
            canvas.clipRect(0, 0, width, 100);
            final float under = 1 - .1f * springy * clamp(in);
            canvas.save();
            canvas.scale(under, under, x, 62);
            rect.set(x - 31, 16, x + 31, 130);
            canvas.drawRoundRect(rect, 14, 14, fill(alpha(colors.a, .22f)));
            canvas.drawRoundRect(rect, 14, 14, line(alpha(colors.a, .6f), 1.2f));
            for (int i = 0; i < 3; i++) {
                canvas.drawLine(x - 18, 34 + i * 18, x + 18 - i * 7, 34 + i * 18, line(alpha(colors.a, .6f), 4));
            }
            canvas.restore();
            final float left = x - 31 + 108 * (1 - in);
            final float seen = clamp(in * 3);
            rect.set(left, 16, left + 62, 130);
            fill(colors.a, colors.b, left, 16, left + 62, 130).setAlpha(Math.round(255 * seen));
            canvas.drawRoundRect(rect, 14, 14, fill);
            for (int i = 0; i < 3; i++) {
                canvas.drawLine(left + 13, 34 + i * 18, left + 49 - i * 9, 34 + i * 18, line(alpha(colors.onTint, .85f * seen), 4));
            }
            canvas.restore();
        }
    }
}
