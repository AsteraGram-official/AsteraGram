package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;
import static com.asteragram.messenger.preferences.home.HomeMotion.OUT;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING_SOFT;
import static com.asteragram.messenger.preferences.home.HomeMotion.clamp;
import static com.asteragram.messenger.preferences.home.HomeMotion.frames;
import static com.asteragram.messenger.preferences.home.HomeMotion.mix;
import static com.asteragram.messenger.preferences.home.HomeMotion.part;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextUtils;

import androidx.core.graphics.ColorUtils;

import com.asteragram.messenger.ExteraConfig;
import com.asteragram.messenger.style.AsteraUserStyle;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;

import java.util.Random;

/** The drawings of the tiles, see {@link HomeScene}. */
@SuppressLint("ViewConstructor")
final class HomeScenes {

    private HomeScenes() {
    }

    // the own avatar and name

    /** The own avatar in its frame and the name in its color. With no colors picked yet it goes through a few of them. */
    static final class Name extends HomeScene {

        private static final int[][] SAMPLES = {
            { 0xFF7A3CFF, 0xFFFF7FC8 }, { 0xFF0A84FF, 0xFF4FE0D0 }, { 0xFFFF4D3D, 0xFFFFB52E }, { 0xFF12A150, 0xFFB6E34A }, { 0xFFD6249F, 0xFF6F5CFF }
        };
        private static final float SIZE = 62, AVATAR = 46;

        private final int account;
        private final ImageReceiver avatar = new ImageReceiver(this);
        private final Matrix matrix = new Matrix();
        private int nameColor, frameColor;
        private int sample;
        private int first, second, fromFirst, fromSecond;
        private SweepGradient ring;
        private LinearGradient flow;
        private int ringFirst, ringSecond, flowFirst, flowSecond;
        private StaticLayout name;
        private float nameWidth;

        Name(Context context, int account) {
            super(context, 108, SIZE, 900, true);
            this.account = account;
            text.setTypeface(AndroidUtilities.bold());
            text.setTextSize(15);
            final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
            if (user != null) {
                avatar.setForUserOrChat(user, new AvatarDrawable(user));
            }
            refresh();
        }

        @Override
        public void refresh() {
            final long id = UserConfig.getInstance(account).getClientUserId();
            nameColor = AsteraUserStyle.getNameColor(id);
            frameColor = AsteraUserStyle.getFrameColor(id);
            first = fromFirst = SAMPLES[sample][0];
            second = fromSecond = SAMPLES[sample][1];
            invalidate();
        }

        private boolean isSample() {
            return nameColor == 0 && frameColor == 0;
        }

        @Override
        boolean canPlay() {
            return isSample();
        }

        @Override
        boolean play() {
            if (!isSample() || !super.play()) {
                return false;
            }
            fromFirst = first;
            fromSecond = second;
            sample = (sample + 1) % SAMPLES.length;
            first = SAMPLES[sample][0];
            second = SAMPLES[sample][1];
            return true;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            avatar.onAttachedToWindow();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            avatar.onDetachedFromWindow();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float t = time < 0 ? 1f : EASE.getInterpolation(part(time, 0, 900));
            final int a = ColorUtils.blendARGB(fromFirst, first, t), b = ColorUtils.blendARGB(fromSecond, second, t);
            final float turn = now % 5000 / 5000f;

            // the avatar has the shape that is set for all avatars
            final float corner = Math.min(AVATAR / 2f, ExteraConfig.getAvatarCorners(AVATAR, true));
            final float inset = (SIZE - AVATAR) / 2f;
            // the avatar with the letters is made for pixels
            final float density = AndroidUtilities.density;
            canvas.save();
            canvas.scale(1f / density, 1f / density);
            avatar.setRoundRadius(Math.round(corner * density));
            avatar.setImageCoords(inset * density, inset * density, AVATAR * density, AVATAR * density);
            avatar.draw(canvas);
            canvas.restore();

            line(colors.soft, 4);
            if (isSample() || frameColor != 0) {
                final int from = isSample() ? a : frameColor, to = isSample() ? b : ColorUtils.blendARGB(frameColor, 0xFFFFFFFF, .45f);
                if (ring == null || ringFirst != from || ringSecond != to) {
                    ringFirst = from;
                    ringSecond = to;
                    ring = new SweepGradient(0, 0, new int[] { from, to, from }, null);
                }
                matrix.setRotate(360 * turn);
                matrix.postTranslate(SIZE / 2f, SIZE / 2f);
                ring.setLocalMatrix(matrix);
                line.setColor(0xFFFFFFFF);
                line.setShader(ring);
            }
            rect.set(2, 2, SIZE - 2, SIZE - 2);
            final float outer = Math.min(rect.width() / 2f, corner * (SIZE - 4) / AVATAR);
            canvas.drawRoundRect(rect, outer, outer, line);

            final float left = SIZE + 11, space = width - left;
            if (name == null || nameWidth != space) {
                nameWidth = space;
                final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
                final CharSequence value = user == null ? "" : UserObject.getUserName(user);
                // a word is not broken in two: the letters get smaller, and then the end is cut
                text.setShader(null);
                text.setTextSize(15);
                float word = 0;
                for (String part : value.toString().split("\\s+")) {
                    word = Math.max(word, text.measureText(part));
                }
                if (word > space) {
                    text.setTextSize(Math.max(11.5f, 15 * space / word - .1f));
                }
                name = StaticLayout.Builder.obtain(value, 0, value.length(), text, Math.max(1, (int) space))
                    .setMaxLines(word > space * 1.3f ? 1 : 2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
            }
            final int from, to;
            if (isSample()) {
                from = AsteraUserStyle.readable(a, colors.dark);
                to = AsteraUserStyle.readable(b, colors.dark);
            } else if (nameColor != 0) {
                from = AsteraUserStyle.readable(nameColor, colors.dark);
                to = ColorUtils.blendARGB(from, colors.dark ? 0xFFFFFFFF : 0xFF000000, .3f);
            } else {
                from = to = colors.ink;
            }
            if (from == to) {
                text.setShader(null);
                text.setColor(from);
            } else {
                if (flow == null || flowFirst != from || flowSecond != to) {
                    flowFirst = from;
                    flowSecond = to;
                    flow = new LinearGradient(0, 0, 120, 0, new int[] { from, to, from }, null, Shader.TileMode.REPEAT);
                }
                matrix.setTranslate(120 * turn, 0);
                flow.setLocalMatrix(matrix);
                text.setColor(0xFFFFFFFF);
                text.setShader(flow);
            }
            canvas.save();
            canvas.translate(left, (SIZE - name.getHeight()) / 2f);
            name.draw(canvas);
            canvas.restore();
        }
    }

    // the fonts and the shape of the avatars

    static final class Look extends HomeScene {

        // three of the fonts that the settings offer, all with Cyrillic
        private static final String[] FONTS = { "LiberationSerif.ttf", "DejaVuMono.ttf", "FreeSans.ttf" };
        private static final float[] CORNERS = { -1, .34f, .18f, .5f };

        private final String sample;
        private final Typeface[] faces = new Typeface[FONTS.length + 1];
        private int step, before;

        Look(Context context, String sample) {
            super(context, 118, 62, 900, false);
            this.sample = sample;
            faces[0] = AndroidUtilities.bold();
            final android.content.res.AssetManager assets = context.getAssets();
            Utilities.globalQueue.postRunnable(() -> {
                for (int i = 0; i < FONTS.length; i++) {
                    try {
                        final Typeface face = Typeface.createFromAsset(assets, "astera_fonts/" + FONTS[i]);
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
        boolean play() {
            if (!super.play()) {
                return false;
            }
            before = step;
            step = (step + 1) % faces.length;
            return true;
        }

        private float cornerOf(int index) {
            // the first is what is set now
            return CORNERS[index] < 0 ? Math.min(24f, ExteraConfig.getAvatarCorners(48f, true)) : 48 * CORNERS[index];
        }

        private void letters(Canvas canvas, int index, float shift, float alpha) {
            if (alpha <= 0) {
                return;
            }
            text.setTypeface(faces[index] != null ? faces[index] : faces[0]);
            text.setTextSize(46);
            text.setColor(0xFFFFFFFF);
            text.setAlpha(Math.round(255 * clamp(alpha)));
            text.setShader(pair(colors.readable(colors.a, .12f), colors.readable(colors.b, .12f), 0, 10, 80, 52));
            canvas.drawText(sample, 0, 47 + 62 * shift, text);
            text.setShader(null);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float move = time < 0 ? 1f : SPRING_SOFT.getInterpolation(part(time, 0, 600));
            final float fade = time < 0 ? 1f : part(time, 0, 350);
            canvas.save();
            canvas.clipRect(-4, 0, 84, 62);
            if (time >= 0) {
                letters(canvas, before, -.6f * move, 1f - fade);
            }
            letters(canvas, step, .6f * (1f - move), fade);
            canvas.restore();

            final float corner = Math.min(24f, Math.max(0, time < 0 ? cornerOf(step) : mix(cornerOf(before), cornerOf(step), move)));
            final float left = width - 48, top = 7;
            rect.set(left, top, left + 48, top + 48);
            canvas.save();
            if (time >= 0) {
                canvas.rotate(90 * move, left + 24, top + 24);
            }
            canvas.drawRoundRect(rect, corner, corner, fill(colors.a, colors.b, left, top, left + 48, top + 48));
            canvas.restore();
            HomeIcon.USER.draw(canvas, left + 24, top + 24, 24, line(colors.onTint, 1));
        }
    }

    // the mode of a ghost

    /** A ghost, and what is not seen by the others: a badge goes when its own setting is on, the ghost fades with all of them. */
    static final class Ghost extends HomeScene {

        private static final HomeIcon[] BADGES = { HomeIcon.ONLINE, HomeIcon.READ, HomeIcon.EYE };
        private static final int[] COLORS = { 0xFF16B34A, 0xFF1E9BFF, 0xFFFF8A00 };
        private static final float[][] PLACES = { { 156, 4 }, { 198, 29 }, { 160, 54 } };

        private final Path body = new Path();
        private final DashPathEffect dash = new DashPathEffect(new float[] { 4, 5 }, 0);
        private final float[] hidden = new float[3];
        private final float[] from = new float[3], to = new float[3];
        private float gone, goneFrom, goneTo;
        private ValueAnimator animator;
        private LinearGradient shine;

        Ghost(Context context) {
            super(context, 198, 128, 0, true);
        }

        @Override
        protected void onColors() {
            shine = null;
        }

        void setState(boolean online, boolean read, boolean stories, boolean all, boolean animated) {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            System.arraycopy(hidden, 0, from, 0, 3);
            to[0] = online ? 1 : 0;
            to[1] = read ? 1 : 0;
            to[2] = stories ? 1 : 0;
            goneFrom = gone;
            goneTo = all ? 1 : 0;
            if (!animated || !HomeMotion.isAllowed()) {
                System.arraycopy(to, 0, hidden, 0, 3);
                gone = goneTo;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(0f, 620f);
            animator.setDuration(620);
            animator.setInterpolator(null);
            animator.addUpdateListener(a -> {
                final float ms = (float) a.getAnimatedValue();
                for (int i = 0; i < 3; i++) {
                    hidden[i] = mix(from[i], to[i], EASE.getInterpolation(part(ms, i * 60, i * 60 + 450)));
                }
                gone = mix(goneFrom, goneTo, EASE.getInterpolation(part(ms, 0, 600)));
                invalidate();
            });
            animator.start();
        }

        /** The hem goes in waves: the same points, up and down in turn. */
        static void shape(Path body, float wave) {
            final float up = mix(104, 120, wave), down = mix(120, 104, wave);
            body.rewind();
            body.moveTo(20, 60);
            body.cubicTo(20, 32, 38, 14, 60, 14);
            body.cubicTo(82, 14, 100, 32, 100, 60);
            body.lineTo(100, 112);
            body.cubicTo(94, down, 86, down, 80, 112);
            body.cubicTo(74, up, 66, up, 60, 112);
            body.cubicTo(54, down, 46, down, 40, 112);
            body.cubicTo(34, up, 26, up, 20, 112);
            body.close();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            // in the mirror for a language that goes from right to left
            final boolean mirror = LocaleController.isRTL;
            for (int i = 0; i < BADGES.length; i++) {
                final float visible = 1f - hidden[i];
                if (visible <= 0) {
                    continue;
                }
                final float size = 38 * (.2f + .8f * visible);
                final float right = PLACES[i][0] - 38 / 2f - 40 * hidden[i];
                final float x = mirror ? right : width - right, y = PLACES[i][1] + 19;
                bright(COLORS[i], x - size / 2, y - size / 2, x + size / 2, y + size / 2).setAlpha(Math.round(255 * visible));
                canvas.drawCircle(x, y, size / 2f, fill);
                line(alpha(0xFFFFFFFF, visible), 1);
                BADGES[i].draw(canvas, x, y, size * 20 / 38f, line);
                if (i == 0) {
                    canvas.drawCircle(x + size * .16f, y + size * .15f, size * .065f, fill(alpha(0xFFFFFFFF, visible)));
                }
            }

            final float sway = now == 0 ? 0 : (float) (1 - Math.cos(now % 4600 / 4600.0 * Math.PI * 2)) / 2f;
            final float wave = now == 0 ? 0 : (float) (1 - Math.cos(now % 4800 / 4800.0 * Math.PI * 2)) / 2f;
            canvas.save();
            canvas.translate(mirror ? -2 : width - 118, 1 - 7 * sway);
            canvas.rotate(2 * sway, 59, 64);
            shape(body, wave);
            final float solid = 1f - gone;
            if (shine == null) {
                shine = new LinearGradient(20, 14, 100, 120, new int[] { 0xF2FFFFFF, colors.b & 0xFFFFFF | 0x8C000000, colors.a & 0xFFFFFF | 0x73000000 }, new float[] { 0, .55f, 1 }, Shader.TileMode.CLAMP);
            }
            fill(0xFFFFFFFF);
            fill.setAlpha(Math.round(255 * mix(1f, .3f, gone)));
            fill.setShader(shine);
            canvas.drawPath(body, fill);
            fill.setShader(null);
            if (solid > 0) {
                canvas.drawPath(body, line(alpha(colors.readable(colors.a, .45f), solid), 1.6f));
            }
            if (gone > 0) {
                line(alpha(colors.ink, .45f * gone), 1.5f);
                line.setPathEffect(dash);
                line.setStrokeCap(Paint.Cap.BUTT);
                canvas.drawPath(body, line);
                line.setPathEffect(null);
                line.setStrokeCap(Paint.Cap.ROUND);
            }
            float open = mix(1f, .15f, gone);
            if (now != 0) {
                open *= 1f - .9f * frames(now % 5200 / 5200f, EASE, .94f, 0, .97f, 1, 1, 0);
            }
            fill(colors.glass || colors.dark ? colors.ink : 0xFF111111);
            final float half = Math.max(.9f, 7.5f * open);
            rect.set(42, 57 - half, 52, 57 + half);
            canvas.drawOval(rect, fill);
            rect.offset(26, 0);
            canvas.drawOval(rect, fill);
            canvas.restore();
        }
    }

    // messages and reactions

    static final class Chat extends HomeScene {

        private final String in, out;
        private final Path bubble = new Path();
        private final float[] radii = new float[8];

        Chat(Context context, String in, String out) {
            super(context, 130, 150, 2300, false);
            this.in = in;
            this.out = out;
            text.setTypeface(AndroidUtilities.regular());
            text.setTextSize(14);
        }

        private void bubble(Canvas canvas, float left, float top, float width, float height, boolean mine) {
            java.util.Arrays.fill(radii, 17);
            if (mine) {
                radii[4] = radii[5] = 5;
            } else {
                radii[6] = radii[7] = 5;
            }
            rect.set(left, top, left + width, top + height);
            bubble.rewind();
            bubble.addRoundRect(rect, radii, Path.Direction.CW);
            canvas.drawPath(bubble, mine ? fill(colors.a, colors.b, left, top, left + width, top + height) : fill(alpha(colors.a, .16f)));
            if (!mine) {
                rect.inset(.6f, .6f);
                bubble.rewind();
                bubble.addRoundRect(rect, radii, Path.Direction.CW);
                canvas.drawPath(bubble, line(alpha(colors.a, .6f), 1.2f));
            }
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final CharSequence first = TextUtils.ellipsize(in, text, width - 24, TextUtils.TruncateAt.END);
            final CharSequence second = TextUtils.ellipsize(out, text, width - 24, TextUtils.TruncateAt.END);
            bubble(canvas, 0, 0, text.measureText(first, 0, first.length()) + 24, 34, false);
            text.setColor(colors.ink);
            canvas.drawText(first, 0, first.length(), 12, 22, text);

            final float size = text.measureText(second, 0, second.length()) + 24, left = width - size;
            canvas.save();
            float visible = 1f;
            if (time >= 0) {
                final float scale = mix(.3f, 1f, SPRING.getInterpolation(part(time, 0, 550)));
                visible = part(time, 0, 180);
                canvas.scale(scale, scale, width, 82);
            }
            bubble(canvas, left, 48, size, 34, true);
            text.setColor(alpha(colors.onTint, visible));
            canvas.drawText(second, 0, second.length(), left + 12, 70, text);
            canvas.restore();

            final float heart = time < 0 ? 1f : time < 650 ? 0f : SPRING.getInterpolation(part(time, 650, 1250));
            if (heart > 0) {
                canvas.save();
                canvas.translate(left + 23.5f, 87.5f);
                canvas.scale(heart, heart);
                canvas.rotate(-40 * (1f - Math.min(1f, heart)));
                canvas.drawCircle(0, 0, 15.5f, fill(colors.glass ? colors.on : colors.plain));
                canvas.drawCircle(0, 0, 13.5f, fill(0xFFFF3B5C));
                HomeIcon.HEART.draw(canvas, 0, .5f, 15, fill(0xFFFFFFFF));
                canvas.restore();
            }

            bubble(canvas, 0, 116, 54, 34, false);
            for (int i = 0; i < 3; i++) {
                // three times up and down, one after another
                final float phase = time < 0 ? 0 : clamp((time - i * 140) / 2100f) * 3f;
                final float up = time < 0 ? 0 : (float) (1 - Math.cos(phase * Math.PI * 2)) / 2f;
                canvas.drawCircle(16 + i * 11, 133 - 5 * up, 3, fill(alpha(colors.a, mix(.6f, 1f, up))));
            }
        }
    }

    // notifications, translation and data

    static final class General extends HomeScene {

        General(Context context) {
            super(context, 126, 36, 2000, false);
        }

        private static final int[] COLORS = { 0xFFFF3B30, 0xFF1677FF, 0xFFFF8A00 };

        private void cell(Canvas canvas, float left, int color) {
            rect.set(left, 0, left + 36, 36);
            canvas.drawRoundRect(rect, 12, 12, bright(color, left, 0, left + 36, 36));
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            for (int i = 0; i < 3; i++) {
                cell(canvas, i * 45, COLORS[i]);
            }
            line(0xFFFFFFFF, 1);
            canvas.save();
            if (time >= 0) {
                canvas.rotate(frames(part(time, 0, 900), EASE, 0, 0, .2f, 18, .4f, -15, .6f, 10, .8f, -6, 1, 0), 18, 10);
            }
            HomeIcon.BELL.draw(canvas, 18, 18, 20, line);
            canvas.restore();

            canvas.save();
            if (time >= 0) {
                // a turn around the vertical axis
                final float turn = (float) Math.cos(EASE.getInterpolation(part(time, 550, 1250)) * Math.PI * 2);
                canvas.scale(Math.abs(turn) < .04f ? .04f : turn, 1, 63, 18);
            }
            HomeIcon.TRANSLATE.draw(canvas, 63, 18, 20, line);
            canvas.restore();

            final HomeIcon[] parts = { HomeIcon.DATA_BOTTOM, HomeIcon.DATA_MIDDLE, HomeIcon.DATA_TOP };
            for (int i = 0; i < 3; i++) {
                final float in = time < 0 || time < 950 ? 1f : OUT.getInterpolation(part(time, 950 + i * 150, 1450 + i * 150));
                parts[i].draw(canvas, 108, 18 - 5 * (1f - in), 20, line(alpha(0xFFFFFFFF, in), 1));
            }
        }
    }

    // the way through a proxy

    static final class Proxy extends HomeScene {

        Proxy(Context context) {
            super(context, 118, 36, 1800, false);
        }

        private void wire(Canvas canvas, float from, float to, float time, float delay) {
            fill(colors.a);
            for (float x = from; x + 3 <= to + .5f; x += 6) {
                canvas.drawRect(x, 17, x + 3, 19, fill);
            }
            if (time >= delay && time < delay + 1500) {
                final float t = (time - delay) % 500 / 500f;
                canvas.drawCircle(mix(from, to, t), 18, 5.5f, fill(alpha(colors.b, .35f)));
                canvas.drawCircle(mix(from, to, t), 18, 3, fill(colors.b));
            }
        }

        private void end(Canvas canvas, float x, HomeIcon icon, int color) {
            canvas.drawCircle(x, 18, 16.5f, bright(color, x - 16, 2, x + 16, 34));
            icon.draw(canvas, x, 18, 20, line(0xFFFFFFFF, 1));
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float middle = width / 2f;
            wire(canvas, 36, middle - 19.5f, time, 0);
            wire(canvas, middle + 19.5f, width - 36, time, 250);
            end(canvas, 16.5f, HomeIcon.PHONE, 0xFF0AA5E0);
            end(canvas, width - 16.5f, HomeIcon.PLANE, 0xFF1E9BFF);
            rect.set(middle - 16.5f, 1.5f, middle + 16.5f, 34.5f);
            canvas.drawRoundRect(rect, 12, 12, bright(0xFF12A84E, rect.left, rect.top, rect.right, rect.bottom));
            final float beat = time < 0 || time >= 1500 ? 0 : (float) (1 - Math.cos(time % 500 / 500.0 * Math.PI * 2)) / 2f;
            HomeIcon.SHIELD.draw(canvas, middle, 18, 20 * (1 + .18f * beat), line(0xFFFFFFFF, 1));
        }
    }

    // the archive of deleted messages

    /** A deleted message turns to dust, and the archive has it back. */
    static final class Deleted extends HomeScene {

        private static final int GRAINS = 22;
        private static final float LENGTH = 2900;

        private final String label;
        private final float[] y = new float[GRAINS], flyX = new float[GRAINS], flyY = new float[GRAINS];
        private final Paint mask = new Paint();
        private final Matrix matrix = new Matrix();
        private LinearGradient wipe;

        Deleted(Context context, String label) {
            super(context, 122, 70, 3400, false);
            this.label = label;
            text.setTypeface(AndroidUtilities.regular());
            text.setTextSize(14);
            mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            final Random random = new Random(7);
            for (int i = 0; i < GRAINS; i++) {
                y[i] = 8 + random.nextFloat() * 30;
                flyX[i] = 10 + random.nextFloat() * 44;
                flyY[i] = -8 - random.nextFloat() * 34;
            }
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float size = messageWidth(text, label);
            if (time < 0) {
                message(this, canvas, label, size, 1f);
                return;
            }
            // 1: all of it is seen, 0: nothing; it goes from the left and comes back from the right
            final float seen = frames(time / LENGTH, EASE, 0, 1, .32f, 0, .56f, 0, .9f, 1);
            if (seen > 0) {
                final int saved = canvas.saveLayer(-1, 3, size + 1, 43, null);
                message(this, canvas, label, size, 1f);
                if (wipe == null) {
                    wipe = new LinearGradient(0, 0, 1, 0, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
                }
                matrix.setScale(size * .5f, 1);
                matrix.postTranslate(size * (1f - 1.5f * seen), 0);
                wipe.setLocalMatrix(matrix);
                mask.setShader(wipe);
                canvas.drawRect(-1, 3, size + 1, 43, mask);
                canvas.restoreToCount(saved);
            }
            for (int i = 0; i < GRAINS; i++) {
                final float t = (time - i * 22) / LENGTH;
                if (t <= 0 || t >= .78f) {
                    continue;
                }
                final float shown = frames(t, OUT, 0, 0, .08f, .85f, .34f, 0, .52f, 0, .66f, .7f, .78f, 0);
                if (shown <= 0) {
                    continue;
                }
                final float away = frames(t, OUT, 0, 0, .34f, 1, .52f, 1, .78f, 0);
                canvas.drawCircle(8 + i * (size - 14) / GRAINS + flyX[i] * away, 2 + y[i] + flyY[i] * away, 2 * mix(1f, .3f, away), fill(alpha(i % 3 == 0 ? colors.a : i % 3 == 1 ? colors.b : colors.ink, shown)));
            }
        }
    }

    /** How such a message looks in the chat. */
    static final class DeletedLook extends HomeScene {

        private final String label;

        DeletedLook(Context context, String label) {
            super(context, 122, 70, 2600, false);
            this.label = label;
            text.setTypeface(AndroidUtilities.regular());
            text.setTextSize(14);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float t = time < 0 ? 0 : time / 2600;
            message(this, canvas, label, messageWidth(text, label), frames(t, EASE, 0, .72f, .3f, .16f, .65f, 1, 1, .72f));
            rect.set(2, 55, width - 2, 60);
            canvas.drawRoundRect(rect, 2.5f, 2.5f, fill(colors.a, colors.b, 2, 55, width - 2, 56));
            final float knob = 12 + (width - 24) * frames(t, EASE, 0, .72f, .3f, .12f, .65f, 1, 1, .72f);
            canvas.drawCircle(knob, 58.5f, 11, fill(0x26000000));
            canvas.drawCircle(knob, 57.5f, 10, fill(0xFFFFFFFF));
            canvas.drawCircle(knob, 57.5f, 3.6f, fill(colors.a));
        }
    }

    private static float messageWidth(Paint text, String label) {
        return text.measureText(label) + 28 + 22;
    }

    private static void message(HomeScene scene, Canvas canvas, String label, float width, float alpha) {
        scene.rect.set(0, 4, width, 42);
        canvas.drawRoundRect(scene.rect, 17, 17, scene.fill(HomeScene.alpha(scene.colors.a, .18f * alpha)));
        scene.rect.inset(.6f, .6f);
        canvas.drawRoundRect(scene.rect, 16.5f, 16.5f, scene.line(HomeScene.alpha(scene.colors.a, .62f * alpha), 1.2f));
        final int ink = HomeScene.alpha(scene.colors.ink, alpha);
        scene.text.setColor(ink);
        canvas.drawText(label, 14, 28, scene.text);
        HomeIcon.BIN.draw(canvas, width - 21, 23, 15, scene.line(ink, 1));
    }

    // the plugins

    static final class Plugins extends HomeScene {

        private static final int[][] SIDES = { { 0, 1, -1, 0 }, { 0, 0, 1, -1 }, { 1, -1, 0, 0 }, { -1, 0, 0, 1 } };
        private static final int[] COLORS = { 0xFF1F6BFF, 0xFFFF2D78, 0xFF16B34A, 0xFFFFB300 };
        private final Path[] pieces = new Path[4];

        Plugins(Context context) {
            super(context, 92, 92, 1600, false);
            for (int i = 0; i < 4; i++) {
                pieces[i] = piece(4 + i % 2 * 42, 4 + i / 2 * 42, SIDES[i]);
            }
        }

        /** Every side has a knob (1), a hole for the knob of the next piece (-1), or is flat (0). */
        private static Path piece(float left, float top, int[] sides) {
            final Path path = new Path();
            path.moveTo(left, top);
            for (int side = 0; side < 4; side++) {
                final float[] p = new float[2];
                if (sides[side] != 0) {
                    point(p, left, top, side, sides[side], .37f, 0);
                    path.lineTo(p[0], p[1]);
                    final float[] a = new float[2], b = new float[2];
                    point(a, left, top, side, sides[side], .2f, .32f);
                    point(b, left, top, side, sides[side], .8f, .32f);
                    point(p, left, top, side, sides[side], .63f, 0);
                    path.cubicTo(a[0], a[1], b[0], b[1], p[0], p[1]);
                }
                point(p, left, top, side, 1, 1, 0);
                path.lineTo(p[0], p[1]);
            }
            path.close();
            return path;
        }

        private static void point(float[] out, float left, float top, int side, int sign, float along, float away) {
            final float v = away * sign;
            final float x = side == 0 ? along : side == 1 ? 1 + v : side == 2 ? 1 - along : -v;
            final float y = side == 0 ? -v : side == 1 ? along : side == 2 ? 1 + v : 1 - along;
            out[0] = left + x * 42;
            out[1] = top + y * 42;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float t = time < 0 ? 0 : clamp(time / 1500);
            final float push = -2.5f * frames(t, OUT, 0, 0, .66f, 0, .76f, 1, 1, 0);
            canvas.save();
            canvas.translate(push, push);
            for (int i = 0; i < 3; i++) {
                canvas.drawPath(pieces[i], bright(COLORS[i], i % 2 * 42, i / 2 * 42, 46 + i % 2 * 42, 46 + i / 2 * 42));
                canvas.drawPath(pieces[i], line(0x8CFFFFFF, 1.5f));
            }
            canvas.restore();
            final float away = t < .38f ? EASE.getInterpolation(part(t, 0, .3f)) : 1f - SPRING_SOFT.getInterpolation(part(t, .38f, .8f));
            canvas.save();
            canvas.translate(22 * away, 14 * away);
            canvas.rotate(24 * away, 67, 67);
            canvas.drawPath(pieces[3], bright(COLORS[3], 46, 46, 88, 88));
            canvas.drawPath(pieces[3], line(0x8CFFFFFF, 1.5f));
            canvas.restore();
        }
    }

    // the links at the bottom

    /** The branches of a repository grow, and a knot comes at each step. */
    static final class Tree extends HomeScene {

        private static final float[][] KNOTS = { { 8, 42, 0 }, { 42, 42, 300 }, { 66, 12, 750 }, { 100, 42, 1300 } };
        private final Path branch = new Path(), part = new Path();
        private final android.graphics.PathMeasure trunkMeasure, branchMeasure;

        Tree(Context context) {
            super(context, 110, 52, 2600, false);
            final Path trunk = new Path();
            trunk.moveTo(8, 42);
            trunk.lineTo(102, 42);
            trunkMeasure = new android.graphics.PathMeasure(trunk, false);
            branch.moveTo(42, 42);
            branch.cubicTo(54, 42, 50, 12, 66, 12);
            branch.lineTo(78, 12);
            branch.cubicTo(92, 12, 88, 42, 100, 42);
            branchMeasure = new android.graphics.PathMeasure(branch, false);
        }

        private void grow(Canvas canvas, android.graphics.PathMeasure measure, int color, float to) {
            if (to <= 0) {
                return;
            }
            part.rewind();
            measure.getSegment(0, measure.getLength() * to, part, true);
            canvas.drawPath(part, line(color, 3.4f));
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            grow(canvas, branchMeasure, colors.b, time < 0 ? 1f : EASE.getInterpolation(part(time, 450, 1800)));
            grow(canvas, trunkMeasure, colors.a, time < 0 ? 1f : EASE.getInterpolation(part(time, 100, 1500)));
            for (int i = 0; i < KNOTS.length; i++) {
                final float in = time < 0 ? 1f : Math.max(0, SPRING.getInterpolation(part(time, KNOTS[i][2], KNOTS[i][2] + 620)));
                canvas.drawCircle(KNOTS[i][0], KNOTS[i][1], 7 * in, fill(0xFFFFFFFF));
                canvas.drawCircle(KNOTS[i][0], KNOTS[i][1], 5 * in, fill(i == 2 ? colors.b : colors.a));
            }
        }
    }

    /** Messages come one after another. */
    static final class Talk extends HomeScene {

        private static final float[][] PLACES = { { 0, 0, 66 }, { 48, 27, 64 }, { 76, 0, 36 } };
        private final Path bubble = new Path();
        private final float[] radii = new float[8];

        Talk(Context context) {
            super(context, 114, 52, 2400, false);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            for (int i = 0; i < 3; i++) {
                final float in = time < 0 ? 1f : Math.max(0, SPRING.getInterpolation(part(time, i * 480, i * 480 + 600)));
                if (in <= 0) {
                    continue;
                }
                final float left = PLACES[i][0], top = PLACES[i][1], right = left + PLACES[i][2], bottom = top + 23;
                java.util.Arrays.fill(radii, 11.5f);
                radii[i == 1 ? 4 : 6] = radii[i == 1 ? 5 : 7] = 4;
                rect.set(left, top, right, bottom);
                bubble.rewind();
                bubble.addRoundRect(rect, radii, Path.Direction.CW);
                canvas.save();
                canvas.scale(in, in, i == 1 ? right : left, bottom);
                canvas.drawPath(bubble, i == 0 ? fill(colors.a, colors.b, left, top, right, bottom) : bright(i == 1 ? 0xFFFF8A00 : 0xFF16B34A, left, top, right, bottom));
                final int dots = i == 2 ? 1 : 2;
                for (int k = 0; k < dots; k++) {
                    rect.set(left + 11 + k * 22, top + 9.5f, k == dots - 1 ? right - 11 : left + 28 + k * 22, top + 13.5f);
                    canvas.drawRoundRect(rect, 2, 2, fill(0xD9FFFFFF));
                }
                canvas.restore();
            }
        }
    }
}
