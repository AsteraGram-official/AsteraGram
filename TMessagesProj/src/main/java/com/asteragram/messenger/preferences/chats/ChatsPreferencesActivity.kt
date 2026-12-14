/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.preferences.chats

import android.animation.ValueAnimator
import android.content.Context
import android.view.View
import com.asteragram.messenger.*
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.SwitchGroup
import com.asteragram.messenger.preferences.chats.components.MessagesPreviewCell
import com.asteragram.messenger.preferences.chats.components.SliderPreviewCell
import com.asteragram.messenger.preferences.chats.components.StickerShapeCell
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.INavigationLayout.REBUILD_FLAG_REBUILD_LAST
import org.telegram.ui.ActionBar.Theme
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

    private lateinit var stickerTimeModes: Array<CharSequence>
    private lateinit var bottomButtonOptions: Array<CharSequence>

    private var resetItem: ActionBarMenuItem? = null
    private var stickerSizeCell: SliderPreviewCell? = null
    private var stickerShapeCell: StickerShapeCell? = null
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

    private val widePosts =
        SwitchGroup(this, ChatsItem.WIDE_POSTS, R.string.WidePosts, linkAlias = "widePosts").apply {
            onChanged { parentLayout.rebuildFragments(if (AndroidUtilities.isTablet()) REBUILD_FLAG_REBUILD_LAST else 0) }
            add(ChatsItem.WIDE_POSTS_FEED, R.string.Feed, ::widePostsInFeed)
            add(ChatsItem.WIDE_POSTS_CHANNELS, R.string.ChannelsTab, ::widePostsInChannels)
        }

    private val aiFeatures =
        SwitchGroup(this, ChatsItem.AI_FEATURES, R.string.AIFeatures, linkAlias = "aiFeatures").apply {
            onChanged { parentLayout.rebuildFragments(0) }
            add(ChatsItem.AI_FEATURES_EDITOR, R.string.AIFeaturesEditor, ::telegramAiEditor)
            add(ChatsItem.AI_FEATURES_SUMMARIES, R.string.AIFeaturesSummaries, ::telegramAiSummaries)
            add(ChatsItem.AI_FEATURES_INSTANT_VIEW_SUMMARIES, R.string.AIFeaturesInstantViewSummaries, ::telegramAiInstantViewSummaries)
        }

    private val quickTransitions =
        SwitchGroup(this, ChatsItem.QUICK_TRANSITIONS, R.string.QuickTransitions, linkAlias = "quickTransitions").apply {
            add(ChatsItem.QUICK_TRANSITION_FOR_CHANNELS, R.string.FilterChannels, ::quickTransitionForChannels)
            add(ChatsItem.QUICK_TRANSITION_FOR_TOPICS, R.string.Topics, ::quickTransitionForTopics)
        }

    private val messageMenu =
        SwitchGroup(this, ChatsItem.MESSAGE_MENU, R.string.MessageMenu, linkAlias = "messageMenu").apply {
            onChanged { parentLayout.rebuildFragments(0) }
            add(ChatsItem.COPY_PHOTO, R.string.CopyPhoto, ::showCopyPhotoButton)
            add(ChatsItem.SAVE, R.string.Save, ::showSaveMessageButton)
            add(ChatsItem.REPEAT, R.string.Repeat, ::showRepeatMessageButton)
            add(ChatsItem.CLEAR, R.string.Clear, ::showClearButton)
            add(ChatsItem.HISTORY, R.string.MessageHistory, ::showHistoryButton)
            add(ChatsItem.REPORT, R.string.ReportChat, ::showReportButton)
            add(ChatsItem.DETAILS, R.string.Details, ::showDetailsButton)
        }

    override fun initializeOptionStrings() {
        stickerTimeModes = arrayOf(
            getString(R.string.Default),
            getString(R.string.StickerTimeSide),
            getString(R.string.StickerTimeHidden)
        )
        bottomButtonOptions = arrayOf(
            getString(R.string.Hide),
            getString(R.string.ChannelMuteNoCaps),
            getString(R.string.ChannelDiscussNoCaps)
        )
    }

    override fun createView(context: Context): View {
        val slider = SliderPreviewCell(
            parentLayout, context,
            ChatsItem.STICKER_SIZE.id,
            4, 20,
            stickerSize,
            getString(R.string.StickerSize),
            getString(R.string.StickerSizeLeft),
            getString(R.string.StickerSizeRight),
            false
        )
        slider.setListener { p ->
            stickerSize = p
            resetItem?.let { reset ->
                if (reset.visibility != View.VISIBLE)
                    AndroidUtilities.updateViewVisibilityAnimated(reset, true, 0.5f, true)
            }
        }
        stickerSizeCell = slider

        stickerShapeCell = object : StickerShapeCell(context) {
            override fun updateStickerPreview() {
                parentLayout.rebuildFragments(0)
                stickerSizeCell?.invalidate()
            }
        }
        messagesPreviewCell = MessagesPreviewCell(context, parentLayout, MessagesPreviewCell.TYPE_SINGLE)

        val contentView = super.createView(context)

        resetItem = actionBar.createMenu().addItem(0, R.drawable.msg_reset).apply {
            contentDescription = getString(R.string.Reset)
            visibility = if (stickerSize != 12.0f) View.VISIBLE else View.GONE
            tag = null
            setOnClickListener {
                AndroidUtilities.updateViewVisibilityAnimated(it, false, 0.5f, true)
                val animator = ValueAnimator.ofFloat(stickerSize, 12.0f)
                animator.duration = 200
                animator.addUpdateListener { valueAnimator ->
                    val progress = valueAnimator.animatedValue as Float
                    stickerSize = progress
                    stickerSizeCell?.seekBar?.setProgress(progress)
                    stickerSizeCell?.invalidate()
                }
                animator.start()
            }
        }

        return contentView
    }

    override fun getTitle(): String = getString(R.string.SearchAllChatsShort)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.AsteraSettingsChatTools)))
        items.add(uButton(ChatsItem.CHAT_SETTINGS, getString(R.string.ChatSettings), R.drawable.msg_discussion, subtext = getString(R.string.ChatSettingsInfo), searchable = false, linkAlias = "chatSettings"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.AsteraCardMessageLook)))
        items.add(UItem.asCustom(ChatsItem.MESSAGES_PREVIEW.id, messagesPreviewCell))
        items.add(uCheck(ChatsItem.REMOVE_MESSAGE_TAIL, getString(R.string.RemoveMessageTail), removeMessageTail, linkAlias = "removeMessageTail"))
        items.add(uCheck(ChatsItem.REPLACE_EDITED_WITH_ICON, LocaleController.formatString(R.string.ReplaceEditedWithIcon, getString(R.string.EditedMessage)), replaceEditedWithIcon, linkAlias = "replaceEditedWithIcon"))
        items.add(uCheck(ChatsItem.SHOW_ONLINE_STATUS, getString(R.string.ShowOnlineStatus), showOnlineStatus, linkAlias = "showOnlineStatus"))
        items.add(uCheck(ChatsItem.SHOW_FORWARDS_COUNT, getString(R.string.ShowForwardsCount), showForwardsCount, linkAlias = "showForwardsCount"))
        replyElements.fill(items)
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.AsteraCardMessageActions)))
        items.add(uCheck(ChatsItem.HIDE_SHARE_BUTTON, LocaleController.formatString(R.string.HideShareButton, getString(R.string.ShareFile)), hideShareButton, linkAlias = "hideShareButton"))
        items.add(uCheck(ChatsItem.SHOW_RESULTS_BEFORE_VOTING, getString(R.string.ShowPollResultsBeforeVoting), showResultsBeforeVoting, getString(R.string.ShowPollResultsBeforeVotingHint), linkAlias = "showResultsBeforeVoting"))
        messageMenu.fill(items)
        items.add(uCheck(ChatsItem.GROUP_MESSAGE_MENU, getString(R.string.GroupMessageMenu), groupMessageMenu, linkAlias = "groupMessageMenu"))
        items.add(UItem.asShadow(getString(R.string.GroupMessageMenuInfo)))

        items.add(UItem.asHeader(getString(R.string.StickersName)))
        items.add(UItem.asCustom(ChatsItem.STICKER_SIZE.id, stickerSizeCell).setLinkAlias("stickerSize", this))
        items.add(uButton(ChatsItem.STICKER_TIME, getString(R.string.StickerTimeMode), value = stickerTimeModes[stickerTimeMode.ordinal], linkAlias = "stickerTime"))
        items.add(UItem.asCustom(ChatsItem.STICKER_SHAPE.id, stickerShapeCell).setLinkAlias("stickerShape", this))
        items.add(uCheck(ChatsItem.UNLIMITED_RECENT_STICKERS, getString(R.string.UnlimitedRecentStickers), unlimitedRecentStickers, linkAlias = "unlimitedRecentStickers"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.AsteraCardReactions)))
        hideReactions.fill(items)
        items.add(UItem.asShadow(getString(R.string.HideReactionsInfo)))

        items.add(UItem.asHeader(getString(R.string.AsteraCardChatControls)))
        items.add(uButton(ChatsItem.BOTTOM_BUTTON, getString(R.string.BottomButton), value = bottomButtonOptions[bottomButton], linkAlias = "bottomButton"))
        widePosts.fill(items)
        aiFeatures.fill(items)
        items.add(uCheck(ChatsItem.ADMIN_SHORTCUTS, getString(R.string.AdminShortcuts), quickAdminShortcuts, linkAlias = "adminShortcuts"))
        quickTransitions.fill(items)
        items.add(uCheck(ChatsItem.DISABLE_GREETING_STICKER, getString(R.string.DisableGreetingSticker), disableGreetingSticker, linkAlias = "disableGreetingSticker"))
        items.add(uCheck(ChatsItem.AUTO_RUN_WIDGETS, getString(R.string.AutoRunWidgets), autoRunWidgets, getString(R.string.AutoRunWidgetsInfo), linkAlias = "autoRunWidgets"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.AsteraCardInput)))
        items.add(uCheck(ChatsItem.HIDE_KEYBOARD_ON_SCROLL, getString(R.string.HideKeyboardOnScroll), hideKeyboardOnScroll, linkAlias = "hideKeyboardOnScroll"))
        items.add(uCheck(ChatsItem.ADD_COMMA_AFTER_MENTION, getString(R.string.AddCommaAfterMention), addCommaAfterMention, linkAlias = "addCommaAfterMention"))
        items.add(uCheck(ChatsItem.HIDE_SEND_AS_PEER, getString(R.string.HideSendAsPeer), hideSendAsPeer, linkAlias = "hideSendAsPeer"))
        items.add(UItem.asShadow(getString(R.string.HideSendAsPeerInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > ChatsItem.entries.size) return
        val clickedItem = ChatsItem.entries[item.id - 1]
        when (clickedItem) {
            ChatsItem.STICKER_TIME ->
                showListDialog(item, stickerTimeModes, getString(R.string.StickerTimeMode), stickerTimeMode.ordinal) { i ->
                    stickerTimeMode = StickerTimeMode.entries[i]
                    stickerSizeCell?.invalidate()
                    parentLayout.rebuildFragments(0)
                }
            ChatsItem.REPLY_ELEMENTS, ChatsItem.REPLY_COLORS, ChatsItem.REPLY_EMOJI, ChatsItem.REPLY_BACKGROUND -> replyElements.onClick(item)
            ChatsItem.CHAT_SETTINGS -> presentFragment(ThemeActivity(ThemeActivity.THEME_TYPE_BASIC))
            ChatsItem.UNLIMITED_RECENT_STICKERS ->
                toggleBooleanSettingAndRefresh(item) { unlimitedRecentStickers = it }
            ChatsItem.HIDE_REACTIONS, ChatsItem.CHANNELS, ChatsItem.GROUPS, ChatsItem.PRIVATE_CHATS -> hideReactions.onClick(item)
            ChatsItem.BOTTOM_BUTTON ->
                showListDialog(item, bottomButtonOptions, getString(R.string.BottomButton), bottomButton) { i ->
                    bottomButton = i
                    parentLayout.rebuildFragments(0)
                }
            ChatsItem.WIDE_POSTS, ChatsItem.WIDE_POSTS_FEED, ChatsItem.WIDE_POSTS_CHANNELS -> widePosts.onClick(item)
            ChatsItem.AI_FEATURES, ChatsItem.AI_FEATURES_EDITOR, ChatsItem.AI_FEATURES_SUMMARIES, ChatsItem.AI_FEATURES_INSTANT_VIEW_SUMMARIES -> aiFeatures.onClick(item)
            ChatsItem.ADMIN_SHORTCUTS -> toggleBooleanSettingAndRefresh(item) { quickAdminShortcuts = it }
            ChatsItem.QUICK_TRANSITIONS, ChatsItem.QUICK_TRANSITION_FOR_CHANNELS, ChatsItem.QUICK_TRANSITION_FOR_TOPICS -> quickTransitions.onClick(item)
            ChatsItem.DISABLE_GREETING_STICKER -> toggleBooleanSettingAndRefresh(item) { disableGreetingSticker = it }
            ChatsItem.AUTO_RUN_WIDGETS -> toggleBooleanSettingAndRefresh(item) { autoRunWidgets = it }
            ChatsItem.HIDE_KEYBOARD_ON_SCROLL -> toggleBooleanSettingAndRefresh(item) { hideKeyboardOnScroll = it }
            ChatsItem.ADD_COMMA_AFTER_MENTION -> toggleBooleanSettingAndRefresh(item) { addCommaAfterMention = it }
            ChatsItem.HIDE_SEND_AS_PEER -> toggleBooleanSettingAndRefresh(item) { hideSendAsPeer = it }
            ChatsItem.REPLACE_EDITED_WITH_ICON -> {
                toggleBooleanSettingAndRefresh(item) { replaceEditedWithIcon = it }
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.SHOW_ONLINE_STATUS -> {
                toggleBooleanSettingAndRefresh(item) { showOnlineStatus = it }
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.SHOW_FORWARDS_COUNT -> {
                toggleBooleanSettingAndRefresh(item) { showForwardsCount = it }
                messagesPreviewCell?.refreshMessages()
                parentLayout.rebuildFragments(if (AndroidUtilities.isTablet()) REBUILD_FLAG_REBUILD_LAST else 0)
            }
            ChatsItem.REMOVE_MESSAGE_TAIL -> {
                toggleBooleanSettingAndRefresh(item) { removeMessageTail = it }
                Theme.chat_msgInDrawable = null
                Theme.createChatResources(parentActivity, false)
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.SHOW_RESULTS_BEFORE_VOTING -> {
                toggleBooleanSettingAndRefresh(item) { showResultsBeforeVoting = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.HIDE_SHARE_BUTTON -> {
                toggleBooleanSettingAndRefresh(item) { hideShareButton = it }
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.MESSAGE_MENU, ChatsItem.COPY_PHOTO, ChatsItem.SAVE, ChatsItem.REPEAT, ChatsItem.CLEAR, ChatsItem.HISTORY, ChatsItem.REPORT, ChatsItem.DETAILS -> messageMenu.onClick(item)
            ChatsItem.GROUP_MESSAGE_MENU -> toggleBooleanSettingAndRefresh(item) { groupMessageMenu = it }
            else -> {}
        }
    }

    private fun updateReplySettings() {
        stickerSizeCell?.invalidate()
        parentLayout.rebuildFragments(0)
    }
}
