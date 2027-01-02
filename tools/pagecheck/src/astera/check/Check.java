package astera.check;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Goes through the settings of AsteraGram as a finger does, in the release build itself: a made up account and no network.
 * Everything is reached by name, so nothing of the app is needed to compile it.
 */
public final class Check extends Instrumentation {

    private static final String TAG = "CHECK";
    private static final int SETTINGS_TAB = 2;
    private static final String HOME = "com.asteragram.messenger.preferences.";

    private Bundle args;
    private ClassLoader loader;
    private Activity activity;
    private int shots;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        args = arguments;
        start();
    }

    private interface Code {
        void run() throws Exception;
    }

    private static void log(String text) {
        Log.i(TAG, text);
    }

    private void main(Code code) {
        final Throwable[] error = new Throwable[1];
        runOnMainSync(() -> {
            try {
                code.run();
            } catch (Throwable e) {
                error[0] = e;
            }
        });
        if (error[0] != null) {
            Log.e(TAG, "step failed", error[0]);
        }
    }

    private Class<?> cls(String name) throws Exception {
        return Class.forName(name, true, loader);
    }

    private static Field field(Class<?> c, String name) throws Exception {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                final Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignore) {
            }
        }
        throw new NoSuchFieldException(c + "." + name);
    }

    private static Object call(Object target, Class<?> c, String name, Object... values) throws Exception {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            next:
            for (Method m : k.getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getParameterTypes().length != values.length) {
                    continue;
                }
                final Class<?>[] types = m.getParameterTypes();
                for (int i = 0; i < types.length; i++) {
                    if (values[i] != null && !types[i].isPrimitive() && !types[i].isInstance(values[i])) {
                        continue next;
                    }
                }
                m.setAccessible(true);
                return m.invoke(target, values);
            }
        }
        throw new NoSuchMethodException(c + "." + name);
    }

    @Override
    public void onStart() {
        super.onStart();
        final Bundle result = new Bundle();
        try {
            loader = getTargetContext().getClassLoader();
            final String page = args.getString("page", "HOME"), theme = args.getString("theme", "NOIR");
            log("start page=" + page + " theme=" + theme + " sdk=" + android.os.Build.VERSION.SDK_INT);
            login();
            launch();
            listen();
            sleep(3500);
            shot("start");
            setTheme(theme);
            sleep(1500);
            final int base = depth();
            if (page.startsWith("NEWS") || page.equals("START") || page.equals("DAYNIGHT") || page.equals("SWIPE")) {
                if (page.startsWith("NEWS")) {
                    news();
                } else if (page.equals("DAYNIGHT")) {
                    dayNight();
                } else if (page.equals("SWIPE")) {
                    swipe(base);
                }
                state("end");
                log("DONE page=" + page + " theme=" + theme);
                result.putString("result", "ok");
                finish(Activity.RESULT_OK, result);
                return;
            }
            open(HOME + "MainPreferencesActivity");
            sleep(3000);
            shot("home");
            state("home");
            bubbles();
            if (page.equals("HOME")) {
                home();
            } else if (page.startsWith("FAST_")) {
                fast(page.substring(5), base);
            } else if (page.contains(".")) {
                open(page);
                sleep(2200);
                walk(page);
            } else {
                for (int round = 0; round < 1; round++) {
                    if (!tile(page)) {
                        break;
                    }
                    sleep(2200);
                    walk(page + round);
                    back(base + 1);
                    sleep(1500);
                }
            }
            state("end");
            log("DONE page=" + page + " theme=" + theme);
            result.putString("result", "ok");
        } catch (Throwable e) {
            Log.e(TAG, "FAILED", e);
            result.putString("result", "failed " + e);
        }
        finish(Activity.RESULT_OK, result);
    }

    private static void sleep(long ms) {
        SystemClock.sleep(ms);
    }

    // the start

    private void login() {
        main(() -> {
            call(null, cls("org.telegram.messenger.ApplicationLoader"), "postInitApplication");
            final Class<?> config = cls("org.telegram.messenger.UserConfig");
            final Object own = call(null, config, "getInstance", 0);
            call(own, config, "loadConfig");
            final Object user = cls("org.telegram.tgnet.TLRPC$TL_user").getDeclaredConstructor().newInstance();
            final Class<?> c = user.getClass();
            field(c, "id").setLong(user, 777000123L);
            field(c, "first_name").set(user, "Test");
            field(c, "phone").set(user, "10000000000");
            field(c, "self").setBoolean(user, true);
            field(c, "flags").setInt(user, 2 | 16 | 1024);
            field(c, "premium").setBoolean(user, !args.getString("page", "HOME").equals("NEWS"));
            call(own, config, "setCurrentUser", user);
            call(own, config, "saveConfig", true);
            final Class<?> messages = cls("org.telegram.messenger.MessagesController");
            call(call(null, messages, "getInstance", 0), messages, "putUser", user, true);
            final Class<?> extera = cls("com.asteragram.messenger.ExteraConfig");
            call(null, extera, "setShowFallingCapsuleSnow", true);
            call(null, extera, "setFallingCapsuleSnowStyle", 2);
            call(null, extera, "setShowChatHeaderGarland", true);
            // all the glass of a fast phone: an emulator counts as a slow one and gets none of it
            final Class<?> shared = cls("org.telegram.messenger.SharedConfig"), lite = cls("org.telegram.messenger.LiteMode");
            call(null, shared, "overrideDevicePerformanceClass", 2);
            call(null, lite, "setAllFlags", field(lite, "PRESET_HIGH").getInt(null) | 1 << 18 | 256 | 32);
            log("lite mode " + call(null, lite, "getValue") + ", glass " + call(null, lite, "isEnabled", 1 << 18));
            final Object usual = call(null, extera, "getTransitionAnimation");
            call(null, extera, "setTransitionAnimation", call(null, ((Enum<?>) usual).getDeclaringClass(), "valueOf", "SPRING"));
        });
    }

    /** Like a phone with a service of the special abilities on, MacroDroid for one: it reads all views of the page again and again. */
    private void listen() {
        if (!args.getString("listen", "1").equals("1")) {
            return;
        }
        final android.app.UiAutomation service = getUiAutomation();
        final android.accessibilityservice.AccessibilityServiceInfo info = service.getServiceInfo();
        info.eventTypes = android.view.accessibility.AccessibilityEvent.TYPES_ALL_MASK;
        info.notificationTimeout = 0;
        info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS | android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            | android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        service.setServiceInfo(info);
        final Thread reader = new Thread(() -> {
            int most = 0;
            while (true) {
                try {
                    final int count = read(service.getRootInActiveWindow(), 0);
                    if (count > most) {
                        log("the service reads " + (most = count) + " views");
                    }
                } catch (Throwable e) {
                    log("the service: " + e);
                }
                sleep(250);
            }
        });
        reader.setDaemon(true);
        reader.start();
    }

    private static int read(android.view.accessibility.AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 40) {
            return 0;
        }
        int count = 1;
        for (int i = 0; i < node.getChildCount(); i++) {
            count += read(node.getChild(i), depth + 1);
        }
        return count;
    }

    private void launch() {
        final ActivityMonitor monitor = addMonitor("org.telegram.ui.LaunchActivity", null, false);
        final Context context = getTargetContext();
        context.startActivity(new Intent().setClassName(context, "org.telegram.ui.LaunchActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activity = waitForMonitorWithTimeout(monitor, 40_000);
        log("activity " + activity);
    }

    /** NOIR, CLOUD; RAW_ and the key of any theme, for old builds; KEEP: what the app has chosen itself, which must be one of the two. */
    private void setTheme(String name) {
        if (name.equals("KEEP")) {
            final String key = theme();
            log("THEME KEPT " + key);
            need(key.startsWith("AsteraGram "), "the theme is " + key);
            return;
        }
        if (name.startsWith("RAW_")) {
            main(() -> {
                final Class<?> c = cls("org.telegram.ui.ActionBar.Theme");
                call(null, c, "applyTheme", call(null, c, "getTheme", name.substring(4).replace('_', ' ')));
            });
            sleep(1500);
            log("THEME SET " + theme());
            return;
        }
        main(() -> {
            final Class<?> c = cls(HOME + "appearance.AsteraThemePreset");
            final Object fragment = top();
            final View view = (View) call(fragment, fragment.getClass(), "getFragmentView");
            log("theme " + name + ": " + call(call(null, c, "valueOf", name), c, "apply", fragment, view));
        });
    }

    // the pages

    private Object top() throws Exception {
        return call(null, cls("org.telegram.ui.LaunchActivity"), "getLastFragment");
    }

    private List<?> stack() throws Exception {
        final Object fragment = top();
        if (fragment == null) {
            return new ArrayList<>();
        }
        final Object layout = call(fragment, fragment.getClass(), "getParentLayout");
        return layout == null ? new ArrayList<>() : (List<?>) call(layout, layout.getClass(), "getFragmentStack");
    }

    private int depth() {
        final int[] size = new int[1];
        main(() -> size[0] = stack().size());
        return size[0];
    }

    private String name() {
        final String[] name = new String[] { "?" };
        main(() -> name[0] = top() == null ? "none" : top().getClass().getSimpleName());
        return name[0];
    }

    private void open(String name) {
        main(() -> {
            final Object fragment = top();
            log("open " + name + " from " + fragment + ": " + call(fragment, fragment.getClass(), "presentFragment", cls(name).getDeclaredConstructor().newInstance()));
        });
    }

    /** Presses the tile of a page on the main page. */
    private boolean tile(String page) {
        final View[] found = new View[1];
        main(() -> {
            final Object fragment = top();
            final Object tiles = field(fragment.getClass(), "tiles").get(fragment);
            final Class<?> pages = cls(HOME + "home.HomeTiles$Page");
            found[0] = (View) call(tiles, tiles.getClass(), "get", call(null, pages, "valueOf", page));
            if (found[0] != null) {
                final View list = (View) field(fragment.getClass(), "listView").get(fragment);
                final int[] at = new int[2];
                found[0].getLocationOnScreen(at);
                call(list, list.getClass(), "scrollBy", 0, at[1] - list.getHeight() / 3);
            }
        });
        if (found[0] == null) {
            log("no tile " + page);
            return false;
        }
        sleep(500);
        log("tap tile " + page);
        // by the top: the middle may be a switch
        tap(found[0], .2f, .12f);
        return true;
    }

    private void back(int depth) {
        for (int i = 0; i < 6 && depth() > depth; i++) {
            final int before = depth();
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            // a slow emulator closes a page for seconds: a second press would close one more
            for (int wait = 0; wait < 30 && depth() == before; wait++) {
                sleep(150);
            }
            sleep(400);
        }
        log("back at " + name() + " depth " + depth());
    }

    // the finger

    private void touch(int action, long down, float x, float y) {
        final MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        try {
            sendPointerSync(event);
        } catch (Throwable e) {
            log("touch refused " + e);
        }
        event.recycle();
    }

    private void tap(float x, float y) {
        final long down = SystemClock.uptimeMillis();
        touch(MotionEvent.ACTION_DOWN, down, x, y);
        sleep(60);
        touch(MotionEvent.ACTION_UP, down, x, y);
    }

    private void tap(View view, float partX, float partY) {
        final int[] at = new int[2];
        main(() -> view.getLocationOnScreen(at));
        tap(at[0] + view.getWidth() * partX, at[1] + view.getHeight() * partY);
    }

    private void drag(float fromX, float fromY, float toX, float toY, int steps, long hold) {
        final long down = SystemClock.uptimeMillis();
        touch(MotionEvent.ACTION_DOWN, down, fromX, fromY);
        for (int i = 1; i <= steps; i++) {
            sleep(8);
            touch(MotionEvent.ACTION_MOVE, down, fromX + (toX - fromX) * i / steps, fromY + (toY - fromY) * i / steps);
        }
        sleep(hold);
        touch(MotionEvent.ACTION_UP, down, toX, toY);
    }

    private float width() {
        return activity.getWindow().getDecorView().getWidth();
    }

    private float height() {
        return activity.getWindow().getDecorView().getHeight();
    }

    private void fling(boolean further) {
        final float w = width(), h = height();
        drag(w * .97f, h * (further ? .78f : .30f), w * .97f, h * (further ? .30f : .78f), 9, 0);
    }

    private View list() {
        final View[] found = new View[1];
        main(() -> {
            final Object fragment = top();
            try {
                found[0] = (View) field(fragment.getClass(), "listView").get(fragment);
            } catch (NoSuchFieldException e) {
                found[0] = null;
            }
        });
        return found[0];
    }

    /** In a hurry, as on a video from a phone: a page is scrolled while it still comes, stands for a while, is left and opened again. */
    private void fast(String page, int base) {
        for (int round = 0; round < 9; round++) {
            if (depth() <= base) {
                open(HOME + "MainPreferencesActivity");
                sleep(1500);
            }
            if (!tile(page)) {
                return;
            }
            sleep(700);
            for (int i = 0; i < 3; i++) {
                fling(true);
                sleep(260);
            }
            sleep(4200);
            fling(false);
            fling(false);
            sleep(200);
            back(base + 1);
            sleep(500);
            state("fast " + round);
        }
    }

    /** From the top to the bottom and back with pauses, and then every row is pressed. */
    private void walk(String label) {
        log("walk " + label + " on " + name());
        shot(label + "-top");
        state(label);
        for (int i = 0; i < 5; i++) {
            fling(true);
            sleep(1100);
        }
        shot(label + "-bottom");
        sleep(7500);
        state(label + " bottom");
        for (int i = 0; i < 5; i++) {
            fling(false);
            sleep(500);
        }
        if (args.getString("press", "1").equals("0")) {
            return;
        }
        final int depth = depth();
        final String own = name();
        for (int screen = 0; screen < 7; screen++) {
            final View list = list();
            if (!(list instanceof ViewGroup)) {
                log("no list on " + name());
                return;
            }
            final ArrayList<int[]> places = new ArrayList<>();
            final ArrayList<String> names = new ArrayList<>();
            main(() -> {
                final ViewGroup group = (ViewGroup) list;
                final int[] at = new int[2];
                for (int i = 0; i < group.getChildCount(); i++) {
                    final View child = group.getChildAt(i);
                    child.getLocationOnScreen(at);
                    final int middle = at[1] + child.getHeight() / 2;
                    if (middle < height() * .14f || middle > height() * .93f) {
                        continue;
                    }
                    View inner = child;
                    while (inner instanceof ViewGroup && ((ViewGroup) inner).getChildCount() == 1) {
                        inner = ((ViewGroup) inner).getChildAt(0);
                    }
                    for (float x : inner == child ? new float[] { .5f } : new float[] { .2f, .5f, .8f }) {
                        places.add(new int[] { (int) (at[0] + child.getWidth() * x), middle });
                        names.add(inner.getClass().getSimpleName() + " " + inner.getContentDescription());
                    }
                }
            });
            for (int i = 0; i < places.size(); i++) {
                log("press " + names.get(i) + " at " + places.get(i)[0] + "," + places.get(i)[1]);
                tap(places.get(i)[0], places.get(i)[1]);
                sleep(650);
                if (depth() > depth) {
                    log("came to " + name());
                    sleep(1300);
                    fling(true);
                    sleep(700);
                    back(depth);
                    sleep(700);
                } else if (!activity.hasWindowFocus()) {
                    log("a window is open");
                    shot(label + "-window" + i);
                    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                    sleep(600);
                }
                if (!own.equals(name())) {
                    log("lost the page: " + name());
                    return;
                }
            }
            final float w = width(), h = height();
            drag(w * .97f, h * .80f, w * .97f, h * .32f, 30, 250);
            sleep(600);
        }
        shot(label + "-pressed");
        state(label + " pressed");
    }

    private Object tabPage() throws Exception {
        final Object tabs = top();
        return call(tabs, tabs.getClass(), "getCurrentVisibleFragment");
    }

    /** The News tab: NEWS without Premium, NEWS_PREMIUM with it. Which page comes, and how it looks with made up posts. */
    private void news() {
        final View[] tab = new View[1];
        main(() -> tab[0] = ((View[]) field(top().getClass(), "tabs").get(top()))[5]);
        tap(tab[0], .5f, .5f);
        sleep(3000);
        main(() -> log("NEWS TAB shows " + tabPage().getClass().getName()));
        shot("tab");
        main(() -> {
            final Object page = tabPage();
            final Class<?> c = page.getClass();
            if (!c.getSimpleName().equals("NewsActivity")) {
                return;
            }
            final Object[] feeds = (Object[]) field(c, "feeds").get(page);
            final Class<?> messages = cls("org.telegram.messenger.MessagesController");
            final Object controller = call(null, messages, "getInstance", 0);
            for (int i = 0; i < 2; i++) {
                for (int n = 0; n < 12; n++) {
                    final Object chat = cls("org.telegram.tgnet.TLRPC$TL_channel").getDeclaredConstructor().newInstance();
                    field(chat.getClass(), "id").setLong(chat, 5000 + n % 5);
                    field(chat.getClass(), "title").set(chat, "Channel " + n % 5);
                    field(chat.getClass(), "broadcast").setBoolean(chat, true);
                    field(chat.getClass(), "photo").set(chat, cls("org.telegram.tgnet.TLRPC$TL_chatPhotoEmpty").getDeclaredConstructor().newInstance());
                    call(controller, messages, "putChat", chat, false);
                    final Object peer = cls("org.telegram.tgnet.TLRPC$TL_peerChannel").getDeclaredConstructor().newInstance();
                    field(peer.getClass(), "channel_id").setLong(peer, 5000 + n % 5);
                    final Object message = cls("org.telegram.tgnet.TLRPC$TL_message").getDeclaredConstructor().newInstance();
                    field(message.getClass(), "id").setInt(message, 900 - n);
                    field(message.getClass(), "date").setInt(message, (int) (System.currentTimeMillis() / 1000) - n * 1800);
                    field(message.getClass(), "peer_id").set(message, peer);
                    field(message.getClass(), "from_id").set(message, peer);
                    field(message.getClass(), "post").setBoolean(message, true);
                    field(message.getClass(), "views").setInt(message, 1200 + n);
                    field(message.getClass(), "message").set(message, "Made up post " + n + ". It is long enough to take a few lines of the card, so that the page looks as it does with real channels.");
                    field(message.getClass(), "media").set(message, cls("org.telegram.tgnet.TLRPC$TL_messageMediaEmpty").getDeclaredConstructor().newInstance());
                    call(page, c, "addMessage", feeds[i], message);
                }
                for (String name : new String[] { "loaded", "cacheLoaded", "endReached" }) {
                    field(feeds[i].getClass(), name).setBoolean(feeds[i], true);
                }
                field(feeds[i].getClass(), "loading").setBoolean(feeds[i], false);
                call(page, c, "update", feeds[i]);
            }
        });
        sleep(2500);
        shot("posts");
        for (int i = 0; i < 4; i++) {
            fling(i < 2);
            sleep(1200);
        }
        final float w = width(), h = height();
        drag(w * .9f, h * .5f, w * .1f, h * .5f, 12, 0);
        sleep(2500);
        shot("second");
        main(() -> log("NEWS TAB now " + tabPage().getClass().getName()));
        main(() -> call(top(), top().getClass(), "openNewsSettings"));
        sleep(2500);
        log("the settings of the tab: " + name());
        shot("settings");
        sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        sleep(1500);
        state("news");
    }

    private static void need(boolean value, String otherwise) {
        if (!value) {
            throw new IllegalStateException(otherwise);
        }
    }

    private String theme() {
        final String[] key = new String[1];
        main(() -> {
            final Class<?> c = cls("org.telegram.ui.ActionBar.Theme");
            final Object theme = call(null, c, "getActiveTheme");
            key[0] = (String) call(theme, theme.getClass(), "getKey");
        });
        return key[0];
    }

    private String string(String name) {
        final String[] text = new String[1];
        main(() -> text[0] = (String) call(null, cls("org.telegram.messenger.LocaleController"), "getString",
            field(cls("org.telegram.messenger.R$string"), name).getInt(null)));
        return text[0];
    }

    private boolean press(String text) {
        for (int i = 0; i < 20; i++) {
            final android.view.accessibility.AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            final List<android.view.accessibility.AccessibilityNodeInfo> found = root == null ? new ArrayList<>() : root.findAccessibilityNodeInfosByText(text);
            if (!found.isEmpty()) {
                final android.graphics.Rect at = new android.graphics.Rect();
                found.get(0).getBoundsInScreen(at);
                tap(at.centerX(), at.centerY());
                return true;
            }
            sleep(200);
        }
        return false;
    }

    /** The switch in the menu of the Settings tab: only between the black theme and the white one. */
    private void dayNight() {
        for (int i = 0; i < 4; i++) {
            final String before = theme();
            final View[] tab = new View[1];
            main(() -> tab[0] = ((View[]) field(top().getClass(), "tabs").get(top()))[SETTINGS_TAB]);
            final int[] at = new int[2];
            main(() -> tab[0].getLocationOnScreen(at));
            final float x = at[0] + tab[0].getWidth() / 2f, y = at[1] + tab[0].getHeight() / 2f;
            drag(x, y, x, y, 2, 900);
            sleep(900);
            shot("menu" + i);
            need(press(string(before.contains("Noir") ? "SwitchThemeToDay" : "SwitchThemeToNight")), "no switch in the menu");
            sleep(2500);
            shot("switched" + i);
            log("DAY AND NIGHT " + before + " -> " + theme());
            need(theme().equals(before.contains("Noir") ? "AsteraGram Cloud.attheme" : "AsteraGram Noir.attheme"), "switched to " + theme());
        }
    }

    // the archive of the deleted messages

    private static final String ARCHIVE = "com.asteragram.messenger.DeletedMessagesArchive";

    private int count(boolean hidden) {
        final int[] count = new int[1];
        main(() -> count[0] = hidden ? ((java.util.Collection<?>) field(top().getClass(), "hidden").get(top())).size()
            : ((List<?>) call(null, cls(ARCHIVE), "copyEntries", 0)).size());
        return count[0];
    }

    private float[] message() {
        final float[] place = new float[2];
        final ViewGroup list = (ViewGroup) list();
        main(() -> {
            final int[] at = new int[2];
            for (int i = 0; i < list.getChildCount() && place[1] == 0; i++) {
                final View child = list.getChildAt(i);
                child.getLocationOnScreen(at);
                if (child.getClass().getSimpleName().equals("DeletedEntryCell") && at[1] > height() * .2f && at[1] < height() * .8f) {
                    place[0] = at[0];
                    place[1] = at[1] + child.getHeight() / 2f;
                }
            }
        });
        need(place[1] > 0, "no message on the page");
        return place;
    }

    /** A message goes to the right: back from half the way, away from further, back again by the button, and for good after it. */
    private void swipe(int base) {
        final String page = HOME + "chats.DeletedMessagesActivity";
        main(() -> {
            for (int i = 0; i < 9; i++) {
                call(null, cls(ARCHIVE), "storeRaw", 0, 42420L + i % 3, 700 + i, 42420L + i % 3, "Made up message " + i + ", which somebody has deleted.", i % 4 == 3 ? 1 : 0, System.currentTimeMillis() - i * 3600_000L);
            }
        });
        final int all = count(false);
        need(all >= 9, "only " + all + " messages");
        open(page);
        sleep(2500);
        fling(true);
        sleep(1500);
        final float w = width();
        float y = message()[1];
        shot("messages");
        drag(w * .3f, y, w * .5f, y, 20, 300);
        sleep(900);
        need(count(true) == 0, "a short swipe has erased it");
        final long down = SystemClock.uptimeMillis();
        touch(MotionEvent.ACTION_DOWN, down, w * .2f, y);
        for (int i = 1; i <= 24; i++) {
            sleep(12);
            touch(MotionEvent.ACTION_MOVE, down, w * (.2f + .025f * i), y);
            if (i == 9) {
                shot("half");
            }
        }
        sleep(400);
        shot("armed");
        touch(MotionEvent.ACTION_UP, down, w * .8f, y);
        sleep(900);
        shot("gone");
        need(count(true) == 1 && count(false) == all && name().equals("DeletedMessagesActivity"), "hidden " + count(true) + ", in the archive " + count(false) + " on " + name());
        need(press(string("AsteraDeletedUndo")), "no button");
        sleep(1200);
        shot("back");
        need(count(true) == 0 && count(false) == all, "it has not come back");
        sleep(7000);
        need(count(false) == all, "it was erased after it had come back");
        drag(w * .2f, y, w * .8f, y, 20, 100);
        sleep(9000);
        shot("erased");
        need(count(true) == 0 && count(false) == all - 1, "hidden " + count(true) + ", in the archive " + count(false) + " of " + all);
        log("SWIPE erased one");
        drag(w * .2f, y, w * .8f, y, 20, 100);
        sleep(700);
        back(base);
        sleep(1500);
        need(count(false) == all - 2, "the page was closed, in the archive " + count(false) + " of " + all);
        open(page);
        sleep(2500);
        drag(w * .05f, y, w * .85f, y, 14, 0);
        sleep(2000);
        log("SWIPE from the edge: " + name() + ", in the archive " + count(false));
        need(count(false) == all - 2, "the way back has erased a message");
        final int depth = depth();
        need(depth == base, "the way back has not closed the page");
    }

    /** The switch of the themes: taps and a drag of the bubble, with the spreading colors. */
    private void home() {
        final View[] segment = new View[1];
        main(() -> {
            final Object fragment = top();
            final Object tiles = field(fragment.getClass(), "tiles").get(fragment);
            segment[0] = (View) field(tiles.getClass(), "themes").get(tiles);
        });
        for (int round = 0; round < 3; round++) {
            for (float x : new float[] { .5f, .84f, .16f, .84f, .5f, .16f }) {
                log("theme tap " + x);
                tap(segment[0], x, .5f);
                sleep(1500);
            }
            final int[] at = new int[2];
            main(() -> segment[0].getLocationOnScreen(at));
            final float y = at[1] + segment[0].getHeight() / 2f, w = segment[0].getWidth();
            log("theme drag");
            drag(at[0] + w * .16f, y, at[0] + w * .84f, y, 60, 300);
            sleep(1600);
            drag(at[0] + w * .84f, y, at[0] + w * .16f, y, 60, 300);
            sleep(1600);
            shot("segment" + round);
            state("segment" + round);
        }
        for (int i = 0; i < 12; i++) {
            fling(i % 6 < 3);
            sleep(900);
        }
        sleep(6000);
        state("home later");
    }

    // what is seen

    /** Whether the drawings of the chats are made already. */
    private void bubbles() {
        main(() -> {
            final Class<?> theme = cls("org.telegram.ui.ActionBar.Theme");
            log("bubbles: " + field(theme, "chat_msgInDrawable").get(null) + ", " + call(null, theme, "getThemeDrawable", "drawableMsgIn") + ", media " + call(null, theme, "getThemeDrawable", "drawableMsgInMedia"));
        });
    }

    private void state(String label) {
        final Debug.MemoryInfo info = new Debug.MemoryInfo();
        Debug.getMemoryInfo(info);
        final Runtime runtime = Runtime.getRuntime();
        final String[] files = new File("/proc/self/fd").list(), threads = new File("/proc/self/task").list();
        log("state " + label + ": java " + (runtime.totalMemory() - runtime.freeMemory()) / 1048576 + " of " + runtime.maxMemory() / 1048576
            + " MB, native " + Debug.getNativeHeapAllocatedSize() / 1048576 + " MB, graphics " + info.getMemoryStat("summary.graphics")
            + " KB, total " + info.getTotalPss() / 1024 + " MB, files " + (files == null ? -1 : files.length) + ", threads " + (threads == null ? -1 : threads.length));
    }

    private void shot(String label) {
        try {
            final Bitmap full = getUiAutomation().takeScreenshot();
            if (full == null) {
                return;
            }
            final Bitmap small = Bitmap.createScaledBitmap(full.copy(Bitmap.Config.ARGB_8888, false), full.getWidth() / 3, full.getHeight() / 3, true);
            final File folder = new File(getTargetContext().getExternalFilesDir(null), "shots");
            folder.mkdirs();
            try (FileOutputStream out = new FileOutputStream(new File(folder, args.getString("page", "HOME") + "_" + args.getString("theme", "NOIR") + "_" + (10 + shots++) + "_" + label.replaceAll("[^A-Za-z0-9-]", "") + ".jpg"))) {
                small.compress(Bitmap.CompressFormat.JPEG, 70, out);
            }
        } catch (Throwable e) {
            log("no picture " + e);
        }
    }
}
