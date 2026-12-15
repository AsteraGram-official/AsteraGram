package com.asteragram.messenger.preferences

import android.content.Context
import android.view.View
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ContactsController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.PrivacyControlActivity
import java.util.ArrayList

class GhostPreferencesActivity : BasePreferencesActivity() {
    private enum class Item {
        GHOST_HIDE_TYPING, GHOST_HIDE_AUTOMATIC_READ, GHOST_ONLINE_PRIVACY
    }

    override fun getTitle(): String = getString(R.string.AsteraGhostMode)

    override fun createView(context: Context): View {
        val view = super.createView(context)
        listView.setSections(dp(12f), dp(18f).toFloat(), false)
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(uCheck(
            Item.GHOST_HIDE_TYPING,
            getString(R.string.AsteraHideTypingIndicator),
            ChatPrivacySettings.hideTyping(currentAccount),
            subtext = getString(R.string.AsteraHideTypingIndicatorSummary),
            linkAlias = "hideTyping"
        ))
        items.add(uCheck(
            Item.GHOST_HIDE_AUTOMATIC_READ,
            getString(R.string.AsteraGhostHideAutomaticRead),
            ChatPrivacySettings.hideAutomaticRead(currentAccount),
            subtext = getString(R.string.AsteraGhostHideAutomaticReadSummary),
            linkAlias = "hideAutomaticRead"
        ))
        items.add(uButton(
            Item.GHOST_ONLINE_PRIVACY,
            getString(R.string.AsteraGhostOnlinePrivacy),
            R.drawable.msg_secret,
            showDivider = false,
            linkAlias = "ghostOnlinePrivacy"
        ))
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (Item.entries.getOrNull(item.id - 1)) {
            Item.GHOST_HIDE_TYPING -> toggleBooleanSettingAndRefresh(item) {
                ChatPrivacySettings.setHideTyping(currentAccount, it)
            }
            Item.GHOST_HIDE_AUTOMATIC_READ -> toggleBooleanSettingAndRefresh(item) {
                ChatPrivacySettings.setHideAutomaticRead(currentAccount, it)
            }
            Item.GHOST_ONLINE_PRIVACY -> presentFragment(
                PrivacyControlActivity(ContactsController.PRIVACY_RULES_TYPE_LASTSEEN, true)
            )
            null -> Unit
        }
    }
}
