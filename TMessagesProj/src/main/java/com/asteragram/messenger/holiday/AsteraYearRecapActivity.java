package com.asteragram.messenger.holiday;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import com.asteragram.messenger.preferences.BasePreferencesActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public final class AsteraYearRecapActivity extends BasePreferencesActivity {
    private static final long SHARE_FILE_MAX_AGE = 24 * 60 * 60 * 1000L;
    private static final long REMINDER_COOLDOWN = 3 * 60 * 60 * 1000L;
    private static final String REMINDER_PREFERENCES = "astera_holiday_recap";

    private final long userId;
    private LinearLayout content;
    private TextView shareButton;
    private int requestGeneration;
    private boolean exporting;
    private ViewTreeObserver.OnPreDrawListener successfulViewListener;

    public AsteraYearRecapActivity(int account) {
        setCurrentAccount(account);
        userId = UserConfig.getInstance(account).getClientUserId();
    }

    public static boolean hasViewed(int account) {
        long userId = activeUserId(account);
        return userId != 0 && reminderPreferences().getBoolean(reminderKey("viewed", userId), false);
    }

    public static boolean shouldShowReminder(int account) {
        long userId = activeUserId(account);
        if (!AsteraHolidaySeason.isActive() || userId == 0 || !AsteraYearRecap.isSameAccount(account, userId)) {
            return false;
        }
        SharedPreferences preferences = reminderPreferences();
        if (preferences.getBoolean(reminderKey("viewed", userId), false)) {
            return false;
        }
        long dismissedAt = preferences.getLong(reminderKey("dismissed", userId), 0);
        long now = System.currentTimeMillis();
        return dismissedAt <= 0 || dismissedAt > now || now - dismissedAt >= REMINDER_COOLDOWN;
    }

    public static void dismissReminder(int account) {
        long userId = activeUserId(account);
        if (userId != 0 && AsteraYearRecap.isSameAccount(account, userId)) {
            reminderPreferences().edit()
                    .putLong(reminderKey("dismissed", userId), System.currentTimeMillis())
                    .apply();
        }
    }

    private static long activeUserId(int account) {
        return UserConfig.isValidAccount(account) ? UserConfig.getInstance(account).getClientUserId() : 0;
    }

    private static SharedPreferences reminderPreferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences(REMINDER_PREFERENCES, Context.MODE_PRIVATE);
    }

    private static String reminderKey(String name, long userId) {
        return AsteraYearRecap.YEAR + "_" + name + "_" + userId;
    }

    private void markViewed() {
        if (canShow()) {
            reminderPreferences().edit()
                    .putBoolean(reminderKey("viewed", userId), true)
                    .remove(reminderKey("dismissed", userId))
                    .apply();
        }
    }

    @Override
    public String getTitle() {
        return LocaleController.getString(R.string.AsteraYearRecapTitle);
    }

    @Override
    public boolean onFragmentCreate() {
        return canShow() && super.onFragmentCreate();
    }

    @Override
    public View createView(Context context) {
        clearPrivateView();
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(12), dp(12), dp(12), dp(24));
        View root = super.createView(context);
        loadRecap();
        return root;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (content != null) {
            items.add(UItem.asCustomShadow(content, LayoutHelper.WRAP_CONTENT));
        }
    }

    @Override
    public void onResume() {
        boolean valid = canShow();
        if (!valid) {
            clearPrivateView();
        }
        super.onResume();
        if (valid && content != null) {
            content.invalidate();
        }
        if (!valid) {
            finishFragment();
        }
    }

    @Override
    public void onFragmentDestroy() {
        clearPrivateView();
        super.onFragmentDestroy();
    }

    private boolean canShow() {
        return AsteraHolidaySeason.isActive() && AsteraYearRecap.isSameAccount(getCurrentAccount(), userId);
    }

    private boolean canRender(int generation) {
        return !isFinished && !isFinishing() && content != null && requestGeneration == generation && canShow();
    }

    private void clearPrivateView() {
        clearSuccessfulViewListener();
        requestGeneration++;
        shareButton = null;
        exporting = false;
        if (content != null) {
            content.removeAllViews();
            content = null;
        }
    }

    private void loadRecap() {
        if (content == null || !canShow()) {
            return;
        }
        clearSuccessfulViewListener();
        int generation = ++requestGeneration;
        showLoading();
        AsteraYearRecap.load(getCurrentAccount(), userId, snapshot -> {
            if (!canRender(generation)) {
                return;
            }
            content.removeAllViews();
            if (snapshot == null) {
                addText(R.string.AsteraYearRecapUnavailable, true, 18, 48);
                addText(R.string.AsteraYearRecapPrivacy, false, 14, 12);
                addButton(R.string.AsteraYearRecapRetry, this::loadRecap);
            } else if (snapshot.isEmpty()) {
                addText(R.string.AsteraYearRecapEmpty, true, 18, 48);
                addText(R.string.AsteraYearRecapPrivacy, false, 14, 12);
                watchForSuccessfulView(generation);
            } else {
                showSnapshot(snapshot);
                watchForSuccessfulView(generation);
            }
        });
    }

    private void watchForSuccessfulView(int generation) {
        clearSuccessfulViewListener();
        successfulViewListener = () -> {
            if (!canRender(generation)) {
                clearSuccessfulViewListener();
            } else if (!isPaused && content.isShown() && content.isAttachedToWindow()
                    && content.getGlobalVisibleRect(new Rect())) {
                clearSuccessfulViewListener();
                markViewed();
            }
            return true;
        };
        content.getViewTreeObserver().addOnPreDrawListener(successfulViewListener);
        content.invalidate();
    }

    private void clearSuccessfulViewListener() {
        if (successfulViewListener != null && content != null && content.getViewTreeObserver().isAlive()) {
            content.getViewTreeObserver().removeOnPreDrawListener(successfulViewListener);
        }
        successfulViewListener = null;
    }

    private void showLoading() {
        content.removeAllViews();
        RadialProgressView progress = new RadialProgressView(content.getContext(), getResourceProvider());
        content.addView(progress, LayoutHelper.createLinear(48, 48, Gravity.CENTER_HORIZONTAL, 0, 36, 0, 0));
        addText(R.string.AsteraYearRecapLoading, true, 16, 16);
        addText(R.string.AsteraYearRecapPrivacy, false, 14, 8);
    }

    private void showSnapshot(AsteraYearRecap.Snapshot snapshot) {
        Locale locale = LocaleController.getInstance().getCurrentLocale();
        if (locale == null) {
            locale = Locale.getDefault();
        }
        NumberFormat numbers = NumberFormat.getIntegerInstance(locale);
        DateFormat dates = DateFormat.getDateInstance(DateFormat.MEDIUM, locale);
        dates.setTimeZone(snapshot.timeZone);
        String coverage = LocaleController.formatString(R.string.AsteraYearRecapCoverage,
                dates.format(new Date(snapshot.firstDate * 1000L)),
                dates.format(new Date(snapshot.lastDate * 1000L)));
        AsteraYearRecapCard.Content card = new AsteraYearRecapCard.Content(
                LocaleController.getString(R.string.AsteraYearRecapCardTitle),
                LocaleController.getString(R.string.AsteraYearRecapLocalLabel),
                new String[]{
                        LocaleController.getString(R.string.AsteraYearRecapOutgoing),
                        LocaleController.getString(R.string.AsteraYearRecapIncoming),
                        LocaleController.getString(R.string.AsteraYearRecapChats)
                },
                new String[]{numbers.format(snapshot.outgoing), numbers.format(snapshot.incoming), numbers.format(snapshot.dialogs)},
                coverage,
                LocaleController.getString(R.string.AsteraYearRecapCardNote));

        AsteraYearRecapCard cardView = new AsteraYearRecapCard(content.getContext(), card);
        content.addView(cardView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        addText(R.string.AsteraYearRecapPrivacy, false, 14, 20);
        shareButton = addButton(R.string.AsteraYearRecapShare, () -> share(card));
    }

    private void addText(int res, boolean primary, int size, int topMargin) {
        TextView text = new TextView(content.getContext());
        text.setText(LocaleController.getString(res));
        text.setTextSize(size);
        text.setGravity(Gravity.CENTER);
        text.setTextColor(getThemedColor(primary
                ? Theme.key_windowBackgroundWhiteBlackText : Theme.key_windowBackgroundWhiteGrayText4));
        if (primary) {
            text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        content.addView(text, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL, 6, topMargin, 6, 0));
    }

    private TextView addButton(int res, Runnable action) {
        TextView button = new TextView(content.getContext());
        button.setText(LocaleController.getString(res));
        button.setTextSize(16);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setPadding(dp(12), dp(10), dp(12), dp(10));
        button.setTextColor(getThemedColor(Theme.key_featuredStickers_buttonText));
        button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(14),
                getThemedColor(Theme.key_featuredStickers_addButton),
                getThemedColor(Theme.key_featuredStickers_addButtonPressed)));
        button.setOnClickListener(v -> action.run());
        button.setFocusable(true);
        content.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL, 6, 18, 6, 0));
        return button;
    }

    private void share(AsteraYearRecapCard.Content card) {
        if (exporting || isPaused || !canShow() || getParentActivity() == null) {
            return;
        }
        exporting = true;
        int generation = requestGeneration;
        if (shareButton != null) {
            shareButton.setEnabled(false);
        }
        File cache = getParentActivity().getCacheDir();
        final boolean posted = Utilities.globalQueue.postRunnable(() -> {
            File file = null;
            try {
                if (AsteraYearRecap.isSameAccount(getCurrentAccount(), userId)) {
                    file = renderShareFile(cache, card);
                }
            } catch (Exception | OutOfMemoryError error) {
                FileLog.e(error);
            }
            File result = file;
            AndroidUtilities.runOnUIThread(() -> finishShare(generation, result));
        });
        if (!posted) {
            finishShare(generation, null);
        }
    }

    private static File renderShareFile(File cache, AsteraYearRecapCard.Content card) throws IOException {
        File directory = new File(cache, "astera_year_recap");
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Cannot create recap cache");
        }
        long cutoff = System.currentTimeMillis() - SHARE_FILE_MAX_AGE;
        File[] prior = directory.listFiles();
        if (prior != null) {
            for (File file : prior) {
                if (file.isFile() && file.lastModified() < cutoff) {
                    file.delete();
                }
            }
        }
        File file = File.createTempFile("AsteraGram-2026-", ".png", directory);
        Bitmap bitmap = null;
        boolean success = false;
        try {
            bitmap = AsteraYearRecapCard.renderBitmap(card);
            try (FileOutputStream stream = new FileOutputStream(file)) {
                success = bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
            }
            if (!success) {
                throw new IOException("Cannot encode recap");
            }
            return file;
        } finally {
            if (bitmap != null) {
                bitmap.recycle();
            }
            if (!success) {
                file.delete();
            }
        }
    }

    private void finishShare(int generation, File file) {
        if (!canRender(generation)) {
            if (file != null) {
                file.delete();
            }
            return;
        }
        exporting = false;
        if (shareButton != null) {
            shareButton.setEnabled(true);
        }
        Activity activity = getParentActivity();
        if (isPaused || activity == null) {
            if (file != null) {
                file.delete();
            }
            return;
        }
        if (file == null) {
            showShareError();
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(activity, ApplicationLoader.getApplicationId() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri("AsteraGram 2026", uri));
            activity.startActivity(Intent.createChooser(intent, LocaleController.getString(R.string.AsteraYearRecapShare)));
        } catch (Exception error) {
            file.delete();
            FileLog.e(error);
            showShareError();
        }
    }

    private void showShareError() {
        if (getParentActivity() != null) {
            BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.AsteraYearRecapShareFailed)).show();
        }
    }

    private static int dp(float value) {
        return AndroidUtilities.dp(value);
    }
}
