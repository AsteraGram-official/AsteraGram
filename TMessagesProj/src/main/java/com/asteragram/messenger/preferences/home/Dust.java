package com.asteragram.messenger.preferences.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import java.util.Random;

/** A drawing that falls apart into small dots from the left to the right, and comes together again. */
final class Dust {

    interface Picture {
        void draw(Canvas canvas);
    }

    private static final int STEP = 3, LEVELS = 5;
    /** the part of the time in which the edge goes from the left to the right */
    private static final float EDGE = .55f;

    private final Random random = new Random(7);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float width, height;
    private int count;
    private float[] x, y, start, flyX, flyY;
    private byte[] group;
    private final float[][] points = new float[3 * LEVELS][];
    private final int[] sizes = new int[3 * LEVELS];

    /** The picture is of this size, in the units of the scene. */
    Dust(float width, float height, Picture picture) {
        this.width = width;
        this.height = height;
        final int w = Math.max(1, (int) Math.ceil(width)), h = Math.max(1, (int) Math.ceil(height));
        final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        picture.draw(new Canvas(bitmap));
        final int most = (w / STEP + 1) * (h / STEP + 1);
        x = new float[most];
        y = new float[most];
        start = new float[most];
        flyX = new float[most];
        flyY = new float[most];
        group = new byte[most];
        for (int i = 0; i < w; i += STEP) {
            for (int j = 0; j < h; j += STEP) {
                final int pixel = bitmap.getPixel(i, j);
                if (Color.alpha(pixel) < 16) {
                    continue;
                }
                x[count] = i + random.nextFloat() * 2;
                y[count] = j + random.nextFloat() * 2;
                start[count] = EDGE * i / w + random.nextFloat() * .12f;
                flyX[count] = 14 + random.nextFloat() * 44;
                flyY[count] = -10 - random.nextFloat() * 36;
                group[count++] = (byte) random.nextInt(3);
            }
        }
        bitmap.recycle();
        for (int i = 0; i < points.length; i++) {
            points[i] = new float[count / 2 + 8];
        }
    }

    /**
     * @param part 0: all is there, 1: all is gone
     * @param left where the picture lies
     */
    void draw(Canvas canvas, float left, float top, float part, int first, int second, int third, Picture picture) {
        if (part >= 1) {
            return;
        }
        final float edge = part / (EDGE + .06f) * width;
        if (edge < width) {
            canvas.save();
            canvas.translate(left, top);
            canvas.clipRect(part <= 0 ? -4 : edge, -6, width + 6, height + 6);
            picture.draw(canvas);
            canvas.restore();
        }
        if (part <= 0) {
            return;
        }
        for (int i = 0; i < sizes.length; i++) {
            sizes[i] = 0;
        }
        for (int i = 0; i < count; i++) {
            final float t = (part - start[i]) / (1 - EDGE - .12f);
            if (t <= 0 || t >= 1) {
                continue;
            }
            final int index = group[i] * LEVELS + Math.min(LEVELS - 1, (int) ((1 - t) * LEVELS));
            final int at = sizes[index];
            if (at + 2 > points[index].length) {
                continue;
            }
            points[index][at] = left + x[i] + flyX[i] * t * t + 5 * (float) Math.sin(t * 7 + i);
            points[index][at + 1] = top + y[i] + flyY[i] * t * t;
            sizes[index] = at + 2;
        }
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2.3f);
        for (int i = 0; i < sizes.length; i++) {
            if (sizes[i] > 0) {
                paint.setColor(i < LEVELS ? first : i < 2 * LEVELS ? second : third);
                paint.setAlpha(255 * (i % LEVELS + 1) / LEVELS);
                canvas.drawPoints(points[i], 0, sizes[i], paint);
            }
        }
    }
}
