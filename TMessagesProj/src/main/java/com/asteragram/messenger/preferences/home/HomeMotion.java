package com.asteragram.messenger.preferences.home;

import android.animation.ValueAnimator;
import android.os.Build;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import org.telegram.messenger.LiteMode;
import org.telegram.messenger.SharedConfig;

/** When the page moves, and how: the curves of the drawings on the tiles. */
final class HomeMotion {

    static final Interpolator EASE = new PathInterpolator(.42f, 0f, .58f, 1f);
    static final Interpolator OUT = new PathInterpolator(0f, 0f, .58f, 1f);
    /** a little past the end and back */
    static final Interpolator SPRING = new PathInterpolator(.2f, 1.45f, .4f, 1f);
    static final Interpolator SPRING_SOFT = new PathInterpolator(.2f, 1.25f, .35f, 1f);

    private HomeMotion() {
    }

    /** No motion with the animations off, in Telegram or in the system, and while the battery is saved. */
    static boolean isAllowed() {
        return SharedConfig.animationsEnabled() && !LiteMode.isPowerSaverApplied()
            && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled());
    }

    static float clamp(float value) {
        return value < 0f ? 0f : Math.min(value, 1f);
    }

    /** The part of the way from a to b. */
    static float part(float value, float a, float b) {
        return b <= a ? (value >= b ? 1f : 0f) : clamp((value - a) / (b - a));
    }

    static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** Frames of an animation: pairs of a moment, 0..1, and a value, with the curve between each two of them. */
    static float frames(float t, Interpolator curve, float... pairs) {
        if (t <= pairs[0]) {
            return pairs[1];
        }
        for (int i = 2; i < pairs.length; i += 2) {
            if (t <= pairs[i]) {
                return mix(pairs[i - 1], pairs[i + 1], curve.getInterpolation(part(t, pairs[i - 2], pairs[i])));
            }
        }
        return pairs[pairs.length - 1];
    }
}
