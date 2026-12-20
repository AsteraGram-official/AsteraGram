package com.asteragram.messenger;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * AsteraGram: extra reactions beyond Telegram's limit, stored on the user's own
 * Supabase project and visible only to other AsteraGram users. Normal Telegram
 * reactions are untouched.
 */
public final class AsteraReactions {

    private static final String FUNCTION =
            "https://cbawpqxskmqakecojbja.supabase.co/functions/v1/astera-reactions";
    private static final String ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNiYXdwcXhza21xYWtlY29qYmphIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTczMjM5NDAsImV4cCI6MjExMjg5OTk0MH0.ZOOhH9NsWQJLJDiEPOKw495c-tgdr-9hJgGH2W6To1k";

    public static final class Count {
        public final String emoji;
        public final int count;

        public Count(String emoji, int count) {
            this.emoji = emoji;
            this.count = count;
        }
    }

    public static final class Result {
        public final List<Count> reactions;
        public final Set<String> mine;

        public Result(List<Count> reactions, Set<String> mine) {
            this.reactions = reactions;
            this.mine = mine;
        }
    }

    public interface Callback {
        void onResult(Result result);

        void onError(String reason);
    }

    private AsteraReactions() {
    }

    public static void load(long peer, int msgId, long userId, Callback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                String q = "?peer=" + peer + "&msg_id=" + msgId + "&user_id=" + userId;
                HttpURLConnection c = open(q, "GET");
                deliver(c, callback);
            } catch (Throwable t) {
                post(callback, null, "exception");
            }
        });
    }

    public static void toggle(long peer, int msgId, long userId, String emoji, boolean add, Callback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection c = null;
            try {
                JSONObject payload = new JSONObject();
                payload.put("action", add ? "add" : "remove");
                payload.put("peer", peer);
                payload.put("msg_id", msgId);
                payload.put("user_id", userId);
                payload.put("emoji", emoji);
                c = open("", "POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                OutputStream os = c.getOutputStream();
                os.write(payload.toString().getBytes("UTF-8"));
                os.flush();
                os.close();
                deliver(c, callback);
            } catch (Throwable t) {
                post(callback, null, "exception");
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
        });
    }

    private static void deliver(HttpURLConnection c, Callback callback) throws Exception {
        int code = c.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        String response = in != null ? readStream(in) : "";
        if (code < 200 || code >= 300) {
            post(callback, null, "server_" + code);
            return;
        }
        JSONObject obj = new JSONObject(response);
        List<Count> reactions = new ArrayList<>();
        JSONArray arr = obj.optJSONArray("reactions");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r != null) {
                    reactions.add(new Count(r.optString("emoji", ""), r.optInt("count", 0)));
                }
            }
        }
        Set<String> mine = new HashSet<>();
        JSONArray m = obj.optJSONArray("mine");
        if (m != null) {
            for (int i = 0; i < m.length(); i++) {
                mine.add(m.optString(i, ""));
            }
        }
        post(callback, new Result(reactions, mine), null);
    }

    private static HttpURLConnection open(String query, String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(FUNCTION + query).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        c.setRequestProperty("apikey", ANON_KEY);
        c.setRequestProperty("Authorization", "Bearer " + ANON_KEY);
        return c;
    }

    private static String readStream(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return new String(bos.toByteArray(), "UTF-8");
    }

    private static void post(final Callback callback, final Result result, final String error) {
        AndroidUtilities.runOnUIThread(() -> {
            if (callback == null) {
                return;
            }
            if (result != null) {
                callback.onResult(result);
            } else {
                callback.onError(error);
            }
        });
    }
}
