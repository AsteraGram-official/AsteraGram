package com.asteragram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.Components.AnimatedEmojiSpan;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** AsteraGram's client for its existing badge directory. Never sends a Telegram session or phone number. */
public final class AsteraBadges {
    private static final String API = "https://api.asteragram-admin.workers.dev/api/v1/";
    private static final long CHANNEL_OFFSET = 1_000_000_000_000L;
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final long REFRESH_MS = 60_000L;
    private static final long REGISTER_MS = 5 * 60_000L;
    private static final ExecutorService queue = Executors.newSingleThreadExecutor();
    private static final Map<Long, Long> registered = new HashMap<>();
    private static volatile Map<Long, Long> badges = Collections.emptyMap();
    private static boolean initialized;
    private static String etag;
    private static long lastRefresh = -REFRESH_MS;

    private static boolean foreground;
    private static final Runnable foregroundRefresh = new Runnable() {
        @Override public void run() {
            if (!foreground) return;
            onAccountActive(UserConfig.selectedAccount);
            AndroidUtilities.runOnUIThread(this, REFRESH_MS);
        }
    };

    private AsteraBadges() {}

    public static void onForeground() {
        foreground = true;
        AndroidUtilities.cancelRunOnUIThread(foregroundRefresh);
        foregroundRefresh.run();
    }

    public static void onBackground() {
        foreground = false;
        AndroidUtilities.cancelRunOnUIThread(foregroundRefresh);
    }

    public static void onAccountActive(int account) {
        if (!UserConfig.isValidAccount(account)) return;
        final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        if (user == null || user.id <= 0) return;
        final long id = user.id;
        final String username = user.username;
        final String firstName = user.first_name;
        queue.execute(() -> {
            try {
                initialize();
                final TLRPC.User current = UserConfig.getInstance(account).getCurrentUser();
                if (current == null || current.id != id) return;
                if (SystemClock.elapsedRealtime() - registered.getOrDefault(id, -REGISTER_MS) >= REGISTER_MS) {
                    try {
                        register(id, username, firstName);
                        registered.put(id, SystemClock.elapsedRealtime());
                    } catch (IOException | JSONException ignore) {
                        // Retry on a subsequent activation. Badge reads remain available.
                    }
                }
                refresh();
            } catch (IOException | JSONException ignore) {
                // Keep the last good badge state when offline or the API is unavailable.
            }
        });
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("asteragram_badge_directory", Context.MODE_PRIVATE);
    }

    private static void initialize() {
        if (initialized) return;
        initialized = true;
        try {
            final JSONObject cached = new JSONObject(prefs().getString("badge_ids", "{}"));
            final Map<Long, Long> parsed = new HashMap<>();
            for (java.util.Iterator<String> it = cached.keys(); it.hasNext();) {
                final String peer = it.next();
                final long peerId = exactId(peer);
                final long document = exactId(cached.opt(peer));
                if (peerId != 0 && document > 0) parsed.put(peerId, document);
            }
            etag = prefs().getString("etag", null);
            publish(parsed);
        } catch (JSONException ignored) {
            etag = null;
        }
    }

    private static void register(long id, String username, String firstName) throws IOException, JSONException {
        final JSONObject body = new JSONObject();
        body.put("telegramId", Long.toString(id));
        if (username != null && username.length() <= 64) body.put("username", username);
        if (firstName != null && firstName.length() <= 128) body.put("firstName", firstName);
        final byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        final HttpURLConnection conn = open("users/register");
        try {
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(payload);
            }
            if (conn.getResponseCode() / 100 != 2) throw new IOException("Registration failed");
        } finally {
            conn.disconnect();
        }
    }

    private static void refresh() throws IOException, JSONException {
        final long now = SystemClock.elapsedRealtime();
        if (now - lastRefresh < REFRESH_MS) return;
        lastRefresh = now;
        final HttpURLConnection conn = open("profiles");
        try {
            if (etag != null) conn.setRequestProperty("If-None-Match", etag);
            final int status = conn.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED) return;
            if (status != HttpURLConnection.HTTP_OK) throw new IOException("Sync failed");
            final Map<Long, Long> parsed = parseProfiles(new JSONArray(readResponse(conn)));
            final JSONObject cached = new JSONObject();
            for (Map.Entry<Long, Long> entry : parsed.entrySet()) {
                cached.put(Long.toString(entry.getKey()), Long.toString(entry.getValue()));
            }
            etag = conn.getHeaderField("ETag");
            prefs().edit().putString("badge_ids", cached.toString()).putString("etag", etag).apply();
            publish(parsed);
        } finally {
            conn.disconnect();
        }
    }

    static Map<Long, Long> parseProfiles(JSONArray profiles) {
        final Map<Long, Long> parsed = new HashMap<>();
        for (int i = 0; i < profiles.length(); i++) {
            final JSONObject profile = profiles.optJSONObject(i);
            if (profile == null || profile.optBoolean("deleted")) continue;
            final long peer = exactId(profile.opt("id"));
            final String type = profile.optString("type");
            if (!(peer > 0 && "USER".equals(type)) && !(peer < 0 && "CHAT".equals(type))) continue;
            final JSONObject badge = profile.optJSONObject("badge");
            final long document = badge == null ? 0 : exactId(badge.opt("documentId"));
            if (document > 0) parsed.put(peer, document);
        }
        return parsed;
    }

    private static long exactId(Object value) {
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static HttpURLConnection open(String path) throws IOException {
        final HttpURLConnection conn = (HttpURLConnection) new URL(API + path).openConnection();
        conn.setConnectTimeout(8_000);
        conn.setReadTimeout(8_000);
        conn.setInstanceFollowRedirects(false);
        conn.setRequestProperty("Accept", "application/json");
        return conn;
    }

    private static String readResponse(HttpURLConnection conn) throws IOException {
        try (InputStream input = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            final byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (count > MAX_BYTES - out.size()) throw new IOException("Badge response too large");
                out.write(buffer, 0, count);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void publish(Map<Long, Long> next) {
        if (next.equals(badges)) return;
        badges = Collections.unmodifiableMap(next);
        notifyProfilesChanged();
    }

    static void notifyProfilesChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
                if (UserConfig.getInstance(i).isClientActivated()) {
                    NotificationCenter.getInstance(i).postNotificationName(
                            NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_EMOJI_STATUS);
                }
            }
        });
    }

    public static final long SUPPORTER_ID = 5253879175021898470L;

    public static long documentFor(TLRPC.User user, TLRPC.Chat chat) {
        if (!AsteraPreferences.showBadges()) return 0L;
        final long peer = user != null ? user.id : chat == null ? 0L
                : ChatObject.isChannel(chat) ? -(CHANNEL_OFFSET + chat.id) : -chat.id;
        return badges.getOrDefault(peer, 0L);
    }

    public static int descriptionFor(long id) {
        if (id == 5253648561047910389L) return org.telegram.messenger.R.string.AsteraBadgeTesterInfo;
        if (id == 5255911776884664742L) return org.telegram.messenger.R.string.AsteraBadgeModeratorInfo;
        if (id == 5253746061100492865L) return org.telegram.messenger.R.string.AsteraBadgeSupportInfo;
        if (id == SUPPORTER_ID) return org.telegram.messenger.R.string.AsteraBadgeSupporterInfo;
        if (id == 5255861147810181680L) return org.telegram.messenger.R.string.AsteraBadgeOfficialInfo;
        if (id == 5254000177135534807L) return org.telegram.messenger.R.string.AsteraBadgeDeveloperInfo;
        return org.telegram.messenger.R.string.AsteraShowBadgesInfo;
    }

    public static CharSequence decorateUser(CharSequence text, SimpleTextView view, TLRPC.User user) {
        return user == null ? text : decorate(text, view, documentFor(user, null));
    }

    public static CharSequence decorateChat(CharSequence text, SimpleTextView view, TLRPC.Chat chat) {
        return chat == null ? text : decorate(text, view, documentFor(null, chat));
    }

    private static CharSequence decorate(CharSequence text, SimpleTextView view, long document) {
        if (document == 0 || text == null) return text;
        final SpannableStringBuilder result = new SpannableStringBuilder(text);
        result.append(" ");
        final int start = result.length();
        result.append("◈");
        result.setSpan(new AnimatedEmojiSpan(document, view.getPaint().getFontMetricsInt()),
                start, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return result;
    }
}
