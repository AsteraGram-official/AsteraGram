package com.asteragram.messenger.proxy

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import com.asteragram.messenger.ProxyDisableCondition
import com.asteragram.messenger.isProxyDisabledOn
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.HomeSegment
import com.asteragram.messenger.preferences.home.PageBox
import com.asteragram.messenger.preferences.home.PageButton
import com.asteragram.messenger.preferences.home.PageChips
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageRow
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.ProxyRadar
import com.asteragram.messenger.preferences.home.RowLook
import com.asteragram.messenger.setProxyDisabledOn
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.ProxyRotationController
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.ProxySettingsActivity

/** AsteraGram: the proxies, and the search for a fast public one. Telegram opens it as its own ProxyListActivity. */
open class ProxyPageActivity : BasePreferencesActivity(), NotificationCenter.NotificationCenterDelegate {

    private val proxies = ArrayList<SharedConfig.ProxyInfo>()
    private val conditions = ProxyDisableCondition.entries
    private val controller get() = ProxyController.getInstance()
    private var connection = 0

    private lateinit var radar: ProxyRadar
    private lateinit var button: PageButton
    private lateinit var timeout: PageBox
    private lateinit var disable: PageBox
    private lateinit var chips: PageChips

    private val enabled: Boolean
        get() = MessagesController.getGlobalMainSettings().getBoolean("proxy_enabled", false) && controller.currentProxy != null
    private val connected: Boolean
        get() = connection == ConnectionsManager.ConnectionStateConnected || connection == ConnectionsManager.ConnectionStateUpdating

    private val finder = object : AutoProxyFinder.Callback {
        override fun onStatus(message: String?) = show()

        override fun onChecked(pingMs: Int) {
            if (::radar.isInitialized) radar.addAnswer(pingMs)
        }

        override fun onFinished(success: Boolean, chosen: SharedConfig.ProxyInfo?, pingMs: Int) {
            reload()
            if (fragmentView == null || parentActivity == null) return
            if (success) {
                BulletinFactory.of(this@ProxyPageActivity).createSuccessBulletin(formatString(R.string.AsteraAutoProxyConnected, pingMs)).show()
            } else {
                BulletinFactory.of(this@ProxyPageActivity).createErrorBulletin(getString(R.string.AsteraAutoProxyNone)).show()
            }
        }
    }

    override fun getTitle(): String = getString(R.string.Proxy)

    override val pageTint get() = PageTint.PROXY

    override fun onFragmentCreate(): Boolean {
        controller.loadProxyList()
        connection = ConnectionsManager.getInstance(currentAccount).connectionState
        val global = NotificationCenter.getGlobalInstance()
        global.addObserver(this, NotificationCenter.proxyChangedByRotation)
        global.addObserver(this, NotificationCenter.proxySettingsChanged)
        global.addObserver(this, NotificationCenter.proxyCheckDone)
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.didUpdateConnectionState)
        AutoProxyFinder.attach(finder)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        super.onFragmentDestroy()
        AutoProxyFinder.detach(finder)
        val global = NotificationCenter.getGlobalInstance()
        global.removeObserver(this, NotificationCenter.proxyChangedByRotation)
        global.removeObserver(this, NotificationCenter.proxySettingsChanged)
        global.removeObserver(this, NotificationCenter.proxyCheckDone)
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.didUpdateConnectionState)
    }

    override fun createView(context: Context): View {
        val colors = pageColors
        radar = ProxyRadar(context)
        radar.setColors(colors)
        button = PageButton(context, "", colors) { if (AutoProxyFinder.isRunning()) stopFinding() else find() }

        val timeouts = ProxyRotationController.ROTATION_TIMEOUTS
        val segment = HomeSegment(context, timeouts.map { formatString(R.string.AsteraProxySeconds, it) as CharSequence }.toTypedArray(), false, 50, resourceProvider) { index, _ ->
            SharedConfig.proxyRotationTimeout = index
            SharedConfig.saveConfig()
        }
        segment.setColors(colors)
        segment.setSelected(SharedConfig.proxyRotationTimeout.coerceIn(0, timeouts.size - 1), false)
        timeout = PageBox(context, getString(R.string.AsteraProxyWait), segment, colors)

        chips = PageChips(context, colors) { index, _ ->
            val condition = conditions[index]
            setProxyDisabledOn(condition, !isProxyDisabledOn(condition))
            chips.setSelected(index, isProxyDisabledOn(condition), true)
            ApplicationLoader.checkProxyForNetworkState()
        }
        conditions.forEachIndexed { index, condition ->
            when (condition) {
                ProxyDisableCondition.VPN -> chips.add(getString(R.string.ProxyDisableOnVpn), PageIcon.KEY)
                ProxyDisableCondition.MOBILE_DATA -> chips.add(getString(R.string.ProxyDisableOnMobileData), PageIcon.MOBILE)
                else -> chips.add(getString(R.string.ProxyDisableOnWiFi), PageIcon.WIFI)
            }
            chips.setSelected(index, isProxyDisabledOn(condition), false)
        }
        disable = PageBox(context, getString(R.string.AsteraProxyOffWhen), chips, colors)

        sort()
        show()
        // those which were not checked for long are checked at once
        check(proxies.filter { it.availableCheckTime == 0L || SystemClock.elapsedRealtime() - it.availableCheckTime > FRESH })
        return super.createView(context)
    }

    // what is on the page

    private fun sort() {
        proxies.clear()
        proxies.addAll(controller.proxyList)
        controller.sortProxyList(proxies, proxies.any { it.checking }, controller.currentProxy)
    }

    private fun reload() {
        sort()
        refresh()
    }

    private fun refresh() {
        show()
        if (fragmentView != null) listView.adapter?.update(true)
    }

    /** The drawing and the button. */
    private fun show() {
        if (!::radar.isInitialized) return
        val ping = controller.currentProxy?.ping ?: 0
        when {
            AutoProxyFinder.isRunning() -> radar.setState(ProxyRadar.FINDING, AutoProxyFinder.getStatus() ?: "")
            !enabled -> radar.setState(ProxyRadar.OFF, getString(R.string.AsteraProxyOff))
            connected -> radar.setState(ProxyRadar.ON, if (ping > 0) formatString(R.string.AsteraProxyOn, ping) else getString(R.string.AsteraProxyOnPlain))
            else -> radar.setState(ProxyRadar.CONNECTING, getString(R.string.AsteraProxyConnecting))
        }
        button.setTitle(getString(if (AutoProxyFinder.isRunning()) R.string.AsteraProxyStop else R.string.AsteraProxyFind))
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustomShadow(RADAR, radar).setChecked(true))
        items.add(PageRow.Factory.of(USE, RowLook(RowLook.SWITCH).icon(PageIcon.SHIELD), getString(R.string.AsteraProxyUse), null, null).setChecked(enabled || AutoProxyFinder.isRunning()))
        items.add(UItem.asCustomShadow(BUTTON, button).setChecked(true))
        items.add(PageText.Factory.note(getString(R.string.AsteraAutoProxyHint)))

        items.add(PageText.Factory.section(getString(R.string.AsteraProxyMine)))
        val busy = proxies.any { it.checking }
        proxies.forEachIndexed { index, info -> items.add(row(FIRST_PROXY + index, info)) }
        items.add(PageRow.Factory.of(ADD, RowLook(RowLook.LINK).icon(PageIcon.PLUS), getString(R.string.AsteraProxyAdd), getString(R.string.AsteraProxyAddInfo), null))
        if (proxies.isNotEmpty()) {
            items.add(PageRow.Factory.of(CHECK, RowLook(RowLook.LINK).icon(PageIcon.RESET), getString(if (busy) R.string.AsteraProxyChecking else R.string.AsteraProxyCheck), null, null).setEnabled(!busy))
        }
        val dead = if (busy) 0 else proxies.count { isDead(it) }
        if (dead > 0) {
            items.add(PageRow.Factory.of(DELETE_DEAD, RowLook(RowLook.LINK).icon(PageIcon.BIN), getString(R.string.AsteraProxyDeleteDead), null, dead.toString()))
        }
        if (proxies.size > 2) {
            items.add(PageRow.Factory.of(DELETE_ALL, RowLook(RowLook.LINK).icon(PageIcon.BIN), getString(R.string.AsteraProxyDeleteAll), null, null).red())
        }
        if (proxies.isNotEmpty()) {
            items.add(PageText.Factory.note(getString(R.string.AsteraProxyHold)))
        }

        items.add(PageText.Factory.section(getString(R.string.AsteraProxyAuto)))
        if (proxies.size > 1) {
            items.add(PageRow.Factory.of(ROTATION, RowLook(RowLook.SWITCH).icon(PageIcon.SWAP), getString(R.string.AsteraProxyRotation), getString(R.string.AsteraProxyRotationInfo), null).setChecked(SharedConfig.proxyRotationEnabled))
            if (SharedConfig.proxyRotationEnabled) items.add(UItem.asCustom(TIMEOUT, timeout))
        }
        items.add(UItem.asCustom(DISABLE, disable))
        items.add(PageText.Factory.gap(24))
    }

    private fun isCurrent(info: SharedConfig.ProxyInfo) = enabled && controller.currentProxy === info

    private fun isDead(info: SharedConfig.ProxyInfo) =
        !info.checking && !info.available && info.availableCheckTime != 0L && !(isCurrent(info) && connected)

    private fun row(id: Int, info: SharedConfig.ProxyInfo): UItem {
        val look = RowLook(RowLook.RADIO).icon(if (controller.isPinned(info)) PageIcon.PIN else PageIcon.SHIELD)
        look.color = if (controller.isPinned(info)) 0 else PageTint.PROXY.a
        val works = info.available || isCurrent(info) && connected
        look.busy = info.checking
        look.bar = if (works && info.ping > 0) ProxyRadar.partOf(info.ping) else 0f
        look.barColor = ProxyRadar.colorOf(info.ping)
        val value = when {
            info.checking -> "…"
            works -> if (info.ping > 0) formatString(R.string.AsteraProxyMs, info.ping) else getString(R.string.AsteraProxyWorks)
            info.availableCheckTime == 0L -> null
            else -> getString(R.string.AsteraProxyDead)
        }
        return PageRow.Factory.of(id, look, controller.getDisplayName(info), null, value).setChecked(isCurrent(info))
    }

    // what it does

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            USE -> toggle()
            ADD -> presentFragment(ProxySettingsActivity())
            CHECK -> check(proxies)
            DELETE_DEAD -> ask(getString(R.string.AsteraProxyDeleteDead), formatString(R.string.AsteraProxyDeleteDeadAsk, proxies.count { isDead(it) })) {
                delete(proxies.filter { isDead(it) })
            }
            DELETE_ALL -> ask(getString(R.string.AsteraProxyDeleteAll), getString(R.string.AsteraProxyDeleteAllAsk)) {
                stop()
                controller.clearAll() // the names and the pins
                delete(controller.proxyList)
            }
            ROTATION -> {
                SharedConfig.proxyRotationEnabled = !SharedConfig.proxyRotationEnabled
                SharedConfig.saveConfig()
                refresh()
            }
            else -> proxies.getOrNull(item.id - FIRST_PROXY)?.let(::use)
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        val info = proxies.getOrNull(item.id - FIRST_PROXY) ?: return false
        val pinned = controller.isPinned(info)
        ItemOptions.makeOptions(this, view)
            .add(R.drawable.msg_edit, getString(R.string.Edit)) { presentFragment(ProxySettingsActivity(info)) }
            .add(R.drawable.msg_shareout, getString(R.string.ShareLink)) { share(info) }
            .add(if (pinned) R.drawable.msg_unpin else R.drawable.msg_pin, getString(if (pinned) R.string.UnpinFromTop else R.string.PinToTop)) { pin(info) }
            .addIf(pinned && controller.getPinnedIndex(info) > 0, R.drawable.msg_go_up, getString(R.string.AsteraProxyHigher)) { lift(info) }
            .add(R.drawable.msg_delete, getString(R.string.Delete), true) {
                ask(getString(R.string.DeleteProxyTitle), controller.getDisplayName(info)) { delete(listOf(info)) }
            }
            .show()
        return true
    }

    private fun toggle() {
        if (AutoProxyFinder.isRunning()) {
            stopFinding()
            return
        }
        val current = controller.currentProxy
        if (enabled) {
            save(current!!, false)
        } else if (current != null) {
            save(current, true)
        } else if (proxies.isNotEmpty()) {
            save(proxies.firstOrNull { it.available } ?: proxies[0], true)
        } else {
            // nothing to switch on yet: a working public proxy is found instead of asking to type one in
            find()
        }
    }

    private fun use(info: SharedConfig.ProxyInfo) {
        if (AutoProxyFinder.isRunning()) AutoProxyFinder.cancel()
        save(info, true)
    }

    private fun save(info: SharedConfig.ProxyInfo, on: Boolean) {
        val editor = MessagesController.getGlobalMainSettings().edit()
        info.settings.toSharedPreferences(editor)
        editor.putBoolean("proxy_enabled", on)
        editor.apply()
        controller.currentProxy = info
        ConnectionsManager.setProxySettings(on, info.settings)
        connection = ConnectionsManager.getInstance(currentAccount).connectionState
        // the list doesn't jump under the finger: it is sorted anew when the page is opened again
        refresh()
        changed()
    }

    private var own = false

    private fun changed() {
        own = true
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
        own = false
    }

    private fun find() {
        if (AutoProxyFinder.isRunning() || parentActivity == null) return
        AutoProxyFinder.find(currentAccount, getString(R.string.AsteraAutoProxySearching), getString(R.string.AsteraAutoProxyChecking), finder)
        refresh()
    }

    private fun stop() {
        AutoProxyFinder.cancel()
    }

    private fun stopFinding() {
        stop()
        refresh()
        BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, getString(R.string.AsteraAutoProxyOff)).show()
    }

    private fun check(list: List<SharedConfig.ProxyInfo>) {
        val waiting = list.filter { !it.checking }
        if (waiting.isEmpty()) return
        for (info in waiting) {
            info.checking = true
            ConnectionsManager.getInstance(currentAccount).checkProxy(info.settings) { time ->
                AndroidUtilities.runOnUIThread {
                    info.availableCheckTime = SystemClock.elapsedRealtime()
                    info.checking = false
                    info.available = time != -1L
                    info.ping = if (time == -1L) 0 else time
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxyCheckDone, info)
                }
            }
        }
        refresh()
    }

    private fun delete(list: List<SharedConfig.ProxyInfo>) {
        list.forEach(controller::deleteProxy)
        reload()
        changed()
    }

    private fun pin(info: SharedConfig.ProxyInfo) {
        if (controller.applySelectedPinAction(listOf(info)) == ProxyController.PinOperationResult.LIMIT_REACHED) {
            BulletinFactory.of(this).createErrorBulletin(formatString(R.string.ProxyPinLimitReached, controller.maxPinnedProxies)).show()
            return
        }
        reload()
    }

    private fun lift(info: SharedConfig.ProxyInfo) {
        val before = proxies.firstOrNull { controller.getPinnedIndex(it) == controller.getPinnedIndex(info) - 1 } ?: return
        controller.movePinnedProxy(info, before)
        reload()
    }

    private fun share(info: SharedConfig.ProxyInfo) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, controller.buildShareLink(info))
        parentActivity?.startActivity(Intent.createChooser(intent, getString(R.string.ShareLink)))
    }

    private fun ask(title: String, text: String, onYes: () -> Unit) {
        val dialog = AlertDialog.Builder(context ?: return, resourceProvider)
            .setTitle(title)
            .setMessage(text)
            .setPositiveButton(getString(R.string.Delete)) { _, _ -> onYes() }
            .setNegativeButton(getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
        dialog.redPositive()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        when (id) {
            NotificationCenter.proxySettingsChanged -> if (!own) reload()
            NotificationCenter.didUpdateConnectionState -> {
                val state = ConnectionsManager.getInstance(currentAccount).connectionState
                if (connection != state) {
                    connection = state
                    refresh()
                }
            }
            else -> if (proxies.any { it.checking }) refresh() else reload()
        }
    }

    private companion object {
        const val RADAR = 1
        const val USE = 2
        const val BUTTON = 3
        const val ADD = 4
        const val CHECK = 5
        const val DELETE_DEAD = 6
        const val DELETE_ALL = 7
        const val ROTATION = 8
        const val TIMEOUT = 9
        const val DISABLE = 10
        const val FIRST_PROXY = 100
        const val FRESH = 2 * 60 * 1000L
    }
}
