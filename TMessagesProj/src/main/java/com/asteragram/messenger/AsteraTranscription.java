package com.asteragram.messenger;

import android.util.Base64;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * AsteraGram: free voice/video transcription through the user's own Supabase
 * edge function (Groq Whisper). The audio never touches any AsteraGram server;
 * it goes straight to the user's own project.
 */
public final class AsteraTranscription {

    private static final String BASE = "https://cbawpqxskmqakecojbja.supabase.co";
    private static final String FUNCTION = BASE + "/functions/v1/astera-transcribe";
    private static final String ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNiYXdwcXhza21xYWtlY29qYmphIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTczMjM5NDAsImV4cCI6MjExMjg5OTk0MH0.ZOOhH9NsWQJLJDiEPOKw495c-tgdr-9hJgGH2W6To1k";

    private static final long MAX_BYTES = 24 * 1024 * 1024;

    public interface Callback {
        void onResult(String text);

        void onError(String reason);
    }

    // its own thread: the app's common queue would stand still while the server listens
    private static final ExecutorService NET = Executors.newSingleThreadExecutor();

    private AsteraTranscription() {
    }

    public static void transcribe(final File file, final String mime, final String lang, final Callback callback) {
        NET.execute(() -> {
            try {
                if (file == null || !file.exists() || file.length() == 0) {
                    post(callback, null, "no_file");
                    return;
                }
                if (file.length() > MAX_BYTES) {
                    post(callback, null, "too_big");
                    return;
                }
                byte[] bytes = readAll(file);
                String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);

                JSONObject payload = new JSONObject();
                payload.put("audio", b64);
                payload.put("mime", mime != null ? mime : "audio/ogg");
                if (lang != null && lang.length() > 0) {
                    payload.put("lang", lang);
                }

                HttpURLConnection conn = (HttpURLConnection) new URL(FUNCTION).openConnection();
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(60000);
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("apikey", ANON_KEY);
                conn.setRequestProperty("Authorization", "Bearer " + ANON_KEY);

                byte[] out = payload.toString().getBytes("UTF-8");
                OutputStream os = conn.getOutputStream();
                os.write(out);
                os.flush();
                os.close();

                int code = conn.getResponseCode();
                InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
                String response = in != null ? readStream(in) : "";
                conn.disconnect();

                if (code < 200 || code >= 300) {
                    post(callback, null, "server_" + code);
                    return;
                }
                JSONObject obj = new JSONObject(response);
                String text = obj.optString("text", "");
                if (text.length() == 0) {
                    post(callback, null, obj.optString("error", "empty"));
                } else {
                    post(callback, text, null);
                }
            } catch (Throwable t) {
                post(callback, null, "exception");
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

    private static byte[] readAll(File file) throws Exception {
        FileInputStream fis = new FileInputStream(file);
        try {
            return readStreamBytes(fis);
        } finally {
            fis.close();
        }
    }

    private static byte[] readStreamBytes(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static String readStream(InputStream in) throws Exception {
        return new String(readStreamBytes(in), "UTF-8");
    }
}
