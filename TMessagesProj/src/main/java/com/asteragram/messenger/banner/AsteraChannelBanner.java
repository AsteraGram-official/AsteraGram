package com.asteragram.messenger.banner;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.util.Base64;
import android.util.LruCache;
import android.view.View;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * AsteraGram: cover banners for public channels and groups, stored on the user's
 * own Supabase project. Display is keyed by the public @username; setting a banner
 * is authorised by placing a one-time code in the channel/group description, which
 * only an admin can edit (verified server-side against the public t.me page).
 */
public final class AsteraChannelBanner {

    private static final String BASE = "https://cbawpqxskmqakecojbja.supabase.co";
    private static final String FUNCTION = BASE + "/functions/v1/astera-channel-banner";
    private static final String ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNiYXdwcXhza21xYWtlY29qYmphIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTczMjM5NDAsImV4cCI6MjExMjg5OTk0MH0.ZOOhH9NsWQJLJDiEPOKw495c-tgdr-9hJgGH2W6To1k";

    private static final int MAX_DOWNLOAD = 700 * 1024;
    private static final int MAX_UPLOAD_BYTES = 520 * 1024;

    private static class Entry {
        Bitmap bitmap;
        long until;
    }

    private static final LruCache<String, Entry> CACHE = new LruCache<>(32);
    private static final HashSet<String> LOADING = new HashSet<>();
    private static final ExecutorService NET = Executors.newFixedThreadPool(3);

    public interface Callback {
        void onDone(String error);
    }

    public interface CodeCallback {
        void onCode(String code, String error);
    }

    private AsteraChannelBanner() {
    }

    private static String norm(String username) {
        if (username == null) {
            return null;
        }
        String u = username.trim();
        if (u.startsWith("@")) {
            u = u.substring(1);
        }
        u = u.toLowerCase();
        return u.isEmpty() ? null : u;
    }

    public static void draw(View view, Canvas canvas, String username, int width, int height, float fade) {
        try {
            String u = norm(username);
            if (u == null) {
                return;
            }
            Entry e = CACHE.get(u);
            if (e == null || e.until < System.currentTimeMillis()) {
                load(view, u);
            }
            if (e != null && e.bitmap != null) {
                ProfileBanner.drawBitmap(canvas, e.bitmap, width, height, fade);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static void invalidate(String username) {
        String u = norm(username);
        if (u != null) {
            CACHE.remove(u);
        }
    }

    private static void load(final View view, final String u) {
        if (!LOADING.add(u)) {
            return;
        }
        final Entry old = CACHE.get(u);
        NET.execute(() -> {
            final Entry e = new Entry();
            long ttl = 20 * 1000L;
            HttpURLConnection c = null;
            try {
                c = open("?u=" + URLEncoder.encode(u, "UTF-8"), "GET");
                c.setUseCaches(false);
                int code = c.getResponseCode();
                if (code == 200) {
                    byte[] data = read(c.getInputStream(), MAX_DOWNLOAD);
                    e.bitmap = decode(data);
                    ttl = 3 * 60 * 1000L;
                } else if (code == 404) {
                    ttl = 3 * 60 * 1000L;
                } else if (old != null) {
                    e.bitmap = old.bitmap;
                }
            } catch (Throwable t) {
                FileLog.e(t);
                if (old != null) {
                    e.bitmap = old.bitmap;
                }
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
            e.until = System.currentTimeMillis() + ttl;
            AndroidUtilities.runOnUIThread(() -> {
                CACHE.put(u, e);
                LOADING.remove(u);
                if (view != null) {
                    view.invalidate();
                }
            });
        });
    }

    /** Ask the server for a one-time code to place in the channel/group description. */
    public static void requestCode(final String username, final CodeCallback callback) {
        final String u = norm(username);
        if (u == null) {
            doneCode(callback, null, "no_username");
            return;
        }
        NET.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("action", "code");
                payload.put("u", u);
                JSONObject resp = post(payload);
                String code = resp != null ? resp.optString("code", "") : "";
                if (code.isEmpty()) {
                    doneCode(callback, null, resp != null ? resp.optString("error", "error") : "error");
                } else {
                    doneCode(callback, code, null);
                }
            } catch (Throwable t) {
                doneCode(callback, null, "exception");
            }
        });
    }

    /** Verify the code is in the description, then upload the banner. */
    public static void setBanner(final String username, final Bitmap bitmap, final Callback callback) {
        final String u = norm(username);
        if (u == null || bitmap == null) {
            done(callback, "no_data");
            return;
        }
        NET.execute(() -> {
            try {
                byte[] jpeg = pack(bitmap);
                if (jpeg == null) {
                    done(callback, "encode");
                    return;
                }
                String b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP);
                JSONObject payload = new JSONObject();
                payload.put("action", "set");
                payload.put("u", u);
                payload.put("image", b64);
                JSONObject resp = post(payload);
                if (resp != null && resp.optBoolean("ok", false)) {
                    invalidate(u);
                    done(callback, null);
                } else {
                    done(callback, resp != null ? resp.optString("error", "error") : "error");
                }
            } catch (Throwable t) {
                done(callback, "exception");
            }
        });
    }

    public static void removeBanner(final String username, final Callback callback) {
        final String u = norm(username);
        if (u == null) {
            done(callback, "no_username");
            return;
        }
        NET.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("action", "remove");
                payload.put("u", u);
                JSONObject resp = post(payload);
                if (resp != null && resp.optBoolean("ok", false)) {
                    invalidate(u);
                    done(callback, null);
                } else {
                    done(callback, resp != null ? resp.optString("error", "error") : "error");
                }
            } catch (Throwable t) {
                done(callback, "exception");
            }
        });
    }

    private static void done(final Callback callback, final String error) {
        AndroidUtilities.runOnUIThread(() -> {
            if (callback != null) {
                callback.onDone(error);
            }
        });
    }

    private static void doneCode(final CodeCallback callback, final String code, final String error) {
        AndroidUtilities.runOnUIThread(() -> {
            if (callback != null) {
                callback.onCode(code, error);
            }
        });
    }

    private static JSONObject post(JSONObject payload) throws Exception {
        HttpURLConnection c = null;
        try {
            c = open("", "POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            byte[] out = payload.toString().getBytes("UTF-8");
            OutputStream os = c.getOutputStream();
            os.write(out);
            os.flush();
            os.close();
            int code = c.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            String response = in != null ? new String(read(in, 64 * 1024), "UTF-8") : "";
            if (response.isEmpty()) {
                return null;
            }
            return new JSONObject(response);
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private static HttpURLConnection open(String query, String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(FUNCTION + query).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(8000);
        c.setReadTimeout(30000);
        c.setRequestProperty("apikey", ANON_KEY);
        c.setRequestProperty("Authorization", "Bearer " + ANON_KEY);
        return c;
    }

    private static byte[] read(InputStream in, int max) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        int total = 0;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > max) {
                throw new Exception("too_big");
            }
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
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

    private static byte[] pack(Bitmap src) {
        try {
            int maxDim = 1280;
            Bitmap b = src;
            int w = src.getWidth();
            int h = src.getHeight();
            if (w > maxDim || h > maxDim) {
                float scale = Math.min(maxDim / (float) w, maxDim / (float) h);
                b = Bitmap.createScaledBitmap(src, Math.max(1, (int) (w * scale)), Math.max(1, (int) (h * scale)), true);
            }
            int quality = 85;
            byte[] out;
            while (true) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG, quality, bos);
                out = bos.toByteArray();
                if (out.length <= MAX_UPLOAD_BYTES || quality <= 40) {
                    break;
                }
                quality -= 10;
            }
            return out;
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }
}
