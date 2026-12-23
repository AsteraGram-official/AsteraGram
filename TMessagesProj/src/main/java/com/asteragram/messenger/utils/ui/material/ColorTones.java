/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.utils.ui.material;

import androidx.core.graphics.ColorUtils;

public final class ColorTones {

    private static final float LIGHT_SURFACE_MIN_TONE = 50f;

    private static final double[] lab = new double[3];

    private ColorTones() {
    }

    public static boolean isLightSurface(int color) {
        return getTone(color) > LIGHT_SURFACE_MIN_TONE;
    }

    public static float getTone(int color) {
        ColorUtils.colorToLAB(color, lab);
        return (float) lab[0];
    }

    public static int withTone(int color, float tone, double maxChroma) {
        // AsteraGram: Material 3 is monochrome (black & white) per the user's rule — on a light
        // surface everything is black-on-white, on a dark one grey-on-black, with no accent hue.
        if (com.asteragram.messenger.ExteraConfig.getAsteraDesignMode() == 1) {
            maxChroma = 0;
        }
        ColorUtils.colorToLAB(color, lab);
        final double chroma = Math.hypot(lab[1], lab[2]);
        if (chroma > maxChroma && chroma > 0) {
            final double scale = maxChroma / chroma;
            lab[1] *= scale;
            lab[2] *= scale;
        }
        return ColorUtils.LABToColor(tone, lab[1], lab[2]);
    }
}
