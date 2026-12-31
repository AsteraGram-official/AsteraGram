package com.asteragram.messenger.deleted;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.asteragram.messenger.DeletedMessagesArchive;
import com.asteragram.messenger.ExteraConfig;
import com.asteragram.messenger.style.AsteraUserStyle;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/** AsteraGram: one message of the archive. The glass card under it comes from the list. */
@SuppressLint("ViewConstructor")
public class DeletedEntryCell extends LinearLayout {

    private final Theme.ResourcesProvider resourcesProvider;
    private final BackupImageView avatarView;
    private final TextView nameView, chatView, textView, markView;
    private long senderId;

    public DeletedEntryCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(HORIZONTAL);
        setPadding(dp(14), dp(12), dp(16), dp(12));

        avatarView = new BackupImageView(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                AsteraUserStyle.drawFrame(canvas, senderId, getImageReceiver());
            }
        };
        avatarView.setRoundRadius(ExteraConfig.getAvatarCorners(42));
        addView(avatarView, LayoutHelper.createLinear(42, 42, Gravity.TOP, 0, 0, 12, 0));

        final LinearLayout column = new LinearLayout(context);
        column.setOrientation(VERTICAL);
        addView(column, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        nameView = line(context, 15, 1);
        nameView.setTypeface(AndroidUtilities.bold());
        column.addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        chatView = line(context, 13, 1);
        column.addView(chatView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
        textView = line(context, 15, 6);
        column.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 5, 0, 0));
        markView = line(context, 12, 1);
        markView.setGravity(Gravity.RIGHT);
        column.addView(markView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
    }

    private static TextView line(Context context, int size, int lines) {
        final TextView view = new TextView(context);
        view.setTextSize(size);
        view.setMaxLines(lines);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    public void bind(DeletedMessagesArchive.Entry entry) {
        senderId = entry.senderId;
        final MessagesController controller = MessagesController.getInstance(entry.account);
        final TLObject peer = entry.senderId > 0 ? controller.getUser(entry.senderId) : controller.getChat(-entry.senderId);
        final AvatarDrawable avatar = new AvatarDrawable();
        if (peer instanceof TLRPC.User) {
            avatar.setInfo(entry.account, (TLRPC.User) peer);
        } else if (peer instanceof TLRPC.Chat) {
            avatar.setInfo(entry.account, (TLRPC.Chat) peer);
        } else {
            avatar.setInfo(entry.senderId, entry.senderName, null);
        }
        avatarView.setForUserOrChat(peer, avatar);

        final boolean withoutName = TextUtils.isEmpty(entry.senderName);
        nameView.setText(Emoji.replaceEmoji(withoutName ? entry.dialogTitle : entry.senderName, nameView.getPaint().getFontMetricsInt(), false));
        final boolean withChat = !withoutName && !TextUtils.isEmpty(entry.dialogTitle) && !entry.dialogTitle.equals(entry.senderName);
        chatView.setVisibility(withChat ? View.VISIBLE : View.GONE);
        chatView.setText(withChat ? Emoji.replaceEmoji(entry.dialogTitle, chatView.getPaint().getFontMetricsInt(), false) : "");
        textView.setText(entry.text == null ? "" : Emoji.replaceEmoji(entry.text, textView.getPaint().getFontMetricsInt(), false));
        final String time = LocaleController.formatDateTime(entry.messageDate / 1000L, true);
        markView.setText(entry.kind == DeletedMessagesArchive.KIND_EDITED ? LocaleController.getString(R.string.AsteraArchiveEdited) + " " + time : DeletedMark.before(time));

        final int color = AsteraUserStyle.getNameColor(entry.senderId, resourcesProvider);
        nameView.setTextColor(color != 0 ? color : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        chatView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
        markView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
    }

    public static class Factory extends UItem.UItemFactory<DeletedEntryCell> {
        static {
            setup(new Factory());
        }

        @Override
        public DeletedEntryCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new DeletedEntryCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            ((DeletedEntryCell) view).bind((DeletedMessagesArchive.Entry) item.object);
        }

        @Override
        public boolean equals(UItem a, UItem b) {
            return a.object == b.object;
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return a.object == b.object;
        }

        public static UItem of(DeletedMessagesArchive.Entry entry) {
            final UItem item = UItem.ofFactory(Factory.class);
            item.object = entry;
            return item;
        }
    }
}
