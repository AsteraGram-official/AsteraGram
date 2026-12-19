package com.asteragram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.List;

/**
 * AsteraGram: a local, on-device archive of messages that were deleted or edited
 * in chats the user had open. Only incoming (received) messages are kept, and
 * nothing ever leaves the device. Controlled by {@link ExteraConfig#getDeletedArchiveEnabled}.
 */
public final class DeletedMessagesArchive {

    private static final String PREFS = "astera_deleted_archive";
    private static final String KEY = "entries";
    private static final int MAX_ENTRIES = 300;

    public static final int KIND_DELETED = 0;
    public static final int KIND_EDITED = 1;

    public static final class Entry {
        public int account;
        public long dialogId;
        public int messageId;
        public long senderId;
        public String senderName;
        public String dialogTitle;
        public String text;
        public int kind;
        public long messageDate;
        public long capturedAt;
    }

    private static List<Entry> cache;

    private DeletedMessagesArchive() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized List<Entry> getEntries() {
        if (cache != null) {
            return cache;
        }
        ArrayList<Entry> list = new ArrayList<>();
        try {
            String raw = prefs().getString(KEY, null);
            if (!TextUtils.isEmpty(raw)) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Entry e = new Entry();
                    e.account = o.optInt("ac");
                    e.dialogId = o.optLong("d");
                    e.messageId = o.optInt("m");
                    e.senderId = o.optLong("s");
                    e.senderName = o.optString("sn", "");
                    e.dialogTitle = o.optString("dt", "");
                    e.text = o.optString("t", "");
                    e.kind = o.optInt("k", KIND_DELETED);
                    e.messageDate = o.optLong("md");
                    e.capturedAt = o.optLong("ca");
                    list.add(e);
                }
            }
        } catch (Exception ignore) {
        }
        cache = list;
        return cache;
    }

    private static synchronized void persist() {
        try {
            JSONArray arr = new JSONArray();
            List<Entry> list = getEntries();
            for (Entry e : list) {
                JSONObject o = new JSONObject();
                o.put("ac", e.account);
                o.put("d", e.dialogId);
                o.put("m", e.messageId);
                o.put("s", e.senderId);
                o.put("sn", e.senderName);
                o.put("dt", e.dialogTitle);
                o.put("t", e.text);
                o.put("k", e.kind);
                o.put("md", e.messageDate);
                o.put("ca", e.capturedAt);
                arr.put(o);
            }
            prefs().edit().putString(KEY, arr.toString()).apply();
        } catch (Exception ignore) {
        }
    }

    public static synchronized void clear() {
        getEntries().clear();
        prefs().edit().remove(KEY).apply();
    }

    public static synchronized int size() {
        return getEntries().size();
    }

    private static String mediaLabel(MessageObject obj) {
        try {
            if (obj.isVoice()) return "🎤 " + str(R.string.AttachAudio);
            if (obj.isRoundVideo()) return "📹 " + str(R.string.AttachRound);
            if (obj.isSticker()) return "🏷 " + str(R.string.AttachSticker);
            if (obj.isGif()) return "GIF";
            if (obj.isPhoto()) return "🖼 " + str(R.string.AttachPhoto);
            if (obj.isVideo()) return "📹 " + str(R.string.AttachVideo);
            if (obj.isMusic()) return "🎵 " + str(R.string.AttachMusic);
            if (obj.isDocument()) return "📎 " + str(R.string.AttachDocument);
        } catch (Exception ignore) {
        }
        return "";
    }

    private static String str(int res) {
        try {
            return LocaleController.getString(res);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String resolveSenderName(int account, MessageObject obj) {
        try {
            long senderId = obj.getSenderId();
            MessagesController controller = MessagesController.getInstance(account);
            if (senderId > 0) {
                TLRPC.User user = controller.getUser(senderId);
                if (user != null) {
                    return ContactsController.formatName(user.first_name, user.last_name);
                }
            } else if (senderId < 0) {
                TLRPC.Chat chat = controller.getChat(-senderId);
                if (chat != null) {
                    return chat.title;
                }
            }
        } catch (Exception ignore) {
        }
        return "";
    }

    private static String resolveDialogTitle(int account, long dialogId) {
        try {
            MessagesController controller = MessagesController.getInstance(account);
            if (dialogId > 0) {
                TLRPC.User user = controller.getUser(dialogId);
                if (user != null) {
                    return UserObject.getUserName(user);
                }
            } else {
                TLRPC.Chat chat = controller.getChat(-dialogId);
                if (chat != null) {
                    return chat.title;
                }
            }
        } catch (Exception ignore) {
        }
        return "";
    }

    /** Capture messages that were just deleted in an open chat. */
    public static void captureDeleted(int account, long dialogId, List<MessageObject> messages) {
        if (!ExteraConfig.getDeletedArchiveEnabled() || messages == null || messages.isEmpty()) {
            return;
        }
        for (MessageObject obj : messages) {
            store(account, dialogId, obj, textOf(obj), KIND_DELETED);
        }
    }

    /** Capture the previous content of a message that was just edited in an open chat. */
    public static void captureEdit(int account, long dialogId, MessageObject oldObj, MessageObject newObj) {
        if (!ExteraConfig.getDeletedArchiveEnabled() || oldObj == null || newObj == null) {
            return;
        }
        String oldText = textOf(oldObj);
        String newText = textOf(newObj);
        if (TextUtils.isEmpty(oldText) || oldText.equals(newText)) {
            return;
        }
        store(account, dialogId, oldObj, oldText, KIND_EDITED);
    }

    private static String textOf(MessageObject obj) {
        if (obj == null) {
            return "";
        }
        CharSequence cs = obj.messageText;
        String text = cs != null ? cs.toString() : "";
        if (TextUtils.isEmpty(text)) {
            text = mediaLabel(obj);
        } else {
            String media = mediaLabel(obj);
            if (!TextUtils.isEmpty(media)) {
                text = media + "\n" + text;
            }
        }
        return text;
    }

    private static synchronized void store(int account, long dialogId, MessageObject obj, String text, int kind) {
        try {
            if (obj == null || obj.isOutOwner()) {
                return; // received messages only
            }
            if (obj.messageOwner != null && obj.messageOwner.action != null
                    && !(obj.messageOwner.action instanceof TLRPC.TL_messageActionEmpty)) {
                return; // skip service messages
            }
            if (TextUtils.isEmpty(text)) {
                return;
            }
            int messageId = obj.getId();
            List<Entry> list = getEntries();
            for (Entry e : list) {
                if (e.account == account && e.dialogId == dialogId && e.messageId == messageId && e.kind == kind
                        && TextUtils.equals(e.text, text)) {
                    return; // already captured
                }
            }
            Entry e = new Entry();
            e.account = account;
            e.dialogId = dialogId;
            e.messageId = messageId;
            e.senderId = obj.getSenderId();
            e.senderName = resolveSenderName(account, obj);
            e.dialogTitle = resolveDialogTitle(account, dialogId);
            e.text = text;
            e.kind = kind;
            e.messageDate = obj.messageOwner != null ? obj.messageOwner.date * 1000L : System.currentTimeMillis();
            e.capturedAt = System.currentTimeMillis();
            list.add(0, e);
            while (list.size() > MAX_ENTRIES) {
                list.remove(list.size() - 1);
            }
            persist();
        } catch (Exception ignore) {
        }
    }
}
