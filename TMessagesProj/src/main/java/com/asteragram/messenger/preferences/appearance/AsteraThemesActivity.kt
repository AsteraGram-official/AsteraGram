package com.asteragram.messenger.preferences.appearance

import android.view.View
import com.asteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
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

    private enum class Accent(val title: Int, val lightInk: Int, val darkInk: Int, val fill: Int) {
        ORIGINAL(R.string.AsteraAccentOriginal, 0, 0, 0),
        BLUE(R.string.AsteraAccentBlue, 0xFF205FA3.toInt(), 0xFF9CC9FF.toInt(), 0xFF2864AE.toInt()),
        VIOLET(R.string.AsteraAccentViolet, 0xFF7144A1.toInt(), 0xFFD5B2FF.toInt(), 0xFF7446A8.toInt()),
        GREEN(R.string.AsteraAccentGreen, 0xFF206B56.toInt(), 0xFF8ADABD.toInt(), 0xFF24745E.toInt())
    }

    private fun selectedAccent(): Accent {
        val stored = MessagesController.getGlobalMainSettings().getString(ACCENT_PREF, null)
        return Accent.entries.firstOrNull { it.name == stored } ?: Accent.ORIGINAL
    }

    override fun getTitle(): String = getString(R.string.AsteraThemes)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(uButton(ACCENT_ID, getString(R.string.AsteraThemeAccent), R.drawable.menu_edit_appearance,
            value = getString(selectedAccent().title), showDivider = false, linkAlias = "asteraThemeAccent"))
        items.add(UItem.asShadow())
        for (preset in Preset.entries) {
            items.add(uButton(preset, preset.title, R.drawable.msg_theme, subtext = getString(preset.summary)))
        }
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == ACCENT_ID) {
            val choices = Accent.entries.map { getString(it.title) as CharSequence }.toTypedArray()
            showListDialog(item, choices, getString(R.string.AsteraThemeAccent), selectedAccent().ordinal) { selected ->
                MessagesController.getGlobalMainSettings().edit().putString(ACCENT_PREF, Accent.entries[selected].name).apply()
                listView.adapter?.update(true)
            }
            return
        }
        val preset = Preset.entries.getOrNull(item.id - 1) ?: return
        val ctx = context ?: return
        var previewApplied = false
        try {
            val accent = selectedAccent()
            val file = File(ctx.cacheDir, "asteragram-${accent.ordinal}-${preset.file}")
            var title = preset.title
            if (accent == Accent.ORIGINAL) {
                ctx.assets.open("astera_themes/${preset.file}").use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
            } else {
                val ink = if (preset == Preset.DAWN) accent.lightInk else accent.darkInk
                val original = ctx.assets.open("astera_themes/${preset.file}").bufferedReader().use { it.readText() }
                file.writeText(recolor(original, ink, accent.fill))
                val hex = (accent.fill and 0xFFFFFF).toString(16).uppercase(java.util.Locale.ROOT).padStart(6, '0')
                title += " · #$hex"
            }
            val theme = Theme.applyThemeFile(file, title, null, true)
            previewApplied = theme != null
            if (theme != null && presentFragment(ThemePreviewActivity(theme))) return
        } catch (e: Exception) {
            FileLog.e(e)
        }
        if (previewApplied) Theme.applyPreviousTheme()
        BulletinFactory.of(this).createErrorBulletin(getString(R.string.AsteraThemePreviewError)).show()
    }

    private fun recolor(source: String, ink: Int, fill: Int): String =
        source.lineSequence().joinToString("\n") { line ->
            val key = line.substringBefore('=')
            when (key) {
                in INK_KEYS -> "$key=$ink"
                in FILL_KEYS -> "$key=$fill"
                else -> line
            }
        }

    private companion object {
        const val ACCENT_ID = 100
        const val ACCENT_PREF = "asteragram_preset_accent"
        val INK_KEYS = setOf(
            "windowBackgroundWhiteBlueHeader", "windowBackgroundWhiteBlueText", "windowBackgroundWhiteLinkText",
            "dialogTextLink", "dialogButton", "actionBarTabActiveText", "actionBarTabLine",
            "chats_sentCheck", "chats_sentReadCheck"
        )
        val FILL_KEYS = setOf(
            "switchTrackChecked", "switchTrackBlueChecked", "switch2TrackChecked", "dialogRoundCheckBox",
            "chat_messagePanelSend", "chats_actionBackground", "chats_unreadCounter"
        )
    }
}
