/*

 AsteraGram: the glass shell of a button: of every row of a profile and of the buttons under its name.

*/

package com.asteragram.messenger.utils.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import org.telegram.ui.ActionBar.Theme;

public final class AsteraGlassShell {

    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF tmp = new RectF();

    static {
        rim.setStyle(Paint.Style.STROKE);
    }

    private static final Paint cardFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint cardRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path cardPath = new Path();
    private static final float[] cardRadii = new float[8];

    static {
        cardRim.setStyle(Paint.Style.STROKE);
    }

    private AsteraGlassShell() {
    }

    /**
     * A card of a list: the same glass, but even from top to bottom, since a long card is only seen in part and its sheen
     * would run after the finger. Two flat draws and no shaders, for the lists that are full of them.
     */
    public static void card(Canvas canvas, RectF rect, float topRadius, float bottomRadius, float alpha, boolean dark) {
        if (alpha <= 0f || rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        cardFill.setColor(Theme.multAlpha(dark ? 0x17FFFFFF : 0xA6FFFFFF, alpha));
        cardRim.setColor(Theme.multAlpha(dark ? 0x30FFFFFF : 0xB8000000, alpha));
        final float width = dpf2(dark ? 0.8f : 0.9f);
        cardRim.setStrokeWidth(width);
        tmp.set(rect);
        tmp.inset(width / 2f, width / 2f);
        if (topRadius == bottomRadius) {
            canvas.drawRoundRect(rect, topRadius, topRadius, cardFill);
            final float r = Math.max(0, topRadius - width / 2f);
            canvas.drawRoundRect(tmp, r, r, cardRim);
        } else {
            cardRadii[0] = cardRadii[1] = cardRadii[2] = cardRadii[3] = topRadius;
            cardRadii[4] = cardRadii[5] = cardRadii[6] = cardRadii[7] = bottomRadius;
            cardPath.rewind();
            cardPath.addRoundRect(rect, cardRadii, Path.Direction.CW);
            canvas.drawPath(cardPath, cardFill);
            cardPath.rewind();
            cardPath.addRoundRect(tmp, cardRadii, Path.Direction.CW);
            canvas.drawPath(cardPath, cardRim);
        }
    }

    /**
     * @param dark the content is light: a dark glass with a bright edge. Otherwise a white glass with a black edge, a
     *             bright one is lost on white
     * @param body whether to fill the glass, false over a background that is glass already
     */
    public static void draw(Canvas canvas, RectF rect, float radius, float alpha, boolean dark, boolean body) {
        if (alpha <= 0f || rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        final float r = Math.min(radius, Math.min(rect.width(), rect.height()) / 2f);
        if (body) {
            fill.setColor(Theme.multAlpha(dark ? 0x14FFFFFF : 0xB3FFFFFF, alpha));
            canvas.drawRoundRect(rect, r, r, fill);
        }
        sheen.setShader(new LinearGradient(0, rect.top, 0, rect.top + Math.min(dp(44), rect.height()),
            Theme.multAlpha(dark ? 0x1AFFFFFF : 0x59FFFFFF, alpha), 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, r, r, sheen);

        final float width = dpf2(1f);
        rim.setStrokeWidth(width);
        final int edge = dark ? Color.WHITE : Color.BLACK;
        rim.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
            Theme.multAlpha(edge, (dark ? 0.27f : 0.88f) * alpha),
            Theme.multAlpha(edge, (dark ? 0.10f : 0.72f) * alpha), Shader.TileMode.CLAMP));
        tmp.set(rect);
        tmp.inset(width / 2f, width / 2f);
        final float rr = Math.max(0, r - width / 2f);
        canvas.drawRoundRect(tmp, rr, rr, rim);
    }
}
