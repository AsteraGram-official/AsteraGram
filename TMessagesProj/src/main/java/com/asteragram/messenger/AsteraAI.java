package com.asteragram.messenger;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * AsteraGram: free in-chat AI (summarize, translate, improve wording) through the
 * user's own Supabase edge function (Groq). Text goes only to the user's own project.
 */
public final class AsteraAI {

    private static final String FUNCTION =
            "https://cbawpqxskmqakecojbja.supabase.co/functions/v1/astera-ai";
    private static final String ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNiYXdwcXhza21xYWtlY29qYmphIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTczMjM5NDAsImV4cCI6MjExMjg5OTk0MH0.ZOOhH9NsWQJLJDiEPOKw495c-tgdr-9hJgGH2W6To1k";

    public interface Callback {
        void onResult(String text);

        void onError(String reason);
    }

    private AsteraAI() {
    }

    public static void summarize(String text, String lang, Callback callback) {
        request("summarize", text, lang, callback);
    }

    public static void translate(String text, String lang, Callback callback) {
        request("translate", text, lang, callback);
    }

    public static void improve(String text, Callback callback) {
        request("improve", text, null, callback);
    }

    public static void request(final String action, final String text, final String lang, final Callback callback) {
        if (text == null || text.trim().isEmpty()) {
            post(callback, null, "no_text");
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection c = null;
            try {
                JSONObject payload = new JSONObject();
                payload.put("action", action);
                payload.put("text", text);
                if (lang != null && lang.length() > 0) {
                    payload.put("lang", lang);
                }
                c = (HttpURLConnection) new URL(FUNCTION).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(90000);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("apikey", ANON_KEY);
                c.setRequestProperty("Authorization", "Bearer " + ANON_KEY);
                byte[] out = payload.toString().getBytes("UTF-8");
                OutputStream os = c.getOutputStream();
                os.write(out);
                os.flush();
                os.close();
                int code = c.getResponseCode();
                InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
                String response = in != null ? readStream(in) : "";
                if (code < 200 || code >= 300) {
                    post(callback, null, "server_" + code);
                    return;
                }
                JSONObject obj = new JSONObject(response);
                String result = obj.optString("text", "");
                if (result.isEmpty()) {
                    post(callback, null, obj.optString("error", "empty"));
                } else {
                    post(callback, result, null);
                }
            } catch (Throwable t) {
                post(callback, null, "exception");
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
        });
    }

    private static void post(final Callback callback, final String text, final String error) {
        AndroidUtilities.runOnUIThread(() -> {
            if (callback == null) {
                return;
            }
            if (text != null) {
                callback.onResult(text);
            } else {
                callback.onError(error);
            }
        });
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
}
