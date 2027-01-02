/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.preferences

import android.content.Context
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import com.asteragram.messenger.*
import com.asteragram.messenger.debug.CrashReport
import com.asteragram.messenger.preferences.home.GeneralScenes
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PagePair
import com.asteragram.messenger.preferences.home.PageText
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.tgnet.ConnectionsManager
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.Premium.PremiumFeatureBottomSheet
import org.telegram.ui.Components.TranslateAlert2
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.PremiumPreviewFragment
import org.telegram.ui.RestrictedLanguagesSelectActivity
import java.util.ArrayList
import java.util.regex.Pattern

class GeneralPreferencesActivity : BasePreferencesActivity(), NotificationCenter.NotificationCenterDelegate {

    enum class GeneralItem {
        SHOW_TRANSLATE_BUTTON,
        SHOW_TRANSLATE_CHAT_BUTTON,
        TRANSLATION_PROVIDERS,
        TRANSLATION_TARGET_LANGUAGE,
        DO_NOT_TRANSLATE_LANGUAGES,
        DISABLE_NUMBER_ROUNDING,
        FORMAT_TIME_WITH_SECONDS,
        RELATIVE_LAST_SEEN,
        IN_APP_VIBRATION,
        DOWNLOAD_SPEED_BOOST,
        UPLOAD_SPEED_BOOST,
        CUSTOM_SAVE_PATH,
        HIDE_PHONE_NUMBER,
        SHOW_ID_AND_DC,
        DEFAULT_PROFILE_TAB,
        HIDE_ARCHIVE_FOLDER,
        ARCHIVE_ON_PULL,
        DISABLE_UNARCHIVE_SWIPE,
        DISABLE_NOTIFICATION_DELAY,
        LOCAL_PINS,
        DELETED_ARCHIVE,
        NOW_PLAYING,
        CONTACTS_TAB,
        CALLS_TAB,
        SMOOTH_TRANSITIONS,
        STYLE_COLORS,
        NEWS_TAB,
        CRASH_REPORT;

        val id: Int = ordinal + 1
    }

    private val fiveMinutesAgo by lazy { ConnectionsManager.getInstance(currentAccount).currentTime - 60 * 5 }

    companion object {
        private const val NOTIFICATIONS = 1001
        private val SAVE_PATH_PATTERN = Pattern.compile("^(?!\\.{1,2}$)[A-Za-z0-9._ -]{1,255}$")
    }

    override fun getTitle(): String = getString(R.string.General)

    override val hasBigTitle get() = true

    private lateinit var notifications: PagePair
    private lateinit var vibrationScene: GeneralScenes.Vibration
    private lateinit var fastScene: GeneralScenes.Fast
    private lateinit var translateScene: GeneralScenes.Translate
    private lateinit var seenScene: GeneralScenes.Seen
    private lateinit var pinsScene: GeneralScenes.Pins
    private lateinit var playingScene: GeneralScenes.Playing
    private lateinit var panelScene: GeneralScenes.Panel
    private lateinit var folderScene: GeneralScenes.Folder

    private fun makeScenes(context: Context) {
        val colors = pageColors
        vibrationScene = GeneralScenes.Vibration(context, inAppVibration)
        fastScene = GeneralScenes.Fast(context, disableNotificationDelay)
        notifications = PagePair(context, colors)
            .addSwitch(vibrationScene, getString(R.string.AsteraVibrationShort), inAppVibration) {
                inAppVibration = !inAppVibration
                vibrationScene.setOn(inAppVibration)
                inAppVibration
            }
            .addSwitch(fastScene, getString(R.string.AsteraNoDelayShort), disableNotificationDelay) {
                disableNotificationDelay = !disableNotificationDelay
                fastScene.setOn(disableNotificationDelay)
                disableNotificationDelay
            }
        translateScene = GeneralScenes.Translate(context, getString(R.string.AsteraSceneForeign), getString(R.string.AsteraSceneOwn), contextTranslateValue)
        seenScene = GeneralScenes.Seen(
            context,
            LocaleController.formatDateOnline(fiveMinutesAgo.toLong(), null),
            LocaleController.formatString(R.string.LastSeenDateFormatted, LocaleController.formatRelativeDate(300)),
            relativeLastSeen
        )
        pinsScene = GeneralScenes.Pins(context, localPinsEnabled)
        playingScene = GeneralScenes.Playing(context, nowPlayingEnabled)
        panelScene = GeneralScenes.Panel(context, showFeedTab, userConfig.showContactsTab)
        folderScene = GeneralScenes.Folder(context)
        listOf(translateScene, seenScene, pinsScene, playingScene, panelScene, folderScene).forEach { it.setColors(colors) }
    }

    override fun createView(context: Context): View {
        makeScenes(context)
        return super.createView(context)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        // the two tiles are one item of the list, the search and the links know them as two
        hosted(uSwitch(GeneralItem.IN_APP_VIBRATION, PageIcon.VIBRATION, getString(R.string.InAppVibration), inAppVibration, linkAlias = "inAppVibration"), NOTIFICATIONS)
        hosted(uSwitch(GeneralItem.DISABLE_NOTIFICATION_DELAY, PageIcon.BELL, getString(R.string.AsteraCardNoNotificationDelay), disableNotificationDelay, linkAlias = "disableNotificationDelay"), NOTIFICATIONS)
        items.add(UItem.asCustomShadow(NOTIFICATIONS, notifications).setChecked(true))
        items.add(PageText.Factory.note(getString(R.string.AsteraNoDelayNote)))

        items.add(PageText.Factory.section(getString(R.string.AsteraTranslation)))
        items.add(UItem.asCustom(translateScene))
        items.add(uSwitch(GeneralItem.SHOW_TRANSLATE_BUTTON, PageIcon.TRANSLATE, getString(R.string.AsteraTranslateButton), contextTranslateValue, getString(R.string.AsteraTranslateButtonInfo), linkAlias = "showTranslateButton"))
        items.add(uSwitch(GeneralItem.SHOW_TRANSLATE_CHAT_BUTTON, PageIcon.LOCK, getString(R.string.AsteraTranslateChat), chatTranslateValue, if (isChatTranslateLocked) getString(R.string.AsteraNeedsPremium) else null, locked = isChatTranslateLocked, linkAlias = "showTranslateChatButton"))
        items.add(uLink(GeneralItem.TRANSLATION_TARGET_LANGUAGE, PageIcon.GLOBE, getString(R.string.AsteraTranslateTo), getCurrentLangName(), linkAlias = "translationTargetLanguage"))
        items.add(uLink(GeneralItem.DO_NOT_TRANSLATE_LANGUAGES, PageIcon.LOCK, getString(R.string.AsteraTranslateSkip), doNotTranslateValue.ifEmpty { getString(R.string.AsteraTranslateSkipNone) }, linkAlias = "doNotTranslateLanguages"))

        items.add(PageText.Factory.section(getString(R.string.AsteraProfileAndChats)))
        items.add(UItem.asCustom(seenScene))
        items.add(uSwitch(GeneralItem.RELATIVE_LAST_SEEN, PageIcon.CLOCK, getString(R.string.AsteraRelativeSeen), relativeLastSeen, linkAlias = "relativeLastSeen"))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustom(pinsScene))
        items.add(uSwitch(GeneralItem.LOCAL_PINS, PageIcon.PIN, getString(R.string.AsteraPinsUnlimited), localPinsEnabled, getString(R.string.AsteraPinsUnlimitedInfo), linkAlias = "localPins"))
        items.add(PageText.Factory.gap())
        items.add(UItem.asCustom(playingScene))
        items.add(uSwitch(GeneralItem.NOW_PLAYING, PageIcon.NOTE, getString(R.string.AsteraNowPlayingTitle), nowPlayingEnabled, getString(R.string.AsteraNowPlayingInfo), linkAlias = "nowPlaying"))

        items.add(PageText.Factory.section(getString(R.string.AsteraBottomPanelHeader)))
        items.add(UItem.asCustom(panelScene))
        items.add(uSwitch(GeneralItem.CONTACTS_TAB, PageIcon.PEOPLE, getString(R.string.AsteraContactsTab), userConfig.showContactsTab, getString(R.string.AsteraContactsTabInfo), linkAlias = "asteraContactsTab"))
        items.add(uSwitch(GeneralItem.NEWS_TAB, PageIcon.NEWS, getString(R.string.AsteraNewsTab), showFeedTab, getString(R.string.AsteraNewsTabInfo), linkAlias = "asteraNewsTab"))
        items.add(PageText.Factory.note(getString(R.string.AsteraBottomPanelInfo)))

        items.add(PageText.Factory.section(getString(R.string.AsteraSavedFiles)))
        items.add(UItem.asCustom(folderScene))
        items.add(uLink(GeneralItem.CUSTOM_SAVE_PATH, PageIcon.DATA, getString(R.string.AsteraSaveFolder), customSavePathDisplayValue, customSavePathInfo, linkAlias = "customSavePath"))

        items.add(PageText.Factory.section(getString(R.string.AsteraCrashSection)))
        val crashed = CrashReport.getTime()
        items.add(uLink(GeneralItem.CRASH_REPORT, PageIcon.BUG, getString(R.string.AsteraCrashReport), if (crashed == 0L) getString(R.string.AsteraCrashNone) else LocaleController.formatDateAudio(crashed / 1000, true), linkAlias = "crashReport"))
        items.add(PageText.Factory.note(getString(R.string.AsteraCrashInfo)))
        items.add(PageText.Factory.gap(24))
    }

    override fun onFragmentCreate(): Boolean {
        notificationCenter.addObserver(this, NotificationCenter.contactsTabVisibleToggled)
        notificationCenter.addObserver(this, NotificationCenter.feedTabVisibleToggled)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        notificationCenter.removeObserver(this, NotificationCenter.contactsTabVisibleToggled)
        notificationCenter.removeObserver(this, NotificationCenter.feedTabVisibleToggled)
        super.onFragmentDestroy()
    }

    /** A tab can be taken back from the message at the bottom, or hidden with a long tap on it. */
    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (!::panelScene.isInitialized) return
        panelScene.setState(showFeedTab, userConfig.showContactsTab)
        listView.adapter?.update(true)
    }

    override fun onResume() {
        super.onResume()
        panelScene.setState(showFeedTab, userConfig.showContactsTab)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > GeneralItem.entries.size) return
        val clickedItem = GeneralItem.entries[item.id - 1]
        when (clickedItem) {
            GeneralItem.SHOW_TRANSLATE_BUTTON -> {
                toggleBooleanSettingAndRefresh(item) { enabled -> messagesController.translateController.isContextTranslateEnabled = enabled }
                translateScene.setOn(contextTranslateValue)
                handleContextTranslateClick()
            }
            GeneralItem.SHOW_TRANSLATE_CHAT_BUTTON -> handleChatTranslateClick(item)
            GeneralItem.TRANSLATION_PROVIDERS -> Unit
            GeneralItem.TRANSLATION_TARGET_LANGUAGE ->
                presentFragment(RestrictedLanguagesSelectActivity(RestrictedLanguagesSelectActivity.TYPE_TARGET_LANGUAGE))
            GeneralItem.DO_NOT_TRANSLATE_LANGUAGES ->
                presentFragment(RestrictedLanguagesSelectActivity())
            GeneralItem.RELATIVE_LAST_SEEN -> toggleBooleanSettingAndRefresh(item) {
                relativeLastSeen = it
                seenScene.setOn(it)
            }
            GeneralItem.LOCAL_PINS -> toggleBooleanSettingAndRefresh(item) {
                localPinsEnabled = it
                pinsScene.setOn(it)
                messagesController.sortDialogs(null)
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogsNeedReload)
            }
            GeneralItem.NOW_PLAYING -> toggleBooleanSettingAndRefresh(item) { enabled ->
                nowPlayingEnabled = enabled
                playingScene.setOn(enabled)
                try {
                    if (enabled) {
                        val ctx = ApplicationLoader.applicationContext
                        val granted = androidx.core.app.NotificationManagerCompat
                            .getEnabledListenerPackages(ctx).contains(ctx.packageName)
                        val dialogContext = context
                        if (!granted && dialogContext != null) {
                            AlertDialog.Builder(dialogContext, resourceProvider).apply {
                                setTitle(getString(R.string.AsteraNowPlayingTitle))
                                setMessage(getString(R.string.AsteraNowPlayingPermission))
                                setPositiveButton(getString(R.string.Settings)) { _, _ ->
                                    try {
                                        parentActivity?.startActivity(
                                            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    } catch (_: Exception) {}
                                }
                                setNegativeButton(getString(R.string.Cancel), null)
                            }.let { showDialog(it.create()) }
                        }
                        com.asteragram.messenger.nowplaying.AsteraNowPlayingService.refresh(ctx)
                    } else {
                        com.asteragram.messenger.nowplaying.AsteraNowPlaying.clear()
                    }
                } catch (_: Exception) {}
            }
            GeneralItem.CONTACTS_TAB -> toggleBooleanSettingAndRefresh(item) {
                userConfig.setShowContactsTab(this, it)
                panelScene.setState(showFeedTab, it)
            }
            GeneralItem.NEWS_TAB -> toggleBooleanSettingAndRefresh(item) {
                showFeedTab = it
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.feedTabVisibleToggled)
                panelScene.setState(it, userConfig.showContactsTab)
            }
            GeneralItem.CALLS_TAB -> toggleBooleanSettingAndRefresh(item) {
                userConfig.setShowCallsTab(it)
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.callTabsVisibleToggled)
            }
            GeneralItem.IN_APP_VIBRATION -> toggleBooleanSettingAndRefresh(item) { inAppVibration = it }
            GeneralItem.DISABLE_NOTIFICATION_DELAY -> toggleBooleanSettingAndRefresh(item) { disableNotificationDelay = it }
            GeneralItem.CUSTOM_SAVE_PATH -> showCustomSavePathDialog()
            GeneralItem.CRASH_REPORT -> if (CrashReport.getTime() != 0L) CrashReport.share(parentActivity)
            else -> {}
        }
    }

    private val doNotTranslateValue: String
        get() {
            val langCodes = RestrictedLanguagesSelectActivity.getRestrictedLanguages()
            val accusative = BooleanArray(1)
            return langCodes.mapNotNull { lang ->
                TranslateAlert2.capitalFirst(TranslateAlert2.languageName(lang, accusative))
            }.joinToString(", ")
        }

    private val contextTranslateValue: Boolean
        get() = messagesController.translateController.isContextTranslateEnabled

    private fun handleContextTranslateClick() {
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateSearchSettings)
        parentLayout.rebuildFragments(0)
    }

    private val chatTranslateValue: Boolean
        get() = messagesController.translateController.isChatTranslateEnabled

    private val isChatTranslateLocked: Boolean
        get() = !userConfig.isPremium

    private fun handleChatTranslateClick(item: UItem) {
        if (!item.checked && isChatTranslateLocked) {
            BulletinFactory.of(this).createSimpleBulletin(
                R.raw.msg_translate,
                getString(R.string.ShowTranslateChatButtonLocked),
                getString(R.string.MoreInfo)
            ) { showDialog(PremiumFeatureBottomSheet(this, PremiumPreviewFragment.PREMIUM_FEATURE_TRANSLATIONS, false)) }.show()
            return
        }
        toggleBooleanSettingAndRefresh(item) { enabled -> messagesController.translateController.isChatTranslateEnabled = enabled }
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateSearchSettings)
        parentLayout.rebuildFragments(0)
    }

    private val customSavePathDisplayValue: String
        get() = if (TextUtils.isEmpty(customSavePath)) getString(R.string.AsteraSaveFolderNone) else customSavePath

    private val customSavePathInfo: String
        get() = if (TextUtils.isEmpty(customSavePath)) getString(R.string.AsteraSaveFolderRoot)
        else LocaleController.formatString(R.string.AsteraSaveFolderPath, customSavePath)

    private fun showCustomSavePathDialog() {
        context ?: return
        val editText = EditTextBoldCursor(context).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setText(customSavePath)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText(getString(R.string.CustomSavePathHint))
            isFocusable = true
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            background = null
            setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourceProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourceProvider)
            )
            setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider))
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(editText, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                24f, 0f, 24f, 10f
            ))
        }

        val builder = AlertDialog.Builder(context, resourceProvider).apply {
            setTitle(getString(R.string.CustomSavePath))
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(292f))
            setPositiveButton(getString(R.string.Done)) { dialogInterface, _ ->
                val value = editText.text?.toString()?.trim() ?: ""
                if (value.isNotEmpty() && !SAVE_PATH_PATTERN.matcher(value).matches()) {
                    AndroidUtilities.shakeView(editText)
                    return@setPositiveButton
                }
                customSavePath = value
                listView.adapter.update(true)
                dialogInterface.dismiss()
            }
            setNegativeButton(getString(R.string.Cancel)) { dialogInterface, _ -> dialogInterface.dismiss() }
        }

        val dialog = builder.create().apply {
            setOnDismissListener { AndroidUtilities.hideKeyboard(editText) }
            setOnShowListener {
                editText.requestFocus()
                editText.setSelection(editText.length())
                AndroidUtilities.showKeyboard(editText)
            }
            setDismissDialogByButtons(false)
        }
        showDialog(dialog)
    }
}