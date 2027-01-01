/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.plugins.ui

import android.content.Context
import android.view.View
import androidx.core.content.edit
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.plugins.PythonPluginsEngine
import com.asteragram.messenger.plugins.analyzer.AnalyzerUpdate
import com.asteragram.messenger.plugins.analyzer.AnalyzerUpdater
import com.asteragram.messenger.plugins.analyzer.PluginAnalyzer
import com.asteragram.messenger.plugins.ui.components.UnknownSourcesBottomSheet
import com.asteragram.messenger.pluginsDevMode
import com.asteragram.messenger.pluginsDisableArtOpts
import com.asteragram.messenger.pluginsEngine
import com.asteragram.messenger.pluginsPySdkAutoUpdate
import com.asteragram.messenger.pluginsPySdkBetaVersions
import com.asteragram.messenger.pluginsSafeMode
import com.asteragram.messenger.pluginsStaticAnalysis
import com.asteragram.messenger.pluginsUnknownSources
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageRow
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.PluginScenes
import com.asteragram.messenger.preferences.home.RowLook
import com.asteragram.messenger.security.SensitiveRequestSwitch
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class PluginsInfoActivity : BasePreferencesActivity(),
    NotificationCenter.NotificationCenterDelegate {
    enum class PreferenceItem {
        DEVELOPER_MODE,
        SAFE_MODE,
        SDK_AUTO_UPDATE,
        SDK_BETA_VERSIONS,
        CHECK_SDK_UPDATES,
        RESTORE_SDK_FROM_APK,
        PLUGINS_DISABLE_ART_OPTS,
        SDK_HEADER,
        UNKNOWN_SOURCES,
        STATIC_ANALYSIS,
        SENSITIVE_REQUESTS,
        CHECK_ANALYZER_UPDATES,
        MORE;

        fun getId(): Int = ordinal + 1
    }

    private lateinit var scan: PluginScenes.Scan
    private var moreOpen = false
    private var analyzerVersion: String? = null
    private var analyzerUpdatePending = false

    override fun getTitle(): String = getString(R.string.AsteraGuardTitle)

    override val pageTint get() = PageTint.ENGINE

    override fun createView(context: Context): View {
        scan = PluginScenes.Scan(context)
        scan.setColors(pageColors)
        scan.setOn(pluginsStaticAnalysis)
        return super.createView(context)
    }

    override fun onFragmentCreate(): Boolean {
        super.onFragmentCreate()

        NotificationCenter.getGlobalInstance().apply {
            addObserver(this@PluginsInfoActivity, NotificationCenter.pluginsPySdkInfoChanged)
            addObserver(this@PluginsInfoActivity, NotificationCenter.pluginAnalyzerUpdateChanged)
        }
        PythonPluginsEngine.Updater.notifyWhenChangeStatus = true
        return true
    }

    override fun onResume() {
        super.onResume()
        refreshAnalyzerInfo()
    }

    override fun onFragmentDestroy() {
        super.onFragmentDestroy()

        NotificationCenter.getGlobalInstance().apply {
            removeObserver(this@PluginsInfoActivity, NotificationCenter.pluginsPySdkInfoChanged)
            removeObserver(this@PluginsInfoActivity, NotificationCenter.pluginAnalyzerUpdateChanged)
        }
        PythonPluginsEngine.Updater.notifyWhenChangeStatus = false
        if (PythonPluginsEngine.Updater.status == 2 || PythonPluginsEngine.Updater.status == 5) {
            PythonPluginsEngine.Updater.status = 0
        }
        AnalyzerUpdater.clearResult()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (fragmentView == null || finishing) return
        when (id) {
            NotificationCenter.pluginsPySdkInfoChanged -> listView.adapter.update(true)
            NotificationCenter.pluginAnalyzerUpdateChanged -> {
                listView.adapter.update(true)
                if (AnalyzerUpdater.status != AnalyzerUpdater.Status.CHECKING &&
                    AnalyzerUpdater.status != AnalyzerUpdater.Status.LOADING
                ) refreshAnalyzerInfo()
            }
        }
    }

    private fun refreshAnalyzerInfo() {
        PluginAnalyzer.getUpdateInfo { version, pending ->
            if (fragmentView == null || finishing) return@getUpdateInfo
            if (analyzerVersion != version || analyzerUpdatePending != pending) {
                analyzerVersion = version
                analyzerUpdatePending = pending
                listView.adapter.update(true)
            }
        }
    }

    private fun analyzerSubtitle(): CharSequence {
        val version = analyzerVersion?.let { "v$it" }
        return when (AnalyzerUpdater.status) {
            AnalyzerUpdater.Status.CHECKING -> getString(R.string.CheckingForUpdates)
            AnalyzerUpdater.Status.LOADING -> getString(R.string.LoadingUpdate)
            AnalyzerUpdater.Status.FAILED -> getString(R.string.PluginComponentUpdateFailed)
            AnalyzerUpdater.Status.CURRENT, AnalyzerUpdater.Status.IDLE -> when {
                analyzerUpdatePending -> getString(R.string.PluginAnalyzerUpdatePending)
                AnalyzerUpdater.status == AnalyzerUpdater.Status.CURRENT -> getString(R.string.LatestVersionInstalled) + (version?.let { " ($it)" } ?: "")
                else -> version ?: getString(R.string.PluginAnalyzerBundled)
            }
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val off = !pluginsEngine
        items.add(UItem.asCustomShadow(scan))

        items.add(PageText.Factory.section(getString(R.string.AsteraGuardProtection)))
        items.add(uSwitch(PreferenceItem.STATIC_ANALYSIS, PageIcon.SEARCH, getString(R.string.AsteraGuardScan), pluginsStaticAnalysis, getString(R.string.AsteraGuardScanInfo), locked = off, linkAlias = "pluginsStaticAnalysis"))
        val asks = SensitiveRequestSwitch.getState()
        items.add(
            uSwitch(
                PreferenceItem.SENSITIVE_REQUESTS, PageIcon.LOCK, getString(R.string.AsteraGuardAsk), asks != SensitiveRequestSwitch.STATE_DISABLED,
                when (asks) {
                    SensitiveRequestSwitch.STATE_PENDING -> LocaleController.formatString(R.string.SensitiveRequestsConfirmPending, SensitiveRequestSwitch.formatDisableAt())
                    SensitiveRequestSwitch.STATE_DISABLED -> getString(R.string.SensitiveRequestsConfirmDisabled)
                    else -> getString(R.string.AsteraGuardAskInfo)
                },
                linkAlias = "sensitiveRequestConfirmations"
            )
        )
        items.add(uSwitch(PreferenceItem.UNKNOWN_SOURCES, PageIcon.GLOBE, getString(R.string.AsteraGuardUnknown), pluginsUnknownSources, getString(R.string.AsteraGuardUnknownInfo), locked = off, linkAlias = "pluginsUnknownSources"))
        items.add(uSwitch(PreferenceItem.SAFE_MODE, PageIcon.SHIELD, getString(R.string.AsteraGuardSafe), pluginsSafeMode, getString(R.string.AsteraGuardSafeInfo), linkAlias = "pluginsSafeMode"))

        items.add(PageText.Factory.section(getString(R.string.AsteraGuardParts)))
        val sdk = PythonPluginsEngine.Updater.status
        val sdkReady = sdk == 0 || sdk == 2 || sdk == 5
        val checkingAnalyzer = AnalyzerUpdater.status == AnalyzerUpdater.Status.CHECKING
        items.add(component(PreferenceItem.CHECK_SDK_UPDATES, PageIcon.CODE, "Python SDK", PythonPluginsEngine.Updater.getStateString(), sdk == 1 || sdk == 3, !checkingAnalyzer && sdkReady, "pluginsPySdkCheckUpdates"))
        if (AnalyzerUpdate.enabled) {
            items.add(component(PreferenceItem.CHECK_ANALYZER_UPDATES, PageIcon.SEARCH, getString(R.string.AsteraGuardAnalyzer), analyzerSubtitle(), checkingAnalyzer || AnalyzerUpdater.status == AnalyzerUpdater.Status.LOADING, sdk != 1 && AnalyzerUpdater.canCheck, "pluginAnalyzerCheckUpdates"))
        }
        items.add(uSwitch(PreferenceItem.SDK_AUTO_UPDATE, PageIcon.RESET, getString(R.string.AsteraGuardAuto), pluginsPySdkAutoUpdate, linkAlias = "pluginsPySdkAutoUpdate"))

        items.add(PageText.Factory.gap())
        items.add(uLink(PreferenceItem.MORE, PageIcon.GEAR, getString(R.string.AsteraGuardDevelopers), getString(if (moreOpen) R.string.AsteraMoreHide else R.string.AsteraMoreShow), searchable = false))
        // the search and the links know them while they are hidden
        val rare = arrayListOf(
            uSwitch(PreferenceItem.DEVELOPER_MODE, PageIcon.CODE, getString(R.string.AsteraGuardDeveloper), pluginsDevMode, locked = off || pluginsSafeMode, linkAlias = "pluginsDeveloperMode"),
            uSwitch(PreferenceItem.SDK_BETA_VERSIONS, PageIcon.BUG, getString(R.string.AsteraGuardBeta), pluginsPySdkBetaVersions, linkAlias = "pluginsPySdkBetaVersions"),
            uSwitch(PreferenceItem.PLUGINS_DISABLE_ART_OPTS, PageIcon.BOLT, getString(R.string.AsteraGuardArt), pluginsDisableArtOpts, getString(R.string.AsteraGuardArtInfo), locked = off, linkAlias = "pluginsDisableArtOpts"),
        )
        if (moreOpen) {
            items.addAll(rare)
            if (pluginsDevMode && !pluginsEngine && !PythonPluginsEngine.Updater.isSdkFromApk()) {
                items.add(uLink(PreferenceItem.RESTORE_SDK_FROM_APK, PageIcon.BIN, getString(R.string.RestoreSdkFromApk), searchable = false))
            }
        }
        items.add(PageText.Factory.gap(24))
    }

    /** A part that is updated by itself. */
    private fun component(item: PreferenceItem, icon: PageIcon, title: String, about: CharSequence?, busy: Boolean, ready: Boolean, alias: String): UItem =
        PageRow.Factory.of(
            item.getId(), RowLook(RowLook.PLAIN).icon(icon).apply { this.busy = busy; locked = !ready && !busy },
            title, about, if (ready) getString(R.string.AsteraGuardCheck) else null
        ).setEnabled(ready).setSearchable(this).setLinkAlias(alias, this)

    override fun scrollToItem(itemId: Int) {
        val rare = arrayOf(PreferenceItem.DEVELOPER_MODE, PreferenceItem.SDK_BETA_VERSIONS, PreferenceItem.PLUGINS_DISABLE_ART_OPTS)
        if (!moreOpen && rare.any { it.getId() == itemId }) {
            moreOpen = true
            listView.adapter?.update(false)
        }
        super.scrollToItem(itemId)
    }

    private fun isSwitch(item: PreferenceItem) = when (item) {
        PreferenceItem.DEVELOPER_MODE, PreferenceItem.SAFE_MODE, PreferenceItem.SDK_AUTO_UPDATE, PreferenceItem.SDK_BETA_VERSIONS,
        PreferenceItem.PLUGINS_DISABLE_ART_OPTS, PreferenceItem.UNKNOWN_SOURCES, PreferenceItem.STATIC_ANALYSIS, PreferenceItem.SENSITIVE_REQUESTS -> true
        else -> false
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (!item.enabled || item.id <= 0 || item.id > PreferenceItem.entries.size) return
        val clickedItem = PreferenceItem.entries[item.id - 1]

        if (clickedItem == PreferenceItem.MORE) {
            moreOpen = !moreOpen
            listView.adapter?.update(true)
        } else if (isSwitch(clickedItem) && (pluginsEngine || clickedItem == PreferenceItem.SAFE_MODE || clickedItem == PreferenceItem.SDK_AUTO_UPDATE || clickedItem == PreferenceItem.SDK_BETA_VERSIONS || clickedItem == PreferenceItem.SENSITIVE_REQUESTS)) {
            when (clickedItem) {
                PreferenceItem.DEVELOPER_MODE -> if (!pluginsSafeMode) toggleBooleanSettingAndRefresh(item) { value ->
                    pluginsDevMode = value
                    PluginsController.getInstance().checkDevServers()
                    BulletinFactory.of(this@PluginsInfoActivity)
                        .createSimpleBulletin(
                            if (pluginsDevMode) R.raw.contact_check else R.raw.error,
                            getString(if (pluginsDevMode) R.string.PluginsDevServerLaunched else R.string.PluginsDevServerStopped),
                        )
                        .show()
                }

                PreferenceItem.UNKNOWN_SOURCES -> {
                    if (pluginsUnknownSources) {
                        toggleBooleanSettingAndRefresh(item) { pluginsUnknownSources = it }
                    } else {
                        UnknownSourcesBottomSheet(this) {
                            toggleBooleanSettingAndRefresh(item) { pluginsUnknownSources = it }
                        }.show()
                    }
                }

                PreferenceItem.SAFE_MODE -> {
                    val prefs = PluginsController.getInstance().preferences
                    toggleBooleanSettingAndRefresh(item) { value ->
                        pluginsSafeMode = value
                        prefs.edit {
                            if (value) {
                                putString("crashed_plugin_id", "manual!")
                            } else {
                                remove("crashed_plugin_id")
                            }
                        }
                        PluginsController.getInstance().restart(value)
                    }
                }

                PreferenceItem.PLUGINS_DISABLE_ART_OPTS -> toggleBooleanSettingAndRefresh(item) { value ->
                    pluginsDisableArtOpts = value
                    PluginsController.applyArtOpts()
                    showRestartBulletin()
                }

                PreferenceItem.STATIC_ANALYSIS -> {
                    toggleBooleanSettingAndRefresh(item) { pluginsStaticAnalysis = it }
                    scan.setOn(pluginsStaticAnalysis)
                }

                PreferenceItem.SENSITIVE_REQUESTS -> {
                    if (SensitiveRequestSwitch.getState() == SensitiveRequestSwitch.STATE_ENFORCED) {
                        SensitiveRequestSwitch.requestDisable(this) { listView.adapter.update(true) }
                    } else {
                        SensitiveRequestSwitch.enforce()
                        listView.adapter.update(true)
                    }
                }

                PreferenceItem.SDK_AUTO_UPDATE -> toggleBooleanSettingAndRefresh(item) { pluginsPySdkAutoUpdate = it }

                PreferenceItem.SDK_BETA_VERSIONS -> toggleBooleanSettingAndRefresh(item) { pluginsPySdkBetaVersions = it }

                else -> Unit
            }
        } else if (clickedItem == PreferenceItem.CHECK_SDK_UPDATES) {
            if (AnalyzerUpdater.status != AnalyzerUpdater.Status.CHECKING) {
                PythonPluginsEngine.Updater.checkUpdates(true, this)
            }
        } else if (clickedItem == PreferenceItem.CHECK_ANALYZER_UPDATES) {
            if (PythonPluginsEngine.Updater.status != 1) {
                AnalyzerUpdater.check(force = true, source = this)
            }
        } else if (clickedItem == PreferenceItem.RESTORE_SDK_FROM_APK) {
            PythonPluginsEngine.Updater.restoreSdkFromApk()
            BulletinFactory.of(this@PluginsInfoActivity)
                .createSimpleBulletin(R.raw.contact_check, getString(R.string.RestartRequired))
                .show()
            listView.adapter.update(true)
        }
    }
}
