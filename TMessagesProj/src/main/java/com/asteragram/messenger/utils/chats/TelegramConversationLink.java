package com.asteragram.messenger.utils.chats;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Recognizes conservative, in-app conversation routes, not all Telegram links. */
public final class TelegramConversationLink {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]{3,31}");
    private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,18}");
    private static final Pattern INVITE = Pattern.compile("[A-Za-z0-9_-]{4,128}");
    private static final Pattern RESERVED = Pattern.compile(
            "addemoji|addlist|addstickers|addtheme|apps|auction|auth|bg|blog|boost|call|confirmphone|contact"
            + "|faq|folder|giftcode|invoice|iv|joinchat|login|msg|nft|passport|premium_offer|privacy"
            + "|oauth|proxy|redirect|resolve|secureid|setlanguage|settings|share|socks|stars|stargift_auction|stargift_preview"
            + "|telegrampassport|tos|web", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRIVATE_POST = Pattern.compile("/c/[1-9][0-9]{0,18}(?:/[1-9][0-9]{0,18}){1,2}/?");
    private static final Pattern PUBLIC_POST = Pattern.compile("/([A-Za-z][A-Za-z0-9_]{3,31})(?:/[1-9][0-9]{0,18}){0,2}/?");

    private TelegramConversationLink() {}

    public static boolean isConversation(String url) {
        if (url == null || url.length() > 2048) return false;
        try {
            final URI uri = new URI(url);
            if (uri.getRawFragment() != null || uri.getRawUserInfo() != null || uri.getPort() != -1) return false;
            final String scheme = uri.getScheme();
            if ("tg".equals(scheme)) {
                final String route = uri.isOpaque() ? uri.getRawSchemeSpecificPart() : uri.getRawAuthority() + "?" + uri.getRawQuery();
                if (!uri.isOpaque() && (!"".equals(uri.getRawPath()) || uri.getRawQuery() == null)) return false;
                final int split = route.indexOf('?');
                if (split <= 0) return false;
                final Map<String, String> params = parseQuery(route.substring(split + 1));
                if (params == null) return false;
                switch (route.substring(0, split)) {
                    case "join":
                        return params.size() == 1 && matches(INVITE, params.get("invite"));
                    case "resolve":
                        final String username = params.remove("domain");
                        final String post = params.remove("post");
                        return isUsername(username) && (post == null || matches(ID, post)) && navigationOnly(params);
                    case "privatepost":
                        return matches(ID, params.remove("channel")) && matches(ID, params.remove("post")) && navigationOnly(params);
                    default:
                        return false;
                }
            }
            if (!"https".equals(scheme) && !"http".equals(scheme)) return false;
            final String host = uri.getHost();
            if (host == null || !host.equalsIgnoreCase(uri.getRawAuthority())) return false;
            switch (host.toLowerCase(Locale.ROOT)) {
                case "t.me":
                case "telegram.me":
                case "telegram.dog":
                    break;
                default:
                    return false;
            }
            final String path = uri.getRawPath();
            if (path == null || path.length() <= 1) return false;
            final Map<String, String> params = parseQuery(uri.getRawQuery());
            if (params == null) return false;
            if (path.startsWith("/+") || path.startsWith("/joinchat/")) {
                String invite = path.substring(path.startsWith("/+") ? 2 : 10);
                if (invite.endsWith("/")) invite = invite.substring(0, invite.length() - 1);
                // A numeric + path is a phone-number link, not a group invite.
                return params.isEmpty() && matches(INVITE, invite) && (!path.startsWith("/+") || !invite.matches("[0-9]+"));
            }
            final var post = PUBLIC_POST.matcher(path);
            return (PRIVATE_POST.matcher(path).matches() || post.matches() && isUsername(post.group(1))) && navigationOnly(params);
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private static boolean isUsername(String name) {
        return matches(USERNAME, name) && !RESERVED.matcher(name).matches();
    }

    private static boolean matches(Pattern pattern, String value) {
        return value != null && pattern.matcher(value).matches();
    }

    private static Map<String, String> parseQuery(String query) {
        final Map<String, String> params = new HashMap<>();
        if (query == null || query.isEmpty()) return params;
        for (String token : query.split("&", -1)) {
            final int eq = token.indexOf('=');
            final String key = eq < 0 ? token : token.substring(0, eq);
            final String value = eq < 0 ? "" : token.substring(eq + 1);
            if (key.isEmpty() || params.put(key, value) != null) return null;
        }
        return params;
    }

    private static boolean navigationOnly(Map<String, String> params) {
        for (Map.Entry<String, String> entry : params.entrySet()) {
            final String value = entry.getValue();
            switch (entry.getKey()) {
                case "thread":
                case "topic":
                case "comment":
                    if (!matches(ID, value)) return false;
                    break;
                case "single":
                case "profile":
                    if (!value.isEmpty() && !"1".equals(value) && !"true".equals(value)) return false;
                    break;
                default:
                    return false;
            }
        }
        return true;
    }
}
