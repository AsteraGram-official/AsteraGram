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
import com.asteragram.messenger.preferences.ChatPrivacySettings
import com.asteragram.messenger.preferences.home.DeletedScenes
import com.asteragram.messenger.preferences.home.PageChips
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PagePair
import com.asteragram.messenger.preferences.home.PageSlider
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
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

    private val mark = DeletedScenes.Mark()
    private lateinit var scenes: List<DeletedScenes.Marked>
    private lateinit var story: DeletedScenes.Story
    private lateinit var both: DeletedScenes.Both
    private lateinit var through: DeletedScenes.Through
    private lateinit var slider: PageSlider
    private lateinit var word: DeletedScenes.Word
    private lateinit var words: PageChips
    private lateinit var bigMark: DeletedScenes.BigMark
    private lateinit var markRow: DeletedScenes.MarkRow
    private lateinit var wheel: DeletedScenes.Wheel
    private val ready = listOf(R.string.AsteraDeletedMark, R.string.AsteraWordErased, R.string.AsteraWordWasHere, R.string.AsteraWordOops)

    override fun getTitle(): String = getString(R.string.AsteraDeletedLook)

    override val pageTint get() = PageTint.DELETED_LOOK

    override fun createView(context: Context): View {
        // whoever kept the deleted messages by the old setting has them on here
        ChatPrivacySettings.keepDeletedMessages(currentAccount)
        val colors = pageColors
        story = DeletedScenes.Story(context)
        both = DeletedScenes.Both(context)
        through = DeletedScenes.Through(context)
        slider = PageSlider(context, 0, 90, 100 - deletedOpacity.coerceIn(10, 100), colors) { value, _ ->
            deletedOpacity = 100 - value
            show()
        }
        slider.contentDescription = getString(R.string.AsteraDeletedOpacity)
        word = DeletedScenes.Word(context)
        words = PageChips(context, colors) { index, _ ->
            if (index == ready.size) askText() else setText(if (index == 0) "" else getString(ready[index]))
        }
        ready.forEach { words.add(getString(it)) }
        words.add(getString(R.string.AsteraWordOwn), PageIcon.PEN)
        bigMark = DeletedScenes.BigMark(context)
        markRow = DeletedScenes.MarkRow(context) {
            deletedMarkIcon = it
            show()
        }
        wheel = DeletedScenes.Wheel(context, AsteraPickRow.COLORS, ::setColor) {
            AsteraPickRow.pickAny(context, deletedMarkColor, resourceProvider) { setColor(it) }
        }
        scenes = listOf(story, both, through, word, bigMark, markRow, wheel)
        scenes.forEach { it.setColors(colors) }
        pair = null
        show()
        val view = super.createView(context)
        tint()
        return view
    }

    private fun show() {
        mark.text = DeletedMark.getText()
        mark.icon = deletedMarkIcon
        mark.color = deletedMarkColor
        mark.alpha = DeletedMark.getAlpha()
        mark.shown = deletedInChat
        scenes.forEach { it.setMark(mark) }
        val chosen = if (deletedMarkText.isBlank()) 0 else ready.indexOfFirst { getString(it) == deletedMarkText }.let { if (it < 0) ready.size else it }
        words.setSelected(chosen, words.isAttachedToWindow)
    }

    /** The page takes the color of the mark. */
    private fun tint() {
        val colors = DeletedScenes.tintOf(deletedMarkColor)
        page?.setTint(colors[0], colors[1])
        // those which are out of the screen now are not in the list
        scenes.forEach { it.setColors(pageColors) }
        words.setColors(pageColors)
        slider.setColors(pageColors)
        pair?.setColors(pageColors)
    }

    private fun setColor(color: Int) {
        deletedMarkColor = color
        show()
        tint()
    }

    private fun setText(text: String) {
        deletedMarkText = text
        show()
    }

    private var pair: PagePair? = null
    private var pairHasClear = false

    private fun pair(): PagePair {
        val clear = KeptMessages.count(currentAccount) > 0
        pair?.takeIf { pairHasClear == clear }?.let { return it }
        pairHasClear = clear
        return PagePair(context, pageColors).apply {
            addLink(DeletedScenes.Back(context), getString(R.string.AsteraDeletedReset), getString(R.string.AsteraDeletedResetInfo)) { reset() }
            if (clear) addLink(DeletedScenes.Clean(context), getString(R.string.AsteraDeletedClearChats), getString(R.string.AsteraDeletedClearInfo)) { askClear() }
            pair = this
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        hosted(uLink(Item.TEXT, PageIcon.PEN, getString(R.string.AsteraDeletedMarkText), linkAlias = "deletedMarkText"), WORD)
        items.add(UItem.asCustom(STORY, story))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustom(BOTH, both))
        items.add(uSwitch(Item.SHOW, PageIcon.CHAT, getString(R.string.AsteraBothSwitch), deletedInChat, linkAlias = "deletedInChat"))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustom(THROUGH, through))
        items.add(UItem.asCustom(SLIDER, slider))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustom(WORD, word))
        items.add(UItem.asCustom(WORDS, words))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustom(BIG, bigMark))
        items.add(UItem.asCustom(ROW, markRow))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustom(WHEEL, wheel))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustomShadow(PAIR, pair()).setChecked(true))
        items.add(PageText.Factory.gap(24))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == Item.SHOW.ordinal + 1) {
            toggleBooleanSettingAndRefresh(item) { deletedInChat = it }
            show()
        }
    }

    private fun reset() {
        deletedOpacity = 55
        deletedMarkText = ""
        deletedMarkIcon = 1
        deletedMarkColor = 0
        slider.setValue(45)
        show()
        tint()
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
                setText(editText.text?.toString()?.trim() ?: "")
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

    private companion object {
        const val STORY = 21
        const val BOTH = 22
        const val THROUGH = 23
        const val SLIDER = 24
        const val WORD = 25
        const val WORDS = 26
        const val BIG = 27
        const val ROW = 28
        const val WHEEL = 29
        const val PAIR = 30
    }
}
