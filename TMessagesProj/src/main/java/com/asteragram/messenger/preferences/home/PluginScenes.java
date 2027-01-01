package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING_SOFT;
import static com.asteragram.messenger.preferences.home.HomeMotion.clamp;
import static com.asteragram.messenger.preferences.home.HomeMotion.part;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.view.View;

/** The drawings on the pages of the plugins. */
@SuppressLint("ViewConstructor")
public final class PluginScenes {

    private PluginScenes() {
    }

    /** One of the bright colors, always the same for a name. */
    public static int colorOf(String name) {
        return PageTint.RAINBOW[(name == null ? 0 : name.hashCode() & 0x7FFFFFFF) % PageTint.RAINBOW.length];
    }

    /** Four pieces are together while the plugins are on. */
    public static final class Puzzle extends PageScene {

        private static final float[][] APART = { { -34, -10, -22 }, { 40, -16, 18 }, { -44, 18, 26 }, { 38, 20, -30 } };
        private static final float SCALE = 1.76f;

        private final Path[] pieces = new Path[4];
        private final Smooth[] moves = new Smooth[4];
        private final Smooth burst = new Smooth(1, 1500, t -> t);

        public Puzzle(Context context) {
            super(context, 340, 206);
            for (int i = 0; i < 4; i++) {
                pieces[i] = HomeScenes.Plugins.piece(4 + i % 2 * 42, 4 + i / 2 * 42, HomeScenes.Plugins.SIDES[i]);
                moves[i] = new Smooth(1, 820 + i * 60, SPRING_SOFT);
            }
        }

        public void setTogether(boolean value, boolean animated) {
            if (animated && value && moves[0].target() == 0) {
                burst.jump(0);
                burst.set(1);
            }
            for (Smooth move : moves) {
                if (animated) {
                    move.set(value ? 1 : 0);
                } else {
                    move.jump(value ? 1 : 0);
                }
            }
            invalidate();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            canvas.save();
            canvas.translate(width / 2f - 46 * SCALE, 103 - 46 * SCALE);
            canvas.scale(SCALE, SCALE);
            for (int i = 0; i < 4; i++) {
                final float away = 1 - moves[i].get(), cx = 25 + i % 2 * 42, cy = 25 + i / 2 * 42;
                canvas.save();
                canvas.translate(APART[i][0] * away, APART[i][1] * away - 3 * wave(now, 5000, i * .24f));
                canvas.rotate(APART[i][2] * away, cx, cy);
                final float seen = 1 - .4f * clamp(away);
                bright(HomeScenes.Plugins.COLORS[i], i % 2 * 42, i / 2 * 42, 46 + i % 2 * 42, 46 + i / 2 * 42).setAlpha(Math.round(255 * seen));
                canvas.drawPath(pieces[i], fill);
                canvas.drawPath(pieces[i], line(alpha(0x99FFFFFF, seen), 1.1f));
                canvas.restore();
            }
            canvas.restore();
            final float t = part(burst.get(), .38f, 1);
            if (t > 0 && t < 1) {
                for (int i = 0; i < 18; i++) {
                    final double angle = i * Math.PI * 2 / 18 + i % 3 * .2;
                    final float far = (70 + i % 4 * 22) * (1 - (1 - t) * (1 - t) * (1 - t));
                    canvas.drawCircle(width / 2f + (float) Math.cos(angle) * far, 103 + (float) Math.sin(angle) * far + 26 * t * t, (4.5f - i % 3) * (1 - t),
                        fill(alpha(PageTint.RAINBOW[i % PageTint.RAINBOW.length], 1 - t * t)));
                }
            }
        }
    }

    /** A file comes, the light goes over it twice, and it leaves with a mark. */
    public static final class Scan extends PageScene {

        private final Smooth checks = new Smooth(1, 420, EASE);

        public Scan(Context context) {
            super(context, 300, 168);
        }

        public void setOn(boolean value) {
            checks.set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float p = cycle(now, 6000, .44f), on = checks.get(), far = width / 2f + 70;
            final float in = 1 - EASE.getInterpolation(part(p, 0, .16f)), out = EASE.getInterpolation(part(p, .76f, .94f));
            final float x = width / 2f - far * in + far * out;
            canvas.save();
            canvas.translate(x, 84);
            canvas.rotate(-12 * in + 10 * out);
            rect.set(-46, -58, 46, 58);
            canvas.drawRoundRect(rect, 18, 18, fill(colors.soft));
            rect.inset(.7f, .7f);
            canvas.drawRoundRect(rect, 17.3f, 17.3f, line(colors.line, 1.4f));
            final float[] wide = { 64, 45, 64, 36, 64 };
            for (int i = 0; i < 5; i++) {
                rect.set(-32, -38 + i * 15, -32 + wide[i], -32 + i * 15);
                canvas.drawRoundRect(rect, 3, 3, fill(i % 2 == 0 ? alpha(colors.a, .6f) : colors.line));
            }
            final float mark = p < .64f ? 0 : SPRING_SOFT.getInterpolation(part(p, .64f, .71f));
            if (mark > 0 && on > 0) {
                canvas.save();
                canvas.translate(41, 40);
                canvas.scale(mark, mark);
                canvas.drawCircle(0, 0, 19, fill(colors.a, colors.b, -19, -19, 19, 19));
                icon(canvas, PageIcon.CHECK, 0, 0, 22, colors.onTint, 2.2f);
                canvas.restore();
            }
            canvas.restore();
            final float seen = on * part(p, .18f, .22f) * (1 - part(p, .62f, .66f));
            if (seen > 0) {
                final float way = p < .36f ? part(p, .22f, .36f) : p < .5f ? 1 - part(p, .36f, .5f) : part(p, .5f, .62f);
                final float y = 15 + 138 * EASE.getInterpolation(way);
                for (int i = 3; i >= 0; i--) {
                    rect.set(width / 2f - 75 - i * 3, y - 1.5f - i * 4, width / 2f + 75 + i * 3, y + 1.5f + i * 4);
                    canvas.drawRoundRect(rect, 1.5f + i * 4, 1.5f + i * 4, fill(alpha(i == 0 ? colors.b : colors.a, seen * (i == 0 ? 1 : .22f / i))));
                }
            }
        }
    }

    /** The big icon of one plugin. */
    public static final class Badge extends PageScene {

        private final PageIcon icon;
        private final int color;

        public Badge(Context context, PageIcon icon, int color) {
            super(context, 200, 158);
            this.icon = icon;
            this.color = color;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float p = cycle(now, 3000, 0), y = 79 - 4 * wave(now, 4600, 0);
            canvas.drawOval(width / 2f - 44, 138, width / 2f + 44, 148, fill(alpha(color | 0xFF000000, .22f)));
            canvas.save();
            canvas.translate(width / 2f, y);
            bright(color, -52, -52, 52, 52);
            rect.set(-52, -52, 52, 52);
            canvas.drawRoundRect(rect, 34, 34, fill);
            rect.inset(.7f, .7f);
            canvas.drawRoundRect(rect, 33.3f, 33.3f, line(0x66FFFFFF, 1.4f));
            canvas.rotate(turn(p));
            canvas.scale(1 + Math.abs(turn(p)) / 120f, 1 + Math.abs(turn(p)) / 120f);
            icon(canvas, icon, 0, 0, 56, 0xFFFFFFFF, 1.8f);
            canvas.restore();
        }
    }

    private static float turn(float p) {
        return p < .6f ? 0 : 12 * (float) -Math.sin((p - .6f) / .4f * Math.PI * 2);
    }

    /** A big icon on a tile. */
    public static final class Big extends PageScene {

        private final PageIcon icon;

        public Big(Context context, PageIcon icon) {
            super(context, 90, 62);
            this.icon = icon;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float turn = turn(cycle(now, 4200, 0)) * .7f;
            canvas.save();
            canvas.translate(28, 32 - 2 * wave(now, 4200, 0));
            canvas.rotate(turn);
            icon(canvas, icon, 0, 0, 54, icon.color, 1.9f);
            canvas.restore();
        }
    }

    /** The icon of a plugin in the list. */
    public static final class Plate extends PageScene {

        private PageIcon icon = PageIcon.PUZZLE;
        private int color = PageTint.PLUGINS.a;
        private final Smooth on = new Smooth(1, 420, SPRING_SOFT);

        public Plate(Context context) {
            super(context, 46, 46);
        }

        public void set(PageIcon icon, int color) {
            this.icon = icon;
            this.color = color;
            invalidate();
        }

        public void setOn(boolean value, boolean animated) {
            if (animated) {
                on.set(value ? 1 : 0);
            } else {
                on.jump(value ? 1 : 0);
                invalidate();
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int size = org.telegram.messenger.AndroidUtilities.dp(46);
            super.onMeasure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float t = on.get(), seen = .45f + .55f * clamp(t), turn = t < .5f ? 0 : turn(cycle(now, 3000, 0));
            bright(color, 0, 0, 46, 46).setAlpha(Math.round(255 * seen));
            rect.set(0, 0, 46, 46);
            final float r = 23 - 8 * t;
            canvas.drawRoundRect(rect, r, r, fill);
            canvas.save();
            canvas.rotate(turn, 23, 23);
            icon(canvas, icon, 23, 23, 25, alpha(0xFFFFFFFF, seen), 1.9f);
            canvas.restore();
        }
    }
}
