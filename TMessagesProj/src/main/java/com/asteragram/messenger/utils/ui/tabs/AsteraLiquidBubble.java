/*

 AsteraGram: "liquid glass" bubble for the bottom tabs.

 Used only when the active theme sets glass_tabSelectedBackground
 (the AsteraGram Noir / Cloud themes). With the standard Telegram
 theme this key is transparent and the original Telegram bubble
 is drawn instead.

*/

package com.asteragram.messenger.utils.ui.tabs;

import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import androidx.core.graphics.ColorUtils;

import org.telegram.ui.ActionBar.Theme;

public final class AsteraLiquidBubble {

    private static final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF tmp = new RectF();

    static {
        rimPaint.setStyle(Paint.Style.STROKE);
    }

    private AsteraLiquidBubble() {
    }

    public static boolean isEnabled(Theme.ResourcesProvider resourcesProvider) {
        return Color.alpha(Theme.getColor(Theme.key_glass_tabSelectedBackground, resourcesProvider)) != 0;
    }

    /**
     * Draws the glass bubble inside {@code rect}: clear glass with no fill, so the panel is seen through it. Only its thin
     * edge and the light on it show where it is: white in the black theme, black with a white glint in the white one.
     *
     * @param alpha visibility of the bubble, 0..1
     */
    public static void draw(Canvas canvas, RectF rect, float alpha, Theme.ResourcesProvider resourcesProvider) {
        draw(canvas, rect, alpha, 0f, resourcesProvider);
    }

    /** @param lift 0..1, how far the bubble is off its panel: more light goes along the edge of a thicker glass */
    public static void draw(Canvas canvas, RectF rect, float alpha, float lift, Theme.ResourcesProvider resourcesProvider) {
        if (alpha <= 0 || rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        final boolean dark = ColorUtils.calculateLuminance(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider) | 0xFF000000) < 0.5f;
        final float edge = dpf2(1.2f), glint = dpf2(1.4f);
        if (lift > .02f) {
            final float wide = dpf2(5f);
            stroke(canvas, rect, edge + wide / 2f, wide,
                Theme.multAlpha(Color.WHITE, (dark ? 0.20f : 0.50f) * Math.min(1f, lift) * alpha),
                Theme.multAlpha(Color.WHITE, (dark ? 0.12f : 0.34f) * Math.min(1f, lift) * alpha), true);
        }
        // the light lies just inside the edge, at the top left and, weaker, at the bottom right
        stroke(canvas, rect, edge + glint / 2f, glint,
                Theme.multAlpha(Color.WHITE, (dark ? 0.45f : 0.95f) * alpha),
                Theme.multAlpha(Color.WHITE, (dark ? 0.18f : 0.60f) * alpha), true);
        stroke(canvas, rect, edge / 2f, edge,
                Theme.multAlpha(dark ? Color.WHITE : Color.BLACK, (dark ? 0.85f : 0.70f) * alpha),
                Theme.multAlpha(dark ? Color.WHITE : Color.BLACK, (dark ? 0.40f : 0.45f) * alpha), false);
    }

    private static void stroke(Canvas canvas, RectF rect, float inset, float width, int from, int to, boolean fade) {
        tmp.set(rect);
        tmp.inset(inset, inset);
        if (tmp.width() <= 0 || tmp.height() <= 0) {
            return;
        }
        rimPaint.setStrokeWidth(width);
        rimPaint.setShader(fade
                ? new LinearGradient(tmp.left, tmp.top, tmp.left + tmp.height(), tmp.bottom,
                    new int[] {from, from & 0x00FFFFFF, to & 0x00FFFFFF, to}, new float[] {0f, 0.45f, 0.65f, 1f}, Shader.TileMode.CLAMP)
                : new LinearGradient(0, tmp.top, 0, tmp.bottom, from, to, Shader.TileMode.CLAMP));
        final float r = Math.min(tmp.width(), tmp.height()) / 2f;
        canvas.drawRoundRect(tmp, r, r, rimPaint);
    }
}
