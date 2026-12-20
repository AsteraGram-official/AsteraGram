package com.asteragram.messenger.proxy;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.utils.proxy.ProxySettings;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * AsteraGram: finds a working public MTProto proxy automatically.
 *
 * <p>It downloads a public, community-maintained MTProto proxy list, pings each
 * candidate, keeps the ones that answer, enables the fastest one and turns on
 * Telegram's own proxy rotation so the app fails over to the next working proxy
 * on its own. The proxies are public and shared — they are not run by AsteraGram.
 */
public final class AutoProxyFinder {

    public interface Callback {
        /** Progress update; one of the AsteraAutoProxy* string resources already resolved. */
        void onStatus(String message);
        /** Done. success true → best proxy enabled with the given ping (ms). */
        void onFinished(boolean success, SharedConfig.ProxyInfo chosen, int pingMs);
    }

    // Public, open MTProto proxy lists (community-maintained, not run by AsteraGram).
    private static final String[] SOURCES = {
            "https://mtpro.xyz/api/?type=mtproto",
            "https://api.mtpro.xyz/?type=mtproto"
    };

    private static final int MAX_CANDIDATES = 40;      // cap how many we ping
    private static final int KEEP_WORKING = 8;         // how many working proxies to store for rotation
    private static final long PING_TIMEOUT_MS = 9000;  // overall ping budget

    private static volatile boolean running;

    private AutoProxyFinder() {
    }

    public static boolean isRunning() {
        return running;
    }

    public static void find(int account, String searchingMsg, String checkingMsg,
                            String noneMsg, Callback callback) {
        if (running) {
            return;
        }
        running = true;
        Thread thread = new Thread(() -> {
            try {
                post(callback, cb -> cb.onStatus(searchingMsg));
                List<ProxySettings> candidates = fetchCandidates();
                if (candidates.isEmpty()) {
                    finish(callback, false, null, 0, noneMsg);
                    return;
                }
                post(callback, cb -> cb.onStatus(checkingMsg));
                List<Result> working = pingAll(account, candidates);
                if (working.isEmpty()) {
                    finish(callback, false, null, 0, noneMsg);
                    return;
                }
                Collections.sort(working, Comparator.comparingInt(r -> r.ping));
                Result best = working.get(0);
                applyOnUiThread(account, working, best);
                finish(callback, true, best.info, best.ping, null);
            } catch (Throwable t) {
                finish(callback, false, null, 0, noneMsg);
            } finally {
                running = false;
            }
        }, "AsteraAutoProxyFinder");
        thread.setDaemon(true);
        thread.start();
    }

    private static final class Result {
        final SharedConfig.ProxyInfo info;
        final int ping;
        Result(SharedConfig.ProxyInfo info, int ping) {
            this.info = info;
            this.ping = ping;
        }
    }

    private static List<ProxySettings> fetchCandidates() {
        ArrayList<ProxySettings> out = new ArrayList<>();
        for (String source : SOURCES) {
            String body = httpGet(source);
            if (TextUtils.isEmpty(body)) {
                continue;
            }
            parseInto(body, out);
            if (!out.isEmpty()) {
                break;
            }
        }
        return out;
    }

    private static void parseInto(String body, List<ProxySettings> out) {
        try {
            JSONArray arr = new JSONArray(body);
            for (int i = 0; i < arr.length() && out.size() < MAX_CANDIDATES; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String host = o.optString("host", o.optString("ip", ""));
                int port = o.optInt("port", 0);
                String secret = o.optString("secret", "");
                if (TextUtils.isEmpty(host) || port <= 0 || TextUtils.isEmpty(secret)) {
                    continue;
                }
                try {
                    ProxySettings settings = ProxySettings.builder()
                            .setType(ProxySettings.Type.MTPROTO)
                            .setAddress(host)
                            .setPort(port)
                            .setSecret(secret)
                            .build();
                    if (settings.isValid()) {
                        out.add(settings);
                    }
                } catch (Throwable ignore) {
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private static List<Result> pingAll(int account, List<ProxySettings> candidates) {
        final ArrayList<Result> working = new ArrayList<>();
        final CountDownLatch latch = new CountDownLatch(candidates.size());
        for (ProxySettings settings : candidates) {
            final SharedConfig.ProxyInfo info = new SharedConfig.ProxyInfo(settings);
            try {
                ConnectionsManager.getInstance(account).checkProxy(settings, time -> {
                    try {
                        if (time != -1) {
                            synchronized (working) {
                                working.add(new Result(info, (int) time));
                            }
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            } catch (Throwable t) {
                latch.countDown();
            }
        }
        try {
            latch.await(PING_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignore) {
        }
        synchronized (working) {
            return new ArrayList<>(working);
        }
    }

    private static void applyOnUiThread(int account, List<Result> working, Result best) {
        final CountDownLatch done = new CountDownLatch(1);
        AndroidUtilities.runOnUIThread(() -> {
            try {
                ProxyController controller = ProxyController.getInstance();
                int added = 0;
                for (Result r : working) {
                    controller.addProxy(r.info);
                    if (++added >= KEEP_WORKING) {
                        break;
                    }
                }
                controller.setCurrentProxy(best.info);

                android.content.SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
                best.info.settings.toSharedPreferences(editor);
                editor.putBoolean("proxy_enabled", true);
                editor.apply();

                // Turn on Telegram's own rotation so it fails over to the next working proxy automatically.
                if (added > 1) {
                    SharedConfig.proxyRotationEnabled = true;
                    SharedConfig.saveConfig();
                }

                ConnectionsManager.setProxySettings(true, best.info.settings);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
            } catch (Throwable ignore) {
            } finally {
                done.countDown();
            }
        });
        try {
            done.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignore) {
        }
    }

    private static String httpGet(String spec) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(spec);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "AsteraGram");
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code != 200) {
                return null;
            }
            InputStream in = conn.getInputStream();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                char[] buf = new char[4096];
                int n;
                while ((n = reader.read(buf)) != -1) {
                    sb.append(buf, 0, n);
                    if (sb.length() > 1_000_000) {
                        break;
                    }
                }
            }
            return sb.toString();
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    private interface CallbackAction {
        void run(Callback cb);
    }

    private static void post(Callback cb, CallbackAction action) {
        if (cb == null) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> action.run(cb));
    }

    private static void finish(Callback cb, boolean success, SharedConfig.ProxyInfo info, int ping, String failMsg) {
        if (cb == null) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (!success && failMsg != null) {
                cb.onStatus(failMsg);
            }
            cb.onFinished(success, info, ping);
        });
    }
}
