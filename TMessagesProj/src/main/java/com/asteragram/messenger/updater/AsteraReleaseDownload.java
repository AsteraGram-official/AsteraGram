package com.asteragram.messenger.updater;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.LaunchActivity;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

public final class AsteraReleaseDownload {
    private static final String RELEASES = "https://github.com/AsteraGram-official/AsteraGram/releases/download/";
    private static final long MAX_SIZE = 512L * 1024L * 1024L;
    private static final Pattern TAG = Pattern.compile("^v?[0-9]{1,5}\\.[0-9]{1,5}\\.[0-9]{1,5}(?:-build[1-9][0-9]{0,8})?$");
    private static final Pattern SHA = Pattern.compile("^[0-9a-f]{64}$");
    private static final Object LOCK = new Object();
    private static final Snapshot IDLE = new Snapshot(Status.IDLE, 0, null);
    private static String jobKey, pendingInstallKey, permissionKey;
    private static Snapshot snapshot = IDLE;
    private static volatile Runnable listener;
    private static boolean workerRunning;
    private static volatile boolean pauseRequested;
    private static final String JOB_PREFS = "astera_release_job";
    private static final Pattern CONTENT_RANGE = Pattern.compile("^bytes ([0-9]{1,12})-([0-9]{1,12})/([0-9]{1,12})$");

    private AsteraReleaseDownload() {}

    public enum Status { IDLE, DOWNLOADING, WAITING, VERIFYING, READY, FAILED }

    public static boolean isBusy(Status status) {
        return status == Status.DOWNLOADING || status == Status.WAITING || status == Status.VERIFYING;
    }

    public static final class Snapshot {
        public final Status status;
        public final float progress;
        public final String error;

        private Snapshot(Status status, float progress, String error) {
            this.status = status;
            this.progress = Math.max(0f, Math.min(1f, progress));
            this.error = error;
        }
    }

    public static final class Asset {
        public final String tag, downloadUrl, digest;
        public final long size;
        private final String key;

        public Asset(String tag, String downloadUrl, long size, String digest) {
            String variant = BuildVars.IS_LITE_VERSION ? "Lite" : "Full";
            if (tag == null || !TAG.matcher(tag).matches() || size <= 0 || size > MAX_SIZE || !(RELEASES + tag + "/AsteraGram-" + variant + ".apk").equals(downloadUrl)) {
                throw new IllegalArgumentException("Invalid release asset");
            }
            String normalized = digest == null ? "" : digest.trim().toLowerCase(Locale.ROOT);
            boolean hasDigest = !normalized.isEmpty();
            if (normalized.startsWith("sha256:")) normalized = normalized.substring(7);
            if (hasDigest && !SHA.matcher(normalized).matches()) throw new IllegalArgumentException("Invalid release digest");
            this.tag = tag;
            this.downloadUrl = downloadUrl;
            this.size = size;
            this.digest = normalized;
            this.key = hex(sha256().digest((downloadUrl + "|" + size + "|" + normalized).getBytes(StandardCharsets.UTF_8)));
        }
    }

    private static final class Failure extends IOException {
        final String code;

        Failure(String code) {
            super(code);
            this.code = code;
        }
    }

    public static void setListener(Runnable callback) {
        listener = callback;
    }

    public static Snapshot getState(Context context, Asset asset) {
        if (context == null || asset == null) return IDLE;
        synchronized (LOCK) {
            if (asset.key.equals(jobKey) && busy()) return snapshot;
            File file = apkFile(context, asset);
            if (file.isFile() && file.length() == asset.size) {
                return new Snapshot(Status.READY, 1, asset.key.equals(jobKey) && snapshot.status == Status.READY ? snapshot.error : null);
            }
            if (asset.key.equals(jobKey) && snapshot.status == Status.FAILED) return snapshot;
            Asset pending = pendingAsset(context);
            if (pending != null && asset.key.equals(pending.key)) {
                return new Snapshot(Status.WAITING, fraction(partialFile(context, asset).length(), asset.size), null);
            }
            return IDLE;
        }
    }

    public static boolean start(Context context, Asset asset) {
        if (context == null || asset == null || BuildVars.PM_BUILD) return false;
        Context app = context.getApplicationContext();
        if (!startWorker(app, asset, true)) return false;
        AsteraReleaseService.ensureStarted(app);
        return true;
    }

    static boolean resumePending(Context context) {
        Asset asset = pendingAsset(context);
        if (asset == null || BuildVars.PM_BUILD) return false;
        AsteraReleaseVersion version = AsteraReleaseVersion.parse(asset.tag);
        if (version == null || !version.newerThan(BuildVars.BUILD_VERSION_STRING, org.telegram.messenger.BuildConfig.ASTERAGRAM_RELEASE_BUILD)) {
            clearPending(context, asset);
            return false;
        }
        if (getState(context, asset).status == Status.READY) {
            clearPending(context, asset);
            return false;
        }
        return startWorker(context.getApplicationContext(), asset, false);
    }

    static void resumeInForeground(Context context) {
        if (resumePending(context)) AsteraReleaseService.ensureStarted(context.getApplicationContext());
    }

    static Asset pendingAsset(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(JOB_PREFS, Context.MODE_PRIVATE);
        if (!prefs.contains("tag")) return null;
        try {
            return new Asset(prefs.getString("tag", ""), prefs.getString("url", ""),
                    prefs.getLong("size", 0), prefs.getString("digest", ""));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static void clearPending(Context context, Asset asset) {
        Asset pending = pendingAsset(context);
        if (pending != null && pending.key.equals(asset.key)) {
            context.getSharedPreferences(JOB_PREFS, Context.MODE_PRIVATE).edit().clear().commit();
        }
    }

    private static boolean startWorker(Context app, Asset asset, boolean remember) {
        synchronized (LOCK) {
            if (workerRunning || snapshot.status == Status.VERIFYING || getState(app, asset).status == Status.READY) return false;
            if (remember && !app.getSharedPreferences(JOB_PREFS, Context.MODE_PRIVATE).edit()
                    .putString("tag", asset.tag).putString("url", asset.downloadUrl)
                    .putLong("size", asset.size).putString("digest", asset.digest).commit()) return false;
            jobKey = asset.key;
            pendingInstallKey = null;
            permissionKey = null;
            pauseRequested = false;
            workerRunning = true;
            snapshot = new Snapshot(Status.DOWNLOADING, fraction(partialFile(app, asset).length(), asset.size), null);
        }
        notifyChange();
        new Thread(() -> download(app, asset), "AsteraReleaseDownload").start();
        return true;
    }

    static Snapshot currentSnapshot() {
        synchronized (LOCK) { return snapshot; }
    }

    static boolean hasWorker() {
        synchronized (LOCK) { return workerRunning; }
    }

    static void pauseWorker() {
        pauseRequested = true;
    }

    public static boolean maybeInstall(Activity activity, Asset asset) {
        if (asset == null || !canShow(activity)) return false;
        synchronized (LOCK) {
            boolean downloadedNow = asset.key.equals(pendingInstallKey);
            boolean permissionGranted = asset.key.equals(permissionKey) && canInstall(activity);
            if ((!downloadedNow && !permissionGranted) || busy()) return false;
        }
        return install(activity, asset);
    }

    public static boolean install(Activity activity, Asset asset) {
        if (asset == null || BuildVars.PM_BUILD || !canShow(activity)) return false;
        Context app = activity.getApplicationContext();
        File file = apkFile(app, asset);
        synchronized (LOCK) {
            if (busy() || !file.isFile() || file.length() != asset.size) return false;
            jobKey = asset.key;
            pendingInstallKey = null;
            permissionKey = null;
            snapshot = new Snapshot(Status.VERIFYING, 1, null);
        }
        notifyChange();
        WeakReference<Activity> reference = new WeakReference<>(activity);
        new Thread(() -> {
            try {
                verifyFile(app, file, asset, true);
                AndroidUtilities.runOnUIThread(() -> finishInstall(reference.get(), asset, file));
            } catch (Exception e) {
                file.delete();
                setState(asset, Status.FAILED, 0, errorCode(e, "APK"));
            }
        }, "AsteraReleaseVerify").start();
        return true;
    }

    private static boolean busy() {
        return workerRunning || snapshot.status == Status.VERIFYING;
    }

    private static boolean canShow(Activity activity) {
        return activity != null && LaunchActivity.instance == activity && !activity.isFinishing() && !activity.isDestroyed() && LaunchActivity.isResumed && !ApplicationLoader.mainInterfacePaused && !SharedConfig.appLocked && !SharedConfig.isWaitingForPasscodeEnter;
    }

    private static boolean canInstall(Context context) {
        return Build.VERSION.SDK_INT < 26 || context.getPackageManager().canRequestPackageInstalls();
    }

    private static File apkFile(Context context, Asset asset) {
        return new File(new File(context.getFilesDir(), "cache/astera-release-updates"), asset.key + ".apk");
    }

    private static File partialFile(Context context, Asset asset) {
        return new File(apkFile(context, asset).getParentFile(), asset.key + ".part");
    }

    private static float fraction(long received, long size) {
        return Math.max(0f, Math.min(1f, (float) ((double) received / size)));
    }

    private static void download(Context context, Asset asset) {
        File file = apkFile(context, asset);
        File directory = file.getParentFile();
        File partial = partialFile(context, asset);
        File staged = new File(directory, asset.key + ".staged.apk");
        String failure = null;
        boolean completed = false;
        try {
            if (!directory.isDirectory() && !directory.mkdirs()) throw new Failure("STORAGE");
            if (staged.isFile() && staged.length() == asset.size && !partial.exists() && !staged.renameTo(partial)) throw new Failure("STORAGE");
            if (staged.exists() && !staged.delete()) throw new Failure("STORAGE");
            if (partial.length() > asset.size && !partial.delete()) throw new Failure("STORAGE");
            long delay = 1000;
            while (!pauseRequested && partial.length() < asset.size) {
                long before = partial.length();
                long available = directory.getUsableSpace();
                if (available > 0 && available < asset.size - before + 8L * 1024L * 1024L) throw new Failure("STORAGE");
                try {
                    transfer(asset, partial);
                    delay = 1000;
                } catch (Failure e) {
                    throw e;
                } catch (IOException e) {
                    if (partial.length() > before) delay = 1000;
                    if (pauseRequested) break;
                    setState(asset, Status.WAITING, fraction(partial.length(), asset.size), null);
                    SystemClock.sleep(delay);
                    delay = Math.min(30000, delay * 2);
                }
            }
            if (!pauseRequested) {
                if (partial.length() != asset.size) throw new Failure("SIZE");
                setState(asset, Status.VERIFYING, 1, null);
                if (!partial.renameTo(staged)) throw new Failure("STORAGE");
                verifyFile(context, staged, asset, true);
                if (file.exists() && !file.delete()) throw new Failure("STORAGE");
                if (!staged.renameTo(file)) throw new Failure("STORAGE");
                completed = true;
            }
        } catch (Exception e) {
            failure = errorCode(e, "DOWNLOAD");
        } finally {
            if (completed || failure != null) {
                partial.delete();
                staged.delete();
                clearPending(context, asset);
            }
            synchronized (LOCK) {
                workerRunning = false;
                if (completed) {
                    pendingInstallKey = asset.key;
                    snapshot = new Snapshot(Status.READY, 1, null);
                } else if (failure != null) {
                    snapshot = new Snapshot(Status.FAILED, 0, failure);
                } else {
                    snapshot = new Snapshot(Status.WAITING, fraction(partial.length(), asset.size), null);
                }
            }
            notifyChange();
        }
    }

    private static void transfer(Asset asset, File partial) throws Exception {
        long received = partial.length();
        HttpURLConnection connection = openDownload(asset.downloadUrl, received);
        try {
            int status = connection.getResponseCode();
            long length = connection.getHeaderFieldLong("Content-Length", -1);
            long expectedEnd = asset.size - 1;
            if (status == HttpURLConnection.HTTP_PARTIAL) {
                java.util.regex.Matcher range = CONTENT_RANGE.matcher(String.valueOf(connection.getHeaderField("Content-Range")));
                if (!range.matches()) throw new Failure("SIZE");
                long first = Long.parseLong(range.group(1));
                long last = Long.parseLong(range.group(2));
                long total = Long.parseLong(range.group(3));
                if (first != received || total != asset.size || last < first || last >= total ||
                        (length >= 0 && length != last - first + 1)) throw new Failure("SIZE");
                expectedEnd = last;
            } else {
                if (length >= 0 && length != asset.size) throw new Failure("SIZE");
                received = 0;
            }

            setState(asset, Status.DOWNLOADING, fraction(received, asset.size), null);
            try (InputStream input = new BufferedInputStream(connection.getInputStream(), 256 * 1024);
                 FileOutputStream output = openPartial(partial, received > 0)) {
                byte[] buffer = new byte[256 * 1024];
                long lastUpdate = 0;
                int count;
                while (!pauseRequested && (count = input.read(buffer)) != -1) {
                    if (count == 0) continue;
                    if (received + count > expectedEnd + 1) throw new Failure("SIZE");
                    try {
                        output.write(buffer, 0, count);
                    } catch (IOException e) {
                        throw new Failure("STORAGE");
                    }
                    received += count;
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastUpdate >= 500) {
                        lastUpdate = now;
                        setState(asset, Status.DOWNLOADING, fraction(received, asset.size), null);
                    }
                }
                if (pauseRequested) return;
                try {
                    output.getFD().sync();
                } catch (IOException e) {
                    throw new Failure("STORAGE");
                }
            }
            if (received != expectedEnd + 1) throw new IOException("Incomplete response");
        } finally {
            connection.disconnect();
        }
    }

    private static FileOutputStream openPartial(File partial, boolean append) throws Failure {
        try {
            return new FileOutputStream(partial, append);
        } catch (IOException e) {
            throw new Failure("STORAGE");
        }
    }

    private static HttpURLConnection openDownload(String directUrl, long received) throws Exception {
        URL current = new URL(directUrl);
        URL origin = current;
        for (int hop = 0; hop <= 5; hop++) {
            if (!trusted(current, origin)) throw new Failure("URL");
            HttpURLConnection connection = (HttpURLConnection) current.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("User-Agent", "AsteraGram-Release-Downloader");
            connection.setRequestProperty("Accept", "application/octet-stream");
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (received > 0) connection.setRequestProperty("Range", "bytes=" + received + "-");
            boolean keep = false;
            try {
                int status = connection.getResponseCode();
                if (status == HttpURLConnection.HTTP_OK || status == HttpURLConnection.HTTP_PARTIAL) {
                    keep = true;
                    return connection;
                }
                if (status == 408 || status == 429 || status >= 500) throw new IOException("Temporary HTTP " + status);
                if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) throw new Failure("DOWNLOAD");
                String location = connection.getHeaderField("Location");
                if (location == null || location.length() > 16384) throw new Failure("URL");
                current = new URL(current, location);
            } finally {
                if (!keep) connection.disconnect();
            }
        }
        throw new Failure("URL");
    }

    private static boolean trusted(URL url, URL origin) {
        if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getUserInfo() != null || (url.getPort() != -1 && url.getPort() != 443) || url.getRef() != null) return false;
        String host = url.getHost().toLowerCase(Locale.ROOT);
        if ("github.com".equals(host)) return origin.getPath().equals(url.getPath()) && url.getQuery() == null;
        return "release-assets.githubusercontent.com".equals(host) || "objects.githubusercontent.com".equals(host) || "github-releases.githubusercontent.com".equals(host);
    }

    @SuppressWarnings("deprecation")
    private static void verifyFile(Context context, File file, Asset asset, boolean checkHash) throws Exception {
        if (!file.isFile() || file.length() != asset.size) throw new Failure("SIZE");
        if (checkHash && !asset.digest.isEmpty()) {
            MessageDigest digest = sha256();
            try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
                byte[] buffer = new byte[65536];
                int count;
                while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            }
            if (!asset.digest.equals(hex(digest.digest()))) throw new Failure("DIGEST");
        }
        PackageManager manager = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo installed = manager.getPackageInfo(context.getPackageName(), flags);
        PackageInfo archive = manager.getPackageArchiveInfo(file.getAbsolutePath(), flags);
        if (archive == null || !context.getPackageName().equals(archive.packageName)) throw new Failure("APK");
        long currentVersion = Build.VERSION.SDK_INT >= 28 ? installed.getLongVersionCode() : installed.versionCode;
        long archiveVersion = Build.VERSION.SDK_INT >= 28 ? archive.getLongVersionCode() : archive.versionCode;
        if (archiveVersion < currentVersion) throw new Failure("DOWNGRADE");
        Signature[] installedSigners = signers(installed);
        Signature[] archiveSigners = signers(archive);
        if (installedSigners == null || archiveSigners == null || installedSigners.length == 0 || !Arrays.equals(fingerprints(installedSigners), fingerprints(archiveSigners))) throw new Failure("SIGNATURE");
    }

    @SuppressWarnings("deprecation")
    private static Signature[] signers(PackageInfo info) {
        if (Build.VERSION.SDK_INT >= 28) return info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
        return info.signatures;
    }

    private static String[] fingerprints(Signature[] signatures) {
        String[] result = new String[signatures.length];
        for (int i = 0; i < signatures.length; i++) result[i] = hex(sha256().digest(signatures[i].toByteArray()));
        Arrays.sort(result);
        return result;
    }

    private static void finishInstall(Activity activity, Asset asset, File file) {
        synchronized (LOCK) {
            snapshot = new Snapshot(Status.READY, 1, null);
        }
        if (!canShow(activity)) {
            synchronized (LOCK) { pendingInstallKey = asset.key; }
            notifyChange();
            return;
        }
        try {
            if (!canInstall(activity)) {
                synchronized (LOCK) { permissionKey = asset.key; }
                AlertsCreator.createApkRestrictedDialog(activity, null).show();
            } else {
                Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", file);
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(uri, "application/vnd.android.package-archive");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("APK", uri));
                activity.startActivity(intent);
            }
        } catch (Exception e) {
            synchronized (LOCK) { permissionKey = null; }
            setState(asset, Status.READY, 1, "INSTALL");
            return;
        }
        notifyChange();
    }

    private static void setState(Asset asset, Status status, float progress, String error) {
        synchronized (LOCK) {
            if (!asset.key.equals(jobKey)) return;
            snapshot = new Snapshot(status, progress, error);
        }
        notifyChange();
    }

    private static void notifyChange() {
        AndroidUtilities.runOnUIThread(() -> {
            Runnable callback = listener;
            if (callback != null) callback.run();
        });
    }

    private static String errorCode(Exception e, String fallback) {
        return e instanceof Failure ? ((Failure) e).code : fallback;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] bytes) {
        final char[] alphabet = "0123456789abcdef".toCharArray();
        char[] result = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 255;
            result[i * 2] = alphabet[value >>> 4];
            result[i * 2 + 1] = alphabet[value & 15];
        }
        return new String(result);
    }
}
