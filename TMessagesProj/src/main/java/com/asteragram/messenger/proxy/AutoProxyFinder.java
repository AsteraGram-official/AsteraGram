package com.asteragram.messenger.proxy;

import android.net.Uri;
import android.os.SystemClock;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.utils.proxy.ProxySettings;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * AsteraGram: finds a working public MTProto proxy automatically.
 *
 * <p>It downloads public, community-maintained MTProto proxy lists, drops the servers that
 * don't even accept a connection, runs Telegram's own proxy check on the rest, enables the
 * fastest one that answers and turns on Telegram's proxy rotation so the app fails over to the
 * next working proxy on its own. The proxies are public and shared — they are not run by AsteraGram.
 *
 * <p>All public methods must be called on the UI thread. Only one search runs at a time; it lives
 * longer than the screen that started it, so a reopened screen picks it up with {@link #attach}.
 */
public final class AutoProxyFinder {

    public interface Callback {
        /** Progress update; one of the messages passed to find(). */
        void onStatus(String message);
        /** One more proxy has answered, or not: then ping is negative. */
        default void onChecked(int pingMs) {
        }
        /** Done. success true → best proxy enabled with the given ping (ms). */
        void onFinished(boolean success, SharedConfig.ProxyInfo chosen, int pingMs);
    }

    private static final String ASTERA_PROXY_ENDPOINT =
            "https://cbawpqxskmqakecojbja.supabase.co/functions/v1/astera-proxies";
    private static final String ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNiYXdwcXhza21xYWtlY29qYmphIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTczMjM5NDAsImV4cCI6MjExMjg5OTk0MH0.ZOOhH9NsWQJLJDiEPOKw495c-tgdr-9hJgGH2W6To1k";

    // Public, open MTProto proxy lists (community-maintained, not run by AsteraGram). Each row is one
    // list with its mirrors: jsdelivr is reachable in many places where raw.githubusercontent isn't.
    // All lists are read at once, so a dead or blocked one doesn't hold the search up.
    private static final String[][] SOURCES = {
            {
                    "https://raw.githubusercontent.com/SoliSpirit/mtproto/master/verified.txt",
                    "https://cdn.jsdelivr.net/gh/SoliSpirit/mtproto@master/verified.txt"
            },
            {
                    "https://raw.githubusercontent.com/MisterOrangeGreen/proxy-list/main/all_proxies.txt",
                    "https://cdn.jsdelivr.net/gh/MisterOrangeGreen/proxy-list@main/all_proxies.txt"
            },
            {
                    "https://raw.githubusercontent.com/suryadev-sm/free-mtproto-proxy-list/main/proxies.txt",
                    "https://cdn.jsdelivr.net/gh/suryadev-sm/free-mtproto-proxy-list@main/proxies.txt"
            },
            {
                    "https://raw.githubusercontent.com/tgmtproxy/telegram-mtproto-proxy-list/main/proxies.txt",
                    "https://cdn.jsdelivr.net/gh/tgmtproxy/telegram-mtproto-proxy-list@main/proxies.txt"
            },
            {
                    ASTERA_PROXY_ENDPOINT
            }
    };

    private static final int MAX_PER_SOURCE = 100;
    private static final int MAX_CANDIDATES = 200;      // cap how many we look at
    private static final long FETCH_BUDGET_MS = 14000;

    private static final int CONNECT_THREADS = 40;
    private static final int CONNECT_TIMEOUT_MS = 2500;
    private static final long CONNECT_BUDGET_MS = 9000;
    private static final int ENOUGH_REACHABLE = 40;

    // The native side checks only 4 proxies at a time and queues the rest, so feed it no more than that:
    // otherwise dead servers use up the whole budget and a cancelled search keeps the queue busy.
    private static final int PARALLEL_CHECKS = 4;
    private static final int ENOUGH_WORKING = 5;        // kept for rotation, the fastest one is enabled
    private static final long CHECK_BUDGET_MS = 25000;

    // UI thread only, except for the reads of current in isCancelled().
    private static volatile Search current;

    private static final class Search {
        Callback callback;
        String status;
    }

    private AutoProxyFinder() {
    }

    public static boolean isRunning() {
        return current != null;
    }

    /** Status line of the running search, null when nothing is running. */
    public static String getStatus() {
        Search search = current;
        return search != null ? search.status : null;
    }

    /** Hands the running search over to another listener, for example a reopened screen. */
    public static void attach(Callback callback) {
        Search search = current;
        if (search != null) {
            search.callback = callback;
        }
    }

    /** Lets a closed screen go; the search itself goes on. */
    public static void detach(Callback callback) {
        Search search = current;
        if (search != null && search.callback == callback) {
            search.callback = null;
        }
    }

    /** Stops the search. Its callback is not called any more and no proxy gets enabled. */
    public static void cancel() {
        current = null;
    }

    public static void find(int account, String searchingMsg, String checkingMsg, Callback callback) {
        if (current != null) {
            return;
        }
        final Search search = new Search();
        search.callback = callback;
        search.status = searchingMsg;
        current = search;
        Thread thread = new Thread(() -> {
            List<Result> working = Collections.emptyList();
            try {
                List<ProxySettings> candidates = fetchCandidates();
                if (!candidates.isEmpty() && !isCancelled(search)) {
                    postStatus(search, checkingMsg);
                    working = checkAll(search, account, findReachable(search, candidates));
                    Collections.sort(working, Comparator.comparingInt(r -> r.ping));
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            final List<Result> found = working;
            AndroidUtilities.runOnUIThread(() -> finish(search, found));
        }, "AsteraAutoProxyFinder");
        thread.setDaemon(true);
        thread.start();
    }

    private static boolean isCancelled(Search search) {
        return current != search;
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
        ExecutorService pool = Executors.newFixedThreadPool(SOURCES.length);
        try {
            ArrayList<Future<List<ProxySettings>>> lists = new ArrayList<>();
            for (String[] mirrors : SOURCES) {
                lists.add(pool.submit(() -> fetchList(mirrors)));
            }
            final long deadline = SystemClock.elapsedRealtime() + FETCH_BUDGET_MS;
            ArrayList<List<ProxySettings>> loaded = new ArrayList<>();
            for (Future<List<ProxySettings>> list : lists) {
                try {
                    loaded.add(list.get(Math.max(1, deadline - SystemClock.elapsedRealtime()), TimeUnit.MILLISECONDS));
                } catch (TimeoutException | java.util.concurrent.ExecutionException ignore) {
                } catch (InterruptedException e) {
                    break;
                }
            }
            // Take the lists in turns, so that one long stale list doesn't push the others out.
            ArrayList<ProxySettings> out = new ArrayList<>();
            HashSet<String> seen = new HashSet<>();
            for (int i = 0; i < MAX_PER_SOURCE; i++) {
                for (List<ProxySettings> list : loaded) {
                    if (i < list.size() && out.size() < MAX_CANDIDATES) {
                        ProxySettings settings = list.get(i);
                        if (seen.add(settings.getAddress() + ":" + settings.getPort())) {
                            out.add(settings);
                        }
                    }
                }
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }

    private static List<ProxySettings> fetchList(String[] mirrors) {
        ArrayList<ProxySettings> out = new ArrayList<>();
        for (String source : mirrors) {
            String body = httpGet(source);
            if (TextUtils.isEmpty(body)) {
                continue;
            }
            HashSet<String> seen = new HashSet<>();
            // Try JSON first; fall back to parsing t.me/proxy links from a plain text body.
            parseJsonInto(body, out, seen);
            if (out.isEmpty()) {
                parseLinksInto(body, out, seen);
            }
            if (!out.isEmpty()) {
                break;
            }
        }
        return out;
    }

    /** Servers that accept a TCP connection, the quickest first. */
    private static List<ProxySettings> findReachable(Search search, List<ProxySettings> candidates) {
        final LinkedBlockingQueue<ProxySettings> reachable = new LinkedBlockingQueue<>();
        final CountDownLatch left = new CountDownLatch(candidates.size());
        ExecutorService pool = Executors.newFixedThreadPool(CONNECT_THREADS);
        try {
            for (ProxySettings settings : candidates) {
                pool.execute(() -> {
                    try (Socket socket = new Socket()) {
                        if (!isCancelled(search)) {
                            socket.connect(new InetSocketAddress(settings.getAddress(), settings.getPort()), CONNECT_TIMEOUT_MS);
                            reachable.add(settings);
                        }
                    } catch (Throwable ignore) {
                    } finally {
                        left.countDown();
                    }
                });
            }
            final long deadline = SystemClock.elapsedRealtime() + CONNECT_BUDGET_MS;
            while (!isCancelled(search) && reachable.size() < ENOUGH_REACHABLE && SystemClock.elapsedRealtime() < deadline) {
                if (left.await(100, TimeUnit.MILLISECONDS)) {
                    break;
                }
            }
        } catch (InterruptedException ignore) {
        } finally {
            pool.shutdownNow();
        }
        return new ArrayList<>(reachable);
    }

    /** Runs Telegram's own check through each proxy, a few at a time, until enough of them answer. */
    private static List<Result> checkAll(Search search, int account, List<ProxySettings> candidates) {
        final ArrayList<Result> working = new ArrayList<>();
        final LinkedBlockingQueue<Result> answers = new LinkedBlockingQueue<>();
        final long deadline = SystemClock.elapsedRealtime() + CHECK_BUDGET_MS;
        int next = 0;
        int active = 0;
        while (!isCancelled(search) && working.size() < ENOUGH_WORKING) {
            while (active < PARALLEL_CHECKS && next < candidates.size()) {
                final SharedConfig.ProxyInfo info = new SharedConfig.ProxyInfo(candidates.get(next++));
                active++;
                ConnectionsManager.getInstance(account).checkProxy(info.settings, time -> answers.add(new Result(info, (int) time)));
            }
            final long wait = deadline - SystemClock.elapsedRealtime();
            if (active == 0 || wait <= 0) {
                break;
            }
            try {
                Result answer = answers.poll(Math.min(wait, 250), TimeUnit.MILLISECONDS);
                if (answer != null) {
                    active--;
                    if (answer.ping >= 0) {
                        working.add(answer);
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!isCancelled(search) && search.callback != null) {
                            search.callback.onChecked(answer.ping);
                        }
                    });
                }
            } catch (InterruptedException e) {
                break;
            }
        }
        return working;
    }

    private static void postStatus(Search search, String status) {
        AndroidUtilities.runOnUIThread(() -> {
            if (isCancelled(search)) {
                return;
            }
            search.status = status;
            if (search.callback != null) {
                search.callback.onStatus(status);
            }
        });
    }

    private static void finish(Search search, List<Result> working) {
        if (isCancelled(search)) {
            return;
        }
        current = null;
        SharedConfig.ProxyInfo chosen = null;
        if (!working.isEmpty()) {
            try {
                chosen = apply(working);
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
        if (search.callback != null) {
            search.callback.onFinished(chosen != null, chosen, chosen != null ? working.get(0).ping : 0);
        }
    }

    private static SharedConfig.ProxyInfo apply(List<Result> working) {
        final ProxyController controller = ProxyController.getInstance();
        SharedConfig.ProxyInfo best = null;
        // addProxy() puts a new proxy on top of the list, so go from the slowest to the fastest.
        for (int i = working.size() - 1; i >= 0; i--) {
            // A proxy that is already in the list comes back as the stored object.
            best = controller.addProxy(working.get(i).info);
            best.ping = working.get(i).ping;
            best.available = true;
            best.availableCheckTime = SystemClock.elapsedRealtime();
        }
        controller.setCurrentProxy(best);
        controller.saveProxyList();

        android.content.SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
        best.settings.toSharedPreferences(editor);
        editor.putBoolean("proxy_enabled", true);
        editor.apply();

        // Turn on Telegram's own rotation so it fails over to the next working proxy automatically.
        if (working.size() > 1) {
            SharedConfig.proxyRotationEnabled = true;
            SharedConfig.saveConfig();
        }

        ConnectionsManager.setProxySettings(true, best.settings);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
        return best;
    }

    private static void addCandidate(String host, int port, String secret, List<ProxySettings> out, Set<String> seen) {
        if (TextUtils.isEmpty(host) || port <= 0 || TextUtils.isEmpty(secret) || out.size() >= MAX_PER_SOURCE) {
            return;
        }
        secret = secret.trim();
        String key = host + ":" + port;
        if (!seen.add(key)) {
            return;
        }
        try {
            ProxySettings settings = ProxySettings.builder()
                    .setType(ProxySettings.Type.MTPROTO)
                    .setAddress(host.trim())
                    .setPort(port)
                    .setSecret(secret)
                    .build();
            if (settings.isValid()) {
                out.add(settings);
            }
        } catch (Throwable ignore) {
        }
    }

    private static void parseJsonInto(String body, List<ProxySettings> out, Set<String> seen) {
        try {
            body = body.trim();
            JSONArray arr;
            if (body.startsWith("{")) {
                // Some mirrors wrap the list in an object.
                JSONObject root = new JSONObject(body);
                arr = root.optJSONArray("proxies");
                if (arr == null) arr = root.optJSONArray("data");
                if (arr == null) arr = root.optJSONArray("result");
                if (arr == null) return;
            } else {
                arr = new JSONArray(body);
            }
            for (int i = 0; i < arr.length() && out.size() < MAX_PER_SOURCE; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String host = o.optString("host", o.optString("ip", o.optString("server", "")));
                int port = o.optInt("port", 0);
                if (port <= 0) {
                    try { port = Integer.parseInt(o.optString("port", "0").trim()); } catch (Throwable ignore) {}
                }
                String secret = o.optString("secret", "");
                addCandidate(host, port, secret, out, seen);
            }
        } catch (Throwable ignore) {
        }
    }

    // Parses t.me/proxy and tg://proxy links out of any text body.
    private static void parseLinksInto(String body, List<ProxySettings> out, Set<String> seen) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?:tg://proxy\\?|t\\.me/proxy\\?)([^\\s\"'<>]+)")
                    .matcher(body);
            while (m.find() && out.size() < MAX_PER_SOURCE) {
                String query = m.group(1);
                String server = null, secret = null;
                int port = 0;
                for (String part : query.split("&")) {
                    int eq = part.indexOf('=');
                    if (eq <= 0) continue;
                    String k = part.substring(0, eq);
                    String v = part.substring(eq + 1);
                    if ("server".equals(k)) server = v;
                    else if ("port".equals(k)) { try { port = Integer.parseInt(v.trim()); } catch (Throwable ignore) {} }
                    else if ("secret".equals(k)) secret = Uri.decode(v);
                }
                addCandidate(server, port, secret, out, seen);
            }
        } catch (Throwable ignore) {
        }
    }

    private static String httpGet(String spec) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(spec);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(6000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "AsteraGram");
            conn.setRequestProperty("Accept", "application/json");
            // Supabase edge function needs the anon key; harmless as extra headers for other sources.
            if (spec.contains("supabase.co")) {
                conn.setRequestProperty("apikey", ANON_KEY);
                conn.setRequestProperty("Authorization", "Bearer " + ANON_KEY);
            }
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
}
