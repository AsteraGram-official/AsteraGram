package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.DialogCell;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.Forum.ForumUtilities;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.UUID;

/** Device-local collections of archived chats. Never changes Telegram's folder IDs. */
public final class ArchiveFoldersActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private static final int ARCHIVE = 1;
    private static final int LIST = 0, VIEW = 1, EDIT = 2;
    private static final int ADD = 1, SAVE = 2, EDIT_FOLDER = 3, DELETE_FOLDER = 4;
    private static final int FOLDER_ROW = 0, CHAT_ROW = 1, LOAD_ROW = 2;
    private static final int MAX_NAME_LENGTH = 32;

    private final long owner;
    private final int mode;
    private final String folderId;
    private final LinkedHashSet<Long> selection = new LinkedHashSet<>();
    private final ArrayList<Folder> folders = new ArrayList<>();
    private final ArrayList<TLRPC.Dialog> chats = new ArrayList<>();
    private EditTextBoldCursor nameInput;
    private TextView emptyText;
    private ArchiveAdapter adapter;
    private boolean requestMore;
    private String search = "";
    private java.util.function.Consumer<String> afterSave;

    static final class Folder {
        final String id;
        final String name;
        final LinkedHashSet<Long> chats;

        Folder(String id, String name, LinkedHashSet<Long> chats) {
            this.id = id;
            this.name = name;
            this.chats = chats;
        }
    }

    static ArchiveFoldersActivity create(int account, long owner) {
        return new ArchiveFoldersActivity(account, owner, EDIT, null);
    }

    static void chooseForDialogs(DialogsActivity host, ArrayList<Long> ids) {
        final int account = host.getCurrentAccount();
        final long owner = host.getUserConfig().getClientUserId();
        if (host.getParentActivity() == null || owner <= 0) return;
        final LinkedHashSet<Long> archived = new LinkedHashSet<>();
        for (Long id : ids) {
            final TLRPC.Dialog dialog = host.getMessagesController().getDialog(id);
            if (dialog != null && dialog.folder_id == ARCHIVE && !(dialog instanceof TLRPC.TL_dialogFolder)) {
                archived.add(id);
            }
        }
        if (archived.isEmpty()) return;
        final ArrayList<Folder> existing = read(owner);
        final CharSequence[] names = new CharSequence[existing.size() + 1];
        for (int i = 0; i < existing.size(); i++) names[i] = existing.get(i).name;
        names[existing.size()] = getString(R.string.AstArchiveFolderCreate);
        host.showDialog(new AlertDialog.Builder(host.getParentActivity(), host.getResourceProvider())
                .setTitle(getString(R.string.AstArchiveFolders))
                .setItems(names, (dialog, index) -> {
                    if (host.getUserConfig().getClientUserId() != owner) return;
                    final String folderId = index == existing.size() ? null : existing.get(index).id;
                    final ArchiveFoldersActivity editor = new ArchiveFoldersActivity(account, owner, EDIT, folderId);
                    editor.selection.addAll(archived);
                    host.presentFragment(editor);
                })
                .setNegativeButton(getString(R.string.Cancel), null).create());
    }

    static ArchiveFoldersActivity edit(int account, long owner, String folderId, java.util.function.Consumer<String> afterSave) {
        ArchiveFoldersActivity editor = new ArchiveFoldersActivity(account, owner, EDIT, folderId);
        editor.afterSave = afterSave;
        return editor;
    }

    static boolean removeChats(long owner, String folderId, ArrayList<Long> chats) {
        if (owner == 0) return false;
        ArrayList<Folder> data = read(owner);
        for (int i = 0; i < data.size(); i++) {
            Folder old = data.get(i);
            if (!old.id.equals(folderId)) continue;
            LinkedHashSet<Long> remaining = new LinkedHashSet<>(old.chats);
            if (!remaining.removeAll(chats) || remaining.isEmpty()) return false;
            data.set(i, new Folder(old.id, old.name, remaining));
            return write(owner, data);
        }
        return false;
    }

    static boolean delete(long owner, String id) {
        if (owner == 0) return false;
        ArrayList<Folder> data = read(owner);
        return data.removeIf(folder -> folder.id.equals(id)) && write(owner, data);
    }

    static ArchiveFoldersActivity list(int account, long owner) {
        return new ArchiveFoldersActivity(account, owner, LIST, null);
    }

    private ArchiveFoldersActivity(int account, long owner, int mode, String folderId) {
        setCurrentAccount(account);
        this.owner = owner;
        this.mode = mode;
        this.folderId = folderId;
    }

    private ArchiveFoldersActivity screen(int mode, String id) {
        return new ArchiveFoldersActivity(currentAccount, owner, mode, id);
    }

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("asteragram_archive_folders", Context.MODE_PRIVATE);
    }

    private static String key(long owner) {
        return "folders_" + owner;
    }

    static ArrayList<Folder> read(long owner) {
        ArrayList<Folder> result = new ArrayList<>();
        if (owner == 0) {
            return result;
        }
        try {
            JSONArray array = new JSONArray(preferences().getString(key(owner), "[]"));
            for (int i = 0; i < array.length(); ++i) {
                JSONObject item = array.getJSONObject(i);
                JSONArray dialogs = item.getJSONArray("chats");
                LinkedHashSet<Long> ids = new LinkedHashSet<>();
                for (int j = 0; j < dialogs.length(); ++j) {
                    // Strings keep exact 64-bit chat IDs through JSON.
                    ids.add(Long.parseLong(dialogs.getString(j)));
                }
                result.add(new Folder(item.getString("id"), item.getString("name"), ids));
            }
        } catch (JSONException | NumberFormatException e) {
            FileLog.e(e);
        }
        return result;
    }

    static boolean hasFolders(long owner) {
        return !read(owner).isEmpty();
    }

    private static boolean write(long owner, ArrayList<Folder> data) {
        try {
            JSONArray array = new JSONArray();
            for (Folder folder : data) {
                JSONObject item = new JSONObject();
                item.put("id", folder.id);
                item.put("name", folder.name);
                JSONArray dialogs = new JSONArray();
                for (long did : folder.chats) {
                    dialogs.put(Long.toString(did));
                }
                item.put("chats", dialogs);
                array.put(item);
            }
            preferences().edit().putString(key(owner), array.toString()).apply();
            return true;
        } catch (JSONException e) {
            FileLog.e(e);
            return false;
        }
    }

    private static Folder find(ArrayList<Folder> folders, String id) {
        for (Folder folder : folders) {
            if (folder.id.equals(id)) {
                return folder;
            }
        }
        return null;
    }

    private boolean isOwnerActive() {
        return owner != 0 && getUserConfig().getClientUserId() == owner;
    }

    @Override
    public boolean onFragmentCreate() {
        if (!isOwnerActive()) {
            return false;
        }
        Folder folder = find(read(owner), folderId);
        if (folderId != null && folder == null) {
            return false;
        }
        if (mode == EDIT && folder != null) {
            selection.addAll(folder.chats);
        }
        if (mode != LIST) {
            getNotificationCenter().addObserver(this, NotificationCenter.dialogsNeedReload);
        }
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        if (mode != LIST) {
            getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
        }
        super.onFragmentDestroy();
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    close();
                } else if (id == ADD) {
                    presentFragment(screen(EDIT, null));
                } else if (id == SAVE) {
                    save();
                } else if (id == EDIT_FOLDER) {
                    presentFragment(screen(EDIT, folderId));
                } else if (id == DELETE_FOLDER) {
                    confirmDelete();
                }
            }
        });
        search = "";
        if (mode != LIST) {
            var searchItem = simpleActionBar.createMenu().addItem(5, R.drawable.msg_search);
            searchItem.setIsSearchField(true);
            searchItem.setSearchFieldHint(getString(R.string.Search));
            searchItem.setContentDescription(getString(R.string.Search));
            searchItem.setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                @Override
                public void onTextChanged(EditText editText) {
                    search = normalize(editText.getText().toString().trim());
                    if (adapter != null) {
                        refresh();
                    }
                }

                @Override
                public void onSearchCollapse() {
                    search = "";
                    if (adapter != null) {
                        refresh();
                    }
                }
            });
        }
        if (mode == LIST) {
            simpleActionBar.createMenu().addItem(ADD, R.drawable.msg_addfolder).setContentDescription(getString(R.string.AstArchiveFolderCreate));
        } else if (mode == EDIT) {
            simpleActionBar.createDoneButton(SAVE, getString(R.string.Done)).setActive(true, false);
        } else {
            var menu = simpleActionBar.createMenu().addItem(0, R.drawable.ic_ab_other);
            menu.addSubItem(EDIT_FOLDER, R.drawable.msg_edit, getString(R.string.AstArchiveFolderEdit));
            menu.addSubItem(DELETE_FOLDER, R.drawable.msg_delete, getString(R.string.AstArchiveFolderDelete));
        }

        LinearLayout root = new LinearLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int statusTop = simpleActionBar.getOccupyStatusBar()
                        ? Math.max(mSystemInsets.top, AndroidUtilities.statusBarHeight) : mSystemInsets.top;
                setPadding(mSystemInsets.left,
                        statusTop + ActionBar.getCurrentActionBarHeight() + simpleActionBar.getExtraHeight() + dp(8),
                        mSystemInsets.right, mSystemInsets.bottom);
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFocusableInTouchMode(true);
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        fragmentView = root;

        if (mode == EDIT) {
            nameInput = new EditTextBoldCursor(context);
            nameInput.setSingleLine(true);
            nameInput.setTextSize(17);
            nameInput.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
            nameInput.setHint(getString(R.string.AstArchiveFolderName));
            nameInput.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
            nameInput.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            nameInput.setCursorColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            nameInput.setPadding(dp(20), 0, dp(20), 0);
            nameInput.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
            nameInput.setFilters(new InputFilter[] { new InputFilter.LengthFilter(MAX_NAME_LENGTH) });
            nameInput.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            nameInput.setOnEditorActionListener((view, id, event) -> {
                if (id == EditorInfo.IME_ACTION_DONE) {
                    AndroidUtilities.hideKeyboard(nameInput);
                    return true;
                }
                return false;
            });
            final Folder folder = find(read(owner), folderId);
            if (folder != null) {
                nameInput.setText(folder.name);
            }
            root.addView(nameInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
            HeaderCell header = new HeaderCell(context, getResourceProvider());
            header.setText(getString(R.string.AstArchiveFolderPick));
            root.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        RecyclerListView list = new RecyclerListView(context, getResourceProvider());
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setVerticalScrollBarEnabled(false);
        list.setItemAnimator(null);
        list.setAdapter(adapter = new ArchiveAdapter());
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        emptyText = new TextView(context);
        emptyText.setTextSize(15);
        emptyText.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(24), dp(12), dp(24), dp(12));
        root.addView(emptyText, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        list.setEmptyView(emptyText);
        list.setOnItemClickListener((view, position) -> {
            if (!isOwnerActive() || position < 0 || position >= adapter.getItemCount()) {
                return;
            }
            if (mode == LIST) {
                presentFragment(screen(VIEW, folders.get(position).id));
            } else if (position == chats.size()) {
                loadPage();
            } else {
                TLRPC.Dialog dialog = chats.get(position);
                if (mode == EDIT) {
                    if (!selection.remove(dialog.id)) {
                        selection.add(dialog.id);
                    }
                    ((DialogCell) view).setChecked(selection.contains(dialog.id), true);
                    if (!simpleActionBar.isSearchFieldVisible()) {
                        AndroidUtilities.hideKeyboard(nameInput);
                    }
                } else {
                    openChat(dialog);
                }
            }
        });
        refresh();
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) {
            refresh();
            // The archive may not have been loaded yet after a cold start.
            if (mode != LIST && chats.isEmpty() && !requestMore) {
                loadPage();
            }
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (simpleActionBar != null && simpleActionBar.isSearchFieldVisible()) {
            if (invoked) {
                simpleActionBar.closeSearchField();
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private void close() {
        if (nameInput != null) {
            AndroidUtilities.hideKeyboard(nameInput);
        }
        finishFragment();
    }

    private boolean canLoadMore() {
        return !getMessagesController().isDialogsEndReached(ARCHIVE) || !getMessagesController().isServerDialogsEndReached(ARCHIVE);
    }

    private void loadPage() {
        if (!isOwnerActive() || !canLoadMore() || getMessagesController().isLoadingDialogs(ARCHIVE)) {
            return;
        }
        requestMore = true;
        getMessagesController().loadDialogs(ARCHIVE, -1, 100, !getMessagesController().isDialogsEndReached(ARCHIVE));
        refresh();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (account == currentAccount && id == NotificationCenter.dialogsNeedReload && adapter != null) {
            refresh();
        }
    }

    private void refresh() {
        if (!isOwnerActive()) {
            close();
            return;
        }
        folders.clear();
        folders.addAll(read(owner));
        Folder current = find(folders, folderId);
        chats.clear();
        if (mode != LIST) {
            for (TLRPC.Dialog dialog : getMessagesController().getDialogs(ARCHIVE)) {
                if (!(dialog instanceof TLRPC.TL_dialogFolder) && (mode == EDIT || current != null && current.chats.contains(dialog.id)) && matchesSearch(dialog.id)) {
                    chats.add(dialog);
                }
            }
        }
        if (mode == LIST) {
            simpleActionBar.setTitle(getString(R.string.AstArchiveFolders));
        } else if (mode == EDIT) {
            simpleActionBar.setTitle(getString(folderId == null ? R.string.AstArchiveFolderCreate : R.string.AstArchiveFolderEdit));
        } else {
            simpleActionBar.setTitle(current == null ? getString(R.string.AstArchiveFolders) : current.name);
        }
        emptyText.setText(getString(!search.isEmpty() ? R.string.NoResult : mode == LIST ? R.string.AstArchiveFoldersEmpty
                : mode == EDIT ? R.string.AstArchiveNoChats : R.string.AstArchiveFolderNoChats));
        adapter.notifyDataSetChanged();
    }

    private static String normalize(String text) {
        return LocaleController.getInstance().getTranslitString(text.toLowerCase(Locale.ROOT));
    }

    private boolean matchesSearch(long did) {
        if (search.isEmpty()) {
            return true;
        }
        String title;
        if (DialogObject.isEncryptedDialog(did)) {
            TLRPC.EncryptedChat encrypted = getMessagesController().getEncryptedChat(DialogObject.getEncryptedChatId(did));
            title = encrypted == null ? "" : DialogObject.getName(currentAccount, encrypted.user_id);
        } else if (did == owner) {
            title = getString(R.string.SavedMessages);
        } else {
            title = DialogObject.getName(currentAccount, did);
        }
        return normalize(title).contains(search);
    }

    private void save() {
        if (!isOwnerActive() || nameInput == null || getParentActivity() == null) {
            return;
        }
        String name = nameInput.getText().toString().trim();
        if (TextUtils.isEmpty(name)) {
            nameInput.requestFocus();
            nameInput.setError(getString(R.string.AstArchiveFolderNameRequired));
            return;
        }
        boolean hasArchived = false;
        LinkedHashSet<Long> valid = new LinkedHashSet<>(selection);
        // Keep unloaded members when editing; exclude known unarchived chats.
        valid.removeIf(did -> {
            TLRPC.Dialog dialog = getMessagesController().getDialog(did);
            return dialog != null && dialog.folder_id != ARCHIVE;
        });
        for (TLRPC.Dialog dialog : getMessagesController().getDialogs(ARCHIVE)) {
            if (!(dialog instanceof TLRPC.TL_dialogFolder) && valid.contains(dialog.id)) {
                hasArchived = true;
                break;
            }
        }
        if (!hasArchived) {
            showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                    .setMessage(getString(R.string.AstArchiveFolderPickRequired))
                    .setPositiveButton(getString(R.string.OK), null).create());
            return;
        }
        ArrayList<Folder> saved = read(owner);
        if (folderId == null) {
            String id = UUID.randomUUID().toString();
            saved.add(new Folder(id, name, valid));
            if (!write(owner, saved)) return;
            if (afterSave != null) {
                afterSave.accept(id);
                close();
                return;
            }
            simpleActionBar.closeSearchField();
            AndroidUtilities.hideKeyboard(nameInput);
            presentFragment(screen(VIEW, id), true);
        } else {
            for (int i = 0; i < saved.size(); ++i) {
                if (saved.get(i).id.equals(folderId)) {
                    saved.set(i, new Folder(folderId, name, valid));
                    if (!write(owner, saved)) return;
                    if (afterSave != null) afterSave.accept(folderId);
                    break;
                }
            }
            close();
        }
    }

    private void confirmDelete() {
        if (getParentActivity() == null) {
            return;
        }
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.AstArchiveFolderDelete))
                .setMessage(getString(R.string.AstArchiveFolderDeleteConfirm))
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.Delete), (dialog, button) -> {
                    if (isOwnerActive()) {
                        ArrayList<Folder> saved = read(owner);
                        saved.removeIf(folder -> folder.id.equals(folderId));
                        write(owner, saved);
                        finishFragment();
                    }
                }).create());
    }

    private void openChat(TLRPC.Dialog shown) {
        long id = shown.id;
        TLRPC.Dialog dialog = getMessagesController().getDialog(id);
        if (dialog == null || dialog.folder_id != ARCHIVE) {
            refresh();
            return;
        }
        Bundle args = new Bundle();
        args.putInt("dialog_folder_id", ARCHIVE);
        TLRPC.Chat chat = null;
        if (DialogObject.isEncryptedDialog(id)) {
            args.putInt("enc_id", DialogObject.getEncryptedChatId(id));
        } else if (DialogObject.isUserDialog(id)) {
            args.putLong("user_id", id);
        } else if (DialogObject.isChatDialog(id)) {
            args.putLong("chat_id", -id);
            chat = getMessagesController().getChat(-id);
        } else {
            return;
        }
        if (!getMessagesController().checkCanOpenChat(args, this)) {
            return;
        }
        BaseFragment target;
        if (chat != null && chat.monoforum) {
            args.putInt("chatMode", ChatActivity.MODE_SUGGESTIONS);
            args.putBoolean("isSubscriberSuggestions", !ChatObject.canManageMonoForum(currentAccount, chat));
            target = new ChatActivity(args);
        } else if (chat != null && chat.forum && ChatObject.areTabsEnabled(chat)) {
            ChatActivity activity = new ChatActivity(args);
            activity.setCurrentAccount(currentAccount);
            ForumUtilities.applyTopic(activity, MessagesStorage.TopicKey.of(-chat.id, getMessagesController().getForumLastTopicId(chat.id)));
            target = activity;
        } else if (chat != null && chat.forum && !dialog.view_forum_as_messages) {
            target = new TopicsFragment(args);
        } else if (chat != null && ChatObject.isCommunity(chat)) {
            Bundle community = new Bundle();
            community.putLong("community_id", chat.id);
            target = new DialogsActivity(community);
        } else {
            target = new ChatActivity(args);
        }
        target.setCurrentAccount(currentAccount);
        presentFragment(target);
    }

    private final class ArchiveAdapter extends RecyclerListView.SelectionAdapter {
        @Override
        public int getItemCount() {
            return mode == LIST ? folders.size() : chats.size() + (canLoadMore() ? 1 : 0);
        }

        @Override
        public int getItemViewType(int position) {
            if (mode == LIST) {
                return FOLDER_ROW;
            }
            return position < chats.size() ? CHAT_ROW : LOAD_ROW;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            Context context = parent.getContext();
            View cell;
            if (type == CHAT_ROW) {
                DialogCell dialog = new DialogCell(null, context, mode == EDIT, false, currentAccount, getResourceProvider());
                dialog.isDialogCell = true;
                dialog.drawArchive = false;
                cell = dialog;
            } else {
                cell = new TextCell(context, getResourceProvider());
            }
            cell.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(cell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case FOLDER_ROW:
                    ((TextCell) holder.itemView).setTextAndIcon(folders.get(position).name, R.drawable.msg_folders, position < getItemCount() - 1);
                    break;
                case CHAT_ROW:
                    DialogCell cell = (DialogCell) holder.itemView;
                    TLRPC.Dialog dialog = chats.get(position);
                    cell.useSeparator = position < getItemCount() - 1;
                    cell.setDialog(dialog, 0, ARCHIVE);
                    if (mode == EDIT) {
                        cell.setChecked(selection.contains(dialog.id), false);
                    }
                    break;
                default:
                    ((TextCell) holder.itemView).setText(getString(R.string.AstArchiveLoadMore), false);
                    break;
            }
        }
    }
}
