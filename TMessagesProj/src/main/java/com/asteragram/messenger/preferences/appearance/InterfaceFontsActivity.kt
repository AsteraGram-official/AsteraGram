package com.asteragram.messenger.preferences.appearance

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.asteragram.messenger.preferences.BasePreferencesActivity
import com.asteragram.messenger.useSystemFonts
import com.asteragram.messenger.utils.ui.InterfaceFontStore
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.INavigationLayout.REBUILD_FLAG_REBUILD_LAST
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class InterfaceFontsActivity : BasePreferencesActivity() {

    private var fonts = ArrayList<InterfaceFontStore.Entry>()
    private var preview: TextView? = null
    private var importing = false
    private var destroyed = false

    override fun getTitle(): String = getString(R.string.AsteraInterfaceFont)

    override fun createView(context: Context): View {
        preview = TextView(context).apply {
            text = getString(R.string.AsteraFontPreview)
            textSize = 27f
            gravity = Gravity.CENTER
            setPadding(AndroidUtilities.dp(20f), AndroidUtilities.dp(14f),
                AndroidUtilities.dp(20f), AndroidUtilities.dp(14f))
            setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText))
            typeface = AndroidUtilities.regular()
        }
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

        preview?.let { items.add(UItem.asCustom(it)) }
        items.add(UItem.asRadio(SYSTEM, getString(R.string.AsteraFontAndroid))
            .setChecked(selected.isEmpty() && useSystemFonts))
        items.add(UItem.asRadio(BUILT_IN, getString(R.string.AsteraFontBundled))
            .setChecked(selected.isEmpty() && !useSystemFonts))
        items.add(UItem.asShadow())

        if (fonts.isNotEmpty()) {
            items.add(UItem.asHeader(getString(R.string.AsteraFontImported)))
            fonts.forEachIndexed { index, font ->
                items.add(UItem.asRadio(FIRST_FONT + index, font.name).setChecked(font.id == selected))
            }
            items.add(UItem.asShadow())
        }
        items.add(uButton(IMPORT, getString(R.string.AsteraFontImport), searchable = false))
        items.add(UItem.asShadow(getString(R.string.AsteraFontImportHint)))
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
        preview?.typeface = AndroidUtilities.regular()
        listView.adapter?.update(true)
        parentLayout?.rebuildFragments(REBUILD_FLAG_REBUILD_LAST)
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
        private const val FIRST_FONT = 20
        private const val IMPORT_REQUEST = 19835

        fun selectedTitle(): String = InterfaceFontStore.selectedTitle()
            ?: getString(if (useSystemFonts) R.string.AsteraFontAndroid else R.string.AsteraFontBundled)
    }
}
