package com.asteragram.messenger.updater;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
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

    private AsteraReleaseDownload() {}

    public enum Status { IDLE, DOWNLOADING, VERIFYING, READY, FAILED }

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
            return IDLE;
        }
    }

    public static boolean start(Context context, Asset asset) {
        if (context == null || asset == null || BuildVars.PM_BUILD) return false;
        Context app = context.getApplicationContext();
        synchronized (LOCK) {
            if (busy() || getState(app, asset).status == Status.READY) return false;
            jobKey = asset.key;
            pendingInstallKey = null;
            permissionKey = null;
            snapshot = new Snapshot(Status.DOWNLOADING, 0, null);
        }
        notifyChange();
        new Thread(() -> download(app, asset), "AsteraReleaseDownload").start();
        return true;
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
        return snapshot.status == Status.DOWNLOADING || snapshot.status == Status.VERIFYING;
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

    private static void download(Context context, Asset asset) {
        File file = apkFile(context, asset);
        File directory = file.getParentFile();
        File partial = new File(directory, asset.key + ".part");
        File staged = new File(directory, asset.key + ".staged.apk");
        HttpURLConnection connection = null;
        String failure = null;
        try {
            if (!directory.isDirectory() && !directory.mkdirs()) throw new Failure("STORAGE");
            partial.delete();
            staged.delete();
            long available = directory.getUsableSpace();
            if (available > 0 && available < asset.size + 8L * 1024L * 1024L) throw new Failure("STORAGE");
            connection = openDownload(asset.downloadUrl);
            long length = connection.getHeaderFieldLong("Content-Length", -1);
            if (length >= 0 && length != asset.size) throw new Failure("SIZE");
            long received = 0, lastUpdate = 0;
            MessageDigest digest = sha256();
            try (InputStream input = new BufferedInputStream(connection.getInputStream()); FileOutputStream output = new FileOutputStream(partial)) {
                byte[] buffer = new byte[65536];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (count == 0) continue;
                    received += count;
                    if (received > asset.size) throw new Failure("SIZE");
                    output.write(buffer, 0, count);
                    digest.update(buffer, 0, count);
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastUpdate >= 250) {
                        lastUpdate = now;
                        setState(asset, Status.DOWNLOADING, (float) ((double) received / asset.size), null);
                    }
                }
                output.getFD().sync();
            }
            if (received != asset.size) throw new Failure("SIZE");
            if (!asset.digest.isEmpty() && !asset.digest.equals(hex(digest.digest()))) throw new Failure("DIGEST");
            setState(asset, Status.VERIFYING, 1, null);
            if (!partial.renameTo(staged)) throw new Failure("STORAGE");
            verifyFile(context, staged, asset, false);
            if (file.exists() && !file.delete()) throw new Failure("STORAGE");
            if (!staged.renameTo(file)) throw new Failure("STORAGE");
        } catch (Exception e) {
            failure = errorCode(e, "DOWNLOAD");
        } finally {
            if (connection != null) connection.disconnect();
            partial.delete();
            staged.delete();
        }
        if (failure != null) {
            setState(asset, Status.FAILED, 0, failure);
            return;
        }
        synchronized (LOCK) {
            pendingInstallKey = asset.key;
            snapshot = new Snapshot(Status.READY, 1, null);
        }
        notifyChange();
    }

    private static HttpURLConnection openDownload(String directUrl) throws Exception {
        URL current = new URL(directUrl);
        URL origin = current;
        for (int hop = 0; hop <= 5; hop++) {
            if (!trusted(current, origin)) throw new Failure("URL");
            HttpURLConnection connection = (HttpURLConnection) current.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("User-Agent", "AsteraGram-Release-Downloader");
            connection.setRequestProperty("Accept", "application/octet-stream");
            connection.setRequestProperty("Accept-Encoding", "identity");
            boolean keep = false;
            try {
                int status = connection.getResponseCode();
                if (status == HttpURLConnection.HTTP_OK) {
                    keep = true;
                    return connection;
                }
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
