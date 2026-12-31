/*

 AsteraGram: the glass of the menus, the sheets and the dialogs in the AsteraGram themes.

*/

package com.asteragram.messenger.utils.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;

import java.util.Collections;

/**
 * These windows lie over a screen that stands still: it is captured once, small and blurred, when the window opens, and is
 * drawn under the window's tint. Nothing is blurred while the window is open or moves.
 */
public final class AsteraGlassBackdrop {

    private static final float DOWNSCALE = 10f;
    private static final ColorMatrixColorFilter DIM = new ColorMatrixColorFilter(new float[] {
        0.55f, 0, 0, 0, 0,  0, 0.55f, 0, 0, 0,  0, 0, 0.55f, 0, 0,  0, 0, 0, 1, 0
    });
    private static final ColorMatrixColorFilter LIFT = new ColorMatrixColorFilter(new float[] {
        0.55f, 0, 0, 0, 115,  0, 0.55f, 0, 0, 115,  0, 0, 0.55f, 0, 115,  0, 0, 0, 1, 0
    });

    // several menus of a window opened together share a capture
    private static AsteraGlassBackdrop last;
    private static long lastTime;

    private final BitmapShader shader;
    private final Matrix matrix = new Matrix();
    private final Paint picture = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF drawn = new RectF();
    private final int[] location = new int[2];

    private AsteraGlassBackdrop(Bitmap bitmap) {
        shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        picture.setShader(shader);
    }

    /** Captures what is on the screen now, without the window of the view (if there is one yet). Null: a plain background. */
    public static AsteraGlassBackdrop capture(View window) {
        if (!AsteraScreen.isActive() || SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_LOW
                || LiteMode.isBlurSupported() && !LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR)) {
            return null;
        }
        final long now = SystemClock.elapsedRealtime();
        if (last != null && now - lastTime < 250) {
            return last;
        }
        final AsteraGlassBackdrop[] result = new AsteraGlassBackdrop[1];
        AndroidUtilities.makeGlobalBlurBitmap(bitmap -> {
            if (bitmap != null) {
                result[0] = new AsteraGlassBackdrop(bitmap);
            }
        }, DOWNSCALE, 6, null, window == null ? null : Collections.singletonList(window.getRootView()));
        last = result[0];
        lastTime = now;
        AndroidUtilities.runOnUIThread(() -> {
            if (last == result[0]) {
                last = null;
            }
        }, 300);
        return result[0];
    }

    /** Whether a window of this color may be glass: not one with colors of its own. */
    public static boolean isGlassColor(int color) {
        return AsteraScreen.isActive() && AsteraGlassTint.applies(color);
    }

    /**
     * @param host    the view of the canvas, where it stands without its opening animation
     * @param density how much of the window's own color covers the blurred screen
     */
    public void draw(Canvas canvas, View host, RectF rect, float topRadius, float bottomExtra, int color, float density, float alpha) {
        if (rect.width() <= 0 || rect.height() <= 0 || alpha <= 0) {
            return;
        }
        host.getLocationOnScreen(location);
        matrix.setScale(DOWNSCALE, DOWNSCALE);
        matrix.postTranslate(-location[0] + host.getTranslationX(), -location[1] + host.getTranslationY());
        shader.setLocalMatrix(matrix);

        final boolean dark = AsteraGlassTint.isDark(color);
        // a sheet goes on past the bottom of the screen: its lower corners and edge are not seen
        drawn.set(rect.left, rect.top, rect.right, rect.bottom + bottomExtra);
        final int save = canvas.save();
        if (bottomExtra > 0) {
            canvas.clipRect(rect.left, rect.top, rect.right, rect.bottom);
        }
        // the brightest of a dark window's background and the darkest of a light one's are held back, for the small gray text
        picture.setColorFilter(dark ? DIM : LIFT);
        picture.setAlpha(Math.round(255 * alpha));
        canvas.drawRoundRect(drawn, topRadius, topRadius, picture);
        tint.setColor(Theme.multAlpha(color | 0xff000000, density * alpha));
        canvas.drawRoundRect(drawn, topRadius, topRadius, tint);
        if (bottomExtra > 0) {
            // solid towards the navigation bar, which is filled with the plain color
            final int save2 = canvas.save();
            canvas.clipRect(rect.left, rect.bottom - dp(72), rect.right, rect.bottom);
            tint.setShader(new LinearGradient(0, rect.bottom - dp(72), 0, rect.bottom, color & 0x00ffffff, Theme.multAlpha(color | 0xff000000, alpha), Shader.TileMode.CLAMP));
            tint.setAlpha(255);
            canvas.drawRoundRect(drawn, topRadius, topRadius, tint);
            tint.setShader(null);
            canvas.restoreToCount(save2);
        }
        AsteraGlassShell.draw(canvas, drawn, topRadius, alpha, dark, false);
        canvas.restoreToCount(save);
    }

    public static float menuDensity(int color) {
        return AsteraGlassTint.isDark(color) ? 0.62f : 0.70f;
    }

    /** A sheet holds whole screens with fields and cards of their own: denser. */
    public static float sheetDensity(int color) {
        return AsteraGlassTint.isDark(color) ? 0.74f : 0.78f;
    }

    public static float menuRadius() {
        return dp(16);
    }
}
