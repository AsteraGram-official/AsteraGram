package com.asteragram.messenger.guilds.ui;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import org.telegram.ui.ActionBar.Theme;

import java.util.Locale;

/** Original four-color pixel art and a 5 by 7 pixel display alphabet. No bitmap or font dependencies. */
public final class GuildPixelView extends View {
    public static final int EMBLEM_COUNT = 10;
    private static final int TILE = 12;
    private static final int ADVANCE = 6;
    private static final int GLYPH_HEIGHT = 7;

    private static final class Emblem {
        final int[] palette;
        final String pixels;

        Emblem(int[] palette, String pixels) {
            this.palette = palette;
            this.pixels = pixels;
        }
    }

    private static final Emblem[] EMBLEMS = {
        // Comet
        new Emblem(new int[] {0xff142140, 0xff5e64df, 0xffa9d5ff, 0xfffff4a5},
                "............" +
                "........2..." +
                "...1...232.." +
                ".......2332." +
                "......23332." +
                ".....23332.." +
                "....23332..." +
                "...23332...." +
                "..23332.1..." +
                "..1312......" +
                ".11.1......." +
                "............"),
        // Flame
        new Emblem(new int[] {0xff321a35, 0xffe44c75, 0xffffa55a, 0xffffedab},
                "............" +
                "......2....." +
                ".....122...." +
                "...1.1232..." +
                "...212332..." +
                "..12333321.." +
                ".123323332.." +
                ".1232123332." +
                ".1221112332." +
                "..12111222.." +
                "...111111..." +
                "............"),
        // Crown
        new Emblem(new int[] {0xff29213e, 0xffcb914c, 0xffffd676, 0xfffff7c0},
                "............" +
                "............" +
                ".2...3...2.." +
                "123.232.321." +
                ".132233231.." +
                ".123333321.." +
                "..1232321..." +
                "..1222221..." +
                "..1313131..." +
                "..1222221..." +
                "............" +
                "............"),
        // Fox
        new Emblem(new int[] {0xff2b203d, 0xffe27867, 0xffffc086, 0xfffff1c4},
                "............" +
                ".1........1." +
                ".12......21." +
                ".132....231." +
                ".1322212231." +
                ".1222222221." +
                "..21222212.." +
                "..23322332.." +
                "...233332..." +
                "....3333...." +
                ".....11....." +
                "............"),
        // Frost
        new Emblem(new int[] {0xff19293d, 0xff409bd2, 0xff8cdfff, 0xffedffff},
                "............" +
                ".....2......" +
                "...2.3.2...." +
                "..2313132..." +
                "....232....." +
                ".233333332.." +
                "....232....." +
                "..2313132..." +
                "...2.3.2...." +
                ".....2......" +
                "............" +
                "............"),
        // Sprout
        new Emblem(new int[] {0xff163640, 0xff369a82, 0xff80dcab, 0xffd8ffbb},
                "............" +
                ".......331.." +
                "......3321.." +
                "..331.321..." +
                "..233132...." +
                "...2331....." +
                ".....2......" +
                "...1.2.1...." +
                "..1222221..." +
                "..1222221..." +
                "...11111...." +
                "............"),
        // Moon
        new Emblem(new int[] {0xff211d44, 0xff876bdc, 0xffc9a7ff, 0xffffe7a6},
                "............" +
                ".....222...." +
                "....232....." +
                "...232....3." +
                "..2331...323" +
                "..233....13." +
                "..233....1.." +
                "..2332..21.." +
                "...233332..." +
                "....2222...." +
                "............" +
                "............"),
        // Bolt
        new Emblem(new int[] {0xff292544, 0xffb88cec, 0xfffad26b, 0xffffffad},
                "............" +
                "......33...." +
                ".....332...." +
                "....332....." +
                "...332......" +
                "..333332...." +
                "...22332...." +
                ".....332...." +
                "....332....." +
                "....32......" +
                "...31......." +
                "............"),
        // Dragon
        new Emblem(new int[] {0xff1d263b, 0xffc4679d, 0xffee9db6, 0xffffeaac},
                "............" +
                "..2...2....." +
                "..22.22....." +
                ".222222111.." +
                ".2232223331." +
                ".222222111.." +
                "..222.....1." +
                "..2222...21." +
                "...2222221.." +
                "....22121..." +
                ".....111...." +
                "............"),
        // Gem
        new Emblem(new int[] {0xff172b3e, 0xff448dcf, 0xff78e1e8, 0xffecfff9},
                "............" +
                "............" +
                "...22222...." +
                "..2333322..." +
                ".233232322.." +
                ".232223221.." +
                ".122222221.." +
                "..1222221..." +
                "...12221...." +
                "....121....." +
                ".....1......" +
                "............")
    };

    private static long glyph(char ch) {
        switch (ch) {
            case '0': return 0x3a33ae62eL;
            case '1': return 0x11842108eL;
            case '2': return 0x3a211111fL;
            case '3': return 0x78217043eL;
            case '4': return 0x8ca97c42L;
            case '5': return 0x7e10f043eL;
            case '6': return 0x3a10f462eL;
            case '7': return 0x7c2222108L;
            case '8': return 0x3a317462eL;
            case '9': return 0x3a317842eL;
            case 'A': return 0x3a31fc631L;
            case 'B': return 0x7a31f463eL;
            case 'C': return 0x3a308422eL;
            case 'D': return 0x7a318c63eL;
            case 'E': return 0x7e10f421fL;
            case 'F': return 0x7e10f4210L;
            case 'G': return 0x3a30bc62fL;
            case 'H': return 0x4631fc631L;
            case 'I': return 0x38842108eL;
            case 'J': return 0x1c4214a4cL;
            case 'K': return 0x4654c5251L;
            case 'L': return 0x42108421fL;
            case 'M': return 0x4775ac631L;
            case 'N': return 0x47359c631L;
            case 'O': return 0x3a318c62eL;
            case 'P': return 0x7a31f4210L;
            case 'Q': return 0x3a318d64dL;
            case 'R': return 0x7a31f5251L;
            case 'S': return 0x3e107043eL;
            case 'T': return 0x7c8421084L;
            case 'U': return 0x46318c62eL;
            case 'V': return 0x46318c544L;
            case 'W': return 0x4631ad771L;
            case 'X': return 0x462a22a31L;
            case 'Y': return 0x462a21084L;
            case 'Z': return 0x7c222221fL;
            case '[': return 0x31084210cL;
            case ']': return 0x184210846L;
            case '-': return 0x70000L;
            case '_': return 0x1fL;
            case '.': return 0x84L;
            case ' ': return 0x0L;
            case '…': return 0x15L;
            case 'А': return 0x3a31fc631L;
            case 'Б': return 0x7e10f463eL;
            case 'В': return 0x7a31f463eL;
            case 'Г': return 0x7e1084210L;
            case 'Д': return 0x394a54bf1L;
            case 'Е': return 0x7e10f421fL;
            case 'Ё': return 0x281f87a1fL;
            case 'Ж': return 0x56ae23ab5L;
            case 'З': return 0x78213043eL;
            case 'И': return 0x4633ae631L;
            case 'Й': return 0x28919d731L;
            case 'К': return 0x4654c5251L;
            case 'Л': return 0x1d294c631L;
            case 'М': return 0x4775ac631L;
            case 'Н': return 0x4631fc631L;
            case 'О': return 0x3a318c62eL;
            case 'П': return 0x7e318c631L;
            case 'Р': return 0x7a31f4210L;
            case 'С': return 0x3a308422eL;
            case 'Т': return 0x7c8421084L;
            case 'У': return 0x46317842eL;
            case 'Ф': return 0x11d5ab884L;
            case 'Х': return 0x462a22a31L;
            case 'Ц': return 0x4a5294be1L;
            case 'Ч': return 0x463178421L;
            case 'Ш': return 0x56b5ad6bfL;
            case 'Щ': return 0x56b5ad7e1L;
            case 'Ъ': return 0x61087252eL;
            case 'Ы': return 0x4631ed6bdL;
            case 'Ь': return 0x4210f463eL;
            case 'Э': return 0x3a213862eL;
            case 'Ю': return 0x4ab5ed6b2L;
            case 'Я': return 0x3e3179531L;
            case 'І': return 0x38842108eL;
            case 'Ї': return 0x280e2108eL;
            case 'Є': return 0x3a30e422eL;
            case 'Ґ': return 0xff084210L;
            default: return -1;
        }
    }

    private final Paint pixels = new Paint();
    private final Paint backdrop = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint fallback = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private int icon;
    private String label = "";
    private String display = "";
    private boolean title;
    private boolean tagOnly;
    private boolean pixelText = true;
    private boolean useOverrideColors;
    private int foreground;
    private int background;

    public GuildPixelView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        fallback.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        fallback.setTextSize(16 * density);
    }

    /** Pass null or an empty tag for icon-only mode. */
    public void setGuild(int emblem, String tag) {
        bind(emblem, tag, false, false);
    }

    /** The original name is retained for accessibility; the pixel design uses capitals. */
    public void setGuildTitle(int emblem, String name) {
        bind(emblem, name, true, false);
    }

    public void setEmblem(int emblem) {
        final int id = validEmblem(emblem);
        if (icon != id) {
            icon = id;
            invalidate();
        }
    }

    public void setGuildTag(String tag) {
        bind(icon, tag, false, false);
    }

    /** Use beside the name on an emblem-bearing hero row without duplicating its tile. */
    public void setTagOnly(String tag) {
        bind(icon, tag, false, true);
    }

    public void setColors(int foreground, int background) {
        this.foreground = foreground;
        this.background = background;
        useOverrideColors = true;
        invalidate();
    }

    private void bind(int emblem, String value, boolean isTitle, boolean textOnly) {
        final int id = validEmblem(emblem);
        final String next = isTitle ? safeTitle(value) : safeTag(value);
        if (icon == id && next.equals(label) && title == isTitle && tagOnly == textOnly) {
            return;
        }
        icon = id;
        title = isTitle;
        tagOnly = textOnly;
        label = next;
        display = next.toUpperCase(Locale.ROOT);
        pixelText = supportsPixels(display);
        if (!label.isEmpty() && getImportantForAccessibility() == IMPORTANT_FOR_ACCESSIBILITY_AUTO) {
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        requestLayout();
        invalidate();
    }

    private static String safeTitle(String value) {
        return value == null ? "" : value.trim();
    }

    private static String safeTag(String value) {
        if (value == null || value.isEmpty() || value.length() > 5) return "";
        final String upper = value.toUpperCase(Locale.ROOT);
        if (upper.length() != value.length()) return "";
        for (int i = 0; i < upper.length(); i++) {
            if ("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-".indexOf(upper.charAt(i)) < 0) return "";
        }
        return upper;
    }

    private static boolean supportsPixels(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (glyph(value.charAt(i)) < 0) return false;
        }
        return true;
    }

    private static int validEmblem(int em) {
        return em >= 0 && em < EMBLEM_COUNT ? em : 0;
    }

    private static int gridWidth(String value) {
        return value.isEmpty() ? 0 : value.length() * ADVANCE - 1;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final boolean hasText = !label.isEmpty();
        final float tileDp = title ? 36f : hasText ? 24f : 32f;
        final float targetScale = targetGlyphScale();
        if (tagOnly) {
            final int w = Math.round(gridWidth(display) * targetScale + 12 * density)
                    + getPaddingLeft() + getPaddingRight();
            final int h = Math.round(GLYPH_HEIGHT * targetScale + 8 * density)
                    + getPaddingTop() + getPaddingBottom();
            setMeasuredDimension(resolveSize(Math.max(w, getSuggestedMinimumWidth()), widthMeasureSpec),
                    resolveSize(Math.max(h, getSuggestedMinimumHeight()), heightMeasureSpec));
            return;
        }
        final float content = pixelText ? gridWidth(display) * targetScale : fallback.measureText(label);
        final int w = Math.round(tileDp * density + (hasText ? 14 * density + content : 0))
                + getPaddingLeft() + getPaddingRight();
        final int h = Math.round((tileDp + (hasText ? 6 : 0)) * density)
                + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(resolveSize(Math.max(w, getSuggestedMinimumWidth()), widthMeasureSpec),
                resolveSize(Math.max(h, getSuggestedMinimumHeight()), heightMeasureSpec));
    }

    private float targetGlyphScale() {
        return Math.max(1, Math.round((title ? 2f : 1.35f) * density));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final float left = getPaddingLeft();
        final float top = getPaddingTop();
        final float right = getWidth() - getPaddingRight();
        final float bottom = getHeight() - getPaddingBottom();
        final float width = right - left;
        final float height = bottom - top;
        final float centerY = (top + bottom) / 2f;
        if (width <= 0 || height <= 0) return;
        if (tagOnly) {
            if (display.isEmpty()) return;
            final float room = width - 8 * density;
            final float unit = Math.max(1f, Math.min(targetGlyphScale(),
                    (float) Math.floor(Math.min(room / gridWidth(display), height / GLYPH_HEIGHT))));
            final String shown = abbreviate(display, room, unit);
            backdrop.setColor(useOverrideColors ? background : Theme.getColor(Theme.key_windowBackgroundWhite));
            canvas.drawRoundRect(left, top, right, bottom, height / 2f, height / 2f, backdrop);
            final int ink = useOverrideColors ? foreground : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
            drawGlyphs(canvas, pixels, shown, (left + right - gridWidth(shown) * unit) / 2f,
                    centerY - GLYPH_HEIGHT * unit / 2f, unit, ink);
            return;
        }
        final boolean hasText = !label.isEmpty();
        if (!hasText) {
            final float scale = cellSize(Math.min(Math.min(width, height), 32 * density));
            drawTile(canvas, pixels, icon, (left + right - TILE * scale) / 2f, centerY - TILE * scale / 2f, scale, 255);
            return;
        }
        final float inset = 4 * density, gap = 6 * density;
        final float scale = cellSize(Math.min(Math.min(width, height) - inset * 2, (title ? 36 : 24) * density));
        final float tileSize = TILE * scale;
        final float available = width - tileSize - 2 * inset - gap;
        if (available <= 0) {
            drawTile(canvas, pixels, icon, (left + right - tileSize) / 2f, centerY - tileSize / 2f, scale, 255);
            return;
        }
        final int ink = useOverrideColors ? foreground : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        final int bg = useOverrideColors ? background : Theme.getColor(Theme.key_windowBackgroundWhite);
        if (!title) {
            backdrop.setColor(bg);
            canvas.drawRoundRect(left, top, right, bottom, height / 2f, height / 2f, backdrop);
        }
        final boolean rtl = title && !pixelText && getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        final float tileLeft = rtl ? right - inset - tileSize : left + inset;
        drawTile(canvas, pixels, icon, tileLeft, centerY - tileSize / 2f, scale, 255);
        final float textLeft = rtl ? left + inset : tileLeft + tileSize + gap;
        if (pixelText) {
            float glyphScale = targetGlyphScale();
            if (!title) {
                glyphScale = Math.max(1f, Math.min(glyphScale, (float) Math.floor(available / gridWidth(display))));
            }
            final String shown = abbreviate(display, available, glyphScale);
            drawGlyphs(canvas, pixels, shown, textLeft, centerY - GLYPH_HEIGHT * glyphScale / 2f, glyphScale, ink);
        } else {
            fallback.setColor(ink);
            final CharSequence shortText = TextUtils.ellipsize(label, fallback, available, TextUtils.TruncateAt.END);
            final Paint.FontMetrics metrics = fallback.getFontMetrics();
            if (rtl) {
                canvas.drawText(shortText.toString(), textLeft + available - fallback.measureText(shortText, 0, shortText.length()),
                        centerY - (metrics.ascent + metrics.descent) / 2f, fallback);
            } else {
                canvas.drawText(shortText.toString(), textLeft, centerY - (metrics.ascent + metrics.descent) / 2f, fallback);
            }
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (TextUtils.isEmpty(getContentDescription()) && !label.isEmpty()) info.setText(label);
    }

    private static String abbreviate(String s, float room, float scale) {
        if (gridWidth(s) * scale <= room) return s;
        final int cells = (int) ((room / scale + 1) / ADVANCE);
        return cells < 1 ? "" : s.substring(0, Math.min(cells - 1, s.length())) + "…";
    }

    private static float cellSize(float maxWidth) {
        return maxWidth >= TILE ? (float) Math.floor(maxWidth / TILE) : Math.max(0, maxWidth / TILE);
    }

    private static void drawTile(Canvas canvas, Paint paint, int emblem, float x, float y, float unit, int alpha) {
        if (unit <= 0) return;
        final Emblem art = EMBLEMS[validEmblem(emblem)];
        x = Math.round(x);
        y = Math.round(y);
        paint.setColor(art.palette[0]);
        paint.setAlpha(alpha);
        pixelRect(canvas, paint, x, y, unit, 1, 0, 11, 12);
        pixelRect(canvas, paint, x, y, unit, 0, 1, 12, 11);
        for (int i = 1; i < art.palette.length; i++) {
            paint.setColor(art.palette[i]);
            paint.setAlpha(alpha);
            final char which = (char) ('0' + i);
            for (int row = 0; row < TILE; row++) {
                for (int col = 0; col < TILE; col++) {
                    if (art.pixels.charAt(row * TILE + col) == which) {
                        pixelRect(canvas, paint, x, y, unit, col, row, col + 1, row + 1);
                    }
                }
            }
        }
    }

    private static void pixelRect(Canvas canvas, Paint paint, float x, float y, float unit, int left, int top, int right, int bottom) {
        canvas.drawRect(x + left * unit, y + top * unit, x + right * unit, y + bottom * unit, paint);
    }

    private static void drawGlyphs(Canvas canvas, Paint paint, String text, float x, float y, float unit, int ink) {
        paint.setColor(ink);
        x = Math.round(x);
        y = Math.round(y);
        for (int i = 0; i < text.length(); i++) {
            final long bitmap = glyph(text.charAt(i));
            if (bitmap < 0) continue;
            for (int row = 0; row < GLYPH_HEIGHT; row++) {
                final int bits = (int) ((bitmap >> ((GLYPH_HEIGHT - 1 - row) * 5)) & 31);
                for (int col = 0; col < 5; col++) {
                    if ((bits & (16 >> col)) != 0) {
                        final int start = i * ADVANCE + col;
                        pixelRect(canvas, paint, x, y, unit, start, row, start + 1, row + 1);
                    }
                }
            }
        }
    }

    /** Inline profile name accent. It inherits the name color and never changes line height. */
    public static ReplacementSpan createSpan(int emblem, String tag) {
        final int icon = validEmblem(emblem);
        final String safe = safeTag(tag);
        final float density = Resources.getSystem().getDisplayMetrics().density;
        final ReplacementSpan span = new ReplacementSpan() {
            private final Paint paint = new Paint();

            private float iconScale(Paint textPaint) {
                return Math.max(1, Math.round(Math.min(16f * density, textPaint.getTextSize() * .85f) / TILE));
            }

            private float textScale(Paint textPaint) {
                return Math.max(1, Math.round(Math.min(1.3f * density, textPaint.getTextSize() / 12f)));
            }

            @Override
            public int getSize(Paint textPaint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
                return (int) Math.ceil(4 * density + TILE * iconScale(textPaint)
                        + (safe.isEmpty() ? 0 : 4 * density + gridWidth(safe) * textScale(textPaint)));
            }

            @Override
            public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
                             int top, int y, int bottom, Paint textPaint) {
                final float iconScale = iconScale(textPaint), textScale = textScale(textPaint);
                final float cy = y + (textPaint.ascent() + textPaint.descent()) / 2;
                x += 4 * density;
                drawTile(canvas, paint, icon, x, cy - TILE * iconScale / 2, iconScale, textPaint.getAlpha());
                drawGlyphs(canvas, paint, safe, x + TILE * iconScale + 4 * density,
                        cy - GLYPH_HEIGHT * textScale / 2f, textScale, textPaint.getColor());
            }
        };
        if (Build.VERSION.SDK_INT >= 30 && !safe.isEmpty()) span.setContentDescription(safe);
        return span;
    }

    public static Drawable createIcon(int emblem, int sizeDp) {
        final int icon = validEmblem(emblem);
        final int size = Math.max(1, Math.round(sizeDp * Resources.getSystem().getDisplayMetrics().density));
        return new Drawable() {
            private final Paint paint = new Paint();
            private int alpha = 255;

            @Override
            public void draw(Canvas canvas) {
                final Rect bounds = getBounds();
                final float unit = cellSize(Math.min(bounds.width(), bounds.height()));
                drawTile(canvas, paint, icon, bounds.exactCenterX() - TILE * unit / 2f,
                        bounds.exactCenterY() - TILE * unit / 2f, unit, alpha);
            }

            @Override public int getIntrinsicWidth() { return size; }
            @Override public int getIntrinsicHeight() { return size; }
            @Override public void setAlpha(int alpha) { this.alpha = alpha; invalidateSelf(); }
            @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }
}
