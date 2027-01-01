/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.preferences.appearance

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.asteragram.messenger.*
import com.asteragram.messenger.appicons.AppIcon
import com.asteragram.messenger.appicons.AppIconController
import com.asteragram.messenger.appicons.AppIconPreviewDrawable
import com.asteragram.messenger.appicons.ui.AppIconsActivity
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.HomeSegment
import com.asteragram.messenger.preferences.home.LookScenes
import com.asteragram.messenger.preferences.home.PageBox
import com.asteragram.messenger.preferences.home.PageChips
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PagePair
import com.asteragram.messenger.preferences.home.PageSlider
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList
import kotlin.math.roundToInt

class AppearancePreferencesActivity : BasePreferencesActivity() {

    companion object {
        private const val APP_ICON_PREVIEW_SIZE_DP = 56
        private const val SNOW_STYLE_CUSTOM = 3
        private const val TILES = 1001
        private const val WINTER = 1002
    }

    enum class AppearanceItem {
        AVATAR_CORNERS_PREVIEW,
        SINGLE_CORNER_RADIUS,
        CHAT_LIST_PREVIEW,
        FORCE_SNOW,
        HIDE_ACTION_BAR_STATUS,
        CENTER_TITLE,
        HIDE_STORIES,
        HIDE_FLOATING_BUTTON,
        HIDE_DIALOGS_SEARCH_BAR,
        SENDER_MINI_AVATARS,
        ACTION_BAR_TITLE,
        RESERVED_12, // Preserve existing setting IDs.
        FOLDERS_PREVIEW,
        TAB_TITLE,
        TAB_COUNTER,
        HIDE_ALL_CHATS,
        APP_NAVIGATION_SETTINGS,
        APP_ICON,
        ICON_PACKS,
        FAB_SHAPE,
        SECTION_RADIUS,
        SEPARATED_HEADERS,
        DIVIDER_STYLE,
        MD3_STYLES,
        NEW_LOADING_STYLE,
        NEW_SLIDER_STYLE,
        NEW_SWITCH_STYLE,
        USE_SYSTEM_FONTS,
        USE_SYSTEM_EMOJI,
        GOOEY_AVATAR_ANIMATION,
        GLASS_OUTLINE_STYLE,
        HEADER_BLUR_STYLE,
        GLASS_MESSAGE_MENU,
        NEW_CHAT_HEADER_STYLE,
        NEW_NAVIGATION_BAR_STYLE,
        NEW_FAB_STYLE,
        NEW_PROFILE_ACTIONS_STYLE,
        NEW_PLAYER_STYLE,
        FALLING_CAPSULE_SNOW,
        CHAT_HEADER_GARLAND,
        FALLING_SNOW_STYLE,
        FALLING_SNOW_SIZE,
        FALLING_SNOW_DENSITY,
        GLASS_MESSAGES,
        SMOOTH_TRANSITIONS,
        AVATAR_SLIDER,
        TITLE_SWITCH;

        val id: Int = ordinal + 1
    }

    private val titleTextValues = intArrayOf(TITLE_TEXT_APP_NAME, TITLE_TEXT_CHATS)
    private val titleTextOption: Int
        get() = titleTextValues.indexOf(titleText).coerceAtLeast(0)
    private var appIconDrawableIcon: AppIcon? = null
    private var appIconDrawableShape = false
    private var appIconDrawable: AppIconPreviewDrawable? = null

    private lateinit var chats: LookScenes.Chats
    private lateinit var titleSwitch: FrameLayout
    private lateinit var avatars: LookScenes.Avatars
    private lateinit var avatarSlider: PageSlider
    private lateinit var glassScene: LookScenes.Glass
    private lateinit var iconScene: LookScenes.Icon
    private lateinit var fontScene: LookScenes.Fonts
    private lateinit var winter: LookScenes.Winter
    private lateinit var snowStyles: PageChips
    private lateinit var snowSize: PageSlider
    private lateinit var snowDensity: PageSlider
    private lateinit var springs: LookScenes.Springs

    override fun getTitle(): String = getString(R.string.Appearance)

    override val pageTint get() = PageTint.LOOK

    override fun createView(context: Context): View {
        val colors = pageColors
        chats = LookScenes.Chats(context)
        avatars = LookScenes.Avatars(context)
        glassScene = LookScenes.Glass(context, glassMessages)
        winter = LookScenes.Winter(context)
        springs = LookScenes.Springs(context, springAnimations)
        fontScene = LookScenes.Fonts(context)
        iconScene = LookScenes.Icon(context)
        listOf(chats, avatars, glassScene, winter, springs).forEach { it.setColors(colors) }

        val segment = HomeSegment(context, arrayOf<CharSequence>(getString(R.string.exteraAppName), getString(R.string.FilterChats)), false, 50, resourceProvider) { index, _ ->
            titleText = titleTextValues[index]
            showChats()
            notificationCenter.postNotificationName(NotificationCenter.currentUserPremiumStatusChanged)
        }
        segment.setColors(colors)
        segment.setSelected(titleTextOption, false)
        titleSwitch = PageBox(context, getString(R.string.AsteraLookTitle), segment, colors)

        avatarSlider = PageSlider(context, 0, 28, avatarCorners.roundToInt(), colors) { value, done ->
            avatarCorners = value.toFloat()
            showChats()
            if (done) rebuildUnder()
        }.ends(getString(R.string.AsteraLookSquare), getString(R.string.AsteraLookCircle))
        avatarSlider.contentDescription = getString(R.string.AsteraLookAvatarShape)

        snowStyles = PageChips(context, colors) { index, _ ->
            fallingCapsuleSnowStyle = index
            snowStyles.setSelected(index, true)
            showWinter()
            listView.adapter?.update(true)
        }.add(getString(R.string.AsteraSnowFine)).add(getString(R.string.AsteraSnowFlakes), PageIcon.SNOW).add(getString(R.string.AsteraSnowSparse)).add(getString(R.string.AsteraSnowOwn))
        snowStyles.setSelected(fallingCapsuleSnowStyle, false)
        // the snow over the app listens to these, so it changes while the knob moves
        snowSize = PageSlider(context, 1, 10, fallingCapsuleSnowSize, colors) { value, _ ->
            fallingCapsuleSnowSize = value
            showWinter()
        }.title(getString(R.string.AsteraSnowSize))
        snowDensity = PageSlider(context, 1, 10, fallingCapsuleSnowDensity, colors) { value, _ ->
            fallingCapsuleSnowDensity = value
            showWinter()
        }.title(getString(R.string.AsteraSnowDensity))

        showChats()
        showWinter()
        return super.createView(context)
    }

    private fun showChats() {
        val corners = avatarCorners / 28f
        chats.setState(titleTextOption == 1, centerTitle, senderMiniAvatars, corners)
        avatars.setCorners(corners)
    }

    private fun showWinter() {
        chats.setWinter(showFallingCapsuleSnow, fallingCapsuleSnowStyle, fallingCapsuleSnowSize, fallingCapsuleSnowDensity, showChatHeaderGarland)
        winter.setWinter(showFallingCapsuleSnow, fallingCapsuleSnowStyle, fallingCapsuleSnowSize, fallingCapsuleSnowDensity, showChatHeaderGarland)
    }

    private var tiles: PagePair? = null
    private var tilesFor: String? = null

    /** The names on the tiles change after their pages. */
    private fun tiles(): PagePair {
        val font = InterfaceFontsActivity.selectedTitle()
        val icon = AppIconController.getSelectedIcon()
        val key = "$font/${icon.id}/$useSystemIconShape"
        tiles?.takeIf { tilesFor == key }?.let { return it }
        iconScene.setIcon(getAppIconDrawable())
        fontScene.refresh()
        (fontScene.parent as? ViewGroup)?.removeView(fontScene)
        (iconScene.parent as? ViewGroup)?.removeView(iconScene)
        return PagePair(context, pageColors)
            .addLink(fontScene, getString(R.string.AsteraLookFont), font) { presentFragment(InterfaceFontsActivity()) }
            .addLink(iconScene, getString(R.string.AsteraLookIcon), icon.getTitle()) { presentFragment(AppIconsActivity()) }
            .also {
                tiles = it
                tilesFor = key
            }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustom(AppearanceItem.CHAT_LIST_PREVIEW.id, chats))

        items.add(PageText.Factory.section(getString(R.string.AsteraLookList)))
        hosted(uLink(AppearanceItem.ACTION_BAR_TITLE, PageIcon.PEN, getString(R.string.ActionBarTitle), linkAlias = "actionBarTitle"), AppearanceItem.TITLE_SWITCH.id)
        items.add(UItem.asCustom(AppearanceItem.TITLE_SWITCH.id, titleSwitch))
        items.add(uSwitch(AppearanceItem.CENTER_TITLE, PageIcon.CENTER, getString(R.string.AsteraLookCenter), centerTitle, linkAlias = "centerTitle"))
        items.add(uSwitch(AppearanceItem.SENDER_MINI_AVATARS, PageIcon.SENDER, getString(R.string.AsteraLookMini), senderMiniAvatars, getString(R.string.AsteraLookMiniInfo), linkAlias = "senderMiniAvatars"))
        if (userConfig.isPremium) {
            items.add(uSwitch(AppearanceItem.HIDE_ACTION_BAR_STATUS, PageIcon.STAR, getString(R.string.AsteraLookStatus), hideActionBarStatus, linkAlias = "hideActionBarStatus"))
        }

        items.add(PageText.Factory.section(getString(R.string.AsteraSettingsAvatars)))
        items.add(UItem.asCustom(AppearanceItem.AVATAR_CORNERS_PREVIEW.id, avatars).setLinkAlias("avatarCorners", this))
        items.add(UItem.asCustom(AppearanceItem.AVATAR_SLIDER.id, avatarSlider))
        items.add(PageText.Factory.note(getString(R.string.AsteraLookAvatarsInfo)))

        items.add(PageText.Factory.section(getString(R.string.AsteraLookMessages)))
        items.add(UItem.asCustom(glassScene))
        items.add(uSwitch(AppearanceItem.GLASS_MESSAGES, PageIcon.GLASS, getString(R.string.AsteraGlassMessages), glassMessages, getString(R.string.AsteraLookGlassInfo), linkAlias = "glassMessages"))
        items.add(PageText.Factory.gap())

        hosted(uLink(AppearanceItem.USE_SYSTEM_FONTS, PageIcon.PEN, getString(R.string.AsteraInterfaceFont), linkAlias = "interfaceFont"), TILES)
        hosted(uLink(AppearanceItem.APP_ICON, PageIcon.IMAGE, getString(R.string.AppIcon), linkAlias = "appIcon"), TILES)
        items.add(UItem.asCustomShadow(TILES, tiles()).setChecked(true))

        items.add(PageText.Factory.section(getString(R.string.AsteraLookWinter)))
        items.add(UItem.asCustom(WINTER, winter))
        items.add(uSwitch(AppearanceItem.FALLING_CAPSULE_SNOW, PageIcon.SNOW, getString(R.string.AsteraLookSnow), showFallingCapsuleSnow, linkAlias = "fallingCapsuleSnow"))
        if (showFallingCapsuleSnow) {
            hosted(uLink(AppearanceItem.FALLING_SNOW_STYLE, PageIcon.SNOW, getString(R.string.AsteraHolidaySnowStyle), linkAlias = "fallingCapsuleSnowStyle"), AppearanceItem.FALLING_SNOW_STYLE.id)
            items.add(UItem.asCustom(AppearanceItem.FALLING_SNOW_STYLE.id, snowStyles))
            if (fallingCapsuleSnowStyle == SNOW_STYLE_CUSTOM) {
                items.add(UItem.asCustom(AppearanceItem.FALLING_SNOW_SIZE.id, snowSize))
                items.add(UItem.asCustom(AppearanceItem.FALLING_SNOW_DENSITY.id, snowDensity))
            }
        }
        items.add(uSwitch(AppearanceItem.CHAT_HEADER_GARLAND, PageIcon.GARLAND, getString(R.string.AsteraLookGarland), showChatHeaderGarland, linkAlias = "chatHeaderGarland"))

        items.add(PageText.Factory.section(getString(R.string.AsteraLookMotion)))
        items.add(UItem.asCustom(springs))
        items.add(uSwitch(AppearanceItem.SMOOTH_TRANSITIONS, PageIcon.SPRING, getString(R.string.AsteraSmoothTransitions), springAnimations, getString(R.string.AsteraLookSpringInfo), linkAlias = "asteraSmoothTransitions"))
        items.add(PageText.Factory.gap(24))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (AppearanceItem.entries.getOrNull(item.id - 1) ?: return) {
            AppearanceItem.HIDE_ACTION_BAR_STATUS -> {
                toggleBooleanSettingAndRefresh(item) { hideActionBarStatus = it }
                rebuildUnder()
            }
            AppearanceItem.CENTER_TITLE -> {
                toggleBooleanSettingAndRefresh(item) { centerTitle = it }
                showChats()
                actionBar.refreshTitlePosition(true)
                rebuildUnder()
            }
            AppearanceItem.GLASS_MESSAGES -> {
                toggleBooleanSettingAndRefresh(item) { glassMessages = it }
                glassScene.setOn(glassMessages)
                // the bundled themes have other wallpapers and message colors with the glass
                Theme.refreshThemeColors()
                rebuildUnder()
            }
            AppearanceItem.SENDER_MINI_AVATARS -> {
                toggleBooleanSettingAndRefresh(item) { senderMiniAvatars = it }
                showChats()
            }
            AppearanceItem.FALLING_CAPSULE_SNOW -> {
                toggleBooleanSettingAndRefresh(item) { showFallingCapsuleSnow = it }
                showWinter()
            }
            AppearanceItem.CHAT_HEADER_GARLAND -> {
                toggleBooleanSettingAndRefresh(item) { showChatHeaderGarland = it }
                showWinter()
            }
            AppearanceItem.SMOOTH_TRANSITIONS -> {
                toggleBooleanSettingAndRefresh(item) { transitionAnimation = if (it) TransitionAnimation.SPRING else TransitionAnimation.DEFAULT }
                springs.setOn(springAnimations)
            }
            else -> Unit
        }
    }

    private fun getAppIconDrawable(): AppIconPreviewDrawable {
        val icon = AppIconController.getSelectedIcon()
        val systemShape = useSystemIconShape
        var drawable = appIconDrawable
        if (drawable == null || appIconDrawableIcon != icon || appIconDrawableShape != systemShape) {
            appIconDrawableIcon = icon
            appIconDrawableShape = systemShape
            drawable = AppIconPreviewDrawable(icon, AndroidUtilities.dp(APP_ICON_PREVIEW_SIZE_DP.toFloat()))
            appIconDrawable = drawable
        }
        return drawable
    }
}
