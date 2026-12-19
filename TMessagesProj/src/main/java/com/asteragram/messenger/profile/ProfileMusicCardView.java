/*

 This is the source code of AsteraGram for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.profile;

import android.animation.ValueAnimator;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

import com.asteragram.messenger.player.TrackQuery;
import com.asteragram.messenger.player.lyrics.Lyrics;
import com.asteragram.messenger.player.lyrics.LyricsRepository;

import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;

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
 * The profile song as a big glass card under the profile header: cover, title, artist and album.
 * While the profile's playlist plays, the card opens up into a small player: the current line
 * of the song's lyrics, a seek bar with the time, and previous / play-pause / next buttons.
 * Tapping the card itself opens the full player.
 */
public class ProfileMusicCardView extends View implements NotificationCenter.NotificationCenterDelegate {

    public interface Delegate {
        /** Starts the profile's playlist without opening the full player. */
        void startPlayback();
    }

    private static final int CARD_HEIGHT_DP = 88;
    private static final int PLAYER_EXTRA_DP = 160;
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

    private static final int TOUCH_NONE = 0, TOUCH_CARD = 1, TOUCH_PLAY = 2, TOUCH_PREV = 3, TOUCH_NEXT = 4, TOUCH_SEEK = 5;

    private final int currentAccount;
    private final ImageReceiver coverReceiver;
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint placeholderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint buttonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint subtitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint lyricPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint nextLyricPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint timePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF coverRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Path iconPath = new Path();
    private final ButtonBounce bounce = new ButtonBounce(this);
    private final ButtonBounce playBounce = new ButtonBounce(this);
    private final ButtonBounce prevBounce = new ButtonBounce(this);
    private final ButtonBounce nextBounce = new ButtonBounce(this);
    private final Drawable noteIcon;
    private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable pattern;
    private final AnimatedFloat lineChange = new AnimatedFloat(this, 0, 380, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat playingProgress = new AnimatedFloat(this, 0, 220, CubicBezierInterpolator.EASE_OUT);

    private Delegate delegate;
    private long dialogId;
    private TLRPC.Document document;
    private TLRPC.Document shownDocument;
    private String title = "", author = "", album;
    private boolean hasCover;
    private long patternEmojiId;
    private int baseColor;

    // theme-derived colors, refreshed each frame (dark theme: white on black; light theme: black on white)
    private boolean themeDark = true;
    private int fgColor = Color.WHITE;         // title / strong text
    private int fgDimColor = 0x99FFFFFF;        // artist / secondary text
    private int btnFillColor = Color.WHITE;     // play button circle
    private int btnIconColor = 0xFF111114;      // play icon inside the circle

    // player state
    private boolean active;
    private float expand;
    private ValueAnimator expandAnimator;
    private int playingId;
    private String lyricsKey;
    private int lyricsRequest;
    private Lyrics lyrics;
    private int lyricsState; // 0 loading, 1 shown, 2 none
    private int lineIndex = -1, prevLineIndex = -1;
    private int touch = TOUCH_NONE;
    private float seekDrag = -1;

    public ProfileMusicCardView(Context context, int currentAccount) {
        super(context);
        this.currentAccount = currentAccount;
        setTag(RecyclerListView.TAG_NOT_SECTION);

        coverReceiver = new ImageReceiver(this);
        coverReceiver.setRoundRadius(dp(10));

        titlePaint.setTypeface(AndroidUtilities.bold());
        titlePaint.setTextSize(dp(17));
        titlePaint.setColor(Color.WHITE);
        subtitlePaint.setTextSize(dp(15));
        subtitlePaint.setColor(0x99FFFFFF);
        lyricPaint.setTypeface(AndroidUtilities.bold());
        lyricPaint.setTextSize(dp(18));
        lyricPaint.setColor(Color.WHITE);
        nextLyricPaint.setTypeface(AndroidUtilities.bold());
        nextLyricPaint.setTextSize(dp(15));
        nextLyricPaint.setColor(0x66FFFFFF);
        timePaint.setTextSize(dp(12));
        timePaint.setColor(0x99FFFFFF);
        placeholderPaint.setColor(0x26FFFFFF);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dp(1));
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStyle(Paint.Style.FILL);

        noteIcon = context.getResources().getDrawable(R.drawable.files_music).mutate();
        noteIcon.setColorFilter(new android.graphics.PorterDuffColorFilter(0xB3FFFFFF, android.graphics.PorterDuff.Mode.SRC_IN));

        pattern = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(this, false, dp(20), AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW_STATIC);
        pattern.setColor(Color.WHITE);

        setBaseColor(0);
        setClickable(true);
    }

    public void setDelegate(Delegate delegate) {
        this.delegate = delegate;
    }

    /** The profile's dialog: the card turns into a player while this dialog's saved music plays. */
    public void setDialogId(long dialogId) {
        if (this.dialogId == dialogId) return;
        this.dialogId = dialogId;
        checkPlaying(false);
    }

    /** Header color of the profile, or 0 when the profile has none. */
    public void setBaseColor(int color) {
        baseColor = color;
        updateThemeColors();
        invalidate();
    }

    /** Dark theme: a black-gray card with white text. Light theme: a white-gray card with black text. */
    private void updateThemeColors() {
        final int bg = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhite) | 0xFF000000;
        themeDark = ColorUtils.calculateLuminance(bg) < 0.5f;
        fgColor = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteBlackText) | 0xFF000000;
        fgDimColor = ColorUtils.setAlphaComponent(fgColor, 0x99);
        final int card;
        if (themeDark) {
            // a touch lighter than the black background, tinted by the profile color
            final int base = baseColor == 0 ? 0xFF2C2C2E : ColorUtils.blendARGB(baseColor | 0xFF000000, 0xFF1E1E1E, 0.5f);
            card = ColorUtils.blendARGB(bg, base, 0.9f) & 0xF2FFFFFF;
            btnFillColor = 0xFFFFFFFF;   // white circle on the dark card
            btnIconColor = 0xFF111114;
        } else {
            // a soft gray a step off the white background
            final int base = baseColor == 0 ? 0xFFE9E9EC : ColorUtils.blendARGB(baseColor | 0xFF000000, 0xFFFFFFFF, 0.78f);
            card = ColorUtils.blendARGB(bg, base, 0.9f) & 0xF2FFFFFF;
            btnFillColor = 0xFF111114;   // dark circle on the light card
            btnIconColor = 0xFFFFFFFF;
        }
        cardPaint.setColor(card);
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
        if (!active) {
            showDocument(document, null);
        }
    }

    private void showDocument(TLRPC.Document doc, MessageObject messageObject) {
        if (shownDocument == doc && doc != null) return;
        shownDocument = doc;
        CharSequence t, a;
        if (messageObject != null) {
            t = messageObject.getMusicTitle();
            a = messageObject.getMusicAuthor();
        } else {
            t = ProfileMusicView.getTitle(doc);
            a = ProfileMusicView.getAuthor(doc);
        }
        title = TextUtils.isEmpty(t) ? getString(R.string.AudioUnknownTitle) : t.toString();
        author = TextUtils.isEmpty(a) ? getString(R.string.AudioUnknownArtist) : a.toString();
        album = null;
        hasCover = false;
        coverReceiver.clearImage();
        if (doc != null) {
            final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 360);
            if (thumb != null) {
                hasCover = true;
                coverReceiver.setImage(ImageLocation.getForDocument(thumb, doc), "160_160", null, null, null, 0, null, doc, 1);
            }
            loadTags(doc);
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
                if (shownDocument != doc) return;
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

    // ---- player state

    private MessageObject getOwnPlayingMessage() {
        final MediaController mc = MediaController.getInstance();
        final MessageObject mo = mc.getPlayingMessageObject();
        final MessagesController.SavedMusicList list = mc.currentSavedMusicList;
        if (mo == null || list == null || dialogId == 0 || list.currentAccount != currentAccount || list.dialogId != dialogId) {
            return null;
        }
        return mo;
    }

    private void checkPlaying(boolean animated) {
        final MessageObject mo = getOwnPlayingMessage();
        final boolean nowActive = mo != null;
        if (nowActive) {
            if (mo.getId() != playingId) {
                playingId = mo.getId();
                showDocument(mo.getDocument(), mo);
                lineIndex = prevLineIndex = -1;
                loadLyrics(mo);
            }
        } else {
            playingId = 0;
        }
        if (active != nowActive) {
            active = nowActive;
            if (!active) {
                lyrics = null;
                lyricsKey = null;
                showDocument(document, null);
            }
            animateExpand(active ? 1f : 0f, animated && attachedToWindow());
        }
        if (active) {
            updateLine(mo, true);
        }
        invalidate();
    }

    private boolean attachedToWindow() {
        return isAttachedToWindow() && getParent() != null;
    }

    private void animateExpand(float to, boolean animated) {
        if (expandAnimator != null) {
            expandAnimator.cancel();
            expandAnimator = null;
        }
        if (!animated) {
            expand = to;
            requestLayout();
            return;
        }
        expandAnimator = ValueAnimator.ofFloat(expand, to);
        expandAnimator.addUpdateListener(a -> {
            expand = (float) a.getAnimatedValue();
            requestLayout();
            invalidate();
        });
        expandAnimator.setDuration(360);
        expandAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        expandAnimator.start();
    }

    private void loadLyrics(MessageObject mo) {
        final TrackQuery query = TrackQuery.forMessage(mo);
        final String key = (query != null ? LyricsRepository.key(query) : "") + "\u0002" + mo.getId();
        if (key.equals(lyricsKey)) return;
        lyricsKey = key;
        lyrics = null;
        final int request = ++lyricsRequest;
        Lyrics found = LyricsRepository.fromTags(mo);
        if (found == null && query != null) {
            found = LyricsRepository.getCached(query);
        }
        if (found != null) {
            setLyrics(found);
            return;
        }
        if (query == null || LyricsRepository.isKnownMissing(query)) {
            lyricsState = 2;
            return;
        }
        lyricsState = 0;
        LyricsRepository.fetch(query, (result, status) -> {
            if (request != lyricsRequest) return;
            if (result != null) {
                setLyrics(result);
            } else {
                lyricsState = 2;
                invalidate();
            }
        });
    }

    private void setLyrics(Lyrics result) {
        if (result.instrumental || result.lines == null || result.lines.isEmpty()) {
            lyrics = null;
            lyricsState = 2;
        } else {
            lyrics = result;
            lyricsState = 1;
        }
        lineIndex = prevLineIndex = -1;
        final MessageObject mo = getOwnPlayingMessage();
        if (mo != null) updateLine(mo, true);
        invalidate();
    }

    private static long getPositionMs(MessageObject mo) {
        final long position = MediaController.getInstance().getProgressMs(mo);
        if (position >= 0) return position;
        if (mo.audioProgressMs > 0) return mo.audioProgressMs;
        return (long) (mo.audioProgress * mo.getDuration() * 1000);
    }

    private void updateLine(MessageObject mo, boolean instant) {
        if (lyrics == null) return;
        int index;
        if (lyrics.synced) {
            index = lyrics.indexAt(getPositionMs(mo));
        } else {
            final double duration = mo.getDuration();
            final float p = duration > 0 ? Math.min(1f, getPositionMs(mo) / (float) (duration * 1000)) : 0;
            index = (int) (p * lyrics.lines.size());
        }
        // skip the empty pauses: keep showing the last sung line
        while (index > 0 && index < lyrics.lines.size() && lyrics.lines.get(index).isBlank()) index--;
        if (index != lineIndex) {
            prevLineIndex = lineIndex;
            lineIndex = index;
            if (!instant && prevLineIndex >= 0) {
                lineChange.set(0f, true);
            }
            lineChange.set(1f, instant);
            invalidate();
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.messagePlayingProgressDidChanged || id == NotificationCenter.messagePlayingDidSeek) {
            final MessageObject mo = getOwnPlayingMessage();
            if (mo != null && active) {
                if (mo.getId() != playingId) {
                    checkPlaying(true);
                } else {
                    updateLine(mo, id == NotificationCenter.messagePlayingDidSeek);
                    invalidate();
                }
            } else if (active) {
                checkPlaying(true);
            }
        } else {
            checkPlaying(true);
        }
    }

    // ---- layout

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(dp(CARD_HEIGHT_DP + MARGIN_DP) + Math.round(dp(PLAYER_EXTRA_DP) * expand), MeasureSpec.EXACTLY)
        );
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        coverReceiver.onAttachedToWindow();
        pattern.attach();
        final NotificationCenter nc = NotificationCenter.getInstance(currentAccount);
        nc.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        nc.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        nc.addObserver(this, NotificationCenter.messagePlayingDidStart);
        nc.addObserver(this, NotificationCenter.messagePlayingDidReset);
        nc.addObserver(this, NotificationCenter.messagePlayingDidSeek);
        checkPlaying(false);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        coverReceiver.onDetachedFromWindow();
        pattern.detach();
        final NotificationCenter nc = NotificationCenter.getInstance(currentAccount);
        nc.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        nc.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        nc.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        nc.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        nc.removeObserver(this, NotificationCenter.messagePlayingDidSeek);
        if (expandAnimator != null) {
            expandAnimator.cancel();
            expandAnimator = null;
            expand = active ? 1f : 0f;
        }
    }

    // ---- geometry of the controls, relative to cardRect

    private float playCenterX() {
        return active ? cardRect.centerX() : cardRect.right - dp(36);
    }

    private float playCenterY() {
        return active ? cardRect.top + dp(CARD_HEIGHT_DP + 122) : cardRect.top + dp(CARD_HEIGHT_DP) / 2f;
    }

    private float seekLeft() {
        return cardRect.left + dp(18);
    }

    private float seekRight() {
        return cardRect.right - dp(18);
    }

    private float seekY() {
        return cardRect.top + dp(CARD_HEIGHT_DP + 72);
    }

    private int hitTest(float x, float y) {
        if (!cardRect.contains(x, y)) return TOUCH_NONE;
        final float px = playCenterX(), py = playCenterY();
        if (Math.abs(x - px) < dp(30) && Math.abs(y - py) < dp(30)) return TOUCH_PLAY;
        if (active && expand > .9f) {
            if (Math.abs(x - (px - dp(76))) < dp(28) && Math.abs(y - py) < dp(28)) return TOUCH_PREV;
            if (Math.abs(x - (px + dp(76))) < dp(28) && Math.abs(y - py) < dp(28)) return TOUCH_NEXT;
            if (Math.abs(y - seekY()) < dp(18) && x > seekLeft() - dp(12) && x < seekRight() + dp(12)) return TOUCH_SEEK;
        }
        return TOUCH_CARD;
    }

    private ButtonBounce bounceFor(int t) {
        switch (t) {
            case TOUCH_PLAY: return playBounce;
            case TOUCH_PREV: return prevBounce;
            case TOUCH_NEXT: return nextBounce;
            case TOUCH_CARD: return bounce;
        }
        return null;
    }

    private float seekFraction(float x) {
        final float w = seekRight() - seekLeft();
        return w <= 0 ? 0 : Math.max(0, Math.min(1, (x - seekLeft()) / w));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final float x = event.getX(), y = event.getY();
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN: {
                touch = hitTest(x, y);
                if (touch == TOUCH_NONE) return false;
                if (touch == TOUCH_SEEK) {
                    seekDrag = seekFraction(x);
                    getParent().requestDisallowInterceptTouchEvent(true);
                    invalidate();
                } else {
                    final ButtonBounce b = bounceFor(touch);
                    if (b != null) b.setPressed(true);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (touch == TOUCH_SEEK) {
                    seekDrag = seekFraction(x);
                    invalidate();
                    return true;
                }
                final ButtonBounce b = bounceFor(touch);
                if (b != null && b.isPressed() && hitTest(x, y) != touch) {
                    b.setPressed(false);
                    touch = TOUCH_NONE;
                }
                return touch != TOUCH_NONE;
            }
            case MotionEvent.ACTION_UP: {
                final int t = touch;
                touch = TOUCH_NONE;
                if (t == TOUCH_SEEK) {
                    final MessageObject mo = getOwnPlayingMessage();
                    if (mo != null && seekDrag >= 0) {
                        MediaController.getInstance().seekToProgress(mo, seekDrag);
                    }
                    seekDrag = -1;
                    invalidate();
                    return true;
                }
                final ButtonBounce b = bounceFor(t);
                if (b == null || !b.isPressed()) return false;
                b.setPressed(false);
                onButton(t);
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                if (touch == TOUCH_SEEK) {
                    seekDrag = -1;
                    invalidate();
                } else {
                    final ButtonBounce b = bounceFor(touch);
                    if (b != null) b.setPressed(false);
                }
                touch = TOUCH_NONE;
                return false;
        }
        return super.onTouchEvent(event);
    }

    private void onButton(int t) {
        final MediaController mc = MediaController.getInstance();
        final MessageObject mo = getOwnPlayingMessage();
        switch (t) {
            case TOUCH_CARD:
                performClick();
                break;
            case TOUCH_PLAY:
                if (mo == null) {
                    if (delegate != null) delegate.startPlayback();
                } else if (mc.isMessagePaused()) {
                    mc.playMessage(mo);
                } else {
                    mc.pauseMessage(mo);
                }
                break;
            case TOUCH_PREV:
                if (mo != null) {
                    if (getPositionMs(mo) > 3000) {
                        mc.seekToProgress(mo, 0);
                    } else {
                        mc.playPreviousMessage();
                    }
                }
                break;
            case TOUCH_NEXT:
                if (mo != null) mc.playNextMessage();
                break;
        }
        invalidate();
    }

    // ---- drawing

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        updateThemeColors();
        titlePaint.setColor(fgColor);
        subtitlePaint.setColor(fgDimColor);
        lyricPaint.setColor(fgColor);
        nextLyricPaint.setColor(ColorUtils.setAlphaComponent(fgColor, 0x66));
        timePaint.setColor(fgDimColor);
        placeholderPaint.setColor(ColorUtils.setAlphaComponent(fgColor, 0x26));
        noteIcon.setColorFilter(new android.graphics.PorterDuffColorFilter(ColorUtils.setAlphaComponent(fgColor, 0xB3), android.graphics.PorterDuff.Mode.SRC_IN));
        pattern.setColor(fgColor);
        final float margin = dp(MARGIN_DP);
        cardRect.set(margin, 0, getWidth() - margin, getHeight() - margin);
        final float scale = bounce.getScale(0.02f);
        canvas.save();
        canvas.scale(scale, scale, cardRect.centerX(), cardRect.centerY());

        final float radius = dp(22);
        canvas.drawRoundRect(cardRect, radius, radius, cardPaint);
        drawGlass(canvas, radius);

        if (patternEmojiId != 0) {
            canvas.save();
            canvas.clipRect(cardRect.left, cardRect.top, cardRect.right, cardRect.top + dp(CARD_HEIGHT_DP));
            for (int i = 0; i < PATTERN.length; i += 4) {
                final float cx = cardRect.right - dp(PATTERN[i]);
                final float cy = cardRect.top + dp(CARD_HEIGHT_DP) * PATTERN[i + 1];
                final float half = dp(PATTERN[i + 2]) / 2f;
                pattern.setAlpha((int) (0xFF * 0.16f * PATTERN[i + 3] * (1f - expand * .6f)));
                pattern.setBounds((int) (cx - half), (int) (cy - half), (int) (cx + half), (int) (cy + half));
                pattern.draw(canvas);
            }
            canvas.restore();
        }

        final float coverSize = dp(64);
        final float coverLeft = cardRect.left + dp(12);
        final float coverTop = cardRect.top + dp(CARD_HEIGHT_DP) / 2f - coverSize / 2f;
        coverRect.set(coverLeft, coverTop, coverLeft + coverSize, coverTop + coverSize);
        if (hasCover) {
            coverReceiver.setImageCoords(coverRect.left, coverRect.top, coverSize, coverSize);
            coverReceiver.draw(canvas);
        }
        if (!hasCover || !coverReceiver.hasImageLoaded()) {
            canvas.drawRoundRect(coverRect, dp(10), dp(10), placeholderPaint);
            final int iconSize = dp(26);
            noteIcon.setBounds(
                (int) (coverRect.centerX() - iconSize / 2f), (int) (coverRect.centerY() - iconSize / 2f),
                (int) (coverRect.centerX() + iconSize / 2f), (int) (coverRect.centerY() + iconSize / 2f)
            );
            noteIcon.draw(canvas);
        }

        final float textLeft = coverRect.right + dp(14);
        // the small play button sits on the right of the closed card
        final float textRight = cardRect.right - dp(16) - (1f - expand) * dp(48);
        final float textWidth = Math.max(0, textRight - textLeft);
        final boolean hasAlbum = !TextUtils.isEmpty(album) && expand < .5f;
        final float lineGap = dp(hasAlbum ? 25 : 27);
        final float firstBaseline = cardRect.top + dp(CARD_HEIGHT_DP) / 2f - (hasAlbum ? lineGap : lineGap / 2f) + dp(6);

        canvas.drawText(TextUtils.ellipsize(title, titlePaint, textWidth, TextUtils.TruncateAt.END).toString(), textLeft, firstBaseline, titlePaint);
        canvas.drawText(TextUtils.ellipsize(author, subtitlePaint, textWidth, TextUtils.TruncateAt.END).toString(), textLeft, firstBaseline + lineGap, subtitlePaint);
        if (hasAlbum) {
            canvas.drawText(TextUtils.ellipsize(album, subtitlePaint, textWidth, TextUtils.TruncateAt.END).toString(), textLeft, firstBaseline + lineGap * 2, subtitlePaint);
        }

        final MessageObject mo = active ? getOwnPlayingMessage() : null;
        final boolean paused = mo == null || MediaController.getInstance().isMessagePaused();
        final float playing = playingProgress.set(paused ? 0f : 1f);

        if (expand < 1f) {
            // closed card: one round play button
            final float a = 1f - expand;
            drawPlayButton(canvas, cardRect.right - dp(36), cardRect.top + dp(CARD_HEIGHT_DP) / 2f, dp(20), playing, a, playBounce);
        }

        if (expand > 0f && mo != null) {
            canvas.save();
            canvas.clipRect(cardRect);
            final int alpha = (int) (0xFF * Math.max(0, (expand - .35f) / .65f));
            drawLyrics(canvas, alpha);
            drawSeekBar(canvas, mo, alpha);
            final float cx = cardRect.centerX(), cy = playCenterY();
            drawPlayButton(canvas, cx, cy, dp(27), playing, alpha / 255f, playBounce);
            drawSkip(canvas, cx - dp(76), cy, false, alpha, prevBounce);
            drawSkip(canvas, cx + dp(76), cy, true, alpha, nextBounce);
            canvas.restore();
            if (!paused) invalidate();
        }

        canvas.restore();
    }

    /** Light falling on glass: a soft sheen on top and a rim brighter at the top edge. */
    private void drawGlass(Canvas canvas, float radius) {
        final int sheen = themeDark ? 0x1FFFFFFF : 0x3DFFFFFF;
        final int rimTop = themeDark ? 0x40FFFFFF : 0x14000000;
        final int rimBottom = themeDark ? 0x0DFFFFFF : 0x0A000000;
        tmpRect.set(cardRect);
        tmpRect.inset(dp(1), dp(1));
        sheenPaint.setShader(new LinearGradient(0, tmpRect.top, 0, tmpRect.top + dp(56),
            sheen, sheen & 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(tmpRect, radius - dp(1), radius - dp(1), sheenPaint);
        tmpRect.set(cardRect);
        tmpRect.inset(dp(.5f), dp(.5f));
        rimPaint.setShader(new LinearGradient(0, tmpRect.top, 0, tmpRect.bottom,
            rimTop, rimBottom, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(tmpRect, radius, radius, rimPaint);
    }

    private void drawLyrics(Canvas canvas, int alpha) {
        final float left = cardRect.left + dp(18);
        final float width = cardRect.width() - dp(36);
        final float top = cardRect.top + dp(CARD_HEIGHT_DP);
        final float currentBaseline = top + dp(10) + dp(18);
        final float nextBaseline = currentBaseline + dp(24);
        if (lyrics == null) {
            final String text = lyricsState == 0 ? getString(R.string.Loading) : getString(R.string.LyricsNotFoundTitle);
            nextLyricPaint.setAlpha((int) (alpha * .4f));
            canvas.drawText(TextUtils.ellipsize(text, nextLyricPaint, width, TextUtils.TruncateAt.END).toString(), left, currentBaseline, nextLyricPaint);
            return;
        }
        final float change = lineChange.set(1f);
        final String current = lineText(lineIndex);
        final String next = lineText(nextNonBlank(lineIndex));
        // the line that just ended slides up and fades out
        if (change < 1f && prevLineIndex >= 0) {
            final String previous = lineText(prevLineIndex);
            lyricPaint.setAlpha((int) (alpha * (1f - change)));
            canvas.drawText(ellipsize(previous, lyricPaint, width), left, currentBaseline - dp(22) * change, lyricPaint);
        }
        lyricPaint.setAlpha((int) (alpha * change));
        canvas.drawText(ellipsize(current, lyricPaint, width), left, currentBaseline + dp(24) * (1f - change), lyricPaint);
        nextLyricPaint.setAlpha((int) (alpha * .42f * change));
        canvas.drawText(ellipsize(next, nextLyricPaint, width), left, nextBaseline + dp(16) * (1f - change), nextLyricPaint);
    }

    private static String ellipsize(String text, TextPaint paint, float width) {
        return TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString();
    }

    private int nextNonBlank(int index) {
        if (lyrics == null) return -1;
        for (int i = Math.max(0, index + 1); i < lyrics.lines.size(); i++) {
            if (!lyrics.lines.get(i).isBlank()) return i;
        }
        return -1;
    }

    private String lineText(int index) {
        if (lyrics == null || index < 0 || index >= lyrics.lines.size()) {
            // before the first line: show a quiet note
            return index < 0 && lyrics != null ? "\u266A" : "";
        }
        return lyrics.lines.get(index).text;
    }

    private void drawSeekBar(Canvas canvas, MessageObject mo, int alpha) {
        final double durationSec = mo.getDuration();
        final long positionMs = getPositionMs(mo);
        float progress = durationSec > 0 ? Math.max(0, Math.min(1f, positionMs / (float) (durationSec * 1000))) : 0;
        if (seekDrag >= 0) progress = seekDrag;
        final float y = seekY();
        final float l = seekLeft(), r = seekRight();
        final float x = l + (r - l) * progress;
        trackPaint.setStrokeWidth(dp(seekDrag >= 0 ? 6 : 4));
        trackPaint.setColor(fgColor);
        trackPaint.setAlpha((int) (alpha * 0.2f));
        canvas.drawLine(l, y, r, y, trackPaint);
        trackPaint.setColor(fgColor);
        trackPaint.setAlpha(alpha);
        if (x > l) canvas.drawLine(l, y, x, y, trackPaint);
        buttonPaint.setColor(fgColor);
        buttonPaint.setAlpha(alpha);
        canvas.drawCircle(x, y, dp(seekDrag >= 0 ? 8 : 6), buttonPaint);

        final long shownMs = seekDrag >= 0 ? (long) (seekDrag * durationSec * 1000) : positionMs;
        timePaint.setAlpha((int) (alpha * .6f));
        final float timeY = y + dp(22);
        canvas.drawText(formatTime(shownMs / 1000), l, timeY, timePaint);
        final String total = "-" + formatTime(Math.max(0, (long) durationSec - shownMs / 1000));
        canvas.drawText(total, r - timePaint.measureText(total), timeY, timePaint);
    }

    private static String formatTime(long seconds) {
        return String.format(java.util.Locale.US, "%d:%02d", seconds / 60, seconds % 60);
    }

    /** White circle with a dark icon: on white things are black. */
    private void drawPlayButton(Canvas canvas, float cx, float cy, float r, float playing, float alpha, ButtonBounce b) {
        if (alpha <= 0) return;
        final float s = b.getScale(0.1f);
        canvas.save();
        canvas.scale(s, s, cx, cy);
        buttonPaint.setColor(btnFillColor);
        buttonPaint.setAlpha((int) (0xFF * alpha));
        canvas.drawCircle(cx, cy, r, buttonPaint);
        iconPaint.setColor(btnIconColor);
        iconPaint.setAlpha((int) (0xFF * alpha));
        final float size = r * .78f;
        // morph from a triangle (play) to two bars (pause)
        if (playing < 1f) {
            final float a = 1f - playing;
            iconPaint.setAlpha((int) (0xFF * alpha * a));
            iconPath.reset();
            final float h = size * .5f;
            iconPath.moveTo(cx - h * .7f + h * .15f, cy - h);
            iconPath.lineTo(cx + h * .95f + h * .15f, cy);
            iconPath.lineTo(cx - h * .7f + h * .15f, cy + h);
            iconPath.close();
            canvas.drawPath(iconPath, iconPaint);
        }
        if (playing > 0f) {
            iconPaint.setAlpha((int) (0xFF * alpha * playing));
            final float bw = size * .22f, bh = size * .52f, gap = size * .14f;
            tmpRect.set(cx - gap - bw, cy - bh, cx - gap, cy + bh);
            canvas.drawRoundRect(tmpRect, bw / 3f, bw / 3f, iconPaint);
            tmpRect.set(cx + gap, cy - bh, cx + gap + bw, cy + bh);
            canvas.drawRoundRect(tmpRect, bw / 3f, bw / 3f, iconPaint);
        }
        canvas.restore();
    }

    /** Two small triangles and a bar, white on the dark card. */
    private void drawSkip(Canvas canvas, float cx, float cy, boolean next, int alpha, ButtonBounce b) {
        final float s = b.getScale(0.12f);
        canvas.save();
        canvas.scale(s, s, cx, cy);
        if (b.isPressed()) {
            buttonPaint.setColor(fgColor);
            buttonPaint.setAlpha((int) (alpha * .12f));
            canvas.drawCircle(cx, cy, dp(24), buttonPaint);
        }
        if (!next) {
            canvas.scale(-1, 1, cx, cy);
        }
        iconPaint.setColor(fgColor);
        iconPaint.setAlpha(alpha);
        final float h = dp(8);
        final float w = dp(9);
        iconPath.reset();
        iconPath.moveTo(cx - w - dp(2), cy - h);
        iconPath.lineTo(cx - dp(2), cy);
        iconPath.lineTo(cx - w - dp(2), cy + h);
        iconPath.close();
        iconPath.moveTo(cx - dp(2), cy - h);
        iconPath.lineTo(cx + w - dp(2), cy);
        iconPath.lineTo(cx - dp(2), cy + h);
        iconPath.close();
        canvas.drawPath(iconPath, iconPaint);
        tmpRect.set(cx + w - dp(1), cy - h, cx + w + dp(1.5f), cy + h);
        canvas.drawRoundRect(tmpRect, dp(1), dp(1), iconPaint);
        canvas.restore();
    }
}
