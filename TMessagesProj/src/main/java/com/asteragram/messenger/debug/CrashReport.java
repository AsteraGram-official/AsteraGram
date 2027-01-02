/*

 AsteraGram: why the app was closed. It stays on the phone until the user shares it.

*/

package com.asteragram.messenger.debug;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The last time the app closed by itself: an exception is written down as it happens; a fall of native code, a freeze or a
 * lack of memory is told by Android at the next start. Only the version, the phone, the page and the places in the code:
 * the texts of the exceptions go without long numbers, links and words that are not in English, as those may be the user's.
 */
public final class CrashReport {

    private static final int MAX_LENGTH = 48_000;
    private static final String SEEN = "seen", TIME = "time", EXIT = "exit";

    private static boolean installed;
    private static volatile String page = "";

    private CrashReport() {
    }

    private static Context context() {
        return ApplicationLoader.applicationContext;
    }

    private static SharedPreferences preferences() {
        return context().getSharedPreferences("astera_crash", Context.MODE_PRIVATE);
    }

    private static File file() {
        // the folder that the provider of files may share
        return new File(new File(context().getFilesDir(), "logs"), "AsteraGram-crash.txt");
    }

    /** Before all other handlers of the app: they go on after the report is written. */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            try {
                final StringBuilder text = head(System.currentTimeMillis(), page);
                text.append("Thread: ").append(thread.getName()).append('\n');
                final Runtime runtime = Runtime.getRuntime();
                text.append("Memory: ").append((runtime.totalMemory() - runtime.freeMemory()) >> 20).append(" of ").append(runtime.maxMemory() >> 20).append(" MB\n\n");
                append(text, e, 0);
                write(text, System.currentTimeMillis());
            } catch (Throwable ignore) {
                // the app is falling already
            }
            if (next != null) {
                next.uncaughtException(thread, e);
            }
        });
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Utilities.globalQueue.postRunnable(CrashReport::readExit, 1500);
        }
    }

    /** A mistake the app has lived through. It is written down without a question to the user, and never over a fall not seen yet. */
    public static void caught(Throwable e) {
        FileLog.e(e);
        final String where = page;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                if (!preferences().getBoolean(SEEN, true)) {
                    return;
                }
                final StringBuilder text = head(System.currentTimeMillis(), where);
                text.append("The app went on\n\n");
                append(text, e, 0);
                android.util.Log.e("AsteraCrash", text.toString());
                write(text, System.currentTimeMillis());
                preferences().edit().putBoolean(SEEN, true).apply();
            } catch (Throwable ignore) {
            }
        });
    }

    /** The page that is open now: its name only. */
    public static void at(BaseFragment fragment) {
        final String name = fragment.getClass().getSimpleName();
        if (name.equals(page)) {
            return;
        }
        page = name;
        if (installed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android gives it back with the reason, whatever has closed the app
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    final byte[] bytes = name.getBytes(StandardCharsets.US_ASCII);
                    ((ActivityManager) context().getSystemService(Context.ACTIVITY_SERVICE)).setProcessStateSummary(bytes.length > 120 ? null : bytes);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        }
    }

    private static StringBuilder head(long time, String where) {
        return new StringBuilder()
            .append("AsteraGram ").append(BuildVars.BUILD_VERSION_STRING).append(" (").append(BuildVars.BUILD_VERSION).append(")\n")
            .append("Time: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(time))).append('\n')
            .append("Phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
            .append("Android: ").append(Build.VERSION.RELEASE).append(" (").append(Build.VERSION.SDK_INT).append("), ").append(Build.SUPPORTED_ABIS[0]).append('\n')
            .append("Page: ").append(where == null || where.isEmpty() ? "-" : where).append('\n');
    }

    private static final Pattern LINK = Pattern.compile("[a-z]+://\\S+|@\\w+"), NUMBER = Pattern.compile("\\d{6,}"), WORDS = Pattern.compile("[^\\x20-\\x7E]+");

    /** The text of an exception without what may be of the user. */
    static String clean(String message) {
        if (message == null) {
            return "";
        }
        final String line = message.length() > 400 ? message.substring(0, 400) + "…" : message;
        return WORDS.matcher(NUMBER.matcher(LINK.matcher(line).replaceAll("<link>")).replaceAll("<number>")).replaceAll(" ");
    }

    private static void append(StringBuilder text, Throwable e, int depth) {
        text.append(depth == 0 ? "" : "Caused by: ").append(e.getClass().getName()).append(": ").append(clean(e.getMessage())).append('\n');
        final StackTraceElement[] trace = e.getStackTrace();
        for (int i = 0; i < trace.length; i++) {
            // a loop that never ends: its beginning and its end are enough
            if (i == 90 && trace.length > 130) {
                text.append("    … ").append(trace.length - 130).append(" more\n");
                i = trace.length - 40;
            }
            text.append("    at ").append(trace[i]).append('\n');
        }
        if (e.getCause() != null && e.getCause() != e && depth < 5) {
            append(text, e.getCause(), depth + 1);
        }
    }

    private static synchronized void write(CharSequence text, long time) throws Exception {
        final File file = file();
        final File folder = file.getParentFile();
        if (folder != null && !folder.exists() && !folder.mkdirs()) {
            return;
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write((text.length() > MAX_LENGTH ? text.subSequence(0, MAX_LENGTH) : text).toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
        // at once: the process has no time left
        preferences().edit().putLong(TIME, time).putBoolean(SEEN, false).commit();
    }

    /** What Android knows about the last time. */
    @RequiresApi(Build.VERSION_CODES.R)
    private static void readExit() {
        try {
            final List<ApplicationExitInfo> exits = ((ActivityManager) context().getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(context().getPackageName(), 0, 12);
            final long known = preferences().getLong(EXIT, 0);
            ApplicationExitInfo found = null;
            long newest = known;
            for (ApplicationExitInfo exit : exits) {
                newest = Math.max(newest, exit.getTimestamp());
                if (found == null && exit.getTimestamp() > known && context().getPackageName().equals(exit.getProcessName()) && reason(exit) != null) {
                    found = exit;
                }
            }
            preferences().edit().putLong(EXIT, newest).apply();
            // an exception was written down by the app itself, with more
            if (found == null || Math.abs(found.getTimestamp() - preferences().getLong(TIME, 0)) < 15_000) {
                return;
            }
            final byte[] summary = found.getProcessStateSummary();
            final StringBuilder text = head(found.getTimestamp(), summary == null ? null : new String(summary, StandardCharsets.US_ASCII));
            text.append("Reason: ").append(reason(found)).append(", status ").append(found.getStatus()).append('\n');
            text.append("Android says: ").append(clean(found.getDescription())).append('\n');
            text.append("Memory: ").append(found.getRss() >> 10).append(" MB\n\n");
            try (InputStream trace = found.getTraceInputStream()) {
                if (trace != null) {
                    text.append(found.getReason() == ApplicationExitInfo.REASON_ANR ? mainThread(trace) : nativeFrames(trace));
                }
            }
            write(text, found.getTimestamp());
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Null for what is no fault: closed by the user, updated, stopped in the background. */
    @RequiresApi(Build.VERSION_CODES.R)
    private static String reason(ApplicationExitInfo exit) {
        final boolean seen = exit.getImportance() <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE;
        switch (exit.getReason()) {
            case ApplicationExitInfo.REASON_CRASH:
                return "exception";
            case ApplicationExitInfo.REASON_CRASH_NATIVE:
                return "native code";
            case ApplicationExitInfo.REASON_ANR:
                return "not responding";
            case ApplicationExitInfo.REASON_LOW_MEMORY:
                return seen ? "low memory" : null;
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                return seen ? "too many resources" : null;
            case ApplicationExitInfo.REASON_SIGNALED:
                return seen ? "signal" : null;
            default:
                return null;
        }
    }

    private static byte[] read(InputStream in, int limit) throws Exception {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final byte[] part = new byte[16384];
        int size;
        while (out.size() < limit && (size = in.read(part)) > 0) {
            out.write(part, 0, size);
        }
        return out.toByteArray();
    }

    /** From the text about all threads only the main one. */
    private static String mainThread(InputStream in) throws Exception {
        final String all = new String(read(in, 4_000_000), StandardCharsets.UTF_8);
        final int start = all.indexOf("\"main\"");
        if (start < 0) {
            return "";
        }
        final int end = all.indexOf("\n\n", start);
        return all.substring(start, end < 0 ? Math.min(all.length(), start + 12_000) : Math.min(end, start + 12_000));
    }

    // the record of a native fall is not a text and has pieces of the memory in it: only names of functions and libraries are taken
    private static final Pattern PLAIN = Pattern.compile("[\\w./~=+:<>$,()\\[\\]*&!-]+( [\\w./~=+:<>$,()\\[\\]*&!-]+){0,6}");
    private static final Pattern FRAME = Pattern.compile("\\.so\\b|\\.oat\\b|\\.odex\\b|\\.apk\\b|\\.art\\b|\\b_Z\\w|\\bSIG[A-Z]{3}|\\bSEGV_|\\w::\\w|\\b(com\\.asteragram|org\\.telegram|android|androidx|java\\.lang)\\.\\w");

    private static String nativeFrames(InputStream in) throws Exception {
        final byte[] all = read(in, 600_000);
        final StringBuilder out = new StringBuilder(), run = new StringBuilder();
        int lines = 0;
        for (int i = 0; i <= all.length && lines < 220; i++) {
            final int c = i < all.length ? all[i] : 0;
            if (c >= 0x20 && c < 0x7F) {
                run.append((char) c);
                continue;
            }
            if (run.length() >= 6 && run.length() < 400 && PLAIN.matcher(run).matches() && FRAME.matcher(run).find()) {
                out.append(clean(run.toString())).append('\n');
                lines++;
            }
            run.setLength(0);
        }
        return out.toString();
    }

    /** When the app has closed by itself the last time, 0: never. */
    public static long getTime() {
        final long time = preferences().getLong(TIME, 0);
        return time != 0 && file().exists() ? time : 0;
    }

    public static void share(Activity activity) {
        preferences().edit().putBoolean(SEEN, true).apply();
        if (activity != null && file().exists()) {
            DebugFilesKt.shareDebugFile(activity, file(), "text/plain", getString(R.string.AsteraCrashShare));
        }
    }

    /** After a fall the app asks once whether to share the report. */
    public static void offer(Activity activity) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                if (activity.isFinishing() || activity.isDestroyed() || getTime() == 0 || preferences().getBoolean(SEEN, true)) {
                    return;
                }
                preferences().edit().putBoolean(SEEN, true).apply();
                new AlertDialog.Builder(activity)
                    .setTitle(getString(R.string.AsteraCrashTitle))
                    .setMessage(getString(R.string.AsteraCrashText))
                    .setPositiveButton(getString(R.string.AsteraCrashShare), (dialog, which) -> share(activity))
                    .setNegativeButton(getString(R.string.AsteraCrashLater), null)
                    .show();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }, 2600);
    }

    /** Whether this is the process with the screens of the app. */
    public static boolean isMainProcess() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || context().getPackageName().equals(Process.myProcessName());
    }
}
