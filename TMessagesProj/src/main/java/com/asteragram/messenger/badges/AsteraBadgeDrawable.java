package com.asteragram.messenger.badges;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.util.SparseArray;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.asteragram.messenger.api.dto.BadgeDTO;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ColoredImageSpan;

import java.util.function.IntSupplier;

public final class AsteraBadgeDrawable extends Drawable {
    public static final int HEADER_SIZE_DP = 17;
    public static final int PROFILE_SIZE_DP = 20;
    public static final int DIALOG_SIZE_DP = 17;
    public static final int SEARCH_SIZE_DP = 20;
    public static final int USER_SIZE_DP = 20;
    public static final int MESSAGE_SIZE_DP = 18;
    public static final int COMPACT_SIZE_DP = 17;
    private static final float OPTICAL_SCALE = .88f;
    private static final SparseArray<Bitmap> masks = new SparseArray<>();
    private final long documentId;
    private final Bitmap mask;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int size;
    private final IntSupplier tint;
    private int color;
    private boolean tintInitialized;
    private int offsetY;
    private final RectF opticalBounds = new RectF();

    private AsteraBadgeDrawable(long documentId, int sizeDp, IntSupplier tint) {
        this.documentId = documentId;
        this.tint = tint;
        size = AndroidUtilities.dp(sizeDp);
        int resource = resourceFor(documentId);
        synchronized (masks) {
            Bitmap cached = masks.get(resource);
            if (cached == null) {
                cached = BitmapFactory.decodeResource(ApplicationLoader.applicationContext.getResources(), resource);
                masks.put(resource, cached);
            }
            mask = cached;
        }
    }

    public static final long OWNER_ID = 1000000001L;
    public static final long DESIGNER_ID = 1000000002L;
    public static final long EARLY_ACCESS_ID = 1000000003L;

    public static int resourceFor(long documentId) {
        if (documentId == OWNER_ID) return R.drawable.astera_badge_mask_owner;
        if (documentId == DESIGNER_ID) return R.drawable.astera_badge_mask_designer;
        if (documentId == EARLY_ACCESS_ID) return R.drawable.astera_badge_mask_early;
        if (documentId == 5254000177135534807L || documentId == 5359407509327085568L) return R.drawable.astera_badge_mask_developer;
        if (documentId == 5253746061100492865L) return R.drawable.astera_badge_mask_support;
        if (documentId == 5253879175021898470L || documentId == 5391059537102927631L) return R.drawable.astera_badge_mask_supporter;
        if (documentId == 5255911776884664742L) return R.drawable.astera_badge_mask_moderator;
        if (documentId == 5253648561047910389L) return R.drawable.astera_badge_mask_tester;
        if (documentId == 5255861147810181680L) return R.drawable.astera_badge_mask_official;
        return R.drawable.astera_badge_mask_generic;
    }

    @Nullable
    public static AsteraBadgeDrawable create(@Nullable BadgeDTO badge, int sizeDp, @Nullable IntSupplier tint) {
        return badge == null ? null : new AsteraBadgeDrawable(badge.getDocumentId(), sizeDp, tint);
    }

    public boolean matches(@Nullable BadgeDTO badge) {
        return badge != null && documentId == badge.getDocumentId();
    }

    public static int chatColor(Theme.ResourcesProvider provider) {
        return adaptiveColor(
            Theme.getColor(Theme.key_profile_verifiedBackground, provider),
            Theme.getColor(Theme.key_actionBarDefault, provider),
            Theme.getColor(Theme.key_actionBarDefaultTitle, provider));
    }

    public static int listColor(Theme.ResourcesProvider provider) {
        return adaptiveColor(
            Theme.getColor(Theme.key_chats_verifiedBackground, provider),
            Theme.getColor(Theme.key_windowBackgroundWhite, provider),
            Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, provider));
    }

    public static int adaptiveColor(int nativeColor, int surface, int foreground) {
        final int background = ColorUtils.setAlphaComponent(surface, 255);
        final boolean dark = ColorUtils.calculateLuminance(background) < .24;
        if (dark) {
            // Major-like neutral light grey on dark surfaces; resolve the actual surface,
            // not the global day/night switch (chat and profile themes may differ).
            final int light = ColorUtils.blendARGB(background, Color.WHITE, .78f);
            final int gray = Math.round((Color.red(light) * .2126f + Color.green(light) * .7152f + Color.blue(light) * .0722f));
            final int grayColor = Color.rgb(gray, gray, gray);
            if (ColorUtils.calculateContrast(grayColor, background) >= 3) return grayColor;
            return Color.WHITE;
        }
        // Match Telegram's context-specific verification key, including custom accents.
        if (ColorUtils.calculateContrast(nativeColor, background) >= 3) return nativeColor;
        if (ColorUtils.calculateContrast(foreground, background) >= 3) return foreground;
        return Color.BLACK;
    }

    public AsteraBadgeDrawable offsetY(int dp) {
        offsetY = AndroidUtilities.dp(dp);
        return this;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (mask == null) return;
        if (tint != null) {
            int next = tint.getAsInt();
            if (!tintInitialized || color != next) {
                tintInitialized = true;
                color = next;
                paint.setColorFilter(new android.graphics.PorterDuffColorFilter(next, android.graphics.PorterDuff.Mode.SRC_IN));
            }
        }
        final Rect bounds = getBounds();
        final float half = Math.min(bounds.width(), bounds.height()) * OPTICAL_SCALE / 2f;
        final float cx = bounds.exactCenterX(), cy = bounds.exactCenterY() + offsetY;
        opticalBounds.set(cx - half, cy - half, cx + half, cy + half);
        canvas.drawBitmap(mask, null, opticalBounds, paint);
    }

    @Override
    public void setAlpha(int alpha) {
        if (paint.getAlpha() == alpha) return;
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {
        if (tint != null || paint.getColorFilter() == filter) return;
        paint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }

    public static ColoredImageSpan span(BadgeDTO badge, int sizeDp, @Nullable IntSupplier tint) {
        ColoredImageSpan span = new ColoredImageSpan(create(badge, sizeDp, tint), ColoredImageSpan.ALIGN_CENTER);
        span.recolorDrawable = tint == null;
        return span;
    }

    public static ColoredImageSpan descriptionSpan(BadgeDTO badge, Paint.FontMetricsInt metrics) {
        // Match the native AnimatedEmojiSpan layout slot (1.2 × font height).
        final int height = Math.abs(metrics.ascent) + Math.abs(metrics.descent);
        final int size = (int) (1.2f * (height == 0 ? AndroidUtilities.dp(20) : height));
        final ColoredImageSpan span = span(badge, 14, null);
        span.setSize(size);
        span.setWidth(Math.max(1, size - 1));
        return span;
    }

    public static CharSequence prepend(CharSequence name, @Nullable BadgeDTO badge, int sizeDp, @Nullable IntSupplier tint) {
        if (badge == null || name == null || name.length() == 0) return name;
        SpannableStringBuilder text = new SpannableStringBuilder("\uFFFC ");
        text.setSpan(span(badge, sizeDp, tint), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text.append(name);
    }

    @Nullable
    public static Drawable withNative(@Nullable Drawable nativeIcon, @Nullable AsteraBadgeDrawable badge) {
        if (nativeIcon == null) return badge;
        if (badge == null) return nativeIcon;
        return new LeadingPair(nativeIcon, badge);
    }

    private static final class LeadingPair extends Drawable implements Drawable.Callback {
        private final Drawable first, second;
        private final int gap = AndroidUtilities.dp(3);

        LeadingPair(Drawable first, Drawable second) {
            this.first = first;
            this.second = second;
            first.setCallback(this);
            second.setCallback(this);
        }

        @Override public int getIntrinsicWidth() { return first.getIntrinsicWidth() + gap + second.getIntrinsicWidth(); }
        @Override public int getIntrinsicHeight() { return Math.max(first.getIntrinsicHeight(), second.getIntrinsicHeight()); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public void setAlpha(int alpha) { first.setAlpha(alpha); second.setAlpha(alpha); }
        @Override public void setColorFilter(@Nullable ColorFilter filter) { first.setColorFilter(filter); }

        @Override protected void onBoundsChange(Rect bounds) {
            int firstY = bounds.centerY() - first.getIntrinsicHeight() / 2;
            first.setBounds(bounds.left, firstY, bounds.left + first.getIntrinsicWidth(), firstY + first.getIntrinsicHeight());
            int secondX = bounds.left + first.getIntrinsicWidth() + gap;
            int secondY = bounds.centerY() - second.getIntrinsicHeight() / 2;
            second.setBounds(secondX, secondY, secondX + second.getIntrinsicWidth(), secondY + second.getIntrinsicHeight());
        }

        @Override public void draw(@NonNull Canvas canvas) { first.draw(canvas); second.draw(canvas); }
        @Override public void invalidateDrawable(@NonNull Drawable who) { invalidateSelf(); }
        @Override public void scheduleDrawable(@NonNull Drawable who, @NonNull Runnable what, long when) { scheduleSelf(what, when); }
        @Override public void unscheduleDrawable(@NonNull Drawable who, @NonNull Runnable what) { unscheduleSelf(what); }
    }
}
