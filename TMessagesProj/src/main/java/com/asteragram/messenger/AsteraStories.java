package com.asteragram.messenger;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * AsteraGram: lightweight 24-hour stories for mod users, stored on the user's own
 * Supabase project (Storage + a row per story, auto-expiring). Visible only to other
 * AsteraGram users who have the author in their contacts (the client sends only
 * contact ids to the feed).
 */
public final class AsteraStories {

    private static final String FUNCTION =
            "https://cbawpqxskmqakecojbja.supabase.co/functions/v1/astera-stories";
    private static final String ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNiYXdwcXhza21xYWtlY29qYmphIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTczMjM5NDAsImV4cCI6MjExMjg5OTk0MH0.ZOOhH9NsWQJLJDiEPOKw495c-tgdr-9hJgGH2W6To1k";

    public static final class Story {
        public String id;
        public long authorId;
        public String type;
        public String url;
        public int views;
    }

    public interface UploadCallback {
        void onDone(String error);
    }

    public interface FeedCallback {
        void onResult(List<Story> stories);

        void onError(String reason);
    }

    private AsteraStories() {
    }

    public static void upload(final long authorId, final String type, final byte[] bytes, final UploadCallback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection c = null;
            try {
                JSONObject payload = new JSONObject();
                payload.put("action", "upload");
                payload.put("author_id", authorId);
                payload.put("type", type);
                payload.put("data", Base64.encodeToString(bytes, Base64.NO_WRAP));
                c = open("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                OutputStream os = c.getOutputStream();
                os.write(payload.toString().getBytes("UTF-8"));
                os.flush();
                os.close();
                int code = c.getResponseCode();
                InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
                String resp = in != null ? readStream(in) : "";
                if (code >= 200 && code < 300 && new JSONObject(resp).optBoolean("ok", false)) {
                    done(callback, null);
                } else {
                    String err = "server_" + code;
                    try {
                        err = new JSONObject(resp).optString("error", err);
                    } catch (Exception ignore) {
                    }
                    done(callback, err);
                }
            } catch (Throwable t) {
                done(callback, "exception");
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
        });
    }

    public static void feed(final long viewerId, final List<Long> authorIds, final FeedCallback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection c = null;
            try {
                JSONArray ids = new JSONArray();
                if (authorIds != null) {
                    for (Long id : authorIds) {
                        if (id != null) {
                            ids.put(id);
                        }
                    }
                }
                JSONObject payload = new JSONObject();
                payload.put("action", "feed");
                payload.put("viewer_id", viewerId);
                payload.put("author_ids", ids);
                c = open("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                OutputStream os = c.getOutputStream();
                os.write(payload.toString().getBytes("UTF-8"));
                os.flush();
                os.close();
                int code = c.getResponseCode();
                InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
                String resp = in != null ? readStream(in) : "";
                if (code < 200 || code >= 300) {
                    feedErr(callback, "server_" + code);
                    return;
                }
                List<Story> out = new ArrayList<>();
                JSONArray arr = new JSONObject(resp).optJSONArray("stories");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) {
                            continue;
                        }
                        Story s = new Story();
                        s.id = o.optString("id", "");
                        s.authorId = o.optLong("author_id", 0);
                        s.type = o.optString("type", "photo");
                        s.url = o.optString("url", "");
                        s.views = o.optInt("views", 0);
                        if (!s.url.isEmpty()) {
                            out.add(s);
                        }
                    }
                }
                feedOk(callback, out);
            } catch (Throwable t) {
                feedErr(callback, "exception");
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
        });
    }

    public static void delete(final long authorId, final String id, final UploadCallback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection c = null;
            try {
                JSONObject payload = new JSONObject();
                payload.put("action", "delete");
                payload.put("author_id", authorId);
                payload.put("id", id);
                c = open("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                OutputStream os = c.getOutputStream();
                os.write(payload.toString().getBytes("UTF-8"));
                os.flush();
                os.close();
                c.getResponseCode();
                done(callback, null);
            } catch (Throwable t) {
                done(callback, "exception");
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
        });
    }

    // Fire-and-forget: record that this viewer saw the story (server ignores self-views).
    public static void view(final String storyId, final long viewerId) {
        if (storyId == null || storyId.isEmpty()) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection c = null;
            try {
                JSONObject payload = new JSONObject();
                payload.put("action", "view");
                payload.put("id", storyId);
                payload.put("viewer_id", viewerId);
                c = open("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                OutputStream os = c.getOutputStream();
                os.write(payload.toString().getBytes("UTF-8"));
                os.flush();
                os.close();
                c.getResponseCode();
            } catch (Throwable ignore) {
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
        });
    }

    private static HttpURLConnection open(String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(FUNCTION).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setRequestProperty("apikey", ANON_KEY);
        c.setRequestProperty("Authorization", "Bearer " + ANON_KEY);
        return c;
    }

    private static String readStream(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return new String(bos.toByteArray(), "UTF-8");
    }

    private static void done(final UploadCallback cb, final String error) {
        AndroidUtilities.runOnUIThread(() -> {
            if (cb != null) {
                cb.onDone(error);
            }
        });
    }

    private static void feedOk(final FeedCallback cb, final List<Story> list) {
        AndroidUtilities.runOnUIThread(() -> {
            if (cb != null) {
                cb.onResult(list);
            }
        });
    }

    private static void feedErr(final FeedCallback cb, final String error) {
        AndroidUtilities.runOnUIThread(() -> {
            if (cb != null) {
                cb.onError(error);
            }
        });
    }
}
