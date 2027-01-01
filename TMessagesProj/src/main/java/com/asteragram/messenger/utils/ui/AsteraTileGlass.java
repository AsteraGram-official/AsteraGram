/*

 AsteraGram: the glass of the tiles of the settings' main page.

*/

package com.asteragram.messenger.utils.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * Clear glass: only a tint, a light and an edge are drawn, never the background, so what is behind a tile is always the
 * screen itself. The light stands still on the screen, and the tiles go through it when the page is scrolled.
 * <p>
 * One object for one tile: the shaders are made again only when the size or the theme changes.
 */
public final class AsteraTileGlass {

    private static final float LIGHT_RADIUS_DP = 170;

    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final RectF tmp = new RectF();
    private static final Matrix matrix = new Matrix();

    static {
        edge.setStyle(Paint.Style.STROKE);
    }

    private RadialGradient tinted, lava;
    private int lavaFirst, lavaSecond;

    private LinearGradient ring, glint;
    private float madeWidth, madeHeight;
    private boolean madeDark, madeGlass;

    /**
     * @param glass   an AsteraGram theme. Otherwise a plain card of the given color, as the other pages have
     * @param lightX  the light, in the coordinates of the canvas
     * @param first   the colors of the page the tile opens
     */
    public void draw(Canvas canvas, RectF rect, float radius, boolean glass, boolean dark, int plain, float lightX, float lightY, int first, int second) {
        if (rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        final float r = Math.min(radius, Math.min(rect.width(), rect.height()) / 2f);
        if (!glass) {
            fill.setColor(plain);
            canvas.drawRoundRect(rect, r, r, fill);
            glow(canvas, rect, r, first, second, lightY, .3f);
            return;
        }
        fill.setColor(dark ? 0x14FFFFFF : 0x66FFFFFF);
        canvas.drawRoundRect(rect, r, r, fill);

        final float reach = dp(LIGHT_RADIUS_DP);
        if (lightX > rect.left - reach && lightX < rect.right + reach && lightY > rect.top - reach && lightY < rect.bottom + reach) {
            if (lava == null || lavaFirst != first || lavaSecond != second) {
                makeLights(first, second);
            }
            matrix.setScale(reach, reach);
            matrix.postTranslate(lightX, lightY);
            tinted.setLocalMatrix(matrix);
            light.setShader(tinted);
            light.setAlpha(Math.round(255 * (dark ? .52f : .38f)));
            canvas.drawRoundRect(rect, r, r, light);
        }
        glow(canvas, rect, r, first, second, lightY, dark ? .6f : .46f);

        if (ring == null || madeWidth != rect.width() || madeHeight != rect.height() || madeDark != dark || madeGlass != glass) {
            madeWidth = rect.width();
            madeHeight = rect.height();
            madeDark = dark;
            madeGlass = glass;
            // from the top left to the bottom right, along a line of the same length for any shape
            final float length = Math.min(rect.width(), rect.height());
            final float cx = rect.centerX(), cy = rect.centerY();
            final float dx = Math.max(length, rect.width() * .75f) / 2f, dy = Math.max(length, rect.height() * .75f) / 2f;
            ring = new LinearGradient(cx - dx, cy - dy, cx + dx, cy + dy,
                dark ? new int[] { 0x9EFFFFFF, 0x26FFFFFF, 0x1CFFFFFF, 0x6BFFFFFF } : new int[] { 0x73000000, 0x26000000, 0x1C000000, 0x57000000 },
                new float[] { 0f, .32f, .66f, 1f }, Shader.TileMode.CLAMP);
            glint = new LinearGradient(0, rect.top, 0, rect.bottom,
                dark ? new int[] { 0x24FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x0AFFFFFF } : new int[] { 0xF2FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x99FFFFFF },
                new float[] { 0f, Math.min(.45f, r / rect.height()), Math.max(.55f, 1f - r / rect.height()), 1f }, Shader.TileMode.CLAMP);
        }
        final float width = dpf2(1.2f), inner = dpf2(1.3f);
        stroke(canvas, rect, r, width + inner / 2f, inner, glint);
        stroke(canvas, rect, r, width / 2f, width, ring);
    }

    private static void stroke(Canvas canvas, RectF rect, float radius, float inset, float width, Shader shader) {
        tmp.set(rect);
        tmp.inset(inset, inset);
        edge.setStrokeWidth(width);
        edge.setShader(shader);
        final float r = Math.max(0, radius - inset);
        canvas.drawRoundRect(tmp, r, r, edge);
    }

    /** The second color comes from the right top corner. It drifts as the page is scrolled. */
    private void glow(Canvas canvas, RectF rect, float r, int first, int second, float lightY, float strength) {
        if (lava == null || lavaFirst != first || lavaSecond != second) {
            makeLights(first, second);
        }
        final float w = rect.width(), h = rect.height();
        final float reach = Math.min(w * .48f, dp(150));
        final double phase = lightY / dp(240);
        final float x = rect.right - reach * .54f - (float) (1 + Math.sin(phase)) * reach * .2f;
        final float y = rect.top + Math.min(h * .3f, reach * .28f) + (float) Math.cos(phase * .8) * reach * .12f;
        matrix.setScale(reach, reach);
        matrix.postTranslate(x, y);
        lava.setLocalMatrix(matrix);
        light.setShader(lava);
        light.setAlpha(Math.round(255 * strength));
        canvas.drawRoundRect(rect, r, r, light);
    }

    private void makeLights(int first, int second) {
        lavaFirst = first;
        lavaSecond = second;
        tinted = new RadialGradient(0, 0, 1, first | 0xFF000000, first & 0xFFFFFF, Shader.TileMode.CLAMP);
        lava = new RadialGradient(0, 0, 1, new int[] { second | 0xFF000000, first & 0xFFFFFF | 0x60000000, first & 0xFFFFFF }, new float[] { 0, .62f, 1 }, Shader.TileMode.CLAMP);
    }

    // the shadow: blurred once, then nine parts of a small picture

    private static Bitmap shadow;
    private static float shadowRadius;
    private static boolean shadowDark;
    private static final Rect src = new Rect();
    private static final RectF dst = new RectF();

    /** The soft shadow under a glass tile. Nothing of it is inside the tile, or it would be seen through the glass. */
    public static void drawShadow(Canvas canvas, RectF rect, float radius, boolean dark) {
        final float r = Math.min(radius, Math.min(rect.width(), rect.height()) / 2f);
        final int pad = dp(20);
        final int corner = pad + (int) Math.ceil(r) + dp(12);
        if (rect.width() < 2 * (corner - pad) || rect.height() < 2 * (corner - pad)) {
            return;
        }
        if (shadow == null || shadowRadius != r || shadowDark != dark) {
            if (shadow != null && shadowDark == dark) {
                // two radii on a page: the shadow of the usual one is good enough for the other
                if (Math.abs(shadowRadius - r) < dp(8)) {
                    drawParts(canvas, rect, pad, shadow.getWidth() / 2);
                    return;
                }
            }
            try {
                shadow = createShadow(r, pad, corner, dark);
            } catch (Throwable e) {
                return;
            }
            shadowRadius = r;
            shadowDark = dark;
        }
        drawParts(canvas, rect, pad, shadow.getWidth() / 2);
    }

    private static Bitmap createShadow(float r, int pad, int corner, boolean dark) {
        final int size = corner * 2;
        final Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(dark ? 0xB3000000 : 0x47000000);
        paint.setMaskFilter(new BlurMaskFilter(dp(8), BlurMaskFilter.Blur.NORMAL));
        final RectF box = new RectF(pad, pad, size - pad, size - pad);
        final RectF cast = new RectF(box);
        cast.inset(dp(9), dp(9));
        cast.offset(0, dp(11));
        canvas.drawRoundRect(cast, r, r, paint);
        paint.setMaskFilter(null);
        paint.setColor(0xFF000000);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        canvas.drawRoundRect(box, r, r, paint);
        return bitmap;
    }

    private static void drawParts(Canvas canvas, RectF rect, int pad, int corner) {
        final float l = rect.left - pad, t = rect.top - pad, r = rect.right + pad, b = rect.bottom + pad;
        final int size = corner * 2;
        final float bottom = Math.max(b - corner, t + corner);
        // the shadow falls down, there is none above the tile
        part(canvas, 0, corner, corner, size, l, bottom, l + corner, b);
        part(canvas, corner - 1, corner, corner + 1, size, l + corner, bottom, r - corner, b);
        part(canvas, corner, corner, size, size, r - corner, bottom, r, b);
        part(canvas, 0, corner - 1, corner, corner + 1, l, t + corner, l + corner, bottom);
        part(canvas, corner, corner - 1, size, corner + 1, r - corner, t + corner, r, bottom);
        part(canvas, 0, 0, corner, corner, l, t, l + corner, t + corner);
        part(canvas, corner, 0, size, corner, r - corner, t, r, t + corner);
    }

    private static void part(Canvas canvas, int sl, int st, int sr, int sb, float l, float t, float r, float b) {
        if (r <= l || b <= t) {
            return;
        }
        src.set(sl, st, sr, sb);
        dst.set(l, t, r, b);
        canvas.drawBitmap(shadow, src, dst, bitmapPaint);
    }
}
