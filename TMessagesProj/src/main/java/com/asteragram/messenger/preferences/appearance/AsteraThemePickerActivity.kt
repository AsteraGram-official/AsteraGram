package com.asteragram.messenger.preferences.appearance

import android.content.Context
import android.view.View
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.HomeSegment
import com.asteragram.messenger.preferences.home.PageBox
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.ThemePhones
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

/** AsteraGram: picks between the usual Telegram theme and the bundled black and white themes. */
class AsteraThemePickerActivity : BasePreferencesActivity() {

    private val order = listOf(AsteraThemePreset.NOIR, AsteraThemePreset.CLOUD, AsteraThemePreset.TELEGRAM)
    private lateinit var phones: ThemePhones
    private lateinit var segment: HomeSegment
    private lateinit var choice: PageBox

    private val selected: Int
        get() = order.indexOf(AsteraThemePreset.selected())

    override fun getTitle(): String = getString(R.string.AsteraThemePicker)

    override val hasBigTitle get() = true

    override fun createView(context: Context): View {
        phones = ThemePhones(context, selected) { index ->
            segment.setSelected(index, true)
            // the phone comes to its place first, then the colors spread from it
            AndroidUtilities.runOnUIThread({ apply(index, phones) }, 180)
        }
        phones.setColors(pageColors)
        segment = HomeSegment(context, order.map { getString(it.title) as CharSequence }.toTypedArray(), true, 54, resourceProvider) { index, view ->
            phones.setChosen(index)
            apply(index, view)
        }
        segment.setColors(pageColors)
        segment.setSelected(selected, false)
        // one for all fillings of the list: the segment can't be put into another box
        choice = PageBox(context, null, segment, pageColors)
        return super.createView(context)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustomShadow(PHONES, phones).setChecked(true))
        items.add(UItem.asCustomShadow(SEGMENT, choice).setChecked(true))
        items.add(PageText.Factory.note(getString(R.string.AsteraThemePickerInfo)))
        items.add(PageText.Factory.gap(24))
    }

    private fun apply(index: Int, from: View) {
        val option = order[index]
        if (isFinished || option == AsteraThemePreset.selected() || segment.selected != index) return
        if (!option.apply(this, from)) show()
    }

    private fun show() {
        segment.setSelected(selected, true)
        phones.setChosen(selected)
    }

    override fun onResume() {
        super.onResume()
        // the theme could be changed elsewhere, e.g. by the night mode
        show()
    }

    private companion object {
        const val PHONES = 1
        const val SEGMENT = 2
    }
}
