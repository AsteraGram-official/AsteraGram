/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.plugins.ui

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.text.InputType
import android.text.Spanned
import android.text.style.ClickableSpan
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.chaquo.python.PyObject
import com.asteragram.messenger.plugins.Plugin
import com.asteragram.messenger.plugins.PluginsConstants
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.plugins.PythonPluginsEngine
import com.asteragram.messenger.plugins.models.CustomSetting
import com.asteragram.messenger.plugins.models.DividerSetting
import com.asteragram.messenger.plugins.models.EditTextSetting
import com.asteragram.messenger.plugins.models.HeaderSetting
import com.asteragram.messenger.plugins.models.InputSetting
import com.asteragram.messenger.plugins.models.SelectorSetting
import com.asteragram.messenger.plugins.models.SettingItem
import com.asteragram.messenger.plugins.models.SwitchSetting
import com.asteragram.messenger.plugins.models.TextSetting
import com.asteragram.messenger.plugins.ui.components.PluginEditTextCell
import com.asteragram.messenger.plugins.ui.components.PluginTranslateButton
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageRow
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.PluginScenes
import com.asteragram.messenger.preferences.home.RowLook
import com.asteragram.messenger.preferences.utils.SettingsRegistry
import com.asteragram.messenger.utils.text.LocaleUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.utils.ViewOutlineProviderImpl
import org.telegram.ui.ActionBar.ActionBarMenu
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.RadioColorCell
import org.telegram.ui.Cells.TextCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.EffectsTextView
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.Objects

class PluginSettingsActivity : BasePreferencesActivity,
    NotificationCenter.NotificationCenterDelegate, PluginSettingsTranslation.Listener {

    private lateinit var plugin: Plugin
    private var customTitle: String? = null
    @Volatile private var settingItems: List<SettingItem>? = null
    private var createSubFragmentCallback: PyObject? = null
    private var targetSettingName: String? = null
    private var resetItem: ActionBarMenuItem? = null
    private var badge: View? = null
    private var targetSettingItemId: Int? = null
    private var settingsLinkPrefix: String? = null
    private val translation by lazy { PluginSettingsTranslation.of(plugin.getId()) }
    private val visibleTexts = LinkedHashSet<String>()
    private var translateItem: ActionBarMenuItem? = null
    private var translateButton: PluginTranslateButton? = null
    @Volatile private var destroyed = false
    private var settingsRefreshGeneration = 0

    private fun isViewReady() =
        !destroyed && fragmentView != null && parentActivity != null && !isFinishing()

    private fun isCurrentSetting(setting: SettingItem): Boolean {
        if (destroyed || !PluginsController.getInstance().isPluginActive(plugin)) return false
        val settings = settingItems ?: PluginsController.getInstance().getPluginSettingsList(plugin.getId())
        return settings?.any { it === setting } == true
    }

    private fun isCurrentItem(item: UItem, view: View? = null): Boolean {
        if (!isViewReady() || !isCurrentSetting(item.settingItem ?: return false)) return false
        if (view == null) return true
        if (view.parent !== listView) return false
        val position = listView.getChildAdapterPosition(view)
        return position >= 0 && listView.adapter?.getItem(position) === item
    }

    constructor() : super()

    @JvmOverloads
    constructor(
        plugin: Plugin,
        targetSettingName: String? = null
    ) : this() {
        this.plugin = plugin
        this.targetSettingName = targetSettingName
    }

    @JvmOverloads
    constructor(
        plugin: Plugin,
        title: String?,
        settingsList: List<SettingItem>?,
        createSubFragmentCallback: PyObject?,
        targetSettingName: String? = null
    ) : this() {
        this.plugin = plugin
        this.customTitle = title
        this.settingItems = settingsList
        this.createSubFragmentCallback = createSubFragmentCallback
        this.targetSettingName = targetSettingName
    }

    fun setSettingsLinkPrefix(settingsLinkPrefix: String?): PluginSettingsActivity = apply {
        this.settingsLinkPrefix = settingsLinkPrefix
    }

    override val pageTint get() = PageTint.PLUGIN

    override fun getTitle(): String =
        translation.text(customTitle ?: plugin.getName()).orEmpty()

    override fun onFragmentCreate(): Boolean {
        if (!::plugin.isInitialized || !PluginsController.getInstance().isPluginActive(plugin)) return false
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.pluginSettingsRegistered)
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.pluginSettingsUnregistered)
        translation.addListener(this)
        translation.resetFailed()
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        destroyed = true
        settingsRefreshGeneration++
        // Release references owned by the fragment; the controller and current adapter may still own settings.
        settingItems = null
        createSubFragmentCallback = null
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.pluginSettingsRegistered)
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.pluginSettingsUnregistered)
        translation.removeListener(this)
        super.onFragmentDestroy()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        AndroidUtilities.runOnUIThread notification@{
            if (destroyed || isFinishing()) return@notification
            when (id) {
                NotificationCenter.pluginSettingsRegistered -> {
                    val updatedPluginId = args.firstOrNull() as? String
                    if (updatedPluginId != null && plugin.getId() != updatedPluginId) return@notification
                    if (!PluginsController.getInstance().isPluginActive(plugin)) return@notification

                    val callback = createSubFragmentCallback
                    if (callback != null) {
                        val generation = ++settingsRefreshGeneration
                        PluginsController.runOnPluginsQueue {
                            if (destroyed || !PluginsController.getInstance().isPluginActive(plugin)) return@runOnPluginsQueue
                            val subSettingsList = try {
                                val pySubDefinitions = callback.call() ?: return@runOnPluginsQueue
                                val engine = PluginsController.getEngines()[PluginsConstants.PYTHON] as? PythonPluginsEngine
                                    ?: return@runOnPluginsQueue
                                engine.parsePySettingDefinitions(pySubDefinitions.asList())
                            } catch (_: Exception) {
                                return@runOnPluginsQueue
                            }

                            AndroidUtilities.runOnUIThread {
                                if (destroyed || isFinishing() || generation != settingsRefreshGeneration ||
                                    !PluginsController.getInstance().isPluginActive(plugin)) return@runOnUIThread
                                settingItems = subSettingsList
                                if (isViewReady()) listView.adapter?.update(true)
                            }
                        }
                    } else {
                        if (!isViewReady()) return@notification
                        listView.adapter?.update(true)
                        resetItem?.let {
                            AndroidUtilities.updateViewVisibilityAnimated(
                                it,
                                PluginsController.getInstance().hasPluginSettingsPreferences(plugin.getId()),
                                0.5f,
                                true,
                                1f,
                                true
                            ) { actionBar?.requestLayout() }
                        }
                    }
                }

                NotificationCenter.pluginSettingsUnregistered -> {
                    val unregisteredPluginId = args.firstOrNull() as? String ?: return@notification
                    if (plugin.getId() == unregisteredPluginId && !PluginsController.getInstance().hasPluginSettings(plugin.getId())) {
                        settingsRefreshGeneration++
                        finishFragment()
                    }
                }
            }
        }
    }

    override fun createView(context: Context): View {
        badge = if (createSubFragmentCallback == null) createBadge(context) else null
        val contentView = super.createView(context)

        val menu: ActionBarMenu = actionBar.createMenu()
        translateItem = menu.addItem(1, 0).apply {
            val button = PluginTranslateButton(context, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider))
            addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))
            translateButton = button
            contentDescription = button.contentDescription
            AndroidUtilities.updateViewVisibilityAnimated(this, false, 0.5f, false)
            setOnClickListener { onTranslateClick() }
        }

        if (createSubFragmentCallback == null) {
            resetItem = menu.addItem(0, R.drawable.msg_reset).apply {
                contentDescription = getString(R.string.Reset)
                AndroidUtilities.updateViewVisibilityAnimated(
                    this,
                    PluginsController.getInstance().hasPluginSettingsPreferences(plugin.getId()),
                    0.5f,
                    false
                )
                tag = null
                setOnClickListener {
                    val dialog = AlertDialog.Builder(getContext(), resourceProvider).apply {
                        setTitle(getString(R.string.ResetSettings))
                        setMessage(AndroidUtilities.replaceTags(formatString(R.string.ResetPluginSettingsInfo, plugin.getName())))
                        setPositiveButton(getString(R.string.Reset)) { _, _ ->
                            if (!isViewReady() || !PluginsController.getInstance().isPluginActive(plugin)) return@setPositiveButton
                            fragmentView?.findFocus()?.clearFocus()
                            AndroidUtilities.updateViewVisibilityAnimated(it, false, 0.5f, true, 1f, true) {
                                actionBar?.requestLayout()
                            }
                            PluginsController.runOnPluginsQueue {
                                if (!PluginsController.getInstance().isPluginActive(plugin)) return@runOnPluginsQueue
                                PluginsController.getInstance().clearPluginSettingsPreferences(plugin.getId())
                                PluginsController.getInstance().loadPluginSettings(plugin.getId())
                                AndroidUtilities.runOnUIThread {
                                    if (!isViewReady() || !isLastFragment || !PluginsController.getInstance().isPluginActive(plugin)) return@runOnUIThread
                                    BulletinFactory.of(this@PluginSettingsActivity).createSimpleBulletin(
                                        R.raw.info,
                                        formatString(R.string.ResetPluginSettings, plugin.getName())
                                    ).show()
                                }
                            }
                        }
                        setNegativeButton(getString(R.string.Cancel), null)
                    }.create()

                    showDialog(dialog)
                    (dialog.getButton(DialogInterface.BUTTON_POSITIVE) as? TextView)
                        ?.setTextColor(Theme.getColor(Theme.key_text_RedBold))
                }
            }
        }

        checkTargetSetting()
        updateTranslateItem(false)
        fragmentView = contentView
        return contentView
    }

    /** The icon of the plugin, and what it is, under the title of its first page. */
    private fun createBadge(context: Context): View {
        val colors = pageColors
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val pack = plugin.getPack()
        if (pack != null && plugin.getIndex() >= 0) {
            val image = BackupImageView(context).apply {
                outlineProvider = ViewOutlineProviderImpl.boundsWithRoundRect(AndroidUtilities.dp(34f).toFloat())
                clipToOutline = true
                imageReceiver.setAutoRepeat(1)
            }
            MediaDataController.getInstance(currentAccount).setPlaceholderImageByIndex(image, pack, plugin.getIndex(), "200_200")
            box.addView(image, LayoutHelper.createLinear(104, 104, Gravity.CENTER_HORIZONTAL, 0, 20, 0, 24))
        } else {
            val picture = PluginScenes.Badge(context, PageIcon.PUZZLE, PluginScenes.colorOf(plugin.getId()))
            picture.setColors(colors)
            box.addView(picture, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        }
        plugin.getDescription()?.takeIf { it.isNotBlank() }?.let { text ->
            box.addView(EffectsTextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
                setTextColor(colors.sub)
                setLinkTextColor(colors.readable(colors.a, .2f))
                gravity = Gravity.CENTER
                movementMethod = AndroidUtilities.LinkMovementMethodMy()
                this.text = LocaleUtils.fullyFormatText(text)
            }, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 26f, 0f, 26f, 14f))
        }
        return box
    }

    override fun onTranslationChanged(failed: Boolean) {
        // Translation may complete before createView has assigned listView or after destruction.
        AndroidUtilities.runOnUIThread {
            if (!isViewReady() || !PluginsController.getInstance().isPluginActive(plugin)) return@runOnUIThread
            listView.adapter?.update(true)
            page?.setTitle(getTitle())
            updateTranslateItem(true)
            if (failed && isLastFragment)
                BulletinFactory.of(this).createErrorBulletin(getString(R.string.TranslationFailedAlert2)).show()
        }
    }

    private fun onTranslateClick() {
        if (isViewReady() && !translation.isLoading)
            translation.setEnabled(!translation.enabled)
    }

    private fun updateTranslateItem(animated: Boolean) {
        AndroidUtilities.updateViewVisibilityAnimated(
            translateItem,
            translation.isTranslatable || translation.enabled,
            0.5f,
            true,
            1f,
            animated
        ) { actionBar?.requestLayout() }
        translateButton?.let {
            it.setState(
                when {
                    !translation.enabled -> PluginTranslateButton.STATE_TRANSLATE
                    translation.isLoading -> PluginTranslateButton.STATE_LOADING
                    else -> PluginTranslateButton.STATE_RESET
                }
            )
            translateItem?.contentDescription = it.contentDescription
        }
    }

    private fun tr(text: String?): String? {
        text?.let(visibleTexts::add)
        return translation.text(text)
    }

    fun checkTargetSetting() {
        targetSettingItemId?.let {
            scrollToItem(it)
            targetSettingItemId = null
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        if (destroyed || !PluginsController.getInstance().isPluginActive(plugin)) return
        val javaSettings = settingItems
            ?: PluginsController.getInstance().getPluginSettingsList(plugin.getId())
        if (javaSettings.isNullOrEmpty()) return

        visibleTexts.clear()
        tr(customTitle ?: plugin.getName())
        badge?.let { items.add(UItem.asCustomShadow(it)) }

        var found = false
        for (settingDef in javaSettings) {
            val iconResId = settingDef.icon
                ?.takeIf { it.isNotEmpty() }
                ?.let { iconName ->
                    val context = ApplicationLoader.applicationContext
                    context.resources.getIdentifier(iconName, "drawable", context.packageName)
                } ?: 0

            val item = try {
                when (settingDef) {
                    is HeaderSetting -> {
                        settingDef.text?.let { text ->
                            PageText.Factory.section(tr(text)).apply {
                                settingItem = settingDef
                            }
                        }
                    }

                    is SwitchSetting -> {
                        val key = settingDef.key
                        val text = settingDef.text

                        if (key != null && text != null) {
                            val currentValue = PluginsController.getInstance()
                                .getPluginSettingBoolean(plugin.getId(), key, settingDef.defaultValue)

                            row(RowLook.SWITCH, iconResId, text, tr(text), settingDef.subtext?.takeIf { it.isNotEmpty() }?.let(::tr), null).apply {
                                setChecked(currentValue)
                                object2 = key
                                settingItem = settingDef
                            }
                        } else null
                    }

                    is InputSetting -> {
                        val key = settingDef.key
                        val text = settingDef.text

                        if (key != null && text != null) {
                            val currentValue = PluginsController.getInstance()
                                .getPluginSettingString(plugin.getId(), key, settingDef.defaultValue)

                            row(RowLook.LINK, iconResId, text, tr(text), null, currentValue).apply {
                                tr(settingDef.subtext)
                                object2 = key
                                settingItem = settingDef
                            }
                        } else null
                    }

                    is EditTextSetting -> {
                        if (settingDef.key != null && settingDef.hint != null) {
                            PluginEditTextCell.Factory.`as`(plugin, settingDef).apply {
                                text = tr(settingDef.hint)
                            }
                        } else null
                    }

                    is SelectorSetting -> {
                        val key = settingDef.key
                        val text = settingDef.text

                        if (key != null && text != null && settingDef.items.isNotEmpty()) {
                            var currentValue = PluginsController.getInstance().getPluginSettingInt(plugin.getId(), key, settingDef.defaultValue)
                            if (currentValue !in settingDef.items.indices) {
                                currentValue = settingDef.defaultValue.coerceIn(settingDef.items.indices)
                                PluginsController.getInstance().setPluginSetting(plugin.getId(), key, currentValue)
                            }

                            val selectorItems = settingDef.items.map { tr(it).orEmpty() }.toTypedArray()
                            row(RowLook.LINK, iconResId, text, tr(text), null, selectorItems[currentValue]).apply {
                                texts = selectorItems
                                intValue = currentValue
                                object2 = key
                                settingItem = settingDef
                            }
                        } else null
                    }

                    is TextSetting -> {
                        val kind = if (settingDef.createSubFragmentCallback != null) RowLook.LINK else RowLook.PLAIN
                        row(kind, iconResId, settingDef.text, tr(settingDef.text), settingDef.subtext?.takeIf { it.isNotEmpty() }?.let(::tr), null).apply {
                            settingItem = settingDef
                            accent = settingDef.accent
                            red = settingDef.red
                        }
                    }

                    is DividerSetting -> {
                        val formattedText = tr(settingDef.text)?.let {
                            LocaleUtils.fullyFormatText(it, this, null)
                        } ?: ""
                        val hasLinks = (formattedText as? Spanned)?.getSpans(0, formattedText.length, ClickableSpan::class.java)?.isNotEmpty() == true
                        when {
                            formattedText.isEmpty() -> PageText.Factory.gap()
                            hasLinks -> UItem.asShadow(formattedText)
                            else -> PageText.Factory.note(formattedText)
                        }
                    }

                    is CustomSetting -> {
                        val custom = settingDef.item ?: settingDef.factory?.create(plugin, settingDef, settingDef.factoryArgs)
                        custom?.apply {
                            settingItem = settingDef
                        }
                    }

                    else -> null
                }
            } catch (e: Exception) {
                Log.e("PluginSettings", "Error creating item", e)
                null
            }

            if (item != null) {
                item.id = getStableId(settingDef)
                val linkAlias = item.settingItem?.linkAlias
                if (!targetSettingName.isNullOrEmpty() && linkAlias == targetSettingName) {
                    targetSettingItemId = item.id
                    targetSettingName = null
                    found = true
                }
                items.add(item)
            }
        }

        if (!found && !targetSettingName.isNullOrEmpty()) {
            SettingsRegistry.getInstance().onSettingNotFound(this)
            targetSettingName = null
        }

        items.add(PageText.Factory.note(getString(R.string.AsteraPluginPageInfo)))
        items.add(PageText.Factory.gap(24))

        translation.check(visibleTexts)
        updateTranslateItem(true)
    }

    private fun row(kind: Int, picture: Int, name: String?, title: String?, about: String?, value: String?): UItem =
        PageRow.Factory.of(0, RowLook(kind).apply {
            iconRes = picture
            if (picture != 0) color = PluginScenes.colorOf(name)
        }, title, about, value)

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (!isCurrentItem(item, view)) return
        val settingItem = item.settingItem ?: return

        when (settingItem) {
            is TextSetting -> {
                val createSubFragmentCallback = settingItem.createSubFragmentCallback
                if (createSubFragmentCallback != null) {
                    openSubFragmentNative(item, createSubFragmentCallback)
                    return
                }

                settingItem.onClickCallback?.let { callback ->
                    try {
                        callback.call(view)
                    } catch (e: Throwable) { FileLog.e(e) }
                }
                return
            }

            is CustomSetting -> {
                val createSubFragmentCallback = settingItem.createSubFragmentCallback
                if (createSubFragmentCallback != null) {
                    openSubFragmentNative(item, createSubFragmentCallback)
                    return
                }

                try {
                    val factory = settingItem.factory
                    factory?.onClick(plugin, item, view)
                        ?: settingItem.onClickCallback?.call(view)
                } catch (e: Throwable) { FileLog.e(e) }
                return
            }
        }

        val key = item.object2 as? String ?: return

        when (settingItem) {
            is SwitchSetting -> when (view) {
                is PageRow -> toggleSwitch(item, key, !item.checked) { view.setChecked(it, true) }
                is TextCheckCell -> toggleSwitch(item, key, !view.isChecked) { view.isChecked = it }
                is NotificationsCheckCell -> toggleSwitch(item, key, !view.isChecked) { view.isChecked = it }
            }

            is SelectorSetting -> showSelectorDialog(item, view, key)
            is InputSetting -> showStringInputDialog(item, view, key)
        }
    }

    /** The plugin has the new value: the rows show it, and the row that was changed does not wait for it. */
    private fun showValue(item: UItem, view: View, value: String) {
        if (!isCurrentItem(item, view)) return
        if (view is TextCell) {
            view.setValue(value, true)
            return
        }
        item.textValue = value
        val position = listView.getChildAdapterPosition(view)
        if (position >= 0) listView.adapter?.notifyItemChanged(position)
    }

    private fun toggleSwitch(item: UItem, key: String, newValue: Boolean, setViewChecked: (Boolean) -> Unit) {
        val setting = item.settingItem as? SwitchSetting ?: return
        val onChange = setting.onChangeCallback
        setViewChecked(newValue)
        item.setChecked(newValue)
        PluginsController.runOnPluginsQueue {
            if (!PluginsController.getInstance().isPluginActive(plugin)) return@runOnPluginsQueue
            PluginsController.getInstance().setPluginSettingAndTriggerOnChange(
                plugin.getId(), key, newValue, onChange
            )
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        if (!isCurrentItem(item, view)) return false
        val settingItem = item.settingItem ?: return false

        settingItem.onLongClickCallback?.let { callback ->
            try {
                callback.call(view)
            } catch (e: Throwable) { FileLog.e(e) }
            return true
        }

        if (settingItem is CustomSetting) {
            settingItem.factory?.let { factory ->
                try {
                    factory.onLongClick(plugin, item, view)
                } catch (e: Throwable) { FileLog.e(e) }
                return true
            }
        }

        return false
    }

    private fun showStringInputDialog(item: UItem, view: View, key: String) {
        val inputSetting = item.settingItem as? InputSetting ?: return
        if (parentActivity == null) return

        var dialog: AlertDialog? = null
        val builder = AlertDialog.Builder(context, resourceProvider).apply {
            setTitle(item.text)
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        inputSetting.subtext?.let { subtext ->
            val textView = TextView(context).apply {
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
                text = translation.text(subtext)
            }
            container.addView(
                textView,
                LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT,
                    LayoutHelper.WRAP_CONTENT,
                    24f,
                    5f,
                    24f,
                    12f
                )
            )
        }

        val editText = EditTextBoldCursor(context).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setText(
                PluginsController.getInstance()
                    .getPluginSettingString(plugin.getId(), key, inputSetting.defaultValue)
            )
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText(getString(R.string.EnterValue))
            isFocusable = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setCursorColor(
                Theme.getColor(
                    Theme.key_windowBackgroundWhiteInputFieldActivated,
                    resourceProvider
                )
            )
            setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourceProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourceProvider),
            )
            background = null
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
        }

        val onDone = {
            val text = editText.text?.toString().orEmpty()
            dialog?.dismiss()
            if (isCurrentItem(item)) {
                showValue(item, view, text)
                val onChange = inputSetting.onChangeCallback
                PluginsController.runOnPluginsQueue {
                    if (!PluginsController.getInstance().isPluginActive(plugin)) return@runOnPluginsQueue
                    PluginsController.getInstance()
                        .setPluginSettingAndTriggerOnChange(plugin.getId(), key, text, onChange)
                }
            }
        }

        container.addView(
            editText,
            LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT,
                LayoutHelper.WRAP_CONTENT,
                24f,
                0f,
                24f,
                10f
            )
        )
        builder.makeCustomMaxHeight()
        builder.setView(container)
        builder.setWidth(AndroidUtilities.dp(292f))

        builder.setPositiveButton(getString(R.string.Done)) { _, _ -> onDone() }
        builder.setNegativeButton(getString(R.string.Cancel)) { dialogInterface, _ -> dialogInterface.dismiss() }

        dialog = builder.create().apply {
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

    private fun showSelectorDialog(item: UItem, view: View, key: String) {
        val selectorSetting = item.settingItem as? SelectorSetting ?: return
        if (parentActivity == null) return

        var dialog: Dialog? = null
        val linearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val selectorItems = selectorSetting.items.map { translation.text(it).orEmpty() }
        val currentValue = PluginsController.getInstance()
            .getPluginSettingInt(plugin.getId(), key, selectorSetting.defaultValue)

        for (i in selectorItems.indices) {
            val cell = RadioColorCell(parentActivity).apply {
                setPadding(AndroidUtilities.dp(4f), 0, AndroidUtilities.dp(4f), 0)
                setCheckColor(
                    Theme.getColor(Theme.key_radioBackground),
                    Theme.getColor(Theme.key_dialogRadioBackgroundChecked)
                )
                setTextAndValue(selectorItems[i], currentValue == i)
                background = Theme.createSelectorDrawable(
                    Theme.getColor(Theme.key_listSelector),
                    Theme.RIPPLE_MASK_ALL
                )
            }
            linearLayout.addView(cell)
            cell.setOnClickListener {
                dialog?.dismiss()
                if (!isCurrentItem(item)) return@setOnClickListener
                showValue(item, view, selectorItems[i])
                val onChange = selectorSetting.onChangeCallback
                PluginsController.runOnPluginsQueue {
                    if (!PluginsController.getInstance().isPluginActive(plugin)) return@runOnPluginsQueue
                    PluginsController.getInstance()
                        .setPluginSettingAndTriggerOnChange(plugin.getId(), key, i, onChange)
                }
            }
        }

        dialog = AlertDialog.Builder(parentActivity).apply {
            setTitle(item.text)
            setView(linearLayout)
            setNegativeButton(getString(R.string.Cancel), null)
        }.create()

        showDialog(dialog)
    }

    private fun getStableId(item: SettingItem): Int = when (item) {
        is SwitchSetting -> Objects.hash("switch", item.key)
        is InputSetting -> Objects.hash("input", item.key)
        is EditTextSetting -> Objects.hash("edit", item.key)
        is SelectorSetting -> Objects.hash("selector", item.key)
        is HeaderSetting -> Objects.hash("header", item.text)
        is DividerSetting -> Objects.hash("divider", item.text)
        is TextSetting -> Objects.hash("text", item.text)
        is CustomSetting -> Objects.hash(
            "custom",
            item.item?.id ?: item.factory?.hashCode(),
            item.factoryArgs?.hashCode()
        )
        else -> item.hashCode()
    }

    private fun openSubFragmentNative(item: UItem, callback: PyObject) {
        val setting = item.settingItem ?: return
        PluginsController.runOnPluginsQueue {
            if (!isCurrentSetting(setting)) return@runOnPluginsQueue

            val subSettingsList = try {
                val pySubDefinitions = callback.call() ?: return@runOnPluginsQueue
                val engine = PluginsController.getEngines()[PluginsConstants.PYTHON] as? PythonPluginsEngine
                    ?: return@runOnPluginsQueue
                engine.parsePySettingDefinitions(pySubDefinitions.asList())
            } catch (e: Exception) {
                FileLog.e("Error opening subfragment", e)
                return@runOnPluginsQueue
            }

            AndroidUtilities.runOnUIThread {
                if (!isViewReady() || !isLastFragment || !isCurrentSetting(setting)) return@runOnUIThread
                if (subSettingsList.isNotEmpty()) {
                    val originalText = (item.settingItem as? TextSetting)?.text ?: item.text
                    val title = originalText?.toString()?.takeIf { it.isNotEmpty() }
                        ?: customTitle
                        ?: plugin.getName()

                    val subPrefix = if (settingsLinkPrefix.isNullOrEmpty()) {
                        item.settingItem?.linkAlias.orEmpty()
                    } else {
                        "$settingsLinkPrefix:${item.settingItem?.linkAlias.orEmpty()}"
                    }

                    presentFragment(
                        PluginSettingsActivity(plugin, title, subSettingsList, callback)
                            .setSettingsLinkPrefix(subPrefix)
                    )
                }
            }
        }
    }
}