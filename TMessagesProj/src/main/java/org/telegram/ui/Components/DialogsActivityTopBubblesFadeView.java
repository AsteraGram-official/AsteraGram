package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

public class DialogsActivityTopBubblesFadeView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private Shader shader;
    private int lastColor;

    public DialogsActivityTopBubblesFadeView(Context context) {
        super(context);
    }

    public void setColor(int color) {
        if (lastColor != color) {
            lastColor = color;

            final int alpha = Color.alpha(color);
            shader = new LinearGradient(0, 0, 0, 1, new int[]{
                    ColorUtils.setAlphaComponent(color, 0xE8 * alpha / 255),
                    ColorUtils.setAlphaComponent(color, 0xC0 * alpha / 255),
                    ColorUtils.setAlphaComponent(color, 0x90 * alpha / 255),
                    ColorUtils.setAlphaComponent(color, 0)
            }, null, Shader.TileMode.CLAMP);
            paint.setShader(shader);
            pictureGeneration = 0;
            shader.setLocalMatrix(matrix);
            invalidate();
        }
    }

    private int pictureGeneration, pictureX, pictureY;
    private float pictureStart, pictureHeight;
    private float fadeStart, fadeHeight;

    public void setPosition(float fadeStart, float fadeHeight) {
        if (this.fadeStart != fadeStart || this.fadeHeight != fadeHeight) {
            this.fadeStart = fadeStart;
            this.fadeHeight = fadeHeight;

            matrix.reset();
            matrix.setScale(1, fadeHeight);
            matrix.postTranslate(0, fadeStart);
            if (shader != null) {
                shader.setLocalMatrix(matrix);
            }
            invalidate();
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        // AsteraGram: over a screen with a picture the fade is of the picture
        final int generation = com.asteragram.messenger.utils.ui.AsteraScreen.matches(lastColor) ? com.asteragram.messenger.utils.ui.AsteraScreen.getGeneration() : 0;
        if (shader != null && (generation != pictureGeneration || generation != 0 && (pictureX != getLeft() || pictureY != getTop() || pictureStart != fadeStart || pictureHeight != fadeHeight))) {
            pictureGeneration = generation;
            pictureX = getLeft();
            pictureY = getTop();
            pictureStart = fadeStart;
            pictureHeight = fadeHeight;
            final Shader picture = generation == 0 ? null : com.asteragram.messenger.utils.ui.AsteraScreen.fade(lastColor, shader, -pictureX, -pictureY, 1f);
            paint.setShader(picture != null ? picture : shader);
        }
        canvas.drawRect(0, 0, getMeasuredWidth(), fadeStart + fadeHeight, paint);
    }
}
