/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.plugins.catalog.ui

import android.annotation.SuppressLint
import android.content.Context
import android.text.SpannableStringBuilder
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.asteragram.messenger.plugins.catalog.CatalogPlugin
import com.asteragram.messenger.plugins.catalog.PluginCategory
import com.asteragram.messenger.preferences.home.HomeColors
import com.asteragram.messenger.preferences.home.PageGet
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.PluginScenes
import com.asteragram.messenger.utils.text.LocaleUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.R
import org.telegram.messenger.utils.ViewOutlineProviderImpl
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.LinkSpanDrawable
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalRecyclerView

/** A plugin of the catalog: its icon, what it is, and a button that installs it. */
@SuppressLint("ViewConstructor")
class CatalogPluginCell(
    context: Context,
    private val currentAccount: Int,
    private val resourcesProvider: Theme.ResourcesProvider?,
) : LinearLayout(context), Theme.Colorable {

    private val plate = PluginScenes.Plate(context)
    private val iconView = BackupImageView(context).apply {
        outlineProvider = ViewOutlineProviderImpl.boundsWithRoundRect(dp(15f).toFloat())
        clipToOutline = true
        imageReceiver.setAutoRepeat(1)
    }
    private val titleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
        typeface = AndroidUtilities.bold()
        gravity = start()
    }
    private val subtitleView = LinksTextView(context, 13f)
    private val descriptionView = LinksTextView(context, 14f).apply {
        maxLines = 4
        ellipsize = TextUtils.TruncateAt.END
    }
    private val get = PageGet(context)
    private var boundEntryId: Int? = null

    private fun start() = if (LocaleController.isRTL) Gravity.RIGHT else Gravity.LEFT

    init {
        orientation = HORIZONTAL
        layoutDirection = if (LocaleController.isRTL) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        setPadding(dp(15f), dp(14f), dp(15f), dp(14f))
        clipChildren = false
        clipToPadding = false
        val icon = FrameLayout(context)
        icon.addView(plate, FrameLayout.LayoutParams(dp(46f), dp(46f)))
        icon.addView(iconView, FrameLayout.LayoutParams(dp(46f), dp(46f)))
        addView(icon, LayoutParams(dp(46f), dp(46f)).apply { marginEnd = dp(12f) })
        val texts = LinearLayout(context).apply { orientation = VERTICAL }
        val names = LinearLayout(context).apply { orientation = VERTICAL }
        names.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        names.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 1f, 0f, 0f))
        // the button is beside the name only: what is under it takes the whole width
        val head = LinearLayout(context).apply { orientation = HORIZONTAL }
        head.addView(names, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10f) })
        head.addView(get, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3f) })
        texts.addView(head, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        texts.addView(descriptionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 5f, 0f, 0f))
        addView(texts, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        updateColors()
    }

    override fun updateColors() {
        val colors = HomeColors(resourcesProvider, PageTint.CATALOG)
        plate.setColors(colors)
        get.setColors(colors)
        titleView.setTextColor(colors.ink)
        val link = colors.readable(colors.a, if (colors.dark) .3f else .1f)
        arrayOf(subtitleView, descriptionView).forEach {
            it.setTextColor(colors.sub)
            it.setLinkTextColor(link)
        }
    }

    fun set(plugin: CatalogPlugin, state: Int, versionLabel: CharSequence?, isNew: Boolean, loading: Boolean, detailsAvailable: Boolean, onGet: OnClickListener?) {
        get.setOnPress { onGet?.onClick(this) }
        val animated = boundEntryId == plugin.entryId
        boundEntryId = plugin.entryId
        val metadata = plugin.metadata?.takeIf { it.error == null }
        val categories = plugin.categories
        val icon = metadata?.icon?.takeIf { ICON_PATTERN.matches(it) }
        plate.set(iconOf(categories.firstOrNull()), PluginScenes.colorOf(plugin.pluginId ?: plugin.fileName))
        if (icon != null) loadIcon(icon) else showPlaceholder()

        titleView.text = metadata?.name ?: plugin.fileName.substringBeforeLast('.')
        subtitleView.text = SpannableStringBuilder().apply {
            val add = { part: CharSequence? ->
                if (!part.isNullOrEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append(part)
                }
            }
            if (isNew) add(LocaleController.getString(R.string.AsteraCatalogNew))
            add(versionLabel)
            add(categories.firstOrNull()?.let { LocaleController.getString(it.titleRes) })
            add(if (metadata != null) LocaleUtils.formatWithUsernames(metadata.author ?: LocaleController.getString(R.string.PluginNoAuthor)) else AndroidUtilities.formatFileSize(plugin.size))
        }
        descriptionView.text = when {
            metadata != null -> LocaleUtils.fullyFormatText(
                metadata.description?.take(MAX_DESCRIPTION_LENGTH)?.dropLastWhile { it.isHighSurrogate() }
                    ?: LocaleController.getString(R.string.PluginNoDescription)
            )
            plugin.isFailed -> LocaleController.getString(R.string.PluginCatalogInfoFailed)
            !detailsAvailable -> LocaleController.getString(R.string.PluginCatalogInfoUnavailable)
            else -> LocaleController.getString(R.string.PluginCatalogInfoLoading)
        }
        val title = when (state) {
            STATE_UPDATE -> R.string.AsteraCatalogUpdate
            STATE_INSTALLED -> R.string.AsteraCatalogHere
            else -> R.string.AsteraCatalogGet
        }
        get.set(LocaleController.getString(title), state == STATE_INSTALLED, loading, animated)
    }

    private fun loadIcon(icon: String) {
        iconView.visibility = VISIBLE
        plate.visibility = GONE
        val separator = icon.lastIndexOf('/')
        val setName = icon.substring(0, separator)
        val index = icon.substring(separator + 1).toInt()
        val mediaDataController = MediaDataController.getInstance(currentAccount)
        mediaDataController.setPlaceholderImageByIndex(iconView, setName, index, "100_100", resourcesProvider)
        val tag = iconView.tag
        val inputStickerSet = TLRPC.TL_inputStickerSetShortName().apply { short_name = setName }
        mediaDataController.getStickerSet(inputStickerSet, 0, false) { set ->
            if (iconView.tag == tag && set?.documents?.getOrNull(index) == null) {
                showPlaceholder()
            }
        }
    }

    private fun showPlaceholder() {
        iconView.tag = null
        iconView.setImageDrawable(null)
        iconView.visibility = GONE
        plate.visibility = VISIBLE
    }

    private inner class LinksTextView(context: Context, size: Float) : LinkSpanDrawable.LinksTextView(context, resourcesProvider) {

        init {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
            typeface = AndroidUtilities.regular()
            gravity = start()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.action == MotionEvent.ACTION_DOWN && hit(event.x.toInt(), event.y.toInt()) != null) {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            return super.onTouchEvent(event)
        }
    }

    class Factory : UItem.UItemFactory<CatalogPluginCell>() {
        override fun createView(
            context: Context,
            listView: RecyclerListView,
            currentAccount: Int,
            classGuid: Int,
            resourcesProvider: Theme.ResourcesProvider?,
        ): CatalogPluginCell = CatalogPluginCell(context, currentAccount, resourcesProvider)

        override fun bindView(
            view: View,
            item: UItem,
            divider: Boolean,
            adapter: UniversalAdapter,
            listView: UniversalRecyclerView,
        ) {
            val plugin = item.`object` as? CatalogPlugin ?: return
            (view as? CatalogPluginCell)?.set(plugin, item.intValue, item.text, item.accent, item.checked, !item.locked, item.clickCallback)
        }

        override fun equals(a: UItem, b: UItem): Boolean = a.id == b.id

        override fun contentsEquals(a: UItem, b: UItem): Boolean {
            val pluginA = a.`object` as? CatalogPlugin ?: return false
            val pluginB = b.`object` as? CatalogPlugin ?: return false
            return pluginA.documentId == pluginB.documentId &&
                pluginA.metadata == pluginB.metadata &&
                a.intValue == b.intValue &&
                TextUtils.equals(a.text, b.text) &&
                a.checked == b.checked &&
                a.accent == b.accent &&
                a.locked == b.locked
        }

        companion object {
            init {
                setup(Factory())
            }

            fun of(
                plugin: CatalogPlugin,
                state: Int,
                versionLabel: CharSequence?,
                isNew: Boolean,
                loading: Boolean,
                detailsAvailable: Boolean,
                onGet: OnClickListener,
            ): UItem = UItem.ofFactory(Factory::class.java).apply {
                id = (plugin.repositoryId * 31 + plugin.entryId).hashCode()
                `object` = plugin
                intValue = state
                text = versionLabel
                accent = isNew
                checked = loading
                locked = !detailsAvailable
                clickCallback = onGet
            }
        }
    }

    companion object {
        const val STATE_GET = 0
        const val STATE_UPDATE = 1
        const val STATE_INSTALLED = 2

        private const val MAX_DESCRIPTION_LENGTH = 512
        private val ICON_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9_]*/\\d{1,9}$")

        fun iconOf(category: PluginCategory?): PageIcon = when (category) {
            PluginCategory.APPEARANCE -> PageIcon.PEN
            PluginCategory.CHATS -> PageIcon.CHAT
            PluginCategory.MEDIA -> PageIcon.IMAGE
            PluginCategory.PRIVACY -> PageIcon.LOCK
            PluginCategory.TOOLS -> PageIcon.GEAR
            PluginCategory.INTEGRATIONS -> PageIcon.BOLT
            PluginCategory.FUN -> PageIcon.PLAY
            PluginCategory.LIBRARIES -> PageIcon.DATA
            null -> PageIcon.PUZZLE
        }
    }
}
