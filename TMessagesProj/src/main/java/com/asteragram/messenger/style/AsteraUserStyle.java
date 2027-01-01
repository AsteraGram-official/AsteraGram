package com.asteragram.messenger.style;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.LongSparseArray;
import android.util.SparseIntArray;

import com.asteragram.messenger.banner.BannerNet;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * AsteraGram: the color of a user's name and the frame of the avatar. A user picks the own two colors, and everyone with
 * AsteraGram sees them. The server gives one short list with all colors, so drawing never waits for the network.
 * The own colors are changed only with the data that Telegram signs for the account, as for the banners.
 */
public final class AsteraUserStyle {

    private static final String URL_STYLE = "https://cbawpqxskmqakecojbja.supabase.co/functions/v1/astera-style";
    private static final String ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNiYXdwcXhza21xYWtlY29qYmphIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTczMjM5NDAsImV4cCI6MjExMjg5OTk0MH0.ZOOhH9NsWQJLJDiEPOKw495c-tgdr-9hJgGH2W6To1k";
    private static final long REFRESH = 15 * 60 * 1000L;
    private static final long RETRY = 2 * 60 * 1000L;
    private static final int MAX_LIST = 4 * 1024 * 1024;

    public static final int STATE_SAVED = 0, STATE_SAVING = 1, STATE_FAILED = 2;

    /** name and frame of one user, 0 = not set */
    private static final class Style {
        final int name, frame;

        Style(int name, int frame) {
            this.name = name;
            this.frame = frame;
        }
    }

    // replaced as a whole, so any thread can read it
    private static volatile LongSparseArray<Style> styles = new LongSparseArray<>();
    private static volatile LongSparseArray<Style> own;
    private static volatile long nextCheck;
    private static volatile boolean loading;
    private static final SparseIntArray readable = new SparseIntArray();
    private static final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF frameRect = new RectF();

    private AsteraUserStyle() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("astera_user_style", 0);
    }

    private static Style get(long userId) {
        if (userId <= 0) {
            return null;
        }
        if (System.currentTimeMillis() > nextCheck) {
            refresh();
        }
        LongSparseArray<Style> mine = own;
        if (mine == null) {
            mine = loadOwn();
        }
        final Style style = mine.get(userId);
        return style != null ? style : styles.get(userId);
    }

    private static synchronized LongSparseArray<Style> loadOwn() {
        if (own == null) {
            final LongSparseArray<Style> map = new LongSparseArray<>();
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                final long id = UserConfig.getInstance(a).getClientUserId();
                if (id != 0 && prefs().contains("name_" + id)) {
                    map.put(id, new Style(prefs().getInt("name_" + id, 0), prefs().getInt("frame_" + id, 0)));
                }
            }
            own = map;
        }
        return own;
    }

    /** the color as the user picked it, 0 = not set */
    public static int getNameColor(long userId) {
        final Style style = get(userId);
        return style == null ? 0 : style.name;
    }

    public static int getFrameColor(long userId) {
        final Style style = get(userId);
        return style == null ? 0 : style.frame;
    }

    /** the color of the name that can be read on this theme, 0 = not set */
    public static int getNameColor(long userId, Theme.ResourcesProvider resourcesProvider) {
        final int color = getNameColor(userId);
        return color == 0 ? 0 : readable(color, AndroidUtilities.computePerceivedBrightness(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)) < .5f);
    }

    /** black on black and white on white cannot be read: such a color goes a little to the other side, its tone stays */
    public static int readable(int color, boolean dark) {
        final int key = dark ? color : color & 0x7fffffff;
        synchronized (readable) {
            final int index = readable.indexOfKey(key);
            if (index >= 0) {
                return readable.valueAt(index);
            }
        }
        final double background = dark ? .012 : .87;
        int result = color;
        for (int step = 1; step <= 20; step++) {
            final double light = luminance(result);
            final double contrast = (Math.max(light, background) + .05) / (Math.min(light, background) + .05);
            if (contrast >= (dark ? 3 : 2)) {
                break;
            }
            final float t = step / 20f;
            final int to = dark ? 255 : 0;
            result = Color.rgb(
                Math.round(Color.red(color) + (to - Color.red(color)) * t),
                Math.round(Color.green(color) + (to - Color.green(color)) * t),
                Math.round(Color.blue(color) + (to - Color.blue(color)) * t));
        }
        synchronized (readable) {
            if (readable.size() > 512) {
                readable.clear();
            }
            readable.put(key, result);
        }
        return result;
    }

    private static double luminance(int color) {
        return .2126 * linear(Color.red(color)) + .7152 * linear(Color.green(color)) + .0722 * linear(Color.blue(color));
    }

    private static double linear(int channel) {
        final double c = channel / 255.0;
        return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }

    /** colors the name in a text view; the view goes back to its own color when the user has none */
    public static void applyName(SimpleTextView view, long userId, Theme.ResourcesProvider resourcesProvider) {
        if (view != null) {
            view.setAsteraColor(getNameColor(userId, resourcesProvider));
        }
    }

    /** the frame lies on the edge of the avatar, inside it, so nothing around the avatar moves */
    public static void drawFrame(Canvas canvas, long userId, ImageReceiver avatar) {
        drawFrame(canvas, userId, avatar, 1f);
    }

    public static void drawFrame(Canvas canvas, long userId, ImageReceiver avatar, float alpha) {
        if (userId <= 0 || avatar == null || !avatar.getVisible()) {
            return;
        }
        final int color = getFrameColor(userId);
        if (color == 0) {
            return;
        }
        frameRect.set(avatar.getImageX(), avatar.getImageY(), avatar.getImageX2(), avatar.getImageY2());
        drawFrame(canvas, color, frameRect, avatar.getRoundRadius()[0], alpha * avatar.getAlpha());
    }

    public static void drawFrame(Canvas canvas, int color, RectF bounds, float radius, float alpha) {
        if (alpha <= 0 || bounds.width() <= 0) {
            return;
        }
        final float width = getFrameWidth(bounds.width());
        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(width);
        framePaint.setColor(color);
        framePaint.setAlpha(Math.round(255 * Math.min(1f, alpha)));
        final float inset = width / 2f;
        final float r = Math.max(0, Math.min(radius, Math.min(bounds.width(), bounds.height()) / 2f) - inset);
        canvas.drawRoundRect(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset, r, r, framePaint);
    }

    private static float getFrameWidth(float size) {
        return Math.max(AndroidUtilities.dpf2(1.5f), size * .05f);
    }

    // own colors

    public static int getState(int account) {
        return prefs().getInt("state_" + UserConfig.getInstance(account).getClientUserId(), STATE_SAVED);
    }

    private static void setState(long id, int state) {
        prefs().edit().putInt("state_" + id, state).apply();
    }

    /** shows the colors here at once; {@link #publish} sends them to the others. 0 = not set */
    public static void setOwn(int account, int name, int frame) {
        final long id = UserConfig.getInstance(account).getClientUserId();
        if (id == 0) {
            return;
        }
        name = name == 0 ? 0 : name | 0xff000000;
        frame = frame == 0 ? 0 : frame | 0xff000000;
        prefs().edit().putInt("name_" + id, name).putInt("frame_" + id, frame).putInt("state_" + id, STATE_SAVING).putLong("time_" + id, System.currentTimeMillis()).apply();
        final LongSparseArray<Style> map = loadOwn().clone();
        map.put(id, new Style(name, frame));
        own = map;
        notifyChanged();
    }

    /** done gets null when the others can see the colors, or an error text. UI thread. */
    public static void publish(int account, Utilities.Callback<String> done) {
        final long id = UserConfig.getInstance(account).getClientUserId();
        final int name = getNameColor(id), frame = getFrameColor(id);
        final Utilities.Callback<String> finish = error -> {
            // the colors may have changed again meanwhile: then the newer request says how it ended
            if (name == getNameColor(id) && frame == getFrameColor(id)) {
                setState(id, error == null ? STATE_SAVED : STATE_FAILED);
                if (done != null) {
                    done.run(error);
                }
            }
        };
        BannerNet.requestInitData(account, (bot, initData) -> NET.execute(() -> {
            HttpURLConnection c = null;
            String error = LocaleController.getString(R.string.AsteraBannerErrorNetwork);
            try {
                final JSONObject body = new JSONObject();
                body.put("bot", String.valueOf(bot));
                body.put("init_data", initData);
                body.put("name", name == 0 ? JSONObject.NULL : (Object) (name & 0xffffff));
                body.put("frame", frame == 0 ? JSONObject.NULL : (Object) (frame & 0xffffff));
                c = open("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body.toString().getBytes("UTF-8"));
                }
                final int code = c.getResponseCode();
                if (code == 200) {
                    error = null;
                } else {
                    FileLog.d("astera style: " + code);
                    error = LocaleController.getString(R.string.AsteraChannelBannerRetry);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
            final String result = error;
            AndroidUtilities.runOnUIThread(() -> finish.run(result));
        }), finish);
    }

    // its own thread: the app's common queue would wait for the server
    private static final ExecutorService NET = Executors.newSingleThreadExecutor();

    private static HttpURLConnection open(String method) throws Exception {
        final HttpURLConnection c = (HttpURLConnection) new URL(URL_STYLE).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(6000);
        c.setReadTimeout(12000);
        c.setRequestProperty("apikey", ANON_KEY);
        c.setRequestProperty("Authorization", "Bearer " + ANON_KEY);
        return c;
    }

    // the list of everyone

    private static File file() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "astera_user_styles.txt");
    }

    private static synchronized void refresh() {
        if (loading || System.currentTimeMillis() <= nextCheck) {
            return;
        }
        loading = true;
        final boolean first = nextCheck == 0;
        nextCheck = System.currentTimeMillis() + RETRY;
        NET.execute(() -> {
            if (first) {
                try (InputStream in = new FileInputStream(file())) {
                    apply(new String(read(in), "UTF-8"));
                } catch (Throwable ignore) {
                }
            }
            HttpURLConnection c = null;
            try {
                c = open("GET");
                if (c.getResponseCode() == 200) {
                    final byte[] data = read(c.getInputStream());
                    apply(new String(data, "UTF-8"));
                    AndroidUtilities.runOnUIThread(AsteraUserStyle::dropSavedOwn);
                    nextCheck = System.currentTimeMillis() + REFRESH;
                    try (OutputStream out = new FileOutputStream(file())) {
                        out.write(data);
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            } finally {
                if (c != null) {
                    c.disconnect();
                }
                loading = false;
            }
            // colors that could not be sent before
            AndroidUtilities.runOnUIThread(() -> {
                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                    if (UserConfig.getInstance(a).isClientActivated() && getState(a) != STATE_SAVED) {
                        publish(a, null);
                    }
                }
            });
        });
    }

    /** lines "user,name,frame", "-" = not set */
    private static void apply(String text) {
        final LongSparseArray<Style> map = new LongSparseArray<>();
        for (String line : text.split("\n")) {
            final String[] parts = line.trim().split(",");
            if (parts.length == 3) {
                try {
                    map.put(Long.parseLong(parts[0]), new Style(color(parts[1]), color(parts[2])));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        final LongSparseArray<Style> old = styles;
        boolean same = old.size() == map.size();
        for (int i = 0; same && i < map.size(); i++) {
            final Style a = map.valueAt(i), b = old.valueAt(i);
            same = map.keyAt(i) == old.keyAt(i) && a.name == b.name && a.frame == b.frame;
        }
        if (!same) {
            styles = map;
            AndroidUtilities.runOnUIThread(AsteraUserStyle::notifyChanged);
        }
    }

    /** colors that are on the server come from its list: they may have been changed on another phone. UI thread. */
    private static void dropSavedOwn() {
        LongSparseArray<Style> map = null;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            final long id = UserConfig.getInstance(a).getClientUserId();
            if (id != 0 && prefs().contains("name_" + id) && getState(a) == STATE_SAVED && Math.abs(System.currentTimeMillis() - prefs().getLong("time_" + id, 0)) > REFRESH / 3) {
                prefs().edit().remove("name_" + id).remove("frame_" + id).apply();
                if (map == null) {
                    map = loadOwn().clone();
                }
                map.remove(id);
            }
        }
        if (map != null) {
            own = map;
            notifyChanged();
        }
    }

    private static int color(String value) {
        return "-".equals(value) ? 0 : Integer.parseInt(value) | 0xff000000;
    }

    private static byte[] read(InputStream in) throws Exception {
        try (InputStream s = in) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buffer = new byte[8192];
            int n;
            while ((n = s.read(buffer)) > 0) {
                out.write(buffer, 0, n);
                if (out.size() > MAX_LIST) {
                    throw new IllegalStateException("too big");
                }
            }
            return out.toByteArray();
        }
    }

    private static void notifyChanged() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_NAME | MessagesController.UPDATE_MASK_AVATAR);
            }
        }
    }
}
