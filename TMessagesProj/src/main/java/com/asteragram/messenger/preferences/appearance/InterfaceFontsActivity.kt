package com.asteragram.messenger.preferences.appearance

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.view.View
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.preferences.home.PageIcon
import com.asteragram.messenger.preferences.home.PageRow
import com.asteragram.messenger.preferences.home.PageText
import com.asteragram.messenger.preferences.home.PageTint
import com.asteragram.messenger.preferences.home.RowLook
import com.asteragram.messenger.preferences.home.StyleScenes
import com.asteragram.messenger.useSystemFonts
import com.asteragram.messenger.utils.ui.InterfaceFontStore
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class InterfaceFontsActivity : BasePreferencesActivity() {

    private var fonts = ArrayList<InterfaceFontStore.Entry>()
    private lateinit var letters: StyleScenes.Letters
    private var importing = false
    private var destroyed = false

    override fun getTitle(): String = getString(R.string.AsteraLookFont)

    override val pageTint get() = PageTint.FONT

    override fun createView(context: Context): View {
        letters = StyleScenes.Letters(context)
        letters.setColors(pageColors)
        letters.setFace(AndroidUtilities.bold(), AndroidUtilities.regular(), true)
        return super.createView(context)
    }

    override fun onFragmentDestroy() {
        destroyed = true
        super.onFragmentDestroy()
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val ctx = context ?: return
        InterfaceFontStore.seedBundled(ctx) // AsteraGram: make the 10 bundled fonts available
        fonts = InterfaceFontStore.entries(ctx)
        val selected = InterfaceFontStore.selectedId(ctx)

        items.add(UItem.asCustomShadow(LETTERS, letters).setChecked(true))
        items.add(row(ctx, SYSTEM, 0, null, getString(R.string.AsteraFontAndroid), getString(R.string.AsteraFontAndroidInfo), selected.isEmpty() && useSystemFonts))
        items.add(row(ctx, BUILT_IN, 1, null, getString(R.string.AsteraFontBundled), null, selected.isEmpty() && !useSystemFonts))

        if (fonts.isNotEmpty()) {
            items.add(PageText.Factory.section(getString(R.string.AsteraFontImported)))
            fonts.forEachIndexed { index, font ->
                val badge = if (InterfaceFontStore.isRussian(ctx, font.id)) null else getString(R.string.AsteraFontNoRussian)
                items.add(row(ctx, FIRST_FONT + index, index, font.id, font.name, badge, font.id == selected, badge != null))
            }
        }
        items.add(PageText.Factory.gap())
        items.add(PageRow.Factory.of(IMPORT, RowLook(RowLook.LINK).icon(PageIcon.PLUS), getString(R.string.AsteraFontImport), getString(R.string.AsteraFontImportInfo), null))
        items.add(PageText.Factory.note(getString(R.string.AsteraFontImportHint)))
        items.add(PageText.Factory.gap(24))
    }

    private fun row(context: Context, id: Int, index: Int, font: String?, name: CharSequence, info: CharSequence?, checked: Boolean, badge: Boolean = false): UItem {
        val look = RowLook(RowLook.RADIO)
        val face = font?.let { InterfaceFontStore.sample(context, it, true) }
        look.letters("Aa", face ?: if (id == SYSTEM) Typeface.DEFAULT_BOLD else AndroidUtilities.bold(), PageTint.RAINBOW[index % PageTint.RAINBOW.size])
        look.titleFace = font?.let { InterfaceFontStore.sample(context, it, false) }
        look.badge = badge
        return PageRow.Factory.of(id, look, name, info, null).setChecked(checked)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            SYSTEM -> select(null, true)
            BUILT_IN -> select(null, false)
            IMPORT -> openPicker()
            else -> fonts.getOrNull(item.id - FIRST_FONT)?.let { select(it.id) }
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        val font = fonts.getOrNull(item.id - FIRST_FONT) ?: return false
        if (InterfaceFontStore.isBundled(font.id)) return false
        val ctx = context ?: return false
        showDialog(AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(getString(R.string.AsteraFontRemove))
            .setMessage(font.name)
            .setPositiveButton(getString(R.string.Delete)) { _, _ ->
                if (InterfaceFontStore.remove(ctx, font.id)) refresh()
                else showError(R.string.AsteraFontRemoveError)
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .create())
        return true
    }

    private fun select(id: String?, system: Boolean? = null) {
        val ctx = context ?: return
        system?.let { useSystemFonts = it }
        InterfaceFontStore.select(ctx, id)
        refresh()
    }

    private fun refresh() {
        AndroidUtilities.clearTypefaceCache()
        letters.setFace(AndroidUtilities.bold(), AndroidUtilities.regular(), true)
        listView.adapter?.update(true)
        page?.updateFonts()
        rebuildUnder()
    }

    private fun openPicker() {
        if (importing) return
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*" // Android document providers often label TTF/OTF as octet-stream.
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivityForResult(intent, IMPORT_REQUEST)
        } catch (_: RuntimeException) {
            showError(R.string.AsteraFontImportError)
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != IMPORT_REQUEST) {
            super.onActivityResultFragment(requestCode, resultCode, data)
            return
        }
        if (resultCode != Activity.RESULT_OK || importing) return
        val uri = data?.data ?: return
        val appContext = context?.applicationContext ?: return
        importing = true
        Utilities.globalQueue.postRunnable {
            val imported = try {
                InterfaceFontStore.importFont(appContext, uri)
            } catch (_: Exception) {
                null
            }
            AndroidUtilities.runOnUIThread {
                importing = false
                if (!destroyed) {
                    if (imported != null) select(imported.id)
                    else showError(R.string.AsteraFontImportError)
                }
            }
        }
    }

    private fun showError(stringId: Int) {
        BulletinFactory.of(this).createErrorBulletin(getString(stringId)).show()
    }

    companion object {
        private const val SYSTEM = 1
        private const val BUILT_IN = 2
        private const val IMPORT = 3
        private const val LETTERS = 4
        private const val FIRST_FONT = 20
        private const val IMPORT_REQUEST = 19835

        fun selectedTitle(): String = InterfaceFontStore.selectedTitle()
            ?: getString(if (useSystemFonts) R.string.AsteraFontAndroid else R.string.AsteraFontBundled)
    }
}
