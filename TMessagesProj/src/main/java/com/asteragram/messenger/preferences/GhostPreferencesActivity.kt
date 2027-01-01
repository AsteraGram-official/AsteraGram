package com.asteragram.messenger.preferences

import android.content.Context
import android.view.View
import com.asteragram.messenger.preferences.home.GhostScenes
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** AsteraGram: what the others do not get to know. */
class GhostPreferencesActivity : BasePreferencesActivity() {

    private enum class Item {
        ALL, ONLINE, TYPING, READ, STORIES
    }

    private lateinit var hero: GhostScenes.Hero
    private lateinit var seen: GhostScenes.Seen

    override fun getTitle(): String = getString(R.string.AsteraGhostMode)

    override val pageTint get() = PageTint.GHOST

    override fun createView(context: Context): View {
        val hidden = ChatPrivacySettings.hidden(currentAccount)
        hero = GhostScenes.Hero(context, hidden).apply { setColors(pageColors) }
        seen = GhostScenes.Seen(context, hidden).apply { setColors(pageColors) }
        return super.createView(context)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val (online, typing, read, stories) = ChatPrivacySettings.hidden(currentAccount)
        items.add(UItem.asCustomShadow(hero).setChecked(true))
        items.add(PageText.Factory.gap())
        items.add(uSwitch(Item.ALL, PageIcon.SHIELD, getString(R.string.AsteraGhostAll), online && typing && read && stories, linkAlias = "ghostAll"))
        items.add(PageText.Factory.section(getString(R.string.AsteraGhostHowSeen)))
        items.add(UItem.asCustom(seen))
        items.add(PageText.Factory.section(getString(R.string.AsteraGhostWhatHide)))
        items.add(uSwitch(Item.ONLINE, PageIcon.ONLINE, getString(R.string.AsteraGhostOnline), online, getString(R.string.AsteraGhostOnlineInfo), linkAlias = "ghostOnlinePrivacy"))
        items.add(uSwitch(Item.TYPING, PageIcon.TYPING, getString(R.string.AsteraGhostTypingTitle), typing, getString(R.string.AsteraGhostTypingInfo), linkAlias = "hideTyping"))
        items.add(uSwitch(Item.READ, PageIcon.READ, getString(R.string.AsteraGhostRead), read, getString(R.string.AsteraGhostReadInfo), linkAlias = "hideAutomaticRead"))
        items.add(uSwitch(Item.STORIES, PageIcon.EYE, getString(R.string.AsteraGhostStoriesTitle), stories, getString(R.string.AsteraGhostStoriesInfo), linkAlias = "hideStoryViews"))
        items.add(PageText.Factory.gap(24))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val account = currentAccount
        when (Item.entries.getOrNull(item.id - 1) ?: return) {
            Item.ALL -> ChatPrivacySettings.setAll(account, !ChatPrivacySettings.allEnabled(account))
            Item.ONLINE -> ChatPrivacySettings.setHideOnline(account, !ChatPrivacySettings.hideOnline(account))
            Item.TYPING -> ChatPrivacySettings.setHideTyping(account, !ChatPrivacySettings.hideTyping(account))
            Item.READ -> ChatPrivacySettings.setHideAutomaticRead(account, !ChatPrivacySettings.hideAutomaticRead(account))
            Item.STORIES -> ChatPrivacySettings.setHideStoryViews(account, !ChatPrivacySettings.hideStoryViews(account))
        }
        val hidden = ChatPrivacySettings.hidden(account)
        hero.setState(hidden)
        seen.setState(hidden)
        listView.adapter?.update(true)
    }
}
