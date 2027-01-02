package org.telegram.ui;

import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_feed;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;

/**
 * AsteraGram: the News page without Telegram's own feed. The server gives the feed.* methods only to some users (the
 * news_feed app config, Premium for now), so for everyone else the same page is filled on the device with what any user
 * may read, and no feed.* request is sent:
 * - Added: the posts of the channels the user joined, newest first;
 * - For you: recent posts of the channels Telegram recommends (channels.getChannelRecommendations), or the most viewed
 *   posts of the user's own channels when it recommends none;
 * - search: the user's channels (messages.searchGlobal).
 * The answers have the feed methods' own types, so the page doesn't tell them apart. UI thread.
 */
public class NewsFallback {

    public interface Done {
        /** null: nothing could be loaded. UI thread. */
        void run(TLObject response);
    }

    /** Whether News are filled on the device for this account. */
    public static boolean isNeeded(int account) {
        return !MessagesController.getInstance(account).newsFeedAllowed();
    }

    private static final int PARALLEL = 6;
    private static final int HISTORY_LIMIT = 12;
    private static final int DIALOGS_WAIT_STEPS = 20;
    private static final long DIALOGS_WAIT_MS = 500;

    private static final int FOR_YOU_CHANNELS = 8;
    private static final int FOR_YOU_ROUNDS = 4;
    private static final int FOR_YOU_MAX_AGE = 30 * 24 * 60 * 60;
    private static final int SEARCH_LIMIT = 50;

    private static final String LIKED_KEY = "news_own_liked";
    private static final int LIKED_LIMIT = 50;

    private final int account;
    private final int classGuid;
    private boolean destroyed;

    public NewsFallback(int account, int classGuid) {
        this.account = account;
        this.classGuid = classGuid;
    }

    public void destroy() {
        destroyed = true;
    }

    private MessagesController controller() {
        return MessagesController.getInstance(account);
    }

    /** A request whose answer comes on the UI thread, and not at all once the page is gone. */
    private void send(TLObject request, Done done) {
        final ConnectionsManager connections = ConnectionsManager.getInstance(account);
        final int id = connections.sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!destroyed) done.run(error == null ? response : null);
        }));
        connections.bindRequestToGuid(id, classGuid);
    }

    /** A channel whose history is read from its newest post down. */
    private static class Source {
        final TLRPC.Chat chat;
        /** posts read and not shown yet, newest first */
        final ArrayList<TLRPC.Message> buffer = new ArrayList<>();
        /** no post that is still to be read is newer */
        int bound;
        int offsetId;
        /** only posts at this date or older; 0: all */
        final int from;
        boolean ended;

        Source(TLRPC.Chat chat, int newest, int from) {
            this.chat = chat;
            this.from = from;
            this.bound = from != 0 ? Math.min(newest, from) : newest;
        }

        int date() {
            return buffer.isEmpty() ? bound : buffer.get(0).date;
        }
    }

    /** The peers that came with the posts of one answer. */
    private static class Peers {
        final ArrayList<TLRPC.User> users = new ArrayList<>();
        final ArrayList<TLRPC.Chat> chats = new ArrayList<>();
        boolean answered;
    }

    private static boolean isPost(TLRPC.Message message) {
        return message != null && message.peer_id != null && message.id > 0
            && !(message instanceof TLRPC.TL_messageService) && !(message instanceof TLRPC.TL_messageEmpty);
    }

    /** Reads the next posts of each source into its buffer. */
    private void loadHistory(ArrayList<Source> sources, Peers peers, Runnable done) {
        final int[] left = {sources.size()};
        for (Source source : sources) {
            final TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
            req.peer = MessagesController.getInputPeer(source.chat);
            req.offset_id = source.offsetId;
            if (source.offsetId == 0 && source.from != 0) req.offset_date = source.from + 1;
            req.limit = HISTORY_LIMIT;
            send(req, response -> {
                if (response instanceof TLRPC.messages_Messages) {
                    final TLRPC.messages_Messages result = (TLRPC.messages_Messages) response;
                    peers.answered = true;
                    peers.users.addAll(result.users);
                    peers.chats.addAll(result.chats);
                    source.ended = result.messages.isEmpty();
                    for (TLRPC.Message message : result.messages) {
                        if (message == null || message.id <= 0) continue;
                        // an answer that goes no further ends the channel, so that it is never asked for again and again
                        if (source.offsetId != 0 && message.id >= source.offsetId) {
                            source.ended = true;
                            continue;
                        }
                        source.offsetId = message.id;
                        if (message.date != 0) source.bound = Math.min(source.bound, message.date);
                        if (isPost(message) && (source.from == 0 || message.date <= source.from)) source.buffer.add(message);
                    }
                } else {
                    source.ended = true;
                }
                if (--left[0] == 0) done.run();
            });
        }
    }

    // MARK: Added: the joined channels

    private static class AddedSession {
        final HashMap<Long, Source> sources = new HashMap<>();
        /** the session goes on from here; 0: from the newest post */
        int from;
        TL_feed.FeedPosition last;
        int waited;
    }

    private AddedSession addedSession;

    /** feed.getFeed: `limit` posts older than `offset`, or the newest ones (null). */
    public void added(TL_feed.FeedPosition offset, int limit, Done done) {
        AddedSession session = addedSession;
        if (session == null || offset == null || !isSame(session.last, offset)) {
            session = new AddedSession();
            if (offset != null) session.from = offset.date;
        }
        addedSession = session;
        final TL_feed.TL_feedMessages feed = new TL_feed.TL_feedMessages();
        addedStart(session, feed, limit, done);
    }

    private static boolean isSame(TL_feed.FeedPosition a, TL_feed.FeedPosition b) {
        return a != null && b != null && a.date == b.date && a.id == b.id
            && MessageObject.getPeerId(a.peer) == MessageObject.getPeerId(b.peer);
    }

    private void addedStart(AddedSession session, TL_feed.TL_feedMessages feed, int limit, Done done) {
        if (destroyed) return;
        addJoinedChannels(session);
        if (session.sources.isEmpty() && !controller().isDialogsEndReached(0) && session.waited++ < DIALOGS_WAIT_STEPS) {
            // the app has just started: the chats are still being read
            AndroidUtilities.runOnUIThread(() -> addedStart(session, feed, limit, done), DIALOGS_WAIT_MS);
            return;
        }
        final Peers peers = new Peers();
        addedStep(session, feed, peers, limit, done);
    }

    /** The joined channels among the loaded chats, less those the settings leave out; asks for more chats to be loaded. */
    private void addJoinedChannels(AddedSession session) {
        final MessagesController controller = controller();
        for (TLRPC.Dialog dialog : new ArrayList<>(controller.getAllDialogs())) {
            if (dialog == null || dialog.id >= 0 || session.sources.containsKey(dialog.id)) continue;
            final TLRPC.Chat chat = controller.getChat(-dialog.id);
            if (!ChatObject.isChannelAndNotMegaGroup(chat) || ChatObject.isNotInChat(chat)) continue;
            if (NewsSettings.isExcludedFromAdded(account, dialog.id)) continue;
            final int newest = dialog.last_message_date != 0 ? dialog.last_message_date : Integer.MAX_VALUE;
            // a channel that turns up later goes on from where the session is
            session.sources.put(dialog.id, new Source(chat, newest, session.last != null ? session.last.date : session.from));
        }
        if (!controller.isLoadingDialogs(0)) {
            final boolean fromCache = !controller.isDialogsEndReached(0);
            if (fromCache || !controller.isServerDialogsEndReached(0)) controller.loadDialogs(0, -1, 100, fromCache);
        }
    }

    /**
     * Takes the newest post over all channels, again and again. A channel is read only once its next post may be the
     * newest one, so the order has no gaps and the channels that were silent for long aren't asked at all.
     */
    private void addedStep(AddedSession session, TL_feed.TL_feedMessages feed, Peers peers, int limit, Done done) {
        while (true) {
            Source next = null;
            for (Source source : session.sources.values()) {
                if (source.buffer.isEmpty() && source.ended) continue;
                if (next == null || source.date() > next.date() || source.date() == next.date() && source.buffer.isEmpty()) next = source;
            }
            if (next == null) break;
            if (next.buffer.isEmpty()) {
                loadHistory(newestUnread(session), peers, () -> addedStep(session, feed, peers, limit, done));
                return;
            }
            final TLRPC.Message message = next.buffer.get(0);
            if (feed.messages.size() >= limit) {
                // an album is never cut in two
                final TLRPC.Message last = feed.messages.get(feed.messages.size() - 1);
                if (message.grouped_id == 0 || message.grouped_id != last.grouped_id) break;
            }
            next.buffer.remove(0);
            feed.messages.add(message);
        }
        if (feed.messages.isEmpty() && !peers.answered && !session.sources.isEmpty() && session.last == null) {
            addedSession = null;
            done.run(null);
            return;
        }
        if (!feed.messages.isEmpty()) {
            final TLRPC.Message last = feed.messages.get(feed.messages.size() - 1);
            final TL_feed.FeedPosition position = new TL_feed.FeedPosition();
            position.date = last.date;
            position.peer = last.peer_id;
            position.id = last.id;
            session.last = feed.min_position = position;
        }
        feed.users = peers.users;
        feed.chats = peers.chats;
        done.run(feed);
    }

    private static ArrayList<Source> newestUnread(AddedSession session) {
        final ArrayList<Source> unread = new ArrayList<>();
        for (Source source : session.sources.values()) if (source.buffer.isEmpty() && !source.ended) unread.add(source);
        Collections.sort(unread, (a, b) -> Integer.compare(b.bound, a.bound));
        return new ArrayList<>(unread.subList(0, Math.min(PARALLEL, unread.size())));
    }

    // MARK: For you: the recommended channels

    private ArrayList<Source> pool;
    private int poolPosition, poolRound;

    /** feed.getForYou: the next batch of posts; `fresh`: the channels are picked anew. */
    public void forYou(boolean fresh, Done done) {
        if (pool != null && !fresh) {
            forYouStep(done);
            return;
        }
        final HashMap<Long, TLRPC.Chat> found = new HashMap<>();
        send(new TLRPC.TL_channels_getChannelRecommendations(), response -> {
            collect(response, found);
            final TLRPC.InputChannel like = pickLiked(found);
            if (like == null) {
                forYouStart(found, response != null, done);
                return;
            }
            // Channels similar to one the user likes, so that every refresh brings different ones.
            final TLRPC.TL_channels_getChannelRecommendations similar = new TLRPC.TL_channels_getChannelRecommendations();
            similar.flags = 1;
            similar.channel = like;
            send(similar, response2 -> {
                collect(response2, found);
                forYouStart(found, response != null || response2 != null, done);
            });
        });
    }

    /** The channels not joined and not hidden. */
    private void collect(TLObject response, HashMap<Long, TLRPC.Chat> found) {
        if (!(response instanceof TLRPC.messages_Chats)) return;
        final HashSet<Long> hidden = new HashSet<>(NewsSettings.getHiddenChannels(account));
        for (TLRPC.Chat chat : ((TLRPC.messages_Chats) response).chats) {
            if (!ChatObject.isChannelAndNotMegaGroup(chat) || !ChatObject.isNotInChat(chat) || chat.restricted || hidden.contains(chat.id)) continue;
            found.put(chat.id, chat);
        }
    }

    /** A channel marked interesting, or a random one: joined or recommended. */
    private TLRPC.InputChannel pickLiked(HashMap<Long, TLRPC.Chat> found) {
        final ArrayList<TLRPC.Chat> liked = new ArrayList<>(), any = new ArrayList<>(found.values());
        for (long id : readLiked()) {
            final TLRPC.Chat chat = controller().getChat(id);
            if (chat != null && !chat.min) liked.add(chat);
        }
        for (TLRPC.Chat chat : joined()) if (!TextUtils.isEmpty(ChatObject.getPublicUsername(chat))) any.add(chat);
        final ArrayList<TLRPC.Chat> from = !liked.isEmpty() && (any.isEmpty() || Utilities.random.nextBoolean()) ? liked : any;
        return from.isEmpty() ? null : MessagesController.getInputChannel(from.get(Utilities.random.nextInt(from.size())));
    }

    private ArrayList<TLRPC.Chat> joined() {
        final ArrayList<TLRPC.Chat> result = new ArrayList<>();
        for (TLRPC.Dialog dialog : new ArrayList<>(controller().getAllDialogs())) {
            if (dialog == null || dialog.id >= 0) continue;
            final TLRPC.Chat chat = controller().getChat(-dialog.id);
            if (ChatObject.isChannelAndNotMegaGroup(chat) && !ChatObject.isNotInChat(chat)) result.add(chat);
        }
        return result;
    }

    private void forYouStart(HashMap<Long, TLRPC.Chat> found, boolean answered, Done done) {
        final ArrayList<TLRPC.Chat> channels = new ArrayList<>(found.values());
        if (channels.isEmpty()) {
            final HashSet<Long> hidden = new HashSet<>(NewsSettings.getHiddenChannels(account));
            for (TLRPC.Chat chat : joined()) if (!hidden.contains(chat.id)) channels.add(chat);
        }
        if (channels.isEmpty() && !answered) {
            done.run(null);
            return;
        }
        Collections.shuffle(channels, Utilities.random);
        pool = new ArrayList<>();
        for (TLRPC.Chat chat : channels) pool.add(new Source(chat, Integer.MAX_VALUE, 0));
        poolPosition = poolRound = 0;
        forYouStep(done);
    }

    /** The best recent post of each of the next channels; over all of them, again with older posts. */
    private void forYouStep(Done done) {
        final ArrayList<Source> batch = new ArrayList<>();
        while (batch.size() < FOR_YOU_CHANNELS) {
            if (poolPosition >= pool.size()) {
                if (!batch.isEmpty() || ++poolRound >= FOR_YOU_ROUNDS) break;
                for (int i = pool.size() - 1; i >= 0; i--) if (pool.get(i).ended) pool.remove(i);
                if (pool.isEmpty()) break;
                poolPosition = 0;
            }
            final Source source = pool.get(poolPosition++);
            if (!source.ended) batch.add(source);
        }
        final TL_feed.ForYouFeed feed = new TL_feed.ForYouFeed();
        if (batch.isEmpty()) {
            done.run(feed);
            return;
        }
        final Peers peers = new Peers();
        loadHistory(batch, peers, () -> {
            final int oldest = ConnectionsManager.getInstance(account).getCurrentTime() - FOR_YOU_MAX_AGE;
            for (Source source : batch) {
                final TL_feed.FeedItem best = pickBest(source.buffer, oldest);
                if (best != null) feed.items.add(best);
                if (best == null || source.bound < oldest) source.ended = true;
                source.buffer.clear();
            }
            if (feed.items.isEmpty()) {
                if (peers.answered) forYouStep(done); // silent channels: the next ones
                else done.run(null);
                return;
            }
            feed.users = peers.users;
            feed.chats = peers.chats;
            Collections.shuffle(feed.items, Utilities.random);
            done.run(feed);
        });
    }

    private static TL_feed.FeedItem pickBest(ArrayList<TLRPC.Message> messages, int oldest) {
        TL_feed.FeedItem best = null;
        int bestViews = -1;
        for (TL_feed.FeedItem item : toItems(messages)) {
            final TLRPC.Message message = item instanceof TL_feed.TL_feedItemMessageGroup
                ? ((TL_feed.TL_feedItemMessageGroup) item).messages.get(0) : ((TL_feed.TL_feedItemMessage) item).message;
            if (message.date < oldest || message.views <= bestViews) continue;
            best = item;
            bestViews = message.views;
        }
        return best;
    }

    /** One item per post: an album's messages are one. */
    private static ArrayList<TL_feed.FeedItem> toItems(ArrayList<TLRPC.Message> messages) {
        final ArrayList<TL_feed.FeedItem> items = new ArrayList<>();
        final HashMap<Long, TL_feed.TL_feedItemMessageGroup> groups = new HashMap<>();
        for (TLRPC.Message message : messages) {
            if (!isPost(message)) continue;
            if (message.grouped_id != 0) {
                TL_feed.TL_feedItemMessageGroup group = groups.get(message.grouped_id);
                if (group == null) {
                    groups.put(message.grouped_id, group = new TL_feed.TL_feedItemMessageGroup());
                    if (group.messages == null) group.messages = new ArrayList<>();
                    items.add(group);
                }
                group.messages.add(message);
            } else {
                final TL_feed.TL_feedItemMessage item = new TL_feed.TL_feedItemMessage();
                item.message = message;
                items.add(item);
            }
        }
        return items;
    }

    // MARK: search

    /** feed.getForYou with a query: the posts of the user's channels. */
    public void search(String query, Done done) {
        final TLRPC.TL_messages_searchGlobal req = new TLRPC.TL_messages_searchGlobal();
        req.broadcasts_only = true;
        req.q = query;
        req.filter = new TLRPC.TL_inputMessagesFilterEmpty();
        req.offset_peer = new TLRPC.TL_inputPeerEmpty();
        req.limit = SEARCH_LIMIT;
        send(req, response -> {
            if (!(response instanceof TLRPC.messages_Messages)) {
                done.run(null);
                return;
            }
            final TLRPC.messages_Messages result = (TLRPC.messages_Messages) response;
            final TL_feed.ForYouFeed feed = new TL_feed.ForYouFeed();
            feed.items = toItems(result.messages);
            feed.users = result.users;
            feed.chats = result.chats;
            done.run(feed);
        });
    }

    // MARK: Interesting

    /** The user wants more like this: For you takes channels similar to it more often. */
    public void like(long dialogId) {
        final ArrayList<Long> liked = readLiked();
        liked.remove((Long) (-dialogId));
        liked.add(0, -dialogId);
        while (liked.size() > LIKED_LIMIT) liked.remove(liked.size() - 1);
        preferences().edit().putString(LIKED_KEY, TextUtils.join(",", liked)).apply();
    }

    private ArrayList<Long> readLiked() {
        return parseIds(preferences().getString(LIKED_KEY, null));
    }

    private SharedPreferences preferences() {
        return MessagesController.getMainSettings(account);
    }

    static ArrayList<Long> parseIds(String value) {
        final ArrayList<Long> ids = new ArrayList<>();
        if (TextUtils.isEmpty(value)) return ids;
        for (String part : value.split(",")) {
            final long id = Utilities.parseLong(part);
            if (id != 0) ids.add(id);
        }
        return ids;
    }
}
