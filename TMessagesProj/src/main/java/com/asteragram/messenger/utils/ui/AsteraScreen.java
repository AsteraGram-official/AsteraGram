/*

 AsteraGram: the quiet patterned background of the screens in the AsteraGram themes: something for the glass to show.

*/

package com.asteragram.messenger.utils.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewParent;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

/**
 * One picture for all the screens, drawn once per theme in the background at half the resolution: a few soft lights and the
 * chat's doodles, so faint that the text over them reads as over a plain color. It is tied to the screen, not to the
 * content: the lists scroll over it, and nothing of it is computed while they do.
 */
public final class AsteraScreen {

    private static final float SCALE = 0.5f;

    private static volatile boolean active;
    private static volatile int white, gray;
    private static volatile BitmapShader shader;
    private static int generation;
    private static boolean preparedDark, prepared;

    private static final ArrayList<WeakReference<Background>> backgrounds = new ArrayList<>();
    private static final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    private AsteraScreen() {
    }

    /** The colors of the theme were built. */
    public static void prepare(int windowWhite, int windowGray) {
        final boolean own = Theme.hasOwnServiceColors();
        white = windowWhite | 0xff000000;
        gray = windowGray | 0xff000000;
        active = own;
        if (!own) {
            return;
        }
        final boolean dark = AsteraGlassTint.isDark(windowWhite);
        if (prepared && preparedDark == dark) {
            return;
        }
        prepared = true;
        preparedDark = dark;
        shader = null;
        final int id = ++generation;
        Utilities.globalQueue.postRunnable(() -> {
            final Bitmap bitmap = create(dark);
            AndroidUtilities.runOnUIThread(() -> {
                if (bitmap == null || id != generation) {
                    return;
                }
                final BitmapShader ready = new BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
                final Matrix matrix = new Matrix();
                matrix.setScale(1f / SCALE, 1f / SCALE);
                ready.setLocalMatrix(matrix);
                shader = ready;
                for (int i = backgrounds.size() - 1; i >= 0; i--) {
                    final Background background = backgrounds.get(i).get();
                    if (background == null) {
                        backgrounds.remove(i);
                    } else {
                        background.invalidateSelf();
                    }
                }
            });
        });
    }

    private static Bitmap create(boolean dark) {
        try {
            if (AndroidUtilities.displaySize.x <= 0) {
                AndroidUtilities.checkDisplaySize(ApplicationLoader.applicationContext, null);
            }
            final int side = Math.min(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
            final int length = Math.max(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
            final int w = Math.max(180, Math.min(720, Math.round(side * SCALE)));
            final int h = Math.max(w, Math.min(1600, Math.round(length * SCALE)));
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(dark ? 0xff0b0b0d : 0xffeef1f6);
            light(canvas, w * 0.12f, h * 0.10f, w * 0.95f, dark ? 0xff2e2e36 : 0xffd3dbe9);
            light(canvas, w * 0.98f, h * 0.46f, w * 0.85f, dark ? 0xff26262d : 0xffdcdff0);
            light(canvas, w * 0.18f, h * 0.90f, w * 0.95f, dark ? 0xff2a2a31 : 0xffd3dbe9);
            final Bitmap pattern = SvgHelper.getBitmap(R.raw.default_pattern, w, h, dark ? Color.WHITE : 0xff4f6079, 1f, SvgHelper.ScaleMode.ByWidth);
            if (pattern != null) {
                final Paint patternPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
                patternPaint.setAlpha(dark ? 17 : 27);
                // shorter than a long screen: goes on mirrored
                patternPaint.setShader(new BitmapShader(pattern, Shader.TileMode.CLAMP, Shader.TileMode.MIRROR));
                canvas.drawRect(0, 0, w, h, patternPaint);
            }
            return bitmap;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static void light(Canvas canvas, float x, float y, float radius, int color) {
        final Paint light = new Paint(Paint.DITHER_FLAG);
        light.setShader(new RadialGradient(x, y, radius, color, color & 0x00ffffff, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), light);
    }

    /** Whether the cards of the lists are glass: an AsteraGram theme, whatever color the screen has. */
    public static boolean isActive() {
        return active;
    }

    /** Whether the color is a screen's own in the current AsteraGram theme (not a dialog's, nor the profile's colors). */
    public static boolean isScreenColor(int color) {
        if (!active) {
            return false;
        }
        color |= 0xff000000;
        return color == white || color == gray;
    }

    /** Whether a screen of this color is drawn with the pattern now. */
    public static boolean matches(int color) {
        return shader != null && isScreenColor(color);
    }

    /** Draws a part of the screen: the picture starts at originX, originY of the canvas. After {@link #matches}. */
    public static void draw(Canvas canvas, float left, float top, float right, float bottom, float originX, float originY, float alpha) {
        final BitmapShader current = shader;
        if (current == null || right <= left || bottom <= top || alpha <= 0f) {
            return;
        }
        paint.setShader(current);
        paint.setAlpha(Math.round(255 * Math.min(1f, alpha)));
        canvas.save();
        canvas.translate(originX, originY);
        canvas.drawRect(left - originX, top - originY, right - originX, bottom - originY, paint);
        canvas.restore();
    }

    /** The background of a list drawn by itself, going on from the screen's. False: a plain color is to be drawn. */
    public static boolean drawBehind(Canvas canvas, View view, int color, float left, float top, float right, float bottom) {
        if (!matches(color)) {
            return false;
        }
        float x = 0, y = 0;
        View v = view;
        while (!(v.getBackground() instanceof Background)) {
            x += v.getX();
            y += v.getY();
            final ViewParent parent = v.getParent();
            if (!(parent instanceof View)) {
                break;
            }
            v = (View) parent;
            x -= v.getScrollX();
            y -= v.getScrollY();
        }
        draw(canvas, left, top, right, bottom, -x, -y, 1f);
        return true;
    }

    /** Gives a screen with the gray background of the settings the pattern, its plain header too: no solid strip over it. */
    public static void install(View view, View header) {
        if (view == null || view.getBackground() == null || view.getBackground().getClass() != ColorDrawable.class) {
            return;
        }
        final int color = ((ColorDrawable) view.getBackground()).getColor();
        if (Color.alpha(color) == 255 && color == (Theme.getColor(Theme.key_windowBackgroundGray) | 0xff000000)) {
            view.setBackground(new Background(color));
            if (header != null && header.getBackground() != null && header.getBackground().getClass() == ColorDrawable.class) {
                final int headerColor = ((ColorDrawable) header.getBackground()).getColor();
                if (Color.alpha(headerColor) == 255 && isScreenColor(headerColor)) {
                    header.setBackground(new Background(headerColor));
                }
            }
        }
    }

    /** A plain color which is drawn as the pattern while it is the color of an AsteraGram theme. */
    public static final class Background extends ColorDrawable {

        public Background(int color) {
            super(color);
            for (int i = backgrounds.size() - 1; i >= 0; i--) {
                if (backgrounds.get(i).get() == null) {
                    backgrounds.remove(i);
                }
            }
            backgrounds.add(new WeakReference<>(this));
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (getAlpha() == 255 && matches(getColor())) {
                AsteraScreen.draw(canvas, getBounds().left, getBounds().top, getBounds().right, getBounds().bottom, 0, 0, 1f);
            } else {
                super.draw(canvas);
            }
        }
    }

    /** Changes when the picture is ready, for what caches the screen's color. */
    public static int getGeneration() {
        return shader == null ? 0 : generation;
    }
}
