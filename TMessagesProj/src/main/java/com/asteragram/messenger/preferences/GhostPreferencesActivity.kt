package com.asteragram.messenger.preferences

import android.content.Context
import android.view.View
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class GhostPreferencesActivity : BasePreferencesActivity() {
    private enum class Item {
        ALL, GHOST_ONLINE_PRIVACY, GHOST_HIDE_TYPING, GHOST_HIDE_AUTOMATIC_READ, STORIES, KEEP_DELETED
    }

    override fun getTitle(): String = getString(R.string.AsteraGhostMode)

    override fun createView(context: Context): View {
        val view = super.createView(context)
        listView.setSections(dp(12f), dp(18f).toFloat(), false)
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        fun addSwitch(item: Item, title: Int, summary: Int, checked: Boolean, alias: String) {
            items.add(uCheck(item, getString(title), checked, subtext = getString(summary), linkAlias = alias).showDivider(false))
            items.add(UItem.asShadow())
        }
        addSwitch(Item.ALL, R.string.AsteraGhostMode, R.string.AsteraGhostMasterSummary,
            ChatPrivacySettings.allEnabled(currentAccount), "ghostAll")
        addSwitch(Item.GHOST_ONLINE_PRIVACY, R.string.AsteraGhostOnlinePrivacy, R.string.AsteraGhostOnlineLocalSummary,
            ChatPrivacySettings.hideOnline(currentAccount), "ghostOnlinePrivacy")
        addSwitch(Item.GHOST_HIDE_TYPING, R.string.AsteraHideTypingIndicator, R.string.AsteraHideTypingIndicatorSummary,
            ChatPrivacySettings.hideTyping(currentAccount), "hideTyping")
        addSwitch(Item.GHOST_HIDE_AUTOMATIC_READ, R.string.AsteraGhostHideAutomaticRead, R.string.AsteraGhostHideAutomaticReadSummary,
            ChatPrivacySettings.hideAutomaticRead(currentAccount), "hideAutomaticRead")
        addSwitch(Item.STORIES, R.string.AsteraGhostStories, R.string.AsteraGhostStoriesSummary,
            ChatPrivacySettings.hideStoryViews(currentAccount), "hideStoryViews")
        addSwitch(Item.KEEP_DELETED, R.string.AsteraGhostKeepDeleted, R.string.AsteraGhostKeepDeletedSummary,
            ChatPrivacySettings.keepDeletedMessages(currentAccount), "keepDeletedMessages")
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val selected = Item.entries.getOrNull(item.id - 1) ?: return
        when (selected) {
            Item.ALL -> ChatPrivacySettings.setAll(currentAccount, !ChatPrivacySettings.allEnabled(currentAccount))
            Item.GHOST_ONLINE_PRIVACY -> ChatPrivacySettings.setHideOnline(currentAccount, !ChatPrivacySettings.hideOnline(currentAccount))
            Item.GHOST_HIDE_TYPING -> ChatPrivacySettings.setHideTyping(currentAccount, !ChatPrivacySettings.hideTyping(currentAccount))
            Item.GHOST_HIDE_AUTOMATIC_READ -> ChatPrivacySettings.setHideAutomaticRead(currentAccount, !ChatPrivacySettings.hideAutomaticRead(currentAccount))
            Item.STORIES -> ChatPrivacySettings.setHideStoryViews(currentAccount, !ChatPrivacySettings.hideStoryViews(currentAccount))
            Item.KEEP_DELETED -> ChatPrivacySettings.setKeepDeletedMessages(currentAccount, !ChatPrivacySettings.keepDeletedMessages(currentAccount))
        }
        listView.adapter?.update(true)
    }
}
