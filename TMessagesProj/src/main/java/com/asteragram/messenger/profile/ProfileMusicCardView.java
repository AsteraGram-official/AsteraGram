/*

 This is the source code of AsteraGram for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.profile;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.audioinfo.AudioInfo;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.ButtonBounce;
import org.telegram.ui.Components.ProfileMusicView;
import org.telegram.ui.Components.RecyclerListView;

import java.io.File;

/**
 * The profile song as a big card under the profile header: cover, title, artist and album
 * on a dark rounded card with the profile's emoji pattern. Tapping it opens the playlist.
 */
public class ProfileMusicCardView extends View {

    private static final int CARD_HEIGHT_DP = 88;
    private static final int COVER_DP = 64;
    private static final int MARGIN_DP = 12;

    // x from the card's right edge, y as a part of the card's height, size, alpha
    private static final float[] PATTERN = {
        26, .20f, 19, 1f,
        26, .80f, 19, 1f,
        70, .50f, 19, .95f,
        114, .20f, 18, .8f,
        114, .80f, 18, .8f,
        158, .50f, 17, .6f,
        202, .20f, 16, .45f,
        202, .80f, 16, .45f,
        246, .50f, 15, .3f,
    };

    private final int currentAccount;
    private final ImageReceiver coverReceiver;
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint placeholderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint subtitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF coverRect = new RectF();
    private final ButtonBounce bounce = new ButtonBounce(this);
    private final Drawable noteIcon;
    private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable pattern;

    private TLRPC.Document document;
    private String title = "", author = "", album;
    private boolean hasCover;
    private long patternEmojiId;
    private boolean attached;

    public ProfileMusicCardView(Context context, int currentAccount) {
        super(context);
        this.currentAccount = currentAccount;
        setTag(RecyclerListView.TAG_NOT_SECTION);

        coverReceiver = new ImageReceiver(this);
        coverReceiver.setRoundRadius(dp(8));

        titlePaint.setTypeface(AndroidUtilities.bold());
        titlePaint.setTextSize(dp(17));
        titlePaint.setColor(Color.WHITE);
        subtitlePaint.setTextSize(dp(15));
        subtitlePaint.setColor(0x99FFFFFF);
        placeholderPaint.setColor(0x26FFFFFF);

        noteIcon = context.getResources().getDrawable(R.drawable.files_music).mutate();
        noteIcon.setColorFilter(new android.graphics.PorterDuffColorFilter(0xB3FFFFFF, android.graphics.PorterDuff.Mode.SRC_IN));

        pattern = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(this, false, dp(20), AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW_STATIC);
        pattern.setColor(Color.WHITE);

        setBaseColor(0);
        setClickable(true);
    }

    /** Header color of the profile, or 0 when the profile has none. */
    public void setBaseColor(int color) {
        final int card = color == 0
            ? 0xFF2C2C2E
            : ColorUtils.blendARGB(color | 0xFF000000, 0xFF1E1E1E, 0.5f);
        if (cardPaint.getColor() != card) {
            cardPaint.setColor(card);
            invalidate();
        }
    }

    public void setPatternEmoji(long documentId) {
        if (patternEmojiId == documentId) return;
        patternEmojiId = documentId;
        pattern.set(documentId, false);
        invalidate();
    }

    public void setMusicDocument(TLRPC.Document document) {
        if (this.document == document) return;
        this.document = document;
        final CharSequence t = ProfileMusicView.getTitle(document);
        final CharSequence a = ProfileMusicView.getAuthor(document);
        title = TextUtils.isEmpty(t) ? getString(R.string.AudioUnknownTitle) : t.toString();
        author = TextUtils.isEmpty(a) ? getString(R.string.AudioUnknownArtist) : a.toString();
        album = null;
        hasCover = false;
        coverReceiver.clearImage();
        if (document != null) {
            final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 360);
            if (thumb != null) {
                hasCover = true;
                coverReceiver.setImage(ImageLocation.getForDocument(thumb, document), "160_160", null, null, null, 0, null, document, 1);
            }
            loadTags(document);
        }
        setContentDescription(title + ", " + author);
        invalidate();
    }

    private void loadTags(TLRPC.Document doc) {
        final FileLoader loader = FileLoader.getInstance(currentAccount);
        final File[] files = {loader.getPathToAttach(doc, false), loader.getPathToAttach(doc, true)};
        Utilities.globalQueue.postRunnable(() -> {
            AudioInfo info = null;
            for (File file : files) {
                if (file != null && file.exists()) {
                    try {
                        info = AudioInfo.getAudioInfo(file);
                    } catch (Throwable ignore) {
                    }
                    if (info != null) break;
                }
            }
            if (info == null) return;
            final String tagAlbum = info.getAlbum();
            final Bitmap cover = info.getCover();
            AndroidUtilities.runOnUIThread(() -> {
                if (document != doc) return;
                if (!TextUtils.isEmpty(tagAlbum)) {
                    album = tagAlbum;
                }
                if (!hasCover && cover != null) {
                    hasCover = true;
                    coverReceiver.setImageBitmap(cover);
                }
                invalidate();
            });
        });
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(dp(CARD_HEIGHT_DP + MARGIN_DP), MeasureSpec.EXACTLY)
        );
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        coverReceiver.onAttachedToWindow();
        pattern.attach();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        coverReceiver.onDetachedFromWindow();
        pattern.detach();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final boolean inside = cardRect.contains(event.getX(), event.getY());
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                bounce.setPressed(inside);
                return inside;
            case MotionEvent.ACTION_MOVE:
                if (bounce.isPressed() && !inside) bounce.setPressed(false);
                return bounce.isPressed();
            case MotionEvent.ACTION_UP:
                if (bounce.isPressed()) {
                    bounce.setPressed(false);
                    performClick();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_CANCEL:
                bounce.setPressed(false);
                return false;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        final float margin = dp(MARGIN_DP);
        cardRect.set(margin, 0, getWidth() - margin, dp(CARD_HEIGHT_DP));
        final float scale = bounce.getScale(0.02f);
        canvas.save();
        canvas.scale(scale, scale, cardRect.centerX(), cardRect.centerY());

        final float radius = dp(20);
        canvas.drawRoundRect(cardRect, radius, radius, cardPaint);

        if (patternEmojiId != 0) {
            canvas.save();
            canvas.clipRect(cardRect);
            for (int i = 0; i < PATTERN.length; i += 4) {
                final float cx = cardRect.right - dp(PATTERN[i]);
                final float cy = cardRect.top + cardRect.height() * PATTERN[i + 1];
                final float half = dp(PATTERN[i + 2]) / 2f;
                pattern.setAlpha((int) (0xFF * 0.16f * PATTERN[i + 3]));
                pattern.setBounds((int) (cx - half), (int) (cy - half), (int) (cx + half), (int) (cy + half));
                pattern.draw(canvas);
            }
            canvas.restore();
        }

        final float coverSize = dp(COVER_DP);
        final float coverLeft = cardRect.left + dp(12);
        final float coverTop = cardRect.centerY() - coverSize / 2f;
        coverRect.set(coverLeft, coverTop, coverLeft + coverSize, coverTop + coverSize);
        if (hasCover) {
            coverReceiver.setImageCoords(coverRect.left, coverRect.top, coverSize, coverSize);
            coverReceiver.draw(canvas);
        }
        if (!hasCover || !coverReceiver.hasImageLoaded()) {
            canvas.drawRoundRect(coverRect, dp(8), dp(8), placeholderPaint);
            final int iconSize = dp(26);
            noteIcon.setBounds(
                (int) (coverRect.centerX() - iconSize / 2f), (int) (coverRect.centerY() - iconSize / 2f),
                (int) (coverRect.centerX() + iconSize / 2f), (int) (coverRect.centerY() + iconSize / 2f)
            );
            noteIcon.draw(canvas);
        }

        final float textLeft = coverRect.right + dp(14);
        final float textWidth = Math.max(0, cardRect.right - dp(16) - textLeft);
        final boolean hasAlbum = !TextUtils.isEmpty(album);
        final float lineGap = dp(hasAlbum ? 25 : 27);
        final float firstBaseline = cardRect.centerY() - (hasAlbum ? lineGap : lineGap / 2f) + dp(6);

        canvas.drawText(TextUtils.ellipsize(title, titlePaint, textWidth, TextUtils.TruncateAt.END).toString(), textLeft, firstBaseline, titlePaint);
        canvas.drawText(TextUtils.ellipsize(author, subtitlePaint, textWidth, TextUtils.TruncateAt.END).toString(), textLeft, firstBaseline + lineGap, subtitlePaint);
        if (hasAlbum) {
            canvas.drawText(TextUtils.ellipsize(album, subtitlePaint, textWidth, TextUtils.TruncateAt.END).toString(), textLeft, firstBaseline + lineGap * 2, subtitlePaint);
        }

        canvas.restore();
    }
}
