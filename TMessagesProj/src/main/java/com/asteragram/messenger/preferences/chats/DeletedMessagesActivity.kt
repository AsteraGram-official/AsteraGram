package com.asteragram.messenger.preferences.chats

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.asteragram.messenger.DeletedMessagesArchive
import com.asteragram.messenger.deleted.DeletedEntryCell
import com.asteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** AsteraGram: the archive of deleted and edited messages, each message is a glass card. */
class DeletedMessagesActivity : BasePreferencesActivity() {

    private lateinit var emptyText: TextView

    override fun getTitle(): String = getString(R.string.AsteraDeletedArchive)

    override fun createView(context: Context): View {
        emptyText = TextView(context).apply {
            text = getString(R.string.AsteraDeletedArchiveEmpty)
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText))
            setPadding(dp(32f), dp(120f), dp(32f), dp(32f))
        }
        val view = super.createView(context)
        listView.setSections(dp(12f), dp(18f).toFloat(), false)
        actionBar.menu.apply {
            addItem(MENU_LOOK, R.drawable.msg_customize).contentDescription = getString(R.string.AsteraDeletedLook)
            addItem(MENU_CLEAR, R.drawable.msg_delete).contentDescription = getString(R.string.Delete)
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
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val entries = DeletedMessagesArchive.getEntries().toList()
        if (entries.isEmpty()) {
            items.add(UItem.asCustomShadow(emptyText, LayoutHelper.WRAP_CONTENT))
            return
        }
        for (entry in entries) {
            items.add(DeletedEntryCell.Factory.of(entry))
            // ends the card, so every message has its own
            items.add(UItem.asShadow())
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val entry = item.`object` as? DeletedMessagesArchive.Entry ?: return
        presentFragment(if (entry.messageId > 0) ChatActivity.of(entry.dialogId, entry.messageId) else ChatActivity.of(entry.dialogId))
    }

    private fun askClear() {
        val dialog = AlertDialog.Builder(context, resourceProvider)
            .setTitle(getString(R.string.AsteraDeletedArchive))
            .setMessage(getString(R.string.AsteraDeletedArchiveClearConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _, _ ->
                DeletedMessagesArchive.clear()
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
    }
}
