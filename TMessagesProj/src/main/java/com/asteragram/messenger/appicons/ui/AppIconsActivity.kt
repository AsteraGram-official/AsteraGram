/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.appicons.ui

import android.content.Context
import android.view.View
import com.asteragram.messenger.appicons.AppIcon
import com.asteragram.messenger.appicons.AppIconController
import com.asteragram.messenger.appicons.AppIconPreviewDrawable
import com.asteragram.messenger.appicons.AppIconPreviewLoader
import com.asteragram.messenger.appicons.ui.components.AppIconBulletinLayout
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.IconGrid
import com.asteragram.messenger.preferences.home.PageButton
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.StyleScenes
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.Bulletin
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

/** AsteraGram: the icon of the app. A tap shows an icon big, the button puts it on the phone. */
class AppIconsActivity : BasePreferencesActivity() {

    private val icons = AppIconController.getAvailableIcons()
    private lateinit var applied: AppIcon
    private lateinit var shown: AppIcon
    private lateinit var big: StyleScenes.BigIcon
    private lateinit var button: PageButton
    private lateinit var grid: IconGrid

    override fun getTitle(): String = getString(R.string.AppIcon)

    override val pageTint get() = PageTint.ICON

    override fun createView(context: Context): View {
        applied = AppIconController.getSelectedIcon()
        // the page may be made anew with the new theme while another icon is looked at
        if (!::shown.isInitialized) shown = applied
        big = StyleScenes.BigIcon(context)
        big.setColors(pageColors)
        button = PageButton(context, "", pageColors, ::onButton)
        grid = IconGrid(context, pageColors) { look(icons[it]) }
        for (icon in icons) grid.add(AppIconPreviewDrawable(icon, dp(IconGrid.SIZE.toFloat())), icon.title)
        show(false)
        return super.createView(context)
    }

    private fun show(animated: Boolean) {
        val icon = shown
        val picture = AppIconPreviewDrawable(icon, dp(StyleScenes.BigIcon.SIZE.toFloat()))
        // its color is known when the picture is ready
        picture.setOnPreviewReady { if (shown === icon) big.setGlow(AppIconPreviewLoader.getAccent(icon)) }
        big.setIcon(picture, icon.title, icon.description ?: icon.author, animated)
        big.setGlow(AppIconPreviewLoader.getAccent(icon))
        grid.setSelected(icons.indexOf(icon), animated)
        button.setTitle(getString(if (icon === applied) R.string.AppIconsKeep else R.string.Select))
    }

    private fun look(icon: AppIcon) {
        if (icon !== shown) {
            shown = icon
            show(true)
        }
        listView.smoothScrollToPosition(0)
    }

    private fun onButton() {
        if (shown === applied) {
            finishFragment()
            return
        }
        AppIconController.setIcon(shown)
        applied = shown
        button.setTitle(getString(R.string.AppIconsKeep))
        Bulletin.make(this, AppIconBulletinLayout(context, applied, resourceProvider), Bulletin.DURATION_SHORT).show()
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustomShadow(BIG, big).setChecked(true))
        items.add(UItem.asCustomShadow(BUTTON, button).setChecked(true))
        items.add(PageText.Factory.gap(18))
        items.add(UItem.asCustom(GRID, grid))
        items.add(PageText.Factory.gap(24))
    }

    override fun onFragmentDestroy() {
        // the big pictures aren't needed any more
        AppIconPreviewLoader.trimAbove(dp(100f))
        super.onFragmentDestroy()
    }

    private companion object {
        const val BIG = 1
        const val BUTTON = 2
        const val GRID = 3
    }
}
