package com.asteragram.messenger.preferences.chats

import android.content.Context
import android.view.View
import com.asteragram.messenger.DeletedMessagesArchive
import com.asteragram.messenger.deleted.DeletedEntryCell
import com.asteragram.messenger.deletedArchiveEnabled
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.DeletedScenes
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageRow
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.RowLook
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** AsteraGram: the archive of deleted and edited messages, each message is a glass card. */
class DeletedMessagesActivity : BasePreferencesActivity() {

    private lateinit var scene: DeletedScenes.Archive
    private var clearItem: ActionBarMenuItem? = null

    override fun getTitle(): String = getString(R.string.AsteraDeletedArchive)

    override val pageTint get() = PageTint.DELETED

    override fun createView(context: Context): View {
        scene = DeletedScenes.Archive(context)
        scene.setColors(pageColors)
        val view = super.createView(context)
        actionBar.menu.apply {
            addItem(MENU_LOOK, R.drawable.msg_customize).contentDescription = getString(R.string.AsteraDeletedLook)
            clearItem = addItem(MENU_CLEAR, R.drawable.msg_delete).apply { contentDescription = getString(R.string.Delete) }
        }
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                when (id) {
                    -1 -> finishFragment()
                    MENU_LOOK -> presentFragment(DeletedMessagesLookActivity())
                    MENU_CLEAR -> askClear()
                }
            }
        })
        listView.adapter?.update(false)
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustomShadow(SCENE, scene).setChecked(true))
        items.add(PageRow.Factory.of(KEEP, RowLook(RowLook.SWITCH).icon(PageIcon.ARCHIVE), getString(R.string.AsteraDeletedArchiveTitle), getString(R.string.AsteraDeletedKeepInfo), null).setChecked(deletedArchiveEnabled))
        val entries = DeletedMessagesArchive.copyEntries(currentAccount)
        clearItem?.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
        items.add(PageText.Factory.gap())
        if (entries.isEmpty()) {
            items.add(PageRow.Factory.of(EMPTY, RowLook(RowLook.PLAIN).icon(PageIcon.BIN), getString(R.string.AsteraDeletedEmptyTitle), getString(R.string.AsteraDeletedEmptyInfo), null))
        }
        for (entry in entries) {
            items.add(DeletedEntryCell.Factory.of(entry))
            // ends the card, so every message has its own
            items.add(PageText.Factory.gap())
        }
        items.add(PageText.Factory.gap(24))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == KEEP) {
            deletedArchiveEnabled = !deletedArchiveEnabled
            listView.adapter?.update(true)
            return
        }
        val entry = item.`object` as? DeletedMessagesArchive.Entry ?: return
        presentFragment(if (entry.messageId > 0) ChatActivity.of(entry.dialogId, entry.messageId) else ChatActivity.of(entry.dialogId))
    }

    private fun askClear() {
        val dialog = AlertDialog.Builder(context ?: return, resourceProvider)
            .setTitle(getString(R.string.AsteraDeletedArchive))
            .setMessage(getString(R.string.AsteraDeletedArchiveClearConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _, _ ->
                DeletedMessagesArchive.clear(currentAccount)
                listView.adapter?.update(true)
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
        dialog.redPositive()
    }

    private companion object {
        const val MENU_LOOK = 1
        const val MENU_CLEAR = 2
        const val SCENE = 11
        const val KEEP = 12
        const val EMPTY = 13
    }
}
