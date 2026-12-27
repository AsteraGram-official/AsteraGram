/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.preferences

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.Gravity
import android.widget.TextView
import com.asteragram.messenger.holiday.AsteraHolidaySeason
import com.asteragram.messenger.holiday.AsteraYearRecapActivity
import com.asteragram.messenger.utils.AppUtils
import com.asteragram.messenger.asteraDesignMode
import com.asteragram.messenger.transitionAnimation
import com.asteragram.messenger.TransitionAnimation
import org.telegram.ui.ActionBar.AlertDialog
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.plugins.ui.PluginsActivity
import com.asteragram.messenger.preferences.appearance.AppearancePreferencesActivity
import com.asteragram.messenger.preferences.appearance.AsteraThemePickerActivity
import com.asteragram.messenger.preferences.chats.ChatsPreferencesActivity
import com.asteragram.messenger.preferences.components.HeaderSettingsCell
import com.asteragram.messenger.useSystemIconShape
import com.asteragram.messenger.utils.system.VibratorUtils
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.BuildVars
import org.telegram.messenger.LocaleController.formatPluralString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.LaunchActivity
import org.telegram.ui.ProxyListActivity
import org.telegram.ui.community.CommunitySheet
import java.util.ArrayList

class MainPreferencesActivity : BasePreferencesActivity(), NotificationCenter.NotificationCenterDelegate {

    enum class PreferenceItem {
        HEADER_CELL,
        GENERAL_CATEGORY,
        APPEARANCE_CATEGORY,
        CHATS_CATEGORY,
        PLUGINS_CATEGORY,
        CHANNEL,
        FORUM,
        COMMUNITY,
        GHOST_CATEGORY,
        PROXY_CATEGORY,
        ARCHIVE_CATEGORY,
        THEME_CATEGORY,
        DESIGN_CATEGORY,
        YEAR_RECAP;

        val id: Int = ordinal + 1
    }

    private lateinit var headerSettingsCell: HeaderSettingsCell
    private lateinit var versionFooter: TextView
    private var communityRequested = false

    override fun getTitle(): String = getString(R.string.Preferences)
    override fun needHideTitle(): Boolean = true

    override fun onFragmentCreate(): Boolean {
        notificationCenter.addWeakObserver(this, NotificationCenter.chatInfoDidLoad)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        notificationCenter.removeObserver(this, NotificationCenter.chatInfoDidLoad)
        super.onFragmentDestroy()
    }

    override fun createView(context: Context): View {
        headerSettingsCell = HeaderSettingsCell(context)
        versionFooter = TextView(context).apply {
            text = AppUtils.getVersionAttributionText()
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText4))
            setPadding(dp(20f), dp(12f), dp(20f), dp(16f))
        }
        fragmentView = super.createView(context)
        // Fixed card shape for this page only; the removed sections setting stays disabled.
        listView.setSections(dp(12f), dp(18f).toFloat(), false)
        if (parentLayout?.isRightLayout == true) actionBar.setBackButtonImage(R.drawable.ic_ab_close)
        if (findChannel()?.min != false) {
            messagesController.userNameResolver.resolve(CHANNEL_USERNAME) { }
        }
        return fragmentView
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustomShadow(headerSettingsCell, LayoutHelper.WRAP_CONTENT).setId(PreferenceItem.HEADER_CELL.id))

        fun addCard(item: PreferenceItem, title: Int, icon: Int, alias: String, summary: Int = 0) {
            items.add(uButton(
                item, getString(title), icon,
                subtext = if (summary == 0) null else getString(summary),
                showDivider = false,
                linkAlias = alias
            ))
            // A native shadow item ends the previous rounded section instead of keeping rows in one group.
            items.add(UItem.asShadow())
        }

        addCard(PreferenceItem.THEME_CATEGORY, R.string.AsteraThemePicker, R.drawable.msg_theme, "asteraTheme", R.string.AsteraThemePickerSummary)
        addCard(PreferenceItem.DESIGN_CATEGORY, R.string.AsteraDesignTitle, R.drawable.msg_photo_settings, "asteraDesign", R.string.AsteraDesignSummary)
        if (AsteraHolidaySeason.isActive()) {
            addCard(PreferenceItem.YEAR_RECAP, R.string.AsteraYearRecapTitle, R.drawable.msg_stats, "yearRecap", R.string.AsteraYearRecapSummary)
        }
        addCard(PreferenceItem.APPEARANCE_CATEGORY, R.string.Appearance, R.drawable.msg_theme, "appearance", R.string.AsteraCardAppearanceSummary)
        addCard(PreferenceItem.CHATS_CATEGORY, R.string.SearchAllChatsShort, R.drawable.msg_discussion, "chats", R.string.AsteraCardChatsSummary)
        addCard(PreferenceItem.GENERAL_CATEGORY, R.string.General, R.drawable.msg_media, "general", R.string.AsteraCardGeneralSummary)
        addCard(PreferenceItem.GHOST_CATEGORY, R.string.AsteraGhostMode, R.drawable.msg_secret, "ghostMode", R.string.AsteraGhostCardSummary)
        addCard(PreferenceItem.PROXY_CATEGORY, R.string.Proxy, R.drawable.msg2_data, "proxy", R.string.AsteraProxySummary)
        addCard(PreferenceItem.ARCHIVE_CATEGORY, R.string.AsteraDeletedArchive, R.drawable.msg_delete, "deletedArchive", R.string.AsteraDeletedArchiveSummary)
        if (PluginsController.isPluginEngineSupported()) {
            addCard(PreferenceItem.PLUGINS_CATEGORY, R.string.Plugins, R.drawable.msg_plugins, "plugins", R.string.AsteraSettingsPluginsSummary)
        }
        addCard(PreferenceItem.CHANNEL, R.string.AsteraSettingsOfficialChannel, R.drawable.msg_channel, "channel")
        items.add(UItem.asCustomShadow(versionFooter, LayoutHelper.WRAP_CONTENT))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > PreferenceItem.entries.size) return
        val clickedItem = PreferenceItem.entries[item.id - 1]
        when (clickedItem) {
            PreferenceItem.HEADER_CELL -> if (!BuildVars.PM_BUILD) (parentActivity as? LaunchActivity)?.checkAppUpdate(true)
            PreferenceItem.GENERAL_CATEGORY -> presentFragment(GeneralPreferencesActivity())
            PreferenceItem.APPEARANCE_CATEGORY -> presentFragment(AppearancePreferencesActivity())
            PreferenceItem.CHATS_CATEGORY -> presentFragment(ChatsPreferencesActivity())
            PreferenceItem.PLUGINS_CATEGORY -> presentFragment(PluginsActivity())
            PreferenceItem.GHOST_CATEGORY -> presentFragment(GhostPreferencesActivity())
            PreferenceItem.PROXY_CATEGORY -> presentFragment(ProxyListActivity())
            PreferenceItem.ARCHIVE_CATEGORY -> presentFragment(org.telegram.ui.DeletedMessagesActivity())
            PreferenceItem.THEME_CATEGORY -> presentFragment(AsteraThemePickerActivity())
            PreferenceItem.DESIGN_CATEGORY -> showDesignDialog()
            PreferenceItem.YEAR_RECAP -> if (AsteraHolidaySeason.isActive()) presentFragment(AsteraYearRecapActivity(currentAccount))
            PreferenceItem.CHANNEL -> messagesController.openByUserName(CHANNEL_USERNAME, this, 1)
            PreferenceItem.FORUM -> messagesController.openByUserName(FORUM_USERNAME, this, 1)
            PreferenceItem.COMMUNITY -> {
                requestCommunity()
                val community = findCommunity()
                if (community != null) {
                    showDialog(CommunitySheet(this, community.id))
                } else {
                    showCommunityOptions(view)
                }
            }
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        if (item.id <= 0 || item.id > PreferenceItem.entries.size) return false
        val clickedItem = PreferenceItem.entries[item.id - 1]
        if (clickedItem == PreferenceItem.HEADER_CELL) {
            useSystemIconShape = !useSystemIconShape
            view.performHapticFeedback(VibratorUtils.getType(HapticFeedbackConstants.KEYBOARD_TAP), HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
            view.invalidate()
            return true
        }
        return super.onLongClick(item, view, position, x, y)
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (id != NotificationCenter.chatInfoDidLoad) return
        val chatFull = args.getOrNull(0) as? TLRPC.ChatFull ?: return
        val source = findChat(COMMUNITY_SOURCE_USERNAME) ?: return
        if (chatFull.id == source.id || chatFull.id == source.linked_community_id) {
            findCommunity()?.let { if (chatFull.id == source.id) loadCommunityInfo(it) }
            listView.adapter?.update(true)
        }
    }

    private fun showCommunityOptions(view: View) {
        ItemOptions.makeOptions(this, view).apply {
            add(R.drawable.msg_channel, getString(R.string.ProfileChannel)) {
                messagesController.openByUserName(CHANNEL_USERNAME, this@MainPreferencesActivity, 1)
            }
            add(R.drawable.msg_groups, getString(R.string.SearchAllChatsShort)) {
                messagesController.openByUserName(FORUM_USERNAME, this@MainPreferencesActivity, 1)
            }
            setScrimViewBackground(listView.getClipBackground(view))
            setDismissOnMoveOutside(true)
            show()
        }
    }

    private fun findChat(username: String): TLRPC.Chat? = messagesController.getUserOrChat(username) as? TLRPC.Chat

    private fun findChannel(): TLRPC.Chat? = findChat(CHANNEL_USERNAME)

    private fun findCommunity(): TLRPC.Chat? =
        findChat(COMMUNITY_SOURCE_USERNAME)?.linked_community_id?.takeIf { it != 0L }?.let(messagesController::getChat)

    private fun requestCommunity() {
        if (communityRequested) return
        communityRequested = true
        val source = findChat(COMMUNITY_SOURCE_USERNAME)
        if (source != null) {
            requestCommunity(source)
            return
        }
        messagesController.userNameResolver.resolve(COMMUNITY_SOURCE_USERNAME) { _ ->
            val resolved = findChat(COMMUNITY_SOURCE_USERNAME) ?: return@resolve
            requestCommunity(resolved)
            listView.adapter?.update(true)
        }
    }

    private fun requestCommunity(source: TLRPC.Chat) {
        if (source.linked_community_id == 0L) return
        val community = messagesController.getChat(source.linked_community_id)
        if (community == null) {
            messagesController.loadFullChat(source.id, classGuid, false)
        } else {
            loadCommunityInfo(community)
        }
    }

    private fun loadCommunityInfo(community: TLRPC.Chat) {
        if (messagesController.getChatFull(community.id) == null) {
            messagesController.loadFullChat(community.id, classGuid, false)
        }
    }

    // AsteraGram: the Design picker — Glassmorphism (default) or Material 3 Expressive — lives here
    // as its own top-level item in mod settings, driving ExteraConfig.asteraDesignMode.
    private fun showDesignDialog() {
        val ctx = context ?: return
        val options = arrayOf<CharSequence>(
            getString(R.string.AsteraDesignGlass),
            getString(R.string.AsteraDesignMaterial3)
        )
        AlertDialog.Builder(ctx, resourceProvider).apply {
            setTitle(getString(R.string.AsteraDesignTitle))
            setItems(options) { _, which ->
                if (asteraDesignMode != which) {
                    asteraDesignMode = which
                    if (which == 1) {
                        transitionAnimation = TransitionAnimation.SPRING
                    }
                    try {
                        parentLayout?.rebuildFragments(0)
                    } catch (_: Exception) {}
                    listView.adapter?.update(true)
                }
            }
            setNegativeButton(getString(R.string.Cancel), null)
        }.let { showDialog(it.create()) }
    }

    override fun clipListToPadding(): Boolean = true

    private companion object {
        const val CHANNEL_USERNAME = "astera_gram"
        const val FORUM_USERNAME = "exteraForum"
        const val COMMUNITY_SOURCE_USERNAME = "exteraDevLog"
    }
}
