/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.preferences.chats

import android.content.Context
import android.view.View
import com.asteragram.messenger.*
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.SwitchGroup
import com.asteragram.messenger.preferences.chats.components.MessagesPreviewCell
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.ThemeActivity
import java.util.ArrayList

class ChatsPreferencesActivity : BasePreferencesActivity() {

    enum class ChatsItem {
        STICKER_SIZE,
        STICKER_TIME,
        REPLY_ELEMENTS,
        REPLY_COLORS,
        REPLY_EMOJI,
        REPLY_BACKGROUND,
        STICKER_SHAPE,
        AI,
        CHAT_SETTINGS,
        UNLIMITED_RECENT_STICKERS,
        HIDE_REACTIONS,
        DOUBLE_TAP,
        DOUBLE_TAP_ACTION,
        DOUBLE_TAP_ACTION_OUT_OWNER,
        SWIPE_ACTIONS,
        BOTTOM_BUTTON,
        WIDE_POSTS,
        WIDE_POSTS_FEED,
        WIDE_POSTS_CHANNELS,
        AI_FEATURES,
        AI_FEATURES_EDITOR,
        AI_FEATURES_SUMMARIES,
        AI_FEATURES_INSTANT_VIEW_SUMMARIES,
        ADMIN_SHORTCUTS,
        QUICK_TRANSITIONS,
        QUICK_TRANSITION_FOR_CHANNELS,
        QUICK_TRANSITION_FOR_TOPICS,
        DISABLE_GREETING_STICKER,
        AUTO_RUN_WIDGETS,
        HIDE_KEYBOARD_ON_SCROLL,
        ADD_COMMA_AFTER_MENTION,
        INLINE_MATH_RESULT,
        HIDE_SEND_AS_PEER,
        MESSAGES_PREVIEW,
        REMOVE_MESSAGE_TAIL,
        REPLACE_EDITED_WITH_ICON,
        SHOW_ONLINE_STATUS,
        HIDE_SHARE_BUTTON,
        SHOW_RESULTS_BEFORE_VOTING,
        MESSAGE_MENU,
        COPY_PHOTO,
        SAVE,
        REPEAT,
        CLEAR,
        HISTORY,
        REPORT,
        GENERATE,
        DETAILS,
        GROUP_MESSAGE_MENU,
        GROUPS,
        CHANNELS,
        PRIVATE_CHATS,
        SPEECH_RECOGNITION_LANGUAGE,
        POST_PROCESSING_WITH_AI,
        DELETE_RECOGNITION_MODEL,
        CAMERA_TYPE,
        CAMERA_SETTINGS,
        DUAL_CAMERA,
        EXTENDED_FRAMES_PER_SECOND,
        CAMERA_STABILIZATION,
        CAMERA_MIRROR_MODE,
        VIDEO_MESSAGES_CAMERA,
        REMEMBER_LAST_USED_CAMERA,
        START_WITH_WIDE_ANGLE_CAMERA,
        ZOOM_SLIDER,
        STATIC_ZOOM,
        ALWAYS_SEND_IN_HD,
        HIDE_CAMERA_TILE,
        DOUBLE_TAP_SEEK_DURATION,
        PREFER_ORIGINAL_QUALITY,
        SWIPE_TO_PIP,
        UNMUTE_WITH_VOLUME_BUTTONS,
        PAUSE_ON_MINIMIZE,
        PAUSE_ON_MINIMIZE_VIDEO,
        PAUSE_ON_MINIMIZE_VOICE,
        PAUSE_ON_MINIMIZE_ROUND,
        SHOW_FORWARDS_COUNT;

        val id: Int = ordinal + 1
    }

    private var messagesPreviewCell: MessagesPreviewCell? = null

    private val replyElements =
        SwitchGroup(this, ChatsItem.REPLY_ELEMENTS, R.string.RepliesTitle, linkAlias = "replyElements").apply {
            onChanged(this@ChatsPreferencesActivity::updateReplySettings)
            add(ChatsItem.REPLY_COLORS, R.string.BackgroundColors, ::replyColors)
            add(ChatsItem.REPLY_EMOJI, R.string.Emoji, ::replyEmoji)
            add(ChatsItem.REPLY_BACKGROUND, R.string.ReplyBackground, ::replyBackground)
        }

    private val hideReactions =
        SwitchGroup(this, ChatsItem.HIDE_REACTIONS, R.string.HideReactions, linkAlias = "hideReactions").apply {
            onChanged(this@ChatsPreferencesActivity::updateReplySettings)
            add(ChatsItem.CHANNELS, R.string.ChannelsTab, ::hideReactionsInChannels)
            add(ChatsItem.GROUPS, R.string.SaveToGalleryGroups, ::hideReactionsInGroups)
            add(ChatsItem.PRIVATE_CHATS, R.string.PrivateChats, ::hideReactionsInPrivateChats)
        }

    override fun createView(context: Context): View {
        messagesPreviewCell = MessagesPreviewCell(context, parentLayout, MessagesPreviewCell.TYPE_SINGLE)
        return super.createView(context)
    }

    override fun getTitle(): String = getString(R.string.SearchAllChatsShort)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.AsteraSettingsChatTools)))
        items.add(uButton(ChatsItem.CHAT_SETTINGS, getString(R.string.ChatSettings), R.drawable.msg_discussion, subtext = getString(R.string.ChatSettingsInfo), searchable = false, linkAlias = "chatSettings"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.AsteraCardMessageLook)))
        items.add(UItem.asCustom(ChatsItem.MESSAGES_PREVIEW.id, messagesPreviewCell))
        items.add(uCheck(ChatsItem.REPLACE_EDITED_WITH_ICON, LocaleController.formatString(R.string.ReplaceEditedWithIcon, getString(R.string.EditedMessage)), replaceEditedWithIcon, linkAlias = "replaceEditedWithIcon"))
        items.add(uCheck(ChatsItem.SHOW_ONLINE_STATUS, getString(R.string.ShowOnlineStatus), showOnlineStatus, linkAlias = "showOnlineStatus"))
        replyElements.fill(items)
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.AsteraCardReactions)))
        hideReactions.fill(items)
        items.add(UItem.asShadow(getString(R.string.HideReactionsInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > ChatsItem.entries.size) return
        val clickedItem = ChatsItem.entries[item.id - 1]
        when (clickedItem) {
            ChatsItem.REPLY_ELEMENTS, ChatsItem.REPLY_COLORS, ChatsItem.REPLY_EMOJI, ChatsItem.REPLY_BACKGROUND -> replyElements.onClick(item)
            ChatsItem.CHAT_SETTINGS -> presentFragment(ThemeActivity(ThemeActivity.THEME_TYPE_BASIC))
            ChatsItem.HIDE_REACTIONS, ChatsItem.CHANNELS, ChatsItem.GROUPS, ChatsItem.PRIVATE_CHATS -> hideReactions.onClick(item)
            ChatsItem.REPLACE_EDITED_WITH_ICON -> {
                toggleBooleanSettingAndRefresh(item) { replaceEditedWithIcon = it }
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.SHOW_ONLINE_STATUS -> {
                toggleBooleanSettingAndRefresh(item) { showOnlineStatus = it }
                messagesPreviewCell?.refreshMessages()
            }
            else -> {}
        }
    }

    private fun updateReplySettings() {
        parentLayout.rebuildFragments(0)
    }
}
