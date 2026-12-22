/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.preferences

import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import com.asteragram.messenger.*
import com.asteragram.messenger.translator.TranslationProviders
import com.asteragram.messenger.translator.TranslatorUtils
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
import org.telegram.ui.ThemeActivity
import java.util.ArrayList
import java.util.regex.Pattern

class GeneralPreferencesActivity : BasePreferencesActivity() {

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
        MATERIAL3_DESIGN,
        STYLE_COLORS;

        val id: Int = ordinal + 1
    }

    private lateinit var translationProviders: Array<CharSequence>
    private val fiveMinutesAgo by lazy { ConnectionsManager.getInstance(currentAccount).currentTime - 60 * 5 }

    companion object {
        private val SAVE_PATH_PATTERN = Pattern.compile("^(?!\\.{1,2}$)[A-Za-z0-9._ -]{1,255}$")
    }

    override fun initializeOptionStrings() {
        translationProviders = TranslationProviders.names()
    }

    override fun getTitle(): String = getString(R.string.General)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.AsteraSettingsNotifications)))
        items.add(uCheck(GeneralItem.IN_APP_VIBRATION, getString(R.string.InAppVibration), inAppVibration, linkAlias = "inAppVibration"))
        items.add(uCheck(GeneralItem.DISABLE_NOTIFICATION_DELAY, getString(R.string.AsteraCardNoNotificationDelay), disableNotificationDelay, linkAlias = "disableNotificationDelay"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.TranslateMessages)))
        items.add(uCheck(GeneralItem.SHOW_TRANSLATE_BUTTON, getString(R.string.ShowTranslateButton), contextTranslateValue, linkAlias = "showTranslateButton"))
        items.add(uCheck(GeneralItem.SHOW_TRANSLATE_CHAT_BUTTON, getString(R.string.ShowTranslateChatButton), chatTranslateValue, checkBoxIcon = if (isChatTranslateLocked) R.drawable.permission_locked else 0, linkAlias = "showTranslateChatButton"))
        items.add(uButton(GeneralItem.TRANSLATION_PROVIDERS, getString(R.string.TranslationProvider), value = translationProviders[translationProvider], linkAlias = "translationProvider"))
        items.add(uButton(GeneralItem.TRANSLATION_TARGET_LANGUAGE, getString(R.string.TranslationTarget), value = getCurrentLangName(), linkAlias = "translationTargetLanguage"))
        items.add(uButton(GeneralItem.DO_NOT_TRANSLATE_LANGUAGES, getString(R.string.DoNotTranslate), value = doNotTranslateValue, linkAlias = "doNotTranslateLanguages"))
        items.add(UItem.asShadow(getString(R.string.TranslateMessagesInfo1)))

        items.add(UItem.asHeader(getString(R.string.StorageSettings)))
        items.add(uButton(GeneralItem.CUSTOM_SAVE_PATH, getString(R.string.CustomSavePath), value = customSavePathDisplayValue, linkAlias = "customSavePath"))
        items.add(UItem.asShadow(customSavePathInfo))

        items.add(UItem.asHeader(getString(R.string.MainTabsProfile)))
        items.add(uCheck(GeneralItem.RELATIVE_LAST_SEEN, getString(R.string.RelativeLastSeen), relativeLastSeen, LocaleController.formatDateOnline(fiveMinutesAgo.toLong(), null, BooleanArray(1)), linkAlias = "relativeLastSeen", multiline = false))
        items.add(uCheck(GeneralItem.LOCAL_PINS, getString(R.string.AsteraLocalPinsTitle), localPinsEnabled, getString(R.string.AsteraLocalPinsSummary), linkAlias = "localPins", multiline = false))
        items.add(uCheck(GeneralItem.DELETED_ARCHIVE, getString(R.string.AsteraDeletedArchiveTitle), deletedArchiveEnabled, getString(R.string.AsteraDeletedArchiveToggleSummary), linkAlias = "deletedArchive", multiline = false))
        items.add(uCheck(GeneralItem.NOW_PLAYING, getString(R.string.AsteraNowPlayingTitle), nowPlayingEnabled, getString(R.string.AsteraNowPlayingSummary), linkAlias = "nowPlaying", multiline = true))
        items.add(UItem.asShadow())

        // AsteraGram: bottom-panel tabs (Contacts / Calls) and smooth page transitions
        items.add(UItem.asHeader(getString(R.string.AsteraBottomPanelHeader)))
        items.add(uCheck(GeneralItem.CONTACTS_TAB, getString(R.string.AsteraTabContacts), userConfig.showContactsTab, linkAlias = "asteraContactsTab", multiline = false))
        items.add(uCheck(GeneralItem.CALLS_TAB, getString(R.string.AsteraTabCalls), userConfig.showCallsTab, linkAlias = "asteraCallsTab", multiline = false))
        items.add(UItem.asShadow(getString(R.string.AsteraBottomPanelInfo)))

        items.add(UItem.asHeader(getString(R.string.AsteraDesignHeader)))
        items.add(uButton(GeneralItem.MATERIAL3_DESIGN, getString(R.string.AsteraDesignTitle), value = getString(if (asteraDesignMode == 1) R.string.AsteraDesignMaterial3 else R.string.AsteraDesignGlass), linkAlias = "asteraDesign"))
        items.add(uCheck(GeneralItem.SMOOTH_TRANSITIONS, getString(R.string.AsteraSmoothTransitions), springAnimations, getString(R.string.AsteraSmoothTransitionsSummary), linkAlias = "asteraSmoothTransitions", multiline = true))
        items.add(uButton(GeneralItem.STYLE_COLORS, getString(R.string.AsteraStyleColors), value = "", linkAlias = "asteraStyleColors"))
        items.add(UItem.asShadow(getString(R.string.AsteraStyleColorsInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > GeneralItem.entries.size) return
        val clickedItem = GeneralItem.entries[item.id - 1]
        when (clickedItem) {
            GeneralItem.SHOW_TRANSLATE_BUTTON -> {
                toggleBooleanSettingAndRefresh(item) { enabled -> messagesController.translateController.isContextTranslateEnabled = enabled }
                handleContextTranslateClick()
            }
            GeneralItem.SHOW_TRANSLATE_CHAT_BUTTON -> handleChatTranslateClick(item)
            GeneralItem.TRANSLATION_PROVIDERS ->
                showListDialog(item, translationProviders, getString(R.string.TranslationProvider), translationProvider) { i ->
                    translationProvider = i
                    TranslatorUtils.ensureTargetLanguageCompatibleWithProvider()
                    parentLayout.rebuildFragments(0)
                }
            GeneralItem.TRANSLATION_TARGET_LANGUAGE ->
                presentFragment(RestrictedLanguagesSelectActivity(RestrictedLanguagesSelectActivity.TYPE_TARGET_LANGUAGE))
            GeneralItem.DO_NOT_TRANSLATE_LANGUAGES ->
                presentFragment(RestrictedLanguagesSelectActivity())
            GeneralItem.RELATIVE_LAST_SEEN -> toggleBooleanSettingAndRefresh(item) { relativeLastSeen = it }
            GeneralItem.LOCAL_PINS -> toggleBooleanSettingAndRefresh(item) {
                localPinsEnabled = it
                messagesController.sortDialogs(null)
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogsNeedReload)
            }
            GeneralItem.DELETED_ARCHIVE -> toggleBooleanSettingAndRefresh(item) { deletedArchiveEnabled = it }
            GeneralItem.NOW_PLAYING -> toggleBooleanSettingAndRefresh(item) { enabled ->
                nowPlayingEnabled = enabled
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
                // Contacts shares its slot with the News (Feed) tab, so turn News off when enabling Contacts
                if (it && showFeedTab) {
                    showFeedTab = false
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.feedTabVisibleToggled)
                }
                userConfig.setShowContactsTab(this, it)
            }
            GeneralItem.CALLS_TAB -> toggleBooleanSettingAndRefresh(item) {
                userConfig.setShowCallsTab(it)
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.callTabsVisibleToggled)
            }
            GeneralItem.SMOOTH_TRANSITIONS -> toggleBooleanSettingAndRefresh(item) {
                transitionAnimation = if (it) TransitionAnimation.SPRING else TransitionAnimation.DEFAULT
            }
            GeneralItem.MATERIAL3_DESIGN -> {
                val dialogContext = context
                if (dialogContext != null) {
                    val options = arrayOf<CharSequence>(
                        getString(R.string.AsteraDesignGlass),
                        getString(R.string.AsteraDesignMaterial3)
                    )
                    AlertDialog.Builder(dialogContext, resourceProvider).apply {
                        setTitle(getString(R.string.AsteraDesignTitle))
                        setItems(options) { _, which ->
                            if (asteraDesignMode != which) {
                                asteraDesignMode = which
                                // Material 3 Expressive springs pages; glass keeps the user's own animation choice.
                                if (which == 1) {
                                    transitionAnimation = TransitionAnimation.SPRING
                                }
                                // Re-skin every screen: rebuild the whole fragment stack (bottom bar included).
                                try {
                                    parentLayout?.rebuildFragments(0)
                                } catch (_: Exception) {}
                                listView.adapter.update(true)
                            }
                        }
                        setNegativeButton(getString(R.string.Cancel), null)
                    }.let { showDialog(it.create()) }
                }
            }
            GeneralItem.STYLE_COLORS -> presentFragment(ThemeActivity(ThemeActivity.THEME_TYPE_BASIC))
            GeneralItem.IN_APP_VIBRATION -> toggleBooleanSettingAndRefresh(item) { inAppVibration = it }
            GeneralItem.DISABLE_NOTIFICATION_DELAY -> toggleBooleanSettingAndRefresh(item) { disableNotificationDelay = it }
            GeneralItem.CUSTOM_SAVE_PATH -> showCustomSavePathDialog()
            else -> {}
        }
    }

    private val doNotTranslateValue: CharSequence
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
        get() = !userConfig.isPremium && !TranslatorUtils.isAlternativeProvider()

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
        get() = if (TextUtils.isEmpty(customSavePath)) getString(R.string.CustomSavePathDefault) else customSavePath

    private val customSavePathInfo: String
        get() = if (TextUtils.isEmpty(customSavePath)) getString(R.string.CustomSavePathInfo)
        else LocaleController.formatString(R.string.CustomSavePathInfoFolder, customSavePath)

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