/*

 AsteraGram: profile banners on the server, so other mod users can see them.
 Ported from Telegyou and uses the same banner server.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.banner;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.util.LruCache;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BannerNet {

    private static final String SERVER = "https://telegyou-banners.worcoutapptmwww.workers.dev";
    private static final int MAX_UPLOAD = 380 * 1024;
    private static final int MAX_DOWNLOAD = 600 * 1024;

    private static class Entry {
        Bitmap bitmap;
        boolean hasVideo;
        long until;
    }

    private static final LruCache<Long, Entry> CACHE = new LruCache<>(32);
    private static final HashSet<Long> LOADING = new HashSet<>();
    private static final HashSet<Long> VIDEO_LOADING = new HashSet<>();
    private static final ExecutorService NET = Executors.newFixedThreadPool(4);
    private static final ExecutorService VIDEO_NET = Executors.newFixedThreadPool(2);

    // Banner list: the server says who has a banner (GET /ids). We ask /b/<id> only for people in it,
    // so opening the profile of someone without a banner costs no request at all.
    private static final long IDS_MAX_AGE = 6 * 60 * 60 * 1000L;
    private static final long IDS_RETRY = 30 * 60 * 1000L;
    private static final long BANNER_TTL = 30 * 60 * 1000L;
    private static final long NONE_TTL = 6 * 60 * 60 * 1000L;
    private static final long ERROR_TTL = 2 * 60 * 1000L;
    private static final long BOT_MAX_AGE = 24 * 60 * 60 * 1000L;
    private static final int MAX_IDS = 4 * 1024 * 1024;
    // Changed only on the UI thread. null = no list yet (then we ask the server as before).
    private static HashSet<Long> ids;
    private static long idsTime;
    private static long idsNextTry;
    private static boolean idsLoading;

    private static File idsFile() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "asteragram_banner_ids.txt");
    }

    private static HashSet<Long> parseIds(String text) {
        HashSet<Long> set = new HashSet<>();
        int start = 0;
        int len = text.length();
        while (start < len) {
            int end = text.indexOf('\n', start);
            if (end < 0) {
                end = len;
            }
            if (end > start) {
                try {
                    set.add(Long.parseLong(text.substring(start, end).trim()));
                } catch (NumberFormatException ignore) {
                }
            }
            start = end + 1;
        }
        return set;
    }

    /** Keeps the banner list fresh: from disk first, then from the server every few hours. UI thread. */
    private static void ensureIds() {
        long now = System.currentTimeMillis();
        if (idsLoading || now < idsNextTry || (ids != null && now - idsTime < IDS_MAX_AGE)) {
            return;
        }
        idsLoading = true;
        final boolean haveInMemory = ids != null;
        NET.execute(() -> {
            HashSet<Long> set = null;
            long time = 0;
            boolean fromServer = false;
            try {
                if (!haveInMemory) {
                    long saved = prefs().getLong("ids_time", 0);
                    File f = idsFile();
                    if (saved > 0 && f.exists()) {
                        try (FileInputStream in = new FileInputStream(f)) {
                            set = parseIds(new String(read(in, MAX_IDS), "UTF-8"));
                            time = saved;
                        }
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            if (set == null || System.currentTimeMillis() - time >= IDS_MAX_AGE) {
                HttpURLConnection c = null;
                try {
                    c = open("/ids", "GET");
                    if (c.getResponseCode() == 200) {
                        byte[] data = read(c.getInputStream(), MAX_IDS);
                        set = parseIds(new String(data, "UTF-8"));
                        time = System.currentTimeMillis();
                        fromServer = true;
                        try (OutputStream out = new FileOutputStream(idsFile())) {
                            out.write(data);
                        }
                        prefs().edit().putLong("ids_time", time).apply();
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                } finally {
                    if (c != null) {
                        c.disconnect();
                    }
                }
            }
            final HashSet<Long> result = set;
            final long resultTime = time;
            final boolean ok = fromServer;
            AndroidUtilities.runOnUIThread(() -> {
                if (result != null) {
                    ids = result;
                    idsTime = resultTime;
                }
                if (!ok) {
                    idsNextTry = System.currentTimeMillis() + IDS_RETRY;
                }
                idsLoading = false;
            });
        });
    }

    private static void markOwn(long userId, boolean has) {
        AndroidUtilities.runOnUIThread(() -> {
            if (ids != null) {
                if (has) {
                    ids.add(userId);
                } else {
                    ids.remove(userId);
                }
            }
        });
    }

    private static String cachedBot() {
        SharedPreferences p = prefs();
        String name = p.getString("bot_name", null);
        return name != null && System.currentTimeMillis() - p.getLong("bot_time", 0) < BOT_MAX_AGE ? name : null;
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("asteragram_banner", 0);
    }

    public static boolean published(int account) {
        return prefs().getBoolean("pub_" + UserConfig.getInstance(account).getClientUserId(), false);
    }

    private static void setPublished(long userId, boolean v) {
        prefs().edit().putBoolean("pub_" + userId, v).apply();
    }

    /** Called from the profile header on every draw. Must be called on the UI thread. */
    public static void draw(View view, Canvas canvas, long userId, boolean self, int width, int height, float fade) {
        try {
            if (self) {
                ProfileBanner.draw(view, canvas, userId, width, height, fade);
                return;
            }
            if (userId <= 0) {
                return;
            }
            ensureIds();
            if (ids != null && !ids.contains(userId)) {
                return; // no banner on the server, no request
            }
            Entry e = CACHE.get(userId);
            if (e == null || e.until < System.currentTimeMillis()) {
                load(view, userId);
            }
            if (e != null && e.hasVideo) {
                BannerVideo.Anim anim = BannerVideo.get(userId);
                if (anim == null) {
                    loadVideo(view, userId);
                } else {
                    Bitmap frame = anim.frameFor(System.currentTimeMillis());
                    if (frame != null) {
                        ProfileBanner.drawBitmap(canvas, frame, width, height, fade);
                        if (view != null && fade < 1f) {
                            view.postInvalidateDelayed(anim.getFrameDelayMs());
                        }
                        return;
                    }
                }
            }
            if (e != null && e.bitmap != null) {
                ProfileBanner.drawBitmap(canvas, e.bitmap, width, height, fade);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static void load(final View view, final long userId) {
        if (!LOADING.add(userId)) {
            return;
        }
        final Entry old = CACHE.get(userId);
        NET.execute(() -> {
            final Entry e = new Entry();
            long ttl = ERROR_TTL;
            HttpURLConnection c = null;
            try {
                c = open("/b/" + userId, "GET");
                c.setUseCaches(false);
                c.setRequestProperty("Cache-Control", "no-cache");
                int code = c.getResponseCode();
                if (code == 200) {
                    byte[] data = read(c.getInputStream(), MAX_DOWNLOAD);
                    e.bitmap = data.length > 0 ? decode(data) : null;
                    e.hasVideo = e.bitmap != null && "1".equals(c.getHeaderField("X-Telegyou-Has-Video"));
                    ttl = e.bitmap != null ? BANNER_TTL : NONE_TTL;
                } else if (code == 404) {
                    ttl = NONE_TTL;
                } else if (old != null) {
                    e.bitmap = old.bitmap;
                    e.hasVideo = old.hasVideo;
                }
            } catch (Throwable t) {
                FileLog.e(t);
                if (old != null) {
                    e.bitmap = old.bitmap;
                    e.hasVideo = old.hasVideo;
                }
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
            e.until = System.currentTimeMillis() + ttl;
            AndroidUtilities.runOnUIThread(() -> {
                CACHE.put(userId, e);
                LOADING.remove(userId);
                if (view != null) {
                    view.invalidate();
                }
            });
        });
    }

    private static File videoCacheFile(long userId) {
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "asteragram_banners");
        dir.mkdirs();
        return new File(dir, userId + ".mp4");
    }

    private static void loadVideo(final View view, final long userId) {
        if (!VIDEO_LOADING.add(userId)) {
            return;
        }
        VIDEO_NET.execute(() -> {
            HttpURLConnection c = null;
            BannerVideo.Anim anim = null;
            try {
                c = open("/bv/" + userId, "GET");
                c.setUseCaches(false);
                c.setRequestProperty("Cache-Control", "no-cache");
                int code = c.getResponseCode();
                if (code == 200) {
                    byte[] data = read(c.getInputStream(), BannerVideo.MAX_VIDEO_BYTES + 256 * 1024);
                    File f = videoCacheFile(userId);
                    try (OutputStream out = new FileOutputStream(f)) {
                        out.write(data);
                    }
                    anim = BannerVideo.decode(f);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
            final BannerVideo.Anim result = anim;
            AndroidUtilities.runOnUIThread(() -> {
                if (result != null) {
                    BannerVideo.put(userId, result);
                    if (view != null) {
                        view.invalidate();
                    }
                } else {
                    // the photo stays until the banner is loaded again; every frame would ask for the video otherwise
                    final Entry entry = CACHE.get(userId);
                    if (entry != null) {
                        entry.hasVideo = false;
                    }
                }
                VIDEO_LOADING.remove(userId);
            });
        });
    }

    private static Bitmap decode(byte[] data) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) {
            return null;
        }
        int sample = 1;
        while (o.outWidth / sample > 1600 || o.outHeight / sample > 1600) {
            sample *= 2;
        }
        o.inJustDecodeBounds = false;
        o.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }

    private static HttpURLConnection open(String path, String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(SERVER + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(5000);
        c.setReadTimeout(12000);
        return c;
    }

    private static byte[] read(InputStream in, int max) throws Exception {
        try (InputStream s = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = s.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > max) {
                    throw new IllegalStateException("too big");
                }
            }
            return out.toByteArray();
        }
    }

    private static String str(int res) {
        return LocaleController.getString(res);
    }

    /** done gets null on success or an error text. Call on the UI thread. */
    public static void publish(int account, Utilities.Callback<String> done) {
        final Bitmap banner = ProfileBanner.get(UserConfig.getInstance(account).getClientUserId());
        if (banner == null) {
            done.run(str(R.string.AsteraBannerErrorNoPhoto));
            return;
        }
        send(account, banner, done);
    }

    public static void unpublish(int account, Utilities.Callback<String> done) {
        send(account, null, done);
    }

    private static void finish(Utilities.Callback<String> done, String error) {
        AndroidUtilities.runOnUIThread(() -> done.run(error));
    }

    private static void send(final int account, final Bitmap banner, final Utilities.Callback<String> done) {
        final long self = UserConfig.getInstance(account).getClientUserId();
        requestWebView(account, (bot, url) -> NET.execute(() -> upload(self, url, banner, done)), done);
    }

    /** the data that Telegram signs for this account: it proves to a server of AsteraGram who asks. Gives the id of the bot and the data. */
    public static void requestInitData(final int account, final Utilities.Callback2<Long, String> ready, final Utilities.Callback<String> failed) {
        requestWebView(account, (bot, url) -> {
            String initData = null;
            try {
                initData = initData(url);
            } catch (Throwable t) {
                FileLog.e(t);
            }
            if (initData == null) {
                finish(failed, str(R.string.AsteraBannerErrorSign));
            } else {
                ready.run(bot, initData);
            }
        }, failed);
    }

    private static String initData(String url) throws Exception {
        int a = url.indexOf("tgWebAppData=");
        if (a < 0) {
            return null;
        }
        a += "tgWebAppData=".length();
        int b = url.indexOf('&', a);
        return URLDecoder.decode(b < 0 ? url.substring(a) : url.substring(a, b), "UTF-8");
    }

    private static void requestWebView(final int account, final Utilities.Callback2<Long, String> ready, final Utilities.Callback<String> done) {
        NET.execute(() -> {
            String name = cachedBot();
            if (name == null) {
                HttpURLConnection c = null;
                try {
                    c = open("/bot", "GET");
                    if (c.getResponseCode() == 200) {
                        name = new String(read(c.getInputStream(), 200), "UTF-8").trim().replace("@", "");
                        if (name.matches("[A-Za-z0-9_]{4,32}")) {
                            prefs().edit().putString("bot_name", name).putLong("bot_time", System.currentTimeMillis()).apply();
                        }
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                    finish(done, str(R.string.AsteraBannerErrorNetwork));
                    return;
                } finally {
                    if (c != null) {
                        c.disconnect();
                    }
                }
            }
            if (name == null || !name.matches("[A-Za-z0-9_]{4,32}")) {
                finish(done, str(R.string.AsteraBannerErrorNotReady));
                return;
            }
            final String bot = name;
            AndroidUtilities.runOnUIThread(() -> MessagesController.getInstance(account).getUserNameResolver().resolve(bot, peerId -> {
                MessagesController mc = MessagesController.getInstance(account);
                TLRPC.User user = peerId == null || peerId <= 0 ? null : mc.getUser(peerId);
                if (user == null || !user.bot) {
                    done.run(str(R.string.AsteraBannerErrorBot));
                    return;
                }
                TLRPC.TL_messages_requestMainWebView req = new TLRPC.TL_messages_requestMainWebView();
                req.peer = mc.getInputPeer(user.id);
                req.bot = mc.getInputUser(user);
                req.platform = "android";
                ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
                    if (!(response instanceof TLRPC.TL_webViewResultUrl)) {
                        FileLog.d("asteragram banner: " + (error == null ? "?" : error.text));
                        finish(done, str(R.string.AsteraBannerErrorNotReady));
                        return;
                    }
                    final String url = ((TLRPC.TL_webViewResultUrl) response).url;
                    ready.run(user.id, url);
                });
            }));
        });
    }

    private static void upload(long self, String url, Bitmap banner, Utilities.Callback<String> done) {
        HttpURLConnection c = null;
        try {
            String initData = initData(url);
            if (initData == null) {
                finish(done, str(R.string.AsteraBannerErrorSign));
                return;
            }
            c = open("/me", banner == null ? "DELETE" : "POST");
            c.setRequestProperty("x-init-data", initData);
            if (banner != null) {
                byte[] data = pack(banner);
                c.setDoOutput(true);
                c.setRequestProperty("content-type", "image/jpeg");
                c.setFixedLengthStreamingMode(data.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(data);
                }
            }
            int code = c.getResponseCode();
            if (code == 200) {
                setPublished(self, banner != null);
                markOwn(self, banner != null);
                File video = banner != null ? ProfileBanner.getVideoFile(self) : null;
                if (video != null) {
                    uploadVideo(initData, video, done);
                } else {
                    finish(done, null);
                }
            } else if (code == 401 || code == 503) {
                finish(done, str(R.string.AsteraBannerErrorNotReady));
            } else {
                finish(done, str(R.string.AsteraBannerErrorRejected));
            }
        } catch (Throwable t) {
            FileLog.e(t);
            finish(done, str(R.string.AsteraBannerErrorNetwork));
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private static void uploadVideo(String initData, File video, Utilities.Callback<String> done) {
        HttpURLConnection c = null;
        try {
            byte[] data;
            try (FileInputStream in = new FileInputStream(video)) {
                data = read(in, BannerVideo.MAX_VIDEO_BYTES);
            }
            c = open("/me/video", "POST");
            c.setRequestProperty("x-init-data", initData);
            c.setDoOutput(true);
            c.setRequestProperty("content-type", "video/mp4");
            c.setFixedLengthStreamingMode(data.length);
            try (OutputStream out = c.getOutputStream()) {
                out.write(data);
            }
            int code = c.getResponseCode();
            finish(done, code == 200 ? null : str(R.string.AsteraBannerErrorVideoRejected));
        } catch (Throwable t) {
            FileLog.e(t);
            finish(done, str(R.string.AsteraBannerErrorVideoUpload));
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** Shrinks the picture until the JPEG fits the server limit. */
    private static byte[] pack(Bitmap b) {
        int width = Math.min(1280, b.getWidth());
        int quality = 85;
        while (true) {
            int height = Math.max(1, Math.round(b.getHeight() * (width / (float) b.getWidth())));
            Bitmap s = Bitmap.createScaledBitmap(b, width, height, true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            s.compress(Bitmap.CompressFormat.JPEG, quality, out);
            if (out.size() <= MAX_UPLOAD || width <= 320) {
                return out.toByteArray();
            }
            width = width * 4 / 5;
            quality = Math.max(60, quality - 5);
        }
    }
}
