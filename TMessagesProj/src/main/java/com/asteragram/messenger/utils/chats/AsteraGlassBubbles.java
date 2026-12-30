package com.asteragram.messenger.utils.chats;

import androidx.core.graphics.ColorUtils;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.asteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatBackgroundDrawable;
import org.telegram.ui.Components.SizeNotifierFrameLayout;
import org.telegram.utils.wallpaper.drawable.MotionBackgroundDrawable;

import java.util.Arrays;

/**
 * AsteraGram: the message bubbles of a chat made of liquid glass.
 *
 * <p>The wallpaper is kept as a small, slightly blurred picture; a bubble is its usual path painted with a shader that
 * takes the wallpaper from under it, bends it at the edges and tints it with the color of the bubble. There is no layer
 * and no capture per message, so a scroll costs one path per visible bubble, as the gradient bubbles do.
 *
 * <p>The glass is as clear as the text allows. Under a light text the bright parts of the wallpaper are held back, under a
 * dark one the dark parts; only when that is not enough the color of the bubble gets thicker.
 */
public final class AsteraGlassBubbles {

    /** The longest side of the picture of the wallpaper. */
    private static final float SNAPSHOT_SIDE = 1100f;
    private static final int BLUR_RADIUS = 1;
    private static final long BLEND_MS = 220;
    /** An image of a wallpaper fades in: the picture is taken again after it. */
    private static final long RECHECK_MS = 600;

    private static final float MIN_TINT = 0.14f;
    private static final float MIN_TINT_OUT = 0.30f;
    private static final float MAX_TINT = 0.94f;
    private static final float SECONDARY_ALPHA = 0.72f;

    private final SizeNotifierFrameLayout content;
    private final ViewGroup list;
    private final @Nullable Theme.ResourcesProvider resourcesProvider;

    /** The picture of the wallpaper: what it was taken from, and its place. */
    private static final class Snapshot {
        Bitmap bitmap;
        float scale;
        int[] key;
        int width, height;
        // the dark and the light parts of the wallpaper
        int dark, light;
    }

    // the last wallpaper is shared: the next chat with it opens with its glass ready
    private static Snapshot lastSnapshot;

    private @Nullable Snapshot snapshot;
    private @Nullable Drawable wallpaper;
    private boolean tiled;
    private final Rect wallpaperBounds = new Rect();

    private @Nullable Bitmap blendFrom;
    private @Nullable Bitmap blended;
    private long blendStart;
    private boolean recheckScheduled;

    private float listX, listY;
    private boolean wasActive;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix rimMatrix = new Matrix();
    // a bright edge on a dark glass; on a light one a bright edge would be lost over a white wallpaper, so it is black
    private final Shader rimOnDark = rim(255, 0xE1, 0x2A, 0x18, 0x96);
    private final Shader rimOnLight = rim(0, 0xEB, 0xCD, 0xCD, 0xFF);

    private @Nullable Lens lens;
    private boolean lensFailed;

    public AsteraGlassBubbles(@NonNull SizeNotifierFrameLayout content, @NonNull ViewGroup list, @Nullable Theme.ResourcesProvider resourcesProvider) {
        this.content = content;
        this.list = list;
        this.resourcesProvider = resourcesProvider;

        outlinePaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStyle(Paint.Style.STROKE);

        list.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            private ViewTreeObserver observer;

            @Override
            public void onViewAttachedToWindow(@NonNull View v) {
                observer = v.getViewTreeObserver();
                observer.addOnPreDrawListener(preDrawListener);
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                if (observer != null && observer.isAlive()) {
                    observer.removeOnPreDrawListener(preDrawListener);
                }
                v.getViewTreeObserver().removeOnPreDrawListener(preDrawListener);
                observer = null;
                AndroidUtilities.cancelRunOnUIThread(recheck);
                recheckScheduled = false;
            }
        });
    }

    private static Shader rim(int c, int top, int upper, int lower, int bottom) {
        return new LinearGradient(0, 0, 1, 1, new int[] {
            Color.argb(top, c, c, c), Color.argb(upper, c, c, c),
            Color.argb(lower, c, c, c), Color.argb(bottom, c, c, c)
        }, new float[] {0f, 0.4f, 0.65f, 1f}, Shader.TileMode.CLAMP);
    }

    public boolean isActive() {
        return snapshot != null && ExteraConfig.getGlassMessages();
    }

    /** The glass is of the messages of the chat only, not of their copies in menus and previews. */
    public boolean isListOf(View cell) {
        return cell.getParent() == list;
    }

    /** From the pixels of a sibling or a child of the chat to the ones of its wallpaper. */
    public float contentX(View view) {
        return view.getX() - (content.backgroundView != null ? content.backgroundView.getX() : 0);
    }

    public float contentY(View view) {
        return view.getY() - (content.backgroundView != null ? content.backgroundView.getY() : 0);
    }

    public float listX() {
        return contentX(list);
    }

    public float listY() {
        return contentY(list);
    }

    private final ViewTreeObserver.OnPreDrawListener preDrawListener = this::onPreDraw;

    private boolean onPreDraw() {
        checkActive();
        if (!isActive()) {
            return true;
        }
        final float x = listX(), y = listY();
        if (listX != x || listY != y) {
            // the list moves as a whole, e.g. with the keyboard, and what is under its bubbles changes
            listX = x;
            listY = y;
            list.invalidate();
        }
        if (blendFrom != null) {
            updateBlend();
            list.invalidate();
        }
        return true;
    }

    /** The bubbles are drawn by the list with the glass, and by the messages themselves without it. */
    private void checkActive() {
        final boolean active = isActive();
        if (wasActive != active) {
            wasActive = active;
            for (int i = 0; i < list.getChildCount(); i++) {
                list.getChildAt(i).invalidate();
            }
            list.invalidate();
        }
    }

    /* Wallpaper */

    /** The wallpaper has just been drawn, its bounds are the ones on the screen. */
    public void onWallpaperDrawn(@Nullable Drawable drawable) {
        if (!ExteraConfig.getGlassMessages()) {
            snapshot = null;
            blendFrom = blended = null;
            checkActive();
            return;
        }
        if (drawable == null) {
            return;
        }
        final Rect bounds = drawable.getBounds();
        if (wallpaper != drawable || !wallpaperBounds.equals(bounds)) {
            wallpaper = drawable;
            wallpaperBounds.set(bounds);
            tiled = drawable instanceof BitmapDrawable && ((BitmapDrawable) drawable).getTileModeX() == Shader.TileMode.REPEAT;
            list.invalidate();
        }
        updateSnapshot(false);
    }

    private final Runnable recheck = () -> {
        recheckScheduled = false;
        updateSnapshot(true);
    };

    private void updateSnapshot(boolean force) {
        final Drawable drawable = wallpaper;
        if (drawable == null || wallpaperBounds.isEmpty()) {
            return;
        }
        final Drawable source = drawable instanceof ChatBackgroundDrawable ? ((ChatBackgroundDrawable) drawable).getDrawable(false) : drawable;
        if (source instanceof MotionBackgroundDrawable && ((MotionBackgroundDrawable) source).getPosAnimationProgress() < 1f
                && snapshot != null && snapshot.width == wallpaperBounds.width() && snapshot.height == wallpaperBounds.height()) {
            // the gradient turns: the glass follows it once it stops
            return;
        }
        final int[] key = keyOf(drawable, source);
        if (!force) {
            if (snapshot != null && Arrays.equals(snapshot.key, key)) {
                return;
            }
            if (lastSnapshot != null && Arrays.equals(lastSnapshot.key, key)) {
                setSnapshot(lastSnapshot);
                return;
            }
        }
        final Snapshot next = capture(drawable, key);
        if (next == null) {
            return;
        }
        lastSnapshot = next;
        setSnapshot(next);
        if (!force && !recheckScheduled && !(source instanceof MotionBackgroundDrawable) && !(source instanceof ColorDrawable)) {
            recheckScheduled = true;
            AndroidUtilities.runOnUIThread(recheck, RECHECK_MS);
        }
    }

    private void setSnapshot(Snapshot next) {
        if (snapshot != null && snapshot != next && snapshot.bitmap.getWidth() == next.bitmap.getWidth() && snapshot.bitmap.getHeight() == next.bitmap.getHeight()) {
            blendFrom = blended = snapshot.bitmap;
            blendStart = SystemClock.uptimeMillis();
        } else {
            blendFrom = blended = null;
        }
        snapshot = next;
        tints.clear();
        checkActive();
        list.invalidate();
    }

    private int[] keyOf(Drawable drawable, @Nullable Drawable source) {
        int state = 0, pattern = 0, extra = 0;
        if (source instanceof MotionBackgroundDrawable) {
            final MotionBackgroundDrawable motion = (MotionBackgroundDrawable) source;
            state = motion.getBitmap() != null ? motion.getBitmap().getGenerationId() : 0;
            pattern = System.identityHashCode(motion.getPatternBitmap());
            extra = motion.getIntensity();
        } else if (source instanceof ColorDrawable) {
            state = ((ColorDrawable) source).getColor();
        } else if (source instanceof BitmapDrawable && ((BitmapDrawable) source).getBitmap() != null) {
            state = ((BitmapDrawable) source).getBitmap().getGenerationId();
        }
        return new int[] {
            System.identityHashCode(drawable), System.identityHashCode(source), state, pattern, extra,
            wallpaperBounds.width(), wallpaperBounds.height()
        };
    }

    private @Nullable Snapshot capture(Drawable drawable, int[] key) {
        final float tileScale = tiled ? 2.0f / AndroidUtilities.density : 1f;
        final float width = wallpaperBounds.width() * tileScale, height = wallpaperBounds.height() * tileScale;
        final float scale = Math.max(1f, Math.max(width, height) / SNAPSHOT_SIDE);
        final int w = (int) Math.ceil(width / scale), h = (int) Math.ceil(height / scale);
        if (w <= 0 || h <= 0 || w > 4096 || h > 4096) {
            return null;
        }
        try {
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.BLACK);
            canvas.scale(tileScale / scale, tileScale / scale);
            canvas.translate(-wallpaperBounds.left, -wallpaperBounds.top);
            drawable.setAlpha(255);
            drawable.draw(canvas);
            bitmap.setHasAlpha(false);
            if (!(drawable instanceof ColorDrawable)) {
                Utilities.stackBlurBitmap(bitmap, BLUR_RADIUS);
            }

            final Snapshot result = new Snapshot();
            result.bitmap = bitmap;
            result.scale = scale;
            result.key = key;
            result.width = wallpaperBounds.width();
            result.height = wallpaperBounds.height();
            findExtremes(result);
            return result;
        } catch (Throwable e) {
            // e.g. a picture that lives in the memory of the GPU only: the bubbles stay as they are
            FileLog.e(e);
            return null;
        }
    }

    private static void findExtremes(Snapshot s) {
        final Bitmap small = Bitmap.createScaledBitmap(s.bitmap, 24, 40, true);
        final int[] pixels = new int[24 * 40];
        small.getPixels(pixels, 0, 24, 0, 0, 24, 40);
        final long[] sorted = new long[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            sorted[i] = ((long) (luminance(pixels[i]) * 1_000_000) << 24) | (pixels[i] & 0xFFFFFFL);
        }
        Arrays.sort(sorted);
        s.dark = 0xFF000000 | (int) (sorted[sorted.length / 20] & 0xFFFFFF);
        s.light = 0xFF000000 | (int) (sorted[sorted.length - 1 - sorted.length / 20] & 0xFFFFFF);
        if (small != s.bitmap) {
            small.recycle();
        }
    }

    /* Tint */

    private static final class Tint {
        /** How much of the bubble's color is in the glass. */
        float alpha;
        /** How much the parts of the wallpaper that would swallow the text are held back: the bright ones over 0, the dark ones under 0. */
        float dim;
        /** The alpha of a plain fill, for the phones without the shader. */
        float plainAlpha;
        boolean light;
    }

    private final SparseArray<Tint> tints = new SparseArray<>();

    private int color(int key) {
        return resourcesProvider != null ? resourcesProvider.getColor(key) : Theme.getColor(key);
    }

    /** The time and the counters over the glass are the text itself, only quieter: a gray would be lost over a wallpaper. */
    public int secondaryTextColor(boolean out) {
        return ColorUtils.setAlphaComponent(color(out ? Theme.key_chat_messageTextOut : Theme.key_chat_messageTextIn), Math.round(255 * SECONDARY_ALPHA));
    }

    private Tint tint(int[] bubble, boolean out) {
        final Snapshot s = snapshot;
        final int text = color(out ? Theme.key_chat_messageTextOut : Theme.key_chat_messageTextIn);
        final int link = color(out ? Theme.key_chat_messageLinkOut : Theme.key_chat_messageLinkIn);
        final int key = Arrays.hashCode(new int[] {Arrays.hashCode(bubble), text, link, out ? 1 : 0, s.dark, s.light});
        Tint tint = tints.get(key);
        if (tint != null) {
            return tint;
        }
        if (tints.size() > 64) {
            tints.clear();
        }
        tint = new Tint();
        tint.light = luminance(text) < 0.4;
        tint.alpha = MAX_TINT;
        final float side = tint.light ? -1f : 1f;
        // the clearest glass the text reads on: first the wallpaper is held back, then the color gets thicker
        search:
        for (float alpha = out ? MIN_TINT_OUT : MIN_TINT; alpha < MAX_TINT; alpha += 0.03f) {
            for (int step = 0; step <= 12; step++) {
                if (isReadable(text, link, bubble, alpha, side * step * 0.1f)) {
                    tint.alpha = alpha;
                    tint.dim = side * step * 0.1f;
                    break search;
                }
            }
        }
        tint.plainAlpha = out ? MIN_TINT_OUT : MIN_TINT;
        while (tint.plainAlpha < MAX_TINT && !isReadable(text, link, bubble, tint.plainAlpha, 0)) {
            tint.plainAlpha += 0.03f;
        }
        tints.put(key, tint);
        return tint;
    }

    /** Whether the text, its links and the time read over the glass at both ends of the wallpaper. */
    private boolean isReadable(int text, int link, int[] bubble, float alpha, float dim) {
        for (int c : bubble) {
            if (c == 0) {
                continue;
            }
            final int plain = 0xFF000000 | c;
            final float neededText = Math.min(4.6f, 0.9f * contrast(over(text, plain), plain));
            final float neededLink = Math.min(3f, 0.8f * contrast(over(link, plain), plain));
            for (int a = 0; a < 2; a++) {
                final int glass = mix(held(a == 0 ? snapshot.dark : snapshot.light, dim), plain, alpha);
                if (contrast(over(text, glass), glass) < neededText || contrast(over(link, glass), glass) < neededLink) {
                    return false;
                }
                if (contrast(mix(glass, 0xFF000000 | text, SECONDARY_ALPHA), glass) < Math.min(2.9f, 0.6f * neededText)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The same as the shader does to the wallpaper under the text. */
    private static int held(int color, float dim) {
        float r = Color.red(color) / 255f, g = Color.green(color) / 255f, b = Color.blue(color) / 255f;
        final float luma = 0.299f * r + 0.587f * g + 0.114f * b;
        if (dim > 0) {
            final float k = 1f / (1f + dim * luma);
            r *= k;
            g *= k;
            b *= k;
        } else if (dim < 0) {
            final float k = 1f / (1f - dim * (1f - luma));
            r = 1f - (1f - r) * k;
            g = 1f - (1f - g) * k;
            b = 1f - (1f - b) * k;
        }
        return Color.rgb(Math.round(r * 255), Math.round(g * 255), Math.round(b * 255));
    }

    private static int over(int color, int background) {
        return mix(background, 0xFF000000 | color, Color.alpha(color) / 255f);
    }

    private static int mix(int from, int to, float t) {
        return Color.rgb(
            Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t),
            Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t),
            Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t)
        );
    }

    private static float contrast(int a, int b) {
        final double la = luminance(a), lb = luminance(b);
        return (float) ((Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05));
    }

    private static double luminance(int color) {
        return 0.2126 * linear(Color.red(color)) + 0.7152 * linear(Color.green(color)) + 0.0722 * linear(Color.blue(color));
    }

    private static double linear(int channel) {
        final double c = channel / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /* Drawing */

    /**
     * @param path     the outline of the bubble with its tail
     * @param body     the bubble without the tail
     * @param radii    of the left top, right top, right bottom, left bottom corners
     * @param colors   the color of the bubble, or the colors of its gradient
     * @param gradient of an outgoing bubble, its matrix is set
     * @param offsetX  from the pixels of the canvas to the ones of the wallpaper's view
     */
    public void draw(@NonNull Canvas canvas, @NonNull Path path, @NonNull RectF body, @NonNull float[] radii, boolean out, int[] colors, @Nullable Shader gradient, int alpha, float offsetX, float offsetY) {
        final Snapshot s = snapshot;
        if (s == null || alpha <= 0) {
            return;
        }
        final Tint tint = tint(colors, out);

        // a soft shadow, the glass covers its inner half
        outlinePaint.setStrokeWidth(AndroidUtilities.dpf2(tint.light ? 4.5f : 3.2f));
        outlinePaint.setColor(Color.argb(Math.round(10 * alpha / 255f), 0, 0, 0));
        canvas.drawPath(path, outlinePaint);
        outlinePaint.setStrokeWidth(AndroidUtilities.dpf2(tint.light ? 2.6f : 1.6f));
        outlinePaint.setColor(Color.argb(Math.round((tint.light ? 22 : 16) * alpha / 255f), 0, 0, 0));
        canvas.drawPath(path, outlinePaint);

        boolean drawn = false;
        if (Build.VERSION.SDK_INT >= 33 && !lensFailed && canvas.isHardwareAccelerated()
                && SharedConfig.getDevicePerformanceClass() != SharedConfig.PERFORMANCE_CLASS_LOW && !LiteMode.isPowerSaverApplied()) {
            try {
                if (lens == null) {
                    lens = new Lens();
                }
                final float left = tiled ? 0 : wallpaperBounds.left, top = tiled ? 0 : wallpaperBounds.top;
                lens.draw(canvas, path, body, radii, colors[0], gradient, tint, alpha, offsetX - left, offsetY - top, blended != null ? blended : s.bitmap, s.scale);
                drawn = true;
            } catch (Throwable e) {
                FileLog.e(e);
                lensFailed = true;
            }
        }
        if (!drawn) {
            // a plain translucent bubble over the wallpaper itself
            fillPaint.setShader(gradient);
            fillPaint.setColor(0xFF000000 | colors[0]);
            fillPaint.setAlpha(Math.round(alpha * tint.plainAlpha));
            canvas.drawPath(path, fillPaint);
        }

        final Shader rim = tint.light ? rimOnLight : rimOnDark;
        rimMatrix.setScale(Math.max(1, body.width()) * 0.5f, Math.max(1, body.height()));
        rimMatrix.postTranslate(body.left + body.width() * 0.25f, body.top);
        rim.setLocalMatrix(rimMatrix);
        rimPaint.setShader(rim);
        rimPaint.setStrokeWidth(AndroidUtilities.dpf2(tint.light ? 1.1f : 1f));
        rimPaint.setAlpha(alpha);
        canvas.drawPath(path, rimPaint);
    }

    /** Once a frame: the picture between the old wallpaper and the new one. */
    private void updateBlend() {
        final Snapshot s = snapshot;
        final float progress = (SystemClock.uptimeMillis() - blendStart) / (float) BLEND_MS;
        if (s == null || progress >= 1f) {
            blendFrom = null;
            blended = null;
            return;
        }
        final Bitmap mixed = Bitmap.createBitmap(s.bitmap.getWidth(), s.bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(mixed);
        canvas.drawBitmap(blendFrom, 0, 0, null);
        blendPaint.setAlpha(Math.round(255 * progress));
        canvas.drawBitmap(s.bitmap, 0, 0, blendPaint);
        mixed.setHasAlpha(false);
        blended = mixed;
    }

    private final Paint blendPaint = new Paint();

    @RequiresApi(33)
    private static final class Lens {
        private static String code;

        private final RuntimeShader shader;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final Shader noGradient = new LinearGradient(0, 0, 1, 0, 0xFFFFFFFF, 0xFFFFFFFF, Shader.TileMode.CLAMP);

        private Bitmap wallpaperBitmap;
        private boolean hasGradient;

        Lens() {
            if (code == null) {
                code = AndroidUtilities.readRes(R.raw.astera_glass_bubble);
            }
            shader = new RuntimeShader(code);
            shader.setInputShader("tint", noGradient);
            shader.setFloatUniform("depth", AndroidUtilities.dpf2(15));
            shader.setFloatUniform("power", AndroidUtilities.dpf2(34));
            shader.setFloatUniform("dispersion", AndroidUtilities.dpf2(3.4f));
            shader.setFloatUniform("frost", AndroidUtilities.dpf2(1.1f));
        }

        void draw(Canvas canvas, Path path, RectF body, float[] radii, int color, @Nullable Shader gradient, Tint tint, int alpha, float originX, float originY, Bitmap bitmap, float scale) {
            if (wallpaperBitmap != bitmap) {
                wallpaperBitmap = bitmap;
                final BitmapShader wallpaper = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                wallpaper.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
                matrix.setScale(scale, scale);
                wallpaper.setLocalMatrix(matrix);
                shader.setInputShader("img", wallpaper);
            }
            if (gradient != null) {
                // the input keeps the matrix it was set with
                shader.setInputShader("tint", gradient);
                shader.setFloatUniform("solid", 0, 0, 0, 0);
                hasGradient = true;
            } else {
                if (hasGradient) {
                    shader.setInputShader("tint", noGradient);
                    hasGradient = false;
                }
                shader.setFloatUniform("solid", Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f, 1f);
            }
            shader.setFloatUniform("body", body.left, body.top, body.right, body.bottom);
            shader.setFloatUniform("radii", radii[0], radii[1], radii[2], radii[3]);
            shader.setFloatUniform("origin", originX, originY);
            shader.setFloatUniform("tintAlpha", tint.alpha);
            shader.setFloatUniform("dim", tint.dim);
            shader.setFloatUniform("shade", tint.light ? 0.12f : 0f);
            shader.setFloatUniform("glow", tint.light ? 0.30f : 0.42f);
            paint.setShader(shader);
            paint.setAlpha(alpha);
            canvas.drawPath(path, paint);
        }
    }
}
