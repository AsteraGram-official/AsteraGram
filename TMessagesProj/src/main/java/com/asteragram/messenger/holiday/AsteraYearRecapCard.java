package com.asteragram.messenger.holiday;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;

final class AsteraYearRecapCard extends View {
    private static final int WIDTH = 1080;
    private static final int HEIGHT = 1350;
    private static final int WHITE = 0xfff5f8ff;
    private static final int SECONDARY = 0xffc3d1f1;
    private static final int ACCENT = 0xffa9c5ff;

    static final class Content {
        final String title;
        final String localLabel;
        final String[] labels;
        final String[] values;
        final String coverage;
        final String note;

        Content(String title, String localLabel, String[] labels, String[] values, String coverage, String note) {
            this.title = title;
            this.localLabel = localLabel;
            this.labels = labels.clone();
            this.values = values.clone();
            this.coverage = coverage;
            this.note = note;
        }

        String description() {
            StringBuilder result = new StringBuilder(title).append(". ").append(localLabel);
            for (int i = 0; i < labels.length; i++) {
                result.append(". ").append(labels[i]).append(": ").append(values[i]);
            }
            return result.append(". ").append(coverage).append(". ").append(note).toString();
        }
    }

    private final Content content;
    private final Renderer renderer;

    AsteraYearRecapCard(Context context, Content content) {
        super(context);
        this.content = content;
        renderer = new Renderer(content);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(content.description());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int available = MeasureSpec.getSize(widthMeasureSpec);
        int width = Math.min(available, AndroidUtilities.dp(440));
        setMeasuredDimension(width, Math.round(width * (float) HEIGHT / WIDTH));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        canvas.scale(getWidth() / (float) WIDTH, getHeight() / (float) HEIGHT);
        renderer.draw(canvas);
        canvas.restore();
    }

    static Bitmap renderBitmap(Content content) {
        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        new Renderer(content).draw(new Canvas(bitmap));
        return bitmap;
    }

    private static final class Renderer {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Content content;
        private final LinearGradient background = new LinearGradient(0, 0, WIDTH, HEIGHT,
                new int[]{0xff171d43, 0xff263c76, 0xff24316a, 0xff151c42},
                new float[]{0f, 0.42f, 0.72f, 1f}, Shader.TileMode.CLAMP);

        Renderer(Content content) {
            this.content = content;
        }

        void draw(Canvas canvas) {
            paint.setShader(background);
            canvas.drawRoundRect(0, 0, WIDTH, HEIGHT, 38, 38, paint);
            paint.setShader(null);

            paint.setColor(0x1865a5ff);
            canvas.drawCircle(1000, 32, 250, paint);
            paint.setColor(0x127ec6ff);
            canvas.drawCircle(75, 1250, 260, paint);
            paint.setColor(0x2e95c2ff);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2);
            canvas.drawCircle(1000, 32, 210, paint);
            canvas.drawCircle(1000, 32, 165, paint);
            paint.setStyle(Paint.Style.FILL);

            line(canvas, "AsteraGram", 72, 56, 650, 38, WHITE, true);
            rightLine(canvas, "2026", 1008, 56, 270, 42, ACCENT, true);
            block(canvas, content.title, 72, 142, 936, 78, WHITE, true, 2);
            block(canvas, content.localLabel, 72, 340, 936, 38, SECONDARY, false, 2);

            for (int i = 0; i < content.values.length; i++) {
                float y = 452 + i * 193;
                paint.setColor(0x1affffff);
                canvas.drawRoundRect(new RectF(72, y, 1008, y + 165), 28, 28, paint);
                paint.setColor(ACCENT);
                canvas.drawRoundRect(new RectF(98, y + 37, 105, y + 127), 4, 4, paint);
                block(canvas, content.labels[i], 133, y + 29, 378, 38, SECONDARY, true, 2);
                rightLine(canvas, content.values[i], 965, y + 40, 427, 82, WHITE, true);
            }

            block(canvas, content.coverage, 72, 1051, 936, 36, WHITE, true, 2);
            paint.setColor(0x28ffffff);
            canvas.drawRect(72, 1165, 1008, 1167, paint);
            block(canvas, content.note, 72, 1200, 936, 33, SECONDARY, false, 3);
        }

        private void style(float size, int color, boolean bold) {
            text.setTextSize(size);
            text.setColor(color);
            text.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
            text.setTextAlign(Paint.Align.LEFT);
        }

        private void fit(String value, float width) {
            float measured = text.measureText(value);
            if (measured > width) {
                text.setTextSize(text.getTextSize() * width / measured);
            }
        }

        private void line(Canvas canvas, String value, float x, float y, float width,
                          float size, int color, boolean bold) {
            style(size, color, bold);
            fit(value, width);
            canvas.drawText(value, x, y - text.ascent(), text);
        }

        private void rightLine(Canvas canvas, String value, float right, float y, float width,
                               float size, int color, boolean bold) {
            style(size, color, bold);
            fit(value, width);
            canvas.drawText(value, right - text.measureText(value), y - text.ascent(), text);
        }

        private void block(Canvas canvas, String value, float x, float y, int width, int size,
                           int color, boolean bold, int maxLines) {
            style(size, color, bold);
            StaticLayout layout = StaticLayout.Builder.obtain(value, 0, value.length(), text, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setIncludePad(false)
                    .setMaxLines(maxLines)
                    .setEllipsize(android.text.TextUtils.TruncateAt.END)
                    .build();
            canvas.save();
            canvas.translate(x, y);
            layout.draw(canvas);
            canvas.restore();
        }
    }
}
