/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.plugins.catalog.ui

import android.content.Context
import android.content.DialogInterface
import android.graphics.Rect
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.asteragram.messenger.plugins.Plugin
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.plugins.catalog.CatalogPlugin
import com.asteragram.messenger.plugins.catalog.GitPluginRepository
import com.asteragram.messenger.plugins.catalog.PluginCatalogController
import com.asteragram.messenger.plugins.catalog.PluginCategory
import com.asteragram.messenger.plugins.catalog.PluginRepositoryLinks
import com.asteragram.messenger.plugins.catalog.db.PluginRepositoryEntity
import com.asteragram.messenger.plugins.utils.PluginsWatchdog
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.PageChips
import com.asteragram.messenger.preferences.home.PageEmpty
import com.asteragram.messenger.preferences.home.PageField
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageStrip
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.utils.AppUtils
import com.asteragram.messenger.utils.text.LocaleUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ChatObject
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.browser.Browser
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.ActionBarPopupWindow
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.DialogsActivity
import kotlin.math.min

/** The catalog of plugins: the repositories are on top, the plugins of the chosen one are under them. */
class PluginCatalogActivity(private var repositoryId: Long = NO_REPOSITORY) : BasePreferencesActivity(),
    NotificationCenter.NotificationCenterDelegate {

    private var repositories: List<PluginRepositoryEntity> = emptyList()
    private var repositoriesLoaded = false
    private val syncRequested = HashSet<Long>()
    private var plugins: List<CatalogPlugin> = emptyList()
    private var sortedPlugins: List<CatalogPlugin> = emptyList()
    private var loaded = false
    private var query = ""
    private val requested = HashSet<Int>()
    private val installing = HashSet<Int>()
    private var selectedCategory: PluginCategory? = null
    private var sortOrder = PluginCatalogController.sortOrder
    private var refreshing = false

    private var otherItem: ActionBarMenuItem? = null
    private var repositoryStrip: PageStrip? = null
    private var shownRepositories: List<Pair<Long, String>>? = null
    private var categoryStrip: PageStrip? = null
    private var shownCategories: List<PluginCategory?>? = null
    private lateinit var fieldBox: FrameLayout
    private lateinit var notFound: PageEmpty
    private lateinit var empty: PageEmpty
    private lateinit var noRepositories: PageEmpty

    private val controller: PluginCatalogController
        get() = PluginCatalogController.getInstance(currentAccount)

    private val repository: PluginRepositoryEntity?
        get() = repositories.firstOrNull { it.repositoryId == repositoryId }

    override fun getTitle(): String = getString(R.string.AsteraCatalogTitle)

    override val pageTint get() = PageTint.CATALOG

    override fun createView(context: Context): View {
        val colors = pageColors
        repositoryStrip = null
        shownRepositories = null
        categoryStrip = null
        shownCategories = null
        val field = PageField(context, getString(R.string.AsteraCatalogFind), colors)
        field.setText(query)
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val text = s?.toString()?.trim()?.lowercase().orEmpty()
                if (text != query) {
                    query = text
                    updateList()
                }
            }
        })
        fieldBox = FrameLayout(context).apply {
            setPadding(dp(12f), 0, dp(12f), 0)
            addView(field, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(50f)))
        }
        notFound = PageEmpty(context, PageIcon.SEARCH, getString(R.string.AsteraPluginsNotFound), null, colors)
        empty = PageEmpty(context, PageIcon.PUZZLE, getString(R.string.PluginCatalogEmpty), null, colors)
        noRepositories = PageEmpty(context, PageIcon.NEWS, getString(R.string.AsteraCatalogNoRepositories), getString(R.string.AsteraCatalogNoRepositoriesInfo), colors)

        val contentView = super.createView(context)
        otherItem = actionBar.menu.addItem(OTHER_ITEM_ID, R.drawable.ic_ab_other).apply {
            contentDescription = getString(R.string.AccDescrMoreOptions)
            setOpensMenuOnClick(true)
        }
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                when (id) {
                    -1 -> finishFragment()
                    OTHER_ITEM_ID -> showMenu()
                }
            }
        })
        listView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    parentActivity?.currentFocus?.let(AndroidUtilities::hideKeyboard)
                }
            }
        })
        return contentView
    }

    override fun onFragmentCreate(): Boolean {
        notificationCenter.addObserver(this, NotificationCenter.pluginCatalogUpdated)
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.pluginsUpdated)
        reloadRepositories()
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        notificationCenter.removeObserver(this, NotificationCenter.pluginCatalogUpdated)
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.pluginsUpdated)
        super.onFragmentDestroy()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        when (id) {
            NotificationCenter.pluginCatalogUpdated -> when (args.getOrNull(0) as? Long) {
                PluginCatalogController.ALL_REPOSITORIES -> reloadRepositories()
                repositoryId -> reloadCatalog()
                else -> Unit
            }

            NotificationCenter.pluginsUpdated -> updateList()
        }
    }

    // the repositories

    private fun reloadRepositories() {
        controller.loadRepositories { result ->
            repositories = result.sortedBy { it.sortOrder }
            repositoriesLoaded = true
            if (repositories.none { it.repositoryId == repositoryId }) {
                select(repositories.firstOrNull { it.repositoryId == lastRepository }?.repositoryId ?: repositories.firstOrNull()?.repositoryId ?: NO_REPOSITORY)
            } else if (!loaded) {
                select(repositoryId)
            } else {
                updateList()
            }
        }
    }

    private fun select(id: Long) {
        if (repositoryId != id || id == NO_REPOSITORY) {
            selectedCategory = null
            plugins = emptyList()
            sortedPlugins = emptyList()
            installing.clear()
            requested.clear()
        }
        repositoryId = id
        loaded = false
        refreshing = false
        if (id != NO_REPOSITORY) {
            lastRepository = id
            reloadCatalog()
            if (syncRequested.add(id)) controller.syncRepository(id, force = false, loadMetadata = true)
        }
        updateList()
    }

    /** A repository that has just been added: it is shown as soon as the list has it. */
    private fun open(id: Long) {
        if (repositoryId == id) return
        plugins = emptyList()
        sortedPlugins = emptyList()
        selectedCategory = null
        repositoryId = id
        loaded = false
        reloadRepositories()
    }

    private fun titleOf(repository: PluginRepositoryEntity): String =
        messagesController.getChat(repository.repositoryId)?.title ?: repository.title ?: repository.username ?: repository.url?.substringAfterLast('/') ?: ""

    private fun repositoryStrip(): PageStrip {
        val wanted = repositories.map { it.repositoryId to titleOf(it) }
        repositoryStrip?.takeIf { shownRepositories == wanted }?.let { strip ->
            strip.chips().setSelected(wanted.indexOfFirst { it.first == repositoryId }, true)
            return strip
        }
        shownRepositories = wanted
        val chips = PageChips(context, pageColors) { index, chip ->
            val chosen = wanted.getOrNull(index)
            if (chosen == null) {
                showAddOptions(chip)
            } else if (chosen.first != repositoryId) {
                select(chosen.first)
                repositoryStrip?.show(index, true)
            }
        }
        repositories.forEach { chips.add(titleOf(it), if (it.isGit) PageIcon.CODE else PageIcon.NEWS) }
        chips.add(getString(R.string.AsteraCatalogAdd), PageIcon.PLUS)
        repositories.forEachIndexed { index, repository ->
            chips.chip(index).setOnLongClickListener {
                showRepositoryOptions(repository, it)
                true
            }
        }
        val chosen = wanted.indexOfFirst { it.first == repositoryId }
        chips.setSelected(chosen, false)
        return PageStrip(context, chips).also {
            it.show(chosen, false)
            repositoryStrip = it
        }
    }

    private fun showRepositoryOptions(repository: PluginRepositoryEntity, view: View) {
        ItemOptions.makeOptions(this, view).apply {
            val url = repository.url
            if (url == null) {
                add(R.drawable.msg_channel, getString(R.string.OpenChannel2)) {
                    presentFragment(ChatActivity.of(-repository.repositoryId))
                }
            } else {
                GitPluginRepository.getWebUrl(url, repository.homepage)?.let { webUrl ->
                    add(R.drawable.msg_openin, getString(R.string.PluginCatalogOpenRepository)) { Browser.openUrl(parentActivity, webUrl) }
                }
            }
            val username = messagesController.getChat(repository.repositoryId)?.let(ChatObject::getPublicUsername) ?: repository.username
            val link = PluginRepositoryLinks.build(repository, username)
            if (link != null) {
                add(R.drawable.msg_share, getString(R.string.ShareLink)) { shareRepositoryLink(link) }
                add(R.drawable.msg_copy, getString(R.string.CopyLink)) {
                    if (AndroidUtilities.addToClipboard(link)) {
                        BulletinFactory.of(this@PluginCatalogActivity).createCopyBulletin(getString(R.string.LinkCopied)).show()
                    }
                }
            }
            add(R.drawable.msg_delete, getString(R.string.PluginCatalogRemoveRepository), true) { removeRepository(repository) }
            setGravity(if (LocaleController.isRTL) Gravity.RIGHT else Gravity.LEFT)
            setDismissOnMoveOutside(true)
            show()
        }
    }

    private fun shareRepositoryLink(link: String) {
        showShareLinkAlert(
            link,
            R.string.PluginRepositoryLinkToSavedMessages,
            R.string.PluginRepositoryLinkToUser,
            R.string.PluginRepositoryLinkToChats,
        )
    }

    private fun showAddOptions(view: View) {
        ItemOptions.makeOptions(this, view).apply {
            add(R.drawable.msg_channel, getString(R.string.ChooseChannel)) { openChannelPicker() }
            add(R.drawable.msg_link2, getString(R.string.PluginCatalogEnterLink)) {
                showLinkDialog(getString(R.string.PluginCatalogLinkHint)) { input ->
                    parseUsername(input)?.also(::resolveAndAdd)
                }
            }
            add(R.drawable.msg_language, getString(R.string.PluginCatalogGitRepository)) {
                showLinkDialog(getString(R.string.PluginCatalogGitLinkHint)) { input ->
                    GitPluginRepository.normalizeUrl(input)?.also(::addGitRepository)
                }
            }
            setGravity(if (LocaleController.isRTL) Gravity.LEFT else Gravity.RIGHT)
            show()
        }
    }

    private fun openChannelPicker() {
        val args = Bundle().apply {
            putBoolean("onlySelect", true)
            putBoolean("checkCanWrite", false)
            putBoolean("searchGlobalChannels", true)
            putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_CHANNELS_ONLY)
        }
        val fragment = DialogsActivity(args)
        fragment.setDelegate { dialogsFragment, dids, _, _, _, _, _, _ ->
            val chat = dids.firstOrNull()?.let { messagesController.getChat(-it.dialogId) }
            dialogsFragment.finishFragment()
            if (chat != null) {
                addRepository(chat)
            }
            true
        }
        presentFragment(fragment)
    }

    private fun showLinkDialog(hint: String, onSubmit: (String?) -> String?) {
        val context = parentActivity ?: return
        val editText = EditTextBoldCursor(context).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText(hint)
            isFocusable = true
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            background = null
            setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourceProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourceProvider),
            )
            setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider))
            setPadding(0, AndroidUtilities.dp(8f), 0, AndroidUtilities.dp(8f))
        }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24f, 0f, 24f, 12f))
        }
        val dialog = AlertDialog.Builder(context, resourceProvider).apply {
            setTitle(getString(R.string.PluginCatalogAddRepository))
            setView(container)
            setWidth(AndroidUtilities.dp(292f))
            setPositiveButton(getString(R.string.Add)) { dialogInterface, _ ->
                if (onSubmit(editText.text?.toString()) == null) {
                    AndroidUtilities.shakeView(editText)
                    return@setPositiveButton
                }
                dialogInterface.dismiss()
            }
            setNegativeButton(getString(R.string.Cancel)) { dialogInterface, _ -> dialogInterface.dismiss() }
        }.create().apply {
            setOnDismissListener { AndroidUtilities.hideKeyboard(editText) }
            setOnShowListener {
                editText.requestFocus()
                AndroidUtilities.showKeyboard(editText)
            }
            setDismissDialogByButtons(false)
        }
        showDialog(dialog)
    }

    private fun resolveAndAdd(username: String) {
        val context = parentActivity ?: return
        val progressDialog = AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER)
        progressDialog.showDelayed(300)
        messagesController.userNameResolver.resolve(username) { peerId ->
            progressDialog.dismiss()
            if (fragmentView == null) {
                return@resolve
            }
            val chat = if (peerId != null && peerId < 0) messagesController.getChat(-peerId) else null
            if (chat == null || !ChatObject.isChannel(chat)) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.PluginCatalogChannelNotFound)).show()
            } else {
                addRepository(chat)
            }
        }
    }

    private fun removeRepository(repository: PluginRepositoryEntity) {
        val chat = messagesController.getChat(repository.repositoryId)
        controller.removeRepository(repository.repositoryId)
        val title = chat?.title ?: repository.title ?: repository.username ?: ""
        val text = LocaleController.formatString(R.string.PluginCatalogRepositoryRemoved, title)
        val bulletinFactory = BulletinFactory.of(this)
        val url = repository.url
        val bulletin = if (url != null) {
            bulletinFactory.createSimpleBulletin(R.raw.ic_delete, text, getString(R.string.Undo)) {
                PluginRepositoryLinks.addGit(this, url) { added -> syncRequested.add(added.repositoryId) }
            }
        } else if (chat != null) {
            bulletinFactory.createSimpleBulletin(R.raw.ic_delete, text, getString(R.string.Undo)) {
                controller.addRepository(chat) { added ->
                    if (added) {
                        syncRequested.add(chat.id)
                        controller.syncRepository(chat.id, force = true, loadMetadata = false)
                    }
                }
            }
        } else {
            bulletinFactory.createSimpleBulletin(R.raw.ic_delete, text)
        }
        bulletin.show()
    }

    private fun addGitRepository(url: String) {
        PluginRepositoryLinks.addGit(this, url) { repository ->
            open(repository.repositoryId)
            BulletinFactory.of(this).createSimpleBulletin(
                R.raw.contact_check,
                LocaleController.formatString(R.string.PluginCatalogRepositoryAdded, repository.title ?: url),
            ).show()
        }
    }

    private fun addRepository(chat: TLRPC.Chat) {
        controller.addRepository(chat) { added ->
            if (fragmentView == null) {
                return@addRepository
            }
            if (added) {
                open(chat.id)
                BulletinFactory.of(this).createSimpleBulletin(
                    R.raw.contact_check,
                    LocaleController.formatString(R.string.PluginCatalogRepositoryAdded, chat.title),
                ).show()
            } else {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.PluginCatalogRepositoryExists)).show()
            }
        }
    }

    private fun parseUsername(input: String?): String? {
        var value = input?.trim() ?: return null
        value = value.removePrefix("https://").removePrefix("http://")
        for (host in listOf("t.me/", "telegram.me/", "telegram.dog/")) {
            if (value.startsWith(host, ignoreCase = true)) {
                value = value.substring(host.length)
                break
            }
        }
        value = value.removePrefix("@").substringBefore('/').substringBefore('?')
        return value.takeIf { USERNAME_PATTERN.matches(it) }
    }

    // the menu

    private fun showMenu() {
        val anchor = otherItem ?: return
        val current = repository
        val o = ItemOptions.makeOptions(this, anchor, true)

        val sort = o.makeSwipeback()
        sort.add(R.drawable.ic_ab_back, getString(R.string.Back), o::closeSwipeback)
        sort.addGap()
        val currentOrder = effectiveSortOrder
        SORT_TITLES.forEachIndexed { order, titleRes ->
            if (order == SORT_POPULAR && PluginRepositoryEntity.isGitId(repositoryId)) return@forEachIndexed
            sort.addChecked(currentOrder == order, getString(titleRes)) {
                o.dismiss()
                setSortOrder(order)
            }
        }
        o.add(R.drawable.msg_filter, getString(R.string.SortBy), getString(SORT_TITLES.getOrElse(currentOrder) { SORT_TITLES[SORT_UPDATED] })) { o.openSwipeback(sort) }
        o.last?.setRightIcon(R.drawable.msg_arrowright)
        o.addGap()
        if (current != null) {
            o.add(R.drawable.msg_retry, getString(R.string.Refresh)) { refresh() }
            val url = current.url
            if (url == null) {
                o.add(R.drawable.msg_channel, getString(R.string.OpenChannel2)) { presentFragment(ChatActivity.of(-current.repositoryId)) }
            } else {
                GitPluginRepository.getWebUrl(url, current.homepage)?.let { webUrl ->
                    o.add(R.drawable.msg_openin, getString(R.string.PluginCatalogOpenRepository)) { Browser.openUrl(parentActivity, webUrl) }
                }
            }
        }

        o.setGravity(Gravity.RIGHT)
        o.setSwipebackGravity(false, false)
        (o.layout as? ActionBarPopupWindow.ActionBarPopupWindowLayout)?.swipeBack?.setStickToRight(true)
        o.setOnTopOfScrim()
        val padding = Rect()
        ContextCompat.getDrawable(context, R.drawable.popup_fixed_alert4)?.getPadding(padding)
        o.translate(0f, -padding.top.toFloat())
        actionBar.showMenuOverlay(anchor, o)
    }

    private val effectiveSortOrder: Int
        get() = if (sortOrder == SORT_POPULAR && PluginRepositoryEntity.isGitId(repositoryId)) SORT_UPDATED else sortOrder

    private fun setSortOrder(order: Int) {
        if (effectiveSortOrder == order) return
        sortOrder = order
        PluginCatalogController.sortOrder = order
        sortedPlugins = sortPlugins(plugins)
        updateList()
    }

    private fun sortPlugins(source: List<CatalogPlugin>): List<CatalogPlugin> = when (effectiveSortOrder) {
        SORT_POPULAR -> source.sortedByDescending { it.views }
        SORT_NEWEST -> source.sortedByDescending { it.publishedAt }
        SORT_NAME -> source.sortedBy { (it.metadata?.name ?: it.fileName).lowercase() }
        else -> source
    }

    // the plugins

    private fun reloadCatalog() {
        val id = repositoryId
        controller.loadCatalog(id) { result ->
            if (id != repositoryId) return@loadCatalog
            plugins = result
            sortedPlugins = sortPlugins(result)
            loaded = true
            updateList()
        }
    }

    private fun refresh() {
        if (refreshing || repositoryId == NO_REPOSITORY) return
        refreshing = true
        val id = repositoryId
        controller.syncRepository(id, force = true, loadMetadata = true) { changed ->
            if (id == repositoryId) refreshing = false
            if (fragmentView == null) return@syncRepository
            when {
                changed == null -> BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.PluginCatalogRefreshFailed))
                changed == 0 -> BulletinFactory.of(this).createSimpleBulletin(R.raw.done, getString(R.string.PluginCatalogUpToDate))
                else -> BulletinFactory.of(this).createSimpleBulletin(R.raw.done, LocaleController.formatPluralString("PluginCatalogNewVersions", changed))
            }.show()
        }
    }

    private fun updateList() {
        if (fragmentView != null) listView.adapter?.update(true)
    }

    private fun categoryStrip(): PageStrip? {
        val present = PluginCategory.entries.filter { category -> plugins.any { category in it.categories } }
        if (selectedCategory !in present) selectedCategory = null
        if (present.isEmpty()) return null
        val wanted = listOf<PluginCategory?>(null) + present
        categoryStrip?.takeIf { shownCategories == wanted }?.let { strip ->
            strip.chips().setSelected(wanted.indexOf(selectedCategory), true)
            return strip
        }
        shownCategories = wanted
        val chips = PageChips(context, pageColors) { index, _ ->
            selectedCategory = wanted[index]
            categoryStrip?.show(index, true)
            updateList()
        }
        wanted.forEach { chips.add(if (it == null) getString(R.string.AsteraCatalogAll) else getString(it.titleRes), CatalogPluginCell.iconOf(it)) }
        chips.setSelected(wanted.indexOf(selectedCategory), false)
        return PageStrip(context, chips).also { categoryStrip = it }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        if (!repositoriesLoaded) {
            addSkeletons(items, MAX_SKELETONS)
            return
        }
        items.add(UItem.asCustomShadow(REPOSITORIES_ID, repositoryStrip()))
        items.add(PageText.Factory.gap())
        if (repositories.isEmpty()) {
            items.add(UItem.asCustom(noRepositories))
            addInfo(items)
            return
        }
        items.add(UItem.asCustomShadow(FIELD_ID, fieldBox))
        items.add(PageText.Factory.gap())
        categoryStrip()?.let {
            items.add(UItem.asCustomShadow(CATEGORIES_ID, it))
            items.add(PageText.Factory.gap())
        }

        val detailsAvailable = controller.isMetadataAvailable()
        val category = selectedCategory
        val filtered = filterByQuery(sortedPlugins).filter { category == null || category in it.categories }
        val visible = if (detailsAvailable) filtered.filter { !it.isPending } else filtered
        val skeletons = if (detailsAvailable && query.isEmpty() && category == null) min(filtered.count { it.isPending }, MAX_SKELETONS) else 0
        if (visible.isEmpty() && skeletons == 0) {
            if (query.isEmpty() && (!loaded || controller.isSyncing(repositoryId))) {
                addSkeletons(items, MAX_SKELETONS)
            } else {
                items.add(UItem.asCustom(if (query.isEmpty()) empty else notFound))
            }
            addInfo(items)
            return
        }

        val states = visible.associateWith(::getState)
        // what has to be updated comes first
        val ordered = visible.filter { states[it] == CatalogPluginCell.STATE_UPDATE } + visible.filter { states[it] != CatalogPluginCell.STATE_UPDATE }
        ordered.forEachIndexed { index, plugin ->
            if (index > 0) items.add(PageText.Factory.gap())
            items.add(createItem(plugin, states[plugin] ?: CatalogPluginCell.STATE_GET, detailsAvailable))
        }
        if (skeletons > 0) {
            if (ordered.isNotEmpty()) items.add(PageText.Factory.gap())
            addSkeletons(items, skeletons)
        }
        if (!detailsAvailable && ordered.any { it.isPending }) {
            items.add(PageText.Factory.note(getString(R.string.PluginCatalogEngineUnavailable)))
        }
        addInfo(items)
    }

    private fun addInfo(items: ArrayList<UItem>) {
        items.add(PageText.Factory.note(getString(R.string.AsteraCatalogInfo)))
        items.add(PageText.Factory.gap(24))
    }

    private fun addSkeletons(items: ArrayList<UItem>, count: Int) {
        for (i in 0 until count) items.add(CatalogPluginSkeletonCell.Factory.of(SKELETON_ID_START + i, i))
    }

    private fun createItem(plugin: CatalogPlugin, state: Int, detailsAvailable: Boolean): UItem {
        val version = plugin.metadata?.takeIf { it.error == null }?.version
        val installed = installedOf(plugin)
        val versionLabel = if (state == CatalogPluginCell.STATE_UPDATE && installed?.getVersion() != null && version != null) {
            LocaleUtils.replaceArrows(context, "${installed.getVersion()} -> $version", R.drawable.msg_mini_arrow_mediathin)
        } else {
            version
        }
        val isNew = state == CatalogPluginCell.STATE_GET && plugin.publishedAt >= connectionsManager.currentTime - NEW_PERIOD
        return CatalogPluginCell.Factory.of(plugin, state, versionLabel, isNew, installing.contains(plugin.entryId), detailsAvailable) { install(plugin) }
    }

    private fun installedOf(plugin: CatalogPlugin): Plugin? = plugin.pluginId?.let { PluginsController.getInstance().plugins[it] }

    private fun confirmDelete(plugin: Plugin) {
        if (plugin.isNotResponding()) {
            PluginsWatchdog.showNotRespondingAlert(plugin)
            return
        }
        val dialog = AlertDialog.Builder(parentActivity, resourceProvider)
            .setTitle(getString(R.string.PluginDelete))
            .setMessage(AndroidUtilities.replaceTags(LocaleController.formatString(R.string.PluginDeleteInfo, plugin.getName())))
            .setPositiveButton(getString(R.string.Delete)) { _, _ ->
                PluginsController.getInstance().deletePlugin(plugin.getId()) { error ->
                    AndroidUtilities.runOnUIThread {
                        if (fragmentView == null || error == null) {
                            return@runOnUIThread
                        }
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.error, error).show()
                    }
                }
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
        (dialog.getButton(DialogInterface.BUTTON_POSITIVE) as? TextView)?.setTextColor(Theme.getColor(Theme.key_text_RedBold))
    }

    private fun filterByQuery(source: List<CatalogPlugin>): List<CatalogPlugin> {
        if (query.isEmpty()) return source
        return source.filter { plugin ->
            val metadata = plugin.metadata
            listOfNotNull(metadata?.name, metadata?.author, metadata?.description, plugin.fileName).any { it.lowercase().contains(query) }
        }
    }

    private fun getState(plugin: CatalogPlugin): Int {
        val pluginId = plugin.pluginId ?: return CatalogPluginCell.STATE_GET
        val installed = PluginsController.getInstance().plugins[pluginId] ?: return CatalogPluginCell.STATE_GET
        val catalogVersion = plugin.metadata?.version?.let { VERSION_NUMBER.find(it)?.value } ?: return CatalogPluginCell.STATE_INSTALLED
        val installedVersion = installed.getVersion()?.let { VERSION_NUMBER.find(it)?.value } ?: return CatalogPluginCell.STATE_INSTALLED
        val newer = try {
            AppUtils.compareVersionValues(catalogVersion, installedVersion) > 0
        } catch (_: NumberFormatException) {
            false
        }
        return if (newer) CatalogPluginCell.STATE_UPDATE else CatalogPluginCell.STATE_INSTALLED
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        install(item.`object` as? CatalogPlugin ?: return)
    }

    private fun install(plugin: CatalogPlugin) {
        if (!requested.add(plugin.entryId)) {
            return
        }
        val showProgress = Runnable {
            installing.add(plugin.entryId)
            updateList()
        }
        AndroidUtilities.runOnUIThread(showProgress, PROGRESS_DELAY)
        controller.downloadPlugin(plugin) { file, messageObject ->
            AndroidUtilities.cancelRunOnUIThread(showProgress)
            requested.remove(plugin.entryId)
            if (fragmentView == null) {
                return@downloadPlugin
            }
            if (installing.remove(plugin.entryId)) {
                updateList()
            }
            if (file == null) {
                BulletinFactory.of(this).createSimpleBulletin(
                    R.raw.error,
                    LocaleController.formatString(R.string.PluginCatalogDownloadFailed, plugin.fileName),
                ).show()
                return@downloadPlugin
            }
            if (messageObject != null) {
                PluginsController.getInstance().showInstallDialog(this, messageObject, file.absolutePath)
            } else {
                PluginsController.getInstance().showInstallDialog(this, file.absolutePath)
            }
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        val plugin = item.`object` as? CatalogPlugin ?: return false
        val installed = installedOf(plugin)
        val isGit = PluginRepositoryEntity.isGitId(repositoryId)
        if (isGit && installed == null) return false
        ItemOptions.makeOptions(this, view).apply {
            if (!isGit) {
                add(R.drawable.msg_message, getString(R.string.ViewInChat)) {
                    presentFragment(ChatActivity.of(-plugin.repositoryId, plugin.entryId))
                }
            }
            if (installed != null) {
                add(R.drawable.msg_delete, getString(R.string.PluginDelete), true) { confirmDelete(installed) }
            }
            setScrimViewBackground(listView.getClipBackground(view))
            setGravity(if (LocaleController.isRTL) Gravity.LEFT else Gravity.RIGHT)
            setDismissOnMoveOutside(true)
            show()
        }
        return true
    }

    companion object {
        const val NO_REPOSITORY = 0L

        /** the one that was open the last time */
        private var lastRepository = NO_REPOSITORY

        private const val OTHER_ITEM_ID = 3
        private const val REPOSITORIES_ID = 10
        private const val FIELD_ID = 11
        private const val CATEGORIES_ID = 12
        private const val SKELETON_ID_START = 100
        private const val MAX_SKELETONS = 4
        private const val PROGRESS_DELAY = 300L
        private const val SORT_UPDATED = 0
        private const val SORT_POPULAR = 1
        private const val SORT_NEWEST = 2
        private const val SORT_NAME = 3
        private val SORT_TITLES = intArrayOf(
            R.string.PluginCatalogSortUpdated,
            R.string.PluginCatalogSortPopular,
            R.string.PluginCatalogSortNewest,
            R.string.PluginCatalogSortName,
        )
        private val VERSION_NUMBER = Regex("\\d+(?:\\.\\d+)*")
        private val USERNAME_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9_]{3,31}$")
        private const val NEW_PERIOD = 24 * 60 * 60
    }
}
