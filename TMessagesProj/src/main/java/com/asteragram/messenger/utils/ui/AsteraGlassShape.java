/*

 AsteraGram: the filled buttons of the app as glass, in the AsteraGram themes.

*/

package com.asteragram.messenger.utils.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RoundRectShape;
import android.graphics.drawable.shapes.Shape;

import org.telegram.ui.ActionBar.Theme;

/**
 * A shape filled with a plain color, as the buttons have it. In the AsteraGram themes the same color is tinted glass: it
 * lets a part of the background through, with a light from above and an edge. The color itself stays what it was, so the
 * theme's changes of it and the text on it go on as before.
 */
public final class AsteraGlassShape extends ShapeDrawable {

    private static final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

    static {
        edge.setStyle(Paint.Style.STROKE);
    }

    public AsteraGlassShape(Shape shape, int color) {
        super(shape);
        getPaint().setColor(color);
    }

    public static ShapeDrawable round(int radius, int color) {
        return new AsteraGlassShape(new RoundRectShape(new float[] { radius, radius, radius, radius, radius, radius, radius, radius }, null, null), color);
    }

    private static final int[] FILLS = {
        Theme.key_featuredStickers_addButton, Theme.key_chats_actionBackground, Theme.key_buttonNeutral, Theme.key_windowBackgroundWhite,
        Theme.key_windowBackgroundGray, Theme.key_dialogBackground, Theme.key_dialogBackgroundGray, Theme.key_dialogSearchBackground,
        Theme.key_chat_emojiSearchBackground, Theme.key_groupcreate_spanBackground, Theme.key_actionBarDefaultSubmenuBackground
    };

    /** The colors the app fills its buttons, pills, fields and small cards with. */
    public static boolean isFillColor(int color) {
        if (!AsteraScreen.isActive() || Color.alpha(color) == 0) {
            return false;
        }
        for (int key : FILLS) {
            if (color == Theme.getColor(key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGray(int color) {
        final int max = Math.max(Color.red(color), Math.max(Color.green(color), Color.blue(color)));
        final int min = Math.min(Color.red(color), Math.min(Color.green(color), Color.blue(color)));
        return max - min <= 40;
    }

    /** A color fill as the tint of the glass: the text on it keeps its contrast, so a colored one is denser. */
    public static int tint(int color) {
        final int alpha = Color.alpha(color);
        if (alpha < 0x90) {
            return color;
        }
        return Theme.multAlpha(color, isGray(color) ? 0.76f : 0.88f);
    }

    private static void prepare(int color, float width, float height) {
        final float alpha = Math.min(1f, Color.alpha(color) / 255f * 1.4f);
        // a colored glass has a bright edge on any theme
        final boolean dark = !isGray(color) || AsteraGlassTint.isDark(color);
        light.setShader(new LinearGradient(0, 0, 0, height,
            new int[] { Theme.multAlpha(dark ? 0x33FFFFFF : 0x80FFFFFF, alpha), Theme.multAlpha(dark ? 0x12FFFFFF : 0x26FFFFFF, alpha), Theme.multAlpha(dark ? 0x1FFFFFFF : 0x4DFFFFFF, alpha) },
            new float[] { 0f, 0.55f, 1f }, Shader.TileMode.CLAMP));
        final int line = dark ? Color.WHITE : Color.BLACK;
        edge.setStrokeWidth(dpf2(1f));
        edge.setShader(new LinearGradient(0, 0, width * 0.3f, height,
            new int[] { Theme.multAlpha(line, (dark ? 0.50f : 0.80f) * alpha), Theme.multAlpha(line, (dark ? 0.16f : 0.50f) * alpha), Theme.multAlpha(line, (dark ? 0.32f : 0.70f) * alpha) },
            new float[] { 0f, 0.6f, 1f }, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Shape shape, Canvas canvas, Paint paint) {
        final int color = paint.getColor();
        final float width = shape.getWidth(), height = shape.getHeight();
        if (!AsteraScreen.isActive() || Color.alpha(color) < 0x0A || Math.min(width, height) < dp(18) || paint.getShader() != null) {
            super.onDraw(shape, canvas, paint);
            return;
        }
        prepare(color, width, height);
        paint.setColor(tint(color));
        shape.draw(canvas, paint);
        paint.setColor(color);
        shape.draw(canvas, light);
        final float stroke = edge.getStrokeWidth();
        canvas.save();
        canvas.translate(stroke / 2f, stroke / 2f);
        canvas.scale((width - stroke) / width, (height - stroke) / height);
        shape.draw(canvas, edge);
        canvas.restore();
    }

    /** The same for a button that draws itself; false in the other themes. */
    public static boolean draw(Canvas canvas, RectF rect, float radius, int color) {
        if (!AsteraScreen.isActive() || Color.alpha(color) < 0x0A || rect.width() <= 0 || rect.height() <= 0) {
            return false;
        }
        prepare(color, rect.width(), rect.height());
        canvas.save();
        canvas.translate(rect.left, rect.top);
        final float w = rect.width(), h = rect.height(), half = edge.getStrokeWidth() / 2f;
        fill.setColor(tint(color));
        canvas.drawRoundRect(0, 0, w, h, radius, radius, fill);
        canvas.drawRoundRect(0, 0, w, h, radius, radius, light);
        final float r = Math.max(0, radius - half);
        canvas.drawRoundRect(half, half, w - half, h - half, r, r, edge);
        canvas.restore();
        return true;
    }
}
