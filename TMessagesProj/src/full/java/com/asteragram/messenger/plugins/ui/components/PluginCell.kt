/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.plugins.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.text.SpannableStringBuilder
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.asteragram.messenger.plugins.Plugin
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.pluginsCompactView
import com.asteragram.messenger.preferences.home.HomeColors
import com.asteragram.messenger.preferences.home.HomeToggle
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.PageTool
import com.asteragram.messenger.preferences.home.PluginScenes
import com.asteragram.messenger.utils.AppUtils
import com.asteragram.messenger.utils.text.LocaleUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.utils.ViewOutlineProviderImpl
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EffectsTextView
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalRecyclerView
import org.telegram.ui.LaunchActivity

/** An installed plugin: its icon, what it is, what can be done with it, and a switch. */
@SuppressLint("ViewConstructor")
class PluginCell(context: Context, private val resourcesProvider: Theme.ResourcesProvider? = null) : LinearLayout(context),
    NotificationCenter.NotificationCenterDelegate, Theme.Colorable {

    private val plate = PluginScenes.Plate(context)
    private val imageView = BackupImageView(context).apply {
        outlineProvider = ViewOutlineProviderImpl.boundsWithRoundRect(dp(15f).toFloat())
        clipToOutline = true
        imageReceiver.setAutoRepeat(1)
    }
    private val nameView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
        typeface = AndroidUtilities.bold()
        gravity = start()
    }
    private val subtitleView = text(13f)
    private val descriptionView = text(14f)
    private val requirementsView = PluginRequirementsView(context, resourcesProvider)
    private val settingsButton = PageTool(context, PageIcon.GEAR, LocaleController.getString(R.string.AsteraPluginSettings)) { delegate?.openPluginSettings() }
    private val pinButton = PageTool(context, PageIcon.PIN, LocaleController.getString(R.string.AsteraPluginPin)) { delegate?.pinPlugin(this) }
    private val shareButton = PageTool(context, PageIcon.SHARE, LocaleController.getString(R.string.ShareFile)) { delegate?.sharePlugin() }
    private val openInButton = PageTool(context, PageIcon.OPEN, LocaleController.getString(R.string.AsteraPluginOpenIn)) { delegate?.openInExternalApp() }
    private val deleteButton = PageTool(context, PageIcon.BIN, LocaleController.getString(R.string.PluginDelete)) { delegate?.deletePlugin() }
    private val more = LinearLayout(context).apply { orientation = VERTICAL }
    private val toggle = HomeToggle(context).apply { setSmall() }

    private var plugin: Plugin? = null
    private var delegate: PluginCellDelegate? = null

    private fun start() = if (LocaleController.isRTL) Gravity.RIGHT else Gravity.LEFT

    private fun text(size: Float) = EffectsTextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
        typeface = AndroidUtilities.regular()
        movementMethod = AndroidUtilities.LinkMovementMethodMy()
        gravity = start()
    }

    init {
        orientation = HORIZONTAL
        layoutDirection = if (LocaleController.isRTL) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        setPadding(dp(15f), dp(14f), dp(15f), dp(14f))
        clipChildren = false
        clipToPadding = false

        val icon = FrameLayout(context)
        icon.addView(plate, FrameLayout.LayoutParams(dp(46f), dp(46f)))
        icon.addView(imageView, FrameLayout.LayoutParams(dp(46f), dp(46f)))
        addView(icon, LayoutParams(dp(46f), dp(46f)).apply { marginEnd = dp(12f) })

        val texts = LinearLayout(context).apply { orientation = VERTICAL }
        val names = LinearLayout(context).apply { orientation = VERTICAL }
        names.addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        names.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 1f, 0f, 0f))
        // the switch is beside the name only: what is under it takes the whole width
        val head = LinearLayout(context).apply { orientation = HORIZONTAL }
        head.addView(names, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10f) })
        head.addView(toggle, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6f) })
        texts.addView(head, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        more.addView(descriptionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 5f, 0f, 0f))
        more.addView(requirementsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 8f, 0f, 0f))
        val tools = LinearLayout(context).apply { orientation = HORIZONTAL }
        arrayOf(settingsButton, pinButton, shareButton, openInButton, deleteButton).forEach {
            tools.addView(it, LayoutParams(dp(40f), dp(40f)).apply { marginEnd = dp(6f) })
        }
        more.addView(tools, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 10f, 0f, 0f))
        texts.addView(more, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        addView(texts, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        toggle.setOnClickListener { delegate?.togglePlugin(this) }
        updateColors()
    }

    override fun updateColors() {
        val colors = HomeColors(resourcesProvider, PageTint.PLUGINS)
        plate.setColors(colors)
        toggle.setColors(colors)
        arrayOf(settingsButton, pinButton, shareButton, openInButton, deleteButton).forEach { it.setColors(colors) }
        nameView.setTextColor(colors.ink)
        val link = colors.readable(colors.a, if (colors.dark) .35f else .1f)
        subtitleView.setTextColor(colors.sub)
        subtitleView.setLinkTextColor(link)
        descriptionView.setLinkTextColor(link)
        descriptionView.setTextColor(if (plugin?.let { it.hasError() || it.isNotResponding() } == true) RED else colors.sub)
    }

    fun set(plugin: Plugin?, pluginCellDelegate: PluginCellDelegate?) {
        if (plugin == null || pluginCellDelegate == null) return
        val same = this.plugin?.getId() == plugin.getId()
        delegate = pluginCellDelegate
        this.plugin = plugin

        val broken = plugin.isNotResponding() || plugin.hasError()
        val hasImage = plugin.getPack() != null && plugin.getIndex() >= 0
        imageView.visibility = if (hasImage) VISIBLE else GONE
        plate.visibility = if (hasImage) GONE else VISIBLE
        if (hasImage) {
            MediaDataController.getInstance(UserConfig.selectedAccount).setPlaceholderImageByIndex(imageView, plugin.getPack(), plugin.getIndex(), "100_100")
        } else {
            imageView.setImageDrawable(null)
            plate.set(if (broken) PageIcon.BUG else PageIcon.PUZZLE, if (broken) RED else PluginScenes.colorOf(plugin.getId()))
        }
        plate.setOn(plugin.isEnabled() || broken, same)
        imageView.alpha = if (plugin.isEnabled() || broken) 1f else .5f

        nameView.text = plugin.getName()
        subtitleView.text = SpannableStringBuilder(plugin.getVersion() ?: "").apply {
            plugin.getAuthor()?.takeIf { it.isNotEmpty() }?.let {
                if (isNotEmpty()) append(" · ")
                append(LocaleUtils.formatWithUsernames(it))
            }
        }
        subtitleView.visibility = if (TextUtils.isEmpty(subtitleView.text)) GONE else VISIBLE

        descriptionView.typeface = if (broken && !plugin.isNotResponding()) AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MONO) else AndroidUtilities.regular()
        descriptionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, if (broken && !plugin.isNotResponding()) 12f else 14f)
        descriptionView.text = when {
            plugin.isNotResponding() -> LocaleController.getString(R.string.PluginIsNotResponding)
            plugin.hasError() -> plugin.getError()?.localizedMessage ?: plugin.getError()?.toString()
            else -> LocaleUtils.fullyFormatText(plugin.getDescription())
        }
        descriptionView.visibility = if (TextUtils.isEmpty(descriptionView.text)) GONE else VISIBLE
        if (plugin.hasError() && !plugin.isNotResponding()) {
            descriptionView.setOnClickListener {
                if (AndroidUtilities.addToClipboard(AppUtils.stackTraceToString(plugin.getError()))) {
                    BulletinFactory.of(LaunchActivity.getSafeLastFragment()).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show()
                }
            }
        } else {
            descriptionView.setOnClickListener(null)
            descriptionView.isClickable = false
        }
        requirementsView.setRequirements(plugin.getRequirements())

        toggle.visibility = if (broken) GONE else VISIBLE
        toggle.setChecked(plugin.isEnabled(), same)
        toggle.contentDescription = plugin.getName()
        settingsButton.visibility = if (plugin.isEnabled() && PluginsController.getInstance().hasPluginSettings(plugin.getId())) VISIBLE else GONE
        openInButton.visibility = if (pluginCellDelegate.canOpenInExternalApp()) VISIBLE else GONE
        setPinned(PluginsController.isPluginPinned(plugin.getId()), same)

        // in the compact list a tap opens the rest of the card
        val compact = pluginsCompactView && !broken
        more.visibility = if (compact && plugin.getId() !in opened) GONE else VISIBLE
        setOnClickListener(if (!compact) null else OnClickListener {
            if (!opened.remove(plugin.getId())) opened.add(plugin.getId())
            val open = plugin.getId() in opened
            more.visibility = if (open) VISIBLE else GONE
            if (open) {
                more.alpha = 0f
                more.animate().alpha(1f).setDuration(260).start()
            }
        })
        isClickable = compact
        updateColors()
    }

    fun setPinned(pinned: Boolean, animated: Boolean = true) = pinButton.setActive(pinned, animated)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.pluginSettingsRegistered)
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.pluginSettingsUnregistered)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.pluginSettingsRegistered)
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.pluginSettingsUnregistered)
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        val plugin = plugin ?: return
        if (args.firstOrNull() as? String != plugin.getId()) return
        AndroidUtilities.runOnUIThread {
            if (this.plugin === plugin) {
                settingsButton.visibility = if (id == NotificationCenter.pluginSettingsRegistered && plugin.isEnabled()) VISIBLE else GONE
            }
        }
    }

    class Factory : UItem.UItemFactory<PluginCell>() {
        override fun createView(
            context: Context,
            listView: RecyclerListView,
            currentAccount: Int,
            classGuid: Int,
            resourcesProvider: Theme.ResourcesProvider?,
        ): PluginCell = PluginCell(context, resourcesProvider)

        override fun bindView(
            view: View,
            item: UItem,
            divider: Boolean,
            adapter: UniversalAdapter,
            listView: UniversalRecyclerView
        ) {
            if (view is PluginCell) {
                view.set(item.`object` as? Plugin, item.object2 as? PluginCellDelegate)
            }
        }

        override fun equals(a: UItem, b: UItem): Boolean = a.id == b.id

        override fun contentsEquals(a: UItem, b: UItem): Boolean {
            if (a.id != b.id) return false
            if (a.intValue != b.intValue) return false

            val plugin1 = a.`object` as? Plugin ?: return false
            val plugin2 = b.`object` as? Plugin ?: return false

            return plugin1 == plugin2
        }

        override fun isClickable(): Boolean = false

        companion object {
            init {
                setup(Factory())
            }

            @JvmStatic
            fun asPlugin(plugin: Plugin, pluginCellDelegate: PluginCellDelegate): UItem {
                return UItem.ofFactory(Factory::class.java).apply {
                    id = plugin.getId().hashCode()
                    `object` = plugin
                    object2 = pluginCellDelegate
                    intValue =
                        (if (plugin.isNotResponding()) 1 else 0) or (if (plugin.isEnabled()) 2 else 0) or (if (plugin.hasError()) 4 else 0) or
                            (if (pluginsCompactView) 8 else 0) or (if (PluginsController.isPluginPinned(plugin.getId())) 16 else 0)
                }
            }
        }
    }

    private companion object {
        const val RED = 0xFFFF3B30.toInt()

        /** the cards that are open in the compact list */
        val opened = HashSet<String>()
    }
}
