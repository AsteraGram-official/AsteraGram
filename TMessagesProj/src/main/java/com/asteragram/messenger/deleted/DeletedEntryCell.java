package com.asteragram.messenger.deleted;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.asteragram.messenger.DeletedMessagesArchive;
import com.asteragram.messenger.ExteraConfig;
import com.asteragram.messenger.preferences.home.HomeColors;
import com.asteragram.messenger.preferences.home.PageIcon;
import com.asteragram.messenger.preferences.home.PageTint;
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
    private final TextView nameView, chatView, textView, timeView;
    private final Tag tag;
    private long senderId;

    public DeletedEntryCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(HORIZONTAL);
        setPadding(dp(15), dp(13), dp(15), dp(13));

        avatarView = new BackupImageView(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                AsteraUserStyle.drawFrame(canvas, senderId, getImageReceiver());
            }
        };
        avatarView.setRoundRadius(ExteraConfig.getAvatarCorners(46));
        addView(avatarView, LayoutHelper.createLinear(46, 46, Gravity.TOP, 0, 0, 13, 0));

        final LinearLayout column = new LinearLayout(context);
        column.setOrientation(VERTICAL);
        addView(column, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final LinearLayout top = new LinearLayout(context);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        nameView = line(context, 16, 1);
        nameView.setTypeface(AndroidUtilities.bold());
        top.addView(nameView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        timeView = line(context, 13, 1);
        top.addView(timeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 10, 0, 0, 0));
        column.addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        chatView = line(context, 13, 1);
        column.addView(chatView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        textView = line(context, 15, 6);
        column.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 5, 0, 0));
        tag = new Tag(context);
        column.addView(tag, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 24, 0, 5, 0, 0));
    }

    /** What happened to the message: an icon and a word of a bright color. */
    private static final class Tag extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private PageIcon icon = PageIcon.BIN;
        private String word = "";

        Tag(Context context) {
            super(context);
        }

        void set(PageIcon icon, String word, int color) {
            this.icon = icon;
            this.word = word;
            paint.setColor(color);
            text.setColor(color);
            setContentDescription(word);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final boolean mirror = LocaleController.isRTL;
            final float size = dpf2(17), y = getHeight() / 2f;
            icon.draw(canvas, mirror ? getWidth() - size / 2f : size / 2f, y, size, paint);
            text.setTypeface(AndroidUtilities.bold());
            text.setTextSize(dpf2(13));
            final float width = text.measureText(word);
            canvas.drawText(word, mirror ? getWidth() - size - dpf2(6) - width : size + dpf2(6), y - (text.ascent() + text.descent()) / 2f, text);
        }
    }

    private static TextView line(Context context, int size, int lines) {
        final TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setTypeface(AndroidUtilities.regular());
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
        timeView.setText(LocaleController.stringForMessageListDate(entry.messageDate / 1000L));
        final boolean edited = entry.kind == DeletedMessagesArchive.KIND_EDITED;
        final HomeColors colors = new HomeColors(resourcesProvider, PageTint.DELETED);
        tag.set(edited ? PageIcon.PEN : PageIcon.BIN, LocaleController.getString(edited ? R.string.AsteraEditedTag : R.string.AsteraDeletedTag),
            colors.readable(edited ? 0xFFFF8A00 : 0xFFFF3B30, .1f));

        final int color = AsteraUserStyle.getNameColor(entry.senderId, resourcesProvider);
        nameView.setTextColor(color != 0 ? color : colors.ink);
        textView.setTextColor(colors.ink);
        chatView.setTextColor(colors.sub);
        timeView.setTextColor(colors.sub);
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
