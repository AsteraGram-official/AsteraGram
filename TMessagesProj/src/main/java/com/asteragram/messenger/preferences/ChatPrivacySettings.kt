package com.asteragram.messenger.preferences

import org.telegram.messenger.MessagesController

/** Per-account preferences for locally generated chat activity indicators. */
object ChatPrivacySettings {
    private const val HIDE_TYPING = "asteragram_hide_typing_indicator"
    private const val HIDE_AUTOMATIC_READ = "asteragram_hide_automatic_read"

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
}
