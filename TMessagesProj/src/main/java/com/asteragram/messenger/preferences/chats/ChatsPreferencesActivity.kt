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
import com.asteragram.messenger.preferences.home.ChatScenes
import com.asteragram.messenger.preferences.home.PageChips
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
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

    override fun getTitle(): String = getString(R.string.SearchAllChatsShort)

    override val pageTint get() = PageTint.CHATS

    private lateinit var talk: ChatScenes.Talk
    private lateinit var replies: PageChips
    private lateinit var hearts: ChatScenes.Hearts

    private val replyParts = listOf(::replyColors, ::replyEmoji, ::replyBackground)
    private val hiddenIn = listOf(::hideReactionsInChannels, ::hideReactionsInGroups, ::hideReactionsInPrivateChats)

    override fun createView(context: Context): View {
        val colors = pageColors
        talk = ChatScenes.Talk(context).apply { setColors(colors) }
        showTalk()
        replies = PageChips(context, colors) { index, _ ->
            replyParts[index].set(!replyParts[index].get())
            replies.setSelected(index, replyParts[index].get(), true)
            onLookChanged()
        }
            .add(getString(R.string.AsteraChatReplyColors))
            .add(getString(R.string.AsteraChatReplyEmoji))
            .add(getString(R.string.AsteraChatReplyBackground))
        replyParts.forEachIndexed { index, part -> replies.setSelected(index, part.get(), false) }
        hearts = ChatScenes.Hearts(
            context, colors,
            arrayOf(getString(R.string.AsteraChatChannels), getString(R.string.AsteraChatGroups), getString(R.string.AsteraChatPrivate)),
            BooleanArray(3) { hiddenIn[it].get() }
        ) { index ->
            hiddenIn[index].set(!hiddenIn[index].get())
            onLookChanged()
            hiddenIn[index].get()
        }
        return super.createView(context)
    }

    private fun showTalk() = talk.setState(replaceEditedWithIcon, showOnlineStatus, replyColors, replyEmoji, replyBackground, !hideReactionsInPrivateChats)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustom(ChatsItem.MESSAGES_PREVIEW.id, talk))

        items.add(PageText.Factory.section(getString(R.string.AsteraChatLook)))
        items.add(uSwitch(ChatsItem.REPLACE_EDITED_WITH_ICON, PageIcon.PEN, LocaleController.formatString(R.string.AsteraChatPen, getString(R.string.EditedMessage)), replaceEditedWithIcon, linkAlias = "replaceEditedWithIcon"))
        items.add(uSwitch(ChatsItem.SHOW_ONLINE_STATUS, PageIcon.ONLINE, getString(R.string.AsteraChatDot), showOnlineStatus, linkAlias = "showOnlineStatus"))

        items.add(PageText.Factory.section(getString(R.string.AsteraChatReplies)))
        // the chips and the hearts are not rows, the search and the links still know them
        hosted(uLink(ChatsItem.REPLY_ELEMENTS, PageIcon.CHAT, getString(R.string.RepliesTitle), linkAlias = "replyElements"), ChatsItem.REPLY_ELEMENTS.id)
        items.add(UItem.asCustom(ChatsItem.REPLY_ELEMENTS.id, replies))
        items.add(PageText.Factory.note(getString(R.string.AsteraChatRepliesInfo)))

        items.add(PageText.Factory.section(getString(R.string.AsteraChatHideReactions)))
        hosted(uLink(ChatsItem.HIDE_REACTIONS, PageIcon.HEART, getString(R.string.HideReactions), linkAlias = "hideReactions"), ChatsItem.HIDE_REACTIONS.id)
        items.add(UItem.asCustom(ChatsItem.HIDE_REACTIONS.id, hearts))
        items.add(PageText.Factory.note(getString(R.string.AsteraChatHideReactionsInfo)))

        items.add(uLink(ChatsItem.CHAT_SETTINGS, PageIcon.SLIDERS, getString(R.string.AsteraChatTools), subtext = getString(R.string.AsteraChatToolsInfo), searchable = false, linkAlias = "chatSettings"))
        items.add(PageText.Factory.gap(24))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (ChatsItem.entries.getOrNull(item.id - 1) ?: return) {
            ChatsItem.CHAT_SETTINGS -> presentFragment(ThemeActivity(ThemeActivity.THEME_TYPE_BASIC))
            ChatsItem.REPLACE_EDITED_WITH_ICON -> {
                toggleBooleanSettingAndRefresh(item) { replaceEditedWithIcon = it }
                onLookChanged()
            }
            ChatsItem.SHOW_ONLINE_STATUS -> {
                toggleBooleanSettingAndRefresh(item) { showOnlineStatus = it }
                onLookChanged()
            }
            else -> Unit
        }
    }

    private fun onLookChanged() {
        showTalk()
        rebuildUnder()
    }
}
