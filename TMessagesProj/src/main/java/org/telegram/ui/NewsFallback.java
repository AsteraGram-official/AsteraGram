package org.telegram.ui;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_feed;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;

/**
 * AsteraGram: News on an older layer. When the server's feed methods are not available, "For you" is built from
 * random public channels (Telegram's channel recommendations, shuffled) and "Added" from the user's own channels.
 */
public class NewsFallback {

    public interface Done {
        void run(TLObject response);
    }

    private static final int FOR_YOU_CHANNELS = 10;
    private static final int FOR_YOU_POSTS_PER_CHANNEL = 2;
    private static final int ADDED_CHANNELS = 15;
    private static final int ADDED_POSTS_PER_CHANNEL = 4;

    // MARK: For you — random channels

    public static void forYou(int account, Done done) {
        ConnectionsManager cm = ConnectionsManager.getInstance(account);
        TLRPC.TL_channels_getChannelRecommendations req = new TLRPC.TL_channels_getChannelRecommendations();
        req.flags = 0;
        cm.sendRequest(req, (res, err) -> {
            ArrayList<TLRPC.Chat> pool = new ArrayList<>();
            HashSet<Long> seen = new HashSet<>();
            collectChannels(res, pool, seen);
            if (pool.isEmpty()) {
                AndroidUtilities.runOnUIThread(() -> done.run(null));
                return;
            }
            Collections.shuffle(pool, Utilities.random);
            // Widen the pool with channels similar to one random pick, so every refresh brings different ones.
            TLRPC.TL_channels_getChannelRecommendations similar = new TLRPC.TL_channels_getChannelRecommendations();
            similar.flags = 1;
            similar.channel = MessagesController.getInputChannel(pool.get(0));
            cm.sendRequest(similar, (res2, err2) -> {
                collectChannels(res2, pool, seen);
                Collections.shuffle(pool, Utilities.random);
                ArrayList<TLRPC.Chat> picked = new ArrayList<>(pool.subList(0, Math.min(FOR_YOU_CHANNELS, pool.size())));
                loadPosts(account, picked, 0, FOR_YOU_POSTS_PER_CHANNEL, (messages, users, chats) -> {
                    TL_feed.ForYouFeed feed = new TL_feed.ForYouFeed();
                    feed.users = users;
                    feed.chats = chats;
                    feed.items = toItems(messages);
                    Collections.shuffle(feed.items, Utilities.random);
                    done.run(feed);
                });
            });
        });
    }

    private static void collectChannels(TLObject res, ArrayList<TLRPC.Chat> pool, HashSet<Long> seen) {
        if (!(res instanceof TLRPC.messages_Chats)) return;
        for (TLRPC.Chat chat : ((TLRPC.messages_Chats) res).chats) {
            if (chat == null || !ChatObject.isChannelAndNotMegaGroup(chat) || !seen.add(chat.id)) continue;
            pool.add(chat);
        }
    }

    private static ArrayList<TL_feed.FeedItem> toItems(ArrayList<TLRPC.Message> messages) {
        ArrayList<TL_feed.FeedItem> items = new ArrayList<>();
        java.util.HashMap<Long, TL_feed.TL_feedItemMessageGroup> groups = new java.util.HashMap<>();
        for (TLRPC.Message message : messages) {
            if (message.grouped_id != 0) {
                TL_feed.TL_feedItemMessageGroup group = groups.get(message.grouped_id);
                if (group == null) {
                    group = new TL_feed.TL_feedItemMessageGroup();
                    groups.put(message.grouped_id, group);
                    items.add(group);
                }
                group.messages.add(message);
            } else {
                TL_feed.TL_feedItemMessage item = new TL_feed.TL_feedItemMessage();
                item.message = message;
                items.add(item);
            }
        }
        return items;
    }

    // MARK: Added — the user's own channels

    public static void added(int account, TL_feed.FeedPosition offset, int limit, Done done) {
        MessagesController mc = MessagesController.getInstance(account);
        ArrayList<TLRPC.Dialog> dialogs = new ArrayList<>(mc.dialogsChannelsOnly);
        Collections.sort(dialogs, (a, b) -> Integer.compare(b.last_message_date, a.last_message_date));
        ArrayList<TLRPC.Chat> channels = new ArrayList<>();
        for (TLRPC.Dialog dialog : dialogs) {
            TLRPC.Chat chat = mc.getChat(-dialog.id);
            if (chat == null || !ChatObject.isChannelAndNotMegaGroup(chat) || ChatObject.isNotInChat(chat)) continue;
            channels.add(chat);
            if (channels.size() >= ADDED_CHANNELS) break;
        }
        if (channels.isEmpty()) {
            TL_feed.TL_feedMessages empty = new TL_feed.TL_feedMessages();
            AndroidUtilities.runOnUIThread(() -> done.run(empty));
            return;
        }
        int offsetDate = offset != null ? offset.date : 0;
        loadPosts(account, channels, offsetDate, ADDED_POSTS_PER_CHANNEL, (messages, users, chats) -> {
            Collections.sort(messages, (a, b) -> Integer.compare(b.date, a.date));
            TL_feed.TL_feedMessages feed = new TL_feed.TL_feedMessages();
            feed.users = users;
            feed.chats = chats;
            for (int i = 0; i < messages.size() && i < limit; i++) feed.messages.add(messages.get(i));
            done.run(feed);
        });
    }

    // MARK: posts

    private interface Posts {
        void run(ArrayList<TLRPC.Message> messages, ArrayList<TLRPC.User> users, ArrayList<TLRPC.Chat> chats);
    }

    private static void loadPosts(int account, ArrayList<TLRPC.Chat> channels, int offsetDate, int perChannel, Posts done) {
        ConnectionsManager cm = ConnectionsManager.getInstance(account);
        ArrayList<TLRPC.Message> messages = new ArrayList<>();
        ArrayList<TLRPC.User> users = new ArrayList<>();
        ArrayList<TLRPC.Chat> chats = new ArrayList<>(channels);
        int[] left = {channels.size()};
        for (TLRPC.Chat chat : channels) {
            TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
            req.peer = MessagesController.getInputPeer(chat);
            req.offset_date = offsetDate;
            req.limit = perChannel;
            cm.sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (res instanceof TLRPC.messages_Messages) {
                    TLRPC.messages_Messages m = (TLRPC.messages_Messages) res;
                    for (TLRPC.Message message : m.messages) {
                        if (message instanceof TLRPC.TL_message) messages.add(message);
                    }
                    users.addAll(m.users);
                    chats.addAll(m.chats);
                }
                if (--left[0] == 0) done.run(messages, users, chats);
            }));
        }
    }
}
