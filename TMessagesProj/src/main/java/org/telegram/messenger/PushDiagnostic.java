package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.FirebaseApp;

public final class PushDiagnostic {
    private static final long SESSION_MS = 15 * 60 * 1000;
    private static final String[] STAGES = {"config", "cached_registration", "token", "registration", "fcm", "processing", "posting"};

    private PushDiagnostic() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("push_diagnostic", Context.MODE_PRIVATE);
    }

    public static boolean active() {
        long now = System.currentTimeMillis();
        long started = prefs().getLong("started", 0);
        return started > 0 && now >= started && now - started < SESSION_MS;
    }

    public static synchronized void start() {
        prefs().edit().clear().putLong("started", System.currentTimeMillis()).apply();
        Context context = ApplicationLoader.applicationContext;
        String config = "missing";
        try {
            FirebaseApp app = FirebaseApp.initializeApp(context);
            if (app != null) {
                config = "asteragram-fcf45".equals(app.getOptions().getProjectId())
                        && "com.asteragram.messenger".equals(context.getPackageName()) ? "matches" : "mismatch";
            }
        } catch (RuntimeException ignored) {
            config = "initialization_failed";
        }
        note("config", config + ", play_services=" + ApplicationLoader.getPushProvider().hasServices());
        boolean anyAccount = false;
        boolean anyRegistered = false;
        boolean allRegistered = true;
        for (int slot = 0; slot < UserConfig.MAX_ACCOUNT_COUNT; slot++) {
            UserConfig user = UserConfig.getInstance(slot);
            if (user.isClientActivated()) {
                anyAccount = true;
                anyRegistered |= user.registeredForPush;
                allRegistered &= user.registeredForPush;
            }
        }
        note("cached_registration", !anyAccount ? "no_active_account" : allRegistered ? "all_acknowledged"
                : anyRegistered ? "some_acknowledged" : "not_acknowledged");
        if (ApplicationLoader.getPushProvider().hasServices()) {
            ApplicationLoader.getPushProvider().onRequestPushToken();
        }
    }

    public static synchronized void clear() {
        prefs().edit().clear().apply();
    }

    public static synchronized void note(String stage, String fixedStatus) {
        if (ApplicationLoader.applicationContext != null && active()) {
            long now = System.currentTimeMillis();
            boolean background = ApplicationLoader.mainInterfacePaused;
            // Keep foreground entries separate so reopening cannot overwrite background evidence.
            prefs().edit().putString(stage + (background ? "_bg" : "_fg"),
                    fixedStatus + " @ " + now).apply();
        }
    }

    public static synchronized String summary() {
        SharedPreferences p = prefs();
        StringBuilder out = new StringBuilder("AsteraGram push diagnostic (timestamps: Unix milliseconds)");
        out.append("\nApp notifications allowed: ").append(NotificationManagerCompat.from(ApplicationLoader.applicationContext).areNotificationsEnabled());
        out.append("\nSession started: ").append(p.getLong("started", 0));
        for (String stage : STAGES) {
            for (String suffix : new String[] {"_bg", "_fg"}) {
                out.append('\n').append(stage).append(suffix).append(": ").append(p.getString(stage + suffix, "not observed"));
            }
        }
        return out.toString();
    }
}
