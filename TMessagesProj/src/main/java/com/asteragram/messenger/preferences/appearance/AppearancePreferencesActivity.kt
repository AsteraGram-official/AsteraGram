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
import androidx.annotation.StringRes
import com.asteragram.messenger.*
import com.asteragram.messenger.appicons.AppIcon
import com.asteragram.messenger.appicons.AppIconController
import com.asteragram.messenger.appicons.AppIconPreviewDrawable
import com.asteragram.messenger.appicons.ui.AppIconsActivity
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.appearance.components.AvatarCornersPreviewCell
import com.asteragram.messenger.preferences.appearance.components.ChatListPreviewCell
import com.asteragram.messenger.utils.addIf
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.SlideIntChooseView
import org.telegram.ui.Cells.TextCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class AppearancePreferencesActivity : BasePreferencesActivity() {

    companion object {
        private const val APP_ICON_PREVIEW_SIZE_DP = 34
        private const val SNOW_STYLE_CUSTOM = 3
        private val SNOW_LEVELS = IntArray(10) { it + 1 }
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
        GLASS_MESSAGES;

        val id: Int = ordinal + 1
    }

    private lateinit var titles: Array<CharSequence>
    private lateinit var snowStyles: Array<CharSequence>
    private val titleTextValues = intArrayOf(TITLE_TEXT_APP_NAME, TITLE_TEXT_CHATS)
    private val titleTextOption: Int
        get() = titleTextValues.indexOf(titleText).coerceAtLeast(0)
    private var chatListPreviewCell: ChatListPreviewCell? = null
    private var avatarPreviewCell: AvatarCornersPreviewCell? = null
    private var appIconDrawableIcon: AppIcon? = null
    private var appIconDrawableShape = false
    private var appIconDrawable: AppIconPreviewDrawable? = null

    override fun initializeOptionStrings() {
        titles = arrayOf(
            getString(R.string.exteraAppName),
            getString(R.string.FilterChats)
        )
        snowStyles = arrayOf(
            getString(R.string.AsteraHolidaySnowFine),
            getString(R.string.AsteraHolidaySnowFlakes),
            getString(R.string.AsteraHolidaySnowSparse),
            getString(R.string.AsteraHolidaySnowCustom)
        )
    }

    override fun createView(context: Context): View {
        chatListPreviewCell = ChatListPreviewCell(context)
        avatarPreviewCell = AvatarCornersPreviewCell(context, this, resourceProvider, AvatarCornersPreviewCell.Mode.MOCK.ordinal)
        return super.createView(context)
    }

    override fun onResume() {
        super.onResume()
        listView.adapter?.update(true)
    }

    override fun getTitle(): String = getString(R.string.Appearance)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.ListOfChats)))
        items.add(UItem.asCustom(AppearanceItem.CHAT_LIST_PREVIEW.id, chatListPreviewCell))
        items.add(uButton(AppearanceItem.ACTION_BAR_TITLE, getString(R.string.ActionBarTitle), value = titles[titleTextOption], linkAlias = "actionBarTitle"))
        items.addIf(userConfig.isPremium, uCheck(AppearanceItem.HIDE_ACTION_BAR_STATUS, getString(R.string.HideActionBarStatus), hideActionBarStatus, linkAlias = "hideActionBarStatus"))
        items.add(uCheck(AppearanceItem.CENTER_TITLE, getString(R.string.CenterTitle), centerTitle, linkAlias = "centerTitle"))
        items.add(UItem.asShadow(getString(R.string.ListOfChatsInfo)))

        items.add(UItem.asHeader(getString(R.string.AsteraCardInChat)))
        items.add(uCheck(AppearanceItem.GLASS_MESSAGES, getString(R.string.AsteraGlassMessages), glassMessages, getString(R.string.AsteraGlassMessagesSummary), linkAlias = "glassMessages", multiline = true))
        items.add(uCheck(AppearanceItem.SENDER_MINI_AVATARS, getString(R.string.AsteraCardSenderAvatars), senderMiniAvatars, linkAlias = "senderMiniAvatars"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.AsteraSettingsAvatars)))
        items.add(UItem.asCustom(AppearanceItem.AVATAR_CORNERS_PREVIEW.id, avatarPreviewCell)
            .setLinkAlias("avatarCorners", this))
        items.add(UItem.asShadow(getString(R.string.AsteraAvatarShapeSummary)))

        items.add(UItem.asHeader(getString(R.string.AsteraSettingsAppStyle)))
        items.add(uButton(
            AppearanceItem.USE_SYSTEM_FONTS, getString(R.string.AsteraInterfaceFont),
            value = InterfaceFontsActivity.selectedTitle(),
            linkAlias = "interfaceFont"
        ))
        items.add(uCheck(AppearanceItem.FALLING_CAPSULE_SNOW, getString(R.string.AsteraWinterSnow),
            showFallingCapsuleSnow, linkAlias = "fallingCapsuleSnow"))
        if (showFallingCapsuleSnow) {
            items.add(uButton(AppearanceItem.FALLING_SNOW_STYLE, getString(R.string.AsteraHolidaySnowStyle),
                value = snowStyles[fallingCapsuleSnowStyle], linkAlias = "fallingCapsuleSnowStyle"))
            if (fallingCapsuleSnowStyle == SNOW_STYLE_CUSTOM) {
                items.add(uSnowSlider(AppearanceItem.FALLING_SNOW_SIZE, R.string.AsteraHolidaySnowSize,
                    fallingCapsuleSnowSize) { fallingCapsuleSnowSize = it })
                items.add(uSnowSlider(AppearanceItem.FALLING_SNOW_DENSITY, R.string.AsteraHolidaySnowDensity,
                    fallingCapsuleSnowDensity) { fallingCapsuleSnowDensity = it })
            }
        }
        items.add(uCheck(AppearanceItem.CHAT_HEADER_GARLAND, getString(R.string.AsteraWinterGarland),
            showChatHeaderGarland, linkAlias = "chatHeaderGarland"))
        items.add(uButton(AppearanceItem.APP_ICON, getString(R.string.AppIcon), R.drawable.menu_edit_appearance, subtext = AppIconController.getSelectedIcon().getTitle(), linkAlias = "appIcon")
            .onBind { view ->
                if (view !is TextCell) return@onBind
                view.apply {
                    valueImageView.visibility = View.VISIBLE
                    valueImageView.setImageDrawable(getAppIconDrawable())
                    valueImageRight = (view.heightDp - APP_ICON_PREVIEW_SIZE_DP) / 2
                }
            }
        )
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > AppearanceItem.entries.size) return
        val clickedItem = AppearanceItem.entries[item.id - 1]
        when (clickedItem) {
            AppearanceItem.ACTION_BAR_TITLE ->
                showListDialog(item, titles, getString(R.string.ActionBarTitle), titleTextOption) { i ->
                    titleText = titleTextValues[i]
                    handleActionBarTitleClick()
                }
            AppearanceItem.HIDE_ACTION_BAR_STATUS -> {
                toggleBooleanSettingAndRefresh(item) { hideActionBarStatus = it }
                chatListPreviewCell?.updateStatus(true)
                parentLayout.rebuildFragments(0)
            }
            AppearanceItem.CENTER_TITLE -> {
                toggleBooleanSettingAndRefresh(item) { centerTitle = it }
                chatListPreviewCell?.updateCentered(true)
                actionBar.refreshTitlePosition(true)
                parentLayout.rebuildFragments(0)
            }
            AppearanceItem.GLASS_MESSAGES -> {
                toggleBooleanSettingAndRefresh(item) { glassMessages = it }
                // the bundled themes have other wallpapers and message colors with the glass
                Theme.refreshThemeColors()
                parentLayout.rebuildFragments(0)
            }
            AppearanceItem.SENDER_MINI_AVATARS ->
                toggleBooleanSettingAndRefresh(item) { senderMiniAvatars = it }
            AppearanceItem.APP_ICON -> presentFragment(AppIconsActivity())
            AppearanceItem.USE_SYSTEM_FONTS -> presentFragment(InterfaceFontsActivity())
            AppearanceItem.FALLING_CAPSULE_SNOW ->
                toggleBooleanSettingAndRefresh(item) { showFallingCapsuleSnow = it }
            AppearanceItem.FALLING_SNOW_STYLE ->
                showListDialog(item, snowStyles, getString(R.string.AsteraHolidaySnowStyle), fallingCapsuleSnowStyle) { i ->
                    fallingCapsuleSnowStyle = i
                }
            AppearanceItem.CHAT_HEADER_GARLAND ->
                toggleBooleanSettingAndRefresh(item) { showChatHeaderGarland = it }
            else -> {}
        }
    }

    /** A 1–10 slider; the overlay listens to these preferences, so the snow changes while dragging. */
    private fun uSnowSlider(
        entry: AppearanceItem,
        @StringRes title: Int,
        level: Int,
        onChange: (Int) -> Unit
    ): UItem = UItem.asIntSlideView(
        0, SNOW_LEVELS.first(), level, SNOW_LEVELS.last(),
        { value -> value.toString() },
        { value -> onChange(value) }
    ).apply {
        id = entry.id
        `object` = SlideIntChooseView.Options.make(0, SNOW_LEVELS, 1) { type, value ->
            if (type == 0) formatString(title, value) else value.toString()
        }
    }

    private fun handleActionBarTitleClick() {
        chatListPreviewCell?.updateStatus(true)
        notificationCenter.postNotificationName(NotificationCenter.currentUserPremiumStatusChanged)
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
