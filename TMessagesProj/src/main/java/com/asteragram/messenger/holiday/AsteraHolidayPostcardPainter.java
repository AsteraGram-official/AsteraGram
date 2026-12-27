package com.asteragram.messenger.holiday;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import org.telegram.messenger.R;

import java.util.Random;

final class AsteraHolidayPostcardPainter {
    static final int WIDTH = 1080;
    static final int HEIGHT = 1350;
    static final int THEME_COUNT = 3;

    static final int[] THEME_LABELS = {
            R.string.AsteraPostcardThemeNight,
            R.string.AsteraPostcardThemeForest,
            R.string.AsteraPostcardThemeWinter
    };

    private static final Palette[] PALETTES = {
            new Palette(0xff102647, 0xff070e26, 0xffb5dfff, 0xffebc991, 0xfff8fbff, 0xffbfd5e5),
            new Palette(0xff194a3e, 0xff092619, 0xff83bc9e, 0xffe7c07b, 0xfffff9e9, 0xffcce4d3),
            new Palette(0xfffcf0df, 0xffedd6c5, 0xffc57b76, 0xffad6946, 0xff44212c, 0xff68404c)
    };

    private static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BODY = Typeface.create("sans-serif", Typeface.NORMAL);

    private static final class Palette {
        final int top, bottom, decoration, accent, text, secondary;

        Palette(int top, int bottom, int decoration, int accent, int text, int secondary) {
            this.top = top;
            this.bottom = bottom;
            this.decoration = decoration;
            this.accent = accent;
            this.text = text;
            this.secondary = secondary;
        }
    }

    private AsteraHolidayPostcardPainter() {
    }

    static void draw(Canvas canvas, int theme, String headline, String recipient, String greeting) {
        Palette palette = PALETTES[theme];
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, WIDTH, HEIGHT, palette.top, palette.bottom, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, WIDTH, HEIGHT, paint);
        paint.setShader(null);
        paint.setColor(palette.decoration);
        paint.setAlpha(50);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        canvas.drawRoundRect(new RectF(34, 34, WIDTH - 34, HEIGHT - 34), 34, 34, paint);
        canvas.drawRoundRect(new RectF(52, 52, WIDTH - 52, HEIGHT - 52), 25, 25, paint);
        paint.setStyle(Paint.Style.FILL);

        if (theme == 0) {
            drawNight(canvas, paint, palette);
        } else if (theme == 1) {
            drawForest(canvas, paint, palette);
        } else {
            drawWinter(canvas, paint, palette);
        }

        drawText(canvas, "2027", palette.accent, LIGHT, 120, 800, 138, 188, 162);
        drawText(canvas, headline, palette.text, MEDIUM, 82, 850, 113, 375, 160);

        paint.setColor(palette.accent);
        paint.setAlpha(150);
        canvas.drawRect(425, 556, 655, 558, paint);
        drawSpark(canvas, paint, 540, 557, 9, palette.accent, 255);

        if (!recipient.isEmpty()) {
            drawText(canvas, recipient, palette.text, MEDIUM, 58, 840, 115, 598, 120);
        }
        String body = greeting;
        if (!body.isEmpty()) {
            drawText(canvas, body, palette.secondary, BODY, 49, 820, 370,
                    recipient.isEmpty() ? 615 : 738, recipient.isEmpty() ? 455 : 370);
        }

        paint.setColor(palette.accent);
        paint.setAlpha(175);
        canvas.drawCircle(540, 1167, 5, paint);
        canvas.drawRect(457, 1166, 514, 1168, paint);
        canvas.drawRect(566, 1166, 623, 1168, paint);
        drawText(canvas, "AsteraGram", palette.secondary, MEDIUM, 30, 640, 70, 1193, 60);
    }

    private static void drawNight(Canvas canvas, Paint paint, Palette palette) {
        paint.setColor(palette.decoration);
        paint.setAlpha(68);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        canvas.drawArc(new RectF(-190, -300, 610, 490), 4, 133, false, paint);
        canvas.drawArc(new RectF(601, 912, 1360, 1670), 171, 103, false, paint);
        paint.setStyle(Paint.Style.FILL);

        Random random = new Random(2027);
        for (int i = 0; i < 68; i++) {
            float x = 70 + random.nextFloat() * 940;
            float y = 70 + random.nextFloat() * 1210;
            if (x > 154 && x < 926 && y > 145 && y < 1118) {
                continue;
            }
            paint.setColor(palette.decoration);
            paint.setAlpha(65 + random.nextInt(115));
            canvas.drawCircle(x, y, 2 + random.nextFloat() * 3, paint);
        }
        drawSpark(canvas, paint, 137, 192, 33, palette.accent, 205);
        drawSpark(canvas, paint, 938, 126, 20, palette.accent, 190);
        drawSpark(canvas, paint, 932, 1140, 32, palette.decoration, 200);
        drawSpark(canvas, paint, 141, 1176, 17, palette.accent, 200);
    }

    private static void drawForest(Canvas canvas, Paint paint, Palette palette) {
        drawTree(canvas, paint, 126, 1260, 170, 280, palette.decoration, 106);
        drawTree(canvas, paint, 52, 1288, 112, 210, palette.decoration, 65);
        drawTree(canvas, paint, 935, 1275, 180, 302, palette.decoration, 115);
        drawTree(canvas, paint, 1042, 1288, 110, 190, palette.decoration, 60);
        for (int i = 0; i < 5; i++) {
            drawSpark(canvas, paint, 110 + 48 * i, 91 + (i % 2) * 31, 9 + i * 2, palette.accent, 145);
            drawSpark(canvas, paint, 970 - 48 * i, 91 + (i % 2) * 31, 9 + i * 2, palette.accent, 145);
        }
        drawSpark(canvas, paint, 122, 994, 14, palette.accent, 190);
        drawSpark(canvas, paint, 958, 994, 14, palette.accent, 190);
    }

    private static void drawWinter(Canvas canvas, Paint paint, Palette palette) {
        drawOrnament(canvas, paint, 140, 146, 47, palette.decoration, palette.accent);
        drawOrnament(canvas, paint, 941, 184, 60, palette.decoration, palette.accent);
        drawOrnament(canvas, paint, 985, 104, 24, palette.accent, palette.decoration);
        drawSnowflake(canvas, paint, 112, 1115, 42, palette.decoration, 135);
        drawSnowflake(canvas, paint, 936, 1145, 51, palette.decoration, 145);
        drawSnowflake(canvas, paint, 984, 1040, 26, palette.decoration, 100);
        drawSpark(canvas, paint, 152, 1224, 21, palette.accent, 165);
    }

    private static void drawTree(Canvas canvas, Paint paint, float x, float bottom, float width, float height, int color, int alpha) {
        paint.setColor(color);
        paint.setAlpha(alpha);
        Path tree = new Path();
        tree.moveTo(x, bottom - height);
        tree.lineTo(x - width * .23f, bottom - height * .57f);
        tree.lineTo(x - width * .11f, bottom - height * .57f);
        tree.lineTo(x - width * .36f, bottom - height * .28f);
        tree.lineTo(x - width * .17f, bottom - height * .28f);
        tree.lineTo(x - width * .50f, bottom);
        tree.lineTo(x + width * .50f, bottom);
        tree.lineTo(x + width * .17f, bottom - height * .28f);
        tree.lineTo(x + width * .36f, bottom - height * .28f);
        tree.lineTo(x + width * .11f, bottom - height * .57f);
        tree.lineTo(x + width * .23f, bottom - height * .57f);
        tree.close();
        canvas.drawPath(tree, paint);
    }

    private static void drawOrnament(Canvas canvas, Paint paint, float x, float y, float r, int color, int accent) {
        paint.setColor(accent);
        paint.setAlpha(175);
        paint.setStrokeWidth(3);
        canvas.drawLine(x, 60, x, y - r, paint);
        paint.setColor(color);
        paint.setAlpha(155);
        canvas.drawCircle(x, y, r, paint);
        paint.setColor(accent);
        paint.setStyle(Paint.Style.STROKE);
        paint.setAlpha(195);
        canvas.drawCircle(x, y, r, paint);
        canvas.drawOval(new RectF(x - r * .44f, y - r, x + r * .44f, y + r), paint);
        paint.setStyle(Paint.Style.FILL);
        drawSpark(canvas, paint, x, y, r * .22f, accent, 230);
    }

    private static void drawSnowflake(Canvas canvas, Paint paint, float x, float y, float radius, int color, int alpha) {
        paint.setColor(color);
        paint.setAlpha(alpha);
        paint.setStrokeWidth(3);
        for (int i = 0; i < 6; i++) {
            canvas.save();
            canvas.translate(x, y);
            canvas.rotate(i * 60);
            canvas.drawLine(0, 0, 0, -radius, paint);
            canvas.drawLine(0, -radius * .55f, -radius * .28f, -radius * .78f, paint);
            canvas.drawLine(0, -radius * .55f, radius * .28f, -radius * .78f, paint);
            canvas.restore();
        }
    }

    private static void drawSpark(Canvas canvas, Paint paint, float x, float y, float radius, int color, int alpha) {
        paint.setColor(color);
        paint.setAlpha(alpha);
        Path star = new Path();
        star.moveTo(x, y - radius);
        star.lineTo(x + radius * .19f, y - radius * .2f);
        star.lineTo(x + radius * .72f, y);
        star.lineTo(x + radius * .19f, y + radius * .2f);
        star.lineTo(x, y + radius);
        star.lineTo(x - radius * .19f, y + radius * .2f);
        star.lineTo(x - radius * .72f, y);
        star.lineTo(x - radius * .19f, y - radius * .2f);
        star.close();
        canvas.drawPath(star, paint);
    }

    private static void drawText(Canvas canvas, String text, int color, Typeface typeface, float size, int width, int targetHeight, int top, int slotHeight) {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setColor(color);
        paint.setTypeface(typeface);
        paint.setTextSize(size);
        StaticLayout layout = createLayout(text, paint, width);
        while (layout.getHeight() > targetHeight && paint.getTextSize() > 22) {
            paint.setTextSize(paint.getTextSize() - 2);
            layout = createLayout(text, paint, width);
        }
        float scale = Math.min(1f, targetHeight / (float) Math.max(1, layout.getHeight()));
        float height = layout.getHeight() * scale;
        canvas.save();
        canvas.translate((WIDTH - width * scale) / 2f, top + (slotHeight - height) / 2f);
        canvas.scale(scale, scale);
        layout.draw(canvas);
        canvas.restore();
    }

    private static StaticLayout createLayout(String text, TextPaint paint, int width) {
        return new StaticLayout(text, paint, width, Layout.Alignment.ALIGN_CENTER, 1.17f, 0, false);
    }
}
