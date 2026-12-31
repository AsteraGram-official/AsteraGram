package org.telegram.utils.glass.source;

import android.graphics.Canvas;
import android.graphics.Paint;

import androidx.annotation.NonNull;

import com.asteragram.messenger.utils.ui.AsteraScreen;

public final class GlassSourceColor implements GlassSource {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color;
    private boolean screen;

    /** The color is a screen's background: AsteraGram themes have the pattern in its place, see {@link AsteraScreen}. */
    public GlassSourceColor asScreen() {
        screen = true;
        return this;
    }

    public boolean isScreen() {
        return screen;
    }

    public void setColor(int color) {
        if (this.color != color) {
            this.color = color;
            paint.setColor(color);
        }
    }

    public int getColor() {
        return color;
    }

    @Override
    public void draw(@NonNull Canvas canvas, float left, float top, float right, float bottom) {
        if (screen && AsteraScreen.matches(color)) {
            AsteraScreen.draw(canvas, left, top, right, bottom, 0, 0, 1f);
            return;
        }
        canvas.drawRect(left, top, right, bottom, paint);
    }

    @Override
    public long getGenerationId() {
        return screen ? color * 31L + AsteraScreen.getGeneration() : color;
    }
}
