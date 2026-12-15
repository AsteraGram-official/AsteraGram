package com.asteragram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.browser.Browser;

public final class AsteraPreferences {
    private AsteraPreferences() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("asteragram_settings_v1", Context.MODE_PRIVATE);
    }

    private static SharedPreferences previousSettings() {
        // Read-only compatibility with the preference filename in already installed AsteraGram releases.
        return ApplicationLoader.applicationContext.getSharedPreferences("exteraconfig", Context.MODE_PRIVATE);
    }

    public static boolean useChatsTitle() {
        return prefs().getBoolean("use_chats_title", Integer.valueOf(3).equals(previousSettings().getAll().get("titleText")));
    }

    public static void toggleChatsTitle() {
        prefs().edit().putBoolean("use_chats_title", !useChatsTitle()).apply();
    }

    public static boolean centerTitle() {
        return prefs().getBoolean("center_chats_title", Boolean.TRUE.equals(previousSettings().getAll().get("centerTitle")));
    }

    public static void toggleCenterTitle() {
        prefs().edit().putBoolean("center_chats_title", !centerTitle()).apply();
    }

    public static boolean showGarland() {
        return prefs().getBoolean("show_chats_garland", true);
    }

    public static void toggleGarland() {
        prefs().edit().putBoolean("show_chats_garland", !showGarland()).apply();
    }

    public static String exportFolder() {
        final Object old = previousSettings().getAll().get("customSavePath");
        return sanitizeExportFolder(prefs().getString("export_folder", old instanceof String ? (String) old : "AsteraGram"));
    }

    public static void setExportFolder(String value) {
        prefs().edit().putString("export_folder", sanitizeExportFolder(value)).apply();
    }

    static String sanitizeExportFolder(String value) {
        if (value == null) return "AsteraGram";
        final String name = value.trim();
        if (name.isEmpty() || name.length() > 64 || name.equals(".") || name.equals("..")
                || name.equalsIgnoreCase("Telegram") || name.toLowerCase(java.util.Locale.ROOT).startsWith("extera")) return "AsteraGram";
        for (int i = 0; i < name.length(); i++) {
            final char c = name.charAt(i);
            if (c == '/' || c == (char) 92 || Character.isISOControl(c)) return "AsteraGram";
        }
        return name;
    }

    public static boolean confirmLinks() {
        return prefs().getBoolean("confirm_external_links", true);
    }

    public static void toggleConfirmLinks() {
        prefs().edit().putBoolean("confirm_external_links", !confirmLinks()).apply();
    }

    public static boolean showBadges() {
        return prefs().getBoolean("show_astera_badges", true);
    }

    public static void toggleBadges() {
        prefs().edit().putBoolean("show_astera_badges", !showBadges()).apply();
        AsteraBadges.notifyProfilesChanged();
    }

    public static boolean mustConfirmExternalLink(String url) {
        if (url == null || !confirmLinks()) return false;
        final Uri target = Uri.parse(url);
        final String scheme = target.getScheme();
        return ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                && target.getHost() != null && !Browser.isInternalUrl(url, null);
    }
}
