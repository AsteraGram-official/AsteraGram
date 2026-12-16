package com.asteragram.messenger.guilds

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.asteragram.messenger.guilds.ui.GuildPixelView
import com.asteragram.messenger.preferences.BasePreferencesActivity
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.ProfileActivity
import java.util.Locale

class GuildsActivity @JvmOverloads constructor(account: Int = UserConfig.selectedAccount,
                                               private val guildId: String? = null,
                                               private val invite: String? = null) : BasePreferencesActivity() {
    init { setCurrentAccount(account) }

    private val actions = mutableMapOf<Int, () -> Unit>()
    private var catalog = emptyList<GuildApi.Guild>()
    private var mine: GuildApi.Guild? = null
    private var selected: GuildApi.Guild? = null
    private var role = ""
    private var active = false
    private var waitingForBot = false
    private var showInProfile = false
    private var canJoin = false
    private var loading = true
    private var unavailable = false
    private var busy = false
    private var destroyed = false
    private var awaitingRequest = false
    private var query = ""
    private var refreshGen = 0
    private var preview: LinearLayout? = null

    override fun getTitle() = str(R.string.AsteraGuilds)

    override fun createView(context: Context): View {
        preview = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        return super.createView(context)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onFragmentDestroy() {
        destroyed = true
        super.onFragmentDestroy()
    }

    private fun refresh() {
        val generation = ++refreshGen
        refresh(generation)
    }

    private fun refresh(generation: Int) {
        GuildApi.call(currentAccount, "/me") me@{ result ->
            if (destroyed || refreshGen != generation) return@me
            active = result.ok
            mine = if (active) GuildApi.Guild.read(result.data.optJSONObject("guild")) else null
            showInProfile = active && result.data.optBoolean("showOnProfile")
            if (active) waitingForBot = false
            val path = if (guildId == null) {
                if (query.isEmpty()) "" else "?q=" + Uri.encode(query)
            } else {
                if (!GuildApi.validGuildId(guildId)) return@me
                "/" + guildId + (if (invite != null && GuildApi.validInviteCode(invite)) "?invite=" + Uri.encode(invite) else "")
            }
            GuildApi.call(currentAccount, path) details@{ response ->
                if (destroyed || generation != refreshGen) return@details
                loading = false
                unavailable = !response.ok
                if (guildId == null) {
                    catalog = if (response.ok) objects(response.data.optJSONArray("guilds")).mapNotNull { GuildApi.Guild.read(it) } else emptyList()
                } else {
                    selected = if (response.ok) GuildApi.Guild.read(response.data.optJSONObject("guild")) else null
                    role = value(response.data, "role")
                    canJoin = response.data.optBoolean("canJoin")
                }
                update()
            }
        }
    }

    private fun update() {
        if (!destroyed && preview != null) listView.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        actions.clear()
        var next = 1
        fun row(title: CharSequence, subtitle: CharSequence? = null, red: Boolean = false, act: () -> Unit) {
            val id = next++
            actions[id] = act
            items.add(uButton(id, title, subtext = subtitle, searchable = false, red = red))
        }
        fun space() { items.add(UItem.asShadow()) }
        fun header(title: Int) { items.add(UItem.asHeader(str(title))) }
        fun hint(text: CharSequence) { items.add(UItem.asShadow(text)) }

        if (loading) {
            hint(str(R.string.AsteraGuildLoading))
            return
        }
        if (guildId == null) {
            header(R.string.AsteraGuildMine)
            mine?.let { g ->
                guildRow(items, g, false) { openGuild(g.id) }
                row(str(R.string.AsteraGuildProfileVisibility), str(if (showInProfile) R.string.AsteraGuildShown else R.string.AsteraGuildHidden)) {
                    mutate("/me/profile", "PATCH", JSONObject().put("showOnProfile", !showInProfile)) { refresh() }
                }
            } ?: row(str(R.string.AsteraGuildCreate)) { authorize { editor(null) } }
            row(str(R.string.AsteraGuildEnterInvite)) { invitePrompt() }
            if (!active) {
                row(str(if (waitingForBot) R.string.AsteraGuildCheckAuth else R.string.AsteraGuildVerify),
                    str(R.string.AsteraGuildVerifyHint)) { if (waitingForBot) refresh() else signIn() }
                if (waitingForBot) row(str(R.string.AsteraGuildRetryAuth)) { restartVerification() }
            }
            space()
            header(R.string.AsteraGuildCatalog)
            row(str(R.string.AsteraGuildSearch), query.ifBlank { null }) {
                input(R.string.AsteraGuildSearch, query, 60) { query = it; refresh() }
            }
            if (unavailable) {
                row(str(R.string.AsteraGuildRetry), str(R.string.AsteraGuildUnable)) { refresh() }
            } else if (catalog.isEmpty()) {
                hint(str(R.string.AsteraGuildEmpty))
            } else {
                for (g in catalog) guildRow(items, g, true) { openGuild(g.id) }
                space()
            }
            return
        }

        val g = selected
        if (g == null) {
            row(str(R.string.AsteraGuildRetry), str(R.string.AsteraGuildUnavailableDetail)) { refresh() }
            return
        }
        preview?.let { card ->
            val label = "[" + g.tag + "] " + g.name
            if (card.tag != label + g.emblem) {
                card.tag = label + g.emblem
                card.removeAllViews()
                card.setPadding(dp(16), dp(10), dp(16), dp(12))
                card.addView(GuildPixelView(card.context).apply {
                    setGuildTitle(g.emblem, g.name)
                    setColors(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), getThemedColor(Theme.key_windowBackgroundGray))
                    contentDescription = g.name
                }, LinearLayout.LayoutParams(-1, dp(48)))
                card.addView(GuildPixelView(card.context).apply {
                    setTagOnly(g.tag)
                    setColors(getThemedColor(Theme.key_windowBackgroundWhiteBlueText), getThemedColor(Theme.key_windowBackgroundGray))
                    contentDescription = g.tag
                }, LinearLayout.LayoutParams(-2, dp(36)))
            }
            items.add(UItem.asCustom(card, -2))
        }
        hint(access(g.access) + " · " + str(R.string.AsteraGuildMembers) + ": " + g.memberCount)
        header(R.string.AsteraGuildOverview)
        if (g.description.isNotBlank()) hint(g.description)
        if (g.rules.isNotBlank()) row(str(R.string.AsteraGuildRules)) { message(R.string.AsteraGuildRules, g.rules) }
        if (g.announcement.isNotBlank()) row(str(R.string.AsteraGuildAnnouncement)) { message(R.string.AsteraGuildAnnouncement, g.announcement) }
        if (g.groupUsername.matches(Regex("[A-Za-z0-9_]{5,32}"))) row(str(R.string.AsteraGuildOpenChat)) {
            context?.let { Browser.openUrl(it, "https://t.me/" + g.groupUsername) }
        }
        if (role.isNotEmpty() || g.access == "open") row(str(R.string.AsteraGuildMembers)) { listMembers(g) }
        space()
        if (role.isEmpty()) {
            val title = if (awaitingRequest) R.string.AsteraGuildRequested else if (g.access == "request" && invite == null) R.string.AsteraGuildApply else R.string.AsteraGuildJoin
            if (canJoin || invite != null) row(str(title)) {
                if (!awaitingRequest) authorize {
                    val body = JSONObject()
                    invite?.let { body.put("inviteCode", it) }
                    mutate("/" + g.id + "/join", "POST", body) { data ->
                        awaitingRequest = data.optString("status") == "requested"
                        if (awaitingRequest) message(R.string.AsteraGuildApply, str(R.string.AsteraGuildRequested))
                        refresh()
                    }
                }
            }
            if (!active) row(str(if (waitingForBot) R.string.AsteraGuildCheckAuth else R.string.AsteraGuildVerify),
                str(R.string.AsteraGuildVerifyHint)) { if (waitingForBot) refresh() else signIn() }
        } else {
            row(str(R.string.AsteraGuildYourRole), roleName(role)) {}
            row(str(R.string.AsteraGuildProfileVisibility), str(if (showInProfile) R.string.AsteraGuildShown else R.string.AsteraGuildHidden)) {
                mutate("/me/profile", "PATCH", JSONObject().put("showOnProfile", !showInProfile)) { refresh() }
            }
            if (role != "owner") row(str(R.string.AsteraGuildLeave), red = true) {
                confirm(R.string.AsteraGuildLeave, R.string.AsteraGuildLeaveConfirm) {
                    mutate("/" + g.id + "/leave", "POST", JSONObject()) { refresh() }
                }
            }
        }
        if (role == "owner" || role == "moderator") {
            space()
            header(R.string.AsteraGuildManage)
            row(str(R.string.AsteraGuildRequests)) { listRequests(g) }
            row(str(R.string.AsteraGuildReports)) { listReports(g) }
            row(str(R.string.AsteraGuildInvites)) { listInvites(g) }
            if (role == "owner") {
                row(str(R.string.AsteraGuildEdit)) { editor(g) }
                row(str(R.string.AsteraGuildDelete), red = true) {
                    confirm(R.string.AsteraGuildDelete, R.string.AsteraGuildDeleteConfirm) {
                        mutate("/" + g.id, "DELETE", null) { finishFragment() }
                    }
                }
            }
        }
        if (role != "owner") row(str(R.string.AsteraGuildReport)) { authorize {
            input(R.string.AsteraGuildReportReason, "", 400) { reason ->
                if (reason.isNotBlank()) mutate("/" + g.id + "/report", "POST", JSONObject().put("reason", reason)) {
                    message(R.string.AsteraGuildReport, str(R.string.AsteraGuildReportSent))
                }
            }
        } }
        space()
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (!busy) actions[item.id]?.invoke()
    }

    private fun guildRow(items: ArrayList<UItem>, guild: GuildApi.Guild, catalog: Boolean, click: () -> Unit) {
        val ctx = context ?: return
        val subtitle = "[" + guild.tag + "]" + (if (catalog) " · " + access(guild.access) + " · " + guild.memberCount else "")
        val label = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(5), dp(15), dp(5))
            isFocusable = true
            isClickable = true
            contentDescription = guild.name + " " + subtitle
            foreground = Theme.getSelectorDrawable(getThemedColor(Theme.key_listSelector), false)
            setOnClickListener { if (!busy) click() }
            addView(GuildPixelView(ctx).apply {
                setGuildTitle(guild.emblem, guild.name)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setColors(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), getThemedColor(Theme.key_windowBackgroundGray))
            }, LinearLayout.LayoutParams(-1, dp(34)))
            addView(TextView(ctx).apply {
                text = subtitle
                textSize = 13f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        items.add(UItem.asCustom(label, -2))
    }

    private fun openGuild(id: String, code: String? = null) {
        if (GuildApi.validGuildId(id)) presentFragment(GuildsActivity(currentAccount, id, code))
    }

    private fun authorize(action: () -> Unit) {
        if (active) action() else if (waitingForBot) {
            message(R.string.AsteraGuildVerify, str(R.string.AsteraGuildVerifyPending))
            refresh()
        } else {
            signIn()
        }
    }

    private fun signIn() {
        val id = UserConfig.getInstance(currentAccount).clientUserId
        if (id <= 0) return
        val context = context ?: return
        request("/auth/start", "POST", JSONObject().put("telegramId", id.toString()), authenticated = false) { reply ->
            val href = reply.data.optString("botUrl")
            val uri = Uri.parse(href)
            val isBotLink = uri.scheme == "https" && uri.host == "t.me" && uri.userInfo == null &&
                uri.path.orEmpty().matches(Regex("/[A-Za-z0-9_]{5,32}")) &&
                uri.getQueryParameter("start").orEmpty().matches(Regex("[A-Za-z0-9_-]{1,64}"))
            val code = reply.data.optString("code").uppercase(Locale.ROOT)
            if (!isBotLink || !code.matches(Regex("[A-F0-9]{6}"))) return@request showError()
            val dialog = AlertDialog.Builder(context, resourceProvider)
                .setTitle(str(R.string.AsteraGuildVerify))
                .setMessage(str(R.string.AsteraGuildCompareCode) + "\n\n" + code)
                .setPositiveButton(str(R.string.AsteraGuildOpenBot)) { _, _ ->
                    waitingForBot = true
                    update()
                    Browser.openUrl(context, href)
                }
                .setNegativeButton(str(R.string.Cancel)) { _, _ -> GuildApi.clearSession(currentAccount) }
                .create()
            dialog.setOnCancelListener { GuildApi.clearSession(currentAccount) }
            showDialog(dialog)
        }
    }

    private fun restartVerification() {
        GuildApi.clearSession(currentAccount)
        waitingForBot = false
        update()
        signIn()
    }

    private fun mutate(path: String, method: String, body: JSONObject?, done: (JSONObject) -> Unit) {
        request(path, method, body) { done(it.data) }
    }

    private fun request(path: String, method: String = "GET", body: JSONObject? = null,
                        authenticated: Boolean = true, done: (GuildApi.Reply) -> Unit) {
        if (busy || destroyed) return
        busy = true
        GuildApi.call(currentAccount, path, method, body, authenticated) { response ->
            if (destroyed) return@call
            busy = false
            if (response.ok) done(response) else {
                if (response.status == 401) {
                    active = false
                    showError(R.string.AsteraGuildVerifyHint)
                    update()
                } else {
                    val msg = when (response.error) {
                        "tag_taken", "tag_conflict" -> R.string.AsteraGuildTagTaken
                        "already_member", "already_in_guild" -> R.string.AsteraGuildAlreadyMember
                        else -> R.string.AsteraGuildUnable
                    }
                    showError(msg)
                }
            }
        }
    }

    private fun invitePrompt() {
        input(R.string.AsteraGuildInviteCode, "", 220) {
            val raw = it.trim().lineSequence().last().trim()
            val uri = Uri.parse(raw)
            val parts = if (uri.scheme == "https" && uri.host == GuildApi.HOST &&
                (uri.port == -1 || uri.port == 443) && uri.userInfo == null &&
                uri.query == null && uri.fragment == null && uri.pathSegments.firstOrNull() == "invite"
            ) uri.pathSegments.drop(1) else raw.split(":", limit = 2)
            if (parts.size != 2 || !GuildApi.validGuildId(parts[0]) || !GuildApi.validInviteCode(parts[1])) {
                showError(R.string.AsteraGuildInvalidInvite)
            } else openGuild(parts[0], parts[1])
        }
    }

    private fun editor(old: GuildApi.Guild?) {
        val ctx = context ?: return
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(10), dp(22), dp(6))
        }
        val name = field(ctx, R.string.AsteraGuildName, old?.name.orEmpty(), 48)
        val tag = field(ctx, R.string.AsteraGuildTag, old?.tag.orEmpty(), 5)
        val description = field(ctx, R.string.AsteraGuildDescription, old?.description.orEmpty(), 500, true)
        val rules = field(ctx, R.string.AsteraGuildRules, old?.rules.orEmpty(), 500, true)
        val notice = field(ctx, R.string.AsteraGuildAnnouncement, old?.announcement.orEmpty(), 500, true)
        val chat = field(ctx, R.string.AsteraGuildChatUsername, old?.groupUsername.orEmpty(), 33)
        listOf(name, tag, description, rules, notice, chat).forEach { root.addView(it, LinearLayout.LayoutParams(-1, -2)) }
        val choices = arrayOf("open", "request", "invite")
        var accessIndex = old?.access?.let { choices.indexOf(it).coerceAtLeast(0) } ?: 0
        val accessOption = TextView(ctx).apply {
            setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText))
            textSize = 16f
            setPadding(0, dp(16), 0, dp(14))
            text = access(choices[accessIndex])
            isFocusable = true
            setOnClickListener {
                AlertDialog.Builder(ctx, resourceProvider).setTitle(str(R.string.AsteraGuildAccess))
                    .setItems(Array(choices.size) { i -> access(choices[i]) }) { _, which ->
                        accessIndex = which
                        text = access(choices[accessIndex])
                    }.show()
            }
        }
        root.addView(accessOption)
        var emblem = old?.emblem ?: 0
        val emblems = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val pickers = mutableListOf<GuildPixelView>()
        fun renderEmblems() {
            pickers.forEachIndexed { i, view ->
                view.isSelected = i == emblem
                view.setColors(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), getThemedColor(
                    if (view.isSelected) Theme.key_listSelector else Theme.key_windowBackgroundGray))
                view.setBackgroundColor(getThemedColor(
                    if (view.isSelected) Theme.key_listSelector else Theme.key_windowBackgroundGray))
            }
        }
        repeat(GuildPixelView.EMBLEM_COUNT) { index ->
            GuildPixelView(ctx).apply {
                setGuild(index, null)
                isFocusable = true
                contentDescription = str(R.string.AsteraGuildEmblem) + " " + (index + 1)
                setOnClickListener { emblem = index; renderEmblems() }
                pickers.add(this)
                emblems.addView(this, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(4) })
            }
        }
        renderEmblems()
        root.addView(HorizontalScrollView(ctx).apply { addView(emblems) })
        val scroll = ScrollView(ctx).apply { addView(root) }
        val title = if (old == null) R.string.AsteraGuildCreate else R.string.AsteraGuildEdit
        val dialog = AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(str(title))
            .setView(scroll)
            .setNegativeButton(str(R.string.Cancel), null)
            .setPositiveButton(str(R.string.Save), null)
            .create()
        showDialog(dialog)
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setOnClickListener {
            val guildName = name.text.toString().trim()
            val guildTag = tag.text.toString().trim().uppercase(Locale.ROOT)
            val group = chat.text.toString().trim().removePrefix("@")
            if (guildName.length !in 2..48) { name.error = str(R.string.AsteraGuildInvalidName); return@setOnClickListener }
            if (!guildTag.matches(Regex("[A-Z0-9]{3,5}"))) { tag.error = str(R.string.AsteraGuildInvalidTag); return@setOnClickListener }
            if (group.isNotEmpty() && !group.matches(Regex("[A-Za-z0-9_]{5,32}"))) { chat.error = str(R.string.AsteraGuildInvalidChat); return@setOnClickListener }
            val body = JSONObject().put("name", guildName).put("tag", guildTag)
                .put("description", description.text.toString().trim()).put("access", choices[accessIndex])
                .put("emblem", emblem).put("groupUsername", group.ifBlank { null } ?: JSONObject.NULL)
                .put("rules", rules.text.toString().trim()).put("announcement", notice.text.toString().trim())
            mutate(old?.let { "/" + it.id }.orEmpty(), if (old == null) "POST" else "PATCH", body) { data ->
                dialog.dismiss()
                val fresh = GuildApi.Guild.read(data.optJSONObject("guild"))
                refresh()
                if (old == null && fresh != null) openGuild(fresh.id)
            }
        }
    }

    private fun listMembers(g: GuildApi.Guild) {
        request("/" + g.id + "/members") {
            val all = objects(it.data.optJSONArray("members"))
            memberList(g, all)
        }
    }

    private fun memberList(g: GuildApi.Guild, all: List<JSONObject>, filter: String = "") {
        val rows = all.filter { member -> filter.isEmpty() || name(member).contains(filter, true) || member.optString("telegramId").contains(filter) }.take(150)
        val values = listOf(str(R.string.AsteraGuildSearch)) + rows.map { name(it) + " · " + roleName(it.optString("role")) }
        menu(R.string.AsteraGuildMembers, values) { selected ->
            if (selected == 0) {
                input(R.string.AsteraGuildSearch, filter, 60) { memberList(g, all, it) }
            } else {
                val member = rows[selected - 1]
                val target = member.optString("telegramId")
                val targetRole = member.optString("role")
                val parsedId = target.toLongOrNull() ?: return@menu
                if (parsedId <= 0) return@menu
                val actions = mutableListOf("profile" to R.string.AsteraGuildOpenMemberProfile)
                if (role == "owner" && targetRole == "member") actions.add("promote" to R.string.AsteraGuildPromote)
                if (role == "owner" && targetRole == "moderator") actions.add("demote" to R.string.AsteraGuildDemote)
                if ((role == "owner" && targetRole != "owner") || (role == "moderator" && targetRole == "member")) actions.add("remove" to R.string.AsteraGuildRemove)
                if (role == "owner" && targetRole != "owner") actions.add("transfer" to R.string.AsteraGuildTransfer)
                menu(R.string.AsteraGuildMembers, actions.map { str(it.second) }) { choice ->
                    val (action, title) = actions[choice]
                    if (action == "profile") presentFragment(ProfileActivity.of(parsedId).apply { setCurrentAccount(this@GuildsActivity.currentAccount) })
                    else confirm(title, R.string.AsteraGuildActionConfirm) {
                        mutate("/" + g.id + "/members/" + target, "POST", JSONObject().put("action", action)) { refresh() }
                    }
                }
            }
        }
    }

    private fun listRequests(g: GuildApi.Guild) {
        request("/" + g.id + "/requests") {
            val rows = objects(it.data.optJSONArray("requests")).take(150)
            if (rows.isEmpty()) return@request message(R.string.AsteraGuildRequests, str(R.string.AsteraGuildNoEntries))
            menu(R.string.AsteraGuildRequests, rows.map(::name)) { selected ->
                val id = rows[selected].optString("telegramId")
                if (!id.matches(Regex("[0-9]{1,19}"))) return@menu
                menu(R.string.AsteraGuildRequests, listOf(str(R.string.AsteraGuildApprove), str(R.string.AsteraGuildReject))) { choice ->
                    mutate("/" + g.id + "/requests/" + id, "POST",
                        JSONObject().put("decision", if (choice == 0) "approve" else "reject")) { refresh() }
                }
            }
        }
    }

    private fun listReports(g: GuildApi.Guild) {
        request("/" + g.id + "/reports") { reply ->
            val reasons = objects(reply.data.optJSONArray("reports")).map { it.optString("reason") }.filter { it.isNotBlank() }.take(100)
            if (reasons.isEmpty()) message(R.string.AsteraGuildReports, str(R.string.AsteraGuildNoEntries))
            else menu(R.string.AsteraGuildReports, reasons.map { it.take(90) }) { n -> message(R.string.AsteraGuildReport, reasons[n]) }
        }
    }

    private fun listInvites(g: GuildApi.Guild) {
        request("/" + g.id + "/invites") {
            val codes = objects(it.data.optJSONArray("invites")).map { row -> row.optString("code") }.filter(GuildApi::validInviteCode).take(50)
            menu(R.string.AsteraGuildInvites, listOf(str(R.string.AsteraGuildNewInvite)) + codes) { selected ->
                if (selected == 0) mutate("/" + g.id + "/invites", "POST", JSONObject()) { reply ->
                    val code = reply.optJSONObject("invite")?.optString("code").orEmpty()
                    if (GuildApi.validInviteCode(code)) shareInvite(g, code)
                } else {
                    val code = codes[selected - 1]
                    menu(R.string.AsteraGuildInvites, listOf(str(R.string.AsteraGuildShareInvite), str(R.string.AsteraGuildRevokeInvite))) { choice ->
                        if (choice == 0) shareInvite(g, code)
                        else confirm(R.string.AsteraGuildRevokeInvite, R.string.AsteraGuildActionConfirm) {
                            mutate("/" + g.id + "/invites/" + code, "DELETE", null) { refresh() }
                        }
                    }
                }
            }
        }
    }

    private fun shareInvite(g: GuildApi.Guild, code: String) {
        val ctx = context ?: return
        val url = "https://" + GuildApi.HOST + "/invite/" + g.id + "/" + code
        val text = g.name + " [" + g.tag + "]\n" + url + "\n" + str(R.string.AsteraGuildShareInstructions) + "\n" + g.id + ":" + code
        try {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                str(R.string.AsteraGuildShareInvite)))
        } catch (_: android.content.ActivityNotFoundException) { message(R.string.AsteraGuildInviteCode, g.id + ":" + code) }
    }

    private fun field(ctx: Context, hint: Int, current: String, maxLength: Int, multiline: Boolean = false) =
        EditText(ctx).apply {
            this.hint = str(hint)
            textSize = 16f
            setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText))
            setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText))
            inputType = InputType.TYPE_CLASS_TEXT or if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine(!multiline)
            filters = arrayOf(InputFilter.LengthFilter(maxLength))
            setText(current)
        }

    private fun input(title: Int, current: String, maxLength: Int, done: (String) -> Unit) {
        val ctx = context ?: return
        val box = LinearLayout(ctx).apply { setPadding(dp(22), dp(6), dp(22), dp(4)) }
        val edit = field(ctx, title, current, maxLength)
        box.addView(edit, LinearLayout.LayoutParams(-1, -2))
        val dialog = AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(str(title)).setView(box).setNegativeButton(str(R.string.Cancel), null)
            .setPositiveButton(str(R.string.Done)) { _, _ -> AndroidUtilities.runOnUIThread { done(edit.text.toString().trim()) } }
            .create()
        showDialog(dialog)
    }

    private fun confirm(title: Int, text: Int, done: () -> Unit) {
        val ctx = context ?: return
        showDialog(AlertDialog.Builder(ctx, resourceProvider).setTitle(str(title)).setMessage(str(text))
            .setNegativeButton(str(R.string.Cancel), null)
            .setPositiveButton(str(R.string.OK)) { _, _ -> AndroidUtilities.runOnUIThread { done() } }.create())
    }

    private fun message(title: Int, content: CharSequence) {
        val ctx = context ?: return
        showDialog(AlertDialog.Builder(ctx, resourceProvider).setTitle(str(title)).setMessage(content)
            .setPositiveButton(str(R.string.OK), null).create())
    }

    private fun menu(title: Int, items: List<String>, done: (Int) -> Unit) {
        val ctx = context ?: return
        showDialog(AlertDialog.Builder(ctx, resourceProvider).setTitle(str(title))
            .setItems(items.toTypedArray()) { _, which -> AndroidUtilities.runOnUIThread { done(which) } }
            .setNegativeButton(str(R.string.Cancel), null).create())
    }

    private fun showError(res: Int = R.string.AsteraGuildUnable) {
        context?.let { android.widget.Toast.makeText(it, str(res), android.widget.Toast.LENGTH_LONG).show() }
    }
    private fun str(res: Int) = LocaleController.getString(res)
    private fun dp(value: Int) = AndroidUtilities.dp(value.toFloat())
    private fun roleName(role: String) = str(when (role) {
        "owner" -> R.string.AsteraGuildOwner
        "moderator" -> R.string.AsteraGuildModerator
        else -> R.string.AsteraGuildMember
    })
    private fun access(access: String) = str(when (access) {
        "invite" -> R.string.AsteraGuildAccessInvite
        "request" -> R.string.AsteraGuildAccessRequest
        else -> R.string.AsteraGuildAccessOpen
    })
    private fun name(row: JSONObject): String {
        val id = row.optString("telegramId")
        val user = id.toLongOrNull()?.let { messagesController.getUser(it) }
        val name = user?.let(UserObject::getUserName).orEmpty()
        return name.ifBlank { "ID " + id }
    }
    private fun objects(array: JSONArray?) = (0 until (array?.length() ?: 0)).mapNotNull { array?.optJSONObject(it) }
    private fun value(json: JSONObject, key: String) = if (json.isNull(key)) "" else json.optString(key)
}
