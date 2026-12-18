/*

 This is the source code of AsteraGram for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.player.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.asteragram.messenger.ExteraConfig;
import com.asteragram.messenger.player.TrackQuery;
import com.asteragram.messenger.player.lyrics.Lyrics;
import com.asteragram.messenger.player.lyrics.LyricsRepository;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Lyrics of the playing track for the classic player (AudioPlayerAlert).
 * Opening this sheet is the user's own request to see the lyrics, so it looks them up online
 * (LRCLIB first, no key needed) even when online lyrics are off in the new player's settings.
 */
public class LyricsSheet extends BottomSheet implements NotificationCenter.NotificationCenterDelegate {

    private final int account;
    private final TextView titleView;
    private final TextView authorView;
    private final LyricsView lyricsView;

    private String lyricsKey;
    private int lyricsRequest;
    private int lastMessageId = Integer.MIN_VALUE;

    public LyricsSheet(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context, false, resourcesProvider);
        account = UserConfig.selectedAccount;
        fixNavigationBar(getThemedColor(Theme.key_dialogBackground));

        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        final TextView header = new TextView(context);
        header.setText(getString(R.string.PlayerLyrics));
        header.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        header.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        header.setTypeface(AndroidUtilities.bold());
        header.setGravity(Gravity.CENTER);
        layout.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 22, 6, 22, 0));

        titleView = new TextView(context);
        titleView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 22, 8, 22, 0));

        authorView = new TextView(context);
        authorView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        authorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        authorView.setGravity(Gravity.CENTER);
        authorView.setSingleLine(true);
        authorView.setEllipsize(TextUtils.TruncateAt.END);
        layout.addView(authorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 22, 2, 22, 6));

        lyricsView = new LyricsView(context, resourcesProvider);
        lyricsView.setProgressMode(ExteraConfig.getLyricsProgress());
        lyricsView.setColors(
            getThemedColor(Theme.key_windowBackgroundWhiteBlackText),
            getThemedColor(Theme.key_windowBackgroundWhiteGrayText),
            getThemedColor(Theme.key_featuredStickers_addButton),
            getThemedColor(Theme.key_featuredStickers_buttonText)
        );
        lyricsView.setDelegate(new LyricsView.Delegate() {
            @Override
            public void onSeekTo(long ms) {
                final MessageObject messageObject = MediaController.getInstance().getPlayingMessageObject();
                if (messageObject != null) {
                    MediaController.getInstance().seekToProgressMs(messageObject, ms);
                    lyricsView.onSeek();
                    if (MediaController.getInstance().isMessagePaused()) {
                        MediaController.getInstance().playMessage(messageObject);
                    }
                }
            }

            @Override
            public void onConsent() {
                lyricsKey = null;
                loadLyrics(true);
            }

            @Override
            public void onRetry() {
                lyricsKey = null;
                loadLyrics(true);
            }
        });
        final int height = (int) (AndroidUtilities.displaySize.y * 0.72f);
        layout.addView(lyricsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        final FrameLayout frame = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            }
        };
        frame.addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        setCustomView(frame);

        updateTrack(true);
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return false;
    }

    @Override
    public void show() {
        super.show();
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.messagePlayingDidStart);
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.messagePlayingDidReset);
    }

    @Override
    public void dismissInternal() {
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.messagePlayingDidStart);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.messagePlayingDidReset);
        super.dismissInternal();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.messagePlayingDidReset) {
            if (MediaController.getInstance().getPlayingMessageObject() == null) {
                dismiss();
            }
            return;
        }
        if (id == NotificationCenter.messagePlayingDidStart) {
            updateTrack(false);
        }
        final MessageObject messageObject = MediaController.getInstance().getPlayingMessageObject();
        if (messageObject == null) {
            return;
        }
        if (messageObject.getId() != lastMessageId) {
            updateTrack(false);
        }
        lyricsView.setPosition(getPositionMs(messageObject), !MediaController.getInstance().isMessagePaused());
    }

    private void updateTrack(boolean force) {
        final MessageObject messageObject = MediaController.getInstance().getPlayingMessageObject();
        if (messageObject == null) {
            titleView.setText(getString(R.string.AudioUnknownTitle));
            authorView.setText("");
            showLyricsState(LyricsView.STATE_NOT_FOUND);
            return;
        }
        if (!force && messageObject.getId() == lastMessageId) {
            return;
        }
        lastMessageId = messageObject.getId();
        final String title = messageObject.getMusicTitle();
        final String author = messageObject.getMusicAuthor();
        titleView.setText(TextUtils.isEmpty(title) ? getString(R.string.AudioUnknownTitle) : title);
        authorView.setText(TextUtils.isEmpty(author) ? getString(R.string.AudioUnknownArtist) : author);
        loadLyrics(false);
    }

    private void loadLyrics(boolean force) {
        final MessageObject messageObject = MediaController.getInstance().getPlayingMessageObject();
        if (messageObject == null) {
            return;
        }
        final TrackQuery query = TrackQuery.forMessage(messageObject);
        final String key = (query != null ? LyricsRepository.key(query) : "") + "\u0002" + messageObject.getId();
        if (!force && key.equals(lyricsKey)) {
            return;
        }
        lyricsKey = key;
        final int request = ++lyricsRequest;
        final Lyrics fromTags = LyricsRepository.fromTags(messageObject);
        if (fromTags != null) {
            showLyrics(fromTags);
            return;
        }
        if (query == null) {
            showLyricsState(LyricsView.STATE_NOT_FOUND);
            return;
        }
        final Lyrics cached = LyricsRepository.getCached(query);
        if (cached != null) {
            showLyrics(cached);
            return;
        }
        if (!force && LyricsRepository.isKnownMissing(query)) {
            showLyricsState(LyricsView.STATE_NOT_FOUND);
            return;
        }
        showLyricsState(LyricsView.STATE_LOADING);
        LyricsRepository.fetch(query, (lyrics, status) -> {
            if (request != lyricsRequest) {
                return;
            }
            if (lyrics != null) {
                showLyrics(lyrics);
            } else {
                showLyricsState(status == LyricsRepository.STATUS_ERROR ? LyricsView.STATE_ERROR : LyricsView.STATE_NOT_FOUND);
            }
        });
    }

    private void showLyrics(Lyrics lyrics) {
        if (lyrics.instrumental) {
            showLyricsState(LyricsView.STATE_INSTRUMENTAL);
            return;
        }
        final String creditName = lyrics.getCreditName();
        final int subtitleMode = ExteraConfig.getLyricsSubtitle();
        int subtitle = LyricsView.SUBTITLE_NONE;
        if (subtitleMode == LyricsView.SUBTITLE_TRANSLATION && lyrics.hasTranslationFor(LocaleController.getInstance().getCurrentLocale())) {
            subtitle = LyricsView.SUBTITLE_TRANSLATION;
        } else if (subtitleMode == LyricsView.SUBTITLE_ROMANIZATION && lyrics.hasRomanization) {
            subtitle = LyricsView.SUBTITLE_ROMANIZATION;
        }
        lyricsView.setLyrics(lyrics, creditName != null ? formatString(R.string.LyricsCredit, creditName) : null, subtitle);
        final MessageObject messageObject = MediaController.getInstance().getPlayingMessageObject();
        if (messageObject != null) {
            lyricsView.setPosition(getPositionMs(messageObject), !MediaController.getInstance().isMessagePaused());
            lyricsView.post(lyricsView::jumpToCurrent);
        }
    }

    private void showLyricsState(int state) {
        switch (state) {
            case LyricsView.STATE_NOT_FOUND:
                lyricsView.setState(state, getString(R.string.LyricsNotFoundTitle), getString(R.string.LyricsNotFoundText), null);
                break;
            case LyricsView.STATE_INSTRUMENTAL:
                lyricsView.setState(state, getString(R.string.LyricsInstrumentalTitle), getString(R.string.LyricsInstrumentalText), null);
                break;
            case LyricsView.STATE_ERROR:
                lyricsView.setState(state, getString(R.string.LyricsErrorTitle), getString(R.string.LyricsErrorText), getString(R.string.Retry));
                break;
            default:
                lyricsView.setState(state, null, null, null);
                break;
        }
    }

    private static long getPositionMs(MessageObject messageObject) {
        final long position = MediaController.getInstance().getProgressMs(messageObject);
        if (position >= 0) {
            return position;
        }
        if (messageObject.audioProgressMs > 0) {
            return messageObject.audioProgressMs;
        }
        return (long) (messageObject.audioProgress * messageObject.getDuration() * 1000);
    }
}
