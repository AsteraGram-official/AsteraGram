package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.asteragram.messenger.DeletedMessagesArchive;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EmptyTextProgressView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.List;

/** AsteraGram: shows the local archive of deleted and edited messages. */
public class DeletedMessagesActivity extends BaseFragment {

    private static final int MENU_CLEAR = 1;

    private RecyclerListView listView;
    private EmptyTextProgressView emptyView;
    private ListAdapter adapter;
    private List<DeletedMessagesArchive.Entry> entries = new ArrayList<>();

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.AsteraDeletedArchive));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_CLEAR) {
                    AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                    builder.setTitle(LocaleController.getString(R.string.AsteraDeletedArchive));
                    builder.setMessage(LocaleController.getString(R.string.AsteraDeletedArchiveClearConfirm));
                    builder.setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) -> {
                        DeletedMessagesArchive.clear();
                        reload();
                    });
                    builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                    AlertDialog dialog = builder.create();
                    showDialog(dialog);
                    TextView button = (TextView) dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
                    if (button != null) {
                        button.setTextColor(Theme.getColor(Theme.key_text_RedBold));
                    }
                }
            }
        });

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_CLEAR, R.drawable.msg_delete);

        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        fragmentView = frameLayout;

        emptyView = new EmptyTextProgressView(context);
        emptyView.setText(LocaleController.getString(R.string.AsteraDeletedArchiveEmpty));
        emptyView.showTextView();
        frameLayout.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setVerticalScrollBarEnabled(false);
        listView.setEmptyView(emptyView);
        listView.setAdapter(adapter = new ListAdapter(context));
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= entries.size()) {
                return;
            }
            DeletedMessagesArchive.Entry e = entries.get(position);
            if (e.messageId > 0) {
                presentFragment(ChatActivity.of(e.dialogId, e.messageId));
            } else {
                presentFragment(ChatActivity.of(e.dialogId));
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        reload();
        return fragmentView;
    }

    private void reload() {
        entries = new ArrayList<>(DeletedMessagesArchive.getEntries());
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        private ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @Override
        public int getItemCount() {
            return entries.size();
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            EntryCell cell = new EntryCell(context);
            cell.setLayoutParams(new RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(cell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (position >= 0 && position < entries.size()) {
                ((EntryCell) holder.itemView).bind(entries.get(position));
            }
        }
    }

    private static class EntryCell extends FrameLayout {
        private final TextView headerView;
        private final TextView textView;

        EntryCell(Context context) {
            super(context);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));

            LinearLayout column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            addView(column, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP));

            headerView = new TextView(context);
            headerView.setTextSize(14);
            headerView.setTypeface(AndroidUtilities.bold());
            headerView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            headerView.setMaxLines(1);
            headerView.setEllipsize(TextUtils.TruncateAt.END);
            column.addView(headerView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            textView = new TextView(context);
            textView.setTextSize(15);
            textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            textView.setMaxLines(6);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            column.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
        }

        void bind(DeletedMessagesArchive.Entry e) {
            String name = TextUtils.isEmpty(e.senderName) ? "" : e.senderName;
            String chat = TextUtils.isEmpty(e.dialogTitle) ? "" : (" · " + e.dialogTitle);
            String kind = e.kind == DeletedMessagesArchive.KIND_EDITED
                    ? LocaleController.getString(R.string.AsteraArchiveEdited)
                    : LocaleController.getString(R.string.AsteraArchiveDeleted);
            String time = LocaleController.formatDateTime(e.messageDate / 1000L, true);
            headerView.setText(name + chat + "  (" + kind + ", " + time + ")");
            textView.setText(e.text);
        }
    }
}
