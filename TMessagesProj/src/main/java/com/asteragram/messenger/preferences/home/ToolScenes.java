package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING_SOFT;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

/** The examples on the page with the settings of Telegram's chats. */
@SuppressLint("ViewConstructor")
public final class ToolScenes {

    private ToolScenes() {
    }

    /** A chat of the list with one or two lines of its last message. */
    public static final class Lines extends PageScene {

        private final CharSequence name = getString(R.string.AsteraSceneMaria), first = getString(R.string.AsteraToolsLine1), second = getString(R.string.AsteraToolsLine2);
        private final Smooth more = new Smooth(0, 460, SPRING_SOFT);

        public Lines(Context context) {
            super(context, 260, 88);
        }

        public void setThree(boolean value) {
            more.set(value ? 1 : 0);
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float t = more.get(), seen = Math.max(0, Math.min(1, t)), half = 31 + 9 * t;
            rect.set(0, 44 - half, width, 44 + half);
            canvas.drawRoundRect(rect, 18, 18, fill(colors.soft));
            final boolean rtl = LocaleController.isRTL;
            final float y = 44 - 9 * t;
            avatar(canvas, name.subSequence(0, 1), 0, rtl ? width - 36 : 36, 44, 22);
            final float room = width - 82;
            words(15.5f, true, colors.ink);
            put(canvas, name, y - 10, room, width, rtl);
            words(13.5f, false, colors.sub);
            put(canvas, first, y + 11, room, width, rtl);
            if (seen > 0) {
                words(13.5f, false, alpha(colors.sub, seen));
                put(canvas, second, y + 11 + 18 * t, room, width, rtl);
            }
        }

        private void put(Canvas canvas, CharSequence value, float y, float room, float width, boolean rtl) {
            final float size = Math.min(room, text.measureText(value, 0, value.length()));
            line(canvas, value, rtl ? width - 70 - size : 70, y, room);
        }
    }

    /** A chat that goes aside and shows what the swipe does. */
    public static final class Swipe extends PageScene {

        private static final int[] COLORS = { 0xFF1677FF, 0xFF16A34A, 0xFFF57C00, 0xFF00998A, 0xFFFF3B30, 0xFF5F7385, 0xFF5F7385 };

        private final CharSequence name = getString(R.string.AsteraLookGroup), words = getString(R.string.AsteraLookGroupText);
        private final Smooth change = new Smooth(1, 420, SPRING_SOFT);
        private final Path clip = new Path();
        private CharSequence title = "", lastTitle = "";
        private PageIcon icon = PageIcon.ARCHIVE, lastIcon = PageIcon.ARCHIVE;
        private int color = COLORS[0], lastColor = COLORS[0];

        public Swipe(Context context) {
            super(context, 260, 66);
        }

        /** @param kind the place of the color and the icon, in the order of the chips */
        public void setAction(int kind, PageIcon icon, CharSequence title, boolean animated) {
            lastTitle = this.title;
            lastIcon = this.icon;
            lastColor = this.color;
            this.icon = icon;
            this.title = title;
            this.color = COLORS[kind];
            change.jump(animated ? 0 : 1);
            change.set(1);
            invalidate();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final boolean rtl = LocaleController.isRTL;
            final float t = change.get(), seen = Math.max(0, Math.min(1, t));
            // stands still, goes aside, waits and comes back
            final float p = cycle(now, 3600, .5f);
            final float aside = p < .18f ? 0 : p < .38f ? EASE.getInterpolation((p - .18f) / .2f) : p < .72f ? 1 : p < .9f ? 1 - EASE.getInterpolation((p - .72f) / .18f) : 0;
            words(14, true, 0xFFFFFFFF);
            final float open = Math.min(width * .62f, 52 + Math.max(text.measureText(title, 0, title.length()), 40));
            clip.rewind();
            rect.set(0, 0, width, heightDp);
            clip.addRoundRect(rect, 18, 18, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            final int main = ColorUtils.blendARGB(lastColor, color, seen);
            canvas.drawRect(rect, fill(main));
            canvas.drawRect(rect, fill(0x40FFFFFF, 0, rtl ? width : 0, 0, rtl ? 0 : width, 1));
            for (int i = 0; i < 2; i++) {
                final float alpha = i == 0 ? 1 - seen : seen;
                final CharSequence value = i == 0 ? lastTitle : title;
                if (alpha <= 0 || value.length() == 0) {
                    continue;
                }
                words(14, true, alpha(0xFFFFFFFF, alpha));
                final float size = Math.min(open - 46, text.measureText(value, 0, value.length()));
                final float rise = (i == 0 ? -10 * seen : 10 * (1 - t));
                final float x = rtl ? 20 : width - 20 - size;
                line(canvas, value, rtl ? x + 28 : x, 33 + rise, size + 1);
                icon(canvas, i == 0 ? lastIcon : icon, rtl ? 31 : x - 17, 33 + rise, 21 * (i == 1 ? .6f + .4f * t : 1), alpha(0xFFFFFFFF, alpha), 2);
            }
            canvas.translate((rtl ? 1 : -1) * open * aside, 0);
            canvas.drawRoundRect(rect, 18, 18, fill(colors.glass ? colors.dark ? 0xFF2B2B2D : 0xFFE3E3E3 : colors.plain));
            avatar(canvas, name.subSequence(0, 1), 1, rtl ? width - 36 : 36, 33, 22);
            words(15.5f, true, colors.ink);
            put(canvas, name, 23, width, rtl);
            words(13.5f, false, colors.sub);
            put(canvas, words, 44, width, rtl);
            canvas.restore();
        }

        private void put(Canvas canvas, CharSequence value, float y, float width, boolean rtl) {
            final float room = width - 82, size = Math.min(room, text.measureText(value, 0, value.length()));
            line(canvas, value, rtl ? width - 70 - size : 70, y, room);
        }
    }
}
