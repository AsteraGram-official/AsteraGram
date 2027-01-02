package com.asteragram.messenger.deleted;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;

import androidx.collection.LongSparseArray;

import com.asteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ChatActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.TreeSet;

/**
 * AsteraGram: messages deleted by others stay in the chat, in their place. A copy is kept in a file of its own on the
 * device, and put back into every part of the history that is loaded, from the cache or from the server: the message is
 * gone in both. Received messages only; nothing is sent anywhere.
 */
public final class KeptMessages {

    private static final int MAX_MESSAGES = 10000;

    private static final class Helper extends SQLiteOpenHelper {
        Helper(Context context) {
            super(context, "astera_kept_messages.db", null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE kept(me INTEGER, uid INTEGER, mid INTEGER, topic INTEGER, saved INTEGER, data BLOB, PRIMARY KEY(me, uid, mid))");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        }
    }

    private static Helper helper;
    // user of the account -> dialog -> ids
    private static final HashMap<Long, LongSparseArray<TreeSet<Integer>>> index = new HashMap<>();
    // what the user deletes here goes away as usual
    private static final HashSet<String> deletedByMe = new HashSet<>();

    private KeptMessages() {
    }

    public static boolean isEnabled() {
        return ExteraConfig.getDeletedInChat();
    }

    private static synchronized SQLiteDatabase db() {
        if (helper == null) {
            helper = new Helper(ApplicationLoader.applicationContext);
        }
        return helper.getWritableDatabase();
    }

    private static long me(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }

    private static synchronized LongSparseArray<TreeSet<Integer>> index(long me) {
        LongSparseArray<TreeSet<Integer>> dialogs = index.get(me);
        if (dialogs == null) {
            dialogs = new LongSparseArray<>();
            try (Cursor cursor = db().rawQuery("SELECT uid, mid FROM kept WHERE me = " + me, null)) {
                while (cursor.moveToNext()) {
                    ids(dialogs, cursor.getLong(0)).add(cursor.getInt(1));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            index.put(me, dialogs);
        }
        return dialogs;
    }

    private static TreeSet<Integer> ids(LongSparseArray<TreeSet<Integer>> dialogs, long dialogId) {
        TreeSet<Integer> ids = dialogs.get(dialogId);
        if (ids == null) {
            dialogs.put(dialogId, ids = new TreeSet<>());
        }
        return ids;
    }

    private static boolean canKeep(long me, long dialogId, TLRPC.Message message) {
        if (message == null || message.id <= 0 || message.out || message.noforwards || message.ttl_period != 0 || message.ttl != 0
                || dialogId == 0 || dialogId == me || DialogObject.isEncryptedDialog(dialogId)) {
            return false;
        }
        if (message instanceof TLRPC.TL_messageService || message instanceof TLRPC.TL_messageEmpty
                || message.action != null && !(message.action instanceof TLRPC.TL_messageActionEmpty)) {
            return false;
        }
        return message.media == null || message.media.ttl_seconds == 0;
    }

    /** The user deletes these messages: they are not to be kept, and those which were kept go too. */
    public static void onDeletedByMe(int account, long dialogId, Collection<Integer> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        final long me = me(account);
        final ArrayList<Integer> removed = new ArrayList<>();
        synchronized (KeptMessages.class) {
            if (deletedByMe.size() > 5000) {
                deletedByMe.clear();
            }
            final LongSparseArray<TreeSet<Integer>> dialogs = index(me);
            for (int id : messages) {
                deletedByMe.add(key(me, dialogId, id));
                final TreeSet<Integer> ids = dialogs.get(dialogId);
                if (ids != null && ids.remove(id)) {
                    removed.add(id);
                }
            }
        }
        if (!removed.isEmpty()) {
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    for (int id : removed) {
                        db().delete("kept", "me = " + me + " AND uid = " + dialogId + " AND mid = " + id, null);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        }
    }

    // the ids of private chats and groups are common for the account, and a deletion may come without the dialog
    private static String key(long me, long dialogId, int id) {
        return me + "_" + (dialogId < 0 ? dialogId : 0) + "_" + id;
    }

    private static boolean isDeletedByMe(long me, long dialogId, int id) {
        return deletedByMe.contains(key(me, dialogId, id));
    }

    /** The chat or its history is deleted. */
    public static void onDialogDeleted(int account, long dialogId) {
        remove(account, dialogId);
    }

    /** One message goes for good: from its chat, whether it is open or not, from the cache, and with its files. */
    public static void erase(int account, long dialogId, int id) {
        final long me = me(account);
        Utilities.globalQueue.postRunnable(() -> {
            final ArrayList<File> files = files(account, me, dialogId, id);
            AndroidUtilities.runOnUIThread(() -> {
                if (me(account) != me) {
                    return; // signed out meanwhile
                }
                final ArrayList<Integer> ids = new ArrayList<>();
                ids.add(id);
                // the same way as for the messages the user deletes in a chat, but only here: nothing is sent
                MessagesController.getInstance(account).deleteMessages(ids, null, null, dialogId, 0, false, ChatActivity.MODE_DEFAULT, true);
                FileLoader.getInstance(account).deleteFiles(files, 0);
            });
        });
    }

    /** The files of a kept message which are its own. Those of stickers and GIFs are common for many messages. */
    private static ArrayList<File> files(int account, long me, long dialogId, int id) {
        final ArrayList<File> files = new ArrayList<>();
        try (Cursor cursor = db().rawQuery("SELECT data FROM kept WHERE me = " + me + " AND uid = " + dialogId + " AND mid = " + id, null)) {
            if (!cursor.moveToNext()) {
                return files;
            }
            final SerializedData data = new SerializedData(cursor.getBlob(0));
            final TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
            data.cleanup();
            if (message == null || message.media == null) {
                return files;
            }
            final FileLoader loader = FileLoader.getInstance(account);
            final ArrayList<TLObject> attaches = new ArrayList<>();
            if (message.media instanceof TLRPC.TL_messageMediaPhoto && message.media.photo != null) {
                attaches.addAll(message.media.photo.sizes);
            } else if (message.media instanceof TLRPC.TL_messageMediaDocument && message.media.document != null) {
                for (TLRPC.DocumentAttribute attribute : message.media.document.attributes) {
                    if (attribute instanceof TLRPC.TL_documentAttributeSticker || attribute instanceof TLRPC.TL_documentAttributeCustomEmoji
                            || attribute instanceof TLRPC.TL_documentAttributeAnimated) {
                        return files;
                    }
                }
                attaches.add(message.media.document);
                attaches.addAll(message.media.document.thumbs);
            }
            for (TLObject attach : attaches) {
                if (attach instanceof TLRPC.PhotoSize && ((TLRPC.PhotoSize) attach).location == null
                        || attach instanceof TLRPC.Document && !TextUtils.isEmpty(((TLRPC.Document) attach).localPath)) {
                    continue;
                }
                for (int i = 0; i < 2; i++) {
                    final File file = loader.getPathToAttach(attach, i == 1);
                    if (file != null && !files.contains(file) && (file.isFile() || new File(file.getPath() + ".enc").isFile())) {
                        files.add(file);
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return files;
    }

    /** All the kept messages of a dialog, or of the account when it is 0. */
    public static void remove(int account, long dialogId) {
        final long me = me(account);
        synchronized (KeptMessages.class) {
            final LongSparseArray<TreeSet<Integer>> dialogs = index(me);
            if (dialogId == 0) {
                dialogs.clear();
            } else if (dialogs.get(dialogId) == null) {
                return;
            } else {
                dialogs.remove(dialogId);
            }
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                db().delete("kept", "me = " + me + (dialogId == 0 ? "" : " AND uid = " + dialogId), null);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    public static int count(int account) {
        int count = 0;
        synchronized (KeptMessages.class) {
            final LongSparseArray<TreeSet<Integer>> dialogs = index(me(account));
            for (int i = 0; i < dialogs.size(); i++) {
                count += dialogs.valueAt(i).size();
            }
        }
        return count;
    }

    public static synchronized boolean isKept(int account, long dialogId, int id) {
        final TreeSet<Integer> ids = index(me(account)).get(dialogId);
        return ids != null && ids.contains(id);
    }

    /** A message on the screen was deleted. True: it stays, and is marked. */
    public static boolean keep(int account, long dialogId, TLRPC.Message message) {
        final long me = me(account);
        if (!isEnabled() || !canKeep(me, dialogId, message)) {
            return false;
        }
        synchronized (KeptMessages.class) {
            if (isDeletedByMe(me, dialogId, message.id)) {
                return false;
            }
            ids(index(me), dialogId).add(message.id);
        }
        message.asteraDeletedLocally = true;
        final long topicId = topicOf(account, message);
        try {
            final SerializedData data = new SerializedData(message.getObjectSize());
            message.serializeToStream(data);
            final byte[] bytes = data.toByteArray();
            data.cleanup();
            Utilities.globalQueue.postRunnable(() -> save(me, dialogId, message.id, topicId, bytes, false));
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return true;
    }

    /** A message is being deleted from the cache, whether its chat is open or not. On the thread of the storage. */
    public static void keepCached(int account, long dialogId, TLRPC.Message message, byte[] data) {
        final long me = me(account);
        if (!isEnabled() || data == null || data.length == 0 || !canKeep(me, dialogId, message)) {
            return;
        }
        synchronized (KeptMessages.class) {
            if (isDeletedByMe(me, dialogId, message.id)) {
                return;
            }
            ids(index(me), dialogId).add(message.id);
        }
        save(me, dialogId, message.id, topicOf(account, message), data, true);
    }

    private static long topicOf(int account, TLRPC.Message message) {
        try {
            final long topicId = MessageObject.getTopicId(account, message, true);
            if (topicId != 0) {
                return topicId;
            }
        } catch (Throwable ignore) {
        }
        return message.reply_to == null ? 0 : message.reply_to.reply_to_top_id != 0 ? message.reply_to.reply_to_top_id : message.reply_to.reply_to_msg_id;
    }

    private static void save(long me, long dialogId, int id, long topicId, byte[] data, boolean replace) {
        if (data == null || data.length < 8) {
            return;
        }
        try {
            final ContentValues values = new ContentValues();
            values.put("me", me);
            values.put("uid", dialogId);
            values.put("mid", id);
            values.put("topic", topicId);
            values.put("saved", System.currentTimeMillis());
            values.put("data", data);
            final SQLiteDatabase db = db();
            final long row = db.insertWithOnConflict("kept", null, values, replace ? SQLiteDatabase.CONFLICT_REPLACE : SQLiteDatabase.CONFLICT_IGNORE);
            if (row > 0 && row % 200 == 0) {
                db.execSQL("DELETE FROM kept WHERE rowid IN (SELECT rowid FROM kept ORDER BY saved DESC LIMIT -1 OFFSET " + MAX_MESSAGES + ")");
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /**
     * Puts the kept messages into a loaded part of the history, which goes from the newest to the oldest.
     *
     * @param maxId     the part was asked for from this message to the older ones ({@code older}) or to the newer
     * @param newest    the part has the last message of the chat, or may have no messages at all
     * @param oldest    the part has the first message of the chat
     */
    public static void merge(int account, long dialogId, long threadId, ArrayList<TLRPC.Message> messages, int maxId, boolean older, boolean newer,
                             boolean newest, boolean oldest, LongSparseArray<TLRPC.User> newUsers, LongSparseArray<TLRPC.Chat> newChats) {
        if (!isEnabled() || DialogObject.isEncryptedDialog(dialogId)) {
            return;
        }
        final long me = me(account);
        int min = Integer.MAX_VALUE, max = 0;
        final HashSet<Integer> present = new HashSet<>();
        for (int i = 0; i < messages.size(); i++) {
            final int id = messages.get(i).id;
            if (id > 0) {
                present.add(id);
                min = Math.min(min, id);
                max = Math.max(max, id);
            }
        }
        if (present.isEmpty() && !(newest && oldest)) {
            return;
        }
        int from = present.isEmpty() ? 1 : min, to = present.isEmpty() ? Integer.MAX_VALUE : max;
        if (oldest) {
            from = 1;
        } else if (newer && maxId > 0) {
            from = Math.min(from, maxId);
        }
        if (newest) {
            to = Integer.MAX_VALUE;
        } else if (older && maxId > 0) {
            to = Math.max(to, maxId);
        }
        boolean found = false;
        synchronized (KeptMessages.class) {
            final TreeSet<Integer> ids = index(me).get(dialogId);
            if (ids != null) {
                for (int id : ids.subSet(from, true, to, true)) {
                    if (!present.contains(id)) {
                        found = true;
                        break;
                    }
                }
            }
        }
        // those which the ghost mode left in the cache have the mark already
        if (!found) {
            return;
        }
        final ArrayList<TLRPC.Message> kept = new ArrayList<>();
        try (Cursor cursor = db().rawQuery("SELECT mid, data FROM kept WHERE me = " + me + " AND uid = " + dialogId + " AND mid >= " + from + " AND mid <= " + to
                + (threadId != 0 ? " AND topic = " + threadId : "") + " ORDER BY mid DESC LIMIT 300", null)) {
            while (cursor.moveToNext()) {
                final int id = cursor.getInt(0);
                if (present.contains(id)) {
                    continue;
                }
                final SerializedData data = new SerializedData(cursor.getBlob(1));
                final TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                if (message == null) {
                    continue;
                }
                try {
                    message.readAttachPath(data, me);
                } catch (Throwable ignore) {
                }
                data.cleanup();
                message.id = id;
                message.dialog_id = dialogId;
                message.unread = false;
                message.media_unread = false;
                message.mentioned = false;
                message.reply_markup = null;
                message.asteraDeletedLocally = true;
                message.asteraKept = true;
                kept.add(message);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        if (kept.isEmpty()) {
            return;
        }
        for (int i = 0; i < kept.size(); i++) {
            loadPeers(account, kept.get(i), newUsers, newChats);
        }
        messages.addAll(kept);
        Collections.sort(messages, (a, b) -> {
            // the messages being sent have no place among the ids: they are the newest, in the order they had
            final int first = a.id > 0 ? a.id : Integer.MAX_VALUE, second = b.id > 0 ? b.id : Integer.MAX_VALUE;
            return Integer.compare(second, first);
        });
    }

    /** How many of the messages were loaded as usual: the end of a chat is known from it. */
    public static int countLoaded(ArrayList<MessageObject> messages) {
        int count = 0;
        for (int i = 0; i < messages.size(); i++) {
            if (!messages.get(i).messageOwner.asteraKept) {
                count++;
            }
        }
        return count;
    }

    private static void loadPeers(int account, TLRPC.Message message, LongSparseArray<TLRPC.User> users, LongSparseArray<TLRPC.Chat> chats) {
        loadPeer(account, message.from_id, users, chats);
        if (message.fwd_from != null) {
            loadPeer(account, message.fwd_from.from_id, users, chats);
        }
    }

    private static void loadPeer(int account, TLRPC.Peer peer, LongSparseArray<TLRPC.User> users, LongSparseArray<TLRPC.Chat> chats) {
        if (peer == null) {
            return;
        }
        final MessagesController controller = MessagesController.getInstance(account);
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final boolean canWait = Thread.currentThread() != storage.getStorageQueue();
        if (peer.user_id != 0) {
            TLRPC.User user = controller.getUser(peer.user_id);
            if (user == null && canWait) {
                user = storage.getUserSync(peer.user_id);
            }
            if (user != null) {
                users.put(user.id, user);
            }
        } else {
            final long id = peer.channel_id != 0 ? peer.channel_id : peer.chat_id;
            if (id == 0) {
                return;
            }
            TLRPC.Chat chat = controller.getChat(id);
            if (chat == null && canWait) {
                chat = storage.getChatSync(id);
            }
            if (chat != null) {
                chats.put(chat.id, chat);
            }
        }
    }
}
