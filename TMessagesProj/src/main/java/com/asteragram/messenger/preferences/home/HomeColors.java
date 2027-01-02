package com.asteragram.messenger.preferences.home;

import android.graphics.LinearGradient;
import android.graphics.Shader;

import androidx.core.graphics.ColorUtils;

import com.asteragram.messenger.utils.ui.AsteraGlassTint;
import com.asteragram.messenger.utils.ui.AsteraScreen;

import org.telegram.ui.ActionBar.Theme;

/**
 * The colors of a settings' page: black on white glass, white on black glass, or those of any other theme. Nothing else has
 * a color but a switch that is on, what deletes, and what the user has painted.
 */
public final class HomeColors {

    /** A switch that is on is green on every page. */
    public static final int GREEN = 0xFF1DB954, GREEN_LIGHT = 0xFF35D76A;
    /** What deletes, or has failed. */
    public static final int RED = 0xFFFF3B30;

    public final boolean glass, dark;
    /** the text and the drawings; the second line; a filled shape and what lies on it */
    public final int ink, sub, solid, on;
    /** a barely seen fill, a line, the light on the glass; a card without the glass */
    public final int soft, line, light, plain;
    /** the two ends of a filled shape, what lies on it, and the handle of a slider */
    public final int a, b, onTint, dot;

    public HomeColors(Theme.ResourcesProvider resourcesProvider) {
        final int window = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        glass = AsteraScreen.isActive();
        dark = AsteraGlassTint.isDark(window);
        plain = window | 0xFF000000;
        if (glass) {
            ink = solid = dark ? 0xFFFFFFFF : 0xFF0C0C0D;
            on = dark ? 0xFF0C0C0D : 0xFFFFFFFF;
            sub = dark ? 0xFFC3C3C8 : 0xFF434347;
            soft = dark ? 0x1FFFFFFF : 0x1A000000;
            line = dark ? 0x57FFFFFF : 0x47000000;
            light = dark ? 0x38FFFFFF : 0xD9FFFFFF;
        } else {
            ink = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            sub = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
            solid = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider) | 0xFF000000;
            on = Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider);
            soft = ColorUtils.setAlphaComponent(solid, 0x24);
            line = ColorUtils.setAlphaComponent(solid, 0x73);
            light = 0;
        }
        a = solid;
        b = glass ? dark ? 0xFFC6C6CC : 0xFF45454A : ColorUtils.blendARGB(solid, plain, .22f);
        onTint = on;
        dot = glass ? 0xFF0C0C0D : solid;
    }

    /** A color that has to be read on this page: closer to that of the text. */
    public int readable(int color, float part) {
        return ColorUtils.blendARGB(color | 0xFF000000, ink, part);
    }

    /** A gray between the background and the text, 0..1. */
    public int shade(float part) {
        return ColorUtils.blendARGB(glass ? dark ? 0xFF000000 : 0xFFFFFFFF : plain, ink | 0xFF000000, part);
    }

    private static final float[] ON_DARK = { .42f, .31f, .5f, .25f }, ON_LIGHT = { .66f, .82f, .56f, .9f };

    /** The gray plates under a white icon: one differs from the next. */
    public int tone(int index) {
        return shade((dark ? ON_DARK : ON_LIGHT)[index & 3]);
    }

    /** A color with the light from above. */
    public static int lit(int color) {
        return ColorUtils.blendARGB(color | 0xFF000000, 0xFFFFFFFF, .24f);
    }

    /** From the first end of a filled shape to the second one, from the top left to the bottom right. */
    public Shader gradient(float left, float top, float right, float bottom) {
        return new LinearGradient(left, top, right, bottom, a, b, Shader.TileMode.CLAMP);
    }
}
