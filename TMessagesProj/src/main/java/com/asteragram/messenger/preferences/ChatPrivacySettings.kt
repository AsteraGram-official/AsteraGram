package com.asteragram.messenger.preferences

import com.asteragram.messenger.deletedInChat
import org.telegram.messenger.MessagesController

/** Per-account preferences for locally generated chat activity indicators. */
object ChatPrivacySettings {
    private const val HIDE_TYPING = "asteragram_hide_typing_indicator"
    private const val HIDE_AUTOMATIC_READ = "asteragram_hide_automatic_read"
    private const val HIDE_ONLINE = "asteragram_hide_online"
    private const val HIDE_STORY_VIEWS = "asteragram_hide_story_views"
    private const val KEEP_DELETED_MESSAGES = "asteragram_keep_deleted_messages"

    @JvmStatic
    fun hideTyping(account: Int): Boolean =
        MessagesController.getMainSettings(account).getBoolean(HIDE_TYPING, false)

    fun setHideTyping(account: Int, enabled: Boolean) {
        MessagesController.getMainSettings(account).edit().putBoolean(HIDE_TYPING, enabled).apply()
    }

    @JvmStatic
    fun hideAutomaticRead(account: Int): Boolean =
        MessagesController.getMainSettings(account).getBoolean(HIDE_AUTOMATIC_READ, false)

    fun setHideAutomaticRead(account: Int, enabled: Boolean) {
        MessagesController.getMainSettings(account).edit().putBoolean(HIDE_AUTOMATIC_READ, enabled).apply()
    }

    @JvmStatic
    fun hideOnline(account: Int): Boolean =
        MessagesController.getMainSettings(account).getBoolean(HIDE_ONLINE, false)

    fun setHideOnline(account: Int, enabled: Boolean) {
        MessagesController.getMainSettings(account).edit().putBoolean(HIDE_ONLINE, enabled).apply()
    }

    @JvmStatic
    fun hideStoryViews(account: Int): Boolean =
        MessagesController.getMainSettings(account).getBoolean(HIDE_STORY_VIEWS, false)

    fun setHideStoryViews(account: Int, enabled: Boolean) {
        MessagesController.getMainSettings(account).edit().putBoolean(HIDE_STORY_VIEWS, enabled).apply()
    }

    /**
     * This was a part of the ghost mode. The messages are kept by the archive now, see "Show in the chat" on the page with
     * the look of deleted messages, and whoever had it on here gets it there.
     */
    @JvmStatic
    fun keepDeletedMessages(account: Int): Boolean {
        val settings = MessagesController.getMainSettings(account)
        if (settings.getBoolean(KEEP_DELETED_MESSAGES, false)) {
            settings.edit().remove(KEEP_DELETED_MESSAGES).apply()
            deletedInChat = true
        }
        return false
    }

    /** What is hidden from the others: online, typing, reading, views of stories. */
    fun hidden(account: Int): BooleanArray =
        booleanArrayOf(hideOnline(account), hideTyping(account), hideAutomaticRead(account), hideStoryViews(account))

    fun allEnabled(account: Int): Boolean = hidden(account).all { it }

    fun setAll(account: Int, enabled: Boolean) {
        MessagesController.getMainSettings(account).edit()
            .putBoolean(HIDE_ONLINE, enabled)
            .putBoolean(HIDE_TYPING, enabled)
            .putBoolean(HIDE_AUTOMATIC_READ, enabled)
            .putBoolean(HIDE_STORY_VIEWS, enabled)
            .apply()
    }
}
