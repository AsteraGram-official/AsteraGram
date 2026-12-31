package com.asteragram.messenger.preferences.appearance

import android.content.Context
import android.view.View
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.style.AsteraPickRow
import com.asteragram.messenger.style.AsteraStylePreview
import com.asteragram.messenger.style.AsteraUserStyle
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** AsteraGram: the own name color and avatar frame, which everyone with AsteraGram sees. */
class MyStyleActivity : BasePreferencesActivity() {

    private lateinit var preview: AsteraStylePreview
    private lateinit var nameRow: AsteraPickRow
    private lateinit var frameRow: AsteraPickRow
    private var error: String? = null
    private val publish = Runnable(::publishNow)
    private var waiting = false

    private val userId: Long
        get() = userConfig.clientUserId

    override fun getTitle(): String = getString(R.string.AsteraMyStyle)

    override fun createView(context: Context): View {
        preview = AsteraStylePreview(context, currentAccount, resourceProvider)
        nameRow = AsteraPickRow.colors(context, AsteraUserStyle.getNameColor(userId), resourceProvider) {
            change(it, AsteraUserStyle.getFrameColor(userId))
        }
        frameRow = AsteraPickRow.colors(context, AsteraUserStyle.getFrameColor(userId), resourceProvider) {
            change(AsteraUserStyle.getNameColor(userId), it)
        }
        val view = super.createView(context)
        listView.setSections(dp(12f), dp(18f).toFloat(), false)
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustom(preview, LayoutHelper.WRAP_CONTENT))
        items.add(UItem.asShadow())
        items.add(UItem.asHeader(getString(R.string.AsteraMyNameColor)))
        items.add(UItem.asCustom(nameRow, LayoutHelper.WRAP_CONTENT))
        items.add(UItem.asShadow())
        items.add(UItem.asHeader(getString(R.string.AsteraMyFrameColor)))
        items.add(UItem.asCustom(frameRow, LayoutHelper.WRAP_CONTENT))
        items.add(UItem.asShadow(when (AsteraUserStyle.getState(currentAccount)) {
            AsteraUserStyle.STATE_SAVING -> getString(R.string.AsteraMyStyleSaving)
            AsteraUserStyle.STATE_FAILED -> formatString(R.string.AsteraMyStyleFailed, error ?: getString(R.string.AsteraBannerErrorNetwork))
            else -> getString(R.string.AsteraMyStyleInfo)
        }))
        if (AsteraUserStyle.getState(currentAccount) == AsteraUserStyle.STATE_FAILED) {
            items.add(uButton(RETRY, getString(R.string.Retry), R.drawable.msg_retry, showDivider = false))
            items.add(UItem.asShadow())
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == RETRY) {
            change(AsteraUserStyle.getNameColor(userId), AsteraUserStyle.getFrameColor(userId))
        }
    }

    private fun change(name: Int, frame: Int) {
        AsteraUserStyle.setOwn(currentAccount, name, frame)
        preview.update()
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
            if (fragmentView != null) listView.adapter?.update(true)
        }
    }

    override fun onFragmentDestroy() {
        if (waiting) publishNow()
        super.onFragmentDestroy()
    }

    private companion object {
        const val RETRY = 1
    }
}
