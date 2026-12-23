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

    private static final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF tmp = new RectF();

    static {
        rimPaint.setStyle(Paint.Style.STROKE);
    }

    private AsteraLiquidBubble() {
    }

    public static boolean isEnabled(Theme.ResourcesProvider resourcesProvider) {
        // AsteraGram: Material 3 always shows a monochrome selected pill, even if the theme
        // leaves the glass key transparent, so the bubble (and its drag) stays visible.
        if (com.asteragram.messenger.ExteraConfig.getAsteraDesignMode() == 1) {
            return true;
        }
        return Color.alpha(Theme.getColor(Theme.key_glass_tabSelectedBackground, resourcesProvider)) != 0;
    }

    /**
     * Draws the glass bubble inside {@code rect}.
     *
     * @param alpha visibility of the bubble, 0..1
     */
    public static void draw(Canvas canvas, RectF rect, float alpha, Theme.ResourcesProvider resourcesProvider) {
        if (alpha <= 0 || rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        int fill = Theme.getColor(Theme.key_glass_tabSelectedBackground, resourcesProvider);
        int stroke = Theme.getColor(Theme.key_glass_tabSelectedStroke, resourcesProvider);
        if (com.asteragram.messenger.ExteraConfig.getAsteraDesignMode() == 1) {
            // AsteraGram: Material 3 — the selected pill is monochrome, black-on-light / white-on-dark,
            // a soft translucent surface with no accent hue.
            final boolean lightSurface = ColorUtils.calculateLuminance(
                    Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider) | 0xFF000000) > 0.5f;
            final int mono = lightSurface ? 0xFF000000 : 0xFFFFFFFF;
            fill = Theme.multAlpha(mono, lightSurface ? 0.08f : 0.16f);
            stroke = Theme.multAlpha(mono, lightSurface ? 0.14f : 0.24f);
        }
        final boolean lightFill = ColorUtils.calculateLuminance(fill | 0xFF000000) > 0.5f;
        final float r = Math.min(rect.width(), rect.height()) / 2f;

        // body
        fillPaint.setColor(Theme.multAlpha(fill, alpha));
        canvas.drawRoundRect(rect, r, r, fillPaint);

        // top sheen, like light falling on glass
        final float sheenAlpha = (lightFill ? 0.55f : 0.20f) * alpha;
        tmp.set(rect);
        tmp.inset(dpf2(1.5f), dpf2(1.5f));
        if (tmp.width() > 0 && tmp.height() > 0) {
            sheenPaint.setShader(new LinearGradient(
                    0, tmp.top, 0, tmp.top + tmp.height() * 0.62f,
                    Theme.multAlpha(Color.WHITE, sheenAlpha), Color.TRANSPARENT,
                    Shader.TileMode.CLAMP));
            final float sr = Math.min(tmp.width(), tmp.height()) / 2f;
            canvas.drawRoundRect(tmp, sr, sr, sheenPaint);
        }

        // rim: brighter on top, softer at the bottom
        final int rimColor = Color.alpha(stroke) != 0 ? stroke : Theme.multAlpha(Color.WHITE, lightFill ? 0.6f : 0.35f);
        final float strokeWidth = dpf2(1.33f);
        rimPaint.setStrokeWidth(strokeWidth);
        tmp.set(rect);
        tmp.inset(strokeWidth / 2f, strokeWidth / 2f);
        rimPaint.setShader(new LinearGradient(
                0, tmp.top, 0, tmp.bottom,
                Theme.multAlpha(rimColor, alpha),
                Theme.multAlpha(rimColor, 0.35f * alpha),
                Shader.TileMode.CLAMP));
        final float rr = Math.max(0, r - strokeWidth / 2f);
        canvas.drawRoundRect(tmp, rr, rr, rimPaint);
    }
}
