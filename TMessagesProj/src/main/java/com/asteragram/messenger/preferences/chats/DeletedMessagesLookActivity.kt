package com.asteragram.messenger.preferences.chats

import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import com.asteragram.messenger.deleted.DeletedMark
import com.asteragram.messenger.deleted.KeptMessages
import com.asteragram.messenger.deletedInChat
import com.asteragram.messenger.deletedMarkColor
import com.asteragram.messenger.deletedMarkIcon
import com.asteragram.messenger.deletedMarkText
import com.asteragram.messenger.deletedOpacity
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.chats.components.MessagesPreviewCell
import com.asteragram.messenger.style.AsteraPickRow
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** AsteraGram: how deleted messages look in their chats, with a live example on top. */
class DeletedMessagesLookActivity : BasePreferencesActivity() {

    private enum class Item {
        SHOW, TEXT, RESET, CLEAR
    }

    private lateinit var preview: MessagesPreviewCell
    private lateinit var iconRow: AsteraPickRow
    private lateinit var colorRow: AsteraPickRow

    override fun getTitle(): String = getString(R.string.AsteraDeletedLook)

    override fun createView(context: Context): View {
        preview = MessagesPreviewCell(context, parentLayout, MessagesPreviewCell.TYPE_DELETED)
        iconRow = AsteraPickRow.icons(context, DeletedMark.getIcons(), deletedMarkIcon, resourceProvider) {
            deletedMarkIcon = it
            preview.refreshMessages()
        }
        colorRow = AsteraPickRow.colors(context, deletedMarkColor, resourceProvider) {
            deletedMarkColor = it
            preview.refreshMessages()
        }
        val view = super.createView(context)
        listView.setSections(dp(12f), dp(18f).toFloat(), false)
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustom(preview, LayoutHelper.WRAP_CONTENT))
        items.add(UItem.asShadow())
        items.add(uCheck(Item.SHOW, getString(R.string.AsteraDeletedInChat), deletedInChat,
            subtext = getString(R.string.AsteraDeletedInChatSummary), linkAlias = "deletedInChat").showDivider(false))
        items.add(UItem.asShadow())
        items.add(UItem.asHeader(getString(R.string.AsteraDeletedOpacity)))
        items.add(UItem.asIntSlideView(1, 0, 100 - deletedOpacity.coerceIn(10, 100), 90, { "$it%" }) {
            deletedOpacity = 100 - it
            preview.refreshMessages()
        })
        items.add(UItem.asShadow())
        items.add(uButton(Item.TEXT, getString(R.string.AsteraDeletedMarkText), value = DeletedMark.getText(), showDivider = false, linkAlias = "deletedMarkText"))
        items.add(UItem.asShadow())
        items.add(UItem.asHeader(getString(R.string.AsteraDeletedMarkIcon)))
        items.add(UItem.asCustom(iconRow, LayoutHelper.WRAP_CONTENT))
        items.add(UItem.asShadow())
        items.add(UItem.asHeader(getString(R.string.AsteraDeletedMarkColor)))
        items.add(UItem.asCustom(colorRow, LayoutHelper.WRAP_CONTENT))
        items.add(UItem.asShadow())
        items.add(uButton(Item.RESET, getString(R.string.AsteraDeletedReset), R.drawable.msg_reset, showDivider = false))
        items.add(UItem.asShadow())
        if (KeptMessages.count(currentAccount) > 0) {
            items.add(uButton(Item.CLEAR, getString(R.string.AsteraDeletedClearChats), R.drawable.msg_delete, showDivider = false, red = true))
            items.add(UItem.asShadow())
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (Item.entries.getOrNull(item.id - 1) ?: return) {
            Item.SHOW -> toggleBooleanSettingAndRefresh(item) { deletedInChat = it }
            Item.TEXT -> askText()
            Item.RESET -> {
                deletedOpacity = 55
                deletedMarkText = ""
                deletedMarkIcon = 1
                deletedMarkColor = 0
                iconRow.setValue(1)
                colorRow.setValue(0)
                preview.refreshMessages()
                listView.adapter?.update(true)
            }
            Item.CLEAR -> askClear()
        }
    }

    private fun askText() {
        val context = context ?: return
        val editText = EditTextBoldCursor(context).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setText(deletedMarkText)
            setTextColor(getThemedColor(Theme.key_dialogTextBlack))
            setHintColor(getThemedColor(Theme.key_groupcreate_hintText))
            setHintText(getString(R.string.AsteraDeletedMark))
            isFocusable = true
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            filters = arrayOf(InputFilter.LengthFilter(20))
            background = null
            setLineColors(
                getThemedColor(Theme.key_windowBackgroundWhiteInputField),
                getThemedColor(Theme.key_windowBackgroundWhiteInputFieldActivated),
                getThemedColor(Theme.key_text_RedRegular)
            )
            setCursorColor(getThemedColor(Theme.key_windowBackgroundWhiteInputFieldActivated))
            setPadding(0, dp(6f), 0, dp(6f))
        }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24f, 0f, 24f, 10f))
        }
        val dialog = AlertDialog.Builder(context, resourceProvider).apply {
            setTitle(getString(R.string.AsteraDeletedMarkText))
            makeCustomMaxHeight()
            setView(container)
            setWidth(dp(292f))
            setPositiveButton(getString(R.string.Done)) { _, _ ->
                deletedMarkText = editText.text?.toString()?.trim() ?: ""
                preview.refreshMessages()
                listView.adapter?.update(true)
            }
            setNegativeButton(getString(R.string.Cancel), null)
        }.create()
        dialog.setOnDismissListener { AndroidUtilities.hideKeyboard(editText) }
        dialog.setOnShowListener {
            editText.requestFocus()
            editText.setSelection(editText.length())
            AndroidUtilities.showKeyboard(editText)
        }
        showDialog(dialog)
    }

    private fun askClear() {
        val dialog = AlertDialog.Builder(context, resourceProvider)
            .setTitle(getString(R.string.AsteraDeletedClearChats))
            .setMessage(formatString(R.string.AsteraDeletedClearChatsConfirm, KeptMessages.count(currentAccount)))
            .setPositiveButton(getString(R.string.Delete)) { _, _ ->
                KeptMessages.remove(currentAccount, 0L)
                listView.adapter?.update(true)
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
        dialog.redPositive()
    }
}
