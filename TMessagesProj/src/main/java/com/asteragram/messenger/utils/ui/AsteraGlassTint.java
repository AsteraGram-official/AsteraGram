/*

 AsteraGram: the tint of the glass panels, menus and buttons in the AsteraGram themes.

*/

package com.asteragram.messenger.utils.ui;

import android.graphics.Color;

import androidx.core.graphics.ColorUtils;

import org.telegram.ui.ActionBar.Theme;

/**
 * The stock tints are almost solid (76–85%, and 100% without the blur): over black it is a black plate. Here the glass is
 * clear, and the text on it is kept readable the other way: the shader holds back what is behind, a dark glass the bright
 * parts of it, a light glass the dark ones. The rest goes through as it is.
 */
public final class AsteraGlassTint {

    /** How much the shader holds back the brightest (the darkest) of what is behind. */
    private static final float HOLD = 1.1f;

    private AsteraGlassTint() {
    }

    /** Whether the glass of this color is ours to clear: a gray panel, not a colored button nor a barely tinted overlay. */
    public static boolean applies(int color) {
        return Theme.hasOwnServiceColors() && Color.alpha(color) >= 0x60
            && Math.max(Color.red(color), Math.max(Color.green(color), Color.blue(color)))
            - Math.min(Color.red(color), Math.min(Color.green(color), Color.blue(color))) <= 40;
    }

    public static boolean isDark(int color) {
        return ColorUtils.calculateLuminance(color | 0xff000000) < 0.4;
    }

    /** Whether the gap between two groups of a menu is a thin line on the glass: any gray gap, a solid or a clear one. */
    public static boolean isGapLine(int color) {
        return Theme.hasOwnServiceColors() && Color.alpha(color) != 0
            && Math.max(Color.red(color), Math.max(Color.green(color), Color.blue(color)))
            - Math.min(Color.red(color), Math.min(Color.green(color), Color.blue(color))) <= 40;
    }

    /** The color of that line. A solid gap is near to the color of its menu, a clear one is the opposite of it. */
    public static int gapLine(int color) {
        final boolean dark = Color.alpha(color) >= 0x80 ? isDark(color) : !isDark(color);
        return dark ? 0x2EFFFFFF : 0x29000000;
    }

    /** @param held the shader holds back the background, see {@link #hold}: the tint may be clearer */
    public static int tint(int color, boolean held) {
        final boolean dark = isDark(color);
        final float alpha = held ? (dark ? 0.32f : 0.36f) : (dark ? 0.62f : 0.68f);
        return ColorUtils.setAlphaComponent(color, Math.round(255 * alpha));
    }

    /** The glass of a menu: a blurred still picture is under it, nothing in it can be taken for the text of the menu. */
    public static int menuTint(int color) {
        return ColorUtils.setAlphaComponent(color, Math.round(255 * (isDark(color) ? 0.52f : 0.56f)));
    }

    /** Positive for a dark glass, negative for a light one. */
    public static float hold(int color) {
        return isDark(color) ? HOLD : -HOLD;
    }

    /** The edge: bright on the dark glass, black on the light one, where a bright one is lost. */
    public static int strokeTop(int color) {
        return isDark(color) ? 0x66FFFFFF : 0xB3000000;
    }

    public static int strokeBottom(int color) {
        return isDark(color) ? 0x2EFFFFFF : 0x80000000;
    }
}
