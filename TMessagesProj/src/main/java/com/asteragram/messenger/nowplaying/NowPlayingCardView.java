package com.asteragram.messenger.nowplaying;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * AsteraGram: a Spotify-styled "now playing" card shown on another user's profile. It fetches the
 * user's current track from {@link AsteraNowPlaying}; while there is nothing playing it collapses to
 * zero height, so the profile looks unchanged. Tapping it opens a Spotify search for the track.
 */
public class NowPlayingCardView extends FrameLayout {

    private static final int SPOTIFY_GREEN = 0xFF1DB954;

    private final LinearLayout content;
    private final TextView label;
    private final TextView track;
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private long userId;
    private String lastTitle, lastArtist;
    private boolean hasTrack;

    public NowPlayingCardView(Context context) {
        super(context);
        setWillNotDraw(false);

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(11), AndroidUtilities.dp(16), AndroidUtilities.dp(11));

        label = new TextView(context);
        label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12);
        label.setTypeface(AndroidUtilities.bold());
        label.setTextColor(SPOTIFY_GREEN);
        label.setText("\u266A  " + LocaleController.getString(R.string.AsteraNowPlayingListening));
        content.addView(label, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        track = new TextView(context);
        track.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15);
        track.setTypeface(AndroidUtilities.bold());
        track.setMaxLines(2);
        track.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(track, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 12, 2, 12, 6));

        setOnClickListener(v -> {
            if (!hasTrack) return;
            try {
                Browser.openUrl(getContext(), AsteraNowPlaying.spotifySearchUrl(lastTitle, lastArtist));
            } catch (Throwable ignore) {
            }
        });
        collapse();
    }

    public void setUserId(long id) {
        if (id == userId && hasTrack) {
            return;
        }
        userId = id;
        if (id == 0) {
            collapse();
            return;
        }
        AsteraNowPlaying.fetch(id, trackResult -> {
            if (userId != id) {
                return;
            }
            if (trackResult == null || TextUtils.isEmpty(trackResult.title)) {
                collapse();
            } else {
                show(trackResult.title, trackResult.artist);
            }
        });
    }

    private void collapse() {
        hasTrack = false;
        content.setVisibility(GONE);
        setClickable(false);
        setLayoutHeight(0);
    }

    private void show(String title, String artist) {
        hasTrack = true;
        lastTitle = title;
        lastArtist = artist;
        String text = TextUtils.isEmpty(artist) ? title : title + "  \u2022  " + artist;
        track.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        track.setText(text);
        content.setVisibility(VISIBLE);
        setClickable(true);
        setLayoutHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void setLayoutHeight(int height) {
        ViewGroup.LayoutParams lp = getLayoutParams();
        if (lp == null) {
            lp = new RecyclerViewHeight(ViewGroup.LayoutParams.MATCH_PARENT, height);
        } else {
            lp.height = height;
        }
        setLayoutParams(lp);
        requestLayout();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!hasTrack) {
            return;
        }
        final int bg = Theme.getColor(Theme.key_windowBackgroundWhite) | 0xFF000000;
        final boolean dark = ColorUtils.calculateLuminance(bg) < .5f;
        rect.set(AndroidUtilities.dp(12), AndroidUtilities.dp(2), getWidth() - AndroidUtilities.dp(12), getHeight() - AndroidUtilities.dp(6));
        // a soft Spotify-green tinted glass card
        cardPaint.setStyle(Paint.Style.FILL);
        cardPaint.setColor(com.asteragram.messenger.utils.ui.AsteraScreen.isActive()
            ? ColorUtils.setAlphaComponent(SPOTIFY_GREEN, dark ? 0x33 : 0x26)
            : ColorUtils.blendARGB(bg, SPOTIFY_GREEN, dark ? 0.22f : 0.12f) & 0xF5FFFFFF);
        canvas.drawRoundRect(rect, AndroidUtilities.dp(18), AndroidUtilities.dp(18), cardPaint);
        cardPaint.setStyle(Paint.Style.STROKE);
        cardPaint.setStrokeWidth(AndroidUtilities.dp(1));
        cardPaint.setColor(ColorUtils.setAlphaComponent(SPOTIFY_GREEN, dark ? 0x40 : 0x33));
        rect.inset(AndroidUtilities.dp(.5f), AndroidUtilities.dp(.5f));
        canvas.drawRoundRect(rect, AndroidUtilities.dp(18), AndroidUtilities.dp(18), cardPaint);
    }

    // helper so we can create a layout param when none is set yet
    private static class RecyclerViewHeight extends androidx.recyclerview.widget.RecyclerView.LayoutParams {
        RecyclerViewHeight(int w, int h) {
            super(w, h);
        }
    }
}
