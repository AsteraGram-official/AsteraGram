/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.badges

import android.widget.FrameLayout
import com.asteragram.messenger.api.ApiController
import com.asteragram.messenger.api.db.ExteraDatabase
import com.asteragram.messenger.api.dto.BadgeDTO
import com.asteragram.messenger.api.dto.ProfileDTO
import com.asteragram.messenger.api.model.ProfileStatus
import com.asteragram.messenger.badges.source.ApiBadgeSource
import com.asteragram.messenger.components.SupporterBottomSheet
import com.asteragram.messenger.components.supporter.SupporterEnterFrom
import com.asteragram.messenger.utils.backgroundScope
import com.asteragram.messenger.utils.chats.ChatUtils
import com.asteragram.messenger.utils.text.LocaleUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ChatObject
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AnimatedEmojiDrawable
import org.telegram.ui.Components.BulletinFactory
import java.util.function.Consumer

object BadgesController {

    private val scope = backgroundScope()
    private val apiBadgeSource: ApiBadgeSource


    private const val NAME_PLACEHOLDER = "{name}"
    private const val BOT_API_CHANNEL_ID_OFFSET = 1_000_000_000_000L
    private const val ASTERA_SUPPORTER_DOCUMENT_ID = 5253879175021898470L

    val DEV_BADGE = BadgeDTO(5359407509327085568L, null)
    val SUPPORTER_BADGE = BadgeDTO(5391059537102927631L, null)

    init {
        val profileDao = ExteraDatabase.getInstance().profileDao()
        apiBadgeSource = ApiBadgeSource(profileDao)

        scope.launch {
            try {
                apiBadgeSource.loadToCache()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                FileLog.e(t)
            }
            val schemaStale = ApiController.isProfilesSchemaStale()
            AndroidUtilities.runOnUIThread {
                notifyBadgesChanged()
                if (!schemaStale) SupporterWelcomeController.check()
            }
        }
    }

    suspend fun onProfilesSynced(profiles: List<ProfileDTO>) {
        val changed = apiBadgeSource.applySync(profiles)
        AndroidUtilities.runOnUIThread {
            if (changed) notifyBadgesChanged()
            SupporterWelcomeController.check()
        }
    }

    private fun notifyBadgesChanged() {
        for (account in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            if (UserConfig.getInstance(account).isClientActivated) {
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_EMOJI_STATUS)
            }
        }
    }

    @JvmOverloads
    fun getBadge(obj: TLObject? = UserConfig.getInstance(UserConfig.selectedAccount).currentUser): BadgeDTO? {
        try {
            val profileId = getApiProfileId(obj)
            if (profileId == 0L) return null
            val isUser = obj is TLRPC.User
            val apiBadge = apiBadgeSource.getBadge(profileId, isUser)
            if (apiBadge != null) {
                return apiBadge
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }

        return null
    }

    @JvmStatic
    fun getApiProfileId(peer: TLObject?): Long = when (peer) {
        is TLRPC.User -> peer.id
        is TLRPC.Chat -> if (ChatObject.isChannel(peer)) -(BOT_API_CHANNEL_ID_OFFSET + peer.id) else -peer.id
        else -> 0L
    }

    @JvmOverloads
    fun hasBadge(obj: TLObject = UserConfig.getInstance(UserConfig.selectedAccount).currentUser): Boolean {
        return getBadge(obj) != null
    }

    fun isSupporter(id: Long): Boolean {
        val status = apiBadgeSource.getStatus(id)
        return status == ProfileStatus.SUPPORTER || status == ProfileStatus.DEVELOPER
    }

    fun getNumber(id: Long): Int? {
        return apiBadgeSource.getNumber(id)?.takeIf { it >= 0 && isSupporter(id) }
    }

    @JvmStatic
    fun getNumber(peer: TLObject?): Int? {
        return peerId(peer)?.let { getNumber(it) }
    }

    @JvmStatic
    fun formatNumber(number: Int): String {
        return "#$number"
    }

    fun isExtera(id: Long): Boolean {
        return apiBadgeSource.isDeveloper(id)
    }

    fun isExtera(chat: TLRPC.Chat?): Boolean {
        return chat?.let { isExtera(it.id) } == true
    }

    fun getDefaultBadge(peer: TLObject?): BadgeDTO? {
        val id = peerId(peer) ?: return null
        return if (apiBadgeSource.isDeveloper(id)) DEV_BADGE else SUPPORTER_BADGE
    }

    fun getCustomBadgeId(peer: TLObject?): Long {
        val badge = getBadge(peer ?: return 0) ?: return 0
        val defaultBadge = getDefaultBadge(peer) ?: return 0
        return if (badge.documentId != defaultBadge.documentId) badge.documentId else 0
    }

    fun shouldUseSecondaryBadgeSlot(user: TLRPC.User?, badge: BadgeDTO? = getBadge(user)): Boolean {
        user ?: return false
        badge ?: return false
        return canChangeBadge(user) && (badge != getDefaultBadge(user) || isDeveloper(user))
    }

    fun getSecondaryBadge(user: TLRPC.User?): BadgeDTO? {
        val badge = getBadge(user) ?: return null
        return badge.takeIf { shouldUseSecondaryBadgeSlot(user, it) }
    }

    @JvmOverloads
    fun canChangeBadge(user: TLRPC.User = UserConfig.getInstance(UserConfig.selectedAccount).currentUser): Boolean {
        return user.let { apiBadgeSource.canChangeBadge(it.id) }
    }

    fun canChangeBadge(id: Long): Boolean {
        return apiBadgeSource.canChangeBadge(id)
    }

    fun updateBadge(badge: BadgeDTO?, callback: Consumer<String?>) {
        val query = if (badge != null) {
            val text = badge.text
            if (text.isNullOrEmpty()) {
                "badge ${badge.documentId}"
            } else {
                "badge ${badge.documentId} $text"
            }
        } else {
            callback.accept(null)
            return
        }

        ChatUtils.getInstance(UserConfig.selectedAccount).sendBotRequest(query, false) { response ->
            if ("ok" == response) {
                scope.launch {
                    apiBadgeSource.updateLocalBadge(UserConfig.getInstance(UserConfig.selectedAccount).clientUserId, badge)
                    callback.accept(response)
                }
            } else {
                callback.accept(response)
            }
        }
    }

    @JvmOverloads
    fun isDeveloper(user: TLRPC.User = UserConfig.getInstance(UserConfig.selectedAccount).currentUser): Boolean {
        return user.let { apiBadgeSource.isDeveloper(it.id) }
    }

    fun hasCustomBadge(peer: TLObject?): Boolean {
        val id = peerId(peer) ?: return false
        return !apiBadgeSource.isDeveloper(id) && (!isSupporter(id) || getCustomBadgeId(peer) != 0L)
    }

    private fun peerId(peer: TLObject?): Long? = when (peer) {
        is TLRPC.User -> peer.id
        is TLRPC.Chat -> peer.id
        else -> null
    }

    @JvmOverloads
    fun openProfileBadge(
        fragment: BaseFragment,
        user: TLRPC.User?,
        resourcesProvider: Theme.ResourcesProvider?,
        enterFrom: SupporterEnterFrom? = null
    ) {
        user ?: return
        val isDev = isDeveloper(user)
        val isOwnProfile = user.id == UserConfig.getInstance(fragment.currentAccount).clientUserId
        val supporterTarget = if (isOwnProfile && !isDev && isSupporter(user.id)) null else user
        val badge = getBadge(user)
        if (badge == null) {
            if (!isDev && isSupporter(user.id)) {
                SupporterBottomSheet.showAlert(fragment, supporterTarget, resourcesProvider, enterFrom)
            }
            return
        }

        val fallbackText = LocaleController.formatString(if (isDev) R.string.Developer else R.string.Supporter, user.first_name)
        val onDetails = Runnable {
            SupporterBottomSheet.showAlert(fragment, supporterTarget, resourcesProvider, enterFrom)
        }
        showBadgeBulletin(fragment, badge, formatBadgeText(badge, UserObject.getUserName(user), fallbackText), resourcesProvider, fragment.currentAccount, null, onDetails)
    }

    @JvmOverloads
    fun showBadgeBulletin(
        fragment: BaseFragment,
        chat: TLRPC.Chat?,
        resourcesProvider: Theme.ResourcesProvider? = fragment.getResourceProvider(),
        account: Int = fragment.getCurrentAccount(),
        containerLayout: FrameLayout? = null,
        showButton: Boolean? = null
    ) {
        chat ?: return
        val badge = getBadge(chat) ?: return
        showBadgeBulletin(fragment, badge, chat, resourcesProvider, account, containerLayout, showButton)
    }

    @JvmOverloads
    fun showBadgeBulletin(
        fragment: BaseFragment,
        badge: BadgeDTO,
        chat: TLRPC.Chat?,
        resourcesProvider: Theme.ResourcesProvider? = fragment.getResourceProvider(),
        account: Int = fragment.getCurrentAccount(),
        containerLayout: FrameLayout? = null,
        showButton: Boolean? = null
    ) {
        chat ?: return
        val isExtera = isExtera(chat)
        val fallbackText = if (isExtera) {
            LocaleController.formatString(R.string.OfficialChannel, chat.title)
        } else {
            LocaleController.formatString(R.string.Supporter, chat.title)
        }
        val text = formatBadgeText(badge, chat.title, fallbackText)
        showBadgeBulletin(fragment, badge, text, resourcesProvider, account, containerLayout, if (showButton != false) {
            Runnable { SupporterBottomSheet.showAlert(fragment, chat, resourcesProvider) }
        } else {
            null
        })
    }

    private fun showBadgeBulletin(
        fragment: BaseFragment,
        badge: BadgeDTO,
        text: CharSequence,
        resourcesProvider: Theme.ResourcesProvider?,
        account: Int,
        containerLayout: FrameLayout?,
        onButton: Runnable?
    ) {
        val bulletinFactory = if (containerLayout != null) {
            BulletinFactory.of(containerLayout, resourcesProvider)
        } else {
            BulletinFactory.of(fragment)
        }
        val detailsAction = onButton?.takeIf {
            badge.documentId == ASTERA_SUPPORTER_DOCUMENT_ID || badge.documentId == SUPPORTER_BADGE.documentId
        }
        val bulletin = bulletinFactory.createEmojiBulletin(
            AnimatedEmojiDrawable.findDocument(account, badge.documentId),
            text,
            if (detailsAction != null) LocaleController.getString(R.string.FragmentUsernameOpen) else null,
            detailsAction
        )
        if (detailsAction == null) {
            bulletin.wrapContent()
        }
        bulletin.show()
    }

    @JvmStatic
    fun formatBadgeCaption(text: String, name: String?, fragment: BaseFragment? = null, onClick: Runnable? = null): CharSequence {
        return LocaleUtils.fullyFormatText(text.replace(NAME_PLACEHOLDER, name.orEmpty()), fragment, onClick)
    }

    fun getProfileBadgeDescription(badge: BadgeDTO, peer: TLObject?): String = LocaleController.getString(when (badge.documentId) {
        AsteraBadgeDrawable.OWNER_ID -> R.string.AsteraProfileBadgeOwner
        AsteraBadgeDrawable.DESIGNER_ID -> R.string.AsteraProfileBadgeDesigner
        AsteraBadgeDrawable.EARLY_ACCESS_ID -> R.string.AsteraProfileBadgeEarlyAccess
        5255861147810181680L -> when (peer) {
            is TLRPC.User -> if (peer.bot) R.string.AsteraProfileBadgeOfficialBot else R.string.AsteraProfileBadgeOfficialUser
            is TLRPC.Chat -> if (ChatObject.isChannelAndNotMegaGroup(peer)) R.string.AsteraProfileBadgeOfficial else R.string.AsteraProfileBadgeOfficialGroup
            else -> R.string.AsteraProfileBadgeOfficialProfile
        }
        5254000177135534807L, DEV_BADGE.documentId -> R.string.AsteraProfileBadgeDeveloper
        5253746061100492865L -> R.string.AsteraProfileBadgeSupport
        ASTERA_SUPPORTER_DOCUMENT_ID, SUPPORTER_BADGE.documentId -> R.string.AsteraProfileBadgeSupporter
        5255911776884664742L -> R.string.AsteraProfileBadgeModerator
        5253648561047910389L -> R.string.AsteraProfileBadgeTester
        else -> R.string.AsteraProfileBadgeGeneric
    })

    private fun formatBadgeText(badge: BadgeDTO, name: String?, fallbackText: CharSequence): CharSequence {
        val customText = when (badge.documentId) {
            5255861147810181680L -> "{name} является официальным источником AsteraGram"
            5254000177135534807L -> "{name} является разработчиком AsteraGram"
            5253746061100492865L -> "{name} представляет техническую поддержку AsteraGram"
            ASTERA_SUPPORTER_DOCUMENT_ID -> "{name} поддержал разработку AsteraGram"
            5255911776884664742L -> "{name} является модератором AsteraGram"
            5253648561047910389L -> "{name} является тестировщиком AsteraGram"
            else -> null
        }
        return (badge.text ?: customText)?.let { formatBadgeCaption(it, name) } ?: fallbackText
    }
}