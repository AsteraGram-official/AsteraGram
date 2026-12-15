package com.asteragram.messenger.preferences.appearance

import android.view.View
import com.asteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.ThemePreviewActivity
import java.io.File

class AsteraThemesActivity : BasePreferencesActivity() {
    private enum class Preset(val file: String, val title: String, val summary: Int) {
        VIOLET("violet.attheme", "Astera Violet", R.string.AsteraThemeVioletSummary),
        PINE("pine.attheme", "Astera Pine", R.string.AsteraThemePineSummary),
        DAWN("dawn.attheme", "Astera Dawn", R.string.AsteraThemeDawnSummary)
    }

    override fun getTitle(): String = getString(R.string.AsteraThemes)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        for (preset in Preset.entries) {
            items.add(uButton(preset, preset.title, R.drawable.msg_theme, subtext = getString(preset.summary)))
        }
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val preset = Preset.entries.getOrNull(item.id - 1) ?: return
        val ctx = context ?: return
        var previewApplied = false
        try {
            val file = File(ctx.cacheDir, "asteragram-${preset.file}")
            ctx.assets.open("astera_themes/${preset.file}").use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            val theme = Theme.applyThemeFile(file, preset.title, null, true)
            previewApplied = theme != null
            if (theme != null && presentFragment(ThemePreviewActivity(theme))) return
        } catch (e: Exception) {
            FileLog.e(e)
        }
        if (previewApplied) Theme.applyPreviousTheme()
        BulletinFactory.of(this).createErrorBulletin(getString(R.string.AsteraThemePreviewError)).show()
    }
}
