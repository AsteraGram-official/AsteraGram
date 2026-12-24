package com.asteragram.messenger.utils.chats;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Recognizes in-app Telegram destinations, not browser pages or embedded web apps. */
public final class TelegramConversationLink {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,31}");
    private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,18}");
    private static final Pattern INVITE = Pattern.compile("[A-Za-z0-9_-]{4,128}");
    private static final Pattern MINI_APP_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]{2,31}");
    private static final Pattern MINI_APP_WEB = Pattern.compile("/([A-Za-z][A-Za-z0-9_]{0,31})(?:/([A-Za-z][A-Za-z0-9_]{2,31}))?/?");
    private static final Pattern MINI_APP_START = Pattern.compile("[A-Za-z0-9_-]{0,512}");
    private static final Pattern PHONE = Pattern.compile("[1-9][0-9]{5,14}");
    private static final Pattern SLUG = Pattern.compile("[A-Za-z0-9_-]{1,128}");
    private static final Pattern NATIVE_WEB = Pattern.compile("/(?:addlist|folder|addstickers|addemoji|addtheme|setlanguage|contact|boost|m|call|bg|nft|invoice|auction|stargift_auction|stargift_preview)/([A-Za-z0-9_-]{1,128})/?");
    private static final Pattern PROFILE_ITEM = Pattern.compile("/([A-Za-z][A-Za-z0-9_]{0,31})/(s|a|c)/([1-9][0-9]{0,18}|live)/?");
    private static final Pattern NATIVE_SETTINGS = Pattern.compile("settings(?:/(?:themes?|devices|folders|language|privacy|phone_privacy|auto_delete|change_number|premium_sms|login_email))?/?");
    private static final Pattern RESERVED = Pattern.compile(
            "addemoji|addlist|addstickers|addtheme|apps|auction|auth|bg|blog|boost|call|confirmphone|contact"
            + "|faq|folder|giftcode|invoice|iv|joinchat|login|msg|nft|passport|premium_offer|privacy"
            + "|oauth|proxy|redirect|resolve|secureid|setlanguage|settings|share|socks|stars|stargift_auction|stargift_preview"
            + "|telegrampassport|tos|web|search|scanqr|calllog|addcontact|openmessage|privatepost|update|www|ton|stars_topup|send_gift|s|c", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRIVATE_POST = Pattern.compile("/c/[1-9][0-9]{0,18}(?:/[1-9][0-9]{0,18}){1,2}/?");
    private static final Pattern PUBLIC_POST = Pattern.compile("/([A-Za-z][A-Za-z0-9_]{0,31})(?:/[1-9][0-9]{0,18}){0,2}/?");

    private TelegramConversationLink() {}

    public static boolean isConversation(String url) {
        if (url == null || url.length() > 2048) return false;
        try {
            final URI uri = new URI(url);
            if (uri.getRawFragment() != null || uri.getRawUserInfo() != null || uri.getPort() != -1) return false;
            final String scheme = uri.getScheme();
            if ("tg".equals(scheme)) {
                if (!uri.isOpaque() && (uri.getRawAuthority() == null || uri.getRawPath() == null)) return false;
                final String normalized = uri.isOpaque() ? uri.getRawSchemeSpecificPart() : uri.getRawAuthority() + uri.getRawPath()
                        + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
                final int split = normalized.indexOf('?');
                final String action = split < 0 ? normalized : normalized.substring(0, split);
                final Map<String, String> params = parseQuery(split < 0 ? null : normalized.substring(split + 1));
                if (params == null) return false;
                if (NATIVE_SETTINGS.matcher(action).matches()) return params.isEmpty();
                switch (action) {
                    case "calllog":
                    case "scanqr":
                        return params.isEmpty();
                    case "stars":
                    case "ton":
                        return params.isEmpty();
                    case "premium_offer":
                        return params.isEmpty() || params.size() == 1 && matches(SLUG, params.get("ref"));
                    case "send_gift":
                        return params.isEmpty() || params.size() == 1 && (matches(ID, params.get("to")) || isUsername(params.get("to")));
                    case "search":
                        return params.isEmpty() || params.size() == 1 && params.containsKey("query");
                    case "contact":
                        return matches(SLUG, params.remove("token")) && nativeContactParams(params);
                    case "nft":
                    case "invoice":
                    case "stargift_auction":
                    case "message":
                    case "addlist":
                        return params.size() == 1 && matches(SLUG, params.get("slug"));
                    case "addstickers":
                    case "addemoji":
                        return params.size() == 1 && matches(SLUG, params.get("set"));
                    case "setlanguage":
                        return params.size() == 1 && matches(SLUG, params.get("lang"));
                    case "addtheme":
                    case "bg":
                    case "call":
                        return params.size() == 1 && matches(SLUG, params.get("slug"));
                    case "share":
                    case "msg":
                        return nativeShareParams(params);
                    case "openmessage":
                        final String userId = params.remove("user_id");
                        final String chatId = params.remove("chat_id");
                        final String messageId = params.remove("message_id");
                        return ((userId == null && matches(ID, chatId)) || (chatId == null && matches(ID, userId)))
                                && (messageId == null || matches(ID, messageId)) && params.isEmpty();
                    case "join":
                        return params.size() == 1 && matches(INVITE, params.get("invite"));
                    case "resolve":
                        final String username = params.remove("domain");
                        final String post = params.remove("post");
                        final String phone = params.remove("phone");
                        if (post == null && (phone == null && isUsername(username) || username == null && isPhone(phone))
                                && (phone == null && isMiniApp(params.get("appname"), params, true)
                                    || isAttachmentMiniApp(params, phone == null))) return true;
                        return (phone == null && isUsername(username) || username == null && isPhone(phone))
                                && (post == null || matches(ID, post)) && navigationOnly(params);
                    case "privatepost":
                        return matches(ID, params.remove("channel")) && matches(ID, params.remove("post")) && navigationOnly(params);
                    default:
                        return false;
                }
            }
            if (!"https".equals(scheme) && !"http".equals(scheme)) return false;
            final String host = uri.getHost();
            if (host == null || !host.equalsIgnoreCase(uri.getRawAuthority())) return false;
            String path = uri.getRawPath();
            final String lowerHost = host.toLowerCase(Locale.ROOT);
            switch (lowerHost) {
                case "t.me":
                case "telegram.me":
                case "telegram.dog":
                    break;
                default:
                    if (!lowerHost.endsWith(".t.me")) return false;
                    final String subdomain = lowerHost.substring(0, lowerHost.length() - 5);
                    if (!isUsername(subdomain)) return false;
                    path = "/" + subdomain + (path == null ? "" : path);
            }
            if (path == null || path.length() <= 1) return false;
            final Map<String, String> params = parseQuery(uri.getRawQuery());
            if (params == null) return false;
            if (path.startsWith("/+") || path.startsWith("/joinchat/")) {
                String invite = path.substring(path.startsWith("/+") ? 2 : 10);
                if (invite.endsWith("/")) invite = invite.substring(0, invite.length() - 1);
                // A numeric + path is a phone-number link, not a group invite.
                if (path.startsWith("/+") && invite.matches("[0-9]+")) {
                    return isPhone(invite) && nativeContactParams(params);
                }
                return params.isEmpty() && matches(INVITE, invite);
            }
            if (path.startsWith("/$")) return params.isEmpty() && matches(SLUG, path.substring(2));
            if (path.matches("/c/[1-9][0-9]{0,18}/?")) return params.size() == 1 && params.containsKey("boost") && params.get("boost").isEmpty();
            if ("/share/url".equals(path) || "/msg/url".equals(path)) return nativeShareParams(params);
            final var nativeWeb = NATIVE_WEB.matcher(path);
            if (nativeWeb.matches()) {
                return path.startsWith("/contact/") ? nativeContactParams(params) : params.isEmpty();
            }
            if ("/boost".equals(path)) return params.size() == 1 && matches(ID, params.get("c"));
            final var item = PROFILE_ITEM.matcher(path);
            if (item.matches()) {
                return isUsername(item.group(1)) && (!"live".equals(item.group(3)) || "s".equals(item.group(2)))
                        && navigationOnly(params);
            }
            final var miniApp = MINI_APP_WEB.matcher(path);
            if (miniApp.matches() && isUsername(miniApp.group(1))
                    && (isMiniApp(miniApp.group(2), params, false)
                        || miniApp.group(2) == null && isAttachmentMiniApp(params, true))) return true;
            final var post = PUBLIC_POST.matcher(path);
            return (PRIVATE_POST.matcher(path).matches() || post.matches() && isUsername(post.group(1))) && navigationOnly(params);
        } catch (URISyntaxException e) {
            return false;
        }
    }

    // Only exempt Telegram's Mini App entry routes, not the app's external links or native permission prompts.
    private static boolean isMiniApp(String appName, Map<String, String> params, boolean tg) {
        if (appName != null && !matches(MINI_APP_NAME, appName)) return false;
        if (appName == null && !params.containsKey("startapp")) return false;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            switch (entry.getKey()) {
                case "appname":
                    if (!tg) return false;
                    break;
                case "startapp":
                    if (!matches(MINI_APP_START, entry.getValue())) return false;
                    break;
                case "mode":
                    if (!"compact".equals(entry.getValue()) && !"fullscreen".equals(entry.getValue())) return false;
                    break;
                case "ref":
                    if (!matches(SLUG, entry.getValue())) return false;
                    break;
                default:
                    return false;
            }
        }
        return true;
    }

    private static boolean isAttachmentMiniApp(Map<String, String> params, boolean hasUsername) {
        final String attach = params.get("attach");
        final String start = params.get("startattach");
        final String choose = params.get("choose");
        if (attach == null && (!hasUsername || start == null) || attach != null && !isUsername(attach)) return false;
        if (start != null && !matches(MINI_APP_START, start)) return false;
        if (choose != null && (attach != null || !choose.matches("(?:users|bots|groups|channels)(?:(?:\\+|%2[Bb])(?:users|bots|groups|channels)){0,3}"))) return false;
        return params.keySet().stream().allMatch(k -> "attach".equals(k) || "startattach".equals(k) || "choose".equals(k));
    }

    private static boolean isPhone(String phone) {
        if (phone == null) return false;
        if (phone.startsWith("+")) phone = phone.substring(1);
        if (phone.startsWith("%2B") || phone.startsWith("%2b")) phone = phone.substring(3);
        return matches(PHONE, phone);
    }

    private static boolean nativeContactParams(Map<String, String> params) {
        return params.keySet().stream().allMatch(key -> "text".equals(key) || "free".equals(key));
    }

    private static boolean nativeShareParams(Map<String, String> params) {
        return !params.isEmpty() && params.keySet().stream().allMatch(key -> "text".equals(key) || "url".equals(key));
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
                case "story":
                case "album":
                case "collection":
                case "task":
                case "thread":
                case "topic":
                case "comment":
                    if (!matches(ID, value)) return false;
                    break;
                case "t":
                    if (!value.matches("[0-9]{1,8}|(?:[0-9]{1,4}h)?(?:[0-9]{1,4}m)?(?:[0-9]{1,4}s)?") || value.isEmpty()) return false;
                    break;
                case "start":
                case "startgroup":
                case "startchannel":
                case "ref":
                case "free":
                case "game":
                case "voicechat":
                case "livestream":
                case "option":
                    if (!matches(SLUG, value) && !value.isEmpty()) return false;
                    break;
                case "admin":
                    if (!value.matches("[a-z_]+(?:(?:\\+|%2[Bb])[a-z_]+)*")) return false;
                    break;
                case "text":
                    break;
                case "direct":
                case "boost":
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
