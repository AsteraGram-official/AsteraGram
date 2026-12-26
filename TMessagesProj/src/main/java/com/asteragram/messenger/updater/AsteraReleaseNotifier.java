package com.asteragram.messenger.updater;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.LaunchActivity;

import java.io.ByteArrayOutputStream;
import java.lang.ref.WeakReference;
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
    private static final long REMIND_INTERVAL = TimeUnit.HOURS.toMillis(3);
    private static final long CACHE_INTERVAL = TimeUnit.HOURS.toMillis(24);
    private static final int MAX_RESPONSE = 512 * 1024;
    private static final ArrayList<Browser.Progress> progressListeners = new ArrayList<>();
    private static boolean checking, forceRequested, foregroundCounted, cachedLoaded;
    private static Release cachedRelease, downloadRelease;
    private static long cachedAt;
    private static WeakReference<DialogsActivity> bannerOwner = new WeakReference<>(null);
    private static WeakReference<View> bannerView = new WeakReference<>(null);
    private static String bannerTag;
    private static final Runnable periodicCheck = () -> {
        LaunchActivity activity = LaunchActivity.instance;
        if (canShow(activity)) check(activity, false, null);
    };

    private AsteraReleaseNotifier() {}

    static final class Release {
        final String tag, notes;
        final AsteraReleaseVersion version;
        final AsteraReleaseDownload.Asset asset;

        Release(String tag, String notes, AsteraReleaseVersion version, AsteraReleaseDownload.Asset asset) {
            this.tag = tag;
            this.notes = notes;
            this.version = version;
            this.asset = asset;
        }

        String label() {
            return "AsteraGram " + version.displayVersion() + " • " + (BuildVars.IS_LITE_VERSION ? "Lite" : "Full");
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("astera_release_notifier", Context.MODE_PRIVATE);
    }

    public static void onBackground() {
        foregroundCounted = false;
        AndroidUtilities.cancelRunOnUIThread(periodicCheck);
    }

    public static void onHomeVisible() {
        LaunchActivity activity = LaunchActivity.instance;
        if (canShow(activity)) check(activity, false, null);
    }

    private static void scheduleCheck() {
        AndroidUtilities.cancelRunOnUIThread(periodicCheck);
        AndroidUtilities.runOnUIThread(periodicCheck, CHECK_INTERVAL);
    }

    private static boolean canShow(LaunchActivity activity) {
        return activity != null && LaunchActivity.isResumed && !activity.isFinishing() && !activity.isDestroyed() && !SharedConfig.isWaitingForPasscodeEnter && !SharedConfig.appLocked;
    }

    public static void check(LaunchActivity activity, boolean force, Browser.Progress progress) {
        if (BuildVars.PM_BUILD || activity == null || activity.isFinishing() || activity.isDestroyed() || (!force && !canShow(activity))) {
            if (progress != null) progress.end();
            return;
        }
        SharedPreferences prefs = preferences(activity);
        if (canShow(activity)) {
            if (!foregroundCounted) {
                foregroundCounted = true;
                prefs.edit().putLong("entry_count", prefs.getLong("entry_count", 0) + 1).apply();
            }
            scheduleCheck();
        }
        loadCache(prefs);
        AsteraReleaseDownload.setListener(AsteraReleaseNotifier::downloadChanged);
        if (canShow(activity)) AsteraReleaseDownload.resumeInForeground(activity);
        Release active = activeDownload(activity);
        if (active != null) AsteraReleaseDownload.maybeInstall(activity, active.asset);
        final long now = System.currentTimeMillis();
        if (!force && (active != null || cachedRelease != null && isRecent(now, cachedAt, CACHE_INTERVAL))) maybeShowBanner(activity, prefs, active != null ? active : cachedRelease);
        if (checking) {
            if (force) forceRequested = true;
            if (progress != null) {
                progress.init();
                progressListeners.add(progress);
            }
            return;
        }
        if (!force && (isRecent(now, prefs.getLong("last_success", 0), CHECK_INTERVAL) || isRecent(now, prefs.getLong("last_attempt", 0), RETRY_INTERVAL))) return;
        checking = true;
        forceRequested = force;
        prefs.edit().putLong("last_attempt", now).apply();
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
                LaunchActivity current = LaunchActivity.instance;
                if (result != null) {
                    cachedRelease = result;
                    cachedAt = System.currentTimeMillis();
                    saveCache(prefs, result);
                    prefs.edit().putLong("last_success", cachedAt).apply();
                    if (canShow(current)) {
                        if (manual) {
                            if (isNewer(result)) showDetails(current, result);
                            else showMessage(current, R.string.YourVersionIsLatest);
                        } else {
                            maybeShowBanner(current, prefs, result);
                        }
                    }
                    notifyUpdateLayout();
                } else if (manual && canShow(current)) {
                    if (cachedRelease != null && isNewer(cachedRelease) && isRecent(System.currentTimeMillis(), cachedAt, CACHE_INTERVAL)) showDetails(current, cachedRelease);
                    else showMessage(current, R.string.ErrorOccurred);
                }
            });
        }, "AsteraReleaseCheck").start();
    }

    private static boolean isRecent(long now, long time, long interval) {
        return time > 0 && now >= time && now - time < interval;
    }

    private static boolean isNewer(Release release) {
        return release != null && release.version.newerThan(BuildVars.BUILD_VERSION_STRING, BuildConfig.ASTERAGRAM_RELEASE_BUILD);
    }

    static boolean reminderDue(String tag, String lastTag, long now, long lastTime, long entries, long lastEntry) {
        return !tag.equals(lastTag) || lastTime <= 0 || now < lastTime || now - lastTime >= REMIND_INTERVAL || entries - lastEntry >= 3;
    }

    private static void hideBanner() {
        DialogsActivity owner = bannerOwner.get();
        View view = bannerView.get();
        if (owner != null && view != null) owner.hideAsteraReleasePanel(view);
        bannerOwner.clear();
        bannerView.clear();
        bannerTag = null;
    }

    private static void dismissBanner(SharedPreferences prefs, Release release) {
        LaunchActivity activity = LaunchActivity.instance;
        if (activity != null && AsteraReleaseDownload.isBusy(AsteraReleaseDownload.getState(activity, release.asset).status)) return;
        prefs.edit().putString("notice_tag", release.tag).putLong("notice_time", System.currentTimeMillis()).putLong("notice_entry", prefs.getLong("entry_count", 0)).apply();
        hideBanner();
    }

    private static void maybeShowBanner(LaunchActivity activity, SharedPreferences prefs, Release release) {
        if (!canShow(activity)) return;
        Release active = activeDownload(activity);
        if (active != null) release = active;
        if (!isNewer(release)) {
            hideBanner();
            return;
        }
        BaseFragment current = LaunchActivity.getLastFragmentIncludeMainTabs();
        if (!(current instanceof DialogsActivity) || current.getParentActivity() != activity) return;
        long now = System.currentTimeMillis(), entries = prefs.getLong("entry_count", 0);
        DialogsActivity owner = (DialogsActivity) current;
        AsteraReleaseDownload.Snapshot state = AsteraReleaseDownload.getState(activity, release.asset);
        if (!AsteraReleaseDownload.isBusy(state.status) && !reminderDue(release.tag, prefs.getString("notice_tag", ""), now, prefs.getLong("notice_time", 0), entries, prefs.getLong("notice_entry", 0))) {
            hideBanner();
            return;
        }
        View previous = bannerView.get();
        if (bannerOwner.get() == owner && previous != null && owner.isAsteraReleasePanelVisible(previous) && release.tag.equals(bannerTag)) {
            AsteraReleaseUi.updateBanner(previous, release, state);
            return;
        }
        final Release displayed = release;
        View view = AsteraReleaseUi.createBanner(owner, displayed, state, () -> showDetails(activity, displayed), () -> dismissBanner(prefs, displayed));
        if (view == null) return;
        if (bannerOwner.get() != owner) hideBanner();
        if (owner.showAsteraReleasePanel(view)) {
            bannerOwner = new WeakReference<>(owner);
            bannerView = new WeakReference<>(view);
            bannerTag = release.tag;
            bannerStatus = state.status;
        }
    }

    static Release activeDownload(Context context) {
        if (context == null || BuildVars.PM_BUILD) return null;
        loadCache(preferences(context));
        AsteraReleaseDownload.Asset pending = AsteraReleaseDownload.pendingAsset(context);
        if (pending != null && (downloadRelease == null || !pending.downloadUrl.equals(downloadRelease.asset.downloadUrl) || pending.size != downloadRelease.asset.size || !pending.digest.equals(downloadRelease.asset.digest))) {
            if (cachedRelease != null && pending.downloadUrl.equals(cachedRelease.asset.downloadUrl) && pending.size == cachedRelease.asset.size && pending.digest.equals(cachedRelease.asset.digest)) downloadRelease = cachedRelease;
            else {
                AsteraReleaseVersion version = AsteraReleaseVersion.parse(pending.tag);
                if (version != null) downloadRelease = new Release(pending.tag, "", version, pending);
            }
        }
        if (isNewer(downloadRelease)) {
            AsteraReleaseDownload.Status state = AsteraReleaseDownload.getState(context, downloadRelease.asset).status;
            if (state != AsteraReleaseDownload.Status.IDLE) return downloadRelease;
        }
        return isNewer(cachedRelease) && AsteraReleaseDownload.getState(context, cachedRelease.asset).status != AsteraReleaseDownload.Status.IDLE ? cachedRelease : null;
    }

    static void openActiveDownload(LaunchActivity activity) {
        Release release = activeDownload(activity);
        if (release != null) showDetails(activity, release);
    }

    private static void showDetails(LaunchActivity activity, Release release) {
        if (!canShow(activity) || !isNewer(release)) return;
        Release active = activeDownload(activity);
        if (active != null && !active.tag.equals(release.tag) && AsteraReleaseDownload.isBusy(AsteraReleaseDownload.getState(activity, active.asset).status)) {
            showDetails(activity, active);
            return;
        }
        BaseFragment fragment = LaunchActivity.getLastFragment();
        if (fragment == null || fragment.getParentActivity() != activity || fragment.getVisibleDialog() != null && fragment.getVisibleDialog().isShowing()) return;
        AsteraReleaseUi.showDetails(fragment, release, () -> {
            AsteraReleaseDownload.Snapshot state = AsteraReleaseDownload.getState(activity, release.asset);
            downloadRelease = release;
            saveDownload(preferences(activity), release);
            AsteraReleaseDownload.setListener(AsteraReleaseNotifier::downloadChanged);
            if (state.status == AsteraReleaseDownload.Status.READY) AsteraReleaseDownload.install(activity, release.asset);
            else {
                preferences(activity).edit().remove("notice_tag").remove("notice_time").remove("notice_entry").apply();
                AsteraReleaseDownload.start(activity, release.asset);
            }
            notifyUpdateLayout();
        });
    }

    private static void downloadChanged() {
        LaunchActivity activity = LaunchActivity.instance;
        notifyUpdateLayout();
        AsteraReleaseUi.refreshDetails(activity);
        if (canShow(activity)) {
            Release active = activeDownload(activity);
            if (active != null && AsteraReleaseDownload.getState(activity, active.asset).status == AsteraReleaseDownload.Status.WAITING && !AsteraReleaseDownload.hasWorker()) AsteraReleaseDownload.resumeInForeground(activity);
            if (active != null || cachedRelease != null) maybeShowBanner(activity, preferences(activity), active != null ? active : cachedRelease);
            if (active != null && AsteraReleaseDownload.getState(activity, active.asset).status == AsteraReleaseDownload.Status.READY) {
                AsteraReleaseDownload.maybeInstall(activity, active.asset);
            }
        }
    }

    private static void notifyUpdateLayout() {
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
    }

    private static void showMessage(LaunchActivity activity, int resId) {
        BaseFragment fragment = LaunchActivity.getLastFragment();
        if (fragment != null) BulletinFactory.of(fragment).createSimpleBulletin(R.raw.chats_infotip, LocaleController.getString(resId)).show();
    }

    private static void loadCache(SharedPreferences prefs) {
        if (cachedLoaded) return;
        cachedLoaded = true;
        cachedRelease = readSavedRelease(prefs, "cache");
        cachedAt = prefs.getLong("cache_time", 0);
        downloadRelease = readSavedRelease(prefs, "download");
    }

    private static Release readSavedRelease(SharedPreferences prefs, String prefix) {
        try {
            String tag = prefs.getString(prefix + "_tag", "");
            AsteraReleaseVersion version = AsteraReleaseVersion.parse(tag);
            if (version == null) return null;
            String url = prefs.getString(prefix + "_url", "");
            long size = prefs.getLong(prefix + "_size", 0);
            AsteraReleaseDownload.Asset asset = new AsteraReleaseDownload.Asset(tag, url, size, prefs.getString(prefix + "_digest", ""));
            return new Release(tag, prefs.getString(prefix + "_notes", ""), version, asset);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static SharedPreferences.Editor writeRelease(SharedPreferences prefs, String prefix, Release release) {
        return prefs.edit().putString(prefix + "_tag", release.tag).putString(prefix + "_url", release.asset.downloadUrl)
                .putLong(prefix + "_size", release.asset.size).putString(prefix + "_digest", release.asset.digest)
                .putString(prefix + "_notes", release.notes);
    }

    private static void saveCache(SharedPreferences prefs, Release release) {
        writeRelease(prefs, "cache", release).putLong("cache_time", cachedAt).apply();
    }

    private static void saveDownload(SharedPreferences prefs, Release release) {
        writeRelease(prefs, "download", release).commit();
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
                if (size > 0 && expectedUrl.equals(asset.optString("browser_download_url"))) {
                    String digest = asset.isNull("digest") ? "" : asset.optString("digest", "");
                    String notes = plainNotes(metadata.optString("body", ""));
                    return new Release(tag, notes, version, new AsteraReleaseDownload.Asset(tag, expectedUrl, size, digest));
                }
            }
        }
        throw new IOException("Release APK unavailable");
    }

    static String plainNotes(String body) {
        if (body == null) return "";
        String result = body.substring(0, Math.min(body.length(), 16000)).replace("\r\n", "\n").replace("\r", "\n");
        return result.replaceAll("(?m)^#{1,6}\\s+", "").replaceAll("(?m)^\\s*[-*]\\s+", "• ").replace("**", "").replace("`", "").replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1").trim();
    }
}
