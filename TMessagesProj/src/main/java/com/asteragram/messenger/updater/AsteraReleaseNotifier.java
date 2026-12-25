package com.asteragram.messenger.updater;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

public final class AsteraReleaseNotifier {
    private static final String API = "https://api.github.com/repos/AsteraGram-official/AsteraGram/releases/latest";
    private static final String RELEASES = "https://github.com/AsteraGram-official/AsteraGram/releases";
    private static final long CHECK_INTERVAL = TimeUnit.MINUTES.toMillis(30);
    private static final long RETRY_INTERVAL = TimeUnit.MINUTES.toMillis(15);
    private static final long REMIND_INTERVAL = TimeUnit.HOURS.toMillis(24);
    private static final int MAX_RESPONSE = 512 * 1024;
    private static final ArrayList<Browser.Progress> progressListeners = new ArrayList<>();
    private static boolean checking, forceRequested;
    private static Release cachedRelease;
    private static long cachedAt;

    private AsteraReleaseNotifier() {}

    private static final class Release {
        final String tag, downloadUrl;
        final AsteraReleaseVersion version;
        final long size;

        Release(String tag, String downloadUrl, AsteraReleaseVersion version, long size) {
            this.tag = tag;
            this.downloadUrl = downloadUrl;
            this.version = version;
            this.size = size;
        }
    }

    public static void check(LaunchActivity activity, boolean force, Browser.Progress progress) {
        if (BuildVars.PM_BUILD || activity == null || activity.isFinishing() || activity.isDestroyed() || (!force && (!LaunchActivity.isResumed || SharedConfig.isWaitingForPasscodeEnter || SharedConfig.appLocked))) {
            if (progress != null) progress.end();
            return;
        }

        final SharedPreferences preferences = activity.getSharedPreferences("astera_release_notifier", Context.MODE_PRIVATE);
        final long now = System.currentTimeMillis();
        if (!force && cachedRelease != null && isRecent(now, cachedAt, CHECK_INTERVAL)) {
            if (showRelease(activity, preferences, cachedRelease, false)) {
                preferences.edit().putLong("last_success", cachedAt).apply();
            }
        }
        if (checking) {
            if (force) forceRequested = true;
            if (progress != null) {
                progress.init();
                progressListeners.add(progress);
            }
            return;
        }
        if (!force && (isRecent(now, preferences.getLong("last_success", 0), CHECK_INTERVAL) || isRecent(now, preferences.getLong("last_attempt", 0), RETRY_INTERVAL))) return;
        checking = true;
        forceRequested = force;
        preferences.edit().putLong("last_attempt", now).apply();
        if (progress != null) {
            progress.init();
            progressListeners.add(progress);
        }
        new Thread(() -> {
            Release release = null;
            try {
                release = fetchRelease(BuildVars.IS_LITE_VERSION);
            } catch (Exception e) {
                FileLog.e(e);
            }
            final Release result = release;
            AndroidUtilities.runOnUIThread(() -> {
                checking = false;
                final boolean manual = forceRequested;
                forceRequested = false;
                final ArrayList<Browser.Progress> listeners = new ArrayList<>(progressListeners);
                progressListeners.clear();
                for (Browser.Progress listener : listeners) listener.end();
                final LaunchActivity current = LaunchActivity.instance;
                if (result != null) {
                    cachedRelease = result;
                    cachedAt = System.currentTimeMillis();
                    boolean handled = current != null && showRelease(current, preferences, result, manual);
                    if (handled || !result.version.newerThan(BuildVars.BUILD_VERSION_STRING, BuildConfig.ASTERAGRAM_RELEASE_BUILD)) {
                        preferences.edit().putLong("last_success", cachedAt).apply();
                    }
                } else if (manual && current != null && canShow(current)) {
                    BaseFragment fragment = LaunchActivity.getLastFragment();
                    if (fragment != null) BulletinFactory.of(fragment).createSimpleBulletin(R.raw.chats_infotip, LocaleController.getString(R.string.ErrorOccurred)).show();
                }
            });
        }, "AsteraReleaseCheck").start();
    }

    private static boolean isRecent(long now, long time, long interval) {
        return time > 0 && now >= time && now - time < interval;
    }

    private static boolean canShow(LaunchActivity activity) {
        return LaunchActivity.isResumed && !activity.isFinishing() && !activity.isDestroyed() && !SharedConfig.isWaitingForPasscodeEnter && !SharedConfig.appLocked;
    }

    private static Release fetchRelease(boolean lite) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(API).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("User-Agent", "AsteraGram-Release-Checker");
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) throw new IOException("Release check HTTP " + connection.getResponseCode());
            try (InputStream input = connection.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (output.size() + read > MAX_RESPONSE) throw new IOException("Release metadata too large");
                    output.write(buffer, 0, read);
                }
                return parseRelease(new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8)), lite);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static Release parseRelease(JSONObject metadata, boolean lite) throws Exception {
        if (metadata.optBoolean("draft", true) || metadata.optBoolean("prerelease", true)) throw new IOException("Not a public stable release");
        String tag = metadata.optString("tag_name", "");
        AsteraReleaseVersion version = AsteraReleaseVersion.parse(tag);
        if (version == null) throw new IOException("Invalid release version");
        String assetName = lite ? "AsteraGram-Lite.apk" : "AsteraGram-Full.apk";
        String expectedUrl = RELEASES + "/download/" + tag + "/" + assetName;
        JSONArray assets = metadata.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null || !assetName.equals(asset.optString("name")) || !"uploaded".equals(asset.optString("state"))) continue;
                long size = asset.optLong("size", 0);
                if (size > 0 && expectedUrl.equals(asset.optString("browser_download_url"))) return new Release(tag, expectedUrl, version, size);
            }
        }
        throw new IOException("Release APK unavailable");
    }

    private static boolean showRelease(LaunchActivity activity, SharedPreferences preferences, Release release, boolean force) {
        if (!canShow(activity)) return false;
        BaseFragment fragment = LaunchActivity.getLastFragment();
        if (fragment == null || fragment.getParentActivity() != activity) return false;
        if (!release.version.newerThan(BuildVars.BUILD_VERSION_STRING, BuildConfig.ASTERAGRAM_RELEASE_BUILD)) {
            if (force) BulletinFactory.of(fragment).createSimpleBulletin(R.raw.chats_infotip, LocaleController.getString(R.string.YourVersionIsLatest)).show();
            return true;
        }
        if (fragment.getVisibleDialog() != null && fragment.getVisibleDialog().isShowing()) return false;
        if (!force && release.tag.equals(preferences.getString("notified_tag", ""))) {
            long remindAt = preferences.getLong("remind_at", 0);
            if (remindAt == 0 || System.currentTimeMillis() < remindAt) return true;
        }
        String variant = BuildVars.IS_LITE_VERSION ? "Lite" : "Full";
        String version = "AsteraGram " + release.version.displayVersion() + " • " + variant;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle(LocaleController.getString(R.string.UpdateAvailable));
        builder.setMessage(LocaleController.formatString(R.string.AppUpdateVersionAndSize, version, AndroidUtilities.formatFileSize(release.size)));
        builder.setPositiveButton(LocaleController.getString(R.string.AppUpdateDownloadNow), (dialog, which) -> Browser.openUrl(activity, release.downloadUrl));
        builder.setNegativeButton(LocaleController.getString(R.string.AppUpdateRemindMeLater), (dialog, which) ->
                preferences.edit().putLong("remind_at", System.currentTimeMillis() + REMIND_INTERVAL).apply());
        if (fragment.showDialog(builder.create()) != null) {
            preferences.edit().putString("notified_tag", release.tag).putLong("remind_at", 0).apply();
            return true;
        }
        return false;
    }
}
