package com.asteragram.messenger.utils.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import org.telegram.ui.ActionBar.Theme;

/** What opens beside a chat of the list while it is swiped, in the AsteraGram themes: a piece of clear glass. */
public final class AsteraSwipePlate {

    private static final RectF rect = new RectF();
    private static final Path clip = new Path();
    private static final Paint wave = new Paint(Paint.ANTI_ALIAS_FLAG);

    private AsteraSwipePlate() {
    }

    public static boolean isActive() {
        return AsteraScreen.isActive();
    }

    /** The icon and its caption: black in the white theme, white in the black one. */
    public static int ink() {
        return Theme.isAsteraWhiteTheme() ? 0xff111114 : 0xffffffff;
    }

    /** What is cut out of the icons of the archive: the arrow on the box. */
    public static int cut() {
        return Theme.isAsteraWhiteTheme() ? 0xffe6e6e6 : 0xff262626;
    }

    /**
     * Draws the glass between the chat and the side of the list and leaves the canvas clipped to it,
     * so that the icon never shows under the chat, which is clear too.
     *
     * @param left     where the swiped chat ends
     * @param color    the color of the action: only a colored one, such as deleting, tints the glass
     * @param reveal   how far the action has been triggered, from 0 to 1
     */
    public static void draw(Canvas canvas, float left, float width, float height, int color, float reveal, float cx, float cy) {
        rect.set(left + dp(4), dp(4), width - dp(6), height - dp(4));
        if (rect.width() <= 0 || rect.height() <= 0) {
            canvas.clipRect(0, 0, 0, 0);
            return;
        }
        final float radius = Math.min(dp(18), Math.min(rect.width(), rect.height()) / 2f);
        final boolean colored = color == Theme.getColor(Theme.key_dialogSwipeRemove);
        final int glass = colored ? (color & 0x00ffffff) | 0x99000000 : Theme.isAsteraWhiteTheme() ? 0x80ffffff : 0x80262626;
        AsteraGlassShape.draw(canvas, rect, radius, glass);
        clip.rewind();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        if (reveal > 0) {
            wave.setColor(Theme.multAlpha(ink(), 0.14f));
            canvas.drawCircle(cx, cy, (float) Math.hypot(Math.max(cx, width - cx), Math.max(cy, height - cy)) * Math.min(1f, reveal), wave);
        }
    }
}
