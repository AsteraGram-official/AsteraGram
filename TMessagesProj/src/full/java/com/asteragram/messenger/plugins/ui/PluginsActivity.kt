/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.plugins.ui

import android.content.Context
import android.content.DialogInterface
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.asteragram.messenger.editor
import com.asteragram.messenger.pinnedPlugins
import com.asteragram.messenger.plugins.Plugin
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.plugins.catalog.ui.PluginCatalogActivity
import com.asteragram.messenger.plugins.ui.components.PluginCell
import com.asteragram.messenger.plugins.ui.components.PluginCellDelegate
import com.asteragram.messenger.plugins.utils.PluginsWatchdog
import com.asteragram.messenger.pluginsCompactView
import com.asteragram.messenger.pluginsEngine
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.PageChips
import com.asteragram.messenger.preferences.home.PageEmpty
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PagePair
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.PluginScenes
import com.asteragram.messenger.utils.text.LocaleUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class PluginsActivity : BasePreferencesActivity(), NotificationCenter.NotificationCenterDelegate {
    private var searching = false
    private var query: String? = null
    private var searchItem: ActionBarMenuItem? = null
    private var infoItem: ActionBarMenuItem? = null
    private lateinit var puzzle: PluginScenes.Puzzle
    private lateinit var tiles: PagePair
    private lateinit var compact: PageChips
    private lateinit var nothing: PageEmpty
    private lateinit var notFound: PageEmpty
    private var isSwitchingEngineState = false
    private var destroyed = false
    private val pendingPluginOperations = HashSet<String>()

    private fun isViewReady() = !destroyed && fragmentView != null && parentActivity != null && !isFinishing()

    private fun isCurrentPlugin(plugin: Plugin) =
        isViewReady() && PluginsController.getInstance().plugins[plugin.getId()] === plugin

    private fun refreshPlugins() {
        if (!isViewReady()) return
        listView.adapter?.update(false)
    }
    override fun onResume() {
        super.onResume()
        AndroidUtilities.runOnUIThread { showPluginOriginNotice() }
    }

    override fun onTransitionAnimationEnd(isOpen: Boolean, backward: Boolean) {
        super.onTransitionAnimationEnd(isOpen, backward)
        if (isOpen) AndroidUtilities.runOnUIThread { showPluginOriginNotice() }
    }

    private fun showPluginOriginNotice() {
        val activity = parentActivity ?: return
        if (isPaused() || isFinishing() || !isLastFragment() || visibleDialog != null) return
        val preferences = MessagesController.getGlobalMainSettings()
        val key = "asteragram_plugin_origin_notice_acknowledged"
        if (preferences.getBoolean(key, false)) return
        showDialog(
            AlertDialog.Builder(activity, resourceProvider)
                .setTitle(LocaleController.getString(R.string.Plugins))
                .setMessage(LocaleController.getString(R.string.AsteraPluginOriginNotice))
                .setPositiveButton(LocaleController.getString(R.string.OK)) { _, _ ->
                    preferences.edit().putBoolean(key, true).apply()
                }
                .create()
        )
    }

    override val pageTint get() = PageTint.PLUGINS

    override fun createView(context: Context): View {
        val colors = pageColors
        puzzle = PluginScenes.Puzzle(context)
        puzzle.setColors(colors)
        puzzle.setTogether(pluginsEngine, false)
        tiles = PagePair(context, colors)
            .addLink(PluginScenes.Big(context, PageIcon.NEWS).apply { setColors(colors) }, LocaleController.getString(R.string.AsteraPluginsCatalog), LocaleController.getString(R.string.AsteraPluginsCatalogInfo)) { openCatalog() }
            .addLink(PluginScenes.Big(context, PageIcon.SHIELD).apply { setColors(colors) }, LocaleController.getString(R.string.AsteraPluginsGuard), LocaleController.getString(R.string.AsteraPluginsGuardInfo)) { presentFragment(PluginsInfoActivity()) }
        compact = PageChips(context, colors) { _, _ ->
            pluginsCompactView = !pluginsCompactView
            compact.setSelected(0, pluginsCompactView, true)
            listView.adapter?.update(true)
        }.add(LocaleController.getString(R.string.AsteraPluginsCompact))
        compact.setSelected(0, pluginsCompactView, false)
        nothing = PageEmpty(context, PageIcon.PUZZLE, LocaleController.getString(R.string.AsteraPluginsNone), LocaleController.getString(R.string.AsteraPluginsNoneInfo), colors)
        notFound = PageEmpty(context, PageIcon.SEARCH, LocaleController.getString(R.string.AsteraPluginsNotFound), null, colors)
        val contentView = super.createView(context)

        searchItem = actionBar.menu
            .addItem(0, R.drawable.outline_header_search)
            .setIsSearchField(true)
            .setActionBarMenuItemSearchListener(object :
                ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                override fun onSearchExpand() {
                    searching = true
                    listView.adapter.update(true)
                    listView.scrollToPosition(0)
                    infoItem?.visibility = View.GONE
                }

                override fun onSearchCollapse() {
                    searching = false
                    query = null
                    listView.adapter.update(true)
                    listView.scrollToPosition(0)
                    infoItem?.visibility = View.VISIBLE
                }

                override fun onTextChanged(editText: EditText) {
                    query = editText.text.toString()
                    listView.adapter.update(true)
                    listView.scrollToPosition(0)
                }
            })
        searchItem?.setSearchPaddingStart(7)
        searchItem?.setSearchFieldHint(LocaleController.getString(R.string.Search))
        AndroidUtilities.updateViewVisibilityAnimated(
            searchItem,
            pluginsEngine && PluginsController.getInstance().plugins.isNotEmpty(),
            0.5f,
            false,
        )

        infoItem = actionBar.menu.addItem(1, R.drawable.msg_settings)
        infoItem?.contentDescription = LocaleController.getString(R.string.AsteraGuardTitle)
        infoItem?.setOnClickListener { presentFragment(PluginsInfoActivity()) }

        listView.setOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    parentActivity?.currentFocus?.let(AndroidUtilities::hideKeyboard)
                }
            }

        })

        fragmentView = contentView
        return contentView
    }

    override fun getTitle(): String = LocaleController.getString(R.string.Plugins)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        if (!searching) {
            items.add(UItem.asCustomShadow(puzzle))
            items.add(uSwitch(Item.ENGINE, PageIcon.PUZZLE, LocaleController.getString(R.string.AsteraPluginsOn), pluginsEngine, locked = isSwitchingEngineState, linkAlias = "pluginsEngine"))
            items.add(PageText.Factory.gap())
            items.add(UItem.asCustomShadow(tiles))
        }
        if (!pluginsEngine) return

        val all = HashMap(PluginsController.getInstance().plugins)
        val text = query?.trim()?.lowercase().orEmpty()
        val shown = if (searching && text.isNotEmpty()) all.filterValues { it.getName().lowercase().contains(text) || it.getAuthor().orEmpty().lowercase().contains(text) } else all
        if (shown.isEmpty()) {
            items.add(PageText.Factory.gap())
            items.add(UItem.asCustom(if (searching) notFound else nothing))
            return
        }
        if (!searching) {
            items.add(PageText.Factory.gap(4))
            hosted(uSwitch(Item.COMPACT, PageIcon.SLIDERS, LocaleController.getString(R.string.AsteraPluginsCompact), pluginsCompactView, linkAlias = "pluginsCompactView"), COMPACT_HOST)
            items.add(UItem.asCustomShadow(COMPACT_HOST, compact))
        }
        val pinned = pinnedPlugins.mapNotNull { shown[it] }
        val installed = shown.values
            .filterNot { PluginsController.isPluginPinned(it.getId()) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.getName() })
        addPlugins(items, pinned, R.string.AsteraSettingsPinnedPlugins)
        addPlugins(items, installed, R.string.AsteraSettingsInstalledPlugins)
        items.add(PageText.Factory.gap(24))
    }

    private fun addPlugins(items: ArrayList<UItem>, plugins: List<Plugin>, title: Int) {
        if (plugins.isEmpty()) return
        if (!searching) items.add(PageText.Factory.section(LocaleController.getString(title)))
        plugins.forEachIndexed { index, plugin ->
            if (index > 0) items.add(PageText.Factory.gap())
            items.add(createPluginItem(plugin))
        }
    }

    private fun createPluginItem(plugin: Plugin): UItem {
        return PluginCell.Factory.asPlugin(plugin, object : PluginCellDelegate {
            override fun sharePlugin() {
                if (!isCurrentPlugin(plugin)) return
                PluginsController.getInstance().getPluginEngine(plugin.getId())
                    ?.sharePlugin(plugin.getId())
            }

            override fun openInExternalApp() {
                if (!isCurrentPlugin(plugin)) return
                PluginsController.getInstance().getPluginEngine(plugin.getId())
                    ?.openInExternalApp(plugin.getId())
            }

            override fun deletePlugin() {
                if (!isCurrentPlugin(plugin) || plugin.getId() in pendingPluginOperations) return
                if (plugin.isNotResponding()) {
                    PluginsWatchdog.showNotRespondingAlert(plugin)
                    return
                }

                val builder = AlertDialog.Builder(parentActivity, resourceProvider)
                    .setTitle(LocaleController.getString(R.string.PluginDelete))
                    .setMessage(
                        AndroidUtilities.replaceTags(
                            LocaleController.formatString(
                                R.string.PluginDeleteInfo,
                                plugin.getName()
                            )
                        )
                    )
                    .setPositiveButton(LocaleController.getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                        if (!isCurrentPlugin(plugin) || !pendingPluginOperations.add(plugin.getId())) {
                            return@setPositiveButton
                        }
                        PluginsController.getInstance().deletePlugin(plugin.getId()) { error ->
                            AndroidUtilities.runOnUIThread {
                                pendingPluginOperations.remove(plugin.getId())
                                if (!isViewReady()) return@runOnUIThread
                                refreshPlugins()
                                if (error != null && isLastFragment()) {
                                    BulletinFactory.of(this@PluginsActivity)
                                        .createSimpleBulletin(R.raw.error, error).show()
                                }
                            }
                        }
                    }
                    .setNegativeButton(LocaleController.getString(R.string.Cancel), null)

                val dialog = builder.create()
                showDialog(dialog)
                val button = dialog.getButton(DialogInterface.BUTTON_POSITIVE) as? TextView
                button?.setTextColor(Theme.getColor(Theme.key_text_RedBold))
            }

            override fun togglePlugin(view: View) {
                if (!isCurrentPlugin(plugin) || plugin.getId() in pendingPluginOperations) return
                if (plugin.isNotResponding()) {
                    PluginsWatchdog.showNotRespondingAlert(plugin)
                    return
                }

                if (view !is PluginCell || !pendingPluginOperations.add(plugin.getId())) return
                val targetValue = !plugin.isEnabled()
                PluginsController.getInstance()
                    .setPluginEnabled(plugin.getId(), targetValue) { error ->
                        AndroidUtilities.runOnUIThread {
                            pendingPluginOperations.remove(plugin.getId())
                            if (!isViewReady()) return@runOnUIThread
                            refreshPlugins()
                            if (error != null && isLastFragment() && isCurrentPlugin(plugin)) {
                                BulletinFactory.of(this@PluginsActivity)
                                    .createSimpleBulletin(
                                        R.raw.error,
                                        LocaleController.formatString(
                                            if (targetValue) R.string.PluginEnableError else R.string.PluginDisableError,
                                            plugin.getName(),
                                        ),
                                        LocaleUtils.createCopySpan(this@PluginsActivity),
                                    ) {
                                        if (isViewReady() && isLastFragment() && AndroidUtilities.addToClipboard(error)) {
                                            BulletinFactory.of(this@PluginsActivity)
                                                .createCopyBulletin(LocaleController.getString(R.string.TextCopied))
                                                .show()
                                        }
                                    }
                                    .show()
                            }
                        }
                    }
            }

            override fun openPluginSettings() {
                if (!isCurrentPlugin(plugin) || plugin.getId() in pendingPluginOperations || !plugin.isEnabled()) return
                PluginsController.openPluginSettings(plugin.getId())
            }

            override fun pinPlugin(view: View) {
                if (!isCurrentPlugin(plugin)) return
                val isPinned = PluginsController.isPluginPinned(plugin.getId())
                PluginsController.setPluginPinned(plugin.getId(), !isPinned)
                if (isViewReady()) listView.adapter?.update(true)
            }

            override fun canOpenInExternalApp(): Boolean {
                if (PluginsController.getInstance().plugins[plugin.getId()] !== plugin) return false
                val engine = PluginsController.getInstance().getPluginEngine(plugin.getId())
                return engine != null && engine.canOpenInExternalApp()
            }
        })
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (isViewReady() && item.id == Item.ENGINE.ordinal + 1) togglePluginsEngine()
    }

    private fun togglePluginsEngine() {
        if (isSwitchingEngineState) return
        isSwitchingEngineState = true

        pluginsEngine = !pluginsEngine
        editor.putBoolean("pluginsEngine", pluginsEngine).apply()
        puzzle.setTogether(pluginsEngine, true)
        listView.adapter?.update(true)

        val onDone = Runnable {
            AndroidUtilities.runOnUIThread {
                isSwitchingEngineState = false
                if (!isViewReady()) return@runOnUIThread
                if (searching) {
                    actionBar.closeSearchField()
                }
                AndroidUtilities.updateViewVisibilityAnimated(
                    searchItem,
                    pluginsEngine && PluginsController.getInstance().plugins.isNotEmpty(),
                    0.5f,
                    true,
                )
                refreshPlugins()
            }
        }

        if (pluginsEngine) {
            PluginsController.getInstance().init(onDone)
        } else {
            PluginsController.getInstance().shutdown(onDone)
        }
    }

    private fun openCatalog() {
        presentFragment(PluginCatalogActivity())
    }

    override fun onFragmentCreate(): Boolean {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.pluginsUpdated)
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.reloadInterface)
        NotificationCenter.getGlobalInstance()
            .addObserver(this, NotificationCenter.pluginIsNotResponding)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        destroyed = true
        pendingPluginOperations.clear()
        NotificationCenter.getGlobalInstance()
            .removeObserver(this, NotificationCenter.pluginsUpdated)
        NotificationCenter.getGlobalInstance()
            .removeObserver(this, NotificationCenter.reloadInterface)
        NotificationCenter.getGlobalInstance()
            .removeObserver(this, NotificationCenter.pluginIsNotResponding)
        super.onFragmentDestroy()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        AndroidUtilities.runOnUIThread {
            if (!isViewReady()) return@runOnUIThread
            when (id) {
                NotificationCenter.pluginsUpdated -> {
                    AndroidUtilities.updateViewVisibilityAnimated(
                        searchItem,
                        pluginsEngine && PluginsController.getInstance().plugins.isNotEmpty(),
                        0.5f,
                        true,
                    )
                    refreshPlugins()
                }

                NotificationCenter.reloadInterface -> refreshPlugins()
                NotificationCenter.pluginIsNotResponding -> refreshPlugins()
            }
        }
    }

    override fun onBackPressed(invoked: Boolean): Boolean {
        if (searching) {
            if (invoked) {
                actionBar.closeSearchField()
            }
            return false
        }
        return super.onBackPressed(invoked)
    }

    private enum class Item {
        ENGINE, COMPACT
    }

    private companion object {
        const val COMPACT_HOST = -100
    }
}
