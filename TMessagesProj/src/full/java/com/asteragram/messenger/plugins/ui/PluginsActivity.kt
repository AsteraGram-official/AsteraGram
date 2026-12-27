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
import android.text.TextUtils
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.asteragram.messenger.editor
import com.asteragram.messenger.pinnedPlugins
import com.asteragram.messenger.plugins.Plugin
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.plugins.catalog.ui.PluginRepositoriesActivity
import com.asteragram.messenger.plugins.ui.components.EmptyPluginsView
import com.asteragram.messenger.plugins.ui.components.PluginCell
import com.asteragram.messenger.plugins.ui.components.PluginCellDelegate
import com.asteragram.messenger.plugins.utils.PluginsWatchdog
import com.asteragram.messenger.pluginsEngine
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.utils.text.LocaleUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class PluginsActivity : BasePreferencesActivity(), NotificationCenter.NotificationCenterDelegate {
    private var searching = false
    private var query: String? = null
    private var searchItem: ActionBarMenuItem? = null
    private var infoItem: ActionBarMenuItem? = null
    private var emptyView: EmptyPluginsView? = null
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

    override fun createView(context: Context): View {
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

        infoItem = actionBar.menu.addItem(1, R.drawable.msg_info)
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
            items.add(
                UItem.asRippleCheck(
                    0,
                    LocaleController.getString(R.string.EnablePluginsEngine)
                ).setChecked(pluginsEngine).also { it.checkRippleUntinted = true }
            )
        }
        if (!pluginsEngine) {
            return
        }

        val plugins = HashMap(PluginsController.getInstance().plugins)

        if (!searching) {
            items.add(UItem.asShadow())
            items.add(uButton(CATALOG_ID, LocaleController.getString(R.string.PluginCatalog), R.drawable.settings_business, searchable = false, showDivider = false))
            items.add(UItem.asShadow())
        }

        items.add(UItem.asSpace(AndroidUtilities.dp(8f)).setTransparent(true))

        if (searching && !TextUtils.isEmpty(query)) {
            plugins.values.removeIf { plugin ->
                !plugin.getName().lowercase().contains(query!!.lowercase())
            }
        }

        if (plugins.isEmpty()) {
            if (emptyView == null) {
                emptyView = EmptyPluginsView(context, resourceProvider)
            }
            val localEmptyView = emptyView ?: return

            if (searching) {
                if (localEmptyView.tag == null || localEmptyView.tag as Int != 1) {
                    MediaDataController.getInstance(UserConfig.selectedAccount)
                        .setPlaceholderImage(
                            localEmptyView.backupImageView,
                            "AnimatedEmojies",
                            "\uD83D\uDD0E",
                            "100_100"
                        )
                    localEmptyView.setTitle(null)
                    localEmptyView.setText(LocaleController.getString(R.string.PluginsNotFound))
                    localEmptyView.setButton(null, null)
                    localEmptyView.tag = 1
                }
            } else {
                if (localEmptyView.tag == null || localEmptyView.tag as Int != 2) {
                    MediaDataController.getInstance(UserConfig.selectedAccount)
                        .setPlaceholderImage(
                            localEmptyView.backupImageView,
                            "AnimatedEmojies",
                            "\uD83D\uDCC2",
                            "100_100"
                        )
                    localEmptyView.setTitle(LocaleController.getString(R.string.PluginsEmptyTitle))
                    localEmptyView.setText(LocaleUtils.formatWithUsernames(LocaleController.getString(R.string.PluginsEmptyInfo)))
                    localEmptyView.setButton(null, null)
                    localEmptyView.tag = 2
                }
            }

            items.add(
                UItem.asFullscreenCustom(
                    localEmptyView,
                    AndroidUtilities.dp(if (searching) 148f else 128f),
                    true
                ).setTransparent(true)
            )
        } else {
            val pinned = pinnedPlugins.mapNotNull { plugins[it] }
            val installed = plugins.values
                .filterNot { PluginsController.isPluginPinned(it.getId()) }
                .sortedWith(Comparator.comparing(Plugin::getName))

            if (!searching && pinned.isNotEmpty()) {
                items.add(UItem.asHeader(LocaleController.getString(R.string.AsteraSettingsPinnedPlugins)))
            }
            pinned.forEach { plugin ->
                items.add(createPluginItem(plugin))
                items.add(UItem.asSpace(AndroidUtilities.dp(8f)))
            }

            if (!searching && installed.isNotEmpty()) {
                items.add(UItem.asHeader(LocaleController.getString(R.string.AsteraSettingsInstalledPlugins)))
            }
            installed.forEach { plugin ->
                items.add(createPluginItem(plugin))
                items.add(UItem.asSpace(AndroidUtilities.dp(8f)))
            }
        }

        items.add(UItem.asSpace(AndroidUtilities.dp(4f)).setTransparent(true))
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
                (view as? PluginCell)?.setPinned(!isPinned)
                refreshPlugins()
                listView.smoothScrollToPosition(0)
            }

            override fun canOpenInExternalApp(): Boolean {
                if (PluginsController.getInstance().plugins[plugin.getId()] !== plugin) return false
                val engine = PluginsController.getInstance().getPluginEngine(plugin.getId())
                return engine != null && engine.canOpenInExternalApp()
            }
        })
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (!isViewReady() || listView.adapter?.getItem(position) !== item) return
        when {
            item.id == CATALOG_ID && pluginsEngine && !searching -> openCatalog()
            item.viewType == UniversalAdapter.VIEW_TYPE_CHECKRIPPLE -> togglePluginsEngine(view, item)
        }
    }

    private fun togglePluginsEngine(view: View, item: UItem) {
        if (isSwitchingEngineState) {
            return
        }
        val textCheckCell = view as? TextCheckCell ?: return
        isSwitchingEngineState = true

        pluginsEngine = !pluginsEngine
        editor.putBoolean("pluginsEngine", pluginsEngine).apply()

        textCheckCell.isChecked = pluginsEngine.also { item.checked = it }
        textCheckCell.setColors(
            Theme.key_windowBackgroundWhiteBlackText,
            Theme.key_switchTrackBlue,
            Theme.key_switchTrackBlueChecked,
            Theme.key_switchTrackBlueThumb,
            Theme.key_switchTrackBlueThumbChecked
        )
        textCheckCell.setBackgroundColorAnimated(
            pluginsEngine,
            Theme.getColor(Theme.key_windowBackgroundWhite),
        )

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
        presentFragment(PluginRepositoriesActivity())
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

                NotificationCenter.reloadInterface -> listView.invalidateViews()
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

    companion object {
        private const val CATALOG_ID = -100
    }
}
