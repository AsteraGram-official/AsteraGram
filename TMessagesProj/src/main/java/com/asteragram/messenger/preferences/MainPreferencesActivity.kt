/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.preferences

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.pm.PackageInfoCompat
import androidx.recyclerview.widget.RecyclerView
import com.asteragram.messenger.appicons.AppIconController
import com.asteragram.messenger.appicons.AppIconPreviewLoader
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.plugins.ui.PluginsActivity
import com.asteragram.messenger.preferences.appearance.AppearancePreferencesActivity
import com.asteragram.messenger.preferences.appearance.AsteraThemePickerActivity
import com.asteragram.messenger.preferences.appearance.AsteraThemePreset
import com.asteragram.messenger.preferences.appearance.MyStyleActivity
import com.asteragram.messenger.preferences.chats.ChatsPreferencesActivity
import com.asteragram.messenger.preferences.chats.DeletedMessagesActivity
import com.asteragram.messenger.preferences.chats.DeletedMessagesLookActivity
import com.asteragram.messenger.preferences.home.HomeHeader
import com.asteragram.messenger.preferences.home.HomeTile
import com.asteragram.messenger.preferences.home.HomeTiles
import com.asteragram.messenger.preferences.utils.IconShapeHelper
import com.asteragram.messenger.useSystemIconShape
import com.asteragram.messenger.utils.AppUtils
import com.asteragram.messenger.utils.system.VibratorUtils
import com.asteragram.messenger.utils.ui.AsteraReveal
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.BuildVars
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.browser.Browser
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl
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
        STYLE_CATEGORY,
        DELETED_LOOK,
        REPOSITORY;

        val id: Int = ordinal + 1
    }

    private lateinit var tiles: HomeTiles
    private lateinit var header: HomeHeader
    private var ownIcon: Bitmap? = null
    private var ownPlane: Bitmap? = null
    private var topInset = AndroidUtilities.statusBarHeight
    private var entered = false
    private var communityRequested = false

    override fun getTitle(): String = getString(R.string.Preferences)
    // the name of the app is on the page itself, and goes to the top with the scroll
    override fun needHideTitle(): Boolean = false
    override fun clipListToPadding(): Boolean = false

    override fun onFragmentCreate(): Boolean {
        notificationCenter.addWeakObserver(this, NotificationCenter.chatInfoDidLoad)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        notificationCenter.removeObserver(this, NotificationCenter.chatInfoDidLoad)
        super.onFragmentDestroy()
    }

    override fun createView(context: Context): View {
        registerLinks()
        tiles = HomeTiles(context, currentAccount, AppUtils.getVersionAttributionText(), PluginsController.isPluginEngineSupported(), resourceProvider, object : HomeTiles.Delegate {
            override fun onOpen(page: HomeTiles.Page, tile: HomeTile) = open(itemOf(page), tile)
            override fun onThemePicked(index: Int, from: View) = pickTheme(index, from)
            override fun getSelectedTheme(): Int = when (AsteraThemePreset.selected()) {
                AsteraThemePreset.NOIR -> HomeTiles.THEME_BLACK
                AsteraThemePreset.CLOUD -> HomeTiles.THEME_WHITE
                AsteraThemePreset.TELEGRAM -> HomeTiles.THEME_TELEGRAM
            }
        })
        val contentView = super.createView(context) as FrameLayout
        actionBar.setTitle("")
        actionBar.setDrawGlassTitle(false)
        if (parentLayout?.isRightLayout == true) actionBar.setBackButtonImage(R.drawable.ic_ab_close)

        header = createHeader(context)
        contentView.addView(header, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP))
        tiles.layout.setList(listView)
        listView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = onListMoved()
        })
        listView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> onListMoved() }

        if (findChannel()?.min != false) {
            messagesController.userNameResolver.resolve(CHANNEL_USERNAME) { }
        }
        return contentView
    }

    private fun createHeader(context: Context): HomeHeader {
        val app = context.applicationContext
        val version = StringBuilder(BuildVars.BUILD_VERSION_STRING)
        try {
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            version.append(" (").append(PackageInfoCompat.getLongVersionCode(info)).append(")")
        } catch (e: Exception) {
            FileLog.e(e)
        }
        val glass = baseSimpleGlass.factory
        val colors = BlurredBackgroundProviderImpl.topPanelChatActivity(resourceProvider)
        ownIcon = BitmapFactory.decodeResource(context.resources, R.drawable.astera_icon_base)
        ownPlane = BitmapFactory.decodeResource(context.resources, R.drawable.asteragram_mark, BitmapFactory.Options().apply { inSampleSize = 2 })
        return HomeHeader(
            context,
            ownIcon,
            ownPlane,
            getString(R.string.exteraAppName),
            version.toString(),
            { size -> IconShapeHelper.getFinalIconShapePath(size, size, size / 4f) },
            ActionBar.getCurrentActionBarHeight(),
            resourceProvider,
            { owner -> glass.create(owner).setColorProvider(colors).setRadius(dp(23f).toFloat()).setPadding(dp(6f)) },
            dp(6f)
        ).apply {
            setInsetTop(topInset, ActionBar.getCurrentActionBarHeight())
            setOnClickListener {
                if (!BuildVars.PM_BUILD) (parentActivity as? LaunchActivity)?.checkAppUpdate(true)
            }
            setOnLongClickListener { view ->
                useSystemIconShape = !useSystemIconShape
                view.performHapticFeedback(VibratorUtils.getType(HapticFeedbackConstants.KEYBOARD_TAP), HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
                updateShape()
                true
            }
        }
    }

    /** The header has the icon that the app has on the phone. */
    private fun showIcon() {
        val icon = AppIconController.getSelectedIcon()
        if (icon.isDefault) {
            header.setIcon(ownIcon, ownPlane)
            return
        }
        val size = dp(112f)
        val cached = AppIconPreviewLoader.getCached(icon, size)
        if (cached != null) {
            header.setIcon(cached, null)
        } else {
            AppIconPreviewLoader.load(icon, size) { loaded, _, bitmap ->
                if (bitmap != null && loaded.id == AppIconController.getSelectedIcon().id) header.setIcon(bitmap, null)
            }
        }
    }

    /** The tiles are not rows of the list, but the search and the links to settings know them as rows. */
    private fun registerLinks() {
        fun link(item: PreferenceItem, title: Int, icon: Int, alias: String) {
            uButton(item, getString(title), icon, linkAlias = alias)
        }
        link(PreferenceItem.THEME_CATEGORY, R.string.AsteraThemePicker, R.drawable.msg_theme, "asteraTheme")
        link(PreferenceItem.STYLE_CATEGORY, R.string.AsteraMyStyle, R.drawable.msg_colors, "myStyle")
        link(PreferenceItem.APPEARANCE_CATEGORY, R.string.Appearance, R.drawable.msg_theme, "appearance")
        link(PreferenceItem.CHATS_CATEGORY, R.string.SearchAllChatsShort, R.drawable.msg_discussion, "chats")
        link(PreferenceItem.GENERAL_CATEGORY, R.string.General, R.drawable.msg_media, "general")
        link(PreferenceItem.GHOST_CATEGORY, R.string.AsteraGhostMode, R.drawable.msg_secret, "ghostMode")
        link(PreferenceItem.PROXY_CATEGORY, R.string.Proxy, R.drawable.msg2_data, "proxy")
        link(PreferenceItem.ARCHIVE_CATEGORY, R.string.AsteraDeletedArchive, R.drawable.msg_delete, "deletedArchive")
        link(PreferenceItem.DELETED_LOOK, R.string.AsteraDeletedLook, R.drawable.msg_customize, "deletedLook")
        if (PluginsController.isPluginEngineSupported()) {
            link(PreferenceItem.PLUGINS_CATEGORY, R.string.Plugins, R.drawable.msg_plugins, "plugins")
        }
        link(PreferenceItem.CHANNEL, R.string.AsteraSettingsOfficialChannel, R.drawable.msg_channel, "channel")
        link(PreferenceItem.REPOSITORY, R.string.AsteraRepository, R.drawable.msg_link2, "repository")
        link(PreferenceItem.FORUM, R.string.AsteraForum, R.drawable.msg_groups, "forum")
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustomShadow(tiles.layout, LayoutHelper.WRAP_CONTENT).setChecked(true).setId(PreferenceItem.HEADER_CELL.id))
    }

    private fun itemOf(page: HomeTiles.Page): PreferenceItem = when (page) {
        HomeTiles.Page.THEME -> PreferenceItem.THEME_CATEGORY
        HomeTiles.Page.STYLE -> PreferenceItem.STYLE_CATEGORY
        HomeTiles.Page.APPEARANCE -> PreferenceItem.APPEARANCE_CATEGORY
        HomeTiles.Page.GHOST -> PreferenceItem.GHOST_CATEGORY
        HomeTiles.Page.CHATS -> PreferenceItem.CHATS_CATEGORY
        HomeTiles.Page.GENERAL -> PreferenceItem.GENERAL_CATEGORY
        HomeTiles.Page.PROXY -> PreferenceItem.PROXY_CATEGORY
        HomeTiles.Page.ARCHIVE -> PreferenceItem.ARCHIVE_CATEGORY
        HomeTiles.Page.DELETED_LOOK -> PreferenceItem.DELETED_LOOK
        HomeTiles.Page.PLUGINS -> PreferenceItem.PLUGINS_CATEGORY
        HomeTiles.Page.CHANNEL -> PreferenceItem.CHANNEL
        HomeTiles.Page.REPOSITORY -> PreferenceItem.REPOSITORY
        HomeTiles.Page.FORUM -> PreferenceItem.FORUM
    }

    private fun open(item: PreferenceItem, view: View) {
        when (item) {
            PreferenceItem.GENERAL_CATEGORY -> openPage(GeneralPreferencesActivity(), view)
            PreferenceItem.APPEARANCE_CATEGORY -> openPage(AppearancePreferencesActivity(), view)
            PreferenceItem.CHATS_CATEGORY -> openPage(ChatsPreferencesActivity(), view)
            PreferenceItem.PLUGINS_CATEGORY -> openPage(PluginsActivity(), view)
            PreferenceItem.GHOST_CATEGORY -> openPage(GhostPreferencesActivity(), view)
            PreferenceItem.PROXY_CATEGORY -> openPage(ProxyListActivity(), view)
            PreferenceItem.ARCHIVE_CATEGORY -> openPage(DeletedMessagesActivity(), view)
            PreferenceItem.STYLE_CATEGORY -> openPage(MyStyleActivity(), view)
            PreferenceItem.DELETED_LOOK -> openPage(DeletedMessagesLookActivity(), view)
            PreferenceItem.THEME_CATEGORY -> openPage(AsteraThemePickerActivity(), view)
            PreferenceItem.CHANNEL -> messagesController.openByUserName(CHANNEL_USERNAME, this, 1)
            PreferenceItem.FORUM -> Browser.openUrl(parentActivity, FORUM_URL)
            PreferenceItem.REPOSITORY -> Browser.openUrl(parentActivity, REPOSITORY_URL)
            PreferenceItem.COMMUNITY -> {
                requestCommunity()
                val community = findCommunity()
                if (community != null) {
                    showDialog(CommunitySheet(this, community.id))
                } else {
                    showCommunityOptions(view)
                }
            }
            PreferenceItem.HEADER_CELL -> Unit
        }
    }

    /** The page grows out of its tile. */
    private fun openPage(fragment: BaseFragment, view: View) {
        if (view is HomeTile) {
            fragment.asteraReveal = AsteraReveal(view, view.radius, tiles.layout, header)
        }
        presentFragment(fragment)
    }

    private fun pickTheme(index: Int, from: View) {
        val preset = when (index) {
            HomeTiles.THEME_BLACK -> AsteraThemePreset.NOIR
            HomeTiles.THEME_WHITE -> AsteraThemePreset.CLOUD
            else -> AsteraThemePreset.TELEGRAM
        }
        // the bubble gets to its place first: the old colors stay under the new ones as a still picture
        AndroidUtilities.runOnUIThread({
            if (!from.isAttachedToWindow || !preset.apply(this, from)) {
                tiles.refresh(true)
            }
        }, 220)
    }

    private fun onListMoved() {
        tiles.layout.onScroll()
        header.setScrolled(tiles.layout.getScrolled(listView.paddingTop))
    }

    override fun onInsets(left: Int, top: Int, right: Int, bottom: Int) {
        super.onInsets(left, top, right, bottom)
        topInset = top
        header.setInsetTop(top, ActionBar.getCurrentActionBarHeight())
    }

    override fun onResume() {
        super.onResume()
        tiles.refresh(true)
        showIcon()
        tiles.layout.setActive(true)
        header.setActive(true)
    }

    override fun onPause() {
        super.onPause()
        if (!::tiles.isInitialized) return
        tiles.layout.stop()
        header.setActive(false)
    }

    override fun onTransitionAnimationStart(isOpen: Boolean, backward: Boolean) {
        super.onTransitionAnimationStart(isOpen, backward)
        if (isOpen && !backward && !entered) {
            entered = true
            tiles.layout.playEntrance()
            header.playEntrance()
        }
    }

    override fun scrollToItem(itemId: Int) {
        if (!::tiles.isInitialized) return
        val tile = HomeTiles.Page.entries.firstOrNull { itemOf(it).id == itemId }?.let(tiles::get)
        if (tile == null) {
            super.scrollToItem(itemId)
            return
        }
        listView.postDelayed({
            // the middle of the tile to the middle of the page
            layoutManager.scrollToPositionWithOffset(0, listView.height / 2 - tiles.layout.middleOf(tile) - listView.paddingTop)
            listView.postDelayed({ tile.blink() }, 350)
        }, 100)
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

    private companion object {
        const val CHANNEL_USERNAME = "astera_gram"
        const val REPOSITORY_URL = "https://github.com/AsteraGram-official/AsteraGram"
        const val FORUM_URL = "https://t.me/+rOMn_MxtmotjZDFi"
        const val FORUM_USERNAME = "exteraForum"
        const val COMMUNITY_SOURCE_USERNAME = "exteraDevLog"
    }
}
