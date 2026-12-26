package com.asteragram.messenger.updater;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.TranslateController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Locale;

final class AsteraReleaseNotes {
    private static final int CHUNK_SIZE = 3000;
    private static final String SOURCE_LANGUAGE = "ru";

    private AsteraReleaseNotes() {}

    interface Callback {
        void onNotes(String notes);
    }

    static String language() {
        LocaleController controller = LocaleController.getInstance();
        LocaleController.LocaleInfo info = controller.getCurrentLocaleInfo();
        Locale locale = controller.getCurrentLocale();
        String shortName = info == null || info.hasBaseLang() ? null : info.shortName;
        return resolveLanguage(shortName, info == null ? null : info.baseLangCode,
                info == null ? null : info.pluralLangCode, locale == null ? null : locale.toLanguageTag());
    }

    static String resolveLanguage(String shortName, String base, String plural, String locale) {
        for (String code : new String[]{shortName, base, plural, locale}) {
            String normalized = normalize(code);
            if (normalized != null) return normalized;
        }
        return "en";
    }

    private static String normalize(String code) {
        if (code == null) return null;
        String value = code.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        if ("zh-hans".equals(value) || "zh-sg".equals(value)) return "zh-CN";
        if ("zh-hant".equals(value) || "zh-hk".equals(value) || "zh-mo".equals(value)) return "zh-TW";
        if ("zh-cn".equals(value)) return "zh-CN";
        if ("zh-tw".equals(value)) return "zh-TW";
        if ("pt-br".equals(value)) return "pt-BR";
        if ("nb".equals(value) || "nn".equals(value)) return "no";
        if ("fil".equals(value)) return "tl";
        if ("iw".equals(value)) return "he";
        if ("in".equals(value)) return "id";
        if ("ji".equals(value)) return "yi";
        if (value.matches("[a-z]{2,3}-(?:[a-z]{2}|[0-9]{3})")) return value.substring(0, value.indexOf('-'));
        if ("und".equals(value) || !value.matches("[a-z]{2,3}")) return null;
        return value;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("astera_release_notes", Context.MODE_PRIVATE);
    }

    private static String cachedTranslation(Context context, AsteraReleaseNotifier.Release release, String language) {
        SharedPreferences prefs = preferences(context);
        if (release.tag.equals(prefs.getString("tag", "")) && language.equals(prefs.getString("language", "")) &&
                release.notes.equals(prefs.getString("source", ""))) {
            String translated = prefs.getString("translation", "");
            if (!translated.isEmpty()) return translated;
        }
        return null;
    }

    static String cached(Context context, AsteraReleaseNotifier.Release release, String language) {
        String translated = cachedTranslation(context, release, language);
        return translated == null ? release.notes : translated;
    }

    static boolean needsTranslation(Context context, AsteraReleaseNotifier.Release release, String language) {
        return !SOURCE_LANGUAGE.equals(language) && !release.notes.isEmpty() && cachedTranslation(context, release, language) == null;
    }

    static void translate(Context context, int account, AsteraReleaseNotifier.Release release, String language, Callback callback) {
        if (!needsTranslation(context, release, language)) return;
        SharedPreferences prefs = preferences(context.getApplicationContext());
        ArrayList<String> chunks = chunks(release.notes);
        TLRPC.TL_messages_translateText request = new TLRPC.TL_messages_translateText();
        request.flags |= 2;
        request.to_lang = TranslateController.normalizeLanguage(language);
        for (String chunk : chunks) {
            TLRPC.TL_textWithEntities text = new TLRPC.TL_textWithEntities();
            text.text = chunk;
            text.entities = new ArrayList<>();
            request.text.add(text);
        }
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            if (!(response instanceof TLRPC.TL_messages_translateResult)) return;
            ArrayList<TLRPC.TL_textWithEntities> result = ((TLRPC.TL_messages_translateResult) response).result;
            if (result == null || result.size() != chunks.size()) return;
            StringBuilder translated = new StringBuilder();
            for (TLRPC.TL_textWithEntities text : result) {
                if (text == null || text.text == null || text.text.trim().isEmpty()) return;
                if (translated.length() > 0) translated.append('\n');
                translated.append(text.text.trim());
            }
            String notes = translated.toString();
            AndroidUtilities.runOnUIThread(() -> {
                prefs.edit().putString("tag", release.tag).putString("language", language).putString("source", release.notes)
                        .putString("translation", notes).apply();
                callback.onNotes(notes);
            });
        });
    }

    static ArrayList<String> chunks(String notes) {
        ArrayList<String> result = new ArrayList<>();
        int start = 0;
        while (start < notes.length()) {
            int end = Math.min(start + CHUNK_SIZE, notes.length());
            if (end < notes.length()) {
                int line = notes.lastIndexOf('\n', end);
                if (line > start) end = line;
                if (Character.isHighSurrogate(notes.charAt(end - 1))) end--;
            }
            String chunk = notes.substring(start, end).trim();
            if (!chunk.isEmpty()) result.add(chunk);
            start = end;
            if (start < notes.length() && notes.charAt(start) == '\n') start++;
        }
        return result;
    }
}
