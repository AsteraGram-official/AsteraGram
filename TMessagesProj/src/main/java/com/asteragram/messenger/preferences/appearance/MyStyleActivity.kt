package com.asteragram.messenger.preferences.appearance

import android.content.Context
import android.graphics.RectF
import android.view.View
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageRow
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.RowLook
import com.asteragram.messenger.preferences.home.StyleScenes
import com.asteragram.messenger.style.AsteraOwnPhoto
import com.asteragram.messenger.style.AsteraPickRow
import com.asteragram.messenger.style.AsteraUserStyle
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.UserObject
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

/** AsteraGram: the color of the own name and the frame of the own avatar, seen by everyone with AsteraGram. */
class MyStyleActivity : BasePreferencesActivity() {

    private lateinit var me: StyleScenes.Me
    private lateinit var uses: StyleScenes.Uses
    private lateinit var state: StyleScenes.State
    private lateinit var nameRow: AsteraPickRow
    private lateinit var frameRow: AsteraPickRow
    private var error: String? = null
    private val publish = Runnable(::publishNow)
    private var waiting = false

    private val userId: Long
        get() = userConfig.clientUserId

    override fun getTitle(): String = getString(R.string.AsteraMyStyle)

    override val pageTint get() = PageTint.NAME

    override fun createView(context: Context): View {
        val user = userConfig.currentUser
        val name = if (user == null) "" else UserObject.getUserName(user)
        val big = AsteraOwnPhoto(user)
        me = StyleScenes.Me(context, name, big)
        big.setView(me)
        val small = AsteraOwnPhoto(user)
        uses = StyleScenes.Uses(context, name, small) { canvas, color, bounds: RectF, radius ->
            AsteraUserStyle.drawFrame(canvas, color, bounds, radius, 1f)
        }
        small.setView(uses)
        state = StyleScenes.State(context)
        listOf(me, uses, state).forEach { it.setColors(pageColors) }
        nameRow = AsteraPickRow.colors(context, AsteraUserStyle.getNameColor(userId), resourceProvider) {
            change(it, AsteraUserStyle.getFrameColor(userId))
        }
        frameRow = AsteraPickRow.colors(context, AsteraUserStyle.getFrameColor(userId), resourceProvider) {
            change(AsteraUserStyle.getNameColor(userId), it)
        }
        show()
        if (!waiting && AsteraUserStyle.getState(currentAccount) == AsteraUserStyle.STATE_SAVING) {
            // the app was closed before the answer came
            publishNow()
        }
        return super.createView(context)
    }

    private fun show() {
        val name = AsteraUserStyle.getNameColor(userId, resourceProvider)
        val frame = AsteraUserStyle.getFrameColor(userId)
        me.setStyle(name, frame)
        uses.setStyle(name, frame)
        val now = AsteraUserStyle.getState(currentAccount)
        state.setState(
            getString(when (now) {
                AsteraUserStyle.STATE_SAVING -> R.string.AsteraMyStyleSaving
                AsteraUserStyle.STATE_FAILED -> R.string.AsteraMyStyleOnlyYou
                else -> R.string.AsteraMyStyleSummary
            }),
            now == AsteraUserStyle.STATE_SAVING, now == AsteraUserStyle.STATE_FAILED
        )
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustomShadow(ME, me).setChecked(true))
        items.add(UItem.asCustom(USES, uses))
        items.add(PageText.Factory.section(getString(R.string.AsteraMyNameColor)))
        items.add(UItem.asCustom(nameRow, LayoutHelper.WRAP_CONTENT))
        items.add(PageText.Factory.section(getString(R.string.AsteraMyFrameColor)))
        items.add(UItem.asCustom(frameRow, LayoutHelper.WRAP_CONTENT))
        items.add(UItem.asCustomShadow(STATE, state).setChecked(true))
        if (AsteraUserStyle.getState(currentAccount) == AsteraUserStyle.STATE_FAILED) {
            items.add(PageRow.Factory.of(RETRY, RowLook(RowLook.LINK).icon(PageIcon.RESET), getString(R.string.Retry), error ?: getString(R.string.AsteraBannerErrorNetwork), null))
            items.add(PageText.Factory.gap(4))
        }
        items.add(PageText.Factory.note(getString(R.string.AsteraMyStyleInfo)))
        items.add(PageText.Factory.gap(24))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == RETRY) {
            change(AsteraUserStyle.getNameColor(userId), AsteraUserStyle.getFrameColor(userId))
        }
    }

    private fun change(name: Int, frame: Int) {
        AsteraUserStyle.setOwn(currentAccount, name, frame)
        show()
        listView.adapter?.update(true)
        // several taps in a row go to the server as one change
        AndroidUtilities.cancelRunOnUIThread(publish)
        waiting = true
        AndroidUtilities.runOnUIThread(publish, 1200)
    }

    private fun publishNow() {
        AndroidUtilities.cancelRunOnUIThread(publish)
        waiting = false
        AsteraUserStyle.publish(currentAccount) {
            error = it
            if (fragmentView != null) {
                show()
                listView.adapter?.update(true)
            }
        }
    }

    override fun onFragmentDestroy() {
        if (waiting) publishNow()
        super.onFragmentDestroy()
    }

    private companion object {
        const val RETRY = 1
        const val ME = 2
        const val USES = 3
        const val STATE = 4
    }
}
