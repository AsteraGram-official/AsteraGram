package com.asteragram.messenger.nowplaying;

import android.text.TextUtils;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AsteraGram: "now playing" / "listening to" — publishes the track the user's phone is
 * currently playing (read from media notifications, see {@link AsteraNowPlayingService}) to a
 * small Supabase table, and lets other AsteraGram users read it to show on the profile.
 *
 * <p>No Spotify account or API is needed — it works with any media player on the device. It is
 * strictly opt-in (a toggle, off by default) and needs notification access, which the user grants
 * themselves.</p>
 */
public final class AsteraNowPlaying {

    private static final String BASE =
            "https://cbawpqxskmqakecojbja.supabase.co/functions/v1/astera-now-playing";
    private static final String ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNiYXdwcXhza21xYWtlY29qYmphIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTczMjM5NDAsImV4cCI6MjExMjg5OTk0MH0.ZOOhH9NsWQJLJDiEPOKw495c-tgdr-9hJgGH2W6To1k";

    public static final class Track {
        public final String title;
        public final String artist;
        public final String app;
        public Track(String title, String artist, String app) {
            this.title = title;
            this.artist = artist;
            this.app = app;
        }
    }

    public interface Callback {
        void onResult(Track track); // null = nothing playing
    }

    private AsteraNowPlaying() {
    }

    // ---- publishing (called by the notification-listener service) ----

    private static volatile String lastSignature = "";
    private static volatile long lastTime;
    /** the server forgets a track after ten minutes, and a long one goes on */
    static final long REPEAT = 4 * 60 * 1000L;

    /** Posts the current track for the active account. Dedupes identical consecutive updates. */
    public static void publish(final String title, final String artist, final String app, final boolean playing) {
        final long selfId;
        try {
            selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        } catch (Throwable t) {
            return;
        }
        if (selfId == 0) {
            return;
        }
        final String sig = selfId + "|" + playing + "|" + title + "|" + artist;
        final long now = android.os.SystemClock.elapsedRealtime();
        if (sig.equals(lastSignature) && (!playing || now - lastTime < REPEAT)) {
            return;
        }
        lastSignature = sig;
        lastTime = now;
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                JSONObject body = new JSONObject();
                body.put("user_id", selfId);
                body.put("is_playing", playing);
                if (title != null) body.put("title", title);
                if (artist != null) body.put("artist", artist);
                if (app != null) body.put("app", app);
                c = (HttpURLConnection) new URL(BASE).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("apikey", ANON_KEY);
                c.setRequestProperty("Authorization", "Bearer " + ANON_KEY);
                byte[] out = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = c.getOutputStream()) {
                    os.write(out);
                }
                c.getResponseCode();
            } catch (Throwable ignore) {
                lastSignature = ""; // let the next tick retry
            } finally {
                if (c != null) {
                    try { c.disconnect(); } catch (Throwable ignore) {}
                }
            }
        }, "AsteraNowPlayingPost").start();
    }

    /** Clears the current track (user stopped sharing / nothing playing). */
    public static void clear() {
        publish("", "", null, false);
    }

    // ---- reading another user's track (for the profile) ----

    private static final class Cached {
        final Track track;
        final long at;
        Cached(Track track, long at) {
            this.track = track;
            this.at = at;
        }
    }

    private static final ConcurrentHashMap<Long, Cached> cache = new ConcurrentHashMap<>();

    public static void fetch(final long userId, final Callback callback) {
        if (userId == 0 || callback == null) {
            return;
        }
        Cached cached = cache.get(userId);
        if (cached != null && System.currentTimeMillis() - cached.at < 30_000) {
            callback.onResult(cached.track);
            return;
        }
        new Thread(() -> {
            Track track = null;
            HttpURLConnection c = null;
            try {
                String q = BASE + "?u=" + URLEncoder.encode(String.valueOf(userId), "UTF-8");
                c = (HttpURLConnection) new URL(q).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestProperty("apikey", ANON_KEY);
                c.setRequestProperty("Authorization", "Bearer " + ANON_KEY);
                if (c.getResponseCode() == 200) {
                    InputStream in = c.getInputStream();
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                        char[] buf = new char[2048];
                        int n;
                        while ((n = r.read(buf)) != -1) {
                            sb.append(buf, 0, n);
                            if (sb.length() > 65_536) break;
                        }
                    }
                    JSONObject o = new JSONObject(sb.toString());
                    if (o.optBoolean("playing", false) && !TextUtils.isEmpty(o.optString("title"))) {
                        track = new Track(o.optString("title"), o.optString("artist", ""), o.optString("app", ""));
                    }
                }
            } catch (Throwable ignore) {
            } finally {
                if (c != null) {
                    try { c.disconnect(); } catch (Throwable ignore) {}
                }
            }
            final Track result = track;
            cache.put(userId, new Cached(result, System.currentTimeMillis()));
            AndroidUtilities.runOnUIThread(() -> callback.onResult(result));
        }, "AsteraNowPlayingGet").start();
    }

    /** Builds a Spotify search link for a track (works without a Spotify account). */
    public static String spotifySearchUrl(String title, String artist) {
        String query = (title == null ? "" : title) + (TextUtils.isEmpty(artist) ? "" : " " + artist);
        try {
            return "https://open.spotify.com/search/" + URLEncoder.encode(query.trim(), "UTF-8");
        } catch (Throwable t) {
            return "https://open.spotify.com/";
        }
    }
}
