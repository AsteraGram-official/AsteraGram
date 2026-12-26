package com.asteragram.messenger.updater;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import static org.telegram.messenger.AndroidUtilities.dp;

final class AsteraReleaseUi {
    private static BottomSheet detailsSheet;
    private static ButtonWithCounterView detailsButton;
    private static TextView detailsStatus;
    private static AsteraReleaseNotifier.Release detailsRelease;

    private AsteraReleaseUi() {}

    static View createBanner(BaseFragment fragment, AsteraReleaseNotifier.Release release, AsteraReleaseDownload.Snapshot state, Runnable open, Runnable dismiss) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return null;
        BannerLayout layout = new BannerLayout(activity, fragment.getResourceProvider());
        layout.update(release.label(), state);
        layout.setOnClickListener(v -> open.run());
        layout.close.setOnClickListener(v -> dismiss.run());
        return layout;
    }

    static void updateBanner(View view, AsteraReleaseNotifier.Release release, AsteraReleaseDownload.Snapshot state) {
        if (view instanceof BannerLayout) ((BannerLayout) view).update(release.label(), state);
    }

    private static final class BannerLayout extends LinearLayout implements Theme.Colorable {
        final ImageView close;
        private final ImageView icon;
        private final RadialProgressView progress;
        private final TextView title, subtitle;
        private final Theme.ResourcesProvider provider;

        BannerLayout(Context context, Theme.ResourcesProvider provider) {
            super(context);
            this.provider = provider;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(8), dp(3), dp(2), dp(3));
            icon = new ImageView(context);
            icon.setImageResource(R.drawable.msg_download);
            icon.setScaleType(ImageView.ScaleType.CENTER);
            addView(icon, LayoutHelper.createLinear(36, 36));
            progress = new RadialProgressView(context);
            progress.setSize(dp(23));
            addView(progress, LayoutHelper.createLinear(36, 36));
            LinearLayout labels = new LinearLayout(context);
            labels.setOrientation(VERTICAL);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelParams.setMarginStart(dp(6));
            labelParams.setMarginEnd(dp(6));
            addView(labels, labelParams);
            title = text(context, "", 14, Color.WHITE, true);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            subtitle = text(context, "", 12, Color.WHITE, false);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(title);
            labels.addView(subtitle);
            close = new ImageView(context);
            close.setImageResource(R.drawable.msg_close);
            close.setScaleType(ImageView.ScaleType.CENTER);
            close.setContentDescription(LocaleController.getString(R.string.Close));
            addView(close, LayoutHelper.createLinear(44, 44));
            updateColors();
        }

        void update(String version, AsteraReleaseDownload.Snapshot state) {
            boolean busy = AsteraReleaseDownload.isBusy(state.status);
            boolean ready = state.status == AsteraReleaseDownload.Status.READY;
            close.setVisibility(busy ? View.GONE : View.VISIBLE);
            icon.setVisibility(busy ? View.GONE : View.VISIBLE);
            progress.setVisibility(busy ? View.VISIBLE : View.GONE);
            if (busy) {
                progress.setNoProgress(state.status == AsteraReleaseDownload.Status.VERIFYING);
                if (state.status != AsteraReleaseDownload.Status.VERIFYING) progress.setProgress(state.progress);
            } else {
                icon.setImageResource(ready ? R.drawable.msg_text_check : R.drawable.msg_download);
            }
            String next = state.status == AsteraReleaseDownload.Status.WAITING ? LocaleController.formatString(R.string.AppUpdateDownloading, Math.round(state.progress * 100)) : busy ? buttonText(state) : ready ? LocaleController.getString(R.string.AsteraReleaseReady) : state.status == AsteraReleaseDownload.Status.FAILED ? LocaleController.getString(R.string.Retry) : LocaleController.getString(R.string.UpdateAvailable);
            if (!TextUtils.equals(title.getText(), next)) title.setText(next);
            String secondary = state.status == AsteraReleaseDownload.Status.WAITING ? LocaleController.getString(R.string.WaitingForNetwork) : version;
            if (!TextUtils.equals(subtitle.getText(), secondary)) subtitle.setText(secondary);
        }

        @Override
        public void updateColors() {
            int surface = Theme.getColor(Theme.key_windowBackgroundWhite, provider);
            int primary = readableColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, provider), surface);
            int secondary = readableColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, provider), surface);
            icon.setColorFilter(primary);
            progress.setProgressColor(primary);
            title.setTextColor(primary);
            subtitle.setTextColor(secondary);
            close.setColorFilter(secondary);
            close.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(secondary, .12f)));
        }
    }

    static void showDetails(BaseFragment fragment, AsteraReleaseNotifier.Release release, Runnable action) {
        Activity activity = fragment.getParentActivity();
        if (activity == null || detailsSheet != null && detailsSheet.isShowing()) return;
        Theme.ResourcesProvider provider = fragment.getResourceProvider();
        int surface = Theme.getColor(Theme.key_dialogBackground, provider);
        int primary = readableColor(Theme.getColor(Theme.key_dialogTextBlack, provider), surface);
        int secondary = readableColor(Theme.getColor(Theme.key_dialogTextGray3, provider), surface);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, provider);
        int accentText = readableColor(Theme.getColor(Theme.key_featuredStickers_buttonText, provider), accent);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(22), dp(12), dp(22), dp(10));

        ImageView icon = new ImageView(activity);
        icon.setImageResource(R.drawable.msg_download);
        icon.setColorFilter(accentText);
        icon.setBackground(Theme.createRoundRectDrawable(dp(26), accent));
        icon.setScaleType(ImageView.ScaleType.CENTER);
        content.addView(icon, LayoutHelper.createLinear(52, 52, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 12));
        TextView title = text(activity, LocaleController.getString(R.string.UpdateAvailable), 21, primary, true);
        title.setGravity(Gravity.CENTER);
        content.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        TextView version = text(activity, release.label() + " • " + AndroidUtilities.formatFileSize(release.asset.size), 14, secondary, false);
        version.setGravity(Gravity.CENTER);
        content.addView(version, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 16));

        TextView heading = text(activity, LocaleController.getString(R.string.AsteraReleaseChanges), 16, primary, true);
        content.addView(heading, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        ScrollView scroll = new ScrollView(activity) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int limit = Math.max(dp(80), Math.min(dp(300), (int) (AndroidUtilities.displaySize.y * .38f)));
                super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(limit, View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        String language = AsteraReleaseNotes.language();
        String releaseNotes = AsteraReleaseNotes.cached(activity, release, language);
        TextView notes = text(activity, releaseNotes.isEmpty() ? LocaleController.getString(R.string.AsteraReleaseNoChanges) : releaseNotes, 15, primary, false);
        notes.setLineSpacing(dp(3), 1f);
        notes.setTextIsSelectable(false);
        scroll.addView(notes, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        TextView status = text(activity, "", 13, secondary, false);
        status.setGravity(Gravity.CENTER);
        status.setVisibility(View.GONE);
        content.addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        ButtonWithCounterView button = new ButtonWithCounterView(activity, true, provider);
        button.setRound();
        content.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 0, 0, 0));
        BottomSheet sheet = new BottomSheet.Builder(activity, false, provider).setCustomView(content).create();
        detailsSheet = sheet;
        detailsRelease = release;
        detailsButton = button;
        detailsStatus = status;
        button.setOnClickListener(v -> {
            AsteraReleaseDownload.Status state = AsteraReleaseDownload.getState(activity, release.asset).status;
            if (AsteraReleaseDownload.isBusy(state)) return;
            sheet.dismiss();
            action.run();
        });
        refreshDetails(activity);
        if (fragment.showDialog(sheet, dialog -> clearDetails(sheet)) == null) {
            clearDetails(sheet);
        } else {
            AsteraReleaseNotes.translate(activity, fragment.getCurrentAccount(), release, language, translated -> {
                if (detailsSheet == sheet && detailsRelease == release && language.equals(AsteraReleaseNotes.language())) {
                    notes.setText(translated);
                }
            });
        }
    }

    static void refreshDetails(Activity activity) {
        if (activity == null || detailsButton == null || detailsRelease == null) return;
        AsteraReleaseDownload.Snapshot state = AsteraReleaseDownload.getState(activity, detailsRelease.asset);
        boolean busy = AsteraReleaseDownload.isBusy(state.status);
        detailsButton.setText(buttonText(state), false);
        detailsButton.setEnabled(!busy);
        CharSequence status = stateText(state);
        detailsStatus.setText(status);
        detailsStatus.setVisibility(status.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private static void clearDetails(BottomSheet sheet) {
        if (detailsSheet != sheet) return;
        detailsSheet = null;
        detailsButton = null;
        detailsStatus = null;
        detailsRelease = null;
    }

    static String buttonText(AsteraReleaseDownload.Snapshot state) {
        switch (state.status) {
            case DOWNLOADING: return LocaleController.formatString(R.string.AppUpdateDownloading, Math.round(state.progress * 100));
            case WAITING: return LocaleController.getString(R.string.WaitingForNetwork) + " " + Math.round(state.progress * 100) + "%";
            case VERIFYING: return LocaleController.getString(R.string.Checking);
            case FAILED: return LocaleController.getString(R.string.Retry);
            default: return LocaleController.getString(R.string.AppUpdateNow);
        }
    }

    static String stateText(AsteraReleaseDownload.Snapshot state) {
        if (state.error != null) return LocaleController.getString(R.string.AsteraReleaseFailed);
        if (state.status == AsteraReleaseDownload.Status.READY) return LocaleController.getString(R.string.AsteraReleaseReady);
        return "";
    }

    static int readableColor(int foreground, int background) {
        int opaque = ColorUtils.setAlphaComponent(background, 255);
        if (ColorUtils.calculateContrast(foreground, opaque) >= 4.5) return foreground;
        return ColorUtils.calculateContrast(Color.WHITE, opaque) >= ColorUtils.calculateContrast(Color.BLACK, opaque) ? Color.WHITE : Color.BLACK;
    }

    private static TextView text(Context context, CharSequence label, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(label);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setTextColor(color);
        view.setTypeface(bold ? AndroidUtilities.bold() : AndroidUtilities.regular());
        return view;
    }
}
