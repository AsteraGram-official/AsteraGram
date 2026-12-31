/*

 AsteraGram: the background of the screens in the AsteraGram themes: one black and white (white and black) transition,
 the same everywhere, for the glass to show.

*/

package com.asteragram.messenger.utils.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBarLayout;
import org.telegram.ui.ActionBar.Theme;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Random;

/**
 * One picture for all the screens, made once per theme in the background at half the resolution. It is the same mesh of
 * four lights as the wallpaper of the chats, see {@link #wallpaper}. The picture is tied to the screen, not to the
 * content: the lists scroll over it, and nothing of it is computed while they do.
 * <p>
 * Telegram fills with the color of the screen everywhere: the root, the rows, the headers. Over a picture each of them is a
 * black patch, so they are taken over by a {@link Surface}, which knows what it lies on and leaves the picture to be seen.
 */
public final class AsteraScreen {

    private static final float SCALE = 0.5f;

    // at the top right, at the left above the middle, at the bottom left, at the right below the middle
    private static final int[] DARK = { 0xff4a4a4a, 0xff0b0b0b, 0xff383838, 0xff040404 };
    private static final int[] LIGHT = { 0xffffffff, 0xffc4c4c4, 0xffffffff, 0xffb0b0b0 };
    private static final float[] LIGHTS_X = { 0.80f, 0.35f, 0.20f, 0.65f };
    private static final float[] LIGHTS_Y = { 0.10f, 0.25f, 0.90f, 0.75f };

    private static volatile boolean active;
    private static volatile int white, gray, section;
    private static volatile Bitmap picture;
    private static volatile BitmapShader shader;
    private static int generation;
    private static boolean preparedDark, prepared;

    private static final ArrayList<WeakReference<Background>> backgrounds = new ArrayList<>();
    private static final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final Paint rowPaint = new Paint();

    private AsteraScreen() {
    }

    /** The four colors of the wallpaper of the chats: the same picture as behind the screens. */
    public static int[] wallpaper(boolean dark) {
        return dark ? DARK : LIGHT;
    }

    /** The colors of the theme were built. */
    public static void prepare(int windowWhite, int windowGray, int sectionGray) {
        final boolean own = Theme.hasOwnServiceColors();
        white = windowWhite | 0xff000000;
        gray = windowGray | 0xff000000;
        section = sectionGray | 0xff000000;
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
        picture = null;
        final int id = ++generation;
        Utilities.globalQueue.postRunnable(() -> {
            final Bitmap bitmap = create(dark ? DARK : LIGHT);
            AndroidUtilities.runOnUIThread(() -> {
                if (bitmap == null || id != generation) {
                    return;
                }
                picture = bitmap;
                shader = createShader(0, 0, 1f);
                for (int i = backgrounds.size() - 1; i >= 0; i--) {
                    final Background background = backgrounds.get(i).get();
                    if (background == null) {
                        backgrounds.remove(i);
                    } else {
                        invalidate(background.getView());
                    }
                }
            });
        });
    }

    private static void invalidate(View view) {
        if (view == null) {
            return;
        }
        view.invalidate();
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                invalidate(group.getChildAt(i));
            }
        }
    }

    /** The mesh of Utilities.generateGradient, in floats and with a little noise: 8 bits of gray have visible steps. */
    private static Bitmap create(int[] colors) {
        try {
            if (AndroidUtilities.displaySize.x <= 0) {
                AndroidUtilities.checkDisplaySize(ApplicationLoader.applicationContext, null);
            }
            final int side = Math.min(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
            final int length = Math.max(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
            final int w = Math.max(180, Math.min(540, Math.round(side * SCALE)));
            final int h = Math.max(w, Math.min(1300, Math.round(w * (length / (float) Math.max(1, side)))));
            // the wallpaper is a 60 x 80 picture which fills the screen, cut at the sides
            final float scale = Math.max(w / 60f, h / 80f);
            final float left = (w - 60 * scale) / 2f, top = (h - 80 * scale) / 2f;
            final float[] values = new float[4];
            for (int i = 0; i < 4; i++) {
                values[i] = Color.red(colors[i]);
            }
            final Random random = new Random(1);
            final int[] line = new int[w];
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < h; y++) {
                final float cy = (y - top) / scale / 80f - 0.5f;
                for (int x = 0; x < w; x++) {
                    final float cx = (x - left) / scale / 60f - 0.5f;
                    final float theta = (cx * cx + cy * cy) * 0.35f * 0.35f * 6.4f;
                    // the angle is under 0.4: two members of the series are enough
                    final float sin = theta - theta * theta * theta / 6f, cos = 1f - theta * theta / 2f;
                    final float px = Utilities.clamp01(0.5f + cx * cos - cy * sin), py = Utilities.clamp01(0.5f + cx * sin + cy * cos);
                    float sum = 0, value = 0;
                    for (int i = 0; i < 4; i++) {
                        final float dx = px - LIGHTS_X[i], dy = py - LIGHTS_Y[i];
                        float d = Math.max(0f, 0.9f - (float) Math.sqrt(dx * dx + dy * dy));
                        d *= d;
                        d *= d;
                        sum += d;
                        value += d * values[i];
                    }
                    final int v = Math.max(0, Math.min(255, (int) (value / sum + random.nextFloat())));
                    line[x] = 0xff000000 | v << 16 | v << 8 | v;
                }
                bitmap.setPixels(line, 0, w, 0, y, w, 1);
            }
            return bitmap;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static BitmapShader createShader(float originX, float originY, float scale) {
        final Bitmap bitmap = picture;
        if (bitmap == null) {
            return null;
        }
        final BitmapShader result = new BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
        final Matrix matrix = new Matrix();
        final float side = Math.min(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
        final float size = side > 0 ? side / bitmap.getWidth() : 1f / SCALE;
        matrix.setScale(size, size);
        matrix.postTranslate(originX, originY);
        matrix.postScale(scale, scale);
        result.setLocalMatrix(matrix);
        return result;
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
        return color == white || color == gray
            // going from one screen to the other
            || between(Color.red(color), Color.red(white), Color.red(gray))
                && between(Color.green(color), Color.green(white), Color.green(gray))
                && between(Color.blue(color), Color.blue(white), Color.blue(gray));
    }

    /** The strips with the titles of the sections, in the lists of search and of people: they may be a little transparent. */
    private static boolean isSectionColor(int color) {
        return active && Color.alpha(color) >= 0xf0 && (color | 0xff000000) == section && section != white && section != gray;
    }

    private static boolean between(int value, int a, int b) {
        return value >= Math.min(a, b) && value <= Math.max(a, b);
    }

    /** Whether a screen of this color is drawn with the picture now. */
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

    /** The fill of the glass cards in the place of the solid color of a card, for what paints a card by itself. */
    public static int cardColor(int color) {
        return isScreenColor(color) ? AsteraGlassTint.isDark(color) ? 0x17FFFFFF : 0xA6FFFFFF : color;
    }

    /** {@code paint.setColor(color)} for a paint which fills with the color of the screen, over a canvas of the whole screen. */
    public static void fill(Paint paint, int color) {
        paint.setColor(color);
        final BitmapShader current = matches(color) ? shader : null;
        if (paint.getShader() != current) {
            paint.setShader(current);
        }
    }

    /**
     * The picture as an overlay which fades: {@code gradient} gives the alpha. It starts at originX, originY, then all is
     * scaled. Null: the color is not of the screen, or no picture yet.
     */
    @Nullable
    public static Shader fade(int color, Shader gradient, float originX, float originY, float scale) {
        if (!matches(color)) {
            return null;
        }
        final BitmapShader content = createShader(originX, originY, scale);
        return content == null ? null : new ComposeShader(content, gradient, PorterDuff.Mode.DST_IN);
    }

    // where a view lies
    private static float placeX, placeY;
    private static boolean placeRooted, placeScrolled, placeCards, placeGray;

    private static void place(View view) {
        placeX = placeY = 0;
        placeRooted = placeScrolled = placeCards = placeGray = false;
        View v = view;
        while (true) {
            // without the translations: they are of the animations, where a screen moves with its background
            placeX += v.getLeft();
            placeY += v.getTop();
            final ViewParent parent = v.getParent();
            if (!(parent instanceof View)) {
                return;
            }
            v = (View) parent;
            if (v instanceof ActionBarLayout.LayoutContainer) {
                if (!placeRooted) {
                    // a header beside the screen
                    final ViewGroup container = (ViewGroup) v;
                    for (int i = 0; i < container.getChildCount() && !placeRooted; i++) {
                        placeRooted = isRoot(container.getChildAt(i));
                    }
                }
                return;
            }
            if (!placeRooted) {
                if (v instanceof RecyclerView || v instanceof ScrollView || v instanceof NestedScrollView || v instanceof HorizontalScrollView) {
                    placeScrolled = true;
                    placeCards |= v instanceof org.telegram.ui.Components.RecyclerListView && ((org.telegram.ui.Components.RecyclerListView) v).hasSections()
                        || v instanceof org.telegram.ui.Components.SectionsScrollView;
                }
                if (v.getTag(R.id.astera_screen_root) == PAINTED_BY_LIST) {
                    // the list paints the picture, not this view: what scrolls elsewhere in it has nothing behind
                    placeRooted = !placeScrolled;
                    placeGray = true;
                } else if (isRoot(v)) {
                    placeRooted = true;
                    placeGray = !(v.getBackground() instanceof Background) || (((Background) v.getBackground()).getColor() | 0xff000000) == gray;
                }
            }
        }
    }

    private static boolean isRoot(View view) {
        return view.getBackground() instanceof Background || view.getTag(R.id.astera_screen_root) != null;
    }

    /** A screen which draws its background itself, with {@link #draw}. */
    public static void setRoot(View view) {
        view.setTag(R.id.astera_screen_root, Boolean.TRUE);
    }

    // the tag of a screen with no background of its own, where a list paints the picture
    private static final Object PAINTED_BY_LIST = Boolean.FALSE;

    /**
     * Such a list is the screen for its rows, and their plain colors give way to the picture and to the cards. What lies
     * around the list, like a header, takes its part of the picture.
     */
    private static void setPaintedByList(View list) {
        if (list.getTag(R.id.astera_screen_root) == null) {
            setRoot(list);
        }
        View v = list;
        while (v.getParent() instanceof View) {
            if (v.getParent() instanceof ActionBarLayout.LayoutContainer) {
                if (v != list && !isRoot(v)) {
                    v.setTag(R.id.astera_screen_root, PAINTED_BY_LIST);
                }
                return;
            }
            v = (View) v.getParent();
        }
    }

    /** The background of a list drawn by itself, going on from the screen's. False: a plain color is to be drawn. */
    public static boolean drawBehind(Canvas canvas, View view, int color, float left, float top, float right, float bottom) {
        if (!matches(color)) {
            return false;
        }
        place(view);
        if (!placeRooted) {
            setPaintedByList(view);
        }
        if (!placeRooted || !placeScrolled) {
            draw(canvas, left, top, right, bottom, -placeX, -placeY, 1f);
        }
        return true;
    }

    private static View pinned;
    private static float pinnedX, pinnedY;

    /** A list draws the title of a section at a place of its own. {@link #endPinned} after it. */
    public static void beginPinned(View list, View header, float x, float y) {
        if (!active) {
            return;
        }
        adopt(header);
        place(list);
        if (placeRooted || list.getTag(R.id.astera_screen_root) != null) {
            pinned = header;
            pinnedX = placeX + x;
            pinnedY = placeY + y;
        }
    }

    public static void endPinned() {
        pinned = null;
    }

    /** Gives a screen the picture, its plain header and all its rows too: no solid patches over it. */
    public static void install(View view, View header) {
        if (view == null) {
            return;
        }
        // ThemeBind may have taken it over already
        if (view.getBackground() instanceof ColorDrawable && !(view.getBackground() instanceof Background)) {
            final int color = ((ColorDrawable) view.getBackground()).getColor();
            if (Color.alpha(color) == 255 && (color == Theme.getColor(Theme.key_windowBackgroundGray) || color == Theme.getColor(Theme.key_windowBackgroundWhite))) {
                view.setBackground(new Background(color));
            }
        }
        view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> adoptTree(v));
        adoptTree(view);
        if (header != null) {
            header.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> adoptTree(v));
            adoptTree(header);
        }
    }

    /** A screen that got its color from the layout, after {@link #install}: it is the picture too, and all in it stands on it. */
    public static void adoptRoot(View view) {
        final Drawable background = view.getBackground();
        if (active && background != null && background.getClass() == Surface.class) {
            view.setBackground(new Background(((Surface) background).getColor()));
        }
    }

    /** The plain color of a view becomes a {@link Surface}, if it is the color of the screen. */
    public static void adopt(View view) {
        if (!active || view == null) {
            return;
        }
        final Drawable background = view.getBackground();
        if (background == null || background.getClass() != ColorDrawable.class) {
            return;
        }
        final int color = ((ColorDrawable) background).getColor();
        if (background.getAlpha() == 255 && (Color.alpha(color) == 255 && isScreenColor(color) || isSectionColor(color))) {
            view.setBackground(new Surface(color));
        }
    }

    /** The same for a color under another drawable, like the shadow of a divider: its background, if it is not to change. */
    public static Drawable adoptLayer(Drawable background, Drawable.Callback owner) {
        if (!active || background == null || background.getClass() != ColorDrawable.class) {
            return background;
        }
        final int color = ((ColorDrawable) background).getColor();
        if (Color.alpha(color) != 255 || background.getAlpha() != 255 || !isScreenColor(color)) {
            return background;
        }
        final Surface surface = new Layer(color, (ColorDrawable) background);
        surface.setCallback(owner);
        return surface;
    }

    public static void adoptTree(View view) {
        if (!active) {
            return;
        }
        adopt(view);
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                adoptTree(group.getChildAt(i));
            }
        }
    }

    /**
     * A plain color which gives way to the picture of the screen while it is the color of an AsteraGram theme: over what
     * scrolls nothing is drawn, the screen is seen, or the glass of the card; over what doesn't, the part of the picture.
     */
    public static class Surface extends ColorDrawable {

        public Surface(int color) {
            super(color);
        }

        @Nullable
        View getView() {
            Callback callback = getCallback();
            while (callback instanceof Drawable) {
                callback = ((Drawable) callback).getCallback();
            }
            return callback instanceof View ? (View) callback : null;
        }

        final void drawPlain(Canvas canvas) {
            super.draw(canvas);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            final int color = getColor();
            final View view = getAlpha() == 255 && (Color.alpha(color) == 255 && matches(color) || shader != null && isSectionColor(color)) ? getView() : null;
            if (view == null) {
                super.draw(canvas);
                return;
            }
            if (view == pinned && view.getParent() == null) {
                // the title that stays over the list: what scrolls under it is not to be seen
                AsteraScreen.draw(canvas, getBounds().left, getBounds().top, getBounds().right, getBounds().bottom, -pinnedX, -pinnedY, 1f);
                return;
            }
            place(view);
            if (!placeRooted) {
                if (view.getTag(R.id.astera_screen_root) != null) {
                    // a list which is the background of its screen
                    setPaintedByList(view);
                    AsteraScreen.draw(canvas, getBounds().left, getBounds().top, getBounds().right, getBounds().bottom, -placeX, -placeY, 1f);
                    return;
                }
                if (view.getParent() instanceof ActionBarLayout.LayoutContainer && !(view instanceof org.telegram.ui.ActionBar.ActionBar)) {
                    // the screen itself, colored after it was made or when the theme changed
                    setRoot(view);
                    AsteraScreen.draw(canvas, getBounds().left, getBounds().top, getBounds().right, getBounds().bottom, -placeX, -placeY, 1f);
                    return;
                }
                super.draw(canvas);
            } else if (!placeScrolled) {
                AsteraScreen.draw(canvas, getBounds().left, getBounds().top, getBounds().right, getBounds().bottom, -placeX, -placeY, 1f);
            } else if (placeGray && !placeCards && gray != white && (color | 0xff000000) == white) {
                // the rows of the screens with no cards: the same glass, with no edges, or there would be one at every row
                rowPaint.setColor(AsteraGlassTint.isDark(color) ? 0x17FFFFFF : 0xA6FFFFFF);
                canvas.drawRect(getBounds(), rowPaint);
            }
        }
    }

    /** Stands for a color under another drawable. The original may be kept and recolored by its owner. */
    private static final class Layer extends Surface {

        private final ColorDrawable original;
        private final int first;
        private final boolean wasGray;

        Layer(int color, ColorDrawable original) {
            super(color);
            this.original = original;
            first = color;
            wasGray = (color | 0xff000000) == gray;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (getColor() == first && !isScreenColor(first)) {
                // the theme has changed since
                if (!active) {
                    original.setBounds(getBounds());
                    original.setAlpha(getAlpha());
                    original.draw(canvas);
                    return;
                }
                setColor(wasGray ? gray : white);
            }
            super.draw(canvas);
        }
    }

    /** The background of a whole screen. */
    public static final class Background extends Surface {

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
            final View view = getAlpha() == 255 && matches(getColor()) ? getView() : null;
            if (view != null) {
                place(view);
                AsteraScreen.draw(canvas, getBounds().left, getBounds().top, getBounds().right, getBounds().bottom, -placeX, -placeY, 1f);
            } else {
                drawPlain(canvas);
            }
        }
    }

    /** Changes when the picture is ready, for what caches the screen's color. */
    public static int getGeneration() {
        return shader == null ? 0 : generation;
    }
}
