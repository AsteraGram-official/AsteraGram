/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.updater;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.util.TypedValue;
import android.text.TextUtils;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.IUpdateLayout;
import org.telegram.ui.LaunchActivity;

import static org.telegram.messenger.AndroidUtilities.dp;

public class UpdateLayout extends IUpdateLayout {
    private final Activity activity;
    private final ViewGroup container;
    private FrameLayout root;
    private LinearLayout pill;
    private RadialProgressView progress;
    private ImageView icon;
    private TextView label;
    private int lastAccent, lastTextColor;
    private boolean colorsSet;

    public UpdateLayout(Activity activity, ViewGroup container) {
        super(activity, container);
        this.activity = activity;
        this.container = container;
    }

    @Override
    public void createUpdateUI(int currentAccount) {
        if (root != null || container == null) return;
        root = new FrameLayout(activity);
        root.setVisibility(View.GONE);
        root.setPadding(0, 0, 0, container.getPaddingBottom());
        container.addView(root, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 44, Gravity.BOTTOM));

        pill = new LinearLayout(activity);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(13), 0, dp(13), 0);
        root.addView(pill, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 34, Gravity.CENTER));
        progress = new RadialProgressView(activity);
        progress.setSize(dp(21));
        pill.addView(progress, LayoutHelper.createLinear(25, 25));
        icon = new ImageView(activity);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        pill.addView(icon, LayoutHelper.createLinear(25, 25));

        label = new TextView(activity);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        label.setTypeface(AndroidUtilities.bold());
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setMaxWidth(dp(225));
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        lp.setMarginStart(dp(6));
        pill.addView(label, lp);
        pill.setOnClickListener(v -> {
            if (activity instanceof LaunchActivity launch) AsteraReleaseNotifier.openActiveDownload(launch);
        });
    }

    @Override
    public void updateAppUpdateViews(int account, boolean animated) {
        if (container == null) return;
        AsteraReleaseNotifier.Release release = AsteraReleaseNotifier.activeDownload(activity);
        if (release == null) {
            if (root != null) root.setVisibility(View.GONE);
            return;
        }
        AsteraReleaseDownload.Snapshot state = AsteraReleaseDownload.getState(activity, release.asset);
        if (state.status == AsteraReleaseDownload.Status.IDLE) {
            if (root != null) root.setVisibility(View.GONE);
            return;
        }
        createUpdateUI(account);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton);
        int surface = Theme.getColor(Theme.key_windowBackgroundWhite) | 0xff000000;
        if (ColorUtils.calculateContrast(accent, surface) < 1.3) accent = ColorUtils.blendARGB(surface, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), .16f);
        int accentText = AsteraReleaseUi.readableColor(Theme.getColor(Theme.key_featuredStickers_buttonText), accent);
        if (!colorsSet || lastAccent != accent || lastTextColor != accentText) {
            colorsSet = true;
            lastAccent = accent;
            lastTextColor = accentText;
            pill.setBackground(Theme.createRoundRectDrawable(dp(17), accent));
            label.setTextColor(accentText);
            icon.setColorFilter(accentText);
            progress.setProgressColor(accentText);
        }
        boolean busy = state.status == AsteraReleaseDownload.Status.DOWNLOADING || state.status == AsteraReleaseDownload.Status.VERIFYING;
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        icon.setVisibility(busy ? View.GONE : View.VISIBLE);
        if (busy) {
            progress.setNoProgress(state.status == AsteraReleaseDownload.Status.VERIFYING);
            if (state.status == AsteraReleaseDownload.Status.DOWNLOADING) progress.setProgress(state.progress);
        } else {
            icon.setImageResource(state.status == AsteraReleaseDownload.Status.READY ? R.drawable.msg_text_check : R.drawable.msg_download);
        }
        String nextLabel = state.status == AsteraReleaseDownload.Status.READY && state.error == null ? AsteraReleaseUi.stateText(state) : AsteraReleaseUi.buttonText(state);
        if (!TextUtils.equals(nextLabel, label.getText())) {
            label.setText(nextLabel);
            pill.setContentDescription(label.getText());
        }
        root.setVisibility(View.VISIBLE);
    }
}
