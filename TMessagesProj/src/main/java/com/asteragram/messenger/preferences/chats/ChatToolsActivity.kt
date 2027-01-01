package com.asteragram.messenger.preferences.chats

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.View
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.HomeSegment
import com.asteragram.messenger.preferences.home.PageBox
import com.asteragram.messenger.preferences.home.PageChips
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageSlider
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.ToolScenes
import com.asteragram.messenger.utils.ui.PopupUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.ThemePreviewMessagesCell
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.PermissionRequest
import org.telegram.ui.Components.SwipeGestureSettingsView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Dictation.DictationAsr
import org.telegram.ui.Dictation.SpeechSettingsActivity
import org.telegram.ui.LiteModeSettingsActivity
import org.telegram.ui.PeerColorActivity
import org.telegram.ui.StickersActivity
import org.telegram.ui.ThemeActivity
import org.telegram.ui.WallpapersListActivity
import org.telegram.ui.web.WebBrowserSettings
import java.util.ArrayList

/** AsteraGram: the settings of Telegram's chats, in the place of ThemeActivity.THEME_TYPE_BASIC. */
class ChatToolsActivity : BasePreferencesActivity(), NotificationCenter.NotificationCenterDelegate {

    /** @param row the name of the row in the old page: the links of Telegram know it */
    private enum class Item(val row: String, val rare: Boolean = false) {
        TEXT_SIZE("textSizeRow"),
        CORNERS("bubbleRadiusRow"),
        WALLPAPER("backgroundRow"),
        NIGHT("nightThemeRow"),
        THEMES("themeListRow2"),
        LINES("chatListRow"),
        SWIPE("swipeGestureRow"),
        NEXT_MEDIA("nextMediaTapRow"),
        RAISE_LISTEN("raiseToListenRow"),
        RAISE_SPEAK("raiseToSpeakRow"),
        PAUSE_RECORD("pauseOnRecordRow"),
        PAUSE_MEDIA("pauseOnMediaRow"),
        POWER("liteModeRow"),
        STICKERS("stickersRow"),
        BROWSER("browserRow"),
        MORE(""),
        SHARE("directShareRow", true),
        ENTER("sendByEnterRow", true),
        COLOR("changeUserColor", true),
        MIC("bluetoothScoRow", true),
        DISTANCE("distanceRow", true),
        SPEECH("speechRow", true),
        SENSITIVE("sensitiveContentRow", true),
        RESET("", true);

        val id get() = ordinal + 1
    }

    private class Swipe(val action: Int, val icon: PageIcon, val title: Int)

    private val swipes = listOf(
        Swipe(SwipeGestureSettingsView.SWIPE_GESTURE_ARCHIVE, PageIcon.ARCHIVE, R.string.AsteraSwipeArchive),
        Swipe(SwipeGestureSettingsView.SWIPE_GESTURE_PIN, PageIcon.PIN, R.string.AsteraSwipePin),
        Swipe(SwipeGestureSettingsView.SWIPE_GESTURE_MUTE, PageIcon.BELL, R.string.AsteraSwipeMute),
        Swipe(SwipeGestureSettingsView.SWIPE_GESTURE_READ, PageIcon.READ, R.string.AsteraSwipeRead),
        Swipe(SwipeGestureSettingsView.SWIPE_GESTURE_DELETE, PageIcon.BIN, R.string.AsteraSwipeDelete),
    )

    private lateinit var messages: ThemePreviewMessagesCell
    private lateinit var size: PageSlider
    private lateinit var corners: PageSlider
    private lateinit var lines: ToolScenes.Lines
    private lateinit var linesSwitch: HomeSegment
    private lateinit var linesBox: PageBox
    private lateinit var linesChoice: PageBox
    private lateinit var swipe: ToolScenes.Swipe
    private lateinit var swipeBox: PageBox
    private lateinit var swipeChips: PageChips
    private var moreOpen = false
    private var highlight: Item? = null

    override fun getTitle(): String = getString(R.string.AsteraChatTools)

    override val pageTint get() = PageTint.CHAT_TOOLS

    /** The link of Telegram to the content for adults. */
    fun highlightSensitive(): ChatToolsActivity = apply {
        moreOpen = true
        highlight = Item.SENSITIVE
    }

    override fun onFragmentCreate(): Boolean {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.didSetNewWallpapper)
        notificationCenter.addObserver(this, NotificationCenter.contentSettingsLoaded)
        notificationCenter.addObserver(this, NotificationCenter.webBrowserSettingsUpdate)
        notificationCenter.addObserver(this, NotificationCenter.dialogFiltersUpdated)
        if (messagesController.contentSettings == null) messagesController.getContentSettings { updateList() }
        Theme.loadRemoteThemes(currentAccount, true)
        Theme.checkCurrentRemoteTheme(true)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.didSetNewWallpapper)
        notificationCenter.removeObserver(this, NotificationCenter.contentSettingsLoaded)
        notificationCenter.removeObserver(this, NotificationCenter.webBrowserSettingsUpdate)
        notificationCenter.removeObserver(this, NotificationCenter.dialogFiltersUpdated)
        super.onFragmentDestroy()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (fragmentView == null) return
        when (id) {
            NotificationCenter.didSetNewWallpapper -> messages.invalidate()
            NotificationCenter.dialogFiltersUpdated -> showSwipe(false)
            else -> updateList()
        }
    }

    private fun updateList() {
        if (fragmentView != null) listView.adapter?.update(true)
    }

    override fun createView(context: Context): View {
        val colors = pageColors
        messages = ThemePreviewMessagesCell(context, parentLayout, 0)
        messages.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        size = PageSlider(context, 12, 30, SharedConfig.fontSize, colors) { value, _ -> setTextSize(value) }.title(getString(R.string.AsteraToolsSize))
        corners = PageSlider(context, 0, 17, SharedConfig.bubbleRadius, colors) { value, _ -> setCorners(value) }.title(getString(R.string.AsteraToolsCorners))

        lines = ToolScenes.Lines(context)
        linesSwitch = HomeSegment(context, arrayOf<CharSequence>(getString(R.string.AsteraToolsTwoLines), getString(R.string.AsteraToolsThreeLines)), false, 50, resourceProvider) { index, _ ->
            lines.setThree(index == 1)
            SharedConfig.setUseThreeLinesLayout(index == 1)
        }
        linesSwitch.setColors(colors)
        linesSwitch.setSelected(if (SharedConfig.useThreeLinesLayout) 1 else 0, false)
        lines.setColors(colors)
        lines.setThree(SharedConfig.useThreeLinesLayout)

        linesBox = PageBox(context, null, lines, colors)
        linesChoice = PageBox(context, null, linesSwitch, colors)

        swipe = ToolScenes.Swipe(context)
        swipe.setColors(colors)
        swipeBox = PageBox(context, null, swipe, colors)
        makeSwipeChips()
        showSwipe(false)

        val view = super.createView(context)
        highlight?.let { item ->
            highlight = null
            AndroidUtilities.runOnUIThread({ if (fragmentView != null) scrollToItem(item.id) }, 250)
        }
        return view
    }

    override fun onResume() {
        super.onResume()
        messages.invalidate()
    }

    // the text and the corners

    private fun setTextSize(value: Int) {
        if (value == SharedConfig.fontSize) return
        SharedConfig.fontSize = value
        SharedConfig.fontSizeIsDefault = false
        ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Activity.MODE_PRIVATE).edit().putInt("fons_size", value).apply()
        Theme.createCommonMessageResources()
        remakeMessages()
    }

    private fun setCorners(value: Int) {
        if (value == SharedConfig.bubbleRadius) return
        SharedConfig.bubbleRadius = value
        MessagesController.getGlobalMainSettings().edit().putInt("bubbleRadius", value).apply()
        remakeMessages()
    }

    private fun remakeMessages() {
        messages.cells.filterNotNull().forEach {
            it.messageObject?.resetLayout()
            it.requestLayout()
        }
        messages.invalidate()
    }

    // the swipe

    private val hasFolders get() = messagesController.dialogFilters.size > 1

    private fun makeSwipeChips() {
        val folder = swipes.size
        swipeChips = PageChips(context, pageColors) { index, _ ->
            SharedConfig.updateChatListSwipeSetting(if (index == folder) SwipeGestureSettingsView.SWIPE_GESTURE_FOLDERS else swipes[index].action)
            showSwipe(true)
        }
        swipes.forEach { swipeChips.add(getString(it.title), it.icon) }
        swipeChips.add(getString(if (hasFolders) R.string.AsteraSwipeFolder else R.string.AsteraSwipeNothing), if (hasFolders) PageIcon.DATA else PageIcon.ARROW)
    }

    private fun showSwipe(animated: Boolean) {
        val action = SharedConfig.getChatSwipeAction(currentAccount)
        val index = swipes.indexOfFirst { it.action == action }.let { if (it < 0) swipes.size else it }
        swipeChips.setSelected(index, animated)
        val chosen = swipes.getOrNull(index)
        swipe.setAction(
            index,
            chosen?.icon ?: if (hasFolders) PageIcon.DATA else PageIcon.ARROW,
            getString(chosen?.title ?: if (hasFolders) R.string.AsteraSwipeFolder else R.string.AsteraSwipeNothing),
            animated
        )
    }

    // the list

    private fun nightValue(): String = when (Theme.selectedAutoNightType) {
        Theme.AUTO_NIGHT_TYPE_NONE -> getString(R.string.AsteraToolsOff)
        Theme.AUTO_NIGHT_TYPE_SCHEDULED -> getString(R.string.AutoNightScheduled)
        Theme.AUTO_NIGHT_TYPE_SYSTEM -> getString(R.string.AutoNightSystemDefault)
        else -> getString(R.string.AutoNightAdaptive)
    }

    private val distances get() = arrayOf<CharSequence>(getString(R.string.DistanceUnitsAutomatic), getString(R.string.DistanceUnitsKilometers), getString(R.string.DistanceUnitsMiles))

    private val microphones get() = arrayOf<CharSequence>(getString(R.string.MicrophoneForVoiceMessagesBuiltIn), getString(R.string.MicrophoneForVoiceMessagesSco))

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustom(messages))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustom(Item.TEXT_SIZE.id, size))
        items.add(UItem.asCustom(Item.CORNERS.id, corners))
        items.add(PageText.Factory.gap())
        items.add(uLink(Item.WALLPAPER, PageIcon.IMAGE, getString(R.string.AsteraToolsWallpaper), subtext = getString(R.string.AsteraToolsWallpaperInfo), linkAlias = "wallpaper"))
        items.add(uLink(Item.NIGHT, PageIcon.MOON, getString(R.string.AsteraToolsNight), nightValue(), getString(R.string.AsteraToolsNightInfo), linkAlias = "nightMode"))
        items.add(uLink(Item.THEMES, PageIcon.PEN, getString(R.string.AsteraToolsThemes), subtext = getString(R.string.AsteraToolsThemesInfo), linkAlias = "telegramThemes"))

        items.add(PageText.Factory.section(getString(R.string.ChatList)))
        items.add(UItem.asCustom(Item.LINES.id, linesBox))
        items.add(UItem.asCustom(linesChoice))

        items.add(PageText.Factory.section(getString(R.string.AsteraToolsSwipe)))
        items.add(UItem.asCustom(Item.SWIPE.id, swipeBox))
        items.add(UItem.asCustom(swipeChips))

        items.add(PageText.Factory.section(getString(R.string.AsteraToolsSound)))
        items.add(uSwitch(Item.NEXT_MEDIA, PageIcon.PLAY, getString(R.string.AsteraToolsNextMedia), SharedConfig.nextMediaTap, linkAlias = "nextMedia"))
        items.add(uSwitch(Item.RAISE_LISTEN, PageIcon.EAR, getString(R.string.AsteraToolsRaiseListen), SharedConfig.raiseToListen, linkAlias = "raiseToListen"))
        if (SharedConfig.raiseToListen) {
            items.add(uSwitch(Item.RAISE_SPEAK, PageIcon.SENDER, getString(R.string.AsteraToolsRaiseSpeak), SharedConfig.raiseToSpeak, linkAlias = "raiseToSpeak"))
        }
        items.add(uSwitch(Item.PAUSE_RECORD, PageIcon.PAUSE, getString(R.string.AsteraToolsPauseRecord), SharedConfig.pauseMusicOnRecord, linkAlias = "pauseOnRecord"))
        items.add(uSwitch(Item.PAUSE_MEDIA, PageIcon.NOTE, getString(R.string.AsteraToolsPauseMedia), SharedConfig.pauseMusicOnMedia, linkAlias = "pauseOnMedia"))

        items.add(PageText.Factory.gap())
        items.add(uLink(Item.POWER, PageIcon.LEAF, getString(R.string.AsteraToolsPower), linkAlias = "powerSaving"))
        items.add(uLink(Item.STICKERS, PageIcon.STICKER, getString(R.string.AsteraToolsStickers), linkAlias = "stickers"))
        items.add(uLink(Item.BROWSER, PageIcon.GLOBE, getString(R.string.AsteraToolsBrowser), getString(if (messagesController.isWebBrowserInAppEnabled) R.string.AsteraToolsOn else R.string.AsteraToolsOff), linkAlias = "browser"))

        items.add(PageText.Factory.gap())
        items.add(uLink(Item.MORE, PageIcon.GEAR, getString(R.string.AsteraMore), getString(if (moreOpen) R.string.AsteraMoreHide else R.string.AsteraMoreShow), getString(R.string.AsteraMoreInfo), searchable = false))
        // the search knows them while they are hidden
        val rare = ArrayList<UItem>()
        rare.add(uSwitch(Item.SHARE, PageIcon.SHARE, getString(R.string.AsteraToolsShare), SharedConfig.directShare))
        rare.add(uSwitch(Item.ENTER, PageIcon.RETURN, getString(R.string.AsteraToolsEnter), MessagesController.getGlobalMainSettings().getBoolean("send_by_enter", false)))
        rare.add(uLink(Item.COLOR, PageIcon.USER, getString(R.string.AsteraToolsColor), subtext = getString(R.string.AsteraToolsColorInfo)))
        rare.add(uLink(Item.MIC, PageIcon.BLUETOOTH, getString(R.string.AsteraToolsMic), microphones[if (SharedConfig.recordViaSco) 1 else 0]))
        rare.add(uLink(Item.DISTANCE, PageIcon.RULER, getString(R.string.AsteraToolsDistance), distances[SharedConfig.distanceSystemType.coerceIn(0, 2)]))
        if (DictationAsr.isSupported()) {
            rare.add(uLink(Item.SPEECH, PageIcon.TYPING, getString(R.string.SpeechToTextPageTitle), subtext = getString(R.string.SpeechToTextDictationRowSubtitle)))
        }
        if (messagesController.contentSettings?.sensitive_can_change == true) {
            rare.add(uSwitch(Item.SENSITIVE, PageIcon.EYE, getString(R.string.ShowSensitiveContent), messagesController.showSensitiveContent(), getString(R.string.ShowSensitiveContentInfo)))
        }
        rare.add(uLink(Item.RESET, PageIcon.RESET, getString(R.string.AsteraToolsReset), subtext = getString(R.string.AsteraToolsResetInfo), searchable = false))
        if (moreOpen) items.addAll(rare)
        items.add(PageText.Factory.gap(24))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (Item.entries.getOrNull(item.id - 1) ?: return) {
            Item.WALLPAPER -> presentFragment(WallpapersListActivity(WallpapersListActivity.TYPE_ALL))
            Item.NIGHT -> presentFragment(ThemeActivity(ThemeActivity.THEME_TYPE_NIGHT))
            Item.THEMES -> presentFragment(ThemeActivity(ThemeActivity.THEME_TYPE_THEMES_BROWSER))
            Item.NEXT_MEDIA -> toggleBooleanSettingAndRefresh(item) { SharedConfig.toggleNextMediaTap() }
            Item.RAISE_LISTEN -> toggleBooleanSettingAndRefresh(item) { SharedConfig.toggleRaiseToListen() }
            Item.RAISE_SPEAK -> toggleBooleanSettingAndRefresh(item) { SharedConfig.toggleRaiseToSpeak() }
            Item.PAUSE_RECORD -> toggleBooleanSettingAndRefresh(item) { SharedConfig.togglePauseMusicOnRecord() }
            Item.PAUSE_MEDIA -> toggleBooleanSettingAndRefresh(item) { SharedConfig.togglePauseMusicOnMedia() }
            Item.POWER -> presentFragment(LiteModeSettingsActivity())
            Item.STICKERS -> presentFragment(StickersActivity(MediaDataController.TYPE_IMAGE, null))
            Item.BROWSER -> presentFragment(WebBrowserSettings(null))
            Item.MORE -> {
                moreOpen = !moreOpen
                updateList()
            }
            Item.SHARE -> toggleBooleanSettingAndRefresh(item) { SharedConfig.toggleDirectShare() }
            Item.ENTER -> toggleBooleanSettingAndRefresh(item) { MessagesController.getGlobalMainSettings().edit().putBoolean("send_by_enter", it).apply() }
            Item.COLOR -> presentFragment(PeerColorActivity(0).setOnApplied(this))
            Item.MIC -> showListDialog(item, microphones, getString(R.string.AsteraToolsMic), if (SharedConfig.recordViaSco) 1 else 0, PopupUtils.OnItemClickListener { chooseMicrophone(it == 1) })
            Item.DISTANCE -> showListDialog(item, distances, getString(R.string.AsteraToolsDistance), SharedConfig.distanceSystemType.coerceIn(0, 2), PopupUtils.OnItemClickListener { SharedConfig.setDistanceSystemType(it) })
            Item.SPEECH -> presentFragment(SpeechSettingsActivity())
            Item.SENSITIVE -> toggleSensitive()
            Item.RESET -> {
                setTextSize(if (AndroidUtilities.isTablet()) 18 else 16)
                setCorners(17)
                size.setValue(SharedConfig.fontSize)
                corners.setValue(SharedConfig.bubbleRadius)
                listView.smoothScrollToPosition(0)
            }
            else -> Unit
        }
    }

    private fun chooseMicrophone(bluetooth: Boolean) {
        val set = { value: Boolean ->
            SharedConfig.recordViaSco = value
            SharedConfig.saveConfig()
            updateList()
        }
        if (!bluetooth || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            set(bluetooth)
            return
        }
        PermissionRequest.ensurePermission(R.raw.permission_request_microphone, R.string.PermissionNoBluetoothWithHint, Manifest.permission.BLUETOOTH_CONNECT) { set(it) }
    }

    private fun toggleSensitive() {
        if (messagesController.showSensitiveContent()) {
            messagesController.setContentSettings(false)
            updateList()
            return
        }
        showDialog(
            AlertDialog.Builder(context, resourceProvider)
                .setTitle(getString(R.string.ConfirmSensitiveContentTitle))
                .setMessage(getString(R.string.ConfirmSensitiveContentText))
                .setPositiveButton(getString(R.string.Confirm)) { _, _ ->
                    ThemeActivity.verifyAge(context, currentAccount, { passed ->
                        if (passed) {
                            messagesController.setContentSettings(true)
                            updateList()
                        } else {
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.AgeVerificationFailedTitle), getString(R.string.AgeVerificationFailedText)).show()
                        }
                    }, resourceProvider)
                }
                .setNegativeButton(getString(R.string.Cancel), null)
                .create()
        )
    }

    /** Opens a row by the name it had on the page of Telegram. */
    fun openRow(row: String) {
        val name = if (row == "themeHeaderRow") Item.THEMES.row else row.replace("HeaderRow", "Row")
        val item = Item.entries.firstOrNull { it.row == name } ?: return
        if (fragmentView == null) {
            highlight = item
            moreOpen = moreOpen || item.rare
            return
        }
        scrollToItem(item.id)
    }

    override fun scrollToItem(itemId: Int) {
        if (fragmentView != null && !moreOpen && Item.entries.getOrNull(itemId - 1)?.rare == true) {
            moreOpen = true
            listView.adapter?.update(false)
        }
        super.scrollToItem(itemId)
    }
}
